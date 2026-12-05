package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;

/**
 * Acervo de reliquias do jogador, attachment {@code respectcraft:relics}: as copias guardadas ({@link #storage}), as
 * equipadas ({@link #equipped}: Etapa 4.18.0 = 3 primarias nos slots 0..2 + 5 secundarias nos slots 3..7) e a fila
 * PENDENTE ({@link #pending}): copias que chegaram com o acervo cheio (nunca apagadas; entram sozinhas quando houver
 * espaco). Cada copia e uma pilha do item {@code respectcraft:relic} com o Data Component da copia. Salvo e copiado na
 * morte (cofre pessoal). Etapa 4.18.0: o acervo e EXCLUSIVO — reliquias nao ficam no inventario comum (o servidor as
 * absorve), so existem fisicamente no mundo como descoberta.
 *
 * <p>Formato: campos {@code storage}, {@code equipped} (lista posicional), {@code hidden} (bit por slot) desde a 4.14; a
 * 4.18.0 acrescenta {@code visibility}, {@code conflict}, {@code pending} e {@code format}. Saves antigos (3 equipadas,
 * {@code format} ausente) abrem com as tres nos primarios I-III, mesma ordem, e os bits de {@code hidden} intactos.
 *
 * <p>So o {@code RelicService} le e escreve. {@link #revision} (nao salvo) muda a cada alteracao.
 */
public final class RelicLoadout {
    /** Formato atual do acervo (1 = ate a 4.17.1, tres slots; 2 = 4.18.0, oito slots). */
    public static final int FORMAT = 2;

    final List<ItemStack> storage;
    final ItemStack[] equipped = new ItemStack[RelicRules.EQUIP_SLOTS];
    final List<ItemStack> pending;
    /** Bit por slot: visual escondido pelo jogador (a jogabilidade continua). */
    int hiddenMask;
    /** {@link RelicVisibility} bits: global/primarias/secundarias. */
    int visibility;
    RelicVisibility.ConflictMode conflict;
    /** Formato lido do save (menor que {@link #FORMAT} = migrado agora; relatorio no login). */
    final int loadedFormat;
    int revision;

    public RelicLoadout() { this(List.of(), List.of(), 0, 0, RelicVisibility.ConflictMode.PER_RELIC, List.of(), FORMAT); }

    RelicLoadout(List<ItemStack> storage, List<ItemStack> equipped, int hiddenMask, int visibility,
                 RelicVisibility.ConflictMode conflict, List<ItemStack> pending, int format) {
        this.storage = new ArrayList<>();
        for (ItemStack s : storage) if (!s.isEmpty()) this.storage.add(s.copy());
        // lista posicional: as tres do formato antigo caem em 0..2 (primarios I-III), na mesma ordem
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) this.equipped[k] = k < equipped.size() ? equipped.get(k).copy() : ItemStack.EMPTY;
        // nunca apaga: entradas alem dos oito slots (save adulterado) voltam ao acervo
        for (int k = RelicRules.EQUIP_SLOTS; k < equipped.size(); k++) if (!equipped.get(k).isEmpty()) this.storage.add(equipped.get(k).copy());
        this.pending = new ArrayList<>();
        for (ItemStack s : pending) if (!s.isEmpty()) this.pending.add(s.copy());
        this.hiddenMask = hiddenMask & ((1 << RelicRules.EQUIP_SLOTS) - 1);
        this.visibility = visibility & RelicVisibility.MASK;
        this.conflict = conflict == null ? RelicVisibility.ConflictMode.PER_RELIC : conflict;
        this.loadedFormat = format;
    }

    public static final Codec<RelicLoadout> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("storage", List.of()).forGetter(l -> List.copyOf(l.storage)),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("equipped", List.of()).forGetter(l -> List.of(l.equipped)),
            Codec.INT.optionalFieldOf("hidden", 0).forGetter(l -> l.hiddenMask),
            Codec.INT.optionalFieldOf("visibility", 0).forGetter(l -> l.visibility),
            RelicVisibility.ConflictMode.CODEC.optionalFieldOf("conflict", RelicVisibility.ConflictMode.PER_RELIC).forGetter(l -> l.conflict),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("pending", List.of()).forGetter(l -> List.copyOf(l.pending)),
            Codec.INT.optionalFieldOf("format", 1).forGetter(l -> FORMAT)
    ).apply(i, RelicLoadout::new));

    public List<ItemStack> storage() { return Collections.unmodifiableList(storage); }
    public List<ItemStack> pending() { return Collections.unmodifiableList(pending); }
    public ItemStack equipped(int slot) { return equipped[slot]; }
    public boolean visualHidden(int slot) { return (hiddenMask & (1 << slot)) != 0; }
    public int hiddenMask() { return hiddenMask; }
    public int visibility() { return visibility; }
    public RelicVisibility.ConflictMode conflict() { return conflict; }
    public boolean drawn(int slot) { return RelicVisibility.visible(slot, visibility, hiddenMask); }
    public int revision() { return revision; }
    public int loadedFormat() { return loadedFormat; }

    public int equippedCount() {
        int n = 0;
        for (ItemStack s : equipped) if (!s.isEmpty()) n++;
        return n;
    }

    /** Todas as copias que este acervo guarda (equipadas, acervo, pendentes) — para checar identidade unica. */
    public int copies() { return equippedCount() + storage.size() + pending.size(); }

    int storageIndexOf(UUID instance) { return indexOf(storage, instance); }

    int pendingIndexOf(UUID instance) { return indexOf(pending, instance); }

    private static int indexOf(List<ItemStack> list, UUID instance) {
        for (int k = 0; k < list.size(); k++) {
            RelicInstance r = RelicItems.instance(list.get(k));
            if (r != null && r.instanceId().equals(instance)) return k;
        }
        return -1;
    }

    int equippedSlotOf(UUID instance) {
        for (int k = 0; k < equipped.length; k++) {
            RelicInstance r = RelicItems.instance(equipped[k]);
            if (r != null && r.instanceId().equals(instance)) return k;
        }
        return -1;
    }

    /** A copia com esta identidade ja esta em algum lugar do acervo? */
    public boolean holds(UUID instance) {
        return storageIndexOf(instance) >= 0 || pendingIndexOf(instance) >= 0 || equippedSlotOf(instance) >= 0;
    }
}
