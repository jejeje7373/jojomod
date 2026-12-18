package com.blockclover.combat.ai;

import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class PhaseRules {
   private PhaseRules() {
   }

   public static float barMarker(List<FighterDef.Phase> phases, int begun) {
      return phases.isEmpty() ? 0.0F : (float)phases.get(Math.clamp((long)begun, 0, phases.size() - 1)).below();
   }

   public static PhaseRules.Shown shown(FighterDef def, Set<String> begun) {
      PhaseRules.Shown s = !def.phases().isEmpty() && "two_hand".equals(def.phases().getFirst().stance())
         ? new PhaseRules.Shown(0, "one_hand", "", null)
         : PhaseRules.Shown.NONE;

      for (int i = 0; i < def.phases().size(); i++) {
         FighterDef.Phase p = def.phases().get(i);
         if (begun.contains(p.name())) {
            s = new PhaseRules.Shown(
               i + 1, p.stance().isEmpty() ? s.stance : p.stance(), p.mode().isEmpty() ? s.mode : p.mode(), p.arena() == null ? s.arena : p.arena()
            );
         }
      }

      return s;
   }

   public record Shown(int index, String stance, String mode, @Nullable FighterDef.Arena arena) {
      static final PhaseRules.Shown NONE = new PhaseRules.Shown(0, "", "", null);
   }
}
