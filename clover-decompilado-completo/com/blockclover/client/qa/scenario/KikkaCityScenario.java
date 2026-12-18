package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverBlocks;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import com.blockclover.worldgen.KikkaPassUpgrade;
import com.google.common.collect.UnmodifiableIterator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.registries.DeferredBlock;

public final class KikkaCityScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String ASHLAR = "kikka_white_court_ashlar";
   private static final BlockPos WALL = new BlockPos(2941, 126, -97);
   private static final BlockPos SOCKET = new BlockPos(3055, 137, -173);
   private final boolean layoutOnly;
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;
   private int fov;
   private int distance;
   private double fovEffect;
   private boolean hudHidden;
   private CameraType camera;

   public KikkaCityScenario() {
      this(false);
   }

   public KikkaCityScenario(boolean layoutOnly) {
      this.layoutOnly = layoutOnly;
   }

   @Override
   public String description() {
      return this.layoutOnly
         ? "Churchyard spacing and Kikka's lower capital arc in generated and upgraded chunks"
         : "Kikka from the carriage pass to the white wall, exam gallery and concealed market";
   }

   @Override
   public long timeoutSeconds() {
      return 1200L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      JsonObject plan;
      try (InputStreamReader reader = new InputStreamReader(
            Objects.requireNonNull(this.getClass().getResourceAsStream("/data/blockclover/hage/world/plan.json")), StandardCharsets.UTF_8
         )) {
         plan = JsonParser.parseReader(reader).getAsJsonObject();
      } catch (IOException var9) {
         throw new UncheckedIOException(var9);
      }

      Map<String, JsonArray> roads = new HashMap<>();

      for (JsonElement entry : plan.getAsJsonArray("roads")) {
         JsonObject road = entry.getAsJsonObject();
         roads.put(road.get("id").getAsString(), road.getAsJsonArray("pts"));
      }

      script.action("enter_kikka", GAME, 1.0F, (mc, s) -> {
         HageQa.onServer(mc, player -> {
            this.origin = player.level().dimension();
            this.position = player.position();
            this.yaw = player.getYRot();
            this.pitch = player.getXRot();
            this.mode = player.gameMode();
            return null;
         });
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.fovEffect = (Double)mc.options.fovEffectScale().get();
         this.distance = (Integer)mc.options.renderDistance().get();
         this.hudHidden = mc.gui.hud.isHidden();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.renderDistance().set(9);
         mc.options.fovEffectScale().set(0.0);
         mc.options.broadcastOptions();
         if (!this.hudHidden) {
            mc.gui.hud.toggle();
         }
      });
      script.command("day", GAME, 1.0F, "time set noon");
      if (this.layoutOnly) {
         HageCapitalLayoutQa.churchyard(script);
         carriageGate(script);
      } else {
         tour(script, plan, roads);
      }

      HageCapitalLayoutQa.sideWalls(script);
      script.action(
         "restore",
         GAME,
         0.0F,
         (mc, s) -> {
            HageBaked baked = HageWorldgen.baked().getNow(null);
            HageQa.result(s, "native_block_states", baked != null && baked.misses.isEmpty(), baked == null ? "missing world" : "unresolved " + baked.misses);
            HageQa.onServer(
               mc,
               player -> {
                  HageQa.result(
                     s,
                     "kikka_inside_world_border",
                     player.level().getWorldBorder().getMaxX() >= 3391.5,
                     "east limit " + player.level().getWorldBorder().getMaxX()
                  );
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

   private static void tour(ClientAudit.Script script, JsonObject plan, Map<String, JsonArray> roads) {
      visit(script, "carriage_pass", new Vec3(2692.5, 122.62, -352.5), new Vec3(2702.0, 123.0, -355.0), 66, 4);
      script.action("walk_from_old_road", GAME, 0.0F, (mc, s) -> {
         HageKikkaScenario.checkWalk(mc.level, s, "city_pass", roads);
         boolean compatible = HageQa.onServer(mc, player -> oldPass(HageQa.hage(player)));
         HageQa.result(s, "old_pass_selective_upgrade", compatible, "former tunnel floor, rock, player edit, repeat");
      });
      visit(script, "approach", new Vec3(2754.0, 140.0, -245.0), new Vec3(2760.0, 123.0, -218.0), 63, 7);
      script.action("walk_to_town", GAME, 0.0F, (mc, s) -> HageKikkaScenario.checkWalk(mc.level, s, "city_approach", roads));
      carriageGate(script);
      visit(script, "roof", new Vec3(3036.0, 147.25, -171.7), new Vec3(3054.0, 136.2, -171.0), 45, 4);
      script.action(
         "roof_models",
         GAME,
         0.0F,
         (mc, s) -> {
            checkModels(mc, s);
            Set<String> socket = textures(mc, SOCKET);
            Set<String> eave = textures(mc, new BlockPos(3052, 134, -160));
            Set<String> cap = textures(mc, SOCKET.above(3));
            HageQa.result(
               s,
               "sloping_chimney_socket",
               id(mc.level, SOCKET).equals("kikka_oblique_bay")
                  && socket.containsAll(Set.of("block/kikka_russet_tiles", "block/spruce_planks", "block/polished_andesite", "block/kikka_white_court_ashlar")),
               SOCKET + " " + socket
            );
            HageQa.result(
               s,
               "boarded_eave_and_chimney_pot",
               eave.containsAll(Set.of("block/kikka_russet_tiles", "block/spruce_planks"))
                  && cap.containsAll(Set.of("block/blackstone", "block/kikka_white_court_ashlar")),
               "eave " + eave + ", cap " + cap
            );
            int fitted = 0;

            for (int x : new int[]{3022, 3021, 3017, 3016}) {
               BlockPos oriel = new BlockPos(x, 141, -130);
               Set<String> faces = textures(mc, oriel);
               if (id(mc.level, oriel).equals("kikka_merchant_oriel")
                  && faces.contains("block/kikka_russet_tiles")
                  && (x == 3016 || faces.contains("block/grey_roof_tiles"))) {
                  fitted++;
               }
            }

            HageQa.result(s, "merchant_oriel_roof_models", fitted == 4, fitted + "/4 placed conical roof sections decoded with their tile faces");
         }
      );
      script.capture("kikka_fitted_roofs", GAME, 1.0F);
      visit(script, "arena", new Vec3(3170.5, 129.0, -146.5), new Vec3(3236.0, 138.0, -146.5), 69, 6);
      script.action("arena_court_and_gallery", GAME, 0.0F, (mc, s) -> arena(mc, s, plan));
      script.capture("kikka_exam_gallery", GAME, 1.0F);
      visit(script, "chairs", new Vec3(3229.0, 137.5, -138.0), new Vec3(3236.0, 137.0, -147.0), 53, 3);
      script.capture("kikka_captains_chairs", GAME, 1.0F);
      visit(script, "shopping_street", new Vec3(2907.4, 126.62, -119.75), new Vec3(2936.0, 127.2, -120.0), 66, 4);
      script.capture("kikka_public_market", GAME, 1.0F);
      touch(script, "outside", -98.5);
      visit(script, "bazaar", new Vec3(2916.0, 123.62, -82.3), new Vec3(2941.5, 125.8, -82.6), 72, 3);
      script.waitFor("closed_behind_shopper", GAME, 0.0F, 10.0F, mc -> panel(mc.level, false));
      script.capture("kikka_hidden_market", GAME, 1.0F);
      touch(script, "inside", -94.5);
      visit(script, "return_to_avenue", new Vec3(2926.5, 126.62, -146.5), new Vec3(2941.5, 127.0, -119.0), 64, 4);
      script.waitFor("closed_after_return", GAME, 0.0F, 10.0F, mc -> panel(mc.level, false));
   }

   private static void carriageGate(ClientAudit.Script script) {
      visit(script, "hage_gate", new Vec3(2778.0, 122.62, -146.5), new Vec3(2820.0, 125.0, -146.5), 59, 4);
      script.action(
         "gate_opening",
         GAME,
         0.0F,
         (mc, s) -> {
            int clear = 0;

            for (int z = -152; z <= -142; z++) {
               BlockPos floor = new BlockPos(2802, 120, z);
               if (!empty(mc.level, floor) && empty(mc.level, floor.above()) && empty(mc.level, floor.above(2))) {
                  clear++;
               }
            }

            HageQa.result(
               s,
               "eleven_block_carriage_gate",
               clear == 11 && ashlar(mc.level, 2802, 122, -153) && ashlar(mc.level, 2802, 122, -141),
               clear + " clear lanes between solid jambs"
            );
         }
      );
      script.capture("kikka_arrival", GAME, 1.0F);
   }

   static void visit(ClientAudit.Script script, String name, Vec3 eye, Vec3 target, int fov, int radius) {
      script.action("go_" + name, GAME, 0.0F, (mc, s) -> {
         mc.options.fov().set(fov);
         look(mc, eye, target, GameType.SPECTATOR);
      });
      script.waitFor("loaded_" + name, GAME, 0.0F, 160.0F, HageQa.settled(eye.x, eye.z, radius));
   }

   private static void look(Minecraft mc, Vec3 eye, Vec3 target, GameType mode) throws Exception {
      Vec3 delta = target.subtract(eye);
      HageQa.teleport(
         mc,
         eye.x,
         eye.y - 1.62,
         eye.z,
         (float)Math.toDegrees(Math.atan2(-delta.x, delta.z)),
         (float)(-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()))),
         mode
      );
   }

   private static void touch(ClientAudit.Script script, String side, double standingZ) {
      Vec3 eye = new Vec3(2941.5, 126.62, standingZ);
      script.action("stand_" + side, GAME, 0.0F, (mc, s) -> look(mc, eye, Vec3.atCenterOf(WALL), GameType.ADVENTURE));
      script.waitFor(
         "face_bricks_" + side,
         GAME,
         0.0F,
         15.0F,
         mc -> mc.player != null && mc.player.onGround() && Math.abs(mc.player.getZ() - standingZ) < 0.1 && panel(mc.level, false)
      );
      script.action("use_brick_" + side, GAME, 0.0F, (mc, s) -> {
         HitResult hit = mc.player.pick(4.0, 1.0F, false);
         boolean aiming = hit instanceof BlockHitResult block && hit.getType() == Type.BLOCK && block.getBlockPos().equals(WALL);
         HageQa.result(s, side + "_aimed_at_panel", aiming, "hit " + hit.getLocation());
         if (aiming) {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult)hit);
         }
      });
      script.waitFor("passable_" + side, GAME, 0.0F, 10.0F, mc -> panel(mc.level, true));
      script.action(
         "verify_opening_" + side,
         GAME,
         0.0F,
         (mc, s) -> {
            boolean server = HageQa.onServer(mc, player -> panel(player.level(), true));
            HageQa.result(
               s,
               "open_on_server_" + side,
               server && !empty(mc.level, WALL.below(2)) && !empty(mc.level, WALL.west(2)) && !empty(mc.level, WALL.east(2)),
               "twelve open cells with floor and fixed jambs"
            );
         }
      );
   }

   private static boolean panel(Level level, boolean open) {
      for (int x = 2940; x <= 2942; x++) {
         for (int y = 125; y <= 128; y++) {
            BlockPos pos = new BlockPos(x, y, -97);
            if (open ? !empty(level, pos) : !id(level, pos).equals("kikka_alley_brick")) {
               return false;
            }
         }
      }

      return true;
   }

   private static void arena(Minecraft mc, ClientAudit.Script script, JsonObject plan) {
      int seats = 0;

      for (JsonElement entry : plan.getAsJsonArray("sites")) {
         JsonObject site = entry.getAsJsonObject();
         if (site.get("kind").getAsString().equals("captain_seat")) {
            BlockPos p = new BlockPos(site.get("x").getAsInt(), site.get("y").getAsInt(), site.get("z").getAsInt());
            Vec3 eye = new Vec3(p.getX() - 0.05, p.getY() + 1.2, p.getZ() + 0.5);
            BlockHitResult ray = mc.level
               .clip(new ClipContext(eye, new Vec3(3183.5, 126.62, -146.5), net.minecraft.world.level.ClipContext.Block.COLLIDER, Fluid.NONE, mc.player));
            String seatLow = id(mc.level, p);
            String seatHigh = id(mc.level, p.above());
            boolean isSeat = seatLow.equals("kikka_captains_chair") && seatHigh.equals("kikka_captains_chair")
               || seatLow.equals("kikka_arena_craft") && seatHigh.equals("kikka_arena_craft");
            if (isSeat && ray.getType() == Type.MISS) {
               seats++;
            }
         }
      }

      Set<String> mosaic = Set.of(
         "capital_pearl_ashlar", "capital_gilded_gold", "kikka_arena_shade_course", "capital_sunlit_cornice", "kikka_arena_dressed_stone"
      );
      int court = 0;

      for (int x = -47; x <= 47; x++) {
         for (int z = -53; z <= 53; z++) {
            if (!(Math.hypot(x / 47.0, z / 53.0) > 1.0)) {
               BlockPos floor = new BlockPos(3183 + x, 124, -147 + z);
               String fid = id(mc.level, floor);
               if ((fid.startsWith("kikka_arena_paver") || mosaic.contains(fid)) && empty(mc.level, floor.above()) && empty(mc.level, floor.above(2))) {
                  court++;
               }
            }
         }
      }

      HageQa.result(script, "examination_floor", court == 7801, court + "/7801 open paving blocks");
      HageQa.result(script, "nine_native_seats_and_sightlines", seats == 9, seats + "/9 chairs see the court");
   }

   private static Set<String> textures(Minecraft mc, BlockPos pos) {
      Set<String> found = new HashSet<>();

      for (BakedQuad quad : HageSurfaceQa.quads(mc, pos, null, true)) {
         found.add(quad.materialInfo().sprite().contents().name().getPath());
      }

      return found;
   }

   private static void checkModels(Minecraft mc, ClientAudit.Script script) {
      BlockStateModelSet models = mc.getModelManager().getBlockStateModelSet();
      ArrayList<BlockStateModelPart> parts = new ArrayList<>();
      ArrayList<String> bad = new ArrayList<>();
      int checked = 0;
      Direction[] faces = new Direction[]{null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

      for (Entry<String, DeferredBlock<Block>> entry : CloverBlocks.BY_ID.entrySet()) {
         if (entry.getKey().startsWith("kikka_")) {
            UnmodifiableIterator var9 = ((Block)entry.getValue().get()).getStateDefinition().getPossibleStates().iterator();

            while (var9.hasNext()) {
               BlockState state = (BlockState)var9.next();
               checked++;
               parts.clear();
               models.get(state).collectParts(BlockAndTintGetter.EMPTY, BlockPos.ZERO, state, RandomSource.create(1L), parts);
               boolean visible = false;
               boolean missing = false;

               for (BlockStateModelPart part : parts) {
                  for (Direction face : faces) {
                     for (BakedQuad quad : part.getQuads(face)) {
                        visible = true;
                        if (quad.materialInfo().sprite().contents().name().getPath().equals("missingno")) {
                           missing = true;
                        }
                     }
                  }
               }

               if (!visible || missing) {
                  bad.add(state.toString());
               }
            }
         }
      }

      HageQa.result(
         script,
         "all_city_models",
         checked > 0 && bad.isEmpty(),
         checked + " states; missing geometry/art " + bad.size() + " " + bad.stream().limit(6L).toList()
      );
   }

   private static boolean empty(Level level, BlockPos pos) {
      return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
   }

   private static String id(Level level, BlockPos pos) {
      return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
   }

   private static boolean ashlar(Level level, int x, int y, int z) {
      return id(level, new BlockPos(x, y, z)).equals("kikka_white_court_ashlar");
   }

   private static boolean oldPass(ServerLevel level) {
      BlockPos floor = new BlockPos(2680, 120, -349);
      LevelChunk sample = new LevelChunk(level, new ChunkPos(floor.getX() >> 4, floor.getZ() >> 4));
      Block cliff = (Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("hage_cliff_stone")).orElseThrow();
      Block earth = (Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("hage_village_earth")).orElseThrow();
      write(sample, floor, Blocks.DIORITE);
      write(sample, floor.above(), cliff);
      write(sample, floor.above(2), Blocks.GOLD_BLOCK);
      sample.setData(CloverAttachments.HAGE_EAST_BAKED, true);
      if (KikkaPassUpgrade.apply(sample) == 2
         && sample.getBlockState(floor).is(earth)
         && sample.getBlockState(floor.above()).isAir()
         && sample.getBlockState(floor.above(2)).is(Blocks.GOLD_BLOCK)) {
         write(sample, floor.above(), cliff);
         return KikkaPassUpgrade.apply(sample) == 0 && sample.getBlockState(floor.above()).is(cliff);
      } else {
         return false;
      }
   }

   private static void write(LevelChunk chunk, BlockPos pos, Block block) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, block.defaultBlockState());
   }
}
