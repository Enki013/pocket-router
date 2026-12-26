package main

import (
	"encoding/binary"
	"encoding/json"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"sync"
	"time"
)

const (
	dhcpNATChain        = "PR_DHCP"
	dhcpInputChain      = "PR_DHCP_IN"
	localDHCPPort       = 6767
	maxDHCPReservations = 64
	defaultDHCPLeaseSec = 3600
	minDHCPLeaseSec     = 300
	maxDHCPLeaseSec     = 86400
	minBOOTPMessageLen  = 300

	dhcpMsgDiscover = 1
	dhcpMsgOffer    = 2
	dhcpMsgRequest  = 3
	dhcpMsgDecline  = 4
	dhcpMsgAck      = 5
	dhcpMsgNak      = 6
	dhcpMsgRelease  = 7
	dhcpMsgInform   = 8

	dhcpOptSubnetMask    = 1
	dhcpOptRouter        = 3
	dhcpOptDNS           = 6
	dhcpOptHostname      = 12
	dhcpOptBroadcast     = 28
	dhcpOptRequestedIP   = 50
	dhcpOptLeaseTime     = 51
	dhcpOptMsgType       = 53
	dhcpOptServerID      = 54
	dhcpOptRenewalTime   = 58
	dhcpOptRebindingTime = 59
	dhcpOptEnd           = 255
)

var (
	dhcpMagicCookie = [4]byte{99, 130, 83, 99}
	dhcpHostSanit   = regexp.MustCompile(`[^a-zA-Z0-9._-]+`)
)

// DHCPReservation, bir MAC adresine sabit IPv4 rezervasyonudur.
type DHCPReservation struct {
	MAC      string `json:"mac"`
	IPv4     string `json:"ipv4"`
	Hostname string `json:"hostname,omitempty"`
}

// DHCPConfig configures the lightweight RFC 2131 DHCP server embedded in `pocketd`.
type DHCPConfig struct {
	Enabled      bool              `json:"enabled"`
	Mode         string            `json:"mode,omitempty"`         // "reservations" | "full"
	CustomSubnet string            `json:"customSubnet,omitempty"` // e.g. "192.168.50.1/24" (full mode)
	PoolStart    string            `json:"poolStart,omitempty"`
	PoolEnd      string            `json:"poolEnd,omitempty"`
	LeaseSeconds int               `json:"leaseSeconds,omitempty"`
	DNSServer    string            `json:"dnsServer,omitempty"`
	Reservations []DHCPReservation `json:"reservations,omitempty"`
}

// DHCPManagedLease represents an active lease issued by the `pocketd` DHCP server.
type DHCPManagedLease struct {
	MAC            string `json:"mac"`
	IPv4           string `json:"ipv4"`
	Hostname       string `json:"hostname,omitempty"`
	Reserved       bool   `json:"reserved"`
	ExpiresAtEpoch int64  `json:"expiresAtEpoch"`
}

func defaultDHCPConfig() DHCPConfig {
	return DHCPConfig{
		Mode:         "reservations",
		LeaseSeconds: defaultDHCPLeaseSec,
	}
}

func ipToUint32(ip net.IP) uint32 {
	v4 := ip.To4()
	if v4 == nil {
		return 0
	}
	return binary.BigEndian.Uint32(v4)
}

func uint32ToIP(n uint32) net.IP {
	b := make([]byte, 4)
	binary.BigEndian.PutUint32(b, n)
	return net.IP(b)
}

