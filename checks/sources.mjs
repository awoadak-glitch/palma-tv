/** Owner-operated connectivity check. No identifiers, URLs, device sessions or media are written to disk. */
import {spawnSync} from 'node:child_process';
import {catalogue} from '../upstream/app/web/api/catalog.js';
import resolve from '../upstream/app/web/api/resolve.js';
import media from '../upstream/app/web/api/media.js';
import {invokeHandler} from '../upstream/app/bridge.mjs';
const invoke=(fn,route)=>invokeHandler(fn,new Request('palma://app'+route));
const get=(route,p={})=>catalogue('palma','api/'+route,p);
const list=x=>x?.data?.items||x?.data||x?.items||[];
const diagnostic=e=>/^[A-Z_0-9]+$/.test(e?.code)?e.code:'UNAVAILABLE';
async function sample(kind,route,home){
  const items=list(await get(route,{page:'1',limit:'12'}));
  const id=kind==='series'?home.banners.find(v=>v.item_type==='series')?.item_id||items[0].id:items[0].id;
  let episode='',details;
  if(kind==='series'){
    const seasons=list(await get('seasons/',{series_id:id}));
    const episodes=list(await get('episodes/',{season_id:seasons[0].id,page:1,per_page:20}));
    episode=episodes[0].id;
    details=(await get('episodes/show.php',{id:episode})).data;
  }else details=(await get(route+'show.php',{id})).data;
  const records=details.watch_links||details.streams||details.sources||[];
  console.log(kind,'items',items.length,'sources',records.length);
  if(!records.length)return false;
  const index=Math.max(0,records.findIndex(x=>x.is_abr===1));
  const r=await invoke(resolve,'/api/resolve?'+new URLSearchParams({provider:'palma',kind,id,episode,index,target:'web'}));
  const body=await r.json();
  console.log(kind,'resolve',r.status,r.ok?body.type:diagnostic(body));
  if(!r.ok)return false;
  let path=body.playable;
  for(let depth=0;depth<4&&path?.startsWith('/api/media?');depth++){
    const stream=await invoke(media,path),mime=(stream.headers.get('content-type')||'').split(';')[0];
    if(!stream.ok){console.log(kind,'media',stream.status);return false;}
    if(mime.includes('mpegurl')){
      const playlist=await stream.text();
      path=playlist.split(/\r?\n/).find(s=>s&&!s.startsWith('#'));
      continue;
    }
    const reader=stream.body.getReader();
    const chunks=[];
    let size=0;
    while(size<3*1024*1024){
      const {value,done}=await reader.read();
      if(done)break;
      chunks.push(value);size+=value.length;
    }
    await reader.cancel().catch(()=>{});
    const result=spawnSync('ffmpeg',['-v','error','-protocol_whitelist','pipe','-i','pipe:0','-map','0:v:0',
        '-frames:v','1','-an','-vf','scale=2:2','-pix_fmt','rgb24','-f','rawvideo','pipe:1'],
        {input:Buffer.concat(chunks),timeout:12000,maxBuffer:2**20});
    const decoded=result.stdout?.length===12;
    console.log(kind,'media status',stream.status,'sample size',size,'decoded frame',decoded);
    return decoded;
  }
  return false;
}
async function run(){
  const home=(await get('v2/home.php')).data;
  console.log('home',home.sections.length,'sections',home.banners.length,'banners');
  let count=0;
  for(const [kind,route] of [['channel','channels/'],['movie','movies/'],['series','series/']]){
    try{if(await sample(kind,route,home))count++;}
    catch(e){console.log(kind,diagnostic(e));}
  }
  console.log('Playable samples',count,'of 3');
  return count;
}
run().then(count=>process.exit(count===3?0:1)).catch(e=>{console.log('Catalogue',diagnostic(e),e.status||0);process.exit(1);});
