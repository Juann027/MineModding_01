package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Memoria LIMITADA do {@code per_target_cap} (Etapa 4.18.1.1): XP ja dada por (copia, fonte, alvo) dentro de uma hora
 * de jogo. Chave pelo id da COPIA (nunca pelo encaixe: trocar de slot nao zera nada). Gravada no jogador (attachment
 * {@code respectcraft:relic_xp_guard}, copiado na morte): relogar, reiniciar o servidor, trocar de dimensao ou morrer
 * nao zera o teto por alvo. No maximo {@link #CAPACITY} entradas (a menos usada sai); entradas com mais de uma hora sao
 * podadas ao gravar. Regra pura (no {@code RelicMasterySelfTest}); o relogio e o tempo de jogo do servidor.
 */
public final class RelicTargetMemory {
    /** Entradas guardadas por jogador. */
    public static final int CAPACITY = 64;

    private record Entry(String key, long xp, long start) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("k").forGetter(Entry::key),
                Codec.LONG.fieldOf("xp").forGetter(Entry::xp),
                Codec.LONG.fieldOf("t").forGetter(Entry::start)
        ).apply(i, Entry::new));
    }

    public static final Codec<RelicTargetMemory> CODEC = Entry.CODEC.listOf().xmap(RelicTargetMemory::of, RelicTargetMemory::entries);

    private final LinkedHashMap<String, long[]> map = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, long[]> eldest) { return size() > CAPACITY; }
    };

    public RelicTargetMemory() {}

    private static RelicTargetMemory of(List<Entry> list) {
        RelicTargetMemory m = new RelicTargetMemory();
        // a lista ja vem em ordem de uso (mais antiga primeiro); o limite vale tambem para saves editados
        for (Entry e : list) {
            if (e.key().isEmpty() || e.key().length() > 160 || e.xp() < 0) continue;
            m.map.put(e.key(), new long[]{e.xp(), e.start()});
        }
        return m;
    }

    private List<Entry> entries() {
        List<Entry> out = new ArrayList<>(map.size());
        map.forEach((k, v) -> out.add(new Entry(k, v[0], v[1])));
        return out;
    }

    /** Chave estavel: copia + fonte + alvo. */
    public static String key(UUID copy, String source, UUID target) {
        return copy + "|" + source + "|" + target;
    }

    private static boolean expired(long[] e, long now) {
        return now - e[1] >= RelicProgression.HOUR || now < e[1];
    }

    /** XP ja dada a esta chave na janela de uma hora (0 = nenhuma ou expirada). */
    public int awarded(String key, long now) {
        long[] e = map.get(key);
        if (e == null) return 0;
        if (expired(e, now)) {
            map.remove(key);
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, e[0]);
    }

    /** Soma XP a esta chave (janela nova se nao havia ou expirou) e poda as expiradas. */
    public void add(String key, long now, int xp) {
        map.values().removeIf(e -> expired(e, now));
        long[] e = map.get(key);
        if (e == null) map.put(key, new long[]{Math.max(0, xp), now});
        else e[0] = Math.min(Long.MAX_VALUE / 2, e[0] + Math.max(0, xp));
    }

    public int size() { return map.size(); }

    public void clear() { map.clear(); }
}
