package test.phone;
public class Request extends android.content.BroadcastReceiver {
 private static android.media.AudioFocusRequest focus;

 public void onReceive(android.content.Context c,android.content.Intent i){
  if(i.hasExtra("testFocus")){
   android.media.AudioManager audio=c.getSystemService(android.media.AudioManager.class);
   if(focus!=null){audio.abandonAudioFocusRequest(focus);focus=null;}
   if(i.getBooleanExtra("testFocus",false)){
    focus=new android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
     .setOnAudioFocusChangeListener(change -> {}).build();
    audio.requestAudioFocus(focus);
   }
   return;
  }
  android.util.Log.i("GvaTestPhone","CarPlay screen "+i.getIntExtra("ui",-1)); }
}
