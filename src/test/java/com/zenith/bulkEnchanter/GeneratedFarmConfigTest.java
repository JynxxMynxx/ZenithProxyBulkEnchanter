package com.zenith.bulkEnchanter;

import com.zenith.bulkEnchanter.command.BulkConfigImport;
import com.zenith.bulkEnchanter.planner.EnchantmentPlanner;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GeneratedFarmConfigTest {
    @Test void localFarmDocumentHasValidEnchantPlansAndSettings() throws Exception {
        var path = Path.of("bigHoleEnchantingConfig1.0.txt");
        // Personal farm coordinates are deliberately not published in the repository.
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.exists(path));
        var commands = BulkConfigImport.commands(Files.readString(path));
        var items = new LinkedHashMap<String,String>();
        var books = new LinkedHashMap<String,List<String>>();
        for (String command : commands) {
            var parts = command.split("\\s+");
            if (parts[1].equals("addOutput")) {
                assertNull(items.put(parts[2],parts[3]));
                books.put(parts[2], new ArrayList<>());
            } else if (parts[1].equals("addEnchant")) books.get(parts[2]).add(parts[3]);
        }
        assertEquals(9, items.size());
        assertFalse(items.containsKey("pvpSword"));
        items.forEach((id,item) -> assertDoesNotThrow(() -> EnchantmentPlanner.calculate(item,books.get(id))));
        assertTrue(commands.contains("bulkEnchanter set trimEnabled true"));
        assertTrue(commands.contains("bulkEnchanter set trimMaterial minecraft:emerald"));
        assertTrue(commands.stream().anyMatch(c -> c.startsWith("bulkEnchanter set limitedRunOutputChest ")));
        assertEquals(27, commands.stream().filter(c -> c.startsWith("bulkEnchanter set inputChest ")).count());
    }
}
