package com.ooxxcc.evaui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Evangelion / NERV 矢量几何 Drawable 集合（对齐 ff.bio/ui/evangelion：Flat, saturated, thick, boxed）：
 *
 * <ul>
 *   <li>{@link ChamferDrawable}: 纯直角粗框（cutPx=0）或可选切角面板 + 左侧状态竖条；</li>
 *   <li>{@link TacticalGridDrawable}: 直角面板 + 内部坐标网格暗纹；</li>
 *   <li>{@link SizedChamferDrawable}: 带固有宽高的直角块（用于原版方框开关）；</li>
 *   <li>{@link HazardStripeDrawable}: 62° 陡斜 NERV 警戒条纹（#eaa626 / #47190d + 上下橙框线）；</li>
 *   <li>{@link ChevronTapeDrawable}: >>> 方向箭头紧急隔离带。</li>
 * </ul>
 */
public final class EvaDrawables {

    private EvaDrawables() {
    }

    static Path buildChamferPath(float left, float top, float right, float bottom, float cut) {
        Path p = new Path();
        if (cut <= 0.5f) {
            p.addRect(left, top, right, bottom, Path.Direction.CW);
            return p;
        }
        p.moveTo(left + cut, top);
        p.lineTo(right - cut, top);
        p.lineTo(right, top + cut);
        p.lineTo(right, bottom - cut);
        p.lineTo(right - cut, bottom);
        p.lineTo(left + cut, bottom);
        p.lineTo(left, bottom - cut);
        p.lineTo(left, top + cut);
        p.close();
        return p;
    }

    static void drawReticleBrackets(Canvas canvas, Paint paint, float l, float t, float r, float b, float len) {
        if (len <= 1f) return;
        canvas.drawLine(l, t, l + len, t, paint);
        canvas.drawLine(l, t, l, t + len, paint);
        canvas.drawLine(r - len, t, r, t, paint);
        canvas.drawLine(r, t, r, t + len, paint);
        canvas.drawLine(l, b - len, l, b, paint);
        canvas.drawLine(l, b, l + len, b, paint);
        canvas.drawLine(r - len, b, r, b, paint);
        canvas.drawLine(r, b - len, r, b, paint);
    }

    /** 粗实线方框 / 可选切角面板（cutPx == 0 时为官方 0px 纯直角 boxed 风格）。 */
    public static class ChamferDrawable extends Drawable {
        final int fillColor;
        final int strokeColor;
        final float strokeWidth;
        final float cutPx;
        final int bracketColor;
        final float bracketLen;
        final int leftBarColor;
        final float leftBarWidth;
        final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint bracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public ChamferDrawable(
                int fillColor,
                int strokeColor,
                float strokeWidth,
                float cutPx,
                int bracketColor,
                float bracketLen,
                int leftBarColor,
                float leftBarWidth) {
            this.fillColor = fillColor;
            this.strokeColor = strokeColor;
            this.strokeWidth = strokeWidth;
            this.cutPx = cutPx;
            this.bracketColor = bracketColor;
            this.bracketLen = bracketLen;
            this.leftBarColor = leftBarColor;
            this.leftBarWidth = leftBarWidth;

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);

            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setColor(strokeColor);
            strokePaint.setStrokeWidth(strokeWidth);
            strokePaint.setStrokeJoin(Paint.Join.MITER);

            bracketPaint.setStyle(Paint.Style.STROKE);
            bracketPaint.setColor(bracketColor);
            bracketPaint.setStrokeWidth(Math.max(1.5f, strokeWidth * 1.4f));

            barPaint.setStyle(Paint.Style.FILL);
            barPaint.setColor(leftBarColor);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;

            float half = strokeWidth / 2f;
            float l = b.left + half;
            float t = b.top + half;
            float r = b.right - half;
            float bm = b.bottom - half;
            float c = Math.min(cutPx, Math.min(r - l, bm - t) * 0.42f);

            Path path = buildChamferPath(l, t, r, bm, c);

            if (fillColor != 0) {
                canvas.drawPath(path, fillPaint);
            }

            if (leftBarColor != 0 && leftBarWidth > 0f) {
                canvas.save();
                canvas.clipPath(path);
                canvas.drawRect(b.left, b.top, b.left + leftBarWidth, b.bottom, barPaint);
                canvas.restore();
            }

            if (strokeColor != 0 && strokeWidth > 0f) {
                canvas.drawPath(path, strokePaint);
            }

