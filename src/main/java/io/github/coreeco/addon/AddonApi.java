package io.github.coreeco.addon;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.List;

/** Obtain via Bukkit.getServicesManager().load(AddonApi.class). Call on the server thread. */
public final class AddonApi {
    private final CoreEcoEnchantAddon plugin;
    AddonApi(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    private static void sync() { if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Use the server thread"); }
    public ItemStack createItem(String specification) { sync(); return plugin.factory().create(specification); }
    /** No item is dropped or partially delivered if inventory space is insufficient. */
    public boolean giveItem(Player player, String specification) { sync(); return InventoryOps.give(player, List.of(createItem(specification))); }
    public int getSlotCapacity(ItemStack item) { sync(); return plugin.equipment().capacity(item); }
    public int getUsedSlots(ItemStack item) { sync(); return plugin.equipment().used(item); }
    public boolean isAddonItem(ItemStack item) { return ItemData.special(item) || ItemData.book(item); }
}
