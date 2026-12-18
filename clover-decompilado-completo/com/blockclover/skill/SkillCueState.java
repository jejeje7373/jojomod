package com.blockclover.skill;

import java.util.Map;
import net.minecraft.world.phys.Vec3;

public record SkillCueState(int id, String kind, long from, int ticks, Vec3 pos, float yaw, boolean own, Map<String, String> data) {
   public SkillCueState(int id, String kind, long from, int ticks, Vec3 pos, float yaw, boolean own, Map<String, String> data) {
      kind = kind == null ? "" : kind;
      ticks = Math.max(0, ticks);
      pos = pos == null ? Vec3.ZERO : pos;
      yaw = Float.isFinite(yaw) ? yaw : 0.0F;
      data = data != null && !data.isEmpty() ? Map.copyOf(data) : Map.of();
      this.id = id;
      this.kind = kind;
      this.from = from;
      this.ticks = ticks;
      this.pos = pos;
      this.yaw = yaw;
      this.own = own;
      this.data = data;
   }

   public SkillCueState(int id, String kind, long from, int ticks, Vec3 pos, float yaw) {
      this(id, kind, from, ticks, pos, yaw, false, Map.of());
   }

   public long until() {
      return this.from + this.ticks;
   }

   public boolean activeAt(long gameTime) {
      return gameTime >= this.from && gameTime < this.until();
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
}
