package com.jachimovic.smart;
import android.app.*;import android.os.*;import android.widget.*;import android.graphics.Color;import org.json.*;import java.net.*;import java.io.*;import java.util.concurrent.*;
public class MainActivity extends Activity {
 LinearLayout root; TextView status,lastUpdated,scheduleInfo; EditText phone,code; String token="",number="",refresh=""; boolean busy=false; final java.util.LinkedHashMap<String,Object> pending=new java.util.LinkedHashMap<>(); String commandError=""; Dial heatDial; SeekBar fanBar; boolean draggingFan=false; TextView readings; Handler timer=new Handler(); int id=-1; JSONObject settings,device; ExecutorService worker=Executors.newSingleThreadExecutor();
 int bgColor,accentColor,cardColor,mutedColor,glassTop,glassBottom,glassBorder,activeTop,activeBottom,scrimColor;
 boolean liveMotion=true,screenResumed=false;
 FanGlyph fanGlyph; HumWave humWave; TextView fanSpeedLabel;
 static final int PERSONAL_THEME=6,LIVE_FIRE_THEME=7,PHOTO_REQUEST=601;
 FireplaceBackdrop fireplaceBackdrop;
 android.graphics.Bitmap personalPhoto; boolean photoImporting=false;
 int themeIndex=0,selectedTab=0; final String[] themeNames={"Тёплый очаг","Зимний уют","Тихий дом","Ночной мегаполис","Альпийское шале","Тропический рай","Наш дом","Вечер у камина"}; final int[] wallpapers={R.drawable.cozy_01,R.drawable.cozy_02,R.drawable.cozy_03,R.drawable.cozy_04,R.drawable.cozy_05,R.drawable.cozy_06};
 TextView heatStateLabel; LinearLayout humidQuick; final java.util.ArrayList<ExtraChoice> humidQuickChoices=new java.util.ArrayList<>(); Switch powerSwitch; boolean updatingPower=false,previewHeat=false; Button[] speedButtons=new Button[7];
 final java.util.ArrayList<Float> humidityHistory=new java.util.ArrayList<>(),co2History=new java.util.ArrayList<>();
 volatile boolean autoCo2=false,scheduleEnabled=false,monitoring=false; int alertThreshold=1200;
 Button monitorLabel,thresholdLabel; LinearLayout extraPanel; TextView historySummary; LinearLayout[] pages=new LinearLayout[4]; Button[] tabs=new Button[4]; ScrollView bodyScroll; TextView co2Card,humidityCard,fanCard,heatCard,deviceCard,humidState,nightState; boolean extrasAdvanced=false; final java.util.ArrayList<ExtraChoice> extraChoices=new java.util.ArrayList<>();
 long historyRange=ClimateHistory.DAY; final java.util.ArrayList<Long> sampleTimes=new java.util.ArrayList<>(); int daySpeed=2,nightSpeed=1,scheduleStart=22*60,scheduleEnd=7*60;
 static final long AUTO_SWITCH_COOLDOWN_MS=60_000; long lastAutoSwitchAt=0; int pendingAutoSpeed=-1,pendingAutoSamples=0;
 TrendChart humidityChart,co2Chart; Button scheduleLabel,startLabel,endLabel; TextView dayLabel,nightLabel;
 JSONObject obj(Object... a)throws Exception{JSONObject j=new JSONObject();for(int i=0;i<a.length;i+=2)j.put((String)a[i],a[i+1]);return j;}
 String req(String method,String path,JSONObject body)throws Exception{return CloudApi.request(this,method,path,body);}
 interface Job{void run()throws Exception;}
 void work(Job j){if(busy)return;busy=true;status.setText("Обновление…");worker.execute(()->{try{j.run();}catch(Exception e){runOnUiThread(()->status.setText("Ошибка: "+e.getMessage()));}finally{runOnUiThread(()->{busy=false;drainCommands();});}});}
 JSONObject fetchDevice(int target)throws Exception{JSONArray a=new JSONArray(req("GET","/devices",null));for(int i=0;i<a.length();i++){JSONObject d=a.getJSONObject(i);if(d.optInt("id")==target)return d;}throw new IOException("Устройство не найдено в ответе API");}
 boolean parameterMatches(JSONObject d,String key,Object expected){JSONObject s=d.optJSONObject("settings");if(s==null)return false;Object actual=s.opt(key);if(expected instanceof Boolean)return actual instanceof Boolean&&actual.equals(expected);if(expected instanceof Number)return Double.compare(s.optDouble(key,Double.NaN),((Number)expected).doubleValue())==0;return expected.equals(actual);}
 JSONObject setAndVerify(int target,String key,Object expected)throws Exception{req("PUT","/devices/"+target+"/params",obj(key,expected));JSONObject actual=null;for(int attempt=0;attempt<8;attempt++){actual=fetchDevice(target);if(parameterMatches(actual,key,expected))return actual;if(attempt<7)Thread.sleep(1500);}JSONObject s=actual==null?null:actual.optJSONObject("settings");throw new IOException("API не подтвердил "+key+": ожидалось "+expected+", получено "+(s==null?"нет настроек":String.valueOf(s.opt(key))));}
 String updateTime(){return "Последнее обновление: "+new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.getDefault()).format(new java.util.Date());}
 static int co2FanSpeed(int ppm){if(ppm<800)return 0;if(ppm<1000)return 1;if(ppm<1200)return 3;return 5;}
 void resetPendingAuto(){pendingAutoSpeed=-1;pendingAutoSamples=0;}
 void base(){readTheme();fanGlyph=null;humWave=null;fanSpeedLabel=null;pending.clear();commandError="";heatDial=null;fanBar=null;draggingFan=false;readings=null;lastUpdated=null;scheduleInfo=null;device=null;humidityChart=null;co2Chart=null;scheduleLabel=null;startLabel=null;endLabel=null;dayLabel=null;nightLabel=null;monitorLabel=null;thresholdLabel=null;extraPanel=null;historySummary=null;heatStateLabel=null;humidQuick=null;humidQuickChoices.clear();powerSwitch=null;previewHeat=false;speedButtons=new Button[7];co2Card=null;humidityCard=null;fanCard=null;heatCard=null;deviceCard=null;humidState=null;nightState=null;extraChoices.clear();pages=new LinearLayout[4];tabs=new Button[4];bodyScroll=null;automaticLabel[0]=null;modeButtons.clear();ScrollView s=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(16),dp(16),dp(20));s.setBackgroundColor(Color.TRANSPARENT);root.setBackgroundColor(Color.TRANSPARENT);s.addView(root);setThemedContent(s);LinearLayout header=new LinearLayout(this);header.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(header);ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_launcher);header.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));LinearLayout brandBox=new LinearLayout(this);brandBox.setOrientation(1);brandBox.setPadding(dp(12),0,0,0);header.addView(brandBox,new LinearLayout.LayoutParams(0,-2,1));TextView brand=new TextView(this);brand.setText("JACHIMOVIČ");brand.setTextColor(Color.WHITE);brand.setTextSize(20);brand.setTypeface(android.graphics.Typeface.DEFAULT,1);brandBox.addView(brand);TextView subtitle=new TextView(this);subtitle.setText("SMART 6.2 LIVE PRO  ·  "+themeNames[themeIndex].toUpperCase(java.util.Locale.ROOT));subtitle.setTextColor(accentColor);subtitle.setTextSize(12);brandBox.addView(subtitle);status=label("",13);status.setTextColor(accentColor);status.setPadding(dp(10),dp(8),dp(10),dp(8));status.setBackground(glass(false,dp(14)));}

 void readTheme(){
  liveMotion=CloudApi.prefs(this).getBoolean("appearance_live_motion",true);
  themeIndex=Math.max(0,Math.min(themeNames.length-1,CloudApi.prefs(this).getInt("appearance_theme",0)));
  if(themeIndex==PERSONAL_THEME&&!photoFile().isFile())themeIndex=0;
  if(themeIndex==0){bgColor=0xFF160D09;accentColor=0xFFFFC477;mutedColor=0xFFE0C3A1;cardColor=0xFF301B11;glassTop=0xCF4A2C19;glassBottom=0xB024150E;glassBorder=0x88EDB270;activeTop=0xE0A75F2C;activeBottom=0xD0703E20;scrimColor=0x380C0603;}
  else if(themeIndex==1){bgColor=0xFF0B1728;accentColor=0xFFFFDDAA;mutedColor=0xFFC3D4E7;cardColor=0xFF192C47;glassTop=0xCF264361;glassBottom=0xB0112239;glassBorder=0x88BDD4EE;activeTop=0xE0836441;activeBottom=0xD0503E2A;scrimColor=0x51030916;}
  else if(themeIndex==2){bgColor=0xFF1A2417;accentColor=0xFFD4EDA9;mutedColor=0xFFD9E0C6;cardColor=0xFF223424;glassTop=0xCF435A3B;glassBottom=0xB0213223;glassBorder=0x88C7DFA9;activeTop=0xE0597845;activeBottom=0xD0355036;scrimColor=0x5E0B1209;}
  else if(themeIndex==3){bgColor=0xFF081826;accentColor=0xFF70E7FF;mutedColor=0xFFBCD9E9;cardColor=0xFF112D42;glassTop=0xE0214057;glassBottom=0xD0102236;glassBorder=0x887DCAE6;activeTop=0xE0367796;activeBottom=0xD018455F;scrimColor=0x64030916;}
  else if(themeIndex==4||themeIndex==LIVE_FIRE_THEME){bgColor=0xFF24150C;accentColor=0xFFFFD27B;mutedColor=0xFFE7CBAC;cardColor=0xFF362013;glassTop=0xE0543826;glassBottom=0xD023150F;glassBorder=0x88F4C383;activeTop=0xE08F6535;activeBottom=0xD054321A;scrimColor=0x650D0804;}
  else if(themeIndex==5){bgColor=0xFF10251A;accentColor=0xFF9BFFB3;mutedColor=0xFFDAE9D5;cardColor=0xFF1A3927;glassTop=0xE02C5039;glassBottom=0xD011271A;glassBorder=0x888FC9A0;activeTop=0xE0448853;activeBottom=0xD0234B33;scrimColor=0x7506170B;}
  else{bgColor=0xFF172333;accentColor=0xFFFFC16E;mutedColor=0xFFF5DEC1;cardColor=0xFF26303D;glassTop=0xDD233142;glassBottom=0xCC121D29;glassBorder=0xAAC9A57A;activeTop=0xE0855A30;activeBottom=0xDC4D321B;scrimColor=0x120A131D;}
 }
 void setThemedContent(android.view.View content){
  if(fireplaceBackdrop!=null){fireplaceBackdrop.dispose();fireplaceBackdrop=null;}
  android.widget.FrameLayout layer=new android.widget.FrameLayout(this);layer.setBackgroundColor(bgColor);
  ImageView wallpaper=new ImageView(this);
  if(themeIndex==PERSONAL_THEME){
   if(personalPhoto==null)personalPhoto=android.graphics.BitmapFactory.decodeFile(photoFile().getAbsolutePath());
   if(personalPhoto!=null){wallpaper.setImageBitmap(personalPhoto);wallpaper.setScaleType(CloudApi.prefs(this).getBoolean("appearance_photo_fill",false)?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER);}
   else{wallpaper.setImageResource(wallpapers[0]);wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);}
  }else{wallpaper.setImageResource(themeIndex==LIVE_FIRE_THEME?R.drawable.fireplace_poster:wallpapers[themeIndex]);wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);}
  layer.addView(wallpaper,new android.widget.FrameLayout.LayoutParams(-1,-1));
  if(themeIndex==LIVE_FIRE_THEME&&readings!=null){fireplaceBackdrop=new FireplaceBackdrop(this);layer.addView(fireplaceBackdrop,new android.widget.FrameLayout.LayoutParams(-1,-1));}
  android.view.View scrim=new android.view.View(this);scrim.setBackgroundColor(scrimColor);layer.addView(scrim,new android.widget.FrameLayout.LayoutParams(-1,-1));
  layer.addView(content,new android.widget.FrameLayout.LayoutParams(-1,-1));setContentView(layer);updateFireplace();
 }
 void updateFireplace(){if(fireplaceBackdrop!=null)fireplaceBackdrop.setPlayback(screenResumed&&liveMotion,CloudApi.prefs(this).getInt("fireplace_volume",65));}
 void chooseFireplaceVolume(){int current=CloudApi.prefs(this).getInt("fireplace_volume",65);final int[] level={current};LinearLayout layout=new LinearLayout(this);layout.setOrientation(1);layout.setPadding(dp(20),dp(10),dp(20),dp(6));TextView value=new TextView(this);value.setText(current==0?"Звук выключен":current+"%");layout.addView(value);SeekBar slider=new SeekBar(this);slider.setMax(100);slider.setProgress(current);layout.addView(slider);slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar bar,int n,boolean user){level[0]=n;value.setText(n==0?"Звук выключен":n+"%");if(user&&fireplaceBackdrop!=null)fireplaceBackdrop.setPlayback(screenResumed&&liveMotion,n);}public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}});AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Звук камина").setView(layout).setPositiveButton("Сохранить",(d,w)->{CloudApi.prefs(this).edit().putInt("fireplace_volume",level[0]).apply();updateFireplace();}).setNegativeButton("Отмена",(d,w)->updateFireplace()).create();dialog.setOnCancelListener(d->updateFireplace());dialog.show();}
 android.graphics.drawable.GradientDrawable glass(boolean active,int radius){
  android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,active?new int[]{activeTop,activeBottom}:new int[]{glassTop,glassBottom});d.setCornerRadius(radius);d.setStroke(dp(1),active?accentColor:glassBorder);return d;
 }
 android.graphics.drawable.GradientDrawable panel(int color,int radius){return glass(color==Color.rgb(29,100,104),radius);}
 java.io.File photoFile(){return new java.io.File(getNoBackupFilesDir(),"personal_wallpaper.jpg");}
 void choosePhoto(){
  if(photoImporting)return;
  android.content.Intent picker=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);picker.addCategory(android.content.Intent.CATEGORY_OPENABLE);picker.setType("image/*");picker.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
  try{startActivityForResult(picker,PHOTO_REQUEST);}catch(android.content.ActivityNotFoundException e){status.setText("Не найдено приложение для выбора фотографии");}
 }
 android.graphics.Bitmap decodePhoto(android.net.Uri uri)throws IOException{
  android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();opts.inJustDecodeBounds=true;
  try(InputStream stream=getContentResolver().openInputStream(uri)){if(stream==null)throw new IOException("Фото недоступно");android.graphics.BitmapFactory.decodeStream(stream,null,opts);}
  if(opts.outWidth<=0||opts.outHeight<=0)throw new IOException("Не удалось прочитать изображение");
  int sample=1;while(Math.max(opts.outWidth,opts.outHeight)/(long)sample>1800)sample*=2;
  opts.inJustDecodeBounds=false;opts.inSampleSize=sample;opts.inPreferredConfig=android.graphics.Bitmap.Config.ARGB_8888;
  android.graphics.Bitmap bitmap;try(InputStream stream=getContentResolver().openInputStream(uri)){if(stream==null)throw new IOException("Фото недоступно");bitmap=android.graphics.BitmapFactory.decodeStream(stream,null,opts);}
  if(bitmap==null)throw new IOException("Выберите обычное фото JPG или PNG");
  int orientation=1;try(InputStream stream=getContentResolver().openInputStream(uri)){if(stream!=null)orientation=new android.media.ExifInterface(stream).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);}catch(Exception ignored){}
  android.graphics.Matrix matrix=new android.graphics.Matrix();switch(orientation){case 2:matrix.setScale(-1,1);break;case 3:matrix.setRotate(180);break;case 4:matrix.setScale(1,-1);break;case 5:matrix.setRotate(90);matrix.postScale(-1,1);break;case 6:matrix.setRotate(90);break;case 7:matrix.setRotate(-90);matrix.postScale(-1,1);break;case 8:matrix.setRotate(-90);break;default:break;}
  if(!matrix.isIdentity()){android.graphics.Bitmap rotated=android.graphics.Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),matrix,true);if(rotated!=bitmap)bitmap.recycle();bitmap=rotated;}return bitmap;
 }
 @Override protected void onActivityResult(int request,int result,android.content.Intent data){
  super.onActivityResult(request,result,data);if(request!=PHOTO_REQUEST||result!=RESULT_OK||data==null||data.getData()==null||photoImporting)return;
  final android.net.Uri uri=data.getData();photoImporting=true;if(status!=null)status.setText("Сохраняю фото только на телефоне…");
  new Thread(()->{android.graphics.Bitmap bitmap=null;android.util.AtomicFile file=new android.util.AtomicFile(photoFile());FileOutputStream output=null;
   try{bitmap=decodePhoto(uri);output=file.startWrite();if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,92,output))throw new IOException("Не удалось сохранить фото");file.finishWrite(output);output=null;final android.graphics.Bitmap ready=bitmap;
    runOnUiThread(()->{photoImporting=false;if(isFinishing()||isDestroyed())return;personalPhoto=ready;CloudApi.prefs(this).edit().putInt("appearance_theme",PERSONAL_THEME).apply();applyAppearance();});
   }catch(Exception|OutOfMemoryError e){if(output!=null)file.failWrite(output);if(bitmap!=null)bitmap.recycle();runOnUiThread(()->{photoImporting=false;if(!isFinishing()&&!isDestroyed()&&status!=null)status.setText("Фото не сохранено. Выберите другое изображение.");});}
  },"personal-wallpaper").start();
 }
 void applyAppearance(){
  if(isFinishing()||isDestroyed())return;
  if(busy||!pending.isEmpty()){timer.postDelayed(this::applyAppearance,450);return;}
  JSONObject current=device;int tab=selectedTab;if(current!=null&&readings!=null){show(current);selectTab(tab);}else{readTheme();if(status!=null)status.setText("Оформление сохранено");}
 }
 void chooseTheme(){
  if(busy||!pending.isEmpty()||photoImporting){status.setText("Дождитесь завершения операции");return;}
  String[] items=java.util.Arrays.copyOf(themeNames,themeNames.length+5);
  items[themeNames.length]="Выбрать фото из галереи";
  items[themeNames.length+1]=CloudApi.prefs(this).getBoolean("appearance_photo_fill",false)?"Фото · вписать целиком":"Фото · заполнить экран";
  items[themeNames.length+2]=liveMotion?"Анимация · выключить":"Анимация · включить";
  items[themeNames.length+3]="Удалить личное фото";
  items[themeNames.length+4]="Звук камина · "+CloudApi.prefs(this).getInt("fireplace_volume",65)+"%";
  new AlertDialog.Builder(this).setTitle("Оформление").setSingleChoiceItems(items,themeIndex,(dialog,which)->{
   dialog.dismiss();
   if(which==themeNames.length){choosePhoto();return;}
   if(which==themeNames.length+1){CloudApi.prefs(this).edit().putBoolean("appearance_photo_fill",!CloudApi.prefs(this).getBoolean("appearance_photo_fill",false)).apply();if(themeIndex==PERSONAL_THEME)applyAppearance();return;}
   if(which==themeNames.length+2){liveMotion=!liveMotion;CloudApi.prefs(this).edit().putBoolean("appearance_live_motion",liveMotion).apply();refreshMotion();updateFireplace();return;}
   if(which==themeNames.length+3){new AlertDialog.Builder(this).setTitle("Удалить личный фон?").setMessage("Будет удалена только копия из приложения. Оригинал в галерее останется.").setNegativeButton("Отмена",null).setPositiveButton("Удалить",(x,y)->{new android.util.AtomicFile(photoFile()).delete();personalPhoto=null;if(themeIndex==PERSONAL_THEME){CloudApi.prefs(this).edit().putInt("appearance_theme",0).apply();applyAppearance();}}).show();return;}
   if(which==themeNames.length+4){chooseFireplaceVolume();return;}
   if(which==PERSONAL_THEME&&!photoFile().isFile()){choosePhoto();return;}
   if(which==themeIndex)return;
   CloudApi.prefs(this).edit().putInt("appearance_theme",which).apply();applyAppearance();
  }).setNegativeButton("Закрыть",null).show();
 }
 TextView label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);if(size>=18)v.setTypeface(android.graphics.Typeface.DEFAULT,1);v.setTextColor(Color.rgb(239,243,250));v.setPadding(0,dp(7),0,dp(7));v.setMaxLines(3);root.addView(v);return v;}
 Button btn(String t,Runnable r){Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(Color.rgb(231,240,251));b.setBackground(glass(false,dp(16)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(6),0,dp(6));root.addView(b,lp);b.setOnClickListener(v->r.run());if(t.equals("Расписание включено")||t.equals("Включить расписание"))scheduleLabel=b;return b;}
 void save()throws Exception{CloudApi.save(this,token,refresh);}
 void restore()throws Exception{JSONObject j=CloudApi.restore(this);token=j.optString("access","");refresh=j.optString("refresh","");}
 public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bgColor);getWindow().setNavigationBarColor(bgColor);android.content.SharedPreferences p=CloudApi.prefs(this);autoCo2=p.getBoolean("auto_co2",false);scheduleEnabled=p.getBoolean("schedule_enabled",false);monitoring=p.getBoolean("monitoring_enabled",false);alertThreshold=p.getInt("alert_threshold",1200);if(autoCo2&&scheduleEnabled){scheduleEnabled=false;p.edit().putBoolean("schedule_enabled",false).apply();}daySpeed=p.getInt("day_speed",2);nightSpeed=p.getInt("night_speed",1);scheduleStart=p.getInt("schedule_start",22*60);scheduleEnd=p.getInt("schedule_end",7*60);lastAutoSwitchAt=p.getLong("auto_last_switch",0);login();try{restore();if(!token.isEmpty())work(()->devices());}catch(Exception e){status.setText("Войдите повторно");}}
 @Override protected void onResume(){super.onResume();screenResumed=true;refreshMotion();updateFireplace();reloadAutomation();if(readings!=null)syncBackground();timer.removeCallbacks(tick);timer.postDelayed(tick,15000);}
 @Override protected void onPause(){screenResumed=false;updateFireplace();timer.removeCallbacks(tick);super.onPause();}
 @Override protected void onDestroy(){if(fireplaceBackdrop!=null){fireplaceBackdrop.dispose();fireplaceBackdrop=null;}super.onDestroy();}
 Runnable tick=new Runnable(){public void run(){
  reloadAutomation();
  if(readings!=null&&!busy&&!token.isEmpty()){
   int target=id;TextView view=readings;
   work(()->{
    JSONObject result=fetchDevice(target);
    runOnUiThread(()->{if(readings==view){device=result;settings=result.optJSONObject("settings");view.setText(summary(result));highlight(result);addSample(result);syncControls();String automation=CloudApi.prefs(MainActivity.this).getString("automation_status","");status.setText(commandError.isEmpty()?(automation.isEmpty()?"Облако подключено · данные обновлены":automation):commandError);if(lastUpdated!=null)lastUpdated.setText(updateTime());}});
   });
  }
  timer.postDelayed(this,15000);
 }};
 void addSample(JSONObject d){try{ClimateHistory.get(this).record(id,d);refreshHistory();}catch(Exception e){if(historySummary!=null)historySummary.setText("История временно недоступна");}}
 void refreshHistory(){
  java.util.ArrayList<ClimateHistory.Sample> samples=ClimateHistory.get(this).read(id,historyRange);
  humidityHistory.clear();co2History.clear();sampleTimes.clear();
  for(ClimateHistory.Sample item:samples){sampleTimes.add(item.moment);humidityHistory.add(item.humidity);co2History.add(item.co2);}
  if(historySummary!=null){String title=historyRange==ClimateHistory.DAY?"24 часа":"7 дней";historySummary.setText(title+" · "+samples.size()+" замеров · сохраняются каждые 5 минут\nС момента установки/первого измерения.");}
  if(humidityChart!=null)humidityChart.invalidate();if(co2Chart!=null)co2Chart.invalidate();
 }
 String summary(JSONObject d){JSONObject c=d.optJSONObject("condition"),s=d.optJSONObject("settings");return (c==null?"Нет показаний": "CO₂   "+c.optString("co2_ppm","—")+" ppm     •     Влажность   "+c.optString("hum_room","—")+"%")+(s==null?"":"\nВентилятор: "+(s.optBoolean("u_pwr_on")?"включён":"выключен")+"   •   Скорость "+(s.optInt("u_fan_speed")+1)+"/7\nНагрев: "+(s.optInt("u_temp_room")==-1000?"выключен":(s.optInt("u_temp_room")/10.0)+" °C")+"   •   Режим: "+(s.optInt("u_damp_pos")==0?"приток":s.optInt("u_damp_pos")==1?"смешанный":"рециркуляция"));}
 void login(){base();label("Вход в Atmeex",20);phone=new EditText(this);phone.setHint("+7…");phone.setInputType(3);root.addView(phone);code=new EditText(this);code.setHint("Код из СМС");code.setInputType(2);root.addView(code);btn("Получить код",()->{number=phone.getText().toString().trim();if(!number.matches("\\+?[0-9]{8,15}")){status.setText("Введите номер");return;}work(()->{req("POST","/auth/signup",obj("grant_type","phone_code","phone",number));runOnUiThread(()->status.setText("Введите код из СМС"));});});btn("Войти",()->{String p=phone.getText().toString().trim(),k=code.getText().toString().trim();work(()->{JSONObject j=new JSONObject(req("POST","/auth/signin",obj("grant_type","phone_code","phone",p,"phone_code",k)));token=j.getString("access_token");refresh=j.getString("refresh_token");save();devices();});});}
 void devices()throws Exception{JSONArray a=new JSONArray(req("GET","/devices",null));runOnUiThread(()->{base();label("Мои устройства",20);if(a.length()==0)status.setText("Устройства не найдены");for(int i=0;i<a.length();i++){JSONObject d=a.optJSONObject(i);if(d!=null)btn(d.optString("name","Airnanny"),()->show(d));}btn("Выйти",()->{disableAll();token="";refresh="";CloudApi.prefs(this).edit().clear().apply();login();});});}
 int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 int heat=100; java.util.Map<Integer,Button> modeButtons=new java.util.HashMap<>();
 void highlight(JSONObject d){updateDashboard(d);JSONObject st=d.optJSONObject("settings");if(st==null)return;for(java.util.Map.Entry<Integer,Button> e:modeButtons.entrySet()){e.getValue().setBackground(glass(e.getKey()==st.optInt("u_damp_pos",-1),dp(16)));}}
 void modeRow(){LinearLayout row=new LinearLayout(this);root.addView(row,new LinearLayout.LayoutParams(-1,-2));String[] names={"Приток","Смешанный","Рециркуляция"};int[] icons={R.drawable.ic_vent_intake,R.drawable.ic_vent_mixed,R.drawable.ic_vent_recirculation};for(int i=0;i<names.length;i++){final int mode=i;Button b=new Button(this);b.setText(names[i]);b.setAllCaps(false);b.setTextSize(12);b.setPadding(dp(3),0,dp(3),0);b.setMinWidth(0);b.setTextColor(Color.WHITE);b.setBackground(panel(cardColor,dp(14)));controlIcon(b,icons[i]);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(68),1);p.setMargins(dp(2),dp(4),dp(2),dp(4));row.addView(b,p);b.setOnClickListener(v->send("u_damp_pos",mode));modeButtons.put(mode,b);}}
 void controlIcon(Button b,int resource){android.graphics.drawable.Drawable icon=getDrawable(resource).mutate();icon.setTint(accentColor);icon.setBounds(0,0,dp(42),dp(28));b.setGravity(android.view.Gravity.CENTER);b.setCompoundDrawables(null,icon,null,null);b.setCompoundDrawablePadding(dp(3));b.setPadding(dp(2),dp(4),dp(2),dp(4));}
 int humidIcon(String caption,int index){if(index==0)return R.drawable.ic_humid_off;switch(caption){case "1":return R.drawable.ic_humid_one;case "2":return R.drawable.ic_humid_two;case "3":return R.drawable.ic_humid_three;default:return 0;}}
 boolean fanRunning(){return settings!=null&&settings.optBoolean("u_pwr_on",false)&&settings.has("u_fan_speed")&&settings.optInt("u_fan_speed",-1)>=0&&settings.optInt("u_fan_speed",-1)<=6;}
 boolean humidRunning(){return fanRunning()&&settings.has("u_hum_stg")&&settings.optInt("u_hum_stg",0)>0;}
 boolean motionAllowed(android.view.View v){return liveMotion&&screenResumed&&selectedTab==0&&v.isAttachedToWindow()&&v.isShown()&&v.getWindowVisibility()==android.view.View.VISIBLE;}
 void refreshMotion(){if(heatDial!=null)heatDial.invalidate();if(fanGlyph!=null)fanGlyph.invalidate();if(humWave!=null)humWave.invalidate();}
 int tint(int alpha){return (accentColor&0x00FFFFFF)|(alpha<<24);}
 double phase(){return (android.os.SystemClock.uptimeMillis()%120000L)/1000.0;}
 class FanGlyph extends android.view.View {
  final android.graphics.Paint p=new android.graphics.Paint(3);
  FanGlyph(){super(MainActivity.this);setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
  @Override protected void onDraw(android.graphics.Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)*0.80f;boolean moving=motionAllowed(this)&&fanRunning();float angle=moving?(float)(phase()*(65+settings.optInt("u_fan_speed",0)*28)%360):0;
   c.save();c.translate(x,y);c.rotate(angle);p.setColor(tint(fanRunning()?235:105));p.setStyle(android.graphics.Paint.Style.FILL);
   for(int i=0;i<5;i++){c.save();c.rotate(i*72);c.drawOval(-r*.13f,-r,r*.55f,-r*.14f,p);c.restore();}p.setColor(tint(255));c.drawCircle(0,0,r*.16f,p);c.restore();if(moving)postInvalidateDelayed(42);
  }
 }
 class HumWave extends android.view.View {
  final android.graphics.Paint p=new android.graphics.Paint(3);final android.graphics.Path wave=new android.graphics.Path();
  HumWave(){super(MainActivity.this);setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
  @Override protected void onDraw(android.graphics.Canvas c){super.onDraw(c);float w=getWidth(),y=getHeight()*.56f;boolean active=humidRunning(),moving=active&&motionAllowed(this);double t=moving?phase():0;int stage=active?Math.max(1,Math.min(3,settings.optInt("u_hum_stg",1))):0;
   wave.reset();for(int j=0;j<=56;j++){float x=w*j/56f;float py=y+(active?dp(2.2f)*stage*.6f*(float)Math.sin(j*.4-t*4):0);if(j==0)wave.moveTo(x,py);else wave.lineTo(x,py);}p.setStyle(android.graphics.Paint.Style.STROKE);p.setStrokeCap(android.graphics.Paint.Cap.ROUND);p.setStrokeWidth(dp(1.6f));p.setColor(tint(active?195:55));c.drawPath(wave,p);
   if(active){p.setStyle(android.graphics.Paint.Style.FILL);for(int j=0;j<6;j++){double a=(t*.8+j/6.0)%1;float dx=w*(.12f+j*.15f);p.setColor(tint((int)(150*(1-a))));c.drawCircle(dx,y-(float)a*dp(8),dp(1.5f),p);}}if(moving)postInvalidateDelayed(42);
  }
 }
 class Dial extends android.view.View {
 android.graphics.Paint paint=new android.graphics.Paint(3);
 Dial(){super(MainActivity.this);}

 protected void onDraw(android.graphics.Canvas c){
  super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.max(dp(10),Math.min(x,y)-dp(26));
  boolean fan=fanRunning(),moving=motionAllowed(this)&&fan; double t=moving?phase():0;
  if(fan){int stage=settings.optInt("u_fan_speed",0)+1;paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(.8f));
   for(int j=0;j<3;j++){float rr=r+dp(7+j*5);paint.setColor(tint(25+j*10));c.drawCircle(x,y,rr,paint);}
   paint.setStyle(android.graphics.Paint.Style.FILL);for(int j=0;j<30;j++){double a=j*2.399963+t*(.5+stage*.14)*(j%3==0?-1:1);float rr=r+dp(8+j%3*5)+(float)Math.sin(a*3+j)*dp(1.7f);int alpha=55+(int)(85*(.5+.5*Math.sin(a+j)));paint.setColor(tint(alpha));float px=x+(float)Math.cos(a)*rr,py=y+(float)Math.sin(a)*rr;c.drawCircle(px,py,dp(j%5==0?2.1f:1.25f),paint);}
  }
  paint.setStyle(android.graphics.Paint.Style.FILL);paint.setColor(0x54060C14);c.drawCircle(x,y,r,paint);
  paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1.2f));paint.setColor(glassBorder);c.drawCircle(x,y,r+dp(5),paint);c.drawCircle(x,y,r-dp(9),paint);
  for(int n=0;n<24;n++){double a=Math.toRadians(n*15-90);float a1=r-dp(10),a2=r-dp(n%6==0?17:13);c.drawLine(x+(float)Math.cos(a)*a1,y+(float)Math.sin(a)*a1,x+(float)Math.cos(a)*a2,y+(float)Math.sin(a)*a2,paint);}
  paint.setStrokeWidth(dp(6));paint.setColor(glassBorder);c.drawCircle(x,y,r,paint);
  if(settings==null||settings.optInt("u_temp_room")!=-1000||previewHeat||pending.containsKey("u_temp_room")){
   paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);paint.setColor((accentColor&0x00FFFFFF)|0x42000000);paint.setStrokeWidth(dp(14));c.drawArc(x-r,y-r,x+r,y+r,-90,(heat-100)*360f/200,false,paint);paint.setStrokeWidth(dp(7));paint.setColor(accentColor);c.drawArc(x-r,y-r,x+r,y+r,-90,(heat-100)*360f/200,false,paint);
   float sweep=(heat-100)*360f/200;if(moving&&sweep>5){float a=-90+(float)((t*65)%sweep);float length=Math.min(14f,-90+sweep-a);paint.setStrokeWidth(dp(3));paint.setColor(0xD9FFFFFF);if(length>0)c.drawArc(x-r,y-r,x+r,y+r,a,length,false,paint);}
  }
  paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setColor(Color.WHITE);paint.setTextSize(Math.min(dp(40),r*.61f));
  String value=settings!=null&&settings.optInt("u_temp_room")==-1000&&!previewHeat&&!pending.containsKey("u_temp_room")?"Выкл.":String.format(java.util.Locale.US,"%.1f°",heat/10f);
  if(value.equals("Выкл."))paint.setTextSize(Math.min(dp(28),r*.49f));c.drawText(value,x,y+dp(8),paint);paint.setTextSize(Math.min(dp(10),r*.14f));paint.setColor(mutedColor);c.drawText("НАГРЕВ ВОЗДУХА",x,y+Math.min(dp(32),r*.46f),paint);if(moving)postInvalidateDelayed(42);
 }
 boolean update(android.view.MotionEvent e){float x=e.getX()-getWidth()/2f,y=e.getY()-getHeight()/2f;double a=Math.toDegrees(Math.atan2(y,x))+90;if(a<0)a+=360;heat=Math.max(100,Math.min(300,100+(int)Math.round(a*200/360/5)*5));invalidate();return true;}
 public boolean onTouchEvent(android.view.MotionEvent e){if(e.getAction()==android.view.MotionEvent.ACTION_DOWN||e.getAction()==android.view.MotionEvent.ACTION_MOVE){previewHeat=true;update(e);return true;}if(e.getAction()==android.view.MotionEvent.ACTION_UP){update(e);send("u_temp_room",heat);previewHeat=false;performClick();return true;}if(e.getAction()==android.view.MotionEvent.ACTION_CANCEL){previewHeat=false;invalidate();}return true;}
 public boolean performClick(){super.performClick();return true;}
 }
 void pair(String a,Runnable ra,String b,Runnable rb){LinearLayout row=new LinearLayout(this);root.addView(row);for(int i=0;i<2;i++){Button v=new Button(this);v.setAllCaps(false);v.setText(i==0?a:b);v.setTextColor(Color.WHITE);v.setBackground(glass(false,dp(16)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(v,lp);final Runnable action=i==0?ra:rb;v.setOnClickListener(w->action.run());}}
 class TrendChart extends android.view.View {
  final java.util.ArrayList<Float> values;final String unit;final float min,max;final android.graphics.Paint paint=new android.graphics.Paint(3);final int color;
  TrendChart(java.util.ArrayList<Float> v,String u,float lo,float hi,int c){super(MainActivity.this);values=v;unit=u;min=lo;max=hi;color=c;setContentDescription("График "+unit);}
  protected void onDraw(android.graphics.Canvas c){
   super.onDraw(c);float l=dp(30),r=getWidth()-dp(10),t=dp(12),b=getHeight()-dp(22);
   paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(Color.rgb(49,59,74));for(int i=0;i<4;i++){float y=t+(b-t)*i/3f;c.drawLine(l,y,r,y,paint);}
   long now=System.currentTimeMillis(),start=now-historyRange;android.graphics.Path path=new android.graphics.Path();boolean previous=false;Float latest=null;float low=Float.POSITIVE_INFINITY,high=Float.NEGATIVE_INFINITY;
   for(int i=0;i<values.size()&&i<sampleTimes.size();i++){Float value=values.get(i);if(value==null){previous=false;continue;}float x=l+(r-l)*Math.max(0,Math.min(1,(sampleTimes.get(i)-start)/(float)historyRange));float y=b-(b-t)*Math.max(0,Math.min(1,(value-min)/(max-min)));if(previous&&i>0&&sampleTimes.get(i)-sampleTimes.get(i-1)<=3*ClimateHistory.BUCKET)path.lineTo(x,y);else path.moveTo(x,y);previous=true;latest=value;low=Math.min(low,value);high=Math.max(high,value);paint.setColor(color);paint.setStrokeWidth(dp(4));paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);c.drawPoint(x,y,paint);}
   paint.setColor(color);paint.setStrokeWidth(dp(2));c.drawPath(path,paint);paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextSize(dp(10));paint.setColor(Color.rgb(154,167,184));if(latest!=null)c.drawText(String.format(java.util.Locale.US,"%.0f %s · мин %.0f · макс %.0f",latest,unit,low,high),l,dp(10),paint);else c.drawText("Пока нет данных",l,dp(10),paint);
   c.drawText(historyRange==ClimateHistory.DAY?"24 ч назад":"7 дней назад",l,getHeight()-dp(4),paint);c.drawText("сейчас",Math.max(l,r-dp(42)),getHeight()-dp(4),paint);
  }
 }
 void chart(String title,java.util.ArrayList<Float> values,String unit,float min,float max,int color){label(title,16);TrendChart v=new TrendChart(values,unit,min,max,color);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(132));lp.setMargins(0,0,0,dp(10));root.addView(v,lp);if(unit.equals("%"))humidityChart=v;else co2Chart=v;}
 void setActive(Button b,boolean active){b.setBackground(glass(active,dp(16)));}
 void renderAutomation(){
  if(automaticLabel[0]!=null){automaticLabel[0].setText(autoCo2?"Автовентиляция по CO₂ · включена":"Автовентиляция по CO₂ · выключена");setActive(automaticLabel[0],autoCo2);}
  if(scheduleLabel!=null){scheduleLabel.setText(scheduleEnabled?"Расписание включено":"Включить расписание");setActive(scheduleLabel,scheduleEnabled);}
  if(scheduleInfo!=null)scheduleInfo.setText(scheduleDescription());
  if(monitorLabel!=null){monitorLabel.setText(monitoring?"Мониторинг и предупреждения · включены":"Включить мониторинг и предупреждения");setActive(monitorLabel,monitoring);}
  if(thresholdLabel!=null)thresholdLabel.setText("Предупреждать при CO₂ ≥ "+alertThreshold+" ppm");
  if(startLabel!=null)startLabel.setText("Начало тихого периода · "+clock(scheduleStart));
  if(endLabel!=null)endLabel.setText("Конец тихого периода · "+clock(scheduleEnd));
  if(dayLabel!=null)dayLabel.setText("Скорость днём · "+daySpeed+"/7");
  if(nightLabel!=null)nightLabel.setText("Скорость в тихий период · "+nightSpeed+"/7");
 }
 void reloadAutomation(){
  android.content.SharedPreferences p=CloudApi.prefs(this);
  boolean co=p.getBoolean("auto_co2",false),sc=p.getBoolean("schedule_enabled",false),mo=p.getBoolean("monitoring_enabled",false);
  if(autoCo2!=co||scheduleEnabled!=sc||monitoring!=mo){autoCo2=co;scheduleEnabled=sc;monitoring=mo;renderAutomation();}
 }
 void persistAutomation(){CloudApi.prefs(this).edit().putBoolean("auto_co2",autoCo2).putBoolean("schedule_enabled",scheduleEnabled).putBoolean("monitoring_enabled",monitoring).putInt("alert_threshold",alertThreshold).putInt("day_speed",daySpeed).putInt("night_speed",nightSpeed).putInt("schedule_start",scheduleStart).putInt("schedule_end",scheduleEnd).apply();renderAutomation();}
 boolean visibleNotifications(){return getSystemService(NotificationManager.class).areNotificationsEnabled()&&(Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED);}
 void disableAutomation(){
  autoCo2=false;scheduleEnabled=false;resetPendingAuto();persistAutomation();if(!monitoring)stopService(new android.content.Intent(this,AutomationService.class));
 }
 void disableAll(){monitoring=false;disableAutomation();}
 void syncBackground(){
  if(!autoCo2&&!scheduleEnabled&&!monitoring){stopService(new android.content.Intent(this,AutomationService.class));return;}
  if(id<0||!visibleNotifications()) {disableAll();status.setText("Разрешите уведомления для фоновой автоматики");return;}
  if(CloudApi.prefs(this).getInt("automation_device_id",-1)!=id){disableAll();return;}
  try{startForegroundService(new android.content.Intent(this,AutomationService.class));}
  catch(RuntimeException e){disableAll();status.setText("Не удалось запустить фоновую автоматику");}
 }
 int pendingMode=0;
 void chooseAutomation(int mode){
  if(busy){status.setText("Дождитесь ответа API перед сменой режима");return;}
  reloadAutomation();
  if((mode==1&&autoCo2)||(mode==2&&scheduleEnabled)){disableAutomation();return;}
  if(mode==3&&monitoring){monitoring=false;persistAutomation();syncBackground();return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
   pendingMode=mode;requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},530);return;
  }
  if(!visibleNotifications()){status.setText("Разрешите уведомления в настройках Android");return;}
  enableAutomation(mode);
 }
 void enableAutomation(int mode){
  if(id<0||readings==null||!visibleNotifications())return;
  if(mode==3)monitoring=true;else{autoCo2=mode==1;scheduleEnabled=mode==2;}resetPendingAuto();
  CloudApi.prefs(this).edit().putInt("automation_device_id",id).apply();
  persistAutomation();syncBackground();
 }
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
  super.onRequestPermissionsResult(request,permissions,results);
  if(request==530){int mode=pendingMode;pendingMode=0;if(mode!=0&&results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)enableAutomation(mode);else status.setText("Фоновая автоматика не запущена: нужны уведомления");}
 }
 void toggleAuto(){chooseAutomation(1);}
 void toggleSchedule(){chooseAutomation(2);}
 void toggleMonitoring(){chooseAutomation(3);}
 void thresholdControls(){String[] choices={"1000 ppm","1200 ppm","1500 ppm"};int[] values={1000,1200,1500};new AlertDialog.Builder(this).setTitle("Порог CO₂").setItems(choices,(dialog,which)->{alertThreshold=values[which];CloudApi.prefs(this).edit().remove("alert_latch_"+id).apply();persistAutomation();}).show();}
 String clock(int value){return String.format(java.util.Locale.getDefault(),"%02d:%02d",value/60,value%60);}
 String scheduleDescription(){return scheduleEnabled?"Ежедневно · тихий период "+clock(scheduleStart)+"–"+clock(scheduleEnd)+" · "+nightSpeed+"/7\nРаботает в фоне, пока включено уведомление.":(autoCo2?"Расписание выключено · управление по CO₂ активно.":"Расписание выключено.");}
 void scheduleControls(){
  label("Расписание вентиляции",18);scheduleInfo=label(scheduleDescription(),13);
  btn(scheduleEnabled?"Расписание включено":"Включить расписание",this::toggleSchedule);
  startLabel=btn("Начало тихого периода · "+clock(scheduleStart),()->new android.app.TimePickerDialog(this,(v,h,m)->{scheduleStart=h*60+m;persistAutomation();},scheduleStart/60,scheduleStart%60,true).show());
  endLabel=btn("Конец тихого периода · "+clock(scheduleEnd),()->new android.app.TimePickerDialog(this,(v,h,m)->{scheduleEnd=h*60+m;persistAutomation();},scheduleEnd/60,scheduleEnd%60,true).show());
  dayLabel=label("Скорость днём · "+daySpeed+"/7",13);SeekBar day=new SeekBar(this);day.setMax(6);day.setProgress(daySpeed-1);root.addView(day);
  day.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){daySpeed=n+1;persistAutomation();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  nightLabel=label("Скорость в тихий период · "+nightSpeed+"/7",13);SeekBar night=new SeekBar(this);night.setMax(6);night.setProgress(nightSpeed-1);root.addView(night);
  night.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){nightSpeed=n+1;persistAutomation();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
 }

 LinearLayout column(){LinearLayout box=new LinearLayout(this);box.setOrientation(1);return box;}

 void selectTab(int value){
  selectedTab=value;
  for(int i=0;i<4;i++){if(pages[i]!=null)pages[i].setVisibility(i==value?android.view.View.VISIBLE:android.view.View.GONE);if(tabs[i]!=null){tabs[i].setBackground(glass(i==value,dp(13)));tabs[i].setTextColor(i==value?Color.WHITE:mutedColor);}}
  if(bodyScroll!=null)bodyScroll.scrollTo(0,0);refreshMotion();
 }
 void buildTabs(){
  String[] names={"Климат","Режимы","Авто","История"};int[] glyphs={R.drawable.ic_home,R.drawable.ic_modes,R.drawable.ic_auto,R.drawable.ic_history};
  LinearLayout row=new LinearLayout(this);row.setPadding(dp(10),dp(5),dp(10),dp(8));row.setBackground(glass(false,dp(20)));
  for(int i=0;i<4;i++){final int selected=i;Button b=new Button(this);b.setAllCaps(false);b.setText(names[i]);b.setTextSize(12);b.setMinWidth(0);b.setPadding(0,dp(5),0,dp(4));android.graphics.drawable.Drawable icon=getDrawable(glyphs[i]).mutate();icon.setTint(accentColor);icon.setBounds(0,0,dp(22),dp(22));b.setCompoundDrawables(null,icon,null,null);b.setCompoundDrawablePadding(dp(2));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(64),1);lp.setMargins(dp(2),0,dp(2),0);row.addView(b,lp);tabs[i]=b;b.setOnClickListener(v->selectTab(selected));}
  LinearLayout header=root;android.view.ViewParent old=header.getParent();if(old instanceof ScrollView)((ScrollView)old).removeView(header);
  LinearLayout frame=column();frame.setBackgroundColor(Color.TRANSPARENT);header.setPadding(dp(16),dp(12),dp(16),dp(2));frame.addView(header,new LinearLayout.LayoutParams(-1,-2));
  bodyScroll=new ScrollView(this);bodyScroll.setFillViewport(true);LinearLayout content=column();content.setPadding(dp(16),dp(4),dp(16),dp(18));bodyScroll.addView(content);frame.addView(bodyScroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout.LayoutParams nav=new LinearLayout.LayoutParams(-1,-2);nav.setMargins(dp(12),dp(2),dp(12),dp(8));frame.addView(row,nav);
  for(int i=0;i<4;i++){pages[i]=column();content.addView(pages[i],new LinearLayout.LayoutParams(-1,-2));}
  setThemedContent(frame);selectTab(0);
 }
 TextView metric(LinearLayout row,String title,String unit){
  LinearLayout box=column();box.setPadding(dp(13),dp(12),dp(13),dp(12));box.setBackground(panel(cardColor,dp(18)));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(box,lp);
  LinearLayout titleRow=new LinearLayout(this);titleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);box.addView(titleRow);
  TextView titleView=new TextView(this);titleView.setText(title);titleView.setTextColor(mutedColor);titleView.setTextSize(12);titleRow.addView(titleView,new LinearLayout.LayoutParams(0,-2,1));
  ImageView indicator=new ImageView(this);indicator.setImageResource(title.equals("CO₂")?R.drawable.ic_air:title.equals("Вентилятор")?R.drawable.ic_fan:R.drawable.ic_drop);indicator.setColorFilter(accentColor);titleRow.addView(indicator,new LinearLayout.LayoutParams(dp(22),dp(22)));
  TextView val=new TextView(this);val.setText("—");val.setTextSize(27);val.setTypeface(android.graphics.Typeface.DEFAULT,1);val.setTextColor(Color.WHITE);val.setPadding(0,dp(4),0,dp(3));box.addView(val);
  TextView foot=new TextView(this);foot.setText(unit);foot.setTextColor(mutedColor);foot.setTextSize(11);box.addView(foot);return val;
 }
 String numText(JSONObject j,String key,String fallback){if(j==null||!j.has(key)||j.isNull(key))return fallback;return j.optString(key,fallback);}
 void updateDashboard(JSONObject d){
  JSONObject c=d.optJSONObject("condition"),st=d.optJSONObject("settings");
  if(co2Card!=null){co2Card.setText(numText(c,"co2_ppm","—"));int ppm=c==null?-1:c.optInt("co2_ppm",-1);co2Card.setTextColor(ppm<0?Color.WHITE:ppm>=1200?Color.rgb(250,179,120):ppm>=1000?Color.rgb(244,215,135):accentColor);}
  if(humidityCard!=null)humidityCard.setText(numText(c,"hum_room","—")+(c!=null&&c.has("hum_room")?"%":""));
  if(fanCard!=null)fanCard.setText(st==null?"—":st.optBoolean("u_pwr_on")?(st.optInt("u_fan_speed")+1)+"/7":"Выкл.");
  if(heatCard!=null)heatCard.setText(st==null||!st.has("u_hum_stg")?"—":st.optInt("u_hum_stg")==0?"Выкл.":st.optString("u_hum_stg"));
  if(deviceCard!=null&&st!=null)deviceCard.setText(st.optInt("u_damp_pos")==0?"Приток":st.optInt("u_damp_pos")==1?"Смешанный режим":"Рециркуляция");
  if(heatStateLabel!=null&&st!=null)heatStateLabel.setText(st.optInt("u_temp_room")==-1000?"НАГРЕВ ВЫКЛЮЧЕН":"УСТАВКА ТЕМПЕРАТУРЫ");
  if(st!=null){if(powerSwitch!=null){updatingPower=true;powerSwitch.setChecked(st.optBoolean("u_pwr_on"));powerSwitch.setText(st.optBoolean("u_pwr_on")?"Вентилятор включён":"Вентилятор выключен");updatingPower=false;}for(int i=0;i<7;i++)if(speedButtons[i]!=null)setActive(speedButtons[i],i==st.optInt("u_fan_speed",-1));}
  if(humidState!=null&&st!=null)humidState.setText("Текущее увлажнение: "+(st.has("u_hum_stg")?(st.optInt("u_hum_stg")==0?"выключено":"ступень "+st.optInt("u_hum_stg")):"нет данных"));
  if(fanSpeedLabel!=null)fanSpeedLabel.setText(fanRunning()?(st.optInt("u_fan_speed")+1)+"/7":"Выкл.");refreshMotion();
  if(nightState!=null&&st!=null)nightState.setText("Ночной режим: "+(st.has("u_night")?(st.optBoolean("u_night")?"включён":"выключен"):"нет данных"));
  if(st!=null){for(ExtraChoice choice:extraChoices)setActive(choice.button,ExtraControls.equal(st.opt(choice.key),choice.value));for(ExtraChoice choice:humidQuickChoices)setActive(choice.button,ExtraControls.equal(st.opt(choice.key),choice.value));}
 }

 Button smallButton(String title,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextColor(Color.WHITE);b.setTextSize(18);b.setMinWidth(0);b.setPadding(0,0,0,0);b.setBackground(glass(false,dp(15)));b.setOnClickListener(v->action.run());return b;}
 TextView personalMetric(LinearLayout parent,String title,String unit){
  LinearLayout box=column();box.setPadding(dp(10),dp(7),dp(10),dp(7));box.setBackground(glass(false,dp(16)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(2),dp(3),dp(2),dp(3));parent.addView(box,lp);
  TextView caption=new TextView(this);caption.setText(title);caption.setTextSize(12);caption.setTextColor(mutedColor);box.addView(caption);
  TextView val=new TextView(this);val.setText("—");val.setTextColor(Color.WHITE);val.setTextSize(24);val.setTypeface(android.graphics.Typeface.DEFAULT,1);box.addView(val);
  if(!unit.isEmpty()){TextView foot=new TextView(this);foot.setText(unit);foot.setTextSize(10);foot.setTextColor(mutedColor);box.addView(foot);}return val;
 }
 void personalTop(){
  LinearLayout row=new LinearLayout(this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(row);
  LinearLayout stats=column();row.addView(stats,new LinearLayout.LayoutParams(0,-2,1));co2Card=personalMetric(stats,"CO₂","ppm");humidityCard=personalMetric(stats,"Влажность","");
  LinearLayout controls=column();controls.setGravity(android.view.Gravity.CENTER);row.addView(controls,new LinearLayout.LayoutParams(0,-2,1.16f));
  Dial dial=new Dial();heatDial=dial;controls.addView(dial,new LinearLayout.LayoutParams(-1,dp(154)));
  LinearLayout adjust=new LinearLayout(this);controls.addView(adjust);
  Button minus=smallButton("−",()->{heat=Math.max(100,heat-5);dial.invalidate();send("u_temp_room",heat);});adjust.addView(minus,new LinearLayout.LayoutParams(0,dp(38),1));
  Button plus=smallButton("+",()->{heat=Math.min(300,heat+5);dial.invalidate();send("u_temp_room",heat);});adjust.addView(plus,new LinearLayout.LayoutParams(0,dp(38),1));
  Button off=smallButton("Нагрев выкл.",()->send("u_temp_room",-1000));off.setTextSize(12);controls.addView(off,new LinearLayout.LayoutParams(-1,dp(35)));
  android.widget.Space gap=new android.widget.Space(this);int h=getResources().getConfiguration().screenHeightDp;root.addView(gap,new LinearLayout.LayoutParams(-1,dp(Math.max(100,Math.min(230,h/4)))));
 }
 void show(JSONObject d){
  id=d.optInt("id",-1);reloadAutomation();if((autoCo2||scheduleEnabled||monitoring)&&CloudApi.prefs(this).getInt("automation_device_id",-1)!=id)disableAll();
  humidityHistory.clear();co2History.clear();base();device=d;settings=d.optJSONObject("settings");
  LinearLayout deviceRow=new LinearLayout(this);deviceRow.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(deviceRow);
  TextView deviceName=new TextView(this);deviceName.setText("AIRNANNY · "+d.optString("name","A7"));deviceName.setTextColor(Color.WHITE);deviceName.setTextSize(15);deviceRow.addView(deviceName,new LinearLayout.LayoutParams(0,-2,1));
  Button theme=smallButton("Оформление",this::chooseTheme);theme.setTextSize(12);deviceRow.addView(theme,new LinearLayout.LayoutParams(dp(113),dp(36)));
  readings=new TextView(this);readings.setText(summary(d));status.setText("Облако подключено · автообновление");lastUpdated=label(updateTime(),11);
  LinearLayout top=root;buildTabs();
  root=pages[0];heat=settings==null?100:Math.max(100,Math.min(300,settings.optInt("u_temp_room",100)));
  if(themeIndex==PERSONAL_THEME){personalTop();}else{
  TextView title=label("КЛИМАТ ДОМА",20);title.setGravity(android.view.Gravity.CENTER);title.setTextColor(mutedColor);
  LinearLayout metrics=new LinearLayout(this);root.addView(metrics);co2Card=metric(metrics,"CO₂","ppm");humidityCard=metric(metrics,"Влажность","воздуха");
  LinearLayout dialRow=new LinearLayout(this);dialRow.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(dialRow);
  Button minus=smallButton("−",()->{heat=Math.max(100,heat-5);if(heatDial!=null)heatDial.invalidate();send("u_temp_room",heat);});dialRow.addView(minus,new LinearLayout.LayoutParams(dp(45),dp(48)));
  Dial dial=new Dial();heatDial=dial;dialRow.addView(dial,new LinearLayout.LayoutParams(0,dp(230),1));
  Button plus=smallButton("+",()->{heat=Math.min(300,heat+5);dial.invalidate();send("u_temp_room",heat);});dialRow.addView(plus,new LinearLayout.LayoutParams(dp(45),dp(48)));
  heatStateLabel=label("УСТАВКА ТЕМПЕРАТУРЫ",11);heatStateLabel.setGravity(android.view.Gravity.CENTER);heatStateLabel.setTextColor(mutedColor);
  btn("Отключить нагрев",()->send("u_temp_room",-1000));

  }
  powerSwitch=new Switch(this);powerSwitch.setText("Вентилятор");powerSwitch.setTextColor(Color.WHITE);powerSwitch.setTextSize(16);powerSwitch.setPadding(dp(14),dp(12),dp(14),dp(12));powerSwitch.setBackground(glass(false,dp(16)));powerSwitch.setThumbTintList(android.content.res.ColorStateList.valueOf(accentColor));if(themeIndex!=PERSONAL_THEME)root.addView(powerSwitch,new LinearLayout.LayoutParams(-1,dp(60)));
  powerSwitch.setOnCheckedChangeListener((v,on)->{if(!updatingPower)send("u_pwr_on",on);});
  LinearLayout fanPanel=column();fanPanel.setPadding(dp(9),dp(7),dp(9),dp(9));fanPanel.setBackground(glass(false,dp(18)));LinearLayout.LayoutParams fanLp=new LinearLayout.LayoutParams(-1,-2);fanLp.setMargins(dp(3),dp(6),dp(3),dp(5));root.addView(fanPanel,fanLp);
  LinearLayout fanHeader=new LinearLayout(this);fanHeader.setGravity(android.view.Gravity.CENTER_VERTICAL);fanPanel.addView(fanHeader);
  fanGlyph=new FanGlyph();fanHeader.addView(fanGlyph,new LinearLayout.LayoutParams(dp(34),dp(36)));
  TextView fanTitle=new TextView(this);fanTitle.setText("Вентиляция");fanTitle.setTextSize(17);fanTitle.setTextColor(Color.WHITE);fanTitle.setTypeface(android.graphics.Typeface.DEFAULT,1);fanHeader.addView(fanTitle,new LinearLayout.LayoutParams(0,-2,1));
  fanSpeedLabel=new TextView(this);fanSpeedLabel.setTextColor(accentColor);fanSpeedLabel.setTextSize(16);fanHeader.addView(fanSpeedLabel);
  LinearLayout speeds=new LinearLayout(this);fanPanel.addView(speeds);for(int i=0;i<7;i++){final int speed=i;Button b=smallButton(String.valueOf(i+1),()->send("u_fan_speed",speed));b.setTextSize(15);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(42),1);p.setMargins(dp(2),0,dp(2),0);speeds.addView(b,p);speedButtons[i]=b;}
  humidQuick=column();humidQuick.setPadding(dp(10),dp(6),dp(10),dp(8));humidQuick.setBackground(glass(false,dp(18)));LinearLayout.LayoutParams humidLp=new LinearLayout.LayoutParams(-1,-2);humidLp.setMargins(dp(3),dp(4),dp(3),dp(8));root.addView(humidQuick,humidLp);renderQuickHumidity();
  if(themeIndex==PERSONAL_THEME)root.addView(powerSwitch,new LinearLayout.LayoutParams(-1,dp(52)));
  label("Режим вентиляции",18);modeRow();deviceCard=label("",12);deviceCard.setTextColor(mutedColor);
  LinearLayout metrics2=new LinearLayout(this);root.addView(metrics2);fanCard=metric(metrics2,"Вентилятор","скорость");heatCard=metric(metrics2,"Увлажнение","ступень");
  btn("Мои устройства",()->work(()->devices()));
  root=pages[1];label("Режимы AIRNANNY",22);extraPanel=column();root.addView(extraPanel);renderExtras();
  root=pages[2];label("Умная вентиляция",22);
  Button automatic=btn(autoCo2?"Автовентиляция по CO₂ · включена":"Автовентиляция по CO₂ · выключена",this::toggleAuto);automaticLabel[0]=automatic;if(autoCo2)setActive(automatic,true);
  label("Скорость по CO₂: <800 → 1/7, 800–999 → 2/7, 1000–1199 → 4/7, ≥1200 → 6/7.",13);
  label("Мониторинг",18);monitorLabel=btn(monitoring?"Мониторинг и предупреждения · включены":"Включить мониторинг и предупреждения",this::toggleMonitoring);setActive(monitorLabel,monitoring);thresholdLabel=btn("Предупреждать при CO₂ ≥ "+alertThreshold+" ppm",this::thresholdControls);
  scheduleControls();label("Автоматика CO₂ и расписание взаимоисключающие. Для фона требуется уведомление. Остановка через уведомление или ручную настройку.",12);
  root=pages[3];label("История микроклимата",22);pair("24 часа",()->{historyRange=ClimateHistory.DAY;refreshHistory();},"7 дней",()->{historyRange=7*ClimateHistory.DAY;refreshHistory();});historySummary=label("",12);chart("Влажность · %",humidityHistory,"%",0,100,Color.rgb(86,205,184));chart("CO₂ · ppm",co2History,"ppm",400,2500,accentColor);
  root=top;highlight(d);addSample(d);if(autoCo2||scheduleEnabled||monitoring)syncBackground();
 }
 static class ExtraChoice{final String key;final Object value;final Button button;ExtraChoice(String k,Object v,Button b){key=k;value=v;button=b;}}
 Button extraButton(String text,Runnable action){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextColor(Color.WHITE);b.setBackground(panel(cardColor,dp(14)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));extraPanel.addView(b,lp);b.setOnClickListener(v->action.run());return b;}
 TextView extraText(String text){TextView v=new TextView(this);v.setText(text);v.setTextSize(13);v.setTextColor(Color.rgb(180,198,215));v.setPadding(0,dp(6),0,dp(6));extraPanel.addView(v);return v;}

 void renderQuickHumidity(){
  if(humidQuick==null)return;humidQuick.removeAllViews();humidQuickChoices.clear();TextView title=new TextView(this);title.setText("Мощность увлажнителя");title.setTextSize(15);title.setTextColor(Color.WHITE);title.setTypeface(android.graphics.Typeface.DEFAULT,1);title.setPadding(dp(3),dp(5),0,dp(4));humidQuick.addView(title);humWave=new HumWave();humidQuick.addView(humWave,new LinearLayout.LayoutParams(-1,dp(20)));
  JSONObject map=ExtraControls.map(this,id,"humid");JSONArray values=map.optJSONArray("values");String key=map.optString("key","");
  if(values==null||values.length()<2||!ExtraControls.matches("humid",key)){Button setup=smallButton("Настроить увлажнение",()->{extrasAdvanced=true;renderExtras();selectTab(1);});setup.setTextSize(13);humidQuick.addView(setup,new LinearLayout.LayoutParams(-1,dp(42)));return;}
  LinearLayout row=null;for(int i=0;i<values.length();i++){if(i%4==0){row=new LinearLayout(this);humidQuick.addView(row);}Object value=values.opt(i);String caption=i==0?"Выкл.":humidStageLabel(key,value,i);Button b=smallButton(caption,()->sendExtra("humid",key,value));b.setTextSize(14);int glyph=humidIcon(caption,i);if(glyph!=0)controlIcon(b,glyph);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(64),1);lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(b,lp);humidQuickChoices.add(new ExtraChoice(key,value,b));}
  if(values.length()<4){Button more=smallButton("+ Добавить ступень",()->{extrasAdvanced=true;renderExtras();selectTab(1);});more.setTextSize(12);humidQuick.addView(more,new LinearLayout.LayoutParams(-1,dp(34)));}
  if(settings!=null)for(ExtraChoice choice:humidQuickChoices)setActive(choice.button,ExtraControls.equal(settings.opt(choice.key),choice.value));
 }
 String humidStageLabel(String key,Object value,int savedIndex){return key.equals("u_hum_stg")&&value instanceof Number?String.valueOf(((Number)value).intValue()):String.valueOf(savedIndex);}
 void renderExtras(){
  if(extraPanel==null)return;extraPanel.removeAllViews();extraChoices.clear();humidState=null;nightState=null;
  renderFeature("humid","Увлажнитель");renderFeature("night","Фирменный ночной режим");
  extraButton(extrasAdvanced?"Скрыть расширенные настройки":"Расширенные настройки",()->{extrasAdvanced=!extrasAdvanced;renderExtras();});
  if(extrasAdvanced)extraButton("Показать параметры устройства (только чтение)",this::extraDiagnostic);
  renderQuickHumidity();if(device!=null)updateDashboard(device);
 }
 void renderFeature(String kind,String title){
  TextView state=extraText(title);if(kind.equals("humid"))humidState=state;else nightState=state;
  JSONObject mapping=ExtraControls.map(this,id,kind);JSONArray values=mapping.optJSONArray("values");String key=mapping.optString("key","");
  if(values!=null&&values.length()>=2&&ExtraControls.matches(kind,key)){
   for(int i=0;i<values.length();i++){Object value=values.opt(i);Button b=extraButton(i==0?(kind.equals("humid")?"Увлажнение · выкл.":"Ночной режим · выкл."):kind.equals("night")?"Ночной режим · вкл.":"Увлажнение · уровень "+humidStageLabel(key,value,i),()->sendExtra(kind,key,value));extraChoices.add(new ExtraChoice(key,value,b));}
   if(extrasAdvanced){
    if(kind.equals("humid"))extraButton("Запомнить другой уровень из AirNanny",()->captureExtra(kind,3));
    extraButton("Перенастроить · считать выключенное положение",()->captureExtra(kind,1));
   }
  }else{extraText("Подтвердите параметр: выключите функцию в AirNanny, затем сохраните положение.");extraButton("1. Запомнить выключено",()->captureExtra(kind,1));}
  if(ExtraControls.hasBefore(this,id,kind)){extraText("Включите только эту функцию в официальном AirNanny и сохраните положение.");extraButton("2. Запомнить включено",()->captureExtra(kind,2));}
 }
 void captureExtra(String kind,int step){
  if(busy){status.setText("Дождитесь обновления");return;}int target=id;
  work(()->{try{
   JSONObject d=fetchDevice(target),st=d.optJSONObject("settings");if(st==null)throw new IOException("Нет параметров API");
   if(step==1)ExtraControls.first(this,target,kind,st);else if(step==2)ExtraControls.second(this,target,kind,st);else ExtraControls.more(this,target,kind,st);
   runOnUiThread(()->{if(id==target&&readings!=null){renderExtras();status.setText(step==1?"Исходное положение сохранено":"Положение подтверждено чтением API");}});
  }catch(Exception e){runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Проверка функции").setMessage(e.getMessage()).setPositiveButton("ОК",null).show());}});
 }
 void sendExtra(String kind,String key,Object value){
  if(settings==null||!ExtraControls.canSend(kind,key,value,settings)){status.setText("Параметр не подтверждён API");return;}
  send(key,value);
 }
 void extraDiagnostic(){if(busy)return;int target=id;work(()->{JSONObject st=fetchDevice(target).optJSONObject("settings");if(st==null)throw new IOException("Нет параметров устройства");String result=ExtraControls.diagnostic(st);runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Настройки AIRNANNY · только чтение").setMessage(result).setPositiveButton("Закрыть",null).show());});}

 Button[] automaticLabel=new Button[1];
 void syncControls(){if(settings==null)return;if(!pending.containsKey("u_temp_room")){int h=settings.optInt("u_temp_room",100);heat=Math.max(100,Math.min(300,h));if(heatDial!=null)heatDial.invalidate();}if(fanBar!=null&&!draggingFan&&!pending.containsKey("u_fan_speed"))fanBar.setProgress(Math.max(0,Math.min(6,settings.optInt("u_fan_speed"))));}
 void send(String key,Object value){pending.put(key,value);commandError="";reloadAutomation();if(autoCo2||scheduleEnabled)disableAutomation();if(busy)status.setText("Команда в очереди");drainCommands();}
 void drainCommands(){if(busy||pending.isEmpty()||readings==null)return;String key=pending.keySet().iterator().next();Object value=pending.remove(key);int target=id;work(()->{try{JSONObject confirmed=setAndVerify(target,key,value);runOnUiThread(()->{if(id==target&&readings!=null){device=confirmed;settings=confirmed.optJSONObject("settings");readings.setText(summary(confirmed));highlight(confirmed);syncControls();commandError="";status.setText("Команда подтверждена API");if(lastUpdated!=null)lastUpdated.setText(updateTime());addSample(confirmed);}});}catch(Exception e){JSONObject fresh=null;try{fresh=fetchDevice(target);}catch(Exception ignored){}final JSONObject actual=fresh;runOnUiThread(()->{if(id==target&&readings!=null){if(actual!=null){device=actual;settings=actual.optJSONObject("settings");readings.setText(summary(actual));highlight(actual);if(lastUpdated!=null)lastUpdated.setText(updateTime());}syncControls();commandError="Команда не подтверждена: "+e.getMessage();status.setText(commandError);}});}});}
}
