package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Variacao cosmetica por copia (Etapa 4.14). Deterministica: a mesma {@code cosmeticSeed} da sempre a mesma aparencia
 * ({@link #resolve}), em qualquer lado, depois de salvar/carregar ou trocar de dono. A semente cosmetica e separada da
 * mecanica: aparencia nao diz nada sobre a qualidade, a nao ser que a definicao ligue {@link #qualityGlow}. A cor so vai
 * para as camadas marcadas (mascara de tinta e camada emissiva do modelo), nunca para metal/couro da textura base;
 * nenhuma textura por instancia e gerada.
 *
 * @param gem             cor base da gema/brilho (ARGB, como inteiro: 0xFF4FE3FF)
 * @param secondary       cor secundaria (detalhes, particulas)
 * @param hueRange        variacao maxima do matiz, em graus (+-)
 * @param saturationRange variacao relativa da saturacao (+-, 0,1 = 10%)
 * @param brightnessRange variacao relativa do brilho (+-)
 * @param particleRange   variacao relativa da densidade/tamanho das particulas (+-)
 * @param variants        variantes predefinidas opcionais (sorteadas por peso; cada uma pode trocar a cor da gema)
 * @param qualityGlow     liga a cor a qualidade (copias melhores ficam um pouco mais brilhantes)
 */
public record RelicCosmeticDef(int gem, int secondary, float hueRange, float saturationRange, float brightnessRange,
                               float particleRange, List<Variant> variants, boolean qualityGlow, TintMode tintMode) {
    public RelicCosmeticDef(int gem, int secondary, float hueRange, float saturationRange, float brightnessRange,
                            float particleRange, List<Variant> variants, boolean qualityGlow) {
        this(gem, secondary, hueRange, saturationRange, brightnessRange, particleRange, variants, qualityGlow, TintMode.OVERLAY);
    }

    /**
     * Como a cor da copia chega a textura (Etapa 4.17). {@code overlay}: a mascara e desenhada por cima, tingida (as
     * reliquias de desenvolvimento). {@code colorize}: so os texels marcados nas mascaras (primaria e secundaria) trocam
     * matiz/saturacao, com o brilho original preservado (sombreamento do artista intacto); camada emissiva com a mesma
     * transformacao. A textura composta e feita uma vez por aparencia, num cache limitado do cliente.
     */
    public enum TintMode {
        OVERLAY, COLORIZE;
        public static final Codec<TintMode> CODEC = Codec.STRING.xmap(s -> {
            for (TintMode m : values()) if (m.name().equalsIgnoreCase(s)) return m;
            return OVERLAY;
        }, m -> m.name().toLowerCase(java.util.Locale.ROOT));
    }

    public record Variant(String id, int weight, int gem, int secondary) {
        public static final Codec<Variant> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Variant::id),
                Codec.INT.optionalFieldOf("weight", 1).forGetter(Variant::weight),
                RelicCodecs.COLOR.optionalFieldOf("gem", 0).forGetter(Variant::gem),
                RelicCodecs.COLOR.optionalFieldOf("secondary", 0).forGetter(Variant::secondary)
        ).apply(i, Variant::new));
    }

    /** Aparencia resolvida de uma copia. */
    public record Look(int gem, int secondary, float hueShift, float saturation, float brightness, String variant,
                       float particleScale) {}

    public static final RelicCosmeticDef DEFAULT = new RelicCosmeticDef(0xFF4FE3FF, 0xFFE6FBFF, 10F, 0.08F, 0.08F, 0.2F,
            List.of(), false);

    public static final Codec<RelicCosmeticDef> CODEC = RecordCodecBuilder.<RelicCosmeticDef>create(i -> i.group(
            RelicCodecs.COLOR.optionalFieldOf("gem", DEFAULT.gem()).forGetter(RelicCosmeticDef::gem),
            RelicCodecs.COLOR.optionalFieldOf("secondary", DEFAULT.secondary()).forGetter(RelicCosmeticDef::secondary),
            Codec.FLOAT.optionalFieldOf("hue_range", DEFAULT.hueRange()).forGetter(RelicCosmeticDef::hueRange),
            Codec.FLOAT.optionalFieldOf("saturation_range", DEFAULT.saturationRange()).forGetter(RelicCosmeticDef::saturationRange),
            Codec.FLOAT.optionalFieldOf("brightness_range", DEFAULT.brightnessRange()).forGetter(RelicCosmeticDef::brightnessRange),
            Codec.FLOAT.optionalFieldOf("particle_range", DEFAULT.particleRange()).forGetter(RelicCosmeticDef::particleRange),
            Variant.CODEC.listOf().optionalFieldOf("variants", List.of()).forGetter(RelicCosmeticDef::variants),
            Codec.BOOL.optionalFieldOf("quality_glow", false).forGetter(RelicCosmeticDef::qualityGlow),
            TintMode.CODEC.optionalFieldOf("tint_mode", TintMode.OVERLAY).forGetter(RelicCosmeticDef::tintMode)
    ).apply(i, RelicCosmeticDef::new)).validate(c -> c.problem() == null ? DataResult.success(c) : DataResult.error(c::problem));

    public RelicCosmeticDef { variants = List.copyOf(variants); }

    public String problem() {
        if (hueRange < 0 || hueRange > 60) return "cosmetic.hue_range must be in [0, 60] (subtle by default)";
        if (saturationRange < 0 || saturationRange > 0.5F || brightnessRange < 0 || brightnessRange > 0.5F) {
            return "cosmetic.saturation_range/brightness_range must be in [0, 0.5]";
        }
        if (particleRange < 0 || particleRange > 1) return "cosmetic.particle_range must be in [0, 1]";
        for (Variant v : variants) if (v.weight() <= 0) return "cosmetic variant " + v.id() + ": weight must be > 0";
        return null;
    }

    /** Aparencia deterministica da semente cosmetica (e da qualidade, so se {@link #qualityGlow}). */
    public Look resolve(long cosmeticSeed, double quality) {
        SplittableRandom r = new SplittableRandom(cosmeticSeed);
        String variantId = "";
        int baseGem = gem, baseSecondary = secondary;
        if (!variants.isEmpty()) {
            int total = 0;
            for (Variant v : variants) total += v.weight();
            int pick = r.nextInt(total);
            for (Variant v : variants) {
                pick -= v.weight();
                if (pick < 0) {
                    variantId = v.id();
                    if (v.gem() != 0) baseGem = v.gem();
                    if (v.secondary() != 0) baseSecondary = v.secondary();
                    break;
                }
            }
        }
        float hue = (float) ((r.nextDouble() * 2 - 1) * hueRange);
        float sat = (float) (1 + (r.nextDouble() * 2 - 1) * saturationRange);
        float bri = (float) (1 + (r.nextDouble() * 2 - 1) * brightnessRange);
        float particles = (float) (1 + (r.nextDouble() * 2 - 1) * particleRange);
        if (qualityGlow) bri += (float) (0.12 * (quality - 0.5));
        return new Look(shift(baseGem, hue, sat, bri), shift(baseSecondary, hue * 0.5F, sat, 1F + (bri - 1F) * 0.5F),
                hue, sat, bri, variantId, particles);
    }

    /** Desloca o matiz (graus) e multiplica saturacao/brilho de uma cor ARGB (HSV puro, sem java.awt). */
    public static int shift(int argb, float hueDegrees, float satMul, float briMul) {
        float r = ((argb >> 16) & 255) / 255F, g = ((argb >> 8) & 255) / 255F, b = (argb & 255) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = 0;
        if (d > 1e-6F) {
            if (max == r) h = ((g - b) / d) % 6F;
            else if (max == g) h = (b - r) / d + 2F;
            else h = (r - g) / d + 4F;
            h *= 60F;
        }
        float s = max <= 0 ? 0 : d / max, v = max;
        h = ((h + hueDegrees) % 360F + 360F) % 360F;
        s = Math.max(0, Math.min(1, s * satMul));
        v = Math.max(0, Math.min(1, v * briMul));
        float c = v * s, x = c * (1 - Math.abs((h / 60F) % 2F - 1)), m = v - c;
        float rr, gg, bb;
        int sector = (int) (h / 60F) % 6;
        switch (sector) {
            case 0 -> { rr = c; gg = x; bb = 0; }
            case 1 -> { rr = x; gg = c; bb = 0; }
            case 2 -> { rr = 0; gg = c; bb = x; }
            case 3 -> { rr = 0; gg = x; bb = c; }
            case 4 -> { rr = x; gg = 0; bb = c; }
            default -> { rr = c; gg = 0; bb = x; }
        }
        return (argb & 0xFF000000) | (Math.round((rr + m) * 255) << 16) | (Math.round((gg + m) * 255) << 8) | Math.round((bb + m) * 255);
    }
}
