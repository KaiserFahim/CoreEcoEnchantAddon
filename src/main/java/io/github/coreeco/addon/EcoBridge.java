package io.github.coreeco.addon;

import net.kyori.adventure.text.Component;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import java.lang.reflect.InvocationTargetException;
import java.util.*;

/** Uses EcoEnchants' public registry and EcoEnchant API. Never guesses a key namespace. */
public final class EcoBridge {
    public record Descriptor(Object api, Enchantment enchantment, String id, String name, String rarity, int maximum) { }
    private final CoreEcoEnchantAddon plugin;
    private Map<Enchantment, Descriptor> enchants = Map.of();
    EcoBridge(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    public void refresh() {
        try {
            ClassLoader loader = Objects.requireNonNull(plugin.getServer().getPluginManager().getPlugin("EcoEnchants")).getClass().getClassLoader();
            Class<?> registryClass = Class.forName("com.willfp.ecoenchants.enchant.EcoEnchants", true, loader);
            Object registry = registryClass.getField("INSTANCE").get(null);
            Collection<?> values = (Collection<?>) registryClass.getMethod("values").invoke(registry);
            Map<Enchantment, Descriptor> result = new LinkedHashMap<>();
            for (Object value : values) {
                Enchantment enchant = (Enchantment) call(value, "getEnchantment");
                String id = String.valueOf(call(value, "getId"));
                Object rarity = call(value, "getEnchantmentRarity");
                result.put(enchant, new Descriptor(value, enchant, id, String.valueOf(call(value, "getRawDisplayName")),
                        String.valueOf(call(rarity, "getId")), ((Number) call(value, "getMaximumLevel")).intValue()));
            }
            if (result.isEmpty()) throw new IllegalStateException("EcoEnchants registered no enchantments");
            enchants = Map.copyOf(result);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            throw new IllegalStateException("Cannot read EcoEnchants public API. Expected EcoEnchants 2026.37/2026.42 or compatible API.", ex);
        }
    }
    public Collection<Descriptor> all() { return enchants.values(); }
    public boolean isEco(Enchantment enchant) { return enchants.containsKey(enchant); }
    public Descriptor descriptor(Enchantment enchant) { return enchants.get(enchant); }
    public Descriptor find(String id) {
        return enchants.values().stream().filter(d -> d.id().equalsIgnoreCase(id) || d.enchantment().getKey().toString().equalsIgnoreCase(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown EcoEnchants enchantment: " + id));
    }
    public List<Descriptor> inGroup(String group) {
        List<String> rarities = plugin.settings().groupConfig(group).getStringList("rarities");
        return all().stream().filter(d -> rarities.stream().anyMatch(r -> r.equalsIgnoreCase(d.rarity()))).toList();
    }
    public String groupOf(Enchantment enchant) {
        Descriptor d = descriptor(enchant);
        if (d == null) throw new IllegalArgumentException("This is not an EcoEnchants enchantment");
        return plugin.settings().groupIds().stream().filter(g -> plugin.settings().groupConfig(g).getStringList("rarities").stream().anyMatch(r -> r.equalsIgnoreCase(d.rarity()))).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No addon group maps EcoEnchants rarity " + d.rarity()));
    }
    public boolean canApply(Enchantment enchant, ItemStack item) {
        Descriptor d = descriptor(enchant);
        if (d == null) return false;
        // The API counts current enchants and checks conflicts. Remove this enchant from
        // a clone so equal-level upgrades do not falsely conflict with themselves.
        ItemStack probe = item.clone();
        probe.removeEnchantment(enchant);
        try {
            // 2026.37 exposes the Kotlin method with an explicit Collection argument.
            // Newer builds also expose a one-argument Java overload.
            try { return (Boolean) d.api().getClass().getMethod("canEnchantItem", ItemStack.class, Collection.class).invoke(d.api(), probe, List.of()); }
            catch (NoSuchMethodException ignored) { return (Boolean) d.api().getClass().getMethod("canEnchantItem", ItemStack.class).invoke(d.api(), probe); }
        }
        catch (ReflectiveOperationException ex) { throw new IllegalStateException("EcoEnchants compatibility check failed", ex); }
    }
    public Component display(Enchantment enchant, int level) {
        Descriptor descriptor = descriptor(enchant);
        if (descriptor == null) return enchant.displayName(level);
        return Text.color(descriptor.name()).append(Component.text(" " + level));
    }
    private static Object call(Object object, String method) throws ReflectiveOperationException {
        try { return object.getClass().getMethod(method).invoke(object); }
        catch (InvocationTargetException ex) { throw new ReflectiveOperationException(ex.getCause()); }
    }
}