            if (bracketColor != 0 && bracketLen > 1f) {
                float len = Math.min(bracketLen, Math.min(r - l, bm - t) * 0.25f);
                drawReticleBrackets(canvas, bracketPaint, l, t, r, bm, len);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            strokePaint.setAlpha(alpha);
            bracketPaint.setAlpha(alpha);
            barPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            strokePaint.setColorFilter(colorFilter);
            bracketPaint.setColorFilter(colorFilter);
            barPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** 带示波器暗纹坐标网格的直角控制台面板。 */
    public static final class TacticalGridDrawable extends ChamferDrawable {
        private final float gridStepPx;
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public TacticalGridDrawable(
                int fillColor,
                int strokeColor,
                int gridColor,
                float gridStepPx,
                float strokeWidth,
                float cutPx,
                int bracketColor,
                float bracketLen,
                int leftBarColor,
                float leftBarWidth) {
            super(fillColor, strokeColor, strokeWidth, cutPx, bracketColor, bracketLen, leftBarColor, leftBarWidth);
            this.gridStepPx = Math.max(8f, gridStepPx);
            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setColor(gridColor);
            gridPaint.setStrokeWidth(1f);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;

            float half = strokeWidth / 2f;
            float l = b.left + half;
            float t = b.top + half;
            float r = b.right - half;
            float bm = b.bottom - half;
            float c = Math.min(cutPx, Math.min(r - l, bm - t) * 0.42f);
            Path path = buildChamferPath(l, t, r, bm, c);

            if (fillColor != 0) {
                canvas.drawPath(path, fillPaint);
            }

            canvas.save();
            canvas.clipPath(path);
            for (float x = b.left + gridStepPx; x < b.right; x += gridStepPx) {
                canvas.drawLine(x, b.top, x, b.bottom, gridPaint);
            }
            for (float y = b.top + gridStepPx; y < b.bottom; y += gridStepPx) {
                canvas.drawLine(b.left, y, b.right, y, gridPaint);
            }
            if (leftBarColor != 0 && leftBarWidth > 0f) {
                canvas.drawRect(b.left, b.top, b.left + leftBarWidth, b.bottom, barPaint);
            }
            canvas.restore();

            if (strokeColor != 0 && strokeWidth > 0f) {
                canvas.drawPath(path, strokePaint);
            }
        }
    }

    /** 带固有宽高的方框 Drawable（用于原版 0px 机械开关轨道与方块滑块）。 */
    public static final class SizedChamferDrawable extends ChamferDrawable {
        private final int intrinsicW;
        private final int intrinsicH;

        public SizedChamferDrawable(
                int fillColor, int strokeColor, float strokeWidth, float cutPx, int w, int h) {
            super(fillColor, strokeColor, strokeWidth, cutPx, 0, 0f, 0, 0f);
            this.intrinsicW = w;
            this.intrinsicH = h;
        }

        @Override
        public int getIntrinsicWidth() {
            return intrinsicW;
        }

        @Override
        public int getIntrinsicHeight() {
            return intrinsicH;
        }
    }

    /**
     * 62° 陡斜 NERV 警戒条纹 Drawable（对齐 evangelion-hex-field.css 的 -62deg #eaa626 / #47190d），
     * 带上下 1.5px 亮橙边界线。
     */
    public static final class HazardStripeDrawable extends Drawable {
        private final int colorA;
        private final int colorB;
        private final float stripeWidth;
        private final Paint paintA = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintB = new Paint(Paint.ANTI_ALIAS_FLAG);

        public HazardStripeDrawable(int colorA, int colorB, float stripeWidth) {
            this.colorA = colorA;
            this.colorB = colorB;
            this.stripeWidth = Math.max(5f, stripeWidth);
            paintA.setColor(colorA);
            paintA.setStyle(Paint.Style.FILL);
            paintB.setColor(colorB);
            paintB.setStyle(Paint.Style.FILL);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            canvas.save();
            canvas.clipRect(b);
            canvas.drawRect(b, paintB);

            float h = b.height();
            // tan(28°) ≈ 0.532 -> 62° 陡斜条纹，比 45° 更紧凑锐利，还原原版警戒带节奏
            float slant = h * 0.532f;
            float step = stripeWidth * 2f;
            Path stripe = new Path();
            for (float x = b.left - slant - step; x < b.right + slant + step; x += step) {
                stripe.reset();
                stripe.moveTo(x, b.bottom);
                stripe.lineTo(x + stripeWidth, b.bottom);
                stripe.lineTo(x + stripeWidth + slant, b.top);
                stripe.lineTo(x + slant, b.top);
                stripe.close();
                canvas.drawPath(stripe, paintA);
            }
            // 上下细亮边界线
            float edge = Math.max(1f, Math.min(2.5f, h * 0.10f));
            canvas.drawRect(b.left, b.top, b.right, b.top + edge, paintA);
            canvas.drawRect(b.left, b.bottom - edge, b.right, b.bottom, paintA);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paintA.setAlpha(alpha);
            paintB.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paintA.setColorFilter(colorFilter);
            paintB.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }

    /** >>> 方向箭头紧急隔离带。 */
    public static final class ChevronTapeDrawable extends Drawable {
        private final float pitchPx;
        private final Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public ChevronTapeDrawable(int fgColor, int bgColor, float pitchPx) {
            this.pitchPx = Math.max(10f, pitchPx);
            fgPaint.setColor(fgColor);
            fgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setColor(bgColor);
            bgPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            canvas.save();
            canvas.clipRect(b);
            canvas.drawRect(b, bgPaint);

            float h = b.height();
            float midY = b.top + h * 0.5f;
            float tip = Math.min(h * 0.55f, pitchPx * 0.48f);
            float arm = pitchPx * 0.45f;
            Path p = new Path();
            for (float x = b.left - pitchPx; x < b.right + pitchPx; x += pitchPx) {
                p.reset();
                p.moveTo(x, b.top);
                p.lineTo(x + arm, b.top);
                p.lineTo(x + arm + tip, midY);
                p.lineTo(x + arm, b.bottom);
                p.lineTo(x, b.bottom);
                p.lineTo(x + tip, midY);
                p.close();
                canvas.drawPath(p, fgPaint);
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            fgPaint.setAlpha(alpha);
            bgPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fgPaint.setColorFilter(colorFilter);
            bgPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
}
