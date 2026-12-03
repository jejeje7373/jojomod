package net.arna.jcraft.common.compat;

import dev.architectury.platform.Platform;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI.API;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import lombok.NonNull;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public class FtbChunksCompat {
   private static FtbChunksCompat.Itf instance;

   public static FtbChunksCompat.Itf get() {
      if (instance == null) {
         boolean isLoaded = Platform.isModLoaded("ftbchunks");
         instance = (FtbChunksCompat.Itf)(isLoaded ? new FtbChunksCompat.Impl() : new FtbChunksCompat.Dummy());
      }

      return instance;
   }

   private static class Dummy implements FtbChunksCompat.Itf {
      @Override
      public boolean mayEdit(ServerPlayer player, ServerLevel level, @NonNull BlockPos pos) {
         if (pos == null) {
            throw new NullPointerException("pos is marked non-null but is null");
         } else {
            return true;
         }
      }
   }

   private static class Impl implements FtbChunksCompat.Itf {
      private static API api;

      @Override
      public boolean mayEdit(ServerPlayer player, ServerLevel level, @NonNull BlockPos pos) {
         if (pos == null) {
            throw new NullPointerException("pos is marked non-null but is null");
         } else {
            this.ensureInstance();
            if (!api.isManagerLoaded()) {
               return true;
            } else {
               ClaimedChunkManager manager = api.getManager();
               if (manager.getBypassProtection(player.getUUID())) {
                  return true;
               } else {
                  ClaimedChunk chunk = manager.getChunk(new ChunkDimPos(level, pos));
                  return chunk == null
                     || chunk.getTeamData().canPlayerUse(player, FTBChunksProperties.BLOCK_EDIT_MODE)
                     || chunk.getTeamData().canPlayerUse(player, FTBChunksProperties.BLOCK_EDIT_AND_INTERACT_MODE);
               }
            }
         }
      }

      private void ensureInstance() {
         if (api == null) {
            api = FTBChunksAPI.api();
         }
      }
   }

   public interface Itf {
      boolean mayEdit(ServerPlayer var1, ServerLevel var2, @NonNull BlockPos var3);
   }
}
