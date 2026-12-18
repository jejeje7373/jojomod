package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.worldgen.HageLayoutUpgrade;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.regex.Pattern;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.Plane;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class HagePreludeSitesScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Pattern PROP = Pattern.compile("(cast|swing|dummy)_\\d|stove|stash|fire|loot|altar|bell|hatch");
   private static final List<HagePreludeSitesScenario.View> VIEWS = List.of(
      new HagePreludeSitesScenario.View("yard", new Vec3(106.0, 87.0, 76.0), new Vec3(126.0, 73.0, 54.0), 62),
      new HagePreludeSitesScenario.View("yard_range", new Vec3(118.5, 74.62, 50.5), new Vec3(139.0, 74.0, 50.5), 60),
      new HagePreludeSitesScenario.View("yard_gate", new Vec3(104.5, 74.62, 55.5), new Vec3(118.0, 73.5, 57.0), 70),
      new HagePreludeSitesScenario.View("yard_frame", new Vec3(123.0, 74.62, 58.0), new Vec3(139.0, 74.0, 62.0), 66),
      new HagePreludeSitesScenario.View("ring", new Vec3(8.5, 79.0, 2.5), new Vec3(24.0, 74.0, -10.0), 62),
      new HagePreludeSitesScenario.View("ring_lane", new Vec3(12.5, 74.62, -9.5), new Vec3(26.0, 74.0, -10.0), 70),
      new HagePreludeSitesScenario.View("camp", new Vec3(-280.0, 80.0, -68.0), new Vec3(-303.0, 68.0, -90.0), 64),
      new HagePreludeSitesScenario.View("camp_fire", new Vec3(-294.5, 69.62, -80.5), new Vec3(-306.0, 69.0, -93.0), 72),
      new HagePreludeSitesScenario.View("camp_track", new Vec3(-291.5, 68.62, -42.5), new Vec3(-296.0, 69.0, -80.0), 66),
      new HagePreludeSitesScenario.View("wolf_clearing", new Vec3(-512.5, 58.5, 10.5), new Vec3(-538.0, 55.0, 4.0), 70),
      new HagePreludeSitesScenario.View("cellar_hatch", new Vec3(258.5, 108.0, -180.5), new Vec3(254.5, 106.0, -183.5), 66),
      new HagePreludeSitesScenario.View("cellar", new Vec3(259.4, 99.6, -182.6), new Vec3(253.0, 98.7, -187.0), 78),
      new HagePreludeSitesScenario.View("top_gallery", new Vec3(224.5, 195.62, -182.5), new Vec3(238.0, 190.0, -200.0), 72)
   );
   private static final Map<String, String> BLOCKS = new LinkedHashMap<>();
   private final JsonObject sites = load();
   private HagePreludeSitesScenario.Walk walk;

   @Override
   public String description() {
      return "Training yard, sparring ring, bandit camp, wolf clearing, Drouot's stash and the prelude's named places";
   }

   @Override
   public long timeoutSeconds() {
      return 1500L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("settings", GAME, 0.5F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fovEffectScale().set(0.0);
         mc.options.renderDistance().set(12);
         mc.options.broadcastOptions();
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         ClientAudit.Script.runCommand(mc, "time set noon");
         ClientAudit.Script.runCommand(mc, "weather clear");
      });

      for (HagePreludeSitesScenario.View view : VIEWS) {
         KikkaCityScenario.visit(script, view.name, view.eye, view.look, view.fov, 6);
         script.capture("prelude_" + view.name, GAME, 1.0F);
      }

      script.action("blocks", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         BLOCKS.forEach((atx, want) -> {
            BlockPos pos = pos(atx);
            String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
            HageQa.result(s, "block_" + atx, id.equals(want), id + ", wanted " + want);
         });

         for (String at : List.of("-298,68,-96", "260,98,-184", "-305,68,-89")) {
            HageQa.result(s, "block_entity_" + at, level.getBlockEntity(pos(at)) != null, "block entity present");
         }

         s.log("player edit in the released yard chunk kept (seeded runs only): " + level.getBlockState(pos("120,73,59")).is(Blocks.EMERALD_BLOCK));
         return null;
      }));
      script.action("safe_ground", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         this.safeGround(s, HageQa.hage(player));
         return null;
      }));
      script.action("walk_start", GAME, 0.0F, (mc, s) -> this.walk = new HagePreludeSitesScenario.Walk(this.sites));
      script.waitFor("walk", GAME, 0.0F, 480.0F, mc -> {
         try {
            return HageQa.onServer(mc, player -> this.walk.step(HageQa.hage(player), 1500L));
         } catch (Exception var3x) {
            throw new IllegalStateException(var3x);
         }
      });
      script.action(
         "walk_result",
         GAME,
         0.0F,
         (mc, s) -> this.walk
            .goals
            .forEach((id, pos) -> HageQa.result(s, "walk_" + id, this.walk.reached.contains(id), "from the well to " + pos.toShortString()))
      );
      script.action("saved_chunks", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         savedChunks(s, HageQa.hage(player));
         return null;
      }));
      script.action("back", GAME, 0.0F, (mc, s) -> {
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, player -> {
            ServerLevel overworld = player.level().getServer().overworld();
            return player.teleportTo(overworld, 0.5, overworld.getHeight(Types.MOTION_BLOCKING, 0, 0), 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      script.done(GAME, 2.0F);
   }

   private void safeGround(ClientAudit.Script s, ServerLevel level) {
      for (Entry<String, JsonElement> e : this.sites.entrySet()) {
         JsonObject site = e.getValue().getAsJsonObject();
         BlockPos at = new BlockPos(site.get("x").getAsInt(), site.get("y").getAsInt(), site.get("z").getAsInt());
         check(s, level, e.getKey(), at, site.has("cover"));

         for (Entry<String, JsonElement> a : site.getAsJsonObject("anchors").entrySet()) {
            if (!PROP.matcher(a.getKey()).matches()) {
               check(s, level, e.getKey() + "." + a.getKey(), pos(a.getValue().getAsJsonArray()), true);
            }
         }
      }
   }

   private static void check(ClientAudit.Script s, ServerLevel level, String id, BlockPos at, boolean cover) {
      level.getChunk(at);
      double top = HagePreludeSitesScenario.Walk.surface(level, at.getX(), at.getZ(), at.getY() + 0.6, at.getY() - 1.1);
      boolean dry = level.getFluidState(at).isEmpty() && level.getFluidState(at.below()).isEmpty();
      boolean sky = cover || level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) <= at.getY() + 1;
      boolean ok = !Double.isNaN(top) && HagePreludeSitesScenario.Walk.fits(level, at.getX(), at.getZ(), top) && dry && sky;
      if (ok) {
         s.log("safe " + id + " at " + at.toShortString() + " top " + top);
      } else {
         HageQa.result(s, "safe_" + id, false, at.toShortString() + " top " + top + " dry " + dry + " sky " + sky);
      }
   }

   private static void savedChunks(ClientAudit.Script s, ServerLevel level) {
      BlockPos wall = pos("109,75,57");
      BlockPos post = pos("116,73,59");
      BlockPos edited = pos("116,73,62");
      LevelChunk yard = new LevelChunk(level, new ChunkPos(wall.getX() >> 4, wall.getZ() >> 4));
      write(yard, wall, ((Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("fieldstone")).orElseThrow()).defaultBlockState());
      LevelChunk posts = new LevelChunk(level, new ChunkPos(post.getX() >> 4, post.getZ() >> 4));
      write(posts, edited, Blocks.DIAMOND_BLOCK.defaultBlockState());
      int changed = HageLayoutUpgrade.PRELUDE.apply(yard) + HageLayoutUpgrade.PRELUDE.apply(posts);
      HageQa.result(
         s,
         "saved_yard_upgraded",
         changed > 0 && posts.getBlockState(post).is(Blocks.SPRUCE_FENCE) && posts.getBlockState(edited).is(Blocks.DIAMOND_BLOCK),
         changed + " cells; the player's diamond block stays"
      );
      write(posts, post, Blocks.AIR.defaultBlockState());
      HageQa.result(
         s,
         "saved_yard_runs_once",
         HageLayoutUpgrade.PRELUDE.apply(posts) == 0
            && posts.getBlockState(post).isAir()
            && Boolean.TRUE.equals(posts.getExistingDataOrNull(CloverAttachments.HAGE_PRELUDE_SITES_V1)),
         "a removed post stays removed"
      );
      BlockPos fire = pos("-305,68,-89");
      LevelChunk camp = new LevelChunk(level, new ChunkPos(fire.getX() >> 4, fire.getZ() >> 4));
      HageQa.result(
         s,
         "saved_camp_fire",
         HageLayoutUpgrade.PRELUDE.apply(camp) > 0
            && camp.getBlockState(fire).is(Blocks.CAMPFIRE)
            && camp.getBlockEntity(fire) != null
            && HageLayoutUpgrade.PRELUDE.apply(camp) == 0,
         "camp fire with its block entity"
      );
      LevelChunk live = level.getChunk(post.getX() >> 4, post.getZ() >> 4);
      HageQa.result(
         s,
         "live_chunk_marked",
         Boolean.TRUE.equals(live.getExistingDataOrNull(CloverAttachments.HAGE_PRELUDE_SITES_V1)),
         "the loaded yard chunk carries the release marker"
      );
   }

   private static void write(LevelChunk chunk, BlockPos pos, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
   }

   private static BlockPos pos(String xyz) {
      String[] p = xyz.split(",");
      return new BlockPos(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
   }

   private static BlockPos pos(JsonArray a) {
      return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
   }

   private static JsonObject load() {
      try {
         JsonObject var1;
         try (InputStreamReader in = new InputStreamReader(
               HagePreludeSitesScenario.class.getResourceAsStream("/data/blockclover/quests/hage_sites.json"), StandardCharsets.UTF_8
            )) {
            var1 = JsonParser.parseReader(in).getAsJsonObject();
         }

         return var1;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   static {
      BLOCKS.put("109,73,56", "spruce_fence_gate");
      BLOCKS.put("109,73,57", "spruce_fence_gate");
      BLOCKS.put("139,74,50", "target");
      BLOCKS.put("137,76,60", "iron_chain");
      BLOCKS.put("116,74,62", "spruce_fence");
      BLOCKS.put("121,72,50", "stripped_spruce_log");
      BLOCKS.put("24,73,-10", "hage_village_earth");
      BLOCKS.put("18,74,-13", "spruce_fence");
      BLOCKS.put("-305,68,-89", "campfire");
      BLOCKS.put("-298,68,-96", "chest");
      BLOCKS.put("-289,72,-94", "spruce_planks");
      BLOCKS.put("-296,67,-79", "hage_village_earth");
      BLOCKS.put("260,98,-184", "chest");
      BLOCKS.put("254,105,-184", "spruce_trapdoor");
      BLOCKS.put("257,97,-184", "hall_flagstone");
   }

   private record View(String name, Vec3 eye, Vec3 look, int fov) {
   }

   private static final class Walk {
      private static final int X0 = -600;
      private static final int X1 = 280;
      private static final int Z0 = -250;
      private static final int Z1 = 210;
      final Map<String, BlockPos> goals = new HashMap<>();
      final Set<String> reached = new HashSet<>();
      private final Set<Long> seen = new HashSet<>();
      private final ArrayDeque<double[]> open = new ArrayDeque<>();

      Walk(JsonObject sites) {
         for (Entry<String, JsonElement> e : sites.entrySet()) {
            JsonObject site = e.getValue().getAsJsonObject();
            BlockPos at = new BlockPos(site.get("x").getAsInt(), site.get("y").getAsInt(), site.get("z").getAsInt());
            this.goals.put(e.getKey(), at);
         }

         this.goals
            .put("bandit_camp.lookout", HagePreludeSitesScenario.pos(sites.getAsJsonObject("bandit_camp").getAsJsonObject("anchors").getAsJsonArray("lookout")));
         this.goals.put("yard.log_drop", HagePreludeSitesScenario.pos(sites.getAsJsonObject("yard").getAsJsonObject("anchors").getAsJsonArray("log_drop")));
         this.push(0, 73.0, 3);
      }

      private static boolean inside(int x, int z) {
         return x >= -600 && x <= 280 && z >= -250 && z <= 210 || x > 280 && x <= 775 && z >= 10 && z <= 100;
      }

      private void push(int x, double y, int z) {
         if (inside(x, z) && this.seen.add(BlockPos.asLong(x, (int)Math.round(y * 2.0), z))) {
            this.open.add(new double[]{x, y, z});
            this.goals.forEach((id, p) -> {
               if (Math.abs(p.getX() - x) <= 1 && Math.abs(p.getZ() - z) <= 1 && Math.abs(p.getY() - y) <= 1.1) {
                  this.reached.add(id);
               }
            });
         }
      }

      boolean step(ServerLevel level, long millis) {
         long end = System.nanoTime() + millis * 1000000L;

         while (!this.open.isEmpty() && this.reached.size() < this.goals.size()) {
            if (System.nanoTime() > end) {
               return false;
            }

            double[] at = this.open.poll();
            int x = (int)at[0];
            int z = (int)at[2];
            double y = at[1];

            for (Direction d : Plane.HORIZONTAL) {
               int nx = x + d.getStepX();
               int nz = z + d.getStepZ();
               if (inside(nx, nz)) {
                  double top = surface(level, nx, nz, y + 1.01, y - 3.0);
                  if (!Double.isNaN(top) && fits(level, nx, nz, top) && (top <= y + 0.6 || fits(level, x, z, top))) {
                     this.push(nx, top, nz);
                  }

                  BlockPos beside = BlockPos.containing(nx, y, nz);
                  if (climbs(level, beside)) {
                     this.push(nx, Math.floor(y), nz);
                  }
               }
            }

            for (int dy : new int[]{-1, 1}) {
               BlockPos next = BlockPos.containing(x, y + dy, z);
               if ((climbs(level, next) || dy > 0 && climbs(level, next.below())) && fits(level, x, z, next.getY())) {
                  this.push(x, next.getY(), z);
               }
            }

            BlockPos under = BlockPos.containing(x, y - 0.1, z);
            if (passable(level.getBlockState(under)) && climbs(level, under.below())) {
               this.push(x, under.getY() - 1, z);
            }
         }

         return true;
      }

      private static boolean climbs(Level level, BlockPos pos) {
         return level.getBlockState(pos).is(BlockTags.CLIMBABLE);
      }

      private static boolean passable(BlockState state) {
         return state.getBlock() instanceof FenceGateBlock
            || state.getBlock() instanceof DoorBlock
            || state.getBlock() instanceof CloverWideDoorBlock
            || state.getBlock() instanceof TrapDoorBlock;
      }

      static double surface(Level level, int x, int z, double high, double low) {
         for (int y = (int)Math.floor(high); y >= Math.floor(low) - 1.0; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof FenceGateBlock) && !(state.getBlock() instanceof DoorBlock) && !(state.getBlock() instanceof CloverWideDoorBlock)
               )
             {
               VoxelShape shape = state.getCollisionShape(level, pos);
               double top = shape.isEmpty() ? Double.NaN : y + shape.max(Axis.Y, 0.5, 0.5);
               if (!Double.isNaN(top) && top <= high && top >= low) {
                  return top;
               }

               if (!Double.isNaN(top) && top > high) {
                  return Double.NaN;
               }
            }
         }

         return Double.NaN;
      }

      static boolean fits(Level level, int x, int z, double y) {
         AABB body = new AABB(x + 0.2, y + 0.01, z + 0.2, x + 0.8, y + 1.8, z + 0.8);

         for (BlockPos pos : BlockPos.betweenClosed(x, (int)Math.floor(y) - 1, z, x, (int)Math.floor(y + 1.8), z)) {
            BlockState state = level.getBlockState(pos);
            if (!passable(state)) {
               for (AABB box : state.getCollisionShape(level, pos).toAabbs()) {
                  if (box.move(pos).intersects(body)) {
                     return false;
                  }
               }
            }
         }

         return true;
      }
   }
}
