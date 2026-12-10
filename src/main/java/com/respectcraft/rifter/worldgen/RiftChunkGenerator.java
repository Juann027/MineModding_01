package com.respectcraft.rifter.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.rifter.resonance.GenerationProfile;
import com.respectcraft.rifter.resonance.ResonanceProperty;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.core.RegistryAccess;

/**
 * Native experimental provider (Dimension Rifter Phase 2): chunk generator of the pre-registered level {@code
 * respectcraft:rift_experimental}. Every allocated procedural destination is a region of this one level
 * ({@link RiftRegions}); its terrain comes only from the destination's stored {@link GenerationProfile} through
 * {@link RiftTerrain} (algorithm stamped per region, see {@link RiftTerrain#ALGORITHM}), its biomes from {@link RiftBiomeSource}, its decoration from those vanilla
 * biomes. Unallocated space is void. No runtime level registration, no synchronous generation: the chunk system calls
 * this on its own workers when the Rifter's ticket asks for chunks.
 *
 * <p>Consumed beyond the terrain: {@code resources.ores}/{@code resources.rare} (extra ore veins), {@code creatures.density}
 * (chunk-generation animal passes) and {@code creatures.hostility} (below 0.25 the region has no natural monster spawns).
 * Vanilla structures are not generated here (structure parameters are persisted only).
 */
