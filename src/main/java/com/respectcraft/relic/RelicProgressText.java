package com.respectcraft.relic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Textos de progresso de reliquia (Etapa 4.18.1), lado comum (sem {@code net.minecraft.client}): nomes de patente, de
 * caminho de especializacao, de fonte de XP e a descricao dos requisitos de desbloqueio. Um so lugar para o servidor
 * (mensagens, comandos) e o menu K, para a recusa da tecla e o cartao trancado dizerem a mesma coisa.
 */
public final class RelicProgressText {
    private RelicProgressText() {}

    public static Component rank(RelicProgressionDef.Rank rank) {
        return Component.translatableWithFallback(rank.translationKey(), rank.name().isBlank() ? rank.id() : rank.name());
    }

    public static Component rank(RelicDefinition def, String id) {
        return def.progression().flatMap(p -> p.rankById(id)).map(RelicProgressText::rank).orElse(Component.literal(id));
    }

    public static String specKey(RelicDefinition def, String id) { return def.translationKey() + ".spec." + id; }

    public static Component spec(RelicDefinition def, String id) {
        String fallback = def.progression().flatMap(RelicProgressionDef::specializations).flatMap(s -> s.path(id))
                .map(p -> p.name().isBlank() ? p.id() : p.name()).orElse(id);
        return Component.translatableWithFallback(specKey(def, id), fallback);
    }

    public static Component source(String id) { return Component.translatableWithFallback(RelicXpSources.translationKey(id), id); }

    public static Component ability(RelicDefinition def, String id) { return Component.translatable(def.abilityKey(id)); }

    /** Todos os requisitos declarados de uma habilidade, numa linha ("Level 3 · Rank Attuned · Path Bulwark"). */
    public static Component requirements(RelicDefinition def, RelicAbilityDef ability) {
        List<Component> parts = new ArrayList<>();
        int level = RelicUnlocks.minLevel(ability);
        if (level > 1) parts.add(Component.translatable("gui.respectcraft.holo.relics.req.level", level));
        describe(def, ability.requires(), parts, 0);
        if (parts.isEmpty()) return Component.translatable("gui.respectcraft.holo.relics.req.none");
        return join(parts);
    }

    private static void describe(RelicDefinition def, RelicUnlock u, List<Component> parts, int depth) {
        u.rank().ifPresent(r -> parts.add(Component.translatable("gui.respectcraft.holo.relics.req.rank", rank(def, r))));
        if (!u.specialization().isEmpty()) parts.add(Component.translatable("gui.respectcraft.holo.relics.req.spec", names(def, u.specialization())));
        if (!u.notSpecialization().isEmpty()) {
            parts.add(Component.translatable("gui.respectcraft.holo.relics.req.not_spec", names(def, u.notSpecialization())));
        }
        for (String a : u.abilities()) parts.add(Component.translatable("gui.respectcraft.holo.relics.req.ability", ability(def, a)));
        if (!u.conditions().isEmpty()) parts.add(Component.translatable("gui.respectcraft.holo.relics.req.conditions"));
        if (!u.anyOf().isEmpty() && depth < RelicUnlock.MAX_DEPTH) {
            List<Component> alts = new ArrayList<>();
            for (RelicUnlock alt : u.anyOf()) {
                List<Component> sub = new ArrayList<>();
                if (alt.level() > 1) sub.add(Component.translatable("gui.respectcraft.holo.relics.req.level", alt.level()));
                describe(def, alt, sub, depth + 1);
                if (!sub.isEmpty()) alts.add(join(sub));
            }
            if (!alts.isEmpty()) {
                MutableComponent any = Component.empty();
                for (int i = 0; i < alts.size(); i++) {
                    if (i > 0) any.append(Component.translatable("gui.respectcraft.holo.relics.req.or"));
                    any.append(alts.get(i));
                }
                parts.add(Component.translatable("gui.respectcraft.holo.relics.req.any_of", any));
            }
        }
    }

    private static Component names(RelicDefinition def, List<String> ids) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) out.append(Component.translatable("gui.respectcraft.holo.relics.req.or"));
            out.append(spec(def, ids.get(i)));
        }
        return out;
    }

    private static Component join(List<Component> parts) {
        MutableComponent out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out.append(Component.literal(" · "));
            out.append(parts.get(i));
        }
        return out;
    }

    /** Recusa da tecla: "<habilidade> is locked: <requisitos>". */
    public static Component lockReason(RelicDefinition def, RelicAbilityDef ability, RelicUnlock.Status status) {
        return Component.translatable("msg.respectcraft.relic.locked_detail", ability(def, ability.id()),
                Component.translatable(status.translationKey()), requirements(def, ability));
    }
}
