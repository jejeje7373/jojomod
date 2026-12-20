package com.jojo.mod.mob;

import com.jojo.mod.quest.NpcDialogueServerHandler;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import java.util.List;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.samuel.softandwet.registry.SoftAndWetRegistries;

public final class YefriSupport {
   private YefriSupport() {
   }

   public static void onInit(YefriEntity var0, Level var1) {
      var0.setPersistenceRequired();
      if (!var1.isClientSide() && !var0.hasCustomName()) {
         var0.setCustomName(Component.literal("Yefri — Soft & Wet").withStyle(ChatFormatting.AQUA));
         var0.setCustomNameVisible(true);
      }
   }

   public static void assignSoftAndWet(YefriEntity var0) {
      StandType var1 = (StandType)SoftAndWetRegistries.SOFT_AND_WET.get();
      if (var1 != null) {
         CommonStandComponent var2 = JComponentPlatformUtils.getStandComponent(var0);
         if (var2 != null && var2.getType() != var1) {
            var2.setTypeAndSkin(var1, 0, true);
         }
      }

      if (!var0.level().isClientSide() && !JEnemies.contains(var0)) {
         JEnemies.add(var0);
      }
   }

   public static boolean isValidViolentTarget(YefriEntity var0, LivingEntity var1) {
      if (var1 == null || !var1.isAlive() || var1 == var0) {
         return false;
      } else if (var1 instanceof StandEntity || var1 instanceof AbstractStandEntity || var1 instanceof YefriEntity) {
         return false;
      } else {
         return !(var1 instanceof Player var2) ? true : !var2.isCreative() && !var2.isSpectator();
      }
   }

   public static void tickServerAi(YefriEntity var0) {
      if (var0.tickCount % 20 == 0) {
         assignSoftAndWet(var0);
      }

      if (var0.isViolent()) {
         if (var0.getViolentTicks() > 0) {
            var0.setViolentTicks(var0.getViolentTicks() - 1);
         }

         LivingEntity var1 = var0.getTarget();
         if (var1 != null && (!var1.isAlive() || !isValidViolentTarget(var0, var1))) {
            var0.setTarget(null);
            var1 = null;
         }

         if (var0.getViolentTicks() <= 0 && var1 == null) {
            var0.setViolent(false);
            return;
         }

         if (var1 == null && var0.tickCount % 10 == 0) {
            List<LivingEntity> var2 = var0.level().getEntitiesOfClass(LivingEntity.class, var0.getBoundingBox().inflate(24.0));
            LivingEntity var3 = null;
            double var4 = 1.7976931348623157E308;

            for (LivingEntity var7 : var2) {
               if (isValidViolentTarget(var0, var7)) {
                  double var8 = var0.distanceToSqr(var7);
                  if (var8 < var4) {
                     var4 = var8;
                     var3 = var7;
                  }
               }
            }

            if (var3 != null) {
               var0.setTarget(var3);
               var1 = var3;
            }
         }

         if (var1 != null && var1.isAlive() && JUtils.getStand(var0) == null) {
            JCraft.summon(var0.level(), var0);
         }
      } else if (!com.jojo.mod.cinematic.RaceCinematicManager.isCinematicActor(var0) && var0.allyUuid != null && var0.allyFollowing) {
         Player ally = var0.level().getPlayerByUUID(var0.allyUuid);
         if (ally != null && ally.isAlive()) {
            LivingEntity threat = ally.getLastHurtByMob();
            if (threat != null && threat.isAlive() && isValidViolentTarget(var0, threat) && var0.distanceToSqr(threat) <= 400.0) {
               var0.setTarget(threat);
            }
         }
      }
   }

   public static InteractionResult onInteract(YefriEntity var0, Player var1, InteractionHand var2) {
      if (var2 != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else {
         ItemStack var3 = var1.getItemInHand(var2);
         if (var3.is((Item)ModItems.BEER.get())) {
            if (!var0.level().isClientSide()) {
               onGivenBeer(var0, var1, var3);
            }

            return InteractionResult.sidedSuccess(var0.level().isClientSide());
         } else {
            if (!var0.level().isClientSide() && !var0.isViolent() && var1 instanceof net.minecraft.server.level.ServerPlayer sp) {
               NpcDialogueServerHandler.openYefriDialogue(sp, var0);
            }

            return InteractionResult.sidedSuccess(var0.level().isClientSide());
         }
      }
   }

   public static void onGivenBeer(YefriEntity var0, Player var1, ItemStack var2) {
      if (!var0.level().isClientSide()) {
         if (!var1.getAbilities().instabuild) {
            var2.shrink(1);
         }

         var0.setViolent(true);
         var0.setViolentTicks(2400);
         Level var3 = var0.level();
         var3.playSound(null, var0.getX(), var0.getY(), var0.getZ(), SoundEvents.GENERIC_DRINK, SoundSource.HOSTILE, 1.0F, 1.0F);
         var3.playSound(null, var0.getX(), var0.getY(), var0.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 1.05F);
         if (var3 instanceof ServerLevel var4) {
            var4.sendParticles(ParticleTypes.ANGRY_VILLAGER, var0.getX(), var0.getY() + 1.4, var0.getZ(), 14, 0.45, 0.45, 0.45, 0.02);
            var4.sendParticles(ParticleTypes.NAUTILUS, var0.getX(), var0.getY() + 1.1, var0.getZ(), 18, 0.5, 0.5, 0.5, 0.05);
         }

         var0.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 2400, 1));
         var0.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 2400, 1));
         var0.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2400, 0));
         var0.heal(20.0F);
         assignSoftAndWet(var0);
         if (JUtils.getStand(var0) == null) {
            JCraft.summon(var3, var0);
         }

         var0.setTarget(var1);
         var1.sendSystemMessage(Component.literal("Yefri: ¡¿KE ME DIJISTEEE?! ¡AHORA VAI A VER CON MI SOFT & WET!").withStyle(ChatFormatting.RED));
      }
   }
}
