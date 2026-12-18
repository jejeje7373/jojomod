package com.blockclover.encounter;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

final class FightProtection {
   private FightProtection() {
   }

   static void register() {
      IEventBus bus = NeoForge.EVENT_BUS;
      bus.addListener(EventPriority.HIGHEST, EntityJoinLevelEvent.class, e -> {
         if (e.getLevel() instanceof ServerLevel) {
            FightGroups.inheritEffect(e.getEntity());
         }
      });
      bus.addListener(
         EventPriority.HIGHEST,
         LivingIncomingDamageEvent.class,
         e -> {
            Entity by = e.getSource().getEntity();
            Entity direct = e.getSource().getDirectEntity();
            if (by != null && !FightGroups.canInteract(by, e.getEntity())
               || direct != null && direct != by && !FightGroups.canInteract(direct, e.getEntity())
               || by == null && direct == null && e.getEntity() instanceof Mob mob && FightGroups.owner(mob) != null && sharedHazard(e.getSource())) {
               e.setCanceled(true);
            }
         }
      );
      bus.addListener(EventPriority.HIGHEST, AttackEntityEvent.class, e -> {
         if (!FightGroups.canInteract(e.getEntity(), e.getTarget())) {
            e.setCanceled(true);
         }
      });
      bus.addListener(EventPriority.HIGHEST, LivingChangeTargetEvent.class, e -> {
         LivingEntity next = e.getNewAboutToBeSetTarget();
         if (next != null && !FightGroups.canInteract(e.getEntity(), next)) {
            e.setNewAboutToBeSetTarget(null);
         }
      });
   }

   private static boolean sharedHazard(DamageSource source) {
      return source.is(DamageTypeTags.IS_FIRE)
         || source.is(DamageTypeTags.IS_FALL)
         || source.is(DamageTypeTags.IS_DROWNING)
         || source.is(DamageTypeTags.IS_FREEZING)
         || source.is(DamageTypeTags.IS_EXPLOSION)
         || source.is(DamageTypes.IN_WALL)
         || source.is(DamageTypes.CRAMMING)
         || source.is(DamageTypes.CACTUS)
         || source.is(DamageTypes.SWEET_BERRY_BUSH)
         || source.is(DamageTypes.FALLING_BLOCK)
         || source.is(DamageTypes.FALLING_ANVIL)
         || source.is(DamageTypes.FALLING_STALACTITE);
   }
}
