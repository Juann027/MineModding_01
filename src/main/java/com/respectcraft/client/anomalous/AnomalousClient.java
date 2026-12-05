package com.respectcraft.client.anomalous;

import com.mojang.blaze3d.vertex.PoseStack;
import com.respectcraft.RespectCraft;
import com.respectcraft.anomalous.AnomalousBlockTypes;
import com.respectcraft.anomalous.AnomalousBlocks;
import com.respectcraft.anomalous.AnomalousFluids;
import com.respectcraft.anomalous.AnomalousItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.item.ItemPropertyFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * So cliente: a expansao Anomalous (Etapa 4.15.6). Pacote de texturas gerado na hora ({@link AnomalousTexturePack}),
 * placa, bau e cama com textura Anomalous, agua (texturas classicas sem tint), predicados vanilla (arco, vara,
 * relogio de 64 quadros) e o tingimento do couro. Grama, folhas e vitoria-regia ja vem coloridas: sem cor de bioma.
 */
public final class AnomalousClient {
    private AnomalousClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(AnomalousTexturePack::onAddPackFinders);
        modBus.addListener(AnomalousClient::onClientSetup);
        modBus.addListener(AnomalousClient::onRenderers);
        modBus.addListener(AnomalousClient::onItemColors);
        modBus.addListener(AnomalousClient::onClientExtensions);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            Sheets.addWoodType(AnomalousBlocks.WOOD);
            ItemBlockRenderTypes.setRenderLayer(AnomalousFluids.WATER.get(), RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(AnomalousFluids.FLOWING_WATER.get(), RenderType.translucent());
            // Mesmas funcoes do vanilla (registradas para os itens vanilla), agora tambem nos Anomalous.
            copy(Items.BOW, AnomalousItems.BOW.get(), "pull", "pulling");
            copy(Items.FISHING_ROD, AnomalousItems.FISHING_ROD.get(), "cast");
            copy(Items.CLOCK, AnomalousItems.CLOCK.get(), "time");
        });
    }

    private static void copy(Item vanilla, Item ours, String... names) {
        for (String n : names) {
            ResourceLocation id = ResourceLocation.withDefaultNamespace(n);
            ItemPropertyFunction f = ItemProperties.getProperty(new ItemStack(vanilla), id);
            if (f instanceof net.minecraft.client.renderer.item.ClampedItemPropertyFunction c) ItemProperties.register(ours, id, c);
            else if (f != null) ItemProperties.register(ours, id, (s, l, e, seed) -> f.call(s, l, e, seed));
            else RespectCraft.LOGGER.warn("RespectCraft: vanilla item property {} missing for {}", id, vanilla);
        }
    }

    private static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(AnomalousBlocks.SIGN_BE.get(), SignRenderer::new);
        event.registerBlockEntityRenderer(AnomalousBlocks.CHEST_BE.get(), AnomalousRenderers.Chest::new);
        event.registerBlockEntityRenderer(AnomalousBlocks.BED_BE.get(), AnomalousRenderers.Bed::new);
    }

    /** Couro tingivel: camada 0 com a cor do item (padrao do vanilla), sobreposicao sem cor. */
    private static void onItemColors(RegisterColorHandlersEvent.Item event) {
        var set = AnomalousItems.LEATHER_ARMOR;
        event.register((stack, tint) -> tint > 0 ? -1 : DyedItemColor.getOrDefault(stack, -6265536),
                set.helmet().get(), set.chestplate().get(), set.leggings().get(), set.boots().get());
    }

    private static void onClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            private final ResourceLocation still = RespectCraft.id("block/time_warp/anomalous_water_still");
            private final ResourceLocation flow = RespectCraft.id("block/time_warp/anomalous_water_flow");
            private final ResourceLocation overlay = RespectCraft.id("block/time_warp/anomalous_water_overlay");

            @Override public ResourceLocation getStillTexture() { return still; }
            @Override public ResourceLocation getFlowingTexture() { return flow; }
            @Override public ResourceLocation getOverlayTexture() { return overlay; }
            @Override public int getTintColor() { return 0xFFFFFFFF; }
        }, AnomalousFluids.WATER_TYPE.get());
        event.registerItem(entityItem(() -> new AnomalousBlockTypes.ChestBE(BlockPos.ZERO, AnomalousBlocks.CHEST.get().defaultBlockState())),
                AnomalousItems.CHEST.get());
        event.registerItem(entityItem(() -> new AnomalousBlockTypes.BedBE(BlockPos.ZERO, AnomalousBlocks.RED_BED.get().defaultBlockState())),
                AnomalousItems.RED_BED.get());
    }

    /** Item de bloco com block entity (bau, cama): desenha o block entity, como o BEWLR vanilla faz com os vanilla. */
    private static IClientItemExtensions entityItem(java.util.function.Supplier<BlockEntity> factory) {
        return new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    Minecraft mc = Minecraft.getInstance();
                    renderer = new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()) {
                        private BlockEntity be;

                        @Override
                        public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers,
                                                 int light, int overlay) {
                            if (be == null) be = factory.get();
                            mc.getBlockEntityRenderDispatcher().renderItem(be, pose, buffers, light, overlay);
                        }
                    };
                }
                return renderer;
            }
        };
    }
}
