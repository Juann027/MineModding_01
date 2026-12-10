package com.respectcraft.relic;

import com.respectcraft.network.RelicClientCache;
import com.respectcraft.network.RelicNetworking;
import com.respectcraft.status.StatusCategory;
import com.respectcraft.status.StatusContext;
import com.respectcraft.status.StatusEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Body &amp; Status das reliquias EQUIPADAS (Etapa 4.17): uma linha por reliquia (passivas), com os valores efetivos
 * calculados pelo proprio {@link RelicService} (os mesmos que a jogabilidade usa) e o estado das habilidades. Guardadas
 * nunca aparecem (nao tem efeito). No cliente le o cache sincronizado; no servidor ({@code /respectcraft status}) avalia
 * o acervo do jogador. Nao calcula nada por conta propria.
 */
public final class RelicStatusProvider {
    private RelicStatusProvider() {}

    public static void collect(StatusContext ctx, List<StatusEntry> out) {
        if (ctx.entity() == null) return;
        // posicional: indice = slot plano 0..7 (null = vazio), para o rotulo "Primary I" / "Secondary iv"
        List<RelicNetworking.RelicView> views = new ArrayList<>();
        if (ctx.clientSide()) {
            RelicNetworking.LoadoutSync l = RelicClientCache.loadout();
            if (l == null) return;
            for (Optional<RelicNetworking.RelicView> v : l.equipped()) views.add(v.orElse(null));
        } else if (ctx.entity() instanceof ServerPlayer player) {
            RelicService.Evaluation eval = RelicService.evaluate(player);
            for (ItemStack s : RelicService.get(player).equipped) {
                RelicInstance r = RelicItems.instance(s);
                views.add(r == null ? null : RelicService.view(eval, r));
            }
        }
        for (int slot = 0; slot < views.size(); slot++) {
            RelicNetworking.RelicView v = views.get(slot);
            if (v == null) continue;
            RelicSlotCategory cat = RelicSlotCategory.of(slot);
            Component where = cat == null ? Component.literal("#" + (slot + 1))
                    : Component.translatable("gui.respectcraft.holo.relics.in_slot_named", Component.translatable(cat.translationKey()), RelicSlotCategory.label(slot));
            RelicDefinition def = Relics.get(v.instance().definition());
            if (def == null || !v.known()) continue;
            List<Component> details = new ArrayList<>();
            // Etapa 4.18.1: progresso da copia (nivel, patente, especializacoes) — os valores abaixo ja o incluem
            def.progression().ifPresent(p -> {
                net.minecraft.network.chat.MutableComponent line = Component.translatable("gui.respectcraft.holo.relics.level_of", v.level(), p.maxLevel());
                RelicProgression.rank(p, v.level()).ifPresent(r -> line.append(" · ").append(RelicProgressText.rank(r)));
                for (String sp : RelicProgression.specializations(def, v.instance())) line.append(" · ").append(RelicProgressText.spec(def, sp));
                details.add(line.withStyle(ChatFormatting.GRAY));
            });
            for (RelicStatDef stat : def.stats()) {
                RelicNetworking.StatView sv = v.stat(stat.id());
                if (sv == null) continue;
                details.add(Component.translatable(stat.translationKey()).append(": " + RelicItem.format(stat, sv.total())));
            }
            boolean conditional = false;
            for (RelicAbilityDef a : def.abilities()) {
                RelicNetworking.AbilityView av = v.ability(a.id());
                boolean on = av == null || (av.unlocked() && av.conditionsMet());
                conditional |= !a.conditions().isEmpty();
                details.add(Component.translatable(def.abilityKey(a.id())).append(" · ")
                        .append(Component.translatable("gui.respectcraft.holo.relics.activation." + a.activation().name().toLowerCase(java.util.Locale.ROOT)))
                        .withStyle(on ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
            }
            if (!def.design().implemented()) details.add(Component.translatable("gui.respectcraft.holo.relics.design_note." + def.design().status())
                    .withStyle(ChatFormatting.DARK_GRAY));
            Component value = def.abilities().isEmpty() ? Component.empty() : Component.translatable(def.abilityKey(def.abilities().get(0).id()));
            out.add(new StatusEntry(StatusCategory.PASSIVE, "relics", Component.translatable(def.translationKey()), value,
                    Component.translatable("gui.respectcraft.status.source.relic", where), def.rarity().color() | 0xFF000000,
                    StatusEntry.NO_DURATION, false, conditional, details));
        }
    }
}
