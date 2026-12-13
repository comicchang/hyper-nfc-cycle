package com.ooxxcc.nfctoggle;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 仿 HyperOS / Miuix（参考 Leekin2/XApps）原生设置风格轻量 UI 套件：
 * - 支持「跟随系统 / 浅色 / 深色」三态主题即时切换；
 * - 大标题页眉 + 分组小标题 + 18dp 圆角聚合卡片 + 细分割线设置行；
 * - 零第三方依赖，纯 Android SDK 实现。
 */
public final class HyperUi {

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    private static final String PREF_UI = "hyper_ui_theme";
    private static final String KEY_THEME = "theme_mode";

    public final boolean dark;
    public final int bg;
    public final int card;
    public final int surface;
    public final int divider;
    public final int text;
    public final int muted;
    public final int accent;
    public final int accentSoft;
    public final int green;
    public final int amber;
    public final int red;
    private final Context ctx;

    private HyperUi(Context ctx, boolean dark) {
        this.ctx = ctx;
        this.dark = dark;
        if (dark) {
            this.bg = 0xFF000000;
            this.card = 0xFF1C1C1E;
            this.surface = 0xFF2C2C2E;
            this.divider = 0xFF2C2C2E;
            this.text = 0xFFF2F2F7;
            this.muted = 0xFF8E8E93;
            this.accent = 0xFF409CFF;
            this.accentSoft = 0xFF142942;
            this.green = 0xFF30D158;
            this.amber = 0xFFFF9F0A;
            this.red = 0xFFFF453A;
        } else {
            this.bg = 0xFFF7F7F7;
            this.card = 0xFFFFFFFF;
            this.surface = 0xFFF2F3F5;
            this.divider = 0xFFEFEFEF;
            this.text = 0xFF1A1A1A;
            this.muted = 0xFF757575;
            this.accent = 0xFF3482FF;
            this.accentSoft = 0xFFEBF3FF;
            this.green = 0xFF1DB954;
            this.amber = 0xFFE68A00;
            this.red = 0xFFE53935;
        }
    }

