package com.respectcraft.client.relic;

import com.respectcraft.client.playergeo.PlayerPart;
import com.respectcraft.relic.RelicAnchor;
import java.util.HashMap;
import java.util.Map;
import org.joml.Vector3f;

/**
 * Traducao ancora -> parte do corpo do modelo do jogador (Etapa 4.14), so no cliente. Posicoes em pixels no espaco
 * local da parte vanilla (Y para baixo, -Z para a frente, -X para a direita do jogador), a partir do pivo da parte.
 * As partes seguem o rig GeckoLib (o {@code PlayerRigLayer} devolve a pose ao {@code PlayerModel}), entao o que fica
 * preso aqui acompanha andar, agachar, nadar e as animacoes de combate. {@code part == null} = referencial do corpo
 * inteiro (flutuar/orbitar), que segue o jogador mas nao um osso.
 */
public final class RelicAnchors {
    /** Onde um ancora fica. */
    public record Point(PlayerPart part, Vector3f position) {}

    private static final Map<RelicAnchor, Point> BUILTIN = new HashMap<>();
    private static final Map<String, Point> SOCKETS = new HashMap<>();

    static {
        BUILTIN.put(RelicAnchor.HEAD, new Point(PlayerPart.HEAD, new Vector3f(0F, -8F, 0F)));
        BUILTIN.put(RelicAnchor.NECK, new Point(PlayerPart.BODY, new Vector3f(0F, 0.6F, -2.2F)));
        BUILTIN.put(RelicAnchor.CHEST, new Point(PlayerPart.BODY, new Vector3f(0F, 4F, -2.2F)));
        BUILTIN.put(RelicAnchor.BACK, new Point(PlayerPart.BODY, new Vector3f(0F, 4F, 2.2F)));
        BUILTIN.put(RelicAnchor.WAIST, new Point(PlayerPart.BODY, new Vector3f(0F, 11F, 0F)));
        BUILTIN.put(RelicAnchor.RIGHT_SHOULDER, new Point(PlayerPart.RIGHT_ARM, new Vector3f(-1F, -2.2F, 0F)));
        BUILTIN.put(RelicAnchor.LEFT_SHOULDER, new Point(PlayerPart.LEFT_ARM, new Vector3f(1F, -2.2F, 0F)));
        BUILTIN.put(RelicAnchor.RIGHT_ARM, new Point(PlayerPart.RIGHT_ARM, new Vector3f(-1F, 3F, 0F)));
        BUILTIN.put(RelicAnchor.LEFT_ARM, new Point(PlayerPart.LEFT_ARM, new Vector3f(1F, 3F, 0F)));
        BUILTIN.put(RelicAnchor.RIGHT_WRIST, new Point(PlayerPart.RIGHT_ARM, new Vector3f(-1F, 8F, 0F)));
        BUILTIN.put(RelicAnchor.LEFT_WRIST, new Point(PlayerPart.LEFT_ARM, new Vector3f(1F, 8F, 0F)));
        BUILTIN.put(RelicAnchor.RIGHT_LEG, new Point(PlayerPart.RIGHT_LEG, new Vector3f(0F, 6F, 0F)));
        BUILTIN.put(RelicAnchor.LEFT_LEG, new Point(PlayerPart.LEFT_LEG, new Vector3f(0F, 6F, 0F)));
        BUILTIN.put(RelicAnchor.FLOAT, new Point(null, new Vector3f(-10F, -4F, 2F)));
        BUILTIN.put(RelicAnchor.ORBIT, new Point(null, new Vector3f(0F, 5F, 0F)));
    }

    private RelicAnchors() {}

    /**
     * Registra um socket customizado (ancora {@code socket} + {@code "socket": "<nome>"} na definicao). Ex.: um socket
     * de cinto lateral em {@code BODY}. Sockets de ossos do rig alem das seis partes exigem expor o osso ao
     * {@code PlayerModel} primeiro (fora do escopo da Etapa 4.14).
     */
    public static synchronized void registerSocket(String name, PlayerPart part, Vector3f position) {
        SOCKETS.put(name, new Point(part, new Vector3f(position)));
    }

    public static synchronized Point resolve(RelicAnchor anchor, String socket) {
        if (anchor == RelicAnchor.SOCKET) return socket == null ? null : SOCKETS.get(socket);
        return BUILTIN.get(anchor);
    }
}
