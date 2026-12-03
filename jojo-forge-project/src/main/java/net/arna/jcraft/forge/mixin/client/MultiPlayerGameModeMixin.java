package net.arna.jcraft.forge.mixin.client;

import net.arna.jcraft.client.util.BlockBreakerClient;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({MultiPlayerGameMode.class})
public class MultiPlayerGameModeMixin {
   @Shadow
   private float destroyProgress;

   @Inject(
      method = {"lambda$startDestroyBlock$1"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/multiplayer/ClientLevel;destroyBlockProgress(ILnet/minecraft/core/BlockPos;I)V"
      )}
   )
   private void setDestroyProgressOnBreakStart(
      BlockState blockState, LeftClickBlock event, BlockPos blockPos, Direction direction, int i, CallbackInfoReturnable<Packet<ServerGamePacketListener>> cir
   ) {
      int progress = BlockBreakerClient.getBreakProgress(blockPos);
      if (progress > 0) {
         this.destroyProgress = (float)progress / 10.0F;
      }
   }
}
