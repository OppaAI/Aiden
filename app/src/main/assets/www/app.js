// Aiden shell UI. Edit this file to learn JS.
// Native Kotlin bridge: window.AidenNative (TTS, model sync, overlay).
// Next: LiteRT-LM Gemma 4 E2B inference behind the same bridge, no Python.
const chat = document.getElementById('chat');
const statusEl = document.getElementById('status');

function addMsg(text, cls) {
  const div = document.createElement('div');
  div.className = 'msg ' + cls;
  div.textContent = text;
  chat.appendChild(div);
}
function reply(text) {
  // Shell stub until Gemma inference is wired.
  const answer = 'Certainly. I heard: "' + text + '". ' +
    'My Gemma brain is not wired yet, but protocol is ready.';
  addMsg('Aiden: ' + answer, 'aiden');
  if (window.AidenNative) AidenNative.speak(answer);
}
document.getElementById('form').addEventListener('submit', (e) => {
  e.preventDefault();
  const input = document.getElementById('input');
  const text = input.value.trim();
  if (!text) return;
  addMsg('You: ' + text, 'me');
  input.value = '';
  reply(text);
});
document.getElementById('avatar').addEventListener('click', () => {
  reply('At your service.');
});
document.getElementById('sync').addEventListener('click', () => {
  const url = document.getElementById('url').value.trim();
  if (!url) { onSyncProgress('Enter model URL first'); return; }
  onSyncProgress('Syncing… keep Wi-Fi on');
  if (window.AidenNative) AidenNative.syncModel(url);
});
document.getElementById('overlay').addEventListener('click', () => {
  if (window.AidenNative) AidenNative.showOverlay();
});
document.getElementById('hideOverlay').addEventListener('click', () => {
  if (window.AidenNative) AidenNative.hideOverlay();
});
function onSyncProgress(text) {
  document.getElementById('syncStatus').textContent = text;
  refreshStatus();
}
function refreshStatus() {
  statusEl.textContent = window.AidenNative
    ? AidenNative.modelStatus() : 'Browser preview: native bridge absent';
}
refreshStatus();
addMsg('Aiden: Good day. I am Aiden, your AI aide.', 'aiden');
