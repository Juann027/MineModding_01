package com.respectcraft.anomalous;

import com.respectcraft.RespectCraft;
import com.respectcraft.registry.ModBlocks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ColorRGBA;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.DeadBushBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.PoweredBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Blocos Anomalous do Time Warp (Etapa 4.15.6): ids {@code respectcraft:anomalous_*}, nomes "Anomalous ...", texturas
 * geradas no cliente ({@code client.anomalous.AnomalousTexturePack}). Propriedades copiadas do bloco vanilla
 * equivalente (dureza, som, luz, ferramenta certa); o que o vanilla amarra a blocos vanilla fica em
 * {@link AnomalousBlockTypes}. Sons e comportamento de portas/alcapoes/botoes = {@code BlockSetType} vanilla.
 */
public final class AnomalousBlocks {
    private AnomalousBlocks() {}

    /** Placa: {@code respectcraft:anomalous_oak} (textura {@code entity/signs/anomalous_oak}, servida pelo pacote). */
    public static final WoodType WOOD = WoodType.register(new WoodType(RespectCraft.MOD_ID + ":anomalous_oak", BlockSetType.OAK));
    public static final ResourceKey<ConfiguredFeature<?, ?>> OAK_TREE = ResourceKey.create(Registries.CONFIGURED_FEATURE,
            RespectCraft.id("time_warp/anomalous_oak"));
    public static final TreeGrower OAK_GROWER = new TreeGrower(RespectCraft.MOD_ID + ":anomalous_oak", Optional.empty(),
            Optional.of(OAK_TREE), Optional.empty());

    /** Todos os blocos na ordem de registro (aba criativa, testes). */
    static final List<DeferredBlock<? extends Block>> ALL = new ArrayList<>();

    static <B extends Block> DeferredBlock<B> reg(String name, Supplier<B> block) {
        DeferredBlock<B> b = ModBlocks.BLOCKS.register("anomalous_" + name, block);
        ALL.add(b);
        return b;
    }

    static Properties copy(Block vanilla) { return Properties.ofFullCopy(vanilla); }

    static DeferredBlock<Block> simple(String name, Block vanilla) { return reg(name, () -> new Block(copy(vanilla))); }

    static DeferredBlock<DropExperienceBlock> ore(String name, Block vanilla, IntProvider xp) {
        return reg(name, () -> new DropExperienceBlock(xp, copy(vanilla)));
    }

    static DeferredBlock<StairBlock> stairs(String name, Supplier<? extends Block> base, Block vanilla) {
        return reg(name, () -> new StairBlock(base.get().defaultBlockState(), copy(vanilla)));
    }

    static DeferredBlock<SlabBlock> slab(String name, Block vanilla) { return reg(name, () -> new SlabBlock(copy(vanilla))); }

    static DeferredBlock<WallBlock> wall(String name, Block vanilla) { return reg(name, () -> new WallBlock(copy(vanilla).forceSolidOn())); }

    // ------------------------------------------------------------------------------------------------ terreno
    public static final DeferredBlock<Block> DIRT = simple("dirt", Blocks.DIRT);
    public static final DeferredBlock<AnomalousBlockTypes.Grass> GRASS_BLOCK = reg("grass_block",
            () -> new AnomalousBlockTypes.Grass(copy(Blocks.GRASS_BLOCK)));
    public static final DeferredBlock<AnomalousBlockTypes.Farmland> FARMLAND = reg("farmland",
            () -> new AnomalousBlockTypes.Farmland(copy(Blocks.FARMLAND)));
    public static final DeferredBlock<Block> STONE = simple("stone", Blocks.STONE);
    public static final DeferredBlock<Block> COBBLESTONE = simple("cobblestone", Blocks.COBBLESTONE);
    public static final DeferredBlock<Block> MOSSY_COBBLESTONE = simple("mossy_cobblestone", Blocks.MOSSY_COBBLESTONE);
    public static final DeferredBlock<ColoredFallingBlock> SAND = reg("sand",
            () -> new ColoredFallingBlock(new ColorRGBA(14406560), copy(Blocks.SAND)));
    public static final DeferredBlock<ColoredFallingBlock> GRAVEL = reg("gravel",
            () -> new ColoredFallingBlock(new ColorRGBA(-8356741), copy(Blocks.GRAVEL)));
    public static final DeferredBlock<Block> CLAY = simple("clay", Blocks.CLAY);
    public static final DeferredBlock<Block> SANDSTONE = simple("sandstone", Blocks.SANDSTONE);
    public static final DeferredBlock<Block> BEDROCK = simple("bedrock", Blocks.BEDROCK);
    public static final DeferredBlock<Block> OBSIDIAN = simple("obsidian", Blocks.OBSIDIAN);
    public static final DeferredBlock<Block> SNOW = simple("snow", Blocks.SNOW_BLOCK);
    public static final DeferredBlock<AnomalousBlockTypes.Ice> ICE = reg("ice", () -> new AnomalousBlockTypes.Ice(copy(Blocks.ICE)));