func validHostIPv4CIDR(raw string) (normalized string, hostIP net.IP, ipNet *net.IPNet, ok bool) {
	s := strings.TrimSpace(raw)
	if s == "" {
		return "", nil, nil, false
	}
	ip, parsedNet, err := net.ParseCIDR(s)
	if err != nil || ip == nil || parsedNet == nil {
		return "", nil, nil, false
	}
	v4 := ip.To4()
	if v4 == nil || v4.IsUnspecified() || v4.IsLoopback() || v4.IsMulticast() || v4.Equal(net.IPv4bcast) {
		return "", nil, nil, false
	}
	ones, bits := parsedNet.Mask.Size()
	if bits != 32 || ones < 16 || ones > 30 {
		return "", nil, nil, false
	}
	netAddr := ipToUint32(parsedNet.IP.To4())
	mask := binary.BigEndian.Uint32(parsedNet.Mask)
	bcast := netAddr | ^mask
	host := ipToUint32(v4)
	if host == netAddr || host == bcast {
		return "", nil, nil, false
	}
	return fmt.Sprintf("%s/%d", v4.String(), ones), v4, parsedNet, true
}

func sanitizeDHCPHostname(raw string) string {
	s := strings.TrimSpace(raw)
	if s == "" {
		return ""
	}
	s = dhcpHostSanit.ReplaceAllString(s, "-")
	s = strings.Trim(s, "-.")
	if len(s) > 32 {
		s = s[:32]
	}
	return s
}

func normalizeDHCPConfig(cfg DHCPConfig) (DHCPConfig, error) {
	mode := strings.ToLower(strings.TrimSpace(cfg.Mode))
	if mode == "" {
		mode = "reservations"
	}
	if mode != "reservations" && mode != "full" {
		return DHCPConfig{}, fmt.Errorf("invalid DHCP mode %q", cfg.Mode)
	}

	leaseSec := cfg.LeaseSeconds
	if leaseSec == 0 {
		leaseSec = defaultDHCPLeaseSec
	} else if leaseSec < minDHCPLeaseSec {
		leaseSec = minDHCPLeaseSec
	} else if leaseSec > maxDHCPLeaseSec {
		leaseSec = maxDHCPLeaseSec
	}

	customSubnet := ""
	if strings.TrimSpace(cfg.CustomSubnet) != "" {
		norm, _, _, ok := validHostIPv4CIDR(cfg.CustomSubnet)
		if !ok {
			return DHCPConfig{}, fmt.Errorf("invalid DHCP customSubnet %q (expected host IPv4 CIDR /16../30)", cfg.CustomSubnet)
		}
		customSubnet = norm
	}

	poolStart := ""
	if strings.TrimSpace(cfg.PoolStart) != "" {
		ip, ok := validDNSIPv4(cfg.PoolStart)
		if !ok {
			return DHCPConfig{}, fmt.Errorf("invalid DHCP poolStart %q", cfg.PoolStart)
		}
		poolStart = ip
	}
	poolEnd := ""
	if strings.TrimSpace(cfg.PoolEnd) != "" {
		ip, ok := validDNSIPv4(cfg.PoolEnd)
		if !ok {
			return DHCPConfig{}, fmt.Errorf("invalid DHCP poolEnd %q", cfg.PoolEnd)
		}
		poolEnd = ip
	}
	if poolStart != "" && poolEnd != "" {
		if ipToUint32(net.ParseIP(poolStart)) > ipToUint32(net.ParseIP(poolEnd)) {
			return DHCPConfig{}, fmt.Errorf("DHCP poolStart %s must be <= poolEnd %s", poolStart, poolEnd)
		}
	}

	dnsServer := ""
	if strings.TrimSpace(cfg.DNSServer) != "" {
		ip, ok := validDNSIPv4(cfg.DNSServer)
		if !ok {
			return DHCPConfig{}, fmt.Errorf("invalid DHCP DNS server %q", cfg.DNSServer)
		}
		dnsServer = ip
	}

	seenMAC := map[string]struct{}{}
	seenIP := map[string]struct{}{}
	var reservations []DHCPReservation
	for _, r := range cfg.Reservations {
		mac := strings.ToLower(strings.TrimSpace(r.MAC))
		if !macPattern.MatchString(mac) {
			return DHCPConfig{}, fmt.Errorf("invalid DHCP reservation MAC %q", r.MAC)
		}
		ip, ok := validDNSIPv4(r.IPv4)
		if !ok {
			return DHCPConfig{}, fmt.Errorf("invalid DHCP reservation IPv4 %q", r.IPv4)
		}
		if _, dup := seenMAC[mac]; dup {
			continue
		}
		if _, dup := seenIP[ip]; dup {
			return DHCPConfig{}, fmt.Errorf("duplicate DHCP reservation IPv4 %s", ip)
		}
		seenMAC[mac] = struct{}{}
		seenIP[ip] = struct{}{}
		reservations = append(reservations, DHCPReservation{
			MAC:      mac,
			IPv4:     ip,
			Hostname: sanitizeDHCPHostname(r.Hostname),
		})
		if len(reservations) >= maxDHCPReservations {
			break
		}
	}
	sort.Slice(reservations, func(i, j int) bool { return reservations[i].MAC < reservations[j].MAC })

	return DHCPConfig{
		Enabled:      cfg.Enabled,
		Mode:         mode,
		CustomSubnet: customSubnet,
		PoolStart:    poolStart,
		PoolEnd:      poolEnd,
		LeaseSeconds: leaseSec,
		DNSServer:    dnsServer,
		Reservations: reservations,
	}, nil
}

