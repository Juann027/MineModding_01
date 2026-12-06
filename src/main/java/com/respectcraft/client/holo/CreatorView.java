package com.respectcraft.client.holo;

import com.respectcraft.character.CharacterAppearance;
import com.respectcraft.client.character.AppearanceDraft;
import com.respectcraft.client.character.CharacterCreatorKeybinds;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.ProfileClientCache;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Criador de personagem holografico (Etapa 4.8.4-C), janela na frente do arco no mundo. So a opcao Body (Skin e
 * Face sairam na 4.8.4-C; Hairstyle e Hair Color na 4.16.1). O proprio jogador (rig GeckoLib + Body Layers) fica
 * de pe no palco da esquerda como previa ao vivo do rascunho, girado por arrasto. Seletores com setas grandes e a
 * roda do mouse sobre o seletor (mira ou modo cursor). Save so termina com a confirmacao do servidor
 * ({@link AppearanceDraft}); depois segue para a roleta (personagem novo) ou volta para a secao Character.
 */
final class CreatorView extends HoloPopup {
    private static final String K = "gui.respectcraft.creator.";
    static final float W = 400F, H = 252F;
    /** Palco do holograma (coordenadas locais da janela). */
    static final float STAGE_X = 10F, STAGE_Y = 32F, STAGE_W = 150F;
    static final float STAGE_H = H - STAGE_Y - 12F;

    private final AppearanceDraft draft = new AppearanceDraft();
    /** Aberta antes de existir aparencia: Back fecha os paineis (nao ha Hub sem personagem). */
    private final boolean firstTime = AppearanceDraft.firstTime();

    private final HoloZone.Drag rotate = new HoloZone.Drag() {
        private float lastX;
        @Override public void press(float px, float py) {
            lastX = px;
            menu.rotatingPlayer = true;
        }
        @Override public void move(float px, float py) {
            menu.rotatePlayer((px - lastX) * 1.6F);
            lastX = px;
        }
        @Override public void release(float px, float py, boolean click) { menu.rotatingPlayer = false; }
    };

    CreatorView(HoloMenu menu) { super(menu, Kind.CREATOR); }

    @Override float width() { return W; }
    @Override float height() { return H; }
    @Override int accent() { return HoloStyle.CYAN_SOFT; }

    /** Pes do holograma no palco (local) e a altura dele (unidades de layout). */
    static float feetX() { return STAGE_X + STAGE_W / 2F; }
    static float feetY() { return STAGE_Y + STAGE_H - 50F; }
    static float hologramHeight() { return STAGE_H - 92F; }

    @Override
    void tick() {
        if (draft.tick()) {
            Ui.playUi(com.respectcraft.registry.ModSounds.UI_HOVER.get(), 1.3F, 0.6F);
            menu.creatorSaved(!ProfileClientCache.profile().born());
        }
    }

    @Override
    void closed() { draft.discard(); }

    private void back() {
        if (firstTime) menu.requestClose();
        else menu.closePopup();
    }

    /** Momento (relogio do menu) da ultima troca de corpo/aleatorio e do Save: pulsos de manifestacao no palco. */
    private float changedAt = -10F, confirmAt = -10F;
    /** Corpos com icone proprio no kit (na ordem de {@link CharacterAppearance#BODY_IDS}). */
    private static final String[] BODY_ICONS = {"body_male", "body_female"};

    private void setBody(int index) {
        if (index == draft.bodyType()) return;
        draft.setBodyType(index);
        changedAt = menu.time();
        menu.burstOnPopup(feetX(), feetY() - hologramHeight() * 0.45F, HoloStyle.ARCANE, 12, 40F);
    }

    @Override
    void draw(HoloCanvas c, float w, float h, float since) {
        header(c, w, since, KEY + "creator", firstTime ? 1 : 0);
        // Arcane Mirror (kit de onboarding): moldura de retrato, pedestal, botoes de placa; sem o kit, o desenho da 4.15.1
        if (ArcaneDraw.on() && ArcaneDraw.onboardingSprite("portrait_frame") != null && ArcaneDraw.onboardingSprite("button_normal") != null)
            drawMirror(c, w, h, since);
        else drawProcedural(c, w, h, since);
    }

