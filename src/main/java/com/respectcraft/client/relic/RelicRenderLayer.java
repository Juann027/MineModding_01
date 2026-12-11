package com.respectcraft.client.relic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.respectcraft.RespectCraft;
import com.respectcraft.client.playergeo.PlayerPart;
import com.respectcraft.network.RelicClientCache;
import com.respectcraft.network.RelicNetworking;
import com.respectcraft.relic.RelicAnchor;
import com.respectcraft.relic.RelicCosmeticDef;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicVisualDef;
import com.respectcraft.relic.RelicVisualLayout;
import com.respectcraft.relic.Relics;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;

/**
 * Representacao fisica das reliquias EQUIPADAS (Etapa 4.14): uma camada do {@code PlayerRenderer} vanilla, depois do
 * rig e das Body Layers. Le so o visual publico sincronizado ({@link RelicClientCache#visuals}), entao vale para o
 * proprio jogador (terceira pessoa, inventario, previa do menu K quando ela usa o renderer de entidade) e para os
 * outros jogadores. Cada elemento e preso ao ancora da propria reliquia (os oito slots nao decidem o lugar), segue a
 * pose da parte do corpo (que o rig GeckoLib atualiza), desvia de armadura, resolve conflitos de ancora sem afetar a
 * jogabilidade e tem estados procedurais: repouso (flutuar/girar), ativada (pulso), recarga (brilho reduzido, so no dono).
 *
 * <p>Etapa 4.18.0: ate oito reliquias por jogador (3 primarias + 5 secundarias). A visibilidade escolhida pelo dono ja
 * vem filtrada do servidor (so o visivel e publicado) e o conflito de ancora segue o modo do dono
 * ({@link RelicClientCache#conflict}). Nada disso muda a jogabilidade.
 *
 * <p>Custo: nenhum modelo, textura ou controller e criado por quadro (modelos do cache do GeckoLib, aparencias em
 * {@link RelicLooks}); distancia de desenho por reliquia (x config) e nivel de detalhe por elemento.
 */
