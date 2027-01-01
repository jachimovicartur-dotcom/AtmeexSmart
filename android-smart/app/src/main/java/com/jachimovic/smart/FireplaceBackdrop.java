package com.jachimovic.smart;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;

/** Local looping wallpaper. Only plays while the selected theme is visible and animation is enabled. */
final class FireplaceBackdrop extends TextureView implements TextureView.SurfaceTextureListener {
 private final AudioManager audio;
 private final AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
 private AudioFocusRequest focus;
 private MediaPlayer player;
 private Surface surface;
 private boolean wanted,prepared,hasFocus,focusRequested,disposed;
 private int volume=65,videoW=360,videoH=726;
 FireplaceBackdrop(Context context){
  super(context);audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
  setOpaque(false);setAlpha(0f);setClickable(false);setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  setSurfaceTextureListener(this);
 }
 void setPlayback(boolean active,int level){
  if(disposed)return;
  wanted=active;int prior=volume;volume=Math.max(0,Math.min(100,level));
  if(!wanted){stopPlayer();return;}
  if(player==null&&isAvailable())preparePlayer();
  else if(prepared){if(volume==0)abandonFocus();else if(prior==0)requestAmbientAudioFocus();applyVolume();}
 }
 private void preparePlayer(){
  if(disposed||!wanted||player!=null||!isAvailable())return;
  try(AssetFileDescriptor afd=getResources().openRawResourceFd(R.raw.fireplace_live)){
   surface=new Surface(getSurfaceTexture());
   MediaPlayer p=new MediaPlayer();player=p;prepared=false;
   p.setAudioAttributes(attributes);p.setSurface(surface);p.setDataSource(afd.getFileDescriptor(),afd.getStartOffset(),afd.getLength());p.setLooping(true);p.setVolume(0,0);
   p.setOnVideoSizeChangedListener((mp,w,h)->{if(mp==player&&w>0&&h>0){videoW=w;videoH=h;crop();}});
   p.setOnInfoListener((mp,what,extra)->{if(mp==player&&wanted&&what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)setAlpha(1f);return false;});
   p.setOnPreparedListener(mp->{if(mp!=player||!wanted||disposed)return;prepared=true;crop();requestAmbientAudioFocus();applyVolume();try{mp.start();}catch(IllegalStateException e){stopPlayer();}});
   p.setOnErrorListener((mp,what,extra)->{if(mp==player)stopPlayer();return true;});
   p.prepareAsync();
  }catch(Exception e){stopPlayer();}
 }
 private void crop(){
  int w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
  float ratio=(videoW/(float)videoH)/(w/(float)h);
  Matrix transform=new Matrix();transform.setScale(Math.max(1f,ratio),Math.max(1f,1f/ratio),w/2f,h/2f);setTransform(transform);
 }
 private void requestAmbientAudioFocus(){
  if(volume==0||audio==null||focusRequested||!wanted)return;
  focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).setOnAudioFocusChangeListener(change->{
   if(disposed||!wanted||!focusRequested)return;
   if(change==AudioManager.AUDIOFOCUS_GAIN){hasFocus=true;applyVolume();}
   else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){hasFocus=false;applyVolume();}
   else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){hasFocus=false;applyVolume();}
   else if(change==AudioManager.AUDIOFOCUS_LOSS){hasFocus=false;applyVolume();abandonFocus();}
  }).build();
  focusRequested=true;
  try{hasFocus=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;}catch(Exception e){hasFocus=false;}
 }
 private void applyVolume(){if(player!=null&&prepared)try{float v=hasFocus&&wanted?volume/100f:0f;player.setVolume(v,v);}catch(IllegalStateException ignored){}}
 private void abandonFocus(){hasFocus=false;if(audio!=null&&focus!=null)try{audio.abandonAudioFocusRequest(focus);}catch(Exception ignored){}focus=null;focusRequested=false;}
 private void stopPlayer(){
  prepared=false;setAlpha(0f);abandonFocus();
  MediaPlayer old=player;player=null;if(old!=null)try{old.release();}catch(Exception ignored){}
  if(surface!=null){surface.release();surface=null;}
 }
 void dispose(){disposed=true;wanted=false;stopPlayer();setSurfaceTextureListener(null);}
 @Override public void onSurfaceTextureAvailable(SurfaceTexture texture,int width,int height){crop();if(wanted)preparePlayer();}
 @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture,int width,int height){crop();}
 @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture){stopPlayer();return true;}
 @Override public void onSurfaceTextureUpdated(SurfaceTexture texture){if(wanted&&prepared&&getAlpha()==0f)setAlpha(1f);}
}
