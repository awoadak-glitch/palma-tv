package com.palma.vision.tv;
import android.app.*;
import android.content.Intent;
import android.os.*;
import android.util.Base64;
import android.view.KeyEvent;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

public final class PalmaSmokeTest extends Instrumentation {
    MainActivity screen;
    final StringBuilder report=new StringBuilder();
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    private String js(String source)throws Exception{
        CountDownLatch done=new CountDownLatch(1);AtomicReference<String> value=new AtomicReference<>("null");
        runOnMainSync(()->{if(screen.web==null){done.countDown();return;}screen.web.evaluateJavascript(source,v->{value.set(v);done.countDown();});});
        if(!done.await(5,TimeUnit.SECONDS))throw new Exception("WebView did not reply");
        return value.get();
    }
    private void check(String label,String expression,int timeout)throws Exception{
        long until=SystemClock.elapsedRealtime()+timeout*1000L;
        while(SystemClock.elapsedRealtime()<until){
            if("true".equals(js("!!("+expression+")"))){report.append(label).append(" OK\n");return;}
            Thread.sleep(250);
        }
        throw new AssertionError(label+" timed out. "+js("[document.readyState,document.body?.dataset.view,document.activeElement?.tagName,document.activeElement?.id,document.activeElement?.getAttribute('href'),document.hasFocus(),window._keys,document.querySelector('video')?.error?.code,document.querySelector('video')?.currentTime,window.innerWidth,window.innerHeight]"));
    }
    private void key(int code)throws Exception{
        long down=SystemClock.uptimeMillis();
        for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}){
            KeyEvent key=new KeyEvent(down,SystemClock.uptimeMillis(),action,code,0,0,-1,0,0,android.view.InputDevice.SOURCE_DPAD);
            runOnMainSync(()->screen.dispatchKeyEvent(key));
            Thread.sleep(action==KeyEvent.ACTION_DOWN?80:350);
        }
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Intent intent=new Intent(getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
            screen=(MainActivity)startActivitySync(intent);
            check("Engine, TV controls and home", "window.PalmaTV && document.querySelectorAll('#bottom-nav a').length>=9 && window.Hls && window.dashjs && window.mpegts",45);
            check("movieverse title and icon", "document.title.includes('movieverse') && document.querySelector('.mv-name img')?.naturalWidth===384 && document.querySelector('.mv-name')?.textContent.trim()==='movieverse'",10);
            if(!"movieverse".equals(screen.getApplicationInfo().loadLabel(screen.getPackageManager()).toString()))throw new AssertionError("Launcher label");
            js("window._keys=[];window.addEventListener('error',e=>_keys.push(e.message));const tvRemote=PalmaTV.remote;PalmaTV.remote=(k,t,r)=>{_keys.push(k+' '+t);return tvRemote(k,t,r)};window._catalog=null;setTimeout(()=>fetch('/api/catalog?provider=palma&route=api%2Fv2%2Fhome.php').then(async r=>{let j=await r.json();window._catalog=[r.status,j.code,j.data?.sections?.length]}),2500)");
            Thread.sleep(1800);
            js("document.querySelector('#bottom-nav a[href=\"#/search\"]').focus()");
            check("Focus search","document.activeElement.getAttribute('href')==='#/search' && document.hasFocus()",6);
            key(KeyEvent.KEYCODE_DPAD_LEFT);
            check("D-pad navigation","document.activeElement.getAttribute('href')==='#/settings'",5);
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check("Settings","document.querySelector('a[href=\"#/updates\"]') && document.body.dataset.view==='settings'",5);
            check("New settings and original library", "document.querySelector('.settings-list .mv-badge')?.naturalWidth>0 && document.querySelector('.settings-list').innerText.includes('تحديث movieverse') && !document.body.innerText.includes('بالما')",6);
            js("document.querySelector('a[href=\"#/updates\"]').focus()");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check("In-app updates","document.querySelector('#update-version')?.textContent.includes('"+BuildConfig.VERSION_NAME+"') && document.querySelector('.update-panel h2').textContent==='movieverse'",5);
            key(KeyEvent.KEYCODE_BACK);
            check("Back from updates","document.body.dataset.view==='settings'",6);
            js("window._health=null;fetch('/api/catalog?provider=no-such-provider&route=unknown').then(async r=>{window._health=r.status===400&&!!(await r.json()).error})");
            check("Private app API","window._health===true",10);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream input=getContext().getAssets().open("clip.mp4")){
                byte[] b=new byte[8192];int n;while((n=input.read(b))!=-1)bytes.write(b,0,n);
            }
            String clip=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
            js("window._clip=URL.createObjectURL(new Blob([Uint8Array.from(atob('"+clip+"'),c=>c.charCodeAt(0))],{type:'video/mp4'}))");
            check("Local clip","typeof window._clip==='string'",3);
            // Supply only the fixture's metadata and bytes. Exercise the normal episode view and Watch action.
            js("window._originalFetch=window.fetch.bind(window);window.fetch=(u,o)=>{let a=new URL(u,location.origin);if(a.pathname==='/api/catalog'&&a.searchParams.get('route')==='api/episodes/show.php'&&a.searchParams.get('id')==='3')return Promise.resolve(new Response(JSON.stringify({data:{episode_number:3,watch_links:[{server_name:'PALMA test',quality:'180p'}]}})));if(a.pathname==='/api/resolve'&&a.searchParams.get('id')==='local-test')return Promise.resolve(new Response(JSON.stringify({playable:window._clip,type:'video'})));return window._originalFetch(u,o)};location.hash='#/servers?provider=palma&kind=series&id=local-test&episode=3&title=movieverse'");
            check("Episode sources","document.querySelector('.server-row button')",6);
            js("document.querySelector('.server-row button').focus()");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check("movieverse player label","document.querySelector('.player-brand')?.textContent==='movieverse'",7);
            check("Integrated H.264 playback","document.querySelector('video')?.currentTime>0.2 && !document.querySelector('video').paused",16);
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check("Pause","document.querySelector('video')?.paused",5);
            key(KeyEvent.KEYCODE_DPAD_RIGHT);key(KeyEvent.KEYCODE_DPAD_RIGHT);
            check("Seek","document.querySelector('video')?.currentTime>=19",5);
            key(KeyEvent.KEYCODE_DPAD_UP);
            check("Playback options","document.querySelector('.player-settings').open",5);
            key(KeyEvent.KEYCODE_BACK);key(KeyEvent.KEYCODE_BACK);
            check("Close and save position","!document.querySelector('#player-dialog').open && JSON.parse(localStorage.getItem('palma.progress'))['palma:series:local-test:3'].time>=19",5);
            js("document.querySelector('.server-row button').focus()");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check("Resume in the same episode","document.querySelector('video')?.currentTime>=19",8);
            key(KeyEvent.KEYCODE_BACK);
            js("window.fetch=window._originalFetch;location.hash='#/home'");
            check("Return to home","document.body.dataset.view==='home'",5);
            Thread.sleep(2500);
            report.append("Catalogue HTTP status, code, section count ").append(js("window._catalog")).append("\n");
            result.putString("stream",report.toString()+"PALMA_TV_PASS\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable t){try{report.append("Catalogue ").append(js("window._catalog")).append("\n");}catch(Exception ignored){}result.putString("stream",report.toString()+"FAIL "+t.toString()+"\n");finish(Activity.RESULT_CANCELED,result);}
    }
}
