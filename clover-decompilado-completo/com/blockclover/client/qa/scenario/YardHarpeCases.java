package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.combat.MoveHits;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

final class YardHarpeCases {
   private static final String MOVE = "mars_harpe";
   private static List<Map<String, Object>> evidence = List.of();

   private YardHarpeCases() {
   }

   static boolean isHarpe(YardCastCase row) {
      return row.book().equals("mars") && (row.id().equals("mars_harpe") || row.id().equals("mars_harpe_terminal"));
   }

   static List<Map<String, Object>> evidence() {
      return evidence;
   }

   static void add(List<YardCastCase> rows) {
      rows.add(check(false));
      rows.add(check(true));
   }

   private static YardCastCase check(boolean terminal) {
      String branch = terminal ? "terminal" : "path";
      long[] press = new long[]{-1L};
      long[] firstImpact = new long[]{-1L};
      ArrayList<Map<String, Object>> contacts = new ArrayList<>();
      return new YardCastCase(
            "mars",
            terminal ? "mars_harpe_terminal" : "mars_harpe",
            7.0,
            174,
            0,
            (mc, age) -> {
               DrillProp plate = YardCastCase.target(mc);
               if (age == 0) {
                  evidence = List.of();
                  int id = plate.getId();
                  HageQa.onServer(mc, p -> {
                     MoveHits.observePractice((caster, move, shape, prop, tick) -> {
                        if (caster == p && move.equals("mars_harpe") && prop.getId() == id) {
                           if (contacts.isEmpty() && shape.equals(branch)) {
                              firstImpact[0] = tick;
                           }

                           contacts.add(Map.of("shape", shape, "tick", tick, "target", id, "face", xyz(prop.getBoundingBox().getCenter())));
                        }
                     });
                     return null;
                  });
               }

               if (terminal) {
                  Vec3 stair = new Vec3(plate.getX() - 0.74, plate.getY() - 2.0, plate.getZ() - 1.61);
                  ShoulderAimScenario.aimAt(mc, stair, new int[1]);
               } else {
                  YardCastCase.aim(mc, 3);
               }

               long now = mc.level.getGameTime();
               if (press[0] < 0L && age >= 10 && age <= 78) {
                  double angle = DrillRules.swing(now + (terminal ? 60 : 51), plate.spot());
                  if (angle > (terminal ? 0.64 : 0.659)) {
                     HageQa.castPage(mc, "mars_harpe");
                     press[0] = now;
                  }
               }

               if (age == 171) {
                  evidence = HageQa.onServer(mc, p -> {
                     MoveHits.observePractice(null);
                     return new ArrayList<>(contacts);
                  });
                  CloverMarsEventPayload last = ClientMarsEffects.latest(mc.player.getId(), "mars_harpe");
                  if (last != null && last.start() >= press[0]) {
                     for (CloverMarsEventPayload event : ClientMarsEffects.events(mc.player.getId(), last.start())) {
                        if (event.move().equals("mars_harpe") && (event.event().equals("tell") || event.event().equals("hit") || event.event().equals("miss"))) {
                           evidence.add(
                              Map.of("event", event.event(), "blade", event.step(), "tick", event.tick(), "start", event.start(), "point", xyz(event.pos()))
                           );
                        }
                     }
                  }
               }
            }
         )
         .confirmedBy(() -> firstImpact[0] >= 0L)
         .impactAt(() -> firstImpact[0]);
   }

   private static List<Double> xyz(Vec3 point) {
      return List.of(point.x, point.y, point.z);
   }
}
