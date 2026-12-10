package com.respectcraft.rifter;

import com.respectcraft.RespectCraft;
import com.respectcraft.network.RifterNetworking;
import com.respectcraft.rifter.block.DimensionRifterBlockEntity;
import com.respectcraft.rifter.destination.DestinationCodes;
import com.respectcraft.rifter.destination.DestinationRegistry;
import com.respectcraft.rifter.destination.ProceduralSignatures;
import com.respectcraft.rifter.destination.RifterDestination;
import com.respectcraft.rifter.journal.RifterJournal;
import com.respectcraft.rifter.menu.DimensionRifterMenu;
import com.respectcraft.rifter.requirement.ItemTransaction;
import com.respectcraft.rifter.requirement.RifterRequirement;
import com.respectcraft.rifter.resonance.ArchetypeDefinition;
import com.respectcraft.rifter.resonance.GenerationProfile;
import com.respectcraft.rifter.resonance.MaterialDefinition;
import com.respectcraft.rifter.resonance.ResonanceCatalog;
import com.respectcraft.rifter.resonance.ResonanceProperty;
import com.respectcraft.rifter.resonance.ResonanceResolver;
import com.respectcraft.rifter.resonance.RifterResonance;
import com.respectcraft.rifter.worldgen.RiftProfileStore;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Material Resonance discovery (Dimension Rifter Phase 2), part of {@link RifterService} (same package, same single owner
 * of Rifter gameplay). Server-authoritative:
 *
 * <ul>
 * <li><b>Preview</b>: validates the selection against the player's inventory and the material data and answers with archetype
 * odds and modifiers. Pure read: no session, no journal, no items, no world.</li>
 * <li><b>Discover</b>: claims the workstation for a scan; when it ends, everything is checked again, the profile is resolved
 * and saved in the world registry, and only then the inserted items are taken (same tick, {@link ItemTransaction}); if the
 * items cannot be taken the new profile entry is removed again. Cancel/logout/death before that end changes nothing.</li>
 * </ul>
 *
 * <p>Seeds: an explicit PRC seed code is used as given (portable recipe: seed + materials). Without one, the seed is
 * derived from (world seed, player, number of successful discoveries): cancelling or repeating the same request gives the
 * same result, so previews and cancellations can never reroll. Changing the selection changes the weights, not the stream.
 */
final class ResonanceFlow {
    private ResonanceFlow() {}

    /** Validated selection: material amounts, the exact item costs, and the explicit seed (or none). */
    record Selection(List<GenerationProfile.MaterialAmount> materials, List<RifterRequirement.Cost> costs, Optional<Long> seed,
                     @Nullable Component error) {
        static Selection fail(Component c) { return new Selection(List.of(), List.of(), Optional.empty(), c); }
    }

    static Selection select(ServerPlayer player, List<RifterNetworking.Pick> picks, String seedRaw) {
        if (picks.size() > RifterNetworking.MAX_SELECTION) return Selection.fail(Component.translatable("rifter.resonance.error.too_many_kinds", RifterNetworking.MAX_SELECTION));
        Optional<Long> seed = Optional.empty();
        if (seedRaw != null && !seedRaw.isBlank()) {
            DestinationCodes.Normalized n = DestinationCodes.normalize(seedRaw);
            long s = n.ok() ? DestinationCodes.proceduralSeed(n.code()) : -1;
            if (s < 0) return Selection.fail(Component.translatable("rifter.resonance.error.bad_seed"));
            seed = Optional.of(s);
        }
        List<GenerationProfile.MaterialAmount> amounts = new ArrayList<>();
        List<RifterRequirement.Cost> costs = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        for (RifterNetworking.Pick p : picks) {
            ResourceLocation rl = ResourceLocation.tryParse(p.item());
            Item item = rl == null ? null : BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
            if (item == null || item == Items.AIR || p.count() <= 0 || p.count() > 4096) {
                return Selection.fail(Component.translatable("rifter.resonance.error.bad_pick", p.item()));
            }
            if (!seen.add(item)) return Selection.fail(Component.translatable("rifter.resonance.error.duplicate", item.getDescription()));
            MaterialDefinition def = RifterResonance.match(new ItemStack(item));
            if (def == null) return Selection.fail(Component.translatable("rifter.resonance.error.not_resonant", item.getDescription()));
            amounts.add(new GenerationProfile.MaterialAmount(def.id(), p.count()));
            costs.add(new RifterRequirement.Cost(s -> s.is(item), p.count(), RifterRequirement.Consume.ON_TRAVEL, item.getDescription()));
        }
        // Every stack is claimed once across all picks (two picks never count the same items).
        ItemTransaction.Plan plan = ItemTransaction.plan(player.getInventory(), costs);
        if (!plan.complete()) {
            return Selection.fail(Component.translatable("rifter.resonance.error.missing", costs.get(Math.max(0, plan.missingCost())).label()));
        }
        return new Selection(List.copyOf(amounts), List.copyOf(costs), seed, null);
    }

