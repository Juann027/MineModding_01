package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Filtro de membros do conjunto equipado (Etapa 4.18.4). Todos os campos presentes precisam valer (E); listas valem se
 * QUALQUER item bater (OU). Seletor vazio = qualquer membro. Nunca nomeia uma reliquia no codigo: ids, classificacoes e
 * tags vem dos dados.
 *
 * @param relics          ids de definicao aceitos
 * @param classifications classificacoes aceitas
 * @param tags            tags aceitas (basta uma)
 * @param role            so primarios ou so secundarios
 * @param minRarity       raridade minima (indice; -1 = qualquer)
 * @param minLevel        nivel minimo de maestria (0 = qualquer)
 * @param minStage        estagio minimo de evolucao (0 = qualquer)
 * @param specialization  caminho de especializacao exigido
 */
public record MemberSelector(List<String> relics, List<String> classifications, List<String> tags, Optional<SlotRole> role,
                             int minRarity, int minLevel, int minStage, Optional<String> specialization) {
    public static final MemberSelector ANY = new MemberSelector(List.of(), List.of(), List.of(), Optional.empty(), -1, 0, 0, Optional.empty());

    public MemberSelector {
        relics = List.copyOf(relics);
        classifications = List.copyOf(classifications);
        tags = List.copyOf(tags);
    }

    public boolean matches(SynergyMember m) {
        if (!relics.isEmpty() && !relics.contains(m.relic())) return false;
        if (!classifications.isEmpty() && !classifications.contains(m.classification())) return false;
        if (!tags.isEmpty()) {
            boolean any = false;
            for (String t : tags) if (m.tags().contains(t)) { any = true; break; }
            if (!any) return false;
        }
        if (role.isPresent() && role.get() != m.role()) return false;
        if (m.rarity() < minRarity || m.level() < minLevel || m.stage() < minStage) return false;
        return specialization.isEmpty() || m.specializations().contains(specialization.get());
    }

    public int count(List<SynergyMember> members) {
        int n = 0;
        for (SynergyMember m : members) if (matches(m)) n++;
        return n;
    }

    public List<SynergyMember> select(List<SynergyMember> members) {
        List<SynergyMember> out = new ArrayList<>();
        for (SynergyMember m : members) if (matches(m)) out.add(m);
        return out;
    }

    /** Erro de configuracao; {@code null} = ok. */
    public String problem() {
        if (minRarity < -1) return "selector: min_rarity must be >= 0";
        if (minLevel < 0 || minStage < 0) return "selector: min_level/min_stage must be >= 0";
        for (String s : relics) if (s.isBlank()) return "selector: blank relic id";
        for (String s : tags) if (s.isBlank()) return "selector: blank tag";
        return null;
    }

    // construtores curtos (testes, simulacao, fixtures em codigo)
    public static MemberSelector relic(String id) { return new MemberSelector(List.of(id), List.of(), List.of(), Optional.empty(), -1, 0, 0, Optional.empty()); }
    public static MemberSelector tag(String tag) { return new MemberSelector(List.of(), List.of(), List.of(tag), Optional.empty(), -1, 0, 0, Optional.empty()); }
    public static MemberSelector classification(String c) { return new MemberSelector(List.of(), List.of(c), List.of(), Optional.empty(), -1, 0, 0, Optional.empty()); }
    public MemberSelector in(SlotRole r) { return new MemberSelector(relics, classifications, tags, Optional.of(r), minRarity, minLevel, minStage, specialization); }
    public MemberSelector atLeast(int rarity, int level, int stage) { return new MemberSelector(relics, classifications, tags, role, rarity, level, stage, specialization); }
}
