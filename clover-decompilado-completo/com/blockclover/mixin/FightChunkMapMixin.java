package com.blockclover.mixin;

import com.blockclover.encounter.FightTracking;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ChunkMap.class})
abstract class FightChunkMapMixin implements FightTracking.Refresh {
   @Shadow
   @Final
   private Int2ObjectMap<?> entityMap;

   @Inject(
      method = {"addEntity"},
      at = {@At("HEAD")}
   )
   private void blockclover$admitBeforeSpawn(Entity entity, CallbackInfo ci) {
      if (entity instanceof ServerPlayer player) {
         FightTracking.beforePairing(player);
      }
   }

   @Inject(
      method = {"move"},
      at = {@At("HEAD")}
   )
   private void blockclover$admitBeforeMove(ServerPlayer player, CallbackInfo ci) {
      FightTracking.beforePairing(player);
   }

   @Override
   public void blockclover$refresh(Entity entity, ServerPlayer viewer) {
      if (this.entityMap.get(entity.getId()) instanceof FightTracking.Entry entry) {
         entry.updatePlayer(viewer);
      }
   }
}
