package com.respectcraft.client.forge;

import com.respectcraft.client.holo.HoloConfig;
import com.respectcraft.network.ForgeClientCache;
import com.respectcraft.relic.forge.block.ArcaneForgeBlock;
import com.respectcraft.relic.forge.block.ArcaneForgeBlockEntity;
import com.respectcraft.relic.forge.fusion.FusionChoreography;
import com.respectcraft.relic.forge.fusion.FusionProfile;
import com.respectcraft.relic.forge.fusion.FusionProfile.Beat;
import com.respectcraft.relic.forge.fusion.FusionProfiles;
import com.respectcraft.relic.forge.fusion.FusionScene;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Cliente: cenas de fusao em curso (Etapa 4.18.3), no maximo uma por bancada. Cache visual (limpo no logout e na troca
 * de nivel), nunca estado de jogo. A cena segue o relogio do mundo ({@code start} = tick do commit no servidor): quem
 * chega no meio entra no meio, e os sons de momentos ja passados nao tocam. Pular ({@link #skip}) so esconde a cena
 * para este jogador.
 *
 * <p>Particulas e sons saem daqui (por tick, so enquanto ha cena perto); o desenho fica no
 * {@link FusionSceneRenderer}, chamado pelo renderer da bancada.
 */
public final class FusionScenes {
    private FusionScenes() {}

    /** Distancia maxima para manter/tocar uma cena (blocos). */
    public static final double RANGE = 96.0;

    /** Cena ativa no cliente. */
    public static final class Active {
        public final FusionScene scene;
        public final FusionProfile profile;
        public final Direction facing;
        @Nullable Beat lastBeat;
        boolean skipped;

        Active(FusionScene scene, FusionProfile profile, Direction facing) {
            this.scene = scene;
            this.profile = profile;
            this.facing = facing;
        }

        /** Ticks desde o commit (com o tick parcial). */
        public double time(ClientLevel level, float partial) { return level.getGameTime() - scene.start() + partial; }
    }

    private static final Map<BlockPos, Active> ACTIVE = new HashMap<>();
    @Nullable private static BlockPos watching;

    /** Pacote da cena (thread principal). */
    public static void accept(FusionScene scene) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !ForgeClientConfig.scenes()) return;
        Direction facing = Direction.NORTH;
        var state = level.getBlockState(scene.pos());
        if (state.hasProperty(ArcaneForgeBlock.FACING)) facing = state.getValue(ArcaneForgeBlock.FACING);
        Active a = new Active(scene, FusionProfiles.get(scene.profile()), facing);
        double t = a.time(level, 0F);
        // momento atual ja "visto": so toca o som dele se a cena acabou de entrar nele
        Beat now = scene.timeline().beatAt(t);
        a.lastBeat = t - scene.timeline().start(now) > 6 ? now : null;
        ACTIVE.put(scene.pos().immutable(), a);
        // a propria fusao: fecha a tela da bancada para assistir (o resultado vai para a barra de acao)
        if (ForgeClientConfig.watch() && mc.screen instanceof ArcaneForgeScreen screen && screen.getMenu().pos().equals(scene.pos())) {
            watching = scene.pos().immutable();
            screen.onClose();
        }
    }

    @Nullable
    public static Active get(BlockPos pos) {
        Active a = ACTIVE.get(pos);
        return a == null || a.skipped ? null : a;
    }

    public static boolean active(BlockPos pos) { return get(pos) != null; }

    /** Pula a cena desta bancada so para este jogador. */
    public static void skip(BlockPos pos) {
        Active a = ACTIVE.get(pos);
        if (a != null) a.skipped = true;
    }

    public static void clear() {
        ACTIVE.clear();
        FusionSceneRenderer.clear();
        watching = null;
    }

    // ------------------------------------------------------------------------------------------------ tick

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            if (!ACTIVE.isEmpty()) clear();
            return;
        }
        if (watching != null) {
            // resultado da propria fusao com a tela fechada: vai para a barra de acao
            BlockPos w = watching;
            ForgeClientCache.takeResult(w).ifPresent(r -> mc.gui.setOverlayMessage(r.message(), false));
            if (!ACTIVE.containsKey(w)) watching = null;
        }
        if (ACTIVE.isEmpty()) return;
        Vec3 eye = mc.player.getEyePosition();
        Iterator<Map.Entry<BlockPos, Active>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Active> e = it.next();
            Active a = e.getValue();
            BlockPos pos = e.getKey();
            double t = a.time(level, 0F);
            boolean gone = !(level.getBlockEntity(pos) instanceof ArcaneForgeBlockEntity)
                    || eye.distanceToSqr(Vec3.atCenterOf(pos)) > RANGE * RANGE;
            if (gone || a.scene.timeline().finished(t) || t < -40) {
                it.remove();
                continue;
            }
            if (a.skipped) continue;
            Beat beat = a.scene.timeline().beatAt(t);
            if (beat != a.lastBeat) {
                a.lastBeat = beat;
                sound(level, a, beat);
            }
            particles(level, mc, a, t);
        }
    }

    private static void sound(ClientLevel level, Active a, Beat beat) {
        if (!ForgeClientConfig.sounds()) return;
        FusionProfile.Sound s = a.profile.sounds().get(beat);
        if (s == null) return;
        SoundEvent ev = BuiltInRegistries.SOUND_EVENT.get(s.id());
        if (ev == null) return;
        Vec3 at = world(a, FusionChoreography.forgeFrame().convergence());
        level.playLocalSound(at.x, at.y, at.z, ev, SoundSource.BLOCKS, s.volume(), s.pitch(), false);
    }

    // ------------------------------------------------------------------------------------------------ particulas

    private static void particles(ClientLevel level, Minecraft mc, Active a, double t) {
        float budget = ForgeClientConfig.quality().particles * (float) a.profile.density()
                * switch (mc.options.particles().get()) {
                    case ALL -> 1F;
                    case DECREASED -> 0.45F;
                    case MINIMAL -> 0.12F;
                };
        if (HoloConfig.reducedMotion()) budget *= 0.5F;
        if (budget <= 0.01F) return;
        ParticleOptions main = type(a.profile.particle()), accent = type(a.profile.particleAccent());
        if (main == null && accent == null) return;
        if (main == null) main = accent;
        if (accent == null) accent = main;
        var tl = a.scene.timeline();
        var frame = FusionChoreography.forgeFrame();
        double motion = HoloConfig.reducedMotion() ? 0 : 1;
        Beat beat = tl.beatAt(t);
        Vec3 conv = world(a, frame.convergence());
        var rnd = level.random;
        // rastro das reliquias
        int n = a.scene.ingredients().size();
        if (beat == Beat.PRESENT || beat == Beat.CONVERGE || beat == Beat.RESONATE) {
            for (int i = 0; i < n; i++) {
                if (rnd.nextFloat() > 0.35F * budget) continue;
                var pose = FusionChoreography.ingredient(a.profile, tl, frame, i, n, a.scene.ingredients().get(i).consumed(), t, motion,
                        a.scene.phase());
                if (!pose.visible()) continue;
                Vec3 p = world(a, new double[]{pose.x(), pose.y(), pose.z()});
                level.addParticle(main, p.x, p.y, p.z, 0, 0.005, 0);
            }
        }
        // a convergencia puxa energia de fora para dentro durante a ressonancia
        if (beat == Beat.RESONATE) {
            int k = Math.round(1.6F * budget * (float) (0.5 + tl.progress(Beat.RESONATE, t)));
            for (int j = 0; j < k; j++) {
                double ang = rnd.nextDouble() * Math.PI * 2, r = 0.9 + rnd.nextDouble() * 0.5, h = (rnd.nextDouble() - 0.5) * 0.8;
                double ox = Math.cos(ang) * r, oz = Math.sin(ang) * r;
                level.addParticle(main, conv.x + ox, conv.y + h, conv.z + oz, -ox * 0.08, -h * 0.08, -oz * 0.08);
            }
        }
        // estouro do impacto (uma vez, no primeiro tick dele)
        if (beat == Beat.IMPACT && t - tl.impactAt() < 1) {
            int k = Math.round(20 * budget * (float) a.profile.intensity());
            for (int j = 0; j < k; j++) {
                double ang = rnd.nextDouble() * Math.PI * 2, up = rnd.nextDouble() * 0.6 - 0.15, sp = 0.12 + rnd.nextDouble() * 0.18;
                level.addParticle(j % 4 == 0 ? accent : main, conv.x, conv.y, conv.z, Math.cos(ang) * sp, up * sp, Math.sin(ang) * sp);
            }
        }
        // brilho em volta do resultado
        if (beat == Beat.REVEAL || beat == Beat.LINGER) {
            if (rnd.nextFloat() < 0.2F * budget) {
                var pose = FusionChoreography.result(a.profile, tl, frame, t, motion);
                if (pose.visible()) {
                    Vec3 p = world(a, new double[]{pose.x(), pose.y(), pose.z()});
                    double ang = rnd.nextDouble() * Math.PI * 2;
                    level.addParticle(accent, p.x + Math.cos(ang) * 0.35, p.y - 0.1 + rnd.nextDouble() * 0.4, p.z + Math.sin(ang) * 0.35,
                            0, 0.01, 0);
                }
            }
        }
    }

    @Nullable
    private static ParticleOptions type(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.PARTICLE_TYPE.get(rl) instanceof SimpleParticleType simple ? simple : null;
    }

    // ------------------------------------------------------------------------------------------------ referencial

    /** Ponto do referencial do modelo (frente norte, origem no centro do chao) → posicao no mundo. */
    public static Vec3 world(Active a, double[] p) {
        double[] b = local(a.facing, p[0], p[1], p[2]);
        BlockPos pos = a.scene.pos();
        return new Vec3(pos.getX() + b[0], pos.getY() + b[1], pos.getZ() + b[2]);
    }

    /** Ponto do referencial do modelo → coordenadas do bloco de baixo (canto), girado pela frente (como {@code ForgeAnchors.point}). */
    public static double[] local(Direction facing, double x, double y, double z) {
        double rx, rz;
        switch (facing) {
            case SOUTH -> { rx = -x; rz = -z; }
            case EAST -> { rx = -z; rz = x; }
            case WEST -> { rx = z; rz = -x; }
            default -> { rx = x; rz = z; }
        }
        return new double[]{0.5 + rx, y, 0.5 + rz};
    }
}
