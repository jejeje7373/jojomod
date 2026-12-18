package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.world.CloverOculus;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.ImageIO;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

final class HagePodiumOculusScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 SPEAKER = new Vec3(237.5, 114.0, -199.5);
   private final HageOculusScenario captures = new HageOculusScenario();
   private double previousFovEffect;

   void addSteps(ClientAudit.Script script) {
      Path frames = script.output().resolve("screenshots");
      script.action("podium_match_lab_lens", GAME, 0.0F, (mc, s) -> {
         this.previousFovEffect = (Double)mc.options.fovEffectScale().get();
         mc.options.fovEffectScale().set(0.0);
      });
      this.upperGallery(script, frames);
      this.photograph(script, frames, "floor", SPEAKER.add(-13.0, -2.38, -13.0), SPEAKER.add(0.0, 4.7, 0.0), 63);
      this.photograph(script, frames, "gallery", new Vec3(218.0, 125.62, -185.0), SPEAKER.add(-2.0, 7.5, 0.0), 73);
      double[] heights = new double[]{114.75, 116.5, 118.5};

      for (int i = 0; i < heights.length; i++) {
         String prefix = "podium_height_" + i + "_";
         Vec3 eye = new Vec3(236.5, heights[i], -211.0);
         camera(script, prefix, eye, eye.add(0.0, 0.0, 12.0), 30);
         layers(script, prefix, false, true, false, 2.0);
         this.captures.capturePair(script, frames, prefix);
      }

      script.action(
         "podium_height_check",
         GAME,
         0.0F,
         (mc, s) -> {
            double[] strength = new double[heights.length];

            for (int ix = 0; ix < heights.length; ix++) {
               String prefixx = "podium_height_" + ix + "_";
               BufferedImage a = image(frames, prefixx, "before");
               BufferedImage b = image(frames, prefixx, "after");
               int cx = a.getWidth() / 2;
               int cy = a.getHeight() / 2;
               double[] pixels = new double[49];

               for (int x = 0; x < pixels.length; x++) {
                  int before = red(a.getRGB(cx + x - 24, cy));
                  int after = red(b.getRGB(cx + x - 24, cy));
                  pixels[x] = 255.0 * (after - before) / Math.max(1, 255 - before);
               }

               Arrays.sort(pixels);
               strength[ix] = pixels[pixels.length / 2];
            }

            HageQa.result(
               s,
               "podium_fade",
               strength[0] == 0.0 && strength[1] > 1.0 && strength[2] > strength[1] + 1.0,
               "Median red lift at world elevations " + Arrays.toString(heights) + " was " + Arrays.toString(strength)
            );
            CloverOculus.setQaEffects(true, true, true, -1.0);
            mc.options.fovEffectScale().set(this.previousFovEffect);
         }
      );
      camera(script, "podium_wall_", new Vec3(250.97, 171.5, -188.09), new Vec3(226.5, 174.3, -199.5), 38);
      this.captures.probePass(script, frames, "podium_wall_", 0.0);
   }

   private void upperGallery(ClientAudit.Script script, Path frames) {
      String prefix = "clover_upper_gallery_";
      camera(script, prefix, new Vec3(244.0, 167.62, -204.5), new Vec3(226.5, 183.5, -199.5), 67);
      layers(script, prefix + "full_", true, true, true, 2.0);
      this.captures.capturePair(script, frames, prefix + "full_");
      layers(script, prefix + "air_", false, true, false, 2.0);
      this.captures.capturePair(script, frames, prefix + "air_");
      script.action(prefix + "join", GAME, 0.0F, (mc, s) -> {
         BufferedImage before = image(frames, prefix + "air_", "before");
         BufferedImage after = image(frames, prefix + "air_", "after");
         double weakest = 1.0;
         int w = before.getWidth();
         int h = before.getHeight();

         for (double row : new double[]{0.5, 0.64, 0.78}) {
            double low = 1.0;
            double high = 0.0;

            for (int column = 0; column <= 5; column++) {
               int x = w / 2 + (int)Math.round(h * (column - 3) * 1.7777777777777777 * 0.02);
               int y = (int)Math.round(h * row);
               double[] lift = new double[81];

               for (int i = 0; i < lift.length; i++) {
                  int px = x + i % 9 - 4;
                  int py = y + i / 9 - 4;
                  int a = red(before.getRGB(px, py));
                  int b = red(after.getRGB(px, py));
                  lift[i] = (double)(b - a) / Math.max(1, 255 - a);
               }

               Arrays.sort(lift);
               low = Math.min(low, lift[40]);
               high = Math.max(high, lift[40]);
            }

            weakest = Math.min(weakest, high > 0.0 ? low / high : 0.0);
         }

         HageQa.result(s, "upper_gallery_continuous_light", weakest >= 0.6, "Minimum seam-to-core light ratio across three sightlines was " + weakest);
      });
   }

   private void photograph(ClientAudit.Script script, Path frames, String view, Vec3 eye, Vec3 look, int fov) {
      String prefix = "podium_" + view + "_";
      camera(script, prefix, eye, look, fov);
      layers(script, prefix + "full_", true, true, true, 2.0);
      this.captures.capturePair(script, frames, prefix + "full_");
      layers(script, prefix + "shaft_", false, true, false, 2.0);
      this.captures.capturePair(script, frames, prefix + "shaft_");
      layers(script, prefix + "dust_", false, false, true, 2.0);
      this.captures.capturePair(script, frames, prefix + "dust_");
      layers(script, prefix + "later_", false, false, true, 3.5);
      this.captures.capturePair(script, frames, prefix + "later_");
      script.action(prefix + "lower_light_and_motion", GAME, 0.0F, (mc, s) -> {
         int[] rays = difference(frames, prefix + "shaft_");
         int[] first = difference(frames, prefix + "dust_");
         int[] later = difference(frames, prefix + "later_");
         int lit = 0;
         int moved = 0;
         int air = 0;

         for (int i = 0; i < first.length; i++) {
            if (rays[i] >= 6) {
               air++;
            }

            if (first[i] >= 5) {
               lit++;
               if (Math.abs(first[i] - later[i]) >= 4) {
                  moved++;
               }
            }
         }

         HageQa.result(s, prefix + "shafts", air > first.length / 200, air + " pixels of lower light");
         HageQa.result(s, prefix + "motes", lit > 100 && moved > lit / 2, lit + " visible dust pixels; " + moved + " moved in 1.5 seconds");
      });
   }

   private static void camera(ClientAudit.Script script, String name, Vec3 eye, Vec3 look, int fov) {
      script.action(
         name + "go",
         GAME,
         0.25F,
         (mc, s) -> {
            mc.options.fov().set(fov);
            Vec3 dir = look.subtract(eye);
            HageQa.teleport(
               mc,
               eye.x,
               eye.y - 1.62,
               eye.z,
               (float)Math.toDegrees(Math.atan2(-dir.x, dir.z)),
               (float)(-Math.toDegrees(Math.atan2(dir.y, dir.horizontalDistance()))),
               GameType.SPECTATOR
            );
         }
      );
      script.waitFor(name + "settled", GAME, 0.5F, 40.0F, HageQa.settled(eye.x, eye.z, 4));
   }

   private static void layers(ClientAudit.Script script, String name, boolean halo, boolean rays, boolean dust, double seconds) {
      script.action(name + "layers", GAME, 0.25F, (mc, s) -> CloverOculus.setQaEffects(halo, rays, dust, seconds));
   }

   private static BufferedImage image(Path frames, String name, String layer) throws IOException {
      return ImageIO.read(frames.resolve(name + layer + "_pass.png").toFile());
   }

   private static int red(int rgb) {
      return rgb >> 16 & 0xFF;
   }

   private static int[] difference(Path frames, String prefix) throws IOException {
      BufferedImage a = image(frames, prefix, "before");
      BufferedImage b = image(frames, prefix, "after");
      int w = a.getWidth();
      int h = a.getHeight();
      int[] before = a.getRGB(0, 0, w, h, null, 0, w);
      int[] after = b.getRGB(0, 0, w, h, null, 0, w);

      for (int i = 0; i < before.length; i++) {
         after[i] = red(after[i]) - red(before[i]);
      }

      return after;
   }
}
