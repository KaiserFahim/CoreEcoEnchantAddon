# CoreEcoEnchantAddon

An independent special-item addon for **EcoEnchants on Paper 26.2, Java 25**. It provides AE-style scrolls, dust, trackers, slot increasers, orbs, an enchanter shop, and configurable obtaining sources. AdvancedEnchantments is not required.

**Soul Trackers, Soul Gems, souls currency, and armor-set Heroic Upgrades are excluded, as requested.** `HEROIC` in groups.yml is only a configurable rarity tier for ordinary items.

## Install

1. Stop your Paper **26.2** server running **Java 25**.
2. Install compatible versions of **eco** and **EcoEnchants**. The adapter supports the supplied **2026.37** API and was also inspected against the published **2026.42** API.
3. Put `CoreEcoEnchantAddon-1.2.0.jar` in `plugins/` and start the server. Replace any older addon JAR; keep only one version installed.
4. Check the startup message: it must report the number of EcoEnchants enchantments detected. The addon disables itself if it cannot read EcoEnchants' registry.
5. Grant players `coreeco.player` before they use `/ceea shop`, commands, or addon items. Edit `plugins/CoreEcoEnchantAddon/*.yml`, then run `/ceea reload` as an administrator or from the console.

The enchanter works with experience out of the box. Money prices additionally require **Vault and an economy provider**. Mob drops, world loot, and villager trade modifications are configured but **opt-in** in `obtaining.yml`.

For adjustable addon slots, keep EcoEnchants' own `anvil.enchant-limit: -1`. Its per-type limits, targets, conflicts, and required enchants still apply. The addon does not rewrite EcoEnchants configuration or bypass those rules. Do not run a second slot-enforcement plugin alongside this addon.

**Book destruction is enabled by default:** a failed book has a separate chance to destroy unprotected equipment. Disable `books.destroy-on-failure` if that behavior is unwanted. White Scrolls protect against this addon's book failure mechanic. They do not intercept arbitrary damage or deletion by other plugins.

## Items and give commands

Commands work from the console without `/`. Replace `Steve` with an online player's exact name. `/ceea`, `/coreeco`, `/ecoaddon`, and `/coreecoenchantaddon` are aliases. No `/ae` alias is installed.

| Item ID | What it does | Example |
|---|---|---|
| `whitescroll` | Protects one equipment item from destruction when an addon book fails. Consumed on failure by default. | `/ceea giveitem Steve whitescroll 1` |
| `slotincreaser` | Adds the number of total enchantment slots configured for its group. Group does not restrict enchantment rarity. | `/ceea giveitem Steve slotincreaser 1 ELITE` |
| `mystery` | Unusable residue produced by an unsuccessful Secret Dust reveal, matching its role as a failed dust result. | `/ceea giveitem Steve mystery 1` |
| `secret` | Right-click to reveal matching-group Magic Dust or Mystery Dust. | `/ceea giveitem Steve secret 1 ELITE` |
| `magic` | Adds success percentage to a matching-group book; optionally subtracts the same amount from destroy chance. Percentages clamp at 0/100. | `/ceea giveitem Steve magic 1 ELITE 5` |
| `blackscroll` | Removes one random eligible EcoEnchants enchantment and returns a book with that exact level. Extraction itself is guaranteed. | `/ceea giveitem Steve blackscroll 1 75` |
| `randomizer` | Rerolls success and destroy chances on a matching-group book. | `/ceea giveitem Steve randomizer 1 ELITE` |
| `renametag` | Drag onto equipment, then enter the new name in chat or `/ceea rename`. | `/ceea giveitem Steve renametag 1` |
| `blocktrak` | Counts blocks successfully mined with a tool. | `/ceea giveitem Steve blocktrak 1` |
| `stattrak` | Counts player kills attributed to a weapon. | `/ceea giveitem Steve stattrak 1` |
| `mobtrak` | Counts non-player mob kills attributed to a weapon. | `/ceea giveitem Steve mobtrak 1` |
| `transmog` | Sorts displayed enchantments by configured group and then name, with an optional enchantment count in the name. | `/ceea giveitem Steve transmog 1` |
| `holywhitescroll` | Keeps protected equipment after death. Uses Paper's kept-item list and consumes protection once by default. | `/ceea giveitem Steve holywhitescroll 1` |
| `orb` | Attempts to set a matching equipment item's total slot capacity to a larger specified value. | `/ceea giveitem Steve orb 1 ARMOR 10 75` |

