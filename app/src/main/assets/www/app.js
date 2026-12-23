// Aiden LFM3-Omni UI. Native bridge: mic 16k, camera frame, model sync, overlay.
const chat=document.getElementById('chat'),statusEl=document.getElementById('status');
let useCamera=false,cameraPending=false;
function addMsg(t,c){const d=document.createElement('div');d.className='msg '+c;d.textContent=t;chat.appendChild(d);}
function onStatus(t){statusEl.textContent=t;}
function onReply(t){addMsg('Aiden: '+t,'aiden');onStatus('Ready');}
document.getElementById('form').addEventListener('submit',e=>{e.preventDefault();
 const i=document.getElementById('input'),t=i.value.trim();if(!t)return;
 addMsg('You: '+t,'me');i.value='';if(window.AidenNative)AidenNative.ask(t,useCamera);});
document.getElementById('avatar').addEventListener('click',()=>{
 if(window.AidenNative)AidenNative.talk(useCamera);});
function setCamera(on){useCamera=on;cameraPending=false;
 document.getElementById('camera').textContent=on?'Camera: ON':'Camera: off';}
function onCameraState(on){setCamera(on);if(!on)onStatus('Camera off');}
document.getElementById('camera').addEventListener('click',()=>{
 if(cameraPending)return;
 if(useCamera){setCamera(false);if(window.AidenNative)AidenNative.cameraOff();}
 else{cameraPending=true;document.getElementById('camera').textContent='Camera: …';
  if(window.AidenNative)AidenNative.cameraOn();else setCamera(false);}});
document.getElementById('sync').addEventListener('click',()=>{
 const u=document.getElementById('url').value.trim();
 if(!u){onSyncProgress('Enter base URL first');return;}
 onSyncProgress('Syncing LFM3-Omni + mmproj…');
 if(window.AidenNative)AidenNative.syncModel(u);});
document.getElementById('overlay').addEventListener('click',()=>window.AidenNative&&AidenNative.showOverlay());
document.getElementById('hideOverlay').addEventListener('click',()=>window.AidenNative&&AidenNative.hideOverlay());
function onSyncProgress(t){document.getElementById('syncStatus').textContent=t;refreshStatus();}
function refreshStatus(){statusEl.textContent=window.AidenNative?AidenNative.modelStatus():'Browser preview';}
refreshStatus();addMsg('Aiden: Good day. Tap me to talk.','aiden');
