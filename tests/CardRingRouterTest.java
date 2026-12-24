package com.ooxxcc.nfctoggle;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 纯 JVM 行为测试：验证门禁卡类型过滤、N 卡循环路由与「场内锁定 + 显式离场切卡」状态机。
 */
public class CardRingRouterTest {

    public static void main(String[] args) {
        testDoorCardFilter();
        testTwoCardCycle();
        testMultiCardCycle();
        testNonRingCardSkippedOnAutoAndJumpsOnManual();
        testLegacyMigrationAndInvalidCardPruning();
        testTimingClamps();
        testHoldCardDuringLongAndPulsedContact();
        testExplicitRemoveSwitchesOnceAndReenterNextCard();
        testReenterAtTimeoutAbortsSwitch();
        testCooldownPreventsDoubleSwitch();
        testSeqDedupAndSenderRestartReset();
        testColdStartRfOffAndStrayRfOff();
        testResetCancelsPendingRemoval();
        System.out.println("ALL 13 TESTS PASSED");
    }

    private static void testDoorCardFilter() {
        assertTrue(CardRingRouter.isDoorAccessCard("MIFARE_ENTRANCE", "A0000001"), "MIFARE door card must pass");
        assertTrue(CardRingRouter.isDoorAccessCard("", "A0000002"), "empty cardType from getMifareCards must pass");
        assertFalse(CardRingRouter.isDoorAccessCard("TRANSIT", "A0000003"), "transit card must be rejected");
        assertFalse(CardRingRouter.isDoorAccessCard("BANK_UNIONPAY", "A0000004"), "bank card must be rejected");
        assertFalse(CardRingRouter.isDoorAccessCard("CAR_KEY", "A0000005"), "car key must be rejected");
        assertFalse(CardRingRouter.isDoorAccessCard("EID", "A0000006"), "eID must be rejected");
        assertFalse(CardRingRouter.isDoorAccessCard("CITY_UCC", "A0000007"), "city transit must be rejected");
        assertFalse(CardRingRouter.isDoorAccessCard("SIM_PAY", "A0000008"), "payment card must be rejected");
        assertFalse(CardRingRouter.isDoorAccessCard("交通卡", "A0000009"), "Chinese transit must be rejected");
        assertFalse(CardRingRouter.isDoorAccessCard("MIFARE_ENTRANCE", "  "), "blank AID must be rejected");
    }

    private static void testTwoCardCycle() {
        List<String> ring = Arrays.asList("AID_A", "AID_B");
        assertEq("AID_B", CardRingRouter.resolveNext(ring, "AID_A", false), "A -> B");
        assertEq("AID_A", CardRingRouter.resolveNext(ring, "AID_B", false), "B -> A");
    }

    private static void testMultiCardCycle() {
        List<String> ring = Arrays.asList("AID_1", "AID_2", "AID_3", "AID_4");
        assertEq("AID_2", CardRingRouter.resolveNext(ring, "AID_1", false), "1 -> 2");
        assertEq("AID_3", CardRingRouter.resolveNext(ring, "AID_2", false), "2 -> 3");
        assertEq("AID_4", CardRingRouter.resolveNext(ring, "AID_3", false), "3 -> 4");
        assertEq("AID_1", CardRingRouter.resolveNext(ring, "AID_4", false), "4 -> 1 wrap");
    }

    private static void testNonRingCardSkippedOnAutoAndJumpsOnManual() {
        List<String> ring = Arrays.asList("AID_1", "AID_2", "AID_3");
        assertEq(null, CardRingRouter.resolveNext(ring, "BUS_CARD", false), "auto must skip non-ring card");
        assertEq("AID_1", CardRingRouter.resolveNext(ring, "BUS_CARD", true), "manual jumps to first door card");
        assertEq(null, CardRingRouter.resolveNext(Collections.singletonList("AID_1"), "AID_1", false), "ring < 2 disabled");
    }

    private static void testLegacyMigrationAndInvalidCardPruning() {
        List<String> migrated = CardRingRouter.parseRing("", "OLD_A", "OLD_B");
        assertEq(Arrays.asList("OLD_A", "OLD_B"), migrated, "legacy A/B migrates cleanly");
        List<String> dedup = CardRingRouter.parseRing("C1, C2, C1, C3", "OLD_A", "OLD_B");
        assertEq(Arrays.asList("C1", "C2", "C3"), dedup, "dedup preserves order");
        Set<String> valid = new HashSet<>(Arrays.asList("C1", "C3"));
        assertEq(Arrays.asList("C1", "C3"), CardRingRouter.retainValidDoorCards(dedup, valid), "prune removed door cards");
    }

