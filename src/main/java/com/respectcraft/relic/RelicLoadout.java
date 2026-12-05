package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;

/**
 * Acervo de reliquias do jogador (Etapa 4.14), attachment {@code respectcraft:relics}: as copias guardadas
 * ({@link #storage}) e as TRES equipadas ({@link #equipped}), como pilhas do item {@code respectcraft:relic} (a copia
 * vive no Data Component da pilha, entao entra e sai do inventario comum sem perder identidade). Salvo e copiado na
 * morte (o acervo e um cofre pessoal; reliquias no inventario comum seguem as regras de morte do vanilla).
 *
 * <p>So o {@code RelicService} le e escreve. {@link #revision} (nao salva) muda a cada alteracao.
 */
public final class RelicLoadout {
    final List<ItemStack> storage;
    final ItemStack[] equipped = new ItemStack[RelicRules.EQUIP_SLOTS];
    /** Bit por slot: visual escondido pelo jogador (a jogabilidade continua). */
    int hiddenMask;
    int revision;

    public RelicLoadout() { this(List.of(), List.of(), 0); }

    RelicLoadout(List<ItemStack> storage, List<ItemStack> equipped, int hiddenMask) {
        this.storage = new ArrayList<>();
        for (ItemStack s : storage) if (!s.isEmpty()) this.storage.add(s.copy());
        for (int k = 0; k < RelicRules.EQUIP_SLOTS; k++) this.equipped[k] = k < equipped.size() ? equipped.get(k).copy() : ItemStack.EMPTY;
        this.hiddenMask = hiddenMask & ((1 << RelicRules.EQUIP_SLOTS) - 1);
    }

    public static final Codec<RelicLoadout> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("storage", List.of()).forGetter(l -> List.copyOf(l.storage)),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("equipped", List.of()).forGetter(l -> List.of(l.equipped)),
            Codec.INT.optionalFieldOf("hidden", 0).forGetter(l -> l.hiddenMask)
    ).apply(i, RelicLoadout::new));

    public List<ItemStack> storage() { return java.util.Collections.unmodifiableList(storage); }
    public ItemStack equipped(int slot) { return equipped[slot]; }
    public boolean visualHidden(int slot) { return (hiddenMask & (1 << slot)) != 0; }
    public int hiddenMask() { return hiddenMask; }
    public int revision() { return revision; }
    public int equippedCount() {
        int n = 0;
        for (ItemStack s : equipped) if (!s.isEmpty()) n++;
        return n;
    }

    int storageIndexOf(UUID instance) {
        for (int k = 0; k < storage.size(); k++) {
            RelicInstance r = RelicItems.instance(storage.get(k));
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
}
