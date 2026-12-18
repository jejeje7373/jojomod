package com.blockclover.combat;

import com.blockclover.combat.ai.FootworkRules;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.KnightLightMotion;
import com.blockclover.network.CastStartPayload;
import com.google.gson.JsonArray;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record TellShape(TellShape.Kind kind, Vec3 origin, float yaw, double length, double radius, double halfAngle) {
   public static final double BAND = 2.5;
   public static final double MAX = 32.0;
   public static final double RING_HEIGHT = 0.8;

   public TellShape(TellShape.Kind kind, Vec3 origin, float yaw, double length, double radius, double halfAngle) {
      length = Mth.clamp(Double.isFinite(length) ? length : 0.0, 0.0, 32.0);
      radius = Mth.clamp(Double.isFinite(radius) ? radius : 0.0, 0.0, 32.0);
      halfAngle = Mth.clamp(Double.isFinite(halfAngle) ? halfAngle : 0.0, 0.0, 180.0);
      yaw = Float.isFinite(yaw) ? Mth.wrapDegrees(yaw) : 0.0F;
      origin = origin != null && origin.isFinite() ? origin : Vec3.ZERO;
      this.kind = kind;
      this.origin = origin;
      this.yaw = yaw;
      this.length = length;
      this.radius = radius;
      this.halfAngle = halfAngle;
   }

   public static TellShape circle(Vec3 centre, double radius) {
      return new TellShape(TellShape.Kind.CIRCLE, centre, 0.0F, 0.0, radius, 0.0);
   }

   public static TellShape ring(Vec3 centre, double outer, double inner) {
      return new TellShape(TellShape.Kind.CIRCLE, centre, 0.0F, inner, outer, 0.0);
   }

   public static TellShape line(Vec3 from, Vec3 to, double radius) {
      return new TellShape(TellShape.Kind.LINE, from, yawTo(from, to), Math.hypot(to.x - from.x, to.z - from.z), radius, 0.0);
   }

   public static TellShape line(Vec3 from, float yaw, double length, double radius) {
      return new TellShape(TellShape.Kind.LINE, from, yaw, length, radius, 0.0);
   }

   public static TellShape cone(Vec3 apex, float yaw, double length, double halfAngle) {
      return new TellShape(TellShape.Kind.CONE, apex, yaw, length, 0.0, halfAngle);
   }

   public static TellShape spell(CombatTable.ShapeRow row, CastStartPayload locked) {
      boolean onAim = row.params().has("at") && row.params().get("at").getAsString().equals("aim");
      Vec3 o = onAim ? new Vec3(locked.aim().x, locked.groundY(), locked.aim().z) : locked.origin();
      float yaw = locked.yaw();
      double right = param(row, "right");
      double ahead = param(row, "ahead");
      if (right != 0.0 || ahead != 0.0) {
         o = o.add(FootworkRules.direction(yaw).scale(ahead)).add(FootworkRules.direction(yaw + 90.0F).scale(right));
      }

      yaw += (float)param(row, "turn");
      double near = row.params().has("near") ? row.params().get("near").getAsDouble() : 0.0;
      double length = row.params().has("length") ? row.params().get("length").getAsDouble() : (row.kind().equals("circle") ? 0.0 : Double.NaN);
      if (Double.isNaN(length)) {
         throw new IllegalArgumentException("a " + row.kind() + " row needs params.length");
      } else {
         String var13 = row.kind();

         return switch (var13) {
            case "line" -> line(o.add(FootworkRules.direction(yaw).scale(near)), yaw, Math.max(0.0, length - near), row.radius());
            case "cone" -> cone(o, yaw, length, row.params().has("angle") ? row.params().get("angle").getAsDouble() : 45.0);
            default -> param(row, "inner") > 0.0 ? ring(o, row.radius(), param(row, "inner")) : circle(o, row.radius());
         };
      }
   }

   public static boolean reaims(CombatTable.ShapeRow row) {
      return row.params().has("reaim") && row.params().get("reaim").getAsBoolean();
   }

   @Nullable
   public Vec3[] piece(CombatTable.ShapeRow row, CastStartPayload locked, double hit, double tick) {
      if (!row.params().has("cut")) {
         return null;
      } else if (row.params().get("cut").getAsString().equals("beam")) {
         Vec3 muzzle = this.origin.add(0.0, contactHeight(row), 0.0);
         return tick < hit ? null : new Vec3[]{muzzle, muzzle.add(FootworkRules.direction(this.yaw).scale(this.length))};
      } else {
         JsonArray fly = row.params().getAsJsonArray("fly");
         double ticks = fly.get(0).getAsDouble();
         double a = (tick - 1.0 - hit) / ticks + 1.0;
         double b = (tick - hit) / ticks + 1.0;
         if (!(b <= 0.0) && !(a >= 1.0)) {
            if (!locked.moveId().startsWith("knight_judgment_swords_") && !locked.moveId().equals("knight_arrows_of_judgment")) {
               Vec3 top = locked.origin().add(0.0, fly.get(1).getAsDouble(), 0.0);
               return new Vec3[]{top.lerp(this.origin, Math.max(0.0, a) * Math.max(0.0, a)), top.lerp(this.origin, Math.min(1.0, b) * Math.min(1.0, b))};
            } else {
               CloverMoveSpace space = new CloverMoveSpace(locked.origin().x, locked.groundY(), locked.origin().z, locked.yaw());
               return new Vec3[]{this.lightTip(row, space, tick - 1.0, hit, ticks), this.lightTip(row, space, tick, hit, ticks)};
            }
         } else {
            return null;
         }
      }
   }

   private Vec3 lightTip(CombatTable.ShapeRow row, CloverMoveSpace space, double tick, double hit, double flight) {
      double u = Math.clamp((tick - hit + flight) / flight, 0.0, 1.0);
      boolean sword = row.hit().startsWith("sword");
      double[] start;
      if (sword) {
         int strike = row.hit().charAt(5) - '1';
         int k = KnightLightMotion.swordIndex(strike);
         start = KnightLightMotion.crownTip(k, tick);
         u *= u;
      } else {
         start = new double[]{0.0, 6.0 + 0.12 * Math.sin(0.45 * (hit - flight)), -0.6};
      }

      double[] p = space.toWorld(start);
      return new Vec3(p[0], p[1], p[2]).lerp(sword ? this.origin : this.origin.add(0.0, -0.25, 0.0), u);
   }

   public double pieceRadius() {
      return Math.min(this.radius, 0.6);
   }

   private static double param(CombatTable.ShapeRow row, String key) {
      return row.params().has(key) ? row.params().get(key).getAsDouble() : 0.0;
   }

   private static float yawTo(Vec3 from, Vec3 to) {
      return (float)Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
   }

   public static double contactHeight(CombatTable.ShapeRow row) {
      return row.params().has("beamHeight") ? param(row, "beamHeight") : 1.2;
   }

   public boolean hits(CombatTable.ShapeRow row, AABB box) {
      if (row.params().has("beamHeight")) {
         double beamY = this.origin.y + contactHeight(row);
         if (box.minY > beamY + this.radius || box.maxY < beamY - this.radius) {
            return false;
         }

         Vec3 forward = FootworkRules.direction(this.yaw);
         double along = box.getCenter().subtract(this.origin).dot(forward);
         double half = (Math.abs(forward.x) * box.getXsize() + Math.abs(forward.z) * box.getZsize()) * 0.5;
         if (along < -half || along > this.length + half) {
            return false;
         }
      }

      return this.hits(box);
   }

   public boolean hits(AABB box) {
      if (!(box.minY > this.origin.y + (this.kind == TellShape.Kind.CIRCLE && this.length > 0.0 ? 0.8 : 2.5)) && !(box.maxY < this.origin.y - 2.5)) {
         double half = (box.getXsize() + box.getZsize()) * 0.25;
         return this.distance((box.minX + box.maxX) * 0.5, (box.minZ + box.maxZ) * 0.5) <= half;
      } else {
         return false;
      }
   }

   public double distance(double x, double z) {
      double dx = x - this.origin.x;
      double dz = z - this.origin.z;
      double r = Math.toRadians(this.yaw);
      double ahead = -Math.sin(r) * dx + Math.cos(r) * dz;
      double side = Math.abs(Math.cos(r) * dx + Math.sin(r) * dz);

      return switch (this.kind) {
         case CIRCLE -> this.length > 0.0 ? Math.max(Math.hypot(dx, dz) - this.radius, this.length - Math.hypot(dx, dz)) : Math.hypot(dx, dz) - this.radius;
         case LINE -> Math.hypot(ahead - Mth.clamp(ahead, 0.0, this.length), side) - this.radius;
         case CONE -> {
            double d = Math.hypot(dx, dz);
            double a = Math.toRadians(this.halfAngle);
            double off = Math.atan2(side, ahead) - a;
            double edge = off <= 0.0 ? -d * Math.sin(Math.min(Math.PI / 2, -off)) : d * Math.sin(Math.min(Math.PI / 2, off));
            yield Math.max(edge, d - this.length);
         }
      };
   }

   void write(FriendlyByteBuf buf) {
      buf.writeEnum(this.kind);
      buf.writeDouble(this.origin.x);
      buf.writeDouble(this.origin.y);
      buf.writeDouble(this.origin.z);
      buf.writeFloat(this.yaw);
      buf.writeFloat((float)this.length);
      buf.writeFloat((float)this.radius);
      buf.writeFloat((float)this.halfAngle);
   }

   static TellShape read(FriendlyByteBuf buf) {
      return new TellShape(
         (TellShape.Kind)buf.readEnum(TellShape.Kind.class),
         new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
         buf.readFloat(),
         buf.readFloat(),
         buf.readFloat(),
         buf.readFloat()
      );
   }

   public static enum Kind {
      CIRCLE,
      LINE,
      CONE;
   }
}
