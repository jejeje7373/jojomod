package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientSwordBrake;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.GreatswordTravel;
import com.blockclover.magic.CloverSwordBrake;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class UnrealSwordBrakingScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final List<BlockPos> glass = new ArrayList<>();
   private UnrealSwordScenario.SavedPlayer saved;
   private CameraType oldView;
   private UUID id;
   private Vec3 lane;
   private int wallZ;
   private volatile boolean prepared;
   private volatile UnrealSwordBrakingScenario.Trace trace;
   private final UnrealSwordBrakingScenario.PacketDelay jitter = new UnrealSwordBrakingScenario.PacketDelay();

   @Override
   public String description() {
      return "Carry and combat sprint stops move both physical players and the camera along the Unreal root curve";
   }

   private void clientSample(Post event) {
      UnrealSwordBrakingScenario.Trace t = this.trace;
      Minecraft mc = Minecraft.getInstance();
      if (t != null && mc.player != null) {
         int n = ClientSwordBrake.step(mc.player);
         if (n > 0 && n < t.client.length) {
            t.client[n] = mc.player.getZ();
         }
      }
   }

   private void serverSample(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      UnrealSwordBrakingScenario.Trace t = this.trace;
      if (t != null) {
         ServerPlayer p = event.getServer().getPlayerList().getPlayer(this.id);
         if (p != null) {
            int n = CloverSwordBrake.step(p);
            if (n > 0 && n < t.server.length && Double.isNaN(t.server[n])) {
               t.server[n] = p.getZ();
               t.serverSamples++;
            }

            t.serverEnd = p.getZ();
         }
      }
   }

   private void cameraSample(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
      UnrealSwordBrakingScenario.Trace t = this.trace;
      if (t != null) {
         t.cameraDistance = Math.max(t.cameraDistance, Minecraft.getInstance().gameRenderer.mainCamera().position().z - t.camera);
      }
   }

   private static void release(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keySprint.setDown(false);
   }

   private void prepare(ClientAudit.Script s, String tag) {
      s.action(tag + "_reset_lane", GAME, 0.12F, (mc, script) -> {
         this.trace = null;
         this.prepared = false;
         release(mc);
         mc.options.keyJump.setDown(false);
         mc.options.keyRight.setDown(false);
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(this.id);
            CloverSwordBrake.cancel(p);
            p.teleportTo(p.level(), this.lane.x, this.lane.y, this.lane.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            this.prepared = true;
         });
      });
      s.waitFor(
         tag + "_grounded_at_start", GAME, 0.15F, 6.0F, mc -> this.prepared && mc.player.onGround() && mc.player.position().distanceToSqr(this.lane) < 0.05
      );
      s.action(tag + "_sprint_forward", GAME, 0.0F, (mc, script) -> {
         mc.player.setYRot(0.0F);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.waitFor(
         tag + "_at_measured_speed",
         GAME,
         0.0F,
         5.0F,
         mc -> mc.player.isSprinting() && mc.player.getZ() - this.lane.z > 2.0 && mc.player.getZ() - mc.player.zo > 0.23
      );
   }

   private void letGo(ClientAudit.Script s, String tag) {
      s.action(tag + "_release_movement", GAME, 0.0F, (mc, script) -> {
         this.trace = new UnrealSwordBrakingScenario.Trace(mc);
         release(mc);
      });
      s.waitFor(tag + "_owner_braking", GAME, 0.0F, 2.0F, mc -> ClientSwordBrake.step(mc.player) > 0);
   }

   private static double expectedDistance(String clip, double seconds, double incoming) {
      Vector3f v = new Vector3f();
      double first = GreatswordTravel.at(clip, 0.05, v).z;
      return incoming * GreatswordTravel.at(clip, seconds, v).z / first;
   }

   private void coast(ClientAudit.Script s, String tag, boolean combat) {
      this.prepare(s, tag);
      this.letGo(s, tag);
      if (combat) {
         s.capture("combat_sprint_brake", GAME, 0.22F);
      }

      s.waitFor(
         tag + "_both_settle",
         GAME,
         0.0F,
         4.0F,
         mc -> this.trace.serverSamples >= 4 && ClientSwordBrake.step(mc.player) == 0 && CloverSwordBrake.startTick(mc.player) < 0L
      );
      s.check(
         tag + "_physics_camera_and_native_profile",
         GAME,
         0.18F,
         mc -> {
            UnrealSwordBrakingScenario.Trace t = this.trace;
            String stop = "ue_great_sword_s2_run_fast" + (combat ? "_combat" : "") + "_stop";
            double worst = 0.0;
            double serverError = 0.0;
            int samples = 0;

            for (int n = 1; n < t.client.length; n++) {
               double expected = t.initial + expectedDistance(stop, n / 20.0, t.speed);
               if (Double.isFinite(t.client[n])) {
                  samples++;
                  worst = Math.max(worst, Math.abs(t.client[n] - expected));
               }

               if (Double.isFinite(t.server[n])) {
                  serverError = Math.max(serverError, Math.abs(t.server[n] - expected));
               }
            }

            double feet = mc.player.getZ() - t.initial;
            double difference = Math.abs(t.serverEnd - mc.player.getZ());
            s.log(
               tag
                  + " incoming="
                  + t.speed
                  + ", feet="
                  + feet
                  + ", camera="
                  + t.cameraDistance
                  + ", server endpoint difference="
                  + difference
                  + ", worst native profile error owner/server="
                  + worst
                  + "/"
                  + serverError
                  + ", sample counts="
                  + samples
                  + "/"
                  + t.serverSamples
            );
            return samples >= 12
               && t.serverSamples >= 7
               && feet > 1.7
               && worst < 0.09
               && serverError < 0.11
               && difference < 0.025
               && t.cameraDistance > 1.6
               && Math.abs(t.cameraDistance - feet) < 0.38;
         }
      );
   }

   @Override
   public void build(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(this::clientSample);
      NeoForge.EVENT_BUS.addListener(this::serverSample);
      NeoForge.EVENT_BUS.addListener(this::cameraSample);
      s.action("equip_real_sword", GAME, 0.25F, (mc, script) -> {
         this.oldView = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.id = mc.player.getUUID();
         UnrealSwordScenario.equipAtQaSite(mc, old -> this.saved = old);
      });
      s.waitFor(
         "grounded_ready", GAME, 0.25F, 8.0F, mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround() && Math.abs(mc.player.getX() - 408.5) < 0.1
      );
      s.action("measure_starting_lane", GAME, 0.0F, (mc, script) -> this.lane = mc.player.position());
      this.coast(s, "carry", false);
      s.action(
         "batch_real_ordered_input_packets",
         GAME,
         0.0F,
         (mc, script) -> mc.getConnection().getConnection().channel().pipeline().addLast("blockclover_qa_brake_jitter", this.jitter)
      );
      this.coast(s, "carry_jitter", false);
      s.check("saw_multiple_ticks_in_same_network_delivery", GAME, 0.0F, mc -> {
         s.log("Largest jitter batch: " + this.jitter.largestBatch + " native input ticks");
         return this.jitter.largestBatch >= 2;
      });
      s.action(
         "restore_normal_connection", GAME, 0.0F, (mc, script) -> mc.getConnection().getConnection().channel().pipeline().remove("blockclover_qa_brake_jitter")
      );
      this.prepare(s, "tap");
      this.letGo(s, "tap");
      s.action("tap_use_while_coasting", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyUse.getKey()));
      s.waitFor(
         "tap_draws_while_physical_stop_continues",
         GAME,
         0.0F,
         3.0F,
         mc -> CloverUnrealSword.combatStance(mc.player) && ClientSwordBrake.step(mc.player) > 0 && CloverSwordBrake.startTick(mc.player) >= 0L
      );
      s.waitFor(
         "tap_reaches_original_carry_endpoint",
         GAME,
         0.0F,
         4.0F,
         mc -> ClientSwordBrake.step(mc.player) == 0
            && CloverSwordBrake.startTick(mc.player) < 0L
            && Math.abs(this.trace.serverEnd - mc.player.getZ()) < 0.025
            && Math.abs(mc.player.getZ() - this.trace.initial - expectedDistance("ue_great_sword_s2_run_fast_stop", 1.2, this.trace.speed)) < 0.035
      );
      s.action("review_combat_stop_from_behind", GAME, 0.0F, (mc, script) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      this.coast(s, "combat", true);
      this.prepare(s, "guard");
      this.letGo(s, "guard");
      s.action("hold_use_during_coast", GAME, 0.0F, (mc, script) -> {
         mc.options.keyUse.setDown(true);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      s.waitFor(
         "guard_raise_interrupts_both_drivers",
         GAME,
         0.0F,
         3.0F,
         mc -> CloverSwordGuard.blocksAttack(mc.player) && ClientSwordBrake.step(mc.player) == 0 && CloverSwordBrake.startTick(mc.player) < 0L
      );
      s.action("release_guard", GAME, 0.0F, (mc, script) -> mc.options.keyUse.setDown(false));
      s.waitFor("guard_has_released", GAME, 0.0F, 3.0F, mc -> !CloverSwordGuard.blocksAttack(mc.player));
      this.prepare(s, "attack");
      this.letGo(s, "attack");
      s.action("swing_during_stop", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(
         "accepted_swing_owns_the_feet",
         GAME,
         0.0F,
         3.0F,
         mc -> CloverUnrealSword.start(mc.player).strike() >= 0 && ClientSwordBrake.step(mc.player) == 0 && CloverSwordBrake.startTick(mc.player) < 0L
      );
      s.waitFor("recover_from_swing", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.prepare(s, "redirect");
      this.letGo(s, "redirect");
      s.action("resume_strafe_during_stop", GAME, 0.1F, (mc, script) -> mc.options.keyRight.setDown(true));
      s.waitFor(
         "strafe_reclaims_physical_feet",
         GAME,
         0.0F,
         3.0F,
         mc -> ClientSwordBrake.step(mc.player) == 0 && CloverSwordBrake.startTick(mc.player) < 0L && Math.abs(mc.player.getX() - this.lane.x) > 0.1
      );
      this.prepare(s, "jump");
      this.letGo(s, "jump");
      s.action("jump_during_stop", GAME, 0.1F, (mc, script) -> mc.options.keyJump.setDown(true));
      s.waitFor(
         "jump_interrupts_and_uses_vanilla_height",
         GAME,
         0.0F,
         3.0F,
         mc -> !mc.player.onGround() && mc.player.getY() > this.lane.y + 0.15 && ClientSwordBrake.step(mc.player) == 0
      );
      s.action("build_collision_wall", GAME, 0.0F, (mc, script) -> {
         mc.options.keyJump.setDown(false);
         this.wallZ = (int)Math.floor(this.lane.z) + 8;
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerLevel level = server.overworld();

            for (int x = -1; x <= 1; x++) {
               for (int y = 0; y < 3; y++) {
                  BlockPos pos = new BlockPos((int)Math.floor(this.lane.x) + x, (int)Math.floor(this.lane.y) + y, this.wallZ);
                  if (level.isEmptyBlock(pos)) {
                     level.setBlockAndUpdate(pos, Blocks.GLASS_PANE.defaultBlockState());
                     this.glass.add(pos);
                  }
               }
            }
         });
      });
      s.waitFor(
         "wall_visible_to_client",
         GAME,
         0.0F,
         5.0F,
         mc -> mc.level.getBlockState(new BlockPos((int)Math.floor(this.lane.x), (int)Math.floor(this.lane.y) + 1, this.wallZ)).is(Blocks.GLASS_PANE)
      );
      this.prepare(s, "wall");
      s.waitFor("wall_within_stopping_distance", GAME, 0.0F, 4.0F, mc -> mc.player.getZ() > this.wallZ - 2.1);
      this.letGo(s, "wall");
      s.waitFor("real_collision_interrupts_both_drivers", GAME, 0.0F, 3.0F, mc -> {
         if (this.trace.serverSamples > 0 && ClientSwordBrake.step(mc.player) == 0 && CloverSwordBrake.startTick(mc.player) < 0L) {
            double var10001 = this.wallZ;
            if (Math.abs(mc.player.getBoundingBox().maxZ - (var10001 + 0.4375)) < 0.025 && Math.abs(this.trace.serverEnd - mc.player.getZ()) < 0.035) {
               return true;
            }
         }

         return false;
      });
      s.action("restore_qa_lane_and_camera", GAME, 0.0F, (mc, script) -> {
         this.trace = null;
         release(mc);
         mc.options.setCameraType(this.oldView);
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            for (BlockPos pos : this.glass) {
               server.overworld().removeBlock(pos, false);
            }
         });
      });
      UnrealSwordScenario.restoreHand(s, () -> this.saved);
   }

   private static final class PacketDelay extends ChannelOutboundHandlerAdapter {
      private final List<UnrealSwordBrakingScenario.PacketDelay.Pending> pending = new ArrayList<>();
      private volatile int largestBatch;

      public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) {
         if (this.pending.isEmpty()) {
            ctx.executor().schedule(() -> this.drain(ctx), 105L, TimeUnit.MILLISECONDS);
         }

         this.pending.add(new UnrealSwordBrakingScenario.PacketDelay.Pending(message, promise));
      }

      public void flush(ChannelHandlerContext ctx) {
         if (this.pending.isEmpty()) {
            ctx.flush();
         }
      }

      private void drain(ChannelHandlerContext ctx) {
         int ticks = 0;

         for (UnrealSwordBrakingScenario.PacketDelay.Pending write : this.pending) {
            if (write.message instanceof ServerboundClientTickEndPacket) {
               ticks++;
            }

            ctx.write(write.message, write.promise);
         }

         this.pending.clear();
         this.largestBatch = Math.max(this.largestBatch, ticks);
         ctx.flush();
      }

      public void handlerRemoved(ChannelHandlerContext ctx) {
         this.drain(ctx);
      }

      private record Pending(Object message, ChannelPromise promise) {
      }
   }

   private static final class Trace {
      final double[] client = new double[25];
      final double[] server = new double[25];
      final double initial;
      final double speed;
      final double camera;
      double cameraDistance;
      volatile double serverEnd;
      volatile int serverSamples;

      Trace(Minecraft mc) {
         this.initial = mc.player.getZ();
         this.speed = this.initial - mc.player.zo;
         this.camera = mc.gameRenderer.mainCamera().position().z;
         Arrays.fill(this.client, Double.NaN);
         Arrays.fill(this.server, Double.NaN);
      }
   }
}
