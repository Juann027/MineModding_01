package com.respectcraft.client.holo;

import com.respectcraft.client.ui.Ui;
import com.respectcraft.consumable.ConsumableEffect;
import com.respectcraft.network.ProfileClientCache;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.Element;
import com.respectcraft.profile.ElementLoadout;
import com.respectcraft.profile.ElementSlot;
import com.respectcraft.profile.ElementSlotState;
import com.respectcraft.profile.Elements;
import com.respectcraft.status.StatusCategory;
import com.respectcraft.status.StatusContext;
import com.respectcraft.status.StatusEntry;
import com.respectcraft.status.StatusProviders;
import com.respectcraft.status.StatusRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Secao 03 "Body & Status" (Etapa 4.16.1): painel RPG com o estado mecanico atual do personagem, em quatro blocos —
 * Resistances, Immunities & Absorption, Passive Effects e Temporary Effects. Nada e calculado aqui: as linhas vem de
 * {@link StatusProviders} (passivas efetivas pelos mesmos calculos do {@code PassiveService}, modificadores pela lista
 * do {@code SkillService}, atributos e efeitos vanilla do jogador, consumiveis do cache), com a precedencia de
 * mitigacao de {@link StatusRules}. Funciona com os dois espacos elementais e com provedores de addons. A Emocao
 * (orbe, medidor) saiu nesta etapa.
 */
final class BodyView extends HoloView {
    private static final float ROW_H = 24F;

    BodyView(HoloMenu menu) { super(menu, HoloCharacterScreen.Section.BODY); }

    /** Contexto do jogador local (ficha sincronizada, jogador, consumiveis do cache). */
    static StatusContext context() {
        List<StatusContext.Pending> pending = new ArrayList<>();
        for (Map.Entry<ConsumableEffect, Integer> e : ProfileClientCache.activeEffects()) {
            pending.add(new StatusContext.Pending(e.getKey(), e.getValue()));
        }
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return new StatusContext(ProfileClientCache.profile(), player, pending);
    }

