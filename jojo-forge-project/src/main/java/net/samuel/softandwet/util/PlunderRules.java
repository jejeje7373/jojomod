package net.samuel.softandwet.util;

public final class PlunderRules {
   public static final int COOLDOWN = 80;
   public static final int PLUNDER_WINDUP = 4;
   public static final int HEAVY_COOLDOWN = 40;
   public static final int HEAVY_WINDUP = 19;
   public static final int HEAVY_DURATION = 26;
   public static final int HEAVY_RECOVERY = 7;
   public static final int LIGHT_WINDUP = 9;
   public static final int LIGHT_FOLLOWUP_WINDUP = 7;
   public static final int LIGHT_DURATION = 16;
   public static final int LIGHT_COOLDOWN = 26;
   public static final int LIGHT_FOLLOWUP_DURATION = 16;
   public static final int LIGHT_FOLLOWUP_EARLY_TICKS = 5;
   public static final int HEAVY_BLOCK_STUN = 8;
   public static final float HEAVY_DAMAGE = 13.0F;
   public static final float LIGHT_DAMAGE = 7.0F;
   public static final float LIGHT_FOLLOWUP_DAMAGE = 8.0F;
   public static final int LIGHT_STUN = 25;
   public static final int LIGHT_FOLLOWUP_STUN = 23;
   public static final float REKKA_STARTER_KNOCKBACK = 0.05F;
   public static final float REKKA_FIRST_DAMAGE = 3.0F;
   public static final float REKKA_SECOND_DAMAGE = 3.0F;
   public static final float REKKA_FINAL_DAMAGE = 4.0F;
   public static final int REKKA_BLOCK_STUN = 2;
   public static final int BUBBLE_BARRICADE_COOLDOWN = 400;
   public static final float BARRICADE_DAMAGE_CAP = 8.0F;
   public static final int MOISTURE_GLIDE_COOLDOWN = 400;
   public static final float BUBBLE_TRAP_DAMAGE = 4.0F;
   public static final float BUBBLE_TRAP_DETONATION_DAMAGE = 4.0F;
   public static final int BLOCK_TRAP_TICKS = 400;
   public static final float GO_BEYOND_DAMAGE = 6.0F;
   public static final int GO_BEYOND_STUN_TICKS = 40;
   public static final int GO_BEYOND_COOLDOWN = 600;
   public static final int SHOVEL_COOLDOWN = 180;
   public static final int SHOVEL_OPENING_HIT = 20;
   public static final int SHOVEL_FOLLOWUP_TICKS = 35;
   public static final int SHOVEL_DURATION = 55;
   public static final float SHOVEL_OPENING_DAMAGE = 4.0F;
   public static final float SHOVEL_FOLLOWUP_DAMAGE = 5.0F;
   public static final int EXPLOSIVE_COOLDOWN = 500;
   public static final int ULTIMATE_PLUNDER_DURATION = 31;
   public static final int REKKA_FIRST_WINDUP = 7;
   public static final int REKKA_SECOND_WINDUP = 7;
   public static final int LOVE_TRAIN_STUN_TICKS = 40;
   public static final int LOVE_TRAIN_STANDLESS_TICKS = 100;
   public static final int ANIMATION_TICKS = 44;
   public static final int SELECT_ANIMATION_TICKS = 13;
   public static final double ITEM_RETURN_SPEED = 0.275;
   public static final int FRICTION_TICKS = 200;
   public static final int TARGET_FRICTION_TICKS = 60;
   public static final int BLINDNESS_TICKS = 40;
   public static final int ULTIMATE_BLINDNESS_TICKS = 120;
   public static final float WEAPONIZED_DAMAGE = 4.0F;
   public static final float ULTIMATE_WEAPONIZED_DAMAGE = 7.0F;
   public static final float ULTIMATE_EXPLOSION_STRENGTH = 2.0F;
   public static final double GLIDE_SPEED = 0.7124999999999999;
   public static final double FRICTION_MAX_SPEED = 0.6;
   public static final double MOUNT_FRICTION_MAX_SPEED = 0.96;
   public static final int MAX_COLLECT_BUBBLES = 20;
   public static final int FRIENDLY_CAPTURE_TICKS = 2147483647;
   public static final float PLAYER_COLLECT_HEALTH = 10.0F;

