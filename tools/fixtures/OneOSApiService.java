package com.geely.service.oneosapi;
import android.os.*;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
public class OneOSApiService extends android.app.Service {
 boolean playing=true;
 volatile int source=3;
 MediaSession session;
 void playback(boolean active){
   session.setPlaybackState(new PlaybackState.Builder()
     .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE)
     .setState(active ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,0,1).build());
 }
 public void onDestroy(){ if(session!=null)session.release(); super.onDestroy(); }
 public int onStartCommand(android.content.Intent i,int flags,int id){
   source=i.getIntExtra("source",3);
   if(session!=null){session.release();session=null;}
   if(i.getBooleanExtra("session",false)){
     session=new MediaSession(this,"Test tuner");
     session.setCallback(new MediaSession.Callback(){
       public void onPlay(){android.util.Log.i("GvaSessionTest","PLAY");playback(true);}
       public void onPause(){android.util.Log.i("GvaSessionTest","PAUSE");playback(false);}
     });
     playback(true);
     session.setActive(true);
   }
   return START_NOT_STICKY;
 }
 class Endpoint extends Binder {
   String name;
   Endpoint(String id){name="com.geely.lib.oneosapi."+id; attachInterface(null,name);}
   public boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
     if(code==INTERFACE_TRANSACTION)return super.onTransact(code,in,out,flags);
     in.enforceInterface(name);
     out.writeNoException();
     if(code==2 && in.readInt()==3)out.writeStrongBinder(center);
     else if(code==1)out.writeInt(source);
     else if(code==6)out.writeStrongBinder(fm);
     else if(code==21)out.writeInt(playing?4097:4098);
     else if(code==18||code==19){playing=code==18;android.util.Log.i("GvaTestRadio",playing?"PLAY":"PAUSE");out.writeInt(1);}
     else return false;
     return true;
   }
 }
 Endpoint center=new Endpoint("mediacenter.IMediaCenter"),fm=new Endpoint("mediacenter.IRadioManager");
 public IBinder onBind(android.content.Intent i){return new Endpoint("IServiceManager");}
}
