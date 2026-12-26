package com.jachimovic.smart;
import android.app.*;import android.os.*;import android.widget.*;import android.graphics.Color;import org.json.*;import java.net.*;import java.io.*;import java.util.concurrent.*;
public class MainActivity extends Activity {
 LinearLayout root; TextView status,lastUpdated,scheduleInfo; EditText phone,code; String token="",number="",refresh=""; boolean busy=false; final java.util.LinkedHashMap<String,Object> pending=new java.util.LinkedHashMap<>(); String commandError=""; Dial heatDial; SeekBar fanBar; boolean draggingFan=false; TextView readings; Handler timer=new Handler(); int id; JSONObject settings,device; ExecutorService worker=Executors.newSingleThreadExecutor();
 final int bgColor=Color.rgb(12,16,24),accentColor=Color.rgb(105,190,255);
 final java.util.ArrayList<Float> humidityHistory=new java.util.ArrayList<>(),co2History=new java.util.ArrayList<>();
 volatile boolean autoCo2=false,scheduleEnabled=false; int daySpeed=2,nightSpeed=1,scheduleStart=22*60,scheduleEnd=7*60;
 static final long AUTO_SWITCH_COOLDOWN_MS=60_000; long lastAutoSwitchAt=0; int pendingAutoSpeed=-1,pendingAutoSamples=0;
 TrendChart humidityChart,co2Chart; Button scheduleLabel;
 JSONObject obj(Object... a)throws Exception{JSONObject j=new JSONObject();for(int i=0;i<a.length;i+=2)j.put((String)a[i],a[i+1]);return j;}
 String req(String method,String path,JSONObject body)throws Exception{HttpURLConnection c=(HttpURLConnection)new URL("https://api.iot.atmeex.com"+path).openConnection();try{c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setRequestMethod(method);c.setRequestProperty("Accept","application/json");if(!token.isEmpty()&&!path.startsWith("/auth/"))c.setRequestProperty("Authorization","Bearer "+token);if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes("UTF-8"));}}int n=c.getResponseCode();if(n==401&&!path.startsWith("/auth/")&&!refresh.isEmpty()){c.disconnect();String old=refresh;refresh="";JSONObject t=new JSONObject(req("POST","/auth/signin",obj("grant_type","refresh_token","refresh_token",old)));token=t.getString("access_token");refresh=t.getString("refresh_token");save();return req(method,path,body);}if(n<200||n>=300)throw new IOException("HTTP "+n);try(InputStream in=c.getInputStream()){return new String(in.readAllBytes(),"UTF-8");}}finally{c.disconnect();}}
 interface Job{void run()throws Exception;}
 void work(Job j){if(busy)return;busy=true;status.setText("Обновление…");worker.execute(()->{try{j.run();}catch(Exception e){runOnUiThread(()->status.setText("Ошибка: "+e.getMessage()));}finally{runOnUiThread(()->{busy=false;drainCommands();});}});}
 JSONObject fetchDevice(int target)throws Exception{JSONArray a=new JSONArray(req("GET","/devices",null));for(int i=0;i<a.length();i++){JSONObject d=a.getJSONObject(i);if(d.optInt("id")==target)return d;}throw new IOException("Устройство не найдено в ответе API");}
 boolean parameterMatches(JSONObject d,String key,Object expected){JSONObject s=d.optJSONObject("settings");if(s==null)return false;Object actual=s.opt(key);if(expected instanceof Boolean)return actual instanceof Boolean&&actual.equals(expected);if(expected instanceof Number)return Double.compare(s.optDouble(key,Double.NaN),((Number)expected).doubleValue())==0;return expected.equals(actual);}
 JSONObject setAndVerify(int target,String key,Object expected)throws Exception{req("PUT","/devices/"+target+"/params",obj(key,expected));JSONObject actual=null;for(int attempt=0;attempt<8;attempt++){actual=fetchDevice(target);if(parameterMatches(actual,key,expected))return actual;if(attempt<7)Thread.sleep(1500);}JSONObject s=actual==null?null:actual.optJSONObject("settings");throw new IOException("API не подтвердил "+key+": ожидалось "+expected+", получено "+(s==null?"нет настроек":String.valueOf(s.opt(key))));}
 String updateTime(){return "Последнее обновление: "+new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.getDefault()).format(new java.util.Date());}
 static int co2FanSpeed(int ppm){if(ppm<800)return 0;if(ppm<1000)return 1;if(ppm<1200)return 3;return 5;}
 void resetPendingAuto(){pendingAutoSpeed=-1;pendingAutoSamples=0;}
 void base(){pending.clear();commandError="";heatDial=null;fanBar=null;draggingFan=false;readings=null;lastUpdated=null;scheduleInfo=null;device=null;humidityChart=null;co2Chart=null;scheduleLabel=null;automaticLabel[0]=null;modeButtons.clear();ScrollView s=new ScrollView(this);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(24),dp(18),dp(30));s.setBackgroundColor(bgColor);root.setBackgroundColor(bgColor);s.addView(root);setContentView(s);TextView brand=label("JACHIMOVIČ  /  SMART 5.2",19);brand.setTextColor(accentColor);status=label("",14);}
 TextView label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(Color.rgb(239,243,250));v.setPadding(0,dp(9),0,dp(9));v.setMaxLines(3);root.addView(v);return v;}
 Button btn(String t,Runnable r){Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(Color.rgb(231,240,251));android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(Color.rgb(31,48,68));bg.setCornerRadius(dp(16));bg.setStroke(dp(1),Color.rgb(49,67,89));b.setBackground(bg);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(6),0,dp(6));root.addView(b,lp);b.setOnClickListener(v->r.run());if(t.equals("Расписание включено")||t.equals("Включить расписание"))scheduleLabel=b;return b;}
 javax.crypto.SecretKey key()throws Exception{java.security.KeyStore ks=java.security.KeyStore.getInstance("AndroidKeyStore");ks.load(null);if(!ks.containsAlias("smart_session")){javax.crypto.KeyGenerator g=javax.crypto.KeyGenerator.getInstance("AES","AndroidKeyStore");g.init(new android.security.keystore.KeyGenParameterSpec.Builder("smart_session",3).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());g.generateKey();}return (javax.crypto.SecretKey)ks.getKey("smart_session",null);}
 void save()throws Exception{javax.crypto.Cipher c=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");c.init(1,key());byte[] enc=c.doFinal(obj("access",token,"refresh",refresh).toString().getBytes("UTF-8"));getPreferences(0).edit().putString("iv",android.util.Base64.encodeToString(c.getIV(),2)).putString("session",android.util.Base64.encodeToString(enc,2)).apply();}
 void restore()throws Exception{String v=getPreferences(0).getString("session","");if(v.isEmpty())return;javax.crypto.Cipher c=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");c.init(2,key(),new javax.crypto.spec.GCMParameterSpec(128,android.util.Base64.decode(getPreferences(0).getString("iv",""),2)));JSONObject j=new JSONObject(new String(c.doFinal(android.util.Base64.decode(v,2)),"UTF-8"));token=j.getString("access");refresh=j.getString("refresh");}
 public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(bgColor);getWindow().setNavigationBarColor(bgColor);android.content.SharedPreferences p=getPreferences(0);autoCo2=p.getBoolean("auto_co2",false);scheduleEnabled=p.getBoolean("schedule_enabled",false);if(autoCo2&&scheduleEnabled){scheduleEnabled=false;p.edit().putBoolean("schedule_enabled",false).apply();}daySpeed=p.getInt("day_speed",2);nightSpeed=p.getInt("night_speed",1);scheduleStart=p.getInt("schedule_start",22*60);scheduleEnd=p.getInt("schedule_end",7*60);lastAutoSwitchAt=p.getLong("auto_last_switch",0);login();try{restore();if(!token.isEmpty())work(()->devices());}catch(Exception e){status.setText("Войдите повторно");}}
 @Override protected void onResume(){super.onResume();timer.postDelayed(tick,15000);}
 @Override protected void onPause(){timer.removeCallbacks(tick);super.onPause();}
 Runnable tick=new Runnable(){public void run(){
  if(readings!=null&&!busy&&!token.isEmpty()){
   int target=id;TextView view=readings;boolean useAuto=autoCo2,useSchedule=scheduleEnabled;
   work(()->{
    JSONObject current=fetchDevice(target),condition=current.optJSONObject("condition"),st=current.optJSONObject("settings");
    if(st==null)throw new IOException("API не вернул настройки вентилятора");
    int actual=st.optInt("u_fan_speed",-1);JSONObject fresh=current;boolean commandVerified=false;
    if(useAuto&&!useSchedule&&condition!=null){
     int ppm=condition.optInt("co2_ppm",-1);
     if(ppm>=0){
      int desired=co2FanSpeed(ppm);
      if(actual==desired)resetPendingAuto();
      else{
       if(pendingAutoSpeed==desired)pendingAutoSamples++;else{pendingAutoSpeed=desired;pendingAutoSamples=1;}
       long now=System.currentTimeMillis();
       if(pendingAutoSamples>=2&&now-lastAutoSwitchAt>=AUTO_SWITCH_COOLDOWN_MS){
        lastAutoSwitchAt=now;getPreferences(0).edit().putLong("auto_last_switch",lastAutoSwitchAt).apply();
        fresh=setAndVerify(target,"u_fan_speed",desired);resetPendingAuto();commandVerified=true;
       }
      }
     }else resetPendingAuto();
    }else if(useSchedule&&!useAuto){
     resetPendingAuto();int desired=scheduleSpeed();
     if(desired>=0&&actual!=desired){fresh=setAndVerify(target,"u_fan_speed",desired);commandVerified=true;}
    }else resetPendingAuto();
    JSONObject result=fresh;final String pollStatus=commandVerified?"Команда скорости подтверждена API":"Облако подключено · данные обновлены";
    runOnUiThread(()->{if(readings==view){device=result;settings=result.optJSONObject("settings");view.setText(summary(result));highlight(result);addSample(result);syncControls();status.setText(commandError.isEmpty()?pollStatus:commandError);if(lastUpdated!=null)lastUpdated.setText(updateTime());}});
   });
  }
  timer.postDelayed(this,15000);
 }};
 int scheduleSpeed(){java.util.Calendar c=java.util.Calendar.getInstance();int now=c.get(java.util.Calendar.HOUR_OF_DAY)*60+c.get(java.util.Calendar.MINUTE);boolean active=scheduleStart>scheduleEnd?(now>=scheduleStart||now<scheduleEnd):(now>=scheduleStart&&now<scheduleEnd);return Math.max(0,(active?nightSpeed:daySpeed)-1);}
 void addSample(JSONObject d){JSONObject c=d.optJSONObject("condition");if(c==null)return;double h=c.optDouble("hum_room",Double.NaN),co=c.optDouble("co2_ppm",Double.NaN);if(!Double.isNaN(h))addHistory(humidityHistory,(float)h);if(!Double.isNaN(co))addHistory(co2History,(float)co);if(humidityChart!=null)humidityChart.invalidate();if(co2Chart!=null)co2Chart.invalidate();}
 void addHistory(java.util.ArrayList<Float> values,float value){values.add(value);if(values.size()>48)values.remove(0);}
 String summary(JSONObject d){JSONObject c=d.optJSONObject("condition"),s=d.optJSONObject("settings");return (c==null?"Нет показаний": "CO₂   "+c.optString("co2_ppm","—")+" ppm     •     Влажность   "+c.optString("hum_room","—")+"%")+(s==null?"":"\nВентилятор: "+(s.optBoolean("u_pwr_on")?"включён":"выключен")+"   •   Скорость "+(s.optInt("u_fan_speed")+1)+"/7\nНагрев: "+(s.optInt("u_temp_room")==-1000?"выключен":(s.optInt("u_temp_room")/10.0)+" °C")+"   •   Режим: "+(s.optInt("u_damp_pos")==0?"приток":s.optInt("u_damp_pos")==1?"смешанный":"рециркуляция"));}
 void login(){base();label("Вход в Atmeex",20);phone=new EditText(this);phone.setHint("+7…");phone.setInputType(3);root.addView(phone);code=new EditText(this);code.setHint("Код из СМС");code.setInputType(2);root.addView(code);btn("Получить код",()->{number=phone.getText().toString().trim();if(!number.matches("\\+?[0-9]{8,15}")){status.setText("Введите номер");return;}work(()->{req("POST","/auth/signup",obj("grant_type","phone_code","phone",number));runOnUiThread(()->status.setText("Введите код из СМС"));});});btn("Войти",()->{String p=phone.getText().toString().trim(),k=code.getText().toString().trim();work(()->{JSONObject j=new JSONObject(req("POST","/auth/signin",obj("grant_type","phone_code","phone",p,"phone_code",k)));token=j.getString("access_token");refresh=j.getString("refresh_token");save();devices();});});}
 void devices()throws Exception{JSONArray a=new JSONArray(req("GET","/devices",null));runOnUiThread(()->{base();label("Мои устройства",20);if(a.length()==0)status.setText("Устройства не найдены");for(int i=0;i<a.length();i++){JSONObject d=a.optJSONObject(i);if(d!=null)btn(d.optString("name","Airnanny"),()->show(d));}btn("Выйти",()->{token="";refresh="";getPreferences(0).edit().clear().apply();login();});});}
 int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 int heat=100; java.util.Map<Integer,Button> modeButtons=new java.util.HashMap<>();
 void highlight(JSONObject d){JSONObject st=d.optJSONObject("settings");if(st==null)return;for(java.util.Map.Entry<Integer,Button> e:modeButtons.entrySet()){android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setCornerRadius(dp(14));bg.setColor(e.getKey()==st.optInt("u_damp_pos",-1)?Color.rgb(0,115,130):Color.rgb(30,58,86));e.getValue().setBackground(bg);}}
 void mode(String name,int n){btn(name,()->send("u_damp_pos",n));modeButtons.put(n,(Button)root.getChildAt(root.getChildCount()-1));}
 class Dial extends android.view.View {
 android.graphics.Paint paint=new android.graphics.Paint(3);
 Dial(){super(MainActivity.this);}
 protected void onDraw(android.graphics.Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(15);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(8));paint.setColor(Color.rgb(38,57,79));c.drawCircle(x,y,r,paint);paint.setColor(Color.rgb(56,189,248));paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);c.drawArc(x-r,y-r,x+r,y+r,-90,(heat-100)*360f/200,false,paint);paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setColor(Color.WHITE);paint.setTextSize(dp(38));c.drawText(String.format(java.util.Locale.US,"%.1f°",heat/10f),x,y+dp(8),paint);paint.setTextSize(dp(12));paint.setColor(Color.rgb(148,163,184));c.drawText("НАГРЕВ • УСТАВКА",x,y+dp(34),paint);}
 boolean update(android.view.MotionEvent e){float x=e.getX()-getWidth()/2f,y=e.getY()-getHeight()/2f;double a=Math.toDegrees(Math.atan2(y,x))+90;if(a<0)a+=360;heat=Math.max(100,Math.min(300,100+(int)Math.round(a*200/360/5)*5));invalidate();return true;}
 public boolean onTouchEvent(android.view.MotionEvent e){if(e.getAction()==android.view.MotionEvent.ACTION_DOWN||e.getAction()==android.view.MotionEvent.ACTION_MOVE){update(e);return true;}if(e.getAction()==android.view.MotionEvent.ACTION_UP){update(e);send("u_temp_room",heat);performClick();return true;}return true;}
 public boolean performClick(){super.performClick();return true;}
 }
 void pair(String a,Runnable ra,String b,Runnable rb){LinearLayout row=new LinearLayout(this);root.addView(row);for(int i=0;i<2;i++){Button v=new Button(this);v.setAllCaps(false);v.setText(i==0?a:b);v.setTextColor(Color.WHITE);android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(Color.rgb(30,58,86));bg.setCornerRadius(dp(14));v.setBackground(bg);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(v,lp);final Runnable action=i==0?ra:rb;v.setOnClickListener(w->action.run());}}
 class TrendChart extends android.view.View {
  final java.util.ArrayList<Float> values;final String unit;final float min,max;final android.graphics.Paint paint=new android.graphics.Paint(3);final int color;
  TrendChart(java.util.ArrayList<Float> v,String u,float lo,float hi,int c){super(MainActivity.this);values=v;unit=u;min=lo;max=hi;color=c;setContentDescription("График "+unit);}
  protected void onDraw(android.graphics.Canvas c){super.onDraw(c);float l=dp(30),r=getWidth()-dp(10),t=dp(10),b=getHeight()-dp(22);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(Color.rgb(49,59,74));for(int i=0;i<4;i++){float y=t+(b-t)*i/3f;c.drawLine(l,y,r,y,paint);}if(values.size()<2)return;paint.setColor(color);paint.setStrokeWidth(dp(2));paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);android.graphics.Path path=new android.graphics.Path();for(int i=0;i<values.size();i++){float x=l+(r-l)*i/(values.size()-1f),y=b-(b-t)*Math.max(0,Math.min(1,(values.get(i)-min)/(max-min)));if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}c.drawPath(path,paint);paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextSize(dp(10));paint.setColor(Color.rgb(154,167,184));c.drawText(String.format(java.util.Locale.US,"%.0f %s",values.get(values.size()-1),unit),l,t+dp(10),paint);}
 }
 void chart(String title,java.util.ArrayList<Float> values,String unit,float min,float max,int color){label(title,16);TrendChart v=new TrendChart(values,unit,min,max,color);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(132));lp.setMargins(0,0,0,dp(10));root.addView(v,lp);if(unit.equals("%"))humidityChart=v;else co2Chart=v;}
 void setActive(Button b,boolean active){android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(active?Color.rgb(31,101,78):Color.rgb(31,48,68));bg.setCornerRadius(dp(16));bg.setStroke(dp(1),active?Color.rgb(58,145,110):Color.rgb(49,67,89));b.setBackground(bg);}
 void persistAutomation(){getPreferences(0).edit().putBoolean("auto_co2",autoCo2).putBoolean("schedule_enabled",scheduleEnabled).putInt("day_speed",daySpeed).putInt("night_speed",nightSpeed).putInt("schedule_start",scheduleStart).putInt("schedule_end",scheduleEnd).apply();if(automaticLabel[0]!=null){automaticLabel[0].setText(autoCo2?"Автовентиляция по CO₂ · включена":"Автовентиляция по CO₂ · выключена");setActive(automaticLabel[0],autoCo2);}if(scheduleLabel!=null){scheduleLabel.setText(scheduleEnabled?"Расписание включено":"Включить расписание");setActive(scheduleLabel,scheduleEnabled);}if(scheduleInfo!=null)scheduleInfo.setText(scheduleDescription());}
 void toggleAuto(){if(busy){status.setText("Дождитесь ответа API перед сменой режима");return;}autoCo2=!autoCo2;if(autoCo2)scheduleEnabled=false;resetPendingAuto();persistAutomation();}
 void toggleSchedule(){if(busy){status.setText("Дождитесь ответа API перед сменой режима");return;}scheduleEnabled=!scheduleEnabled;if(scheduleEnabled)autoCo2=false;resetPendingAuto();persistAutomation();}
 String clock(int value){return String.format(java.util.Locale.getDefault(),"%02d:%02d",value/60,value%60);}
 String scheduleDescription(){return scheduleEnabled?"Ежедневно · тихий период "+clock(scheduleStart)+"–"+clock(scheduleEnd)+" · "+nightSpeed+"/7\nРаботает при открытом приложении.":(autoCo2?"Расписание выключено · управление по CO₂ активно.":"Расписание выключено.");}
 void scheduleControls(){
  label("Расписание вентиляции",18);scheduleInfo=label(scheduleDescription(),13);
  btn(scheduleEnabled?"Расписание включено":"Включить расписание",this::toggleSchedule);
  btn("Начало тихого периода · "+clock(scheduleStart),()->new android.app.TimePickerDialog(this,(v,h,m)->{scheduleStart=h*60+m;persistAutomation();},scheduleStart/60,scheduleStart%60,true).show());
  btn("Конец тихого периода · "+clock(scheduleEnd),()->new android.app.TimePickerDialog(this,(v,h,m)->{scheduleEnd=h*60+m;persistAutomation();},scheduleEnd/60,scheduleEnd%60,true).show());
  label("Скорость днём · "+daySpeed+"/7",13);SeekBar day=new SeekBar(this);day.setMax(6);day.setProgress(daySpeed-1);root.addView(day);
  day.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){daySpeed=n+1;persistAutomation();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  label("Скорость в тихий период · "+nightSpeed+"/7",13);SeekBar night=new SeekBar(this);night.setMax(6);night.setProgress(nightSpeed-1);root.addView(night);
  night.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){nightSpeed=n+1;persistAutomation();}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
 }
 void show(JSONObject d){
  id=d.optInt("id");device=d;settings=d.optJSONObject("settings");humidityHistory.clear();co2History.clear();base();
  label("Управление климатом",25);label("AIRNANNY  ·  "+d.optString("name","A7"),15);
  readings=label(summary(d),16);status.setText("Облако подключено · автообновление");lastUpdated=label(updateTime(),12);
  heat=settings==null?100:Math.max(100,Math.min(300,settings.optInt("u_temp_room",100)));
  label("Нагрев воздуха",18);Dial dial=new Dial();heatDial=dial;root.addView(dial,new LinearLayout.LayoutParams(-1,dp(220)));
  pair("−",()->{heat=Math.max(100,heat-5);dial.invalidate();send("u_temp_room",heat);},"+",()->{heat=Math.min(300,heat+5);dial.invalidate();send("u_temp_room",heat);});
  btn("Отключить нагрев",()->send("u_temp_room",-1000));label("Скорость вентилятора",18);
  SeekBar bar=new SeekBar(this);fanBar=bar;bar.setMax(6);bar.setProgress(settings==null?0:Math.max(0,Math.min(6,settings.optInt("u_fan_speed"))));root.addView(bar);
  TextView speed=label("Скорость  "+(bar.getProgress()+1)+"/7",14);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){speed.setText("Скорость  "+(n+1)+"/7");}public void onStartTrackingTouch(SeekBar b){draggingFan=true;}public void onStopTrackingTouch(SeekBar b){draggingFan=false;send("u_fan_speed",b.getProgress());}});
  label("Режим вентиляции",18);mode("Приток",0);mode("Смешанный",1);mode("Рециркуляция",2);highlight(d);
  pair("Включить",()->send("u_pwr_on",true),"Выключить",()->send("u_pwr_on",false));
  Button automatic=btn(autoCo2?"Автовентиляция по CO₂ · включена":"Автовентиляция по CO₂ · выключена",this::toggleAuto);
  automaticLabel[0]=automatic;if(autoCo2)setActive(automatic,true);
  label("Скорость по CO₂: <800 → 1/7, 800–999 → 2/7, 1000–1199 → 4/7, ≥1200 → 6/7.",13);
  label("Показатели и история",18);chart("Влажность · %",humidityHistory,"%",0,100,Color.rgb(86,205,184));chart("CO₂ · ppm",co2History,"ppm",400,2500,accentColor);
  scheduleControls();label("Автоматика CO₂ и расписание взаимоисключающие.",12);
  label("Увлажнитель и отдельный режим устройства «Ночь» не показаны: команда для них не подтверждена API.",12);
  btn("Мои устройства",()->work(()->devices()));addSample(d);
 }
 Button[] automaticLabel=new Button[1];
 void syncControls(){if(settings==null)return;if(!pending.containsKey("u_temp_room")){int h=settings.optInt("u_temp_room",100);heat=Math.max(100,Math.min(300,h));if(heatDial!=null)heatDial.invalidate();}if(fanBar!=null&&!draggingFan&&!pending.containsKey("u_fan_speed"))fanBar.setProgress(Math.max(0,Math.min(6,settings.optInt("u_fan_speed"))));}
 void send(String key,Object value){pending.put(key,value);commandError="";if(autoCo2||scheduleEnabled){autoCo2=false;scheduleEnabled=false;resetPendingAuto();persistAutomation();}if(busy)status.setText("Команда в очереди");drainCommands();}
 void drainCommands(){if(busy||pending.isEmpty()||readings==null)return;String key=pending.keySet().iterator().next();Object value=pending.remove(key);int target=id;work(()->{try{JSONObject confirmed=setAndVerify(target,key,value);runOnUiThread(()->{if(id==target&&readings!=null){device=confirmed;settings=confirmed.optJSONObject("settings");readings.setText(summary(confirmed));highlight(confirmed);syncControls();commandError="";status.setText("Команда подтверждена API");if(lastUpdated!=null)lastUpdated.setText(updateTime());addSample(confirmed);}});}catch(Exception e){JSONObject fresh=null;try{fresh=fetchDevice(target);}catch(Exception ignored){}final JSONObject actual=fresh;runOnUiThread(()->{if(id==target&&readings!=null){if(actual!=null){device=actual;settings=actual.optJSONObject("settings");readings.setText(summary(actual));highlight(actual);if(lastUpdated!=null)lastUpdated.setText(updateTime());}syncControls();commandError="Команда не подтверждена: "+e.getMessage();status.setText(commandError);}});}});}
}
