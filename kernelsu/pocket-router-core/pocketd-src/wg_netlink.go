package main

import (
	"encoding/binary"
	"fmt"
	"net"
	"strconv"
	"strings"
)

const (
	nlmsgHdrLen = 16
	genlHdrLen  = 4
	nlaHdrLen   = 4

	nlMsgTypeError = 2
	nlMsgTypeDone  = 3

	nlmFlagRequest = 0x1
	nlmFlagAck     = 0x4
	nlmFlagDump    = 0x300

	nlaFlagNested = 0x8000
	nlaTypeMask   = 0x3fff

	genlIDCtrl        = 0x10
	ctrlCmdGetFamily  = 3
	ctrlAttrFamilyID  = 1
	ctrlAttrFamilyNam = 2

	wgGenlName    = "wireguard"
	wgGenlVersion = 1

	wgCmdGetDevice = 0
	wgCmdSetDevice = 1

	wgDeviceAIfindex    = 1
	wgDeviceAIfname     = 2
	wgDeviceAPrivateKey = 3
	wgDeviceAPublicKey  = 4
	wgDeviceAFlags      = 5
	wgDeviceAListenPort = 6
	wgDeviceAFwmark     = 7
	wgDeviceAPeers      = 8

	wgDeviceFReplacePeers = 1 << 0

	wgPeerAPublicKey                  = 1
	wgPeerAPresharedKey               = 2
	wgPeerAFlags                      = 3
	wgPeerAEndpoint                   = 4
	wgPeerAPersistentKeepaliveIntvl   = 5
	wgPeerALastHandshakeTime          = 6
	wgPeerARxBytes                    = 7
	wgPeerATxBytes                    = 8
	wgPeerAAllowedIPs                 = 9

	wgPeerFReplaceAllowedIPs = 1 << 1

	wgAllowedIPAFamily   = 1
	wgAllowedIPAIPAddr   = 2
	wgAllowedIPACIDRMask = 3

	linuxAFInet  = 2
	linuxAFInet6 = 10
)

type wgAllowedIPSpec struct {
	Family uint16
	IP     []byte
	CIDR   uint8
}

type wgPeerNetlinkSpec struct {
	PublicKey           [32]byte
	HasPresharedKey     bool
	PresharedKey        [32]byte
	Endpoint            string
	PersistentKeepalive uint16
	AllowedIPs          []wgAllowedIPSpec
}

type wgDeviceReply struct {
	Ifindex    uint32
	Ifname     string
	PublicKey  [32]byte
	HasPubKey  bool
	ListenPort uint16
	Peers      []WGPeerRuntimeStatus
}

func appendNLAU8(buf []byte, attrType uint16, v uint8) []byte {
	return appendNLA(buf, attrType, []byte{v})
}

func appendNLAU16(buf []byte, attrType uint16, v uint16) []byte {
	var b [2]byte
	binary.LittleEndian.PutUint16(b[:], v)
	return appendNLA(buf, attrType, b[:])
}

func appendNLAU32(buf []byte, attrType uint16, v uint32) []byte {
	var b [4]byte
	binary.LittleEndian.PutUint32(b[:], v)
	return appendNLA(buf, attrType, b[:])
}

func appendNLAString(buf []byte, attrType uint16, s string) []byte {
	return appendNLA(buf, attrType, append([]byte(s), 0))
}

func appendNLANested(buf []byte, attrType uint16, payload []byte) []byte {
	return appendNLA(buf, attrType|nlaFlagNested, payload)
}

func wrapGenlMsg(msgType, flags uint16, seq uint32, cmd, version uint8, attrs []byte) []byte {
	totalLen := nlmsgHdrLen + genlHdrLen + len(attrs)
	msg := make([]byte, totalLen)
	binary.LittleEndian.PutUint32(msg[0:4], uint32(totalLen))
	binary.LittleEndian.PutUint16(msg[4:6], msgType)
	binary.LittleEndian.PutUint16(msg[6:8], flags)
	binary.LittleEndian.PutUint32(msg[8:12], seq)
	// pid = 0 (kernel)
	msg[16] = cmd
	msg[17] = version
	copy(msg[20:], attrs)
	return msg
}