Give syntax:

```text
/ceea giveitem <player> <item> <amount> [arguments]

slotincreaser:          [group]
secret:                [group]
magic:                 [group] [percent]
randomizer:            [group]
blackscroll:           [returned-book-success]
orb:                   [ARMOR|WEAPON|TOOL|ALL] [total-slots] [success]
```

Arguments in brackets are optional. The default group is `SIMPLE`. Magic Dust without a specified percentage uses its configured random range. Black Scroll success **0** chooses a random success percentage for the extracted book; it does not make extraction fail. Orb `total-slots` is the resulting **total capacity**, rather than the number to add. Amount is 1–2304; the command divides the delivery into legal stacks. No items are given if the whole order will not fit.

## EcoEnchants books and item interactions

**EcoEnchants alone generates natural enchantment books** through its own villagers, loot, fishing and enchanting-table settings. The addon has no automatic book generator, source-overlap guard, random-book voucher, shop book entry or `/ceea givebook` command. Leave EcoEnchants' sources enabled as desired. There is no addon source for enchanting tables or fishing.

Black Scroll extraction still returns the enchantment removed from equipment, at the same level. Dust/randomizers can modify an existing single-enchantment EcoEnchants book. These are special-item operations, not an independent natural book source.

The addon's chance/application system remains available because White Scrolls and Magic Dust depend on it. Ordinary single-enchantment EcoEnchants books can be dragged onto equipment when `books.handle-native-drag` is true. The addon validates the real enchantment's target, conflicts, maximum level and available slots. Equal-level books upgrade one level up to the maximum. Invalid applications do not consume anything. Upgrading an existing enchantment does not take an additional slot.

Native books receive configured success/destroy rolls when applied. Applying dust or a randomizer gives the existing book persistent visible chances. A failed application consumes the book and rolls destruction; White Scroll protection prevents destruction and is normally consumed on failure. The success/destroy chances are independent: 75% success and 20% destroy produces a 5% overall destruction risk.

Tagged extraction/dust books cannot bypass chances through anvils, crafting, smithing or grindstones. Native EcoEnchants books are blocked in anvils by default. Set `books.allow-native-anvil: true` to allow untagged native books to use native anvil behavior, bypassing addon chance rolls. To leave native dragging with EcoEnchants, set `books.handle-native-drag: false`. These application options do not change where books are generated.

## Using equipment enhancements

Place a scroll, orb, dust, or tracker on the inventory cursor and left- or right-click the target equipment or book in your player inventory. Use a single target item. Applications are processed on the next server tick, with source/target snapshots checked again; moving either item cancels the operation without consuming it. Full-inventory extraction and purchases are refused without dropping valuable items on the ground.

Secret Dust is opened with a main-hand right-click. Mystery Dust intentionally does not boost books. Items cannot be applied in creative mode unless `allow-creative-use` is enabled. Trackers do not count creative mining/kills or cancelled block breaks.

NameTag renaming lasts two minutes. Keep the tag in your cursor or inventory and keep the target in its original slot until you finish. Invalid names, expired requests, quitting, `/ceea cancel`, or moving the target do not spend a tag. Word blacklist, maximum length, color permission, and formatting are configurable. User-entered names accept legacy `&` colors, not executable commands or MiniMessage actions.

Holy White Scroll does not spend protection when `keepInventory` is active. It cooperates with items already in Paper's keep list. Protection only applies to actual death drops in globally allowed worlds. Other death-handling plugins should respect Paper's kept-item API; verify their combined behavior on your staging server.

