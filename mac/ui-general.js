// TwinDesk — Copyright (C) 2026 inukaasith. GPL-3.0, see LICENSE.
// General tab: permissions, app behaviour.
'use strict';

UI.tab({
  id: 'general',
  order: 100,
  title: DuoDeskL10n.tr('General'),
  desc: '',
  color: 'linear-gradient(#aeaeb2, #636366)',
  bottom: true,
  badge: (s) => {
    const p = s.permissions;
    if (p && (p.screen !== 'granted' || !p.accessibility || p.inputMonitoring === false)) return '!';
    return '';
  },
  build(body) {
    DuoDeskL10n.addCard(body, UI);
    const { el, api } = UI;
    const PERMS = [
      { kind: 'screen', label: DuoDeskL10n.tr('Screen Recording'), note: 'To share your screen' },
      { kind: 'accessibility', label: DuoDeskL10n.tr('Accessibility'), note: 'So the other computer can control this one' },
      { kind: 'inputMonitoring', label: DuoDeskL10n.tr('Input Monitoring'), note: 'To use this keyboard on the other computer' },
      // Every other permission a feature uses, in one place (each is asked for when the feature is used).
      { kind: 'localNetwork', label: DuoDeskL10n.tr('Local Network'), note: 'To find your other computers and phones', state: (s) => (s.discovery ? s.discovery.localNetwork !== false : null) },
      { kind: 'bluetooth', label: DuoDeskL10n.tr('Bluetooth'), note: 'For a phone or computer that isn’t on this network', state: (s) => (s.net && s.net.radio ? s.net.radio !== 'denied' && s.net.radio !== 'unauthorized' : null) },
      { kind: 'location', label: DuoDeskL10n.tr('Location'), note: 'To join a phone’s or PC’s Wi-Fi Direct (macOS shows Wi-Fi networks only with it)', state: () => null },
      { kind: 'fullDisk', label: DuoDeskL10n.tr('Full Disk Access'), note: 'Optional: to share any folder with the other computer', state: () => null },
    ];
    const perms = PERMS.map((p) => {
      const pill = el('span', { class: 'pill' });
      const row = UI.row(p.label, p.note, [pill, UI.button('Open', () => api.openSettings(p.kind), 'small')]);
      return { p, pill, row };
    });
    const helperRow = UI.row('Background helper', '');
    const helperVal = el('span', { class: 'value' });
    helperRow.querySelector('.controls').append(helperVal);
    const deviceName = el('span', { class: 'value' });
    const deviceRow = UI.row('Computer name', 'How other computers see this one', [deviceName]);
    const loginSw = UI.switch((v) => api.setApp({ openAtLogin: v }), { label: DuoDeskL10n.tr('Open at login') });
    const awakeSw = UI.switch((v) => api.setApp({ keepAwake: v }), { label: DuoDeskL10n.tr('Keep the display awake') });
    const hudSw = UI.switch((v) => api.setApp({ hud: v }), { label: DuoDeskL10n.tr('Show a popup when switching') });
    // Wake this Mac from the other computer; the Share menu entry.
    const wakeSw = UI.switch((v) => api.setWakeOnLan(v), { label: DuoDeskL10n.tr('Wake from the network') });
    const wakeRow = UI.row('Let {name} wake {me}', '', [wakeSw]);
    // Bluetooth when not on the same network: with phones (on unless switched off), with computers (off unless switched on).
    const bleSw = UI.switch((v) => api.setNet({ ble: v }), { label: DuoDeskL10n.tr('Bluetooth with phones') });
    const bleRow = UI.row('Bluetooth with phones', '', [bleSw]);
    const blePcSw = UI.switch((v) => api.setNet({ blePc: v }), { label: DuoDeskL10n.tr('Bluetooth with computers') });
    const blePcRow = UI.row('Bluetooth with computers', '', [blePcSw]);
    // Bluetooth off altogether while the session is on the same Wi-Fi (blepolicy.js wifiQuiet).
    const bleWifiSw = UI.switch((v) => api.setNet({ bleWifiOff: v }), { label: DuoDeskL10n.tr('Turn off Bluetooth on Wi-Fi connections') });
    const bleWifiRow = UI.row('Turn off Bluetooth on Wi-Fi connections', '', [bleWifiSw]);
    const shareRow = UI.row('DuoDesk in the Share menu', 'Share › DuoDesk sends files to the other computer',
      [UI.button('Extensions…', () => api.openSettings('extensions'), 'small')]);

    const media = UI.mediaControlsRow(); // a phone's media controls on the Phone page (shared/ui-nowplaying.js)
    // Appearance: the phone's wallpaper (settings.phone.wallpaper, was on the Phone page).
    const wallSw = UI.switch((v) => api.setPhone({ wallpaper: v }), { label: DuoDeskL10n.tr('Show the phone’s wallpaper') });
    const wallRow = UI.row('Show the phone’s wallpaper', 'On its tile and Overview. DuoDesk on the phone reads it once wireless debugging is set up', [wallSw]);
    // Overview: what it shows (settings.ui.overview).
    const parts = [['media', 'Now playing', 'What plays on the phone, with its controls'], ['qs', 'Quick actions', 'Wi-Fi, Bluetooth, torch, Do not disturb and more, with volume and ringer'],
      ['notifs', 'Latest notifications', 'The newest few, with Copy for one-time codes'], ['apps', 'Most used apps', 'The phone’s most used apps this week'],
      ['clipboard', 'Clipboard', 'Its recent items, while Clipboard is on'], ['files', 'Send files', 'A drop zone that sends files to the device']];
    const partSw = {};
    const partRows = parts.map(([k, label, hint]) => {
      partSw[k] = UI.switch((v) => api.setOverview({ [k]: v }), { label });
      return UI.row(label, hint, [partSw[k]]);
    });

    body.append(
      UI.card('Startup', [
        UI.row('Open at login', '', [loginSw]),
        UI.row('Keep the display awake', 'While connected', [awakeSw]),
      ]),
      UI.card('Appearance', [
        UI.row('Show a popup when switching', 'When the mouse and keyboard move between devices', [hudSw]),
        wallRow,
        media.el,
      ]),
      UI.card('Overview', partRows),
      UI.card('Network and Bluetooth', [bleRow, blePcRow, bleWifiRow, wakeRow, shareRow]),
      UI.card('Permissions', [
        ...perms.map((x) => x.row),
        UI.row('Changed a permission?', 'Restart to apply it', [UI.button('Restart', () => api.relaunch(), 'small')]),
      ]),
      UI.card('This computer', [deviceRow, helperRow]),
    );

    return (s) => {
      media.update(s);
      wallSw.set(!s.phone || !s.phone.settings || s.phone.settings.wallpaper !== false);
      const ov = (s.ui && s.ui.overview) || {};
      for (const k of Object.keys(partSw)) partSw[k].set(ov[k] !== false);
      for (const { p, pill } of perms) {
        const v = p.state ? p.state(s) : s.permissions[p.kind];
        const ok = p.kind === 'screen' ? v === 'granted' : v === true;
        const unknown = v === null || v === undefined || v === 'unknown';
        pill.className = `pill ${unknown ? 'muted' : ok ? 'good' : 'bad'}`;
        // macOS counts Accessibility as enough for TwinDesk's keyboard tap: Input Monitoring reads
        // as allowed then, with its own switch in System Settings still off (that's fine).
        const viaAx = p.kind === 'inputMonitoring' && ok && s.permissions.accessibility === true;
        pill.hidden = unknown && !!p.state; // macOS doesn't tell: Open shows it
        pill.textContent = unknown ? DuoDeskL10n.tr('Unknown') : viaAx ? 'Allowed by Accessibility' : ok ? DuoDeskL10n.tr('Allowed') : 'Not allowed';
      }
      if (s.app) {
        loginSw.set(s.app.openAtLogin);
        awakeSw.set(s.app.keepAwake);
        hudSw.set(s.app.hud !== false);
      }
      const w = s.wake || {};
      wakeSw.set(w.womp === true);
      wakeSw.disable(w.womp == null);
      wakeRow.setHint(w.womp == null ? 'Checking…' : 'Wake for network access. Asks for your password to change it');
      if (s.net) {
        bleSw.set(s.net.ble);
        blePcSw.set(s.net.blePc === true);
        bleWifiSw.set(s.net.bleWifiOff !== false);
        bleWifiRow.setHint(s.net.bleWifiOff === false ? 'Bluetooth stays on beside the Wi-Fi, the way back if it drops'
          : s.net.bleOff ? 'Off now: the session is on the same Wi-Fi. Bluetooth comes back when it ends'
            : 'On the same Wi-Fi network (not Wi-Fi Direct), Bluetooth goes off until the session ends. With a computer, phones can’t find this one meanwhile');
        const RADIO = { off: 'Bluetooth is off', unauthorized: 'Allow DuoDesk in System Settings › Privacy & Security › Bluetooth', unsupported: 'This Mac can’t advertise over Bluetooth' };
        bleRow.setHint(!s.net.ble ? 'Only phones on this network or a USB cable connect'
          : RADIO[s.net.radio] || 'Phones nearby connect over Bluetooth. Files and screens move to a direct Wi-Fi link for a while');
        blePcRow.setHint(s.net.blePc !== true ? 'Only computers on this network connect'
          : RADIO[s.net.radio] || 'PCs nearby connect over Bluetooth. Files and screens move to a direct Wi-Fi link for a while');
      }
      helperVal.textContent = s.helper && s.helper.running ? DuoDeskL10n.tr('Running') : DuoDeskL10n.tr('Not running');
      deviceName.textContent = s.macName || '';
    };
  },
});