    /** Arcane Mirror: o jogador 3D ao vivo no centro de um portal de retrato, sobre o pedestal de projecao. */
    private void drawMirror(HoloCanvas c, float w, float h, float since) {
        int i = 1;
        float world = c.menu.world ? 0.8F : 1F;
        // ---- ornamentos da janela: friso sob o titulo e cantos dourados embaixo (nunca sobre controles)
        c.stage(since, i++);
        float decor = Math.max(0.35F, ArcaneDraw.decor());
        ArcaneDraw.ornament(c, "header_trim", w / 2F + 40F, HoloView.HEADER - 3F, 0.5F, world * decor, false, false);
        var corner = ArcaneDraw.onboardingSprite("gilded_corner");
        if (corner != null) {
            float k = 0.5F, cw = corner.width() * k, ch = corner.height() * k;
            ArcaneDraw.blit(c, "onboarding/gilded_corner", 2F, h - ch - 2F, k, 0.75F * world * decor, false, true);
            ArcaneDraw.blit(c, "onboarding/gilded_corner", w - cw - 2F, h - ch - 2F, k, 0.75F * world * decor, true, true);
        }

        // ---- palco: portal de retrato + pedestal + aneis de projecao (o jogador 3D vem na passada em perspectiva)
        c.stage(since, i++);
        float fx = feetX(), fy = feetY();
        boolean still = HoloConfig.reducedMotion() || HoloConfig.motion() <= 0F;
        float t = still ? 0F : c.time;
        // manifestacao: o espelho "acende" ao abrir e a cada troca (sem piscar com movimento reduzido)
        float open = HoloAnim.outCubic(HoloAnim.clamp01((c.time - since) / 0.9F));
        float pulse = Math.max(0F, 1F - (c.time - changedAt) / 0.8F);
        float saved = Math.max(0F, 1F - (c.time - confirmAt) / 1.2F);
        if (!c.hc) {
            c.glow(fx, fy - hologramHeight() * 0.5F, 70F, Ui.alpha(HoloStyle.ARCANE, (0.10F + 0.18F * pulse) * open));
            c.glow(fx, fy - hologramHeight() * 0.5F, 50F, Ui.alpha(HoloStyle.GREEN, 0.35F * saved));
        }
        var frame = ArcaneDraw.onboardingSprite("portrait_frame");
        float fk = Math.min((STAGE_W - 2F) / frame.width(), (STAGE_H - 14F) / frame.height());
        float frameW = frame.width() * fk, frameH = frame.height() * fk;
        float frameX = fx - frameW / 2F, frameY = STAGE_Y + 2F;
        ArcaneDraw.blit(c, "onboarding/portrait_frame", frameX, frameY, fk, (0.55F + 0.45F * open) * world, false, false);
        // vidro do espelho atras do jogador (dentro do arco), com o sigilo do espelho e a grade gravada
        if (!c.hc) {
            c.sprite(HoloStyle.RUNE_RING, fx, fy - hologramHeight() * 0.55F, 78F, still ? 0F : t * 6F,
                    Ui.alpha(HoloStyle.ARCANE, 0.10F + 0.12F * pulse), true);
        }
        // aneis de projecao achatados no chao do pedestal (contra-rotacao) + pulso que se abre na troca/salvamento
        c.g.pose().pushPose();
        c.g.pose().translate(fx, fy + 1F, 0F);
        c.g.pose().scale(1F, 0.3F, 1F);
        if (!c.hc) {
            c.sprite(HoloStyle.RUNE_RING, 0F, 0F, 92F, t * 18F, Ui.alpha(HoloStyle.VERDIGRIS, 0.42F * open), true);
            c.sprite(HoloStyle.RUNE_RING, 0F, 0F, 64F, -t * 27F, Ui.alpha(HoloStyle.ARCANE, 0.38F * open), true);
            float wave = Math.max(pulse, saved);
            if (wave > 0F) c.sprite(HoloStyle.RUNE_RING, 0F, 0F, 70F + 70F * (1F - wave), t * 40F,
                    Ui.alpha(saved > pulse ? HoloStyle.GREEN : HoloStyle.BRIGHT_GOLD, 0.6F * wave), true);
        }
        c.g.pose().popPose();
        var ped = ArcaneDraw.onboardingSprite("character_pedestal");
        float pk = Math.min(1F, (STAGE_W + 6F) / ped.width());
        ArcaneDraw.ornament(c, "character_pedestal", fx, fy + 3F, pk * 0.85F, world, false, false);
        c.zone(STAGE_X, STAGE_Y, STAGE_W, STAGE_H).drag = rotate;
        boolean stageHot = c.over(STAGE_X, STAGE_Y, STAGE_W, STAGE_H);
        if (stageHot) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.drag_rotate").withStyle(ChatFormatting.GRAY)));
        String hint = HoloView.tr("gui.respectcraft.holo.drag_rotate");
        float hy = frameY + frameH + 1F;
        if (hy + 9F < h - 2F)
            c.textCentered(Ui.fit(c.font, hint, (int) STAGE_W), fx, Math.min(hy, h - 11F), stageHot ? c.text() : c.dim(), false);

        // ---- opcoes reais: corpo (os dois corpos do jogo, cartoes com o icone do kit)
        float ix = STAGE_X + STAGE_W + 14F, iw = w - ix - 12F;
        float y = STAGE_Y + 2F;
        c.stage(since, i++);
        c.caption(HoloView.tr(K + "body"), ix, y + 1F, c.muted());
        String current = HoloView.tr(K + "body." + CharacterAppearance.BODY_IDS[draft.bodyType()]);
        c.textRight(Ui.fit(c.font, current, (int) (iw * 0.5F)), ix + iw, y, HoloStyle.BRIGHT_GOLD, false);
        y += 13F;
        int bodies = CharacterAppearance.BODY_IDS.length;
        float gap = 8F, cardW = (iw - gap * (bodies - 1)) / bodies, cardH = 62F;
        boolean enabled = !draft.saving();
        for (int b = 0; b < bodies; b++) {
            final int index = b;
            String label = HoloView.tr(K + "body." + CharacterAppearance.BODY_IDS[b]);
            String icon = b < BODY_ICONS.length ? BODY_ICONS[b] : null;
            float cx = ix + b * (cardW + gap);
            boolean sel = draft.bodyType() == b;
            boolean hot = ArcaneDraw.plateButton(c, "cr.body." + b, label, icon, cx, y, cardW, cardH, enabled, sel, HoloStyle.ARCANE,
                    () -> setBody(index));
            menu.hoverSound("cr.body." + b, hot);
            if (hot) c.tooltip(List.of(Component.literal(HoloView.tr(K + "body") + ": " + label).withStyle(ChatFormatting.BOLD),
                    Component.translatable(KEY + "selector.desc").withStyle(ChatFormatting.GRAY)));
        }
        // roda sobre os cartoes troca o corpo (mira no mundo)
        HoloZone wheel = c.zone(ix, y, iw, cardH);
        wheel.enabled = enabled;
        wheel.scroll = amount -> {
            if (amount == 0) return;
            setBody(Math.floorMod(draft.bodyType() + (amount > 0 ? -1 : 1), bodies));
            Ui.playClick(1.15F);
        };
        y += cardH + 10F;

        // ---- painel de informacao: dica e estado do salvamento (sem opcoes ficticias)
        c.stage(since, i++);
        float footY = h - 30F;
        float panelH = footY - 8F - y;
        if (panelH > 24F) {
            ArcaneDraw.onboardingPanel(c, ix - 2F, y, iw + 4F, panelH);
            float tx = ix + 6F, tw = iw - 8F, ty = y + 7F;
            AppearanceDraft.State state = draft.state();
            if (state == AppearanceDraft.State.SAVING || state == AppearanceDraft.State.ERROR) {
                boolean error = state == AppearanceDraft.State.ERROR;
                c.wrap(Component.translatable(K + (error ? "save_error" : "saving")), tx, ty, tw, 3, error ? HoloStyle.RED : HoloStyle.GREEN);
            } else {
                c.wrap(Component.translatable(KEY + "creator.hint", CharacterCreatorKeybinds.cursorKey().getTranslatedKeyMessage()),
                        tx, ty, tw, Math.max(1, (int) ((panelH - 12F) / 10F)), c.dim());
            }
        }

        // ---- Back, Random e Save (mesma placa, limites fixos por estado)
        c.stage(since, i++);
        float bw = 66F, rw = 74F;
        boolean backHot = ArcaneDraw.plateButton(c, "cr.back", HoloView.tr(KEY + "back"), "back", ix, footY, bw, 20F, true, false,
                HoloStyle.CYAN, this::back);
        menu.hoverSound("cr.back", backHot);
        if (backHot) c.tooltip(List.of(Component.translatable(KEY + (firstTime ? "back.first" : "back.creator"))
                .withStyle(ChatFormatting.GRAY)));
        boolean randHot = ArcaneDraw.plateButton(c, "cr.random", HoloView.tr(K + "random"), "randomize", ix + bw + 5F, footY, rw, 20F,
                enabled, false, HoloStyle.SILVER, () -> {
                    draft.randomize();
                    changedAt = menu.time();
                    menu.burstOnPopup(feetX(), feetY() - hologramHeight() * 0.5F, HoloStyle.GOLD, 22, 55F);
                });
        menu.hoverSound("cr.random", randHot);
        float saveX = ix + bw + rw + 10F, saveW = ix + iw - saveX;
        boolean saveHot = ArcaneDraw.plateButton(c, "cr.save", HoloView.tr(K + "save"), "confirm", saveX, footY, saveW, 20F, enabled, true,
                HoloStyle.GREEN, () -> {
                    if (draft.save()) {
                        confirmAt = menu.time();
                        menu.burstOnPopup(saveX + saveW / 2F, footY + 10F, HoloStyle.GREEN, 14, 40F);
                        menu.burstOnPopup(feetX(), feetY() - 4F, HoloStyle.GREEN, 18, 45F);
                    }
                });
        menu.hoverSound("cr.save", saveHot);
        if (saveHot) c.tooltip(List.of(Component.translatable(K + "save").withStyle(ChatFormatting.BOLD),
                Component.translatable(KEY + (ProfileClientCache.profile().born() ? "save.desc" : "save.desc_first"))
                        .withStyle(ChatFormatting.GRAY)));
    }