func buildGenlGetFamilyMsg(seq uint32, familyName string) []byte {
	attrs := appendNLAString(nil, ctrlAttrFamilyNam, familyName)
	return wrapGenlMsg(genlIDCtrl, nlmFlagRequest, seq, ctrlCmdGetFamily, 1, attrs)
}

func forEachNLA(data []byte, fn func(attrType uint16, payload []byte)) {
	off := 0
	for off+nlaHdrLen <= len(data) {
		l := int(binary.LittleEndian.Uint16(data[off : off+2]))
		t := binary.LittleEndian.Uint16(data[off+2 : off+4])
		if l < nlaHdrLen || off+l > len(data) {
			return
		}
		fn(t&nlaTypeMask, data[off+nlaHdrLen:off+l])
		step := nlaAlign(l)
		if step <= 0 {
			return
		}
		off += step
	}
}

func parseGenlFamilyID(raw []byte) (uint16, error) {
	if len(raw) < nlmsgHdrLen {
		return 0, fmt.Errorf("short netlink message: %d", len(raw))
	}
	msgType := binary.LittleEndian.Uint16(raw[4:6])
	if msgType == nlMsgTypeError {
		if len(raw) >= nlmsgHdrLen+4 {
			errno := int32(binary.LittleEndian.Uint32(raw[nlmsgHdrLen : nlmsgHdrLen+4]))
			if errno != 0 {
				return 0, fmt.Errorf("netlink error %d", errno)
			}
		}
		return 0, fmt.Errorf("unexpected netlink error")
	}
	if len(raw) < nlmsgHdrLen+genlHdrLen {
		return 0, fmt.Errorf("short genl message")
	}
	var familyID uint16
	forEachNLA(raw[nlmsgHdrLen+genlHdrLen:], func(t uint16, p []byte) {
		if t == ctrlAttrFamilyID && len(p) >= 2 {
			familyID = binary.LittleEndian.Uint16(p[:2])
		}
	})
	if familyID == 0 {
		return 0, fmt.Errorf("wireguard genl family not found")
	}
	return familyID, nil
}

func encodeEndpointSockaddr(endpoint string) ([]byte, error) {
	host, portStr, err := net.SplitHostPort(strings.TrimSpace(endpoint))
	if err != nil {
		return nil, fmt.Errorf("invalid endpoint %q: %w", endpoint, err)
	}
	port, err := strconv.Atoi(portStr)
	if err != nil || port < 1 || port > 65535 {
		return nil, fmt.Errorf("invalid endpoint port %q", portStr)
	}
	ip := net.ParseIP(host)
	if ip == nil {
		resolved, lookupErr := net.LookupIP(host)
		if lookupErr != nil || len(resolved) == 0 {
			return nil, fmt.Errorf("resolve endpoint %q: %v", host, lookupErr)
		}
		// Prefer IPv4 when available for broader mobile compatibility.
		ip = resolved[0]
		for _, cand := range resolved {
			if cand.To4() != nil {
				ip = cand
				break
			}
		}
	}
	if v4 := ip.To4(); v4 != nil {
		buf := make([]byte, 16)
		binary.LittleEndian.PutUint16(buf[0:2], linuxAFInet)
		binary.BigEndian.PutUint16(buf[2:4], uint16(port))
		copy(buf[4:8], v4)
		return buf, nil
	}
	v6 := ip.To16()
	if v6 == nil {
		return nil, fmt.Errorf("invalid endpoint IP %q", host)
	}
	buf := make([]byte, 28)
	binary.LittleEndian.PutUint16(buf[0:2], linuxAFInet6)
	binary.BigEndian.PutUint16(buf[2:4], uint16(port))
	copy(buf[8:24], v6)
	return buf, nil
}

