package org.telegram.ui.xenogram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;

public final class XenogramBadgeView extends View {

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint symPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean showSubLabel = true;

    public XenogramBadgeView(Context context) {
        super(context);
        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(0xE6181A1F);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(AndroidUtilities.dp(1.2f));
        borderPaint.setColor(0x33FFFFFF);

        numPaint.setColor(0x99E6E9EF);
        numPaint.setTypeface(Typeface.MONOSPACE);

        symPaint.setColor(0xFFF3F5F8);
        symPaint.setTypeface(AndroidUtilities.bold());
        symPaint.setTextAlign(Paint.Align.CENTER);

        labelPaint.setColor(0x7AE6E9EF);
        labelPaint.setTypeface(Typeface.MONOSPACE);
        labelPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setShowSubLabel(boolean show) {
        this.showSubLabel = show;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float inset = borderPaint.getStrokeWidth() * 0.5f;
        float radius = Math.min(w, h) * 0.22f;
        rect.set(inset, inset, w - inset, h - inset);
        canvas.drawRoundRect(rect, radius, radius, bgPaint);
        canvas.drawRoundRect(rect, radius, radius, borderPaint);

        numPaint.setTextSize(Math.min(w, h) * 0.20f);
        canvas.drawText(XenogramConfig.ELEMENT_NUMBER, w * 0.14f, h * 0.27f, numPaint);

        symPaint.setTextSize(Math.min(w, h) * (showSubLabel ? 0.42f : 0.48f));
        Paint.FontMetrics fm = symPaint.getFontMetrics();
        float cy = showSubLabel ? h * 0.56f : h * 0.56f;
        canvas.drawText(XenogramConfig.ELEMENT_SYMBOL, w * 0.5f, cy - (fm.ascent + fm.descent) * 0.5f, symPaint);

        if (showSubLabel) {
            labelPaint.setTextSize(Math.min(w, h) * 0.135f);
            canvas.drawText(XenogramConfig.ELEMENT_LABEL, w * 0.5f, h * 0.87f, labelPaint);
        }
    }

    public static final class IconView extends View {
        public static final int ICON_BACK = 1;
        public static final int ICON_GEAR = 2;
        public static final int ICON_SEND = 3;
        public static final int ICON_CLOSE = 4;

        private final int iconType;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        public IconView(Context context, int iconType, int color) {
            super(context);
            this.iconType = iconType;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            strokePaint.setStrokeWidth(AndroidUtilities.dp(1.75f));
            strokePaint.setColor(color);
        }

        public void setIconColor(int color) {
            strokePaint.setColor(color);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float u = Math.min(w, h) * 0.24f;
            path.reset();

            if (iconType == ICON_BACK) {
                path.moveTo(cx + u * 0.25f, cy - u * 0.9f);
                path.lineTo(cx - u * 0.65f, cy);
                path.lineTo(cx + u * 0.25f, cy + u * 0.9f);
                path.moveTo(cx - u * 0.55f, cy);
                path.lineTo(cx + u * 0.95f, cy);
                canvas.drawPath(path, strokePaint);
            } else if (iconType == ICON_GEAR) {
                float rOuter = u * 0.98f;
                float rInner = u * 0.70f;
                int teeth = 6;
                for (int i = 0; i < teeth; i++) {
                    double a0 = (Math.PI * 2.0 * i) / teeth;
                    double a1 = a0 + Math.PI / (teeth * 2.2);
                    double a2 = a0 + Math.PI / teeth;
                    float x0 = cx + (float) (Math.cos(a0 - 0.16) * rInner);
                    float y0 = cy + (float) (Math.sin(a0 - 0.16) * rInner);
                    float x1 = cx + (float) (Math.cos(a0) * rOuter);
                    float y1 = cy + (float) (Math.sin(a0) * rOuter);
                    float x2 = cx + (float) (Math.cos(a1) * rOuter);
                    float y2 = cy + (float) (Math.sin(a1) * rOuter);
                    float x3 = cx + (float) (Math.cos(a2 - 0.16) * rInner);
                    float y3 = cy + (float) (Math.sin(a2 - 0.16) * rInner);
                    if (i == 0) {
                        path.moveTo(x0, y0);
                    } else {
                        path.lineTo(x0, y0);
                    }
                    path.lineTo(x1, y1);
                    path.lineTo(x2, y2);
                    path.lineTo(x3, y3);
                }
                path.close();
                canvas.drawPath(path, strokePaint);
                canvas.drawCircle(cx, cy, u * 0.34f, strokePaint);
            } else if (iconType == ICON_SEND) {
                path.moveTo(cx - u * 0.85f, cy - u * 0.15f);
                path.lineTo(cx + u * 0.95f, cy - u * 0.85f);
                path.lineTo(cx + u * 0.25f, cy + u * 0.95f);
                path.lineTo(cx - u * 0.12f, cy + u * 0.16f);
                path.close();
                path.moveTo(cx - u * 0.12f, cy + u * 0.16f);
                path.lineTo(cx + u * 0.90f, cy - u * 0.80f);
                canvas.drawPath(path, strokePaint);
            } else if (iconType == ICON_CLOSE) {
                path.moveTo(cx - u * 0.65f, cy - u * 0.65f);
                path.lineTo(cx + u * 0.65f, cy + u * 0.65f);
                path.moveTo(cx + u * 0.65f, cy - u * 0.65f);
                path.lineTo(cx - u * 0.65f, cy + u * 0.65f);
                canvas.drawPath(path, strokePaint);
            }
        }
    }
}
