package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.worldgen.rules.ContinentalTravel;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class ContinentalTerrainScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int DRY = -1;
   private static final List<ContinentalTerrainScenario.Visit> VISITS = List.of(
      new ContinentalTerrainScenario.Visit("hage_churchyard", new Vec3(48.5, 105.0, 66.0), new Vec3(80.5, 76.0, 50.0), "hage", true, List.of()),
      new ContinentalTerrainScenario.Visit("western_hage", new Vec3(-337.0, 124.0, -87.0), new Vec3(-417.0, 105.0, 7.0), "neutral", true, List.of()),
      new ContinentalTerrainScenario.Visit("kikka_road", new Vec3(766.0, 90.0, 68.0), new Vec3(774.0, 77.0, 86.0), "hage", false, List.of()),
      new ContinentalTerrainScenario.Visit(
         "continental_join",
         new Vec3(3388.0, 211.0, -442.0),
         new Vec3(3401.0, 154.0, -403.0),
         "hage",
         true,
         List.of(
            new ContinentalTerrainScenario.Column(3384, -424, 177, "grass_block"),
            new ContinentalTerrainScenario.Column(3391, -424, 163, "grass_block"),
            new ContinentalTerrainScenario.Column(3392, -424, 161, "grass_block"),
            new ContinentalTerrainScenario.Column(3399, -424, 147, "grass_block")
         )
      ),
      new ContinentalTerrainScenario.Visit(
         "diamond_gorge",
         new Vec3(2334.0, 128.0, -6464.0),
         new Vec3(2365.0, 113.0, -6525.0),
         "diamond",
         true,
         List.of(
            new ContinentalTerrainScenario.Column(2335, -6500, 97, "tuff"),
            new ContinentalTerrainScenario.Column(2336, -6500, 97, "tuff"),
            new ContinentalTerrainScenario.Column(2365, -6525, 96, "tuff"),
            new ContinentalTerrainScenario.Column(2270, -6500, 157, "tuff"),
            new ContinentalTerrainScenario.Column(2410, -6500, 167, "tuff")
         )
      ),
      new ContinentalTerrainScenario.Visit(
         "heart_waterfall",
         new Vec3(-331.0, 148.0, 8275.0),
         new Vec3(-363.0, 142.0, 8348.0),
         "heart",
         true,
         List.of(new ContinentalTerrainScenario.Column(-366, 8354, 166, 172, "gravel"), new ContinentalTerrainScenario.Column(-352, 8333, 114, 120, "gravel"))
      ),
      new ContinentalTerrainScenario.Visit(
         "heart_lake",
         new Vec3(97.0, 137.0, 8040.0),
         new Vec3(120.0, 113.0, 8080.0),
         "heart",
         false,
         List.of(new ContinentalTerrainScenario.Column(120, 8080, 95, 113, "andesite"))
      ),
      new ContinentalTerrainScenario.Visit(
         "spade_headwall",
         new Vec3(-8425.0, 267.0, -300.0),
         new Vec3(-8425.0, 287.0, -395.0),
         "spade",
         true,
         List.of(new ContinentalTerrainScenario.Column(-8425, -395, 288, "snow_block"))
      ),
      new ContinentalTerrainScenario.Visit(
         "spade_tarn",
         new Vec3(-6202.0, 193.0, -3605.0),
         new Vec3(-6180.0, 175.0, -3560.0),
         "spade",
         false,
         List.of(new ContinentalTerrainScenario.Column(-6180, -3560, 163, 175, "andesite"))
      ),
      new ContinentalTerrainScenario.Visit(
         "forest_spring",
         new Vec3(-207.0, 130.0, -2414.0),
         new Vec3(-251.0, 118.0, -2450.0),
         "neutral",
         true,
         List.of(new ContinentalTerrainScenario.Column(-240, -2457, 111, "gravel"))
      ),
      new ContinentalTerrainScenario.Visit(
         "royal_terrace",
         new Vec3(4592.0, 252.0, -130.0),
         new Vec3(4606.0, 236.0, -149.0),
         "hage",
         false,
         List.of(new ContinentalTerrainScenario.Column(4606, -149, 235, "grass_block"))
      ),
      new ContinentalTerrainScenario.Visit(
         "temple_reservation",
         new Vec3(6430.0, 77.0, -1050.0),
         new Vec3(6426.0, 59.0, -1088.0),
         "coastal_sea",
         true,
         List.of(new ContinentalTerrainScenario.Column(6426, -1088, 35, 62, "gravel"))
      ),
      new ContinentalTerrainScenario.Visit(
         "bounded_sea",
         new Vec3(5232.0, 82.0, 7350.0),
         new Vec3(5262.0, 62.0, 7383.0),
         "",
         false,
         List.of(new ContinentalTerrainScenario.Column(5262, 7383, 52, 62, "andesite"))
      )
   );
   private CameraType camera;
   private int distance;
   private int fov;
   private boolean hidden;
   private ResourceKey<Level> origin;
   private Vec3 position;
   private GameType mode;
   private float yaw;
   private float pitch;
   private int shoreTick;

   @Override
   public String description() {
      return "Actual continental chunks, released Hage save migration, bounded sea, kingdom biomes, and native terrain frames";
   }

   @Override
   public long timeoutSeconds() {
      return 1500L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("continental_setup", GAME, 0.0F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         this.distance = (Integer)mc.options.renderDistance().get();
         this.fov = (Integer)mc.options.fov().get();
         this.hidden = mc.gui.hud.isHidden();
         HageQa.onServer(mc, player -> {
            this.origin = player.level().dimension();
            this.position = player.position();
            this.mode = player.gameMode();
            this.yaw = player.getYRot();
            this.pitch = player.getXRot();
            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.renderDistance().set(10);
         mc.options.broadcastOptions();
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }
      });
      script.command("continental_daylight", GAME, 0.0F, "time set noon");
      script.command("continental_clear", GAME, 0.0F, "weather clear");

      for (ContinentalTerrainScenario.Visit view : VISITS) {
         KikkaCityScenario.visit(script, view.id, view.eye, view.look, 65, view.capture ? 6 : 3);
         script.action("sample_" + view.id, GAME, 0.0F, (mc, s) -> {
            BlockPos eye = BlockPos.containing(view.eye);
            if (!view.biome.isEmpty()) {
               String client = biome(mc.level, eye);
               HageQa.result(s, view.id + "_client_biome", client.equals("blockclover:" + view.biome), client);
            }

            if (view.id.equals("western_hage") && Boolean.getBoolean("blockclover.continentalMigrationFixture")) {
               ContinentalMigrationQa.checkBiomes(mc.level.getChunkAt(new BlockPos(-300, 84, -124)), s, "client");
            }

            HageQa.onServer(mc, player -> {
               ServerLevel level = HageQa.hage(player);
               if (!view.biome.isEmpty()) {
                  String server = biome(level, eye);
                  HageQa.result(s, view.id + "_server_biome", server.equals("blockclover:" + view.biome), server);
               }

               for (ContinentalTerrainScenario.Column p : view.samples) {
                  checkColumn(level, s, p);
               }

               String s0$ = view.id;
               switch (s0$) {
                  case "western_hage":
                     if (Boolean.getBoolean("blockclover.continentalMigrationFixture")) {
                        ContinentalMigrationQa.checkBiomes(level.getChunkSource().getChunkNow(-19, -8), s, "server");
                     }
                     break;
                  case "hage_churchyard":
                     block(level, s, 61, 72, 37, "blockclover:hage_village_earth");
                     block(level, s, 74, 73, 47, "blockclover:hage_yard_stove");
                     block(level, s, 58, 73, 37, "minecraft:dark_oak_fence_gate");
                     break;
                  case "kikka_road":
                     block(level, s, 766, 76, 86, "blockclover:hage_village_earth");
                     block(level, s, 768, 76, 86, "blockclover:hage_village_earth");
                     block(level, s, 775, 76, 86, "blockclover:hage_village_earth");
                     break;
                  case "continental_join":
                     if (Boolean.getBoolean("blockclover.continentalMigrationFixture")) {
                        ContinentalMigrationQa.check(level, s);
                     } else {
                        s.log("Released save fixture requires -PcloverQaFreshHage=true");
                     }
                     break;
                  case "heart_waterfall":
                     block(level, s, -335, 181, 8370, "blockclover:hage_oak_wood");
                     plant(level, s, new BlockPos(-394, 177, 8346), Blocks.TALL_GRASS.defaultBlockState());
                     break;
                  case "forest_spring":
                     block(level, s, -205, 113, -2409, "blockclover:hage_oak_wood");
                     plant(level, s, new BlockPos(-203, 109, -2412), Blocks.LARGE_FERN.defaultBlockState());
                     break;
                  case "bounded_sea":
                     checkShore(level, s);
               }

               return null;
            });
         });
         if (view.capture) {
            script.capture("continental_" + view.id, GAME, 1.0F);
         }
      }

      script.action("stand_in_last_water_column", GAME, 0.0F, (mc, s) -> {
         HageQa.teleport(mc, 5262.5, 66.0, 7383.5, -90.0F, 0.0F, GameType.SPECTATOR);
         this.shoreTick = mc.getSingleplayerServer().getTickCount();
      });
      script.waitFor(
         "register_last_water_column",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.getSingleplayerServer().getTickCount() >= this.shoreTick + 3
            && mc.player != null
            && mc.player.blockPosition().getX() == 5262
            && mc.player.blockPosition().getZ() == 7383
      );
      script.action(
         "cross_water_boundary",
         GAME,
         0.0F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               boolean moved = player.teleportTo(player.level(), 5263.5, 66.0, 7383.5, Set.of(), -90.0F, 0.0F, false);
               HageQa.result(
                  s,
                  "native_attempt_entered_exterior_column",
                  moved && player.blockPosition().getX() == 5263,
                  "Server moved the spectator to " + player.position() + " before the next player tick"
               );
               this.shoreTick = player.level().getServer().getTickCount();
               return null;
            }
         )
      );
      script.waitFor("process_exterior_move", GAME, 0.0F, 8.0F, mc -> mc.getSingleplayerServer().getTickCount() >= this.shoreTick + 3);
      script.action(
         "check_live_boundary_return",
         GAME,
         0.0F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               Vec3 actual = player.position();
               HageQa.result(
                  s,
                  "live_sea_boundary_returns_player",
                  actual.distanceToSqr(new Vec3(5262.5, 66.0, 7383.5)) < 1.0E-4,
                  "Three server ticks after stepping one column outside, spectator is at " + actual
               );
               return null;
            }
         )
      );
      script.action(
         "continental_restore",
         GAME,
         0.0F,
         (mc, s) -> {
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
            mc.options.renderDistance().set(this.distance);
            mc.options.broadcastOptions();
            if (mc.gui.hud.isHidden() != this.hidden) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.done(GAME, 2.0F);
   }

   private static String biome(Level level, BlockPos pos) {
      return ((ResourceKey)level.getBiome(pos).unwrapKey().orElseThrow()).identifier().toString();
   }

   private static String blockId(BlockState state) {
      return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
   }

   static void block(ServerLevel level, ClientAudit.Script s, int x, int y, int z, String expected) {
      String actual = blockId(level.getBlockState(new BlockPos(x, y, z)));
      HageQa.result(s, "block_" + x + "_" + y + "_" + z, actual.equals(expected), actual + " expected " + expected);
   }

   private static void plant(ServerLevel level, ClientAudit.Script s, BlockPos root, BlockState plant) {
      BlockState lower = level.getBlockState(root);
      BlockState upper = level.getBlockState(root.above());
      boolean complete = lower == plant.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
         && upper == plant.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
      HageQa.result(s, "regional_plant_" + root.getX() + "_" + root.getZ(), complete, lower + " / " + upper);
   }

   private static void checkColumn(ServerLevel level, ClientAudit.Script s, ContinentalTerrainScenario.Column p) {
      ServerChunkCache source = level.getChunkSource();
      LevelChunk chunk = source.getChunkNow(p.x >> 4, p.z >> 4);
      if (chunk == null) {
         s.fail("Surveyed chunk missing from the integrated server at " + p.x + "," + p.z);
      } else {
         BlockPos ground = new BlockPos(p.x, p.bed, p.z);
         ChunkGenerator generator = source.getGenerator();
         RandomState random = source.randomState();
         NoiseColumn column = generator.getBaseColumn(p.x, p.z, level, random);
         String top = "minecraft:" + p.surface;
         int surface = Math.max(p.bed, p.water);
         String actual = blockId(chunk.getBlockState(ground));
         String base = blockId(column.getBlock(p.bed));
         int floorY = generator.getBaseHeight(p.x, p.z, Types.OCEAN_FLOOR_WG, level, random);
         int surfaceY = generator.getBaseHeight(p.x, p.z, Types.WORLD_SURFACE_WG, level, random);
         boolean matches = actual.equals(top)
            && base.equals(top)
            && column.getBlock(surface + 1).isAir()
            && floorY == p.bed + 1
            && surfaceY == surface + 1
            && chunk.getBlockState(ground.atY(0)).is(Blocks.BEDROCK);
         HageQa.result(
            s,
            "survey_" + p.x + "_" + p.z,
            matches,
            "Y"
               + p.bed
               + " chunk="
               + actual
               + " base="
               + base
               + " expected="
               + top
               + " floor/surface first air="
               + floorY
               + "/"
               + surfaceY
               + " expected="
               + (p.bed + 1)
               + "/"
               + (surface + 1)
         );
         if (p.water != -1) {
            int wet = 0;

            for (int y = p.bed + 1; y <= p.water; y++) {
               if (chunk.getBlockState(ground.atY(y)).is(Blocks.WATER) && column.getBlock(y).is(Blocks.WATER)) {
                  wet++;
               }
            }

            BlockState topState = chunk.getBlockState(ground.atY(p.water + 1));
            HageQa.result(
               s,
               "water_" + p.x + "_" + p.z,
               wet == p.water - p.bed && topState.getFluidState().isEmpty(),
               wet + "/" + (p.water - p.bed) + " water cells; block above water=" + blockId(topState)
            );
         }
      }
   }

   private static void checkShore(ServerLevel level, ClientAudit.Script s) {
      int x = 5263;
      int z = 7383;
      LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
      ChunkGenerator generator = level.getChunkSource().getGenerator();
      RandomState random = level.getChunkSource().randomState();
      NoiseColumn column = generator.getBaseColumn(x, z, level, random);
      int unexpected = 0;

      for (int y = level.getMinY(); y <= level.getMaxY(); y++) {
         if (chunk == null || !chunk.getBlockState(new BlockPos(x, y, z)).isAir() || !column.getBlock(y).isAir()) {
            unexpected++;
         }
      }

      int surface = generator.getBaseHeight(x, z, Types.WORLD_SURFACE_WG, level, random);
      HageQa.result(
         s,
         "bounded_water_one_block_edge",
         unexpected == 0 && surface == level.getMinY() && ContinentalTravel.contains(x - 1, z) && !ContinentalTravel.contains(x, z),
         "Adjacent playable water ends at (5262,7383); exterior non-air cells=" + unexpected + ", base height=" + surface
      );
   }

   private record Column(int x, int z, int bed, int water, String surface) {
      Column(int x, int z, int bed, String surface) {
         this(x, z, bed, -1, surface);
      }
   }

   private record Visit(String id, Vec3 eye, Vec3 look, String biome, boolean capture, List<ContinentalTerrainScenario.Column> samples) {
   }
}
