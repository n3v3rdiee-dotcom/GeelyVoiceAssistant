package test.phone;
public class Request extends android.content.BroadcastReceiver {
 public void onReceive(android.content.Context c,android.content.Intent i){
  android.util.Log.i("GvaTestPhone","CarPlay screen "+i.getIntExtra("ui",-1)); }
}
