package com.blockclover.client.combat;

import com.blockclover.combat.ComboOneMotion;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

final class SwordJumpMotion {
   static final double PUSH_OFF = 0.2;
   static final double CONTACT = 0.15;
   private static final String PREFIX = "ue_great_sword_s2_jump";
   private static final String[] DIRECTIONS = new String[]{"f_0", "r_90", "b_180", "l_90"};
   @Nullable
   private SwordJumpMotion.Stage stage;
   private boolean sawFloor;
   private double lastFloorY;
   private String direction = "0";
   private double zeroTick;
   private final boolean melee;

   SwordJumpMotion(boolean melee) {
      this.melee = melee;
   }

   boolean active() {
      return this.stage != null;
   }

   void clear() {
      this.stage = null;
      this.sawFloor = false;
   }

   void shift(long ticks) {
      this.zeroTick += ticks;
   }

   String air(boolean combat) {
      return this.melee ? ComboOneMotion.meleeTake("jump_0_loop") : "ue_great_sword_s2_jump" + (combat ? "_combat" : "") + "_loop_0";
   }

   private static String direction(LivingEntity p, float angle, double speed) {
      if (p instanceof LocalPlayer local) {
         Input keys = local.input.keyPresses;
         int forward = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
         int right = (keys.right() ? 1 : 0) - (keys.left() ? 1 : 0);
         if (forward != 0 || right != 0) {
            if (forward != 0) {
               return forward > 0 ? "f_0" : "b_180";
            } else {
               return right > 0 ? "r_90" : "l_90";
            }
         }
      }

      return !(speed < 0.055) && !(speed > 1.5) ? DIRECTIONS[Math.floorMod(Mth.floor((angle + 45.0F) / 90.0F), 4)] : "0";
   }

   String clip(SwordJumpMotion.Stage stage, boolean combat, String direction) {
      if (this.melee) {
         return stage == SwordJumpMotion.Stage.AIR
            ? this.air(combat)
            : ComboOneMotion.meleeTake(stage == SwordJumpMotion.Stage.START ? "jump_0_start" : "jump_0_end");
      } else {
         String set = "ue_great_sword_s2_jump" + (combat ? "_combat" : "");
         if (stage == SwordJumpMotion.Stage.START) {
            return set + "_start_" + direction;
         } else {
            return stage != SwordJumpMotion.Stage.LAND && stage != SwordJumpMotion.Stage.APPROACH ? this.air(combat) : set + "_end_" + direction;
         }
      }
   }

   @Nullable
   SwordJumpMotion.Cue update(LivingEntity p, long tick, boolean floor, boolean combat, float angle, double speed, boolean walking) {
      boolean justLaunched = false;
      if (floor) {
         this.sawFloor = true;
         this.lastFloorY = p.getY();
         if (this.stage == SwordJumpMotion.Stage.START || this.stage == SwordJumpMotion.Stage.AIR || this.stage == SwordJumpMotion.Stage.APPROACH) {
            this.direction = direction(p, angle, speed);
            this.stage = SwordJumpMotion.Stage.LAND;
            this.zeroTick = tick - 3.0;
         }
      } else if (this.stage == null || this.stage == SwordJumpMotion.Stage.LAND) {
         double dy = p.getY() - p.yo;
         boolean launched = this.sawFloor && Math.max(dy, p.getDeltaMovement().y) > 0.075;
         if (!launched && this.stage == null && this.sawFloor && walking && hasLowerTread(p, this.lastFloorY)) {
            return null;
         }

         justLaunched = launched;
         this.direction = direction(p, angle, speed);
         this.stage = launched ? SwordJumpMotion.Stage.START : SwordJumpMotion.Stage.AIR;
         this.zeroTick = tick - (launched ? 20.0 * (this.melee ? 0.15 : 0.2) : 0.0);
         this.sawFloor = false;
      }

      if (this.stage == null) {
         return null;
      } else {
         if (!floor && !justLaunched) {
            double until = ticksToGround(p);
            if (until <= 3.0 && this.stage != SwordJumpMotion.Stage.APPROACH) {
               this.direction = direction(p, angle, speed);
               this.stage = SwordJumpMotion.Stage.APPROACH;
               this.zeroTick = tick - 3.0 + until;
            } else if (this.stage == SwordJumpMotion.Stage.APPROACH && until > 4.0) {
               this.stage = SwordJumpMotion.Stage.AIR;
               this.zeroTick = tick;
            }
         }

         String id = this.clip(this.stage, combat, this.direction);
         double seconds = Math.max(0.0, (tick - this.zeroTick) / 20.0);
         double duration = ComboOneMotion.locomotionDuration(id);
         if (this.stage == SwordJumpMotion.Stage.START && seconds >= duration) {
            this.stage = SwordJumpMotion.Stage.AIR;
            this.zeroTick += 20.0 * duration;
            return new SwordJumpMotion.Cue(this.air(combat), this.stage, seconds - duration);
         } else if (this.stage != SwordJumpMotion.Stage.LAND || !(seconds >= duration) && (!walking || !(seconds >= 0.1999999))) {
            return new SwordJumpMotion.Cue(id, this.stage, seconds);
         } else {
            this.stage = null;
            return null;
         }
      }
   }

   private static boolean hasLowerTread(LivingEntity p, double launchY) {
      AABB feet = p.getBoundingBox();
      if (!(feet.minY < launchY - 1.01) && !(feet.minY > launchY + 0.01)) {
         AABB column = new AABB(feet.minX + 0.001, launchY - 1.015, feet.minZ + 0.001, feet.maxX - 0.001, feet.minY + 0.002, feet.maxZ - 0.001);

         for (VoxelShape shape : p.level().getBlockCollisions(p, column)) {
            double top = shape.max(Axis.Y);
            if (top <= feet.minY + 0.002 && top >= launchY - 1.01) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static double ticksToGround(LivingEntity p) {
      double velocity = p instanceof LocalPlayer ? p.getDeltaMovement().y : p.getY() - p.yo;
      if (velocity >= -0.01) {
         return Double.POSITIVE_INFINITY;
      } else {
         AABB feet = p.getBoundingBox();

         for (int i = 0; i < 3; i++) {
            double before = feet.minY;
            double dx = p.getX() - p.xo;
            double dz = p.getZ() - p.zo;
            feet = feet.move(dx, 0.0, dz);
            double highest = Double.NEGATIVE_INFINITY;

            for (VoxelShape shape : p.level().getBlockCollisions(p, feet.expandTowards(0.0, velocity - 0.002, 0.0))) {
               double top = shape.max(Axis.Y);
               if (top <= before + 0.002) {
                  highest = Math.max(highest, top);
               }
            }

            if (highest >= before + velocity - 0.002) {
               return i + Math.clamp((before - highest) / -velocity, 0.0, 1.0);
            }

            feet = feet.move(0.0, velocity, 0.0);
            velocity = (velocity - p.getGravity()) * 0.98;
         }

         return Double.POSITIVE_INFINITY;
      }
   }

   record Cue(String clip, SwordJumpMotion.Stage stage, double seconds) {
   }

   static enum Stage {
      START,
      AIR,
      APPROACH,
      LAND;
   }
}
