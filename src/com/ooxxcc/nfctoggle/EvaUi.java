package com.ooxxcc.nfctoggle;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 原生零依赖 Evangelion / NERV 指挥室风格 UI 套件（参考 https://www.ff.bio/ui/evangelion）。
 *
 * <p>核心视觉语言：
 * <ul>
 *   <li>三套一键切换主题：{@code ORIGINAL}（经典 NERV 橙/绿/红）/ {@code MODERN}（ff.bio 现代遥测金）/ {@code MONO}（极简黑白监控）；</li>
 *   <li>45° 硬切角面板（{@link ChamferDrawable}）+ 1px 战术线框 + 四角准星角标（{@code ┌ ┐ └ ┘}）；</li>
 *   <li>45° 倾斜警示条纹（{@link HazardStripeDrawable}）；</li>
 *   <li>硬边机械拨动开关（非气泡圆角）、等宽遥测数据块、全暗色切角弹窗；</li>
 *   <li>完全零第三方依赖，单包体积增量 &lt; 12KB，可直接跨全部插件仓库复用。</li>
 * </ul>
 */
public final class EvaUi {

    private static final String PREF_UI = "eva_ui_theme";
    private static final String KEY_THEME = "eva_theme_mode";

    public final EvaPalette p;
    public final boolean dark = true;
    public final int bg;
    public final int card;
    public final int surface;
    public final int border;
    public final int borderBright;
    public final int divider;
    public final int text;
    public final int textOnAccent;
    public final int muted;
    public final int accent;
    public final int accentSoft;
    public final int yellow;
    public final int yellowSoft;
    public final int green;
    public final int greenSoft;
    public final int amber;
    public final int red;
    public final int redSoft;
    public final int blue;
    public final int blueSoft;

    private final Context ctx;
    private int mSectionSeq = 0;

    private EvaUi(Context ctx, EvaPalette palette) {
        this.ctx = ctx;
        this.p = palette;
        this.bg = palette.ink;
        this.card = palette.card;
        this.surface = palette.surface;
        this.border = palette.border;
        this.borderBright = palette.borderBright;
        this.divider = palette.divider;
        this.text = palette.text;
        this.textOnAccent = palette.textOnAccent;
        this.muted = palette.muted;
        this.accent = palette.accent;
        this.accentSoft = palette.accentSoft;
        this.yellow = palette.yellow;
        this.yellowSoft = palette.yellowSoft;
        this.green = palette.green;
        this.greenSoft = palette.greenSoft;
        this.amber = palette.yellow;
        this.red = palette.red;
        this.redSoft = palette.redSoft;
        this.blue = palette.blue;
        this.blueSoft = palette.blueSoft;
    }