    /** Desenho da Etapa 4.15.1 (kit desligado ou sem as pecas de onboarding). */
    private void drawProcedural(HoloCanvas c, float w, float h, float since) {
        int i = 1;
        // ---- palco do holograma (o jogador 3D e desenhado na passada em perspectiva, na frente daqui)
        c.stage(since, i++);
        float x = STAGE_X, y = STAGE_Y, sw = STAGE_W, sh = STAGE_H;
        // Etapa 4.15.1: palco em janela de arco gotico, com grade gravada so dentro do arco e o sigilo do espelho ao fundo
        var arch = c.card(com.respectcraft.ui.HoloSilhouette.Kind.ARCH, x, y, sw, sh, Ui.alpha(HoloStyle.WELL, 0.55F),
                Ui.alpha(Ui.lerpColor(HoloStyle.WELL, accent(), 0.15F), 0.6F), Ui.alpha(accent(), 0.45F), Ui.alpha(accent(), 0.9F));
        c.gridIn(arch, x + 4F, y + 4F, 16F, 0x0CF1D58E);
        c.sprite(HoloStyle.RUNE_RING, x + sw / 2F, y + sh - 22F, Math.min(sw * 0.9F, 70F), 0F, Ui.alpha(accent(), 0.28F), true);
        c.caption(HoloView.tr("gui.respectcraft.holo.preview"), x + 7F, y + sh * 0.22F + 4F, c.muted());
        c.zone(x, y, sw, sh).drag = rotate;
        String hint = HoloView.tr("gui.respectcraft.holo.drag_rotate");
        c.text(Ui.fit(c.font, hint, (int) (sw - 14)), x + 7F, y + sh * 0.22F + 15F, c.dim(), false);
        c.stage(since, i++);
        boolean randHot = c.button("cr.random", HoloView.tr(K + "random"), x + 8F, y + sh - 25F, sw - 16F, 17F, null, HoloStyle.SILVER,
                !draft.saving(), false, "", () -> {
                    draft.randomize();
                    menu.burstOnPopup(feetX(), feetY() - hologramHeight() * 0.5F, HoloStyle.GOLD, 22, 55F);
                });
        menu.hoverSound("cr.random", randHot);

        // ---- opcoes
        float ix = x + sw + 14F, iw = w - ix - 12F;
        float oy = STAGE_Y + 2F;
        c.stage(since, i++);
        oy = selector(c, "body", ix, oy, iw, HoloView.tr(K + "body"),
                HoloView.tr(K + "body." + CharacterAppearance.BODY_IDS[draft.bodyType()]), d -> draft.setBodyType(draft.bodyType() + d));

        // ---- dica e estado do salvamento
        c.stage(since, i++);
        float footY = h - 30F;
        AppearanceDraft.State state = draft.state();
        if (state == AppearanceDraft.State.SAVING || state == AppearanceDraft.State.ERROR) {
            boolean error = state == AppearanceDraft.State.ERROR;
            Component msg = Component.translatable(K + (error ? "save_error" : "saving"));
            c.wrap(msg, ix, footY - 22F, iw, 2, error ? HoloStyle.RED : HoloStyle.GREEN);
        } else if (oy + 10F <= footY - 4F) {
            c.wrap(Component.translatable(KEY + "creator.hint", CharacterCreatorKeybinds.cursorKey().getTranslatedKeyMessage()),
                    ix, oy, iw, Math.max(1, (int) ((footY - 4F - oy) / 10F)), c.dim());
        }

        // ---- Back e Save
        c.stage(since, i++);
        float bw = 84F;
        boolean backHot = c.button("cr.back", HoloView.tr(KEY + "back"), ix, footY, bw, 20F, null, HoloStyle.CYAN, true, false, "",
                this::back);
        menu.hoverSound("cr.back", backHot);
        if (backHot) c.tooltip(List.of(Component.translatable(KEY + (firstTime ? "back.first" : "back.creator"))
                .withStyle(ChatFormatting.GRAY)));
        float saveW = Math.min(130F, iw - bw - 8F);
        boolean saveHot = c.button("cr.save", HoloView.tr(K + "save"), ix + iw - saveW, footY, saveW, 20F, null, HoloStyle.GREEN,
                !draft.saving(), true, "", () -> {
                    if (draft.save()) menu.burstOnPopup(ix + iw - saveW / 2F, footY + 10F, HoloStyle.GREEN, 14, 40F);
                });
        menu.hoverSound("cr.save", saveHot);
        if (saveHot) c.tooltip(List.of(Component.translatable(K + "save").withStyle(ChatFormatting.BOLD),
                Component.translatable(KEY + (ProfileClientCache.profile().born() ? "save.desc" : "save.desc_first"))
                        .withStyle(ChatFormatting.GRAY)));
    }

