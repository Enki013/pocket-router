/* Pocket Router — Offline Localization Helper (EN / TR / ZH) */
'use strict';

(function (global) {
  const STORAGE_KEY = 'pr_lang';

  function normalizeLang(val) {
    if (typeof val !== 'string') return null;
    const lower = val.toLowerCase();
    if (lower === 'tr' || lower.startsWith('tr-')) return 'tr';
    if (lower === 'zh' || lower.startsWith('zh-')) return 'zh';
    if (lower === 'en' || lower.startsWith('en-')) return 'en';
    return null;
  }

  function getLang() {
    try {
      const saved = normalizeLang(localStorage.getItem(STORAGE_KEY));
      if (saved) return saved;
    } catch (_) {}
    const nav = (typeof navigator !== 'undefined' && navigator.language ? navigator.language : '').toLowerCase();
    return normalizeLang(nav) || 'en';
  }

  function L(en, tr, zh) {
    const lang = getLang();
    if (lang === 'zh') return zh === undefined ? en : zh;
    if (lang === 'tr') return tr;
    return en;
  }

  function localeTag() {
    const lang = getLang();
    if (lang === 'zh') return 'zh-CN';
    return lang === 'tr' ? 'tr-TR' : 'en-US';
  }

  function applyLangMeta() {
    if (typeof document === 'undefined') return;
    document.documentElement.lang = getLang();
    document.title = L('Pocket Router — Local Console', 'Pocket Router — Yerel Yönetim', 'Pocket Router — 本地控制台');
  }

  function setLang(lang) {
    const next = normalizeLang(lang) || 'en';
    try {
      localStorage.setItem(STORAGE_KEY, next);
    } catch (_) {}
    applyLangMeta();
    return next;
  }

  function toggleLang() {
    const order = ['en', 'tr', 'zh'];
    const next = order[(order.indexOf(getLang()) + 1) % order.length];
    return setLang(next);
  }

  global.getLang = getLang;
  global.setLang = setLang;
  global.toggleLang = toggleLang;
  global.L = L;
  global.localeTag = localeTag;
  applyLangMeta();
})(window);
