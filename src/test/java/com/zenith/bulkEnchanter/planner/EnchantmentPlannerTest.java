package com.zenith.bulkEnchanter.planner;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class EnchantmentPlannerTest {
    @Test void singleBookHasVanillaCost(){
        var p=EnchantmentPlanner.calculate("minecraft:diamond_sword",List.of("minecraft:sharpness"));
        assertEquals(5,p.totalLevels());assertEquals(1,p.steps().size());assertEquals(1,p.steps().getFirst().resultPenalty());
    }
    @Test void combinesDifferentBooksAndKeepsDependencies(){
        var books=List.of("minecraft:sharpness","minecraft:looting","minecraft:unbreaking","minecraft:mending","minecraft:sweeping_edge","minecraft:fire_aspect","minecraft:knockback");
        var p=EnchantmentPlanner.calculate("minecraft:diamond_sword",books);
        var available=new HashSet<Integer>();for(int i=0;i<=books.size();i++)available.add(1<<i);
        int sum=0;boolean combinedBooks=false;
        for(var s:p.steps()){
            assertTrue(available.remove(s.left()));assertTrue(available.remove(s.right()));
            assertEquals(0,s.right()&1);assertTrue(s.levelCost()<40);
            assertEquals(2*Math.max(s.leftPenalty(),s.rightPenalty())+1,s.resultPenalty());
            available.add(s.result());sum+=s.levelCost();combinedBooks|=(s.left()&1)==0;
        }
        assertEquals(Set.of((1<<(books.size()+1))-1),available);assertEquals(sum,p.totalLevels());assertTrue(combinedBooks);
    }
    @Test void rejectsIncompatibleAndWrongItems(){
        assertThrows(IllegalArgumentException.class,()->EnchantmentPlanner.calculate("minecraft:diamond_pickaxe",List.of("minecraft:fortune","minecraft:silk_touch")));
        assertThrows(IllegalArgumentException.class,()->EnchantmentPlanner.calculate("minecraft:diamond_boots",List.of("minecraft:sharpness")));
        assertThrows(IllegalArgumentException.class,()->EnchantmentPlanner.calculate("minecraft:mace",List.of("minecraft:density","minecraft:smite")));
    }
    @Test void usesNamespacedVersionSpecificIds(){
        assertThrows(IllegalArgumentException.class,()->EnchantmentPlanner.id("unbreaking"));
        assertFalse(EnchantmentPlanner.ENCHANTMENTS.containsKey("minecraft:lunge"));
        assertEquals(3,EnchantmentPlanner.ENCHANTMENTS.get("minecraft:wind_burst").level());
        assertEquals(1,EnchantmentPlanner.ENCHANTMENTS.get("minecraft:fire_protection").weight());
    }
}
