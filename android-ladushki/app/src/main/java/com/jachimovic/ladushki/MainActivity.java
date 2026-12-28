package com.jachimovic.ladushki;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.graphics.Color;
import android.view.Window;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
  private WebView web;
  private TextToSpeech tts;
  private boolean ready=false, failed=false, paused=false;
  private String pending;
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    Window w=getWindow();
    w.setStatusBarColor(Color.rgb(36,134,166));
    w.setNavigationBarColor(Color.rgb(62,111,53));
    web=new WebView(this);
    web.setBackgroundColor(Color.rgb(161,220,239));
    WebSettings settings=web.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(true);
    settings.setAllowContentAccess(false);
    settings.setAllowFileAccessFromFileURLs(false);
    settings.setAllowUniversalAccessFromFileURLs(false);
    settings.setBlockNetworkLoads(true);
    settings.setTextZoom(100);
    settings.setSupportZoom(false);
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {return true;}
      @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return true;}
    });
    web.addJavascriptInterface(new Speech(),"Ladushki");
    setContentView(web);
    web.loadUrl("file:///android_asset/index.html");
    tts=new TextToSpeech(this, status -> runOnUiThread(() -> initVoice(status)));
  }
  private void initVoice(int status) {
    if(tts==null||isFinishing()||isDestroyed())return;
    if(status==TextToSpeech.SUCCESS) {
      try {
        Set<Voice> voices=tts.getVoices();
        Voice best=null;
        if(voices!=null)for(Voice v:voices) {
          if(v.getLocale().getLanguage().equals("ru")&&!v.isNetworkConnectionRequired()&&
              !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)&&
              (best==null||v.getQuality()>best.getQuality()))best=v;
        }
        if(best!=null&&tts.setVoice(best)==TextToSpeech.SUCCESS){
          ready=true;tts.setSpeechRate(.87f);tts.setPitch(1.11f);
        }
      }catch(Exception ignored){}
    }
    if(!ready)failed=true;
    if(web!=null)web.evaluateJavascript("window.voiceStatus && window.voiceStatus("+ready+")",null);
    if(ready&&pending!=null&&!paused){String s=pending;pending=null; speak(s);}
  }
  private void speak(String text) {
    if(paused||isFinishing()||text==null||text.length()>160||text.isEmpty())return;
    if(ready&&tts!=null)tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"ladushki");
    else if(!failed)pending=text;
    else if(web!=null)web.evaluateJavascript("window.voiceStatus && window.voiceStatus(false)",null);
  }
  public final class Speech {
    @JavascriptInterface public void say(String text){runOnUiThread(()->speak(text));}
    @JavascriptInterface public void stop(){runOnUiThread(()->{pending=null;if(tts!=null)tts.stop();});}
    @JavascriptInterface public boolean voiceReady(){return ready;}
  }
  @Override public void onBackPressed(){if(web!=null)web.evaluateJavascript("window.backToHome && window.backToHome()",null);}
  @Override protected void onPause(){paused=true;pending=null;if(tts!=null)tts.stop();super.onPause();}
  @Override protected void onResume(){super.onResume();paused=false;}
  @Override protected void onDestroy(){if(tts!=null){tts.stop();tts.shutdown();tts=null;}if(web!=null){web.removeJavascriptInterface("Ladushki");web.destroy();web=null;}super.onDestroy();}
}
