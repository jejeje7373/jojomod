package com.blockclover.bench;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import org.jspecify.annotations.Nullable;

public final class BenchRig {
   public static final String TAG = "clover_bench";
   public static final int WARMUP_SECONDS = 5;
   public static final int SAMPLE_SECONDS = 20;

   private BenchRig() {
   }

   public static BenchRig.Placed spawn(ServerPlayer player, int figures, int distance, boolean variedLooks) {
      ServerLevel level = player.level();
      clear(level);
      List<BenchLayout.Spot> spots = BenchLayout.spots(figures, distance, player.getX(), player.getZ(), player.getYRot());
      Set<CloverAppearance> looks = new HashSet<>();
      int spawned = 0;

      for (int i = 0; i < spots.size(); i++) {
         Mannequin figure = spawnFigure(level, spots.get(i));
         if (figure != null) {
            spawned++;
            if (variedLooks) {
               CloverAppearance look = lookOf(i);
               looks.add(look);
               CloverAppearances.setLook(figure, look);
            }
         }
      }

      return new BenchRig.Placed(spots.size(), spawned, variedLooks ? looks.size() : Math.min(1, spawned));
   }

   public static CloverAppearance lookOf(int index) {
      return CloverAppearances.rolled(index);
   }

   @Nullable
   private static Mannequin spawnFigure(ServerLevel level, BenchLayout.Spot spot) {
      int blockX = Mth.floor(spot.x());
      int blockZ = Mth.floor(spot.z());
      if (!level.hasChunk(SectionPos.blockToSectionCoord(blockX), SectionPos.blockToSectionCoord(blockZ))) {
         return null;
      } else {
         double y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ);
         CompoundTag tag = new CompoundTag();
         tag.putBoolean("immovable", true);
         tag.putBoolean("hide_description", true);
         tag.putBoolean("Invulnerable", true);
         tag.putBoolean("Silent", true);
         if (EntityType.loadEntityRecursive(EntityTypes.MANNEQUIN, tag, level, EntitySpawnReason.COMMAND, loaded -> {
            loaded.snapTo(spot.x(), y, spot.z(), spot.yaw(), 0.0F);
            return loaded;
         }) instanceof Mannequin figure) {
            figure.setYHeadRot(spot.yaw());
            figure.setYBodyRot(spot.yaw());
            figure.addTag("clover_bench");
            return level.addFreshEntity(figure) ? figure : null;
         } else {
            return null;
         }
      }
   }

   public static int clear(ServerLevel level) {
      List<? extends Mannequin> figures = level.getEntities(EntityTypes.MANNEQUIN, figure -> figure.entityTags().contains("clover_bench"));
      figures.forEach(Entity::discard);
      return figures.size();
   }

   public static int clearAll(MinecraftServer server) {
      int removed = 0;

      for (ServerLevel level : server.getAllLevels()) {
         removed += clear(level);
      }

      return removed;
   }

   public record Placed(int requested, int spawned, int looks) {
   }
}
