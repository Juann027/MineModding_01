package com.respectcraft.client.holo;

import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.ProfileClientCache;
import com.respectcraft.profile.BirthOrigin;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.Element;
import com.respectcraft.profile.ElementOdds;
import com.respectcraft.profile.ElementRarity;
import com.respectcraft.skill.SkillDef;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Secao 04 "Element": Element atual com a cor da raridade, icone provisorio na cor do Element, descricao completa,
 * Element de nascimento quando for diferente e a escada das seis raridades com as chances reais do servidor ({@code ElementOddsSync}).
 * Nenhum botao de troca: a troca de Element nao existe no jogo.
 */
final class ElementView extends HoloView {
    ElementView(HoloMenu menu) { super(menu, HoloCharacterScreen.Section.ELEMENT); }

    /** Entrada na secao (relogio do menu): a coreografia curta da raridade toca a cada visita. */
    private float enteredAt = -10F;

    @Override
    void onEnter() {
        super.onEnter();
        enteredAt = menu.time();
    }

    /** Cartao de um espaco de Element com o emblema 32. Devolve o y seguinte (40 abaixo). */
    private float slotCard(HoloCanvas c, float x, float y, float iw, float w, Element e, String labelKey, boolean secondary) {
        int accent = ArcaneDraw.elementAccent(e);
        c.card(com.respectcraft.ui.HoloSilhouette.Kind.PRISM, x, y, w, 34F, Ui.alpha(accent, 0.10F), Ui.alpha(accent, 0.02F),
                Ui.alpha(accent, 0.35F), Ui.alpha(accent, 0.85F));
        ArcaneDraw.emblemOrGem(c, e, x + 4F, y + 1F, 32F, 1F);
        String slot = tr(secondary ? com.respectcraft.profile.ElementSlot.SECONDARY.translationKey()
                : com.respectcraft.profile.ElementSlot.PRIMARY.translationKey());
        c.caption(Ui.fit(c.font, slot.toUpperCase(), (int) (w - 44F)), x + 40F, y + 7F, c.muted());
        c.text(Ui.fit(c.font, tr(e.translationKey()), (int) (w - 44F)), x + 40F, y + 19F, Ui.lerpColor(accent, 0xFFFFFFFF, 0.2F), false);
        return y + 40F;
    }

    @Override
    int accent() {
        Element sp = ProfileClientCache.profile().elementOrNull();
        return sp == null ? super.accent() : sp.rarity().color();
    }

