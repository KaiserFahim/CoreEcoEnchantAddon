package io.github.coreeco.addon;

import java.util.random.RandomGenerator;

/** Small deterministic policies kept independent of Bukkit for regression testing. */
public final class Rules {
    private Rules() { }
    public static int percent(int value) { return Math.clamp(value, 0, 100); }
    public static boolean roll(double chance, RandomGenerator random) {
        return chance >= 100 || (chance > 0 && random.nextDouble(100) < chance);
    }
    public static int mergeLevel(int current, int incoming, int maximum) {
        if (current == incoming) return Math.min(maximum, current + 1);
        return Math.min(maximum, Math.max(current, incoming));
    }
    public static boolean allowsCount(int before, int after, int capacity) {
        // Never strip legacy equipment: allow upgrades but not additional enchants.
        return after <= Math.max(before, capacity);
    }
    public static int expandedCapacity(int current, int addition, int maximum) {
        return (int) Math.min(maximum, (long) current + Math.max(0, addition));
    }
    public static long totalXp(int level) {
        if (level < 0) throw new IllegalArgumentException("Negative level");
        if (level <= 16) return (long) level * level + 6L * level;
        if (level <= 31) return (5L * level * level - 81L * level + 720L) / 2;
        return (9L * level * level - 325L * level + 4440L) / 2;
    }
    public static int xpToNext(int level) {
        return level >= 31 ? 9 * level - 158 : level >= 16 ? 5 * level - 38 : 2 * level + 7;
    }
}
