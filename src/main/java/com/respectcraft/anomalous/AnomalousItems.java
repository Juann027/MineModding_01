package com.respectcraft.anomalous;

import com.respectcraft.registry.ModItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BedItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BookItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SignItem;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Itens Anomalous (Etapa 4.15.6): blocos, materiais, comida, ferramentas (6 materiais x 5), seis conjuntos de armadura
 * e o casco de tartaruga. Comportamento das classes vanilla (arco, vara, balde, tesoura...); numeros em
 * {@link AnomalousMaterials}. {@link #CREATIVE} e a ordem na aba do RespectCraft.
 */
public final class AnomalousItems {
    private AnomalousItems() {}

    static final List<DeferredItem<? extends Item>> CREATIVE_LIST = new ArrayList<>();

    static <I extends Item> DeferredItem<I> reg(String name, Supplier<I> item) {
        DeferredItem<I> i = ModItems.ITEMS.register("anomalous_" + name, item);
        CREATIVE_LIST.add(i);
        return i;
    }

    static DeferredItem<BlockItem> block(DeferredBlock<? extends Block> b) {
        DeferredItem<BlockItem> i = ModItems.ITEMS.registerSimpleBlockItem(b);
        CREATIVE_LIST.add(i);
        return i;
    }

    static DeferredItem<Item> plain(String name) { return reg(name, () -> new Item(new Item.Properties())); }

    /** Artefato de viagem do Time Warp (Etapa 4.15.6), primeiro na aba. */
    public static final DeferredItem<com.respectcraft.dimension.timewarp.AnomalousPocketWatchItem> POCKET_WATCH = reg("pocket_watch",
            () -> new com.respectcraft.dimension.timewarp.AnomalousPocketWatchItem(new Item.Properties().stacksTo(1)
                    .rarity(net.minecraft.world.item.Rarity.UNCOMMON)));

    // ------------------------------------------------------------------------------------------------ itens de bloco
    static {
        for (DeferredBlock<? extends Block> b : List.of(AnomalousBlocks.GRASS_BLOCK, AnomalousBlocks.DIRT, AnomalousBlocks.FARMLAND,
                AnomalousBlocks.STONE, AnomalousBlocks.COBBLESTONE, AnomalousBlocks.MOSSY_COBBLESTONE, AnomalousBlocks.SAND,
                AnomalousBlocks.GRAVEL, AnomalousBlocks.CLAY, AnomalousBlocks.SANDSTONE, AnomalousBlocks.BEDROCK, AnomalousBlocks.OBSIDIAN,
                AnomalousBlocks.SNOW, AnomalousBlocks.ICE, AnomalousBlocks.COAL_ORE, AnomalousBlocks.IRON_ORE, AnomalousBlocks.COPPER_ORE,
                AnomalousBlocks.GOLD_ORE, AnomalousBlocks.REDSTONE_ORE, AnomalousBlocks.LAPIS_ORE, AnomalousBlocks.DIAMOND_ORE,
                AnomalousBlocks.EMERALD_ORE, AnomalousBlocks.COAL_BLOCK, AnomalousBlocks.IRON_BLOCK, AnomalousBlocks.COPPER_BLOCK,
                AnomalousBlocks.GOLD_BLOCK, AnomalousBlocks.REDSTONE_BLOCK, AnomalousBlocks.LAPIS_BLOCK, AnomalousBlocks.DIAMOND_BLOCK,
                AnomalousBlocks.EMERALD_BLOCK, AnomalousBlocks.NETHERITE_BLOCK, AnomalousBlocks.OAK_LOG, AnomalousBlocks.OAK_WOOD,
                AnomalousBlocks.OAK_PLANKS, AnomalousBlocks.OAK_LEAVES, AnomalousBlocks.OAK_SAPLING, AnomalousBlocks.OAK_STAIRS,
                AnomalousBlocks.OAK_SLAB, AnomalousBlocks.OAK_FENCE, AnomalousBlocks.OAK_FENCE_GATE, AnomalousBlocks.OAK_TRAPDOOR,
                AnomalousBlocks.OAK_BUTTON, AnomalousBlocks.OAK_PRESSURE_PLATE, AnomalousBlocks.LADDER, AnomalousBlocks.STONE_BRICKS,
                AnomalousBlocks.BRICKS, AnomalousBlocks.COBBLESTONE_STAIRS, AnomalousBlocks.COBBLESTONE_SLAB, AnomalousBlocks.COBBLESTONE_WALL,
                AnomalousBlocks.MOSSY_COBBLESTONE_STAIRS, AnomalousBlocks.MOSSY_COBBLESTONE_SLAB, AnomalousBlocks.MOSSY_COBBLESTONE_WALL,
                AnomalousBlocks.STONE_STAIRS, AnomalousBlocks.STONE_SLAB, AnomalousBlocks.STONE_BRICK_STAIRS, AnomalousBlocks.STONE_BRICK_SLAB,
                AnomalousBlocks.STONE_BRICK_WALL, AnomalousBlocks.BRICK_STAIRS, AnomalousBlocks.BRICK_SLAB, AnomalousBlocks.BRICK_WALL,
                AnomalousBlocks.SANDSTONE_STAIRS, AnomalousBlocks.SANDSTONE_SLAB, AnomalousBlocks.SANDSTONE_WALL, AnomalousBlocks.GLASS,
                AnomalousBlocks.GLASS_PANE, AnomalousBlocks.RED_WOOL, AnomalousBlocks.IRON_TRAPDOOR, AnomalousBlocks.CRAFTING_TABLE,
                AnomalousBlocks.SHORT_GRASS, AnomalousBlocks.DANDELION, AnomalousBlocks.POPPY, AnomalousBlocks.SUGAR_CANE,
                AnomalousBlocks.CACTUS, AnomalousBlocks.DEAD_BUSH, AnomalousBlocks.BROWN_MUSHROOM, AnomalousBlocks.RED_MUSHROOM)) {
            block(b);
        }
    }

    public static final DeferredItem<BlockItem> FURNACE = reg("furnace", () -> new BlockItem(AnomalousBlocks.FURNACE.get(),
            new Item.Properties().component(DataComponents.CONTAINER, ItemContainerContents.EMPTY)));
    public static final DeferredItem<BlockItem> CHEST = reg("chest", () -> new BlockItem(AnomalousBlocks.CHEST.get(),
            new Item.Properties().component(DataComponents.CONTAINER, ItemContainerContents.EMPTY)));
    public static final DeferredItem<BedItem> RED_BED = reg("red_bed", () -> new BedItem(AnomalousBlocks.RED_BED.get(), new Item.Properties().stacksTo(1)));
    public static final DeferredItem<StandingAndWallBlockItem> TORCH = reg("torch", () -> new StandingAndWallBlockItem(
            AnomalousBlocks.TORCH.get(), AnomalousBlocks.WALL_TORCH.get(), new Item.Properties(), Direction.DOWN));
    public static final DeferredItem<DoubleHighBlockItem> OAK_DOOR = reg("oak_door",
            () -> new DoubleHighBlockItem(AnomalousBlocks.OAK_DOOR.get(), new Item.Properties()));
    public static final DeferredItem<DoubleHighBlockItem> IRON_DOOR = reg("iron_door",
            () -> new DoubleHighBlockItem(AnomalousBlocks.IRON_DOOR.get(), new Item.Properties()));
    public static final DeferredItem<DoubleHighBlockItem> TALL_GRASS = reg("tall_grass",
            () -> new DoubleHighBlockItem(AnomalousBlocks.TALL_GRASS.get(), new Item.Properties()));
    public static final DeferredItem<PlaceOnWaterBlockItem> LILY_PAD = reg("lily_pad",
            () -> new PlaceOnWaterBlockItem(AnomalousBlocks.LILY_PAD.get(), new Item.Properties()));
    public static final DeferredItem<SignItem> OAK_SIGN = reg("oak_sign",
            () -> new SignItem(new Item.Properties().stacksTo(16), AnomalousBlocks.OAK_SIGN.get(), AnomalousBlocks.OAK_WALL_SIGN.get()));
    public static final DeferredItem<BoatItem> OAK_BOAT = reg("oak_boat",
            () -> new BoatItem(false, AnomalousEnumParams.BOAT.getValue(), new Item.Properties().stacksTo(1)));

    // ------------------------------------------------------------------------------------------------ materiais
    public static final DeferredItem<Item> COAL = plain("coal");
    public static final DeferredItem<Item> CHARCOAL = plain("charcoal");
    public static final DeferredItem<Item> RAW_IRON = plain("raw_iron");
    public static final DeferredItem<Item> RAW_COPPER = plain("raw_copper");
    public static final DeferredItem<Item> RAW_GOLD = plain("raw_gold");
    public static final DeferredItem<Item> IRON_INGOT = plain("iron_ingot");
    public static final DeferredItem<Item> COPPER_INGOT = plain("copper_ingot");
    public static final DeferredItem<Item> GOLD_INGOT = plain("gold_ingot");
    public static final DeferredItem<Item> NETHERITE_INGOT = reg("netherite_ingot", () -> new Item(new Item.Properties().fireResistant()));
    public static final DeferredItem<Item> REDSTONE = plain("redstone");
    public static final DeferredItem<Item> LAPIS_LAZULI = plain("lapis_lazuli");
    public static final DeferredItem<Item> DIAMOND = plain("diamond");
    public static final DeferredItem<Item> EMERALD = plain("emerald");
    public static final DeferredItem<Item> STICK = plain("stick");
    public static final DeferredItem<Item> FLINT = plain("flint");
    public static final DeferredItem<Item> STRING = plain("string");
    public static final DeferredItem<Item> CLAY_BALL = plain("clay_ball");
    public static final DeferredItem<Item> BRICK = plain("brick");
    public static final DeferredItem<Item> SUGAR = plain("sugar");
    public static final DeferredItem<Item> PAPER = plain("paper");
    public static final DeferredItem<BookItem> BOOK = reg("book", () -> new BookItem(new Item.Properties()));
    public static final DeferredItem<Item> BOWL = plain("bowl");
    public static final DeferredItem<ItemNameBlockItem> WHEAT_SEEDS = reg("wheat_seeds",
            () -> new ItemNameBlockItem(AnomalousBlocks.WHEAT.get(), new Item.Properties()));
    public static final DeferredItem<Item> WHEAT = plain("wheat");
    public static final DeferredItem<Item> APPLE = reg("apple", () -> new Item(new Item.Properties().food(Foods.APPLE)));
    public static final DeferredItem<Item> BREAD = reg("bread", () -> new Item(new Item.Properties().food(Foods.BREAD)));
    /** Relogio comum do Time Warp (64 quadros pelo predicado vanilla {@code time}); nao e o artefato de viagem. */
    public static final DeferredItem<Item> CLOCK = plain("clock");

    // ------------------------------------------------------------------------------------------------ utilidades
    public static final DeferredItem<BucketItem> BUCKET = reg("bucket", () -> new BucketItem(Fluids.EMPTY, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<BucketItem> WATER_BUCKET = reg("water_bucket",
            () -> new BucketItem(AnomalousFluids.WATER.get(), new Item.Properties().craftRemainder(BUCKET.get()).stacksTo(1)));
    public static final DeferredItem<ShearsItem> SHEARS = reg("shears", () -> new ShearsItem(new Item.Properties().durability(238)
            .component(DataComponents.TOOL, ShearsItem.createToolProperties())));
    public static final DeferredItem<FlintAndSteelItem> FLINT_AND_STEEL = reg("flint_and_steel",
            () -> new FlintAndSteelItem(new Item.Properties().durability(64)));
    public static final DeferredItem<FishingRodItem> FISHING_ROD = reg("fishing_rod", () -> new FishingRodItem(new Item.Properties().durability(64)));
    public static final DeferredItem<BowItem> BOW = reg("bow", () -> new BowItem(new Item.Properties().durability(384)));
    public static final DeferredItem<ArrowItem> ARROW = reg("arrow", () -> new ArrowItem(new Item.Properties()));

    // ------------------------------------------------------------------------------------------------ ferramentas
    public record ToolSet(DeferredItem<SwordItem> sword, DeferredItem<ShovelItem> shovel, DeferredItem<PickaxeItem> pickaxe,
                          DeferredItem<AxeItem> axe, DeferredItem<HoeItem> hoe) {}

    static Item.Properties toolProps(AnomalousMaterials.AnomalousTier t) {
        Item.Properties p = new Item.Properties();
        return t == AnomalousMaterials.NETHERITE ? p.fireResistant() : p;
    }

    static ToolSet tools(AnomalousMaterials.AnomalousTier t) {
        String n = t.name();
        var sw = AnomalousMaterials.sword(t);
        var sh = AnomalousMaterials.shovel(t);
        var pk = AnomalousMaterials.pickaxe(t);
        var ax = AnomalousMaterials.axe(t);
        var ho = AnomalousMaterials.hoe(t);
        return new ToolSet(
                reg(n + "_sword", () -> new SwordItem(t, toolProps(t).attributes(SwordItem.createAttributes(t, sw.damage(), sw.speed())))),
                reg(n + "_shovel", () -> new ShovelItem(t, toolProps(t).attributes(ShovelItem.createAttributes(t, sh.damage(), sh.speed())))),
                reg(n + "_pickaxe", () -> new PickaxeItem(t, toolProps(t).attributes(PickaxeItem.createAttributes(t, pk.damage(), pk.speed())))),
                reg(n + "_axe", () -> new AxeItem(t, toolProps(t).attributes(AxeItem.createAttributes(t, ax.damage(), ax.speed())))),
                reg(n + "_hoe", () -> new HoeItem(t, toolProps(t).attributes(HoeItem.createAttributes(t, ho.damage(), ho.speed())))));
    }

    public static final ToolSet WOODEN_TOOLS = tools(AnomalousMaterials.WOODEN);
    public static final ToolSet STONE_TOOLS = tools(AnomalousMaterials.STONE);
    public static final ToolSet IRON_TOOLS = tools(AnomalousMaterials.IRON);
    public static final ToolSet GOLDEN_TOOLS = tools(AnomalousMaterials.GOLDEN);
    public static final ToolSet DIAMOND_TOOLS = tools(AnomalousMaterials.DIAMOND);
    public static final ToolSet NETHERITE_TOOLS = tools(AnomalousMaterials.NETHERITE);

    // ------------------------------------------------------------------------------------------------ armaduras
    public record ArmorSet(DeferredItem<ArmorItem> helmet, DeferredItem<ArmorItem> chestplate, DeferredItem<ArmorItem> leggings,
                           DeferredItem<ArmorItem> boots) {}

    static DeferredItem<ArmorItem> piece(String name, Holder<ArmorMaterial> material, AnomalousMaterials.ArmorSpec spec,
                                         ArmorItem.Type type, boolean fire) {
        return reg(name, () -> {
            Item.Properties p = new Item.Properties().durability(type.getDurability(spec.durabilityFactor()));
            return new ArmorItem(material, type, fire ? p.fireResistant() : p);
        });
    }

    static ArmorSet armor(String prefix, Holder<ArmorMaterial> material, AnomalousMaterials.ArmorSpec spec, boolean fire) {
        return new ArmorSet(piece(prefix + "_helmet", material, spec, ArmorItem.Type.HELMET, fire),
                piece(prefix + "_chestplate", material, spec, ArmorItem.Type.CHESTPLATE, fire),
                piece(prefix + "_leggings", material, spec, ArmorItem.Type.LEGGINGS, fire),
                piece(prefix + "_boots", material, spec, ArmorItem.Type.BOOTS, fire));
    }

    public static final ArmorSet LEATHER_ARMOR = armor("leather", AnomalousMaterials.LEATHER_ARMOR, AnomalousMaterials.LEATHER_SPEC, false);
    public static final ArmorSet CHAINMAIL_ARMOR = armor("chainmail", AnomalousMaterials.CHAINMAIL_ARMOR, AnomalousMaterials.CHAINMAIL_SPEC, false);
    public static final ArmorSet IRON_ARMOR = armor("iron", AnomalousMaterials.IRON_ARMOR, AnomalousMaterials.IRON_SPEC, false);
    public static final ArmorSet GOLDEN_ARMOR = armor("golden", AnomalousMaterials.GOLD_ARMOR, AnomalousMaterials.GOLD_SPEC, false);
    public static final ArmorSet DIAMOND_ARMOR = armor("diamond", AnomalousMaterials.DIAMOND_ARMOR, AnomalousMaterials.DIAMOND_SPEC, false);
    public static final ArmorSet NETHERITE_ARMOR = armor("netherite", AnomalousMaterials.NETHERITE_ARMOR, AnomalousMaterials.NETHERITE_SPEC, true);

    /** Casco: como o vanilla, 10 s de respiracao aquatica fora d'agua (o vanilla so reconhece o casco vanilla). */
    public static class TurtleShell extends ArmorItem {
        public TurtleShell(Holder<ArmorMaterial> material, Properties p) { super(material, Type.HELMET, p); }

        @Override
        public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
            if (level.isClientSide || !(entity instanceof Player player)) return;
            if (player.getItemBySlot(EquipmentSlot.HEAD) != stack) return;
            if (!player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 200, 0, false, false, true));
            }
        }
    }

    public static final DeferredItem<TurtleShell> TURTLE_HELMET = reg("turtle_helmet", () -> new TurtleShell(AnomalousMaterials.TURTLE_ARMOR,
            new Item.Properties().durability(ArmorItem.Type.HELMET.getDurability(AnomalousMaterials.TURTLE_SPEC.durabilityFactor()))));

    public static List<DeferredItem<? extends Item>> creative() { return Collections.unmodifiableList(CREATIVE_LIST); }

    public static List<ToolSet> toolSets() {
        return List.of(WOODEN_TOOLS, STONE_TOOLS, IRON_TOOLS, GOLDEN_TOOLS, DIAMOND_TOOLS, NETHERITE_TOOLS);
    }

    public static List<ArmorSet> armorSets() {
        return List.of(LEATHER_ARMOR, CHAINMAIL_ARMOR, IRON_ARMOR, GOLDEN_ARMOR, DIAMOND_ARMOR, NETHERITE_ARMOR);
    }

    static void bootstrap() {}
}
