// NoamBrowser 3.4 — tabs across devices (your phone and your other computers, through your NoamAccount):
//   • Menu → "Tabs on your other devices": open any tab that's open on your phone or another computer
//   • right-click a tab → "Send to …": it opens on that device the next time it syncs
'use strict';
(() => {
  nb.on('toast', (msg) => toast(String(msg).slice(0, 160), 5000));
  const icon = (p) => (/android/i.test(p) ? '📱' : '💻');

  async function remoteMenu(x, y) {
    const r = await nb.invoke('account:remote-tabs').catch(() => null);
    if (!r || !r.signedIn) { toast('Sign in to your NoamAccount to see tabs from your phone and other computers'); newTab({ url: 'noam://account/' }); return; }
    if (!r.devices.length) { toast(r.targets.length ? 'No open tabs on your other devices right now' : 'Sign in on your phone or another computer to see its tabs here'); return; }
    const items = []; const urls = {};
    r.devices.forEach((d, i) => {
      if (i) items.push({ type: 'separator' });
      items.push({ id: 'h' + i, label: `${icon(d.platform || d.name)} ${d.name}`, enabled: false });
      d.tabs.slice(0, 25).forEach((t, k) => { const id = `t${i}-${k}`; urls[id] = t.url; items.push({ id, label: '   ' + (t.title || t.url).slice(0, 70) }); });
      if (d.tabs.length > 1) { const id = 'all' + i; urls[id] = d.tabs.map((t) => t.url); items.push({ id, label: `   Open all ${d.tabs.length}` }); }
    });
    items.push({ type: 'separator' }, { id: 'page', label: 'All my devices…' }); urls.page = 'noam://devices/';
    const id = await popup(items, x, y);
    if (!id || !urls[id]) return;
    for (const u of [].concat(urls[id])) newTab({ url: u, background: Array.isArray(urls[id]) });
  }

  const _shortcut = hooks.shortcut;
  hooks.shortcut = (key, mods) => {
    if (_shortcut && _shortcut(key, mods)) return true;
    if (key === 'remotetabs') { const r = $('#menu-btn').getBoundingClientRect(); remoteMenu(r.right - 320, r.bottom + 4); return true; }
    return false;
  };

  // right-click a tab → Send to <device>
  let targets = [];
  const refresh = () => nb.invoke('account:remote-tabs').then((r) => { targets = (r && r.signedIn && r.targets) || []; }).catch(() => {});
  refresh(); setInterval(refresh, 60000); nb.on('account:status', refresh);
  const _extra = hooks.tabMenuExtra;
  hooks.tabMenuExtra = (t) => {
    const base = _extra ? _extra(t) || [] : [];
    if (!targets.length || t.private || !/^https?:/.test(t.url || '')) return base;
    return [...base, { label: '📲 Send to device', submenu: targets.map((d) => ({ id: 'sendto:' + d.device, label: d.name })) }];
  };
  const _action = hooks.tabMenuAction;
  hooks.tabMenuAction = async (t, id) => {
    if (typeof id === 'string' && id.startsWith('sendto:')) {
      const d = targets.find((x) => x.device === id.slice(7));
      const r = await nb.invoke('account:send-tab', { to: id.slice(7), url: t.url, title: t.title }).catch((e) => ({ error: e.message }));
      toast(r && r.ok ? `📲 Sent to ${d ? d.name : 'your device'}. It opens there the next time it syncs.` : (r && r.error) || 'Couldn’t send');
      return true;
    }
    return _action ? _action(t, id) : false;
  };

  const _cmds = commands;
  commands = function () {
    return [..._cmds(),
      CMD('remotetabs', 'Tabs on your other devices 📲', '', () => hooks.shortcut('remotetabs', {}), 'globe'),
      ...targets.map((d) => CMD('sendto-' + d.device, `Send this tab to ${d.name} 📲`, '', () => hooks.tabMenuAction(state.active, 'sendto:' + d.device), 'globe')),
    ];
  };
})();
