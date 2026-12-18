package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.HageWorldgen;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class RoyalCapitalScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private CameraType camera;
   private int distance;
   private int fov;
   private boolean hidden;
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "Kikka to Clover Castle, the palace interiors and the released eastern gate save";
   }

   @Override
   public long timeoutSeconds() {
      return 1500L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      RoyalCapitalScenario.Tour tour;
      try (
         GZIPInputStream input = new GZIPInputStream(Objects.requireNonNull(this.getClass().getResourceAsStream("/data/blockclover/qa/royal_capital.json.gz")));
         InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
      ) {
         tour = (RoyalCapitalScenario.Tour)new Gson().fromJson(reader, RoyalCapitalScenario.Tour.class);
      } catch (IOException var14) {
         throw new UncheckedIOException(var14);
      }

      script.action("capital_setup", GAME, 0.0F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         this.distance = (Integer)mc.options.renderDistance().get();
         this.fov = (Integer)mc.options.fov().get();
         this.hidden = mc.gui.hud.isHidden();
         HageQa.onServer(mc, p -> {
            this.origin = p.level().dimension();
            this.position = p.position();
            this.mode = p.gameMode();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.renderDistance().set(9);
         mc.options.broadcastOptions();
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }
      });
      script.command("daylight", GAME, 0.0F, "time set noon");
      script.command("clear_weather", GAME, 0.0F, "weather clear");
      int index = 0;

      for (RoyalCapitalScenario.Group group : tour.groups) {
         String name = "walk_" + index++ + "_" + group.name;
         double[] first = group.points[0];
         script.action("go_" + name, GAME, 0.0F, (mc, s) -> HageQa.teleport(mc, first[0], first[2], first[1], -90.0F, 0.0F, GameType.SPECTATOR));
         script.waitFor(
            "load_" + name,
            GAME,
            0.0F,
            90.0F,
            mc -> mc.level != null
               && mc.level.dimension() == HageWorld.LEVEL
               && Arrays.stream(group.points).allMatch(p -> mc.level.getChunkSource().hasChunk((int)Math.floor(p[0]) >> 4, (int)Math.floor(p[1]) >> 4))
         );
         script.action(name, GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
            ServerLevel level = HageQa.hage(player);
            int failed = 0;
            StringBuilder issues = new StringBuilder();
            double previous = Double.NaN;

            for (double[] p : group.points) {
               double feet = standing(level, p[0], p[1], p[2]);
               if ((!Double.isFinite(feet) || Double.isFinite(previous) && Math.abs(feet - previous) > 1.25) && failed++ < 4) {
                  issues.append(" ").append(Arrays.toString(p)).append(" feet=").append(feet);
               }

               previous = feet;
            }

            HageQa.result(s, name, failed == 0, group.points.length - failed + "/" + group.points.length + " player-width samples." + issues);
            return null;
         }));
      }

      Set<String> shots = Set.of("throne-hall", "upper-chapel", "palace-scriptorium", "lantern-gallery", "merits-hall");

      for (RoyalCapitalScenario.Stop stop : tour.stops) {
         script.action("enter_" + stop.id, GAME, 0.0F, (mc, s) -> {
            mc.options.fov().set(66);
            HageQa.teleport(mc, stop.x, stop.y, stop.z, -stop.yaw, stop.pitch, GameType.SPECTATOR);
         });
         script.waitFor("load_" + stop.id, GAME, 0.0F, 100.0F, HageQa.settled(stop.x, stop.z, 2));
         script.action(
            "room_" + stop.id,
            GAME,
            0.0F,
            (mc, s) -> HageQa.onServer(
               mc,
               player -> {
                  ServerLevel level = HageQa.hage(player);
                  double feet = standing(level, stop.x, stop.z, stop.y);
                  HageQa.result(s, "room_" + stop.id, Double.isFinite(feet), "Lab standing height " + stop.y + ", physical floor " + feet);
                  if (Set.of("throne-hall", "palace-scriptorium", "upper-chapel").contains(stop.id)) {
                     int light = level.getBrightness(LightLayer.BLOCK, BlockPos.containing(stop.x, stop.y + 1.0, stop.z));
                     HageQa.result(s, "interior_light_" + stop.id, light >= 7, "Standing block light " + light + "/15.");
                  }

                  String s0$ = stop.id;
                  switch (s0$) {
                     case "throne-hall":
                        floorFinishes(
                           level,
                           s,
                           4590,
                           435,
                           -149,
                           -156,
                           -158,
                           "capital_surface_capital_crimson_runner",
                           "capital_surface_peacock_gilt_frame",
                           "capital_umber_marble"
                        );
                        break;
                     case "merits-hall":
                        floorFinishes(
                           level,
                           s,
                           4462,
                           424,
                           -27,
                           -30,
                           -32,
                           "capital_surface_capital_ceremony_velvet",
                           "capital_surface_dawn_sandgold_band",
                           "capital_umber_marble"
                        );
                        break;
                     case "upper-chapel":
                        floorFinishes(
                           level,
                           s,
                           4640,
                           536,
                           -149,
                           -152,
                           -154,
                           "capital_surface_capital_crimson_runner",
                           "capital_surface_dawn_sandgold_band",
                           "capital_surface_eagles_banded_marble"
                        );
                  }

                  return null;
               }
            )
         );
         if (shots.contains(stop.id)) {
            script.capture("capital_" + stop.id, GAME, 0.5F);
         }
      }

      script.action(
         "release_and_gate_fixture",
         GAME,
         0.0F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = HageQa.hage(p);
               HageBaked baked = HageWorldgen.baked().getNow(null);
               HageQa.result(
                  s,
                  "dimension_and_registry",
                  level.getMinY() == 0 && level.getHeight() == 656 && baked != null && baked.misses.isEmpty(),
                  "Height " + level.getHeight() + ", unresolved states " + (baked == null ? "unloaded" : baked.misses)
               );
               CloverCapitalUpgradeQa.check(level, s);
               return null;
            }
         )
      );
      script.action("palace_view_distance", GAME, 0.0F, (mc, s) -> {
         mc.options.renderDistance().set(24);
         mc.options.broadcastOptions();
      });
      KikkaCityScenario.visit(script, "palace_west", new Vec3(4405.0, 476.0, -151.0), new Vec3(4630.0, 505.0, -149.0), 75, 4);
      script.waitFor(
         "load_palace_towers",
         GAME,
         0.0F,
         160.0F,
         mc -> mc.level != null
            && mc.level.getChunkSource().hasChunk(296, -24)
            && mc.level.getChunkSource().hasChunk(296, 5)
            && !mc.level.getBlockState(new BlockPos(4619, 642, -205)).isAir()
            && mc.levelRenderer.hasRenderedAllSections()
      );
      script.capture("capital_palace_west", GAME, 1.0F);
      script.action("full_precinct_view_distance", GAME, 0.0F, (mc, s) -> {
         mc.options.renderDistance().set(30);
         mc.options.broadcastOptions();
      });
      KikkaCityScenario.visit(script, "royal_precinct", new Vec3(4322.0, 469.0, -150.0), new Vec3(4618.0, 498.0, -149.0), 72, 5);
      script.waitFor(
         "load_full_precinct",
         GAME,
         0.0F,
         180.0F,
         mc -> mc.level != null
            && mc.level.getChunkSource().hasChunk(298, -20)
            && mc.level.getChunkSource().hasChunk(298, 1)
            && !mc.level.getBlockState(new BlockPos(4619, 642, -205)).isAir()
            && mc.levelRenderer.hasRenderedAllSections()
      );
      script.capture("capital_royal_precinct", GAME, 2.0F);
      KikkaCityScenario.visit(script, "upper_wards", new Vec3(4082.0, 453.0, 5.0), new Vec3(3920.0, 334.0, -128.0), 68, 5);
      script.waitFor(
         "load_upper_wards",
         GAME,
         0.0F,
         120.0F,
         mc -> mc.level != null && mc.level.getChunkSource().hasChunk(243, -10) && mc.levelRenderer.hasRenderedAllSections()
      );
      script.capture("capital_upper_wards", GAME, 1.0F);
      script.action(
         "capital_restore",
         GAME,
         0.0F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               p -> {
                  p.setGameMode(this.mode);
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.origin), this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
            mc.options.setCameraType(this.camera);
            mc.options.fov().set(this.fov);
            mc.options.renderDistance().set(this.distance);
            mc.options.broadcastOptions();
            if (mc.gui.hud.isHidden() != this.hidden) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.done(GAME, 1.0F);
   }

   private static void floorFinishes(
      ServerLevel level, ClientAudit.Script script, int x, int y, int runnerZ, int borderZ, int aisleZ, String runner, String border, String aisle
   ) {
      int[] positions = new int[]{runnerZ, borderZ, aisleZ};
      String[] finishes = new String[]{runner, border, aisle};

      for (int i = 0; i < positions.length; i++) {
         int z = positions[i];
         Vec3 start = new Vec3(x + 0.5, y + 3, z + 0.5);
         BlockHitResult hit = level.clip(new ClipContext(start, start.add(0.0, -5.0, 0.0), Block.COLLIDER, Fluid.NONE, CollisionContext.empty()));
         BlockState state = level.getBlockState(hit.getBlockPos());
         String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
         HageQa.result(
            script,
            "visible_floor_" + x + "_" + z,
            hit.getBlockPos().getY() == y && id.equals("blockclover:" + finishes[i] + "_slab"),
            "Exposed floor at " + hit.getBlockPos().toShortString() + " = " + state
         );
      }
   }

   private static double standing(ServerLevel level, double x, double z, double expected) {
      int floor = (int)Math.floor(expected);
      double best = Double.NaN;

      for (int bx = (int)Math.floor(x - 0.299); bx <= (int)Math.floor(x + 0.299); bx++) {
         for (int bz = (int)Math.floor(z - 0.299); bz <= (int)Math.floor(z + 0.299); bz++) {
            for (int by = floor - 3; by <= floor + 1; by++) {
               BlockPos pos = new BlockPos(bx, by, bz);
               VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);

               for (AABB box : shape.toAabbs()) {
                  double feet = by + box.maxY;
                  double error = Math.abs(feet - expected);
                  if (!(error > 1.65)
                     && (!Double.isFinite(best) || !(error >= Math.abs(best - expected)))
                     && !(bx + box.maxX <= x - 0.299)
                     && !(bx + box.minX >= x + 0.299)
                     && !(bz + box.maxZ <= z - 0.299)
                     && !(bz + box.minZ >= z + 0.299)) {
                     AABB body = new AABB(x - 0.299, feet + 1.0E-4, z - 0.299, x + 0.299, feet + 1.8, z + 0.299);
                     if (level.noCollision(null, body)) {
                        best = feet;
                     }
                  }
               }
            }
         }
      }

      return best;
   }

   private record Group(String name, double[][] points) {
   }

   private record Stop(String id, double x, double z, double y, float yaw, float pitch) {
   }

   private record Tour(RoyalCapitalScenario.Group[] groups, RoyalCapitalScenario.Stop[] stops) {
   }
}
