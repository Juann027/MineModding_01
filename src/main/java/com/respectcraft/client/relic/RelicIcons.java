package com.respectcraft.client.relic;

import com.respectcraft.RespectCraft;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicItems;
import com.respectcraft.relic.Relics;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

/**
 * Icones proprios por tipo de reliquia (Etapa 4.17). Uma definicao com {@code visual.icon_texture} ganha o modelo de
 * item de mesmo id ({@code models/<caminho>.json}, gerado pelo importador): o item {@code respectcraft:relic} resolve
 * o modelo pela definicao da pilha (a mesma regra para inventario, mao e menu K) e o sprite fica no atlas de blocos,
 * entao PNG + .png.mcmeta animam como qualquer item vanilla. Sem {@code icon_texture} vale o indice antigo
 * ({@code respectcraft:relic_icon}). Trocar o icone = trocar o PNG; nenhuma linha de codigo.
 */
public final class RelicIcons {
    private static final Map<ResourceLocation, BakedModel> MODELS = new HashMap<>();

    private RelicIcons() {}

    private static ModelResourceLocation location(ResourceLocation icon) { return ModelResourceLocation.standalone(icon); }

    static void registerModels(ModelEvent.RegisterAdditional event) {
        for (RelicDefinition def : Relics.all()) def.visual().iconTexture().ifPresent(icon -> event.register(location(icon)));
    }

    static void bake(ModelEvent.ModifyBakingResult event) {
        MODELS.clear();
        for (RelicDefinition def : Relics.all()) def.visual().iconTexture().ifPresent(icon -> {
            BakedModel m = event.getModels().get(location(icon));
            if (m != null) MODELS.put(icon, m);
            else RespectCraft.LOGGER.warn("Relic {}: icon model {} not found", def.id(), icon);
        });
        ModelResourceLocation item = ModelResourceLocation.inventory(RespectCraft.id("relic"));
        BakedModel base = event.getModels().get(item);
        if (base == null) return;
        ItemOverrides original = base.getOverrides();
        ItemOverrides perType = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                RelicDefinition def = RelicItems.definition(stack);
                if (def != null && def.visual().iconTexture().isPresent()) {
                    BakedModel own = MODELS.get(def.visual().iconTexture().get());
                    if (own != null) return own;
                }
                return original.resolve(model, stack, level, entity, seed);
            }
        };
        event.getModels().put(item, new BakedModelWrapper<>(base) {
            @Override
            public ItemOverrides getOverrides() { return perType; }
        });
    }

    /** Sprite do icone no atlas (animado pelo atlas), ou null se o tipo nao tem icone proprio ou o PNG falta. */
    public static TextureAtlasSprite sprite(RelicDefinition def) {
        if (def == null || def.visual().iconTexture().isEmpty()) return null;
        TextureAtlasSprite s = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(def.visual().iconTexture().get());
        return s == null || s.contents().name().equals(MissingTextureAtlasSprite.getLocation()) ? null : s;
    }

    /** Validacao de assets (comando): o icone proprio existe e foi assado. */
    public static boolean iconReady(RelicDefinition def) {
        return def.visual().iconTexture().isEmpty() || (MODELS.containsKey(def.visual().iconTexture().get()) && sprite(def) != null);
    }
}
