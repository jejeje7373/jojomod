package com.blockclover.skill;

import java.util.Map;
import net.minecraft.world.phys.Vec3;

public record SkillCue(int ticks, Vec3 pos, float yaw, boolean own, Map<String, String> data) {
   public SkillCue(int ticks, Vec3 pos, float yaw, boolean own, Map<String, String> data) {
      ticks = Math.max(0, ticks);
      pos = pos == null ? Vec3.ZERO : pos;
      yaw = Float.isFinite(yaw) ? yaw : 0.0F;
      data = data != null && !data.isEmpty() ? Map.copyOf(data) : Map.of();
      this.ticks = ticks;
      this.pos = pos;
      this.yaw = yaw;
      this.own = own;
      this.data = data;
   }

   public SkillCue(int ticks, Vec3 pos, float yaw, boolean own) {
      this(ticks, pos, yaw, own, Map.of());
   }

   public SkillCue(int ticks, Vec3 pos, float yaw) {
      this(ticks, pos, yaw, false, Map.of());
   }

   public SkillCue(int ticks, Vec3 pos) {
      this(ticks, pos, 0.0F, false, Map.of());
   }

   public SkillCue(int ticks) {
      this(ticks, Vec3.ZERO, 0.0F, false, Map.of());
   }

   public String text(String key, String fallback) {
      return this.data.getOrDefault(key, fallback);
   }

   public double number(String key, double fallback) {
      String raw = this.data.get(key);
      if (raw != null && !raw.isEmpty()) {
         try {
            double parsed = Double.parseDouble(raw);
            return Double.isFinite(parsed) ? parsed : fallback;
         } catch (NumberFormatException var7) {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   public int whole(String key, int fallback) {
      String raw = this.data.get(key);
      if (raw != null && !raw.isEmpty()) {
         try {
            return Integer.parseInt(raw);
         } catch (NumberFormatException var5) {
            return fallback;
         }
      } else {
         return fallback;
      }
   }

   public boolean flag(String key) {
      return "true".equalsIgnoreCase(this.data.get(key)) || "1".equals(this.data.get(key));
   }
}
