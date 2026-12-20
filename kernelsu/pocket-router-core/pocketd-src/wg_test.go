package main

import (
	"encoding/binary"
	"strings"
	"testing"
)

func TestGenerateAndDeriveWGKeypair(t *testing.T) {
	priv, pub, err := generateWGKeypair()
	if err != nil {
		t.Fatalf("generateWGKeypair: %v", err)
	}
	if _, err := decodeWGKey32(priv); err != nil {
		t.Fatalf("decode priv: %v", err)
	}
	if _, err := decodeWGKey32(pub); err != nil {
		t.Fatalf("decode pub: %v", err)
	}
	derived, err := deriveWGPublicKey(priv)
	if err != nil {
		t.Fatalf("deriveWGPublicKey: %v", err)
	}
	if derived != pub {
		t.Fatalf("derived pubkey mismatch: got %s want %s", derived, pub)
	}
}

func TestParseWGConfigTextAndRenderClient(t *testing.T) {
	priv, _, _ := generateWGKeypair()
	_, peerPub, _ := generateWGKeypair()
	psk, _, _ := generateWGKeypair()
	raw := `
# Home Server
[Interface]
PrivateKey = ` + priv + `
Address = 10.66.0.2/24, fd00:66::2/64
DNS = 1.1.1.1
MTU = 1420

# Main Peer
[Peer]
PublicKey = ` + peerPub + `
PresharedKey = ` + psk + `
Endpoint = vpn.example.com:51820
AllowedIPs = 0.0.0.0/0, ::/0
PersistentKeepalive = 25
`
	cfg, err := parseWGConfigText(raw)
	if err != nil {
		t.Fatalf("parseWGConfigText: %v", err)
	}
	if !cfg.Enabled || cfg.Address != "10.66.0.2/24, fd00:66::2/64" || cfg.MTU != 1420 || cfg.DNS != "1.1.1.1" {
		t.Fatalf("unexpected interface fields: %+v", cfg)
	}
	if len(cfg.Peers) != 1 || cfg.Peers[0].PublicKey != peerPub || cfg.Peers[0].PersistentKeepalive != 25 || len(cfg.Peers[0].AllowedIPs) != 2 {
		t.Fatalf("unexpected peers: %+v", cfg.Peers)
	}

	rendered := renderWGClientConfig(peerPub, "1.2.3.4:51820", priv, "10.66.0.3/32", "1.1.1.1", psk)
	if !strings.Contains(rendered, "PrivateKey = "+priv) || !strings.Contains(rendered, "PresharedKey = "+psk) {
		t.Fatalf("rendered config missing keys:\n%s", rendered)
	}
	reparsed, err := parseWGConfigText(rendered)
	if err != nil {
		t.Fatalf("reparse rendered config: %v", err)
	}
	if reparsed.Peers[0].Endpoint != "1.2.3.4:51820" {
		t.Fatalf("unexpected reparsed endpoint: %s", reparsed.Peers[0].Endpoint)
	}
}

func TestSanitizeOpenVPNProfileStripsDangerousDirectives(t *testing.T) {
	raw := `
client
dev tun
proto tcp
remote 198.51.100.10 443
up /bin/sh -c id
down /tmp/evil.sh
plugin /tmp/evil.so
script-security 3
<ca>
DUMMY
</ca>
`
	cleaned, remote, proto, port, err := sanitizeOpenVPNProfile(raw)
	if err != nil {
		t.Fatalf("sanitizeOpenVPNProfile: %v", err)
	}
	if remote != "198.51.100.10" || proto != "tcp" || port != 443 {
		t.Fatalf("unexpected meta: remote=%s proto=%s port=%d", remote, proto, port)
	}
	for _, banned := range []string{"/bin/sh", "/tmp/evil.sh", "/tmp/evil.so", "script-security 3"} {
		if strings.Contains(cleaned, banned) {
			t.Fatalf("dangerous directive leaked: %s", banned)
		}
	}
	if !strings.Contains(cleaned, "script-security 1") {
		t.Fatalf("missing forced script-security 1")
	}
}

