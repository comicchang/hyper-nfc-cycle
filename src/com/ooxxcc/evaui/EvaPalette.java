package com.ooxxcc.evaui;

/**
 * Evangelion UI（参考 https://www.ff.bio/ui/evangelion）三态主题色板 Token 与纯 Java 遥测计算工具。
 *
 * <ul>
 *   <li>{@link #THEME_ORIGINAL}: 经典 1995 NERV / MAGI 指挥室配色（深墨黑 + 警示橙 + 磷绿 + 紧急红 + 8dp 硬切角）</li>
 *   <li>{@link #THEME_MODERN}: 对应 ff.bio/ui/evangelion Modern 变量表（#09090b / #141418 / #d5b465 / #e0361c / #5a69c4）</li>
 *   <li>{@link #THEME_MONO}: 高对比度黑白终端监控风格（极简白灰 + 仅告警位保留红色）</li>
 * </ul>
 */
public final class EvaPalette {

    public static final int THEME_ORIGINAL = 0;
    public static final int THEME_MODERN = 1;
    public static final int THEME_MONO = 2;
    public static final int THEME_COUNT = 3;

    public static final int ZONE_NOMINAL = 0;
    public static final int ZONE_WARN = 1;
    public static final int ZONE_CRIT = 2;

    public final int themeMode;
    public final String themeCode;
    public final String themeLabel;

    public final int ink;          // --fx-ink 页面主背景
    public final int card;         // --fx-card 卡片/面板背景
    public final int surface;      // 次级控件底色
    public final int border;       // 常规 1px 线框
    public final int borderBright; // 强提示/角标线框
    public final int divider;      // 面板内分割线
    public final int gridLine;     // 示波器/坐标网格暗线
    public final int segmentOff;   // 7段数码管与分段仪表的未点亮残影色
    public final int text;         // --fx-white 主文字
    public final int textOnAccent; // 实心高亮块上的深色文字
    public final int muted;        // --fx-grey 辅助说明文字
    public final int accent;       // 主强调色（Original 警示橙 / Modern 遥测金 / Mono 极白）
    public final int accentSoft;   // 主强调色暗底
    public final int yellow;       // --fx-yellow 数据/提醒色
    public final int yellowSoft;
    public final int red;          // --fx-red 警报/危险色
    public final int redSoft;
    public final int green;        // 正常/同步在线磷绿色
    public final int greenSoft;
    public final int blue;         // --fx-blue 次级遥测蓝
    public final int blueSoft;
    public final int cyan;         // 谐波/辅助示波曲线磷青色
    public final int cyanSoft;
    public final int stripeA;      // 斜纹警示条亮色
    public final int stripeB;      // 斜纹警示条暗色
    public final int cutDp;        // 45° 硬切角尺寸（dp）

    private EvaPalette(
            int themeMode,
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

    public static EvaPalette forMode(int mode) {
        int m = normalizeMode(mode);
        if (m == THEME_MODERN) {
            return new EvaPalette(
                    THEME_MODERN,
                    "MODERN",
                    "MODERN",
                    0xFF09090B,
                    0xFF141418,
                    0xFF1F1F26,
                    0xFF2F2F38,
                    0xFFD5B465,
                    0xFF25252D,
                    0xFF1D1D24,
                    0xFF24242E,
                    0xFFFAFAFA,
                    0xFF09090B,
                    0xFF9F9FA9,
                    0xFFD5B465,
                    0xFF272112,
                    0xFFD5B465,
                    0xFF272112,
                    0xFFE0361C,
                    0xFF2F110D,
                    0xFF3CD070,
                    0xFF0E2918,
                    0xFF5A69C4,
                    0xFF151933,
                    0xFF38BDF8,
                    0xFF0D2330,
                    0xFFD5B465,
                    0xFF09090B,
                    6);
        }
        if (m == THEME_MONO) {
            return new EvaPalette(
                    THEME_MONO,
                    "MONO",
                    "MONO",
                    0xFF050505,
                    0xFF101012,
                    0xFF1B1B1F,
                    0xFF36363D,
                    0xFFF2F2F5,
                    0xFF232329,
                    0xFF19191E,
                    0xFF232329,
                    0xFFF5F5F7,
                    0xFF050505,
                    0xFF8E8E98,
                    0xFFF2F2F5,
                    0xFF222227,
                    0xFFD4D4DC,
                    0xFF1D1D22,
                    0xFFE0361C,
                    0xFF2D0E0A,
                    0xFFE4E4EC,
                    0xFF1B1B21,
                    0xFFA1A1AA,
                    0xFF19191E,
                    0xFFC4C4CE,
                    0xFF1A1A20,
                    0xFFD4D4DC,
                    0xFF050505,
                    4);
        }
        // THEME_ORIGINAL：经典 NERV / MAGI 指挥台高对比度配色
        return new EvaPalette(
                THEME_ORIGINAL,
                "ORIGINAL",
                "ORIGINAL",
                0xFF070709,
                0xFF0F1014,
                0xFF171920,
                0xFF3E2D14,
                0xFFFF981A,
                0xFF231D15,
                0xFF1B160E,
                0xFF241B10,
                0xFFF8F4EC,
                0xFF070709,
                0xFF9E9689,
                0xFFFF981A,
                0xFF2B1B06,
                0xFFE5B84B,
                0xFF29200C,
                0xFFE0361C,
                0xFF310F0A,
                0xFF39E576,
                0xFF0A2A16,
                0xFF5A69C4,
                0xFF141933,
                0xFF3CE0D0,
                0xFF0A2724,
                0xFFFF981A,
                0xFF070709,
                8);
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
