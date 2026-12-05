package com.respectcraft.skill;

import com.respectcraft.RespectCraft;
import com.respectcraft.profile.Element;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Um no de arvore de habilidades — convencional ({@link SkillBranch}) ou elemental ({@link Element}, Etapa 4.16).
 * So dados (sem classe por habilidade); addons constroem por {@link #elemental} ou pelo construtor.
 *
 * @param id            id estavel com namespace, salvo na ficha do jogador
 * @param branch        ramo convencional (null para habilidades elementais)
 * @param elementId     id normalizado do Element dono da arvore ({@code ""} para habilidades convencionais)
 * @param kind          categoria funcional ({@link SkillKind}: passiva, ativa ou finalizacao)
 * @param parents       todas precisam estar compradas (vazio = raiz da arvore)
 * @param replaces      ids de habilidades anteriores cujos efeitos esta evolucao substitui
 * @param prerequisites pre-requisitos extras (nivel, atributo ou condicao de addon)
 * @param cost          pontos de habilidade
 * @param x             coluna na tela (unidades de grade)
 * @param y             linha na tela (unidades de grade; 0 = centro)
 * @param icon          textura 128x128 em {@code textures/item/skilltree/} (ou qualquer textura valida)
 * @param effects       o que a habilidade faz
 */
public record SkillDef(ResourceLocation id, SkillBranch branch, String elementId, SkillKind kind,
                       List<ResourceLocation> parents, List<ResourceLocation> replaces,
                       List<SkillPrerequisite> prerequisites, int cost,
                       int x, int y, ResourceLocation icon, List<SkillEffect> effects) {
    public SkillDef {
        Objects.requireNonNull(id, "id");
        elementId = elementId == null ? "" : elementId;
        if (!elementId.isEmpty()) {
            String norm = Element.normalizeId(elementId);
            if (norm == null) throw new IllegalArgumentException("Element id invalido na habilidade " + id + ": " + elementId);
            elementId = norm;
        }
        if (branch == null && elementId.isEmpty()) {
            throw new IllegalArgumentException("Habilidade precisa de SkillBranch ou elementId: " + id);
        }
        if (branch != null && !elementId.isEmpty()) {
            throw new IllegalArgumentException("Habilidade nao pode ter SkillBranch e elementId juntos: " + id);
        }
        kind = kind == null ? inferKind(effects) : kind;
        parents = List.copyOf(parents);
        replaces = List.copyOf(replaces);
        prerequisites = List.copyOf(prerequisites);
        effects = List.copyOf(effects);
        if (cost <= 0) throw new IllegalArgumentException("Custo deve ser positivo: " + id);
    }

    /** Construtor convencional (compatibilidade com habilidades de {@link SkillBranch}). */
    public SkillDef(ResourceLocation id, SkillBranch branch, List<ResourceLocation> parents, int cost,
                    int x, int y, ResourceLocation icon, List<SkillEffect> effects) {
        this(id, branch, "", inferKind(effects), parents, List.of(), List.of(), cost, x, y, icon, effects);
    }

    private static SkillKind inferKind(List<SkillEffect> effects) {
        if (effects != null) {
            for (SkillEffect e : effects) {
                if (e.kind() == SkillEffect.Kind.ACTIVE_SKILL) return SkillKind.ACTIVE;
                if (e.kind() == SkillEffect.Kind.FINISHER) return SkillKind.FINISHER;
            }
        }
        return SkillKind.PASSIVE;
    }

    public boolean root() { return parents.isEmpty(); }

    public boolean isElemental() { return !elementId.isEmpty(); }

    /** Chave da arvore a que este no pertence (para validar posicoes/pais). */
    public String treeKey() { return isElemental() ? "element:" + elementId : "branch:" + branch.id(); }

    /** Cor de destaque: cor do Element quando elemental, ou cor do ramo convencional. */
    public int accent() {
        if (isElemental()) {
            Element e = Element.byId(elementId);
            return e != null ? e.color() : 0xFFC9A45E;
        }
        return branch.accent();
    }

    /** Id da habilidade ativa associada, se este no liberar uma. */
    public Optional<ResourceLocation> activeSkillId() {
        for (SkillEffect e : effects) {
            Optional<ResourceLocation> id = e.activeSkillId();
            if (id.isPresent()) return id;
        }
        return Optional.empty();
    }

    /** Id da finalizacao associada, se este no liberar uma. */
    public Optional<ResourceLocation> finisherId() {
        for (SkillEffect e : effects) {
            Optional<ResourceLocation> id = e.finisherId();
            if (id.isPresent()) return id;
        }
        return Optional.empty();
    }

    /** Etapa 4.16.2: escala da propria habilidade ({@code SkillScaling.NONE} quando nao escala). */
    public com.respectcraft.scaling.SkillScaling scaling() {
        return com.respectcraft.scaling.ScalingRegistry.get(com.respectcraft.scaling.ScalingRegistry.OwnerKind.SKILL, id);
    }

    public String translationKey() { return "skill." + id.getNamespace() + "." + id.getPath().replace('/', '.'); }

    public static ResourceLocation iconTexture(String name) {
        return RespectCraft.id("textures/item/skilltree/" + name + ".png");
    }

    /** Construtor fluente para habilidades elementais (Core e addons). */
    public static Builder elemental(ResourceLocation id, String elementId, SkillKind kind) {
        return new Builder(id, elementId, kind);
    }

    public static Builder elemental(ResourceLocation id, Element element, SkillKind kind) {
        return new Builder(id, element.id(), kind);
    }

    public static final class Builder {
        private final ResourceLocation id;
        private final String elementId;
        private final SkillKind kind;
        private final List<ResourceLocation> parents = new ArrayList<>();
        private final List<ResourceLocation> replaces = new ArrayList<>();
        private final List<SkillPrerequisite> prerequisites = new ArrayList<>();
        private final List<SkillEffect> effects = new ArrayList<>();
        private int cost = 1;
        private int x, y;
        private ResourceLocation icon = iconTexture("skull");
        private com.respectcraft.scaling.SkillScaling scaling = com.respectcraft.scaling.SkillScaling.NONE;

        private Builder(ResourceLocation id, String elementId, SkillKind kind) {
            this.id = id;
            this.elementId = elementId;
            this.kind = kind;
        }

        public Builder cost(int cost) { this.cost = cost; return this; }
        public Builder pos(int x, int y) { this.x = x; this.y = y; return this; }
        public Builder icon(ResourceLocation icon) { this.icon = icon; return this; }
        public Builder iconName(String name) { this.icon = iconTexture(name); return this; }
        public Builder parent(ResourceLocation parentId) { this.parents.add(parentId); return this; }
        public Builder parent(SkillDef parent) { this.parents.add(parent.id()); return this; }
        public Builder replaces(ResourceLocation skillId) { this.replaces.add(skillId); return this; }
        public Builder replaces(SkillDef skill) { this.replaces.add(skill.id()); return this; }
        public Builder prerequisite(SkillPrerequisite pre) { this.prerequisites.add(pre); return this; }
        public Builder effect(SkillEffect effect) { this.effects.add(effect); return this; }
        /**
         * Etapa 4.16.2: propriedades escalaveis da propria habilidade (registradas em
         * {@link com.respectcraft.scaling.ScalingRegistry} no {@link #build}). {@code SkillProperties.effect(i)}
         * escala o valor do efeito {@code i} (modificadores de atributo).
         */
        public Builder scaling(com.respectcraft.scaling.SkillScaling scaling) { this.scaling = scaling; return this; }

        public SkillDef build() {
            SkillDef def = new SkillDef(id, null, elementId, kind, parents, replaces, prerequisites, cost, x, y, icon, effects);
            com.respectcraft.scaling.ScalingRegistry.register(com.respectcraft.scaling.ScalingRegistry.OwnerKind.SKILL, id, scaling);
            return def;
        }
    }
}
