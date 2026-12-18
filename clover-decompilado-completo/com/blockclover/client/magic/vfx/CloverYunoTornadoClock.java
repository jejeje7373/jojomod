package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class CloverYunoTornadoClock {
   public static final String MOVE = "yuno_towering_tornado";

   private CloverYunoTornadoClock() {
   }

   private static SkillBuild skills(CastStartPayload cast) {
      if (!ClientSkills.enabled()) {
         return SkillBuild.EMPTY;
      } else {
         SkillBuild snap = ClientSkills.ofCast(cast.entityId(), CloverSkills.castId(cast.startTick()));
         return snap.book().isEmpty() ? ClientSkills.ofPlayer(cast.entityId()) : snap;
      }
   }

   public static double poseTick(CastStartPayload cast, double age) {
      int earlier = YunoSkillRules.tornadoEruptEarlier(YunoSkillRules.Resolved.of(skills(cast)), true);
      return earlier > 0 ? YunoSkillRules.tornadoPoseTick(age, earlier) : Double.NaN;
   }

   private static boolean eruption(CloverMoveDef.Layer l) {
      String id = l.id();
      return !id.equals("palm_wind") && !id.startsWith("yw_tell_") && !id.startsWith("yw_heel_") && !id.startsWith("yw_mark_");
   }

   static List<CloverMoveCore.LayerState> evaluate(
      CloverMoveDef def, double tick, CloverCastRig rig, CloverMoveMotion motion, @Nullable Predicate<CloverMoveDef.Layer> only
   ) {
      List<CloverMoveCore.LayerState> base = CloverMoveCore.evaluate(def, tick, rig, motion, only).layers();
      YunoSkillRules.Resolved r = YunoSkillRules.Resolved.of(rig.skills());
      int earlier = YunoSkillRules.tornadoEruptEarlier(r, true);
      int extra = YunoSkillRules.tornadoExtraTicks(r, true);
      if (earlier <= 0 && extra <= 0) {
         return base;
      } else {
         List<CloverMoveCore.LayerState> out = new ArrayList<>(base);
         Predicate<CloverMoveDef.Layer> shown = only == null ? l -> true : only;
         rig.authoredEnds(true);

         try {
            for (boolean wall : new boolean[]{true, false}) {
               Predicate<CloverMoveDef.Layer> pick = l -> shown.test(l) && eruption(l) && YunoSkillRules.TORNADO_WALL_LAYERS.contains(l.id()) == wall;
               double k = YunoSkillRules.tornadoLayerTick(tick, earlier, wall ? extra : 0, YunoSkillRules.TORNADO_WALL_LAYERS.get(0));
               merge(out, def, CloverMoveCore.evaluate(def, k, rig, motion, pick).layers(), pick);
            }
         } finally {
            rig.authoredEnds(false);
         }

         if (earlier > 0) {
            Predicate<CloverMoveDef.Layer> palm = l -> shown.test(l) && l.id().equals("palm_wind");
            merge(out, def, CloverMoveCore.evaluate(def, YunoSkillRules.tornadoPoseTick(tick, earlier), rig, motion, palm).layers(), palm);
         }

         return out;
      }
   }

   private static void merge(
      List<CloverMoveCore.LayerState> out, CloverMoveDef def, List<CloverMoveCore.LayerState> remapped, Predicate<CloverMoveDef.Layer> pick
   ) {
      for (int i = 0; i < remapped.size(); i++) {
         if (pick.test(def.layers().get(i))) {
            out.set(i, remapped.get(i));
         }
      }
   }
}