public final class RelicRenderLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final float PX = 1F / 16F;
    private static final long PULSE_MS = 650L;

    public RelicRenderLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!RelicClientConfig.show() || player.isInvisible() || player.isSpectator()) return;
        List<RelicNetworking.VisualEntry> entries = RelicClientCache.visuals(player.getId());
        if (entries.isEmpty()) return;
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double d2 = player.position().distanceToSqr(camera);
        RelicVisualDef.Detail detail = RelicClientConfig.detail();

        List<RelicVisualLayout.Request> requests = new ArrayList<>();
        List<RelicDefinition> defs = new ArrayList<>();
        for (RelicNetworking.VisualEntry entry : entries) {
            RelicDefinition def = Relics.get(entry.relic());
            if (def == null) continue;
            double max = def.visual().renderDistance() * RelicClientConfig.distanceScale();
            if (d2 > max * max) continue;
            List<RelicVisualDef.Element> elements = def.visual().elements();
            // Etapa 4.18.1: o estagio visual de progresso pode limitar os elementos (so visual, ancoras so dos desenhados)
            com.respectcraft.relic.RelicVisualStage stage = com.respectcraft.relic.RelicProgression.stage(def, entry.stage()).orElse(null);
            for (int k = 0; k < elements.size(); k++) {
                RelicVisualDef.Element e = elements.get(k);
                if (e.detail().ordinal() > detail.ordinal()) continue;
                if (stage != null && !stage.draws(e.id())) continue;
                requests.add(new RelicVisualLayout.Request(entry.slot(), k, e.anchor(), e.socket().orElse(null), e.fallback().orElse(null),
                        def.visual().conflict()));
                defs.add(def);
            }
        }
        if (requests.isEmpty()) return;
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0F);
        boolean own = player == Minecraft.getInstance().player;
        // Etapa 4.18.0: o modo de conflito e o do DONO (todos os clientes resolvem igual); primarias tem prioridade
        List<RelicVisualLayout.Placement> placements = RelicVisualLayout.resolve(requests, RelicClientCache.conflict(player.getId()));
        for (int i = 0; i < placements.size(); i++) {
            RelicVisualLayout.Placement placement = placements.get(i);
            if (!placement.visible()) continue;
            RelicDefinition def = defs.get(i);
            RelicVisualDef.Element element = def.visual().elements().get(placement.request().element());
            RelicNetworking.VisualEntry entry = entryFor(entries, placement.request().slot());
            if (entry == null) continue;
            if (RelicModelPainter.model(def, element) == null) continue;
            RelicAnchors.Point point = RelicAnchors.resolve(placement.anchor(), element.socket().orElse(null));
            if (point == null) continue;
            RelicCosmeticDef.Look look = RelicLooks.of(def, entry.cosmeticSeed(), entry.quality(), entry.stage());
            com.respectcraft.relic.RelicVisualStage stage = com.respectcraft.relic.RelicProgression.stage(def, entry.stage()).orElse(null);
            float stageScale = stage == null ? 1F : stage.scale(), stageSpin = stage == null ? 1F : stage.spin();
            float stageGlow = stage == null ? 1F : stage.emissive();
            long since = RelicClientCache.sincePulse(player.getId(), entry.slot());
            float pulse = since < PULSE_MS ? 1F - since / (float) PULSE_MS : 0F;
            float glow = own && resting(entry.slot(), player) ? 0.4F : 1F;

            stack.pushPose();
            if (point.part() != null) point.part().vanilla(model).translateAndRotate(stack);
            else stack.translate(0F, model.body.y * PX, model.body.z * PX);
            Vector3f p = new Vector3f(point.position());
            armorPush(player, placement.anchor(), point.part(), p);
            if (!placement.anchor().free() && placement.stackIndex() > 0) {
                // conflito "shift": cada ocupante extra um pouco para fora e para o lado
                p.add((placement.stackIndex() % 2 == 1 ? 1.4F : -1.4F), 0F, -0.9F * placement.stackIndex());
            }
            stack.translate(p.x * PX, p.y * PX, p.z * PX);
            Vector3f o = element.offset();
            // deslocamento do elemento na convencao do Blockbench: +X = direita de quem usa, +Y = cima, -Z = frente
            stack.translate(-o.x() * PX, -o.y() * PX, o.z() * PX);
            float t = ageInTicks;
            if (placement.anchor() == RelicAnchor.ORBIT) {
                double a = Math.toRadians(t * element.orbitSpeed() + placement.stackIndex() * 120F + entry.slot() * 40F);
                stack.translate(Math.cos(a) * element.orbitRadius() * PX, 0F, Math.sin(a) * element.orbitRadius() * PX);
            } else if (placement.anchor() == RelicAnchor.FLOAT && placement.stackIndex() > 0) {
                // varios flutuantes: o segundo do outro lado, o terceiro acima da cabeca
                if (placement.stackIndex() == 1) stack.translate(20F * PX, 0F, 0F);
                else stack.translate(10F * PX, -10F * PX, 0F);
            }
            if (element.bob() != 0F) stack.translate(0F, (float) -Math.sin(t * 0.09F + entry.slot()) * element.bob() * PX, 0F);
            // espaco do modelo GeckoLib (Y para cima)
            stack.scale(-1F, -1F, 1F);
            stack.mulPose(Axis.ZP.rotationDegrees(element.rotation().z()));
            stack.mulPose(Axis.YP.rotationDegrees(element.rotation().y()));
            stack.mulPose(Axis.XP.rotationDegrees(element.rotation().x()));
            if (element.spin() != 0F) stack.mulPose(Axis.YP.rotationDegrees(t * element.spin() * stageSpin * (1F + 2F * pulse)));
            float scale = element.scale() * stageScale * (1F + 0.3F * pulse);
            stack.scale(scale, scale, scale);

            float emissive = Math.min(1F, glow * stageGlow * (0.75F + 0.25F * pulse));
            // fase por copia (semente cosmetica): duas copias iguais nao animam em sincronia; reequipar nao reinicia
            double seconds = ageInTicks / 20.0 + (entry.cosmeticSeed() & 0xFFFF) / 997.0;
            RelicModelPainter.paint(stack, buffers, def, element, look, packedLight, overlay, seconds, emissive);
            stack.popPose();
        }
    }

    private static RelicNetworking.VisualEntry entryFor(List<RelicNetworking.VisualEntry> entries, int slot) {
        for (RelicNetworking.VisualEntry e : entries) if (e.slot() == slot) return e;
        return null;
    }

    /** Dono vendo a propria reliquia: todas as habilidades de tecla/reacao em recarga ou sem cargas = brilho reduzido. */
    private static boolean resting(int slot, AbstractClientPlayer player) {
        var view = RelicClientCache.equipped(slot).orElse(null);
        if (view == null || view.abilities().isEmpty()) return false;
        long now = player.level().getGameTime();
        boolean anyTimed = false;
        for (RelicNetworking.AbilityView a : view.abilities()) {
            if (a.maxCharges() > 0) {
                anyTimed = true;
                if (a.charges() > 0) return false;
            } else if (a.cooldownUntil() > 0) {
                anyTimed = true;
                if (a.cooldownUntil() <= now) return false;
            }
        }
        return anyTimed;
    }

    /** Afasta o elemento da armadura vestida (capacete, peitoral). */
    private static void armorPush(AbstractClientPlayer player, RelicAnchor anchor, PlayerPart part, Vector3f p) {
        if (part == PlayerPart.HEAD && !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) p.add(0F, -1.2F, 0F);
        boolean chest = !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        if (chest && (anchor == RelicAnchor.CHEST || anchor == RelicAnchor.NECK)) p.add(0F, 0F, -1.1F);
        if (chest && anchor == RelicAnchor.BACK) p.add(0F, 0F, 1.1F);
        if (chest && (part == PlayerPart.RIGHT_ARM)) p.add(-1.0F, 0F, 0F);
        if (chest && (part == PlayerPart.LEFT_ARM)) p.add(1.0F, 0F, 0F);
        if (!player.getItemBySlot(EquipmentSlot.LEGS).isEmpty() && (anchor == RelicAnchor.WAIST)) p.add(0F, 0F, -0.6F);
        if (!player.getItemBySlot(EquipmentSlot.LEGS).isEmpty() && anchor == RelicAnchor.LEFT_WAIST) p.add(1.0F, 0F, 0F);
        if (!player.getItemBySlot(EquipmentSlot.LEGS).isEmpty() && anchor == RelicAnchor.RIGHT_WAIST) p.add(-1.0F, 0F, 0F);
        if (anchor == RelicAnchor.FACE && !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) p.add(0F, 1.2F, -1.1F);
        if (!player.getItemBySlot(EquipmentSlot.FEET).isEmpty() && (part == PlayerPart.RIGHT_LEG || part == PlayerPart.LEFT_LEG) && p.y > 8F) {
            p.add(0F, 0F, -0.8F);
        }
    }

    public static void clear() { RelicModelPainter.clear(); }
}