Transmog retains the actual registered enchantments. It adds its own ordered display and uses the original `HIDE_ENCHANTS` state that EcoEnchants honors to avoid a second enchantment list. Other plugins' lore is retained. Removing Transmog restores the original custom name and hide flag. Its compact display does not reproduce EcoEnchants' full per-enchantment descriptions.

## Configurations

| File | Purpose |
|---|---|
| `config.yml` | Global enable/world rules, book chances, slot limits and display formats |
| `items.yml` | Each item's enable flag, appearance, permissions, targets and behavior |
| `groups.yml` | Map item tiers to actual EcoEnchants rarities; configure slot gains and chances |
| `enchanter.yml` | Shop title, rows, entries, permissions, prices and optional commands |
| `obtaining.yml` | Special-item loot, mob drops and villager profession/chance/price rules |
| `messages.yml` | Player-facing messages and prefix |

Item appearance supports material, name, lore, glow, numeric custom model data, and modern `item-model: namespace:key`. Display strings support `&` colors or MiniMessage. Data values such as counters and protection state are stored in persistent metadata, not inferred from display text. Every item supports a world blacklist, an optional permission, target categories, and a material blacklist.

Targets include `ALL`/`EQUIPMENT`, `TOOL`, `WEAPON`, `ARMOR`, `BOOK`, or exact material names. The default equipment categories include shields, bows, crossbows, tridents, maces, spears, tools, armor and elytra where appropriate.

Default tier mapping: `SIMPLE → common`, `UNIQUE → uncommon`, `ELITE → rare`, `ULTIMATE → epic`, `LEGENDARY → legendary`, `HEROIC → special/very special`. Adjust these when your EcoEnchants rarities differ. Custom rarity IDs must be mapped before their enchantments can become addon books. Increasers expand **total slots**; rarity groups do not create separate restricted slot pools.

Existing over-capacity equipment is preserved. The addon prevents adding more enchantments while allowing upgrades; it does not silently strip existing enchantments. Slot checks cover this addon's book applications, enchanting tables, and anvils. Administrative `/enchant` commands and arbitrary third-party direct item edits can bypass those checks.

## Disable and remove

```text
/ceea disable blackscroll
/ceea enable blackscroll
/ceea reload
/ceea purge Steve blackscroll
/ceea purge all books
/ceea strip transmog
/ceea strip all
```

`disable` persists `enabled: false` in items.yml. It blocks minting, applying, shops, and automatic obtaining for that item. Deleting its entire items.yml section also disables new uses; restore the section before enabling it again. Existing enhancements already applied to equipment remain active until stripped. A per-item world blacklist controls new application/opening; the global world blacklist also pauses tracker counting and death protection in those worlds.

Obtaining rules can be disabled with their own `enabled: false`, by setting `chance: 0`, or by removing the rule. Source-level switches disable a whole obtaining method. Existing generated loot and existing villager trades are not retroactively rewritten. For removal, use purge and edit/reset existing trades through your server's villager management tools.

`purge` is an **administrator deletion command** for unused addon consumables/books. It operates on the specified online player's inventory, cursor and ender chest, or on all online players. It does not search nested containers, dropped items, world chests or offline inventories. `strip` affects the equipment held by the administrator, removing selected addon features while keeping actual enchantments. Removing slots does not remove existing enchantments; over-capacity items cannot gain more.

Uninstalling the addon leaves real EcoEnchants enchantments intact, but stops its special effects. Strip applied Transmog before uninstalling if you want its display and original item name restored.

## Methods of obtaining

**Shop:** `/ceea shop`. Configure title, rows, slots, item specifications, permissions, prices and currency in `enchanter.yml`. Currency options are raw XP (`exp`), levels (`level`), Vault money (`money`), diamonds, gold and emeralds. Set top-level `enabled: false`, then `/ceea reload` to close menus and disable purchases. Optional console/player commands run after payment and support `%player%`; their external effects cannot be rolled back.

**Chest loot:** enable `loot.enabled` in `obtaining.yml`. Matching rules append special items while retaining EcoEnchants books and vanilla loot. Both plugins' loot sources can be enabled together. Configure loot-table keys, worlds, item specifications and chances. Newly generated loot is affected; already-generated chest contents stay unchanged. Plugin-triggered loot requires `include-plugin-generated: true`.

