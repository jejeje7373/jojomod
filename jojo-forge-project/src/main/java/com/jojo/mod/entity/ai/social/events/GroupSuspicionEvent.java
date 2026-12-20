package com.jojo.mod.entity.ai.social.events;

import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.entity.ai.social.ActiveSocialEvent;
import com.jojo.mod.entity.ai.social.MicroEventPlan;
import com.jojo.mod.entity.ai.social.MicroEventStep;
import com.jojo.mod.entity.ai.social.NpcMicroEvent;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * World-condition micro-event: when a player with low reputation passes near two or more NPCs,
 * they glance at each other, whisper a suspicious remark, glare at the player, and step away.
 */
public final class GroupSuspicionEvent implements NpcMicroEvent {
   @Override
   public String id() {
      return "group_suspicion";
   }

   @Override
   public Category category() {
      return Category.WORLD_CONDITION;
   }

   @Override
   public int weight() {
      return 20;
   }

   @Override
   public int minParticipants() {
      return 2;
   }

   @Override
   public int maxParticipants() {
      return 3;
   }

   @Override
   @Nullable
   public MicroEventPlan tryBuildPlan(ServerLevel level, AbstractSmartNpcEntity initiator, List<AbstractSmartNpcEntity> availableNearby) {
      if (availableNearby.isEmpty()) {
         return null;
      }

      Player badPlayer = resolveLowRepPlayer(initiator);
      if (badPlayer == null) {
         for (AbstractSmartNpcEntity cand : availableNearby) {
            badPlayer = resolveLowRepPlayer(cand);
            if (badPlayer != null) {
               break;
            }
         }
      }
      if (badPlayer == null || initiator.distanceToSqr(badPlayer) > 144.0) {
         return null;
      }

      List<AbstractSmartNpcEntity> group = new ArrayList<>(3);
      group.add(initiator);
      for (AbstractSmartNpcEntity cand : availableNearby) {
         if (cand.getReputationReactCooldown() <= 0 || cand.hasLowReputation(badPlayer)) {
            group.add(cand);
            if (group.size() >= this.maxParticipants()) {
               break;
            }
         }
      }
      if (group.size() < this.minParticipants()) {
         group.add(availableNearby.get(0));
      }

      String playerName = badPlayer.getName().getString();
      final Player targetPlayer = badPlayer;

      for (AbstractSmartNpcEntity member : group) {
         member.setReputationReactCooldown(300);
         if (member.getReputation(targetPlayer.getUUID()) > AbstractSmartNpcEntity.LOW_REPUTATION_THRESHOLD) {
            member.modifyReputation(targetPlayer.getUUID(), -6);
         }
      }

      List<MicroEventStep> steps = new ArrayList<>(3);
      steps.add(
         MicroEventStep.builder(0, 1, "Oye... mira quién viene ahí. Es " + playerName + ".")
            .bubbleDuration(75)
            .delayAfter(42)
            .nearbyChat(true)
            .particle(ParticleTypes.SMOKE, 2)
            .pitch(0.86F)
            .swingArm(false)
            .build()
      );
      steps.add(
         MicroEventStep.builder(1, -1, "No te fíes ni un poco. Será mejor mantener la distancia.")
            .bubbleDuration(80)
            .delayAfter(44)
            .nearbyChat(true)
            .particle(ParticleTypes.ANGRY_VILLAGER, 3)
            .pitch(0.84F)
            .swingArm(false)
            .onExecute(active -> level.playSound(
               null, group.get(1).getX(), group.get(1).getY(), group.get(1).getZ(),
               SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 0.45F, 0.88F
            ))
            .build()
      );
      if (group.size() >= 3) {
         steps.add(
            MicroEventStep.builder(2, -1, "Vámonos hacia otro lado antes de que cause problemas.")
               .bubbleDuration(75)
               .delayAfter(38)
               .nearbyChat(true)
               .particle(ParticleTypes.ANGRY_VILLAGER, 2)
               .pitch(0.84F)
               .swingArm(false)
               .build()
         );
      }

      return new MicroEventPlan(
         this,
         group,
         steps,
         badPlayer,
         active -> stepAwayFromSuspiciousPlayer(active, targetPlayer)
      );
   }

   @Nullable
   private static Player resolveLowRepPlayer(AbstractSmartNpcEntity npc) {
      if (npc.getReputationReactCooldown() > 0 || npc.getBrain() == null) {
         return null;
      }
      Player p = BrainUtils.getMemory(npc, ModSmartBrainRegistry.LOW_REP_PLAYER.get());
      if (p != null && p.isAlive() && !p.isCreative() && !p.isSpectator()) {
         return p;
      }
      return null;
   }

   private static void stepAwayFromSuspiciousPlayer(ActiveSocialEvent active, Player badPlayer) {
      if (badPlayer == null || !badPlayer.isAlive()) {
         return;
      }
      Vec3 origin = badPlayer.position();
      for (AbstractSmartNpcEntity member : active.getParticipants()) {
         if (member == null || !member.isAlive() || member.isConversingWithPlayer() || member.getTarget() != null) {
            continue;
         }
         if (BrainUtils.hasMemory(member, ModSmartBrainRegistry.NEARBY_DANGER.get())) {
            continue;
         }
         Vec3 away = DefaultRandomPos.getPosAway(member, 7, 4, origin);
         if (away != null) {
            BrainUtils.setMemory(member, MemoryModuleType.WALK_TARGET, new WalkTarget(away, 1.0F, 1));
         }
      }
   }
}
