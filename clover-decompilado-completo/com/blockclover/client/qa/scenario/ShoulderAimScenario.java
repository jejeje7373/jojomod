package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.camera.CloverFollowCamera;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.magic.CloverCastService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class ShoulderAimScenario implements ClientQaScenario {
   private static final ShoulderAimScenario.Case[] CASES = new ShoulderAimScenario.Case[]{
      new ShoulderAimScenario.Case("right_12", false, new int[]{-1, 1, 12}, new int[0][], false),
      new ShoulderAimScenario.Case("right_4", false, new int[]{-1, 1, 4}, new int[0][], false),
      new ShoulderAimScenario.Case("right_30", false, new int[]{-2, 2, 30}, new int[0][], false),
      new ShoulderAimScenario.Case("left_12", true, new int[]{1, 1, 12}, new int[0][], false),
      new ShoulderAimScenario.Case("walled", false, new int[]{0, 1, 10}, wall(), true),
      new ShoulderAimScenario.Case("pillar", false, new int[]{-1, 1, 12}, new int[][]{{0, 1, 1}}, false)
   };
   private static final double MATCH = 0.1;
   private BlockPos base = BlockPos.ZERO;

   private static int[][] wall() {
      int[][] wall = new int[35][];
      int i = 0;

      for (int x = -3; x <= 3; x++) {
         for (int y = 0; y < 5; y++) {
            wall[i++] = new int[]{x, y, -2};
         }
      }

      return wall;
   }

   @Override
   public String description() {
      return "Shoulder camera: the crosshair point matches the server's resolved cast point (both shoulders, far, a wall, a pillar)";
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      int[] clear = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      script.command("flat_world", game, 0.2F, "execute in minecraft:overworld run tp @a 0.5 -60 0.5");
      script.waitFor("in_flat_world", game, 0.6F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      script.command("noon", game, 1.0F, "time set noon");
      script.command("normal_difficulty", game, 1.05F, "difficulty normal");
      script.action("back_view", game, 1.2F, (mc, s) -> {
         CloverClientConfig.saveFraming(CloverClientConfig.Framing.DEFAULTS);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.base = HageQa.onServer(mc, player -> player.blockPosition());
         s.log("base " + this.base.toShortString());
      });

      for (ShoulderAimScenario.Case c : CASES) {
         script.action(c.name() + "_setup", game, 0.5F, (mc, s) -> this.setup(mc, c));
         int[] streak = new int[]{0};
         script.waitFor(c.name() + "_aimed", game, 0.5F, 6.0F, mc -> aimAt(mc, this.face(c), streak));
         script.action(c.name() + "_measure", game, 0.6F, (mc, s) -> this.measure(mc, s, c));
         script.capture(c.name(), game, 0.1F);
         if (c.swap()) {
            script.action(c.name() + "_swap_back", game, 0.2F, (mc, s) -> CloverClientConfig.swapShoulder());
         }
      }

      this.facing(script, game, 2.2);
      this.facing(script, game, 1.7);
      this.walkPast(script, game);
      this.door(script, game);
      this.blocks(script, game);
      this.glide(script, game);
      CombatCameraFlickScenario.addProbes(script, game, () -> this.base);
      MeleeRetargetScenario.addProbes(script, game, () -> this.base);
      script.done(game, 0.5F);
   }

   private void facing(ClientAudit.Script script, Class<?> game, double distance) {
      String name = "facing_" + (int)Math.round(distance * 10.0);
      ShoulderAimScenario.Case open = new ShoulderAimScenario.Case(name, false, new int[]{0, 1, 20}, new int[0][], false);
      int[] streak = new int[]{0};
      script.action(
         name + "_setup",
         game,
         0.5F,
         (mc, s) -> {
            this.setup(mc, open);
            ClientAudit.Script.runCommand(
               mc,
               String.format(
                  Locale.ROOT,
                  "summon minecraft:husk %.2f %d %.2f {NoAI:1b,Silent:1b,Rotation:[180f,0f]}",
                  this.base.getX() + 0.5,
                  this.base.getY(),
                  this.base.getZ() + 0.5 + distance
               )
            );
         }
      );
      script.waitFor(
         name + "_aimed",
         game,
         0.8F,
         6.0F,
         mc -> aimAt(mc, new Vec3(this.base.getX() + 0.5, this.base.getY() + 1.2, this.base.getZ() + 0.5 + distance), streak)
      );
      script.action(
         name + "_check",
         game,
         0.8F,
         (mc, s) -> {
            LocalPlayer p = mc.player;
            float server = HageQa.onServer(mc, sp -> sp.getYRot());
            float head = Mth.wrapDegrees(p.yHeadRot);
            float body = Mth.wrapDegrees(p.yBodyRot);
            float sent = Mth.wrapDegrees(server);
            float look = Mth.wrapDegrees(p.getYRot());
            HageQa.result(
               s,
               name,
               Math.abs(head) < 15.0F
                  && Math.abs(body) < 15.0F
                  && Math.abs(sent) < 15.0F
                  && Math.abs(look) > 25.0F
                  && Math.abs(Mth.wrapDegrees(mc.gameRenderer.mainCamera().yRot() - p.getYRot())) < 0.5F
                  && mc.hitResult instanceof EntityHitResult,
               String.format(
                  Locale.ROOT,
                  "off the husk: head %.1f body %.1f server %.1f, free look %.1f, pick %s",
                  head,
                  body,
                  sent,
                  look,
                  mc.hitResult == null ? null : mc.hitResult.getType()
               )
            );
         }
      );
      script.capture(name, game, 0.1F);
      script.command(name + "_clear", game, 0.2F, "kill @e[type=minecraft:husk]");
   }

   private void walkPast(ClientAudit.Script script, Class<?> game) {
      ShoulderAimScenario.Case open = new ShoulderAimScenario.Case("past", false, new int[]{0, 1, 20}, new int[0][], false);
      int[] streak = new int[]{0};
      script.action(
         "past_setup",
         game,
         0.5F,
         (mc, s) -> {
            this.setup(mc, open);
            ClientAudit.Script.runCommand(
               mc,
               String.format(
                  Locale.ROOT, "summon minecraft:husk %.2f %d %.2f {NoAI:1b,Silent:1b}", this.base.getX() + 0.5, this.base.getY(), this.base.getZ() + 2.7
               )
            );
         }
      );
      script.waitFor("past_aimed", game, 0.8F, 6.0F, mc -> aimAt(mc, new Vec3(this.base.getX() + 0.5, this.base.getY() + 1.2, this.base.getZ() + 2.7), streak));
      script.action("past_walk", game, 0.5F, (mc, s) -> mc.options.keyUp.setDown(true));
      script.waitFor("past_passed", game, 0.0F, 4.0F, mc -> this.depth(mc) < -0.6);
      script.action("past_moving", game, 0.0F, (mc, s) -> {
         this.pastResult(mc, s, "past_moving", true);
         mc.options.keyUp.setDown(false);
      });
      script.action("past_stopped", game, 0.6F, (mc, s) -> this.pastResult(mc, s, "past_stopped", true));
      script.capture("past_stopped", game, 0.1F);
      script.action("past_use", game, 0.9F, (mc, s) -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
      script.action(
         "past_use_aim",
         game,
         1.7F,
         (mc, s) -> {
            float off = Mth.wrapDegrees(HageQa.onServer(mc, sp -> sp.getYRot()) - CloverShoulderAim.serverYRot(mc.player));
            boolean point = HageQa.onServer(mc, sp -> CloverAimServer.aimPoint(sp) != null);
            HageQa.result(
               s, "past_use_aim", Math.abs(off) < 1.0F && point, String.format(Locale.ROOT, "server yaw %.2f off the crosshair aim, aim point %s", off, point)
            );
         }
      );
      script.action("past_turn", game, 4.5F, (mc, s) -> mc.player.setYRot(mc.player.getYRot() - 70.0F));
      script.action("past_released", game, 5.5F, (mc, s) -> this.pastResult(mc, s, "past_released", false));
      script.command("past_clear", game, 5.7F, "kill @e[type=minecraft:husk]");
      script.waitFor("past_done", game, 5.8F, 2.0F, mc -> true);
   }

   private void door(ClientAudit.Script script, Class<?> game) {
      ShoulderAimScenario.Case open = new ShoulderAimScenario.Case("door", false, new int[]{0, 1, 20}, new int[0][], false);
      int[] streak = new int[]{0};
      script.action(
         "door_setup",
         game,
         0.5F,
         (mc, s) -> {
            this.setup(mc, open);
            ClientAudit.Script.runCommand(
               mc,
               String.format(
                  Locale.ROOT,
                  "summon minecraft:husk %.2f %d %.2f {NoAI:1b,Silent:1b,IsBaby:1b}",
                  this.base.getX() + 0.5,
                  this.base.getY(),
                  this.base.getZ() + 2.4
               )
            );
         }
      );
      script.waitFor(
         "door_on_body", game, 0.9F, 6.0F, mc -> aimAt(mc, new Vec3(this.base.getX() + 0.5, this.base.getY() + 0.5, this.base.getZ() + 2.4), streak)
      );
      script.action("door_past", game, 0.6F, (mc, s) -> {
         mc.player.setYRot(mc.player.getYRot() - 28.0F);
         mc.player.setXRot(mc.player.getXRot() - 14.0F);
      });
      script.action(
         "door_check",
         game,
         1.6F,
         (mc, s) -> {
            Vec3 target = CloverShoulderAim.target(mc.player, 1.0F);
            float want = target == null ? Float.NaN : CloverAimMath.rotation(target.subtract(mc.player.getEyePosition()))[0];
            float head = Mth.wrapDegrees(mc.player.yHeadRot - want);
            float server = Mth.wrapDegrees(HageQa.onServer(mc, sp -> sp.getYRot()) - want);
            HageQa.result(
               s,
               "door",
               Math.abs(head) < 5.0F && Math.abs(server) < 5.0F && Math.abs(Mth.wrapDegrees(want)) > 10.0F,
               String.format(Locale.ROOT, "crosshair at %s: head %.1f, server %.1f off it; the husk is %.1f off it", target, head, server, -want)
            );
         }
      );
      script.capture("door", game, 1.7F);
      script.command("door_clear", game, 1.9F, "kill @e[type=minecraft:husk]");
      script.waitFor("door_done", game, 2.0F, 2.0F, mc -> true);
   }

   private void blocks(ClientAudit.Script script, Class<?> game) {
      ShoulderAimScenario.Case side = new ShoulderAimScenario.Case("tree_side", false, new int[]{1, 1, 2}, new int[][]{{1, 0, 2}}, false);
      Vec3[] at = new Vec3[]{Vec3.ZERO};
      int[] streak = new int[]{0};
      script.action("tree_side_setup", game, 0.5F, (mc, s) -> {
         this.setup(mc, side);
         at[0] = new Vec3(this.base.getX() + 1.2, this.base.getY() + 1.4, this.base.getZ() + 2.0);
      });
      script.waitFor("tree_side_aimed", game, 0.9F, 6.0F, mc -> aimAt(mc, at[0], streak));
      script.action("tree_side_check", game, 0.7F, (mc, s) -> {
         boolean picked = mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(this.base.offset(1, 1, 2));
         this.blockResult(mc, s, "tree_side", at[0], 45.0F);
         HageQa.result(s, "tree_side_pick", picked, "pick " + (mc.hitResult == null ? null : mc.hitResult.getLocation()));
      });
      script.capture("tree_side", game, 0.8F);
      ShoulderAimScenario.Case open = new ShoulderAimScenario.Case("tree_behind", false, new int[]{0, 1, 20}, new int[0][], false);
      script.action("tree_behind_setup", game, 1.0F, (mc, s) -> this.setup(mc, open));
      script.action("tree_behind_turn", game, 1.5F, (mc, s) -> mc.player.setYRot(5.0F));
      script.action("tree_behind_block", game, 2.0F, (mc, s) -> {
         Camera camera = mc.gameRenderer.mainCamera();
         Vec3 f = new Vec3(camera.forwardVector());
         Vec3 start = CloverAimMath.rayStart(camera.position(), f, mc.player.getEyePosition());
         at[0] = start.subtract(f.scale(1.0));
         HageQa.onServer(mc, p -> p.level().setBlockAndUpdate(BlockPos.containing(at[0]), Blocks.OAK_LOG.defaultBlockState()));
      });
      script.action("tree_behind_check", game, 3.2F, (mc, s) -> this.blockResult(mc, s, "tree_behind", at[0], 85.0F));
      script.capture("tree_behind", game, 3.3F);
      float[] most = new float[]{0.0F, 0.0F};
      script.action("wall_setup", game, 3.6F, (mc, s) -> {
         this.setup(mc, open);
         HageQa.onServer(mc, p -> {
            for (BlockPos pos : BlockPos.betweenClosed(this.base.offset(-2, 0, -3), this.base.offset(-2, 2, 14))) {
               p.level().setBlockAndUpdate(pos, pos.getZ() % 3 == 0 ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState());
            }

            return null;
         });
         mc.player.setXRot(0.0F);
      });
      script.action("wall_walk", game, 4.8F, (mc, s) -> {
         mc.player.setYRot(12.0F);
         mc.options.keyUp.setDown(true);
      });
      int[] n = new int[]{0};
      script.waitFor("wall_walked", game, 5.2F, 4.0F, mc -> {
         most[0] = Math.max(most[0], Math.abs(Mth.wrapDegrees(mc.player.yBodyRot - 12.0F)));
         most[1] = Math.max(most[1], Math.abs(Mth.wrapDegrees(mc.player.yHeadRot - mc.player.yHeadRotO)));
         return ++n[0] >= 20;
      });
      script.action(
         "wall_check",
         game,
         0.0F,
         (mc, s) -> {
            mc.options.keyUp.setDown(false);
            HageQa.result(
               s,
               "tree_wall_walk",
               most[0] < 52.0F && most[1] < 50.0F,
               String.format(Locale.ROOT, "body at most %.1f off the walk, head at most %.1f in a tick", most[0], most[1])
            );
         }
      );
      script.waitFor("tree_done", game, 0.5F, 2.0F, mc -> true);
   }

   private void blockResult(Minecraft mc, ClientAudit.Script s, String name, Vec3 at, float lookOff) {
      LocalPlayer p = mc.player;
      float want = CloverAimMath.rotation(at.subtract(p.getEyePosition()))[0];
      float head = Mth.wrapDegrees(p.yHeadRot - want);
      float body = Mth.wrapDegrees(p.yBodyRot - want);
      float look = Mth.wrapDegrees(p.getYRot() - want);
      HageQa.result(
         s,
         name,
         Math.abs(head) < 25.0F && Math.abs(body) < 25.0F && Math.abs(look) > lookOff,
         String.format(Locale.ROOT, "off the block: head %.1f body %.1f, free look %.1f", head, body, look)
      );
   }

   private double depth(Minecraft mc) {
      Vec3 to = new Vec3(this.base.getX() + 0.5, 0.0, this.base.getZ() + 2.7).subtract(mc.player.getX(), 0.0, mc.player.getZ());
      double yaw = Math.toRadians(mc.player.getYRot());
      return to.x * -Math.sin(yaw) + to.z * Math.cos(yaw);
   }

   private void pastResult(Minecraft mc, ClientAudit.Script s, String name, boolean faced) throws Exception {
      LocalPlayer p = mc.player;
      float want = CloverAimMath.rotation(new Vec3(this.base.getX() + 0.5, 0.0, this.base.getZ() + 2.7).subtract(p.getX(), 0.0, p.getZ()))[0];
      float server = HageQa.onServer(mc, sp -> sp.getYRot());
      float head = Mth.wrapDegrees(p.yHeadRot - want);
      float body = Mth.wrapDegrees(p.yBodyRot - want);
      float sent = Mth.wrapDegrees(server - want);
      float look = Mth.wrapDegrees(p.getYRot() - want);
      boolean on = Math.abs(head) < 30.0F && Math.abs(body) < 35.0F && Math.abs(sent) < 30.0F;
      HageQa.result(
         s,
         name,
         faced ? on && Math.abs(look) > 95.0F : Math.abs(head) > 60.0F && Math.abs(sent) > 60.0F,
         String.format(Locale.ROOT, "off the husk: head %.1f body %.1f server %.1f, free look %.1f, depth %.2f", head, body, sent, look, this.depth(mc))
      );
   }

   private void glide(ClientAudit.Script script, Class<?> game) {
      ShoulderAimScenario.Case open = new ShoulderAimScenario.Case("glide", false, new int[]{0, 1, 10}, new int[0][], false);
      List<Double> trace = new ArrayList<>();
      script.action("glide_setup", game, 0.5F, (mc, s) -> this.setup(mc, open));
      int[] streak = new int[]{0};
      script.waitFor("glide_aimed", game, 0.5F, 6.0F, mc -> aimAt(mc, this.face(open), streak));
      script.action("glide_wall", game, 0.8F, (mc, s) -> {
         trace.clear();
         trace.add(CloverFollowCamera.state()[0]);
         HageQa.onServer(mc, player -> {
            for (int[] b : wall()) {
               player.level().setBlockAndUpdate(this.base.offset(b[0], b[1], b[2]), Blocks.STONE.defaultBlockState());
            }

            return null;
         });
      });
      script.waitFor("glide_trace", game, 0.0F, 4.0F, mc -> {
         trace.add(CloverFollowCamera.state()[0]);
         return trace.size() >= 40;
      });
      script.action("glide_check", game, 0.0F, (mc, s) -> {
         double from = trace.getFirst();
         double to = trace.getLast();
         int ticks = 0;

         while (ticks < trace.size() && Math.abs(trace.get(ticks) - to) > 0.1 * Math.abs(from - to)) {
            ticks++;
         }

         s.log("glide boom trace " + trace);
         HageQa.result(s, "glide_pulled_in", from > 0.95 && to < 0.9, String.format(Locale.ROOT, "boom %.3f -> %.3f", from, to));
         long between = trace.stream().filter(t -> t < from - 0.05 && t > to + 0.05).count();
         HageQa.result(s, "glide_eased", ticks >= 3 && between >= 1L, "90% of the move took " + ticks + " ticks, " + between + " samples in between");
      });
      script.capture("glide", game, 0.1F);
      double[] held = new double[]{0.0};
      script.action("glide_wall_gone", game, 0.1F, (mc, s) -> HageQa.onServer(mc, player -> {
         for (int[] b : wall()) {
            player.level().setBlockAndUpdate(this.base.offset(b[0], b[1], b[2]), Blocks.AIR.defaultBlockState());
         }

         return null;
      }));
      script.action("glide_hold", game, 0.2F, (mc, s) -> held[0] = CloverFollowCamera.state()[0]);
      script.check("glide_back_out", game, 1.6F, mc -> {
         double back = CloverFollowCamera.state()[0];
         script.log(String.format(Locale.ROOT, "glide hold %.3f, then %.3f", held[0], back));
         return held[0] < 0.6 && back > 0.95;
      });
      double[] thin = new double[]{0.0, 1.0};
      script.action("thin_post", game, 0.3F, (mc, s) -> {
         Vec3 eye = mc.player.getEyePosition();
         BlockPos post = BlockPos.containing(eye.lerp(mc.gameRenderer.mainCamera().position(), 0.5));
         HageQa.onServer(mc, player -> player.level().setBlockAndUpdate(post, Blocks.OAK_FENCE.defaultBlockState()));
         s.log("thin post at " + post.toShortString());
      });
      script.check(
         "thin_post_on_line",
         game,
         0.5F,
         mc -> {
            BlockHitResult hit = mc.level
               .clip(new ClipContext(mc.player.getEyePosition(), mc.gameRenderer.mainCamera().position(), Block.VISUAL, Fluid.NONE, mc.player));
            script.log("eye-to-camera ray hits " + hit.getType() + " at " + hit.getLocation());
            return hit.getType() == Type.BLOCK;
         }
      );
      script.waitFor("thin_trace", game, 0.3F, 4.0F, mc -> {
         thin[0]++;
         thin[1] = Math.min(thin[1], CloverFollowCamera.state()[0]);
         return thin[0] >= 20.0;
      });
      script.action(
         "thin_check",
         game,
         0.0F,
         (mc, s) -> HageQa.result(
            s, "thin_post_ignored", thin[1] > 0.95, String.format(Locale.ROOT, "lowest boom fraction %.3f with the post in view", thin[1])
         )
      );
   }

   private Vec3 face(ShoulderAimScenario.Case c) {
      int[] t = c.target();
      return new Vec3(this.base.getX() + t[0] + 0.5, this.base.getY() + t[1] + 0.5, this.base.getZ() + t[2]);
   }

   private void setup(Minecraft mc, ShoulderAimScenario.Case c) throws Exception {
      if (c.swap()) {
         CloverClientConfig.swapShoulder();
      }

      HageQa.onServer(mc, player -> {
         ServerLevel level = player.level();

         for (BlockPos pos : BlockPos.betweenClosed(this.base.offset(-4, 0, -3), this.base.offset(4, 5, 32))) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
         }

         int[] t = c.target();
         level.setBlockAndUpdate(this.base.offset(t[0], t[1], t[2]), Blocks.STONE.defaultBlockState());

         for (int[] b : c.blocks()) {
            level.setBlockAndUpdate(this.base.offset(b[0], b[1], b[2]), Blocks.STONE.defaultBlockState());
         }

         player.setGameMode(GameType.CREATIVE);
         player.getAbilities().flying = false;
         return player.teleportTo(level, this.base.getX() + 0.5, this.base.getY(), this.base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
      });
   }

   static boolean aimAt(Minecraft mc, Vec3 point, int[] streak) {
      return aimAt(mc, point, streak, true);
   }

   static boolean aimAt(Minecraft mc, Vec3 point, int[] streak, boolean writeHead) {
      LocalPlayer player = mc.player;
      Camera camera = mc.gameRenderer.mainCamera();
      if (player != null && camera.isInitialized()) {
         float[] wanted = CloverAimMath.rotation(point.subtract(camera.position()));
         float tilt = CloverClientConfig.cameraTilt();
         float lo = -90.0F;
         float hi = 90.0F;

         for (int i = 0; i < 40; i++) {
            float mid = (lo + hi) * 0.5F;
            float orbitPitch = CloverCameraMath.cameraPitch(mid, tilt);
            if (CloverCameraMath.lensPitch(orbitPitch, CloverClientConfig.cameraHeight()) < wanted[1]) {
               lo = mid;
            } else {
               hi = mid;
            }
         }

         float pitch = (lo + hi) * 0.5F;
         double error = Math.abs(wanted[0] - player.getYRot()) + Math.abs(pitch - player.getXRot());
         player.setYRot(wanted[0]);
         player.setXRot(pitch);
         player.yRotO = wanted[0];
         player.xRotO = pitch;
         if (writeHead) {
            player.setYHeadRot(wanted[0]);
         }

         streak[0] = error < 0.02 ? streak[0] + 1 : 0;
         return streak[0] >= 10;
      } else {
         return false;
      }
   }

   private void measure(Minecraft mc, ClientAudit.Script s, ShoulderAimScenario.Case c) throws Exception {
      LocalPlayer player = mc.player;
      Vec3 crosshair = CloverShoulderAim.target(player, 1.0F);
      double[] camera = CloverFollowCamera.state();
      boolean owned = CloverFollowCamera.owns(mc.gameRenderer.mainCamera());
      s.log(
         String.format(Locale.ROOT, "%s camera t=%.3f slide=%.3f shift=%.3f lift=%.3f owned=%s", c.name(), camera[0], camera[1], camera[3], camera[4], owned)
      );
      HageQa.result(s, c.name() + "_active", crosshair != null && owned, "crosshair " + crosshair + ", owned " + owned);
      if (crosshair != null) {
         Vec3 face = this.face(c);
         HageQa.result(
            s,
            c.name() + "_on_target",
            crosshair.distanceTo(face) < 0.05,
            String.format(Locale.ROOT, "crosshair %.3f from the face centre", crosshair.distanceTo(face))
         );
         if (c.pulledIn()) {
            HageQa.result(s, c.name() + "_pulled_in", camera[0] < 0.9, String.format(Locale.ROOT, "boom fraction %.3f", camera[0]));
         }

         Vec3 cameraPos = mc.gameRenderer.mainCamera().position();
         Vec3 client = CloverShoulderAim.castTarget(player, 1.0F, 16.0);
         Vec3[] server = HageQa.onServer(
            mc, p -> new Vec3[]{CloverAimServer.aimPoint(p), CloverCastService.aim(p, p.level()), p.getLookAngle(), p.getEyePosition()}
         );
         double lookOff = Math.toDegrees(Math.acos(Math.min(1.0, server[2].dot(crosshair.subtract(server[3]).normalize()))));
         HageQa.result(s, c.name() + "_server_look", lookOff < 0.5, String.format(Locale.ROOT, "server look %.3f degrees off the crosshair", lookOff));
         HageQa.result(
            s,
            c.name() + "_server_point",
            server[0] != null && server[0].distanceTo(crosshair) < 0.1,
            "server aim point " + server[0] + " vs crosshair " + crosshair
         );
         double off = client == null ? Double.NaN : server[1].distanceTo(client);
         HageQa.result(
            s,
            c.name() + "_cast_matches_client",
            off < 0.1,
            String.format(Locale.ROOT, "server cast %s vs client cast target %s (%.3f)", server[1], client, off)
         );
         double screenOff = Math.toDegrees(Math.acos(Math.min(1.0, server[1].subtract(cameraPos).normalize().dot(crosshair.subtract(cameraPos).normalize()))));
         HageQa.result(
            s, c.name() + "_cast_under_crosshair", screenOff < 0.1, String.format(Locale.ROOT, "server cast %.4f degrees off the crosshair ray", screenOff)
         );
         double range = 16.0;
         double reach = crosshair.distanceTo(server[3]);
         boolean ok = reach <= range ? server[1].distanceTo(crosshair) < 0.1 : Math.abs(server[1].distanceTo(server[3]) - range) < 0.05;
         HageQa.result(
            s,
            c.name() + "_cast_reach",
            ok,
            String.format(Locale.ROOT, "crosshair %.2f from the eye, cast %.2f from the eye (range %.0f)", reach, server[1].distanceTo(server[3]), range)
         );
      }
   }

   private record Case(String name, boolean swap, int[] target, int[][] blocks, boolean pulledIn) {
   }
}
