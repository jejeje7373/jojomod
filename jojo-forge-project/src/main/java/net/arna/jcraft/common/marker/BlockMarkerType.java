package net.arna.jcraft.common.marker;

import com.mojang.datafixers.util.Pair;
import java.util.Optional;
import lombok.NonNull;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public record BlockMarkerType(MarkerSavePredicate<BlockPos, BlockState> savePredicate, MarkerLoadPredicate<BlockMarker> loadPredicate)
   implements MarkerSavePredicate<BlockPos, BlockState>,
   MarkerLoadPredicate<BlockMarker>,
   MarkerType<BlockPos, BlockState, BlockMarker> {
   public boolean shouldSave(@NonNull BlockPos id, @NonNull BlockState object) {
      if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      } else if (object == null) {
         throw new NullPointerException("object is marked non-null but is null");
      } else {
         return this.savePredicate.shouldSave(id, object);
      }
   }

   public boolean shouldLoad(@NonNull BlockMarker marker, @NonNull ServerLevel level) {
      if (marker == null) {
         throw new NullPointerException("marker is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         return this.loadPredicate.shouldLoad(marker, level);
      }
   }

   @NotNull
   public BlockMarker save(@NonNull BlockPos id, @NonNull BlockState object) {
      if (id == null) {
         throw new NullPointerException("id is marked non-null but is null");
      } else if (object == null) {
         throw new NullPointerException("object is marked non-null but is null");
      } else {
         return new BlockMarker(id, object);
      }
   }

   @NotNull
   public Optional<Pair<BlockPos, BlockState>> load(@NonNull BlockMarker marker, @NonNull ServerLevel level) {
      if (marker == null) {
         throw new NullPointerException("marker is marked non-null but is null");
      } else if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         level.setBlock(marker.pos(), marker.state(), 2);
         return Optional.of(Pair.of(marker.pos(), marker.state()));
      }
   }
}
