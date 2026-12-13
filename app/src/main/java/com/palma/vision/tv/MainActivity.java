package com.palma.vision.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    public static final String ORIGIN = "https://app.palma.local";
    private static final String CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' https: data:; font-src 'self'; connect-src 'self' https:; media-src 'self' https: blob:; worker-src 'self' blob:; object-src 'none'; frame-src 'none'; base-uri 'self'; form-action 'none'";
    WebView web;
    private PalmaRuntime.State runtime;
    private PalmaUpdater updater;
    private FrameLayout root;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private ValueCallback<Uri[]> fileCallback;
    private String exportText;
    private void exportLibrary(String text){
        if(text==null||text.length()>4*1024*1024||exportText!=null)return;
        try{
            exportText=text;
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"movieverse-library.json"),73);
        }catch(Exception e){exportText=null;Toast.makeText(this,"لا يتوفر مدير ملفات للتصدير على هذا التلفاز.",Toast.LENGTH_LONG).show();}
    }
    private static final Map<String,String> TYPES = new HashMap<>();
    static {
        TYPES.put("html","text/html"); TYPES.put("js","text/javascript"); TYPES.put("mjs","text/javascript");
        TYPES.put("css","text/css"); TYPES.put("json","application/json"); TYPES.put("webmanifest","application/manifest+json");
        TYPES.put("png","image/png"); TYPES.put("webp","image/webp"); TYPES.put("svg","image/svg+xml"); TYPES.put("ttf","font/ttf");
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::onBackPressed);
        
        immersive();
        root = new FrameLayout(this); root.setBackgroundColor(Color.rgb(12,20,34)); setContentView(root);
        LinearLayout splash = new LinearLayout(this);
        splash.setOrientation(LinearLayout.VERTICAL); splash.setGravity(Gravity.CENTER);
        splash.setBackgroundColor(Color.rgb(1,2,13));
        ImageView emblem = new ImageView(this);
        emblem.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        int iconSize = Math.round(132 * getResources().getDisplayMetrics().density);
        splash.addView(emblem, new LinearLayout.LayoutParams(iconSize, iconSize));
        TextView loading = new TextView(this);
        loading.setText("movieverse\nجارٍ التحضير…"); loading.setTextColor(Color.WHITE);
        loading.setTextSize(22); loading.setGravity(Gravity.CENTER);
        splash.addView(loading);
        root.addView(splash,new FrameLayout.LayoutParams(-1,-1));
        updater = new PalmaUpdater(this);
        PalmaRuntime.start(this).whenComplete((value,error) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (error != null) {
                loading.setText("تعذر بدء movieverse. أغلق التطبيق وافتحه مجددًا.\n" + error.getClass().getSimpleName());
                return;
            }
            runtime = value; root.removeView(splash); createWebView();
        }));
    }

    @SuppressWarnings("deprecation")
    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @SuppressWarnings({"SetJavaScriptEnabled","deprecation"})
    private void createWebView() {
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(12,20,34)); web.setFocusable(true); web.setFocusableInTouchMode(true);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false); settings.setAllowFileAccess(false); settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false); settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false); settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setUseWideViewPort(true); settings.setLoadWithOverviewMode(true);
        settings.setUserAgentString(settings.getUserAgentString() + " movieverse/" + BuildConfig.VERSION_NAME);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        WebView.setWebContentsDebuggingEnabled(false);
        web.addJavascriptInterface(new NativeBridge(),"PalmaNative");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) { return intercept(request); }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (isApp(uri) && "/".equals(uri.getPath())) return false;
                if (!isApp(uri) && request.hasGesture() && "https".equals(uri.getScheme())) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW,uri)); } catch (Exception ignored) { }
                }
                return true;
            }
            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) { handler.cancel(); }
            @Override public void onPageFinished(WebView view,String url) { if (isApp(Uri.parse(url))) view.requestFocus(); }
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                root.removeView(view); view.destroy(); web=null;
                new AlertDialog.Builder(MainActivity.this).setMessage("توقف عرض movieverse. سيتم فتحه من جديد مع الاحتفاظ ببياناتك.")
                    .setPositiveButton("فتح movieverse",(d,w)->createWebView()).setNegativeButton("خروج",(d,w)->finish()).show();
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view,CustomViewCallback callback) {
                if (customView != null) { callback.onCustomViewHidden(); return; }
                customView=view;customCallback=callback;root.addView(view,new FrameLayout.LayoutParams(-1,-1));web.setVisibility(View.GONE);immersive();
            }
            @Override public void onHideCustomView() { hideCustomView(); }
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params) {
                if(fileCallback!=null)fileCallback.onReceiveValue(null);fileCallback=callback;
                try { startActivityForResult(params.createIntent(),72); return true; }
                catch(Exception e){fileCallback=null;return false;}
            }
            @Override public void onPermissionRequest(PermissionRequest request) { request.deny(); }
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->download(url,disposition,mime));
        root.addView(web,new FrameLayout.LayoutParams(-1,-1));
        web.loadUrl(ORIGIN+"/#/home");
    }

    private static boolean isApp(Uri uri) { return "https".equals(uri.getScheme()) && "app.palma.local".equals(uri.getHost()) && (uri.getPort()==-1||uri.getPort()==443); }
    private static WebResourceResponse errorResponse(int status,String message) {
        return new WebResourceResponse("text/plain","UTF-8",status,"Error",Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(message.getBytes(StandardCharsets.UTF_8)));
    }
    private WebResourceResponse intercept(WebResourceRequest request) {
        Uri uri=request.getUrl();
        if (!isApp(uri)) return !request.isForMainFrame() && "https".equals(uri.getScheme()) ? null : errorResponse(403,"Blocked");
        if (!"GET".equals(request.getMethod()) && !"HEAD".equals(request.getMethod())) return errorResponse(405,"Method not allowed");
        String path=uri.getPath();
        if (path==null || path.contains("..") || path.contains("\\") || path.indexOf('\0')>=0) return errorResponse(400,"Invalid path");
        try {
            if (path.startsWith("/api/")) {
                final HttpURLConnection connection=(HttpURLConnection)new URL("http://127.0.0.1:"+runtime.port+uri.getEncodedPath()+(uri.getEncodedQuery()==null?"":"?"+uri.getEncodedQuery())).openConnection();
                connection.setRequestMethod(request.getMethod());connection.setConnectTimeout(8000);connection.setReadTimeout(65000);connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("X-Palma-Session",runtime.token);
                for(Map.Entry<String,String> entry:request.getRequestHeaders().entrySet()) {
                    if (entry.getKey().equalsIgnoreCase("Range") || entry.getKey().equalsIgnoreCase("If-None-Match")) connection.setRequestProperty(entry.getKey(),entry.getValue());
                }
                int status=connection.getResponseCode();
                if(status>=300 && status<400){connection.disconnect();return errorResponse(502,"Unexpected redirect");}
                String type=connection.getContentType();if(type==null)type="application/octet-stream";
                Map<String,String> headers=new HashMap<>();
                for(Map.Entry<String,List<String>> entry:connection.getHeaderFields().entrySet()) if(entry.getKey()!=null && entry.getValue()!=null && !entry.getKey().equalsIgnoreCase("Transfer-Encoding") && !entry.getKey().equalsIgnoreCase("Connection") && !entry.getKey().equalsIgnoreCase("Content-Encoding"))headers.put(entry.getKey(),android.text.TextUtils.join(", ",entry.getValue()));
                headers.put("X-Content-Type-Options","nosniff");headers.put("Access-Control-Allow-Origin",ORIGIN);
                InputStream input=status>=400?connection.getErrorStream():connection.getInputStream();
                if(input==null)input=new ByteArrayInputStream(new byte[0]);
                return new WebResourceResponse(type.split(";")[0],null,status,connection.getResponseMessage()==null?"Response":connection.getResponseMessage(),headers,new FilterInputStream(input){@Override public void close()throws IOException{try{super.close();}finally{connection.disconnect();}}});
            }
            String file=path.equals("/")?"index.html":path.substring(1);
            String extension=file.substring(file.lastIndexOf('.')+1);
            Map<String,String> headers=new HashMap<>();headers.put("Content-Security-Policy",CSP);headers.put("Cache-Control","no-cache");headers.put("X-Content-Type-Options","nosniff");
            return new WebResourceResponse(TYPES.getOrDefault(extension,"application/octet-stream"),"UTF-8",200,"OK",headers,getAssets().open("node/web/public/"+file));
        }catch(Exception e){return errorResponse(path.startsWith("/api/")?502:404,"Unavailable");}
    }

    private void download(String address,String disposition,String mime) {
        try {
            Uri uri=Uri.parse(address);
            if(!isApp(uri) || !uri.getPath().equals("/api/media")) { Toast.makeText(this,"جهّز رابط التنزيل من صفحة السيرفرات.",Toast.LENGTH_LONG).show();return; }
            Uri local=Uri.parse("http://127.0.0.1:"+runtime.port+uri.getEncodedPath()+"?"+uri.getEncodedQuery());
            DownloadManager.Request request=new DownloadManager.Request(local).addRequestHeader("X-Palma-Session",runtime.token);
            String name=URLUtil.guessFileName(address,disposition,mime);
            request.setTitle(name).setMimeType(mime).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(this,Environment.DIRECTORY_DOWNLOADS,name);
            ((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(request);
            Toast.makeText(this,"بدأ التنزيل. أبقِ movieverse مفتوحًا حتى يكتمل.",Toast.LENGTH_LONG).show();
        }catch(Exception e){Toast.makeText(this,"تعذر بدء التنزيل.",Toast.LENGTH_LONG).show();}
    }

    final class NativeBridge {
        @JavascriptInterface public void saveVideo(String path){
            if(path!=null&&path.startsWith("/api/media?")&&path.length()<24576)runOnUiThread(()->download(ORIGIN+path,"attachment; filename=movieverse-"+System.currentTimeMillis()+".mp4","video/mp4"));
        }
        @JavascriptInterface public void exportData(String text){runOnUiThread(()->exportLibrary(text));}
        @JavascriptInterface public void keepScreenOn(boolean active){ runOnUiThread(()->{if(web!=null)web.setKeepScreenOn(active);}); }
        @JavascriptInterface public String getUpdateState(){return updater.state();}
        @JavascriptInterface public void checkUpdate(){updater.check();}
        @JavascriptInterface public void downloadUpdate(){updater.download();}
        @JavascriptInterface public void installUpdate(){runOnUiThread(()->updater.install());}
        @JavascriptInterface public void cancelUpdate(){updater.cancel();}
        @JavascriptInterface public void exit(){runOnUiThread(()->finish());}
    }
    private void hideCustomView(){if(customView==null)return;root.removeView(customView);customView=null;if(web!=null)web.setVisibility(View.VISIBLE);if(customCallback!=null)customCallback.onCustomViewHidden();customCallback=null;immersive();}
    @Override public void onBackPressed(){if(customView!=null){hideCustomView();return;}if(web!=null)web.evaluateJavascript("window.PalmaTV ? window.PalmaTV.back() : false",value->{if(!"true".equals(value))finish();});else finish();}
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(focused) { immersive(); if(web!=null&&customView==null) web.requestFocus(); }
    }
    private static String remoteKey(int code) {
        switch(code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return "ArrowLeft";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "ArrowRight";
            case KeyEvent.KEYCODE_DPAD_UP: return "ArrowUp";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "ArrowDown";
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: return "Enter";
            default: return null;
        }
    }
    private void forwardKey(KeyEvent event){super.dispatchKeyEvent(event);}
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(event.getKeyCode()==KeyEvent.KEYCODE_BACK && web!=null){
            if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())onBackPressed();
            return true;
        }
        String key = remoteKey(event.getKeyCode());
        if(key!=null && web!=null && customView==null && event.getAction()!=KeyEvent.ACTION_MULTIPLE) {
            KeyEvent copy = new KeyEvent(event);
            String type=event.getAction()==KeyEvent.ACTION_DOWN?"keydown":"keyup";
            // Native WebView handling is retained for text editing and select dialogs.
            String js="window.PalmaTV && window.PalmaTV.remote('"+key+"','"+type+"',"+(event.getRepeatCount()>0)+")";
            web.evaluateJavascript(js, handled->{if(!"true".equals(handled)&&web!=null)forwardKey(copy);});
            return true;
        }
        if(web!=null && (event.getKeyCode()==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || event.getKeyCode()==KeyEvent.KEYCODE_MEDIA_PLAY || event.getKeyCode()==KeyEvent.KEYCODE_MEDIA_PAUSE || event.getKeyCode()==KeyEvent.KEYCODE_MEDIA_REWIND || event.getKeyCode()==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)){
            if(event.getAction()==KeyEvent.ACTION_DOWN)web.evaluateJavascript("window.PalmaTV && window.PalmaTV.media("+event.getKeyCode()+")",null);return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected void onPause(){if(web!=null){web.evaluateJavascript("window.dispatchEvent(new Event('pagehide'));document.querySelector('video')?.pause()",null);web.onPause();}super.onPause();}
    @Override protected void onResume(){super.onResume();immersive();if(web!=null)web.onResume();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==73){
        final String value=exportText;exportText=null;
        if(value!=null&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            final Uri dest=data.getData();
            new Thread(()->{try(OutputStream out=getContentResolver().openOutputStream(dest)){
               out.write(value.getBytes(StandardCharsets.UTF_8));
            }catch(Exception e){runOnUiThread(()->Toast.makeText(this,"تعذر حفظ الملف.",Toast.LENGTH_LONG).show());}}).start();
        }
    }
    if(request==72&&fileCallback!=null){fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));fileCallback=null;}if(request==PalmaUpdater.PERMISSION_REQUEST)updater.installAfterPermission();}
    @Override protected void onDestroy(){if(updater!=null)updater.close();if(web!=null){web.removeJavascriptInterface("PalmaNative");root.removeView(web);web.destroy();web=null;}if(fileCallback!=null)fileCallback.onReceiveValue(null);super.onDestroy();}
}