   private PlunderRules() {
   }

   public static float weaponizedBlockDamage(float lightPunchBreakage) {
      return Float.isFinite(lightPunchBreakage) ? Math.max(0.0F, Math.min(0.2F, lightPunchBreakage)) : 0.0F;
   }

   public static PlunderRules.ItemSlot itemSlot(int slot) {
      int index = Math.max(0, Math.min(19, slot));
      if (index < 8) {
         return new PlunderRules.ItemSlot(index % 2 == 0 ? 1.25 : -1.25, (double)(index / 2) * 0.9, 0.0);
      } else {
         int rear = index - 8;
         return new PlunderRules.ItemSlot((double)(1 - rear % 3) * 1.25, (double)(rear / 3) * 0.9, -1.5);
      }
   }

   public static int captureTicks(float height) {
      return height < 1.0F ? 200 : 100;
   }

   public static int captureTicks(float height, boolean friendly) {
      return friendly ? 2147483647 : captureTicks(height);
   }

   public static int captureTicks(float height, boolean friendly, boolean ultimate) {
      int ticks = captureTicks(height, friendly);
      return ticks == 2147483647 ? ticks : ticks * (ultimate ? 2 : 1);
   }

   public static boolean collectShellBreaks(boolean holdingPlayer, float health) {
      return !holdingPlayer || health <= 0.0F;
   }

   public static float escapePunchDamage(double attackDamage, float enchantmentDamage, float attackStrength) {
      if (Double.isFinite(attackDamage) && Float.isFinite(enchantmentDamage) && Float.isFinite(attackStrength)) {
         float charge = Math.max(0.0F, Math.min(1.0F, attackStrength));
         double damage = attackDamage * (0.2 + (double)(charge * charge) * 0.8) + (double)(enchantmentDamage * charge);
         return (float)Math.max(0.0, Math.min(10.0, damage));
      } else {
         return 0.0F;
      }
   }

   public static int frictionTicks(boolean selfOrMount, boolean ultimate) {
      return (selfOrMount ? 200 : 60) * (ultimate ? 2 : 1);
   }

   public static int frictionTicks(boolean selfOrMount, boolean ultimate, boolean enemy) {
      int base = selfOrMount ? 200 : 120;
      return base * (ultimate ? 2 : 1) / (enemy ? 2 : 1);
   }

   public static double launchSpeed(boolean ultimate) {
      return launchSpeed(ultimate, 0.08);
   }

   public static double launchSpeed(boolean ultimate, double gravity) {
      double targetHeight = ultimate ? 15.0 : 5.0;
      double low = 0.0;
      double high = 3.0;

      for (int i = 0; i < 40; i++) {
         double speed = (low + high) * 0.5;
         double height = 0.0;
         double velocity = speed;

         while (velocity > 0.0) {
            height += velocity;
            velocity = (velocity - gravity) * 0.98;
         }

         if (height < targetHeight) {
            low = speed;
         } else {
            high = speed;
         }
      }

      return (low + high) * 0.5;
   }

   public static double horizontalLaunchSpeed(boolean ultimate) {
      return ultimate ? 2.4 : 1.2;
   }

   public static boolean isLowerHalf(double hitY, double baseY, float height) {
      return hitY - baseY < (double)height * 0.5;
   }

   public static float healthAfterDamage(float health, float damage) {
      if (Float.isFinite(damage) && !(damage <= 0.0F)) {
         float remaining = health - damage;
         return remaining <= 1.0E-4F ? 0.0F : remaining;
      } else {
         return health;
      }
   }

   public static record ItemSlot(double side, double height, double forward) {
   }
}
