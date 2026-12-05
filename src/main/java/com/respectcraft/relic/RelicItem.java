package com.respectcraft.relic;

import com.respectcraft.registry.ModDataComponents;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Item unico de todas as reliquias (Etapa 4.14): nome, dicas, icone e cor vem da copia/definicao no Data Component,
 * entao reliquias novas nao registram itens. Nao empilha, nao queima. Uma pilha so com {@code relic_template} vira copia
 * de verdade no servidor quando passa pelo inventario de um jogador ({@link #inventoryTick}).
 *
 * <p>Etapa 4.18.0 (acervo exclusivo): a pilha no mundo (chao, bau, loot) e so a representacao fisica da descoberta. Ao
 * entrar no inventario de um jogador ela vai para o acervo do menu K no mesmo tick (cofre, ou fila pendente com o cofre
 * cheio — nunca apagada), entao reliquias nao ocupam slots comuns como armazenamento permanente.
 */
public final class RelicItem extends Item {
    public RelicItem(Properties properties) { super(properties); }

    @Override
    public Component getName(ItemStack stack) {
        RelicDefinition def = RelicItems.definition(stack);
        if (def == null) return Component.translatable("item.respectcraft.relic.unknown");
        return Component.translatable(def.translationKey()).withStyle(s -> s.withColor(def.rarity().color() & 0xFFFFFF));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(level instanceof ServerLevel server) || !(entity instanceof ServerPlayer player) || stack.isEmpty()) return;
        if (!stack.has(ModDataComponents.RELIC.get()) && stack.has(ModDataComponents.RELIC_TEMPLATE.get())) {
            RelicAcquisition.rollTemplate(server, stack, player, "template");
        }
        if (stack.has(ModDataComponents.RELIC.get()) && !player.isSpectator()) RelicService.absorbFromInventory(player, stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        RelicInstance r = RelicItems.instance(stack);
        RelicDefinition def = RelicItems.definition(stack);
        if (def == null) {
            lines.add(Component.translatable("item.respectcraft.relic.unknown.desc").withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Component.translatable(def.rarity().translationKey()).withStyle(s -> s.withColor(def.rarity().color() & 0xFFFFFF))
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("relic.respectcraft.class." + def.classification()).withStyle(ChatFormatting.GRAY)));
        lines.add(equipLine(def).withStyle(ChatFormatting.DARK_AQUA));
        if (r == null) {
            lines.add(Component.translatable("item.respectcraft.relic.unrolled").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            return;
        }
        if (!r.origin().isEmpty()) {
            lines.add(Component.translatable(def.origin().label()).withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(" #" + r.origin()).withStyle(ChatFormatting.LIGHT_PURPLE)));
        }
        double quality = RelicQuality.aggregate(def, r.rolls());
        RelicQuality.Band band = RelicQuality.band(def.qualityBands(), quality);
        lines.add(Component.translatable("relic.respectcraft.tooltip.quality", Component.translatable(band.translationKey()),
                RelicQuality.percent(quality)).withStyle(s -> s.withColor(band.color() & 0xFFFFFF)));
        def.progression().ifPresent(p -> lines.add(Component.translatable("relic.respectcraft.tooltip.level",
                RelicProgression.level(p, r.xp()), p.maxLevel()).withStyle(ChatFormatting.GOLD)));
        for (RelicStatDef s : def.stats()) {
            RelicInstance.Roll roll = r.rolls().get(s.id());
            if (roll == null) continue;
            lines.add(Component.literal(" ").append(Component.translatable(s.translationKey())).append(": ")
                    .append(Component.literal(format(s, roll.value()))).withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal(s.fixed() ? "" : "  (" + RelicQuality.percent(roll.q()) + "%)").withStyle(ChatFormatting.DARK_GRAY)));
        }
        if (r.favorite()) lines.add(Component.translatable("relic.respectcraft.tooltip.favorite").withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable("relic.respectcraft.tooltip.hint").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    /** Classificacao + elegibilidade (Etapa 4.18.0): "Complete relic · Primary / Secondary", "Crafting material · Not equippable". */
    public static net.minecraft.network.chat.MutableComponent equipLine(RelicDefinition def) {
        net.minecraft.network.chat.MutableComponent line = Component.translatable(def.kind().translationKey()).append(" · ");
        if (!def.equippable()) return line.append(Component.translatable("relic.respectcraft.slot.none"));
        for (int i = 0; i < def.slots().size(); i++) {
            if (i > 0) line.append(" / ");
            line.append(Component.translatable(def.slots().get(i).translationKey()));
        }
        return line;
    }

    /** Valor de um stat como texto ("3", "4.5 s", "25%"). */
    public static String format(RelicStatDef stat, double value) {
        String unit = stat.unit();
        if (unit.equals("%")) return trim(value * 100) + "%";
        String n = stat.numeric() == RelicStatDef.Numeric.INTEGER ? String.valueOf(Math.round(value)) : trim(value);
        return unit.isEmpty() ? n : n + " " + unit;
    }

    private static String trim(double v) {
        String s = String.format(Locale.ROOT, Math.abs(v) >= 10 ? "%.1f" : "%.2f", v);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1);
        return s;
    }
}
