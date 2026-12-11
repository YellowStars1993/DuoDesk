'use strict';

const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const test = require('node:test');
const base = path.join(__dirname, '../..');

function load({language = 'en-US', setting, failStorage = false} = {}) {
  let saved = setting;
  let reloads = 0;
  const context = vm.createContext({
    navigator: {language},
    localStorage: {
      getItem: () => { if (failStorage) throw new Error('denied'); return saved; },
      setItem: (k, v) => { assert.equal(k, 'duodesk.interfaceLanguage'); saved = v; },
    },
    location: {reload: () => { reloads += 1; }},
  });
  for (const file of ['i18n-zh.js', 'i18n.js']) {
    vm.runInContext(fs.readFileSync(path.join(base, 'shared', file), 'utf8'), context);
  }
  return {l: context.DuoDeskL10n, locale: () => saved, reloads: () => reloads};
}

test('defaults to system, supports forced English/Chinese and rejects invalid input', () => {
  assert.equal(load().l.tr('General'), 'General');
  assert.equal(load({language: 'zh-CN'}).l.tr('General'), '通用');
  assert.equal(load({language: 'zh-SG', setting: 'en'}).l.tr('General'), 'General');
  assert.equal(load({language: 'en-GB', setting: 'zh-Hans'}).l.tr('General'), '通用');
  assert.equal(load({setting: 'invalid', language: 'zh-CN'}).l.setting(), 'system');
  assert.equal(load({failStorage: true, language: 'zh-CN'}).l.tr('General'), '通用');
});

test('switch persists and requests one reload; unknown key falls back', () => {
  const a = load();
  a.l.set('zh-Hans');
  assert.equal(a.locale(), 'zh-Hans');
  assert.equal(a.l.tr('Add a device'), '添加设备');
  assert.equal(a.l.tr('Untranslated string'), 'Untranslated string');
  assert.equal(a.l.tr('toString'), 'toString');
  assert.equal(a.l.tr(null), null);
  a.l.set('zh-Hans');
  a.l.set('not-a-language');
  assert.equal(a.reloads(), 1);
});

test('all desktop entry points load dictionaries before app UI scripts', () => {
  for (const platform of ['mac', 'windows', 'linux']) {
    for (const mode of ['', 'mesh']) {
      const file = path.join(base, platform, mode, platform === 'mac' ? 'control.html' : 'app.html');
      const data = fs.readFileSync(file, 'utf8');
      assert.ok(data.indexOf('../shared/i18n-zh.js') > -1, file);
      assert.ok(data.indexOf('../shared/i18n-zh.js') < data.indexOf('../shared/i18n.js'), file);
      assert.ok(data.indexOf('../shared/i18n.js') < data.indexOf(platform === 'mac' ? 'src="control.js"' : 'src="ui-kit.js"'), file);
    }
  }
});

test('catalog entries preserve their placeholder names and match Android generation', () => {
  const rows = fs.readFileSync(path.join(base, 'localization/zh-Hans.tsv'), 'utf8').trimEnd().split('\n').map((line) => line.split('\t'));
  const extended = load({setting: 'zh-Hans'});
  const kotlin = fs.readFileSync(path.join(base, 'android/app/src/main/java/com/twindesk/android/ChineseCatalog.kt'), 'utf8');
  const escape = (value) => JSON.stringify(value).replaceAll('$', '\\$');
  for (const [english, chinese] of rows) {
    assert.equal(extended.l.tr(english), chinese, english);
    assert.deepEqual((english.match(/\{\w+\}/g) ?? []).sort(), (chinese.match(/\{\w+\}/g) ?? []).sort(), english);
    assert.ok(kotlin.includes(`${escape(english)} to ${escape(chinese)}`), english);
  }
});


test('live layouts localize app prose without modifying device names and diagnostic details', () => {
  const zh = load({setting: 'zh-Hans'}).l;
  const en = load({setting: 'en'}).l;
  const deviceName = 'PC $& {Windows}';
  const rawError = "Error in C:\\User Files\\{error}";
  assert.equal(zh.fmt('Ready, starts when {device} opens it', {device: deviceName}), '已准备就绪，PC $& {Windows} 打开后即开始共享');
  assert.equal(en.fmt('Ready, starts when {device} opens it', {device: deviceName}), 'Ready, starts when PC $& {Windows} opens it');
  assert.equal(zh.displayDriverError('Installing the display driver failed: ' + rawError), '安装虚拟显示驱动失败：' + rawError);
  assert.equal(en.displayDriverError('Installing the display driver failed: ' + rawError), 'Installing the display driver failed: ' + rawError);
  assert.equal(zh.tr('Installed. Adds the extra screen for Extend.'), '已安装。扩展模式下会添加一块虚拟显示器。');
});

test('pairing shortcut uses stable QR toggle semantics in either language', () => {
  const root = path.join(base, 'shared');
  const card = fs.readFileSync(path.join(root, 'ui-qrpair.js'), 'utf8');
  const action = fs.readFileSync(path.join(root, 'aurora-shell.js'), 'utf8');
  assert.match(card, /showBtn\.dataset\.qrPairToggle/);
  assert.match(card, /setAttribute\('aria-expanded', String\(open\)\)/);
  assert.match(action, /button\[data-qr-pair-toggle\]/);
  assert.match(action, /getAttribute\('aria-expanded'\) !== 'true'/);
});

test('graphics diagnostics keep readable text and codes, not replacement characters', () => {
  const en = load({setting: 'en'}).l;
  const zh = load({setting: 'zh-Hans'}).l;
  const readable = 'Installing the display driver failed: 访问被拒绝（0x80070005）';
  assert.equal(en.displayDriverError(readable), readable);
  assert.match(zh.displayDriverError(readable), /安装虚拟显示驱动失败：访问被拒绝（0x80070005）/);
  const corrupted = 'Installing the display driver failed: \uFFFD\uFFFD Open \uFFFD\uFFFD 0x80070005';
  for (const l of [en, zh]) {
    const message = l.displayDriverError(corrupted);
    assert.match(message, /0x80070005/);
    assert.doesNotMatch(message, /\uFFFD|Open/);
  }
  assert.match(zh.displayDriverError('Installing the display driver failed: \uFFFD'), /Windows 设备安装日志/);
});
