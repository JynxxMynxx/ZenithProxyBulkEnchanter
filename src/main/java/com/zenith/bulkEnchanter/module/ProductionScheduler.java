package com.zenith.bulkEnchanter.module;

import com.zenith.bulkEnchanter.BulkEnchanterConfig;
import java.util.*;

/** Global output rotation: at most one shulker's worth per turn, across batches. */
public final class ProductionScheduler {
    public static final int TURN_LIMIT = 27;
    private ProductionScheduler() {}
    public static int allowance(BulkEnchanterConfig c, String id) {
        var p=c.progress;
        int turnRemaining=TURN_LIMIT-(id.equals(p.turnOutput)?p.turnStored:0);
        int targetRemaining=c.limitedRun?Math.max(0,c.outputs.get(id).limitedRunCount-p.stored.getOrDefault(id,0)):Integer.MAX_VALUE;
        return Math.max(0,Math.min(turnRemaining,targetRemaining));
    }
    private static boolean eligible(BulkEnchanterConfig c,String id) {
        var output=c.outputs.get(id);
        return output!=null&&!c.progress.exhaustedItems.contains(output.item)&&allowance(c,id)>0;
    }
    public static String next(BulkEnchanterConfig c) {
        var p=c.progress;
        if(!p.turnOutput.isEmpty()&&eligible(c,p.turnOutput))return p.turnOutput;
        var ids=new ArrayList<>(c.outputs.keySet());
        for(int n=0;n<ids.size();n++) {
            int index=Math.floorMod(p.outputCursor+n,ids.size());String id=ids.get(index);
            // A fresh turn resets only its own 27-item allowance.
            if(c.progress.exhaustedItems.contains(c.outputs.get(id).item))continue;
            if(c.limitedRun&&p.stored.getOrDefault(id,0)>=c.outputs.get(id).limitedRunCount)continue;
            p.turnOutput=id;p.turnStored=0;p.outputCursor=(index+1)%ids.size();return id;
        }
        p.turnOutput="";p.turnStored=0;return null;
    }
    public static int batchSize(int free,int enchantments,int allowance) {
        return Math.min(allowance,Math.max(0,free)/(enchantments+1));
    }
}