    // ------------------------------------------------------------------------------------------------ minerios e blocos de minerio
    public static final DeferredBlock<DropExperienceBlock> COAL_ORE = ore("coal_ore", Blocks.COAL_ORE, UniformInt.of(0, 2));
    public static final DeferredBlock<DropExperienceBlock> IRON_ORE = ore("iron_ore", Blocks.IRON_ORE, ConstantInt.of(0));
    public static final DeferredBlock<DropExperienceBlock> COPPER_ORE = ore("copper_ore", Blocks.COPPER_ORE, ConstantInt.of(0));
    public static final DeferredBlock<DropExperienceBlock> GOLD_ORE = ore("gold_ore", Blocks.GOLD_ORE, ConstantInt.of(0));
    public static final DeferredBlock<RedStoneOreBlock> REDSTONE_ORE = reg("redstone_ore", () -> new RedStoneOreBlock(copy(Blocks.REDSTONE_ORE)));
    public static final DeferredBlock<DropExperienceBlock> LAPIS_ORE = ore("lapis_ore", Blocks.LAPIS_ORE, UniformInt.of(2, 5));
    public static final DeferredBlock<DropExperienceBlock> DIAMOND_ORE = ore("diamond_ore", Blocks.DIAMOND_ORE, UniformInt.of(3, 7));
    public static final DeferredBlock<DropExperienceBlock> EMERALD_ORE = ore("emerald_ore", Blocks.EMERALD_ORE, UniformInt.of(3, 7));
    public static final DeferredBlock<Block> COAL_BLOCK = simple("coal_block", Blocks.COAL_BLOCK);
    public static final DeferredBlock<Block> IRON_BLOCK = simple("iron_block", Blocks.IRON_BLOCK);
    public static final DeferredBlock<Block> COPPER_BLOCK = reg("copper_block", () -> new Block(copy(Blocks.COPPER_BLOCK)));
    public static final DeferredBlock<Block> GOLD_BLOCK = simple("gold_block", Blocks.GOLD_BLOCK);
    public static final DeferredBlock<PoweredBlock> REDSTONE_BLOCK = reg("redstone_block", () -> new PoweredBlock(copy(Blocks.REDSTONE_BLOCK)));
    public static final DeferredBlock<Block> LAPIS_BLOCK = simple("lapis_block", Blocks.LAPIS_BLOCK);
    public static final DeferredBlock<Block> DIAMOND_BLOCK = simple("diamond_block", Blocks.DIAMOND_BLOCK);
    public static final DeferredBlock<Block> EMERALD_BLOCK = simple("emerald_block", Blocks.EMERALD_BLOCK);
    public static final DeferredBlock<Block> NETHERITE_BLOCK = simple("netherite_block", Blocks.NETHERITE_BLOCK);

