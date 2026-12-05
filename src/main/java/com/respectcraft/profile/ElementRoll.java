package com.respectcraft.profile;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Sorteio do Element (servidor autoritativo): primeiro a raridade pela {@link ElementOdds}, depois um
 * Element <i>dentro</i> dessa raridade (uniforme). O corpo do personagem nunca entra no sorteio (Etapa 4.14.1).
 *
 * <p>Sem redistribuicao silenciosa: se a raridade sorteada nao tem Element elegivel, o resultado fica com essa
 * raridade, sem Element e com {@link Status#NO_ELEMENT_IN_RARITY}. Nunca se sorteia de novo nem se cai para
 * outra raridade. (No catalogo oficial toda raridade tem Element: o autoteste confere.) Puro.
 */
public final class ElementRoll {
    private ElementRoll() {}

    public enum Status {
        /** Raridade e Element sorteadas. */
        ROLLED,
        /** A raridade sorteada nao tem Element cadastrado. */
        NO_ELEMENT_IN_RARITY
    }

    /** {@code element} e null quando {@code status == NO_ELEMENT_IN_RARITY}. */
    public record Result(ElementRarity rarity, Element element, Status status) {
        public boolean hasElement() { return element != null; }
    }

    public static Result roll(RandomGenerator random, ElementOdds odds, ElementCatalog catalog) {
        ElementRarity rarity = odds.roll(random);
        return pickWithin(random, rarity, catalog);
    }

    /**
     * Segunda etapa do sorteio: Element dentro da raridade ja sorteada. Tambem e o caminho do teste
     * administrativo que forca uma raridade ({@code /respectcraft admin roulette <player> <rarity>}).
     */
    public static Result pickWithin(RandomGenerator random, ElementRarity rarity, ElementCatalog catalog) {
        List<Element> eligible = catalog.inRarity(rarity);
        if (eligible.isEmpty()) return new Result(rarity, null, Status.NO_ELEMENT_IN_RARITY);
        return new Result(rarity, eligible.get(random.nextInt(eligible.size())), Status.ROLLED);
    }
}
