package com.geely.voiceassistant.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import com.geely.voiceassistant.R;
import com.geely.voiceassistant.ui.Graphite;
import static com.geely.voiceassistant.widget.WidgetPreferences.*;

/** Shared widget editor. Only Save applies the draft to hosted widgets. */
public class VoiceWidgetConfigActivity extends Activity {
    private static final int CLIMATE_DOCK_DP = 124;
    private static final int SCREEN_GAP_DP = 16;
    private static final int ACCENT = 0xFFA7CBF2;
    private int widgetId;
    private Bundle draft;
    private Bundle options;
    private VoiceWidgetTheme base;
    private boolean renderPending;
    private FrameLayout preview;
    private LinearLayout controls;
    private ScrollView scroll;
    private int dp(int n) { return Graphite.dp(this, n); }

    @Override protected void attachBaseContext(Context base) {
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.densityDpi = Math.round(base.getResources().getDisplayMetrics().densityDpi * 1.5f);
        super.attachBaseContext(base.createConfigurationContext(config));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID);
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID
                && AppWidgetManager.ACTION_APPWIDGET_CONFIGURE.equals(getIntent().getAction())) {
            finish();
            return;
        }
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        int[] ids = manager.getAppWidgetIds(new ComponentName(this, VoiceWidgetProvider.class));
        int sample = widgetId == AppWidgetManager.INVALID_APPWIDGET_ID && ids.length > 0 ? ids[0] : widgetId;
        options = sample == AppWidgetManager.INVALID_APPWIDGET_ID ? new Bundle() : manager.getAppWidgetOptions(sample);
        base = VoiceWidgetTheme.resolve(getApplicationContext(), options);
        draft = state == null ? load(this) : state.getBundle("draft");
        if (draft == null) draft = load(this);
        build();
        getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(620)),
                Math.min(maxDialogHeight(), dp(830)));
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.gravity = Gravity.CENTER;
        attributes.y = -dockHeight() / 2;
        getWindow().setAttributes(attributes);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBundle("draft", draft);
    }

    private void build() {
        LinearLayout card = column();
        card.setBackground(rounded(Graphite.CARD, 18));
        card.setPadding(dp(20), dp(14), dp(20), dp(14));
        card.addView(Graphite.text(this, "Виджет рабочего стола", 21, Graphite.TEXT, true));
        card.addView(Graphite.text(this, "Предпросмотр  ·  Настройки общие для всех виджетов",
                13, Graphite.MUTED, false), full(4));
        preview = new FrameLayout(this);
        preview.setBackground(rounded(Graphite.BG, 12));
        int height = Math.min(84, Math.max(64, maxDialogHeight() / dp(5)));
        if (maxDialogHeight() < dp(360)) preview.setVisibility(View.GONE);
        LinearLayout.LayoutParams sample = full(10);
        sample.height = dp(height);
        card.addView(preview, sample);
        scroll = new ScrollView(this);
        controls = column();
        scroll.addView(controls);
        card.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout actions = new LinearLayout(this);
        actions.addView(button("Сбросить", v -> {
            draft.clear();
            populate();
            scroll.scrollTo(0, 0);
        }), segment(false));
        actions.addView(button("Отмена", v -> finish()), segment(true));
        TextView saveButton = button(getString(R.string.voice_widget_font_save), v -> {
            save(this, style(draft));
            VoiceWidgetProvider.refresh(this);
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
            }
            finish();
        });
        highlight(saveButton, true);
        actions.addView(saveButton, segment(true));
        card.addView(actions, full(10));
        setContentView(card);
        populate();
    }

    private void populate() {
        controls.removeAllViews();
        WidgetStyle current = style(draft);
        heading("Карточка");
        choices(COMPACT, current.compact ? 1 : 0, "С заголовком", "Только статус");
        EditText title = new EditText(this);
        title.setSingleLine();
        title.setHint(getString(R.string.voice_widget_title));
        title.setContentDescription("Заголовок виджета");
        title.setTextColor(Graphite.TEXT);
        title.setHintTextColor(Graphite.MUTED);
        title.setTextSize(17);
        title.setFilters(new InputFilter[]{new InputFilter.LengthFilter(WidgetStyle.TITLE_LIMIT)});
        title.setText(current.title);
        title.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable text) {
                draft.putString(TITLE, text.toString());
                render();
            }
        });
        controls.addView(title, full(6));
        heading("Быстрая кнопка справа");
        choices(SHORTCUT, current.shortcut.ordinal(), "Нет", "Команды", "Проверка", "Настройки");
        controls.addView(Graphite.text(this, "Основная область запускает и отменяет слушание. "
                + "Если места мало, заголовок или кнопка скроются.", 13, Graphite.MUTED, false), full(8));
        heading("Тема");
        choices(THEME, current.theme.ordinal(), "Atlas", "Тёмная", "Светлая", "Океан");
        slider("Непрозрачность фона", OPACITY, current.opacity, -1, 100, "%");
        slider("Скругление углов", RADIUS, current.radius, -1, 40, " dp");
        slider("Размер заголовка", TITLE_SP, current.titleSp, WidgetStyle.TITLE_MIN, WidgetStyle.TITLE_MAX, " sp");
        slider("Размер статуса", STATUS_SP, current.statusSp, WidgetStyle.STATUS_MIN, WidgetStyle.STATUS_MAX, " sp");
        render();
    }

    private void render() {
        if (renderPending) return;
        renderPending = true;
        preview.postOnAnimation(() -> {
            renderPending = false;
            if (isFinishing() || isDestroyed()) return;
            Context app = getApplicationContext();
            android.widget.RemoteViews sample = VoiceWidgetProvider.views(app, options, style(draft), base, true);
            if (preview.getChildCount() == 0) {
                preview.addView(sample.apply(app, preview), new FrameLayout.LayoutParams(-1, -1));
            } else {
                sample.reapply(app, preview.getChildAt(0));
            }
        });
    }

    private void choices(String key, int selected, String... labels) {
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            TextView choice = button(labels[i], v -> {
                if (COMPACT.equals(key)) draft.putBoolean(key, index == 1);
                else draft.putInt(key, index);
                for (int j = 0; j < row.getChildCount(); j++) {
                    highlight((TextView) row.getChildAt(j), j == index);
                }
                render();
            });
            highlight(choice, i == selected);
            row.addView(choice, segment(i > 0));
        }
        controls.addView(row, full(8));
    }

    private void slider(String name, String key, int initial, int min, int max, String unit) {
        TextView caption = heading(name);
        SeekBar bar = new SeekBar(this);
        bar.setContentDescription(name);
        bar.setMax(max - min);
        bar.setProgress(initial - min);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView minus = button("−", v -> bar.incrementProgressBy(-1));
        TextView plus = button("+", v -> bar.incrementProgressBy(1));
        minus.setContentDescription("Уменьшить · " + name);
        plus.setContentDescription("Увеличить · " + name);
        row.addView(minus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        row.addView(bar, new LinearLayout.LayoutParams(0, dp(48), 1f));
        row.addView(plus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
            public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int value = progress + min;
                caption.setText(valueLabel(name, value, unit));
                draft.putInt(key, value);
                render();
            }
        });
        caption.setText(valueLabel(name, initial, unit));
        controls.addView(row, full(5));
    }

    private String valueLabel(String name, int value, String unit) {
        return getString(R.string.voice_widget_value, name, value == WidgetStyle.AUTO ? "По теме" : value + unit);
    }

    private TextView heading(String label) {
        TextView text = Graphite.text(this, label, 16, Graphite.TEXT, true);
        controls.addView(text, full(16));
        return text;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private TextView button(String text, View.OnClickListener listener) {
        TextView button = Graphite.text(this, text, 15, Graphite.TEXT, true);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setPadding(dp(3), dp(5), dp(3), dp(5));
        highlight(button, false);
        button.setOnClickListener(listener);
        return button;
    }

    private void highlight(TextView button, boolean active) {
        button.setSelected(active);
        button.setTextColor(active ? 0xFF102338 : Graphite.TEXT);
        button.setBackground(rounded(active ? ACCENT : Graphite.RAISED, 10));
    }

    private LinearLayout.LayoutParams full(int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        return params;
    }

    private LinearLayout.LayoutParams segment(boolean gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        if (gap) params.setMarginStart(dp(6));
        return params;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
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

}