func defaultPoolBounds(ipNet *net.IPNet, gateway net.IP) (start, end uint32) {
	netAddr := ipToUint32(ipNet.IP.To4())
	mask := binary.BigEndian.Uint32(ipNet.Mask)
	bcast := netAddr | ^mask
	first := netAddr + 1
	last := bcast - 1
	if last-first >= 60 {
		// On classic /24-like networks, reserve the first .10-.19 range for infrastructure.
		candStart := netAddr + 20
		candEnd := bcast - 10
		if candStart < candEnd {
			first, last = candStart, candEnd
		}
	}
	gw := ipToUint32(gateway)
	if first == gw && first < last {
		first++
	}
	if last == gw && last > first {
		last--
	}
	return first, last
}

type dhcpPacketConn interface {
	ReadDHCP(buf []byte) (payload []byte, loopbackAddr *net.UDPAddr, err error)
	WriteLoopback(reply []byte, addr *net.UDPAddr) error
	Close() error
}

func extractDHCPPayloadFromIPv4(pkt []byte) ([]byte, bool) {
	if len(pkt) < 28 || (pkt[0]>>4) != 4 {
		return nil, false
	}
	ihl := int(pkt[0]&0x0f) * 4
	if ihl < 20 || len(pkt) < ihl+8 {
		return nil, false
	}
	if binary.BigEndian.Uint16(pkt[6:8])&0x1fff != 0 {
		return nil, false
	}
	if pkt[9] != 17 { // UDP
		return nil, false
	}
	if binary.BigEndian.Uint16(pkt[ihl+2:ihl+4]) != 67 {
		return nil, false
	}
	udpLen := int(binary.BigEndian.Uint16(pkt[ihl+4 : ihl+6]))
	if udpLen < 8 || ihl+udpLen > len(pkt) {
		return nil, false
	}
	return pkt[ihl+8 : ihl+udpLen], true
}

func udpIPv4Checksum(srcIP, dstIP net.IP, udp []byte) uint16 {
	sIP := srcIP.To4()
	dIP := dstIP.To4()
	if sIP == nil || dIP == nil || len(udp) < 8 {
		return 0
	}
	var sum uint32
	sum += uint32(binary.BigEndian.Uint16(sIP[0:2]))
	sum += uint32(binary.BigEndian.Uint16(sIP[2:4]))
	sum += uint32(binary.BigEndian.Uint16(dIP[0:2]))
	sum += uint32(binary.BigEndian.Uint16(dIP[2:4]))
	sum += uint32(17) // IPPROTO_UDP
	sum += uint32(len(udp))
	for i := 0; i < len(udp); i += 2 {
		if i == 6 {
			continue // skip checksum field itself
		}
		if i+1 < len(udp) {
			sum += uint32(binary.BigEndian.Uint16(udp[i : i+2]))
		} else {
			sum += uint32(udp[i]) << 8
		}
	}
	for (sum >> 16) > 0 {
		sum = (sum & 0xFFFF) + (sum >> 16)
	}
	csum := ^uint16(sum)
	if csum == 0 {
		return 0xFFFF
	}
	return csum
}

