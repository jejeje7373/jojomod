package com.blockclover.quest.site;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.combat.HitShapes;
import com.blockclover.worldgen.HageWorld;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class QuestTargets {
   private QuestTargets() {
   }

   public static List<DrillProp> candidates(ServerPlayer player, AABB bounds) {
      return player.level().dimension() == HageWorld.LEVEL && player.isAlive() && !player.isSpectator()
         ? player.level().getEntitiesOfClass(DrillProp.class, bounds, prop -> {
            return switch (prop.kind()) {
               case DUMMY, TARGET, SWING, CROW, MOTE -> prop.isAlive() && prop.isPickable() && prop.broadcastToPlayer(player);
               default -> false;
            };
         })
         : List.of();
   }

   public static double personalReach(double radius) {
      return Math.max(radius, 0.75) + 1.0;
   }

   public static boolean airborneDrill(DrillProp prop) {
      return prop.kind() == DrillProp.Kind.CROW || prop.kind() == DrillProp.Kind.MOTE;
   }

   @Nullable
   public static QuestTargets.PathContact firstPathContact(ServerPlayer player, Vec3 from, Vec3 to, double radius) {
      double assisted = personalReach(radius);
      double earliest = Double.POSITIVE_INFINITY;
      DrillProp first = null;

      for (DrillProp prop : candidates(player, new AABB(from, to).inflate(assisted))) {
         double t = HitShapes.firstSweep(from, to, airborneDrill(prop) ? assisted : radius, prop.getBoundingBox());
         if (!(t > 1.0) && prop.visibleFrom(player, from) && (first == null || t < earliest || t == earliest && prop.getId() < first.getId())) {
            first = prop;
            earliest = t;
         }
      }

      return first == null ? null : new QuestTargets.PathContact(first, from.lerp(to, earliest));
   }

   @Nullable
   public static DrillProp practiceTarget(ServerPlayer player, Vec3 aimedPoint) {
      return practiceTarget(player, aimedPoint, false);
   }

   @Nullable
   public static DrillProp practiceTarget(ServerPlayer player, Vec3 aimedPoint, boolean includeStraw) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return null;
      } else {
         AABB point = new AABB(aimedPoint, aimedPoint).inflate(1.0E-6);
         List<DrillProp> faces = player.level()
            .getEntitiesOfClass(
               DrillProp.class,
               point,
               prop -> (yardTarget(prop) || includeStraw && prop.kind() == DrillProp.Kind.DUMMY)
                  && prop.isAlive()
                  && prop.isPickable()
                  && prop.broadcastToPlayer(player)
                  && prop.visibleFrom(player)
            );
         if (faces.size() < 2) {
            return faces.isEmpty() ? null : faces.getFirst();
         } else {
            Vec3[] shoulder = CloverAimServer.ray(player);
            Vec3 from = shoulder == null ? player.getEyePosition() : shoulder[0];
            Vec3 to = aimedPoint.add(aimedPoint.subtract(from).normalize().scale(1.0E-6));
            DrillProp selected = null;
            double nearest = Double.POSITIVE_INFINITY;

            for (DrillProp face : faces) {
               Optional<Vec3> hit = face.getBoundingBox().clip(from, to);
               if (!hit.isEmpty()) {
                  double distance = from.distanceToSqr(hit.get());
                  if (distance < nearest) {
                     nearest = distance;
                     selected = face;
                  }
               }
            }

            return selected;
         }
      }
   }

   public static boolean onPracticeImpact(ServerPlayer player, DrillProp prop) {
      return player.level().dimension() == HageWorld.LEVEL && yardTarget(prop) && onSpellContact(player, prop);
   }

   private static boolean yardTarget(DrillProp prop) {
      return prop.kind() == DrillProp.Kind.TARGET || prop.kind() == DrillProp.Kind.SWING;
   }

   public static boolean onSpellContact(ServerPlayer caster, DrillProp prop) {
      return Drills.struck(caster, prop, Drills.Contact.SPELL);
   }

   public static boolean onSwordContact(ServerPlayer caster, DrillProp prop) {
      return Drills.struck(caster, prop, Drills.Contact.SWORD);
   }

   public static boolean onFistContact(ServerPlayer fighter, DrillProp prop) {
      return Drills.struck(fighter, prop, Drills.Contact.HAND);
   }

   public static void onComboPath(ServerPlayer fighter, Vec3 from, Vec3 to, double radius) {
      Drills.sweep(fighter, from, to, radius, Drills.Contact.HAND);
   }

   public static void onNativeSwordPath(ServerPlayer fighter, Vec3 from, Vec3 to, double radius) {
      Drills.sweep(fighter, from, to, radius, Drills.Contact.SWORD);
   }

   public static void onMagicMeleePath(ServerPlayer fighter, Vec3 from, Vec3 to, double radius) {
      Drills.sweep(fighter, from, to, radius, Drills.Contact.MAGIC_MELEE);
   }

   public static boolean onMagicMeleeContact(ServerPlayer fighter, DrillProp prop) {
      return Drills.struck(fighter, prop, Drills.Contact.MAGIC_MELEE);
   }

   public static void onMoveImpact(ServerPlayer caster, Vec3 pos, double radius) {
      Drills.sweep(caster, pos, pos, radius, Drills.Contact.SPELL);
   }

   public static void onMovePath(ServerPlayer caster, Vec3 from, Vec3 to, double radius) {
      Drills.sweep(caster, from, to, radius, Drills.Contact.SPELL);
   }

   public record PathContact(DrillProp prop, Vec3 point) {
   }
}
