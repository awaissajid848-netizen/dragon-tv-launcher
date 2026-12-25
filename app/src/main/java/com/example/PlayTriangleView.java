package com.example;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/**
 * Resolution-independent crimson play-badge drawn with Canvas primitives.
 * Zero bitmap overhead, zero VectorDrawable dependency, full API 14 support.
 */
public class PlayTriangleView extends View {

    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trianglePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path trianglePath = new Path();
    private final android.graphics.RectF badgeRect = new android.graphics.RectF();

    public PlayTriangleView(Context context) {
        super(context);
        init();
    }

    public PlayTriangleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PlayTriangleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        badgePaint.setColor(0xFFE53935);
        badgePaint.setStyle(Paint.Style.FILL);
        trianglePaint.setColor(0xFFFFFFFF);
        trianglePaint.setStyle(Paint.Style.FILL);
        setFocusable(false);
        setClickable(false);
    }

    public void setBadgeColor(int color) {
        badgePaint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }

        // Sleek TV video badge rounded rectangle
        float padX = w * 0.04f;
        float padY = h * 0.14f;
        badgeRect.set(padX, padY, w - padX, h - padY);
        float radius = h * 0.18f;
        canvas.drawRoundRect(badgeRect, radius, radius, badgePaint);

        // Optically centered forward play triangle
        float cx = w * 0.52f;
        float cy = h * 0.50f;
        float triHalfH = h * 0.17f;
        float triW = w * 0.22f;

        trianglePath.reset();
        trianglePath.moveTo(cx - triW * 0.45f, cy - triHalfH);
        trianglePath.lineTo(cx + triW * 0.55f, cy);
        trianglePath.lineTo(cx - triW * 0.45f, cy + triHalfH);
        trianglePath.close();
        canvas.drawPath(trianglePath, trianglePaint);
    }
}
