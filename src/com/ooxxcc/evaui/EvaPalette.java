package com.ooxxcc.evaui;

/**
 * 双皮肤主题色板 Token 与纯 Java 遥测计算工具：
 * <ul>
 *   <li>标准界面（默认，跟随系统深浅色）：{@link #standardLight()} 与 {@link #standardDark()}，现代简洁圆角原生风格；</li>
 *   <li>EVA 指挥室界面（严格对齐 ff.bio/ui/evangelion 官方源码 Token）：
 *     <ul>
 *       <li>{@link #THEME_ORIGINAL}: 经典 1995 NERV / MAGI Amber（#060405 暖墨黑 + #f08724 炽橙 + #5ee39b 薄荷绿 + #e31c18 警报红 + #f4e8dc 暖象牙白 + 0px 纯直角粗框）</li>
 *       <li>{@link #THEME_MODERN}: 官方 Modern 变量表（#09090b / #18181b / #d5b465 / #e0361c / #5a69c4 + 0px 纯直角）</li>
 *       <li>{@link #THEME_MONO}: 官方 Mono 极简灰阶监控终端（#0a0a0a / #171717 / #e9e9e9，零色相零光晕）</li>
 *     </ul>
 *   </li>
 * </ul>
 */
public final class EvaPalette {

    public static final int THEME_ORIGINAL = 0;
    public static final int THEME_MODERN = 1;
    public static final int THEME_MONO = 2;
    public static final int THEME_COUNT = 3;

    public static final int THEME_STANDARD_LIGHT = 10;
    public static final int THEME_STANDARD_DARK = 11;

    public static final int ZONE_NOMINAL = 0;
    public static final int ZONE_WARN = 1;
    public static final int ZONE_CRIT = 2;

    public final int themeMode;
    public final boolean standard;
    public final boolean dark;
    public final String themeCode;
    public final String themeLabel;

    public final int ink;          // 页面主背景 (--eu-bg / --fx-ink)
    public final int card;         // 卡片/面板背景 (--eu-surface / --fx-card)
    public final int surface;      // 次级控件底色 (--eu-surface-2 / --fx-card-2)
    public final int border;       // 常规结构线框 (--eu-border)
    public final int borderBright; // 强提示/强调边框
    public final int divider;      // 面板内分割线 (--eu-border-soft)
    public final int gridLine;     // 示波器/坐标网格暗线
    public final int segmentOff;   // 7段数码管与分段仪表的未点亮残影色
    public final int text;         // 主文字 (--eu-ink / --fx-white)
    public final int textOnAccent; // 实心高亮块上的深色文字 (--eu-accent-ink)
    public final int muted;        // 辅助说明文字 (--eu-muted / --fx-grey)
    public final int accent;       // 主强调色 (--eu-accent)
    public final int accentSoft;   // 主强调色暗底
    public final int yellow;       // 提醒/数据色 (--sm-warn / --fx-yellow)
    public final int yellowSoft;
    public final int red;          // 警报/危险色 (--eu-alert / --fx-red)
    public final int redSoft;
    public final int green;        // 正常/在线薄荷绿 (--eu-mint)
    public final int greenSoft;
    public final int blue;         // 次级信息蓝 (--eu-blue / --fx-blue)
    public final int blueSoft;
    public final int cyan;         // 辅助示波曲线青色
    public final int cyanSoft;
    public final int stripeA;      // 62° 警示带亮色 (#eaa626)
    public final int stripeB;      // 62° 警示带暗色 (#47190d)
    public final int cutDp;        // 几何拐角基准（EVA 官方为 0px 纯直角；标准模式为 14dp 圆角）

    private EvaPalette(
            int themeMode,
            boolean standard,
            boolean dark,
            String themeCode,
            String themeLabel,
            int ink,
            int card,
            int surface,
            int border,
            int borderBright,
            int divider,
            int gridLine,
            int segmentOff,
            int text,
            int textOnAccent,
            int muted,
            int accent,
            int accentSoft,
            int yellow,
            int yellowSoft,
            int red,
            int redSoft,
            int green,
            int greenSoft,
            int blue,
            int blueSoft,
            int cyan,
            int cyanSoft,
            int stripeA,
            int stripeB,
            int cutDp) {
        this.themeMode = themeMode;
        this.standard = standard;
        this.dark = dark;
        this.themeCode = themeCode;
        this.themeLabel = themeLabel;
        this.ink = ink;
        this.card = card;
        this.surface = surface;
        this.border = border;
        this.borderBright = borderBright;
        this.divider = divider;
        this.gridLine = gridLine;
        this.segmentOff = segmentOff;
        this.text = text;
        this.textOnAccent = textOnAccent;
        this.muted = muted;
        this.accent = accent;
        this.accentSoft = accentSoft;
        this.yellow = yellow;
        this.yellowSoft = yellowSoft;
        this.red = red;
        this.redSoft = redSoft;
        this.green = green;
        this.greenSoft = greenSoft;
        this.blue = blue;
        this.blueSoft = blueSoft;
        this.cyan = cyan;
        this.cyanSoft = cyanSoft;
        this.stripeA = stripeA;
        this.stripeB = stripeB;
        this.cutDp = cutDp;
    }