// DHCPServer intercepts BOOTP/DHCP requests directly on the hotspot interface
// via AF_PACKET (Linux) to avoid NAT REDIRECT martian_source drops on 0.0.0.0
// client broadcasts, and replies in compliance with RFC 2131 / RFC 1542.
type DHCPServer struct {
	mu           sync.Mutex
	leasesPath   string
	running      bool
	conn         dhcpPacketConn
	openConnFn   func(iface string) (dhcpPacketConn, error)
	boundIface   string
	boundIfIndex int
	ifaceIndexFn func(string) int
	cfg          DHCPConfig
	iface        string
	gatewayIP    net.IP
	subnet       *net.IPNet
	poolStart    uint32
	poolEnd      uint32
	resByMAC     map[string]DHCPReservation
	resByIP      map[string]string
	leasesByMAC  map[string]DHCPManagedLease
	nowFn        func() time.Time
}

func newDHCPServer(base string) *DHCPServer {
	s := &DHCPServer{
		leasesPath:  filepath.Join(base, "dhcp_leases.json"),
		resByMAC:    map[string]DHCPReservation{},
		resByIP:     map[string]string{},
		leasesByMAC: map[string]DHCPManagedLease{},
		nowFn:       time.Now,
	}
	s.loadLeases()
	return s
}

func (s *DHCPServer) loadLeases() {
	if s.leasesPath == "" {
		return
	}
	data, err := os.ReadFile(s.leasesPath)
	if err != nil {
		return
	}
	var list []DHCPManagedLease
	if err := json.Unmarshal(data, &list); err != nil {
		return
	}
	now := s.nowFn().Unix()
	for _, l := range list {
		if l.Reserved || l.ExpiresAtEpoch > now {
			s.leasesByMAC[strings.ToLower(l.MAC)] = l
		}
	}
}

func (s *DHCPServer) saveLeasesLocked() {
	if s.leasesPath == "" {
		return
	}
	list := make([]DHCPManagedLease, 0, len(s.leasesByMAC))
	for _, l := range s.leasesByMAC {
		list = append(list, l)
	}
	sort.Slice(list, func(i, j int) bool { return list[i].MAC < list[j].MAC })
	data, err := json.Marshal(list)
	if err != nil {
		return
	}
	_ = atomicWrite(s.leasesPath, string(data)+"\n", 0600)
}

func (s *DHCPServer) configureStateLocked(cfg DHCPConfig, iface string, gatewayIP net.IP, subnet *net.IPNet) {
	s.cfg = cfg
	s.iface = iface
	s.gatewayIP = gatewayIP.To4()
	s.subnet = subnet
	pStart, pEnd := defaultPoolBounds(subnet, s.gatewayIP)
	if cfg.PoolStart != "" {
		if ip := net.ParseIP(cfg.PoolStart).To4(); ip != nil && subnet.Contains(ip) {
			pStart = ipToUint32(ip)
		}
	}
	if cfg.PoolEnd != "" {
		if ip := net.ParseIP(cfg.PoolEnd).To4(); ip != nil && subnet.Contains(ip) {
			pEnd = ipToUint32(ip)
		}
	}
	if pStart > pEnd {
		pStart, pEnd = defaultPoolBounds(subnet, s.gatewayIP)
	}
	s.poolStart = pStart
	s.poolEnd = pEnd

	s.resByMAC = map[string]DHCPReservation{}
	s.resByIP = map[string]string{}
	for _, r := range cfg.Reservations {
		s.resByMAC[r.MAC] = r
		s.resByIP[r.IPv4] = r.MAC
	}
	leasesChanged := false
	for mac, l := range s.leasesByMAC {
		res, ok := s.resByMAC[mac]
		stillReserved := ok && res.IPv4 == l.IPv4
		if l.Reserved != stillReserved {
			l.Reserved = stillReserved
			s.leasesByMAC[mac] = l
			leasesChanged = true
		}
	}
	if leasesChanged {
		s.saveLeasesLocked()
	}
}

