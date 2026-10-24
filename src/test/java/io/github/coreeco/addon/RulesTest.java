package io.github.coreeco.addon;

import org.junit.jupiter.api.Test;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class RulesTest {
    @Test void chanceExtremesAreCertain() {
        Random random = new Random(23);
        for (int i = 0; i < 1000; i++) { assertTrue(Rules.roll(100, random)); assertFalse(Rules.roll(0, random)); }
    }
    @Test void fractionalChancesAreSupported() {
        Random random = new Random(23);
        int hits = 0;
        for (int i = 0; i < 10000; i++) if (Rules.roll(0.5, random)) hits++;
        assertTrue(hits > 20 && hits < 90);
    }
    @Test void upgradingAtFullCapacityIsAllowedButAddingIsNot() {
        assertTrue(Rules.allowsCount(5, 5, 5));
        assertFalse(Rules.allowsCount(5, 6, 5));
        assertTrue(Rules.allowsCount(8, 8, 5));
        assertFalse(Rules.allowsCount(8, 9, 5));
    }
    @Test void equalLevelBooksUpgradeAndNeverDowngrade() {
        assertEquals(4, Rules.mergeLevel(3, 3, 5));
        assertEquals(5, Rules.mergeLevel(5, 5, 5));
        assertEquals(4, Rules.mergeLevel(4, 2, 5));
        assertEquals(3, Rules.mergeLevel(0, 3, 5));
    }
    @Test void slotExpansionClampsWithoutIntegerOverflow() {
        assertEquals(15, Rules.expandedCapacity(14, 5, 15));
        assertEquals(Integer.MAX_VALUE, Rules.expandedCapacity(Integer.MAX_VALUE - 1, 20, Integer.MAX_VALUE));
    }
    @Test void experienceCurveBoundariesAreContinuous() {
        for (int level = 0; level < 1000; level++) assertEquals(Rules.xpToNext(level), Rules.totalXp(level + 1) - Rules.totalXp(level));
        assertEquals(0, Rules.totalXp(0));
        assertEquals(1395, Rules.totalXp(30));
    }
    @Test void removedFeatureItemIdsAreNotRecognized() {
        assertTrue(ItemType.parse("soulgem").isEmpty());
        assertTrue(ItemType.parse("soultracker").isEmpty());
        assertTrue(ItemType.parse("heroic").isEmpty());
        assertEquals(ItemType.WHITESCROLL, ItemType.parse("white-scroll").orElseThrow());
    }
}
