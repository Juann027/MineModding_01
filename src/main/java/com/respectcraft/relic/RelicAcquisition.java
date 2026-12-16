package com.respectcraft.relic;

import com.respectcraft.RespectCraft;
import com.respectcraft.registry.ModDataComponents;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

/**
 * API de aquisicao (Etapa 4.14), so servidor. Duas etapas separadas: (1) escolher o TIPO num pool com pesos
 * ({@link #pick}) e (2) gerar a COPIA com rolagens novas ({@link #create}). Fontes futuras (estruturas, masmorras,
 * chefes, drops, exploracao de dimensoes, eventos, missoes, NPCs, conquistas) chamam {@link #create}, ou usam a funcao de
 * loot {@code respectcraft:roll_relic} (tabelas de loot, inclusive as de estruturas geradas pelo WorldForge, sem o
 * WorldForge ser dependencia), ou o componente {@code respectcraft:relic_template}. Toda copia criada anuncia
 * {@link Created} (para avisos, conquistas e progressao futuros; ninguem concede nada por ela hoje).
 *
 * <p>Nenhuma reliquia de prototipo e distribuida no jogo de sobrevivencia: as tres de desenvolvimento sao
 * {@code dev_only} e so saem por comando ({@code /respectcraft relic give}).
 */
public final class RelicAcquisition {
    private RelicAcquisition() {}

    /** Uma copia nova foi gerada (servidor). Informativo. */
    public static final class Created extends Event {
        private final ServerLevel level;
        private final RelicDefinition definition;
        private final RelicInstance instance;
        private final Player finder;

        public Created(ServerLevel level, RelicDefinition definition, RelicInstance instance, Player finder) {
            this.level = level;
            this.definition = definition;
            this.instance = instance;
            this.finder = finder;
        }

        public ServerLevel level() { return level; }
        public RelicDefinition definition() { return definition; }
        public RelicInstance instance() { return instance; }
        /** Quem achou, se houver. */
        public Player finder() { return finder; }
    }

    /** Gera uma copia nova (rolagens permanentes, origem, sementes) como pilha. */
    public static ItemStack create(ServerLevel level, RelicDefinition def, String source, Player finder) {
        RelicInstance instance = RelicRng.generate(def, RelicRng.newSource(), new RelicInstance.Acquisition(source,
                level.getGameTime(), finder == null ? "" : finder.getGameProfile().getName()));
        NeoForge.EVENT_BUS.post(new Created(level, def, instance, finder));
        return RelicItems.stack(instance);
    }

    /**
     * Escolhe um tipo num pool pelo peso. {@code allowDevOnly = false} (padrao das fontes de jogo) ignora reliquias de
     * desenvolvimento. Vazio se o pool nao tiver nenhum tipo elegivel.
     */
    /** Etapa 4.18.4: o pool tem algum tipo elegivel (validacao de recompensas no carregamento, sem sortear). */
    public static boolean hasEligible(ResourceLocation pool, boolean allowDevOnly) {
        for (RelicDefinition def : Relics.all()) {
            if (def.acquisition().devOnly() && !allowDevOnly) continue;
            if (def.acquisition().weightIn(pool) > 0) return true;
        }
        return false;
    }

    public static Optional<RelicDefinition> pick(ResourceLocation pool, RandomSource random, boolean allowDevOnly) {
        List<RelicDefinition> candidates = new ArrayList<>();
        int total = 0;
        for (RelicDefinition def : Relics.all()) {
            if (def.acquisition().devOnly() && !allowDevOnly) continue;
            int w = def.acquisition().weightIn(pool);
            if (w <= 0) continue;
            candidates.add(def);
            total += w;
        }
        if (total <= 0) return Optional.empty();
        int roll = random.nextInt(total);
        for (RelicDefinition def : candidates) {
            roll -= def.acquisition().weightIn(pool);
            if (roll < 0) return Optional.of(def);
        }
        return Optional.empty();
    }

    /**
     * Etapa 4.18.4: entrega uma copia NOVA (rolagens, sementes e origem proprias) direto no acervo exclusivo do jogador
     * (cofre, senao fila pendente: nunca apaga, nunca cai no chao). Ponto unico das fontes de recompensa (missoes,
     * regras {@code relic_reward} de chefe/exploracao, comandos). Duplicata = outra copia independente (as regras de
     * empilhamento e as sinergias decidem o que ela vale equipada). {@code source} vai para a origem da copia.
     */
    public static RelicService.Placement grant(net.minecraft.server.level.ServerPlayer player, RelicDefinition def, String source) {
        ItemStack stack = create(player.serverLevel(), def, source, player);
        RelicService.Placement where = RelicService.absorb(player, stack, source);
        if (where == RelicService.Placement.REJECTED) return where;
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(where == RelicService.Placement.STORED
                ? "msg.respectcraft.relic.absorbed" : "msg.respectcraft.relic.absorbed_pending",
                net.minecraft.network.chat.Component.translatable(def.translationKey())), true);
        RelicService.changed(player, false);
        RespectCraft.LOGGER.info("Relic {} granted to {} ({}): {}", def.id(), player.getGameProfile().getName(), source, where);
        return where;
    }

    /** Etapa 4.18.4: sorteia um tipo no pool ({@link #pick}) e entrega ({@link #grant}); vazio = pool sem tipo elegivel. */
    public static Optional<RelicDefinition> grantFromPool(net.minecraft.server.level.ServerPlayer player, ResourceLocation pool,
                                                          boolean allowDevOnly, String source) {
        Optional<RelicDefinition> def = pick(pool, player.getRandom(), allowDevOnly);
        def.ifPresent(d -> grant(player, d, source));
        return def;
    }

    /** Gera, no lugar, a copia de uma pilha {@code relic_template}. Devolve se gerou. */
    public static boolean rollTemplate(ServerLevel level, ItemStack stack, Player finder, String source) {
        ResourceLocation template = stack.get(ModDataComponents.RELIC_TEMPLATE.get());
        if (template == null || stack.has(ModDataComponents.RELIC.get())) return false;
        RelicDefinition def = Relics.get(template);
        if (def == null) {
            RespectCraft.LOGGER.warn("Relic template {} has no definition; left as is", template);
            return false;
        }
        ItemStack fresh = create(level, def, source, finder);
        stack.set(ModDataComponents.RELIC.get(), fresh.get(ModDataComponents.RELIC.get()));
        stack.remove(ModDataComponents.RELIC_TEMPLATE.get());
        return true;
    }
}
