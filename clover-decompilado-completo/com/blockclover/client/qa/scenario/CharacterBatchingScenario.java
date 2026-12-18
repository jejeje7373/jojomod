package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.bench.BenchRig;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderPath;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.Mannequin;
import org.lwjgl.glfw.GLFW;

public final class CharacterBatchingScenario implements ClientQaScenario {
   private static final int FIGURES = 8;
   private static final int MAX_FLIPS = 20;
   private static final String AS_PLAYER = "execute as @p at @s run ";
   private CharacterRenderMode savedMode = CharacterRenderMode.DEFAULT;
   private CharacterRenderPath savedPath = CharacterRenderPath.DEFAULT;
   private int savedFov = 70;
   private int savedWidth = 1280;
   private int savedHeight = 720;
   private final Map<String, Long> differing = new LinkedHashMap<>();
   private final Map<String, Long> foreign = new LinkedHashMap<>();
   private long batchedBefore;

   @Override
   public String description() {
      return "Character draw batching: old and new paths captured on frozen figures and compared pixel by pixel";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("window_1080p", game, 0.8F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
      });
      script.command("noon", game, 1.0F, "time set noon");
      script.command("clear_weather", game, 1.0F, "weather clear");
      script.command("clear_hand", game, 1.0F, "clear @a");
      script.command("face_south", game, 1.1F, "execute as @p at @s run tp @s ~ ~ ~ 0 0");
      script.action("setup", game, 1.2F, (mc, s) -> {
         this.savedMode = CharacterRenderMode.get();
         this.savedPath = CharacterRenderPath.get();
         this.savedFov = (Integer)mc.options.fov().get();
         mc.options.fov().set(70);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         CharacterRenderMode.set(CharacterRenderMode.FULL_OUTLINE);
         CharacterRenderPath.set(CharacterRenderPath.OLD);
         hideHud(mc, true);
      });
      script.action("figures_3", game, 1.5F, (mc, s) -> spawn(mc, s, 3));
      float t = prewarm(script, game, 2.5F, "3");
      script.check("figures_ready_3", game, t, mc -> figuresReady(mc, 0));
      script.command("freeze", game, t + 0.1F, "tick freeze");
      t = this.pair(script, game, ++t, "full_3", CharacterRenderMode.FULL, false, 0);
      t = this.pair(script, game, t, "full_outline_3", CharacterRenderMode.FULL_OUTLINE, false, 0);
      t = this.pair(script, game, t, "lod_3", CharacterRenderMode.LOD, false, 0);
      t = this.pair(script, game, t, "arm_full_outline_3", CharacterRenderMode.FULL_OUTLINE, true, 0);
      script.action("figures_10", game, t, (mc, s) -> spawn(mc, s, 10));
      t = prewarm(script, game, t + 1.0F, "10");
      script.check("figures_ready_10", game, t, mc -> figuresReady(mc, 1));
      t += 0.5F;
      t = this.pair(script, game, t, "lod_10", CharacterRenderMode.LOD, false, 1);
      t = this.pair(script, game, t, "full_outline_10", CharacterRenderMode.FULL_OUTLINE, false, 0);
      script.action("figures_30", game, t, (mc, s) -> spawn(mc, s, 30));
      t = prewarm(script, game, t + 1.0F, "30");
      script.check("figures_ready_30", game, t, mc -> figuresReady(mc, 2));
      t += 0.5F;
      t = this.pair(script, game, t, "lod_30", CharacterRenderMode.LOD, false, 2);
      script.check("nothing_failed_open", game, t, mc -> CharacterRenderer.stats().failures() == 0);
      script.action(
         "log_end",
         game,
         t + 0.1F,
         (mc, s) -> s.log("end: " + CharacterRenderer.stats() + "; differing pixels " + this.differing + ", foreign " + this.foreign)
      );
      script.command("unfreeze", game, t + 0.2F, "tick unfreeze");
      script.action("restore", game, t + 0.3F, (mc, s) -> {
         mc.options.fov().set(this.savedFov);
         CharacterRenderMode.set(this.savedMode);
         CharacterRenderPath.set(this.savedPath);
         hideHud(mc, false);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
         IntegratedServer server = mc.getSingleplayerServer();
         if (server != null) {
            server.execute(() -> BenchRig.clearAll(server));
         }
      });
      script.done(game, t + 1.2F);
   }

   private static float prewarm(ClientAudit.Script script, Class<?> game, float at, String name) {
      float t = at;

      for (CharacterRenderMode mode : List.of(CharacterRenderMode.FULL_OUTLINE, CharacterRenderMode.LOD)) {
         for (CharacterRenderPath path : List.of(CharacterRenderPath.NEW, CharacterRenderPath.OLD)) {
            script.action("prewarm_" + name + "_" + mode.id() + "_" + path.id(), game, t, (mc, s) -> {
               CharacterRenderMode.set(mode);
               CharacterRenderPath.set(path);
            });
            t += 0.8F;
         }
      }

      return t;
   }

   private float pair(ClientAudit.Script script, Class<?> game, float at, String name, CharacterRenderMode mode, boolean arm, int tier) {
      script.action("set_" + name + "_old", game, at, (mc, s) -> {
         CharacterRenderMode.set(mode);
         CharacterRenderPath.set(CharacterRenderPath.OLD);
         hideHud(mc, !arm);
      });
      script.capture(name + "_old", game, at + 0.8F);
      script.action("set_" + name + "_new", game, at + 1.0F, (mc, s) -> {
         CharacterRenderPath.set(CharacterRenderPath.NEW);
         this.batchedBefore = CharacterRenderer.stats().batchedDepthDraws();
      });
      script.capture(name + "_new", game, at + 1.8F);
      script.check("packed_" + name, game, at + 1.9F, mc -> figuresPacked(mc, tier));
      if (mode.outline) {
         script.check("batched_depth_" + name, game, at + 1.9F, mc -> CharacterRenderer.stats().batchedDepthDraws() > this.batchedBefore);
      }

      script.action("set_" + name + "_old_again", game, at + 2.0F, (mc, s) -> CharacterRenderPath.set(CharacterRenderPath.OLD));
      script.capture(name + "_old_again", game, at + 2.8F);
      int tolerance = arm ? 1 : 0;
      script.action(
         "compare_" + name,
         game,
         at + 4.0F,
         (mc, s) -> {
            long[] control = compare(s, name + "_old", name + "_old_again", null, tolerance);
            long[] result = compare(s, name + "_old", name + "_new", name + "_diff_mask", tolerance);
            this.differing.put(name, result[0]);
            this.foreign.put(name, result[1]);
            s.log(
               String.format(
                  Locale.ROOT,
                  "%s: old vs old again %d px, old vs new %d px (%d texel-boundary flips, %d foreign)",
                  name,
                  control[0],
                  result[0],
                  result[0] - result[1],
                  result[1]
               )
            );
            if (arm) {
               hideHud(mc, true);
            }
         }
      );
      script.check(
         "same_pixels_" + name,
         game,
         at + 4.1F,
         mc -> this.foreign.getOrDefault(name, -1L) == 0L && this.differing.getOrDefault(name, -1L) >= 0L && this.differing.get(name) <= 20L
      );
      return at + 4.3F;
   }

   private static long[] compare(ClientAudit.Script s, String first, String second, String maskName, int tolerance) {
      Path dir = s.output().resolve("screenshots");

      try {
         NativeImage a = read(dir.resolve(first + ".png"));

         long[] var35;
         label189: {
            long[] var33;
            try {
               NativeImage b = read(dir.resolve(second + ".png"));

               label191: {
                  try {
                     if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
                        s.fail(
                           "capture sizes differ: "
                              + first
                              + " "
                              + a.getWidth()
                              + "x"
                              + a.getHeight()
                              + ", "
                              + second
                              + " "
                              + b.getWidth()
                              + "x"
                              + b.getHeight()
                        );
                        var33 = new long[]{-1L, -1L};
                        break label191;
                     }

                     long count = 0L;
                     long exact = 0L;
                     long foreignCount = 0L;
                     int maxDelta = 0;
                     int minX = Integer.MAX_VALUE;
                     int minY = Integer.MAX_VALUE;
                     int maxX = -1;
                     int maxY = -1;
                     List<String> firstFew = new ArrayList<>();

                     for (int y = 0; y < a.getHeight(); y++) {
                        for (int x = 0; x < a.getWidth(); x++) {
                           int pa = a.getPixel(x, y);
                           int pb = b.getPixel(x, y);
                           if (pa != pb) {
                              exact++;
                              int delta = 0;

                              for (int shift = 0; shift < 32; shift += 8) {
                                 delta = Math.max(delta, Math.abs((pa >>> shift & 0xFF) - (pb >>> shift & 0xFF)));
                              }

                              maxDelta = Math.max(maxDelta, delta);
                              if (delta > tolerance) {
                                 count++;
                                 if (!neighbourHas(b, x, y, pa, tolerance) || !neighbourHas(a, x, y, pb, tolerance)) {
                                    foreignCount++;
                                 }

                                 minX = Math.min(minX, x);
                                 minY = Math.min(minY, y);
                                 maxX = Math.max(maxX, x);
                                 maxY = Math.max(maxY, y);
                                 if (firstFew.size() < 8) {
                                    firstFew.add(x + "," + y + " " + Integer.toHexString(pa) + "->" + Integer.toHexString(pb));
                                 }
                              }
                           }
                        }
                     }

                     s.log(
                        String.format(
                           Locale.ROOT,
                           "compare %s vs %s: %d of %d pixels differ by more than %d (%d differ at all; %d foreign), max channel change %d, box %s%s",
                           first,
                           second,
                           count,
                           (long)a.getWidth() * a.getHeight(),
                           tolerance,
                           exact,
                           foreignCount,
                           maxDelta,
                           count == 0L ? "-" : minX + "," + minY + " to " + maxX + "," + maxY,
                           firstFew.isEmpty() ? "" : ", first " + firstFew
                        )
                     );
                     if (count > 0L && maskName != null) {
                        NativeImage mask = new NativeImage(a.getWidth(), a.getHeight(), true);

                        try {
                           for (int y = 0; y < a.getHeight(); y++) {
                              for (int xx = 0; xx < a.getWidth(); xx++) {
                                 mask.setPixel(xx, y, maxChannelDelta(a.getPixel(xx, y), b.getPixel(xx, y)) > tolerance ? -1 : -16777216);
                              }
                           }

                           mask.writeToFile(dir.resolve(maskName + ".png"));
                        } catch (Throwable var29) {
                           try {
                              mask.close();
                           } catch (Throwable var28) {
                              var29.addSuppressed(var28);
                           }

                           throw var29;
                        }

                        mask.close();
                     }

                     if (maskName == null && count != 0L) {
                        s.fail("the control frames differ (" + first + " vs " + second + ", " + count + " px): the comparison is not only the path");
                     }

                     var35 = new long[]{count, foreignCount};
                  } catch (Throwable var30) {
                     if (b != null) {
                        try {
                           b.close();
                        } catch (Throwable var27) {
                           var30.addSuppressed(var27);
                        }
                     }

                     throw var30;
                  }

                  if (b != null) {
                     b.close();
                  }
                  break label189;
               }

               if (b != null) {
                  b.close();
               }
            } catch (Throwable var31) {
               if (a != null) {
                  try {
                     a.close();
                  } catch (Throwable var26) {
                     var31.addSuppressed(var26);
                  }
               }

               throw var31;
            }

            if (a != null) {
               a.close();
            }

            return var33;
         }

         if (a != null) {
            a.close();
         }

         return var35;
      } catch (Exception var32) {
         s.fail("could not compare " + first + " and " + second + ": " + var32);
         return new long[]{-1L, -1L};
      }
   }

   private static boolean neighbourHas(NativeImage image, int x, int y, int argb, int tolerance) {
      for (int dy = -1; dy <= 1; dy++) {
         for (int dx = -1; dx <= 1; dx++) {
            int nx = x + dx;
            int ny = y + dy;
            if ((dx != 0 || dy != 0)
               && nx >= 0
               && ny >= 0
               && nx < image.getWidth()
               && ny < image.getHeight()
               && maxChannelDelta(image.getPixel(nx, ny), argb) <= tolerance) {
               return true;
            }
         }
      }

      return false;
   }

   private static int maxChannelDelta(int pa, int pb) {
      int delta = 0;

      for (int shift = 0; shift < 32; shift += 8) {
         delta = Math.max(delta, Math.abs((pa >>> shift & 0xFF) - (pb >>> shift & 0xFF)));
      }

      return delta;
   }

   private static NativeImage read(Path file) throws Exception {
      NativeImage var2;
      try (InputStream in = Files.newInputStream(file)) {
         var2 = NativeImage.read(in);
      }

      return var2;
   }

   private static void spawn(Minecraft mc, ClientAudit.Script s, int distance) {
      IntegratedServer server = mc.getSingleplayerServer();
      UUID id = mc.player.getUUID();
      server.execute(() -> {
         ServerPlayer player = server.getPlayerList().getPlayer(id);
         if (player == null) {
            s.fail("no server player");
         } else {
            BenchRig.Placed placed = BenchRig.spawn(player, 8, distance, true);
            s.log("figures at " + distance + ": " + placed.spawned() + " spawned, " + placed.looks() + " looks");
         }
      });
   }

   private static List<Mannequin> figures(Minecraft mc) {
      return mc.level.getEntitiesOfClass(Mannequin.class, mc.player.getBoundingBox().inflate(32.0));
   }

   private static boolean figuresReady(Minecraft mc, int lodTier) {
      List<Mannequin> figures = figures(mc);
      if (figures.size() != 8) {
         return false;
      } else {
         CharacterRenderPath path = CharacterRenderPath.get();

         try {
            for (CharacterRenderPath each : List.of(CharacterRenderPath.OLD, CharacterRenderPath.NEW)) {
               CharacterRenderPath.set(each);

               for (Mannequin figure : figures) {
                  CloverAppearance look = ClientAppearances.effective(figure.getUUID());
                  if (!CharacterRenderer.isReady(look, 0) || !CharacterRenderer.isReady(look, lodTier)) {
                     return false;
                  }
               }
            }

            return true;
         } finally {
            CharacterRenderPath.set(path);
         }
      }
   }

   private static boolean figuresPacked(Minecraft mc, int tier) {
      for (Mannequin figure : figures(mc)) {
         if (CharacterRenderer.drawnTier(figure.getId()) != tier
            || !Boolean.TRUE.equals(CharacterRenderer.isPacked(ClientAppearances.effective(figure.getUUID()), tier))) {
            return false;
         }
      }

      return !figures(mc).isEmpty();
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }
}
