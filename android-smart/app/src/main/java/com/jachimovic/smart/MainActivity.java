package com.jachimovic.smart;
import android.app.*;import android.os.*;import android.widget.*;import android.graphics.Color;import org.json.*;import java.net.*;import java.io.*;import java.util.concurrent.*;
public class MainActivity extends Activity {
 LinearLayout root; TextView status,lastUpdated,scheduleInfo; EditText phone,code; String token="",number="",refresh=""; boolean busy=false; final java.util.LinkedHashMap<String,Object> pending=new java.util.LinkedHashMap<>(); String commandError=""; Dial heatDial; SeekBar fanBar; boolean draggingFan=false; TextView readings; Handler timer=new Handler(); int id=-1; JSONObject settings,device; ExecutorService worker=Executors.newSingleThreadExecutor();
 final int bgColor=Color.rgb(10,15,25),accentColor=Color.rgb(84,232,222),cardColor=Color.rgb(23,35,52);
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
 void base(){pending.clear();commandError="";heatDial=null;fanBar=null;draggingFan=false;readings=null;lastUpdated=null;scheduleInfo=null;device=null;humidityChart=null;co2Chart=null;scheduleLabel=null;startLabel=null;endLabel=null;dayLabel=null;nightLabel=null;monitorLabel=null;thresholdLabel=null;extraPanel=null;historySummary=null;co2Card=null;humidityCard=null;fanCard=null;heatCard=null;deviceCard=null;humidState=null;nightState=null;extraChoices.clear();pages=new LinearLayout[4];tabs=new Button[4];bodyScroll=null;automaticLabel[0]=null;modeButtons.clear();ScrollView s=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(16),dp(16),dp(20));s.setBackgroundColor(bgColor);root.setBackgroundColor(bgColor);s.addView(root);setContentView(s);LinearLayout header=new LinearLayout(this);header.setGravity(android.view.Gravity.CENTER_VERTICAL);root.addView(header);ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_launcher);header.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));LinearLayout brandBox=new LinearLayout(this);brandBox.setOrientation(1);brandBox.setPadding(dp(12),0,0,0);header.addView(brandBox,new LinearLayout.LayoutParams(0,-2,1));TextView brand=new TextView(this);brand.setText("JACHIMOVIČ");brand.setTextColor(Color.WHITE);brand.setTextSize(20);brand.setTypeface(android.graphics.Typeface.DEFAULT,1);brandBox.addView(brand);TextView subtitle=new TextView(this);subtitle.setText("SMART 5.6  ·  AIR CONTROL");subtitle.setTextColor(accentColor);subtitle.setTextSize(12);brandBox.addView(subtitle);status=label("",13);status.setTextColor(accentColor);status.setPadding(dp(10),dp(8),dp(10),dp(8));status.setBackground(panel(Color.rgb(13,55,59),dp(12)));}
 android.graphics.drawable.GradientDrawable panel(int color,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
 TextView label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);if(size>=18)v.setTypeface(android.graphics.Typeface.DEFAULT,1);v.setTextColor(Color.rgb(239,243,250));v.setPadding(0,dp(7),0,dp(7));v.setMaxLines(3);root.addView(v);return v;}
 Button btn(String t,Runnable r){Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(Color.rgb(231,240,251));android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(Color.rgb(31,48,68));bg.setCornerRadius(dp(16));bg.setStroke(dp(1),Color.rgb(49,67,89));b.setBackground(bg);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(6),0,dp(6));root.addView(b,lp);b.setOnClickListener(v->r.run());if(t.equals("Расписание включено")||t.equals("Включить расписание"))scheduleLabel=b;return b;}
 void save()throws Exception{CloudApi.save(this,token,refresh);}
 void restore()throws Exception{JSONObject j=CloudApi.restore(this);token=j.optString("access","");refresh=j.optString("refresh","");}
 public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bgColor);getWindow().setNavigationBarColor(bgColor);android.content.SharedPreferences p=CloudApi.prefs(this);autoCo2=p.getBoolean("auto_co2",false);scheduleEnabled=p.getBoolean("schedule_enabled",false);monitoring=p.getBoolean("monitoring_enabled",false);alertThreshold=p.getInt("alert_threshold",1200);if(autoCo2&&scheduleEnabled){scheduleEnabled=false;p.edit().putBoolean("schedule_enabled",false).apply();}daySpeed=p.getInt("day_speed",2);nightSpeed=p.getInt("night_speed",1);scheduleStart=p.getInt("schedule_start",22*60);scheduleEnd=p.getInt("schedule_end",7*60);lastAutoSwitchAt=p.getLong("auto_last_switch",0);login();try{restore();if(!token.isEmpty())work(()->devices());}catch(Exception e){status.setText("Войдите повторно");}}
 @Override protected void onResume(){super.onResume();reloadAutomation();if(readings!=null)syncBackground();timer.removeCallbacks(tick);timer.postDelayed(tick,15000);}
 @Override protected void onPause(){timer.removeCallbacks(tick);super.onPause();}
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
 void highlight(JSONObject d){updateDashboard(d);JSONObject st=d.optJSONObject("settings");if(st==null)return;for(java.util.Map.Entry<Integer,Button> e:modeButtons.entrySet()){android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setCornerRadius(dp(14));bg.setColor(e.getKey()==st.optInt("u_damp_pos",-1)?Color.rgb(0,115,130):Color.rgb(30,58,86));e.getValue().setBackground(bg);}}
 void modeRow(){LinearLayout row=new LinearLayout(this);root.addView(row,new LinearLayout.LayoutParams(-1,-2));String[] names={"Приток","Смешанный","Рециркуляция"};for(int i=0;i<names.length;i++){final int mode=i;Button b=new Button(this);b.setText(names[i]);b.setAllCaps(false);b.setTextSize(12);b.setPadding(dp(3),0,dp(3),0);b.setMinWidth(0);b.setTextColor(Color.WHITE);b.setBackground(panel(cardColor,dp(14)));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(54),1);p.setMargins(dp(2),dp(4),dp(2),dp(4));row.addView(b,p);b.setOnClickListener(v->send("u_damp_pos",mode));modeButtons.put(mode,b);}}
 class Dial extends android.view.View {
 android.graphics.Paint paint=new android.graphics.Paint(3);
 Dial(){super(MainActivity.this);}
 protected void onDraw(android.graphics.Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(15);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(8));paint.setColor(Color.rgb(38,57,79));c.drawCircle(x,y,r,paint);paint.setColor(accentColor);paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);c.drawArc(x-r,y-r,x+r,y+r,-90,(heat-100)*360f/200,false,paint);paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setColor(Color.WHITE);paint.setTextSize(dp(38));c.drawText(String.format(java.util.Locale.US,"%.1f°",heat/10f),x,y+dp(8),paint);paint.setTextSize(dp(12));paint.setColor(Color.rgb(148,163,184));c.drawText("НАГРЕВ • УСТАВКА",x,y+dp(34),paint);}
 boolean update(android.view.MotionEvent e){float x=e.getX()-getWidth()/2f,y=e.getY()-getHeight()/2f;double a=Math.toDegrees(Math.atan2(y,x))+90;if(a<0)a+=360;heat=Math.max(100,Math.min(300,100+(int)Math.round(a*200/360/5)*5));invalidate();return true;}
 public boolean onTouchEvent(android.view.MotionEvent e){if(e.getAction()==android.view.MotionEvent.ACTION_DOWN||e.getAction()==android.view.MotionEvent.ACTION_MOVE){update(e);return true;}if(e.getAction()==android.view.MotionEvent.ACTION_UP){update(e);send("u_temp_room",heat);performClick();return true;}return true;}
 public boolean performClick(){super.performClick();return true;}
 }
 void pair(String a,Runnable ra,String b,Runnable rb){LinearLayout row=new LinearLayout(this);root.addView(row);for(int i=0;i<2;i++){Button v=new Button(this);v.setAllCaps(false);v.setText(i==0?a:b);v.setTextColor(Color.WHITE);android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(Color.rgb(30,58,86));bg.setCornerRadius(dp(14));v.setBackground(bg);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(v,lp);final Runnable action=i==0?ra:rb;v.setOnClickListener(w->action.run());}}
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
 void setActive(Button b,boolean active){android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(active?Color.rgb(31,101,78):Color.rgb(31,48,68));bg.setCornerRadius(dp(16));bg.setStroke(dp(1),active?Color.rgb(58,145,110):Color.rgb(49,67,89));b.setBackground(bg);}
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
  for(int i=0;i<4;i++){if(pages[i]!=null)pages[i].setVisibility(i==value?android.view.View.VISIBLE:android.view.View.GONE);if(tabs[i]!=null){tabs[i].setBackground(panel(i==value?Color.rgb(29,100,104):Color.rgb(22,31,45),dp(12)));tabs[i].setTextColor(i==value?Color.WHITE:Color.rgb(164,179,197));}}
  if(bodyScroll!=null)bodyScroll.scrollTo(0,0);
 }
 void buildTabs(){
  String[] names={"Климат","Режимы","Автоматика","История"};
  LinearLayout row=new LinearLayout(this);row.setPadding(0,dp(6),0,dp(6));root.addView(row);
  for(int i=0;i<4;i++){final int selected=i;Button b=new Button(this);b.setAllCaps(false);b.setText(names[i]);b.setTextSize(12);b.setMinWidth(0);b.setPadding(0,0,0,0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);lp.setMargins(dp(2),0,dp(2),0);row.addView(b,lp);tabs[i]=b;b.setOnClickListener(v->selectTab(selected));}
  LinearLayout header=root;android.view.ViewParent old=header.getParent();if(old instanceof ScrollView)((ScrollView)old).removeView(header);
  LinearLayout frame=column();frame.setBackgroundColor(bgColor);header.setPadding(dp(16),dp(14),dp(16),dp(2));frame.addView(header,new LinearLayout.LayoutParams(-1,-2));
  bodyScroll=new ScrollView(this);bodyScroll.setFillViewport(true);LinearLayout content=column();content.setPadding(dp(16),dp(4),dp(16),dp(24));bodyScroll.addView(content);frame.addView(bodyScroll,new LinearLayout.LayoutParams(-1,0,1));
  for(int i=0;i<4;i++){pages[i]=column();content.addView(pages[i],new LinearLayout.LayoutParams(-1,-2));}
  setContentView(frame);selectTab(0);
 }
 TextView metric(LinearLayout row,String title,String unit){
  LinearLayout box=column();box.setPadding(dp(13),dp(12),dp(13),dp(12));box.setBackground(panel(cardColor,dp(18)));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(box,lp);
  TextView titleView=new TextView(this);titleView.setText(title);titleView.setTextColor(Color.rgb(159,177,202));titleView.setTextSize(13);box.addView(titleView);
  TextView val=new TextView(this);val.setText("—");val.setTextSize(25);val.setTypeface(android.graphics.Typeface.DEFAULT,1);val.setTextColor(Color.WHITE);val.setPadding(0,dp(4),0,dp(3));box.addView(val);
  TextView foot=new TextView(this);foot.setText(unit);foot.setTextColor(Color.rgb(159,177,202));foot.setTextSize(11);box.addView(foot);return val;
 }
 String numText(JSONObject j,String key,String fallback){if(j==null||!j.has(key)||j.isNull(key))return fallback;return j.optString(key,fallback);}
 void updateDashboard(JSONObject d){
  JSONObject c=d.optJSONObject("condition"),st=d.optJSONObject("settings");
  if(co2Card!=null){co2Card.setText(numText(c,"co2_ppm","—"));int ppm=c==null?-1:c.optInt("co2_ppm",-1);co2Card.setTextColor(ppm<0?Color.WHITE:ppm>=1200?Color.rgb(250,179,120):ppm>=1000?Color.rgb(244,215,135):accentColor);}
  if(humidityCard!=null)humidityCard.setText(numText(c,"hum_room","—")+(c!=null&&c.has("hum_room")?"%":""));
  if(fanCard!=null)fanCard.setText(st==null?"—":st.optBoolean("u_pwr_on")?(st.optInt("u_fan_speed")+1)+"/7":"Выкл.");
  if(heatCard!=null)heatCard.setText(st==null?"—":st.optInt("u_temp_room")==-1000?"Выкл.":String.format(java.util.Locale.US,"%.1f°",st.optInt("u_temp_room")/10.0));
  if(deviceCard!=null&&st!=null)deviceCard.setText((st.optBoolean("u_pwr_on")?"Вентилятор включён":"Вентилятор выключен")+"  •  "+(st.optInt("u_damp_pos")==0?"Приток":st.optInt("u_damp_pos")==1?"Смешанный":"Рециркуляция"));
  if(humidState!=null&&st!=null)humidState.setText("Текущее увлажнение: "+(st.has("u_hum_stg")?(st.optInt("u_hum_stg")==0?"выключено":"ступень "+st.optInt("u_hum_stg")):"нет данных"));
  if(nightState!=null&&st!=null)nightState.setText("Ночной режим: "+(st.has("u_night")?(st.optBoolean("u_night")?"включён":"выключен"):"нет данных"));
  if(st!=null)for(ExtraChoice choice:extraChoices)setActive(choice.button,ExtraControls.equal(st.opt(choice.key),choice.value));
 }
 void show(JSONObject d){
  id=d.optInt("id",-1);reloadAutomation();if((autoCo2||scheduleEnabled||monitoring)&&CloudApi.prefs(this).getInt("automation_device_id",-1)!=id)disableAll();
  device=d;settings=d.optJSONObject("settings");humidityHistory.clear();co2History.clear();base();
  label("AIRNANNY  ·  "+d.optString("name","A7"),15);
  readings=new TextView(this);readings.setText(summary(d));status.setText("Облако подключено · автообновление");lastUpdated=label(updateTime(),12);
  LinearLayout top=root;buildTabs();
  root=pages[0];label("Климат дома",23);
  LinearLayout metrics=new LinearLayout(this);root.addView(metrics);co2Card=metric(metrics,"CO₂","ppm");humidityCard=metric(metrics,"Влажность","воздуха");
  LinearLayout metrics2=new LinearLayout(this);root.addView(metrics2);fanCard=metric(metrics2,"Вентилятор","скорость");heatCard=metric(metrics2,"Нагрев","уставка");
  deviceCard=label("",13);deviceCard.setTextColor(accentColor);
  pair("Включить",()->send("u_pwr_on",true),"Выключить",()->send("u_pwr_on",false));
  heat=settings==null?100:Math.max(100,Math.min(300,settings.optInt("u_temp_room",100)));
  label("Температура приточного воздуха",18);Dial dial=new Dial();heatDial=dial;root.addView(dial,new LinearLayout.LayoutParams(-1,dp(154)));
  pair("−",()->{heat=Math.max(100,heat-5);dial.invalidate();send("u_temp_room",heat);},"+",()->{heat=Math.min(300,heat+5);dial.invalidate();send("u_temp_room",heat);});
  btn("Отключить нагрев",()->send("u_temp_room",-1000));label("Скорость вентилятора",18);
  SeekBar bar=new SeekBar(this);fanBar=bar;bar.setMax(6);bar.setProgress(settings==null?0:Math.max(0,Math.min(6,settings.optInt("u_fan_speed"))));root.addView(bar);
  TextView speed=label("Скорость  "+(bar.getProgress()+1)+"/7",14);speed.setTextColor(accentColor);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){speed.setText("Скорость  "+(n+1)+"/7");}public void onStartTrackingTouch(SeekBar b){draggingFan=true;}public void onStopTrackingTouch(SeekBar b){draggingFan=false;send("u_fan_speed",b.getProgress());}});
  btn("Мои устройства",()->work(()->devices()));
  root=pages[1];label("Режим вентиляции",22);modeRow();
  label("Дополнительные функции AIRNANNY",18);extraPanel=column();root.addView(extraPanel);renderExtras();
  root=pages[2];label("Умная вентиляция",22);
  Button automatic=btn(autoCo2?"Автовентиляция по CO₂ · включена":"Автовентиляция по CO₂ · выключена",this::toggleAuto);
  automaticLabel[0]=automatic;if(autoCo2)setActive(automatic,true);
  label("Скорость по CO₂: <800 → 1/7, 800–999 → 2/7, 1000–1199 → 4/7, ≥1200 → 6/7.",13);
  label("Мониторинг",18);monitorLabel=btn(monitoring?"Мониторинг и предупреждения · включены":"Включить мониторинг и предупреждения",this::toggleMonitoring);setActive(monitorLabel,monitoring);
  thresholdLabel=btn("Предупреждать при CO₂ ≥ "+alertThreshold+" ppm",this::thresholdControls);
  scheduleControls();label("Автоматика CO₂ и расписание взаимоисключающие. Для фона требуется уведомление. Остановка через уведомление или ручную настройку.",12);
  root=pages[3];label("История микроклимата",22);pair("24 часа",()->{historyRange=ClimateHistory.DAY;refreshHistory();},"7 дней",()->{historyRange=7*ClimateHistory.DAY;refreshHistory();});historySummary=label("",12);
  chart("Влажность · %",humidityHistory,"%",0,100,Color.rgb(86,205,184));chart("CO₂ · ppm",co2History,"ppm",400,2500,accentColor);
  root=top;highlight(d);addSample(d);if(autoCo2||scheduleEnabled||monitoring)syncBackground();
 }

 static class ExtraChoice{final String key;final Object value;final Button button;ExtraChoice(String k,Object v,Button b){key=k;value=v;button=b;}}
 Button extraButton(String text,Runnable action){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextColor(Color.WHITE);b.setBackground(panel(cardColor,dp(14)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));extraPanel.addView(b,lp);b.setOnClickListener(v->action.run());return b;}
 TextView extraText(String text){TextView v=new TextView(this);v.setText(text);v.setTextSize(13);v.setTextColor(Color.rgb(180,198,215));v.setPadding(0,dp(6),0,dp(6));extraPanel.addView(v);return v;}

 void renderExtras(){
  if(extraPanel==null)return;extraPanel.removeAllViews();extraChoices.clear();humidState=null;nightState=null;
  renderFeature("humid","Увлажнитель");renderFeature("night","Фирменный ночной режим");
  extraButton(extrasAdvanced?"Скрыть расширенные настройки":"Расширенные настройки",()->{extrasAdvanced=!extrasAdvanced;renderExtras();});
  if(extrasAdvanced)extraButton("Показать параметры устройства (только чтение)",this::extraDiagnostic);
  if(device!=null)updateDashboard(device);
 }
 void renderFeature(String kind,String title){
  TextView state=extraText(title);if(kind.equals("humid"))humidState=state;else nightState=state;
  JSONObject mapping=ExtraControls.map(this,id,kind);JSONArray values=mapping.optJSONArray("values");String key=mapping.optString("key","");
  if(values!=null&&values.length()>=2&&ExtraControls.matches(kind,key)){
   for(int i=0;i<values.length();i++){Object value=values.opt(i);Button b=extraButton(i==0?(kind.equals("humid")?"Увлажнение · выкл.":"Ночной режим · выкл."):kind.equals("night")?"Ночной режим · вкл.":"Увлажнение · уровень "+i,()->sendExtra(kind,key,value));extraChoices.add(new ExtraChoice(key,value,b));}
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
