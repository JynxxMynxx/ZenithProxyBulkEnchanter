package com.zenith.bulkEnchanter.command;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BulkConfigImportTest {
    @Test void readsConfigurationInOrderAndIgnoresProse(){var commands=BulkConfigImport.commands("Setup\n.bulkEnchanter set foodType minecraft:golden_carrot\n\n.bulkEnchanter addEnchant sword minecraft:mending\n");assertEquals(2,commands.size());assertTrue(commands.getFirst().contains("foodType"));}
    @Test void rejectsNestedImportsAndUnrelatedOrRuntimeCommands(){for(String command:new String[]{".bulkEnchanter bulkConfigExecution https://cdn.discordapp.com/a",".killAura on",".bulkEnchanter on"})assertThrows(IllegalArgumentException.class,()->BulkConfigImport.commands(command));}
    @Test void checksExactHttpsAttachmentHost(){assertDoesNotThrow(()->BulkConfigImport.attachment("https://cdn.discordapp.com/attachments/a.txt?signature=test"));for(String uri:new String[]{"http://cdn.discordapp.com/a","https://cdn.discordapp.com.evil.test/a","https://example.com/a"})assertThrows(IllegalArgumentException.class,()->BulkConfigImport.attachment(uri));}
}
