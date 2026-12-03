package com.jojo.mod.vampire.skill.impl;

import com.jojo.mod.vampire.skill.VampireSkill;
import com.jojo.mod.vampire.skill.VampireSkillContext;
import com.jojo.mod.vampire.skill.VampireSkillSlot;

public final class PlaceholderVampireSkill implements VampireSkill {
   private final VampireSkillSlot slot;

   public PlaceholderVampireSkill(VampireSkillSlot slot) {
      this.slot = slot;
   }

   @Override
   public VampireSkillSlot slot() {
      return this.slot;
   }

   @Override
   public void start(VampireSkillContext context) {
   }
}
