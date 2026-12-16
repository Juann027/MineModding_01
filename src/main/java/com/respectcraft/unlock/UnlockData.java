package com.respectcraft.unlock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.unlock.rules.UnlockLedger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Save format of the player attachment {@code respectcraft:unlocks} (Stage 4.19). Field names are persistent:
 * {@code grants} ({@code id}, {@code source}, {@code time}) and {@code marks}. Unknown ids are kept: an unlockable that
 * disappears from the data (removed pack, typo) is not lost from the save and counts again when it comes back.
 */
public final class UnlockData {
    private UnlockData() {}

    private record GrantEntry(String id, String source, long time) {
        static final Codec<GrantEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(GrantEntry::id),
                Codec.STRING.optionalFieldOf("source", "").forGetter(GrantEntry::source),
                Codec.LONG.optionalFieldOf("time", 0L).forGetter(GrantEntry::time)
        ).apply(i, GrantEntry::new));
    }

    public static final Codec<UnlockLedger> CODEC = RecordCodecBuilder.create(i -> i.group(
            GrantEntry.CODEC.listOf().optionalFieldOf("grants", List.of()).forGetter(UnlockData::entries),
            Codec.STRING.listOf().optionalFieldOf("marks", List.of()).forGetter(l -> List.copyOf(l.marks()))
    ).apply(i, UnlockData::ledger));

    private static List<GrantEntry> entries(UnlockLedger l) {
        return l.grants().entrySet().stream().map(e -> new GrantEntry(e.getKey(), e.getValue().source(), e.getValue().time())).toList();
    }

    private static UnlockLedger ledger(List<GrantEntry> grants, List<String> marks) {
        Map<String, UnlockLedger.Grant> map = new LinkedHashMap<>();
        for (GrantEntry g : grants) map.putIfAbsent(g.id(), new UnlockLedger.Grant(g.source(), g.time()));
        return new UnlockLedger(map, marks);
    }
}
