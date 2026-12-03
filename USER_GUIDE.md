# Bulk Enchanter User Guide

**Version 0.3.0 — ZenithProxy, Minecraft 1.21.4 Java channel**

## 1. What the plugin does

Bulk Enchanter turns configured diamond gear and maximum-level enchanted books into
finished netherite equipment. It can optionally trim armor. Maces are supported but
skip the netherite-upgrade stage.

The bot collects inputs, uses a smithing table, gains levels by killing mobs at your
farm, follows an automatically calculated anvil plan, and stores the finished items.
It operates independently of metaTrader.

**Test with a one-item limited run before leaving it unattended.** The build and
automated tests pass, but live station interactions and recovery behavior still need
verification on your server.

## 2. Installation

1. Stop ZenithProxy.
2. Copy `build/libs/ZenithProxyBulkEnchanter-0.3.0.jar` into the proxy's `plugins` folder.
3. Restart ZenithProxy. Plugin hot loading is not supported.
4. Configure the farm and outputs using the commands below.

Use the Java release channel. The plugin is built for Minecraft 1.21.4.

## 3. Prepare your farm

Provide safe, walkable access to:

| Location | Purpose |
| --- | --- |
| `killPos` | Exact position where the bot stands to kill mobs and receive XP. |
| `anvilPos` | Block position of the working anvil; replacements are placed here. |
| `smithingTablePos` | Smithing table for upgrades and armor trims. |
| `anvilChest` | Supply of fresh anvils. |
| `upgradeChest` | Netherite upgrade smithing templates. |
| `netheriteChest` | Netherite ingots. |
| `foodChest` | The configured food item. |
| `trashChest` | Unwanted pickups and unrelated main-inventory items. |
| `trimKitChest` | Configured armor-trim templates, if trimming is used. |
| `trimMaterialChest` | Configured trim material, if trimming is used. |
| Input chests | One global chest for each base item and each enchantment. |
| Output chests | A separately configured destination for each output definition. |

Use chest/block coordinates for containers and stations, and the player's standing
block coordinates for `killPos`. Keep all work in the same dimension; there is no
dimension-routing configuration. Make sure the anvil has suitable support and can be
replaced without obstructing the bot.

Configure ZenithProxy's KillAura target selection for your farm. Bulk Enchanter toggles
KillAura and disables its weapon switching, but does not choose a farm-specific target list.

Before starting, put a **netherite sword with Mending** in the main inventory or hotbar.
Other sword enchantments and minimum durability are not required. One matching sword
is reserved for combat and retained when sword outputs are stored.

Remove unrelated valuables from the main inventory/hotbar. Unrelated tools, enchanted
items, and unconfigured food can be deposited in the trash chest. Equipped armor and
offhand equipment are not part of the production/trash inventory.

## 4. IDs, books, and supported base items

Every Minecraft item or enchantment argument must include `minecraft:`:

```text
minecraft:diamond_pickaxe
minecraft:unbreaking
minecraft:vanishing_curse
minecraft:emerald
minecraft:silence_armor_trim_smithing_template
```

Output IDs are your own short names, such as `silkPick` or `fortunePick`. They do not
need a namespace. Prefer simple names without spaces or colons.

Supported base items:

```text
minecraft:diamond_sword
minecraft:diamond_pickaxe
minecraft:diamond_axe
minecraft:diamond_shovel
minecraft:diamond_hoe
minecraft:diamond_helmet
minecraft:diamond_chestplate
minecraft:diamond_leggings
minecraft:diamond_boots
minecraft:mace
```

Supply fresh, unenchanted base items with no prior anvil work. Input books must be
fresh, have no prior anvil work, and carry **exactly one configured enchantment at its
maximum level**. There is no level argument. For example, `minecraft:unbreaking`
means Unbreaking III and `minecraft:mending` means Mending I.

The planner can combine different enchantments onto one book before applying it to
gear. It does not combine lower-level copies to raise their level. Invalid enchantment
combinations and enchantments unsuitable for the base item are rejected.

