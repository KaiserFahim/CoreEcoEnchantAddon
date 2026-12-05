package io.github.coreeco.addon;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import java.util.function.Consumer;

public final class ItemData {
    private ItemData() { }
    public static NamespacedKey key(String name) { return new NamespacedKey("coreecoenchantaddon", name); }
    public static boolean exists(ItemStack item) { return item != null && !item.getType().isAir(); }
    public static String string(ItemStack item, String key, String fallback) {
        if (!exists(item) || !item.hasItemMeta()) return fallback;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(key(key), PersistentDataType.STRING, fallback);
    }
    public static int integer(ItemStack item, String key, int fallback) {
        if (!exists(item) || !item.hasItemMeta()) return fallback;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(key(key), PersistentDataType.INTEGER, fallback);
    }
    public static long number(ItemStack item, String key, long fallback) {
        if (!exists(item) || !item.hasItemMeta()) return fallback;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(key(key), PersistentDataType.LONG, fallback);
    }
    public static boolean flag(ItemStack item, String key) { return integer(item, key, 0) == 1; }
    public static void setString(ItemStack item, String key, String value) { edit(item, meta -> meta.getPersistentDataContainer().set(key(key), PersistentDataType.STRING, value)); }
    public static void setInteger(ItemStack item, String key, int value) { edit(item, meta -> meta.getPersistentDataContainer().set(key(key), PersistentDataType.INTEGER, value)); }
    public static void setNumber(ItemStack item, String key, long value) { edit(item, meta -> meta.getPersistentDataContainer().set(key(key), PersistentDataType.LONG, value)); }
    public static void remove(ItemStack item, String key) { edit(item, meta -> meta.getPersistentDataContainer().remove(key(key))); }
    public static void edit(ItemStack item, Consumer<ItemMeta> consumer) {
        var meta = item.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item has no metadata");
        consumer.accept(meta);
        item.setItemMeta(meta);
    }
    public static boolean special(ItemStack item) {
        String type = string(item, "type", "");
        return ItemType.parse(type).isPresent() || type.equals("randomenchantmentbook"); // Retired vouchers stay inert/protected and purgeable.
    }
    public static boolean book(ItemStack item) { return string(item, "type", "").equals("enchantbook"); }
}
