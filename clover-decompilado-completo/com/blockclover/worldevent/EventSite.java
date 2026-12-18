package com.blockclover.worldevent;

import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayer.RespawnConfig;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

record EventSite(String id, int x, int y, int z, List<String> kinds, int bearing, boolean narrow) {
   static final int SETTLEMENT_THRESHOLD = 4;
   static final int HOME_THRESHOLD = 2;

   static List<EventSite> load() {
      try {
         List var1;
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(EventSite.class.getResourceAsStream("/blockclover/world_event_sites.json")), StandardCharsets.UTF_8
            )) {
            var1 = List.of((EventSite[])new Gson().fromJson(in, EventSite[].class));
         }

         return var1;
      } catch (IOException var5) {
         throw new IllegalStateException("Could not read public event grounds", var5);
      }
   }

   Vec3 center() {
      return new Vec3(this.x + 0.5, this.y, this.z + 0.5);
   }

   boolean reserved(ServerLevel level) {
      int fixtures = this.settlementBlocks(level);
      if (fixtures >= 4) {
         return true;
      } else if (fixtures < 2) {
         return false;
      } else {
         for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            RespawnConfig home = p.getRespawnConfig();
            if (home != null && home.respawnData().dimension() == HageWorld.LEVEL && this.near(home.respawnData().globalPos().pos(), 48)) {
               return true;
            }
         }

         return false;
      }
   }

   int settlementBlocks(ServerLevel level) {
      int count = 0;

      for (int cx = this.x - 30 >> 4; cx <= this.x + 30 >> 4; cx++) {
         for (int cz = this.z - 30 >> 4; cz <= this.z + 30 >> 4; cz++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk != null) {
               for (BlockPos pos : chunk.getBlockEntitiesPos()) {
                  if (this.near(pos, 30)) {
                     BlockState state = chunk.getBlockState(pos);
                     if (state.getBlock() instanceof BedBlock) {
                        if (state.getValue(BedBlock.PART) == BedPart.HEAD) {
                           count++;
                        }
                     } else if (state.getBlock() instanceof EnchantingTableBlock
                        || state.getBlock() instanceof EnderChestBlock
                        || chunk.getBlockEntity(pos) instanceof BaseContainerBlockEntity) {
                        count++;
                     }
                  }
               }
            }
         }
      }

      return count;
   }

   private boolean near(BlockPos p, int radius) {
      return Math.abs(p.getY() - this.y) <= 18 && Math.abs(p.getX() - this.x) <= radius && Math.abs(p.getZ() - this.z) <= radius;
   }

   boolean loaded(ServerLevel level) {
      return level.isPositionEntityTicking(BlockPos.containing(this.center())) && level.hasChunksAt(this.x - 30, this.z - 30, this.x + 30, this.z + 30);
   }

   boolean safe(ServerLevel level) {
      return !this.reserved(level) && SiteGround.near(level, this.center(), 0) != null;
   }
}
