package com.jojo.mod.mob;

import com.jojo.mod.quest.NpcDialogueServerHandler;
import com.jojo.mod.quest.NpcQuestManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.registries.ForgeRegistries;

public final class FukoSupport {
   private FukoSupport() {
   }

   public static void registerMobs() {
      ModCustomMobs.FUKO = ModCustomMobs.ENTITY_TYPES
         .register("fuko", () -> Builder.of(FukoEntity::new, MobCategory.CREATURE).sized(0.6F, 1.8F).clientTrackingRange(10).build("jojo:fuko"));
      ModCustomMobs.FUKO_SPAWN_EGG = ModCustomMobs.ITEMS
         .register("fuko_spawn_egg", () -> new ForgeSpawnEggItem(ModCustomMobs.FUKO, 2762294, 16106050, new Properties()));
   }

   public static void onCreateAttributes(EntityAttributeCreationEvent var0) {
      var0.put(
         (EntityType)ModCustomMobs.FUKO.get(),
         Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 60.0)
            .add(Attributes.MOVEMENT_SPEED, 0.32)
            .add(Attributes.ATTACK_DAMAGE, 6.0)
            .add(Attributes.ARMOR, 8.0)
            .add(Attributes.FOLLOW_RANGE, 32.0)
            .build()
      );
   }

   public static void onInit(FukoEntity var0, Level var1) {
      var0.setPersistenceRequired();
      var0.sbrHunter = false;
      var0.allyFollowing = true;
      var0.healCooldown = 0;
      if (!var1.isClientSide() && !var0.hasCustomName()) {
         var0.setCustomName(Component.literal("Fuko"));
         var0.setCustomNameVisible(true);
      }
   }

   public static List<StandType> getGoldExperienceOnlyList() {
      StandType var0 = (StandType)JStandTypeRegistry.GOLD_EXPERIENCE.get();
      return var0 != null ? List.of(var0) : Collections.emptyList();
   }

   public static void assignGoldExperience(FukoEntity var0) {
      var0.standAssigned = true;
      var0.sbrHunter = false;
      var0.setStandType(2);
      StandType var1 = (StandType)JStandTypeRegistry.GOLD_EXPERIENCE.get();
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

   public static LivingEntity resolveTarget(FukoEntity var0, LivingEntity var1) {
      if (var1 == null) {
         return null;
      } else {
         if (var1 instanceof StandEntity var2) {
            var1 = var2.hasUser() ? var2.getUser() : null;
         } else if (var1 instanceof AbstractStandEntity var3) {
            var1 = StandMobSupport.getMobOwner(var3);
         }

         return !isValidEnemyTarget(var0, var1) ? null : var1;
      }
   }

   public static boolean isValidEnemyTarget(FukoEntity var0, LivingEntity var1) {
      if (var1 == null || !var1.isAlive() || var1 == var0) {
         return false;
      } else if (var1 instanceof StandEntity || var1 instanceof AbstractStandEntity) {
         return false;
      } else {
         return !(var1 instanceof FukoEntity)
               && !(var1 instanceof StevenSteelEntity)
               && !(var1 instanceof SbrRegistrarEntity)
               && !(var1 instanceof SbrStableMasterEntity)
               && !(var1 instanceof HabitantEntity hab && !hab.isBetrayed())
               && !(var1 instanceof AbstractVillager)
               && !(var1 instanceof IronGolem)
               && !(var1 instanceof AbstractHorse)
            ? var0.allyUuid == null || !var0.allyUuid.equals(var1.getUUID())
            : false;
      }
   }

   public static boolean isProactiveEnemy(FukoEntity var0, Mob var1) {
      if (!isValidEnemyTarget(var0, var1)) {
         return false;
      } else if (var1 instanceof Enemy && !(var1 instanceof Creeper)) {
         return true;
      } else if (var1 instanceof DioBossEntity) {
         return true;
      } else if (var1 instanceof HabitantEntity hab && hab.isSecretEnemy() && hab.isBetrayed()) {
         return true;
      } else if (!(var1 instanceof HumanStandUserEntity var2)) {
         return false;
      } else {
         LivingEntity var3 = var2.getTarget();
         return var2.isSbrHunter() || var3 instanceof Player || var3 == var0;
      }
   }

   public static void tickAllyAi(FukoEntity var0) {
      var0.sbrHunter = false;
      if (!var0.standAssigned || var0.getStandType() != 2 || var0.tickCount % 20 == 0) {
         assignGoldExperience(var0);
      }

      if (!var0.level().isClientSide()) {
         if (var0.healCooldown > 0) {
            var0.healCooldown--;
         }

         LivingEntity var1 = var0.getTarget();
         if (var1 != null && (!var1.isAlive() || !isValidEnemyTarget(var0, var1))) {
            var0.setTarget(null);
            var1 = null;
         }

         if (var1 != null && JUtils.getStand(var0) == null) {
            JCraft.summon(var0.level(), var0);
         }

         Player var2 = var0.allyUuid != null ? var0.level().getPlayerByUUID(var0.allyUuid) : null;
         if (var2 != null && !var2.isAlive()) {
            var2 = null;
         }

         if (var1 == null && var2 != null) {
            LivingEntity var3 = var2.getLastHurtByMob();
            if (isValidEnemyTarget(var0, var3) && var0.distanceToSqr(var3) <= 576.0) {
               var0.setTarget(var3);
               var1 = var3;
            } else {
               LivingEntity var4 = var2.getLastHurtMob();
               if (isValidEnemyTarget(var0, var4) && var0.distanceToSqr(var4) <= 576.0) {
                  var0.setTarget(var4);
                  var1 = var4;
               }
            }
         }

         if (var1 == null && var0.tickCount % 8 == 0) {
            List<Mob> var12 = var0.level().getEntitiesOfClass(Mob.class, var0.getBoundingBox().inflate(24.0));
            Mob var14 = null;
            double var5 = 1.7976931348623157E308;

            for (Mob var8 : var12) {
               boolean var9 = var2 != null && var8.getTarget() == var2 && isValidEnemyTarget(var0, var8);
               if (var9 || isProactiveEnemy(var0, var8)) {
                  double var10 = var0.distanceToSqr(var8);
                  if (var10 < var5) {
                     var5 = var10;
                     var14 = var8;
                  }
               }
            }

            if (var14 != null) {
               var0.setTarget(var14);
            }
         }

         if (var2 != null) {
            double var13 = var0.distanceToSqr(var2);
            if (var0.healCooldown <= 0) {
               boolean var15 = var13 <= 36.0 && var2.getHealth() < var2.getMaxHealth() * 0.75F;
               boolean var6 = var0.getHealth() < var0.getMaxHealth() * 0.6F;
               if (var15 || var6) {
                  var0.healCooldown = 160;
                  if (JUtils.getStand(var0) == null) {
                     JCraft.summon(var0.level(), var0);
                     var0.dismissDelayTicks = 60;
                  }

                  LivingEntity var16 = (LivingEntity)(var15 ? var2 : var0);
                  boolean enhanced = var2 != null && NpcQuestManager.hasFukoEnhancedHeal(var2);
                  var16.heal(enhanced ? 8.0F : 4.0F);
                  if (enhanced) {
                     var16.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 120, 1));
                  }
                  SoundEvent var17 = (SoundEvent)JSoundRegistry.GE_HEAL.get();
                  if (var17 != null) {
                     var0.level().playSound(null, var16.getX(), var16.getY(), var16.getZ(), var17, SoundSource.NEUTRAL, 0.9F, 1.0F);
                  }

                  if (var0.level() instanceof ServerLevel var18) {
                     var18.sendParticles(ParticleTypes.HEART, var16.getX(), var16.getY() + 1.1, var16.getZ(), 8, 0.4, 0.5, 0.4, 0.02);
                     var18.sendParticles(ParticleTypes.SWEEP_ATTACK, var16.getX(), var16.getY() + 1.0, var16.getZ(), 10, 0.45, 0.5, 0.45, 0.02);
                  }
               }
            }
         }
      }
   }

   private static boolean isRedFlower(ItemStack var0) {
      if (var0 == null) {
         return false;
      } else {
         ResourceLocation var1 = ForgeRegistries.ITEMS.getKey(var0.getItem());
         if (var1 == null) {
            return false;
         } else {
            String var2 = var1.toString();
            return "minecraft:poppy".equals(var2) || "minecraft:rose_bush".equals(var2) || "minecraft:red_tulip".equals(var2);
         }
      }
   }

   public static InteractionResult onInteract(FukoEntity var0, Player var1, InteractionHand var2) {
      if (var2 != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else if (var0.level().isClientSide()) {
         return InteractionResult.SUCCESS;
      } else {
         assignGoldExperience(var0);
         ItemStack var4 = var1.getItemInHand(var2);
         if (!var1.isShiftKeyDown() && var1 instanceof net.minecraft.server.level.ServerPlayer sp) {
            NpcDialogueServerHandler.openFukoDialogue(sp, var0);
            return InteractionResult.SUCCESS;
         }
         UUID var3 = var1.getUUID();
         if (var0.allyUuid == null) {
            if (isRedFlower(var4)) {
               if (!var1.getAbilities().instabuild) {
                  var4.shrink(1);
               }

               var0.allyUuid = var3;
               var0.allyFollowing = true;
               var0.setTarget(null);
               var0.setPersistenceRequired();
               var0.setHealth(var0.getMaxHealth());
               var0.modifyReputation(var3, 15);
               SoundEvent var9 = (SoundEvent)JSoundRegistry.GE_HEAL.get();
               var0.level()
                  .playSound(
                     null, var0.getX(), var0.getY(), var0.getZ(), var9 != null ? var9 : SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.9F, 1.05F
                  );
               if (var0.level() instanceof ServerLevel var10) {
                  var10.sendParticles(ParticleTypes.HEART, var0.getX(), var0.getY() + 1.2, var0.getZ(), 12, 0.45, 0.5, 0.45, 0.02);
               }

               var1.sendSystemMessage(
                  Component.literal("Fuko: ¡Gracias por la flor roja! Cuenta conmigo y con mi Gold Experience como tu aliado.")
                     .withStyle(ChatFormatting.GOLD)
               );
               return InteractionResult.SUCCESS;
            } else {
               var1.sendSystemMessage(
                  Component.literal("Fuko: Si me entregas una flor roja (Amapola, Tulipán Rojo o Rosal), me uniré a ti con mi Gold Experience.")
                     .withStyle(ChatFormatting.YELLOW)
               );
               return InteractionResult.CONSUME;
            }
         } else if (var0.allyUuid.equals(var3)) {
            if (isRedFlower(var4)) {
               if (!var1.getAbilities().instabuild) {
                  var4.shrink(1);
               }

               var0.heal(15.0F);
               var0.modifyReputation(var3, 10);
               if (var0.level() instanceof ServerLevel var8) {
                  var8.sendParticles(ParticleTypes.HEART, var0.getX(), var0.getY() + 1.2, var0.getZ(), 10, 0.4, 0.5, 0.4, 0.02);
               }

               return InteractionResult.SUCCESS;
            } else {
               var0.allyFollowing = !var0.allyFollowing;
               var0.setTarget(null);
               if (!var0.allyFollowing) {
                  var0.getNavigation().stop();
                  StandEntity var5 = JUtils.getStand(var0);
                  if (var5 != null) {
                     var5.desummon();
                  }

                  var1.sendSystemMessage(Component.literal("Fuko: Esperaré aquí vigilando enemigos.").withStyle(ChatFormatting.YELLOW));
               } else {
                  var1.sendSystemMessage(Component.literal("Fuko: Te seguiré y atacaré a los enemigos.").withStyle(ChatFormatting.GREEN));
               }

               return InteractionResult.SUCCESS;
            }
         } else {
            var1.sendSystemMessage(Component.literal("Fuko ya es aliada de otro jugador.").withStyle(ChatFormatting.RED));
            return InteractionResult.CONSUME;
         }
      }
   }

   public static void saveAllyData(FukoEntity var0, CompoundTag var1) {
      if (var0.allyUuid != null) {
         var1.putUUID("OwnerUUID", var0.allyUuid);
      }

      var1.putBoolean("Allied", var0.allyUuid != null);
      var1.putBoolean("Staying", !var0.allyFollowing);
   }

   public static void loadAllyData(FukoEntity var0, CompoundTag var1) {
      if (var1.hasUUID("OwnerUUID")) {
         var0.allyUuid = var1.getUUID("OwnerUUID");
      }

      if (var1.contains("Staying")) {
         var0.allyFollowing = !var1.getBoolean("Staying");
      } else {
         var0.allyFollowing = true;
      }

      var0.sbrHunter = false;
   }

   public static void ensureFukoNearStevenSteel(StevenSteelEntity var0) {
      if (!var0.level().isClientSide() && var0.tickCount % 100 == 20) {
         CompoundTag var1 = var0.getPersistentData();
         if (!var1.getBoolean("fuko_spawned")) {
            var1.putBoolean("fuko_spawned", true);
            if (var0.level() instanceof ServerLevel var2) {
               List var6 = var2.getEntitiesOfClass(FukoEntity.class, var0.getBoundingBox().inflate(64.0));
               if (var6.isEmpty()) {
                  EntityType var4 = (EntityType)ModCustomMobs.FUKO.get();
                  FukoEntity var5 = new FukoEntity(var4, var2);
                  var5.moveTo(var0.getX() - 4.0, var0.getY(), var0.getZ() - 3.0, var0.getYRot(), 0.0F);
                  var5.setPersistenceRequired();
                  var5.finalizeSpawn(var2, var2.getCurrentDifficultyAt(var5.blockPosition()), MobSpawnType.STRUCTURE, null, null);
                  assignGoldExperience(var5);
                  var2.addFreshEntity(var5);
               }
            }
         }
      }
   }
}
