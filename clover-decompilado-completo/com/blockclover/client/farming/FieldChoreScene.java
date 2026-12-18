package com.blockclover.client.farming;

import com.blockclover.client.character.ClientEatingPose;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.farming.kitchen.KitchenView;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.worldgen.HageWorld;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

final class FieldChoreScene {
   private static final float TAU = (float) (Math.PI * 2);
   private static final Map<Integer, FieldChoreScene.Release> waterOrigins = new HashMap<>();
   private static final Map<FarmSites.Row, FieldChoreScene.RowBounds> rowBounds = new IdentityHashMap<>();
   final Minecraft mc;
   final Vec3 eye;
   final float partial;
   final double tick;
   private final float time;
   private static final double SHADOW_MARGIN = 4.0;

   static void clear() {
      waterOrigins.clear();
      rowBounds.clear();
   }

   private FieldChoreScene(Minecraft mc, Vec3 eye, float partial) {
      this.mc = mc;
      this.eye = eye;
      this.partial = partial;
      this.tick = (double)mc.level.getGameTime() + partial;
      this.time = (float)(this.tick / 20.0 % 4096.0);
   }

   static void frame(Minecraft mc, Vec3 eye, float partial) {
      FieldChoreScene scene = new FieldChoreScene(mc, eye, partial);
      boolean hage = mc.level.dimension() == HageWorld.LEVEL;
      Map<Integer, FarmMotionPayload> motions = ClientFarming.motions();
      waterOrigins.entrySet().removeIf(e -> !e.getValue().cast().equals(motions.get(e.getKey())));
      double viewCos = viewCos(mc);
      if (hage) {
         for (FarmSites.Row row : FarmSites.rows()) {
            if (!(eye.distanceToSqr(row.basket()) > 2304.0) && mc.level.isLoaded(BlockPos.containing(row.basket())) && inView(mc, eye, row, viewCos)) {
               FarmMotionPayload selected = ClientFarming.motion(mc.player.getId());
               if (!matches(selected, row)) {
                  selected = null;
               }

               if (selected == null) {
                  for (FarmMotionPayload visitor : motions.values()) {
                     if (matches(visitor, row)) {
                        selected = visitor;
                        break;
                     }
                  }
               }

               scene.bed(row, selected);
            }
         }
      }

      for (FarmMotionPayload motion : motions.values()) {
         if (motion.startTick() >= 0L) {
            Entity actor = mc.level.getEntity(motion.entityId());
            if (actor != null && !actor.isInvisible() && !(eye.distanceToSqr(actor.position()) > 2304.0)) {
               float elapsed = (float)(scene.tick - motion.startTick());
               if (!(elapsed < 0.0F)) {
                  if (motion.task().equals("consume")) {
                     if (elapsed < motion.ticks()) {
                        scene.meal(actor, motion.crop(), elapsed / motion.ticks());
                     }
                  } else if (hage && !motion.task().equals("cook") && motion.ticks() > 0 && elapsed < 3 * motion.ticks()) {
                     FarmSites.Row rowx = FarmSites.row(motion.site(), motion.crop());
                     if (rowx != null) {
                        scene.chore(actor, rowx, motion, elapsed / motion.ticks());
                     }
                  }
               }
            }
         }
      }

      if (hage && eye.distanceToSqr(Vec3.atCenterOf(FarmSites.STOVE)) < 2304.0 && FarmSites.stovePresent(mc.level)) {
         KitchenCookPayload cook = KitchenCooks.shown();
         KitchenScene.draw(scene, cook == null ? null : KitchenView.of(KitchenPlan.plans().get(cook.recipe()), cook, scene.tick), scene.tick, cook);
      }
   }

   private static double viewCos(Minecraft mc) {
      Camera camera = mc.gameRenderer.mainCamera();
      double fov = camera.getFov() > 1.0F ? camera.getFov() : ((Integer)mc.options.fov().get()).intValue();
      double tanV = Math.tan(Math.toRadians(fov) / 2.0);
      double tanH = tanV * mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
      return 1.0 / Math.sqrt(1.0 + tanV * tanV + tanH * tanH);
   }

   private static FieldChoreScene.RowBounds bounds(FarmSites.Row row) {
      FieldChoreScene.RowBounds b = rowBounds.get(row);
      if (b != null) {
         return b;
      } else {
         Vec3 low = row.basket();
         Vec3 high = row.basket();

         for (Vec3 p : new Vec3[]{row.pail(), row.ripe().get(0), row.ripe().get(1), row.ripe().get(2), row.work().get(0), row.work().get(1), row.work().get(2)}) {
            low = min(low, p);
            high = max(high, p);
         }

         double cx = (low.x + high.x) * 0.5;
         double cy = (low.y + high.y) * 0.5;
         double cz = (low.z + high.z) * 0.5;
         double dx = high.x - low.x;
         double dy = high.y - low.y;
         double dz = high.z - low.z;
         b = new FieldChoreScene.RowBounds(cx, cy, cz, Math.sqrt(dx * dx + dy * dy + dz * dz) * 0.5 + 1.0 + 4.0);
         rowBounds.put(row, b);
         return b;
      }
   }

