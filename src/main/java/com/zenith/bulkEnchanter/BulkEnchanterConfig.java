package com.zenith.bulkEnchanter;

import com.zenith.mc.block.BlockPos;
import java.util.*;

/** User configuration and durable production progress. */
public class BulkEnchanterConfig {
    public int schemaVersion = 2;
    public boolean enabled, limitedRun;
    public boolean trimEnabled;
    public BlockPos limitedRunOutputChest;
    public int minimumCombatLevel = 5;
    public BlockPos killPos, anvilPos, smithingTablePos;
    public BlockPos anvilChest, upgradeChest, trimKitChest, trimMaterialChest, netheriteChest, foodChest, trashChest;
    public String foodType = "minecraft:golden_carrot";
    public String trimType = "minecraft:silence_armor_trim_smithing_template";
    public String trimMaterial = "minecraft:emerald";
    public Map<String, BlockPos> inputChests = new LinkedHashMap<>();
    public Map<String, Output> outputs = new LinkedHashMap<>();
    public List<Ratio> ratios = new ArrayList<>();
    public Progress progress = new Progress();
    // Legacy foundation configuration, migrated at load.
    public BlockPos killZone;
    public Map<String, Job> jobs = new LinkedHashMap<>();
    public static class Job {
        public boolean enabled = true, upgradeToNetherite;
        public String item = "";
        public BlockPos inputChest, outputChest;
        public List<Enchantment> enchantments = new ArrayList<>();
    }
    public static class Enchantment {
        public String id = "";
        public int level;
        public Enchantment() {}
        public Enchantment(String id, int level) { this.id = id; this.level = level; }
    }
    public static class Output {
        public String item = "";
        public BlockPos outputChest;
        /** Legacy per-output switch, read only during schema migration. */
        public boolean trim;
        public int limitedRunCount;
        public List<String> enchantments = new ArrayList<>();
    }
    public static class Ratio {
        public String first = "", second = "";
        public int firstCount = 1, secondCount = 1;
    }
    public static class Progress {
        public String runId = "", activeOutput = "", phase = "IDLE", pausedReason = "";
        public int batchSize, upgraded, trimmed, completed, step, outputCursor;
        public String turnOutput = "";
        public int turnStored;
        public Map<String, Integer> stored = new LinkedHashMap<>();
        public Map<String, Integer> roundProduced = new LinkedHashMap<>();
        public Set<String> exhaustedItems = new LinkedHashSet<>();
        public Map<String, Integer> collected = new LinkedHashMap<>();
        public String combatSword = "";
        public Pending pending;
        public long startedAt;
    }
    public void migrate() {
        if (schemaVersion < 3) {
            trimEnabled = trimEnabled || outputs.values().stream().anyMatch(o -> o.trim);
            outputs.values().forEach(o -> o.trim = false);
            schemaVersion = 3;
        }
    }
    public boolean shouldTrim(Output output) {
        return trimEnabled && (output.item.endsWith("_helmet") || output.item.endsWith("_chestplate") || output.item.endsWith("_leggings") || output.item.endsWith("_boots"));
    }
    public BlockPos storageChest(Output output) {
        return limitedRun ? limitedRunOutputChest : output.outputChest;
    }
    /** Written before a result/storage click and reconciled before subsequent work. */
    public static class Pending {
        public String kind = "", beforeInventory = "", expectedInventory = "";
        public String output = "", result = "";
        public Map<String,Integer> before = new TreeMap<>(), after = new TreeMap<>();
        public int quantity, step;
        public boolean submitted;
    }
}
