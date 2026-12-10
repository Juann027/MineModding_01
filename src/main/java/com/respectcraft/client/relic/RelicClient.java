package com.respectcraft.client.relic;

import com.mojang.blaze3d.platform.InputConstants;
import com.respectcraft.RespectCraft;
import com.respectcraft.network.RelicClientCache;
import com.respectcraft.network.RelicNetworking;
import com.respectcraft.relic.RelicAnchor;
import com.respectcraft.relic.RelicCosmeticDef;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicItems;
import com.respectcraft.relic.RelicQuality;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicVisualDef;
import com.respectcraft.relic.Relics;
import com.respectcraft.registry.ModItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Entrada de cliente das reliquias (Etapa 4.14): config de visual, teclas de habilidade (Etapa 4.18.0: cinco, pelas
 * reliquias equipadas com ativa), cor do item (mascara de
 * tingimento = cor da copia), icone do item por tipo, particulas das reliquias equipadas e limpeza no logout. A
 * camada de desenho no jogador e {@link RelicRenderLayer} (registrada em {@code RespectCraftClient.registerPlayerLayers}).
 */
public final class RelicClient {
    /**
     * Teclas de habilidade de reliquia (Etapa 4.18.0): a tecla N aciona a N-esima reliquia EQUIPADA que tem habilidade de
     * tecla, na ordem dos slots (primarios I-III, depois i-v) — slots sem ativa nunca gastam tecla, entao 8 teclas fixas
     * nao sao necessarias ({@link RelicRules#slotForKey}). A 1 em G (livre no vanilla 1.21.1, na RimuLib 1.3.0 e no
     * Calamidade, que usa V); as outras sem tecla ate o jogador escolher em Controles. Os nomes {@code relic_slot_1..3}
     * da 4.14 foram mantidos para as teclas que o jogador ja escolheu continuarem valendo.
     */
    private static final KeyMapping[] SLOT_KEYS = new KeyMapping[RelicRules.ABILITY_KEYS];

    static {
        for (int k = 0; k < SLOT_KEYS.length; k++) {
            SLOT_KEYS[k] = new KeyMapping("key.respectcraft.relic_slot_" + (k + 1), InputConstants.Type.KEYSYM,
                    k == 0 ? GLFW.GLFW_KEY_G : InputConstants.UNKNOWN.getValue(), "key.categories.respectcraft");
        }
    }

    private RelicClient() {}

