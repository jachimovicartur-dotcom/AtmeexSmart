package com.jachimovic.kitchen;
import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import android.graphics.Color;
public final class MainActivity extends Activity {
 private WebView web;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);getWindow().setStatusBarColor(Color.rgb(248,245,237));getWindow().setNavigationBarColor(Color.rgb(255,253,249));getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  web=new WebView(this);web.setBackgroundColor(Color.rgb(248,245,237));WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setBlockNetworkLoads(true);web.addJavascriptInterface(new Store(),"KitchenStore");
  web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return true;}});
  setContentView(web);web.loadUrl("file:///android_asset/index.html");
 }
 public final class Store {
  @JavascriptInterface public String load(){return getSharedPreferences("kitchen",MODE_PRIVATE).getString("favorites","[]");}
  @JavascriptInterface public void save(String data){if(data!=null&&data.length()<32768){try{org.json.JSONArray a=new org.json.JSONArray(data);if(a.length()<=1000)getSharedPreferences("kitchen",MODE_PRIVATE).edit().putString("favorites",data).apply();}catch(Exception ignored){}}}
 }
 @Override public void onBackPressed(){if(web==null){super.onBackPressed();return;}web.evaluateJavascript("typeof backToList==='function' && backToList()",value->{if(!"true".equals(value))MainActivity.super.onBackPressed();});}
 @Override protected void onDestroy(){if(web!=null){web.removeJavascriptInterface("KitchenStore");web.destroy();web=null;}super.onDestroy();}
}
