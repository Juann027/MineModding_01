package com.respectcraft.relic.forge;

import com.respectcraft.RespectCraft;
import com.respectcraft.registry.ModBlocks;
import com.respectcraft.registry.ModItems;
import com.respectcraft.relic.forge.block.ArcaneForgeBlock;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.block.ArcaneForgeItem;
import com.respectcraft.relic.forge.block.ArcaneForgeMenu;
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
 * Registro da Arcane Forge fisica (Etapa 4.18.2). Ids persistentes: {@code respectcraft:arcane_forge} (bloco, item, block
 * entity, menu). Modelo, textura e animacoes sao <b>placeholders</b> (gerados por {@code tools/forge/make_placeholder_assets.py});
 * o modelo final do dono substitui os arquivos sem mudar codigo (clips = {@link ForgePhase}, ancoras = {@link ForgeAnchors}).
 */
public final class ArcaneForge {
    private ArcaneForge() {}

    public static final String ID = "arcane_forge";

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, RespectCraft.MOD_ID);

    public static final DeferredBlock<ArcaneForgeBlock> BLOCK = ModBlocks.BLOCKS.register(ID,
            () -> new ArcaneForgeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(5.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .sound(SoundType.AMETHYST)
                    .lightLevel(state -> 6)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)
                    .isRedstoneConductor((s, l, p) -> false)
                    .isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArcaneForgeBlockEntity>> BLOCK_ENTITY =
            ModBlocks.BLOCK_ENTITY_TYPES.register(ID,
                    () -> BlockEntityType.Builder.of(ArcaneForgeBlockEntity::new, BLOCK.get()).build(null));

    public static final DeferredItem<ArcaneForgeItem> ITEM = ModItems.ITEMS.register(ID,
            () -> new ArcaneForgeItem(BLOCK.get(), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    public static final DeferredHolder<MenuType<?>, MenuType<ArcaneForgeMenu>> MENU = MENUS.register(ID,
            () -> IMenuTypeExtension.create(ArcaneForgeMenu::fromNetwork));

    /** Chamado do construtor do mod antes de os registros comuns irem para o barramento. */
    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }
}
