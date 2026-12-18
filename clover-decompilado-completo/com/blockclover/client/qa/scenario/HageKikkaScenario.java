package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class HageKikkaScenario implements ClientQaScenario {
   private static final List<String> VISITS = List.of(
      "tower_clover",
      "departure",
      "green_woods",
      "stranded_cart",
      "copper_delve_fork",
      "copper_delve_mouth",
      "copper_delve_chamber",
      "mill_hamlet",
      "copper_wood",
      "mill_headwater",
      "rockfall",
      "dungeon_chamber",
      "watch_muster",
      "caravan_rest",
      "palevault_fork",
      "palevault_mouth",
      "palevault_chamber",
      "onward",
      "far_cliffs"
   );
   private CameraType camera;
   private int fov;
   private int distance;
   private double fovEffect;
   private boolean hudHidden;
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "Clover road surface, settlements, mountain trails, underground passages and border in generated Hage chunks";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      JsonObject plan;
      try (InputStreamReader reader = new InputStreamReader(
            Objects.requireNonNull(this.getClass().getResourceAsStream("/data/blockclover/hage/world/plan.json")), StandardCharsets.UTF_8
         )) {
         plan = JsonParser.parseReader(reader).getAsJsonObject();
      } catch (IOException var12) {
         throw new UncheckedIOException(var12);
      }

      JsonObject journey = plan.getAsJsonObject("journey");
      Map<String, HageKikkaScenario.View> views = new HashMap<>();

      for (JsonElement entry : journey.getAsJsonArray("stops")) {
         JsonObject stop = entry.getAsJsonObject();
         if (stop.has("camera")) {
            views.put(stop.get("id").getAsString(), HageKikkaScenario.View.from(stop.getAsJsonObject("camera")));
         }
      }

      views.put("tower_clover", new HageKikkaScenario.View(new Vec3(227.0, 173.0, -199.5), new Vec3(226.5, 200.0, -199.5), 45));
      views.put("departure", new HageKikkaScenario.View(new Vec3(766.5, 78.92, 86.5), new Vec3(807.4, 78.65, 90.1), 69));
      views.put("green_woods", new HageKikkaScenario.View(new Vec3(1075.6, 89.12, -47.9), new Vec3(1094.5, 90.8, -40.5), 65));
      views.put("copper_wood", new HageKikkaScenario.View(new Vec3(1474.9, 101.92, 114.3), new Vec3(1514.6, 103.95, 122.8), 66));
      views.put("rockfall", new HageKikkaScenario.View(new Vec3(1761.5, 122.4, 94.5), new Vec3(1778.0, 121.2, 92.0), 61));
      views.put("dungeon_chamber", new HageKikkaScenario.View(new Vec3(1772.5, 112.62, 167.5), new Vec3(1781.5, 115.4, 171.5), 77));
      views.put("onward", new HageKikkaScenario.View(new Vec3(2268.7, 136.52, -96.1), new Vec3(2288.5, 132.35, -114.5), 66));
      Map<String, JsonArray> roads = new HashMap<>();

      for (JsonElement entryx : plan.getAsJsonArray("roads")) {
         JsonObject road = entryx.getAsJsonObject();
         roads.put(road.get("id").getAsString(), road.getAsJsonArray("pts"));
      }

      Class<?> game = ClientAudit.InGame.class;
      script.action(
         "setup",
         game,
         1.0F,
         (mc, s) -> {
            this.camera = mc.options.getCameraType();
            this.distance = (Integer)mc.options.renderDistance().get();
            this.fov = (Integer)mc.options.fov().get();
            this.fovEffect = (Double)mc.options.fovEffectScale().get();
            this.hudHidden = mc.gui.hud.isHidden();
            HageQa.onServer(mc, player -> {
               this.origin = player.level().dimension();
               this.position = player.position();
               this.mode = player.gameMode();
               this.yaw = player.getYRot();
               this.pitch = player.getXRot();
               return null;
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fovEffectScale().set(0.0);
            mc.options.renderDistance().set(10);
            mc.options.broadcastOptions();
            if (!this.hudHidden) {
               mc.gui.hud.toggle();
            }

            HageQa.result(
               s,
               "land_only",
               !journey.has("errands") && journey.getAsJsonArray("mountains").size() == 2,
               "expected two mountain branches and no errand records"
            );
         }
      );
      script.command("clear_weather", game, 1.0F, "weather clear");

      for (String id : VISITS) {
         HageKikkaScenario.View view = Objects.requireNonNull(views.get(id), id);
         script.action("go_" + id, game, 1.0F, (mc, s) -> {
            ClientAudit.Script.runCommand(mc, "time set noon");
            mc.options.fov().set(Math.max(30, view.fov));
            Vec3 delta = view.target.subtract(view.eye);
            float angle = (float)Math.toDegrees(Math.atan2(-delta.x, delta.z));
            float tilt = (float)(-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
            HageQa.teleport(mc, view.eye.x, view.eye.y - 1.62, view.eye.z, angle, tilt, GameType.SPECTATOR);
         });
         script.waitFor("loaded_" + id, game, 1.0F, 100.0F, HageQa.settled(view.eye.x, view.eye.z, 7));
         script.action("check_" + id, game, 1.0F, (mc, s) -> checkVisit(id, roads, mc, s));
         script.capture("kikka_" + id, game, 1.0F);
      }

      script.action(
         "restore",
         game,
         1.0F,
         (mc, s) -> {
            HageBaked baked = HageWorldgen.baked().getNow(null);
            HageQa.result(s, "all_block_states_resolved", baked != null && baked.misses.isEmpty(), baked == null ? "bake missing" : baked.misses.toString());
            HageQa.onServer(
               mc,
               player -> {
                  WorldBorder border = player.level().getWorldBorder();
                  HageQa.result(
                     s,
                     "far_route_within_server_border",
                     border.getMaxX() > 2687.5 && border.getMinZ() < -380.0,
                     "east " + border.getMaxX() + ", north " + border.getMinZ()
                  );
                  ServerLevel back = player.level().getServer().getLevel(this.origin);
                  player.setGameMode(this.mode);
                  return player.teleportTo(back, this.position.x, this.position.y, this.position.z, Set.of(), this.yaw, this.pitch, true);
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
      script.done(game, 2.0F);
   }

   private static void checkVisit(String id, Map<String, JsonArray> roads, Minecraft mc, ClientAudit.Script s) throws Exception {
      Level level = mc.level;
      switch (id) {
         case "tower_clover":
            checkClover(mc, s);
            break;
         case "departure":
            block(level, s, 766, 76, 86, "blockclover:hage_village_earth");
            block(level, s, 768, 76, 86, "blockclover:hage_village_earth");
            block(level, s, 775, 76, 86, "blockclover:hage_village_earth");
            block(level, s, 775, level.getMinY(), 86, "minecraft:bedrock");
            boolean baked = HageQa.onServer(mc, player -> {
               LevelChunk chunk = HageQa.hage(player).getChunkSource().getChunkNow(48, 5);
               return chunk != null && (Boolean)chunk.getData(CloverAttachments.HAGE_EAST_BAKED);
            });
            HageQa.result(s, "eastern_seam_chunk_baked", baked, "east bake marker on server chunk 48,5");
            break;
         case "green_woods":
            block(level, s, 1075, 87, -48, "blockclover:hage_village_earth");
            block(level, s, 1067, 88, -37, "blockclover:hage_oak_wood");
            block(level, s, 1069, 103, -39, "blockclover:hage_oak_crown");
            block(level, s, 1087, 88, -31, "blockclover:hage_oak_wood");
            block(level, s, 1085, 105, -33, "blockclover:hage_oak_crown");
            block(level, s, 1038, 86, -37, "blockclover:hage_hawthorn");
            break;
         case "stranded_cart":
            block(level, s, 1190, 89, -13, "minecraft:hay_block");
            block(level, s, 1216, 88, -54, "blockclover:pass_flagstone");
            break;
         case "copper_delve_fork":
            block(level, s, 1331, 92, 42, "blockclover:hage_village_earth");
            block(level, s, 1342, 98, 40, "minecraft:waxed_cut_copper");
            break;
         case "copper_delve_mouth":
            block(level, s, 1349, 112, -31, "minecraft:andesite");
            checkWalk(level, s, "copper_delve_trail", roads);
            break;
         case "copper_delve_chamber":
            block(level, s, 1345, 109, -88, "minecraft:gravel");
            block(level, s, 1329, 117, -65, "minecraft:waxed_cut_copper");
            room(level, s, 1359, -87, 110, 130, 140);
            standingArea(level, s, id, 1338, -105, 1380, -76, 109, 900);
            checkWalk(level, s, "copper_delve_floor", roads);
            checkWalk(level, s, "copper_delve_drift", roads);
            break;
         case "mill_hamlet":
            block(level, s, 1374, 103, 81, "blockclover:clay_roof_tiles_stairs");
            block(level, s, 1427, 93, 100, "minecraft:copper_block");
            break;
         case "copper_wood":
            block(level, s, 1485, 100, 120, "blockclover:hage_village_earth");
            block(level, s, 1472, 90, 112, "minecraft:water");
            break;
         case "mill_headwater":
            terrain(level, s, 1450, 108, -112);
            terrain(level, s, 1450, 108, -111);
            break;
         case "rockfall":
            BlockPos stone = new BlockPos(1770, 120, 86);
            block(level, s, stone.getX(), stone.getY(), stone.getZ(), "blockclover:pass_boulder");
            List<BakedQuad> faces = HageSurfaceQa.quads(mc, stone, null, true);
            boolean faceted = !faces.isEmpty()
               && faces.stream().allMatch(q -> q.materialInfo().sprite().contents().name().getPath().startsWith("block/pass_fracture_facet_"));
            HageQa.result(s, "rockfall_fractured_faces", faceted, faces.size() + " native boulder quads");
            break;
         case "dungeon_chamber":
            room(level, s, 1776, 167, 111, 124, 127);
            standingArea(level, s, id, 1769, 149, 1786, 185, 110, 270);
            checkWalk(level, s, "dungeon_floor", roads);
            break;
         case "watch_muster":
            block(level, s, 1948, 126, 90, "blockclover:pass_flagstone");
            block(level, s, 1959, 136, 95, "blockclover:grey_roof_tiles_stairs");
            break;
         case "caravan_rest":
            block(level, s, 1998, 145, 58, "blockclover:grey_roof_tiles_slab");
            break;
         case "palevault_fork":
            block(level, s, 2067, 140, 28, "blockclover:pass_limestone");
            block(level, s, 2071, 141, 35, "minecraft:oxidized_cut_copper");
            break;
         case "palevault_mouth":
            block(level, s, 2084, 111, 105, "blockclover:pass_flagstone");
            checkWalk(level, s, "palevault_trail", roads);
            break;
         case "palevault_chamber":
            block(level, s, 2084, 109, 137, "blockclover:pass_flagstone");
            block(level, s, 2085, 108, 140, "minecraft:oxidized_cut_copper");
            room(level, s, 2089, 151, 110, 132, 156);
            standingArea(level, s, id, 2070, 134, 2108, 165, 109, 950);
            checkWalk(level, s, "palevault_floor", roads);
            break;
         case "onward":
            block(level, s, 2288, 130, -115, "blockclover:hage_village_earth");
            break;
         case "far_cliffs":
            block(level, s, 2642, 120, -357, "blockclover:hage_village_earth");
            terrain(level, s, 2687, 217, -380);
            HageQa.result(s, "far_route_within_client_border", level.getWorldBorder().getMaxX() > 2687.5, "east " + level.getWorldBorder().getMaxX());
            break;
         default:
            throw new IllegalArgumentException(id);
      }
   }

   static void checkClover(Minecraft mc, ClientAudit.Script script) {
      int tiles = 0;
      int white = 0;
      int dark = 0;

      for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(219, 200, -207), new BlockPos(233, 200, -193))) {
         BlockState state = mc.level.getBlockState(pos);
         if (BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().equals("oculus_inlay")) {
            tiles++;
            List<BakedQuad> faces = HageSurfaceQa.quads(mc, pos, null, true);
            if (mc.level.getLightEmission(pos) == 0
               && !faces.isEmpty()
               && faces.stream()
                  .allMatch(q -> q.materialInfo().lightEmission() == 15 && q.materialInfo().sprite().contents().name().getPath().equals("block/oculus_light"))) {
               white++;
            }

            BlockPos above = pos.above();
            BlockState backing = mc.level.getBlockState(above);
            List<BakedQuad> underside = HageSurfaceQa.quads(mc, above, Direction.DOWN, true);
            if (BuiltInRegistries.BLOCK.getKey(backing.getBlock()).getPath().startsWith("oculus_ashlar")
               && mc.level.getLightEmission(above) == 0
               && !underside.isEmpty()
               && underside.stream().allMatch(q -> q.materialInfo().lightEmission() == 0)) {
               dark++;
            }
         }
      }

      HageQa.result(
         script,
         "clover_inlay_and_backing",
         tiles == 112 && white == tiles && dark == tiles,
         tiles + " inlay tiles, " + white + " full-bright without block light, " + dark + " ordinary ashlar backings"
      );
   }

   private static void terrain(Level level, ClientAudit.Script script, int x, int y, int z) {
      BlockPos pos = new BlockPos(x, y, z);
      boolean ground = !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
      boolean open = level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
      HageQa.result(script, "terrain_" + pos.toShortString(), ground && open, "solid ground " + ground + ", clear above " + open);
   }

   private static void standingArea(Level level, ClientAudit.Script script, String id, int x0, int z0, int x1, int z1, int floor, int minimum) {
      int area = 0;

      for (int x = x0; x <= x1; x++) {
         for (int z = z0; z <= z1; z++) {
            BlockPos pos = new BlockPos(x, floor, z);
            BlockState ground = level.getBlockState(pos);
            if (ground.isFaceSturdy(level, pos, Direction.UP)
               && ground.getFluidState().isEmpty()
               && level.getBlockState(pos.above()).isAir()
               && level.getBlockState(pos.above(2)).isAir()
               && level.getBlockState(pos.above(3)).isAir()) {
               area++;
            }
         }
      }

      HageQa.result(script, id + "_standing_area", area >= minimum, area + " cells of dry standing space, expected at least " + minimum);
   }

   private static void block(Level level, ClientAudit.Script script, int x, int y, int z, String expected) {
      BlockPos pos = new BlockPos(x, y, z);
      String actual = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
      HageQa.result(script, "block_" + pos.toShortString(), expected.equals(actual), actual + " expected " + expected);
   }

   private static void room(Level level, ClientAudit.Script script, int x, int z, int feet, int roof, int hilltop) {
      int air = 0;
      int stone = 0;

      for (int y = feet; y < roof; y++) {
         if (level.getBlockState(new BlockPos(x, y, z)).isAir()) {
            air++;
         }
      }

      for (int yx = roof; yx <= hilltop; yx++) {
         BlockPos pos = new BlockPos(x, yx, z);
         if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            stone++;
         }
      }

      HageQa.result(
         script,
         "room_and_overburden_" + x,
         air == roof - feet && stone == hilltop - roof + 1,
         air + " open cells below " + stone + " solid roof and mountain cells"
      );
   }

   static void checkWalk(Level level, ClientAudit.Script script, String name, Map<String, JsonArray> roads) {
      JsonArray pts = Objects.requireNonNull(roads.get("kikka_" + name), name);
      int samples = 0;

      for (int k = 3; k < pts.size(); k += 3) {
         double ax = pts.get(k - 3).getAsDouble();
         double az = pts.get(k - 2).getAsDouble();
         double ay = pts.get(k - 1).getAsDouble();
         double dx = pts.get(k).getAsDouble() - ax;
         double dz = pts.get(k + 1).getAsDouble() - az;
         double dy = pts.get(k + 2).getAsDouble() - ay;
         int n = Math.max(1, (int)Math.ceil(Math.hypot(dx, dz) * 2.0));

         for (int j = k == 3 ? 0 : 1; j <= n; j++) {
            double t = (double)j / n;
            double feet = ay + dy * t + 1.0;
            int x = (int)Math.floor(ax + dx * t + 0.5);
            int z = (int)Math.floor(az + dz * t + 0.5);
            boolean supported = false;

            for (int y = (int)Math.floor(feet + 0.6); y >= Math.floor(feet - 2.1); y--) {
               BlockPos pos = new BlockPos(x, y, z);
               VoxelShape support = level.getBlockState(pos).getCollisionShape(level, pos);
               if (!support.isEmpty()
                  && Math.abs(y + support.max(Axis.Y) - feet) <= 1.25
                  && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                  && level.getBlockState(pos.above(2)).getCollisionShape(level, pos.above(2)).isEmpty()) {
                  supported = true;
                  break;
               }
            }

            if (!supported) {
               HageQa.result(script, name, false, "no supporting floor with headroom at " + x + ", " + feet + ", " + z);
               return;
            }

            samples++;
         }
      }

      HageQa.result(script, name, samples > 0, samples + " native floor and headroom samples");
   }

   private record View(Vec3 eye, Vec3 target, int fov) {
      static HageKikkaScenario.View from(JsonObject cam) {
         return new HageKikkaScenario.View(vector(cam.getAsJsonArray("from")), vector(cam.getAsJsonArray("to")), cam.get("fov").getAsInt());
      }

      private static Vec3 vector(JsonArray xyz) {
         return new Vec3(xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble());
      }
   }
}