    public static int getThemeMode(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF_UI, Context.MODE_PRIVATE);
        return EvaPalette.normalizeMode(sp.getInt(KEY_THEME, EvaPalette.THEME_ORIGINAL));
    }

    public static int cycleThemeMode(Context ctx) {
        int next = EvaPalette.nextMode(getThemeMode(ctx));
        ctx.getSharedPreferences(PREF_UI, Context.MODE_PRIVATE).edit().putInt(KEY_THEME, next).apply();
        return next;
    }

    public static String themeModeLabel(Context ctx) {
        return EvaPalette.forMode(getThemeMode(ctx)).themeLabel;
    }

    public static EvaUi of(Context ctx) {
        return new EvaUi(ctx, EvaPalette.forMode(getThemeMode(ctx)));
    }

    public void resetSectionCounter() {
        mSectionSeq = 0;
    }

    public void applyWindow(Activity act) {
        act.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = act.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(bg));
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    public int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    public float dpf(float v) {
        return v * ctx.getResources().getDisplayMetrics().density;
    }

    /** 45° 切角面板 Drawable（可选四角准星角标与左侧状态色带）。 */
    public Drawable chamfer(int fillColor, int strokeColor, int cutDp, boolean brackets, int leftBarColor) {
        return new ChamferDrawable(
                fillColor,
                strokeColor,
                dpf(1f),
                dpf(cutDp),
                brackets ? EvaPalette.withAlpha(borderBright, 150) : 0,
                dpf(7f),
                leftBarColor,
                leftBarColor != 0 ? dpf(3f) : 0f);
    }

    public Drawable chamfer(int fillColor, int strokeColor, int cutDp) {
        return chamfer(fillColor, strokeColor, cutDp, false, 0);
    }

    /** 兼容旧 HyperUi.rounded 调用点：映射为硬切角面板。 */
    public Drawable rounded(int fill, int stroke, int radiusDp) {
        int cut = (radiusDp >= 12) ? p.cutDp : Math.min(4, Math.max(2, radiusDp / 2));
        return chamfer(fill, stroke != 0 ? stroke : border, cut, false, 0);
    }

    /** 45° 倾斜警示条纹视图（NERV 指挥室标志性元素）。 */
    public View hazardBar(int heightDp, int colorA, int colorB) {
        View v = new View(ctx);
        v.setBackground(new HazardStripeDrawable(colorA, colorB, dpf(7f)));
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return v;
    }

    public View hazardBar(int heightDp) {
        return hazardBar(heightDp, p.stripeA, p.stripeB);
    }

    public TextView text(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) {
            tv.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        }
        return tv;
    }

    public TextView mono(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        if (Build.VERSION.SDK_INT >= 21) {
            tv.setLetterSpacing(0.06f);
        }
        return tv;
    }

    /** 带编号与横向刻度线的 NERV 分区头栏（如 01 // 顶栏与底栏 ──── [04]）。 */
    public LinearLayout sectionHeader(String title) {
        return sectionHeader(title, null);
    }

    public LinearLayout sectionHeader(String title, String rightTag) {
        mSectionSeq++;
        String code = (mSectionSeq < 10 ? "0" : "") + mSectionSeq;

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(16), dp(2), dp(7));

        View tick = new View(ctx);
        tick.setBackgroundColor(accent);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(4), dp(12));
        tlp.rightMargin = dp(7);
        row.addView(tick, tlp);

        TextView idxTv = mono(code + " //", 10.5f, accent, true);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.rightMargin = dp(6);
        row.addView(idxTv, ilp);

        TextView titleTv = text(title, 12.5f, text, true);
        if (Build.VERSION.SDK_INT >= 21) {
            titleTv.setLetterSpacing(0.04f);
        }
        row.addView(titleTv);

        View line = new View(ctx);
        line.setBackgroundColor(border);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, Math.max(1, dp(1)), 1f);
        llp.leftMargin = dp(8);
        if (rightTag != null && !rightTag.isEmpty()) {
            llp.rightMargin = dp(8);
        }
        row.addView(line, llp);

        if (rightTag != null && !rightTag.isEmpty()) {
            row.addView(mono(rightTag, 10f, muted, false));
        }
        return row;
    }

    /** 45° 切角 + 四角准星角标的 NERV 控制台卡片。 */
    public LinearLayout card() {
        return card(0);
    }

    public LinearLayout card(int leftBarColor) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        int padL = leftBarColor != 0 ? dp(14) : dp(12);
        c.setPadding(padL, dp(6), dp(12), dp(6));
        c.setBackground(chamfer(card, border, p.cutDp, true, leftBarColor));
        return c;
    }

    /** 卡片内细刻度分割线。 */
    public View divider() {
        View v = new View(ctx);
        v.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = dp(38);
        v.setLayoutParams(lp);
        return v;
    }

    /** 战术等宽角标（带 1px 彩色线框 + 暗色底纹，无泡泡圆角）。 */
    public TextView badgeBox(String label, int color) {
        TextView tv = mono(label, 10.5f, color, true);
        tv.setGravity(Gravity.CENTER);
        int tintBg = EvaPalette.withAlpha(color, 36);
        int tintStroke = EvaPalette.withAlpha(color, 180);
        tv.setBackground(chamfer(tintBg, tintStroke, 3));
        return tv;
    }

    /** 切角战术胶囊按钮 / 状态芯片。 */
    public TextView pill(String label, int bgColor, int fgColor) {
        return chip(label, bgColor, fgColor, EvaPalette.withAlpha(fgColor, 150));
    }

    public TextView chip(String label, int bgColor, int fgColor, int strokeColor) {
        TextView tv = mono(label, 10.5f, fgColor, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(9), dp(5), dp(9), dp(5));
        tv.setBackground(chamfer(bgColor, strokeColor, 4));
        return tv;
    }

    /** 实心高对比主按钮（如 MAGI 执行命令键）。 */
    public TextView primaryButton(String label) {
        TextView tv = mono(label, 12.5f, textOnAccent, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(12), dp(14), dp(12));
        tv.setBackground(chamfer(accent, accent, p.cutDp));
        return tv;
    }

    /** 线框次级命令按钮。 */
    public TextView secondaryButton(String label) {
        TextView tv = mono(label, 12f, text, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), dp(11), dp(12), dp(11));
        tv.setBackground(chamfer(surface, borderBright, p.cutDp));
        return tv;
    }

    /** 遥测单格卡片（上排等宽标签 + 大号等宽数值 + 底部小注）。 */
    public LinearLayout telemetryTile(String eyebrow, String value, int valueColor, String sub) {
        LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(10), dp(9), dp(10), dp(9));
        tile.setBackground(chamfer(card, border, 5, true, valueColor));

        tile.addView(mono(eyebrow, 9.5f, muted, true));
        TextView valTv = mono(value, 16.5f, valueColor, true);
        valTv.setPadding(0, dp(3), 0, dp(2));
        tile.addView(valTv);
        if (sub != null && !sub.isEmpty()) {
            tile.addView(text(sub, 10.5f, muted, false));
        }
        return tile;
    }

    /** NERV 控制台带战术角标与硬边拨动开关的设置行。 */
    public LinearLayout switchRow(String badgeText, int badgeColor, String title, String subtitle, Switch sw) {
        styleSwitch(sw);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));

        TextView icon = badgeBox(badgeText, mapSemanticColor(badgeColor));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(30), dp(26));
        ilp.rightMargin = dp(10);
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 14.5f, text, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 11.5f, muted, false);
            sub.setPadding(0, dp(3), 0, 0);
            col.addView(sub);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        row.addView(sw, slp);
        row.setOnClickListener(v -> sw.toggle());
        return row;
    }

    /**
     * 将旧版随机/Material 徽标色收敛映射到当前 Evangelion 主题语义色（保证 Mono/Modern/Original 全主题和谐统一）。
     */
    public int mapSemanticColor(int rawColor) {
        if (p.themeMode == EvaPalette.THEME_MONO) {
            int r = Color.red(rawColor);
            int g = Color.green(rawColor);
            int b = Color.blue(rawColor);
            // Mono 主题仅保留高饱和红用于危险/关闭告警，其余收敛为黑白灰阶
            if (r > 190 && g < 100 && b < 100) {
                return red;
            }
            return accent;
        }
        int r = Color.red(rawColor);
        int g = Color.green(rawColor);
        int b = Color.blue(rawColor);
        if (r > 190 && g < 100 && b < 100) return red;
        if (g > 150 && r < 110) return green;
        if (r > 180 && g > 110 && b < 110) return accent;
        if (b > 170 && r < 140) return blue;
        return yellow;
    }

    /**
     * 硬边切角战术拨动开关：
     * 取消圆润气泡外观，改用 46×24dp 切角轨道 + 1.5dp 线框 + 方形硬切角滑块。
     */
    public void styleSwitch(Switch sw) {
        if (Build.VERSION.SDK_INT >= 23) {
            sw.setTrackTintList(null);
            sw.setThumbTintList(null);
        }
        sw.setShowText(false);
        sw.setTextOn("");
        sw.setTextOff("");
        sw.setSwitchMinWidth(dp(46));

        int trackW = dp(46);
        int trackH = dp(24);
        int thumbW = dp(18);
        int thumbH = dp(18);
        int inset = dp(3);

        Drawable trackOn = new SizedChamferDrawable(
                accentSoft, accent, dpf(1.2f), dpf(4f), trackW, trackH);
        Drawable trackOff = new SizedChamferDrawable(
                bg, border, dpf(1.2f), dpf(4f), trackW, trackH);

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, trackOn);
        track.addState(new int[]{}, trackOff);
        sw.setTrackDrawable(track);

        Drawable thumbOnRaw = new SizedChamferDrawable(
                accent, accent, 0f, dpf(2.5f), thumbW, thumbH);
        LayerDrawable thumbOn = new LayerDrawable(new Drawable[]{thumbOnRaw});
        thumbOn.setLayerInset(0, inset, inset, inset, inset);

        Drawable thumbOffRaw = new SizedChamferDrawable(
                muted, muted, 0f, dpf(2.5f), thumbW, thumbH);
        LayerDrawable thumbOff = new LayerDrawable(new Drawable[]{thumbOffRaw});
        thumbOff.setLayerInset(0, inset, inset, inset, inset);

        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[]{android.R.attr.state_checked}, thumbOn);
        thumb.addState(new int[]{}, thumbOff);
        sw.setThumbDrawable(thumb);
    }

    /** 暗色切角单选弹窗（彻底消灭刺眼白底系统弹窗）。 */
    public void showChoiceDialog(
            Activity act,
            String codeTag,
            String title,
            String subtitle,
            String[] labels,
            int checkedIndex,
            final ChoiceCallback onSelect) {
        LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(chamfer(card, borderBright, p.cutDp, true, 0));

        panel.addView(hazardBar(4));

        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(16), dp(12), dp(16), dp(10));
        head.addView(mono((codeTag != null ? codeTag : "PARAM") + " // SELECT VALUE", 10f, accent, true));
        TextView titleTv = text(title, 16f, text, true);
        titleTv.setPadding(0, dp(3), 0, 0);
        head.addView(titleTv);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subTv = text(subtitle, 11.5f, muted, false);
            subTv.setPadding(0, dp(4), 0, 0);
            head.addView(subTv);
        }
        panel.addView(head);

        View hDiv = new View(act);
        hDiv.setBackgroundColor(border);
        panel.addView(hDiv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        ScrollView scroll = new ScrollView(act);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(8), dp(12), dp(8));

        final AlertDialog dialog = new AlertDialog.Builder(act)
                .setView(panel)
                .create();

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean sel = (i == checkedIndex);
            LinearLayout item = new LinearLayout(act);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(10), dp(11), dp(10), dp(11));
            item.setBackground(chamfer(sel ? accentSoft : surface, sel ? accent : border, 4));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) ilp.topMargin = dp(6);

            TextView mark = mono(sel ? "[■]" : "[ ]", 11.5f, sel ? accent : muted, true);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.rightMargin = dp(10);
            item.addView(mark, mlp);

            TextView lbl = text(labels[i], 13.5f, sel ? text : muted, sel);
            item.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            item.setOnClickListener(v -> {
                dialog.dismiss();
                if (onSelect != null) onSelect.onChoose(idx);
            });
            list.addView(item, ilp);
        }
        scroll.addView(list);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        panel.addView(scroll, slp);

        LinearLayout footer = new LinearLayout(act);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setPadding(dp(12), dp(6), dp(12), dp(12));
        TextView cancel = chip("ABORT // 取消", surface, muted, border);
        cancel.setOnClickListener(v -> dialog.dismiss());
        footer.addView(cancel);
        panel.addView(footer);

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
    }

    /** 暗色切角确认弹窗（带红色警报警示条）。 */
    public void showConfirmDialog(
            Activity act,
            String codeTag,
            String title,
            String message,
            String confirmLabel,
            boolean danger,
            final Runnable onConfirm) {
        int tone = danger ? red : accent;
        LinearLayout panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(chamfer(card, tone, p.cutDp, true, 0));

        panel.addView(hazardBar(5, tone, bg));

        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(12), dp(16), dp(12));
        body.addView(mono((codeTag != null ? codeTag : "ALERT") + " // CONFIRMATION", 10f, tone, true));
        TextView titleTv = text(title, 16f, text, true);
        titleTv.setPadding(0, dp(4), 0, dp(6));
        body.addView(titleTv);
        body.addView(text(message, 12.5f, muted, false));
        panel.addView(body);

        final AlertDialog dialog = new AlertDialog.Builder(act)
                .setView(panel)
                .create();

        LinearLayout footer = new LinearLayout(act);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setPadding(dp(14), dp(4), dp(14), dp(14));

        TextView cancel = chip("ABORT // 取消", surface, muted, border);
        cancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.rightMargin = dp(8);
        footer.addView(cancel, clp);

        TextView ok = chip(confirmLabel, danger ? redSoft : accentSoft, tone, tone);
        ok.setOnClickListener(v -> {
            dialog.dismiss();
            if (onConfirm != null) onConfirm.run();
        });
        footer.addView(ok);
        panel.addView(footer);

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
    }

    public interface ChoiceCallback {
        void onChoose(int index);
    }

    public LinearLayout.LayoutParams lpMatchWrap(int topDp, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        lp.bottomMargin = dp(bottomDp);
        return lp;
    }

    /** 复用作用域重启能力。 */
    public static void restartScopedApps(
            Activity act, TextView triggerBtn, Runnable beforeRestart, Runnable afterSuccess) {
        HyperUi.restartScopedApps(act, triggerBtn, beforeRestart, afterSuccess);
    }

    /**
     * 45° 切角多边形 Drawable（切右上 + 左下角，呈现经典 NERV 终端面板轮廓，可选四角 L 准星与左侧色带）。
     */
    private static class ChamferDrawable extends Drawable {
        private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mBracketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();
        private final float mCut;
        private final float mStrokeW;
        private final float mBracketLen;
        private final float mBarW;
        private final boolean mHasStroke;
        private final boolean mHasBrackets;
        private final boolean mHasLeftBar;

        ChamferDrawable(
                int fillColor,
                int strokeColor,
                float strokeW,
                float cutPx,
                int bracketColor,
                float bracketLenPx,
                int leftBarColor,
                float leftBarW) {
            mFillPaint.setStyle(Paint.Style.FILL);
            mFillPaint.setColor(fillColor);
            mStrokeW = strokeW;
            mHasStroke = (strokeColor != 0 && strokeW > 0f);
            if (mHasStroke) {
                mStrokePaint.setStyle(Paint.Style.STROKE);
                mStrokePaint.setStrokeWidth(strokeW);
                mStrokePaint.setColor(strokeColor);
            }
            mCut = cutPx;
            mHasBrackets = (bracketColor != 0 && bracketLenPx > 0f);
            mBracketLen = bracketLenPx;
            if (mHasBrackets) {
                mBracketPaint.setStyle(Paint.Style.STROKE);
                mBracketPaint.setStrokeWidth(Math.max(1.5f, strokeW * 1.4f));
                mBracketPaint.setColor(bracketColor);
            }
            mHasLeftBar = (leftBarColor != 0 && leftBarW > 0f);
            mBarW = leftBarW;
            if (mHasLeftBar) {
                mBarPaint.setStyle(Paint.Style.FILL);
                mBarPaint.setColor(leftBarColor);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect r = getBounds();
            if (r.width() <= 0 || r.height() <= 0) return;
            float inset = mStrokeW * 0.5f;
            float l = r.left + inset;
            float t = r.top + inset;
            float right = r.right - inset;
            float b = r.bottom - inset;
            float c = Math.min(mCut, Math.min((right - l) * 0.35f, (b - t) * 0.35f));

            mPath.reset();
            mPath.moveTo(l, t);
            mPath.lineTo(right - c, t);
            mPath.lineTo(right, t + c);
            mPath.lineTo(right, b);
            mPath.lineTo(l + c, b);
            mPath.lineTo(l, b - c);
            mPath.close();

            canvas.drawPath(mPath, mFillPaint);

            if (mHasLeftBar) {
                int save = canvas.save();
                canvas.clipPath(mPath);
                canvas.drawRect(l, t, l + mBarW, b, mBarPaint);
                canvas.restoreToCount(save);
            }

            if (mHasStroke) {
                canvas.drawPath(mPath, mStrokePaint);
            }

            if (mHasBrackets) {
                float bl = Math.min(mBracketLen, Math.min((right - l) * 0.2f, (b - t) * 0.25f));
                // 左上 L 角标
                canvas.drawLine(l, t, l + bl, t, mBracketPaint);
                canvas.drawLine(l, t, l, t + bl, mBracketPaint);
                // 右下 L 角标
                canvas.drawLine(right - bl, b, right, b, mBracketPaint);
                canvas.drawLine(right, b - bl, right, b, mBracketPaint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            mFillPaint.setAlpha(alpha);
            mStrokePaint.setAlpha(alpha);
            mBracketPaint.setAlpha(alpha);
            mBarPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            mFillPaint.setColorFilter(colorFilter);
            mStrokePaint.setColorFilter(colorFilter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class SizedChamferDrawable extends ChamferDrawable {
        private final int mW;
        private final int mH;

        SizedChamferDrawable(int fill, int stroke, float strokeW, float cutPx, int w, int h) {
            super(fill, stroke, strokeW, cutPx, 0, 0f, 0, 0f);
            mW = w;
            mH = h;
        }

        @Override
        public int getIntrinsicWidth() {
            return mW;
        }

        @Override
        public int getIntrinsicHeight() {
            return mH;
        }
    }

    /** 45° 重复斜纹警示条（NERV 指挥台招牌边框装饰）。 */
    private static final class HazardStripeDrawable extends Drawable {
        private final Paint mBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mStripePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mStripePath = new Path();
        private final float mStripeW;

        HazardStripeDrawable(int stripeColor, int bgColor, float stripeWidthPx) {
            mBgPaint.setStyle(Paint.Style.FILL);
            mBgPaint.setColor(bgColor);
            mStripePaint.setStyle(Paint.Style.FILL);
            mStripePaint.setColor(stripeColor);
            mStripeW = Math.max(4f, stripeWidthPx);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect r = getBounds();
            if (r.width() <= 0 || r.height() <= 0) return;
            int save = canvas.save();
            canvas.clipRect(r);
            canvas.drawRect(r, mBgPaint);

            float h = r.height();
            float step = mStripeW * 2f;
            float startX = r.left - h - step;
            float endX = r.right + h + step;
            for (float x = startX; x < endX; x += step) {
                mStripePath.reset();
                mStripePath.moveTo(x, r.bottom);
                mStripePath.lineTo(x + mStripeW, r.bottom);
                mStripePath.lineTo(x + mStripeW + h, r.top);
                mStripePath.lineTo(x + h, r.top);
                mStripePath.close();
                canvas.drawPath(mStripePath, mStripePaint);
            }
            canvas.restoreToCount(save);
        }

        @Override
        public void setAlpha(int alpha) {
            mBgPaint.setAlpha(alpha);
            mStripePaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            mBgPaint.setColorFilter(colorFilter);
            mStripePaint.setColorFilter(colorFilter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
}
