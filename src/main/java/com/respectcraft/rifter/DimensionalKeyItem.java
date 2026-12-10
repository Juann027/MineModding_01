package com.respectcraft.rifter;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * {@code respectcraft:dimensional_key} (Dimension Rifter Phase 1). Two roles, both server-authoritative:
 *
 * <ul>
 *   <li><b>Credential</b>: destinations may require it ({@code item} requirement, consumption policy in the destination
 *   data; the Inverted Realm demo only requires holding it). It never goes into the workstation: the requirement reads
 *   the inventory and a transaction consumes it only after the destination was prepared.</li>
 *   <li><b>Return tether</b>: using it away from a Rifter opens a return rift to the journal's return point (the place
 *   the last rift left from), with the same safe preparation as a workstation rift. Never consumed by the tether.</li>
 * </ul>
 */
public class DimensionalKeyItem extends Item {
    public DimensionalKeyItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            return RifterService.beginTether(sp, stack) ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.respectcraft.dimensional_key.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.respectcraft.dimensional_key.tooltip.tether").withStyle(ChatFormatting.DARK_AQUA));
    }
}
