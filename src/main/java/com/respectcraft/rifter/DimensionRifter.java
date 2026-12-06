package com.respectcraft.rifter;

import com.respectcraft.RespectCraft;
import com.respectcraft.registry.ModBlocks;
import com.respectcraft.registry.ModItems;
import com.respectcraft.rifter.block.DimensionRifterBlock;
import com.respectcraft.rifter.block.DimensionRifterBlockEntity;
import com.respectcraft.rifter.block.DimensionRifterItem;
import com.respectcraft.rifter.menu.DimensionRifterMenu;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registry holders of the Dimension Rifter (Dimension Rifter Phase 1). Ids are persistent:
 * {@code respectcraft:dimension_rifter} (block, item, block entity, menu), {@code respectcraft:dimensional_key}.
 */
public final class DimensionRifter {
    private DimensionRifter() {}

    public static final String ID = "dimension_rifter";

    /** FX anchor bones of the delivered model (empty bones, for presentation only; checked by the self-test). */
    public static final List<String> FX_ANCHORS = List.of("fx_core", "fx_rift_origin", "fx_energy_emission",
            "fx_key_insert", "fx_console", "fx_ground_sigil");

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, RespectCraft.MOD_ID);

    public static final DeferredBlock<DimensionRifterBlock> BLOCK = ModBlocks.BLOCKS.register(ID,
            () -> new DimensionRifterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .strength(5.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.NETHERITE_BLOCK)
                    .lightLevel(state -> 7)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)
                    .isRedstoneConductor((s, l, p) -> false)
                    .isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DimensionRifterBlockEntity>> BLOCK_ENTITY =
            ModBlocks.BLOCK_ENTITY_TYPES.register(ID,
                    () -> BlockEntityType.Builder.of(DimensionRifterBlockEntity::new, BLOCK.get()).build(null));

    public static final DeferredItem<DimensionRifterItem> ITEM = ModItems.ITEMS.register(ID,
            () -> new DimensionRifterItem(BLOCK.get(), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    public static final DeferredItem<DimensionalKeyItem> DIMENSIONAL_KEY = ModItems.ITEMS.register("dimensional_key",
            () -> new DimensionalKeyItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    public static final DeferredHolder<MenuType<?>, MenuType<DimensionRifterMenu>> MENU = MENUS.register(ID,
            () -> IMenuTypeExtension.create(DimensionRifterMenu::fromNetwork));

    /** Called from the mod constructor before the shared registers are attached to the bus. */
    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }
}
