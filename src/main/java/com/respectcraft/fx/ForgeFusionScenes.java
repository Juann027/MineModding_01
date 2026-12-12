package com.respectcraft.fx;

import com.respectcraft.relic.forge.ForgeFusion;
import com.respectcraft.relic.forge.ForgeFusion.Family;
import com.respectcraft.relic.forge.ForgeFusion.Tier;
import dev.calamidade_awakening.api.v1.Decal;
import dev.calamidade_awakening.api.v1.Light;
import dev.calamidade_awakening.api.v1.ParticleEmitter;
import dev.calamidade_awakening.api.v1.Point;
import dev.calamidade_awakening.api.v1.Primitive;
import dev.calamidade_awakening.api.v1.Timeline;
import dev.calamidade_awakening.api.v1.Trail;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static dev.calamidade_awakening.api.v1.Timeline.keyframe;

/**
 * Roteiro Calamidade de uma fusao da Arcane Forge (Etapa 4.18.3): monta a timeline e os elementos (decal, primitivas,
 * particulas, luzes) de uma familia × porte. So a API publica {@code api.v1} (conferida com {@code javap} no jar 0.16.9
 * fixado); nenhum tipo do Minecraft aqui, para o roteiro poder ser montado e validado fora do jogo. Quem registra e
 * comeca e {@link ForgeFusionFx}.
 *
 * <p><b>Direcao de arte</b> (antigo, misterioso, poderoso): acumulo deliberado ancorado nos pontos fisicos da bancada
 * ({@code fx_*}), luz controlada (nenhum clarao longo; a intensidade maxima so no impacto, por poucos ticks), nada de
 * tela cheia, tremor de camera ou chuva de particulas vanilla. Orcamento: no maximo 3 emissores, 6 primitivas, 1 decal
 * e 4 luzes por cena; particulas limitadas por emissor ({@code maxParticles}) e escaladas pelo porte; o motor ainda
 * aplica o perfil de qualidade e as opcoes de acessibilidade do jogador (menos claroes, intensidade de tela).
 *
 * <p><b>Timeline</b> (ticks desde o commit, {@link ForgeFusion.Marks}): fases {@code scene} (tudo), {@code build}
 * (convergencia → acumulo), {@code resonance}, {@code impact} (curta), {@code reveal} e {@code afterglow}; marcadores
 * {@code converge}, {@code resonate}, {@code accumulate}, {@code impact}, {@code reveal}, {@code complete}; trilhas
 * {@code flow} (vazao dos ingredientes), {@code charge} (energia acumulada), {@code shock} (onda do impacto),
 * {@code bloom} (revelacao) e {@code sigil} (selo no chao).
 */
public final class ForgeFusionScenes {
    private ForgeFusionScenes() {}

    /** Partes prontas de uma cena. */
    public record Scene(int ticks, Timeline timeline, Decal[] decals, Primitive[] primitives, ParticleEmitter[] particles, Light[] lights) {}

