package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.worldgen.HageChunkGenerator;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class HageViewsScenario implements ClientQaScenario {
   private static final List<HageViewsScenario.View> VIEWS = List.of(
      new HageViewsScenario.View("walk_spawn", 61.5, 74.62, 37.5, -90.0F, -24.15F, 70, 16),
      new HageViewsScenario.View("church_0-15", 40.5, 76.82, 64.5, -127.23F, -3.86F, 60, 16),
      new HageViewsScenario.View("fields_1-53", 42.0, 76.62, 205.0, -166.29F, 0.68F, 62, 16),
      new HageViewsScenario.View("lane_14-35", 174.0, 108.62, -199.5, 90.0F, 0.54F, 66, 16),
      new HageViewsScenario.View("tower_8-25", 137.5, 138.0, -114.5, -135.0F, -8.52F, 55, 24),
      new HageViewsScenario.View("hall_8-36", 213.5, 111.62, -195.5, -99.46F, -8.83F, 74, 16),
      new HageViewsScenario.View("hall_door", 209.5, 111.62, -199.5, -90.0F, -7.69F, 74, 16)
   );
   private static final float EYE = 1.62F;
   private static final float MOB_WAIT_SECONDS = 20.0F;
   private static final int CULL_PIXEL_DIFF = 48;
   private static final int CULL_TILE_PIXELS = 32;
   private static final int CULL_TILES_ALLOWED = 4;
   private int savedFov = 70;
   private CloudStatus savedClouds = CloudStatus.FANCY;
   private int savedRd = 12;
   private double savedFovEffect = 1.0;
   private int savedWidth = 1280;
   private int savedHeight = 720;
   private ResourceKey<Level> savedLevel = Level.OVERWORLD;
   private Vec3 savedPos = Vec3.ZERO;
   private GameType savedMode = GameType.CREATIVE;
   private boolean savedSpawnMobs = true;
   private boolean savedSpawnMonsters = true;
   private Difficulty savedDifficulty = Difficulty.NORMAL;

   @Override
   public String description() {
      return "Hage at the World lab's presets (spawn, church, fields 1:53, lane, tower, hall, hall door) at noon, the spawn at night, chunk-fill timing";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("setup", game, 1.0F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedRd = (Integer)mc.options.renderDistance().get();
         this.savedFovEffect = (Double)mc.options.fovEffectScale().get();
         this.savedClouds = (CloudStatus)mc.options.cloudStatus().get();
         HageQa.onServer(mc, player -> {
            this.savedLevel = player.level().dimension();
            this.savedPos = player.position();
            this.savedMode = player.gameMode();
            return null;
         });
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1600, 900);
         mc.options.fovEffectScale().set(0.0);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.command("clear_weather", game, 1.1F, "weather clear");

      for (HageViewsScenario.View v : VIEWS) {
         script.action("go_" + v.name(), game, 1.5F, (mc, s) -> {
            ClientAudit.Script.runCommand(mc, "time set noon");
            mc.options.fov().set(v.fov());
            mc.options.renderDistance().set(v.rd());
            mc.options.broadcastOptions();
            HageQa.teleport(mc, v.x(), v.y() - 1.62F, v.z(), v.yaw(), v.pitch(), GameType.SPECTATOR);
         });
         script.waitFor("loaded_" + v.name(), game, 2.0F, 90.0F, HageQa.settled(v.x(), v.z(), v.rd() - 2));
         script.action(
            "log_" + v.name(),
            game,
            1.8F,
            (mc, s) -> s.log(
               String.format(
                  Locale.ROOT,
                  "%s: eye %.2f %.2f %.2f yaw %.2f pitch %.2f fov %d rd %d (server view %d) framebuffer %dx%d, chunks missing within %d: %d, compile queue empty %b",
                  v.name(),
                  mc.player.getX(),
                  mc.player.getEyeY(),
                  mc.player.getZ(),
                  mc.player.getYRot(),
                  mc.player.getXRot(),
                  mc.options.fov().get(),
                  mc.options.renderDistance().get(),
                  mc.getSingleplayerServer().getPlayerList().getViewDistance(),
                  mc.getWindow().getWidth(),
                  mc.getWindow().getHeight(),
                  v.rd() - 2,
                  HageQa.missingChunks(mc, (int)Math.floor(v.x()) >> 4, (int)Math.floor(v.z()) >> 4, v.rd() - 2),
                  mc.levelRenderer.hasRenderedAllSections()
               )
            )
         );
         script.action("missing_" + v.name(), game, 1.9F, (mc, s) -> logMissing(mc, s, v));
         script.capture("hage_" + v.name(), game, 2.0F);
         script.action("clouds_off_" + v.name(), game, 2.2F, (mc, s) -> mc.options.cloudStatus().set(CloudStatus.OFF));
         script.capture("cull_on_" + v.name(), game, 2.5F);
         script.action("cull_off_" + v.name(), game, 2.6F, (mc, s) -> mc.smartCull = false);
         script.waitFor("cull_off_settled_" + v.name(), game, 2.7F, 60.0F, HageQa.settled(v.x(), v.z(), v.rd() - 2));
         script.capture("cull_off_" + v.name(), game, 0.1F);
         script.action("culling_" + v.name(), game, 0.2F, (mc, s) -> {
            mc.smartCull = true;
            mc.options.cloudStatus().set(this.savedClouds);
            compareCulling(s, v.name());
         });
      }

      HageViewsScenario.View spawn = VIEWS.getFirst();
      script.action("go_night", game, 1.0F, (mc, s) -> {
         ClientAudit.Script.runCommand(mc, "time set midnight");
         mc.options.fov().set(spawn.fov());
         mc.options.renderDistance().set(spawn.rd());
         mc.options.broadcastOptions();
         HageQa.teleport(mc, spawn.x(), spawn.y() - 1.62F, spawn.z(), spawn.yaw(), spawn.pitch(), GameType.SPECTATOR);
      });
      script.waitFor("loaded_night", game, 2.0F, 60.0F, HageQa.settled(spawn.x(), spawn.z(), spawn.rd() - 2));
      script.capture("hage_walk_spawn_night", game, 3.0F);
      script.action("mobs_setup", game, 3.5F, (mc, s) -> HageQa.onServer(mc, player -> {
         MinecraftServer server = player.level().getServer();
         GameRules rules = HageQa.hage(player).getGameRules();
         this.savedSpawnMobs = (Boolean)rules.get(GameRules.SPAWN_MOBS);
         this.savedSpawnMonsters = (Boolean)rules.get(GameRules.SPAWN_MONSTERS);
         this.savedDifficulty = server.getWorldData().getDifficulty();
         rules.set(GameRules.SPAWN_MOBS, true, server);
         rules.set(GameRules.SPAWN_MONSTERS, true, server);
         server.setDifficulty(Difficulty.NORMAL, true);
         player.setGameMode(GameType.CREATIVE);
         return null;
      }));
      script.action(
         "mobs_check",
         game,
         23.5F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel hage = HageQa.hage(player);
               BlockPos pos = player.blockPosition();
               StringBuilder lists = new StringBuilder();

               for (MobCategory category : MobCategory.values()) {
                  if (!hage.getChunkSource().getGenerator().getMobsAt(hage.getBiome(pos), hage.structureManager(), category, pos).isEmpty()) {
                     lists.append(' ').append(category.getSerializedName());
                  }
               }

               List<? extends Mob> mobs = hage.getEntities(EntityTypeTest.forClass(Mob.class), mob -> true);
               HageQa.result(s, "hage_spawn_lists_empty", lists.isEmpty(), lists.isEmpty() ? "no category has spawners" : "spawners in" + lists);
               String names = mobs.isEmpty() ? "" : ": " + mobs.stream().limit(5L).map(m -> m.getType().toShortString()).toList();
               HageQa.result(
                  s,
                  "hage_no_mobs",
                  mobs.isEmpty(),
                  String.format(Locale.ROOT, "%d mobs in Hage after %.0f s at midnight (spawning on, Normal)%s", mobs.size(), 20.0F, names)
               );
               MinecraftServer server = hage.getServer();
               hage.getGameRules().set(GameRules.SPAWN_MOBS, this.savedSpawnMobs, server);
               hage.getGameRules().set(GameRules.SPAWN_MONSTERS, this.savedSpawnMonsters, server);
               server.setDifficulty(this.savedDifficulty, true);
               return null;
            }
         )
      );
      script.action("timing", game, 24.0F, (mc, s) -> s.log(timing()));
      script.action("restore", game, 24.1F, (mc, s) -> {
         mc.smartCull = true;
         mc.options.cloudStatus().set(this.savedClouds);
         ClientAudit.Script.runCommand(mc, "time set noon");
         HageQa.onServer(mc, player -> {
            ServerLevel back = player.level().getServer().getLevel(this.savedLevel);
            player.setGameMode(this.savedMode);
            return player.teleportTo(back, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
         });
         mc.options.fov().set(this.savedFov);
         mc.options.renderDistance().set(this.savedRd);
         mc.options.broadcastOptions();
         mc.options.fovEffectScale().set(this.savedFovEffect);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
      script.done(game, 25.5F);
   }

   private static void compareCulling(ClientAudit.Script s, String view) throws IOException {
      Path dir = s.output().resolve("screenshots");
      NativeImage on = read(dir.resolve("cull_on_" + view + ".png"));

      try {
         NativeImage off = read(dir.resolve("cull_off_" + view + ".png"));

         try {
            int w = Math.min(on.getWidth(), off.getWidth());
            int h = Math.min(on.getHeight(), off.getHeight());
            int tiles = 0;
            int firstX = -1;
            int firstY = -1;

            for (int ty = 0; ty + 8 <= h; ty += 8) {
               for (int tx = 0; tx + 8 <= w; tx += 8) {
                  int differing = 0;

                  for (int y = ty; y < ty + 8; y++) {
                     for (int x = tx; x < tx + 8; x++) {
                        int a = on.getPixel(x, y);
                        int b = off.getPixel(x, y);

                        for (int shift = 0; shift < 24; shift += 8) {
                           if (Math.abs((a >> shift & 0xFF) - (b >> shift & 0xFF)) > 48) {
                              differing++;
                              break;
                           }
                        }
                     }
                  }

                  if (differing >= 32 && tiles++ == 0) {
                     firstX = tx;
                     firstY = ty;
                  }
               }
            }

            HageQa.result(
               s,
               "culling_" + view,
               tiles <= 4,
               String.format(
                  Locale.ROOT,
                  "%d of %d tiles differ with the occlusion culling off (allowed %d)%s",
                  tiles,
                  w / 8 * (h / 8),
                  4,
                  tiles == 0 ? "" : ", first at pixel " + firstX + "," + firstY
               )
            );
         } catch (Throwable var20) {
            if (off != null) {
               try {
                  off.close();
               } catch (Throwable var19) {
                  var20.addSuppressed(var19);
               }
            }

            throw var20;
         }

         if (off != null) {
            off.close();
         }
      } catch (Throwable var21) {
         if (on != null) {
            try {
               on.close();
            } catch (Throwable var18) {
               var21.addSuppressed(var18);
            }
         }

         throw var21;
      }

      if (on != null) {
         on.close();
      }
   }

   private static NativeImage read(Path png) throws IOException {
      NativeImage var2;
      try (InputStream in = Files.newInputStream(png)) {
         var2 = NativeImage.read(in);
      }

      return var2;
   }

   private static void logMissing(Minecraft mc, ClientAudit.Script s, HageViewsScenario.View v) throws Exception {
      int cx = (int)Math.floor(v.x()) >> 4;
      int cz = (int)Math.floor(v.z()) >> 4;
      int r = v.rd() - 2;
      int missing = 0;
      int onServer = 0;
      double near = Double.MAX_VALUE;

      for (int dx = -r; dx <= r; dx++) {
         for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dz * dz <= r * r && !mc.level.getChunkSource().hasChunk(cx + dx, cz + dz)) {
               missing++;
               near = Math.min(near, Math.sqrt(dx * dx + dz * dz));
               int x = cx + dx;
               int z = cz + dz;
               if (HageQa.onServer(mc, player -> HageQa.hage(player).getChunkSource().getChunkNow(x, z) != null)) {
                  onServer++;
               }
            }
         }
      }

      if (missing > 0) {
         s.log(
            String.format(
               Locale.ROOT,
               "%s: %d chunks missing on the client, nearest %.1f chunks out, %d of them loaded on the server; client chunks %d",
               v.name(),
               missing,
               near,
               onServer,
               mc.level.getChunkSource().getLoadedChunksCount()
            )
         );
      }
   }

   private static String timing() throws ReflectiveOperationException {
      long n = counter("TIMED");
      if (n == 0L) {
         return "hage timing: no chunk filled in this run (all loaded from the save, or hageTiming off)";
      } else {
         long timed = Math.min(n, 256L);
         return String.format(
            Locale.ROOT,
            "hage timing: %d chunks filled, first %d average %.3f ms, max %.3f ms per chunk fill",
            n,
            timed,
            counter("TIMED_NANOS") / 1000000.0 / timed,
            counter("TIMED_MAX") / 1000000.0
         );
      }
   }

   private static long counter(String name) throws ReflectiveOperationException {
      Field field = HageChunkGenerator.class.getDeclaredField(name);
      field.setAccessible(true);
      return ((AtomicLong)field.get(null)).get();
   }

   private record View(String name, double x, double y, double z, float yaw, float pitch, int fov, int rd) {
   }
}
