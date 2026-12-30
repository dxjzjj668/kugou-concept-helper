package com.dxjzjj.kgconcept.autosign;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The quality ladder: Hi-Res(5) → 无损(3) → 高品(2) → 标准(1) → 流畅(0) → 放弃.
 *
 * The host skips tier 4 in its own numbering, so the ladder must step 5 → 3 and
 * must never land on 4 (no such enum constant exists; asking for it would hand
 * the player a null).
 */
public final class QualityLadderTest {

    @Test
    public void walksDownEveryPublishedTier() {
        assertEquals(QualityLadder.TIER_LOSSLESS, QualityLadder.nextLower(QualityLadder.TIER_HIRES));
        assertEquals(QualityLadder.TIER_HIGH, QualityLadder.nextLower(QualityLadder.TIER_LOSSLESS));
        assertEquals(QualityLadder.TIER_STANDARD, QualityLadder.nextLower(QualityLadder.TIER_HIGH));
        assertEquals(QualityLadder.TIER_LOW, QualityLadder.nextLower(QualityLadder.TIER_STANDARD));
    }

    @Test
    public void neverLandsOnTheSkippedTier() {
        int tier = QualityLadder.TIER_HIRES;
        while (tier > QualityLadder.TIER_NONE) {
            assertFalse("ladder landed on the skipped tier 4", tier == 4);
            tier = QualityLadder.nextLower(tier);
        }
    }

    @Test
    public void endsInGiveUp() {
        assertEquals(QualityLadder.TIER_NONE, QualityLadder.nextLower(QualityLadder.TIER_LOW));
        assertEquals(QualityLadder.TIER_NONE, QualityLadder.nextLower(QualityLadder.TIER_NONE));
    }

    @Test
    public void fullWalkReachesNoneInFiveSteps() {
        int tier = QualityLadder.TIER_HIRES;
        int steps = 0;
        while (tier > QualityLadder.TIER_NONE) {
            tier = QualityLadder.nextLower(tier);
            steps++;
            assertTrue("ladder did not terminate", steps <= 10);
        }
        assertEquals(5, steps);
    }

    @Test
    public void labelsAreStable() {
        assertEquals("Hi-Res", QualityLadder.label(QualityLadder.TIER_HIRES));
        assertEquals("无损", QualityLadder.label(QualityLadder.TIER_LOSSLESS));
        assertEquals("高品", QualityLadder.label(QualityLadder.TIER_HIGH));
        assertEquals("标准", QualityLadder.label(QualityLadder.TIER_STANDARD));
        assertEquals("流畅", QualityLadder.label(QualityLadder.TIER_LOW));
        assertEquals("不强制", QualityLadder.label(QualityLadder.TIER_NONE));
    }

    @Test
    public void onlyRealTiersAreAccepted() {
        assertTrue(QualityLadder.isRealTier(QualityLadder.TIER_HIRES));
        assertTrue(QualityLadder.isRealTier(QualityLadder.TIER_LOW));
        assertFalse("tier 4 does not exist in the host enum", QualityLadder.isRealTier(4));
        assertFalse(QualityLadder.isRealTier(QualityLadder.TIER_NONE));
    }
}
