package com.blockclover.skill;

public interface SkillListener {
   default void hit(SkillEvent.Hit event) {
   }

   default void hitTaken(SkillEvent.HitTaken event) {
   }

   default void dodge(SkillEvent.Dodge event) {
   }

   default void cast(SkillEvent.Cast event) {
   }

   default void kill(SkillEvent.Kill event) {
   }
}
