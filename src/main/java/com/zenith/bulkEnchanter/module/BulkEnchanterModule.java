package com.zenith.bulkEnchanter.module;

import com.github.rfresh2.EventConsumer;
import com.zenith.event.client.*;
import com.zenith.module.api.Module;
import com.zenith.bulkEnchanter.BulkEnchanterConfig;
import com.zenith.bulkEnchanter.planner.*;
import com.zenith.feature.inventory.actions.*;
import com.zenith.feature.pathfinder.PathingRequestFuture;
import com.zenith.feature.pathfinder.process.InteractWithProcess;
import com.zenith.feature.player.World;
import com.zenith.mc.block.BlockPos;
import com.zenith.mc.item.ItemRegistry;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.*;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import java.util.*;
import java.util.function.*;
import static com.github.rfresh2.EventConsumer.of;
import static com.zenith.Globals.*;
import static com.zenith.bulkEnchanter.BulkEnchanterPlugin.PLUGIN_CONFIG;

/** One confirmed transaction at a time; durable progress advances only after acknowledgment. */
public final class BulkEnchanterModule extends Module {
    private InventoryOperation operation;
    private Runnable afterOperation;
    private ModuleSettings settings;
    private PathingRequestFuture path;
    private BlockPos target;
    private long pathStarted, stableAt;
    private int retries;
    private EnchantmentOrder plan;
    private String refill="";
    private BlockPos refillChest;
    private int refillTarget;
    private boolean cleanup;
    private String stationStage="OPEN";
    private ItemStack leftBefore, rightBefore, resultBefore;
    private int leftSlot, rightSlot;
    private InteractWithProcess.PlaceBlock placement;
    private long placementStarted;
    private boolean recover=true;
    private String stationInventoryBefore="";
    private Map<String,Integer> stationBefore=Map.of();
    private long resultStarted;
    private volatile int costContainer=-1, observedCost=-1;
    @Override public com.zenith.network.codec.PacketHandlerCodec registerClientPacketHandlerCodec(){
        return com.zenith.network.codec.PacketHandlerCodec.clientBuilder().setId("bulk-enchanter-anvil-cost").setPriority(-10)
            .state(org.geysermc.mcprotocollib.protocol.data.ProtocolState.GAME,
                com.zenith.network.codec.PacketHandlerStateCodec.clientBuilder()
                    .inbound(org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetDataPacket.class,
                        (packet,session)->{if(packet.getRawProperty()==0){costContainer=packet.getContainerId();observedCost=packet.getValue();}return packet;})
                    .build()).build();
    }
    private BulkEnchanterConfig.Progress progress(){return PLUGIN_CONFIG.progress;}
    public boolean enabledSetting(){return PLUGIN_CONFIG.enabled;}
    public List<EventConsumer<?>> registerEvents(){return List.of(of(ClientBotTick.class,e->tick()),of(ClientBotTick.Starting.class,e->resetRuntime()),of(ClientBotTick.Stopped.class,e->resetRuntime()),of(ClientDisconnectEvent.class,e->resetRuntime()));}
    public void run(boolean on,boolean limited){
        if(on){
            try { validate(limited); } catch(RuntimeException e) { if(limited)report("START FAILED",e.toString()); throw e; }
            if(!progress().runId.isEmpty()&&PLUGIN_CONFIG.limitedRun!=limited){
                if(limited)report("START FAILED","Resume using the same mode, or resetProgress first");
                throw new IllegalArgumentException("Resume using the same mode, or resetProgress first");
            }
            PLUGIN_CONFIG.limitedRun=limited;progress().pausedReason="";
            if(progress().runId.isEmpty()){progress().runId=UUID.randomUUID().toString();progress().startedAt=System.currentTimeMillis();progress().phase="PREPARE";}
        }
        PLUGIN_CONFIG.enabled=on;syncEnabledFromConfig();saveConfigAsync();
    }
    public void onEnable(){recover=true;}
    public void onDisable(){resetRuntime();}
    private void resetRuntime(){if(operation!=null)operation.cancel();operation=null;afterOperation=null;BARITONE.stop();path=null;target=null;placement=null;plan=null;refill="";cleanup=false;stationStage="OPEN";recover=true;if(settings!=null){settings.restore();settings=null;}saveConfigAsync();}
    public String status(){var p=progress();return "Phase: "+p.phase+"\nOutput: "+p.activeOutput+"\nBatch: "+p.batchSize+"; completed: "+p.completed+"; step: "+p.step+"\nStored: "+p.stored+"\nPause: "+p.pausedReason+(p.pending==null?"":"\nPending: "+p.pending.kind);}
    private void validate(boolean limited){
        var c=PLUGIN_CONFIG;
        if(limited)require(c.limitedRunOutputChest,"limitedRunOutputChest");
        if(c.outputs.isEmpty())throw new IllegalArgumentException("Configure at least one output");
        require(c.killPos,"killPos");require(c.anvilPos,"anvilPos");require(c.anvilChest,"anvilChest");require(c.foodChest,"foodChest");require(c.trashChest,"trashChest");Items.id(c.foodType);
        for(var o:c.outputs.values()){
            EnchantmentPlanner.calculate(o.item,o.enchantments);require(o.outputChest,"outputChest");require(c.inputChests.get(o.item),o.item+" inputChest");
            for(String e:o.enchantments)require(c.inputChests.get(e),e+" inputChest");
            if(!o.item.equals("minecraft:mace")){require(c.smithingTablePos,"smithingTablePos");require(c.upgradeChest,"upgradeChest");require(c.netheriteChest,"netheriteChest");}
            if(c.shouldTrim(o)){require(c.smithingTablePos,"smithingTablePos");require(c.trimKitChest,"trimKitChest");require(c.trimMaterialChest,"trimMaterialChest");Items.id(c.trimType);Items.id(c.trimMaterial);}
        }
    }
    private static void require(Object value,String name){if(value==null)throw new IllegalArgumentException("Configure "+name);}
    private void phase(String value){info("Bulk Enchanter phase {} -> {} ({})",progress().phase,value,progress().activeOutput);progress().phase=value;saveConfigAsync();resetNavigation();stationStage="OPEN";}
    private void pause(String reason){progress().pausedReason=reason;error("Bulk Enchanter paused: {}",reason);if(PLUGIN_CONFIG.limitedRun)report("FAILED",reason);PLUGIN_CONFIG.enabled=false;syncEnabledFromConfig();saveConfigAsync();}
    private void report(String outcome,String reason){
        try {
            var p=progress();var c=PLUGIN_CONFIG;
            String details="Outcome: "+outcome+"\nReason: "+reason+"\nRun: "+p.runId+
                "\nElapsed seconds: "+(p.startedAt==0?"unknown":(System.currentTimeMillis()-p.startedAt)/1000)+
                "\n"+status()+"\nBatch upgraded/trimmed: "+p.upgraded+"/"+p.trimmed+
                "\nExhausted bases: "+p.exhaustedItems+"\nDestination: "+c.limitedRunOutputChest+
                "\nTrim: "+c.trimEnabled+" / "+c.trimType+" / "+c.trimMaterial+
                "\nNavigation target: "+target+"\nStation: "+stationStage+"\nRestocking: "+refill;
            StringBuilder targets=new StringBuilder();
            c.outputs.forEach((id,o)->targets.append(id).append(": ").append(p.stored.getOrDefault(id,0)).append('/').append(o.limitedRunCount).append('\n'));
            details+="\nStored / target:\n"+targets;
            if(details.length()>3900)details=details.substring(0,3900)+"\n[truncated]";
            discordNotification(com.zenith.discord.Embed.builder().title("Limited run debug report").description(details));
        } catch(RuntimeException e) { error("Could not queue limited-run Discord report: {}",e.toString()); }
    }
    private void tick(){
        if(!PLUGIN_CONFIG.enabled||!com.zenith.Proxy.getInstance().isConnected())return;
        try{
            if(settings==null)settings=new ModuleSettings(PLUGIN_CONFIG.foodType);
            if(operation!=null){if(!operation.tick())return;operation=null;var done=afterOperation;afterOperation=null;if(done!=null)done.run();return;}
            if(INVENTORY.hasActiveRequest()||INPUTS.hasActiveRequest())return;
            if(recover){if(!recover())return;recover=false;}
            if(!cursorEmpty()){recoverCursor();return;}
            if(stationStage.equals("CLOSE")){if(!close())return;stationStage="OPEN";resetNavigation();return;}
            if(!refill.isEmpty()){restock();return;}
            if(cleanup){trash();return;}
            // Transactions finish before supplies/combat can take control.
            if(stationStage.equals("OPEN") && !progress().phase.equals("PREPARE") && !progress().phase.equals("DONE") && supplies())return;
            switch(progress().phase){
                case "IDLE","PREPARE" -> prepare();
                case "SELECT" -> select();
                case "COLLECT" -> collect();
                case "UPGRADE" -> smith(false);
                case "TRIM" -> smith(true);
                case "ENCHANT" -> enchant();
                case "STORE" -> store();
                case "CLEANUP" -> {cleanup=true;}
                case "FARM" -> farm();
                case "DONE" -> {
                    boolean met=PLUGIN_CONFIG.outputs.entrySet().stream().allMatch(e->progress().stored.getOrDefault(e.getKey(),0)>=e.getValue().limitedRunCount);
                    if(PLUGIN_CONFIG.limitedRun)report(met?"COMPLETED":"INCOMPLETE",met?"All limited-run targets reached":"Base inputs exhausted before all targets were reached");
                    PLUGIN_CONFIG.enabled=false;syncEnabledFromConfig();saveConfigAsync();
                }
                default -> throw new IllegalStateException("Unknown saved phase: "+progress().phase);
            }
        }catch(RuntimeException e){pause(e.getMessage()==null?e.toString():e.getMessage());}
    }
    private boolean cursorEmpty(){return Items.empty(CACHE.getPlayerCache().getInventoryCache().getMouseStack());}
    private void submit(List<InventoryAction> actions,BooleanSupplier confirmed,Runnable after){operation=new InventoryOperation(this,actions,confirmed);afterOperation=after;}
    private boolean close(){
        var c=Items.open();if(c.getContainerId()==0)return cursorEmpty();
        int id=c.getContainerId();submit(List.of(new CloseContainer(id)),()->Items.open().getContainerId()==0&&cursorEmpty(),null);return false;
    }
    private void resetNavigation(){if(path!=null)BARITONE.stop();path=null;target=null;pathStarted=stableAt=0;retries=0;}
    private boolean open(BlockPos pos,ContainerType type){
        settings.combat(false);settings.eating(false);
        if(target==null||!target.equals(pos)){if(!close())return false;resetNavigation();target=pos;pathStarted=System.currentTimeMillis();}
        var c=Items.open();
        boolean correctType=c.getType()==type || type==ContainerType.GENERIC_9X3&&storageType(c.getType());
        if(c.getContainerId()!=0 && correctType && c.getSize()>=36+(type==ContainerType.SMITHING?4:type==ContainerType.ANVIL?3:1)){
            BARITONE.stop();if(stableAt==0)stableAt=System.currentTimeMillis();return System.currentTimeMillis()-stableAt>=500;
        }
        if(c.getContainerId()!=0){
            if(!correctType)throw new IllegalStateException("Unexpected container while opening "+pos+": "+c.getType());
            if(System.currentTimeMillis()-pathStarted>120_000)throw new IllegalStateException("Container contents timed out: "+pos);
            return false;
        }
        if(System.currentTimeMillis()-pathStarted>120_000)throw new IllegalStateException("Navigation/open timed out: "+pos);
        if(path==null)path=BARITONE.rightClickBlock(pos.x(),pos.y(),pos.z());
        if(path.isCompleted()&&!path.getNow()){if(++retries>3)throw new IllegalStateException("Could not reach/interact with "+pos);path=null;}
        return false;
    }
    private static boolean storageType(ContainerType type){return Set.of(ContainerType.GENERIC_9X1,ContainerType.GENERIC_9X2,ContainerType.GENERIC_9X3,ContainerType.GENERIC_9X4,ContainerType.GENERIC_9X5,ContainerType.GENERIC_9X6,ContainerType.SHULKER_BOX).contains(type);}
    private boolean chest(BlockPos pos){
        var c=Items.open();
        if(target!=null&&target.equals(pos)&&c.getContainerId()!=0&&c.getSize()>36){
            if(c.getType()!=ContainerType.GENERIC_9X3&&c.getType()!=ContainerType.GENERIC_9X6&&c.getType()!=ContainerType.SHULKER_BOX) {
                // Barrels use GENERIC_9X3 in vanilla; only storage screens are accepted below.
                if(c.getType()!=ContainerType.GENERIC_9X1&&c.getType()!=ContainerType.GENERIC_9X2&&c.getType()!=ContainerType.GENERIC_9X4&&c.getType()!=ContainerType.GENERIC_9X5)throw new IllegalStateException("Expected storage container");
            }
            BARITONE.stop();if(stableAt==0)stableAt=System.currentTimeMillis();return System.currentTimeMillis()-stableAt>=500;
        }
        return open(pos,ContainerType.GENERIC_9X3);
    }
    private void recoverCursor(){
        var cursor=CACHE.getPlayerCache().getInventoryCache().getMouseStack();int slot=Items.find(Items::empty);
        if(slot<0)throw new IllegalStateException("Cursor recovery needs a free inventory slot; progress retained");
        int id=Items.open().getContainerId();String signature=Items.signature(cursor);
        submit(List.of(new ClickItem(id,slot,ClickItemAction.LEFT_CLICK)),()->cursorEmpty()&&Items.count(s->Items.signature(s).equals(signature))>0,null);
    }
    private boolean recover(){
        if(!cursorEmpty()){recoverCursor();return false;}
        if(!close())return false;
        if(progress().pending!=null){
            var pending=progress().pending;var now=Items.snapshot();
            if(!pending.after.isEmpty()&&TransactionEvidence.matches(now,pending.before,pending.after,true)){creditPending();return false;}
            if(TransactionEvidence.matches(now,pending.before,pending.after,false)){progress().pending=null;saveConfig();}
            else throw new IllegalStateException("Interrupted "+pending.kind+" has ambiguous inventory evidence. Preserve inventory and inspect status before resuming");
        }
        reserveSword();
        if(progress().phase.equals("COLLECT")){
            var o=output();progress().collected.put(o.item,Items.count(Items.base(o.item)));
            for(String e:o.enchantments)progress().collected.put(e,Items.count(Items.book(e)));
        }
        return true;
    }
    private void reserveSword(){
        String signature=progress().combatSword;
        if(!signature.isEmpty()&&Items.find(s->Items.sword(s)&&Items.signature(s).equals(signature))>=0)return;
        int slot=Items.find(Items::sword);if(slot<0)throw new IllegalStateException("A netherite sword with Mending must be in inventory");
        progress().combatSword=Items.signature(Items.open().getItemStack(slot));saveConfigAsync();
    }
    private boolean reserved(ItemStack s){return Items.sword(s)&&Items.signature(s).equals(progress().combatSword);}
    private int reservedSlot(){return Items.find(this::reserved);}
    private boolean supplies(){
        var c=PLUGIN_CONFIG;
        var names=new ArrayList<String>();var chests=new ArrayList<BlockPos>();
        names.add(c.foodType);chests.add(c.foodChest);names.add("minecraft:anvil");chests.add(c.anvilChest);
        if(c.outputs.values().stream().anyMatch(o->!o.item.equals("minecraft:mace"))){names.add("minecraft:netherite_upgrade_smithing_template");chests.add(c.upgradeChest);names.add("minecraft:netherite_ingot");chests.add(c.netheriteChest);}
        if(c.outputs.values().stream().anyMatch(c::shouldTrim)){names.add(c.trimType);chests.add(c.trimKitChest);names.add(c.trimMaterial);chests.add(c.trimMaterialChest);}
        for(int i=0;i<names.size();i++)if(Items.count(Items.item(names.get(i)))<8){
            if(!close())return true;
            if(Items.free()==0&&Items.find(s->!protectedItem(s))>=0){cleanup=true;return true;}
            refill=names.get(i);refillChest=chests.get(i);refillTarget=ItemRegistry.REGISTRY.get(Items.id(refill)).stackSize();resetNavigation();return true;
        }
        return false;
    }
    private void restock(){
        int count=Items.count(Items.item(refill));
        if(count>=refillTarget){if(!close())return;refill="";resetNavigation();return;}
        if(!chest(refillChest))return;
        transfer(Items.item(refill),refillTarget-count,true,()->{},true);
    }
    private void prepare(){reserveSword();if(supplies())return;cleanup=true;phase("CLEANUP");}
    private boolean protectedItem(ItemStack s){
        if(Items.empty(s)||reserved(s))return true;String name=Items.name(s);var c=PLUGIN_CONFIG;
        if(Arrays.asList(c.foodType,"minecraft:anvil","minecraft:chipped_anvil","minecraft:damaged_anvil","minecraft:netherite_upgrade_smithing_template","minecraft:netherite_ingot",c.trimType,c.trimMaterial).contains(name))return true;
        if(c.outputs.values().stream().anyMatch(o->(o.item.equals(name)||EnchantmentPlanner.resultItem(o.item).equals(name))&&o.enchantments.containsAll(Items.enchants(s).keySet())))return true;
        return name.equals("minecraft:enchanted_book")&&!Items.enchants(s).isEmpty()&&c.outputs.values().stream().anyMatch(o->o.enchantments.containsAll(Items.enchants(s).keySet()));
    }
    private void trash(){
        if(Items.find(s->!protectedItem(s))<0){
            if(!close())return;cleanup=false;resetNavigation();
            if(progress().phase.equals("CLEANUP"))phase("SELECT");return;
        }
        if(!chest(PLUGIN_CONFIG.trashChest))return;
        if(Items.find(s->!protectedItem(s))>=0){transfer(s->!protectedItem(s),Integer.MAX_VALUE,false,()->{},false);return;}
        if(!close())return;cleanup=false;resetNavigation();
        if(progress().phase.equals("CLEANUP"))phase("SELECT");
    }
    private void select(){
        // Always clear pickups before sizing or collecting the next input batch.
        // Do not set cleanup unconditionally: its completed handoff returns here.
        if(Items.find(s->!protectedItem(s))>=0){cleanup=true;return;}
        if(!close())return;String id=ProductionScheduler.next(PLUGIN_CONFIG);
        if(id==null){progress().activeOutput="";phase(PLUGIN_CONFIG.limitedRun?"DONE":"FARM");return;}
        var p=progress();p.activeOutput=id;p.batchSize=ProductionScheduler.batchSize(Items.free(),output().enchantments.size(),ProductionScheduler.allowance(PLUGIN_CONFIG,id));
        if(p.batchSize<1)throw new IllegalStateException("Insufficient inventory capacity for one full production set");
        p.upgraded=p.trimmed=p.completed=p.step=0;p.collected.clear();plan=EnchantmentPlanner.calculate(output().item,output().enchantments);phase("COLLECT");
    }
    private BulkEnchanterConfig.Output output(){var o=PLUGIN_CONFIG.outputs.get(progress().activeOutput);if(o==null)throw new IllegalStateException("Active output was removed");return o;}
    private void collect(){
        var o=output();var inputs=new ArrayList<String>();inputs.add(o.item);inputs.addAll(o.enchantments);
        for(String key:inputs){
            Predicate<ItemStack> filter=key.equals(o.item)?Items.base(key):Items.book(key);
            int have=Items.count(filter);progress().collected.put(key,have);if(have>=progress().batchSize)continue;
            if(!chest(PLUGIN_CONFIG.inputChests.get(key)))return;
            int available=storageCount(filter);
            if(available==0){
                if(key.equals(o.item)&&have==0){progress().exhaustedItems.add(o.item);progress().activeOutput="";phase("SELECT");return;}
                if(have==0)throw new IllegalStateException("Required input exhausted: "+key);
                // Preserve excess acquired inputs for the next batch; use a smaller complete batch.
                progress().batchSize=have;saveConfigAsync();continue;
            }
            int quantity=Math.min(progress().batchSize-have,available);
            // Confirm one source stack before planning against the changed chest layout.
            var container=Items.open();for(int slot=0;slot<container.getSize()-36;slot++)if(filter.test(container.getItemStack(slot))){quantity=Math.min(quantity,container.getItemStack(slot).getAmount());break;}
            final int collectedQuantity=quantity;
            transfer(filter,quantity,true,()->{progress().collected.merge(key,collectedQuantity,Integer::sum);saveConfigAsync();},true);return;
        }
        // A short book source can reduce a batch after earlier withdrawals. Return
        // the excess before smithing so unfinished sets cannot leak into later batches.
        for(String key:inputs){
            Predicate<ItemStack> filter=key.equals(o.item)?Items.base(key):Items.book(key);
            int excess=Items.count(filter)-progress().batchSize;
            if(excess>0){if(!chest(PLUGIN_CONFIG.inputChests.get(key)))return;int before=Items.count(filter);transfer(filter,excess,false,()->{progress().collected.put(key,Items.count(filter));saveConfigAsync();},true);return;}
        }
        if(!close())return;phase(o.item.equals("minecraft:mace")?"ENCHANT":"UPGRADE");
    }
    private int storageCount(Predicate<ItemStack> filter){var c=Items.open();int n=0;for(int i=0;i<c.getSize()-36;i++)if(filter.test(c.getItemStack(i)))n+=c.getItemStack(i).getAmount();return n;}
    private void transfer(Predicate<ItemStack> filter,int maximum,boolean withdrawal,Runnable after,boolean exact){
        var c=Items.open();int top=c.getSize()-36;int source=-1;
        for(int i=withdrawal?0:top;i<(withdrawal?top:c.getSize());i++)if(filter.test(c.getItemStack(i))){source=i;break;}
        if(source<0)throw new IllegalStateException("No matching items in "+(withdrawal?"input chest":"inventory"));
        var stack=c.getItemStack(source);int amount=Math.min(maximum,stack.getAmount());int destination=-1;
        int limit=ItemRegistry.REGISTRY.get(stack.getId()).stackSize();
        for(int i=withdrawal?top:0;i<(withdrawal?c.getSize():top);i++){
            var stored=c.getItemStack(i);
            if(!Items.empty(stored)&&stored.getId()==stack.getId()&&Objects.equals(stored.getDataComponents(),stack.getDataComponents())&&stored.getAmount()<limit){destination=i;amount=Math.min(amount,limit-stored.getAmount());break;}
        }
        if(destination<0)for(int i=withdrawal?top:0;i<(withdrawal?c.getSize():top);i++)if(Items.empty(c.getItemStack(i))){destination=i;break;}
        if(destination<0){
            if(exact){
                if(withdrawal&&Items.find(s->!protectedItem(s))>=0){if(!close())return;cleanup=true;resetNavigation();return;}
                throw new IllegalStateException("No capacity for exact input transfer");
            }
            int before=Items.count(filter);int storage=storageCount(filter);int id=c.getContainerId();
            submit(List.of(new ShiftClick(id,source,ShiftClickItemAction.LEFT_CLICK)),()->cursorEmpty()&&(withdrawal?Items.count(filter)>before&&storageCount(filter)<storage:Items.count(filter)<before&&storageCount(filter)>storage),after);return;
        }
        final int moved=amount,before=Items.count(filter),storage=storageCount(filter),id=c.getContainerId();
        var actions=new ArrayList<InventoryAction>();actions.add(new ClickItem(id,source,ClickItemAction.LEFT_CLICK));
        if(amount==stack.getAmount()&&Items.empty(c.getItemStack(destination)))actions.add(new ClickItem(id,destination,ClickItemAction.LEFT_CLICK));
        else{for(int n=0;n<amount;n++)actions.add(new ClickItem(id,destination,ClickItemAction.RIGHT_CLICK));actions.add(new ClickItem(id,source,ClickItemAction.LEFT_CLICK));}
        submit(actions,()->cursorEmpty()&&Items.count(filter)==before+(withdrawal?moved:-moved)&&storageCount(filter)==storage+(withdrawal?-moved:moved),after);
    }
    private void smith(boolean trim){
        var p=progress();var o=output();
        if(trim&&!PLUGIN_CONFIG.shouldTrim(o)){phase("ENCHANT");return;}
        if((trim?p.trimmed:p.upgraded)>=p.batchSize){if(!close())return;phase(trim?"ENCHANT":"TRIM");return;}
        String material=trim?PLUGIN_CONFIG.trimMaterial:"minecraft:netherite_ingot";
        String template=trim?PLUGIN_CONFIG.trimType:"minecraft:netherite_upgrade_smithing_template";
        Predicate<ItemStack> gear=trim?s->Items.name(s).equals(EnchantmentPlanner.resultItem(o.item))&&Items.enchants(s).isEmpty()&&s.getDataComponentsOrEmpty().get(DataComponentTypes.TRIM)==null:Items.base(o.item);
        station(true,gear,Items.item(material),template,0,trim?"TRIM":"UPGRADE");
    }
    private void enchant(){
        var p=progress();var o=output();if(plan==null)plan=EnchantmentPlanner.calculate(o.item,o.enchantments);
        if(p.completed>=p.batchSize){if(!close())return;phase("STORE");return;}
        if(p.step>=plan.steps().size()){p.completed++;p.step=0;saveConfigAsync();return;}
        var step=plan.steps().get(p.step);
        if(stationStage.equals("OPEN")&&CACHE.getPlayerCache().getThePlayer().getLevel()<Math.max(step.levelCost(),PLUGIN_CONFIG.minimumCombatLevel)){farm();return;}
        settings.combat(false);
        if(stationStage.equals("OPEN")&&!anvil())return;
        station(false,Items.node(o,step.left(),step.leftPenalty()),Items.node(o,step.right(),step.rightPenalty()),null,step.levelCost(),"ANVIL");
    }
    private boolean anvil(){
        var pos=PLUGIN_CONFIG.anvilPos;String block=World.getBlock(pos).name();
        if(block.contains("anvil")){placement=null;return true;}
        if(!block.equals("air")&&!block.equals("minecraft:air"))throw new IllegalStateException("anvilPos is obstructed: "+block);
        if(!close())return false;
        if(placement==null){
            if(!walk(pos))return false;
            placement=new InteractWithProcess.PlaceBlock(pos.x(),pos.y(),pos.z(),ItemRegistry.ANVIL);placementStarted=System.currentTimeMillis();
        }
        placement.pathingCommand();
        if(System.currentTimeMillis()-placementStarted>15_000)throw new IllegalStateException("Anvil replacement was not confirmed");
        return false;
    }
    private void station(boolean smith,Predicate<ItemStack> left,Predicate<ItemStack> right,String template,int cost,String kind){
        BlockPos pos=smith?PLUGIN_CONFIG.smithingTablePos:PLUGIN_CONFIG.anvilPos;ContainerType type=smith?ContainerType.SMITHING:ContainerType.ANVIL;
        if(!open(pos,type))return;
        var c=Items.open();int id=c.getContainerId();int resultSlot=smith?3:2;
        if(stationStage.equals("OPEN")){
            if(!Items.empty(c.getItemStack(0))||!Items.empty(c.getItemStack(1))||(smith&&!Items.empty(c.getItemStack(2))))throw new IllegalStateException("Station inputs unexpectedly occupied; refusing to overwrite");
            leftSlot=-1;int combat=reservedSlot();
            for(int slot=Items.first(c);slot<c.getSize();slot++)if(slot!=combat&&left.test(c.getItemStack(slot))){leftSlot=slot;break;}
            rightSlot=Items.find(right);if(leftSlot<0||rightSlot<0||leftSlot==rightSlot)throw new IllegalStateException("Expected station inputs missing for "+kind);
            leftBefore=c.getItemStack(leftSlot);rightBefore=c.getItemStack(rightSlot);
            if(!smith){observedCost=-1;costContainer=-1;}
            stationBefore=Items.snapshot();stationInventoryBefore=stationBefore.toString();
            var loading=new BulkEnchanterConfig.Pending();loading.kind="LOAD";loading.beforeInventory=stationInventoryBefore;loading.before=new TreeMap<>(stationBefore);progress().pending=loading;saveConfig();
            var actions=new ArrayList<InventoryAction>();
            if(smith){int slot=Items.find(Items.item(template));if(slot<0)throw new IllegalStateException("Missing template");moveOne(actions,id,slot,0);}
            moveOne(actions,id,leftSlot,smith?1:0);moveOne(actions,id,rightSlot,smith?2:1);
            submit(actions,()->cursorEmpty()&&!Items.empty(Items.open().getItemStack(resultSlot)),()->{stationStage="TAKE";resultStarted=System.currentTimeMillis();});return;
        }
        if(!stationStage.equals("TAKE"))return;
        var result=c.getItemStack(resultSlot);if(Items.empty(result))throw new IllegalStateException("Station result missing");
        if(!smith){
            if(costContainer!=id||observedCost<0){if(System.currentTimeMillis()-resultStarted>15_000)throw new IllegalStateException("Anvil cost update timed out");return;}
            if(observedCost!=cost)throw new IllegalStateException("Server anvil cost "+observedCost+" differs from planned "+cost);
            if(CACHE.getPlayerCache().getThePlayer().getLevel()<cost)throw new IllegalStateException("Insufficient levels for server-confirmed anvil cost");
        }
        validateResult(kind,result);
        int destination=Items.find(Items::empty);
        boolean displaced=destination<0;
        if(displaced){
            if(smith)throw new IllegalStateException("Inventory filled during smithing; clear a slot and resume");
            destination=Items.find(s->!protectedItem(s));if(destination<0)throw new IllegalStateException("Inventory contains only protected items; clear a slot and resume");
        }
        final int dest=destination;resultBefore=result;String signature=Items.signature(result);
        var pending=new BulkEnchanterConfig.Pending();pending.kind=kind;pending.output=progress().activeOutput;pending.quantity=1;pending.step=progress().step;pending.result=signature;
        var before=Items.snapshot();pending.beforeInventory=stationInventoryBefore;pending.before=new TreeMap<>(stationBefore);
        var actions=new ArrayList<InventoryAction>();actions.add(new ClickItem(id,resultSlot,ClickItemAction.LEFT_CLICK));actions.add(new ClickItem(id,dest,ClickItemAction.LEFT_CLICK));
        if(displaced){
            // Park only the unwanted pickup in the input vacated by collecting the result.
            var junk=c.getItemStack(dest);before.compute(Items.signature(junk),(k,v)->v==null||v<=junk.getAmount()?null:v-junk.getAmount());
            actions.add(new ClickItem(id,0,ClickItemAction.LEFT_CLICK));
        }
        before.merge(signature,1,Integer::sum);pending.after=new TreeMap<>(before);pending.expectedInventory=before.toString();pending.submitted=true;progress().pending=pending;saveConfig();
        submit(actions,()->cursorEmpty()&&Items.signature(Items.open().getItemStack(dest)).equals(signature)&&Items.empty(Items.open().getItemStack(resultSlot)),()->{
            creditPending();stationStage="CLOSE";
        });
    }
    private void moveOne(List<InventoryAction> actions,int id,int source,int destination){
        var s=Items.open().getItemStack(source);actions.add(new ClickItem(id,source,ClickItemAction.LEFT_CLICK));
        if(s.getAmount()==1)actions.add(new ClickItem(id,destination,ClickItemAction.LEFT_CLICK));
        else{actions.add(new ClickItem(id,destination,ClickItemAction.RIGHT_CLICK));actions.add(new ClickItem(id,source,ClickItemAction.LEFT_CLICK));}
    }
    private void validateResult(String kind,ItemStack result){
        var o=output();
        if(kind.equals("ANVIL")){var step=plan.steps().get(progress().step);if(!Items.node(o,step.result(),step.resultPenalty()).test(result))throw new IllegalStateException("Anvil result differs from calculated plan");}
        else if(!Items.name(result).equals(EnchantmentPlanner.resultItem(o.item))||!Items.enchants(result).equals(Items.enchants(leftBefore)))throw new IllegalStateException("Unexpected smithing result");
        else if(kind.equals("TRIM")&&result.getDataComponentsOrEmpty().get(DataComponentTypes.TRIM)==null)throw new IllegalStateException("Trim was not applied");
    }
    private void creditPending(){
        var p=progress();var pending=p.pending;if(pending==null)return;
        switch(pending.kind){case "ANVIL"->p.step++;case "UPGRADE"->p.upgraded++;case "TRIM"->p.trimmed++;case "STORE"->{p.stored.merge(pending.output,pending.quantity,Integer::sum);p.roundProduced.merge(pending.output,pending.quantity,Integer::sum);if(pending.output.equals(p.turnOutput))p.turnStored+=pending.quantity;p.completed-=pending.quantity;}}
        p.pending=null;saveConfig();
    }
    private boolean walk(BlockPos pos){
        var player=CACHE.getPlayerCache().getThePlayer().blockPos();
        if(Items.open().getContainerId()==0&&(player.equals(pos)||(!pos.equals(PLUGIN_CONFIG.killPos)&&Math.abs(player.x()-pos.x())+Math.abs(player.y()-pos.y())+Math.abs(player.z()-pos.z())<=3))){BARITONE.stop();resetNavigation();return true;}
        settings.combat(false);settings.eating(true);if(!close())return false;
        if(target==null||!target.equals(pos)){resetNavigation();target=pos;pathStarted=System.currentTimeMillis();path=BARITONE.pathTo(pos.x(),pos.y(),pos.z());}
        if(System.currentTimeMillis()-pathStarted>120_000||path.isCompleted()&&!path.getNow())throw new IllegalStateException("Could not walk to "+pos);
        return false;
    }
    private void farm(){
        if(!walk(PLUGIN_CONFIG.killPos))return;reserveSword();int sword=Items.find(this::reserved);var c=Items.open();
        if(sword<36){int hotbar=36;var displaced=c.getItemStack(hotbar);var actions=new ArrayList<InventoryAction>();actions.add(new ClickItem(0,sword,ClickItemAction.LEFT_CLICK));actions.add(new ClickItem(0,hotbar,ClickItemAction.LEFT_CLICK));if(!Items.empty(displaced))actions.add(new ClickItem(0,sword,ClickItemAction.LEFT_CLICK));submit(actions,()->cursorEmpty()&&reserved(Items.open().getItemStack(hotbar)),null);return;}
        int held=sword-36;if(CACHE.getPlayerCache().getHeldItemSlot()!=held){submit(List.of(new SetHeldItem(held)),()->CACHE.getPlayerCache().getHeldItemSlot()==held,null);return;}
        settings.eating(true);settings.combat(true);
        if(Items.free()==0&&Items.find(s->!protectedItem(s))>=0){settings.combat(false);cleanup=true;}
    }
    private void store(){
        if(progress().completed<=0){if(!close())return;phase("CLEANUP");cleanup=true;return;}
        if(!chest(PLUGIN_CONFIG.storageChest(output())))return;
        var o=output();int full=(1<<(o.enchantments.size()+1))-1;
        Predicate<ItemStack> filter=s->Items.name(s).equals(EnchantmentPlanner.resultItem(o.item))&&Items.enchants(s).equals(Items.desired(o,full))&&(!PLUGIN_CONFIG.shouldTrim(o)||s.getDataComponentsOrEmpty().get(DataComponentTypes.TRIM)!=null);
        int source=Items.find(filter);if(source<0)throw new IllegalStateException("Completed output missing before storage");
        if(reserved(Items.open().getItemStack(source))){int alternative=-1;var c=Items.open();for(int i=Items.first(c);i<c.getSize();i++)if(i!=source&&filter.test(c.getItemStack(i))){alternative=i;break;}if(alternative<0)throw new IllegalStateException("Storage would consume the reserved combat sword");source=alternative;}
        var c=Items.open();int destination=-1;for(int i=0;i<c.getSize()-36;i++)if(Items.empty(c.getItemStack(i))){destination=i;break;}
        if(destination<0)throw new IllegalStateException("Output chest is full");
        String signature=Items.signature(c.getItemStack(source));var before=Items.snapshot();var pending=new BulkEnchanterConfig.Pending();pending.kind="STORE";pending.output=progress().activeOutput;pending.quantity=1;pending.before=new TreeMap<>(before);pending.beforeInventory=before.toString();before.compute(signature,(k,v)->v==null||v<=1?null:v-1);pending.after=new TreeMap<>(before);pending.expectedInventory=before.toString();pending.submitted=true;progress().pending=pending;saveConfig();
        int id=c.getContainerId(),dest=destination;submit(List.of(new ClickItem(id,source,ClickItemAction.LEFT_CLICK),new ClickItem(id,dest,ClickItemAction.LEFT_CLICK)),()->cursorEmpty()&&Items.snapshot().toString().equals(pending.expectedInventory)&&Items.signature(Items.open().getItemStack(dest)).equals(signature),this::creditPending);
    }
}
