package com.jachimovic.stock;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.util.AtomicFile;
import android.webkit.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
public final class MainActivity extends Activity {
 private static final int BACKUP=101,IMPORT=102,CSV=103,MAX_BYTES=6*1024*1024;
 private static final String EMPTY="{\"schema\":1,\"products\":[],\"movements\":[]}";
 private WebView web;
 private boolean pickerBusy=false;
 private final Object ioLock=new Object();
 private AtomicFile stateFile(){return new AtomicFile(new File(getNoBackupFilesDir(),"warehouse.json"));}
 private File pendingFile(int code){return new File(getCacheDir(),code==CSV?"stock-export.csv":"stock-backup.json");}
 @Override public void onCreate(Bundle state){
  super.onCreate(state);pickerBusy=state!=null&&state.getBoolean("pickerBusy",false);getWindow().setStatusBarColor(Color.rgb(18,40,62));getWindow().setNavigationBarColor(Color.WHITE);getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  web=new WebView(this);web.setBackgroundColor(Color.rgb(241,244,248));WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setBlockNetworkLoads(true);web.addJavascriptInterface(new Store(),"StockStore");web.setWebChromeClient(new WebChromeClient());
  web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}});setContentView(web);web.loadUrl("file:///android_asset/index.html");
 }
 @Override protected void onSaveInstanceState(Bundle b){b.putBoolean("pickerBusy",pickerBusy);super.onSaveInstanceState(b);}
 private byte[] readLimited(InputStream stream)throws IOException{if(stream==null)throw new IOException("Файл недоступен");ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=stream.read(buf))!=-1){if(b.size()+n>MAX_BYTES)throw new IOException("Файл слишком большой");b.write(buf,0,n);}return b.toByteArray();}
 private String loadState()throws IOException{synchronized(ioLock){AtomicFile f=stateFile();try(InputStream in=f.openRead()){return new String(readLimited(in),StandardCharsets.UTF_8);}catch(FileNotFoundException e){if(!f.getBaseFile().exists())return EMPTY;throw e;}}}
 private boolean saveState(String raw){if(raw==null)return false;byte[] bytes=raw.getBytes(StandardCharsets.UTF_8);if(bytes.length>MAX_BYTES)return false;
  try{JSONObject j=new JSONObject(raw);if(j.optInt("schema")!=1||j.optJSONArray("products")==null||j.optJSONArray("movements")==null)return false;}catch(Exception e){return false;}
  synchronized(ioLock){AtomicFile f=stateFile();FileOutputStream out=null;try{out=f.startWrite();out.write(bytes);f.finishWrite(out);return true;}catch(Exception e){if(out!=null)f.failWrite(out);return false;}}
 }
 public final class Store {
  @JavascriptInterface public String load(){try{return loadState();}catch(Exception e){return "__STORAGE_ERROR__";}}
  @JavascriptInterface public boolean save(String raw){return saveState(raw);}
  @JavascriptInterface public void exportBackup(){runOnUiThread(()->beginExport(BACKUP,null));}
  @JavascriptInterface public void exportCsv(String raw){if(raw!=null&&raw.length()<=MAX_BYTES)runOnUiThread(()->beginExport(CSV,raw));else message("Отчёт слишком большой");}
  @JavascriptInterface public void importBackup(){runOnUiThread(()->{if(pickerBusy)return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");try{pickerBusy=true;startActivityForResult(i,IMPORT);}catch(Exception e){pickerBusy=false;message("Не удалось открыть выбор файла");}});}
 }
 private void beginExport(int code,String raw){if(pickerBusy)return;try{
  if(code==BACKUP)raw=loadState();byte[] b=raw.getBytes(StandardCharsets.UTF_8);if(b.length>MAX_BYTES)throw new IOException("Файл слишком большой");
  try(FileOutputStream out=new FileOutputStream(pendingFile(code))){out.write(b);out.getFD().sync();}
  Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(code==CSV?"text/csv":"application/json");String date=new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());i.putExtra(Intent.EXTRA_TITLE,code==CSV?"Jachimovic_stock_"+date+".csv":"Jachimovic_stock_backup_"+date+".json");pickerBusy=true;startActivityForResult(i,code);
 }catch(Exception e){pickerBusy=false;message("Не удалось создать файл для сохранения");}}
 private void message(String s){runOnUiThread(()->{if(web!=null&&!isDestroyed())web.evaluateJavascript("window.nativeMessage("+JSONObject.quote(s)+")",null);});}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=BACKUP&&request!=CSV&&request!=IMPORT)return;pickerBusy=false;if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
  new Thread(()->{try{if(request==IMPORT){String raw;try(InputStream in=getContentResolver().openInputStream(uri)){raw=new String(readLimited(in),StandardCharsets.UTF_8);}final String backup=raw;runOnUiThread(()->{if(web!=null&&!isDestroyed())web.evaluateJavascript("window.receiveBackup("+JSONObject.quote(backup)+")",null);});}
   else{File file=pendingFile(request);try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Файл недоступен");byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);out.flush();}file.delete();message(request==CSV?"Отчёт CSV сохранён":"Резервная копия сохранена");}
  }catch(Exception e){message(request==IMPORT?"Не удалось прочитать файл копии":"Не удалось записать файл");}},"stock-file").start();
 }
 @Override public void onBackPressed(){if(web==null){super.onBackPressed();return;}web.evaluateJavascript("typeof appBack==='function' && appBack()",value->{if(!"true".equals(value))MainActivity.super.onBackPressed();});}
 @Override protected void onDestroy(){if(web!=null){web.removeJavascriptInterface("StockStore");web.destroy();web=null;}super.onDestroy();}
}
