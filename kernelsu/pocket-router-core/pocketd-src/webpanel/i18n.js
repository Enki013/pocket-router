/* Pocket Router — Offline Localization Helper (EN / TR) */
'use strict';

(function (global) {
  const STORAGE_KEY = 'pr_lang';

  function normalizeLang(val) {
    return val === 'tr' || val === 'en' ? val : null;
  }

  function getLang() {
    try {
      const saved = normalizeLang(localStorage.getItem(STORAGE_KEY));
      if (saved) return saved;
    } catch (_) {}
    const nav = (typeof navigator !== 'undefined' && navigator.language ? navigator.language : '').toLowerCase();
    return nav.startsWith('tr') ? 'tr' : 'en';
  }

  function L(en, tr) {
    return getLang() === 'tr' ? tr : en;
  }

  function localeTag() {
    return getLang() === 'tr' ? 'tr-TR' : 'en-US';
  }

  function applyLangMeta() {
    if (typeof document === 'undefined') return;
    document.documentElement.lang = getLang();
    document.title = L('Pocket Router — Local Console', 'Pocket Router — Yerel Yönetim');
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
    return setLang(getLang() === 'tr' ? 'en' : 'tr');
  }

  global.getLang = getLang;
  global.setLang = setLang;
  global.toggleLang = toggleLang;
  global.L = L;
  global.localeTag = localeTag;
  applyLangMeta();
})(window);