    /** O prisma do fundo brilha na cor do proprio Element (a moldura fica na cor da raridade). */
    @Override
    int motifColor() {
        Element sp = ProfileClientCache.profile().elementOrNull();
        return sp == null ? super.motifColor() : sp.color();
    }

    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) {
        CharacterProfile p = ProfileClientCache.profile();
        ElementOdds odds = ProfileClientCache.odds();
        float x = 10F, iw = w - 20F, y = 3F;
        int i = 1;
        Element sp = p.elementOrNull();
        BirthOrigin origin = p.originOrNull();
        c.stage(since, i++);
        if (sp != null) {
            ElementRarity rarity = sp.rarity();
            int col = rarity.color();
            int accent = ArcaneDraw.elementAccent(sp);
            String rarityName = tr(rarity.translationKey());
            String chance = ElementOdds.formatPercent(odds.permille(rarity));
            String name = tr(sp.translationKey());
            Component desc = Component.translatable(sp.translationKey() + ".desc");
            // ---- santuario: a manifestacao do Element no centro (perfil de dados: emblema, aneis, motivo, brilho)
            float sanctumH = 118F;
            float pulse = 0.8F + 0.2F * (float) Math.sin(c.time * 2.2F);
            c.card(com.respectcraft.ui.HoloSilhouette.Kind.PRISM, x, y, iw, sanctumH, Ui.alpha(accent, 0.10F), Ui.alpha(accent, 0.02F),
                    Ui.alpha(col, 0.5F * pulse), Ui.alpha(Ui.lerpColor(col, HoloStyle.ICE, 0.3F), 0.95F));
            float mcx = x + iw / 2F, mcy = y + 60F;
            ArcaneDraw.reveal(c, rarity, mcx, mcy, 30F, enteredAt, accent);
            float grow = HoloConfig.reducedMotion() ? 1F : HoloAnim.outCubic(HoloAnim.clamp01((c.time - enteredAt) / 0.6F));
            ArcaneDraw.manifest(c, sp, mcx, mcy, 56F * (0.7F + 0.3F * grow), 1F);
            float bw = ArcaneDraw.rarityBadge(c, rarity, rarityName, x + 8F, y + 7F, true);
            c.text(chance, x + 8F + bw + 4F, y + 9F, c.muted(), false);
            String cur = tr("gui.respectcraft.holo.current_element").toUpperCase();
            c.caption(cur, x + iw - 8F - c.measure(HoloCanvas.Type.LABEL, cur, 1F), y + 9F, c.muted());
            if (c.over(x, y, iw, sanctumH)) c.tooltip(List.of(Component.literal(name).withStyle(s -> s.withColor(col & 0xFFFFFF).withBold(true)),
                    Component.literal(rarityName + " · " + chance).withStyle(ChatFormatting.GRAY), desc.copy().withStyle(ChatFormatting.GRAY)));
            y += sanctumH + 4F;
            // ---- nome e descricao (so o que existe no jogo)
            c.stage(since, i++);
            float size = c.fitSize(HoloCanvas.Type.DISPLAY, name, 1.25F, 0.6F, iw - 8F);
            float nameW = c.measure(HoloCanvas.Type.DISPLAY, name, size);
            c.type(HoloCanvas.Type.DISPLAY, name, x + (iw - nameW) / 2F, y, size, Ui.lerpColor(accent, 0xFFFFFFFF, 0.25F));
            y += HoloCanvas.capHeight(HoloCanvas.Type.DISPLAY, size) + 7F;
            y += c.wrap(desc, x + 4F, y, iw - 8F, 6, c.text()) + 6F;
            // ---- espacos de Element (primario e, se liberado e preenchido, secundario) com emblemas 32
            c.stage(since, i++);
            Element sec = p.elemental().secondaryUnlocked() ? p.secondaryElementOrNull() : null;
            y = slotCard(c, x, y, iw, sec != null ? (iw - 6F) / 2F : iw, sp, "gui.respectcraft.holo.current_element", false);
            if (sec != null) slotCard(c, x + (iw - 6F) / 2F + 6F, y - 40F, iw, (iw - 6F) / 2F, sec, null, true);
            Element birth = p.birthElementOrNull();
            if (birth != null && birth != sp) {
                c.stage(since, i++);
                String line = tr("gui.respectcraft.holo.birth_element", tr(birth.translationKey()));
                ArcaneDraw.emblemOrGem(c, birth, x, y - 2F, 12F, 1F);
                c.text(Ui.fit(c.font, line, (int) (iw - 16F)), x + 16F, y, birth.rarity().color(), false);
                y += 13F;
            }
        } else if (p.born() && origin != null) {
            c.caption(tr("gui.respectcraft.origin"), x, y + 1F, c.muted());
            y += 13F;
            c.icon(SkillDef.iconTexture(origin.icon()), x, y - 1F, 14F, 1F);
            c.text(tr("origin.respectcraft." + origin.id()), x + 18F, y + 2F, origin.color(), true);
            y += 16F;
            y += c.wrap(Component.translatable("gui.respectcraft.element.legacy_origin"), x, y, iw, 3, c.muted()) + 6F;
        } else {
            y += c.wrap(Component.translatable("gui.respectcraft.hub.unborn"), x, y, iw, 2, HoloStyle.GOLD) + 4F;
            c.button("sp.birth", tr("gui.respectcraft.hub.birth"), x, y, Math.min(iw, 130F), 14F, SkillDef.iconTexture("dice"),
                    HoloStyle.GREEN, true, false, "!", menu::openRoulette);
            y += 22F;
        }

        // ---- escada de raridades (mais alta em cima) com as chances do servidor
        c.stage(since, i++);
        c.divider(x, y, iw, accent());
        y += 5F;
        c.caption(tr("gui.respectcraft.holo.rarity"), x, y + 1F, c.muted());
        String note = tr("gui.respectcraft.roulette.odds_title");
        c.text(Ui.fit(c.font, note, (int) (iw - 60)), x + iw - Math.min(c.font.width(note), iw - 60), y, c.dim(), false);
        y += 13F;
        ElementRarity[] all = ElementRarity.values();
        for (int r = all.length - 1; r >= 0; r--) {
            ElementRarity rarity = all[r];
            c.stage(since, i++);
            boolean mine = sp != null && sp.rarity() == rarity;
            int col = rarity.color();
            float rowH = 13F;
            if (mine) {
                c.fill(x, y - 2F, iw, rowH, Ui.alpha(col, 0.16F));
                c.frame(x, y - 2F, iw, rowH, Ui.alpha(col, 0.7F));
                c.glow(x + 6F, y + 4F, 12F, Ui.alpha(col, 0.5F));
            }
            String rn = tr(rarity.translationKey());
            if (mine) {
                ArcaneDraw.rarityBadge(c, rarity, rn, x + 1F, y - 2F, true);
            } else {
                c.fill(x + 3F, y + 1F, 6F, 6F, col);
                c.text(rn, x + 14F, y, Ui.lerpColor(col, c.muted(), 0.35F), false);
            }
            String pct = ElementOdds.formatPercent(odds.permille(rarity));
            c.type(HoloCanvas.Type.MONO, pct, x + iw - 5F - c.measure(HoloCanvas.Type.MONO, pct, 1.15F), y + 1F, 1.15F, mine ? col : c.dim());
            // barra de chance proporcional (a roda tem fatias iguais; aqui e so a leitura das chances)
            float barX = x + 14F + c.font.width(rn) + 8F, barW = iw - (barX - x) - 46F;
            if (barW > 10F) c.fill(barX, y + 3F, barW * Math.min(1F, odds.permille(rarity) / 500F), 2F, Ui.alpha(col, mine ? 0.9F : 0.4F));
            y += rowH + 1F;
        }
        return y + 2F;
    }
}
