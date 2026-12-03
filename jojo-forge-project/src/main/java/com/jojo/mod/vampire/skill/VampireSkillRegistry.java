package com.jojo.mod.vampire.skill;

import com.jojo.mod.vampire.skill.impl.BloodsuckingSkill;
import com.jojo.mod.vampire.skill.impl.ChargeSkill;
import com.jojo.mod.vampire.skill.impl.FreezerCounterSkill;
import com.jojo.mod.vampire.skill.impl.LaserSkill;
import com.jojo.mod.vampire.skill.impl.VampireWeakUltimateSkill;
import java.util.EnumMap;
import java.util.Map;

public final class VampireSkillRegistry {
   private static final Map<VampireSkillSlot, VampireSkill> SKILLS = new EnumMap<>(VampireSkillSlot.class);

   private VampireSkillRegistry() {
   }

   public static void register(VampireSkill skill) {
      if (skill != null && skill.slot() != null) {
         SKILLS.put(skill.slot(), skill);
      }
   }

   public static VampireSkill get(VampireSkillSlot slot) {
      return slot == null ? null : SKILLS.get(slot);
   }

   static {
      register(new ChargeSkill());
      register(new FreezerCounterSkill());
      register(new LaserSkill());
      register(new BloodsuckingSkill());
      register(new VampireWeakUltimateSkill());
   }
}