   private static boolean inView(Minecraft mc, Vec3 eye, FarmSites.Row row, double viewCos) {
      FieldChoreScene.RowBounds b = bounds(row);
      double tx = b.cx - eye.x;
      double ty = b.cy - eye.y;
      double tz = b.cz - eye.z;
      double distance = Math.sqrt(tx * tx + ty * ty + tz * tz);
      if (distance <= b.radius) {
         return true;
      } else {
         Vector3fc look = mc.gameRenderer.mainCamera().forwardVector();
         double cos = (tx * look.x() + ty * look.y() + tz * look.z()) / distance;
         double widen = Math.asin(b.radius / distance);
         double view = Math.acos(Math.clamp(viewCos, -1.0, 1.0));
         return view + widen >= Math.PI || cos >= Math.cos(view + widen);
      }
   }

   private static Vec3 min(Vec3 a, Vec3 b) {
      return new Vec3(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z));
   }

   private static Vec3 max(Vec3 a, Vec3 b) {
      return new Vec3(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z));
   }

   private static boolean matches(FarmMotionPayload job, FarmSites.Row row) {
      return job != null && job.site().equals(row.site()) && job.crop().equals(row.crop());
   }

   Matrix4f at(Vec3 p) {
      return new Matrix4f().translation((float)(p.x - this.eye.x), (float)(p.y - this.eye.y), (float)(p.z - this.eye.z));
   }

   private float light(Vec3 p) {
      return 0.28F + 0.72F * this.mc.level.getMaxLocalRawBrightness(BlockPos.containing(p.add(0.0, 0.2, 0.0))) / 15.0F;
   }

   int packed(Vec3 p) {
      BlockPos pos = BlockPos.containing(p.x, p.y + 0.2, p.z);
      return LightCoordsUtil.pack(this.mc.level.getBrightness(LightLayer.BLOCK, pos), this.mc.level.getBrightness(LightLayer.SKY, pos));
   }

   private void place(String name, Vec3 p, float light) {
      if (FieldArtwork.lit(name)) {
         FieldArtwork.lit(name, this.at(p), this.packed(p), 1.0F, 1.0F, 1.0F, 0.0F);
      } else {
         FieldArtwork.model(name, this.at(p), light);
      }
   }

   private void piece(String name, Vec3 p, float x, float y, float z, float light) {
      if (x > 0.0F && y > 0.0F && z > 0.0F) {
         FieldArtwork.model(name, this.at(p).scale(x, y, z), light);
      }
   }

   private static float clamp(double d) {
      return (float)Math.clamp(d, 0.0, 1.0);
   }

   private static float smooth(double d) {
      float k = clamp(d);
      return k * k * (3.0F - 2.0F * k);
   }

   private static float sin(double d) {
      return (float)Math.sin(d);
   }

   private static float cos(double d) {
      return (float)Math.cos(d);
   }

   private static boolean done(FarmMotionPayload job, String task, int cell, int progress) {
      if (job == null) {
         return false;
      } else {
         for (int j = 0; j <= Math.min(2, job.step()); j++) {
            if (FarmCatalog.task(job.rotation(), j).equals(task)) {
               return j < job.step() || cell < progress;
            }
         }

         return false;
      }
   }

   private void bed(FarmSites.Row row, FarmMotionPayload job) {
      float shade = this.light(row.basket());
      this.place("basket", row.basket().add(0.0, -0.025, 0.0), shade);
      this.place("pail", row.pail(), shade);
      double cells = job != null && job.startTick() >= 0L && job.ticks() > 0 ? Math.clamp((this.tick - job.startTick()) / job.ticks(), 0.0, 3.0) : 0.0;
      int progress = (int)cells;

      for (int i = 0; i < 3; i++) {
         Vec3 work = row.work().get(i);
         Vec3 ripe = row.ripe().get(i);
         boolean pulled = job != null && job.startTick() >= 0L && i == progress && cells - i > (job.task().equals("weed") ? 0.25 : 0.38);
         this.place("soil_turned", ripe.add(0.0, 0.024, 0.0), shade);
         if (job == null || !job.task().equals("harvest") || i >= progress && !pulled) {
            this.place(row.crop() + "_ripe_" + i, ripe, shade);
         }

         if (job != null || ClientFarming.nearby == row) {
            boolean sown = done(job, "sow", i, progress);
            String soil = done(job, "water", i, progress)
               ? "soil_wet"
               : (!sown && !done(job, "hoe", i, progress) && !done(job, "weed", i, progress) ? "soil_dry" : "soil_turned");
            this.place(soil, work.add(0.0, 0.024, 0.0), shade);
            if (sown) {
               this.place(row.crop() + "_sprout_" + i, work, shade);
            }

            if (job != null && job.task().equals("weed") && i >= progress && !pulled) {
               this.place("weed_ripe_" + i, work, shade);
            }
         }
      }
   }

   private void chore(Entity actor, FarmSites.Row row, FarmMotionPayload job, float cells) {
      int i = (int)cells;
      float f = cells - i;
      String task = job.task();
      String crop = row.crop();
      List<Vec3> line = task.equals("harvest") ? row.ripe() : row.work();
      Vec3 p = line.get(i);
      float shade = this.light(p);

      String tool = switch (task) {
         case "hoe" -> "hoe";
         case "sow" -> "scoop";
         case "harvest" -> {
            switch (crop) {
               case "wheat":
                  yield "sickle";
               case "moguro":
                  yield "shears";
               default:
                  yield "spade";
            }
         }
         default -> "";
      };
      float impact = smooth((f - 0.2) / 0.14) * (1.0F - smooth((f - 0.43) / 0.17)) + smooth((f - 0.67) / 0.14) * (1.0F - smooth((f - 0.84) / 0.16));
      Vec3 lip = p.add(0.0, 0.6, 0.0);
      if (!tool.isEmpty()) {
         Vec3 along = line.get(1).subtract(line.get(0));
         float yaw = (float)Math.atan2(along.x, along.z);
         float roll = -0.54F - impact * 0.42F;
         float pitch = 0.12F + sin(f * Math.PI * 4.0 - 0.65) * 0.16F;
         double lift = (tool.equals("spade") ? 0.22 : 0.2) + (1.0F - impact) * 0.71;
         if (tool.equals("hoe")) {
            roll = -0.43F - impact * 0.24F;
            lift = 0.046 + (1.0F - impact) * 0.71;
         }

         if (tool.equals("shears")) {
            roll = -0.91F - impact * 0.14F;
            lift = 0.59 + (1.0F - impact) * 0.36;
         }

         if (tool.equals("scoop")) {
            pitch -= 0.76F * smooth(f / 0.25) * (1.0F - smooth((f - 0.65) / 0.24));
            lift = 0.52 + (1.0F - impact) * 0.18;
         }

         Quaternionf facing = new Quaternionf().rotationXYZ(pitch, yaw + 0.45F, roll);
         Vec3 origin = p.add(0.1 * cos(f * (float) (Math.PI * 2)), lift, 0.0);
         if (tool.equals("hoe")) {
            facing.rotateY((float) (-Math.PI / 2));
            Vector3f contact = facing.transform(new Vector3f(0.0F, -0.069F, -0.393F));
            origin = origin.subtract(contact.x, contact.y, contact.z);
         }

         if (i > 0 && f < 0.18) {
            origin = origin.add(line.get(i - 1).subtract(p).scale(1.0F - smooth(f / 0.18)));
         }

         Matrix4f transform = this.at(origin).rotate(facing);
         FieldArtwork.model(tool, transform, shade);
         float seconds = job.ticks() / 20.0F;
         float strength = (i == 0 ? smooth(f * seconds / 0.16) : 1.0F) * (i == 2 ? smooth((1.0F - f) * seconds / 0.18) : 1.0F);
         FieldArtwork.aura(tool, transform, this.time, impact, strength);
         Vector3f edge = facing.transform(new Vector3f(0.0F, 0.033F, -0.2F));
         lip = origin.add(edge.x, edge.y, edge.z);
      }

      if (task.equals("hoe") || task.equals("harvest")) {
         for (int j = 0; j < 12; j++) {
            double u = (f - (j < 6 ? 0.32 : 0.74) - j % 3 * 0.026) / 0.24;
            if (!(u <= 0.0) && !(u >= 1.0)) {
               float k = (float)((1.0 - u) * 0.086);
               this.piece("clod", p.add(sin(j * 2.4) * u * 0.55, 0.1 + sin(Math.PI * u) * 0.34, cos(j * 2.4) * u * 0.44), k, k * 0.72F, k, shade);
            }
         }

         if (task.equals("hoe")) {
            for (int jx = 0; jx < 4; jx++) {
               double u = clamp((f - (f > 0.63 ? 0.72 : 0.29) - jx * 0.009) / 0.18);
               float k = 0.041F * sin(Math.PI * u);
               this.piece("mote", p.add(sin(jx * 2.4) * u * 0.22, 0.063 + sin(Math.PI * u) * 0.11, cos(jx * 2.4) * u * 0.22), k, k * 0.66F, k, 1.0F);
            }
         }
      }

      if (task.equals("sow")) {
         for (int jx = 0; jx < 16; jx++) {
            if (!(f < jx % 5 * 0.065 + 0.1)) {
               double u = clamp((f - jx % 5 * 0.065 - 0.1) / 0.53);
               Vec3 seed = lip.lerp(p.add((jx % 4 - 1.5) * 0.11, 0.075, (jx / 4 - 1.5) * 0.13), u).add(0.0, 0.21 * sin(Math.PI * u), 0.0);
               this.piece("seed", seed, 0.039F, 0.027F, 0.047F, shade);
            }
         }
      }

      if (task.equals("water")) {
         Vec3 start = i == 0
            ? waterOrigins.computeIfAbsent(actor.getId(), id -> new FieldChoreScene.Release(job, this.castPoint(actor))).point()
            : row.pail().add(0.0, 0.52, 0.0);
         float fly = smooth((f - 0.32) / 0.26);
         Vec3 at = start.lerp(p.add(0.0, 1.38, 0.0), fly).add(0.0, sin(fly * Math.PI) * 0.28, 0.0);
         float k = (0.35F + 0.65F * smooth(f / 0.24)) * (1.0F - smooth((f - 0.52) / 0.17));
         if (k > 0.0F) {
            this.piece("water_" + (int)(this.time * 7.0F) % 6, at, k, k, k, 1.0F);
         }

         for (int jxx = 0; jxx < 46; jxx++) {
            float u = (float)((f - 0.49 - jxx % 9 * 0.018) / 0.31);
            if (!(u <= 0.0F) && !(u >= 1.0F)) {
               double radius = (0.19 + 0.53 * (jxx * 0.618 % 1.0)) * clamp(u * 1.9);
               float s = (0.02F + 0.011F * (jxx % 3)) * sin(Math.PI * u);
               this.piece(
                  "drop",
                  p.add(sin(jxx * 2.4) * radius, 1.38 * (1.0F - u) + 0.3 * sin(Math.PI * u), cos(jxx * 2.4) * radius),
                  s,
                  s * (1.8F + u * 2.0F),
                  s,
                  1.0F
               );
            }
         }
      }

      if (task.equals("weed") && f > 0.25) {
         Matrix4f tr = this.at(p.add(0.0, 0.7 * smooth((f - 0.25) / 0.45), 0.0))
            .rotateZ(sin(f * (float) (Math.PI * 2) * 3.0F) * 0.22F)
            .scale(1.0F - smooth((f - 0.76) / 0.24));
         FieldArtwork.model("weed_ripe_" + i, tr, shade);
      }

      if (task.equals("harvest") && f > 0.38) {
         float u = smooth((f - 0.38) / 0.54);
         Vec3 loot = p.lerp(row.basket(), u).add(0.0, 0.19 + 0.22 * u + sin(Math.PI * u) * 0.98, 0.0);
         FieldArtwork.model(
            "icon_" + crop,
            this.at(loot).rotate(this.mc.gameRenderer.mainCamera().rotation()).rotateZ(sin(u * Math.PI) * 0.32F).scale(0.56F * (1.0F - 0.43F * u)),
            shade
         );
      }
   }

   private Vec3 castPoint(Entity actor) {
      if (actor == this.mc.getCameraEntity() && !this.mc.gameRenderer.mainCamera().isDetached()) {
         Vector3f offset = this.mc.gameRenderer.mainCamera().rotation().transform(new Vector3f(0.015F, -0.11F, -0.93F));
         return this.eye.add(offset.x, offset.y, offset.z);
      } else {
         double yaw = Math.toRadians(actor.getViewYRot(this.partial));
         return actor.getPosition(this.partial).add(-Math.sin(yaw) * 0.53, 1.18, Math.cos(yaw) * 0.53);
      }
   }

   private void meal(Entity actor, String id, float f) {
      boolean first = actor == this.mc.getCameraEntity() && !this.mc.gameRenderer.mainCamera().isDetached();
      boolean drink = id.equals("moguro_juice");
      float reach = smooth(f / 0.3) * (1.0F - smooth((f - (drink ? 0.66 : 0.58)) / (drink ? 0.27 : 0.35)));
      float tilt = (drink ? 1.91F : 0.22F) * smooth((f - 0.22) / (drink ? 0.17 : 0.19)) * (1.0F - smooth((f - (drink ? 0.61 : 0.53)) / (drink ? 0.14 : 0.15)));
      Quaternionf facing = first
         ? new Quaternionf(this.mc.gameRenderer.mainCamera().rotation())
         : new Quaternionf().rotateY((float)Math.toRadians(180.0F - actor.getViewYRot(this.partial)));
      Vec3 head = first ? this.eye : actor.getEyePosition(this.partial);
      ClientEatingPose.HandSnapshot posed = first ? null : ClientEatingPose.hand(actor.getId(), this.tick);
      Vec3 lip;
      Vec3 p;
      Quaternionf rotation;
      Vector3f axis;
      if (posed != null) {
         lip = posed.mouth();
         float thirdTilt = (drink ? 1.05F : 0.18F)
            * smooth((f - 0.22) / (drink ? 0.17 : 0.19))
            * (1.0F - smooth((f - (drink ? 0.61 : 0.53)) / (drink ? 0.14 : 0.15)));
         Vector3f toMouthVec = new Vector3f((float)(lip.x - posed.palm().x), (float)(lip.y - posed.palm().y), (float)(lip.z - posed.palm().z));
         Vector3f horiz = new Vector3f(toMouthVec.x, 0.0F, toMouthVec.z);
         if (horiz.lengthSquared() < 1.0E-5F) {
            horiz.set(facing.transform(new Vector3f(posed.left() ? 0.7F : -0.7F, 0.0F, 0.7F)));
         }

         horiz.normalize();
         axis = new Vector3f(horiz).mul(sin(thirdTilt)).add(0.0F, cos(thirdTilt), 0.0F).normalize();
         rotation = new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), axis).rotateY((float)Math.toRadians(180.0F - actor.getViewYRot(this.partial)));
         double dist = toMouthVec.length();
         Vec3 nudge = dist > 0.001 ? lip.subtract(posed.palm()).scale(Math.min(0.045, dist * 0.25) / dist) : Vec3.ZERO;
         float stem = drink ? 0.06F + reach * 0.04F : -0.015F;
         p = posed.palm().add(nudge).subtract(axis.x * stem, axis.y * stem, axis.z * stem);
      } else {
         Vector3f rest = facing.transform(first ? new Vector3f(0.31F, -0.29F, -0.61F) : new Vector3f(0.34F, -0.39F, -0.3F));
         Vector3f mouth = facing.transform(first ? new Vector3f(0.06F, -0.115F, drink ? -0.46F : -0.32F) : new Vector3f(0.02F, -0.09F, -0.16F));
         Vector3f outward = facing.transform(new Vector3f(0.88F, 0.0F, -0.47F)).normalize();
         Vec3 hand = head.add(rest.x, rest.y, rest.z);
         lip = head.add(mouth.x, mouth.y, mouth.z);
         Vec3 raised = lip.add(outward.x * 0.06, drink ? 0.039 : -0.046, outward.z * 0.06);
         axis = new Vector3f(outward).mul(-sin(tilt)).add(0.0F, cos(tilt), 0.0F).normalize();
         rotation = new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), axis).rotateY((float)Math.toRadians(180.0F - actor.getViewYRot(this.partial)));
         float offset = (drink ? 0.205F : 0.055F) + reach * (drink ? 0.252F : 0.07F);
         p = hand.lerp(raised, reach).subtract(axis.x * offset, axis.y * offset, axis.z * offset);
      }

      FieldArtwork.lit((!drink && f > 0.49 ? "bitten_" : "meal_") + id, this.at(p).rotate(rotation), this.packed(head), 1.0F, 1.0F, 1.0F, 0.0F);
      if (drink && f > 0.385 && f < 0.635) {
         Vec3 spout = p.add(axis.x * 0.5, axis.y * 0.5, axis.z * 0.5);
         Vec3 stream = lip.subtract(spout);
         float k = 0.015F * smooth((f - 0.385) / 0.055) * (1.0F - smooth((f - 0.575) / 0.06));
         if (stream.length() > 0.001) {
            FieldArtwork.lit(
               "cube_juice",
               this.at(spout.lerp(lip, 0.5))
                  .rotate(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), stream.normalize().toVector3f()))
                  .scale(k, (float)stream.length(), k),
               this.packed(head),
               1.0F,
               1.0F,
               1.0F,
               0.0F
            );
         }
      }
   }

   private record Release(FarmMotionPayload cast, Vec3 point) {
   }

   private record RowBounds(double cx, double cy, double cz, double radius) {
   }
}
