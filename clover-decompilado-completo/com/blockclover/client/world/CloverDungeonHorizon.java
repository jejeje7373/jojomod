package com.blockclover.client.world;

import com.blockclover.worldgen.CloverFirstDungeon;
import com.blockclover.worldgen.HageWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent.RenderFog;

final class CloverDungeonHorizon {
   private CloverDungeonHorizon() {
   }

   static boolean inHall(double u, double y, double v) {
      return u >= 56.0 && u < 120.0 && y >= -53.0 && y < -6.0 && v >= 100.0 && v < 256.0;
   }

   static void tint(RenderFog event) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && level.dimension() == HageWorld.LEVEL && event.getEnvironment() instanceof AtmosphericFogEnvironment) {
         Vec3 p = event.getCamera().position();
         if (inHall(CloverFirstDungeon.ORIGIN_Z - p.z, p.y - CloverFirstDungeon.ORIGIN_Y, p.x - CloverFirstDungeon.ORIGIN_X)) {
            FogData fog = event.getFogData();
            fog.color.set(0.2F, 0.286F, 0.322F, fog.color.w);
            fog.skyEnd = Math.min(fog.skyEnd, 8.0F);
         }
      }
   }

   static boolean beyond(double u, double y, double v, float end, float x0, float y0, float z0, float x1, float y1, float z1) {
      double dx = Math.max(0.0, Math.max(x0 - u, u - x1));
      double dz = Math.max(0.0, Math.max(z0 - v, v - z1));
      return y0 - y >= end || y - y1 >= end || dx * dx + dz * dz >= end * end;
   }
}
