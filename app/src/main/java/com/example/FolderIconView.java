package com.example;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * Lightweight resolution-independent folder/USB icon drawn via Canvas.
 * Zero bitmap overhead, zero VectorDrawable dependency, full API 14 compatibility.
 */
public class FolderIconView extends View {

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tabPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint detailPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path tabPath = new Path();

    public FolderIconView(Context context) {
        super(context);
        init();
    }

    public FolderIconView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public FolderIconView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        bodyPaint.setColor(0xFFD4A017);
        bodyPaint.setStyle(Paint.Style.FILL);
        tabPaint.setColor(0xFFB5830F);
        tabPaint.setStyle(Paint.Style.FILL);
        detailPaint.setColor(0xFF1A1408);
        detailPaint.setStyle(Paint.Style.FILL);
        setFocusable(false);
        setClickable(false);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }

        // Back tab shape
        tabPath.reset();
        float left = w * 0.08f;
        float right = w * 0.92f;
        float top = h * 0.16f;
        float bottom = h * 0.86f;
        float tabRight = w * 0.44f;
        float tabDrop = h * 0.28f;

        tabPath.moveTo(left, top + h * 0.06f);
        tabPath.quadTo(left, top, left + w * 0.06f, top);
        tabPath.lineTo(tabRight - w * 0.06f, top);
        tabPath.lineTo(tabRight, tabDrop);
        tabPath.lineTo(right - w * 0.06f, tabDrop);
        tabPath.quadTo(right, tabDrop, right, tabDrop + h * 0.06f);
        tabPath.lineTo(right, bottom);
        tabPath.lineTo(left, bottom);
        tabPath.close();
        canvas.drawPath(tabPath, tabPaint);

        // Front rounded folder body
        float bodyTop = h * 0.30f;
        float radius = h * 0.10f;
        rect.set(left, bodyTop, right, bottom);
        canvas.drawRoundRect(rect, radius, radius, bodyPaint);

        // Minimal USB connector silhouette in dark ink
        float usbW = w * 0.28f;
        float usbH = h * 0.18f;
        float cx = w * 0.50f;
        float cy = h * 0.58f;
        rect.set(cx - usbW * 0.5f, cy - usbH * 0.42f, cx + usbW * 0.5f, cy + usbH * 0.55f);
        canvas.drawRoundRect(rect, h * 0.03f, h * 0.03f, detailPaint);

        // Connector plug tip
        float tipW = usbW * 0.54f;
        float tipH = usbH * 0.55f;
        rect.set(cx - tipW * 0.5f, cy - usbH * 0.86f, cx + tipW * 0.5f, cy - usbH * 0.35f);
        canvas.drawRect(rect, detailPaint);
    }
}
