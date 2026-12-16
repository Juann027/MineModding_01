package com.respectcraft.unlock;

import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.BossDefeatEvent;
import com.respectcraft.finisher.FinisherDef;
import com.respectcraft.finisher.FinisherTargeting;
import com.respectcraft.finisher.Finishers;
import com.respectcraft.network.UnlockNetworking;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.quest.QuestCompletedEvent;
import com.respectcraft.quest.QuestService;
import com.respectcraft.registry.ModAttachments;
import com.respectcraft.unlock.rules.UnlockCatalog;
import com.respectcraft.unlock.rules.UnlockFacts;
import com.respectcraft.unlock.rules.UnlockLedger;
import com.respectcraft.unlock.rules.UnlockRequirement;
import com.respectcraft.unlock.rules.UnlockRules;
import com.respectcraft.unlock.rules.Unlockable;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Server side of the Unlock & Progression Framework (Stage 4.19). The player's state is the attachment
 * {@code respectcraft:unlocks} ({@link UnlockLedger}: grants + progression marks; saved, copied on death); the rules are
 * the pure {@link UnlockRules}. Only the server decides; the client gets a read-only copy.
 *
 * <p>Sources, all idempotent (a repeated grant, quest or boss event changes nothing):
 * <ul>
 *   <li>explicit grants: quest reward {@code unlock}, admin command;</li>
 *   <li>requirements: re-evaluated at login, on quest completion, on boss defeat, after {@code /reload} and right before
 *       a finisher is picked for the player (so a newly learned skill counts without a separate hook);</li>
 *   <li>boss path: {@link BossDefeatEvent} marks {@code boss_defeat/<entity>} for the credited player, plus
 *       {@code boss_execution/<entity>} when the method is {@code FINISHER}.</li>
 * </ul>
 * Grants are permanent; only an admin revokes (pending owner decision). Sync goes out at login, respawn, dimension
 * change, reload and when the player's grants change, never per tick.
 */
public final class UnlockService {
    private UnlockService() {}

    /** Packets sent (diagnostics and the probe's "never per tick" check). */
    private static final AtomicLong SYNCS = new AtomicLong();

    public static UnlockLedger ledger(ServerPlayer player) { return player.getData(ModAttachments.UNLOCKS); }

    public static long syncCount() { return SYNCS.get(); }

    /** Skill Tree and quest log of this player, as the rules see them. */
    public static UnlockFacts facts(ServerPlayer player) {
        return new UnlockFacts() {
            @Override public boolean hasSkill(String id) { return ProfileService.get(player).hasSkill(id); }

            @Override public boolean questDone(String id) {
                ResourceLocation rl = ResourceLocation.tryParse(id);
                return rl != null && QuestService.get(player).state(rl).succeeded();
            }
        };
    }

    private static long now(ServerPlayer player) {
        return player.getServer() == null ? 0L : player.getServer().overworld().getGameTime();
    }

    // ------------------------------------------------------------------ queries

    public static boolean allowed(ServerPlayer player, String category, String target) {
        return UnlockRules.allowed(Unlockables.catalog(), ledger(player), category, target);
    }

    /**
     * The finisher gate of this player: common finishers without an unlockable always pass; locked ones need the grant.
     * Boss- and NPC-exclusive finishers are never gated here (they keep their own rules). Requirements are evaluated
     * first, once, so the gate reflects skills and quests the player already has.
     */
    public static Predicate<FinisherDef> finisherGate(ServerPlayer player) {
        UnlockCatalog catalog = Unlockables.catalog();
        if (catalog.size() == 0) return def -> true; // nothing locked: identical to before this stage
        evaluate(player);
        UnlockLedger ledger = ledger(player);
        return def -> finisherAllowed(catalog, ledger, def);
    }

    /** Pure gate for one finisher (also used by the probe with explicit catalogs). */
    public static boolean finisherAllowed(UnlockCatalog catalog, UnlockLedger ledger, FinisherDef def) {
        if (def.targeting().category() != FinisherTargeting.Category.GENERIC) return true;
        return UnlockRules.allowed(catalog, ledger, Unlockables.CATEGORY_FINISHER, def.id().toString());
    }

    /** The unlockable locking this finisher for this player, or null when it is allowed. */
    public static Unlockable finisherLock(ServerPlayer player, FinisherDef def) {
        if (def == null || def.targeting().category() != FinisherTargeting.Category.GENERIC) return null;
        UnlockCatalog catalog = Unlockables.catalog();
        Unlockable lock = catalog.lockFor(Unlockables.CATEGORY_FINISHER, def.id().toString());
        if (lock == null || ledger(player).has(lock.id())) return null;
        evaluate(player);
        return ledger(player).has(lock.id()) ? null : lock;
    }

