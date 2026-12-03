package com.respectcraft.profile;

import java.util.Locale;

/**
 * Elemento sorteado pela roleta de nascimento (Etapa 4.14, Core Rebirth; substitui as antigas Specialities). Dado
 * puro e imutavel: id com namespace ({@code respectcraft:fire}), raridade, cor do icone provisorio e elegibilidade
 * por corpo (hoje todos {@code ALL}). Os elementos ativos ficam no registro {@link Elements}: os 18 do RespectCraft
 * sao registrados la e addons registram os proprios com {@link Elements#register}.
 *
 * <p>O id completo e gravado na ficha ({@code birth_element}/{@code current_element}): nao renomeie. Nome e descricao
 * ficam no lang ({@code element.<namespace>.<path>} e {@code .desc}). <b>Nenhum Element tem habilidade, perk ou
 * modificador ainda</b>: as habilidades elementais virao depois, pela infraestrutura de habilidades. Puro: sem
 * classes do Minecraft.
 *
 * @param id          id completo {@code namespace:path} (minusculas, {@code [a-z0-9_./-]})
 * @param rarity      raridade (o sorteio escolhe a raridade primeiro e depois um Element dela)
 * @param color       cor ARGB do icone provisorio (sem arte definitiva ainda)
 * @param eligibility quem pode receber o Element num sorteio novo
 */
public record Element(String id, ElementRarity rarity, int color, BirthTrait.Eligibility eligibility) {
    /** Limite do id na rede e no save. */
    public static final int MAX_ID_LENGTH = 64;

    public Element {
        id = normalizeId(id);
        if (id == null) throw new IllegalArgumentException("invalid element id");
        if (rarity == null) throw new IllegalArgumentException("element without rarity: " + id);
        if (eligibility == null) eligibility = BirthTrait.Eligibility.ALL;
    }

    public static Element of(String id, ElementRarity rarity, int color) {
        return new Element(id, rarity, color, BirthTrait.Eligibility.ALL);
    }

    public String namespace() { return id.substring(0, id.indexOf(':')); }
    public String path() { return id.substring(id.indexOf(':') + 1); }
    public boolean eligibleFor(BirthTrait.Body body) { return eligibility.allows(body); }
    public String translationKey() { return "element." + namespace() + "." + path().replace('/', '.'); }

    /** Element registrado com esse id (sem namespace = {@code respectcraft}); null se nao existe (ex.: addon ausente). */
    public static Element byId(String id) { return Elements.get(id); }

    /**
     * Id normalizado {@code namespace:path}; sem namespace vale {@code respectcraft}. Null se invalido (vazio,
     * longo demais ou com caracteres fora de {@code [a-z0-9_.-]} no namespace e {@code [a-z0-9_./-]} no path).
     */
    public static String normalizeId(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > MAX_ID_LENGTH) return null;
        String id = raw.toLowerCase(Locale.ROOT).equals(raw) ? raw : null;
        if (id == null) return null;
        int colon = id.indexOf(':');
        String ns = colon < 0 ? "respectcraft" : id.substring(0, colon);
        String path = colon < 0 ? id : id.substring(colon + 1);
        if (ns.isEmpty() || path.isEmpty() || !ns.matches("[a-z0-9_.-]+") || !path.matches("[a-z0-9_./-]+")) return null;
        String full = ns + ":" + path;
        return full.length() > MAX_ID_LENGTH ? null : full;
    }
}
