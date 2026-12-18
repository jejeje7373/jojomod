package com.blockclover.farming.kitchen;

import com.blockclover.farming.FarmCatalog;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record KitchenPlan(String recipe, String vessel, String dishware, List<KitchenPlan.KitchenStep> steps) {
   public static final int IDLE;
   private static final Map<String, KitchenPlan> PLANS;

   public static Map<String, KitchenPlan> plans() {
      return PLANS;
   }

   public boolean heated(int index) {
      boolean lit = false;

      for (KitchenPlan.KitchenStep s : this.steps.subList(0, index)) {
         if (s.part().equals("vessel") && s.kind() == KitchenPlan.Kind.PUT) {
            lit = true;
         }

         if (s.part().equals("vessel") && s.kind() == KitchenPlan.Kind.TAKE) {
            lit = false;
         }
      }

      return lit;
   }

   static {
      Map<String, KitchenPlan> plans = new LinkedHashMap<>();
      JsonObject data = FarmCatalog.load("kitchen");
      IDLE = data.remove("idle").getAsInt();
      data.asMap()
         .forEach(
            (id, value) -> {
               JsonObject plan = value.getAsJsonObject();
               plans.put(
                  id,
                  new KitchenPlan(
                     id,
                     plan.get("vessel").getAsString(),
                     plan.get("dishware").getAsString(),
                     plan.getAsJsonArray("steps")
                        .asList()
                        .stream()
                        .map(
                           e -> {
                              JsonObject s = e.getAsJsonObject();
                              return new KitchenPlan.KitchenStep(
                                 KitchenPlan.Kind.valueOf(s.get("kind").getAsString().toUpperCase(Locale.ROOT)),
                                 s.get("part").getAsString(),
                                 s.has("amount") ? s.get("amount").getAsInt() : 1,
                                 s.has("catalog") ? s.get("catalog").getAsInt() : -1,
                                 s.has("cue") ? s.get("cue").getAsString() : ""
                              );
                           }
                        )
                        .toList()
                  )
               );
            }
         );
      PLANS = Collections.unmodifiableMap(plans);
   }

   public static enum Kind {
      TAKE,
      PUT,
      HIT,
      HOLD,
      WAIT,
      FLIP,
      PICK;
   }

   public record KitchenStep(KitchenPlan.Kind kind, String part, int amount, int catalog, String cue) {
   }
}