func (s *DHCPServer) lookupIfIndex(iface string) int {
	if s.ifaceIndexFn != nil {
		return s.ifaceIndexFn(iface)
	}
	return lookupInterfaceIndex(iface)
}

func (s *DHCPServer) Sync(cfg DHCPConfig, iface string, gatewayIP net.IP, subnet *net.IPNet) (active bool, poolRange string, err error) {
	s.mu.Lock()
	defer s.mu.Unlock()

	if !cfg.Enabled || iface == "" || gatewayIP == nil || gatewayIP.To4() == nil || subnet == nil {
		s.stopLocked()
		return false, "", nil
	}

	s.configureStateLocked(cfg, iface, gatewayIP, subnet)
	poolRange = fmt.Sprintf("%s-%s", uint32ToIP(s.poolStart).String(), uint32ToIP(s.poolEnd).String())

	bindIface := strings.TrimSpace(iface)
	curIfIndex := s.lookupIfIndex(bindIface)
	if s.running && s.conn != nil && s.boundIface == bindIface && s.boundIfIndex == curIfIndex {
		return true, poolRange, nil
	}

	s.stopLocked()
	openFn := s.openConnFn
	if openFn == nil {
		openFn = openDHCPPacketConn
	}
	conn, listenErr := openFn(bindIface)
	if listenErr != nil {
		return false, poolRange, fmt.Errorf("listen dhcp on %s: %w", bindIface, listenErr)
	}
	s.conn = conn
	s.boundIface = bindIface
	s.boundIfIndex = curIfIndex
	s.running = true
	go s.serveLoop(conn)
	return true, poolRange, nil
}

func (s *DHCPServer) stopLocked() {
	s.running = false
	s.boundIface = ""
	s.boundIfIndex = 0
	if s.conn != nil {
		_ = s.conn.Close()
		s.conn = nil
	}
}

func (s *DHCPServer) Stop() {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.stopLocked()
}

func (s *DHCPServer) ActiveLeases() []DHCPLeaseInfo {
	s.mu.Lock()
	defer s.mu.Unlock()
	now := s.nowFn().Unix()
	var out []DHCPLeaseInfo
	for _, l := range s.leasesByMAC {
		res, ok := s.resByMAC[l.MAC]
		isRes := ok && res.IPv4 == l.IPv4
		if isRes || l.ExpiresAtEpoch > now {
			resHost := ""
			if isRes {
				resHost = strings.TrimSpace(res.Hostname)
			}
			out = append(out, DHCPLeaseInfo{MAC: l.MAC, IPv4: l.IPv4, Hostname: l.Hostname, Reserved: isRes, ReservedHostname: resHost})
		}
	}
	sort.Slice(out, func(i, j int) bool { return out[i].MAC < out[j].MAC })
	return out
}

func (s *DHCPServer) DetailedLeases() []DHCPManagedLease {
	s.mu.Lock()
	defer s.mu.Unlock()
	now := s.nowFn().Unix()
	var out []DHCPManagedLease
	for _, l := range s.leasesByMAC {
		res, ok := s.resByMAC[l.MAC]
		isRes := ok && res.IPv4 == l.IPv4
		if isRes || l.ExpiresAtEpoch > now {
			l.Reserved = isRes
			out = append(out, l)
		}
	}
	sort.Slice(out, func(i, j int) bool { return out[i].MAC < out[j].MAC })
	return out
}

