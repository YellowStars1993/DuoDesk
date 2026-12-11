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
  globalThis.DuoDeskL10n = Object.freeze({tr, setting, set, addCard, staticPage});
})();
