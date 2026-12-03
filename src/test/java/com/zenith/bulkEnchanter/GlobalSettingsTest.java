package com.zenith.bulkEnchanter;

import com.zenith.mc.block.BlockPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GlobalSettingsTest {
    @Test void trimIsGlobalAndArmorOnly() {
        var config = new BulkEnchanterConfig();
        var armor = new BulkEnchanterConfig.Output();
        armor.item = "minecraft:diamond_helmet";
        var tool = new BulkEnchanterConfig.Output();
        tool.item = "minecraft:diamond_pickaxe";
        assertEquals("minecraft:emerald", config.trimMaterial);
        assertFalse(config.shouldTrim(armor));
        config.trimEnabled = true;
        assertTrue(config.shouldTrim(armor));
        assertFalse(config.shouldTrim(tool));
        tool.item = "minecraft:mace";
        assertFalse(config.shouldTrim(tool));
    }
    @Test void limitedRunUsesSeparateChest() {
        var config = new BulkEnchanterConfig();
        var output = new BulkEnchanterConfig.Output();
        output.outputChest = new BlockPos(1,2,3);
        config.limitedRunOutputChest = new BlockPos(4,5,6);
        assertEquals(output.outputChest, config.storageChest(output));
        config.limitedRun = true;
        assertEquals(config.limitedRunOutputChest, config.storageChest(output));
    }
    @Test void legacyTrimMigratesOnceWithoutChangingMaterial() {
        var config = new BulkEnchanterConfig();
        config.trimMaterial = "minecraft:amethyst_shard";
        var output = new BulkEnchanterConfig.Output();
        output.trim = true;
        config.outputs.put("helmet", output);
        config.migrate();
        assertTrue(config.trimEnabled);
        assertFalse(output.trim);
        assertEquals(3, config.schemaVersion);
        assertEquals("minecraft:amethyst_shard", config.trimMaterial);
        config.trimEnabled = false;
        config.migrate();
        assertFalse(config.trimEnabled);
    }
}
