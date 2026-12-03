package com.jojo.mod.item;

import com.jojo.mod.network.ModNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public final class SpinLessonNoteItem extends Item {
   public SpinLessonNoteItem(Properties properties) {
      super(properties);
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
         ModNetwork.sendOpenSpinLessonBook(serverPlayer);
         player.awardStat(Stats.ITEM_USED.get(this));
      }

      return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
   }
}