    // ------------------------------------------------------------------ changes

    /** Explicit grant (quest reward, admin). False when the unlockable is unknown or was already granted. */
    public static boolean grant(ServerPlayer player, String id, String source) {
        Unlockable def = Unlockables.catalog().get(id);
        if (def == null) {
            RespectCraft.LOGGER.warn("Unlock {} for {} skipped ({}): not a loaded unlockable", id, player.getGameProfile().getName(), source);
            return false;
        }
        if (!ledger(player).grant(id, source, now(player))) return false;
        RespectCraft.LOGGER.info("Unlock {} granted to {} ({})", id, player.getGameProfile().getName(), source);
        announce(player, def);
        List<String> chained = UnlockRules.evaluate(Unlockables.catalog(), ledger(player), facts(player), now(player));
        for (String c : chained) granted(player, c);
        sync(player);
        return true;
    }

    /** Admin revoke. False when it was not granted. Requirement-based unlocks come back while the requirements hold. */
    public static boolean revoke(ServerPlayer player, String id) {
        if (!ledger(player).revoke(id)) return false;
        RespectCraft.LOGGER.info("Unlock {} revoked from {}", id, player.getGameProfile().getName());
        sync(player);
        return true;
    }

    /** Grants every due requirement-based unlock; syncs only when something changed. Returns the new grants. */
    public static List<String> evaluate(ServerPlayer player) {
        UnlockCatalog catalog = Unlockables.catalog();
        if (catalog.size() == 0) return List.of();
        List<String> got = UnlockRules.evaluate(catalog, ledger(player), facts(player), now(player));
        if (!got.isEmpty()) {
            for (String id : got) granted(player, id);
            sync(player);
        }
        return got;
    }

    private static void granted(ServerPlayer player, String id) {
        RespectCraft.LOGGER.info("Unlock {} granted to {} (requirements)", id, player.getGameProfile().getName());
        Unlockable def = Unlockables.catalog().get(id);
        if (def != null) announce(player, def);
    }

    private static void announce(ServerPlayer player, Unlockable def) {
        player.sendSystemMessage(Component.translatable("unlock.respectcraft.granted", label(def)));
    }

    /** Readable name of the unlocked content (finisher name when there is a translation, its path otherwise). */
    public static Component label(Unlockable def) {
        ResourceLocation target = ResourceLocation.tryParse(def.target());
        if (def.category().equals(Unlockables.CATEGORY_FINISHER) && target != null) {
            return Component.translatableWithFallback("finisher." + target.getNamespace() + "." + target.getPath().replace('/', '.'), target.getPath());
        }
        return Component.literal(def.target());
    }

    public static void sync(ServerPlayer player) {
        SYNCS.incrementAndGet();
        UnlockNetworking.send(player, List.copyOf(ledger(player).grants().keySet()));
    }

    // ------------------------------------------------------------------ events

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (evaluate(player).isEmpty()) sync(player);
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    public static void onQuestCompleted(QuestCompletedEvent event) { evaluate(event.player()); }

    /** Boss path: marks for the credited player only (a defeat with no credited player marks nobody). */
    public static void onBossDefeat(BossDefeatEvent event) {
        event.getCredited().ifPresent(player -> {
            String entity = com.respectcraft.finisher.FinisherParticipants.typeId(event.getBoss()).toString();
            boolean changed = ledger(player).mark(UnlockRequirement.bossDefeatMark(entity));
            if (event.getMethod() == BossDefeatEvent.Method.FINISHER) {
                changed |= ledger(player).mark(UnlockRequirement.bossExecutionMark(entity));
            }
            if (changed) RespectCraft.LOGGER.info("Unlock marks for {}: boss {} ({})", player.getGameProfile().getName(), entity, event.getMethod());
            evaluate(player);
        });
    }

    /** After {@code /reload}: requirements may hold now, and the client copy may list ids the catalog changed. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) return; // login: onLogin evaluates and syncs
        event.getRelevantPlayers().forEach(p -> {
            if (evaluate(p).isEmpty()) sync(p);
        });
    }

    /** Finisher ids of the registry that this catalog locks (diagnostics). */
    public static List<String> lockedFinishers(UnlockCatalog catalog) {
        return Finishers.all().stream().map(d -> d.id().toString())
                .filter(id -> catalog.lockFor(Unlockables.CATEGORY_FINISHER, id) != null).toList();
    }
}
