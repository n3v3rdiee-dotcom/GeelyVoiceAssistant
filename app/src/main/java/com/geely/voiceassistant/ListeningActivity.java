package com.geely.voiceassistant;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.geely.voiceassistant.ui.Graphite;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;

/** Short listening mark. The widget starts a session; this screen never opens the microphone. */
public final class ListeningActivity extends Activity {
    private final BroadcastReceiver stopReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            finish();
        }
    };
    private boolean receiverRegistered;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent intent = getIntent();
        if (intent != null && Intent.ACTION_CREATE_SHORTCUT.equals(intent.getAction())) {
            Intent shortcut = new Intent(this, ListeningActivity.class);
            shortcut.setAction(Actions.LISTEN);
            Intent result = new Intent();
            result.putExtra(Intent.EXTRA_SHORTCUT_INTENT, shortcut);
            result.putExtra(Intent.EXTRA_SHORTCUT_NAME, getString(R.string.listen_shortcut));
            setResult(RESULT_OK, result);
            finish();
            return;
        }
        startListen();
        if (VoiceWidgetProvider.isOnHome(this)) {
            finish();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0x00000000);
        TextView pill = Graphite.text(this, getString(R.string.listening), 16, Graphite.TEXT, true);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFF262626);
        pill.setBackground(background);
        int pad = Graphite.dp(this, 12);
        pill.setPadding(pad, pad, pad, pad);
        root.addView(pill);
        setContentView(root);
        registerStop();
        closeIfIdle();
    }

    @Override
    protected void onResume() {
        super.onResume();
        closeIfIdle();
    }

    @Override
    protected void onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(stopReceiver);
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        startListen();
        closeIfIdle();
    }

    private void startListen() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Intent service = new Intent(this, AssistantService.class);
        service.setAction(AssistantService.ACTION_LISTEN);
        try {
            startForegroundService(service);
        } catch (RuntimeException ignored) {
        }
    }

    private void registerStop() {
        IntentFilter filter = new IntentFilter(Actions.SESSION_STOP);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stopReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stopReceiver, filter);
        }
        receiverRegistered = true;
    }

    private void closeIfIdle() {
        getWindow().getDecorView().postDelayed(() -> {
            if (!isFinishing() && !AssistantService.sessionLive()) {
                finish();
            }
        }, 250);
    }
}