func TestWGNetlinkEncodeAndDecode(t *testing.T) {
	privStr, pubStr, _ := generateWGKeypair()
	priv, _ := decodeWGKey32(privStr)
	pub, _ := decodeWGKey32(pubStr)
	msg, err := buildWGSetDeviceMsg(42, 0x22, "wgpr0", priv, 51820, []wgPeerNetlinkSpec{
		{
			PublicKey:           pub,
			Endpoint:            "198.51.100.2:51820",
			PersistentKeepalive: 25,
			AllowedIPs: []wgAllowedIPSpec{
				{Family: linuxAFInet, IP: []byte{10, 66, 0, 2}, CIDR: 32},
			},
		},
	})
	if err != nil {
		t.Fatalf("buildWGSetDeviceMsg: %v", err)
	}
	if binary.LittleEndian.Uint32(msg[0:4]) != uint32(len(msg)) {
		t.Fatalf("netlink length mismatch")
	}
	if binary.LittleEndian.Uint16(msg[4:6]) != 0x22 {
		t.Fatalf("unexpected family id")
	}

	// Build synthetic WG_CMD_GET_DEVICE reply and parse it.
	var aip []byte
	aip = appendNLAU16(aip, wgAllowedIPAFamily, linuxAFInet)
	aip = appendNLA(aip, wgAllowedIPAIPAddr, []byte{10, 66, 0, 2})
	aip = appendNLAU8(aip, wgAllowedIPACIDRMask, 32)
	var peerAttrs []byte
	peerAttrs = appendNLA(peerAttrs, wgPeerAPublicKey, pub[:])
	sa, _ := encodeEndpointSockaddr("198.51.100.2:51820")
	peerAttrs = appendNLA(peerAttrs, wgPeerAEndpoint, sa)
	var ts [16]byte
	binary.LittleEndian.PutUint64(ts[:8], 1700000000)
	peerAttrs = appendNLA(peerAttrs, wgPeerALastHandshakeTime, ts[:])
	var rx, tx [8]byte
	binary.LittleEndian.PutUint64(rx[:], 12345)
	binary.LittleEndian.PutUint64(tx[:], 67890)
	peerAttrs = appendNLA(peerAttrs, wgPeerARxBytes, rx[:])
	peerAttrs = appendNLA(peerAttrs, wgPeerATxBytes, tx[:])
	peerAttrs = appendNLANested(peerAttrs, wgPeerAAllowedIPs, appendNLANested(nil, 0, aip))

	var attrs []byte
	attrs = appendNLAString(attrs, wgDeviceAIfname, "wgpr0")
	attrs = appendNLA(attrs, wgDeviceAPublicKey, pub[:])
	attrs = appendNLAU16(attrs, wgDeviceAListenPort, 51820)
	attrs = appendNLANested(attrs, wgDeviceAPeers, appendNLANested(nil, 0, peerAttrs))

	replyMsg := wrapGenlMsg(0x22, 0, 43, wgCmdGetDevice, wgGenlVersion, attrs)
	reply, err := parseWGDeviceReply(replyMsg)
	if err != nil {
		t.Fatalf("parseWGDeviceReply: %v", err)
	}
	if reply.Ifname != "wgpr0" || reply.ListenPort != 51820 || len(reply.Peers) != 1 {
		t.Fatalf("unexpected reply: %+v", reply)
	}
	p := reply.Peers[0]
	if p.PublicKey != pubStr || p.Endpoint != "198.51.100.2:51820" || p.LastHandshakeEpoch != 1700000000 || p.RxBytes != 12345 || p.TxBytes != 67890 {
		t.Fatalf("unexpected peer: %+v", p)
	}
	if len(p.AllowedIPs) != 1 || p.AllowedIPs[0] != "10.66.0.2/32" {
		t.Fatalf("unexpected allowedIPs: %+v", p.AllowedIPs)
	}
}
