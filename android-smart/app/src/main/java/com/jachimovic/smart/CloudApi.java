package com.jachimovic.smart;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.net.*;
import java.io.*;
import android.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Single serialized API session shared by the activity and foreground controller. */
final class CloudApi {
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("MainActivity",Context.MODE_PRIVATE);}
 static JSONObject obj(Object... a)throws JSONException{JSONObject j=new JSONObject();for(int i=0;i<a.length;i+=2)j.put((String)a[i],a[i+1]);return j;}
 static javax.crypto.SecretKey key()throws Exception{
  java.security.KeyStore ks=java.security.KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  if(!ks.containsAlias("smart_session")){
   KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
   g.init(new android.security.keystore.KeyGenParameterSpec.Builder("smart_session",3).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());g.generateKey();
  }
  return (javax.crypto.SecretKey)ks.getKey("smart_session",null);
 }
 static synchronized void save(Context c,String token,String refresh)throws Exception{
  Cipher enc=Cipher.getInstance("AES/GCM/NoPadding");enc.init(Cipher.ENCRYPT_MODE,key());
  byte[] bytes=enc.doFinal(obj("access",token,"refresh",refresh).toString().getBytes("UTF-8"));
  prefs(c).edit().putString("iv",Base64.encodeToString(enc.getIV(),Base64.NO_WRAP)).putString("session",Base64.encodeToString(bytes,Base64.NO_WRAP)).apply();
 }
 static synchronized JSONObject restore(Context c)throws Exception{
  String v=prefs(c).getString("session","");if(v.isEmpty())return obj("access","","refresh","");
  Cipher dec=Cipher.getInstance("AES/GCM/NoPadding");dec.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(prefs(c).getString("iv",""),Base64.NO_WRAP)));
  return new JSONObject(new String(dec.doFinal(Base64.decode(v,Base64.NO_WRAP)),"UTF-8"));
 }
 static class HttpError extends IOException {final int code;HttpError(int n){super("HTTP "+n);code=n;}}
 static String raw(String method,String path,JSONObject body,String token)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL("https://api.iot.atmeex.com"+path).openConnection();
  try{
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setRequestMethod(method);c.setRequestProperty("Accept","application/json");
   if(!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
   if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes("UTF-8"));}}
   int n=c.getResponseCode();if(n<200||n>=300)throw new HttpError(n);
   try(InputStream in=c.getInputStream()){return new String(in.readAllBytes(),"UTF-8");}
  }finally{c.disconnect();}
 }
 static synchronized String request(Context c,String method,String path,JSONObject body)throws Exception{
  if(path.startsWith("/auth/"))return raw(method,path,body,"");
  JSONObject session=restore(c);String access=session.optString("access",""),refresh=session.optString("refresh","");
  if(access.isEmpty())throw new IOException("Войдите в Atmeex");
  try{return raw(method,path,body,access);}
  catch(HttpError e){if(e.code!=401||refresh.isEmpty())throw e;
   JSONObject next=new JSONObject(raw("POST","/auth/signin",obj("grant_type","refresh_token","refresh_token",refresh),""));
   if(!prefs(c).contains("session"))throw new IOException("Сеанс завершён");
   save(c,next.getString("access_token"),next.getString("refresh_token"));
   return raw(method,path,body,next.getString("access_token"));
  }
 }
 static JSONObject device(Context c,int id)throws Exception{
  JSONArray a=new JSONArray(request(c,"GET","/devices",null));
  for(int i=0;i<a.length();i++){JSONObject d=a.getJSONObject(i);if(d.optInt("id",-1)==id)return d;}
  throw new IOException("Устройство не найдено");
 }
 static boolean speedMatches(JSONObject d,int expected){JSONObject s=d.optJSONObject("settings");return s!=null&&s.optInt("u_fan_speed",-1)==expected;}
 static JSONObject setSpeed(Context c,int id,int expected)throws Exception{
  request(c,"PUT","/devices/"+id+"/params",obj("u_fan_speed",expected));
  for(int i=0;i<8;i++){JSONObject d=device(c,id);if(speedMatches(d,expected))return d;if(i<7)Thread.sleep(1500);}
  throw new IOException("API не подтвердил скорость");
 }
}
