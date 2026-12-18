package com.blockclover.client.ceremony;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

public final class StoryCameraTrack {
   private final StoryCameraTrack.Key[] keys;

   public StoryCameraTrack(JsonArray authored) {
      if (authored != null && !authored.isEmpty()) {
         this.keys = new StoryCameraTrack.Key[authored.size()];

         for (int i = 0; i < this.keys.length; i++) {
            JsonArray row = authored.get(i).getAsJsonArray();
            JsonElement value = row.get(1);
            StoryCameraTrack.Point point;
            if (value.isJsonArray()) {
               point = new StoryCameraTrack.Point("", vector(value), false);
            } else {
               JsonObject anchor = value.getAsJsonObject();
               point = new StoryCameraTrack.Point(
                  anchor.get("role").getAsString(), vector(anchor.get("offset")), anchor.has("local") && anchor.get("local").getAsBoolean()
               );
            }

            double time = row.get(0).getAsDouble();
            if (i > 0 && time <= this.keys[i - 1].time) {
               throw new IllegalArgumentException("Camera keys must advance the clock");
            }

            this.keys[i] = new StoryCameraTrack.Key(time, point);
         }
      } else {
         throw new IllegalArgumentException("A story rail must have at least one key");
      }
   }

   static Vec3 vector(JsonElement element) {
      JsonArray a = element.getAsJsonArray();
      return new Vec3(a.get(0).getAsDouble(), a.size() > 1 ? a.get(1).getAsDouble() : 0.0, a.size() > 2 ? a.get(2).getAsDouble() : 0.0);
   }

   public StoryCameraTrack.Point first() {
      return this.keys[0].point;
   }

   private Vec3 at(int index, StoryCameraTrack.Bindings actors) {
      StoryCameraTrack.Point p = this.keys[index].point;
      return p.fixed() ? p.offset : actors.resolve(p);
   }

   public Vec3 sample(double time, StoryCameraTrack.Bindings actors) {
      int last = this.keys.length - 1;
      if (time <= this.keys[0].time) {
         return this.at(0, actors);
      } else if (time >= this.keys[last].time) {
         return this.at(last, actors);
      } else {
         int right = 1;

         while (this.keys[right].time <= time) {
            right++;
         }

         int left = right - 1;
         int before = Math.max(0, left - 1);
         int after = Math.min(last, right + 1);
         Vec3 a = this.at(left, actors);
         Vec3 b = this.at(right, actors);
         double dt = this.keys[right].time - this.keys[left].time;
         double u = (time - this.keys[left].time) / dt;
         double u2 = u * u;
         double u3 = u2 * u;
         Vec3 m1 = b.subtract(this.at(before, actors)).scale(dt / (this.keys[right].time - this.keys[before].time));
         Vec3 m2 = this.at(after, actors).subtract(a).scale(dt / (this.keys[after].time - this.keys[left].time));
         return a.scale(2.0 * u3 - 3.0 * u2 + 1.0).add(m1.scale(u3 - 2.0 * u2 + u)).add(b.scale(3.0 * u2 - 2.0 * u3)).add(m2.scale(u3 - u2));
      }
   }

   @FunctionalInterface
   public interface Bindings {
      Vec3 resolve(StoryCameraTrack.Point var1);
   }

   private record Key(double time, StoryCameraTrack.Point point) {
   }

   public record Point(String role, Vec3 offset, boolean local) {
      public boolean fixed() {
         return this.role.isEmpty();
      }
   }
}