func decodeEndpointSockaddr(raw []byte) string {
	if len(raw) < 4 {
		return ""
	}
	family := binary.LittleEndian.Uint16(raw[0:2])
	port := binary.BigEndian.Uint16(raw[2:4])
	switch family {
	case linuxAFInet:
		if len(raw) < 8 {
			return ""
		}
		ip := net.IPv4(raw[4], raw[5], raw[6], raw[7])
		return net.JoinHostPort(ip.String(), strconv.Itoa(int(port)))
	case linuxAFInet6:
		if len(raw) < 24 {
			return ""
		}
		ip := net.IP(raw[8:24])
		return net.JoinHostPort(ip.String(), strconv.Itoa(int(port)))
	default:
		return ""
	}
}

func buildWGSetDeviceMsg(seq uint32, familyID uint16, iface string, privKey [32]byte, listenPort uint16, peers []wgPeerNetlinkSpec) ([]byte, error) {
	var attrs []byte
	attrs = appendNLAString(attrs, wgDeviceAIfname, iface)
	attrs = appendNLA(attrs, wgDeviceAPrivateKey, privKey[:])
	attrs = appendNLAU32(attrs, wgDeviceAFlags, wgDeviceFReplacePeers)
	attrs = appendNLAU16(attrs, wgDeviceAListenPort, listenPort)

	if len(peers) > 0 {
		var peersAttr []byte
		for idx, p := range peers {
			var peerAttrs []byte
			peerAttrs = appendNLA(peerAttrs, wgPeerAPublicKey, p.PublicKey[:])
			if p.HasPresharedKey {
				peerAttrs = appendNLA(peerAttrs, wgPeerAPresharedKey, p.PresharedKey[:])
			}
			peerAttrs = appendNLAU32(peerAttrs, wgPeerAFlags, wgPeerFReplaceAllowedIPs)
			if p.Endpoint != "" {
				sa, err := encodeEndpointSockaddr(p.Endpoint)
				if err != nil {
					return nil, fmt.Errorf("peer %d endpoint: %w", idx, err)
				}
				peerAttrs = appendNLA(peerAttrs, wgPeerAEndpoint, sa)
			}
			peerAttrs = appendNLAU16(peerAttrs, wgPeerAPersistentKeepaliveIntvl, p.PersistentKeepalive)
			if len(p.AllowedIPs) > 0 {
				var aipsAttr []byte
				for j, aip := range p.AllowedIPs {
					var aipAttrs []byte
					aipAttrs = appendNLAU16(aipAttrs, wgAllowedIPAFamily, aip.Family)
					aipAttrs = appendNLA(aipAttrs, wgAllowedIPAIPAddr, aip.IP)
					aipAttrs = appendNLAU8(aipAttrs, wgAllowedIPACIDRMask, aip.CIDR)
					aipsAttr = appendNLANested(aipsAttr, uint16(j), aipAttrs)
				}
				peerAttrs = appendNLANested(peerAttrs, wgPeerAAllowedIPs, aipsAttr)
			}
			peersAttr = appendNLANested(peersAttr, uint16(idx), peerAttrs)
		}
		attrs = appendNLANested(attrs, wgDeviceAPeers, peersAttr)
	}

	return wrapGenlMsg(familyID, nlmFlagRequest|nlmFlagAck, seq, wgCmdSetDevice, wgGenlVersion, attrs), nil
}

func buildWGGetDeviceMsg(seq uint32, familyID uint16, iface string) []byte {
	attrs := appendNLAString(nil, wgDeviceAIfname, iface)
	return wrapGenlMsg(familyID, nlmFlagRequest|nlmFlagDump, seq, wgCmdGetDevice, wgGenlVersion, attrs)
}

