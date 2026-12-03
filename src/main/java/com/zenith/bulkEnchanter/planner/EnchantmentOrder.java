package com.zenith.bulkEnchanter.planner;
import java.util.List;
public record EnchantmentOrder(List<Step> steps, int totalLevels) {
    /** Bit zero represents the item; subsequent bits represent configured books. */
    public record Step(int left, int right, int result, int leftPenalty, int rightPenalty,
                       int resultPenalty, int levelCost) {}
}
