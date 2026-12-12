package com.respectcraft.relic;

import com.respectcraft.RespectCraft;
import com.respectcraft.network.RelicNetworking;
import com.respectcraft.network.RelicNetworking.AbilityView;
import com.respectcraft.network.RelicNetworking.RelicView;
import com.respectcraft.network.RelicNetworking.StatView;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.registry.ModAttachments;
import com.respectcraft.registry.ModDataComponents;
import com.respectcraft.relic.ability.RelicAbilityContext;
import com.respectcraft.relic.ability.RelicAbilityHandler;
import com.respectcraft.relic.ability.RelicAbilityTypes;
import com.respectcraft.relic.ability.RelicTrigger;
import com.respectcraft.testgame.FinisherTestMechanic;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Unico dono do acervo e do equipamento de reliquias (Etapa 4.14), so servidor. Faz as operacoes validadas (guardar,
 * equipar, mover, desequipar, visual, favoritos), aplica os efeitos SO das reliquias equipadas (modificadores
 * transitorios {@code respectcraft:relic/...}, passivas, reativas, ativas), guarda recarga/cargas/XP na propria copia e
 * sincroniza: acervo inteiro so com o dono e so quando muda; visual publico com quem ve o jogador.
 *
 * <p>Seguranca de itens: toda operacao roda na thread do servidor e identifica a copia pelo id unico; uma copia sai de um
 * lugar so depois de caber no outro (nada e apagado com o acervo ou o inventario cheios); a copia NUNCA e sorteada de novo.
 *
 * <p>Etapa 4.18.0: 3 primarios + 5 secundarios ({@link RelicSlotCategory}), elegibilidade/empilhamento/condicoes por
 * categoria vindos da definicao, acervo EXCLUSIVO (pilhas de reliquia que entram no inventario comum sao absorvidas —
 * {@link #absorb} —, acervo cheio = fila pendente persistida, nunca apagada), visibilidade em quatro niveis
 * ({@link RelicVisibility}, so visual) e migracao do formato de tres slots no login.
 */
public final class RelicService {
    private static final String MODIFIER_PREFIX = "relic/";
    /** Profundidade de dano causado por reliquia (guarda de recursao: esse dano nao dispara gatilhos nem XP). */
    private static int relicDamageDepth;

    private RelicService() {}

    // ------------------------------------------------------------------ leitura

    public static RelicLoadout get(ServerPlayer player) { return player.getData(ModAttachments.RELICS); }

    public static RelicRuntime runtime(ServerPlayer player) { return player.getData(ModAttachments.RELIC_RUNTIME); }

    public static int capacity() { return RelicConfig.storageCapacity(); }

    /** Reliquias equipadas (slot, definicao — nula se o tipo sumiu —, copia). */
    public static List<RelicRules.Equipped> equipped(ServerPlayer player) { return equipped(get(player)); }

    /**
     * Reliquias equipadas de um acervo, na ordem dos slots. E a UNICA fonte dos efeitos (avaliacao, passivas, gatilhos,
     * teclas): nao olha visibilidade nem conflito de ancora — esconder uma reliquia nunca muda a jogabilidade (conferido
     * no {@code RelicSelfTest}).
     */
    public static List<RelicRules.Equipped> equipped(RelicLoadout l) {
        List<RelicRules.Equipped> list = new ArrayList<>(RelicRules.EQUIP_SLOTS);
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicInstance r = RelicItems.instance(l.equipped[k]);
            if (r != null) list.add(new RelicRules.Equipped(k, Relics.get(r.definition()), r));
        }
        return list;
    }

    public static RelicInstance equippedInstance(ServerPlayer player, int slot) {
        return slot < 0 || slot >= RelicRules.EQUIP_SLOTS ? null : RelicItems.instance(get(player).equipped[slot]);
    }

    /** Grava uma copia nova no slot equipado (mesma identidade; usado por habilidades para estado/XP). */
    public static void updateEquipped(ServerPlayer player, int slot, RelicInstance next) {
        ItemStack stack = get(player).equipped[slot];
        RelicInstance cur = RelicItems.instance(stack);
        if (cur == null || !cur.instanceId().equals(next.instanceId())) return;
        stack.set(ModDataComponents.RELIC.get(), next);
        runtime(player).put("dirty", 1);
    }

    // ------------------------------------------------------------------ avaliacao

    /**
     * Avaliacao dos valores efetivos de um jogador num instante (atributos, condicoes, sinergias). E o UNICO caminho de
     * calculo (Etapa 4.18.1): jogo, vista do menu K, Body &amp; Status, comandos e o snapshot de ativacao usam o mesmo
     * {@link #effective}. Ordem: rolagem intrinseca -> progresso (nivel, patente, especializacao) -> escala canonica pelos
     * atributos da ficha ({@link RelicScaling}, cache {@code ScalingCache}) -> condicionais -> sinergias -> limites.
     */
    public static final class Evaluation {
        final ServerPlayer player;
        final List<RelicRules.Equipped> equipped;
        final Map<CharacterAttribute, Integer> attributes = new EnumMap<>(CharacterAttribute.class);
        final boolean moving;
        final com.respectcraft.scaling.ScalingContext scaling;
        private final Map<ResourceLocation, com.respectcraft.scaling.ScaledValues> scaled = new java.util.HashMap<>();
        /** Nivel forcado para previsao ("proximo nivel"); 0 = o da copia. */
        private int levelOverride;
        /** Etapa 4.18.4: sinergias do conjunto equipado (calculadas na primeira consulta desta avaliacao). */
        private com.respectcraft.relic.synergy.SynergyResult synergyResult;

        Evaluation(ServerPlayer player) {
            this.player = player;
            this.equipped = RelicService.equipped(player);
            CharacterProfile profile = ProfileService.get(player);
            for (CharacterAttribute a : CharacterAttribute.values()) {
                attributes.put(a, profile.born() ? profile.attribute(a) : CharacterAttribute.BASE);
            }
            this.moving = runtime(player).moving;
            this.scaling = RelicScaling.context(attributes, com.respectcraft.scaling.ScalingConditions.flagsFor(player, null));
        }

        public RelicContext context(RelicInstance self) { return new PlayerRelicContext(player, equipped, self, moving, this::synergy); }

        /**
         * Etapa 4.18.4: sinergias ativas do conjunto EQUIPADO (motor puro + cache por jogador no estado transitorio). So
         * reliquias equipadas com definicao conhecida entram; guardadas/pendentes nunca. As condicoes externas leem o
         * portador sem "copia propria" e nunca a condicao {@code synergy} (recusada no carregamento).
         */
        public com.respectcraft.relic.synergy.SynergyResult synergy() {
            if (synergyResult == null) {
                RelicSynergies.Active a = RelicSynergies.active();
                if (a.catalog().size() == 0 || equipped.isEmpty()) synergyResult = com.respectcraft.relic.synergy.SynergyResult.NONE;
                else {
                    RelicContext ctx = new PlayerRelicContext(player, equipped, null, moving, null);
                    synergyResult = runtime(player).synergy.get(a.catalog(), RelicSynergies.snapshot(equipped, attributes, ctx.element()),
                            RelicSynergies.externals(a.externals(), ctx));
                }
            }
            return synergyResult;
        }

        public int level(RelicDefinition def, RelicInstance instance) {
            int level = RelicProgression.level(def, instance);
            return levelOverride > 0 ? Math.max(level, levelOverride) : level;
        }

        public com.respectcraft.scaling.ScalingContext scalingContext() { return scaling; }

        public Map<CharacterAttribute, Integer> attributes() { return java.util.Collections.unmodifiableMap(attributes); }

        /** Progresso para os requisitos de desbloqueio (condicoes avaliadas no portador agora). */
        public RelicUnlock.Progress progress(RelicDefinition def, RelicInstance instance) {
            RelicContext ctx = context(instance);
            return new RelicUnlock.Progress(level(def, instance), RelicProgression.specializations(def, instance),
                    conds -> RelicCondition.all(conds, ctx));
        }

        public RelicUnlock.Status lock(RelicDefinition def, RelicAbilityDef ability, RelicInstance instance) {
            return RelicUnlocks.status(def, ability, progress(def, instance));
        }

        boolean isEquipped(RelicInstance instance) {
            for (RelicRules.Equipped e : equipped) if (e.instance().instanceId().equals(instance.instanceId())) return true;
            return false;
        }

        private com.respectcraft.scaling.ScaledValues scaledValues(RelicDefinition def) {
            return scaled.computeIfAbsent(def.id(), id -> RelicScaling.values(def, scaling));
        }

        /** Camada de escala de um stat (mesma avaliacao que {@link #effective} usa). */
        public RelicScaling.Scaled scaling(RelicDefinition def, RelicStatDef stat) { return RelicScaling.of(def.id(), stat, scaledValues(def)); }

        public RelicMath.Breakdown effective(RelicDefinition def, RelicInstance instance, RelicStatDef stat) {
            RelicInstance.Roll roll = instance.rolls().get(stat.id());
            double intrinsic = roll != null ? roll.value() : stat.valueOf(0);
            RelicContext ctx = context(instance);
            double conditional = 0;
            for (RelicConditionalBonus c : def.conditionalBonuses()) {
                if (c.stat().equals(stat.id()) && RelicCondition.all(c.conditions(), ctx)) conditional += c.bonus();
            }
            double synergy = 0;
            if (isEquipped(instance)) {
                for (RelicSynergy s : def.synergies()) {
                    if (!s.stat().equals(stat.id())) continue;
                    if (ctx.equippedWith(s.with().orElse(null), s.classification().orElse(null))) synergy += s.bonus();
                }
                // Etapa 4.18.4: camada das sinergias de dados (relic_synergy) neste slot; o teto do RelicMath vale para a soma
                for (RelicRules.Equipped e : equipped) {
                    if (e.instance().instanceId().equals(instance.instanceId())) {
                        synergy += synergy().statBonus(e.slot(), stat.id());
                        break;
                    }
                }
            }
            RelicProgression.StatProgress prog = RelicProgression.statProgress(def, stat, level(def, instance),
                    RelicProgression.specializations(def, instance));
            return RelicMath.effective(stat, intrinsic, prog, scaling(def, stat), conditional, synergy);
        }

        /**
         * Previsao do valor no nivel seguinte (mesmo contexto, mesma formula), ou {@code NaN} no nivel maximo / sem
         * progresso. A interface mostra isto como "proximo nivel"; nunca e usado no jogo.
         */
        public double nextLevel(RelicDefinition def, RelicInstance instance, RelicStatDef stat) {
            RelicProgressionDef p = def.progression().orElse(null);
            int level = RelicProgression.level(def, instance);
            if (p == null || level >= p.maxLevel()) return Double.NaN;
            int saved = levelOverride;
            levelOverride = level + 1;
            try {
                return effective(def, instance, stat).total();
            } finally {
                levelOverride = saved;
            }
        }
    }

    public static Evaluation evaluate(ServerPlayer player) { return new Evaluation(player); }

    // ------------------------------------------------------------------ operacoes (intencoes do cliente e comandos)

    public static void handle(ServerPlayer player, RelicNetworking.ActionRequest request) {
        if (request.action() == RelicNetworking.Action.SPECIALIZE) {
            RelicSpecializationDef.Check check = request.instance().map(id -> specialize(player, id, pathAt(player, id, request.arg())))
                    .orElse(RelicSpecializationDef.Check.UNKNOWN);
            // sucesso: specialize() ja sincronizou (Etapa 4.18.1.1: um LoadoutSync por pedido, nao dois)
            if (!check.ok()) {
                player.displayClientMessage(Component.translatable(check.translationKey()), true);
                syncOwner(player);
            }
            return;
        }
        RelicRules.Result result = switch (request.action()) {
            case SPECIALIZE -> RelicRules.Result.OK;
            case REFRESH -> RelicRules.Result.OK;
            case EQUIP -> request.instance().map(id -> equip(player, id, request.slot())).orElse(RelicRules.Result.NOT_FOUND);
            case UNEQUIP -> unequip(player, request.slot());
            case MOVE -> move(player, request.arg(), request.slot());
            case TOGGLE_VISUAL -> toggleVisual(player, request.slot());
            case VISIBILITY -> toggleVisibility(player, request.arg());
            case CONFLICT -> setConflict(player, RelicVisibility.ConflictMode.byOrdinal(request.arg()));
            case FAVORITE -> request.instance().map(id -> toggleFlag(player, id, RelicInstance.FAVORITE)).orElse(RelicRules.Result.NOT_FOUND);
            case PROTECT -> request.instance().map(id -> toggleFlag(player, id, RelicInstance.PROTECTED)).orElse(RelicRules.Result.NOT_FOUND);
        };
        if (!result.ok()) player.displayClientMessage(Component.translatable(result.translationKey()), true);
        // Sempre devolve o estado real (o menu nunca fica com uma previsao errada).
        syncOwner(player);
    }

    /** Onde uma copia absorvida foi parar. */
    public enum Placement { STORED, PENDING, REJECTED }

    /**
     * Acervo exclusivo (Etapa 4.18.0): coloca uma pilha de reliquia no acervo do jogador — no cofre se houver espaco,
     * senao na fila pendente persistida (nunca apagada). Cada unidade da pilha vira uma copia (a primeira mantem a
     * identidade; uma identidade que o acervo ja guarda e re-identificada sem tocar em rolagens, sementes, origem, XP nem
     * marcadores). Pilha so com {@code relic_template} e gerada aqui. {@code REJECTED} = nao e reliquia ou o modelo nao
     * tem definicao (a pilha fica como esta). Quem chama remove a pilha de onde ela estava depois de {@code STORED/PENDING}.
     */
    public static Placement absorb(ServerPlayer player, ItemStack relic, String source) {
        if (!RelicItems.isRelic(relic)) return Placement.REJECTED;
        if (!relic.has(ModDataComponents.RELIC.get())) RelicAcquisition.rollTemplate(player.serverLevel(), relic, player, source);
        if (RelicItems.instance(relic) == null) return Placement.REJECTED;
        RelicLoadout l = get(player);
        Placement where = Placement.STORED;
        for (int n = 0; n < relic.getCount(); n++) {
            ItemStack one = migrate(relic.copyWithCount(1));
            RelicInstance r = RelicItems.instance(one);
            if (l.holds(r.instanceId())) {
                UUID fresh = UUID.randomUUID();
                RespectCraft.LOGGER.warn("Relic {} #{} of {} was already in the relic vault; the extra stack keeps its rolls as #{}",
                        r.definition(), r.instanceId(), player.getGameProfile().getName(), fresh);
                one.set(ModDataComponents.RELIC.get(), r.withInstanceId(fresh));
            }
            if (l.storage.size() < capacity()) l.storage.add(one);
            else {
                l.pending.add(one);
                where = Placement.PENDING;
            }
        }
        return where;
    }

    /** Coloca uma pilha de reliquia direto no acervo (comandos/aquisicao): cofre ou fila pendente; false = nao e reliquia. */
    public static boolean store(ServerPlayer player, ItemStack relic) {
        Placement where = absorb(player, relic, "command");
        if (where == Placement.REJECTED) return false;
        changed(player, false);
        return where == Placement.STORED;
    }

    /**
     * Uma pilha de reliquia apareceu no inventario comum (pegou do chao, saiu de um bau, comando {@code item}, save da
     * 4.17): vai para o acervo exclusivo. Chamado pelo {@code RelicItem.inventoryTick} (servidor), uma vez por pilha.
     */
    public static void absorbFromInventory(ServerPlayer player, ItemStack stack) {
        Placement where = absorb(player, stack, "pickup");
        if (where == Placement.REJECTED) return;
        RelicDefinition def = RelicItems.definition(stack);
        Component name = def == null ? Component.translatable("item.respectcraft.relic.unknown") : Component.translatable(def.translationKey());
        stack.setCount(0);
        player.displayClientMessage(Component.translatable(where == Placement.STORED ? "msg.respectcraft.relic.absorbed"
                : "msg.respectcraft.relic.absorbed_pending", name), true);
        changed(player, false);
    }

    /** Fila pendente -> acervo, ate a capacidade (ordem de chegada). Devolve quantas entraram. */
    static int flushPending(RelicLoadout l) {
        int n = RelicRules.pendingToStore(l.storage.size(), capacity(), l.pending.size());
        for (int k = 0; k < n; k++) l.storage.add(l.pending.remove(0));
        return n;
    }

    /** Guarda uma copia que saiu de um slot: cofre, senao fila pendente (nunca falha, nunca apaga). */
    private static void putAway(RelicLoadout l, ItemStack stack) {
        if (l.storage.size() < capacity()) l.storage.add(stack);
        else l.pending.add(stack);
    }

    /**
     * Equipa uma copia do acervo no slot ({@code -1} = primeiro livre da categoria preferida pela definicao). Slot
     * ocupado = troca (a outra volta para o acervo no mesmo lugar). Elegibilidade, empilhamento e condicoes da categoria
     * do slot alvo conferidos aqui (recusa com mensagem).
     */
    public static RelicRules.Result equip(ServerPlayer player, UUID id, int slot) {
        RelicLoadout l = get(player);
        int index = l.storageIndexOf(id);
        if (index < 0) return l.equippedSlotOf(id) >= 0 ? RelicRules.Result.ALREADY_EQUIPPED : RelicRules.Result.NOT_FOUND;
        ItemStack stack = l.storage.get(index);
        RelicInstance r = RelicItems.instance(stack);
        RelicDefinition def = r == null ? null : Relics.get(r.definition());
        if (r == null || def == null) return RelicRules.Result.UNKNOWN_DEFINITION;
        Evaluation eval = evaluate(player);
        int target = slot >= 0 ? slot
                : RelicRules.autoSlot(def, r, eval.equipped, cat -> RelicCondition.all(def.equipConditions(cat), eval.context(r)));
        if (target < 0) target = RelicRules.resolveSlot(def, slot, eval.equipped); // nenhum aceita: so para o motivo da recusa
        RelicSlotCategory category = target < 0 ? null : RelicSlotCategory.of(target);
        boolean conditions = category != null && RelicCondition.all(def.equipConditions(category), eval.context(r));
        RelicRules.Result result = target < 0 ? RelicRules.canEquip(def, r, slot, eval.equipped, conditions)
                : RelicRules.canEquip(def, r, target, eval.equipped, conditions);
        if (!result.ok()) return result;
        ItemStack previous = l.equipped[target];
        if (!previous.isEmpty()) unequipped(player, target, previous);
        l.equipped[target] = stack;
        if (previous.isEmpty()) l.storage.remove(index);
        else l.storage.set(index, previous);
        l.hiddenMask &= ~(1 << target);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F,
                category == RelicSlotCategory.PRIMARY ? 1.3F : 1.6F);
        changed(player, true);
        pulse(player, target, RelicNetworking.PULSE_CHARGE);
        return RelicRules.Result.OK;
    }

    /** Desequipa para o acervo; acervo cheio = fila pendente (nada vai ao inventario comum, nada some). */
    public static RelicRules.Result unequip(ServerPlayer player, int slot) {
        if (slot < 0 || slot >= RelicRules.EQUIP_SLOTS) return RelicRules.Result.BAD_SLOT;
        RelicLoadout l = get(player);
        ItemStack stack = l.equipped[slot];
        if (stack.isEmpty()) return RelicRules.Result.NOT_FOUND;
        unequipped(player, slot, stack);
        l.equipped[slot] = ItemStack.EMPTY;
        putAway(l, stack);
        changed(player, true);
        return RelicRules.Result.OK;
    }

    /** Move uma equipada para outro slot (troca se ocupado; as duas validadas na categoria de destino). */
    public static RelicRules.Result move(ServerPlayer player, int from, int to) {
        if (from < 0 || from >= RelicRules.EQUIP_SLOTS || to < 0 || to >= RelicRules.EQUIP_SLOTS) return RelicRules.Result.BAD_SLOT;
        if (from == to) return RelicRules.Result.OK;
        RelicLoadout l = get(player);
        RelicInstance a = RelicItems.instance(l.equipped[from]), b = RelicItems.instance(l.equipped[to]);
        if (a == null) return RelicRules.Result.NOT_FOUND;
        RelicDefinition da = Relics.get(a.definition()), db = b == null ? null : Relics.get(b.definition());
        if (da == null || (b != null && db == null)) return RelicRules.Result.UNKNOWN_DEFINITION;
        Evaluation eval = evaluate(player);
        boolean ca = RelicCondition.all(da.equipConditions(RelicSlotCategory.of(to)), eval.context(a));
        boolean cb = b == null || RelicCondition.all(db.equipConditions(RelicSlotCategory.of(from)), eval.context(b));
        RelicRules.Result result = RelicRules.canMove(eval.equipped, from, to, ca, cb);
        if (!result.ok()) return result;
        unequipped(player, from, l.equipped[from]);
        if (b != null) unequipped(player, to, l.equipped[to]);
        ItemStack moving = l.equipped[from];
        l.equipped[from] = l.equipped[to];
        l.equipped[to] = moving;
        boolean hidFrom = l.visualHidden(from), hidTo = l.visualHidden(to);
        l.hiddenMask = (l.hiddenMask & ~(1 << from) & ~(1 << to)) | (hidFrom ? 1 << to : 0) | (hidTo ? 1 << from : 0);
        changed(player, true);
        pulse(player, to, RelicNetworking.PULSE_CHARGE);
        return RelicRules.Result.OK;
    }

    public static RelicRules.Result toggleVisual(ServerPlayer player, int slot) {
        if (slot < 0 || slot >= RelicRules.EQUIP_SLOTS) return RelicRules.Result.BAD_SLOT;
        RelicLoadout l = get(player);
        l.hiddenMask ^= 1 << slot;
        visualChanged(player);
        return RelicRules.Result.OK;
    }

    /** Liga/desliga um nivel de visibilidade ({@link RelicVisibility#HIDE_ALL}, {@code HIDE_PRIMARY}, {@code HIDE_SECONDARY}). */
    public static RelicRules.Result toggleVisibility(ServerPlayer player, int bit) {
        if (bit != RelicVisibility.HIDE_ALL && bit != RelicVisibility.HIDE_PRIMARY && bit != RelicVisibility.HIDE_SECONDARY) return RelicRules.Result.BAD_SLOT;
        get(player).visibility ^= bit;
        visualChanged(player);
        return RelicRules.Result.OK;
    }

    public static RelicRules.Result setConflict(ServerPlayer player, RelicVisibility.ConflictMode mode) {
        get(player).conflict = mode;
        visualChanged(player);
        return RelicRules.Result.OK;
    }

    /** So o visual mudou: nenhum efeito e recalculado (visibilidade nunca muda a jogabilidade). */
    private static void visualChanged(ServerPlayer player) {
        get(player).revision++;
        broadcastVisual(player);
    }

    public static RelicRules.Result toggleFlag(ServerPlayer player, UUID id, int flag) {
        RelicLoadout l = get(player);
        int index = l.storageIndexOf(id);
        ItemStack stack = index >= 0 ? l.storage.get(index) : null;
        if (stack == null && l.pendingIndexOf(id) >= 0) stack = l.pending.get(l.pendingIndexOf(id));
        if (stack == null) {
            int slot = l.equippedSlotOf(id);
            if (slot < 0) return RelicRules.Result.NOT_FOUND;
            stack = l.equipped[slot];
        }
        RelicInstance r = RelicItems.instance(stack);
        stack.set(ModDataComponents.RELIC.get(), r.withFlags(r.flags() ^ flag));
        l.revision++;
        return RelicRules.Result.OK;
    }

    private static ItemStack migrate(ItemStack stack) {
        RelicInstance r = RelicItems.instance(stack);
        RelicDefinition def = r == null ? null : Relics.get(r.definition());
        if (def != null && RelicMigration.needed(def, r)) stack.set(ModDataComponents.RELIC.get(), RelicMigration.migrate(def, r));
        return stack;
    }

    private static void unequipped(ServerPlayer player, int slot, ItemStack stack) {
        RelicInstance r = RelicItems.instance(stack);
        RelicDefinition def = r == null ? null : Relics.get(r.definition());
        if (def == null) return;
        Evaluation eval = evaluate(player);
        RelicRules.Equipped self = new RelicRules.Equipped(slot, def, r);
        for (RelicAbilityDef ability : def.abilities()) {
            RelicAbilityHandler handler = RelicAbilityTypes.get(ability.type());
            if (handler != null) handler.unequipped(new RelicAbilityContext(player, def, ability, List.of(self), self, eval));
        }
    }

    /** Depois de toda mudanca do acervo/equipamento: efeitos, dono e (se o visual mudou) quem ve. */
    static void changed(ServerPlayer player, boolean visual) {
        flushPending(get(player));
        get(player).revision++;
        refreshModifiers(player);
        syncOwner(player);
        if (visual) broadcastVisual(player);
    }

    // ------------------------------------------------------------------ efeitos

    /**
     * Grupo de efeito (Etapa 4.18.0): copias do mesmo tipo NA MESMA categoria. As categorias tem empilhamento
     * independente, entao uma reliquia permitida nas duas age uma vez por categoria (cada uma com a propria politica).
     */
    private record Group(RelicDefinition def, RelicSlotCategory category) {}

    /** Grupos por tipo e categoria (ordem dos slots: primarios antes), so com definicao conhecida. */
    private static Map<Group, List<RelicRules.Equipped>> groups(List<RelicRules.Equipped> equipped) {
        Map<Group, List<RelicRules.Equipped>> map = new LinkedHashMap<>();
        for (RelicRules.Equipped e : equipped) {
            if (e.def() != null) map.computeIfAbsent(new Group(e.def(), e.category()), g -> new ArrayList<>()).add(e);
        }
        return map;
    }

    /** Copia principal de uma habilidade: a melhor no stat-chave ({@code key_stat}, senao a recarga), senao o menor slot. */
    private static RelicRules.Equipped primary(Evaluation eval, RelicDefinition def, RelicAbilityDef ability, List<RelicRules.Equipped> copies) {
        if (copies.size() == 1) return copies.get(0);
        String keyStat = ability.param("key_stat", ability.cooldownStat().orElse(""));
        RelicStatDef stat = def.stat(keyStat).orElse(null);
        if (stat == null) return copies.get(0);
        RelicRules.Equipped best = copies.get(0);
        double bestValue = eval.effective(def, best.instance(), stat).total();
        for (RelicRules.Equipped e : copies) {
            double v = eval.effective(def, e.instance(), stat).total();
            if (stat.direction().better(v, bestValue)) {
                best = e;
                bestValue = v;
            }
        }
        return best;
    }

    private interface AbilityVisitor {
        void visit(RelicAbilityContext ctx, RelicAbilityHandler handler);
    }

    /**
     * Visita as habilidades que podem agir agora: equipadas, liberadas pelo nivel, condicoes valendo, alternaveis ligadas,
     * uma por grupo exclusivo de habilidade.
     */
    private static void forEachActive(ServerPlayer player, Evaluation eval, java.util.function.Predicate<RelicAbilityDef> filter, AbilityVisitor visitor) {
        Set<String> exclusive = new HashSet<>();
        for (Map.Entry<Group, List<RelicRules.Equipped>> group : groups(eval.equipped).entrySet()) {
            RelicDefinition def = group.getKey().def();
            for (RelicAbilityDef ability : def.abilities()) {
                if (!filter.test(ability)) continue;
                RelicAbilityHandler handler = RelicAbilityTypes.get(ability.type());
                if (handler == null) continue;
                RelicRules.Equipped primary = primary(eval, def, ability, group.getValue());
                RelicInstance inst = equippedInstance(player, primary.slot());
                if (inst == null || !RelicUnlocks.unlocked(def, ability, eval.progress(def, inst))) continue;
                if (ability.activation() == RelicAbilityDef.Activation.TOGGLE && inst.stateOr(ability.toggleKey(), 0) < 0.5) continue;
                if (!RelicCondition.all(ability.conditions(), eval.context(inst))) continue;
                if (ability.exclusiveGroup().isPresent() && !exclusive.add(ability.exclusiveGroup().get())) continue;
                visitor.visit(new RelicAbilityContext(player, def, ability, group.getValue(), primary, eval), handler);
            }
        }
    }

    /** Remove todos os modificadores de reliquia do jogador e recoloca os das passivas/alternaveis ativas agora. */
    public static void refreshModifiers(ServerPlayer player) {
        for (Holder<Attribute> holder : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
            AttributeInstance instance = player.getAttribute(holder);
            if (instance == null) continue;
            for (AttributeModifier m : List.copyOf(instance.getModifiers())) {
                if (m.id().getNamespace().equals(RespectCraft.MOD_ID) && m.id().getPath().startsWith(MODIFIER_PREFIX)) instance.removeModifier(m.id());
            }
        }
        Evaluation eval = evaluate(player);
        // ATIVAS entram para os efeitos com duracao fixados na ativacao (snapshot; ex.: timed_buff): o handler devolve vazio
        // fora da janela, e os valores vem do snapshot, nunca recalculados
        forEachActive(player, eval, a -> a.activation() != RelicAbilityDef.Activation.REACTIVE,
                (ctx, handler) -> {
                    List<RelicAbilityHandler.Modifier> mods = handler.modifiers(ctx);
                    for (int k = 0; k < mods.size(); k++) {
                        RelicAbilityHandler.Modifier m = mods.get(k);
                        AttributeInstance instance = player.getAttribute(m.attribute());
                        if (instance == null || !Double.isFinite(m.amount())) continue;
                        // secundaria ganha sufixo proprio: a mesma reliquia nas duas categorias nao sobrescreve o modificador
                        String category = ctx.primary.category() == RelicSlotCategory.SECONDARY ? "/secondary" : "";
                        ResourceLocation id = RespectCraft.id(MODIFIER_PREFIX + ctx.def.id().getNamespace() + "/" + ctx.def.id().getPath()
                                + "/" + ctx.ability.id() + "/" + k + category);
                        instance.addOrUpdateTransientModifier(new AttributeModifier(id, m.amount(), m.operation()));
                    }
                });
        // Etapa 4.18.4: um modificador transitorio por (atributo, operacao) das sinergias ativas, ja empilhado e limitado
        com.respectcraft.relic.synergy.SynergyResult synergy = eval.synergy();
        for (com.respectcraft.relic.synergy.SynergyResult.AttributeChange c : synergy.attributes()) {
            var holder = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(c.attribute()));
            AttributeInstance instance = holder.map(player::getAttribute).orElse(null);
            if (instance == null || !Double.isFinite(c.amount())) continue;
            instance.addOrUpdateTransientModifier(new AttributeModifier(RelicSynergies.modifierId(c), c.amount(), RelicSynergies.operation(c.operation())));
        }
        runtime(player).synergyApplied = synergy;
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    /** Processamento periodico limitado: so jogadores com reliquias equipadas, a cada 10 ticks. */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) return;
        RelicLoadout l = get(player);
        if (l.equippedCount() == 0) return;
        RelicRuntime rt = runtime(player);
        double dx = player.getX() - rt.lastX, dz = player.getZ() - rt.lastZ, dy = player.getY() - rt.lastY;
        rt.moving = dx * dx + dy * dy + dz * dz > 0.04;
        boolean turned = Math.abs(net.minecraft.util.Mth.wrapDegrees(player.getYRot() - rt.lastYaw)) > 2F || Math.abs(player.getXRot() - rt.lastPitch) > 2F;
        if (rt.moving || turned || rt.lastActive == Long.MIN_VALUE) rt.lastActive = player.level().getGameTime();
        rt.lastYaw = player.getYRot();
        rt.lastPitch = player.getXRot();
        rt.lastX = player.getX();
        rt.lastY = player.getY();
        rt.lastZ = player.getZ();
        if (!player.isAlive() || player.isSpectator() || FinisherTestMechanic.inScene(player.getUUID())) return;
        Evaluation eval = evaluate(player);
        boolean conditional = false;
        for (RelicRules.Equipped e : eval.equipped) {
            if (e.def() == null) continue;
            if (!e.def().conditionalBonuses().isEmpty()) conditional = true;
            for (RelicAbilityDef a : e.def().abilities()) if (!a.conditions().isEmpty() && a.activation() != RelicAbilityDef.Activation.REACTIVE) conditional = true;
        }
        // Etapa 4.18.4: sinergias so recolocam modificadores quando o resultado MUDA (cache: sem mudanca de equipamento/
        // ficha e sem condicao externa, nem reavalia). O cliente so precisa saber da camada de STATS (atributos chegam pela
        // sincronizacao vanilla): manda so os oito encaixes (EquippedSync), no maximo uma vez por segundo.
        com.respectcraft.relic.synergy.SynergyResult synergy = eval.synergy();
        boolean synergyChanged = !synergy.equals(rt.synergyApplied);
        if (conditional || synergyChanged) refreshModifiers(player);
        long now = player.level().getGameTime();
        if (!synergy.statBonus().equals(rt.synergySynced) && (rt.synergySyncTick == Long.MIN_VALUE || now - rt.synergySyncTick >= 20)) {
            rt.synergySyncTick = now;
            syncEquipped(player);
        }
        forEachActive(player, eval, a -> true, (ctx, handler) -> handler.tick(ctx));
        flush(player);
    }

    /** Dano causado por uma reliquia: dentro dele nenhum gatilho nem XP de reliquia (sem recursao). */
    public static void relicDamage(Runnable action) {
        relicDamageDepth++;
        try {
            action.run();
        } finally {
            relicDamageDepth--;
        }
    }

    public static boolean inRelicDamage() { return relicDamageDepth > 0; }

    private static boolean canReact(ServerPlayer player) {
        return relicDamageDepth == 0 && player.isAlive() && !player.isSpectator() && get(player).equippedCount() > 0
                && !FinisherTestMechanic.inScene(player.getUUID());
    }

    /** Despacha um gatilho para as reativas do jogador (recarga conferida aqui). */
    public static void trigger(ServerPlayer player, RelicTrigger trigger) {
        if (!canReact(player)) return;
        Evaluation eval = evaluate(player);
        forEachActive(player, eval, a -> a.activation() == RelicAbilityDef.Activation.REACTIVE && a.trigger().orElse(null) == trigger.kind,
                (ctx, handler) -> {
                    if (!ctx.onCooldown()) handler.react(ctx, trigger);
                });
        flush(player);
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        LivingEntity attacker = event.getSource().getEntity() instanceof LivingEntity l ? l : null;
        RelicTrigger t = new RelicTrigger(RelicAbilityDef.Trigger.DAMAGE_TAKEN, event.getSource(), attacker, event.getAmount());
        trigger(player, t);
        if (t.amount() < event.getAmount()) event.setAmount(t.amount());
        // so dano com atacante vivo e hostil conta (queda, fogo, cacto e o proprio jogador nao: sem combate falso)
        if (attacker != null && t.amount() > 0) awardSource(player, RelicXpSources.DAMAGE_TAKEN, Math.min(t.amount(), player.getMaxHealth()), attacker);
    }

    public static void onDamageDealt(LivingDamageEvent.Post event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getEntity() == player || event.getNewDamage() <= 0) return;
        boolean relic = relicDamageDepth > 0;
        trigger(player, new RelicTrigger(RelicAbilityDef.Trigger.DAMAGE_DEALT, event.getSource(), event.getEntity(), event.getNewDamage()));
        if (relic) return;
        float dealt = Math.min(event.getNewDamage(), event.getEntity().getMaxHealth());
        awardSource(player, RelicXpSources.DAMAGE_DEALT, dealt, event.getEntity());
        if (com.respectcraft.finisher.FinisherParticipants.isBossType(event.getEntity().getType())) {
            awardSource(player, RelicXpSources.BOSS_DAMAGE, dealt, event.getEntity());
        }
    }

    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player) || event.getEntity() == player) return;
        trigger(player, new RelicTrigger(RelicAbilityDef.Trigger.KILL, event.getSource(), event.getEntity(), 0F));
        // morte por dano de reliquia nao premia (guarda de recursao em awardSource)
        awardSource(player, RelicXpSources.KILL, 1.0, event.getEntity());
        if (com.respectcraft.finisher.FinisherParticipants.isBossType(event.getEntity().getType())) {
            awardSource(player, RelicXpSources.BOSS_KILL, 1.0, event.getEntity());
        }
    }

    public static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        RelicRuntime rt = runtime(player);
        if (rt.get("fall_guard_until", 0) >= player.level().getGameTime()) {
            event.setDistance(0F);
            event.setDamageMultiplier(0F);
            return;
        }
        if (event.getDistance() > 3F) {
            trigger(player, new RelicTrigger(RelicAbilityDef.Trigger.FALL, player.damageSources().fall(), null, event.getDistance()));
        }
    }

    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            trigger(player, new RelicTrigger(RelicAbilityDef.Trigger.JUMP, player.damageSources().generic(), null, 0F));
        }
    }

    /**
     * Tecla de habilidade do slot. Normal: a primeira habilidade ativa/alternavel liberada. Com Shift: troca o modo da
     * primeira habilidade com modos, senao usa a segunda habilidade de tecla.
     */
    public static RelicRules.Result activate(ServerPlayer player, int slot, boolean alternate) {
        RelicRules.Result result = doActivate(player, slot, alternate);
        // LOCKED ja mostrou o motivo exato (nivel, patente, especializacao...) em doActivate
        if (!result.ok() && result != RelicRules.Result.NOT_FOUND && result != RelicRules.Result.LOCKED) {
            player.displayClientMessage(Component.translatable(result.translationKey()), true);
        }
        flush(player);
        return result;
    }

    private static RelicRules.Result doActivate(ServerPlayer player, int slot, boolean alternate) {
        RelicInstance inst = equippedInstance(player, slot);
        RelicDefinition def = inst == null ? null : Relics.get(inst.definition());
        if (def == null) return RelicRules.Result.NOT_FOUND;
        if (!player.isAlive() || player.isSpectator() || player.isSleeping() || FinisherTestMechanic.inScene(player.getUUID())) {
            return RelicRules.Result.BLOCKED;
        }
        Evaluation eval = evaluate(player);
        RelicUnlock.Progress progress = eval.progress(def, inst);
        if (alternate) {
            for (RelicAbilityDef a : def.abilities()) {
                if (!a.modes().isEmpty() && RelicUnlocks.unlocked(def, a, progress)) {
                    int next = Math.floorMod((int) Math.round(inst.stateOr(a.modeKey(), 0)) + 1, a.modes().size());
                    updateEquipped(player, slot, inst.withState(a.modeKey(), next));
                    player.displayClientMessage(Component.translatable("msg.respectcraft.relic.mode", Component.translatable(def.abilityKey(a.id())),
                            Component.translatable(def.abilityKey(a.id()) + ".mode." + a.modes().get(next))), true);
                    return RelicRules.Result.OK;
                }
            }
        }
        // Etapa 4.18.1: a tecla usa as habilidades de tecla LIBERADAS, na ordem da definicao (normal = a primeira, Shift =
        // a segunda). Sem nenhuma liberada: LOCKED com o motivo; nada de pacote/tecla usa uma habilidade trancada.
        RelicAbilityDef ability = RelicUnlocks.keyed(def, progress, alternate);
        if (ability == null) {
            RelicAbilityDef locked = RelicUnlocks.firstLockedKeyed(def, progress);
            if (locked == null) return RelicRules.Result.NOT_ACTIVE;
            player.displayClientMessage(RelicProgressText.lockReason(def, locked, RelicUnlocks.status(def, locked, progress)), true);
            return RelicRules.Result.LOCKED;
        }
        RelicAbilityHandler handler = RelicAbilityTypes.get(ability.type());
        if (handler == null) return RelicRules.Result.NOT_ACTIVE;
        List<RelicRules.Equipped> copies = new ArrayList<>();
        RelicSlotCategory category = RelicSlotCategory.of(slot);
        for (RelicRules.Equipped e : eval.equipped) if (e.def() == def && e.category() == category) copies.add(e);
        RelicRules.Equipped self = null;
        for (RelicRules.Equipped e : copies) if (e.slot() == slot) self = e;
        if (self == null) return RelicRules.Result.NOT_FOUND;
        RelicAbilityContext ctx = new RelicAbilityContext(player, def, ability, copies, self, eval);
        if (ability.activation() == RelicAbilityDef.Activation.TOGGLE) {
            boolean on = inst.stateOr(ability.toggleKey(), 0) < 0.5;
            if (on && !RelicCondition.all(ability.conditions(), eval.context(inst))) return RelicRules.Result.CONDITIONS;
            updateEquipped(player, slot, inst.withState(ability.toggleKey(), on ? 1 : 0));
            refreshModifiers(player);
            pulse(player, slot, RelicNetworking.PULSE_ACTIVATE);
            player.displayClientMessage(Component.translatable(on ? "msg.respectcraft.relic.toggle_on" : "msg.respectcraft.relic.toggle_off",
                    Component.translatable(def.abilityKey(ability.id()))), true);
            return RelicRules.Result.OK;
        }
        if (!RelicCondition.all(ability.conditions(), eval.context(inst))) return RelicRules.Result.CONDITIONS;
        long now = player.level().getGameTime();
        long period = ability.cooldownStat().map(s -> RelicCooldowns.ticks(ctx.stat(s))).orElse(0L);
        RelicCooldowns.Charges charges = null;
        int maxCharges = 0;
        if (ability.chargesStat().isPresent()) {
            maxCharges = Math.max(1, ctx.intStat(ability.chargesStat().get()));
            charges = RelicCooldowns.charges(inst.state().get(ability.chargesKey()), inst.state().get(ability.rechargeKey()), maxCharges, now, period);
            if (charges.current() <= 0) return RelicRules.Result.NO_CHARGES;
        } else if (!RelicCooldowns.ready(inst.state().get(ability.cooldownKey()), now)) {
            return RelicRules.Result.ON_COOLDOWN;
        }
        RelicRules.Result result = handler.activate(ctx);
        if (!result.ok()) return result;
        snapshot(player, eval, def, slot, ability);
        RelicInstance after = ctx.instance();
        if (charges != null) {
            RelicCooldowns.Charges used = RelicCooldowns.use(charges, maxCharges, now, period);
            Map<String, Double> state = new java.util.HashMap<>(after.state());
            state.put(ability.chargesKey(), (double) used.current());
            state.put(ability.rechargeKey(), (double) used.nextAt());
            updateEquipped(player, slot, after.withState(state));
        } else if (period > 0) {
            updateEquipped(player, slot, after.withState(ability.cooldownKey(), now + period));
        }
        ability.playerAnimation().ifPresent(anim -> com.respectcraft.animation.PlayerAnimationService.play(player, anim));
        pulse(player, slot, RelicNetworking.PULSE_ACTIVATE);
        // so ativa de verdade (nao alternavel) conta para "ability_used"; recarga da habilidade + intervalo da fonte
        // seguram o spam de tecla e de pacote repetido
        awardXp(player, slot, RelicXpSources.ABILITY_USED, 1.0, null);
        return RelicRules.Result.OK;
    }

    /** Fixa os valores da ativacao (todas as camadas, mesmo contexto) para inspecao: {@code /respectcraft relic snapshot}. */
    private static void snapshot(ServerPlayer player, Evaluation eval, RelicDefinition def, int slot, RelicAbilityDef ability) {
        RelicInstance inst = equippedInstance(player, slot);
        if (inst == null) return;
        Map<String, Double> stats = new LinkedHashMap<>();
        for (RelicStatDef s : def.stats()) stats.put(s.id(), eval.effective(def, inst, s).total());
        runtime(player).snapshots.put(slot, new RelicRuntime.ActivationSnapshot(ability.id(), player.level().getGameTime(),
                eval.scalingContext().attributes(), Collections.unmodifiableMap(stats)));
    }

    // ------------------------------------------------------------------ XP de progresso (Etapa 4.18.1)

    /** Tempo parado (sem andar nem girar a camera) a partir do qual o jogador conta como ausente para o anti-AFK. */
    public static final long IDLE_TICKS = 3 * 60 * 20;
    /** Tag de tipos de entidade que nunca dao XP de reliquia (fixtures, suportes de armadura...). */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.entity.EntityType<?>> NO_RELIC_XP =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, RespectCraft.id("no_relic_xp"));

    /** XP de progresso numa copia equipada (handlers), com anti-farm e guarda de recursao. Devolve a XP ganha. */
    public static int awardXp(ServerPlayer player, int slot, String source, double amount) {
        return awardXp(player, slot, source, amount, null);
    }

    /** {@link #awardXp(ServerPlayer, int, String, double)} com o alvo do evento (spawner e teto por alvo). */
    public static int awardXp(ServerPlayer player, int slot, String source, double amount, net.minecraft.world.entity.Entity target) {
        return tryAward(player, slot, source, amount, target).xp();
    }

    /**
     * Premio com o motivo da recusa (o {@code /respectcraft relic xptest} mostra). Ordem: recursao (dano de reliquia),
     * copia/definicao, fonte declarada, alvo valido ({@link #xpRefusal}), regras puras ({@link RelicProgression#award}:
     * minimo, intervalo, tetos, spawner, AFK, portoes, nivel maximo). So grava algo quando ha XP.
     */
    public static RelicProgression.Award tryAward(ServerPlayer player, int slot, String source, double amount,
                                                  net.minecraft.world.entity.Entity target) {
        return award(player, slot, source, amount, target, true);
    }

    /** Mesmas regras de {@link #tryAward}, sem gravar nada (teste de elegibilidade do comando de desenvolvimento). */
    public static RelicProgression.Award previewAward(ServerPlayer player, int slot, String source, double amount,
                                                      net.minecraft.world.entity.Entity target) {
        return award(player, slot, source, amount, target, false);
    }

    private static RelicProgression.Award award(ServerPlayer player, int slot, String source, double amount,
                                                net.minecraft.world.entity.Entity target, boolean apply) {
        RelicInstance inst = equippedInstance(player, slot);
        RelicDefinition def = inst == null ? null : Relics.get(inst.definition());
        Map<String, Double> state = inst == null ? Map.of() : inst.state();
        if (relicDamageDepth > 0 || def == null || def.progression().isEmpty()) {
            return new RelicProgression.Award(0, state, RelicProgression.Refusal.INELIGIBLE);
        }
        RelicProgressionDef p = def.progression().get();
        if (!p.sources().containsKey(source)) return new RelicProgression.Award(0, state, RelicProgression.Refusal.UNKNOWN_SOURCE);
        if (!gameModeEarnsXp(player)) return new RelicProgression.Award(0, state, RelicProgression.Refusal.GAME_MODE);
        if (xpRefusal(player, target)) return new RelicProgression.Award(0, state, RelicProgression.Refusal.INELIGIBLE);
        long now = player.level().getGameTime();
        RelicRuntime rt = runtime(player);
        RelicTargetMemory memory = player.getData(com.respectcraft.registry.ModAttachments.RELIC_XP_GUARD);
        // chave pela copia (nunca pelo encaixe) e pelo dono das partes: trocar de slot ou bater em outra parte nao zera
        net.minecraft.world.entity.Entity owner = target == null ? null : com.respectcraft.finisher.FinisherParticipants.owner(target);
        String targetKey = owner == null ? null : RelicTargetMemory.key(inst.instanceId(), source, owner.getUUID());
        // portoes com condicoes precisam do contexto do portador; sem portoes nada e avaliado (eventos de dano sao frequentes)
        int ceiling = p.gates().isEmpty() ? RelicProgression.maxXp(p) : gateCeiling(player, def, p, inst);
        RelicProgression.XpContext ctx = new RelicProgression.XpContext(fromSpawner(target), idle(player, rt, now),
                targetKey == null ? RelicProgression.XpContext.NO_TARGET : memory.awarded(targetKey, now), ceiling);
        RelicProgression.Award award = RelicProgression.award(p, inst.state(), source, amount, now, inst.xp(), ctx);
        if (award.xp() <= 0 || !apply) return award;
        if (targetKey != null) memory.add(targetKey, now, award.xp());
        applyXp(player, slot, def, inst, inst.withState(award.state()).withXp(RelicProgression.addXp(p, inst.xp(), award.xp())));
        return award;
    }

    private static int gateCeiling(ServerPlayer player, RelicDefinition def, RelicProgressionDef p, RelicInstance inst) {
        RelicContext ctx = evaluate(player).context(inst);
        return RelicProgression.xpCeiling(p, inst.xp(), RelicProgression.specializations(def, inst), g -> RelicCondition.all(g.conditions(), ctx));
    }

    /**
     * Despacha uma fonte de XP de EVENTO para as copias equipadas que a declaram (so elas: nunca todas as equipadas).
     * Cada copia tem os proprios tetos (gravados nela). Devolve a XP total distribuida.
     */
    public static int awardSource(ServerPlayer player, String source, double amount, net.minecraft.world.entity.Entity target) {
        if (relicDamageDepth > 0 || !player.isAlive() || !gameModeEarnsXp(player)) return 0;
        RelicLoadout l = get(player);
        if (l.equippedCount() == 0) return 0;
        int total = 0;
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicInstance r = RelicItems.instance(l.equipped[k]);
            RelicDefinition def = r == null ? null : Relics.get(r.definition());
            if (def == null || def.progression().isEmpty() || !def.progression().get().sources().containsKey(source)) continue;
            total += awardXp(player, k, source, amount, target);
        }
        if (total > 0) flush(player);
        return total;
    }

    /**
     * Alvo que nunca da XP: o proprio jogador, aliado/animal domado (mesmo time ou dono), tipo na tag
     * {@code respectcraft:no_relic_xp} (fixtures, suporte de armadura), entidade invulneravel e jogador em criativo/
     * espectador. Sem alvo (uso de habilidade, conquista, dimensao) = permitido.
     */
    public static boolean xpRefusal(ServerPlayer player, net.minecraft.world.entity.Entity target) {
        if (target == null) return false;
        net.minecraft.world.entity.Entity t = com.respectcraft.finisher.FinisherParticipants.owner(target);
        if (t == player) return true;
        if (t instanceof LivingEntity living && com.respectcraft.scaling.ScalingConditions.isAlly(player, living)) return true;
        if (t.getType().is(NO_RELIC_XP) || t.isInvulnerable()) return true;
        return t instanceof net.minecraft.world.entity.player.Player other && (other.isCreative() || other.isSpectator());
    }

    /**
     * Criativo/espectador nunca ganham XP de jogo (Etapa 4.18.1.1), salvo o override de desenvolvimento
     * {@code creative_xp} em {@code respectcraft-relics-server.toml}. Comandos de admin nao passam por aqui.
     */
    public static boolean gameModeEarnsXp(ServerPlayer player) {
        return RelicRules.gameModeEarnsXp(player.isCreative(), player.isSpectator(), RelicConfig.creativeXp());
    }

    /** Criatura nascida de spawner/trial spawner (tipo de nascimento do NeoForge, salvo na entidade). */
    public static boolean fromSpawner(net.minecraft.world.entity.Entity target) {
        net.minecraft.world.entity.Entity t = target == null ? null : com.respectcraft.finisher.FinisherParticipants.owner(target);
        if (!(t instanceof net.minecraft.world.entity.Mob mob)) return false;
        net.minecraft.world.entity.MobSpawnType type = mob.getSpawnType();
        return type == net.minecraft.world.entity.MobSpawnType.SPAWNER || type == net.minecraft.world.entity.MobSpawnType.TRIAL_SPAWNER;
    }

    static boolean idle(ServerPlayer player, RelicRuntime rt, long now) {
        if (rt.lastActive == Long.MIN_VALUE) rt.lastActive = now;
        return now - rt.lastActive >= IDLE_TICKS;
    }

    /** Grava a copia nova e anuncia nivel/patente/desbloqueios/estagio visual que mudaram. */
    private static void applyXp(ServerPlayer player, int slot, RelicDefinition def, RelicInstance before, RelicInstance after) {
        RelicProgressionDef p = def.progression().orElseThrow();
        updateEquipped(player, slot, after);
        int lb = RelicProgression.level(p, before.xp()), la = RelicProgression.level(p, after.xp());
        if (la == lb) return;
        Evaluation eval = evaluate(player);
        RelicUnlock.Progress pb = eval.progress(def, before);
        int stageBefore = RelicProgression.visualStage(def, before);
        if (la < lb) {
            // so pelo comando de desenvolvimento (xp set menor): sem anuncio, mas efeitos e visual acompanham
            refreshModifiers(player);
            if (RelicProgression.visualStage(def, after) != stageBefore) broadcastVisual(player);
            return;
        }
        player.displayClientMessage(Component.translatable("msg.respectcraft.relic.level_up", Component.translatable(def.translationKey()), la), false);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
        RelicProgressionDef.Rank rb = RelicProgression.rank(p, lb).orElse(null), ra = RelicProgression.rank(p, la).orElse(null);
        if (ra != null && ra != rb) {
            player.displayClientMessage(Component.translatable("msg.respectcraft.relic.rank_up", Component.translatable(def.translationKey()),
                    RelicProgressText.rank(ra)), false);
        }
        RelicUnlock.Progress pa = eval.progress(def, after);
        for (RelicAbilityDef a : def.abilities()) {
            if (!RelicUnlocks.unlocked(def, a, pb) && RelicUnlocks.unlocked(def, a, pa)) {
                player.displayClientMessage(Component.translatable("msg.respectcraft.relic.ability_unlocked", Component.translatable(def.translationKey()),
                        RelicProgressText.ability(def, a.id())), false);
            }
        }
        p.specializations().ifPresent(spec -> {
            int lvl = spec.unlockLevel();
            if (lb < lvl && la >= lvl && after.specializations().isEmpty()) {
                player.displayClientMessage(Component.translatable("msg.respectcraft.relic.spec_available", Component.translatable(def.translationKey())), false);
            }
        });
        refreshModifiers(player);
        if (RelicProgression.visualStage(def, after) != stageBefore) broadcastVisual(player);
    }

    /** XP direta (comando de desenvolvimento), sem anti-farm; limitada a {@code [0, XP maxima]}. */
    public static boolean addXp(ServerPlayer player, int slot, int amount) {
        return setXp(player, slot, (long) currentXp(player, slot) + amount);
    }

    private static int currentXp(ServerPlayer player, int slot) {
        RelicInstance inst = equippedInstance(player, slot);
        return inst == null ? 0 : inst.xp();
    }

    /** XP total exata (comando de desenvolvimento), limitada; anuncia subidas como o jogo. */
    public static boolean setXp(ServerPlayer player, int slot, long xp) {
        RelicInstance inst = equippedInstance(player, slot);
        if (inst == null) return false;
        RelicDefinition def = Relics.get(inst.definition());
        int value = def == null || def.progression().isEmpty() ? (int) Math.max(0, Math.min(Integer.MAX_VALUE, xp))
                : RelicProgression.addXp(def.progression().get(), 0, xp);
        RelicInstance next = inst.withXp(value);
        if (def != null && def.progression().isPresent()) applyXp(player, slot, def, inst, next);
        else updateEquipped(player, slot, next);
        refreshModifiers(player);
        broadcastVisual(player);
        flush(player);
        return true;
    }

    // ------------------------------------------------------------------ especializacao (Etapa 4.18.1)

    /**
     * Escolhe um caminho de especializacao para uma copia do proprio jogador (equipada ou no acervo; nunca na fila).
     * Tudo conferido aqui: definicao, caminho, nivel, patente, tier, exclusoes, requisitos. Pedido repetido =
     * {@code ALREADY_CHOSEN} sem mudar nada. Nao sorteia nada: rolagens, semente e XP ficam iguais.
     */
    public static RelicSpecializationDef.Check specialize(ServerPlayer player, UUID id, String path) {
        RelicLoadout l = get(player);
        ItemStack stack = stackOf(l, id);
        RelicInstance r = RelicItems.instance(stack);
        RelicDefinition def = r == null ? null : Relics.get(r.definition());
        RelicSpecializationDef spec = def == null ? null : def.progression().flatMap(RelicProgressionDef::specializations).orElse(null);
        if (spec == null) return RelicSpecializationDef.Check.UNKNOWN;
        RelicSpecializationDef.Check check = spec.check(def.progression().get(), spec.effective(r.specializations()), path,
                RelicProgression.level(def, r));
        if (!check.ok()) return check;
        List<String> next = new ArrayList<>(r.specializations());
        next.add(path);
        int stageBefore = RelicProgression.visualStage(def, r);
        RelicInstance after = r.withSpecializations(next);
        stack.set(ModDataComponents.RELIC.get(), after);
        l.revision++;
        player.displayClientMessage(Component.translatable("msg.respectcraft.relic.spec_chosen", Component.translatable(def.translationKey()),
                RelicProgressText.spec(def, path)), false);
        if (l.equippedSlotOf(id) >= 0) {
            refreshModifiers(player);
            if (RelicProgression.visualStage(def, after) != stageBefore) broadcastVisual(player);
        }
        syncOwner(player);
        return check;
    }

    /** Limpa as especializacoes (so desenvolvimento: comando com permissao 2; sem economia de troca nesta etapa). */
    public static boolean resetSpecializations(ServerPlayer player, UUID id) {
        RelicLoadout l = get(player);
        ItemStack stack = stackOf(l, id);
        RelicInstance r = RelicItems.instance(stack);
        if (r == null) return false;
        stack.set(ModDataComponents.RELIC.get(), r.withSpecializations(List.of()));
        l.revision++;
        if (l.equippedSlotOf(id) >= 0) {
            refreshModifiers(player);
            broadcastVisual(player);
        }
        syncOwner(player);
        return true;
    }

    /** Id do caminho pelo indice na definicao da copia ("" = indice invalido; recusado como UNKNOWN). */
    private static String pathAt(ServerPlayer player, UUID id, int index) {
        RelicInstance r = RelicItems.instance(stackOf(get(player), id));
        RelicDefinition def = r == null ? null : Relics.get(r.definition());
        List<RelicSpecializationDef.Path> paths = def == null ? List.of()
                : def.progression().flatMap(RelicProgressionDef::specializations).map(RelicSpecializationDef::paths).orElse(List.of());
        return index >= 0 && index < paths.size() ? paths.get(index).id() : "";
    }

    /**
     * Pilha de uma copia do jogador pelo id (equipada ou acervo; a fila pendente nao conta). E o UNICO jeito de um pedido
     * do cliente achar uma copia: so procura no acervo de quem mandou, entao um id de copia de outro jogador (pacote
     * forjado) da {@code EMPTY} e a acao e recusada sem tocar em nada (conferido no {@code RelicMasterySelfTest}).
     */
    public static ItemStack stackOf(RelicLoadout l, UUID id) {
        if (id == null) return ItemStack.EMPTY;
        int slot = l.equippedSlotOf(id);
        if (slot >= 0) return l.equipped[slot];
        int index = l.storageIndexOf(id);
        return index >= 0 ? l.storage.get(index) : ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ Arcane Forge (Etapa 4.18.2)

    /**
     * Aplica uma transacao da Arcane Forge no acervo, num so passo (o {@code ForgeService} chama depois de recalcular o
     * plano e conferir a impressao). Confere antes de mudar qualquer coisa: cada copia tem de estar no acervo de QUEM
     * PEDIU (equipada ou no cofre; nunca na fila), pelo {@link #stackOf}. Depois: consumidas saem (equipada consumida =
     * desequipada antes), o primario recebe a copia nova (mesma identidade) e a copia criada vai para o cofre ou para a
     * fila pendente (nunca apagada). Primario equipado cuja definicao mudou volta ao acervo (o jogador equipa de novo).
     * Tudo no mesmo tick e nos attachments do mesmo jogador: nao ha meio-termo para recuperar.
     *
     * @return {@code OK} ou {@code NOT_FOUND} (nada mudou)
     */
    public static RelicRules.Result applyForge(ServerPlayer player, UUID primary, RelicInstance primaryAfter, List<UUID> consume,
                                               RelicInstance created) {
        RelicLoadout l = get(player);
        for (UUID id : consume) if (stackOf(l, id).isEmpty()) return RelicRules.Result.NOT_FOUND;
        if (primary != null && (stackOf(l, primary).isEmpty() || primaryAfter == null || !primaryAfter.instanceId().equals(primary))) {
            return RelicRules.Result.NOT_FOUND;
        }
        if (new HashSet<>(consume).size() != consume.size() || (primary != null && consume.contains(primary))) return RelicRules.Result.NOT_FOUND;
        boolean visual = false;
        for (UUID id : consume) {
            int slot = l.equippedSlotOf(id);
            if (slot >= 0) {
                ItemStack stack = l.equipped[slot];
                l.equipped[slot] = ItemStack.EMPTY;
                unequipped(player, slot, stack);
                visual = true;
            } else {
                l.storage.remove(l.storageIndexOf(id));
            }
        }
        if (primary != null) {
            int slot = l.equippedSlotOf(primary);
            ItemStack stack = stackOf(l, primary);
            RelicInstance before = RelicItems.instance(stack);
            boolean redefined = before != null && !before.definition().equals(primaryAfter.definition());
            if (slot >= 0 && redefined) {
                l.equipped[slot] = ItemStack.EMPTY;
                unequipped(player, slot, stack);
                stack.set(ModDataComponents.RELIC.get(), primaryAfter);
                putAway(l, stack);
            } else {
                stack.set(ModDataComponents.RELIC.get(), primaryAfter);
            }
            if (slot >= 0) visual = true;
        }
        if (created != null) {
            ItemStack one = RelicItems.stack(created);
            if (l.holds(created.instanceId())) {
                UUID fresh = UUID.randomUUID();
                RespectCraft.LOGGER.warn("Arcane Forge result #{} of {} collided with a held copy; stored as #{}", created.instanceId(),
                        player.getGameProfile().getName(), fresh);
                one.set(ModDataComponents.RELIC.get(), created.withInstanceId(fresh));
            }
            putAway(l, one);
        }
        changed(player, visual);
        return RelicRules.Result.OK;
    }

    /** A copia esta equipada (para o plano da forja; so o acervo de quem pediu). */
    public static boolean isEquipped(RelicLoadout l, UUID id) { return id != null && l.equippedSlotOf(id) >= 0; }

    // ------------------------------------------------------------------ fontes de XP por evento

    /** Quest concluida ({@code QuestCompletedEvent}). */
    public static void onQuestCompleted(com.respectcraft.quest.QuestCompletedEvent event) {
        awardSource(event.player(), RelicXpSources.QUEST_COMPLETED, 1.0, null);
    }

    public static void onAdvancement(net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        // so conquistas com display (receitas e as ocultas de sistema nao contam; o NeoForge 21.1 so dispara para essas)
        if (event.getAdvancement().value().display().isEmpty()) return;
        awardSource(player, RelicXpSources.ADVANCEMENT, 1.0, null);
    }

    /**
     * Sincroniza com o dono se algum estado de copia mudou neste despacho. Etapa 4.18.1.1: so XP de copias EQUIPADAS muda
     * aqui, entao vai so a parte equipada ({@code EquippedSync}, ~3,4 KB com oito) e nao o acervo inteiro (13,9 KB com 36
     * guardadas; ate ~100 KB no limite de 270) a cada golpe que da XP. Mudancas de cofre continuam no {@code LoadoutSync}.
     */
    private static void flush(ServerPlayer player) {
        RelicRuntime rt = runtime(player);
        if (rt.get("dirty", 0) > 0) {
            rt.values.remove("dirty");
            get(player).revision++;
            syncEquipped(player);
        }
    }

    /** So os oito encaixes do dono (estado atual completo deles). */
    public static void syncEquipped(ServerPlayer player) {
        RelicSyncStats.EQUIPPED.incrementAndGet();
        Evaluation eval = evaluate(player);
        runtime(player).synergySynced = eval.synergy().statBonus();
        PacketDistributor.sendToPlayer(player, new RelicNetworking.EquippedSync(equippedViews(eval, get(player))));
    }

    private static List<Optional<RelicView>> equippedViews(Evaluation eval, RelicLoadout l) {
        List<Optional<RelicView>> equipped = new ArrayList<>(RelicRules.EQUIP_SLOTS);
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicInstance r = RelicItems.instance(l.equipped[k]);
            equipped.add(r == null ? Optional.empty() : Optional.of(view(eval, r)));
        }
        return equipped;
    }

    // ------------------------------------------------------------------ rede

    public static void pulse(ServerPlayer player, int slot, int kind) {
        RelicSyncStats.PULSE.incrementAndGet();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new RelicNetworking.Pulse(player.getId(), slot, kind));
    }

    public static RelicView view(Evaluation eval, RelicInstance r) {
        RelicDefinition def = Relics.get(r.definition());
        if (def == null) return new RelicView(r, false, 0F, 1, 0, 0, List.of(), List.of());
        float quality = (float) RelicQuality.aggregate(def, r.rolls());
        int level = RelicProgression.level(def, r);
        RelicProgressionDef p = def.progression().orElse(null);
        int levelXp = p == null ? 0 : RelicProgression.xpToReach(p, level);
        int nextXp = p == null ? 0 : level >= p.maxLevel() ? levelXp : RelicProgression.xpToReach(p, level + 1);
        List<StatView> stats = new ArrayList<>();
        for (RelicStatDef s : def.stats()) {
            RelicMath.Breakdown b = eval.effective(def, r, s);
            // a vista leva o valor DEPOIS de cada camada (o Breakdown guarda os deltas)
            double v1 = b.intrinsic() + b.progression(), v2 = v1 + b.scaling(), v3 = v2 + b.conditional(), v4 = v3 + b.synergy();
            stats.add(new StatView(s.id(), (float) b.intrinsic(), (float) v1, (float) v2, (float) v3, (float) v4, (float) b.total(), b.clamped(),
                    (float) eval.nextLevel(def, r, s)));
        }
        long now = eval.player.level().getGameTime();
        RelicUnlock.Progress progress = eval.progress(def, r);
        List<AbilityView> abilities = new ArrayList<>();
        for (RelicAbilityDef a : def.abilities()) {
            int max = 0, charges = 0;
            long until = (long) r.stateOr(a.cooldownKey(), 0);
            if (a.chargesStat().isPresent()) {
                RelicStatDef cs = def.stat(a.chargesStat().get()).orElse(null);
                RelicStatDef cd = a.cooldownStat().flatMap(def::stat).orElse(null);
                max = cs == null ? 1 : Math.max(1, (int) Math.round(eval.effective(def, r, cs).total()));
                long period = cd == null ? 0 : RelicCooldowns.ticks(eval.effective(def, r, cd).total());
                RelicCooldowns.Charges c = RelicCooldowns.charges(r.state().get(a.chargesKey()), r.state().get(a.rechargeKey()), max, now, period);
                charges = c.current();
                until = c.nextAt();
            }
            RelicUnlock.Status lock = RelicUnlocks.status(def, a, progress);
            abilities.add(new AbilityView(a.id(), lock.unlocked(), RelicCondition.all(a.conditions(), eval.context(r)), until,
                    charges, max, (int) Math.round(r.stateOr(a.modeKey(), 0)), r.stateOr(a.toggleKey(), 0) > 0.5, lock.ordinal()));
        }
        int gate = 0;
        List<Integer> checks = List.of();
        if (p != null) {
            java.util.Set<String> specs = RelicProgression.specializations(def, r);
            RelicContext ctx = eval.context(r);
            gate = RelicProgression.closedGate(p, r.xp(), specs, g -> RelicCondition.all(g.conditions(), ctx))
                    .map(RelicProgressionDef.Gate::level).orElse(0);
            RelicSpecializationDef spec = p.specializations().orElse(null);
            if (spec != null) {
                List<String> chosen = spec.effective(r.specializations());
                checks = new ArrayList<>(spec.paths().size());
                for (RelicSpecializationDef.Path path : spec.paths()) checks.add(spec.check(p, chosen, path.id(), level).ordinal());
            }
        }
        return new RelicView(r, true, quality, level, levelXp, nextXp, stats, abilities, p == null ? 0 : p.maxLevel(), gate,
                RelicProgression.visualStage(def, r), checks);
    }

    public static void syncOwner(ServerPlayer player) {
        RelicSyncStats.LOADOUT.incrementAndGet();
        runtime(player).synergySynced = evaluate(player).synergy().statBonus();
        PacketDistributor.sendToPlayer(player, loadoutPayload(player));
    }

    /** O {@code LoadoutSync} completo do dono (tambem medido pelo {@code /respectcraft relic netstats}). */
    static RelicNetworking.LoadoutSync loadoutPayload(ServerPlayer player) {
        RelicLoadout l = get(player);
        Evaluation eval = evaluate(player);
        List<RelicView> storage = new ArrayList<>(l.storage.size());
        for (ItemStack s : l.storage) {
            RelicInstance r = RelicItems.instance(s);
            if (r != null) storage.add(view(eval, r));
        }
        List<Optional<RelicView>> equipped = equippedViews(eval, l);
        List<RelicView> pending = new ArrayList<>(l.pending.size());
        for (ItemStack s : l.pending) {
            RelicInstance r = RelicItems.instance(s);
            if (r != null) pending.add(view(eval, r));
        }
        return new RelicNetworking.LoadoutSync(storage, equipped, l.hiddenMask, capacity(), pending,
                l.visibility, l.conflict.ordinal());
    }

    static RelicNetworking.VisualSync visualOf(ServerPlayer player) {
        RelicLoadout l = get(player);
        List<RelicNetworking.VisualEntry> entries = new ArrayList<>();
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicInstance r = RelicItems.instance(l.equipped[k]);
            RelicDefinition def = r == null ? null : Relics.get(r.definition());
            // so o que o dono deixou visivel sai do servidor: os outros clientes nem sabem do resto
            if (def == null || !l.drawn(k) || def.visual().elements().isEmpty()) continue;
            entries.add(new RelicNetworking.VisualEntry(k, def.id(), r.cosmeticSeed(), (float) RelicQuality.aggregate(def, r.rolls()),
                    RelicProgression.visualStage(def, r)));
        }
        return new RelicNetworking.VisualSync(player.getId(), entries, l.conflict.ordinal());
    }

    public static void broadcastVisual(ServerPlayer player) {
        RelicSyncStats.VISUAL.incrementAndGet();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, visualOf(player));
    }

    // ------------------------------------------------------------------ ciclo de vida

    /** A ficha mudou (atributos): escala das reliquias muda junto. */
    public static void profileChanged(ServerPlayer player) {
        RelicLoadout l = get(player);
        if (l.equippedCount() == 0 && l.storage.isEmpty()) return;
        refreshModifiers(player);
        syncOwner(player);
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        RelicLoadout l = get(player);
        l.storage.replaceAll(RelicService::migrate);
        l.pending.replaceAll(RelicService::migrate);
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) l.equipped[k] = migrate(l.equipped[k]);
        Migration report = migrateLoadout(player);
        flushPending(l);
        // Acervo acima da capacidade (config reduzida): nada e apagado, so nao cabe mais nada ate liberar espaco.
        if (l.storage.size() > capacity()) {
            RespectCraft.LOGGER.info("Relic storage of {} holds {} relics (capacity {}); kept all", player.getGameProfile().getName(),
                    l.storage.size(), capacity());
        }
        if (report.changed()) {
            RespectCraft.LOGGER.info("Relic loadout of {} (format {} -> {}): {}", player.getGameProfile().getName(), l.loadedFormat,
                    RelicLoadout.FORMAT, report);
            if (report.fromInventory() > 0) player.displayClientMessage(Component.translatable("msg.respectcraft.relic.migrated_inventory",
                    report.fromInventory()), false);
            if (report.relocated() + report.reidentified() > 0) player.displayClientMessage(Component.translatable("msg.respectcraft.relic.migrated_slots",
                    report.relocated() + report.reidentified()), false);
        }
        l.revision++;
        refreshModifiers(player);
        syncOwner(player);
        broadcastVisual(player);
    }

    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshModifiers(player);
            syncOwner(player);
            broadcastVisual(player);
        }
    }

    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshModifiers(player);
            // fonte "dimension_entered": intervalo/tetos da fonte seguram o vai-e-volta pelo portal
            awardSource(player, RelicXpSources.DIMENSION_ENTERED, 1.0, null);
            syncOwner(player);
            broadcastVisual(player);
        }
    }

    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer target && get(target).equippedCount() > 0) {
            RelicSyncStats.VISUAL.incrementAndGet();
            PacketDistributor.sendToPlayer(viewer, visualOf(target));
        }
    }

    /**
     * Aquisicao direta (Etapa 4.18.0): copias novas do tipo direto no acervo exclusivo — o que nao couber vai para a fila
     * pendente persistida (nunca para o inventario comum nem para o chao). Devolve quantas entraram no cofre.
     */
    public static int giveNew(ServerPlayer player, RelicDefinition def, int count, String source) {
        ServerLevel level = player.serverLevel();
        int stored = 0;
        for (int k = 0; k < count; k++) {
            if (absorb(player, RelicAcquisition.create(level, def, source, player), source) == Placement.STORED) stored++;
        }
        changed(player, false);
        return stored;
    }

    // ------------------------------------------------------------------ Etapa 4.18.0: migracao e validacao

    /** Relatorio da migracao/validacao do login (log do servidor; mensagem ao jogador quando algo mudou de lugar). */
    public record Migration(boolean legacyFormat, int legacyEquipped, int fromInventory, int relocated, int reidentified, int pending) {
        public boolean changed() { return legacyFormat || fromInventory > 0 || relocated > 0 || reidentified > 0; }

        @Override
        public String toString() {
            return (legacyFormat ? legacyEquipped + " equipped kept in primary I-III; " : "") + fromInventory + " moved from the inventory, "
                    + relocated + " relocated (slot category), " + reidentified + " duplicate identities re-identified, " + pending + " pending";
        }
    }

    /**
     * No login: (1) identidades repetidas dentro do acervo ganham id novo (rolagens intactas); (2) equipada num slot que a
     * definicao nao permite mais vai para um slot livre permitido, senao para o acervo/fila (nunca apagada; tipo
     * desconhecido fica onde esta); (3) pilhas de reliquia no inventario comum (save da 4.17, comando {@code item}) vao
     * para o acervo exclusivo.
     */
    static Migration migrateLoadout(ServerPlayer player) {
        RelicLoadout l = get(player);
        boolean legacy = l.loadedFormat < RelicLoadout.FORMAT;
        int legacyEquipped = legacy ? l.equippedCount() : 0;
        // (1) identidade unica
        int reid = 0;
        Set<UUID> seen = new HashSet<>();
        List<ItemStack> all = new ArrayList<>();
        for (ItemStack s : l.equipped) if (!s.isEmpty()) all.add(s);
        all.addAll(l.storage);
        all.addAll(l.pending);
        for (ItemStack s : all) {
            RelicInstance r = RelicItems.instance(s);
            if (r == null) continue;
            if (!seen.add(r.instanceId())) {
                UUID fresh = UUID.randomUUID();
                RespectCraft.LOGGER.warn("Relic {} #{} of {} appeared twice in the relic vault; the second copy keeps its rolls as #{}",
                        r.definition(), r.instanceId(), player.getGameProfile().getName(), fresh);
                s.set(ModDataComponents.RELIC.get(), r.withInstanceId(fresh));
                seen.add(fresh);
                reid++;
            }
        }
        // (2) categoria permitida
        int relocated = 0;
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) {
            RelicInstance r = RelicItems.instance(l.equipped[k]);
            RelicDefinition def = r == null ? null : Relics.get(r.definition());
            if (def == null || def.allows(RelicSlotCategory.of(k))) continue;
            ItemStack stack = l.equipped[k];
            l.equipped[k] = ItemStack.EMPTY;
            List<RelicRules.Equipped> now = equipped(l);
            int target = -1;
            for (RelicSlotCategory c : def.slots()) {
                int free = RelicRules.firstFree(c, now);
                if (free >= 0 && RelicRules.canEquip(def, r, free, now, true).ok()) {
                    target = free;
                    break;
                }
            }
            if (target >= 0) l.equipped[target] = stack;
            else putAway(l, stack);
            l.hiddenMask &= ~(1 << k);
            relocated++;
            RespectCraft.LOGGER.info("Relic {} #{} of {} is not allowed in slot {} any more: {}", def.id(), r.shortId(),
                    player.getGameProfile().getName(), RelicSlotCategory.label(k), target >= 0 ? "moved to slot " + RelicSlotCategory.label(target) : "stored");
        }
        // (3) inventario comum -> acervo exclusivo
        int fromInventory = 0;
        var inv = player.getInventory();
        for (int k = 0; k < inv.getContainerSize(); k++) {
            ItemStack stack = inv.getItem(k);
            if (!RelicItems.isRelic(stack)) continue;
            int count = stack.getCount();
            if (absorb(player, stack, "migration") == Placement.REJECTED) continue;
            inv.setItem(k, ItemStack.EMPTY);
            fromInventory += count;
        }
        return new Migration(legacy, legacyEquipped, fromInventory, relocated, reid, l.pending.size());
    }
}
