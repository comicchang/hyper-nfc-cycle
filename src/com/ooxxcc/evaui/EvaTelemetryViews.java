package com.ooxxcc.evaui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Evangelion / NERV 控制室 9 类特色遥测自定义控件（零第三方依赖，纯 Framework Canvas/View）。
 *
 * <ul>
 *   <li>{@link HexFieldView}: 六角場 / A.T. Field 六边形蜂窝矩阵（点击 + 5 态高亮）；</li>
 *   <li>{@link SevenSegmentView}: 活動限界 / 矢量斜切 7 段 LED 数码管（完整 7 段倒角多边形 + 残影）；</li>
 *   <li>{@link SegmentedMeterView}: 分段发光块仪表 + 0/25/50/75/100 刻度尺 + 告警分区；</li>
 *   <li>{@link WaveformTraceView}: 双轨示波曲线 / 分段柱状图 + 坐标网格 + 红色虚线阈值线；</li>
 *   <li>{@link MagiTriadView}: MAGI 三节点共识拓扑矩阵（紧凑三单体架构 + 清晰总控总线与高对比共识徽标）；</li>
 *   <li>{@link AlertPlateView}: 上下 {@code >>>} 箭头封条 + 高对比双语警示牌 + 可选操作芯片；</li>
 *   <li>{@link SectorTableView}: 紧凑多列扇区状态表 + 对齐状态 LED；</li>
 *   <li>{@link TerminalLogView}: 网格底纹单宽诊断终端日志框；</li>
 *   <li>{@link TacticalSliderRow}: 带刻度槽、硬切角滑块与实时单宽读数的战术步进滑块。</li>
 * </ul>
 *
 * <p>所有控件在绘制时实时读取 {@code ui.p}，主题切换后 {@code invalidate()} 即整体换色。</p>
 */
public final class EvaTelemetryViews {

    private EvaTelemetryViews() {
    }

    /** 六角場蜂窝矩阵：行间错位六边形网格，支持点击回调与 0..4 五态高亮。 */
    public static final class HexFieldView extends View {
        public static final int STATE_OFF = 0;
        public static final int STATE_DIM = 1;
        public static final int STATE_NOMINAL = 2;
        public static final int STATE_WARN = 3;
        public static final int STATE_CRIT = 4;
        public static final int STATE_COUNT = 5;

        private final EvaUi ui;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int mCols;
        private final int mRows;
        private final int[] mState;
        private final String[] mLabel;
        private int mSelected = -1;
        private Consumer<Integer> mOnCellTap;

        public HexFieldView(EvaUi ui, int cols, int rows) {
            super(ui.ctx);
            this.ui = ui;
            mCols = Math.max(1, cols);
            mRows = Math.max(1, rows);
            mState = new int[mCols * mRows];
            mLabel = new String[mCols * mRows];
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1f, ui.dpf(1f)));
            textPaint.setTypeface(Typeface.MONOSPACE);
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        /** 设置指定索引格 5 态（0=熄灭 1=微亮 2=正常 3=告警 4=危急）。 */
        public HexFieldView setCellState(int index, int state) {
            if (index >= 0 && index < mState.length) {
                mState[index] = Math.max(0, Math.min(STATE_CRIT, state));
                invalidate();
            }
            return this;
        }

        /** 批量设置状态（长度不足补齐，超过截断）。 */
        public HexFieldView setCellStates(int... states) {
            for (int i = 0; i < mState.length && i < states.length; i++) {
                mState[i] = Math.max(0, Math.min(STATE_CRIT, states[i]));
            }
            invalidate();
            return this;
        }

        public HexFieldView setCellLabel(int index, String label) {
            if (index >= 0 && index < mLabel.length) {
                mLabel[index] = label;
                invalidate();
            }
            return this;
        }

        public int cellCount() {
            return mState.length;
        }

        public HexFieldView setSelected(int index) {
            mSelected = index;
            invalidate();
            return this;
        }

        public HexFieldView setOnCellTap(Consumer<Integer> onCellTap) {
            mOnCellTap = onCellTap;
            return this;
        }

        private float radiusForWidth(float w) {
            float maxR = ui.dpf(26f);
            float colFactor = (mCols + (mRows > 1 ? 0.5f : 0f)) * 1.73205f;
            float r = (w - ui.dpf(8f)) / Math.max(1f, colFactor);
            return Math.max(ui.dpf(10f), Math.min(maxR, r));
        }

