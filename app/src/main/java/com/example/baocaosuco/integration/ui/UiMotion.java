package com.example.baocaosuco.integration.ui;

import android.content.Context;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * Small, optional motion helpers. Every animation is skipped when the user turned animations off
 * (the animator duration scale is 0); the haptic tick is independent of that setting.
 */
public final class UiMotion {
    private static final long PRESS_MILLIS = 100;
    private static final float PRESSED_SCALE = 0.98f;

    private UiMotion() { }

    /** False when the user disabled animations in the system settings. */
    public static boolean enabled(Context context) {
        try {
            return Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
        } catch (RuntimeException unavailable) {
            return true;
        }
    }

    /** A light tick on the main buttons and filter chips. */
    public static void haptic(View view) {
        if (view != null) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
    }

    /**
     * Gentle press feedback: the view shrinks to 98% while it is held. The listener never consumes
     * the touch, so the click, ripple and long-press of the view are unchanged.
     */
    public static void press(View view, boolean withHaptic) {
        if (view == null) return;
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (withHaptic) haptic(v);
                    if (enabled(v.getContext())) {
                        v.animate().scaleX(PRESSED_SCALE).scaleY(PRESSED_SCALE)
                                .setDuration(PRESS_MILLIS).start();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(PRESS_MILLIS).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }
}
