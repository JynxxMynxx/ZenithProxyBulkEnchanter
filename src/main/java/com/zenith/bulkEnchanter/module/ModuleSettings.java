package com.zenith.bulkEnchanter.module;
import com.zenith.module.impl.*;
import com.zenith.util.config.Config;
import java.util.*;
import static com.zenith.Globals.*;

/** Restore every shared setting this plugin temporarily owns. */
final class ModuleSettings {
    private final boolean aura=CONFIG.client.extra.killAura.enabled;
    private final boolean switchWeapon=CONFIG.client.extra.killAura.switchWeapon;
    private final boolean eat=CONFIG.client.extra.autoEat.enabled;
    private final Config.Client.Extra.AutoEat.Mode mode=CONFIG.client.extra.autoEat.mode;
    private final Set<String> foods=new HashSet<>(CONFIG.client.extra.autoEat.foods);
    private final int hunger=CONFIG.client.extra.autoEat.hungerThreshold;
    private final boolean breakBlocks=CONFIG.client.extra.pathfinder.allowBreak, placeBlocks=CONFIG.client.extra.pathfinder.allowPlace;
    private final boolean strict=CONFIG.client.inventory.ncpStrict;
    ModuleSettings(String food) {
        CONFIG.client.extra.pathfinder.allowBreak=false;CONFIG.client.extra.pathfinder.allowPlace=false;
        CONFIG.client.inventory.ncpStrict=false;
        CONFIG.client.extra.killAura.switchWeapon=false;
        CONFIG.client.extra.autoEat.foods.clear();CONFIG.client.extra.autoEat.foods.add(food.substring(10));
        CONFIG.client.extra.autoEat.mode=Config.Client.Extra.AutoEat.Mode.WHITELIST;
        CONFIG.client.extra.autoEat.hungerThreshold=18;
        CONFIG.client.extra.autoEat.enabled=true;MODULE.get(AutoEat.class).syncEnabledFromConfig();
        combat(false);
    }
    void combat(boolean value){CONFIG.client.extra.killAura.enabled=value;MODULE.get(KillAura.class).syncEnabledFromConfig();}
    void eating(boolean value){CONFIG.client.extra.autoEat.enabled=value;MODULE.get(AutoEat.class).syncEnabledFromConfig();}
    void restore(){
        combat(false);CONFIG.client.extra.killAura.switchWeapon=switchWeapon;combat(aura);
        CONFIG.client.extra.autoEat.enabled=eat;CONFIG.client.extra.autoEat.mode=mode;CONFIG.client.extra.autoEat.hungerThreshold=hunger;
        CONFIG.client.extra.autoEat.foods.clear();CONFIG.client.extra.autoEat.foods.addAll(foods);MODULE.get(AutoEat.class).syncEnabledFromConfig();
        CONFIG.client.extra.pathfinder.allowBreak=breakBlocks;CONFIG.client.extra.pathfinder.allowPlace=placeBlocks;
        CONFIG.client.inventory.ncpStrict=strict;
    }
}
