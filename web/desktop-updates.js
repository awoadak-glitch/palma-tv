export function reportDesktopReady(){}
export function renderDesktopUpdates(container){
  const native=window.PalmaNative;
  container.innerHTML=`<section class="update-panel info-panel"><h2>PALMA VISION TV</h2>
    <p id="update-version"></p><p id="update-status" role="status"></p>
    <progress id="update-progress" max="100" hidden></progress><p id="update-bytes"></p><pre id="update-notes"></pre>
    <div class="update-actions"><button id="update-check" class="btn outline">التحقق من التحديث</button>
    <button id="update-download" class="btn primary" hidden>تنزيل التحديث</button>
    <button id="update-restart" class="btn primary" hidden>تثبيت التحديث</button>
    <button id="update-cancel" class="btn outline" hidden>إلغاء</button></div>
    <p>يحتفظ التحديث بالمفضلة وسجل المشاهدة. وافق على التثبيت عندما يطلب أندرويد ذلك.</p></section>`;
  const el=id=>container.querySelector('#update-'+id);
  let last='';
  function draw(){
    if(!container.isConnected)return;
    const raw=native.getUpdateState();if(raw===last)return;last=raw;
    const s=JSON.parse(raw),busy=['checking','downloading','verifying'].includes(s.phase),ready=s.phase==='ready';
    el('version').textContent='الإصدار الحالي '+s.version;
    el('status').textContent=({idle:'يمكنك التحقق من وجود إصدار جديد.',checking:'جارٍ التحقق…',current:'أنت تستخدم أحدث إصدار منشور.',available:'يتوفر الإصدار '+s.available?.version,downloading:'جارٍ تنزيل التحديث…',verifying:'جارٍ التحقق من الملف والتوقيع…',ready:'التحديث جاهز للتثبيت.',error:s.error})[s.phase];
    el('notes').textContent=s.available?.notes||'';
    el('progress').hidden=s.phase!=='downloading';el('progress').value=s.total?s.bytes*100/s.total:0;
    el('bytes').textContent=s.phase==='downloading'?((s.bytes/1048576).toFixed(1)+' / '+(s.total/1048576).toFixed(1)+' MB'):'';
    el('check').hidden=busy||ready;el('cancel').hidden=!busy;
    el('restart').hidden=!ready;el('download').hidden=!s.available||busy||ready;
    if(!container.contains(document.activeElement)||document.activeElement.hidden){
      const action=ready?'restart':busy?'cancel':s.available?'download':'check';
      if(container.contains(document.activeElement)||document.activeElement===document.body)el(action).focus();
    }
  }
  for(const [name,method] of Object.entries({check:'checkUpdate',download:'downloadUpdate',restart:'installUpdate',cancel:'cancelUpdate'})){
    el(name).onclick=()=>{native[method]();draw();};
  }
  (function poll(){if(container.isConnected){draw();setTimeout(poll,500);}})();
}