func (s *DHCPServer) serveLoop(conn dhcpPacketConn) {
	buf := make([]byte, 2048)
	for {
		payload, loopbackAddr, err := conn.ReadDHCP(buf)
		if err != nil {
			s.mu.Lock()
			stillRunning := s.running && s.conn == conn
			s.mu.Unlock()
			if !stillRunning {
				return
			}
			continue
		}
		pkt := make([]byte, len(payload))
		copy(pkt, payload)
		reply, dstIP, dstMAC, broadcast, ok := s.handlePacket(pkt)
		if !ok {
			continue
		}
		if loopbackAddr != nil {
			_ = conn.WriteLoopback(reply, loopbackAddr)
			continue
		}
		s.mu.Lock()
		iface := s.iface
		gw := append(net.IP(nil), s.gatewayIP...)
		s.mu.Unlock()
		if err := sendRawDHCPReply(iface, gw, dstIP, dstMAC, broadcast, reply); err != nil {
			logf("dhcp raw reply on %s: %v", iface, err)
		}
	}
}

type parsedDHCPPacket struct {
	op          byte
	htype       byte
	hlen        byte
	xid         [4]byte
	flags       uint16
	ciaddr      net.IP
	chaddr      net.HardwareAddr
	mac         string
	msgType     byte
	requestedIP net.IP
	serverID    net.IP
	hostname    string
}

func parseDHCPPacket(pkt []byte) (parsedDHCPPacket, bool) {
	var p parsedDHCPPacket
	if len(pkt) < 240 {
		return p, false
	}
	if pkt[0] != 1 || pkt[1] != 1 || pkt[2] != 6 {
		return p, false
	}
	if pkt[236] != dhcpMagicCookie[0] || pkt[237] != dhcpMagicCookie[1] ||
		pkt[238] != dhcpMagicCookie[2] || pkt[239] != dhcpMagicCookie[3] {
		return p, false
	}
	p.op = pkt[0]
	p.htype = pkt[1]
	p.hlen = pkt[2]
	copy(p.xid[:], pkt[4:8])
	p.flags = binary.BigEndian.Uint16(pkt[10:12])
	p.ciaddr = net.IPv4(pkt[12], pkt[13], pkt[14], pkt[15]).To4()
	p.chaddr = append(net.HardwareAddr(nil), pkt[28:34]...)
	p.mac = strings.ToLower(p.chaddr.String())

	idx := 240
	for idx < len(pkt) {
		code := pkt[idx]
		idx++
		if code == 0 {
			continue
		}
		if code == dhcpOptEnd {
			break
		}
		if idx >= len(pkt) {
			break
		}
		length := int(pkt[idx])
		idx++
		if idx+length > len(pkt) {
			break
		}
		val := pkt[idx : idx+length]
		idx += length
		switch code {
		case dhcpOptMsgType:
			if length == 1 {
				p.msgType = val[0]
			}
		case dhcpOptRequestedIP:
			if length == 4 {
				p.requestedIP = net.IPv4(val[0], val[1], val[2], val[3]).To4()
			}
		case dhcpOptServerID:
			if length == 4 {
				p.serverID = net.IPv4(val[0], val[1], val[2], val[3]).To4()
			}
		case dhcpOptHostname:
			p.hostname = sanitizeDHCPHostname(string(val))
		}
	}
	if p.msgType == 0 {
		return p, false
	}
	return p, true
}

func (s *DHCPServer) allocatePoolIPLocked(mac string, now int64) (net.IP, bool) {
	if existing, ok := s.leasesByMAC[mac]; ok && existing.ExpiresAtEpoch > now {
		ip := net.ParseIP(existing.IPv4).To4()
		if ip != nil && s.subnet.Contains(ip) {
			owner, isRes := s.resByIP[existing.IPv4]
			if !isRes || owner == mac {
				return ip, true
			}
		}
	}
	used := map[string]bool{
		s.gatewayIP.String(): true,
	}
	for ipStr := range s.resByIP {
		used[ipStr] = true
	}
	for m, l := range s.leasesByMAC {
		if m == mac {
			continue
		}
		if l.Reserved || l.ExpiresAtEpoch > now {
			used[l.IPv4] = true
		}
	}
	for n := s.poolStart; n <= s.poolEnd; n++ {
		cand := uint32ToIP(n).String()
		if !used[cand] {
			return uint32ToIP(n), true
		}
		if n == 0xFFFFFFFF {
			break
		}
	}
	return nil, false
}

