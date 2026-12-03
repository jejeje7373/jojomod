package net.arna.jcraft.common.marker;

import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.component.living.CommonVampireComponent;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.NbtUtils;
import net.arna.jcraft.common.util.TriConsumer;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Component.Serializer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public interface Extractors {
   TriConsumer<ResourceLocation, Entity, CompoundTag> ENTITY = (id, entity, compoundTag) -> {
      if (id != null) {
         if (id.equals(Identifiers.POSITION)) {
            Entity vehicle = entity.getVehicle();
            if (vehicle != null) {
               NbtUtils.put(compoundTag, Identifiers.POSITION.toString(), new Vec3(vehicle.getX(), vehicle.getY(), vehicle.getZ()));
            } else {
               NbtUtils.put(compoundTag, Identifiers.POSITION.toString(), new Vec3(entity.getX(), entity.getY(), entity.getZ()));
            }
         } else if (id.equals(Identifiers.VELOCITY)) {
            NbtUtils.put(compoundTag, Identifiers.VELOCITY.toString(), entity.getDeltaMovement());
         } else if (id.equals(Identifiers.PITCH)) {
            compoundTag.putFloat(Identifiers.PITCH.toString(), entity.getXRot());
         } else if (id.equals(Identifiers.YAW)) {
            compoundTag.putFloat(Identifiers.YAW.toString(), entity.getYRot());
         } else if (id.equals(Identifiers.YAW_HEAD)) {
            compoundTag.putFloat(Identifiers.YAW_HEAD.toString(), entity.getYHeadRot());
         } else if (id.equals(Identifiers.FALL_DISTANCE)) {
            compoundTag.putFloat(Identifiers.FALL_DISTANCE.toString(), entity.fallDistance);
         } else if (id.equals(Identifiers.FIRE)) {
            compoundTag.putInt(Identifiers.FIRE.toString(), entity.getRemainingFireTicks());
         } else if (id.equals(Identifiers.AIR)) {
            compoundTag.putInt(Identifiers.AIR.toString(), entity.getAirSupply());
         } else if (id.equals(Identifiers.GROUNDED)) {
            compoundTag.putBoolean(Identifiers.GROUNDED.toString(), entity.onGround());
         } else if (id.equals(Identifiers.INVULNERABLE)) {
            compoundTag.putBoolean(Identifiers.INVULNERABLE.toString(), entity.isInvulnerable());
         } else if (id.equals(Identifiers.PORTAL_COOLDOWN)) {
            compoundTag.putInt(Identifiers.PORTAL_COOLDOWN.toString(), entity.getPortalCooldown());
         } else if (id.equals(Identifiers.UUID)) {
            compoundTag.putUUID(Identifiers.UUID.toString(), entity.getUUID());
         } else if (id.equals(Identifiers.CUSTOM_NAME)) {
            Component component = entity.getCustomName();
            if (component != null) {
               compoundTag.putString(Identifiers.CUSTOM_NAME.toString(), Serializer.toJson(component));
            }
         } else if (id.equals(Identifiers.CUSTOM_NAME_VISIBLE)) {
            compoundTag.putBoolean(Identifiers.CUSTOM_NAME_VISIBLE.toString(), entity.isCustomNameVisible());
         } else if (id.equals(Identifiers.SILENT)) {
            compoundTag.putBoolean(Identifiers.SILENT.toString(), entity.isSilent());
         } else if (id.equals(Identifiers.NO_GRAVITY)) {
            compoundTag.putBoolean(Identifiers.NO_GRAVITY.toString(), entity.isNoGravity());
         } else if (id.equals(Identifiers.GLOWING)) {
            compoundTag.putBoolean(Identifiers.GLOWING.toString(), entity.hasGlowingTag());
         } else if (id.equals(Identifiers.TICKS_FROZEN)) {
            compoundTag.putInt(Identifiers.TICKS_FROZEN.toString(), entity.getTicksFrozen());
         } else if (id.equals(Identifiers.TAGS)) {
            ListTag listTag = new ListTag();

            for (String string : entity.getTags()) {
               listTag.add(StringTag.valueOf(string));
            }

            compoundTag.put(Identifiers.TAGS.toString(), listTag);
         } else if (id.equals(Identifiers.VEHICLE) && entity.getVehicle() != null) {
            compoundTag.putUUID(Identifiers.VEHICLE.toString(), entity.getVehicle().getUUID());
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> LIVING_ENTITY = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof LivingEntity livingEntity) {
         if (id.equals(Identifiers.HEALTH)) {
            compoundTag.putFloat(Identifiers.HEALTH.toString(), livingEntity.getHealth());
         } else if (id.equals(Identifiers.HURT_TIME)) {
            compoundTag.putInt(Identifiers.HURT_TIME.toString(), livingEntity.hurtTime);
         } else if (id.equals(Identifiers.DEATH_TIME)) {
            compoundTag.putInt(Identifiers.DEATH_TIME.toString(), livingEntity.deathTime);
         } else if (id.equals(Identifiers.ABSORPTION_AMOUNT)) {
            compoundTag.putFloat(Identifiers.ABSORPTION_AMOUNT.toString(), livingEntity.getAbsorptionAmount());
         } else if (id.equals(Identifiers.ATTRIBUTES)) {
            compoundTag.put(Identifiers.ATTRIBUTES.toString(), livingEntity.getAttributes().save());
         } else if (id.equals(Identifiers.ACTIVE_EFFECTS)) {
            ListTag listTag = new ListTag();

            for (MobEffectInstance mobEffectInstance : livingEntity.getActiveEffects()) {
               listTag.add(mobEffectInstance.save(new CompoundTag()));
            }

            compoundTag.put(Identifiers.ACTIVE_EFFECTS.toString(), listTag);
         } else if (id.equals(Identifiers.SLEEPING_POSITION) && livingEntity.getSleepingPos().isPresent()) {
            NbtUtils.put(compoundTag, Identifiers.SLEEPING_POSITION.toString(), (Vec3i)livingEntity.getSleepingPos().get());
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> PLAYER = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof Player player) {
         if (id.equals(Identifiers.INVENTORY)) {
            compoundTag.put(Identifiers.INVENTORY.toString(), player.getInventory().save(new ListTag()));
         } else if (id.equals(Identifiers.SELECTED_ITEM_SLOT)) {
            compoundTag.putInt(Identifiers.SELECTED_ITEM_SLOT.toString(), player.getInventory().selected);
         } else if (id.equals(Identifiers.XP_PROGRESS)) {
            compoundTag.putFloat(Identifiers.XP_PROGRESS.toString(), player.experienceProgress);
         } else if (id.equals(Identifiers.XP_LEVEL)) {
            compoundTag.putInt(Identifiers.XP_LEVEL.toString(), player.experienceLevel);
         } else if (id.equals(Identifiers.XP_TOTAL)) {
            compoundTag.putInt(Identifiers.XP_TOTAL.toString(), player.totalExperience);
         } else if (id.equals(Identifiers.SCORE)) {
            compoundTag.putInt(Identifiers.SCORE.toString(), player.getScore());
         } else if (id.equals(Identifiers.FOOD_DATA)) {
            player.getFoodData().addAdditionalSaveData(compoundTag);
         } else if (id.equals(Identifiers.PLAYER_ABILITIES)) {
            player.getAbilities().addSaveData(compoundTag);
         } else if (id.equals(Identifiers.ENDER_CHEST)) {
            compoundTag.put(Identifiers.ENDER_CHEST.toString(), player.getEnderChestInventory().createTag());
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> MOB = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof Mob mob) {
         if (id.equals(Identifiers.CAN_PICKUP_LOOT)) {
            compoundTag.putBoolean(Identifiers.CAN_PICKUP_LOOT.toString(), mob.canPickUpLoot());
         } else if (id.equals(Identifiers.PERSISTENCE_REQUIRED)) {
            compoundTag.putBoolean(Identifiers.PERSISTENCE_REQUIRED.toString(), mob.isPersistenceRequired());
         } else if (id.equals(Identifiers.LEFT_HANDED_MOB)) {
            compoundTag.putBoolean(Identifiers.LEFT_HANDED_MOB.toString(), mob.isLeftHanded());
         } else if (id.equals(Identifiers.NO_AI)) {
            compoundTag.putBoolean(Identifiers.NO_AI.toString(), mob.isLeftHanded());
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> AGEABLE_MOB = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof AgeableMob ageableMob) {
         if (id.equals(Identifiers.AGE)) {
            compoundTag.putInt(Identifiers.AGE.toString(), ageableMob.getAge());
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> VAMPIRE = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof LivingEntity livingEntity) {
         CommonVampireComponent vampire = JComponentPlatformUtils.getVampirism(livingEntity);
         if (vampire != null && vampire.isVampire() && id.equals(Identifiers.BLOOD_GAUGE)) {
            compoundTag.putFloat(Identifiers.BLOOD_GAUGE.toString(), vampire.getBlood());
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> HAMON = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof LivingEntity livingEntity) {
         CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(livingEntity);
         if (hamon != null && JUtils.getSpec(livingEntity) instanceof HamonSpec && id.equals(Identifiers.HAMON_CHARGE)) {
            compoundTag.putFloat(Identifiers.HAMON_CHARGE.toString(), hamon.getHamonCharge());
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> ALL = (id, entity, compoundTag) -> {
      ENTITY.accept(id, entity, compoundTag);
      LIVING_ENTITY.accept(id, entity, compoundTag);
      PLAYER.accept(id, entity, compoundTag);
      MOB.accept(id, entity, compoundTag);
      AGEABLE_MOB.accept(id, entity, compoundTag);
      VAMPIRE.accept(id, entity, compoundTag);
      HAMON.accept(id, entity, compoundTag);
   };
}
