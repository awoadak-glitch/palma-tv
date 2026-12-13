"""Bring the pinned, shared movieverse player and UI into the Android package."""
from pathlib import Path
from shutil import copy2, copytree, rmtree
import os, json
root = Path(__file__).resolve().parents[1]
os.chdir(root)
metadata=json.loads(Path('version.json').read_text())
upstream=Path(os.environ.get('PALMA_UPSTREAM','upstream'))/'app/web'
base=Path('build/assets/node')
if base.exists(): rmtree(base)
copytree(upstream, base/'web')
public=base/'web/public'
copy2('runtime/boot.mjs',base/'boot.mjs')
(base/'package.json').write_text('{"type":"module","private":true}\n')
for path in Path('web').iterdir():
    if path.is_file():copy2(path,public/path.name)
Path('app/src/main/res/drawable-nodpi').mkdir(exist_ok=True)
Path('app/src/main/res/drawable/palma_logo.png').unlink(missing_ok=True)
copy2(public/'assets/movieverse.png','app/src/main/res/drawable-nodpi/movieverse.png')
copy2('version.json',public/'version.json')
def edit(file, pairs):
    p=public/file
    s=p.read_text()
    for a,b in pairs:
        if a not in s:raise RuntimeError(f'PALMA changed: {file}: {a[:70]}')
        s=s.replace(a,b)
    p.write_text(s)
edit('index.html', [('<link rel="manifest" href="/manifest.webmanifest">',''),
    ('<script type="module" src="/app.js"></script>','<link rel="stylesheet" href="/tv.css">\n  <script type="module" src="/app.js"></script>\n  <script type="module" src="/tv.js"></script>'),
    ('width=device-width,initial-scale=1,viewport-fit=cover','width=device-width,initial-scale=1,viewport-fit=cover')])
edit('app.js', [
    ("if(location.protocol==='palma:'){","if(window.PalmaNative){"),
    ("'movieverse · Windows'","'movieverse · '+JSON.parse(window.PalmaNative.getUpdateState()).version"),
    ("fetch('/api/desktop/updates').then(r=>r.json()).then(s=>{if(about?.isConnected&&s.version)about.querySelector('p').textContent='movieverse · '+s.version;}).catch(()=>{});",""),
    ("if(!document.hidden&&!document.querySelector('dialog[open]'))","if(!document.hidden&&!el.contains(document.activeElement)&&!document.querySelector('dialog[open]'))"),
    ("const url='https://github.com/awoadak-glitch/palma-windos/releases/latest/download/movieverse-Windows-x64.zip';","const url='https://github.com/awoadak-glitch/palma-tv/releases/latest/download/movieverse.apk';"),
    ("const url=URL.createObjectURL(new Blob([JSON.stringify(j,null,2)],{type:'application/json'}));","if(window.PalmaNative){window.PalmaNative.exportData(JSON.stringify(j));return;}const url=URL.createObjectURL(new Blob([JSON.stringify(j,null,2)],{type:'application/json'}));"),
    ("محفوظان على هذا الجهاز.","محفوظان على هذا التلفاز."),
    ("else if(name==='player-setup')playerSetup();","else if(name==='player-setup')settings();")
])
p=public/'player.js'
s=p.read_text()
start=s.index('    const target=')
end=s.index('\n',start)
s=s[:start]+"    const target='browser';"+s[end:]
start=s.index("      modal('الرابط جاهز'")
end=s.index('    }else if(target',start)
s=s[:start]+"""      if(!downloadURL?.startsWith('/api/media?')||['hls','dash','mpegts','flv'].includes(media.type)){
        modal('التنزيل', '<p>هذا المصدر يقدّم بثًا متدفقًا. اختر سيرفر تنزيل بملف فيديو مباشر.</p>',[{text:'رجوع',run:d=>d.close()}]);
      }else{
        modal('تنزيل الفيديو','<p>'+esc(item.title)+'</p>',[{text:'بدء التنزيل',primary:true,run:d=>{window.PalmaNative.saveVideo(downloadURL);d.close();}},{text:'رجوع',run:d=>d.close()}]);
      }
"""+s[end:]
s=s.replace("}else if(target!=='browser')openExternal(media,item,episode,target);\n    else openPlayer", "}else openPlayer")
s=s.split('function openExternal(')[0].replace("import {playbackTarget,mxPlayerLink,awrPlayerLink} from './external-player.js';","")
p.write_text(s)
edit('playback.js',[
    ('Space تشغيل / إيقاف · ضغط مطوّل 2× · الأسهم للتقديم والصوت · F ملء الشاشة','OK تشغيل وإيقاف · ضغط مطوّل 2× · يمين ويسار 10 ثوانٍ · أعلى للإعدادات · أسفل للتحكم'),
    ('maxBufferLength:35,enableWorker:true,backBufferLength:30','maxBufferLength:25,enableWorker:true,backBufferLength:15'),
    ("document.addEventListener('keydown',event=>{","document.addEventListener('keydown',event=>{\n  if(window.PalmaTV&&event.key.startsWith('Arrow'))return;")
])
edit('lib.js',[("q.size?'?'+q:''","q.toString()?'?'+q:''")])
config=Path('build/generated/com/palma/vision/tv/BuildConfig.java')
config.parent.mkdir(parents=True,exist_ok=True)
config.write_text('package com.palma.vision.tv;\nfinal class BuildConfig { static final String VERSION_NAME="'+metadata['version']+'"; static final int VERSION_CODE='+str(metadata['versionCode'])+'; }\n')
for name in ('hls.min.js','dash.all.min.js','mpegts.min.js','movieverse.png'):
    assert (public/'assets'/name).read_bytes()==(upstream/'public/assets'/name).read_bytes()
print('Prepared movieverse TV', metadata['version'], 'from', metadata['desktop'])
