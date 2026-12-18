package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.YunoWindBladesMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.YunoKnifePayload;
import com.blockclover.quest.site.QuestTargets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class YunoBarrage {
   private final LivingEntity caster;
   private final CastStartPayload opening;
   private final int travel;
   private final CloverMoveSpace space;
   private final Vec3[] born = new Vec3[60];
   private final YunoKnifePayload.Knife[] snapshots = new YunoKnifePayload.Knife[60];
   private final CombatTable.ShapeRow tuning;
   private final float damage;

   YunoBarrage(LivingEntity caster, CastStartPayload opening, int travel) {
      this.caster = caster;
      this.opening = opening;
      this.travel = travel;
      this.space = new CloverMoveSpace(opening.origin().x, opening.origin().y, opening.origin().z, opening.yaw());
      this.tuning = CombatTable.get().moves().get("yuno_wind_blades_shower").getFirst();
      this.damage = (float)(this.tuning.damage() * Combat.moveScale(caster) / 60.0);
   }

   public void tick(int age, Supplier<Vec3> readAim) {
      int first = age - this.travel;
      if (first >= -5 && first <= YunoWindBladesMotion.launchOf(59) + 8 + 3) {
         Vec3 aim = first <= YunoWindBladesMotion.launchOf(59) ? readAim.get() : null;
         double[] feet = this.local(this.caster.position());
         double[] target = aim == null ? feet : this.local(aim);
         double yaw = Math.atan2(feet[0] - target[0], feet[2] - target[2]);
         ArrayList<YunoKnifePayload.Knife> changes = new ArrayList<>();

         for (int n = 0; n < 60; n++) {
            int tau = first - YunoWindBladesMotion.launchOf(n);
            if (tau == -5) {
               Vec3 eye = this.caster.getEyePosition();
               Vec3 materialize = this.world(YunoWindBladesMotion.origin(n, yaw, this.caster.position().subtract(aim).horizontalDistance(), feet));
               BlockHitResult block = SpellClip.clip((ServerLevel)this.caster.level(), eye, materialize, this.caster);
               this.born[n] = block.getType() == Type.MISS ? materialize : block.getLocation().subtract(materialize.subtract(eye).normalize().scale(0.02));
            } else if (tau == 0 && this.born[n] != null) {
               this.snapshots[n] = new YunoKnifePayload.Knife(n, this.born[n], this.world(YunoWindBladesMotion.mark(n, yaw, target)));
               changes.add(this.snapshots[n]);
            } else if (tau > 0 && tau <= 11 && this.snapshots[n] != null && this.snapshots[n].contact() == 0) {
               YunoKnifePayload.Knife hit = this.sweep(this.snapshots[n], tau);
               if (hit != null) {
                  this.snapshots[n] = hit;
                  changes.add(hit);
               }
            }
         }

         if (!changes.isEmpty()) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(this.caster, this.packet(changes), new CustomPacketPayload[0]);
         }
      }
   }

   private double[] local(Vec3 v) {
      return this.space.toLab(new double[]{v.x, v.y, v.z});
   }

   private Vec3 world(double[] v) {
      double[] at = this.space.toWorld(v);
      return new Vec3(at[0], at[1], at[2]);
   }

   private static double travelFraction(int tau) {
      double t = tau / 8.0;
      return (t < 0.25 ? 2.0 * t * t : t - 0.125) / 0.875;
   }

   @Nullable
   private YunoKnifePayload.Knife sweep(YunoKnifePayload.Knife knife, int tau) {
      ServerLevel level = (ServerLevel)this.caster.level();
      int age = this.travel + YunoWindBladesMotion.launchOf(knife.index()) + tau;
      Vec3 from = knife.origin().lerp(knife.end(), travelFraction(tau - 1));
      Vec3 to = knife.origin().lerp(knife.end(), travelFraction(tau));
      BlockHitResult block = SpellClip.clip(level, from, to, this.caster);
      boolean solid = block.getType() == Type.BLOCK;
      if (solid) {
         to = block.getLocation();
      }

      double radius = this.tuning.radius();
      AABB bounds = new AABB(from, to).inflate(radius);
      LivingEntity victim = null;
      Vec3 contact = to;
      double nearest = Double.POSITIVE_INFINITY;

      for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, bounds)) {
         if (Combat.canHarm(this.caster, entity) && entity.isAlive()) {
            AABB box = entity.getBoundingBox().inflate(radius);
            Vec3 point = box.contains(from) ? from : (Vec3)box.clip(from, to).orElse(null);
            if (point != null && from.distanceToSqr(point) < nearest) {
               victim = entity;
               contact = point;
               nearest = from.distanceToSqr(point);
            }
         }
      }

      QuestTargets.PathContact plate = this.caster instanceof ServerPlayer player ? QuestTargets.firstPathContact(player, from, contact, radius) : null;
      if (plate != null) {
         victim = null;
         contact = plate.point();
      }

      Vec3 ward = CloverNoelleCombat.intercept(this.caster, from, contact, "spell");
      if (ward != null) {
         return knife.stopped(ward, 3, age);
      } else {
         ClashContacts.Key key = new ClashContacts.Key(this.caster.getId(), "yuno_wind_blades_shower", this.opening.startTick(), knife.index());
         SpellCancel.Contact intercepted = SpellCancel.missile(
            this.caster,
            key,
            from,
            contact,
            radius,
            this.damage,
            knife.origin().distanceTo(knife.end()) * (travelFraction(tau) - travelFraction(tau - 1)),
            true
         );
         if (intercepted != null) {
            return knife.stopped(intercepted.at(), 3, age);
         } else {
            Vec3 end = contact;
            if (CloverMimosaCombat.spellPlants(
               this.caster,
               from,
               box -> HitShapes.swept(from, end, radius, box),
               this.damage,
               new HashMap<>(),
               tau,
               0,
               true,
               "yuno_wind_blades_shower",
               this.opening.startTick()
            )) {
               return knife.stopped(end, 1, age);
            } else if (plate != null && this.caster instanceof ServerPlayer playerx) {
               QuestTargets.onSpellContact(playerx, plate.prop());
               return knife.stopped(contact, 1, age);
            } else if (victim != null) {
               double knock = knife.index() == 59 ? this.tuning.knockback() : 0.0;
               if (knife.index() == 59) {
                  HitFeelKey.lastContact(this.caster);
               }

               Combat.strike(
                  this.caster,
                  victim,
                  new Strike(this.damage, this.tuning.stun(), knock, Strike.Kind.MOVE, 0.0, from),
                  "yuno_wind_blades_shower",
                  this.opening.startTick()
               );
               return knife.stopped(contact, 1, age);
            } else {
               return solid ? knife.stopped(to, block.getDirection() == Direction.UP ? 2 : 3, age) : null;
            }
         }
      }
   }

   private YunoKnifePayload packet(List<YunoKnifePayload.Knife> knives) {
      return new YunoKnifePayload(this.caster.getId(), this.opening.startTick(), knives);
   }

   public void track(ServerPlayer player) {
      List<YunoKnifePayload.Knife> latest = Arrays.stream(this.snapshots).filter(Objects::nonNull).toList();
      if (!latest.isEmpty()) {
         PacketDistributor.sendToPlayer(player, this.packet(latest), new CustomPacketPayload[0]);
      }
   }
}
