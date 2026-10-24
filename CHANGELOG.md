# Changes

## 1.2.0

- Remove automatic addon book generation, native-source overlap guards, random-book vouchers, shop book entries and the givebook/createBook command/service helper. EcoEnchants owns natural book generation.
- Keep Black Scroll extraction, dust/randomizer edits, book application chances, scrolls, slots and trackers.
- Allow native EcoEnchants sources and addon item sources together. Append item loot without replacing books or vanilla loot.
- Protect villager book buying/selling offers, existing addon offers and Eco-enchanted equipment. Only eligible newly acquired non-book offers can become item trades.
- Add shuffled item probability controls: pass-through chance, item multiplier, reduction and caps. No opening/restocking/reload rerolls.
- Supply librarian, toolsmith, weaponsmith and armorer defaults with configurable per-rule prices, chances, worlds and professions.
- Back up and retire obsolete voucher configuration while preserving other custom values. Ignore obsolete book-generation.yml files.
- Verify 60 automated tests and 40 backend checks on live Paper 26.2 with supplied eco/EcoEnchants 2026.37; both native and addon villager/loot sources were enabled for coexistence checks.

## 1.1.1

- Rename the shop access permission to `coreeco.player.shop`, including both opening and purchase checks.
- Include command access in the shop permission so granting it alone enables `/ceea shop`. Keep item use and administration separate.
- Retain shop access in the `coreeco.player` bundle. All normal player permissions remain denied by default.

## 1.1.0

- Deny player use, command and shop permissions by default. Add the opt-in `coreeco.player` bundle; administration stays operator-only by default.
- Add `book-generation.yml` for Eco-style villager, loot, fishing and enchanting-table chance books, using actual EcoEnchants rarity and obtaining rules.
- Add pass-through, multiplier, reduction, cap, blacklist and rarity override controls; avoid overlapping native generators by default.
- Support the supplied EcoEnchants 2026.37 `canEnchantItem(ItemStack, Collection)` API.
- Refuse purchases when the shop is disabled, including stale windows. `/ceea reload` reloads all seven configuration files and closes addon shop windows.
- Verify with 55 automated tests and 42 backend checks on live Paper 26.2 using the supplied dependency JARs/configuration.

## 1.0.0

- Initial special-item, shop, obtaining and administration implementation.
