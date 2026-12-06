package com.respectcraft.client.ui;

import com.respectcraft.client.holo.ArcaneSkin;
import com.respectcraft.profile.Element;
import com.respectcraft.ui.arcane.ArcaneCatalog.Sprite;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Lightweight adapter of the Arcane Onboarding & Elemental kit for the conventional reserve screens
 * ({@code CharacterCreationScreen}, {@code BirthRouletteScreen}), which draw with {@link GuiGraphics} in GUI pixels and
 * cannot use the holographic {@code HoloCanvas}/{@code ArcaneDraw} components. Not a GUI framework: only blits catalog
 * sprites (nearest, native or integer/half scale) so those screens share the same ornaments and emblems. Every call
 * returns {@code false} when the kit is off or the sprite is missing, and the screen keeps its own drawing.
 */
public final class ArcaneGui {
    private ArcaneGui() {}

    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();

    /** Whole sprite at (x, y), scaled. */
    public static boolean blit(GuiGraphics g, String ref, float x, float y, float scale, float alpha, boolean flipX, boolean flipY) {
        Optional<Sprite> o = ArcaneSkin.sprite(ref);
        if (o.isEmpty()) return false;
        Sprite s = o.get();
        ResourceLocation tex = TEXTURES.computeIfAbsent(s.texture(), ResourceLocation::parse);
        g.pose().pushPose();
        g.pose().translate(x + (flipX ? s.width() * scale : 0F), y + (flipY ? s.height() * scale : 0F), 0F);
        g.pose().scale(flipX ? -scale : scale, flipY ? -scale : scale, 1F);
        g.setColor(1F, 1F, 1F, alpha);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        // a mirror on one axis reverses the winding: without this the quad is back-face culled
        boolean mirrored = flipX != flipY;
        if (mirrored) com.mojang.blaze3d.systems.RenderSystem.disableCull();
        g.blit(tex, 0, 0, 0, 0, s.width(), s.height(), s.width(), s.height());
        if (mirrored) com.mojang.blaze3d.systems.RenderSystem.enableCull();
        g.setColor(1F, 1F, 1F, 1F);
        g.pose().popPose();
        return true;
    }

    /** Sprite centred on its catalog anchor. */
    public static boolean anchored(GuiGraphics g, String ref, float cx, float cy, float scale, float alpha) {
        Optional<Sprite> o = ArcaneSkin.sprite(ref);
        return o.isPresent() && blit(g, ref, cx - o.get().anchorX() * scale, cy - o.get().anchorY() * scale, scale, alpha, false, false);
    }

    /** Element emblem at {@code size} GUI pixels (16/32/64 native chosen by size). */
    public static boolean emblem(GuiGraphics g, Element e, float x, float y, int size) {
        if (e == null) return false;
        String ref = ArcaneSkin.emblemRef(e, size);
        Optional<Sprite> o = ArcaneSkin.sprite(ref);
        return o.isPresent() && blit(g, ref, x, y, size / (float) o.get().width(), 1F, false, false);
    }

    /** Gilded corners (small, over the border) on a panel and the header trim on its title divider. */
    public static void frame(GuiGraphics g, int left, int top, int w, int h, boolean bottomOnly) {
        Optional<Sprite> c = ArcaneSkin.sprite("onboarding/gilded_corner");
        if (c.isPresent()) {
            // small and pushed out over the border: the reserve screens keep text close to the panel edge
            float k = 0.35F, o = 6F, cw = c.get().width() * k, ch = c.get().height() * k;
            if (!bottomOnly) {
                blit(g, "onboarding/gilded_corner", left - o, top - o, k, 1F, false, false);
                blit(g, "onboarding/gilded_corner", left + w - cw + o, top - o, k, 1F, true, false);
            }
            blit(g, "onboarding/gilded_corner", left - o, top + h - ch + o, k, 1F, false, true);
            blit(g, "onboarding/gilded_corner", left + w - cw + o, top + h - ch + o, k, 1F, true, true);
        }
        // on the title divider, in the right half: the title text (left-aligned) never runs under it
        anchored(g, "onboarding/header_trim", left + w * 0.78F, top + 20, 0.5F, 1F);
    }
}
