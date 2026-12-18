package com.blockclover.relic;

import com.blockclover.config.CloverServerConfig;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jspecify.annotations.Nullable;

public final class RelicSwitch {
   private static volatile boolean qaOff;

   private RelicSwitch() {
   }

   public static boolean on(@Nullable MinecraftServer server) {
      return onHere();
   }

   public static boolean onHere() {
      return !qaOff && (!FMLEnvironment.isProduction() || CloverServerConfig.relicsEnabled());
   }

   public static void qaForceOff(boolean off) {
      qaOff = off;
   }
}