**Villagers:** enable `villagers.enabled` in `obtaining.yml`. The supplied default profession map is:

| Profession | Special items |
|---|---|
| Librarian | White/Black Scrolls, Secret/Magic Dust, Randomizers, Transmog Scrolls and NameTags |
| Toolsmith | Slot Increasers and BlockTrak |
| Weaponsmith | StatTrak, MobTrak and weapon Orbs |
| Armorer | Holy White Scrolls and armor Orbs |

Each rule can change professions, worlds, chance, emerald price, max uses and villager XP. A matching new non-book trade can become an item offer. Trades buying or selling plain/enchanted books, existing addon offers and gear EcoEnchants already enchanted are preserved. Book protection is mandatory. This replaces an eligible newly acquired non-book offer; it does not add unlimited extra trade slots. Existing offers are not rewritten when opening, restocking or reloading. Levelling may acquire a new offer, which receives its own roll. Independent shuffled rolls allow different villagers to offer different items; duplicates across villagers are possible.

**Mob drops:** enable `mobs.enabled`. Match entity types/worlds and configure item chances. Player-attributed survival kills qualify; player deaths and passive/creative kills do not. Mystery Dust normally comes from a failed Secret Dust reveal, so it is absent from default shops/trades/drops.

All three sources default to disabled. Each source has Eco-style controls for **items**:

```yaml
villagers:
  enabled: false
  pass-through-chance: 25
  item-multiplier: 1.0
  reduction: 5
  cap: 1
```

`pass-through-chance` is the percentage chance to skip all addon item rolls for that acquisition. Otherwise each eligible rule uses `chance * item-multiplier`, capped at 100%. After a successful rule, divide the multiplier by `reduction`. `cap` limits successful rules per event. Villagers use cap 1, so reduction has no subsequent roll to reduce. Loot defaults to reduction 7.5/cap 3; mobs use reduction 5/cap 2. A cap counts successful rules; each rule's item specification determines its stack amount. Each candidate rule is tried at most once in a shuffled order.

These settings belong only to the addon. EcoEnchants keeps its own book probabilities and source switches. Item rules obey per-item enable flags and world blacklists. Receiving a trade/drop does not grant permission to use it.

**Crates, quests and external shops:** run console commands such as:

```text
ceea giveitem %player% whitescroll 1
ceea giveitem %player% slotincreaser 1 ELITE
ceea giveitem %player% blackscroll 1 75
```

Use the external plugin's player placeholder. Full-inventory delivery fails without spilling items; that plugin must manage retries/refunds.

## Upgrading from 1.1.x

Replace the old addon JAR and restart. Keep EcoEnchants' book sources enabled as desired. The obsolete `book-generation.yml` is ignored even if it previously enabled a source; it can be removed manually. Existing ordinary and tagged books retain their application support.

Old random-book voucher sections and voucher-producing shop/obtaining rules are removed during validated configuration loading. Their original files are backed up as `*.yml.pre-1.2.0.bak`. Other custom entries/prices/chances remain intact. Old vouchers become inert, remain protected from crafting/enchanting, and can be removed with `/ceea purge PLAYER all`. Existing villagers' offers are not retroactively altered.

Custom existing obtaining rules are preserved. To adopt the new profession defaults and probability examples, back up your current `obtaining.yml` and copy the supplied version from `src/main/resources/obtaining.yml`, then adjust source enable flags/chances and run `/ceea reload`. A fresh installation receives these defaults automatically.

## Permissions

| Permission | Default | Purpose |
|---|---|---|
| `coreeco.player` | False | Opt-in bundle granting command access, item use and shop access |
| `coreeco.command` | False | Access normal addon commands |
| `coreeco.use` | False | Apply enabled addon items and books |
| `coreeco.player.shop` | False | Open the enchanter; includes command access |
| `coreeco.admin` | Operators | Give items, reload, enable/disable, purge, strip and inspect |
| `coreeco.rename.colors` | False | Use name colors when enabled in item configuration |
| `coreeco.bypass.slots` | False, including operators | Explicitly bypass addon slot limits |

