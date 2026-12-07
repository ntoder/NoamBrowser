// noam://privacy — what NoamBrowser's Shields blocked for you
(async () => {
  await noamReady;
  const n = (x) => Number(x || 0).toLocaleString();
  async function render() {
    const r = await noam.invoke('stats:report');
    const mb = r.bytes / 1048576, secs = Math.round(r.total / 4); // rough: about ¼ second per blocked request
    const days = []; for (let i = 6; i >= 0; i--) { const d = new Date(Date.now() - i * 864e5); const key = d.toISOString().slice(0, 10); days.push({ label: d.toLocaleDateString(undefined, { weekday: 'short' }), v: r.days[key] || 0 }); }
    const max = Math.max(1, ...days.map((d) => d.v)), tmax = Math.max(1, ...(r.top || []).map((t) => t.n));
    $('#view').innerHTML = `
      <div class="big"><b>${n(r.total)}</b><span>ads and trackers blocked since ${new Date(r.since).toLocaleDateString()}</span></div>
      <div class="kpis">
        <div class="k"><b>${n(r.today)}</b><span>blocked today</span></div>
        <div class="k"><b>${n(r.week)}</b><span>this week</span></div>
        <div class="k"><b>⏱ ${secs >= 3600 ? Math.round(secs / 3600) + ' h' : Math.round(secs / 60) + ' min'}</b><span>time saved (about)</span></div>
        <div class="k"><b>📶 ${mb >= 1024 ? (mb / 1024).toFixed(1) + ' GB' : Math.round(mb) + ' MB'}</b><span>data saved (about)</span></div>
        <div class="k"><b>${n(r.sites)}</b><span>tracking companies stopped</span></div>
      </div>
      <h2>Last 7 days</h2>
      <div class="chart">${days.map((d) => `<div class="c"><em>${d.v ? n(d.v) : ''}</em><i style="height:${Math.max(2, (d.v / max) * 100)}%"></i><small>${esc(d.label)}</small></div>`).join('')}</div>
      <h2>Who tried to track you most</h2>
      ${(r.top || []).length ? r.top.map((t) => `<div class="r"><span>${esc(t.site)}</span><i style="width:${Math.max(2, (t.n / tmax) * 100)}%"></i><b>${n(t.n)}</b></div>`).join('') : '<p class="note">Nothing yet. Browse a bit and come back.</p>'}
      <p class="note2">Counted on this computer only. Nothing about your browsing is ever sent anywhere.</p>`;
  }
  await render();
  setInterval(() => { if (!document.hidden) render(); }, 10000);
})();
