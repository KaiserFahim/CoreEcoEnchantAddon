# Verification and staging

Release **1.2.0** passed **60 automated tests** using JDK 25, the actual Paper 26.2 API and MockBukkit 26.2. Tests execute real addon code while mocking EcoEnchants API responses. Coverage includes inventory transactions, all 14 item types, failure/protection behavior, native book preservation, villager profession filtering, item probability controls, permission defaults/grants, shop disable, atomic reload validation and backup/migration of obsolete voucher config.

A separate localhost Paper **26.2 build 134** server ran the supplied **eco 2026.37** and **EcoEnchants 2026.37** JARs. The addon detected **81 enchantments** and passed **40 live backend checks**. Copies of the supplied EcoEnchants configuration were used, with native villager/loot generation enabled and book multipliers increased for deterministic test rolls. Addon item obtaining was also enabled with guaranteed test rules. Production/source configuration files were not modified.

The live tests dispatched synthetic events through the real plugin manager, running both plugins' handlers. EcoEnchants generated native books in chest loot while addon items were appended; a real librarian entity retained its native book trade and acquired a special item in a separate non-book slot. Toolsmith, weaponsmith and armorer rule defaults produced items. Reload preserved both existing librarian offers. Item application, extraction, dust, slots, permissions and shop-disable checks also passed. The exact delivered JAR is the JAR used by that test server. See LIVE-TEST-REPORT.txt for individual results. The local server was stopped after verification.

The harness used a permission-backed synthetic player and synthetic events. It did not connect a Minecraft client or exercise client packets, visible menus/lore, real interactive enchanting/fishing, or third-party economy/claim/death plugins. EcoSkills/EcoJobs/EcoPets-dependent enchants were skipped by EcoEnchants because those optional plugins were not supplied. Paper/OSHI emitted Windows performance-counter warnings independently of addon startup/tests.

Run `mvn clean verify` to rebuild. Artifact hashes and final results are recorded in BUILD-REPORT.txt. Before production use, check these interactions with a real client on staging:

1. Grant `coreeco.player` or shop-only `coreeco.player.shop`; confirm an ungranted non-operator is denied. Shop-only must not grant item use or administration.
2. Give each special item, open Secret Dust and test drag/drop, full inventory, rapid clicks, moved targets, invalid renames and disconnects. Confirm source/target changes cancel without consumption.
3. Obtain native EcoEnchants books and use dust/randomizers/extraction on disposable equipment. Check visible chances, White Scroll protection and failure behavior. Book generation stays with EcoEnchants; there is no addon givebook command or random-book voucher.
4. Test capacity limits and equal-level upgrades in drag/drop, native equipment enchanting and anvils. Ordinary enchanting-table books must remain native, and special consumables must not be enchantable.
5. Check Transmog display, third-party lore retention, restored names and enchantment flags when stripped.
6. Test trackers on cancelled/allowed block breaks, melee/projectile kills and weapon switching.
7. Test Holy White Scroll with ordinary death, keepInventory, logout before respawn and installed grave/Soulbound plugins; protected equipment must be retained exactly once.
8. Test enabled shop currencies, insufficient funds, full inventory and a working Vault economy provider if money is enabled. Disable the shop and reload; existing addon menus must close and purchases must stop.
9. Enable both EcoEnchants and addon villager/loot sources. Test new native book offers and newly acquired non-book item offers. Verify books remain, profession restrictions apply, and restocking/opening/reloading retains offers. New levels may acquire additional rolled offers; different villagers may legitimately roll duplicate items.
10. Verify pass-through 100, multiplier zero, caps, reduction, world filters, disabled items, mob-player attribution and loot table filters. Existing chest contents and acquired trades are intentionally not retroactively rewritten.
11. Back up customized configs when upgrading; confirm retired voucher entries are removed with .pre-1.2.0.bak backups. Old book-generation.yml must be ignored. To adopt new profession defaults, copy the supplied obtaining.yml after backing up yours; custom existing rules are preserved automatically.
12. Test external crate/quest/shop commands and their retry/refund behavior on full inventories.

Standard Paper's main-thread scheduler is targeted. Folia support is not declared. Other server releases/forks require separate verification.
