package com.example.baocaosuco.integration.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;

/** A rounded horizontal bar showing a 0..1 share; the numbers are written next to it. */
public final class ShareBarView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final android.graphics.Path clip = new android.graphics.Path();
    private float fraction;

    public ShareBarView(Context context) { this(context, null); }

    public ShareBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        // Hướng D: empty track in surface-2, 3dp outline all around.
        track.setColor(androidx.core.content.ContextCompat.getColor(context, com.example.baocaosuco.R.color.d_surface_2));
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
        outline.setColor(androidx.core.content.ContextCompat.getColor(context, com.example.baocaosuco.R.color.d_outline));
    }

    public void setShare(float value, @ColorInt int color) {
        fraction = Math.max(0f, Math.min(1f, value));
        fill.setColor(color);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int height = Math.round(16 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(0, widthSpec), resolveSize(height, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float half = outline.getStrokeWidth() / 2f;
        float radius = getHeight() / 2f;
        rect.set(half, half, getWidth() - half, getHeight() - half);
        canvas.drawRoundRect(rect, radius, radius, track);
        if (fraction > 0f) {
            // Keep a visible stub for very small non-zero shares; clipped to the track shape.
            clip.reset();
            clip.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            float width = Math.max(getHeight(), getWidth() * fraction);
            canvas.drawRect(0, 0, Math.min(width, getWidth()), getHeight(), fill);
            canvas.restore();
        }
        canvas.drawRoundRect(rect, radius, radius, outline);
    }
}