    /**
     * Monta a cena. {@code anchor} devolve o ponto de repouso de uma ancora {@code fx_*} em blocos ({x, y, z} a partir
     * do centro do chao da metade de baixo, frente para o norte, como em {@code anchors.json}); null = ancora ausente
     * (usa o centro da bancada na altura padrao).
     */
    public static Scene build(Family family, Tier tier, Function<String, double[]> anchor) {
        Anchors a = new Anchors(anchor);
        ForgeFusion.Marks m = ForgeFusion.Marks.of(tier);
        float k = tier.scale();
        float lum = family.light();
        int primary = family.primary(), secondary = family.secondary(), accent = family.accent();
        Timeline timeline = timeline(family, tier, m);

        // ---- 1 decal: o selo no chao (revelado na convergencia, gira devagar, some no fim)
        Decal.Builder sigil = Decal.ground(a.point("fx_ground_sigil", 0.05), 1.25F * Math.min(1.5F, k))
                .pattern(Decal.Pattern.valueOf(family.sigil()))
                .patternScale(family == Family.TECHNOLOGICAL ? 3F : 1F, 0.6F)
                .color(withAlpha(secondary, 0.55F)).glow(primary, 1.1F * lum)
                .reveal(Decal.Reveal.ANGULAR, 1.2F).track(Decal.Param.REVEAL, "sigil")
                .depth(1.2F).fade(6, 16).weightPhase("scene");
        float spin = switch (family.motion()) {
            case SPIRAL -> 14F;
            case DRIFT -> 6F;
            case WRENCH -> -22F;
            case BOUNCE -> 30F;
            case SINK -> -8F;
            default -> 0F;
        };
        if (spin != 0F) sigil.spin(spin);
        if (family.motion() == ForgeFusion.Motion.STEP) sigil.track(Decal.Param.ROTATION, "tick");

        // ---- primitivas: nucleo que acumula, anel de ressonancia, impacto pela familia, flor da revelacao
        List<Primitive> prims = new ArrayList<>();
        prims.add(Primitive.billboard(a.point("fx_core", 0), 0.32F).color(primary).intensity(1.5F * lum).softness(0.9F)
                .blend(Trail.Blend.ADDITIVE).track(Primitive.Param.SIZE, "charge").weightPhase("build").build());
        prims.add(Primitive.billboard(a.point("fx_core", 0), 0.14F).color(accent).intensity(2.0F * lum).softness(0.6F)
                .blend(Trail.Blend.ADDITIVE).track(Primitive.Param.SIZE, "charge").weightPhase("build").build());
        Primitive.Builder ring = Primitive.ring(a.point("fx_orbit_center", 0), 0.55F * Math.min(1.4F, k), 0.03F)
                .color(accent).intensity(1.2F * lum).softness(0.5F).blend(Trail.Blend.ADDITIVE).weightPhase("resonance");
        switch (family.motion()) {
            case STEP -> ring.track(Primitive.Param.ROTATION, "tick");
            case WRENCH -> ring.spin(220F);
            case DRIFT -> ring.spin(25F);
            case DIRECT -> ring.arc(0.75F).spin(60F);
            default -> ring.spin(90F);
        }
        prims.add(ring.build());
        switch (family.impact()) {
            case NOVA, IMPLODE -> prims.add(Primitive.ring(a.point("fx_impact", 0), 0.4F, 0.08F).color(accent)
                    .intensity(1.8F * lum).softness(0.6F).blend(Trail.Blend.ADDITIVE)
                    .track(Primitive.Param.SIZE, family.impact() == ForgeFusion.Impact.IMPLODE ? "implode" : "shock")
                    .weightPhase(family.impact() == ForgeFusion.Impact.IMPLODE ? "collapse" : "impact").build());
            case COLUMN -> prims.add(Primitive.column(a.point("fx_ground_sigil", 0.05), a.point("fx_result", 1.6), 0.16F)
                    .color(accent).intensity(2.0F * lum).softness(0.8F).blend(Trail.Blend.ADDITIVE)
                    .track(Primitive.Param.REVEAL, "rise").weightPhase("impact").build());
            case SHATTER, POP -> prims.add(Primitive.billboard(a.point("fx_impact", 0), 0.9F).color(accent)
                    .intensity(1.6F * lum).softness(1F).blend(Trail.Blend.ADDITIVE).weightPhase("impact").build());
            case BLOOM -> prims.add(Primitive.disc(a.point("fx_impact", 0), 0.6F).color(withAlpha(primary, 0.8F))
                    .intensity(1.0F * lum).softness(1F).blend(Trail.Blend.ADDITIVE)
                    .track(Primitive.Param.SIZE, "bloom").weightPhase("reveal").build());
        }
        prims.add(Primitive.billboard(a.point("fx_result", 0), 0.42F).color(accent).intensity(1.1F * lum).softness(1F)
                .blend(Trail.Blend.ADDITIVE).track(Primitive.Param.SIZE, "bloom").weightPhase("reveal").build());

        // ---- particulas: o caminho dos ingredientes (coreografia da familia), o impacto e o brilho da revelacao
        List<ParticleEmitter> parts = new ArrayList<>();
        parts.add(stream(family, a, k));
        parts.add(impactBurst(family, a, k));
        parts.add(ParticleEmitter.at(a.point("fx_result", 0)).sphere(0.35F).rate(8F * k).emitPhase("reveal").lifetime(18, 30)
                .speed(0.05F, 0.2F).gravity(family.motion() == ForgeFusion.Motion.DESCEND ? 0.4F : -0.35F).drag(1.5F)
                .size(0.02F, 0.04F).alphaOverLife(Trail.Curve.smooth(1F, 0F)).colors(accent, primary)
                .intensity(1.2F * lum).blend(Trail.Blend.ADDITIVE).maxParticles(Math.round(48 * k)).seed(3).build());

        // ---- luzes: nucleo (sobe com a carga), chao (cena toda), clarao curto do impacto, revelacao
        List<Light> lights = new ArrayList<>();
        lights.add(Light.point(a.point("fx_core", 0)).color(primary).radius(3.5F * Math.min(1.5F, k)).falloff(1.8F)
                .intensity(1.1F * lum).track(Light.Param.WEIGHT, "charge").weightPhase("build").build());
        lights.add(Light.disc(a.point("fx_ground_sigil", 0.1), 1.4F).color(secondary).intensity(0.5F * lum).height(1.2F)
                .weightPhase("scene").build());
        lights.add(Light.point(a.point("fx_impact", 0)).color(accent).radius(5F * Math.min(1.4F, k)).falloff(2F)
                .intensity((family.impact() == ForgeFusion.Impact.BLOOM ? 0.9F : 1.6F) * lum).weightPhase("impact").build());
        lights.add(Light.point(a.point("fx_result", 0)).color(accent).radius(2.8F).falloff(2F).intensity(0.8F * lum)
                .track(Light.Param.WEIGHT, "bloom").weightPhase("reveal").build());

        return new Scene(tier.total(), timeline, new Decal[]{sigil.build()}, prims.toArray(Primitive[]::new),
                parts.toArray(ParticleEmitter[]::new), lights.toArray(Light[]::new));
    }

