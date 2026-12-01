package com.example.baocaosuco.integration.ui;

import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.example.baocaosuco.R;

/**
 * Hướng D status tag: pill, 2dp outline in the same colour as the text, on the "-soft" background.
 * Display only. The words always carry the meaning; the colour only helps.
 */
public final class DTag {
    public enum Tone {
        DANGER(R.color.d_danger, R.color.d_danger_soft),
        WARN(R.color.d_warn, R.color.d_warn_soft),
        OK(R.color.d_ok, R.color.d_ok_soft),
        INFO(R.color.d_info, R.color.d_info_soft),
        NEUTRAL(R.color.d_muted, R.color.d_surface_2);

        final int text;
        final int soft;

        Tone(int text, int soft) {
            this.text = text;
            this.soft = soft;
        }
    }

    private DTag() { }

    public static void apply(TextView view, Tone tone) {
        float density = view.getResources().getDisplayMetrics().density;
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(999 * density);
        shape.setColor(ContextCompat.getColor(view.getContext(), tone.soft));
        shape.setStroke(Math.round(2 * density), ContextCompat.getColor(view.getContext(), tone.text));
        view.setBackground(shape);
        view.setTextColor(ContextCompat.getColor(view.getContext(), tone.text));
        view.setTypeface(ResourcesCompat.getFont(view.getContext(), R.font.be_vietnam_pro_extrabold));
        view.setSingleLine(true);
    }

    /** Round icon holder: -soft fill, 3dp ring and icon tint in the tone's colour. */
    public static void circle(android.widget.ImageView view, int iconRes, Tone tone) {
        float density = view.getResources().getDisplayMetrics().density;
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(ContextCompat.getColor(view.getContext(), tone.soft));
        shape.setStroke(Math.round(3 * density), ContextCompat.getColor(view.getContext(), tone.text));
        view.setBackground(shape);
        view.setImageResource(iconRes);
        view.setImageTintList(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(view.getContext(), tone.text)));
    }
}
