package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.world.CloverOculus;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class HageOculusScenario implements ClientQaScenario {
   private static final Vec3 SEAL = new Vec3(226.5, 200.0, -199.5);
   private static final List<HageOculusScenario.View> INSIDE = List.of(
      new HageOculusScenario.View("oblique", new Vec3(244.0, 167.62, -204.5), SEAL.add(0.0, -16.5, 0.0), 67),
      new HageOculusScenario.View("gallery", new Vec3(227.0, 173.0, -199.5), SEAL, 45),
      new HageOculusScenario.View("floor", new Vec3(227.0, 111.62, -199.5), SEAL, 32)
   );
   private static final HageOculusScenario.View ABOVE = new HageOculusScenario.View("roof", new Vec3(227.0, 239.0, -199.5), SEAL, 42);
   private static final HageOculusScenario.View WALL = new HageOculusScenario.View("wall", new Vec3(250.97, 171.5, -188.09), new Vec3(226.5, 174.3, -199.5), 38);
   private static final HageOculusScenario.Layer OFF = new HageOculusScenario.Layer("off", false, false, false, 2.0);
   private static final HageOculusScenario.Layer FULL = new HageOculusScenario.Layer("on", true, true, true, 2.0);
   private static final HageOculusScenario.Layer REPEAT = new HageOculusScenario.Layer("repeat", true, true, true, 2.0);
   private static final List<HageOculusScenario.Layer> LAYERS = List.of(
      OFF,
      new HageOculusScenario.Layer("halo", true, false, false, 2.0),
      new HageOculusScenario.Layer("rays", true, true, false, 2.0),
      FULL,
      new HageOculusScenario.Layer("later", true, true, true, 3.5),
      REPEAT
   );
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;
   private CameraType camera;
   private int distance;
   private int fov;
   private double fovEffect;
   private boolean hudHidden;
   private long captureStart;
   private boolean beforeSaved;
   private boolean afterSaved;

   @Override
   public String description() {
      return "Gold tower relief, halo, visible shafts, moving motes and roof occlusion at the World Lab viewpoints";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("setup", GAME, 1.0F, (mc, s) -> {
         HageQa.onServer(mc, player -> {
            this.origin = player.level().dimension();
            this.position = player.position();
            this.mode = player.gameMode();
            this.yaw = player.getYRot();
            this.pitch = player.getXRot();
            return null;
         });
         this.camera = mc.options.getCameraType();
         this.distance = (Integer)mc.options.renderDistance().get();
         this.fov = (Integer)mc.options.fov().get();
         this.fovEffect = (Double)mc.options.fovEffectScale().get();
         this.hudHidden = mc.gui.hud.isHidden();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fovEffectScale().set(0.0);
         mc.options.renderDistance().set(10);
         mc.options.broadcastOptions();
         if (!this.hudHidden) {
            mc.gui.hud.toggle();
         }
      });
      script.command("daylight", GAME, 1.0F, "time set noon");
      script.command("weather", GAME, 1.0F, "weather clear");
      script.command("freeze", GAME, 1.0F, "tick freeze");

      for (HageOculusScenario.View view : INSIDE) {
         this.visit(script, view, LAYERS);
      }

      this.visit(script, ABOVE, List.of(FULL));
      this.visit(script, WALL, List.of(FULL));
      script.command("unfreeze", GAME, 1.0F, "tick unfreeze");
      script.action(
         "restore",
         GAME,
         1.0F,
         (mc, s) -> {
            CloverOculus.setQaEffects(true, true, true, -1.0);
            HageQa.onServer(
               mc,
               player -> {
                  player.setGameMode(this.mode);
                  return player.teleportTo(
                     player.level().getServer().getLevel(this.origin), this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
            mc.options.setCameraType(this.camera);
            mc.options.fov().set(this.fov);
            mc.options.fovEffectScale().set(this.fovEffect);
            mc.options.renderDistance().set(this.distance);
            mc.options.broadcastOptions();
            if (mc.gui.hud.isHidden() != this.hudHidden) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.done(GAME, 1.0F);
   }

   private void visit(ClientAudit.Script script, HageOculusScenario.View view, List<HageOculusScenario.Layer> layers) {
      String prefix = "oculus_" + view.name + "_";
      script.action(prefix + "go", GAME, 1.0F, (mc, s) -> {
         mc.options.fov().set(view.fov);
         Vec3 delta = view.look.subtract(view.eye);
         float yawHere = (float)Math.toDegrees(Math.atan2(-delta.x, delta.z));
         float pitchHere = (float)(-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
         HageQa.teleport(mc, view.eye.x, view.eye.y - 1.62, view.eye.z, yawHere, pitchHere, GameType.SPECTATOR);
         this.captureStart = System.currentTimeMillis();
      });
      script.waitFor(prefix + "settled", GAME, 0.5F, 100.0F, HageQa.settled(view.eye.x, view.eye.z, 6));
      if (view == INSIDE.getFirst()) {
         script.action("clover_tiles", GAME, 0.0F, HageKikkaScenario::checkClover);
      }

      float at = 0.25F;

      for (HageOculusScenario.Layer layer : layers) {
         script.action(prefix + "set_" + layer.name, GAME, at, (mc, s) -> CloverOculus.setQaEffects(layer.halo, layer.rays, layer.dust, layer.seconds));
         script.capture(prefix + layer.name, GAME, at + 1.0F);
         at++;
      }

      Path frames = script.output().resolve("screenshots");
      script.waitFor(
         prefix + "written",
         GAME,
         at,
         15.0F,
         mc -> layers.stream().allMatch(layer -> frames.resolve(prefix + layer.name + ".png").toFile().lastModified() >= this.captureStart)
      );
      boolean exterior = view == ABOVE || view == WALL;
      if (!exterior) {
         script.action(prefix + "pixels", GAME, 0.25F, (mc, s) -> compare(s, frames, prefix, view));
      }

      if (exterior || view == INSIDE.getFirst()) {
         this.probePass(script, frames, prefix, exterior ? 0.0 : 0.1);
      }
   }

   void probePass(ClientAudit.Script script, Path frames, String prefix, double minimumVisibleFraction) {
      String before = prefix + "before_pass";
      String after = prefix + "after_pass";
      this.capturePair(script, frames, prefix);
      script.action(
         prefix + "probe_pixels",
         GAME,
         0.0F,
         (mc, s) -> {
            BufferedImage image = ImageIO.read(frames.resolve(before + ".png").toFile());
            int w = image.getWidth();
            int h = image.getHeight();
            int[] a = image.getRGB(0, 0, w, h, null, 0, w);
            int[] b = read(frames, after);
            int samples = 0;
            int changed = 0;

            for (int y = h / 4; y < 3 * h / 4; y++) {
               for (int x = w / 3; x < 2 * w / 3; x++) {
                  int i = y * w + x;
                  samples++;
                  if ((a[i] & 16777215) != (b[i] & 16777215)) {
                     changed++;
                  }
               }
            }

            boolean exterior = minimumVisibleFraction == 0.0;
            HageQa.result(
               s,
               prefix + (exterior ? "occlusion" : "probe_positive_control"),
               exterior ? changed == 0 : changed > samples * minimumVisibleFraction,
               changed + " of " + samples + " central pixels changed across the clover draw in one frame"
            );
         }
      );
   }

   void capturePair(ClientAudit.Script script, Path frames, String prefix) {
      String before = prefix + "before_pass";
      String after = prefix + "after_pass";
      script.action(
         prefix + "arm_probe",
         GAME,
         0.4F,
         (mc, s) -> {
            this.captureStart = System.currentTimeMillis();
            this.beforeSaved = false;
            this.afterSaved = false;
            CloverOculus.setQaOcclusionProbe(
               () -> Screenshot.grab(
                  s.output().toFile(), before + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> mc.execute(() -> this.beforeSaved = true)
               ),
               () -> Screenshot.grab(
                  s.output().toFile(), after + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> mc.execute(() -> this.afterSaved = true)
               )
            );
         }
      );
      script.waitFor(
         prefix + "probe_written",
         GAME,
         0.5F,
         15.0F,
         mc -> this.beforeSaved
            && this.afterSaved
            && frames.resolve(before + ".png").toFile().lastModified() >= this.captureStart
            && frames.resolve(after + ".png").toFile().lastModified() >= this.captureStart
      );
   }

   private static int[] read(Path frames, String name) throws IOException {
      BufferedImage image = ImageIO.read(frames.resolve(name + ".png").toFile());
      if (image == null) {
         throw new IOException("Unreadable framebuffer " + name);
      } else {
         return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
      }
   }

   private static int diff(int a, int b) {
      int red = Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF));
      int green = Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF));
      int blue = Math.abs((a & 0xFF) - (b & 0xFF));
      return Math.max(red, Math.max(green, blue));
   }

   private static boolean gold(int rgb) {
      int r = rgb >> 16 & 0xFF;
      int g = rgb >> 8 & 0xFF;
      int b = rgb & 0xFF;
      return r >= 225 && g > 145 && r > g + 12 && g > b + 30;
   }

   private static void checkRelief(ClientAudit.Script script, String name, HageOculusScenario.View view, BufferedImage frame) throws IOException {
      String path = "/assets/blockclover/textures/effect/oculus_aperture.png";

      try (InputStream input = HageOculusScenario.class.getResourceAsStream(path)) {
         if (input == null) {
            throw new IOException("Missing aperture " + path);
         }

         BufferedImage aperture = ImageIO.read(input);
         Vec3 forward = view.look.subtract(view.eye).normalize();
         Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
         Vec3 up = right.cross(forward);
         double focus = 0.5 * frame.getHeight() / Math.tan(Math.toRadians(view.fov) / 2.0);
         int sample = 0;
         int bright = 0;

         for (int v = 2; v < aperture.getHeight() - 2; v += 4) {
            for (int u = 2; u < aperture.getWidth() - 2; u += 4) {
               boolean interior = true;

               for (int j = -2; j <= 2 && interior; j++) {
                  for (int i = -2; i <= 2; i++) {
                     if ((aperture.getRGB(u + i, v + j) >> 16 & 0xFF) < 200) {
                        interior = false;
                        break;
                     }
                  }
               }

               if (interior) {
                  Vec3 point = SEAL.add(-(v + 0.5 - 128.0) / 16.0, 0.9375, (u + 0.5 - 128.0) / 16.0).subtract(view.eye);
                  double scale = focus / point.dot(forward);
                  int x = (int)Math.floor(frame.getWidth() * 0.5 + point.dot(right) * scale);
                  int y = (int)Math.floor(frame.getHeight() * 0.5 - point.dot(up) * scale);
                  sample++;
                  if (x >= 0 && y >= 0 && x < frame.getWidth() && y < frame.getHeight() && gold(frame.getRGB(x, y))) {
                     bright++;
                  }
               }
            }
         }

         HageQa.result(script, name, sample > 100 && bright >= 0.98 * sample, bright + " of " + sample + " interior aperture samples rendered bright gold");
      }
   }

   private static void compare(ClientAudit.Script s, Path frames, String prefix, HageOculusScenario.View view) throws IOException {
      BufferedImage first = ImageIO.read(frames.resolve(prefix + "off.png").toFile());
      int w = first.getWidth();
      int h = first.getHeight();
      int[] off = first.getRGB(0, 0, w, h, null, 0, w);
      int[] full = read(frames, prefix + "on");
      int[] repeat = read(frames, prefix + "repeat");
      int[] halo = read(frames, prefix + "halo");
      int[] rays = read(frames, prefix + "rays");
      int[] later = read(frames, prefix + "later");
      checkRelief(s, prefix + "gold_face", view, first);
      int stable = 0;
      int rim = 0;
      int shafts = 0;
      int motes = 0;
      int motion = 0;

      for (int i = 0; i < full.length; i++) {
         int noise = diff(full[i], repeat[i]);
         if (noise <= 3) {
            stable++;
            int threshold = noise + 6;
            if (diff(halo[i], off[i]) > threshold) {
               rim++;
            }

            if (diff(rays[i], halo[i]) > threshold) {
               shafts++;
            }

            if (diff(full[i], rays[i]) > threshold) {
               motes++;
               if (diff(later[i], full[i]) > threshold) {
                  motion++;
               }
            }
         }
      }

      HageQa.result(s, prefix + "stationary_control", stable > full.length / 2, stable + " of " + full.length + " pixels stable in two t=2 s captures");
      HageQa.result(s, prefix + "halo", rim > full.length / 3500, rim + " halo pixels");
      HageQa.result(s, prefix + "shafts", shafts > full.length / 200, shafts + " visible shaft pixels");
      HageQa.result(s, prefix + "motes", motes > 50 && motes < stable / 12, motes + " luminous dust pixels");
      HageQa.result(s, prefix + "motion", motion > motes / 8, motion + " dust pixels moved between t=2 and 3.5 s");
   }

   private record Layer(String name, boolean halo, boolean rays, boolean dust, double seconds) {
   }

   private record View(String name, Vec3 eye, Vec3 look, int fov) {
   }
}
