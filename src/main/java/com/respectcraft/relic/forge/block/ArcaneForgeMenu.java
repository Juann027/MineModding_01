package com.respectcraft.relic.forge.block;

import com.respectcraft.relic.forge.ArcaneForge;
import com.respectcraft.relic.forge.ForgeService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Menu da Arcane Forge (Etapa 4.18.2) <b>sem slots</b>, de proposito: os ingredientes sao referencias a ids de copias do
 * acervo exclusivo do jogador e nada entra na bancada. O menu so da ao servidor um ciclo de vida para validar: todo
 * pedido nomeia a posicao da bancada e tem de bater com o menu aberto ({@link #matches}), valido so enquanto a bancada
 * existe e o jogador esta no alcance. Varios jogadores podem ter o menu da mesma bancada aberto; o operador e um so.
 */
public class ArcaneForgeMenu extends AbstractContainerMenu {
    private final BlockPos pos;

    public ArcaneForgeMenu(int id, Inventory inventory, BlockPos pos) {
        super(ArcaneForge.MENU.get(), id);
        this.pos = pos.immutable();
    }

    public static ArcaneForgeMenu fromNetwork(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        return new ArcaneForgeMenu(id, inventory, buf.readBlockPos());
    }

    public BlockPos pos() { return pos; }

    public boolean matches(BlockPos requested) { return pos.equals(requested); }

    @Override
    public boolean stillValid(Player player) {
        return player.level().getBlockEntity(pos) instanceof ArcaneForgeBlockEntity && ForgeService.inRange(player, pos);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) ForgeService.menuClosed(player, pos);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
