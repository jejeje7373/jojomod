package com.blockclover.farming.kitchen;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class KitchenParts {
   public static final Vec3 STAND = new Vec3(73.5, 73.0, 49.2);
   public static final Map<String, KitchenParts.Part> PARTS;

   private KitchenParts() {
   }

   public static boolean block(BlockPos pos) {
      return pos.getY() == 73 && pos.getZ() == 47 && pos.getX() >= 71 && pos.getX() <= 75;
   }

   @Nullable
   public static String pick(Vec3 from, Vec3 end, Vec3 eye, double reach, String wanted) {
      String result = null;
      double closest = Double.MAX_VALUE;

      for (String part : PARTS.keySet()) {
         Vec3 hit = hit(part, from, end);
         if (hit != null && !(eye.distanceToSqr(hit) > reach * reach + 1.0E-5)) {
            if (part.equals(wanted)) {
               return part;
            }

            double distance = from.distanceToSqr(hit);
            if (distance < closest) {
               result = part;
               closest = distance;
            }
         }
      }

      return result;
   }

   @Nullable
   public static Vec3 hit(String part, Vec3 from, Vec3 end) {
      AABB box = PARTS.get(part).box();
      return box.contains(from) ? from : (Vec3)box.clip(from, end).orElse(null);
   }

   static {
      Map<String, KitchenParts.Part> parts = new LinkedHashMap<>();

      for (int i = 0; i < 3; i++) {
         double x = 71.14 + 0.24 * i;
         parts.put("ing" + i, new KitchenParts.Part(new AABB(x, 73.94, 47.4, x + 0.24, 74.3, 47.8), new Vec3(x + 0.12, 73.98, 47.6)));
      }

      parts.put("jug", new KitchenParts.Part(new AABB(72.04, 73.94, 47.14, 72.34, 74.42, 47.46), new Vec3(72.19, 73.94, 47.3)));
      parts.put("mortar", new KitchenParts.Part(new AABB(72.38, 73.94, 47.26, 72.9, 74.34, 47.8), new Vec3(72.64, 73.94, 47.53)));
      parts.put("board", new KitchenParts.Part(new AABB(73.06, 73.94, 47.24, 73.76, 74.24, 47.8), new Vec3(73.41, 73.98, 47.52)));
      parts.put("vessel", new KitchenParts.Part(new AABB(74.16, 74.0, 47.16, 74.84, 74.52, 47.84), new Vec3(74.5, 74.0, 47.5)));
      parts.put("serve", new KitchenParts.Part(new AABB(75.3, 73.94, 47.3, 75.84, 74.4, 47.84), new Vec3(75.57, 73.94, 47.57)));
      PARTS = Collections.unmodifiableMap(parts);
   }

   public record Part(AABB box, Vec3 anchor) {
   }
}
