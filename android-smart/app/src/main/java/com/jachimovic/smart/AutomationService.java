package com.jachimovic.smart;

import android.app.*;
import android.content.*;
import android.os.*;
import org.json.*;
import java.util.concurrent.*;

/** User-started foreground automation. Manual control stays in the activity. */
public class AutomationService extends Service {
 static final String STOP="com.jachimovic.smart.STOP_AUTOMATION";
 static final String CHANNEL="smart_automation", ALERTS="smart_co2_alerts";
 static final int NOTICE=5301;
 static final long COOLDOWN=60_000L;
 private ScheduledExecutorService executor;
 private PowerManager.WakeLock wakeLock;
 private volatile boolean stopping;
 private int pendingSpeed=-1,samples=0,lastDevice=-1,highSamples=0;
 private String lastMode="";
 private android.content.SharedPreferences prefs(){return CloudApi.prefs(this);}
 static boolean enabled(android.content.SharedPreferences p){return p.contains("session")&&p.getInt("automation_device_id",-1)>=0&&(p.getBoolean("monitoring_enabled",false)||(p.getBoolean("auto_co2",false)^p.getBoolean("schedule_enabled",false)));}
 static String mode(android.content.SharedPreferences p){return p.getBoolean("auto_co2",false)?"CO2":p.getBoolean("schedule_enabled",false)?"Расписание":"Мониторинг";}
 private void highCo2(int id,JSONObject c){
  if(!prefs().getBoolean("monitoring_enabled",false)||c==null){highSamples=0;return;}
  int ppm=c.optInt("co2_ppm",-1),threshold=prefs().getInt("alert_threshold",1200);
  if(ppm<0){highSamples=0;return;}
  String latch="alert_latch_"+id,last="alert_last_"+id;
  if(ppm<threshold-100){highSamples=0;prefs().edit().remove(latch).apply();return;}
  if(ppm<threshold){highSamples=0;return;}
  highSamples++;
  if(highSamples>=2&&!prefs().getBoolean(latch,false)&&System.currentTimeMillis()-prefs().getLong(last,0L)>=15*60*1000L){
   if(stopping||!prefs().getBoolean("monitoring_enabled",false))return;
   PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   Notification n=new Notification.Builder(this,ALERTS).setSmallIcon(R.drawable.ic_status).setContentTitle("Высокий CO₂ · AIRNANNY").setContentText("Показание "+ppm+" ppm. Проверьте вентиляцию.").setContentIntent(open).setAutoCancel(true).build();
   getSystemService(NotificationManager.class).notify(5500,n);prefs().edit().putBoolean(latch,true).putLong(last,System.currentTimeMillis()).apply();
  }
 }