    private static void testTimingClamps() {
        assertEq(650, CardRingRouter.DEFAULT_REMOVE_CONFIRM_MS, "default remove confirm is 650ms");
        assertEq(200, CardRingRouter.clampRemoveConfirmMs(50), "remove confirm lower clamp");
        assertEq(650, CardRingRouter.clampRemoveConfirmMs(650), "remove confirm 650ms kept");
        assertEq(3000, CardRingRouter.clampRemoveConfirmMs(9999), "remove confirm upper clamp");
        assertEq(900, CardRingRouter.DEFAULT_COOLDOWN_MS, "default cooldown is 900ms");
        assertEq(300, CardRingRouter.clampCooldownMs(10), "cooldown lower clamp");
        assertEq(10000, CardRingRouter.clampCooldownMs(99999), "cooldown upper clamp");
    }

    private static void testHoldCardDuringLongAndPulsedContact() {
        CardRingRouter.ContactSwitchStateMachine sm = new CardRingRouter.ContactSwitchStateMachine();
        // 首次贴上读卡器
        assertEq(CardRingRouter.ContactSwitchStateMachine.OnFieldOnAction.ENTER_CONTACT,
                sm.onFieldOn(1000L), "enter contact");
        assertEq(CardRingRouter.ContactSwitchStateMachine.State.IN_CONTACT, sm.getState(), "state IN_CONTACT");

        // 模拟脉冲读卡器或手微抖：贴着 10 秒内断续关场 3 次（每次断场 300ms < 650ms），绝不切卡
        CardRingRouter.ContactSwitchStateMachine.RemovalSchedule s1 = sm.onFieldOff(1800L, 800L, 650);
        assertTrue(s1.shouldSchedule, "off #1 schedules confirm");
        assertEq(CardRingRouter.ContactSwitchStateMachine.OnFieldOnAction.RESUME_CONTACT_CANCEL_REMOVAL,
                sm.onFieldOn(2100L), "pulse #2 cancels removal");
        // 旧 token 到期必须被忽略
        assertEq(CardRingRouter.ContactSwitchStateMachine.TimeoutOutcome.IGNORE,
                sm.onRemovalTimeout(s1.token, 2450L, true, 900).outcome, "stale token #1 ignored");

        CardRingRouter.ContactSwitchStateMachine.RemovalSchedule s2 = sm.onFieldOff(5000L, 2900L, 650);
        assertEq(CardRingRouter.ContactSwitchStateMachine.OnFieldOnAction.RESUME_CONTACT_CANCEL_REMOVAL,
                sm.onFieldOn(5400L), "pulse #3 cancels removal");
        assertEq(CardRingRouter.ContactSwitchStateMachine.TimeoutOutcome.IGNORE,
                sm.onRemovalTimeout(s2.token, 5650L, false, 900).outcome, "stale token #2 ignored");

        assertEq(CardRingRouter.ContactSwitchStateMachine.State.IN_CONTACT, sm.getState(), "still locked on same card");
        assertEq(3, sm.getPulseCount(), "3 pulses merged into single contact");
    }

    private static void testExplicitRemoveSwitchesOnceAndReenterNextCard() {
        CardRingRouter.ContactSwitchStateMachine sm = new CardRingRouter.ContactSwitchStateMachine();
        sm.onFieldOn(1000L);
        sm.onFieldOff(1500L, 500L, 650);
        sm.onFieldOn(1800L); // 脉冲续接
        CardRingRouter.ContactSwitchStateMachine.RemovalSchedule sFinal = sm.onFieldOff(2600L, 800L, 650);
        assertTrue(sFinal.shouldSchedule, "final RF_OFF schedules removal");
        assertEq(650, sFinal.delayMs, "confirm delay 650ms");

        // 显式拿开持续 650ms 无场，触发唯一一次切卡
        CardRingRouter.ContactSwitchStateMachine.TimeoutDecision d =
                sm.onRemovalTimeout(sFinal.token, 3250L, false, 900);
        assertEq(CardRingRouter.ContactSwitchStateMachine.TimeoutOutcome.SWITCH_NEXT, d.outcome, "switch after explicit remove");
        assertEq(1600L, d.contactSpanMs, "merged contact span");
        assertEq(2, d.pulseCount, "merged pulse count");
        sm.markSwitchCommitted(3250L);
        assertEq(CardRingRouter.ContactSwitchStateMachine.State.IDLE, sm.getState(), "back to IDLE after switch");

        // 再次放回读卡器，进入新一轮接触（锁定下一张卡）
        assertEq(CardRingRouter.ContactSwitchStateMachine.OnFieldOnAction.ENTER_CONTACT,
                sm.onFieldOn(4300L), "re-enter starts fresh contact");
        assertEq(1, sm.getPulseCount(), "fresh pulse count");
    }