    /** Fluxo dos ingredientes ate a convergencia: a coreografia da familia (nao so a cor). */
    private static ParticleEmitter stream(Family family, Anchors a, float k) {
        Point conv = a.point("fx_convergence", 0);
        int max = Math.round(140 * k);
        float rate = 22F * k;
        ParticleEmitter.Builder b = switch (family.motion()) {
            case SPIRAL -> ParticleEmitter.at(a.point("fx_ingredient_origin", 0)).ring(0.7F, 0.1F).attract(conv, 5F).orbit(150F)
                    .speed(0.1F, 0.35F).drag(1.2F).lifetime(16, 24);
            case DRIFT -> ParticleEmitter.at(a.point("fx_orbit_center", 0)).ring(1.1F, 0.2F).attract(conv, 2.2F).orbit(45F)
                    .speed(0.02F, 0.1F).drag(0.8F).lifetime(26, 40);
            case STEP -> ParticleEmitter.at(a.point("fx_orbit_center", 0)).ring(0.8F, 0F).surfaceOnly().attract(conv, 4F)
                    .speed(0F, 0.05F).drag(2F).lifetime(16, 22);
            case DESCEND -> ParticleEmitter.at(a.point("fx_result", 1.3)).disc(0.55F).direction(0F, -1F, 0F).spread(12F)
                    .speed(0.3F, 0.6F).attract(conv, 2.5F).drag(0.6F).lifetime(18, 28);
            case WRENCH -> ParticleEmitter.at(a.point("fx_orbit_center", 0)).sphere(0.8F).surfaceOnly().attract(conv, 8F)
                    .turbulence(5F, 2F).speed(0.2F, 0.5F).drag(1.5F).lifetime(10, 18);
            case DIRECT -> ParticleEmitter.at(a.point("fx_orbit_center", 0)).ring(0.75F, 0F).surfaceOnly().attract(conv, 9F)
                    .drag(4F).speed(0F, 0.05F).facing(ParticleEmitter.Facing.VELOCITY).stretch(0.06F).lifetime(10, 16);
            case RISE -> ParticleEmitter.at(a.point("fx_ground_sigil", 0.1)).disc(0.85F).direction(0F, 1F, 0F).spread(20F)
                    .speed(0.35F, 0.7F).turbulence(1.2F, 1F).attract(conv, 1.8F).drag(0.5F).lifetime(22, 34);
            case SINK -> ParticleEmitter.at(a.point("fx_orbit_center", 0.2)).sphere(1.0F).surfaceOnly().attract(conv, 3.5F)
                    .gravity(1.2F).speed(0F, 0.08F).drag(1F).lifetime(20, 30);
            case BOUNCE -> ParticleEmitter.at(a.point("fx_ingredient_origin", 0)).disc(0.6F).direction(0F, 1F, 0F).spread(35F)
                    .speed(1.6F, 2.6F).gravity(9F).attract(conv, 3F).drag(0.4F).lifetime(14, 22);
        };
        int[] colors = family == Family.COMEDIC ? new int[]{family.primary(), family.secondary(), family.accent(), 0xFF8CFF6A}
                : new int[]{family.accent(), family.primary(), withAlpha(family.secondary(), 0.6F)};
        b.rate(rate).emitPhase("build").track(ParticleEmitter.Param.RATE, "flow").size(0.025F, 0.05F)
                .alphaOverLife(Trail.Curve.smooth(1F, 0F)).colors(colors).intensity(1.3F * family.light())
                .blend(Trail.Blend.ADDITIVE).maxParticles(max).seed(1);
        if (family.motion() != ForgeFusion.Motion.DIRECT) b.sizeOverLife(Trail.Curve.taper(0.15F, 0.6F));
        return b.build();
    }

