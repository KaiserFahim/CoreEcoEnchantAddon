package io.github.coreeco.addon;

import io.github.coreeco.addon.api.AddonItemApplyEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class ItemActions {
    public record Result(ItemStack target, List<ItemStack> rewards, boolean consume, String message) { }
    private record Rename(int slot, ItemStack expected, long expires) { }
    private final CoreEcoEnchantAddon plugin;
    private final Map<UUID, Rename> renames = new ConcurrentHashMap<>();
    ItemActions(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    public Result apply(Player player, ItemStack source, ItemStack original, int slot) {
        ItemType type = ItemType.parse(ItemData.string(source, "type", "")).orElse(null);
        if (!plugin.usable(player, type)) throw new IllegalArgumentException("This item cannot be used here, is disabled, or you lack permission");
        if (!ItemData.exists(original) || original.getAmount() != 1 || ItemData.special(original)) throw new IllegalArgumentException("Apply to one equipment item or one enchantment book at a time");
        AddonItemApplyEvent event = new AddonItemApplyEvent(player, source, original, type);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) throw new IllegalArgumentException("Another plugin prevented this application");
        ItemStack target = original.clone();
        if (type == null) return applyBook(player, source, target);
        if (!plugin.equipment().validTarget(type, target)) throw new IllegalArgumentException("This item cannot be applied to that material");
        Result result = switch (type) {
            case WHITESCROLL -> mark(target, "white", "White Scroll protection applied.");
            case HOLYWHITESCROLL -> mark(target, "holy", "Holy White Scroll protection applied.");
            case BLOCKTRAK, STATTRAK, MOBTRAK -> {
                Result marked = mark(target, type.id(), "Tracker applied.");
                plugin.equipment().identify(target);
                yield marked;
            }
            case SLOTINCREASER -> slotIncrease(source, target);
            case ORB -> orb(source, target);
            case BLACKSCROLL -> extract(source, target, player);
            case MAGIC -> dust(source, target);
            case RANDOMIZER -> randomize(source, target);
            case TRANSMOG -> {
                if (plugin.enchantments(target).isEmpty()) throw new IllegalArgumentException("The item has no enchantments to organize");
                if (ItemData.flag(target, "transmog")) throw new IllegalArgumentException("This item already has Transmog applied");
                plugin.equipment().transmog(target);
                yield done(target, "Enchantments organized by rarity.");
            }
            case RENAMETAG -> {
                renames.put(player.getUniqueId(), new Rename(slot, original.clone(), System.currentTimeMillis() + 120_000));
                yield new Result(original, List.of(), false, "Type /ceea rename <new name>, or send the new name in chat. Use /ceea cancel to cancel. Keep the tag in your inventory.");
            }
            case SECRET -> throw new IllegalArgumentException("Hold this item and right-click to open it");
            case MYSTERY -> throw new IllegalArgumentException("Mystery Dust is the unusable result of opening Secret Dust");
        };
        if (result.target() != null) plugin.equipment().refresh(result.target());
        return result;
    }
    private Result mark(ItemStack target, String flag, String message) {
        if (ItemData.flag(target, flag)) throw new IllegalArgumentException("This enhancement is already applied");
        ItemData.setInteger(target, flag, 1);
        plugin.equipment().identify(target);
        return done(target, message);
    }
    private Result slotIncrease(ItemStack source, ItemStack target) {
        if (!plugin.settings().main().getBoolean("slots.enabled", true)) throw new IllegalArgumentException("Slot limits are disabled");
        int capacity = plugin.equipment().capacity(target);
        int used = ItemData.integer(target, "increaser-uses", 0);
        int limit = plugin.settings().main().getInt("slots.max-increaser-uses", 10);
        if (used >= limit) throw new IllegalArgumentException("This item reached its slot increaser use limit");
        var group = plugin.settings().groupConfig(ItemData.string(source, "group", ""));
        int next = Rules.expandedCapacity(capacity, group.getInt("slot-add", 1), plugin.settings().main().getInt("slots.maximum", 15));
        if (next <= capacity) throw new IllegalArgumentException("This item already has the maximum slots");
        if (!Rules.roll(group.getDouble("slot-success", 100), plugin.random())) return done(target, "Slot increase failed; the increaser was consumed.");
        ItemData.setInteger(target, "capacity", next);
        ItemData.setInteger(target, "increaser-uses", used + 1);
        return done(target, "Enchantment slot capacity increased to " + next + ".");
    }
    private Result orb(ItemStack source, ItemStack target) {
        if (!plugin.settings().main().getBoolean("slots.enabled", true)) throw new IllegalArgumentException("Slot limits are disabled");
        if (!plugin.equipment().matches(target, ItemData.string(source, "target", "ARMOR"))) throw new IllegalArgumentException("Wrong equipment type for this orb");
        int maximum = plugin.settings().main().getInt("slots.maximum", 15);
        int capacity = Math.min(maximum, ItemData.integer(source, "capacity", 10));
        if (capacity <= plugin.equipment().capacity(target)) throw new IllegalArgumentException("The orb would not increase this item's slot capacity");
        int uses = ItemData.integer(target, "orb-uses", 0);
        if (uses >= plugin.settings().item(ItemType.ORB).getInt("max-uses", 5)) throw new IllegalArgumentException("This item reached its orb use limit");
        if (!Rules.roll(ItemData.integer(source, "success", 100), plugin.random())) return done(target, "The orb failed and was consumed.");
        ItemData.setInteger(target, "capacity", capacity);
        ItemData.setInteger(target, "orb-uses", uses + 1);
        return done(target, "Orb set the enchantment capacity to " + capacity + ".");
    }
    private Result extract(ItemStack source, ItemStack target, Player player) {
        var entries = new ArrayList<>(plugin.ecoEnchantments(target).entrySet());
        List<String> excluded = plugin.settings().item(ItemType.BLACKSCROLL).getStringList("excluded-enchantments");
        entries.removeIf(entry -> excluded.contains(entry.getKey().getKey().getKey()) || excluded.contains(entry.getKey().getKey().toString()));
        if (entries.isEmpty()) throw new IllegalArgumentException("There are no extractable EcoEnchants enchantments");
        var enchant = entries.get(plugin.random().nextInt(entries.size()));
        int success = ItemData.integer(source, "success", -1);
        if (success < 0) success = plugin.settings().range("books.success", plugin.random());
        ItemStack book = plugin.factory().book(plugin.bridge().descriptor(enchant.getKey()), enchant.getValue(), success,
                plugin.settings().range("books.destroy", plugin.random()));
        if (!InventoryOps.canFit(player, List.of(book))) throw new IllegalArgumentException("Make inventory space for the extracted book first");
        target.removeEnchantment(enchant.getKey());
        return new Result(target, List.of(book), true, "An EcoEnchants enchantment was extracted into a book.");
    }
    private void checkBook(ItemStack target, ItemStack source) {
        var enchants = plugin.ecoEnchantments(target);
        if (target.getType() != Material.ENCHANTED_BOOK || enchants.size() != 1 || plugin.enchantments(target).size() != 1) throw new IllegalArgumentException("Use one book containing exactly one EcoEnchants enchantment");
        String group = plugin.bridge().groupOf(enchants.keySet().iterator().next());
        if (!group.equalsIgnoreCase(ItemData.string(source, "group", ""))) throw new IllegalArgumentException("The dust or scroll group must match the book's group");
        if (!ItemData.book(target)) {
            ItemData.setString(target, "type", "enchantbook");
            ItemData.setString(target, "group", group);
            ItemData.setInteger(target, "success", plugin.settings().range("books.success", plugin.random()));
            ItemData.setInteger(target, "destroy", plugin.settings().range("books.destroy", plugin.random()));
        }
    }
    private Result dust(ItemStack source, ItemStack target) {
        checkBook(target, source);
        int percent = ItemData.integer(source, "percent", 0);
        int before = ItemData.integer(target, "success", 100);
        if (before >= 100 || percent < 1) throw new IllegalArgumentException("This book cannot gain any more success chance");
        ItemData.setInteger(target, "success", Rules.percent(before + percent));
        if (plugin.settings().item(ItemType.MAGIC).getBoolean("lower-destroy", true)) ItemData.setInteger(target, "destroy", Rules.percent(ItemData.integer(target, "destroy", 0) - percent));
        plugin.factory().refreshBook(target);
        return done(target, "Book success chance increased.");
    }
    private Result randomize(ItemStack source, ItemStack target) {
        checkBook(target, source);
        ItemData.setInteger(target, "success", plugin.settings().range("books.success", plugin.random()));
        ItemData.setInteger(target, "destroy", plugin.settings().range("books.destroy", plugin.random()));
        plugin.factory().refreshBook(target);
        return done(target, "Book success and destroy chances rerolled.");
    }
    private Result applyBook(Player player, ItemStack source, ItemStack target) {
        if (!plugin.settings().main().getBoolean("books.enabled", true)) throw new IllegalArgumentException("Addon books are disabled");
        if (!plugin.equipment().matches(target, "ALL")) throw new IllegalArgumentException("Apply books to equipment");
        var entries = plugin.enchantments(source);
        if (entries.size() != 1 || !plugin.bridge().isEco(entries.keySet().iterator().next())) throw new IllegalArgumentException("Only single-enchantment EcoEnchants books can be applied here");
        var entry = entries.entrySet().iterator().next();
        Enchantment enchant = entry.getKey();
        var descriptor = plugin.bridge().descriptor(enchant);
        if (entry.getValue() > descriptor.maximum() || entry.getValue() < 1) throw new IllegalArgumentException("Invalid enchantment level");
        int current = target.getEnchantmentLevel(enchant);
        int next = Rules.mergeLevel(current, entry.getValue(), descriptor.maximum());
        if (next <= current) throw new IllegalArgumentException("That book would not upgrade this item");
        if (!plugin.bridge().canApply(enchant, target)) throw new IllegalArgumentException("EcoEnchants rejected this item's target, conflicts, requirements or type limit");
        ItemStack proposed = target.clone();
        proposed.addUnsafeEnchantment(enchant, next);
        if (plugin.settings().main().getBoolean("slots.enabled", true) && !player.hasPermission("coreeco.bypass.slots")
                && !Rules.allowsCount(plugin.equipment().used(target), plugin.equipment().used(proposed), plugin.equipment().capacity(target))) throw new IllegalArgumentException("No free enchantment slots; apply a Slot Increaser or Orb first");
        int success = ItemData.book(source) ? ItemData.integer(source, "success", 100) : plugin.settings().range("books.success", plugin.random());
        int destroy = ItemData.book(source) ? ItemData.integer(source, "destroy", 0) : plugin.settings().range("books.destroy", plugin.random());
        if (!plugin.settings().main().getBoolean("books.chances", true) || Rules.roll(success, plugin.random())) {
            plugin.equipment().refresh(proposed);
            return done(proposed, "Enchantment applied successfully.");
        }
        boolean protectedItem = ItemData.flag(target, "white");
        if (protectedItem && (plugin.settings().item(ItemType.WHITESCROLL) == null || plugin.settings().item(ItemType.WHITESCROLL).getBoolean("consume-on-failure", true))) plugin.equipment().strip(target, "white");
        if (plugin.settings().main().getBoolean("books.destroy-on-failure", true) && Rules.roll(destroy, plugin.random()) && !protectedItem) return done(null, "The enchantment failed and destroyed the equipment.");
        return done(target, protectedItem ? "The enchantment failed. White Scroll protection saved your equipment." : "The enchantment failed; the book was consumed.");
    }
    public ItemStack open(ItemStack source) {
        ItemType type = ItemType.parse(ItemData.string(source, "type", "")).orElseThrow();
        String group = ItemData.string(source, "group", plugin.settings().group(null));
        if (type == ItemType.SECRET) {
            var config = plugin.settings().item(ItemType.SECRET);
            boolean magic = plugin.settings().enabled(ItemType.MAGIC), mystery = plugin.settings().enabled(ItemType.MYSTERY);
            if (!magic && !mystery) throw new IllegalArgumentException("All Secret Dust outcomes are disabled");
            if (!magic) return plugin.factory().create(ItemType.MYSTERY, 1);
            if (!mystery) return plugin.factory().create(ItemType.MAGIC, 1, group);
            return Rules.roll(config.getDouble("magic-chance", 50), plugin.random())
                    ? plugin.factory().create(ItemType.MAGIC, 1, group) : plugin.factory().create(ItemType.MYSTERY, 1);
        }
        throw new IllegalArgumentException("This item cannot be opened");
    }
    public boolean awaitingName(Player player) { return renames.containsKey(player.getUniqueId()); }
    public void cancelRename(Player player) { renames.remove(player.getUniqueId()); }
    public void clearRenames() { renames.clear(); }
    public void expireRenames() { renames.values().removeIf(rename -> rename.expires() < System.currentTimeMillis()); }
    public void rename(Player player, String name) {
        Rename pending = renames.get(player.getUniqueId());
        if (pending == null || pending.expires() < System.currentTimeMillis()) throw new IllegalArgumentException("Drag an Item NameTag onto the item first");
        if (!plugin.usable(player, ItemType.RENAMETAG)) throw new IllegalArgumentException("Item renaming is unavailable here");
        ItemStack original = player.getInventory().getItem(pending.slot());
        if (!Objects.equals(original, pending.expected())) throw new IllegalArgumentException("The target item moved or changed. Apply the tag again");
        var config = plugin.settings().item(ItemType.RENAMETAG);
        String plain = name.replaceAll("(?i)[&§][0-9A-FK-ORX]", "").trim();
        if (plain.isBlank() || plain.codePointCount(0, plain.length()) > config.getInt("max-length", 48) || name.codePoints().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("Item name is empty, contains control characters, or is too long");
        for (String blocked : config.getStringList("word-blacklist")) if (!blocked.isBlank() && plain.toLowerCase(Locale.ROOT).contains(blocked.toLowerCase(Locale.ROOT))) throw new IllegalArgumentException("That name contains a blocked word");
        boolean colored = config.getBoolean("colors", true) && player.hasPermission("coreeco.rename.colors");
        String processed = colored ? name.replace('§', '&') : plain;
        if (!config.getBoolean("formatting", false)) processed = processed.replaceAll("(?i)&[K-OR]", "");
        Component component = LegacyComponentSerializer.legacyAmpersand().deserialize(processed);
        ItemStack tag = player.getItemOnCursor();
        int tagSlot = -1;
        if (!ItemData.string(tag, "type", "").equals("renametag")) {
            tag = null;
            for (int i = 0; i < player.getInventory().getStorageContents().length; i++) {
                if (ItemData.string(player.getInventory().getItem(i), "type", "").equals("renametag")) { tag = player.getInventory().getItem(i); tagSlot = i; break; }
            }
        }
        if (tag == null) throw new IllegalArgumentException("Keep the NameTag in your inventory until renaming finishes");
        AddonItemApplyEvent event = new AddonItemApplyEvent(player, tag, original, ItemType.RENAMETAG);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) throw new IllegalArgumentException("Another plugin prevented renaming");
        ItemStack target = original.clone();
        ItemData.edit(target, meta -> meta.customName(component));
        if (ItemData.flag(target, "transmog")) ItemData.setString(target, "original-name", GsonComponentSerializer.gson().serialize(component));
        plugin.equipment().refresh(target);
        ItemStack remainder = tag.clone();
        remainder.setAmount(remainder.getAmount() - 1);
        player.getInventory().setItem(pending.slot(), target);
        if (tagSlot < 0) player.setItemOnCursor(remainder); else player.getInventory().setItem(tagSlot, remainder);
        renames.remove(player.getUniqueId());
        Text.send(plugin, player, "renamed");
    }
    private static Result done(ItemStack item, String message) { return new Result(item, List.of(), true, message); }
}