    private static void testReenterAtTimeoutAbortsSwitch() {
        CardRingRouter.ContactSwitchStateMachine sm = new CardRingRouter.ContactSwitchStateMachine();
        sm.onFieldOn(1000L);
        CardRingRouter.ContactSwitchStateMachine.RemovalSchedule sched = sm.onFieldOff(1400L, 400L, 650);
        // 计时器刚到期时实时标志显示用户已重新贴回读卡器，必须放弃切卡
        CardRingRouter.ContactSwitchStateMachine.TimeoutDecision d =
                sm.onRemovalTimeout(sched.token, 2050L, true, 900);
        assertEq(CardRingRouter.ContactSwitchStateMachine.TimeoutOutcome.ABORT_REENTERED, d.outcome, "abort when back in field");
        assertEq(CardRingRouter.ContactSwitchStateMachine.State.IN_CONTACT, sm.getState(), "back to IN_CONTACT");
    }

    private static void testCooldownPreventsDoubleSwitch() {
        CardRingRouter.ContactSwitchStateMachine sm = new CardRingRouter.ContactSwitchStateMachine();
        sm.onFieldOn(1000L);
        CardRingRouter.ContactSwitchStateMachine.RemovalSchedule s1 = sm.onFieldOff(1300L, 300L, 300);
        assertEq(CardRingRouter.ContactSwitchStateMachine.TimeoutOutcome.SWITCH_NEXT,
                sm.onRemovalTimeout(s1.token, 1600L, false, 900).outcome, "first switch ok");
        sm.markSwitchCommitted(1600L);

        // 400ms 内立刻又触发一次极短离场（< 900ms 冷却），防止连跳两张卡
        sm.onFieldOn(1700L);
        CardRingRouter.ContactSwitchStateMachine.RemovalSchedule s2 = sm.onFieldOff(1800L, 100L, 300);
        assertEq(CardRingRouter.ContactSwitchStateMachine.TimeoutOutcome.SKIP_COOLDOWN,
                sm.onRemovalTimeout(s2.token, 2100L, false, 900).outcome, "second switch blocked by cooldown");
    }

    private static void testSeqDedupAndSenderRestartReset() {
        CardRingRouter.ContactSwitchStateMachine sm = new CardRingRouter.ContactSwitchStateMachine();
        assertTrue(sm.acceptRfSeq(100L, 1L), "seq 1 accepted");
        assertFalse(sm.acceptRfSeq(100L, 1L), "duplicate seq 1 rejected");
        assertTrue(sm.acceptRfSeq(100L, 2L), "seq 2 accepted");
        assertFalse(sm.acceptRfSeq(100L, 1L), "out-of-order stale seq 1 rejected");
        // NFC 进程重启，senderId 变更且 seq 归零从 1 重新计数
        assertTrue(sm.acceptRfSeq(200L, 1L), "new sender resets seq watermark");
        assertFalse(sm.acceptRfSeq(200L, 1L), "duplicate on new sender rejected");
    }

    private static void testColdStartRfOffAndStrayRfOff() {
        CardRingRouter.ContactSwitchStateMachine sm = new CardRingRouter.ContactSwitchStateMachine();
        // 无 RF_ON 且无有效 duration 的孤立 RF_OFF 忽略
        assertFalse(sm.onFieldOff(1000L, -1L, 650).shouldSchedule, "stray RF_OFF ignored");
        assertFalse(sm.onFieldOff(1000L, 0L, 650).shouldSchedule, "zero duration stray RF_OFF ignored");

        // 冷启动错过了 RF_ON，但 NFC 侧带上了真实持续时长 duration=320ms
        CardRingRouter.ContactSwitchStateMachine.RemovalSchedule sched = sm.onFieldOff(2000L, 320L, 650);
        assertTrue(sched.shouldSchedule, "cold-start RF_OFF with duration schedules removal");
        CardRingRouter.ContactSwitchStateMachine.TimeoutDecision d =
                sm.onRemovalTimeout(sched.token, 2650L, false, 900);
        assertEq(CardRingRouter.ContactSwitchStateMachine.TimeoutOutcome.SWITCH_NEXT, d.outcome, "cold-start switches cleanly");
        assertEq(320L, d.contactSpanMs, "cold-start span reconstructed from duration");
    }

    private static void testResetCancelsPendingRemoval() {
        CardRingRouter.ContactSwitchStateMachine sm = new CardRingRouter.ContactSwitchStateMachine();
        sm.onFieldOn(1000L);
        CardRingRouter.ContactSwitchStateMachine.RemovalSchedule sched = sm.onFieldOff(1500L, 500L, 650);
        sm.resetSession();
        assertEq(CardRingRouter.ContactSwitchStateMachine.State.IDLE, sm.getState(), "reset returns to IDLE");
        assertEq(CardRingRouter.ContactSwitchStateMachine.TimeoutOutcome.IGNORE,
                sm.onRemovalTimeout(sched.token, 2150L, false, 900).outcome, "reset invalidates pending removal");
    }

    private static void assertEq(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + ": expected=" + expected + " actual=" + actual);
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void assertFalse(boolean cond, String msg) {
        if (cond) throw new AssertionError(msg);
    }
}
