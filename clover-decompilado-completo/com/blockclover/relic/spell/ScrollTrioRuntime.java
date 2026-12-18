package com.blockclover.relic.spell;

import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.EnemyProfile;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags.EntityTypes;
import org.jspecify.annotations.Nullable;

public final class ScrollTrioRuntime {
   private static final String RELIC_BOSS_TAG = "blockclover_relic_boss";
   private static boolean registered;
   @Nullable
   private static CrimsonMeteorSpell crimsonMeteor;
   @Nullable
   private static DesertCoffinSpell desertCoffin;
   @Nullable
   private static EmberAshStormSpell emberAshStorm;

   private ScrollTrioRuntime() {
   }

   static void attach(CrimsonMeteorSpell spell) {
      crimsonMeteor = spell;
   }

   static void attach(DesertCoffinSpell spell) {
      desertCoffin = spell;
   }

   static void attach(EmberAshStormSpell spell) {
      emberAshStorm = spell;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof LivingEntity le && le.getRemovalReason() != null) {
               forget(le);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> forget(e.getEntity()));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (desertCoffin != null) {
               desertCoffin.pruneExpiredRoots(e.getServer());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> clear());
      }
   }

   public static void forget(LivingEntity entity) {
      forgetIds(List.of(entity.getUUID()));
   }

   public static void forgetIds(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         Set<UUID> drop = (Set<UUID>)(ids instanceof Set<UUID> s ? s : new HashSet<>(ids));
         if (crimsonMeteor != null) {
            crimsonMeteor.dropIds(drop);
         }

         if (desertCoffin != null) {
            desertCoffin.dropIds(drop);
         }

         if (emberAshStorm != null) {
            emberAshStorm.dropIds(drop);
         }
      }
   }

   public static void clear() {
      if (crimsonMeteor != null) {
         crimsonMeteor.clearAll();
      }

      if (desertCoffin != null) {
         desertCoffin.clearAll();
      }

      if (emberAshStorm != null) {
         emberAshStorm.clearAll();
      }
   }

   static boolean isBoss(LivingEntity victim) {
      if (victim.entityTags().contains("blockclover_unbindable") || victim.entityTags().contains("blockclover_relic_boss")) {
         return true;
      } else if (victim instanceof EnderDragon || victim instanceof WitherBoss || victim.is(EntityTypes.BOSSES)) {
         return true;
      } else if (victim.hasData(CloverAttachments.ENEMY_PROFILE) && "boss".equals(((EnemyProfile)victim.getData(CloverAttachments.ENEMY_PROFILE)).kind())) {
         return true;
      } else {
         String kit = Combat.kitOf(victim);
         return kit != null && !kit.isEmpty() && FighterKits.isBossKit(kit);
      }
   }

   static boolean isArmoured(LivingEntity victim) {
      return HitStun.armoured(victim) || CloverMagnaCombat.flightArmoured(victim);
   }

   static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double dx, double dy, double dz, double speed) {
      level.sendParticles(type, at.x, at.y, at.z, count, dx, dy, dz, speed);
   }
}
