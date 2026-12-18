package com.blockclover.magic;

import com.blockclover.skill.SkillCueState;
import java.nio.ByteBuffer;
import java.util.Base64;
import org.jspecify.annotations.Nullable;

public record RevchiRelayPositions(
   @Nullable double[] origin, @Nullable double[] ring, @Nullable double[] caster, @Nullable double[] primary, @Nullable double[] end
) {
   private static final ThreadLocal<RevchiRelayPositions.Entry> LAST = new ThreadLocal<>();

   public static String pack(double[] xyz) {
      ByteBuffer bytes = ByteBuffer.allocate(24);

      for (int i = 0; i < 3; i++) {
         bytes.putDouble(xyz[i]);
      }

      return Base64.getEncoder().encodeToString(bytes.array());
   }

   public static RevchiRelayPositions of(SkillCueState cue) {
      RevchiRelayPositions.Entry entry = LAST.get();
      if (entry == null || entry.cue() != cue) {
         RevchiRelayPositions positions = new RevchiRelayPositions(
            point(cue, "origin", "origin"),
            point(cue, "ring", "pos"),
            point(cue, "caster", "caster"),
            point(cue, "primary", "primary"),
            point(cue, "endPos", "endPos")
         );
         entry = new RevchiRelayPositions.Entry(cue, positions);
         LAST.set(entry);
      }

      return entry.positions();
   }

   @Nullable
   private static double[] point(SkillCueState cue, String key, String legacy) {
      String packed = cue.data().get(key);
      if (packed != null && packed.length() == 32) {
         try {
            ByteBuffer b = ByteBuffer.wrap(Base64.getDecoder().decode(packed));
            if (b.remaining() == 24) {
               return new double[]{b.getDouble(), b.getDouble(), b.getDouble()};
            }
         } catch (IllegalArgumentException var6) {
         }
      }

      double x = cue.number(legacy + "X", Double.NaN);
      return Double.isFinite(x) ? new double[]{x, cue.number(legacy + "Y", 0.0), cue.number(legacy + "Z", 0.0)} : null;
   }

   private record Entry(SkillCueState cue, RevchiRelayPositions positions) {
   }
}
