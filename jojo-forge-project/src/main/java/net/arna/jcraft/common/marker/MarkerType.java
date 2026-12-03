package net.arna.jcraft.common.marker;

import com.mojang.datafixers.util.Pair;
import java.util.Optional;
import lombok.NonNull;
import net.minecraft.server.level.ServerLevel;

public interface MarkerType<I, T, M extends Marker<I, M>> {
   @NonNull
   M save(@NonNull I var1, @NonNull T var2);

   @NonNull
   Optional<Pair<I, T>> load(@NonNull M var1, @NonNull ServerLevel var2);
}
