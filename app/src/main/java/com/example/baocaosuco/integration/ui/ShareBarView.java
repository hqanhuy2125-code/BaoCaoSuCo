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
    private final RectF rect = new RectF();
    private float fraction;

    public ShareBarView(Context context) { this(context, null); }

    public ShareBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        track.setColor(0x26808080);
    }

    public void setShare(float value, @ColorInt int color) {
        fraction = Math.max(0f, Math.min(1f, value));
        fill.setColor(color);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int height = Math.round(12 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(0, widthSpec), resolveSize(height, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = getHeight() / 2f;
        rect.set(0, 0, getWidth(), getHeight());
        canvas.drawRoundRect(rect, radius, radius, track);
        if (fraction > 0f) {
            // Keep a visible stub for very small non-zero shares.
            float width = Math.max(getHeight(), getWidth() * fraction);
            rect.set(0, 0, Math.min(width, getWidth()), getHeight());
            canvas.drawRoundRect(rect, radius, radius, fill);
        }
    }
}
