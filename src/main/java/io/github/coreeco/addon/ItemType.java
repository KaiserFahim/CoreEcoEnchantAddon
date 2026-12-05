package io.github.coreeco.addon;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum ItemType {
    WHITESCROLL("whitescroll"), SLOTINCREASER("slotincreaser"), MYSTERY("mystery"),
    SECRET("secret"), MAGIC("magic"), BLACKSCROLL("blackscroll"), RANDOMIZER("randomizer"),
    RENAMETAG("renametag"), BLOCKTRAK("blocktrak"), STATTRAK("stattrak"),
    MOBTRAK("mobtrak"), TRANSMOG("transmog"),
    HOLYWHITESCROLL("holywhitescroll"), ORB("orb");
    private final String id;
    ItemType(String id) { this.id = id; }
    public String id() { return id; }
    public static Optional<ItemType> parse(String value) {
        if (value == null) return Optional.empty();
        String id = value.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        final String search = id;
        return Arrays.stream(values()).filter(type -> type.id.equals(search)).findFirst();
    }
}