 static int co2Speed(int ppm){return ppm<800?0:ppm<1000?1:ppm<1200?3:5;}
 static int scheduleSpeed(int now,int start,int end,int day,int night){
  boolean quiet=start>end?(now>=start||now<end):(now>=start&&now<end);
  return Math.max(0,Math.min(6,(quiet?night:day)-1));
 }
 private Notification notice(String text){
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,AutomationService.class).setAction(STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  return new Notification.Builder(this,CHANNEL).setShowWhen(true).setWhen(System.currentTimeMillis()).setSmallIcon(R.drawable.ic_status).setContentTitle("Jachimovič Smart · AIRNANNY").setContentText(text).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(null,"Остановить",stop).build()).build();
 }
 private void publish(String text){
  if(stopping)return;
  prefs().edit().putString("automation_status",text).apply();
  getSystemService(NotificationManager.class).notify(NOTICE,notice(text));
 }
 @Override public void onCreate(){
  super.onCreate();
  getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"Автоматика AIRNANNY",NotificationManager.IMPORTANCE_LOW));
  getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(ALERTS,"Предупреждения CO₂",NotificationManager.IMPORTANCE_HIGH));
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  if(intent!=null&&STOP.equals(intent.getAction())){
   prefs().edit().putBoolean("auto_co2",false).putBoolean("schedule_enabled",false).putBoolean("monitoring_enabled",false).putString("automation_status","Остановлена").apply();
   stopSelf();return START_NOT_STICKY;
  }
  if(!enabled(prefs())){stopSelf();return START_NOT_STICKY;}
  startForeground(NOTICE,notice("Подключение фоновой автоматики"));
  if(executor==null){
   stopping=false;
   PowerManager pm=getSystemService(PowerManager.class);wakeLock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"JachimovicSmart:Automation");
   wakeLock.setReferenceCounted(false);wakeLock.acquire();
   executor=Executors.newSingleThreadScheduledExecutor();executor.scheduleWithFixedDelay(this::poll,0,15,TimeUnit.SECONDS);
  }
  return START_NOT_STICKY;
 }
 private boolean sameConfig(int device,String mode){
  return !stopping&&enabled(prefs())&&prefs().getInt("automation_device_id",-1)==device&&mode(prefs()).equals(mode);
 }
 private void reset(){pendingSpeed=-1;samples=0;}
 private void poll(){
  try{
   if(stopping||!enabled(prefs())){stopSelf();return;}
   int target=prefs().getInt("automation_device_id",-1);
   String mode=mode(prefs());
   if(lastDevice!=target||!lastMode.equals(mode)){reset();highSamples=0;lastDevice=target;lastMode=mode;}
   synchronized(CloudApi.class){
    if(!sameConfig(target,mode))return;
    JSONObject d=CloudApi.device(this,target),s=d.optJSONObject("settings"),c=d.optJSONObject("condition");
    ClimateHistory.get(this).record(target,d);highCo2(target,c);
    if(s==null)throw new java.io.IOException("Нет настроек устройства");
    int actual=s.optInt("u_fan_speed",-1);
    if(actual<0||actual>6)throw new java.io.IOException("Некорректная скорость");
    int desired;
    if(mode.equals("CO2")){
     int ppm=c==null?-1:c.optInt("co2_ppm",-1);
     if(ppm<0){reset();publish("CO₂: нет свежих показаний");return;}
     desired=co2Speed(ppm);
     if(actual!=desired){
      if(pendingSpeed==desired)samples++;else{pendingSpeed=desired;samples=1;}
      if(samples>=2&&System.currentTimeMillis()-prefs().getLong("auto_last_switch",0)>=COOLDOWN&&sameConfig(target,mode)){
       prefs().edit().putLong("auto_last_switch",System.currentTimeMillis()).apply();
       CloudApi.setSpeed(this,target,desired);actual=desired;reset();
      }
     }else reset();
    }else if(mode.equals("Расписание")){
     reset();java.util.Calendar clock=java.util.Calendar.getInstance();
     int minute=clock.get(java.util.Calendar.HOUR_OF_DAY)*60+clock.get(java.util.Calendar.MINUTE);
     int start=prefs().getInt("schedule_start",1320),end=prefs().getInt("schedule_end",420),day=prefs().getInt("day_speed",2),night=prefs().getInt("night_speed",1);
     desired=scheduleSpeed(minute,start,end,day,night);
     if(actual!=desired&&sameConfig(target,mode)&&start==prefs().getInt("schedule_start",1320)&&end==prefs().getInt("schedule_end",420)&&day==prefs().getInt("day_speed",2)&&night==prefs().getInt("night_speed",1)){
      CloudApi.setSpeed(this,target,desired);actual=desired;
     }
    }
    if(sameConfig(target,mode))publish((mode.equals("CO2")?"CO₂":mode)+" · скорость "+(actual+1)+"/7"+(c!=null&&c.optInt("co2_ppm",-1)>=0?" · "+c.optInt("co2_ppm")+" ppm":""));
   }
  }catch(Exception e){if(!stopping)publish("Нет подтверждения от облака · повторяем");}
 }
 @Override public void onDestroy(){
  stopping=true;
  if(executor!=null){executor.shutdownNow();executor=null;}
  if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();
  prefs().edit().remove("automation_status").apply();stopForeground(STOP_FOREGROUND_REMOVE);
  super.onDestroy();
 }
 @Override public IBinder onBind(Intent intent){return null;}
}