    /** Estouro do impacto (passo 5), pela assinatura da familia. */
    private static ParticleEmitter impactBurst(Family family, Anchors a, float k) {
        int n = Math.round(28 * k);
        ParticleEmitter.Builder b = ParticleEmitter.at(a.point("fx_impact", 0));
        switch (family.impact()) {
            case NOVA -> b.ring(0.3F, 0.05F).radial(3.2F).direction(0F, 0.2F, 0F).spread(25F).speed(0.2F, 0.6F).drag(2.5F);
            case COLUMN -> b.disc(0.15F).direction(0F, 1F, 0F).spread(8F).speed(2.5F, 4.5F).drag(2F);
            case SHATTER -> b.sphere(0.2F).radial(4F).gravity(10F).speed(0.5F, 1.5F).drag(0.8F);
            case BLOOM -> b.sphere(0.3F).radial(0.8F).speed(0.05F, 0.2F).drag(1F).gravity(-0.4F);
            case IMPLODE -> b.sphere(0.25F).radial(2.2F).speed(0.1F, 0.3F).drag(3F);
            case POP -> b.sphere(0.2F).direction(0F, 1F, 0F).spread(70F).speed(2.5F, 4.5F).gravity(9F).drag(0.6F).spin(-360F, 360F);
        }
        int[] colors = family == Family.COMEDIC ? new int[]{0xFFFF7AD9, 0xFFFFD24A, 0xFF7AF0FF, 0xFF8CFF6A, 0xFFFFFFFF}
                : new int[]{family.accent(), family.primary()};
        b.burstAt("impact", n).lifetime(12, family.impact() == ForgeFusion.Impact.BLOOM ? 34 : 22)
                .size(family.impact() == ForgeFusion.Impact.POP ? 0.04F : 0.025F, family.impact() == ForgeFusion.Impact.POP ? 0.07F : 0.05F)
                .alphaOverLife(Trail.Curve.smooth(1F, 0F)).colors(colors).intensity(1.5F * family.light())
                .blend(family == Family.COMEDIC ? Trail.Blend.ALPHA : Trail.Blend.ADDITIVE).maxParticles(Math.max(n, 16)).seed(2);
        return b.build();
    }

