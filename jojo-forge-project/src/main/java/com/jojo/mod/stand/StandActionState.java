package com.jojo.mod.stand;

import java.util.Locale;

public enum StandActionState {
   SUMMONING(0, "animation.the_world.summon", false, 40),
   IDLE(1, "animation.the_world.idle", true, -1),
   FOLLOWING(2, "animation.the_world.move", true, -1),
   ATTACK_1(3, "animation.the_world.attack1", false, 10),
   ATTACK_2(4, "animation.the_world.attack2", false, 15),
   ATTACK_3(5, "animation.the_world.attack3", false, 15),
   ATTACK_4(6, "animation.the_world.attack4", false, 15),
   ATTACK_5(7, "animation.the_world.attack5", false, 25),
   BLOCK_START(8, "animation.the_world.block_start", false, 3),
   BLOCK_HOLD(9, "animation.the_world.block_hold", true, -1),
   BLOCK_END(10, "animation.the_world.block_end", false, 4),
   BARRAGE(11, "animation.the_world.punch_rush", true, -1),
   TELEPORT(12, "animation.the_world.teleport", false, 18),
   TELEPORT_ATTACK(13, "animation.the_world.teleport_attack", false, 26),
   COUNTER_READY(14, "animation.the_world.counter_ready", true, -1),
   COUNTER_ATTACK(15, "animation.the_world.counter_attack", false, 20),
   PUNCH_RUSH(16, "animation.the_world.punch_rush", true, -1),
   KICK_RUSH(17, "animation.the_world.kick_rush", true, -1),
   TIME_STOP_CAST(18, "animation.the_world.time_stop", false, 120),
   TIME_STOP_SHORT(19, "animation.the_world.time_stop_short", false, 55),
   STRONG_ATTACK(20, "animation.the_world.strong_attack", false, 26),
   KNIFE_THROW(21, "animation.the_world.knife_throw", false, 12),
   DESUMMONING(23, "animation.the_world.desummon", false, 14),
   NORMAL_KNIFE_THROW_1(24, "animation.the_world.knife_throw", false, 12),
   NORMAL_KNIFE_THROW_2(25, "animation.the_world.knife_throw", false, 12),
   TUSK_ACT4_V_READY(26, "tusk_act_4_v_ready", true, -1),
   TUSK_ACT4_V_BARRAGE(27, "tusk_act_4_v_barrage", false, 568);

   private final int id;
   private final String animationName;
   private final boolean looping;
   private final int durationTicks;

   private StandActionState(int id, String animationName, boolean looping, int durationTicks) {
      this.id = id;
      this.animationName = animationName;
      this.looping = looping;
      this.durationTicks = durationTicks;
   }

   public int id() {
      return this.id;
   }

   public String animationName() {
      return this.animationName;
   }

   public boolean looping() {
      return this.looping;
   }

   public int durationTicks() {
      return this.durationTicks;
   }

   public boolean isComboAttack() {
      return this == ATTACK_1 || this == ATTACK_2 || this == ATTACK_3 || this == ATTACK_4 || this == ATTACK_5;
   }

   public boolean isAttack() {
      return this.isComboAttack()
         || this == BARRAGE
         || this == TELEPORT
         || this == TELEPORT_ATTACK
         || this == COUNTER_ATTACK
         || this == PUNCH_RUSH
         || this == KICK_RUSH
         || this == STRONG_ATTACK
         || this.isKnifeThrow()
         || this == TUSK_ACT4_V_BARRAGE;
   }

   public boolean isKnifeThrow() {
      return this == KNIFE_THROW || this == NORMAL_KNIFE_THROW_1 || this == NORMAL_KNIFE_THROW_2;
   }

   public boolean isBlocking() {
      return this == BLOCK_START || this == BLOCK_HOLD || this == BLOCK_END;
   }

   public boolean locksOwnerMovement() {
      return this.isComboAttack()
         || this.isBlocking()
         || this == BARRAGE
         || this == TELEPORT_ATTACK
         || this == COUNTER_READY
         || this == COUNTER_ATTACK
         || this == PUNCH_RUSH
         || this == KICK_RUSH
         || this == TIME_STOP_CAST
         || this == STRONG_ATTACK
         || this.isKnifeThrow()
         || this == TUSK_ACT4_V_BARRAGE;
   }

   public static StandActionState attack(int comboIndex) {
      return switch (comboIndex) {
         case 2 -> ATTACK_2;
         case 3 -> ATTACK_3;
         case 4 -> ATTACK_4;
         case 5 -> ATTACK_5;
         default -> ATTACK_1;
      };
   }

   public static StandActionState byId(int id) {
      for (StandActionState state : values()) {
         if (state.id == id) {
            return state;
         }
      }

      return IDLE;
   }

   public static StandActionState byName(String name) {
      if (name == null) {
         return IDLE;
      } else {
         String normalized = name.trim().toUpperCase(Locale.ROOT);
         if (normalized.equals("ATTACK") || normalized.equals("BASIC_ATTACK")) {
            return ATTACK_1;
         } else if (normalized.equals("FINISHER")) {
            return ATTACK_5;
         } else if (normalized.equals("BLOCK")) {
            return BLOCK_HOLD;
         } else if (!normalized.equals("RUSH") && !normalized.equals("ORA") && !normalized.equals("BARRAGE_ATTACK")) {
            for (StandActionState state : values()) {
               if (state.name().equals(normalized)) {
                  return state;
               }
            }

            return IDLE;
         } else {
            return BARRAGE;
         }
      }
   }
}
