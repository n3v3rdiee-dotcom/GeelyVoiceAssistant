package com.geely.voiceassistant;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.annotation.SuppressLint;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.ui.Graphite;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;
import com.geely.voiceassistant.widget.VoiceWidgetVisibility;

/** Short listening mark. The widget starts a session; this screen never opens the microphone. */
public final class ListeningActivity extends Activity {
    private final BroadcastReceiver stopReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!AssistantService.sessionLive()) {
                closeIsland();
            }
        }
    };
    private final Runnable checkWidget = () -> {
        if (!isFinishing() && !isDestroyed() && VoiceWidgetProvider.suppressListeningCloud(this)) closeIsland();
    };
    private boolean receiverRegistered;
    private android.animation.ObjectAnimator pulse;
    private View level;
    private long nextLevel;
    private final Runnable watchSession = new Runnable() {
        @Override
        public void run() {
            if (isFinishing()) {
                return;
            }
            if (!AssistantService.sessionLive()) {
                closeIsland();
                return;
            }
            View decor = getWindow().getDecorView();
            float alpha = CommandPopup.visible() ? 0f : 1f;
            if (decor.getAlpha() != alpha) decor.setAlpha(alpha);
            if (level != null && android.os.SystemClock.elapsedRealtime() >= nextLevel) {
                nextLevel = android.os.SystemClock.elapsedRealtime() + 100;
                int rms = com.geely.voiceassistant.voice.VoiceChain.currentRms();
                float scale = 0.35f + Math.min(1.6f, (float) Math.sqrt(rms / 1000f));
                if (level.getScaleY() != scale) level.setScaleY(scale);
            }
            getWindow().getDecorView().postDelayed(this, 40);
        }
    };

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
        if (savedInstanceState == null && requestsListen(intent)) {
            startListen();
        }
        if (VoiceWidgetProvider.suppressListeningCloud(this)
                || (!requestsListen(intent) && !AssistantService.sessionLive())) {
            closeIsland();
            return;
        }
        VoiceWidgetVisibility.watchOverlay(checkWidget);
        prepareWindow();
        setContentView(island());
        registerStop();
        closeIfIdle();
        getWindow().getDecorView().post(watchSession);
    }

    @Override
    protected void onResume() {
        super.onResume();
        closeIfIdle();
    }

    @Override
    protected void onDestroy() {
        VoiceWidgetVisibility.stopWatching(checkWidget);
        if (pulse != null) pulse.cancel();
        getWindow().getDecorView().removeCallbacks(watchSession);
        if (receiverRegistered) {
            unregisterReceiver(stopReceiver);
            receiverRegistered = false;
        }
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (requestsListen(intent)) {
            startListen();
        }
        closeIfIdle();
    }

    static boolean requestsListen(Intent intent) {
        String action = intent == null ? null : intent.getAction();
        return Actions.LISTEN.equals(action) || Intent.ACTION_VOICE_COMMAND.equals(action);
    }

    private void prepareWindow() {
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        window.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT);
        int position = new SettingsStore(this).raw().getInt("cloud_position", 0);
        window.setGravity(position == 0 ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL
                | (position == 1 ? Gravity.TOP : Gravity.BOTTOM));
        if (position != 0) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.y = Graphite.dp(this, position == 1 ? 56 : 144);
            window.setAttributes(params);
        }
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setWindowAnimations(0);
        View decor = window.getDecorView();
        decor.setBackgroundColor(Color.TRANSPARENT);
        decor.setPadding(0, 0, 0, 0);
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
        }
    }

    private View island() {
        SettingsStore settings = new SettingsStore(this);
        int scale = settings.islandScalePercent();
        LinearLayout root = new LinearLayout(this);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.TRANSPARENT);
        root.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        android.content.SharedPreferences prefs = settings.raw();
        pill.setBackground(CommandPopup.background(this, settings, scale));
        int padH = scaledDp(14, scale);
        int padV = scaledDp(10, scale);
        pill.setPadding(padH, padV, padH, padV);

        View dot = new View(this);
        GradientDrawable mark = new GradientDrawable();
        mark.setShape(GradientDrawable.OVAL);
        mark.setColor(0xFF3DDC84);
        dot.setBackground(mark);
        int size = scaledDp(12, scale);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(size, size);
        dotParams.setMarginEnd(scaledDp(8, scale));
        if (prefs.getBoolean("cloud_level", false) && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            level = dot;
            dotParams.width = scaledDp(6, scale);
            pill.addView(dot, dotParams);
        } else if (prefs.getBoolean("cloud_animate", false) && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            android.widget.ImageView mic = new android.widget.ImageView(this);
            mic.setImageResource(R.drawable.voice_widget_mic);
            mic.setColorFilter(0xFF69F0AE);
            dotParams.width = scaledDp(20, scale);
            dotParams.height = dotParams.width;
            pill.addView(mic, dotParams);
            pulse = android.animation.ObjectAnimator.ofFloat(mic, View.ALPHA, 1f, 0.35f);
            pulse.setDuration(600);
            pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            pulse.start();
        } else {
            pill.addView(dot, dotParams);
        }
        pill.addView(Graphite.text(this, getString(R.string.listening), 16f * scale / 100f, Graphite.TEXT, true));
        root.addView(pill);
        return root;
    }

    private int scaledDp(int value, int scalePercent) {
        return Math.max(1, Math.round(Graphite.dp(this, value) * scalePercent / 100f));
    }

    private void startListen() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (ExternalListen.INSTANCE.accept(android.os.SystemClock.elapsedRealtime())) {
            AssistantService.startIfAllowed(this, AssistantService.ACTION_LISTEN);
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerStop() {
        IntentFilter filter = new IntentFilter(Actions.SESSION_STOP);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stopReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stopReceiver, filter);
        }
        receiverRegistered = true;
    }

    private void closeIsland() {
        if (isFinishing()) {
            return;
        }
        finish();
        overridePendingTransition(0, 0);
    }

    private void closeIfIdle() {
        getWindow().getDecorView().post(() -> {
            if (!isFinishing() && !AssistantService.sessionLive()) {
                closeIsland();
            }
        });
    }
}
