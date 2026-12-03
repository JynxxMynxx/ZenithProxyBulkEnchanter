package com.zenith.bulkEnchanter;

import com.zenith.plugin.api.Plugin;
import com.zenith.plugin.api.PluginAPI;
import com.zenith.plugin.api.ZenithProxyPlugin;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import com.zenith.bulkEnchanter.command.BulkEnchanterCommand;
import com.zenith.bulkEnchanter.module.BulkEnchanterModule;

@Plugin(
    id = BuildConstants.PLUGIN_ID,
    version = BuildConstants.VERSION,
    description = "Bulk Minecraft item enchanting and smithing automation",
    authors = {"ZenithProxyBulkEnchanter"},
    mcVersions = {BuildConstants.MC_VERSION}, // to indicate any MC version: @Plugin(mcVersions = "*")
    mixins = {BuildConstants.MAVEN_GROUP + ".mixin.**"}
)
public class BulkEnchanterPlugin implements ZenithProxyPlugin {
    public static BulkEnchanterConfig PLUGIN_CONFIG;
    public static ComponentLogger LOG;

    @Override
    public void onLoad(PluginAPI pluginAPI) {
        LOG = pluginAPI.getLogger();
        LOG.info("Bulk Enchanter loading...");
        // initialize any configurations before modules or commands might need to read them
        PLUGIN_CONFIG = pluginAPI.registerConfig(BuildConstants.PLUGIN_ID, BulkEnchanterConfig.class);
        if (PLUGIN_CONFIG.killPos == null) PLUGIN_CONFIG.killPos = PLUGIN_CONFIG.killZone;
        if (PLUGIN_CONFIG.outputs.isEmpty() && !PLUGIN_CONFIG.jobs.isEmpty()) {
            PLUGIN_CONFIG.jobs.forEach((id, old) -> {
                var output = new BulkEnchanterConfig.Output();
                output.item = namespaced(old.item);
                output.outputChest = old.outputChest;
                for (var enchantment : old.enchantments) output.enchantments.add(namespaced(enchantment.id.equals("sweeping") ? "sweeping_edge" : enchantment.id));
                PLUGIN_CONFIG.outputs.put(id, output);
                if (old.inputChest != null) PLUGIN_CONFIG.inputChests.putIfAbsent(output.item, old.inputChest);
            });
            // Legacy jobs never executed live; require explicit start after completing locations.
            PLUGIN_CONFIG.enabled = false;
            PLUGIN_CONFIG.jobs.clear();
        }
        PLUGIN_CONFIG.migrate();
        pluginAPI.registerModule(new BulkEnchanterModule());
        pluginAPI.registerCommand(new BulkEnchanterCommand());
        LOG.info("Bulk Enchanter loaded!");
    }
    private static String namespaced(String value) { return value.startsWith("minecraft:") ? value : "minecraft:" + value; }
}
