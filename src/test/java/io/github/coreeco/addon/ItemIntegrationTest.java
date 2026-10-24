package io.github.coreeco.addon;

import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Runs real addon item/config/inventory code on MockBukkit 26.2; only EcoEnchants API responses are mocked. */
class ItemIntegrationTest {
    @TempDir Path folder;
    ServerMock server;
    CoreEcoEnchantAddon plugin;
    Settings settings;
    EcoBridge bridge;
    ItemFactory factory;
    Equipment equipment;
    ItemActions actions;

    PlayerMock player;
    List<EcoBridge.Descriptor> descriptors;
    @BeforeEach void setup() throws Exception {
        server = MockBukkit.mock();
        plugin = mock(CoreEcoEnchantAddon.class, CALLS_REAL_METHODS);
        doReturn(server).when(plugin).getServer();
        doReturn(folder.toFile()).when(plugin).getDataFolder();
        doReturn("CoreEcoEnchantAddon").when(plugin).getName();
        doReturn(true).when(plugin).isEnabled();
        doReturn(java.util.logging.Logger.getLogger("CoreEcoTests")).when(plugin).getLogger();
        doReturn(new Random(23)).when(plugin).random();
        for (String file : List.of("config", "items", "groups", "enchanter", "obtaining", "messages")) {
            try (var stream = getClass().getResourceAsStream("/" + file + ".yml")) { Files.copy(Objects.requireNonNull(stream), folder.resolve(file + ".yml")); }
        }
        settings = new Settings(plugin);
        settings.reload();
        field("settings", settings);
        bridge = mock(EcoBridge.class);
        field("bridge", bridge);
        descriptors = List.of(
                new EcoBridge.Descriptor(null, Enchantment.SHARPNESS, "sharpness", "&bSharpness", "rare", 5),
                new EcoBridge.Descriptor(null, Enchantment.UNBREAKING, "unbreaking", "&fUnbreaking", "common", 3),
                new EcoBridge.Descriptor(null, Enchantment.MENDING, "mending", "Mending", "common", 1),
                new EcoBridge.Descriptor(null, Enchantment.SMITE, "smite", "Smite", "rare", 5),
                new EcoBridge.Descriptor(null, Enchantment.LOOTING, "looting", "Looting", "rare", 3),
                new EcoBridge.Descriptor(null, Enchantment.EFFICIENCY, "efficiency", "Efficiency", "common", 5));
        when(bridge.all()).thenReturn(descriptors);
        when(bridge.isEco(any())).thenAnswer(inv -> descriptors.stream().anyMatch(d -> d.enchantment().equals(inv.getArgument(0))));
        when(bridge.descriptor(any())).thenAnswer(inv -> descriptor(inv.getArgument(0)));
        when(bridge.groupOf(any())).thenAnswer(inv -> descriptor(inv.getArgument(0)).rarity().equals("rare") ? "ELITE" : "SIMPLE");
        when(bridge.inGroup(anyString())).thenAnswer(inv -> descriptors.stream().filter(d -> inv.getArgument(0).equals("ELITE") ? d.rarity().equals("rare") : d.rarity().equals("common")).toList());
        when(bridge.display(any(), anyInt())).thenAnswer(inv -> Text.color(descriptor(inv.getArgument(0)).name() + " " + inv.getArgument(1)));
        when(bridge.canApply(any(), any())).thenReturn(true);
        factory = new ItemFactory(plugin); field("factory", factory);
        equipment = new Equipment(plugin); field("equipment", equipment);
        actions = new ItemActions(plugin); field("actions", actions);

        var manifest = new org.bukkit.plugin.PluginDescriptionFile(Objects.requireNonNull(getClass().getResourceAsStream("/plugin.yml")));
        for (var permission : manifest.getPermissions()) server.getPluginManager().addPermission(permission);
        player = server.addPlayer();
        player.setOp(true);
        player.addAttachment(MockBukkit.createMockPlugin(), "coreeco.player", true);
    }
    @AfterEach void cleanup() { MockBukkit.unmock(); }
    void field(String name, Object value) throws Exception { var f = CoreEcoEnchantAddon.class.getDeclaredField(name); f.setAccessible(true); f.set(plugin, value); }
    EcoBridge.Descriptor descriptor(Enchantment enchant) { return descriptors.stream().filter(d -> d.enchantment().equals(enchant)).findFirst().orElseThrow(); }
    ItemStack sword() { return new ItemStack(Material.DIAMOND_SWORD); }
    ItemStack book(int success, int destroy) { return factory.book(descriptor(Enchantment.SHARPNESS), 2, success, destroy); }
    ItemActions.Result apply(String spec, ItemStack target) { return actions.apply(player, factory.create(spec), target, 0); }
    @Test void allIncludedItemTypesHavePersistentIdentity() {
        assertEquals(14, ItemType.values().length);
        for (ItemType type : ItemType.values()) {
            var item = factory.create(type, 1);
            assertEquals(type.id(), ItemData.string(item, "type", ""));
            assertTrue(item.hasItemMeta());
            assertNotNull(item.getItemMeta().customName());
        }
    }
    @Test void disabledItemCannotBeMinted() throws Exception {
        settings.setEnabled(ItemType.WHITESCROLL, false);
        assertThrows(IllegalArgumentException.class, () -> factory.create("whitescroll 1"));
    }
    @Test void invalidReloadKeepsLastValidatedConfiguration() throws Exception {
        var before = settings.main();
        Files.writeString(folder.resolve("config.yml"), "slots:\n  base: 20\n  maximum: 2\n");
        assertThrows(IllegalArgumentException.class, settings::reload);
        assertSame(before, settings.main());
    }
    @Test void whiteScrollSavesGuaranteedDestructionAndConsumesProtection() {
        ItemStack original = apply("whitescroll 1", sword()).target();
        var result = actions.apply(player, book(0, 100), original, 0);
        assertNotNull(result.target());
        assertFalse(ItemData.flag(result.target(), "white"));
        assertTrue(ItemData.flag(original, "white")); // Original snapshot is never mutated.
    }
    @Test void unprotectedGuaranteedFailureDestroysEquipment() {
        assertNull(actions.apply(player, book(0, 100), sword(), 0).target());
    }
    @Test void guaranteedSuccessActuallyAppliesTheStoredEnchantment() {
        var result = actions.apply(player, book(100, 100), sword(), 0);
        assertEquals(2, result.target().getEnchantmentLevel(Enchantment.SHARPNESS));
    }
    @Test void apiRejectionDoesNotApplyOrConsumeABook() {
        when(bridge.canApply(any(), any())).thenReturn(false);
        var target = sword();
        assertThrows(IllegalArgumentException.class, () -> actions.apply(player, book(100, 0), target, 0));
        assertTrue(target.getEnchantments().isEmpty());
    }
    @Test void slotsRejectNewEnchantmentsButAllowAnExistingUpgrade() {
        player.setOp(false);
        player.addAttachment(MockBukkit.createMockPlugin(), "coreeco.use", true);
        ItemStack target = sword();
        for (var d : descriptors.subList(1, 6)) target.addUnsafeEnchantment(d.enchantment(), 1);
        assertThrows(IllegalArgumentException.class, () -> actions.apply(player, book(100, 0), target, 0));
        target.removeEnchantment(Enchantment.UNBREAKING);
        target.addUnsafeEnchantment(Enchantment.SHARPNESS, 2);
        var result = actions.apply(player, book(100, 0), target, 0);
        assertEquals(3, result.target().getEnchantmentLevel(Enchantment.SHARPNESS));
    }
    @Test void eliteSlotIncreaserAddsTwoTotalSlots() {
        ItemStack result = apply("slotincreaser 1 ELITE", sword()).target();
        assertEquals(7, equipment.capacity(result));
        assertEquals(1, ItemData.integer(result, "increaser-uses", 0));
    }
    @Test void orbChecksEquipmentCategoryAndSetsTotalCapacity() {
        assertThrows(IllegalArgumentException.class, () -> apply("orb 1 ARMOR 10 100", sword()));
        assertEquals(10, equipment.capacity(apply("orb 1 WEAPON 10 100", sword()).target()));
    }
    @Test void extractionReturnsExactlyOneBookWithoutMutatingOriginal() {
        ItemStack original = sword(); original.addUnsafeEnchantment(Enchantment.SHARPNESS, 2);
        var result = apply("blackscroll 1 75", original);
        assertTrue(result.target().getEnchantments().isEmpty());
        assertEquals(2, original.getEnchantmentLevel(Enchantment.SHARPNESS));
        assertEquals(1, result.rewards().size());
        assertEquals(75, ItemData.integer(result.rewards().getFirst(), "success", 0));
        assertEquals(2, plugin.enchantments(result.rewards().getFirst()).get(Enchantment.SHARPNESS));
    }
    @Test void extractionWithFullInventoryIsRejectedWithoutRemovingEnchantments() {
        for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Material.STONE, 64));
        var original = sword(); original.addUnsafeEnchantment(Enchantment.SHARPNESS, 2);
        assertThrows(IllegalArgumentException.class, () -> apply("blackscroll 1 75", original));
        assertEquals(2, original.getEnchantmentLevel(Enchantment.SHARPNESS));
    }
    @Test void magicDustClampsSuccessAndLowersDestroy() {
        ItemStack result = apply("magic 1 ELITE 10", book(95, 5)).target();
        assertEquals(100, ItemData.integer(result, "success", 0));
        assertEquals(0, ItemData.integer(result, "destroy", 99));
    }
    @Test void dustCannotApplyToDifferentGroup() { assertThrows(IllegalArgumentException.class, () -> apply("magic 1 SIMPLE 10", book(50, 25))); }
    @Test void secretDustHasBothRevealOutcomes() {
        settings.item(ItemType.SECRET).set("magic-chance", 100);
        assertEquals("magic", ItemData.string(actions.open(factory.create("secret 1 ELITE")), "type", ""));
        settings.item(ItemType.SECRET).set("magic-chance", 0);
        assertEquals("mystery", ItemData.string(actions.open(factory.create("secret 1 ELITE")), "type", ""));
    }
    @Test void randomizerUsesConfiguredRanges() {
        settings.main().set("books.success.min", 33); settings.main().set("books.success.max", 33);
        settings.main().set("books.destroy.min", 7); settings.main().set("books.destroy.max", 7);
        ItemStack result = apply("randomizer 1 ELITE", book(100, 0)).target();
        assertEquals(33, ItemData.integer(result, "success", 0));
        assertEquals(7, ItemData.integer(result, "destroy", 0));
    }
    @Test void transmogPreservesForeignLoreAndCanBeRemoved() {
        ItemStack item = sword();
        ItemData.edit(item, meta -> meta.lore(List.of(Text.color("&aForeign plugin lore"))));
        item.addUnsafeEnchantment(Enchantment.SHARPNESS, 2);
        item = apply("transmog 1", item).target();
        assertTrue(ItemData.flag(item, "transmog"));
        assertEquals("Foreign plugin lore", Text.plain(item.getItemMeta().lore().getFirst()));
        equipment.strip(item, "transmog");
        assertEquals(1, item.getItemMeta().lore().size());
        assertEquals(2, item.getEnchantmentLevel(Enchantment.SHARPNESS));
    }
    @Test void renameConsumesOneTagOnlyAfterValidName() {
        var target = sword();
        player.getInventory().setItem(0, target);
        var tag = factory.create("renametag 2");
        player.setItemOnCursor(tag);
        actions.apply(player, tag, target, 0);
        assertThrows(IllegalArgumentException.class, () -> actions.rename(player, ""));
        assertEquals(2, player.getItemOnCursor().getAmount());
        actions.rename(player, "My Sword");
        assertEquals("My Sword", Text.plain(player.getInventory().getItem(0).getItemMeta().customName()));
        assertEquals(1, player.getItemOnCursor().getAmount());
    }
    @Test void holyScrollRemovesDropAndUsesPapersKeepList() {
        var item = apply("holywhitescroll 1", sword()).target();
        var drops = new ArrayList<>(List.of(item));
        var kept = new ArrayList<ItemStack>();
        var event = mock(PlayerDeathEvent.class);
        when(event.getPlayer()).thenReturn(player); when(event.getDrops()).thenReturn(drops); when(event.getItemsToKeep()).thenReturn(kept);
        new GameplayListener(plugin).protect(event);
        assertTrue(drops.isEmpty()); assertEquals(1, kept.size()); assertFalse(ItemData.flag(kept.getFirst(), "holy"));
    }
    @Test void keepInventoryDoesNotConsumeHolyProtection() {
        var item = apply("holywhitescroll 1", sword()).target();
        var drops = new ArrayList<>(List.of(item));
        var event = mock(PlayerDeathEvent.class);
        when(event.getKeepInventory()).thenReturn(true); when(event.getDrops()).thenReturn(drops);
        new GameplayListener(plugin).protect(event);
        assertTrue(ItemData.flag(drops.getFirst(), "holy"));
    }
    @Test void alreadyKeptIdenticalItemsAreMatchedOnlyOnce() {
        var item = apply("holywhitescroll 1", sword()).target();
        var drops = new ArrayList<>(List.of(item.clone(), item.clone()));
        var kept = new ArrayList<>(List.of(item.clone()));
        var event = mock(PlayerDeathEvent.class);
        when(event.getPlayer()).thenReturn(player); when(event.getDrops()).thenReturn(drops); when(event.getItemsToKeep()).thenReturn(kept);
        new GameplayListener(plugin).protect(event);
        assertTrue(drops.isEmpty()); assertEquals(2, kept.size());
    }
    @Test void fullInventoryDeliveryNeverPartiallyGivesAnOrder() {
        for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Material.STONE, 64));
        player.getInventory().clear(0);
        ItemStack[] before = player.getInventory().getStorageContents();
        assertFalse(InventoryOps.give(player, List.of(factory.create("whitescroll 64"), factory.create("blackscroll 1 75"))));
        assertArrayEquals(before, player.getInventory().getStorageContents());
    }
    @Test void taggedBooksCannotBypassChancesInAnvil() {
        var inv = mock(AnvilInventory.class);
        var sword = sword(); var book = book(1, 100);
        when(inv.getItem(0)).thenReturn(sword); when(inv.getItem(1)).thenReturn(book);
        var event = mock(PrepareAnvilEvent.class);
        when(event.getInventory()).thenReturn(inv);
        new InteractionListener(plugin).anvil(event);
        verify(event).setResult(null);
    }
    @Test void inventoryClickAppliesOnNextTickAndConsumesExactlyOneScroll() {
        var original = sword();
        var scrolls = factory.create("whitescroll 3");
        player.getInventory().setItem(0, original); player.setItemOnCursor(scrolls);
        var event = click(player.getOpenInventory(), player.getInventory(), 0, 0);
        when(event.getCursor()).thenReturn(scrolls); when(event.getCurrentItem()).thenReturn(original);
        new InteractionListener(plugin).apply(event);
        verify(event).setCancelled(true);
        assertFalse(ItemData.flag(player.getInventory().getItem(0), "white"));
        server.getScheduler().performOneTick();
        assertTrue(ItemData.flag(player.getInventory().getItem(0), "white"));
        assertEquals(2, player.getItemOnCursor().getAmount());
    }
    @Test void movingTargetBeforeScheduledApplicationDoesNotConsumeSource() {
        var original = sword(); var scrolls = factory.create("whitescroll 3");
        player.getInventory().setItem(0, original); player.setItemOnCursor(scrolls);
        var event = click(player.getOpenInventory(), player.getInventory(), 0, 0);
        when(event.getCursor()).thenReturn(scrolls); when(event.getCurrentItem()).thenReturn(original);
        new InteractionListener(plugin).apply(event);
        player.getInventory().setItem(0, new ItemStack(Material.STONE));
        server.getScheduler().performOneTick();
        assertEquals(3, player.getItemOnCursor().getAmount());
        assertEquals(Material.STONE, player.getInventory().getItem(0).getType());
    }
    @Test void publicApplicationEventCanVetoWithoutMutatingItems() {
        server.getPluginManager().registerEvents(new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler public void veto(io.github.coreeco.addon.api.AddonItemApplyEvent event) { event.setCancelled(true); }
        }, MockBukkit.createMockPlugin());
        var target = sword();
        assertThrows(IllegalArgumentException.class, () -> apply("whitescroll 1", target));
        assertFalse(ItemData.flag(target, "white"));
    }
    @Test void shopChargesExactExperienceAndDeliversItem() {
        var enchanter = new Enchanter(plugin);
        player.giveExp(10000);
        long before = xp();
        enchanter.open(player);
        var view = player.getOpenInventory();
        enchanter.click(click(view, view.getTopInventory(), 12, 12));
        assertEquals(before - 1500, xp());
        assertTrue(Arrays.stream(player.getInventory().getStorageContents()).anyMatch(i -> ItemData.string(i, "type", "").equals("whitescroll")));
    }
    @Test void shopCannotChargeWhenInventoryIsFull() {
        var enchanter = new Enchanter(plugin);
        for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Material.STONE, 64));
        player.giveExp(10000); long before = xp();
        enchanter.open(player); var view = player.getOpenInventory();
        enchanter.click(click(view, view.getTopInventory(), 12, 12));
        assertEquals(before, xp());
        assertFalse(Arrays.stream(player.getInventory().getStorageContents()).anyMatch(ItemData::special));
    }
    @Test void shopSupportsMaterialCurrencyWithoutSpendingNamedItems() {
        settings.file("enchanter").set("entries.white-scroll.currency", "emeralds");
        settings.file("enchanter").set("entries.white-scroll.price", 3);
        var named = new ItemStack(Material.EMERALD, 64);
        ItemData.edit(named, meta -> meta.customName(Text.color("Special Emerald")));
        player.getInventory().setItem(0, named); player.getInventory().setItem(1, new ItemStack(Material.EMERALD, 5));
        var enchanter = new Enchanter(plugin); enchanter.open(player); var view = player.getOpenInventory();
        enchanter.click(click(view, view.getTopInventory(), 12, 12));
        assertEquals(64, player.getInventory().getItem(0).getAmount());
        assertEquals(2, player.getInventory().getItem(1).getAmount());
        assertTrue(Arrays.stream(player.getInventory().getStorageContents()).anyMatch(i -> ItemData.string(i, "type", "").equals("whitescroll")));
    }
    @Test void worldBlacklistBlocksApplication() {
        settings.main().set("world-blacklist", List.of(player.getWorld().getName()));
        assertThrows(IllegalArgumentException.class, () -> apply("whitescroll 1", sword()));
    }
    @Test void blockTrackerCountsSuccessfullyBrokenBlocks() {
        var pick = apply("blocktrak 1", new ItemStack(Material.DIAMOND_PICKAXE)).target();
        player.getInventory().setItemInMainHand(pick);
        var event = mock(org.bukkit.event.block.BlockBreakEvent.class); when(event.getPlayer()).thenReturn(player);
        new GameplayListener(plugin).mine(event);
        assertEquals(1, ItemData.number(player.getInventory().getItemInMainHand(), "blocktrak-count", 0));
    }
    @Test void lootIsOptInAndAddsConfiguredItemsWhenEnabled() {
        var event = mock(org.bukkit.event.world.LootGenerateEvent.class);
        var table = mock(org.bukkit.loot.LootTable.class);
        when(table.getKey()).thenReturn(NamespacedKey.minecraft("chests/simple_dungeon"));
        var loot = new ArrayList<ItemStack>();
        when(event.getLoot()).thenReturn(loot); when(event.getLootTable()).thenReturn(table); when(event.getWorld()).thenReturn(player.getWorld());
        var listener = new ObtainingListener(plugin);
        listener.loot(event); assertTrue(loot.isEmpty());
        settings.file("obtaining").set("loot.enabled", true);
        settings.file("obtaining").set("loot.rules.white-scroll.chance", 100);
        listener.loot(event);
        assertEquals(1, loot.size()); assertEquals("whitescroll", ItemData.string(loot.getFirst(), "type", ""));
    }
    @Test void invalidShopSpecificationDoesNotReplaceActiveConfiguration() throws Exception {
        var before = settings.main();
        Files.writeString(folder.resolve("enchanter.yml"), "rows: 6\nentries:\n  invalid:\n    slot: 0\n    item: 'slotincreaser 1 MISSING'\n");
        assertThrows(IllegalArgumentException.class, settings::reload);
        assertSame(before, settings.main());
    }
    private long xp() { return Rules.totalXp(player.getLevel()) + Math.round(player.getExp() * Rules.xpToNext(player.getLevel())); }
    @Test void normalPlayersHaveNoUseShopOrCommandPermissionByDefault() {
        var fresh = server.addPlayer();
        assertFalse(fresh.hasPermission("coreeco.use"));
        assertFalse(fresh.hasPermission("coreeco.player.shop"));
        assertFalse(fresh.hasPermission("coreeco.command"));
        assertFalse(plugin.usable(fresh, ItemType.WHITESCROLL));
        assertThrows(IllegalArgumentException.class, () -> new Enchanter(plugin).open(fresh));
    }
    @Test void playerBundleExplicitlyGrantsUseShopAndCommands() {
        var fresh = server.addPlayer();
        fresh.addAttachment(MockBukkit.createMockPlugin(), "coreeco.player", true);
        assertTrue(fresh.hasPermission("coreeco.use"), "use: " + fresh.getEffectivePermissions());
        assertTrue(fresh.hasPermission("coreeco.player.shop"), "shop");
        assertTrue(fresh.hasPermission("coreeco.command"), "command");
        assertFalse(fresh.hasPermission("coreeco.admin"));
    }
    @Test void disabledShopCannotOpenEvenWithPermission() {
        settings.file("enchanter").set("enabled", false);
        assertThrows(IllegalArgumentException.class, () -> new Enchanter(plugin).open(player));
    }
    @Test void shopPermissionAloneAllowsShopCommandsWithoutItemUseOrAdministration() {
        var fresh = server.addPlayer();
        fresh.addAttachment(MockBukkit.createMockPlugin(), "coreeco.player.shop", true);
        assertTrue(fresh.hasPermission("coreeco.command"));
        assertTrue(fresh.hasPermission("coreeco.player.shop"));
        assertFalse(fresh.hasPermission("coreeco.use"));
        assertFalse(fresh.hasPermission("coreeco.admin"));
        assertDoesNotThrow(() -> new Enchanter(plugin).open(fresh));
    }
    @Test void disablingShopBlocksPurchaseFromAlreadyOpenMenu() {
        var shop = new Enchanter(plugin); player.giveExp(10000); shop.open(player);
        long before = xp(); var view = player.getOpenInventory();
        settings.file("enchanter").set("enabled", false);
        shop.click(click(view, view.getTopInventory(), 12, 12));
        assertEquals(before, xp());
        assertFalse(Arrays.stream(player.getInventory().getStorageContents()).anyMatch(ItemData::special));
    }
    private org.bukkit.event.world.LootGenerateEvent lootEvent(List<ItemStack> loot) {
        var event = mock(org.bukkit.event.world.LootGenerateEvent.class);
        var table = mock(org.bukkit.loot.LootTable.class);
        when(table.getKey()).thenReturn(NamespacedKey.minecraft("chests/simple_dungeon"));
        when(event.getWorld()).thenReturn(player.getWorld()); when(event.getLoot()).thenReturn(loot); when(event.getLootTable()).thenReturn(table);
        return event;
    }
    private org.bukkit.event.entity.VillagerAcquireTradeEvent tradeEvent(org.bukkit.entity.Villager.Profession profession, MerchantRecipe recipe) {
        var villager = mock(org.bukkit.entity.Villager.class);
        when(villager.getWorld()).thenReturn(player.getWorld()); when(villager.getProfession()).thenReturn(profession);
        var event = mock(org.bukkit.event.entity.VillagerAcquireTradeEvent.class);
        when(event.getEntity()).thenReturn(villager); when(event.getRecipe()).thenReturn(recipe);
        return event;
    }
    private void source(String source, int rules) {
        var config = settings.file("obtaining");
        config.set(source + ".enabled", true); config.set(source + ".pass-through-chance", 0);
        config.set(source + ".item-multiplier", 1); config.set(source + ".reduction", 1); config.set(source + ".cap", source.equals("villagers") ? 1 : 3);
        config.set(source + ".rules", null);
        String[] items = {"whitescroll 1", "blackscroll 1 75", "slotincreaser 1 ELITE"};
        for (int i = 0; i < rules; i++) {
            String path = source + ".rules.item" + i;
            config.set(path + ".chance", 100); config.set(path + ".item", items[i]);
            if (source.equals("villagers")) { config.set(path + ".emeralds-min", 12); config.set(path + ".emeralds-max", 12); config.set(path + ".professions", List.of("librarian")); }
        }
    }
    @Test void chestItemsCoexistWithNativeEcoBooksAndVanillaLoot() {
        source("loot", 2);
        var nativeBook = new ItemStack(Material.ENCHANTED_BOOK);
        ItemData.edit(nativeBook, m -> ((org.bukkit.inventory.meta.EnchantmentStorageMeta) m).addStoredEnchant(Enchantment.SHARPNESS, 2, true));
        var original = nativeBook.clone(); var diamonds = new ItemStack(Material.DIAMOND, 3);
        var loot = new ArrayList<>(List.of(nativeBook, diamonds));
        new ObtainingListener(plugin).loot(lootEvent(loot));
        assertEquals(4, loot.size()); assertSame(nativeBook, loot.get(0)); assertEquals(original, loot.get(0)); assertSame(diamonds, loot.get(1));
        assertTrue(loot.subList(2,4).stream().allMatch(ItemData::special));
    }
    @Test void itemPassThroughSkipsAllLootWithoutTouchingBooks() {
        source("loot",3); settings.file("obtaining").set("loot.pass-through-chance",100);
        var loot = new ArrayList<>(List.of(book(100,0))); var before = List.copyOf(loot);
        new ObtainingListener(plugin).loot(lootEvent(loot)); assertEquals(before,loot);
    }
    @Test void zeroItemMultiplierPreventsAllItems() {
        source("loot",3); settings.file("obtaining").set("loot.item-multiplier",0);
        var loot = new ArrayList<ItemStack>(); new ObtainingListener(plugin).loot(lootEvent(loot)); assertTrue(loot.isEmpty());
    }
    @Test void itemCapLimitsSuccessfulRules() {
        source("loot",3); settings.file("obtaining").set("loot.cap",2);
        var loot = new ArrayList<ItemStack>(); new ObtainingListener(plugin).loot(lootEvent(loot)); assertEquals(2,loot.size());
    }
    @Test void reductionDecreasesSubsequentItemRolls() {
        source("loot",3); settings.file("obtaining").set("loot.reduction",1.0e100);
        var loot = new ArrayList<ItemStack>(); new ObtainingListener(plugin).loot(lootEvent(loot)); assertEquals(1,loot.size());
    }
    @Test void pluginGeneratedLootRemainsOptIn() {
        source("loot",1); var loot = new ArrayList<ItemStack>(); var event = lootEvent(loot); when(event.isPlugin()).thenReturn(true);
        var listener = new ObtainingListener(plugin); listener.loot(event); assertTrue(loot.isEmpty());
        settings.file("obtaining").set("loot.include-plugin-generated",true); listener.loot(event); assertEquals(1,loot.size());
    }
    @Test void addonNeverReplacesSellingOrBuyingAnyBook() {
        source("villagers",1); var listener = new ObtainingListener(plugin);
        for (var result : List.of(new ItemStack(Material.BOOK), new ItemStack(Material.ENCHANTED_BOOK), book(100,0))) {
            var recipe = new MerchantRecipe(result,8); recipe.addIngredient(new ItemStack(Material.EMERALD,4));
            var event = tradeEvent(org.bukkit.entity.Villager.Profession.LIBRARIAN,recipe);
            listener.trade(event); verify(event,never()).setRecipe(any()); assertSame(recipe,event.getRecipe());
        }
        var buying = new MerchantRecipe(new ItemStack(Material.EMERALD),8); buying.addIngredient(new ItemStack(Material.BOOK,4));
        var event = tradeEvent(org.bukkit.entity.Villager.Profession.LIBRARIAN,buying); listener.trade(event); verify(event,never()).setRecipe(any());
    }
    @Test void ecoEnchantedEquipmentTradeIsPreserved() {
        source("villagers",1); var gear = sword(); gear.addUnsafeEnchantment(Enchantment.SHARPNESS,1);
        var recipe = new MerchantRecipe(gear,5); recipe.addIngredient(new ItemStack(Material.EMERALD));
        var event = tradeEvent(org.bukkit.entity.Villager.Profession.LIBRARIAN,recipe);
        new ObtainingListener(plugin).trade(event); verify(event,never()).setRecipe(any());
    }
    @Test void librarianReceivesConfiguredItemOnlyOnEligibleNewTrade() {
        source("villagers",1);
        var recipe = new MerchantRecipe(new ItemStack(Material.PAPER),8); recipe.addIngredient(new ItemStack(Material.EMERALD));
        var event = tradeEvent(org.bukkit.entity.Villager.Profession.LIBRARIAN,recipe);
        new ObtainingListener(plugin).trade(event);
        var capture = org.mockito.ArgumentCaptor.forClass(MerchantRecipe.class); verify(event).setRecipe(capture.capture());
        var trade = capture.getValue(); assertEquals("whitescroll",ItemData.string(trade.getResult(),"type","")); assertEquals(12,trade.getIngredients().getFirst().getAmount());
        var existing = tradeEvent(org.bukkit.entity.Villager.Profession.LIBRARIAN,trade);
        new ObtainingListener(plugin).trade(existing); verify(existing,never()).setRecipe(any());
    }
    @Test void professionRulesDoNotGiveLibrarianItemsToFarmers() {
        source("villagers",1); var recipe = new MerchantRecipe(new ItemStack(Material.BREAD),8); recipe.addIngredient(new ItemStack(Material.EMERALD));
        var event = tradeEvent(org.bukkit.entity.Villager.Profession.FARMER,recipe);
        new ObtainingListener(plugin).trade(event); verify(event,never()).setRecipe(any());
    }
    @Test void shuffledIndependentVillagerRollsCanChooseDifferentItems() {
        source("villagers",2); var selected = new HashSet<String>(); var listener = new ObtainingListener(plugin);
        for (int i=0;i<40;i++) {
            var recipe = new MerchantRecipe(new ItemStack(Material.PAPER),8); recipe.addIngredient(new ItemStack(Material.EMERALD));
            var event = tradeEvent(org.bukkit.entity.Villager.Profession.LIBRARIAN,recipe); listener.trade(event);
            var capture = org.mockito.ArgumentCaptor.forClass(MerchantRecipe.class); verify(event).setRecipe(capture.capture());
            selected.add(ItemData.string(capture.getValue().getResult(),"type",""));
        }
        assertEquals(Set.of("whitescroll","blackscroll"),selected);
    }
    @Test void nativeEnchantingBookDoesNotGetReplacedOrFiltered() {
        settings.main().set("slots.base",0);
        var event = mock(org.bukkit.event.enchantment.EnchantItemEvent.class); var nativeBook = new ItemStack(Material.BOOK);
        var additions = new HashMap<Enchantment,Integer>(); additions.put(Enchantment.SHARPNESS,2);
        when(event.getItem()).thenReturn(nativeBook); when(event.getEnchantsToAdd()).thenReturn(additions);
        new GameplayListener(plugin).enchanting(event);
        verify(event,never()).setItem(any()); verify(event,never()).setCancelled(true); assertEquals(Map.of(Enchantment.SHARPNESS,2),additions);
    }
    @Test void specialItemsAreRejectedByEnchantingTables() {
        var scroll = factory.create("whitescroll 1");
        var event = mock(org.bukkit.event.enchantment.EnchantItemEvent.class); when(event.getItem()).thenReturn(scroll);
        new GameplayListener(plugin).enchanting(event); verify(event).setCancelled(true);
    }
    @Test void invalidItemObtainingReloadKeepsLastValidConfiguration() throws Exception {
        var before = settings.file("obtaining"); var bad = YamlConfiguration.loadConfiguration(folder.resolve("obtaining.yml").toFile());
        bad.set("loot.reduction",0); bad.save(folder.resolve("obtaining.yml").toFile());
        assertThrows(IllegalArgumentException.class,settings::reload); assertSame(before,settings.file("obtaining"));
    }
    @Test void upgradeRetiresVoucherSourcesWithBackupsButPreservesCustomRules() throws Exception {
        var oldItems = YamlConfiguration.loadConfiguration(folder.resolve("items.yml").toFile()); oldItems.set("items.randomenchantmentbook.enabled",true); oldItems.save(folder.resolve("items.yml").toFile());
        var oldShop = YamlConfiguration.loadConfiguration(folder.resolve("enchanter.yml").toFile()); oldShop.set("entries.book.item","randomenchantmentbook 1 ELITE"); oldShop.set("entries.book.slot",0); oldShop.set("entries.white-scroll.price",123); oldShop.save(folder.resolve("enchanter.yml").toFile());
        var oldSources = YamlConfiguration.loadConfiguration(folder.resolve("obtaining.yml").toFile()); oldSources.set("loot.rules.old-book.item","randomenchantmentbook 1 ELITE"); oldSources.set("loot.rules.white-scroll.chance",17); oldSources.save(folder.resolve("obtaining.yml").toFile());
        Files.writeString(folder.resolve("book-generation.yml"),"enabled: true\ninvalid yaml: [");
        settings.reload();
        assertNull(settings.file("book-generation")); assertFalse(settings.file("items").contains("items.randomenchantmentbook"));
        assertFalse(settings.file("enchanter").contains("entries.book")); assertEquals(123,settings.file("enchanter").getInt("entries.white-scroll.price"));
        assertFalse(settings.file("obtaining").contains("loot.rules.old-book")); assertEquals(17,settings.file("obtaining").getInt("loot.rules.white-scroll.chance"));
        assertTrue(Files.exists(folder.resolve("items.yml.pre-1.2.0.bak"))); assertTrue(Files.exists(folder.resolve("enchanter.yml.pre-1.2.0.bak"))); assertTrue(Files.exists(folder.resolve("obtaining.yml.pre-1.2.0.bak")));
        assertThrows(IllegalArgumentException.class,()->factory.create("randomenchantmentbook 1 ELITE"));
        var retired = new ItemStack(Material.BOOK); ItemData.setString(retired,"type","randomenchantmentbook");
        assertTrue(ItemData.special(retired)); // Keep old vouchers protected from enchanting/crafting and eligible for purge-all.
    }
    private InventoryClickEvent click(InventoryView view, Inventory inventory, int rawSlot, int slot) {
        var event = mock(InventoryClickEvent.class);
        when(event.getView()).thenReturn(view); when(event.getWhoClicked()).thenReturn(player);
        when(event.getClickedInventory()).thenReturn(inventory); when(event.getClick()).thenReturn(ClickType.LEFT);
        when(event.getRawSlot()).thenReturn(rawSlot); when(event.getSlot()).thenReturn(slot);
        return event;
    }
}
