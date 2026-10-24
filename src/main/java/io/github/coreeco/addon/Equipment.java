package io.github.coreeco.addon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public final class Equipment {
    public static final String MANAGED = "coreeco:managed";
    private final CoreEcoEnchantAddon plugin;
    Equipment(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    public int used(ItemStack item) {
        return plugin.settings().main().getBoolean("slots.count-vanilla", false) ? plugin.enchantments(item).size() : plugin.ecoEnchantments(item).size();
    }
    public int capacity(ItemStack item) {
        return Math.min(plugin.settings().main().getInt("slots.maximum", 15), Math.max(plugin.settings().main().getInt("slots.base", 5), ItemData.integer(item, "capacity", 0)));
    }
    public boolean hasState(ItemStack item) {
        return ItemData.flag(item, "white") || ItemData.flag(item, "holy") || ItemData.flag(item, "transmog")
                || ItemData.integer(item, "capacity", 0) > 0 || ItemData.flag(item, "blocktrak") || ItemData.flag(item, "stattrak") || ItemData.flag(item, "mobtrak");
    }
    public boolean matches(ItemStack item, String kind) {
        if (!ItemData.exists(item)) return false;
        String name = item.getType().name();
        boolean armor = name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE") || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS") || name.equals("ELYTRA");
        boolean tool = name.endsWith("_PICKAXE") || name.endsWith("_AXE") || name.endsWith("_SHOVEL") || name.endsWith("_HOE") || name.equals("SHEARS") || name.equals("FISHING_ROD") || name.equals("BRUSH");
        boolean weapon = name.endsWith("_SWORD") || name.endsWith("_AXE") || name.endsWith("_SPEAR") || Set.of("BOW", "CROSSBOW", "TRIDENT", "MACE").contains(name);
        return switch (kind.toUpperCase(Locale.ROOT)) {
            case "ALL", "EQUIPMENT" -> armor || tool || weapon || name.equals("SHIELD");
            case "ARMOR" -> armor;
            case "WEAPON" -> weapon;
            case "TOOL" -> tool;
            case "BOOK" -> item.getType() == Material.ENCHANTED_BOOK;
            default -> name.equalsIgnoreCase(kind);
        };
    }
    public boolean validTarget(ItemType type, ItemStack target) {
        var config = plugin.settings().item(type);
        if (config == null) return false;
        List<String> allowed = config.getStringList("targets");
        return (allowed.isEmpty() ? matches(target, "ALL") : allowed.stream().anyMatch(kind -> matches(target, kind)))
                && config.getStringList("material-blacklist").stream().noneMatch(kind -> kind.equalsIgnoreCase(target.getType().name()));
    }
    public void identify(ItemStack item) {
        if (ItemData.string(item, "equipment-id", "").isBlank()) ItemData.setString(item, "equipment-id", UUID.randomUUID().toString());
    }
    public void refresh(ItemStack item) {
        if (!ItemData.exists(item) || !hasState(item)) return;
        var meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
        lore.removeIf(line -> MANAGED.equals(line.insertion()));
        if (ItemData.flag(item, "transmog")) {
            Map<org.bukkit.enchantments.Enchantment, Integer> enchants = plugin.enchantments(item);
            List<String> groups = plugin.settings().main().getStringList("transmog.group-order");
            var sorted = enchants.entrySet().stream().sorted(Comparator
                    .comparingInt((Map.Entry<org.bukkit.enchantments.Enchantment, Integer> entry) -> {
                        if (!plugin.bridge().isEco(entry.getKey())) return -1;
                        String rarity = plugin.bridge().descriptor(entry.getKey()).rarity();
                        for (int i = 0; i < groups.size(); i++) {
                            var group = plugin.settings().file("groups").getConfigurationSection("groups." + groups.get(i));
                            if (group != null && group.getStringList("rarities").stream().anyMatch(r -> r.equalsIgnoreCase(rarity))) return i;
                        }
                        return groups.size();
                    }).thenComparing(entry -> entry.getKey().getKey().toString())).toList();
            for (var enchant : sorted) lore.add(plugin.bridge().display(enchant.getKey(), enchant.getValue()).insertion(MANAGED));
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS); // EcoEnchants honors the original HIDE_ENCHANTS state.
            if (plugin.settings().main().getBoolean("transmog.name-count", true)) {
                String stored = ItemData.string(item, "original-name", "");
                Component name = stored.isEmpty() ? Component.translatable(item.translationKey()) : GsonComponentSerializer.gson().deserialize(stored);
                meta.customName(name.append(Text.color(" &7[" + enchants.size() + "]")));
            }
        }
        if (ItemData.flag(item, "white")) lore.add(line("white", "&fProtected from enchantment failure"));
        if (ItemData.flag(item, "holy")) lore.add(line("holy", "&6Protected on death"));
        if (ItemData.integer(item, "capacity", 0) > 0 || ItemData.flag(item, "transmog")) {
            String format = plugin.settings().main().getString("display.slots", "&7Enchantment slots: &f%used%/%capacity%");
            lore.add(Text.color(format.replace("%used%", String.valueOf(used(item))).replace("%capacity%", String.valueOf(capacity(item)))).insertion(MANAGED));
        }
        for (String tracker : List.of("blocktrak", "stattrak", "mobtrak")) if (ItemData.flag(item, tracker)) {
            String format = plugin.settings().main().getString("display." + tracker, "&7" + tracker + ": &f%count%");
            lore.add(Text.color(format.replace("%count%", String.valueOf(ItemData.number(item, tracker + "-count", 0)))).insertion(MANAGED));
        }
        meta.lore(lore.isEmpty() ? null : lore);
        item.setItemMeta(meta);
    }
    private Component line(String key, String fallback) { return Text.color(plugin.settings().main().getString("display." + key, fallback)).insertion(MANAGED); }
    public void transmog(ItemStack item) {
        if (!ItemData.flag(item, "transmog")) {
            Component name = item.getItemMeta().customName();
            ItemData.setString(item, "original-name", name == null ? "" : GsonComponentSerializer.gson().serialize(name));
            ItemData.setInteger(item, "original-hide", item.getItemMeta().hasItemFlag(ItemFlag.HIDE_ENCHANTS) ? 1 : 0);
        }
        ItemData.setInteger(item, "transmog", 1);
        refresh(item);
    }
    public void strip(ItemStack item, String feature) {
        if (feature.equals("transmog")) {
            String name = ItemData.string(item, "original-name", "");
            int hidden = ItemData.integer(item, "original-hide", 0);
            ItemData.edit(item, meta -> {
                meta.customName(name.isEmpty() ? null : GsonComponentSerializer.gson().deserialize(name));
                if (hidden == 0) meta.removeItemFlags(ItemFlag.HIDE_ENCHANTS);
            });
            ItemData.remove(item, "original-name");
            ItemData.remove(item, "original-hide");
        }
        ItemData.remove(item, feature);
        var meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
        lore.removeIf(line -> MANAGED.equals(line.insertion()));
        meta.lore(lore.isEmpty() ? null : lore);
        item.setItemMeta(meta);
        refresh(item);
    }
}