    public static void register(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, RelicClientConfig.SPEC, "respectcraft-relics-client.toml");
        modBus.addListener((RegisterKeyMappingsEvent event) -> { for (KeyMapping k : SLOT_KEYS) event.register(k); });
        modBus.addListener(RelicClient::registerColors);
        modBus.addListener(RelicIcons::registerModels);
        modBus.addListener(RelicIcons::bake);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) -> event.registerReloadListener(
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> clearVisualCaches()));
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() ->
                ItemProperties.register(ModItems.RELIC.get(), RespectCraft.id("relic_icon"), (stack, level, entity, seed) -> {
                    RelicDefinition def = RelicItems.definition(stack);
                    return def == null ? 0F : def.visual().icon();
                })));
        NeoForge.EVENT_BUS.addListener(RelicClient::onTick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            RelicClientCache.clear();
            RelicLooks.clear();
            clearVisualCaches();
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getLevel().isClientSide()) RelicClientCache.forget(event.getEntity().getId());
        });
    }

    /** Caches visuais (animacoes, composicoes de cor, limites dos modelos): logout e recarga de recursos. */
    public static void clearVisualCaches() {
        RelicRenderLayer.clear();
        RelicAnimator.clear();
        RelicTextureComposer.clear();
    }

    /** Por slot: a reliquia equipada tem habilidade de tecla (ativa/alternavel)? Lido das definicoes no cache do dono. */
    public static boolean[] keyedSlots() {
        boolean[] keyed = new boolean[RelicRules.EQUIP_SLOTS];
        for (int s = 0; s < keyed.length; s++) {
            var view = RelicClientCache.equipped(s).orElse(null);
            RelicDefinition def = view == null ? null : Relics.get(view.instance().definition());
            if (def != null) for (var a : def.abilities()) if (a.activation().keyed()) keyed[s] = true;
        }
        return keyed;
    }

    /** Tecla de habilidade que aciona o slot (-1 = nenhuma). */
    public static int keyForSlot(int slot) { return RelicRules.keyForSlot(slot, keyedSlots()); }

    /** Nome da tecla de habilidade {@code key} como o jogador a configurou (dica do menu K). */
    public static net.minecraft.network.chat.Component keyName(int key) {
        return SLOT_KEYS[Mth.clamp(key, 0, SLOT_KEYS.length - 1)].getTranslatedKeyMessage();
    }

    public static boolean keyBound(int key) { return key >= 0 && key < SLOT_KEYS.length && !SLOT_KEYS[key].isUnbound(); }

    private static void registerColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 1 ? 0xFF000000 | (gemColor(stack) & 0xFFFFFF) : -1, ModItems.RELIC.get());
    }

    /** Cor da gema da copia (a mesma do modelo no corpo), ou a cor base do tipo para pilhas nao geradas. */
    public static int gemColor(ItemStack stack) {
        RelicDefinition def = RelicItems.definition(stack);
        if (def == null) return RelicCosmeticDef.DEFAULT.gem();
        RelicInstance r = RelicItems.instance(stack);
        if (r == null) return def.cosmetic().gem();
        return RelicLooks.of(def, r.cosmeticSeed(), RelicQuality.aggregate(def, r.rolls())).gem();
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        boolean[] keyed = null;
        for (int i = 0; i < SLOT_KEYS.length; i++) {
            while (SLOT_KEYS[i].consumeClick()) {
                if (mc.screen != null) continue;
                if (keyed == null) keyed = keyedSlots();
                int slot = RelicRules.slotForKey(i, keyed);
                if (slot >= 0) PacketDistributor.sendToServer(new RelicNetworking.ActivateRequest(slot, Screen.hasShiftDown()));
            }
        }
        // Etapa 4.18.0: retorno de combate de reliquia escondida — faisca curta no jogador (sempre, mesmo sem o visual)
        for (int[] p : RelicClientCache.drainHiddenPulses()) {
            Entity entity = mc.level.getEntity(p[0]);
            if (!(entity instanceof AbstractClientPlayer player) || mc.options.particles().get() == ParticleStatus.MINIMAL) continue;
            if (player == mc.player && mc.options.getCameraType().isFirstPerson() && p[1] != RelicNetworking.PULSE_ACTIVATE) continue;
            for (int k = 0; k < 6; k++) {
                mc.level.addParticle(p[1] == RelicNetworking.PULSE_REACT ? ParticleTypes.CRIT : ParticleTypes.ENCHANTED_HIT,
                        player.getX() + (player.getRandom().nextDouble() - 0.5) * 0.6, player.getY() + player.getBbHeight() * (0.4 + 0.4 * player.getRandom().nextDouble()),
                        player.getZ() + (player.getRandom().nextDouble() - 0.5) * 0.6, 0, 0.05, 0);
            }
        }
        if (mc.isPaused() || !RelicClientConfig.show() || !RelicClientConfig.particles()) return;
        if (mc.options.particles().get() == ParticleStatus.MINIMAL || !RelicClientCache.anyVisuals()) return;
        long time = mc.level.getGameTime();
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        for (int id : RelicClientCache.visualEntities()) {
            Entity entity = mc.level.getEntity(id);
            if (!(entity instanceof AbstractClientPlayer player) || player.isInvisible() || player.isSpectator()) continue;
            // primeira pessoa: as particulas do proprio jogador atrapalhariam a visao
            if (player == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            double d2 = player.position().distanceToSqr(camera);
            for (RelicNetworking.VisualEntry entry : RelicClientCache.visuals(id)) {
                RelicDefinition def = Relics.get(entry.relic());
                if (def == null) continue;
                double max = Math.min(32, def.visual().renderDistance() * RelicClientConfig.distanceScale());
                if (d2 > max * max) continue;
                RelicCosmeticDef.Look look = RelicLooks.of(def, entry.cosmeticSeed(), entry.quality(), entry.stage());
                com.respectcraft.relic.RelicVisualStage stage = com.respectcraft.relic.RelicProgression.stage(def, entry.stage()).orElse(null);
                for (RelicVisualDef.Element element : def.visual().elements()) {
                    if (element.particles().isEmpty() || element.detail().ordinal() > RelicClientConfig.detail().ordinal()) continue;
                    if (stage != null && !stage.draws(element.id())) continue;
                    RelicVisualDef.Particles p = element.particles().get();
                    int interval = Math.max(2, Math.round(p.interval() / Math.max(0.25F, look.particleScale())));
                    if ((time + entry.slot() * 7L + player.getId()) % interval != 0) continue;
                    ParticleOptions options = options(p, look.gem());
                    if (options == null) continue;
                    Vec3 at = approximate(player, element.anchor());
                    mc.level.addParticle(options, at.x + (player.getRandom().nextDouble() - 0.5) * 0.25, at.y + (player.getRandom().nextDouble() - 0.5) * 0.25,
                            at.z + (player.getRandom().nextDouble() - 0.5) * 0.25, 0, 0.01, 0);
                }
            }
        }
    }

    private static ParticleOptions options(RelicVisualDef.Particles p, int gem) {
        var type = BuiltInRegistries.PARTICLE_TYPE.get(p.type());
        if (type == ParticleTypes.DUST || (p.tinted() && type == null)) {
            return new DustParticleOptions(new Vector3f(((gem >> 16) & 0xFF) / 255F, ((gem >> 8) & 0xFF) / 255F, (gem & 0xFF) / 255F), 0.55F);
        }
        return type instanceof SimpleParticleType simple ? simple : null;
    }

    /** Ponto aproximado do ancora no mundo (so particulas; o modelo usa a pose exata). */
    private static Vec3 approximate(AbstractClientPlayer player, RelicAnchor anchor) {
        double h = player.getBbHeight();
        double yaw = Math.toRadians(player.yBodyRot);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw); // frente
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw); // direita
        double up, fwd = 0, right = 0;
        switch (anchor) {
            case HEAD -> up = h * 0.98;
            case FACE -> { up = h * 0.86; fwd = 0.28; }
            case LEFT_WAIST -> { up = h * 0.4; right = -0.2; fwd = 0.1; }
            case RIGHT_WAIST -> { up = h * 0.4; right = 0.2; fwd = 0.1; }
            case FLOAT_LEFT -> { up = h * 0.62; right = -0.5; }
            case FLOAT_RIGHT -> { up = h * 0.62; right = 0.5; }
            case FLOAT_LEFT_SHOULDER -> { up = h * 0.95; right = -0.38; }
            case FLOAT_RIGHT_SHOULDER -> { up = h * 0.95; right = 0.38; }
            case NECK -> { up = h * 0.76; fwd = 0.16; }
            case CHEST -> { up = h * 0.62; fwd = 0.16; }
            case BACK -> { up = h * 0.62; fwd = -0.18; }
            case WAIST -> up = h * 0.42;
            case RIGHT_SHOULDER -> { up = h * 0.76; right = 0.36; }
            case LEFT_SHOULDER -> { up = h * 0.76; right = -0.36; }
            case RIGHT_ARM, RIGHT_WRIST -> { up = h * 0.48; right = 0.38; }
            case LEFT_ARM, LEFT_WRIST -> { up = h * 0.48; right = -0.38; }
            case RIGHT_LEG -> { up = h * 0.12; right = 0.12; }
            case LEFT_LEG -> { up = h * 0.12; right = -0.12; }
            case FLOAT -> { up = h * 0.92; right = 0.62; fwd = -0.15; }
            default -> up = h * 0.6;
        }
        return player.position().add(fx * fwd + rx * right, up, fz * fwd + rz * right);
    }
}
