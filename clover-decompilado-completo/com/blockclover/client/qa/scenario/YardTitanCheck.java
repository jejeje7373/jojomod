package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.network.CloverMarsEventPayload;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

record YardTitanCheck(CloverMarsEventPayload swing, List<CloverMarsEventPayload> impacts) {
   static boolean applies(YardCastCase row) {
      return row.id().startsWith("mars_heavy_armored_titan_3");
   }

   static YardTitanCheck read(Minecraft mc, long since) {
      CloverMarsEventPayload cast = ClientMarsEffects.latest(mc.player.getId(), "mars_heavy_armored_titan");
      if (cast != null && cast.start() >= since) {
         ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), cast.start(), "mars_heavy_armored_titan");
         if (run == null) {
            return null;
         } else {
            CloverMarsEventPayload swing = run.event("swing", 2);
            List<CloverMarsEventPayload> impacts = run.events()
               .stream()
               .filter(e -> e.step() == 2 && (e.event().equals("hit") || e.event().equals("miss")))
               .toList();
            return swing != null && !impacts.isEmpty() ? new YardTitanCheck(swing, impacts) : null;
         }
      } else {
         return null;
      }
   }

   Map<String, Object> evidence(Map<Long, AABB> faces) {
      LinkedHashMap<String, Object> out = new LinkedHashMap<>();
      CloverMarsEventPayload impact = this.impacts.getFirst();
      AABB box = faces.get(impact.tick());
      if (box != null) {
         impact = this.impacts.stream().filter(e -> e.pos().distanceToSqr(box.getCenter()) < 1.0E-8).findFirst().orElse(impact);
         out.put("eventOnMeasuredFace", impact.event().equals("hit") && impact.pos().distanceToSqr(box.getCenter()) < 1.0E-8);
      }

      Vec3 center = CloverMarsGeometry.world(this.swing.origin(), this.swing.yaw(), CloverMarsGeometry.titanCenter(2));
      double radius = CloverMarsGeometry.titanRadius(2);
      out.put("castStart", this.swing.start());
      out.put("swingTick", this.swing.tick());
      out.put("strikeTick", impact.tick());
      out.put("nativeEvent", impact.event());
      out.put("committedYaw", this.swing.yaw());
      out.put("casterOrigin", xyz(this.swing.origin()));
      out.put("sphereCenter", xyz(center));
      out.put("radius", radius);
      out.put("eventPoint", xyz(impact.pos()));
      if (box != null) {
         double distance = Math.sqrt(box.distanceToSqr(center));
         out.put("faceMin", List.of(box.minX, box.minY, box.minZ));
         out.put("faceMax", List.of(box.maxX, box.maxY, box.maxZ));
         out.put("distanceToFace", distance);
         out.put("intersects", distance <= radius);
      }

      return out;
   }

   private static List<Double> xyz(Vec3 point) {
      return List.of(point.x, point.y, point.z);
   }
}
