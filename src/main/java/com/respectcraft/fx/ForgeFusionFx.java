package com.respectcraft.fx;

import com.respectcraft.RespectCraft;
import com.respectcraft.relic.forge.ForgeAnchors;
import com.respectcraft.relic.forge.ForgeFusion;
import com.respectcraft.relic.forge.ForgeFusion.Family;
import com.respectcraft.relic.forge.ForgeFusion.Tier;
import com.respectcraft.relic.forge.ForgeShow;
import com.respectcraft.relic.forge.block.ArcaneForgeBlock;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import dev.calamidade_awakening.api.v1.EffectSource;
import dev.calamidade_awakening.api.v1.Effects;
import dev.calamidade_awakening.api.v1.Placement;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Ponte da Arcane Forge com o Calamidade_Awakening (Etapa 4.18.3): registra, no lado comum, um efeito por familia ×
 * porte ({@code respectcraft:forge_fusion/<familia>_<porte>}, montado por {@link ForgeFusionScenes}) e o comeca no
 * commit da fusao.
 *
 * <p><b>So apresentacao.</b> O efeito comeca DEPOIS que o {@code ForgeService} gravou o resultado; ele nao le nem muda
 * inventario, reliquia ou diario. A instancia fica presa a bancada ({@link Placement#boundTo}): quebrar a bancada,
 * trocar o bloco ou descarregar o chunk encerra o efeito sozinho. O handle e transiente (nao vai para o NBT): depois de
 * recarga nada recomeca, e a bancada so termina as fases de apresentacao. Falha ao comecar (efeito nao registrado,
 * limite do motor) devolve {@link Optional#empty()} e a fusao segue igual, sem efeito.
 *
 * <p>Os sons sao cues do servidor (vanilla, buscados no registro por nome para nao depender da forma da constante),
 * em volume moderado e um por marcador; o tom muda pela familia.
 */
public final class ForgeFusionFx {
    private ForgeFusionFx() {}

    private static boolean registered;
    private static int profiles;
    /** Duracao de cada perfil como foi registrada no motor (self-test compara com as fases da bancada). */
    private static final java.util.Map<ResourceLocation, Integer> REGISTERED_TICKS = new java.util.concurrent.ConcurrentHashMap<>();

    public static ResourceLocation id(Family family, Tier tier) {
        return RespectCraft.id("forge_fusion/" + family.id() + "_" + tier.id());
    }

    /** Quantos perfis (familia × porte) foram registrados sem erro (o self-test e {@code /respectcraft forge check} leem). */
    public static int profiles() { return profiles; }

    public static boolean registered() { return registered; }

    /** Lado comum, no construtor do mod. Idempotente. Um perfil que falhar e registrado no log e pulado (nunca derruba o jogo). */
    public static synchronized void register() {
        if (registered) return;
        registered = true;
        for (Family family : Family.values()) {
            for (Tier tier : Tier.values()) {
                try {
                    registerProfile(family, tier);
                    profiles++;
                } catch (RuntimeException e) {
                    RespectCraft.LOGGER.error("Arcane Forge cinematic {} could not be registered on Calamidade_Awakening",
                            id(family, tier), e);
                }
            }
        }
        RespectCraft.LOGGER.info("RespectCraft forge fusion FX registered on Calamidade_Awakening ({} profiles)", profiles);
    }

    private static void registerProfile(Family family, Tier tier) {
        ResourceLocation id = id(family, tier);
        ForgeFusionScenes.Scene scene = ForgeFusionScenes.build(family, tier, ForgeFusionFx::anchor);
        Effects.Definition definition = new Effects.Definition(scene.ticks(), 4.0 * tier.scale(), family.primary(),
                Effects.Shape.NONE, Effects.Material.NONE, null, null).withRange(48);
        // So o porte grande e a cena do momento (HERO, fora do corte por orcamento); os outros dividem o orcamento do mundo.
        if (tier == Tier.GRAND) definition = definition.withPriority(Effects.Priority.HERO);
        Effects.register(id, definition);
        REGISTERED_TICKS.put(id, scene.ticks());
        Effects.timeline(id, scene.timeline());
        Effects.decals(id, scene.decals());
        Effects.primitives(id, scene.primitives());
        Effects.particles(id, scene.particles());
        Effects.lights(id, scene.lights());
        float pitch = pitch(family);
        Effects.cue(id, "converge", sound("block.beacon.activate", 0.55F, pitch));
        Effects.cue(id, "resonate", sound("block.amethyst_block.resonate", 0.8F, pitch));
        Effects.cue(id, "accumulate", sound("block.respawn_anchor.charge", 0.5F, pitch));
        Effects.cue(id, "impact", sound(switch (family.impact()) {
            case NOVA, COLUMN -> "block.beacon.power_select";
            case SHATTER -> "block.amethyst_cluster.break";
            case BLOOM -> "block.amethyst_block.chime";
            case IMPLODE -> "block.respawn_anchor.deplete";
            case POP -> "block.note_block.bell";
        }, tier == Tier.GRAND ? 0.95F : 0.75F, pitch));
        Effects.cue(id, "reveal", sound("block.enchantment_table.use", 0.7F, pitch));
    }

    private static float pitch(Family family) {
        return switch (family) {
            case ARCANE -> 1.0F;
            case COSMIC -> 1.2F;
            case TEMPORAL -> 0.9F;
            case DIVINE -> 1.3F;
            case DEMONIC -> 0.6F;
            case TECHNOLOGICAL -> 1.4F;
            case NATURAL -> 1.1F;
            case ABYSSAL -> 0.5F;
            case COMEDIC -> 1.6F;
        };
    }

    private static Effects.Cue sound(String name, float volume, float pitch) {
        ResourceLocation key = ResourceLocation.withDefaultNamespace(name);
        return ctx -> {
            SoundEvent event = BuiltInRegistries.SOUND_EVENT.get(key);
            if (event == null) return;
            Vec3 c = ctx.center();
            ctx.level().playSound(null, c.x, c.y + 1.5, c.z, event, SoundSource.BLOCKS, volume, pitch);
        };
    }

    private static double[] anchor(String name) {
        ForgeAnchors.Anchor a = ForgeAnchors.get(name);
        return a == null ? null : new double[]{a.x(), a.y(), a.z()};
    }

    /**
     * Comeca a cena da fusao na bancada (servidor, depois do commit). Vazio se o efeito nao foi registrado, a bancada
     * nao esta num nivel do servidor ou o motor recusou.
     */
    public static Optional<Effects.Handle> start(ServerLevel level, ArcaneForgeBlockEntity forge, ForgeShow show) {
        if (!registered || forge.getLevel() != level || forge.isRemoved()) return Optional.empty();
        try {
            BlockPos pos = forge.getBlockPos();
            BlockState state = forge.getBlockState();
            Direction facing = state.hasProperty(ArcaneForgeBlock.FACING) ? state.getValue(ArcaneForgeBlock.FACING) : Direction.NORTH;
            Placement placement = Placement.at(new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))
                    .withYaw(facing.toYRot())
                    .withSource(EffectSource.block(forge))
                    .boundTo(forge);
            return Effects.start(id(show.family(), show.tier()), level, placement);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.warn("Arcane Forge cinematic could not start at {}: {}", forge.getBlockPos(), e.toString());
            return Optional.empty();
        }
    }

    /** Uso do self-test: duracao registrada no motor para o perfil ({@code -1} = nao registrado). */
    public static int ticks(Family family, Tier tier) {
        return REGISTERED_TICKS.getOrDefault(id(family, tier), -1);
    }
}
