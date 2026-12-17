package com.respectcraft.finisher;

import com.respectcraft.RespectCraft;
import com.respectcraft.animation.PlayerAnimationDef;
import com.respectcraft.animation.PlayerAnimations;
import com.respectcraft.fx.FinisherFxDef;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import net.minecraft.resources.ResourceLocation;

/**
 * Catalogo das finalizacoes. Cada uma e um par de animacoes FULL_BODY com eventos temporizados (impacto, tremor,
 * FOV, som) e uma trilha de camera. Nada de classe por finalizacao.
 */
public final class Finishers {
    /** Evento de impacto no executor: o servidor toca som, particulas e o "tranco" da vitima. data = forca (1..3). */
    public static final ResourceLocation EVENT_HIT = RespectCraft.id("finisher_hit");

    public static final ResourceLocation TAKEDOWN_ID = RespectCraft.id("takedown");
    public static final ResourceLocation RASTEIRA_ID = RespectCraft.id("rasteira");

    /** Parametros enviados junto com o estado da animacao (NBT livre de PlayerAnimationState). */
    public static final String PARAM_FINISHER = "finisher";
    public static final String PARAM_ROLE = "role";
    public static final String PARAM_X = "ax";
    public static final String PARAM_Y = "ay";
    public static final String PARAM_Z = "az";
    public static final String PARAM_YAW = "yaw";

    private static final Map<ResourceLocation, FinisherDef> REGISTRY = new LinkedHashMap<>();

    /** Vitima caida durante a recuperacao (loop; o servidor para quando ela se recupera). */
    public static final PlayerAnimationDef KNOCKED_DOWN = PlayerAnimations.register(PlayerAnimationDef
            .builder(RespectCraft.id("knocked_down"), PlayerAnimations.PLAYER_FILE, "animation.respectcraft.player.knocked_down", 40)
            .loop().priority(40).transitionTicks(2).blend(PlayerAnimationDef.Blend.FULL_BODY).build());

