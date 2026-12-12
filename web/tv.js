import {closePlayer} from './playback.js';
import {toast} from './lib.js';

const one=(s,root=document)=>root.querySelector(s);
const selectors='a[href],button,select,input:not([type=hidden]),textarea,summary,[tabindex="0"],label[for]';
const player=one('#player-dialog'),dialog=one('#dialog'),drawer=one('#sidebar');
const active=()=>document.activeElement;
const present=e=>e&&e.isConnected&&!e.disabled&&!e.closest('[hidden],[inert]')&&e.getClientRects().length&&getComputedStyle(e).visibility!=='hidden';
const scope=()=>player.open?player:dialog.open?dialog:drawer.classList.contains('open')?drawer:document;
function controls(root){
  return [...root.querySelectorAll(selectors)].filter(e=>present(e)&&e.id!=='drawer-shade'&&!e.matches('[data-hero-index]')&&(!e.closest('#sidebar')||root===drawer));
}
function focus(e) {
  if(!present(e))return false;
  if(e.tagName==='LABEL')e.tabIndex=0;
  e.focus({preventScroll:true});
  if(e.closest('#main,.settings-popover,.sidebar,.dialog,.bottom-nav')) {
    const box=e.getBoundingClientRect();
    const pad=e.closest('#main')?62:8;
    if(box.top<pad||box.bottom>innerHeight-pad||box.left<10||box.right>innerWidth-10)
      e.scrollIntoView({block:box.top<pad||box.bottom>innerHeight-pad?'center':'nearest',inline:'nearest',behavior:'instant'});
  }
  return active()===e;
}
let previous,quitAt=0,holdTimer,priorSpeed=1,held=false;
const remembered=new Map();
const mainFocus=()=>one('#main .hero-info a')||controls(one('#main'))[0];
function autoFocus(){
  const root=scope();
  if(root===player){
    if(present(one('.player-error:not([hidden])',player))&&!active()?.closest('.player-error'))focus(one('#player-retry'));
    return;
  }
  if(root===dialog||root===drawer){if(!root.contains(active())||!present(active()))focus(controls(root)[0]);return;}
  const memory=remembered.get(location.hash);
  if(memory&&(!present(active())||active()===document.body||active().matches('#main'))){
    const found=controls(one('#main')).find(e=>memory.href?e.getAttribute('href')===memory.href:e.textContent.trim()===memory.text);
    if(focus(found))return;
  }
  if(!present(active())||active()===document.body||active()===one('#main'))focus(mainFocus()||one('#bottom-nav .active')||one('#open-menu'));
}
let queued=false;
new MutationObserver(records=>{
  if(queued||records.every(r=>r.target.closest?.('#player-time,#play-toggle,#update-bytes')))return;
  queued=true;requestAnimationFrame(()=>{queued=false;autoFocus();});
}).observe(document.body,{childList:true,subtree:true,attributes:true,attributeFilter:['open','hidden','disabled']});
document.addEventListener('click',event=>{
  const e=event.target.closest(selectors);
  if(!e||e.closest('dialog'))return;
  previous=e;
  if(e.closest('#main')){
    remembered.set(location.hash,{href:e.getAttribute('href'),text:e.textContent.trim().slice(0,180)});
    if(remembered.size>100)remembered.delete(remembered.keys().next().value);
  }
},true);
for(const el of [dialog,player])el.addEventListener('close',()=>{if(scope()===document&&!focus(previous))autoFocus();});
window.addEventListener('hashchange',()=>{quitAt=0;requestAnimationFrame(()=>{if(!one('#main .skeleton'))autoFocus();});});
function move(key){
  const root=scope(),from=active(),horizontal=key==='ArrowLeft'||key==='ArrowRight',sign=key==='ArrowRight'||key==='ArrowDown'?1:-1;
  if(!from||from===document.body)return autoFocus();
  const inNav=from.closest('#bottom-nav');
  if(inNav){
    if(horizontal){focus(sign>0?from.previousElementSibling:from.nextElementSibling);return;}
    if(sign<0)focus(mainFocus()||one('#open-menu'));return;
  }
  if(root===document&&from.closest('#header')&&!horizontal&&sign>0){focus(mainFocus()||one('#bottom-nav .active'));return;}
  const row=from.closest('.rail,.spotlight-rail,.home-matches,.chips,.control-row,.library-tabs');
  if(horizontal&&row){
    const items=controls(row),index=items.indexOf(from),rtl=getComputedStyle(row).direction==='rtl';
    const next=items[index+(rtl?-sign:sign)];
    if(next){focus(next);return;}
    if(!from.closest('.control-row'))return;
  }
  const a=from.getBoundingClientRect(),ax=a.left+a.width/2,ay=a.top+a.height/2;
  let best,weight=Infinity;
  for(const e of controls(root)){
    if(e===from||e.contains(from)||from.contains(e)||e.closest('#bottom-nav'))continue;
    if(root===document&&from.closest('#main')&&e.closest('#header'))continue;
    const b=e.getBoundingClientRect(),dx=b.left+b.width/2-ax,dy=b.top+b.height/2-ay;
    if(!horizontal&&(b.right<=0||b.left>=innerWidth))continue;
    const along=(horizontal?dx:dy)*sign,side=Math.abs(horizontal?dy:dx);
    if(along<4)continue;
    const overlap=horizontal?Math.min(a.bottom,b.bottom)-Math.max(a.top,b.top):Math.min(a.right,b.right)-Math.max(a.left,b.left);
    if(horizontal&&overlap<0&&side>along)continue;
    const score=along+side*1.4+(overlap<0?100:0);
    if(score<weight){best=e;weight=score;}
  }
  if(focus(best))return;
  if(root===document&&!horizontal)focus(sign>0?one('#bottom-nav .active')||one('#bottom-nav a'):one('#open-menu')||one('#header a'));
}
function showControls(){one('.player-wrap')?.dispatchEvent(new Event('pointermove'));}
function media(keyCode){
  const video=one('video',player);if(!video)return;
  if(keyCode===126||(keyCode===85&&video.paused))video.play().catch(()=>{});
  else if(keyCode===127||keyCode===85)video.pause();
  else if(keyCode===89||keyCode===90)one(keyCode===89?'#seek-back':'#seek-forward')?.click();
  showControls();
}
function back(){
  if(player.open){
    const settings=one('.player-settings',player);
    if(settings?.open){settings.open=false;focus(one('.player-wrap',player));showControls();}
    else if(active().closest('.player-controls,.player-header')&&!present(one('.player-error:not([hidden])',player))){focus(one('.player-wrap',player));showControls();}
    else closePlayer();
    return true;
  }
  if(dialog.open){dialog.close();return true;}
  if(drawer.classList.contains('open')){one('.drawer-close').click();focus(one('#open-menu'));return true;}
  if(active()?.matches('input[type=text],input[type=search],textarea')){active().blur();focus(one('#bottom-nav .active'));return true;}
  if(!['#/home','#/',''].includes(location.hash)){
    if(history.length>1)history.back();else location.hash='#/home';
    return true;
  }
  if(!active().closest('#bottom-nav')){focus(one('#bottom-nav .active')||one('#bottom-nav a'));return true;}
  if(Date.now()-quitAt<2200)return false;
  quitAt=Date.now();toast('اضغط رجوع مرة أخرى للخروج');return true;
}
function releaseHold(toggle){
  if(!holdTimer)return;
  clearTimeout(holdTimer);holdTimer=null;
  const v=one('video',player);if(held&&v)v.playbackRate=priorSpeed;
  if(!held&&toggle)media(85);held=false;
  one('.speed-hold')?.setAttribute('hidden','');
}
const stop=e=>{e.preventDefault();e.stopImmediatePropagation();};
window.addEventListener('keydown',e=>{
  const key=e.key,ok=key==='Enter'||key==='Select'||e.keyCode===23,el=active();
  if(key==='Escape'||key==='GoBack'){stop(e);if(!e.repeat&&!back())window.PalmaNative.exit();return;}
  if(!key.startsWith('Arrow')&&!ok)return;
  if(el?.matches('textarea,input:not([type=range])')&&(ok||key==='ArrowLeft'||key==='ArrowRight'))return;
  if(el?.matches('select')&&ok)return;
  if(player.open){
    showControls();
    const menu=one('.player-settings',player);
    if(el?.matches('.player-wrap,video')||el===player){
      stop(e);
      if(ok){
        if(e.repeat||holdTimer)return;
        holdTimer=setTimeout(()=>{const v=one('video',player);if(!v||v.paused)return;held=true;priorSpeed=v.playbackRate;v.playbackRate=2;one('.speed-hold').hidden=false;},450);
      }else if(key==='ArrowLeft'||key==='ArrowRight')media(key==='ArrowLeft'?89:90);
      else if(key==='ArrowUp'){menu.open=true;focus(controls(one('.settings-popover'))[0]||one('summary',menu));}
      else focus(one('#play-toggle'));
      return;
    }
    if(el?.matches('#player-seek')&&['ArrowLeft','ArrowRight'].includes(key)){stop(e);media(key==='ArrowLeft'?89:90);return;}
    if(el?.matches('#volume-slider')&&['ArrowLeft','ArrowRight'].includes(key))return;
    if(menu?.open&&el?.closest('.settings-popover')&&!ok){
      stop(e);const all=controls(one('.settings-popover')),idx=all.indexOf(el);
      if(key==='ArrowUp'||key==='ArrowDown')focus(all[idx+(key==='ArrowDown'?1:-1)]||one('summary',menu));
      else if(el.tagName==='SELECT'){el.selectedIndex=Math.max(0,Math.min(el.options.length-1,el.selectedIndex+(key==='ArrowRight'?1:-1)));el.dispatchEvent(new Event('change'));}
      return;
    }
    if(el?.matches('summary')&&ok){stop(e);if(!e.repeat){menu.open=!menu.open;if(menu.open)focus(controls(one('.settings-popover'))[0]);}return;}
    if(el?.closest('.player-controls')&&key==='ArrowDown'&&!menu.open){stop(e);focus(one('.player-wrap',player));return;}
  }
  if(ok&&el?.matches(selectors)){stop(e);if(!e.repeat)el.click();return;}
  if(!ok){stop(e);move(key);}
},true);
window.addEventListener('keyup',e=>{if(holdTimer&&(e.key==='Enter'||e.key==='Select'||e.keyCode===23)){stop(e);releaseHold(true);}},true);
window.addEventListener('blur',()=>releaseHold(false));
for(const event of ['playing','pause','ended','emptied'])document.addEventListener(event,e=>{
  if(e.target.tagName==='VIDEO')window.PalmaNative?.keepScreenOn(event==='playing');
},true);
function remote(key,type,repeat){
  const el=active()||document.body;
  const editor=el.matches('textarea,input:not([type=range])');
  if(editor&&(key==='Enter'||key==='ArrowLeft'||key==='ArrowRight')||el.matches('select')&&key==='Enter')return false;
  if(key==='Enter'&&type==='keyup'&&holdTimer) {releaseHold(true);return true;}
  el.dispatchEvent(new KeyboardEvent(type,{key,code:key,bubbles:true,cancelable:true,repeat}));
  return true;
}
window.PalmaTV={back,media,remote};
requestAnimationFrame(autoFocus);