public final class RiftChunkGenerator extends ChunkGenerator {
    public static final MapCodec<RiftChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource)).apply(i, RiftChunkGenerator::new));

    private volatile RiftRegionTable table = new RiftRegionTable();
    private final Map<String, BlockState> blocks = new ConcurrentHashMap<>();

    public RiftChunkGenerator(BiomeSource biomeSource) {
        super(biomeSource);
    }

    /** Called when the level loads (before any chunk of it is generated). */
    public void attach(RiftRegionTable table) {
        this.table = table;
        if (getBiomeSource() instanceof RiftBiomeSource b) b.attach(table);
    }

    public RiftRegionTable table() { return table; }

    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> lookup, RandomState randomState, long seed) {
        // No vanilla structure sets (and no stronghold ring search over this biome source).
        return ChunkGeneratorStructureState.createForFlat(randomState, seed, getBiomeSource(), Stream.<Holder<StructureSet>>empty());
    }

    @Override
    public void createStructures(RegistryAccess access, ChunkGeneratorStructureState state, StructureManager manager, ChunkAccess chunk,
                                 StructureTemplateManager templates) {}

    BlockState block(String id, BlockState fallback) {
        return blocks.computeIfAbsent(id + "|" + fallback, k -> {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            Block b = rl == null ? null : BuiltInRegistries.BLOCK.getOptional(rl).orElse(null);
            return b == null || b == Blocks.AIR ? fallback : b.defaultBlockState();
        });
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        int bx = pos.getMinBlockX(), bz = pos.getMinBlockZ();
        int region = RiftRegions.indexOf(bx + 8, bz + 8);
        RiftTerrain t = table.resolve(region, bx + 8, bz + 8);
        if (t == null) return CompletableFuture.completedFuture(chunk);
        GenerationProfile p = t.profile;
        BlockState stone = block(p.block("stone", "minecraft:stone"), Blocks.STONE.defaultBlockState());
        BlockState deep = block(p.block("deep", "minecraft:deepslate"), Blocks.DEEPSLATE.defaultBlockState());
        BlockState archTop = block(p.block("top", "minecraft:grass_block"), Blocks.GRASS_BLOCK.defaultBlockState());
        BlockState archFiller = block(p.block("filler", "minecraft:dirt"), Blocks.DIRT.defaultBlockState());
        BlockState fluid = t.lavaSea() ? Blocks.LAVA.defaultBlockState() : block(p.block("fluid", "minecraft:water"), Blocks.WATER.defaultBlockState());
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        Heightmap ocean = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int minY = chunk.getMinBuildHeight(), maxY = chunk.getMaxBuildHeight() - 1;
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = bx + lx, z = bz + lz;
                RiftTerrain.Column c = t.column(x, z);
                GenerationProfile.BiomeEntry be = p.biomes().get(t.biomeIndex(x, z));
                BlockState top = be.top().map(id -> block(id, archTop)).orElse(archTop);
                BlockState filler = be.filler().map(id -> block(id, archFiller)).orElse(archFiller);
                if (c.hasGround()) {
                    int g = Math.min(maxY, c.ground());
                    for (int y = minY; y <= g; y++) {
                        BlockState s;
                        if (y == minY) s = bedrock;
                        else if (t.cave(x, y, z, g)) continue;
                        else if (y == g) s = g >= c.sea() ? top : filler;
                        else if (y >= g - 3) s = filler;
                        else s = y < 16 ? deep : stone;
                        set(chunk, m, lx, y, lz, s, ocean, surface);
                    }
                    for (int y = g + 1; y <= Math.min(maxY, c.sea()); y++) {
                        BlockState s = y == c.sea() && t.frozenSea() && !t.lavaSea() ? Blocks.ICE.defaultBlockState() : fluid;
                        set(chunk, m, lx, y, lz, s, ocean, surface);
                    }
                }
                if (c.hasIsland()) {
                    for (int y = Math.max(minY, c.islandBottom()); y <= Math.min(maxY, c.islandTop()); y++) {
                        BlockState s = y == c.islandTop() ? top : y >= c.islandTop() - 2 ? filler : stone;
                        set(chunk, m, lx, y, lz, s, ocean, surface);
                    }
                }
            }
        }
        placeOres(chunk, t, m, ocean, surface);
        return CompletableFuture.completedFuture(chunk);
    }

    private static void set(ChunkAccess chunk, BlockPos.MutableBlockPos m, int x, int y, int z, BlockState s, Heightmap a, Heightmap b) {
        chunk.setBlockState(m.set(x, y, z), s, false);
        a.update(x, y, z, s);
        b.update(x, y, z, s);
    }

    /** Ore veins of {@link RiftTerrain#veins} (pure, algorithm v1): only stone-like blocks are replaced. */
    void placeOres(ChunkAccess chunk, RiftTerrain t, BlockPos.MutableBlockPos m, Heightmap a, Heightmap b) {
        ChunkPos pos = chunk.getPos();
        for (RiftTerrain.Vein v : t.veins(pos.x, pos.z)) {
            boolean deepZone = v.y() < 16;
            Block base = switch (v.kind()) {
                case RiftTerrain.ORE_EMERALD -> Blocks.EMERALD_ORE;
                case RiftTerrain.ORE_DIAMOND -> deepZone ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DIAMOND_ORE;
                case RiftTerrain.ORE_COAL -> deepZone ? Blocks.DEEPSLATE_COAL_ORE : Blocks.COAL_ORE;
                case RiftTerrain.ORE_IRON -> deepZone ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE;
                case RiftTerrain.ORE_COPPER -> deepZone ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.COPPER_ORE;
                default -> deepZone ? Blocks.DEEPSLATE_GOLD_ORE : Blocks.GOLD_ORE;
            };
            BlockState ore = base.defaultBlockState();
            int x = v.x(), y = v.y(), z = v.z();
            for (int step : v.walk()) {
                if (x >= 0 && x < 16 && z >= 0 && z < 16 && y > chunk.getMinBuildHeight()) {
                    BlockState here = chunk.getBlockState(m.set(x, y, z));
                    if (here.is(Blocks.STONE) || here.is(Blocks.DEEPSLATE) || here.is(Blocks.BASALT) || here.is(Blocks.BLACKSTONE)
                            || here.is(Blocks.END_STONE) || here.is(Blocks.CALCITE) || here.is(Blocks.TUFF)) {
                        set(chunk, m, x, y, z, ore, a, b);
                    }
                }
                switch (step) {
                    case 0 -> x++;
                    case 1 -> x--;
                    case 2 -> z++;
                    case 3 -> z--;
                    case 4 -> y++;
                    default -> y--;
                }
            }
        }
    }

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomeManager, StructureManager structureManager,
                             ChunkAccess chunk, GenerationStep.Carving step) {}

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structureManager, RandomState random, ChunkAccess chunk) {}

    /** {@code creatures.density}: 0–3 vanilla chunk-generation animal passes from the region's biome. */
    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
        ChunkPos pos = level.getCenter();
        RiftTerrain t = table.terrain(RiftRegions.indexOf(pos.getMiddleBlockX(), pos.getMiddleBlockZ()));
        if (t == null) return;
        int passes = (int) Math.round(t.profile.get(ResonanceProperty.DENSITY) * 3);
        Holder<Biome> biome = level.getBiome(pos.getWorldPosition().atY(level.getMaxBuildHeight() - 1));
        for (int i = 0; i < passes; i++) {
            // Each pass its own decoration seed (Phase 2 reused one, so every pass placed the same group on the same spot).
            WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
            r.setDecorationSeed(level.getSeed() + i * 0x2545F4914F6CDD1DL, pos.getMinBlockX(), pos.getMinBlockZ());
            NaturalSpawner.spawnMobsForChunkGeneration(level, biome, pos, r);
        }
    }

    /** {@code creatures.hostility} below 0.25: no natural monster spawns in the region. */
    @Override
    public WeightedRandomList<MobSpawnSettings.SpawnerData> getMobsAt(Holder<Biome> biome, StructureManager structureManager, MobCategory category, BlockPos pos) {
        if (category == MobCategory.MONSTER) {
            RiftTerrain t = table.terrain(RiftRegions.indexOf(pos.getX(), pos.getZ()));
            if (t == null || t.profile.get(ResonanceProperty.HOSTILITY) < 0.25) return WeightedRandomList.create();
        }
        return super.getMobsAt(biome, structureManager, category, pos);
    }

    @Override public int getGenDepth() { return RiftTerrain.HEIGHT; }

    @Override public int getSeaLevel() { return 63; }

    @Override public int getMinY() { return RiftTerrain.MIN_Y; }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        RiftTerrain t = table.terrain(RiftRegions.indexOf(x, z));
        if (t == null) return level.getMinBuildHeight();
        RiftTerrain.Column c = t.column(x, z);
        int top = level.getMinBuildHeight();
        if (c.hasGround()) top = Math.max(top, (type.isOpaque().test(Blocks.WATER.defaultBlockState()) ? Math.max(c.ground(), c.sea()) : c.ground()) + 1);
        if (c.hasIsland()) top = Math.max(top, c.islandTop() + 1);
        return top;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState random) {
        BlockState[] states = new BlockState[height.getHeight()];
        java.util.Arrays.fill(states, Blocks.AIR.defaultBlockState());
        RiftTerrain t = table.terrain(RiftRegions.indexOf(x, z));
        if (t != null) {
            RiftTerrain.Column c = t.column(x, z);
            int min = height.getMinBuildHeight();
            if (c.hasGround()) {
                for (int y = min; y <= Math.min(c.ground(), height.getMaxBuildHeight() - 1); y++) states[y - min] = Blocks.STONE.defaultBlockState();
                for (int y = Math.max(min, c.ground() + 1); y <= Math.min(c.sea(), height.getMaxBuildHeight() - 1); y++) states[y - min] = Blocks.WATER.defaultBlockState();
            }
            if (c.hasIsland()) {
                for (int y = Math.max(min, c.islandBottom()); y <= Math.min(c.islandTop(), height.getMaxBuildHeight() - 1); y++) states[y - min] = Blocks.STONE.defaultBlockState();
            }
        }
        return new NoiseColumn(height.getMinBuildHeight(), states);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        int region = RiftRegions.indexOf(pos.getX(), pos.getZ());
        RiftTerrain t = table.terrain(region);
        info.add("Rift region " + region + (t == null ? " (void)" : " " + t.profile.archetype() + " seed " + t.profile.seed()));
    }
}
