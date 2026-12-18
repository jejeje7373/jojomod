package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCombos;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.quest.site.DrillProp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class YardLuckAimTrace {
   private final List<YardLuckAimTrace.Packet> packets = new ArrayList<>();
   private final List<YardLuckAimTrace.Sample> selections = new ArrayList<>();

   static boolean applies(YardCastCase row) {
      return row.book().equals("luck") && (discStrikeForm(row.id()) != 0 || row.id().startsWith("m1_overcharged_finisher_arc"));
   }

   static int discStrikeForm(String id) {
      if (id.startsWith("gloves_m1_4")) {
         return 1;
      } else {
         return id.equals("both_m1_4") ? 3 : 0;
      }
   }

   void startClient(Minecraft mc) {
      ClientCombos.observeMeleeInput((physical, aim) -> {
         DrillProp plate = YardCastCase.target(mc);
         this.packets.add(new YardLuckAimTrace.Packet(mc.level.getGameTime(), physical, aim.targetId(), aim.yaw(), plate == null ? -1 : plate.getId()));
      });
   }

   void startServer(ServerPlayer caster, DrillProp plate) {
      CloverLuckCombat.observePracticeSelection(
         (player, choice) -> {
            if (player == caster) {
               long tick = player.level().getGameTime();
               AABB box = plate.getBoundingBox();
               Vec3 center = box.getCenter();
               double bearing = Math.toDegrees(Math.atan2(player.getX() - center.x, center.z - player.getZ()));
               this.selections
                  .add(
                     new YardLuckAimTrace.Sample(
                        tick,
                        (long)Math.floorMod(tick, 64),
                        choice,
                        plate.getId(),
                        xyz(player.position()),
                        xyz(center),
                        List.of(box.minX, box.minY, box.minZ),
                        List.of(box.maxX, box.maxY, box.maxZ),
                        Math.sqrt(box.distanceToSqr(player.getEyePosition())),
                        Math.abs(Mth.wrapDegrees(bearing - choice.yaw())),
                        plate.visibleFrom(player)
                     )
                  );
            }
         }
      );
   }

   Map<String, Object> evidence() {
      return Map.of("outgoingInputs", this.packets, "serverSelections", this.selections);
   }

   boolean fourthStrikeMatched(int form, boolean aimedAtDisc) {
      if (this.packets.size() == 4 && !this.packets.stream().anyMatch(packet -> !packet.physicalPress())) {
         YardLuckAimTrace.Packet last = this.packets.getLast();
         int expected = aimedAtDisc ? last.measuredId() : -1;
         if (last.submittedId() != expected) {
            return false;
         } else {
            boolean committed = false;

            for (YardLuckAimTrace.Sample sample : this.selections) {
               CloverLuckCombat.PracticeSelection choice = sample.selection();
               if (choice.form() == form && choice.step() == 3) {
                  if (choice.event().equals("commit")) {
                     committed = choice.requestedTarget() == expected && choice.committedProp() == expected;
                  }

                  if (choice.event().equals("impact")) {
                     return committed
                        && choice.resolvedProp() == expected
                        && choice.accepted() == aimedAtDisc
                        && sample.nearestEyeDistance() <= choice.reach()
                        && sample.bearingErrorDegrees() <= 75.0
                        && sample.lineOfSight();
                  }
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   private static List<Double> xyz(Vec3 value) {
      return List.of(value.x, value.y, value.z);
   }

   private record Packet(long clientTick, boolean physicalPress, int submittedId, float submittedYaw, int measuredId) {
   }

   private record Sample(
      long tick,
      long swingPhase,
      CloverLuckCombat.PracticeSelection selection,
      int measuredId,
      List<Double> feet,
      List<Double> face,
      List<Double> faceMin,
      List<Double> faceMax,
      double nearestEyeDistance,
      double bearingErrorDegrees,
      boolean lineOfSight
   ) {
   }
}