    // ------------------------------------------------------------------------------------------------ madeira
    public static final DeferredBlock<RotatedPillarBlock> OAK_LOG = reg("oak_log", () -> new RotatedPillarBlock(copy(Blocks.OAK_LOG)));
    public static final DeferredBlock<RotatedPillarBlock> OAK_WOOD = reg("oak_wood", () -> new RotatedPillarBlock(copy(Blocks.OAK_WOOD)));
    public static final DeferredBlock<Block> OAK_PLANKS = simple("oak_planks", Blocks.OAK_PLANKS);
    public static final DeferredBlock<LeavesBlock> OAK_LEAVES = reg("oak_leaves", () -> new LeavesBlock(copy(Blocks.OAK_LEAVES)));
    public static final DeferredBlock<SaplingBlock> OAK_SAPLING = reg("oak_sapling", () -> new SaplingBlock(OAK_GROWER, copy(Blocks.OAK_SAPLING)));
    public static final DeferredBlock<StairBlock> OAK_STAIRS = stairs("oak_stairs", OAK_PLANKS, Blocks.OAK_STAIRS);
    public static final DeferredBlock<SlabBlock> OAK_SLAB = slab("oak_slab", Blocks.OAK_SLAB);
    public static final DeferredBlock<FenceBlock> OAK_FENCE = reg("oak_fence", () -> new FenceBlock(copy(Blocks.OAK_FENCE)));
    public static final DeferredBlock<FenceGateBlock> OAK_FENCE_GATE = reg("oak_fence_gate", () -> new FenceGateBlock(WoodType.OAK, copy(Blocks.OAK_FENCE_GATE)));
    public static final DeferredBlock<DoorBlock> OAK_DOOR = reg("oak_door", () -> new DoorBlock(BlockSetType.OAK, copy(Blocks.OAK_DOOR)));
    public static final DeferredBlock<TrapDoorBlock> OAK_TRAPDOOR = reg("oak_trapdoor", () -> new TrapDoorBlock(BlockSetType.OAK, copy(Blocks.OAK_TRAPDOOR)));
    public static final DeferredBlock<ButtonBlock> OAK_BUTTON = reg("oak_button", () -> new ButtonBlock(BlockSetType.OAK, 30, copy(Blocks.OAK_BUTTON)));
    public static final DeferredBlock<PressurePlateBlock> OAK_PRESSURE_PLATE = reg("oak_pressure_plate",
            () -> new PressurePlateBlock(BlockSetType.OAK, copy(Blocks.OAK_PRESSURE_PLATE)));
    public static final DeferredBlock<LadderBlock> LADDER = reg("ladder", () -> new LadderBlock(copy(Blocks.LADDER)));
    public static final DeferredBlock<AnomalousBlockTypes.StandingSign> OAK_SIGN = reg("oak_sign",
            () -> new AnomalousBlockTypes.StandingSign(WOOD, copy(Blocks.OAK_SIGN)));
    public static final DeferredBlock<AnomalousBlockTypes.WallSign> OAK_WALL_SIGN = reg("oak_wall_sign",
            () -> new AnomalousBlockTypes.WallSign(WOOD, copy(Blocks.OAK_WALL_SIGN).lootFrom(OAK_SIGN)));

