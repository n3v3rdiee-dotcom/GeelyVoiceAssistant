package com.geely.voiceassistant.car;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import java.util.concurrent.*;

/** Minimal OneOS media client. Never switches the active audio source. */
final class OneOsRadio implements ServiceConnection {
    private static final String SERVICE = "com.geely.service.oneosapi";
    private static final String API = "com.geely.lib.oneosapi.";
    private static final String CENTER = API + "mediacenter.IMediaCenter";
    private static final String RADIO = API + "mediacenter.IRadioManager";
    private static final int GET_SERVICE = 2, MEDIA_SERVICE = 3;
    private static final int GET_SOURCE = 1, FM = 3, GET_RADIO = 6;
    private static final int PLAY = 18, PAUSE = 19, STATUS = 21, PLAYING = 0x1001;
    private volatile IBinder manager;
    private boolean bound;
    private Context owner;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable retry = () -> {
        if (owner != null && !bound) start(owner);
    };

    void start(Context context) {
        if (bound) return;
        owner = context.getApplicationContext();
        main.removeCallbacks(retry);
        try {
            Intent intent = new Intent().setClassName(SERVICE, SERVICE + ".OneOSApiService");
            bound = context.bindService(intent, this, Context.BIND_AUTO_CREATE);
        } catch (RuntimeException unavailable) {
            Log.w("GvaRadio", "OneOS media service unavailable");
        }
    }

    void stop(Context context) {
        owner = null;
        main.removeCallbacks(retry);
        unbind(context);
    }

    private void unbind(Context context) {
        manager = null;
        if (!bound) return;
        bound = false;
        try {
            context.unbindService(this);
        } catch (IllegalArgumentException | SecurityException failure) {
            Log.w("GvaRadio", "OneOS unbind failed", failure);
        }
    }

    @Override public void onBindingDied(ComponentName name) {
        if (owner == null) return;
        unbind(owner);
        main.removeCallbacks(retry);
        main.postDelayed(retry, 1500);
    }

    @Override public void onNullBinding(ComponentName name) {
        if (owner != null) unbind(owner);
    }

    @Override public void onServiceConnected(ComponentName name, IBinder service) {
        if (bound) manager = service;
    }

    @Override public void onServiceDisconnected(ComponentName name) {
        manager = null;
    }

    private interface Decode<T> { T read(Parcel reply); }

    private static <T> T call(IBinder target, String api, int code, Decode<T> decode) throws RemoteException {
        if (target == null || !api.equals(target.getInterfaceDescriptor())) throw new RemoteException();
        Parcel input = Parcel.obtain();
        Parcel output = Parcel.obtain();
        try {
            input.writeInterfaceToken(api);
            if (api.equals(API + "IServiceManager")) input.writeInt(MEDIA_SERVICE);
            if (!target.transact(code, input, output, 0)) throw new RemoteException();
            output.readException();
            if (output.dataAvail() < 4) throw new RemoteException();
            return decode.read(output);
        } finally {
            output.recycle();
            input.recycle();
        }
    }

    // A stalled vendor Binder must not stall recognition or accumulate queued probes.
    private static final ExecutorService probe = new ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS,
            new SynchronousQueue<>(), r -> new Thread(r, "gva-radio-source"));

    boolean fmActive() {
        return currentSource() == FM;
    }

    int currentSource() {
        if (manager == null) return -1;
        try {
            return probe.submit(this::sourceId).get(25, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException | ExecutionException | RejectedExecutionException unavailable) {
            // A missing observation is not proof of a source switch.
        }
        return -1;
    }

    private int sourceId() {
        IBinder service = manager;
        if (service == null) return -1;
        try {
            IBinder center = call(service, API + "IServiceManager", GET_SERVICE, Parcel::readStrongBinder);
            return call(center, CENTER, GET_SOURCE, Parcel::readInt);
        } catch (RemoteException | RuntimeException error) {
            return -2;
        }
    }

    String source() {
        int source = sourceId();
        return switch (source) {
            case -1 -> "нет подключения";
            case -2 -> "нет ответа";
            case 1 -> "USB";
            case 2 -> "Bluetooth";
            case FM -> "Радио";
            case 4 -> "Онлайн";
            case 7 -> "CarPlay / Android Auto";
            default -> "источник " + source;
        };
    }

    CarAdapter.RadioResult control(boolean play) {
        IBinder service = manager;
        if (service == null) return CarAdapter.RadioResult.UNAVAILABLE;
        try {
            IBinder center = call(service, API + "IServiceManager", GET_SERVICE, Parcel::readStrongBinder);
            if (call(center, CENTER, GET_SOURCE, Parcel::readInt) != FM) return CarAdapter.RadioResult.UNAVAILABLE;
            IBinder tuner = call(center, CENTER, GET_RADIO, Parcel::readStrongBinder);
            int state = call(tuner, RADIO, STATUS, Parcel::readInt);
            boolean playing = state == PLAYING;
            if (playing == play) return CarAdapter.RadioResult.UNCHANGED;
            return call(tuner, RADIO, play ? PLAY : PAUSE, Parcel::readInt) == 1
                    ? CarAdapter.RadioResult.CHANGED : CarAdapter.RadioResult.REJECTED;
        } catch (RemoteException | RuntimeException failure) {
            Log.w("GvaRadio", "OneOS radio command unavailable");
            return CarAdapter.RadioResult.UNAVAILABLE;
        }
    }
}
