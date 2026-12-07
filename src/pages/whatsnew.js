(async () => {
  await noamReady;
  $('#android').onclick = () => window.open('https://github.com/ntoder/NoamBrowser/releases/latest', '_blank');
  $('#account').onclick = () => noam.invoke('tab:navigate', 'noam://account/');
  $('#done').onclick = () => noam.invoke('tab:navigate', 'noam://newtab/');
  $('#remote').onclick = () => window.open('noam://account/', '_blank');
})();
