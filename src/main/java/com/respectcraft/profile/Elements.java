package com.respectcraft.profile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registro dos Elements (Etapa 4.14). O sorteio nunca usa uma lista fixa: le {@link #catalog()}, montado a partir do
 * registro. Os 18 elementos do RespectCraft sao registrados aqui; um addon registra os seus com {@link #register}
 * <b>no construtor do mod</b>, igual no cliente e no servidor (o sorteio e o servidor, mas o cliente precisa do
 * mesmo registro para mostrar nome, raridade e cor). Ids sao gravados na ficha: um Element de addon removido volta
 * como "desconhecido" (a ficha guarda o id e nada quebra). Puro: sem classes do Minecraft.
 */
public final class Elements {
    private static final Map<String, Element> REGISTRY = new LinkedHashMap<>();
    private static volatile ElementCatalog catalog;

    // COMMON
    public static final Element FIRE = builtin("fire", ElementRarity.COMMON, 0xFFFF6A2B);
    public static final Element WATER = builtin("water", ElementRarity.COMMON, 0xFF3B8BEB);
    public static final Element EARTH = builtin("earth", ElementRarity.COMMON, 0xFF8B6A3E);
    public static final Element ICE = builtin("ice", ElementRarity.COMMON, 0xFF9FE3F5);
    // UNCOMMON
    /** Eletricidade natural, velocidade e descargas. */
    public static final Element LIGHTNING = builtin("lightning", ElementRarity.UNCOMMON, 0xFFFFE347);
    public static final Element CRYSTAL = builtin("crystal", ElementRarity.UNCOMMON, 0xFFC99CFF);
    public static final Element POISON = builtin("poison", ElementRarity.UNCOMMON, 0xFF7BD13B);
    // RARE
    public static final Element BLOOD = builtin("blood", ElementRarity.RARE, 0xFFB3122E);
    /** Energia tecnologica: circuitos, dispositivos e controle territorial. */
    public static final Element REDSTONE = builtin("redstone", ElementRarity.RARE, 0xFFE0261B);
    public static final Element LIGHT = builtin("light", ElementRarity.RARE, 0xFFFFF4C2);
    // EPIC
    public static final Element SCULK = builtin("sculk", ElementRarity.EPIC, 0xFF0F6E78);
    public static final Element WITHER = builtin("wither", ElementRarity.EPIC, 0xFF3A3A3A);
    public static final Element ENDER = builtin("ender", ElementRarity.EPIC, 0xFF2BB59A);
    // LEGENDARY
    public static final Element SHADOW = builtin("shadow", ElementRarity.LEGENDARY, 0xFF4A3A6B);
    public static final Element GRAVITY = builtin("gravity", ElementRarity.LEGENDARY, 0xFF6E7BFF);
    public static final Element DRAGON = builtin("dragon", ElementRarity.LEGENDARY, 0xFFB14BE8);
    // MYTHIC
    public static final Element VOID = builtin("void", ElementRarity.MYTHIC, 0xFF1A0F2E);
    public static final Element TIME = builtin("time", ElementRarity.MYTHIC, 0xFFE8C15A);

    /** Os 18 elementos do RespectCraft, na ordem de registro. */
    public static final List<Element> BUILTIN = List.of(FIRE, WATER, EARTH, ICE, LIGHTNING, CRYSTAL, POISON, BLOOD,
            REDSTONE, LIGHT, SCULK, WITHER, ENDER, SHADOW, GRAVITY, DRAGON, VOID, TIME);

    private Elements() {}

    private static Element builtin(String path, ElementRarity rarity, int color) {
        return register(Element.of("respectcraft:" + path, rarity, color));
    }

    /** Registra um Element (addons: no construtor do mod, nos dois lados). Id repetido lanca excecao. */
    public static synchronized Element register(Element element) {
        if (REGISTRY.putIfAbsent(element.id(), element) != null) {
            throw new IllegalStateException("Duplicate element: " + element.id());
        }
        catalog = null;
        return element;
    }

    /** Element com esse id (sem namespace = {@code respectcraft}); null se nao registrado. */
    public static Element get(String id) {
        String key = Element.normalizeId(id);
        return key == null ? null : REGISTRY.get(key);
    }

    public static synchronized List<Element> all() { return List.copyOf(REGISTRY.values()); }

    /** Catalogo do sorteio com tudo o que esta registrado agora. */
    public static ElementCatalog catalog() {
        ElementCatalog current = catalog;
        if (current == null) {
            synchronized (Elements.class) {
                current = catalog;
                if (current == null) catalog = current = ElementCatalog.of(new ArrayList<>(REGISTRY.values()));
            }
        }
        return current;
    }

    /** Ids registrados, em ordem (para comandos e diagnostico). */
    public static List<String> ids() {
        List<String> ids = new ArrayList<>();
        for (Element element : all()) ids.add(element.id());
        return Collections.unmodifiableList(ids);
    }

    public static void bootstrap() {}
}
