package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.combat.FlankTrackRules;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record CloverSwordAbility(
   String requiresMode,
   String kind,
   double launch,
   double arrival,
   double distance,
   double height,
   double impactForward,
   double impactRight,
   double radius,
   double flankOffset,
   @Nullable FlankTrackRules.Track track
) {
   private static final Map<String, Optional<CloverSwordAbility>> BY_MOVE = new ConcurrentHashMap<>();

   public CloverSwordAbility(
      String requiresMode,
      String kind,
      double launch,
      double arrival,
      double distance,
      double height,
      double impactForward,
      double impactRight,
      double radius,
      double flankOffset
   ) {
      this(requiresMode, kind, launch, arrival, distance, height, impactForward, impactRight, radius, flankOffset, null);
   }

   @Nullable
   public static CloverSwordAbility of(String moveId) {
      return BY_MOVE.computeIfAbsent(moveId, id -> {
         try {
            return Optional.ofNullable(parse(CloverMoveDef.load(id).json()));
         } catch (IOException var2) {
            return Optional.empty();
         } catch (RuntimeException var3) {
            BlockClover.LOGGER.error("Move {}: its sword ability cannot be read", id, var3);
            return Optional.empty();
         }
      }).orElse(null);
   }

   @Nullable
   static CloverSwordAbility parse(JsonObject json) {
      if (!json.has("swordAbility")) {
         return null;
      } else {
         JsonObject a = json.getAsJsonObject("swordAbility");
         FlankTrackRules.Track track = a.has("track") && a.get("track").isJsonObject() ? parseTrack(a.getAsJsonObject("track")) : null;
         return new CloverSwordAbility(
            a.get("requiresMode").getAsString(),
            a.get("kind").getAsString(),
            num(a, "launch"),
            num(a, "arrival"),
            num(a, "distance"),
            num(a, "height"),
            num(a, "impactForward"),
            num(a, "impactRight"),
            num(a, "radius"),
            num(a, "flankOffset"),
            track
         );
      }
   }

   private static FlankTrackRules.Track parseTrack(JsonObject t) {
      FlankTrackRules.Track d = FlankTrackRules.Track.DEFAULT;
      return new FlankTrackRules.Track(
         num(t, "range", d.range()),
         num(t, "heightBand", d.heightBand()),
         num(t, "aimAssist", d.aimAssist()),
         num(t, "launch", d.launch()),
         num(t, "arrival", d.arrival()),
         (int)Math.round(num(t, "hitTick", d.hitTick())),
         (int)Math.round(num(t, "homingEndTicks", d.homingEndTicks())),
         num(t, "lead", d.lead()),
         num(t, "leadCap", d.leadCap()),
         num(t, "maxTrackStep", d.maxTrackStep()),
         num(t, "offset", d.offset()),
         num(t, "behind", d.behind()),
         num(t, "hitReach", d.hitReach()),
         num(t, "hitHalfAngle", d.hitHalfAngle()),
         num(t, "hitBelow", d.hitBelow()),
         num(t, "hitAbove", d.hitAbove()),
         num(t, "stopShort", d.stopShort()),
         num(t, "maxTravel", d.maxTravel())
      );
   }

   private static double num(JsonObject o, String key) {
      return num(o, key, 0.0);
   }

   private static double num(JsonObject o, String key, double fallback) {
      return o.has(key) ? o.get(key).getAsDouble() : fallback;
   }

   public double[] travel(double tick) {
      return this.travel(tick, this.distance, 1);
   }

   public boolean flank() {
      return this.kind.equals("flank");
   }

   public static int side(int seed) {
      return (seed & 1) == 0 ? 1 : -1;
   }

   private double progress(double tick) {
      return Math.clamp((tick - this.launch) / (this.arrival - this.launch), 0.0, 1.0);
   }

   public double[] travel(double tick, double targetDistance, int side) {
      double u = this.progress(tick);
      double p = u * u * (3.0 - 2.0 * u);
      if (this.flank()) {
         double lateral = this.track != null ? side * this.flankOffset * p : side * this.flankOffset * Math.sin(Math.PI * p / 2.0);
         return new double[]{lateral, 0.0, -Math.min(targetDistance, this.distance) * p};
      } else {
         return new double[]{0.0, this.kind.equals("slam") ? 4.0 * this.height * u * (1.0 - u) : 0.0, -this.distance * p};
      }
   }

   public double bodyYaw(double tick, int side) {
      if (!this.flank()) {
         return 0.0;
      } else {
         double u = this.progress(tick);
         double turn = Math.clamp((u * u * (3.0 - 2.0 * u) - 0.45) / 0.55, 0.0, 1.0);
         return side * Math.PI / 2.0 * turn * turn * (3.0 - 2.0 * turn);
      }
   }

   public boolean inFlankRange(Vec3 feet, Vec3 target) {
      double range = target.subtract(feet).horizontalDistance();
      double maxRange = this.track != null ? this.track.range() : this.distance;
      double maxHeight = this.track != null ? this.track.heightBand() : 1.0;
      return range > 0.0 && range <= maxRange && Math.abs(target.y - feet.y) <= maxHeight;
   }

   public Vec3 impactPoint(Vec3 feet, float yawDeg) {
      double yaw = Math.toRadians(yawDeg);
      return feet.add(
         -Math.sin(yaw) * this.impactForward - Math.cos(yaw) * this.impactRight, 0.0, Math.cos(yaw) * this.impactForward - Math.sin(yaw) * this.impactRight
      );
   }

   public Vec3 aim(Vec3 feet, double yawDeg) {
      double yaw = Math.toRadians(yawDeg);
      double d = this.distance + this.impactForward;
      return feet.add(-Math.sin(yaw) * d, 0.0, Math.cos(yaw) * d);
   }
}
