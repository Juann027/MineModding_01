package com.respectcraft.rifter.menu;

import com.respectcraft.rifter.DimensionRifter;
import com.respectcraft.rifter.RifterConfig;
import com.respectcraft.rifter.block.DimensionRifterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import javax.annotation.Nullable;

/**
 * Server-tracked menu of a Dimension Rifter (Dimension Rifter Phase 1). It has <b>no item slots</b>, on purpose: the key
 * "slot" of the screen shows the matching key from the player's own inventory, and a requirement transaction consumes it
 * there only when a destination is committed. Nothing is ever moved into the workstation, so closing the screen,
 * breaking the block, disconnecting or two players using the same Rifter can never lose or duplicate items.
 *
 * <p>The menu gives the server a lifecycle to validate against: every request names the workstation position and must
 * match the player's open menu ({@link #matches}), which is still valid only while the workstation exists and the player
 * is within range. Several players may have the menu of one Rifter open; only the operator lock decides who drives it.
 */
public class DimensionRifterMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    /** Server side only: the viewer, whose own inventory is mirrored while this slotless menu is open. */
    private final @Nullable ServerPlayer viewer;
    private final ItemStack[] mirrored;

    public DimensionRifterMenu(int id, Inventory inventory, BlockPos pos) {
        super(DimensionRifter.MENU.get(), id);
        this.pos = pos.immutable();
        this.viewer = inventory.player instanceof ServerPlayer sp ? sp : null;
        this.mirrored = new ItemStack[viewer == null ? 0 : inventory.getContainerSize()];
        for (int i = 0; i < mirrored.length; i++) mirrored[i] = inventory.getItem(i).copy();
    }

    /**
     * Vanilla only synchronizes the open menu's slots; this menu has none, so a key or pearl that enters or leaves the
     * inventory while the screen is open (pickup, command, another mod) would leave the screen's requirement indicators
     * stale until it closes (Phase 1.1). Changed slots are sent straight to the client inventory (container -2, the same
     * packet vanilla uses for pick-block).
     */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (viewer == null || viewer.connection == null) return;
        Inventory inv = viewer.getInventory();
        for (int i = 0; i < mirrored.length && i < inv.getContainerSize(); i++) {
            ItemStack now = inv.getItem(i);
            if (!ItemStack.matches(mirrored[i], now)) {
                mirrored[i] = now.copy();
                viewer.connection.send(new ClientboundContainerSetSlotPacket(-2, 0, i, now.copy()));
            }
        }
    }

    public static DimensionRifterMenu fromNetwork(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        return new DimensionRifterMenu(id, inventory, buf.readBlockPos());
    }

    public BlockPos pos() { return pos; }

    public boolean matches(BlockPos requested) { return pos.equals(requested); }

    @Override
    public boolean stillValid(Player player) {
        if (!(player.level().getBlockEntity(pos) instanceof DimensionRifterBlockEntity)) return false;
        double range = RifterConfig.interactionRange() + 2.0;
        return player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5) <= range * range;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
