package net.arna.jcraft.client.renderer.effects;

import net.arna.jcraft.common.network.s2c.TimeAccelStatePacket;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.GameRules;

public final class TimeAccelerationEffectRenderer {
   public static void render(ClientLevel world) {
      if (world.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
         TimeAccelStatePacket.applyAcceleration(world, world::setDayTime);
      }
   }

   private TimeAccelerationEffectRenderer() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
