// Display translations only. Protocol values, peer names and saved application data stay unchanged.
'use strict';
(() => {
  const key = 'duodesk.interfaceLanguage';
  const messages = globalThis.DuoDeskChinese;
  const options = ['system', 'zh-Hans', 'en'];
  const normalize = (value) => options.includes(value) ? value : 'system';
  const resolve = (language, locale) => language === 'system'
    ? (/^zh(?:-|$)/i.test(locale) ? 'zh-Hans' : 'en') : normalize(language);
  function setting() {
    try { return normalize(localStorage.getItem(key)); }
    catch { return 'system'; }
  }
  function tr(text) {
    if (typeof text !== 'string' || resolve(setting(), navigator.language) !== 'zh-Hans') return text;
    return Object.hasOwn(messages, text) ? messages[text] : text;
  }
  // Translate the format before inserting device names, paths, or diagnostic details.
  function fmt(text, args) {
    return tr(text).replace(/\{(\w+)\}/g, (token, name) => Object.hasOwn(args, name) ? String(args[name]) : token);
  }
  function displayDriverError(error) {
    if (typeof error !== 'string') return error;
    const parsed = /^(Installing the display driver failed|Removing the display driver failed|Couldn’t check the display driver|Couldn’t switch the virtual monitor): ([\s\S]*)$/.exec(error);
    if (!parsed) return tr(error);
    const [_, action, detail] = parsed;
    if (detail.includes('\uFFFD')) {
      const code = detail.match(/0x[a-f\d]{8}(?![a-f\d])/i)?.[0] || '';
      return code
        ? fmt('{action}. Windows returned unreadable error details (code: {code}).', {action: tr(action), code})
        : fmt('{action}. Windows returned unreadable error details. Check the Windows device installation log.', {action: tr(action)});
    }
    return fmt(action + ': {error}', {error: detail});
  }
  function set(value) {
    if (!options.includes(value) || value === setting()) return;
    localStorage.setItem(key, value);
    location.reload();
  }
  function addCard(body, UI) {
    const select = UI.el('select', {attrs: {'aria-label': tr('Language')}});
    for (const [value, text] of [['system', tr('Follow system')], ['zh-Hans', '简体中文'], ['en', 'English']]) {
      select.append(UI.el('option', {value, text}));
    }
    select.value = setting();
    select.addEventListener('change', () => set(select.value));
    body.append(UI.card(tr('Language'), [UI.row(tr('Language'), tr('Choose the language shown in DuoDesk'), [select])]));
  }
  function staticPage() {
    document.documentElement.lang = resolve(setting(), navigator.language);
    for (const element of document.querySelectorAll('[data-l10n]')) {
      for (const name of element.dataset.l10n.split(' ')) element.setAttribute(name, tr(element.getAttribute(name)));
    }
    for (const element of document.querySelectorAll('[data-l10n-text]')) element.textContent = tr(element.textContent);
  }
  globalThis.DuoDeskL10n = Object.freeze({tr, fmt, displayDriverError, setting, set, addCard, staticPage});
})();
