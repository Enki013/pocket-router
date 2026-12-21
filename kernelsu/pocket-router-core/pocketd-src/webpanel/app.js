/* Pocket Router — Material 3 Expressive Web Console (Offline-First) */
'use strict';

const ICONS = {
  router: '<path d="M20.2 5.9l.8-.8C19.6 3.7 17.8 3 16 3s-3.6.7-5 2.1l.8.8C13 4.8 14.5 4.2 16 4.2s3 .6 4.2 1.7zm-.9.8c-.9-.9-2.1-1.4-3.3-1.4s-2.4.5-3.3 1.4l.8.8c.7-.7 1.6-1 2.5-1s1.8.3 2.5 1l.8-.8zM19 13h-2V9h-2v4H5c-1.1 0-2 .9-2 2v4c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2v-4c0-1.1-.9-2-2-2zM8 18H6v-2h2v2zm3.5 0h-2v-2h2v2zm3.5 0h-2v-2h2v2z"/>',
  overview: '<path d="M3 13h8V3H3v10zm0 8h8v-6H3v6zm10 0h8V11h-8v10zm0-18v6h8V3h-8z"/>',
  devices: '<path d="M4 6h18V4H4c-1.1 0-2 .9-2 2v11H0v3h14v-3H4V6zm19 2h-6c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h6c.55 0 1-.45 1-1V9c0-.55-.45-1-1-1zm-1 9h-4v-7h4v7z"/>',
  wifi: '<path d="M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3c-1.65-1.66-4.34-1.66-6 0zm-4-4l2 2c2.76-2.76 7.24-2.76 10 0l2-2C15.14 9.14 8.87 9.14 5 13z"/>',
  shield: '<path d="M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm0 10.99h7c-.53 4.12-3.28 7.79-7 8.94V12H5V6.3l7-3.11v8.8z"/>',
  route: '<path d="M19 15.18V7c0-2.21-1.79-4-4-4s-4 1.79-4 4v10c0 1.1-.9 2-2 2s-2-.9-2-2V8.82C8.16 8.4 9 7.3 9 6c0-1.66-1.34-3-3-3S3 4.34 3 6c0 1.3.84 2.4 2 2.82V17c0 2.21 1.79 4 4 4s4-1.79 4-4V7c0-1.1.9-2 2-2s2 .9 2 2v8.18c-1.16.41-2 1.51-2 2.82 0 1.66 1.34 3 3 3s3-1.34 3-3c0-1.3-.84-2.4-2-2.82z"/>',
  speed: '<path d="M20.38 8.57l-1.23 1.85a8 8 0 01-.22 7.58H5.07A8 8 0 0115.58 6.85l1.85-1.23A10 10 0 003.35 19a2 2 0 001.72 1h13.85a2 2 0 001.74-1 10 10 0 00-.27-10.44zm-9.79 6.84a2 2 0 002.83 0l5.66-8.49-8.49 5.66a2 2 0 000 2.83z"/>',
  tools: '<path d="M22.7 19l-9.1-9.1c.9-2.3.4-5-1.5-6.9-2-2-5-2.4-7.4-1.3L9 6 6 9 1.6 4.7C.4 7.1.9 10.1 2.9 12.1c1.9 1.9 4.6 2.4 6.9 1.5l9.1 9.1c.4.4 1 .4 1.4 0l2.3-2.3c.5-.4.5-1.1.1-1.4z"/>',
  settings: '<path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"/>',
  globe: '<path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z"/>',
  search: '<path d="M15.5 14h-.79l-.28-.27A6.471 6.471 0 0016 9.5 6.5 6.5 0 109.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/>',
  refresh: '<path d="M17.65 6.35A7.958 7.958 0 0012 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0112 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z"/>',
  menu: '<path d="M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z"/>',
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
};
function ico(name, cls = '') {
  return `<svg class="ico ${cls}" viewBox="0 0 24 24" aria-hidden="true">${ICONS[name] || ''}</svg>`;
}

