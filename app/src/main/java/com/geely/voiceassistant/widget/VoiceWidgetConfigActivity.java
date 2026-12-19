package com.geely.voiceassistant.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import com.geely.voiceassistant.AssistantState;
import com.geely.voiceassistant.R;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.ui.Graphite;

/** Title and status size for the Atlas voice card, shown like the climate widget setup. */
public class VoiceWidgetConfigActivity extends Activity {
    private static final int CLIMATE_DOCK_DP = 124;
    private static final int SCREEN_GAP_DP = 16;
    private static final int ON_ACCENT = 0xFF071014;
    /** Same default interface scale the climate setup card uses on this head unit. */
    private static final int SETUP_SCALE_TENTHS = 15;

    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private int titleSp = VoiceWidgetProvider.DEFAULT_TITLE_SP;
    private int sizeSp = VoiceWidgetProvider.DEFAULT_FONT_SP;
    private TextView previewTitle;
    private TextView previewStatus;
    private TextView titleLabel;
    private TextView sizeLabel;
    private SeekBar titleSeek;
    private SeekBar sizeSeek;

    @Override
    protected void attachBaseContext(Context base) {
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        int densityDpi = configuration.densityDpi;
        if (densityDpi == Configuration.DENSITY_DPI_UNDEFINED) {
            densityDpi = base.getResources().getDisplayMetrics().densityDpi;
        }
        configuration.densityDpi = Math.round(densityDpi * SETUP_SCALE_TENTHS / 10f);
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }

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

        titleSp = savedInstanceState == null ? VoiceWidgetProvider.titleSp(this)
                : savedInstanceState.getInt(VoiceWidgetProvider.KEY_TITLE_SP,
                        VoiceWidgetProvider.DEFAULT_TITLE_SP);
        sizeSp = savedInstanceState == null ? VoiceWidgetProvider.fontSp(this)
                : savedInstanceState.getInt(VoiceWidgetProvider.KEY_FONT_SP,
                        VoiceWidgetProvider.DEFAULT_FONT_SP);

        setContentView(buildContent());
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        getWindow().setLayout(Math.min(screenWidth - Graphite.dp(this, 32), Graphite.dp(this, 620)),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.gravity = Gravity.CENTER;
        attributes.y = -dockHeight() / 2;
        getWindow().setAttributes(attributes);
        showSizes();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(VoiceWidgetProvider.KEY_TITLE_SP, titleSp);
        state.putInt(VoiceWidgetProvider.KEY_FONT_SP, sizeSp);
    }

