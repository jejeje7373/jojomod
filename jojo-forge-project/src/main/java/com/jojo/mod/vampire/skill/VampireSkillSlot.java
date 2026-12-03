package com.jojo.mod.vampire.skill;

public enum VampireSkillSlot {
   SKILL_1(1, "skill_1", "hud.jojo.vampire.skill_1"),
   SKILL_2(2, "skill_2", "hud.jojo.vampire.skill_2"),
   SKILL_3(3, "skill_3", "hud.jojo.vampire.skill_3"),
   SKILL_4(4, "skill_4", "hud.jojo.vampire.skill_4"),
   SKILL_5(5, "skill_5", "hud.jojo.vampire.skill_5");

   public static final int MIN_SLOT = 1;
   public static final int MAX_SLOT = 5;
   private final int index;
   private final String id;
   private final String translationKey;

   private VampireSkillSlot(int index, String id, String translationKey) {
      this.index = index;
      this.id = id;
      this.translationKey = translationKey;
   }

   public int index() {
      return this.index;
   }

   public String id() {
      return this.id;
   }

   public String translationKey() {
      return this.translationKey;
   }

   public static VampireSkillSlot fromIndex(int index) {
      for (VampireSkillSlot slot : values()) {
         if (slot.index == index) {
            return slot;
         }
      }

      return null;
   }
}