    static Component error(ResonanceResolver.Analysis a) {
        String[] parts = a.errorDetail().split(" ");
        Object[] args = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) args[i] = materialName(parts[i]);
        return Component.translatable("rifter.resonance.error." + a.error().name().toLowerCase(Locale.ROOT), args);
    }

    static Component materialName(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return Component.literal(id);
        return Component.translatableWithFallback("rifter.material." + rl.getNamespace() + "." + rl.getPath().replace('/', '.'),
                rl.getPath().replace('_', ' '));
    }

    static Component propertyName(String id) { return Component.translatable("rifter.property." + id); }

    static Component use(ResonanceProperty.Use use) { return Component.translatable("rifter.property.use." + use.name().toLowerCase(Locale.ROOT)); }

    static Component signed(double v) { return Component.literal(String.format(Locale.ROOT, "%+.2f", v)); }

    static Component value(double v) { return Component.literal(String.format(Locale.ROOT, "%.2f", v)); }

    static Component archetypeName(ResonanceCatalog c, String id) {
        ArchetypeDefinition a = c.archetypes().get(id);
        return a == null ? Component.literal(id) : Component.translatable(a.name());
    }

    // ---- preview -------------------------------------------------------------------------------------------------------

    static void preview(ServerPlayer player, DimensionRifterBlockEntity be, RifterNetworking.ResonanceRequest req) {
        ResonanceCatalog catalog = RifterResonance.catalog();
        Selection sel = select(player, req.picks(), req.seed());
        Component seedLine = sel.seed().map(s -> Component.translatable("rifter.resonance.seed_given", DestinationCodes.display(DestinationCodes.proceduralCode(s))))
                .orElse(Component.translatable("rifter.resonance.seed_random"));
        if (sel.error() != null) {
            RifterNetworking.send(player, new RifterNetworking.ResonancePreview(be.getBlockPos(), false, sel.error(), List.of(), List.of(), seedLine, Component.empty()));
            return;
        }
        if (sel.materials().isEmpty()) {
            Component msg = Component.translatable(sel.seed().isPresent() ? "rifter.resonance.signature_only" : "rifter.resonance.empty");
            RifterNetworking.send(player, new RifterNetworking.ResonancePreview(be.getBlockPos(), sel.seed().isPresent(), msg, List.of(),
                    List.of(), seedLine, Component.empty()));
            return;
        }
        ResonanceResolver.Analysis a = ResonanceResolver.analyze(catalog, sel.materials());
        if (!a.ok()) {
            RifterNetworking.send(player, new RifterNetworking.ResonancePreview(be.getBlockPos(), false, error(a), List.of(), List.of(), seedLine, Component.empty()));
            return;
        }
        List<RifterNetworking.Odd> odds = new ArrayList<>();
        a.odds().entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(14).forEach(e -> {
            ArchetypeDefinition def = catalog.archetypes().get(e.getKey());
            odds.add(new RifterNetworking.Odd(archetypeName(catalog, e.getKey()), def == null ? "destinations/unknown" : def.art(),
                    (int) Math.round(e.getValue() * 1000), def != null && def.nativeGeneration()));
        });
        List<Component> mods = modifierLines(a.modifiers(), 16);
        if (a.guaranteed().isPresent()) mods.add(0, Component.translatable("rifter.resonance.guaranteed", archetypeName(catalog, a.guaranteed().get())));
        else mods.add(0, Component.translatable("rifter.resonance.focus", (int) Math.round(a.focus() * 100)));
        for (String d : a.discovers()) mods.add(Component.translatable("rifter.resonance.attunes"));
        mods.add(Component.translatable("rifter.profile.legend"));
        Component cost = RifterService.consumes(player) && RifterConfig.consumeResonance()
                ? Component.translatable("rifter.resonance.cost_consumed") : Component.translatable("rifter.resonance.cost_free");
        RifterNetworking.send(player, new RifterNetworking.ResonancePreview(be.getBlockPos(), true, Component.empty(), List.copyOf(odds),
                List.copyOf(mods), seedLine, cost));
    }

    /** "+0.35 Floating terrain (generation)", sorted by magnitude. */
    static List<Component> modifierLines(Map<String, Double> modifiers, int limit) {
        List<Map.Entry<String, Double>> list = new ArrayList<>(modifiers.entrySet());
        list.removeIf(e -> Math.abs(e.getValue()) < 0.005);
        list.sort((x, y) -> Double.compare(Math.abs(y.getValue()), Math.abs(x.getValue())));
        List<Component> out = new ArrayList<>();
        for (Map.Entry<String, Double> e : list) {
            if (out.size() >= limit) break;
            ResonanceProperty p = ResonanceProperty.get(e.getKey());
            out.add(Component.translatable("rifter.resonance.modifier", signed(e.getValue()), propertyName(e.getKey()),
                    p == null ? Component.empty() : use(p.use())));
        }
        return out;
    }

    // ---- discover ------------------------------------------------------------------------------------------------------

    static void discover(ServerPlayer player, DimensionRifterBlockEntity be, RifterNetworking.ResonanceRequest req) {
        RiftSession s = RifterService.session(player);
        Component error = RifterService.gate(player, be, s);
        Selection sel = error == null ? select(player, req.picks(), req.seed()) : Selection.fail(error);
        if (sel.error() == null && sel.materials().isEmpty() && sel.seed().isEmpty()) error = Component.translatable("rifter.resonance.empty");
        if (sel.error() == null && error == null && !sel.materials().isEmpty()) {
            ResonanceResolver.Analysis a = ResonanceResolver.analyze(RifterResonance.catalog(), sel.materials());
            if (!a.ok()) error = error(a);
        }
        if (error == null && sel.error() != null) error = sel.error();
        if (error == null && !RifterService.journal(player).canAdd(RespectCraft.id("rift/probe"), true)) error = Component.translatable("rifter.error.journal_full");
        if (error == null && RiftProfileStore.get(player.getServer()).size() >= RiftProfileStore.MAX_PROFILES) error = Component.translatable("rifter.resonance.error.store_full");
        if (error != null) {
            if (be.free()) RifterService.denyAnimation(be);
            RifterService.result(player, RifterNetworking.RESULT_RESONANCE, false, error, "");
            return;
        }
        RifterService.begin(player, be, s, RiftSession.Kind.RESONANCE);
        s.picks = List.copyOf(req.picks());
        s.resonanceSeed = sel.seed().orElse(null);
        RifterService.sendSnapshot(player, be);
    }

    /** Seed of a random-seed discovery: (world, player, successful discoveries). Never changes on preview or cancel. */
    static long randomSeed(ServerPlayer player, RifterJournal j) {
        return RifterRules.scanSeed(player.serverLevel().getSeed() ^ 0x5E50AA7CEL, player.getUUID().getMostSignificantBits(),
                player.getUUID().getLeastSignificantBits(), j.resonances()) & DestinationCodes.SEED_MASK;
    }

    static void finish(ServerPlayer player, RiftSession s) {
        String seedRaw = s.resonanceSeed == null ? "" : DestinationCodes.proceduralCode(s.resonanceSeed);
        Selection sel = select(player, s.picks, seedRaw);
        if (sel.error() != null) {
            RifterService.end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_RESONANCE, false, sel.error(), "");
            return;
        }
        ResonanceCatalog catalog = RifterResonance.catalog();
        RifterJournal j = RifterService.journal(player);
        RiftProfileStore store = RiftProfileStore.get(player.getServer());
        long seed = sel.seed().orElseGet(() -> randomSeed(player, j));
        String code;
        GenerationProfile profile;
        if (sel.materials().isEmpty()) {
            code = DestinationCodes.proceduralCode(seed);
            profile = ProceduralSignatures.signatureProfile(seed, catalog);
        } else {
            ResonanceResolver.Analysis a = ResonanceResolver.analyze(catalog, sel.materials());
            if (!a.ok()) {
                RifterService.end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_RESONANCE, false, error(a), "");
                return;
            }
            profile = ResonanceResolver.resolve(catalog, a, seed, sel.seed().isPresent() ? GenerationProfile.ORIGIN_SEED : GenerationProfile.ORIGIN_RANDOM,
                    Optional.empty());
            code = null;
            // Reference code = hash of the profile; an existing different profile under the same code gets a salted code.
            for (int salt = 0; salt < 16 && code == null; salt++) {
                String c = ProceduralSignatures.referenceCode(profile, salt);
                RiftProfileStore.Stored existing = store.get(ProceduralSignatures.idFor(c).toString());
                if (existing == null || existing.profile().canonical().equals(profile.canonical())) code = c;
            }
            if (code == null) {
                RifterService.end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_RESONANCE, false,
                        Component.translatable("rifter.resonance.error.collision"), "");
                return;
            }
        }
        ResourceLocation id = ProceduralSignatures.idFor(code);
        if (!j.canAdd(id, true)) {
            RifterService.end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_RESONANCE, false, Component.translatable("rifter.error.journal_full"), "");
            return;
        }
        boolean existed = store.get(id.toString()) != null;
        if (store.putIfAbsent(id.toString(), profile, System.currentTimeMillis()).isEmpty()) {
            RifterService.end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_RESONANCE, false, Component.translatable("rifter.resonance.error.store_full"), "");
            return;
        }
        // Persistent result committed: now (same tick) take the inserted items. A failure undoes the new entry.
        if (RifterService.consumes(player) && RifterConfig.consumeResonance() && !sel.costs().isEmpty()) {
            ItemTransaction.Plan plan = ItemTransaction.plan(player.getInventory(), sel.costs());
            if (!plan.complete() || !ItemTransaction.commit(player.getInventory(), sel.costs(), plan)) {
                if (!existed) store.removeUnallocated(id.toString());
                RifterService.end(player, s, RifterPhase.ACCESS_DENIED, RifterNetworking.RESULT_RESONANCE, false,
                        Component.translatable("rifter.error.requirements_changed"), "");
                return;
            }
        }
        long now = System.currentTimeMillis();
        RifterJournal next = j.discover(id, now).resonated();
        ResonanceResolver.Analysis a = sel.materials().isEmpty() ? null : ResonanceResolver.analyze(catalog, sel.materials());
        List<Component> attuned = new ArrayList<>();
        if (a != null && a.ok()) {
            for (String dest : a.discovers()) {
                ResourceLocation did = ResourceLocation.tryParse(dest);
                Optional<RifterDestination> d = did == null ? Optional.empty() : RifterService.resolveId(player, did);
                if (d.isPresent() && !next.entry(d.get().id()).discovered() && next.canAdd(d.get().id(), false)) {
                    next = next.discover(d.get().id(), now);
                    attuned.add(RifterService.displayName(d.get()));
                }
            }
        }
        RifterService.setJournal(player, next);
        RifterDestination dest = DestinationRegistry.byId(id).orElse(null);
        Component name = dest == null ? Component.literal(code) : RifterService.displayName(dest);
        MutableComponent msg = Component.translatable(existed ? "rifter.resonance.result_known" : "rifter.resonance.result",
                name, archetypeName(catalog, profile.archetype()), DestinationCodes.display(code));
        for (Component c : attuned) msg = msg.append(" ").append(Component.translatable("rifter.resonance.attuned", c));
        RifterService.end(player, s, RifterPhase.ACCESS_GRANTED, RifterNetworking.RESULT_RESONANCE, true, msg, id.toString());
    }

    // ---- catalog sync ------------------------------------------------------------------------------------------------

    static void sendCatalog(ServerPlayer player) {
        ResonanceCatalog c = RifterResonance.catalog();
        List<RifterNetworking.MaterialView> out = new ArrayList<>();
        for (MaterialDefinition m : c.materials().values()) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("rifter.resonance.category", Component.translatableWithFallback("rifter.material.category." + m.category(), m.category())));
            lines.add(Component.translatable("rifter.resonance.quantity", m.quantity().min(), m.quantity().max(),
                    Component.translatable("rifter.resonance.curve." + m.quantity().curve().name().toLowerCase(Locale.ROOT)), (int) m.quantity().reference()));
            lines.addAll(modifierLines(m.influences(), 8));
            m.archetypes().entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(3)
                    .forEach(e -> lines.add(Component.translatable("rifter.resonance.favours", archetypeName(c, e.getKey()))));
            for (String other : m.requires()) lines.add(Component.translatable("rifter.resonance.requires", materialName(other)));
            for (String other : m.incompatible()) lines.add(Component.translatable("rifter.resonance.incompatible", materialName(other)));
            m.guarantee().ifPresent(g -> lines.add(Component.translatable("rifter.resonance.guarantee", g.minCount(), archetypeName(c, g.value()))));
            if (!m.restrict().isEmpty()) lines.add(Component.translatable("rifter.resonance.restricted"));
            if (m.discovers().isPresent()) lines.add(Component.translatable("rifter.resonance.attunes"));
            lines.add(Component.translatable("rifter.profile.legend"));
            out.add(new RifterNetworking.MaterialView(m.id(), m.category(), m.items(), m.tags(), m.quantity().min(), m.quantity().max(), List.copyOf(lines)));
        }
        RifterNetworking.send(player, new RifterNetworking.ResonanceCatalogSync(List.copyOf(out)));
    }

    // ---- journal details ---------------------------------------------------------------------------------------------

    /** Profile lines for the journal (values and the honest use of each group). */
    static List<Component> details(RifterDestination d, RifterDestination.ProfileTarget t) {
        GenerationProfile p = t.profile();
        ResonanceCatalog c = RifterResonance.catalog();
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("rifter.profile.seed", DestinationCodes.display(DestinationCodes.proceduralCode(p.seed())), p.version(),
                Component.translatable("rifter.profile.origin." + p.origin())));
        out.add(Component.translatable("rifter.profile.archetype", archetypeName(c, p.archetype()),
                Component.translatable(p.provider().isEmpty() ? "rifter.profile.profile_only" : "rifter.profile.native")));
        if (!p.materials().isEmpty()) {
            MutableComponent m = Component.empty();
            for (int i = 0; i < p.materials().size(); i++) {
                if (i > 0) m.append(", ");
                m.append(Component.translatable("rifter.profile.material", p.materials().get(i).count(), materialName(p.materials().get(i).material())));
            }
            out.add(Component.translatable("rifter.profile.materials", m));
        }
        out.add(group("terrain", p, ResonanceProperty.ELEVATION, ResonanceProperty.WATER, ResonanceProperty.MOUNTAINS, ResonanceProperty.FLOATING,
                ResonanceProperty.ISLANDS, ResonanceProperty.CAVES));
        MutableComponent biomes = Component.empty();
        for (int i = 0; i < p.biomes().size(); i++) {
            if (i > 0) biomes.append(", ");
            ResourceLocation b = ResourceLocation.tryParse(p.biomes().get(i).biome());
            biomes.append(b == null ? Component.literal(p.biomes().get(i).biome())
                    : Component.translatableWithFallback("biome." + b.getNamespace() + "." + b.getPath(), b.getPath()));
        }
        out.add(Component.translatable("rifter.profile.biomes", p.biomes().size(), biomes));
        out.add(group("resources", p, ResonanceProperty.ORES, ResonanceProperty.RARE));
        out.add(group("creatures", p, ResonanceProperty.DENSITY, ResonanceProperty.HOSTILITY, ResonanceProperty.CREATURE_DIVERSITY));
        out.add(group("structures", p, ResonanceProperty.STRUCTURE_FREQUENCY, ResonanceProperty.RUINS, ResonanceProperty.DUNGEONS));
        out.add(group("environment", p, ResonanceProperty.TEMPERATURE, ResonanceProperty.HUMIDITY, ResonanceProperty.STABILITY,
                ResonanceProperty.DANGER, ResonanceProperty.GRAVITY));
        out.add(t.region() >= 0 ? Component.translatable("rifter.profile.region", t.region())
                : Component.translatable(t.stored() ? "rifter.profile.region_none" : "rifter.profile.provisional"));
        out.add(Component.translatable("rifter.profile.fingerprint", p.fingerprint().isEmpty() ? "-" : p.fingerprint()));
        out.add(Component.translatable("rifter.profile.legend"));
        return out;
    }

    /** "Terrain: elevation 0.42 (generation), water 0.10 (generation), ..." */
    static Component group(String key, GenerationProfile p, String... ids) {
        MutableComponent values = Component.empty();
        for (int i = 0; i < ids.length; i++) {
            if (i > 0) values.append(", ");
            ResonanceProperty prop = ResonanceProperty.get(ids[i]);
            values.append(Component.translatable("rifter.profile.value", propertyName(ids[i]), value(p.get(ids[i])),
                    prop == null ? Component.empty() : use(prop.use())));
        }
        return Component.translatable("rifter.profile.group." + key, values);
    }

    /** Freezes a live-resolved profile destination into the world registry (journal migration, scan, code). */
    static boolean freeze(ServerPlayer player, RifterDestination d) {
        if (!(d.target() instanceof RifterDestination.ProfileTarget t) || t.stored()) return true;
        return RiftProfileStore.get(player.getServer()).putIfAbsent(d.id().toString(), t.profile(), System.currentTimeMillis()).isPresent();
    }

    static boolean open(ServerPlayer player) {
        return player.containerMenu instanceof DimensionRifterMenu;
    }
}