const NAV_ITEMS = [
  { id: 'overview', label: 'Genel Bakış', icon: 'overview' },
  { id: 'clients', label: 'Cihazlar', icon: 'devices', badge: true },
  { id: 'wifi', label: 'Wi-Fi & Misafir', icon: 'wifi' },
  { id: 'security', label: 'DNS & Güvenlik', icon: 'shield' },
  { id: 'routing', label: 'VPN & Yönlendirme', icon: 'route' },
  { id: 'qos', label: 'QoS & Gruplar', icon: 'speed' },
  { id: 'tools', label: 'Bağlantılar & Araçlar', icon: 'tools' },
  { id: 'system', label: 'Sistem', icon: 'settings' },
];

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
  radioBandDraft: 'auto',
  radioBwDraft: 0,
  dnsDraftMode: null,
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
  toolRes: null,
  wgOutConf: '',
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
  if (n <= 0) return '0 B/s';
  if (n < 1024) return `${Math.round(n)} B/s`;
  if (n < 1048576) return `${(n / 1024).toFixed(1)} KB/s`;
  return `${(n / 1048576).toFixed(2)} MB/s`;
}
function speedLabel() { return S.speedUnit === 'mbs' ? 'MB/s' : 'Mbit/s'; }
function fromMbps(m) {
  const n = +m || 0;
  if (n <= 0) return '0';
  if (S.speedUnit === 'mbs') return (n / 8).toFixed(2).replace(/\.?0+$/, '');
  return String(Math.round(n));
}
function toMbps(v, minV) {
  const s = String(v ?? '').trim().replace(',', '.');
  if (!s) return 0;
  const n = parseFloat(s);
  if (!isFinite(n) || n < 0) return minV || 0;
  if (S.speedUnit === 'mbs') {
    if (n === 0) return minV || 0;
    return Math.min(1000, Math.max(minV || 1, Math.round(n * 8)));
  }
  return Math.min(1000, Math.max(minV || 0, Math.round(n)));
}
function formatRelativeLastSeen(ms) {
  if (!ms || ms <= 0) return 'bilinmiyor';
  const now = Date.now();
  const diff = now - ms;
  if (diff >= 0 && diff < 60_000) return 'az önce';
  const d = new Date(ms);
  const t = new Date(now);
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  const dStart = new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
  const tStart = new Date(t.getFullYear(), t.getMonth(), t.getDate()).getTime();
  const dayDiff = Math.round((tStart - dStart) / 86_400_000);
  if (dayDiff === 0) return `Bugün ${hh}:${mm}`;
  if (dayDiff === 1) return `Dün ${hh}:${mm}`;
  if (dayDiff >= 2 && dayDiff <= 6) return `${dayDiff} gün önce`;
  return d.toLocaleDateString('tr-TR', { day: 'numeric', month: 'short' }) + ` ${hh}:${mm}`;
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
function toast(msg, isErr) {
  const t = g('toast');
  if (!t) return;
  t.textContent = msg;
  t.className = 'm3-snackbar ' + (isErr ? 'err' : 'ok');
  t.style.display = 'block';
  clearTimeout(t._id);
  t._id = setTimeout(() => { t.style.display = 'none'; }, 3500);
}
function copyText(text, label = 'Kopyalandı') {
  if (navigator.clipboard && window.isSecureContext) {
    navigator.clipboard.writeText(text).then(() => toast(label)).catch(() => fallbackCopy(text, label));
  } else {
    fallbackCopy(text, label);
  }
}
function fallbackCopy(text, label) {
  const ta = document.createElement('textarea');
  ta.value = text;
  ta.style.position = 'fixed';
  ta.style.opacity = '0';
  document.body.appendChild(ta);
  ta.select();
  try { document.execCommand('copy'); toast(label); } catch (_) { toast('Kopyalanamadı', true); }
  document.body.removeChild(ta);
}
function applyTheme(t) {
  S.theme = t;
  try { localStorage.setItem('pr_theme', t); } catch (_) {}
  document.documentElement.setAttribute('data-theme', t);
  const btn = g('theme-btn');
  if (btn) {
    const nextIcon = t === 'light' ? 'sun' : (t === 'dark' ? 'moon' : 'autoTheme');
    btn.innerHTML = ico(nextIcon);
    btn.title = `Tema: ${t === 'light' ? 'Açık' : (t === 'dark' ? 'Koyu' : 'Sistem')}`;
  }
}
function cycleTheme() {
  const order = ['system', 'dark', 'light'];
  const next = order[(order.indexOf(S.theme) + 1) % order.length];
  applyTheme(next);
}

/* API */
async function api(url, body) {
  const opt = body === undefined
    ? { credentials: 'same-origin' }
    : {
      method: 'POST',
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': S.csrf || '' },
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
    throw new Error(j.error || 'Oturum sona erdi');
  }
  if (!r.ok || j.ok === false) throw new Error(j.error || j.message || 'İşlem başarısız');
  return j;
}
async function act(url, body, okMsg) {
  try {
    const r = await api(url, body);
    toast(r.message || okMsg || 'Güncellendi');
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
  const el = document.activeElement;
  if (!el) return false;
  const tag = el.tagName;
  return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT';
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
    if (scan) toast('Ağ taraması tamamlandı');
  } catch (e) {
    if (scan) toast(e.message, true);
  }
}

/* Navigation & Auth */
async function init() {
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
    toast(e.message || 'Bağlantı kurulamadı', true);
  }
}
async function setupPassword(e) {
  e.preventDefault();
  const pw = g('pw_new')?.value || '';
  const confirmPw = g('pw_confirm')?.value || '';
  if (pw.length < 6) { toast('Parola en az 6 karakter olmalı.', true); return; }
  if (pw !== confirmPw) { toast('Parolalar eşleşmiyor.', true); return; }
  try {
    const r = await api('/api/setup', { password: pw });
    S.csrf = r.csrfToken;
    S.auth.authenticated = true;
    S.auth.passwordConfigured = true;
    toast('Yönetici parolası oluşturuldu.');
    await refresh(false, true);
    startTimers();
  } catch (err) {
    toast(err.message, true);
  }
}
async function changeWebPassword() {
  const pw = g('wp_new_pw')?.value || '';
  const cur = g('wp_cur_pw')?.value || '';
  if (pw.length < 6) { toast('Yeni parola en az 6 karakter olmalı.', true); return; }
  try {
    await act('/api/webpanel/password', { currentPassword: cur, newPassword: pw }, 'Web paneli parolası güncellendi.');
    if (g('wp_new_pw')) g('wp_new_pw').value = '';
    if (g('wp_cur_pw')) g('wp_cur_pw').value = '';
  } catch (_) {}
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
  if (id !== 'security') S.dnsDraftMode = null;
  if (id === 'security' && !S.dnsLog) loadDnsLog();
  if (id === 'tools' && !S.ctData) loadConntrack();
  if (id === 'system' && !S.alertsData) loadAlerts();
  updateChrome();
  renderPage();
  window.scrollTo({ top: 0, behavior: 'instant' });
}
function toggleDrawer(open) {
  S.drawerOpen = open;
  g('nav-rail')?.classList.toggle('open', open);
  g('drawer-scrim')?.classList.toggle('open', open);
}
function toggleNav() {
  if (window.innerWidth < 960) {
    toggleDrawer(!S.drawerOpen);
  } else {
    S.railCollapsed = !S.railCollapsed;
    try { localStorage.setItem('pr_rail_collapsed', S.railCollapsed ? '1' : '0'); } catch (_) {}
    g('nav-rail')?.classList.toggle('collapsed', S.railCollapsed);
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
        <div class="mut">Hotspot Yerel Yönetim Konsolu</div>
        ${ip ? `<span class="m3-pill pri tnum">${esc(ip)}</span>` : ''}
      </div>
      ${!pwdConfigured ? `
        <form onsubmit="setupPassword(event)" class="col">
          <div class="m3-pill pri" style="white-space:normal;border-radius:16px;padding:10px 12px;line-height:1.4">
            <div>İlk kurulum: Web paneli için yönetici parolası belirleyin (en az 6 karakter).</div>
          </div>
          <div class="field">
            <label for="pw_new">Yeni Yönetici Parolası</label>
            <input id="pw_new" type="password" placeholder="En az 6 karakter" autocomplete="new-password" minlength="6" required autofocus>
          </div>
          <div class="field">
            <label for="pw_confirm">Parolayı Doğrula</label>
            <input id="pw_confirm" type="password" placeholder="Parolayı tekrar girin" autocomplete="new-password" minlength="6" required>
          </div>
          <button type="submit" class="m3-btn" style="width:100%;padding:12px">${ico('lock', 'ico-sm')} Parola Oluştur ve Gir</button>
        </form>
      ` : `
        <form onsubmit="login(event)" class="col">
          <div class="field">
            <label for="pw">Yönetici Parolası</label>
            <input id="pw" type="password" placeholder="Parolanızı girin" autocomplete="current-password" required autofocus>
          </div>
          <button type="submit" class="m3-btn" style="width:100%;padding:12px">${ico('lock', 'ico-sm')} Oturum Aç</button>
        </form>
      `}
      <div class="row between sm mut" style="border-top:1px solid var(--md-outline-variant);padding-top:12px">
        <span>Yalnızca Hotspot LAN</span>
        <button class="m3-icon-btn" id="theme-btn" type="button" onclick="cycleTheme()" title="Tema değiştir">${ico(S.theme === 'light' ? 'sun' : (S.theme === 'dark' ? 'moon' : 'autoTheme'))}</button>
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
    <aside id="nav-rail" class="nav-rail${S.railCollapsed ? ' collapsed' : ''}" aria-label="Ana menü">
      <div class="rail-brand">
        <div class="brand-mark sm">${ico('router')}</div>
        <div class="rail-brand-text" style="min-width:0">
          <div class="rail-brand-title">Pocket Router</div>
          <div class="rail-brand-sub" id="rail-sub">Hotspot LAN</div>
        </div>
        <button class="m3-icon-btn drawer-close-btn" type="button" onclick="toggleDrawer(false)" aria-label="Menüyü kapat">${ico('close')}</button>
      </div>
      <nav class="rail-nav" id="rail-nav"></nav>
      <div class="rail-footer" id="rail-footer"></div>
    </aside>
    <div class="main-col">
      <header class="top-bar" id="top-bar">
        <button class="m3-icon-btn" type="button" onclick="toggleNav()" aria-label="Yan menüyü aç/kapat" title="Yan menüyü aç/kapat">${ico('menu')}</button>
        <div class="topbar-title-wrap">
          <h1 class="topbar-title" id="topbar-title">Genel Bakış</h1>
          <div class="topbar-sub tnum" id="topbar-sub"></div>
        </div>
        <div class="topbar-actions">
          <span id="topbar-tls"></span>
          <button class="m3-icon-btn" id="theme-btn" type="button" onclick="cycleTheme()" title="Tema">${ico(S.theme === 'light' ? 'sun' : (S.theme === 'dark' ? 'moon' : 'autoTheme'))}</button>
          <button class="m3-btn tonal sm" type="button" onclick="refresh(true)">${ico('refresh', 'ico-sm')}<span class="hide-xs">Tara</span></button>
          <button class="m3-icon-btn" type="button" onclick="logout()" title="Çıkış yap" aria-label="Çıkış">${ico('logout')}</button>
        </div>
      </header>
      <main id="page-content" class="page-content"></main>
    </div>
    <nav id="bottom-nav" class="bottom-nav" aria-label="Hızlı menü"></nav>
  </div>`;
  S.shellMounted = true;
  updateChrome();
  renderPage();
}

function getClientCounts() {
  const clients = S.data?.clients || [];
  let online = 0, offline = 0, blocked = 0, limited = 0;
  for (const c of clients) {
    if (c.presenceKnown !== false && c.isOnline) online++;
    else if (c.presenceKnown !== false) offline++;
    const isBlk = !!c.blocked || !!c.isTimedBlocked || c.activeReason === 'schedule_block' || c.activeReason === 'group_schedule_block' || (c.quota && c.quota.exhausted && c.quota.action === 'block');
    if (isBlk) blocked++;
    if (c.rateLimit || c.quota || c.rules?.schedule?.enabled) limited++;
  }
  return { total: clients.length, online, offline, blocked, limited };
}

function updateChrome() {
  const d = S.data;
  if (!d) return;
  const counts = getClientCounts();
  const activeNav = NAV_ITEMS.find(n => n.id === S.page) || NAV_ITEMS[0];
  const hs = d.hotspot;
  const railSub = g('rail-sub');
  if (railSub) railSub.textContent = hs?.ssid ? `${hs.ssid} · ${d.hotspotInterface}` : `${d.hotspotInterface} · ${d.hotspotIp}`;
  const railNav = g('rail-nav');
  if (railNav) {
    railNav.innerHTML = NAV_ITEMS.map(n => `
      <button class="rail-item ${S.page === n.id ? 'active' : ''}" type="button" title="${esc(n.label)}" onclick="setPage('${n.id}')">
        ${ico(n.icon)}
        <span class="rail-item-label">${esc(n.label)}</span>
        ${n.badge && counts.online > 0 ? `<span class="rail-badge tnum">${counts.online}</span>` : ''}
      </button>
    `).join('');
  }
  const cm = d.coreModule;
  const railFooter = g('rail-footer');
  if (railFooter) {
    const pocketdText = `pocketd ${cm?.pocketdRunning ? 'çalışıyor' : 'kapalı'}`;
    const wanText = `WAN: ${d.upstreamInterface || 'Otomatik'}`;
    railFooter.innerHTML = `
      <div class="rail-status-row" title="${esc(pocketdText)}"><span class="status-dot ${cm?.pocketdRunning ? 'ok' : 'err'}"></span><span class="rail-status-text">${esc(pocketdText)}</span></div>
      <div class="rail-status-row" title="${esc(wanText)}"><span class="status-dot ${d.upstreamInterface ? 'ok' : 'warn'}"></span><span class="rail-status-text">${esc(wanText)}</span></div>
    `;
  }
  const titleEl = g('topbar-title');
  if (titleEl) titleEl.textContent = activeNav.label;
  const subEl = g('topbar-sub');
  if (subEl) subEl.textContent = `${hs?.ssid ? hs.ssid + ' · ' : ''}${d.hotspotInterface} (${d.hotspotIp}) · Son tarama ${d.scannedAt}`;
  const tlsEl = g('topbar-tls');
  if (tlsEl) tlsEl.innerHTML = S.auth?.tlsEnabled ? `<a class="m3-pill ok" href="/cert.pem" style="text-decoration:none" title="Açık TLS sertifikasını indir">HTTPS</a>` : '';
  const bnav = g('bottom-nav');
  if (bnav) {
    const mobileTabs = [
      { id: 'overview', label: 'Genel', icon: 'overview' },
      { id: 'clients', label: 'Cihazlar', icon: 'devices', badge: counts.online },
      { id: 'security', label: 'Güvenlik', icon: 'shield' },
      { id: 'system', label: 'Sistem', icon: 'settings' },
    ];
    bnav.innerHTML = mobileTabs.map(t => {
      const active = S.page === t.id;
      return `<button class="bnav-item ${active ? 'active' : ''}" type="button" onclick="setPage('${t.id}')">
        <span class="bnav-ind">${ico(t.icon)}${!active && t.badge > 0 ? `<span class="bnav-badge tnum">${t.badge > 99 ? '99+' : t.badge}</span>` : ''}</span>
        <span>${t.label}</span>
      </button>`;
    }).join('');
  }
}

function renderPage() {
  const el = g('page-content');
  if (!el || !S.data) return;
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
  tickCountdowns();
}

/* ==================== PAGE 1: OVERVIEW ==================== */
function buildLiveSvg(mode) {
  const pts = S.liveHistory;
  const W = 640, H = 148, padTop = 10, padBot = 8;
  if (pts.length < 2) {
    return `<div class="empty-state" style="padding:26px"><div>Canlı trafik örnekleri toplanıyor…</div></div>`;
  }
  const vals = pts.map(p => mode === 'wan' ? { dl: p.wanDl, ul: p.wanUl } : { dl: p.hsDl, ul: p.hsUl });
  const maxY = Math.max(1024, ...vals.map(v => Math.max(v.dl, v.ul)));
  const stepX = W / Math.max(1, vals.length - 1);
  const yOf = v => H - padBot - ((v / maxY) * (H - padTop - padBot));
  const dlLine = vals.map((v, i) => `${(i * stepX).toFixed(1)},${yOf(v.dl).toFixed(1)}`).join(' ');
  const ulLine = vals.map((v, i) => `${(i * stepX).toFixed(1)},${yOf(v.ul).toFixed(1)}`).join(' ');
  const dlArea = `0,${H - padBot} ${dlLine} ${((vals.length - 1) * stepX).toFixed(1)},${H - padBot}`;
  return `<svg class="live-svg" viewBox="0 0 ${W} ${H}" preserveAspectRatio="none" role="img" aria-label="Canlı trafik grafiği">
    <line x1="0" y1="${padTop}" x2="${W}" y2="${padTop}" stroke="var(--md-outline-variant)" stroke-dasharray="4 4" stroke-opacity="0.45"/>
    <line x1="0" y1="${(H / 2).toFixed(1)}" x2="${W}" y2="${(H / 2).toFixed(1)}" stroke="var(--md-outline-variant)" stroke-dasharray="4 4" stroke-opacity="0.35"/>
    <polygon points="${dlArea}" fill="var(--md-primary)" fill-opacity="0.16"/>
    <polyline points="${dlLine}" fill="none" stroke="var(--md-primary)" stroke-width="2.2" stroke-linejoin="round" stroke-linecap="round"/>
    <polyline points="${ulLine}" fill="none" stroke="var(--md-tertiary)" stroke-width="1.8" stroke-linejoin="round" stroke-linecap="round" stroke-opacity="0.9"/>
  </svg>`;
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
    return `<div class="chart-col ${i === selIdx ? 'sel' : ''}" title="${esc(b.key)}: ↓ ${fmtB(dl)} ↑ ${fmtB(ul)}" onclick="S.chartIdx=${i};renderPage()">
      ${ul > 0 ? `<div class="seg-ul" style="height:${ulH}%"></div>` : ''}
      <div class="seg-dl" style="height:${dl > 0 ? dlH : (tot > 0 ? 0 : 1)}%"></div>
    </div>`;
  }).join('');

  const topClients = [...(d.clients || [])].sort((a, b) => (b.lifetimeUsedBytes || 0) - (a.lifetimeUsedBytes || 0)).slice(0, 5);
  const topMax = Math.max(1, ...topClients.map(c => c.lifetimeUsedBytes || 0));

  const dnsLabel = ns.dnsFilterActive ? `AdBlock (${ns.dnsFilterRulesCount || 0} kural)` : (ns.dnsApplied ? `Özel DNS (${d.network?.dns?.server || 'aktif'})` : 'Varsayılan DNS');
  const vpnLabel = ns.wgActive ? `WireGuard (${ns.wgInterface || 'wgpr0'})` : (ns.vpnApplied ? `VPN (${ns.vpnInterface || 'aktif'})` : 'Kapalı');

  return `
  <section class="topo-card" aria-label="Ağ topolojisi">
    <div class="row between">
      <div>
        <div class="m3-section-label" style="opacity:.8">Ağ Topolojisi</div>
        <div class="m3-title-lg">${esc(hs?.ssid || 'Hotspot')} ${hs?.activeChannel > 0 ? `· Kanal ${hs.activeChannel}` : ''}</div>
      </div>
      <div class="row">
        <button class="m3-btn tonal sm" type="button" onclick="quickVoucherFromOverview()">${ico('ticket', 'ico-sm')} Misafir Kodu</button>
        <a class="m3-btn tonal sm" href="/api/backup?counters=1">${ico('download', 'ico-sm')} Yedek</a>
      </div>
    </div>
    <div class="topo-track">
      <button class="topo-node" type="button" onclick="setPage('routing')">
        <span class="topo-icon ${d.upstreamInterface ? 'ok' : 'err'}">${ico('globe')}</span>
        <span class="topo-meta">
          <span class="topo-title" style="display:block">İnternet (WAN)</span>
          <span class="topo-sub tnum" style="display:block">${esc(ns.wanInterface || d.upstreamInterface || 'Bekleniyor')}${ns.wanLatencyMs > 0 ? ` · ${ns.wanLatencyMs} ms` : ''}</span>
        </span>
      </button>
      <div class="topo-link ${d.upstreamInterface ? 'active' : ''}"></div>
      <button class="topo-node" type="button" onclick="setPage('wifi')">
        <span class="topo-icon">${ico('router')}</span>
        <span class="topo-meta">
          <span class="topo-title" style="display:block">Pocket Router</span>
          <span class="topo-sub tnum" style="display:block">${esc(d.hotspotIp)} · ${esc(hs?.securityLabel || 'SoftAP')}</span>
        </span>
      </button>
      <div class="topo-link ${counts.online > 0 ? 'active' : ''}"></div>
      <button class="topo-node" type="button" onclick="setPage('clients')">
        <span class="topo-icon ${counts.online > 0 ? 'ok' : ''}">${ico('devices')}</span>
        <span class="topo-meta">
          <span class="topo-title tnum" style="display:block">${counts.online} Bağlı Cihaz</span>
          <span class="topo-sub tnum" style="display:block">${counts.offline} çevrimdışı${counts.blocked > 0 ? ` · ${counts.blocked} engelli` : ''}</span>
        </span>
      </button>
    </div>
  </section>

  <section class="grid-4">
    <div class="m3-card" style="gap:6px">
      <div class="m3-label">Hotspot Hızı</div>
      <div class="stat-value tnum" style="color:var(--md-primary)">↓ ${fmtS(hsT.downloadSpeedBps)}</div>
      <div class="stat-sub tnum">↑ ${fmtS(hsT.uploadSpeedBps)} · Top. ${fmtB((hsT.downloadBytes || 0) + (hsT.uploadBytes || 0))}</div>
    </div>
    <div class="m3-card" style="gap:6px">
      <div class="m3-label">WAN Hızı (${esc(d.upstreamInterface || 'Mobil')})</div>
      <div class="stat-value tnum">↓ ${wanT ? fmtS(wanT.downloadSpeedBps) : '—'}</div>
      <div class="stat-sub tnum">${wanT ? `↑ ${fmtS(wanT.uploadSpeedBps)} · Top. ${fmtB((wanT.downloadBytes || 0) + (wanT.uploadBytes || 0))}` : 'Sayaç yok'}</div>
    </div>
    <div class="m3-card" style="gap:6px;cursor:pointer" onclick="setPage('security')">
      <div class="m3-label">DNS &amp; Koruma</div>
      <div class="stat-value" style="font-size:17px">${esc(dnsLabel)}</div>
      <div class="stat-sub">${ns.isolationApplied ? 'İzolasyon açık' : 'Standart LAN'}${ns.synFloodApplied ? ' · SYN koruması' : ''}</div>
    </div>
    <div class="m3-card" style="gap:6px;cursor:pointer" onclick="setPage('routing')">
      <div class="m3-label">VPN Tüneli</div>
      <div class="stat-value" style="font-size:17px">${esc(vpnLabel)}</div>
      <div class="stat-sub">${ns.vpnKillSwitchActive ? 'Kill-Switch aktif' : (ns.wgKernelSupported ? 'Çekirdek WireGuard hazır' : 'Tünel pasif')}</div>
    </div>
  </section>

  ${gp && gp.enabled && gp.quotaBytes > 0 ? `
  <section class="m3-card">
    <div class="row between">
      <div><h2 class="m3-title-md">Ortak Kota (${esc(gp.periodKey || gp.period)})</h2><div class="mut sm">Tüm hotspot cihazlarının toplam kullanımı</div></div>
      <div class="row"><span class="m3-pill ${gp.exhausted ? 'err' : 'pri'} tnum">${fmtB(gp.usedBytes)} / ${fmtB(gp.quotaBytes)} (%${gpPct})</span><button class="m3-btn text sm" type="button" onclick="setPage('qos')">Yönet</button></div>
    </div>
    <div class="m3-bar ${gp.exhausted ? 'over' : ''}"><i style="width:${gpPct}%"></i></div>
  </section>` : ''}

  <section class="grid-2">
    <div class="m3-card">
      <div class="m3-card-header">
        <div>
          <h2 class="m3-title-md">Canlı Trafik Akışı (Son 60 örnek)</h2>
          <div class="mut sm tnum">Zirve ↓ ${fmtS(peakDl)} · ↑ ${fmtS(peakUl)}</div>
        </div>
        <div class="m3-connected-group">
          <button class="m3-cg-btn ${S.liveMode === 'hotspot' ? 'active' : ''}" type="button" onclick="S.liveMode='hotspot';renderPage()">Hotspot</button>
          <button class="m3-cg-btn ${S.liveMode === 'wan' ? 'active' : ''}" type="button" onclick="S.liveMode='wan';renderPage()">WAN</button>
        </div>
      </div>
      ${buildLiveSvg(S.liveMode)}
      <div class="row between sm mut">
        <span class="row" style="gap:14px"><span><span class="legend-dot dl"></span> İndirme</span><span><span class="legend-dot ul"></span> Yükleme</span></span>
        <span class="tnum">${livePts.length} örnek (2 sn aralık)</span>
      </div>
    </div>

    <div class="m3-card">
      <div class="m3-card-header">
        <div>
          <h2 class="m3-title-md">En Çok Kullanan Cihazlar</h2>
          <div class="mut sm">Toplam ömür boyu veri tüketimi (ilk 5)</div>
        </div>
        <button class="m3-btn text sm" type="button" onclick="setPage('clients')">Tümünü gör</button>
      </div>
      <div class="col" style="gap:10px">
        ${topClients.map(c => {
          const pct = Math.max(2, Math.round(((c.lifetimeUsedBytes || 0) / topMax) * 100));
          return `<div class="col-sm" style="cursor:pointer" onclick="openSheet('${esc(c.mac)}')">
            <div class="row between sm"><strong>${esc(c.displayName)}</strong><span class="mut tnum">↓ ${fmtB(c.downloadBytes)} · ↑ ${fmtB(c.uploadBytes)}</span></div>
            <div class="m3-bar"><i style="width:${pct}%"></i></div>
          </div>`;
        }).join('') || '<div class="mut sm">Henüz cihaz trafiği verisi yok.</div>'}
      </div>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div>
        <h2 class="m3-title-md">Kullanım Geçmişi</h2>
        <div class="mut sm tnum">Dönem toplamı: ${fmtB(totalDl + totalUl)} (↓ ${fmtB(totalDl)} · ↑ ${fmtB(totalUl)})${selBucket ? ` · Seçili ${esc(selBucket.key)}: ${fmtB(selBucket.totalBytes)}` : ''}</div>
      </div>
      <div class="row">
        <div class="m3-connected-group">
          <button class="m3-cg-btn ${S.chartMode === 'hourly' ? 'active' : ''}" type="button" onclick="S.chartMode='hourly';S.chartIdx=null;renderPage()">Saatlik (24 sa)</button>
          <button class="m3-cg-btn ${S.chartMode === 'daily' ? 'active' : ''}" type="button" onclick="S.chartMode='daily';S.chartIdx=null;renderPage()">Günlük (30 gün)</button>
        </div>
        <a class="m3-btn tonal sm" href="/api/usage.csv">${ico('download', 'ico-sm')} CSV</a>
      </div>
    </div>
    ${slice.length ? `<div class="chart-bars">${barsHtml}</div>
    <div class="row between sm mut tnum"><span>${esc(slice[0].key)}</span><span>${esc(slice[slice.length - 1].key)}</span></div>`
      : '<div class="mut sm">Kullanım geçmişi biriktikçe burada görünecek.</div>'}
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
  if (isClientBlocked(c)) return { text: c.isTimedBlocked ? 'Süreli engelli' : 'Engelli', cls: 'err' };
  if (c.rateLimit) return { text: `${c.rateLimit.downloadMbps}/${c.rateLimit.uploadMbps}M`, cls: 'pri' };
  if (c.quota) return { text: c.quota.exhausted ? 'Kota doldu' : 'Kota', cls: c.quota.exhausted ? 'err' : 'ter' };
  if (c.groupName) return { text: c.groupName.slice(0, 12), cls: '' };
  if (c.inAllowlist) return { text: 'Allowlist', cls: 'warn' };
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
  const blk = isClientBlocked(c);
  const active = online && ((c.downloadSpeedBps || 0) > 0 || (c.uploadSpeedBps || 0) > 0);
  const avCls = blk ? 'blocked' : (active ? 'active' : (online ? '' : 'offline'));
  const badge = clientBadge(c);
  const idLine = online ? `${c.address} · ${c.mac}` : c.mac;
  const line2 = online
    ? `<span class="tnum" style="color:${active ? 'var(--md-primary)' : 'var(--md-on-surface-variant)'};font-weight:600">↓ ${fmtS(c.downloadSpeedBps)} · ↑ ${fmtS(c.uploadSpeedBps)}${c.wifiStation?.signalDbm != null ? ` · ${c.wifiStation.signalDbm} dBm` : ''}</span>`
    : `<span>Son görülme: ${esc(formatRelativeLastSeen(c.lastSeenAtMillis))}</span>`;
  return `<button class="m3-list-item" type="button" onclick="openSheet('${esc(c.mac)}')">
    <span class="m3-avatar ${avCls}">${ico(blk ? 'block' : 'devices')}</span>
    <span class="m3-item-body">
      <span class="m3-item-title">${esc(c.displayName)}</span>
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
  if (!filtered.length) return `<div class="m3-card empty-state"><div>Arama veya filtreye uyan cihaz bulunamadı.</div></div>`;
  const online = filtered.filter(c => c.presenceKnown !== false && c.isOnline);
  const offline = filtered.filter(c => !(c.presenceKnown !== false && c.isOnline));
  let html = '';
  if (online.length) {
    html += `<div class="col-sm">
      <div class="section-hdr"><span>Bağlı cihazlar</span></div>
      <div class="m3-segmented-list">${online.map(renderClientRow).join('')}</div>
    </div>`;
  }
  if (offline.length) {
    const expanded = S.showOffline || !online.length || !!S.clientQuery || S.clientFilter !== 'all';
    html += `<div class="col-sm">
      <button class="section-hdr clickable" type="button" onclick="S.showOffline=!S.showOffline;renderPage()">
        <span>Son görülen cihazlar</span>
        <span class="row" style="gap:6px"><span class="mut tnum">${offline.length}</span>${ico(expanded ? 'expandLess' : 'expandMore', 'ico-sm')}</span>
      </button>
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
        <input id="client_search" type="text" value="${esc(S.clientQuery)}" placeholder="Cihaz, IP veya MAC ara…" oninput="onClientSearch(this.value)">
      </div>
      <div class="m3-connected-group">
        <button class="m3-cg-btn ${S.clientFilter === 'all' ? 'active' : ''}" type="button" onclick="S.clientFilter='all';renderPage()">Tümü (${counts.total})</button>
        <button class="m3-cg-btn ${S.clientFilter === 'online' ? 'active' : ''}" type="button" onclick="S.clientFilter='online';renderPage()">Bağlı (${counts.online})</button>
        <button class="m3-cg-btn ${S.clientFilter === 'blocked' ? 'active' : ''}" type="button" onclick="S.clientFilter='blocked';renderPage()">Engelli (${counts.blocked})</button>
        <button class="m3-cg-btn ${S.clientFilter === 'limited' ? 'active' : ''}" type="button" onclick="S.clientFilter='limited';renderPage()">Limitli (${counts.limited})</button>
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
function openSheet(mac) {
  S.sheetMac = mac;
  S.sheetTab = 'control';
  renderSheet();
}
function closeSheet() {
  S.sheetMac = null;
  renderSheet();
}
function setSheetTab(tab) {
  S.sheetTab = tab;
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
  const dayLabels = [['1', 'Pzt'], ['2', 'Sal'], ['3', 'Çar'], ['4', 'Per'], ['5', 'Cum'], ['6', 'Cmt'], ['7', 'Paz']];

  let bodyHtml = '';
  if (S.sheetTab === 'control') {
    bodyHtml = `
    <div class="sheet-section ${blk ? 'blocked' : ''}">
      <label class="m3-switch-row">
        <div>
          <div class="m3-title-md">İnternet erişimi</div>
          <div class="mut sm">${blk ? (mc.isTimedBlocked ? `Süreli engelli · Bitiş ${new Date(mr.blockUntilEpoch * 1000).toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' })}` : 'Engellendi — trafik kesildi') : (online ? 'Açık — trafiğe izin veriliyor' : 'Çevrimdışı — yeniden bağlanınca uygulanır')}</div>
        </div>
        <input type="checkbox" ${!blk ? 'checked' : ''} onchange="act('/api/client/block',{mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',blocked:!this.checked,tcPreference:${mc.tcPreference}})">
        <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
      </label>
      <div class="divider"></div>
      <div class="col-sm">
        <div class="row between">
          <span class="m3-label">Wi-Fi'dan at (L2)</span>
          ${l2Active ? `<span class="m3-pill warn tnum" data-l2-until="${l2Until}" data-l2-prefix="Uzaklaştırıldı · ">Uzaklaştırıldı · ${formatCountdown(l2Until - nowSec)}</span>` : ''}
        </div>
        <div class="m3-connected-group">
          <button class="m3-cg-btn" type="button" onclick="kickClient('${esc(mc.mac)}',60)">1 dk</button>
          <button class="m3-cg-btn" type="button" onclick="kickClient('${esc(mc.mac)}',300)">5 dk</button>
          <button class="m3-cg-btn" type="button" onclick="kickClient('${esc(mc.mac)}',900)">15 dk</button>
          <button class="m3-cg-btn" type="button" onclick="kickClient('${esc(mc.mac)}',1800)">30 dk</button>
          <button class="m3-cg-btn" type="button" onclick="kickClient('${esc(mc.mac)}',3600)">1 saat</button>
          <button class="m3-cg-btn" type="button" onclick="openCustomDialog('l2','${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})">Özel…</button>
          ${l2Active ? `<button class="m3-cg-btn danger" type="button" onclick="cancelKickClient('${esc(mc.mac)}')">İptal et</button>` : ''}
        </div>
      </div>
      <div class="col-sm">
        <span class="m3-label">Belirli süreli engelle</span>
        <div class="m3-connected-group">
          <button class="m3-cg-btn" type="button" onclick="setTimedBlock('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference},${nowSec + 900})">15 dk</button>
          <button class="m3-cg-btn" type="button" onclick="setTimedBlock('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference},${nowSec + 1800})">30 dk</button>
          <button class="m3-cg-btn" type="button" onclick="setTimedBlock('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference},${nowSec + 3600})">1 saat</button>
          <button class="m3-cg-btn" type="button" onclick="setTimedBlock('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference},${nowSec + 7200})">2 saat</button>
          <button class="m3-cg-btn" type="button" onclick="setTimedBlock('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference},${tomorrowStartSec})">Yarına kadar</button>
          <button class="m3-cg-btn" type="button" onclick="openCustomDialog('timed','${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})">Özel…</button>
          ${mc.isTimedBlocked ? `<button class="m3-cg-btn danger" type="button" onclick="setTimedBlock('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference},0)">Kaldır</button>` : ''}
        </div>
      </div>
    </div>

    <div class="sheet-section">
      <div class="row between">
        <div class="m3-label">Canlı Durum</div>
        <strong id="sheet-live-rate" class="tnum" style="color:var(--md-primary)">↓ ${fmtS(mc.downloadSpeedBps)} · ↑ ${fmtS(mc.uploadSpeedBps)}</strong>
      </div>
      <div class="row between sm mut tnum">
        <span>Toplam: ${fmtB(mc.lifetimeUsedBytes)} (↓ ${fmtB(mc.downloadBytes)} · ↑ ${fmtB(mc.uploadBytes)})</span>
        <button class="m3-btn tonal sm" type="button" onclick="sendWol('${esc(mc.mac)}')">Uyandır (WoL)</button>
      </div>
      <div class="row">
        <input id="m_name" type="text" value="${esc(mc.customName || mc.name || '')}" placeholder="Özel cihaz adı" class="grow">
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/name',{mac:'${esc(mc.mac)}',name:g('m_name').value},'Ad kaydedildi')">Adı Kaydet</button>
      </div>
    </div>

    <div class="sheet-section">
      <div class="row between">
        <div class="m3-title-md">Hız Sınırı (${speedLabel()})</div>
        <div class="m3-connected-group">
          <button class="m3-cg-btn ${S.speedUnit === 'mbps' ? 'active' : ''}" type="button" onclick="setSpeedUnit('mbps')">Mbit/s</button>
          <button class="m3-cg-btn ${S.speedUnit === 'mbs' ? 'active' : ''}" type="button" onclick="setSpeedUnit('mbs')">MB/s</button>
        </div>
      </div>
      <div class="row">
        <input id="m_dl" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="0" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${mrl ? fromMbps(mrl.downloadMbps) : ''}" placeholder="İndirme (${speedLabel()})" class="grow">
        <input id="m_ul" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="0" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${mrl ? fromMbps(mrl.uploadMbps) : ''}" placeholder="Yükleme (${speedLabel()})" class="grow">
      </div>
      <div class="row">
        <button class="m3-btn sm" type="button" onclick="act('/api/client/speed',{mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',tcPreference:${mc.tcPreference},downloadMbps:toMbps(g('m_dl').value,0),uploadMbps:toMbps(g('m_ul').value,0)})">Uygula</button>
        ${mrl ? `<button class="m3-btn tonal sm" type="button" onclick="act('/api/client/speed',{mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',tcPreference:${mc.tcPreference},remove:true})">Kaldır</button>` : ''}
      </div>
    </div>

    <div class="sheet-section">
      <div class="m3-title-md">Trafik Kotası</div>
      <div class="grid-2">
        <select id="m_qp" onchange="g('m_custom_dates').style.display=this.value==='custom'?'flex':'none'">
          <option value="daily" ${mq?.period === 'daily' ? 'selected' : ''}>Günlük</option>
          <option value="weekly" ${mq?.period === 'weekly' ? 'selected' : ''}>Haftalık</option>
          <option value="monthly" ${mq?.period === 'monthly' ? 'selected' : ''}>Aylık</option>
          <option value="custom" ${mq?.period === 'custom' ? 'selected' : ''}>Özel tarih</option>
          <option value="total" ${mq?.period === 'total' ? 'selected' : ''}>Toplam</option>
        </select>
        <select id="m_qa" onchange="g('m_qthr_wrap').style.display=this.value==='throttle'?'flex':'none'">
          <option value="block" ${!mq || mq.action === 'block' ? 'selected' : ''}>İnterneti kes</option>
          <option value="throttle" ${mq?.action === 'throttle' ? 'selected' : ''}>Hızı düşür</option>
          <option value="warn" ${mq?.action === 'warn' ? 'selected' : ''}>Yalnızca uyar</option>
        </select>
        <input id="m_qm" type="number" min="1" value="${mq ? (mq.quotaBytes % 1073741824 === 0 ? mq.quotaBytes / 1073741824 : Math.round(mq.quotaBytes / 1048576)) : 10}">
        <select id="m_qu">
          <option value="GB" ${!mq || mq.quotaBytes % 1073741824 === 0 ? 'selected' : ''}>GB</option>
          <option value="MB" ${mq && mq.quotaBytes % 1073741824 !== 0 ? 'selected' : ''}>MB</option>
        </select>
      </div>
      <div class="row" id="m_qthr_wrap" style="display:${mq?.action === 'throttle' ? 'flex' : 'none'}">
        <span class="mut sm">Kota sonrası hız (Mbit/s):</span>
        <input id="m_qthr" type="number" min="1" max="1000" value="${mr.throttleMbps || 1}" style="width:100px">
      </div>
      <div class="row" id="m_custom_dates" style="display:${mq?.period === 'custom' ? 'flex' : 'none'}">
        <input id="m_qstart" type="date" value="${esc(mq?.periodStartDate || new Date().toISOString().slice(0, 10))}" class="grow">
        <input id="m_qend" type="date" value="${esc(mq?.periodEndDate || new Date().toISOString().slice(0, 10))}" class="grow">
      </div>
      <div class="row">
        <button class="m3-btn sm" type="button" onclick="saveClientQuota('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})">Kotayı Kaydet</button>
        ${mq ? `<button class="m3-btn tonal sm" type="button" onclick="act('/api/client/quota',{op:'reset',mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',tcPreference:${mc.tcPreference}})">Sıfırla</button><button class="m3-btn danger sm" type="button" onclick="act('/api/client/quota',{op:'remove',mac:'${esc(mc.mac)}',address:'${esc(mc.address)}',tcPreference:${mc.tcPreference}})">Kaldır</button>` : ''}
      </div>
    </div>

    <div class="sheet-section">
      <label class="m3-switch-row">
        <div><div class="m3-title-md">Zaman Planı</div><div class="mut sm">Belirli gün ve saatlerde engelle/yavaşlat</div></div>
        <input id="m_sc_en" type="checkbox" ${sc.enabled ? 'checked' : ''}>
        <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
      </label>
      <div class="row">
        <select id="m_sc_mode" style="width:auto" onchange="g('m_sc_thr_wrap').style.display=this.value==='throttle'?'flex':'none'">
          <option value="block" ${sc.mode !== 'throttle' ? 'selected' : ''}>Engelle</option>
          <option value="throttle" ${sc.mode === 'throttle' ? 'selected' : ''}>Hızı düşür</option>
        </select>
        <input id="m_sc_start" type="time" value="${esc(sc.startTime || '23:00')}" class="grow">
        <input id="m_sc_end" type="time" value="${esc(sc.endTime || '07:00')}" class="grow">
      </div>
      <div class="row" id="m_sc_thr_wrap" style="display:${sc.mode === 'throttle' ? 'flex' : 'none'}">
        <span class="mut sm">Planlı hız (Mbit/s):</span>
        <input id="m_sc_thr" type="number" min="1" max="1000" value="${sc.throttleMbps || 1}" style="width:100px">
      </div>
      <div class="row" style="gap:6px">
        ${dayLabels.map(([v, lbl]) => `<label class="check-chip"><input class="m_day" type="checkbox" value="${v}" ${(sc.days || '1234567').includes(v) ? 'checked' : ''}>${lbl}</label>`).join('')}
      </div>
      <div><button class="m3-btn tonal sm" type="button" onclick="saveClientSchedule('${esc(mc.mac)}','${esc(mc.address)}',${mc.tcPreference})">Zaman Planını Kaydet</button></div>
    </div>`;
  } else if (S.sheetTab === 'network') {
    bodyHtml = `
    <div class="sheet-section">
      <div class="m3-title-md">Cihaza Özel DNS</div>
      <div class="row">
        <select id="m_dns_m" style="width:auto" onchange="const s=g('m_dns_s');if(s)s.disabled=this.value!=='custom';">
          <option value="inherit" ${md.mode === 'inherit' ? 'selected' : ''}>Genel</option>
          <option value="custom" ${md.mode === 'custom' ? 'selected' : ''}>Özel DNS</option>
          <option value="bypass" ${md.mode === 'bypass' ? 'selected' : ''}>Muaf</option>
        </select>
        <input id="m_dns_s" type="text" value="${esc(md.server || '')}" placeholder="Örn: 1.1.1.1" class="grow" ${md.mode !== 'custom' ? 'disabled' : ''}>
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/dns',{mac:'${esc(mc.mac)}',mode:g('m_dns_m').value,server:g('m_dns_s').value.trim()},'Cihaz DNS kaydedildi')">Kaydet</button>
      </div>
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">Cihaz Önceliği (QoS)</div>
      <div class="row">
        <select id="m_qos_p" class="grow">
          <option value="high" ${mc.qosPriority === 'high' ? 'selected' : ''}>Yüksek öncelik (EF)</option>
          <option value="normal" ${!mc.qosPriority || mc.qosPriority === 'normal' ? 'selected' : ''}>Normal öncelik</option>
          <option value="low" ${mc.qosPriority === 'low' ? 'selected' : ''}>Düşük öncelik (CS1)</option>
        </select>
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/qos',{mac:'${esc(mc.mac)}',priority:g('m_qos_p').value},'Öncelik kaydedildi')">Kaydet</button>
      </div>
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">Grup &amp; Allowlist</div>
      <div class="row">
        <select id="m_grp_id" class="grow">
          <option value="" ${!mc.groupId ? 'selected' : ''}>Grup yok</option>
          ${(S.data.network?.groups || []).map(gr => `<option value="${esc(gr.id)}" ${mc.groupId === gr.id ? 'selected' : ''}>${esc(gr.name)}</option>`).join('')}
        </select>
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/group',{mac:'${esc(mc.mac)}',groupId:g('m_grp_id').value},'Grup güncellendi')">Kaydet</button>
      </div>
      <label class="m3-switch-row">
        <span class="mut sm">Allowlist modu (yalnızca DNS ve izinli kurallar)</span>
        <input type="checkbox" ${mc.inAllowlist ? 'checked' : ''} onchange="act('/api/client/firewall',{mac:'${esc(mc.mac)}',allowlist:this.checked},'Allowlist güncellendi')">
        <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
      </label>
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">VPN Politikası</div>
      <div class="row">
        <select id="m_vpn_a" class="grow">
          <option value="inherit" ${!mc.vpnAction || mc.vpnAction === 'inherit' ? 'selected' : ''}>Genel ayarı izle</option>
          <option value="vpn" ${mc.vpnAction === 'vpn' ? 'selected' : ''}>VPN'den geçir</option>
          <option value="bypass" ${mc.vpnAction === 'bypass' ? 'selected' : ''}>VPN'den muaf</option>
        </select>
        <button class="m3-btn tonal sm" type="button" onclick="act('/api/client/vpn',{mac:'${esc(mc.mac)}',action:g('m_vpn_a').value},'VPN politikası kaydedildi')">Kaydet</button>
      </div>
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">TTL / Hop-Limit</div>
      <div class="grid-2">
        <select id="m_t4m">
          <option value="inherit" ${mto.ipv4Mode === 'inherit' ? 'selected' : ''}>IPv4: Genel</option>
          <option value="custom" ${mto.ipv4Mode === 'custom' ? 'selected' : ''}>IPv4: Özel</option>
          <option value="bypass" ${mto.ipv4Mode === 'bypass' ? 'selected' : ''}>IPv4: Hariç</option>
        </select>
        <input id="m_t4v" type="number" min="1" max="255" value="${mto.ipv4Ttl || 65}">
        <select id="m_t6m">
          <option value="inherit" ${mto.ipv6Mode === 'inherit' ? 'selected' : ''}>IPv6: Genel</option>
          <option value="custom" ${mto.ipv6Mode === 'custom' ? 'selected' : ''}>IPv6: Özel</option>
          <option value="bypass" ${mto.ipv6Mode === 'bypass' ? 'selected' : ''}>IPv6: Hariç</option>
        </select>
        <input id="m_t6v" type="number" min="1" max="255" value="${mto.ipv6HopLimit || 65}">
      </div>
      <div><button class="m3-btn tonal sm" type="button" onclick="act('/api/client/ttl',{mac:'${esc(mc.mac)}',ipv4Mode:g('m_t4m').value,ipv4Ttl:+g('m_t4v').value||65,ipv6Mode:g('m_t6m').value,ipv6HopLimit:+g('m_t6v').value||65},'TTL kaydedildi')">TTL Kaydet</button></div>
    </div>`;
  } else {
    const flowsHtml = (() => {
      if (S.ctModalMac !== mc.mac || !S.ctModalData) return '<div class="mut sm">Bağlantılar yükleniyor…</div>';
      if (!S.ctModalData.ok) return `<div class="sm err-text">${esc(S.ctModalData.error || 'Okunamadı')}</div>`;
      const list = (S.ctModalData.entries || []).slice(0, 20);
      if (!list.length) return '<div class="mut sm">Aktif IPv4 oturumu yok.</div>';
      return list.map(e => `<div class="row between sm" style="padding:6px 0;border-bottom:1px solid rgba(142,144,153,.14)">
        <div style="min-width:0;flex:1"><strong class="tnum">${esc(e.dstIp)}:${e.dstPort}</strong>${e.service ? ` · ${esc(e.service)}` : ''}<div class="mut sm tnum">${esc(e.protocol.toUpperCase())} ${esc(e.state)}${(e.txBytes + e.rxBytes) > 0 ? ` · ↓ ${fmtB(e.rxBytes)} ↑ ${fmtB(e.txBytes)}` : ''}</div></div>
        <button class="m3-btn danger sm" type="button" onclick="killConntrack('${esc(e.protocol)}','${esc(e.srcIp)}',${e.srcPort},'${esc(e.dstIp)}',${e.dstPort},'${esc(mc.mac)}')">Kes</button>
      </div>`).join('');
    })();
    bodyHtml = `
    <div class="sheet-section">
      <div class="row between">
        <div class="m3-title-md">Aktif Bağlantılar</div>
        <button class="m3-btn tonal sm" type="button" onclick="loadModalConntrack('${esc(mc.mac)}')">${ico('refresh', 'ico-sm')} Yenile</button>
      </div>
      ${flowsHtml}
    </div>
    <div class="sheet-section">
      <div class="m3-title-md">Politika Tanılaması</div>
      <div class="mut sm">Durum: <strong>${esc(mc.policyApplyStatus || 'bilinmiyor')}</strong>${mc.policyLastSyncAtMillis ? ` · Son senkron ${esc(new Date(mc.policyLastSyncAtMillis).toLocaleTimeString('tr-TR'))}` : ''}</div>
      <div class="mut sm tnum">Düşürülen paket: ↓ ${mc.droppedDownPkts || 0} · ↑ ${mc.droppedUpPkts || 0}</div>
      ${mc.policyLastError ? `<div class="sm err-text">${esc(mc.policyLastError)}</div>` : ''}
    </div>`;
  }

  const metaHtml = `<div class="mut sm tnum">${online ? `<span class="ok-text">● Bağlı</span> · ${esc(mc.address)} · ` : `Çevrimdışı · `}${esc(mc.mac)}</div>
    ${!online ? `<div class="mut sm">Son görülme: ${esc(formatRelativeLastSeen(mc.lastSeenAtMillis))}</div>` : ''}`;
  const tabsHtml = `<div class="m3-connected-group full">
      <button class="m3-cg-btn ${S.sheetTab === 'control' ? 'active' : ''}" type="button" onclick="setSheetTab('control')">Kontrol</button>
      <button class="m3-cg-btn ${S.sheetTab === 'network' ? 'active' : ''}" type="button" onclick="setSheetTab('network')">Ağ</button>
      <button class="m3-cg-btn ${S.sheetTab === 'flows' ? 'active' : ''}" type="button" onclick="setSheetTab('flows')">Bağlantılar</button>
    </div>`;

  const sheetEl = root.querySelector('.m3-side-sheet');
  if (!sheetEl) {
    root.innerHTML = `<div class="sheet-scrim" onclick="if(event.target===this)closeSheet()">
      <aside class="m3-side-sheet" role="dialog" aria-label="${esc(mc.displayName)}" data-mac="${esc(S.sheetMac)}" data-tab="${esc(S.sheetTab)}">
        <div class="sheet-header">
          <div style="min-width:0;flex:1">
            <h2 id="sheet-title" class="m3-title-lg" style="word-break:break-word">${esc(mc.displayName)}</h2>
            <div id="sheet-meta">${metaHtml}</div>
          </div>
          <button class="m3-icon-btn" type="button" onclick="closeSheet()" aria-label="Kapat">${ico('close')}</button>
        </div>
        <div id="sheet-tabs" class="sheet-tabs">${tabsHtml}</div>
        <div id="sheet-body" class="sheet-body">${bodyHtml}</div>
      </aside>
    </div>`;
  } else {
    sheetEl.setAttribute('aria-label', mc.displayName);
    const titleEl = g('sheet-title');
    const metaEl = g('sheet-meta');
    const tabsEl = g('sheet-tabs');
    const bodyEl = g('sheet-body');
    if (titleEl) titleEl.textContent = mc.displayName;
    if (metaEl) metaEl.innerHTML = metaHtml;
    if (tabsEl) {
      const btns = tabsEl.querySelectorAll('.m3-cg-btn');
      const order = ['control', 'network', 'flows'];
      if (btns.length === 3) {
        btns.forEach((b, i) => b.classList.toggle('active', order[i] === S.sheetTab));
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
  tickCountdowns();
}

/* Custom Duration / Clock Dialog (shared for L2 & Timed Block) */
function openCustomDialog(kind, mac, address, tcPreference) {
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
}
function closeCustomDialog() { S.customDialog = null; renderCustomDialog(); }
function renderCustomDialog() {
  const root = g('dialog-root');
  if (!root) return;
  const dlg = S.customDialog;
  if (!dlg) { root.innerHTML = ''; return; }
  const isL2 = dlg.kind === 'l2';
  const maxH = isL2 ? 24 : 168;
  root.innerHTML = `<div class="dialog-scrim" onclick="if(event.target===this)closeCustomDialog()">
    <div class="m3-dialog" role="dialog" aria-modal="true">
      <h2 class="m3-title-lg">${isL2 ? "Özel Wi-Fi uzaklaştırma (L2)" : "Özel süreli engel"}</h2>
      <div class="m3-connected-group full">
        <button class="m3-cg-btn ${dlg.mode === 'duration' ? 'active' : ''}" type="button" onclick="S.customDialog.mode='duration';renderCustomDialog()">Süre</button>
        <button class="m3-cg-btn ${dlg.mode === 'clock' ? 'active' : ''}" type="button" onclick="S.customDialog.mode='clock';renderCustomDialog()">Saat seç</button>
      </div>
      ${dlg.mode === 'duration' ? `
        <div class="grid-2">
          <div class="field"><label for="cd_h">Saat (0–${maxH})</label><input id="cd_h" type="number" min="0" max="${maxH}" value="${esc(dlg.hours)}" oninput="S.customDialog.hours=this.value"></div>
          <div class="field"><label for="cd_m">Dakika (0–59)</label><input id="cd_m" type="number" min="0" max="59" value="${esc(dlg.minutes)}" oninput="S.customDialog.minutes=this.value"></div>
        </div>
        <div class="mut sm">1 dakika ile ${isL2 ? '24 saat' : '7 gün (168 saat)'} arasında bir süre girin.</div>
      ` : `
        <div class="field">
          <label for="cd_t">Bitiş saati (bugün geçtiyse yarın uygulanır)</label>
          <input id="cd_t" type="time" value="${esc(dlg.clock)}" oninput="S.customDialog.clock=this.value">
        </div>
      `}
      <div class="dialog-actions">
        <button class="m3-btn text" type="button" onclick="closeCustomDialog()">İptal</button>
        <button class="m3-btn" type="button" onclick="confirmCustomDialog()">${isL2 ? "Wi-Fi'dan at" : "Engelle"}</button>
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
      toast('Geçerli bir süre girin', true);
      return;
    }
    targetEpoch = nowSec + totalMin * 60;
  } else {
    const [hh, mm] = String(dlg.clock || '').split(':').map(x => parseInt(x, 10));
    if (isNaN(hh) || isNaN(mm)) { toast('Geçerli bir saat seçin', true); return; }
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
async function kickClient(mac, durationSeconds) {
  await act('/api/clients/kick', { mac, durationSeconds }, `İstemci ${durationSeconds} sn uzaklaştırıldı`);
}
async function cancelKickClient(mac) {
  await act('/api/clients/kick', { mac, cancel: true }, 'L2 uzaklaştırma kaldırıldı');
}
async function setTimedBlock(mac, address, tcPreference, blockUntilEpoch) {
  await act('/api/client/timed-block', { mac, address, tcPreference, blockUntilEpoch }, blockUntilEpoch > 0 ? 'Süreli engel uygulandı' : 'Süreli engel kaldırıldı');
}
function saveClientQuota(mac, addr, pref) {
  const p = g('m_qp').value, s = g('m_qstart').value, e = g('m_qend').value, a = g('m_qa').value;
  if (p === 'custom' && (!s || !e || s > e)) { toast('Tarih aralığını kontrol et', true); return; }
  act('/api/client/quota', {
    op: 'set', mac, address: addr, tcPreference: pref,
    period: p, periodStartDate: s, periodEndDate: e, action: a,
    amount: +g('m_qm').value || 0, unit: g('m_qu').value,
    throttleMbps: +g('m_qthr').value || 1,
  }, 'Kota kaydedildi');
}
function saveClientSchedule(mac, addr, pref) {
  const days = [...document.querySelectorAll('.m_day:checked')].map(el => el.value).join('');
  act('/api/client/schedule', {
    mac, address: addr, tcPreference: pref,
    enabled: g('m_sc_en').checked, mode: g('m_sc_mode').value,
    startTime: g('m_sc_start').value, endTime: g('m_sc_end').value,
    days, throttleMbps: +g('m_sc_thr').value || 1,
  }, 'Zaman planı kaydedildi');
}
function setSpeedUnit(u) {
  if (S.speedUnit === u) return;
  S.speedUnit = u;
  try { localStorage.setItem('pr_speed_unit', u); } catch (_) {}
  if (S.sheetMac) renderSheet();
  renderPage();
}

/* ==================== PAGE 3: WI-FI & GUEST ==================== */
function renderWifiPage(d) {
  const hs = d.hotspot || {};
  const pt = d.network?.portal || { enabled: false, mode: 'clickthrough', title: 'Misafir Wi-Fi Erişimi', message: '', sessionMinutes: 60, vouchers: [], bypassMacs: [] };
  const ns = d.network?.status || {};
  const clients = d.clients || [];
  const scanHtml = (() => {
    if (S.hsScanBusy) return '<div class="mut sm">Kanallar taranıyor…</div>';
    if (!S.hsScan) return '<div class="mut sm">Çevredeki yoğunluğu görmek için "Kanalları Tara" butonuna basın.</div>';
    const bw = +(g('hs_bw')?.value || 0);
    const chs = [...(S.hsScan.channels || [])].sort((a, b) => a.score - b.score).slice(0, 12);
    const maxScore = Math.max(1, ...chs.map(c => c.score || 1));
    return `
      <div class="row" style="gap:6px">
        ${S.hsScan.best24FreqMhz > 0 ? `<button class="m3-btn tonal sm" type="button" onclick="forceHotspotChannel(${S.hsScan.best24FreqMhz},${bw})">Önerilen 2.4G: ${S.hsScan.best24FreqMhz} MHz</button>` : ''}
        ${S.hsScan.best5FreqMhz > 0 ? `<button class="m3-btn tonal sm" type="button" onclick="forceHotspotChannel(${S.hsScan.best5FreqMhz},${bw})">Önerilen 5G: ${S.hsScan.best5FreqMhz} MHz</button>` : ''}
      </div>
      <div class="col-sm">
        ${chs.map(c => {
          const pct = Math.min(100, Math.round(((c.score || 0) / maxScore) * 100));
          const cls = pct >= 66 ? 'high' : (pct >= 33 ? 'mid' : 'low');
          return `<div class="ch-row">
            <span class="tnum" style="min-width:110px"><strong>K${c.channel}</strong> (${esc(c.band)})</span>
            <div class="ch-bar-wrap"><div class="ch-bar-fill ${cls}" style="width:${pct}%"></div></div>
            <span class="mut sm tnum" style="min-width:60px;text-align:right">${c.apCount} ağ</span>
            <button class="m3-btn tonal sm" type="button" onclick="forceHotspotChannel(${c.freqMhz},${bw})">Seç</button>
          </div>`;
        }).join('')}
      </div>`;
  })();

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">SoftAP Radyo &amp; Kanal Tarayıcı</h2><div class="mut sm">Bant/kanal zorlaması hotspot yeniden açıldığında uygulanır; parola değiştirilmez.</div></div>
      <span class="m3-pill pri">${esc(hs.securityLabel || 'SoftAP')}${hs.countryCode ? ` · ${esc(hs.countryCode)}` : ''}</span>
    </div>
    <div class="grid-3">
      <div class="stat-tile"><div class="m3-label">Ağ Adı (SSID)</div><div class="stat-value">${esc(hs.ssid || '—')}</div></div>
      <div class="stat-tile"><div class="m3-label">Canlı Radyo</div><div class="stat-value tnum" style="font-size:17px">${hs.activeFreqMhz > 0 ? `K${hs.activeChannel} (${hs.activeFreqMhz} MHz)` : esc(hs.bandLabel || '—')}</div><div class="stat-sub">${esc([hs.activeBandwidthLabel, hs.wifiStandardLabel].filter(Boolean).join(' · '))}</div></div>
      <div class="stat-tile"><div class="m3-label">Özellikler</div><div class="stat-value" style="font-size:17px">${hs.wifi6Enabled ? 'Wi-Fi 6' : 'Standart'}${hs.apClientIsolation ? ' · L2 İzole' : ''}</div><div class="stat-sub">${esc((hs.supportedFeatures || []).slice(0, 3).join(', '))}</div></div>
    </div>
    <div class="row" style="gap:8px">
      <div class="m3-connected-group">
        <button class="m3-cg-btn ${S.radioBandDraft === 'auto' ? 'active' : ''}" type="button" onclick="S.radioBandDraft='auto';renderPage()">Bant: Oto</button>
        <button class="m3-cg-btn ${S.radioBandDraft === 2 ? 'active' : ''}" type="button" onclick="S.radioBandDraft=2;renderPage()">2.4 GHz</button>
        <button class="m3-cg-btn ${S.radioBandDraft === 5 ? 'active' : ''}" type="button" onclick="S.radioBandDraft=5;renderPage()">5 GHz</button>
      </div>
      <select id="hs_bw" style="width:130px" onchange="S.radioBwDraft=+this.value||0">
        <option value="0" ${S.radioBwDraft === 0 ? 'selected' : ''}>Genişlik: Oto</option>
        <option value="20" ${S.radioBwDraft === 20 ? 'selected' : ''}>20 MHz</option>
        <option value="40" ${S.radioBwDraft === 40 ? 'selected' : ''}>40 MHz</option>
        <option value="80" ${S.radioBwDraft === 80 ? 'selected' : ''}>80 MHz</option>
      </select>
      <button class="m3-btn sm" type="button" onclick="applyHotspotBand()">Bandı Uygula</button>
      <button class="m3-btn tonal sm" type="button" onclick="scanHotspotChannels()" ${S.hsScanBusy ? 'disabled' : ''}>${ico('search', 'ico-sm')} Kanalları Tara</button>
      <button class="m3-btn outlined sm" type="button" onclick="forceHotspotChannel(null,0)">Kanalı Otomatik Yap</button>
    </div>
    ${scanHtml}
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Captive Portal &amp; Misafir Kodları</h2><div class="mut sm">Karşılama sayfası, süreli voucher kodları (:8088) ve manuel oturum izni</div></div>
      <span class="m3-pill ${ns.portalActive ? 'ok' : ''}">${ns.portalActive ? `Aktif · ${ns.portalSessionsCount || 0} oturum` : 'Pasif'}</span>
    </div>
    <label class="m3-switch-row">
      <span>Captive Portal etkin</span>
      <input id="pt_en" type="checkbox" ${pt.enabled ? 'checked' : ''}>
      <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
    </label>
    <div class="grid-3">
      <div class="field"><label for="pt_mode">Doğrulama Modu</label>
        <select id="pt_mode">
          <option value="clickthrough" ${pt.mode === 'clickthrough' ? 'selected' : ''}>Tek tık onay</option>
          <option value="voucher" ${pt.mode === 'voucher' ? 'selected' : ''}>Erişim kodu (Voucher)</option>
          <option value="both" ${pt.mode === 'both' ? 'selected' : ''}>Onay veya kod</option>
        </select>
      </div>
      <div class="field"><label for="pt_dur">Oturum Süresi (dk)</label><input id="pt_dur" type="number" min="5" max="43200" value="${pt.sessionMinutes || 60}"></div>
      <div class="field"><label for="pt_title">Portal Başlığı</label><input id="pt_title" type="text" value="${esc(pt.title || 'Misafir Wi-Fi Erişimi')}"></div>
    </div>
    <div class="field"><label for="pt_msg">Karşılama Mesajı</label><input id="pt_msg" type="text" value="${esc(pt.message || '')}" placeholder="Devam etmek için koşulları onaylayın veya erişim kodunuzu girin."></div>
    <div><button class="m3-btn" type="button" onclick="savePortal()">Portal Ayarlarını Kaydet</button></div>
    <div class="divider"></div>
    <div class="row between"><h3 class="m3-title-md">Erişim Kodları (${(pt.vouchers || []).length})</h3></div>
    <div class="table-wrap">
      <table class="m3-table">
        <thead><tr><th>Kod</th><th>Etiket</th><th>Süre</th><th>Hak</th><th></th></tr></thead>
        <tbody>
          ${(pt.vouchers || []).map(v => `<tr>
            <td><code class="inline">${esc(v.code)}</code></td>
            <td>${esc(v.label || 'Misafir')}</td>
            <td class="tnum">${v.durationMinutes} dk</td>
            <td class="tnum">${v.maxUses}</td>
            <td style="text-align:right;white-space:nowrap">
              <button class="m3-btn tonal sm" type="button" onclick="copyText('${esc(v.code)}','Kod kopyalandı')">${ico('copy', 'ico-sm')} Kopyala</button>
              <button class="m3-btn danger sm" type="button" onclick="removePortalVoucher('${esc(v.code)}')">Sil</button>
            </td>
          </tr>`).join('') || '<tr><td colspan="5" class="mut">Henüz erişim kodu yok.</td></tr>'}
        </tbody>
      </table>
    </div>
    <div class="grid-4">
      <input id="pt_vlbl" type="text" placeholder="Etiket (Misafir)">
      <input id="pt_vdur" type="number" min="1" value="60" placeholder="Süre (dk)">
      <input id="pt_vmax" type="number" min="1" value="1" placeholder="Kullanım hakkı">
      <button class="m3-btn tonal" type="button" onclick="genPortalVoucher()">+ Kod Üret</button>
    </div>
    <div class="divider"></div>
    <h3 class="m3-title-md">Manuel Oturum İzni Ver</h3>
    <div class="row">
      <select id="pt_gmac" class="grow">
        <option value="">Cihaz seç…</option>
        ${clients.map(c => `<option value="${esc(c.mac)}">${esc(c.displayName)} (${esc(c.mac)})</option>`).join('')}
      </select>
      <input id="pt_gdur" type="number" min="5" max="43200" value="60" style="width:120px" placeholder="Dk">
      <button class="m3-btn tonal" type="button" onclick="grantPortalSession()">İzin Ver</button>
    </div>
    ${(ns.portalSessions || []).length ? `
    <div class="m3-segmented-list">
      ${ns.portalSessions.map(s => `<div class="m3-list-item static">
        <span class="m3-item-body">
          <span class="m3-item-title tnum">${esc(s.mac)}</span>
          <span class="m3-item-sub tnum">${esc(s.ip || '')}${s.voucherCode ? ` · Kod: ${esc(s.voucherCode)}` : ''}</span>
        </span>
        <button class="m3-btn danger sm" type="button" onclick="act('/api/portal/session/revoke',{mac:'${esc(s.mac)}'},'Oturum kesildi')">Kes</button>
      </div>`).join('')}
    </div>` : ''}
  </section>`;
}

async function scanHotspotChannels() {
  S.hsScanBusy = true;
  renderPage();
  try {
    const r = await api('/api/hotspot/scan', {});
    S.hsScan = r;
    toast(`${(r.networks || []).length} ağ analiz edildi`);
  } catch (e) {
    toast(e.message, true);
  } finally {
    S.hsScanBusy = false;
    renderPage();
  }
}
function applyHotspotBand() {
  const band = S.radioBandDraft === 'auto' ? null : S.radioBandDraft;
  forceHotspotBand(band);
}
function forceHotspotBand(band) {
  act('/api/hotspot/radio', { band }, 'Hotspot bandı ayarlandı (hotspot yeniden açılınca geçerli)');
}
function forceHotspotChannel(freqMhz, bandwidthMhz) {
  act('/api/hotspot/radio', { freqMhz, bandwidthMhz: bandwidthMhz || 0 }, 'Hotspot kanalı ayarlandı (hotspot yeniden açılınca geçerli)');
}
function savePortal() {
  const cur = S.data?.network?.portal || {};
  act('/api/network/portal', {
    portal: {
      enabled: g('pt_en').checked, mode: g('pt_mode').value,
      title: g('pt_title').value.trim(), message: g('pt_msg').value.trim(),
      sessionMinutes: +g('pt_dur').value || 60,
      bypassMacs: cur.bypassMacs || [], vouchers: cur.vouchers || [],
    },
  }, 'Captive portal kaydedildi');
}
function genPortalVoucher() {
  const cur = S.data?.network?.portal || { enabled: false, mode: 'voucher', bypassMacs: [], vouchers: [] };
  const alpha = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let code = '';
  for (let i = 0; i < 8; i++) { if (i === 4) code += '-'; code += alpha[Math.floor(Math.random() * alpha.length)]; }
  const list = [...(cur.vouchers || []), {
    code, label: (g('pt_vlbl').value || '').trim() || 'Misafir',
    durationMinutes: +g('pt_vdur').value || 60, maxUses: +g('pt_vmax').value || 1, enabled: true,
  }];
  act('/api/network/portal', { portal: { ...cur, vouchers: list } }, `Kod üretildi: ${code}`);
}
async function quickVoucherFromOverview() {
  const cur = S.data?.network?.portal || { enabled: false, mode: 'voucher', bypassMacs: [], vouchers: [] };
  const alpha = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let code = '';
  for (let i = 0; i < 8; i++) { if (i === 4) code += '-'; code += alpha[Math.floor(Math.random() * alpha.length)]; }
  const list = [...(cur.vouchers || []), { code, label: 'Hızlı Misafir', durationMinutes: 60, maxUses: 1, enabled: true }];
  const r = await act('/api/network/portal', { portal: { ...cur, vouchers: list } }, `Misafir kodu: ${code}`);
  if (r) copyText(code, `Misafir kodu kopyalandı: ${code}`);
}
function removePortalVoucher(code) {
  const cur = S.data?.network?.portal || {};
  act('/api/network/portal', { portal: { ...cur, vouchers: (cur.vouchers || []).filter(v => v.code !== code) } }, 'Kod silindi');
}
function grantPortalSession() {
  const mac = g('pt_gmac')?.value || '';
  if (!mac) { toast('Cihaz seçin', true); return; }
  act('/api/portal/session/grant', { mac, durationMinutes: +g('pt_gdur')?.value || 60 }, 'Portal oturumu açıldı');
}

/* ==================== PAGE 4: DNS & SECURITY ==================== */
function getHotspotDnsMode(net) {
  if (net?.dns?.filter?.enabled) return 'adblock';
  if (net?.dns?.enabled) return 'custom';
  return 'default';
}
function setHotspotDnsMode(mode) {
  S.dnsDraftMode = mode;
  renderPage();
}
function discardDnsDraft() {
  S.dnsDraftMode = null;
  renderPage();
}
async function saveDnsSection() {
  const net = S.data?.network || {};
  const mode = S.dnsDraftMode || getHotspotDnsMode(net);
  const dns = {
    enabled: mode === 'custom',
    server: g('dns_srv')?.value.trim() || net.dns?.server || '1.1.1.1',
    enforce: g('dns_enf') ? g('dns_enf').checked : (net.dns?.enforce !== false),
    filter: {
      ...(net.dns?.filter || {}),
      enabled: mode === 'adblock',
      upstreamMode: g('df_mode')?.value || net.dns?.filter?.upstreamMode || 'udp',
      upstreamUrl: g('df_url')?.value.trim() ?? (net.dns?.filter?.upstreamUrl || ''),
      categories: g('df_en_marker') ? [...document.querySelectorAll('.df_cat:checked')].map(el => el.value) : (net.dns?.filter?.categories || ['ads', 'malware']),
      customBlock: g('df_blk') ? parseDomainLines(g('df_blk').value) : (net.dns?.filter?.customBlock || []),
      customAllow: g('df_alw') ? parseDomainLines(g('df_alw').value) : (net.dns?.filter?.customAllow || []),
      localRecords: g('df_loc') ? parseLocalRecordLines(g('df_loc').value) : (net.dns?.filter?.localRecords || []),
      autoRouterLan: g('df_lan') ? g('df_lan').checked : (net.dns?.filter?.autoRouterLan !== false),
    },
  };
  const r = await act('/api/network', { dns }, 'DNS ayarları kaydedildi');
  if (r) {
    S.dnsDraftMode = null;
    renderPage();
  }
}
async function quickDnsDomainRule(domain, listType) {
  const net = S.data?.network;
  if (!net) return;
  const f = { ...(net.dns?.filter || {}) };
  const blk = new Set(f.customBlock || []);
  const alw = new Set(f.customAllow || []);
  if (listType === 'block') { blk.add(domain); alw.delete(domain); }
  else { alw.add(domain); blk.delete(domain); }
  f.customBlock = [...blk];
  f.customAllow = [...alw];
  await act('/api/network', { dns: { ...net.dns, filter: f } }, `${domain} ${listType === 'block' ? 'engellendi' : 'izin verildi'}`);
}
function renderDnsLogRows() {
  if (!S.dnsLog) return '<tr><td colspan="5" class="mut">Sorgular yükleniyor…</td></tr>';
  if (!S.dnsLog.ok) return `<tr><td colspan="5" class="err-text">${esc(S.dnsLog.error || 'Okunamadı')}</td></tr>`;
  const q = (S.dnsLogQuery || '').trim().toLowerCase();
  const list = (S.dnsLog.entries || []).filter(e =>
    (S.dnsLogAction === 'all' || e.action === S.dnsLogAction) &&
    (!q || (e.domain || '').toLowerCase().includes(q) || (e.clientName || e.clientIp || '').toLowerCase().includes(q))
  ).slice(0, 60);
  if (!list.length) return '<tr><td colspan="5" class="mut">Filtreye uyan DNS sorgusu yok.</td></tr>';
  return list.map(e => {
    const cls = e.action === 'blocked' ? 'err' : (e.action === 'local' ? 'warn' : (e.action === 'cached' ? 'pri' : 'ok'));
    return `<tr>
      <td><span class="m3-pill ${cls}">${esc(e.action)}</span></td>
      <td class="mono" style="word-break:break-all">${esc(e.domain)} <span class="mut">(${esc(e.qtype)})</span></td>
      <td class="mut sm">${esc(e.clientName || e.clientIp)}</td>
      <td class="tnum mut sm">${e.latencyMs || 0} ms</td>
      <td style="text-align:right;white-space:nowrap">
        ${e.action === 'blocked'
          ? `<button class="m3-btn tonal sm" type="button" onclick="quickDnsDomainRule('${esc(e.domain)}','allow')">İzin ver</button>`
          : `<button class="m3-btn danger sm" type="button" onclick="quickDnsDomainRule('${esc(e.domain)}','block')">Engelle</button>`}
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
  const dnsDirty = S.dnsDraftMode !== null && S.dnsDraftMode !== serverMode;
  const catDefs = [['ads', 'Reklam & İzleyici'], ['malware', 'Zararlı / Madenci'], ['adult', 'Yetişkin'], ['social', 'Sosyal Medya'], ['gambling', 'Bahis']];
  const locTxt = (df.localRecords || []).map(r => `${r.domain} ${r.ipv4}`).join('\n');
  const clients = d.clients || [];
  const unk = !!d.unknownClientBlock;
  const dnsLogRows = renderDnsLogRows();

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Hotspot DNS &amp; AdBlock</h2><div class="mut sm">Modu seçin, ayarları düzenleyin ve Kaydet ile tek seferde uygulayın</div></div>
      <div class="row" style="gap:6px">
        ${dnsDirty ? `<span class="m3-pill warn">Kaydedilmemiş</span>` : ''}
        <span class="m3-pill ${serverMode === 'default' ? '' : 'ok'}">${serverMode === 'adblock' ? `Aktif: AdBlock · ${ns.dnsFilterRulesCount || 0} kural` : (serverMode === 'custom' ? `Aktif: Özel DNS · ${esc(net.dns?.server || '')}` : 'Aktif: Varsayılan')}</span>
      </div>
    </div>
    <div class="m3-connected-group full">
      <button class="m3-cg-btn ${mode === 'default' ? 'active' : ''}" type="button" onclick="setHotspotDnsMode('default')">Varsayılan</button>
      <button class="m3-cg-btn ${mode === 'custom' ? 'active' : ''}" type="button" onclick="setHotspotDnsMode('custom')">Özel DNS</button>
      <button class="m3-cg-btn ${mode === 'adblock' ? 'active' : ''}" type="button" onclick="setHotspotDnsMode('adblock')">AdBlock (:5354)</button>
    </div>
    ${mode === 'custom' ? `
      <div class="row">
        <input id="dns_srv" type="text" value="${esc(net.dns?.server || '1.1.1.1')}" placeholder="Örn: 1.1.1.1" class="grow">
        <button class="m3-btn tonal sm" type="button" onclick="testDns()">Test Et</button>
      </div>
      <div class="row" style="gap:6px">
        <button class="m3-btn outlined sm" type="button" onclick="g('dns_srv').value='1.1.1.1'">Cloudflare</button>
        <button class="m3-btn outlined sm" type="button" onclick="g('dns_srv').value='8.8.8.8'">Google</button>
        <button class="m3-btn outlined sm" type="button" onclick="g('dns_srv').value='9.9.9.9'">Quad9</button>
        <button class="m3-btn outlined sm" type="button" onclick="g('dns_srv').value='94.140.14.14'">AdGuard</button>
      </div>
      <div id="dns_test_out" class="mut sm"></div>
    ` : ''}
    ${mode === 'adblock' ? `
      <span id="df_en_marker" class="hidden"></span>
      <div class="row">
        <select id="df_mode" style="width:170px">
          <option value="udp" ${!df.upstreamMode || df.upstreamMode === 'udp' ? 'selected' : ''}>Standart UDP</option>
          <option value="dot" ${df.upstreamMode === 'dot' ? 'selected' : ''}>DoT (TLS 853)</option>
          <option value="doh" ${df.upstreamMode === 'doh' ? 'selected' : ''}>DoH (HTTPS)</option>
        </select>
        <input id="df_url" type="text" value="${esc(df.upstreamUrl || '')}" placeholder="https://cloudflare-dns.com/dns-query veya 1.1.1.1" class="grow">
      </div>
      <div class="row" style="gap:6px">${catDefs.map(([k, lbl]) => `<label class="check-chip"><input class="df_cat" type="checkbox" value="${k}" ${(df.categories || []).includes(k) ? 'checked' : ''}>${lbl}</label>`).join('')}</div>
      <div class="grid-2">
        <div class="field"><label for="df_blk">Özel engel listesi</label><textarea id="df_blk" rows="3" placeholder="ornek-reklam.com">${esc((df.customBlock || []).join('\n'))}</textarea></div>
        <div class="field"><label for="df_alw">İzin listesi (allowlist)</label><textarea id="df_alw" rows="3" placeholder="izinli.ornek.com">${esc((df.customAllow || []).join('\n'))}</textarea></div>
      </div>
      <label class="m3-switch-row">
        <span>router.lan → hotspot geçidine otomatik çöz</span>
        <input id="df_lan" type="checkbox" ${df.autoRouterLan !== false ? 'checked' : ''}>
        <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
      </label>
      <div class="field"><label for="df_loc">Özel yerel kayıtlar (domain IPv4)</label><textarea id="df_loc" rows="2" placeholder="nas.lan 10.65.176.50">${esc(locTxt)}</textarea></div>
    ` : ''}
    ${mode !== 'default' ? `
      <label class="m3-switch-row">
        <span>DoT (853) ve IPv6 DNS (53) atlamalarını engelle</span>
        <input id="dns_enf" type="checkbox" ${net.dns?.enforce !== false ? 'checked' : ''}>
        <span class="m3-switch-track"><span class="m3-switch-thumb"></span></span>
      </label>
    ` : ''}
    <div class="row">
      <button class="m3-btn" type="button" onclick="saveDnsSection()">DNS Ayarlarını Kaydet</button>
      ${dnsDirty ? `<button class="m3-btn text" type="button" onclick="discardDnsDraft()">Vazgeç</button>` : ''}
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div>
        <h2 class="m3-title-lg">DNS Sorgu Günlüğü</h2>
        <div class="mut sm tnum">${S.dnsLog?.ok ? `Toplam ${S.dnsLog.totalQueries || 0} · Engellenen ${S.dnsLog.blockedQueries || 0} · Yerel ${S.dnsLog.localQueries || 0} · Önbellek ${S.dnsLog.cachedQueries || 0}` : 'AdGuard Home tarzı tek tık engelleme/izin verme'}</div>
      </div>
      <div class="row">
        <button class="m3-btn tonal sm" type="button" onclick="loadDnsLog()" ${S.dnsLogBusy ? 'disabled' : ''}>${ico('refresh', 'ico-sm')} Yenile</button>
        <button class="m3-btn danger sm" type="button" onclick="clearDnsLog()">Temizle</button>
      </div>
    </div>
    <div class="row">
      <div class="search-box grow">
        ${ico('search')}
        <input type="text" value="${esc(S.dnsLogQuery)}" placeholder="Alan adı veya cihaz ara…" oninput="onDnsLogSearch(this.value)">
      </div>
      <div class="m3-connected-group">
        <button class="m3-cg-btn ${S.dnsLogAction === 'all' ? 'active' : ''}" type="button" onclick="S.dnsLogAction='all';renderPage()">Tümü</button>
        <button class="m3-cg-btn ${S.dnsLogAction === 'blocked' ? 'active' : ''}" type="button" onclick="S.dnsLogAction='blocked';renderPage()">Engellenen</button>
        <button class="m3-cg-btn ${S.dnsLogAction === 'local' ? 'active' : ''}" type="button" onclick="S.dnsLogAction='local';renderPage()">Yerel</button>
        <button class="m3-cg-btn ${S.dnsLogAction === 'cached' ? 'active' : ''}" type="button" onclick="S.dnsLogAction='cached';renderPage()">Önbellek</button>
      </div>
    </div>
    <div class="table-wrap">
      <table class="m3-table">
        <thead><tr><th>Durum</th><th>Alan Adı</th><th>İstemci</th><th>Süre</th><th></th></tr></thead>
        <tbody id="dns_log_tbody">${dnsLogRows}</tbody>
      </table>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Güvenlik Duvarı &amp; İzolasyon</h2><div class="mut sm">İstemci-istemci izolasyon, IPv6 koruması, SYN flood ve özel kurallar</div></div>
      <div class="row">
        <span class="m3-pill ${ns.isolationApplied ? 'ok' : ''}">İzolasyon: ${ns.isolationApplied ? 'Açık' : 'Kapalı'}</span>
        <span class="m3-pill ${ns.ipv6BlockedApplied ? 'warn' : ''}">IPv6: ${ns.ipv6BlockedApplied ? 'Engelli' : 'Açık'}</span>
      </div>
    </div>
    <div class="col-sm">
      <label class="m3-switch-row"><span>İstemciler arası L3 izolasyonu</span><input id="fw_iso" type="checkbox" ${fw.clientIsolation ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
      <label class="m3-switch-row"><span>Yönlendirici portlarına erişimi kısıtla</span><input id="fw_rtr" type="checkbox" ${fw.blockRouterAccess ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
      <label class="m3-switch-row"><span>Hotspot IPv6 trafiğini engelle</span><input id="fw_v6" type="checkbox" ${fw.blockIpv6 ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
      <label class="m3-switch-row"><span>Yerel web paneline (${esc(fw.webPanelPort || 8080)}) izin ver</span><input id="fw_web" type="checkbox" ${fw.allowWebPanel !== false ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
      <label class="m3-switch-row"><span>SYN flood koruması (PR_SYN_FLOOD)</span><input id="fw_syn" type="checkbox" ${fw.synFloodProtection ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
      <label class="m3-switch-row"><span>Allowlist modu (yalnızca DNS ve izinli kurallar)</span><input id="fw_alw" type="checkbox" ${fw.allowlistMode ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    </div>
    <div class="grid-3">
      <div class="field"><label for="fw_syn_r">SYN Hız (pkt/sn)</label><input id="fw_syn_r" type="number" min="5" max="500" value="${fw.synRatePerSec || 25}"></div>
      <div class="field"><label for="fw_syn_b">SYN Burst</label><input id="fw_syn_b" type="number" min="10" max="1000" value="${fw.synBurst || 50}"></div>
      <div class="field"><label for="fw_ports">Engelli Portlar</label><input id="fw_ports" type="text" value="${esc((fw.blockedPorts || []).join(', '))}" placeholder="445, 3389"></div>
    </div>
    <div><button class="m3-btn" type="button" onclick="saveFirewall()">Güvenlik Duvarını Kaydet</button></div>
    <div class="divider"></div>
    <h3 class="m3-title-md">Özel Kurallar (${(fw.rules || []).length})</h3>
    <div class="m3-segmented-list">
      ${(fw.rules || []).map((r, i) => `<div class="m3-list-item static">
        <span class="m3-item-body">
          <span class="m3-item-title">${esc(r.action === 'accept' ? 'İzin ver' : 'Engelle')} ${esc(r.name || '')}</span>
          <span class="m3-item-sub tnum">${esc(r.mac || 'Tümü')} → ${esc(r.dest || 'herhangi')} ${esc((r.protocol || 'any').toUpperCase())}${r.port ? `:${esc(r.port)}` : ''}</span>
        </span>
        <button class="m3-btn tonal sm" type="button" onclick="toggleFwRule(${i})">${r.enabled ? 'Açık' : 'Kapalı'}</button>
        <button class="m3-btn danger sm" type="button" onclick="removeFwRule(${i})">Sil</button>
      </div>`).join('') || '<div class="mut sm">Özel kural yok.</div>'}
    </div>
    <div class="grid-3">
      <input id="fwr_name" type="text" placeholder="Kural adı">
      <select id="fwr_act"><option value="drop">Engelle</option><option value="accept">İzin ver</option></select>
      <select id="fwr_proto"><option value="tcp">TCP</option><option value="udp">UDP</option><option value="both">TCP + UDP</option><option value="icmp">ICMP</option><option value="any">Herhangi</option></select>
      <select id="fwr_mac"><option value="">Tüm cihazlar</option>${clients.map(c => `<option value="${esc(c.mac)}">${esc(c.displayName)}</option>`).join('')}</select>
      <input id="fwr_dest" type="text" placeholder="Hedef IP / CIDR">
      <input id="fwr_port" type="text" placeholder="Port / 8000:8080">
    </div>
    <div><button class="m3-btn tonal sm" type="button" onclick="addFwRule()">+ Kural Ekle</button></div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Bilinmeyen Cihaz Politikası</h2><div class="mut sm">İlk kez bağlanan MAC adreslerini pocketd arka planda algılar</div></div>
      <span class="m3-pill ${unk ? 'warn' : ''}">${unk ? 'Otomatik Engel' : 'Sadece Bildir'}</span>
    </div>
    <div><button class="m3-btn ${unk ? 'tonal' : 'danger'}" type="button" onclick="act('/api/unknown-block',{enabled:${!unk}})">${unk ? 'Otomatik Engellemeyi Kapat' : 'Otomatik Engellemeyi Aç'}</button></div>
    ${(d.unknownEvents || []).length ? `<div class="m3-segmented-list">${[...d.unknownEvents].slice(-5).reverse().map(ev => `<div class="m3-list-item static">
      <span class="m3-item-body"><span class="m3-item-title tnum">${esc(ev.mac)} · ${esc(ev.ip)}</span><span class="m3-item-sub">${esc(formatRelativeLastSeen(ev.seenAtMillis))}</span></span>
      <span class="m3-pill ${ev.blocked ? 'err' : 'warn'}">${ev.blocked ? 'Engellendi' : 'Algılandı'}</span>
    </div>`).join('')}</div>` : ''}
  </section>`;
}

async function testDns() {
  const srv = g('dns_srv')?.value.trim() || '';
  if (!srv) { toast('DNS sunucusu gir', true); return; }
  const out = g('dns_test_out');
  if (out) out.textContent = 'Test ediliyor…';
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
  S.dnsLogBusy = true;
  renderPage();
  try { S.dnsLog = await api('/api/dns/queries'); }
  catch (e) { S.dnsLog = { ok: false, entries: [], error: e.message }; }
  finally { S.dnsLogBusy = false; renderPage(); }
}
async function clearDnsLog() {
  await act('/api/dns/queries/clear', {}, 'DNS günlüğü temizlendi');
  await loadDnsLog();
}
function saveFirewall() {
  act('/api/network', {
    firewall: {
      clientIsolation: g('fw_iso').checked,
      blockRouterAccess: g('fw_rtr').checked,
      blockIpv6: g('fw_v6').checked,
      allowWebPanel: g('fw_web').checked,
      synFloodProtection: g('fw_syn').checked,
      synRatePerSec: +g('fw_syn_r').value || 25,
      synBurst: +g('fw_syn_b').value || 50,
      allowlistMode: g('fw_alw').checked,
      blockedPorts: g('fw_ports').value.trim(),
    },
  }, 'Güvenlik duvarı kaydedildi');
}
function addFwRule() {
  const fw = S.data?.network?.firewall || {};
  const proto = g('fwr_proto').value;
  const port = g('fwr_port')?.value.trim() || '';
  const dest = g('fwr_dest')?.value.trim() || '';
  const mac = g('fwr_mac').value;
  if (!mac && !dest && !port && proto === 'any') { toast('En az bir seçici girin', true); return; }
  const rules = [...(fw.rules || []), { enabled: true, name: g('fwr_name').value.trim(), mac, action: g('fwr_act').value, protocol: proto, dest, port: (proto === 'tcp' || proto === 'udp' || proto === 'both') ? port : '' }];
  act('/api/client/firewall', { firewall: { ...fw, rules } }, 'Kural eklendi');
}
function toggleFwRule(i) {
  const fw = S.data?.network?.firewall || {};
  const rules = (fw.rules || []).map((r, idx) => idx === i ? { ...r, enabled: !r.enabled } : r);
  act('/api/client/firewall', { firewall: { ...fw, rules } }, 'Kural güncellendi');
}
function removeFwRule(i) {
  const fw = S.data?.network?.firewall || {};
  act('/api/client/firewall', { firewall: { ...fw, rules: (fw.rules || []).filter((_, idx) => idx !== i) } }, 'Kural silindi');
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
  const wanKindLabel = { cellular: 'Mobil', wifi: 'Wi-Fi', usb: 'USB/Eth', other: 'Diğer' };
  const clients = d.clients || [];

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">WAN İnternet Kaynağı &amp; Failover</h2><div class="mut sm">Çıkış arayüzü seçimi ve watchdog tabanlı otomatik yedekleme</div></div>
      <span class="m3-pill ${ns.wanFailoverActive ? 'warn' : (ns.wanApplied ? 'ok' : '')}">${esc(ns.wanInterface || ns.wanDefaultInterface || 'Otomatik')}${ns.wanLatencyMs > 0 ? ` · ${ns.wanLatencyMs} ms` : ''}</span>
    </div>
    <div class="grid-2">
      <div class="field"><label for="wan_mode">Mod</label>
        <select id="wan_mode">
          <option value="auto" ${!wan.mode || wan.mode === 'auto' ? 'selected' : ''}>Otomatik (Android)</option>
          <option value="cellular" ${wan.mode === 'cellular' ? 'selected' : ''}>Mobil veri</option>
          <option value="wifi" ${wan.mode === 'wifi' ? 'selected' : ''}>Wi-Fi</option>
          <option value="usb" ${wan.mode === 'usb' ? 'selected' : ''}>USB / Ethernet</option>
          <option value="custom" ${wan.mode === 'custom' ? 'selected' : ''}>Özel arayüz</option>
        </select>
      </div>
      <div class="field"><label for="wan_if">Arayüz</label>
        <select id="wan_if">
          <option value="" ${!wan.interface ? 'selected' : ''}>Otomatik seç</option>
          ${wanAvail.map(w => `<option value="${esc(w.name)}" ${wan.interface === w.name ? 'selected' : ''}>${esc(w.name)} (${esc(wanKindLabel[w.kind] || w.kind)}${w.ipv4 ? ` · ${esc(w.ipv4)}` : ''})</option>`).join('')}
        </select>
      </div>
    </div>
    <label class="m3-switch-row"><span>Seçilen kaynak koparsa otomatik kaynağa dön</span><input id="wan_fb" type="checkbox" ${wan.fallbackToAuto !== false ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <label class="m3-switch-row"><span>Otomatik WAN Failover &amp; Watchdog</span><input id="wan_fo" type="checkbox" ${wan.failoverEnabled ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div class="grid-4">
      <select id="wan_bk">
        <option value="cellular" ${!wan.backupMode || wan.backupMode === 'cellular' ? 'selected' : ''}>Yedek: Mobil</option>
        <option value="wifi" ${wan.backupMode === 'wifi' ? 'selected' : ''}>Yedek: Wi-Fi</option>
        <option value="usb" ${wan.backupMode === 'usb' ? 'selected' : ''}>Yedek: USB/Eth</option>
        <option value="auto" ${wan.backupMode === 'auto' ? 'selected' : ''}>Yedek: Oto</option>
      </select>
      <input id="wan_wh" type="text" value="${esc(wan.watchdogHost || '1.1.1.1')}" placeholder="Ping hedefi">
      <input id="wan_ci" type="number" min="5" max="120" value="${wan.checkIntervalSec || 15}" placeholder="Aralık (sn)">
      <input id="wan_ft" type="number" min="1" max="10" value="${wan.failThreshold || 3}" placeholder="Hata eşiği">
    </div>
    <div><button class="m3-btn" type="button" onclick="saveWan()">WAN Ayarlarını Kaydet</button></div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">VPN Tüneli &amp; Kill-Switch</h2><div class="mut sm">Hotspot trafiğini aktif VPN arayüzünden geçir</div></div>
      <span class="m3-pill ${ns.vpnApplied ? 'ok' : (ns.vpnKillSwitchActive ? 'err' : '')}">${ns.vpnApplied ? esc(ns.vpnInterface || 'Aktif') : (ns.vpnKillSwitchActive ? 'Kill-Switch' : 'Pasif')}</span>
    </div>
    <label class="m3-switch-row"><span>VPN yönlendirmesini etkinleştir</span><input id="vpn_en" type="checkbox" ${vpn.enabled ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div class="grid-2">
      <select id="vpn_if">
        <option value="" ${!vpn.interface ? 'selected' : ''}>Otomatik (${vpnAvail.length ? esc(vpnAvail.join(', ')) : 'aktif VPN yok'})</option>
        ${[...new Set([...vpnAvail, ...(vpn.interface ? [vpn.interface] : [])])].map(iface => `<option value="${esc(iface)}" ${vpn.interface === iface ? 'selected' : ''}>${esc(iface)}</option>`).join('')}
      </select>
      <select id="vpn_mode">
        <option value="all" ${vpn.mode !== 'selected' ? 'selected' : ''}>Tüm hotspot cihazları</option>
        <option value="selected" ${vpn.mode === 'selected' ? 'selected' : ''}>Yalnızca seçili cihazlar</option>
      </select>
    </div>
    <label class="m3-switch-row"><span>Kill-Switch (VPN koparsa sızıntıyı önle)</span><input id="vpn_ks" type="checkbox" ${vpn.killSwitch ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div><button class="m3-btn tonal" type="button" onclick="saveVpnRouting()">VPN Yönlendirmeyi Kaydet</button></div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Dahili WireGuard &amp; OpenVPN</h2><div class="mut sm">Çekirdek WireGuard (istemci/sunucu) — CSRF korumalı anahtar üretimi</div></div>
      <span class="m3-pill ${ns.wgActive ? 'ok' : (ns.wgKernelSupported ? 'pri' : 'err')}">${ns.wgActive ? esc((ns.wgInterface || 'wgpr0') + ' aktif') : (ns.wgKernelSupported ? 'Çekirdek WG ✓' : 'WG Yok')}</span>
    </div>
    <div class="grid-3">
      <select id="wg_role">
        <option value="client" ${wg.role !== 'server' ? 'selected' : ''}>İstemci (.conf)</option>
        <option value="server" ${wg.role === 'server' ? 'selected' : ''}>Sunucu (Uzaktan Erişim)</option>
      </select>
      <input id="wg_addr" type="text" value="${esc(wg.address || '')}" placeholder="10.66.0.1/24">
      <input id="wg_port" type="number" min="0" max="65535" value="${wg.listenPort || 51820}" placeholder="UDP Port">
    </div>
    <label class="m3-switch-row"><span>İstemci modunda hotspot trafiğini otomatik yönlendir</span><input id="wg_auto" type="checkbox" ${wg.autoRouteHotspot !== false ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div class="field"><label for="wg_conf">İstemci .conf içe aktar</label><textarea id="wg_conf" rows="4" class="mono" placeholder="[Interface]&#10;PrivateKey = ...&#10;Address = 10.66.0.2/24"></textarea></div>
    <div class="row">
      <button class="m3-btn tonal sm" type="button" onclick="importWgConf()">.conf İçe Aktar</button>
      <button class="m3-btn tonal sm" type="button" onclick="wgKeygenServer()">Sunucu Anahtarı Üret</button>
      <button class="m3-btn sm" type="button" onclick="toggleWg(true)">Kaydet / Aç</button>
      <button class="m3-btn danger sm" type="button" onclick="toggleWg(false)">Kapat</button>
    </div>
    ${ns.wgPublicKey ? `<div class="mut sm" style="word-break:break-all">Açık anahtar: <code class="inline">${esc(ns.wgPublicKey)}</code></div>` : ''}
    <div class="divider"></div>
    <h3 class="m3-title-md">Sunucu Eşleri (${(wg.peers || []).length})</h3>
    <div class="m3-segmented-list">
      ${(wg.peers || []).map((p, i) => {
        const st = (ns.wgPeers || []).find(x => x.publicKey === p.publicKey) || {};
        return `<div class="m3-list-item static">
          <span class="m3-item-body"><span class="m3-item-title">${esc(p.name || p.publicKey.slice(0, 12) + '…')}</span><span class="m3-item-sub tnum">${esc((p.allowedIps || []).join(', '))}${(st.rxBytes || st.txBytes) ? ` · ↓ ${fmtB(st.rxBytes)} / ↑ ${fmtB(st.txBytes)}` : ''}</span></span>
          <button class="m3-btn danger sm" type="button" onclick="removeWgPeer(${i})">Sil</button>
        </div>`;
      }).join('') || '<div class="mut sm">Henüz eş tanımlı değil.</div>'}
    </div>
    <div class="grid-3">
      <input id="wg_pname" type="text" placeholder="Cihaz adı">
      <input id="wg_pip" type="text" value="10.66.0.2/32" placeholder="İstemci CIDR">
      <input id="wg_ep" type="text" placeholder="Endpoint (host:51820)">
    </div>
    <div><button class="m3-btn tonal sm" type="button" onclick="addWgPeer()">+ Eş Ekle &amp; .conf Üret</button></div>
    ${S.wgOutConf ? `<div class="field"><label>Üretilen İstemci Yapılandırması</label><textarea rows="6" readonly class="mono">${esc(S.wgOutConf)}</textarea><button class="m3-btn tonal sm" type="button" onclick="copyText(S.wgOutConf,'.conf kopyalandı')">${ico('copy', 'ico-sm')} Kopyala</button></div>` : ''}
    <div class="divider"></div>
    <h3 class="m3-title-md">OpenVPN (.ovpn) · ${ns.openvpnBinaryAvailable ? 'Binary kurulu' : 'Binary yok'}</h3>
    <input id="ovpn_name" type="text" value="${esc(net.openvpn?.profileName || 'profile.ovpn')}" placeholder="Profil adı">
    <textarea id="ovpn_txt" rows="3" class="mono" placeholder=".ovpn içeriğini yapıştır"></textarea>
    <div><button class="m3-btn tonal sm" type="button" onclick="saveOvpn()">.ovpn Kaydet</button></div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">DHCP Sunucusu &amp; Aktif Kiralar</h2><div class="mut sm">Sabit IP rezervasyonları ve özel havuz</div></div>
      <span class="m3-pill ${ns.dhcpServerActive ? 'ok' : ''}">${ns.dhcpServerActive ? 'Aktif' : 'Pasif'} · ${(ns.dhcpLeases || []).length} kira</span>
    </div>
    <label class="m3-switch-row"><span>Yerel DHCP sunucusunu etkinleştir</span><input id="dh_en" type="checkbox" ${dh.enabled ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div class="grid-4">
      <select id="dh_mode"><option value="reservations" ${dh.mode !== 'full' ? 'selected' : ''}>Yalnızca rezervasyonlar</option><option value="full" ${dh.mode === 'full' ? 'selected' : ''}>Tam havuz</option></select>
      <input id="dh_ls" type="number" min="300" max="86400" value="${dh.leaseSeconds || 3600}" placeholder="Kira (sn)">
      <input id="dh_sub" type="text" value="${esc(dh.customSubnet || '')}" placeholder="192.168.50.1/24">
      <input id="dh_dns" type="text" value="${esc(dh.dnsServer || '')}" placeholder="DNS IPv4">
      <input id="dh_ps" type="text" value="${esc(dh.poolStart || '')}" placeholder="Havuz başlangıç">
      <input id="dh_pe" type="text" value="${esc(dh.poolEnd || '')}" placeholder="Havuz bitiş">
    </div>
    <div><button class="m3-btn tonal sm" type="button" onclick="saveDhcp()">DHCP Kaydet</button></div>
    <div class="divider"></div>
    <h3 class="m3-title-md">Rezervasyonlar (${(dh.reservations || []).length})</h3>
    <div class="m3-segmented-list">
      ${(dh.reservations || []).map((r, i) => `<div class="m3-list-item static">
        <span class="m3-item-body"><span class="m3-item-title">${esc(r.hostname || r.mac)}</span><span class="m3-item-sub tnum">${esc(r.mac)} → ${esc(r.ipv4)}</span></span>
        <button class="m3-btn danger sm" type="button" onclick="removeDhcpRes(${i})">Sil</button>
      </div>`).join('') || '<div class="mut sm">Rezervasyon yok.</div>'}
    </div>
    <div class="grid-4">
      <input id="dh_rmac" type="text" placeholder="MAC">
      <input id="dh_rip" type="text" placeholder="Sabit IPv4">
      <input id="dh_rhost" type="text" placeholder="Cihaz adı">
      <button class="m3-btn tonal" type="button" onclick="addDhcpRes()">+ Ekle</button>
    </div>
    <div class="divider"></div>
    <h3 class="m3-title-md">Aktif Kiralar</h3>
    <div class="table-wrap"><table class="m3-table"><thead><tr><th>Cihaz</th><th>MAC</th><th>IPv4</th></tr></thead><tbody>
      ${(ns.dhcpLeases || []).map(l => `<tr><td>${esc(l.hostname || l.mac)}</td><td class="mono">${esc(l.mac)}</td><td><span class="m3-pill ok tnum">${esc(l.ipv4)}</span></td></tr>`).join('') || '<tr><td colspan="3" class="mut">Aktif kira yok.</td></tr>'}
    </tbody></table></div>
  </section>

  <section class="grid-2">
    <div class="m3-card">
      <div class="m3-card-header"><h2 class="m3-title-md">Port Yönlendirme (DNAT)</h2><span class="m3-pill ${ns.portForwardsApplied > 0 ? 'ok' : ''}">${ns.portForwardsApplied || 0} aktif</span></div>
      <div class="m3-segmented-list">
        ${(net.portForwards || []).map((r, i) => `<div class="m3-list-item static">
          <span class="m3-item-body"><span class="m3-item-title">${esc(r.name || r.protocol.toUpperCase())}</span><span class="m3-item-sub tnum">${esc(r.protocol.toUpperCase())} ${r.externalPort} → ${esc(r.targetMac || r.targetIp)}:${r.targetPort}</span></span>
          <button class="m3-btn tonal sm" type="button" onclick="togglePortForward(${i})">${r.enabled ? 'Açık' : 'Kapalı'}</button>
          <button class="m3-btn danger sm" type="button" onclick="removePortForward(${i})">Sil</button>
        </div>`).join('') || '<div class="mut sm">Kural yok.</div>'}
      </div>
      <div class="grid-2">
        <input id="pf_name" type="text" placeholder="Ad">
        <select id="pf_proto"><option value="tcp">TCP</option><option value="udp">UDP</option><option value="both">TCP + UDP</option></select>
        <input id="pf_ext" type="number" min="1" max="65535" placeholder="Dış port">
        <input id="pf_tgt" type="number" min="1" max="65535" placeholder="Hedef port">
        <select id="pf_mac"><option value="">MAC seç</option>${clients.map(c => `<option value="${esc(c.mac)}">${esc(c.displayName)}</option>`).join('')}</select>
        <input id="pf_ip" type="text" placeholder="veya IPv4">
        <input id="pf_src" type="text" placeholder="Kaynak arayüz (ops.)">
      </div>
      <div><button class="m3-btn tonal sm" type="button" onclick="addPortForward()">+ Port Kuralı Ekle</button></div>
    </div>

    <div class="m3-card">
      <div class="m3-card-header"><h2 class="m3-title-md">Statik Rotalar</h2><span class="m3-pill ${ns.staticRoutesApplied > 0 ? 'ok' : ''}">${ns.staticRoutesApplied || 0} aktif</span></div>
      <div class="m3-segmented-list">
        ${(net.staticRoutes || []).map((r, i) => `<div class="m3-list-item static">
          <span class="m3-item-body"><span class="m3-item-title">${esc(r.name || r.destination)}</span><span class="m3-item-sub tnum">${esc(r.destination)}${r.gateway ? ` via ${esc(r.gateway)}` : ''}${r.interface ? ` dev ${esc(r.interface)}` : ''}</span></span>
          <button class="m3-btn tonal sm" type="button" onclick="toggleStaticRoute(${i})">${r.enabled ? 'Açık' : 'Kapalı'}</button>
          <button class="m3-btn danger sm" type="button" onclick="removeStaticRoute(${i})">Sil</button>
        </div>`).join('') || '<div class="mut sm">Rota yok.</div>'}
      </div>
      <div class="grid-2">
        <input id="sr_name" type="text" placeholder="Rota adı">
        <input id="sr_dest" type="text" placeholder="192.168.50.0/24">
        <input id="sr_gw" type="text" placeholder="Ağ geçidi IPv4">
        <input id="sr_if" type="text" placeholder="Arayüz (tun0/wlan0)">
      </div>
      <div><button class="m3-btn tonal sm" type="button" onclick="addStaticRoute()">+ Rota Ekle</button></div>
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
  }, 'WAN ayarları kaydedildi');
}
function saveVpnRouting() {
  act('/api/network', {
    vpn: { enabled: g('vpn_en').checked, interface: g('vpn_if').value, mode: g('vpn_mode').value, killSwitch: g('vpn_ks').checked },
  }, 'VPN yönlendirme kaydedildi');
}
function importWgConf() {
  const confText = g('wg_conf')?.value.trim() || '';
  if (!confText) { toast('.conf içeriğini yapıştırın', true); return; }
  act('/api/network/wireguard', { confText, autoRouteHotspot: g('wg_auto').checked }, 'WireGuard .conf içe aktarıldı');
}
function toggleWg(enabled) {
  const cur = S.data?.network?.wireguard || {};
  act('/api/network/wireguard', {
    wireguard: { ...cur, enabled, role: g('wg_role').value, address: g('wg_addr').value.trim(), listenPort: +g('wg_port').value || 51820, autoRouteHotspot: g('wg_auto').checked },
    keepPrivateKey: true,
  }, enabled ? 'WireGuard kaydedildi' : 'WireGuard kapatıldı');
}
async function wgKeygenServer() {
  try {
    const d = await api('/api/vpn/wg/keygen', {});
    const cur = S.data?.network?.wireguard || {};
    await act('/api/network/wireguard', {
      wireguard: { ...cur, enabled: true, role: 'server', privateKey: d.privateKey, address: g('wg_addr').value.trim() || '10.66.0.1/24', listenPort: +g('wg_port').value || 51820 },
      keepPrivateKey: false,
    }, 'Sunucu anahtar çifti üretildi');
  } catch (e) { toast(e.message, true); }
}
async function addWgPeer() {
  const name = (g('wg_pname')?.value || '').trim() || 'İstemci';
  const ip = (g('wg_pip')?.value || '').trim() || '10.66.0.2/32';
  const ep = (g('wg_ep')?.value || '').trim() || `<TELEFON_IP>:${+g('wg_port').value || 51820}`;
  try {
    const d = await api('/api/vpn/wg/keygen', {});
    const cur = S.data?.network?.wireguard || {};
    const peers = [...(cur.peers || []), { name, publicKey: d.publicKey, allowedIps: [ip] }];
    const srvPub = S.data?.network?.status?.wgPublicKey || '<SUNUCU_ACIK_ANAHTARI>';
    S.wgOutConf = `[Interface]\nPrivateKey = ${d.privateKey}\nAddress = ${ip}\nDNS = 1.1.1.1\n\n[Peer]\nPublicKey = ${srvPub}\nEndpoint = ${ep}\nAllowedIPs = 0.0.0.0/0, ::/0\nPersistentKeepalive = 25`;
    await act('/api/network/wireguard', { wireguard: { ...cur, role: 'server', peers }, keepPrivateKey: true }, 'Eş eklendi');
  } catch (e) { toast(e.message, true); }
}
function removeWgPeer(i) {
  const cur = S.data?.network?.wireguard || {};
  act('/api/network/wireguard', { wireguard: { ...cur, peers: (cur.peers || []).filter((_, idx) => idx !== i) }, keepPrivateKey: true }, 'Eş silindi');
}
function saveOvpn() {
  const content = (g('ovpn_txt')?.value || '').trim();
  if (!content) { toast('.ovpn içeriğini yapıştırın', true); return; }
  act('/api/network/openvpn', { openvpn: { enabled: !!S.data?.network?.status?.openvpnBinaryAvailable, profileName: (g('ovpn_name')?.value || 'profile.ovpn').trim() }, content }, '.ovpn profili kaydedildi');
}
function saveDhcp() {
  const cur = S.data?.network?.dhcp || {};
  act('/api/network/dhcp', {
    dhcp: {
      enabled: g('dh_en').checked, mode: g('dh_mode').value,
      customSubnet: g('dh_sub').value.trim(), poolStart: g('dh_ps').value.trim(), poolEnd: g('dh_pe').value.trim(),
      leaseSeconds: +g('dh_ls').value || 3600, dnsServer: g('dh_dns').value.trim(), reservations: cur.reservations || [],
    },
  }, 'DHCP kaydedildi');
}
function addDhcpRes() {
  const cur = S.data?.network?.dhcp || { enabled: false, mode: 'reservations', reservations: [] };
  const mac = (g('dh_rmac')?.value || '').trim().toLowerCase();
  const ipv4 = (g('dh_rip')?.value || '').trim();
  if (!mac || !ipv4) { toast('MAC ve IPv4 gerekli', true); return; }
  const list = [...(cur.reservations || []).filter(r => r.mac !== mac && r.ipv4 !== ipv4), { mac, ipv4, hostname: (g('dh_rhost')?.value || '').trim() }];
  act('/api/network/dhcp', { dhcp: { ...cur, reservations: list } }, 'Rezervasyon eklendi');
}
function removeDhcpRes(i) {
  const cur = S.data?.network?.dhcp || {};
  act('/api/network/dhcp', { dhcp: { ...cur, reservations: (cur.reservations || []).filter((_, idx) => idx !== i) } }, 'Rezervasyon silindi');
}
function addPortForward() {
  const ext = +g('pf_ext').value || 0;
  const targetMac = g('pf_mac').value;
  const targetIp = g('pf_ip').value.trim();
  if (!ext || (!targetMac && !targetIp)) { toast('Dış port ve MAC/IP gerekli', true); return; }
  const list = [...(S.data?.network?.portForwards || []), { enabled: true, name: g('pf_name').value.trim(), protocol: g('pf_proto').value, externalPort: ext, targetMac, targetIp, targetPort: +g('pf_tgt').value || ext, sourceInterface: g('pf_src').value.trim() }];
  act('/api/network/port-forwards', { rules: list }, 'Port yönlendirme eklendi');
}
function togglePortForward(i) {
  act('/api/network/port-forwards', { rules: (S.data?.network?.portForwards || []).map((r, idx) => idx === i ? { ...r, enabled: !r.enabled } : r) }, 'Kural güncellendi');
}
function removePortForward(i) {
  act('/api/network/port-forwards', { rules: (S.data?.network?.portForwards || []).filter((_, idx) => idx !== i) }, 'Kural silindi');
}
function addStaticRoute() {
  const destination = g('sr_dest').value.trim();
  const gateway = g('sr_gw').value.trim();
  const iface = g('sr_if').value.trim();
  if (!destination || (!gateway && !iface)) { toast('CIDR ve ağ geçidi/arayüz gerekli', true); return; }
  const list = [...(S.data?.network?.staticRoutes || []), { enabled: true, name: g('sr_name').value.trim(), destination, gateway, interface: iface }];
  act('/api/network/static-routes', { rules: list }, 'Statik rota eklendi');
}
function toggleStaticRoute(i) {
  act('/api/network/static-routes', { rules: (S.data?.network?.staticRoutes || []).map((r, idx) => idx === i ? { ...r, enabled: !r.enabled } : r) }, 'Rota güncellendi');
}
function removeStaticRoute(i) {
  act('/api/network/static-routes', { rules: (S.data?.network?.staticRoutes || []).filter((_, idx) => idx !== i) }, 'Rota silindi');
}

/* ==================== PAGE 6: QoS & GROUPS ==================== */
function renderQosPage(d) {
  const gp = d.globalPolicy || { enabled: false, quotaBytes: 0, period: 'monthly', action: 'block', downMbps: 0, upMbps: 0, throttleMbps: 1 };
  const isMb = gp.quotaBytes > 0 && gp.quotaBytes % 1073741824 !== 0;
  const gpAmt = gp.quotaBytes > 0 ? (isMb ? Math.round(gp.quotaBytes / 1048576) : Math.round(gp.quotaBytes / 1073741824)) : 50;
  const net = d.network || {};
  const qos = net.qos || {};
  const ns = net.status || {};
  const clients = d.clients || [];

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Ortak Hız Sınırı &amp; Kota</h2><div class="mut sm">Tüm hotspot cihazlarının paylaştığı toplam tavan</div></div>
      <div class="row">
        <div class="m3-connected-group">
          <button class="m3-cg-btn ${S.speedUnit === 'mbps' ? 'active' : ''}" type="button" onclick="setSpeedUnit('mbps')">Mbit/s</button>
          <button class="m3-cg-btn ${S.speedUnit === 'mbs' ? 'active' : ''}" type="button" onclick="setSpeedUnit('mbs')">MB/s</button>
        </div>
        <button class="m3-btn" type="button" onclick="saveGlobal()">Kaydet</button>
      </div>
    </div>
    <div class="grid-2">
      <div class="field"><label for="gp_dl">Toplam İndirme (${speedLabel()})</label><input id="gp_dl" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="0" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${fromMbps(gp.downMbps || 0)}"></div>
      <div class="field"><label for="gp_ul">Toplam Yükleme (${speedLabel()})</label><input id="gp_ul" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" min="0" max="${S.speedUnit === 'mbs' ? '125' : '1000'}" value="${fromMbps(gp.upMbps || 0)}"></div>
    </div>
    <label class="m3-switch-row"><span>Ortak toplam kota etkin</span><input id="gp_en" type="checkbox" ${gp.enabled ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div class="grid-4">
      <input id="gp_amt" type="number" min="1" value="${gpAmt}" placeholder="Miktar">
      <select id="gp_unit"><option value="GB" ${!isMb ? 'selected' : ''}>GB</option><option value="MB" ${isMb ? 'selected' : ''}>MB</option></select>
      <select id="gp_per" onchange="g('gp_custom_dates').style.display=this.value==='custom'?'flex':'none'">
        <option value="daily" ${gp.period === 'daily' ? 'selected' : ''}>Günlük</option>
        <option value="weekly" ${gp.period === 'weekly' ? 'selected' : ''}>Haftalık</option>
        <option value="monthly" ${gp.period === 'monthly' ? 'selected' : ''}>Aylık</option>
        <option value="custom" ${gp.period === 'custom' ? 'selected' : ''}>Özel tarih</option>
        <option value="total" ${gp.period === 'total' ? 'selected' : ''}>Toplam</option>
      </select>
      <select id="gp_act" onchange="g('gp_thr_wrap').style.display=this.value==='throttle'?'flex':'none'">
        <option value="block" ${gp.action === 'block' ? 'selected' : ''}>İnterneti kes</option>
        <option value="throttle" ${gp.action === 'throttle' ? 'selected' : ''}>Hızı düşür</option>
        <option value="warn" ${gp.action === 'warn' ? 'selected' : ''}>Yalnızca uyar</option>
      </select>
    </div>
    <div class="row" id="gp_custom_dates" style="display:${gp.period === 'custom' ? 'flex' : 'none'}">
      <input id="gp_start" type="date" value="${esc(gp.startDate || new Date().toISOString().slice(0, 10))}" class="grow">
      <input id="gp_end" type="date" value="${esc(gp.endDate || new Date().toISOString().slice(0, 10))}" class="grow">
    </div>
    <div class="row" id="gp_thr_wrap" style="display:${gp.action === 'throttle' ? 'flex' : 'none'}">
      <span class="mut sm">Kota sonrası hız (${speedLabel()}):</span>
      <input id="gp_thr" type="number" step="${S.speedUnit === 'mbs' ? '0.1' : '1'}" value="${fromMbps(gp.throttleMbps || 1)}" style="width:120px">
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">QoS &amp; Trafik Şekillendirme</h2><div class="mut sm">DSCP önceliklendirme, HTB/CAKE ve fq_codel adil kuyruklama</div></div>
      <div class="row">
        <span class="m3-pill ${ns.qosApplied ? 'ok' : ''}">QoS: ${ns.qosApplied ? 'Aktif' : 'Pasif'}</span>
        <span class="m3-pill pri">${esc((ns.shaperBackend || 'police').toUpperCase())}</span>
      </div>
    </div>
    <label class="m3-switch-row"><span>QoS öncelik profilini etkinleştir</span><input id="qos_en" type="checkbox" ${qos.enabled ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div class="grid-2">
      <select id="qos_prof">
        <option value="balanced" ${!qos.profile || qos.profile === 'balanced' ? 'selected' : ''}>Dengeli</option>
        <option value="gaming" ${qos.profile === 'gaming' ? 'selected' : ''}>Oyun / Düşük Gecikme</option>
        <option value="streaming" ${qos.profile === 'streaming' ? 'selected' : ''}>Video / Yayın</option>
        <option value="work" ${qos.profile === 'work' ? 'selected' : ''}>Görüntülü Görüşme &amp; İş</option>
      </select>
      <select id="qos_shaper">
        <option value="auto" ${!qos.shaperMode || qos.shaperMode === 'auto' ? 'selected' : ''}>Otomatik (HTB/CAKE)</option>
        <option value="htb" ${qos.shaperMode === 'htb' ? 'selected' : ''}>HTB</option>
        <option value="cake" ${qos.shaperMode === 'cake' ? 'selected' : ''}>CAKE</option>
        <option value="police" ${qos.shaperMode === 'police' ? 'selected' : ''}>Klasik (Police)</option>
      </select>
    </div>
    <div class="grid-3">
      <input id="qos_td" type="number" min="0" max="1000" value="${qos.totalDownMbps || 0}" placeholder="Toplam ↓ (Mbit/s)">
      <input id="qos_tu" type="number" min="0" max="1000" value="${qos.totalUpMbps || 0}" placeholder="Toplam ↑ (Mbit/s)">
      <input id="qos_mp" type="number" min="10" max="100" value="${qos.minGuaranteePct || 40}" placeholder="Min garanti (%)">
    </div>
    <label class="m3-switch-row"><span>fq_codel adil kuyruklama (anti-bufferbloat)</span><input id="qos_fq" type="checkbox" ${qos.fairQueue !== false ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div><button class="m3-btn tonal sm" type="button" onclick="saveQos()">QoS Kaydet</button></div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Cihaz Grupları</h2><div class="mut sm">Toplu hız sınırı, zaman planı, DNS ve öncelik profilleri</div></div>
      <div class="row">
        <button class="m3-btn outlined sm" type="button" onclick="addGroupTemplate('cocuklar')">+ Çocuklar</button>
        <button class="m3-btn outlined sm" type="button" onclick="addGroupTemplate('misafirler')">+ Misafirler</button>
        <button class="m3-btn outlined sm" type="button" onclick="addGroupTemplate('is')">+ İş</button>
      </div>
    </div>
    <div class="m3-segmented-list">
      ${(net.groups || []).map(gr => `<div class="m3-list-item static">
        <span class="m3-item-body">
          <span class="m3-item-title">${esc(gr.name)} (${(gr.members || []).length} cihaz)</span>
          <span class="m3-item-sub">${esc([gr.downMbps || gr.upMbps ? `↓${gr.downMbps}/↑${gr.upMbps} Mbit/s` : '', gr.schedule?.enabled ? `${gr.schedule.startTime}–${gr.schedule.endTime}` : '', gr.dnsMode === 'custom' ? `DNS ${gr.dnsServer}` : '', gr.qosPriority && gr.qosPriority !== 'normal' ? `QoS ${gr.qosPriority}` : ''].filter(Boolean).join(' · ') || 'Varsayılan profil')}</span>
        </span>
        <button class="m3-btn danger sm" type="button" onclick="removeGroup('${esc(gr.id)}')">Sil</button>
      </div>`).join('') || '<div class="mut sm">Henüz grup yok.</div>'}
    </div>
    <div class="grid-3">
      <input id="grp_name" type="text" placeholder="Grup adı">
      <input id="grp_down" type="number" min="0" max="1000" value="0" placeholder="↓ Mbit/s">
      <input id="grp_up" type="number" min="0" max="1000" value="0" placeholder="↑ Mbit/s">
      <select id="grp_dns_m"><option value="inherit">DNS: Genel</option><option value="custom">DNS: Özel</option><option value="bypass">DNS: Muaf</option></select>
      <input id="grp_dns_s" type="text" placeholder="Grup DNS IPv4">
      <select id="grp_qos"><option value="normal">QoS: Normal</option><option value="high">QoS: Yüksek</option><option value="low">QoS: Düşük</option></select>
    </div>
    <div class="row">
      <label class="check-chip"><input id="grp_sc_en" type="checkbox"> Zaman planı</label>
      <select id="grp_sc_m" style="width:auto"><option value="block">Engelle</option><option value="throttle">Hız düşür</option></select>
      <input id="grp_sc_s" type="time" value="22:00" style="width:auto">
      <input id="grp_sc_e" type="time" value="07:00" style="width:auto">
    </div>
    ${clients.length ? `<div class="row" style="gap:6px">${clients.map(c => `<label class="check-chip"><input class="grp_m" type="checkbox" value="${esc(c.mac)}">${esc(c.displayName)}</label>`).join('')}</div>` : ''}
    <div><button class="m3-btn tonal sm" type="button" onclick="addCustomGroup()">Grup Ekle / Güncelle</button></div>
  </section>`;
}

function saveGlobal() {
  const enabled = g('gp_en').checked, period = g('gp_per').value, startDate = g('gp_start').value, endDate = g('gp_end').value;
  if (enabled && period === 'custom' && (!startDate || !endDate || startDate > endDate)) { toast('Tarih aralığını kontrol et', true); return; }
  act('/api/global', {
    enabled, amount: +g('gp_amt').value || 0, unit: g('gp_unit').value, period,
    action: g('gp_act').value, startDate, endDate,
    downMbps: toMbps(g('gp_dl').value, 0), upMbps: toMbps(g('gp_ul').value, 0), throttleMbps: toMbps(g('gp_thr').value, 1),
  }, 'Ortak politika kaydedildi');
}
function saveQos() {
  act('/api/network', {
    qos: {
      enabled: g('qos_en').checked, profile: g('qos_prof').value, shaperMode: g('qos_shaper').value,
      totalDownMbps: +g('qos_td').value || 0, totalUpMbps: +g('qos_tu').value || 0,
      minGuaranteePct: +g('qos_mp').value || 40, fairQueue: g('qos_fq').checked,
    },
  }, 'QoS ayarları kaydedildi');
}
function addGroupTemplate(kind) {
  const list = [...(S.data?.network?.groups || [])];
  const tpls = {
    cocuklar: { id: 'cocuklar', name: 'Çocuklar', members: [], downMbps: 5, upMbps: 2, schedule: { enabled: true, mode: 'block', startTime: '22:00', endTime: '07:00', days: '1234567', throttleMbps: 1 }, dnsMode: 'custom', dnsServer: '1.1.1.3', qosPriority: 'low' },
    misafirler: { id: 'misafirler', name: 'Misafirler', members: [], downMbps: 10, upMbps: 5, schedule: { enabled: false, mode: 'block', startTime: '22:00', endTime: '07:00', days: '1234567', throttleMbps: 1 }, dnsMode: 'inherit', dnsServer: '', qosPriority: 'low' },
    is: { id: 'is', name: 'İş', members: [], downMbps: 0, upMbps: 0, schedule: { enabled: false, mode: 'block', startTime: '22:00', endTime: '07:00', days: '1234567', throttleMbps: 1 }, dnsMode: 'custom', dnsServer: '1.1.1.1', qosPriority: 'high' },
  };
  const tpl = tpls[kind];
  if (!tpl || list.some(x => x.id === tpl.id)) { toast('Grup zaten mevcut', true); return; }
  act('/api/network/groups', { groups: [...list, tpl] }, `${tpl.name} grubu eklendi`);
}
function addCustomGroup() {
  const name = (g('grp_name')?.value || '').trim();
  if (!name) { toast('Grup adı gerekli', true); return; }
  const id = name.toLowerCase().replace(/ç/g, 'c').replace(/ğ/g, 'g').replace(/ı/g, 'i').replace(/ö/g, 'o').replace(/ş/g, 's').replace(/ü/g, 'u').replace(/[^a-z0-9_-]+/g, '-').slice(0, 32) || `grup-${Date.now() % 10000}`;
  const members = [...document.querySelectorAll('.grp_m:checked')].map(el => el.value);
  const dnsMode = g('grp_dns_m').value;
  const list = [...(S.data?.network?.groups || [])].map(gr => ({ ...gr, members: (gr.members || []).filter(m => !members.includes(m)) })).filter(gr => gr.id !== id);
  list.push({
    id, name, members, downMbps: +g('grp_down').value || 0, upMbps: +g('grp_up').value || 0,
    schedule: { enabled: g('grp_sc_en').checked, mode: g('grp_sc_m').value, startTime: g('grp_sc_s').value || '22:00', endTime: g('grp_sc_e').value || '07:00', days: '1234567', throttleMbps: 1 },
    dnsMode, dnsServer: dnsMode === 'custom' ? (g('grp_dns_s')?.value || '').trim() : '', qosPriority: g('grp_qos').value,
  });
  act('/api/network/groups', { groups: list }, `${name} grubu kaydedildi`);
}
function removeGroup(id) {
  act('/api/network/groups', { groups: (S.data?.network?.groups || []).filter(gr => gr.id !== id) }, 'Grup silindi');
}

/* ==================== PAGE 7: CONNECTIONS & TOOLS ==================== */
function renderConntrackRows() {
  if (!S.ctData) return '<tr><td colspan="5" class="mut">Bağlantılar yükleniyor…</td></tr>';
  if (!S.ctData.ok) return `<tr><td colspan="5" class="err-text">${esc(S.ctData.error || 'Okunamadı')}</td></tr>`;
  const q = (S.ctQuery || '').trim().toLowerCase();
  const list = (S.ctData.entries || []).filter(e =>
    (S.ctProto === 'all' || e.protocol === S.ctProto) &&
    (!q || e.dstIp.includes(q) || e.srcIp.includes(q) || String(e.dstPort).includes(q) || (e.service || '').toLowerCase().includes(q) || (e.clientName || '').toLowerCase().includes(q))
  ).slice(0, 60);
  if (!list.length) return `<tr><td colspan="5" class="mut">Filtreye uyan akış yok (toplam ${S.ctData.totalCount || 0}).</td></tr>`;
  return list.map(e => `<tr>
    <td class="mono">${esc(e.dstIp)}:${e.dstPort}${e.service ? ` <span class="m3-pill pri">${esc(e.service)}</span>` : ''}</td>
    <td class="sm">${esc(e.clientName || e.srcIp)}<div class="mut tnum">${esc(e.srcIp)}:${e.srcPort}</div></td>
    <td class="sm">${esc(e.protocol.toUpperCase())} ${esc(e.state)}</td>
    <td class="tnum sm">${(e.txBytes + e.rxBytes) > 0 ? `↓ ${fmtB(e.rxBytes)} ↑ ${fmtB(e.txBytes)}` : `TTL ${e.ttlSeconds}s`}</td>
    <td style="text-align:right"><button class="m3-btn danger sm" type="button" onclick="killConntrack('${esc(e.protocol)}','${esc(e.srcIp)}',${e.srcPort},'${esc(e.dstIp)}',${e.dstPort},'')">Kes</button></td>
  </tr>`).join('');
}
function onConntrackSearch(v) {
  S.ctQuery = v;
  const tbody = g('ct_tbody');
  if (tbody) tbody.innerHTML = renderConntrackRows();
}
function renderToolsPage(d) {
  const clients = d.clients || [];
  const ttl = d.ttl;
  const ctRows = renderConntrackRows();

  return `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Canlı Bağlantılar (Conntrack)</h2><div class="mut sm tnum">${S.ctData?.ok ? `${S.ctData.totalCount || 0} aktif IPv4 oturumu` : 'Anlık oturum tablosu ve tek tıkla kesme'}</div></div>
      <div class="row">
        <label class="check-chip"><input type="checkbox" ${S.ctAuto ? 'checked' : ''} onchange="toggleCtAuto(this.checked)"> Oto-yenile (3 sn)</label>
        <button class="m3-btn tonal sm" type="button" onclick="loadConntrack()" ${S.ctBusy ? 'disabled' : ''}>${ico('refresh', 'ico-sm')} Yenile</button>
      </div>
    </div>
    <div class="row">
      <div class="search-box grow">
        ${ico('search')}
        <input type="text" value="${esc(S.ctQuery)}" placeholder="IP, port, servis veya cihaz ara…" oninput="onConntrackSearch(this.value)">
      </div>
      <div class="m3-connected-group">
        <button class="m3-cg-btn ${S.ctProto === 'all' ? 'active' : ''}" type="button" onclick="S.ctProto='all';renderPage()">Tümü</button>
        <button class="m3-cg-btn ${S.ctProto === 'tcp' ? 'active' : ''}" type="button" onclick="S.ctProto='tcp';renderPage()">TCP</button>
        <button class="m3-cg-btn ${S.ctProto === 'udp' ? 'active' : ''}" type="button" onclick="S.ctProto='udp';renderPage()">UDP</button>
      </div>
      <select style="width:180px" onchange="loadConntrack(this.value)">
        <option value="" ${!S.ctMac ? 'selected' : ''}>Tüm cihazlar</option>
        ${clients.map(c => `<option value="${esc(c.mac)}" ${S.ctMac === c.mac ? 'selected' : ''}>${esc(c.displayName)}</option>`).join('')}
      </select>
    </div>
    <div class="table-wrap"><table class="m3-table"><thead><tr><th>Hedef</th><th>İstemci</th><th>Protokol</th><th>Trafik</th><th></th></tr></thead><tbody id="ct_tbody">${ctRows}</tbody></table></div>
  </section>

  <section class="m3-card">
    <h2 class="m3-title-lg">Ağ Tanılama Araçları</h2>
    <div class="row">
      <input id="tl_host" type="text" value="${esc(S.toolHost)}" placeholder="Hedef alan adı veya IP" class="grow" oninput="S.toolHost=this.value">
      <div class="m3-connected-group">
        <button class="m3-cg-btn" type="button" onclick="runNetTool('ping')" ${S.toolBusy ? 'disabled' : ''}>Ping</button>
        <button class="m3-cg-btn" type="button" onclick="runNetTool('traceroute')" ${S.toolBusy ? 'disabled' : ''}>Traceroute</button>
        <button class="m3-cg-btn" type="button" onclick="runNetTool('dns')" ${S.toolBusy ? 'disabled' : ''}>DNS</button>
      </div>
    </div>
    <div class="row">
      <input id="tl_mac" type="text" value="${esc(S.toolMac)}" placeholder="Wake-on-LAN MAC" class="grow" oninput="S.toolMac=this.value">
      <button class="m3-btn tonal sm" type="button" onclick="sendWol('')">Uyandır (WoL)</button>
    </div>
    ${clients.length ? `<div class="row" style="gap:6px">${clients.slice(0, 6).map(c => `<button class="m3-btn outlined sm" type="button" onclick="S.toolMac='${esc(c.mac)}';if(g('tl_mac'))g('tl_mac').value='${esc(c.mac)}'">${esc(c.displayName)}</button>`).join('')}</div>` : ''}
    ${S.toolRes ? `<div class="stat-tile"><div class="row between"><strong>${esc(S.toolRes.title)}</strong><span class="mut sm tnum">${S.toolRes.durationMs || 0} ms</span></div><div class="sm ${S.toolRes.ok ? 'ok-text' : 'err-text'}">${esc(S.toolRes.message || '')}</div>${S.toolRes.output ? `<pre class="term">${esc(S.toolRes.output)}</pre>` : ''}</div>` : ''}
  </section>

  ${ttl && ttl.capabilities ? `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Genel TTL &amp; Hop-Limit</h2><div class="mut sm">${esc(ttl.capabilities.ipv4Backend)} · Varsayılan kapalı</div></div>
      <button class="m3-btn tonal sm" type="button" onclick="act('/api/ttl/global',{ipv4Enabled:g('g_v4_en').checked,ipv4Ttl:+g('g_v4_val').value||65,ipv6Enabled:g('g_v6_en').checked,ipv6HopLimit:+g('g_v6_val').value||65},'TTL güncellendi')">Uygula</button>
    </div>
    <div class="grid-2">
      <div class="stat-tile" style="gap:8px">
        <label class="m3-switch-row"><strong>IPv4 TTL</strong><input id="g_v4_en" type="checkbox" ${ttl.ipv4Enabled ? 'checked' : ''} ${ttl.capabilities.ipv4Supported ? '' : 'disabled'}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
        <div class="mut sm">${esc(ttl.capabilities.ipv4Reason)}</div>
        <input id="g_v4_val" type="number" min="1" max="255" value="${ttl.ipv4Ttl}" ${ttl.capabilities.ipv4Supported ? '' : 'disabled'}>
      </div>
      <div class="stat-tile" style="gap:8px">
        <label class="m3-switch-row"><strong>IPv6 Hop-Limit</strong><input id="g_v6_en" type="checkbox" ${ttl.ipv6Enabled ? 'checked' : ''} ${ttl.capabilities.ipv6Supported ? '' : 'disabled'}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
        <div class="mut sm">${esc(ttl.capabilities.ipv6Reason)}</div>
        <input id="g_v6_val" type="number" min="1" max="255" value="${ttl.ipv6HopLimit}" ${ttl.capabilities.ipv6Supported ? '' : 'disabled'}>
      </div>
    </div>
  </section>` : ''}`;
}

async function loadConntrack(mac) {
  S.ctBusy = true;
  if (mac !== undefined) S.ctMac = mac;
  const q = S.ctMac ? `?mac=${encodeURIComponent(S.ctMac)}` : '';
  try { S.ctData = await api('/api/conntrack' + q); }
  catch (e) { S.ctData = { ok: false, entries: [], error: e.message }; }
  finally { S.ctBusy = false; if (S.page === 'tools') renderPage(); }
}
async function loadModalConntrack(mac) {
  S.ctModalMac = mac;
  try { S.ctModalData = await api('/api/conntrack?mac=' + encodeURIComponent(mac)); }
  catch (e) { S.ctModalData = { ok: false, entries: [], error: e.message }; }
  if (S.sheetMac === mac) renderSheet();
}
async function killConntrack(proto, srcIp, srcPort, dstIp, dstPort, modalMac) {
  try {
    const r = await api('/api/conntrack/kill', { protocol: proto, srcIp, srcPort, dstIp, dstPort });
    toast(r.message || 'Bağlantı kesildi');
    if (modalMac) await loadModalConntrack(modalMac);
    else await loadConntrack();
  } catch (e) { toast(e.message, true); }
}
async function runNetTool(kind) {
  const host = (g('tl_host')?.value || S.toolHost || '').trim();
  S.toolHost = host;
  if (!host) { toast('Hedef girin', true); return; }
  S.toolBusy = true;
  S.toolRes = { ok: true, title: kind.toUpperCase(), message: 'Çalışıyor…', output: '', durationMs: 0 };
  renderPage();
  try { S.toolRes = await api('/api/tools/' + kind, { host }); }
  catch (e) { S.toolRes = { ok: false, title: kind.toUpperCase(), message: e.message, output: '', durationMs: 0 }; toast(e.message, true); }
  finally { S.toolBusy = false; renderPage(); }
}
async function sendWol(mac) {
  const target = (mac || g('tl_mac')?.value || S.toolMac || '').trim().toLowerCase();
  if (!target) { toast('MAC adresi girin', true); return; }
  S.toolMac = target;
  try {
    const r = await api('/api/tools/wol', { mac: target });
    if (!mac) { S.toolRes = r; renderPage(); }
    toast(r.message);
  } catch (e) {
    if (!mac) { S.toolRes = { ok: false, title: 'Wake-on-LAN', message: e.message, output: '', durationMs: 0 }; renderPage(); }
    toast(e.message, true);
  }
}

/* ==================== PAGE 8: SYSTEM ==================== */
function renderSystemPage(d) {
  const cm = d.coreModule;
  const wp = d.webPanel || null;
  const al = d.network?.alerts || { enabled: false, webhookUrl: '', notifyQuota80: true, notifyQuota100: true, notifyUnknownClient: true, notifyWanFailover: true };
  return `
  ${wp ? `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Web Paneli (Core)</h2><div class="mut sm">Doğrudan pocketd içinde barındırılan yerel konsol</div></div>
      <div class="row">
        <span class="m3-pill pri tnum">Port ${wp.port || 8080}</span>
        <span class="m3-pill ${wp.autoStart ? 'ok' : ''}">${wp.autoStart ? 'Otomatik' : 'Manuel'}</span>
        <span class="m3-pill ${wp.tlsEnabled ? 'ok' : ''}">${wp.tlsEnabled ? 'HTTPS' : 'HTTP'}</span>
      </div>
    </div>
    ${wp.tlsEnabled ? `<div class="row between sm"><span class="mut">TLS sertifikası${wp.certFingerprint ? ` · ${esc(wp.certFingerprint.slice(0, 23))}…` : ''}</span><a class="m3-btn outlined sm" href="/cert.pem">${ico('download', 'ico-sm')} Sertifika (.pem)</a></div>` : ''}
    <div class="row">
      <input id="wp_cur_pw" type="password" placeholder="Mevcut parola" autocomplete="current-password" class="grow">
      <input id="wp_new_pw" type="password" placeholder="Yeni parola (min. 6)" autocomplete="new-password" class="grow">
      <button class="m3-btn tonal sm" type="button" onclick="changeWebPassword()">Parolayı Güncelle</button>
    </div>
  </section>` : ''}
  ${cm ? `
  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Core Modül &amp; Başlangıç Servisi</h2><div class="mut sm">${esc(cm.rootManager)}${cm.installed ? ` · Core v${esc(cm.version || '?')}` : ' · Kurulu değil'}</div></div>
      <div class="row">
        <span class="m3-pill ${cm.pocketdRunning ? 'ok' : 'err'} tnum">pocketd: ${cm.pocketdRunning ? `PID ${cm.pocketdPid}` : 'Kapalı'}</span>
        <span class="m3-pill ${cm.pocketTtlRunning ? 'ok' : ''}">pocket_ttl: ${cm.pocketTtlRunning ? 'Aktif' : 'Pasif'}</span>
      </div>
    </div>
    ${cm.errBytes > 0 ? `<div class="sm err-text">pocketd.err boş değil (${cm.errBytes} bayt).</div>` : ''}
    <div><button class="m3-btn tonal sm" type="button" onclick="act('/api/core/restart',{})" ${cm.installed && !cm.disabled ? '' : 'disabled'}>Servisi Yeniden Başlat</button></div>
  </section>` : ''}

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Olay Bildirimleri &amp; Webhook</h2><div class="mut sm">Kota, bilinmeyen cihaz ve WAN failover uyarıları</div></div>
      <span class="m3-pill ${al.enabled ? 'ok' : ''}">${al.enabled ? 'Webhook Açık' : 'Yerel'}</span>
    </div>
    <label class="m3-switch-row"><span>Webhook gönderimini etkinleştir</span><input id="al_en" type="checkbox" ${al.enabled ? 'checked' : ''}><span class="m3-switch-track"><span class="m3-switch-thumb"></span></span></label>
    <div class="row">
      <input id="al_url" type="text" value="${esc(al.webhookUrl || '')}" placeholder="https://discord.com/api/webhooks/..." class="grow">
      <button class="m3-btn tonal sm" type="button" onclick="testWebhook()">Test Gönder</button>
    </div>
    <div class="row" style="gap:6px">
      <label class="check-chip"><input id="al_q80" type="checkbox" ${al.notifyQuota80 !== false ? 'checked' : ''}> Kota %80</label>
      <label class="check-chip"><input id="al_q100" type="checkbox" ${al.notifyQuota100 !== false ? 'checked' : ''}> Kota %100</label>
      <label class="check-chip"><input id="al_unk" type="checkbox" ${al.notifyUnknownClient !== false ? 'checked' : ''}> Bilinmeyen cihaz</label>
      <label class="check-chip"><input id="al_wan" type="checkbox" ${al.notifyWanFailover !== false ? 'checked' : ''}> WAN failover</label>
    </div>
    <div class="row">
      <button class="m3-btn sm" type="button" onclick="saveAlerts()">Kaydet</button>
      <button class="m3-btn tonal sm" type="button" onclick="loadAlerts()" ${S.alertsBusy ? 'disabled' : ''}>Uyarıları Yenile</button>
      <button class="m3-btn danger sm" type="button" onclick="clearAlerts()">Temizle</button>
    </div>
    ${S.alertsData?.ok ? `<div class="m3-segmented-list">${(S.alertsData.entries || []).slice(0, 15).map(ev => `<div class="m3-list-item static"><span class="m3-item-body"><span class="m3-item-title">${esc(ev.title)}</span><span class="m3-item-sub">${esc(ev.message)}</span></span><span class="m3-pill ${ev.severity === 'error' ? 'err' : (ev.severity === 'warn' ? 'warn' : 'ok')}">${esc(ev.kind)}</span></div>`).join('') || '<div class="mut sm">Uyarı olayı yok.</div>'}</div>` : ''}
  </section>

  <section class="grid-2">
    <div class="m3-card">
      <h2 class="m3-title-lg">Yedekleme &amp; Dışa Aktarma</h2>
      <div class="mut sm">Tüm cihaz adları, profiller, zaman planları ve ağ ayarları JSON olarak saklanır.</div>
      <div class="row">
        <a class="m3-btn sm" href="/api/backup?counters=1">${ico('download', 'ico-sm')} Sayaçlarla İndir</a>
        <a class="m3-btn tonal sm" href="/api/backup?counters=0">Sadece Ayarlar</a>
        <a class="m3-btn outlined sm" href="/api/usage.csv">Kullanım CSV</a>
      </div>
      <div class="divider"></div>
      <div class="row">
        <input id="bk_file" type="file" accept=".json,application/json" class="grow">
        <button class="m3-btn danger sm" type="button" onclick="restoreBackup()">Geri Yükle</button>
      </div>
    </div>

    <div class="m3-card">
      <h2 class="m3-title-lg">Acil Kurtarma</h2>
      <div class="mut sm">Tüm hız/kota/engel ve ağ kurallarını temizleyip hotspot'u varsayılan davranışa döndürür. Cihaz adları, web parolası ve kullanım geçmişi korunur.</div>
      <div><button class="m3-btn danger" type="button" onclick="clearAllPolicies()">Tüm Kuralları Kaldır</button></div>
    </div>
  </section>

  <section class="m3-card">
    <div class="m3-card-header">
      <div><h2 class="m3-title-lg">Yerel İşlem Günlüğü</h2><div class="mut sm">Son politika ve sistem işlemleri</div></div>
      <button class="m3-btn tonal sm" type="button" onclick="act('/api/audit/clear',{},'Günlük temizlendi')">Günlüğü Temizle</button>
    </div>
    ${d.pocketdErrTail ? `<pre class="term err-text">${esc(d.pocketdErrTail)}</pre>` : ''}
    <div class="m3-segmented-list">
      ${(d.auditLog || []).slice(0, 25).map(ev => `<div class="m3-list-item static">
        <span class="m3-item-body">
          <span class="m3-item-title">${esc(ev.action)}</span>
          <span class="m3-item-sub">${esc(ev.detail || '')} · ${esc(formatRelativeLastSeen(ev.timestampMillis))}</span>
        </span>
        <span class="m3-pill ${!ev.success ? 'err' : (ev.source === 'Web' ? 'warn' : 'ok')}">${esc(ev.source)}</span>
      </div>`).join('') || '<div class="mut sm">Henüz işlem kaydı yok.</div>'}
    </div>
  </section>`;
}

async function loadAlerts() {
  S.alertsBusy = true; renderPage();
  try { S.alertsData = await api('/api/alerts'); }
  catch (e) { S.alertsData = { ok: false, entries: [], error: e.message }; }
  finally { S.alertsBusy = false; renderPage(); }
}
async function clearAlerts() { await act('/api/alerts/clear', {}, 'Uyarılar temizlendi'); await loadAlerts(); }
async function testWebhook() { await act('/api/alerts/test', { webhookUrl: (g('al_url')?.value || '').trim() }, 'Test gönderildi'); }
function saveAlerts() {
  act('/api/network', {
    alerts: {
      enabled: g('al_en').checked, webhookUrl: g('al_url').value.trim(),
      notifyQuota80: g('al_q80').checked, notifyQuota100: g('al_q100').checked,
      notifyUnknownClient: g('al_unk').checked, notifyWanFailover: g('al_wan').checked,
    },
  }, 'Bildirim ayarları kaydedildi');
}
function clearAllPolicies() {
  if (!confirm('Tüm cihaz hız/kota/engel ve ağ kuralları temizlensin mi?')) return;
  act('/api/policies/clear-all', {}, 'Tüm kurallar kaldırıldı');
}
function restoreBackup() {
  const file = g('bk_file')?.files?.[0];
  if (!file) { toast('JSON yedek dosyası seçin', true); return; }
  const reader = new FileReader();
  reader.onload = async () => {
    try { await act('/api/backup/restore', JSON.parse(String(reader.result || '')), 'Yedek geri yüklendi'); }
    catch (e) { toast('Geçersiz JSON: ' + e.message, true); }
  };
  reader.readAsText(file);
}

document.addEventListener('keydown', e => {
  if (e.key !== 'Escape') return;
  if (S.customDialog) closeCustomDialog();
  else if (S.sheetMac) closeSheet();
  else if (S.drawerOpen) toggleDrawer(false);
});

init();
