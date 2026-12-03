package net.arna.jcraft.forge.mixin;

import net.arna.jcraft.common.tickable.Timestops;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.LevelTickAccess;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin({LevelAccessor.class})
public interface TimestopBlockMixin {
   @Shadow
   LevelTickAccess<Block> getBlockTicks();

   @Shadow
   <T> ScheduledTick<T> createTick(BlockPos var1, T var2, int var3, TickPriority var4);

   @Shadow
   <T> ScheduledTick<T> createTick(BlockPos var1, T var2, int var3);

   @Shadow
   LevelTickAccess<Fluid> getFluidTicks();

   @Overwrite
   default void scheduleTick(BlockPos pos, Block block, int delay, TickPriority priority) {
      int ticks = Timestops.getTicksIfInTSRange(pos);
      if (ticks > 0) {
         LevelAccessor worldAccess = (LevelAccessor)(Object)this;
         worldAccess.getBlockTicks()
            .schedule(new ScheduledTick(block, pos, worldAccess.getLevelData().getGameTime() + (long)ticks + (long)delay, priority, worldAccess.nextSubTickCount()));
      } else {
         this.getBlockTicks().schedule(this.createTick(pos, block, delay, priority));
      }
   }

   @Overwrite
   default void scheduleTick(BlockPos pos, Block block, int delay) {
      int ticks = Timestops.getTicksIfInTSRange(pos);
      if (ticks > 0) {
         LevelAccessor worldAccess = (LevelAccessor)(Object)this;
         worldAccess.getBlockTicks().schedule(new ScheduledTick(block, pos, worldAccess.getLevelData().getGameTime() + (long)ticks + (long)delay, worldAccess.nextSubTickCount()));
      } else {
         this.getBlockTicks().schedule(this.createTick(pos, block, delay));
      }
   }

   @Overwrite
   default void scheduleTick(BlockPos pos, Fluid fluid, int delay, TickPriority priority) {
      int ticks = Timestops.getTicksIfInTSRange(pos);
      if (ticks > 0) {
         LevelAccessor worldAccess = (LevelAccessor)(Object)this;
         worldAccess.getFluidTicks()
            .schedule(new ScheduledTick(fluid, pos, worldAccess.getLevelData().getGameTime() + (long)ticks + (long)delay, priority, worldAccess.nextSubTickCount()));
      } else {
         this.getFluidTicks().schedule(this.createTick(pos, fluid, delay, priority));
      }
   }

   @Overwrite
   default void scheduleTick(BlockPos pos, Fluid fluid, int delay) {
      int ticks = Timestops.getTicksIfInTSRange(pos);
      if (ticks > 0) {
         LevelAccessor worldAccess = (LevelAccessor)(Object)this;
         worldAccess.getFluidTicks().schedule(new ScheduledTick(fluid, pos, worldAccess.getLevelData().getGameTime() + (long)ticks + (long)delay, worldAccess.nextSubTickCount()));
      } else {
         this.getFluidTicks().schedule(this.createTick(pos, fluid, delay));
      }
   }
}
