package com.respectcraft.relic.forge.fusion;

import com.respectcraft.relic.forge.ForgeRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * Cena de uma fusao ja aplicada (Etapa 4.18.3): o que os clientes perto da bancada precisam para tocar a cinematica.
 * Montada pelo {@code ForgeService} <b>depois</b> do commit e enviada a quem acompanha o chunk; o cliente nunca a usa
 * para decidir nada. So aparencia das copias (definicao, semente cosmetica, qualidade, estagio visual) — nunca ids,
 * rolagens ou XP de ninguem. {@code start} = tick do mundo do commit (relogio do servidor: quem chega atrasado entra no
 * meio da cena, como os clips da bancada).
 */
public record FusionScene(BlockPos pos, ResourceLocation profile, double scale, long start, FusionTimeline timeline, double phase,
                          List<Part> ingredients, Part result, int resultLevel, boolean evolve) {
    public static final int MAX_PARTS = ForgeRecipe.MAX_INPUTS;

    public FusionScene {
        ingredients = List.copyOf(ingredients);
    }

    /** Aparencia de uma copia na cena. {@code consumed}: entra na convergencia; retida volta para a origem. */
    public record Part(ResourceLocation definition, long cosmeticSeed, float quality, int visualStage, boolean consumed) {
        public static final StreamCodec<FriendlyByteBuf, Part> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeResourceLocation(p.definition);
            buf.writeLong(p.cosmeticSeed);
            buf.writeFloat(p.quality);
            buf.writeVarInt(p.visualStage + 1);
            buf.writeBoolean(p.consumed);
        }, buf -> new Part(buf.readResourceLocation(), buf.readLong(), clamp(buf.readFloat()), buf.readVarInt() - 1, buf.readBoolean()));

        private static float clamp(float q) { return Float.isFinite(q) ? Math.max(0F, Math.min(1F, q)) : 0F; }
    }

    public static final StreamCodec<FriendlyByteBuf, FusionTimeline> TIMELINE = StreamCodec.of((buf, t) -> {
        buf.writeVarInt(t.present());
        buf.writeVarInt(t.converge());
        buf.writeVarInt(t.resonate());
        buf.writeVarInt(t.impact());
        buf.writeVarInt(t.reveal());
        buf.writeVarInt(t.linger());
    }, buf -> {
        int[] v = new int[6];
        for (int k = 0; k < 6; k++) v[k] = Math.max(1, Math.min(FusionTimeline.MAX_TOTAL, buf.readVarInt()));
        return new FusionTimeline(v[0], v[1], v[2], v[3], v[4], v[5]);
    });

    public static final StreamCodec<FriendlyByteBuf, FusionScene> CODEC = StreamCodec.of((buf, s) -> {
        buf.writeBlockPos(s.pos);
        buf.writeResourceLocation(s.profile);
        buf.writeDouble(s.scale);
        buf.writeLong(s.start);
        TIMELINE.encode(buf, s.timeline);
        buf.writeDouble(s.phase);
        buf.writeVarInt(s.ingredients.size());
        for (Part p : s.ingredients) Part.CODEC.encode(buf, p);
        Part.CODEC.encode(buf, s.result);
        buf.writeVarInt(s.resultLevel);
        buf.writeBoolean(s.evolve);
    }, buf -> {
        BlockPos pos = buf.readBlockPos();
        ResourceLocation profile = buf.readResourceLocation();
        double scale = FusionTimeline.clampScale(buf.readDouble());
        long start = buf.readLong();
        FusionTimeline timeline = TIMELINE.decode(buf);
        double phase = buf.readDouble();
        int n = buf.readVarInt();
        if (n < 0 || n > MAX_PARTS) throw new IllegalArgumentException("too many fusion parts: " + n);
        List<Part> parts = new ArrayList<>(n);
        for (int k = 0; k < n; k++) parts.add(Part.CODEC.decode(buf));
        Part result = Part.CODEC.decode(buf);
        return new FusionScene(pos, profile, scale, start, timeline, Double.isFinite(phase) ? phase : 0, parts, result, buf.readVarInt(),
                buf.readBoolean());
    });

    /** Fase da coreografia (0..2π) derivada da impressao do plano: a mesma fusao gira igual para todos. */
    public static double phaseOf(long digest) {
        return ((digest >>> 17) & 0xFFFF) / 65536.0 * Math.PI * 2;
    }
}
