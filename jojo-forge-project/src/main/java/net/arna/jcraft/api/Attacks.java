package net.arna.jcraft.api;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import java.util.List;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehavior;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.itfs.ICustomDamageHandler;
import net.arna.jcraft.api.registry.JAdvancementTriggerRegistry;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.entity.TrainingDummyEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.network.s2c.ComboCounterPacket;
import net.arna.jcraft.common.network.s2c.DamageNumberPacket;
import net.arna.jcraft.common.util.IComboCounter;
import net.arna.jcraft.common.util.IJCraftComboTracker;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.mixin.LivingEntityInvoker;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public interface Attacks {
   static AzCommand createAnimationCommand(String controllerName, String animationName, AzPlayBehavior playBehavior) {
      return createAnimationCommand(controllerName, animationName, playBehavior, 0.0F, 1.0F, 0.0F, 0.0F, false);
   }

   static AzCommand createAnimationCommand(
      String controllerName,
      String animationName,
      AzPlayBehavior playBehavior,
      float startTickOffset,
      float animationSpeed,
      float freezeTickOffset,
      float repeatXTimes,
      boolean isReversing
   ) {
      return AzCommand.controllerBuilder()
         .cancel(controllerName)
         .playSequence(controllerName, sequenceBuilder -> sequenceBuilder.queue(animationName, props -> props.withPlayBehavior(playBehavior)))
         .setFreezeTickOffset(controllerName, freezeTickOffset)
         .setStartTickOffset(controllerName, startTickOffset)
         .setSpeed(controllerName, animationSpeed)
         .setRepeatAmount(controllerName, repeatXTimes)
         .setReverseAnimation(controllerName, isReversing)
         .build();
   }

   @Deprecated(
      forRemoval = false,
      since = "0.17.3"
   )
   static void damageLogic(
      Level world,
      LivingEntity ent,
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockstun,
      DamageSource source,
      @Nullable Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      boolean canBackstab,
      boolean unblockable
   ) {
      if (world != null && !world.isClientSide && ent != null && ent.canBeSeenAsEnemy()) {
         if (attacker instanceof ServerPlayer playerEntity) {
            comboCounterLogic(playerEntity, ent);
         }

         baseDamageLogic(
            ent, kbVec, stunTicks, stunLevel, overrideStun, damage, lift, blockstun, source, attacker, hitAnimation, null, canBackstab, unblockable, true
         );
      }
   }

   @Deprecated(
      forRemoval = false,
      since = "0.17.3"
   )
   static void damageLogic(
      Level world,
      LivingEntity ent,
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockstun,
      DamageSource source,
      @Nullable Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      boolean canBackstab
   ) {
      if (world != null && !world.isClientSide && ent != null && ent.canBeSeenAsEnemy()) {
         if (attacker instanceof ServerPlayer playerEntity) {
            comboCounterLogic(playerEntity, ent);
         }

         baseDamageLogic(
            ent, kbVec, stunTicks, stunLevel, overrideStun, damage, lift, blockstun, source, attacker, hitAnimation, null, canBackstab, false, true
         );
      }
   }

   @Deprecated(
      forRemoval = false,
      since = "0.17.3"
   )
   static void damageLogic(
      Level world,
      LivingEntity ent,
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockstun,
      DamageSource source,
      @Nullable Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation
   ) {
      if (world != null && !world.isClientSide && ent != null && ent.canBeSeenAsEnemy()) {
         if (attacker instanceof ServerPlayer playerEntity) {
            comboCounterLogic(playerEntity, ent);
         }

         baseDamageLogic(ent, kbVec, stunTicks, stunLevel, overrideStun, damage, lift, blockstun, source, attacker, hitAnimation, null, false, false, true);
      }
   }

   static void damageLogic(Level world, LivingEntity victim, AttackData attackData) {
      if (world != null && !world.isClientSide && victim != null && victim.canBeSeenAsEnemy()) {
         if (attackData.attacker() instanceof ServerPlayer playerEntity) {
            comboCounterLogic(playerEntity, victim);
         }

         baseDamageLogic(
            victim,
            attackData.kbVec(),
            attackData.stunTicks(),
            attackData.stunLevel(),
            attackData.overrideStun(),
            attackData.damage(),
            attackData.lift(),
            attackData.blockStun(),
            attackData.source(),
            attackData.attacker(),
            attackData.hitAnimation(),
            attackData.moveUsage(),
            attackData.canBackstab(),
            attackData.unblockable(),
            attackData.cancelMoves()
         );
      }
   }

   static void comboCounterLogic(ServerPlayer playerEntity, @Nullable LivingEntity victim) {
      if (victim != null) {
         if (victim instanceof IOwnable ownable && ownable.getMaster() == playerEntity) {
            return;
         }

         if (JServerConfig.ENABLE_FRIENDLY_FIRE.getValue() || !victim.isAlliedTo(playerEntity)) {
            IComboCounter comboCounter = (IComboCounter)playerEntity;
            if (comboCounter.jcraft$getLastAttacked() != victim) {
               comboCounter.jcraft$setComboCount(1);
            } else {
               MobEffectInstance stun = comboCounter.jcraft$getLastAttacked().getEffect((MobEffect)JStatusRegistry.DAZED.get());
               if (stun != null && stun.getAmplifier() != 2) {
                  comboCounter.jcraft$incrementComboCount();
               } else {
                  comboCounter.jcraft$setComboCount(1);
               }

               ComboCounterPacket.send(playerEntity, comboCounter.jcraft$getComboCount(), ((IJCraftComboTracker)victim).jcraft$getDamageScaling());
            }

            comboCounter.jcraft$setLastAttacked(victim);
         }
      }
   }

   static void baseDamageLogic(
      LivingEntity victim,
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockstun,
      DamageSource source,
      @Nullable Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      @Nullable MoveUsage moveUsage,
      boolean canBackstab,
      boolean unblockable,
      boolean cancelAttack
   ) {
      if (victim instanceof ICustomDamageHandler customDamageHandler
         && !customDamageHandler.handleDamage(
            kbVec,
            stunTicks,
            stunLevel,
            overrideStun,
            damage,
            lift,
            blockstun,
            source,
            attacker,
            hitAnimation,
            moveUsage,
            canBackstab,
            unblockable,
            cancelAttack
         )) {
         return;
      }

      if (victim == null || JServerConfig.ENABLE_FRIENDLY_FIRE.getValue() || attacker == null || !victim.isAlliedTo(attacker)) {
         boolean hit = true;
         boolean tsHit = JUtils.isAffectedByTimeStop(victim);
         StandEntity<?, ?> stand = JUtils.getStand(victim);
         if (stand != null) {
            if (stand.wantToBlock && stand.canBlock()) {
               stand.tryBlock();
            }

            AbstractMove<?, ?> standAttack = stand.getCurrentMove();
            if (standAttack != null) {
               if (!tsHit && standAttack.isCounter() && stand.getMoveStun() < standAttack.getWindupPoint()) {
                  AbstractCounterAttack<? extends AbstractCounterAttack<?, StandEntity<?, ?>>, StandEntity<?, ?>> counter = (AbstractCounterAttack<? extends AbstractCounterAttack<?, StandEntity<?, ?>>, StandEntity<?, ?>>)standAttack;
                  if (counter.canCounter(source, damage)) {
                     counter.counter(stand, attacker, source);
                     victim.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
                     return;
                  }
               }

               if (--stand.armorPoints < 0) {
                  if (cancelAttack) {
                     stand.cancelMove(true);
                  }
               } else {
                  JComponentPlatformUtils.getMiscData(victim).displayArmoredHit();
               }
            }

            if (stand.blocking && !stand.isRemote()) {
               boolean backstabbed = false;
               if (attacker != null) {
                  double delta = (double)Math.abs((victim.yHeadRot + 90.0F) % 360.0F - (attacker.getYHeadRot() + 90.0F) % 360.0F);
                  if (canBackstab && (360.0 - delta % 360.0 < 45.0 || delta % 360.0 < 45.0) && victim.distanceToSqr(attacker.position()) >= 1.5625) {
                     JCraft.createParticle((ServerLevel)attacker.level(), victim.getX(), attacker.getEyeY(), victim.getZ(), JParticleType.BACK_STAB);
                     stand.playSound((SoundEvent)JSoundRegistry.BACKSTAB.get(), 1.0F, 1.0F);
                     stand.blocking = false;
                     overrideStun = true;
                     backstabbed = true;
                  }
               }

               if (!backstabbed && !unblockable) {
                  stand.setMoveStun(blockstun);
                  stand.setStandGauge(stand.getStandGauge() - 2.0F * damage);
                  stand.playSound((SoundEvent)JSoundRegistry.STAND_BLOCK.get(), 1.0F, 1.0F);
                  hit = false;
                  overrideStun = false;
               } else {
                  stand.blocking = false;
               }
            }
         }

         if (victim != null) {
            if (tsHit) {
               stunLevel = 3;
               if (stunTicks > 20) {
                  stunTicks = 20;
               }

               lift = false;
            }

            IJCraftComboTracker comboTracker = (IJCraftComboTracker)victim;
            LivingEntity livingAttacker = null;
            if (attacker instanceof LivingEntity l) {
               livingAttacker = l;
            }

            if (hit) {
               comboTracker.jcraft$increaseHitCount(tsHit);
               boolean allowFurtherStun = true;
               if (livingAttacker != null && moveUsage != null) {
                  allowFurtherStun = !comboTracker.jcraft$addMoveToCombo(livingAttacker, moveUsage);
               }

               if (tsHit) {
                  allowFurtherStun = true;
               }

               MobEffectInstance stun = victim.getEffect((MobEffect)JStatusRegistry.DAZED.get());
               if (stun != null && overrideStun) {
                  victim.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
               }

               if (allowFurtherStun) {
                  JCraft.stun(victim, stunTicks, stunLevel, attacker);
               }

               if (hitAnimation != null) {
                  JComponentPlatformUtils.getHitProperties(victim).setHitAnimation(hitAnimation, stunTicks);
               }

               if (!tsHit) {
                  victim.push(kbVec.x, kbVec.y, kbVec.z);
               }
            }

            JSpec<?, ?> spec = JUtils.getSpec(victim);
            if (spec != null && spec.curMove != null) {
               if (--spec.armorPoints < 0) {
                  if (cancelAttack) {
                     spec.cancelMove(true);
                  }
               } else {
                  JComponentPlatformUtils.getMiscData(victim).displayArmoredHit();
               }
            }

            if (lift) {
               Vec3 vel = victim.getDeltaMovement();
               double finalY = vel.y;
               if (!victim.onGround()) {
                  finalY = Mth.clamp(vel.y / 2.0, 0.085, 0.25);
               }

               GravityChangerAPI.setWorldVelocity(
                  victim, new Vec3(Mth.clamp(vel.x, -1.0, 1.0), Mth.clamp(finalY, -0.25, 0.25), Mth.clamp(vel.z, -1.0, 1.0))
               );
            }

            damage(attacker, damage, source, victim);
            if (livingAttacker != null) {
               JSpec<?, ?> userSpec = JUtils.getSpec(livingAttacker);
               if (userSpec != null) {
                  SpecType userSpecType = userSpec.getType();
                  if (userSpecType == JSpecTypeRegistry.HAMON.get() && livingAttacker instanceof ServerPlayer player) {
                     CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(player);
                     if (victim.getUUID().equals(hamon.getLastSendoAired())
                        && victim.getUUID().equals(hamon.getLastStomped())
                        && hamon.getLastStompedTick() < hamon.getLastSendoAiredTick()
                        && hamon.getLastSendoAiredTick() - hamon.getLastStompedTick() <= 600
                        && hamon.getLastStompedTick() <= 100) {
                        JAdvancementTriggerRegistry.HAMON6.trigger(player);
                     }
                  }
               }
            }

            if ((victim.isDeadOrDying() || victim.getHealth() <= 0.0F) && livingAttacker != null) {
               StandEntity<?, ?> standAttacker = JUtils.getStand(livingAttacker);
               if (standAttacker != null) {
                  standAttacker.freshKill(victim);
               }

               if (stand != null
                  && stand.hasUser()
                  && (standAttacker != null ? standAttacker.getUser() : livingAttacker) instanceof Player playerx
                  && !playerx.level().isClientSide()) {
                  playerx.awardStat((ResourceLocation)JStatRegistry.STAND_USERS_KILLED.get());
               }

               JSpec<?, ?> userSpec = JUtils.getSpec(livingAttacker);
               if (userSpec != null) {
                  SpecType userSpecType = userSpec.getType();
                  if (userSpecType == JSpecTypeRegistry.HAMON.get() && livingAttacker instanceof ServerPlayer playerx) {
                     CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(playerx);
                     if (victim.getUUID().equals(hamon.getLastZoomPunched())
                        && victim.getUUID().equals(hamon.getLastSendoed())
                        && hamon.getLastSendoedTick() < hamon.getLastZoomPunchedTick()
                        && hamon.getLastZoomPunchedTick() - hamon.getLastSendoedTick() <= 600
                        && hamon.getLastSendoedTick() <= 100) {
                        JAdvancementTriggerRegistry.HAMON4.trigger(playerx);
                     }
                  }
               }
            }

            if (tsHit) {
               JComponentPlatformUtils.getTimeStopData(victim).ifPresent(ts -> ts.addTotalVelocity(kbVec));
            } else {
               JUtils.syncVelocityUpdate(victim);
            }
         }
      }
   }

   static void damage(@Nullable Entity attacker, float damage, DamageSource damageSource, LivingEntity ent) {
      if (JUtils.canDamage(damageSource, ent)) {
         float scaling = ((IJCraftComboTracker)ent).jcraft$getDamageScaling();
         damage *= scaling;
         if (JServerConfig.HEALTH_TO_DAMAGE_SCALING.getValue() && !ent.getType().is(JTagRegistry.IGNORES_DAMAGE_SCALING)) {
            float healthRatio = ent.getMaxHealth() / 20.0F;
            float damageAdjustment = healthRatio - 1.0F;
            if (damageAdjustment > 0.0F) {
               damage *= 1.0F + damageAdjustment / 5.0F;
            }
         }

         float armor = (float)ent.getArmorValue();
         float toughness = (float)ent.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
         if (JUtils.getUserIfStand(attacker) instanceof Player player) {
            player.awardStat((ResourceLocation)JStatRegistry.RAW_DAMAGE.get(), (int)damage);
         }

         if (ent instanceof Player) {
            armor = 20.0F;
            toughness = 12.0F;
         } else if (!(ent instanceof StandEntity) && JUtils.getStand(ent) == null) {
            damage *= JServerConfig.VS_STANDLESS_DAMAGE_MULTIPLIER.getValue();
         }

         damage = JUtils.getDamageThroughArmor(damage, armor * 0.9F, toughness * 0.9F);
         damage = ((LivingEntityInvoker)ent).invokeModifyAppliedDamage(damageSource, damage);
         applyAbsorptionAndStats(damage, damageSource, ent);
      }
   }

   static void trueDamage(float damage, DamageSource damageSource, LivingEntity ent) {
      if (ent != null && !ent.isRemoved() && !ent.isDeadOrDying()) {
         float scaling = ((IJCraftComboTracker)ent).jcraft$getDamageScaling();
         damage *= scaling;
         if (ent instanceof TrainingDummyEntity && !ent.level().isClientSide() && damage > 0.0F) {
            sendDamageNumberPacketForTrueDamage((TrainingDummyEntity)ent, damage);
         }

         damage = JUtils.getDamageThroughArmor(damage, (float)ent.getArmorValue() * 0.9F, (float)ent.getAttributeValue(Attributes.ARMOR_TOUGHNESS) * 0.9F);
         applyAbsorptionAndStats(damage, damageSource, ent);
      }
   }

   static void sendDamageNumberPacketForTrueDamage(TrainingDummyEntity entity, float damage) {
      if (entity.level() instanceof ServerLevel serverLevel) {
         Vec3 var7 = entity.position();
         int radius = Math.max(0, JServerConfig.DUMMY_DAMAGE_INDICATOR_RANGE.getValue());
         List<ServerPlayer> nearbyPlayers = serverLevel.getEntitiesOfClass(
            ServerPlayer.class,
            new AABB(var7.add((double)radius, (double)radius, (double)radius), var7.subtract((double)radius, (double)radius, (double)radius))
         );
         if (!nearbyPlayers.isEmpty()) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            new DamageNumberPacket(entity.getId(), damage).write(buf);
            NetworkManager.sendToPlayers(nearbyPlayers, JPacketRegistry.S2C_DAMAGE_NUMBER, buf);
         }
      }
   }

   static void applyAbsorptionAndStats(float damage, DamageSource damageSource, LivingEntity ent) {
      float var12 = Math.max(damage - ent.getAbsorptionAmount(), 0.0F);
      ent.setAbsorptionAmount(ent.getAbsorptionAmount() - (damage - var12));
      if (!(var12 <= 0.0F)) {
         float h = ent.getHealth();
         LivingEntityInvoker invoker = (LivingEntityInvoker)ent;
         Level world = ent.level();
         if (ent instanceof Player) {
            NetworkManager.sendToPlayers(JUtils.tracking(ent), JPacketRegistry.S2C_STAND_HURT, new FriendlyByteBuf(Unpooled.buffer()).writeVarInt(ent.getId()));
         } else {
            world.broadcastEntityEvent(ent, (byte)2);
         }

         ent.level().broadcastDamageEvent(ent, damageSource);
         invoker.callPlayHurtSound(damageSource);
         invoker.setLastDamageTaken(var12);
         invoker.setLastDamageSource(damageSource);
         invoker.setLastDamageTime(world.getGameTime());
         ent.invulnerableTime = 20;
         ent.hurtDuration = ent.hurtTime = 10;
         ent.setHealth(h - var12);
         ent.getCombatTracker().recordDamage(damageSource, var12);
         ent.gameEvent(GameEvent.ENTITY_DAMAGE);
         if (damageSource.getEntity() instanceof LivingEntity livingAttacker) {
            ent.setLastHurtByMob(livingAttacker);
            if (livingAttacker instanceof Player player) {
               invoker.setLastHurtByPlayerTime(100);
               ent.setLastHurtByPlayer(player);
            } else if (livingAttacker instanceof StandEntity<?, ?> stand && stand.hasUser() && stand.getUser() instanceof Player player) {
               invoker.setLastHurtByPlayerTime(100);
               ent.setLastHurtByPlayer(player);
            }
         }

         if (ent.isDeadOrDying()) {
            ent.die(damageSource);
         }
      }
   }

   static boolean prototypeMatch(AbstractMove<?, ?> a, AbstractMove<?, ?> b) {
      return a.prototypeMatches(b);
   }
}
