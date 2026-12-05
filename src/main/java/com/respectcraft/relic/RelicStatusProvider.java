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
        List<RelicNetworking.RelicView> views = new ArrayList<>();
        if (ctx.clientSide()) {
            RelicNetworking.LoadoutSync l = RelicClientCache.loadout();
            if (l == null) return;
            for (Optional<RelicNetworking.RelicView> v : l.equipped()) v.ifPresent(views::add);
        } else if (ctx.entity() instanceof ServerPlayer player) {
            RelicService.Evaluation eval = RelicService.evaluate(player);
            for (ItemStack s : RelicService.get(player).equipped) {
                RelicInstance r = RelicItems.instance(s);
                if (r != null) views.add(RelicService.view(eval, r));
            }
        }
        int slot = 0;
        for (RelicNetworking.RelicView v : views) {
            slot++;
            RelicDefinition def = Relics.get(v.instance().definition());
            if (def == null || !v.known()) continue;
            List<Component> details = new ArrayList<>();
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
                    Component.translatable("gui.respectcraft.status.source.relic", slot), def.rarity().color() | 0xFF000000,
                    StatusEntry.NO_DURATION, false, conditional, details));
        }
    }
}
