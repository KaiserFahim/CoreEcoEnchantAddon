package io.github.coreeco.addon;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import java.util.Map;

public final class Text {
    private Text() { }
    public static Component color(String value) {
        if (value == null) return Component.empty();
        Component component = value.contains("<") ? MiniMessage.miniMessage().deserialize(value)
                : LegacyComponentSerializer.legacyAmpersand().deserialize(value.replace('§', '&'));
        return component.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
    public static String plain(Component value) { return PlainTextComponentSerializer.plainText().serialize(value); }
    public static String replace(String value, Map<String, String> variables) {
        for (var entry : variables.entrySet()) value = value.replace("%" + entry.getKey() + "%", entry.getValue());
        return value;
    }
    public static void send(CoreEcoEnchantAddon plugin, CommandSender player, String key, String... pairs) {
        String message = plugin.settings().file("messages").getString(key, "&7" + key);
        for (int i = 0; i + 1 < pairs.length; i += 2) message = message.replace("%" + pairs[i] + "%", pairs[i + 1]);
        player.sendMessage(color(plugin.settings().file("messages").getString("prefix", "&8[&aCoreEco&8] ") + message));
    }
}
