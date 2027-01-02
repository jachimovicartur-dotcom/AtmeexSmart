package com.jachimovic.books;
import android.app.*;import android.content.*;import android.media.*;import android.media.session.*;import android.net.Uri;import android.os.*;import android.speech.tts.*;import java.util.*;
public class PlayerService extends Service{
 static PlayerService instance;
 static final String CHANNEL="books_playback",PLAY="play",TOGGLE="toggle",SEEK="seek",SKIP="skip",RATE="rate",TIMER="timer",STOP="stop",LANG="lang";
 static final int NOTIFY=45;
 BookStore.Book book;MediaPlayer player;TextToSpeech tts;boolean ttsReady=false,playing=false,loading=false,wantPlay=false,focusHeld=false;int index=0,generation=0;List<String> parts=Collections.emptyList();String error="";float rate=1f;String language="ru";long sleepUntil=0;MediaSession session;AudioManager am;AudioFocusRequest focus;PowerManager.WakeLock wake;Handler h=new Handler(Looper.getMainLooper());
 final Runnable tick=new Runnable(){public void run(){if(book!=null){if(sleepUntil>0&&SystemClock.elapsedRealtime()>=sleepUntil){sleepUntil=0;pause();}persist();if(session!=null)sessionState();}h.postDelayed(this,1000);}};
 final BroadcastReceiver noisy=new BroadcastReceiver(){public void onReceive(Context c,Intent i){pause();}};
 public void onCreate(){super.onCreate();instance=this;rate=BookStore.p(this).getFloat("rate",1f);language=BookStore.p(this).getString("lang","ru");
  NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Воспроизведение книг",NotificationManager.IMPORTANCE_LOW));
  am=getSystemService(AudioManager.class);AudioAttributes attr=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
  focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attr).setOnAudioFocusChangeListener(v->{if(v==AudioManager.AUDIOFOCUS_LOSS||v==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT||v==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)pause();},h).build();
  wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"JachimovicBooks:read");wake.setReferenceCounted(false);
  session=new MediaSession(this,"JachimovicBooks");session.setCallback(new MediaSession.Callback(){public void onPlay(){resume();}public void onPause(){pause();}public void onStop(){stopAll();}public void onSeekTo(long p){seek((int)p);}public void onFastForward(){skip(1);}public void onRewind(){skip(-1);}});session.setActive(true);
  if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));h.post(tick);
 }
 @Override public int onStartCommand(Intent i,int flags,int startId){
  if(i==null){stopSelf();return START_NOT_STICKY;}String a=i.getAction();
  if(STOP.equals(a)){stopAll();return START_NOT_STICKY;}
  startForeground(NOTIFY,notification());
  try{
   if(PLAY.equals(a)){String id=i.getStringExtra("id");if(book!=null&&book.id.equals(id)){if(!playing&&!loading)resume();}else open(id);}
   else if(TOGGLE.equals(a)){if(playing||loading)pause();else resume();}
   else if(SEEK.equals(a))seek(i.getIntExtra("value",0));
   else if(SKIP.equals(a))skip(i.getIntExtra("value",1));
   else if(RATE.equals(a)){rate=i.getFloatExtra("rate",1);BookStore.p(this).edit().putFloat("rate",rate).apply();if(player!=null&&playing)applyRate();if(tts!=null)tts.setSpeechRate(rate);if(book!=null&&book.kind.equals("text")&&playing)speakCurrent();}
   else if(TIMER.equals(a)){int m=i.getIntExtra("value",0);sleepUntil=m>0?SystemClock.elapsedRealtime()+m*60000L:0;}
   else if(LANG.equals(a)){language=i.getStringExtra("lang");BookStore.p(this).edit().putString("lang",language).apply();if(book!=null&&book.kind.equals("text")&&ttsReady){if(!voice()){pause();}else if(playing)speakCurrent();}}
  }catch(Exception e){fail("Не удалось воспроизвести книгу");}
  if(book==null){stopSelf();return START_NOT_STICKY;}refresh();return START_NOT_STICKY;
 }
 void open(String id)throws Exception{
  BookStore.Book next=BookStore.get(this,id);if(next==null||next.kind.equals("link")){fail("Книга недоступна в локальном плеере");return;}pause();releasePlayer();if(tts!=null)tts.stop();generation++;playing=false;loading=false;wantPlay=false;error="";book=next;index=BookStore.pos(this,id);parts=Collections.emptyList();BookStore.p(this).edit().putString("last",id).apply();
  if(book.kind.equals("audio")){prepareAudio();}else{loading=true;wantPlay=true;final String expected=id;new Thread(()->{try{List<String> loaded=BookStore.chunks(this,next);h.post(()->{if(book==null||!book.id.equals(expected)||!loading)return;parts=loaded;index=Math.min(index,Math.max(0,parts.size()-1));loading=false;if(wantPlay)initTts();else refresh();});}catch(Exception e){h.post(()->{if(book!=null&&book.id.equals(expected))fail(e.getMessage()==null?"Не удалось открыть текст":e.getMessage());});}}).start();}
 }
 void prepareAudio()throws Exception{
  loading=true;wantPlay=true;MediaPlayer p=new MediaPlayer();player=p;p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());p.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);p.setDataSource(this,Uri.parse(book.source));
  p.setOnPreparedListener(v->{if(player!=v)return;loading=false;index=Math.min(index,Math.max(0,v.getDuration()-1));v.seekTo(index);if(wantPlay)resume();else refresh();});p.setOnCompletionListener(v->{if(player!=v)return;index=0;v.seekTo(0);pause();persist();});p.setOnErrorListener((v,w,e)->{if(player==v){releasePlayer();fail("Не удалось открыть аудиофайл");}return true;});p.prepareAsync();
 }
 void initTts(){if(ttsReady){resume();return;}if(tts!=null){loading=true;wantPlay=true;return;}loading=true;wantPlay=true;
  tts=new TextToSpeech(this,status->h.post(()->{if(tts==null)return;loading=false;if(status!=TextToSpeech.SUCCESS){tts.shutdown();tts=null;fail("Установи голосовой движок Android");return;}ttsReady=true;
  tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
  tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){}public void onDone(String id){h.post(()->{if(playing&&book!=null&&book.kind.equals("text")&&id.equals("g"+generation)){index++;if(index>=parts.size()){index=0;pause();}else speakCurrent();persist();refresh();}});}public void onError(String id){h.post(()->{if(id.equals("g"+generation))fail("Ошибка озвучки. Проверь установленный голос.");});}});
  if(wantPlay&&book!=null&&book.kind.equals("text"))resume();else refresh();}));refresh();
 }
 boolean voice(){if(tts==null)return false;Locale l=Locale.forLanguageTag(language);int r=tts.setLanguage(l);if(r==TextToSpeech.LANG_MISSING_DATA||r==TextToSpeech.LANG_NOT_SUPPORTED){error="Голос не установлен. Скачай язык в настройках синтеза речи Android.";return false;}try{Voice best=null;for(Voice v:tts.getVoices())if(v.getLocale().getLanguage().equals(l.getLanguage())&&!v.isNetworkConnectionRequired()&&(best==null||v.getQuality()>best.getQuality()))best=v;if(best!=null)tts.setVoice(best);}catch(Exception ignored){}tts.setSpeechRate(rate);return true;}
 void resume(){if(book==null)return;wantPlay=true;if(loading)return;error="";if(book.kind.equals("audio")&&player==null){try{prepareAudio();}catch(Exception e){fail("Не удалось открыть аудио");}return;}if(book.kind.equals("text")){if(parts.isEmpty()){try{parts=BookStore.chunks(this,book);}catch(Exception e){fail("Текст недоступен");return;}}if(!ttsReady){initTts();return;}if(!voice()){fail(error);return;}}
  if(!focusHeld){focusHeld=am.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;if(!focusHeld){fail("Другое приложение использует звук");return;}}
  playing=true;if(book.kind.equals("audio")){try{player.start();applyRate();}catch(Exception e){fail("Ошибка воспроизведения аудио");}}else{if(!wake.isHeld())wake.acquire(12*60*60*1000L);speakCurrent();}refresh();
 }
 void applyRate(){try{player.setPlaybackParams(new PlaybackParams().setSpeed(rate).setPitch(1));}catch(Exception ignored){}}
 void speakCurrent(){if(!playing||tts==null||parts.isEmpty())return;generation++;index=Math.max(0,Math.min(index,parts.size()-1));tts.setSpeechRate(rate);if(tts.speak(parts.get(index),TextToSpeech.QUEUE_FLUSH,null,"g"+generation)==TextToSpeech.ERROR)fail("Не удалось запустить озвучку");persist();}
 void pause(){wantPlay=false;playing=false;generation++;if(player!=null&&!loading){try{if(player.isPlaying())player.pause();index=player.getCurrentPosition();}catch(Exception ignored){}}if(tts!=null)tts.stop();if(wake!=null&&wake.isHeld())wake.release();if(focusHeld){am.abandonAudioFocusRequest(focus);focusHeld=false;}persist();refresh();}
 void seek(int value){if(book==null)return;if(book.kind.equals("audio")){index=Math.max(0,Math.min(value,Math.max(0,length()-1)));if(player!=null&&!loading)try{player.seekTo(index);}catch(Exception ignored){}}else{index=Math.max(0,Math.min(value,Math.max(0,length()-1)));if(playing)speakCurrent();}persist();refresh();}
 void skip(int dir){if(book!=null)seek(position()+dir*(book.kind.equals("audio")?30000:1));}
 int position(){if(book==null)return 0;if(book.kind.equals("audio")&&player!=null&&!loading)try{return player.getCurrentPosition();}catch(Exception ignored){}return index;}
 int length(){if(book==null)return 0;if(book.kind.equals("audio")&&player!=null&&!loading)try{return player.getDuration();}catch(Exception ignored){}return book.kind.equals("text")&&!parts.isEmpty()?parts.size():BookStore.len(this,book);}
 String passage(){return book!=null&&book.kind.equals("text")&&!parts.isEmpty()?parts.get(Math.max(0,Math.min(index,parts.size()-1))):"";}
 void persist(){if(book!=null)BookStore.position(this,book.id,position(),length());}
 void fail(String msg){pause();error=msg;loading=false;refresh();}
 void releasePlayer(){if(player!=null){try{player.release();}catch(Exception ignored){}player=null;}}
 void stopAll(){pause();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
 void refresh(){if(session==null)return;sessionState();if(book!=null)getSystemService(NotificationManager.class).notify(NOTIFY,notification());}
 void sessionState(){if(book!=null){session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,book.title).putLong(MediaMetadata.METADATA_KEY_DURATION,book.kind.equals("audio")?length():-1).build());}long actions=PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP|PlaybackState.ACTION_FAST_FORWARD|PlaybackState.ACTION_REWIND;if(book!=null&&book.kind.equals("audio"))actions|=PlaybackState.ACTION_SEEK_TO;session.setPlaybackState(new PlaybackState.Builder().setActions(actions).setState(loading?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,book!=null&&book.kind.equals("audio")?position():-1,playing?rate:0).build());}
 PendingIntent command(String a,int code,int value){return PendingIntent.getService(this,code,new Intent(this,PlayerService.class).setAction(a).putExtra("value",value),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 Notification notification(){Notification.Builder n=new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_book).setContentTitle(book==null?"Jachimovič Books":book.title).setContentText(error.isEmpty()?(loading?"Загрузка":playing?"Воспроизведение":"Пауза"):error).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(playing||loading)
 .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,"Назад",command(SKIP,1,-1)).build()).addAction(new Notification.Action.Builder(playing||loading?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing||loading?"Пауза":"Играть",command(TOGGLE,2,0)).build()).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,"Вперёд",command(SKIP,3,1)).build()).addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Стоп",command(STOP,4,0)).build());
 if(session!=null)n.setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2));return n.build();}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){h.removeCallbacks(tick);persist();releasePlayer();if(tts!=null){tts.stop();tts.shutdown();tts=null;}if(wake!=null&&wake.isHeld())wake.release();if(focusHeld)am.abandonAudioFocusRequest(focus);try{unregisterReceiver(noisy);}catch(Exception ignored){}if(session!=null)session.release();instance=null;super.onDestroy();}
}
