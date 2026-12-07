(async () => {
  await noamReady;
  const icon = (d) => (/android/i.test(d.platform || d.name) ? '📱' : /mac/i.test(d.name) ? '💻' : '🖥️');
  const ago = (t) => { if (!t) return 'never'; const m = Math.round((Date.now() - t) / 60000); return m < 1 ? 'just now' : m < 60 ? m + ' min ago' : m < 1440 ? Math.round(m / 60) + ' h ago' : Math.round(m / 1440) + ' days ago'; };
  const fav = (u) => { try { return 'https://icons.duckduckgo.com/ip3/' + new URL(u).hostname + '.ico'; } catch { return ''; } };
  function render(r) {
    $('#last').textContent = r.signedIn ? 'Synced ' + ago(r.last) : '';
    if (!r.signedIn) { $('#view').innerHTML = `<div class="empty"><div class="big">☁️</div><h2>Sign in to see your devices</h2><p class="note">Sign in with the same NoamAccount on your computers and phone to see their tabs here and send tabs between them.</p><a class="btn primary" href="noam://account/">Sign in</a></div>`; $('#sync').hidden = true; return; }
    const phone = r.devices.some((d) => /android/i.test(d.platform || d.name));
    $('#view').innerHTML = (phone ? '' : `<div class="dev" style="display:flex;gap:16px;align-items:center;margin-top:16px"><img id="pqr" alt="" style="width:110px;height:110px;background:#fff;border-radius:12px;padding:4px"><div><h3>📱 Add your phone</h3><p class="note">Scan with your phone’s camera to get NoamBrowser for Android, then sign in with the same NoamAccount.</p></div></div>`) + `<div class="devs">${r.devices.map((d, i) => `<div class="dev"><header><span class="ico">${icon(d)}</span><div><h3>${esc(d.name)}${d.device === r.me ? '<span class="me">this computer</span>' : ''}</h3><small>Last synced ${ago(d.updated)}</small></div></header>
      ${d.device === r.me ? '<div class="none">Tabs on this computer show up on your other devices.</div>' : (d.tabs.length ? d.tabs.slice(0, 40).map((t) => `<div class="tab" data-url="${esc(t.url)}"><img src="${esc(fav(t.url))}" alt=""><span>${esc(t.title || t.url)}</span></div>`).join('') + (d.tabs.length > 1 ? `<button class="btn" data-all="${i}" style="margin-top:6px">Open all ${d.tabs.length}</button>` : '') : '<div class="none">No open tabs right now.</div>')}
      ${d.device === r.me ? '' : `<div class="send"><input class="field" placeholder="Paste a link to send here" data-to="${esc(d.device)}"><button class="btn primary" data-send="${esc(d.device)}">Send 📲</button></div>`}
    </div>`).join('')}</div>`;
    if (!phone) noam.invoke('devices:phone-qr').then((src) => { if (src && $('#pqr')) $('#pqr').src = src; }).catch(() => {});
    $$('.tab').forEach((el) => (el.onclick = () => window.open(el.dataset.url, '_blank')));
    $$('.tab img').forEach((img) => img.addEventListener('error', () => (img.style.visibility = 'hidden')));
    $$('[data-all]').forEach((b) => (b.onclick = () => r.devices[+b.dataset.all].tabs.forEach((t) => window.open(t.url, '_blank'))));
    $$('[data-send]').forEach((b) => (b.onclick = async () => {
      const inp = $(`input[data-to="${b.dataset.send}"]`); let url = inp.value.trim(); if (!url) return;
      if (!/^https?:\/\//.test(url)) url = 'https://' + url;
      const res = await noam.invoke('devices:send', { to: b.dataset.send, url, title: url }).catch((e) => ({ error: e.message }));
      inp.value = ''; inp.placeholder = res && res.ok ? '✓ Sent! It opens there the next time it syncs.' : (res && res.error) || 'Couldn’t send';
    }));
  }
  render(await noam.invoke('devices:list'));
  $('#sync').onclick = async () => { $('#sync').disabled = true; $('#sync').textContent = 'Syncing…'; render(await noam.invoke('devices:sync')); $('#sync').disabled = false; $('#sync').textContent = 'Sync now'; };
})();
