package com.ooxxcc.nfctoggle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 纯 Java 门禁卡多卡循环轮询路由器（零 Android 依赖，便于 JVM 单元测试）。
 *
 * 规则：
 * 1. 仅允许门禁卡（MIFARE / DOOR / ACCESS）参与轮询，排除交通卡、银行卡、车钥匙、eID 等非门禁卡。
 * 2. 支持 2 张及以上任意数量门禁卡按用户设定顺序循环切换：C0 → C1 → ... → C(n-1) → C0。
 * 3. 自动触发（刷卡离场）时，仅当当前激活卡位于已选轮询环内才切到下一张；非环内卡片一律跳过。
 * 4. 手动测试触发时，若当前卡不在轮询环内，默认切到环内第 1 张卡。
 */
public final class CardRingRouter {

    public static final String SEP = ",";
    public static final int DEFAULT_SCAN_INTERVAL_MS = 500;
    public static final int MIN_SCAN_INTERVAL_MS = 200;
    public static final int MAX_SCAN_INTERVAL_MS = 3000;
    public static final int DEFAULT_STOP_GRACE_MS = 700;
    public static final int MIN_STOP_GRACE_MS = 200;
    public static final int MAX_STOP_GRACE_MS = 3000;
    public static final int MAX_BURST_STEPS = 24;

    private CardRingRouter() {
    }

    /** 限制场内轮刷间隔在安全范围内（默认 500ms，最小 200ms，最大 3000ms）。 */
    public static int clampScanIntervalMs(int ms) {
        return Math.max(MIN_SCAN_INTERVAL_MS, Math.min(MAX_SCAN_INTERVAL_MS, ms));
    }

    /** 限制离场停刷宽限在安全范围内（默认 700ms，过滤脉冲读卡器的短瞬掉场）。 */
    public static int clampStopGraceMs(int ms) {
        return Math.max(MIN_STOP_GRACE_MS, Math.min(MAX_STOP_GRACE_MS, ms));
    }

    /** 判断本轮场内连续轮刷是否已达步数上限，防止误放读卡器旁无限耗电。 */
    public static boolean isBurstLimitReached(int completedSteps) {
        return completedSteps >= MAX_BURST_STEPS;
    }

    /** 校验卡片类型是否属于允许轮询的门禁卡（默认信任 getMifareCards 返回，但显式排除非门禁类型）。 */
    public static boolean isDoorAccessCard(String cardType, String aid) {
        if (aid == null || aid.trim().isEmpty()) {
            return false;
        }
        if (cardType == null || cardType.trim().isEmpty()) {
            return true;
        }
        String t = cardType.trim().toUpperCase(Locale.US);
        if (t.contains("BANK") || t.contains("UNIONPAY") || t.contains("CREDIT") || t.contains("DEBIT")
                || t.contains("PAY") || t.contains("WALLET") || t.contains("银行") || t.contains("信用卡")
                || t.contains("借记卡")) {
            return false;
        }
        if (t.contains("TRANSIT") || t.contains("TRAFFIC") || t.contains("BUS") || t.contains("SUBWAY")
                || t.contains("METRO") || t.contains("CITY") || t.contains("公交") || t.contains("交通")
                || t.contains("地铁")) {
            return false;
        }
        if (t.contains("CAR_KEY") || t.contains("CARKEY") || t.contains("DIGITAL_KEY")
                || t.equals("EID") || t.contains("车钥匙")) {
            return false;
        }
        return true;
    }

    /** 解析逗号分隔的有序 AID 列表（去空、去重、保序）；若新版字段为空则自动兼容迁移旧版 A/B 双卡配置。 */
    public static List<String> parseRing(String ringCsv, String legacyAidA, String legacyAidB) {
        Set<String> ordered = new LinkedHashSet<>();
        if (ringCsv != null && !ringCsv.trim().isEmpty()) {
            for (String part : ringCsv.split(SEP)) {
                String trimmed = part == null ? "" : part.trim();
                if (!trimmed.isEmpty()) {
                    ordered.add(trimmed);
                }
            }
        }
        if (ordered.isEmpty()) {
            if (legacyAidA != null && !legacyAidA.trim().isEmpty()) {
                ordered.add(legacyAidA.trim());
            }
            if (legacyAidB != null && !legacyAidB.trim().isEmpty()) {
                ordered.add(legacyAidB.trim());
            }
        }
        return new ArrayList<>(ordered);
    }

    /** 序列化有序轮询 AID 列表。 */
    public static String serializeRing(List<String> aids) {
        if (aids == null || aids.isEmpty()) {
            return "";
        }
        Set<String> ordered = new LinkedHashSet<>();
        for (String a : aids) {
            if (a != null && !a.trim().isEmpty()) {
                ordered.add(a.trim());
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String a : ordered) {
            if (sb.length() > 0) sb.append(SEP);
            sb.append(a);
        }
        return sb.toString();
    }

    /** 过滤出当前设备上仍然有效的门禁卡轮询子集（保持用户自定义顺序）。 */
    public static List<String> retainValidDoorCards(List<String> ringAids, Set<String> availableDoorAids) {
        if (ringAids == null || availableDoorAids == null) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        for (String aid : ringAids) {
            if (availableDoorAids.contains(aid) && !out.contains(aid)) {
                out.add(aid);
            }
        }
        return out;
    }

    /**
     * 计算下一张目标门禁卡 AID。
     * 返回 null 表示不满足轮询条件（环不足 2 张，或自动模式下当前卡不在环内）。
     */
    public static String resolveNext(List<String> ringAids, String currentAid, boolean forceManual) {
        if (ringAids == null || ringAids.size() < 2) {
            return null;
        }
        if (currentAid != null && !currentAid.trim().isEmpty()) {
            int idx = ringAids.indexOf(currentAid.trim());
            if (idx >= 0) {
                return ringAids.get((idx + 1) % ringAids.size());
            }
        }
        return forceManual ? ringAids.get(0) : null;
    }
}
