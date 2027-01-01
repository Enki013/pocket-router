/* Pocket Router — Material 3 Expressive Web Console (Offline-First) */
'use strict';

const ICONS = {
  router: '<path d="M20.2 5.9l.8-.8C19.6 3.7 17.8 3 16 3s-3.6.7-5 2.1l.8.8C13 4.8 14.5 4.2 16 4.2s3 .6 4.2 1.7zm-.9.8c-.9-.9-2.1-1.4-3.3-1.4s-2.4.5-3.3 1.4l.8.8c.7-.7 1.6-1 2.5-1s1.8.3 2.5 1l.8-.8zM19 13h-2V9h-2v4H5c-1.1 0-2 .9-2 2v4c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2v-4c0-1.1-.9-2-2-2zM8 18H6v-2h2v2zm3.5 0h-2v-2h2v2zm3.5 0h-2v-2h2v2z"/>',
  overview: '<path d="M3 13h8V3H3v10zm0 8h8v-6H3v6zm10 0h8V11h-8v10zm0-18v6h8V3h-8z"/>',
  overviewOut: '<path d="M19 5v2h-4V5h4M9 5v6H5V5h4m10 8v6h-4v-6h4M9 17v2H5v-2h4M21 3h-8v6h8V3zM11 3H3v10h8V3zm10 8h-8v10h8V11zm-10 4H3v6h8v-6z"/>',
  devices: '<path d="M4 6h18V4H4c-1.1 0-2 .9-2 2v11H0v3h14v-3H4V6zm19 2h-6c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h6c.55 0 1-.45 1-1V9c0-.55-.45-1-1-1zm-1 9h-4v-7h4v7z"/>',
  devicesOut: '<path d="M22 4H4c-1.1 0-2 .9-2 2v11H0v2h14v-2H4V6h18v1h2V6c0-1.1-.9-2-2-2zm1 4h-6c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h6c.55 0 1-.45 1-1V9c0-.55-.45-1-1-1zm-1 9h-4v-7h4v7z"/>',
  wifi: '<path d="M12 3C7.79 3 3.7 4.41.38 7L12 21.5 23.62 7C20.3 4.41 16.21 3 12 3z"/>',
  wifiOut: '<path d="M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3c-1.65-1.66-4.34-1.66-6 0zm-4-4l2 2c2.76-2.76 7.24-2.76 10 0l2-2C15.14 9.14 8.87 9.14 5 13z"/>',
  shield: '<path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4z"/>',
  shieldOut: '<path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm0 19.92C7.83 19.63 5 15.86 5 11.2V6.3l7-3.11 7 3.11v4.9c0 4.66-2.83 8.43-7 9.72z"/>',
  route: '<path d="M19 15.18V7c0-2.21-1.79-4-4-4s-4 1.79-4 4v10c0 1.1-.9 2-2 2s-2-.9-2-2V8.82C8.16 8.4 9 7.3 9 6c0-1.66-1.34-3-3-3S3 4.34 3 6c0 1.3.84 2.4 2 2.82V17c0 2.21 1.79 4 4 4s4-1.79 4-4V7c0-1.1.9-2 2-2s2 .9 2 2v8.18c-1.16.41-2 1.51-2 2.82 0 1.66 1.34 3 3 3s3-1.34 3-3c0-1.3-.84-2.4-2-2.82z"/>',
  routeOut: '<path d="M19 15.18V7c0-2.21-1.79-4-4-4s-4 1.79-4 4v10c0 1.1-.9 2-2 2s-2-.9-2-2V8.82C8.16 8.4 9 7.3 9 6c0-1.66-1.34-3-3-3S3 4.34 3 6c0 1.3.84 2.4 2 2.82V17c0 2.21 1.79 4 4 4s4-1.79 4-4V7c0-1.1.9-2 2-2s2 .9 2 2v8.18c-1.16.41-2 1.51-2 2.82 0 1.66 1.34 3 3 3s3-1.34 3-3c0-1.3-.84-2.4-2-2.82zM6 7c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm12 12c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1z"/>',
  speed: '<path d="M12 4C6.48 4 2 8.48 2 14c0 2.25.75 4.33 2.01 6h15.98c1.26-1.67 2.01-3.75 2.01-6 0-5.52-4.48-10-10-10zm1.41 11.41a2 2 0 01-2.82-2.82l5.65-3.77-2.83 6.59z"/>',
  speedOut: '<path d="M20.38 8.57l-1.23 1.85a8 8 0 01-.22 7.58H5.07A8 8 0 0115.58 6.85l1.85-1.23A10 10 0 003.35 19a2 2 0 001.72 1h13.85a2 2 0 001.74-1 10 10 0 00-.27-10.44zm-9.79 6.84a2 2 0 002.83 0l5.66-8.49-8.49 5.66a2 2 0 000 2.83z"/>',
  tools: '<path d="M22.7 19l-9.1-9.1c.9-2.3.4-5-1.5-6.9-2-2-5-2.4-7.4-1.3L9 6 6 9 1.6 4.7C.4 7.1.9 10.1 2.9 12.1c1.9 1.9 4.6 2.4 6.9 1.5l9.1 9.1c.4.4 1 .4 1.4 0l2.3-2.3c.5-.4.5-1.1.1-1.4z"/>',
  toolsOut: '<path d="M22.61 18.99l-9.08-9.08c.93-2.34.45-5.1-1.44-7C9.79.61 6.21.4 3.66 2.26L7.5 6.11 6.08 7.52 2.25 3.69C.39 6.23.6 9.82 2.9 12.11c1.86 1.86 4.57 2.35 6.89 1.48l9.11 9.11c.39.39 1.02.39 1.41 0l2.3-2.3c.4-.38.4-1.01 0-1.41zm-3 1.6l-9.46-9.46c-.61.45-1.29.72-2 .82-1.36.2-2.79-.21-3.83-1.25C3.37 9.76 2.93 8.5 3 7.26l3.09 3.09 4.24-4.24-3.09-3.09c1.24-.07 2.49.37 3.44 1.31 1.08 1.08 1.49 2.57 1.24 3.96-.12.71-.42 1.37-.88 1.96l9.45 9.45-.88.89z"/>',
  settings: '<path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"/>',
  settingsOut: '<path d="M19.43 12.98c.04-.32.07-.64.07-.98 0-.34-.03-.66-.07-.98l2.11-1.65c.19-.15.24-.42.12-.64l-2-3.46c-.09-.16-.26-.25-.44-.25-.06 0-.12.01-.17.03l-2.49 1c-.52-.4-1.08-.73-1.69-.98l-.38-2.65C14.46 2.18 14.25 2 14 2h-4c-.25 0-.46.18-.49.42l-.38 2.65c-.61.25-1.17.59-1.69.98l-2.49-1c-.06-.02-.12-.03-.18-.03-.17 0-.34.09-.43.25l-2 3.46c-.13.22-.07.49.12.64l2.11 1.65c-.04.32-.07.65-.07.98 0 .33.03.66.07.98l-2.11 1.65c-.19.15-.24.42-.12.64l2 3.46c.09.16.26.25.44.25.06 0 .12-.01.17-.03l2.49-1c.52.4 1.08.73 1.69.98l.38 2.65c.03.24.24.42.49.42h4c.25 0 .46-.18.49-.42l.38-2.65c.61-.25 1.17-.59 1.69-.98l2.49 1c.06.02.12.03.18.03.17 0 .34-.09.43-.25l2-3.46c.12-.22.07-.49-.12-.64l-2.11-1.65zm-1.98-1.71c.04.31.05.52.05.73 0 .21-.02.43-.05.73l-.14 1.13.89.7 1.08.84-.7 1.21-1.27-.51-1.04-.42-.9.68c-.43.32-.84.56-1.25.73l-1.06.43-.16 1.13-.2 1.35h-1.4l-.19-1.35-.16-1.13-1.06-.43c-.43-.18-.83-.41-1.23-.71l-.91-.7-1.06.43-1.27.51-.7-1.21 1.08-.84.89-.7-.14-1.13c-.03-.31-.05-.54-.05-.74s.02-.43.05-.73l.14-1.13-.89-.7-1.08-.84.7-1.21 1.27.51 1.04.42.9-.68c.43-.32.84-.56 1.25-.73l1.06-.43.16-1.13.2-1.35h1.39l.19 1.35.16 1.13 1.06.43c.43.18.83.41 1.23.71l.91.7 1.06-.43 1.27-.51.7 1.21-1.07.85-.89.7.14 1.13zM12 8c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4-1.79-4-4-4zm0 6c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z"/>',
  globe: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z"/>',
  search: '<path d="M15.5 14h-.79l-.28-.27A6.471 6.471 0 0016 9.5 6.5 6.5 0 109.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/>',
  refresh: '<path d="M17.65 6.35A7.958 7.958 0 0012 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0112 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z"/>',
  menu: '<path d="M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z"/>',
  menuOpen: '<path d="M3 18h13v-2H3v2zm0-5h10v-2H3v2zm0-7v2h13V6H3zm18 9.59L17.42 12 21 8.41 19.59 7l-5 5 5 5L21 15.59z"/>',
  close: '<path d="M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/>',
  chevronRight: '<path d="M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z"/>',
  expandMore: '<path d="M16.59 8.59L12 13.17 7.41 8.59 6 10l6 6 6-6z"/>',
  expandLess: '<path d="M12 8l-6 6 1.41 1.41L12 10.83l4.59 4.58L18 14z"/>',
  block: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 3.55.63 4.9 1.69L5.69 16.9A7.902 7.902 0 014 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.31 7.1A7.902 7.902 0 0120 12c0 4.42-3.58 8-8 8z"/>',
  logout: '<path d="M17 7l-1.41 1.41L18.17 11H8v2h10.17l-2.58 2.58L17 17l5-5zM4 5h8V3H4c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h8v-2H4V5z"/>',
  sun: '<path d="M6.76 4.84l-1.8-1.79-1.41 1.41 1.79 1.79 1.42-1.41zM4 10.5H1v2h3v-2zm9-9.95h-2V3.5h2V.55zm7.45 3.91l-1.41-1.41-1.79 1.79 1.41 1.41 1.79-1.79zm-3.21 13.7l1.79 1.8 1.41-1.41-1.8-1.79-1.4 1.4zM20 10.5v2h3v-2h-3zm-8-5c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6-2.69-6-6-6zm-1 16.95h2V19.5h-2v2.95zm-7.45-3.91l1.41 1.41 1.79-1.8-1.41-1.41-1.79 1.8z"/>',
  moon: '<path d="M9.37 5.51A7.35 7.35 0 009.1 7.5c0 4.08 3.32 7.4 7.4 7.4.68 0 1.35-.09 1.99-.27A7.014 7.014 0 0112 19c-3.86 0-7-3.14-7-7 0-2.93 1.81-5.45 4.37-6.49z"/>',
  autoTheme: '<path d="M20 8.69V4h-4.69L12 .69 8.69 4H4v4.69L.69 12 4 15.31V20h4.69L12 23.31 15.31 20H20v-4.69L23.31 12 20 8.69zM12 18V6c3.31 0 6 2.69 6 6s-2.69 6-6 6z"/>',
  copy: '<path d="M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z"/>',
  ticket: '<path d="M22 10V6c0-1.11-.9-2-2-2H4c-1.1 0-1.99.89-1.99 2v4c1.1 0 1.99.9 1.99 2s-.89 2-2 2v4c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2v-4c-1.1 0-2-.9-2-2s.9-2 2-2zm-9 7.5h-2v-2h2v2zm0-4.5h-2v-2h2v2zm0-4.5h-2v-2h2v2z"/>',
  download: '<path d="M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"/>',
  lock: '<path d="M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z"/>',
  add: '<path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"/>',
  trash: '<path d="M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z"/>',
  battery: '<path d="M15.67 4H14V2h-4v2H8.33C7.6 4 7 4.6 7 5.33v15.33C7 21.4 7.6 22 8.33 22h7.33c.74 0 1.34-.6 1.34-1.33V5.33C17 4.6 16.4 4 15.67 4z"/>',
  thermostat: '<path d="M15 13V5c0-1.66-1.34-3-3-3S9 3.34 9 5v8c-1.21.91-2 2.37-2 4 0 2.76 2.24 5 5 5s5-2.24 5-5c0-1.63-.79-3.09-2-4zm-4-8c0-.55.45-1 1-1s1 .45 1 1h-1v1h1v2h-1v1h1v2h-2V5z"/>',
  signal: '<path d="M2 22h20V2z"/>',
  clock: '<path d="M11.99 2C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8zm.5-13H11v6l5.25 3.15.75-1.23-4.5-2.67z"/>',
  eye: '<path d="M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z"/>',
  eyeOff: '<path d="M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46A11.804 11.804 0 001 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z"/>',
};
function ico(name, cls = '') {
  return `<svg class="ico ${cls}" viewBox="0 0 24 24" aria-hidden="true">${ICONS[name] || ''}</svg>`;
}

function getNavItems() {
  return [
    { id: 'overview', label: L('Overview', 'Genel Bakış', '概览'), shortLabel: L('Overview', 'Genel', '概览'), icon: 'overview', iconOut: 'overviewOut' },
    { id: 'clients', label: L('Devices', 'Cihazlar', '设备'), shortLabel: L('Devices', 'Cihazlar', '设备'), icon: 'devices', iconOut: 'devicesOut', badge: true },
    { id: 'wifi', label: L('Wi-Fi & Guest', 'Wi-Fi & Misafir', 'Wi-Fi 与访客'), shortLabel: 'Wi-Fi', icon: 'wifi', iconOut: 'wifiOut' },
    { id: 'security', label: L('DNS & Security', 'DNS & Güvenlik', 'DNS 与安全'), shortLabel: L('Security', 'Güvenlik', '安全'), icon: 'shield', iconOut: 'shieldOut' },
    { id: 'routing', label: L('VPN & Routing', 'VPN & Yönlendirme', 'VPN 与路由'), shortLabel: 'VPN', icon: 'route', iconOut: 'routeOut' },
    { id: 'qos', label: L('QoS & Groups', 'QoS & Gruplar', 'QoS 与分组'), shortLabel: 'QoS', icon: 'speed', iconOut: 'speedOut' },
    { id: 'tools', label: L('Connections & Tools', 'Bağlantılar & Araçlar', '连接与工具'), shortLabel: L('Tools', 'Araçlar', '工具'), icon: 'tools', iconOut: 'toolsOut' },
    { id: 'system', label: L('System', 'Sistem', '系统'), shortLabel: L('System', 'Sistem', '系统'), icon: 'settings', iconOut: 'settingsOut' },
  ];
}

const S = {
  auth: null,
  csrf: null,
  data: null,
  page: 'overview',
  shellMounted: false,
  drawerOpen: false,
  railCollapsed: localStorage.getItem('pr_rail_collapsed') === '1',
  pollTimer: null,
  countdownTimer: null,
  ctAutoTimer: null,
  ctAuto: false,
  theme: localStorage.getItem('pr_theme') || 'system',
  speedUnit: localStorage.getItem('pr_speed_unit') === 'mbs' ? 'mbs' : 'mbps',
  // Overview
  liveMode: 'hotspot',
  liveHistory: [], // { ts, hsDl, hsUl, wanDl, wanUl }
  chartMode: 'hourly',
  chartIdx: null,
  healthDetailOpen: false,
  // Clients
  clientQuery: '',
  clientFilter: 'all',
  showOffline: true,
  sheetMac: null,
  sheetTab: 'control',
  // Custom duration dialog
  customDialog: null, // { kind: 'l2'|'timed', mac, address, tcPreference, mode: 'duration'|'clock', hours: 0, minutes: 10, clock: '23:00' }
  // Sub-panel data
  hsScan: null,
  hsScanBusy: false,
  radioBandDraft: null,
  radioBwDraft: null,
  wgRoleDraft: null,
  wgOutPeerName: '',
  dnsDraftMode: null,
  dnsFormDraft: null,
  dnsFilterMutating: false,
  dnsLog: null,
  dnsLogBusy: false,
  dnsLogQuery: '',
  dnsLogAction: 'all',
  ctData: null,
  ctBusy: false,
  ctProto: 'all',
  ctMac: '',
  ctQuery: '',
  ctModalMac: null,
  ctModalData: null,
  alertsData: null,
  alertsBusy: false,
  toolHost: '1.1.1.1',
  toolMac: '',
  toolBusy: false,
  toolActiveKind: null,
  toolRes: null,
  wgOutConf: '',
  portalDraft: null,
  portalDraftVersion: 0,
  alertDraft: null,
  ttlDraft: null,
  sheetInitialSig: '',
  groupSheet: null, // { editingId, initial, draft, search, attemptedSave, errorMsg }
  dcpSheet: null,   // { editingMac, initial, draft }
  sheetDcpDraft: null, // { mac, abMode, ssMode, extraCategories, disabledCategories, showCats }
  editFwIdx: null,
  editDhcpIdx: null,
  editPfIdx: null,
  editSrIdx: null,
};

/* Helpers */
function g(id) { return document.getElementById(id); }
function esc(v) {
  return String(v ?? '').replace(/[&<>"']/g, m => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[m]));
}
function fmtB(b) {
  const n = Number(b) || 0;
  if (n < 1024) return `${n} B`;
  if (n < 1048576) return `${(n / 1024).toFixed(1)} KB`;
  const m = n / 1048576;
  return m >= 1024 ? `${(m / 1024).toFixed(2)} GB` : `${m.toFixed(1)} MB`;
}
function fmtS(b) {
  const n = Number(b) || 0;
  if (S.speedUnit === 'mbps') {
    const bits = n * 8;
    if (bits <= 0) return '0 bit/s';
    if (bits < 1000) return `${Math.round(bits)} bit/s`;
    if (bits < 1000000) return `${(bits / 1000).toFixed(1)} Kbit/s`;
    if (bits < 1000000000) return `${(bits / 1000000).toFixed(2)} Mbit/s`;
    return `${(bits / 1000000000).toFixed(2)} Gbit/s`;
  }
  if (n <= 0) return '0 B/s';
  if (n < 1024) return `${Math.round(n)} B/s`;
  if (n < 1048576) return `${(n / 1024).toFixed(1)} KB/s`;
  if (n < 1073741824) return `${(n / 1048576).toFixed(2)} MB/s`;
  return `${(n / 1073741824).toFixed(2)} GB/s`;
}
function speedLabelFor(unit) { return unit === 'mbs' ? 'MB/s' : 'Mbit/s'; }
function speedLabel() { return speedLabelFor(S.speedUnit); }
function formatMbpsForUnit(m, unit) {
  const n = +m || 0;
  if (n <= 0) return '0';
  if (unit === 'mbs') return (n / 8).toFixed(2).replace(/\.?0+$/, '');
  return String(Math.round(n));
}
function parseToMbpsForUnit(v, unit, minV) {
  const s = String(v ?? '').trim().replace(',', '.');
  if (!s) return 0;
  const n = parseFloat(s);
  if (!isFinite(n) || n < 0) return minV || 0;
  if (unit === 'mbs') {
    if (n === 0) return minV || 0;
    return Math.min(1000, Math.max(minV || 1, Math.round(n * 8)));
  }
  return Math.min(1000, Math.max(minV || 0, Math.round(n)));
}
function fromMbps(m) { return formatMbpsForUnit(m, S.speedUnit); }
function toMbps(v, minV) { return parseToMbpsForUnit(v, S.speedUnit, minV); }
function formatClockTime(ms) {
  if (!ms || ms <= 0) return '—';
  return new Date(ms).toLocaleTimeString(localeTag(), { hour: '2-digit', minute: '2-digit', second: '2-digit' });
}
function fmtN(n) {
  return Math.max(0, Math.floor(Number(n) || 0)).toLocaleString(localeTag());
}
function isViewerDevice(mac, ip = '') {
  const vm = String(S.data?.viewerMac || '').trim().toLowerCase();
  const m = String(mac || '').trim().toLowerCase();
  if (vm && m && vm === m) return true;
  const vip = String(S.data?.viewerIp || '').trim();
  const a = String(ip || '').trim();
  if (vip && vip !== '127.0.0.1' && vip !== '::1' && a && vip === a) return true;
  return false;
}
function formatDurationHuman(sec) {
  const s = Math.max(0, Math.round(Number(sec) || 0));
  if (s >= 3600) {
    const h = Math.floor(s / 3600);
    const m = Math.round((s % 3600) / 60);
    return m > 0 ? L(`${h}h ${m}m`, `${h} sa ${m} dk`, `${h} 小时 ${m} 分`) : L(`${h}h`, `${h} saat`, `${h} 小时`);
  }
  const m = Math.max(1, Math.round(s / 60));
  return L(`${m}m`, `${m} dk`, `${m} 分钟`);
}
function togglePwVis(inputId, btn) {
  const el = g(inputId);
  if (!el || !btn) return;
  const show = el.type === 'password';
  el.type = show ? 'text' : 'password';
  btn.innerHTML = ico(show ? 'eyeOff' : 'eye', 'ico-sm');
  const lbl = show ? L('Hide password', 'Parolayı gizle', '隐藏密码') : L('Show password', 'Parolayı göster', '显示密码');
  btn.title = lbl;
  btn.setAttribute('aria-label', lbl);
}
function pwInputMarkup(id, placeholder, autocomplete, extraAttrs = '', wrapCls = '') {
  const showLbl = L('Show password', 'Parolayı göster', '显示密码');
  return `<div class="pw-wrap ${wrapCls}"><input id="${esc(id)}" type="password" placeholder="${esc(placeholder)}" autocomplete="${esc(autocomplete)}" ${extraAttrs}><button class="pw-eye-btn" type="button" onclick="togglePwVis('${esc(id)}',this)" title="${esc(showLbl)}" aria-label="${esc(showLbl)}">${ico('eye', 'ico-sm')}</button></div>`;
}
function ipv4ToInt(ip) {
  if (!isValidIpv4Str(ip)) return null;
  const p = String(ip).trim().split('.').map(Number);
  return (((p[0] << 24) | (p[1] << 16) | (p[2] << 8) | p[3]) >>> 0);
}
function parseIpv4Cidr(raw) {
  const s = String(raw || '').trim();
  const m = s.match(/^(\d{1,3}(?:\.\d{1,3}){3})\/(\d{1,2})$/);
  if (!m) return null;
  const ipInt = ipv4ToInt(m[1]);
  const prefix = parseInt(m[2], 10);
  if (ipInt === null || prefix < 8 || prefix > 32) return null;
  const maskInt = prefix === 0 ? 0 : ((0xffffffff << (32 - prefix)) >>> 0);
  const netInt = (ipInt & maskInt) >>> 0;
  const bcastInt = (netInt | (~maskInt >>> 0)) >>> 0;
  return { ip: m[1], ipInt, prefix, maskInt, netInt, bcastInt };
}
function portListMatchesPort(rawSpec, targetPort) {
  const tp = Number(targetPort) || 0;
  if (tp <= 0) return false;
  const tokens = String(rawSpec || '').split(/[\s,;]+/).map(x => x.trim()).filter(Boolean);
  for (const tok of tokens) {
    const rm = tok.match(/^(\d{1,5})\s*[:-]\s*(\d{1,5})$/);
    if (rm) {
      const a = parseInt(rm[1], 10), b = parseInt(rm[2], 10);
      if (tp >= Math.min(a, b) && tp <= Math.max(a, b)) return true;
    } else if (/^\d{1,5}$/.test(tok) && parseInt(tok, 10) === tp) {
      return true;
    }
  }
  return false;
}
function downloadBlobFile(filename, content, mime = 'text/plain;charset=utf-8') {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
function formatRelativeLastSeen(ms) {
  if (!ms || ms <= 0) return L('unknown', 'bilinmiyor', '未知');
  const now = Date.now();
  const diff = now - ms;
  if (diff >= 0 && diff < 60_000) return L('just now', 'az önce', '刚刚');
  const d = new Date(ms);
  const t = new Date(now);
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  const dStart = new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
  const tStart = new Date(t.getFullYear(), t.getMonth(), t.getDate()).getTime();
  const dayDiff = Math.round((tStart - dStart) / 86_400_000);
  if (dayDiff === 0) return L(`Today ${hh}:${mm}`, `Bugün ${hh}:${mm}`, `今天 ${hh}:${mm}`);
  if (dayDiff === 1) return L(`Yesterday ${hh}:${mm}`, `Dün ${hh}:${mm}`, `昨天 ${hh}:${mm}`);
  if (dayDiff >= 2 && dayDiff <= 6) return L(`${dayDiff}d ago`, `${dayDiff} gün önce`, `${dayDiff} 天前`);
  return d.toLocaleDateString(localeTag(), { day: 'numeric', month: 'short' }) + ` ${hh}:${mm}`;
}
function formatCountdown(sec) {
  const s = Math.max(0, Math.floor(sec));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const r = s % 60;
  const pad = x => String(x).padStart(2, '0');
  return h > 0 ? `${h}:${pad(m)}:${pad(r)}` : `${m}:${pad(r)}`;
}
function parseDomainLines(raw) {
  return String(raw || '').split(/[,;\s\n]+/).map(x => x.trim().toLowerCase().replace(/^\*\./, '').replace(/^\.+|\.+$/g, '')).filter(Boolean);
}
function parseLocalRecordLines(raw) {
  return String(raw || '').split('\n').map(l => l.trim()).filter(Boolean).map(l => {
    const p = l.split(/[\s=]+/);
    return p.length >= 2 ? { domain: p[0].toLowerCase(), ipv4: p[1] } : null;
  }).filter(Boolean);
}
function dismissToast() {
  const t = g('toast');
  if (!t) return;
  clearTimeout(t._id);
  t._actionable = false;
  t.style.display = 'none';
}
function toast(msg, isErr = false, opts = null) {
  const t = g('toast');
  if (!t) return;
  const isActionable = !!(opts && opts.actionLabel && typeof opts.onAction === 'function');
  if (!isActionable && !isErr && t._actionable && t.style.display !== 'none') {
    return;
  }
  clearTimeout(t._id);
  if (isActionable) {
    t._actionable = true;
    const msgSpan = document.createElement('span');
    msgSpan.className = 'm3-snackbar-msg';
    msgSpan.textContent = msg;
    const actBtn = document.createElement('button');
    actBtn.type = 'button';
    actBtn.className = 'm3-snackbar-action';
    actBtn.textContent = opts.actionLabel;
    actBtn.addEventListener('click', () => {
      dismissToast();
      opts.onAction();
    });
    const closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.className = 'm3-snackbar-close';
    closeBtn.setAttribute('aria-label', L('Dismiss', 'Kapat', '关闭'));
    closeBtn.innerHTML = ico('close', 'ico-sm');
    closeBtn.addEventListener('click', dismissToast);
    t.replaceChildren(msgSpan, actBtn, closeBtn);
    t.className = 'm3-snackbar actionable' + (isErr ? ' err' : '');
    t.style.display = 'inline-flex';
    if (opts.durationMs && opts.durationMs > 0) {
      t._id = setTimeout(dismissToast, opts.durationMs);
    }
    return;
  }
  t._actionable = false;
  t.textContent = msg;
  t.className = 'm3-snackbar' + (isErr ? ' err' : '');
  t.style.display = 'inline-flex';
  t._id = setTimeout(dismissToast, (opts && opts.durationMs) || 4500);
}
function copyText(text, label) {
  const lbl = label || L('Copied', 'Kopyalandı', '已复制');
  if (navigator.clipboard && window.isSecureContext) {
    navigator.clipboard.writeText(text).then(() => toast(lbl)).catch(() => fallbackCopy(text, lbl));
  } else {
    fallbackCopy(text, lbl);
  }
}
function fallbackCopy(text, label) {
  const ta = document.createElement('textarea');
  ta.value = text;
  ta.style.position = 'fixed';
  ta.style.opacity = '0';
  document.body.appendChild(ta);
  ta.select();
  try { document.execCommand('copy'); toast(label); } catch (_) { toast(L('Copy failed', 'Kopyalanamadı', '复制失败'), true); }
  document.body.removeChild(ta);
}
function applyTheme(t) {
  S.theme = t;
  try { localStorage.setItem('pr_theme', t); } catch (_) {}
  document.documentElement.setAttribute('data-theme', t);
  const btn = g('theme-btn');
  if (btn) {
    const nextIcon = t === 'light' ? 'sun' : (t === 'dark' ? 'moon' : 'autoTheme');
    const lbl = L(`Theme: ${t === 'light' ? 'Light' : (t === 'dark' ? 'Dark' : 'System')}`, `Tema: ${t === 'light' ? 'Açık' : (t === 'dark' ? 'Koyu' : 'Sistem')}`, `主题：${t === 'light' ? '浅色' : (t === 'dark' ? '深色' : '跟随系统')}`);
    btn.innerHTML = ico(nextIcon);
    btn.title = lbl;
    btn.setAttribute('aria-label', lbl);
  }
}
function cycleTheme() {
  const order = ['system', 'dark', 'light'];
  const next = order[(order.indexOf(S.theme) + 1) % order.length];
  applyTheme(next);
}
function langToggleMarkup() {
  const lang = getLang();
  const label = lang === 'zh' ? '中文' : (lang === 'tr' ? 'TR' : 'EN');
  const title = L('Switch language', 'Dili değiştir', '切换语言');
  return `<button class="lang-toggle-btn" id="lang-btn" type="button" onclick="onToggleLang()" title="${esc(title)}" aria-label="${esc(title)}">${label}</button>`;
}
function m3CheckRow(id, checked, bodyHtml, extraAttrs = '') {
  return `<label class="m3-check-row"><input id="${esc(id)}" type="checkbox" ${checked ? 'checked' : ''} ${extraAttrs}><span class="m3-check-box" aria-hidden="true"></span><div class="col-sm" style="gap:2px;flex:1;min-width:0">${bodyHtml}</div></label>`;
}
function onToggleLang() {
  toggleLang();
  S.alertsData = null;
  S.alertsSeq = (S.alertsSeq || 0) + 1;
  S.alertsBusy = false;
  if (S.auth?.authenticated && S.shellMounted && S.data) {
    updateChrome();
    renderPage();
    renderSheet();
    renderCustomDialog();
    if (S.page === 'system') loadAlerts();
  } else {
    renderLogin();
  }
}

/* API */
async function api(url, body) {
  const opt = body === undefined
    ? { credentials: 'same-origin', headers: { 'X-Lang': getLang() } }
    : {
      method: 'POST',
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': S.csrf || '', 'X-Lang': getLang() },
      body: JSON.stringify(body),
    };
  const r = await fetch(url, opt);
  const text = await r.text();
  let j = {};
  try { j = JSON.parse(text); } catch (_) {}
  if (r.status === 401 && url !== '/api/login') {
    S.auth = { authenticated: false, passwordConfigured: true };
    S.data = null;
    S.shellMounted = false;
    stopAllTimers();
    renderLogin();
    throw new Error(j.error || L('Session expired', 'Oturum sona erdi', '会话已过期'));
  }
  if (!r.ok || j.ok === false) throw new Error(j.error || j.message || L('Operation failed', 'İşlem başarısız', '操作失败'));
  return j;
}
async function act(url, body, okMsg, toastOpts = null) {
  try {
    const r = await api(url, body);
    const msg = toastOpts ? (okMsg || r.message || L('Updated', 'Güncellendi', '已更新')) : (r.message || okMsg || L('Updated', 'Güncellendi', '已更新'));
    toast(msg, false, toastOpts);
    await refresh(false, true);
    return r;
  } catch (e) {
    toast(e.message, true);
    return null;
  }
}

/* Timers */
function stopAllTimers() {
  if (S.pollTimer) { clearInterval(S.pollTimer); S.pollTimer = null; }
  if (S.countdownTimer) { clearInterval(S.countdownTimer); S.countdownTimer = null; }
  if (S.ctAutoTimer) { clearInterval(S.ctAutoTimer); S.ctAutoTimer = null; }
}
function startTimers() {
  stopAllTimers();
  S.pollTimer = setInterval(() => {
    refresh(false, false);
  }, 2000);
  S.countdownTimer = setInterval(tickCountdowns, 1000);
}
function tickCountdowns() {
  const nowSec = Math.floor(Date.now() / 1000);
  document.querySelectorAll('[data-l2-until]').forEach(el => {
    const until = Number(el.getAttribute('data-l2-until')) || 0;
    const rem = until - nowSec;
    if (rem > 0) {
      const prefix = el.getAttribute('data-l2-prefix') || '';
      el.textContent = prefix + formatCountdown(rem);
    } else if (el.textContent !== '') {
      el.textContent = '';
      if (S.sheetMac || S.page === 'clients') refresh(false, true);
    }
  });
}
function toggleCtAuto(checked) {
  S.ctAuto = checked;
  if (S.ctAutoTimer) { clearInterval(S.ctAutoTimer); S.ctAutoTimer = null; }
  if (checked && S.page === 'tools') {
    loadConntrack();
    S.ctAutoTimer = setInterval(() => {
      if (S.page === 'tools' && !S.ctBusy) loadConntrack();
    }, 3000);
  }
}

/* State & Polling */
function recordLiveSample(d) {
  const hs = d.hotspotTraffic || {};
  const wan = d.wanTraffic || {};
  S.liveHistory.push({
    ts: Date.now(),
    hsDl: Number(hs.downloadSpeedBps) || 0,
    hsUl: Number(hs.uploadSpeedBps) || 0,
    wanDl: Number(wan.downloadSpeedBps) || 0,
    wanUl: Number(wan.uploadSpeedBps) || 0,
  });
  if (S.liveHistory.length > 60) S.liveHistory.shift();
}
function hasFocusedFormControl() {
  if (selMenu || grpTplMenu) return true;
  const el = document.activeElement;
  if (!el) return false;
  const tag = el.tagName;
  return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT';
}
let lastModalTrigger = null;
function rememberModalTrigger() {
  const el = document.activeElement;
  if (el && el !== document.body && el !== document.documentElement) {
    lastModalTrigger = el;
  }
}
function restoreModalTriggerFocus() {
  const el = lastModalTrigger;
  lastModalTrigger = null;
  if (el && el.isConnected && typeof el.focus === 'function') {
    requestAnimationFrame(() => el.focus({ preventScroll: true }));
  }
}
function getFocusableElements(container) {
  if (!container) return [];
  return [...container.querySelectorAll('a[href], button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex="-1"])')]
    .filter(el => !el.hidden && el.offsetParent !== null);
}
function focusFirstInModal(container) {
  if (!container) return;
  requestAnimationFrame(() => {
    if (container.contains(document.activeElement)) return;
    const focusables = getFocusableElements(container);
    const target = focusables.find(el => !el.classList.contains('drawer-close-btn') && el.getAttribute('aria-label') !== L('Close', 'Kapat', '关闭')) || focusables[0];
    target?.focus({ preventScroll: true });
  });
}
function capturePageFocus(container) {
  const active = document.activeElement;
  if (!container || !active || active === document.body || !container.contains(active)) return null;
  if (active.id) return { id: active.id };
  const focusKey = active.getAttribute('data-focus-key') || '';
  if (focusKey) return { focusKey };
  const onclick = active.getAttribute('onclick') || '';
  const href = active.getAttribute('href') || '';
  const tag = active.tagName;
  if (onclick || href) return { tag, onclick, href };
  return null;
}
function restorePageFocus(container, desc) {
  if (!container || !desc) return;
  if (desc.id) {
    g(desc.id)?.focus({ preventScroll: true });
    return;
  }
  if (desc.focusKey) {
    const keyed = container.querySelector(`[data-focus-key="${CSS.escape ? CSS.escape(desc.focusKey) : desc.focusKey}"]`);
    keyed?.focus({ preventScroll: true });
    return;
  }
  const candidates = container.querySelectorAll(desc.tag || 'button');
  for (const c of candidates) {
    if (desc.onclick && c.getAttribute('onclick') === desc.onclick) {
      c.focus({ preventScroll: true });
      return;
    }
    if (desc.href && c.getAttribute('href') === desc.href) {
      c.focus({ preventScroll: true });
      return;
    }
  }
}
async function refresh(scan, forceRender = false) {
  try {
    const d = await api(scan ? '/api/scan' : '/api/state', scan ? {} : undefined);
    S.data = d;
    recordLiveSample(d);
    if (!S.shellMounted) {
      mountShell();
    } else {
      updateChrome();
    }
    const autoSafePage = S.page === 'overview' || S.page === 'clients';
    if (forceRender || (autoSafePage && !hasFocusedFormControl() && !S.customDialog)) {
      renderPage();
      if (S.sheetMac && forceRender) renderSheet();
      else if (S.sheetMac) updateSheetLiveMetrics();
    }
    if (scan) toast(L('Network scan completed', 'Ağ taraması tamamlandı', '网络扫描完成'));
  } catch (e) {
    if (scan) toast(e.message, true);
  }
}

/* Navigation & Auth */
async function init() {
  setLang(getLang());
  applyTheme(S.theme);
  try {
    const a = await api('/api/auth');
    S.auth = a;
    S.csrf = a.csrfToken || null;
    if (a.authenticated) {
      await refresh(false, true);
      startTimers();
    } else {
      renderLogin();
    }
  } catch (e) {
    S.auth = { authenticated: false, passwordConfigured: true };
    renderLogin();
    toast(e.message || L('Connection failed', 'Bağlantı kurulamadı', '连接失败'), true);
  }
}
async function setupPassword(e) {
  e.preventDefault();
  const pw = g('pw_new')?.value || '';
  const confirmPw = g('pw_confirm')?.value || '';
  if (pw.length < 6) { toast(L('Password must be at least 6 characters.', 'Parola en az 6 karakter olmalı.', '密码至少需要 6 个字符。'), true); return; }
  if (pw !== confirmPw) { toast(L('Passwords do not match.', 'Parolalar eşleşmiyor.', '两次输入的密码不一致。'), true); return; }
  try {
    const r = await api('/api/setup', { password: pw });
    S.csrf = r.csrfToken;
    S.auth.authenticated = true;
    S.auth.passwordConfigured = true;
    toast(L('Admin password created.', 'Yönetici parolası oluşturuldu.', '管理员密码已创建。'));
    await refresh(false, true);
    startTimers();
  } catch (err) {
    toast(err.message, true);
  }
}
async function changeWebPassword() {
  const cur = g('wp_cur_pw')?.value || '';
  const pw = g('wp_new_pw')?.value || '';
  const confirmPw = g('wp_confirm_pw')?.value || '';
  if (!cur) { toast(L('Enter your current password.', 'Mevcut parolanızı girin.', '请输入当前密码。'), true); return; }
  if (pw.length < 6) { toast(L('New password must be at least 6 characters.', 'Yeni parola en az 6 karakter olmalı.', '新密码至少需要 6 个字符。'), true); return; }
  if (pw !== confirmPw) { toast(L('New passwords do not match.', 'Yeni parolalar eşleşmiyor.', '两次输入的新密码不一致。'), true); return; }
  const r = await act('/api/webpanel/password', { currentPassword: cur, newPassword: pw }, L('Web panel password updated.', 'Web paneli parolası güncellendi.', 'Web 面板密码已更新。'));
  if (r) {
    if (g('wp_cur_pw')) g('wp_cur_pw').value = '';
    if (g('wp_new_pw')) g('wp_new_pw').value = '';
    if (g('wp_confirm_pw')) g('wp_confirm_pw').value = '';
  }
}
async function login(e) {
  e.preventDefault();
  const pw = g('pw')?.value || '';
  try {
    const r = await api('/api/login', { password: pw });
    S.csrf = r.csrfToken;
    S.auth.authenticated = true;
    await refresh(false, true);
    startTimers();
  } catch (err) {
    toast(err.message, true);
  }
}
async function logout() {
  try { await api('/api/logout', {}); } catch (_) {}
  S.auth = { authenticated: false, passwordConfigured: true };
  S.data = null;
  S.sheetMac = null;
  S.customDialog = null;
  S.shellMounted = false;
  stopAllTimers();
  renderSheet();
  renderCustomDialog();
  renderLogin();
}
function setPage(id) {
  S.page = id;
  S.drawerOpen = false;
  lastModalTrigger = null;
  const rail = g('nav-rail');
  const scrim = g('drawer-scrim');
  if (rail) rail.classList.remove('open');
  if (scrim) scrim.classList.remove('open');
  if (id !== 'tools' && S.ctAutoTimer) {
    clearInterval(S.ctAutoTimer);
    S.ctAutoTimer = null;
  }
  if (id === 'tools' && S.ctAuto && !S.ctAutoTimer) {
    S.ctAutoTimer = setInterval(() => { if (S.page === 'tools' && !S.ctBusy) loadConntrack(); }, 3000);
  }
  if (id !== 'wifi') { S.radioBandDraft = null; S.radioBwDraft = null; S.portalDraft = null; }
  if (id !== 'security') { S.dnsDraftMode = null; S.dnsFormDraft = null; S.editFwIdx = null; }
  if (id !== 'routing') { S.editDhcpIdx = null; S.editPfIdx = null; S.editSrIdx = null; S.wgRoleDraft = null; }
  if (id !== 'tools') { S.ttlDraft = null; }
  if (id !== 'system') { S.alertDraft = null; }
  if (id === 'security' && !S.dnsLog) loadDnsLog();
  if (id === 'tools' && !S.ctData) loadConntrack();
  if (id === 'system' && !S.alertsData) loadAlerts();
  updateChrome();
  renderPage();
  window.scrollTo({ top: 0, behavior: 'instant' });
}
function toggleDrawer(open) {
  if (open && !S.drawerOpen) rememberModalTrigger();
  const wasOpen = S.drawerOpen;
  S.drawerOpen = open;
  const rail = g('nav-rail');
  rail?.classList.toggle('open', open);
  g('drawer-scrim')?.classList.toggle('open', open);
  if (open && rail) focusFirstInModal(rail);
  else if (!open && wasOpen) restoreModalTriggerFocus();
  syncNavToggleButton();
}
function syncNavToggleButton() {
  const navToggle = g('nav-toggle-btn');
  if (!navToggle) return;
  const isExpanded = window.innerWidth < 840 ? !!S.drawerOpen : !S.railCollapsed;
  navToggle.setAttribute('aria-expanded', isExpanded ? 'true' : 'false');
  navToggle.innerHTML = ico(isExpanded ? 'menuOpen' : 'menu');
}
function toggleNav() {
  if (window.innerWidth < 840) {
    toggleDrawer(!S.drawerOpen);
  } else {
    S.railCollapsed = !S.railCollapsed;
    try { localStorage.setItem('pr_rail_collapsed', S.railCollapsed ? '1' : '0'); } catch (_) {}
    g('nav-rail')?.classList.toggle('collapsed', S.railCollapsed);
    syncNavToggleButton();
  }
}

/* Login View */
function renderLogin() {
  const root = g('app');
  const ip = S.auth?.hotspotIp || '';
  const pwdConfigured = S.auth ? S.auth.passwordConfigured : true;
  root.className = '';
  root.innerHTML = `
  <div class="login-shell">
    <div class="login-card">
      <div class="login-brand">
        <div class="brand-mark">${ico('router', 'ico-lg')}</div>
        <h1 class="m3-title-lg" style="font-size:24px">Pocket Router</h1>
        <div class="mut">${L('Local Hotspot Management Console', 'Hotspot Yerel Yönetim Konsolu', '本地热点管理控制台')}</div>
        ${ip ? `<span class="m3-pill pri tnum">${esc(ip)}</span>` : ''}
      </div>
      ${!pwdConfigured ? `
        <form onsubmit="setupPassword(event)" class="col">
          <div class="m3-inline-banner">
            <div>${L('First-time setup: create an admin password for the web panel (at least 6 characters).', 'İlk kurulum: Web paneli için yönetici parolası belirleyin (en az 6 karakter).', '首次设置：请为 Web 面板创建管理员密码（至少 6 个字符）。')}</div>
          </div>
          <div class="field">
            <label for="pw_new">${L('New Admin Password', 'Yeni Yönetici Parolası', '新管理员密码')}</label>
            ${pwInputMarkup('pw_new', L('At least 6 characters', 'En az 6 karakter', '至少 6 个字符'), 'new-password', 'minlength="6" required autofocus')}
          </div>
          <div class="field">
            <label for="pw_confirm">${L('Confirm Password', 'Parolayı Doğrula', '确认密码')}</label>
            ${pwInputMarkup('pw_confirm', L('Re-enter password', 'Parolayı tekrar girin', '再次输入密码'), 'new-password', 'minlength="6" required')}
          </div>
          <button type="submit" class="m3-btn" style="width:100%;padding:12px">${ico('lock', 'ico-sm')} ${L('Create Password & Sign In', 'Parola Oluştur ve Gir', '创建密码并登录')}</button>
        </form>
      ` : `
        <form onsubmit="login(event)" class="col">
          <div class="field">
            <label for="pw">${L('Admin Password', 'Yönetici Parolası', '管理员密码')}</label>
            ${pwInputMarkup('pw', L('Enter your password', 'Parolanızı girin', '输入密码'), 'current-password', 'required autofocus')}
          </div>
          <button type="submit" class="m3-btn" style="width:100%;padding:12px">${ico('lock', 'ico-sm')} ${L('Sign In', 'Oturum Aç', '登录')}</button>
        </form>
      `}
      <div class="row between sm mut" style="border-top:1px solid var(--md-outline-variant);padding-top:12px">
        <span>${L('Hotspot LAN Only', 'Yalnızca Hotspot LAN', '仅热点局域网')}</span>
        <div class="row" style="gap:6px">
          ${langToggleMarkup()}
          <button class="m3-icon-btn" id="theme-btn" type="button" onclick="cycleTheme()" title="${esc(L('Toggle theme', 'Tema değiştir', '切换主题'))}" aria-label="${esc(L('Toggle theme', 'Tema değiştir', '切换主题'))}">${ico(S.theme === 'light' ? 'sun' : (S.theme === 'dark' ? 'moon' : 'autoTheme'))}</button>
        </div>
      </div>
    </div>
  </div>`;
}

/* App Shell */
function mountShell() {
  const root = g('app');
  root.className = '';
  root.innerHTML = `
  <div class="app-shell">
    <div id="drawer-scrim" class="drawer-scrim" onclick="toggleDrawer(false)"></div>
    <aside id="nav-rail" class="nav-rail${S.railCollapsed ? ' collapsed' : ''}" aria-label="${esc(L('Main menu', 'Ana menü', '主菜单'))}">
      <div class="rail-brand">
        <div class="brand-mark sm">${ico('router')}</div>
        <div class="rail-brand-text" style="min-width:0">
          <div class="rail-brand-title">Pocket Router</div>
          <div class="rail-brand-sub" id="rail-sub">${L('Hotspot LAN', 'Hotspot LAN', '热点局域网')}</div>
        </div>
        <button id="rail-close-btn" class="m3-icon-btn drawer-close-btn" type="button" onclick="toggleDrawer(false)" title="${esc(L('Close menu', 'Menüyü kapat', '关闭菜单'))}" aria-label="${esc(L('Close menu', 'Menüyü kapat', '关闭菜单'))}">${ico('close')}</button>
      </div>
      <nav class="rail-nav" id="rail-nav"></nav>
      <div class="rail-footer" id="rail-footer">
        <div class="rail-utility-row">
          ${langToggleMarkup()}
          <button class="m3-icon-btn" id="theme-btn" type="button" onclick="cycleTheme()" title="${esc(L('Theme', 'Tema', '主题'))}" aria-label="${esc(L('Theme', 'Tema', '主题'))}">${ico(S.theme === 'light' ? 'sun' : (S.theme === 'dark' ? 'moon' : 'autoTheme'))}</button>
          <button id="logout-btn" class="m3-icon-btn" type="button" onclick="logout()" title="${esc(L('Sign out', 'Çıkış yap', '退出登录'))}" aria-label="${esc(L('Sign out', 'Çıkış', '退出登录'))}">${ico('logout')}</button>
        </div>
        <div id="rail-status" class="col-sm" style="gap:8px"></div>
      </div>
    </aside>
    <div class="main-col">
      <header class="top-bar" id="top-bar">
        <button id="nav-toggle-btn" class="m3-icon-btn" type="button" onclick="toggleNav()" aria-label="${esc(L('Toggle navigation', 'Yan menüyü aç/kapat', '切换导航'))}" title="${esc(L('Toggle navigation', 'Yan menüyü aç/kapat', '切换导航'))}">${ico('menu')}</button>
        <div class="topbar-title-wrap">
          <h1 class="topbar-title" id="topbar-title">${L('Overview', 'Genel Bakış', '概览')}</h1>
          <div class="topbar-sub tnum" id="topbar-sub"></div>
        </div>
        <div class="topbar-actions">
          <span id="topbar-tls"></span>
          <button id="topbar-scan-btn" class="m3-btn tonal sm" type="button" onclick="refresh(true)" aria-label="${esc(L('Scan', 'Tara', '扫描'))}" title="${esc(L('Scan', 'Tara', '扫描'))}">${ico('refresh', 'ico-sm')}<span id="topbar-scan-label" class="hide-xs">${L('Scan', 'Tara', '扫描')}</span></button>
        </div>
      </header>
      <main id="page-content" class="page-content"></main>
    </div>
  </div>`;
  S.shellMounted = true;
  g('top-bar')?.classList.toggle('scrolled', window.scrollY > 4);
  updateChrome();
  renderPage();
}

function getClientCounts() {
  const clients = S.data?.clients || [];
  let online = 0, offline = 0, blocked = 0, limited = 0, attention = 0;
  for (const c of clients) {
    if (c.presenceKnown !== false && c.isOnline) online++;
    else if (c.presenceKnown !== false) offline++;
    const isBlk = !!c.blocked || !!c.isTimedBlocked || c.activeReason === 'schedule_block' || c.activeReason === 'group_schedule_block' || (c.quota && c.quota.exhausted && c.quota.action === 'block');
    if (isBlk) blocked++;
    if (c.autoBlocked || c.activeReason === 'unknown_client') attention++;
    if (c.rateLimit || c.quota || c.rules?.schedule?.enabled) limited++;
  }
  return { total: clients.length, online, offline, blocked, limited, attention };
}

function updateChrome() {
  const d = S.data;
  if (!d) return;
  const counts = getClientCounts();
  const navItems = getNavItems();
  const activeNav = navItems.find(n => n.id === S.page) || navItems[0];
  const hs = d.hotspot;
  const rail = g('nav-rail');
  if (rail) rail.setAttribute('aria-label', L('Main menu', 'Ana menü', '主菜单'));
  const railClose = g('rail-close-btn');
  if (railClose) {
    const ct = L('Close menu', 'Menüyü kapat', '关闭菜单');
    railClose.setAttribute('aria-label', ct);
    railClose.title = ct;
  }
  const navToggle = g('nav-toggle-btn');
  if (navToggle) {
    const t = L('Toggle navigation', 'Yan menüyü aç/kapat', '切换导航');
    navToggle.setAttribute('aria-label', t);
    navToggle.title = t;
    syncNavToggleButton();
  }
  const langBtn = g('lang-btn');
  if (langBtn) {
    const title = L('Switch language', 'Dili değiştir', '切换语言');
    const lang = getLang();
    langBtn.textContent = lang === 'zh' ? '中文' : (lang === 'tr' ? 'TR' : 'EN');
    langBtn.title = title;
    langBtn.setAttribute('aria-label', title);
  }
  const themeBtn = g('theme-btn');
  if (themeBtn) {
    const tLabel = L(`Theme: ${S.theme === 'light' ? 'Light' : (S.theme === 'dark' ? 'Dark' : 'System')}`, `Tema: ${S.theme === 'light' ? 'Açık' : (S.theme === 'dark' ? 'Koyu' : 'Sistem')}`, `主题：${S.theme === 'light' ? '浅色' : (S.theme === 'dark' ? '深色' : '跟随系统')}`);
    themeBtn.title = tLabel;
    themeBtn.setAttribute('aria-label', tLabel);
  }
  const scanBtn = g('topbar-scan-btn');
  const scanText = L('Scan', 'Tara', '扫描');
  if (scanBtn) {
    scanBtn.setAttribute('aria-label', scanText);
    scanBtn.title = scanText;
  }
  const scanLbl = g('topbar-scan-label');
  if (scanLbl) scanLbl.textContent = scanText;
  const logoutBtn = g('logout-btn');
  if (logoutBtn) {
    logoutBtn.title = L('Sign out', 'Çıkış yap', '退出登录');
    logoutBtn.setAttribute('aria-label', L('Sign out', 'Çıkış', '退出登录'));
  }
  const railSub = g('rail-sub');
  if (railSub) {
    const railParts = hs?.ssid ? [hs.ssid, d.hotspotInterface] : [d.hotspotInterface, d.hotspotIp];
    railSub.textContent = railParts.filter(Boolean).join(' · ') || L('Hotspot inactive', 'Hotspot pasif', '热点未启用');
  }
  const railNav = g('rail-nav');
  if (railNav) {
    railNav.innerHTML = navItems.map(n => {
      const active = S.page === n.id;
      const badgeVal = n.badge ? (counts.attention > 0 ? counts.attention : counts.online) : 0;
      const badgeAlert = n.badge && counts.attention > 0;
      return `
      <button class="rail-item ${active ? 'active' : ''}" type="button" aria-current="${active ? 'page' : 'false'}" title="${esc(n.label)}" onclick="setPage('${n.id}')">
        <span class="rail-ind">${ico(active ? n.icon : (n.iconOut || n.icon))}${badgeVal > 0 ? `<span class="rail-ind-badge${badgeAlert ? ' alert' : ''} tnum">${badgeVal > 99 ? '99+' : badgeVal}</span>` : ''}</span>
        <span class="rail-item-label">${esc(n.label)}</span>
        <span class="rail-item-short-label">${esc(n.shortLabel || n.label)}</span>
        ${badgeVal > 0 ? `<span class="rail-badge${badgeAlert ? ' alert' : ''} tnum">${badgeVal > 999 ? '999+' : badgeVal}</span>` : ''}
      </button>`;
    }).join('');
  }
  const cm = d.coreModule;
  const railStatus = g('rail-status');
  if (railStatus) {
    const pocketdText = `pocketd ${cm?.pocketdRunning ? L('running', 'çalışıyor', '运行中') : L('stopped', 'kapalı', '已停止')}`;
    const wanText = `WAN: ${d.upstreamInterface || L('Auto', 'Otomatik', '自动')}`;
    railStatus.innerHTML = `
      <div class="rail-status-row" title="${esc(pocketdText)}"><span class="status-dot ${cm?.pocketdRunning ? 'ok' : 'err'}"></span><span class="rail-status-text">${esc(pocketdText)}</span></div>
      <div class="rail-status-row" title="${esc(wanText)}"><span class="status-dot ${d.upstreamInterface ? 'ok' : 'warn'}"></span><span class="rail-status-text">${esc(wanText)}</span></div>
    `;
  }
  const titleEl = g('topbar-title');
  if (titleEl) titleEl.textContent = activeNav.label;
  const subEl = g('topbar-sub');
  if (subEl) {
    const hsLabel = [d.hotspotInterface, d.hotspotIp ? `(${d.hotspotIp})` : ''].filter(Boolean).join(' ');
    subEl.textContent = [hs?.ssid, hsLabel, d.scannedAt ? `${L('Last scan', 'Son tarama', '上次扫描')} ${d.scannedAt}` : ''].filter(Boolean).join(' · ');
  }
  const tlsEl = g('topbar-tls');
  if (tlsEl) tlsEl.innerHTML = S.auth?.tlsEnabled ? `<a class="m3-pill ok" href="/cert.pem" style="text-decoration:none" title="${esc(L('Download public TLS certificate', 'Açık TLS sertifikasını indir', '下载公共 TLS 证书'))}">HTTPS</a>` : '';
  if (S.page === 'system') updateHotspotBootLiveElements(d);
}

function renderPage() {
  const el = g('page-content');
  if (!el || !S.data) return;
  const prevFocus = capturePageFocus(el);
  switch (S.page) {
    case 'overview': el.innerHTML = renderOverviewPage(S.data); break;
    case 'clients': el.innerHTML = renderClientsPage(S.data); break;
    case 'wifi': el.innerHTML = renderWifiPage(S.data); break;
    case 'security': el.innerHTML = renderSecurityPage(S.data); break;
    case 'routing': el.innerHTML = renderRoutingPage(S.data); break;
    case 'qos': el.innerHTML = renderQosPage(S.data); break;
    case 'tools': el.innerHTML = renderToolsPage(S.data); break;
    case 'system': el.innerHTML = renderSystemPage(S.data); break;
    default: el.innerHTML = renderOverviewPage(S.data);
  }
  restorePageFocus(el, prevFocus);
  tickCountdowns();
}

/* ==================== PAGE 1: OVERVIEW ==================== */
function buildLiveSvg(mode) {
  const pts = S.liveHistory;
  const W = 640, H = 148, padTop = 12, padBot = 8;
  if (pts.length < 2) {
    return `<div class="empty-state" style="padding:26px"><div>${L('Collecting live traffic samples…', 'Canlı trafik örnekleri toplanıyor…', '正在采集实时流量样本…')}</div></div>`;
  }
  const vals = pts.map(p => mode === 'wan' ? { dl: p.wanDl, ul: p.wanUl } : { dl: p.hsDl, ul: p.hsUl });
  const maxY = Math.max(1024, ...vals.map(v => Math.max(v.dl, v.ul)));
  const stepX = W / Math.max(1, vals.length - 1);
  const yOf = v => H - padBot - ((v / maxY) * (H - padTop - padBot));
  const dlLine = vals.map((v, i) => `${(i * stepX).toFixed(1)},${yOf(v.dl).toFixed(1)}`).join(' ');
  const ulLine = vals.map((v, i) => `${(i * stepX).toFixed(1)},${yOf(v.ul).toFixed(1)}`).join(' ');
  const dlArea = `0,${H - padBot} ${dlLine} ${((vals.length - 1) * stepX).toFixed(1)},${H - padBot}`;
  return `<div class="live-chart-wrap">
    <svg class="live-svg" viewBox="0 0 ${W} ${H}" preserveAspectRatio="none" role="img" aria-label="${esc(L(`Live traffic chart, scale peak ${fmtS(maxY)}`, `Canlı trafik grafiği, ölçek tavanı ${fmtS(maxY)}`, `实时流量图表，刻度峰值 ${fmtS(maxY)}`))}">
      <line x1="0" y1="${padTop}" x2="${W}" y2="${padTop}" stroke="var(--md-outline-variant)" stroke-dasharray="4 4" stroke-opacity="0.45" vector-effect="non-scaling-stroke"/>
      <line x1="0" y1="${(H / 2).toFixed(1)}" x2="${W}" y2="${(H / 2).toFixed(1)}" stroke="var(--md-outline-variant)" stroke-dasharray="4 4" stroke-opacity="0.35" vector-effect="non-scaling-stroke"/>
      <polygon points="${dlArea}" fill="var(--md-primary)" fill-opacity="0.16"/>
      <polyline points="${dlLine}" fill="none" stroke="var(--md-primary)" stroke-width="2.2" stroke-linejoin="round" stroke-linecap="round" vector-effect="non-scaling-stroke"/>
      <polyline points="${ulLine}" fill="none" stroke="var(--md-tertiary)" stroke-width="1.8" stroke-linejoin="round" stroke-linecap="round" stroke-opacity="0.9" vector-effect="non-scaling-stroke"/>
    </svg>
    <span class="live-y-label top tnum" aria-hidden="true">${esc(fmtS(maxY))}</span>
    <span class="live-y-label mid tnum" aria-hidden="true">${esc(fmtS(maxY / 2))}</span>
  </div>`;
}

function formatUptime(sec) {
  const s = Math.max(0, Math.floor(Number(sec) || 0));
  const d = Math.floor(s / 86400);
  const h = Math.floor((s % 86400) / 3600);
  const m = Math.floor((s % 3600) / 60);
  if (d > 0) return L(`${d}d ${h}h`, `${d}g ${h}sa`, `${d} 天 ${h} 小时`);
  if (h > 0) return L(`${h}h ${m}m`, `${h} sa ${m} dk`, `${h} 小时 ${m} 分`);
  return L(`${m}m`, `${m} dk`, `${m} 分钟`);
}
function batteryStatusLabel(st) {
  switch (st) {
    case 'charging': return L('Charging', 'Şarj oluyor', '充电中');
    case 'discharging': return L('Discharging', 'Pilde', '放电中');
    case 'full': return L('Full', 'Dolu', '已充满');
    case 'not_charging': return L('Not charging', 'Şarj olmuyor', '未充电');
    default: return L('Unknown', 'Bilinmiyor', '未知');
  }
}
function thermalStatusLabel(st) {
  switch (st) {
    case 'critical': return L('Critical', 'Kritik', '危急');
    case 'hot': return L('Hot', 'Sıcak', '偏热');
    case 'warm': return L('Warm', 'Ilık', '微热');
    default: return L('Normal', 'Normal', '正常');
  }
}
function signalQualityLabel(q) {
  switch (q) {
    case 'excellent': return L('Excellent', 'Mükemmel', '极佳');
    case 'good': return L('Good', 'İyi', '良好');
    case 'fair': return L('Fair', 'Orta', '一般');
    case 'poor': return L('Poor', 'Zayıf', '较差');
    default: return '';
  }
}
function hasDeviceHealth(dh) {
  return Boolean(dh && (dh.battery?.available || dh.thermal?.available || dh.cellular?.available));
}
function toggleHealthDetail() {
  S.healthDetailOpen = !S.healthDetailOpen;
  renderPage();
}
function renderOverviewHealthStrip(dh) {
  if (!hasDeviceHealth(dh)) return '';
  const bat = dh.battery || {};
  const th = dh.thermal || {};
  const cell = dh.cellular || {};
  const items = [];

  if (bat.available) {
    const hasBatLevel = bat.hasLevel !== undefined ? !!bat.hasLevel : !!bat.available;
    const batLow = hasBatLevel && bat.level <= 20 && bat.status !== 'charging';
    const batIconColor = batLow ? 'var(--md-error)' : (bat.status === 'charging' ? 'var(--md-primary)' : 'var(--md-on-surface-variant)');
    const batValue = hasBatLevel ? `${esc(bat.level)}%` : '—';
    items.push(`<span class="topo-health-item"><span style="color:${batIconColor};display:inline-flex">${ico('battery', 'ico-sm')}</span><strong class="tnum"${batLow ? ' style="color:var(--md-error)"' : ''}>${batValue}</strong><span>${esc(batteryStatusLabel(bat.status))}</span>${batLow ? `<span class="m3-pill err">${L('Low', 'Düşük', '低电量')}</span>` : ''}</span>`);
  }

  if (th.available && (th.hasCpu || th.hasBattery || th.maxTempC > 0)) {
    const thHot = th.status === 'hot' || th.status === 'critical';
    const thIconColor = thHot ? 'var(--md-error)' : (th.status === 'warm' ? 'var(--md-warn)' : 'var(--md-on-surface-variant)');
    const tempText = th.hasCpu
      ? `CPU ${Number(th.cpuTempC).toFixed(1)}°C`
      : (th.hasBattery
        ? `${L('Battery', 'Pil', '电池')} ${Number(th.batteryTempC).toFixed(1)}°C`
        : `${th.maxZone ? `${th.maxZone} ` : ''}${Number(th.maxTempC).toFixed(1)}°C`);
    items.push(`<span class="topo-health-item"><span style="color:${thIconColor};display:inline-flex">${ico('thermostat', 'ico-sm')}</span><strong class="tnum"${thHot ? ' style="color:var(--md-error)"' : ''}>${esc(tempText)}</strong>${thHot ? `<span class="m3-pill err">${esc(thermalStatusLabel(th.status))}</span>` : ''}</span>`);
  }

  if (cell.available) {
    const cellIconColor = cell.dataConnected ? 'var(--md-primary)' : 'var(--md-on-surface-variant)';
    const cellMeta = [cell.operator || '', cell.band || ''].filter(Boolean).join(' · ');
    const qText = signalQualityLabel(cell.signalQuality);
    const qPillCls = cell.signalQuality === 'excellent' ? 'pri' : (cell.signalQuality === 'good' ? 'ok' : (cell.signalQuality === 'fair' ? 'warn' : (cell.signalQuality === 'poor' ? 'err' : '')));
    items.push(`<span class="topo-health-item"><span style="color:${cellIconColor};display:inline-flex">${ico('signal', 'ico-sm')}</span><strong>${esc(cell.networkType || L('Cellular', 'Hücresel', '蜂窝'))}</strong>${cellMeta ? `<span class="tnum">${esc(cellMeta)}</span>` : ''}${qText ? `<span class="m3-pill ${qPillCls}">${esc(qText)}</span>` : ''}</span>`);
  }

  if (dh.uptimeSeconds > 0) {
    items.push(`<span class="topo-health-item"><span style="color:var(--md-on-surface-variant);display:inline-flex">${ico('clock', 'ico-sm')}</span><span class="tnum">${esc(formatUptime(dh.uptimeSeconds))}</span></span>`);
  }

  if (!items.length) return '';

  const details = [];
  const curMa = Number(bat.currentMa) || 0;
  const batDetail = [
    bat.hasTemp ? `${Number(bat.tempC).toFixed(1)}°C` : '',
    bat.voltageMv > 0 ? `${(bat.voltageMv / 1000).toFixed(2)} V` : '',
    curMa !== 0 ? `${curMa > 0 ? '+' : ''}${curMa} mA` : '',
  ].filter(Boolean).join(' · ');
  if (batDetail) {
    details.push(`<span class="topo-health-detail-group"><span class="topo-health-detail-k">${L('Battery', 'Pil', '电池')}:</span><span class="tnum">${esc(batDetail)}</span></span>`);
  }

  if (cell.available) {
    const aggBands = Array.isArray(cell.bands) && cell.bands.length > 1 ? cell.bands.join('+') : (cell.band || '');
    const cellBand = aggBands && cell.bandwidthMhz > 0
      ? `${aggBands} (${cell.bandwidthMhz} MHz)`
      : (cell.bandwidthMhz > 0 ? `${cell.bandwidthMhz} MHz` : (Array.isArray(cell.bands) && cell.bands.length > 1 ? aggBands : ''));
    const cellDetail = [
      cellBand,
      cell.hasRsrp ? `RSRP ${cell.rsrpDbm} dBm` : '',
      cell.hasRssi ? `RSSI ${cell.rssiDbm} dBm` : '',
      cell.hasSinr ? `SINR ${cell.sinrDb} dB` : '',
      cell.hasRsrq ? `RSRQ ${cell.rsrqDb} dB` : '',
    ].filter(Boolean).join(' · ');
    if (cellDetail) {
      details.push(`<span class="topo-health-detail-group"><span class="topo-health-detail-k">${L('Cellular', 'Hücresel', '蜂窝')}:</span><span class="tnum">${esc(cellDetail)}</span></span>`);
    }
  }

  const toggleBtn = details.length
    ? `<button id="topo-health-toggle-btn" class="topo-health-toggle" type="button" aria-expanded="${S.healthDetailOpen ? 'true' : 'false'}" onclick="toggleHealthDetail()"><span>${L('Details', 'Detay', '详情')}</span>${ico(S.healthDetailOpen ? 'expandLess' : 'expandMore', 'ico-sm')}</button>`
    : '';
  const detailRow = S.healthDetailOpen && details.length
    ? `<div class="topo-health-details">${details.join('')}</div>`
    : '';

  return `
    <div class="topo-health" role="region" aria-label="${esc(L('Device Health', 'Cihaz Sağlığı', '设备状态'))}">
      <div class="topo-health-bar">
        <div class="topo-health-items">${items.join('')}</div>
        ${toggleBtn}
      </div>
      ${detailRow}
    </div>`;
}

function renderOverviewPage(d) {
  const counts = getClientCounts();
  const hs = d.hotspot;
  const gp = d.globalPolicy;
  const ns = d.network?.status || {};
  const hsT = d.hotspotTraffic || {};
  const wanT = d.wanTraffic || null;
  const gpPct = gp && gp.enabled && gp.quotaBytes > 0 ? Math.min(100, Math.round((gp.usedBytes / gp.quotaBytes) * 100)) : 0;

  const livePts = S.liveHistory;
  const activeVals = livePts.map(p => S.liveMode === 'wan' ? { dl: p.wanDl, ul: p.wanUl } : { dl: p.hsDl, ul: p.hsUl });
  const peakDl = activeVals.reduce((m, v) => Math.max(m, v.dl), 0);
  const peakUl = activeVals.reduce((m, v) => Math.max(m, v.ul), 0);

  const hist = d.usageHistory || { hourly: [], daily: [] };
  const buckets = (S.chartMode === 'daily' ? hist.daily : hist.hourly) || [];
  const slice = S.chartMode === 'daily' ? buckets.slice(-30) : buckets.slice(-24);
  const maxVal = Math.max(1, ...slice.map(b => (b.downloadBytes || 0) + (b.uploadBytes || 0)));
  const totalDl = slice.reduce((a, b) => a + (b.downloadBytes || 0), 0);
  const totalUl = slice.reduce((a, b) => a + (b.uploadBytes || 0), 0);
  const selIdx = (S.chartIdx !== null && S.chartIdx >= 0 && S.chartIdx < slice.length) ? S.chartIdx : (slice.length > 0 ? slice.length - 1 : -1);
  const selBucket = selIdx >= 0 ? slice[selIdx] : null;
  const barsHtml = slice.map((b, i) => {
    const dl = b.downloadBytes || 0, ul = b.uploadBytes || 0, tot = dl + ul;
    const dlH = Math.min(100, tot > 0 ? Math.max(2, Math.round((dl / maxVal) * 100)) : 0);
    const ulH = Math.min(100 - dlH, ul > 0 ? Math.max(2, Math.round((ul / maxVal) * 100)) : 0);
    const barLabel = `${b.key}: ↓ ${fmtB(dl)} ↑ ${fmtB(ul)}`;
    return `<button class="chart-col ${i === selIdx ? 'sel' : ''}" type="button" data-focus-key="chart-${i}" aria-pressed="${i === selIdx ? 'true' : 'false'}" aria-label="${esc(barLabel)}" title="${esc(barLabel)}" onclick="S.chartIdx=${i};renderPage()">
      ${ul > 0 ? `<span class="seg-ul" style="height:${ulH}%"></span>` : ''}
      <span class="seg-dl" style="height:${dl > 0 ? dlH : (tot > 0 ? 0 : 1)}%"></span>
    </button>`;
  }).join('');

  const topClients = [...(d.clients || [])].sort((a, b) => (b.lifetimeUsedBytes || 0) - (a.lifetimeUsedBytes || 0)).slice(0, 5);
  const topMax = Math.max(1, ...topClients.map(c => c.lifetimeUsedBytes || 0));

  const dnsLabel = ns.dnsFilterActive
    ? (ns.dnsFilterRulesCount > 0 ? `AdBlock · ${fmtN(ns.dnsFilterRulesCount)}` : 'AdBlock')
    : (ns.dnsApplied ? L(`Custom DNS (${d.network?.dns?.server || 'active'})`, `Özel DNS (${d.network?.dns?.server || 'aktif'})`, `自定义 DNS（${d.network?.dns?.server || 'active'}）`) : L('Default DNS', 'Varsayılan DNS', '默认 DNS'));
  const vpnLabel = ns.wgActive
    ? `WireGuard (${ns.wgInterface || 'wgpr0'})`
    : (ns.vpnApplied ? L(`VPN (${ns.vpnInterface || 'active'})`, `VPN (${ns.vpnInterface || 'aktif'})`, `VPN（${ns.vpnInterface || 'active'}）`) : L('Off', 'Kapalı', '已关闭'));

  return `
  <section class="topo-card" aria-label="${esc(L('Network topology', 'Ağ topolojisi', '网络拓扑'))}">
    <div class="row between" style="align-items:center">
      <div class="m3-title-lg">${esc(hs?.ssid || L('Hotspot', 'Hotspot', '热点'))}${hs?.activeChannel > 0 ? ` · ${L('Channel', 'Kanal', '信道')} ${hs.activeChannel}` : ''}</div>
      <button class="m3-btn tonal sm" type="button" onclick="quickVoucherFromOverview()">${ico('ticket', 'ico-sm')} ${L('Guest Code', 'Misafir Kodu', '访客码')}</button>
    </div>
    <div class="topo-track">
      <button class="topo-node" type="button" onclick="setPage('routing')">
        <span class="topo-icon ${d.upstreamInterface ? 'ok' : 'err'}">${ico('globe')}</span>
        <span class="topo-meta">
          <span class="topo-title" style="display:block">${L('Internet (WAN)', 'İnternet (WAN)', '互联网（WAN）')}</span>
          <span class="topo-sub tnum" style="display:block">${esc(ns.wanInterface || d.upstreamInterface || L('Waiting', 'Bekleniyor', '等待中'))}${ns.wanLatencyMs > 0 ? ` · ${ns.wanLatencyMs} ms` : ''}</span>
        </span>
      </button>
      <div class="topo-link ${d.upstreamInterface ? 'active' : ''}"></div>
      <button class="topo-node" type="button" onclick="setPage('wifi')">
        <span class="topo-icon">${ico('router')}</span>
        <span class="topo-meta">
          <span class="topo-title" style="display:block">Pocket Router</span>
          <span class="topo-sub tnum" style="display:block">${esc([d.hotspotIp, hs?.securityLabel || 'SoftAP'].filter(Boolean).join(' · '))}</span>
        </span>
      </button>
      <div class="topo-link ${counts.online > 0 ? 'active' : ''}"></div>
      <button class="topo-node" type="button" onclick="setPage('clients')">
        <span class="topo-icon ${counts.online > 0 ? 'ok' : ''}">${ico('devices')}</span>
        <span class="topo-meta">
          <span class="topo-title tnum" style="display:block">${L(`${counts.online} Connected`, `${counts.online} Bağlı Cihaz`, `${counts.online} 台已连接`)}</span>
          <span class="topo-sub tnum" style="display:block">${L(`${counts.offline} offline`, `${counts.offline} çevrimdışı`, `${counts.offline} 台离线`)}${counts.blocked > 0 ? ` · ${L(`${counts.blocked} blocked`, `${counts.blocked} engelli`, `${counts.blocked} 台已拦截`)}` : ''}</span>
        </span>
      </button>
    </div>
    ${renderOverviewHealthStrip(d.deviceHealth)}
  </section>

  <section class="grid-4">
    <div class="m3-card" style="gap:6px">
      <div class="m3-label">${L('Hotspot Speed', 'Hotspot Hızı', '热点速度')}</div>
      <div class="stat-value tnum" style="color:var(--md-primary)">↓ ${fmtS(hsT.downloadSpeedBps)}</div>
      <div class="stat-sub tnum">↑ ${fmtS(hsT.uploadSpeedBps)} · ${L('Tot.', 'Top.', '总计')} ${fmtB((hsT.downloadBytes || 0) + (hsT.uploadBytes || 0))}</div>
    </div>
    <div class="m3-card" style="gap:6px">
      <div class="m3-label">${L('WAN Speed', 'WAN Hızı', 'WAN 速度')} (${esc(d.upstreamInterface || L('Mobile', 'Mobil', '移动网络'))})</div>
      <div class="stat-value tnum">↓ ${wanT ? fmtS(wanT.downloadSpeedBps) : '—'}</div>
      <div class="stat-sub tnum">${wanT ? `↑ ${fmtS(wanT.uploadSpeedBps)} · ${L('Tot.', 'Top.', '总计')} ${fmtB((wanT.downloadBytes || 0) + (wanT.uploadBytes || 0))}` : L('No counter', 'Sayaç yok', '无计数器')}</div>
    </div>
    <button class="m3-card m3-card-action" type="button" style="gap:6px" onclick="setPage('security')">
      <span class="row between" style="width:100%;flex-wrap:nowrap"><span class="m3-label">${L('DNS & Protection', 'DNS &amp; Koruma', 'DNS 与防护')}</span>${ico('chevronRight', 'ico-sm')}</span>
      <span class="stat-value" style="font-size:17px">${esc(dnsLabel)}</span>
      <span class="stat-sub">${ns.isolationApplied ? L('Isolation on', 'İzolasyon açık', '隔离已开启') : L('Standard LAN', 'Standart LAN', '标准局域网')}${ns.synFloodApplied ? ` · ${L('SYN shield', 'SYN koruması', 'SYN 防护')}` : ''}</span>
    </button>
    <button class="m3-card m3-card-action" type="button" style="gap:6px" onclick="setPage('routing')">
      <span class="row between" style="width:100%;flex-wrap:nowrap"><span class="m3-label">${L('VPN Tunnel', 'VPN Tüneli', 'VPN 隧道')}</span>${ico('chevronRight', 'ico-sm')}</span>
      <span class="stat-value" style="font-size:17px">${esc(vpnLabel)}</span>
      <span class="stat-sub">${ns.vpnKillSwitchActive ? L('Kill-Switch active', 'Kill-Switch aktif', 'Kill-Switch 已启用') : (ns.wgKernelSupported ? L('Kernel WireGuard ready', 'Çekirdek WireGuard hazır', '内核 WireGuard 已就绪') : L('Tunnel inactive', 'Tünel pasif', '隧道未启用'))}</span>
    </button>
  </section>

  ${gp && gp.enabled && gp.quotaBytes > 0 ? `
  <section class="m3-card">
    <div class="row between">
      <div><h2 class="m3-title-md">${L('Shared Quota', 'Ortak Kota', '共享配额')} (${esc(gp.periodKey || gp.period)})</h2><div class="mut sm">${L('Combined usage across all hotspot devices', 'Tüm hotspot cihazlarının toplam kullanımı', '所有热点设备的合计用量')}</div></div>
      <div class="row"><span class="m3-pill ${gp.exhausted ? 'err' : 'pri'} tnum">${fmtB(gp.usedBytes)} / ${fmtB(gp.quotaBytes)} (${getLang() === 'tr' ? '%' + gpPct : gpPct + '%'})</span><button class="m3-btn text sm" type="button" onclick="setPage('qos')">${L('Manage', 'Yönet', '管理')}</button></div>
    </div>
    <div class="m3-bar ${gp.exhausted ? 'over' : ''}${gpPct >= 99 ? ' complete' : ''}" role="progressbar" aria-valuenow="${Math.round(gpPct)}" aria-valuemin="0" aria-valuemax="100" aria-label="${esc(L('Shared quota usage', 'Ortak kota kullanımı', '共享配额用量'))}"><i style="width:${gpPct}%"></i></div>
  </section>` : ''}

  <section class="grid-2">
    <div class="m3-card">
      <div class="m3-card-header">
        <div>
          <h2 class="m3-title-md">${L('Live Traffic (Last 60 samples)', 'Canlı Trafik Akışı (Son 60 örnek)', '实时流量（最近 60 个样本）')}</h2>
          <div class="mut sm tnum">${L('Peak', 'Zirve', '峰值')} ↓ ${fmtS(peakDl)} · ↑ ${fmtS(peakUl)}</div>
        </div>
        <div class="m3-connected-group">
          <button class="m3-cg-btn ${S.liveMode === 'hotspot' ? 'active' : ''}" aria-pressed="${S.liveMode === 'hotspot' ? 'true' : 'false'}" type="button" onclick="S.liveMode='hotspot';renderPage()">${L('Hotspot', 'Hotspot', '热点')}</button>
          <button class="m3-cg-btn ${S.liveMode === 'wan' ? 'active' : ''}" aria-pressed="${S.liveMode === 'wan' ? 'true' : 'false'}" type="button" onclick="S.liveMode='wan';renderPage()">WAN</button>
        </div>
      </div>
      ${buildLiveSvg(S.liveMode)}
      <div class="row between sm mut">
        <span class="row" style="gap:14px"><span><span class="legend-dot dl"></span> ${L('Download', 'İndirme', '下载')}</span><span><span class="legend-dot ul"></span> ${L('Upload', 'Yükleme', '上传')}</span></span>
        <span class="tnum">${L(`${livePts.length} samples (2s interval)`, `${livePts.length} örnek (2 sn aralık)`, `${livePts.length} 个样本（2 秒间隔）`)}</span>
      </div>
    </div>

    <div class="m3-card">
      <div class="m3-card-header">
        <div>
          <h2 class="m3-title-md">${L('Top Devices', 'En Çok Kullanan Cihazlar', '设备排行')}</h2>
          <div class="mut sm">${L('Total data usage', 'Toplam veri tüketimi', '总数据用量')}</div>
        </div>
        <button class="m3-btn text sm" type="button" onclick="setPage('clients')">${L('View all', 'Tümünü gör', '查看全部')}</button>
      </div>
      <div class="col" style="gap:4px">
        ${topClients.map(c => {
          const pct = Math.max(2, Math.round(((c.lifetimeUsedBytes || 0) / topMax) * 100));
          const isSelf = isViewerDevice(c.mac, c.isOnline ? c.address : '');
          return `<button class="top-client-row" type="button" data-focus-key="top-${esc(c.mac)}" onclick="openSheet('${esc(c.mac)}')">
            <span class="row between sm" style="width:100%"><span class="row" style="gap:6px;min-width:0"><strong>${esc(c.displayName)}</strong>${isSelf ? `<span class="m3-pill pri">${L('This device', 'Bu cihaz', '本设备')}</span>` : ''}</span><span class="row" style="gap:4px"><span class="mut tnum">↓ ${fmtB(c.downloadBytes)} · ↑ ${fmtB(c.uploadBytes)}</span>${ico('chevronRight', 'ico-sm')}</span></span>
            <span class="m3-bar${pct >= 99 ? ' complete' : ''}" style="width:100%" role="progressbar" aria-valuenow="${Math.round(pct)}" aria-valuemin="0" aria-valuemax="100" aria-label="${esc(L(`Data usage for ${c.displayName}`, `${c.displayName} veri kullanımı`, `${c.displayName} 数据用量`))}"><i style="width:${pct}%"></i></span>
          </button>`;
        }).join('') || `<div class="mut sm">${L('No device traffic data yet.', 'Henüz cihaz trafiği verisi yok.', '尚无设备流量数据。')}</div>`}
      </div>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div>
        <h2 class="m3-title-md">${L('Usage History', 'Kullanım Geçmişi', '用量历史')}</h2>
        <div class="mut sm tnum">${L('Period total', 'Dönem toplamı', '本期合计')}: ${fmtB(totalDl + totalUl)} (↓ ${fmtB(totalDl)} · ↑ ${fmtB(totalUl)})${selBucket ? ` · ${L('Selected', 'Seçili', '所选')} ${esc(selBucket.key)}: ${fmtB(selBucket.totalBytes)}` : ''}</div>
      </div>
      <div class="row">
        <div class="m3-connected-group">
          <button class="m3-cg-btn ${S.chartMode === 'hourly' ? 'active' : ''}" aria-pressed="${S.chartMode === 'hourly' ? 'true' : 'false'}" type="button" onclick="S.chartMode='hourly';S.chartIdx=null;renderPage()">${L('Hourly (24h)', 'Saatlik (24 sa)', '每小时（24 小时）')}</button>
          <button class="m3-cg-btn ${S.chartMode === 'daily' ? 'active' : ''}" aria-pressed="${S.chartMode === 'daily' ? 'true' : 'false'}" type="button" onclick="S.chartMode='daily';S.chartIdx=null;renderPage()">${L('Daily (30d)', 'Günlük (30 gün)', '每天（30 天）')}</button>
        </div>
        <a class="m3-btn tonal sm" href="/api/usage.csv">${ico('download', 'ico-sm')} CSV</a>
      </div>
    </div>
    ${slice.length ? `<div class="chart-bars">${barsHtml}</div>
    <div class="row between sm mut tnum"><span>${esc(slice[0].key)}</span><span>${esc(slice[slice.length - 1].key)}</span></div>`
      : `<div class="mut sm">${L('Usage history will appear here as data accumulates.', 'Kullanım geçmişi biriktikçe burada görünecek.', '用量数据积累后会显示在这里。')}</div>`}
  </section>`;
}

/* ==================== PAGE 2: CLIENTS + SIDE SHEET ==================== */
function isClientBlocked(c) {
  return !!c.blocked || !!c.isTimedBlocked || c.activeReason === 'schedule_block' || c.activeReason === 'group_schedule_block' || (c.quota && c.quota.exhausted && c.quota.action === 'block');
}
function clientBadge(c) {
  const nowSec = Math.floor(Date.now() / 1000);
  if (c.l2KickUntilEpoch && c.l2KickUntilEpoch > nowSec) {
    return { text: '', cls: 'warn', l2Until: c.l2KickUntilEpoch };
  }
  if (isClientBlocked(c)) return { text: c.isTimedBlocked ? L('Timed block', 'Süreli engelli', '定时拦截') : L('Blocked', 'Engelli', '已拦截'), cls: 'err' };
  if (c.quota?.exhausted) return { text: L('Quota reached', 'Kota doldu', '配额已用尽'), cls: 'err' };
  if (c.rateLimit) return { text: `${c.rateLimit.downloadMbps}/${c.rateLimit.uploadMbps}M`, cls: 'pri' };
  if (c.quota) return { text: L('Quota', 'Kota', '配额'), cls: 'ter' };
  if (c.groupName) return { text: c.groupName.slice(0, 12), cls: '' };
  if (c.inAllowlist) return { text: L('Allowlist', 'Allowlist', '白名单'), cls: 'warn' };
  return null;
}
function clientMatches(c) {
  const q = (S.clientQuery || '').trim().toLowerCase();
  const blk = isClientBlocked(c);
  const lim = !!(c.rateLimit || c.quota || c.rules?.schedule?.enabled);
  const fOk = S.clientFilter === 'all' ||
    (S.clientFilter === 'online' && c.presenceKnown !== false && c.isOnline) ||
    (S.clientFilter === 'blocked' && blk) ||
    (S.clientFilter === 'limited' && lim);
  if (!fOk) return false;
  if (!q) return true;
  return (c.displayName || '').toLowerCase().includes(q) || (c.address || '').toLowerCase().includes(q) || (c.mac || '').toLowerCase().includes(q);
}
function renderClientRow(c) {
  const online = c.presenceKnown !== false && c.isOnline;
  const isSelf = isViewerDevice(c.mac, online ? c.address : '');
  const blk = isClientBlocked(c);
  const active = online && ((c.downloadSpeedBps || 0) > 0 || (c.uploadSpeedBps || 0) > 0);
  const avCls = blk ? 'blocked' : (active ? 'active' : (online ? '' : 'offline'));
  const badge = clientBadge(c);
  const idLine = online ? `${c.address} · ${c.mac}` : c.mac;
  const line2 = online
    ? `<span class="tnum" style="color:${active ? 'var(--md-primary)' : 'var(--md-on-surface-variant)'};font-weight:600">↓ ${fmtS(c.downloadSpeedBps)} · ↑ ${fmtS(c.uploadSpeedBps)}${c.wifiStation?.signalDbm != null ? ` · ${c.wifiStation.signalDbm} dBm` : ''}</span>`
    : `<span>${L('Last seen', 'Son görülme', '最近在线')}: ${esc(formatRelativeLastSeen(c.lastSeenAtMillis))}</span>`;
  return `<button class="m3-list-item" type="button" onclick="openSheet('${esc(c.mac)}')">
    <span class="m3-avatar ${avCls}">${ico(blk ? 'block' : 'devices')}</span>
    <span class="m3-item-body">
      <span class="row" style="gap:6px;min-width:0;flex-wrap:nowrap"><span class="m3-item-title">${esc(c.displayName)}</span>${isSelf ? `<span class="m3-pill pri">${L('This device', 'Bu cihaz', '本设备')}</span>` : ''}</span>
      <span class="m3-item-sub tnum">${esc(idLine)}</span>
      <span class="m3-item-sub">${line2}</span>
    </span>
    <span class="m3-item-trail">
      ${badge ? (badge.l2Until
        ? `<span class="m3-pill warn tnum" data-l2-until="${badge.l2Until}" data-l2-prefix="L2 · ">L2 · ${formatCountdown(badge.l2Until - Math.floor(Date.now() / 1000))}</span>`
        : `<span class="m3-pill ${badge.cls}">${esc(badge.text)}</span>`) : ''}
      ${ico('chevronRight', 'ico-sm')}
    </span>
  </button>`;
}
function renderClientsListBody(d) {
  const filtered = (d.clients || []).filter(clientMatches);
  if (!filtered.length) return `<div class="m3-card empty-state"><div>${L('No devices match your search or filter.', 'Arama veya filtreye uyan cihaz bulunamadı.', '没有符合搜索或筛选条件的设备。')}</div></div>`;
  const online = filtered.filter(c => c.presenceKnown !== false && c.isOnline);
  const offline = filtered.filter(c => !(c.presenceKnown !== false && c.isOnline));
  let html = '';
  if (online.length) {
    html += `<div class="col-sm">
      <div class="section-hdr"><span>${L('Connected devices', 'Bağlı cihazlar', '已连接设备')}</span></div>
      <div class="m3-segmented-list">${online.map(renderClientRow).join('')}</div>
    </div>`;
  }
  if (offline.length) {
    const forceExpand = !online.length || !!S.clientQuery || S.clientFilter !== 'all';
    const expanded = S.showOffline || forceExpand;
    html += `<div class="col-sm">
      ${forceExpand ? `<div class="section-hdr">
        <span>${L('Recently seen devices', 'Son görülen cihazlar', '最近在线设备')}</span>
        <span class="mut tnum">${offline.length}</span>
      </div>` : `<button class="section-hdr clickable" type="button" aria-expanded="${expanded ? 'true' : 'false'}" onclick="S.showOffline=!S.showOffline;renderPage()">
        <span>${L('Recently seen devices', 'Son görülen cihazlar', '最近在线设备')}</span>
        <span class="row" style="gap:6px"><span class="mut tnum">${offline.length}</span>${ico(expanded ? 'expandLess' : 'expandMore', 'ico-sm')}</span>
      </button>`}
      ${expanded ? `<div class="m3-segmented-list">${offline.map(renderClientRow).join('')}</div>` : ''}
    </div>`;
  }
  return html;
}
function renderClientsPage(d) {
  const counts = getClientCounts();
  return `
  <section class="m3-card" style="gap:12px">
    <div class="row between" style="gap:12px">
      <div class="search-box grow">
        ${ico('search')}
        <input id="client_search" type="text" aria-label="${esc(L('Search device, IP, or MAC', 'Cihaz, IP veya MAC ara', '搜索设备、IP 或 MAC'))}" value="${esc(S.clientQuery)}" placeholder="${esc(L('Search device, IP, or MAC…', 'Cihaz, IP veya MAC ara…', '搜索设备、IP 或 MAC…'))}" oninput="onClientSearch(this.value)">
      </div>
      <div class="m3-filter-chips" role="group" aria-label="${esc(L('Device filters', 'Cihaz filtreleri', '设备筛选'))}">
        <button class="m3-filter-chip ${S.clientFilter === 'all' ? 'active' : ''}" type="button" aria-pressed="${S.clientFilter === 'all' ? 'true' : 'false'}" onclick="S.clientFilter='all';renderPage()">${L('All', 'Tümü', '全部')} (${counts.total})</button>
        <button class="m3-filter-chip ${S.clientFilter === 'online' ? 'active' : ''}" type="button" aria-pressed="${S.clientFilter === 'online' ? 'true' : 'false'}" onclick="S.clientFilter='online';renderPage()">${L('Online', 'Bağlı', '在线')} (${counts.online})</button>
        <button class="m3-filter-chip ${S.clientFilter === 'blocked' ? 'active' : ''}" type="button" aria-pressed="${S.clientFilter === 'blocked' ? 'true' : 'false'}" onclick="S.clientFilter='blocked';renderPage()">${L('Blocked', 'Engelli', '已拦截')} (${counts.blocked})</button>
        <button class="m3-filter-chip ${S.clientFilter === 'limited' ? 'active' : ''}" type="button" aria-pressed="${S.clientFilter === 'limited' ? 'true' : 'false'}" onclick="S.clientFilter='limited';renderPage()">${L('Limited', 'Limitli', '已限速')} (${counts.limited})</button>
      </div>
    </div>
  </section>
  <div id="clients_list_wrap" class="col" style="gap:14px">${renderClientsListBody(d)}</div>`;
}
function onClientSearch(v) {
  S.clientQuery = v;
  const wrap = g('clients_list_wrap');
  if (wrap && S.data) wrap.innerHTML = renderClientsListBody(S.data);
}

/* M3 Side Sheet */
function computeClientSheetSig() {
  const body = g('sheet-body');
  if (!body || !S.sheetMac) return '';
  const vals = {};
  body.querySelectorAll('input[id], select[id], textarea[id]').forEach(el => {
    vals[el.id] = el.type === 'checkbox' ? !!el.checked : String(el.value ?? '');
  });
  vals._days = [...body.querySelectorAll('.m_day:checked')].map(el => el.value).join('');
  if (S.sheetTab === 'network' && S.sheetDcpDraft) {
    vals._dcp = dcpDraftComparable(S.sheetDcpDraft);
  }
  return JSON.stringify(vals);
}
function isClientSheetDirty() {
  if (!S.sheetMac || !S.sheetInitialSig) return false;
  const cur = computeClientSheetSig();
  return !!cur && cur !== S.sheetInitialSig;
}
function openSheet(mac) {
  if (!S.sheetMac && !S.groupSheet && !S.dcpSheet) rememberModalTrigger();
  S.groupSheet = null;
  S.dcpSheet = null;
  S.sheetMac = mac;
  S.sheetTab = 'control';
  S.sheetDcpDraft = makeDcpDraft(mac);
  S.sheetInitialSig = '';
  renderSheet();
}
function closeSheet() {
  S.sheetMac = null;
  S.sheetDcpDraft = null;
  S.sheetInitialSig = '';
  renderSheet();
  restoreModalTriggerFocus();
}
async function onSheetTabKey(e) {
  const order = ['control', 'network', 'flows'];
  const cur = order.indexOf(S.sheetTab);
  let nextIdx = -1;
  if (e.key === 'ArrowRight') nextIdx = (cur + 1) % order.length;
  else if (e.key === 'ArrowLeft') nextIdx = (cur - 1 + order.length) % order.length;
  else if (e.key === 'Home') nextIdx = 0;
  else if (e.key === 'End') nextIdx = order.length - 1;
  if (nextIdx >= 0) {
    e.preventDefault();
    const targetTab = order[nextIdx];
    await setSheetTab(targetTab);
    if (S.sheetTab === targetTab) g(`sheet-tab-${targetTab}`)?.focus();
  }
}
async function requestCloseSheet() {
  if (!S.sheetMac) return;
  if (isClientSheetDirty()) {
    const ok = await confirmDialog(
      L('Discard unsaved changes for this device?', 'Bu cihazdaki kaydedilmemiş değişikliklerden vazgeçilsin mi?', '要放弃对此设备的未保存更改吗？'),
      L('Discard', 'Vazgeç', '放弃'),
    );
    if (!ok) return;
  }
  closeSheet();
}
async function setSheetTab(tab) {
  if (S.sheetTab === tab) return;
  if (isClientSheetDirty()) {
    const ok = await confirmDialog(
      L('Switch tab and discard unsaved changes?', 'Sekme değiştirilip kaydedilmemiş değişikliklerden vazgeçilsin mi?', '切换标签页并放弃未保存的更改吗？'),
      L('Discard & Switch', 'Vazgeç ve Geç', '放弃并切换'),
    );
    if (!ok) return;
  }
  S.sheetTab = tab;
  if (tab === 'network' && S.sheetMac) S.sheetDcpDraft = makeDcpDraft(S.sheetMac);
  renderSheet();
  if (tab === 'flows' && S.sheetMac) loadModalConntrack(S.sheetMac);
}
function updateSheetLiveMetrics() {
  if (!S.sheetMac || !S.data) return;
  const c = (S.data.clients || []).find(x => x.mac === S.sheetMac);
  if (!c) return;
  const rateEl = g('sheet-live-rate');
  if (rateEl) rateEl.textContent = `↓ ${fmtS(c.downloadSpeedBps)} · ↑ ${fmtS(c.uploadSpeedBps)}`;
}
function renderSheet() {
  const root = g('sheet-root');
  if (!root) return;
  if (S.groupSheet) { renderGroupSheet(); return; }
  if (S.dcpSheet) { renderDcpSheet(); return; }
  if (!S.sheetMac || !S.data) { root.innerHTML = ''; return; }
  const mc = (S.data.clients || []).find(c => c.mac === S.sheetMac);
  if (!mc) { root.innerHTML = ''; return; }
  const online = mc.presenceKnown !== false && mc.isOnline;
  const blk = isClientBlocked(mc);
  const nowSec = Math.floor(Date.now() / 1000);
  const l2Until = Number(mc.l2KickUntilEpoch) || 0;
  const l2Active = l2Until > nowSec;
  const tomorrowStartSec = (() => {
    const t = new Date();
    t.setDate(t.getDate() + 1);
    t.setHours(0, 0, 0, 0);
    return Math.floor(t.getTime() / 1000);
  })();
  const mr = mc.rules || { throttleMbps: 1, blockUntilEpoch: 0, schedule: { enabled: false, mode: 'block', startTime: '23:00', endTime: '07:00', days: '1234567', throttleMbps: 1 } };
  const sc = mr.schedule || { enabled: false, mode: 'block', startTime: '23:00', endTime: '07:00', days: '1234567', throttleMbps: 1 };
  const mq = mc.quota;
  const mrl = mc.rateLimit;
  const md = mc.dnsOverride || { mode: 'inherit', server: '' };
  const mto = mc.ttlOverride || { ipv4Mode: 'inherit', ipv4Ttl: 65, ipv6Mode: 'inherit', ipv6HopLimit: 65 };
  const memberGrp = mc.groupId ? (S.data.network?.groups || []).find(gr => gr.id === mc.groupId) : null;
  const dayLabels = [['1', L('Mon', 'Pzt', '周一')], ['2', L('Tue', 'Sal', '周二')], ['3', L('Wed', 'Çar', '周三')], ['4', L('Thu', 'Per', '周四')], ['5', L('Fri', 'Cum', '周五')], ['6', L('Sat', 'Cmt', '周六')], ['7', L('Sun', 'Paz', '周日')]];

  let bodyHtml = '';
  if (S.sheetTab === 'control') {
    const mqUsed = Number(mq?.periodUsedBytes) || 0;
    const mqLim = Number(mq?.quotaBytes) || 0;
    const mqPct = mq && mqLim > 0 ? Math.min(100, Math.round((mqUsed / mqLim) * 100)) : 0;
    bodyHtml = `
    <div class="sheet-section ${blk ? 'blocked' : ''}">
      <label class="m3-switch-row">
        <div>
          <div class="row" style="gap:6px;align-items:center">
            <div class="m3-title-md">${L('Internet access', 'İnternet erişimi', '互联网访问')}</div>
            <span class="m3-pill">${L('Instant', 'Anında', '即时生效')}</span>
          </div>
          <div class="mut sm">${blk ? (mc.isTimedBlocked ? L(`Timed block · Ends ${new Date(mr.blockUntilEpoch * 1000).toLocaleTimeString(localeTag(), { hour: '2-digit', minute: '2-digit' })}`, `Süreli engelli · Bitiş ${new Date(mr.blockUntilEpoch * 1000).toLocaleTimeString(localeTag(), { hour: '2-digit', minute: '2-digit' })}`, `定时拦截 · 结束于 ${new Date(mr.blockUntilEpoch * 1000).toLocaleTimeString(localeTag(), { hour: '2-digit', minute: '2-digit' })}`) : L('Blocked — traffic dropped', 'Engellendi — trafik kesildi', '已拦截 — 流量已丢弃')) : (online ? L('Allowed — traffic permitted', 'Açık — trafiğe izin veriliyor', '已放行 — 流量已允许') : L('Offline — applies when reconnected', 'Çevrimdışı — yeniden bağlanınca uygulanır', '离线 — 重新连接后生效'))}</div>
        </div>
        <input type="checkbox" ${!blk ? 'checked' : ''} onchange="toggleClientBlock(this,'${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})">
        <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
      </label>
      <div class="divider"></div>
      <div class="col-sm">
        <div class="row between">
          <span class="m3-label">${L('Kick from Wi-Fi (L2)', "Wi-Fi'dan at (L2)", '从 Wi-Fi 断开（L2）')}</span>
          ${l2Active ? `<span class="m3-pill warn tnum" data-l2-until="${l2Until}" data-l2-prefix="${esc(L('Kicked · ', 'Uzaklaştırıldı · ', '已断开 · '))}">${L('Kicked · ', 'Uzaklaştırıldı · ', '已断开 · ')}${formatCountdown(l2Until - nowSec)}</span>` : ''}
        </div>
        <div class="row" style="gap:8px;flex-wrap:wrap;align-items:center">
          <div class="m3-split-btn">
            <button class="m3-split-lead" type="button" onclick="kickClient('${esc(mc.mac)}',300)">${L('Kick 5m', '5 dk at', '断开 5 分钟')}</button>
            <button class="m3-split-trail" type="button" aria-haspopup="menu" aria-expanded="false" aria-label="${esc(L('More kick durations', 'Diğer uzaklaştırma süreleri', '更多断开时长'))}" onclick="toggleClientKickMenu(this,'${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})" onkeydown="if(event.key==='ArrowDown'||event.key==='ArrowUp'){event.preventDefault();toggleClientKickMenu(this,'${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference});}">${ico('expandMore', 'ico-sm')}</button>
          </div>
          ${l2Active ? `<button class="m3-btn danger sm" type="button" onclick="cancelKickClient('${esc(mc.mac)}')">${L('Cancel', 'İptal et', '取消')}</button>` : ''}
        </div>
      </div>
      <div class="col-sm">
        <span class="m3-label">${L('Timed block', 'Belirli süreli engelle', '定时拦截')}</span>
        <div class="row" style="gap:8px;flex-wrap:wrap;align-items:center">
          <div class="m3-split-btn">
            <button class="m3-split-lead" type="button" onclick="setTimedBlock('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference},Math.floor(Date.now()/1000)+900)">${L('Block 15m', '15 dk engelle', '拦截 15 分钟')}</button>
            <button class="m3-split-trail" type="button" aria-haspopup="menu" aria-expanded="false" aria-label="${esc(L('More block durations', 'Diğer engelleme süreleri', '更多拦截时长'))}" onclick="toggleClientTimedBlockMenu(this,'${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})" onkeydown="if(event.key==='ArrowDown'||event.key==='ArrowUp'){event.preventDefault();toggleClientTimedBlockMenu(this,'${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference});}">${ico('expandMore', 'ico-sm')}</button>
          </div>
          ${mc.isTimedBlocked ? `<button class="m3-btn danger sm" type="button" onclick="setTimedBlock('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference},0)">${L('Remove', 'Kaldır', '移除')}</button>` : ''}
        </div>
      </div>
    </div>

    <div class="sheet-section">
      <div class="row between">
        <div class="m3-label">${L('Live Status', 'Canlı Durum', '实时状态')}</div>
        <strong id="sheet-live-rate" class="tnum" style="color:var(--md-primary)">↓ ${fmtS(mc.downloadSpeedBps)} · ↑ ${fmtS(mc.uploadSpeedBps)}</strong>
      </div>
      <div class="row between sm mut tnum">
        <span>${L('Total', 'Toplam', '总计')}: ${fmtB(mc.lifetimeUsedBytes)} (↓ ${fmtB(mc.downloadBytes)} · ↑ ${fmtB(mc.uploadBytes)})</span>
        <button class="m3-btn tonal sm" type="button" onclick="sendWol('${esc(mc.mac)}')">${L('Wake (WoL)', 'Uyandır (WoL)', '唤醒（WoL）')}</button>
      </div>
      <div class="row" style="align-items:flex-end">
        <div class="field grow">
          <label for="m_name">${L('Custom device name', 'Özel cihaz adı', '自定义设备名称')}</label>
          <input id="m_name" type="text" value="${esc(mc.customName || mc.name || '')}" placeholder="${esc(L('e.g. Living Room TV', 'örn. Salon TV', '例如：客厅电视'))}">
        </div>
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/name',{mac:'${esc(mc.mac)}',name:g('m_name').value},L('Name saved','Ad kaydedildi', '名称已保存'))">${L('Save Name', 'Adı Kaydet', '保存名称')}</button>
      </div>
    </div>

    <div class="sheet-section">
      <div class="row between">
        <div class="m3-title-md">${L('Speed Limit', 'Hız Sınırı', '限速')} (${speedLabel()})</div>
        <div class="m3-connected-group">
          <button class="m3-cg-btn ${S.speedUnit === 'mbps' ? 'active' : ''}" aria-pressed="${S.speedUnit === 'mbps' ? 'true' : 'false'}" type="button" onclick="setSpeedUnit('mbps')">Mbit/s</button>
          <button class="m3-cg-btn ${S.speedUnit === 'mbs' ? 'active' : ''}" aria-pressed="${S.speedUnit === 'mbs' ? 'true' : 'false'}" type="button" onclick="setSpeedUnit('mbs')">MB/s</button>
        </div>
      </div>
      ${(!mrl && memberGrp && (memberGrp.downMbps || memberGrp.upMbps)) ? `<div class="mut sm tnum">${esc(L(`Group inherited (${memberGrp.name}): ↓ ${fromMbps(memberGrp.downMbps)} / ↑ ${fromMbps(memberGrp.upMbps)} ${speedLabel()}`, `Grup mirası (${memberGrp.name}): ↓ ${fromMbps(memberGrp.downMbps)} / ↑ ${fromMbps(memberGrp.upMbps)} ${speedLabel()}`, `继承自分组（${memberGrp.name}）：↓ ${fromMbps(memberGrp.downMbps)} / ↑ ${fromMbps(memberGrp.upMbps)} ${speedLabel()}`))}</div>` : ''}
      <div class="grid-2">
        <div class="field">
          <label for="m_dl">${L(`Download (${speedLabel()})`, `İndirme (${speedLabel()})`, `下载（${speedLabel()}）`)}</label>
          <input id="m_dl" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="0" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${mrl ? fromMbps(mrl.downloadMbps) : ''}" placeholder="0">
        </div>
        <div class="field">
          <label for="m_ul">${L(`Upload (${speedLabel()})`, `Yükleme (${speedLabel()})`, `上传（${speedLabel()}）`)}</label>
          <input id="m_ul" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="0" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${mrl ? fromMbps(mrl.uploadMbps) : ''}" placeholder="0">
        </div>
      </div>
      <div class="row">
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/speed',{mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',tcPreference:${mc.tcPreference},downloadMbps:toMbps(g('m_dl').value,0),uploadMbps:toMbps(g('m_ul').value,0)})">${L('Apply', 'Uygula', '应用')}</button>
        ${mrl ? `<button class="m3-btn outlined sm" type="button" onclick="act('/api/client/speed',{mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',tcPreference:${mc.tcPreference},remove:true})">${L('Remove', 'Kaldır', '移除')}</button>` : ''}
      </div>
    </div>

    <div class="sheet-section">
      <div class="row between" style="align-items:center">
        <div class="m3-title-md">${L('Traffic Quota', 'Trafik Kotası', '流量配额')}</div>
        ${mq ? `<span class="m3-pill ${mq.exhausted ? 'err' : 'pri'} tnum">${fmtB(mqUsed)} / ${fmtB(mqLim)} (${getLang() === 'tr' ? '%' + mqPct : mqPct + '%'})</span>` : `<span class="m3-pill">${L('Off', 'Kapalı', '未启用')}</span>`}
      </div>
      ${mq ? `
        <div class="m3-bar ${mq.exhausted ? 'over' : ''}${mqPct >= 99 ? ' complete' : ''}" role="progressbar" aria-valuenow="${Math.round(mqPct)}" aria-valuemin="0" aria-valuemax="100" aria-label="${esc(L('Client quota usage', 'Cihaz kota kullanımı', '设备配额用量'))}"><i style="width:${mqPct}%"></i></div>
        <div class="row between sm mut tnum">
          <span>${esc(mq.periodLabel || mq.period)}${mq.periodKey ? ` (${esc(mq.periodKey)})` : ''}</span>
          <span>${mq.exhausted ? L('Quota reached', 'Kota doldu', '配额已用尽') : `${L('Remaining', 'Kalan', '剩余')}: ${fmtB(Math.max(0, mqLim - mqUsed))}`}</span>
        </div>
      ` : ''}
      <div class="grid-2">
        <div class="field">
          <label for="m_qp">${L('Quota period', 'Kota dönemi', '配额周期')}</label>
          <select id="m_qp" onchange="g('m_custom_dates').style.display=this.value==='custom'?'grid':'none'">
            <option value="daily" ${mq?.period === 'daily' ? 'selected' : ''}>${L('Daily', 'Günlük', '每日')}</option>
            <option value="weekly" ${mq?.period === 'weekly' ? 'selected' : ''}>${L('Weekly', 'Haftalık', '每周')}</option>
            <option value="monthly" ${mq?.period === 'monthly' ? 'selected' : ''}>${L('Monthly', 'Aylık', '每月')}</option>
            <option value="custom" ${mq?.period === 'custom' ? 'selected' : ''}>${L('Custom dates', 'Özel tarih', '自定义日期')}</option>
            <option value="total" ${mq?.period === 'total' ? 'selected' : ''}>${L('Total', 'Toplam', '总计')}</option>
          </select>
        </div>
        <div class="field">
          <label for="m_qa">${L('When reached', 'Kota dolunca', '配额耗尽后')}</label>
          <select id="m_qa" onchange="g('m_qthr_wrap').style.display=this.value==='throttle'?'flex':'none'">
            <option value="block" ${!mq || mq.action === 'block' ? 'selected' : ''}>${L('Block internet', 'İnterneti kes', '禁止上网')}</option>
            <option value="throttle" ${mq?.action === 'throttle' ? 'selected' : ''}>${L('Throttle speed', 'Hızı düşür', '限速')}</option>
            <option value="warn" ${mq?.action === 'warn' ? 'selected' : ''}>${L('Warn only', 'Yalnızca uyar', '仅警告')}</option>
          </select>
        </div>
        <div class="field">
          <label for="m_qm">${L('Quota amount', 'Kota miktarı', '配额额度')}</label>
          <input id="m_qm" type="number" min="1" value="${mq ? (mq.quotaBytes % 1073741824 === 0 ? mq.quotaBytes / 1073741824 : Math.round(mq.quotaBytes / 1048576)) : ''}" placeholder="10">
        </div>
        <div class="field">
          <label for="m_qu">${L('Unit', 'Birim', '单位')}</label>
          <select id="m_qu">
            <option value="GB" ${!mq || mq.quotaBytes % 1073741824 === 0 ? 'selected' : ''}>GB</option>
            <option value="MB" ${mq && mq.quotaBytes % 1073741824 !== 0 ? 'selected' : ''}>MB</option>
          </select>
        </div>
      </div>
      <div class="field" id="m_qthr_wrap" style="display:${mq?.action === 'throttle' ? 'flex' : 'none'}">
        <label for="m_qthr">${L(`Post-quota speed (${speedLabel()})`, `Kota sonrası hız (${speedLabel()})`, `配额用尽后的速度（${speedLabel()}）`)}</label>
        <input id="m_qthr" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="${S.speedUnit === 'mbs' ? '0.1' : '1'}" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${fromMbps(mr.throttleMbps || 1)}">
      </div>
      <div class="grid-2" id="m_custom_dates" style="display:${mq?.period === 'custom' ? 'grid' : 'none'}">
        <div class="field"><label for="m_qstart">${L('Start date', 'Başlangıç tarihi', '开始日期')}</label><input id="m_qstart" type="date" value="${esc(mq?.periodStartDate || new Date().toISOString().slice(0, 10))}"></div>
        <div class="field"><label for="m_qend">${L('End date', 'Bitiş tarihi', '结束日期')}</label><input id="m_qend" type="date" value="${esc(mq?.periodEndDate || new Date().toISOString().slice(0, 10))}"></div>
      </div>
      <div class="row">
        <button class="m3-btn tonal sm" type="button" onclick="saveClientQuota('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})">${L('Save Quota', 'Kotayı Kaydet', '保存配额')}</button>
        ${mq ? `<button class="m3-btn outlined sm" type="button" onclick="act('/api/client/quota',{op:'reset',mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',tcPreference:${mc.tcPreference}})">${L('Reset', 'Sıfırla', '重置')}</button><button class="m3-btn danger sm" type="button" onclick="act('/api/client/quota',{op:'remove',mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',tcPreference:${mc.tcPreference}})">${L('Remove', 'Kaldır', '移除')}</button>` : ''}
      </div>
    </div>

    <div class="sheet-section">
      ${m3CheckRow('m_sc_en', sc.enabled, `<div class="m3-title-md">${L('Schedule', 'Zaman Planı', '日程')}</div><div class="mut sm">${L('Block or throttle on selected days and hours (click Save below to apply)', 'Belirli gün ve saatlerde engelle/yavaşlat (uygulamak için kaydet)', '在选定的日期和时间段拦截或限速（点击下方保存生效）')}</div>`, `onchange="const b=g('m_sc_body');if(b)b.style.display=this.checked?'flex':'none';"`)}
      ${(!sc.enabled && memberGrp?.schedule?.enabled) ? `<div class="mut sm tnum">${esc(L(`Group inherited (${memberGrp.name}): ${memberGrp.schedule.startTime}–${memberGrp.schedule.endTime}`, `Grup mirası (${memberGrp.name}): ${memberGrp.schedule.startTime}–${memberGrp.schedule.endTime}`, `继承自分组（${memberGrp.name}）：${memberGrp.schedule.startTime}–${memberGrp.schedule.endTime}`))}</div>` : ''}
      <div id="m_sc_body" class="col-sm" style="display:${sc.enabled ? 'flex' : 'none'}">
        <div class="grid-3">
          <div class="field">
            <label for="m_sc_mode">${L('Action', 'Eylem', '动作')}</label>
            <select id="m_sc_mode" onchange="g('m_sc_thr_wrap').style.display=this.value==='throttle'?'flex':'none'">
              <option value="block" ${sc.mode !== 'throttle' ? 'selected' : ''}>${L('Block', 'Engelle', '拦截')}</option>
              <option value="throttle" ${sc.mode === 'throttle' ? 'selected' : ''}>${L('Throttle', 'Hızı düşür', '限速')}</option>
            </select>
          </div>
          <div class="field"><label for="m_sc_start">${L('Start time', 'Başlangıç saati', '开始时间')}</label><input id="m_sc_start" type="time" value="${esc(sc.startTime || '23:00')}"></div>
          <div class="field"><label for="m_sc_end">${L('End time', 'Bitiş saati', '结束时间')}</label><input id="m_sc_end" type="time" value="${esc(sc.endTime || '07:00')}"></div>
        </div>
        <div class="field" id="m_sc_thr_wrap" style="display:${sc.mode === 'throttle' ? 'flex' : 'none'}">
          <label for="m_sc_thr">${L(`Scheduled speed (${speedLabel()})`, `Planlı hız (${speedLabel()})`, `计划速度（${speedLabel()}）`)}</label>
          <input id="m_sc_thr" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="${S.speedUnit === 'mbs' ? '0.1' : '1'}" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${fromMbps(sc.throttleMbps || 1)}">
        </div>
        <div class="row" style="gap:8px">
          ${dayLabels.map(([v, lbl]) => `<label class="check-chip"><input class="m_day" type="checkbox" value="${v}" ${(sc.days || '1234567').includes(v) ? 'checked' : ''}>${lbl}</label>`).join('')}
        </div>
      </div>
      <div><button class="m3-btn tonal sm" type="button" onclick="saveClientSchedule('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})">${L('Save Schedule', 'Zaman Planını Kaydet', '保存日程')}</button></div>
    </div>`;
  } else if (S.sheetTab === 'network') {
    const adBlockOn = !!S.data.network?.dns?.filter?.enabled;
    const sheetEffDns = effectiveClientDnsMode(S.data.network, mc.mac);
    const sheetExistingPol = (S.data.network?.dns?.filter?.clientPolicies || []).find(p => (p.mac || '').toLowerCase() === String(mc.mac || '').toLowerCase()) || null;
    if (!S.sheetDcpDraft || S.sheetDcpDraft.mac !== String(mc.mac || '').toLowerCase()) {
      S.sheetDcpDraft = makeDcpDraft(mc.mac);
    }
    const sd = S.sheetDcpDraft;
    const sheetAbSection = adBlockOn ? `
    <div class="sheet-section" id="sheet_dcp_section">
      <div class="col-sm" style="gap:2px">
        <div class="m3-title-md">${L('AdBlock & SafeSearch', 'AdBlock & SafeSearch', 'AdBlock 与安全搜索')}</div>
        <div class="mut sm">${esc(formatDcpPolicySummary(sheetExistingPol, sheetEffDns))}</div>
      </div>
      ${sheetEffDns !== 'inherit' ? `
        <div class="sheet-notice">${L('Local AdBlock and SafeSearch apply only in Global DNS mode.', 'Yerel AdBlock ve SafeSearch yalnızca Genel DNS modunda geçerlidir.', '本地 AdBlock 和安全搜索仅在全局 DNS 模式下生效。')}</div>
        ${sheetExistingPol ? `<div class="row" style="justify-content:flex-end"><button class="m3-btn text danger sm" type="button" onclick="removeSheetDcpPolicy()">${L('Reset', 'Sıfırla', '重置')}</button></div>` : ''}
      ` : `
        ${renderDcpControlsHtml('sheet_dcp', sd, 'sheet')}
        <div class="row" style="justify-content:${sheetExistingPol ? 'space-between' : 'flex-end'};gap:8px">
          ${sheetExistingPol ? `<button class="m3-btn text danger sm" type="button" onclick="removeSheetDcpPolicy()">${L('Reset', 'Sıfırla', '重置')}</button>` : ''}
          <button class="m3-btn tonal sm" type="button" onclick="saveSheetDcpPolicy()">${L('Save', 'Kaydet', '保存')}</button>
        </div>
      `}
    </div>` : '';
    bodyHtml = `
    <div class="sheet-section">
      <div class="m3-title-md">${L('Per-Device DNS', 'Cihaza Özel DNS', '按设备 DNS')}</div>
      ${(md.mode === 'inherit' && memberGrp && memberGrp.dnsMode && memberGrp.dnsMode !== 'inherit') ? `<div class="mut sm">${esc(L(`Group inherited (${memberGrp.name}): ${memberGrp.dnsMode === 'custom' ? `DNS ${memberGrp.dnsServer}` : 'DNS Bypass'}`, `Grup mirası (${memberGrp.name}): ${memberGrp.dnsMode === 'custom' ? `DNS ${memberGrp.dnsServer}` : 'DNS Muaf'}`, `继承自分组（${memberGrp.name}）：${memberGrp.dnsMode === 'custom' ? `DNS ${memberGrp.dnsServer}` : 'DNS 直连'}`))}</div>` : ''}
      <div class="grid-2">
        <div class="field">
          <label for="m_dns_m">${L('DNS mode', 'DNS modu', 'DNS 模式')}</label>
          <select id="m_dns_m" onchange="const s=g('m_dns_s');if(s)s.disabled=this.value!=='custom';">
            <option value="inherit" ${md.mode === 'inherit' ? 'selected' : ''}>${L('Global', 'Genel', '全局')}</option>
            <option value="custom" ${md.mode === 'custom' ? 'selected' : ''}>${L('Custom DNS', 'Özel DNS', '自定义 DNS')}</option>
            <option value="bypass" ${md.mode === 'bypass' ? 'selected' : ''}>${L('Bypass', 'Muaf', '直连 DNS')}</option>
          </select>
        </div>
        <div class="field">
          <label for="m_dns_s">${L('Custom DNS IPv4', 'Özel DNS IPv4', '自定义 DNS IPv4')}</label>
          <input id="m_dns_s" type="text" value="${esc(md.server || '')}" placeholder="${esc(L('e.g. 1.1.1.1', 'Örn: 1.1.1.1', '例如 1.1.1.1'))}" ${md.mode !== 'custom' ? 'disabled' : ''}>
        </div>
      </div>
      <div><button class="m3-btn tonal sm" type="button" onclick="act('/api/client/dns',{mac:'${esc(mc.mac)}',mode:g('m_dns_m').value,server:g('m_dns_s').value.trim()},L('Device DNS saved','Cihaz DNS kaydedildi', '设备 DNS 已保存'))">${L('Save', 'Kaydet', '保存')}</button></div>
    </div>
    ${sheetAbSection}
    <div class="sheet-section">
      <div class="m3-title-md">${L('Device Priority (QoS)', 'Cihaz Önceliği (QoS)', '设备优先级（QoS）')}</div>
      ${((!mc.qosPriority || mc.qosPriority === 'normal') && memberGrp?.qosPriority && memberGrp.qosPriority !== 'normal') ? `<div class="mut sm">${esc(L(`Group inherited (${memberGrp.name}): QoS ${memberGrp.qosPriority === 'high' ? 'High' : 'Low'}`, `Grup mirası (${memberGrp.name}): QoS ${memberGrp.qosPriority === 'high' ? 'Yüksek' : 'Düşük'}`, `继承自分组（${memberGrp.name}）：QoS ${memberGrp.qosPriority === 'high' ? '高' : '低'}`))}</div>` : ''}
      <div class="row" style="align-items:flex-end">
        <div class="field grow">
          <label for="m_qos_p">${L('Priority class', 'Öncelik sınıfı', '优先级类别')}</label>
          <select id="m_qos_p">
            <option value="high" ${mc.qosPriority === 'high' ? 'selected' : ''}>${L('High priority (EF)', 'Yüksek öncelik (EF)', '高优先级（EF）')}</option>
            <option value="normal" ${!mc.qosPriority || mc.qosPriority === 'normal' ? 'selected' : ''}>${L('Normal priority', 'Normal öncelik', '普通优先级')}</option>
            <option value="low" ${mc.qosPriority === 'low' ? 'selected' : ''}>${L('Low priority (CS1)', 'Düşük öncelik (CS1)', '低优先级（CS1）')}</option>
          </select>
        </div>
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/qos',{mac:'${esc(mc.mac)}',priority:g('m_qos_p').value},L('Priority saved','Öncelik kaydedildi', '优先级已保存'))">${L('Save', 'Kaydet', '保存')}</button>
      </div>
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">${L('Group & Allowlist', 'Grup &amp; Allowlist', '分组与白名单')}</div>
      <div class="row" style="align-items:flex-end">
        <div class="field grow">
          <label for="m_grp_id">${L('Assigned group', 'Atanmış grup', '所属分组')}</label>
          <select id="m_grp_id">
            <option value="" ${!mc.groupId ? 'selected' : ''}>${L('No group', 'Grup yok', '无分组')}</option>
            ${(S.data.network?.groups || []).map(gr => `<option value="${esc(gr.id)}" ${mc.groupId === gr.id ? 'selected' : ''}>${esc(gr.name)}</option>`).join('')}
          </select>
        </div>
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/group',{mac:'${esc(mc.mac)}',groupId:g('m_grp_id').value},L('Group updated','Grup güncellendi', '分组已更新'))">${L('Save', 'Kaydet', '保存')}</button>
      </div>
      <label class="m3-switch-row">
        <div>
          <span class="mut sm">${L('Allowlist mode (DNS and allowed rules only)', 'Allowlist modu (yalnızca DNS ve izinli kurallar)', '白名单模式（仅 DNS 和允许的规则）')}</span>
          <span class="m3-pill" style="margin-left:6px">${L('Instant', 'Anında', '即时生效')}</span>
        </div>
        <input type="checkbox" ${mc.inAllowlist ? 'checked' : ''} onchange="toggleClientAllowlist(this,'${esc(mc.mac)}')">
        <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
      </label>
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">${L('VPN Policy', 'VPN Politikası', 'VPN 策略')}</div>
      <div class="row" style="align-items:flex-end">
        <div class="field grow">
          <label for="m_vpn_a">${L('Routing mode', 'Yönlendirme modu', '路由模式')}</label>
          <select id="m_vpn_a">
            <option value="inherit" ${!mc.vpnAction || mc.vpnAction === 'inherit' ? 'selected' : ''}>${L('Follow global setting', 'Genel ayarı izle', '跟随全局设置')}</option>
            <option value="vpn" ${mc.vpnAction === 'vpn' ? 'selected' : ''}>${L('Route via VPN', "VPN'den geçir", '经 VPN 路由')}</option>
            <option value="bypass" ${mc.vpnAction === 'bypass' ? 'selected' : ''}>${L('Bypass VPN', "VPN'den muaf", '绕过 VPN')}</option>
          </select>
        </div>
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/vpn',{mac:'${esc(mc.mac)}',action:g('m_vpn_a').value},L('VPN policy saved','VPN politikası kaydedildi', 'VPN 策略已保存'))">${L('Save', 'Kaydet', '保存')}</button>
      </div>
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">${L('TTL / Hop-Limit', 'TTL / Atlama Sınırı', 'TTL / 跳数限制')}</div>
      <div class="grid-2">
        <div class="field">
          <label for="m_t4m">${L('IPv4 TTL mode', 'IPv4 TTL modu', 'IPv4 TTL 模式')}</label>
          <select id="m_t4m" onchange="const v=g('m_t4v');if(v)v.disabled=this.value!=='custom';">
            <option value="inherit" ${mto.ipv4Mode === 'inherit' ? 'selected' : ''}>${L('IPv4: Global', 'IPv4: Genel', 'IPv4：全局')}</option>
            <option value="custom" ${mto.ipv4Mode === 'custom' ? 'selected' : ''}>${L('IPv4: Custom', 'IPv4: Özel', 'IPv4：自定义')}</option>
            <option value="bypass" ${mto.ipv4Mode === 'bypass' ? 'selected' : ''}>${L('IPv4: Bypass', 'IPv4: Hariç', 'IPv4：绕过')}</option>
          </select>
        </div>
        <div class="field">
          <label for="m_t4v">${L('IPv4 TTL (1–255)', 'IPv4 TTL (1–255)', 'IPv4 TTL（1–255）')}</label>
          <input id="m_t4v" type="number" min="1" max="255" value="${mto.ipv4Ttl || 65}" ${mto.ipv4Mode !== 'custom' ? 'disabled' : ''}>
        </div>
        <div class="field">
          <label for="m_t6m">${L('IPv6 Hop-Limit mode', 'IPv6 Hop-Limit modu', 'IPv6 跳数模式')}</label>
          <select id="m_t6m" onchange="const v=g('m_t6v');if(v)v.disabled=this.value!=='custom';">
            <option value="inherit" ${mto.ipv6Mode === 'inherit' ? 'selected' : ''}>${L('IPv6: Global', 'IPv6: Genel', 'IPv6：全局')}</option>
            <option value="custom" ${mto.ipv6Mode === 'custom' ? 'selected' : ''}>${L('IPv6: Custom', 'IPv6: Özel', 'IPv6：自定义')}</option>
            <option value="bypass" ${mto.ipv6Mode === 'bypass' ? 'selected' : ''}>${L('IPv6: Bypass', 'IPv6: Hariç', 'IPv6：绕过')}</option>
          </select>
        </div>
        <div class="field">
          <label for="m_t6v">${L('IPv6 Hop-Limit (1–255)', 'IPv6 Hop-Limit (1–255)', 'IPv6 跳数限制（1–255）')}</label>
          <input id="m_t6v" type="number" min="1" max="255" value="${mto.ipv6HopLimit || 65}" ${mto.ipv6Mode !== 'custom' ? 'disabled' : ''}>
        </div>
      </div>
      <div><button class="m3-btn tonal sm" type="button" onclick="act('/api/client/ttl',{mac:'${esc(mc.mac)}',ipv4Mode:g('m_t4m').value,ipv4Ttl:+g('m_t4v').value||65,ipv6Mode:g('m_t6m').value,ipv6HopLimit:+g('m_t6v').value||65},L('TTL saved','TTL kaydedildi', 'TTL 已保存'))">${L('Save TTL', 'TTL Kaydet', '保存 TTL')}</button></div>
    </div>`;
  } else {
    const flowsHtml = (() => {
      if (S.ctModalMac !== mc.mac || !S.ctModalData) return `<div class="mut sm">${L('Loading connections…', 'Bağlantılar yükleniyor…', '正在加载连接…')}</div>`;
      if (!S.ctModalData.ok) return `<div class="sm err-text">${esc(S.ctModalData.error || L('Failed to read', 'Okunamadı', '读取失败'))}</div>`;
      const list = (S.ctModalData.entries || []).slice(0, 20);
      if (!list.length) return `<div class="mut sm">${L('No active IPv4 sessions.', 'Aktif IPv4 oturumu yok.', '没有活动的 IPv4 会话。')}</div>`;
      return list.map(e => `<div class="row between sm" style="padding:6px 0;border-bottom:1px solid color-mix(in srgb, var(--md-outline-variant) 45%, transparent)">
        <div style="min-width:0;flex:1"><strong class="tnum">${esc(e.dstIp)}:${e.dstPort}</strong>${e.service ? ` · ${esc(e.service)}` : ''}<div class="mut sm tnum">${esc(e.protocol.toUpperCase())} ${esc(e.state)}${(e.txBytes + e.rxBytes) > 0 ? ` · ↓ ${fmtB(e.rxBytes)} ↑ ${fmtB(e.txBytes)}` : ''}</div></div>
        <button class="m3-btn danger sm" type="button" onclick="killConntrack('${esc(e.protocol)}','${esc(e.srcIp)}',${e.srcPort},'${esc(e.dstIp)}',${e.dstPort},'${esc(mc.mac)}')">${L('Kill', 'Kes', '终止')}</button>
      </div>`).join('');
    })();
    bodyHtml = `
    <div class="sheet-section">
      <div class="row between">
        <div class="m3-title-md">${L('Active Connections', 'Aktif Bağlantılar', '活动连接')}</div>
        <button class="m3-btn tonal sm" type="button" onclick="loadModalConntrack('${esc(mc.mac)}')">${ico('refresh', 'ico-sm')} ${L('Refresh', 'Yenile', '刷新')}</button>
      </div>
      ${flowsHtml}
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">${L('Policy Diagnostics', 'Politika Tanılaması', '策略诊断')}</div>
      <div class="mut sm">${L('Status', 'Durum', '状态')}: <strong>${esc(mc.policyApplyStatus || L('unknown', 'bilinmiyor', '未知'))}</strong>${mc.policyLastSyncAtMillis ? ` · ${L('Last sync', 'Son senkron', '上次同步')} ${esc(new Date(mc.policyLastSyncAtMillis).toLocaleTimeString(localeTag()))}` : ''}</div>
      <div class="mut sm tnum">${L('Dropped packets', 'Düşürülen paket', '丢包数')}: ↓ ${mc.droppedDownPkts || 0} · ↑ ${mc.droppedUpPkts || 0}</div>
      ${mc.policyLastError ? `<div class="sm err-text">${esc(mc.policyLastError)}</div>` : ''}
    </div>`;
  }

  const isSelfSheet = isViewerDevice(mc.mac, online ? mc.address : '');
  const titleBadgeHtml = isSelfSheet ? ` <span class="m3-pill pri" style="vertical-align:middle">${L('This device', 'Bu cihaz', '本设备')}</span>` : '';
  const metaHtml = `<div class="mut sm tnum">${online ? `<span class="ok-text">● ${L('Online', 'Bağlı', '在线')}</span> · ${esc(mc.address)} · ` : `${L('Offline', 'Çevrimdışı', '离线')} · `}${esc(mc.mac)}</div>
    ${!online ? `<div class="mut sm">${L('Last seen', 'Son görülme', '最近在线')}: ${esc(formatRelativeLastSeen(mc.lastSeenAtMillis))}</div>` : ''}`;
  const tabsHtml = `<div class="m3-tabs" role="tablist" aria-label="${esc(L('Device sections', 'Cihaz bölümleri', '设备分区'))}" onkeydown="onSheetTabKey(event)">
      <button id="sheet-tab-control" class="m3-tab" role="tab" type="button" aria-selected="${S.sheetTab === 'control' ? 'true' : 'false'}" tabindex="${S.sheetTab === 'control' ? '0' : '-1'}" onclick="setSheetTab('control')">${L('Control', 'Kontrol', '控制')}</button>
      <button id="sheet-tab-network" class="m3-tab" role="tab" type="button" aria-selected="${S.sheetTab === 'network' ? 'true' : 'false'}" tabindex="${S.sheetTab === 'network' ? '0' : '-1'}" onclick="setSheetTab('network')">${L('Network', 'Ağ', '网络')}</button>
      <button id="sheet-tab-flows" class="m3-tab" role="tab" type="button" aria-selected="${S.sheetTab === 'flows' ? 'true' : 'false'}" tabindex="${S.sheetTab === 'flows' ? '0' : '-1'}" onclick="setSheetTab('flows')">${L('Connections', 'Bağlantılar', '连接')}</button>
    </div>`;

  const sheetEl = root.querySelector('.m3-side-sheet[data-kind="client"]');
  if (!sheetEl) {
    root.innerHTML = `<div class="sheet-scrim" onclick="if(event.target===this)requestCloseSheet()">
      <aside class="m3-side-sheet" data-kind="client" role="dialog" aria-modal="true" aria-label="${esc(mc.displayName)}" data-mac="${esc(S.sheetMac)}" data-tab="${esc(S.sheetTab)}">
        <div class="sheet-header">
          <div style="min-width:0;flex:1">
            <h2 id="sheet-title" class="m3-title-lg" style="word-break:break-word">${esc(mc.displayName)}${titleBadgeHtml}</h2>
            <div id="sheet-meta">${metaHtml}</div>
          </div>
          <button class="m3-icon-btn" type="button" onclick="requestCloseSheet()" title="${esc(L('Close', 'Kapat', '关闭'))}" aria-label="${esc(L('Close', 'Kapat', '关闭'))}">${ico('close')}</button>
        </div>
        <div id="sheet-tabs" class="sheet-tabs">${tabsHtml}</div>
        <div id="sheet-body" class="sheet-body">${bodyHtml}</div>
      </aside>
    </div>`;
    focusFirstInModal(root.querySelector('.m3-side-sheet[data-kind="client"]'));
  } else {
    sheetEl.setAttribute('aria-label', mc.displayName);
    const titleEl = g('sheet-title');
    const metaEl = g('sheet-meta');
    const tabsEl = g('sheet-tabs');
    const bodyEl = g('sheet-body');
    if (titleEl) titleEl.innerHTML = `${esc(mc.displayName)}${titleBadgeHtml}`;
    if (metaEl) metaEl.innerHTML = metaHtml;
    if (tabsEl) {
      const btns = tabsEl.querySelectorAll('.m3-tab');
      const order = ['control', 'network', 'flows'];
      if (btns.length === 3) {
        btns.forEach((b, i) => {
          const sel = order[i] === S.sheetTab;
          b.setAttribute('aria-selected', sel ? 'true' : 'false');
          b.setAttribute('tabindex', sel ? '0' : '-1');
        });
      } else {
        tabsEl.innerHTML = tabsHtml;
      }
    }
    if (bodyEl) {
      const switched = sheetEl.dataset.tab !== S.sheetTab || sheetEl.dataset.mac !== S.sheetMac;
      bodyEl.innerHTML = bodyHtml;
      if (switched) bodyEl.scrollTop = 0;
    }
    sheetEl.dataset.tab = S.sheetTab;
    sheetEl.dataset.mac = S.sheetMac;
  }
  S.sheetInitialSig = computeClientSheetSig();
  tickCountdowns();
}

/* Custom Duration / Clock Dialog (shared for L2 & Timed Block) */
let lastCustomDialogTrigger = null;
function openCustomDialog(kind, mac, address, tcPreference) {
  if (!S.customDialog) lastCustomDialogTrigger = document.activeElement;
  const d = new Date(Date.now() + 3600_000);
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  S.customDialog = {
    kind, mac, address, tcPreference,
    mode: 'duration',
    hours: '0',
    minutes: kind === 'l2' ? '10' : '45',
    clock: `${hh}:${mm}`,
  };
  renderCustomDialog();
  focusFirstInModal(g('dialog-root')?.querySelector('.m3-dialog'));
}
function closeCustomDialog() {
  const prev = lastCustomDialogTrigger;
  lastCustomDialogTrigger = null;
  S.customDialog = null;
  renderCustomDialog();
  if (prev && prev.isConnected && typeof prev.focus === 'function') {
    requestAnimationFrame(() => prev.focus({ preventScroll: true }));
  }
}
function renderCustomDialog() {
  const root = g('dialog-root');
  if (!root) return;
  const dlg = S.customDialog;
  if (!dlg) { root.innerHTML = ''; return; }
  const isL2 = dlg.kind === 'l2';
  const maxH = isL2 ? 24 : 168;
  root.innerHTML = `<div class="dialog-scrim" onclick="if(event.target===this)closeCustomDialog()">
    <div class="m3-dialog" role="dialog" aria-modal="true" aria-labelledby="custom_dlg_title">
      <h2 id="custom_dlg_title" class="dialog-title">${isL2 ? L('Custom Wi-Fi kick (L2)', 'Özel Wi-Fi uzaklaştırma (L2)', '自定义 Wi-Fi 断开（L2）') : L('Custom timed block', 'Özel süreli engel', '自定义定时拦截')}</h2>
      <div class="m3-connected-group full">
        <button class="m3-cg-btn ${dlg.mode === 'duration' ? 'active' : ''}" aria-pressed="${dlg.mode === 'duration' ? 'true' : 'false'}" type="button" onclick="S.customDialog.mode='duration';renderCustomDialog()">${L('Duration', 'Süre', '时长')}</button>
        <button class="m3-cg-btn ${dlg.mode === 'clock' ? 'active' : ''}" aria-pressed="${dlg.mode === 'clock' ? 'true' : 'false'}" type="button" onclick="S.customDialog.mode='clock';renderCustomDialog()">${L('Pick time', 'Saat seç', '选择时间')}</button>
      </div>
      ${dlg.mode === 'duration' ? `
        <div class="grid-2">
          <div class="field"><label for="cd_h">${L('Hours', 'Saat', '小时')} (0–${maxH})</label><input id="cd_h" type="number" min="0" max="${maxH}" value="${esc(dlg.hours)}" oninput="S.customDialog.hours=this.value"></div>
          <div class="field"><label for="cd_m">${L('Minutes', 'Dakika', '分钟')} (0–59)</label><input id="cd_m" type="number" min="0" max="59" value="${esc(dlg.minutes)}" oninput="S.customDialog.minutes=this.value"></div>
        </div>
        <div class="mut sm">${L(`Enter a duration between 1 minute and ${isL2 ? '24 hours' : '7 days (168 hours)'}.`, `1 dakika ile ${isL2 ? '24 saat' : '7 gün (168 saat)'} arasında bir süre girin.`, `请输入 1 分钟到 ${isL2 ? '24 小时' : '7 天（168 小时）'} 之间的时长。`)}</div>
      ` : `
        <div class="field">
          <label for="cd_t">${L('End time (tomorrow if already passed today)', 'Bitiş saati (bugün geçtiyse yarın uygulanır)', '结束时间（若今天已过则为明天）')}</label>
          <input id="cd_t" type="time" value="${esc(dlg.clock)}" oninput="S.customDialog.clock=this.value">
        </div>
      `}
      <div class="dialog-actions">
        <button class="m3-btn text" type="button" onclick="closeCustomDialog()">${L('Cancel', 'İptal', '取消')}</button>
        <button class="m3-btn" type="button" onclick="confirmCustomDialog()">${isL2 ? L('Kick', "Wi-Fi'dan at", '断开') : L('Block', 'Engelle', '拦截')}</button>
      </div>
    </div>
  </div>`;
}
async function confirmCustomDialog() {
  const dlg = S.customDialog;
  if (!dlg) return;
  const nowSec = Math.floor(Date.now() / 1000);
  let targetEpoch = 0;
  if (dlg.mode === 'duration') {
    const h = parseInt(dlg.hours, 10) || 0;
    const m = parseInt(dlg.minutes, 10) || 0;
    const maxMin = dlg.kind === 'l2' ? 24 * 60 : 7 * 24 * 60;
    const totalMin = h * 60 + m;
    if (h < 0 || m < 0 || m > 59 || totalMin < 1 || totalMin > maxMin) {
      toast(L('Enter a valid duration', 'Geçerli bir süre girin', '请输入有效的时长'), true);
      return;
    }
    targetEpoch = nowSec + totalMin * 60;
  } else {
    const [hh, mm] = String(dlg.clock || '').split(':').map(x => parseInt(x, 10));
    if (isNaN(hh) || isNaN(mm)) { toast(L('Select a valid time', 'Geçerli bir saat seçin', '请选择有效的时间'), true); return; }
    const dt = new Date();
    dt.setHours(hh, mm, 0, 0);
    if (dt.getTime() <= Date.now()) dt.setDate(dt.getDate() + 1);
    targetEpoch = Math.floor(dt.getTime() / 1000);
  }
  const kind = dlg.kind, mac = dlg.mac, address = dlg.address, pref = dlg.tcPreference;
  closeCustomDialog();
  if (kind === 'l2') {
    const dur = Math.min(86400, Math.max(60, targetEpoch - nowSec));
    await kickClient(mac, dur);
  } else {
    await setTimedBlock(mac, address, pref, targetEpoch);
  }
}

/* Client Actions */
async function toggleClientBlock(inputEl, mac, address, tcPreference) {
  const blocked = !inputEl.checked;
  if (blocked && isViewerDevice(mac, address)) {
    const ok = await confirmDialog(
      L('Block internet for this device?', 'Bu cihazın interneti kesilsin mi?', '要切断本设备的互联网访问吗？'),
      L('Block This Device', 'Bu Cihazı Engelle', '拦截本设备'),
      {
        body: L(
          'You are currently using this device to access the console. Blocking internet drops forwarded WAN traffic immediately.',
          'Şu an yönetim paneline bu cihazdan bağlısınız. İnternet erişimini kapatmak WAN çıkış trafiğini anında kesecektir.',
          '您当前正使用本设备访问控制台。禁用互联网访问将立即阻断该设备的外网流量。',
        ),
      },
    );
    if (!ok) {
      inputEl.checked = true;
      return;
    }
  }
  await act('/api/client/block', { mac, address, blocked, tcPreference });
}
async function toggleClientAllowlist(inputEl, mac) {
  const allowlist = !!inputEl.checked;
  if (allowlist) {
    const mLow = String(mac || '').trim().toLowerCase();
    const matchRules = (S.data?.network?.firewall?.rules || []).filter(r => r && r.enabled !== false && r.action === 'accept' && (!r.mac || String(r.mac).toLowerCase() === mLow));
    const isSelf = isViewerDevice(mac, '');
    if (isSelf || matchRules.length === 0) {
      const ok = await confirmDialog(
        L('Enable Allowlist mode for this device?', 'Bu cihaz için Allowlist modu açılsın mı?', '要为该设备启用白名单模式吗？'),
        L('Enable Allowlist', 'Allowlist Aç', '启用白名单'),
        {
          body: matchRules.length === 0
            ? L(
              'There are currently 0 active Allow firewall rules matching this device. All internet traffic (except DNS) will be dropped until you add an Allow rule.',
              'Bu cihazla eşleşen aktif hiçbir "İzin ver" güvenlik duvarı kuralı yok. İzin kuralı ekleyene kadar DNS dışındaki tüm internet trafiği kesilecektir.',
              '当前没有匹配该设备的活动“允许”防火墙规则。在添加允许规则之前，除 DNS 外的所有互联网流量都将被丢弃。',
            )
            : L(
              'Allowlist mode drops all non-DNS internet traffic on this device except destinations explicitly permitted in Firewall rules.',
              'Allowlist modu bu cihazda güvenlik duvarında açıkça izin verilen kurallar dışındaki tüm internet trafiğini düşürür.',
              '白名单模式将丢弃本设备上除防火墙明确允许的目标之外的所有非 DNS 流量。',
            ),
        },
      );
      if (!ok) {
        inputEl.checked = false;
        return;
      }
    }
  }
  await act('/api/client/firewall', { mac, allowlist }, L('Allowlist updated', 'Allowlist güncellendi', '白名单已更新'));
}
async function kickClient(mac, durationSeconds) {
  const durLabel = formatDurationHuman(durationSeconds);
  const devLabel = shortDeviceLabel(mac, S.data);
  if (isViewerDevice(mac, '')) {
    const ok = await confirmDialog(
      L(`Disconnect this device from Wi-Fi for ${durLabel}?`, `Bu cihaz ${durLabel} süreyle Wi-Fi'dan atılsın mı?`, `要将本设备从 Wi-Fi 断开 ${durLabel} 吗？`),
      L('Kick This Device', "Wi-Fi'dan At", '断开本设备'),
      {
        body: L(
          `L2 Wi-Fi kick blocks your current device at the SoftAP layer. You will lose access to this Web Panel immediately and will not be able to cancel it from this browser until ${durLabel} expires (or from the phone itself).`,
          `L2 Wi-Fi uzaklaştırma şu an kullandığınız cihazı doğrudan Wi-Fi AP katmanında engeller. Web Paneline erişiminiz anında kopar ve ${durLabel} dolana kadar (veya telefondan kaldırana kadar) bu tarayıcıdan iptal edemezsiniz.`,
          `L2 Wi-Fi 断开会在无线接入点层拦截您当前的设备。您将立即失去对 Web 面板的访问，在 ${durLabel} 到期前无法从当前浏览器取消（只能从手机端解除）。`,
        ),
      },
    );
    if (!ok) return;
  } else if (durationSeconds >= 900) {
    const ok = await confirmDialog(
      L(`Kick "${devLabel}" from Wi-Fi for ${durLabel}?`, `"${devLabel}" ${durLabel} süreyle Wi-Fi'dan atılsın mı?`, `要将“${devLabel}”从 Wi-Fi 断开 ${durLabel} 吗？`),
      L('Kick from Wi-Fi', "Wi-Fi'dan At", '从 Wi-Fi 断开'),
      {
        body: L(
          'The device will be disconnected from the hotspot and prevented from reconnecting until the timer expires or you cancel it.',
          'Cihaz hotspot ağından düşürülecek ve süre dolana veya siz iptal edene kadar yeniden bağlanamayacak.',
          '设备将从热点断开，在计时结束或您手动取消之前无法重新连接。',
        ),
      },
    );
    if (!ok) return;
  }
  await act('/api/clients/kick', { mac, durationSeconds }, L(`Client kicked for ${durLabel}`, `İstemci ${durLabel} uzaklaştırıldı`, `客户端已被断开 ${durLabel}`));
}
async function cancelKickClient(mac) {
  await act('/api/clients/kick', { mac, cancel: true }, L('L2 kick removed', 'L2 uzaklaştırma kaldırıldı', 'L2 断开已解除'));
}
async function setTimedBlock(mac, address, tcPreference, blockUntilEpoch) {
  if (blockUntilEpoch > 0) {
    const remSec = Math.max(60, blockUntilEpoch - Math.floor(Date.now() / 1000));
    const untilTime = new Date(blockUntilEpoch * 1000).toLocaleTimeString(localeTag(), { hour: '2-digit', minute: '2-digit' });
    if (isViewerDevice(mac, address)) {
      const ok = await confirmDialog(
        L(`Block internet on this device until ${untilTime}?`, `Bu cihazın interneti ${untilTime} saatine kadar engellensin mi?`, `要将本设备断网至 ${untilTime} 吗？`),
        L('Block This Device', 'Bu Cihazı Engelle', '拦截本设备'),
        {
          body: L(
            'This is the device currently connected to the console. Its internet traffic will be dropped until the timer ends or you remove the block.',
            'Bu cihaz şu an yönetim paneline bağlı olan cihazdır. Süre dolana veya engeli kaldırana kadar internet çıkışı kesilecektir.',
            '这是当前连接到控制台的设备。在定时结束或解除拦截前，其互联网访问将被阻断。',
          ),
        },
      );
      if (!ok) return;
    } else if (remSec >= 3600) {
      const devLabel = shortDeviceLabel(mac, S.data);
      const ok = await confirmDialog(
        L(`Block "${devLabel}" until ${untilTime}?`, `"${devLabel}" ${untilTime} saatine kadar engellensin mi?`, `要将“${devLabel}”拦截至 ${untilTime} 吗？`),
        L('Apply Timed Block', 'Süreli Engelle', '应用定时拦截'),
      );
      if (!ok) return;
    }
  }
  await act('/api/client/timed-block', { mac, address, tcPreference, blockUntilEpoch }, blockUntilEpoch > 0 ? L('Timed block applied', 'Süreli engel uygulandı', '定时拦截已应用') : L('Timed block removed', 'Süreli engel kaldırıldı', '定时拦截已移除'));
}
function saveClientQuota(mac, addr, pref) {
  const amt = +g('m_qm').value;
  if (!amt || amt < 1) { toast(L('Enter a quota amount.', 'Bir kota miktarı girin.', '请输入配额数量。'), true); return; }
  const p = g('m_qp').value, s = g('m_qstart').value, e = g('m_qend').value, a = g('m_qa').value;
  if (p === 'custom' && (!s || !e || s > e)) { toast(L('Check the date range', 'Tarih aralığını kontrol et', '请检查日期范围'), true); return; }
  act('/api/client/quota', {
    op: 'set', mac, address: addr, tcPreference: pref,
    period: p, periodStartDate: s, periodEndDate: e, action: a,
    amount: amt, unit: g('m_qu').value,
    throttleMbps: toMbps(g('m_qthr').value, 1),
  }, L('Quota saved', 'Kota kaydedildi', '配额已保存'));
}
function saveClientSchedule(mac, addr, pref) {
  const days = [...document.querySelectorAll('.m_day:checked')].map(el => el.value).join('');
  act('/api/client/schedule', {
    mac, address: addr, tcPreference: pref,
    enabled: g('m_sc_en').checked, mode: g('m_sc_mode').value,
    startTime: g('m_sc_start').value, endTime: g('m_sc_end').value,
    days, throttleMbps: toMbps(g('m_sc_thr').value, 1),
  }, L('Schedule saved', 'Zaman planı kaydedildi', '日程已保存'));
}
function setSpeedUnit(u) {
  if (S.speedUnit === u) return;
  const prevUnit = S.speedUnit;
  const speedFields = [
    ['gp_dl', 0], ['gp_ul', 0], ['gp_thr', 1],
    ['qos_td', 0], ['qos_tu', 0],
    ['m_dl', 0], ['m_ul', 0], ['m_qthr', 1], ['m_sc_thr', 1],
  ];
  const converted = {};
  for (const [fid, minV] of speedFields) {
    const el = g(fid);
    if (el && String(el.value ?? '').trim() !== '') {
      const mbps = parseToMbpsForUnit(el.value, prevUnit, minV);
      converted[fid] = formatMbpsForUnit(mbps, u);
    }
  }
  S.speedUnit = u;
  try { localStorage.setItem('pr_speed_unit', u); } catch (_) {}
  if (S.sheetMac) renderSheet();
  if (S.groupSheet) renderGroupSheet(true);
  renderPage();
  for (const [fid, val] of Object.entries(converted)) {
    const el = g(fid);
    if (el) el.value = val;
  }
}

/* ==================== PAGE 3: WI-FI & GUEST ==================== */
function renderWifiPage(d) {
  const hs = d.hotspot || {};
  const PORTAL_DEFAULT_TITLES = new Set(['Guest Wi-Fi Access', 'Misafir Wi-Fi Erişimi', '访客 Wi-Fi 接入']);
  const PORTAL_DEFAULT_MSGS = new Set(['Accept the terms or enter your access code to continue.', 'Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.', '请接受条款或输入访问码以继续。']);
  const defaultPortalTitle = L('Guest Wi-Fi Access', 'Misafir Wi-Fi Erişimi', '访客 Wi-Fi 接入');
  const defaultPortalMsg = L('Accept the terms or enter your access code to continue.', 'Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.', '请接受条款或输入访问码以继续。');
  const pt = d.network?.portal || { enabled: false, mode: 'clickthrough', title: defaultPortalTitle, message: '', sessionMinutes: 60, vouchers: [], bypassMacs: [] };
  const ptTitleDisplay = (!pt.title || PORTAL_DEFAULT_TITLES.has(pt.title)) ? defaultPortalTitle : pt.title;
  const ptMsgDisplay = (!pt.message || PORTAL_DEFAULT_MSGS.has(pt.message)) ? defaultPortalMsg : pt.message;
  const ns = d.network?.status || {};
  const clients = d.clients || [];
  const bypassMacs = [...new Set((pt.bypassMacs || []).map(m => String(m || '').trim().toLowerCase()).filter(Boolean))];
  const viewerMac = String(d.viewerMac || '').trim().toLowerCase();
  const viewerNotExempt = !!(viewerMac && !bypassMacs.includes(viewerMac));
  const ptNameByMac = Object.fromEntries(buildGroupDeviceOptions(d, [...bypassMacs, ...(ns.portalSessions || []).map(s => s.mac)]).map(x => [x.mac, x.title]));
  const effBand = S.radioBandDraft !== null ? S.radioBandDraft : (hs.forcedBand === 2 || hs.forcedBand === 5 || hs.forcedBand === 6 ? hs.forcedBand : 'auto');
  const effBw = S.radioBwDraft !== null ? S.radioBwDraft : (hs.forcedBandwidthMhz || 0);
  const supports6G = (hs.allowedSapFreqs || []).some(f => Number(f) >= 5925) || hs.forcedBand === 6;
  const forcedBandLabel = hs.forcedBand === 2 ? '2.4 GHz' : (hs.forcedBand === 5 ? '5 GHz' : (hs.forcedBand === 6 ? '6 GHz' : ''));
  const forcedChanLabel = hs.forcedFreqMhz > 0
    ? `${L('Ch', 'K', '信道')}${hs.forcedChannel || '?'} (${hs.forcedFreqMhz} MHz${hs.forcedBandwidthMhz > 0 ? ` · ${hs.forcedBandwidthMhz} MHz` : ''})`
    : '';
  const scanHtml = (() => {
    if (S.hsScanBusy) return `<div class="mut sm">${L('Scanning channels…', 'Kanallar taranıyor…', '正在扫描信道…')}</div>`;
    if (!S.hsScan) return `<div class="mut sm">${L('Click "Scan Channels" to inspect nearby congestion.', 'Çevredeki yoğunluğu görmek için "Kanalları Tara" butonuna basın.', '点击“扫描信道”查看附近信道拥塞情况。')}</div>`;
    const bw = effBw;
    const chs = [...(S.hsScan.channels || [])].sort((a, b) => a.score - b.score).slice(0, 12);
    const maxScore = Math.max(1, ...chs.map(c => c.score || 1));
    return `
      <div class="row" style="gap:6px">
        ${S.hsScan.best24FreqMhz > 0 ? `<button class="m3-btn tonal sm" type="button" onclick="forceHotspotChannel(${S.hsScan.best24FreqMhz},${bw})">${L('Recommended 2.4G:', 'Önerilen 2.4G:', '建议 2.4G：')} ${S.hsScan.best24FreqMhz} MHz</button>` : ''}
        ${S.hsScan.best5FreqMhz > 0 ? `<button class="m3-btn tonal sm" type="button" onclick="forceHotspotChannel(${S.hsScan.best5FreqMhz},${bw})">${L('Recommended 5G:', 'Önerilen 5G:', '建议 5G：')} ${S.hsScan.best5FreqMhz} MHz</button>` : ''}
      </div>
      <div class="col-sm">
        ${chs.map(c => {
          const pct = Math.min(100, Math.round(((c.score || 0) / maxScore) * 100));
          const cls = pct >= 66 ? 'high' : (pct >= 33 ? 'mid' : 'low');
          const isLocked = hs.forcedFreqMhz === c.freqMhz;
          return `<div class="ch-row">
            <span class="tnum" style="min-width:110px"><strong>${L('Ch', 'K', '信道')}${c.channel}</strong> (${esc(c.band)})</span>
            <div class="ch-bar-wrap"><div class="ch-bar-fill ${cls}" style="width:${pct}%"></div></div>
            <span class="mut sm tnum" style="min-width:60px;text-align:right">${c.apCount} ${L('APs', 'ağ', 'AP 数')}</span>
            <button class="m3-btn ${isLocked ? '' : 'tonal'} sm" type="button" onclick="forceHotspotChannel(${c.freqMhz},${bw})">${isLocked ? L('Locked', 'Seçili', '已锁定') : L('Select', 'Seç', '选择')}</button>
          </div>`;
        }).join('')}
      </div>`;
  })();

  const bandDirty = S.radioBandDraft !== null && S.radioBandDraft !== (hs.forcedBand || 'auto');
  const bwDirty = hs.forcedFreqMhz > 0 && S.radioBwDraft !== null && S.radioBwDraft !== (hs.forcedBandwidthMhz || 0);
  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('SoftAP Radio & Channel Scanner', 'SoftAP Radyo &amp; Kanal Tarayıcı', 'SoftAP 无线电与信道扫描')}</h2><div class="mut sm">${L('Band/channel overrides take effect when hotspot restarts; the password is kept unchanged.', 'Bant/kanal zorlaması hotspot yeniden açıldığında uygulanır; parola değiştirilmez.', '频段/信道覆盖在热点重启后生效；密码保持不变。')}</div></div>
      <div class="row" style="gap:6px">
        ${(bandDirty || bwDirty) ? `<span class="m3-pill warn">${L('Unsaved', 'Kaydedilmemiş', '未保存')}</span>` : ''}
        ${forcedBandLabel ? `<span class="m3-pill ok">${L('Band:', 'Bant:', '频段：')} ${esc(forcedBandLabel)}</span>` : ''}
        ${forcedChanLabel ? `<span class="m3-pill ok tnum">${esc(forcedChanLabel)}</span>` : ''}
        <span class="m3-pill pri">${esc(hs.securityLabel || 'SoftAP')}${hs.countryCode ? ` · ${esc(hs.countryCode)}` : ''}</span>
      </div>
    </div>
    ${hs.restartPending ? `<div class="m3-inline-banner warn">
      <span>${L('Restart pending — live SoftAP radio is still running on the previous band/channel. Restart hotspot to apply the saved override.', 'Yeniden başlatma bekliyor — canlı SoftAP radyosu hâlâ önceki bant/kanalda çalışıyor. Kayıtlı zorlamayı devreye almak için hotspot\'u yeniden başlatın.', '等待重启 — 当前 SoftAP 仍运行在旧频段/信道。重启热点以应用已保存的设置。')}</span>
      <button class="m3-btn tonal sm" type="button" onclick="restartHotspotForRadio()" ${d.hotspotBoot?.helperAvailable === false ? 'disabled' : ''}>${ico('refresh', 'ico-sm')} ${L('Restart Hotspot', "Hotspot'u Yeniden Başlat", '重启热点')}</button>
    </div>` : ''}
    <div class="kv-strip">
      <div class="kv-item"><div class="m3-label">${L('Network Name (SSID)', 'Ağ Adı (SSID)', '网络名称（SSID）')}</div><div class="stat-value">${esc(hs.ssid || '—')}</div></div>
      <div class="kv-item"><div class="m3-label">${L('Live Radio', 'Canlı Radyo', '当前无线电')}</div><div class="stat-value tnum" style="font-size:17px">${hs.activeFreqMhz > 0 ? `${L('Ch', 'K', '信道')}${hs.activeChannel} (${hs.activeFreqMhz} MHz)` : esc(hs.bandLabel || '—')}</div><div class="stat-sub">${esc([hs.activeBandwidthLabel, hs.wifiStandardLabel].filter(Boolean).join(' · '))}</div></div>
      <div class="kv-item"><div class="m3-label">${L('Capabilities', 'Özellikler', '支持能力')}</div><div class="stat-value" style="font-size:17px">${hs.wifi6Enabled ? 'Wi-Fi 6' : L('Standard', 'Standart', '标准')}${hs.apClientIsolation ? ` · ${L('L2 Isolated', 'L2 İzole', 'L2 隔离')}` : ''}</div><div class="stat-sub">${esc((hs.supportedFeatures || []).slice(0, 3).join(', '))}</div></div>
    </div>
    <div class="row" style="gap:8px;align-items:center">
      <div class="m3-connected-group">
        <button class="m3-cg-btn ${effBand === 'auto' ? 'active' : ''}" aria-pressed="${effBand === 'auto' ? 'true' : 'false'}" type="button" onclick="S.radioBandDraft='auto';renderPage()">${L('Band: Auto', 'Bant: Oto', '频段：自动')}</button>
        <button class="m3-cg-btn ${effBand === 2 ? 'active' : ''}" aria-pressed="${effBand === 2 ? 'true' : 'false'}" type="button" onclick="S.radioBandDraft=2;renderPage()">2.4 GHz</button>
        <button class="m3-cg-btn ${effBand === 5 ? 'active' : ''}" aria-pressed="${effBand === 5 ? 'true' : 'false'}" type="button" onclick="S.radioBandDraft=5;renderPage()">5 GHz</button>
        ${supports6G ? `<button class="m3-cg-btn ${effBand === 6 ? 'active' : ''}" aria-pressed="${effBand === 6 ? 'true' : 'false'}" type="button" onclick="S.radioBandDraft=6;renderPage()">6 GHz</button>` : ''}
      </div>
      <button class="m3-btn sm" type="button" onclick="applyHotspotBand()">${L('Apply Band', 'Bandı Uygula', '应用频段')}</button>
    </div>
    <div class="divider"></div>
    <div class="row" style="gap:8px;align-items:flex-end;flex-wrap:wrap">
      <div class="field" style="min-width:170px">
        <label for="hs_bw">${L('Locked channel width', 'Sabit kanal genişliği', '锁定信道带宽')}</label>
        <select id="hs_bw" onchange="S.radioBwDraft=+this.value||0;renderPage()">
          <option value="0" ${effBw === 0 ? 'selected' : ''}>${L('Auto', 'Otomatik', '自动')}</option>
          <option value="20" ${effBw === 20 ? 'selected' : ''}>20 MHz</option>
          <option value="40" ${effBw === 40 ? 'selected' : ''}>40 MHz</option>
          <option value="80" ${effBw === 80 ? 'selected' : ''}>80 MHz</option>
        </select>
      </div>
      ${hs.forcedFreqMhz > 0 ? `<button class="m3-btn sm" type="button" onclick="forceHotspotChannel(${hs.forcedFreqMhz}, S.radioBwDraft ?? (${hs.forcedBandwidthMhz || 0}))" ${bwDirty ? '' : 'disabled'}>${L('Apply Width', 'Genişliği Uygula', '应用带宽')}</button>` : ''}
      <button class="m3-btn tonal sm" type="button" onclick="scanHotspotChannels()" ${S.hsScanBusy ? 'disabled' : ''}>${ico('search', 'ico-sm')} ${L('Scan Channels', 'Kanalları Tara', '扫描信道')}</button>
      <button class="m3-btn outlined sm" type="button" onclick="forceHotspotChannel(null,0)" ${hs.forcedFreqMhz > 0 ? '' : 'disabled'}>${L('Set Channel Auto', 'Kanalı Otomatik Yap', '将信道设为自动')}</button>
    </div>
    ${scanHtml}
  </section>

  ${(() => {
    const pDraft = S.portalDraft;
    const ptDirty = !!pDraft;
    const effPtEn = pDraft ? pDraft.enabled : !!pt.enabled;
    const effPtMode = pDraft?.mode || pt.mode || 'clickthrough';
    const effPtDur = pDraft?.sessionMinutes ?? (pt.sessionMinutes || 60);
    const effPtTitle = pDraft ? pDraft.title : ptTitleDisplay;
    const effPtMsg = pDraft ? pDraft.message : ptMsgDisplay;
    const vUsesMap = ns.portalVoucherUses || {};
    const nowEpochSec = Math.floor(Date.now() / 1000);
    return `<section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Captive Portal & Guest Codes', 'Captive Portal &amp; Misafir Kodları', '认证门户与访客码')}</h2><div class="mut sm">${L('Splash page, timed voucher codes (:8088), and manual session grants', 'Karşılama sayfası, süreli voucher kodları (:8088) ve manuel oturum izni', '认证页面、限时兑换码（:8088）和手动会话授权')}</div></div>
      <div class="row" style="gap:6px">
        <span id="pt_dirty_pill" class="m3-pill warn"${ptDirty ? '' : ' hidden'}>${L('Unsaved', 'Kaydedilmemiş', '未保存')}</span>
        <span class="m3-pill ${ns.portalActive ? 'ok' : ''}">${ns.portalActive ? L(`Active · ${ns.portalSessionsCount || 0} sessions`, `Aktif · ${ns.portalSessionsCount || 0} oturum`, `已启用 · ${ns.portalSessionsCount || 0} 个会话`) : L('Inactive', 'Pasif', '未启用')}</span>
      </div>
    </div>
    ${m3CheckRow('pt_en', effPtEn, `<span>${L('Enable Captive Portal', 'Captive Portal etkin', '启用认证门户')}</span>`, `onchange="const b=g('pt_body');if(b)b.style.display=this.checked?'flex':'none';onPortalFormEdit()"`)}
    <div id="pt_body" class="col-sm" style="display:${effPtEn ? 'flex' : 'none'}">
      <div class="grid-3">
        <div class="field"><label for="pt_mode">${L('Auth Mode', 'Doğrulama Modu', '认证模式')}</label>
          <select id="pt_mode" onchange="onPortalFormEdit()">
            <option value="clickthrough" ${effPtMode === 'clickthrough' ? 'selected' : ''}>${L('One-click accept', 'Tek tık onay', '一键接受')}</option>
            <option value="voucher" ${effPtMode === 'voucher' ? 'selected' : ''}>${L('Voucher code', 'Erişim kodu (Voucher)', '兑换码')}</option>
            <option value="both" ${effPtMode === 'both' ? 'selected' : ''}>${L('Accept or code', 'Onay veya kod', '接受或输入兑换码')}</option>
          </select>
        </div>
        <div class="field"><label for="pt_dur">${L('Session Duration (min)', 'Oturum Süresi (dk)', '会话时长（分钟）')}</label><input id="pt_dur" type="number" min="5" max="43200" value="${esc(effPtDur)}" oninput="onPortalFormEdit()"></div>
        <div class="field"><label for="pt_title">${L('Portal Title', 'Portal Başlığı', '门户标题')}</label><input id="pt_title" type="text" value="${esc(effPtTitle)}" placeholder="${esc(defaultPortalTitle)}" oninput="onPortalFormEdit()"></div>
      </div>
      <div class="field"><label for="pt_msg">${L('Welcome Message', 'Karşılama Mesajı', '欢迎语')}</label><input id="pt_msg" type="text" value="${esc(effPtMsg)}" placeholder="${esc(defaultPortalMsg)}" oninput="onPortalFormEdit()"></div>
    </div>
    <div class="row">
      <button class="m3-btn" type="button" onclick="savePortal()">${L('Save Portal Settings', 'Portal Ayarlarını Kaydet', '保存门户设置')}</button>
      <button id="pt_discard_btn" class="m3-btn text" type="button"${ptDirty ? '' : ' hidden'} onclick="discardPortalDraft()">${L('Discard', 'Vazgeç', '放弃')}</button>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Guest Codes, Exempt Devices & Sessions', 'Misafir Kodları, Muaf Cihazlar &amp; Oturumlar', '访客码、免认证设备与会话')}</h2><div class="mut sm">${L('Changes below apply immediately.', 'Aşağıdaki işlemler anında uygulanır.', '以下更改立即生效。')}</div></div>
    </div>
    <div class="row between" style="align-items:center">
      <h3 class="m3-title-md">${L('Exempt Devices (Skip Portal)', 'Muaf Cihazlar (Portalı Atla)', '免认证设备（跳过门户）')} (${bypassMacs.length})</h3>
      ${viewerNotExempt ? `<button class="m3-btn tonal sm" type="button" onclick="exemptViewerInPortal()">${L('+ Exempt This Device', '+ Bu Cihazı Muaf Tut', '+ 免认证本设备')}</button>` : ''}
    </div>
    <div class="m3-segmented-list">
      ${bypassMacs.map(mac => `<div class="m3-list-item static">
        <span class="m3-item-body">
          <span class="m3-item-title">${esc(ptNameByMac[mac] || L('Unnamed device', 'Adsız cihaz', '未命名设备'))}</span>
          <span class="m3-item-sub mono tnum">${esc(mac)}</span>
        </span>
        <button class="m3-btn danger sm" type="button" onclick="removePortalBypass('${esc(mac)}')">${L('Remove', 'Kaldır', '移除')}</button>
      </div>`).join('') || `<div class="mut sm">${L('No exempt devices configured.', 'Muaf cihaz tanımlı değil.', '暂无免认证设备。')}</div>`}
    </div>
    <div class="row" style="align-items:flex-end">
      <div class="field grow">
        <label for="pt_bmac">${L('Device to exempt', 'Muaf tutulacak cihaz', '免认证设备')}</label>
        <select id="pt_bmac">
          <option value="">${L('Select device to exempt…', 'Muaf tutulacak cihaz seç…', '选择免认证设备…')}</option>
          ${renderDeviceSelectOptions(d, { excludeMacs: bypassMacs })}
        </select>
      </div>
      <button class="m3-btn tonal" type="button" onclick="addPortalBypass()">${L('+ Add', '+ Ekle', '+ 添加')}</button>
    </div>
    <div class="divider"></div>
    <div class="row between"><h3 class="m3-title-md">${L('Voucher Codes', 'Erişim Kodları', '兑换码')} (${(pt.vouchers || []).length})</h3></div>
    <div class="table-wrap">
      <table class="m3-table">
        <thead><tr><th>${L('Code', 'Kod', '兑换码')}</th><th>${L('Label', 'Etiket', '标签')}</th><th>${L('Duration', 'Süre', '时长')}</th><th>${L('Uses', 'Kullanım', '使用次数')}</th><th></th></tr></thead>
        <tbody>
          ${(pt.vouchers || []).map(v => {
            const vCodeUp = String(v.code || '').toUpperCase();
            const vUsed = Number(vUsesMap[vCodeUp]) || 0;
            const vMax = Number(v.maxUses) || 1;
            const vExhausted = vUsed >= vMax;
            return `<tr>
            <td><code class="inline">${esc(v.code)}</code></td>
            <td>${esc(v.label || L('Guest', 'Misafir', '访客'))}</td>
            <td class="tnum">${v.durationMinutes} ${L('min', 'dk', '分钟')}</td>
            <td class="tnum"><span class="m3-pill ${vExhausted ? 'err' : ''}">${vUsed} / ${vMax}</span></td>
            <td style="text-align:right;white-space:nowrap">
              <button class="m3-btn tonal sm" type="button" onclick="copyText('${esc(v.code)}',L('Code copied','Kod kopyalandı', '兑换码已复制'))">${ico('copy', 'ico-sm')} ${L('Copy', 'Kopyala', '复制')}</button>
              <button class="m3-btn danger sm" type="button" onclick="removePortalVoucher('${esc(v.code)}')">${L('Delete', 'Sil', '删除')}</button>
            </td>
          </tr>`;
          }).join('') || `<tr><td colspan="5" class="mut">${L('No voucher codes yet.', 'Henüz erişim kodu yok.', '暂无兑换码。')}</td></tr>`}
        </tbody>
      </table>
    </div>
    <div class="grid-4" style="align-items:end">
      <div class="field"><label for="pt_vlbl">${L('Guest label', 'Misafir etiketi', '访客标签')}</label><input id="pt_vlbl" type="text" placeholder="${esc(L('e.g. Guest', 'örn. Misafir', '例如：访客'))}"></div>
      <div class="field"><label for="pt_vdur">${L('Duration (min)', 'Süre (dk)', '时长（分钟）')}</label><input id="pt_vdur" type="number" min="1" value="60"></div>
      <div class="field"><label for="pt_vmax">${L('Max uses', 'Kullanım hakkı', '最大使用次数')}</label><input id="pt_vmax" type="number" min="1" value="1"></div>
      <button class="m3-btn tonal" type="button" onclick="genPortalVoucher()">${L('+ Generate Code', '+ Kod Üret', '+ 生成兑换码')}</button>
    </div>
    <div class="divider"></div>
    <h3 class="m3-title-md">${L('Grant Manual Session', 'Manuel Oturum İzni Ver', '手动授权会话')}</h3>
    <div class="row" style="align-items:flex-end">
      <div class="field grow">
        <label for="pt_gmac">${L('Device', 'Cihaz', '设备')}</label>
        <select id="pt_gmac">
          <option value="">${L('Select device…', 'Cihaz seç…', '选择设备…')}</option>
          ${renderDeviceSelectOptions(d)}
        </select>
      </div>
      <div class="field" style="width:130px">
        <label for="pt_gdur">${L('Duration (min)', 'Süre (dk)', '时长（分钟）')}</label>
        <input id="pt_gdur" type="number" min="5" max="43200" value="60">
      </div>
      <button class="m3-btn tonal" type="button" onclick="grantPortalSession()">${L('Grant', 'İzin Ver', '授权')}</button>
    </div>
    ${(ns.portalSessions || []).length ? `
    <div class="m3-segmented-list">
      ${ns.portalSessions.map(s => {
        const smac = String(s.mac || '').toLowerCase();
        const sname = ptNameByMac[smac] || s.mac;
        const remMin = Math.max(0, Math.ceil(((s.expiresAtEpoch || 0) - nowEpochSec) / 60));
        const expClock = s.expiresAtEpoch ? new Date(s.expiresAtEpoch * 1000).toLocaleTimeString(localeTag(), { hour: '2-digit', minute: '2-digit' }) : '';
        return `<div class="m3-list-item static">
        <span class="m3-item-body">
          <span class="m3-item-title">${esc(sname)}</span>
          <span class="m3-item-sub mono tnum">${esc([sname !== s.mac ? s.mac : '', s.ip || '', s.voucherCode ? `${L('Code', 'Kod', '兑换码')}: ${s.voucherCode}` : '', s.expiresAtEpoch ? L(`${remMin}m left (${expClock})`, `${remMin} dk kaldı (${expClock})`, `剩余 ${remMin} 分钟（${expClock}）`) : ''].filter(Boolean).join(' · '))}</span>
        </span>
        <button class="m3-btn danger sm" type="button" onclick="revokePortalSession('${esc(s.mac)}')">${L('Revoke', 'Kes', '撤销')}</button>
      </div>`;
      }).join('')}
    </div>` : ''}
  </section>`;
  })()}`;
}

async function scanHotspotChannels() {
  S.hsScanBusy = true;
  renderPage();
  try {
    const r = await api('/api/hotspot/scan', {});
    S.hsScan = r;
    toast(L(`${(r.networks || []).length} networks analyzed`, `${(r.networks || []).length} ağ analiz edildi`, `已分析 ${(r.networks || []).length} 个网络`));
  } catch (e) {
    toast(e.message, true);
  } finally {
    S.hsScanBusy = false;
    renderPage();
  }
}
async function applyHotspotBand() {
  const hs = S.data?.hotspot || {};
  const effBand = S.radioBandDraft !== null ? S.radioBandDraft : (hs.forcedBand || 'auto');
  const band = effBand === 'auto' ? null : effBand;
  const r = await act('/api/hotspot/radio', { band }, L('Hotspot band updated (applies on next hotspot restart)', 'Hotspot bandı ayarlandı (hotspot yeniden açılınca geçerli)', '热点频段已更新（下次热点重启后生效）'));
  if (r) { S.radioBandDraft = null; renderPage(); }
}
async function forceHotspotChannel(freqMhz, bandwidthMhz) {
  const r = await act('/api/hotspot/radio', { freqMhz, bandwidthMhz: bandwidthMhz || 0 }, L('Hotspot channel updated (applies on next hotspot restart)', 'Hotspot kanalı ayarlandı (hotspot yeniden açılınca geçerli)', '热点信道已更新（下次热点重启后生效）'));
  if (r) { S.radioBwDraft = null; renderPage(); }
}
async function restartHotspotForRadio() {
  const ok = await confirmDialog(
    L('Restart hotspot now to apply radio settings?', 'Radyo ayarlarını uygulamak için hotspot şimdi yeniden başlatılsın mı?', '现在重启热点以应用无线电设置吗？'),
    L('Restart Hotspot', "Hotspot'u Yeniden Başlat", '重启热点'),
    {
      tone: 'primary',
      body: L(
        'Connected Wi-Fi devices (including this browser) will briefly disconnect for a few seconds and automatically reconnect with the new band/channel.',
        'Bağlı Wi-Fi cihazları (bu tarayıcı dahil) birkaç saniyeliğine kopacak ve yeni bant/kanalla otomatik olarak tekrar bağlanacaktır.',
        '已连接的 Wi-Fi 设备（包括当前浏览器）将短暂断开几秒钟，随后使用新频段/信道自动重连。',
      ),
    },
  );
  if (!ok) return;
  await act('/api/hotspot/toggle', { action: 'restart' }, L('Hotspot restarting…', 'Hotspot yeniden başlatılıyor…', '热点正在重启…'));
}
function capturePortalFormDraft() {
  const pt = S.data?.network?.portal || {};
  const PORTAL_DEFAULT_TITLES = new Set(['Guest Wi-Fi Access', 'Misafir Wi-Fi Erişimi', '访客 Wi-Fi 接入']);
  const PORTAL_DEFAULT_MSGS = new Set(['Accept the terms or enter your access code to continue.', 'Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.', '请接受条款或输入访问码以继续。']);
  const savedTitle = (!pt.title || PORTAL_DEFAULT_TITLES.has(pt.title)) ? L('Guest Wi-Fi Access', 'Misafir Wi-Fi Erişimi', '访客 Wi-Fi 接入') : pt.title;
  const savedMsg = (!pt.message || PORTAL_DEFAULT_MSGS.has(pt.message)) ? L('Accept the terms or enter your access code to continue.', 'Devam etmek için koşulları onaylayın veya erişim kodunuzu girin.', '请接受条款或输入访问码以继续。') : pt.message;
  const prev = S.portalDraft || {};
  const draft = {
    enabled: g('pt_en') ? g('pt_en').checked : (prev.enabled ?? !!pt.enabled),
    mode: g('pt_mode') ? g('pt_mode').value : (prev.mode ?? (pt.mode || 'clickthrough')),
    sessionMinutes: g('pt_dur') ? g('pt_dur').value : (prev.sessionMinutes ?? String(pt.sessionMinutes || 60)),
    title: g('pt_title') ? g('pt_title').value : (prev.title ?? savedTitle),
    message: g('pt_msg') ? g('pt_msg').value : (prev.message ?? savedMsg),
  };
  const dirty = draft.enabled !== !!pt.enabled ||
    draft.mode !== (pt.mode || 'clickthrough') ||
    String(draft.sessionMinutes || '').trim() !== String(pt.sessionMinutes || 60) ||
    String(draft.title || '').trim() !== String(savedTitle || '').trim() ||
    String(draft.message || '').trim() !== String(savedMsg || '').trim();
  S.portalDraft = dirty ? draft : null;
}
function onPortalFormEdit() {
  capturePortalFormDraft();
  S.portalDraftVersion++;
  const dirty = !!S.portalDraft;
  const pill = g('pt_dirty_pill');
  if (pill) pill.hidden = !dirty;
  const btn = g('pt_discard_btn');
  if (btn) btn.hidden = !dirty;
}
function discardPortalDraft() {
  S.portalDraft = null;
  S.portalDraftVersion++;
  renderPage();
}
function exemptViewerInPortal() {
  capturePortalFormDraft();
  const vm = String(S.data?.viewerMac || '').trim().toLowerCase();
  if (!vm) return;
  const cur = S.data?.network?.portal || { enabled: false, mode: 'clickthrough', bypassMacs: [], vouchers: [] };
  const existing = (cur.bypassMacs || []).map(m => String(m || '').trim().toLowerCase()).filter(Boolean);
  if (existing.includes(vm)) return;
  act('/api/network/portal', { portal: { ...cur, bypassMacs: [...existing, vm] } }, L('This device exempted from portal', 'Bu cihaz portaldan muaf tutuldu', '本设备已免除门户认证'));
}
async function savePortal() {
  const cur = S.data?.network?.portal || {};
  const enabled = g('pt_en').checked;
  const mode = g('pt_mode').value;
  const vouchers = cur.vouchers || [];
  const vUses = S.data?.network?.status?.portalVoucherUses || {};
  const validVouchers = vouchers.filter(v => v && v.enabled !== false && (!v.maxUses || (Number(vUses[String(v.code || '').toUpperCase()]) || 0) < v.maxUses));
  if (enabled && mode === 'voucher' && validVouchers.length === 0) {
    toast(L('Generate at least one active voucher code before enabling Voucher-only mode, or choose "Accept or code".', 'Sadece erişim kodu modunu açmadan önce en az bir geçerli kod üretin veya "Onay veya kod" modunu seçin.', '启用仅兑换码模式前请至少生成一个有效兑换码，或选择“接受或输入兑换码”。'), true);
    return;
  }
  const bypassMacs = (cur.bypassMacs || []).map(m => String(m || '').trim().toLowerCase()).filter(Boolean);
  const vm = String(S.data?.viewerMac || '').trim().toLowerCase();
  if (enabled && vm && !bypassMacs.includes(vm)) {
    const ok = await confirmDialog(
      L('Save Captive Portal without exempting this device?', 'Bu cihaz muaf tutulmadan Captive Portal kaydedilsin mi?', '不将本设备设为免认证就保存门户设置吗？'),
      L('Save Anyway', 'Yine de Kaydet', '仍然保存'),
      {
        body: L(
          'Your current management device is not in Exempt Devices, so this browser will also be redirected to the Captive Portal splash page. You can click "+ Exempt This Device" below first to avoid interruption.',
          'Şu an kullandığınız yönetim cihazı Muaf Cihazlar listesinde değil; bu tarayıcı da misafir karşılama ekranına yönlendirilecektir. Kesinti yaşamamak için önce aşağıdaki "+ Bu Cihazı Muaf Tut" butonunu kullanabilirsiniz.',
          '您当前的管理设备不在免认证设备列表中，因此当前浏览器也会被重定向到门户认证页。可先点击下方的“+ 免认证本设备”避免中断。',
        ),
      },
    );
    if (!ok) return;
  }
  const draftVersion = S.portalDraftVersion;
  const r = await act('/api/network/portal', {
    portal: {
      enabled, mode,
      title: g('pt_title').value.trim(), message: g('pt_msg').value.trim(),
      sessionMinutes: +g('pt_dur').value || 60,
      bypassMacs: cur.bypassMacs || [], vouchers,
    },
  }, L('Captive portal saved', 'Captive portal kaydedildi', '认证门户已保存'));
  if (r && S.portalDraftVersion === draftVersion) { S.portalDraft = null; renderPage(); }
}
function addPortalBypass() {
  capturePortalFormDraft();
  const mac = String(g('pt_bmac')?.value || '').trim().toLowerCase();
  if (!mac) { toast(L('Select a device', 'Cihaz seçin', '请选择设备'), true); return; }
  const cur = S.data?.network?.portal || { enabled: false, mode: 'clickthrough', bypassMacs: [], vouchers: [] };
  const existing = (cur.bypassMacs || []).map(m => String(m || '').trim().toLowerCase()).filter(Boolean);
  if (existing.includes(mac)) { toast(L('Device is already exempt', 'Cihaz zaten muaf', '该设备已在免认证列表中'), true); return; }
  act('/api/network/portal', { portal: { ...cur, bypassMacs: [...existing, mac] } }, L('Exempt device added', 'Muaf cihaz eklendi', '已添加免认证设备'));
}
function removePortalBypass(rawMac) {
  capturePortalFormDraft();
  const mac = String(rawMac || '').trim().toLowerCase();
  if (!mac) return;
  const cur = S.data?.network?.portal || {};
  const list = (cur.bypassMacs || []).map(m => String(m || '').trim().toLowerCase()).filter(Boolean);
  const idx = list.indexOf(mac);
  const next = list.filter(m => m !== mac);
  act(
    '/api/network/portal',
    { portal: { ...cur, bypassMacs: next } },
    L('Exempt device removed', 'Muaf cihaz kaldırıldı', '已移除免认证设备'),
    idx >= 0 ? {
      actionLabel: L('Undo', 'Geri al', '撤销'),
      onAction: () => {
        const latest = S.data?.network?.portal || {};
        const prev = (latest.bypassMacs || []).map(m => String(m || '').trim().toLowerCase()).filter(Boolean);
        if (!prev.includes(mac)) {
          prev.splice(Math.min(idx, prev.length), 0, mac);
          act('/api/network/portal', { portal: { ...latest, bypassMacs: prev } }, L('Exempt device restored', 'Muaf cihaz geri alındı', '已恢复免认证设备'));
        }
      },
    } : null,
  );
}
function genPortalVoucher() {
  capturePortalFormDraft();
  const cur = S.data?.network?.portal || { enabled: false, mode: 'voucher', bypassMacs: [], vouchers: [] };
  const alpha = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let code = '';
  for (let i = 0; i < 8; i++) { if (i === 4) code += '-'; code += alpha[Math.floor(Math.random() * alpha.length)]; }
  const list = [...(cur.vouchers || []), {
    code, label: (g('pt_vlbl').value || '').trim() || L('Guest', 'Misafir', '访客'),
    durationMinutes: +g('pt_vdur').value || 60, maxUses: +g('pt_vmax').value || 1, enabled: true,
  }];
  act('/api/network/portal', { portal: { ...cur, vouchers: list } }, L(`Code generated: ${code}`, `Kod üretildi: ${code}`, `兑换码已生成：${code}`));
}
async function quickVoucherFromOverview() {
  const cur = S.data?.network?.portal || { enabled: false, mode: 'voucher', bypassMacs: [], vouchers: [] };
  const portalReady = !!cur.enabled && (cur.mode === 'voucher' || cur.mode === 'both');
  let nextEnabled = !!cur.enabled;
  let nextMode = cur.mode || 'voucher';
  const nextBypass = [...new Set((cur.bypassMacs || []).map(m => String(m || '').trim().toLowerCase()).filter(Boolean))];
  const vm = String(S.data?.viewerMac || '').trim().toLowerCase();
  if (!portalReady) {
    const ok = await confirmDialog(
      L('Enable Captive Portal for guest codes?', 'Misafir kodu için Captive Portal açılsın mı?', '为访客码启用认证门户吗？'),
      L('Enable & Generate Code', 'Portalı Aç ve Kod Üret', '启用并生成访客码'),
      {
        tone: 'primary',
        body: !cur.enabled
          ? L(
            `Captive Portal is currently off, so guest codes are not requested on Wi-Fi yet. Enabling Voucher Portal activates the guest sign-in screen${vm ? ' and automatically exempts this device so your session is not interrupted' : ''}.`,
            `Captive Portal şu an kapalı olduğu için Wi-Fi'a bağlananlardan kod istenmiyor. Onaylarsanız Erişim Kodlu Portal açılacak${vm ? ' ve bu yönetim cihazı kesinti yaşamamanız için otomatik muaf tutulacak' : ''}.`,
            `认证门户当前未开启，连接 Wi-Fi 时不会要求输入访客码。确认后将启用兑换码门户${vm ? '，并自动将本管理设备加入免认证列表以免中断会话' : ''}。`,
          )
          : L(
            'Captive Portal is currently in One-click accept mode (no code required). Switch mode to "Accept or code" and generate a 60-minute guest code?',
            'Captive Portal şu an şifresiz "Tek tık onay" modunda. Mod "Onay veya kod" olarak güncellenip 60 dakikalık misafir kodu üretilsin mi?',
            '认证门户当前为“一键接受”模式（无需访客码）。是否切换为“接受或输入兑换码”并生成 60 分钟访客码？',
          ),
      },
    );
    if (!ok) return;
    nextEnabled = true;
    nextMode = cur.enabled && cur.mode === 'clickthrough' ? 'both' : 'voucher';
    if (vm && !nextBypass.includes(vm)) nextBypass.push(vm);
  }
  const alpha = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let code = '';
  for (let i = 0; i < 8; i++) { if (i === 4) code += '-'; code += alpha[Math.floor(Math.random() * alpha.length)]; }
  const list = [...(cur.vouchers || []), { code, label: L('Quick Guest', 'Hızlı Misafir', '快速访客'), durationMinutes: 60, maxUses: 1, enabled: true }];
  const r = await act('/api/network/portal', { portal: { ...cur, enabled: nextEnabled, mode: nextMode, bypassMacs: nextBypass, vouchers: list } }, L(`Guest code: ${code}`, `Misafir kodu: ${code}`, `访客码：${code}`));
  if (r) copyText(code, L(`Guest code copied: ${code}`, `Misafir kodu kopyalandı: ${code}`, `访客码已复制：${code}`));
}
function removePortalVoucher(code) {
  capturePortalFormDraft();
  const cur = S.data?.network?.portal || {};
  const list = cur.vouchers || [];
  const idx = list.findIndex(v => v.code === code);
  const removed = idx >= 0 ? list[idx] : null;
  act(
    '/api/network/portal',
    { portal: { ...cur, vouchers: list.filter(v => v.code !== code) } },
    L('Code deleted', 'Kod silindi', '兑换码已删除'),
    removed ? {
      actionLabel: L('Undo', 'Geri al', '撤销'),
      onAction: () => {
        const latest = S.data?.network?.portal || {};
        const prev = [...(latest.vouchers || [])];
        if (!prev.some(v => v.code === removed.code)) {
          prev.splice(Math.min(idx, prev.length), 0, removed);
          act('/api/network/portal', { portal: { ...latest, vouchers: prev } }, L('Code restored', 'Kod geri alındı', '兑换码已恢复'));
        }
      },
    } : null,
  );
}
function grantPortalSession() {
  capturePortalFormDraft();
  const mac = g('pt_gmac')?.value || '';
  if (!mac) { toast(L('Select a device', 'Cihaz seçin', '请选择设备'), true); return; }
  act('/api/portal/session/grant', { mac, durationMinutes: +g('pt_gdur')?.value || 60 }, L('Portal session granted', 'Portal oturumu açıldı', '门户会话已授权'));
}
function revokePortalSession(mac) {
  capturePortalFormDraft();
  act('/api/portal/session/revoke', { mac }, L('Session revoked', 'Oturum kesildi', '会话已撤销'));
}

/* ==================== PAGE 4: DNS & SECURITY ==================== */
function getHotspotDnsMode(net) {
  if (net?.dns?.filter?.enabled) return 'adblock';
  if (net?.dns?.enabled) return 'custom';
  return 'default';
}
function isDnsFormDraftDirty(net, draft) {
  if (!draft) return false;
  const pf = net?.dns?.filter || {};
  const srvMode = getHotspotDnsMode(net);
  if ((S.dnsDraftMode || srvMode) !== srvMode) return true;
  if ((draft.server || '').trim() !== (net?.dns?.server || '1.1.1.1').trim()) return true;
  if (!!draft.enforce !== (net?.dns?.enforce !== false)) return true;
  if ((draft.upstreamMode || 'udp') !== (pf.upstreamMode || 'udp')) return true;
  if ((draft.upstreamUrl || '').trim() !== (pf.upstreamUrl || '').trim()) return true;
  const sortStr = a => [...(a || [])].sort().join(',');
  if (sortStr(draft.categories) !== sortStr(pf.categories || ['ads', 'malware'])) return true;
  if ((draft.customBlockText || '').trim() !== (pf.customBlock || []).join('\n').trim()) return true;
  if ((draft.customAllowText || '').trim() !== (pf.customAllow || []).join('\n').trim()) return true;
  const savedLoc = (pf.localRecords || []).map(r => `${r.domain} ${r.ipv4}`).join('\n').trim();
  if ((draft.localRecordsText || '').trim() !== savedLoc) return true;
  if (!!draft.autoRouterLan !== (pf.autoRouterLan !== false)) return true;
  if (!!draft.autoDhcpLan !== !!pf.autoDhcpLan) return true;
  const pss = pf.safeSearch || { enabled: false, google: true, youtube: true, bing: true, youtubeMode: 'strict' };
  const dss = draft.safeSearch || pss;
  if (!!dss.enabled !== !!pss.enabled) return true;
  if ((dss.google !== false) !== (pss.google !== false)) return true;
  if ((dss.youtube !== false) !== (pss.youtube !== false)) return true;
  if ((dss.bing !== false) !== (pss.bing !== false)) return true;
  if ((dss.youtubeMode || 'strict') !== (pss.youtubeMode || 'strict')) return true;
  return false;
}
function captureDnsFormDraft() {
  const net = S.data?.network || {};
  const pf = net.dns?.filter || {};
  const prev = S.dnsFormDraft || {};
  const pss = prev.safeSearch || pf.safeSearch || { enabled: false, google: true, youtube: true, bing: true, youtubeMode: 'strict' };
  const draft = {
    server: g('dns_srv') ? g('dns_srv').value : (prev.server ?? (net.dns?.server || '1.1.1.1')),
    enforce: g('dns_enf') ? g('dns_enf').checked : (prev.enforce ?? (net.dns?.enforce !== false)),
    upstreamMode: g('df_mode') ? g('df_mode').value : (prev.upstreamMode ?? (pf.upstreamMode || 'udp')),
    upstreamUrl: g('df_url') ? g('df_url').value : (prev.upstreamUrl ?? (pf.upstreamUrl || '')),
    categories: g('df_en_marker') ? [...document.querySelectorAll('.df_cat:checked')].map(el => el.value) : (prev.categories ?? [...(pf.categories || ['ads', 'malware'])]),
    customBlockText: g('df_blk') ? g('df_blk').value : (prev.customBlockText ?? (pf.customBlock || []).join('\n')),
    customAllowText: g('df_alw') ? g('df_alw').value : (prev.customAllowText ?? (pf.customAllow || []).join('\n')),
    localRecordsText: g('df_loc') ? g('df_loc').value : (prev.localRecordsText ?? (pf.localRecords || []).map(r => `${r.domain} ${r.ipv4}`).join('\n')),
    autoRouterLan: g('df_lan') ? g('df_lan').checked : (prev.autoRouterLan ?? (pf.autoRouterLan !== false)),
    autoDhcpLan: g('df_dhcplan') ? g('df_dhcplan').checked : (prev.autoDhcpLan ?? !!pf.autoDhcpLan),
    safeSearch: g('df_ss_en') ? {
      enabled: g('df_ss_en').checked,
      google: g('df_ss_g') ? g('df_ss_g').checked : true,
      youtube: g('df_ss_yt') ? g('df_ss_yt').checked : true,
      bing: g('df_ss_b') ? g('df_ss_b').checked : true,
      youtubeMode: g('df_ss_ytm')?.value || 'strict',
    } : { ...pss },
  };
  S.dnsFormDraft = isDnsFormDraftDirty(net, draft) ? draft : null;
}
function onDnsFormEdit() {
  captureDnsFormDraft();
  const net = S.data?.network || {};
  const serverMode = getHotspotDnsMode(net);
  const dnsDirty = (S.dnsDraftMode !== null && S.dnsDraftMode !== serverMode) || !!S.dnsFormDraft;
  const pill = g('dns_dirty_pill');
  if (pill) pill.hidden = !dnsDirty;
  const btn = g('dns_discard_btn');
  if (btn) btn.hidden = !dnsDirty;
  const presetWrap = g('dns_preset_chips');
  if (presetWrap) {
    const curSrv = (g('dns_srv')?.value || '').trim();
    presetWrap.querySelectorAll('.m3-filter-chip').forEach(chip => {
      const on = !!chip.dataset.ip && chip.dataset.ip === curSrv;
      chip.classList.toggle('active', on);
      chip.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
  }
}
function setHotspotDnsMode(mode) {
  captureDnsFormDraft();
  S.dnsDraftMode = mode;
  renderPage();
}
function discardDnsDraft() {
  S.dnsDraftMode = null;
  S.dnsFormDraft = null;
  renderPage();
}
function saveDnsSection() {
  return runDnsFilterMutation(async () => {
    const net = S.data?.network || {};
    const mode = S.dnsDraftMode || getHotspotDnsMode(net);
    const prevFilter = net.dns?.filter || {};
    const d = S.dnsFormDraft;
    const prevSS = prevFilter.safeSearch || {};
    const ssMarker = g('df_ss_en');
    const dns = {
      enabled: mode === 'custom',
      server: (g('dns_srv') ? g('dns_srv').value : (d?.server ?? net.dns?.server ?? '1.1.1.1')).trim() || '1.1.1.1',
      enforce: g('dns_enf') ? g('dns_enf').checked : (d?.enforce ?? (net.dns?.enforce !== false)),
      filter: {
        ...prevFilter,
        enabled: mode === 'adblock',
        upstreamMode: g('df_mode')?.value || d?.upstreamMode || prevFilter.upstreamMode || 'udp',
        upstreamUrl: (g('df_url') ? g('df_url').value : (d?.upstreamUrl ?? prevFilter.upstreamUrl ?? '')).trim(),
        categories: g('df_en_marker') ? [...document.querySelectorAll('.df_cat:checked')].map(el => el.value) : (d?.categories ?? prevFilter.categories ?? ['ads', 'malware']),
        customBlock: g('df_blk') ? parseDomainLines(g('df_blk').value) : (d ? parseDomainLines(d.customBlockText) : (prevFilter.customBlock || [])),
        customAllow: g('df_alw') ? parseDomainLines(g('df_alw').value) : (d ? parseDomainLines(d.customAllowText) : (prevFilter.customAllow || [])),
        localRecords: g('df_loc') ? parseLocalRecordLines(g('df_loc').value) : (d ? parseLocalRecordLines(d.localRecordsText) : (prevFilter.localRecords || [])),
        autoRouterLan: g('df_lan') ? g('df_lan').checked : (d?.autoRouterLan ?? (prevFilter.autoRouterLan !== false)),
        autoDhcpLan: g('df_dhcplan') ? g('df_dhcplan').checked : (d?.autoDhcpLan ?? !!prevFilter.autoDhcpLan),
        safeSearch: ssMarker ? {
          enabled: ssMarker.checked,
          google: g('df_ss_g') ? g('df_ss_g').checked : true,
          youtube: g('df_ss_yt') ? g('df_ss_yt').checked : true,
          bing: g('df_ss_b') ? g('df_ss_b').checked : true,
          youtubeMode: g('df_ss_ytm')?.value || prevSS.youtubeMode || 'strict',
        } : (d?.safeSearch ?? prevFilter.safeSearch ?? { enabled: false, google: true, youtube: true, bing: true, youtubeMode: 'strict' }),
        blocklists: prevFilter.blocklists || [],
        clientPolicies: prevFilter.clientPolicies || [],
      },
    };
    const r = await act('/api/network', { dns }, L('DNS settings saved', 'DNS ayarları kaydedildi', 'DNS 设置已保存'));
    if (r) {
      S.dnsDraftMode = null;
      S.dnsFormDraft = null;
    }
  });
}
const DNS_BLOCKLIST_PRESETS = [
  { id: 'oisd-small', name: 'OISD Small', url: 'https://small.oisd.nl' },
  { id: 'hagezi-light', name: 'HaGeZi Light', url: 'https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/light-onlydomains.txt' },
  { id: 'stevenblack', name: 'StevenBlack', url: 'https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts' },
  { id: 'adguard-dns', name: 'AdGuard DNS', url: 'https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt' },
];
let _dnsFilterQueue = Promise.resolve();
let _dnsFilterPending = 0;
function runDnsFilterMutation(fn) {
  captureDnsFormDraft();
  _dnsFilterPending++;
  S.dnsFilterMutating = true;
  renderPage();
  const job = _dnsFilterQueue.then(async () => {
    try {
      return await fn();
    } finally {
      _dnsFilterPending = Math.max(0, _dnsFilterPending - 1);
      if (_dnsFilterPending === 0) S.dnsFilterMutating = false;
      renderPage();
    }
  });
  _dnsFilterQueue = job.catch(() => {});
  return job;
}
async function saveDnsFilterPatch(patch, msg, toastOpts = null) {
  const net = S.data?.network;
  if (!net) return false;
  const f = { ...(net.dns?.filter || {}), ...patch };
  return await act('/api/network', { dns: { ...(net.dns || {}), filter: f } }, msg, toastOpts);
}
async function syncBlocklistsInner() {
  captureDnsFormDraft();
  S.blBusy = true;
  renderPage();
  try {
    const r = await api('/api/dns/blocklists/refresh', {});
    if (r.ok) toast(r.message || L('Blocklists updated', 'Blok listeleri güncellendi', '拦截列表已更新'));
    else toast(r.error || L('Blocklist sync failed', 'Liste eşitleme başarısız', '列表同步失败'), true);
    await loadDnsLog();
    if (typeof refresh === 'function') await refresh(false, true);
  } catch (e) {
    toast(e.message, true);
  } finally {
    S.blBusy = false;
    renderPage();
  }
}
function addBlocklistPreset(id) {
  return runDnsFilterMutation(async () => {
    const preset = DNS_BLOCKLIST_PRESETS.find(p => p.id === id);
    if (!preset) return;
    const list = [...(S.data?.network?.dns?.filter?.blocklists || [])];
    if (list.some(x => x.id === preset.id || x.url === preset.url)) {
      toast(L('Blocklist already added', 'Liste zaten ekli', '拦截列表已存在'), true);
      return;
    }
    if (list.length >= 8) {
      toast(L('Maximum 8 blocklists allowed', 'En fazla 8 liste eklenebilir', '最多允许添加 8 个列表'), true);
      return;
    }
    list.push({ id: preset.id, name: preset.name, url: preset.url, enabled: true });
    const ok = await saveDnsFilterPatch({ blocklists: list }, L(`${preset.name} added`, `${preset.name} eklendi`, `已添加 ${preset.name}`));
    if (ok) await syncBlocklistsInner();
  });
}
function addCustomBlocklist() {
  const name = (g('bl_name')?.value || '').trim();
  const url = (g('bl_url')?.value || '').trim();
  if (!url.startsWith('https://')) {
    toast(L('Blocklist URL must start with https://', 'Blok listesi URL\'si https:// ile başlamalı', '拦截列表 URL 必须以 https:// 开头'), true);
    return;
  }
  return runDnsFilterMutation(async () => {
    const list = [...(S.data?.network?.dns?.filter?.blocklists || [])];
    if (list.length >= 8) {
      toast(L('Maximum 8 blocklists allowed', 'En fazla 8 liste eklenebilir', '最多允许添加 8 个列表'), true);
      return;
    }
    const rawId = (name || url.replace(/^https:\/\//, '').split('/')[0] || 'list')
      .toLowerCase().replace(/[^a-z0-9_-]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 26) || 'list';
    let id = rawId;
    let n = 2;
    while (list.some(x => x.id === id)) { id = `${rawId.slice(0, 22)}-${n++}`; }
    list.push({ id, name: (name || id).slice(0, 40), url, enabled: true });
    const ok = await saveDnsFilterPatch({ blocklists: list }, L('Blocklist added', 'Blok listesi eklendi', '拦截列表已添加'));
    if (ok) await syncBlocklistsInner();
  });
}
function toggleBlocklist(idx) {
  return runDnsFilterMutation(async () => {
    const list = [...(S.data?.network?.dns?.filter?.blocklists || [])];
    if (!list[idx]) return;
    list[idx] = { ...list[idx], enabled: !list[idx].enabled };
    await saveDnsFilterPatch({ blocklists: list }, L('Blocklist updated', 'Blok listesi güncellendi', '拦截列表已更新'));
  });
}
async function removeBlocklist(idx) {
  const bl = (S.data?.network?.dns?.filter?.blocklists || [])[idx];
  if (!bl) return;
  const name = bl.name || bl.id || '';
  const confirmed = await confirmDialog(
    L(`Delete blocklist "${name}"?`, `"${name}" blok listesi silinsin mi?`, `确定删除拦截列表“${name}”吗？`),
    L('Delete', 'Sil', '删除'),
  );
  if (!confirmed) return;
  return runDnsFilterMutation(async () => {
    const list = [...(S.data?.network?.dns?.filter?.blocklists || [])].filter((_, i) => i !== idx);
    await saveDnsFilterPatch({ blocklists: list }, L('Blocklist removed', 'Blok listesi silindi', '拦截列表已删除'));
  });
}
function syncBlocklists() {
  return runDnsFilterMutation(syncBlocklistsInner);
}
function effectiveClientDnsMode(net, mac) {
  const m = (mac || '').trim().toLowerCase();
  const explicit = (net?.dns?.clients || []).find(r => (r.mac || '').toLowerCase() === m && r.mode && r.mode !== 'inherit');
  if (explicit) return explicit.mode;
  const grp = (net?.groups || []).find(gr => gr.dnsMode && gr.dnsMode !== 'inherit' && (gr.members || []).some(gm => (gm || '').toLowerCase() === m));
  if (grp) return grp.dnsMode;
  return 'inherit';
}
const DNS_POLICY_CATEGORIES = ['ads', 'malware', 'adult', 'social', 'gambling'];
function makeDcpDraft(rawMac) {
  const mac = String(rawMac || '').trim().toLowerCase();
  const existing = mac
    ? (S.data?.network?.dns?.filter?.clientPolicies || []).find(p => (p.mac || '').toLowerCase() === mac)
    : null;
  const std = new Set(DNS_POLICY_CATEGORIES);
  const extra = [...new Set((existing?.extraCategories || []).map(c => String(c || '').toLowerCase().trim()).filter(c => std.has(c)))].sort();
  const exSet = new Set(extra);
  const disabled = [...new Set((existing?.disabledCategories || []).map(c => String(c || '').toLowerCase().trim()).filter(c => std.has(c) && !exSet.has(c)))].sort();
  return {
    mac,
    abMode: existing?.forceAdBlock ? 'force' : (existing?.bypassAdBlock ? 'bypass' : 'default'),
    ssMode: existing?.forceSafeSearch ? 'force' : (existing?.bypassSafeSearch ? 'bypass' : 'default'),
    extraCategories: extra,
    disabledCategories: disabled,
    showCats: extra.length > 0 || disabled.length > 0,
  };
}
function formatDcpPolicySummary(pol, effDnsMode = 'inherit') {
  if (effDnsMode && effDnsMode !== 'inherit') {
    return L('Local AdBlock is bypassed by DNS mode', 'Yerel AdBlock, DNS modu nedeniyle atlanıyor', '当前 DNS 模式已绕过本地 AdBlock');
  }
  if (!pol) {
    return L('Using global AdBlock & SafeSearch', 'Genel AdBlock & SafeSearch uygulanıyor', '正在使用全局 AdBlock 与安全搜索');
  }
  const catSum = summarizeGroupCategories(pol.extraCategories, pol.disabledCategories);
  return [
    pol.bypassAdBlock ? L('Bypass AdBlock', 'AdBlock Muaf', '跳过 AdBlock') : '',
    pol.forceAdBlock ? L('Force AdBlock', 'AdBlock Zorla', '强制 AdBlock') : '',
    pol.forceSafeSearch ? L('Force SafeSearch', 'SafeSearch Zorla', '强制安全搜索') : '',
    pol.bypassSafeSearch ? L('Bypass SafeSearch', 'SafeSearch Muaf', '跳过安全搜索') : '',
    catSum,
  ].filter(Boolean).join(' · ') || L('Using global AdBlock & SafeSearch', 'Genel AdBlock & SafeSearch uygulanıyor', '正在使用全局 AdBlock 与安全搜索');
}
function renderDcpControlsHtml(prefix, dr, scope) {
  const catSum = summarizeGroupCategories(dr.extraCategories, dr.disabledCategories);
  const hasStd = DNS_POLICY_CATEGORIES.some(c => dr.extraCategories.includes(c) || dr.disabledCategories.includes(c));
  return `
    <div class="col-sm">
      <span class="m3-label">AdBlock</span>
      <div id="${prefix}_ab_group" class="m3-connected-group full">
        <button class="m3-cg-btn ${dr.abMode === 'default' ? 'active' : ''}" aria-pressed="${dr.abMode === 'default' ? 'true' : 'false'}" data-val="default" type="button" onclick="setDcpMode('${scope}','ab','default')">${L('Default', 'Varsayılan', '默认')}</button>
        <button class="m3-cg-btn ${dr.abMode === 'force' ? 'active' : ''}" aria-pressed="${dr.abMode === 'force' ? 'true' : 'false'}" data-val="force" type="button" onclick="setDcpMode('${scope}','ab','force')">${L('Force', 'Zorla', '强制')}</button>
        <button class="m3-cg-btn ${dr.abMode === 'bypass' ? 'active' : ''}" aria-pressed="${dr.abMode === 'bypass' ? 'true' : 'false'}" data-val="bypass" type="button" onclick="setDcpMode('${scope}','ab','bypass')">${L('Bypass', 'Muaf', '跳过')}</button>
      </div>
    </div>
    <div class="col-sm">
      <span class="m3-label">SafeSearch</span>
      <div id="${prefix}_ss_group" class="m3-connected-group full">
        <button class="m3-cg-btn ${dr.ssMode === 'default' ? 'active' : ''}" aria-pressed="${dr.ssMode === 'default' ? 'true' : 'false'}" data-val="default" type="button" onclick="setDcpMode('${scope}','ss','default')">${L('Default', 'Varsayılan', '默认')}</button>
        <button class="m3-cg-btn ${dr.ssMode === 'force' ? 'active' : ''}" aria-pressed="${dr.ssMode === 'force' ? 'true' : 'false'}" data-val="force" type="button" onclick="setDcpMode('${scope}','ss','force')">${L('Force', 'Zorla', '强制')}</button>
        <button class="m3-cg-btn ${dr.ssMode === 'bypass' ? 'active' : ''}" aria-pressed="${dr.ssMode === 'bypass' ? 'true' : 'false'}" data-val="bypass" type="button" onclick="setDcpMode('${scope}','ss','bypass')">${L('Bypass', 'Muaf', '跳过')}</button>
      </div>
    </div>
    <div class="col-sm">
      <div class="row between" style="align-items:center">
        <button class="m3-btn text sm" type="button" onclick="toggleDcpCats('${scope}')">${L('Category overrides', 'Kategori kuralları', '类别规则')} · <span id="${prefix}_cat_sum">${esc(catSum || L('Default', 'Genel', '默认'))}</span> <span id="${prefix}_cat_ico">${ico(dr.showCats ? 'expandLess' : 'expandMore', 'ico-sm')}</span></button>
        <button id="${prefix}_cat_reset" class="m3-btn text sm" type="button"${hasStd ? '' : ' hidden'} onclick="resetDcpCats('${scope}')">${L('Reset', 'Sıfırla', '重置')}</button>
      </div>
      <div id="${prefix}_cats_wrap" class="cat-override-list"${dr.showCats ? '' : ' hidden'}>
        ${DNS_POLICY_CATEGORIES.map(cat => {
          const mode = dr.extraCategories.includes(cat) ? 'extra' : (dr.disabledCategories.includes(cat) ? 'disabled' : 'default');
          return `<div class="cat-override-row" data-scope="${scope}" data-cat="${cat}">
            <span class="cat-override-title">${esc(dnsCategoryLabel(cat))}</span>
            <div class="m3-connected-group">
              <button class="m3-cg-btn ${mode === 'default' ? 'active' : ''}" aria-pressed="${mode === 'default' ? 'true' : 'false'}" data-val="default" type="button" onclick="setDcpCat('${scope}','${cat}','default')">${L('Default', 'Genel', '默认')}</button>
              <button class="m3-cg-btn ${mode === 'extra' ? 'active' : ''}" aria-pressed="${mode === 'extra' ? 'true' : 'false'}" data-val="extra" type="button" onclick="setDcpCat('${scope}','${cat}','extra')">${L('Block', 'Engelle', '拦截')}</button>
              <button class="m3-cg-btn ${mode === 'disabled' ? 'active' : ''}" aria-pressed="${mode === 'disabled' ? 'true' : 'false'}" data-val="disabled" type="button" onclick="setDcpCat('${scope}','${cat}','disabled')">${L('Allow', 'İzin ver', '放行')}</button>
            </div>
          </div>`;
        }).join('')}
      </div>
    </div>`;
}
function dcpDraftComparable(dr) {
  if (!dr) return '';
  return JSON.stringify({
    mac: dr.mac || '',
    abMode: dr.abMode || 'default',
    ssMode: dr.ssMode || 'default',
    extraCategories: [...(dr.extraCategories || [])].sort(),
    disabledCategories: [...(dr.disabledCategories || [])].sort(),
  });
}
function getDcpDraftAndPrefix(scope) {
  if (scope === 'sheet') return { dr: S.sheetDcpDraft, prefix: 'sheet_dcp' };
  if (scope === 'dcp_sheet') return { dr: S.dcpSheet?.draft || null, prefix: 'dcp' };
  return { dr: null, prefix: 'dcp' };
}
function setDcpMode(scope, field, val) {
  const { dr, prefix } = getDcpDraftAndPrefix(scope);
  if (!dr) return;
  if (field === 'ab') dr.abMode = val;
  else dr.ssMode = val;
  const grp = g(`${prefix}_${field}_group`);
  if (grp) {
    grp.querySelectorAll('.m3-cg-btn').forEach(btn => {
      const on = btn.dataset.val === val;
      btn.classList.toggle('active', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
  }
}
function toggleDcpCats(scope) {
  const { dr, prefix } = getDcpDraftAndPrefix(scope);
  if (!dr) return;
  dr.showCats = !dr.showCats;
  const wrap = g(`${prefix}_cats_wrap`);
  if (wrap) wrap.hidden = !dr.showCats;
  const icoEl = g(`${prefix}_cat_ico`);
  if (icoEl) icoEl.innerHTML = ico(dr.showCats ? 'expandLess' : 'expandMore', 'ico-sm');
}
function updateDcpCatsDom(scope, cat) {
  const { dr, prefix } = getDcpDraftAndPrefix(scope);
  if (!dr) return;
  const mode = dr.extraCategories.includes(cat) ? 'extra' : (dr.disabledCategories.includes(cat) ? 'disabled' : 'default');
  const row = document.querySelector(`.cat-override-row[data-scope="${scope}"][data-cat="${cat}"]`);
  if (row) {
    row.querySelectorAll('.m3-cg-btn').forEach(btn => {
      const on = btn.dataset.val === mode;
      btn.classList.toggle('active', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
  }
  const hasStd = DNS_POLICY_CATEGORIES.some(c => dr.extraCategories.includes(c) || dr.disabledCategories.includes(c));
  const resetBtn = g(`${prefix}_cat_reset`);
  if (resetBtn) resetBtn.hidden = !hasStd;
  const sumEl = g(`${prefix}_cat_sum`);
  if (sumEl) sumEl.textContent = summarizeGroupCategories(dr.extraCategories, dr.disabledCategories) || L('Default', 'Genel', '默认');
}
function setDcpCat(scope, cat, mode) {
  const { dr } = getDcpDraftAndPrefix(scope);
  if (!dr) return;
  const ex = new Set(dr.extraCategories);
  const dis = new Set(dr.disabledCategories);
  ex.delete(cat); dis.delete(cat);
  if (mode === 'extra') ex.add(cat);
  else if (mode === 'disabled') dis.add(cat);
  dr.extraCategories = [...ex].sort();
  dr.disabledCategories = [...dis].sort();
  updateDcpCatsDom(scope, cat);
}
function resetDcpCats(scope) {
  const { dr } = getDcpDraftAndPrefix(scope);
  if (!dr) return;
  const std = new Set(DNS_POLICY_CATEGORIES);
  dr.extraCategories = dr.extraCategories.filter(c => !std.has(c));
  dr.disabledCategories = dr.disabledCategories.filter(c => !std.has(c));
  DNS_POLICY_CATEGORIES.forEach(c => updateDcpCatsDom(scope, c));
}
function openDcpSheet(rawMac = '') {
  if (!S.sheetMac && !S.groupSheet && !S.dcpSheet) rememberModalTrigger();
  if (S.page === 'security') captureDnsFormDraft();
  S.sheetMac = null;
  S.groupSheet = null;
  const mac = String(rawMac || '').trim().toLowerCase();
  const draft = makeDcpDraft(mac);
  S.dcpSheet = { editingMac: mac || null, initial: dcpDraftComparable(draft), draft };
  renderDcpSheet();
}
function editDnsClientPolicy(rawMac) {
  openDcpSheet(rawMac);
}
function onSelectDcpSheetMac(rawMac) {
  if (!S.dcpSheet) return;
  const draft = makeDcpDraft(rawMac);
  S.dcpSheet.draft = draft;
  S.dcpSheet.initial = dcpDraftComparable(draft);
  renderDcpSheet(true);
}
function isDcpSheetDirty() {
  return !!(S.dcpSheet && dcpDraftComparable(S.dcpSheet.draft) !== S.dcpSheet.initial);
}
async function requestCloseDcpSheet() {
  if (!S.dcpSheet) return;
  if (isDcpSheetDirty()) {
    const ok = await confirmDialog(
      L('Discard unsaved changes to this exception?', 'Bu istisnadaki kaydedilmemiş değişikliklerden vazgeçilsin mi?', '要放弃对此例外的未保存更改吗？'),
      L('Discard', 'Vazgeç', '放弃'),
    );
    if (!ok) return;
  }
  S.dcpSheet = null;
  const root = g('sheet-root');
  if (root) root.innerHTML = '';
  restoreModalTriggerFocus();
}
function renderDcpSheet(preserveScroll = false) {
  const root = g('sheet-root');
  if (!root) return;
  const ds = S.dcpSheet;
  if (!ds || !S.data) { root.innerHTML = ''; return; }
  const prevBody = preserveScroll ? g('dcp-sheet-body') : null;
  const prevScroll = prevBody ? prevBody.scrollTop : 0;
  const clientPolicies = S.data?.network?.dns?.filter?.clientPolicies || [];
  const mac = String(ds.draft.mac || '').trim().toLowerCase();
  const existing = mac ? clientPolicies.find(p => (p.mac || '').toLowerCase() === mac) : null;
  const effDns = mac ? effectiveClientDnsMode(S.data?.network, mac) : 'inherit';
  const blMutDisabled = S.dnsFilterMutating ? 'disabled' : '';
  const titleText = existing
    ? L('Edit device exception', 'Cihaz istisnasını düzenle', '编辑设备例外')
    : L('New device exception', 'Yeni cihaz istisnası', '新建设备例外');
  const subtitleText = L('Overrides global AdBlock and SafeSearch for a single device.', 'Tek bir cihaz için genel AdBlock ve SafeSearch kurallarını geçersiz kılar.', '为单个设备覆盖全局 AdBlock 和安全搜索规则。');
  const extraMacs = clientPolicies.map(p => p.mac).filter(Boolean);
  const devOpts = buildGroupDeviceOptions(S.data, extraMacs);
  const devOpt = devOpts.find(x => x.mac === mac);
  const devTitle = devOpt?.title || L('Unnamed device', 'Adsız cihaz', '未命名设备');

  const bodyHtml = `
    <div class="sheet-section">
      ${ds.editingMac ? `
        <span class="m3-label">${L('Device', 'Cihaz', '设备')}</span>
        <div class="m3-list-item static">
          <span class="m3-item-body">
            <span class="row" style="gap:6px;min-width:0;flex-wrap:nowrap"><span class="m3-item-title">${esc(devTitle)}</span>${devOpt?.isViewer ? `<span class="m3-pill pri">${L('This device', 'Bu cihaz', '本设备')}</span>` : ''}</span>
            <span class="m3-item-sub mono tnum">${esc(mac)}</span>
          </span>
        </div>
      ` : `
        <div class="field">
          <label for="dcp_mac">${L('Device', 'Cihaz', '设备')}</label>
          <select id="dcp_mac" onchange="onSelectDcpSheetMac(this.value)" ${blMutDisabled}>
            <option value="">${L('Select device…', 'Cihaz seç…', '选择设备…')}</option>
            ${renderDeviceSelectOptions(S.data, { selectedMac: mac, extraMacs })}
          </select>
        </div>
      `}
      ${mac && effDns !== 'inherit' ? `<div class="sheet-notice">${L('Local AdBlock and SafeSearch apply only in Global DNS mode.', 'Yerel AdBlock ve SafeSearch yalnızca Genel DNS modunda geçerlidir.', '本地 AdBlock 和安全搜索仅在全局 DNS 模式下生效。')}</div>` : ''}
    </div>
    <div class="sheet-section">
      ${renderDcpControlsHtml('dcp', ds.draft, 'dcp_sheet')}
    </div>`;

  const footerHtml = `
    ${existing ? `<button class="m3-btn text danger" style="margin-right:auto" type="button" onclick="removeDcpFromSheet()" ${blMutDisabled}>${L('Remove', 'Kaldır', '移除')}</button>` : ''}
    <button class="m3-btn text" type="button" onclick="requestCloseDcpSheet()">${L('Cancel', 'İptal', '取消')}</button>
    <button class="m3-btn" type="button" onclick="saveDcpSheet()" ${blMutDisabled}>${existing ? L('Update', 'Güncelle', '更新') : L('Save', 'Kaydet', '保存')}</button>`;

  const sheetEl = root.querySelector('.m3-side-sheet[data-kind="dcp"]');
  if (!sheetEl) {
    root.innerHTML = `<div class="sheet-scrim" onclick="if(event.target===this)requestCloseDcpSheet()">
      <aside class="m3-side-sheet" data-kind="dcp" role="dialog" aria-modal="true" aria-label="${esc(titleText)}">
        <div class="sheet-header">
          <div style="min-width:0;flex:1">
            <h2 id="dcp-sheet-title" class="m3-title-lg">${titleText}</h2>
            <div class="mut sm">${subtitleText}</div>
          </div>
          <button class="m3-icon-btn" type="button" onclick="requestCloseDcpSheet()" title="${esc(L('Close', 'Kapat', '关闭'))}" aria-label="${esc(L('Close', 'Kapat', '关闭'))}">${ico('close')}</button>
        </div>
        <div id="dcp-sheet-body" class="sheet-body">${bodyHtml}</div>
        <div id="dcp-sheet-footer" class="sheet-footer">${footerHtml}</div>
      </aside>
    </div>`;
    focusFirstInModal(root.querySelector('.m3-side-sheet[data-kind="dcp"]'));
  } else {
    sheetEl.setAttribute('aria-label', titleText);
    const titleEl = g('dcp-sheet-title');
    if (titleEl) titleEl.textContent = titleText;
    const bodyEl = g('dcp-sheet-body');
    if (bodyEl) {
      bodyEl.innerHTML = bodyHtml;
      if (preserveScroll) bodyEl.scrollTop = prevScroll;
    }
    const footerEl = g('dcp-sheet-footer');
    if (footerEl) footerEl.innerHTML = footerHtml;
  }
}
function saveDcpPolicyInternal(dr, onDone) {
  const mac = String(dr?.mac || '').trim().toLowerCase();
  if (!mac) { toast(L('Select a device', 'Bir cihaz seçin', '请选择设备'), true); return; }
  const curPolicies = S.data?.network?.dns?.filter?.clientPolicies || [];
  const existing = curPolicies.find(p => (p.mac || '').toLowerCase() === mac);
  const bypassAdBlock = dr.abMode === 'bypass';
  const forceAdBlock = dr.abMode === 'force';
  const forceSafeSearch = dr.ssMode === 'force';
  const bypassSafeSearch = dr.ssMode === 'bypass';
  const chipCats = new Set(DNS_POLICY_CATEGORIES);
  const hiddenExtra = (existing?.extraCategories || []).map(c => (c || '').toLowerCase().trim()).filter(c => c && !chipCats.has(c));
  const hiddenDis = (existing?.disabledCategories || []).map(c => (c || '').toLowerCase().trim()).filter(c => c && !chipCats.has(c));
  const extraCategories = [...new Set([...dr.extraCategories, ...hiddenExtra])].sort();
  const extraSet = new Set(extraCategories);
  const disabledCategories = [...new Set([...dr.disabledCategories, ...hiddenDis])].filter(c => !extraSet.has(c)).sort();
  const allDefault = !bypassAdBlock && !forceAdBlock && !forceSafeSearch && !bypassSafeSearch && !extraCategories.length && !disabledCategories.length;
  if (allDefault) {
    if (existing) {
      return runDnsFilterMutation(async () => {
        const list = (S.data?.network?.dns?.filter?.clientPolicies || []).filter(p => (p.mac || '').toLowerCase() !== mac);
        const ok = await saveDnsFilterPatch({ clientPolicies: list }, L('Device DNS rule removed', 'Cihaz DNS kuralı kaldırıldı', '设备 DNS 规则已移除'));
        if (ok && onDone) onDone();
      });
    }
    toast(L('Select at least one rule', 'En az bir kural seçin', '请至少选择一条规则'), true);
    return;
  }
  if (!existing && curPolicies.length >= 64) {
    toast(L('Device policy limit reached (64). Remove one before adding another.', 'Cihaz kuralı sınırına (64) ulaşıldı. Yeni bir kural eklemeden önce birini kaldırın.', '设备规则已达上限（64 条）。请先删除一条再添加。'), true);
    return;
  }
  if (forceSafeSearch) {
    const effMode = effectiveClientDnsMode(S.data?.network, mac);
    if (effMode !== 'inherit') {
      toast(L(`Force SafeSearch requires Global DNS route (${mac} uses ${effMode}).`, `SafeSearch Zorla için cihazın DNS modu Genel olmalıdır (${mac}: ${effMode}).`, `强制安全搜索要求设备继承 DNS（${mac} 使用 ${effMode}）。`), true);
      return;
    }
  }
  if (bypassSafeSearch) {
    const forcedGrp = (S.data?.network?.groups || []).find(gr => gr.forceSafeSearch && (gr.members || []).some(m => (m || '').toLowerCase() === mac));
    if (forcedGrp) {
      toast(L(`Group ${forcedGrp.name || forcedGrp.id} enforces SafeSearch; cannot enable Bypass SafeSearch.`, `${forcedGrp.name || forcedGrp.id} grubu SafeSearch zorunlu kılıyor; SafeSearch Muaf seçilemez.`, `分组 ${forcedGrp.name || forcedGrp.id} 强制启用安全搜索，不能选择跳过安全搜索。`), true);
      return;
    }
  }
  return runDnsFilterMutation(async () => {
    const cur = S.data?.network?.dns?.filter?.clientPolicies || [];
    const prev = cur.find(p => (p.mac || '').toLowerCase() === mac);
    if (!prev && cur.length >= 64) {
      toast(L('Device policy limit reached (64). Remove one before adding another.', 'Cihaz kuralı sınırına (64) ulaşıldı. Yeni bir kural eklemeden önce birini kaldırın.', '设备规则已达上限（64 条）。请先删除一条再添加。'), true);
      return;
    }
    const hEx = (prev?.extraCategories || []).map(c => (c || '').toLowerCase().trim()).filter(c => c && !chipCats.has(c));
    const hDis = (prev?.disabledCategories || []).map(c => (c || '').toLowerCase().trim()).filter(c => c && !chipCats.has(c));
    const mergedExtra = [...new Set([...dr.extraCategories, ...hEx])].sort();
    const mergedExtraSet = new Set(mergedExtra);
    const mergedDis = [...new Set([...dr.disabledCategories, ...hDis])].filter(c => !mergedExtraSet.has(c)).sort();
    const list = cur.filter(p => (p.mac || '').toLowerCase() !== mac);
    list.push({ mac, bypassAdBlock, forceAdBlock, forceSafeSearch, bypassSafeSearch, extraCategories: mergedExtra, disabledCategories: mergedDis });
    const ok = await saveDnsFilterPatch({ clientPolicies: list }, L('Device DNS rule saved', 'Cihaz DNS kuralı kaydedildi', '设备 DNS 规则已保存'));
    if (ok && onDone) onDone();
  });
}
function saveDcpSheet() {
  if (!S.dcpSheet?.draft) return;
  return saveDcpPolicyInternal(S.dcpSheet.draft, () => {
    S.dcpSheet = null;
    const root = g('sheet-root');
    if (root) root.innerHTML = '';
    restoreModalTriggerFocus();
  });
}
function restoreDnsClientPolicy(entry) {
  if (!entry || !entry.mac) return;
  const mac = String(entry.mac).trim().toLowerCase();
  return runDnsFilterMutation(async () => {
    const cur = (S.data?.network?.dns?.filter?.clientPolicies || []).filter(p => (p.mac || '').toLowerCase() !== mac);
    cur.push(entry);
    const ok = await saveDnsFilterPatch({ clientPolicies: cur }, L('Rule restored', 'Kural geri alındı', '规则已恢复'));
    if (ok && S.sheetMac && String(S.sheetMac).trim().toLowerCase() === mac) {
      S.sheetDcpDraft = makeDcpDraft(mac);
      renderSheet();
    }
  });
}
function removeDcpFromSheet() {
  const mac = String(S.dcpSheet?.draft?.mac || '').trim().toLowerCase();
  if (!mac) return;
  const curPolicies = S.data?.network?.dns?.filter?.clientPolicies || [];
  const removed = curPolicies.find(p => (p.mac || '').toLowerCase() === mac) || null;
  return runDnsFilterMutation(async () => {
    const list = (S.data?.network?.dns?.filter?.clientPolicies || []).filter(p => (p.mac || '').toLowerCase() !== mac);
    const ok = await saveDnsFilterPatch(
      { clientPolicies: list },
      L('Device DNS rule removed', 'Cihaz DNS kuralı kaldırıldı', '设备 DNS 规则已移除'),
      removed ? {
        actionLabel: L('Undo', 'Geri al', '撤销'),
        onAction: () => restoreDnsClientPolicy(removed),
      } : null,
    );
    if (ok) {
      S.dcpSheet = null;
      const root = g('sheet-root');
      if (root) root.innerHTML = '';
      restoreModalTriggerFocus();
    }
  });
}
function saveSheetDcpPolicy() {
  if (!S.sheetDcpDraft) return;
  return saveDcpPolicyInternal(S.sheetDcpDraft, () => {
    S.sheetDcpDraft = makeDcpDraft(S.sheetMac);
    renderSheet();
  });
}
function removeSheetDcpPolicy() {
  const mac = String(S.sheetMac || '').trim().toLowerCase();
  if (!mac) return;
  const curPolicies = S.data?.network?.dns?.filter?.clientPolicies || [];
  const removed = curPolicies.find(p => (p.mac || '').toLowerCase() === mac) || null;
  return runDnsFilterMutation(async () => {
    const list = (S.data?.network?.dns?.filter?.clientPolicies || []).filter(p => (p.mac || '').toLowerCase() !== mac);
    const ok = await saveDnsFilterPatch(
      { clientPolicies: list },
      L('Device DNS rule removed', 'Cihaz DNS kuralı kaldırıldı', '设备 DNS 规则已移除'),
      removed ? {
        actionLabel: L('Undo', 'Geri al', '撤销'),
        onAction: () => restoreDnsClientPolicy(removed),
      } : null,
    );
    if (ok) {
      S.sheetDcpDraft = makeDcpDraft(mac);
      renderSheet();
    }
  });
}
function removeDnsClientPolicy(idx) {
  const target = (S.data?.network?.dns?.filter?.clientPolicies || [])[idx] || null;
  return runDnsFilterMutation(async () => {
    const list = [...(S.data?.network?.dns?.filter?.clientPolicies || [])].filter((_, i) => i !== idx);
    const ok = await saveDnsFilterPatch(
      { clientPolicies: list },
      L('Device DNS rule removed', 'Cihaz DNS kuralı kaldırıldı', '设备 DNS 规则已移除'),
      target ? {
        actionLabel: L('Undo', 'Geri al', '撤销'),
        onAction: () => restoreDnsClientPolicy(target),
      } : null,
    );
    if (ok && target && S.dcpSheet?.draft?.mac === (target.mac || '').toLowerCase()) {
      S.dcpSheet = null;
      const root = g('sheet-root');
      if (root) root.innerHTML = '';
    }
  });
}
function setDnsLogAction(action) {
  if (S.page === 'security') captureDnsFormDraft();
  S.dnsLogAction = action;
  renderPage();
}
function quickDnsDomainRule(domain, listType) {
  return runDnsFilterMutation(async () => {
    const net = S.data?.network;
    if (!net) return;
    const f = { ...(net.dns?.filter || {}) };
    const blk = new Set(f.customBlock || []);
    const alw = new Set(f.customAllow || []);
    if (listType === 'block') { blk.add(domain); alw.delete(domain); }
    else { alw.add(domain); blk.delete(domain); }
    f.customBlock = [...blk];
    f.customAllow = [...alw];
    const r = await act('/api/network', { dns: { ...net.dns, filter: f } }, listType === 'block' ? L(`${domain} blocked`, `${domain} engellendi`, `${domain} 已拦截`) : L(`${domain} allowed`, `${domain} izin verildi`, `${domain} 已放行`));
    if (r && S.dnsFormDraft) {
      const dBlk = new Set(parseDomainLines(S.dnsFormDraft.customBlockText || ''));
      const dAlw = new Set(parseDomainLines(S.dnsFormDraft.customAllowText || ''));
      if (listType === 'block') { dBlk.add(domain); dAlw.delete(domain); }
      else { dAlw.add(domain); dBlk.delete(domain); }
      S.dnsFormDraft.customBlockText = [...dBlk].join('\n');
      S.dnsFormDraft.customAllowText = [...dAlw].join('\n');
      if (!isDnsFormDraftDirty(S.data?.network || {}, S.dnsFormDraft)) {
        S.dnsFormDraft = null;
      }
    }
  });
}
function renderDnsLogRows() {
  if (!S.dnsLog) return `<tr><td colspan="5" class="mut">${L('Loading queries…', 'Sorgular yükleniyor…', '正在加载查询…')}</td></tr>`;
  if (!S.dnsLog.ok) return `<tr><td colspan="5" class="err-text">${esc(S.dnsLog.error || L('Failed to read', 'Okunamadı', '读取失败'))}</td></tr>`;
  const q = (S.dnsLogQuery || '').trim().toLowerCase();
  const list = (S.dnsLog.entries || []).filter(e =>
    (S.dnsLogAction === 'all' || e.action === S.dnsLogAction) &&
    (!q || (e.domain || '').toLowerCase().includes(q) || (e.reason || '').toLowerCase().includes(q) || (e.clientName || e.clientIp || '').toLowerCase().includes(q))
  ).slice(0, 60);
  if (!list.length) return `<tr><td colspan="5" class="mut">${L('No DNS queries match your filter.', 'Filtreye uyan DNS sorgusu yok.', '没有符合筛选条件的 DNS 查询。')}</td></tr>`;
  return list.map(e => {
    const cls = e.action === 'blocked' ? 'err' : (e.action === 'rewritten' ? 'pri' : (e.action === 'local' ? 'warn' : (e.action === 'cached' ? 'pri' : 'ok')));
    const clockStr = formatClockTime(e.timestampMillis);
    return `<tr>
      <td><span class="m3-pill ${cls}">${esc(e.action)}</span></td>
      <td class="mono" style="word-break:break-all">${esc(e.domain)} <span class="mut">(${esc(e.qtype)})</span>${e.reason ? `<div class="mut sm">${esc(e.reason)}</div>` : ''}</td>
      <td class="mut sm">${esc(e.clientName || e.clientIp)}</td>
      <td class="tnum mut sm"><div>${esc(clockStr)}</div><div>${e.latencyMs || 0} ms</div></td>
      <td style="text-align:right;white-space:nowrap">
        ${e.action === 'blocked'
          ? `<button class="m3-btn tonal sm" type="button" onclick="quickDnsDomainRule('${esc(e.domain)}','allow')" ${(S.blBusy || S.dnsFilterMutating) ? 'disabled' : ''}>${L('Allow', 'İzin ver', '允许')}</button>`
          : `<button class="m3-btn danger sm" type="button" onclick="quickDnsDomainRule('${esc(e.domain)}','block')" ${(S.blBusy || S.dnsFilterMutating) ? 'disabled' : ''}>${L('Block', 'Engelle', '拦截')}</button>`}
      </td>
    </tr>`;
  }).join('');
}
function onDnsLogSearch(v) {
  S.dnsLogQuery = v;
  const tbody = g('dns_log_tbody');
  if (tbody) tbody.innerHTML = renderDnsLogRows();
}
function renderSecurityPage(d) {
  const net = d.network || { dns: { enabled: false, server: '', enforce: true, filter: {} }, firewall: {} };
  const ns = net.status || {};
  const fw = net.firewall || {};
  const df = net.dns?.filter || { categories: ['ads', 'malware'], customBlock: [], customAllow: [], localRecords: [], autoRouterLan: true };
  const serverMode = getHotspotDnsMode(net);
  const mode = S.dnsDraftMode || serverMode;
  const fDraft = S.dnsFormDraft;
  const dnsDirty = (S.dnsDraftMode !== null && S.dnsDraftMode !== serverMode) || !!fDraft;
  const effServer = fDraft?.server ?? (net.dns?.server || '1.1.1.1');
  const effEnforce = fDraft ? fDraft.enforce : (net.dns?.enforce !== false);
  const effUpMode = fDraft?.upstreamMode ?? (df.upstreamMode || 'udp');
  const effUpUrl = fDraft?.upstreamUrl ?? (df.upstreamUrl || '');
  const effCats = fDraft?.categories ?? (df.categories || []);
  const effBlkTxt = fDraft?.customBlockText ?? (df.customBlock || []).join('\n');
  const effAlwTxt = fDraft?.customAllowText ?? (df.customAllow || []).join('\n');
  const effAutoRouterLan = fDraft ? fDraft.autoRouterLan : (df.autoRouterLan !== false);
  const effAutoDhcpLan = fDraft ? fDraft.autoDhcpLan : !!df.autoDhcpLan;
  const blMutDisabled = (S.blBusy || S.dnsFilterMutating) ? 'disabled' : '';
  const catDefs = [
    ['ads', L('Ads & Trackers', 'Reklam & İzleyici', '广告与追踪器')],
    ['malware', L('Malware / Miners', 'Zararlı / Madenci', '恶意软件 / 挖矿程序')],
    ['adult', L('Adult', 'Yetişkin', '成人内容')],
    ['social', L('Social Media', 'Sosyal Medya', '社交媒体')],
    ['gambling', L('Gambling', 'Bahis', '赌博')],
  ];
  const locTxt = fDraft?.localRecordsText ?? (df.localRecords || []).map(r => `${r.domain} ${r.ipv4}`).join('\n');
  const ss = fDraft?.safeSearch || df.safeSearch || { enabled: false, google: true, youtube: true, bing: true, youtubeMode: 'strict' };
  const blSources = df.blocklists || [];
  const blStatusById = Object.fromEntries(((S.dnsLog && S.dnsLog.blocklists) || []).map(b => [b.id, b]));
  const clientPolicies = df.clientPolicies || [];
  if (!d.clients) d.clients = [];
  const dcpExtraMacs = clientPolicies.map(cp => cp.mac).filter(Boolean);
  const dcpDeviceOpts = buildGroupDeviceOptions(d, dcpExtraMacs);
  const nameByMac = Object.fromEntries(dcpDeviceOpts.map(x => [x.mac, x.title]));
  const unk = !!d.unknownClientBlock;
  const dnsLogRows = renderDnsLogRows();

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Hotspot DNS & AdBlock', 'Hotspot DNS & AdBlock', '热点 DNS 与 AdBlock')}</h2><div class="mut sm">${L('Pick a mode, adjust settings, and apply once with Save', 'Modu seçin, ayarları düzenleyin ve Kaydet ile tek seferde uygulayın', '选择模式、调整设置，然后点击保存一次应用')}</div></div>
      <div class="row" style="gap:6px">
        <span id="dns_dirty_pill" class="m3-pill warn"${dnsDirty ? '' : ' hidden'}>${L('Unsaved', 'Kaydedilmemiş', '未保存')}</span>
        <span class="m3-pill ${serverMode === 'default' ? '' : 'ok'}">${serverMode === 'adblock' ? L(`Active: AdBlock · ${fmtN(ns.dnsFilterRulesCount)} rules`, `Aktif: AdBlock · ${fmtN(ns.dnsFilterRulesCount)} kural`, `当前：AdBlock · ${fmtN(ns.dnsFilterRulesCount)} 条规则`) : (serverMode === 'custom' ? L(`Active: Custom DNS · ${esc(net.dns?.server || '')}`, `Aktif: Özel DNS · ${esc(net.dns?.server || '')}`, `当前：自定义 DNS · ${esc(net.dns?.server || '')}`) : L('Active: Default', 'Aktif: Varsayılan', '当前：默认'))}</span>
      </div>
    </div>
    <div class="m3-connected-group full">
      <button class="m3-cg-btn ${mode === 'default' ? 'active' : ''}" aria-pressed="${mode === 'default' ? 'true' : 'false'}" type="button" onclick="setHotspotDnsMode('default')">${L('Default', 'Varsayılan', '默认')}</button>
      <button class="m3-cg-btn ${mode === 'custom' ? 'active' : ''}" aria-pressed="${mode === 'custom' ? 'true' : 'false'}" type="button" onclick="setHotspotDnsMode('custom')">${L('Custom DNS', 'Özel DNS', '自定义 DNS')}</button>
      <button class="m3-cg-btn ${mode === 'adblock' ? 'active' : ''}" aria-pressed="${mode === 'adblock' ? 'true' : 'false'}" type="button" onclick="setHotspotDnsMode('adblock')">AdBlock (:5354)</button>
    </div>
    ${mode === 'custom' ? `
      <div class="row" style="align-items:flex-end">
        <div class="field grow">
          <label for="dns_srv">${L('IPv4 DNS server', 'IPv4 DNS sunucusu', 'IPv4 DNS 服务器')}</label>
          <input id="dns_srv" type="text" value="${esc(effServer)}" placeholder="${esc(L('e.g. 1.1.1.1', 'Örn: 1.1.1.1', '例如 1.1.1.1'))}" oninput="onDnsFormEdit()">
        </div>
        <button class="m3-btn tonal sm" type="button" onclick="testDns()">${L('Test', 'Test Et', '测试')}</button>
      </div>
      <div id="dns_preset_chips" class="m3-preset-chips">
        ${[['1.1.1.1', 'Cloudflare'], ['8.8.8.8', 'Google'], ['9.9.9.9', 'Quad9'], ['94.140.14.14', 'AdGuard']].map(([ip, name]) => {
          const active = String(effServer || '').trim() === ip;
          return `<button class="m3-filter-chip${active ? ' active' : ''}" data-ip="${ip}" aria-pressed="${active ? 'true' : 'false'}" type="button" onclick="g('dns_srv').value='${ip}';onDnsFormEdit()">${name}</button>`;
        }).join('')}
      </div>
      <div id="dns_test_out" class="mut sm"></div>
    ` : ''}
    ${mode === 'adblock' ? `
      <span id="df_en_marker" class="hidden"></span>
      ${serverMode !== 'adblock' ? `<div class="m3-inline-banner warn">
        <span>${L('AdBlock mode is still in draft — click "Save DNS Settings" below to activate :5354 filtering (blocklists and device exceptions below take effect once AdBlock is active).', 'AdBlock modu henüz taslakta — :5354 filtrelemesini devreye almak için aşağıdaki "DNS Ayarlarını Kaydet" butonuna basın (alt listeler AdBlock açılınca uygulanır).', 'AdBlock 模式仍处于草稿状态 — 请点击下方的“保存 DNS 设置”以激活 :5354 过滤（下方列表与例外规则将在启用后生效）。')}</span>
      </div>` : ''}
      <div class="row" style="align-items:flex-end;flex-wrap:wrap">
        <div class="field" style="min-width:170px">
          <label for="df_mode">${L('Upstream protocol', 'Üst DNS protokolü', '上游协议')}</label>
          <select id="df_mode" onchange="onDnsFormEdit()">
            <option value="udp" ${!effUpMode || effUpMode === 'udp' ? 'selected' : ''}>${L('Standard UDP', 'Standart UDP', '标准 UDP')}</option>
            <option value="dot" ${effUpMode === 'dot' ? 'selected' : ''}>DoT (TLS 853)</option>
            <option value="doh" ${effUpMode === 'doh' ? 'selected' : ''}>DoH (HTTPS)</option>
          </select>
        </div>
        <div class="field grow">
          <label for="df_url">${L('Upstream DNS address / URL', 'Üst DNS adresi / URL', '上游 DNS 地址 / URL')}</label>
          <input id="df_url" type="text" value="${esc(effUpUrl)}" placeholder="${esc(L('https://cloudflare-dns.com/dns-query or 1.1.1.1', 'https://cloudflare-dns.com/dns-query veya 1.1.1.1', 'https://cloudflare-dns.com/dns-query 或 1.1.1.1'))}" oninput="onDnsFormEdit()">
        </div>
      </div>
      <div class="row" style="gap:8px">${catDefs.map(([k, lbl]) => `<label class="check-chip"><input class="df_cat" type="checkbox" value="${k}" ${effCats.includes(k) ? 'checked' : ''} onchange="onDnsFormEdit()">${lbl}</label>`).join('')}</div>
      <div class="divider"></div>
      ${m3CheckRow('df_ss_en', ss.enabled, `<span>${L('Enforce SafeSearch (Google / YouTube / Bing)', 'SafeSearch zorla (Google / YouTube / Bing)', '强制启用安全搜索（Google / YouTube / Bing）')}</span>`, `onchange="const b=g('df_ss_body');if(b)b.style.display=this.checked?'flex':'none';onDnsFormEdit()"`)}
      <div id="df_ss_body" class="row" style="gap:8px;flex-wrap:wrap;align-items:flex-end;display:${ss.enabled ? 'flex' : 'none'}">
        <label class="check-chip"><input id="df_ss_g" type="checkbox" ${ss.google !== false ? 'checked' : ''} onchange="onDnsFormEdit()">Google</label>
        <label class="check-chip"><input id="df_ss_yt" type="checkbox" ${ss.youtube !== false ? 'checked' : ''} onchange="onDnsFormEdit()">YouTube</label>
        <label class="check-chip"><input id="df_ss_b" type="checkbox" ${ss.bing !== false ? 'checked' : ''} onchange="onDnsFormEdit()">Bing</label>
        <div class="field" style="min-width:170px">
          <label for="df_ss_ytm">${L('YouTube mode', 'YouTube modu', 'YouTube 模式')}</label>
          <select id="df_ss_ytm" onchange="onDnsFormEdit()">
            <option value="strict" ${ss.youtubeMode !== 'moderate' ? 'selected' : ''}>${L('Strict', 'Katı', '严格')}</option>
            <option value="moderate" ${ss.youtubeMode === 'moderate' ? 'selected' : ''}>${L('Moderate', 'Orta', '适度')}</option>
          </select>
        </div>
      </div>
      <div class="divider"></div>
      <div class="grid-2">
        <div class="field"><label for="df_blk">${L('Custom blocklist', 'Özel engel listesi', '自定义黑名单')}</label><textarea id="df_blk" rows="3" placeholder="${esc(L('ads.example.com', 'ornek-reklam.com', 'ads.example.com'))}" oninput="onDnsFormEdit()">${esc(effBlkTxt)}</textarea></div>
        <div class="field"><label for="df_alw">${L('Allowlist', 'İzin listesi (allowlist)', '白名单')}</label><textarea id="df_alw" rows="3" placeholder="${esc(L('allowed.example.com', 'izinli.ornek.com', 'allowed.example.com'))}" oninput="onDnsFormEdit()">${esc(effAlwTxt)}</textarea></div>
      </div>
      ${m3CheckRow('df_lan', effAutoRouterLan, `<span>${L('Auto-resolve router.lan → hotspot gateway', 'router.lan → hotspot geçidine otomatik çöz', '自动解析 router.lan → 热点网关')}</span>`, `onchange="onDnsFormEdit()"`)}
      ${m3CheckRow('df_dhcplan', effAutoDhcpLan, `<span>${L('Auto-resolve DHCP device hostnames (*.lan)', 'DHCP cihaz adlarını otomatik çöz (*.lan)', '自动解析 DHCP 设备主机名（*.lan）')}${ns.dnsFilterDhcpLanCount ? ` <span class="m3-pill pri tnum">${ns.dnsFilterDhcpLanCount}</span>` : ''}</span>`, `onchange="onDnsFormEdit()"`)}
      <div class="field"><label for="df_loc">${L('Custom local records (domain IPv4)', 'Özel yerel kayıtlar (domain IPv4)', '自定义本地记录（域名 IPv4）')}</label><textarea id="df_loc" rows="2" placeholder="nas.lan 10.65.176.50" oninput="onDnsFormEdit()">${esc(locTxt)}</textarea></div>
    ` : ''}
    ${mode !== 'default' ? m3CheckRow('dns_enf', effEnforce, `<span>${L('Block DoT (853) and IPv6 DNS (53) bypass', 'DoT (853) ve IPv6 DNS (53) atlamalarını engelle', '阻止 DoT（853）和 IPv6 DNS（53）绕过')}</span>`, `onchange="onDnsFormEdit()"`) : ''}
    <div class="row">
      <button class="m3-btn" type="button" onclick="saveDnsSection()" ${blMutDisabled}>${L('Save DNS Settings', 'DNS Ayarlarını Kaydet', '保存 DNS 设置')}</button>
      <button id="dns_discard_btn" class="m3-btn text" type="button"${dnsDirty ? '' : ' hidden'} onclick="discardDnsDraft()" ${blMutDisabled}>${L('Discard', 'Vazgeç', '放弃')}</button>
    </div>
  </section>

  ${(mode === 'adblock' || serverMode === 'adblock') ? `
  <section class="m3-card">
    <div class="m3-card-header">
      <div>
        <h2 class="m3-title-lg">${L('External Blocklists & Device Exceptions', 'Harici Blok Listeleri &amp; Cihaz İstisnaları', '外部拦截列表与设备例外')}</h2>
        <div class="mut sm">${L('Changes below apply immediately.', 'Aşağıdaki işlemler anında uygulanır.', '以下更改立即生效。')}</div>
      </div>
      <button class="m3-btn tonal sm" type="button" onclick="syncBlocklists()" ${blMutDisabled}>${ico('refresh', 'ico-sm')} ${S.blBusy ? L('Syncing…', 'Eşitleniyor…', '同步中…') : L('Sync Lists', 'Listeleri Eşitle', '同步列表')}</button>
    </div>
    <div class="col-sm">
      <div class="row between" style="align-items:center">
        <h3 class="m3-title-md">${L('External Blocklists', 'Harici Blok Listeleri', '外部拦截列表')} (${blSources.length}/8)</h3>
        <div class="mut sm tnum">${ns.dnsFilterExternalRulesCount ? L(`${ns.dnsFilterExternalRulesCount} external domains active`, `${ns.dnsFilterExternalRulesCount} harici alan adı aktif`, `${ns.dnsFilterExternalRulesCount} 个外部域名已生效`) : L('Subscribe to HTTPS lists (OISD, HaGeZi, hosts, AdGuard)', 'HTTPS listelere abone olun (OISD, HaGeZi, hosts, AdGuard)', '订阅 HTTPS 拦截列表（OISD、HaGeZi、hosts、AdGuard）')}</div>
      </div>
      <div class="m3-preset-chips">
        ${DNS_BLOCKLIST_PRESETS.map(p => {
          const added = blSources.some(b => b.id === p.id || b.url === p.url);
          return `<button class="m3-filter-chip${added ? ' active' : ''}" aria-pressed="${added ? 'true' : 'false'}" type="button" onclick="addBlocklistPreset('${esc(p.id)}')" ${blMutDisabled}>${added ? '' : '+ '}${esc(p.name)}</button>`;
        }).join('')}
      </div>
      <div class="m3-segmented-list">
        ${blSources.map((b, i) => {
          const st = blStatusById[b.id] || {};
          const sub = st.lastError
            ? `${b.url} · ${st.lastError}`
            : `${b.url}${st.domainCount ? ` · ${st.domainCount} ${L('domains', 'alan', '个域名')}` : ''}${st.lastUpdatedMillis ? ` · ${formatRelativeLastSeen(st.lastUpdatedMillis)}` : ''}`;
          return `<div class="m3-list-item static">
            <span class="m3-item-body"><span class="m3-item-title">${esc(b.name)}</span><span class="m3-item-sub tnum" style="word-break:break-all">${esc(sub)}</span></span>
            <button class="m3-btn tonal sm" type="button" onclick="toggleBlocklist(${i})" ${blMutDisabled}>${b.enabled ? L('On', 'Açık', '已开启') : L('Off', 'Kapalı', '已关闭')}</button>
            <button class="m3-btn danger sm" type="button" onclick="removeBlocklist(${i})" ${blMutDisabled}>${L('Delete', 'Sil', '删除')}</button>
          </div>`;
        }).join('') || `<div class="mut sm">${L('No external blocklists subscribed.', 'Abone olunan harici blok listesi yok.', '暂无订阅的外部拦截列表。')}</div>`}
      </div>
      <div class="row" style="align-items:flex-end;flex-wrap:wrap">
        <div class="field" style="min-width:160px;max-width:200px">
          <label for="bl_name">${L('List name', 'Liste adı', '列表名称')}</label>
          <input id="bl_name" type="text" placeholder="${esc(L('e.g. Custom list', 'örn. Özel liste', '例如：自定义列表'))}">
        </div>
        <div class="field grow">
          <label for="bl_url">${L('Blocklist URL (https://)', 'Liste URL (https://)', '列表 URL（https://）')}</label>
          <input id="bl_url" type="text" placeholder="https://example.com/blocklist.txt">
        </div>
        <button class="m3-btn tonal sm" type="button" onclick="addCustomBlocklist()" ${blMutDisabled}>${L('+ Add', '+ Ekle', '+ 添加')}</button>
      </div>
    </div>
    <div class="divider"></div>
    <div class="row between" style="align-items:center;gap:12px">
      <h3 class="m3-title-md">${L('Per-Device AdBlock & SafeSearch Exceptions', 'Cihaz Bazlı AdBlock & SafeSearch İstisnaları', '按设备 AdBlock 与安全搜索例外')} (${clientPolicies.length})</h3>
      <button class="m3-btn tonal sm" type="button" onclick="openDcpSheet('')" ${blMutDisabled}>${ico('add', 'ico-sm')} ${L('Add exception', 'İstisna ekle', '添加例外')}</button>
    </div>
    <div class="m3-segmented-list">
      ${clientPolicies.map((cp, i) => {
        const mac = (cp.mac || '').toLowerCase();
        const tags = formatDcpPolicySummary(cp, 'inherit');
        return `<div class="m3-list-row-wrap">
          <button class="m3-list-row-main" type="button" onclick="openDcpSheet('${esc(mac)}')" ${blMutDisabled}>
            <span class="m3-item-body">
              <span class="m3-item-title">${esc(nameByMac[mac] || L('Unnamed device', 'Adsız cihaz', '未命名设备'))}</span>
              <span class="m3-item-sub mono tnum">${esc(mac)} · ${esc(tags)}</span>
            </span>
            ${ico('chevronRight', 'ico-sm')}
          </button>
          <button class="m3-btn danger sm" type="button" onclick="removeDnsClientPolicy(${i})" ${blMutDisabled}>${L('Remove', 'Kaldır', '移除')}</button>
        </div>`;
      }).join('') || `<div class="mut sm">${L('No per-device exceptions configured.', 'Tanımlı cihaz istisnası yok.', '暂无按设备例外规则。')}</div>`}
    </div>
  </section>` : ''}

  <section class="m3-card">
    <div class="m3-card-header">
      <div>
        <h2 class="m3-title-lg">${L('DNS Query Log', 'DNS Sorgu Günlüğü', 'DNS 查询日志')}</h2>
        <div class="mut sm tnum">${S.dnsLog?.ok ? L(`Total ${S.dnsLog.totalQueries || 0} · Blocked ${S.dnsLog.blockedQueries || 0} · SafeSearch ${S.dnsLog.rewrittenQueries || 0} · Local ${S.dnsLog.localQueries || 0} · Cached ${S.dnsLog.cachedQueries || 0}`, `Toplam ${S.dnsLog.totalQueries || 0} · Engellenen ${S.dnsLog.blockedQueries || 0} · SafeSearch ${S.dnsLog.rewrittenQueries || 0} · Yerel ${S.dnsLog.localQueries || 0} · Önbellek ${S.dnsLog.cachedQueries || 0}`, `总计 ${S.dnsLog.totalQueries || 0} · 已拦截 ${S.dnsLog.blockedQueries || 0} · 安全搜索 ${S.dnsLog.rewrittenQueries || 0} · 本地 ${S.dnsLog.localQueries || 0} · 已缓存 ${S.dnsLog.cachedQueries || 0}`) : L('AdGuard Home-style one-click block/allow', 'AdGuard Home tarzı tek tık engelleme/izin verme', '类似 AdGuard Home 的一键拦截/放行')}</div>
      </div>
      <div class="row">
        <button class="m3-btn tonal sm" type="button" onclick="loadDnsLog()" ${S.dnsLogBusy ? 'disabled' : ''}>${ico('refresh', 'ico-sm')} ${L('Refresh', 'Yenile', '刷新')}</button>
        <button class="m3-btn danger sm" type="button" onclick="clearDnsLog()">${L('Clear', 'Temizle', '清空')}</button>
      </div>
    </div>
    <div class="row">
      <div class="search-box grow">
        ${ico('search')}
        <input id="dns_log_search" type="text" aria-label="${esc(L('Search domain or device', 'Alan adı veya cihaz ara', '搜索域名或设备'))}" value="${esc(S.dnsLogQuery)}" placeholder="${esc(L('Search domain or device…', 'Alan adı veya cihaz ara…', '搜索域名或设备…'))}" oninput="onDnsLogSearch(this.value)">
      </div>
      <div class="m3-filter-chips">
        <button class="m3-filter-chip ${S.dnsLogAction === 'all' ? 'active' : ''}" aria-pressed="${S.dnsLogAction === 'all' ? 'true' : 'false'}" type="button" onclick="setDnsLogAction('all')">${L('All', 'Tümü', '全部')}</button>
        <button class="m3-filter-chip ${S.dnsLogAction === 'allowed' ? 'active' : ''}" aria-pressed="${S.dnsLogAction === 'allowed' ? 'true' : 'false'}" type="button" onclick="setDnsLogAction('allowed')">${L('Allowed', 'İzin Verilen', '已放行')}</button>
        <button class="m3-filter-chip ${S.dnsLogAction === 'blocked' ? 'active' : ''}" aria-pressed="${S.dnsLogAction === 'blocked' ? 'true' : 'false'}" type="button" onclick="setDnsLogAction('blocked')">${L('Blocked', 'Engellenen', '已拦截')}</button>
        <button class="m3-filter-chip ${S.dnsLogAction === 'rewritten' ? 'active' : ''}" aria-pressed="${S.dnsLogAction === 'rewritten' ? 'true' : 'false'}" type="button" onclick="setDnsLogAction('rewritten')">SafeSearch</button>
        <button class="m3-filter-chip ${S.dnsLogAction === 'local' ? 'active' : ''}" aria-pressed="${S.dnsLogAction === 'local' ? 'true' : 'false'}" type="button" onclick="setDnsLogAction('local')">${L('Local', 'Yerel', '本地')}</button>
        <button class="m3-filter-chip ${S.dnsLogAction === 'cached' ? 'active' : ''}" aria-pressed="${S.dnsLogAction === 'cached' ? 'true' : 'false'}" type="button" onclick="setDnsLogAction('cached')">${L('Cached', 'Önbellek', '已缓存')}</button>
      </div>
    </div>
    <div class="table-wrap">
      <table class="m3-table">
        <thead><tr><th>${L('Status', 'Durum', '状态')}</th><th>${L('Domain', 'Alan Adı', '域名')}</th><th>${L('Client', 'İstemci', '客户端')}</th><th>${L('Time / Latency', 'Saat / Süre', '时间 / 耗时')}</th><th></th></tr></thead>
        <tbody id="dns_log_tbody">${dnsLogRows}</tbody>
      </table>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Firewall & Isolation', 'Güvenlik Duvarı &amp; İzolasyon', '防火墙与隔离')}</h2><div class="mut sm">${L('Client isolation, IPv6 protection, SYN flood guard, and custom rules', 'İstemci-istemci izolasyon, IPv6 koruması, SYN flood ve özel kurallar', '客户端隔离、IPv6 保护、SYN 洪水防护和自定义规则')}</div></div>
      <div class="row">
        <span class="m3-pill ${ns.isolationApplied ? 'ok' : ''}">${L('Isolation:', 'İzolasyon:', '隔离：')} ${ns.isolationApplied ? L('On', 'Açık', '已开启') : L('Off', 'Kapalı', '已关闭')}</span>
        <span class="m3-pill ${ns.ipv6BlockedApplied ? 'warn' : ''}">IPv6: ${ns.ipv6BlockedApplied ? L('Blocked', 'Engelli', '已拦截') : L('Open', 'Açık', '开放')}</span>
      </div>
    </div>
    <div class="col-sm" style="gap:2px">
      ${m3CheckRow('fw_iso', fw.clientIsolation, `<span>${L('L3 isolation between clients', 'İstemciler arası L3 izolasyonu', '客户端间的 L3 隔离')}</span>`)}
      ${m3CheckRow('fw_rtr', fw.blockRouterAccess, `<span>${L('Restrict access to router ports', 'Yönlendirici portlarına erişimi kısıtla', '限制访问路由器端口')}</span>`)}
      ${m3CheckRow('fw_v6', fw.blockIpv6, `<span>${L('Block hotspot IPv6 traffic', 'Hotspot IPv6 trafiğini engelle', '阻止热点 IPv6 流量')}</span>`)}
      ${m3CheckRow('fw_web', fw.allowWebPanel !== false, `<span>${L(`Allow local web panel (${esc(fw.webPanelPort || 8080)})`, `Yerel web paneline (${esc(fw.webPanelPort || 8080)}) izin ver`, `允许本地 Web 面板（${esc(fw.webPanelPort || 8080)}）`)}</span>`)}
      ${m3CheckRow('fw_syn', fw.synFloodProtection, `<span>${L('SYN flood protection (PR_SYN_FLOOD)', 'SYN flood koruması (PR_SYN_FLOOD)', 'SYN 洪水防护（PR_SYN_FLOOD）')}</span>`, `onchange="const r=g('fw_syn_r'),b=g('fw_syn_b');if(r)r.disabled=!this.checked;if(b)b.disabled=!this.checked;"`)}
      ${m3CheckRow('fw_alw', fw.allowlistMode, `<span>${L('Allowlist mode (DNS and allowed rules only)', 'Allowlist modu (yalnızca DNS ve izinli kurallar)', '白名单模式（仅 DNS 和允许的规则）')}</span>`)}
    </div>
    <div class="grid-3">
      <div class="field"><label for="fw_syn_r">${L('SYN Rate (pkt/s)', 'SYN Hız (pkt/sn)', 'SYN 速率（包/秒）')}</label><input id="fw_syn_r" type="number" min="5" max="500" value="${fw.synRatePerSec || 25}" ${!fw.synFloodProtection ? 'disabled' : ''}></div>
      <div class="field"><label for="fw_syn_b">${L('SYN Burst', 'SYN Burst', 'SYN 突发')}</label><input id="fw_syn_b" type="number" min="10" max="1000" value="${fw.synBurst || 50}" ${!fw.synFloodProtection ? 'disabled' : ''}></div>
      <div class="field"><label for="fw_ports">${L('Blocked Ports', 'Engelli Portlar', '已拦截端口')}</label><input id="fw_ports" type="text" value="${esc((fw.blockedPorts || []).join(', '))}" placeholder="445, 3389"></div>
    </div>
    <div><button class="m3-btn" type="button" onclick="saveFirewall()">${L('Save Firewall', 'Güvenlik Duvarını Kaydet', '保存防火墙')}</button></div>
    <div class="divider"></div>
    <h3 class="m3-title-md">${L('Custom Rules', 'Özel Kurallar', '自定义规则')} (${(fw.rules || []).length})</h3>
    ${(() => {
      const fwRules = fw.rules || [];
      if (S.editFwIdx !== null && (S.editFwIdx < 0 || S.editFwIdx >= fwRules.length)) S.editFwIdx = null;
      const editFw = S.editFwIdx !== null ? fwRules[S.editFwIdx] : null;
      return `
      <div class="m3-segmented-list">
        ${fwRules.map((r, i) => `<div class="m3-list-item static${S.editFwIdx === i ? ' editing' : ''}">
          <span class="m3-item-body">
            <span class="m3-item-title">${esc(r.action === 'accept' ? L('Allow', 'İzin ver', '允许') : L('Block', 'Engelle', '拦截'))} ${esc(r.name || '')}</span>
            <span class="m3-item-sub tnum">${esc(r.mac || L('All', 'Tümü', '全部'))} → ${esc(r.dest || L('any', 'herhangi', '任意'))} ${esc((r.protocol || 'any').toUpperCase())}${r.port ? `:${esc(r.port)}` : ''}</span>
          </span>
          <button class="m3-btn tonal sm" type="button" onclick="toggleFwRule(${i})">${r.enabled ? L('On', 'Açık', '已开启') : L('Off', 'Kapalı', '已关闭')}</button>
          <button class="m3-btn text sm" type="button" onclick="editFwRule(${i})">${L('Edit', 'Düzenle', '编辑')}</button>
          <button class="m3-btn danger sm" type="button" onclick="removeFwRule(${i})">${L('Delete', 'Sil', '删除')}</button>
        </div>`).join('') || `<div class="mut sm">${L('No custom rules.', 'Özel kural yok.', '暂无自定义规则。')}</div>`}
      </div>
      <div class="grid-3">
        <div class="field"><label for="fwr_name">${L('Rule name', 'Kural adı', '规则名称')}</label><input id="fwr_name" type="text" value="${esc(editFw?.name || '')}" placeholder="${esc(L('Optional', 'Opsiyonel', '可选'))}"></div>
        <div class="field"><label for="fwr_act">${L('Action', 'Eylem', '动作')}</label><select id="fwr_act"><option value="drop" ${editFw?.action !== 'accept' ? 'selected' : ''}>${L('Block', 'Engelle', '拦截')}</option><option value="accept" ${editFw?.action === 'accept' ? 'selected' : ''}>${L('Allow', 'İzin ver', '允许')}</option></select></div>
        <div class="field"><label for="fwr_proto">${L('Protocol', 'Protokol', '协议')}</label><select id="fwr_proto"><option value="tcp" ${!editFw || editFw.protocol === 'tcp' ? 'selected' : ''}>TCP</option><option value="udp" ${editFw?.protocol === 'udp' ? 'selected' : ''}>UDP</option><option value="both" ${editFw?.protocol === 'both' ? 'selected' : ''}>TCP + UDP</option><option value="icmp" ${editFw?.protocol === 'icmp' ? 'selected' : ''}>ICMP</option><option value="any" ${editFw?.protocol === 'any' ? 'selected' : ''}>${L('Any', 'Herhangi', '任意')}</option></select></div>
        <div class="field"><label for="fwr_mac">${L('Device', 'Cihaz', '设备')}</label><select id="fwr_mac"><option value="">${L('All devices', 'Tüm cihazlar', '所有设备')}</option>${renderDeviceSelectOptions(d, { selectedMac: editFw?.mac || '', extraMacs: editFw?.mac ? [editFw.mac] : [] })}</select></div>
        <div class="field"><label for="fwr_dest">${L('Target IP / CIDR', 'Hedef IP / CIDR', '目标 IP / CIDR')}</label><input id="fwr_dest" type="text" value="${esc(editFw?.dest || '')}" placeholder="1.2.3.4 / 2001:db8::/48"></div>
        <div class="field"><label for="fwr_port">${L('Port / Range', 'Port / Aralık', '端口 / 范围')}</label><input id="fwr_port" type="text" value="${esc(editFw?.port || '')}" placeholder="443 / 8000:8080" oninput="if(this.value.includes('-'))this.value=this.value.replace(/-/g,':')"></div>
      </div>
      <div class="row">
        ${editFw
          ? `<button class="m3-btn sm" type="button" onclick="addFwRule()">${L('Update Rule', 'Kuralı Güncelle', '更新规则')}</button><button class="m3-btn text sm" type="button" onclick="cancelEditFwRule()">${L('Cancel', 'İptal', '取消')}</button>`
          : `<button class="m3-btn tonal sm" type="button" onclick="addFwRule()">${L('+ Add Rule', '+ Kural Ekle', '+ 添加规则')}</button>`}
      </div>`;
    })()}
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Unknown Device Policy', 'Bilinmeyen Cihaz Politikası', '未知设备策略')}</h2><div class="mut sm">${L('pocketd detects newly connecting MAC addresses in the background', 'İlk kez bağlanan MAC adreslerini pocketd arka planda algılar', 'pocketd 会在后台检测新接入的 MAC 地址')}</div></div>
      <span class="m3-pill ${unk ? 'warn' : ''}">${unk ? L('Auto-Block', 'Otomatik Engel', '自动拦截') : L('Notify Only', 'Sadece Bildir', '仅通知')}</span>
    </div>
    <div><button class="m3-btn ${unk ? 'tonal' : 'danger'}" type="button" onclick="toggleUnknownBlock(${!unk})">${unk ? L('Disable Auto-Block', 'Otomatik Engellemeyi Kapat', '停用自动拦截') : L('Enable Auto-Block', 'Otomatik Engellemeyi Aç', '启用自动拦截')}</button></div>
    ${(d.unknownEvents || []).length ? `<div class="m3-segmented-list">${[...d.unknownEvents].slice(-5).reverse().map(ev => `<div class="m3-list-item static">
      <span class="m3-item-body"><span class="m3-item-title tnum">${esc(ev.mac)} · ${esc(ev.ip)}</span><span class="m3-item-sub">${esc(formatRelativeLastSeen(ev.seenAtMillis))}</span></span>
      <span class="m3-pill ${ev.blocked ? 'err' : 'warn'}">${ev.blocked ? L('Blocked', 'Engellendi', '已拦截') : L('Detected', 'Algılandı', '已检测到')}</span>
    </div>`).join('')}</div>` : ''}
  </section>`;
}

async function testDns() {
  const srv = g('dns_srv')?.value.trim() || '';
  if (!srv) { toast(L('Enter a DNS server', 'DNS sunucusu gir', '输入 DNS 服务器'), true); return; }
  const out = g('dns_test_out');
  if (out) out.textContent = L('Testing…', 'Test ediliyor…', '正在测试…');
  try {
    const r = await api('/api/dns/test', { server: srv });
    if (out) { out.textContent = r.message; out.className = 'sm ok-text'; }
    toast(r.message);
  } catch (e) {
    if (out) { out.textContent = e.message; out.className = 'sm err-text'; }
    toast(e.message, true);
  }
}
async function loadDnsLog() {
  if (S.page === 'security') captureDnsFormDraft();
  S.dnsLogBusy = true;
  renderPage();
  try { S.dnsLog = await api('/api/dns/queries'); }
  catch (e) { S.dnsLog = { ok: false, entries: [], error: e.message }; }
  finally {
    if (S.page === 'security') captureDnsFormDraft();
    S.dnsLogBusy = false;
    renderPage();
  }
}
async function clearDnsLog() {
  if (S.page === 'security') captureDnsFormDraft();
  const ok = await confirmDialog(
    L('Clear all DNS query logs?', 'Tüm DNS sorgu günlükleri temizlensin mi?', '清空所有 DNS 查询日志吗？'),
    L('Clear', 'Temizle', '清空'),
  );
  if (!ok) return;
  await act('/api/dns/queries/clear', {}, L('DNS log cleared', 'DNS günlüğü temizlendi', 'DNS 日志已清空'));
  await loadDnsLog();
}
async function toggleUnknownBlock(enable) {
  if (enable) {
    const ok = await confirmDialog(
      L('Auto-block newly connecting unknown devices?', 'İlk kez bağlanan bilinmeyen cihazlar otomatik engellensin mi?', '自动封禁新接入的未知设备吗？'),
      L('Enable Auto-Block', 'Otomatik Engellemeyi Aç', '启用自动拦截'),
      {
        body: L(
          'Modern iOS, Android, Windows, and macOS devices use Private / Randomized Wi-Fi MAC addresses by default. If a family or admin device rotates its MAC address, it will be treated as a new unknown device and blocked automatically.\n\nCurrently known devices (including this device) remain allowed.',
          'Güncel iOS, Android, Windows ve macOS cihazlar varsayılan olarak Rastgele (Özel) Wi-Fi MAC adresi kullanır. Kendi telefonunuz veya bilgisayarınız MAC adresini yenilerse yeni cihaz sayılıp otomatik engellenebilir.\n\nŞu an kayıtlı olan cihazlar (bu cihaz dahil) izinli kalmaya devam eder.',
          '现代 iOS、Android、Windows 和 macOS 设备默认启用随机（私有）Wi-Fi MAC 地址。若家庭或管理设备更换了随机 MAC，将被视为未知设备并自动封禁。\n\n当前已知设备（包括本设备）将继续放行。',
        ),
      },
    );
    if (!ok) return;
  }
  await act('/api/unknown-block', { enabled: !!enable });
}
async function saveFirewall() {
  const fw = S.data?.network?.firewall || {};
  const allowWebPanel = g('fw_web').checked;
  const blockRouterAccess = g('fw_rtr').checked;
  const allowlistMode = g('fw_alw').checked;
  const blockedPorts = g('fw_ports').value.trim();
  const wpPort = S.data?.webPanel?.port || fw.webPanelPort || 8080;
  const warnings = [];
  if (!allowWebPanel) {
    warnings.push(L(
      `• "Allow local web panel (${wpPort})" is unchecked${blockRouterAccess ? ' while router port restriction is active' : ''} — you can lose access to this Web Panel immediately.`,
      `• "Yerel web paneline (${wpPort}) izin ver" kapatıldı${blockRouterAccess ? ' ve yönlendirici port kısıtlaması açık' : ''} — bu Web Paneline erişiminizi anında kaybedebilirsiniz.`,
      `• 已取消勾选“允许本地 Web 面板（${wpPort}）” — 您可能会立即失去对本控制台的访问。`,
    ));
  }
  if (portListMatchesPort(blockedPorts, wpPort)) {
    warnings.push(L(
      `• Blocked Ports includes the active Web Panel port (${wpPort}).`,
      `• Engelli Portlar listesi aktif Web Panel portunu (${wpPort}) içeriyor.`,
      `• 已拦截端口列表包含当前活动的 Web 面板端口（${wpPort}）。`,
    ));
  }
  if (allowlistMode) {
    const activeAccept = (fw.rules || []).filter(r => r && r.enabled !== false && r.action === 'accept');
    if (activeAccept.length === 0) {
      warnings.push(L(
        '• Allowlist mode is enabled with 0 active Allow rules — all internet traffic (except DNS) will be dropped for every hotspot device.',
        '• Allowlist modu açık ancak aktif hiçbir "İzin ver" özel kuralı yok — tüm hotspot cihazlarının DNS dışındaki internet trafiği kesilecektir.',
        '• 已启用白名单模式但没有活动的“允许”规则 — 所有热点设备除 DNS 外的互联网流量都将被阻断。',
      ));
    }
  }
  if (warnings.length > 0) {
    const ok = await confirmDialog(
      L('Apply firewall rules with lockout risk?', 'Kilitlenme riski taşıyan güvenlik duvarı kuralları uygulansın mı?', '应用存在锁定风险的防火墙规则吗？'),
      L('Apply Firewall', 'Güvenlik Duvarını Uygula', '应用防火墙'),
      { body: warnings.join('\n\n') },
    );
    if (!ok) return;
  }
  act('/api/network', {
    firewall: {
      clientIsolation: g('fw_iso').checked,
      blockRouterAccess,
      blockIpv6: g('fw_v6').checked,
      allowWebPanel,
      synFloodProtection: g('fw_syn').checked,
      synRatePerSec: +g('fw_syn_r').value || 25,
      synBurst: +g('fw_syn_b').value || 50,
      allowlistMode,
      blockedPorts,
    },
  }, L('Firewall saved', 'Güvenlik duvarı kaydedildi', '防火墙已保存'));
}
function editFwRule(i) {
  captureDnsFormDraft();
  S.editFwIdx = i;
  renderPage();
  const el = g('fwr_name');
  if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' });
}
function cancelEditFwRule() {
  captureDnsFormDraft();
  S.editFwIdx = null;
  renderPage();
}
async function addFwRule() {
  captureDnsFormDraft();
  const fw = S.data?.network?.firewall || {};
  const proto = g('fwr_proto').value;
  const port = g('fwr_port')?.value.trim() || '';
  const dest = g('fwr_dest')?.value.trim() || '';
  const mac = g('fwr_mac').value;
  const action = g('fwr_act').value;
  if (!mac && !dest && !port && proto === 'any') { toast(L('Provide at least one selector', 'En az bir seçici girin', '请至少提供一个选择条件'), true); return; }
  const wpPort = S.data?.webPanel?.port || fw.webPanelPort || 8080;
  const vm = String(S.data?.viewerMac || '').trim().toLowerCase();
  const hitsViewer = !mac || (vm && mac.toLowerCase() === vm);
  const hitsTcp = proto === 'tcp' || proto === 'both' || proto === 'any';
  const effPort = (proto === 'tcp' || proto === 'udp' || proto === 'both') ? port : '';
  const hitsAllOrPanel = (!effPort && !dest) || portListMatchesPort(effPort, wpPort) || (dest && S.data?.hotspotIp && dest.startsWith(S.data.hotspotIp));
  if (action === 'drop' && hitsViewer && hitsTcp && hitsAllOrPanel) {
    const ok = await confirmDialog(
      L('Add block rule affecting this device?', 'Bu cihazı etkileyen engelleme kuralı eklensin mi?', '添加会影响本设备的拦截规则吗？'),
      L('Add Block Rule', 'Engel Kuralını Ekle', '添加拦截规则'),
      {
        body: L(
          'This DROP rule matches your current device (or all devices) and can block internet or local Web Panel traffic.',
          'Bu ENGELLE kuralı şu anki cihazınızı (veya tüm cihazları) kapsıyor ve internet ya da yerel Web Panel trafiğini kesebilir.',
          '此拦截规则匹配当前设备（或所有设备），可能会阻断互联网或本地 Web 面板流量。',
        ),
      },
    );
    if (!ok) return;
  }
  const curRules = fw.rules || [];
  const editing = S.editFwIdx !== null && curRules[S.editFwIdx];
  const entry = {
    enabled: editing ? editing.enabled !== false : true,
    name: g('fwr_name').value.trim(),
    mac,
    action,
    protocol: proto,
    dest,
    port: effPort,
  };
  const rules = editing
    ? curRules.map((r, idx) => idx === S.editFwIdx ? entry : r)
    : [...curRules, entry];
  S.editFwIdx = null;
  act('/api/client/firewall', { firewall: { ...fw, rules } }, editing ? L('Rule updated', 'Kural güncellendi', '规则已更新') : L('Rule added', 'Kural eklendi', '规则已添加'));
}
function toggleFwRule(i) {
  const fw = S.data?.network?.firewall || {};
  const rules = (fw.rules || []).map((r, idx) => idx === i ? { ...r, enabled: !r.enabled } : r);
  act('/api/client/firewall', { firewall: { ...fw, rules } }, L('Rule updated', 'Kural güncellendi', '规则已更新'));
}
function removeFwRule(i) {
  if (S.editFwIdx === i) S.editFwIdx = null;
  else if (S.editFwIdx !== null && i < S.editFwIdx) S.editFwIdx--;
  const fw = S.data?.network?.firewall || {};
  const rules = fw.rules || [];
  const removed = rules[i];
  act(
    '/api/client/firewall',
    { firewall: { ...fw, rules: rules.filter((_, idx) => idx !== i) } },
    L('Rule deleted', 'Kural silindi', '规则已删除'),
    removed ? {
      actionLabel: L('Undo', 'Geri al', '撤销'),
      onAction: () => {
        const latest = S.data?.network?.firewall || {};
        const next = [...(latest.rules || [])];
        next.splice(Math.min(i, next.length), 0, removed);
        act('/api/client/firewall', { firewall: { ...latest, rules: next } }, L('Rule restored', 'Kural geri alındı', '规则已恢复'));
      },
    } : null,
  );
}

/* ==================== PAGE 5: VPN & ROUTING ==================== */
function renderRoutingPage(d) {
  const net = d.network || {};
  const ns = net.status || {};
  const wan = net.wan || {};
  const vpn = net.vpn || {};
  const wg = net.wireguard || {};
  const dh = net.dhcp || {};
  const vpnAvail = ns.vpnAvailableInterfaces || [];
  const wanAvail = ns.wanAvailable || [];
  const wanKindLabel = { cellular: L('Cellular', 'Mobil', '蜂窝网络'), wifi: 'Wi-Fi', usb: 'USB/Eth', other: L('Other', 'Diğer', '其他') };
  const vpnClients = (vpn.clients || []).filter(c => c && c.mac && (c.action === 'vpn' || c.action === 'bypass'));
  const dhcpRes = dh.reservations || [];
  const pfRules = net.portForwards || [];
  const srRules = net.staticRoutes || [];
  const routingNameByMac = Object.fromEntries(
    buildGroupDeviceOptions(d, [
      ...vpnClients.map(c => c.mac),
      ...dhcpRes.map(r => r.mac),
      ...(ns.dhcpLeases || []).map(l => l.mac),
      ...pfRules.map(r => r.targetMac),
    ]).map(x => [x.mac, x.title]),
  );
  if (S.editDhcpIdx !== null && (S.editDhcpIdx < 0 || S.editDhcpIdx >= dhcpRes.length)) S.editDhcpIdx = null;
  if (S.editPfIdx !== null && (S.editPfIdx < 0 || S.editPfIdx >= pfRules.length)) S.editPfIdx = null;
  if (S.editSrIdx !== null && (S.editSrIdx < 0 || S.editSrIdx >= srRules.length)) S.editSrIdx = null;
  const editDhcp = S.editDhcpIdx !== null ? dhcpRes[S.editDhcpIdx] : null;
  const editPf = S.editPfIdx !== null ? pfRules[S.editPfIdx] : null;
  const editSr = S.editSrIdx !== null ? srRules[S.editSrIdx] : null;

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('WAN Internet Source & Failover', 'WAN İnternet Kaynağı &amp; Failover', 'WAN 互联网来源与故障转移')}</h2><div class="mut sm">${L('Uplink interface selection and watchdog-based automatic failover', 'Çıkış arayüzü seçimi ve watchdog tabanlı otomatik yedekleme', '上行接口选择与基于看门狗的自动故障转移')}</div></div>
      <span class="m3-pill ${ns.wanFailoverActive ? 'warn' : (ns.wanApplied ? 'ok' : '')}">${esc(ns.wanInterface || ns.wanDefaultInterface || L('Auto', 'Otomatik', '自动'))}${ns.wanLatencyMs > 0 ? ` · ${ns.wanLatencyMs} ms` : ''}</span>
    </div>
    <div class="grid-2">
      <div class="field"><label for="wan_mode">${L('Mode', 'Mod', '模式')}</label>
        <select id="wan_mode">
          <option value="auto" ${!wan.mode || wan.mode === 'auto' ? 'selected' : ''}>${L('Auto (Android)', 'Otomatik (Android)', '自动（Android）')}</option>
          <option value="cellular" ${wan.mode === 'cellular' ? 'selected' : ''}>${L('Cellular data', 'Mobil veri', '蜂窝数据')}</option>
          <option value="wifi" ${wan.mode === 'wifi' ? 'selected' : ''}>Wi-Fi</option>
          <option value="usb" ${wan.mode === 'usb' ? 'selected' : ''}>${L('USB / Ethernet', 'USB / Ethernet', 'USB / 以太网')}</option>
          <option value="custom" ${wan.mode === 'custom' ? 'selected' : ''}>${L('Custom interface', 'Özel arayüz', '自定义接口')}</option>
        </select>
      </div>
      <div class="field"><label for="wan_if">${L('Interface', 'Arayüz', '接口')}</label>
        <select id="wan_if">
          <option value="" ${!wan.interface ? 'selected' : ''}>${L('Auto-select', 'Otomatik seç', '自动选择')}</option>
          ${wanAvail.map(w => `<option value="${esc(w.name)}" ${wan.interface === w.name ? 'selected' : ''}>${esc(w.name)} (${esc(wanKindLabel[w.kind] || w.kind)}${w.ipv4 ? ` · ${esc(w.ipv4)}` : ''})</option>`).join('')}
        </select>
      </div>
    </div>
    ${m3CheckRow('wan_fb', wan.fallbackToAuto !== false, `<span>${L('Fall back to auto if selected uplink drops', 'Seçilen kaynak koparsa otomatik kaynağa dön', '所选上行断开时回退到自动')}</span>`)}
    ${m3CheckRow('wan_fo', wan.failoverEnabled, `<span>${L('Automatic WAN Failover & Watchdog', 'Otomatik WAN Failover &amp; Watchdog', '自动 WAN 故障转移与看门狗')}</span>`, `onchange="const b=g('wan_fo_body');if(b)b.style.display=this.checked?'grid':'none';"`)}
    <div id="wan_fo_body" class="grid-4" style="display:${wan.failoverEnabled ? 'grid' : 'none'}">
      <div class="field">
        <label for="wan_bk">${L('Backup source', 'Yedek kaynak', '备用来源')}</label>
        <select id="wan_bk">
          <option value="cellular" ${!wan.backupMode || wan.backupMode === 'cellular' ? 'selected' : ''}>${L('Cellular', 'Mobil', '蜂窝网络')}</option>
          <option value="wifi" ${wan.backupMode === 'wifi' ? 'selected' : ''}>Wi-Fi</option>
          <option value="usb" ${wan.backupMode === 'usb' ? 'selected' : ''}>USB/Eth</option>
          <option value="auto" ${wan.backupMode === 'auto' ? 'selected' : ''}>${L('Auto', 'Otomatik', '自动')}</option>
        </select>
      </div>
      <div class="field">
        <label for="wan_wh">${L('Watchdog ping host', 'Watchdog ping hedefi', '看门狗 Ping 主机')}</label>
        <input id="wan_wh" type="text" value="${esc(wan.watchdogHost || '1.1.1.1')}" placeholder="1.1.1.1">
      </div>
      <div class="field">
        <label for="wan_ci">${L('Interval (s)', 'Aralık (sn)', '间隔（秒）')}</label>
        <input id="wan_ci" type="number" min="5" max="120" value="${wan.checkIntervalSec || 15}">
      </div>
      <div class="field">
        <label for="wan_ft">${L('Fail threshold', 'Hata eşiği', '失败阈值')}</label>
        <input id="wan_ft" type="number" min="1" max="10" value="${wan.failThreshold || 3}">
      </div>
    </div>
    <div><button class="m3-btn" type="button" onclick="saveWan()">${L('Save WAN Settings', 'WAN Ayarlarını Kaydet', '保存 WAN 设置')}</button></div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('VPN Tunnel & Kill-Switch', 'VPN Tüneli &amp; Kill-Switch', 'VPN 隧道与 Kill-Switch')}</h2><div class="mut sm">${L('Route hotspot traffic through an active VPN interface', 'Hotspot trafiğini aktif VPN arayüzünden geçir', '通过活动的 VPN 接口路由热点流量')}</div></div>
      <span class="m3-pill ${ns.vpnApplied ? 'ok' : (ns.vpnKillSwitchActive ? 'err' : '')}">${ns.vpnApplied ? esc(ns.vpnInterface || L('Active', 'Aktif', '已启用')) : (ns.vpnKillSwitchActive ? L('Kill-Switch', 'Kill-Switch', '断网保护') : L('Inactive', 'Pasif', '未启用'))}</span>
    </div>
    ${m3CheckRow('vpn_en', vpn.enabled, `<span>${L('Enable VPN routing', 'VPN yönlendirmesini etkinleştir', '启用 VPN 路由')}</span>`)}
    <div class="grid-2">
      <div class="field">
        <label for="vpn_if">${L('VPN interface', 'VPN arayüzü', 'VPN 接口')}</label>
        <select id="vpn_if">
          <option value="" ${!vpn.interface ? 'selected' : ''}>${L('Auto', 'Otomatik', '自动')} (${vpnAvail.length ? esc(vpnAvail.join(', ')) : L('no active VPN', 'aktif VPN yok', '无活动 VPN')})</option>
          ${[...new Set([...vpnAvail, ...(vpn.interface ? [vpn.interface] : [])])].map(iface => `<option value="${esc(iface)}" ${vpn.interface === iface ? 'selected' : ''}>${esc(iface)}</option>`).join('')}
        </select>
      </div>
      <div class="field">
        <label for="vpn_mode">${L('Routing scope', 'Kapsam', '路由范围')}</label>
        <select id="vpn_mode">
          <option value="all" ${vpn.mode !== 'selected' ? 'selected' : ''}>${L('All hotspot devices', 'Tüm hotspot cihazları', '所有热点设备')}</option>
          <option value="selected" ${vpn.mode === 'selected' ? 'selected' : ''}>${L('Selected devices only', 'Yalnızca seçili cihazlar', '仅所选设备')}</option>
        </select>
      </div>
    </div>
    ${m3CheckRow('vpn_ks', vpn.killSwitch, `<span>${L('Kill-Switch (prevent leaks if VPN drops)', 'Kill-Switch (VPN koparsa sızıntıyı önle)', 'Kill-Switch（VPN 断开时防止泄漏）')}</span>`)}
    <div><button class="m3-btn tonal" type="button" onclick="saveVpnRouting()">${L('Save VPN Routing', 'VPN Yönlendirmeyi Kaydet', '保存 VPN 路由')}</button></div>
    <div class="divider"></div>
    <h3 class="m3-title-md">${vpn.mode === 'selected' ? L('Selected VPN Devices', 'Seçili VPN Cihazları', '所选 VPN 设备') : L('Per-Device VPN Rules', 'Cihaz Bazlı VPN Kuralları', '按设备 VPN 规则')} (${vpnClients.length})</h3>
    <div class="m3-segmented-list">
      ${vpnClients.map(c => {
        const cmac = String(c.mac || '').trim().toLowerCase();
        return `<div class="m3-list-item static">
          <span class="m3-item-body">
            <span class="m3-item-title">${esc(routingNameByMac[cmac] || L('Unnamed device', 'Adsız cihaz', '未命名设备'))}</span>
            <span class="m3-item-sub mono tnum">${esc(cmac)}</span>
          </span>
          <span class="m3-pill ${c.action === 'vpn' ? 'pri' : 'warn'}">${c.action === 'vpn' ? L('Route via VPN', "VPN'den geçir", '经 VPN 路由') : L('Bypass VPN', "VPN'den muaf", '绕过 VPN')}</span>
          <button class="m3-btn danger sm" type="button" onclick="removeVpnClientRule('${esc(cmac)}')">${L('Remove', 'Kaldır', '移除')}</button>
        </div>`;
      }).join('') || `<div class="mut sm">${vpn.mode === 'selected' ? L('No devices selected for VPN yet. Add a device below.', 'Henüz VPN için seçili cihaz yok. Aşağıdan cihaz ekleyin.', '尚未选择经 VPN 路由的设备。请在下方添加设备。') : L('No per-device VPN overrides configured.', 'Tanımlı cihaz bazlı VPN kuralı yok.', '暂无按设备 VPN 规则。')}</div>`}
    </div>
    <div class="row" style="align-items:flex-end">
      <div class="field grow">
        <label for="vpn_cmac">${L('Device', 'Cihaz', '设备')}</label>
        <select id="vpn_cmac">
          <option value="">${L('Select device…', 'Cihaz seç…', '选择设备…')}</option>
          ${renderDeviceSelectOptions(d)}
        </select>
      </div>
      <div class="field" style="min-width:170px">
        <label for="vpn_cact">${L('Action', 'Kural', '规则')}</label>
        <select id="vpn_cact">
          <option value="vpn" ${vpn.mode === 'selected' ? 'selected' : ''}>${L('Route via VPN', "VPN'den geçir", '经 VPN 路由')}</option>
          <option value="bypass" ${vpn.mode !== 'selected' ? 'selected' : ''}>${L('Bypass VPN', "VPN'den muaf", '绕过 VPN')}</option>
        </select>
      </div>
      <button class="m3-btn tonal" type="button" onclick="addVpnClientRule()">${L('+ Add', '+ Ekle', '+ 添加')}</button>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Built-in WireGuard & OpenVPN', 'Dahili WireGuard &amp; OpenVPN', '内置 WireGuard 与 OpenVPN')}</h2><div class="mut sm">${L('Kernel WireGuard (client/server) — CSRF-protected key generation', 'Çekirdek WireGuard (istemci/sunucu) — CSRF korumalı anahtar üretimi', '内核 WireGuard（客户端/服务器）— 受 CSRF 保护的密钥生成')}</div></div>
      <span class="m3-pill ${ns.wgActive ? 'ok' : (ns.wgKernelSupported ? 'pri' : 'err')}">${ns.wgActive ? esc((ns.wgInterface || 'wgpr0') + ' ' + L('active', 'aktif', '已启用')) : (ns.wgKernelSupported ? L('Kernel WG ✓', 'Çekirdek WG ✓', '内核 WG ✓') : L('No WG', 'WG Yok', '无 WG'))}</span>
    </div>
    ${(() => {
      const wgRole = S.wgRoleDraft || (wg.role === 'server' ? 'server' : 'client');
      const wgPeers = wg.peers || [];
      const firstClientPeer = wg.role !== 'server' && wgPeers.length > 0 ? wgPeers[0] : null;
      const defaultWanIp = (wanAvail.find(w => w.hasDefaultRoute && w.ipv4) || wanAvail.find(w => w.ipv4))?.ipv4 || '';
      const defaultEndpoint = defaultWanIp ? `${defaultWanIp}:${wg.listenPort || 51820}` : '';
      const nextPeerHost = Math.min(254, wgPeers.length + 2);
      const ov = net.openvpn || {};
      const ovStored = !!ns.openvpnProfileStored || !!(ov.remote || ov.profileName);
      const ovActive = !!ns.openvpnActive;
      const ovBin = !!ns.openvpnBinaryAvailable;
      return `
      <div class="grid-3">
        <div class="field">
          <label for="wg_role">${L('Role', 'Rol', '角色')}</label>
          <select id="wg_role" onchange="S.wgRoleDraft=this.value;renderPage()">
            <option value="client" ${wgRole !== 'server' ? 'selected' : ''}>${L('Client (.conf)', 'İstemci (.conf)', '客户端（.conf）')}</option>
            <option value="server" ${wgRole === 'server' ? 'selected' : ''}>${L('Server (Remote Access)', 'Sunucu (Uzaktan Erişim)', '服务器（远程访问）')}</option>
          </select>
        </div>
        <div class="field">
          <label for="wg_addr">${L('Tunnel CIDR', 'Tünel CIDR', '隧道 CIDR')}</label>
          <input id="wg_addr" type="text" value="${esc(wg.address || (wgRole === 'server' ? '10.66.0.1/24' : ''))}" placeholder="${wgRole === 'server' ? '10.66.0.1/24' : '10.66.0.2/32'}">
        </div>
        ${wgRole === 'server'
          ? `<div class="field"><label for="wg_port">${L('UDP port', 'UDP portu', 'UDP 端口')}</label><input id="wg_port" type="number" min="1" max="65535" value="${wg.listenPort || 51820}" placeholder="51820"></div>`
          : `<div class="field"><label for="wg_dns">${L('Tunnel DNS (opt.)', 'Tünel DNS (ops.)', '隧道 DNS（可选）')}</label><input id="wg_dns" type="text" value="${esc(wg.dns || '')}" placeholder="1.1.1.1"></div>`}
      </div>
      ${wgRole !== 'server' ? `
        ${(wg.address || firstClientPeer) ? `<div class="m3-inline-banner">
          <span class="tnum">${L('Configured tunnel:', 'Kayıtlı tünel:', '已配置隧道：')} <strong>${esc(wg.address || '—')}</strong>${firstClientPeer?.endpoint ? ` → ${esc(firstClientPeer.endpoint)}` : ''}</span>
          ${ns.wgPublicKey ? `<code class="inline">${esc(ns.wgPublicKey.slice(0, 16))}…</code>` : ''}
        </div>` : ''}
        ${m3CheckRow('wg_auto', wg.autoRouteHotspot !== false, `<span>${L('Auto-route hotspot traffic in client mode', 'İstemci modunda hotspot trafiğini otomatik yönlendir', '客户端模式下自动路由热点流量')}</span>`)}
        <div class="field"><label for="wg_conf">${L('Import client .conf', 'İstemci .conf içe aktar', '导入客户端 .conf')}</label><textarea id="wg_conf" rows="4" class="mono" placeholder="[Interface]&#10;PrivateKey = ...&#10;Address = 10.66.0.2/24&#10;&#10;[Peer]&#10;PublicKey = ...&#10;Endpoint = vpn.example.com:51820"></textarea></div>
        <div class="row">
          <button class="m3-btn tonal sm" type="button" onclick="importWgConf()">${L('Import & Enable .conf', '.conf İçe Aktar ve Aç', '导入并启用 .conf')}</button>
          <button class="m3-btn sm" type="button" onclick="toggleWg(true)">${L('Save / Enable', 'Kaydet / Aç', '保存 / 启用')}</button>
          ${(wg.enabled || ns.wgActive) ? `<button class="m3-btn danger sm" type="button" onclick="toggleWg(false)">${L('Disable', 'Kapat', '停用')}</button>` : ''}
        </div>
      ` : `
        <div class="row">
          <button class="m3-btn tonal sm" type="button" onclick="wgKeygenServer()">${ns.wgPublicKey ? L('Rotate Server Key', 'Sunucu Anahtarını Yenile', '轮换服务器密钥') : L('Generate Server Key', 'Sunucu Anahtarı Üret', '生成服务器密钥')}</button>
          <button class="m3-btn sm" type="button" onclick="toggleWg(true)">${L('Save / Enable Server', 'Sunucuyu Kaydet / Aç', '保存 / 启用服务器')}</button>
          ${(wg.enabled || ns.wgActive) ? `<button class="m3-btn danger sm" type="button" onclick="toggleWg(false)">${L('Disable', 'Kapat', '停用')}</button>` : ''}
        </div>
        ${ns.wgPublicKey ? `<div class="mut sm" style="word-break:break-all">${L('Server public key:', 'Sunucu açık anahtarı:', '服务器公钥：')} <code class="inline">${esc(ns.wgPublicKey)}</code></div>` : `<div class="m3-inline-banner warn"><span>${L('Generate a server key first before adding client peers.', 'İstemci eşleri eklemeden önce "Sunucu Anahtarı Üret" ile sunucu anahtarını oluşturun.', '添加客户端对等端之前，请先点击“生成服务器密钥”。')}</span></div>`}
        <div class="divider"></div>
        <h3 class="m3-title-md">${L('Server Peers', 'Sunucu Eşleri', '服务器对等端')} (${wgPeers.length})</h3>
        <div class="m3-segmented-list">
          ${wgPeers.map((p, i) => {
            const st = (ns.wgPeers || []).find(x => x.publicKey === p.publicKey) || {};
            return `<div class="m3-list-item static">
              <span class="m3-item-body"><span class="m3-item-title">${esc(p.name || p.publicKey.slice(0, 12) + '…')}</span><span class="m3-item-sub tnum">${esc((p.allowedIps || []).join(', '))}${(st.rxBytes || st.txBytes) ? ` · ↓ ${fmtB(st.rxBytes)} / ↑ ${fmtB(st.txBytes)}` : ''}</span></span>
              <button class="m3-btn danger sm" type="button" onclick="removeWgPeer(${i})">${L('Delete', 'Sil', '删除')}</button>
            </div>`;
          }).join('') || `<div class="mut sm">${L('No peers configured yet.', 'Henüz eş tanımlı değil.', '尚未配置对等端。')}</div>`}
        </div>
        <div class="grid-3">
          <div class="field">
            <label for="wg_pname">${L('Peer name', 'Eş adı', '对等端名称')}</label>
            <input id="wg_pname" type="text" placeholder="${esc(L('e.g. Laptop', 'örn. Laptop', '如 Laptop'))}">
          </div>
          <div class="field">
            <label for="wg_pip">${L('Client CIDR', 'İstemci CIDR', '客户端 CIDR')}</label>
            <input id="wg_pip" type="text" value="10.66.0.${nextPeerHost}/32" placeholder="10.66.0.2/32">
          </div>
          <div class="field">
            <label for="wg_ep">${L('Server endpoint', 'Sunucu uç noktası', '服务器地址')}</label>
            <input id="wg_ep" type="text" value="${esc(defaultEndpoint)}" placeholder="203.0.113.10:51820">
          </div>
        </div>
        <div><button class="m3-btn tonal sm" type="button" onclick="addWgPeer()">${L('+ Add Peer & Generate .conf', '+ Eş Ekle &amp; .conf Üret', '+ 添加对等端并生成 .conf')}</button></div>
        ${S.wgOutConf ? `<div class="field">
          <label>${L('Generated Client Config (Private key shown once)', 'Üretilen İstemci .conf (Özel anahtar yalnızca bir kez gösterilir)', '生成的客户端配置（私钥仅显示一次）')}</label>
          <textarea rows="6" readonly class="mono">${esc(S.wgOutConf)}</textarea>
          <div class="row" style="gap:8px">
            <button class="m3-btn tonal sm" type="button" onclick="copyText(S.wgOutConf,L('.conf copied','.conf kopyalandı', '.conf 已复制'))">${ico('copy', 'ico-sm')} ${L('Copy', 'Kopyala', '复制')}</button>
            <button class="m3-btn outlined sm" type="button" onclick="downloadWgPeerConf()">${ico('download', 'ico-sm')} ${L('Download .conf', '.conf İndir', '下载 .conf')}</button>
          </div>
        </div>` : ''}
      `}
      <div class="divider"></div>
      <div class="row between" style="align-items:center;flex-wrap:wrap;gap:8px">
        <h3 class="m3-title-md">OpenVPN (.ovpn)</h3>
        <div class="row" style="gap:6px">
          <span class="m3-pill ${ovBin ? 'pri' : 'warn'}">${ovBin ? L('Binary installed', 'Binary kurulu', '二进制已安装') : L('Binary missing', 'Binary yok', '二进制缺失')}</span>
          <span class="m3-pill ${ovActive ? 'ok' : (ov.enabled ? 'warn' : (ovStored ? 'pri' : ''))}">${ovActive ? 'tunpr0 ' + L('active', 'aktif', '已启用') : (ov.enabled ? L('Enabled (waiting)', 'Etkin (bekleniyor)', '已启用（等待中）') : (ovStored ? L('Profile saved', 'Profil kayıtlı', '配置已保存') : L('No profile', 'Profil yok', '无配置')))}</span>
        </div>
      </div>
      ${ovStored ? `<div class="m3-inline-banner">
        <span class="tnum"><strong>${esc(ov.profileName || 'openvpn.ovpn')}</strong>${ov.remote ? ` · ${esc(ov.remote)}:${ov.port || 1194} (${esc((ov.proto || 'udp').toUpperCase())})` : ''}</span>
        <div class="row" style="gap:6px">
          ${ov.enabled
            ? `<button class="m3-btn tonal sm" type="button" onclick="toggleOvpn(false)">${L('Disable', 'Kapat', '停用')}</button>`
            : `<button class="m3-btn sm" type="button" onclick="toggleOvpn(true)" ${ovBin ? '' : 'disabled'}>${L('Enable', 'Aç', '启用')}</button>`}
          <button class="m3-btn danger sm" type="button" onclick="deleteOvpnProfile()">${L('Delete Profile', 'Profili Sil', '删除配置')}</button>
        </div>
      </div>` : ''}
      ${m3CheckRow('ovpn_auto', ov.autoRouteHotspot !== false, `<span>${L('Auto-route hotspot traffic through OpenVPN', 'Hotspot trafiğini OpenVPN üzerinden yönlendir', '通过 OpenVPN 自动路由热点流量')}</span>`)}
      <div class="field">
        <label for="ovpn_name">${L('Profile name', 'Profil adı', '配置名称')}</label>
        <input id="ovpn_name" type="text" value="${esc(ov.profileName || 'profile.ovpn')}" placeholder="profile.ovpn">
      </div>
      <div class="field">
        <label for="ovpn_txt">${L('.ovpn profile content', '.ovpn profil içeriği', '.ovpn 配置内容')}</label>
        <textarea id="ovpn_txt" rows="3" class="mono" placeholder="${esc(ovStored ? L('Paste new .ovpn content to replace saved profile…', 'Kayıtlı profili değiştirmek için yeni .ovpn içeriğini yapıştırın…', '粘贴新的 .ovpn 内容以替换已保存的配置…') : L('Paste .ovpn content', '.ovpn içeriğini yapıştır', '粘贴 .ovpn 内容'))}"></textarea>
      </div>
      <div><button class="m3-btn tonal sm" type="button" onclick="saveOvpn()">${ovStored ? L('Update .ovpn Profile', '.ovpn Profilini Güncelle', '更新 .ovpn 配置') : L('Save .ovpn Profile', '.ovpn Profilini Kaydet', '保存 .ovpn 配置')}</button></div>`;
    })()}
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('DHCP Server & Active Leases', 'DHCP Sunucusu &amp; Aktif Kiralar', 'DHCP 服务器与活动租约')}</h2><div class="mut sm">${L('Static IP reservations and custom pool', 'Sabit IP rezervasyonları ve özel havuz', '静态 IP 保留和自定义地址池')}</div></div>
      <span class="m3-pill ${ns.dhcpServerActive ? 'ok' : ''}">${ns.dhcpServerActive ? L('Active', 'Aktif', '已启用') : L('Inactive', 'Pasif', '未启用')} · ${L(`${(ns.dhcpLeases || []).length} leases`, `${(ns.dhcpLeases || []).length} kira`, `${(ns.dhcpLeases || []).length} 个租约`)}</span>
    </div>
    ${m3CheckRow('dh_en', dh.enabled, `<span>${L('Enable local DHCP server', 'Yerel DHCP sunucusunu etkinleştir', '启用本地 DHCP 服务器')}</span>`, `onchange="const b=g('dh_body');if(b)b.style.display=this.checked?'grid':'none';"`)}
    <div id="dh_body" class="grid-3" style="display:${dh.enabled ? 'grid' : 'none'}">
      <div class="field">
        <label for="dh_mode">${L('DHCP mode', 'DHCP modu', 'DHCP 模式')}</label>
        <select id="dh_mode"><option value="reservations" ${dh.mode !== 'full' ? 'selected' : ''}>${L('Reservations only', 'Yalnızca rezervasyonlar', '仅保留地址')}</option><option value="full" ${dh.mode === 'full' ? 'selected' : ''}>${L('Full pool', 'Tam havuz', '完整地址池')}</option></select>
      </div>
      <div class="field">
        <label for="dh_ls">${L('Lease time (s)', 'Kira süresi (sn)', '租期（秒）')}</label>
        <input id="dh_ls" type="number" min="300" max="86400" value="${dh.leaseSeconds || 3600}">
      </div>
      <div class="field">
        <label for="dh_sub">${L('Custom subnet (opt.)', 'Özel alt ağ (ops.)', '自定义子网（可选）')}</label>
        <input id="dh_sub" type="text" value="${esc(dh.customSubnet || '')}" placeholder="192.168.50.1/24">
      </div>
      <div class="field">
        <label for="dh_dns">${L('DNS IPv4 (opt.)', 'DNS IPv4 (ops.)', 'DNS IPv4（可选）')}</label>
        <input id="dh_dns" type="text" value="${esc(dh.dnsServer || '')}" placeholder="1.1.1.1">
      </div>
      <div class="field">
        <label for="dh_ps">${L('Pool start (opt.)', 'Havuz başlangıç (ops.)', '地址池起始（可选）')}</label>
        <input id="dh_ps" type="text" value="${esc(dh.poolStart || '')}" placeholder="192.168.50.20">
      </div>
      <div class="field">
        <label for="dh_pe">${L('Pool end (opt.)', 'Havuz bitiş (ops.)', '地址池结束（可选）')}</label>
        <input id="dh_pe" type="text" value="${esc(dh.poolEnd || '')}" placeholder="192.168.50.200">
      </div>
    </div>
    <div><button class="m3-btn tonal sm" type="button" onclick="saveDhcp()">${L('Save DHCP', 'DHCP Kaydet', '保存 DHCP')}</button></div>
    <div class="divider"></div>
    <h3 class="m3-title-md">${L('Reservations', 'Rezervasyonlar', '保留地址')} (${dhcpRes.length})</h3>
    <div class="m3-segmented-list">
      ${dhcpRes.map((r, i) => {
        const rmac = String(r.mac || '').trim().toLowerCase();
        const rtitle = r.hostname || routingNameByMac[rmac] || r.mac;
        return `<div class="m3-list-item static${S.editDhcpIdx === i ? ' editing' : ''}">
        <span class="m3-item-body"><span class="m3-item-title">${esc(rtitle)}</span><span class="m3-item-sub mono tnum">${esc(r.mac)} → ${esc(r.ipv4)}</span></span>
        <button class="m3-btn text sm" type="button" onclick="editDhcpRes(${i})">${L('Edit', 'Düzenle', '编辑')}</button>
        <button class="m3-btn danger sm" type="button" onclick="removeDhcpRes(${i})">${L('Delete', 'Sil', '删除')}</button>
      </div>`;
      }).join('') || `<div class="mut sm">${L('No reservations.', 'Rezervasyon yok.', '暂无保留地址。')}</div>`}
    </div>
    <div class="field">
      <label for="dh_rdev">${L('Fill from known device', 'Kayıtlı cihazdan doldur', '从已知设备填充')}</label>
      <select id="dh_rdev" onchange="onPickDhcpDevice(this)">
        <option value="">${L('Pick device (optional)…', 'Cihaz seç (opsiyonel)…', '选择设备（可选）…')}</option>
        ${renderDeviceSelectOptions(d, { selectedMac: editDhcp?.mac || '', extraMacs: [...(ns.dhcpLeases || []).map(l => l.mac), ...(editDhcp?.mac ? [editDhcp.mac] : [])] })}
      </select>
    </div>
    <div class="grid-3">
      <div class="field">
        <label for="dh_rmac">MAC</label>
        <input id="dh_rmac" type="text" value="${esc(editDhcp?.mac || '')}" placeholder="aa:bb:cc:dd:ee:ff">
      </div>
      <div class="field">
        <label for="dh_rip">${L('Static IPv4', 'Sabit IPv4', '静态 IPv4')}</label>
        <input id="dh_rip" type="text" value="${esc(editDhcp?.ipv4 || '')}" placeholder="192.168.43.50">
      </div>
      <div class="field">
        <label for="dh_rhost">${L('Device name (opt.)', 'Cihaz adı (ops.)', '设备名称（可选）')}</label>
        <input id="dh_rhost" type="text" value="${esc(editDhcp?.hostname || '')}" placeholder="${esc(L('e.g. Printer', 'örn. Yazıcı', '如 打印机'))}">
      </div>
    </div>
    <div class="row">
      ${editDhcp
        ? `<button class="m3-btn sm" type="button" onclick="addDhcpRes()">${L('Update Reservation', 'Rezervasyonu Güncelle', '更新保留地址')}</button><button class="m3-btn text sm" type="button" onclick="cancelEditDhcpRes()">${L('Cancel', 'İptal', '取消')}</button>`
        : `<button class="m3-btn tonal sm" type="button" onclick="addDhcpRes()">${L('+ Add Reservation', '+ Rezervasyon Ekle', '+ 添加保留地址')}</button>`}
    </div>
    <div class="divider"></div>
    <h3 class="m3-title-md">${L('Active Leases', 'Aktif Kiralar', '活动租约')}</h3>
    <div class="table-wrap"><table class="m3-table"><thead><tr><th>${L('Device', 'Cihaz', '设备')}</th><th>MAC</th><th>IPv4</th><th></th></tr></thead><tbody>
      ${(ns.dhcpLeases || []).map(l => {
        const lmac = String(l.mac || '').trim().toLowerCase();
        const ltitle = routingNameByMac[lmac] || l.hostname || l.mac;
        const alreadyRes = dhcpRes.some(r => String(r.mac || '').trim().toLowerCase() === lmac);
        return `<tr>
          <td>${esc(ltitle)}</td>
          <td class="mono">${esc(l.mac)}</td>
          <td><span class="m3-pill ok tnum">${esc(l.ipv4)}</span></td>
          <td style="text-align:right">${alreadyRes
            ? `<span class="m3-pill pri">${L('Reserved', 'Sabit IP', '已保留')}</span>`
            : `<button class="m3-btn tonal sm" type="button" data-mac="${esc(lmac)}" data-ipv4="${esc(l.ipv4)}" data-host="${esc(ltitle === l.mac ? '' : ltitle)}" onclick="reserveDhcpLeaseQuick(this)">${L('Reserve IP', 'Sabit IP Yap', '设为静态 IP')}</button>`}</td>
        </tr>`;
      }).join('') || `<tr><td colspan="4" class="mut">${L('No active leases.', 'Aktif kira yok.', '暂无活动租约。')}</td></tr>`}
    </tbody></table></div>
  </section>

  <section class="grid-2">
    <div class="m3-card">
      <div class="m3-card-header"><h2 class="m3-title-md">${L('Port Forwarding (DNAT)', 'Port Yönlendirme (DNAT)', '端口转发（DNAT）')}</h2><span class="m3-pill ${ns.portForwardsApplied > 0 ? 'ok' : ''}">${ns.portForwardsApplied || 0} ${L('active', 'aktif', '已启用')}</span></div>
      <div class="m3-segmented-list">
        ${pfRules.map((r, i) => {
          const tmac = String(r.targetMac || '').trim().toLowerCase();
          const tname = tmac ? routingNameByMac[tmac] : '';
          const rawIp = String(r.targetIp || '').trim();
          const ipDisp = rawIp.includes(':') ? `[${rawIp}]` : rawIp;
          const tgtDisp = tmac ? (tname && tname !== r.targetMac ? `${tname} (${r.targetMac})` : r.targetMac) : ipDisp;
          return `<div class="m3-list-item static${S.editPfIdx === i ? ' editing' : ''}">
          <span class="m3-item-body"><span class="m3-item-title">${esc(r.name || r.protocol.toUpperCase())}</span><span class="m3-item-sub tnum">${esc(r.protocol.toUpperCase())} ${r.externalPort} → ${esc(tgtDisp)}:${r.targetPort}</span></span>
          <button class="m3-btn tonal sm" type="button" onclick="togglePortForward(${i})">${r.enabled ? L('On', 'Açık', '已开启') : L('Off', 'Kapalı', '已关闭')}</button>
          <button class="m3-btn text sm" type="button" onclick="editPortForward(${i})">${L('Edit', 'Düzenle', '编辑')}</button>
          <button class="m3-btn danger sm" type="button" onclick="removePortForward(${i})">${L('Delete', 'Sil', '删除')}</button>
        </div>`;
        }).join('') || `<div class="mut sm">${L('No rules.', 'Kural yok.', '暂无规则。')}</div>`}
      </div>
      <div class="grid-2">
        <div class="field">
          <label for="pf_name">${L('Rule name', 'Kural adı', '规则名称')}</label>
          <input id="pf_name" type="text" value="${esc(editPf?.name || '')}" placeholder="${esc(L('e.g. SSH / Web', 'örn. SSH / Web', '如 SSH / Web'))}">
        </div>
        <div class="field">
          <label for="pf_proto">${L('Protocol', 'Protokol', '协议')}</label>
          <select id="pf_proto"><option value="tcp" ${!editPf || editPf.protocol === 'tcp' ? 'selected' : ''}>TCP</option><option value="udp" ${editPf?.protocol === 'udp' ? 'selected' : ''}>UDP</option><option value="both" ${editPf?.protocol === 'both' ? 'selected' : ''}>TCP + UDP</option></select>
        </div>
        <div class="field">
          <label for="pf_ext">${L('External port', 'Dış port', '外部端口')}</label>
          <input id="pf_ext" type="number" min="1" max="65535" value="${editPf ? esc(editPf.externalPort) : ''}" placeholder="8080">
        </div>
        <div class="field">
          <label for="pf_tgt">${L('Target port', 'Hedef port', '目标端口')}</label>
          <input id="pf_tgt" type="number" min="1" max="65535" value="${editPf ? esc(editPf.targetPort) : ''}" placeholder="80">
        </div>
        <div class="field">
          <label for="pf_mac">${L('Target device (MAC)', 'Hedef cihaz (MAC)', '目标设备 (MAC)')}</label>
          <select id="pf_mac"><option value="">${L('Select device…', 'Cihaz seç…', '选择设备…')}</option>${renderDeviceSelectOptions(d, { selectedMac: editPf?.targetMac || '', extraMacs: editPf?.targetMac ? [editPf.targetMac] : [] })}</select>
        </div>
        <div class="field">
          <label for="pf_ip">${L('or Target IPv4', 'veya Hedef IPv4', '或目标 IPv4')}</label>
          <input id="pf_ip" type="text" value="${esc(editPf?.targetIp || '')}" placeholder="192.168.43.50">
        </div>
        <div class="field" style="grid-column:1 / -1">
          <label for="pf_src">${L('Source interface (opt.)', 'Kaynak arayüz (ops.)', '来源接口（可选）')}</label>
          <input id="pf_src" type="text" value="${esc(editPf?.sourceInterface || '')}" placeholder="ccmni0 / wlan0">
        </div>
      </div>
      <div class="row">
        ${editPf
          ? `<button class="m3-btn sm" type="button" onclick="addPortForward()">${L('Update Rule', 'Kuralı Güncelle', '更新规则')}</button><button class="m3-btn text sm" type="button" onclick="cancelEditPortForward()">${L('Cancel', 'İptal', '取消')}</button>`
          : `<button class="m3-btn tonal sm" type="button" onclick="addPortForward()">${L('+ Add Port Rule', '+ Port Kuralı Ekle', '+ 添加端口规则')}</button>`}
      </div>
    </div>

    <div class="m3-card">
      <div class="m3-card-header"><h2 class="m3-title-md">${L('Static Routes', 'Statik Rotalar', '静态路由')}</h2><span class="m3-pill ${ns.staticRoutesApplied > 0 ? 'ok' : ''}">${ns.staticRoutesApplied || 0} ${L('active', 'aktif', '已启用')}</span></div>
      <div class="m3-segmented-list">
        ${srRules.map((r, i) => `<div class="m3-list-item static${S.editSrIdx === i ? ' editing' : ''}">
          <span class="m3-item-body"><span class="m3-item-title">${esc(r.name || r.destination)}</span><span class="m3-item-sub tnum">${esc(r.destination)}${r.gateway ? ` via ${esc(r.gateway)}` : ''}${r.interface ? ` dev ${esc(r.interface)}` : ''}</span></span>
          <button class="m3-btn tonal sm" type="button" onclick="toggleStaticRoute(${i})">${r.enabled ? L('On', 'Açık', '已开启') : L('Off', 'Kapalı', '已关闭')}</button>
          <button class="m3-btn text sm" type="button" onclick="editStaticRoute(${i})">${L('Edit', 'Düzenle', '编辑')}</button>
          <button class="m3-btn danger sm" type="button" onclick="removeStaticRoute(${i})">${L('Delete', 'Sil', '删除')}</button>
        </div>`).join('') || `<div class="mut sm">${L('No routes.', 'Rota yok.', '暂无路由。')}</div>`}
      </div>
      <div class="grid-2">
        <div class="field">
          <label for="sr_name">${L('Route name', 'Rota adı', '路由名称')}</label>
          <input id="sr_name" type="text" value="${esc(editSr?.name || '')}" placeholder="${esc(L('e.g. Home LAN', 'örn. Ev Ağı', '如 家庭局域网'))}">
        </div>
        <div class="field">
          <label for="sr_dest">${L('Destination CIDR', 'Hedef CIDR', '目标 CIDR')}</label>
          <input id="sr_dest" type="text" value="${esc(editSr?.destination || '')}" placeholder="192.168.50.0/24">
        </div>
        <div class="field">
          <label for="sr_gw">${L('Gateway IPv4', 'Ağ geçidi IPv4', '网关 IPv4')}</label>
          <input id="sr_gw" type="text" value="${esc(editSr?.gateway || '')}" placeholder="192.168.43.2">
        </div>
        <div class="field">
          <label for="sr_if">${L('Interface (opt.)', 'Arayüz (ops.)', '接口（可选）')}</label>
          <input id="sr_if" type="text" value="${esc(editSr?.interface || '')}" placeholder="tun0 / wlan0">
        </div>
      </div>
      <div class="row">
        ${editSr
          ? `<button class="m3-btn sm" type="button" onclick="addStaticRoute()">${L('Update Route', 'Rotayı Güncelle', '更新路由')}</button><button class="m3-btn text sm" type="button" onclick="cancelEditStaticRoute()">${L('Cancel', 'İptal', '取消')}</button>`
          : `<button class="m3-btn tonal sm" type="button" onclick="addStaticRoute()">${L('+ Add Route', '+ Rota Ekle', '+ 添加路由')}</button>`}
      </div>
    </div>
  </section>`;
}

function saveWan() {
  act('/api/network', {
    wan: {
      mode: g('wan_mode').value, interface: g('wan_if').value, fallbackToAuto: g('wan_fb').checked,
      failoverEnabled: g('wan_fo').checked, backupMode: g('wan_bk').value,
      watchdogHost: g('wan_wh').value.trim(), checkIntervalSec: +g('wan_ci').value || 15, failThreshold: +g('wan_ft').value || 3,
    },
  }, L('WAN settings saved', 'WAN ayarları kaydedildi', 'WAN 设置已保存'));
}
async function saveVpnRouting() {
  const enabled = g('vpn_en').checked;
  const iface = g('vpn_if').value;
  const mode = g('vpn_mode').value;
  const killSwitch = g('vpn_ks').checked;
  const vpnAvail = S.data?.network?.status?.vpnAvailableInterfaces || [];
  const selectedVpnCount = (S.data?.network?.vpn?.clients || []).filter(c => c && c.mac && c.action === 'vpn').length;

  if (killSwitch && (vpnAvail.length === 0 || (iface && !vpnAvail.includes(iface)))) {
    const ok = await confirmDialog(
      L('Enable Kill-Switch with no active VPN tunnel?', 'Aktif VPN tüneli yokken Kill-Switch açılsın mı?', '当前无活动 VPN 隧道，确定启用 Kill-Switch 吗？'),
      L('Enable Kill-Switch', 'Kill-Switch Aç', '启用断网保护'),
      {
        body: L(
          `No active VPN interface (${iface || 'auto'}) is currently connected. Enabling Kill-Switch will immediately drop internet traffic for routed hotspot devices until a VPN tunnel comes up.`,
          `Şu an bağlı aktif bir VPN arayüzü (${iface || 'otomatik'}) bulunmuyor. Kill-Switch açıldığında VPN tüneli kurulana kadar kapsamdaki hotspot cihazlarının internet çıkışı anında kesilecektir.`,
          `当前没有已连接的活动 VPN 接口（${iface || '自动'}）。启用 Kill-Switch 后，在 VPN 隧道建立之前，所选热点设备的互联网访问将立即被阻断。`,
        ),
      },
    );
    if (!ok) return;
  } else if (enabled && mode === 'selected' && selectedVpnCount === 0) {
    const ok = await confirmDialog(
      L('Save "Selected devices only" with 0 devices?', '"Yalnızca seçili cihazlar" modu 0 cihazla kaydedilsin mi?', '尚未选择任何设备，确定保存“仅所选设备”模式吗？'),
      L('Save', 'Kaydet', '保存'),
      {
        tone: 'primary',
        body: L(
          'No devices are assigned to "Route via VPN" below yet, so no hotspot client will use the VPN until you add devices.',
          'Aşağıdaki listede henüz "VPN\'den geçir" olarak atanmış cihaz yok; cihaz ekleyene kadar hiçbir istemci VPN kullanmayacak.',
          '下方列表尚未添加任何“经 VPN 路由”的设备，在添加设备前不会有任何客户端经由 VPN 上网。',
        ),
      },
    );
    if (!ok) return;
  }
  act('/api/network', {
    vpn: { enabled, interface: iface, mode, killSwitch },
  }, L('VPN routing saved', 'VPN yönlendirme kaydedildi', 'VPN 路由已保存'));
}
function addVpnClientRule() {
  const mac = String(g('vpn_cmac')?.value || '').trim().toLowerCase();
  if (!mac) { toast(L('Select a device', 'Cihaz seçin', '请选择设备'), true); return; }
  const action = g('vpn_cact')?.value || 'vpn';
  act('/api/client/vpn', { mac, action }, L('VPN device rule saved', 'Cihaz VPN kuralı kaydedildi', '设备 VPN 规则已保存'));
}
function removeVpnClientRule(rawMac) {
  const mac = String(rawMac || '').trim().toLowerCase();
  if (!mac) return;
  const prev = (S.data?.network?.vpn?.clients || []).find(c => String(c.mac || '').trim().toLowerCase() === mac) || null;
  act(
    '/api/client/vpn',
    { mac, action: 'inherit' },
    L('VPN device rule removed', 'Cihaz VPN kuralı kaldırıldı', '设备 VPN 规则已移除'),
    prev ? {
      actionLabel: L('Undo', 'Geri al', '撤销'),
      onAction: () => act('/api/client/vpn', { mac, action: prev.action }, L('VPN device rule restored', 'Cihaz VPN kuralı geri alındı', '设备 VPN 规则已恢复')),
    } : null,
  );
}
async function importWgConf() {
  const confText = g('wg_conf')?.value.trim() || '';
  if (!confText) { toast(L('Paste .conf content', '.conf içeriğini yapıştırın', '粘贴 .conf 内容'), true); return; }
  const r = await act('/api/network/wireguard', { confText, autoRouteHotspot: g('wg_auto') ? g('wg_auto').checked : true }, L('WireGuard .conf imported', 'WireGuard .conf içe aktarıldı', 'WireGuard .conf 已导入'));
  if (r) S.wgRoleDraft = null;
}
async function toggleWg(enabled) {
  const cur = S.data?.network?.wireguard || {};
  const role = g('wg_role')?.value || cur.role || 'client';
  const r = await act('/api/network/wireguard', {
    wireguard: {
      ...cur,
      enabled,
      role,
      address: (g('wg_addr')?.value || cur.address || '').trim(),
      dns: g('wg_dns') ? g('wg_dns').value.trim() : (cur.dns || ''),
      listenPort: g('wg_port') ? (+g('wg_port').value || 51820) : (cur.listenPort || 51820),
      autoRouteHotspot: g('wg_auto') ? g('wg_auto').checked : (cur.autoRouteHotspot !== false),
    },
    keepPrivateKey: true,
  }, enabled ? L('WireGuard saved', 'WireGuard kaydedildi', 'WireGuard 已保存') : L('WireGuard disabled', 'WireGuard kapatıldı', 'WireGuard 已停用'));
  if (r) S.wgRoleDraft = null;
}
async function wgKeygenServer() {
  const cur = S.data?.network?.wireguard || {};
  const ns = S.data?.network?.status || {};
  const peerCount = (cur.peers || []).length;
  if (ns.wgPublicKey || peerCount > 0) {
    const ok = await confirmDialog(
      L('Rotate WireGuard server key?', 'WireGuard sunucu anahtarı yenilensin mi?', '确定轮换 WireGuard 服务器密钥吗？'),
      L('Generate New Key', 'Yeni Anahtar Üret', '生成新密钥'),
      {
        body: peerCount > 0
          ? L(
            `Generating a new server key overwrites the current private key and permanently invalidates all ${peerCount} existing client .conf profiles. Every peer will need a newly generated .conf.`,
            `Yeni sunucu anahtarı üretmek mevcut özel anahtarı ezer ve kayıtlı ${peerCount} istemcinin mevcut .conf profillerini kalıcı olarak geçersiz kılar. Tüm eşlere yeni .conf dağıtmanız gerekir.`,
            `生成新服务器密钥会覆盖当前私钥，并使现有的 ${peerCount} 个客户端 .conf 配置永久失效。所有对等端都需要重新分发新配置。`,
          )
          : L(
            'Generating a new server keypair replaces the currently saved WireGuard server key.',
            'Yeni sunucu anahtar çifti üretmek mevcut kayıtlı WireGuard sunucu anahtarını değiştirecektir.',
            '生成新的服务器密钥对将替换当前已保存的 WireGuard 服务器密钥。',
          ),
      },
    );
    if (!ok) return;
  }
  try {
    const d = await api('/api/vpn/wg/keygen', {});
    const r = await act('/api/network/wireguard', {
      wireguard: { ...cur, enabled: true, role: 'server', privateKey: d.privateKey, address: g('wg_addr')?.value.trim() || '10.66.0.1/24', listenPort: +g('wg_port')?.value || 51820 },
      keepPrivateKey: false,
    }, L('Server key pair generated', 'Sunucu anahtar çifti üretildi', '服务器密钥对已生成'));
    if (r) S.wgRoleDraft = null;
  } catch (e) { toast(e.message, true); }
}
function isValidWgEndpoint(ep) {
  if (!ep || /[\s<>]/.test(ep)) return false;
  const v6 = ep.match(/^\[([0-9a-fA-F:]+)\]:(\d{1,5})$/);
  if (v6) {
    if (!v6[1].includes(':')) return false;
    const port = Number(v6[2]);
    return Number.isInteger(port) && port >= 1 && port <= 65535;
  }
  const host = ep.match(/^[A-Za-z0-9._-]+:(\d{1,5})$/);
  if (!host) return false;
  const port = Number(host[1]);
  return Number.isInteger(port) && port >= 1 && port <= 65535;
}
async function addWgPeer() {
  const srvPub = String(S.data?.network?.status?.wgPublicKey || '').trim();
  if (!srvPub) {
    toast(L('Generate and enable the WireGuard server key first.', 'Önce "Sunucu Anahtarı Üret" ile sunucu anahtarını oluşturun.', '请先点击“生成服务器密钥”创建并启用服务器密钥。'), true);
    return;
  }
  const name = (g('wg_pname')?.value || '').trim() || L('Client', 'İstemci', '客户端');
  const ip = (g('wg_pip')?.value || '').trim();
  if (!parseIpv4Cidr(ip)) {
    toast(L('Enter a valid client IPv4 CIDR (e.g. 10.66.0.2/32).', 'Geçerli bir istemci IPv4 CIDR girin (örn. 10.66.0.2/32).', '请输入有效的客户端 IPv4 CIDR（如 10.66.0.2/32）。'), true);
    return;
  }
  const ep = (g('wg_ep')?.value || '').trim();
  if (!isValidWgEndpoint(ep)) {
    toast(L('Enter a valid server endpoint (host:port, e.g. 203.0.113.10:51820) before generating .conf.', '.conf üretmeden önce geçerli bir sunucu uç noktası (IP:port, örn. 203.0.113.10:51820) girin.', '生成 .conf 前请输入有效的服务器地址（主机:端口，如 203.0.113.10:51820）。'), true);
    g('wg_ep')?.focus();
    return;
  }
  try {
    const d = await api('/api/vpn/wg/keygen', {});
    const cur = S.data?.network?.wireguard || {};
    const peers = [...(cur.peers || []), { name, publicKey: d.publicKey, allowedIps: [ip] }];
    const conf = `[Interface]\nPrivateKey = ${d.privateKey}\nAddress = ${ip}\nDNS = 1.1.1.1\n\n[Peer]\nPublicKey = ${srvPub}\nEndpoint = ${ep}\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25\n`;
    const r = await act('/api/network/wireguard', { wireguard: { ...cur, role: 'server', peers }, keepPrivateKey: true }, L('Peer added', 'Eş eklendi', '对等端已添加'));
    if (r) {
      S.wgOutConf = conf;
      S.wgOutPeerName = name;
      renderPage();
    }
  } catch (e) { toast(e.message, true); }
}
function downloadWgPeerConf() {
  if (!S.wgOutConf) return;
  const slug = String(S.wgOutPeerName || 'peer').toLowerCase().replace(/[^a-z0-9_-]+/g, '-').replace(/^-+|-+$/g, '') || 'peer';
  downloadBlobFile(`wg-${slug}.conf`, S.wgOutConf);
}
function removeWgPeer(i) {
  const cur = S.data?.network?.wireguard || {};
  const peers = cur.peers || [];
  const removed = peers[i];
  act(
    '/api/network/wireguard',
    { wireguard: { ...cur, peers: peers.filter((_, idx) => idx !== i) }, keepPrivateKey: true },
    L('Peer deleted', 'Eş silindi', '对等端已删除'),
    removed ? {
      actionLabel: L('Undo', 'Geri al', '撤销'),
      onAction: () => {
        const latest = S.data?.network?.wireguard || {};
        const next = [...(latest.peers || [])];
        if (!next.some(p => p.publicKey === removed.publicKey)) {
          next.splice(Math.min(i, next.length), 0, removed);
          act('/api/network/wireguard', { wireguard: { ...latest, peers: next }, keepPrivateKey: true }, L('Peer restored', 'Eş geri alındı', '对等端已恢复'));
        }
      },
    } : null,
  );
}
function saveOvpn() {
  const content = (g('ovpn_txt')?.value || '').trim();
  const curOv = S.data?.network?.openvpn || {};
  const stored = !!S.data?.network?.status?.openvpnProfileStored;
  if (!content && !stored) { toast(L('Paste .ovpn content', '.ovpn içeriğini yapıştırın', '粘贴 .ovpn 内容'), true); return; }
  const profileName = (g('ovpn_name')?.value || curOv.profileName || 'profile.ovpn').trim();
  const autoRouteHotspot = g('ovpn_auto') ? g('ovpn_auto').checked : (curOv.autoRouteHotspot !== false);
  const enabled = content ? !!S.data?.network?.status?.openvpnBinaryAvailable : !!curOv.enabled;
  act('/api/network/openvpn', { openvpn: { ...curOv, enabled, profileName, autoRouteHotspot }, content }, L('.ovpn profile saved', '.ovpn profili kaydedildi', '.ovpn 配置已保存'));
}
function toggleOvpn(enabled) {
  const curOv = S.data?.network?.openvpn || {};
  const autoRouteHotspot = g('ovpn_auto') ? g('ovpn_auto').checked : (curOv.autoRouteHotspot !== false);
  const profileName = (g('ovpn_name')?.value || curOv.profileName || 'profile.ovpn').trim();
  act('/api/network/openvpn', { openvpn: { ...curOv, enabled: !!enabled, profileName, autoRouteHotspot } }, enabled ? L('OpenVPN enabled', 'OpenVPN etkinleştirildi', 'OpenVPN 已启用') : L('OpenVPN disabled', 'OpenVPN kapatıldı', 'OpenVPN 已停用'));
}
async function deleteOvpnProfile() {
  const curOv = S.data?.network?.openvpn || {};
  const name = curOv.profileName || 'openvpn.ovpn';
  const ok = await confirmDialog(
    L(`Delete OpenVPN profile "${name}"?`, `"${name}" OpenVPN profili silinsin mi?`, `确定删除 OpenVPN 配置“${name}”吗？`),
    L('Delete Profile', 'Profili Sil', '删除配置'),
    {
      body: L(
        'If tunpr0 is currently active, the OpenVPN tunnel will be stopped and the stored .ovpn file will be removed from the device.',
        'tunpr0 tüneli aktifse durdurulacak ve kayıtlı .ovpn profili cihazdan kalıcı olarak silinecektir.',
        '如果 tunpr0 当前处于活动状态，OpenVPN 隧道将被停止，且已保存的 .ovpn 文件将从设备移除。',
      ),
    },
  );
  if (!ok) return;
  act('/api/network/openvpn', { delete: true }, L('OpenVPN profile deleted', 'OpenVPN profili silindi', 'OpenVPN 配置已删除'));
}
async function saveDhcp() {
  const cur = S.data?.network?.dhcp || {};
  const enabled = g('dh_en').checked;
  const mode = g('dh_mode').value;
  const customSubnet = g('dh_sub').value.trim();
  const poolStart = g('dh_ps').value.trim();
  const poolEnd = g('dh_pe').value.trim();
  const leaseSeconds = +g('dh_ls').value || 3600;
  const dnsServer = g('dh_dns').value.trim();

  if (dnsServer && !isValidIpv4Str(dnsServer)) {
    toast(L('Enter a valid DHCP DNS IPv4 address.', 'Geçerli bir DHCP DNS IPv4 adresi girin.', '请输入有效的 DHCP DNS IPv4 地址。'), true);
    return;
  }
  let parsedSub = null;
  if (customSubnet) {
    parsedSub = parseIpv4Cidr(customSubnet);
    if (!parsedSub || parsedSub.prefix < 16 || parsedSub.prefix > 30 || parsedSub.ipInt === parsedSub.netInt || parsedSub.ipInt === parsedSub.bcastInt) {
      toast(L('Custom subnet must be a valid host CIDR (/16–/30), e.g. 192.168.50.1/24.', 'Özel alt ağ geçerli bir yönlendirici IP/CIDR (/16–/30) olmalıdır, örn. 192.168.50.1/24.', '自定义子网必须是有效的网关主机 CIDR（/16–/30），如 192.168.50.1/24。'), true);
      return;
    }
  }
  if (poolStart || poolEnd) {
    const psInt = ipv4ToInt(poolStart);
    const peInt = ipv4ToInt(poolEnd);
    if (psInt === null || peInt === null) {
      toast(L('Enter valid IPv4 addresses for both pool start and pool end.', 'Havuz başlangıç ve bitişi için geçerli IPv4 adresleri girin.', '请为地址池起始和结束输入有效的 IPv4 地址。'), true);
      return;
    }
    if (psInt > peInt) {
      toast(L('DHCP pool start IP cannot be greater than pool end IP.', 'DHCP havuz başlangıç IP adresi bitiş IP adresinden büyük olamaz.', 'DHCP 地址池起始 IP 不能大于结束 IP。'), true);
      return;
    }
    if (parsedSub) {
      const inSub = x => ((x & parsedSub.maskInt) >>> 0) === parsedSub.netInt && x !== parsedSub.netInt && x !== parsedSub.bcastInt && x !== parsedSub.ipInt;
      if (!inSub(psInt) || !inSub(peInt)) {
        toast(L(`Pool range must fall inside ${customSubnet} and not use the gateway IP (${parsedSub.ip}).`, `Havuz aralığı ${customSubnet} alt ağı içinde olmalı ve ağ geçidi IP'sini (${parsedSub.ip}) kullanmamalıdır.`, `地址池范围必须位于 ${customSubnet} 内，且不能使用网关 IP（${parsedSub.ip}）。`), true);
        return;
      }
    }
  }
  const subChanged = customSubnet !== (cur.customSubnet || '').trim();
  const fullActivating = enabled && mode === 'full' && (subChanged || !cur.enabled || cur.mode !== 'full');
  let latestDhcp = S.data?.network?.dhcp;
  let latestReservations = latestDhcp ? (latestDhcp.reservations || []) : (cur.reservations || []);
  if (fullActivating && parsedSub) {
    let confirmedOutsideCount = null;
    while (true) {
      const outsideCount = countOutsideSubnetReservations(parsedSub, latestReservations);
      if (confirmedOutsideCount !== null && outsideCount === confirmedOutsideCount) break;
      const ok = await confirmFullDhcpActivation(customSubnet, parsedSub, latestReservations);
      if (!ok) return;
      confirmedOutsideCount = outsideCount;
      latestDhcp = S.data?.network?.dhcp;
      latestReservations = latestDhcp ? (latestDhcp.reservations || []) : (cur.reservations || []);
    }
  }
  act('/api/network/dhcp', {
    dhcp: {
      enabled, mode, customSubnet, poolStart, poolEnd,
      leaseSeconds, dnsServer, reservations: latestReservations,
    },
  }, L('DHCP saved', 'DHCP kaydedildi', 'DHCP 已保存'));
}
function countOutsideSubnetReservations(parsedSub, reservations) {
  if (!parsedSub) return 0;
  return (reservations || []).filter(r => {
    const rip = ipv4ToInt(r.ipv4);
    return rip !== null && (((rip & parsedSub.maskInt) >>> 0) !== parsedSub.netInt);
  }).length;
}
async function confirmFullDhcpActivation(customSubnet, parsedSub, reservations) {
  const wpPort = S.data?.webPanel?.port || 8080;
  const newUrl = parsedSub ? `${window.location.protocol}//${parsedSub.ip}:${wpPort}` : '';
  const outsideRes = countOutsideSubnetReservations(parsedSub, reservations);
  return confirmDialog(
    L('Apply custom DHCP subnet?', 'Özel DHCP alt ağı uygulansın mı?', '应用自定义 DHCP 子网吗？'),
    L('Apply DHCP Subnet', 'Alt Ağı Uygula', '应用子网'),
    {
      body: L(
        `Connected Wi-Fi devices will need to renew their IP lease (or toggle Wi-Fi) to move to ${customSubnet}.${newUrl ? `\n\nNew Web Panel address: ${newUrl}` : ''}${outsideRes > 0 ? `\n\nNote: ${outsideRes} existing reservation(s) are outside ${customSubnet}.` : ''}`,
        `Bağlı Wi-Fi cihazlarının ${customSubnet} alt ağına geçmek için IP yenilemesi (veya Wi-Fi kapat/aç) yapması gerekecektir.${newUrl ? `\n\nYeni Web Panel adresi: ${newUrl}` : ''}${outsideRes > 0 ? `\n\nNot: Mevcut ${outsideRes} sabit IP rezervasyonu bu alt ağın dışında kalıyor.` : ''}`,
        `已连接的 Wi-Fi 设备需要重新获取租约（或重连 Wi-Fi）以切换到 ${customSubnet}。${newUrl ? `\n\n新的 Web 面板地址：${newUrl}` : ''}${outsideRes > 0 ? `\n\n注意：现有 ${outsideRes} 条保留地址不在 ${customSubnet} 范围内。` : ''}`,
      ),
    },
  );
}
function editDhcpRes(i) {
  S.editDhcpIdx = i;
  S.editPfIdx = null;
  S.editSrIdx = null;
  renderPage();
  const el = g('dh_rmac');
  if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' });
}
function cancelEditDhcpRes() {
  S.editDhcpIdx = null;
  renderPage();
}
async function reserveDhcpLeaseQuick(elOrMac, rawIpv4, rawHost) {
  const fromEl = elOrMac && typeof elOrMac === 'object' && elOrMac.dataset;
  const mac = String((fromEl ? elOrMac.dataset.mac : elOrMac) || '').trim().toLowerCase();
  const ipv4 = String((fromEl ? elOrMac.dataset.ipv4 : rawIpv4) || '').trim();
  const hostname = String((fromEl ? elOrMac.dataset.host : rawHost) || '').trim();
  if (!mac || !ipv4) return;
  const buildList = base => [
    ...(base.reservations || []).filter(r => String(r.mac || '').toLowerCase() !== mac && r.ipv4 !== ipv4),
    { mac, ipv4, hostname },
  ];
  let confirmedSub = '';
  let cur;
  let list;
  while (true) {
    cur = S.data?.network?.dhcp || { enabled: false, mode: 'reservations', reservations: [] };
    list = buildList(cur);
    const curSub = String(cur.customSubnet || '').trim();
    if (!cur.enabled && cur.mode === 'full' && curSub && curSub !== confirmedSub) {
      const ok = await confirmFullDhcpActivation(curSub, parseIpv4Cidr(curSub), list);
      if (!ok) return;
      confirmedSub = curSub;
      continue;
    }
    break;
  }
  act('/api/network/dhcp', { dhcp: { ...cur, enabled: true, reservations: list } }, L('Static IP reserved', 'Sabit IP rezerve edildi', '静态 IP 已保留'));
}
function addDhcpRes() {
  const cur = S.data?.network?.dhcp || { enabled: false, mode: 'reservations', reservations: [] };
  const mac = (g('dh_rmac')?.value || '').trim().toLowerCase();
  const ipv4 = (g('dh_rip')?.value || '').trim();
  if (!mac || !ipv4) { toast(L('MAC and IPv4 are required', 'MAC ve IPv4 gerekli', '必须填写 MAC 和 IPv4'), true); return; }
  const entry = { mac, ipv4, hostname: (g('dh_rhost')?.value || '').trim() };
  const prevList = cur.reservations || [];
  const editing = S.editDhcpIdx !== null && prevList[S.editDhcpIdx];
  let list;
  if (editing) {
    list = prevList.map((r, idx) => idx === S.editDhcpIdx ? entry : r)
      .filter((r, idx) => idx === S.editDhcpIdx || (r.mac !== mac && r.ipv4 !== ipv4));
    S.editDhcpIdx = null;
  } else {
    list = [...prevList.filter(r => r.mac !== mac && r.ipv4 !== ipv4), entry];
  }
  act('/api/network/dhcp', { dhcp: { ...cur, reservations: list } }, editing ? L('Reservation updated', 'Rezervasyon güncellendi', '保留地址已更新') : L('Reservation added', 'Rezervasyon eklendi', '保留地址已添加'));
}
function removeDhcpRes(i) {
  if (S.editDhcpIdx === i) S.editDhcpIdx = null;
  else if (S.editDhcpIdx !== null && i < S.editDhcpIdx) S.editDhcpIdx--;
  const cur = S.data?.network?.dhcp || {};
  const list = cur.reservations || [];
  const removed = list[i];
  act(
    '/api/network/dhcp',
    { dhcp: { ...cur, reservations: list.filter((_, idx) => idx !== i) } },
    L('Reservation deleted', 'Rezervasyon silindi', '保留地址已删除'),
    removed ? {
      actionLabel: L('Undo', 'Geri al', '撤销'),
      onAction: () => {
        const latest = S.data?.network?.dhcp || {};
        const next = (latest.reservations || []).filter(r => r.mac !== removed.mac && r.ipv4 !== removed.ipv4);
        next.splice(Math.min(i, next.length), 0, removed);
        act('/api/network/dhcp', { dhcp: { ...latest, reservations: next } }, L('Reservation restored', 'Rezervasyon geri alındı', '保留地址已恢复'));
      },
    } : null,
  );
}
function editPortForward(i) {
  S.editPfIdx = i;
  S.editDhcpIdx = null;
  S.editSrIdx = null;
  renderPage();
  const el = g('pf_name');
  if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' });
}
function cancelEditPortForward() {
  S.editPfIdx = null;
  renderPage();
}
function addPortForward() {
  const ext = +g('pf_ext').value || 0;
  const targetMac = g('pf_mac').value;
  const targetIp = g('pf_ip').value.trim();
  if (!ext || (!targetMac && !targetIp)) { toast(L('External port and MAC/IP are required', 'Dış port ve MAC/IP gerekli', '必须填写外部端口和 MAC/IP'), true); return; }
  const curList = S.data?.network?.portForwards || [];
  const editing = S.editPfIdx !== null && curList[S.editPfIdx];
  const entry = {
    enabled: editing ? editing.enabled !== false : true,
    name: g('pf_name').value.trim(),
    protocol: g('pf_proto').value,
    externalPort: ext,
    targetMac,
    targetIp,
    targetPort: +g('pf_tgt').value || ext,
    sourceInterface: g('pf_src').value.trim(),
  };
  const list = editing
    ? curList.map((r, idx) => idx === S.editPfIdx ? entry : r)
    : [...curList, entry];
  S.editPfIdx = null;
  act('/api/network/port-forwards', { rules: list }, editing ? L('Rule updated', 'Kural güncellendi', '规则已更新') : L('Port forward added', 'Port yönlendirme eklendi', '端口转发已添加'));
}
function togglePortForward(i) {
  act('/api/network/port-forwards', { rules: (S.data?.network?.portForwards || []).map((r, idx) => idx === i ? { ...r, enabled: !r.enabled } : r) }, L('Rule updated', 'Kural güncellendi', '规则已更新'));
}
function removePortForward(i) {
  if (S.editPfIdx === i) S.editPfIdx = null;
  else if (S.editPfIdx !== null && i < S.editPfIdx) S.editPfIdx--;
  const list = S.data?.network?.portForwards || [];
  const removed = list[i];
  act(
    '/api/network/port-forwards',
    { rules: list.filter((_, idx) => idx !== i) },
    L('Rule deleted', 'Kural silindi', '规则已删除'),
    removed ? {
      actionLabel: L('Undo', 'Geri al', '撤销'),
      onAction: () => {
        const next = [...(S.data?.network?.portForwards || [])];
        next.splice(Math.min(i, next.length), 0, removed);
        act('/api/network/port-forwards', { rules: next }, L('Rule restored', 'Kural geri alındı', '规则已恢复'));
      },
    } : null,
  );
}
function editStaticRoute(i) {
  S.editSrIdx = i;
  S.editDhcpIdx = null;
  S.editPfIdx = null;
  renderPage();
  const el = g('sr_name');
  if (el) el.scrollIntoView({ behavior: 'smooth', block: 'center' });
}
function cancelEditStaticRoute() {
  S.editSrIdx = null;
  renderPage();
}
async function addStaticRoute() {
  const destination = g('sr_dest').value.trim();
  const gateway = g('sr_gw').value.trim();
  const iface = g('sr_if').value.trim();
  if (!destination || (!gateway && !iface)) { toast(L('CIDR and gateway/interface are required', 'CIDR ve ağ geçidi/arayüz gerekli', '必须填写 CIDR 和网关/接口'), true); return; }
  const isDefaultRoute = destination === '0.0.0.0/0' || destination === '::/0' || destination === '0.0.0.0' || /^0\.0\.0\.0\/[01]$/.test(destination);
  const dstCidr = parseIpv4Cidr(destination);
  const hsIpInt = ipv4ToInt(S.data?.hotspotIp || '');
  const overlapsLan = !!(dstCidr && hsIpInt !== null && (((hsIpInt & dstCidr.maskInt) >>> 0) === dstCidr.netInt));
  if (isDefaultRoute || overlapsLan) {
    const ok = await confirmDialog(
      isDefaultRoute
        ? L('Add a default static route?', 'Varsayılan (0.0.0.0/0) statik rota eklensin mi?', '添加默认静态路由吗？')
        : L('Add static route overlapping hotspot LAN?', 'Hotspot yerel ağıyla çakışan statik rota eklensin mi?', '添加与热点局域网重叠的静态路由吗？'),
      L('Add Route', 'Rotayı Ekle', '添加路由'),
      {
        body: isDefaultRoute
          ? L(
            `Routing ${destination} overrides the router's default internet path and can cut off WAN connectivity.`,
            `${destination} rotası yönlendiricinin varsayılan internet çıkışını ezer ve tüm WAN bağlantısını kesebilir.`,
            `添加 ${destination} 将覆盖路由器的默认互联网出口，可能导致所有外网连接中断。`,
          )
          : L(
            `${destination} overlaps the active hotspot LAN (${S.data?.hotspotIp}) and can disconnect this Web Panel session.`,
            `${destination} aktif hotspot yerel ağıyla (${S.data?.hotspotIp}) çakışıyor ve Web Panel bağlantınızı koparabilir.`,
            `${destination} 与当前热点局域网（${S.data?.hotspotIp}）重叠，可能导致 Web 面板连接断开。`,
          ),
      },
    );
    if (!ok) return;
  }
  const curList = S.data?.network?.staticRoutes || [];
  const editing = S.editSrIdx !== null && curList[S.editSrIdx];
  const entry = {
    enabled: editing ? editing.enabled !== false : true,
    name: g('sr_name').value.trim(),
    destination,
    gateway,
    interface: iface,
  };
  const list = editing
    ? curList.map((r, idx) => idx === S.editSrIdx ? entry : r)
    : [...curList, entry];
  S.editSrIdx = null;
  act('/api/network/static-routes', { rules: list }, editing ? L('Route updated', 'Rota güncellendi', '路由已更新') : L('Static route added', 'Statik rota eklendi', '静态路由已添加'));
}
function toggleStaticRoute(i) {
  act('/api/network/static-routes', { rules: (S.data?.network?.staticRoutes || []).map((r, idx) => idx === i ? { ...r, enabled: !r.enabled } : r) }, L('Route updated', 'Rota güncellendi', '路由已更新'));
}
function removeStaticRoute(i) {
  if (S.editSrIdx === i) S.editSrIdx = null;
  else if (S.editSrIdx !== null && i < S.editSrIdx) S.editSrIdx--;
  const list = S.data?.network?.staticRoutes || [];
  const removed = list[i];
  act(
    '/api/network/static-routes',
    { rules: list.filter((_, idx) => idx !== i) },
    L('Route deleted', 'Rota silindi', '路由已删除'),
    removed ? {
      actionLabel: L('Undo', 'Geri al', '撤销'),
      onAction: () => {
        const next = [...(S.data?.network?.staticRoutes || [])];
        next.splice(Math.min(i, next.length), 0, removed);
        act('/api/network/static-routes', { rules: next }, L('Route restored', 'Rota geri alındı', '路由已恢复'));
      },
    } : null,
  );
}

/* ==================== PAGE 6: QoS & GROUPS ==================== */
function renderQosPage(d) {
  const gp = d.globalPolicy || { enabled: false, quotaBytes: 0, usedBytes: 0, exhausted: false, period: 'monthly', action: 'block', downMbps: 0, upMbps: 0, throttleMbps: 1 };
  const isMb = gp.quotaBytes > 0 && gp.quotaBytes % 1073741824 !== 0;
  const gpAmt = gp.quotaBytes > 0 ? (isMb ? Math.round(gp.quotaBytes / 1048576) : Math.round(gp.quotaBytes / 1073741824)) : '';
  const gpUsed = Number(gp.usedBytes || 0);
  const gpLim = Number(gp.quotaBytes || 0);
  const gpPct = gpLim > 0 ? Math.min(100, Math.round((gpUsed / gpLim) * 100)) : 0;
  const net = d.network || {};
  const qos = net.qos || {};
  const ns = net.status || {};
  const speedStep = S.speedUnit === 'mbs' ? '0.1' : '1';
  const speedMax = S.speedUnit === 'mbs' ? '125' : '1000';

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Shared Speed Limit & Quota', 'Ortak Hız Sınırı &amp; Kota', '共享限速与配额')}</h2><div class="mut sm">${L('Combined cap shared by all hotspot devices', 'Tüm hotspot cihazlarının paylaştığı toplam tavan', '所有热点设备共享的合计上限')}</div></div>
      <div class="row">
        <div class="m3-connected-group">
          <button class="m3-cg-btn ${S.speedUnit === 'mbps' ? 'active' : ''}" aria-pressed="${S.speedUnit === 'mbps' ? 'true' : 'false'}" type="button" onclick="setSpeedUnit('mbps')">Mbit/s</button>
          <button class="m3-cg-btn ${S.speedUnit === 'mbs' ? 'active' : ''}" aria-pressed="${S.speedUnit === 'mbs' ? 'true' : 'false'}" type="button" onclick="setSpeedUnit('mbs')">MB/s</button>
        </div>
        <button class="m3-btn" type="button" onclick="saveGlobal()">${L('Save', 'Kaydet', '保存')}</button>
      </div>
    </div>
    <div class="grid-2">
      <div class="field"><label for="gp_dl">${L('Total Download', 'Toplam İndirme', '总下载')} (${speedLabel()})</label><input id="gp_dl" type="number" step="${speedStep}" min="0" max="${speedMax}" value="${fromMbps(gp.downMbps || 0)}"></div>
      <div class="field"><label for="gp_ul">${L('Total Upload', 'Toplam Yükleme', '总上传')} (${speedLabel()})</label><input id="gp_ul" type="number" step="${speedStep}" min="0" max="${speedMax}" value="${fromMbps(gp.upMbps || 0)}"></div>
    </div>
    ${m3CheckRow('gp_en', gp.enabled, `<span>${L('Enable shared total quota', 'Ortak toplam kota etkin', '启用共享总配额')}</span>`, `onchange="const b=g('gp_quota_body');if(b)b.style.display=this.checked?'flex':'none';"`)}
    ${(gpLim > 0 || gpUsed > 0) ? `
      <div class="col-sm">
        <div class="row between sm">
          <span class="tnum">${gpLim > 0 ? `${fmtB(gpUsed)} / ${fmtB(gpLim)} (${gpPct}%)` : `${L('Used', 'Kullanılan', '已用')}: ${fmtB(gpUsed)}`}</span>
          <div class="row" style="gap:8px;align-items:center">
            ${gp.exhausted ? `<span class="m3-pill err">${L('Quota exhausted', 'Kota doldu', '配额已用尽')}</span>` : ''}
            <button class="m3-btn text sm" type="button" onclick="resetGlobalQuota()">${L('Reset Counter', 'Sayacı Sıfırla', '重置计数')}</button>
          </div>
        </div>
        ${gpLim > 0 ? `<div class="m3-bar ${gp.exhausted ? 'over' : (gpPct >= 80 ? 'warn' : '')}${gpPct >= 99 ? ' complete' : ''}" role="progressbar" aria-valuenow="${Math.round(gpPct)}" aria-valuemin="0" aria-valuemax="100" aria-label="${esc(L('Shared quota usage', 'Ortak kota kullanımı', '共享配额用量'))}"><i style="width:${gpPct}%"></i></div>` : ''}
      </div>
    ` : ''}
    <div id="gp_quota_body" class="col-sm" style="display:${gp.enabled ? 'flex' : 'none'}">
      <div class="grid-4">
        <div class="field">
          <label for="gp_amt">${L('Amount', 'Kota miktarı', '配额额度')}</label>
          <input id="gp_amt" type="number" min="1" value="${gpAmt}" placeholder="50">
        </div>
        <div class="field">
          <label for="gp_unit">${L('Unit', 'Birim', '单位')}</label>
          <select id="gp_unit"><option value="GB" ${!isMb ? 'selected' : ''}>GB</option><option value="MB" ${isMb ? 'selected' : ''}>MB</option></select>
        </div>
        <div class="field">
          <label for="gp_per">${L('Period', 'Dönem', '周期')}</label>
          <select id="gp_per" onchange="g('gp_custom_dates').style.display=this.value==='custom'?'flex':'none'">
            <option value="daily" ${gp.period === 'daily' ? 'selected' : ''}>${L('Daily', 'Günlük', '每日')}</option>
            <option value="weekly" ${gp.period === 'weekly' ? 'selected' : ''}>${L('Weekly', 'Haftalık', '每周')}</option>
            <option value="monthly" ${gp.period === 'monthly' ? 'selected' : ''}>${L('Monthly', 'Aylık', '每月')}</option>
            <option value="custom" ${gp.period === 'custom' ? 'selected' : ''}>${L('Custom dates', 'Özel tarih', '自定义日期')}</option>
            <option value="total" ${gp.period === 'total' ? 'selected' : ''}>${L('Total', 'Toplam', '总计')}</option>
          </select>
        </div>
        <div class="field">
          <label for="gp_act">${L('On limit reached', 'Aşımda aksiyon', '超额动作')}</label>
          <select id="gp_act" onchange="g('gp_thr_wrap').style.display=this.value==='throttle'?'flex':'none'">
            <option value="block" ${gp.action === 'block' ? 'selected' : ''}>${L('Block internet', 'İnterneti kes', '禁止上网')}</option>
            <option value="throttle" ${gp.action === 'throttle' ? 'selected' : ''}>${L('Throttle speed', 'Hızı düşür', '限速')}</option>
            <option value="warn" ${gp.action === 'warn' ? 'selected' : ''}>${L('Warn only', 'Yalnızca uyar', '仅警告')}</option>
          </select>
        </div>
      </div>
      <div class="row" id="gp_custom_dates" style="display:${gp.period === 'custom' ? 'flex' : 'none'}">
        <div class="field grow">
          <label for="gp_start">${L('Start date', 'Başlangıç tarihi', '开始日期')}</label>
          <input id="gp_start" type="date" value="${esc(gp.startDate || new Date().toISOString().slice(0, 10))}">
        </div>
        <div class="field grow">
          <label for="gp_end">${L('End date', 'Bitiş tarihi', '结束日期')}</label>
          <input id="gp_end" type="date" value="${esc(gp.endDate || new Date().toISOString().slice(0, 10))}">
        </div>
      </div>
      <div class="row" id="gp_thr_wrap" style="display:${gp.action === 'throttle' ? 'flex' : 'none'};align-items:flex-end">
        <div class="field" style="max-width:220px">
          <label for="gp_thr">${L('Post-quota speed', 'Kota sonrası hız', '配额用尽后的速度')} (${speedLabel()})</label>
          <input id="gp_thr" type="number" step="${speedStep}" min="${S.speedUnit === 'mbs' ? '0.1' : '1'}" max="${speedMax}" value="${fromMbps(gp.throttleMbps || 1)}">
        </div>
      </div>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('QoS & Traffic Shaping', 'QoS &amp; Trafik Şekillendirme', 'QoS 与流量整形')}</h2><div class="mut sm">${L('DSCP prioritization, HTB/CAKE shaper ceiling (0 = unlimited), and fq_codel fair queuing', 'DSCP önceliklendirme, HTB/CAKE şekillendirici tavanı (0 = sınırsız) ve fq_codel adil kuyruklama', 'DSCP 优先级、HTB/CAKE 整形上限（0 = 不限速）和 fq_codel 公平队列')}</div></div>
      <div class="row">
        <span class="m3-pill ${ns.qosApplied ? 'ok' : ''}">QoS: ${ns.qosApplied ? L('Active', 'Aktif', '已启用') : L('Inactive', 'Pasif', '未启用')}</span>
        <span class="m3-pill pri">${esc((ns.shaperBackend || 'police').toUpperCase())}</span>
      </div>
    </div>
    ${m3CheckRow('qos_en', qos.enabled, `<span>${L('Enable QoS priority profile', 'QoS öncelik profilini etkinleştir', '启用 QoS 优先级配置')}</span>`, `onchange="const b=g('qos_body');if(b)b.style.display=this.checked?'flex':'none';"`)}
    <div id="qos_body" class="col-sm" style="display:${qos.enabled ? 'flex' : 'none'}">
      <div class="grid-2">
        <div class="field">
          <label for="qos_prof">${L('Priority profile', 'Öncelik profili', '优先级配置')}</label>
          <select id="qos_prof">
            <option value="balanced" ${!qos.profile || qos.profile === 'balanced' ? 'selected' : ''}>${L('Balanced', 'Dengeli', '均衡')}</option>
            <option value="gaming" ${qos.profile === 'gaming' ? 'selected' : ''}>${L('Gaming / Low Latency', 'Oyun / Düşük Gecikme', '游戏 / 低延迟')}</option>
            <option value="streaming" ${qos.profile === 'streaming' ? 'selected' : ''}>${L('Video / Streaming', 'Video / Yayın', '视频 / 流媒体')}</option>
            <option value="work" ${qos.profile === 'work' ? 'selected' : ''}>${L('Video Calls & Work', 'Görüntülü Görüşme &amp; İş', '视频通话与办公')}</option>
          </select>
        </div>
        <div class="field">
          <label for="qos_shaper">${L('Shaper engine', 'Şekillendirici motoru', '整形引擎')}</label>
          <select id="qos_shaper">
            <option value="auto" ${!qos.shaperMode || qos.shaperMode === 'auto' ? 'selected' : ''}>${L('Auto (HTB/CAKE)', 'Otomatik (HTB/CAKE)', '自动（HTB/CAKE）')}</option>
            <option value="htb" ${qos.shaperMode === 'htb' ? 'selected' : ''}>HTB</option>
            <option value="cake" ${qos.shaperMode === 'cake' ? 'selected' : ''}>CAKE</option>
            <option value="police" ${qos.shaperMode === 'police' ? 'selected' : ''}>${L('Classic (Police)', 'Klasik (Police)', '经典（Police）')}</option>
          </select>
        </div>
      </div>
      <div class="grid-3">
        <div class="field">
          <label for="qos_td">${L('Shaper ↓ ceiling', 'Şekillendirici ↓ tavanı', '整形 ↓ 上限')} (${speedLabel()})</label>
          <input id="qos_td" type="number" step="${speedStep}" min="0" max="${speedMax}" value="${fromMbps(qos.totalDownMbps || 0)}">
        </div>
        <div class="field">
          <label for="qos_tu">${L('Shaper ↑ ceiling', 'Şekillendirici ↑ tavanı', '整形 ↑ 上限')} (${speedLabel()})</label>
          <input id="qos_tu" type="number" step="${speedStep}" min="0" max="${speedMax}" value="${fromMbps(qos.totalUpMbps || 0)}">
        </div>
        <div class="field">
          <label for="qos_mp">${L('HTB min guarantee (%)', 'HTB min garanti (%)', 'HTB 最低保障（%）')}</label>
          <input id="qos_mp" type="number" min="10" max="100" value="${qos.minGuaranteePct || 40}">
        </div>
      </div>
      ${m3CheckRow('qos_fq', qos.fairQueue !== false, `<span>${L('fq_codel fair queuing (anti-bufferbloat)', 'fq_codel adil kuyruklama (anti-bufferbloat)', 'fq_codel 公平队列（防缓冲膨胀）')}</span>`)}
    </div>
    <div><button class="m3-btn tonal sm" type="button" onclick="saveQos()">${L('Save QoS', 'QoS Kaydet', '保存 QoS')}</button></div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div>
        <h2 class="m3-title-lg">${L('Device Groups', 'Cihaz Grupları', '设备分组')}</h2>
        <div class="mut sm">${L('Bulk speed limits, schedules, DNS, and priority profiles. Per-device settings take precedence.', 'Toplu hız sınırı, zaman planı, DNS ve öncelik profilleri. Bireysel cihaz ayarları önceliklidir.', '批量限速、日程、DNS 和优先级配置。单个设备设置优先。')}</div>
      </div>
      <div class="row" style="gap:10px;align-items:center">
        ${(net.groups || []).length ? `<span class="m3-pill pri tnum">${esc(L(`${(net.groups || []).length} groups · ${ns.groupMembersCount || (net.groups || []).reduce((acc, gr) => acc + (gr.members || []).length, 0)} assigned`, `${(net.groups || []).length} grup · ${ns.groupMembersCount || (net.groups || []).reduce((acc, gr) => acc + (gr.members || []).length, 0)} atanmış`, `${(net.groups || []).length} 个分组 · 已分配 ${ns.groupMembersCount || (net.groups || []).reduce((acc, gr) => acc + (gr.members || []).length, 0)}`))}</span>` : ''}
        <div class="m3-split-btn">
          <button class="m3-split-lead" type="button" onclick="openGroupSheet(null)">${ico('add', 'ico-sm')}<span>${L('New group', 'Yeni grup', '新建分组')}</span></button>
          <button class="m3-split-trail" type="button" aria-haspopup="menu" aria-expanded="false" aria-label="${esc(L('Quick templates', 'Hazır şablonlar', '快捷模板'))}" onclick="toggleGroupTemplatesMenu(this)" onkeydown="if(event.key==='ArrowDown'||event.key==='ArrowUp'){event.preventDefault();toggleGroupTemplatesMenu(this);}">${ico('expandMore', 'ico-sm')}</button>
        </div>
      </div>
    </div>
    ${(net.groups || []).length ? `<div class="m3-segmented-list">
      ${(net.groups || []).map(gr => {
        const mems = (gr.members || []).map(m => (m || '').toLowerCase()).filter(Boolean);
        const memLine = mems.length
          ? `${L(`${mems.length} devices`, `${mems.length} cihaz`, `${mems.length} 台设备`)} · ${mems.map(m => shortDeviceLabel(m, d)).join(', ')}`
          : L('0 devices', '0 cihaz', '0 台设备');
        const catSum = summarizeGroupCategories(gr.extraCategories, gr.disabledCategories);
        const summary = [
          (gr.downMbps || gr.upMbps) ? `↓${fromMbps(gr.downMbps || 0)}/↑${fromMbps(gr.upMbps || 0)} ${speedLabel()}` : '',
          gr.schedule?.enabled ? `${gr.schedule.startTime}–${gr.schedule.endTime} ${gr.schedule.mode === 'throttle' ? `${fromMbps(gr.schedule.throttleMbps || 1)} ${speedLabel()}` : L('block', 'engel', '阻断')}` : '',
          gr.dnsMode === 'custom' ? `DNS ${gr.dnsServer}` : (gr.dnsMode === 'bypass' ? L('DNS Bypass', 'DNS Muaf', 'DNS 直连') : ''),
          gr.bypassAdBlock ? L('AdBlock Off', 'AdBlock Muaf', '跳过 AdBlock') : '',
          gr.bypassSafeSearch ? L('SafeSearch Off', 'SafeSearch Muaf', '跳过安全搜索') : '',
          gr.forceSafeSearch ? 'SafeSearch' : '',
          catSum,
          gr.qosPriority && gr.qosPriority !== 'normal' ? `QoS ${gr.qosPriority === 'high' ? L('High', 'Yüksek', '高') : L('Low', 'Düşük', '低')}` : '',
        ].filter(Boolean).join(' · ') || L('Default profile', 'Varsayılan profil', '默认配置');
        return `<div class="m3-list-row-wrap">
          <button class="m3-list-row-main" type="button" onclick="openGroupSheet('${esc(gr.id)}')">
            <span class="m3-item-body">
              <span class="m3-item-overline tnum">${esc(memLine)}</span>
              <span class="m3-item-title">${esc(gr.name)}</span>
              <span class="m3-item-sub tnum">${esc(summary)}</span>
            </span>
            ${ico('chevronRight', 'ico-sm')}
          </button>
          <button class="m3-icon-btn danger" type="button" title="${esc(L(`Delete group ${gr.name}`, `${gr.name} grubunu sil`, `删除分组 ${gr.name}`))}" aria-label="${esc(L(`Delete group ${gr.name}`, `${gr.name} grubunu sil`, `删除分组 ${gr.name}`))}" onclick="removeGroup('${esc(gr.id)}')">${ico('trash', 'ico-sm')}</button>
        </div>`;
      }).join('')}
    </div>` : `<div class="mut sm">${L('No device groups yet. Create a group or pick a quick template from the menu.', 'Henüz cihaz grubu yok. Yeni grup oluşturabilir veya menüden hazır şablon seçebilirsin.', '暂无设备分组。可新建分组或从菜单选择快捷模板。')}</div>`}
  </section>`;
}

function dnsCategoryLabel(cat) {
  switch (String(cat || '').trim().toLowerCase()) {
    case 'ads': return L('Ads', 'Reklam', '广告');
    case 'malware': return L('Malware', 'Zararlı', '恶意软件');
    case 'adult': return L('Adult', 'Yetişkin', '成人');
    case 'social': return L('Social', 'Sosyal', '社交');
    case 'gambling': return L('Gambling', 'Bahis', '赌博');
    default: return String(cat || '').trim().toLowerCase();
  }
}
function summarizeGroupCategories(extra, disabled) {
  const ex = [...new Set((extra || []).map(c => String(c || '').trim().toLowerCase()).filter(Boolean))].sort();
  const exSet = new Set(ex);
  const dis = [...new Set((disabled || []).map(c => String(c || '').trim().toLowerCase()).filter(c => c && !exSet.has(c)))].sort();
  const parts = [...ex.map(c => `+${dnsCategoryLabel(c)}`), ...dis.map(c => `-${dnsCategoryLabel(c)}`)];
  if (!parts.length) return '';
  return parts.length <= 3 ? parts.join(', ') : `${parts.slice(0, 3).join(', ')} +${parts.length - 3}`;
}
function resolveDeviceName(c, leaseHost = '') {
  const mac = String(c?.mac || '').trim().toLowerCase();
  const addr = String(c?.address || '').trim().toLowerCase();
  const candidates = [c?.customName, c?.name, c?.displayName, leaseHost];
  for (const raw of candidates) {
    const s = String(raw || '').trim();
    if (!s) continue;
    const low = s.toLowerCase();
    if (mac && low === mac) continue;
    if (addr && low === addr) continue;
    if (isValidIpv4Str(s)) continue;
    return s;
  }
  return '';
}
function buildGroupDeviceOptions(d, extraMacs) {
  const leaseHostByMac = new Map();
  (d?.network?.status?.dhcpLeases || []).forEach(l => {
    const mac = String(l.mac || '').trim().toLowerCase();
    const host = String(l.hostname || '').trim();
    if (mac && host && host.toLowerCase() !== mac && !isValidIpv4Str(host) && !leaseHostByMac.has(mac)) {
      leaseHostByMac.set(mac, host);
    }
  });
  const byMac = new Map();
  (d?.clients || []).forEach(c => {
    const mac = String(c.mac || '').trim().toLowerCase();
    if (!mac || byMac.has(mac)) return;
    const resolved = resolveDeviceName(c, leaseHostByMac.get(mac) || '');
    const isUnnamed = !resolved;
    const online = c.presenceKnown !== false && !!c.isOnline;
    const presenceKnown = c.presenceKnown !== false;
    const isViewer = isViewerDevice(mac, online ? c.address : '');
    byMac.set(mac, {
      mac,
      realName: resolved,
      title: isUnnamed ? L('Unnamed device', 'Adsız cihaz', '未命名设备') : resolved,
      shortLabel: isUnnamed ? (mac.length >= 5 ? L(`Unnamed (${mac.slice(-5)})`, `Adsız (${mac.slice(-5)})`, `未命名 (${mac.slice(-5)})`) : mac) : resolved,
      isUnnamed,
      isOnline: online,
      presenceKnown,
      isViewer,
      groupId: c.groupId || '',
      groupName: c.groupName || '',
    });
  });
  (extraMacs || []).forEach(raw => {
    const mac = String(raw || '').trim().toLowerCase();
    if (!mac || byMac.has(mac)) return;
    const leaseName = leaseHostByMac.get(mac) || '';
    const isUnnamed = !leaseName;
    const isViewer = isViewerDevice(mac, '');
    byMac.set(mac, {
      mac,
      realName: leaseName,
      title: isUnnamed ? L('Unnamed device', 'Adsız cihaz', '未命名设备') : leaseName,
      shortLabel: isUnnamed ? (mac.length >= 5 ? L(`Unnamed (${mac.slice(-5)})`, `Adsız (${mac.slice(-5)})`, `未命名 (${mac.slice(-5)})`) : mac) : leaseName,
      isUnnamed,
      isOnline: false,
      presenceKnown: false,
      isViewer,
      groupId: '',
      groupName: '',
    });
  });
  return [...byMac.values()].sort((a, b) => {
    if (a.isOnline !== b.isOnline) return a.isOnline ? -1 : 1;
    if (a.isUnnamed !== b.isUnnamed) return a.isUnnamed ? 1 : -1;
    const t = a.title.toLowerCase().localeCompare(b.title.toLowerCase());
    if (t !== 0) return t;
    return a.mac.localeCompare(b.mac);
  });
}
function renderDeviceSelectOptions(d, opts = {}) {
  const selectedMac = String(opts.selectedMac || '').trim().toLowerCase();
  const extraMacs = opts.extraMacs || [];
  const exclude = new Set((opts.excludeMacs || []).map(m => String(m || '').trim().toLowerCase()));
  const selfSuffix = ` · ${L('This device', 'Bu cihaz', '本设备')}`;
  return buildGroupDeviceOptions(d, extraMacs)
    .filter(o => !exclude.has(o.mac) || (selectedMac && o.mac === selectedMac))
    .map(o => {
      const sel = selectedMac && o.mac === selectedMac ? ' selected' : '';
      const onlineAttr = o.presenceKnown ? (o.isOnline ? '1' : '0') : '';
      const titleLabel = o.isViewer ? `${o.title}${selfSuffix}` : o.title;
      return `<option value="${esc(o.mac)}" data-title="${esc(titleLabel)}" data-name="${esc(o.realName || '')}" data-sub="${esc(o.mac)}" data-online="${onlineAttr}"${sel}>${esc(titleLabel)} · ${esc(o.mac)}</option>`;
    }).join('');
}
function onPickDhcpDevice(sel) {
  const mac = String(sel?.value || '').trim().toLowerCase();
  const macEl = g('dh_rmac');
  if (macEl) macEl.value = mac;
  const hostEl = g('dh_rhost');
  const opt = sel?.options?.[sel.selectedIndex];
  const realName = opt?.dataset?.name || '';
  if (hostEl && !hostEl.value.trim() && realName) hostEl.value = realName;
}
function shortDeviceLabel(mac, d) {
  const m = String(mac || '').trim().toLowerCase();
  const c = (d?.clients || []).find(x => String(x.mac || '').trim().toLowerCase() === m);
  const resolved = resolveDeviceName(c);
  if (resolved) return resolved;
  return m.length >= 5 ? L(`Unnamed (${m.slice(-5)})`, `Adsız (${m.slice(-5)})`, `未命名 (${m.slice(-5)})`) : m;
}
function isValidIpv4Str(v) {
  const parts = String(v || '').trim().split('.');
  if (parts.length !== 4) return false;
  return parts.every(p => /^\d{1,3}$/.test(p) && +p >= 0 && +p <= 255);
}

let grpTplMenu = null; // { btn, el, items, index }
function closeGroupTemplatesMenu(returnFocus = false) {
  if (!grpTplMenu) return;
  const btn = grpTplMenu.btn;
  btn.setAttribute('aria-expanded', 'false');
  grpTplMenu.el.remove();
  grpTplMenu = null;
  if (returnFocus && btn.isConnected) btn.focus({ preventScroll: true });
}
function highlightGroupTemplateItem(i) {
  if (!grpTplMenu) return;
  const rows = grpTplMenu.el.children;
  rows[grpTplMenu.index]?.classList.remove('focus');
  grpTplMenu.index = i;
  const next = rows[i];
  if (next) {
    next.classList.add('focus');
    next.focus({ preventScroll: true });
  }
}
function openSplitActionMenu(btn, items, minWidth = 180) {
  if (grpTplMenu?.btn === btn) { closeGroupTemplatesMenu(true); return; }
  closeSelectMenu();
  closeGroupTemplatesMenu();
  const el = document.createElement('div');
  el.className = 'm3-menu';
  el.setAttribute('role', 'menu');
  items.forEach((it, idx) => {
    const row = document.createElement('div');
    row.className = it.sub ? 'm3-menu-item two-line' : 'm3-menu-item';
    row.setAttribute('role', 'menuitem');
    row.setAttribute('tabindex', '-1');
    row.innerHTML = it.sub
      ? `<span>${esc(it.title)}</span><span class="m3-menu-item-sub">${esc(it.sub)}</span>`
      : `<span>${esc(it.title)}</span>`;
    row.addEventListener('mouseenter', () => {
      if (grpTplMenu) {
        grpTplMenu.el.children[grpTplMenu.index]?.classList.remove('focus');
        grpTplMenu.index = idx;
        row.classList.add('focus');
      }
    });
    row.addEventListener('click', () => { closeGroupTemplatesMenu(); if (typeof it.onSelect === 'function') it.onSelect(); });
    el.appendChild(row);
  });
  document.body.appendChild(el);
  const r = btn.getBoundingClientRect();
  const wrap = btn.closest('.m3-split-btn')?.getBoundingClientRect() || r;
  const below = window.innerHeight - r.bottom - 12;
  const above = r.top - 12;
  const up = below < el.offsetHeight && above > below;
  el.style.minWidth = `${Math.max(minWidth, wrap.width)}px`;
  el.style.maxWidth = `${window.innerWidth - 16}px`;
  el.style.left = `${Math.max(8, Math.min(r.right - el.offsetWidth, window.innerWidth - el.offsetWidth - 8))}px`;
  if (up) el.style.bottom = `${window.innerHeight - wrap.top + 4}px`;
  else el.style.top = `${wrap.bottom + 4}px`;
  el.style.transformOrigin = up ? 'bottom right' : 'top right';
  btn.setAttribute('aria-expanded', 'true');
  grpTplMenu = { btn, el, items, index: 0 };
  highlightGroupTemplateItem(0);
}
function toggleGroupTemplatesMenu(btn) {
  openSplitActionMenu(btn, [
    { kind: 'cocuklar', title: L('Kids', 'Çocuklar', '儿童'), sub: `↓${fromMbps(5)}/↑${fromMbps(2)} ${speedLabel()} · 22:00–07:00 · SafeSearch`, onSelect: () => addGroupTemplate('cocuklar') },
    { kind: 'misafirler', title: L('Guests', 'Misafirler', '访客'), sub: L(`↓${fromMbps(10)}/↑${fromMbps(5)} ${speedLabel()} · Low QoS`, `↓${fromMbps(10)}/↑${fromMbps(5)} ${speedLabel()} · Düşük QoS`, `↓${fromMbps(10)}/↑${fromMbps(5)} ${speedLabel()} · 低 QoS`), onSelect: () => addGroupTemplate('misafirler') },
    { kind: 'is', title: L('Work', 'İş', '工作'), sub: L('Unlimited · AdBlock · High QoS', 'Limitsiz · AdBlock · Yüksek QoS', '不限速 · AdBlock · 高 QoS'), onSelect: () => addGroupTemplate('is') },
  ], 220);
}
function toggleClientKickMenu(btn, mac, addr, tcPref) {
  openSplitActionMenu(btn, [
    { title: L('1 min', '1 dk', '1 分钟'), onSelect: () => kickClient(mac, 60) },
    { title: L('5 min', '5 dk', '5 分钟'), onSelect: () => kickClient(mac, 300) },
    { title: L('15 min', '15 dk', '15 分钟'), onSelect: () => kickClient(mac, 900) },
    { title: L('30 min', '30 dk', '30 分钟'), onSelect: () => kickClient(mac, 1800) },
    { title: L('1 hr', '1 saat', '1 小时'), onSelect: () => kickClient(mac, 3600) },
    { title: L('Custom…', 'Özel…', '自定义…'), onSelect: () => openCustomDialog('l2', mac, addr, tcPref) },
  ], 160);
}
function toggleClientTimedBlockMenu(btn, mac, addr, tcPref) {
  const computeTomorrowStart = () => {
    const t = new Date();
    t.setDate(t.getDate() + 1);
    t.setHours(0, 0, 0, 0);
    return Math.floor(t.getTime() / 1000);
  };
  openSplitActionMenu(btn, [
    { title: L('15 min', '15 dk', '15 分钟'), onSelect: () => setTimedBlock(mac, addr, tcPref, Math.floor(Date.now() / 1000) + 900) },
    { title: L('30 min', '30 dk', '30 分钟'), onSelect: () => setTimedBlock(mac, addr, tcPref, Math.floor(Date.now() / 1000) + 1800) },
    { title: L('1 hr', '1 saat', '1 小时'), onSelect: () => setTimedBlock(mac, addr, tcPref, Math.floor(Date.now() / 1000) + 3600) },
    { title: L('2 hr', '2 saat', '2 小时'), onSelect: () => setTimedBlock(mac, addr, tcPref, Math.floor(Date.now() / 1000) + 7200) },
    { title: L('Until tomorrow', 'Yarına kadar', '直到明天'), onSelect: () => setTimedBlock(mac, addr, tcPref, computeTomorrowStart()) },
    { title: L('Custom…', 'Özel…', '自定义…'), onSelect: () => openCustomDialog('timed', mac, addr, tcPref) },
  ], 180);
}
document.addEventListener('mousedown', e => {
  if (grpTplMenu && !grpTplMenu.el.contains(e.target) && !grpTplMenu.btn.contains(e.target)) {
    closeGroupTemplatesMenu();
  }
}, true);
window.addEventListener('resize', closeGroupTemplatesMenu);
window.addEventListener('scroll', e => { if (grpTplMenu && !grpTplMenu.el.contains(e.target)) closeGroupTemplatesMenu(); }, true);

async function resetGlobalQuota() {
  const ok = await confirmDialog(
    L('Reset shared quota usage counter for the current period?', 'Mevcut dönem için ortak kota sayacı sıfırlansın mı?', '确定重置当前周期的共享配额用量计数吗？'),
    L('Reset Counter', 'Sayacı Sıfırla', '重置计数'),
    { tone: 'primary' },
  );
  if (!ok) return;
  act('/api/global', { op: 'reset' }, L('Shared quota counter reset', 'Ortak kota sayacı sıfırlandı', '共享配额计数已重置'));
}
function saveGlobal() {
  const enabled = g('gp_en').checked, period = g('gp_per').value, startDate = g('gp_start').value, endDate = g('gp_end').value;
  const amount = +g('gp_amt').value;
  if (enabled && (!amount || amount < 1)) { toast(L('Enter a quota amount.', 'Bir kota miktarı girin.', '请输入配额数量。'), true); return; }
  if (enabled && period === 'custom' && (!startDate || !endDate || startDate > endDate)) { toast(L('Check the date range', 'Tarih aralığını kontrol et', '请检查日期范围'), true); return; }
  act('/api/global', {
    enabled, amount: amount || 0, unit: g('gp_unit').value, period,
    action: g('gp_act').value, startDate, endDate,
    downMbps: toMbps(g('gp_dl').value, 0), upMbps: toMbps(g('gp_ul').value, 0), throttleMbps: toMbps(g('gp_thr').value, 1),
  }, L('Shared policy saved', 'Ortak politika kaydedildi', '共享策略已保存'));
}
function saveQos() {
  act('/api/network', {
    qos: {
      enabled: g('qos_en').checked, profile: g('qos_prof').value, shaperMode: g('qos_shaper').value,
      totalDownMbps: toMbps(g('qos_td').value, 0), totalUpMbps: toMbps(g('qos_tu').value, 0),
      minGuaranteePct: +g('qos_mp').value || 40, fairQueue: g('qos_fq').checked,
    },
  }, L('QoS settings saved', 'QoS ayarları kaydedildi', 'QoS 设置已保存'));
}
function addGroupTemplate(kind) {
  const list = [...(S.data?.network?.groups || [])];
  const tpls = {
    cocuklar: {
      id: 'cocuklar', name: L('Kids', 'Çocuklar', '儿童'), members: [],
      downMbps: 5, upMbps: 2,
      schedule: { enabled: true, mode: 'block', startTime: '22:00', endTime: '07:00', days: '1234567', throttleMbps: 1 },
      dnsMode: 'inherit', dnsServer: '',
      forceSafeSearch: true, extraCategories: ['ads', 'malware', 'adult', 'gambling'],
      qosPriority: 'low',
    },
    misafirler: {
      id: 'misafirler', name: L('Guests', 'Misafirler', '访客'), members: [],
      downMbps: 10, upMbps: 5,
      schedule: { enabled: false, mode: 'block', startTime: '22:00', endTime: '07:00', days: '1234567', throttleMbps: 1 },
      dnsMode: 'inherit', dnsServer: '',
      qosPriority: 'low',
    },
    is: {
      id: 'is', name: L('Work', 'İş', '工作'), members: [],
      downMbps: 0, upMbps: 0,
      schedule: { enabled: false, mode: 'block', startTime: '22:00', endTime: '07:00', days: '1234567', throttleMbps: 1 },
      dnsMode: 'inherit', dnsServer: '',
      extraCategories: ['ads', 'malware'],
      qosPriority: 'high',
    },
  };
  const tpl = tpls[kind];
  if (!tpl) return;
  if (list.some(x => x.id === tpl.id)) { openGroupSheet(tpl.id); return; }
  if (!S.sheetMac && !S.groupSheet && !S.dcpSheet) rememberModalTrigger();
  const draft = makeGroupDraft(tpl);
  S.sheetMac = null;
  S.dcpSheet = null;
  S.groupSheet = {
    editingId: null,
    templateId: tpl.id,
    initial: JSON.stringify(makeGroupDraft(null)),
    draft,
    search: '',
    attemptedSave: false,
    errorMsg: '',
  };
  renderGroupSheet();
}
function makeGroupDraft(gr) {
  return {
    name: gr?.name || '',
    downMbps: Number(gr?.downMbps || 0),
    upMbps: Number(gr?.upMbps || 0),
    dnsMode: gr?.dnsMode || 'inherit',
    dnsServer: gr?.dnsServer || '',
    qosPriority: gr?.qosPriority || 'normal',
    schedule: {
      enabled: !!gr?.schedule?.enabled,
      mode: gr?.schedule?.mode === 'throttle' ? 'throttle' : 'block',
      startTime: gr?.schedule?.startTime || '22:00',
      endTime: gr?.schedule?.endTime || '07:00',
      days: gr?.schedule?.days || '1234567',
      throttleMbps: Number(gr?.schedule?.throttleMbps || 1),
    },
    bypassAdBlock: !!gr?.bypassAdBlock,
    bypassSafeSearch: !!gr?.bypassSafeSearch,
    forceSafeSearch: !!gr?.forceSafeSearch,
    extraCategories: [...new Set((gr?.extraCategories || []).map(c => String(c || '').toLowerCase().trim()).filter(Boolean))].sort(),
    disabledCategories: [...new Set((gr?.disabledCategories || []).map(c => String(c || '').toLowerCase().trim()).filter(Boolean))].sort(),
    members: [...new Set((gr?.members || []).map(m => String(m || '').toLowerCase().trim()).filter(Boolean))].sort(),
  };
}
function openGroupSheet(id) {
  const gr = id ? (S.data?.network?.groups || []).find(x => x.id === id) : null;
  if (id && !gr) return;
  if (!S.sheetMac && !S.groupSheet && !S.dcpSheet) rememberModalTrigger();
  const draft = makeGroupDraft(gr);
  S.sheetMac = null;
  S.dcpSheet = null;
  S.groupSheet = {
    editingId: gr ? gr.id : null,
    templateId: null,
    initial: JSON.stringify(draft),
    draft,
    search: '',
    attemptedSave: false,
    errorMsg: '',
  };
  renderGroupSheet();
}
function editGroup(id) { openGroupSheet(id); }
function isGroupSheetDirty() {
  return !!(S.groupSheet && JSON.stringify(S.groupSheet.draft) !== S.groupSheet.initial);
}
async function requestCloseGroupSheet() {
  if (!S.groupSheet) return;
  if (isGroupSheetDirty()) {
    const ok = await confirmDialog(
      L('Discard unsaved changes to this group?', 'Bu gruptaki kaydedilmemiş değişikliklerden vazgeçilsin mi?', '要放弃对此分组的未保存更改吗？'),
      L('Discard', 'Vazgeç', '放弃'),
    );
    if (!ok) return;
  }
  S.groupSheet = null;
  const root = g('sheet-root');
  if (root) root.innerHTML = '';
  restoreModalTriggerFocus();
}
function renderGroupDevicePickerItems() {
  const gs = S.groupSheet;
  if (!gs || !S.data) return '';
  const opts = buildGroupDeviceOptions(S.data, gs.draft.members);
  const q = (gs.search || '').trim().toLowerCase();
  const filtered = q
    ? opts.filter(o => o.title.toLowerCase().includes(q) || o.mac.includes(q))
    : opts;
  if (!filtered.length) return `<div class="mut sm" style="padding:14px 4px">${L('No matching devices.', 'Eşleşen cihaz yok.', '没有匹配的设备。')}</div>`;
  const sel = new Set(gs.draft.members);
  return filtered.map(o => {
    const checked = sel.has(o.mac);
    const otherGrp = o.groupId && o.groupId !== gs.editingId ? o.groupName : '';
    return `<button class="m3-list-item picker-item ${checked ? 'selected' : ''}" type="button" role="checkbox" aria-checked="${checked}" onclick="toggleGroupMember('${esc(o.mac)}')">
      <span class="picker-check" aria-hidden="true">${checked ? '✓' : ''}</span>
      <span class="m3-item-body">
        <span class="row" style="gap:6px;min-width:0;flex-wrap:nowrap"><span class="m3-item-title">${esc(o.title)}</span>${o.isViewer ? `<span class="m3-pill pri">${L('This device', 'Bu cihaz', '本设备')}</span>` : ''}</span>
        <span class="m3-item-sub mono tnum">${esc(o.mac)}</span>
      </span>
      <span class="m3-item-trail" style="gap:6px">
        ${otherGrp ? `<span class="m3-pill">${esc(otherGrp.slice(0, 12))}</span>` : ''}
        ${o.presenceKnown ? `<span class="picker-status ${o.isOnline ? 'online' : ''}">${o.isOnline ? L('Online', 'Bağlı', '在线') : L('Offline', 'Çevrimdışı', '离线')}</span>` : ''}
      </span>
    </button>`;
  }).join('');
}
function onGroupDeviceSearch(v) {
  if (!S.groupSheet) return;
  S.groupSheet.search = v;
  const listEl = g('grp_dev_list');
  if (listEl) listEl.innerHTML = renderGroupDevicePickerItems();
}
function clearGroupErrBanner() {
  const gs = S.groupSheet;
  if (gs) gs.errorMsg = '';
  const el = g('grp_err_banner');
  if (el) el.remove();
}
function updateGroupMemberPickerDom() {
  const gs = S.groupSheet;
  if (!gs || !S.data) return;
  const listEl = g('grp_dev_list');
  if (listEl) {
    const prevListScroll = listEl.scrollTop;
    listEl.innerHTML = renderGroupDevicePickerItems();
    listEl.scrollTop = prevListScroll;
  }
  const opts = buildGroupDeviceOptions(S.data, gs.draft.members);
  const countEl = g('grp_mem_count');
  if (countEl) countEl.textContent = `${gs.draft.members.length}/${opts.length}`;
  const allBtn = g('grp_mem_all_btn');
  if (allBtn) {
    const allSelected = opts.length > 0 && opts.every(o => gs.draft.members.includes(o.mac));
    allBtn.textContent = allSelected ? L('Clear', 'Temizle', '清除') : L('Select all', 'Tümü', '全选');
  }
  clearGroupErrBanner();
}
function toggleGroupMember(mac) {
  const gs = S.groupSheet;
  if (!gs) return;
  const m = String(mac || '').trim().toLowerCase();
  const s = new Set(gs.draft.members);
  if (s.has(m)) s.delete(m); else s.add(m);
  gs.draft.members = [...s].sort();
  updateGroupMemberPickerDom();
}
function toggleAllGroupMembers() {
  const gs = S.groupSheet;
  if (!gs || !S.data) return;
  const all = buildGroupDeviceOptions(S.data, gs.draft.members).map(o => o.mac);
  const sel = new Set(gs.draft.members);
  const allSelected = all.length > 0 && all.every(m => sel.has(m));
  gs.draft.members = allSelected ? [] : [...all].sort();
  updateGroupMemberPickerDom();
}
function setGroupDraftField(key, value, rerender = false) {
  if (!S.groupSheet) return;
  S.groupSheet.draft[key] = value;
  clearGroupErrBanner();
  if (rerender) renderGroupSheet(true);
}
function setGroupQosPriority(val) {
  if (!S.groupSheet) return;
  S.groupSheet.draft.qosPriority = val;
  clearGroupErrBanner();
  const grp = g('grp_qos_group');
  if (grp) {
    grp.querySelectorAll('.m3-cg-btn').forEach(btn => {
      const on = btn.dataset.val === val;
      btn.classList.toggle('active', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
  }
}
function setGroupScheduleField(key, value, rerender = false) {
  if (!S.groupSheet) return;
  S.groupSheet.draft.schedule[key] = value;
  clearGroupErrBanner();
  if (rerender) renderGroupSheet(true);
}
function toggleGroupScheduleDay(day) {
  if (!S.groupSheet) return;
  const cur = new Set(String(S.groupSheet.draft.schedule.days || '').split('').filter(Boolean));
  if (cur.has(day)) cur.delete(day); else cur.add(day);
  const next = [...cur].sort().join('');
  S.groupSheet.draft.schedule.days = next;
  const daysErr = g('grp_days_err');
  if (daysErr) daysErr.hidden = !S.groupSheet.attemptedSave || !!next;
  clearGroupErrBanner();
}
function setGroupDnsMode(mode) {
  if (!S.groupSheet) return;
  S.groupSheet.draft.dnsMode = mode;
  if (mode !== 'inherit') S.groupSheet.draft.forceSafeSearch = false;
  clearGroupErrBanner();
  renderGroupSheet(true);
}
function setGroupSafeSearchMode(mode) {
  if (!S.groupSheet) return;
  S.groupSheet.draft.forceSafeSearch = mode === 'force';
  S.groupSheet.draft.bypassSafeSearch = mode === 'bypass';
  clearGroupErrBanner();
  const grp = g('grp_ss_group');
  if (grp) {
    grp.querySelectorAll('.m3-cg-btn').forEach(btn => {
      const on = btn.dataset.val === mode;
      btn.classList.toggle('active', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
  }
}
function updateGroupCategoryRowDom(cat) {
  const gs = S.groupSheet;
  if (!gs) return;
  const dr = gs.draft;
  const mode = dr.extraCategories.includes(cat) ? 'extra' : (dr.disabledCategories.includes(cat) ? 'disabled' : 'default');
  const row = document.querySelector(`.cat-override-row[data-cat="${cat}"]`);
  if (row) {
    row.querySelectorAll('.m3-cg-btn').forEach(btn => {
      const on = btn.dataset.val === mode;
      btn.classList.toggle('active', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
  }
  const resetBtn = g('grp_cat_reset_btn');
  if (resetBtn) {
    const hasStd = DNS_POLICY_CATEGORIES.some(c => dr.extraCategories.includes(c) || dr.disabledCategories.includes(c));
    resetBtn.hidden = !hasStd;
  }
}
function setGroupCatOverride(cat, mode) {
  if (!S.groupSheet) return;
  const ex = new Set(S.groupSheet.draft.extraCategories);
  const dis = new Set(S.groupSheet.draft.disabledCategories);
  ex.delete(cat); dis.delete(cat);
  if (mode === 'extra') ex.add(cat);
  else if (mode === 'disabled') dis.add(cat);
  S.groupSheet.draft.extraCategories = [...ex].sort();
  S.groupSheet.draft.disabledCategories = [...dis].sort();
  updateGroupCategoryRowDom(cat);
}
function resetGroupStdCategories() {
  if (!S.groupSheet) return;
  const std = new Set(DNS_POLICY_CATEGORIES);
  S.groupSheet.draft.extraCategories = S.groupSheet.draft.extraCategories.filter(c => !std.has(c));
  S.groupSheet.draft.disabledCategories = S.groupSheet.draft.disabledCategories.filter(c => !std.has(c));
  DNS_POLICY_CATEGORIES.forEach(updateGroupCategoryRowDom);
}
function renderGroupSheet(preserveScroll = false) {
  const root = g('sheet-root');
  if (!root) return;
  const gs = S.groupSheet;
  if (!gs || !S.data) { root.innerHTML = ''; return; }
  const prevBody = preserveScroll ? g('grp-sheet-body') : null;
  const prevScroll = prevBody ? prevBody.scrollTop : 0;
  const prevListEl = preserveScroll ? g('grp_dev_list') : null;
  const prevListScroll = prevListEl ? prevListEl.scrollTop : 0;
  const dr = gs.draft;
  const sc = dr.schedule;
  const opts = buildGroupDeviceOptions(S.data, dr.members);
  const allSelected = opts.length > 0 && opts.every(o => dr.members.includes(o.mac));
  const dayLabels = [['1', L('Mon', 'Pzt', '周一')], ['2', L('Tue', 'Sal', '周二')], ['3', L('Wed', 'Çar', '周三')], ['4', L('Thu', 'Per', '周四')], ['5', L('Fri', 'Cum', '周五')], ['6', L('Sat', 'Cmt', '周六')], ['7', L('Sun', 'Paz', '周日')]];
  const ssMode = dr.forceSafeSearch ? 'force' : (dr.bypassSafeSearch ? 'bypass' : 'default');
  const hasStdOverride = DNS_POLICY_CATEGORIES.some(c => dr.extraCategories.includes(c) || dr.disabledCategories.includes(c));
  const nameErr = gs.attemptedSave && !dr.name.trim();
  const dnsErr = dr.dnsMode === 'custom' && !isValidIpv4Str(dr.dnsServer) && (gs.attemptedSave || !!dr.dnsServer.trim());
  const timeValid = /^\d{2}:\d{2}$/.test(sc.startTime) && /^\d{2}:\d{2}$/.test(sc.endTime);
  const timeSame = sc.startTime === sc.endTime;
  const schedDaysErr = gs.attemptedSave && sc.enabled && !sc.days;
  const schedTimeErr = gs.attemptedSave && sc.enabled && (!timeValid || timeSame);
  const titleText = gs.editingId ? L('Edit device group', 'Grubu düzenle', '编辑设备分组') : L('New device group', 'Yeni cihaz grubu', '新建设备分组');

  const bodyHtml = `
        ${gs.errorMsg ? `<div id="grp_err_banner" class="sheet-section blocked"><div class="sm">${esc(gs.errorMsg)}</div></div>` : ''}
        <div class="sheet-section">
          <div class="m3-title-md">${L('General & QoS', 'Genel ve QoS', '常规与 QoS')}</div>
          <div class="field">
            <label for="grp_name">${L('Group name', 'Grup adı', '分组名称')}</label>
            <input id="grp_name" type="text" maxlength="32" class="${nameErr ? 'is-error' : ''}" value="${esc(dr.name)}" placeholder="${esc(L('e.g. Kids', 'örn. Çocuklar', '例如：儿童'))}" oninput="setGroupDraftField('name', this.value, false)">
            ${nameErr ? `<span class="field-err">${L('Group name is required.', 'Grup adı gerekli.', '必须填写分组名称。')}</span>` : ''}
          </div>
          <div class="col-sm">
            <span class="m3-label">${L('QoS priority', 'QoS önceliği', 'QoS 优先级')}</span>
            <div id="grp_qos_group" class="m3-connected-group full">
              <button class="m3-cg-btn ${dr.qosPriority === 'low' ? 'active' : ''}" aria-pressed="${dr.qosPriority === 'low' ? 'true' : 'false'}" data-val="low" type="button" onclick="setGroupQosPriority('low')">${L('Low', 'Düşük', '低')}</button>
              <button class="m3-cg-btn ${dr.qosPriority === 'normal' ? 'active' : ''}" aria-pressed="${dr.qosPriority === 'normal' ? 'true' : 'false'}" data-val="normal" type="button" onclick="setGroupQosPriority('normal')">${L('Normal', 'Normal', '普通')}</button>
              <button class="m3-cg-btn ${dr.qosPriority === 'high' ? 'active' : ''}" aria-pressed="${dr.qosPriority === 'high' ? 'true' : 'false'}" data-val="high" type="button" onclick="setGroupQosPriority('high')">${L('High', 'Yüksek', '高')}</button>
            </div>
          </div>
        </div>

        <div class="sheet-section">
          <div class="row between" style="align-items:center">
            <div class="row" style="gap:8px;align-items:center">
              <span class="m3-title-md">${L('Member devices', 'Üye cihazlar', '成员设备')}</span>
              <span id="grp_mem_count" class="m3-pill pri tnum">${dr.members.length}/${opts.length}</span>
            </div>
            ${opts.length ? `<button id="grp_mem_all_btn" class="m3-btn text sm" type="button" onclick="toggleAllGroupMembers()">${allSelected ? L('Clear', 'Temizle', '清除') : L('Select all', 'Tümü', '全选')}</button>` : ''}
          </div>
          ${opts.length >= 4 ? `<div class="search-box">${ico('search')}<input id="grp_dev_search" type="text" aria-label="${esc(L('Search device or MAC', 'Cihaz veya MAC ara', '搜索设备或 MAC'))}" value="${esc(gs.search)}" placeholder="${esc(L('Search device or MAC…', 'Cihaz veya MAC ara…', '搜索设备或 MAC…'))}" oninput="onGroupDeviceSearch(this.value)"></div>` : ''}
          ${opts.length ? `<div id="grp_dev_list" class="m3-segmented-list picker-list">${renderGroupDevicePickerItems()}</div>` : `<div class="mut sm">${L('No devices discovered yet.', 'Henüz cihaz bulunamadı.', '尚未发现设备。')}</div>`}
        </div>

        <div class="sheet-section">
          <div class="m3-title-md">${L('Speed & Schedule', 'Hız ve Zaman Planı', '限速与日程')}</div>
          <div class="grid-2">
            <div class="field">
              <label for="grp_down">${L('Download', 'İndirme', '下载')} (${speedLabel()})</label>
              <input id="grp_down" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="0" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${esc(fromMbps(dr.downMbps || 0))}" oninput="setGroupDraftField('downMbps', toMbps(this.value, 0), false)">
            </div>
            <div class="field">
              <label for="grp_up">${L('Upload', 'Yükleme', '上传')} (${speedLabel()})</label>
              <input id="grp_up" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="0" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${esc(fromMbps(dr.upMbps || 0))}" oninput="setGroupDraftField('upMbps', toMbps(this.value, 0), false)">
            </div>
          </div>
          <div class="mut sm">${L('Enter 0 for unlimited speed.', 'Limitsiz hız için 0 gir.', '输入 0 表示不限速。')}</div>
          <div class="divider"></div>
          ${m3CheckRow('grp_sc_en', sc.enabled, `<span>${L('Enable schedule', 'Zaman planını etkinleştir', '启用日程')}</span>`, `onchange="setGroupScheduleField('enabled', this.checked, true)"`)}
          ${sc.enabled ? `
            <div class="m3-connected-group full">
              <button class="m3-cg-btn ${sc.mode === 'block' ? 'active' : ''}" aria-pressed="${sc.mode === 'block' ? 'true' : 'false'}" type="button" onclick="setGroupScheduleField('mode','block',true)">${L('Block', 'Engelle', '阻断')}</button>
              <button class="m3-cg-btn ${sc.mode === 'throttle' ? 'active' : ''}" aria-pressed="${sc.mode === 'throttle' ? 'true' : 'false'}" type="button" onclick="setGroupScheduleField('mode','throttle',true)">${L('Throttle', 'Hızı düşür', '限速')}</button>
            </div>
            <div class="grid-2">
              <div class="field">
                <label for="grp_sc_s">${L('Start', 'Başlangıç', '开始')}</label>
                <input id="grp_sc_s" type="time" class="${schedTimeErr ? 'is-error' : ''}" value="${esc(sc.startTime)}" oninput="setGroupScheduleField('startTime', this.value, false)">
              </div>
              <div class="field">
                <label for="grp_sc_e">${L('End', 'Bitiş', '结束')}</label>
                <input id="grp_sc_e" type="time" class="${schedTimeErr ? 'is-error' : ''}" value="${esc(sc.endTime)}" oninput="setGroupScheduleField('endTime', this.value, false)">
              </div>
            </div>
            ${schedTimeErr ? `<span class="field-err">${timeSame ? L('Start and end times must differ.', 'Başlangıç ve bitiş saatleri farklı olmalı.', '开始时间与结束时间不能相同。') : L('Enter valid HH:MM times.', 'Geçerli SS:DD saatleri gir.', '请输入有效的 HH:MM 时间。')}</span>` : ''}
            ${sc.mode === 'throttle' ? `<div class="field"><label for="grp_sc_thr">${L('Throttle limit', 'Hız sınırı', '限速上限')} (${speedLabel()})</label><input id="grp_sc_thr" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="${S.speedUnit === 'mbs' ? '0.1' : '1'}" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${esc(fromMbps(sc.throttleMbps || 1))}" oninput="setGroupScheduleField('throttleMbps', toMbps(this.value, 1), false)"></div>` : ''}
            <div class="col-sm">
              <span class="m3-label">${L('Active days', 'Aktif günler', '生效星期')}</span>
              <div class="row" style="gap:8px;flex-wrap:wrap">${dayLabels.map(([v, lbl]) => `<label class="check-chip"><input type="checkbox" ${sc.days.includes(v) ? 'checked' : ''} onchange="toggleGroupScheduleDay('${v}')">${lbl}</label>`).join('')}</div>
              <span id="grp_days_err" class="field-err"${schedDaysErr ? '' : ' hidden'}>${L('Select at least one day.', 'En az bir gün seç.', '请至少选择一天。')}</span>
            </div>
          ` : ''}
        </div>

        <div class="sheet-section">
          <div class="m3-title-md">${L('DNS & Filtering', 'DNS ve Filtreleme', 'DNS 与过滤')}</div>
          <div class="m3-connected-group full">
            <button class="m3-cg-btn ${dr.dnsMode === 'inherit' ? 'active' : ''}" aria-pressed="${dr.dnsMode === 'inherit' ? 'true' : 'false'}" type="button" onclick="setGroupDnsMode('inherit')">${L('Global', 'Genel', '全局')}</button>
            <button class="m3-cg-btn ${dr.dnsMode === 'custom' ? 'active' : ''}" aria-pressed="${dr.dnsMode === 'custom' ? 'true' : 'false'}" type="button" onclick="setGroupDnsMode('custom')">${L('Custom', 'Özel', '自定义')}</button>
            <button class="m3-cg-btn ${dr.dnsMode === 'bypass' ? 'active' : ''}" aria-pressed="${dr.dnsMode === 'bypass' ? 'true' : 'false'}" type="button" onclick="setGroupDnsMode('bypass')">${L('Bypass', 'Muaf', '直连')}</button>
          </div>
          ${dr.dnsMode === 'custom' ? `
            <div class="field">
              <label for="grp_dns_s">${L('DNS server (IPv4)', 'DNS sunucusu (IPv4)', 'DNS 服务器 (IPv4)')}</label>
              <input id="grp_dns_s" type="text" class="${dnsErr ? 'is-error' : ''}" value="${esc(dr.dnsServer)}" placeholder="1.1.1.3" oninput="setGroupDraftField('dnsServer', this.value, false)">
              ${dnsErr ? `<span class="field-err">${L('Enter a valid IPv4 address.', 'Geçerli bir IPv4 adresi gir.', '请输入有效的 IPv4 地址。')}</span>` : ''}
            </div>
          ` : ''}
          ${dr.dnsMode === 'inherit' ? `
            <div class="divider"></div>
            ${m3CheckRow('grp_byp_ab', dr.bypassAdBlock, `<span>${L('Bypass AdBlock', 'AdBlock Muaf', '跳过 AdBlock')}</span>`, `onchange="setGroupDraftField('bypassAdBlock', this.checked, false)"`)}
            <div class="col-sm">
              <span class="m3-label">SafeSearch</span>
              <div id="grp_ss_group" class="m3-connected-group full">
                <button class="m3-cg-btn ${ssMode === 'default' ? 'active' : ''}" aria-pressed="${ssMode === 'default' ? 'true' : 'false'}" data-val="default" type="button" onclick="setGroupSafeSearchMode('default')">${L('Default', 'Varsayılan', '默认')}</button>
                <button class="m3-cg-btn ${ssMode === 'force' ? 'active' : ''}" aria-pressed="${ssMode === 'force' ? 'true' : 'false'}" data-val="force" type="button" onclick="setGroupSafeSearchMode('force')">${L('Force', 'Zorla', '强制')}</button>
                <button class="m3-cg-btn ${ssMode === 'bypass' ? 'active' : ''}" aria-pressed="${ssMode === 'bypass' ? 'true' : 'false'}" data-val="bypass" type="button" onclick="setGroupSafeSearchMode('bypass')">${L('Bypass', 'Muaf', '跳过')}</button>
              </div>
            </div>
            <div class="row between" style="align-items:center">
              <span class="m3-label">${L('Category overrides', 'Kategori kuralları', '类别规则')}</span>
              <button id="grp_cat_reset_btn" class="m3-btn text sm" type="button"${hasStdOverride ? '' : ' hidden'} onclick="resetGroupStdCategories()">${L('Reset', 'Sıfırla', '重置')}</button>
            </div>
            <div class="cat-override-list">
              ${DNS_POLICY_CATEGORIES.map(cat => {
                const mode = dr.extraCategories.includes(cat) ? 'extra' : (dr.disabledCategories.includes(cat) ? 'disabled' : 'default');
                return `<div class="cat-override-row" data-cat="${cat}">
                  <span class="cat-override-title">${esc(dnsCategoryLabel(cat))}</span>
                  <div class="m3-connected-group">
                    <button class="m3-cg-btn ${mode === 'default' ? 'active' : ''}" aria-pressed="${mode === 'default' ? 'true' : 'false'}" data-val="default" type="button" onclick="setGroupCatOverride('${cat}','default')">${L('Default', 'Genel', '默认')}</button>
                    <button class="m3-cg-btn ${mode === 'extra' ? 'active' : ''}" aria-pressed="${mode === 'extra' ? 'true' : 'false'}" data-val="extra" type="button" onclick="setGroupCatOverride('${cat}','extra')">${L('Block', 'Engelle', '拦截')}</button>
                    <button class="m3-cg-btn ${mode === 'disabled' ? 'active' : ''}" aria-pressed="${mode === 'disabled' ? 'true' : 'false'}" data-val="disabled" type="button" onclick="setGroupCatOverride('${cat}','disabled')">${L('Allow', 'İzin ver', '放行')}</button>
                  </div>
                </div>`;
              }).join('')}
            </div>
          ` : `<div class="sheet-notice">${L('Local AdBlock and SafeSearch apply only in Global DNS mode.', 'Yerel AdBlock ve SafeSearch yalnızca Genel DNS modunda geçerlidir.', '本地 AdBlock 和安全搜索仅在全局 DNS 模式下生效。')}</div>`}
        </div>`;

  const sheetEl = root.querySelector('.m3-side-sheet[data-kind="group"]');
  if (!sheetEl) {
    root.innerHTML = `<div class="sheet-scrim" onclick="if(event.target===this)requestCloseGroupSheet()">
      <aside class="m3-side-sheet" data-kind="group" role="dialog" aria-modal="true" aria-label="${esc(titleText)}">
        <div class="sheet-header">
          <div style="min-width:0;flex:1">
            <h2 id="grp-sheet-title" class="m3-title-lg">${titleText}</h2>
            <div class="mut sm">${L('Per-device rules always take precedence over group settings.', 'Bireysel cihaz kuralları her zaman grup ayarlarından önceliklidir.', '单个设备规则始终优先于分组设置。')}</div>
          </div>
          <button class="m3-icon-btn" type="button" onclick="requestCloseGroupSheet()" title="${esc(L('Close', 'Kapat', '关闭'))}" aria-label="${esc(L('Close', 'Kapat', '关闭'))}">${ico('close')}</button>
        </div>
        <div id="grp-sheet-body" class="sheet-body">${bodyHtml}</div>
        <div class="sheet-footer">
          <button class="m3-btn text" type="button" onclick="requestCloseGroupSheet()">${L('Cancel', 'İptal', '取消')}</button>
          <button class="m3-btn" type="button" onclick="saveGroupSheet()">${L('Save', 'Kaydet', '保存')}</button>
        </div>
      </aside>
    </div>`;
    focusFirstInModal(root.querySelector('.m3-side-sheet[data-kind="group"]'));
  } else {
    sheetEl.setAttribute('aria-label', titleText);
    const titleEl = g('grp-sheet-title');
    if (titleEl) titleEl.textContent = titleText;
    const bodyEl = g('grp-sheet-body');
    if (bodyEl) {
      bodyEl.innerHTML = bodyHtml;
      if (preserveScroll) bodyEl.scrollTop = prevScroll;
    }
    if (preserveScroll && prevListScroll > 0) {
      const nextListEl = g('grp_dev_list');
      if (nextListEl) nextListEl.scrollTop = prevListScroll;
    }
  }
}
async function saveGroupSheet() {
  const gs = S.groupSheet;
  if (!gs) return;
  gs.attemptedSave = true;
  gs.errorMsg = '';
  const dr = gs.draft;
  const name = String(dr.name || '').trim();
  const downMbps = Math.max(0, Math.min(1000, Number(dr.downMbps) || 0));
  const upMbps = Math.max(0, Math.min(1000, Number(dr.upMbps) || 0));
  const dnsMode = dr.dnsMode || 'inherit';
  const dnsServer = dnsMode === 'custom' ? String(dr.dnsServer || '').trim() : '';
  const sc = dr.schedule;
  const throttleMbps = Math.max(1, Math.min(1000, Number(sc.throttleMbps) || 1));

  if (!name) { renderGroupSheet(true); return; }
  if (dnsMode === 'custom' && !isValidIpv4Str(dnsServer)) { renderGroupSheet(true); return; }
  if (sc.enabled) {
    const timeValid = /^\d{2}:\d{2}$/.test(sc.startTime) && /^\d{2}:\d{2}$/.test(sc.endTime);
    if (!timeValid || sc.startTime === sc.endTime || !sc.days) { renderGroupSheet(true); return; }
  }

  const members = [...new Set((dr.members || []).map(m => String(m || '').toLowerCase().trim()).filter(Boolean))];
  const forceSafeSearch = dnsMode === 'inherit' && !!dr.forceSafeSearch;
  const bypassSafeSearch = !forceSafeSearch && !!dr.bypassSafeSearch;

  if (forceSafeSearch) {
    const clientRules = S.data?.network?.dns?.clients || [];
    const conflict = clientRules.find(r => r.mode && r.mode !== 'inherit' && members.includes((r.mac || '').toLowerCase()));
    if (conflict) {
      const msg = L(`Force SafeSearch requires members to inherit DNS (${conflict.mac} uses ${conflict.mode}).`, `SafeSearch Zorla için üyelerin DNS modu Genel olmalıdır (${conflict.mac}: ${conflict.mode}).`, `强制安全搜索要求成员继承 DNS（${conflict.mac} 使用 ${conflict.mode}）。`);
      gs.errorMsg = msg; toast(msg, true); renderGroupSheet(true); return;
    }
    const clientPolicies = S.data?.network?.dns?.filter?.clientPolicies || [];
    const bpConflict = clientPolicies.find(cp => cp.bypassSafeSearch && members.includes((cp.mac || '').toLowerCase()));
    if (bpConflict) {
      const msg = L(`Force SafeSearch conflicts with Bypass SafeSearch on ${bpConflict.mac}.`, `SafeSearch Zorla, ${bpConflict.mac} üzerindeki SafeSearch Muaf kuralıyla çakışıyor.`, `强制安全搜索与 ${bpConflict.mac} 上的跳过安全搜索冲突。`);
      gs.errorMsg = msg; toast(msg, true); renderGroupSheet(true); return;
    }
  }
  if (dnsMode !== 'inherit') {
    const clientPolicies = S.data?.network?.dns?.filter?.clientPolicies || [];
    const devForce = clientPolicies.find(cp => cp.forceSafeSearch && members.includes((cp.mac || '').toLowerCase()));
    if (devForce) {
      const msg = L(`Device ${devForce.mac} enforces SafeSearch and requires Global DNS mode.`, `${devForce.mac} cihazı SafeSearch zorunlu kıldığı için grup DNS modu Genel olmalıdır.`, `设备 ${devForce.mac} 强制启用安全搜索，要求分组使用全局 DNS 模式。`);
      gs.errorMsg = msg; toast(msg, true); renderGroupSheet(true); return;
    }
  }

  const id = gs.editingId || gs.templateId || name.toLowerCase().replace(/ç/g, 'c').replace(/ğ/g, 'g').replace(/ı/g, 'i').replace(/ö/g, 'o').replace(/ş/g, 's').replace(/ü/g, 'u').replace(/[^a-z0-9_-]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 32) || `grup-${Date.now() % 10000}`;
  const extraCategories = [...new Set(dr.extraCategories)].sort();
  const extraSet = new Set(extraCategories);
  const disabledCategories = [...new Set(dr.disabledCategories)].filter(c => !extraSet.has(c)).sort();
  const list = [...(S.data?.network?.groups || [])]
    .map(gr => ({ ...gr, members: (gr.members || []).filter(m => !members.includes(String(m || '').toLowerCase())) }))
    .filter(gr => gr.id !== id);
  list.push({
    id, name, members, downMbps, upMbps,
    schedule: {
      enabled: !!sc.enabled,
      mode: sc.mode === 'throttle' ? 'throttle' : 'block',
      startTime: sc.startTime || '22:00',
      endTime: sc.endTime || '07:00',
      days: sc.days || '1234567',
      throttleMbps,
    },
    dnsMode, dnsServer, qosPriority: dr.qosPriority || 'normal',
    bypassAdBlock: !!dr.bypassAdBlock,
    bypassSafeSearch,
    forceSafeSearch,
    extraCategories,
    disabledCategories,
  });
  const ok = await act('/api/network/groups', { groups: list }, L(`${name} group saved`, `${name} grubu kaydedildi`, `分组 ${name} 已保存`));
  if (ok) {
    S.groupSheet = null;
    const root = g('sheet-root');
    if (root) root.innerHTML = '';
    renderPage();
    restoreModalTriggerFocus();
  }
}
async function removeGroup(id) {
  const gr = (S.data?.network?.groups || []).find(x => x.id === id);
  const name = gr?.name || id;
  const confirmed = await confirmDialog(
    L(`Delete group "${name}"?`, `"${name}" grubu silinsin mi?`, `确定删除分组“${name}”吗？`),
    L('Delete', 'Sil', '删除'),
  );
  if (!confirmed) return;
  if (S.groupSheet?.editingId === id) {
    S.groupSheet = null;
    const root = g('sheet-root');
    if (root) root.innerHTML = '';
  }
  act('/api/network/groups', { groups: (S.data?.network?.groups || []).filter(x => x.id !== id) }, L('Group deleted', 'Grup silindi', '分组已删除'));
}

/* ==================== PAGE 7: CONNECTIONS & TOOLS ==================== */
function getFilteredConntrackEntries() {
  if (!S.ctData || !S.ctData.ok) return { all: [], shown: [] };
  const q = (S.ctQuery || '').trim().toLowerCase();
  const filtered = (S.ctData.entries || [])
    .filter(e =>
      (S.ctProto === 'all' || e.protocol === S.ctProto) &&
      (!q || e.dstIp.includes(q) || e.srcIp.includes(q) || String(e.dstPort).includes(q) || (e.service || '').toLowerCase().includes(q) || (e.clientName || '').toLowerCase().includes(q)),
    )
    .sort((a, b) => ((Number(b.txBytes) || 0) + (Number(b.rxBytes) || 0)) - ((Number(a.txBytes) || 0) + (Number(a.rxBytes) || 0)));
  return { all: filtered, shown: filtered.slice(0, 60) };
}
function formatConntrackSubMeta() {
  if (!S.ctData?.ok) return L('Live session table with one-click termination', 'Anlık oturum tablosu ve tek tıkla kesme', '可一键终止的实时会话表');
  const total = S.ctData.totalCount || 0;
  const { all, shown } = getFilteredConntrackEntries();
  if (all.length > shown.length) {
    return L(
      `Showing top ${shown.length} of ${all.length} matching flows by traffic (${total} active IPv4 sessions)`,
      `Trafiğe göre eşleşen ${all.length} akıştan ilk ${shown.length} gösteriliyor (${total} aktif IPv4 oturumu)`,
      `按流量显示 ${all.length} 条匹配流中的前 ${shown.length} 条（共 ${total} 个活动 IPv4 会话）`,
    );
  }
  if (all.length !== total && ((S.ctQuery || '').trim() || S.ctProto !== 'all')) {
    return L(`${all.length} of ${total} active IPv4 sessions`, `${total} aktif IPv4 oturumundan ${all.length} tanesi`, `${total} 个活动 IPv4 会话中的 ${all.length} 个`);
  }
  return L(`${total} active IPv4 sessions`, `${total} aktif IPv4 oturumu`, `${total} 个活动 IPv4 会话`);
}
function renderConntrackRows() {
  if (!S.ctData) return `<tr><td colspan="5" class="mut">${L('Loading connections…', 'Bağlantılar yükleniyor…', '正在加载连接…')}</td></tr>`;
  if (!S.ctData.ok) return `<tr><td colspan="5" class="err-text">${esc(S.ctData.error || L('Failed to read', 'Okunamadı', '读取失败'))}</td></tr>`;
  const { shown: list } = getFilteredConntrackEntries();
  if (!list.length) return `<tr><td colspan="5" class="mut">${L(`No flows match your filter (total ${S.ctData.totalCount || 0}).`, `Filtreye uyan akış yok (toplam ${S.ctData.totalCount || 0}).`, `没有符合筛选条件的流（共 ${S.ctData.totalCount || 0} 条）。`)}</td></tr>`;
  return list.map(e => `<tr>
    <td class="mono">${esc(e.dstIp)}:${e.dstPort}${e.service ? ` <span class="m3-pill pri">${esc(e.service)}</span>` : ''}</td>
    <td class="sm">${esc(e.clientName || e.srcIp)}<div class="mut tnum">${esc(e.srcIp)}:${e.srcPort}</div></td>
    <td class="sm">${esc(String(e.protocol || '').toUpperCase())} ${esc(e.state || '')}</td>
    <td class="tnum sm">${(e.txBytes + e.rxBytes) > 0 ? `↓ ${fmtB(e.rxBytes)} ↑ ${fmtB(e.txBytes)}` : `TTL ${e.ttlSeconds}s`}</td>
    <td style="text-align:right"><button class="m3-btn danger sm" type="button" onclick="killConntrack('${esc(e.protocol)}','${esc(e.srcIp)}',${e.srcPort},'${esc(e.dstIp)}',${e.dstPort},'')">${L('Kill', 'Kes', '终止')}</button></td>
  </tr>`).join('');
}
function onConntrackSearch(v) {
  S.ctQuery = v;
  syncConntrackDom();
}
function setConntrackProto(proto) {
  S.ctProto = proto;
  const grp = g('ct_proto_group');
  if (grp) {
    grp.querySelectorAll('.m3-filter-chip').forEach(btn => {
      const on = btn.dataset.proto === proto;
      btn.classList.toggle('active', on);
      btn.setAttribute('aria-pressed', on ? 'true' : 'false');
    });
  }
  syncConntrackDom();
}
function captureTtlDraft() {
  const ttl = S.data?.ttl;
  if (!ttl) return;
  const prev = S.ttlDraft || {};
  const draft = {
    ipv4Enabled: g('g_v4_en') ? g('g_v4_en').checked : (prev.ipv4Enabled ?? !!ttl.ipv4Enabled),
    ipv4Ttl: g('g_v4_val') ? g('g_v4_val').value : (prev.ipv4Ttl ?? String(ttl.ipv4Ttl || 65)),
    ipv6Enabled: g('g_v6_en') ? g('g_v6_en').checked : (prev.ipv6Enabled ?? !!ttl.ipv6Enabled),
    ipv6HopLimit: g('g_v6_val') ? g('g_v6_val').value : (prev.ipv6HopLimit ?? String(ttl.ipv6HopLimit || 65)),
  };
  const dirty = draft.ipv4Enabled !== !!ttl.ipv4Enabled ||
    String(draft.ipv4Ttl || '').trim() !== String(ttl.ipv4Ttl || 65) ||
    draft.ipv6Enabled !== !!ttl.ipv6Enabled ||
    String(draft.ipv6HopLimit || '').trim() !== String(ttl.ipv6HopLimit || 65);
  S.ttlDraft = dirty ? draft : null;
}
function onTtlFormEdit() {
  captureTtlDraft();
  const caps = S.data?.ttl?.capabilities;
  const v4In = g('g_v4_val'), v4En = g('g_v4_en');
  if (v4In && v4En) v4In.disabled = !caps?.ipv4Supported || !v4En.checked;
  const v6In = g('g_v6_val'), v6En = g('g_v6_en');
  if (v6In && v6En) v6In.disabled = !caps?.ipv6Supported || !v6En.checked;
  const dirty = !!S.ttlDraft;
  const pill = g('ttl_dirty_pill');
  if (pill) pill.hidden = !dirty;
  const btn = g('ttl_discard_btn');
  if (btn) btn.hidden = !dirty;
}
function discardTtlDraft() {
  S.ttlDraft = null;
  renderPage();
}
async function applyGlobalTtl() {
  const v4 = +g('g_v4_val').value;
  const v6 = +g('g_v6_val').value;
  if ((g('g_v4_en').checked && (!v4 || v4 < 1 || v4 > 255)) || (g('g_v6_en').checked && (!v6 || v6 < 1 || v6 > 255))) {
    toast(L('TTL / Hop-Limit must be between 1 and 255.', 'TTL / Atlama sınırı 1 ile 255 arasında olmalıdır.', 'TTL / 跳数限制必须在 1 到 255 之间。'), true);
    return;
  }
  const r = await act('/api/ttl/global', {
    ipv4Enabled: g('g_v4_en').checked,
    ipv4Ttl: v4 || 65,
    ipv6Enabled: g('g_v6_en').checked,
    ipv6HopLimit: v6 || 65,
  }, L('TTL updated', 'TTL güncellendi', 'TTL 已更新'));
  if (r) { S.ttlDraft = null; renderPage(); }
}
function renderToolsPage(d) {
  const ttl = d.ttl;
  const td = S.ttlDraft || {};
  const v4En = td.ipv4Enabled ?? !!ttl?.ipv4Enabled;
  const v4Val = td.ipv4Ttl ?? (ttl?.ipv4Ttl ?? 65);
  const v6En = td.ipv6Enabled ?? !!ttl?.ipv6Enabled;
  const v6Val = td.ipv6HopLimit ?? (ttl?.ipv6HopLimit ?? 65);
  const ttlDirty = !!S.ttlDraft;
  const ctRows = renderConntrackRows();

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Live Connections (Conntrack)', 'Canlı Bağlantılar (Conntrack)', '实时连接（连接跟踪）')}</h2><div id="ct_sub_meta" class="mut sm tnum">${esc(formatConntrackSubMeta())}</div></div>
      <div class="row" style="gap:14px">
        <label class="m3-switch-row compact">
          <span class="sm">${L('Auto-refresh (3s)', 'Oto-yenile (3 sn)', '自动刷新（3 秒）')}</span>
          <input type="checkbox" ${S.ctAuto ? 'checked' : ''} onchange="toggleCtAuto(this.checked)">
          <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
        </label>
        <button id="ct_refresh_btn" class="m3-btn tonal sm" type="button" onclick="loadConntrack()" ${S.ctBusy ? 'disabled' : ''}>${ico('refresh', 'ico-sm')} ${L('Refresh', 'Yenile', '刷新')}</button>
      </div>
    </div>
    <div class="row">
      <div class="search-box grow">
        ${ico('search')}
        <input id="ct_search" type="text" aria-label="${esc(L('Search connections', 'Bağlantı ara', '搜索连接'))}" value="${esc(S.ctQuery)}" placeholder="${esc(L('Search IP, port, service, or device…', 'IP, port, servis veya cihaz ara…', '搜索 IP、端口、服务或设备…'))}" oninput="onConntrackSearch(this.value)">
      </div>
      <div id="ct_proto_group" class="m3-filter-chips">
        <button class="m3-filter-chip ${S.ctProto === 'all' ? 'active' : ''}" aria-pressed="${S.ctProto === 'all' ? 'true' : 'false'}" data-proto="all" type="button" onclick="setConntrackProto('all')">${L('All', 'Tümü', '全部')}</button>
        <button class="m3-filter-chip ${S.ctProto === 'tcp' ? 'active' : ''}" aria-pressed="${S.ctProto === 'tcp' ? 'true' : 'false'}" data-proto="tcp" type="button" onclick="setConntrackProto('tcp')">TCP</button>
        <button class="m3-filter-chip ${S.ctProto === 'udp' ? 'active' : ''}" aria-pressed="${S.ctProto === 'udp' ? 'true' : 'false'}" data-proto="udp" type="button" onclick="setConntrackProto('udp')">UDP</button>
      </div>
      <select id="ct_dev_sel" aria-label="${esc(L('Filter by device', 'Cihaza göre filtrele', '按设备筛选'))}" style="min-width:220px;width:auto;max-width:100%" onchange="loadConntrack(this.value)">
        <option value="" ${!S.ctMac ? 'selected' : ''}>${L('All devices', 'Tüm cihazlar', '所有设备')}</option>
        ${renderDeviceSelectOptions(d, { selectedMac: S.ctMac, extraMacs: S.ctMac ? [S.ctMac] : [] })}
      </select>
    </div>
    <div class="table-wrap"><table class="m3-table"><thead><tr><th>${L('Destination', 'Hedef', '目标地址')}</th><th>${L('Client', 'İstemci', '客户端')}</th><th>${L('Protocol', 'Protokol', '协议')}</th><th>${L('Traffic', 'Trafik', '流量')}</th><th></th></tr></thead><tbody id="ct_tbody">${ctRows}</tbody></table></div>
  </section>

  <section class="m3-card">
    <h2 class="m3-title-lg">${L('Network Diagnostics', 'Ağ Tanılama Araçları', '网络诊断')}</h2>
    <div class="row" style="align-items:flex-end">
      <div class="field grow">
        <label for="tl_host">${L('Target domain or IP', 'Hedef alan adı veya IP', '目标域名或 IP')}</label>
        <input id="tl_host" type="text" value="${esc(S.toolHost)}" placeholder="1.1.1.1 / example.com" oninput="S.toolHost=this.value">
      </div>
      <div class="row" style="gap:8px">
        <button class="m3-btn tonal" type="button" onclick="runNetTool('ping')" ${S.toolBusy ? 'disabled' : ''}>${S.toolBusy && S.toolActiveKind === 'ping' ? '<span class="btn-spinner" aria-hidden="true"></span>' : ''}Ping</button>
        <button class="m3-btn tonal" type="button" onclick="runNetTool('traceroute')" ${S.toolBusy ? 'disabled' : ''}>${S.toolBusy && S.toolActiveKind === 'traceroute' ? '<span class="btn-spinner" aria-hidden="true"></span>' : ''}${L('Traceroute', 'Traceroute', '路由追踪')}</button>
        <button class="m3-btn tonal" type="button" onclick="runNetTool('dns')" ${S.toolBusy ? 'disabled' : ''}>${S.toolBusy && S.toolActiveKind === 'dns' ? '<span class="btn-spinner" aria-hidden="true"></span>' : ''}DNS</button>
      </div>
    </div>
    <div class="row" style="align-items:flex-end">
      <div class="field" style="min-width:220px">
        <label for="tl_dev">${L('Fill MAC from device', 'Cihazdan MAC doldur', '从设备填充 MAC')}</label>
        <select id="tl_dev" onchange="const v=this.value;if(v){S.toolMac=v;if(g('tl_mac'))g('tl_mac').value=v;}">
          <option value="">${L('Pick device…', 'Cihaz seç…', '选择设备…')}</option>
          ${renderDeviceSelectOptions(d, { selectedMac: S.toolMac, extraMacs: S.toolMac ? [S.toolMac] : [] })}
        </select>
      </div>
      <div class="field grow">
        <label for="tl_mac">${L('Wake-on-LAN MAC', 'Wake-on-LAN MAC', '网络唤醒 MAC')}</label>
        <input id="tl_mac" type="text" value="${esc(S.toolMac)}" placeholder="aa:bb:cc:dd:ee:ff" oninput="S.toolMac=this.value">
      </div>
      <button class="m3-btn tonal sm" type="button" onclick="sendWol('')">${L('Wake (WoL)', 'Uyandır (WoL)', '唤醒（WoL）')}</button>
    </div>
    ${S.toolRes ? `<div class="tool-output-box"><div class="row between" style="align-items:center"><strong>${esc(S.toolRes.title)}</strong><div class="row" style="gap:8px;align-items:center"><span class="mut sm tnum">${S.toolRes.durationMs || 0} ms</span>${S.toolRes.output ? `<button class="m3-btn text sm" type="button" onclick="copyText(S.toolRes.output,L('Output copied','Çıktı kopyalandı','输出已复制'))">${ico('copy', 'ico-sm')} ${L('Copy', 'Kopyala', '复制')}</button>` : ''}</div></div><div class="sm ${S.toolRes.ok ? 'ok-text' : 'err-text'}">${esc(S.toolRes.message || '')}</div>${S.toolRes.output ? `<pre class="term">${esc(S.toolRes.output)}</pre>` : ''}</div>` : ''}
  </section>

  ${ttl && ttl.capabilities ? `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Global TTL & Hop-Limit', 'Genel TTL &amp; Hop-Limit', '全局 TTL 与跳数限制')}</h2><div class="mut sm">${esc(ttl.capabilities.ipv4Backend)} · ${L('Off by default', 'Varsayılan kapalı', '默认关闭')}</div></div>
      <div class="row">
        <span id="ttl_dirty_pill" class="m3-pill warn"${ttlDirty ? '' : ' hidden'}>${L('Unsaved', 'Kaydedilmedi', '未保存')}</span>
        <button id="ttl_discard_btn" class="m3-btn text sm" type="button"${ttlDirty ? '' : ' hidden'} onclick="discardTtlDraft()">${L('Discard', 'Vazgeç', '放弃')}</button>
        <button class="m3-btn tonal sm" type="button" onclick="applyGlobalTtl()">${L('Apply', 'Uygula', '应用')}</button>
      </div>
    </div>
    <div class="ttl-split-grid">
      <div class="ttl-col">
        ${m3CheckRow('g_v4_en', v4En, `<strong>IPv4 TTL</strong>`, `${ttl.capabilities.ipv4Supported ? '' : 'disabled'} onchange="onTtlFormEdit()"`)}
        <div class="mut sm">${esc(ttl.capabilities.ipv4Reason)}</div>
        <div class="field">
          <label for="g_v4_val">${L('IPv4 TTL (1–255)', 'IPv4 TTL (1–255)', 'IPv4 TTL（1–255）')}</label>
          <input id="g_v4_val" type="number" min="1" max="255" value="${esc(v4Val)}" ${(!ttl.capabilities.ipv4Supported || !v4En) ? 'disabled' : ''} oninput="onTtlFormEdit()">
        </div>
      </div>
      <div class="ttl-col">
        ${m3CheckRow('g_v6_en', v6En, `<strong>${L('IPv6 Hop-Limit', 'IPv6 Atlama Sınırı', 'IPv6 跳数限制')}</strong>`, `${ttl.capabilities.ipv6Supported ? '' : 'disabled'} onchange="onTtlFormEdit()"`)}
        <div class="mut sm">${esc(ttl.capabilities.ipv6Reason)}</div>
        <div class="field">
          <label for="g_v6_val">${L('IPv6 Hop-Limit (1–255)', 'IPv6 Atlama Sınırı (1–255)', 'IPv6 跳数限制（1–255）')}</label>
          <input id="g_v6_val" type="number" min="1" max="255" value="${esc(v6Val)}" ${(!ttl.capabilities.ipv6Supported || !v6En) ? 'disabled' : ''} oninput="onTtlFormEdit()">
        </div>
      </div>
    </div>
  </section>` : ''}`;
}

function syncConntrackDom() {
  const tbody = g('ct_tbody');
  if (!tbody) {
    if (S.page === 'tools') renderPage();
    return;
  }
  tbody.innerHTML = renderConntrackRows();
  const sub = g('ct_sub_meta');
  if (sub) {
    sub.textContent = formatConntrackSubMeta();
  }
  const btn = g('ct_refresh_btn');
  if (btn) btn.disabled = !!S.ctBusy;
}
async function loadConntrack(mac) {
  S.ctBusy = true;
  if (mac !== undefined) S.ctMac = mac;
  const btn = g('ct_refresh_btn');
  if (btn) btn.disabled = true;
  const q = S.ctMac ? `?mac=${encodeURIComponent(S.ctMac)}` : '';
  try { S.ctData = await api('/api/conntrack' + q); }
  catch (e) { S.ctData = { ok: false, entries: [], error: e.message }; }
  finally { S.ctBusy = false; if (S.page === 'tools') syncConntrackDom(); }
}
async function loadModalConntrack(mac) {
  S.ctModalMac = mac;
  try { S.ctModalData = await api('/api/conntrack?mac=' + encodeURIComponent(mac)); }
  catch (e) { S.ctModalData = { ok: false, entries: [], error: e.message }; }
  if (S.sheetMac === mac) renderSheet();
}
async function killConntrack(proto, srcIp, srcPort, dstIp, dstPort, modalMac) {
  const wpPort = S.data?.webPanel?.port || 8080;
  const vip = String(S.data?.viewerIp || '').trim();
  const isPanelSession = vip && (srcIp === vip || dstIp === vip) && (Number(srcPort) === wpPort || Number(dstPort) === wpPort);
  if (isPanelSession) {
    const ok = await confirmDialog(
      L('Terminate active Web Panel connection?', 'Aktif Web Panel bağlantısı kesilsin mi?', '要终止当前活动的 Web 面板连接吗？'),
      L('Terminate Session', 'Bağlantıyı Kes', '终止连接'),
      {
        body: L(
          `This TCP flow (${srcIp}:${srcPort} → ${dstIp}:${dstPort}) is your browser's connection to port ${wpPort}.`,
          `Bu akış (${srcIp}:${srcPort} → ${dstIp}:${dstPort}) tarayıcınızın ${wpPort} portundaki aktif yönetim bağlantısıdır.`,
          `该连接（${srcIp}:${srcPort} → ${dstIp}:${dstPort}）是当前浏览器与管理端口 ${wpPort} 的活动会话。`,
        ),
      },
    );
    if (!ok) return;
  }
  try {
    const r = await api('/api/conntrack/kill', { protocol: proto, srcIp, srcPort, dstIp, dstPort });
    toast(r.message || L('Connection killed', 'Bağlantı kesildi', '连接已终止'));
    if (modalMac) await loadModalConntrack(modalMac);
    else await loadConntrack();
  } catch (e) { toast(e.message, true); }
}
async function runNetTool(kind) {
  captureTtlDraft();
  const host = (g('tl_host')?.value || S.toolHost || '').trim();
  S.toolHost = host;
  if (!host) { toast(L('Enter a target', 'Hedef girin', '输入目标'), true); return; }
  S.toolBusy = true;
  S.toolActiveKind = kind;
  S.toolRes = { ok: true, title: kind.toUpperCase(), message: L('Running…', 'Çalışıyor…', '正在运行…'), output: '', durationMs: 0 };
  renderPage();
  try { S.toolRes = await api('/api/tools/' + kind, { host }); }
  catch (e) { S.toolRes = { ok: false, title: kind.toUpperCase(), message: e.message, output: '', durationMs: 0 }; toast(e.message, true); }
  finally { captureTtlDraft(); S.toolBusy = false; S.toolActiveKind = null; renderPage(); }
}
async function sendWol(mac) {
  captureTtlDraft();
  const target = (mac || g('tl_mac')?.value || S.toolMac || '').trim().toLowerCase();
  if (!target) { toast(L('Enter a MAC address', 'MAC adresi girin', '输入 MAC 地址'), true); return; }
  S.toolMac = target;
  try {
    const r = await api('/api/tools/wol', { mac: target });
    if (!mac) { captureTtlDraft(); S.toolRes = r; renderPage(); }
    toast(r.message);
  } catch (e) {
    if (!mac) { captureTtlDraft(); S.toolRes = { ok: false, title: L('Wake-on-LAN', 'Wake-on-LAN', '网络唤醒'), message: e.message, output: '', durationMs: 0 }; renderPage(); }
    toast(e.message, true);
  }
}

/* ==================== PAGE 8: SYSTEM ==================== */
function hotspotBootStatusText(lb) {
  if (!lb || !lb.result) return '';
  const map = {
    started: L(`Last boot: started${lb.interface ? ` (${lb.interface})` : ''}${lb.attempts ? ` · ${lb.attempts} try` : ''}`, `Son açılış: başlatıldı${lb.interface ? ` (${lb.interface})` : ''}${lb.attempts ? ` · ${lb.attempts} deneme` : ''}`, `上次开机：已启动${lb.interface ? `（${lb.interface}）` : ''}${lb.attempts ? ` · 第 ${lb.attempts} 次尝试` : ''}`),
    already_on: L(`Last boot: already active${lb.interface ? ` (${lb.interface})` : ''}`, `Son açılış: zaten açıktı${lb.interface ? ` (${lb.interface})` : ''}`, `上次开机：已处于开启状态${lb.interface ? `（${lb.interface}）` : ''}`),
    enabled_post_boot: L('Armed for next reboot (already enabled this boot).', 'Sonraki yeniden başlatma için hazırlandı (bu açılışta tetiklenmeyecek).', '已为下次重启做好准备（本次开机不会触发）。'),
    manual_stop: L('Paused for this boot after manual stop.', 'Manuel kapatma nedeniyle bu açılış için duraklatıldı.', '手动关闭后本次开机已暂停自启。'),
    failed: L(`Last boot: failed${lb.lastError ? ` (${lb.lastError})` : ''}`, `Son açılış: başarısız${lb.lastError ? ` (${lb.lastError})` : ''}`, `上次开机：失败${lb.lastError ? `（${lb.lastError}）` : ''}`),
  };
  return map[lb.result] || '';
}

function updateHotspotBootLiveElements(d) {
  if (!d) return;
  const hsActive = !!d.hotspotInterface;
  const hb = d.hotspotBoot || {};
  const pill = g('hs_status_pill');
  if (pill) {
    pill.className = `m3-pill ${hsActive ? 'ok' : ''}`;
    pill.textContent = hsActive ? L(`Active · ${d.hotspotInterface}`, `Aktif · ${d.hotspotInterface}`, `已开启 · ${d.hotspotInterface}`) : L('Inactive', 'Kapalı', '未开启');
  }
  const btn = g('hs_power_btn');
  if (btn) {
    btn.className = `m3-btn ${hsActive ? 'danger' : ''} sm`;
    btn.disabled = hb.helperAvailable === false;
    btn.dataset.action = hsActive ? 'stop' : 'start';
    btn.textContent = hsActive ? L('Stop Hotspot', 'Hotspot\'u Kapat', '关闭热点') : L('Start Hotspot', 'Hotspot\'u Başlat', '开启热点');
  }
  const last = g('hs_boot_last');
  if (last) {
    const txt = hotspotBootStatusText(hb.lastBoot);
    last.textContent = txt;
    last.style.display = txt ? '' : 'none';
  }
}

function saveHotspotAutoStart(enabled) {
  const rawDelay = parseInt(g('hs_boot_delay')?.value ?? '8', 10);
  const delaySeconds = Number.isNaN(rawDelay) ? 8 : Math.max(0, Math.min(120, rawDelay));
  act('/api/hotspot/autostart', { autoStartOnBoot: !!enabled, delaySeconds });
}

async function toggleHotspotPower(action) {
  if (action === 'stop') {
    const ok = await confirmDialog(
      L('Stop the hotspot? Devices connected over Wi-Fi (including this browser) will disconnect.', 'Hotspot kapatılsın mı? Wi-Fi ile bağlı cihazların (bu tarayıcı dahil) bağlantısı kesilir.', '确定关闭热点吗？通过 Wi-Fi 连接的设备（包括当前浏览器）将会断开。'),
      L('Stop Hotspot', 'Hotspot\'u Kapat', '关闭热点')
    );
    if (!ok) return;
  }
  act('/api/hotspot/toggle', { action });
}

function captureAlertFormDraft() {
  const al = S.data?.network?.alerts || { enabled: false, webhookUrl: '', notifyQuota80: true, notifyQuota100: true, notifyUnknownClient: true, notifyWanFailover: true };
  const prev = S.alertDraft || {};
  const draft = {
    enabled: g('al_en') ? g('al_en').checked : (prev.enabled ?? !!al.enabled),
    webhookUrl: g('al_url') ? g('al_url').value : (prev.webhookUrl ?? (al.webhookUrl || '')),
    notifyQuota80: g('al_q80') ? g('al_q80').checked : (prev.notifyQuota80 ?? (al.notifyQuota80 !== false)),
    notifyQuota100: g('al_q100') ? g('al_q100').checked : (prev.notifyQuota100 ?? (al.notifyQuota100 !== false)),
    notifyUnknownClient: g('al_unk') ? g('al_unk').checked : (prev.notifyUnknownClient ?? (al.notifyUnknownClient !== false)),
    notifyWanFailover: g('al_wan') ? g('al_wan').checked : (prev.notifyWanFailover ?? (al.notifyWanFailover !== false)),
  };
  const dirty = draft.enabled !== !!al.enabled ||
    String(draft.webhookUrl || '').trim() !== String(al.webhookUrl || '').trim() ||
    draft.notifyQuota80 !== (al.notifyQuota80 !== false) ||
    draft.notifyQuota100 !== (al.notifyQuota100 !== false) ||
    draft.notifyUnknownClient !== (al.notifyUnknownClient !== false) ||
    draft.notifyWanFailover !== (al.notifyWanFailover !== false);
  S.alertDraft = dirty ? draft : null;
}
function onAlertFormEdit() {
  captureAlertFormDraft();
  const dirty = !!S.alertDraft;
  const pill = g('al_dirty_pill');
  if (pill) pill.hidden = !dirty;
  const btn = g('al_discard_btn');
  if (btn) btn.hidden = !dirty;
}
function discardAlertDraft() {
  S.alertDraft = null;
  renderPage();
}

function renderSystemPage(d) {
  const cm = d.coreModule;
  const wp = d.webPanel || null;
  const hb = d.hotspotBoot || { autoStartOnBoot: false, delaySeconds: 8, helperAvailable: false, lastBoot: null };
  const hsActive = !!d.hotspotInterface;
  const hbLastLabel = hotspotBootStatusText(hb.lastBoot);
  const alSaved = d.network?.alerts || { enabled: false, webhookUrl: '', notifyQuota80: true, notifyQuota100: true, notifyUnknownClient: true, notifyWanFailover: true };
  const ad = S.alertDraft || {};
  const al = {
    enabled: ad.enabled ?? !!alSaved.enabled,
    webhookUrl: ad.webhookUrl ?? (alSaved.webhookUrl || ''),
    notifyQuota80: ad.notifyQuota80 ?? (alSaved.notifyQuota80 !== false),
    notifyQuota100: ad.notifyQuota100 ?? (alSaved.notifyQuota100 !== false),
    notifyUnknownClient: ad.notifyUnknownClient ?? (alSaved.notifyUnknownClient !== false),
    notifyWanFailover: ad.notifyWanFailover ?? (alSaved.notifyWanFailover !== false),
  };
  const alDirty = !!S.alertDraft;
  return `
  ${wp ? `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Web Panel (Core)', 'Web Paneli (Core)', 'Web 面板（Core）')}</h2><div class="mut sm">${L('Local console hosted directly inside pocketd', 'Doğrudan pocketd içinde barındırılan yerel konsol', '直接托管在 pocketd 内的本地控制台')}</div></div>
      <div class="row">
        <span class="m3-pill pri tnum">Port ${wp.port || 8080}</span>
        <span class="m3-pill ${wp.autoStart ? 'ok' : ''}">${wp.autoStart ? L('Auto', 'Otomatik', '自动') : L('Manual', 'Manuel', '手动')}</span>
        <span class="m3-pill ${wp.tlsEnabled ? 'ok' : ''}">${wp.tlsEnabled ? 'HTTPS' : 'HTTP'}</span>
      </div>
    </div>
    ${wp.tlsEnabled ? `<div class="row between sm"><span class="mut">${L('TLS certificate', 'TLS sertifikası', 'TLS 证书')}${wp.certFingerprint ? ` · ${esc(wp.certFingerprint.slice(0, 23))}…` : ''}</span><a class="m3-btn outlined sm" href="/cert.pem">${ico('download', 'ico-sm')} ${L('Certificate (.pem)', 'Sertifika (.pem)', '证书（.pem）')}</a></div>` : ''}
    <div class="grid-3">
      <div class="field"><label for="wp_cur_pw">${L('Current password', 'Mevcut parola', '当前密码')}</label>${pwInputMarkup('wp_cur_pw', L('Current password', 'Mevcut parola', '当前密码'), 'current-password')}</div>
      <div class="field"><label for="wp_new_pw">${L('New password (min. 6)', 'Yeni parola (min. 6)', '新密码（至少 6 位）')}</label>${pwInputMarkup('wp_new_pw', L('New password (min. 6)', 'Yeni parola (min. 6)', '新密码（至少 6 位）'), 'new-password')}</div>
      <div class="field"><label for="wp_confirm_pw">${L('Confirm new password', 'Yeni parolayı doğrula', '确认新密码')}</label>${pwInputMarkup('wp_confirm_pw', L('Confirm new password', 'Yeni parolayı doğrula', '确认新密码'), 'new-password')}</div>
    </div>
    <div><button class="m3-btn tonal sm" type="button" onclick="changeWebPassword()">${L('Update Password', 'Parolayı Güncelle', '更新密码')}</button></div>
  </section>` : ''}
  ${cm ? `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Core Module & Startup Service', 'Core Modül &amp; Başlangıç Servisi', 'Core 模块与启动服务')}</h2><div class="mut sm">${esc(cm.rootManager)}${cm.installed ? ` · Core v${esc(cm.version || '?')}` : ` · ${L('Not installed', 'Kurulu değil', '未安装')}`}</div></div>
      <div class="row">
        <span class="m3-pill ${cm.pocketdRunning ? 'ok' : 'err'} tnum">pocketd: ${cm.pocketdRunning ? (cm.pocketdPid ? `PID ${cm.pocketdPid}` : L('Running', 'Çalışıyor', '运行中')) : L('Stopped', 'Kapalı', '已停止')}</span>
        <span class="m3-pill ${cm.pocketTtlRunning ? 'ok' : ''}">pocket_ttl: ${cm.pocketTtlRunning ? L('Active', 'Aktif', '已启用') : L('Inactive', 'Pasif', '未启用')}</span>
      </div>
    </div>
    ${cm.errBytes > 0 ? `<div class="row between sm" style="align-items:center"><span class="err-text">${L(`pocketd.err is not empty (${cm.errBytes} bytes).`, `pocketd.err boş değil (${cm.errBytes} bayt).`, `pocketd.err 不为空（${cm.errBytes} 字节）。`)}</span>${d.pocketdErrTail ? `<button class="m3-btn text sm" type="button" onclick="copyText(S.data.pocketdErrTail,L('Error log copied','Hata günlüğü kopyalandı','错误日志已复制'))">${ico('copy', 'ico-sm')} ${L('Copy', 'Kopyala', '复制')}</button>` : ''}</div>` : ''}
    ${d.pocketdErrTail ? `<pre class="term err-text">${esc(d.pocketdErrTail)}</pre>` : ''}
    <div><button class="m3-btn tonal sm" type="button" onclick="restartCoreService()" ${cm.installed && !cm.disabled ? '' : 'disabled'}>${L('Restart Service', 'Servisi Yeniden Başlat', '重启服务')}</button></div>
  </section>` : ''}

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Hotspot Control & Boot Auto-Start', 'Hotspot Kontrolü &amp; Açılışta Başlatma', '热点控制与开机自启')}</h2><div class="mut sm">${L('Core-only Wi-Fi tethering trigger; runs once after reboot without the Android app.', 'Yalnızca Core üzerinden Wi-Fi paylaşımı tetikleyici; Android uygulaması olmadan açılışta bir kez çalışır.', '仅通过 Core 触发 Wi-Fi 热点；无需 Android 应用，在重启后自动启动一次。')}</div></div>
      <span id="hs_status_pill" class="m3-pill ${hsActive ? 'ok' : ''}">${hsActive ? esc(L(`Active · ${d.hotspotInterface}`, `Aktif · ${d.hotspotInterface}`, `已开启 · ${d.hotspotInterface}`)) : L('Inactive', 'Kapalı', '未开启')}</span>
    </div>
    <label class="m3-switch-row">
      <span>${L('Auto-start hotspot on boot', 'Açılışta hotspot\'u otomatik başlat', '开机自动启动热点')}</span>
      <input id="hs_boot_en" type="checkbox" ${hb.autoStartOnBoot ? 'checked' : ''} onchange="saveHotspotAutoStart(this.checked)">
      <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
    </label>
    <div class="row" style="gap:8px;align-items:flex-end;flex-wrap:wrap">
      <div class="field" style="min-width:140px;max-width:200px">
        <label for="hs_boot_delay">${L('Boot delay (s)', 'Açılış gecikmesi (sn)', '开机延迟（秒）')}</label>
        <input id="hs_boot_delay" type="number" min="0" max="120" value="${hb.delaySeconds ?? 8}">
      </div>
      <button class="m3-btn tonal sm" type="button" onclick="saveHotspotAutoStart(g('hs_boot_en').checked)">${L('Save', 'Kaydet', '保存')}</button>
      <div class="grow"></div>
      <button id="hs_power_btn" class="m3-btn ${hsActive ? 'danger' : ''} sm" type="button" data-action="${hsActive ? 'stop' : 'start'}" onclick="toggleHotspotPower(this.dataset.action)" ${hb.helperAvailable === false ? 'disabled' : ''}>${hsActive ? L('Stop Hotspot', 'Hotspot\'u Kapat', '关闭热点') : L('Start Hotspot', 'Hotspot\'u Başlat', '开启热点')}</button>
    </div>
    ${hb.helperAvailable === false ? `<div class="sm err-text">${L('Tether helper missing: pocket_tether.dex', 'Tether yardımcısı eksik: pocket_tether.dex', '缺少热点助手：pocket_tether.dex')}</div>` : ''}
    <div id="hs_boot_last" class="mut sm" ${hbLastLabel ? '' : 'style="display:none"'}>${esc(hbLastLabel)}</div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Event Alerts & Webhook', 'Olay Bildirimleri &amp; Webhook', '事件提醒与 Webhook')}</h2><div class="mut sm">${L('Selected events are always logged locally; enable Webhook to also push them externally.', 'Seçili olaylar her zaman yerel geçmişe kaydedilir; harici adrese de iletmek için Webhook\'u açın.', '所选事件始终记录在本地；开启 Webhook 可同时推送至外部地址。')}</div></div>
      <div class="row">
        <span id="al_dirty_pill" class="m3-pill warn"${alDirty ? '' : ' hidden'}>${L('Unsaved', 'Kaydedilmedi', '未保存')}</span>
        <button id="al_discard_btn" class="m3-btn text sm" type="button"${alDirty ? '' : ' hidden'} onclick="discardAlertDraft()">${L('Discard', 'Vazgeç', '放弃')}</button>
        <span class="m3-pill ${alSaved.enabled ? 'ok' : ''}">${alSaved.enabled ? L('Webhook On', 'Webhook Açık', 'Webhook 已开启') : L('Local', 'Yerel', '本地')}</span>
      </div>
    </div>
    ${m3CheckRow('al_en', al.enabled, `<span>${L('Enable webhook delivery', 'Webhook gönderimini etkinleştir', '启用 Webhook 推送')}</span>`, `onchange="onAlertFormEdit()"`)}
    <div class="row" style="align-items:flex-end">
      <div class="field grow">
        <label for="al_url">${L('Webhook URL (Discord / Slack / JSON)', 'Webhook URL (Discord / Slack / JSON)', 'Webhook 地址（Discord / Slack / JSON）')}</label>
        <input id="al_url" type="text" value="${esc(al.webhookUrl)}" placeholder="https://discord.com/api/webhooks/..." oninput="onAlertFormEdit()">
      </div>
      <button class="m3-btn tonal sm" type="button" onclick="testWebhook()">${L('Send Test', 'Test Gönder', '发送测试')}</button>
    </div>
    <div class="row" style="gap:6px">
      <label class="check-chip"><input id="al_q80" type="checkbox" ${al.notifyQuota80 ? 'checked' : ''} onchange="onAlertFormEdit()"> ${L('Quota 80%', 'Kota %80', '配额 80%')}</label>
      <label class="check-chip"><input id="al_q100" type="checkbox" ${al.notifyQuota100 ? 'checked' : ''} onchange="onAlertFormEdit()"> ${L('Quota 100%', 'Kota %100', '配额 100%')}</label>
      <label class="check-chip"><input id="al_unk" type="checkbox" ${al.notifyUnknownClient ? 'checked' : ''} onchange="onAlertFormEdit()"> ${L('Unknown device', 'Bilinmeyen cihaz', '未知设备')}</label>
      <label class="check-chip"><input id="al_wan" type="checkbox" ${al.notifyWanFailover ? 'checked' : ''} onchange="onAlertFormEdit()"> ${L('WAN failover', 'WAN failover', 'WAN 故障转移')}</label>
    </div>
    <div class="row">
      <button class="m3-btn sm" type="button" onclick="saveAlerts()">${L('Save', 'Kaydet', '保存')}</button>
      <button class="m3-btn tonal sm" type="button" onclick="loadAlerts()" ${S.alertsBusy ? 'disabled' : ''}>${L('Refresh Alerts', 'Uyarıları Yenile', '刷新提醒')}</button>
      <button class="m3-btn danger sm" type="button" onclick="clearAlerts()">${L('Clear', 'Temizle', '清空')}</button>
    </div>
    ${S.alertsData && !S.alertsData.ok ? `<div class="sm err-text">${esc(S.alertsData.error || L('Failed to load alert history.', 'Uyarı geçmişi yüklenemedi.', '无法加载提醒历史。'))}</div>` : ''}
    ${S.alertsData?.ok ? `<div class="m3-segmented-list">${(S.alertsData.entries || []).slice(0, 15).map(ev => `<div class="m3-list-item static"><span class="m3-item-body"><span class="m3-item-title">${esc(ev.title)}</span><span class="m3-item-sub">${esc([ev.message, ev.timestampMillis ? formatRelativeLastSeen(ev.timestampMillis) : ''].filter(Boolean).join(' · '))}${ev.webhookError ? ` · <span class="err-text">Webhook: ${esc(ev.webhookError)}</span>` : ''}</span></span><span class="m3-pill ${ev.severity === 'error' ? 'err' : (ev.severity === 'warn' ? 'warn' : 'ok')}">${esc(alertKindLabel(ev.kind))}</span></div>`).join('') || `<div class="mut sm">${L('No alert events.', 'Uyarı olayı yok.', '暂无提醒事件。')}</div>`}</div>` : ''}
  </section>

  <section class="grid-2">
    <div class="m3-card">
      <h2 class="m3-title-lg">${L('Backup & Export', 'Yedekleme &amp; Dışa Aktarma', '备份与导出')}</h2>
      <div class="mut sm">${L('Exports device names, profiles, schedules, and network settings as JSON (includes plaintext WireGuard keys, webhook URL, and portal codes — store securely).', 'Cihaz adları, profiller, zaman planları ve ağ ayarlarını JSON olarak dışa aktarır (düz metin WireGuard anahtarları, webhook URL\'si ve portal kodlarını içerir; güvenli saklayın).', '将设备名称、配置、日程和网络设置导出为 JSON（包含明文 WireGuard 密钥、Webhook URL 和门户兑换码，请妥善保管）。')}</div>
      <div class="row">
        <a class="m3-btn sm" href="/api/backup?counters=1">${ico('download', 'ico-sm')} ${L('Download with Counters', 'Sayaçlarla İndir', '下载（含计数）')}</a>
        <a class="m3-btn tonal sm" href="/api/backup?counters=0">${L('Settings Only', 'Sadece Ayarlar', '仅设置')}</a>
        <a class="m3-btn outlined sm" href="/api/usage.csv">${L('Usage CSV', 'Kullanım CSV', '用量 CSV')}</a>
      </div>
      <div class="divider"></div>
      <div class="row" style="align-items:flex-end">
        <div class="field grow">
          <label for="bk_file">${L('Backup file (.json)', 'Yedek dosyası (.json)', '备份文件（.json）')}</label>
          <input id="bk_file" type="file" accept=".json,application/json">
        </div>
        <button class="m3-btn danger sm" type="button" onclick="restoreBackup()">${L('Restore', 'Geri Yükle', '恢复')}</button>
      </div>
    </div>

    <div class="m3-card">
      <h2 class="m3-title-lg">${L('Emergency Recovery', 'Acil Kurtarma', '紧急恢复')}</h2>
      <div class="mut sm">${L("Clears all speed/quota/block and network rules, returning the hotspot to default behavior. Device names, web password, and usage history are preserved.", "Tüm hız/kota/engel ve ağ kurallarını temizleyip hotspot'u varsayılan davranışa döndürür. Cihaz adları, web parolası ve kullanım geçmişi korunur.", "清除所有限速/配额/拦截和网络规则，让热点恢复默认行为。设备名称、Web 密码和用量历史会保留。")}</div>
      <div><button class="m3-btn danger" type="button" onclick="clearAllPolicies()">${L('Remove All Rules', 'Tüm Kuralları Kaldır', '移除全部规则')}</button></div>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">${L('Local Audit Log', 'Yerel İşlem Günlüğü', '本地审计日志')}</h2><div class="mut sm">${L('Recent policy and system actions', 'Son politika ve sistem işlemleri', '最近策略与系统操作')}</div></div>
      <button class="m3-btn tonal sm" type="button" onclick="clearAuditLog()">${L('Clear Log', 'Günlüğü Temizle', '清空日志')}</button>
    </div>
    <div class="m3-segmented-list">
      ${(d.auditLog || []).slice(0, 25).map(ev => `<div class="m3-list-item static">
        <span class="m3-item-body">
          <span class="m3-item-title">${esc(ev.action)}</span>
          <span class="m3-item-sub">${esc(ev.detail || '')} · ${esc(formatRelativeLastSeen(ev.timestampMillis))}</span>
        </span>
        <span class="m3-pill ${!ev.success ? 'err' : (ev.source === 'Web' ? '' : 'pri')}">${esc(ev.source)}</span>
      </div>`).join('') || `<div class="mut sm">${L('No audit entries yet.', 'Henüz işlem kaydı yok.', '暂无审计记录。')}</div>`}
    </div>
  </section>`;
}

function alertKindLabel(kind) {
  switch (kind) {
    case 'quota_80': return L('Quota 80%', 'Kota %80', '配额 80%');
    case 'quota_100': return L('Quota 100%', 'Kota %100', '配额 100%');
    case 'global_quota_80': return L('Shared quota 80%', 'Ortak kota %80', '共享配额 80%');
    case 'global_quota_100': return L('Shared quota 100%', 'Ortak kota %100', '共享配额 100%');
    case 'unknown_client': return L('Unknown device', 'Bilinmeyen cihaz', '未知设备');
    case 'wan_failover': return L('WAN failover', 'WAN failover', 'WAN 故障转移');
    case 'wan_recovered': return L('WAN recovered', 'WAN kurtarıldı', 'WAN 已恢复');
    case 'test': return L('Test', 'Test', '测试');
    default: return kind || '';
  }
}

async function loadAlerts() {
  captureAlertFormDraft();
  const reqId = (S.alertsSeq = (S.alertsSeq || 0) + 1);
  S.alertsBusy = true; renderPage();
  try {
    const data = await api('/api/alerts');
    if (S.alertsSeq !== reqId) return;
    S.alertsData = data;
  } catch (e) {
    if (S.alertsSeq !== reqId) return;
    S.alertsData = { ok: false, entries: [], error: e.message };
  } finally {
    if (S.alertsSeq === reqId) {
      captureAlertFormDraft();
      S.alertsBusy = false;
      renderPage();
    }
  }
}
async function clearAlerts() {
  captureAlertFormDraft();
  const ok = await confirmDialog(
    L('Clear all alert history?', 'Tüm uyarı geçmişi temizlensin mi?', '清空所有提醒记录吗？'),
    L('Clear', 'Temizle', '清空'),
  );
  if (!ok) return;
  await act('/api/alerts/clear', {}, L('Alerts cleared', 'Uyarılar temizlendi', '提醒已清空'));
  await loadAlerts();
}
async function testWebhook() {
  captureAlertFormDraft();
  await act('/api/alerts/test', { webhookUrl: (g('al_url')?.value || '').trim() }, L('Test sent', 'Test gönderildi', '测试已发送'));
}
async function saveAlerts() {
  const r = await act('/api/network', {
    alerts: {
      enabled: g('al_en').checked, webhookUrl: g('al_url').value.trim(),
      notifyQuota80: g('al_q80').checked, notifyQuota100: g('al_q100').checked,
      notifyUnknownClient: g('al_unk').checked, notifyWanFailover: g('al_wan').checked,
    },
  }, L('Alert settings saved', 'Bildirim ayarları kaydedildi', '提醒设置已保存'));
  if (r) { S.alertDraft = null; renderPage(); }
}
async function clearAuditLog() {
  if (!(S.data?.auditLog || []).length) return;
  const ok = await confirmDialog(
    L('Clear local audit log?', 'Yerel işlem günlüğü temizlensin mi?', '确定清空本地审计日志吗？'),
    L('Clear Log', 'Günlüğü Temizle', '清空日志'),
  );
  if (!ok) return;
  await act('/api/audit/clear', {}, L('Log cleared', 'Günlük temizlendi', '日志已清空'));
}
async function clearAllPolicies() {
  const ok = await confirmDialog(
    L('Clear all device speed/quota/block and network rules?', 'Tüm cihaz hız/kota/engel ve ağ kuralları temizlensin mi?', '清除所有设备的限速/配额/拦截和网络规则？'),
    L('Clear rules', 'Kuralları temizle', '清除规则'),
  );
  if (!ok) return;
  act('/api/policies/clear-all', {}, L('All rules removed', 'Tüm kurallar kaldırıldı', '全部规则已移除'));
}
async function restartCoreService() {
  const ok = await confirmDialog(
    L('Restart pocketd core service?', 'pocketd çekirdek servisi yeniden başlatılsın mı?', '确定重启 pocketd 核心服务吗？'),
    L('Restart Service', 'Yeniden Başlat', '重启服务'),
    {
      body: L(
        'The background daemon will restart and re-apply all active firewall, DNS, DHCP, and VPN rules. This console will reconnect within a few seconds.',
        'Arka plan servisi yeniden başlatılıp tüm aktif güvenlik duvarı, DNS, DHCP ve VPN kuralları tekrar uygulanacak. Konsol birkaç saniye içinde yeniden bağlanır.',
        '后台守护进程将重启并重新应用所有活动的防火墙、DNS、DHCP 和 VPN 规则。控制台将在几秒钟内恢复连接。',
      ),
    },
  );
  if (!ok) return;
  await act('/api/core/restart', {}, L('Restarting pocketd…', 'pocketd yeniden başlatılıyor…', '正在重启 pocketd…'));
}
function restoreBackup() {
  const fileEl = g('bk_file');
  const file = fileEl?.files?.[0];
  if (!file) { toast(L('Select a JSON backup file', 'JSON yedek dosyası seçin', '选择 JSON 备份文件'), true); return; }
  const reader = new FileReader();
  reader.onload = async () => {
    let doc;
    try {
      doc = JSON.parse(String(reader.result || ''));
    } catch (e) {
      toast(L('Invalid JSON: ', 'Geçersiz JSON: ', 'JSON 无效： ') + e.message, true);
      return;
    }
    if (!doc || typeof doc !== 'object' || doc.version !== 1) {
      toast(L('Unsupported or invalid Pocket Router backup file.', 'Desteklenmeyen veya geçersiz Pocket Router yedek dosyası.', '不支持或无效的 Pocket Router 备份文件。'), true);
      return;
    }
    const devCount = Array.isArray(doc.clients) ? doc.clients.length : 0;
    const nameCount = doc.deviceNames && typeof doc.deviceNames === 'object' ? Object.keys(doc.deviceNames).length : 0;
    const exportedStr = doc.exportedAtMillis ? new Date(doc.exportedAtMillis).toLocaleString(localeTag()) : '—';
    const np = doc.networkPolicy || {};
    const subNote = np.dhcp?.enabled && np.dhcp?.mode === 'full' && np.dhcp?.customSubnet
      ? `\n• ${L('Custom DHCP subnet:', 'Özel DHCP alt ağı:', '自定义 DHCP 子网：')} ${np.dhcp.customSubnet}`
      : '';
    const fwNote = np.firewall?.allowlistMode || np.firewall?.allowWebPanel === false
      ? `\n• ${L('Warning: Strict firewall / Web Panel restriction enabled in backup!', 'Uyarı: Yedekte katı güvenlik duvarı / Web Panel kısıtlaması açık!', '警告：备份中启用了严格的防火墙 / Web 面板限制！')}`
      : '';
    const summary = [
      `• ${L('File:', 'Dosya:', '文件：')} ${file.name}`,
      `• ${L('Exported:', 'Yedek tarihi:', '导出时间：')} ${exportedStr}`,
      `• ${L('Content:', 'İçerik:', '内容：')} ${L(`${devCount} device profiles, ${nameCount} custom names`, `${devCount} cihaz profili, ${nameCount} özel ad`, `${devCount} 个设备配置，${nameCount} 个自定义名称`)}${doc.includeCounters ? ` (${L('with counters', 'sayaçlar dahil', '含流量计数')})` : ''}`,
    ].join('\n') + subNote + fwNote + '\n\n' + L(
      'Restoring will overwrite current device rules and network policies immediately.',
      'Geri yükleme işlemi mevcut cihaz kurallarının ve ağ politikalarının üzerine anında yazacaktır.',
      '恢复操作将立即覆盖当前的设备规则和网络策略。',
    );
    const ok = await confirmDialog(
      L('Restore router backup?', 'Router yedeği geri yüklensin mi?', '确定恢复路由器备份吗？'),
      L('Restore Backup', 'Yedeği Geri Yükle', '恢复备份'),
      { body: summary },
    );
    if (!ok) return;
    const r = await act('/api/backup/restore', doc, L('Backup restored', 'Yedek geri yüklendi', '备份已恢复'));
    if (r && fileEl) fileEl.value = '';
  };
  reader.readAsText(file);
}

/* M3 Basic Confirm Dialog */
let confirmDialogSeq = 0;
function confirmDialog(message, okLabel, opts = {}) {
  return new Promise(resolve => {
    const uid = ++confirmDialogSeq;
    const titleId = `m3_dlg_t_${uid}`;
    const bodyId = `m3_dlg_b_${uid}`;
    const bodyText = opts && typeof opts.body === 'string' ? opts.body.trim() : '';
    const tone = opts?.tone || 'danger';
    const btnCls = tone === 'primary' ? 'm3-btn' : (tone === 'tonal' ? 'm3-btn tonal' : 'm3-btn danger');
    const d = document.createElement('dialog');
    d.className = 'm3-dialog';
    d.setAttribute('role', 'alertdialog');
    d.setAttribute('aria-labelledby', titleId);
    if (bodyText) d.setAttribute('aria-describedby', bodyId);
    d.innerHTML = `<form method="dialog" class="dialog-form">
      <h2 id="${titleId}" class="dialog-title">${esc(message)}</h2>
      ${bodyText ? `<p id="${bodyId}" class="dialog-body">${esc(bodyText)}</p>` : ''}
      <div class="dialog-actions">
        <button class="m3-btn text" value="" autofocus>${L('Cancel', 'Vazgeç', '取消')}</button>
        <button class="${btnCls}" value="ok">${esc(okLabel)}</button>
      </div></form>`;
    d.addEventListener('click', e => { if (e.target === d) d.close(''); });
    d.addEventListener('keydown', e => e.stopPropagation());
    d.addEventListener('close', () => { d.remove(); resolve(d.returnValue === 'ok'); });
    document.body.appendChild(d);
    d.showModal();
  });
}

/* M3 Expressive menu for every <select>. The native element keeps the value,
   focus and change events; only its popup is replaced. */
let selMenu = null; // { select, el, index }

function closeSelectMenu() {
  if (!selMenu) return;
  selMenu.select.removeAttribute('aria-expanded');
  selMenu.el.remove();
  selMenu = null;
}
function highlightOption(i) {
  const items = selMenu.el.children;
  items[selMenu.index]?.classList.remove('focus');
  selMenu.index = i;
  items[i]?.classList.add('focus');
  items[i]?.scrollIntoView({ block: 'nearest' });
}
function stepOption(from, dir) {
  const opts = selMenu.select.options;
  for (let i = from + dir; i >= 0 && i < opts.length; i += dir) {
    if (!opts[i].disabled) return i;
  }
  return selMenu.index;
}
function chooseOption(i) {
  const s = selMenu.select;
  const opt = s.options[i];
  if (!opt || opt.disabled) return;
  const changed = s.selectedIndex !== i;
  closeSelectMenu();
  if (!changed) return;
  s.selectedIndex = i;
  s.dispatchEvent(new Event('input', { bubbles: true }));
  s.dispatchEvent(new Event('change', { bubbles: true }));
}
function openSelectMenu(select) {
  closeSelectMenu();
  if (select.disabled) return;
  select.focus();
  const el = document.createElement('div');
  el.className = 'm3-menu';
  el.setAttribute('role', 'listbox');
  Array.from(select.options).forEach((opt, i) => {
    const item = document.createElement('div');
    item.className = 'm3-menu-item';
    item.setAttribute('role', 'option');
    item.setAttribute('aria-selected', String(i === select.selectedIndex));
    if (opt.disabled) item.setAttribute('aria-disabled', 'true');
    if (opt.dataset && opt.dataset.sub) {
      const main = document.createElement('span');
      main.className = 'm3-menu-item-main';
      const titleEl = document.createElement('span');
      titleEl.className = 'm3-menu-item-title';
      titleEl.textContent = opt.dataset.title || opt.textContent;
      const subEl = document.createElement('span');
      subEl.className = 'm3-menu-item-sub mono tnum';
      subEl.textContent = opt.dataset.sub;
      main.appendChild(titleEl);
      main.appendChild(subEl);
      item.appendChild(main);
      if (opt.dataset.online === '1' || opt.dataset.online === '0') {
        const isOn = opt.dataset.online === '1';
        const st = document.createElement('span');
        st.className = `picker-status${isOn ? ' online' : ''}`;
        st.textContent = isOn ? L('Online', 'Bağlı', '在线') : L('Offline', 'Çevrimdışı', '离线');
        item.appendChild(st);
      }
    } else {
      item.textContent = opt.textContent;
    }
    item.addEventListener('click', () => chooseOption(i));
    el.appendChild(item);
  });
  el.addEventListener('mousedown', e => e.preventDefault()); // keep focus on the select
  document.body.appendChild(el);

  const r = select.getBoundingClientRect();
  const below = window.innerHeight - r.bottom - 12;
  const above = r.top - 12;
  const up = below < Math.min(el.scrollHeight, 240) && above > below;
  el.style.minWidth = `${r.width}px`;
  el.style.maxWidth = `${window.innerWidth - 16}px`;
  el.style.maxHeight = `${Math.min(up ? above : below, 320)}px`;
  el.style.left = `${Math.max(8, Math.min(r.left, window.innerWidth - el.offsetWidth - 8))}px`;
  if (up) el.style.bottom = `${window.innerHeight - r.top + 4}px`;
  else el.style.top = `${r.bottom + 4}px`;
  el.style.transformOrigin = up ? 'bottom' : 'top';

  select.setAttribute('aria-expanded', 'true');
  selMenu = { select, el, index: -1 };
  highlightOption(Math.max(0, select.selectedIndex));
}

document.addEventListener('mousedown', e => {
  const select = e.target.closest?.('select');
  if (select && e.button === 0) {
    e.preventDefault();
    if (selMenu?.select === select) closeSelectMenu();
    else openSelectMenu(select);
  } else if (selMenu && !selMenu.el.contains(e.target)) {
    closeSelectMenu();
  }
}, true);
// Touch: cancel the tap so phones don't open their native picker (swipes still scroll).
let selTouch = null;
document.addEventListener('touchstart', e => { selTouch = [e.touches[0].clientX, e.touches[0].clientY]; }, { passive: true, capture: true });
document.addEventListener('touchend', e => {
  const select = e.target.closest?.('select');
  const p = e.changedTouches[0];
  if (!select || !selTouch || Math.hypot(p.clientX - selTouch[0], p.clientY - selTouch[1]) > 10) return;
  e.preventDefault();
  if (selMenu?.select === select) closeSelectMenu();
  else openSelectMenu(select);
}, { passive: false, capture: true });
let selTypeBuf = '';
let selTypeTimer = null;
function findTypeAheadOption(select, query, startAfter) {
  const opts = select.options;
  const len = opts.length;
  if (!len) return -1;
  const q = query.toLowerCase();
  for (let step = 0; step < len; step++) {
    const idx = (startAfter + step + len) % len;
    const o = opts[idx];
    if (o.disabled) continue;
    const txt = String(o.dataset?.title || o.textContent || '').trim().toLowerCase();
    if (txt.startsWith(q)) return idx;
  }
  return -1;
}
document.addEventListener('keydown', e => {
  if (grpTplMenu) {
    if (e.key === 'Tab') { closeGroupTemplatesMenu(); return; }
    if (['Escape', 'ArrowDown', 'ArrowUp', 'Home', 'End', 'Enter', ' '].includes(e.key)) {
      e.preventDefault();
      e.stopImmediatePropagation();
      const total = grpTplMenu.items.length;
      if (e.key === 'Escape') closeGroupTemplatesMenu(true);
      else if (e.key === 'ArrowDown') highlightGroupTemplateItem((grpTplMenu.index + 1) % total);
      else if (e.key === 'ArrowUp') highlightGroupTemplateItem((grpTplMenu.index - 1 + total) % total);
      else if (e.key === 'Home') highlightGroupTemplateItem(0);
      else if (e.key === 'End') highlightGroupTemplateItem(total - 1);
      else if (e.key === 'Enter' || e.key === ' ') {
        const picked = grpTplMenu.items[grpTplMenu.index];
        closeGroupTemplatesMenu();
        if (picked && typeof picked.onSelect === 'function') picked.onSelect();
      }
      return;
    }
  }
  const t = e.target;
  if (t.tagName !== 'SELECT') return;
  const isPrintable = e.key.length === 1 && !e.ctrlKey && !e.metaKey && !e.altKey && e.key !== ' ';
  if (selMenu?.select !== t) {
    if (['Enter', ' ', 'ArrowDown', 'ArrowUp'].includes(e.key)) { e.preventDefault(); openSelectMenu(t); return; }
    if (isPrintable) {
      e.preventDefault();
      clearTimeout(selTypeTimer);
      const sameChar = selTypeBuf.length === 1 && selTypeBuf.toLowerCase() === e.key.toLowerCase();
      selTypeBuf = sameChar ? e.key : (selTypeBuf + e.key);
      selTypeTimer = setTimeout(() => { selTypeBuf = ''; }, 500);
      const startFrom = selTypeBuf.length === 1 ? t.selectedIndex + 1 : t.selectedIndex;
      const hit = findTypeAheadOption(t, selTypeBuf, startFrom);
      if (hit >= 0 && hit !== t.selectedIndex) {
        t.selectedIndex = hit;
        t.dispatchEvent(new Event('input', { bubbles: true }));
        t.dispatchEvent(new Event('change', { bubbles: true }));
      }
    }
    return;
  }
  if (e.key === 'Tab') { closeSelectMenu(); return; }
  e.preventDefault();
  e.stopImmediatePropagation(); // Escape closes the menu, not the sheet behind it
  const i = selMenu.index;
  if (e.key === 'Escape') closeSelectMenu();
  else if (e.key === 'Enter' || e.key === ' ') chooseOption(i);
  else if (e.key === 'ArrowDown') highlightOption(stepOption(i, 1));
  else if (e.key === 'ArrowUp') highlightOption(stepOption(i, -1));
  else if (e.key === 'Home') highlightOption(stepOption(-1, 1));
  else if (e.key === 'End') highlightOption(stepOption(t.options.length, -1));
  else if (isPrintable) {
    clearTimeout(selTypeTimer);
    const sameChar = selTypeBuf.length === 1 && selTypeBuf.toLowerCase() === e.key.toLowerCase();
    selTypeBuf = sameChar ? e.key : (selTypeBuf + e.key);
    selTypeTimer = setTimeout(() => { selTypeBuf = ''; }, 500);
    const startFrom = selTypeBuf.length === 1 ? i + 1 : Math.max(0, i);
    const hit = findTypeAheadOption(t, selTypeBuf, startFrom);
    if (hit >= 0) highlightOption(hit);
  }
}, true);
document.addEventListener('focusout', e => { if (selMenu?.select === e.target) closeSelectMenu(); });
window.addEventListener('resize', () => {
  closeSelectMenu();
  if (window.innerWidth >= 840 && S.drawerOpen) toggleDrawer(false);
  else syncNavToggleButton();
});
window.addEventListener('scroll', e => {
  if (selMenu && !selMenu.el.contains(e.target)) closeSelectMenu();
  if (e.target === document || e.target === window) {
    g('top-bar')?.classList.toggle('scrolled', window.scrollY > 4);
  }
}, true);
new MutationObserver(() => { if (selMenu && !selMenu.select.isConnected) closeSelectMenu(); })
  .observe(document.body, { childList: true, subtree: true });

document.addEventListener('keydown', e => {
  if (e.altKey && (e.key === 'g' || e.key === 'G' || e.code === 'KeyG')) {
    const actBtn = document.querySelector('#toast .m3-snackbar-action');
    const toastEl = g('toast');
    if (actBtn && toastEl && toastEl.style.display !== 'none') {
      e.preventDefault();
      actBtn.focus();
      return;
    }
  }
  if (e.key === 'Tab') {
    const activeModal = g('dialog-root')?.querySelector('.m3-dialog')
      || g('sheet-root')?.querySelector('.m3-side-sheet')
      || (S.drawerOpen && window.innerWidth < 840 ? g('nav-rail') : null);
    if (activeModal) {
      const focusables = getFocusableElements(activeModal);
      if (focusables.length > 0) {
        const first = focusables[0];
        const last = focusables[focusables.length - 1];
        if (e.shiftKey && (document.activeElement === first || !activeModal.contains(document.activeElement))) {
          e.preventDefault();
          last.focus();
        } else if (!e.shiftKey && (document.activeElement === last || !activeModal.contains(document.activeElement))) {
          e.preventDefault();
          first.focus();
        }
      }
      return;
    }
  }
  if (e.key !== 'Escape') return;
  if (grpTplMenu) closeGroupTemplatesMenu(true);
  else if (S.customDialog) closeCustomDialog();
  else if (S.groupSheet) requestCloseGroupSheet();
  else if (S.dcpSheet) requestCloseDcpSheet();
  else if (S.sheetMac) requestCloseSheet();
  else if (S.drawerOpen) toggleDrawer(false);
  else {
    const t = g('toast');
    if (t && t.style.display !== 'none') dismissToast();
  }
});

init();
