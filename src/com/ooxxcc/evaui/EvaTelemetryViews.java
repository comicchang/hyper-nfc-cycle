package com.ooxxcc.evaui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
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
 * Evangelion / NERV 控制室 9 类特色遥测自定义控件（严格对齐 ff.bio/ui/evangelion 原版美学与官方色板，
 * 零第三方依赖，纯 Framework Canvas/View）。
 *
 * <ul>
 *   <li>{@link HexFieldView}: 原版 A.T. FIELD 满铺蓝绿密网 + 炽橙/猩红能量团与辉光 + 上下 62° 警戒带血红铭牌；</li>
 *   <li>{@link MagiTriadView}: 原版 MAGI 三机决策屏（赛璐璐高饱和实色平涂块 + 竖排汉字裁决 + 粗橙边黑心管道 + 故障断线残段）；</li>
 *   <li>{@link SevenSegmentView}: 原版「活動限界まで」官方 56×100 倒角 7 段多边形数码管 + 可选红/黄光束机箱；</li>
 *   <li>{@link WaveformTraceView}: 原版 Harmonics 多股发光霓虹管束（蓝/品红/炽橙 + 薄荷青参考波 + 象牙白上下标尺轨与十字准星）；</li>
 *   <li>{@link AlertPlateView}: 原版双粗框实底警示牌 + 62° 警戒带 + 左右平顶 Emergency Hex 徽章；</li>
 *   <li>{@link SegmentedMeterView}: 0px 直角分段发光仪表 + 刻度尺；</li>
 *   <li>{@link SectorTableView}: 紧凑多列扇区表 + 实心反白状态牌；</li>
 *   <li>{@link TerminalLogView}: 暗纹诊断终端日志框；</li>
 *   <li>{@link TacticalSliderRow}: 0px 直角（EVA）/ 圆角（标准）步进滑块。</li>
 * </ul>
 */
public final class EvaTelemetryViews {

    private EvaTelemetryViews() {
    }

    /**
     * 原版 A.T. FIELD 六角場监视图（对齐 ff.bio/ui/evangelion `hex-field.tsx` + `FIELD_SKIN`）：
     * 满铺冷色蓝→青→绿六边形密网底盘 + 中央炽橙/猩红热核能量簇与径向辉光 + 上下 62° 警戒带与血红双框铭牌。
     */
    public static final class HexFieldView extends View {
        public static final int STATE_OFF = 0;
        public static final int STATE_DIM = 1;
        public static final int STATE_NOMINAL = 2;
        public static final int STATE_WARN = 3;
        public static final int STATE_CRIT = 4;
        public static final int STATE_COUNT = 5;

        private final EvaUi ui;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bloomPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rulerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint platePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int mCols;
        private final int mRows;
        private final int[] mState;
        private final String[] mLabel;
        private int mSelected = -1;
        private boolean mShowChrome = true;
        private String mPlateTitle = "A.T.FIELD";
        private Consumer<Integer> mOnCellTap;

        // 交互网格实际绘制几何缓存，供点击命中精准复用
        private float mStageL, mStageT, mStageR, mStageB;
        private float mHexR;
        private int mBgCols, mBgRows, mColOffset, mRowOffset;
        private float mOriginX, mOriginY;

