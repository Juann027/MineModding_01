package com.respectcraft.client.cinematic;

import com.respectcraft.animation.PlayerAnimationDef;
import com.respectcraft.animation.PlayerAnimationEvent;
import com.respectcraft.animation.PlayerAnimationState;
import com.respectcraft.animation.PlayerAnimations;
import com.respectcraft.client.animation.ClientPlayerAnimations;
import com.respectcraft.finisher.CameraTrack;
import com.respectcraft.finisher.FinisherDef;
import com.respectcraft.finisher.Finishers;
import dev.calamidade_awakening.api.v1.client.ActionDirector;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Camera dinamica das finalizacoes, so para os PARTICIPANTES (quem assiste continua com a propria camera).
 *
 * <p>Fonte da verdade: o estado de animacao sincronizado pelo servidor. Enquanto o jogador local tem uma
 * animacao de finalizacao ativa, a cena pede a camera ao Calamidade ({@link ActionDirector}, prioridade
 * {@link ActionDirector#FINISHER}) e entrega a cada quadro a pose da {@link CameraTrack}; quando o estado some por
 * qualquer motivo (fim, cancelamento, dano, morte, desconexao, troca de dimensao, logout), a camera e devolvida no
 * mesmo tick. O Calamidade cuida da terceira pessoa, da colisao com paredes, do tremor, do pulso de FOV, das faixas
 * de cinema e de devolver a perspectiva do jogador; a finalizacao ganha de qualquer filme de efeito do Calamidade.
 * Tremor e FOV vem dos eventos temporizados do clip ({@code camera_shake} = "intensidade,ticks";
 * {@code camera_fov} = "multiplicador,ticks") e valem para qualquer animacao do jogador local, com ou sem cena.
 */
public final class CinematicCamera {
    private static final String OWNER = "respectcraft:finisher";
    private static ActionDirector.Handle handle;
    private static int sequence = Integer.MIN_VALUE;
    private static FinisherDef finisher;
    private static PlayerAnimationState state;

    private CinematicCamera() {}

    public static boolean active() { return handle != null && handle.live(); }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            if (handle != null) end();
            return;
        }
        PlayerAnimationState current = ClientPlayerAnimations.active(mc.player.getUUID());
        FinisherDef def = current == null ? null : Finishers.byAnimation(current.animation());
        boolean wanted = def != null && current.params().contains(Finishers.PARAM_X) && mc.player.isAlive();
        if (wanted) {
            if (handle == null || !handle.live() || current.sequence() != sequence) begin(def, current);
        } else if (handle != null) {
            end();
        }
    }

    private static void begin(FinisherDef def, PlayerAnimationState current) {
        if (handle != null) handle.release();
        finisher = def;
        state = current;
        sequence = current.sequence();
        handle = ActionDirector.claim(OWNER, ActionDirector.FINISHER, CinematicCamera::frame);
    }

    private static void end() {
        if (handle != null) handle.release();
        handle = null;
        finisher = null;
        state = null;
        sequence = Integer.MIN_VALUE;
    }

    /** Logout/troca de mundo: devolve a camera sem depender de tick. */
    public static void reset() {
        end();
    }

    /** Eventos temporizados do proprio jogador: tremor e pulso de FOV (o Calamidade aplica). */
    public static void onTimedEvent(PlayerAnimationEvent.Timed event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.getPlayer().level().isClientSide() || mc.player == null || event.getPlayer() != mc.player) return;
        PlayerAnimationDef.TimedEvent timed = event.getEvent();
        float[] args = parse(timed.data());
        if (timed.type().equals(PlayerAnimations.EVENT_CAMERA_SHAKE)) {
            float intensity = args.length > 0 ? args[0] : 0.5F;
            int ticks = args.length > 1 ? Math.max(1, (int) args[1]) : 8;
            ActionDirector.shake(intensity, ticks);
        } else if (timed.type().equals(PlayerAnimations.EVENT_CAMERA_FOV)) {
            float target = args.length > 0 ? Mth.clamp(args[0], 0.5F, 1.5F) : 0.85F;
            int ticks = args.length > 1 ? Math.max(2, (int) args[1]) : 10;
            ActionDirector.zoom(target, ticks);
        }
    }

    private static float[] parse(String data) {
        String[] parts = data.split(",");
        float[] out = new float[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) out[i] = Float.parseFloat(parts[i].trim());
        } catch (NumberFormatException e) {
            return new float[0];
        }
        return out;
    }

    /** Pose da cena neste quadro (relogio da animacao com o tick parcial); null deixa a terceira pessoa vanilla. */
    private static ActionDirector.Frame frame(float partial) {
        Minecraft mc = Minecraft.getInstance();
        PlayerAnimationState s = state;
        FinisherDef def = finisher;
        if (s == null || def == null || mc.level == null) return null;
        double elapsed = mc.level.getGameTime() + partial - s.startGameTime();
        CameraTrack.Sample sample = def.camera().sample(elapsed);
        var p = s.params();
        Vec3 anchor = new Vec3(p.getDouble(Finishers.PARAM_X), p.getDouble(Finishers.PARAM_Y), p.getDouble(Finishers.PARAM_Z));
        double[] offset = CameraTrack.offset(sample, p.getFloat(Finishers.PARAM_YAW));
        Vec3 look = anchor.add(0, sample.lookHeight(), 0);
        Vec3 desired = anchor.add(offset[0], offset[1], offset[2]);
        if (desired.distanceToSqr(look) < 1e-6) return null;
        double fov = Mth.clamp(sample.fov(), 0.1, 4.0);
        return new ActionDirector.Frame(desired.x, desired.y, desired.z, look.x, look.y, look.z, sample.roll(), fov);
    }
}