    // ------------------------------------------------------------------------------------------------ pedra trabalhada
    public static final DeferredBlock<Block> STONE_BRICKS = simple("stone_bricks", Blocks.STONE_BRICKS);
    public static final DeferredBlock<Block> BRICKS = simple("bricks", Blocks.BRICKS);
    public static final DeferredBlock<StairBlock> COBBLESTONE_STAIRS = stairs("cobblestone_stairs", COBBLESTONE, Blocks.COBBLESTONE_STAIRS);
    public static final DeferredBlock<SlabBlock> COBBLESTONE_SLAB = slab("cobblestone_slab", Blocks.COBBLESTONE_SLAB);
    public static final DeferredBlock<WallBlock> COBBLESTONE_WALL = wall("cobblestone_wall", Blocks.COBBLESTONE_WALL);
    public static final DeferredBlock<StairBlock> MOSSY_COBBLESTONE_STAIRS = stairs("mossy_cobblestone_stairs", MOSSY_COBBLESTONE, Blocks.MOSSY_COBBLESTONE_STAIRS);
    public static final DeferredBlock<SlabBlock> MOSSY_COBBLESTONE_SLAB = slab("mossy_cobblestone_slab", Blocks.MOSSY_COBBLESTONE_SLAB);
    public static final DeferredBlock<WallBlock> MOSSY_COBBLESTONE_WALL = wall("mossy_cobblestone_wall", Blocks.MOSSY_COBBLESTONE_WALL);
    public static final DeferredBlock<StairBlock> STONE_STAIRS = stairs("stone_stairs", STONE, Blocks.STONE_STAIRS);
    public static final DeferredBlock<SlabBlock> STONE_SLAB = slab("stone_slab", Blocks.STONE_SLAB);
    public static final DeferredBlock<StairBlock> STONE_BRICK_STAIRS = stairs("stone_brick_stairs", STONE_BRICKS, Blocks.STONE_BRICK_STAIRS);
    public static final DeferredBlock<SlabBlock> STONE_BRICK_SLAB = slab("stone_brick_slab", Blocks.STONE_BRICK_SLAB);
    public static final DeferredBlock<WallBlock> STONE_BRICK_WALL = wall("stone_brick_wall", Blocks.STONE_BRICK_WALL);
    public static final DeferredBlock<StairBlock> BRICK_STAIRS = stairs("brick_stairs", BRICKS, Blocks.BRICK_STAIRS);
    public static final DeferredBlock<SlabBlock> BRICK_SLAB = slab("brick_slab", Blocks.BRICK_SLAB);
    public static final DeferredBlock<WallBlock> BRICK_WALL = wall("brick_wall", Blocks.BRICK_WALL);
    public static final DeferredBlock<StairBlock> SANDSTONE_STAIRS = stairs("sandstone_stairs", SANDSTONE, Blocks.SANDSTONE_STAIRS);
    public static final DeferredBlock<SlabBlock> SANDSTONE_SLAB = slab("sandstone_slab", Blocks.SANDSTONE_SLAB);
    public static final DeferredBlock<WallBlock> SANDSTONE_WALL = wall("sandstone_wall", Blocks.SANDSTONE_WALL);

    // ------------------------------------------------------------------------------------------------ vidro, la e metal
    public static final DeferredBlock<TransparentBlock> GLASS = reg("glass", () -> new TransparentBlock(copy(Blocks.GLASS)));
    public static final DeferredBlock<IronBarsBlock> GLASS_PANE = reg("glass_pane", () -> new IronBarsBlock(copy(Blocks.GLASS_PANE)));
    public static final DeferredBlock<Block> RED_WOOL = simple("red_wool", Blocks.RED_WOOL);
    public static final DeferredBlock<DoorBlock> IRON_DOOR = reg("iron_door", () -> new DoorBlock(BlockSetType.IRON, copy(Blocks.IRON_DOOR)));
    public static final DeferredBlock<TrapDoorBlock> IRON_TRAPDOOR = reg("iron_trapdoor", () -> new TrapDoorBlock(BlockSetType.IRON, copy(Blocks.IRON_TRAPDOOR)));

    // ------------------------------------------------------------------------------------------------ moveis
    public static final DeferredBlock<AnomalousBlockTypes.CraftingTable> CRAFTING_TABLE = reg("crafting_table",
            () -> new AnomalousBlockTypes.CraftingTable(copy(Blocks.CRAFTING_TABLE)));
    /** Fornalha: o tipo vanilla {@code furnace} aceita este bloco ({@code BlockEntityTypeAddBlocksEvent}). */
    public static final DeferredBlock<FurnaceBlock> FURNACE = reg("furnace", () -> new FurnaceBlock(copy(Blocks.FURNACE)));
    public static final DeferredBlock<AnomalousBlockTypes.Chest> CHEST = reg("chest",
            () -> new AnomalousBlockTypes.Chest(copy(Blocks.CHEST), () -> AnomalousBlocks.CHEST_BE.get()));
    public static final DeferredBlock<AnomalousBlockTypes.Bed> RED_BED = reg("red_bed", () -> new AnomalousBlockTypes.Bed(copy(Blocks.RED_BED)));
    public static final DeferredBlock<TorchBlock> TORCH = reg("torch", () -> new TorchBlock(ParticleTypes.FLAME, copy(Blocks.TORCH)));
    public static final DeferredBlock<WallTorchBlock> WALL_TORCH = reg("wall_torch",
            () -> new WallTorchBlock(ParticleTypes.FLAME, copy(Blocks.WALL_TORCH).lootFrom(TORCH)));

