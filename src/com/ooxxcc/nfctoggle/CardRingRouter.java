package com.ooxxcc.nfctoggle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 纯 Java 门禁卡循环路由与接触会话状态机（零 Android 依赖，便于 JVM 单元测试）。
 *
 * 规则：
 * 1. 仅允许门禁卡（MIFARE / DOOR / ACCESS）参与轮询，排除交通卡、银行卡、车钥匙、eID 等非门禁卡。
 * 2. 支持 2 张及以上任意数量门禁卡按用户设定顺序循环切换：C0 → C1 → ... → C(n-1) → C0。
 * 3. 每次接触读卡器期间始终锁定同一张卡不切换；脉冲型读卡器短瞬掉场或手部微抖（在离场确认窗口内恢复 RF_ON）
 *    合并为同一次接触，绝不中途切卡。
 * 4. 只有连续无场超过离场确认时长（显式拿开）后才切到下一张卡，供下次放回读卡器时直接读取。
 * 5. 自动触发时仅当当前激活卡位于已选轮询环内才切换；手动测试时若当前卡不在环内则切到环内第 1 张。
 */
public final class CardRingRouter {

    public static final String SEP = ",";
    /** 叠加系统 NfcService 原生 150ms 去抖延迟后，默认约 800ms 持续无场才判定为显式拿开。 */
    public static final int DEFAULT_REMOVE_CONFIRM_MS = 650;
    public static final int MIN_REMOVE_CONFIRM_MS = 200;
    public static final int MAX_REMOVE_CONFIRM_MS = 3000;
    /** 两次自动切卡之间的最短冷却间隔，防止极端射频抖动连跳多张卡。 */
    public static final int DEFAULT_COOLDOWN_MS = 900;
    public static final int MIN_COOLDOWN_MS = 300;
    public static final int MAX_COOLDOWN_MS = 10000;

    private CardRingRouter() {
    }

    /** 限制离场确认时长在安全范围内（默认 650ms，范围 200~3000ms）。 */
    public static int clampRemoveConfirmMs(int ms) {
        return Math.max(MIN_REMOVE_CONFIRM_MS, Math.min(MAX_REMOVE_CONFIRM_MS, ms));
    }

