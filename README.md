# ZenithProxy Bulk Enchanter 0.3.0

For setup instructions, examples, troubleshooting, and the complete command reference,
see [USER_GUIDE.md](USER_GUIDE.md).

Bulk production for ZenithProxy's Minecraft 1.21.4 Java channel: collect maximum-level
books and diamond gear, upgrade to netherite, optionally trim armor, gain XP at a mob
farm, execute anvil plans, and store completed outputs. Maces bypass upgrading.

All item/enchantment arguments require complete IDs, such as `minecraft:diamond_sword`,
`minecraft:unbreaking`, and `minecraft:vanishing_curse`. Levels are implicit: configure
fresh books already carrying exactly one desired enchantment at its maximum level.
The planner may combine different enchantments onto a book but never upgrades levels.

## Installation and verification

Build with `gradlew.bat build`; install `build/libs/ZenithProxyBulkEnchanter-0.3.0.jar`
in the proxy's `plugins` directory and restart. Requires the ZenithProxy Java channel.
Run `gradlew.bat test` for planner, scheduler, importer, and recovery-evidence tests.
Live transactions require an in-game limited run before unattended use.

## Commands

```text
.bulkEnchanter on
.bulkEnchanter off
.bulkEnchanter limitedRun on
.bulkEnchanter limitedRun off
.bulkEnchanter stop
.bulkEnchanter status
.bulkEnchanter resetProgress

.bulkEnchanter set killPos <x> <y> <z>
.bulkEnchanter set anvilPos <x> <y> <z>
.bulkEnchanter set smithingTablePos <x> <y> <z>
.bulkEnchanter set anvilChest <x> <y> <z>
.bulkEnchanter set upgradeChest <x> <y> <z>
.bulkEnchanter set netheriteChest <x> <y> <z>
.bulkEnchanter set trimKitChest <x> <y> <z>
.bulkEnchanter set trimMaterialChest <x> <y> <z>
.bulkEnchanter set foodChest <x> <y> <z>
.bulkEnchanter set trashChest <x> <y> <z>
.bulkEnchanter set limitedRunOutputChest <x> <y> <z>
.bulkEnchanter set foodType minecraft:golden_carrot
.bulkEnchanter set trimType minecraft:silence_armor_trim_smithing_template
.bulkEnchanter set trimMaterial minecraft:emerald
.bulkEnchanter set trimEnabled true
.bulkEnchanter set minimumCombatLevel 5

.bulkEnchanter set inputChest minecraft:diamond_pickaxe <x> <y> <z>
.bulkEnchanter set inputChest minecraft:unbreaking <x> <y> <z>
.bulkEnchanter addOutput silkPick minecraft:diamond_pickaxe <x> <y> <z>
.bulkEnchanter delOutput silkPick
.bulkEnchanter addEnchant silkPick minecraft:unbreaking
.bulkEnchanter delEnchant silkPick minecraft:unbreaking
.bulkEnchanter set silkPick outputChest <x> <y> <z>
.bulkEnchanter set silkPick limitedRunCount 12
.bulkEnchanter delRatio silkPick
.bulkEnchanter calculateOrder silkPick
.bulkEnchanter bulkConfigExecution <Discord HTTPS attachment URL>
```

Inputs are global, with one chest per base item/enchantment. Outputs have individual
storage chests in normal mode. Limited runs use one required, separate
`limitedRunOutputChest`. Trim settings (enable switch, type, and material) are global
and apply only to armor. Defaults: disabled, Silence, emerald. Trim type is the
complete template item ID. Legacy enabled per-output trims migrate to global on;
existing trim materials are preserved. The per-output trim command is removed.

Configuration edits/imports require a stopped module and no unfinished batch.
`resetProgress` starts a new run and clears counts; it does not discard inventory.
An unresolved result/storage transaction must be reconciled before resetting.
`calculateOrder` is optional inspection; production calculates plans automatically.

## Production

Keep a netherite sword with Mending in the main inventory or hotbar before starting.
The plugin reserves one matching sword, retains it during storage, and does not count
it toward newly produced quantities. Equipped armor and offhand equipment are ignored.
KillAura uses the proxy's configured target selection; configure it for the mob farm.
The plugin disables weapon switching and toggles combat around station work.

Supplies below eight are refilled to one full stack. Only supplies required by the
configured outputs are collected. Food uses the configured item through AutoEat.
Production temporarily owns AutoEat settings and disables automatic strict inventory
closing, restoring the previous settings when it releases control. Pathfinder block
breaking/placing is disabled; anvil replacement uses an explicit placement operation.

Before each input batch, unwanted pickups are cleared to trashChest and only then is
the batch sized using available inventory space. All output definitions rotate in
configuration order, regardless of base item. Each turn produces up to 27 stored items
(one shulker box), using multiple inventory batches when necessary. The final batch is
capped to the turn's remaining quantity. Turn progress survives stops/reconnects.
Limited-run targets independently cap each output's remaining production. Legacy ratio
settings no longer affect this global 27-item rotation.
Empty base inputs are marked exhausted; missing required books or supplies pause the
run. Short sources reduce batches to complete sets and excess withdrawals are returned.

Normal mode ends at killPos with KillAura running indefinitely, continuing food refill
and trash handling. Limited mode stops after its requested quantities are stored (or
available base inputs are exhausted). Use `resetProgress` to rescan exhausted sources
for a new run after restocking.

Limited runs queue a Discord debug report on completion, incomplete targets, startup
validation failure, or runtime failure/pause. Reports include stored/target counts,
phase, run ID, elapsed time, pending transaction kind, and station/navigation context.
ZenithProxy Discord must be configured and connected. Manual stops/disconnects retain
progress and are not terminal reports. Reports include configured farm coordinates.

Trash cleanup protects configured supplies, the combat sword, and configured production
materials, books, and gear. Unrelated tools, enchantments and unconfigured food are
deposited in trashChest. Do not keep unrelated valuables in the main inventory.

## Interruptions and current limits

Inventory operations wait for observed changes rather than request delivery alone.
Station results and deposits have durable checkpoints; reconnects reconcile consumed
and produced item signatures before proceeding. Ambiguous evidence pauses for inspection
instead of repeating a potentially completed operation. Mob drops unrelated to the
transaction do not prevent reconciliation. A failed navigation or acknowledgment pauses
with a reason visible in `status`; correct the cause and use the same mode to resume.

Anvil results can replace an unwanted pickup when the inventory fills: the displaced
pickup is parked in the vacated anvil input until close. Smithing requires a free result
slot and pauses if pickups occupy every slot. If protected items fill every slot, free
space before resuming. Automatic recovery from every inventory-full condition and
ambiguous restart is not yet covered by live verification.

There is no metaTrader runtime dependency or handoff. The implementation follows its
confirmed transfer and lifecycle patterns. Legacy foundation jobs migrate into output
definitions; configure missing locations/book inputs before starting them.

## Bulk configuration

Upload a text document to Discord and supply its attachment URL. Dot-prefixed lines
execute in document order; prose is ignored. All lines are parsed before applying any.
Only configuration operations belonging to bulkEnchanter are accepted; nested imports,
runtime toggles and unrelated plugin commands are rejected. On execution failure,
earlier changes remain applied and the failed command number/text is reported.

See `example-config.txt` for a complete example with placeholder coordinates. Replace
the coordinates for your farm and upload the edited file. Start production separately.
