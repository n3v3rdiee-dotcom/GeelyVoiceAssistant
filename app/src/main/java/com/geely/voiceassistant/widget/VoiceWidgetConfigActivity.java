package com.geely.voiceassistant.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import com.geely.voiceassistant.R;
import com.geely.voiceassistant.ui.Graphite;

/** Font size for the Atlas voice card. */
public class VoiceWidgetConfigActivity extends Activity {
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private int sizeSp = VoiceWidgetProvider.DEFAULT_FONT_SP;
    private TextView preview;
    private TextView sizeLabel;
    private SeekBar seek;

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

        sizeSp = savedInstanceState == null ? VoiceWidgetProvider.fontSp(this)
                : savedInstanceState.getInt(VoiceWidgetProvider.KEY_FONT_SP);
        int pad = Graphite.dp(this, 20);
        ScrollView scroll = new ScrollView(this);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Graphite.BG);
        background.setCornerRadius(pad);
        scroll.setBackground(background);
        scroll.setClipToOutline(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(pad, pad, pad, pad);
        scroll.addView(page);
        setContentView(scroll);
        int width = Math.min(Graphite.dp(this, 520),
                Math.round(getResources().getDisplayMetrics().widthPixels * 0.92f));
        getWindow().setLayout(width, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        page.addView(Graphite.text(this, getString(R.string.voice_widget_font_title),
                24, Graphite.TEXT, true));
        page.addView(Graphite.text(this,
                "Размер подписи на карточке голосового помощника.",
                16, Graphite.MUTED, false));

        LinearLayout previewCard = Graphite.card(this);
        previewCard.addView(Graphite.text(this, "Как будет на карточке", 14, Graphite.MUTED, false));
        preview = Graphite.text(this, "Слушаю", sizeSp, Graphite.TEXT, true);
        preview.setPadding(0, Graphite.dp(this, 12), 0, 0);
        previewCard.addView(preview);
        page.addView(previewCard);

        LinearLayout sizeCard = Graphite.card(this);
        sizeLabel = Graphite.text(this, "", 28, Graphite.TEXT, true);
        sizeLabel.setGravity(Gravity.CENTER_HORIZONTAL);
        sizeCard.addView(sizeLabel);

        LinearLayout steps = new LinearLayout(this);
        steps.setOrientation(LinearLayout.HORIZONTAL);
        steps.setGravity(Gravity.CENTER_VERTICAL);
        steps.addView(stepButton("Меньше", -1), stepParams());
        steps.addView(stepButton("Больше", 1), stepParams());
        sizeCard.addView(steps);

        seek = new SeekBar(this);
        seek.setMax(VoiceWidgetProvider.MAX_FONT_SP - VoiceWidgetProvider.MIN_FONT_SP);
        seek.setMinimumHeight(Graphite.dp(this, 56));
        seek.setPadding(Graphite.dp(this, 8), Graphite.dp(this, 16), Graphite.dp(this, 8), Graphite.dp(this, 8));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    showSize(VoiceWidgetProvider.MIN_FONT_SP + progress);
                }
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        sizeCard.addView(seek);
        sizeCard.addView(Graphite.text(this,
                "От " + VoiceWidgetProvider.MIN_FONT_SP + " до " + VoiceWidgetProvider.MAX_FONT_SP,
                14, Graphite.MUTED, false));
        page.addView(sizeCard);

        page.addView(Graphite.button(this, getString(R.string.voice_widget_font_save), v -> save()));
        page.addView(Graphite.button(this, "Отмена", v -> finish()));
        showSize(sizeSp);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(VoiceWidgetProvider.KEY_FONT_SP, sizeSp);
    }

    private TextView stepButton(String label, int delta) {
        TextView button = Graphite.text(this, label, 20, Graphite.TEXT, true);
        button.setGravity(Gravity.CENTER);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Graphite.RAISED);
        background.setCornerRadius(Graphite.dp(this, 10));
        button.setBackground(background);
        button.setMinHeight(Graphite.dp(this, 64));
        button.setOnClickListener(v -> showSize(sizeSp + delta));
        return button;
    }

    private LinearLayout.LayoutParams stepParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Graphite.dp(this, 64), 1f);
        params.topMargin = Graphite.dp(this, 12);
        params.setMarginEnd(Graphite.dp(this, 8));
        return params;
    }

    private void showSize(int next) {
        if (next < VoiceWidgetProvider.MIN_FONT_SP) {
            next = VoiceWidgetProvider.MIN_FONT_SP;
        }
        if (next > VoiceWidgetProvider.MAX_FONT_SP) {
            next = VoiceWidgetProvider.MAX_FONT_SP;
        }
        sizeSp = next;
        sizeLabel.setText(getString(R.string.voice_widget_font_size, sizeSp));
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        seek.setProgress(sizeSp - VoiceWidgetProvider.MIN_FONT_SP);
    }

    private void save() {
        VoiceWidgetProvider.prefs(this)
                .edit()
                .putInt(VoiceWidgetProvider.KEY_FONT_SP, sizeSp)
                .apply();
        VoiceWidgetProvider.refresh(this);
        Intent result = new Intent();
        result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        setResult(RESULT_OK, result);
        finish();
    }
}
