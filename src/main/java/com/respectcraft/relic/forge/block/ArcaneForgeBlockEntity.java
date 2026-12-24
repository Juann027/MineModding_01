package com.respectcraft.relic.forge.block;

import com.respectcraft.relic.forge.ArcaneForge;
import com.respectcraft.relic.forge.ForgePhase;
import com.respectcraft.relic.forge.ForgeService;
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
 */
public class ArcaneForgeBlockEntity extends BlockEntity implements GeoBlockEntity {
    public static final double AWAKE_RADIUS = 12.0;

    private ForgePhase phase = ForgePhase.IDLE;
    private long phaseStart;
    private int serial;

    @Nullable private UUID operator;
    private boolean checkedAfterLoad;
    /**
     * Etapa 4.18.3: tempos da cena de fusao em curso ({@code fusing}, {@code revealing}, {@code completed}; 0 = tempo da
     * fase) e o perfil dela. Transitorios: uma recarga no meio da apresentacao ja leva a {@code completed}.
     */
    private final int[] fusionTicks = new int[3];
    @Nullable private net.minecraft.resources.ResourceLocation fusionProfile;

    private int seenSerial = Integer.MIN_VALUE;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public ArcaneForgeBlockEntity(BlockPos pos, BlockState state) {
        super(ArcaneForge.BLOCK_ENTITY.get(), pos, state);
    }

    public ForgePhase phase() { return phase; }
    public long phaseStart() { return phaseStart; }
    public int serial() { return serial; }
    @Nullable public net.minecraft.resources.ResourceLocation fusionProfile() { return fusionProfile; }

    /**
     * Etapa 4.18.3: a apresentacao do commit segue a linha do tempo da cena (so tempo: o resultado ja esta gravado).
     * Chamado pelo {@code ForgeService} logo antes de {@code FUSING}.
     */
    public void beginFusion(com.respectcraft.relic.forge.fusion.FusionTimeline timeline, net.minecraft.resources.ResourceLocation profile) {
        fusionTicks[0] = timeline.fusingTicks();
        fusionTicks[1] = timeline.revealTicks();
        fusionTicks[2] = timeline.lingerTicks();
        fusionProfile = profile;
    }

    /** Duracao da fase atual (ticks; -1 = sem fim): a da cena para as fases de apresentacao, senao a do clip. */
    private int phaseLength() {
        int k = switch (phase) {
            case FUSING -> 0;
            case REVEALING -> 1;
            case COMPLETED -> 2;
            default -> -1;
        };
        return k >= 0 && fusionTicks[k] > 0 ? fusionTicks[k] : phase.ticks();
    }
    @Nullable public UUID operator() { return operator; }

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

    public void setPhase(ForgePhase next) {
        if (level == null || level.isClientSide) return;
        ForgePhase from = phase;
        if (!next.presenting()) {
            java.util.Arrays.fill(fusionTicks, 0);
            fusionProfile = null;
        }
        phase = next;
        phaseStart = level.getGameTime();
        serial++;
        setChanged();
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        if (level instanceof ServerLevel server) {
            ForgeService.phaseChanged(server, this);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new com.respectcraft.relic.forge.ForgePresentationEvent.PhaseChanged(
                    server, this, from, next));
        }
    }

    void serverTick() {
        if (!(level instanceof ServerLevel server)) return;
        long now = server.getGameTime();
        if (!checkedAfterLoad) {
            checkedAfterLoad = true;
            // O operador nao e salvo: previa nao volta depois de recarga; apresentacao so termina.
            if (phase.needsOwner()) setPhase(ForgePhase.CANCELLED);
            else if (phase == ForgePhase.FUSING || phase == ForgePhase.REVEALING) setPhase(ForgePhase.COMPLETED);
        }
        if (operator != null && (now & 7) == 0 && !ForgeService.ownsWorkstation(server, operator, worldPosition)) {
            operator = null;
            if (phase.needsOwner()) setPhase(ForgePhase.CANCELLED);
        }
        int length = phaseLength();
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
    }

    private void writeState(CompoundTag tag) {
        tag.putInt("format", 1);
        tag.putInt("phase", phase.ordinal());
        tag.putLong("phase_start", phaseStart);
        tag.putInt("serial", serial);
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

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "forge", 4, state -> {
            if (seenSerial != serial) {
                seenSerial = serial;
                state.getController().forceAnimationReset();
            }
            return state.setAndContinue(CLIPS[phase.ordinal()]);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