        private float radiusForBounds(float w, float h) {
            float rW = radiusForWidth(w);
            float rowFactor = mRows * 1.5f + 0.5f;
            float rH = (h - ui.dpf(8f)) / Math.max(1f, rowFactor);
            return Math.max(ui.dpf(8f), Math.min(rW, rH));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = resolveSize(ui.dp(240), widthMeasureSpec);
            float r = radiusForWidth(w);
            int h = Math.round(mRows * r * 1.5f + r * 0.5f + ui.dpf(10f));
            setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                int idx = hitCell(ev.getX(), ev.getY());
                if (idx >= 0) {
                    setSelected(idx);
                    performClick();
                    if (mOnCellTap != null) {
                        mOnCellTap.accept(idx);
                    }
                }
            }
            return true;
        }

        private int hitCell(float x, float y) {
            float r = radiusForBounds(getWidth(), getHeight());
            float cellW = r * 1.73205f;
            float totalW = (mCols + (mRows > 1 ? 0.5f : 0f)) * cellW;
            float offX = (getWidth() - totalW) / 2f + cellW / 2f;
            float stepY = r * 1.5f;
            float totalH = mRows * stepY + r * 0.5f;
            float topY = (getHeight() - totalH) / 2f;
            for (int row = 0; row < mRows; row++) {
                float cy = topY + r + row * stepY;
                for (int col = 0; col < mCols; col++) {
                    float cx = offX + col * cellW + (row % 2 == 0 ? 0f : cellW / 2f);
                    float dx = x - cx;
                    float dy = y - cy;
                    if (dx * dx + dy * dy <= r * r * 0.85f) {
                        return row * mCols + col;
                    }
                }
            }
            return -1;
        }

        private int stateColor(int state) {
            switch (state) {
                case STATE_CRIT:
                    return ui.p.red;
                case STATE_WARN:
                    return ui.p.yellow;
                case STATE_NOMINAL:
                    return ui.p.green;
                case STATE_DIM:
                    return ui.p.blue;
                default:
                    return 0;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float r = radiusForBounds(getWidth(), getHeight());
            float cellW = r * 1.73205f;
            float totalW = (mCols + (mRows > 1 ? 0.5f : 0f)) * cellW;
            float offX = (getWidth() - totalW) / 2f + cellW / 2f;
            float stepY = r * 1.5f;
            float totalH = mRows * stepY + r * 0.5f;
            float offY = (getHeight() - totalH) / 2f;

            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            float baseStroke = Math.max(1f, ui.dpf(1f));
            stroke.setStrokeWidth(baseStroke);
            textPaint.setTextSize(Math.max(ui.dpf(8.5f), Math.min(ui.dpf(12f), r * 0.52f)));

            for (int row = 0; row < mRows; row++) {
                float cy = offY + r + row * stepY;
                for (int col = 0; col < mCols; col++) {
                    float cx = offX + col * cellW + (row % 2 == 0 ? 0f : cellW / 2f);
                    int idx = row * mCols + col;
                    int st = mState[idx];
                    int color = stateColor(st);
                    Path hex = hexPath(cx, cy, r - ui.dpf(1.5f));
                    if (st == STATE_OFF) {
                        fill.setColor(ui.p.surface);
                        canvas.drawPath(hex, fill);
                        stroke.setColor(ui.p.border);
                        canvas.drawPath(hex, stroke);
                    } else {
                        fill.setColor(EvaPalette.withAlpha(color, st == STATE_DIM ? 52 : 76));
                        canvas.drawPath(hex, fill);
                        stroke.setColor(st == STATE_DIM ? ui.p.borderBright : color);
                        canvas.drawPath(hex, stroke);
                    }
                    if (idx == mSelected && mSelected >= 0) {
                        fill.setColor(EvaPalette.withAlpha(ui.p.accent, 64));
                        canvas.drawPath(hex, fill);
                        stroke.setColor(ui.p.accent);
                        stroke.setStrokeWidth(Math.max(2f, ui.dpf(1.8f)));
                        canvas.drawPath(hex, stroke);
                        stroke.setStrokeWidth(baseStroke);
                    }
                    String label = mLabel[idx];
                    if (label != null && !label.isEmpty()) {
                        textPaint.setColor(st == STATE_OFF ? ui.p.muted : ui.p.text);
                        canvas.drawText(label, cx, cy + textPaint.getTextSize() * 0.36f, textPaint);
                    }
                }
            }
        }

        private Path hexPath(float cx, float cy, float r) {
            float hw = r * 0.866f;
            Path p = new Path();
            p.moveTo(cx, cy - r);
            p.lineTo(cx + hw, cy - r * 0.5f);
            p.lineTo(cx + hw, cy + r * 0.5f);
            p.lineTo(cx, cy + r);
            p.lineTo(cx - hw, cy + r * 0.5f);
            p.lineTo(cx - hw, cy - r * 0.5f);
            p.close();
            return p;
        }
    }

    /** 活動限界 / 矢量斜切 7 段 LED 数码管（完整 7 段倒角多边形 + 未亮残影）。 */
    public static final class SevenSegmentView extends View {
        private final EvaUi ui;
        private final Paint lit = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ghost = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String mValue = "00";
        private int mDigits = 2;
        private int mColor = 0;

        public SevenSegmentView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            lit.setStyle(Paint.Style.FILL);
            ghost.setStyle(Paint.Style.FILL);
        }

        /** 数码管位数（影响固有宽度）。 */
        public SevenSegmentView setDigits(int digits, String initial) {
            mDigits = Math.max(1, digits);
            setValue(initial != null ? initial : "");
            requestLayout();
            invalidate();
            return this;
        }

        /** 显示值；超出位数取右侧，未满位数左侧留空。 */
        public SevenSegmentView setValue(String value) {
            mValue = (value != null) ? value : "";
            invalidate();
            return this;
        }

        /** 点亮颜色（默认主题绿色）。 */
        public SevenSegmentView setColor(int color) {
            mColor = color;
            invalidate();
            return this;
        }

        public String value() {
            return mValue;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int digitW = ui.dp(28);
            int gap = ui.dp(6);
            int pad = ui.dp(8);
            int desiredW = mDigits * digitW + Math.max(0, mDigits - 1) * gap + pad * 2;
            int desiredH = ui.dp(48);
            int w = resolveSize(desiredW, widthMeasureSpec);
            int h = resolveSize(desiredH, heightMeasureSpec);
            setMeasuredDimension(w, h);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int on = mColor != 0 ? mColor : ui.p.green;
            lit.setColor(on);
            ghost.setColor(ui.p.segmentOff);

            float padX = ui.dpf(6f);
            float padY = ui.dpf(4f);
            float availW = Math.max(1f, getWidth() - padX * 2f);
            float availH = Math.max(1f, getHeight() - padY * 2f);

            // 保持经典 0.56 宽高比，不随 MATCH_PARENT 无限拉变形
            float dh = Math.min(availH, ui.dpf(52f));
            float dw = dh * 0.56f;
            float gap = dw * 0.24f;
            float totalW = mDigits * dw + Math.max(0, mDigits - 1) * gap;
            if (totalW > availW) {
                float scale = availW / totalW;
                dw *= scale;
                dh *= scale;
                gap *= scale;
                totalW = availW;
            }
            float startX = (getWidth() - totalW) / 2f;
            float startY = (getHeight() - dh) / 2f;

            String s = mValue.length() > mDigits ? mValue.substring(mValue.length() - mDigits) : mValue;
            int pad = mDigits - s.length();

            canvas.save();
            // 经典微前倾 6° 机械数码管姿态
            canvas.skew(-0.09f, 0f);
            float skewComp = (startY + dh * 0.5f) * 0.09f;
            for (int i = 0; i < mDigits; i++) {
                char c = (i >= pad) ? s.charAt(i - pad) : ' ';
                int mask = (c == ' ') ? 0 : EvaPalette.sevenSegmentMask(c);
                float x = startX + skewComp + i * (dw + gap);
                drawDigit(canvas, x, startY, dw, dh, mask);
            }
            canvas.restore();
        }

        private void drawHSeg(Canvas canvas, float x1, float x2, float cy, float th, boolean on) {
            float half = th * 0.5f;
            Path p = new Path();
            p.moveTo(x1, cy);
            p.lineTo(x1 + half, cy - half);
            p.lineTo(x2 - half, cy - half);
            p.lineTo(x2, cy);
            p.lineTo(x2 - half, cy + half);
            p.lineTo(x1 + half, cy + half);
            p.close();
            canvas.drawPath(p, on ? lit : ghost);
        }

        private void drawVSeg(Canvas canvas, float cx, float y1, float y2, float th, boolean on) {
            float half = th * 0.5f;
            Path p = new Path();
            p.moveTo(cx, y1);
            p.lineTo(cx + half, y1 + half);
            p.lineTo(cx + half, y2 - half);
            p.lineTo(cx, y2);
            p.lineTo(cx - half, y2 - half);
            p.lineTo(cx - half, y1 + half);
            p.close();
            canvas.drawPath(p, on ? lit : ghost);
        }

        private void drawDigit(Canvas canvas, float x, float y, float dw, float dh, int mask) {
            float th = Math.max(ui.dpf(2.4f), Math.min(dw * 0.19f, dh * 0.11f));
            float inset = th * 0.5f;
            float gap = Math.max(1f, th * 0.22f);
            float xL = x + inset;
            float xR = x + dw - inset;
            float yT = y + inset;
            float yM = y + dh * 0.5f;
            float yB = y + dh - inset;

            drawHSeg(canvas, xL + gap, xR - gap, yT, th, (mask & 1) != 0);         // a 顶
            drawVSeg(canvas, xR, yT + gap, yM - gap, th, (mask & 2) != 0);         // b 右上
            drawVSeg(canvas, xR, yM + gap, yB - gap, th, (mask & 4) != 0);         // c 右下
            drawHSeg(canvas, xL + gap, xR - gap, yB, th, (mask & 8) != 0);         // d 底
            drawVSeg(canvas, xL, yM + gap, yB - gap, th, (mask & 16) != 0);        // e 左下
            drawVSeg(canvas, xL, yT + gap, yM - gap, th, (mask & 32) != 0);        // f 左上
            drawHSeg(canvas, xL + gap, xR - gap, yM, th, (mask & 64) != 0);        // g 中
        }
    }

    /** 分段发光块仪表：N 段发光块 + 告警分区 + 完整可见的 0/25/50/75/100 刻度尺。 */
    public static final class SegmentedMeterView extends View {
        private final EvaUi ui;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float mRatio = 0f;
        private int mSegments = 12;
        private float mWarnAt = 0.66f;
        private float mCritAt = 0.88f;
        private String mEyebrow = "";
        private int mColor = 0;

        public SegmentedMeterView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            fill.setStyle(Paint.Style.FILL);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(Math.max(1f, ui.dpf(1f)));
            textPaint.setTypeface(Typeface.MONOSPACE);
        }

        public SegmentedMeterView setSegments(int segments) {
            mSegments = Math.max(4, segments);
            invalidate();
            return this;
        }

        public SegmentedMeterView setRatio(float ratio) {
            mRatio = Math.max(0f, Math.min(1f, ratio));
            invalidate();
            return this;
        }

        public SegmentedMeterView setZones(float warnAt, float critAt) {
            mWarnAt = warnAt;
            mCritAt = critAt;
            invalidate();
            return this;
        }

        public SegmentedMeterView setEyebrow(String eyebrow) {
            mEyebrow = eyebrow != null ? eyebrow : "";
            requestLayout();
            invalidate();
            return this;
        }

        public SegmentedMeterView setColor(int color) {
            mColor = color;
            invalidate();
            return this;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = resolveSize(ui.dp(200), widthMeasureSpec);
            int h = ui.dp(34) + (mEyebrow.isEmpty() ? 0 : ui.dp(15));
            setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float x = ui.dpf(2f);
            float y = ui.dpf(2f);
            float w = getWidth() - ui.dpf(4f);
            float scaleH = ui.dpf(15f);
            if (!mEyebrow.isEmpty()) {
                textPaint.setTextAlign(Paint.Align.LEFT);
                textPaint.setTextSize(ui.dpf(9.5f));
                textPaint.setColor(ui.p.muted);
                canvas.drawText(mEyebrow, x, y + ui.dpf(10f), textPaint);
                y += ui.dpf(15f);
            }

            float barH = Math.max(ui.dpf(10f), getHeight() - y - scaleH - ui.dpf(2f));
            float gap = ui.dpf(2.5f);
            float segW = Math.max(2f, (w - (mSegments - 1) * gap) / mSegments);
            float notch = Math.min(barH * 0.25f, segW * 0.35f);

            for (int i = 0; i < mSegments; i++) {
                float segRatio = (i + 1) / (float) mSegments;
                float sx = x + i * (segW + gap);
                float top = y;
                float bottom = y + barH;

                Path p = new Path();
                if (i == 0) {
                    p.moveTo(sx, top + notch);
                    p.lineTo(sx + notch, top);
                    p.lineTo(sx + segW, top);
                    p.lineTo(sx + segW, bottom);
                    p.lineTo(sx, bottom);
                } else if (i == mSegments - 1) {
                    p.moveTo(sx, top);
                    p.lineTo(sx + segW, top);
                    p.lineTo(sx + segW, bottom - notch);
                    p.lineTo(sx + segW - notch, bottom);
                    p.lineTo(sx, bottom);
                } else {
                    p.addRect(sx, top, sx + segW, bottom, Path.Direction.CW);
                }
                p.close();

                boolean lit = mRatio > 0f && segRatio <= mRatio + 1e-4f;
                int zone = EvaPalette.meterZone(segRatio, mWarnAt, mCritAt);
                if (!lit) {
                    // 未点亮段始终保持残影底色（仅危急段顶部保留 1.5dp 暗红警戒线提示区段）
                    fill.setColor(ui.p.segmentOff);
                    canvas.drawPath(p, fill);
                    if (zone == EvaPalette.ZONE_CRIT) {
                        fill.setColor(EvaPalette.withAlpha(ui.p.red, 95));
                        canvas.drawRect(sx, top, sx + segW, top + ui.dpf(1.5f), fill);
                    }
                } else if (mColor != 0 && zone == EvaPalette.ZONE_NOMINAL) {
                    fill.setColor(mColor);
                    canvas.drawPath(p, fill);
                } else {
                    fill.setColor(ui.p.zoneColor(zone));
                    canvas.drawPath(p, fill);
                }
            }

            // 底部刻度尺 0 / 25 / 50 / 75 / 100
            float ruleY = y + barH + ui.dpf(3f);
            linePaint.setColor(ui.p.border);
            canvas.drawLine(x, ruleY, x + w, ruleY, linePaint);
            textPaint.setTextSize(ui.dpf(8.5f));
            textPaint.setColor(ui.p.muted);
            String[] marks = {"0", "25", "50", "75", "100"};
            for (int i = 0; i < marks.length; i++) {
                float mx = x + w * (i / 4f);
                canvas.drawLine(mx, ruleY, mx, ruleY + ui.dpf(2.5f), linePaint);
                textPaint.setTextAlign(i == 0 ? Paint.Align.LEFT : i == 4 ? Paint.Align.RIGHT : Paint.Align.CENTER);
                canvas.drawText(marks[i], mx, ruleY + ui.dpf(11f), textPaint);
            }
        }
    }

    /** 双轨示波曲线 / 分段柱状图 + 坐标网格 + 红色虚线阈值框。 */
    public static final class WaveformTraceView extends View {
        public static final int MODE_LINE = 0;
        public static final int MODE_BAR = 1;

        private final EvaUi ui;
        private final Paint traceA = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint traceB = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thin = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int mMode = MODE_LINE;
        private float[] mSeriesA = new float[0];
        private float[] mSeriesB = new float[0];
        private float[] mBars = new float[0];
        private float mThreshold = -1f;
        private String mEyebrow = "";

        public WaveformTraceView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            traceA.setStyle(Paint.Style.STROKE);
            traceA.setStrokeWidth(Math.max(1.5f, ui.dpf(1.5f)));
            traceA.setStrokeCap(Paint.Cap.ROUND);
            traceB.set(traceA);
            traceB.setStrokeWidth(Math.max(1f, ui.dpf(1f)));
            thin.setStyle(Paint.Style.STROKE);
            thin.setStrokeWidth(1f);
            dash.setStyle(Paint.Style.STROKE);
            dash.setStrokeWidth(Math.max(1f, ui.dpf(1f)));
            dash.setPathEffect(new DashPathEffect(new float[]{ui.dpf(5f), ui.dpf(4f)}, 0f));
            textPaint.setTypeface(Typeface.MONOSPACE);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }

        public WaveformTraceView setMode(int mode) {
            mMode = (mode == MODE_BAR) ? MODE_BAR : MODE_LINE;
            invalidate();
            return this;
        }

        /** 双轨折线：两条 0..1 归一化曲线。 */
        public WaveformTraceView setSeries(float[] a, float[] b) {
            mSeriesA = a != null ? a : new float[0];
            mSeriesB = b != null ? b : new float[0];
            invalidate();
            return this;
        }

        /** 柱状图：0..1 归一化柱高。 */
        public WaveformTraceView setBars(float[] bars) {
            mBars = bars != null ? bars : new float[0];
            invalidate();
            return this;
        }

        public WaveformTraceView setThreshold(float ratio01) {
            mThreshold = ratio01;
            invalidate();
            return this;
        }

        public WaveformTraceView setEyebrow(String eyebrow) {
            mEyebrow = eyebrow != null ? eyebrow : "";
            requestLayout();
            invalidate();
            return this;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = resolveSize(ui.dp(200), widthMeasureSpec);
            int h = ui.dp(60) + (mEyebrow.isEmpty() ? 0 : ui.dp(15));
            setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float top = ui.dpf(2f);
            if (!mEyebrow.isEmpty()) {
                textPaint.setTextSize(ui.dpf(9.5f));
                textPaint.setColor(ui.p.muted);
                canvas.drawText(mEyebrow, ui.dpf(2f), top + ui.dpf(10f), textPaint);
                top += ui.dpf(15f);
            }
            float w = getWidth() - ui.dpf(4f);
            float h = Math.max(ui.dpf(24f), getHeight() - top - ui.dpf(4f));
            RectF plot = new RectF(ui.dpf(2f), top, ui.dpf(2f) + w, top + h);

            // 坐标网格
            thin.setColor(ui.p.gridLine);
            float gs = ui.dpf(16f);
            for (float gx = plot.left + gs; gx < plot.right; gx += gs) {
                canvas.drawLine(gx, plot.top, gx, plot.bottom, thin);
            }
            for (float gy = plot.top + gs; gy < plot.bottom; gy += gs) {
                canvas.drawLine(plot.left, gy, plot.right, gy, thin);
            }
            thin.setColor(ui.p.divider);
            canvas.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, thin);

            if (mMode == MODE_BAR) {
                if (mBars.length > 0) {
                    float slot = w / mBars.length;
                    for (int i = 0; i < mBars.length; i++) {
                        float v = Math.max(0f, Math.min(1f, mBars[i]));
                        float x0 = plot.left + i * slot + slot * 0.22f;
                        float x1 = plot.left + (i + 1) * slot - slot * 0.22f;
                        int zone = EvaPalette.meterZone(v, 0.66f, 0.88f);
                        traceA.setStyle(Paint.Style.FILL);
                        traceA.setColor(ui.p.zoneColor(zone));
                        canvas.drawRect(x0, plot.bottom - v * h, x1, plot.bottom, traceA);
                    }
                    traceA.setStyle(Paint.Style.STROKE);
                }
            } else {
                if (mSeriesA.length > 0 || mSeriesB.length > 0) {
                    traceA.setStyle(Paint.Style.STROKE);
                    traceA.setColor(ui.p.accent);
                    traceB.setColor(ui.p.cyan);
                    if (mSeriesA.length > 0) canvas.drawPath(buildTrace(mSeriesA, plot), traceA);
                    if (mSeriesB.length > 0) canvas.drawPath(buildTrace(mSeriesB, plot), traceB);
                }
            }

            if (mThreshold >= 0f && mThreshold <= 1f) {
                float ty = plot.bottom - mThreshold * h;
                dash.setColor(ui.p.red);
                canvas.drawLine(plot.left, ty, plot.right, ty, dash);
                textPaint.setTextSize(ui.dpf(8.5f));
                textPaint.setColor(ui.p.red);
                float labelY = (ty - ui.dpf(10f) >= plot.top)
                        ? (ty - ui.dpf(3f))
                        : (ty + ui.dpf(10f));
                canvas.drawText("THR " + Math.round(mThreshold * 100) + "%", plot.left + ui.dpf(3f), labelY, textPaint);
            }
        }

        private Path buildTrace(float[] vals, RectF plot) {
            Path p = new Path();
            if (vals.length == 1) {
                float v = Math.max(0f, Math.min(1f, vals[0]));
                float y = plot.bottom - v * plot.height();
                p.moveTo(plot.left, y);
                p.lineTo(plot.right, y);
                return p;
            }
            for (int i = 0; i < vals.length; i++) {
                float f = i / (float) (vals.length - 1);
                float v = Math.max(0f, Math.min(1f, vals[i]));
                float x = plot.left + f * plot.width();
                float y = plot.bottom - v * plot.height();
                if (i == 0) p.moveTo(x, y);
                else p.lineTo(x, y);
            }
            return p;
        }
    }

    /**
     * MAGI 三节点共识拓扑矩阵（NERV 三单体架构：顶部主单体 + 底部双翼单体 + 正交总线 + 高对比共识胶囊）。
     *
     * <p>点击任意单体可选配回调；无冗余空白，文字双行分区零重叠，高对比可读。</p>
     */
    public static final class MagiTriadView extends View {
        public static final int STATE_ONLINE = 0;
        public static final int STATE_DEGRADED = 1;
        public static final int STATE_OFFLINE = 2;

        private final EvaUi ui;
        private final Paint nodeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint nodeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentBar = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint busPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint metaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String[] mLabel = new String[3];
        private final int[] mState = new int[3];
        private final RectF[] mNodeRects = {new RectF(), new RectF(), new RectF()};
        private String mConsensus = "";
        private Consumer<Integer> mOnNodeTap;

        public MagiTriadView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            nodeFill.setStyle(Paint.Style.FILL);
            nodeStroke.setStyle(Paint.Style.STROKE);
            accentBar.setStyle(Paint.Style.FILL);
            busPaint.setStyle(Paint.Style.STROKE);
            busPaint.setStrokeCap(Paint.Cap.SQUARE);

            titlePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            titlePaint.setTextAlign(Paint.Align.LEFT);

            metaPaint.setTypeface(Typeface.MONOSPACE);
            metaPaint.setTextAlign(Paint.Align.LEFT);

            badgePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            badgePaint.setTextAlign(Paint.Align.CENTER);
        }

        public MagiTriadView setNode(int index, String label, int state) {
            if (index >= 0 && index < 3) {
                mLabel[index] = label;
                mState[index] = Math.max(0, Math.min(STATE_OFFLINE, state));
                invalidate();
            }
            return this;
        }

        public MagiTriadView setConsensus(String consensus) {
            mConsensus = consensus != null ? consensus : "";
            invalidate();
            return this;
        }

        public MagiTriadView setOnNodeTap(Consumer<Integer> onNodeTap) {
            mOnNodeTap = onNodeTap;
            return this;
        }

        private int stateColor(int state) {
            if (state == STATE_ONLINE) return ui.p.green;
            if (state == STATE_DEGRADED) return ui.p.yellow;
            return ui.p.red;
        }

        private static String stateTag(int state) {
            if (state == STATE_ONLINE) return "ONLINE";
            if (state == STATE_DEGRADED) return "WARN";
            return "OFFLINE";
        }

        private int consensusColor() {
            int on = 0;
            int off = 0;
            for (int st : mState) {
                if (st == STATE_ONLINE) on++;
                else if (st == STATE_OFFLINE) off++;
            }
            if (on == 3) return ui.p.green;
            if (off == 3) return ui.p.red;
            return ui.p.accent;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = resolveSize(ui.dp(260), widthMeasureSpec);
            int h = ui.dp(136);
            setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (mOnNodeTap != null && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                float x = ev.getX();
                float y = ev.getY();
                for (int i = 0; i < 3; i++) {
                    if (mNodeRects[i].contains(x, y)) {
                        performClick();
                        mOnNodeTap.accept(i);
                        return true;
                    }
                }
            }
            return super.onTouchEvent(ev);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            float padX = ui.dpf(4f);
            float padY = ui.dpf(4f);
            float cx = w * 0.5f;
            float gapX = ui.dpf(10f);
            float nodeH = ui.dpf(44f);
            float botNodeW = Math.max(ui.dpf(92f), (w - padX * 2f - gapX) * 0.5f);
            float topNodeW = Math.min(w - padX * 2f, Math.max(botNodeW * 1.12f, ui.dpf(148f)));

            float topY = padY;
            float botY = h - padY - nodeH;
            float hubY = (topY + nodeH + botY) * 0.5f;

            // 三个单体精确区域：0=顶中主单体，1=左下翼，2=右下翼
            mNodeRects[0].set(cx - topNodeW * 0.5f, topY, cx + topNodeW * 0.5f, topY + nodeH);
            mNodeRects[1].set(padX, botY, padX + botNodeW, botY + nodeH);
            mNodeRects[2].set(w - padX - botNodeW, botY, w - padX, botY + nodeH);

            // 共识中枢徽标尺寸（按文字宽度自适应，绝不溢出）
            String tag = mConsensus.isEmpty() ? "CONSENSUS" : mConsensus;
            badgePaint.setTextSize(ui.dpf(9.5f));
            float textW = badgePaint.measureText(tag);
            float badgeW = Math.max(ui.dpf(78f), Math.min(w * 0.48f, textW + ui.dpf(22f)));
            float badgeH = ui.dpf(22f);
            RectF hubRect = new RectF(cx - badgeW * 0.5f, hubY - badgeH * 0.5f,
                    cx + badgeW * 0.5f, hubY + badgeH * 0.5f);

            // 正交 PCB 汇流总线（每个节点按各自状态着色，结构利落无杂乱斜线）
            float busStroke = Math.max(1.5f, ui.dpf(1.4f));
            busPaint.setStrokeWidth(busStroke);

            // 上节点 -> 中枢
            busPaint.setColor(mState[0] == STATE_OFFLINE ? ui.p.border : EvaPalette.withAlpha(stateColor(mState[0]), 200));
            canvas.drawLine(cx, mNodeRects[0].bottom, cx, hubRect.top, busPaint);

            // 中枢 -> 左下节点（正交折线）
            float leftMidX = mNodeRects[1].centerX();
            busPaint.setColor(mState[1] == STATE_OFFLINE ? ui.p.border : EvaPalette.withAlpha(stateColor(mState[1]), 200));
            Path leftBus = new Path();
            leftBus.moveTo(hubRect.left, hubY);
            leftBus.lineTo(leftMidX, hubY);
            leftBus.lineTo(leftMidX, mNodeRects[1].top);
            canvas.drawPath(leftBus, busPaint);

            // 中枢 -> 右下节点（正交折线）
            float rightMidX = mNodeRects[2].centerX();
            busPaint.setColor(mState[2] == STATE_OFFLINE ? ui.p.border : EvaPalette.withAlpha(stateColor(mState[2]), 200));
            Path rightBus = new Path();
            rightBus.moveTo(hubRect.right, hubY);
            rightBus.lineTo(rightMidX, hubY);
            rightBus.lineTo(rightMidX, mNodeRects[2].top);
            canvas.drawPath(rightBus, busPaint);

            // 总线端点小方点
            float dotR = ui.dpf(2f);
            accentBar.setColor(stateColor(mState[0]));
            canvas.drawRect(cx - dotR, mNodeRects[0].bottom - dotR, cx + dotR, mNodeRects[0].bottom + dotR, accentBar);
            accentBar.setColor(stateColor(mState[1]));
            canvas.drawRect(leftMidX - dotR, mNodeRects[1].top - dotR, leftMidX + dotR, mNodeRects[1].top + dotR, accentBar);
            accentBar.setColor(stateColor(mState[2]));
            canvas.drawRect(rightMidX - dotR, mNodeRects[2].top - dotR, rightMidX + dotR, mNodeRects[2].top + dotR, accentBar);

            // 中央共识徽标：实心语义色底 + 高对比深色字（绝不出现黑底黑字）
            int cColor = consensusColor();
            Path hubPath = EvaDrawables.buildChamferPath(
                    hubRect.left, hubRect.top, hubRect.right, hubRect.bottom, ui.dpf(5f));
            nodeFill.setColor(cColor);
            canvas.drawPath(hubPath, nodeFill);
            badgePaint.setColor(ui.p.textOnAccent);
            Paint.FontMetrics fm = badgePaint.getFontMetrics();
            float badgeBaseline = hubY - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(tag, cx, badgeBaseline, badgePaint);

            // 渲染三个 MAGI 单体
            for (int i = 0; i < 3; i++) {
                drawMonolith(canvas, i, mNodeRects[i]);
            }
        }

        private void drawMonolith(Canvas canvas, int idx, RectF r) {
            int st = mState[idx];
            int color = stateColor(st);
            float cut = ui.dpf(6f);

            Path body = EvaDrawables.buildChamferPath(r.left, r.top, r.right, r.bottom, cut);
            nodeFill.setColor(st == STATE_ONLINE
                    ? EvaPalette.withAlpha(color, 26)
                    : (st == STATE_DEGRADED ? EvaPalette.withAlpha(color, 20) : ui.p.surface));
            canvas.drawPath(body, nodeFill);

            // 左侧 3dp 状态色竖条（裁剪在切角轮廓内）
            canvas.save();
            canvas.clipPath(body);
            accentBar.setColor(color);
            canvas.drawRect(r.left, r.top, r.left + ui.dpf(3.5f), r.bottom, accentBar);
            canvas.restore();

            nodeStroke.setColor(st == STATE_OFFLINE ? EvaPalette.withAlpha(color, 175) : color);
            nodeStroke.setStrokeWidth(Math.max(1.2f, ui.dpf(1.2f)));
            canvas.drawPath(body, nodeStroke);

            float textLeft = r.left + ui.dpf(9f);
            float textRight = r.right - ui.dpf(8f);

            // 第 1 行：编号 01/02/03（左） + 状态文字 ONLINE/WARN/OFFLINE（右）
            metaPaint.setTextSize(ui.dpf(8f));
            metaPaint.setTextAlign(Paint.Align.LEFT);
            metaPaint.setColor(ui.p.muted);
            float row1Y = r.top + ui.dpf(13f);
            canvas.drawText("0" + (idx + 1), textLeft, row1Y, metaPaint);

            metaPaint.setTextAlign(Paint.Align.RIGHT);
            metaPaint.setColor(color);
            canvas.drawText(stateTag(st), textRight, row1Y, metaPaint);

            // 第 2 行：节点主名称（左对齐，截断保护，绝不与角标碰撞）
            String label = (mLabel[idx] != null && !mLabel[idx].isEmpty()) ? mLabel[idx] : ("MAGI-" + (idx + 1));
            titlePaint.setTextSize(ui.dpf(11.5f));
            titlePaint.setColor(st == STATE_OFFLINE ? ui.p.muted : ui.p.text);
            float avail = Math.max(ui.dpf(20f), textRight - textLeft);
            String clipped = ellipsize(label, titlePaint, avail);
            canvas.drawText(clipped, textLeft, r.bottom - ui.dpf(9.5f), titlePaint);
        }

        private static String ellipsize(String s, Paint p, float maxW) {
            if (p.measureText(s) <= maxW) return s;
            int n = s.length();
            while (n > 1 && p.measureText(s, 0, n) + p.measureText("…") > maxW) {
                n--;
            }
            return s.substring(0, n) + "…";
        }
    }

    /** 上下 {@code >>>} 箭头封条 + 高对比双语警示牌 + 可选操作芯片。 */
    public static final class AlertPlateView extends LinearLayout {
        private final EvaUi ui;
        private final View mTopTape;
        private final View mBottomTape;
        private final LinearLayout mBody;
        private final TextView mTitle;
        private final TextView mSub;
        private TextView mAction;
        private boolean mDanger;

        public AlertPlateView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            setOrientation(VERTICAL);

            mTopTape = new View(ui.ctx);
            addView(mTopTape, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(6)));

            mBody = new LinearLayout(ui.ctx);
            mBody.setOrientation(VERTICAL);
            mBody.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
            // 注意：ui.mono 接受 sp 单位，不可传入 dpf() 导致二次缩放
            mTitle = ui.mono("WARNING // 注意", 12.5f, ui.p.red, true);
            mTitle.setGravity(Gravity.CENTER);
            mBody.addView(mTitle);
            mSub = ui.text("", 11f, ui.p.muted, false);
            mSub.setGravity(Gravity.CENTER);
            mSub.setPadding(0, ui.dp(3), 0, 0);
            mSub.setVisibility(GONE);
            mBody.addView(mSub);
            addView(mBody);

            mBottomTape = new View(ui.ctx);
            addView(mBottomTape, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(6)));
            updateTone();
        }

        private void updateTone() {
            int tone = mDanger ? ui.p.red : ui.p.accent;
            int tint = mDanger ? ui.p.redSoft : ui.p.accentSoft;
            mTitle.setTextColor(tone);
            Drawable chevron = new EvaDrawables.ChevronTapeDrawable(tone, ui.p.ink, ui.dpf(12f));
            mTopTape.setBackground(chevron);
            mBottomTape.setBackground(new EvaDrawables.ChevronTapeDrawable(tone, ui.p.ink, ui.dpf(12f)));
            setBackground(ui.chamfer(tint, tone, ui.p.cutDp, true, 0));
        }

        /** 危险模式（红色警示）或普通强调模式。 */
        public AlertPlateView setDanger(boolean danger) {
            mDanger = danger;
            updateTone();
            return this;
        }

        public AlertPlateView setPlateTitle(String title) {
            mTitle.setText(title);
            return this;
        }

        public AlertPlateView setPlateSubtitle(String sub) {
            mSub.setText(sub);
            mSub.setVisibility(sub != null && !sub.isEmpty() ? VISIBLE : GONE);
            return this;
        }

        /** 添加可选操作芯片（位于主体内、下封条上方），返回芯片供设置点击与文字。 */
        public TextView addActionChip(String label) {
            if (mAction != null) {
                mBody.removeView(mAction);
            }
            mAction = ui.chip(label, ui.p.surface, ui.p.text, ui.p.borderBright);
            mAction.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            lp.topMargin = ui.dp(7);
            mBody.addView(mAction, lp);
            return mAction;
        }
    }

    /** 紧凑多列扇区状态表 + 对齐方形状态 LED。 */
    public static final class SectorTableView extends LinearLayout {
        private final EvaUi ui;
        private String[] mColumns = new String[0];
        private final List<Integer> mRowColors = new ArrayList<>();
        private final List<String[]> mRowCells = new ArrayList<>();

        public SectorTableView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            setOrientation(VERTICAL);
            setBackground(ui.chamfer(ui.p.card, ui.p.border, ui.p.cutDp, true, 0));
            setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        }

        public SectorTableView setColumns(String... columns) {
            mColumns = columns != null ? columns : new String[0];
            rebuild();
            return this;
        }

        /** 追加一行：cells 数量与表头对齐，led 为状态色（0 = 默认边框灰）。 */
        public SectorTableView addRow(int led, String... cells) {
            mRowColors.add(led);
            mRowCells.add(cells != null ? cells : new String[0]);
            rebuild();
            return this;
        }

        public void clearRows() {
            mRowColors.clear();
            mRowCells.clear();
            rebuild();
        }

        private void rebuild() {
            removeAllViews();
            int ledSlotW = ui.dp(18);
            if (mColumns.length > 0) {
                LinearLayout head = new LinearLayout(ui.ctx);
                head.setOrientation(HORIZONTAL);
                head.setGravity(Gravity.CENTER_VERTICAL);
                head.setPadding(0, 0, 0, ui.dp(5));
                TextView led = ui.mono("◆", 9.5f, ui.p.borderBright, true);
                led.setGravity(Gravity.CENTER);
                head.addView(led, new LinearLayout.LayoutParams(ledSlotW, ViewGroup.LayoutParams.WRAP_CONTENT));
                for (String c : mColumns) {
                    TextView tv = ui.mono(c, 9.5f, ui.p.accent, true);
                    tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    head.addView(tv, colLp());
                }
                addView(head);
                View hSep = new View(ui.ctx);
                hSep.setBackgroundColor(ui.p.border);
                addView(hSep, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, ui.dp(1))));
            }
            for (int i = 0; i < mRowCells.size(); i++) {
                String[] cells = mRowCells.get(i);
                int ledColor = mRowColors.get(i);
                LinearLayout row = new LinearLayout(ui.ctx);
                row.setOrientation(HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                LinearLayout ledWrap = new LinearLayout(ui.ctx);
                ledWrap.setGravity(Gravity.CENTER);
                View ledV = new View(ui.ctx);
                ledV.setBackground(new SquareLed(ledColor != 0 ? ledColor : ui.p.border, ui.dp(2)));
                ledWrap.addView(ledV, new LinearLayout.LayoutParams(ui.dp(8), ui.dp(8)));
                row.addView(ledWrap, new LinearLayout.LayoutParams(ledSlotW, ViewGroup.LayoutParams.WRAP_CONTENT));

                int colCount = Math.max(mColumns.length, cells.length);
                for (int c = 0; c < colCount; c++) {
                    String cell = c < cells.length ? cells[c] : "";
                    int textColor = (c == colCount - 1 && ledColor != 0) ? ledColor : ui.p.text;
                    TextView tv = ui.mono(cell, 10f, textColor, c == colCount - 1);
                    tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    tv.setPadding(0, ui.dp(5), 0, ui.dp(5));
                    row.addView(tv, colLp());
                }
                addView(row);
                if (i < mRowCells.size() - 1) {
                    View sep = new View(ui.ctx);
                    sep.setBackgroundColor(ui.p.divider);
                    addView(sep, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, ui.dp(1))));
                }
            }
        }

        private LinearLayout.LayoutParams colLp() {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = ui.dp(6);
            return lp;
        }
    }

    private static final class SquareLed extends Drawable {
        private final int color;
        private final float cut;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        SquareLed(int color, float cut) {
            this.color = color;
            this.cut = cut;
            fill.setStyle(Paint.Style.FILL);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            fill.setColor(color);
            Path p = EvaDrawables.buildChamferPath(b.left, b.top, b.right, b.bottom, Math.min(cut, b.width() * 0.35f));
            canvas.drawPath(p, fill);
        }

        @Override
        public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fill.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }

    /** 网格底纹单宽诊断终端日志框（环缓冲，行高与容器尺寸精确对齐）。 */
    public static final class TerminalLogView extends View {
        private final EvaUi ui;
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<String> mLines = new ArrayList<>();
        private int mMaxLines = 6;

        public TerminalLogView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            textPaint.setTypeface(Typeface.MONOSPACE);
            textPaint.setTextSize(ui.dpf(10f));
            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setStrokeWidth(1f);
            setBackground(ui.chamfer(ui.p.surface, ui.p.border, 4));
        }

        public TerminalLogView setMaxLines(int max) {
            mMaxLines = Math.max(1, max);
            trim();
            requestLayout();
            invalidate();
            return this;
        }

        public TerminalLogView append(String line) {
            if (line != null) {
                mLines.add(line);
                trim();
                invalidate();
            }
            return this;
        }

        public TerminalLogView setLines(List<String> lines) {
            mLines.clear();
            if (lines != null) {
                mLines.addAll(lines);
            }
            trim();
            invalidate();
            return this;
        }

        public List<String> lines() {
            return new ArrayList<>(mLines);
        }

        private void trim() {
            while (mLines.size() > mMaxLines) {
                mLines.remove(0);
            }
        }

        private float lineHeight() {
            return textPaint.getTextSize() * 1.5f;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = resolveSize(ui.dp(200), widthMeasureSpec);
            int h = Math.round(lineHeight() * mMaxLines + ui.dpf(14f));
            setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float padX = ui.dpf(8f);
            float padY = ui.dpf(7f);
            float fs = textPaint.getTextSize();
            float lh = lineHeight();

            canvas.save();
            canvas.clipRect(padX, padY, getWidth() - padX, getHeight() - padY);

            gridPaint.setColor(EvaPalette.withAlpha(ui.p.gridLine, 110));
            for (int i = 1; i < mMaxLines; i++) {
                float gy = padY + i * lh;
                canvas.drawLine(padX, gy, getWidth() - padX, gy, gridPaint);
            }

            int start = Math.max(0, mLines.size() - mMaxLines);
            for (int i = 0; i < mMaxLines; i++) {
                int li = start + i;
                if (li >= mLines.size()) break;
                String line = mLines.get(li);
                float y = padY + i * lh + fs * 1.05f;
                if (line.contains("[CRIT]") || line.contains("[ERR]")) {
                    textPaint.setColor(ui.p.red);
                } else if (line.contains("[WARN]")) {
                    textPaint.setColor(ui.p.yellow);
                } else {
                    textPaint.setColor(ui.p.text);
                }
                canvas.drawText(line, padX, y, textPaint);
            }
            canvas.restore();
        }
    }

    /** 战术步进滑块：刻度槽 + 进度填充 + 硬切角滑块 + 实时单宽读数。 */
    public static final class TacticalSliderRow extends LinearLayout {
        private final EvaUi ui;
        private final TextView mReadout;
        private final TrackView mTrack;
        private int mMin = 0;
        private int mMax = 10;
        private int mStep = 1;
        private int mValue = 0;
        private Consumer<Integer> mOnChange;
        private final float mThumbW;
        private final float mThumbH;

        public TacticalSliderRow(EvaUi ui, String title) {
            super(ui.ctx);
            this.ui = ui;
            setOrientation(VERTICAL);

            LinearLayout head = new LinearLayout(ui.ctx);
            head.setOrientation(HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(0, ui.dp(4), 0, ui.dp(4));
            head.addView(ui.text(title, 12.5f, ui.p.text, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            mReadout = ui.mono("", 11.5f, ui.p.accent, true);
            head.addView(mReadout);
            addView(head);

            mThumbW = ui.dp(18);
            mThumbH = ui.dp(12);
            mTrack = buildTrack();
            addView(mTrack);
        }

        private TrackView buildTrack() {
            TrackView tr = new TrackView(ui.ctx);
            tr.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(26)));
            tr.setOnTouchListener((v, ev) -> onTrackTouch(v, ev));
            return tr;
        }

        private boolean onTrackTouch(View v, MotionEvent ev) {
            int action = ev.getActionMasked();
            ViewParent parent = v.getParent();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                float slotLeft = ui.dpf(2f) + mThumbW / 2f;
                float usable = Math.max(1f, v.getWidth() - ui.dpf(4f) - mThumbW);
                float frac = Math.max(0f, Math.min(1f, (ev.getX() - slotLeft) / usable));
                int steps = Math.max(1, (mMax - mMin) / Math.max(1, mStep));
                int idx = Math.round(frac * steps);
                setValue(mMin + idx * mStep, true);
                return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }

        /** 数值范围与步进。 */
        public TacticalSliderRow setRange(int min, int max, int step) {
            mMin = min;
            mMax = Math.max(min + Math.max(1, step), max);
            mStep = Math.max(1, step);
            mTrack.invalidate();
            return this;
        }

        public TacticalSliderRow setValue(int value) {
            return setValue(value, false);
        }

        public TacticalSliderRow setValue(int value, boolean notify) {
            int v = Math.max(mMin, Math.min(mMax, value));
            if (mStep > 1) {
                v = mMin + Math.round((v - mMin) / (float) mStep) * mStep;
            }
            if (v != mValue) {
                mValue = v;
                mTrack.invalidate();
            }
            updateReadout();
            if (notify && mOnChange != null) {
                mOnChange.accept(mValue);
            }
            return this;
        }

        public int value() {
            return mValue;
        }

        public TacticalSliderRow setOnChange(Consumer<Integer> onChange) {
            mOnChange = onChange;
            return this;
        }

        public TacticalSliderRow updateReadout() {
            if (mReadout != null) {
                mReadout.setText(String.valueOf(mValue));
            }
            return this;
        }

        private final class TrackView extends View {
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

            TrackView(Context ctx) {
                super(ctx);
                fill.setStyle(Paint.Style.FILL);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeWidth(Math.max(1f, ui.dpf(1f)));
                tickPaint.setStyle(Paint.Style.STROKE);
                tickPaint.setStrokeWidth(Math.max(1f, ui.dpf(1f)));
            }

            @Override
            protected void onDraw(Canvas canvas) {
                float w = getWidth();
                float h = getHeight();
                float slotLeft = ui.dpf(2f) + mThumbW / 2f;
                float usable = Math.max(1f, w - ui.dpf(4f) - mThumbW);
                int steps = Math.max(1, (mMax - mMin) / Math.max(1, mStep));
                float slot = usable / steps;
                float top = h * 0.5f - mThumbH * 0.5f;
                float bot = h * 0.5f + mThumbH * 0.5f;

                // 刻度底槽
                fill.setColor(ui.p.surface);
                Path slotP = EvaDrawables.buildChamferPath(slotLeft, top, slotLeft + usable, bot, ui.dpf(3f));
                canvas.drawPath(slotP, fill);

                // 激活进度段
                int idx = Math.max(0, Math.min(steps, (mValue - mMin) / Math.max(1, mStep)));
                float thumbCenterX = slotLeft + idx * slot;
                if (thumbCenterX > slotLeft + 1f) {
                    fill.setColor(EvaPalette.withAlpha(ui.p.accent, 95));
                    Path activeP = EvaDrawables.buildChamferPath(slotLeft, top, thumbCenterX, bot, ui.dpf(3f));
                    canvas.drawPath(activeP, fill);
                }

                stroke.setColor(ui.p.border);
                canvas.drawPath(slotP, stroke);

                // 刻度线（步数过多时抽样绘制，避免密成一团）
                tickPaint.setColor(ui.p.borderBright);
                int tickStride = steps > 12 ? Math.max(1, steps / 10) : 1;
                for (int i = 0; i <= steps; i += tickStride) {
                    float tx = slotLeft + i * slot;
                    canvas.drawLine(tx, top - ui.dpf(2f), tx, top, tickPaint);
                    canvas.drawLine(tx, bot, tx, bot + ui.dpf(2f), tickPaint);
                }

                // 滑块
                float sx = thumbCenterX - mThumbW * 0.5f;
                float syTop = ui.dpf(2f);
                float syBot = h - ui.dpf(2f);
                fill.setColor(ui.p.accent);
                stroke.setColor(ui.p.borderBright);
                Path thumb = EvaDrawables.buildChamferPath(sx, syTop, sx + mThumbW, syBot, ui.dpf(3.5f));
                canvas.drawPath(thumb, fill);
                canvas.drawPath(thumb, stroke);
            }
        }
    }
}
