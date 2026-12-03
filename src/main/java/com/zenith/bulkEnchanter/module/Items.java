package com.zenith.bulkEnchanter.module;

import com.zenith.cache.data.inventory.Container;
import com.zenith.mc.item.ItemRegistry;
import com.zenith.mc.enchantment.EnchantmentRegistry;
import com.zenith.bulkEnchanter.BulkEnchanterConfig.Output;
import com.zenith.bulkEnchanter.planner.EnchantmentPlanner;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import java.util.*;
import java.util.function.Predicate;
import static com.zenith.Globals.CACHE;

final class Items {
    static Container open() { return CACHE.getPlayerCache().getInventoryCache().getOpenContainer(); }
    static boolean empty(ItemStack s) { return s == null || s.getAmount() <= 0; }
    static String name(ItemStack s) { return empty(s) ? "" : "minecraft:" + ItemRegistry.REGISTRY.get(s.getId()).name().replace("minecraft:", ""); }
    static int id(String name) {
        var data = ItemRegistry.REGISTRY.get(EnchantmentPlanner.id(name).substring(10));
        if (data == null) throw new IllegalArgumentException("Unknown item: " + name);
        return data.id();
    }
    static Map<String,Integer> enchants(ItemStack s) {
        var result = new TreeMap<String,Integer>();
        if (empty(s)) return result;
        var e = s.getDataComponentsOrEmpty().get(name(s).equals("minecraft:enchanted_book") ? DataComponentTypes.STORED_ENCHANTMENTS : DataComponentTypes.ENCHANTMENTS);
        if (e != null) e.getEnchantments().forEach((key, level) -> {
            var data = EnchantmentRegistry.REGISTRY.get(key);
            if (data != null) result.put("minecraft:" + data.name().replace("minecraft:", ""), level);
        });
        return result;
    }
    static int repair(ItemStack s) { return empty(s) ? 0 : s.getDataComponentsOrEmpty().getOrDefault(DataComponentTypes.REPAIR_COST, 0); }
    static String signature(ItemStack s) {
        if (empty(s)) return "";
        // Damage is intentionally excluded: Mending may repair the reserved sword between ticks.
        return name(s) + "|" + enchants(s) + "|" + repair(s) + "|" + s.getDataComponentsOrEmpty().get(DataComponentTypes.TRIM);
    }
    static Predicate<ItemStack> item(String id) { return s -> !empty(s) && name(s).equals(id); }
    static Predicate<ItemStack> base(String id) { return s -> item(id).test(s) && enchants(s).isEmpty() && repair(s) == 0; }
    static Predicate<ItemStack> book(String enchant) {
        var level = EnchantmentPlanner.ENCHANTMENTS.get(enchant).level();
        return s -> name(s).equals("minecraft:enchanted_book") && repair(s) == 0 && enchants(s).equals(Map.of(enchant,level));
    }
    static boolean sword(ItemStack s) { return name(s).equals("minecraft:netherite_sword") && enchants(s).getOrDefault("minecraft:mending",0) >= 1; }
    static int first(Container c) { return c.getContainerId() == 0 ? 9 : c.getSize() - 36; }
    static int find(Predicate<ItemStack> filter) {
        var c = open();
        for (int i = first(c); i < (c.getContainerId() == 0 ? 45 : c.getSize()); i++) if (filter.test(c.getItemStack(i))) return i;
        return -1;
    }
    static int count(Predicate<ItemStack> filter) {
        var c = open(); int total = 0;
        for (int i = first(c); i < (c.getContainerId() == 0 ? 45 : c.getSize()); i++) if (filter.test(c.getItemStack(i))) total += c.getItemStack(i).getAmount();
        return total;
    }
    static int free() { var c = open(); int n = 0; for (int i=first(c); i<(c.getContainerId()==0?45:c.getSize()); i++) if(empty(c.getItemStack(i))) n++; return n; }
    static Map<String,Integer> snapshot() {
        var c = open(); var map = new TreeMap<String,Integer>();
        for (int i = first(c); i < (c.getContainerId()==0?45:c.getSize()); i++) {
            var s = c.getItemStack(i); if (!empty(s)) map.merge(signature(s), s.getAmount(), Integer::sum);
        }
        return map;
    }
    static Map<String,Integer> desired(Output output, int mask) {
        var result = new TreeMap<String,Integer>();
        for(int i=0;i<output.enchantments.size();i++) if((mask & (2<<i))!=0) {
            var e=output.enchantments.get(i); result.put(e,EnchantmentPlanner.ENCHANTMENTS.get(e).level());
        }
        return result;
    }
    static Predicate<ItemStack> node(Output output, int mask, int penalty) {
        String item = (mask & 1)!=0 ? EnchantmentPlanner.resultItem(output.item) : "minecraft:enchanted_book";
        var enchants = desired(output,mask);
        return s -> name(s).equals(item) && enchants(s).equals(enchants) && repair(s)==penalty;
    }
    static boolean armor(String item) { return item.endsWith("_helmet") || item.endsWith("_chestplate") || item.endsWith("_leggings") || item.endsWith("_boots"); }
}
