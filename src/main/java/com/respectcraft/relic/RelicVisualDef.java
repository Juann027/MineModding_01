package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import org.joml.Vector3f;

/**
 * Perfil visual de uma reliquia (Etapa 4.14): icone no menu/inventario e os elementos fisicos desenhados no jogador
 * quando ela esta EQUIPADA (guardada nunca aparece). Cada elemento e um modelo Blockbench/GeckoLib ({@code .geo.json})
 * preso a um {@link RelicAnchor}, com deslocamento, rotacao e escala em pixels do modelo do jogador, textura base,
 * mascara de tinta (so as areas a tingir com a cor da copia) e camada emissiva opcionais, particulas opcionais e
 * estados animados procedurais (repouso: flutuar/girar; ativada: pulso; recarga: brilho reduzido).
 *
 * @param icon           indice do icone do item ({@code respectcraft:relic_icon} nas overrides do modelo do item)
 * @param elements       elementos fisicos (podem ser varios por reliquia)
 * @param renderDistance distancia maxima (blocos) para desenhar em outros jogadores
 * @param conflict       o que fazer quando outro elemento ja ocupa o ancora: {@code shift} (desloca um pouco),
 *                       {@code fallback} (usa o ancora reserva, senao desloca) ou {@code hide} (nao desenha este
 *                       elemento). So visual: a jogabilidade nunca e desligada por conflito cosmetico.
 */
public record RelicVisualDef(int icon, List<Element> elements, double renderDistance, Conflict conflict) {
    public enum Conflict {
        SHIFT, FALLBACK, HIDE;
        public static final Codec<Conflict> CODEC = Codec.STRING.xmap(s -> {
            for (Conflict c : values()) if (c.name().equalsIgnoreCase(s)) return c;
            return SHIFT;
        }, c -> c.name().toLowerCase(Locale.ROOT));
    }

    /** Qualidade grafica minima para o elemento aparecer (config de cliente). */
    public enum Detail {
        LOW, MEDIUM, HIGH;
        public static final Codec<Detail> CODEC = Codec.STRING.xmap(s -> {
            for (Detail d : values()) if (d.name().equalsIgnoreCase(s)) return d;
            return LOW;
        }, d -> d.name().toLowerCase(Locale.ROOT));
    }

