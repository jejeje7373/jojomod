package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.motion.SekkeCannonFlight;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class SekkeVolley {
   private final SekkeCast cast;
   private final int index;
   private final int fired;
   private final Entity target;
   private final SekkeCannonFlight.Flight flight;
   private SekkeCannonFlight.State state;
   private Vec3 sentTarget;
   private int age;

   private SekkeVolley(SekkeCast cast, int index, Entity target, SekkeCannonFlight.Flight flight) {
      this.cast = cast;
      this.index = index;
      this.target = target;
      this.flight = flight;
      this.fired = cast.age();
      this.state = flight.initial;
      this.sentTarget = feet(target);
   }

   private static Vec3 feet(Entity target) {
      if (target instanceof DrillProp prop) {
         return prop.getBoundingBox().getCenter().subtract(0.0, 1.1, 0.0);
      } else {
         return target == null ? null : target.position();
      }
   }

   static SekkeVolley launch(SekkeCast c, int shot) {
      CloverSekkeKit.Tracking rules = c.page.tracking();
      Vec3 muzzle = SekkeCannonFlight.muzzle(shot, c.feet, c.direction);
      SekkeCast.Touch breach = c.terrain(c.feet.add(0.0, 1.15, 0.0), muzzle, 0.0);
      AABB range = new AABB(c.feet, c.feet).inflate(rules.range());
      List<Entity> targets = new ArrayList<>(
         c.level
            .getEntitiesOfClass(
               LivingEntity.class,
               range,
               ex -> c.enemy(ex) && CloverLotusCombat.canTarget(c.owner, ex) && SpellClip.clear(c.level, muzzle, ex.getBoundingBox().getCenter(), c.owner)
            )
      );
      DrillProp aimed = null;
      if (c.owner instanceof ServerPlayer player) {
         if (shot == 0) {
            aimed = QuestTargets.practiceTarget(player, c.aim.get());
         }

         for (DrillProp prop : QuestTargets.candidates(player, range)) {
            if (prop.visibleFrom(c.owner, muzzle)) {
               targets.add(prop);
            }
         }
      }

      targets.sort(Comparator.comparingInt(Entity::getId));
      Entity best = null;

      for (int cap : new int[]{3, Integer.MAX_VALUE}) {
         double least = Double.POSITIVE_INFINITY;

         for (Entity e : targets) {
            if (c.assigned.getOrDefault(e.getId(), 0) < cap) {
               double score = SekkeCannonFlight.score(shot, c.feet, c.direction, feet(e), rules.range());
               if (e == aimed && Double.isFinite(score)) {
                  best = e;
                  break;
               }

               if (score < least) {
                  least = score;
                  best = e;
               }
            }
         }

         if (best != null) {
            break;
         }
      }

      double push = 1.0;
      SekkeCannonFlight.Flight flight = new SekkeCannonFlight.Flight(shot, c.feet, c.direction, feet(best), rules, push);

      for (int attempt = 0; best != null && shot != 7 && attempt < 12; attempt++) {
         List<Vec3> points = flight.predict(0, flight.initial, feet(best));
         double touch = firstAge(points, best.getBoundingBox().inflate(0.3125));
         if (touch < 0.0 || touch <= flight.hitAge() && touch >= flight.hitAge() - 1) {
            break;
         }

         push *= touch / (flight.hitAge() - 0.5);
         flight = new SekkeCannonFlight.Flight(shot, c.feet, c.direction, feet(best), rules, push);
      }

      if (best != null) {
         c.assigned.merge(best.getId(), 1, Integer::sum);
      }

      SekkeVolley ball = new SekkeVolley(c, shot, best, flight);
      SekkeVolley.Forecast path = ball.prediction();
      c.emit("fire", shot, muzzle, flight.initial.velocity().normalize(), best, path.points);
      if (breach != null) {
         ball.impact(breach, null);
         return null;
      } else {
         return ball;
      }
   }

   private static double firstAge(List<Vec3> points, AABB box) {
      for (int i = 1; i < points.size(); i++) {
         Vec3 a = points.get(i - 1);
         Vec3 b = points.get(i);
         Optional<Vec3> hit = box.clip(a, b);
         if (hit.isPresent()) {
            return i - 1 + Math.sqrt(a.distanceToSqr(hit.get()) / Math.max(1.0E-12, a.distanceToSqr(b)));
         }
      }

      return -1.0;
   }

   private SekkeVolley.Forecast prediction() {
      ArrayList<Vec3> points = new ArrayList<>();
      SekkeCannonFlight.State next = this.state;
      points.add(next.at());
      int max = this.flight.landAge() + 24;

      for (int i = this.age; i < max; i++) {
         SekkeCannonFlight.State previous = next;
         next = this.flight.next(i, next, this.sentTarget);
         SekkeCast.Touch surface = this.cast.terrain(previous.at(), next.at(), 0.3125);
         if (surface != null) {
            points.add(surface.pos());
            return new SekkeVolley.Forecast(List.copyOf(points), surface);
         }

         points.add(next.at());
      }

      return new SekkeVolley.Forecast(List.copyOf(points), null);
   }

   boolean step() {
      if (this.cast.age() <= this.fired + this.age) {
         return false;
      } else {
         Vec3 feet = null;
         if (this.target instanceof LivingEntity body && this.cast.enemy(body) && CloverLotusCombat.canTarget(this.cast.owner, body)) {
            feet = body.position();
         } else if (this.target instanceof DrillProp prop && prop.isPickable() && prop.visibleFrom(this.cast.owner)) {
            feet = feet(prop);
         }

         if (this.age >= 2
            && this.age < this.flight.freezeAge()
            && (feet == null != (this.sentTarget == null) || feet != null && this.sentTarget != null && feet.distanceToSqr(this.sentTarget) > 0.04)) {
            this.sentTarget = feet;
            this.cast.emit("steer", this.index, this.state.at(), this.state.velocity().normalize(), this.target, this.prediction().points);
         }

         if (this.age == this.flight.freezeAge()) {
            SekkeVolley.Forecast forecast = this.prediction();
            if (forecast.surface != null) {
               this.cast.emit("footprint", this.index, forecast.surface.pos(), this.state.velocity().normalize(), null, forecast.points);
            }
         }

         SekkeCannonFlight.State next = this.flight.next(this.age, this.state, feet);
         SekkeCast.Touch touch = this.cast.first(this.state.at(), next.at(), 0.3125);
         Vec3 end = touch == null ? next.at() : touch.pos();
         ClashContacts.Key key = new ClashContacts.Key(this.cast.owner.getId(), this.cast.page.move(), this.cast.start, this.index);
         SpellCancel.Contact contact = SpellCancel.missile(
            this.cast.owner,
            key,
            this.state.at(),
            end,
            0.3125,
            this.cast.page.hit().damage() * CloverMagnaCombat.power(this.cast.owner),
            this.state.at().distanceTo(next.at()),
            !this.cast.cutFired
         );
         if (contact != null) {
            if (!contact.reflected()) {
               this.cast.cutFired = true;
            }

            this.cast.emit("expired", this.index, contact.at(), this.state.velocity().normalize(), null);
            return true;
         } else {
            this.age++;
            if (touch != null) {
               this.impact(touch, touch.body());
               return true;
            } else {
               this.state = next;
               if (this.age < this.flight.landAge() + 24 && !(this.state.at().y < this.cast.level.getMinY())) {
                  return false;
               } else {
                  this.cast.emit("expired", this.index, this.state.at(), this.state.velocity().normalize(), null);
                  return true;
               }
            }
         }
      }
   }

   private void impact(SekkeCast.Touch hit, Entity victim) {
      Vec3 direction = this.state.velocity().normalize();
      Vec3 pos = hit.pos();
      this.cast.emit(victim == null ? "ground" : "body", this.index, pos, direction, victim);
      if (victim != null) {
         this.damage(victim, this.cast.page.hit().damage(), pos);
      } else {
         double radius = this.index == 7 ? this.cast.page.splash().lobRadius() : this.cast.page.splash().radius();
         Vec3 outside = pos.subtract(direction.scale(0.06));
         if (this.cast.owner instanceof ServerPlayer player) {
            for (DrillProp prop : QuestTargets.candidates(player, new AABB(pos, pos).inflate(radius))) {
               if (HitShapes.sphere(pos, radius, prop.getBoundingBox()) && prop.visibleFrom(this.cast.owner, outside)) {
                  this.damage(prop, this.cast.page.splash().damage(), pos);
               }
            }
         }

         for (LivingEntity e : this.cast.level.getEntitiesOfClass(LivingEntity.class, new AABB(pos, pos).inflate(radius), this.cast::enemy)) {
            if (e.getBoundingBox().distanceToSqr(pos) <= radius * radius
               && SpellClip.clear(this.cast.level, outside, e.getBoundingBox().getCenter(), this.cast.owner)) {
               this.damage(e, this.cast.page.splash().damage(), pos);
            }
         }
      }
   }

   private void damage(Entity e, double amount, Vec3 source) {
      double used = this.cast.damage.getOrDefault(e.getId(), 0.0);
      amount = Math.min(amount, this.cast.page.hit().volleyDamageCapPerTarget() - used);
      if (!(amount <= 0.0)) {
         this.cast.damage.put(e.getId(), used + amount);
         this.cast.strike(e, amount, source, 0.0);
      }
   }

   private record Forecast(List<Vec3> points, SekkeCast.Touch surface) {
   }
}
