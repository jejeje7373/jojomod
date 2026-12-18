package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverYunoCombat;
import com.blockclover.combat.MoveHits;
import com.blockclover.network.CastStartPayload;
import com.blockclover.skill.CloverSkills;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class CloverMoveImpact {
   private static long impacts;
   private static Vec3 last = Vec3.ZERO;

   private CloverMoveImpact() {
   }

   public static void onLaunch(String moveId, LivingEntity caster, CastStartPayload locked, long startTick) {
      if (CloverNoelleKit.isPage(moveId)) {
         CloverNoelleCombat.launch(caster, locked);
      } else if (CloverMagnaKit.isPage(moveId)) {
         CloverMagnaCombat.launch(caster, locked);
      } else if (CloverRevchiKit.isPage(moveId)) {
         CloverRevchiCombat.launch(caster, locked);
      } else if (("yuno_towering_tornado".equals(moveId) || "yuno_swift_white_hawk".equals(moveId)) && CloverSkills.enabled()) {
         CloverYunoCombat.launch(moveId, caster, locked, startTick);
      } else if (!"yuno_wind_blades_shower".equals(moveId)
         && !"yuno_crescent_kamaitachi".equals(moveId)
         && !CloverMimosaKit.isPage(moveId)
         && !CloverSekkeKit.isPage(moveId)) {
         MoveHits.launch(moveId, caster, locked, startTick);
      }
   }

   public static void onImpact(String moveId, LivingEntity caster, Vec3 impactPos, long tick) {
      impacts++;
      last = impactPos;
      BlockClover.LOGGER.debug("Grimoire impact {} by {} at {} on tick {}", new Object[]{moveId, caster.getScoreboardName(), impactPos, tick});
   }

   public static long count() {
      return impacts;
   }

   public static Vec3 lastPos() {
      return last;
   }
}