    public static int normalizeMode(int mode) {
        if (mode == THEME_MODERN) return THEME_MODERN;
        if (mode == THEME_MONO) return THEME_MONO;
        return THEME_ORIGINAL;
    }

    public static int nextMode(int current) {
        return (normalizeMode(current) + 1) % THEME_COUNT;
    }

    /** 标准浅色色板（现代原生浅灰底 + 纯白圆角卡片 + 冷静克制蓝）。 */
    public static EvaPalette standardLight() {
        return new EvaPalette(
                THEME_STANDARD_LIGHT,
                true,
                false,
                "STANDARD",
                "标准浅色",
                0xFFF4F6F9,
                0xFFFFFFFF,
                0xFFEEF1F6,
                0xFFE3E7EE,
                0xFFC5CEDC,
                0xFFECEFF4,
                0xFFE5E9F0,
                0xFFE2E6EE,
                0xFF151821,
                0xFFFFFFFF,
                0xFF667085,
                0xFF2563EB,
                0xFFEBF2FF,
                0xFFD97706,
                0xFFFEF3C7,
                0xFFDC2626,
                0xFFFEE2E2,
                0xFF16A34A,
                0xFFDCFCE7,
                0xFF2563EB,
                0xFFEBF2FF,
                0xFF0891B2,
                0xFFE0F2FE,
                0xFF2563EB,
                0xFFF4F6F9,
                14);
    }

    /** 标准深色色板（柔和暗灰底 + 深色圆角卡片 + 清晰低眩光层次）。 */
    public static EvaPalette standardDark() {
        return new EvaPalette(
                THEME_STANDARD_DARK,
                true,
                true,
                "STANDARD",
                "标准深色",
                0xFF0F1115,
                0xFF1A1D24,
                0xFF242934,
                0xFF2E3442,
                0xFF424B5E,
                0xFF252A36,
                0xFF212630,
                0xFF262B36,
                0xFFF3F4F6,
                0xFFFFFFFF,
                0xFF9CA3AF,
                0xFF3B82F6,
                0xFF172544,
                0xFFF59E0B,
                0xFF31220A,
                0xFFEF4444,
                0xFF351417,
                0xFF22C55E,
                0xFF0F2C1B,
                0xFF60A5FA,
                0xFF172544,
                0xFF22D3EE,
                0xFF0E2933,
                0xFF3B82F6,
                0xFF0F1115,
                14);
    }

    public static EvaPalette forMode(int mode) {
        int m = normalizeMode(mode);
        if (m == THEME_MODERN) {
            // 严格对齐 ff.bio/ui/evangelion Modern（Zinc + Geist + 0px radius + EVA 数据色）
            return new EvaPalette(
                    THEME_MODERN,
                    false,
                    true,
                    "MODERN",
                    "MODERN",
                    0xFF09090B,
                    0xFF18181B,
                    0xFF27272A,
                    0xFF2E2E33,
                    0xFFD5B465,
                    0xFF222227,
                    0xFF212126,
                    0xFF27272A,
                    0xFFFAFAFA,
                    0xFF09090B,
                    0xFF9F9FA9,
                    0xFFD5B465,
                    0xFF372D17,
                    0xFFD5B465,
                    0xFF372D17,
                    0xFFE0361C,
                    0xFF331007,
                    0xFF5EE39B,
                    0xFF0E2918,
                    0xFF5A69C4,
                    0xFF151933,
                    0xFF38BDF8,
                    0xFF0D2330,
                    0xFFD5B465,
                    0xFF18181B,
                    0);
        }
        if (m == THEME_MONO) {
            // 严格对齐 ff.bio/ui/evangelion Mono（纯灰阶，无色相无光晕，0px 纯直角）
            return new EvaPalette(
                    THEME_MONO,
                    false,
                    true,
                    "MONO",
                    "MONO",
                    0xFF0A0A0A,
                    0xFF171717,
                    0xFF212121,
                    0xFF444444,
                    0xFFE9E9E9,
                    0xFF262626,
                    0xFF202020,
                    0xFF232323,
                    0xFFFFFFFF,
                    0xFF0A0A0A,
                    0xFF9C9C9C,
                    0xFFE9E9E9,
                    0xFF262626,
                    0xFFD0D0D0,
                    0xFF222222,
                    0xFFFFFFFF,
                    0xFF333333,
                    0xFFE0E0E0,
                    0xFF222222,
                    0xFF7A7A7A,
                    0xFF1D1D1D,
                    0xFFB4B4B4,
                    0xFF1D1D1D,
                    0xFFD0D0D0,
                    0xFF171717,
                    0);
        }
        // THEME_ORIGINAL：严格对齐 ff.bio/ui/evangelion Original（MAGI Amber，#060405 / #f08724 / #5ee39b / #e31c18 / #f4e8dc，0px 纯直角粗框）
        return new EvaPalette(
                THEME_ORIGINAL,
                false,
                true,
                "ORIGINAL",
                "ORIGINAL",
                0xFF060405,
                0xFF0B0607,
                0xFF12090A,
                0xFF8C4E16,
                0xFFF08724,
                0xFF3D220B,
                0xFF281508,
                0xFF3B130F,
                0xFFF4E8DC,
                0xFF060405,
                0xFFA39589,
                0xFFF08724,
                0xFF2C1504,
                0xFFF2B01E,
                0xFF2E2000,
                0xFFE31C18,
                0xFF3D0E0A,
                0xFF5EE39B,
                0xFF0B2B1A,
                0xFF4C96FF,
                0xFF0E1D38,
                0xFF32E8D8,
                0xFF0A2724,
                0xFFEAA626,
                0xFF47190D,
                0);
    }