## 5. First setup

### Step A — Set locations and food

Replace every example coordinate with your actual farm coordinates:

```text
.bulkEnchanter set killPos 100 64 100
.bulkEnchanter set anvilPos 102 64 100
.bulkEnchanter set smithingTablePos 103 64 100
.bulkEnchanter set anvilChest 104 64 100
.bulkEnchanter set upgradeChest 105 64 100
.bulkEnchanter set netheriteChest 106 64 100
.bulkEnchanter set foodChest 107 64 100
.bulkEnchanter set trashChest 108 64 100
.bulkEnchanter set foodType minecraft:golden_carrot
.bulkEnchanter set minimumCombatLevel 5
```

The smithing table, upgrade chest, and netherite chest are required if any output uses
diamond gear. Anvil, food, trash, and kill locations are required for production.

### Step B — Register global inputs

```text
.bulkEnchanter set inputChest minecraft:diamond_pickaxe 100 64 103
.bulkEnchanter set inputChest minecraft:efficiency 101 64 103
.bulkEnchanter set inputChest minecraft:unbreaking 102 64 103
.bulkEnchanter set inputChest minecraft:mending 103 64 103
.bulkEnchanter set inputChest minecraft:silk_touch 104 64 103
.bulkEnchanter set inputChest minecraft:fortune 105 64 103
```

Every output needing Unbreaking uses the same global Unbreaking chest. The same rule
applies to base items: both pickaxe outputs use the global diamond-pickaxe chest.

### Step C — Create an output and add enchantments

```text
.bulkEnchanter addOutput silkPick minecraft:diamond_pickaxe 106 64 103
.bulkEnchanter addEnchant silkPick minecraft:efficiency
.bulkEnchanter addEnchant silkPick minecraft:unbreaking
.bulkEnchanter addEnchant silkPick minecraft:mending
.bulkEnchanter addEnchant silkPick minecraft:silk_touch
.bulkEnchanter set silkPick limitedRunCount 1
```

The coordinates on `addOutput` are the **finished-output chest**, not the input chest.
At least one enchantment is required per output. Up to ten can be configured, subject
to item compatibility and anvil-cost limits.

### Step D — Inspect and test

```text
.bulkEnchanter calculateOrder silkPick
.bulkEnchanter set limitedRunOutputChest 108 64 103
.bulkEnchanter limitedRun on
.bulkEnchanter status
```

With only this output configured and its target set to one, the bot should produce
and store one finished pickaxe, then stop. Check the stored item, retained sword,
remaining supplies, and status before increasing targets.

## 6. Normal production and output rotation

Start normal production:

```text
.bulkEnchanter on
```

All outputs rotate in their configuration/insertion order, regardless of base item.
Each output receives a turn of **up to 27 newly produced and stored items**. Inventory
capacity may require several collection/production batches to complete one turn.
The last batch is capped to the turn's remaining quantity.

For outputs configured as `silkPick`, `sword`, and `fortunePick`, the rotation is:

```text
up to 27 silkPick → up to 27 sword → up to 27 fortunePick → repeat
```

Before every input batch, the bot checks for unwanted inventory items and deposits
them at `trashChest`. It then calculates batch size using the available inventory slots.
If there is no trash to deposit, no chest visit is necessary.

For example, ten free slots and two configured enchantments allow three complete sets:
three base items plus six books. The remaining slot stays free.

The production sequence is:

1. Check the combat sword and replenish required supplies.
2. Clear unwanted inventory items before sizing the next input batch.
3. Collect base items and the configured books from their global input chests.
4. Upgrade diamond gear to netherite; skip upgrading maces.
5. Trim armor if enabled for that output.
6. Gain levels at `killPos`, performing planned anvil operations as levels allow.
7. Replace a broken anvil from inventory when necessary.
8. Deposit finished items, retaining one reserved combat sword.
9. Continue the current turn or advance to the next output.

