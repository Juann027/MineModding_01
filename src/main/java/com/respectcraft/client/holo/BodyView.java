package com.respectcraft.client.holo;

import com.respectcraft.client.ui.Ui;
import com.respectcraft.needs.Need;
import com.respectcraft.needs.NeedEffectDef;
import com.respectcraft.needs.Needs;
import com.respectcraft.needs.NeedsRules;
import com.respectcraft.network.ProfileClientCache;
import com.respectcraft.profile.CharacterProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * Secao 03 "Body & Traits": as necessidades ativas (hoje so a Emocao) com o mesmo limite
 * critico do servidor, os efeitos de consumiveis em andamento e o traco de nascimento com polaridade,
 * classificacao, elegibilidade, descricao e situacao do efeito. Hidratacao e Energia (legadas) nao aparecem.
 */
final class BodyView extends HoloView {
    private final float[] shown = new float[Need.ACTIVE.length];
    private boolean primed;

    BodyView(HoloMenu menu) { super(menu, HoloCharacterScreen.Section.BODY); }

    /** Mesmo limite usado pelo servidor nos avisos e efeitos (e pelo painel do inventario). */
    static boolean critical(Need need, int raw) {
        return NeedsRules.critical(need, raw);
    }

    static List<Component> needTooltip(Need need, Needs needs) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("need.respectcraft." + need.id()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
        lines.add(Component.literal(needs.percent(need) + "%").withStyle(ChatFormatting.GRAY));
        String desc = "need.respectcraft." + need.id() + ".desc";
        if (Language.getInstance().has(desc)) lines.add(Component.translatable(desc).withStyle(ChatFormatting.GRAY));
        if (critical(need, needs.get(need))) {
            lines.add(Component.translatable("need.respectcraft." + need.id() + ".critical").withStyle(ChatFormatting.RED));
        }
        for (Map.Entry<NeedEffectDef, Integer> e : ProfileClientCache.activeEffects()) {
            NeedEffectDef def = e.getKey();
            if (def.gradual().get(need) != 0 || def.delayed().get(need) != 0) {
                lines.add(Component.translatable("gui.respectcraft.needs.effect_line",
                        Component.translatable("item.respectcraft." + def.id()), e.getValue()).withStyle(ChatFormatting.GREEN));
            }
        }
        return lines;
    }

    @Override
    void onEnter() {
        super.onEnter();
        primed = false;
    }

    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) {
        CharacterProfile p = ProfileClientCache.profile();
        Needs n = ProfileClientCache.needs();
        float x = 10F, iw = w - 20F, y = 3F;
        int i = 1;
        c.stage(since, i++);
        c.caption(tr("gui.respectcraft.hub.needs"), x, y + 1F, c.muted());
        y += 12F;

        // ---- quatro medidores (2 colunas; 1 coluna se o painel for estreito)
        boolean two = iw >= 160F;
        float cardW = two ? (iw - 6F) / 2F : iw;
        float cardH = 32F;
        for (int k = 0; k < Need.ACTIVE.length; k++) {
            Need need = Need.ACTIVE[k];
            float target = n.get(need) / (float) Needs.MAX;
            if (!primed) shown[k] = 0F;
            shown[k] = HoloConfig.reducedMotion() ? target : HoloAnim.approach(shown[k], target, 7F, c.dt);
            c.stage(since, i + k);
            float cx = two ? x + (k % 2) * (cardW + 6F) : x;
            float cy = two ? y + (k / 2) * (cardH + 5F) : y + k * (cardH + 4F);
            boolean critical = critical(need, n.get(need));
            boolean hot = c.over(cx, cy, cardW, cardH);
            float hk = c.hoverAnim("need." + need.id(), hot);
            // cartao em vaso (Etapa 4.15.1): entalhe no alto, base recolhida
            c.card(com.respectcraft.ui.HoloSilhouette.Kind.VESSEL, cx, cy, cardW, cardH, Ui.alpha(need.color(), 0.10F + 0.06F * hk), Ui.alpha(need.color(), 0.02F),
                    Ui.alpha(critical ? HoloStyle.RED : need.color(), 0.3F + 0.4F * hk), Ui.alpha(need.color(), 0.9F));
            String name = tr("need.respectcraft." + need.id());
            String pct = n.percent(need) + "%";
            float pctW = c.measure(HoloCanvas.Type.MONO, pct, 1.35F);
            c.text(Ui.fit(c.font, name, (int) (cardW - pctW - 14)), cx + 6F, cy + 5F, critical ? HoloStyle.RED : c.text(), false);
            c.type(HoloCanvas.Type.MONO, pct, cx + cardW - 5F - pctW, cy + 5F, 1.35F, critical ? HoloStyle.RED : need.color());
            c.bar(cx + 6F, cy + 20F, cardW - 12F, 5F, shown[k], need.color(), 12, critical);
            if (critical) c.text("!", cx + cardW - 9F, cy + 19F, HoloStyle.RED, true);
            if (hot) c.tooltip(needTooltip(need, n));
        }
        primed = true;
        i += Need.ACTIVE.length;
        y += two ? 2 * (cardH + 5F) : Need.ACTIVE.length * (cardH + 4F);

        // ---- efeitos de consumiveis em andamento
        List<Map.Entry<NeedEffectDef, Integer>> effects = ProfileClientCache.activeEffects();
        c.stage(since, i++);
        c.text(tr("gui.respectcraft.needs.effects", effects.size()), x, y, effects.isEmpty() ? c.dim() : HoloStyle.GREEN, false);
        y += 11F;
        for (Map.Entry<NeedEffectDef, Integer> e : effects) {
            String line = tr("gui.respectcraft.needs.effect_line", tr("item.respectcraft." + e.getKey().id()), e.getValue());
            c.text(Ui.fit(c.font, line, (int) (iw - 8)), x + 6F, y, c.muted(), false);
            if (c.over(x, y - 1, iw, 10)) c.tooltip(List.of(Component.translatable("item.respectcraft." + e.getKey().id()).withStyle(ChatFormatting.BOLD),
                    Component.translatable("effect.respectcraft.need." + e.getKey().id() + ".desc").withStyle(ChatFormatting.GRAY)));
            y += 10F;
        }
        y += 4F;

        return y;
    }
}