        public HexFieldView(EvaUi ui, int cols, int rows) {
            super(ui.ctx);
            this.ui = ui;
            mCols = Math.max(1, cols);
            mRows = Math.max(1, rows);
            mState = new int[mCols * mRows];
            mLabel = new String[mCols * mRows];
            wirePaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStyle(Paint.Style.STROKE);
            fillPaint.setStyle(Paint.Style.FILL);
            bloomPaint.setStyle(Paint.Style.FILL);
            rulerPaint.setStyle(Paint.Style.STROKE);
            textPaint.setTypeface(Typeface.MONOSPACE);
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        public HexFieldView setCellState(int index, int state) {
            if (index >= 0 && index < mState.length) {
                mState[index] = Math.max(0, Math.min(STATE_CRIT, state));
                invalidate();
            }
            return this;
        }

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

        public HexFieldView setShowChrome(boolean showChrome) {
            mShowChrome = showChrome;
            requestLayout();
            invalidate();
            return this;
        }

        public HexFieldView setPlateTitle(String title) {
            mPlateTitle = title != null ? title : "";
            invalidate();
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

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = resolveSize(ui.dp(300), widthMeasureSpec);
            boolean chrome = mShowChrome && ui.isEva() && ui.p.themeMode == EvaPalette.THEME_ORIGINAL;
            int bandH = chrome ? ui.dp(22) + ui.dp(16) : 0;
            int stageH = Math.max(ui.dp(176), Math.min(ui.dp(228), Math.round(w * 0.54f)));
            setMeasuredDimension(w, resolveSize(stageH + bandH, heightMeasureSpec));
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
            if (mHexR <= 1f) return -1;
            float cellW = mHexR * 1.73205f;
            float stepY = mHexR * 1.5f;
            for (int r = 0; r < mRows; r++) {
                int gr = r + mRowOffset;
                float cy = mOriginY + gr * stepY;
                for (int c = 0; c < mCols; c++) {
                    int gc = c + mColOffset;
                    float cx = mOriginX + gc * cellW + ((gr & 1) == 0 ? 0f : cellW * 0.5f);
                    float dx = x - cx;
                    float dy = y - cy;
                    if (dx * dx + dy * dy <= mHexR * mHexR * 0.92f) {
                        return r * mCols + c;
                    }
                }
            }
            return -1;
        }

        private int cellFillColor(int state, boolean original, boolean modern, boolean mono) {
            if (mono) {
                switch (state) {
                    case STATE_CRIT: return 0xFAFFFFFF;
                    case STATE_WARN: return 0xF5F0F0F0;
                    case STATE_NOMINAL: return 0xC7969696;
                    case STATE_DIM: return 0x994E4E4E;
                    default: return 0;
                }
            }
            if (modern) {
                // 官方 FIELD_SKIN.modern: amber live -> vermilion -> deep crimson
                switch (state) {
                    case STATE_CRIT: return 0xF5E0361C;
                    case STATE_WARN: return 0xF5D5B465;
                    case STATE_NOMINAL: return 0xC7E0361C;
                    case STATE_DIM: return 0x8C7E1F10;
                    default: return 0;
                }
            }
            if (original || !ui.isEva()) {
                // 官方 FIELD_SKIN.original: 炽橙/深红热核能量团，与冷蓝绿密网形成强烈对撞
                switch (state) {
                    case STATE_CRIT: return 0xF2F2322C;    // breach hot: rgba(242,50,44,0.95)
                    case STATE_WARN: return 0xF0F4662A;    // operation hot: rgba(244,102,42,0.94)
                    case STATE_NOMINAL: return 0xB8BA3A1E; // operation mid: rgba(186,58,30,0.72)
                    case STATE_DIM: return 0x70601C12;     // operation low: rgba(96,28,18,0.44)
                    default: return 0;
                }
            }
            return 0;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            boolean original = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_ORIGINAL;
            boolean modern = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_MODERN;
            boolean mono = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_MONO;
            boolean chrome = mShowChrome && original;

            float topBandH = chrome ? ui.dpf(22f) : 0f;
            float botBandH = chrome ? ui.dpf(16f) : 0f;
            mStageL = 0f;
            mStageT = topBandH;
            mStageR = w;
            mStageB = h - botBandH;
            float stageW = mStageR - mStageL;
            float stageH = Math.max(ui.dpf(60f), mStageB - mStageT);

            // 1. 舞台底色（原版对角蓝紫→青黑→暗墨绿渐变，Modern=#18181b，Mono=#171717）
            if (original) {
                bgPaint.setShader(new LinearGradient(
                        mStageL, mStageT, mStageR, mStageB,
                        new int[]{0xFF08051A, 0xFF04080B, 0xFF051408},
                        new float[]{0f, 0.52f, 1f},
                        Shader.TileMode.CLAMP));
            } else if (modern) {
                bgPaint.setShader(null);
                bgPaint.setColor(0xFF18181B);
            } else if (mono) {
                bgPaint.setShader(null);
                bgPaint.setColor(0xFF171717);
            } else {
                bgPaint.setShader(null);
                bgPaint.setColor(ui.p.surface);
            }
            canvas.drawRect(mStageL, mStageT, mStageR, mStageB, bgPaint);

            // 2. 计算满铺高密六边形蜂窝（保证至少比交互网格多出 2~3 圈背景密网）
            int targetCols = Math.max(mCols + 4, 11);
            float rByW = stageW / ((targetCols + 0.5f) * 1.73205f);
            float rByH = stageH / (Math.max(mRows + 2, 5) * 1.5f + 0.5f);
            mHexR = Math.max(ui.dpf(13f), Math.min(ui.dpf(22f), Math.min(rByW, rByH)));
            float cellW = mHexR * 1.73205f;
            float stepY = mHexR * 1.5f;

            mBgCols = (int) Math.ceil(stageW / cellW) + 2;
            mBgRows = (int) Math.ceil(stageH / stepY) + 2;
            mColOffset = Math.max(0, (mBgCols - mCols) / 2);
            mRowOffset = Math.max(0, (mBgRows - mRows) / 2);

            // 让交互区精准居中于舞台中央
            float activeCenterX = (mColOffset + (mCols - 1) * 0.5f) * cellW + ((mRowOffset & 1) == 0 ? 0f : cellW * 0.25f);
            float activeCenterY = (mRowOffset + (mRows - 1) * 0.5f) * stepY;
            mOriginX = (mStageL + mStageR) * 0.5f - activeCenterX;
            mOriginY = (mStageT + mStageB) * 0.5f - activeCenterY;

            canvas.save();
            canvas.clipRect(mStageL, mStageT, mStageR, mStageB);

            // 3. 能量团径向辉光（原版 bloomOperation / bloomBreach）
            boolean hasCrit = false;
            int activeCount = 0;
            float sumX = 0f, sumY = 0f;
            for (int r = 0; r < mRows; r++) {
                int gr = r + mRowOffset;
                float cy = mOriginY + gr * stepY;
                for (int c = 0; c < mCols; c++) {
                    int st = mState[r * mCols + c];
                    if (st != STATE_OFF) {
                        int gc = c + mColOffset;
                        float cx = mOriginX + gc * cellW + ((gr & 1) == 0 ? 0f : cellW * 0.5f);
                        sumX += cx;
                        sumY += cy;
                        activeCount++;
                        if (st == STATE_CRIT) hasCrit = true;
                    }
                }
            }
            if (activeCount > 0 && !mono) {
                float bx = sumX / activeCount;
                float by = sumY / activeCount;
                float br = Math.max(stageW, stageH) * 0.42f;
                int coreColor = hasCrit
                        ? (original ? 0x52EB2A22 : 0x33E0361C)
                        : (original ? 0x48F46C2A : 0x26D5B465);
                bloomPaint.setShader(new RadialGradient(bx, by, br, coreColor, 0x00000000, Shader.TileMode.CLAMP));
                canvas.drawRect(mStageL, mStageT, mStageR, mStageB, bloomPaint);
                bloomPaint.setShader(null);
            }

            // 4. 满铺冷色背景六边形线网（Original: 电蓝->钢青->磷绿 渐变；Modern: EVA蓝；Mono: 灰）
            wirePaint.setStrokeWidth(Math.max(1f, ui.dpf(original ? 1.15f : 1f)));
            if (original) {
                wirePaint.setShader(new LinearGradient(
                        mStageL, mStageT, mStageR, mStageT,
                        new int[]{0xC02F3AC2, 0xC01F6192, 0xC01E8E62, 0xC02AC448},
                        new float[]{0f, 0.34f, 0.68f, 1f},
                        Shader.TileMode.CLAMP));
            } else if (modern) {
                wirePaint.setShader(new LinearGradient(
                        mStageL, mStageT, mStageR, mStageT,
                        new int[]{0x905A69C4, 0x903F4A8F, 0x90353F7A},
                        null, Shader.TileMode.CLAMP));
            } else if (mono) {
                wirePaint.setShader(null);
                wirePaint.setColor(0xB06A6A6A);
            } else {
                wirePaint.setShader(null);
                wirePaint.setColor(ui.p.border);
            }

            for (int gr = -1; gr <= mBgRows; gr++) {
                float cy = mOriginY + gr * stepY;
                if (cy + mHexR < mStageT || cy - mHexR > mStageB) continue;
                for (int gc = -1; gc <= mBgCols; gc++) {
                    float cx = mOriginX + gc * cellW + ((gr & 1) == 0 ? 0f : cellW * 0.5f);
                    if (cx + mHexR < mStageL || cx - mHexR > mStageR) continue;
                    canvas.drawPath(hexPath(cx, cy, mHexR), wirePaint);
                }
            }
            wirePaint.setShader(null);

            // 5. 渲染中心交互能量格（热核填充 + 高亮选中框 + 编号文字）
            textPaint.setTextSize(Math.max(ui.dpf(8.5f), Math.min(ui.dpf(11f), mHexR * 0.54f)));
            textPaint.setFakeBoldText(true);
            for (int r = 0; r < mRows; r++) {
                int gr = r + mRowOffset;
                float cy = mOriginY + gr * stepY;
                for (int c = 0; c < mCols; c++) {
                    int gc = c + mColOffset;
                    float cx = mOriginX + gc * cellW + ((gr & 1) == 0 ? 0f : cellW * 0.5f);
                    int idx = r * mCols + c;
                    int st = mState[idx];
                    Path hp = hexPath(cx, cy, mHexR - ui.dpf(0.8f));

                    int fillC = cellFillColor(st, original, modern, mono);
                    if (fillC != 0) {
                        fillPaint.setColor(fillC);
                        canvas.drawPath(hp, fillPaint);
                        borderPaint.setStrokeWidth(Math.max(1.2f, ui.dpf(1.2f)));
                        borderPaint.setColor(st == STATE_CRIT ? 0xFFFF6B5A : (original ? 0xFFF49058 : ui.p.accent));
                        canvas.drawPath(hp, borderPaint);
                    }
                    if (idx == mSelected && mSelected >= 0) {
                        borderPaint.setStrokeWidth(Math.max(2f, ui.dpf(2f)));
                        borderPaint.setColor(original ? 0xFFF4E8DC : ui.p.text);
                        canvas.drawPath(hp, borderPaint);
                    }
                    String label = mLabel[idx];
                    if (label != null && !label.isEmpty()) {
                        boolean brightFill = (st == STATE_WARN || st == STATE_CRIT) && (mono || modern);
                        textPaint.setColor(brightFill ? ui.p.textOnAccent : (st == STATE_OFF ? 0xB8A8C8D8 : 0xFFF8F4EC));
                        canvas.drawText(label, cx, cy + textPaint.getTextSize() * 0.36f, textPaint);
                    }
                }
            }

            // 6. 原版精细刻度尺 + 左上状态角标 + 右上警戒字样
            int rulerColor = original ? 0xEBF4E8DC : EvaPalette.withAlpha(ui.p.muted, 200);
            rulerPaint.setColor(rulerColor);
            rulerPaint.setStrokeWidth(Math.max(1f, ui.dpf(1.2f)));
            float tickStep = ui.dpf(12f);
            for (float tx = mStageL + tickStep; tx < mStageR - tickStep; tx += tickStep) {
                boolean major = (Math.round(tx / tickStep) % 4 == 0);
                canvas.drawLine(tx, mStageB - ui.dpf(major ? 7f : 3.5f), tx, mStageB, rulerPaint);
            }
            for (float ty = mStageT + tickStep; ty < mStageB - tickStep; ty += tickStep) {
                boolean major = (Math.round((ty - mStageT) / tickStep) % 3 == 0);
                canvas.drawLine(mStageL, ty, mStageL + ui.dpf(major ? 7f : 3.5f), ty, rulerPaint);
            }

            // 左上呼出标（PHASE // A.T. FIELD）+ 右上告警态
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(ui.dpf(8.5f));
            textPaint.setColor(original ? 0xFFF08724 : ui.p.accent);
            canvas.drawText(hasCrit ? "PATTERN // RED" : "PHASE // ACTIVE",
                    mStageL + ui.dpf(10f), mStageT + ui.dpf(13f), textPaint);
            if (hasCrit) {
                textPaint.setTextAlign(Paint.Align.RIGHT);
                textPaint.setColor(original ? 0xFFFF3A30 : ui.p.red);
                canvas.drawText("BREACH DETECTED", mStageR - ui.dpf(8f), mStageT + ui.dpf(13f), textPaint);
            }
            textPaint.setTextAlign(Paint.Align.CENTER);

            canvas.restore();

            // 7. 上下 62° 警戒带与顶栏血红双框铭牌（Original 专属灵魂）
            if (chrome) {
                EvaDrawables.HazardStripeDrawable band =
                        new EvaDrawables.HazardStripeDrawable(0xFFEAA626, 0xFF47190D, ui.dpf(11f));
                band.setBounds(0, 0, Math.round(w), Math.round(topBandH));
                band.draw(canvas);
                band.setBounds(0, Math.round(mStageB), Math.round(w), Math.round(h));
                band.draw(canvas);

                // 血红铭牌盒 (#3d0e0a + 双层 #f08724 竖框 + 扁压缩明朝体)
                String plate = mPlateTitle.isEmpty() ? "A.T.FIELD" : mPlateTitle;
                platePaint.setTypeface(Typeface.SERIF);
                platePaint.setFakeBoldText(true);
                platePaint.setTextScaleX(0.84f);
                platePaint.setTextSize(ui.dpf(12.5f));
                platePaint.setTextAlign(Paint.Align.CENTER);
                float pw = Math.max(ui.dpf(88f), platePaint.measureText(plate) + ui.dpf(28f));
                float pl = (w - pw) * 0.5f;
                float pr = pl + pw;
                fillPaint.setColor(0xFF3D0E0A);
                canvas.drawRect(pl, 0f, pr, topBandH, fillPaint);
                borderPaint.setColor(0xFFF08724);
                borderPaint.setStrokeWidth(ui.dpf(1.8f));
                canvas.drawLine(pl, 0f, pl, topBandH, borderPaint);
                canvas.drawLine(pr, 0f, pr, topBandH, borderPaint);
                canvas.drawLine(pl + ui.dpf(4f), 0f, pl + ui.dpf(4f), topBandH, borderPaint);
                canvas.drawLine(pr - ui.dpf(4f), 0f, pr - ui.dpf(4f), topBandH, borderPaint);
                platePaint.setColor(0xFFF49058);
                Paint.FontMetrics fm = platePaint.getFontMetrics();
                float py = topBandH * 0.5f - (fm.ascent + fm.descent) * 0.5f;
                canvas.drawText(plate, w * 0.5f, py, platePaint);
            }

            // 8. 外圈 1.5dp 锐利直角结构框
            borderPaint.setColor(original ? 0xFFE06A26 : ui.p.border);
            borderPaint.setStrokeWidth(Math.max(1.5f, ui.dpf(1.5f)));
            float half = borderPaint.getStrokeWidth() * 0.5f;
            canvas.drawRect(half, half, w - half, h - half, borderPaint);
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

    /**
     * 活動限界まで / 官方 `seven-seg.tsx` 56×100 倒角 7 段数码管（可选完整 NERV 红/黄光束机箱）。
     */
    public static final class SevenSegmentView extends View {
        // 官方 ff.bio/r/eva-countdown.json 精确 7 段多边形坐标（56x100 基准坐标系）
        private static final float[][] SEG_POLYS = {
                {8, 2, 48, 2, 40, 14, 16, 14},                           // a 顶
                {51, 5, 54, 10, 54, 46, 47, 49, 41, 42, 42, 16},         // b 右上
                {47, 51, 54, 54, 54, 90, 51, 95, 42, 84, 41, 58},        // c 右下
                {16, 86, 40, 86, 48, 98, 8, 98},                         // d 底
                {9, 51, 15, 58, 14, 84, 5, 95, 2, 90, 2, 54},            // e 左下
                {5, 5, 14, 16, 15, 42, 9, 49, 2, 46, 2, 10},             // f 左上
                {11, 50, 18, 43, 38, 43, 45, 50, 38, 57, 18, 57}         // g 中
        };

        private final EvaUi ui;
        private final Paint lit = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ghost = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint chromePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String mValue = "00";
        private int mDigits = 2;
        private int mColor = 0;
        private boolean mChassis = false;
        private String mHeaderJp = "活動限界まで";
        private String mHeaderEn = "INTERNAL";

        public SevenSegmentView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            lit.setStyle(Paint.Style.FILL);
            ghost.setStyle(Paint.Style.FILL);
            labelPaint.setTypeface(Typeface.SERIF);
            labelPaint.setFakeBoldText(true);
            labelPaint.setTextScaleX(0.80f);
        }

        public SevenSegmentView setDigits(int digits, String initial) {
            mDigits = Math.max(1, digits);
            setValue(initial != null ? initial : "");
            requestLayout();
            invalidate();
            return this;
        }

        public SevenSegmentView setValue(String value) {
            mValue = (value != null) ? value : "";
            invalidate();
            return this;
        }

        public SevenSegmentView setColor(int color) {
            mColor = color;
            invalidate();
            return this;
        }

        /** 开启完整「活動限界まで」光束机箱外框（上下粗红/黄光束 + 压缩明朝标题）。 */
        public SevenSegmentView setChassis(boolean enabled, String jpTitle, String enTag) {
            mChassis = enabled;
            if (jpTitle != null) mHeaderJp = jpTitle;
            if (enTag != null) mHeaderEn = enTag;
            requestLayout();
            invalidate();
            return this;
        }

        public String value() {
            return mValue;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (mChassis && ui.isEva()) {
                int w = resolveSize(ui.dp(280), widthMeasureSpec);
                int h = resolveSize(ui.dp(106), heightMeasureSpec);
                setMeasuredDimension(w, h);
                return;
            }
            int digitW = ui.dp(28);
            int gap = ui.dp(5);
            int pad = ui.dp(6);
            int desiredW = mDigits * digitW + Math.max(0, mDigits - 1) * gap + pad * 2;
            int desiredH = ui.dp(50);
            setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec), resolveSize(desiredH, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;

            boolean original = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_ORIGINAL;
            int on = mColor != 0 ? mColor : (original ? 0xFFFF2218 : ui.p.accent);
            int dim = original ? (on == 0xFFFF2218 || on == ui.p.red ? 0xFF4C1412 : 0xFF3E2B0C) : ui.p.segmentOff;

            float digTop = ui.dpf(4f);
            float digBot = h - ui.dpf(4f);
            float digLeft = ui.dpf(6f);
            float digRight = w - ui.dpf(6f);

            if (mChassis && ui.isEva()) {
                float beamH = ui.dpf(8f);
                // 机箱纯黑底
                chromePaint.setStyle(Paint.Style.FILL);
                chromePaint.setShader(null);
                chromePaint.setColor(original ? 0xFF030203 : ui.p.card);
                canvas.drawRect(0f, 0f, w, h, chromePaint);

                // 上下光束（原版 INTERNAL=红光束，外部/绿色=橙->黄->绿渐变光束）
                if (original && (on == 0xFFFF2218 || on == ui.p.red)) {
                    chromePaint.setShader(new LinearGradient(0f, 0f, w, 0f, 0xFFFF281E, 0xFFE81912, Shader.TileMode.CLAMP));
                } else if (original) {
                    chromePaint.setShader(new LinearGradient(0f, 0f, w, 0f,
                            new int[]{0xFFFF7A14, 0xFFF8EE18, 0xFF38F078}, null, Shader.TileMode.CLAMP));
                } else {
                    chromePaint.setShader(null);
                    chromePaint.setColor(on);
                }
                canvas.drawRect(0f, 0f, w, beamH, chromePaint);
                canvas.drawRect(0f, h - beamH, w, h, chromePaint);
                chromePaint.setShader(null);

                // 2dp 外粗框
                chromePaint.setStyle(Paint.Style.STROKE);
                chromePaint.setStrokeWidth(ui.dpf(2f));
                chromePaint.setColor(on);
                canvas.drawRect(ui.dpf(1f), ui.dpf(1f), w - ui.dpf(1f), h - ui.dpf(1f), chromePaint);

                // 左上明朝标题「活動限界まで」 + 右上模式标签
                float headY = beamH + ui.dpf(15f);
                labelPaint.setTextAlign(Paint.Align.LEFT);
                labelPaint.setTextSize(ui.dpf(13f));
                labelPaint.setColor(on);
                canvas.drawText(mHeaderJp, ui.dpf(10f), headY, labelPaint);

                labelPaint.setTextAlign(Paint.Align.RIGHT);
                labelPaint.setTextSize(ui.dpf(10f));
                labelPaint.setColor(original ? 0xFFF4E8DC : ui.p.muted);
                canvas.drawText(mHeaderEn, w - ui.dpf(10f), headY - ui.dpf(1f), labelPaint);

                digTop = headY + ui.dpf(6f);
                digBot = h - beamH - ui.dpf(8f);
                digLeft = ui.dpf(12f);
                digRight = w - ui.dpf(12f);
            }

            lit.setColor(on);
            ghost.setColor(dim);

            String s = mValue.length() > mDigits ? mValue.substring(mValue.length() - mDigits) : mValue;
            int pad = Math.max(0, mDigits - s.length());

            float availW = Math.max(1f, digRight - digLeft);
            float availH = Math.max(1f, digBot - digTop);
            float scaleH = availH / 100f;
            float unitSpan = 66f; // 56 digit + 10 gap in SVG units
            float totalUnits = mDigits * unitSpan - 10f;
            float scale = Math.min(scaleH, availW / Math.max(1f, totalUnits));
            float drawW = totalUnits * scale;
            float drawH = 100f * scale;
            float startX = digLeft + (availW - drawW) * 0.5f;
            float startY = digTop + (availH - drawH) * 0.5f;

            canvas.save();
            canvas.skew(-0.07f, 0f);
            float skewComp = (startY + drawH * 0.5f) * 0.07f;
            for (int i = 0; i < mDigits; i++) {
                char c = (i >= pad) ? s.charAt(i - pad) : ' ';
                float x = startX + skewComp + i * unitSpan * scale;
                if (c == ':') {
                    canvas.drawCircle(x + 28f * scale, startY + 31f * scale, 5.5f * scale, lit);
                    canvas.drawCircle(x + 28f * scale, startY + 69f * scale, 5.5f * scale, lit);
                    continue;
                }
                if (c == '.') {
                    canvas.drawCircle(x + 28f * scale, startY + 90f * scale, 5.8f * scale, lit);
                    continue;
                }
                int mask = (c == ' ') ? 0 : EvaPalette.sevenSegmentMask(c);
                for (int seg = 0; seg < 7; seg++) {
                    boolean segOn = (mask & (1 << seg)) != 0;
                    drawPoly(canvas, SEG_POLYS[seg], x, startY, scale, segOn ? lit : ghost);
                }
            }
            canvas.restore();
        }

        private void drawPoly(Canvas canvas, float[] pts, float ox, float oy, float s, Paint p) {
            Path path = new Path();
            path.moveTo(ox + pts[0] * s, oy + pts[1] * s);
            for (int i = 2; i < pts.length; i += 2) {
                path.lineTo(ox + pts[i] * s, oy + pts[i + 1] * s);
            }
            path.close();
            canvas.drawPath(path, p);
        }
    }

    /** 分段发光块仪表：0px 锐利方格（EVA）/ 圆润分段（标准）+ 0/25/50/75/100 刻度尺。 */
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
            linePaint.setStrokeWidth(Math.max(1f, ui.dpf(1.2f)));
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
            int h = ui.dp(36) + (mEyebrow.isEmpty() ? 0 : ui.dp(15));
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
                textPaint.setTextAlign(Paint.Align.RIGHT);
                textPaint.setColor(ui.p.accent);
                canvas.drawText(Math.round(mRatio * 100) + "%", x + w, y + ui.dpf(10f), textPaint);
                y += ui.dpf(15f);
            }