Required supplies are replenished when their inventory quantity falls **below eight**,
with a target of one full stack. Food uses the configured item through ZenithProxy's
AutoEat. Supplied templates and trim materials must match the configuration.

An empty base-item input is marked exhausted and outputs using that base are skipped.
Missing required books or supplies **pause the entire production run**; they do not
automatically skip to another output. Short input sources can reduce a batch to complete
sets, with excess withdrawals returned before processing.

After all available base inputs are exhausted, normal mode stays at `killPos` with
KillAura running indefinitely. Food replenishment and unwanted-pickup cleanup remain
active. After restocking exhausted base inputs, stop and use `resetProgress` to begin
a new production run and rescan them.

## 7. Limited runs

Each output has an independent target:

```text
.bulkEnchanter set silkPick limitedRunCount 12
.bulkEnchanter set fortunePick limitedRunCount 7
.bulkEnchanter limitedRun on
```

This requests twelve stored silk-touch picks and seven stored fortune picks. The
27-item turn cap still applies, but remaining limited-run targets cap batches further.
The default limited-run count is zero, so set a positive target for every output you
want included. Targets count newly produced items confirmed stored, not existing chest
contents or the reserved combat sword.

Limited mode stops after the targets are met, or no eligible base-item inputs remain.
Check `status` to distinguish a completed target from exhausted inputs or a pause.

Stop either mode with:

```text
.bulkEnchanter stop
```

Use the same start command to resume an existing run. Switching between normal and
limited mode requires stopping and resetting progress first. Stopping does not reset
stored counts, turn progress, or unfinished-batch checkpoints.

## 8. Armor trimming

Configure a global template and material:

```text
.bulkEnchanter set trimKitChest 110 64 100
.bulkEnchanter set trimMaterialChest 111 64 100
.bulkEnchanter set trimType minecraft:silence_armor_trim_smithing_template
.bulkEnchanter set trimMaterial minecraft:emerald
.bulkEnchanter set trimEnabled true
```

Trimming is global: when enabled, all armor outputs use these supplies. Tools and
weapons are never trimmed. Use the full template item ID, not just `silence`.
Trimming defaults to off, with Silence and emerald as the default template/material.
When off, trim chests and materials are neither required nor collected.
Legacy per-output trim flags migrate to global on if any were enabled; the old
per-output trim command is removed. Existing explicit trim materials are preserved.

### Limited-run storage and reports

Before a limited run, configure `.bulkEnchanter set limitedRunOutputChest <x> <y> <z>`.
All limited-run outputs go to that single chest; normal runs retain individual output
chests. A missing limited-run chest prevents startup. Limited runs queue a Discord
debug report on completion, incomplete targets caused by exhausted bases, startup
validation failure, or runtime failure/pause. Reports include run ID, elapsed time,
phase, output, stored/target counts, pending transaction kind, and station/navigation
context. Runtime failures retain progress for reconciliation/resume. Discord must be
configured and connected in ZenithProxy; reports contain farm coordinates. Manual
stops and disconnects retain progress and are not treated as run completion/failure.

## 9. Complete command reference

Angle brackets identify arguments; do not type the brackets. Commands and setting
names are case-sensitive. Position arguments are three coordinates: `<x> <y> <z>`.

### Runtime and inspection

| Command | Purpose |
| --- | --- |
| `.bulkEnchanter on` | Start or resume normal production. |
| `.bulkEnchanter off` | Stop production. |
| `.bulkEnchanter limitedRun on` | Start or resume limited production. |
| `.bulkEnchanter limitedRun off` | Stop production. |
| `.bulkEnchanter stop` | Stop either mode without clearing progress. |
| `.bulkEnchanter status` | Show phase, active output, batch progress, stored counts, pause reason, and pending transaction. |
| `.bulkEnchanter resetProgress` | Clear run progress/counts/checkpoints that can safely be cleared; retain output and location configuration. Requires a stopped module and no unresolved transaction. |
| `.bulkEnchanter calculateOrder <output_id>` | Display the automatically calculated plan. Not required to start production. |

