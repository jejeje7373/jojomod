package com.blockclover.magic;

import com.blockclover.combat.GreatswordTravel;
import com.blockclover.registry.CloverAttachments;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class CloverSwordBrake {
   private static final CloverSwordBrake.Curve CARRY = new CloverSwordBrake.Curve("ue_great_sword_s2_run_fast_stop");
   private static final CloverSwordBrake.Curve COMBAT = new CloverSwordBrake.Curve("ue_great_sword_s2_run_fast_combat_stop");
   private static final Map<UUID, CloverSwordBrake.Run> ACTIVE = new HashMap<>();

   private CloverSwordBrake() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            cancel(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (!ACTIVE.isEmpty()) {
            for (CloverSwordBrake.Run run : List.copyOf(ACTIVE.values())) {
               ServerPlayer p = run.player;
               if (p.level().getGameTime() - run.start > run.motion.duration() + 10 || p.getInventory().getSelectedSlot() != run.slot || !eligible(p)) {
                  cancel(p);
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> ACTIVE.clear());
   }

   public static boolean locomotionInput(Input input) {
      return input.forward() != input.backward() || input.left() != input.right();
   }

   public static boolean eligible(Player p) {
      CloverUnrealSword.Start strike = CloverUnrealSword.start(p);
      boolean ownsFeet = strike.strike() >= 0 && (!strike.released() || strike.queued() && p.level().getGameTime() >= strike.handoffTick());
      return CloverUnrealSword.held(p)
         && p.isAlive()
         && p.onGround()
         && !p.isSpectator()
         && !p.isPassenger()
         && !p.getAbilities().flying
         && !p.isFallFlying()
         && !p.isInWater()
         && !p.isInLava()
         && !p.isShiftKeyDown()
         && !p.onClimbable()
         && !p.isUsingItem()
         && !ownsFeet
         && !CloverSwordGuard.blocksAttack(p);
   }

   public static boolean validPace(Player p, Vec3 incoming) {
      double speed = incoming.horizontalDistance();
      return speed >= 0.06 && speed <= 4.0 * p.getAttributeValue(Attributes.MOVEMENT_SPEED);
   }

   public static long startTick(Player player) {
      Long tick = (Long)player.getExistingDataOrNull(CloverAttachments.TEST_SWORD_BRAKE);
      return tick == null ? -1L : tick;
   }

   public static boolean controlsTravel(ServerPlayer player) {
      return !ACTIVE.isEmpty() && ACTIVE.containsKey(player.getUUID());
   }

   public static int step(ServerPlayer player) {
      CloverSwordBrake.Run run = ACTIVE.get(player.getUUID());
      return run == null ? 0 : run.tick;
   }

   public static void cancel(ServerPlayer player) {
      if (ACTIVE.remove(player.getUUID()) != null) {
         player.removeData(CloverAttachments.TEST_SWORD_BRAKE);
      }
   }

   public static void input(ServerPlayer p, Input next) {
      if (locomotionInput(next) || next.jump() || next.shift()) {
         cancel(p);
      } else if (p.getLastClientInput().forward() && p.isSprinting() && eligible(p) && !p.horizontalCollision && !controlsTravel(p)) {
         Vec3 velocity = p.getKnownMovement();
         if (validPace(p, velocity)) {
            CloverSwordBrake.Run run = new CloverSwordBrake.Run(p, new CloverSwordBrake.Motion(CloverUnrealSword.combatStance(p), velocity.x, velocity.z));
            ACTIVE.put(p.getUUID(), run);
            p.setData(CloverAttachments.TEST_SWORD_BRAKE, run.start);
         }
      }
   }

   public static void advance(ServerPlayer p) {
      if (!ACTIVE.isEmpty()) {
         CloverSwordBrake.Run run = ACTIVE.get(p.getUUID());
         if (run != null && !run.advanced) {
            if (eligible(p) && p.getInventory().getSelectedSlot() == run.slot) {
               run.advanced = true;
               if (run.tick <= p.level().getGameTime() - run.start + 2L) {
                  Vec3 delta = CloverMeleeApproach.recovery(p, run.motion.step(run.tick++));
                  if (!(delta.horizontalDistanceSqr() < 9.0E-6)) {
                     double x = p.getX();
                     double z = p.getZ();
                     p.move(MoverType.SELF, delta);
                     run.hitWall = Math.hypot(p.getX() - x - delta.x, p.getZ() - z - delta.z) > 0.003;
                     p.connection.resetPosition();
                  }
               }
            } else {
               cancel(p);
            }
         }
      }
   }

   public static void endClientTick(ServerPlayer p) {
      if (!ACTIVE.isEmpty()) {
         advance(p);
         CloverSwordBrake.Run run = ACTIVE.get(p.getUUID());
         if (run != null) {
            run.advanced = false;
            if (run.hitWall || run.tick >= run.motion.duration()) {
               cancel(p);
               if (Math.hypot(run.clientX - p.getX(), run.clientZ - p.getZ()) > 0.1) {
                  PositionMoveRotation endpoint = new PositionMoveRotation(new Vec3(p.getX(), 0.0, p.getZ()), Vec3.ZERO, 0.0F, 0.0F);
                  p.connection.teleport(endpoint, Set.of(Relative.Y, Relative.X_ROT, Relative.Y_ROT, Relative.DELTA_Y));
               }
            }
         }
      }
   }

   public static void recordPrediction(ServerPlayer p, double x, double z) {
      CloverSwordBrake.Run run = ACTIVE.get(p.getUUID());
      if (run != null) {
         run.clientX = x;
         run.clientZ = z;
      }
   }

   private static final class Curve {
      final double[] forward;
      final double[] lateral;

      Curve(String id) {
         this.forward = new double[GreatswordTravel.ticks(id)];
         this.lateral = new double[this.forward.length];
         Vector3f point = new Vector3f();
         GreatswordTravel.at(id, 0.0, point);
         double last = -point.z;
         double lastX = point.x;

         for (int i = 0; i < this.forward.length; i++) {
            double next = -GreatswordTravel.at(id, (i + 1) / 20.0, point).z;
            this.forward[i] = Math.max(0.0, next - last);
            this.lateral[i] = point.x - lastX;
            last = next;
            lastX = point.x;
         }

         double f = this.forward[0];
         double x = this.lateral[0];
         double lengthSquared = f * f + x * x;
         if (f <= 0.0) {
            throw new IllegalStateException("Missing forward stop travel in " + id);
         } else {
            for (int i = 0; i < this.forward.length; i++) {
               double ahead = this.forward[i];
               double across = this.lateral[i];
               this.forward[i] = (ahead * f + across * x) / lengthSquared;
               this.lateral[i] = (across * f - ahead * x) / lengthSquared;
            }
         }
      }
   }

   public record Motion(boolean combat, double x, double z) {
      public int duration() {
         return (this.combat ? CloverSwordBrake.COMBAT : CloverSwordBrake.CARRY).forward.length;
      }

      public Vec3 step(int tick) {
         CloverSwordBrake.Curve curve = this.combat ? CloverSwordBrake.COMBAT : CloverSwordBrake.CARRY;
         if (tick >= 0 && tick < curve.forward.length) {
            double ahead = curve.forward[tick];
            double across = curve.lateral[tick];
            return new Vec3(this.x * ahead - this.z * across, 0.0, this.z * ahead + this.x * across);
         } else {
            return Vec3.ZERO;
         }
      }
   }

   private static final class Run {
      final ServerPlayer player;
      final CloverSwordBrake.Motion motion;
      final long start;
      final int slot;
      double clientX;
      double clientZ;
      boolean advanced;
      boolean hitWall;
      int tick;

      Run(ServerPlayer player, CloverSwordBrake.Motion motion) {
         this.player = player;
         this.motion = motion;
         this.start = player.level().getGameTime();
         this.slot = player.getInventory().getSelectedSlot();
         this.clientX = player.getX();
         this.clientZ = player.getZ();
      }
   }
}