func (s *DHCPServer) buildReplyLocked(req parsedDHCPPacket, msgType byte, yiaddr net.IP, includeLease bool) []byte {
	buf := make([]byte, 240, 300)
	buf[0] = 2 // BOOTREPLY
	buf[1] = 1
	buf[2] = 6
	copy(buf[4:8], req.xid[:])
	binary.BigEndian.PutUint16(buf[10:12], req.flags)
	if msgType == dhcpMsgAck && yiaddr == nil && req.ciaddr != nil {
		copy(buf[12:16], req.ciaddr.To4())
	}
	if yiaddr != nil {
		copy(buf[16:20], yiaddr.To4())
	}
	if msgType != dhcpMsgNak {
		copy(buf[20:24], s.gatewayIP.To4())
	}
	copy(buf[28:34], req.chaddr)
	copy(buf[236:240], dhcpMagicCookie[:])

	buf = append(buf, dhcpOptMsgType, 1, msgType)
	buf = append(buf, dhcpOptServerID, 4)
	buf = append(buf, s.gatewayIP.To4()...)

	if msgType != dhcpMsgNak {
		if includeLease {
			leaseSec := s.cfg.LeaseSeconds
			if leaseSec <= 0 {
				leaseSec = defaultDHCPLeaseSec
			}
			var lb [4]byte
			binary.BigEndian.PutUint32(lb[:], uint32(leaseSec))
			buf = append(buf, dhcpOptLeaseTime, 4)
			buf = append(buf, lb[:]...)
			binary.BigEndian.PutUint32(lb[:], uint32(leaseSec/2))
			buf = append(buf, dhcpOptRenewalTime, 4)
			buf = append(buf, lb[:]...)
			binary.BigEndian.PutUint32(lb[:], uint32(leaseSec*7/8))
			buf = append(buf, dhcpOptRebindingTime, 4)
			buf = append(buf, lb[:]...)
		}
		mask := s.subnet.Mask
		buf = append(buf, dhcpOptSubnetMask, 4, mask[0], mask[1], mask[2], mask[3])
		buf = append(buf, dhcpOptRouter, 4)
		buf = append(buf, s.gatewayIP.To4()...)

		dns := s.gatewayIP.To4()
		if s.cfg.DNSServer != "" {
			if parsed := net.ParseIP(s.cfg.DNSServer).To4(); parsed != nil {
				dns = parsed
			}
		}
		buf = append(buf, dhcpOptDNS, 4)
		buf = append(buf, dns...)

		netAddr := ipToUint32(s.subnet.IP.To4())
		maskInt := binary.BigEndian.Uint32(mask)
		bcast := uint32ToIP(netAddr | ^maskInt)
		buf = append(buf, dhcpOptBroadcast, 4)
		buf = append(buf, bcast...)
	}
	buf = append(buf, dhcpOptEnd)
	for len(buf) < minBOOTPMessageLen {
		buf = append(buf, 0)
	}
	return buf
}

