package com.respectcraft.finisher.loadout;

import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.FinisherDef;
import com.respectcraft.finisher.FinisherEligibility;
import com.respectcraft.finisher.FinisherParticipants;
import com.respectcraft.finisher.FinisherSelection;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.network.FinisherLoadoutNetworking;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.registry.ModAttachments;
import com.respectcraft.testgame.FinisherTestMechanic;
import com.respectcraft.unlock.UnlockService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Single owner of the finisher loadout (roadmap item 4, Finisher Selection &amp; Loadout). Server-authoritative:
 *
 * <ul>
 *   <li><b>Editing</b> (mode, preset) only through {@link #handle} (packet) or the commands; every change is checked here
 *       (known finisher, {@link FinisherSelection#pvpLoadoutAllowed}, room) and synced once.</li>
 *   <li><b>Selection</b> only against a PLAYER victim (the permanent policy: mobs, NPC pools and bosses keep the server's
 *       pick). The list always comes from {@link Finishers#options} with the same checks as the start (skill, Element,
 *       rigs, unlock gate); the loadout only chooses inside it.</li>
 *   <li><b>Manual</b>: {@link #offer} sends the options to the attacker and keeps them in a transient session (never
 *       saved); {@link #choice} accepts one answer per offer, inside {@link FinisherLoadoutRules#CHOICE_TICKS}, and only an
 *       id that was offered and is still allowed. Choosing never pauses the server nor protects anyone.</li>
 * </ul>
 */
public final class FinisherLoadoutService {
    private FinisherLoadoutService() {}

    /** Request limit per player: {@link #BURST} per {@link #WINDOW} ticks. */
    public static final int BURST = 10, WINDOW = 20;

    /** Transient per-player state (attachment without save): the open Manual offer and the request limiter. */
    public static final class Session {
        int token;
        @Nullable UUID victim;
        List<String> offered = List.of();
        long until;
        long windowStart;
        int count;
    }

    public static FinisherLoadout get(ServerPlayer player) { return player.getData(ModAttachments.FINISHER_LOADOUT); }

    public static FinisherLoadout.Mode mode(ServerPlayer player) { return get(player).mode(); }

    private static void set(ServerPlayer player, FinisherLoadout loadout) {
        player.setData(ModAttachments.FINISHER_LOADOUT, loadout);
        sync(player);
    }

    // ------------------------------------------------------------------ editing

    public static boolean setMode(ServerPlayer player, FinisherLoadout.Mode mode) {
        FinisherLoadout current = get(player);
        if (current.mode() == mode) return false;
        set(player, current.withMode(mode));
        return true;
    }

    /** Adds or removes one preset entry; the refusal (if any) is the reason shown to the player. */
    public static FinisherLoadoutRules.Refusal toggle(ServerPlayer player, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        FinisherDef def = rl == null ? null : Finishers.get(rl);
        FinisherLoadoutRules.Change change = FinisherLoadoutRules.toggle(get(player), id, def != null,
                def != null && FinisherSelection.pvpLoadoutAllowed(def));
        if (change.ok()) set(player, change.loadout());
        return change.refusal();
    }

    public static void clearPreset(ServerPlayer player) {
        if (!get(player).preset().isEmpty()) set(player, get(player).withPreset(List.of()));
    }

    public static void handle(ServerPlayer player, FinisherLoadoutNetworking.Request request) {
        if (!allow(player)) return;
        switch (request.action()) {
            case FinisherLoadoutNetworking.ACTION_REFRESH -> sync(player);
            case FinisherLoadoutNetworking.ACTION_MODE -> {
                if (!setMode(player, FinisherLoadout.Mode.byOrdinal(request.mode()))) sync(player);
            }
            case FinisherLoadoutNetworking.ACTION_TOGGLE -> {
                FinisherLoadoutRules.Refusal refusal = toggle(player, request.id());
                if (refusal != FinisherLoadoutRules.Refusal.NONE) {
                    player.displayClientMessage(Component.translatable(refusalKey(refusal)), true);
                    sync(player);
                }
            }
            case FinisherLoadoutNetworking.ACTION_CLEAR -> clearPreset(player);
            default -> { }
        }
    }

    public static String refusalKey(FinisherLoadoutRules.Refusal refusal) {
        return "finisher_loadout.respectcraft.refusal." + refusal.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean allow(ServerPlayer player) {
        Session s = player.getData(ModAttachments.FINISHER_CHOICE);
        long now = player.serverLevel().getGameTime();
        if (now - s.windowStart >= WINDOW || now < s.windowStart) {
            s.windowStart = now;
            s.count = 0;
        }
        return ++s.count <= BURST;
    }

    // ------------------------------------------------------------------ sync

    /** Loadout-eligible finishers (common, with a PvP clip) and this player's status for each, in catalog order. */
    public static List<FinisherLoadoutNetworking.Entry> entries(ServerPlayer player) {
        CharacterProfile profile = ProfileService.get(player);
        List<FinisherLoadoutNetworking.Entry> out = new ArrayList<>();
        for (FinisherDef def : Finishers.all()) {
            if (!FinisherSelection.pvpLoadoutAllowed(def)) continue;
            int status;
            if (UnlockService.finisherLock(player, def) != null) status = FinisherLoadoutNetworking.STATUS_LOCKED;
            else if (def.isElemental() && !profile.hasElement(def.requiredElement())) status = FinisherLoadoutNetworking.STATUS_NEEDS_ELEMENT;
            else if (def.requiresSkill() != null && !profile.hasSkill(def.requiresSkill().toString())) status = FinisherLoadoutNetworking.STATUS_NEEDS_SKILL;
            else status = FinisherLoadoutNetworking.STATUS_AVAILABLE;
            out.add(new FinisherLoadoutNetworking.Entry(def.id().toString(), status));
        }
        return out;
    }

    public static void sync(ServerPlayer player) {
        FinisherLoadout l = get(player);
        PacketDistributor.sendToPlayer(player, FinisherLoadoutNetworking.sync(l.mode().ordinal(), l.preset(), entries(player)));
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    // ------------------------------------------------------------------ selection

    /** Every finisher this player may use against this target now (same checks as the start). */
    public static List<FinisherDef> candidates(ServerPlayer attacker, LivingEntity target) {
        CharacterProfile profile = ProfileService.get(attacker);
        return Finishers.options(Finishers.all(), FinisherParticipants.kindOf(target), FinisherParticipants.typeId(target),
                skill -> profile.hasSkill(skill.toString()), profile::hasElement,
                def -> FinisherEligibility.evaluate(def, attacker, target).eligible(), UnlockService.finisherGate(attacker));
    }

    /** The loadout applies only against a PLAYER victim (permanent selection policy). */
    public static boolean applies(LivingEntity target) {
        return FinisherParticipants.kindOf(target) == FinisherParticipants.Kind.PLAYER;
    }

    /**
     * Preset pick against a player victim, only among the preset entries allowed now. Empty = nothing in the preset fits
     * (or nothing is allowed at all): the start then runs the normal draw, so the fallback is exactly Random mode.
     */
    public static Optional<FinisherDef> pickPreset(ServerPlayer attacker, LivingEntity target, RandomGenerator random) {
        FinisherLoadoutRules.Decision<FinisherDef> d = FinisherLoadoutRules.decide(get(attacker).withMode(FinisherLoadout.Mode.PRESET),
                candidates(attacker, target), def -> def.id().toString(), FinisherDef::weight, random);
        if (d.kind() != FinisherLoadoutRules.Kind.PICK) return Optional.empty();
        RespectCraft.LOGGER.debug("Finisher loadout: {} -> {} ({})", attacker.getGameProfile().getName(), d.pick().id(), d.source());
        return Optional.of(d.pick());
    }

    /** Manual decision against a player victim (PICK when only one finisher is allowed). */
    public static FinisherLoadoutRules.Decision<FinisherDef> manual(ServerPlayer attacker, LivingEntity target) {
        return FinisherLoadoutRules.decide(get(attacker).withMode(FinisherLoadout.Mode.MANUAL), candidates(attacker, target),
                def -> def.id().toString(), FinisherDef::weight, null);
    }

    /** Is this finisher still allowed for this attacker against this target (re-check at accept/answer time)? */
    public static boolean stillAllowed(ServerPlayer attacker, LivingEntity target, FinisherDef def) {
        return def != null && candidates(attacker, target).contains(def);
    }

    /** Opens a Manual offer (replaces any older one of this attacker) and sends the carousel. */
    public static void offer(ServerPlayer attacker, ServerPlayer victim, List<FinisherDef> options) {
        Session s = attacker.getData(ModAttachments.FINISHER_CHOICE);
        s.token++;
        s.victim = victim.getUUID();
        s.offered = options.stream().map(d -> d.id().toString()).toList();
        s.until = attacker.serverLevel().getGameTime() + FinisherLoadoutRules.CHOICE_TICKS;
        PacketDistributor.sendToPlayer(attacker, new FinisherLoadoutNetworking.Offer(s.token, victim.getGameProfile().getName(),
                s.offered, FinisherLoadoutRules.CHOICE_TICKS));
    }

    /** Open offer of this attacker (diagnostics/probe): the offered ids, or empty. */
    public static List<String> openOffer(ServerPlayer attacker) {
        Session s = attacker.getData(ModAttachments.FINISHER_CHOICE);
        return s.victim == null || FinisherLoadoutRules.expired(attacker.serverLevel().getGameTime(), s.until) ? List.of() : s.offered;
    }

    /** Token of the open offer (probe only). */
    public static int offerToken(ServerPlayer attacker) { return attacker.getData(ModAttachments.FINISHER_CHOICE).token; }

    /**
     * The attacker's answer. One answer per offer: the session is cleared first, so a repeated packet does nothing.
     * Valid = same token, in time, victim online, id offered and still allowed; then the invite goes out bound to it.
     */
    public static void choice(ServerPlayer attacker, FinisherLoadoutNetworking.Choice choice) {
        Session s = attacker.getData(ModAttachments.FINISHER_CHOICE);
        if (s.victim == null || choice.token() != s.token) return;
        UUID victimId = s.victim;
        List<String> offered = s.offered;
        long until = s.until;
        s.victim = null;
        s.offered = List.of();
        if (choice.id().isEmpty()) {
            attacker.displayClientMessage(Component.translatable("finisher_loadout.respectcraft.choice.cancelled"), true);
            return;
        }
        if (FinisherLoadoutRules.expired(attacker.serverLevel().getGameTime(), until)) {
            attacker.displayClientMessage(Component.translatable("finisher_loadout.respectcraft.choice.expired"), true);
            return;
        }
        ServerPlayer victim = attacker.server.getPlayerList().getPlayer(victimId);
        if (victim == null) {
            attacker.displayClientMessage(Component.translatable("finisher_loadout.respectcraft.choice.gone"), true);
            return;
        }
        FinisherDef def = FinisherLoadoutRules.acceptChoice(choice.id(), offered, candidates(attacker, victim), d -> d.id().toString());
        if (def == null) {
            attacker.displayClientMessage(Component.translatable("finisher_loadout.respectcraft.choice.unavailable"), true);
            return;
        }
        FinisherTestMechanic.inviteChosen(attacker, victim, def);
    }
}
