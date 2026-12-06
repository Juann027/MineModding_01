package com.respectcraft.client.holo;

import com.respectcraft.RespectCraft;
import com.respectcraft.ui.arcane.ArcaneThemes;
import com.respectcraft.ui.arcane.ArcaneTheme;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Arcane UI resources on the client (Stage 4.17.1): the catalog and theme families of every namespace, reloaded with the
 * resource packs (F3+T picks up a new theme file) and kept as one immutable {@link ArcaneThemes} snapshot. This is a
 * visual cache of resource data only (no world state). Problems are logged once per reload; drawing never throws: a
 * missing sprite makes the component fall back to the procedural Arcane Interface.
 */
public final class ArcaneSkin {
    private ArcaneSkin() {}

    private static volatile ArcaneThemes current = ArcaneThemes.EMPTY;

    /** Resource reload (registered in {@code RespectCraftClient}). */
    public static void reload(ResourceManager manager) {
        ArcaneThemes loaded = ArcaneThemes.load(manager.getNamespaces(), (ns, path) -> {
            Optional<Resource> r = manager.getResource(ResourceLocation.fromNamespaceAndPath(ns, path));
            return r.isPresent() ? r.get().open() : null;
        });
        for (String e : loaded.errors()) RespectCraft.LOGGER.warn("Arcane UI: {}", e);
        RespectCraft.LOGGER.info("Arcane UI: {} theme families, {} sprites", loaded.themes().size(), loaded.catalog().size());
        current = loaded;
        ArcaneDraw.clearTextureCache();
    }

    static ArcaneThemes data() { return current; }

    /**
     * Onboarding kit: a catalog sprite for the conventional reserve screens ({@code client.ui.ArcaneGui}); empty with the
     * kit off or the sprite missing (the screens keep their own drawing).
     */
    public static java.util.Optional<com.respectcraft.ui.arcane.ArcaneCatalog.Sprite> sprite(String ref) {
        return active() ? current.catalog().get(ref) : java.util.Optional.empty();
    }

    /** Emblem sprite reference of an Element at a native size (data-driven profile; never null). */
    public static String emblemRef(com.respectcraft.profile.Element e, int size) {
        return current.presentation().element(e.id()).emblem(e.id(), size);
    }

    /** Kit textures in use: on in the config and loaded. */
    static boolean active() { return HoloConfig.arcaneSkin() && current.ready(); }

    /** Theme of a section (player override or the section's family); null when nothing is loaded. */
    static ArcaneTheme theme(HoloCharacterScreen.Section s) {
        return current.forSection(s.id, HoloConfig.arcaneTheme());
    }

    /** Theme used by windows that are not sections (Display, popups). */
    static ArcaneTheme theme(String sectionId) {
        return current.forSection(sectionId, HoloConfig.arcaneTheme());
    }
}