func (s *DHCPServer) handlePacket(pkt []byte) (reply []byte, dstIP net.IP, dstMAC net.HardwareAddr, broadcast bool, ok bool) {
	req, valid := parseDHCPPacket(pkt)
	if !valid {
		return nil, nil, nil, false, false
	}

	s.mu.Lock()
	defer s.mu.Unlock()

	if !s.cfg.Enabled || s.gatewayIP == nil || s.subnet == nil {
		return nil, nil, nil, false, false
	}
	now := s.nowFn().Unix()
	res, hasRes := s.resByMAC[req.mac]
	if hasRes {
		resIP := net.ParseIP(res.IPv4).To4()
		if resIP == nil || !s.subnet.Contains(resIP) {
			hasRes = false
		}
	}

	if s.cfg.Mode == "reservations" && !hasRes {
		return nil, nil, nil, false, false
	}

	switch req.msgType {
	case dhcpMsgDiscover:
		var offerIP net.IP
		if hasRes {
			offerIP = net.ParseIP(res.IPv4).To4()
		} else {
			var got bool
			offerIP, got = s.allocatePoolIPLocked(req.mac, now)
			if !got {
				return nil, nil, nil, false, false
			}
		}
		bcast := (req.flags & 0x8000) != 0
		return s.buildReplyLocked(req, dhcpMsgOffer, offerIP, true), offerIP, req.chaddr, bcast, true

	case dhcpMsgRequest:
		if req.serverID != nil && !req.serverID.Equal(s.gatewayIP.To4()) {
			return nil, nil, nil, false, false
		}
		targetIP := req.requestedIP
		if targetIP == nil && req.ciaddr != nil && !req.ciaddr.Equal(net.IPv4zero) {
			targetIP = req.ciaddr
		}
		if hasRes {
			resIP := net.ParseIP(res.IPv4).To4()
			if targetIP != nil && !targetIP.Equal(resIP) {
				// If a reserved client requests a different IP, reply NAK so it immediately re-discovers.
				return s.buildReplyLocked(req, dhcpMsgNak, nil, false), net.IPv4bcast, req.chaddr, true, true
			}
			hostname := res.Hostname
			if hostname == "" {
				hostname = req.hostname
			}
			s.leasesByMAC[req.mac] = DHCPManagedLease{
				MAC:            req.mac,
				IPv4:           resIP.String(),
				Hostname:       hostname,
				Reserved:       true,
				ExpiresAtEpoch: now + int64(s.cfg.LeaseSeconds),
			}
			s.saveLeasesLocked()
			bcast := (req.flags & 0x8000) != 0
			return s.buildReplyLocked(req, dhcpMsgAck, resIP, true), resIP, req.chaddr, bcast, true
		}

		// Full mode, unreserved client
		if targetIP == nil {
			return s.buildReplyLocked(req, dhcpMsgNak, nil, false), net.IPv4bcast, req.chaddr, true, true
		}
		tInt := ipToUint32(targetIP)
		if !s.subnet.Contains(targetIP) || tInt < s.poolStart || tInt > s.poolEnd {
			return s.buildReplyLocked(req, dhcpMsgNak, nil, false), net.IPv4bcast, req.chaddr, true, true
		}
		if owner, isRes := s.resByIP[targetIP.String()]; isRes && owner != req.mac {
			return s.buildReplyLocked(req, dhcpMsgNak, nil, false), net.IPv4bcast, req.chaddr, true, true
		}
		s.leasesByMAC[req.mac] = DHCPManagedLease{
			MAC:            req.mac,
			IPv4:           targetIP.String(),
			Hostname:       req.hostname,
			Reserved:       false,
			ExpiresAtEpoch: now + int64(s.cfg.LeaseSeconds),
		}
		s.saveLeasesLocked()
		bcast := (req.flags & 0x8000) != 0
		return s.buildReplyLocked(req, dhcpMsgAck, targetIP, true), targetIP, req.chaddr, bcast, true

	case dhcpMsgRelease, dhcpMsgDecline:
		if !hasRes {
			if _, exists := s.leasesByMAC[req.mac]; exists {
				delete(s.leasesByMAC, req.mac)
				s.saveLeasesLocked()
			}
		}
		return nil, nil, nil, false, false

	case dhcpMsgInform:
		dst := req.ciaddr
		if dst == nil || dst.Equal(net.IPv4zero) {
			return nil, nil, nil, false, false
		}
		return s.buildReplyLocked(req, dhcpMsgAck, nil, false), dst, req.chaddr, false, true
	}

	return nil, nil, nil, false, false
}