    public static final FinisherDef TAKEDOWN = register(new FinisherDef(TAKEDOWN_ID,
            PlayerAnimations.register(PlayerAnimationDef
                    .builder(RespectCraft.id("finisher/takedown_attacker"), PlayerAnimations.PLAYER_FILE,
                            "animation.respectcraft.player.finisher.takedown_attacker", 60)
                    .priority(50).transitionTicks(2).blend(PlayerAnimationDef.Blend.FULL_BODY)
                    .event(0, PlayerAnimations.EVENT_SEQUENCE_START, "takedown")
                    .event(8, PlayerAnimations.EVENT_SOUND, "respectcraft:finisher.whoosh")
                    .event(14, EVENT_HIT, "1").event(14, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.35,6")
                    .event(26, EVENT_HIT, "1").event(26, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.45,6")
                    .event(36, PlayerAnimations.EVENT_SOUND, "respectcraft:finisher.whoosh")
                    .event(44, EVENT_HIT, "3").event(44, PlayerAnimations.EVENT_CAMERA_SHAKE, "1.0,14")
                    .event(44, PlayerAnimations.EVENT_CAMERA_FOV, "0.82,12")
                    .event(59, PlayerAnimations.EVENT_SEQUENCE_END, "takedown").build()),
            PlayerAnimations.register(PlayerAnimationDef
                    .builder(RespectCraft.id("finisher/takedown_victim"), PlayerAnimations.PLAYER_FILE,
                            "animation.respectcraft.player.finisher.takedown_victim", 60)
                    .priority(50).transitionTicks(2).blend(PlayerAnimationDef.Blend.FULL_BODY)
                    .event(14, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.6,8")
                    .event(26, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.7,8")
                    .event(44, PlayerAnimations.EVENT_CAMERA_SHAKE, "1.3,16")
                    .event(44, PlayerAnimations.EVENT_CAMERA_FOV, "1.15,10").build()),
            CameraTrack.of(
                    new CameraTrack.Key(0, 150, 4.6, 1.7, 1.1, 1.0, 0),
                    new CameraTrack.Key(14, 115, 3.3, 1.4, 1.1, 0.95, 2),
                    new CameraTrack.Key(30, 75, 3.0, 1.2, 1.0, 0.95, -2),
                    new CameraTrack.Key(44, 40, 2.6, 0.9, 0.6, 0.85, -5),
                    new CameraTrack.Key(60, 20, 4.2, 2.3, 0.4, 1.0, 0)),
            null, 3).withFx(new FinisherFxDef(RespectCraft.id("finisher_fx/takedown_scene"),
                    FinisherFxDef.Look.TAKEDOWN_FOCUS, FinisherFxDef.Tier.SUBTLE,
                    FinisherFxDef.Orientation.ARRIVING_FROM_ATTACKER))
            // Etapa 4.12: vitima da familia humanoide de referencia reage com a animacao compartilhada da familia
            // (override por entidade no RigBinding). Nenhuma entidade de gameplay usa a familia ainda.
            .withRigClip(new FinisherRigs.Clip(RespectCraft.id("fruit_humanoid_v1"), FinisherRole.VICTIM,
                    "finisher.takedown_victim")));

    public static final FinisherDef RASTEIRA = register(new FinisherDef(RASTEIRA_ID,
            PlayerAnimations.register(PlayerAnimationDef
                    .builder(RespectCraft.id("finisher/rasteira_attacker"), PlayerAnimations.PLAYER_FILE,
                            "animation.respectcraft.player.finisher.rasteira_attacker", 40)
                    .priority(50).transitionTicks(2).blend(PlayerAnimationDef.Blend.FULL_BODY)
                    .event(0, PlayerAnimations.EVENT_SEQUENCE_START, "rasteira")
                    .event(6, PlayerAnimations.EVENT_SOUND, "respectcraft:finisher.whoosh")
                    .event(14, EVENT_HIT, "2").event(14, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.8,10")
                    .event(14, PlayerAnimations.EVENT_CAMERA_FOV, "0.85,8")
                    .event(39, PlayerAnimations.EVENT_SEQUENCE_END, "rasteira").build()),
            PlayerAnimations.register(PlayerAnimationDef
                    .builder(RespectCraft.id("finisher/rasteira_victim"), PlayerAnimations.PLAYER_FILE,
                            "animation.respectcraft.player.finisher.rasteira_victim", 40)
                    .priority(50).transitionTicks(2).blend(PlayerAnimationDef.Blend.FULL_BODY)
                    .event(14, PlayerAnimations.EVENT_CAMERA_SHAKE, "1.1,12").build()),
            CameraTrack.of(
                    new CameraTrack.Key(0, 95, 4.0, 1.0, 0.9, 1.0, 0),
                    new CameraTrack.Key(14, 60, 2.8, 0.5, 0.5, 0.85, 4),
                    new CameraTrack.Key(40, 25, 4.3, 2.1, 0.3, 1.0, 0)),
            com.respectcraft.RespectCraft.id("combate/rasteira"), 2)
            .withFx(new FinisherFxDef(RespectCraft.id("finisher_fx/rasteira_scene"),
                    FinisherFxDef.Look.RASTEIRA_SWEEP, FinisherFxDef.Tier.MEDIUM, FinisherFxDef.Orientation.ANCHOR_YAW)));

    /**
     * Queda da vitima (evento no clip da vitima): o servidor solta poeira do chao e o baque, vistos por todos.
     * data = "forca,recuo" (forca 1..3; recuo em blocos para tras da vitima, onde o corpo realmente bate no chao).
     */
    public static final ResourceLocation EVENT_FALL = RespectCraft.id("finisher_fall");

    /**
     * Etapa 4.13.3: impacto decisivo de uma cena contra fruta: a musica da fruta para seco (sem fade) e o silencio vai
     * ate o fim da cena. So em {@code FinisherDef.entityVictimEvents}; sem data.
     */
    public static final ResourceLocation EVENT_SILENCE = RespectCraft.id("finisher_silence");

    public static final ResourceLocation COMBO_ID = RespectCraft.id("combo");

    /**
     * "Combo de rua" (Etapa 4, 7 s): guarda, direto no estomago, alvo dobra e cambaleia para a frente, chute frontal,
     * alvo e empurrado, cai de joelhos e termina em quatro apoios; o executor recua para a guarda e acompanha com o
     * olhar; o alvo levanta passando por um joelho e da um passo de volta; os dois relaxam. Cada participante tem o
     * seu clip (arquivo de combate), iniciados juntos pelo servidor.
     * Linha do tempo (ticks): 0 preparacao, 19 e 37 golpe (whoosh), 25 e 43 impacto, 62/65 queda,
     * 98 recuperacao, 139 encerramento.
     */
    public static final FinisherDef COMBO = register(new FinisherDef(COMBO_ID,
            PlayerAnimations.register(PlayerAnimationDef
                    .builder(RespectCraft.id("finisher/combo_attacker"), PlayerAnimations.COMBAT_FILE,
                            "animation.respectcraft.player.finisher.combo_attacker", 140)
                    .priority(50).transitionTicks(3).blend(PlayerAnimationDef.Blend.FULL_BODY)
                    .event(0, PlayerAnimations.EVENT_SEQUENCE_START, "combo")
                    .event(2, PlayerAnimations.EVENT_SOUND, "minecraft:item.armor.equip_leather")
                    .event(19, PlayerAnimations.EVENT_SOUND, "respectcraft:finisher.whoosh")
                    .event(25, EVENT_HIT, "1").event(25, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.4,6")
                    .event(37, PlayerAnimations.EVENT_SOUND, "respectcraft:finisher.whoosh")
                    .event(43, EVENT_HIT, "2").event(43, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.8,10")
                    .event(43, PlayerAnimations.EVENT_CAMERA_FOV, "0.86,8")
                    .event(124, PlayerAnimations.EVENT_SOUND, "minecraft:item.armor.equip_leather")
                    .event(139, PlayerAnimations.EVENT_SEQUENCE_END, "combo").build()),
            PlayerAnimations.register(PlayerAnimationDef
                    .builder(RespectCraft.id("finisher/combo_victim"), PlayerAnimations.COMBAT_FILE,
                            "animation.respectcraft.player.finisher.combo_victim", 140)
                    .priority(50).transitionTicks(3).blend(PlayerAnimationDef.Blend.FULL_BODY)
                    .event(25, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.6,8")
                    .event(43, PlayerAnimations.EVENT_CAMERA_SHAKE, "1.1,12")
                    .event(43, PlayerAnimations.EVENT_CAMERA_FOV, "1.12,10")
                    .event(62, EVENT_FALL, "2,0.4").event(62, PlayerAnimations.EVENT_CAMERA_SHAKE, "0.7,8")
                    .event(65, EVENT_FALL, "1,0.1")
                    .event(98, PlayerAnimations.EVENT_SOUND, "minecraft:item.armor.equip_generic").build()),
            CameraTrack.of(
                    new CameraTrack.Key(0, 150, 4.8, 1.8, 1.1, 1.0, 0),      // estabelecimento por tras do executor
                    new CameraTrack.Key(20, 108, 3.6, 1.4, 1.1, 0.95, 2),    // lateral: leitura do soco
                    new CameraTrack.Key(26, 100, 3.3, 1.3, 1.0, 0.92, 3),
                    new CameraTrack.Key(43, 82, 3.2, 0.9, 0.8, 0.88, -3),    // baixa: chute
                    new CameraTrack.Key(62, 58, 3.7, 2.0, 0.4, 0.95, -2),    // alta: queda
                    new CameraTrack.Key(92, 32, 4.0, 1.6, 0.5, 1.0, 0),      // orbita lenta com o alvo no chao
                    new CameraTrack.Key(122, 42, 4.4, 1.5, 1.0, 1.0, 0),     // alvo levantando
                    new CameraTrack.Key(140, 62, 4.8, 1.8, 1.1, 1.0, 0)),
            null, 3, true).withFx(new FinisherFxDef(RespectCraft.id("finisher_fx/combo_scene"),
                    FinisherFxDef.Look.COMBO_PRESSURE, FinisherFxDef.Tier.INTENSE,
                    FinisherFxDef.Orientation.ARRIVING_FROM_ATTACKER)));

    public static final ResourceLocation INFERNO_VERDICT_ID = RespectCraft.id("inferno_verdict");

    /**
     * Etapa 4.16: finalizacao demonstrativa de Fire. Exige o Element {@code respectcraft:fire} equipado e a
     * habilidade {@code respectcraft:element/fire/inferno_verdict} desbloqueada. Reutiliza os clips existentes da
     * biblioteca do jogador com efeitos visuais intensos no Calamidade_Awakening.
     */
    public static final FinisherDef INFERNO_VERDICT = register(new FinisherDef(INFERNO_VERDICT_ID,
            PlayerAnimations.register(PlayerAnimationDef
                    .builder(RespectCraft.id("finisher/inferno_verdict_attacker"), PlayerAnimations.PLAYER_FILE,
                            "animation.respectcraft.player.finisher.rasteira_attacker", 40)
                    .priority(50).transitionTicks(2).blend(PlayerAnimationDef.Blend.FULL_BODY)
                    .event(0, PlayerAnimations.EVENT_SEQUENCE_START, "inferno_verdict")
                    .event(6, PlayerAnimations.EVENT_SOUND, "minecraft:item.firecharge.use")
                    .event(14, EVENT_HIT, "3").event(14, PlayerAnimations.EVENT_CAMERA_SHAKE, "1.0,12")
                    .event(14, PlayerAnimations.EVENT_CAMERA_FOV, "0.82,10")
                    .event(39, PlayerAnimations.EVENT_SEQUENCE_END, "inferno_verdict").build()),
            PlayerAnimations.register(PlayerAnimationDef
                    .builder(RespectCraft.id("finisher/inferno_verdict_victim"), PlayerAnimations.PLAYER_FILE,
                            "animation.respectcraft.player.finisher.rasteira_victim", 40)
                    .priority(50).transitionTicks(2).blend(PlayerAnimationDef.Blend.FULL_BODY)
                    .event(14, PlayerAnimations.EVENT_CAMERA_SHAKE, "1.2,14").build()),
            CameraTrack.of(
                    new CameraTrack.Key(0, 100, 4.1, 1.1, 0.9, 1.0, 0),
                    new CameraTrack.Key(14, 58, 2.7, 0.6, 0.5, 0.84, 5),
                    new CameraTrack.Key(40, 22, 4.3, 2.1, 0.3, 1.0, 0)),
            RespectCraft.id("element/fire/inferno_verdict"), 3)
            .withElement(com.respectcraft.profile.Elements.FIRE)
            .withFx(new FinisherFxDef(RespectCraft.id("finisher_fx/inferno_verdict_scene"),
                    FinisherFxDef.Look.RASTEIRA_SWEEP, FinisherFxDef.Tier.INTENSE,
                    FinisherFxDef.Orientation.ARRIVING_FROM_ATTACKER)));

    static {
        // Etapa 4.16.2 (experimental): brasas depois da execucao confirmada de Inferno Verdict. Raio, queima e numero
        // de alvos escalam com Inteligencia, Forca e Carisma (FireScaling.INFERNO_VERDICT), fixados no inicio da cena.
        com.respectcraft.scaling.ScalingRegistry.register(com.respectcraft.scaling.ScalingRegistry.OwnerKind.FINISHER,
                INFERNO_VERDICT_ID, com.respectcraft.skill.FireScaling.INFERNO_VERDICT);
        FinisherScalingHooks.register(INFERNO_VERDICT_ID, Finishers::infernoEmbers);
    }

    private static void infernoEmbers(net.minecraft.world.entity.LivingEntity attacker, net.minecraft.world.entity.LivingEntity target,
                                      com.respectcraft.scaling.ScalingSnapshot scaling) {
        if (!(attacker.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var values = scaling.values();
        double radius = values.value(com.respectcraft.scaling.SkillProperties.RADIUS, 2.5);
        int seconds = values.intValue(com.respectcraft.scaling.SkillProperties.BURN_DURATION, 3);
        int max = values.intValue(com.respectcraft.scaling.SkillProperties.MAX_TARGETS, 2);
        var center = target.position();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME, center.x, center.y + 0.3, center.z,
                (int) (radius * 12), radius * 0.5, 0.2, radius * 0.5, 0.02);
        if (max <= 0 || seconds <= 0) return;
        var box = new net.minecraft.world.phys.AABB(center, center).inflate(radius);
        var nearby = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box, e -> e != attacker && e != target
                && e.isAlive() && !e.isSpectator() && e.distanceToSqr(center) <= radius * radius
                && !com.respectcraft.scaling.ScalingConditions.isAlly(attacker, e)
                && !com.respectcraft.testgame.FinisherTestMechanic.inSession(e)
                && !(e instanceof net.minecraft.server.level.ServerPlayer p && attacker instanceof net.minecraft.world.entity.player.Player a
                        && !a.canHarmPlayer(p)));
        nearby.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(center)));
        for (int i = 0; i < Math.min(max, nearby.size()); i++) nearby.get(i).igniteForSeconds(seconds);
    }

    private Finishers() {}

    public static synchronized FinisherDef register(FinisherDef def) {
        if (REGISTRY.putIfAbsent(def.id(), def) != null) throw new IllegalStateException("Finalizacao duplicada: " + def.id());
        return def;
    }

    public static FinisherDef get(ResourceLocation id) { return REGISTRY.get(id); }

    public static Collection<FinisherDef> all() { return Collections.unmodifiableCollection(REGISTRY.values()); }

    /** Finalizacao da qual esta animacao faz parte (executor ou vitima), ou null. */
    public static FinisherDef byAnimation(ResourceLocation animation) {
        for (FinisherDef def : REGISTRY.values()) {
            if (def.attacker().id().equals(animation) || (def.victim() != null && def.victim().id().equals(animation))) return def;
        }
        return null;
    }

    /** Verifica se o executor cumpre os requisitos de habilidade e Element da finalizacao (puro). */
    public static boolean meetsRequirements(FinisherDef def, Predicate<ResourceLocation> hasSkill,
                                            Predicate<String> hasElement) {
        if (def == null) return false;
        if (def.isElemental() && !hasElement.test(def.requiredElement())) return false;
        return def.requiresSkill() == null || hasSkill.test(def.requiresSkill());
    }

    /** Sorteio ponderado entre as finalizacoes COMUNS liberadas (alvo jogador ou mob; nunca exclusivas de chefe). */
    public static FinisherDef pick(Predicate<ResourceLocation> hasSkill, RandomGenerator random) {
        return pickFor(REGISTRY.values(), FinisherParticipants.Kind.MOB, null, hasSkill, random).orElse(TAKEDOWN);
    }

    /** Sorteio ponderado entre as finalizacoes do catalogo que podem executar este alvo (Etapa 4.10.1). */
    public static Optional<FinisherDef> pickFor(FinisherParticipants.Kind victimKind, ResourceLocation victimType,
                                                Predicate<ResourceLocation> hasSkill, RandomGenerator random) {
        return pickFor(REGISTRY.values(), victimKind, victimType, hasSkill, random);
    }

    /**
     * Regra pura (coberta pelo {@code SelfTest} com catalogos de teste nao registrados): so entram as finalizacoes
     * cuja {@link FinisherTargeting} aceita o alvo e cuja habilidade exigida o executor tem. Chefe sem finalizacao
     * exclusiva liberada = vazio (a cena e recusada antes de comecar).
     */
    public static Optional<FinisherDef> pickFor(Collection<FinisherDef> catalog, FinisherParticipants.Kind victimKind,
                                                ResourceLocation victimType, Predicate<ResourceLocation> hasSkill,
                                                RandomGenerator random) {
        return pickFor(catalog, victimKind, victimType, hasSkill, random, def -> true);
    }

    /**
     * Igual, com um filtro extra (Etapa 4.12: {@code FinisherEligibility} — requisitos e clips de rig dos dois lados).
     * Sem {@code hasElement}, finalizacoes elementais nao entram no sorteio.
     */
    public static Optional<FinisherDef> pickFor(Collection<FinisherDef> catalog, FinisherParticipants.Kind victimKind,
                                                ResourceLocation victimType, Predicate<ResourceLocation> hasSkill,
                                                RandomGenerator random, Predicate<FinisherDef> supported) {
        return pickFor(catalog, victimKind, victimType, hasSkill, e -> false, null, random, supported);
    }

    /**
     * Etapa 4.16: sorteio com suporte a Elements equipados e finalizacao elemental preferida.
     * Se {@code preferredFinisherId} for elegivel contra este alvo, ela e escolhida diretamente; caso contrario,
     * sorteia entre todas as opcoes elegiveis (convencionais + elementais liberadas).
     */
    public static Optional<FinisherDef> pickFor(Collection<FinisherDef> catalog, FinisherParticipants.Kind victimKind,
                                                ResourceLocation victimType, Predicate<ResourceLocation> hasSkill,
                                                Predicate<String> hasElement, ResourceLocation preferredFinisherId,
                                                RandomGenerator random, Predicate<FinisherDef> supported) {
        return pickFor(catalog, victimKind, victimType, hasSkill, hasElement, preferredFinisherId, random, supported, def -> true);
    }

    /**
     * Stage 4.19: same, plus the executor's unlock gate (only common finishers are gated; see
     * {@link FinisherSelection#candidates(Collection, FinisherParticipants.Kind, ResourceLocation, Predicate, Predicate, Predicate)}).
     * A locked preferred finisher is not picked.
     */
    public static Optional<FinisherDef> pickFor(Collection<FinisherDef> catalog, FinisherParticipants.Kind victimKind,
                                                ResourceLocation victimType, Predicate<ResourceLocation> hasSkill,
                                                Predicate<String> hasElement, ResourceLocation preferredFinisherId,
                                                RandomGenerator random, Predicate<FinisherDef> supported,
                                                Predicate<FinisherDef> unlocked) {
        // Etapa 4.13.3: a politica por categoria de vitima (PLAYER/BOSS/MOB, pools de NPC) mora em FinisherSelection;
        // por cima dela, o Element exigido pelas finalizacoes elementais (4.16) e a preferida do jogador.
        List<FinisherDef> options = options(catalog, victimKind, victimType, hasSkill, hasElement, supported, unlocked);
        int total = 0;
        for (FinisherDef def : options) {
            if (preferredFinisherId != null && preferredFinisherId.equals(def.id())) return Optional.of(def);
            total += def.weight();
        }
        if (options.isEmpty()) return Optional.empty();
        int roll = random.nextInt(Math.max(1, total));
        for (FinisherDef def : options) {
            roll -= def.weight();
            if (roll < 0) return Optional.of(def);
        }
        return Optional.of(options.get(0));
    }

    /**
     * Finisher Selection &amp; Loadout (roadmap item 4): every finisher this executor may use against this target, in
     * catalog order — the selection policy ({@link FinisherSelection}, unlock gate included) plus the Element of
     * elemental finishers. The same list {@link #pickFor} draws from; the loadout ({@code finisher.loadout}) only chooses
     * inside it.
     */
    public static List<FinisherDef> options(Collection<FinisherDef> catalog, FinisherParticipants.Kind victimKind,
                                            ResourceLocation victimType, Predicate<ResourceLocation> hasSkill,
                                            Predicate<String> hasElement, Predicate<FinisherDef> supported,
                                            Predicate<FinisherDef> unlocked) {
        List<FinisherDef> out = new ArrayList<>();
        for (FinisherDef def : FinisherSelection.candidates(catalog, victimKind, victimType, hasSkill, supported, unlocked)) {
            if (def.isElemental() && !hasElement.test(def.requiredElement())) continue;
            out.add(def);
        }
        return out;
    }

    /** Inicia o catalogo (comuns acima + pools de NPC, Etapa 4.13.3). Chamado no construtor do mod. */
    public static void bootstrap() { FruitFinishers.bootstrap(); }
}
