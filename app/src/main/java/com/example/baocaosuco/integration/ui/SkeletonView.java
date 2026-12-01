package com.example.baocaosuco.integration.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Grey placeholder cards with a soft shimmer, shown while a list loads. Pure drawing: it holds no
 * data and never calls anything. With animations off the placeholders stay still.
 */
public class SkeletonView extends View {
    private static final int CARDS = 3;
    private static final float CARD_DP = 108;
    private static final float GAP_DP = 12;
    private static final float RADIUS_DP = 16;

    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final RectF rect = new RectF();
    private final float density;
    private LinearGradient gradient;
    private ValueAnimator animator;
    private float phase;

    public SkeletonView(Context context) { this(context, null); }

    public SkeletonView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        TypedValue color = new TypedValue();
        context.getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurface, color, true);
        base.setColor((color.data & 0x00FFFFFF) | 0x14000000);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int height = Math.round((CARDS * (CARD_DP + GAP_DP)) * density);
        setMeasuredDimension(resolveSize(getSuggestedMinimumWidth(), widthSpec),
                resolveSize(height, heightSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float band = Math.max(1, w * 0.6f);
        gradient = new LinearGradient(0, 0, band, 0,
                new int[]{0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP);
        shine.setShader(gradient);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float card = CARD_DP * density;
        float gap = GAP_DP * density;
        float radius = RADIUS_DP * density;
        if (gradient != null) {
            matrix.setTranslate(-getWidth() * 0.6f + phase * getWidth() * 1.6f, 0);
            gradient.setLocalMatrix(matrix);
        }
        for (int i = 0; i < CARDS; i++) {
            float top = i * (card + gap);
            rect.set(0, top, getWidth(), top + card);
            canvas.drawRoundRect(rect, radius, radius, base);
            if (gradient != null) canvas.drawRoundRect(rect, radius, radius, shine);
        }
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility == VISIBLE && isAttachedToWindow()) startShimmer();
        else stopShimmer();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getVisibility() == VISIBLE) startShimmer();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopShimmer();
        super.onDetachedFromWindow();
    }

    private void startShimmer() {
        if (animator != null || !UiMotion.enabled(getContext())) return;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1300);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void stopShimmer() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }
}
