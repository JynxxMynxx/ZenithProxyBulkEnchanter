package com.zenith.bulkEnchanter.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.zenith.bulkEnchanter.BulkEnchanterConfig;
import com.zenith.bulkEnchanter.module.BulkEnchanterModule;
import com.zenith.bulkEnchanter.planner.EnchantmentPlanner;
import com.zenith.command.api.*;
import com.zenith.discord.Embed;
import com.zenith.mc.item.ItemRegistry;
import static com.zenith.bulkEnchanter.BulkEnchanterPlugin.PLUGIN_CONFIG;
import static com.zenith.Globals.*;
import static com.zenith.command.brigadier.BlockPosArgument.*;
import static com.zenith.command.brigadier.CustomStringArgumentType.wordWithChars;
import static com.zenith.command.brigadier.ToggleArgumentType.*;
import static com.mojang.brigadier.arguments.StringArgumentType.*;
import static com.mojang.brigadier.arguments.IntegerArgumentType.*;
import static com.zenith.command.api.Command.*;

public final class BulkEnchanterCommand extends Command {
    private static BulkEnchanterModule module(){return MODULE.get(BulkEnchanterModule.class);}
    private static void editable(){if(PLUGIN_CONFIG.enabled)throw new IllegalArgumentException("Stop bulkEnchanter before changing configuration");if(PLUGIN_CONFIG.progress.pending!=null || !PLUGIN_CONFIG.progress.activeOutput.isEmpty())throw new IllegalArgumentException("Resume the existing batch or use resetProgress before editing configuration");}
    private static void save(){saveConfigAsync();}
    private static String item(String value){EnchantmentPlanner.id(value);if(ItemRegistry.REGISTRY.get(value.substring(10))==null)throw new IllegalArgumentException("Unknown item: "+value);return value;}
    public CommandUsage commandUsage(){return CommandUsage.builder().name("bulkEnchanter").category(CommandCategory.MODULE)
        .description("Bulk enchanting, smithing and farm XP production").usageLines("on/off", "limitedRun on/off", "set <setting> <value>","addOutput <id> <minecraft:item> <x> <y> <z>","addEnchant <id> <minecraft:enchantment>","bulkConfigExecution <Discord attachment URL>","status", "resetProgress").build();}
    public LiteralArgumentBuilder<CommandContext> register(){
        var root=command("bulkEnchanter");
        root.then(argument("toggle",toggle()).executes(c->{module().run(getToggle(c,"toggle"),false);save();return OK;}));
        root.then(literal("limitedRun").then(argument("toggle",toggle()).executes(c->{module().run(getToggle(c,"toggle"),true);save();return OK;})));
        root.then(literal("stop").executes(c->{module().run(false,PLUGIN_CONFIG.limitedRun);save();return OK;}));
        root.then(literal("status").executes(c->{c.getSource().getEmbed().title("Bulk Enchanter").description(module().status());return OK;}));
        root.then(literal("resetProgress").executes(c->{if(PLUGIN_CONFIG.enabled)throw new IllegalArgumentException("Stop bulkEnchanter first");if(PLUGIN_CONFIG.progress.pending!=null)throw new IllegalArgumentException("Unresolved transaction: resume and reconcile before clearing progress");PLUGIN_CONFIG.progress=new BulkEnchanterConfig.Progress();save();return OK;}));
        root.then(literal("addOutput").then(argument("id",wordWithChars()).then(argument("item",wordWithChars()).then(argument("pos",blockPos()).executes(c->{editable();String id=getString(c,"id");if(PLUGIN_CONFIG.outputs.containsKey(id))throw new IllegalArgumentException("Output already exists: "+id);var o=new BulkEnchanterConfig.Output();o.item=item(getString(c,"item"));EnchantmentPlanner.validate(o.item,java.util.List.of("minecraft:unbreaking"));o.outputChest=getBlockPos(c,"pos");PLUGIN_CONFIG.outputs.put(id,o);save();return OK;})))));
        root.then(literal("delOutput").then(argument("id",wordWithChars()).executes(c->{editable();String id=getString(c,"id");if(PLUGIN_CONFIG.outputs.remove(id)==null)throw new IllegalArgumentException("Unknown output");PLUGIN_CONFIG.ratios.removeIf(r->r.first.equals(id)||r.second.equals(id));save();return OK;})));
        for(boolean add: new boolean[]{true,false})root.then(literal(add?"addEnchant":"delEnchant").then(argument("id",wordWithChars()).then(argument("enchantment",wordWithChars()).executes(c->{editable();var o=output(getString(c,"id"));String e=EnchantmentPlanner.id(getString(c,"enchantment"));if(!EnchantmentPlanner.ENCHANTMENTS.containsKey(e))throw new IllegalArgumentException("Unsupported enchantment: "+e);if(add){var list=new java.util.ArrayList<>(o.enchantments);list.add(e);EnchantmentPlanner.validate(o.item,list);o.enchantments=list;}else if(!o.enchantments.remove(e))throw new IllegalArgumentException("Enchantment not configured");save();return OK;}))));
        var set=literal("set");
        for(String field:java.util.List.of("killPos","anvilPos","smithingTablePos","anvilChest","upgradeChest","trimKitChest","trimMaterialChest","netheriteChest","foodChest","trashChest","limitedRunOutputChest"))
            set.then(literal(field).then(argument("pos",blockPos()).executes(c->{editable();try{BulkEnchanterConfig.class.getField(field).set(PLUGIN_CONFIG,getBlockPos(c,"pos"));}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}save();return OK;})));
        for(String field:java.util.List.of("foodType","trimType","trimMaterial"))set.then(literal(field).then(argument("item",wordWithChars()).executes(c->{editable();String value=item(getString(c,"item"));if(field.equals("trimType")&&!value.endsWith("_armor_trim_smithing_template"))throw new IllegalArgumentException("trimType must be a full template item ID");try{BulkEnchanterConfig.class.getField(field).set(PLUGIN_CONFIG,value);}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}save();return OK;})));
        set.then(literal("minimumCombatLevel").then(argument("level",integer(0,39)).executes(c->{editable();PLUGIN_CONFIG.minimumCombatLevel=getInteger(c,"level");save();return OK;})));
        set.then(literal("inputChest").then(argument("input",wordWithChars()).then(argument("pos",blockPos()).executes(c->{editable();String key=EnchantmentPlanner.id(getString(c,"input"));if(!EnchantmentPlanner.ENCHANTMENTS.containsKey(key))item(key);PLUGIN_CONFIG.inputChests.put(key,getBlockPos(c,"pos"));save();return OK;}))));
        set.then(literal("trimEnabled").then(argument("value",boolArgument()).executes(c->{editable();PLUGIN_CONFIG.trimEnabled=com.mojang.brigadier.arguments.BoolArgumentType.getBool(c,"value");save();return OK;})));
        set.then(argument("id",wordWithChars())
            .then(literal("limitedRunCount").then(argument("count",integer(0)).executes(c->{editable();output(getString(c,"id")).limitedRunCount=getInteger(c,"count");save();return OK;})))
            .then(literal("outputChest").then(argument("pos",blockPos()).executes(c->{editable();output(getString(c,"id")).outputChest=getBlockPos(c,"pos");save();return OK;}))));
        root.then(set);
        root.then(literal("setRatio").then(argument("outputs",wordWithChars()).then(argument("counts",wordWithChars()).executes(c->{c.getSource().getEmbed().title("Ratio scheduling replaced").description("Production now rotates all outputs with up to 27 items per turn.");return ERROR;}))));
        root.then(literal("delRatio").then(argument("id",wordWithChars()).executes(c->{editable();String id=getString(c,"id");PLUGIN_CONFIG.ratios.removeIf(r->r.first.equals(id)||r.second.equals(id));save();return OK;})));
        root.then(literal("calculateOrder").then(argument("id",wordWithChars()).executes(c->{var o=output(getString(c,"id"));var plan=EnchantmentPlanner.calculate(o.item,o.enchantments);c.getSource().getEmbed().title("Enchantment order").description("Total levels: "+plan.totalLevels()+"\nBooks: "+o.enchantments+"\n"+plan.steps());return OK;})));
        root.then(literal("bulkConfigExecution").then(argument("url",greedyString()).executes(c->{editable();try{
            var commands=BulkConfigImport.commands(BulkConfigImport.download(getString(c,"url")));
            var contexts=new java.util.ArrayList<CommandContext>();
            for(String command:commands){var ctx=CommandContext.create(command,c.getSource().getSource());var parsed=COMMAND.parse(ctx);if(parsed.getReader().canRead()||!parsed.getExceptions().isEmpty()||parsed.getContext().getCommand()==null)throw new IllegalArgumentException("Invalid command: "+command);contexts.add(ctx);}
            for(int i=0;i<contexts.size();i++)try{if(COMMAND.getDispatcher().execute(COMMAND.parse(contexts.get(i)))<0)throw new IllegalArgumentException("Command returned an error");}catch(Exception e){throw new IllegalArgumentException("Command "+(i+1)+" failed: "+commands.get(i)+". Earlier commands remain applied. "+e.getMessage(),e);}
            save();c.getSource().getEmbed().title("Bulk configuration executed").description(commands.size()+" commands applied in document order.");return OK;
        }catch(Exception e){save();c.getSource().getEmbed().title("Bulk configuration failed").description(e.getMessage());return ERROR;}})));
        return root;
    }
    private static com.mojang.brigadier.arguments.BoolArgumentType boolArgument(){return com.mojang.brigadier.arguments.BoolArgumentType.bool();}
    private static BulkEnchanterConfig.Output output(String id){var o=PLUGIN_CONFIG.outputs.get(id);if(o==null)throw new IllegalArgumentException("Unknown output: "+id);return o;}
    public void defaultEmbed(Embed embed){embed.primaryColor().addField("Enabled",toggleStr(PLUGIN_CONFIG.enabled)).addField("Outputs",Integer.toString(PLUGIN_CONFIG.outputs.size()));}
}
