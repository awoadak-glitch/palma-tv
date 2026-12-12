import {createServer} from 'node:http';
import {readFile,writeFile,rename} from 'node:fs/promises';
import {join} from 'node:path';
import {timingSafeEqual} from 'node:crypto';
import {configureIdentityStore} from './web/server/palma/client.mjs';
import catalog from './web/api/catalog.js';
import resolve from './web/api/resolve.js';
import media from './web/api/media.js';

const [directory,token]=process.argv.slice(2);
if(!directory||!/^[a-f0-9]{64}$/.test(token))throw Error('Invalid private runtime parameters');
const identity=join(directory,'palma-device.json');
let saving=Promise.resolve();
async function atomicSave(file,value) {
  await writeFile(file+'.tmp',JSON.stringify(value),{mode:0o600});
  await rename(file+'.tmp',file);
}
configureIdentityStore({
  async load(){try{return JSON.parse(await readFile(identity,'utf8'));}catch(e){if(e.code==='ENOENT')return null;throw e;}},
  save(state){const snapshot=structuredClone(state);saving=saving.catch(()=>{}).then(()=>atomicSave(identity,snapshot));return saving;}
});
const handlers=new Map([['/api/catalog',catalog],['/api/resolve',resolve],['/api/media',media]]);
const server=createServer({maxHeaderSize:32768},async (req,res)=>{
  try {
    const credential=Buffer.from(req.headers['x-palma-session']||'');
    if(credential.length!==64||!timingSafeEqual(credential,Buffer.from(token))){res.writeHead(403);res.end();return;}
    if(!['GET','HEAD'].includes(req.method)){res.writeHead(405);res.end();return;}
    const route=new URL(req.url,'http://127.0.0.1').pathname;
    const handler=handlers.get(route);
    if(!handler){res.writeHead(404);res.end();return;}
    await handler(req,res);
  } catch {
    if(!res.headersSent){res.writeHead(502,{'Content-Type':'application/json; charset=utf-8'});res.end(JSON.stringify({error:'تعذّر الاتصال بالمصدر.'}));}
    else res.destroy();
  }
});
server.maxConnections=60;
server.listen(0,'127.0.0.1',async()=>{await atomicSave(join(directory,'runtime-ready.json'),{port:server.address().port,token});});
