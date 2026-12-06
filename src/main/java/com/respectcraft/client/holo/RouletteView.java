package com.respectcraft.client.holo;

import com.respectcraft.client.roulette.PrizeWheel;
import com.respectcraft.client.roulette.RouletteSession;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.ProfileClientCache;
import com.respectcraft.profile.BirthOrigin;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.RouletteLayout;
import com.respectcraft.profile.Element;
import com.respectcraft.profile.ElementOdds;
import com.respectcraft.profile.ElementRarity;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.ui.RouletteMachine;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Roleta de nascimento holografica (Etapa 4.8.4-C), janela na frente do arco no mundo. Mesma roleta da tela antiga
 * ({@link RouletteSession}: sorteio so no servidor, {@code requestId}, erro e timeout da Etapa 4.8.2, um novo giro,
 * Continuar confirma no servidor): roda com seis fatias <b>iguais</b> (so visual) e as chances reais do servidor
 * escritas em cada fatia, ponteiro, giro e desaceleracao ate a raridade gravada na ficha, Element com o selo da
 * raridade, os seis atributos revelados um a um, o traco de nascimento e os pontos.
 *
 * <p>Novo giro e Continuar com giro sobrando gastam algo: pedem um segundo clique em ate
 * {@link HoloPopup#CONFIRM_WINDOW} s (a mira pode clicar sem querer enquanto o jogador anda).
 */
final class RouletteView extends HoloPopup {
    private static final String K = "gui.respectcraft.roulette.";
    static final float W = 424F, H = 262F;
    private static final float R = 84F, WX = 14F + R, WY = 36F + R + 6F;
    private static final float IX = WX + R + 22F;

    private final RouletteSession session = new RouletteSession();
    private final RouletteMachine machine = session.machine();
    private final PrizeWheel wheel = new PrizeWheel();
    /** Botao armado esperando o segundo clique ("spin" / "continue") e quando foi armado (relogio do menu). */
    private String armed;
    private float armedAt;

    RouletteView(HoloMenu menu) { super(menu, Kind.ROULETTE); }

    @Override float width() { return W; }
    @Override float height() { return H; }
    @Override int accent() { return HoloStyle.GOLD; }

    private static float attrX() { return IX; }
    private static float attrW() { return W - 12F - IX; }
    private static float attrY(int i) { return kit() ? 108F + i * 16F : 92F + i * 17F; }

    /** Kit de onboarding presente (painel, brasao, barras, placas); sem ele a janela da 4.8.4-C. */
    private static boolean kit() { return ArcaneDraw.on() && ArcaneDraw.onboardingSprite("birth_crest") != null; }

    /** Revelacao do resultado (relogio do menu) e de cada atributo: coreografia por raridade, brilho na ponta da barra. */
    private float revealAt = -10F;
    private final float[] attrAt = {-10F, -10F, -10F, -10F, -10F, -10F};
    /** Centro do emblema do resultado (local da janela). */
    private static final float EMBLEM = 48F, EX = IX + EMBLEM / 2F + 2F, EY = 40F + EMBLEM / 2F;

    @Override
    void tick() {
        session.tick(effects);
        int mythic = session.mythicTick();
        if (mythic >= 0 && HoloConfig.motion() > 0F) {
            int pink = ElementRarity.MYTHIC.color();
            if (mythic % 4 == 0) {
                float a = (float) (Math.random() * Math.PI * 2);
                float d = R * (0.5F + (float) Math.random() * 0.7F);
                menu.burstOnPopup(WX + Mth.cos(a) * d, WY + Mth.sin(a) * d, mythic % 8 == 0 ? pink : HoloStyle.GOLD, 10, 60F);
            }
        }
        if (armed != null && menu.time() - armedAt > CONFIRM_WINDOW) armed = null;
    }

    /** Faiscas da janela nos momentos da roleta (sons e log ficam no {@link RouletteSession}). */
    private final RouletteMachine.Listener effects = new RouletteMachine.Listener() {
        @Override public void revealed(CharacterProfile p) {
            int color = resultColor(p);
            revealAt = menu.time();
            Element e = p.elementOrNull();
            // quantidade de faiscas pelo perfil de revelacao da raridade (so apresentacao; a raridade e a da ficha)
            int burst = e == null ? 20 : ArcaneDraw.presentation().reveal(e.rarity().id(), e.rarity().ordinal()).burst();
            menu.burstOnPopup(WX, WY - R, color, 16 + burst / 2, 90F);
            menu.burstOnPopup(kit() ? EX : attrX() + attrW() / 2F, kit() ? EY : 46F, e == null ? color : ArcaneDraw.elementAccent(e), burst, 60F);
        }
        @Override public void revealStep(int step) {
            CharacterAttribute a = CharacterAttribute.values()[step - 1];
            attrAt[step - 1] = menu.time();
            menu.burstOnPopup(attrX() + attrW() * session.profile().attribute(a) / (float) CharacterAttribute.MAX,
                    attrY(step - 1) + 12F, a.color(), 6, 35F);
        }
    };

    private static int resultColor(CharacterProfile p) {
        Element element = p.elementOrNull();
        if (element != null) return element.rarity().color();
        BirthOrigin origin = p.originOrNull();
        return origin == null ? HoloStyle.GOLD : origin.color();
    }

    private void spin() {
        armed = null;
        session.spin();
    }

    private void confirm() {
        armed = null;
        if (session.confirm()) menu.rouletteConfirmed();
    }

    /** Primeiro clique arma, o segundo (em ate {@link #CONFIRM_WINDOW} s) executa. */
    private void armOr(String id, Runnable action) {
        if (id.equals(armed) && menu.time() - armedAt <= CONFIRM_WINDOW) {
            action.run();
        } else {
            armed = id;
            armedAt = menu.time();
            Ui.playClick(1.4F);
        }
    }

    @Override
    void draw(HoloCanvas c, float w, float h, float since) {
        CharacterProfile p = session.profile();
        header(c, w, since, KEY + "roulette", !p.birthConfirmed() ? 2 : 0);
        float partial = c.mc.getTimer().getGameTimeDeltaPartialTick(false);
        int i = 1;

        // ---- roda
        c.stage(since, i++);
        float rotation = machine.angle(partial);
        drawWheel(c, rotation, p);
        boolean wheelHot = c.over(WX - R - 6F, WY - R - 6F, 2F * R + 12F, 2F * R + 12F)
                && sq(c.panel.cursorX - WX) + sq(c.panel.cursorY - WY) <= sq(R + 6F);
        if (wheelHot) c.tooltip(oddsTooltip());
        String note = HoloView.tr(K + "odds_note");
        c.g.pose().pushPose();
        float ns = Math.min(0.75F, (2F * R + 16F) / Math.max(1, c.font.width(note)));
        c.g.pose().translate(WX, WY + R + 7F, 0F);
        c.g.pose().scale(ns, ns, 1F);
        c.text(note, -c.font.width(note) / 2F, 0F, c.muted(), false);
        c.g.pose().popPose();

        // ---- resultado
        c.stage(since, i++);
        float x = attrX(), aw = attrW();
        if (kit()) {
            // um painel so para a coluna inteira (resultado + atributos) e o friso sob o titulo; a roda fica livre
            ArcaneDraw.onboardingPanel(c, x - 7F, 31F, aw + 13F, attrY(CharacterAttribute.values().length) + 12F - 31F);
            ArcaneDraw.ornament(c, "header_trim", x + aw / 2F, HoloView.HEADER - 3F, 0.5F,
                    (c.menu.world ? 0.8F : 1F) * Math.max(0.35F, ArcaneDraw.decor()), false, false);
        }
        boolean showResult = machine.showsResult(p);
        Element element = p.elementOrNull();
        BirthOrigin origin = element == null ? p.originOrNull() : null;
        float y = 34F;
        if (kit()) {
            resultKit(c, p, showResult, element, origin, x, aw);
        } else if (showResult && element != null) {
            ElementRarity rarity = element.rarity();
            boolean mythic = rarity == ElementRarity.MYTHIC && session.mythicTick() >= 0;
            String badge = HoloView.tr(rarity.translationKey()) + " · " + ElementOdds.formatPercent(ProfileClientCache.odds().permille(rarity));
            float bw = c.font.width(badge) + 8F;
            int border = mythic ? Ui.lerpColor(rarity.color(), 0xFFFFFFFF, 0.2F + 0.2F * Mth.sin(c.time * 7F)) : rarity.color();
            c.fill(x + aw - bw - 1F, y - 1F, bw + 2F, 13F, border);
            c.fill(x + aw - bw, y, bw, 11F, Ui.lerpColor(rarity.color(), 0xFF000000, 0.72F));
            c.text(badge, x + aw - bw + 4F, y + 2F, Ui.lerpColor(rarity.color(), 0xFFFFFFFF, 0.3F), false);
            String name = HoloView.tr(element.translationKey());
            int nameColor = Ui.lerpColor(rarity.color(), 0xFFFFFFFF, 0.25F);
            float nameW = aw - bw - 6F;
            float size = c.fitSize(HoloCanvas.Type.DISPLAY, name, 0.95F, 0.55F, nameW);
            if (c.measure(HoloCanvas.Type.DISPLAY, name, size) > nameW) {
                // nome muito longo: desce para baixo do selo, inteiro na largura da coluna
                size = c.fitSize(HoloCanvas.Type.DISPLAY, name, 0.95F, 0.45F, aw);
                c.type(HoloCanvas.Type.DISPLAY, name, x, y + 15F, size, nameColor);
                y += 15F;
            } else {
                c.type(HoloCanvas.Type.DISPLAY, name, x, y + 1F, size, nameColor);
            }
            y += HoloCanvas.capHeight(HoloCanvas.Type.DISPLAY, size) + 6F;
            Component desc = Component.translatable(element.translationKey() + ".desc");
            c.wrap(desc, x, y, aw, 2, c.muted());
            if (c.over(x, 30F, aw, y + 20F - 30F)) c.tooltip(List.of(Component.literal(name).withStyle(s -> s.withColor(rarity.color() & 0xFFFFFF).withBold(true)),
                    Component.literal(badge).withStyle(ChatFormatting.GRAY), desc.copy().withStyle(ChatFormatting.GRAY)));
        } else if (showResult && origin != null) {
            c.icon(SkillDef.iconTexture(origin.icon()), x, y, 16F, 1F);
            c.text(HoloView.tr("origin.respectcraft." + origin.id()), x + 20F, y + 1F, origin.color(), true);
            c.wrap(Component.translatable("gui.respectcraft.element.legacy_origin"), x + 20F, y + 12F, aw - 20F, 3, c.muted());
        } else {
            Component intro = Component.translatable(machine.phase() == RouletteMachine.Phase.WAITING ? KEY + "roulette.waiting" : K + "intro");
            c.wrap(intro, x, y, aw, 4, machine.phase() == RouletteMachine.Phase.WAITING ? HoloStyle.CYAN_SOFT : c.muted());
        }

        // ---- atributos
        int shown = machine.attributesShown();
        for (CharacterAttribute attr : CharacterAttribute.values()) {
            c.stage(since, i++);
            int idx = attr.ordinal();
            float ay = attrY(idx);
            boolean visible = idx < shown;
            c.text(Ui.fit(c.font, HoloView.tr("attribute.respectcraft." + attr.id()), (int) (aw - 30)), x, ay, visible ? c.text() : c.dim(), false);
            int value = machine.attributeValue(p, idx, partial);
            String num = visible ? String.valueOf(value) : "?";
            if (visible && origin != null && origin.bonus(attr) != 0) {
                String bonus = (origin.bonus(attr) > 0 ? "+" : "") + origin.bonus(attr);
                c.textRight(bonus, x + aw - c.font.width(num) - 4F, ay, origin.bonus(attr) > 0 ? HoloStyle.GREEN : HoloStyle.RED, false);
            }
            c.textRight(num, x + aw, ay, HoloStyle.GOLD, false);
            float frac = value / (float) CharacterAttribute.MAX;
            if (!ArcaneDraw.attributeBar(c, attr.id(), x, ay + 9F, aw, 5F, frac))
                c.bar(x, ay + 10F, aw, 3F, frac, attr.color(), 0, false);
            else if (visible && c.time - attrAt[idx] < 0.6F && !c.hc && HoloConfig.motion() > 0F)
                c.glow(x + aw * frac, ay + 11.5F, 9F, Ui.alpha(attr.color(), 0.6F * (1F - (c.time - attrAt[idx]) / 0.6F)));
        }

        // ---- pontos
        c.stage(since, i++);
        float ty = attrY(CharacterAttribute.values().length) + 1F;
        if (machine.phase() == RouletteMachine.Phase.DONE && p.born()) {
            c.text(Ui.fit(c.font, HoloView.tr(K + "points", p.skillPoints()), (int) aw), x, ty, HoloStyle.GOLD, false);
        }

        // ---- aviso (erro, timeout...)
        c.stage(since, i++);
        Component status = session.status();
        float by = h - 27F;
        if (status != null) {
            String full = status.getString();
            float sw = aw;
            c.text(Ui.fit(c.font, full, (int) sw), x, by - 13F, HoloStyle.RED, false);
            if (c.font.width(full) > sw && c.over(x, by - 15F, sw, 12F)) c.tooltip(List.of(status));
        }

        // ---- botoes
        c.stage(since, i++);
        boolean canSpin = session.canSpin();
        boolean reroll = p.born();
        String spinId = "spin";
        String spinLabel = spinId.equals(armed) ? HoloView.tr(KEY + "confirm") : session.spinLabel().getString();
        float spinW = (aw - 6F) * 0.52F;
        boolean spinHot = kit() ? ArcaneDraw.plateButton(c, "rl.spin", spinLabel, "randomize", x, by, spinW, 20F, canSpin,
                spinId.equals(armed), HoloStyle.GREEN, () -> {
                    if (reroll) armOr(spinId, this::spin);
                    else spin();
                }) : c.button("rl.spin", spinLabel, x, by, spinW, 20F, SkillDef.iconTexture("dice"), HoloStyle.GREEN,
                canSpin, spinId.equals(armed), "", () -> {
                    if (reroll) armOr(spinId, this::spin);
                    else spin();
                });
        menu.hoverSound("rl.spin", spinHot);
        if (spinHot) c.tooltip(List.of(session.spinLabel().copy().withStyle(ChatFormatting.BOLD),
                Component.translatable(KEY + (reroll ? "roulette.reroll.desc" : "roulette.spin.desc")).withStyle(ChatFormatting.GRAY)));
        boolean warn = session.continueDiscardsReroll();
        String contId = "continue";
        String contLabel = contId.equals(armed) ? HoloView.tr(KEY + "confirm") : HoloView.tr(K + "continue");
        float contX = x + spinW + 6F, contW = aw - spinW - 6F;
        Runnable contAction = () -> {
            if (warn) armOr(contId, this::confirm);
            else confirm();
        };
        boolean contHot = kit() ? ArcaneDraw.plateButton(c, "rl.continue", contLabel, "confirm", contX, by, contW, 20F,
                session.canContinue(), contId.equals(armed) || session.canContinue() && machine.phase() == RouletteMachine.Phase.DONE,
                HoloStyle.CYAN, contAction) : c.button("rl.continue", contLabel, contX, by, contW, 20F, null, HoloStyle.CYAN, session.canContinue(),
                contId.equals(armed), "", () -> {
                    if (warn) armOr(contId, this::confirm);
                    else confirm();
                });
        menu.hoverSound("rl.continue", contHot);
        if (contHot) c.tooltip(List.of(Component.translatable(K + "continue").withStyle(ChatFormatting.BOLD),
                Component.translatable(warn ? K + "continue.tooltip" : KEY + "roulette.continue.desc").withStyle(ChatFormatting.GRAY)));

        // ---- Back (embaixo da roda)
        c.stage(since, i);
        boolean backHot = kit() ? ArcaneDraw.plateButton(c, "rl.back", HoloView.tr(KEY + "back"), "back", 10F, h - 25F, 72F, 18F, true,
                false, HoloStyle.CYAN, menu::closePopup)
                : c.button("rl.back", HoloView.tr(KEY + "back"), 14F, h - 24F, 76F, 16F, null, HoloStyle.CYAN, true, false, "", menu::closePopup);
        menu.hoverSound("rl.back", backHot);
        if (backHot) c.tooltip(List.of(Component.translatable(KEY + "back.roulette").withStyle(ChatFormatting.GRAY)));
        if (HoloConfig.motion() > 0F && p.born() && machine.phase() == RouletteMachine.Phase.DONE) {
            c.glow(WX, WY + R, 26F + 4F * Mth.sin(c.time * 2F), Ui.alpha(HoloStyle.GOLD, 0.25F));
        }
    }

    /**
     * Resultado com o kit: emblema 64 do Element com a manifestacao do perfil e a coreografia da raridade, selo da
     * raridade com o rotulo traduzido e a chance real do servidor, nome e descricao. Antes do resultado, o brasao do
     * nascimento. Tudo le a ficha (servidor); nada aqui decide o resultado.
     */
    private void resultKit(HoloCanvas c, CharacterProfile p, boolean showResult, Element element, BirthOrigin origin, float x, float aw) {
        float tx = x + EMBLEM + 10F, tw = aw - EMBLEM - 10F;
        float y = 36F;
        if (showResult && element != null) {
            ElementRarity rarity = element.rarity();
            int accent = ArcaneDraw.elementAccent(element);
            ArcaneDraw.reveal(c, rarity, EX, EY, EMBLEM * 0.5F, revealAt, accent);
            float grow = HoloConfig.reducedMotion() ? 1F : HoloAnim.outCubic(HoloAnim.clamp01((c.time - revealAt) / 0.45F));
            ArcaneDraw.manifest(c, element, EX, EY, EMBLEM * (0.6F + 0.4F * grow), 0.7F + 0.1F * rarity.ordinal());
            String label = HoloView.tr(rarity.translationKey());
            String chance = ElementOdds.formatPercent(ProfileClientCache.odds().permille(rarity));
            float bw = ArcaneDraw.rarityBadge(c, rarity, label, tx, y, session.mythicTick() >= 0);
            c.text(chance, tx + bw + 4F, y + 2F, c.muted(), false);
            String name = HoloView.tr(element.translationKey());
            int nameColor = Ui.lerpColor(accent, 0xFFFFFFFF, 0.3F);
            float size = c.fitSize(HoloCanvas.Type.DISPLAY, name, 0.95F, 0.5F, tw);
            c.type(HoloCanvas.Type.DISPLAY, name, tx, y + 16F, size, nameColor);
            float dy = y + 16F + HoloCanvas.capHeight(HoloCanvas.Type.DISPLAY, size) + 5F;
            Component desc = Component.translatable(element.translationKey() + ".desc");
            c.wrap(desc, tx, dy, tw, Math.max(1, (int) ((attrY(0) - 6F - dy) / 10F)), c.muted());
            if (c.over(x, 32F, aw, attrY(0) - 36F)) c.tooltip(List.of(Component.literal(name).withStyle(s -> s.withColor(accent & 0xFFFFFF).withBold(true)),
                    Component.literal(label + " · " + chance).withStyle(ChatFormatting.GRAY), desc.copy().withStyle(ChatFormatting.GRAY)));
        } else if (showResult && origin != null) {
            c.icon(SkillDef.iconTexture(origin.icon()), EX - 12F, EY - 12F, 24F, 1F);
            c.text(HoloView.tr("origin.respectcraft." + origin.id()), tx, y + 1F, origin.color(), true);
            c.wrap(Component.translatable("gui.respectcraft.element.legacy_origin"), tx, y + 13F, tw, 4, c.muted());
        } else {
            boolean waiting = machine.phase() == RouletteMachine.Phase.WAITING || machine.phase() == RouletteMachine.Phase.SPINNING;
            boolean still = HoloConfig.reducedMotion() || HoloConfig.motion() <= 0F;
            float t = still ? 0F : c.time;
            if (!c.hc) {
                c.glow(EX, EY, 34F, Ui.alpha(HoloStyle.BRIGHT_GOLD, waiting ? 0.18F + 0.12F * Mth.sin(t * 6F) : 0.12F));
                c.sprite(HoloStyle.RUNE_RING, EX, EY, 70F, t * (waiting ? 60F : 8F), Ui.alpha(HoloStyle.ARCANE, waiting ? 0.4F : 0.22F), true);
            }
            var crest = ArcaneDraw.onboardingSprite("birth_crest");
            float k = Math.min(EMBLEM / crest.width(), EMBLEM / crest.height()) * 1.1F;
            ArcaneDraw.ornament(c, "birth_crest", EX, EY + (still ? 0F : Mth.sin(t * 1.4F)), k, 1F, false, false);
            Component intro = Component.translatable(machine.phase() == RouletteMachine.Phase.WAITING ? KEY + "roulette.waiting" : K + "intro");
            c.wrap(intro, tx, y + 4F, tw, 5, machine.phase() == RouletteMachine.Phase.WAITING ? HoloStyle.CYAN_SOFT : c.muted());
        }
    }

    private static List<Component> oddsTooltip() {
        ElementOdds odds = ProfileClientCache.odds();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(K + "odds_title").withStyle(ChatFormatting.BOLD));
        for (ElementRarity r : ElementRarity.values()) {
            lines.add(Component.translatable(r.translationKey()).withColor(r.color() & 0xFFFFFF)
                    .append(Component.literal("  " + ElementOdds.formatPercent(odds.permille(r))).withStyle(ChatFormatting.WHITE)));
        }
        lines.add(Component.translatable(K + "odds_hint").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private static float sq(float v) { return v * v; }

    // ================================================================ roda

    private void drawWheel(HoloCanvas c, float rotation, CharacterProfile p) {
        boolean mythic = session.mythicTick() >= 0;
        RouletteMachine.Phase phase = machine.phase();
        ElementRarity winner = (phase == RouletteMachine.Phase.REVEAL || phase == RouletteMachine.Phase.DONE)
                && p.elementOrNull() != null ? RouletteLayout.rarityAtPointer(rotation) : null;
        PrizeWheel.Mode mode = winner != null ? PrizeWheel.Mode.WINNER
                : phase == RouletteMachine.Phase.SPINNING || phase == RouletteMachine.Phase.WAITING ? PrizeWheel.Mode.SPINNING
                : PrizeWheel.Mode.IDLE;
        int glow = mythic ? Ui.alpha(ElementRarity.MYTHIC.color(), 0.35F + 0.25F * Mth.sin(c.time * 10F))
                : winner != null ? Ui.alpha(winner.color(), 0.4F) : 0x40FFE27A;
        c.glow(WX, WY, R + (mythic ? 34F : 24F), glow);
        ElementOdds odds = ProfileClientCache.odds();
        // Fatias iguais (so visual): a chance real de cada raridade vem escrita na fatia.
        wheel.draw(c.g, c::c, WX, WY, R, rotation, c.time, mode, winner, mythic, HoloConfig.motion(), (r, lx, ly, text, shadow) -> {
            String label = HoloView.tr(r.translationKey());
            String chance = ElementOdds.formatPercent(odds.permille(r));
            float scale = Math.min(0.72F, R * 0.58F / Math.max(1, c.font.width(label)));
            c.g.pose().pushPose();
            c.g.pose().translate(lx, ly, 0F);
            c.g.pose().scale(scale, scale, 1F);
            c.text(label, -c.font.width(label) / 2F, -9F, text, shadow);
            c.text(chance, -c.font.width(chance) / 2F, 2F, text, shadow);
            c.g.pose().popPose();
        });
    }
}
