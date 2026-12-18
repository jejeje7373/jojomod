package com.blockclover.client.exam;

import com.blockclover.BlockClover;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;

final class KikkaCamera {
   private KikkaCamera() {
   }

   static KikkaCamera.Rails load(ResourceManager resources) throws IOException {
      KikkaCamera.Rails var3;
      try (
         InputStream stream = resources.open(BlockClover.id("kikka/camera.json.gz"));
         InputStreamReader reader = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8);
      ) {
         var3 = (KikkaCamera.Rails)new Gson().fromJson(reader, KikkaCamera.Rails.class);
      }

      return var3;
   }

   private static Vec3 interpolate(double[] a, double[] b, double t, int i) {
      return new Vec3(a[i] + (b[i] - a[i]) * t, a[i + 1] + (b[i + 1] - a[i + 1]) * t, a[i + 2] + (b[i + 2] - a[i + 2]) * t);
   }

   record Frame(String shot, Vec3 eye, Vec3 direction, float fov) {
   }

   record Rail(double duration, KikkaCamera.Shot[] shots) {
      KikkaCamera.Frame sample(double seconds) {
         int index = 0;

         while (index + 1 < this.shots.length && seconds >= this.shots[index + 1].start) {
            index++;
         }

         KikkaCamera.Shot shot = this.shots[index];
         double end = index + 1 < this.shots.length ? this.shots[index + 1].start : this.duration;
         double fraction = Math.clamp((seconds - shot.start) / (end - shot.start), 0.0, 1.0);
         int last = shot.keys.length - 1;
         double key = fraction * last;
         int left = Math.min((int)key, last - 1);
         double t = key - left;
         double[] a = shot.keys[left];
         double[] b = shot.keys[left + 1];
         Vec3 eye = KikkaCamera.interpolate(a, b, t, 0);
         Vec3 direction = KikkaCamera.interpolate(a, b, t, 3).normalize();
         return new KikkaCamera.Frame(shot.name, eye, direction, (float)(a[6] + (b[6] - a[6]) * t));
      }
   }

   record Rails(KikkaCamera.Rail arrival, KikkaCamera.Rail arena) {
   }

   record Shot(String name, double start, double[][] keys) {
   }
}
