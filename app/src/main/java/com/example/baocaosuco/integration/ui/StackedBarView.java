package com.example.baocaosuco.integration.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;

/** A thin rounded bar split into coloured segments; the numbers are always written beside it. */
public final class StackedBarView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint segment = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF rect = new RectF();
    private int[] counts = new int[0];
    private int[] colors = new int[0];

    public StackedBarView(Context context) { this(context, null); }

    public StackedBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        track.setColor(androidx.core.content.ContextCompat.getColor(context, com.example.baocaosuco.R.color.d_surface_2));
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
        outline.setColor(androidx.core.content.ContextCompat.getColor(context, com.example.baocaosuco.R.color.d_outline));
    }

    public void setSegments(int[] newCounts, @ColorInt int[] newColors) {
        counts = newCounts == null ? new int[0] : newCounts;
        colors = newColors == null ? new int[0] : newColors;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int height = Math.round(14 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(0, widthSpec), resolveSize(height, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float half = outline.getStrokeWidth() / 2f;
        float radius = getHeight() / 2f;
        rect.set(half, half, getWidth() - half, getHeight() - half);
        canvas.drawRoundRect(rect, radius, radius, track);
        int total = 0;
        for (int count : counts) total += count;
        if (total > 0) {
            clip.reset();
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            float left = 0;
            for (int i = 0; i < counts.length && i < colors.length; i++) {
                if (counts[i] <= 0) continue;
                float width = getWidth() * counts[i] / (float) total;
                segment.setColor(colors[i]);
                canvas.drawRect(left, 0, left + width, getHeight(), segment);
                left += width;
            }
            canvas.restore();
        }
        canvas.drawRoundRect(rect, radius, radius, outline);
    }
}
