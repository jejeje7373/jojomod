package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class CharacterOutlineViewsScenario implements ClientQaScenario {
   private static final String CAMERA_TAG = "clover_qa_cam";
   private static final String FIGURE_TAG = "clover_qa_figure";
   private static final String AS_PLAYER = "execute as @p at @s run ";
   private static final Object[][] VIEWS = new Object[][]{
      {"front_near", new Vec3(0.75, 1.3, 3.5), 180.0F},
      {"side_near", new Vec3(-3.5, 1.3, -0.75), -90.0F},
      {"front_8_blocks", new Vec3(0.75, 1.5, 8.0), 180.0F},
      {"side_8_blocks", new Vec3(-8.0, 1.5, -0.75), -90.0F},
      {"viewport_edge", new Vec3(0.0, 1.3, 3.0), 231.0F}
   };
   private CharacterRenderMode savedMode = CharacterRenderMode.DEFAULT;
   private int savedFov = 70;
   private int savedWidth = 1280;
   private int savedHeight = 720;
   private long passesBefore;
   private long depthBefore;

   @Override
   public String description() {
      return "Character outline during third-person motion, offscreen, occluded and submerged figures, live camera setup, and first person";
   }

   @Override
   public long timeoutSeconds() {
      return 260L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      OutlineMotionChecks motion = new OutlineMotionChecks();
      OutlineRaceChecks races = new OutlineRaceChecks();
      motion.register(script);
      CloverAppearance asta = CloverAppearanceRules.defaults()
         .with("skinTone", "light")
         .with("hairStyle", "spiky")
         .with("hairColor", "ash")
         .with("eyeShape", "round")
         .with("eyeColor", "jade")
         .with("outfit", "asta_black_bulls");
      script.action("respawn_if_needed", ClientAudit.AnyScreen.class, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }
      });
      script.command("unfreeze_first", game, 0.3F, "tick unfreeze");
      script.command("stage", game, 0.4F, "execute in minecraft:overworld run tp @a 1203.5 -60 -1187.5 0 0");
      script.command("clear_site", game, 0.6F, "execute as @p at @s run kill @e[type=!minecraft:player,distance=..24]");
      script.command("clear_blocks", game, 0.6F, "execute as @p at @s run fill ~-2 ~ ~-2 ~3 ~2 ~3 minecraft:air");
      script.action("capture_window", game, 0.8F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), targetWidth(), targetHeight());
      });
      script.command("noon", game, 1.0F, "time set noon");
      script.command("clear_weather", game, 1.0F, "weather clear");
      script.command("clear_hand", game, 1.0F, "clear @a");
      script.command("face_south", game, 1.1F, "execute as @p at @s run tp @s ~ ~ ~ 0 0");

      for (String field : new String[]{"skinTone", "hairStyle", "hairColor", "eyeShape", "eyeColor", "outfit"}) {
         script.command("look_" + field, game, 1.2F, "execute as @p at @s run clover appearance set " + field + " " + asta.get(field));
      }

      script.command(
         "mannequin",
         game,
         1.3F,
         "execute as @p at @s run summon minecraft:mannequin ~1.5 ~ ~-1.5 {immovable:1b,hide_description:1b,Invulnerable:1b,Silent:1b,Rotation:[0f,0f],Tags:[\"clover_qa_figure\"]}"
      );

      for (Object[] view : VIEWS) {
         Vec3 at = (Vec3)view[1];
         script.command(
            "camera_" + view[0],
            game,
            1.4F,
            "execute as @p at @s run summon minecraft:armor_stand ~"
               + at.x
               + " ~"
               + at.y
               + " ~"
               + at.z
               + " {Invisible:1b,Marker:1b,NoGravity:1b,Tags:[\"clover_qa_cam\"],Rotation:["
               + view[2]
               + "f,4f]}"
         );
      }

      script.action("setup", game, 2.0F, (mc, s) -> {
         this.savedMode = CharacterRenderMode.get();
         this.savedFov = (Integer)mc.options.fov().get();
         mc.options.fov().set(70);
         CharacterRenderMode.set(CharacterRenderMode.FULL);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         mc.player.setYBodyRot(0.0F);
         s.log("shader pack in use: " + CharacterOutline.shaderPackInUse() + ", framebuffer " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
      });
      script.check("capture_resolution", game, 3.9F, mc -> mc.getWindow().getWidth() == targetWidth() && mc.getWindow().getHeight() == targetHeight());
      races.append(script, motion);
      script.command("freeze", game, 4.2F, "tick freeze");

      for (Object[] view : VIEWS) {
         Vec3 at = (Vec3)view[1];
         script.action("view_" + view[0], game, 0.0F, (mc, s) -> {
            if ("viewport_edge".equals(view[0])) {
               CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
            } else {
               CloverClientConfig.clearFramingPreview();
            }

            useStand(mc, s, at);
         });
         script.waitFor(
            "camera_ready_" + view[0],
            game,
            0.0F,
            15.0F,
            mc -> mc.getCameraEntity() instanceof ArmorStand && CharacterRenderer.isReady(ClientAppearances.effective(mc.player.getUUID()))
         );
         if ("viewport_edge".equals(view[0])) {
            script.waitFor("character_straddles_viewport", game, 0.0F, 6.0F, mc -> {
               Vec3 middle = mc.player.position().add(0.0, 1.0, 0.0);
               double x = mc.gameRenderer.projectPointToScreen(middle).x;
               if (Math.abs(Math.abs(x) - 1.0) < 0.045) {
                  return true;
               } else {
                  if (mc.getCameraEntity() instanceof ArmorStand stand) {
                     Vec3 toPlayer = middle.subtract(stand.position());
                     double yaw = Math.toDegrees(Math.atan2(-toPlayer.x, toPlayer.z));
                     double halfFov = Math.toRadians(mc.gameRenderer.mainCamera().getFov()) * 0.5;
                     float edgeYaw = (float)(yaw + Math.toDegrees(Math.atan(Math.tan(halfFov) * targetWidth() / targetHeight())));
                     stand.setYRot(edgeYaw);
                     stand.yRotO = edgeYaw;
                  }

                  return false;
               }
            });
         }

         script.capture("off_" + view[0], game, 1.5F);
         script.action("outline_on_" + view[0], game, 1.7F, (mc, s) -> {
            this.passesBefore = CharacterRenderer.stats().outlinePasses();
            this.depthBefore = CharacterRenderer.stats().batchedDepthDraws();
            CharacterRenderMode.set(CharacterRenderMode.FULL_OUTLINE);
         });
         script.capture("on_" + view[0], game, 3.2F);
         script.check(
            "outline_drawn_" + view[0],
            game,
            3.4F,
            mc -> CharacterRenderer.stats().outlinePasses() > this.passesBefore
               && CharacterRenderer.stats().batchedDepthDraws() > this.depthBefore
               && !CharacterRenderer.stats().outlineOff()
         );
      }

      script.command("wall", game, 0.0F, "execute as @p at @s run fill ~-1 ~ ~2 ~ ~ ~2 minecraft:stone");
      script.command("pillar", game, 0.0F, "execute as @p at @s run fill ~2 ~ ~ ~2 ~2 ~ minecraft:stone");
      script.action("view_behind_blocks", game, 0.0F, (mc, s) -> {
         CloverClientConfig.clearFramingPreview();
         useStand(mc, s, (Vec3)VIEWS[0][1]);
      });
      script.waitFor(
         "client_wall_and_pillar",
         game,
         0.0F,
         12.0F,
         mc -> {
            BlockPos pos = mc.player.blockPosition();
            return mc.level.getBlockState(pos.offset(0, 0, 2)).is(Blocks.STONE)
               && mc.level.getBlockState(pos.offset(2, 2, 0)).is(Blocks.STONE)
               && mc.levelRenderer.hasRenderedAllSections();
         }
      );
      script.waitFor("stone_drawn_over_both_figures", game, 0.6F, 16.0F, new CharacterOutlineViewsScenario.StoneProbe(script));
      script.capture("off_behind_blocks", game, 0.2F);
      script.action("outline_on_behind_blocks", game, 0.4F, (mc, s) -> CharacterRenderMode.set(CharacterRenderMode.FULL_OUTLINE));
      script.capture("on_behind_blocks", game, 1.6F);
      motion.inkPair(script, "wall");
      script.command("remove_wall", game, 0.0F, "execute as @p at @s run fill ~-2 ~ ~-2 ~3 ~2 ~3 minecraft:air");
      float t = 0.3F;
      script.action("mode_lod", game, t, (mc, s) -> {
         useStand(mc, s, (Vec3)VIEWS[3][1]);
         CharacterRenderMode.set(CharacterRenderMode.LOD);
      });
      script.capture("lod_side_8_blocks", game, t + 1.5F);
      script.action("third_person", game, t + 1.6F, (mc, s) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      script.capture("lod_third_person", game, t + 3.1F);
      script.command("face_mannequin", game, t + 3.2F, "execute as @p at @s run tp @s ~ ~ ~ -135 0");
      script.capture("lod_third_person_mannequin", game, t + 4.8F);
      t += 3.3F;
      script.command("face_mannequin_down", game, t + 1.6F, "execute as @p at @s run tp @s ~ ~ ~ -135 12");
      script.action("first_person", game, t + 1.7F, (mc, s) -> {
         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         CharacterRenderMode.set(CharacterRenderMode.FULL);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.capture("off_first_person", game, t + 3.2F);
      script.action("outline_on_first_person", game, t + 3.3F, (mc, s) -> CharacterRenderMode.set(CharacterRenderMode.FULL_OUTLINE));
      script.capture("on_first_person", game, t + 4.8F);
      t += 3.4F;
      script.check("nothing_failed_open", game, t + 1.6F, mc -> CharacterRenderer.stats().failures() == 0);
      script.action("log_end", game, t + 1.7F, (mc, s) -> s.log("end: " + CharacterRenderer.stats()));
      script.command("unfreeze", game, t + 1.8F, "tick unfreeze");
      motion.append(script);
      races.restore(script);
      script.action("restore", game, 0.0F, (mc, s) -> {
         CloverClientConfig.clearFramingPreview();
         mc.options.fov().set(this.savedFov);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         CharacterRenderMode.set(this.savedMode);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.command("remove_figures", game, 0.0F, "kill @e[tag=clover_qa_figure]");
      script.command("remove_cameras", game, 0.0F, "kill @e[tag=clover_qa_cam]");
      script.command("reset_look", game, 0.0F, "clover appearance reset @a");
      OutlineSetupChecks.append(script);
      script.action("restore_window", game, 0.0F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight));
      script.done(game, 0.3F);
   }

   private static boolean userSize() {
      return "user".equalsIgnoreCase(System.getenv("CLOVER_OUTLINE_QA_SIZE"));
   }

   private static int targetWidth() {
      return userSize() ? 3840 : 1920;
   }

   private static int targetHeight() {
      return userSize() ? 2126 : 1080;
   }

   private static void useStand(Minecraft mc, ClientAudit.Script s, Vec3 at) {
      Vec3 want = mc.player.position().add(at);
      ArmorStand stand = mc.level
         .getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(12.0), ArmorStand::isMarker)
         .stream()
         .min(Comparator.comparingDouble(e -> e.position().distanceToSqr(want)))
         .orElse(null);
      if (stand == null) {
         s.fail("camera stand not found");
      } else {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.setCameraEntity(stand);
         CharacterRenderMode.set(CharacterRenderMode.FULL);
      }
   }

   private static final class StoneProbe implements Predicate<Minecraft> {
      private final ClientAudit.Script audit;
      private int[][] baseline;
      private int consecutive;
      private boolean pending;
      private long nextProbe;

      StoneProbe(ClientAudit.Script audit) {
         this.audit = audit;
      }

      public boolean test(Minecraft mc) {
         if (this.consecutive >= 2) {
            return true;
         } else if (this.pending || System.nanoTime() < this.nextProbe) {
            return false;
         } else {
            if (this.baseline == null) {
               Path clear = this.audit.output().resolve("screenshots/off_front_near.png");

               try {
                  BufferedImage image = ImageIO.read(clear.toFile());
                  this.baseline = sample(image.getWidth(), image.getHeight(), image::getRGB);
               } catch (IOException var4) {
                  throw new IllegalStateException("Could not read unobstructed front view", var4);
               }
            }

            this.pending = true;
            this.nextProbe = System.nanoTime() + 350000000L;
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
               try {
                  NativeImage twrVar0$ = image;

                  try {
                     int[][] current = sample(image.getWidth(), image.getHeight(), image::getPixel);
                     int wall = difference(current[0], this.baseline[0]);
                     int pillar = difference(current[1], this.baseline[1]);
                     this.consecutive = wall > 16 && pillar > 16 ? this.consecutive + 1 : 0;
                     if (this.consecutive == 2) {
                        this.audit.log("Rendered stone faces changed from open view: wall " + wall + ", pillar " + pillar);
                     }
                  } catch (Throwable var11) {
                     if (image != null) {
                        try {
                           twrVar0$.close();
                        } catch (Throwable var10) {
                           var11.addSuppressed(var10);
                        }
                     }

                     throw var11;
                  }

                  if (image != null) {
                     image.close();
                  }
               } finally {
                  this.pending = false;
               }
            });
            return false;
         }
      }

      private static int[][] sample(int width, int height, IntBinaryOperator pixel) {
         double[][] boxes = new double[][]{{0.35, 0.56, 0.46, 0.64}, {0.551, 0.35, 0.59, 0.57}};
         int[][] result = new int[2][3];

         for (int i = 0; i < boxes.length; i++) {
            double[] box = boxes[i];

            for (int y = 0; y < 8; y++) {
               for (int x = 0; x < 8; x++) {
                  int argb = pixel.applyAsInt(
                     (int)(width * (box[0] + (box[2] - box[0]) * (x + 0.5) / 8.0)), (int)(height * (box[1] + (box[3] - box[1]) * (y + 0.5) / 8.0))
                  );
                  result[i][0] = result[i][0] + (argb >> 16 & 0xFF);
                  result[i][1] = result[i][1] + (argb >> 8 & 0xFF);
                  result[i][2] = result[i][2] + (argb & 0xFF);
               }
            }

            for (int c = 0; c < 3; c++) {
               result[i][c] = result[i][c] / 64;
            }
         }

         return result;
      }

      private static int difference(int[] current, int[] previous) {
         return Math.max(Math.abs(current[0] - previous[0]), Math.max(Math.abs(current[1] - previous[1]), Math.abs(current[2] - previous[2])));
      }
   }
}