    public static int getThemeMode(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREF_UI, Context.MODE_PRIVATE);
        return p.getInt(KEY_THEME, THEME_SYSTEM);
    }

    public static int cycleThemeMode(Context ctx) {
        int next = (getThemeMode(ctx) + 1) % 3;
        ctx.getSharedPreferences(PREF_UI, Context.MODE_PRIVATE).edit().putInt(KEY_THEME, next).apply();
        return next;
    }

    public static String themeModeLabel(Context ctx) {
        int m = getThemeMode(ctx);
        if (m == THEME_LIGHT) return "浅色";
        if (m == THEME_DARK) return "深色";
        return "跟随系统";
    }

    public static HyperUi of(Context ctx) {
        int mode = getThemeMode(ctx);
        boolean isDark;
        if (mode == THEME_LIGHT) {
            isDark = false;
        } else if (mode == THEME_DARK) {
            isDark = true;
        } else {
            int night = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            isDark = (night == Configuration.UI_MODE_NIGHT_YES);
        }
        return new HyperUi(ctx, isDark);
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
        if (dark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    public int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    public GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        if (stroke != 0) gd.setStroke(dp(1), stroke);
        return gd;
    }

    public TextView text(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return tv;
    }

    /** HyperOS 分组标题（贴在聚合圆角卡片上方）。 */
    public TextView sectionHeader(String title) {
        TextView tv = text(title, 12, muted, true);
        tv.setPadding(dp(12), dp(14), dp(12), dp(6));
        return tv;
    }

    /** HyperOS 18dp 大圆角聚合卡片。 */
    public LinearLayout card() {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(6), dp(16), dp(6));
        c.setBackground(rounded(card, dark ? 0xFF262629 : 0xFFEAECEF, 18));
        return c;
    }

    /** 卡片内细分割线。 */
    public View divider() {
        View v = new View(ctx);
        v.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
        lp.leftMargin = dp(40);
        v.setLayoutParams(lp);
        return v;
    }

    /** 带彩色图标胶囊 + 标题 + 副标题 + Switch 的 HyperOS 设置行。 */
    public LinearLayout switchRow(String badgeText, int badgeColor, String title, String subtitle, Switch sw) {
        styleSwitch(sw);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        TextView icon = text(badgeText, 12, Color.WHITE, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(badgeColor, 0, 9));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(28), dp(28));
        ilp.rightMargin = dp(12);
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 15, text, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(subtitle, 12, muted, false);
            sub.setPadding(0, dp(2), 0, 0);
            col.addView(sub);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(sw);
        row.setOnClickListener(v -> sw.toggle());
        return row;
    }

    /**
     * 仿 HyperOS / Miuix 原生胶囊开关：
     * 清除系统默认 30% alpha trackTint，改用 100% 不透明高饱和蓝底（选中态）+ 中性灰底（未选态）+ 纯白内嵌圆钮。
     */
    public void styleSwitch(Switch sw) {
        if (Build.VERSION.SDK_INT >= 23) {
            sw.setTrackTintList(null);
            sw.setThumbTintList(null);
        }
        sw.setShowText(false);
        sw.setTextOn("");
        sw.setTextOff("");
        sw.setSwitchMinWidth(dp(50));

        int trackW = dp(50);
        int trackH = dp(28);
        int radius = dp(14);
        int onColor = dark ? 0xFF0A84FF : 0xFF2563EB;
        int offColor = dark ? 0xFF3A3A3C : 0xFFD1D1D6;

        GradientDrawable trackOn = new GradientDrawable();
        trackOn.setShape(GradientDrawable.RECTANGLE);
        trackOn.setCornerRadius(radius);
        trackOn.setColor(onColor);
        trackOn.setSize(trackW, trackH);

        GradientDrawable trackOff = new GradientDrawable();
        trackOff.setShape(GradientDrawable.RECTANGLE);
        trackOff.setCornerRadius(radius);
        trackOff.setColor(offColor);
        trackOff.setSize(trackW, trackH);

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, trackOn);
        track.addState(new int[]{}, trackOff);
        sw.setTrackDrawable(track);

        int inset = dp(3);
        int thumbD = dp(22);
        GradientDrawable thumbCircle = new GradientDrawable();
        thumbCircle.setShape(GradientDrawable.OVAL);
        thumbCircle.setColor(Color.WHITE);
        thumbCircle.setSize(thumbD, thumbD);
        LayerDrawable thumb = new LayerDrawable(new android.graphics.drawable.Drawable[]{thumbCircle});
        thumb.setLayerInset(0, inset, inset, inset, inset);
        sw.setThumbDrawable(thumb);
    }

    public TextView primaryButton(String label) {
        TextView tv = text(label, 15, Color.WHITE, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(13), dp(14), dp(13));
        tv.setBackground(rounded(accent, 0, 14));
        return tv;
    }

    public TextView secondaryButton(String label) {
        TextView tv = text(label, 14, text, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(12), dp(11), dp(12), dp(11));
        tv.setBackground(rounded(surface, 0, 14));
        return tv;
    }

    public TextView pill(String label, int bgColor, int fgColor) {
        TextView tv = text(label, 11, fgColor, true);
        tv.setPadding(dp(10), dp(5), dp(10), dp(5));
        tv.setBackground(rounded(bgColor, 0, 999));
        return tv;
    }

    public LinearLayout.LayoutParams lpMatchWrap(int topDp, int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        lp.bottomMargin = dp(bottomDp);
        return lp;
    }

    /**
     * 读取本模块 AndroidManifest 指向的 xposedscope 作用域包名列表。
     */
    public static String[] getScopedPackages(Context ctx) {
        if (ctx == null) return new String[0];
        try {
            int resId = ctx.getResources().getIdentifier("xposedscope", "array", ctx.getPackageName());
            if (resId == 0) return new String[0];
            String[] arr = ctx.getResources().getStringArray(resId);
            return (arr != null) ? arr : new String[0];
        } catch (Throwable ignored) {
            return new String[0];
        }
    }

    /**
     * 通过 Root（su）强制重启本模块作用域内的全部目标应用（安全跳过系统进程 android），
     * 让需要冷启生效的配置无需重启整机即可立即生效。
     */
    public static void restartScopedApps(
            final Activity act,
            final TextView triggerBtn,
            final Runnable beforeRestart,
            final Runnable afterSuccess) {
        if (act == null || act.isFinishing()) return;
        final String[] rawPkgs = getScopedPackages(act);
        final List<String> targets = new ArrayList<>();
        final List<String> skipped = new ArrayList<>();
        for (String pkg : rawPkgs) {
            if (pkg == null) continue;
            String p = pkg.trim();
            if (p.isEmpty()) continue;
            if ("android".equals(p) || "system".equals(p)) {
                skipped.add(p);
                continue;
            }
            if (p.matches("^[a-zA-Z0-9._]+$")) {
                targets.add(p);
            }
        }
        if (targets.isEmpty()) {
            String msg = skipped.isEmpty()
                    ? "未在 xposedscope 中找到可重启的目标应用"
                    : "作用域仅包含系统进程（" + String.join(", ", skipped) + "），需重启设备生效";
            Toast.makeText(act, msg, Toast.LENGTH_LONG).show();
            return;
        }

        if (beforeRestart != null) {
            try {
                beforeRestart.run();
            } catch (Throwable ignored) {
            }
        }

        final CharSequence origText = (triggerBtn != null) ? triggerBtn.getText() : null;
        if (triggerBtn != null) {
            triggerBtn.setEnabled(false);
            triggerBtn.setAlpha(0.6f);
            triggerBtn.setText("重启中…");
        }

        new Thread(() -> {
            if (beforeRestart != null) {
                try {
                    Thread.sleep(150L);
                } catch (InterruptedException ignored) {
                }
            }
            StringBuilder cmd = new StringBuilder();
            for (int i = 0; i < targets.size(); i++) {
                String p = targets.get(i);
                if (i > 0) cmd.append("; ");
                cmd.append("am force-stop ").append(p);
                if ("com.android.nfc".equals(p)) {
                    cmd.append("; P=$(pidof ").append(p).append("); [ -n \"$P\" ] && kill -9 $P; true");
                }
            }

            boolean ok = false;
            String detail = "";
            try {
                final Process proc = new ProcessBuilder("su", "-c", cmd.toString())
                        .redirectErrorStream(true)
                        .start();
                final StringBuilder out = new StringBuilder();
                Thread drainer = new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(
                            new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            if (out.length() < 4096) {
                                if (out.length() > 0) out.append('\n');
                                out.append(line);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }, "su-output-drainer");
                drainer.setDaemon(true);
                drainer.start();

                boolean finished = proc.waitFor(10, TimeUnit.SECONDS);
                if (!finished) {
                    proc.destroyForcibly();
                    drainer.join(500L);
                    detail = "执行超时";
                } else {
                    drainer.join(1000L);
                    int code = proc.exitValue();
                    ok = (code == 0);
                    detail = out.toString().trim();
                    if (!ok && detail.isEmpty()) {
                        detail = "exit=" + code;
                    }
                }
            } catch (Throwable t) {
                detail = (t.getMessage() != null && !t.getMessage().isEmpty())
                        ? t.getMessage()
                        : t.getClass().getSimpleName();
            }

            final boolean success = ok;
            final String errDetail = detail;
            act.runOnUiThread(() -> {
                if (triggerBtn != null) {
                    triggerBtn.setEnabled(true);
                    triggerBtn.setAlpha(1.0f);
                    if (origText != null) triggerBtn.setText(origText);
                }
                if (act.isFinishing()) return;
                if (success) {
                    StringBuilder sb = new StringBuilder("已重启作用域应用：");
                    for (int i = 0; i < targets.size(); i++) {
                        if (i > 0) sb.append("、");
                        sb.append(targets.get(i));
                    }
                    if (!skipped.isEmpty()) {
                        sb.append("（已跳过系统进程 ").append(String.join(",", skipped)).append("）");
                    }
                    Toast.makeText(act, sb.toString(), Toast.LENGTH_SHORT).show();
                    if (afterSuccess != null) {
                        afterSuccess.run();
                    }
                } else {
                    Toast.makeText(
                            act,
                            "重启失败（请确认已授予 Root 权限）：" + errDetail,
                            Toast.LENGTH_LONG).show();
                }
            });
        }, "ScopeRestarter").start();
    }
}
