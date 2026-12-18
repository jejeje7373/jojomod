package com.blockclover.client.camera;

import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.combat.ClientHitFeel;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.exam.ClientKikka;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3fc;

public final class CloverImpactShake {
   private static double startedAt = -1.0;
   private static double amplitude;
   private static double seed;
   private static double seconds = 0.35;
   private static Vec3 last = Vec3.ZERO;

   private CloverImpactShake() {
   }

   public static void register(IEventBus modBus) {
      NeoForge.EVENT_BUS.addListener(e -> startedAt = -1.0);
   }

   private static double clock() {
      return System.nanoTime() * 1.0E-9;
   }

   public static void hit(float strength) {
      hit(strength, 0.35);
   }

   public static void hit(double strength, double length) {
      double wanted = CloverCameraMath.shakeAmplitude(strength, CloverClientConfig.impactShake());
      double now = clock();
      double left = startedAt < 0.0 ? 0.0 : CloverCameraMath.shakeLeft(now - startedAt, amplitude, seconds);
      if (!(wanted <= left)) {
         startedAt = now;
         amplitude = wanted;
         seconds = length;
         seed = now * 7.31 % (Math.PI * 2);
      }
   }

   public static boolean suppressed() {
      return CloverClientConfig.previewingFraming()
         || ClientCeremony.active()
         || ClientRevchiCutscene.active()
         || ClientKikka.active()
         || ClientOverlookCutscene.active()
         || CloverTaskCamera.inTask();
   }

   public static Vec3 offsetFor(Camera camera) {
      last = Vec3.ZERO;
      if (suppressed()) {
         return last;
      } else {
         Vec3 offset = ClientHitFeel.cameraOffset(camera);
         if (startedAt >= 0.0) {
            double[] o = CloverCameraMath.shake(clock() - startedAt, amplitude, seed, seconds);
            if (o[0] == 0.0 && o[1] == 0.0) {
               startedAt = -1.0;
            } else {
               Vector3fc left = camera.leftVector();
               Vector3fc up = camera.upVector();
               offset = offset.add(-left.x() * o[0] + up.x() * o[1], -left.y() * o[0] + up.y() * o[1], -left.z() * o[0] + up.z() * o[1]);
            }
         }

         if (offset == Vec3.ZERO) {
            return last;
         } else if (camera.entity() != null && !CloverCameraOcclusion.free(camera.entity().level(), camera.position().add(offset))) {
            return last;
         } else {
            last = offset;
            return last;
         }
      }
   }

   public static double amplitude() {
      return amplitude;
   }

   public static Vec3 lastOffset() {
      return last;
   }
}
