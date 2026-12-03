package com.jojo.mod.stand.theworld;

public final class TheWorldBalance {
   public static final int SUMMON_SIDE_MOVE_TICKS = 6;
   public static final float BASIC_DAMAGE = 4.0F;
   public static final int BASIC_STUN_TICKS = 8;
   public static final int BASIC_ATTACK_STUN_TICKS = 24;
   public static final double BASIC_KNOCKBACK = 0.06;
   public static final float FINISHER_DAMAGE = 6.5F;
   public static final int FINISHER_STUN_TICKS = 42;
   public static final double FINISHER_KNOCKBACK = 0.68;
   public static final int ATTACK_5_COOLDOWN_LOCK_TICKS = 60;
   public static final double BASIC_REACH = 3.15;
   public static final double BASIC_HALF_WIDTH = 0.88;
   public static final double BASIC_HALF_HEIGHT = 0.82;
   public static final int TELEPORT_COOLDOWN_TICKS = 70;
   public static final double TELEPORT_RANGE = 54.0;
   public static final float TELEPORT_STRIKE_DAMAGE = 5.5F;
   public static final int TELEPORT_STRIKE_STUN_TICKS = 40;
   public static final double TELEPORT_STRIKE_KNOCKBACK = 0.42;
   public static final int COUNTER_COOLDOWN_TICKS = 140;
   public static final int COUNTER_READY_TICKS = 40;
   public static final int COUNTER_APPROACH_TICKS = 20;
   public static final int COUNTER_TIME_STOP_TICKS = 24;
   public static final int COUNTER_KNIFE_COUNT = 20;
   public static final double COUNTER_KNIFE_SPHERE_RADIUS = 2.2;
   public static final float COUNTER_KNIFE_DAMAGE = 1.725F;
   public static final int RUSH_MAX_HOLD_TICKS = 100;
   public static final int RUSH_COOLDOWN_TICKS = 90;
   public static final int RUSH_HIT_INTERVAL_TICKS = 1;
   public static final float PUNCH_RUSH_DAMAGE = 0.4F;
   public static final float KICK_RUSH_DAMAGE = 0.5F;
   public static final int RUSH_STUN_TICKS = 6;
   public static final double PUNCH_RUSH_KNOCKBACK = 0.035;
   public static final double KICK_RUSH_KNOCKBACK = 0.055;
   public static final double RUSH_START_OFFSET = 0.2;
   public static final double RUSH_REACH = 4.0;
   public static final double RUSH_ORIGIN_HEIGHT_FRACTION = 0.52;
   public static final double RUSH_HALF_WIDTH = 1.0;
   public static final double RUSH_HALF_HEIGHT = 0.95;
   public static final float KICK_RUSH_DOWNWARD_ANGLE_DEGREES = 40.0F;
   public static final int KICK_RUSH_HITBOX_SEGMENTS = 8;
   public static final int TIME_STOP_MAX_CHARGE_TICKS = 240;
   public static final int TIME_STOP_SUPER_ARMOR_START_TICK = 60;
   public static final int TIME_STOP_FULL_CHARGE_REAL_TICKS = 65;
   public static final int TIME_STOP_ACTIVATION_VFX_TICKS = 30;
   public static final int TIME_STOP_SUPER_ARMOR_END_TICK = 95;
   public static final double TIME_STOP_CHARGE_EXPONENT = 1.65;
   public static final int TIME_STOP_FULL_COUNTDOWN_HOLD_TICKS = 30;
   public static final int TIME_STOP_COOLDOWN_TICKS = 600;
   public static final float STOPPED_TIME_DAMAGE_MULTIPLIER = 5.0F;
   public static final int STRONG_ATTACK_COOLDOWN_TICKS = 28;
   public static final int STRONG_ATTACK_HIT_TICK = 4;
   public static final int STRONG_ATTACK_ANIMATION_TICKS = 26;
   public static final float STRONG_ATTACK_DAMAGE = 9.0F;
   public static final int STRONG_ATTACK_STUN_TICKS = 18;
   public static final double STRONG_ATTACK_KNOCKBACK = 1.05;
   public static final int KNIFE_MAX_CHARGE_TICKS = 30;
   public static final int THROWING_KNIFE_ITEM_MAX_CHARGE_TICKS = 6;
   public static final int KNIFE_COOLDOWN_TICKS = 10;
   public static final int STOPPED_TIME_KNIFE_COUNT = 5;
   public static final float STOPPED_TIME_KNIFE_SPREAD_DEGREES = 3.6F;
   public static final double STOPPED_TIME_KNIFE_AIM_RANGE = 96.0;
   public static final float KNIFE_MIN_DAMAGE = 2.25F;
   public static final float KNIFE_MAX_DAMAGE = 9.0F;
   public static final int KNIFE_STUN_TICKS = 8;
   public static final float KNIFE_MIN_SPEED = 1.65F;
   public static final float KNIFE_MAX_SPEED = 4.2F;
   public static final int ROAD_ROLLER_TOTAL_TICKS = 460;
   public static final int ROAD_ROLLER_CHARGE_END_TICK = 16;
   public static final int ROAD_ROLLER_AIR_END_TICK = 120;
   public static final int ROAD_ROLLER_DESCENT_END_TICK = 180;
   public static final int ROAD_ROLLER_CLOSEUP_END_TICK = 230;
   public static final int ROAD_ROLLER_IMPACT_TICK = 250;
   public static final int ROAD_ROLLER_IMPACT_END_TICK = 260;
   public static final int ROAD_ROLLER_RUSH_END_TICK = 310;
   public static final int ROAD_ROLLER_FINAL_HIT_END_TICK = 350;
   public static final int ROAD_ROLLER_TOPDOWN_END_TICK = 360;
   public static final int ROAD_ROLLER_SHOCK_END_TICK = 380;
   public static final int ROAD_ROLLER_EXPLOSION_END_TICK = 420;
   public static final int ROAD_ROLLER_POST_END_TICK = 460;
   public static final int ROAD_ROLLER_ASCENT_END_TICK = 120;
   public static final int ROAD_ROLLER_REVEAL_START_TICK = 88;
   public static final int ROAD_ROLLER_COOLDOWN_TICKS = 900;
   public static final double ROAD_ROLLER_EFFECT_RADIUS = 12.0;
   public static final float ROAD_ROLLER_EXPLOSION_DAMAGE = 200.0F;
   public static final int ROAD_ROLLER_FIRE_SECONDS = 10;
   public static final int ROAD_ROLLER_DAMAGE_TICK = 420;
   public static final double ROAD_ROLLER_TARGET_RANGE = 20.0;
   public static final double ROAD_ROLLER_FALLBACK_TARGET_RANGE = 10.0;
   public static final double ROAD_ROLLER_LEAP_HEIGHT = 128.0;

