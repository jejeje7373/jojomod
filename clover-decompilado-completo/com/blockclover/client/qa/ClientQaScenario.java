package com.blockclover.client.qa;

import net.minecraft.client.Minecraft;

public interface ClientQaScenario {
   String description();

   default boolean needsWorld() {
      return true;
   }

   default long timeoutSeconds() {
      return 300L;
   }

   void build(ClientAudit.Script var1);

   default void cleanup(Minecraft mc) {
   }
}
