package net.arna.jcraft.platform;

import dev.architectury.injectables.annotations.ExpectPlatform;
import dev.architectury.injectables.annotations.ExpectPlatform.Transformed;
import net.arna.jcraft.platform.forge.JPermsPlatformImpl;
import net.minecraft.server.level.ServerPlayer;

public class JPermsPlatform {
   @ExpectPlatform
   @Transformed
   public static boolean hasPerm(ServerPlayer player, String permission, boolean defaultValue) {
      return JPermsPlatformImpl.hasPerm(player, permission, defaultValue);
   }
}
