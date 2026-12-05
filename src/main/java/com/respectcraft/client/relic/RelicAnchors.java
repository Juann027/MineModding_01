package com.respectcraft.client.relic;

import com.respectcraft.client.playergeo.PlayerPart;
import com.respectcraft.relic.RelicAnchor;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.joml.Vector3f;

/**
 * Traducao ancora -> parte do corpo do modelo do jogador, so no cliente. Os pontos vem da tabela comum de
 * {@link RelicAnchor} (Etapa 4.17: a mesma que o importador de pacotes le). Posicoes em pixels no espaco local da parte
 * vanilla (Y para baixo, -Z para a frente, -X para a direita do jogador), a partir do pivo da parte. As partes seguem o
 * rig GeckoLib (o {@code PlayerRigLayer} devolve a pose ao {@code PlayerModel}), entao o que fica preso aqui acompanha
 * andar, agachar, nadar e as animacoes de combate. {@code part == null} = referencial do corpo inteiro.
 */
public final class RelicAnchors {
    /** Onde um ancora fica. */
    public record Point(PlayerPart part, Vector3f position) {}

    private static final Map<RelicAnchor, Point> BUILTIN = new EnumMap<>(RelicAnchor.class);
    private static final Map<String, Point> SOCKETS = new HashMap<>();

    static {
        for (RelicAnchor a : RelicAnchor.values()) {
            if (a == RelicAnchor.SOCKET) continue;
            BUILTIN.put(a, new Point(part(a.part()), new Vector3f(a.x(), a.y(), a.z())));
        }
    }

    private RelicAnchors() {}

    private static PlayerPart part(String id) {
        return switch (id) {
            case "head" -> PlayerPart.HEAD;
            case "body" -> PlayerPart.BODY;
            case "left_arm" -> PlayerPart.LEFT_ARM;
            case "right_arm" -> PlayerPart.RIGHT_ARM;
            case "left_leg" -> PlayerPart.LEFT_LEG;
            case "right_leg" -> PlayerPart.RIGHT_LEG;
            default -> null;
        };
    }

    /**
     * Registra um socket customizado (ancora {@code socket} + {@code "socket": "<nome>"} na definicao). Ex.: um socket
     * de cinto lateral em {@code BODY}. Sockets de ossos do rig alem das seis partes exigem expor o osso ao
     * {@code PlayerModel} primeiro.
     */
    public static synchronized void registerSocket(String name, PlayerPart part, Vector3f position) {
        SOCKETS.put(name, new Point(part, new Vector3f(position)));
    }

    public static synchronized Point resolve(RelicAnchor anchor, String socket) {
        if (anchor == RelicAnchor.SOCKET) return socket == null ? null : SOCKETS.get(socket);
        return BUILTIN.get(anchor);
    }
}
