package com.blockclover.combat;

import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class HeathPractice {
   private HeathPractice() {
   }

   static void fang(ServerPlayer caster, Vec3 base, float yaw, Vec3 aim, Map<UUID, Integer> hits) {
      Vec3 sight = base.add(0.0, 0.0625, 0.0);
      Vec3 offset = CloverHeathGeometry.vector(CloverHeathGeometry.DATA.fangTip());
      Vec3 pathBase = new Vec3(aim.x, base.y, aim.z);
      Vec3 pathTip = CloverHeathGeometry.world(pathBase, yaw, offset);
      double assisted = QuestTargets.personalReach(0.4 * CloverHeathGeometry.DATA.fangRadius());
      AABB bounds = new AABB(base, base.add(0.0, offset.y, 0.0))
         .inflate(CloverHeathGeometry.ERUPTION_REACH, 0.0, CloverHeathGeometry.ERUPTION_REACH)
         .minmax(new AABB(pathBase, pathTip).inflate(assisted));

      for (DrillProp prop : QuestTargets.candidates(caster, bounds)) {
         if (!hits.containsKey(prop.getUUID())) {
            boolean contact = QuestTargets.airborneDrill(prop)
               ? HitShapes.swept(pathBase, pathTip, assisted, prop.getBoundingBox())
               : CloverHeathGeometry.eruption(base, yaw, prop.getBoundingBox()) && prop.visibleFrom(caster, sight);
            if (contact) {
               hits.put(prop.getUUID(), 1);
               QuestTargets.onSpellContact(caster, prop);
            }
         }
      }
   }

   static void burst(ServerPlayer caster, Vec3 at, double radius, double below, double above, Map<UUID, Integer> hits, int cap) {
      AABB bounds = new AABB(at.x - radius, at.y - below, at.z - radius, at.x + radius, at.y + above, at.z + radius);

      for (DrillProp prop : QuestTargets.candidates(caster, bounds)) {
         if (hits.getOrDefault(prop.getUUID(), 0) < cap
            && HitShapes.disc(at, radius, prop.getBoundingBox())
            && prop.visibleFrom(caster, at.add(0.0, Math.min(above, 1.0), 0.0))) {
            hits.merge(prop.getUUID(), 1, Integer::sum);
            QuestTargets.onSpellContact(caster, prop);
         }
      }
   }

   static void wave(ServerPlayer caster, Vec3 origin, float yaw, CloverHeathKit.Page page, int age, List<ClashContacts.WaveCut> cuts, Map<UUID, Integer> hits) {
      double reach = CloverHeathGeometry.DATA.reach();

      for (DrillProp prop : QuestTargets.candidates(caster, new AABB(origin, origin).inflate(reach + 1.0))) {
         if (!hits.containsKey(prop.getUUID())) {
            AABB box = prop.getBoundingBox();
            Vec3 middle = box.getCenter();
            Vec3 feet = new Vec3(middle.x, box.minY, middle.z);
            double surface = CloverHeathCombat.surface(caster.level(), feet.x, feet.z, Math.min(origin.y, Math.nextDown(feet.y)));
            if (Double.isFinite(surface)) {
               Vec3 local = CloverHeathGeometry.local(origin, yaw, feet);
               double radius = Math.max(box.getXsize(), box.getZsize()) / 2.0;
               double arrival = CloverHeathGeometry.freezeArrival(local, radius, surface - origin.y, page);
               if (!(arrival > age + 1.0E-8)
                  && !(arrival <= age - 1 - 1.0E-8)
                  && !ClashContacts.shadowed(cuts, reach, local.x, -local.z)
                  && prop.visibleFrom(caster, origin.add(0.0, 0.65, 0.0))) {
                  hits.put(prop.getUUID(), 1);
                  QuestTargets.onSpellContact(caster, prop);
               }
            }
         }
      }
   }
}
