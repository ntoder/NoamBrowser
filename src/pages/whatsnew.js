(async () => {
  await noamReady;
  $('#android').onclick = () => window.open('https://noamtoder.com/get/noambrowser', '_blank');
  noam.invoke('devices:phone-qr').then((src) => { if (src) $('#qr').src = src; else $('.qr').hidden = true; }).catch(() => { $('.qr').hidden = true; });
  $('#account').onclick = () => noam.invoke('tab:navigate', 'noam://account/');
  $('#done').onclick = () => noam.invoke('tab:navigate', 'noam://newtab/');
  $('#remote').onclick = () => noam.invoke('tab:navigate', 'noam://devices/');
  $('#devices').onclick = () => noam.invoke('tab:navigate', 'noam://devices/');
})();
