package com.ooxxcc.evaui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 独立零依赖双皮肤 UI 门面：
 * <ul>
 *   <li><b>标准界面（默认）</b>：跟随系统深浅色的现代原生简洁圆角设置界面（无警示条纹/硬切角/指挥室代号）；</li>
 *   <li><b>EVA 指挥室界面（可选）</b>：参考 ff.bio/ui/evangelion，支持 ORIGINAL / MODERN / MONO 三套配色，
 *       45° 硬切角面板、警示条纹、硬边机械拨动开关与 9 类 {@link EvaTelemetryViews} 特色控件。</li>
 * </ul>
 *
 * <p>零 Xposed / 零第三方依赖，跨全部插件仓统一复用；各应用通过 {@link #addAppearanceSection(Activity, LinearLayout)}
 * 在设置页内提供一键切换开关。</p>
 */
public final class EvaUi {

    private static final String PREF_UI = "eva_ui_theme";
    private static final String KEY_THEME = "eva_theme_mode";
    private static final String KEY_EVA_ENABLED = "eva_style_enabled";

    public final EvaPalette p;
    public final boolean evaMode;
    public final boolean dark;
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

    final Context ctx;
    private int mSectionSeq = 0;

    private EvaUi(Context ctx, EvaPalette palette) {
        this.ctx = ctx;
        this.p = palette;
        this.evaMode = !palette.standard;
        this.dark = palette.dark;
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

    // ---- 双皮肤与主题持久化 ----

    /** 是否已开启 EVA 指挥室主题（默认 false = 标准简洁界面）。 */
    public static boolean isEvaEnabled(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF_UI, Context.MODE_PRIVATE);
        return sp.getBoolean(KEY_EVA_ENABLED, false);
    }

    public static void setEvaEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREF_UI, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_EVA_ENABLED, enabled)
                .commit();
    }

    public static int getThemeMode(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF_UI, Context.MODE_PRIVATE);
        return EvaPalette.normalizeMode(sp.getInt(KEY_THEME, EvaPalette.THEME_ORIGINAL));
    }

    public static void setThemeMode(Context ctx, int mode) {
        ctx.getSharedPreferences(PREF_UI, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_THEME, EvaPalette.normalizeMode(mode))
                .commit();
    }

    public static int cycleThemeMode(Context ctx) {
        int next = EvaPalette.nextMode(getThemeMode(ctx));
        setThemeMode(ctx, next);
        return next;
    }

    public static String themeModeLabel(Context ctx) {
        if (!isEvaEnabled(ctx)) {
            return "标准界面";
        }
        return EvaPalette.forMode(getThemeMode(ctx)).themeLabel;
    }

    public static boolean isSystemDark(Context ctx) {
        int mask = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask == Configuration.UI_MODE_NIGHT_YES;
    }

    public static EvaUi of(Context ctx) {
        if (isEvaEnabled(ctx)) {
            return new EvaUi(ctx, EvaPalette.forMode(getThemeMode(ctx)));
        }
        return new EvaUi(ctx, isSystemDark(ctx) ? EvaPalette.standardDark() : EvaPalette.standardLight());
    }

    public boolean isEva() {
        return evaMode;
    }

    /** 按当前皮肤返回对应文案：EVA 模式用 evaText，标准模式用 stdText。 */
    public String pick(String evaText, String stdText) {
        return evaMode ? evaText : stdText;
    }

    public void resetSectionCounter() {
        mSectionSeq = 0;
    }

    /**
     * 全面屏无顶栏 Edge-to-Edge 窗口配置：
     * 隐藏系统 ActionBar，透明化状态栏与底部导航条，关闭系统强制对比度蒙层，
     * 延展至挖孔/折叠屏全屏区域并自动同步深浅色系统栏图标。
     */
    @SuppressWarnings("deprecation")
    public void applyWindow(Activity act) {
        try {
            act.requestWindowFeature(Window.FEATURE_NO_TITLE);
        } catch (Throwable ignored) { }
        try {
            if (act.getActionBar() != null) {
                act.getActionBar().hide();
            }
        } catch (Throwable ignored) { }
        Window w = act.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(bg));
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        View decor = w.getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
            applySystemBarAppearance(w);
            decor.post(() -> applySystemBarAppearance(w));
        } else {
            int flags = decor.getSystemUiVisibility()
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (dark) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            } else {
                if (Build.VERSION.SDK_INT >= 23) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                }
                if (Build.VERSION.SDK_INT >= 26) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    private void applySystemBarAppearance(Window w) {
        if (Build.VERSION.SDK_INT < 30 || w == null) return;
        WindowInsetsController ctrl = w.getInsetsController();
        if (ctrl == null) return;
        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        ctrl.setSystemBarsAppearance(dark ? 0 : mask, mask);
    }

    /**
     * 为全面屏页面绑定系统栏与挖孔安全区 Insets：
     * - 无固定顶栏的标准页面：顶部与底部 Insets 加在 {@code scroll} 上并设 {@code clipToPadding=false}，
     *   静止时完美避开状态栏与小白条，滑动时内容无缝穿透；
     * - 带固定顶部区或 EVA 警示条的页面：顶部 Insets 加在 {@code root} 上，底部 Insets 加在 {@code scroll} 上。
     */
    @SuppressWarnings("deprecation")
    public void applyEdgeToEdge(View root, View scroll, boolean fixedTop) {
        if (root == null) return;
        root.setFitsSystemWindows(false);
        final int rL = root.getPaddingLeft();
        final int rT = root.getPaddingTop();
        final int rR = root.getPaddingRight();
        final int rB = root.getPaddingBottom();
        final int sL = scroll != null ? scroll.getPaddingLeft() : 0;
        final int sT = scroll != null ? scroll.getPaddingTop() : 0;
        final int sR = scroll != null ? scroll.getPaddingRight() : 0;
        final int sB = scroll != null ? scroll.getPaddingBottom() : 0;
        if (scroll instanceof ViewGroup) {
            ((ViewGroup) scroll).setClipToPadding(false);
        }
        final boolean topOnRoot = fixedTop || evaMode || scroll == null;
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top;
            int bottom;
            int left;
            int right;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                top = bars.top;
                bottom = Math.max(bars.bottom, ime.bottom);
                left = bars.left;
                right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        top = Math.max(top, cutout.getSafeInsetTop());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        right = Math.max(right, cutout.getSafeInsetRight());
                    }
                }
            }
            if (scroll == null) {
                v.setPadding(rL + left, rT + top, rR + right, rB + bottom);
            } else if (topOnRoot) {
                v.setPadding(rL + left, rT + top, rR + right, rB);
                scroll.setPadding(sL, sT, sR, sB + bottom);
            } else {
                v.setPadding(rL + left, rT, rR + right, rB);
                scroll.setPadding(sL, sT + top, sR, sB + bottom);
            }
            return insets;
        });
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                v.requestApplyInsets();
            }

            @Override
            public void onViewDetachedFromWindow(View v) { }
        });
        if (root.isAttachedToWindow()) {
            root.requestApplyInsets();
        }
    }

    public int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    public float dpf(float v) {
        return v * ctx.getResources().getDisplayMetrics().density;
    }

    // ---- 基础几何工厂 ----

    private Drawable makeStandardRounded(int fillColor, int strokeColor, int radiusDp, int strokeDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dpf(radiusDp));
        gd.setColor(fillColor);
        if (strokeColor != 0 && strokeDp > 0) {
            gd.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        }
        return gd;
    }

    /**
     * EVA 模式下严格遵循官方 0px 纯直角粗实线框（Flat, saturated, thick, boxed，无八角切角、无赛博准星）；
     * 标准模式下自动映射为干净的现代圆角矩形。
     */
    public Drawable chamfer(int fillColor, int strokeColor, int cutDp, boolean brackets, int leftBarColor) {
        if (!evaMode) {
            int radius = (cutDp >= 6) ? 14 : (cutDp >= 4 ? 10 : 8);
            int stroke = strokeColor != 0 ? strokeColor : border;
            return makeStandardRounded(fillColor, stroke, radius, 1);
        }
        float strokeW = (p.themeMode == EvaPalette.THEME_ORIGINAL) ? dpf(1.5f) : dpf(1f);
        return new EvaDrawables.ChamferDrawable(
                fillColor,
                strokeColor,
                strokeW,
                0f,
                0,
                0f,
                leftBarColor,
                leftBarColor != 0 ? dpf(3.5f) : 0f);
    }

    public Drawable chamfer(int fillColor, int strokeColor, int cutDp) {
        return chamfer(fillColor, strokeColor, cutDp, false, 0);
    }

    /** 兼容旧 rounded 调用点：标准模式绘制真实圆角，EVA 模式映射为硬切角。 */
    public Drawable rounded(int fill, int stroke, int radiusDp) {
        if (!evaMode) {
            return makeStandardRounded(fill, stroke, radiusDp, stroke != 0 ? 1 : 0);
        }
        int cut = (radiusDp >= 12) ? p.cutDp : Math.min(4, Math.max(2, radiusDp / 2));
        return chamfer(fill, stroke != 0 ? stroke : border, cut, false, 0);
    }

    /** 45° 倾斜警示条纹视图（标准模式下自动隐藏不占位）。 */
    public View hazardBar(int heightDp, int colorA, int colorB) {
        View v = new View(ctx);
        if (!evaMode) {
            v.setVisibility(View.GONE);
            v.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0));
            return v;
        }
        v.setBackground(new EvaDrawables.HazardStripeDrawable(colorA, colorB, dpf(10f)));
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(Math.max(heightDp, 8))));
        return v;
    }

    public View hazardBar(int heightDp) {
        return hazardBar(heightDp, p.stripeA, p.stripeB);
    }

    // ---- 文字 ----

    public TextView text(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) {
            tv.setTypeface(evaMode
                    ? Typeface.create("sans-serif-condensed", Typeface.BOLD)
                    : Typeface.create("sans-serif-medium", Typeface.BOLD));
            if (evaMode && p.themeMode == EvaPalette.THEME_ORIGINAL && sp >= 18f) {
                // 原版 EVA 字幕卡片风格：横向凝缩粗体张力
                tv.setTextScaleX(0.84f);
            }
        }
        return tv;
    }

    /** 原版 EVA 极度横向压扁粗明朝/宋体大字（Matisse EB 风格，scaleX=0.78）。 */
    public TextView mincho(String s, float sp, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.SERIF, Typeface.BOLD);
        if (evaMode) {
            tv.setTextScaleX(0.78f);
        }
        return tv;
    }

    public TextView mono(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (evaMode) {
            tv.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
            if (Build.VERSION.SDK_INT >= 21) {
                tv.setLetterSpacing(0.06f);
            }
        } else {
            tv.setTypeface(bold ? Typeface.create("sans-serif-medium", Typeface.BOLD) : Typeface.SANS_SERIF);
        }
        return tv;
    }

    // ---- 分区头 / 卡片 / 标准分隔 ----

    /** 分区头栏：EVA 模式为编号刻度线，标准模式为干净分组小标题。 */
    public LinearLayout sectionHeader(String title) {
        return sectionHeader(title, null);
    }

    public LinearLayout sectionHeader(String title, String rightTag) {
        mSectionSeq++;
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        if (!evaMode) {
            row.setPadding(dp(4), dp(16), dp(4), dp(7));
            TextView titleTv = text(title, 13f, muted, true);
            row.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (rightTag != null && !rightTag.isEmpty() && !looksLikeEvaCode(rightTag)) {
                row.addView(text(rightTag, 11.5f, muted, false));
            }
            return row;
        }

        String code = (mSectionSeq < 10 ? "0" : "") + mSectionSeq;
        row.setPadding(dp(2), dp(16), dp(2), dp(7));

        // 原版实心反白编号块（如 [01]）
        TextView idxTv = mono(code, 10f, textOnAccent, true);
        idxTv.setGravity(Gravity.CENTER);
        idxTv.setPadding(dp(5), dp(1), dp(5), dp(1));
        idxTv.setBackgroundColor(accent);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.rightMargin = dp(7);
        row.addView(idxTv, ilp);

        TextView titleTv = (p.themeMode == EvaPalette.THEME_ORIGINAL)
                ? mincho(title, 14f, text)
                : text(title, 13f, text, true);
        row.addView(titleTv);

        View line = new View(ctx);
        line.setBackgroundColor(border);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, Math.max(2, dp(1)), 1f);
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

    private static boolean looksLikeEvaCode(String tag) {
        for (int i = 0; i < tag.length(); i++) {
            char c = tag.charAt(i);
            boolean ok = (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '.' || c == '-' || c == '_' || c == ' ';
            if (!ok) return false;
        }
        return true;
    }

    /** 卡片：EVA 模式为 45° 切角准星框，标准模式为 16dp 圆角洁净卡片。 */
    public LinearLayout card() {
        return card(0);
    }

    public LinearLayout card(int leftBarColor) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        if (!evaMode) {
            c.setPadding(dp(16), dp(8), dp(16), dp(8));
            c.setBackground(makeStandardRounded(card, border, 16, 1));
            return c;
        }
        int padL = leftBarColor != 0 ? dp(14) : dp(12);
        c.setPadding(padL, dp(6), dp(12), dp(6));
        c.setBackground(chamfer(card, border, p.cutDp, true, leftBarColor));
        return c;
    }

    /** 卡片内细分割线。 */
    public View divider() {
        View v = new View(ctx);
        v.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.leftMargin = evaMode ? dp(38) : dp(42);
        v.setLayoutParams(lp);
        return v;
    }

    /** 页眉分隔轨：EVA 模式为双色战术细线，标准模式为隐形留白。 */
    public View headerRule() {
        if (!evaMode) {
            View v = new View(ctx);
            v.setVisibility(View.GONE);
            v.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0));
            return v;
        }
        LinearLayout ruleBar = new LinearLayout(ctx);
        ruleBar.setOrientation(LinearLayout.HORIZONTAL);
        View ruleA = new View(ctx);
        ruleA.setBackgroundColor(accent);
        ruleBar.addView(ruleA, new LinearLayout.LayoutParams(dp(56), dp(2)));
        View ruleB = new View(ctx);
        ruleB.setBackgroundColor(border);
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(0, Math.max(1, dp(1)), 1f);
        rblp.gravity = Gravity.BOTTOM;
        ruleBar.addView(ruleB, rblp);
        return ruleBar;
    }

    // ---- 统一外观设置卡片（供所有应用在设置内一键切换标准界面 ↔ EVA 主题） ----

    /**
     * 在任意应用的设置页追加「界面风格」分组与开关卡片：
     * <ul>
     *   <li>默认处于简洁标准界面（跟随系统深浅色）；</li>
     *   <li>打开「EVA 指挥室主题」开关即刻切换为 EVA UI 并自动重建页面；</li>
     *   <li>EVA 主题开启时额外展示「EVA 配色方案」选择行（ORIGINAL / MODERN / MONO）。</li>
     * </ul>
     */
    public void addAppearanceSection(final Activity act, LinearLayout parent) {
        parent.addView(sectionHeader("界面风格", evaMode ? "APPEARANCE" : null));
        LinearLayout appCard = card();

        Switch evaSw = new Switch(act);
        evaSw.setChecked(evaMode);
        evaSw.setOnCheckedChangeListener((btn, checked) -> {
            if (checked != isEvaEnabled(act)) {
                setEvaEnabled(act, checked);
                act.recreate();
            }
        });
        appCard.addView(switchRow(
                "EVA",
                evaMode ? accent : blue,
                "EVA 指挥室主题",
                evaMode
                        ? "已启用 Evangelion / NERV 暗色切角界面，关闭可切回标准简洁风格"
                        : "开启后切换为 Evangelion / NERV 暗色切角风格，当前为跟随系统深浅色的标准界面",
                evaSw));

        if (evaMode) {
            appCard.addView(divider());
            LinearLayout paletteRow = new LinearLayout(act);
            paletteRow.setOrientation(LinearLayout.HORIZONTAL);
            paletteRow.setGravity(Gravity.CENTER_VERTICAL);
            paletteRow.setPadding(0, dp(11), 0, dp(11));

            TextView badge = badgeBox("CLR", yellow);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(30), dp(26));
            blp.rightMargin = dp(10);
            paletteRow.addView(badge, blp);

            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(text("EVA 配色方案", 14.5f, text, true));
            TextView sub = text("在经典橙黑 / 现代金黑 / 极简黑白三套色板间切换", 11.5f, muted, false);
            sub.setPadding(0, dp(2), 0, 0);
            col.addView(sub);
            paletteRow.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView curPill = chip(p.themeLabel, accentSoft, accent, accent);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = dp(8);
            paletteRow.addView(curPill, plp);

            final String[] labels = {
                    "ORIGINAL — 经典 1995 橙黑指挥室",
                    "MODERN — 现代金黑高对比",
                    "MONO — 极简黑白监控终端"
            };
            paletteRow.setOnClickListener(v -> showChoiceDialog(
                    act,
                    "PALETTE",
                    "选择 EVA 配色方案",
                    "立即生效，仅在开启 EVA 主题时应用",
                    labels,
                    getThemeMode(act),
                    idx -> {
                        setThemeMode(act, idx);
                        act.recreate();
                    }));
            appCard.addView(paletteRow);
        }

        parent.addView(appCard, lpMatchWrap(0, 6));
    }

    // ---- 角标 / 按钮 / 遥测块 ----

    /** 图标徽标块：EVA 模式为线框硬切角，标准模式为柔和圆角浅底色块。 */
    public TextView badgeBox(String label, int color) {
        TextView tv = mono(label, evaMode ? 10.5f : 11f, color, true);
        tv.setGravity(Gravity.CENTER);
        if (!evaMode) {
            int tintBg = EvaPalette.withAlpha(color, dark ? 44 : 26);
            tv.setBackground(makeStandardRounded(tintBg, 0, 8, 0));
            return tv;
        }
        int tintBg = EvaPalette.withAlpha(color, 36);
        int tintStroke = EvaPalette.withAlpha(color, 180);
        tv.setBackground(chamfer(tintBg, tintStroke, 3));
        return tv;
    }

    /** 胶囊按钮 / 状态芯片。 */
    public TextView pill(String label, int bgColor, int fgColor) {
        return chip(label, bgColor, fgColor, EvaPalette.withAlpha(fgColor, 150));
    }

    public TextView chip(String label, int bgColor, int fgColor, int strokeColor) {
        TextView tv = mono(label, evaMode ? 10.5f : 11.5f, fgColor, true);
        tv.setGravity(Gravity.CENTER);
        if (!evaMode) {
            tv.setPadding(dp(11), dp(6), dp(11), dp(6));
            tv.setBackground(makeStandardRounded(bgColor, EvaPalette.withAlpha(strokeColor, 90), 999, 1));
            return tv;
        }
        tv.setPadding(dp(9), dp(5), dp(9), dp(5));
        tv.setBackground(chamfer(bgColor, strokeColor, 4));
        return tv;
    }

    /** 实心主操作按钮。 */
    public TextView primaryButton(String label) {
        TextView tv = evaMode
                ? mono(label, 12.5f, textOnAccent, true)
                : text(label, 14f, textOnAccent, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(12), dp(14), dp(12));
        tv.setBackground(evaMode
                ? chamfer(accent, accent, p.cutDp)
                : makeStandardRounded(accent, 0, 12, 0));
        return tv;
    }

    /** 次级操作按钮。 */
    public TextView secondaryButton(String label) {
        TextView tv = evaMode
                ? mono(label, 12f, text, true)
                : text(label, 13.5f, text, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), dp(11), dp(12), dp(11));
        tv.setBackground(evaMode
                ? chamfer(surface, borderBright, p.cutDp)
                : makeStandardRounded(surface, border, 12, 1));
        return tv;
    }

    /** 摘要指标卡片。 */
    public LinearLayout telemetryTile(String eyebrow, String value, int valueColor, String sub) {
        LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        if (!evaMode) {
            tile.setPadding(dp(12), dp(11), dp(12), dp(11));
            tile.setBackground(makeStandardRounded(card, border, 14, 1));
            tile.addView(text(eyebrow, 11f, muted, false));
            TextView valTv = text(value, 17f, valueColor, true);
            valTv.setPadding(0, dp(3), 0, dp(2));
            tile.addView(valTv);
            if (sub != null && !sub.isEmpty()) {
                tile.addView(text(sub, 11f, muted, false));
            }
            return tile;
        }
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

    /** 带图标角标与拨动开关的设置行。 */
    public LinearLayout switchRow(String badgeText, int badgeColor, String title, String subtitle, Switch sw) {
        styleSwitch(sw);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));

        TextView icon = badgeBox(badgeText, mapSemanticColor(badgeColor));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                evaMode ? dp(30) : dp(32), evaMode ? dp(26) : dp(30));
        ilp.rightMargin = dp(10);
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 14.5f, text, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 12f, muted, false);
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

    /** 将徽标色收敛映射到当前色板语义色。 */
    public int mapSemanticColor(int rawColor) {
        if (p.themeMode == EvaPalette.THEME_MONO) {
            int r = Color.red(rawColor);
            int g = Color.green(rawColor);
            int b = Color.blue(rawColor);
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
        if (r > 180 && g > 110 && b < 110) return evaMode ? accent : yellow;
        if (b > 170 && r < 140) return blue;
        return evaMode ? yellow : accent;
    }

    /**
     * 拨动开关样式：
     * 标准模式为圆润胶囊轨道 + 圆形滑块；EVA 模式为 45° 硬切角机械轨道 + 方形切角滑块。
     */
    public void styleSwitch(Switch sw) {
        if (Build.VERSION.SDK_INT >= 23) {
            sw.setTrackTintList(null);
            sw.setThumbTintList(null);
        }
        sw.setShowText(false);
        sw.setTextOn("");
        sw.setTextOff("");

        if (!evaMode) {
            sw.setSwitchMinWidth(dp(48));
            int trackW = dp(48);
            int trackH = dp(26);
            int thumbD = dp(20);
            int inset = dp(3);

            GradientDrawable trOn = new GradientDrawable();
            trOn.setShape(GradientDrawable.RECTANGLE);
            trOn.setCornerRadius(dpf(13f));
            trOn.setColor(accent);
            trOn.setSize(trackW, trackH);

            GradientDrawable trOff = new GradientDrawable();
            trOff.setShape(GradientDrawable.RECTANGLE);
            trOff.setCornerRadius(dpf(13f));
            trOff.setColor(dark ? 0xFF363D4D : 0xFFD5DCE6);
            trOff.setSize(trackW, trackH);

            StateListDrawable track = new StateListDrawable();
            track.addState(new int[]{android.R.attr.state_checked}, trOn);
            track.addState(new int[]{}, trOff);
            sw.setTrackDrawable(track);

            GradientDrawable thOnRaw = new GradientDrawable();
            thOnRaw.setShape(GradientDrawable.OVAL);
            thOnRaw.setColor(0xFFFFFFFF);
            thOnRaw.setSize(thumbD, thumbD);
            LayerDrawable thumbOn = new LayerDrawable(new Drawable[]{thOnRaw});
            thumbOn.setLayerInset(0, inset, inset, inset, inset);

            GradientDrawable thOffRaw = new GradientDrawable();
            thOffRaw.setShape(GradientDrawable.OVAL);
            thOffRaw.setColor(dark ? 0xFFE5E7EB : 0xFFFFFFFF);
            thOffRaw.setSize(thumbD, thumbD);
            LayerDrawable thumbOff = new LayerDrawable(new Drawable[]{thOffRaw});
            thumbOff.setLayerInset(0, inset, inset, inset, inset);

            StateListDrawable thumb = new StateListDrawable();
            thumb.addState(new int[]{android.R.attr.state_checked}, thumbOn);
            thumb.addState(new int[]{}, thumbOff);
            sw.setThumbDrawable(thumb);
            return;
        }

        // 对齐官方 .eu-switch：0px 纯直角方框（关闭=橙框黑底橙块；开启=薄荷绿 #5ee39b 框 + 暗绿底 + 绿块）
        sw.setSwitchMinWidth(dp(46));

        int trackW = dp(46);
        int trackH = dp(24);
        int thumbW = dp(18);
        int thumbH = dp(18);
        int inset = dp(3);
        int onTone = (p.themeMode == EvaPalette.THEME_ORIGINAL) ? green : accent;
        int onBg = (p.themeMode == EvaPalette.THEME_ORIGINAL) ? EvaPalette.withAlpha(green, 56) : accentSoft;

        Drawable trackOn = new EvaDrawables.SizedChamferDrawable(
                onBg, onTone, dpf(1.5f), 0f, trackW, trackH);
        Drawable trackOff = new EvaDrawables.SizedChamferDrawable(
                bg, accent, dpf(1.5f), 0f, trackW, trackH);

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, trackOn);
        track.addState(new int[]{}, trackOff);
        sw.setTrackDrawable(track);

        Drawable thumbOnRaw = new EvaDrawables.SizedChamferDrawable(
                onTone, onTone, 0f, 0f, thumbW, thumbH);
        LayerDrawable thumbOn = new LayerDrawable(new Drawable[]{thumbOnRaw});
        thumbOn.setLayerInset(0, inset, inset, inset, inset);

        Drawable thumbOffRaw = new EvaDrawables.SizedChamferDrawable(
                accent, accent, 0f, 0f, thumbW, thumbH);
        LayerDrawable thumbOff = new LayerDrawable(new Drawable[]{thumbOffRaw});
        thumbOff.setLayerInset(0, inset, inset, inset, inset);

        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[]{android.R.attr.state_checked}, thumbOn);
        thumb.addState(new int[]{}, thumbOff);
        sw.setThumbDrawable(thumb);
    }

    // ---- 弹窗（跟随标准浅/深色或 EVA 暗色切角） ----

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
        panel.setBackground(evaMode
                ? chamfer(card, borderBright, p.cutDp, true, 0)
                : makeStandardRounded(card, border, 18, 1));

        if (evaMode) {
            panel.addView(hazardBar(4));
        }

        LinearLayout head = new LinearLayout(act);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(18), dp(14), dp(18), dp(10));
        if (evaMode) {
            head.addView(mono((codeTag != null ? codeTag : "PARAM") + " // SELECT VALUE", 10f, accent, true));
        }
        TextView titleTv = text(title, 17f, text, true);
        titleTv.setPadding(0, evaMode ? dp(3) : 0, 0, 0);
        head.addView(titleTv);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subTv = text(subtitle, 12f, muted, false);
            subTv.setPadding(0, dp(4), 0, 0);
            head.addView(subTv);
        }
        panel.addView(head);

        View hDiv = new View(act);
        hDiv.setBackgroundColor(divider);
        panel.addView(hDiv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        ScrollView scroll = new ScrollView(act);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(14), dp(10), dp(14), dp(8));

        final AlertDialog dialog = new AlertDialog.Builder(act)
                .setView(panel)
                .create();

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean sel = (i == checkedIndex);
            LinearLayout item = new LinearLayout(act);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(12), dp(12), dp(12), dp(12));
            item.setBackground(evaMode
                    ? chamfer(sel ? accentSoft : surface, sel ? accent : border, 4)
                    : makeStandardRounded(sel ? accentSoft : surface, sel ? accent : 0, 12, sel ? 1 : 0));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) ilp.topMargin = dp(6);

            String markStr = evaMode ? (sel ? "[■]" : "[ ]") : (sel ? "●" : "○");
            TextView mark = mono(markStr, evaMode ? 11.5f : 14f, sel ? accent : muted, true);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.rightMargin = dp(10);
            item.addView(mark, mlp);

            TextView lbl = text(labels[i], 14f, sel ? text : muted, sel);
            item.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            item.setOnClickListener(v -> {
                dialog.dismiss();
                if (onSelect != null) onSelect.onChoose(idx);
            });
            list.addView(item, ilp);
        }
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout footer = new LinearLayout(act);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setPadding(dp(14), dp(6), dp(14), dp(14));
        TextView cancel = chip(evaMode ? "ABORT // 取消" : "取消", surface, muted, border);
        cancel.setOnClickListener(v -> dialog.dismiss());
        footer.addView(cancel);
        panel.addView(footer);

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
    }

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
        panel.setBackground(evaMode
                ? chamfer(card, tone, p.cutDp, true, 0)
                : makeStandardRounded(card, border, 18, 1));

        if (evaMode) {
            panel.addView(hazardBar(5, tone, bg));
        }

        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(14), dp(18), dp(12));
        if (evaMode) {
            body.addView(mono((codeTag != null ? codeTag : "ALERT") + " // CONFIRMATION", 10f, tone, true));
        }
        TextView titleTv = text(title, 17f, text, true);
        titleTv.setPadding(0, evaMode ? dp(4) : 0, 0, dp(6));
        body.addView(titleTv);
        body.addView(text(message, 13f, muted, false));
        panel.addView(body);

        final AlertDialog dialog = new AlertDialog.Builder(act)
                .setView(panel)
                .create();

        LinearLayout footer = new LinearLayout(act);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setPadding(dp(16), dp(4), dp(16), dp(14));

        TextView cancel = chip(evaMode ? "ABORT // 取消" : "取消", surface, muted, border);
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

    // ---- 布局参数 ----

    public LinearLayout.LayoutParams lpMatchWrap(int topDp, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        lp.bottomMargin = dp(bottomDp);
        return lp;
    }

    // ---- 9 类 NERV 特色控件工厂 ----

    public EvaTelemetryViews.HexFieldView hexField(int cols, int rows) {
        EvaTelemetryViews.HexFieldView v = new EvaTelemetryViews.HexFieldView(this, cols, rows);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.SevenSegmentView sevenSegment(int digits, String value) {
        EvaTelemetryViews.SevenSegmentView v = new EvaTelemetryViews.SevenSegmentView(this);
        v.setDigits(digits, value);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.SegmentedMeterView segmentedMeter(
            int segments, float ratio, String eyebrow) {
        EvaTelemetryViews.SegmentedMeterView v = new EvaTelemetryViews.SegmentedMeterView(this);
        v.setSegments(segments);
        v.setRatio(ratio);
        v.setEyebrow(eyebrow);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.WaveformTraceView waveformLine(float[] a, float[] b, float threshold) {
        EvaTelemetryViews.WaveformTraceView v = new EvaTelemetryViews.WaveformTraceView(this);
        v.setMode(EvaTelemetryViews.WaveformTraceView.MODE_LINE);
        v.setSeries(a, b);
        v.setThreshold(threshold);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.WaveformTraceView waveformBars(float[] bars, float threshold) {
        EvaTelemetryViews.WaveformTraceView v = new EvaTelemetryViews.WaveformTraceView(this);
        v.setMode(EvaTelemetryViews.WaveformTraceView.MODE_BAR);
        v.setBars(bars);
        v.setThreshold(threshold);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.MagiTriadView magiTriad(String[] labels, int[] states, String consensus) {
        EvaTelemetryViews.MagiTriadView v = new EvaTelemetryViews.MagiTriadView(this);
        for (int i = 0; i < 3; i++) {
            String lb = labels != null && i < labels.length ? labels[i] : null;
            int st = states != null && i < states.length ? states[i] : EvaTelemetryViews.MagiTriadView.STATE_OFFLINE;
            v.setNode(i, lb, st);
        }
        v.setConsensus(consensus);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.AlertPlateView alertPlate(String title, boolean danger) {
        EvaTelemetryViews.AlertPlateView v = new EvaTelemetryViews.AlertPlateView(this);
        v.setDanger(danger);
        v.setPlateTitle(title);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.SectorTableView sectorTable(String... columns) {
        EvaTelemetryViews.SectorTableView v = new EvaTelemetryViews.SectorTableView(this);
        v.setColumns(columns);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.TerminalLogView terminalLog(int maxLines) {
        EvaTelemetryViews.TerminalLogView v = new EvaTelemetryViews.TerminalLogView(this);
        v.setMaxLines(maxLines);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    public EvaTelemetryViews.TacticalSliderRow tacticalSlider(
            String title, int min, int max, int step, int value) {
        EvaTelemetryViews.TacticalSliderRow v = new EvaTelemetryViews.TacticalSliderRow(this, title);
        v.setRange(min, max, step);
        v.setValue(value);
        v.updateReadout();
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }
}