### Global locations

Prefix each setting below with `.bulkEnchanter set`:

| Setting and arguments | Purpose |
| --- | --- |
| `killPos <x> <y> <z>` | Combat/XP standing location. |
| `anvilPos <x> <y> <z>` | Working anvil and replacement position. |
| `smithingTablePos <x> <y> <z>` | Smithing-table position. |
| `anvilChest <x> <y> <z>` | Anvil supply. |
| `upgradeChest <x> <y> <z>` | Netherite upgrade template supply. |
| `netheriteChest <x> <y> <z>` | Netherite ingot supply. |
| `trimKitChest <x> <y> <z>` | Armor-trim template supply. |
| `trimMaterialChest <x> <y> <z>` | Trim material supply. |
| `foodChest <x> <y> <z>` | Configured food supply. |
| `trashChest <x> <y> <z>` | Unwanted-item destination. |

### Global items and settings

| Command | Purpose / default |
| --- | --- |
| `.bulkEnchanter set foodType <minecraft:item>` | Food item; default `minecraft:golden_carrot`. Choose an edible item supported by AutoEat. |
| `.bulkEnchanter set trimType <minecraft:template_item>` | Global trim template; default `minecraft:silence_armor_trim_smithing_template`. |
| `.bulkEnchanter set trimMaterial <minecraft:item>` | Global trim material; default `minecraft:emerald`. |
| `.bulkEnchanter set trimEnabled <true/false>` | Global armor trimming; default false. |
| `.bulkEnchanter set limitedRunOutputChest <x> <y> <z>` | Required shared destination for limited runs only. |
| `.bulkEnchanter set minimumCombatLevel <level>` | Minimum level reached before leaving XP combat for an operation. Range 0–39; default 5. An operation's own cost still takes precedence. |
| `.bulkEnchanter set inputChest <minecraft:item_or_enchantment> <x> <y> <z>` | Register or replace one global input source. No enchantment-level argument. |

The 27-item turn size and below-eight refill threshold are fixed in this build; there
are no commands to change them.

### Output definitions

| Command | Purpose |
| --- | --- |
| `.bulkEnchanter addOutput <output_id> <minecraft:base_item> <x> <y> <z>` | Create an output with its finished-item chest. Duplicate IDs are rejected. |
| `.bulkEnchanter delOutput <output_id>` | Remove the definition, not items already stored. |
| `.bulkEnchanter addEnchant <output_id> <minecraft:enchantment>` | Add a maximum-level enchantment. Duplicate/incompatible entries are rejected. |
| `.bulkEnchanter delEnchant <output_id> <minecraft:enchantment>` | Remove an enchantment. No level argument. |
| `.bulkEnchanter set <output_id> outputChest <x> <y> <z>` | Change the finished-item destination. |
| `.bulkEnchanter set <output_id> limitedRunCount <count>` | Set a nonnegative independent target; default zero. |

Configuration changes require a stopped module and no unfinished active output or
pending transaction. If an unfinished batch exists, resume and complete it where
possible before editing. `resetProgress` does not move, return, or discard inventory;
inspect leftover items before resetting a partially completed run.

### Bulk import and legacy commands

| Command | Purpose |
| --- | --- |
| `.bulkEnchanter bulkConfigExecution <url>` | Import configuration commands from a Discord HTTPS attachment. |
| `.bulkEnchanter delRatio <output_id>` | Remove obsolete stored ratio settings; these no longer affect production. |
| `.bulkEnchanter setRatio <output1>:<output2> <count1>:<count2>` | Obsolete: returns an error explaining that global 27-item turns replaced ratios. Do not include in new configurations. |

The old foundation commands `start <id>`, `add <id> <item>`, `set killZone`, and
`set anvilRefillThreshold` are not supported by the current command interface.

