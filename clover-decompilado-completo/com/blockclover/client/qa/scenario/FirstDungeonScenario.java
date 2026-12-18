package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.world.CloverDungeonActorLight;
import com.blockclover.client.world.CloverDungeonAmbient;
import com.blockclover.registry.CloverTreasuryScrollBlock;
import com.blockclover.worldgen.CloverFirstDungeon;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class FirstDungeonScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private CameraType camera;
   private int distance;
   private int fov;
   private boolean hidden;
   private Vec3 position;
   private ResourceKey<Level> origin;
   private GameType mode;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "First Dungeon at the Kiten frontier, from the ruin to the treasury and back";
   }

   @Override
   public long timeoutSeconds() {
      return 1200L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      double[][] route;
      try (InputStreamReader reader = new InputStreamReader(
            Objects.requireNonNull(this.getClass().getResourceAsStream("/data/blockclover/qa/first_dungeon_route.json")), StandardCharsets.UTF_8
         )) {
         route = (double[][])new Gson().fromJson(reader, double[][].class);
      } catch (IOException var11) {
         throw new UncheckedIOException(var11);
      }

      script.action("save_view", GAME, 0.0F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         this.distance = (Integer)mc.options.renderDistance().get();
         this.fov = (Integer)mc.options.fov().get();
         this.hidden = mc.gui.hud.isHidden();
         HageQa.onServer(mc, p -> {
            this.position = p.position();
            this.origin = p.level().dimension();
            this.mode = p.gameMode();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.renderDistance().set(16);
         mc.options.broadcastOptions();
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }
      });
      view(script, "frontier", point(45.5, 2.62, 178.5), point(53.0, 19.0, 128.0), 70);
      script.capture("frontier_ruin", GAME, 1.0F);
      script.check(
         "interior_actor_light_bounds",
         GAME,
         0.0F,
         mc -> {
            BlockPos outside = CloverFirstDungeon.block(45, 3, 177);
            BlockPos gate = CloverFirstDungeon.block(87, -51, 253);
            BlockPos treasury = CloverFirstDungeon.block(88, -51, 282);
            return CloverDungeonActorLight.at(outside, 0) == 0
               && CloverDungeonActorLight.at(gate, 0) != 0
               && CloverDungeonActorLight.at(treasury, 0) != 0
               && CloverDungeonActorLight.at(treasury, 15728880) == 15728880;
         }
      );
      script.action("existing_frontier_save", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         FirstDungeonMigrationQa.check(player.level(), s);
         return null;
      }));

      for (int start = 0; start < route.length; start += 24) {
         int first = start;
         int last = Math.min(start + 24, route.length);
         double[] middle = route[(first + last) / 2];
         Vec3 feet = point(middle[0] + 0.5, middle[1], middle[2] + 0.5);
         String id = "route_" + start;
         script.action("travel_" + id, GAME, 0.0F, (mc, s) -> HageQa.teleport(mc, feet.x, feet.y, feet.z, 0.0F, 0.0F, GameType.SPECTATOR));
         script.waitFor("load_" + id, GAME, 0.0F, 120.0F, mc -> {
            if (mc.player != null && mc.level != null && !(mc.player.position().distanceToSqr(feet) > 4.0)) {
               for (int i = first; i < last; i++) {
                  BlockPos pos = BlockPos.containing(point(route[i][0] + 0.5, route[i][1], route[i][2] + 0.5));
                  if (!mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                     return false;
                  }
               }

               return true;
            } else {
               return false;
            }
         });
         script.action("walk_" + id, GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
            List<BlockPos> obstructions = new ArrayList<>();

            for (int i = first; i < last; i++) {
               double[] p = route[i];
               Vec3 cell = point(p[0] + 0.5, p[1], p[2] + 0.5);
               if (!walkable(player.level(), cell)) {
                  obstructions.add(BlockPos.containing(cell));
               }
            }

            HageQa.result(s, id, obstructions.isEmpty(), "Checked " + (last - first) + " authored footfalls, blocked " + obstructions);
            return null;
         }));
      }

      view(script, "labyrinth", point(52.5, -27.38, 60.5), point(100.0, -30.0, 42.0), 88);
      script.capture("labyrinth_currents", GAME, 1.0F);
      view(script, "water_hall", point(87.9, -50.38, 100.6), point(87.5, -42.0, 256.0), 84);
      script.waitFor(
         "distant_gate_loaded",
         GAME,
         0.0F,
         40.0F,
         mc -> {
            BlockPos gate = CloverFirstDungeon.block(87, -32, 255);
            return mc.level != null
               && mc.level.getChunkSource().hasChunk(gate.getX() >> 4, gate.getZ() >> 4)
               && !mc.level.getBlockState(gate).isAir()
               && mc.levelRenderer.hasRenderedAllSections();
         }
      );
      script.action("hold_water_frame", GAME, 0.0F, (mc, s) -> CloverDungeonAmbient.setQaClock(8.0));
      script.capture("water_hall", GAME, 1.0F);
      script.action("advance_water_frame", GAME, 0.0F, (mc, s) -> CloverDungeonAmbient.setQaClock(12.0));
      script.capture("water_hall_later", GAME, 1.0F);
      script.action("resume_clock", GAME, 0.0F, (mc, s) -> CloverDungeonAmbient.setQaClock(-1.0));
      script.action("short_view_distance", GAME, 0.0F, (mc, s) -> {
         mc.options.renderDistance().set(8);
         mc.options.broadcastOptions();
      });
      script.waitFor("short_view_ready", GAME, 0.0F, 90.0F, HageQa.settled(point(87.9, -50.38, 100.6).x, point(87.9, -50.38, 100.6).z, 2));
      script.capture("water_hall_short_distance", GAME, 1.0F);
      script.action("restore_long_view", GAME, 0.0F, (mc, s) -> {
         mc.options.renderDistance().set(16);
         mc.options.broadcastOptions();
      });
      view(script, "water_gate", point(88.0, -50.38, 225.7), point(88.0, -35.6, 256.0), 71);
      script.waitFor("water_and_air", GAME, 0.0F, 25.0F, mc -> {
         CloverDungeonAmbient.Stats draws = CloverDungeonAmbient.stats();
         return draws.lastWaterQuads() > 0 && draws.lastMotes() > 0;
      });
      script.capture("water_gate", GAME, 1.0F);
      script.check("player_lit_in_water_hall", GAME, 0.0F, mc -> mc.getEntityRenderDispatcher().getPackedLightCoords(mc.player, 1.0F) != 0);
      view(script, "gate_crown", point(87.65, -50.38, 234.8), point(87.8, -29.0, 255.0), 83);
      script.capture("gate_crown", GAME, 1.0F);
      crossGate(script, false);
      view(script, "treasury", point(88.0, -50.38, 260.6), point(88.0, -51.15, 282.6), 79);
      script.waitFor("native_treasury_effects", GAME, 0.0F, 25.0F, mc -> {
         CloverDungeonAmbient.Stats draws = CloverDungeonAmbient.stats();
         return draws.lastGlints() > 0 && draws.lastHaloSlices() > 0;
      });
      script.capture("treasury", GAME, 1.0F);
      view(script, "coin_bank", point(76.4, -50.38, 282.62), point(73.25, -51.63, 283.2), 58);
      script.capture("coin_bank", GAME, 1.0F);
      script.action(
         "arena_clearance",
         GAME,
         0.0F,
         (mc, s) -> HageQa.onServer(
            mc,
            player -> {
               ServerLevel level = player.level();
               int clear = 0;

               for (int u = 75; u <= 100; u++) {
                  for (int v = 278; v <= 311; v++) {
                     BlockPos feetx = CloverFirstDungeon.block(u, -52, v);
                     if (level.isLoaded(feetx)
                        && !level.getBlockState(feetx.below()).isAir()
                        && level.noCollision(null, new AABB(feetx).expandTowards(0.0, 37.99, 0.0))) {
                        clear++;
                     }
                  }
               }

               HageQa.result(s, "treasury_floor", clear == 884, clear + "/884 clear fighting columns");
               return null;
            }
         )
      );
      BlockPos scroll = CloverTreasuryScrollBlock.standBase().above();
      view(script, "scroll", point(88.5, -50.38, 320.86), point(88.5, -50.72, 322.5), 62);
      script.check("native_rolled_scroll", GAME, 0.0F, mc -> section(mc.level, scroll, 1));
      script.capture("rolled_scroll", GAME, 1.0F);
      use(script, "unroll", scroll);
      script.waitFor("inscription", GAME, 0.0F, 12.0F, mc -> section(mc.level, scroll, 2));
      script.capture("open_scroll", GAME, 1.0F);
      use(script, "reroll", scroll);
      script.waitFor("rolled_again", GAME, 0.0F, 12.0F, mc -> section(mc.level, scroll, 1));
      crossGate(script, true);
      script.action(
         "restore_view",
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
            if (!this.hidden) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.done(GAME, 1.0F);
   }

   private static Vec3 point(double u, double y, double v) {
      return CloverFirstDungeon.point(u, y, v);
   }

   private static boolean walkable(ServerLevel level, Vec3 cell) {
      BlockHitResult hit = level.clip(new ClipContext(cell.add(0.0, 1.06, 0.0), cell.add(0.0, -1.1, 0.0), Block.COLLIDER, Fluid.NONE, CollisionContext.empty()));
      if (hit.getType() != Type.BLOCK) {
         return false;
      } else {
         double y = hit.getLocation().y + 0.001;
         return level.noCollision(null, new AABB(cell.x - 0.29, y, cell.z - 0.29, cell.x + 0.29, y + 1.8, cell.z + 0.29));
      }
   }

   private static boolean section(Level level, BlockPos pos, int expected) {
      BlockState state = level.getBlockState(pos);
      return state.getBlock() instanceof CloverTreasuryScrollBlock && (Integer)state.getValue(CloverTreasuryScrollBlock.SECTION) == expected;
   }

   private static void view(ClientAudit.Script script, String id, Vec3 eye, Vec3 target, int fov) {
      script.action(
         "go_" + id,
         GAME,
         0.0F,
         (mc, s) -> {
            Vec3 direction = target.subtract(eye);
            mc.options.fov().set(fov);
            HageQa.teleport(
               mc,
               eye.x,
               eye.y - 1.62,
               eye.z,
               (float)Math.toDegrees(Math.atan2(-direction.x, direction.z)),
               (float)(-Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance()))),
               GameType.ADVENTURE
            );
         }
      );
      script.waitFor("loaded_" + id, GAME, 0.0F, 140.0F, HageQa.settled(eye.x, eye.z, 2));
   }

   private static void use(ClientAudit.Script script, String name, BlockPos target) {
      script.action("use_" + name, GAME, 0.0F, (mc, s) -> {
         HitResult hit = mc.player.pick(4.5, 1.0F, false);
         boolean reached = hit instanceof BlockHitResult block && hit.getType() == Type.BLOCK && block.getBlockPos().equals(target);
         HageQa.result(s, name + "_aim", reached, "Target " + target + "; picked " + hit.getLocation());
         if (reached) {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult)hit);
         }
      });
   }

   private static void crossGate(ClientAudit.Script script, boolean returning) {
      BlockPos from = returning ? CloverFirstDungeon.GATE_INSIDE : CloverFirstDungeon.GATE_OUTSIDE;
      BlockPos to = returning ? CloverFirstDungeon.GATE_OUTSIDE : CloverFirstDungeon.GATE_INSIDE;
      BlockPos target = CloverFirstDungeon.block(87, -51, returning ? 258 : 255);
      String id = returning ? "exit_gate" : "enter_gate";
      view(script, id, Vec3.atBottomCenterOf(from).add(0.0, 1.62, 0.0), Vec3.atCenterOf(target), 75);
      use(script, id, target);
      script.waitFor("crossed_" + id, GAME, 0.0F, 15.0F, mc -> mc.player.position().distanceToSqr(Vec3.atBottomCenterOf(to)) < 1.0);
   }
}
