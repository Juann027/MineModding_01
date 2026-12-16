package com.respectcraft.relic.forge;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * O que a Arcane Forge mostra na fusao cinematografica (Etapa 4.18.3): uma <b>foto</b> do commit ja aplicado, montada
 * pelo servidor no mesmo tick da transacao. So aparencia (definicao, semente cosmetica, qualidade agregada e estagio
 * visual de cada peca; familia e porte), nunca stats, ids de copias ou algo que decida gameplay. Vai no save e na
 * update tag do block entity (observadores que chegam depois e recargas veem a mesma cena; nenhum pacote novo).
 *
 * @param presenter quem confirmou (o unico que pode pular)
 */
public record ForgeShow(ForgeFusion.Family family, ForgeFusion.Tier tier, boolean evolve, List<Piece> inputs, Piece result,
                        UUID presenter) {
    /** Uma peca da cena: ingrediente ({@code consumed}: some na fusao; {@code primary}: a copia que evolui) ou o resultado. */
    public record Piece(ResourceLocation definition, long cosmeticSeed, float quality, int visualStage, boolean consumed, boolean primary) {}

    public ForgeShow {
        if (inputs.size() > ForgeRecipe.MAX_INPUTS) inputs = inputs.subList(0, ForgeRecipe.MAX_INPUTS);
        inputs = List.copyOf(inputs);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("format", 1);
        tag.putString("family", family.id());
        tag.putString("tier", tier.id());
        tag.putBoolean("evolve", evolve);
        ListTag list = new ListTag();
        for (Piece p : inputs) list.add(piece(p));
        tag.put("inputs", list);
        tag.put("result", piece(result));
        tag.putUUID("presenter", presenter);
        return tag;
    }

    /** Leitura tolerante: dado invalido = sem cena (a bancada so nao desenha os modelos; nada de gameplay depende disto). */
    @Nullable
    public static ForgeShow load(CompoundTag tag) {
        try {
            if (tag == null || tag.isEmpty() || !tag.hasUUID("presenter")) return null;
            ForgeFusion.Family family = ForgeFusion.Family.byId(tag.getString("family"));
            ForgeFusion.Tier tier = ForgeFusion.Tier.byId(tag.getString("tier"));
            Piece result = piece(tag.getCompound("result"));
            if (family == null || tier == null || result == null) return null;
            ListTag list = tag.getList("inputs", Tag.TAG_COMPOUND);
            List<Piece> inputs = new ArrayList<>();
            for (int k = 0; k < list.size() && k < ForgeRecipe.MAX_INPUTS; k++) {
                Piece p = piece(list.getCompound(k));
                if (p != null) inputs.add(p);
            }
            return new ForgeShow(family, tier, tag.getBoolean("evolve"), inputs, result, tag.getUUID("presenter"));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static CompoundTag piece(Piece p) {
        CompoundTag t = new CompoundTag();
        t.putString("def", p.definition().toString());
        t.putLong("seed", p.cosmeticSeed());
        t.putFloat("quality", p.quality());
        t.putInt("stage", p.visualStage());
        t.putBoolean("consumed", p.consumed());
        t.putBoolean("primary", p.primary());
        return t;
    }

    @Nullable
    private static Piece piece(CompoundTag t) {
        ResourceLocation def = ResourceLocation.tryParse(t.getString("def"));
        if (def == null || t.getString("def").isEmpty()) return null;
        float q = t.getFloat("quality");
        if (!Float.isFinite(q)) q = 0F;
        return new Piece(def, t.getLong("seed"), Math.max(0F, Math.min(1F, q)), Math.max(-1, t.getInt("stage")), t.getBoolean("consumed"),
                t.getBoolean("primary"));
    }
}
