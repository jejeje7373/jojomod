package com.blockclover.mixin;

import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightTracking;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(
   targets = {"net.minecraft.server.level.ChunkMap$TrackedEntity"}
)
abstract class FightTrackedEntityMixin implements FightTracking.Entry {
   @Shadow
   @Final
   private Entity entity;

   @Shadow
   @Override
   public abstract void updatePlayer(ServerPlayer var1);

   @Shadow
   public abstract void removePlayer(ServerPlayer var1);

   @ModifyExpressionValue(
      method = {"updatePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ChunkMap;isChunkTracked(Lnet/minecraft/server/level/ServerPlayer;II)Z"
      )}
   )
   private boolean blockclover$chunkReady(boolean ready, ServerPlayer viewer) {
      if (!ready) {
         FightTracking.awaitChunk(this.entity, viewer);
      }

      return ready;
   }

   @ModifyVariable(
      method = {"updatePlayer"},
      at = @At("LOAD"),
      ordinal = 0,
      require = 1,
      allow = 1
   )
   private boolean blockclover$visibility(boolean eligible, ServerPlayer viewer) {
      if (this.entity instanceof ServerPlayer subject) {
         FightGroups.PlayerView mode = eligible ? FightGroups.playerView(viewer, subject) : FightGroups.PlayerView.HIDDEN;
         boolean ghost = mode == FightGroups.PlayerView.GHOST;
         if (ghost != FightTracking.watching(subject, viewer)) {
            if (ghost) {
               this.removePlayer(viewer);
            }

            FightTracking.watch(subject, viewer, ghost);
         }

         return mode == FightGroups.PlayerView.FULL;
      } else {
         return eligible && FightGroups.canTrack(viewer, this.entity);
      }
   }
}