## 10. Bulk configuration files

1. Copy and edit `example-config.txt` in this directory.
2. Replace all placeholder coordinates and adjust outputs/enchantments.
3. Upload the file to Discord and copy its attachment URL.
4. Stop the bot and ensure no unfinished batch blocks configuration changes.
5. Run:

```text
.bulkEnchanter bulkConfigExecution https://cdn.discordapp.com/attachments/.../config.txt
```

Accepted hosts are `cdn.discordapp.com` and `media.discordapp.net`, using HTTPS.
Keep the entire attachment URL, including any signed query parameters.

Only lines starting with a dot after whitespace trimming are executed. Other lines
are treated as prose. Commands execute in document order, so create an output before
adding its enchantments. All command syntax is parsed before execution; configuration
validation also occurs as each command executes. This is **not an atomic import**:
if a command fails during execution, earlier commands remain applied. The error reports
the failed command number and text. Correct the remaining commands rather than blindly
rerunning a file that creates output IDs already applied.

Allowed operations are `set`, `addOutput`, `delOutput`, `addEnchant`, `delEnchant`,
`setRatio` (obsolete/error), and `delRatio`, all under `bulkEnchanter`. Nested imports,
start/stop commands, and commands for other plugins are rejected. The importer accepts
up to 2,000 commands and rejects downloaded text exceeding 1 MB. Start production
separately after reviewing the result.

## 11. Stopping, resuming, and troubleshooting

On failure, the plugin stops and retains progress. Run:

```text
.bulkEnchanter status
```

| Symptom / pause | Action |
| --- | --- |
| Configure a missing location/input | Stop, complete configuration when no active batch blocks edits, then start again. |
| Required netherite sword missing | Put a netherite sword with Mending in the main inventory/hotbar, then resume the same mode. |
| Required input exhausted | Refill the named book/input source and resume. |
| Missing supplies | Refill the configured supply chest and resume. |
| Output chest full | Free space in the output chest and resume. |
| Could not reach/interact or navigation timeout | Check paths, obstructions, loaded chunks, and container access. |
| Inventory acknowledgment timed out | Inspect the cursor, station, inventory, and connection before retrying. Do not assume the last click failed. |
| Anvil replacement not confirmed | Check support, reach, obstructions, inventory anvils, and server placement permissions. |
| Unexpected station result or cost | Stop and inspect input books, item history, server mechanics, and station contents. Do not repeatedly retry without inspection. |
| Ambiguous interrupted transaction | Preserve the inventory and inspect the pending operation. Automatic reconciliation cannot safely determine whether it completed; do not clear evidence or manually erase the checkpoint. |
| Configuration edit rejected | Stop first; complete/reconcile an unfinished batch, or carefully reset progress if no transaction is pending. |

Reconnects and bot-control restarts discard temporary actions and reconcile saved
transaction evidence before continuing. Completed output deposits count only once.
If evidence is ambiguous, the plugin deliberately pauses rather than risk duplicate
operations or losing materials.

### Inventory-full limitations

- Trash cleanup removes only unprotected main-inventory/hotbar items.
- If an anvil result needs space, it can replace an unwanted pickup. The displaced
  pickup is parked in the vacated anvil input until the screen closes; if the inventory
  remains full, the game may expel that unwanted item.
- Smithing result collection currently requires a free slot and can pause if pickups
  occupy every slot.
- Cursor recovery requires a safe free inventory slot.
- If all slots hold protected items, manual inspection/freeing space may be necessary.

### Shared Zenith settings

During operation the plugin temporarily controls KillAura's enabled state and weapon
switching, AutoEat's food selection, and inventory strict closing. It disables general
pathfinder block breaking/placing and performs anvil placement explicitly. Prior shared
settings are restored when the plugin releases control, so KillAura may return to its
previous enabled state after stopping. Avoid running another automation module that
competes for movement or inventory control at the same time.