            float barH = Math.max(ui.dpf(12f), getHeight() - y - scaleH - ui.dpf(2f));
            float gap = ui.dpf(2.5f);
            float segW = Math.max(2f, (w - (mSegments - 1) * gap) / mSegments);

            for (int i = 0; i < mSegments; i++) {
                float segRatio = (i + 1) / (float) mSegments;
                float sx = x + i * (segW + gap);
                float top = y;
                float bottom = y + barH;

                boolean lit = mRatio > 0f && segRatio <= mRatio + 1e-4f;
                int zone = EvaPalette.meterZone(segRatio, mWarnAt, mCritAt);
                if (!lit) {
                    fill.setColor(ui.p.segmentOff);
                    canvas.drawRect(sx, top, sx + segW, bottom, fill);
                    if (zone == EvaPalette.ZONE_CRIT) {
                        fill.setColor(EvaPalette.withAlpha(ui.p.red, 120));
                        canvas.drawRect(sx, top, sx + segW, top + ui.dpf(2f), fill);
                    }
                } else if (mColor != 0 && zone == EvaPalette.ZONE_NOMINAL) {
                    fill.setColor(mColor);
                    canvas.drawRect(sx, top, sx + segW, bottom, fill);
                } else {
                    fill.setColor(ui.p.zoneColor(zone));
                    canvas.drawRect(sx, top, sx + segW, bottom, fill);
                }
            }

