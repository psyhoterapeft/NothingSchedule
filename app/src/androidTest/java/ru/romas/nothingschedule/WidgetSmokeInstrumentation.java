package ru.romas.nothingschedule;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Arrays;

public final class WidgetSmokeInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            java.util.concurrent.atomic.AtomicReference<Throwable> error = new java.util.concurrent.atomic.AtomicReference<>();
            runOnMainSync(() -> {
                try { checkWidgets(); }
                catch (Throwable failure) { error.set(failure); }
            });
            if (error.get() != null) throw error.get();
            ModernStackSmoke.check(getTargetContext(), this);
            result.putString("stream", "\nPASS: " + ThemeCatalog.NAMES.length + " themes × 3 sizes × 2 bounds, including RemoteViews reapply, Expressive day/night palettes, Room, DataStore and 3 Glance sizes\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "\nFAIL: " + android.util.Log.getStackTraceString(failure) + "\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void checkWidgets() {
        checkExpressivePalettes();
        Context context = getTargetContext();
        LocalDate date = LocalDate.of(2026, 12, 1);
        Schedule.Lesson first = new Schedule.Lesson(2, 1, "10:25", "12:00",
                "Основы безопасности и защиты Родины", "Беляева А.В.", "401", "");
        Schedule.Lesson second = new Schedule.Lesson(2, 2, "12:40", "14:15",
                "Биология", "Москвичева Ю.А.", "226", "");
        ZonedDateTime now = date.atTime(11, 25).atZone(Schedule.ZONE);
        Schedule.Week week = new Schedule.Week(Schedule.monday(date), Arrays.asList(first, second),
                now.toInstant().toEpochMilli());
        for (int theme = 0; theme < ThemeCatalog.NAMES.length; theme++) {
            for (WidgetUpdater.Size size : WidgetUpdater.Size.values()) {
                checkWidget(context, theme, size, size.width, size.height, week, now);
                checkWidget(context, theme, size, size == WidgetUpdater.Size.COMPACT ? 106 : 205,
                        size == WidgetUpdater.Size.FULL ? 216 : 108, week, now);
            }
        }
    }

    private void checkExpressivePalettes() {
        int mask = android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        android.content.res.Configuration light = new android.content.res.Configuration();
        light.uiMode = (light.uiMode & ~mask) | android.content.res.Configuration.UI_MODE_NIGHT_NO;
        android.content.res.Configuration dark = new android.content.res.Configuration();
        dark.uiMode = (dark.uiMode & ~mask) | android.content.res.Configuration.UI_MODE_NIGHT_YES;
        ThemeCatalog.Theme day = ThemeCatalog.get(getTargetContext().createConfigurationContext(light), 1);
        ThemeCatalog.Theme night = ThemeCatalog.get(getTargetContext().createConfigurationContext(dark), 1);
        require(day.light && !night.light && day.app != night.app && day.text != night.text,
                "Material 3 Expressive requires distinct light and dark palettes");
    }

    private void checkWidget(Context context, int theme, WidgetUpdater.Size size, int width, int height,
                             Schedule.Week week, ZonedDateTime now) {
        String tag = ThemeCatalog.NAMES[theme] + " " + size.label + " " + width + "x" + height;
        Schedule.Day active = new Schedule.Day(week, now.toLocalDate(), now);
        FrameLayout host = new FrameLayout(context);
        ViewGroup widget = (ViewGroup) WidgetUpdater.build(context, size, theme, active, false, width, height).apply(context, host);
        host.addView(widget);
        int pxWidth = ThemeCatalog.dp(context, width), pxHeight = ThemeCatalog.dp(context, height);
        host.measure(View.MeasureSpec.makeMeasureSpec(pxWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pxHeight, View.MeasureSpec.EXACTLY));
        host.layout(0, 0, pxWidth, pxHeight);

        TextView time = widget.findViewById(R.id.widget_time);
        require(time.getVisibility() == View.VISIBLE && time.getText().toString().equals("10:25–12:00"), tag + " missing lesson range");
        TextView countdown = widget.findViewById(R.id.widget_timer);
        require(countdown.getVisibility() == View.VISIBLE && widget.findViewById(R.id.widget_progress).getVisibility() == View.VISIBLE, tag + " missing live state");
        require(time.getLayout().getEllipsisCount(0) == 0, tag + " time range ellipsized");
        Rect position = new Rect();
        time.getDrawingRect(position);
        widget.offsetDescendantRectToMyCoords(time, position);
        require(position.bottom <= pxHeight && position.right <= pxWidth, tag + " time range outside widget " + position);
        for (int id : new int[]{R.id.widget_subject, R.id.widget_meta, R.id.widget_timer, R.id.widget_progress}) {
            View field = widget.findViewById(id);
            field.getDrawingRect(position);
            widget.offsetDescendantRectToMyCoords(field, position);
            require(position.bottom <= pxHeight, tag + " clipped " + context.getResources().getResourceEntryName(id) + " " + position);
        }

        Schedule.Day ended = new Schedule.Day(week, now.toLocalDate(), now.plusHours(5));
        RemoteViews update = WidgetUpdater.build(context, size, theme, ended, false, width, height);
        update.reapply(context, widget);
        require(widget.findViewById(R.id.widget_timer).getVisibility() == View.GONE, tag + " stale timer");
        require(widget.findViewById(R.id.widget_progress).getVisibility() == View.GONE, tag + " stale progress");
        require(widget.findViewById(R.id.widget_time).getVisibility() == View.GONE, tag + " stale time");
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