    /** Particulas do elemento: tipo vanilla simples, intervalo em ticks (sempre limitado) e se usam a cor da copia. */
    public record Particles(ResourceLocation type, int interval, boolean tinted) {
        public static final Codec<Particles> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("type").forGetter(Particles::type),
                Codec.INT.optionalFieldOf("interval", 10).forGetter(Particles::interval),
                Codec.BOOL.optionalFieldOf("tinted", true).forGetter(Particles::tinted)).apply(i, Particles::new));
    }

    /**
     * Um elemento fisico.
     *
     * @param socket      nome do socket quando {@code anchor = socket}
     * @param fallback    ancora reserva em caso de conflito
     * @param model       {@code .geo.json} (GeckoLib, exportado do Blockbench)
     * @param texture     textura base (nunca tingida)
     * @param tintMask    textura so com as areas tingiveis (gema, brilho) em tons de cinza; tingida pela cor da copia
     * @param emissive    camada emissiva (brilho cheio), tingida pela cor da copia
     * @param offset      deslocamento em pixels a partir do ancora (x direita do jogador, y para cima, z para frente)
     * @param rotation    rotacao em graus (x, y, z)
     * @param scale       escala
     * @param bob         amplitude de flutuacao (pixels) no repouso
     * @param spin        giro no repouso (graus por tick)
     * @param orbitRadius raio da orbita (pixels; ancora orbit)
     * @param orbitSpeed  velocidade da orbita (graus por tick)
     * @param particles   particulas opcionais
     * @param detail      qualidade minima para aparecer
     */
    public record Element(String id, RelicAnchor anchor, Optional<String> socket, Optional<RelicAnchor> fallback,
                          ResourceLocation model, ResourceLocation texture, Optional<ResourceLocation> tintMask,
                          Optional<ResourceLocation> emissive, Vector3f offset, Vector3f rotation, float scale, float bob,
                          float spin, float orbitRadius, float orbitSpeed, Optional<Particles> particles, Detail detail) {
        // RecordCodecBuilder aceita no maximo 16 campos: os de movimento vao num sub-objeto "motion".
        record Motion(float bob, float spin, float orbitRadius, float orbitSpeed) {
            static final Motion NONE = new Motion(0F, 0F, 10F, 3F);
            static final Codec<Motion> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.FLOAT.optionalFieldOf("bob", 0F).forGetter(Motion::bob),
                    Codec.FLOAT.optionalFieldOf("spin", 0F).forGetter(Motion::spin),
                    Codec.FLOAT.optionalFieldOf("orbit_radius", 10F).forGetter(Motion::orbitRadius),
                    Codec.FLOAT.optionalFieldOf("orbit_speed", 3F).forGetter(Motion::orbitSpeed)).apply(i, Motion::new));
        }

        private static final Vector3f ZERO = new Vector3f();

        public static final Codec<Element> CODEC = RecordCodecBuilder.<Element>create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Element::id),
                RelicAnchor.CODEC.fieldOf("anchor").forGetter(Element::anchor),
                Codec.STRING.optionalFieldOf("socket").forGetter(Element::socket),
                RelicAnchor.CODEC.optionalFieldOf("fallback").forGetter(Element::fallback),
                ResourceLocation.CODEC.fieldOf("model").forGetter(Element::model),
                ResourceLocation.CODEC.fieldOf("texture").forGetter(Element::texture),
                ResourceLocation.CODEC.optionalFieldOf("tint_mask").forGetter(Element::tintMask),
                ResourceLocation.CODEC.optionalFieldOf("emissive").forGetter(Element::emissive),
                ExtraCodecs.VECTOR3F.optionalFieldOf("offset", ZERO).forGetter(Element::offset),
                ExtraCodecs.VECTOR3F.optionalFieldOf("rotation", ZERO).forGetter(Element::rotation),
                Codec.FLOAT.optionalFieldOf("scale", 1F).forGetter(Element::scale),
                Motion.CODEC.optionalFieldOf("motion", Motion.NONE).forGetter(e -> new Motion(e.bob(), e.spin(), e.orbitRadius(), e.orbitSpeed())),
                Particles.CODEC.optionalFieldOf("particles").forGetter(Element::particles),
                Detail.CODEC.optionalFieldOf("detail", Detail.LOW).forGetter(Element::detail)
        ).apply(i, (id, anchor, socket, fallback, model, texture, tint, emissive, offset, rotation, scale, motion, particles, detail) ->
                new Element(id, anchor, socket, fallback, model, texture, tint, emissive, offset, rotation, scale,
                        motion.bob(), motion.spin(), motion.orbitRadius(), motion.orbitSpeed(), particles, detail)))
                .validate(e -> e.problem() == null ? DataResult.success(e) : DataResult.error(e::problem));

        public String problem() {
            if (anchor == RelicAnchor.SOCKET && socket.isEmpty()) return "visual element " + id + ": anchor socket needs 'socket'";
            if (!(scale > 0) || scale > 4) return "visual element " + id + ": scale must be in (0, 4]";
            if (Math.abs(offset.x()) > 48 || Math.abs(offset.y()) > 48 || Math.abs(offset.z()) > 48) {
                return "visual element " + id + ": offset must stay within 48 px of the anchor";
            }
            if (particles.isPresent() && particles.get().interval() < 2) return "visual element " + id + ": particle interval must be >= 2 ticks";
            return null;
        }
    }

    public static final RelicVisualDef NONE = new RelicVisualDef(0, List.of(), 48, Conflict.SHIFT);

    public static final Codec<RelicVisualDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("icon", 0).forGetter(RelicVisualDef::icon),
            Element.CODEC.listOf().optionalFieldOf("elements", List.of()).forGetter(RelicVisualDef::elements),
            Codec.DOUBLE.optionalFieldOf("render_distance", 48.0).forGetter(RelicVisualDef::renderDistance),
            Conflict.CODEC.optionalFieldOf("conflict", Conflict.SHIFT).forGetter(RelicVisualDef::conflict)
    ).apply(i, RelicVisualDef::new));

    public RelicVisualDef { elements = List.copyOf(elements); }
}
