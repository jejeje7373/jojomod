package com.blockclover.client.npc;

import com.blockclover.npc.CloverPerson;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Util;

public final class PersonFade {
   private static final float MILLIS = 800.0F;
   private static final Map<CloverPerson, PersonFade.Fade> FADES = new WeakHashMap<>();

   private PersonFade() {
   }

   public static float of(CloverPerson person) {
      long now = Util.getMillis();
      PersonFade.Fade f = FADES.get(person);
      if (f != null && person.tickCount > 2) {
         float step = f.faded == person.faded() ? (float)(now - f.at) / 800.0F : 0.0F;
         f.faded = person.faded();
         f.shown = Math.clamp(f.shown + (f.faded ? -step : step), 0.0F, 1.0F);
      } else {
         f = FADES.computeIfAbsent(person, p -> new PersonFade.Fade());
         f.faded = person.faded();
         f.shown = f.faded ? 0.0F : 1.0F;
      }

      f.at = now;
      return f.shown;
   }

   private static final class Fade {
      boolean faded;
      float shown;
      long at;
   }
}
