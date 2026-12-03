package net.arna.jcraft.common.block.tile;

import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.registry.JBlockEntityTypeRegistry;
import net.arna.jcraft.common.block.CoffinBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class CoffinTileEntity extends BlockEntity {
   public static final AzCommand OPEN = AzCommand.create("base_controller", "animation.coffin.open", AzPlayBehaviors.LOOP);
   public static final AzCommand CLOSE = AzCommand.create("base_controller", "animation.coffin.closed", AzPlayBehaviors.LOOP);

   public CoffinTileEntity(BlockPos pos, BlockState state) {
      super((BlockEntityType)JBlockEntityTypeRegistry.COFFIN_TILE.get(), pos, state);
   }

   public static void tickClient(@NonNull Level level, @NonNull BlockPos pos, @NonNull BlockState state, @NonNull CoffinTileEntity blockEntity) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else if (state == null) {
         throw new NullPointerException("state is marked non-null but is null");
      } else if (blockEntity == null) {
         throw new NullPointerException("blockEntity is marked non-null but is null");
      } else {
         if ((Boolean)state.getValue(CoffinBlock.OCCUPIED)) {
            CLOSE.sendForBlockEntity(blockEntity);
         } else {
            OPEN.sendForBlockEntity(blockEntity);
         }
      }
   }
}
