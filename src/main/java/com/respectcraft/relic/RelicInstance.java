package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * Uma copia individual de reliquia (Etapa 4.14), gravada como Data Component {@code respectcraft:relic} da pilha do item
 * {@code respectcraft:relic}. Imutavel: mudar algo = gravar uma copia nova na pilha (pelo {@code RelicService}).
 * Duas copias do mesmo tipo sao completamente independentes.
 *
 * <p>Separacoes pedidas: identidade interna ({@link #instanceId}), realidade de origem ({@link #origin}, so lore),
 * RNG mecanico ({@link #seed} + {@link #rolls}, gerados UMA vez no servidor) e RNG cosmetico ({@link #cosmeticSeed}).
 * Nada aqui e sorteado de novo ao equipar, mover, sair, reiniciar, trocar de dimensao ou abrir o menu: a copia so ganha
 * rolagens novas na migracao de uma definicao que acrescentou stats ({@link RelicMigration}), e essas vem da mesma semente.
 *
 * @param instanceId   identidade unica da copia
 * @param definition   tipo ({@link RelicDefinition#id})
 * @param defVersion   versao da definicao quando a copia foi gerada/migrada
 * @param origin       realidade de origem (digitos, texto; vazio = sem essa convencao)
 * @param seed         semente das rolagens mecanicas
 * @param cosmeticSeed semente da aparencia
 * @param rolls        rolagem por stat: qualidade bruta e valor intrinseco gravado
 * @param xp           experiencia da copia
 * @param state        estado persistente das habilidades (recargas, cargas, energia guardada, modo...) e do anti-farm
 * @param acquired     de onde veio
 * @param flags        {@link #FAVORITE}, {@link #PROTECTED}
 * @param specializations Etapa 4.18.1: caminhos de especializacao escolhidos, na ordem (gravados; um caminho que a
 *                     definicao nao conhece mais fica gravado, mas nao age — {@link RelicProgression#specializations})
 */
public record RelicInstance(UUID instanceId, ResourceLocation definition, int defVersion, String origin, long seed,
                            long cosmeticSeed, Map<String, Roll> rolls, int xp, Map<String, Double> state,
                            Acquisition acquired, int flags, List<String> specializations) {
    public static final int FAVORITE = 1, PROTECTED = 2;
    /** Limite de especializacoes gravadas numa copia (tiers * folga). */
    public static final int MAX_SPECIALIZATIONS = 8;

    /** Formato anterior a Etapa 4.18.1 (sem especializacoes). */
    public RelicInstance(UUID instanceId, ResourceLocation definition, int defVersion, String origin, long seed, long cosmeticSeed,
                         Map<String, Roll> rolls, int xp, Map<String, Double> state, Acquisition acquired, int flags) {
        this(instanceId, definition, defVersion, origin, seed, cosmeticSeed, rolls, xp, state, acquired, flags, List.of());
    }

    /** Rolagem de um stat: qualidade (0..1, direcao boa) e o valor intrinseco. */
    public record Roll(double q, double value) {
        public static final Codec<Roll> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("q").forGetter(Roll::q),
                Codec.DOUBLE.fieldOf("value").forGetter(Roll::value)).apply(i, Roll::new));
    }

    /** Metadado de aquisicao: fonte ({@code command}, {@code loot:<tabela>}, {@code boss:<id>}...), hora de jogo e quem achou. */
    public record Acquisition(String source, long gameTime, String finder) {
        public static final Acquisition UNKNOWN = new Acquisition("unknown", 0L, "");
        public static final Codec<Acquisition> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("source", "unknown").forGetter(Acquisition::source),
                Codec.LONG.optionalFieldOf("time", 0L).forGetter(Acquisition::gameTime),
                Codec.STRING.optionalFieldOf("finder", "").forGetter(Acquisition::finder)).apply(i, Acquisition::new));
    }

    public static final Codec<RelicInstance> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("instance").forGetter(RelicInstance::instanceId),
            ResourceLocation.CODEC.fieldOf("relic").forGetter(RelicInstance::definition),
            Codec.INT.optionalFieldOf("version", 1).forGetter(RelicInstance::defVersion),
            Codec.STRING.optionalFieldOf("origin", "").forGetter(RelicInstance::origin),
            Codec.LONG.fieldOf("seed").forGetter(RelicInstance::seed),
            Codec.LONG.fieldOf("cosmetic_seed").forGetter(RelicInstance::cosmeticSeed),
            Codec.unboundedMap(Codec.STRING, Roll.CODEC).optionalFieldOf("rolls", Map.of()).forGetter(RelicInstance::rolls),
            Codec.INT.optionalFieldOf("xp", 0).forGetter(RelicInstance::xp),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("state", Map.of()).forGetter(RelicInstance::state),
            Acquisition.CODEC.optionalFieldOf("acquired", Acquisition.UNKNOWN).forGetter(RelicInstance::acquired),
            Codec.INT.optionalFieldOf("flags", 0).forGetter(RelicInstance::flags),
            Codec.STRING.listOf().optionalFieldOf("specializations", List.of()).forGetter(RelicInstance::specializations)
    ).apply(i, RelicInstance::new));

    /** Rede: compacto e sem registries (so tipos simples). */
    public static final StreamCodec<ByteBuf, RelicInstance> STREAM_CODEC = StreamCodec.of(RelicInstance::write, RelicInstance::read);

    public RelicInstance {
        rolls = Map.copyOf(new LinkedHashMap<>(rolls));
        state = Map.copyOf(state);
        if (origin == null) origin = "";
        if (acquired == null) acquired = Acquisition.UNKNOWN;
        specializations = specializations == null ? List.of()
                : List.copyOf(specializations.size() > MAX_SPECIALIZATIONS ? specializations.subList(0, MAX_SPECIALIZATIONS) : specializations);
        if (xp < 0) xp = 0;
    }

    private static void write(ByteBuf raw, RelicInstance r) {
        FriendlyByteBuf buf = new FriendlyByteBuf(raw);
        buf.writeUUID(r.instanceId());
        buf.writeResourceLocation(r.definition());
        buf.writeVarInt(r.defVersion());
        buf.writeUtf(r.origin(), RelicOriginDef.MAX_DIGITS);
        buf.writeLong(r.seed());
        buf.writeLong(r.cosmeticSeed());
        buf.writeVarInt(r.rolls().size());
        r.rolls().forEach((k, v) -> {
            buf.writeUtf(k, 64);
            buf.writeDouble(v.q());
            buf.writeDouble(v.value());
        });
        buf.writeVarInt(r.xp());
        buf.writeVarInt(r.state().size());
        r.state().forEach((k, v) -> {
            buf.writeUtf(k, 96);
            buf.writeDouble(v);
        });
        buf.writeUtf(r.acquired().source(), 128);
        buf.writeLong(r.acquired().gameTime());
        buf.writeUtf(r.acquired().finder(), 64);
        buf.writeVarInt(r.flags());
        buf.writeVarInt(r.specializations().size());
        for (String sp : r.specializations()) buf.writeUtf(sp, 64);
    }

    private static RelicInstance read(ByteBuf raw) {
        FriendlyByteBuf buf = new FriendlyByteBuf(raw);
        UUID id = buf.readUUID();
        ResourceLocation def = buf.readResourceLocation();
        int version = buf.readVarInt();
        String origin = buf.readUtf(RelicOriginDef.MAX_DIGITS);
        long seed = buf.readLong(), cosmetic = buf.readLong();
        int n = Math.min(buf.readVarInt(), 64);
        Map<String, Roll> rolls = new LinkedHashMap<>();
        for (int k = 0; k < n; k++) rolls.put(buf.readUtf(64), new Roll(buf.readDouble(), buf.readDouble()));
        int xp = buf.readVarInt();
        int m = Math.min(buf.readVarInt(), 128);
        Map<String, Double> state = new HashMap<>();
        for (int k = 0; k < m; k++) state.put(buf.readUtf(96), buf.readDouble());
        Acquisition acq = new Acquisition(buf.readUtf(128), buf.readLong(), buf.readUtf(64));
        int flags = buf.readVarInt();
        int ns = Math.min(buf.readVarInt(), MAX_SPECIALIZATIONS);
        List<String> specs = new java.util.ArrayList<>(ns);
        for (int k = 0; k < ns; k++) specs.add(buf.readUtf(64));
        return new RelicInstance(id, def, version, origin, seed, cosmetic, rolls, xp, state, acq, flags, specs);
    }

    public boolean favorite() { return (flags & FAVORITE) != 0; }
    public boolean protectedFlag() { return (flags & PROTECTED) != 0; }
    public String shortId() { return instanceId.toString().substring(0, 8); }

    public RelicInstance withState(Map<String, Double> next) {
        return new RelicInstance(instanceId, definition, defVersion, origin, seed, cosmeticSeed, rolls, xp, next, acquired, flags, specializations);
    }

    public RelicInstance withState(String key, double value) {
        Map<String, Double> next = new HashMap<>(state);
        next.put(key, value);
        return withState(next);
    }

    public RelicInstance withXp(int newXp) {
        return new RelicInstance(instanceId, definition, defVersion, origin, seed, cosmeticSeed, rolls, Math.max(0, newXp), state, acquired, flags, specializations);
    }

    public RelicInstance withFlags(int newFlags) {
        return new RelicInstance(instanceId, definition, defVersion, origin, seed, cosmeticSeed, rolls, xp, state, acquired, newFlags, specializations);
    }

    public RelicInstance withRolls(int version, Map<String, Roll> newRolls) {
        return new RelicInstance(instanceId, definition, version, origin, seed, cosmeticSeed, newRolls, xp, state, acquired, flags, specializations);
    }

    /**
     * Mesma copia com outra identidade (Etapa 4.18.0): so para a mesma identidade aparecer duas vezes (pilha duplicada
     * por fora). Rolagens, sementes, origem, XP, estado e marcadores ficam identicos — nada e sorteado de novo.
     */
    public RelicInstance withInstanceId(UUID next) {
        return new RelicInstance(next, definition, defVersion, origin, seed, cosmeticSeed, rolls, xp, state, acquired, flags, specializations);
    }

    /** Etapa 4.18.1: mesma copia com estas especializacoes (rolagens, sementes e XP intactas). */
    public RelicInstance withSpecializations(List<String> next) {
        return new RelicInstance(instanceId, definition, defVersion, origin, seed, cosmeticSeed, rolls, xp, state, acquired, flags, next);
    }

    public double stateOr(String key, double fallback) { return state.getOrDefault(key, fallback); }
}
