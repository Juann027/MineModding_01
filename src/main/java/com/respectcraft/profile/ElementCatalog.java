package com.respectcraft.profile;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Catalogo de Elements usado pelo sorteio: lista imutavel agrupada por raridade. O catalogo ativo vem do registro
 * ({@link Elements#catalog()}: os 18 elementos do RespectCraft mais os de addons); os testes montam catalogos
 * parciais com {@link #of} para provar que uma raridade vazia nao e redistribuida. Puro.
 */
public final class ElementCatalog {
    private final List<Element> all;
    private final Map<ElementRarity, List<Element>> byRarity;

    private ElementCatalog(List<Element> all) {
        this.all = List.copyOf(all);
        Map<ElementRarity, List<Element>> map = new EnumMap<>(ElementRarity.class);
        for (ElementRarity rarity : ElementRarity.values()) map.put(rarity, new ArrayList<>());
        for (Element element : this.all) map.get(element.rarity()).add(element);
        map.replaceAll((rarity, list) -> List.copyOf(list));
        this.byRarity = map;
    }

    /** Catalogo com os Elements dados, na ordem dada (duplicatas, inclusive de id, sao recusadas). */
    public static ElementCatalog of(List<Element> elements) {
        if (new LinkedHashSet<>(elements.stream().map(Element::id).toList()).size() != elements.size()) {
            throw new IllegalArgumentException("duplicate element in catalog");
        }
        return new ElementCatalog(elements);
    }

    public List<Element> all() { return all; }
    public boolean isEmpty() { return all.isEmpty(); }
    public List<Element> inRarity(ElementRarity rarity) { return byRarity.get(rarity); }

    /** Elements da raridade que o corpo pode receber, na ordem do catalogo. */
    public List<Element> eligible(ElementRarity rarity, BirthTrait.Body body) {
        List<Element> out = new ArrayList<>();
        for (Element element : inRarity(rarity)) if (element.eligibleFor(body)) out.add(element);
        return out;
    }
}
