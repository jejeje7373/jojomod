package net.samuel.softandwet.util;

import java.util.UUID;
import org.jetbrains.annotations.Nullable;

public interface FrictionlessSource {
   @Nullable
   UUID saw$getFrictionSource();

   void saw$setFrictionSource(@Nullable UUID var1);
}