    /** Rotulo e seletor [◀ valor ▶]: setas grandes, clique no valor avanca, roda sobre ele troca. Devolve o proximo y. */
    private float selector(HoloCanvas c, String id, float x, float y, float w, String label, String value, IntConsumer step) {
        c.caption(label, x, y + 1F, c.muted());
        y += 12F;
        float h = 22F;
        boolean enabled = !draft.saving();
        boolean prev = c.button("cr." + id + ".prev", "◀", x, y, h + 4F, h, null, accent(), enabled, false, "", () -> step.accept(-1));
        boolean next = c.button("cr." + id + ".next", "▶", x + w - h - 4F, y, h + 4F, h, null, accent(), enabled, false, "",
                () -> step.accept(1));
        float vx = x + h + 8F, vw = w - 2F * (h + 8F);
        boolean hot = c.over(vx, y, vw, h);
        float k = c.hoverAnim("cr." + id + ".value", hot);
        c.fill(vx, y, vw, h, Ui.alpha(accent(), 0.06F + 0.1F * k));
        c.frame(vx, y, vw, h, Ui.alpha(accent(), 0.25F + 0.4F * k));
        String shown = Ui.fit(c.font, value, (int) vw - 8);
        c.textCentered(shown, vx + vw / 2F, y + (h - 8F) / 2F, c.text(), false);
        HoloZone valueZone = c.zone(vx, y, vw, h);
        valueZone.enabled = enabled;
        valueZone.click = enabled ? () -> step.accept(1) : null;
        // roda sobre o seletor inteiro troca o valor (mais facil que mirar nas setas)
        HoloZone wheel = c.zone(x, y, w, h);
        wheel.enabled = enabled;
        wheel.scroll = amount -> {
            if (amount == 0) return;
            step.accept(amount > 0 ? -1 : 1);
            Ui.playClick(1.15F);
        };
        menu.hoverSound("cr." + id, hot || prev || next);
        if (hot || prev || next) c.tooltip(List.of(Component.literal(label + ": " + value).withStyle(ChatFormatting.BOLD),
                Component.translatable(KEY + "selector.desc").withStyle(ChatFormatting.GRAY)));
        return y + h + 10F;
    }
}
