package com.zenith.bulkEnchanter.planner;
import java.util.*;

/** Subset DP over fresh maximum-level books, minimizing total levels. */
public final class EnchantmentPlanner {
    public record Enchant(int level, int weight, Set<String> items) {}
    public static final Map<String, Enchant> ENCHANTMENTS = definitions();
    private EnchantmentPlanner() {}
    public static String id(String value) {
        if (value == null || !value.matches("minecraft:[a-z0-9_]+"))
            throw new IllegalArgumentException("Use a Minecraft ID such as minecraft:unbreaking");
        return value;
    }
    public static String resultItem(String item) {
        return item.equals("minecraft:mace") ? item : item.replace("minecraft:diamond_", "minecraft:netherite_");
    }
    public static void validate(String item, List<String> enchants) {
        id(item);
        if (!Set.of("sword", "pickaxe", "axe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots")
                .stream().anyMatch(s -> item.equals("minecraft:diamond_" + s)) && !item.equals("minecraft:mace"))
            throw new IllegalArgumentException("Base item must be diamond gear or minecraft:mace");
        if (enchants.isEmpty() || enchants.size() > 10) throw new IllegalArgumentException("Configure 1 to 10 enchantments");
        if (new HashSet<>(enchants).size() != enchants.size()) throw new IllegalArgumentException("Duplicate enchantment");
        String type = item.substring(item.lastIndexOf('_') + 1).replace("minecraft:", "");
        for (String e : enchants) {
            var data = ENCHANTMENTS.get(id(e));
            if (data == null || !data.items.contains(type)) throw new IllegalArgumentException(e + " cannot be applied to " + item);
        }
        for (String group : List.of("sharpness smite bane_of_arthropods density breach", "protection fire_protection blast_protection projectile_protection", "fortune silk_touch", "depth_strider frost_walker")) {
            long count = Arrays.stream(group.split(" ")).filter(s -> enchants.contains("minecraft:" + s)).count();
            if (count > 1) throw new IllegalArgumentException("Incompatible enchantments: " + group);
        }
    }
    private record Plan(int value, int work, int repair, int cost, List<EnchantmentOrder.Step> steps) {}
    public static EnchantmentOrder calculate(String item, List<String> books) {
        validate(item, books);
        int size = 1 << (books.size() + 1);
        List<Map<Integer, Plan>> dp = new ArrayList<>(size);
        for (int i = 0; i < size; i++) dp.add(new HashMap<>());
        dp.get(1).put(0, new Plan(0, 0, 0, 0, List.of()));
        for (int i = 0; i < books.size(); i++) {
            var e=ENCHANTMENTS.get(books.get(i));
            dp.get(2 << i).put(0, new Plan(e.level*e.weight, 0, 0, 0, List.of()));
        }
        for (int mask = 1; mask < size; mask++) {
            if (Integer.bitCount(mask) < 2) continue;
            for (int left = (mask - 1) & mask; left != 0; left = (left - 1) & mask) {
                int right = mask ^ left;
                if (right == 0 || (left & right) != 0 || ((right & 1) != 0)) continue;
                for (var a : dp.get(left).values()) for (var b : dp.get(right).values()) {
                    int operation = b.value + a.repair + b.repair;
                    if (operation >= 40) continue;
                    int work = Math.max(a.work,b.work)+1, repair = (1 << work)-1;
                    int cost = a.cost + b.cost + operation;
                    var current = dp.get(mask).get(work);
                    if (current != null && current.cost <= cost) continue;
                    var steps = new ArrayList<>(a.steps); steps.addAll(b.steps);
                    steps.add(new EnchantmentOrder.Step(left, right, mask, a.repair, b.repair, repair, operation));
                    dp.get(mask).put(work, new Plan(a.value+b.value,work,repair,cost,List.copyOf(steps)));
                }
            }
        }
        var best = dp.get(size - 1).values().stream().min(Comparator.comparingInt(Plan::cost).thenComparingInt(Plan::work))
            .orElseThrow(() -> new IllegalArgumentException("No plan under the 40-level anvil limit"));
        return new EnchantmentOrder(best.steps, best.cost);
    }
    private static Map<String, Enchant> definitions() {
        var m = new LinkedHashMap<String, Enchant>();
        String all = "sword pickaxe axe shovel hoe helmet chestplate leggings boots mace";
        add(m,"unbreaking",3,1,all); add(m,"mending",1,2,all); add(m,"vanishing_curse",1,4,all);
        add(m,"sharpness",5,1,"sword axe"); add(m,"smite",5,1,"sword axe mace"); add(m,"bane_of_arthropods",5,1,"sword axe mace");
        add(m,"efficiency",5,1,"pickaxe axe shovel hoe"); add(m,"fortune",3,2,"pickaxe axe shovel hoe"); add(m,"silk_touch",1,4,"pickaxe axe shovel hoe");
        add(m,"fire_aspect",2,2,"sword mace"); add(m,"knockback",2,1,"sword"); add(m,"looting",3,2,"sword"); add(m,"sweeping_edge",3,2,"sword");
        add(m,"protection",4,1,"helmet chestplate leggings boots"); add(m,"fire_protection",4,1,"helmet chestplate leggings boots");
        add(m,"blast_protection",4,2,"helmet chestplate leggings boots"); add(m,"projectile_protection",4,1,"helmet chestplate leggings boots");
        add(m,"thorns",3,4,"helmet chestplate leggings boots"); add(m,"binding_curse",1,4,"helmet chestplate leggings boots");
        add(m,"respiration",3,2,"helmet"); add(m,"aqua_affinity",1,2,"helmet"); add(m,"swift_sneak",3,4,"leggings");
        add(m,"feather_falling",4,1,"boots"); add(m,"depth_strider",3,2,"boots"); add(m,"frost_walker",2,2,"boots"); add(m,"soul_speed",3,4,"boots");
        add(m,"density",5,1,"mace"); add(m,"breach",4,2,"mace"); add(m,"wind_burst",3,2,"mace");
        return Collections.unmodifiableMap(m);
    }
    private static void add(Map<String, Enchant> m, String name, int level, int weight, String items) {
        m.put("minecraft:" + name, new Enchant(level, weight, Set.of(items.split(" "))));
    }
}
