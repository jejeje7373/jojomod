package com.blockclover.mixin;

import com.blockclover.performance.NaturalSpawningOptimization;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ChunkMap.class})
abstract class ChunkMapSpawningMixin implements NaturalSpawningOptimization.SpawningPlayerLookup {
   @Shadow
   @Final
   private PlayerMap playerMap;
   @Unique
   @Nullable
   private NaturalSpawningOptimization.SpatialPlayerGrid<ServerPlayer> blockclover$spawningGrid;
   @Unique
   private boolean blockclover$spawningGridActive;
   @Unique
   private boolean blockclover$nearestMatchesLevelPlayers;

   @Override
   public boolean blockclover$beginSpawningTick(ServerLevel level) {
      Set<ServerPlayer> mapPlayers = this.playerMap.getAllPlayers();
      if (!NaturalSpawningOptimization.shouldUseSpatialGrid(mapPlayers.size())) {
         this.blockclover$spawningGridActive = false;
         this.blockclover$nearestMatchesLevelPlayers = false;
         return false;
      } else {
         NaturalSpawningOptimization.SpatialPlayerGrid<ServerPlayer> grid = this.blockclover$spawningGrid;
         if (grid == null) {
            grid = new NaturalSpawningOptimization.SpatialPlayerGrid<>();
            this.blockclover$spawningGrid = grid;
         }

         grid.reset();

         for (ServerPlayer player : mapPlayers) {
            if (!player.isSpectator()) {
               grid.add(player, player.getX(), player.getZ());
            }
         }

         this.blockclover$spawningGridActive = true;
         this.blockclover$nearestMatchesLevelPlayers = mapPlayers.size() == level.players().size();
         return true;
      }
   }

   @Override
   public void blockclover$endSpawningTick() {
      if (this.blockclover$spawningGridActive) {
         this.blockclover$spawningGridActive = false;
         this.blockclover$nearestMatchesLevelPlayers = false;
         if (this.blockclover$spawningGrid != null) {
            this.blockclover$spawningGrid.reset();
         }
      }
   }

   @Nullable
   @Override
   public ServerPlayer blockclover$findNearestSpawningPlayer(double x, double y, double z) {
      NaturalSpawningOptimization.SpatialPlayerGrid<ServerPlayer> grid = this.blockclover$spawningGrid;
      return this.blockclover$spawningGridActive && this.blockclover$nearestMatchesLevelPlayers && grid != null
         ? grid.findNearestWithinSpawnRange(x, y, z, NaturalSpawningOptimization.SERVER_PLAYER_POS)
         : null;
   }

   @Inject(
      method = {"anyPlayerCloseEnoughForSpawningInternal(Lnet/minecraft/world/level/ChunkPos;)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$fastAnyPlayerClose(ChunkPos pos, CallbackInfoReturnable<Boolean> cir) {
      NaturalSpawningOptimization.SpatialPlayerGrid<ServerPlayer> grid = this.blockclover$spawningGrid;
      if (this.blockclover$spawningGridActive && grid != null) {
         cir.setReturnValue(grid.anyPlayerCloseEnoughForSpawning(pos.x(), pos.z(), NaturalSpawningOptimization.SERVER_PLAYER_POS));
      }
   }

   @Inject(
      method = {"getPlayersCloseForSpawning(Lnet/minecraft/world/level/ChunkPos;)Ljava/util/List;"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/google/common/collect/ImmutableList;builder()Lcom/google/common/collect/ImmutableList$Builder;"
      )},
      cancellable = true
   )
   private void blockclover$fastPlayersClose(ChunkPos pos, CallbackInfoReturnable<List<ServerPlayer>> cir) {
      NaturalSpawningOptimization.SpatialPlayerGrid<ServerPlayer> grid = this.blockclover$spawningGrid;
      if (this.blockclover$spawningGridActive && grid != null) {
         cir.setReturnValue(grid.playersCloseForSpawning(pos.x(), pos.z(), NaturalSpawningOptimization.SERVER_PLAYER_POS));
      }
   }
}