func parseWGDeviceReply(stream []byte) (wgDeviceReply, error) {
	var out wgDeviceReply
	off := 0
	for off+nlmsgHdrLen <= len(stream) {
		msgLen := int(binary.LittleEndian.Uint32(stream[off : off+4]))
		msgType := binary.LittleEndian.Uint16(stream[off+4 : off+6])
		if msgLen < nlmsgHdrLen || off+msgLen > len(stream) {
			break
		}
		if msgType == nlMsgTypeDone {
			break
		}
		if msgType == nlMsgTypeError {
			if off+nlmsgHdrLen+4 <= len(stream) {
				errno := int32(binary.LittleEndian.Uint32(stream[off+nlmsgHdrLen : off+nlmsgHdrLen+4]))
				if errno != 0 {
					return out, fmt.Errorf("wireguard get error %d", errno)
				}
			}
			off += nlaAlign(msgLen)
			continue
		}
		bodyStart := off + nlmsgHdrLen + genlHdrLen
		bodyEnd := off + msgLen
		if bodyStart <= bodyEnd {
			forEachNLA(stream[bodyStart:bodyEnd], func(t uint16, p []byte) {
				switch t {
				case wgDeviceAIfindex:
					if len(p) >= 4 {
						out.Ifindex = binary.LittleEndian.Uint32(p[:4])
					}
				case wgDeviceAIfname:
					out.Ifname = strings.TrimRight(string(p), "\x00")
				case wgDeviceAPublicKey:
					if len(p) == 32 {
						copy(out.PublicKey[:], p)
						out.HasPubKey = true
					}
				case wgDeviceAListenPort:
					if len(p) >= 2 {
						out.ListenPort = binary.LittleEndian.Uint16(p[:2])
					}
				case wgDeviceAPeers:
					forEachNLA(p, func(_ uint16, peerPayload []byte) {
						peer := parseWGPeerAttrs(peerPayload)
						if peer.PublicKey != "" {
							out.Peers = append(out.Peers, peer)
						}
					})
				}
			})
		}
		step := nlaAlign(msgLen)
		if step <= 0 {
			break
		}
		off += step
	}
	return out, nil
}

func parseWGPeerAttrs(data []byte) WGPeerRuntimeStatus {
	var peer WGPeerRuntimeStatus
	forEachNLA(data, func(t uint16, p []byte) {
		switch t {
		case wgPeerAPublicKey:
			if len(p) == 32 {
				peer.PublicKey = encodeWGKey32(p)
			}
		case wgPeerAEndpoint:
			peer.Endpoint = decodeEndpointSockaddr(p)
		case wgPeerALastHandshakeTime:
			if len(p) >= 8 {
				peer.LastHandshakeEpoch = int64(binary.LittleEndian.Uint64(p[:8]))
			}
		case wgPeerARxBytes:
			if len(p) >= 8 {
				peer.RxBytes = int64(binary.LittleEndian.Uint64(p[:8]))
			}
		case wgPeerATxBytes:
			if len(p) >= 8 {
				peer.TxBytes = int64(binary.LittleEndian.Uint64(p[:8]))
			}
		case wgPeerAAllowedIPs:
			forEachNLA(p, func(_ uint16, aipPayload []byte) {
				var fam uint16
				var ipBytes []byte
				var mask uint8
				forEachNLA(aipPayload, func(at uint16, ap []byte) {
					switch at {
					case wgAllowedIPAFamily:
						if len(ap) >= 2 {
							fam = binary.LittleEndian.Uint16(ap[:2])
						}
					case wgAllowedIPAIPAddr:
						ipBytes = ap
					case wgAllowedIPACIDRMask:
						if len(ap) >= 1 {
							mask = ap[0]
						}
					}
				})
				if fam == linuxAFInet && len(ipBytes) == 4 {
					peer.AllowedIPs = append(peer.AllowedIPs, fmt.Sprintf("%s/%d", net.IP(ipBytes).String(), mask))
				} else if fam == linuxAFInet6 && len(ipBytes) == 16 {
					peer.AllowedIPs = append(peer.AllowedIPs, fmt.Sprintf("%s/%d", net.IP(ipBytes).String(), mask))
				}
			})
		}
	})
	return peer
}