    /** 限制切卡防抖冷却在安全范围内（默认 900ms，范围 300~10000ms）。 */
    public static int clampCooldownMs(int ms) {
        return Math.max(MIN_COOLDOWN_MS, Math.min(MAX_COOLDOWN_MS, ms));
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

    /**
     * 接触会话与显式离场切卡状态机（供串行工作线程独占调用）。
     *
     * 状态迁移：
     * - IDLE --(RF_ON)--> IN_CONTACT
     * - IN_CONTACT --(RF_OFF)--> AWAITING_REMOVAL (启动 removeConfirmMs 倒计时)
     * - AWAITING_REMOVAL --(RF_ON)--> IN_CONTACT (取消倒计时，脉冲/微抖合并为同一次接触，绝不切卡)
     * - AWAITING_REMOVAL --(倒计时到期且不在场)--> IDLE + 触发 SWITCH_NEXT
     */
    public static final class ContactSwitchStateMachine {

        public enum State {
            IDLE,
            IN_CONTACT,
            AWAITING_REMOVAL
        }

        public enum OnFieldOnAction {
            ENTER_CONTACT,
            RESUME_CONTACT_CANCEL_REMOVAL
        }

        public enum TimeoutOutcome {
            IGNORE,
            ABORT_REENTERED,
            SKIP_COOLDOWN,
            SWITCH_NEXT
        }

        public static final class RemovalSchedule {
            public final boolean shouldSchedule;
            public final long token;
            public final int delayMs;

            private RemovalSchedule(boolean shouldSchedule, long token, int delayMs) {
                this.shouldSchedule = shouldSchedule;
                this.token = token;
                this.delayMs = delayMs;
            }
        }

        public static final class TimeoutDecision {
            public final TimeoutOutcome outcome;
            public final long contactSpanMs;
            public final int pulseCount;
            public final long sinceLastSwitchMs;

            private TimeoutDecision(TimeoutOutcome outcome, long contactSpanMs, int pulseCount, long sinceLastSwitchMs) {
                this.outcome = outcome;
                this.contactSpanMs = contactSpanMs;
                this.pulseCount = pulseCount;
                this.sinceLastSwitchMs = sinceLastSwitchMs;
            }
        }

        private State state = State.IDLE;
        private long lastSenderId = 0L;
        private long lastHandledSeq = -1L;
        private long sessionStartMs = 0L;
        private long lastOffMs = 0L;
        private int pulseCount = 0;
        private long removalToken = 0L;
        private long lastSwitchMs = -1L;

        public State getState() {
            return state;
        }

        public int getPulseCount() {
            return pulseCount;
        }

        /**
         * 校验并记录跨进程 RF 广播序列号：
         * - 同一个 NFC 进程实例（senderId 相同）内严格要求单调递增，丢弃冷启动重复补发与乱序旧包；
         * - 当 com.android.nfc 重启导致 senderId 变更时自动重置序列号水位。
         */
        public boolean acceptRfSeq(long senderId, long seq) {
            if (seq <= 0L) {
                return true;
            }
            if (senderId != 0L && senderId != lastSenderId) {
                lastSenderId = senderId;
                lastHandledSeq = seq;
                return true;
            }
            if (seq <= lastHandledSeq) {
                return false;
            }
            lastHandledSeq = seq;
            return true;
        }

        /** 处理 RF_ON：进入接触态，或取消挂起的离场倒计时并继续锁定当前卡。 */
        public OnFieldOnAction onFieldOn(long nowMs) {
            if (state == State.AWAITING_REMOVAL) {
                removalToken++;
                state = State.IN_CONTACT;
                pulseCount++;
                return OnFieldOnAction.RESUME_CONTACT_CANCEL_REMOVAL;
            }
            if (state == State.IDLE) {
                state = State.IN_CONTACT;
                sessionStartMs = nowMs;
                lastOffMs = 0L;
                pulseCount = 1;
            } else {
                pulseCount++;
            }
            return OnFieldOnAction.ENTER_CONTACT;
        }

        /**
         * 处理 RF_OFF：进入待离场确认态，等待 removeConfirmMs 持续无场后才触发切卡。
         * 若进程刚冷启动错过了 RF_ON，但 NFC 侧上报了有效的 nfcDurationMs > 0，则补建接触会话防止漏切。
         */
        public RemovalSchedule onFieldOff(long nowMs, long nfcDurationMs, int removeConfirmMs) {
            int clampedDelay = clampRemoveConfirmMs(removeConfirmMs);
            if (state == State.IDLE) {
                if (nfcDurationMs <= 0L) {
                    return new RemovalSchedule(false, removalToken, 0);
                }
                sessionStartMs = Math.max(0L, nowMs - nfcDurationMs);
                pulseCount = 1;
            }
            state = State.AWAITING_REMOVAL;
            lastOffMs = nowMs;
            removalToken++;
            return new RemovalSchedule(true, removalToken, clampedDelay);
        }

        /** 处理离场确认计时器到期：复检实时在场状态与冷却期后，决定是否切到下一张卡。 */
        public TimeoutDecision onRemovalTimeout(long token, long nowMs, boolean currentlyInField, int cooldownMs) {
            if (state != State.AWAITING_REMOVAL || token != removalToken) {
                return new TimeoutDecision(TimeoutOutcome.IGNORE, 0L, pulseCount, -1L);
            }
            long spanMs = (sessionStartMs > 0L && lastOffMs >= sessionStartMs)
                    ? (lastOffMs - sessionStartMs) : 0L;
            int pulses = pulseCount;
            if (currentlyInField) {
                state = State.IN_CONTACT;
                return new TimeoutDecision(TimeoutOutcome.ABORT_REENTERED, spanMs, pulses, -1L);
            }

            int clampedCooldown = clampCooldownMs(cooldownMs);
            long sinceLast = lastSwitchMs >= 0L ? (nowMs - lastSwitchMs) : -1L;
            clearSession();
            if (sinceLast >= 0L && sinceLast < clampedCooldown) {
                return new TimeoutDecision(TimeoutOutcome.SKIP_COOLDOWN, spanMs, pulses, sinceLast);
            }
            return new TimeoutDecision(TimeoutOutcome.SWITCH_NEXT, spanMs, pulses, sinceLast);
        }

        /** 仅在真正完成一次切卡后更新冷却时间戳。 */
        public void markSwitchCommitted(long nowMs) {
            lastSwitchMs = nowMs;
        }

        /** 复位当前接触会话并使所有挂起的离场回调失效（用于关闭开关或手动切卡）。 */
        public void resetSession() {
            removalToken++;
            clearSession();
        }

        private void clearSession() {
            state = State.IDLE;
            sessionStartMs = 0L;
            lastOffMs = 0L;
            pulseCount = 0;
        }
    }
}
