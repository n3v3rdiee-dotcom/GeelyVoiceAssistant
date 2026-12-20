package com.geely.service.oneosapi;
import android.os.*;
public class OneOSApiService extends android.app.Service {
 boolean playing=true;
 class Endpoint extends Binder {
   String name;
   Endpoint(String id){name="com.geely.lib.oneosapi."+id; attachInterface(null,name);}
   public boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
     if(code==INTERFACE_TRANSACTION)return super.onTransact(code,in,out,flags);
     in.enforceInterface(name);
     out.writeNoException();
     if(code==2 && in.readInt()==3)out.writeStrongBinder(center);
     else if(code==1)out.writeInt(3);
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
