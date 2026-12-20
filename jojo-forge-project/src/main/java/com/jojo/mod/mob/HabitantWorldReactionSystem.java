package com.jojo.mod.mob;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import java.util.List;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE)
public final class HabitantWorldReactionSystem {
   private HabitantWorldReactionSystem() {
   }

   @SubscribeEvent
   public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
      if (!(event.getLevel() instanceof ServerLevel level)) {
         return;
      }
      Vec3 center = event.getExplosion().getPosition();
      AABB box = new AABB(center, center).inflate(28.0);
      List<HabitantEntity> habitants = level.getEntitiesOfClass(HabitantEntity.class, box);
      for (HabitantEntity h : habitants) {
         if (!h.isAlive() || (h.isSecretEnemy() && h.isBetrayed())) {
            continue;
         }
         if (h.isSleeping()) {
            h.stopSleeping();
         }
         h.getLookControl().setLookAt(center.x, center.y, center.z);
         if (h.onGround()) {
            h.getJumpControl().jump();
         }
         h.sayReaction(HabitantDialogueBank.ReactionCategory.EXPLOSION, false);
      }
   }

   @SubscribeEvent
   public static void onHabitantHurt(LivingHurtEvent event) {
      if (!(event.getEntity().level() instanceof ServerLevel level)) {
         return;
      }
      if (!(event.getEntity() instanceof HabitantEntity victim) || victim.isBetrayed()) {
         return;
      }
      if (!(event.getSource().getEntity() instanceof LivingEntity attacker)) {
         return;
      }
      if (attacker instanceof Player p && (p.isCreative() || p.isSpectator())) {
         return;
      }

      List<HabitantEntity> witnesses = level.getEntitiesOfClass(HabitantEntity.class, victim.getBoundingBox().inflate(18.0));
      for (HabitantEntity witness : witnesses) {
         if (!witness.isAlive() || (witness.isSecretEnemy() && !witness.isBetrayed())) {
            continue;
         }
         if (witness.isSleeping()) {
            witness.stopSleeping();
         }
         if (attacker instanceof Player) {
            witness.modifyReputation(attacker.getUUID(), -12);
         }
         witness.sayReaction(HabitantDialogueBank.ReactionCategory.NEIGHBOR_HURT, false);
         if (witness.canDefendInCombat() && !(attacker instanceof HabitantEntity other && !other.isBetrayed())) {
            witness.setTarget(attacker);
         }
      }
      if (attacker instanceof Player) {
         List<AbstractSmartNpcEntity> nearbyAllies = level.getEntitiesOfClass(AbstractSmartNpcEntity.class, victim.getBoundingBox().inflate(18.0));
         for (AbstractSmartNpcEntity npc : nearbyAllies) {
            if (!(npc instanceof HabitantEntity) && npc.isAlive() && !npc.isHostileToPlayers()) {
               npc.modifyReputation(attacker.getUUID(), -10);
            }
         }
      }
   }

   @SubscribeEvent
   public static void onThreatDefeated(LivingDeathEvent event) {
      LivingEntity dead = event.getEntity();
      if (!(dead.level() instanceof ServerLevel level)) {
         return;
      }
      boolean isThreat = dead instanceof Monster
         || dead instanceof DioBossEntity
         || (dead instanceof HumanStandUserEntity h && h.isSbrHunter())
         || (dead instanceof HabitantEntity hab && hab.isSecretEnemy() && hab.isBetrayed());
      if (!isThreat || dead instanceof StandEntity) {
         return;
      }
      if (!(event.getSource().getEntity() instanceof ServerPlayer killer)) {
         return;
      }

      List<AbstractSmartNpcEntity> smartWitnesses = level.getEntitiesOfClass(AbstractSmartNpcEntity.class, dead.getBoundingBox().inflate(28.0));
      int cheered = 0;
      for (AbstractSmartNpcEntity smart : smartWitnesses) {
         if (!smart.isAlive() || smart.isSleeping() || smart.isHostileToPlayers()) {
            continue;
         }
         if (smart instanceof HabitantEntity h && h.isSecretEnemy() && !h.isBetrayed()) {
            continue;
         }
         smart.modifyReputation(killer.getUUID(), 10);
         if (smart instanceof HabitantEntity witness) {
            witness.swing(InteractionHand.MAIN_HAND, true);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, witness.getX(), witness.getY() + 1.9, witness.getZ(), 4, 0.3, 0.3, 0.3, 0.02);
            if (cheered < 3) {
               witness.sayReaction(HabitantDialogueBank.ReactionCategory.ENEMY_DEFEATED, cheered == 0);
               cheered++;
            }
         }
      }
   }
}