Each item and shop entry may specify an additional permission. `/ceea list` and `/ceea info <item>` show available items and their behavior. `/ceea inspect` reports held item metadata and enchantments.

Normal players get no addon permissions by default. For LuckPerms, grant a player with `/lp user Steve permission set coreeco.player true`, or grant a selected group with `/lp group vip permission set coreeco.player true`. Individual grants allow finer control: commands require `coreeco.command`, applying items requires `coreeco.use`, and the shop also requires `coreeco.player.shop`. Operators receive the admin permission and its command access, but item use/shop access still need an explicit grant.

For shop access alone, use `/lp user Steve permission set coreeco.player.shop true`. This includes the command permission needed for `/ceea shop` and does not grant item-use or administrator permissions. The `coreeco.player` bundle still includes shop access. When upgrading from 1.1.0, replace old `coreeco.shop` grants with `coreeco.player.shop` and restart the server to register the updated permission tree.

## Java API

Depend on `CoreEcoEnchantAddon` in your plugin.yml, add its JAR as a provided/compileOnly dependency, and call on the main server thread:

```java
AddonApi api = Bukkit.getServicesManager().load(AddonApi.class);
if (api != null) {
    ItemStack scroll = api.createItem("slotincreaser 1 ELITE");
    boolean delivered = api.giveItem(player, "whitescroll 1");
    int capacity = api.getSlotCapacity(player.getInventory().getItemInMainHand());
}
```

API class: `io.github.coreeco.addon.AddonApi`. It also exposes `getUsedSlots` and `isAddonItem`. `io.github.coreeco.addon.api.AddonItemApplyEvent` can be cancelled to veto item applications and renames. Source/target getters return clones; changes to them do not alter the operation. `getItemType()` is null for a book application.

EcoEnchants integration uses its public `EcoEnchants.values()`, `EcoEnchant.getEnchantment()`, rarity/name/level getters, and `EcoEnchant.canEnchantItem(ItemStack, Collection)` methods, with a fallback for builds exposing the single-argument overload. A small reflection adapter avoids bundling or linking to EcoEnchants' relocated Kotlin/loader internals. It fails closed if the API is unavailable; it does not fall back to lore matching.

## Build and verification

Requires JDK 25 and Maven 3.9+. Run `mvn clean verify`, or `./build.ps1` on Windows. The Windows script can fetch a pinned Maven distribution into `.build/` and checks its official SHA-512. The output is `target/CoreEcoEnchantAddon-1.2.0.jar`.

The project compiles against Paper `26.2.build.134-stable`. **60 automated tests passed**, covering real addon item/configuration/permission/inventory behavior with mocked EcoEnchants API responses. Live backend results using your supplied dependency JARs are recorded in `LIVE-TEST-REPORT.txt` and `BUILD-REPORT.txt`. See `TESTING.md` for the scope and remaining client checks.

## References

Behavior was derived from the public [AE plugin-item guide](https://ae.advancedplugins.net/general-information/giving-plugin-items), [item behaviors](https://ae.advancedplugins.net/general-information/giving-plugin-items/all-plugin-items), [slot increasers](https://ae.advancedplugins.net/general-information/giving-plugin-items/slot-increasers), [item configuration](https://ae.advancedplugins.net/general-information/giving-plugin-items/item-configuration), [enchanter](https://ae.advancedplugins.net/configuration/enchanter), and [loot/trade/drop guide](https://ae.advancedplugins.net/configuration/random-loot-villager-trades-and-mob-drops). This is a new implementation rather than a binary-compatible AdvancedEnchantments replacement. AE data, old consumables and external AE-specific APIs are not migrated.

EcoEnchants API references: [official source](https://github.com/Auxilor/EcoEnchants), [published API repository](https://repo.auxilor.io/repository/maven-public/com/willfp/EcoEnchants/), [overview](https://hub.auxilor.io/wiki/ecoenchants/ecoenchants). Server setup: [Paper project setup](https://docs.papermc.io/paper/dev/project-setup/).
