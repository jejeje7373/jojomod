package com.blockclover.combat;

import com.blockclover.combat.ai.FootworkRules;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class GroupFormationRules {
   public static final double DEFAULT_SPACING = 3.2;

   private GroupFormationRules() {
   }

   public static List<Vec3> offsets(int count, float facingYaw, double spacing) {
      if (count <= 0) {
         return List.of();
      } else if (count == 1) {
         return List.of(Vec3.ZERO);
      } else {
         double gap = Math.max(1.8, spacing);
         Vec3 forward = FootworkRules.direction(facingYaw);
         Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
         List<Vec3> out = new ArrayList<>(count);
         if (count == 2) {
            out.add(right.scale(-gap * 0.55).add(forward.scale(0.45)));
            out.add(right.scale(gap * 0.55).add(forward.scale(-0.45)));
            return List.copyOf(out);
         } else if (count == 3) {
            out.add(forward.scale(gap * 0.45));
            out.add(right.scale(-gap * 0.65).add(forward.scale(-gap * 0.35)));
            out.add(right.scale(gap * 0.65).add(forward.scale(-gap * 0.35)));
            return List.copyOf(out);
         } else {
            int frontCount = (count + 1) / 2;
            int backCount = count - frontCount;
            double frontHalf = (frontCount - 1) * 0.5;

            for (int i = 0; i < frontCount; i++) {
               double lat = (i - frontHalf) * gap;
               double fwd = gap * 0.4 - Math.abs(i - frontHalf) * 0.35;
               out.add(right.scale(lat).add(forward.scale(fwd)));
            }

            double backHalf = (backCount - 1) * 0.5;

            for (int i = 0; i < backCount; i++) {
               double lat = (i - backHalf) * gap;
               double fwd = -gap * 0.65 - Math.abs(i - backHalf) * 0.25;
               out.add(right.scale(lat).add(forward.scale(fwd)));
            }

            return List.copyOf(out);
         }
      }
   }
}
