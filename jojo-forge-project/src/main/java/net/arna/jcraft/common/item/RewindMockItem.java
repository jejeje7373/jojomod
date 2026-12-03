package net.arna.jcraft.common.item;

import java.util.Optional;
import java.util.UUID;
import net.arna.jcraft.api.attack.moves.BlockMarkerMove;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.common.marker.BlockMarkerMoves;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class RewindMockItem extends MockItem {
   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand usedHand) {
      ItemStack mockItem = player.getItemInHand(usedHand);
      if (!(mockItem.getItem() instanceof RewindMockItem)) {
         return InteractionResultHolder.fail(mockItem);
      } else {
         ItemStack resolvedItem = resolveMockStack(mockItem);
         if (resolvedItem == mockItem) {
            return InteractionResultHolder.fail(mockItem);
         } else {
            player.setItemInHand(usedHand, resolvedItem);
            return InteractionResultHolder.success(resolvedItem);
         }
      }
   }

   public static ItemStack createMockStack(ItemStack stack, BlockMarkerMove move) {
      if (stack.getItem() instanceof RewindMockItem) {
         return stack;
      } else {
         ItemStack mockStack = MockItem.createMockStack(stack, JItemRegistry.REWIND_MOCK_ITEM);
         CompoundTag nbt = mockStack.getOrCreateTag();
         nbt.putUUID("RewindUuid", move.getUuid());
         nbt.putInt("RewindRun", move.getIteration().size());
         return mockStack;
      }
   }

   public static ItemStack resolveMockStack(ItemStack stack) {
      if (!(stack.getItem() instanceof RewindMockItem)) {
         return stack;
      } else {
         CompoundTag nbt = stack.getOrCreateTag();
         if (nbt.contains("RewindUuid") && nbt.contains("RewindRun")) {
            UUID uuid = nbt.getUUID("RewindUuid");
            int run = nbt.getInt("RewindRun");
            Optional<BlockMarkerMove> move = BlockMarkerMoves.findFirst(m -> uuid.equals(m.getUuid()));
            if (move.isEmpty()) {
               return ItemStack.EMPTY;
            } else if (move.get().getIteration().size() == run) {
               return stack;
            } else {
               return move.get().getIteration().get(run) ? ItemStack.EMPTY : MockItem.getMockedStack(stack);
            }
         } else {
            return ItemStack.EMPTY;
         }
      }
   }
}
