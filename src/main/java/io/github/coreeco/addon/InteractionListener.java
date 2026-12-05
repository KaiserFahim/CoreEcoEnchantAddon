package io.github.coreeco.addon;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import java.util.*;

public final class InteractionListener implements Listener {
    private final CoreEcoEnchantAddon plugin;
    private final Set<UUID> pending = new HashSet<>();
    InteractionListener(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    private boolean ecoBook(ItemStack item) { return ItemData.exists(item) && item.getItemMeta() instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta && !plugin.ecoEnchantments(item).isEmpty(); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void apply(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof org.bukkit.entity.Player player)) return;
        ItemStack cursor = event.getCursor();
        boolean handledBook = ItemData.book(cursor) || (nativeBooksControlled() && plugin.settings().main().getBoolean("books.handle-native-drag", true) && ecoBook(cursor));
        if (!ItemData.special(cursor) && !handledBook) return;
        if (!ItemData.exists(event.getCurrentItem())) return; // Ordinary movement to an empty slot stays possible.
        if (event.getClickedInventory() != player.getInventory()) return;
        if (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT) return;
        // Do not treat two identical addon items as an application; permit normal stacking.
        if (cursor.isSimilar(event.getCurrentItem())) return;
        event.setCancelled(true); // Runs before eco's native drag/drop handler.
        if (!pending.add(player.getUniqueId())) return;
        ItemStack expectedCursor = cursor.clone(), expectedTarget = event.getCurrentItem().clone();
        int slot = event.getSlot();
        InventoryView view = event.getView();
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                if (!player.isOnline() || !Objects.equals(player.getOpenInventory().getTopInventory(), view.getTopInventory()) || !Objects.equals(player.getItemOnCursor(), expectedCursor)
                        || !Objects.equals(player.getInventory().getItem(slot), expectedTarget)) return;
                var result = plugin.actions().apply(player, expectedCursor, expectedTarget, slot);
                // Public application-event listeners may themselves edit inventory contents.
                if (!Objects.equals(player.getItemOnCursor(), expectedCursor) || !Objects.equals(player.getInventory().getItem(slot), expectedTarget)) return;
                if (!InventoryOps.canFit(player, result.rewards())) throw new IllegalArgumentException("Make inventory space first");
                player.getInventory().setItem(slot, result.target());
                if (result.consume()) {
                    ItemStack remainder = expectedCursor.clone();
                    remainder.setAmount(remainder.getAmount() - 1);
                    player.setItemOnCursor(remainder);
                }
                if (!InventoryOps.give(player, result.rewards())) {
                    player.getInventory().setItem(slot, expectedTarget);
                    player.setItemOnCursor(expectedCursor);
                    throw new IllegalArgumentException("Inventory changed; application was rolled back");
                }
                Text.send(plugin, player, "result", "message", result.message());
            } catch (IllegalArgumentException ex) { Text.send(plugin, player, "error", "message", ex.getMessage()); }
            catch (Exception ex) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Item application failed", ex);
                Text.send(plugin, player, "error", "message", "Application failed; see the server log");
            } finally { pending.remove(player.getUniqueId()); }
        });
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void open(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !event.getAction().isRightClick()) return;
        var type = ItemType.parse(ItemData.string(event.getItem(), "type", ""));
        if (type.isEmpty()) return;
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        if (type.get() != ItemType.SECRET) return;
        var player = event.getPlayer();
        try {
            if (!plugin.usable(player, type.get())) throw new IllegalArgumentException("This item cannot be used here or is disabled");
            ItemStack source = event.getItem().clone();
            ItemStack reward = plugin.actions().open(source);
            if (!InventoryOps.canFit(player, List.of(reward))) throw new IllegalArgumentException("Make inventory space before opening this item");
            ItemStack remainder = source.clone();
            remainder.setAmount(remainder.getAmount() - 1);
            player.getInventory().setItemInMainHand(remainder);
            if (!InventoryOps.give(player, List.of(reward))) {
                player.getInventory().setItemInMainHand(source);
                throw new IllegalArgumentException("Inventory changed; the item was not consumed");
            }
            Text.send(plugin, player, "opened");
        } catch (IllegalArgumentException ex) { Text.send(plugin, player, "error", "message", ex.getMessage()); }
    }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void chat(AsyncChatEvent event) {
        if (!plugin.actions().awaitingName(event.getPlayer())) return;
        event.setCancelled(true);
        String name = Text.plain(event.message());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!event.getPlayer().isOnline()) return;
            try { plugin.actions().rename(event.getPlayer(), name); }
            catch (IllegalArgumentException ex) { Text.send(plugin, event.getPlayer(), "error", "message", ex.getMessage()); }
        });
    }
    @EventHandler public void quit(PlayerQuitEvent event) { plugin.actions().cancelRename(event.getPlayer()); pending.remove(event.getPlayer().getUniqueId()); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void place(BlockPlaceEvent event) { if (ItemData.special(event.getItemInHand())) event.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void craft(PrepareItemCraftEvent event) {
        for (ItemStack ingredient : event.getInventory().getMatrix()) if (ItemData.special(ingredient) || ItemData.book(ingredient)) {
            event.getInventory().setResult(null); return;
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void anvil(PrepareAnvilEvent event) {
        ItemStack left = event.getInventory().getItem(0), right = event.getInventory().getItem(1);
        if (ItemData.special(left) || ItemData.special(right) || ItemData.book(left) || ItemData.book(right)
                || (nativeBooksControlled() && !plugin.settings().main().getBoolean("books.allow-native-anvil", false) && (ecoBook(left) || ecoBook(right)))) {
            event.setResult(null); return;
        }
        ItemStack result = event.getResult();
        if (!ItemData.exists(result)) return;
        if (plugin.settings().enabled() && plugin.settings().main().getBoolean("slots.enabled", true)
                && !event.getView().getPlayer().hasPermission("coreeco.bypass.slots")
                && !Rules.allowsCount(plugin.equipment().used(left), plugin.equipment().used(result), plugin.equipment().capacity(left))) {
            event.setResult(null); return;
        }
        plugin.equipment().refresh(result);
        event.setResult(result);
    }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void takeAnvil(InventoryClickEvent event) {
        if (event.getInventory().getType() != InventoryType.ANVIL || event.getRawSlot() != 2) return;
        ItemStack left = event.getInventory().getItem(0), right = event.getInventory().getItem(1);
        if (ItemData.special(left) || ItemData.special(right) || ItemData.book(left) || ItemData.book(right)
                || (nativeBooksControlled() && !plugin.settings().main().getBoolean("books.allow-native-anvil", false) && (ecoBook(left) || ecoBook(right)))
                || (plugin.settings().enabled() && plugin.settings().main().getBoolean("slots.enabled", true)
                && !event.getWhoClicked().hasPermission("coreeco.bypass.slots")
                && !Rules.allowsCount(plugin.equipment().used(left), plugin.equipment().used(event.getCurrentItem()), plugin.equipment().capacity(left)))) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void smithing(PrepareSmithingEvent event) {
        for (int i = 0; i < 3; i++) if (ItemData.special(event.getInventory().getItem(i)) || ItemData.book(event.getInventory().getItem(i))) {
            event.setResult(null); return;
        }
        ItemStack result = event.getResult();
        if (ItemData.exists(result)) { plugin.equipment().refresh(result); event.setResult(result); }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void grindstone(PrepareGrindstoneEvent event) {
        if (ItemData.special(event.getInventory().getItem(0)) || ItemData.special(event.getInventory().getItem(1))
                || ItemData.book(event.getInventory().getItem(0)) || ItemData.book(event.getInventory().getItem(1))) event.setResult(null);
        else if (ItemData.exists(event.getResult())) plugin.equipment().refresh(event.getResult());
    }
    private boolean nativeBooksControlled() { return plugin.settings().enabled() && plugin.settings().main().getBoolean("books.enabled", true); }
}