    /** Timeline da cena (ver o cabecalho da classe). Publica para o self-test conferir marcas e fases. */
    public static Timeline timeline(Family family, Tier tier, ForgeFusion.Marks m) {
        int total = m.end();
        int impactEnd = Math.min(total, m.impact() + ForgeFusion.IMPACT_TICKS + 8);
        Timeline.Builder b = Timeline.builder(total)
                .phase("scene", 0, total, 6, 16)
                .phase("build", 0, m.impact(), 8, 2)
                .phase("resonance", m.resonance(), m.impact(), 6, 2)
                .phase("collapse", Math.max(m.accumulation(), m.impact() - 12), m.impact() + 2, 2, 2)
                .phase("impact", m.impact(), impactEnd, 0, 8)
                .phase("reveal", m.impact(), m.completion(), 4, 10)
                .phase("afterglow", m.completion(), total, 0, total - m.completion())
                .marker("converge", 0)
                .marker("resonate", m.resonance())
                .marker("accumulate", m.accumulation())
                .marker("impact", m.impact())
                .marker("reveal", m.revelation())
                .marker("complete", m.completion());
        // Vazao: constante na convergencia, mais forte no acumulo, zera no impacto.
        b.track("flow", keyframe(0, 0.6F), keyframe(m.resonance(), 0.8F), keyframe(m.accumulation(), 1.0F),
                keyframe(m.impact() - 2, 1.6F, Timeline.Easing.EASE_IN), keyframe(m.impact(), 0F));
        // Carga do nucleo: sobe em degraus suaves ate o impacto e despenca nele.
        b.track("charge", keyframe(0, 0.05F), keyframe(m.resonance(), 0.35F, Timeline.Easing.SMOOTH),
                keyframe(m.accumulation(), 0.6F, Timeline.Easing.SMOOTH), keyframe(m.impact(), 1.0F, Timeline.Easing.EASE_IN),
                keyframe(Math.min(total, m.impact() + 4), 0F, Timeline.Easing.EASE_OUT));
        // Onda do impacto (multiplicador de tamanho do anel) e o pilar que sobe.
        b.track("shock", keyframe(m.impact(), 0.2F), keyframe(Math.min(total, m.impact() + 12), 6F, Timeline.Easing.EASE_OUT));
        b.track("rise", keyframe(m.impact(), 0F), keyframe(Math.min(total, m.impact() + 5), 1F, Timeline.Easing.EASE_OUT));
        // Implosao: o anel fecha nos ultimos ticks antes do impacto.
        b.track("implode", keyframe(Math.max(0, m.impact() - 12), 6F), keyframe(m.impact(), 0.1F, Timeline.Easing.EASE_IN));
        // Revelacao: desabrocha (comico com exagero), segura e apaga.
        b.track("bloom", keyframe(m.impact(), 0F),
                keyframe(m.revelation(), 1F, family == Family.COMEDIC ? Timeline.Easing.OVERSHOOT : Timeline.Easing.EASE_OUT),
                keyframe(m.completion(), 0.7F), keyframe(total, 0F, Timeline.Easing.SMOOTH));
        // Selo: revelado durante a convergencia.
        b.track("sigil", keyframe(0, 0F), keyframe(Math.max(1, m.resonance()), 1F, Timeline.Easing.EASE_OUT));
        if (family.motion() == ForgeFusion.Motion.STEP) b.track("tick", stepped(m.impact(), 8, 30F));
        return b.build();
    }

    /** Rotacao em saltos de relogio: segura {@code hold - 2} ticks e salta {@code degrees} em 2 ticks, ate {@code end}. */
    static Timeline.Keyframe[] stepped(int end, int hold, float degrees) {
        List<Timeline.Keyframe> keys = new ArrayList<>();
        float angle = 0F;
        keys.add(keyframe(0, 0F));
        for (int t = hold; t + 2 <= end; t += hold) {
            keys.add(keyframe(t, angle));
            angle += degrees;
            keys.add(keyframe(t + 2, angle, Timeline.Easing.EASE_OUT));
        }
        return keys.toArray(Timeline.Keyframe[]::new);
    }

    static int withAlpha(int argb, float alpha) {
        int a = Math.round(255 * Math.max(0F, Math.min(1F, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Ancoras da bancada em {@code Point.facing} (direita, cima, frente) do referencial da instancia. */
    private record Anchors(Function<String, double[]> source) {
        Point point(String name, double up) {
            double[] o = source.apply(name);
            if (o == null) o = new double[]{0, 1.6, 0};
            // Manifesto: x = direita e z = norte negativo com a frente para o norte; o efeito usa yaw = frente da bancada.
            return Point.facing(o[0], o[1] + up, -o[2]);
        }
    }
}
