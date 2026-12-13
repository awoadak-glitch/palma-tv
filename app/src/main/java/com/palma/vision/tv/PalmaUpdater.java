package com.palma.vision.tv;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class PalmaUpdater {
    static final int PERMISSION_REQUEST=84;
    static final String ROOT="https://github.com/awoadak-glitch/palma-tv/releases/";
    final Activity host;
    final ExecutorService executor=Executors.newSingleThreadExecutor();
    private volatile String phase="idle",version,sha,notes="",error="";
    private volatile int code;
    private volatile long bytes,total;
    private volatile HttpsURLConnection connection;
    private volatile int generation;
    private boolean waitingForPermission;
    PalmaUpdater(Activity activity){host=activity;}
    synchronized String state(){
        try{
            JSONObject data=new JSONObject().put("version",BuildConfig.VERSION_NAME).put("phase",phase)
                .put("bytes",bytes).put("total",total).put("error",error);
            if(version!=null)data.put("available",new JSONObject().put("version",version).put("notes",notes));
            return data.toString();
        }catch(Exception e){return "{}";}
    }
    private HttpsURLConnection open(String address,int id)throws IOException {
        URL url=new URL(address);
        for(int i=0;i<6;i++){
            if(generation!=id)throw new InterruptedIOException();
            String domain=url.getHost().toLowerCase(Locale.ROOT);
            if(!url.getProtocol().equals("https") || url.getUserInfo()!=null ||
               (url.getPort()!=-1 && url.getPort()!=443) ||
               !(domain.equals("github.com") || domain.endsWith(".githubusercontent.com")))throw new IOException();
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();connection=c;
            c.setRequestProperty("User-Agent","movieverse/"+BuildConfig.VERSION_NAME);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(14000);c.setReadTimeout(30000);
            int status=c.getResponseCode();
            if(status==200)return c;
            String redirect=c.getHeaderField("Location");c.disconnect();
            if(status<300 || status>=400 || redirect==null)throw new IOException();
            url=new URL(url,redirect);
        }
        throw new IOException();
    }
    synchronized void check(){
        if(busy())return;
        int id=++generation;phase="checking";error="";version=null;bytes=total=0;
        executor.submit(()->{
            try{
                HttpsURLConnection c=open(ROOT+"latest/download/palma-tv.json",id);
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                try(InputStream in=c.getInputStream()){
                    byte[] buffer=new byte[4096];int n;
                    while((n=in.read(buffer))!=-1){if(out.size()+n>32768)throw new IOException();out.write(buffer,0,n);}
                }finally{c.disconnect();}
                JSONObject json=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
                String v=json.getString("version"),hash=json.getString("sha256");int vc=json.getInt("versionCode");long size=json.getLong("size");
                if(!v.matches("[0-9]+[.][0-9]+[.][0-9]+")||!hash.matches("[a-f0-9]{64}")||size<=0||size>220000000L||
                   !host.getPackageName().equals(json.getString("package")))throw new IOException();
                synchronized(this){
                    if(id!=generation)return;
                    if(vc<=BuildConfig.VERSION_CODE){phase="current";return;}
                    version=v;code=vc;sha=hash;notes=json.optString("notes","");total=size;phase="available";
                }
            }catch(Exception e){fail(id,"تعذر التحقق من التحديث. تأكد من اتصال الإنترنت وأعد المحاولة.");}
        });
    }
    private boolean busy(){return phase.equals("checking")||phase.equals("downloading")||phase.equals("verifying");}
    synchronized void cancel(){
        if(!busy())return;
        generation++;HttpsURLConnection c=connection;
        if(c!=null)new Thread(c::disconnect).start();
        bytes=0;phase=version==null?"idle":"available";
    }
    synchronized void close(){cancel();executor.shutdownNow();}
    private synchronized void fail(int id,String reason){if(generation==id){phase="error";error=reason;}}
    @SuppressWarnings("deprecation")
    private void validate(File file)throws Exception{
        PackageManager pm=host.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo installed=pm.getPackageInfo(host.getPackageName(),flags);
        PackageInfo update=pm.getPackageArchiveInfo(file.getAbsolutePath(),flags);
        if(update==null||!installed.packageName.equals(update.packageName)||update.versionCode!=code||code<=installed.versionCode||
            !version.equals(update.versionName))throw new SecurityException();
        Signature[] a=Build.VERSION.SDK_INT>=28?installed.signingInfo.getApkContentsSigners():installed.signatures;
        Signature[] b=Build.VERSION.SDK_INT>=28?update.signingInfo.getApkContentsSigners():update.signatures;
        if(a==null||a.length!=1||!Arrays.equals(a,b))throw new SecurityException();
    }
    synchronized void download(){
        if(version==null||busy()||phase.equals("ready"))return;
        int id=++generation;bytes=0;phase="downloading";error="";
        executor.submit(()->{
            File part=new File(host.getCacheDir(),"new-"+id+".apk");
            try{
                HttpsURLConnection c=open(ROOT+"download/v"+version+"/movieverse.apk",id);
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(part)){
                    byte[] buffer=new byte[65536];int n;long count=0;
                    while((n=in.read(buffer))!=-1){
                        count+=n;if(id!=generation||count>total)throw new IOException();
                        out.write(buffer,0,n);hash.update(buffer,0,n);bytes=count;
                    }
                    out.getFD().sync();
                }finally{c.disconnect();}
                synchronized(this){if(id!=generation)return;phase="verifying";}
                StringBuilder digest=new StringBuilder();
                for(byte b:hash.digest())digest.append(String.format(Locale.ROOT,"%02x",b&255));
                if(bytes!=total||!sha.equals(digest.toString()))throw new SecurityException();
                validate(part);
                synchronized(this){if(id!=generation)return;if(!part.renameTo(UpdateProvider.target(host)))throw new IOException();phase="ready";}
            }catch(Exception e){fail(id,"لم يكتمل تنزيل التحديث أو التحقق من توقيعه. أعد المحاولة.");}
            finally{part.delete();}
        });
    }
    void installAfterPermission(){if(waitingForPermission){waitingForPermission=false;if(Build.VERSION.SDK_INT<26||host.getPackageManager().canRequestPackageInstalls())install();}}
    void install(){
        if(!"ready".equals(phase)||!UpdateProvider.target(host).isFile())return;
        try{
            if(Build.VERSION.SDK_INT>=26&&!host.getPackageManager().canRequestPackageInstalls()){
                waitingForPermission=true;
                host.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+host.getPackageName())),PERMISSION_REQUEST);return;
            }
            host.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(UpdateProvider.APK,UpdateProvider.MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(Exception e){fail(generation,"تعذر فتح مثبّت أندرويد. يمكنك تثبيت الإصدار من رابط تنزيل movieverse.");}
    }
}
