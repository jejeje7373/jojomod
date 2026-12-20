package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.entity.ai.NpcDialogueBankExtra;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.player.Player;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Socializes with nearby NPCs (Habitantes, Yefri, Fuko, Silas), runs multi-line conversations,
 * recognizes characters across types, and gossips/shares player reputation.
 */
public class NpcSocialAndGossipBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   @Nullable
   private AbstractSmartNpcEntity partner;
   private String[] lines;
   private int lineStep;
   private int stepTimer;
   private boolean conversationStarted;

   public NpcSocialAndGossipBehaviour() {
      this.runFor(entity -> 190);
      this.cooldownFor(entity -> 40);
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(ModSmartBrainRegistry.NEARBY_SMART_NPCS.get(), MemoryStatus.VALUE_PRESENT),
         Pair.of(ModSmartBrainRegistry.SEEK_SHELTER.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.SOCIAL_PARTNER.get(), MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      if (entity.isCinematicFrozen() || entity.isSleeping() || entity.isConversingWithPlayer() || entity.isRaceCheerForced() || entity.isHostileToPlayers()) {
         return false;
      }
      if (entity.getTarget() != null || entity.isBusyWithCompanion() || entity.getSocialCooldown() > 0) {
         return false;
      }
      if (Boolean.TRUE.equals(BrainUtils.getMemory(entity, ModSmartBrainRegistry.SEEK_SHELTER.get()))) {
         return false;
      }
      if (BrainUtils.hasMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get())) {
         return false;
      }
      long dayTime = level.getDayTime() % 24000L;
      if (dayTime >= 13000L && dayTime <= 23200L) {
         return false;
      }
      if (entity.getRandom().nextInt(3) != 0) {
         return false;
      }

      List<AbstractSmartNpcEntity> candidates = BrainUtils.getMemory(entity, ModSmartBrainRegistry.NEARBY_SMART_NPCS.get());
      if (candidates == null || candidates.isEmpty()) {
         return false;
      }

      List<AbstractSmartNpcEntity> valid = new ArrayList<>();
      for (AbstractSmartNpcEntity other : candidates) {
         if (other != null
            && other != entity
            && other.isAlive()
            && !other.isSleeping()
            && !other.isCinematicFrozen()
            && !other.isConversingWithPlayer()
            && !other.isHostileToPlayers()
            && !other.isRaceCheerForced()
            && !other.isBusyWithCompanion()
            && other.getTarget() == null
            && other.getSocialCooldown() <= 0
            && !BrainUtils.hasMemory(other, ModSmartBrainRegistry.SOCIAL_PARTNER.get())
            && entity.distanceToSqr(other) <= 169.0) {
            valid.add(other);
         }
      }
      if (valid.isEmpty()) {
         return false;
      }

      this.partner = valid.get(entity.getRandom().nextInt(valid.size()));
      return true;
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      if (this.partner == null || !this.partner.isAlive() || this.partner.isSleeping() || this.partner.isConversingWithPlayer() || this.partner.getTarget() != null) {
         return false;
      }
      if (entity.isCinematicFrozen() || entity.isSleeping() || entity.isConversingWithPlayer() || entity.isHostileToPlayers() || entity.getTarget() != null || entity.isRaceCheerForced()) {
         return false;
      }
      if (BrainUtils.hasMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get())) {
         return false;
      }
      if (this.conversationStarted && this.lines != null && this.lineStep >= this.lines.length) {
         return false;
      }
      return entity.distanceToSqr(this.partner) <= 256.0;
   }

   @Override
   protected void start(E entity) {
      this.conversationStarted = false;
      this.lineStep = 0;
      this.stepTimer = 8;
      this.lines = null;
      if (this.partner != null) {
         BrainUtils.setMemory(entity, ModSmartBrainRegistry.SOCIAL_PARTNER.get(), this.partner);
         BrainUtils.setMemory(this.partner, ModSmartBrainRegistry.SOCIAL_PARTNER.get(), entity);
         entity.setSocialCooldown(260 + entity.getRandom().nextInt(180));
         this.partner.setSocialCooldown(260 + this.partner.getRandom().nextInt(180));
      }
   }

   @Override
   protected void tick(E entity) {
      if (this.partner == null) {
         return;
      }
      double distSq = entity.distanceToSqr(this.partner);
      if (distSq > 7.5 && !this.conversationStarted) {
         BrainUtils.setMemory(entity, MemoryModuleType.WALK_TARGET, new WalkTarget(this.partner, 0.92F, 2));
         return;
      }

      BrainUtils.clearMemory(entity, MemoryModuleType.WALK_TARGET);
      BrainUtils.setMemory(entity, MemoryModuleType.LOOK_TARGET, new EntityTracker(this.partner, true));
      BrainUtils.setMemory(this.partner, MemoryModuleType.LOOK_TARGET, new EntityTracker(entity, true));

      if (!this.conversationStarted) {
         this.conversationStarted = true;
         this.lines = NpcDialogueBankExtra.randomCrossConversation(entity.getRandom(), entity, this.partner);
         UUID notorious = entity.shareReputationWith(this.partner);
         if (notorious != null && entity.getRandom().nextFloat() < 0.45F && entity.level() instanceof ServerLevel sl) {
            Player badPlayer = sl.getPlayerByUUID(notorious);
            if (badPlayer != null) {
               this.lines = new String[]{
                  this.lines[0],
                  NpcDialogueBankExtra.randomLowRepGossip(entity.getRandom(), badPlayer.getName().getString())
               };
            }
         }
         this.lineStep = 0;
         this.stepTimer = 2;
      }

      this.stepTimer--;
      if (this.stepTimer > 0 || this.lines == null || this.lineStep >= this.lines.length) {
         return;
      }

      AbstractSmartNpcEntity speaker = (this.lineStep % 2 == 0) ? entity : this.partner;
      AbstractSmartNpcEntity listener = (speaker == entity) ? this.partner : entity;
      speaker.getLookControl().setLookAt(listener, 30.0F, 30.0F);
      listener.getLookControl().setLookAt(speaker, 30.0F, 30.0F);
      speaker.swing(InteractionHand.MAIN_HAND, true);
      speaker.speakSmartLine(this.lines[this.lineStep], 85, this.lineStep == 0);
      if (entity.level() instanceof ServerLevel sl) {
         sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, speaker.getX(), speaker.getY() + 1.9, speaker.getZ(), 2, 0.25, 0.25, 0.25, 0.01);
      }
      this.lineStep++;
      this.stepTimer = 48;
   }

   @Override
   protected void stop(E entity) {
      BrainUtils.clearMemory(entity, ModSmartBrainRegistry.SOCIAL_PARTNER.get());
      if (this.partner != null) {
         BrainUtils.clearMemory(this.partner, ModSmartBrainRegistry.SOCIAL_PARTNER.get());
      }
      this.partner = null;
      this.lines = null;
      this.conversationStarted = false;
   }
}
