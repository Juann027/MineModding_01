package com.respectcraft.relic.forge.block;

import com.respectcraft.relic.forge.ArcaneForge;
import com.respectcraft.relic.forge.ForgeFusion;
import com.respectcraft.relic.forge.ForgePhase;
import com.respectcraft.relic.forge.ForgeService;
import com.respectcraft.relic.forge.ForgeShow;
import dev.calamidade_awakening.api.v1.Effects;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Unico block entity de uma Arcane Forge (metade de baixo; Etapa 4.18.2), no padrao da Dimension Rifter.
 *
 * <p><b>Salvo</b>: so a fase de apresentacao (fase, inicio, serial). <b>Nunca</b> reliquias, selecao, plano ou progresso:
 * ingredientes ficam no acervo do jogador e o resultado entra nele no commit, antes de {@code FUSING}. <b>Transitorio</b>:
 * o operador (quem esta com a previa aberta), nunca salvo.
 *
 * <p>Maquina de fases: o servidor muda a fase, sobe o serial e manda o pacote vanilla do block entity (observadores que
 * chegam depois e recargas de chunk recebem o clip atual pela update tag). Fases com tempo avancam sozinhas
 * ({@link ForgePhase#next()}); repouso alterna {@code idle}/{@code dormant} pela proximidade (uma vez por segundo, sem
 * varredura do mundo). Vigia: fase que precisa de dono sem dono (logout, morte, fora do alcance, menu fechado, outra
 * dimensao, recarga/reinicio) vira {@code CANCELLED}; a apresentacao de um commit corre sem dono e so termina.
 *
 * <p><b>Etapa 4.18.3</b>: a cena da fusao ({@link ForgeShow}: aparencia das pecas, familia, porte, quem confirmou) e
 * salva e vai na update tag junto da fase; o porte define a duracao de {@code FUSING}/{@code REVEALING}/{@code COMPLETED}
 * ({@link ForgeFusion#ticks}). O efeito Calamidade da cena e transitorio ({@link #fx}): preso ao block entity
 * ({@code Placement.boundTo}), some se a bancada quebra ou o chunk descarrega, e NUNCA recomeca depois de recarga (a
 * recuperacao so leva a fase a {@code COMPLETED}).
 */
public class ArcaneForgeBlockEntity extends BlockEntity implements GeoBlockEntity {
    public static final double AWAKE_RADIUS = 12.0;

    private ForgePhase phase = ForgePhase.IDLE;
    private long phaseStart;
    private int serial;

    @Nullable private UUID operator;
    private boolean checkedAfterLoad;
    /** Cena da fusao em apresentacao (null fora de {@code FUSING}/{@code REVEALING}/{@code COMPLETED}). */
    @Nullable private ForgeShow show;
    /** Efeito Calamidade da cena (so servidor, nunca salvo). */
    @Nullable private Effects.Handle fx;

    private int seenSerial = Integer.MIN_VALUE;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public ArcaneForgeBlockEntity(BlockPos pos, BlockState state) {
        super(ArcaneForge.BLOCK_ENTITY.get(), pos, state);
    }

    public ForgePhase phase() { return phase; }
    public long phaseStart() { return phaseStart; }
    public int serial() { return serial; }
    @Nullable public UUID operator() { return operator; }
    @Nullable public ForgeShow show() { return show; }

    /** Duracao da fase atual: as de apresentacao seguem o porte da cena; as demais, {@link ForgePhase#ticks()}. */
    public int phaseTicks() {
        return show != null && phase.presenting() ? ForgeFusion.ticks(phase, show.tier()) : phase.ticks();
    }

    /** Ocupada por outro jogador (operador diferente) ou apresentando um commit. */
    public boolean busyFor(UUID player) {
        return (operator != null && !operator.equals(player)) || phase.presenting();
    }

    // ---- API do servidor (so ForgeService e o comando de desenvolvimento) ----------------------------------------------

    public boolean claim(UUID player) {
        if (busyFor(player)) return false;
        operator = player;
        return true;
    }

    /** Solta o operador; uma fase de previa vira {@code CANCELLED}. */
    public void release(UUID player, boolean cancelled) {
        if (!player.equals(operator)) return;
        operator = null;
        if (cancelled && phase.needsOwner()) setPhase(ForgePhase.CANCELLED);
    }

    /**
     * Comeca a apresentacao de um commit JA aplicado (chamado so por {@code ForgeService.confirm}, depois do acervo e do
     * diario): grava a cena e vai para {@code FUSING} na mesma atualizacao. {@code starter} comeca o efeito Calamidade
     * DEPOIS de encerrar o anterior (nunca dois efeitos da mesma bancada vivos ao mesmo tempo); pode devolver {@code null}.
     */
    public void present(ForgeShow scene, java.util.function.Function<ArcaneForgeBlockEntity, Effects.Handle> starter) {
        if (level == null || level.isClientSide) return;
        // Cena comecada ao vivo: a recuperacao de recarga nao vale para ela (bancada recem-colocada ainda sem tick).
        checkedAfterLoad = true;
        stopFx();
        show = scene;
        try {
            fx = starter.apply(this);
        } catch (RuntimeException e) {
            fx = null;
        }
        setPhase(ForgePhase.FUSING);
    }

    /** Este jogador pode pular a apresentacao agora (o mesmo teste de {@link #skip}). */
    public boolean canSkip(UUID player) {
        return show != null && ForgeFusion.canSkip(phase, show.presenter().equals(player));
    }

    /** Pula a cinematica (so encurta a apresentacao; o resultado ja esta no acervo). Devolve se pulou. */
    public boolean skip(UUID player) {
        if (level == null || level.isClientSide || show == null) return false;
        if (!ForgeFusion.canSkip(phase, show.presenter().equals(player))) return false;
        stopFx();
        setPhase(ForgePhase.COMPLETED);
        return true;
    }

    /** O efeito Calamidade da cena ainda vive no servidor (diagnostico e teste de fumaca). */
    public boolean fxAlive() { return fx != null && fx.alive(); }

    private void stopFx() {
        if (fx != null) {
            fx.stop();
            fx = null;
        }
    }

    @Override
    public void setRemoved() {
        // Quebra, troca do bloco ou descarga do chunk: o efeito ja termina pelo boundTo; aqui so soltamos a referencia.
        if (level != null && !level.isClientSide) stopFx();
        super.setRemoved();
    }

    public void setPhase(ForgePhase next) {
        if (level == null || level.isClientSide) return;
        if (!next.presenting()) {
            // Fora da apresentacao a cena nao tem mais uso: some do save e da update tag.
            stopFx();
            show = null;
        }
        phase = next;
        phaseStart = level.getGameTime();
        serial++;
        setChanged();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        if (level instanceof ServerLevel server) ForgeService.phaseChanged(server, this);
    }

    /**
     * Recuperacao depois de recarga/reinicio, uma vez por block entity ({@link ForgeFusion#afterLoad}): o operador nao e
     * salvo, entao previa nao volta; apresentacao so termina e o efeito nunca recomeca. Publico para o
     * {@code /respectcraft forge verify} (teste de fumaca), que simula a recarga com o NBT salvo.
     */
    public void recoverAfterLoad() {
        if (checkedAfterLoad || level == null || level.isClientSide) return;
        checkedAfterLoad = true;
        ForgePhase to = ForgeFusion.afterLoad(phase);
        if (to != null) setPhase(to);
    }

    void serverTick() {
        if (!(level instanceof ServerLevel server)) return;
        long now = server.getGameTime();
        recoverAfterLoad();
        if (operator != null && (now & 7) == 0 && !ForgeService.ownsWorkstation(server, operator, worldPosition)) {
            operator = null;
            if (phase.needsOwner()) setPhase(ForgePhase.CANCELLED);
        }
        int length = phaseTicks();
        // Previa animada sem operador (so pelo comando de desenvolvimento): um ciclo e fecha.
        if (length < 0 && phase.needsOwner() && operator == null) length = 40;
        if (length >= 0 && now - phaseStart >= length) {
            ForgePhase next = phase.next();
            if (next == ForgePhase.RESONATING && operator == null) next = ForgePhase.CANCELLED;
            setPhase(next);
            return;
        }
        if (phase.resting() && operator == null && (now % 20) == 0) {
            boolean near = server.hasNearbyAlivePlayer(worldPosition.getX() + 0.5, worldPosition.getY() + 1.0,
                    worldPosition.getZ() + 0.5, AWAKE_RADIUS);
            if (near && phase == ForgePhase.DORMANT) setPhase(ForgePhase.IDLE);
            else if (!near && phase == ForgePhase.IDLE) setPhase(ForgePhase.DORMANT);
        }
    }

    // ---- persistencia e sincronizacao ------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeState(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        phase = ForgePhase.byOrdinal(tag.getInt("phase"));
        phaseStart = tag.getLong("phase_start");
        serial = tag.getInt("serial");
        show = tag.contains("show", net.minecraft.nbt.Tag.TAG_COMPOUND) ? ForgeShow.load(tag.getCompound("show")) : null;
    }

    private void writeState(CompoundTag tag) {
        tag.putInt("format", 2);
        tag.putInt("phase", phase.ordinal());
        tag.putLong("phase_start", phaseStart);
        tag.putInt("serial", serial);
        if (show != null && phase.presenting()) tag.put("show", show.save());
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writeState(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- GeckoLib (so apresentacao) ------------------------------------------------------------------------------------

    private static final RawAnimation[] CLIPS = new RawAnimation[ForgePhase.values().length];

    static {
        for (ForgePhase p : ForgePhase.values()) {
            RawAnimation raw = RawAnimation.begin();
            if (p.loop()) raw = raw.thenLoop(p.animation());
            else raw = raw.thenPlay(p.animation()).thenLoop(ForgePhase.IDLE.animation());
            CLIPS[p.ordinal()] = raw;
        }
    }

    public static RawAnimation clip(ForgePhase phase) { return CLIPS[phase.ordinal()]; }

    /**
     * Clip a tocar agora. Etapa 4.18.3: num porte mais longo que o clip {@code fusing}, o comeco de {@code FUSING}
     * (convergencia, ressonancia) segura o laco {@code resonating} e o clip {@code fusing} fica para o fim (acumulo e
     * impacto), sem esticar nem trocar os arquivos do modelo.
     */
    public ForgePhase clipPhase(long gameTime) {
        if (phase == ForgePhase.FUSING && show != null) {
            int buildup = show.tier().fusing() - ForgePhase.FUSING.ticks();
            if (buildup > 0 && gameTime - phaseStart < buildup) return ForgePhase.RESONATING;
        }
        return phase;
    }

    private ForgePhase seenClip;

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "forge", 4, state -> {
            ForgePhase clip = level == null ? phase : clipPhase(level.getGameTime());
            if (seenSerial != serial || seenClip != clip) {
                seenSerial = serial;
                seenClip = clip;
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(CLIPS[clip.ordinal()]);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
