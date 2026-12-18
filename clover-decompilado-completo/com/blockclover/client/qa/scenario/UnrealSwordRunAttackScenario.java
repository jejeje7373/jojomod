package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientSwordBrake;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.GreatswordTravel;
import com.blockclover.magic.CloverSwordBrake;
import com.blockclover.magic.CloverUnrealSword;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class UnrealSwordRunAttackScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private UnrealSwordScenario.SavedPlayer saved;
   private CameraType oldView;
   private final List<BlockPos> wall = new ArrayList<>();
   private volatile boolean wallReady;
   private volatile boolean removed;
   private volatile boolean measure;
   private volatile double serverZ;
   private volatile double serverError;
   private volatile int serverSamples;
   private int ownerSamples;
   private double ownerError;
   private double maxEdge;
   private int wallZ;
   private CloverUnrealSword.Start first;
   private long strafeStrikeTick;
   private double strafeStartX;
   private long brakingStrike;
   private double beforeBrakeZ;
   private volatile long serverBrakingStrike = -1L;
   private volatile int serverBrakeStep;

   @Override
   public String description() {
      return "Run Attack 2 on sprint M1, its native root, free look, terrain contact and standing combo recovery";
   }

   private static void keys(Minecraft mc, boolean down) {
      mc.options.keyUp.setDown(down);
      mc.options.keySprint.setDown(down);
   }

   private static void attack(Minecraft mc) {
      KeyMapping.click(mc.options.keyAttack.getKey());
   }

   private static Vec3 expected(CloverUnrealSword.Start st, double seconds, double scale) {
      Vector3f root = GreatswordTravel.at("ue_great_sword_s2_run_attack_02", seconds, new Vector3f());
      double angle = Math.toRadians(st.yaw());
      double cs = Math.cos(angle);
      double sn = Math.sin(angle);
      return new Vec3(st.x() + scale * (-cs * root.x + sn * root.z), 0.0, st.z() + scale * (-sn * root.x - cs * root.z));
   }

   private void read(Player p, boolean server) {
      if (p != null) {
         if (server) {
            this.serverZ = p.getZ();
         } else if (this.wallReady) {
            this.maxEdge = Math.max(this.maxEdge, p.getBoundingBox().maxZ);
         }

         CloverUnrealSword.Start st = CloverUnrealSword.start(p);
         if (p instanceof ServerPlayer sp) {
            this.serverBrakingStrike = st.released() && !CloverUnrealSword.controlsTravel(sp) && CloverSwordBrake.controlsTravel(sp) ? st.strikeTick() : -1L;
            this.serverBrakeStep = CloverSwordBrake.step(sp);
         }

         if (this.measure && st.runAttack()) {
            double age = (p.level().getGameTime() - st.strikeTick()) / 20.0;
            double scale = p.getScale() * 0.9375 / 16.0;
            Vec3 actual = new Vec3(p.getX(), 0.0, p.getZ());
            double error = expected(st, age, scale).distanceTo(actual);
            if (server) {
               this.serverSamples++;
               this.serverError = Math.max(this.serverError, error);
            } else {
               this.ownerSamples++;
               this.ownerError = Math.max(this.ownerError, Math.min(error, expected(st, age + 0.05, scale).distanceTo(actual)));
            }
         }
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(event -> this.read(Minecraft.getInstance().player, false));
      NeoForge.EVENT_BUS.addListener(event -> {
         List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
         if (!players.isEmpty()) {
            this.read((Player)players.getFirst(), true);
         }
      });
      s.action("equip_at_qa_lane", GAME, 0.25F, (mc, script) -> {
         this.oldView = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         UnrealSwordScenario.equipAtQaSite(mc, item -> this.saved = item);
      });
      s.waitFor("owner_equipped_and_grounded", GAME, 0.2F, 12.0F, mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround() && !mc.player.isDeadOrDying());
      s.action("sprint_forward", GAME, 0.0F, (mc, script) -> {
         mc.player.setYRot(0.0F);
         this.measure = true;
         keys(mc, true);
      });
      s.waitFor("real_fast_run", GAME, 0.15F, 5.0F, mc -> mc.player.isSprinting() && mc.player.getZ() - mc.player.zo > 0.2);
      s.action("sprint_hold_m1", GAME, 0.0F, (mc, script) -> SwordQaInput.lunge(mc));
      s.waitFor(
         "server_accepts_run_attack_and_renderer_uses_take",
         GAME,
         0.0F,
         3.0F,
         mc -> CloverUnrealSword.start(mc.player).runAttack() && "ue_great_sword_s2_run_attack_02".equals(CharacterRenderer.locomotionDraws().bodyClip())
      );
      s.action("release_keys_and_turn_camera_during_strike", GAME, 0.0F, (mc, script) -> {
         this.first = CloverUnrealSword.start(mc.player);
         keys(mc, false);
         mc.player.setYRot(72.0F);
      });
      s.waitFor(
         "attack_keeps_clicked_heading_and_free_look",
         GAME,
         0.0F,
         2.0F,
         mc -> {
            CloverUnrealSword.Start st = CloverUnrealSword.start(mc.player);
            return st.sameStroke(this.first)
               && !st.queued()
               && Math.abs(st.yaw()) < 0.01
               && Math.abs(mc.player.getYRot() - 72.0F) < 0.1
               && mc.level.getGameTime() - st.strikeTick() >= 8L
               && CloverUnrealSword.combatStance(mc.player);
         }
      );
      s.capture("run_attack_02_third_person", GAME, 0.0F);
      s.waitFor("sprint_attack_finishes", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      s.check(
         "server_and_owner_follow_native_root_and_endpoint",
         GAME,
         0.15F,
         mc -> {
            this.measure = false;
            Vec3 end = expected(this.first, GreatswordTravel.duration("ue_great_sword_s2_run_attack_02"), 0.9375 * mc.player.getScale() / 16.0);
            s.log(
               "Run Attack 2 travel "
                  + (this.serverZ - this.first.z())
                  + " blocks. Server/owner samples "
                  + this.serverSamples
                  + "/"
                  + this.ownerSamples
                  + ", peak errors "
                  + this.serverError
                  + "/"
                  + this.ownerError
            );
            return this.serverSamples >= 20
               && this.ownerSamples >= 15
               && this.serverError < 0.025
               && this.ownerError < 0.08
               && Math.abs(end.z - this.serverZ) < 0.035
               && Math.abs(end.z - mc.player.getZ()) < 0.04;
         }
      );
      s.action("sprint_for_steerable_recovery", GAME, 0.0F, (mc, script) -> {
         mc.player.setYRot(0.0F);
         keys(mc, true);
      });
      s.waitFor("sprint_before_strafe_test", GAME, 0.0F, 4.0F, mc -> mc.player.isSprinting() && mc.player.getZ() - mc.player.zo > 0.2);
      s.action("hold_before_strafe", GAME, 0.0F, (mc, script) -> SwordQaInput.lunge(mc));
      s.waitFor("running_attack_before_strafe", GAME, 0.0F, 3.0F, mc -> CloverUnrealSword.start(mc.player).runAttack());
      s.action("hold_lateral_recovery", GAME, 0.0F, (mc, script) -> {
         this.strafeStrikeTick = CloverUnrealSword.start(mc.player).strikeTick();
         this.strafeStartX = mc.player.getX();
         keys(mc, false);
         mc.options.keyRight.setDown(true);
      });
      s.waitFor(
         "running_attack_hands_off_to_strafe",
         GAME,
         0.0F,
         3.0F,
         mc -> !"ue_great_sword_s2_run_attack_02".equals(CharacterRenderer.locomotionDraws().bodyClip())
            && Math.abs(mc.player.getX() - this.strafeStartX) > 0.2
      );
      s.action("measure_sprint_strike_recovery", GAME, 0.0F, (mc, script) -> {
         long age = mc.level.getGameTime() - this.strafeStrikeTick;
         double lateral = HageQa.onServer(mc, p -> Math.abs(p.getX() - this.strafeStartX));
         HageQa.result(script, "steered_after_thrust", age >= 9L && age < 23L && lateral > 0.06, "server strafe " + lateral + " blocks at attack tick " + age);
         mc.options.keyRight.setDown(false);
      });
      s.waitFor(
         "rest_before_wall",
         GAME,
         0.3F,
         4.0F,
         mc -> CloverUnrealSword.start(mc.player).strike() < 0 && mc.player.onGround() && mc.player.getDeltaMovement().horizontalDistance() < 0.02
      );
      s.action("sprint_for_recovery_brake", GAME, 0.0F, (mc, script) -> keys(mc, true));
      s.waitFor("sprinting_before_recovery_brake", GAME, 0.0F, 4.0F, mc -> mc.player.isSprinting() && mc.player.getZ() - mc.player.zo > 0.22);
      s.action("thrust_and_keep_sprinting", GAME, 0.0F, (mc, script) -> SwordQaInput.lunge(mc));
      s.waitFor("sprint_resumes_inside_thrust_recovery", GAME, 0.0F, 4.0F, mc -> {
         CloverUnrealSword.Start st = CloverUnrealSword.start(mc.player);
         return st.runAttack() && st.released() && mc.player.isSprinting() && mc.player.getZ() - mc.player.zo > 0.22;
      });
      s.action("release_sprint_inside_thrust_recovery", GAME, 0.0F, (mc, script) -> {
         this.brakingStrike = CloverUnrealSword.start(mc.player).strikeTick();
         this.beforeBrakeZ = mc.player.getZ();
         keys(mc, false);
      });
      s.waitFor(
         "owner_and_server_brake_while_thrust_cools_down",
         GAME,
         0.0F,
         3.0F,
         mc -> {
            CloverUnrealSword.Start st = CloverUnrealSword.start(mc.player);
            return st.strikeTick() == this.brakingStrike
               && st.released()
               && ClientSwordBrake.step(mc.player) > 0
               && this.serverBrakingStrike == this.brakingStrike;
         }
      );
      s.waitFor(
         "authored_recovery_brake_plays",
         GAME,
         0.0F,
         3.0F,
         mc -> "ue_great_sword_s2_run_fast_combat_stop".equals(CharacterRenderer.locomotionDraws().bodyClip())
            && ClientSwordBrake.step(mc.player) >= 3
            && mc.player.getZ() - this.beforeBrakeZ > 0.3
            && this.serverBrakeStep >= 3
            && this.serverZ - this.beforeBrakeZ > 0.3
            && this.serverBrakingStrike == this.brakingStrike
      );
      s.waitFor(
         "recovery_brake_settled",
         GAME,
         0.0F,
         5.0F,
         mc -> CloverUnrealSword.start(mc.player).strike() < 0
            && CloverSwordBrake.startTick(mc.player) < 0L
            && ClientSwordBrake.step(mc.player) == 0
            && mc.player.getDeltaMovement().horizontalDistance() < 0.02
      );
      s.action("place_thin_wall_ahead", GAME, 0.0F, (mc, script) -> {
         mc.player.setYRot(0.0F);
         BlockPos base = mc.player.blockPosition().offset(0, 0, 5);
         this.wallZ = base.getZ();
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerLevel world = server.overworld();

            for (int x = -1; x <= 1; x++) {
               for (int y = 0; y < 3; y++) {
                  BlockPos p = base.offset(x, y, 0);
                  if (world.isEmptyBlock(p)) {
                     world.setBlockAndUpdate(p, Blocks.GLASS.defaultBlockState());
                     this.wall.add(p);
                  }
               }
            }

            this.wallReady = true;
         });
      });
      s.waitFor(
         "wall_received",
         GAME,
         0.0F,
         4.0F,
         mc -> this.wallReady && mc.level.getBlockState(new BlockPos(mc.player.getBlockX(), mc.player.getBlockY() + 1, this.wallZ)).is(Blocks.GLASS)
      );
      s.action("sprint_toward_wall", GAME, 0.0F, (mc, script) -> keys(mc, true));
      s.waitFor("physical_sprint_before_wall", GAME, 0.1F, 4.0F, mc -> mc.player.isSprinting() && mc.player.getZ() - mc.player.zo > 0.22);
      s.action("strike_toward_wall", GAME, 0.0F, (mc, script) -> SwordQaInput.lunge(mc));
      s.waitFor("new_sprinting_m1_selects_wall_attack", GAME, 0.0F, 3.0F, mc -> {
         CloverUnrealSword.Start strike = CloverUnrealSword.start(mc.player);
         return strike.runAttack() && strike.strikeTick() > this.strafeStrikeTick;
      });
      s.action("release_forward", GAME, 0.0F, (mc, script) -> keys(mc, false));
      s.waitFor("wall_strike_ends", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      s.check(
         "feet_hit_wall_on_both_sides_without_tunneling",
         GAME,
         0.15F,
         mc -> {
            s.log("Leading edge against wall " + (this.maxEdge - this.wallZ) + " blocks, server/owner centers " + this.serverZ + "/" + mc.player.getZ());
            return Math.abs(this.maxEdge - this.wallZ) < 0.025
               && Math.abs(mc.player.getBoundingBox().maxZ - this.wallZ) < 0.03
               && Math.abs(mc.player.getZ() - this.serverZ) < 0.04;
         }
      );
      s.action("remove_wall_and_press_stationary_m1", GAME, 0.0F, (mc, script) -> {
         this.wallReady = false;
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            for (BlockPos pos : this.wall) {
               if (server.overworld().getBlockState(pos).is(Blocks.GLASS)) {
                  server.overworld().removeBlock(pos, false);
               }
            }

            this.removed = true;
         });
         attack(mc);
      });
      s.waitFor("stationary_m1_returns_to_combo_one", GAME, 0.0F, 3.0F, mc -> this.removed && CloverUnrealSword.start(mc.player).strike() == 0);
      s.waitFor("combo_recovers", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      s.action("restore_view", GAME, 0.0F, (mc, script) -> mc.options.setCameraType(this.oldView));
      UnrealSwordScenario.restoreHand(s, () -> this.saved);
      s.done(GAME, 0.0F);
   }
}
