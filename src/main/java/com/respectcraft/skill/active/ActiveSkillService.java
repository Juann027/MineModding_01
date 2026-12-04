package com.respectcraft.skill.active;

import com.respectcraft.RespectCraft;
import com.respectcraft.animation.PlayerAnimationEvent;
import com.respectcraft.animation.PlayerAnimationService;
import com.respectcraft.fx.SkillFx;
import com.respectcraft.network.GameplayNetworking;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ElementLoadout;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.scaling.ScalingContext;
import com.respectcraft.scaling.ScalingRegistry;
import com.respectcraft.scaling.ScalingSnapshot;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.skill.Skills;
import com.respectcraft.testgame.FinisherTestMechanic;
import dev.calamidade_awakening.api.v1.Effects;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Motor autoritativo de habilidades ativas no servidor (Etapa 4.16): ativacao, cooldowns individuais, timeline,
 * animacoes, VFX no Calamidade, cancelamento seguro e sincronizacao multiplayer.
 * Sem processamento por tick para jogadores ociosos: {@link #onServerTick} so percorre conjuracoes em andamento.
 */
public final class ActiveSkillService {
    private static final Map<UUID, Map<ResourceLocation, Long>> COOLDOWNS = new ConcurrentHashMap<>();
    private static final Map<UUID, ActiveCast> CASTS = new ConcurrentHashMap<>();

    private static final class ActiveCast {
        final ServerPlayer caster;
        final ActiveSkillDef def;
        final long startTick;
        final Optional<Effects.Handle> fxHandle;
        final ScalingSnapshot scaling;
        boolean executed;

        ActiveCast(ServerPlayer caster, ActiveSkillDef def, long startTick, Optional<Effects.Handle> fxHandle,
                   ScalingSnapshot scaling) {
            this.caster = caster;
            this.def = def;
            this.startTick = startTick;
            this.fxHandle = fxHandle;
            this.scaling = scaling;
        }
    }

    private ActiveSkillService() {}

    /** Equipar/desequipar uma habilidade ativa em um espaco (0..ACTIVE_SLOTS-1). Servidor autoritativo. */
    public static boolean equip(ServerPlayer player, int slotIndex, ResourceLocation skillId) {
        if (slotIndex < 0 || slotIndex >= ElementLoadout.ACTIVE_SLOTS) return false;
        CharacterProfile profile = ProfileService.get(player);
        String raw = "";
        if (skillId != null && !skillId.getPath().equals("empty")) {
            SkillDef def = Skills.get(skillId);
            if (def == null || !profile.hasSkill(def.id().toString()) || def.activeSkillId().isEmpty()) {
                ProfileService.sync(player);
                return false;
            }
            raw = def.id().toString();
        }
        ProfileService.set(player, profile.withElementalLoadout(profile.elemental().withEquipped(slotIndex, raw)));
        return true;
    }

    /** Selecionar ou limpar a finalizacao elemental preferida. Servidor autoritativo. */
    public static boolean selectFinisher(ServerPlayer player, ResourceLocation skillId) {
        CharacterProfile profile = ProfileService.get(player);
        String raw = "";
        if (skillId != null && !skillId.getPath().equals("empty")) {
            SkillDef def = Skills.get(skillId);
            if (def == null || !profile.hasSkill(def.id().toString()) || def.finisherId().isEmpty()) {
                ProfileService.sync(player);
                return false;
            }
            raw = def.id().toString();
        }
        ProfileService.set(player, profile.withElementalLoadout(profile.elemental().withFinisher(raw)));
        return true;
    }

    /** Ativa a habilidade equipada no espaco {@code slotIndex} (pedido do cliente ou comando). */
    public static boolean castSlot(ServerPlayer player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= ElementLoadout.ACTIVE_SLOTS) return false;
        CharacterProfile profile = ProfileService.get(player);
        String skillIdStr = profile.elemental().equipped().get(slotIndex);
        if (skillIdStr == null || skillIdStr.isEmpty()) return false;
        SkillDef skill = Skills.get(skillIdStr);
        if (skill == null || skill.activeSkillId().isEmpty()) return false;
        return castById(player, skill.activeSkillId().get());
    }

    /** Ativa uma habilidade ativa pelo id registrado em {@link ActiveSkills}. */
    public static boolean castById(ServerPlayer player, ResourceLocation activeId) {
        if (!player.isAlive() || player.isSpectator()) return false;
        ActiveSkillDef def = ActiveSkills.get(activeId);
        if (def == null) return false;
        CharacterProfile profile = ProfileService.get(player);
        long now = player.level().getGameTime();
        long readyAt = cooldownMap(player.getUUID()).getOrDefault(def.id(), 0L);
        String blocker = ActiveSkillRules.castBlocker(def, profile, FinisherTestMechanic.inSession(player),
                CASTS.containsKey(player.getUUID()), readyAt, now);
        if (blocker != null) {
            if ("cooldown".equals(blocker)) {
                int secs = Math.max(1, (ActiveSkillRules.remainingCooldown(readyAt, now) + 19) / 20);
                player.displayClientMessage(Component.translatable("msg.respectcraft.active_skill.cooldown", secs), true);
            } else {
                player.displayClientMessage(Component.translatable("msg.respectcraft.active_skill.blocked." + blocker), true);
            }
            syncCooldowns(player);
            return false;
        }
        Optional<String> condDenial = def.condition().check(player, def);
        if (condDenial.isPresent()) {
            player.displayClientMessage(Component.translatable("msg.respectcraft.active_skill.blocked." + condDenial.get()), true);
            return false;
        }

        // Etapa 4.16.2: valores escalados fixados na ativacao (ON_ACTIVATION): atributos da ficha agora; mudar
        // atributos no meio da conjuracao nao altera nada.
        ScalingSnapshot scaling = ScalingRegistry.snapshot(ScalingRegistry.OwnerKind.ACTIVE, def.id(), ScalingContext.of(profile));
        int cooldown = def.cooldownTicks(scaling.values());
        // Inicia cooldown individual, animacao e VFX no Calamidade.
        if (cooldown > 0) {
            cooldownMap(player.getUUID()).put(def.id(), now + cooldown);
        }
        if (def.animation() != null) {
            PlayerAnimationService.play(player, def.animation());
        }
        Optional<Effects.Handle> fxHandle = SkillFx.play(player.serverLevel(), def.fxId(),
                player.position().add(player.getLookAngle().scale(1.2)), player);

        var ctx = new ActiveSkillDef.CastContext(player, def, now, scaling);
        try {
            def.handler().onStart(ctx);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.error("Active skill {} onStart failed", def.id(), e);
            SkillFx.stop(fxHandle);
            return false;
        }

        if (def.castTicks() <= 0) {
            execute(ctx);
        } else {
            ActiveCast cast = new ActiveCast(player, def, now, fxHandle, scaling);
            CASTS.put(player.getUUID(), cast);
            if (def.executeTick() == 0) {
                cast.executed = true;
                execute(ctx);
            }
        }
        syncCooldowns(player);
        return true;
    }

    private static void execute(ActiveSkillDef.CastContext ctx) {
        try {
            List<LivingEntity> targets = ActiveSkillTargeting.selectTargets(ctx.caster(), ctx.def(), ctx.scaling().values());
            ctx.def().handler().onExecute(ctx, targets);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.error("Active skill {} onExecute failed", ctx.def().id(), e);
        }
    }

    /** Cancela qualquer conjuracao em andamento do jogador, parando animacao e VFX com seguranca. */
    public static void cancel(ServerPlayer player, ActiveSkillDef.CancelReason reason) {
        ActiveCast cast = CASTS.remove(player.getUUID());
        if (cast == null) return;
        SkillFx.stop(cast.fxHandle);
        if (cast.def.animation() != null) {
            PlayerAnimationService.current(player).ifPresent(state -> {
                if (cast.def.animation().equals(state.animation())) {
                    PlayerAnimationService.stop(player, PlayerAnimationEvent.EndReason.STOPPED);
                }
            });
        }
        try {
            cast.def.handler().onCancel(new ActiveSkillDef.CastContext(player, cast.def, cast.startTick, cast.scaling), reason);
        } catch (RuntimeException e) {
            RespectCraft.LOGGER.error("Active skill {} onCancel failed", cast.def.id(), e);
        }
    }

    /**
     * Chamado atomicamente ao substituir um Element: cancela conjuracoes associadas as habilidades removidas
     * e limpa os cooldowns delas.
     */
    public static void onElementReplaced(ServerPlayer player, Collection<String> removedSkillIds) {
        if (removedSkillIds == null || removedSkillIds.isEmpty()) return;
        ActiveCast cast = CASTS.get(player.getUUID());
        if (cast != null && cast.def.requiredSkill() != null
                && removedSkillIds.contains(cast.def.requiredSkill().toString())) {
            cancel(player, ActiveSkillDef.CancelReason.ELEMENT_REPLACED);
        }
        Map<ResourceLocation, Long> map = COOLDOWNS.get(player.getUUID());
        if (map != null) {
            for (String removed : removedSkillIds) {
                SkillDef def = Skills.get(removed);
                if (def != null) def.activeSkillId().ifPresent(map::remove);
            }
        }
        syncCooldowns(player);
    }

    /** Envia ao dono os ticks restantes de cooldown das habilidades em recarga. */
    public static void syncCooldowns(ServerPlayer player) {
        long now = player.level().getGameTime();
        Map<ResourceLocation, Long> raw = COOLDOWNS.get(player.getUUID());
        Map<ResourceLocation, Integer> remaining = new LinkedHashMap<>();
        if (raw != null) {
            raw.entrySet().removeIf(e -> e.getValue() <= now);
            for (var entry : raw.entrySet()) {
                int rem = ActiveSkillRules.remainingCooldown(entry.getValue(), now);
                if (rem > 0) remaining.put(entry.getKey(), rem);
            }
        }
        PacketDistributor.sendToPlayer(player, new GameplayNetworking.ActiveSkillStateSync(remaining));
    }

    private static Map<ResourceLocation, Long> cooldownMap(UUID uuid) {
        return COOLDOWNS.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>());
    }

    // ------------------------------------------------------------ Eventos

    public static void onServerTick(ServerTickEvent.Post event) {
        if (CASTS.isEmpty()) return;
        List<ActiveCast> snapshot = new ArrayList<>(CASTS.values());
        for (ActiveCast cast : snapshot) {
            ServerPlayer caster = cast.caster;
            if (!caster.isAlive() || caster.isRemoved() || FinisherTestMechanic.inSession(caster)) {
                cancel(caster, FinisherTestMechanic.inSession(caster)
                        ? ActiveSkillDef.CancelReason.FINISHER : ActiveSkillDef.CancelReason.DEATH);
                continue;
            }
            long now = caster.level().getGameTime();
            int elapsed = (int) Math.max(0L, now - cast.startTick);
            var ctx = new ActiveSkillDef.CastContext(caster, cast.def, cast.startTick, cast.scaling);
            try {
                cast.def.handler().onTick(ctx, elapsed);
            } catch (RuntimeException e) {
                RespectCraft.LOGGER.error("Active skill {} onTick failed", cast.def.id(), e);
                cancel(caster, ActiveSkillDef.CancelReason.MANUAL);
                continue;
            }
            if (!cast.executed && elapsed >= cast.def.executeTick()) {
                cast.executed = true;
                execute(ctx);
            }
            if (elapsed >= cast.def.castTicks()) {
                CASTS.remove(caster.getUUID(), cast);
            }
        }
    }

    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getNewDamage() <= 0F) return;
        ActiveCast cast = CASTS.get(player.getUUID());
        if (cast != null && cast.def.interruptOnHurt()) {
            cancel(player, ActiveSkillDef.CancelReason.HURT);
        }
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, ActiveSkillDef.CancelReason.DEATH);
        }
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, ActiveSkillDef.CancelReason.DIMENSION_CHANGE);
            syncCooldowns(player);
        }
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncCooldowns(player);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player, ActiveSkillDef.CancelReason.LOGOUT);
            COOLDOWNS.remove(player.getUUID());
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        for (ActiveCast cast : new ArrayList<>(CASTS.values())) {
            cancel(cast.caster, ActiveSkillDef.CancelReason.SERVER_STOPPING);
        }
        CASTS.clear();
        COOLDOWNS.clear();
    }
}
