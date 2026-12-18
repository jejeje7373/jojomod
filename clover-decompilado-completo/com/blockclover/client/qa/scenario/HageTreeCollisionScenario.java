package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.registry.CloverBlocks;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class HageTreeCollisionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final List<HageTreeCollisionScenario.Walk> LIPS = List.of(
      new HageTreeCollisionScenario.Walk("spruce", "hage_spruce_crown", new BlockPos(130, 109, -75), new Vec3(131.3125, 111.0, -74.8125), 0.0, 0.125, 2),
      new HageTreeCollisionScenario.Walk("village_oak", "hage_oak_crown", new BlockPos(23, 79, 37), new Vec3(23.75, 81.25, 38.4375), 0.0, 0.125, 1),
      new HageTreeCollisionScenario.Walk("woodland_oak", "hage_oak_crown", new BlockPos(807, 122, 15), new Vec3(808.4375, 124.0, 15.0625), -0.125, 0.0, 1),
      new HageTreeCollisionScenario.Walk("copperwood", "copperwood_foliage", new BlockPos(1351, 108, 96), new Vec3(1350.3125, 109.875, 96.8125), 0.125, 0.0, 1),
      new HageTreeCollisionScenario.Walk(
         "copperwood_shelter", "copperwood_foliage", new BlockPos(1372, 111, 47), new Vec3(1372.6875, 113.875, 47.1875), -0.125, 0.0, 1
      )
   );
   private static final List<HageTreeCollisionScenario.Walk> GROUND = List.of(
      new HageTreeCollisionScenario.Walk("low_spruce", "hage_spruce_crown", new BlockPos(40, 111, -269), new Vec3(40.75, 110.0, -271.0), 0.0, 0.125, 32),
      new HageTreeCollisionScenario.Walk("coppice", "hage_oak_crown", new BlockPos(928, 84, 28), new Vec3(925.5, 83.0, 28.5), 0.125, 0.0, 48),
      new HageTreeCollisionScenario.Walk("snag", "pass_deadwood", new BlockPos(1387, 109, 145), new Vec3(1388.0, 108.0, 143.5), 0.0, 0.125, 28),
      new HageTreeCollisionScenario.Walk("birch", "hage_birch_wood", new BlockPos(-19, 74, -58), new Vec3(-20.5, 74.0, -57.0), 0.125, 0.0, 32)
   );

   @Override
   public String description() {
      return "Walk out of five Hage crown pockets, brush low branches, land on leaves and stop at a birch trunk";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world_ready", GAME, 0.0F, 30.0F, mc -> mc.getSingleplayerServer() != null && mc.player.tickCount >= 5);

      for (HageTreeCollisionScenario.Walk walk : LIPS) {
         checkWalk(script, walk, true);
      }

      for (HageTreeCollisionScenario.Walk walk : GROUND) {
         checkWalk(script, walk, false);
      }

      script.done(GAME, 0.0F);
   }

   private static void checkWalk(ClientAudit.Script script, HageTreeCollisionScenario.Walk walk, boolean canopy) {
      script.action("walk_" + walk.name, GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, player -> {
         ServerLevel level = HageQa.hage(player);
         BlockPos pos = walk.witness;

         for (int dx : new int[]{-6, 6}) {
            for (int dz : new int[]{-6, 6}) {
               level.getChunk(pos.getX() + dx >> 4, pos.getZ() + dz >> 4);
            }
         }

         BlockState state = level.getBlockState(pos);
         if (!state.is((Block)CloverBlocks.BY_ID.get(walk.block).get())) {
            audit.fail(walk.name + " expected " + walk.block + " at " + pos + " found " + state);
            return null;
         } else {
            FakePlayer bot = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "TreeWalker"));
            bot.getAbilities().invulnerable = true;

            for (double scale : new double[]{1.0, 0.9}) {
               bot.getAttribute(Attributes.SCALE).setBaseValue(scale);
               bot.refreshDimensions();
               if (Math.abs(bot.getBbWidth() - 0.6 * scale) > 0.001) {
                  audit.fail("Incorrect walker width " + bot.getBbWidth());
               }

               if (canopy) {
                  escape(audit, level, bot, walk);
               } else {
                  brush(audit, bot, walk);
               }
            }

            return null;
         }
      }));
   }

   private static void start(FakePlayer bot, Vec3 feet) {
      bot.snapTo(feet.x, feet.y, feet.z, 0.0F, 0.0F);
      bot.setDeltaMovement(Vec3.ZERO);
      bot.resetFallDistance();
      bot.setOnGround(true);
   }

   private static void walk(FakePlayer bot, double dx, double dz, int ticks) {
      double vy = -0.0784;

      for (int tick = 0; tick < ticks; tick++) {
         bot.move(MoverType.SELF, new Vec3(dx, vy, dz));
         vy = ((bot.verticalCollision ? 0.0 : vy) - 0.08) * 0.98;
      }
   }

   private static void escape(ClientAudit.Script audit, ServerLevel level, FakePlayer bot, HageTreeCollisionScenario.Walk w) {
      BlockState state = level.getBlockState(w.witness);
      Vec3 top = Vec3.atBottomCenterOf(w.witness.above());
      start(bot, top.add(0.0, 0.25, 0.0));
      walk(bot, 0.0, 0.0, 5);
      if (Math.abs(bot.getY() - top.y) > 0.001) {
         audit.fail(w.name + " lost canopy footing at " + top);
      }

      CollisionContext movement = CollisionContext.of(bot);
      CollisionContext inside = CollisionContext.withPosition(bot, top.y - 0.5);
      if (!state.getCollisionShape(level, w.witness, inside).isEmpty()
         || !Shapes.equal(state.getShape(level, w.witness), state.getVisualShape(level, w.witness, movement))) {
         audit.fail(w.name + " player inside crown blocked or visual shape lost");
      }

      start(bot, w.start);
      walk(bot, w.dx, w.dz, w.ticks);
      walk(bot, 0.0, 0.0, 24);
      Vec3 landed = bot.position();
      if (!bot.onGround()) {
         audit.fail(w.name + " did not land at " + landed);
      }

      int exits = 0;

      for (int i = 0; i < 8; i++) {
         start(bot, landed);
         double a = i * Math.PI / 4.0;
         walk(bot, 0.18 * Math.cos(a), 0.18 * Math.sin(a), 20);
         if (bot.position().subtract(landed).horizontalDistance() >= 1.5) {
            exits++;
         } else {
            audit.log(w.name + " short heading " + i + " ended at " + bot.position());
         }
      }

      audit.log(w.name + " width=" + bot.getBbWidth() + " landing=" + landed + " exits=" + exits + "/8");
      if (exits < 2) {
         audit.fail(w.name + " stuck at " + landed);
      }
   }

   private static void brush(ClientAudit.Script audit, FakePlayer bot, HageTreeCollisionScenario.Walk w) {
      start(bot, w.start);
      walk(bot, w.dx, w.dz, w.ticks);
      double distance = bot.position().subtract(w.start).horizontalDistance();
      audit.log(w.name + " width=" + bot.getBbWidth() + " walked=" + distance);
      if (distance < w.ticks * 0.125 - 0.01 || Math.abs(bot.getY() - w.start.y) > 0.01) {
         audit.fail(w.name + " obstructed at " + bot.position());
      }

      if (w.name.equals("birch")) {
         start(bot, w.start.add(0.0, 0.0, -0.5));
         walk(bot, 0.125, 0.0, 32);
         if (Math.abs(bot.getX() + 18.5 + 0.1875 + bot.getBbWidth() / 2.0F) > 0.001) {
            audit.fail("Birch trunk no longer stops the walker at its core " + bot.position());
         }
      }
   }

   private record Walk(String name, String block, BlockPos witness, Vec3 start, double dx, double dz, int ticks) {
   }
}
