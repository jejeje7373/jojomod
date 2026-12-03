package net.arna.jcraft.mixin;

import java.util.Objects;
import net.arna.jcraft.common.events.JBlockEvents;
import net.arna.jcraft.mixin_logic.LevelAddon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Level.class})
public class LevelMixin implements LevelAddon {
   @Unique
   private boolean ignoreSetBlock = false;
   @Unique
   private static final String MINECRAFT_SERVER_NAME = MinecraftServer.class.getName();
   @Unique
   private static final String LEVEL_CHUNK_NAME = LevelChunk.class.getName();

   @Inject(
      method = {"setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   public void jcraft$fireBeforeSetEvent(BlockPos pos, BlockState newState, int flags, CallbackInfoReturnable<Boolean> cir) {
      if (!this.ignoreSetBlock) {
         Level level = (Level)(Object)this;
         BlockState oldState = level.getBlockState(pos);
         if (!Objects.equals(oldState, newState)) {
            if (((JBlockEvents.BeforeSet)JBlockEvents.BEFORE_SET.invoker()).setBlock(pos, oldState, newState, level).interruptsFurtherEvaluation()) {
               cir.setReturnValue(false);
               cir.cancel();
            }
         }
      }
   }

   @Override
   public void jcraft$setIgnoreSetBlock(boolean value) {
      this.ignoreSetBlock = value;
   }
}
