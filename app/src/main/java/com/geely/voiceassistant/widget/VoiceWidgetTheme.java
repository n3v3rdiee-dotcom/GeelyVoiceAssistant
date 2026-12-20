package com.geely.voiceassistant.widget;

import android.content.Context;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;

/** Resolves AtlasLauncher card tokens the same way the climate and media widgets do. */
final class VoiceWidgetTheme {
    static final String ACTION_THEME_CHANGED = "com.geely.atlaslauncher.action.THEME_CHANGED";
    private static final Uri CURRENT = Uri.parse("content://com.geely.atlaslauncher.theme/current");

    final int surface;
    final int textPrimary;
    final int textSecondary;
    final int stroke;
    final int opacityPercent;
    final int radiusDp;

    private VoiceWidgetTheme(
            int surface,
            int textPrimary,
            int textSecondary,
            int stroke,
            int opacityPercent,
            int radiusDp) {
        this.surface = surface;
        this.textPrimary = textPrimary;
        this.textSecondary = textSecondary;
        this.stroke = stroke;
        this.opacityPercent = opacityPercent;
        this.radiusDp = radiusDp;
    }

    static VoiceWidgetTheme resolve(Context context, Bundle options) {
        if (options != null && options.getInt("atlas_theme_version", 0) >= 3) {
            return fromBundle(options, "atlas_theme_");
        }
        VoiceWidgetTheme fromProvider = fromProvider(context);
        if (fromProvider != null) {
            return fromProvider;
        }
        boolean night = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (night) {
            return new VoiceWidgetTheme(0xFF1A1C22, 0xFFFFFFFF, 0xFF9AA0A8, 0, 90, 24);
        }
        return new VoiceWidgetTheme(0xFFF4F5F7, 0xFF1A1C22, 0xFF5C6370, 0x33000000, 92, 24);
    }

    VoiceWidgetTheme styled(WidgetStyle style) {
        VoiceWidgetTheme base = switch (style.theme) {
            case ATLAS -> this;
            case DARK -> new VoiceWidgetTheme(0xFF15171D, 0xFFFFFFFF, 0xFFB9C2D4, 0x24FFFFFF, 96, 24);
            case LIGHT -> new VoiceWidgetTheme(0xFFF5F7FB, 0xFF112039, 0xFF465671, 0x22000000, 98, 24);
            case OCEAN -> new VoiceWidgetTheme(0xFF082D43, 0xFFFFFFFF, 0xFF80E4DF, 0x4480E4DF, 96, 24);
        };
        return new VoiceWidgetTheme(base.surface, base.textPrimary, base.textSecondary,
                style.opacity == 0 ? 0 : base.stroke,
                style.opacity == WidgetStyle.AUTO ? base.opacityPercent : style.opacity,
                style.radius == WidgetStyle.AUTO ? base.radiusDp : style.radius);
    }

    int cardFill() {
        int alpha = Math.round(Math.max(0, Math.min(100, opacityPercent)) * 255f / 100f);
        return (surface & 0x00FFFFFF) | (alpha << 24);
    }

    Bitmap cardBitmap(Context context, int widthPx, int heightPx) {
        // RemoteViews crosses Binder. Limit the bitmap even for an oversized host.
        float scale = Math.min(1f, 1024f / Math.max(1, Math.max(widthPx, heightPx)));
        int width = Math.max(2, Math.round(widthPx * scale));
        int height = Math.max(2, Math.round(heightPx * scale));
        float density = context.getResources().getDisplayMetrics().density;
        float radius = Math.max(0, radiusDp) * density * scale;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(cardFill());
        RectF rect = new RectF(0.5f, 0.5f, width - 0.5f, height - 0.5f);
        canvas.drawRoundRect(rect, radius, radius, fill);
        if (stroke != 0) {
            Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(Math.max(1f, density));
            border.setColor(stroke);
            canvas.drawRoundRect(rect, radius, radius, border);
        }
        return bitmap;
    }

    private static VoiceWidgetTheme fromProvider(Context context) {
        try {
            Bundle theme = context.getContentResolver().call(CURRENT, "getTheme", null, null);
            if (theme != null && theme.getInt("version", 0) >= 3) {
                return fromBundle(theme, "");
            }
        } catch (RuntimeException ignored) {
        }
        try (Cursor cursor = context.getContentResolver().query(CURRENT, null, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) {
                return null;
            }
            int versionCol = cursor.getColumnIndex("version");
            if (versionCol >= 0 && cursor.getInt(versionCol) < 3) {
                return null;
            }
            int surfaceCol = cursor.getColumnIndex("color_surface");
            int textCol = cursor.getColumnIndex("color_text_primary");
            if (surfaceCol < 0 || textCol < 0) {
                return null;
            }
            int mutedCol = cursor.getColumnIndex("color_text_secondary");
            int strokeCol = cursor.getColumnIndex("color_stroke");
            int opacityCol = cursor.getColumnIndex("effective_opacity");
            int radiusCol = cursor.getColumnIndex("card_radius_dp");
            return new VoiceWidgetTheme(
                    cursor.getInt(surfaceCol),
                    cursor.getInt(textCol),
                    mutedCol >= 0 ? cursor.getInt(mutedCol) : cursor.getInt(textCol),
                    strokeCol >= 0 ? cursor.getInt(strokeCol) : 0,
                    opacityCol >= 0 ? cursor.getInt(opacityCol) : 100,
                    radiusCol >= 0 ? cursor.getInt(radiusCol) : 24);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static VoiceWidgetTheme fromBundle(Bundle bundle, String prefix) {
        int surface = bundle.getInt(prefix + "color_surface", 0xFF232528);
        int text = bundle.getInt(prefix + "color_text_primary", 0xFFF1F2F4);
        int muted = bundle.getInt(prefix + "color_text_secondary", text);
        int stroke = bundle.getInt(prefix + "color_stroke", 0);
        int opacity = bundle.getInt(prefix + "effective_opacity", 100);
        int radius = bundle.getInt(prefix + "card_radius_dp", 24);
        return new VoiceWidgetTheme(surface, text, muted, stroke, opacity, radius);
    }
}
