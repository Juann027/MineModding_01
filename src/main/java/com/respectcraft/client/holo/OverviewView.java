package com.respectcraft.client.holo;

import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.ProfileClientCache;
import com.respectcraft.profile.BirthOrigin;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.Element;
import com.respectcraft.skill.SkillDef;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Secao 01, a de entrada: identidade (Element e raridade, ou origem legada), os seis atributos, pontos de
 * habilidade e um resumo do estado mecanico (as primeiras linhas da secao Body & Status, Etapa 4.16.1). Os numeros sao exatos desde o
 * primeiro quadro; so as barras crescem na revelacao.
 */
final class OverviewView extends HoloView {
    OverviewView(HoloMenu menu) { super(menu, HoloCharacterScreen.Section.OVERVIEW); }

    @Override
    float headerRight(HoloCanvas c, float w) {
        CharacterProfile p = ProfileClientCache.profile();
        String pts = tr("gui.respectcraft.hub.points", p.skillPoints());
        float pw = c.font.width(pts) + 10F;
        c.pill(pts, w - 10F - pw, 7F, p.skillPoints() > 0 ? HoloStyle.GOLD : HoloStyle.PLAQUE);
        return w - 14F - pw;
    }

    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) {
        CharacterProfile p = ProfileClientCache.profile();
        float x = 10F, iw = w - 20F, y = 3F;
        int i = 1;

        // ---- identidade
        c.stage(since, i++);
        Element sp = p.elementOrNull();
        BirthOrigin origin = p.originOrNull();
        if (sp != null) {
            int col = sp.rarity().color();
            String rarity = tr(sp.rarity().translationKey());
            float pillW = c.font.width(rarity) + 12F;
            c.caption(tr("gui.respectcraft.element"), x, y + 2F, c.muted());
            ArcaneDraw.rarityBadge(c, sp.rarity(), rarity, x + iw - pillW, y, false);
            y += 14F;
            String name = tr(sp.translationKey());
            // emblema 32 do Element ao lado do nome (kit de onboarding; sem ele, a gema procedural)
            float ex = 26F;
            float size = c.fitSize(HoloCanvas.Type.DISPLAY, name, 1.05F, 0.6F, iw - ex);
            c.glow(x + 12F, y + 6F, 26F, Ui.alpha(ArcaneDraw.elementAccent(sp), 0.25F));
            ArcaneDraw.emblemOrGem(c, sp, x, y - 6F, 22F, 1F);
            c.type(HoloCanvas.Type.DISPLAY, name, x + ex, y, size, col);
            float nameH = HoloCanvas.capHeight(HoloCanvas.Type.DISPLAY, size) + 4F;
            if (c.over(x, y - 2, iw, nameH + 22)) c.tooltip(List.of(
                    Component.literal(name).withStyle(s -> s.withColor(col & 0xFFFFFF).withBold(true)),
                    Component.literal(rarity).withStyle(ChatFormatting.GRAY),
                    Component.translatable(sp.translationKey() + ".desc").withStyle(ChatFormatting.GRAY)));
            y += nameH + 2F;
            c.stage(since, i++);
            y += c.wrap(Component.translatable(sp.translationKey() + ".desc"), x, y, iw, 2, c.muted()) + 4F;
        } else if (p.born() && origin != null) {
            c.caption(tr("gui.respectcraft.origin"), x, y + 2F, c.muted());
            y += 13F;
            c.icon(SkillDef.iconTexture(origin.icon()), x, y - 1F, 12F, 1F);
            c.text(tr("origin.respectcraft." + origin.id()), x + 16F, y + 1F, origin.color(), true);
            y += 13F;
            y += c.wrap(Component.translatable("gui.respectcraft.element.legacy_origin"), x, y, iw, 2, c.dim()) + 4F;
        } else {
            c.caption(tr("gui.respectcraft.element"), x, y + 2F, c.muted());
            y += 13F;
            y += c.wrap(Component.translatable("gui.respectcraft.hub.unborn"), x, y, iw, 2, HoloStyle.GOLD) + 3F;
            c.button("ov.birth", tr("gui.respectcraft.hub.birth"), x, y, Math.min(iw, 120F), 14F,
                    SkillDef.iconTexture("dice"), HoloStyle.GREEN, true, false, "!", menu::openRoulette);
            y += 19F;
        }

        // ---- atributos (exatos; a barra cresce na revelacao)
        c.stage(since, i++);
        c.divider(x, y, iw, accent());
        y += 5F;
        c.caption(tr("gui.respectcraft.holo.attributes"), x, y + 1F, c.muted());
        y += 12F;
        CharacterAttribute[] attrs = CharacterAttribute.values();
        boolean twoColumns = iw >= 250F;
        float colW = twoColumns ? (iw - 12F) / 2F : iw;
        for (int a = 0; a < attrs.length; a++) {
            CharacterAttribute attr = attrs[a];
            float grow = c.stage(since, i + a) / Math.max(0.001F, c.panel.contentAlpha);
            float ax = twoColumns ? x + (a % 2) * (colW + 12F) : x;
            float ay = twoColumns ? y + (a / 2) * 18F : y + a * 17F;
            int v = p.attribute(attr);
            c.text(tr("attribute.respectcraft." + attr.id()), ax, ay, c.text(), false);
            String num = String.valueOf(v);
            c.type(HoloCanvas.Type.MONO, num, ax + colW - c.measure(HoloCanvas.Type.MONO, num, 1.2F), ay + 0.5F, 1.2F, HoloStyle.GOLD);
            float frac = v / (float) CharacterAttribute.MAX * HoloAnim.outCubic(grow);
            if (!ArcaneDraw.attributeBar(c, attr.id(), ax, ay + 9F, colW, 5F, frac))
                c.bar(ax, ay + 10F, colW, 3F, frac, attr.color(), CharacterAttribute.MAX, false);
            if (c.over(ax, ay - 1, colW, 16)) c.tooltip(List.of(
                    Component.translatable("attribute.respectcraft." + attr.id()).withStyle(ChatFormatting.BOLD),
                    Component.literal(v + " / " + CharacterAttribute.MAX).withStyle(ChatFormatting.GRAY)));
        }
        i += attrs.length;
        y += twoColumns ? 3 * 18F + 2F : attrs.length * 17F + 1F;

        // ---- resumo do estado mecanico (detalhes na secao Body & Status; Etapa 4.16.1, no lugar da Emocao)
        c.stage(since, i++);
        c.divider(x, y, iw, accent());
        y += 5F;
        c.caption(tr("gui.respectcraft.hub.status"), x, y + 1F, c.muted());
        y += 12F;
        float top = y;
        java.util.List<com.respectcraft.status.StatusEntry> status = BodyView.entries();
        int shown = 0;
        for (com.respectcraft.status.StatusEntry e : status) {
            if (e.category() == com.respectcraft.status.StatusCategory.MODIFIER) continue;
            if (shown == 3) break;
            String value = e.ticksLeft() == com.respectcraft.status.StatusEntry.NO_DURATION ? e.value().getString()
                    : com.respectcraft.status.StatusRules.duration(e.ticksLeft());
            float vw = c.font.width(value);
            int col = e.harmful() ? HoloStyle.RED : e.color();
            c.fill(x, y + 1F, 2F, 7F, col);
            c.text(Ui.fit(c.font, e.label().getString(), (int) (iw - vw - 14)), x + 6F, y, c.text(), false);
            c.textRight(value, x + iw, y, col, false);
            if (c.over(x, y - 1, iw, 11)) c.tooltip(BodyView.tooltip(e));
            y += 11F;
            shown++;
        }
        if (shown == 0) {
            c.text(Ui.fit(c.font, tr("gui.respectcraft.status.none.all"), (int) iw), x, y, c.dim(), false);
            y += 11F;
        }
        y += 4F;
        HoloZone link = c.zone(x, top - 12F, iw, y - top + 12F);
        link.click = () -> menu.select(HoloCharacterScreen.Section.BODY);
        return y + 2F;
    }
}
