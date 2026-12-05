package io.github.coreeco.addon;

import org.bukkit.Bukkit;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;

public final class GameplayListener implements Listener {
    private final CoreEcoEnchantAddon plugin;
    GameplayListener(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mine(BlockBreakEvent event) {
        var player = event.getPlayer();
        if (!plugin.settings().worldAllowed(player.getWorld().getName(), null) || player.getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (ItemData.flag(tool, "blocktrak")) increment(player, tool, "blocktrak");
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void projectile(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player player)) return;
        var item = player.getInventory().getItemInMainHand();
        String identity = ItemData.string(item, "equipment-id", "");
        if (!identity.isBlank()) event.getEntity().getPersistentDataContainer().set(ItemData.key("weapon-id"), PersistentDataType.STRING, identity);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void shoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        // Bow/crossbow events expose the actual bow, including one held in the offhand.
        String id = ItemData.string(event.getBow(), "equipment-id", "");
        if (id.isBlank()) event.getProjectile().getPersistentDataContainer().remove(ItemData.key("weapon-id"));
        else event.getProjectile().getPersistentDataContainer().set(ItemData.key("weapon-id"), PersistentDataType.STRING, id);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void kill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !plugin.settings().worldAllowed(killer.getWorld().getName(), null) || killer.getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        if (event.getEntity() instanceof Player victim && victim.getUniqueId().equals(killer.getUniqueId())) return;
        ItemStack weapon = killer.getInventory().getItemInMainHand();
        Entity direct = event.getDamageSource().getDirectEntity();
        if (direct instanceof Projectile projectile) {
            String id = projectile.getPersistentDataContainer().get(ItemData.key("weapon-id"), PersistentDataType.STRING);
            if (id == null) return;
            weapon = find(killer, id);
            if (weapon == null) return; // Never credit the weapon currently held after swapping.
        }
        String tracker = event.getEntity() instanceof Player ? "stattrak" : "mobtrak";
        if (ItemData.flag(weapon, tracker)) increment(killer, weapon, tracker);
    }
    private ItemStack find(Player player, String id) {
        for (ItemStack item : player.getInventory().getContents()) if (id.equals(ItemData.string(item, "equipment-id", ""))) return item;
        return null;
    }
    private void increment(Player owner, ItemStack item, String tracker) {
        long count = ItemData.number(item, tracker + "-count", 0);
        ItemData.setNumber(item, tracker + "-count", count == Long.MAX_VALUE ? count : count + 1);
        plugin.equipment().refresh(item);
        // CraftItemStack mirrors update the backing inventory; explicitly set by identity as well.
        String id = ItemData.string(item, "equipment-id", "");
        for (int slot = 0; slot < owner.getInventory().getSize(); slot++) if (id.equals(ItemData.string(owner.getInventory().getItem(slot), "equipment-id", ""))) {
            owner.getInventory().setItem(slot, item); break;
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protect(PlayerDeathEvent event) {
        if (event.getKeepInventory() || !plugin.settings().worldAllowed(event.getPlayer().getWorld().getName(), null)) return;
        List<ItemStack> alreadyKept = new ArrayList<>(event.getItemsToKeep());
        Iterator<ItemStack> drops = event.getDrops().iterator();
        while (drops.hasNext()) {
            ItemStack item = drops.next();
            if (!ItemData.flag(item, "holy")) continue;
            // Cooperate with EcoEnchants Soulbound and other death plugins that already kept the item.
            int matched = alreadyKept.indexOf(item);
            if (matched >= 0) { alreadyKept.remove(matched); drops.remove(); continue; }
            ItemStack saved = item.clone();
            if (plugin.settings().item(ItemType.HOLYWHITESCROLL) == null || plugin.settings().item(ItemType.HOLYWHITESCROLL).getBoolean("consume-on-death", true)) plugin.equipment().strip(saved, "holy");
            event.getItemsToKeep().add(saved); // Paper owns restoration, including disconnect-before-respawn.
            drops.remove(); // Paper's API requires removing kept items from drops to avoid duplication.
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void enchanting(EnchantItemEvent event) {
        if (ItemData.special(event.getItem()) || ItemData.book(event.getItem())) { event.setCancelled(true); return; }
        // EcoEnchants owns ordinary book generation; do not filter or replace its book result.
        if (event.getItem().getType() == org.bukkit.Material.BOOK || event.getItem().getType() == org.bukkit.Material.ENCHANTED_BOOK) return;
        if (!plugin.settings().enabled() || !plugin.settings().main().getBoolean("slots.enabled", true) || event.getEnchanter().hasPermission("coreeco.bypass.slots")) return;
        int before = plugin.equipment().used(event.getItem());
        int count = before;
        boolean vanilla = plugin.settings().main().getBoolean("slots.count-vanilla", false);
        int limit = Math.max(before, plugin.equipment().capacity(event.getItem()));
        var iterator = event.getEnchantsToAdd().entrySet().iterator();
        while (iterator.hasNext()) {
            var addition = iterator.next();
            if (!vanilla && !plugin.bridge().isEco(addition.getKey())) continue;
            if (plugin.enchantments(event.getItem()).containsKey(addition.getKey())) continue;
            if (count >= limit) iterator.remove(); else count++;
        }
        if (event.getEnchantsToAdd().isEmpty()) event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> plugin.equipment().refresh(event.getItem()));
    }
}
