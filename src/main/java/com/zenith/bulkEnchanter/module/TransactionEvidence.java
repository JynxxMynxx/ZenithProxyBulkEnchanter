package com.zenith.bulkEnchanter.module;

import java.util.*;

/** Compare the items a transaction changed; unrelated mob pickups are not evidence. */
public final class TransactionEvidence {
    private TransactionEvidence() {}
    public static boolean matches(Map<String,Integer> observed, Map<String,Integer> before,
                                  Map<String,Integer> after, boolean completed) {
        if(before.isEmpty()&&after.isEmpty())return false;
        Set<String> changed=new HashSet<>(before.keySet());changed.addAll(after.keySet());
        if(!after.isEmpty())changed.removeIf(k->Objects.equals(before.getOrDefault(k,0),after.getOrDefault(k,0)));
        if(changed.isEmpty())return false;
        var expected=completed?after:before;
        return changed.stream().allMatch(k->observed.getOrDefault(k,0).equals(expected.getOrDefault(k,0)));
    }
}
