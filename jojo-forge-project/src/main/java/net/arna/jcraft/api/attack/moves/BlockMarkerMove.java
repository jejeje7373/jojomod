package net.arna.jcraft.api.attack.moves;

import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public interface BlockMarkerMove {
   boolean isResolving();

   void setResolving(boolean var1);

   boolean addBlock(@NonNull BlockPos var1, @NonNull BlockState var2, @NonNull Level var3);

   boolean removeBlock(@NonNull BlockPos var1, @NonNull Level var2);

   boolean isInRange(@NonNull BlockPos var1, @NonNull Level var2);

   boolean isRecording();

   UUID getUuid();

   List<Boolean> getIteration();
}
