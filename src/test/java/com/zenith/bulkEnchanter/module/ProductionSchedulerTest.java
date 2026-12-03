package com.zenith.bulkEnchanter.module;
import com.zenith.bulkEnchanter.BulkEnchanterConfig;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProductionSchedulerTest {
    private BulkEnchanterConfig config(){var c=new BulkEnchanterConfig();for(String id:new String[]{"silk","sword","fortune"}){var o=new BulkEnchanterConfig.Output();o.item=id.equals("sword")?"minecraft:diamond_sword":"minecraft:diamond_pickaxe";o.limitedRunCount=id.equals("silk")?12:7;c.outputs.put(id,o);}return c;}
    @Test void retainsTurnAcrossInventoryBatchesAndCapsAt27(){
        var c=config();assertEquals("silk",ProductionScheduler.next(c));
        c.progress.turnStored=24;assertEquals("silk",ProductionScheduler.next(c));assertEquals(3,ProductionScheduler.allowance(c,"silk"));
        assertEquals(3,ProductionScheduler.batchSize(30,2,ProductionScheduler.allowance(c,"silk")));
        c.progress.turnStored=27;assertEquals("sword",ProductionScheduler.next(c));
        c.progress.turnStored=27;assertEquals("fortune",ProductionScheduler.next(c));
        c.progress.turnStored=27;assertEquals("silk",ProductionScheduler.next(c));assertEquals(27,ProductionScheduler.allowance(c,"silk"));
    }
    @Test void limitedTargetsCapTurnsAndFinishedOutputsAreSkipped(){
        var c=config();c.limitedRun=true;assertEquals("silk",ProductionScheduler.next(c));assertEquals(12,ProductionScheduler.allowance(c,"silk"));
        c.progress.stored.put("silk",12);assertEquals("sword",ProductionScheduler.next(c));
        c.progress.stored.put("sword",7);assertEquals("fortune",ProductionScheduler.next(c));
        c.progress.stored.put("fortune",7);assertNull(ProductionScheduler.next(c));
    }
    @Test void exhaustedBaseSkipsEveryMatchingOutput(){
        var c=config();assertEquals("silk",ProductionScheduler.next(c));c.progress.exhaustedItems.add("minecraft:diamond_pickaxe");assertEquals("sword",ProductionScheduler.next(c));
        c.progress.turnStored=27;assertEquals("sword",ProductionScheduler.next(c));
    }
    @Test void legacyRatioDoesNotOverrideGlobalTurns(){
        var c=config();var r=new BulkEnchanterConfig.Ratio();r.first="silk";r.second="fortune";r.firstCount=1;c.ratios.add(r);
        assertEquals("silk",ProductionScheduler.next(c));assertEquals(27,ProductionScheduler.allowance(c,"silk"));
    }
    @Test void reservesOnlyCompleteSets(){assertEquals(3,ProductionScheduler.batchSize(10,2,27));assertEquals(2,ProductionScheduler.batchSize(10,2,2));assertEquals(0,ProductionScheduler.batchSize(2,2,27));}
}
