package com.blockclover.combat;

import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class YardSpellContacts {
   private YardSpellContacts() {
   }

   static List<DrillProp> footprint(LivingEntity caster, Vec3 from, Vec3 to, double radius, double height) {
      if (caster instanceof ServerPlayer player) {
         AABB bounds = new AABB(from, to).inflate(radius, height, radius);
         Vec3 end = new Vec3(to.x, from.y, to.z);
         Vec3 origin = from.add(0.0, 0.7, 0.0);
         return QuestTargets.candidates(player, bounds).stream().filter(prop -> {
            AABB box = prop.getBoundingBox();
            AABB floor = new AABB(box.minX, from.y, box.minZ, box.maxX, from.y, box.maxZ);
            return HitShapes.swept(from, end, radius, floor) && prop.visibleFrom(caster, origin);
         }).toList();
      } else {
         return List.of();
      }
   }

   static void hitFootprint(LivingEntity caster, Vec3 from, Vec3 to, double radius, double height) {
      if (caster instanceof ServerPlayer player) {
         for (DrillProp prop : footprint(caster, from, to, radius, height)) {
            QuestTargets.onSpellContact(player, prop);
         }
      }
   }
}
