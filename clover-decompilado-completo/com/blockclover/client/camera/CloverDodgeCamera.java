package com.blockclover.client.camera;

import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.combat.ComboOneMotion;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class CloverDodgeCamera {
   static final double SPRING = 0.07;
   static final double SETTLE = 0.5;
   private static long lastNanos;
   private static double frameDt;
   private static boolean live;
   private static boolean frameStepped;
   private static double x;
   private static double z;
   private static double vx;
   private static double vz;
   private static double outX;
   private static double outZ;
   private static double since = 0.5;

   private CloverDodgeCamera() {
   }

   public static void beginFrame(DeltaTracker deltaTracker) {
      frameDt = Math.clamp(deltaTracker.getRealtimeDeltaTicks() / 20.0, 0.0, 0.1);
      frameStepped = false;
   }

   public static Vec3 pivot(Player player, Vec3 pivot, float partial) {
      if (frameStepped) {
         return new Vec3(outX, pivot.y, outZ);
      } else {
         long nanos = System.nanoTime();
         double gap = lastNanos == 0L ? Double.MAX_VALUE : (nanos - lastNanos) * 1.0E-9;
         double dt = Math.clamp(frameDt > 0.0 ? frameDt : gap, 0.0, 0.1);
         lastNanos = nanos;
         if (gap > 0.25) {
            live = false;
         }

         Vec3 feet = player.getPosition(partial);
         Vec3 body = player instanceof AbstractClientPlayer client ? ClientDodgePose.dodgeFeet(client, partial, feet) : feet;
         boolean dodging = body != feet;
         double[] next = step(new double[]{x, z, vx, vz, since}, live, dodging, pivot.x + body.x - feet.x, pivot.z + body.z - feet.z, dt);
         x = next[0];
         z = next[1];
         vx = next[2];
         vz = next[3];
         since = next[4];
         outX = next[5];
         outZ = next[6];
         live = true;
         frameStepped = frameDt > 0.0;
         return new Vec3(outX, pivot.y, outZ);
      }
   }

   static void reset() {
      live = false;
      frameDt = 0.0;
      frameStepped = false;
      since = 0.5;
   }

   static double[] step(double[] s, boolean live, boolean dodging, double tx, double tz, double dt) {
      double since = dodging ? 0.0 : s[4] + dt;
      if (live && !(since >= 0.5)) {
         double[] nx = CloverCameraMath.smoothDamp(s[0], s[2], tx, 0.07, dt);
         double[] nz = CloverCameraMath.smoothDamp(s[1], s[3], tz, 0.07, dt);
         double w = since / 0.5;
         w = w * w * (3.0 - 2.0 * w);
         return new double[]{nx[0], nz[0], nx[1], nz[1], since, nx[0] + (tx - nx[0]) * w, nz[0] + (tz - nz[0]) * w};
      } else {
         return new double[]{tx, tz, 0.0, 0.0, Math.min(since, 0.5), tx, tz};
      }
   }

   public static double[][] simulate(int strafe, int forward, int physicsTicks, double fps, double seconds) {
      ComboOneMotion.DodgeTake take = ComboOneMotion.dodgeTake(strafe, forward);
      int frames = (int)Math.round(seconds * fps);
      double[][] out = new double[frames + 1][];
      double[] s = new double[]{0.0, 0.0, 0.0, 0.0, 0.5};
      boolean on = false;

      for (int i = 0; i <= frames; i++) {
         double age = i / fps * 20.0;
         double physics = Math.clamp(age / Math.max(1, physicsTicks), 0.0, 1.0);
         boolean dodging = take.seconds(age) * 60.0 < take.endFrame();
         double body = dodging ? ClientDodgePose.drawnFraction(physics, age, physicsTicks, take.travelFraction(take.seconds(age))) : physics;
         double[] next = step(s, on, dodging, body, 0.0, 1.0 / fps);
         s = new double[]{next[0], next[1], next[2], next[3], next[4]};
         on = true;
         out[i] = new double[]{i / fps, physics, body, next[5], physics};
      }

      return out;
   }
}
