package com.zenith.bulkEnchanter.module;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class TransactionEvidenceTest {
    @Test void toleratesUnrelatedMobPickupsButRequiresBothConsumedAndProducedItems(){
        var before=Map.of("input",1,"book",1);var after=Map.of("result",1);
        assertTrue(TransactionEvidence.matches(Map.of("result",1,"rotten_flesh",4),before,after,true));
        assertFalse(TransactionEvidence.matches(Map.of("result",1,"input",1),before,after,true));
        assertFalse(TransactionEvidence.matches(Map.of("result",2),before,after,true));
        assertTrue(TransactionEvidence.matches(Map.of("input",1,"book",1,"bone",5),before,after,false));
    }
    @Test void interruptedLoadRequiresAllOriginalInventoryToReturn(){
        assertTrue(TransactionEvidence.matches(Map.of("sword",1,"book",2,"bone",1),Map.of("sword",1,"book",2),Map.of(),false));
        assertFalse(TransactionEvidence.matches(Map.of("sword",1,"book",1),Map.of("sword",1,"book",2),Map.of(),false));
    }
}
