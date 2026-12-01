package com.example.baocaosuco.integration.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;

/** A small vertical bar chart drawn with Canvas: one bar per label, the value above the bar. */
public final class BarChartView extends View {
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int[] values = new int[0];
    private String[] labels = new String[0];

    public BarChartView(Context context) { this(context, null); }

    public BarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().scaledDensity;
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(11 * density);
        text.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context,
                com.example.baocaosuco.R.font.be_vietnam_pro_extrabold));
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
        outline.setColor(androidx.core.content.ContextCompat.getColor(context, com.example.baocaosuco.R.color.d_outline));
    }

    public void setData(int[] newValues, String[] newLabels, @ColorInt int barColor,
                        @ColorInt int textColor) {
        values = newValues == null ? new int[0] : newValues;
        labels = newLabels == null ? new String[0] : newLabels;
        bar.setColor(barColor);
        text.setColor(textColor);
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int height = Math.round(160 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(0, widthSpec), resolveSize(height, heightSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int count = values.length;
        if (count == 0) return;
        float density = getResources().getDisplayMetrics().density;
        float labelSpace = 22 * density;
        float valueSpace = 20 * density;
        float chartTop = valueSpace;
        float chartBottom = getHeight() - labelSpace;
        float chartHeight = Math.max(1f, chartBottom - chartTop);
        int max = 1;
        for (int value : values) max = Math.max(max, value);
        float slot = getWidth() / (float) count;
        float barWidth = slot * 0.55f;
        float radius = 8 * density;
        for (int i = 0; i < count; i++) {
            float centerX = slot * i + slot / 2f;
            float barHeight = values[i] == 0 ? 2 * density : chartHeight * values[i] / max;
            rect.set(centerX - barWidth / 2f, chartBottom - barHeight,
                    centerX + barWidth / 2f, chartBottom);
            canvas.drawRoundRect(rect, radius, radius, bar);
            float half = outline.getStrokeWidth() / 2f;
            rect.inset(half, half);
            canvas.drawRoundRect(rect, radius, radius, outline);
            canvas.drawText(String.valueOf(values[i]), centerX,
                    chartBottom - barHeight - 4 * density, text);
            if (i < labels.length) {
                canvas.drawText(labels[i], centerX, getHeight() - 6 * density, text);
            }
        }
    }
}