    /** Linhas de status do jogador local (mesmo caminho do painel e do resumo da Overview). */
    static List<StatusEntry> entries() { return StatusProviders.collect(context()); }

    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) {
        CharacterProfile p = ProfileClientCache.profile();
        List<StatusEntry> all = entries();
        float x = 10F, iw = w - 20F, y = 3F;
        int i = 1;

        // ---- espacos elementais (o primario sempre; o secundario so liberado)
        c.stage(since, i++);
        y = loadout(c, p, x, y, iw);

        for (StatusCategory.Section section : StatusCategory.Section.values()) {
            List<StatusEntry> rows = new ArrayList<>();
            for (StatusEntry e : all) if (e.category().section() == section) rows.add(e);
            c.stage(since, i++);
            c.divider(x, y, iw, accent());
            y += 5F;
            c.caption(tr(section.translationKey()), x, y + 1F, c.muted());
            String count = String.valueOf(rows.size());
            c.textRight(count, x + iw, y + 1F, rows.isEmpty() ? c.dim() : HoloStyle.GOLD, false);
            y += 12F;
            if (rows.isEmpty()) {
                c.text(Ui.fit(c.font, tr("gui.respectcraft.status.none." + section.id()), (int) iw), x + 4F, y, c.dim(), false);
                y += 13F;
                continue;
            }
            for (StatusEntry e : rows) {
                c.stage(since, i);
                y = row(c, e, x, y, iw) + 3F;
            }
            i++;
            y += 2F;
        }
        return y + 2F;
    }

    /** Linha com os Elements equipados por espaco. Devolve o proximo y. */
    private float loadout(HoloCanvas c, CharacterProfile p, float x, float y, float w) {
        ElementLoadout l = p.elemental();
        List<ElementSlot> slots = new ArrayList<>();
        slots.add(ElementSlot.PRIMARY);
        if (l.available(ElementSlot.SECONDARY)) slots.add(ElementSlot.SECONDARY);
        float cellW = (w - (slots.size() - 1) * 6F) / slots.size();
        for (int k = 0; k < slots.size(); k++) {
            ElementSlot slot = slots.get(k);
            ElementSlotState state = l.slot(slot);
            Element element = state.isEmpty() ? null : Elements.get(state.element());
            if (slot == ElementSlot.PRIMARY && element == null && p.born()) element = p.elementOrNull();
            float cx = x + k * (cellW + 6F);
            int col = element == null ? HoloStyle.PLAQUE : element.color();
            c.card(com.respectcraft.ui.HoloSilhouette.Kind.VESSEL, cx, y, cellW, 22F, Ui.alpha(col, 0.10F), Ui.alpha(col, 0.02F),
                    Ui.alpha(col, 0.35F), Ui.alpha(col, 0.9F));
            String label = tr(slot.translationKey());
            float off = element != null && ArcaneDraw.emblem(c, element, cx + 4F, y + 3F, 16F, 1F) ? 18F : 0F;
            c.text(Ui.fit(c.font, label, (int) (cellW * 0.45F - off)), cx + 6F + off, y + 7F, c.muted(), false);
            String name = element == null ? "--" : tr(element.translationKey());
            c.textRight(Ui.fit(c.font, name, (int) (cellW * 0.5F)), cx + cellW - 6F, y + 7F, element == null ? c.dim() : col, false);
            if (c.over(cx, y, cellW, 22F)) c.tooltip(List.of(Component.literal(label).withStyle(ChatFormatting.BOLD),
                    Component.translatable("gui.respectcraft.status.slot.desc").withStyle(ChatFormatting.GRAY)));
        }
        return y + 28F;
    }

    private static String kitIcon(StatusEntry e) {
        if (e.harmful()) return "warning";
        return switch (e.category()) {
            case RESISTANCE, DEFENSE -> "shield";
            case IMMUNITY -> "lock";
            case ABSORPTION -> "heart";
            case PASSIVE -> "passive";
            case MODIFIER -> "level";
            case TEMPORARY -> "hourglass";
        };
    }

    /** Um cartao: barra de cor, rotulo, valor a direita e a fonte embaixo; dica com os detalhes. Devolve o proximo y. */
    private float row(HoloCanvas c, StatusEntry e, float x, float y, float w) {
        boolean hot = c.over(x, y, w, ROW_H);
        String hoverKey = "st." + e.category() + "." + e.group() + "." + e.label().getString();
        float hk = c.hoverAnim(hoverKey, hot);
        int col = e.harmful() ? HoloStyle.RED : e.color();
        c.card(com.respectcraft.ui.HoloSilhouette.Kind.VESSEL, x, y, w, ROW_H, Ui.alpha(col, 0.08F + 0.06F * hk), Ui.alpha(col, 0.02F),
                Ui.alpha(col, 0.25F + 0.4F * hk), Ui.alpha(col, 0.85F));
        c.fill(x + 3F, y + 4F, 2F, ROW_H - 8F, Ui.alpha(col, 0.9F));

        String value = e.value().getString();
        if (e.ticksLeft() != StatusEntry.NO_DURATION) value = StatusRules.duration(e.ticksLeft());
        float valueW = value.isEmpty() ? 0F : c.measure(HoloCanvas.Type.MONO, value, 1.15F);
        String label = e.label().getString() + (e.conditional() ? " *" : "");
        // Etapa 4.17.1: icone do kit pela categoria da linha (sem o kit, so a barra de cor)
        float lx = x + 9F;
        if (ArcaneDraw.on() && w >= 140F && ArcaneDraw.icon(c, kitIcon(e), x + 8F, y + 4F, 16F, 0.9F)) lx = x + 27F;
        c.text(Ui.fit(c.font, label, (int) (w - valueW - 20F - (lx - x - 9F))), lx, y + 4F, c.text(), false);
        if (!value.isEmpty()) c.type(HoloCanvas.Type.MONO, value, x + w - 6F - valueW, y + 4F, 1.15F, col);
        String source = e.source().getString();
        if (!source.isEmpty()) c.text(Ui.fit(c.font, source, (int) (w - 16F - (lx - x - 9F))), lx, y + 14F, c.dim(), false);
        if (hot) c.tooltip(tooltip(e));
        return y + ROW_H;
    }

    static List<Component> tooltip(StatusEntry e) {
        List<Component> lines = new ArrayList<>();
        lines.add(e.label().copy().withStyle(ChatFormatting.BOLD));
        String value = e.ticksLeft() == StatusEntry.NO_DURATION ? e.value().getString() : StatusRules.duration(e.ticksLeft());
        if (!value.isEmpty()) lines.add(Component.literal(value).withStyle(e.harmful() ? ChatFormatting.RED : ChatFormatting.GOLD));
        if (!e.source().getString().isEmpty()) lines.add(e.source().copy().withStyle(ChatFormatting.GRAY));
        for (Component d : e.details()) lines.add(d.copy().withStyle(ChatFormatting.GRAY));
        if (e.conditional()) lines.add(Component.translatable("gui.respectcraft.status.conditional").withStyle(ChatFormatting.DARK_AQUA));
        return lines;
    }
}
