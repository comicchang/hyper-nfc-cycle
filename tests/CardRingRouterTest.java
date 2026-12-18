package com.ooxxcc.nfctoggle;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 纯 JVM 行为测试：验证门禁卡类型过滤与 N 卡循环轮询路由。
 */
public class CardRingRouterTest {

    public static void main(String[] args) {
        testDoorCardFilter();
        testTwoCardCycle();
        testMultiCardCycle();
        testNonRingCardSkippedOnAutoAndJumpsOnManual();
        testLegacyMigrationAndInvalidCardPruning();
        testBurstTimingAndLimitGuards();
        System.out.println("ALL 6 TESTS PASSED");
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

    private static void testBurstTimingAndLimitGuards() {
        assertEq(700, CardRingRouter.DEFAULT_SCAN_INTERVAL_MS, "default burst interval is 700ms");
        assertEq(200, CardRingRouter.clampScanIntervalMs(50), "interval lower clamp");
        assertEq(700, CardRingRouter.clampScanIntervalMs(700), "interval 700ms kept");
        assertEq(3000, CardRingRouter.clampScanIntervalMs(9999), "interval upper clamp");
        assertEq(200, CardRingRouter.clampStopGraceMs(10), "grace lower clamp");
        assertEq(700, CardRingRouter.clampStopGraceMs(700), "grace 700ms kept");
        assertEq(3000, CardRingRouter.clampStopGraceMs(8000), "grace upper clamp");
        assertFalse(CardRingRouter.isBurstLimitReached(0), "step 0 below limit");
        assertFalse(CardRingRouter.isBurstLimitReached(CardRingRouter.MAX_BURST_STEPS - 1), "last step below limit");
        assertTrue(CardRingRouter.isBurstLimitReached(CardRingRouter.MAX_BURST_STEPS), "limit reached");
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
