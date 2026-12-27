package com.jachimovic.smart;

import android.content.Context;
import org.json.*;
import java.util.*;

/** Learns only exact scalar settings observed from the owner's device via read-only requests. */
final class ExtraControls {
 static String stem(int device,String feature){return "extra_"+device+"_"+feature+"_";}
 static boolean scalar(Object o){return o instanceof Boolean||o instanceof Number;}
 static boolean matches(String kind,String key){
  String k=key.toLowerCase(java.util.Locale.ROOT);
  if(!k.startsWith("u_")||k.equals("u_pwr_on")||k.equals("u_fan_speed")||k.equals("u_damp_pos")||k.equals("u_temp_room"))return false;
  return kind.equals("humid")?(k.contains("humid")||k.contains("hum")||k.contains("moist")):(k.contains("sleep")||k.contains("night"));
 }
 static boolean equal(Object a,Object b){if(a instanceof Number&&b instanceof Number)return Double.compare(((Number)a).doubleValue(),((Number)b).doubleValue())==0;return Objects.equals(a,b);}
 static boolean sameType(Object a,Object b){return a instanceof Boolean&&b instanceof Boolean||a instanceof Number&&b instanceof Number;}
 static JSONObject candidates(JSONObject settings,String feature)throws JSONException{
  JSONObject r=new JSONObject();Iterator<String> it=settings.keys();while(it.hasNext()){String k=it.next();Object v=settings.opt(k);if(matches(feature,k)&&scalar(v))r.put(k,v);}return r;
 }
 static void first(Context c,int id,String feature,JSONObject settings)throws Exception{
  JSONObject snapshot=candidates(settings,feature);if(snapshot.length()==0)throw new java.io.IOException("API не показал параметры этой функции");
  CloudApi.prefs(c).edit().putString(stem(id,feature)+"before",snapshot.toString()).apply();
 }
 static JSONObject map(Context c,int id,String feature){
  try{return new JSONObject(CloudApi.prefs(c).getString(stem(id,feature)+"map","{}"));}catch(Exception e){return new JSONObject();}
 }
 static boolean hasBefore(Context c,int id,String feature){return CloudApi.prefs(c).contains(stem(id,feature)+"before");}
 static void second(Context c,int id,String feature,JSONObject settings)throws Exception{
  JSONObject before=new JSONObject(CloudApi.prefs(c).getString(stem(id,feature)+"before","{}")),after=candidates(settings,feature);
  String candidate=null;int changes=0;Iterator<String> it=before.keys();while(it.hasNext()){String k=it.next();Object a=before.opt(k),b=after.opt(k);if(sameType(a,b)&&!equal(a,b)){candidate=k;changes++;}}
  if(changes!=1)throw new java.io.IOException(changes==0?"Не найдено изменение параметра; измените функцию в официальном приложении":"Изменилось несколько параметров; автоматическое сопоставление небезопасно");
  JSONObject result=new JSONObject();result.put("key",candidate);JSONArray values=new JSONArray();values.put(before.get(candidate));values.put(after.get(candidate));result.put("values",values);
  CloudApi.prefs(c).edit().putString(stem(id,feature)+"map",result.toString()).remove(stem(id,feature)+"before").apply();
 }
 static void more(Context c,int id,String feature,JSONObject settings)throws Exception{
  JSONObject mapping=map(c,id,feature);String key=mapping.optString("key","");JSONArray values=mapping.optJSONArray("values");
  if(!matches(feature,key)||values==null||values.length()<2)throw new java.io.IOException("Сначала сопоставьте два положения");
  Object current=settings.opt(key);if(!sameType(current,values.opt(0))||!scalar(current))throw new java.io.IOException("API не показал сохранённый параметр");
  for(int i=0;i<values.length();i++)if(equal(values.opt(i),current))throw new java.io.IOException("Такое положение уже сохранено");
  if(values.length()>=8)throw new java.io.IOException("Уже сохранено 8 положений");
  values.put(current);CloudApi.prefs(c).edit().putString(stem(id,feature)+"map",mapping.toString()).apply();
 }
 static boolean canSend(String feature,String key,Object value,JSONObject current){return matches(feature,key)&&scalar(value)&&sameType(current.opt(key),value);}
 static String diagnostic(JSONObject settings){
  ArrayList<String> keys=new ArrayList<>();Iterator<String> it=settings.keys();while(it.hasNext()){String k=it.next();if(k.startsWith("u_")&&scalar(settings.opt(k)))keys.add(k);}
  Collections.sort(keys);StringBuilder b=new StringBuilder();for(String k:keys)b.append(k).append(" = ").append(settings.opt(k)).append("\n");return b.length()==0?"API не показал числовые настройки":b.toString();
 }
}
