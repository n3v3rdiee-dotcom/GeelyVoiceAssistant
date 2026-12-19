package com.geely.voiceassistant.widget;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.geely.voiceassistant.R;

/** Font size for the Atlas voice card. */
public class VoiceWidgetConfigActivity extends Activity {
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        Intent intent = getIntent();
        if (intent != null) {
            widgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }

        int pad = dp(16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, 0);

        final TextView preview = new TextView(this);
        preview.setTextColor(0xFFF5F5F5);
        preview.setPadding(0, 0, 0, pad);
        root.addView(preview);

        final SeekBar seek = new SeekBar(this);
        seek.setMax(VoiceWidgetProvider.MAX_FONT_SP - VoiceWidgetProvider.MIN_FONT_SP);
        int current = VoiceWidgetProvider.fontSp(this);
        seek.setProgress(current - VoiceWidgetProvider.MIN_FONT_SP);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, current);
        preview.setText(getString(R.string.voice_widget_font_preview, current));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int size = VoiceWidgetProvider.MIN_FONT_SP + progress;
                preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
                preview.setText(getString(R.string.voice_widget_font_preview, size));
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        root.addView(seek);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.voice_widget_font_title)
                .setView(root)
                .setPositiveButton(R.string.voice_widget_font_save, (d, which) -> {
                    int size = VoiceWidgetProvider.MIN_FONT_SP + seek.getProgress();
                    VoiceWidgetProvider.prefs(VoiceWidgetConfigActivity.this)
                            .edit()
                            .putInt(VoiceWidgetProvider.KEY_FONT_SP, size)
                            .apply();
                    VoiceWidgetProvider.refresh(VoiceWidgetConfigActivity.this);
                    Intent result = new Intent();
                    result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
                    setResult(RESULT_OK, result);
                    finish();
                })
                .setNegativeButton("Отмена", (d, which) -> finish())
                .create();
        dialog.setOnCancelListener(d -> finish());
        dialog.show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