    private ScrollView buildContent() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Graphite.dp(this, 24), Graphite.dp(this, 18),
                Graphite.dp(this, 24), Graphite.dp(this, 22));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = Graphite.text(this, "Настройка голосового виджета", 20, Graphite.TEXT, true);
        header.addView(heading, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = Graphite.text(this, "✕", 22, Graphite.MUTED, false);
        close.setGravity(Gravity.CENTER);
        close.setMinWidth(Graphite.dp(this, 48));
        close.setMinHeight(Graphite.dp(this, 48));
        close.setContentDescription("Отмена");
        close.setOnClickListener(v -> finish());
        header.addView(close);
        card.addView(header, fullWrap(0));

        VoiceWidgetTheme theme = VoiceWidgetTheme.resolve(this, null);
        FrameLayout previewHost = new FrameLayout(this);
        previewHost.setBackground(rounded(Graphite.BG, 8));
        previewHost.setPadding(Graphite.dp(this, 8), Graphite.dp(this, 10),
                Graphite.dp(this, 8), Graphite.dp(this, 10));
        LinearLayout previewCard = new LinearLayout(this);
        previewCard.setOrientation(LinearLayout.HORIZONTAL);
        previewCard.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable previewBackground = new GradientDrawable();
        previewBackground.setColor(theme.cardFill());
        previewBackground.setCornerRadius(widgetPx(theme.radiusDp));
        previewCard.setBackground(previewBackground);
        previewCard.setPadding(widgetPx(14), widgetPx(12), widgetPx(16), widgetPx(12));
        ImageView mic = new ImageView(this);
        mic.setImageResource(R.drawable.voice_widget_mic);
        mic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mic.setContentDescription(getString(R.string.voice_widget_title));
        int micSize = widgetPx(36);
        LinearLayout.LayoutParams micParams = new LinearLayout.LayoutParams(micSize, micSize);
        micParams.rightMargin = widgetPx(12);
        previewCard.addView(mic, micParams);
        LinearLayout lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        previewTitle = Graphite.text(this, getString(R.string.voice_widget_title),
                titleSp, theme.textSecondary, true);
        previewTitle.setMaxLines(1);
        previewTitle.setEllipsize(TextUtils.TruncateAt.END);
        SettingsStore settings = new SettingsStore(this);
        previewStatus = Graphite.text(this,
                settings.assistantEnabled()
                        ? AssistantState.snapshot().widgetLine(settings.wakeEnabled(), settings.wakePhrase())
                        : "Помощник недоступен",
                sizeSp, theme.textPrimary, true);
        previewStatus.setMaxLines(1);
        previewStatus.setEllipsize(TextUtils.TruncateAt.END);
        previewStatus.setPadding(0, widgetPx(2), 0, 0);
        lines.addView(previewTitle);
        lines.addView(previewStatus);
        previewCard.addView(lines, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        previewHost.addView(previewCard, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(previewHost, fullWrap(4));

        TextView caption = Graphite.text(this, "Предпросмотр · карточка помощника", 12, Graphite.MUTED, false);
        caption.setGravity(Gravity.CENTER);
        card.addView(caption, fullWrap(6));

        card.addView(sectionTitle("Размер заголовка"), fullWrap(16));
        card.addView(sizeBlock(true), fullWrap(8));
        card.addView(sectionTitle(getString(R.string.voice_widget_font_title)), fullWrap(16));
        card.addView(sizeBlock(false), fullWrap(8));

        Button save = confirmButton(getString(R.string.voice_widget_font_save));
        save.setOnClickListener(v -> save());
        card.addView(save, fullWrap(20));
        Button cancel = secondaryButton("Отмена");
        cancel.setOnClickListener(v -> finish());
        card.addView(cancel, fullWrap(10));

        ScrollView scroll = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxHeight = maxDialogHeight();
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    maxHeight = Math.min(maxHeight, MeasureSpec.getSize(heightMeasureSpec));
                }
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setBackground(rounded(Graphite.CARD, 16));
        scroll.setClipToOutline(true);
        scroll.addView(card);
        return scroll;
    }

    private LinearLayout sizeBlock(boolean heading) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        TextView label = Graphite.text(this, "", 20, Graphite.TEXT, true);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        block.addView(label);

        LinearLayout steps = new LinearLayout(this);
        steps.setOrientation(LinearLayout.HORIZONTAL);
        steps.addView(stepButton(heading ? "Заголовок меньше" : "Текст меньше", heading, -1),
                segmentParams(false));
        steps.addView(stepButton(heading ? "Заголовок больше" : "Текст больше", heading, 1),
                segmentParams(true));
        block.addView(steps, fullWrap(8));

        SeekBar seek = new SeekBar(this);
        int min = heading ? VoiceWidgetProvider.MIN_TITLE_SP : VoiceWidgetProvider.MIN_FONT_SP;
        int max = heading ? VoiceWidgetProvider.MAX_TITLE_SP : VoiceWidgetProvider.MAX_FONT_SP;
        seek.setMax(max - min);
        seek.setContentDescription(heading ? "Размер заголовка" : getString(R.string.voice_widget_font_title));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) {
                    return;
                }
                if (heading) {
                    titleSp = min + progress;
                } else {
                    sizeSp = min + progress;
                }
                showSizes();
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        block.addView(seek, fullWrap(8));
        if (heading) {
            titleLabel = label;
            titleSeek = seek;
        } else {
            sizeLabel = label;
            sizeSeek = seek;
        }
        return block;
    }

    private TextView stepButton(String description, boolean heading, int delta) {
        TextView button = Graphite.text(this, delta < 0 ? "Меньше" : "Больше", 14, Graphite.TEXT, false);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription(description);
        button.setBackground(rounded(Graphite.RAISED, 8));
        button.setPadding(Graphite.dp(this, 8), Graphite.dp(this, 11),
                Graphite.dp(this, 8), Graphite.dp(this, 11));
        button.setOnClickListener(v -> {
            if (heading) {
                titleSp += delta;
            } else {
                sizeSp += delta;
            }
            showSizes();
        });
        return button;
    }

    private TextView sectionTitle(String title) {
        return Graphite.text(this, title, 15, Graphite.MUTED, true);
    }

    private Button confirmButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(ON_ACCENT);
        button.setBackground(rounded(Graphite.ACCENT, 10));
        button.setPadding(0, Graphite.dp(this, 14), 0, Graphite.dp(this, 14));
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        return button;
    }

    private Button secondaryButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTextColor(Graphite.TEXT);
        button.setBackground(rounded(Graphite.RAISED, 8));
        button.setPadding(Graphite.dp(this, 16), Graphite.dp(this, 10),
                Graphite.dp(this, 16), Graphite.dp(this, 10));
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        return button;
    }

    private void showSizes() {
        titleSp = VoiceWidgetProvider.clamp(titleSp,
                VoiceWidgetProvider.MIN_TITLE_SP, VoiceWidgetProvider.MAX_TITLE_SP);
        sizeSp = VoiceWidgetProvider.clamp(sizeSp,
                VoiceWidgetProvider.MIN_FONT_SP, VoiceWidgetProvider.MAX_FONT_SP);
        titleLabel.setText(getString(R.string.voice_widget_font_size, titleSp));
        sizeLabel.setText(getString(R.string.voice_widget_font_size, sizeSp));
        // Preview type stays at the widget's own size; the setup card itself uses the climate scale.
        previewTitle.setTextSize(TypedValue.COMPLEX_UNIT_PX, widgetPx(titleSp));
        previewStatus.setTextSize(TypedValue.COMPLEX_UNIT_PX, widgetPx(sizeSp));
        titleSeek.setProgress(titleSp - VoiceWidgetProvider.MIN_TITLE_SP);
        sizeSeek.setProgress(sizeSp - VoiceWidgetProvider.MIN_FONT_SP);
    }

    private void save() {
        VoiceWidgetProvider.prefs(this)
                .edit()
                .putInt(VoiceWidgetProvider.KEY_TITLE_SP, titleSp)
                .putInt(VoiceWidgetProvider.KEY_FONT_SP, sizeSp)
                .apply();
        VoiceWidgetProvider.refresh(this);
        Intent result = new Intent();
        result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        setResult(RESULT_OK, result);
        finish();
    }

    private LinearLayout.LayoutParams fullWrap(int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Graphite.dp(this, topDp);
        return params;
    }

    private LinearLayout.LayoutParams segmentParams(boolean later) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (later) {
            params.leftMargin = Graphite.dp(this, 6);
        }
        return params;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(Graphite.dp(this, radiusDp));
        return background;
    }

    private int maxDialogHeight() {
        int usable = getResources().getDisplayMetrics().heightPixels;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics metrics = getWindowManager().getCurrentWindowMetrics();
            Insets bars = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            usable = metrics.getBounds().height() - bars.top - bars.bottom;
        }
        int height = usable - dockHeight() - 2 * Graphite.dp(this, SCREEN_GAP_DP);
        return Math.max(Graphite.dp(this, 200), height);
    }

    private int dockHeight() {
        return Math.round(CLIMATE_DOCK_DP
                * getApplicationContext().getResources().getDisplayMetrics().density);
    }

    private int widgetPx(int dpOrSp) {
        return Math.round(dpOrSp
                * getApplicationContext().getResources().getDisplayMetrics().density);
    }
}