    // ------------------------------------------------------------------------------------------------ plantas
    public static final DeferredBlock<AnomalousBlockTypes.ShortGrass> SHORT_GRASS = reg("short_grass",
            () -> new AnomalousBlockTypes.ShortGrass(copy(Blocks.SHORT_GRASS)));
    public static final DeferredBlock<DoublePlantBlock> TALL_GRASS = reg("tall_grass", () -> new DoublePlantBlock(copy(Blocks.TALL_GRASS)));
    public static final DeferredBlock<FlowerBlock> DANDELION = reg("dandelion", () -> new FlowerBlock(MobEffects.SATURATION, 0.35F, copy(Blocks.DANDELION)));
    public static final DeferredBlock<FlowerBlock> POPPY = reg("poppy", () -> new FlowerBlock(MobEffects.NIGHT_VISION, 5.0F, copy(Blocks.POPPY)));
    public static final DeferredBlock<SugarCaneBlock> SUGAR_CANE = reg("sugar_cane", () -> new SugarCaneBlock(copy(Blocks.SUGAR_CANE)));
    public static final DeferredBlock<AnomalousBlockTypes.Cactus> CACTUS = reg("cactus", () -> new AnomalousBlockTypes.Cactus(copy(Blocks.CACTUS)));
    public static final DeferredBlock<DeadBushBlock> DEAD_BUSH = reg("dead_bush", () -> new DeadBushBlock(copy(Blocks.DEAD_BUSH)));
    public static final DeferredBlock<MushroomBlock> BROWN_MUSHROOM = reg("brown_mushroom",
            () -> new MushroomBlock(TreeFeatures.HUGE_BROWN_MUSHROOM, copy(Blocks.BROWN_MUSHROOM)));
    public static final DeferredBlock<MushroomBlock> RED_MUSHROOM = reg("red_mushroom",
            () -> new MushroomBlock(TreeFeatures.HUGE_RED_MUSHROOM, copy(Blocks.RED_MUSHROOM)));
    public static final DeferredBlock<AnomalousBlockTypes.LilyPad> LILY_PAD = reg("lily_pad", () -> new AnomalousBlockTypes.LilyPad(copy(Blocks.LILY_PAD)));
    public static final DeferredBlock<AnomalousBlockTypes.Wheat> WHEAT = reg("wheat", () -> new AnomalousBlockTypes.Wheat(copy(Blocks.WHEAT)));

    // ------------------------------------------------------------------------------------------------ block entities
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AnomalousBlockTypes.ChestBE>> CHEST_BE =
            ModBlocks.BLOCK_ENTITY_TYPES.register("anomalous_chest",
                    () -> BlockEntityType.Builder.of(AnomalousBlockTypes.ChestBE::new, CHEST.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AnomalousBlockTypes.BedBE>> BED_BE =
            ModBlocks.BLOCK_ENTITY_TYPES.register("anomalous_bed",
                    () -> BlockEntityType.Builder.of(AnomalousBlockTypes.BedBE::new, RED_BED.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AnomalousBlockTypes.SignBE>> SIGN_BE =
            ModBlocks.BLOCK_ENTITY_TYPES.register("anomalous_sign",
                    () -> BlockEntityType.Builder.of(AnomalousBlockTypes.SignBE::new, OAK_SIGN.get(), OAK_WALL_SIGN.get()).build(null));

    public static List<DeferredBlock<? extends Block>> all() { return Collections.unmodifiableList(ALL); }

    static void bootstrap() {}
}
