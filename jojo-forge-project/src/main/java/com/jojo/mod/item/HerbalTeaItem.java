package com.jojo.mod.item;

import com.jojo.mod.stand.tusk.TuskHerbalTeaSequence;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public final class HerbalTeaItem extends Item {
   public HerbalTeaItem(Properties properties) {
      super(properties);
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (level.isClientSide()) {
         return InteractionResultHolder.sidedSuccess(stack, true);
      } else {
         if (player instanceof ServerPlayer serverPlayer && TuskHerbalTeaSequence.tryStart(serverPlayer)) {
            return InteractionResultHolder.consume(stack);
         }

         return InteractionResultHolder.fail(stack);
      }
   }
}
