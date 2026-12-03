package com.respectcraft.skill;

import com.respectcraft.RespectCraft;
import com.respectcraft.finisher.Finishers;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Catalogo das habilidades (codigo, igual no cliente e no servidor). Para adicionar uma: chame {@link #register}
 * com o pai e a posicao; a tela e a compra se ajustam sozinhas. Validado por {@link #validate()} no autoteste.
 */
public final class Skills {
    private static final Map<ResourceLocation, SkillDef> REGISTRY = new LinkedHashMap<>();

    private static final ResourceLocation ATTACK = ResourceLocation.withDefaultNamespace("generic.attack_damage");
    private static final ResourceLocation ATTACK_SPEED = ResourceLocation.withDefaultNamespace("generic.attack_speed");
    private static final ResourceLocation ARMOR = ResourceLocation.withDefaultNamespace("generic.armor");
    private static final ResourceLocation HEALTH = ResourceLocation.withDefaultNamespace("generic.max_health");
    private static final ResourceLocation SPEED = ResourceLocation.withDefaultNamespace("generic.movement_speed");
    private static final ResourceLocation LUCK = ResourceLocation.withDefaultNamespace("generic.luck");
    private static final ResourceLocation KNOCKBACK_RES = ResourceLocation.withDefaultNamespace("generic.knockback_resistance");

    // ------------------------------------------------------------- Combate
    public static final SkillDef PUNHOS = register("combate/punhos_de_aco", SkillBranch.COMBATE, 1, 0, 0, "estadio",
            List.of(), SkillEffect.add(ATTACK, 1));
    public static final SkillDef PELE_GROSSA = register("combate/pele_grossa", SkillBranch.COMBATE, 1, 1, -1, "shield",
            List.of(PUNHOS), SkillEffect.add(ARMOR, 2));
    public static final SkillDef FOLEGO = register("combate/folego", SkillBranch.COMBATE, 1, 1, 1, "picanha",
            List.of(PUNHOS), SkillEffect.add(HEALTH, 4));
    public static final SkillDef RASTEIRA = register("combate/rasteira", SkillBranch.COMBATE, 2, 2, -1, "jumento",
            List.of(PELE_GROSSA), SkillEffect.finisher(Finishers.RASTEIRA_ID), SkillEffect.add(KNOCKBACK_RES, 0.1));
    public static final SkillDef RACA = register("combate/raca", SkillBranch.COMBATE, 2, 2, 1, "vira_lata",
            List.of(FOLEGO), SkillEffect.multiply(ATTACK_SPEED, 0.1));
    public static final SkillDef MITO = register("combate/mito", SkillBranch.COMBATE, 3, 3, 0, "favela",
            List.of(RASTEIRA, RACA), SkillEffect.add(ATTACK, 2), SkillEffect.add(HEALTH, 4));

    // ------------------------------------------------------- Sobrevivencia
    // Core Rebirth (Etapa 4.14): bexiga_de_aco e intestino_preso sairam com as necessidades fisiologicas; quem as
    // tinha recebe os pontos de volta na leitura da ficha (profile.CoreRebirthMigration). Nao reutilize os ids.
    // Etapa 4.14.1: cantil e rede ficaram SEM efeito (so mexiam na Hidratacao/Energia, removidas) e continuam como
    // degraus da arvore ate o dono aprovar efeitos novos; sertanejo e rolezinho perderam so a parte legada.
    public static final SkillDef CANTIL = register("sobrevivencia/cantil", SkillBranch.SOBREVIVENCIA, 1, 0, 0, "chimarrao",
            List.of());
    public static final SkillDef REDE = register("sobrevivencia/rede", SkillBranch.SOBREVIVENCIA, 1, 1, -1, "sertao",
            List.of(CANTIL));
    public static final SkillDef VACINADO = register("sobrevivencia/vacinado", SkillBranch.SOBREVIVENCIA, 2, 2, -1, "vacina",
            List.of(REDE), SkillEffect.add(HEALTH, 4));
    public static final SkillDef SERTANEJO = register("sobrevivencia/sertanejo", SkillBranch.SOBREVIVENCIA, 3, 3, 0, "mountain",
            List.of(VACINADO), SkillEffect.multiply(SPEED, 0.05));

    // ---------------------------------------------------------- Malandragem
    public static final SkillDef JEITINHO = register("malandragem/jeitinho", SkillBranch.MALANDRAGEM, 1, 0, 0, "mask",
            List.of(), SkillEffect.add(LUCK, 1));
    public static final SkillDef GINGA = register("malandragem/ginga", SkillBranch.MALANDRAGEM, 1, 1, -1, "estadio",
            List.of(JEITINHO), SkillEffect.multiply(SPEED, 0.05));
    // Etapa 4.16.1: labia ficou SEM efeito (so mexia na Emocao, removida) e niobio perdeu so a parte da Emocao;
    // labia continua como degrau da arvore ate o dono aprovar um efeito novo.
    public static final SkillDef LABIA = register("malandragem/labia", SkillBranch.MALANDRAGEM, 1, 1, 1, "cafezinho",
            List.of(JEITINHO));
    public static final SkillDef ROLEZINHO = register("malandragem/rolezinho", SkillBranch.MALANDRAGEM, 2, 2, -1, "favela",
            List.of(GINGA), SkillEffect.multiply(SPEED, 0.05));
    public static final SkillDef TIGRINHO = register("malandragem/tigrinho", SkillBranch.MALANDRAGEM, 2, 2, 1, "dice",
            List.of(LABIA), SkillEffect.add(LUCK, 2));
    public static final SkillDef NIOBIO = register("malandragem/niobio", SkillBranch.MALANDRAGEM, 3, 3, 0, "niobio",
            List.of(ROLEZINHO, TIGRINHO), SkillEffect.add(LUCK, 1), SkillEffect.add(HEALTH, 2));

    private Skills() {}

    public static synchronized SkillDef register(SkillDef def) {
        if (REGISTRY.putIfAbsent(def.id(), def) != null) throw new IllegalStateException("Habilidade duplicada: " + def.id());
        return def;
    }

    private static SkillDef register(String path, SkillBranch branch, int cost, int x, int y, String icon,
                                     List<SkillDef> parents, SkillEffect... effects) {
        List<ResourceLocation> parentIds = new ArrayList<>();
        for (SkillDef parent : parents) parentIds.add(parent.id());
        return register(new SkillDef(RespectCraft.id(path), branch, parentIds, cost, x, y,
                SkillDef.iconTexture(icon), List.of(effects)));
    }

    public static SkillDef get(ResourceLocation id) { return REGISTRY.get(id); }

    public static SkillDef get(String id) {
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        return parsed == null ? null : REGISTRY.get(parsed);
    }

    public static Collection<SkillDef> all() { return Collections.unmodifiableCollection(REGISTRY.values()); }

    public static List<SkillDef> conventional() {
        return REGISTRY.values().stream().filter(def -> !def.isElemental()).toList();
    }

    public static List<SkillDef> of(SkillBranch branch) {
        return REGISTRY.values().stream().filter(def -> def.branch() == branch).toList();
    }

    /** Nos da arvore de um Element (id normalizado); lista vazia se o Element ainda nao tem arvore. */
    public static List<SkillDef> ofElement(String elementId) {
        String key = com.respectcraft.profile.Element.normalizeId(elementId);
        if (key == null) return List.of();
        return REGISTRY.values().stream().filter(def -> key.equals(def.elementId())).toList();
    }

    /** Motivo pelo qual a compra nao pode acontecer, ou null se pode (compatibilidade com testes legados). */
    public static String purchaseBlocker(SkillDef def, Set<String> owned, int points, boolean born) {
        if (!born) return "nascimento";
        if (owned.contains(def.id().toString())) return "comprada";
        for (ResourceLocation parent : def.parents()) {
            if (!owned.contains(parent.toString())) return "requisito";
        }
        if (points < def.cost()) return "pontos";
        return null;
    }

    /**
     * Motivo pelo qual a compra nao pode acontecer, ou null se pode (Etapa 4.16). Confere nascimento, Element
     * equipado (para arvores elementais), pais, pre-requisitos customizados e pontos. Puro: servidor e tela.
     */
    public static String purchaseBlocker(SkillDef def, com.respectcraft.profile.CharacterProfile profile, int playerLevel) {
        if (!profile.born()) return "nascimento";
        if (profile.hasSkill(def.id().toString())) return "comprada";
        if (def.isElemental() && !profile.hasElement(def.elementId())) return "element";
        for (ResourceLocation parent : def.parents()) {
            if (!profile.hasSkill(parent.toString())) return "requisito";
        }
        var ctx = new SkillPrerequisite.Context(profile, playerLevel);
        for (SkillPrerequisite pre : def.prerequisites()) {
            if (!pre.test(ctx)) return pre.blockerKey();
        }
        if (profile.skillPoints() < def.cost()) return "pontos";
        return null;
    }

    /**
     * Ids de habilidades substituidas por evolucoes ja compradas (Etapa 4.16). Puro: garante que uma passiva
     * evoluida nunca aplique junto com a versao anterior.
     */
    public static Set<String> supersededIds(Collection<String> ownedIds) {
        Set<String> superseded = new java.util.LinkedHashSet<>();
        for (String id : ownedIds) {
            SkillDef def = get(id);
            if (def == null) continue;
            for (ResourceLocation rep : def.replaces()) superseded.add(rep.toString());
        }
        return superseded;
    }

    /** Habilidades efetivamente ativas da ficha (todas as compradas, excluindo as substituidas por evolucoes). */
    public static List<SkillDef> effectiveSkills(com.respectcraft.profile.CharacterProfile profile) {
        List<String> owned = profile.allSkills();
        Set<String> superseded = supersededIds(owned);
        List<SkillDef> active = new ArrayList<>();
        for (String id : owned) {
            if (superseded.contains(id)) continue;
            SkillDef def = get(id);
            if (def != null) active.add(def);
        }
        return active;
    }

    /** Qual evolucao comprada substituiu {@code def}, ou null se {@code def} ainda esta ativa. */
    public static SkillDef replacedBy(SkillDef def, com.respectcraft.profile.CharacterProfile profile) {
        if (def == null || !profile.hasSkill(def.id().toString())) return null;
        for (String id : profile.allSkills()) {
            SkillDef candidate = get(id);
            if (candidate != null && candidate.replaces().contains(def.id())) return candidate;
        }
        return null;
    }

    /** Problemas do catalogo (pai inexistente, de outra arvore, posicao repetida, substitui invalido, aba sem raiz). Vazio = ok. */
    public static List<String> validate() {
        List<String> problems = new ArrayList<>();
        Set<String> positions = new java.util.HashSet<>();
        Set<String> elementalTrees = new java.util.LinkedHashSet<>();
        for (SkillDef def : REGISTRY.values()) {
            if (def.isElemental()) elementalTrees.add(def.elementId());
            for (ResourceLocation parent : def.parents()) {
                SkillDef p = REGISTRY.get(parent);
                if (p == null) problems.add(def.id() + ": pai inexistente " + parent);
                else if (!p.treeKey().equals(def.treeKey())) problems.add(def.id() + ": pai de outra arvore " + parent);
                else if (p.x() >= def.x()) problems.add(def.id() + ": pai deve ficar a esquerda");
            }
            for (ResourceLocation rep : def.replaces()) {
                SkillDef target = REGISTRY.get(rep);
                if (target == null) problems.add(def.id() + ": substitui inexistente " + rep);
                else if (!target.treeKey().equals(def.treeKey())) problems.add(def.id() + ": substitui de outra arvore " + rep);
                else if (rep.equals(def.id())) problems.add(def.id() + ": substitui a si mesma");
            }
            if (!positions.add(def.treeKey() + "@" + def.x() + "," + def.y())) problems.add(def.id() + ": posicao repetida");
        }
        for (SkillBranch branch : SkillBranch.values()) {
            if (of(branch).stream().noneMatch(SkillDef::root)) problems.add(branch.id() + ": aba sem raiz");
        }
        for (String elementId : elementalTrees) {
            if (ofElement(elementId).stream().noneMatch(SkillDef::root)) problems.add(elementId + ": arvore elemental sem raiz");
        }
        return problems;
    }

    public static void bootstrap() {}
}