   private TheWorldBalance() {
   }

   public static int basicHitTick(int combo) {
      return switch (combo) {
         case 2, 3, 4 -> 7;
         case 5 -> 14;
         default -> 4;
      };
   }

   public static int skillCooldown(int slot) {
      return switch (slot) {
         case 1 -> 70;
         case 2 -> 140;
         case 3, 4 -> 90;
         case 5 -> 600;
         default -> 0;
      };
   }

   public static int timeStopDurationForHoldTicks(int realHoldTicks) {
      if (realHoldTicks <= 0) {
         return 0;
      } else {
         double progress = Math.min(1.0, (double)realHoldTicks / 65.0);
         double accelerated = Math.pow(progress, 1.65);
         return Math.max(1, Math.min(240, (int)Math.round(240.0 * accelerated)));
      }
   }

   public static int timeStopCooldownForDurationTicks(int durationTicks) {
      if (durationTicks <= 0) {
         return 0;
      } else {
         int clampedDuration = Math.min(240, durationTicks);
         return Math.max(1, (int)Math.round(600.0 * ((double)clampedDuration / 240.0)));
      }
   }

   public static float knifeChargeProgress(int chargeTicks) {
      return Math.max(0.0F, Math.min(1.0F, (float)chargeTicks / 30.0F));
   }

   public static int scaleThrowingKnifeItemCharge(int itemChargeTicks) {
      float itemProgress = Math.max(0.0F, Math.min(1.0F, (float)itemChargeTicks / 6.0F));
      return Math.round(30.0F * itemProgress);
   }

   public static float knifeDamage(int chargeTicks) {
      float progress = knifeChargeProgress(chargeTicks);
      return 2.25F + 6.75F * progress;
   }

   public static float knifeSpeed(int chargeTicks) {
      float progress = knifeChargeProgress(chargeTicks);
      return 1.65F + 2.5499997F * progress;
   }
}
