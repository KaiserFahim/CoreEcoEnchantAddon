package io.github.coreeco.addon.api;

import io.github.coreeco.addon.ItemType;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;

/** Cancel to veto an application before any inventory mutation or chance roll. */
public final class AddonItemApplyEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final ItemStack source, target;
    private final ItemType type;
    private boolean cancelled;
    public AddonItemApplyEvent(Player player, ItemStack source, ItemStack target, ItemType type) {
        this.player = player; this.source = source.clone(); this.target = target.clone(); this.type = type;
    }
    public Player getPlayer() { return player; }
    public ItemStack getSource() { return source.clone(); }
    public ItemStack getTarget() { return target.clone(); }
    /** Null for an enchantment book. */
    public ItemType getItemType() { return type; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean value) { cancelled = value; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
