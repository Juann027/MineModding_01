package com.respectcraft.network;

import com.respectcraft.consumable.ActiveConsumableEffects;
import com.respectcraft.consumable.ConsumableEffect;
import com.respectcraft.consumable.ConsumableEffects;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ElementOdds;

/** Copia local (so exibicao) da ficha e dos efeitos de consumiveis do proprio jogador. Limpa no logout. */
public final class ProfileClientCache {
    private static CharacterProfile profile = CharacterProfile.DEFAULT;
    private static ActiveConsumableEffects effects = ActiveConsumableEffects.EMPTY;
    private static long effectsReceivedAt;
    private static long profileRevision;
    private static boolean received;
    private static GameplayNetworking.BirthRollReply lastRollReply;
    private static long rollReplyRevision;
    private static ElementOdds odds = ElementOdds.DEFAULT;
    /** Contador dos pedidos de giro desta sessao do cliente (so identificacao nos logs; nao e zerado no logout). */
    private static int rollRequestCounter;

    private ProfileClientCache() {}

    static void receive(CharacterProfile value) {
        profile = value;
        profileRevision++;
        received = true;
    }

    static void receive(GameplayNetworking.BirthRollReply reply) {
        lastRollReply = reply;
        rollReplyRevision++;
    }

    static void receive(ElementOdds value) { odds = value; }

    /** Chances de raridade do servidor (so exibicao; a padrao ate o servidor mandar). */
    public static ElementOdds odds() { return odds; }

    /** Ultima resposta do servidor a um pedido de giro (null se nenhuma nesta sessao). */
    public static GameplayNetworking.BirthRollReply lastRollReply() { return lastRollReply; }
    /** Id novo para um pedido de giro (casa a resposta e as linhas de log do cliente e do servidor). */
    public static int nextRollRequestId() { return ++rollRequestCounter & 0x7FFFFFFF; }
    /** Muda a cada resposta de giro recebida (a roleta detecta a resposta ao seu pedido). */
    public static long rollReplyRevision() { return rollReplyRevision; }

    static void receive(ActiveConsumableEffects value) {
        effects = value;
        effectsReceivedAt = System.currentTimeMillis();
    }

    /** Efeitos de consumiveis em andamento e segundos restantes estimados desde o ultimo pacote. */
    public static java.util.List<java.util.Map.Entry<ConsumableEffect, Integer>> activeEffects() {
        int passed = (int) ((System.currentTimeMillis() - effectsReceivedAt) / 1000L);
        java.util.List<java.util.Map.Entry<ConsumableEffect, Integer>> list = new java.util.ArrayList<>();
        for (ActiveConsumableEffects.Entry e : effects.entries()) {
            ConsumableEffect def = ConsumableEffects.get(e.id());
            if (def == null) continue;
            int left = def.lifetimeSeconds() - e.elapsed() - passed;
            if (left > 0) list.add(java.util.Map.entry(def, left));
        }
        return list;
    }

    public static CharacterProfile profile() { return profile; }
    /** Muda a cada ficha recebida (telas detectam a resposta do servidor). */
    public static long revision() { return profileRevision; }
    /** O servidor ja mandou a ficha nesta sessao. */
    public static boolean received() { return received; }

    public static void clear() {
        profile = CharacterProfile.DEFAULT;
        effects = ActiveConsumableEffects.EMPTY;
        profileRevision = 0;
        received = false;
        lastRollReply = null;
        rollReplyRevision = 0;
        odds = ElementOdds.DEFAULT;
    }
}
