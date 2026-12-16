# biome

No Java code. Since Stage 4.9 the mod's biomes are **data**: `data/respectcraft/worldgen/biome/` (currently only
`twisted_wilds`, the Inverted Realm biome) with the features in `worldgen/configured_feature` and `worldgen/placed_feature`.
A new biome goes in there as JSON; this folder only receives code if a biome needs its own logic.
