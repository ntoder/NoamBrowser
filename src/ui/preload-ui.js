const { contextBridge, ipcRenderer } = require('electron');

const INVOKE = new Set([
  'ui:paths', 'ui:suggest', 'ui:resolve-input', 'file:open-dialog', 'default-browser:status', 'default-browser:answer', 'default-browser:set', 'screenshare:answer', 'page:prompt-answer', 'history:add', 'history:meta', 'session:save', 'bookmarks:toggle', 'bookmarks:list',
  'shields:tab', 'shields:toggle-site', 'shields:forget-site', 'vpn:toggle', 'vpn:status', 'vpn:new-identity', 'vpn:set', 'settings:get',
  'settings:set', 'stats:get', 'downloads:list', 'downloads:action', 'private:clear', 'window:new', 'window:control', 'window:set-fullscreen',
  'page:zoom', 'page:save', 'page:menu', 'page:screenshot', 'shell:show', 'webview:prepare',
  'ui:popup-menu', 'password:answer', 'passwords:for-tab', 'passwords:fill', 'reader:check', 'reader:open', 'translate:detect', 'translate:page',
  'translate:restore', 'translate:languages', 'update:status', 'update:install', 'dark:toggle', 'dark:get', 'history:remove-url',
  'rates:get', 'reading:list', 'reading:add', 'reading:remove', 'reading:read', 'reading:has', 'reading:toggle', 'notes:get', 'notes:set', 'notes:all',
  'screentime:active', 'perf:metrics', 'perf:power', 'perf:history', 'perf:restore', 'perf:report', 'containers:prepare', 'containers:clear', 'tm:snap', 'tm:count', 'tm:watch', 'tm:watching', 'prices:detect', 'prices:track', 'focus:state', 'focus:start', 'focus:pause', 'focus:resume', 'focus:stop', 'focus:break', 'focus:skip-break', 'focus:add-time', 'focus:rate', 'focus:stats', 'devlab:attach', 'devlab:detach', 'devlab:cmd', 'devlab:scripts', 'devlab:cookies', 'devlab:pro', 'devlab:capture', 'sessions:save', 'sessions:list', 'sessions:get', 'sessions:delete', 'screenshot:capture', 'ext:active', 'ext:answer', 'ext:count', 'find:query', 'account:chat-id', 'account:chat-profile', 'account:findable', 'account:find', 'account:mail-send', 'account:mail-fetch', 'account:status', 'account:remote-tabs', 'account:send-tab', 'chat:load', 'chat:save', 'chat:wipe', 'chat:qr', 'chat:notify', 'chat:focused', 'ai:status', 'ai:page', 'ai:ollama-chat', 'ai:ollama-stop', 'ai:model-info', 'ai:model-delete', 'bm:folders', 'bm:add', 'bm:update', 'bm:remove', 'bm:move', 'bm:folder-new', 'bm:folder-rename', 'bm:folder-delete', 'bm:folder-move', 'bm:bar-order', 'bm:bar-place', 'share:info', 'forget:get', 'forget:set', 'forget:closed', 'tm:count',
]);
const EVENTS = new Set([
  'screenshare:pick', 'page:prompt', 'toast',
  'init', 'tab:open', 'shortcut', 'shields:update', 'vpn:status', 'settings:changed', 'bookmarks:changed', 'downloads:update',
  'permission:ask', 'stats:update', 'window:state', 'zoom:changed', 'password:offer', 'translate:progress', 'update:status', 'extras:changed', 'session:open', 'screentime:limit', 'qr:state', 'perf:heavy', 'perf:power', 'perf:action', 'prices:changed', 'focus:state', 'focus:done', 'devlab:event', 'devlab:explore-at', 'ext:confirm', 'ext:changed', 'dead:page', 'chat:open', 'chat:reload', 'account:status', 'ai:token', 'bookmarks:folders',
]);

contextBridge.exposeInMainWorld('nb', {
  invoke: (ch, ...a) => (INVOKE.has(ch) ? ipcRenderer.invoke(ch, ...a) : Promise.reject(new Error('unknown channel ' + ch))),
  on: (ch, fn) => { if (EVENTS.has(ch)) ipcRenderer.on(ch, (_e, ...a) => fn(...a)); },
  answerPermission: (id, allow, remember) => ipcRenderer.send('permission:answer', { id, allow, remember }),
  platform: process.platform,
});

// Chrome extension buttons (<browser-action-list>) in the toolbar
try { require('electron-chrome-extensions/browser-action').injectBrowserAction(); } catch (e) { console.error('extension buttons', e); }