    /** 将给定前景色按 alpha（0..255）混合透明通道，便于生成一致的线框与底色。 */
    public static int withAlpha(int argb, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    /** 线性插值两个 ARGB 颜色（t ∈ [0, 1]）。 */
    public static int lerpColor(int c1, int c2, float t) {
        float f = Math.max(0f, Math.min(1f, t));
        int a = Math.round(((c1 >>> 24) & 0xFF) + (((c2 >>> 24) & 0xFF) - ((c1 >>> 24) & 0xFF)) * f);
        int r = Math.round(((c1 >>> 16) & 0xFF) + (((c2 >>> 16) & 0xFF) - ((c1 >>> 16) & 0xFF)) * f);
        int g = Math.round(((c1 >>> 8) & 0xFF) + (((c2 >>> 8) & 0xFF) - ((c1 >>> 8) & 0xFF)) * f);
        int b = Math.round((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * f);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /**
     * 将 7 段数码管字符编码为 7-bit 位掩码（bit0=a 顶, bit1=b 右上, bit2=c 右下,
     * bit3=d 底, bit4=e 左下, bit5=f 左上, bit6=g 中横）。
     */
    public static int sevenSegmentMask(char ch) {
        char c = Character.toUpperCase(ch);
        switch (c) {
            case '0': return 0b0111111;
            case '1': return 0b0000110;
            case '2': return 0b1011011;
            case '3': return 0b1001111;
            case '4': return 0b1100110;
            case '5': return 0b1101101;
            case '6': return 0b1111101;
            case '7': return 0b0000111;
            case '8': return 0b1111111;
            case '9': return 0b1101111;
            case 'A': return 0b1110111;
            case 'B': return 0b1111100;
            case 'C': return 0b0111001;
            case 'D': return 0b1011110;
            case 'E': return 0b1111001;
            case 'F': return 0b1110001;
            case 'H': return 0b1110110;
            case 'L': return 0b0111000;
            case 'O': return 0b0111111;
            case 'P': return 0b1110011;
            case 'S': return 0b1101101;
            case 'U': return 0b0111110;
            case '-': return 0b1000000;
            case '_': return 0b0001000;
            default:  return 0;
        }
    }

    /** 根据比例与告警阈值计算仪表分区（NOMINAL / WARN / CRIT）。 */
    public static int meterZone(float ratio, float warnAt, float critAt) {
        float r = Math.max(0f, Math.min(1f, ratio));
        if (critAt > 0f && r >= critAt) return ZONE_CRIT;
        if (warnAt > 0f && r >= warnAt) return ZONE_WARN;
        return ZONE_NOMINAL;
    }

    /** 根据仪表分区返回当前主题对应语义色。 */
    public int zoneColor(int zone) {
        if (zone == ZONE_CRIT) return red;
        if (zone == ZONE_WARN) return yellow;
        return green;
    }

    /** 格式化两位编号（01, 02, ...）。 */
    public static String formatIndex(int n) {
        if (n < 0) return "00";
        return (n < 10 ? "0" : "") + n;
    }
}