            float ruleY = y + barH + ui.dpf(3f);
            linePaint.setColor(ui.isEva() ? ui.p.borderBright : ui.p.border);
            canvas.drawLine(x, ruleY, x + w, ruleY, linePaint);
            textPaint.setTextSize(ui.dpf(8.5f));
            textPaint.setColor(ui.p.muted);
            String[] marks = {"0", "25", "50", "75", "100"};
            for (int i = 0; i < marks.length; i++) {
                float mx = x + w * (i / 4f);
                canvas.drawLine(mx, ruleY, mx, ruleY + ui.dpf(3f), linePaint);
                textPaint.setTextAlign(i == 0 ? Paint.Align.LEFT : i == 4 ? Paint.Align.RIGHT : Paint.Align.CENTER);
                canvas.drawText(marks[i], mx, ruleY + ui.dpf(11.5f), textPaint);
            }
        }
    }

    /**
     * 原版 Harmonics 多股发光霓虹管束示波（对齐 ff.bio/ui/evangelion `HARMONICS_SKIN`）：
     * 蓝/品红/炽橙 3 股叠加主波 + 薄荷/青色参考波 + 上下 2.5dp 象牙白标尺轨与亮白十字准星。
     */
    public static final class WaveformTraceView extends View {
        public static final int MODE_LINE = 0;
        public static final int MODE_BAR = 1;

        private final EvaUi ui;
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tracePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint railPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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
            bgPaint.setStyle(Paint.Style.FILL);
            tracePaint.setStyle(Paint.Style.STROKE);
            tracePaint.setStrokeCap(Paint.Cap.ROUND);
            tracePaint.setStrokeJoin(Paint.Join.ROUND);
            railPaint.setStyle(Paint.Style.FILL);
            crossPaint.setStyle(Paint.Style.STROKE);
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

        public WaveformTraceView setSeries(float[] a, float[] b) {
            mSeriesA = a != null ? a : new float[0];
            mSeriesB = b != null ? b : new float[0];
            invalidate();
            return this;
        }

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
            int w = resolveSize(ui.dp(240), widthMeasureSpec);
            int h = ui.dp(86) + (mEyebrow.isEmpty() ? 0 : ui.dp(16));
            setMeasuredDimension(w, resolveSize(h, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            boolean original = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_ORIGINAL;
            boolean modern = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_MODERN;
            boolean mono = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_MONO;

            float top = ui.dpf(2f);
            if (!mEyebrow.isEmpty()) {
                textPaint.setTextSize(ui.dpf(9.5f));
                textPaint.setColor(original ? 0xFFF4E8DC : ui.p.muted);
                canvas.drawText(mEyebrow, ui.dpf(2f), top + ui.dpf(10f), textPaint);
                top += ui.dpf(16f);
            }
            float w = getWidth() - ui.dpf(4f);
            float h = Math.max(ui.dpf(42f), getHeight() - top - ui.dpf(4f));
            RectF plot = new RectF(ui.dpf(2f), top, ui.dpf(2f) + w, top + h);

            // 视口黑底（Original=#060405）
            bgPaint.setColor(original ? 0xFF060405 : ui.p.surface);
            canvas.drawRect(plot, bgPaint);

            // 坐标网格 + 十字准星
            crossPaint.setColor(original ? 0x28F4E8DC : ui.p.gridLine);
            crossPaint.setStrokeWidth(1f);
            float gs = ui.dpf(18f);
            for (float gx = plot.left + gs; gx < plot.right; gx += gs) {
                canvas.drawLine(gx, plot.top, gx, plot.bottom, crossPaint);
            }
            for (float gy = plot.top + gs; gy < plot.bottom; gy += gs) {
                canvas.drawLine(plot.left, gy, plot.right, gy, crossPaint);
            }
            // 原版象牙白十字中心准星
            crossPaint.setColor(original ? 0xB8F4E8DC : (modern ? 0x809F9FA9 : EvaPalette.withAlpha(ui.p.muted, 110)));
            crossPaint.setStrokeWidth(ui.dpf(1.1f));
            float midX = plot.centerX();
            float midY = plot.centerY();
            canvas.drawLine(plot.left, midY, plot.right, midY, crossPaint);
            canvas.drawLine(midX, plot.top, midX, plot.bottom, crossPaint);

            if (mMode == MODE_BAR) {
                if (mBars.length > 0) {
                    float slot = w / mBars.length;
                    tracePaint.setStyle(Paint.Style.FILL);
                    for (int i = 0; i < mBars.length; i++) {
                        float v = Math.max(0f, Math.min(1f, mBars[i]));
                        float x0 = plot.left + i * slot + slot * 0.16f;
                        float x1 = plot.left + (i + 1) * slot - slot * 0.16f;
                        int zone = EvaPalette.meterZone(v, 0.66f, 0.88f);
                        tracePaint.setColor(original
                                ? (zone == EvaPalette.ZONE_CRIT ? 0xFFE31C18 : (zone == EvaPalette.ZONE_WARN ? 0xFFF08724 : 0xFF5EE39B))
                                : ui.p.zoneColor(zone));
                        canvas.drawRect(x0, plot.bottom - v * h, x1, plot.bottom, tracePaint);
                    }
                    tracePaint.setStyle(Paint.Style.STROKE);
                }
            } else {
                tracePaint.setStyle(Paint.Style.STROKE);
                // 官方 HARMONICS_SKIN 多股管束叠层
                int[] mainCols = original
                        ? new int[]{0xE6487CFF, 0xE6D84EB4, 0xEBF86024} // 蓝 + 品红 + 炽橙
                        : modern
                        ? new int[]{0xD95A69C4, 0xCCE8441F, 0xE6D5B465}
                        : mono
                        ? new int[]{0xE66E6E6E, 0xD9AAAAAA, 0xEBF0F0F0}
                        : new int[]{EvaPalette.withAlpha(ui.p.blue, 140), ui.p.accent, ui.p.accent};
                int[] dummyCols = original
                        ? new int[]{0xEB5EE39B, 0xD932E8D8} // 薄荷绿 + 磷青
                        : modern
                        ? new int[]{0xD99E9C96, 0xCCD8D4CC}
                        : mono
                        ? new int[]{0xD98C8C8C, 0xCCDCDCDC}
                        : new int[]{ui.p.cyan, ui.p.green};

                if (mSeriesA.length > 0) {
                    // 暗红背景管束
                    if (original) {
                        tracePaint.setStrokeWidth(ui.dpf(4.2f));
                        tracePaint.setColor(0x6BAF1610);
                        canvas.drawPath(buildTrace(mSeriesA, plot, ui.dpf(2.5f)), tracePaint);
                    }
                    float[] offsets = {-ui.dpf(2.6f), 0f, ui.dpf(2.4f)};
                    float[] widths = {ui.dpf(1.8f), ui.dpf(1.6f), ui.dpf(2.0f)};
                    for (int s = 0; s < 3; s++) {
                        tracePaint.setStrokeWidth(widths[s]);
                        tracePaint.setColor(mainCols[s]);
                        canvas.drawPath(buildTrace(mSeriesA, plot, offsets[s]), tracePaint);
                    }
                }
                if (mSeriesB.length > 0) {
                    tracePaint.setStrokeWidth(ui.dpf(2.2f));
                    tracePaint.setColor(dummyCols[0]);
                    canvas.drawPath(buildTrace(mSeriesB, plot, 0f), tracePaint);
                    tracePaint.setStrokeWidth(ui.dpf(1.1f));
                    tracePaint.setColor(dummyCols[1]);
                    canvas.drawPath(buildTrace(mSeriesB, plot, -ui.dpf(1.6f)), tracePaint);
                }
            }

            // 上下原版象牙白粗标尺轨 (#f4e8dc, 2.5dp)
            float railH = original ? ui.dpf(2.5f) : ui.dpf(1.2f);
            railPaint.setColor(original ? 0xFFF4E8DC : (modern ? 0xFF8C2810 : ui.p.border));
            canvas.drawRect(plot.left, plot.top, plot.right, plot.top + railH, railPaint);
            canvas.drawRect(plot.left, plot.bottom - railH, plot.right, plot.bottom, railPaint);

            if (mThreshold >= 0f && mThreshold <= 1f) {
                float ty = plot.bottom - mThreshold * h;
                dash.setColor(original ? 0xFFE31C18 : ui.p.red);
                canvas.drawLine(plot.left, ty, plot.right, ty, dash);
                textPaint.setTextSize(ui.dpf(8.5f));
                textPaint.setColor(original ? 0xFFFF4A3D : ui.p.red);
                float labelY = (ty - ui.dpf(11f) >= plot.top + railH)
                        ? (ty - ui.dpf(3f))
                        : (ty + ui.dpf(10.5f));
                canvas.drawText("THR " + Math.round(mThreshold * 100) + "%", plot.left + ui.dpf(4f), labelY, textPaint);
            }
        }

        private Path buildTrace(float[] vals, RectF plot, float yOffsetPx) {
            Path p = new Path();
            if (vals.length == 1) {
                float v = Math.max(0f, Math.min(1f, vals[0]));
                float y = clampY(plot.bottom - v * plot.height() + yOffsetPx, plot);
                p.moveTo(plot.left, y);
                p.lineTo(plot.right, y);
                return p;
            }
            for (int i = 0; i < vals.length; i++) {
                float f = i / (float) (vals.length - 1);
                float v = Math.max(0f, Math.min(1f, vals[i]));
                float x = plot.left + f * plot.width();
                float y = clampY(plot.bottom - v * plot.height() + yOffsetPx, plot);
                if (i == 0) p.moveTo(x, y);
                else p.lineTo(x, y);
            }
            return p;
        }

        private static float clampY(float y, RectF plot) {
            return Math.max(plot.top + 3f, Math.min(plot.bottom - 3f, y));
        }
    }

    /**
     * 原版 MAGI 三机决策屏（对齐 ff.bio/ui/evangelion `system-map.tsx` + `evangelion-system-map.css`）：
     * <ul>
     *   <li>高饱和赛璐璐实色大块平涂（通过=#5ee39b+深墨字、警告=#f2b01e、否决=#d6221a）；</li>
     *   <li>内角斜切的非对称三单体围合中央 MAGI 决策铭牌；</li>
     *   <li>粗厚橙边黑心能量管道（#5a2a06 填心 + 2dp #f08724 粗框）；</li>
     *   <li>节点离线/否决时管道斜切折断成两截错位红残段（severed）；</li>
     *   <li>每个单体自带竖排汉字裁决印章（承認 / 保留 / 否定）。</li>
     * </ul>
     */
    public static final class MagiTriadView extends View {
        public static final int STATE_ONLINE = 0;
        public static final int STATE_DEGRADED = 1;
        public static final int STATE_OFFLINE = 2;

        private final EvaUi ui;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint kanjiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint metaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String[] mLabel = new String[3];
        private final int[] mState = new int[3];
        private final RectF[] mNodeRects = {new RectF(), new RectF(), new RectF()};
        private String mConsensus = "";
        private Consumer<Integer> mOnNodeTap;

        public MagiTriadView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeJoin(Paint.Join.MITER);

            titlePaint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            titlePaint.setTextScaleX(0.86f);
            titlePaint.setTextAlign(Paint.Align.LEFT);

            kanjiPaint.setTypeface(Typeface.SERIF);
            kanjiPaint.setFakeBoldText(true);
            kanjiPaint.setTextScaleX(0.84f);
            kanjiPaint.setTextAlign(Paint.Align.CENTER);

            metaPaint.setTypeface(Typeface.MONOSPACE);
            metaPaint.setFakeBoldText(true);
            metaPaint.setTextAlign(Paint.Align.LEFT);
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

        private int slabFill(int state, boolean original, boolean mono) {
            if (mono) {
                if (state == STATE_ONLINE) return 0xFFE9E9E9;
                if (state == STATE_DEGRADED) return 0xFF8C8C8C;
                return 0xFF262626;
            }
            if (original) {
                // 官方 evangelion-system-map.css 实色赛璐璐平涂
                if (state == STATE_ONLINE) return 0xFF5EE39B;
                if (state == STATE_DEGRADED) return 0xFFF2B01E;
                return 0xFFD6221A;
            }
            if (state == STATE_ONLINE) return ui.p.green;
            if (state == STATE_DEGRADED) return ui.p.yellow;
            return ui.p.red;
        }

        private int slabInk(int state, boolean original, boolean mono) {
            if (mono) {
                return state == STATE_OFFLINE ? 0xFFFFFFFF : 0xFF0A0A0A;
            }
            if (original) {
                if (state == STATE_ONLINE) return 0xFF04140A;
                if (state == STATE_DEGRADED) return 0xFF1D1200;
                return 0xFFFFE8E2;
            }
            return state == STATE_OFFLINE ? 0xFFFFFFFF : 0xFF09090B;
        }

        private static String verdictKanji(int state) {
            if (state == STATE_ONLINE) return "承認";
            if (state == STATE_DEGRADED) return "保留";
            return "否定";
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = resolveSize(ui.dp(280), widthMeasureSpec);
            int h = ui.dp(172);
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

            boolean original = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_ORIGINAL;
            boolean mono = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_MONO;
            int frameColor = original ? 0xFFF08724 : ui.p.borderBright;

            float padX = ui.dpf(4f);
            float padY = ui.dpf(4f);
            float cx = w * 0.5f;
            float gapX = ui.dpf(12f);
            float nodeH = ui.dpf(54f);
            float botW = Math.max(ui.dpf(104f), (w - padX * 2f - gapX) * 0.5f);
            float topW = Math.min(w - padX * 2f, Math.max(botW * 1.15f, ui.dpf(166f)));

            float topY = padY;
            float botY = h - padY - nodeH;
            float midY = (topY + nodeH + botY) * 0.5f;

            // 三个非对称单体边界
            mNodeRects[0].set(cx - topW * 0.5f, topY, cx + topW * 0.5f, topY + nodeH);
            mNodeRects[1].set(padX, botY, padX + botW, botY + nodeH);
            mNodeRects[2].set(w - padX - botW, botY, w - padX, botY + nodeH);

            // 中央 MAGI 决策铭牌
            String tag = mConsensus.isEmpty() ? "MAGI" : mConsensus;
            float plateW = Math.max(ui.dpf(102f), Math.min(w * 0.48f, ui.dpf(138f)));
            float plateH = ui.dpf(32f);
            RectF plateR = new RectF(cx - plateW * 0.5f, midY - plateH * 0.5f,
                    cx + plateW * 0.5f, midY + plateH * 0.5f);

            // 1. 绘制三条粗厚能量管道（故障节点直接斜切折断成两截错位红残段！）
            float barThick = ui.dpf(7.5f);
            // 管道 0：顶单体底中心 -> 中央铭牌顶中心
            drawConduit(canvas, cx, mNodeRects[0].bottom, cx, plateR.top, barThick, mState[0], frameColor, original, mono);
            // 管道 1：左下单体顶中心 -> 中央铭牌左端
            drawConduit(canvas, mNodeRects[1].centerX(), mNodeRects[1].top, plateR.left + ui.dpf(14f), plateR.bottom,
                    barThick, mState[1], frameColor, original, mono);
            // 管道 2：右下单体顶中心 -> 中央铭牌右端
            drawConduit(canvas, mNodeRects[2].centerX(), mNodeRects[2].top, plateR.right - ui.dpf(14f), plateR.bottom,
                    barThick, mState[2], frameColor, original, mono);

            // 2. 绘制三个赛璐璐实色单体（内侧朝向中央切大斜角）
            drawSlab(canvas, 0, mNodeRects[0], frameColor, original, mono);
            drawSlab(canvas, 1, mNodeRects[1], frameColor, original, mono);
            drawSlab(canvas, 2, mNodeRects[2], frameColor, original, mono);

            // 3. 绘制中央双框 MAGI 裁决铭牌
            boolean anyFail = (mState[0] == STATE_OFFLINE || mState[1] == STATE_OFFLINE || mState[2] == STATE_OFFLINE);
            int plateFrame = anyFail && original ? 0xFFE31C18 : frameColor;
            fillPaint.setColor(original ? 0xFF060405 : ui.p.card);
            canvas.drawRect(plateR, fillPaint);
            strokePaint.setColor(plateFrame);
            strokePaint.setStrokeWidth(ui.dpf(2f));
            canvas.drawRect(plateR, strokePaint);
            strokePaint.setStrokeWidth(ui.dpf(1f));
            canvas.drawRect(plateR.left + ui.dpf(3.5f), plateR.top + ui.dpf(3.5f),
                    plateR.right - ui.dpf(3.5f), plateR.bottom - ui.dpf(3.5f), strokePaint);

            kanjiPaint.setTextSize(ui.dpf(8.5f));
            kanjiPaint.setColor(plateFrame);
            canvas.drawText("MAGI // CONSENSUS", cx, plateR.top + ui.dpf(11.5f), kanjiPaint);
            kanjiPaint.setTextSize(ui.dpf(13f));
            kanjiPaint.setColor(original ? 0xFFF4E8DC : ui.p.text);
            canvas.drawText(tag, cx, plateR.bottom - ui.dpf(7f), kanjiPaint);
        }

        private void drawConduit(Canvas canvas, float x1, float y1, float x2, float y2,
                                 float thick, int state, int frameColor, boolean original, boolean mono) {
            float dx = x2 - x1;
            float dy = y2 - y1;
            float len = (float) Math.hypot(dx, dy);
            if (len < 2f) return;
            float ux = dx / len;
            float uy = dy / len;
            float nx = -uy * (thick * 0.5f);
            float ny = ux * (thick * 0.5f);

            if (state == STATE_OFFLINE) {
                // 故障折断：两截斜切错位红残段 + 中间空缺（原版 data-state="severed"）
                int sevFill = mono ? 0xFF555555 : (original ? 0xFFD6221A : ui.p.red);
                int sevStroke = mono ? 0xFFFFFFFF : (original ? 0xFFFF5A3C : ui.p.red);
                float gap = Math.min(len * 0.28f, ui.dpf(10f));
                float mid = len * 0.5f;
                float slant = ui.dpf(3f);

                Path p1 = new Path();
                float aEnd = Math.max(2f, mid - gap * 0.5f);
                p1.moveTo(x1 + nx, y1 + ny);
                p1.lineTo(x1 + ux * (aEnd + slant) + nx, y1 + uy * (aEnd + slant) + ny);
                p1.lineTo(x1 + ux * (aEnd - slant) - nx, y1 + uy * (aEnd - slant) - ny);
                p1.lineTo(x1 - nx, y1 - ny);
                p1.close();

                Path p2 = new Path();
                float bStart = Math.min(len - 2f, mid + gap * 0.5f);
                p2.moveTo(x1 + ux * (bStart + slant) + nx, y1 + uy * (bStart + slant) + ny);
                p2.lineTo(x2 + nx, y2 + ny);
                p2.lineTo(x2 - nx, y2 - ny);
                p2.lineTo(x1 + ux * (bStart - slant) - nx, y1 + uy * (bStart - slant) - ny);
                p2.close();

                fillPaint.setColor(sevFill);
                strokePaint.setColor(sevStroke);
                strokePaint.setStrokeWidth(ui.dpf(1.5f));
                canvas.drawPath(p1, fillPaint);
                canvas.drawPath(p1, strokePaint);
                canvas.drawPath(p2, fillPaint);
                canvas.drawPath(p2, strokePaint);
                return;
            }

            Path bar = new Path();
            bar.moveTo(x1 + nx, y1 + ny);
            bar.lineTo(x2 + nx, y2 + ny);
            bar.lineTo(x2 - nx, y2 - ny);
            bar.lineTo(x1 - nx, y1 - ny);
            bar.close();

            int barFill = original
                    ? (state == STATE_DEGRADED ? 0xFF2E2000 : 0xFF5A2A06)
                    : (mono ? 0xFF2A2A2A : ui.p.surface);
            int barStroke = (state == STATE_DEGRADED && original) ? 0xFFF2B01E : frameColor;
            fillPaint.setColor(barFill);
            strokePaint.setColor(barStroke);
            strokePaint.setStrokeWidth(ui.dpf(2f));
            canvas.drawPath(bar, fillPaint);
            canvas.drawPath(bar, strokePaint);
        }

        private void drawSlab(Canvas canvas, int idx, RectF r, int frameColor, boolean original, boolean mono) {
            int st = mState[idx];
            float cut = ui.dpf(12f);

            // 非对称切角多边形：0=顶块切底两角，1=左下切右上角，2=右下切左上角（还原原版三机嵌合轮廓）
            Path slab = new Path();
            if (idx == 0) {
                slab.moveTo(r.left, r.top);
                slab.lineTo(r.right, r.top);
                slab.lineTo(r.right, r.bottom - cut);
                slab.lineTo(r.right - cut, r.bottom);
                slab.lineTo(r.left + cut, r.bottom);
                slab.lineTo(r.left, r.bottom - cut);
            } else if (idx == 1) {
                slab.moveTo(r.left, r.top);
                slab.lineTo(r.right - cut, r.top);
                slab.lineTo(r.right, r.top + cut);
                slab.lineTo(r.right, r.bottom);
                slab.lineTo(r.left, r.bottom);
            } else {
                slab.moveTo(r.left + cut, r.top);
                slab.lineTo(r.right, r.top);
                slab.lineTo(r.right, r.bottom);
                slab.lineTo(r.left, r.bottom);
                slab.lineTo(r.left, r.top + cut);
            }
            slab.close();

            int bg = slabFill(st, original, mono);
            int ink = slabInk(st, original, mono);
            fillPaint.setColor(bg);
            canvas.drawPath(slab, fillPaint);

            // 右侧竖排汉字裁决印章条（承認 / 保留 / 否定）
            float stampW = ui.dpf(22f);
            float stampL = (idx == 2) ? r.left + ui.dpf(4f) : (r.right - stampW - ui.dpf(5f));
            float stampT = r.top + ui.dpf(5f);
            float stampB = r.bottom - ui.dpf(5f);
            if (idx == 0) {
                stampL = r.right - stampW - ui.dpf(9f);
            }
            if (idx == 1) {
                stampL = r.left + ui.dpf(5f);
            }
            if (idx == 2) {
                stampL = r.right - stampW - ui.dpf(5f);
            }
            RectF stampR = new RectF(stampL, stampT, stampL + stampW, stampB);
            fillPaint.setColor(st == STATE_OFFLINE && original ? 0xFF7D0C07 : EvaPalette.withAlpha(ink, 28));
            canvas.drawRect(stampR, fillPaint);
            strokePaint.setColor(EvaPalette.withAlpha(ink, 180));
            strokePaint.setStrokeWidth(ui.dpf(1f));
            canvas.drawRect(stampR, strokePaint);

            String kanji = verdictKanji(st);
            kanjiPaint.setTextSize(ui.dpf(10.5f));
            kanjiPaint.setColor(ink);
            float scx = stampR.centerX();
            canvas.drawText(kanji.substring(0, 1), scx, stampR.top + stampR.height() * 0.42f, kanjiPaint);
            canvas.drawText(kanji.substring(1, 2), scx, stampR.top + stampR.height() * 0.84f, kanjiPaint);

            // 2.2dp 粗橙框
            strokePaint.setColor(frameColor);
            strokePaint.setStrokeWidth(ui.dpf(2.2f));
            canvas.drawPath(slab, strokePaint);

            // 主文字区（避开印章条）
            float textL = (idx == 1) ? (stampR.right + ui.dpf(6f)) : (r.left + ui.dpf(9f));
            float textR = (idx == 1) ? (r.right - ui.dpf(10f)) : (stampR.left - ui.dpf(5f));
            float avail = Math.max(ui.dpf(20f), textR - textL);

            metaPaint.setTextSize(ui.dpf(8.5f));
            metaPaint.setColor(EvaPalette.withAlpha(ink, 210));
            canvas.drawText("MAGI-0" + (idx + 1), textL, r.top + ui.dpf(16f), metaPaint);

            String label = (mLabel[idx] != null && !mLabel[idx].isEmpty()) ? mLabel[idx] : ("UNIT-" + (idx + 1));
            titlePaint.setTextSize(ui.dpf(14f));
            titlePaint.setColor(ink);
            canvas.drawText(ellipsize(label, titlePaint, avail), textL, r.bottom - ui.dpf(13f), titlePaint);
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

    /**
     * 原版紧急警示牌（对齐 ff.bio/ui/evangelion `EvaEmergencyHex` + 双框实色反白警示牌）：
     * 上下 62° 警戒带 + 实底高对比警示主体 + 左右平顶 Emergency Hex 徽章（▲ / ! / ▼）+ 扁压缩明朝标题。
     */
    public static final class AlertPlateView extends LinearLayout {
        private final EvaUi ui;
        private final View mTopTape;
        private final View mBottomTape;
        private final LinearLayout mBody;
        private final EmergencyHexBadge mLeftHex;
        private final EmergencyHexBadge mRightHex;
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
                    ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(10)));

            mBody = new LinearLayout(ui.ctx);
            mBody.setOrientation(VERTICAL);
            mBody.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));

            LinearLayout titleRow = new LinearLayout(ui.ctx);
            titleRow.setOrientation(HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);

            mLeftHex = new EmergencyHexBadge(ui);
            titleRow.addView(mLeftHex, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(30)));

            LinearLayout centerCol = new LinearLayout(ui.ctx);
            centerCol.setOrientation(VERTICAL);
            centerCol.setGravity(Gravity.CENTER_HORIZONTAL);
            centerCol.setPadding(ui.dp(8), 0, ui.dp(8), 0);

            mTitle = ui.mincho("EMERGENCY // 緊急事態", 15.5f, 0xFF120100);
            mTitle.setGravity(Gravity.CENTER);
            centerCol.addView(mTitle);

            mSub = ui.mono("", 10.5f, 0xFF120100, true);
            mSub.setGravity(Gravity.CENTER);
            mSub.setPadding(0, ui.dp(3), 0, 0);
            mSub.setVisibility(GONE);
            centerCol.addView(mSub);
            titleRow.addView(centerCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            mRightHex = new EmergencyHexBadge(ui);
            titleRow.addView(mRightHex, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(30)));

            mBody.addView(titleRow);
            addView(mBody);

            mBottomTape = new View(ui.ctx);
            addView(mBottomTape, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(10)));
            updateTone();
        }

        private void updateTone() {
            boolean original = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_ORIGINAL;
            int fillBg = mDanger
                    ? (original ? 0xFFE31C18 : ui.p.red)
                    : (original ? 0xFFF08724 : ui.p.accent);
            int inkColor = mDanger
                    ? (original ? 0xFF120100 : ui.p.textOnAccent)
                    : ui.p.textOnAccent;
            if (!ui.isEva()) {
                fillBg = mDanger ? ui.p.redSoft : ui.p.accentSoft;
                inkColor = mDanger ? ui.p.red : ui.p.accent;
            }
            mTitle.setTextColor(inkColor);
            mSub.setTextColor(EvaPalette.withAlpha(inkColor, 220));
            mLeftHex.setColors(inkColor, fillBg);
            mRightHex.setColors(inkColor, fillBg);

            if (ui.isEva()) {
                int bandA = mDanger ? (original ? 0xFFFF2214 : ui.p.red) : ui.p.stripeA;
                int bandB = mDanger ? 0xFF120100 : ui.p.stripeB;
                mTopTape.setVisibility(VISIBLE);
                mBottomTape.setVisibility(VISIBLE);
                mTopTape.setBackground(new EvaDrawables.HazardStripeDrawable(bandA, bandB, ui.dpf(10f)));
                mBottomTape.setBackground(new EvaDrawables.HazardStripeDrawable(bandA, bandB, ui.dpf(10f)));
                setBackground(new EvaDrawables.ChamferDrawable(fillBg, inkColor, ui.dpf(2f), 0f, 0, 0f, 0, 0f));
            } else {
                mTopTape.setVisibility(GONE);
                mBottomTape.setVisibility(GONE);
                setBackground(ui.rounded(fillBg, inkColor, 14));
            }
        }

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

        public TextView addActionChip(String label) {
            if (mAction != null) {
                mBody.removeView(mAction);
            }
            boolean original = ui.isEva() && ui.p.themeMode == EvaPalette.THEME_ORIGINAL;
            int bg = original ? 0xFF120100 : ui.p.card;
            int fg = original ? (mDanger ? 0xFFFF3A30 : 0xFFF08724) : ui.p.text;
            mAction = ui.chip(label, bg, fg, fg);
            mAction.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            lp.topMargin = ui.dp(8);
            mBody.addView(mAction, lp);
            return mAction;
        }
    }

    /** 原版平顶 Emergency Hex 徽章（▲ / ! / ▼）。 */
    private static final class EmergencyHexBadge extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int mHexColor = 0xFF120100;
        private int mMarkColor = 0xFFE31C18;

        EmergencyHexBadge(EvaUi ui) {
            super(ui.ctx);
            fill.setStyle(Paint.Style.FILL);
            ink.setStyle(Paint.Style.FILL);
            ink.setTextAlign(Paint.Align.CENTER);
            ink.setTypeface(Typeface.DEFAULT_BOLD);
        }

        void setColors(int hexColor, int markColor) {
            mHexColor = hexColor;
            mMarkColor = markColor;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float rx = Math.min(w * 0.48f, h * 0.56f);
            float ry = rx * 0.866f;

            // 平顶正六边形（左右为尖角，上下为水平边，对齐 EvaEmergencyHex）
            Path hex = new Path();
            hex.moveTo(cx - rx, cy);
            hex.lineTo(cx - rx * 0.5f, cy - ry);
            hex.lineTo(cx + rx * 0.5f, cy - ry);
            hex.lineTo(cx + rx, cy);
            hex.lineTo(cx + rx * 0.5f, cy + ry);
            hex.lineTo(cx - rx * 0.5f, cy + ry);
            hex.close();

            fill.setColor(mHexColor);
            canvas.drawPath(hex, fill);

            ink.setColor(mMarkColor);
            // 上 ▲
            Path up = new Path();
            up.moveTo(cx, cy - ry * 0.72f);
            up.lineTo(cx + rx * 0.24f, cy - ry * 0.30f);
            up.lineTo(cx - rx * 0.24f, cy - ry * 0.30f);
            up.close();
            canvas.drawPath(up, ink);

            // 下 ▼
            Path dn = new Path();
            dn.moveTo(cx, cy + ry * 0.72f);
            dn.lineTo(cx + rx * 0.24f, cy + ry * 0.30f);
            dn.lineTo(cx - rx * 0.24f, cy + ry * 0.30f);
            dn.close();
            canvas.drawPath(dn, ink);

            // 中横条
            ink.setTextSize(ry * 0.52f);
            Paint.FontMetrics fm = ink.getFontMetrics();
            canvas.drawText("!", cx, cy - (fm.ascent + fm.descent) * 0.5f, ink);
        }
    }

    /** 紧凑多列扇区状态表 + 对齐状态 LED + 实心告警状态牌。 */
    public static final class SectorTableView extends LinearLayout {
        private final EvaUi ui;
        private String[] mColumns = new String[0];
        private final List<Integer> mRowColors = new ArrayList<>();
        private final List<String[]> mRowCells = new ArrayList<>();

        public SectorTableView(EvaUi ui) {
            super(ui.ctx);
            this.ui = ui;
            setOrientation(VERTICAL);
            setBackground(ui.chamfer(ui.p.card, ui.p.border, ui.p.cutDp, false, 0));
            setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        }

        public SectorTableView setColumns(String... columns) {
            mColumns = columns != null ? columns : new String[0];
            rebuild();
            return this;
        }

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
                TextView led = ui.mono("■", 9.5f, ui.p.accent, true);
                led.setGravity(Gravity.CENTER);
                head.addView(led, new LinearLayout.LayoutParams(ledSlotW, ViewGroup.LayoutParams.WRAP_CONTENT));
                for (String c : mColumns) {
                    TextView tv = ui.mono(c, 9.5f, ui.p.accent, true);
                    tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    head.addView(tv, colLp());
                }
                addView(head);
                View hSep = new View(ui.ctx);
                hSep.setBackgroundColor(ui.isEva() ? ui.p.accent : ui.p.border);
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
                ledV.setBackground(new SquareLed(ledColor != 0 ? ledColor : ui.p.border, 0f));
                ledWrap.addView(ledV, new LinearLayout.LayoutParams(ui.dp(8), ui.dp(8)));
                row.addView(ledWrap, new LinearLayout.LayoutParams(ledSlotW, ViewGroup.LayoutParams.WRAP_CONTENT));

                int colCount = Math.max(mColumns.length, cells.length);
                for (int c = 0; c < colCount; c++) {
                    String cell = c < cells.length ? cells[c] : "";
                    boolean isLast = (c == colCount - 1);
                    if (isLast && ledColor != 0 && ui.isEva()) {
                        // 对齐 EvaStatusPlate：告警态实心反白，其余线框实色字
                        boolean isAlert = (ledColor == ui.p.red);
                        TextView plate = ui.mono(cell, 9.5f, isAlert ? ui.p.textOnAccent : ledColor, true);
                        plate.setGravity(Gravity.CENTER);
                        plate.setPadding(ui.dp(6), ui.dp(2), ui.dp(6), ui.dp(2));
                        plate.setBackground(ui.chamfer(isAlert ? ledColor : 0, ledColor, 0));
                        LinearLayout wrap = new LinearLayout(ui.ctx);
                        wrap.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        wrap.setPadding(0, ui.dp(4), 0, ui.dp(4));
                        wrap.addView(plate);
                        row.addView(wrap, colLp());
                    } else {
                        int textColor = (isLast && ledColor != 0) ? ledColor : ui.p.text;
                        TextView tv = ui.mono(cell, 10f, textColor, isLast);
                        tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        tv.setPadding(0, ui.dp(5), 0, ui.dp(5));
                        row.addView(tv, colLp());
                    }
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
            setBackground(ui.chamfer(ui.p.surface, ui.p.border, 0));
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

            gridPaint.setColor(EvaPalette.withAlpha(ui.p.gridLine, 120));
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

    /** 步进滑块（EVA 模式为 0px 纯直角刻度槽 + 实心方块滑块，标准模式为圆角轨道）。 */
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

            mThumbW = ui.dp(16);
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
                stroke.setStrokeWidth(Math.max(1f, ui.dpf(1.2f)));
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
                float corner = ui.isEva() ? 0f : ui.dpf(6f);

                RectF trackR = new RectF(slotLeft, top, slotLeft + usable, bot);
                fill.setColor(ui.p.surface);
                canvas.drawRoundRect(trackR, corner, corner, fill);

                int idx = Math.max(0, Math.min(steps, (mValue - mMin) / Math.max(1, mStep)));
                float thumbCenterX = slotLeft + idx * slot;
                if (thumbCenterX > slotLeft + 1f) {
                    fill.setColor(ui.isEva() ? ui.p.accent : ui.p.accent);
                    canvas.drawRoundRect(new RectF(slotLeft, top, thumbCenterX, bot), corner, corner, fill);
                }

                stroke.setColor(ui.isEva() ? ui.p.accent : ui.p.border);
                canvas.drawRoundRect(trackR, corner, corner, stroke);

                tickPaint.setColor(ui.p.borderBright);
                int tickStride = steps > 12 ? Math.max(1, steps / 10) : 1;
                for (int i = 0; i <= steps; i += tickStride) {
                    float tx = slotLeft + i * slot;
                    canvas.drawLine(tx, top - ui.dpf(2.5f), tx, top, tickPaint);
                    canvas.drawLine(tx, bot, tx, bot + ui.dpf(2.5f), tickPaint);
                }

                float sx = thumbCenterX - mThumbW * 0.5f;
                float syTop = ui.dpf(2f);
                float syBot = h - ui.dpf(2f);
                fill.setColor(ui.isEva() ? ui.p.text : ui.p.accent);
                stroke.setColor(ui.isEva() ? ui.p.accent : ui.p.card);
                RectF thumbR = new RectF(sx, syTop, sx + mThumbW, syBot);
                canvas.drawRoundRect(thumbR, corner, corner, fill);
                canvas.drawRoundRect(thumbR, corner, corner, stroke);
            }
        }
    }
}
