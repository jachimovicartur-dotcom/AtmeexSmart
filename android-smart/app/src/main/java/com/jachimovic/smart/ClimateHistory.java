package com.jachimovic.smart;

import android.content.Context;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.*;
import org.json.JSONObject;
import java.util.ArrayList;

/** Timestamped device readings, stored locally; at most one sample per five minutes. */
final class ClimateHistory extends SQLiteOpenHelper {
 static final long BUCKET=5*60*1000L, DAY=24*60*60*1000L;
 static ClimateHistory instance;
 static synchronized ClimateHistory get(Context c){if(instance==null)instance=new ClimateHistory(c.getApplicationContext());return instance;}
 ClimateHistory(Context c){super(c,"climate_history.db",null,1);}
 @Override public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE sample(device INTEGER NOT NULL, moment INTEGER NOT NULL, co2 REAL, humidity REAL, PRIMARY KEY(device,moment))");}
 @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
 static final class Sample {final long moment;final Float co2,humidity;Sample(long t,Float c,Float h){moment=t;co2=c;humidity=h;}}
 private final java.util.HashMap<Integer,Long> last=new java.util.HashMap<>();
 synchronized void record(int id,JSONObject d){
  if(id<0||d==null)return;JSONObject c=d.optJSONObject("condition");if(c==null)return;
  double co=c.optDouble("co2_ppm",Double.NaN),hu=c.optDouble("hum_room",Double.NaN);
  boolean coOk=Double.isFinite(co)&&co>=0&&co<=100000,huOk=Double.isFinite(hu)&&hu>=0&&hu<=100;if(!coOk&&!huOk)return;
  long now=System.currentTimeMillis(),bucket=(now/BUCKET)*BUCKET;
  if(Long.valueOf(bucket).equals(last.get(id)))return;
  SQLiteDatabase db=getWritableDatabase();ContentValues v=new ContentValues();
  v.put("device",id);v.put("moment",bucket);if(coOk)v.put("co2",co);if(huOk)v.put("humidity",hu);
  db.insertWithOnConflict("sample",null,v,SQLiteDatabase.CONFLICT_IGNORE);
  db.delete("sample","moment < ?",new String[]{Long.toString(now-7*DAY-BUCKET)});
  last.put(id,bucket);
 }
 synchronized ArrayList<Sample> read(int id,long range){
  long cutoff=System.currentTimeMillis()-range;ArrayList<Sample> result=new ArrayList<>();
  try(Cursor c=getReadableDatabase().query("sample",new String[]{"moment","co2","humidity"},"device=? AND moment>=?",new String[]{String.valueOf(id),String.valueOf(cutoff)},null,null,"moment ASC")){
   while(c.moveToNext())result.add(new Sample(c.getLong(0),c.isNull(1)?null:c.getFloat(1),c.isNull(2)?null:c.getFloat(2)));
  }return result;
 }
}
