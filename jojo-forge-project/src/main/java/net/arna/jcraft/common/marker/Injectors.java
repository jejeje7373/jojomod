package net.arna.jcraft.common.marker;

import java.util.EnumSet;
import java.util.UUID;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.component.living.CommonVampireComponent;
import net.arna.jcraft.common.util.NbtUtils;
import net.arna.jcraft.common.util.TriConsumer;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component.Serializer;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public interface Injectors {
   TriConsumer<ResourceLocation, Entity, CompoundTag> ENTITY = (id, entity, compoundTag) -> {
      if (id != null) {
         if (id.equals(Identifiers.POSITION)
            && compoundTag.contains(Identifiers.POSITION.toString())
            && compoundTag.contains(Identifiers.PITCH.toString())
            && compoundTag.contains(Identifiers.YAW.toString())
            && compoundTag.contains(Identifiers.YAW_HEAD.toString())) {
            Vec3 pos = NbtUtils.getVec3(compoundTag, Identifiers.POSITION.toString());
            float pitch = compoundTag.getFloat(Identifiers.PITCH.toString());
            float yaw = compoundTag.getFloat(Identifiers.YAW.toString());
            float yawHead = compoundTag.getFloat(Identifiers.YAW_HEAD.toString());
            if (entity instanceof ServerPlayer serverPlayer) {
               serverPlayer.teleportTo(serverPlayer.serverLevel(), pos.x(), pos.y(), pos.z(), EnumSet.noneOf(RelativeMovement.class), yaw, pitch);
               serverPlayer.setYHeadRot(yawHead);
               serverPlayer.connection.send(new ClientboundRotateHeadPacket(serverPlayer, (byte)((int)(yaw * 256.0F / 360.0F))));
               serverPlayer.connection.send(new ClientboundTeleportEntityPacket(serverPlayer));
            } else {
               entity.teleportTo(pos.x(), pos.y(), pos.z());
               entity.setYRot(yaw);
               entity.setXRot(pitch);
               entity.setYHeadRot(yawHead);
               entity.setYBodyRot(yaw);
               entity.yRotO = yaw;
               entity.xRotO = pitch;
               if (entity instanceof LivingEntity livingEntity) {
                  livingEntity.yHeadRotO = yawHead;
                  livingEntity.yBodyRotO = yaw;
               }
            }

            if (compoundTag.contains(Identifiers.VEHICLE.toString())) {
               UUID vehicleUuid = compoundTag.getUUID(Identifiers.VEHICLE.toString());
               Entity vehicle = ((ServerLevel)entity.level()).getEntity(vehicleUuid);
               if (vehicle != null) {
                  entity.startRiding(vehicle);
               }
            }
         } else if (id.equals(Identifiers.VELOCITY)) {
            if (compoundTag.contains(Identifiers.VELOCITY.toString())) {
               entity.setDeltaMovement(NbtUtils.getVec3(compoundTag, Identifiers.VELOCITY.toString()));
            } else {
               entity.setDeltaMovement(0.0, 0.0, 0.0);
            }

            if (entity instanceof ServerPlayer serverPlayer) {
               serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
            }
         } else if (id.equals(Identifiers.FALL_DISTANCE)) {
            if (compoundTag.contains(Identifiers.FALL_DISTANCE.toString())) {
               entity.fallDistance = compoundTag.getFloat(Identifiers.FALL_DISTANCE.toString());
            } else {
               entity.fallDistance = 0.0F;
            }
         } else if (id.equals(Identifiers.FIRE)) {
            if (compoundTag.contains(Identifiers.FIRE.toString())) {
               entity.setRemainingFireTicks(compoundTag.getInt(Identifiers.FIRE.toString()));
            } else {
               entity.setRemainingFireTicks(0);
            }
         } else if (id.equals(Identifiers.AIR)) {
            if (compoundTag.contains(Identifiers.AIR.toString())) {
               entity.setAirSupply(compoundTag.getInt(Identifiers.AIR.toString()));
            } else {
               entity.setAirSupply(20);
            }
         } else if (id.equals(Identifiers.GROUNDED)) {
            if (compoundTag.contains(Identifiers.GROUNDED.toString())) {
               entity.setOnGround(compoundTag.getBoolean(Identifiers.GROUNDED.toString()));
            } else {
               entity.setOnGround(true);
            }
         } else if (id.equals(Identifiers.INVULNERABLE)) {
            if (compoundTag.contains(Identifiers.INVULNERABLE.toString())) {
               entity.setInvulnerable(compoundTag.getBoolean(Identifiers.INVULNERABLE.toString()));
            } else {
               entity.setOnGround(true);
            }
         } else if (id.equals(Identifiers.PORTAL_COOLDOWN)) {
            if (compoundTag.contains(Identifiers.PORTAL_COOLDOWN.toString())) {
               entity.setPortalCooldown(compoundTag.getInt(Identifiers.PORTAL_COOLDOWN.toString()));
            } else {
               entity.setPortalCooldown(0);
            }
         } else if (id.equals(Identifiers.UUID) && compoundTag.contains(Identifiers.UUID.toString())) {
            entity.setUUID(compoundTag.getUUID(Identifiers.UUID.toString()));
         } else if (id.equals(Identifiers.CUSTOM_NAME)) {
            String name = compoundTag.getString(Identifiers.CUSTOM_NAME.toString());
            if (name.isEmpty()) {
               entity.setCustomName(null);
            } else {
               entity.setCustomName(Serializer.fromJson(name));
            }
         } else if (id.equals(Identifiers.CUSTOM_NAME_VISIBLE)) {
            if (compoundTag.contains(Identifiers.CUSTOM_NAME_VISIBLE.toString())) {
               entity.setCustomNameVisible(compoundTag.getBoolean(Identifiers.CUSTOM_NAME_VISIBLE.toString()));
            } else {
               entity.setCustomNameVisible(true);
            }
         } else if (id.equals(Identifiers.SILENT)) {
            if (compoundTag.contains(Identifiers.SILENT.toString())) {
               entity.setSilent(compoundTag.getBoolean(Identifiers.SILENT.toString()));
            } else {
               entity.setSilent(false);
            }
         } else if (id.equals(Identifiers.NO_GRAVITY)) {
            if (compoundTag.contains(Identifiers.NO_GRAVITY.toString())) {
               entity.setNoGravity(compoundTag.getBoolean(Identifiers.NO_GRAVITY.toString()));
            } else {
               entity.setNoGravity(false);
            }
         } else if (id.equals(Identifiers.GLOWING)) {
            if (compoundTag.contains(Identifiers.GLOWING.toString())) {
               entity.setGlowingTag(compoundTag.getBoolean(Identifiers.GLOWING.toString()));
            } else {
               entity.setGlowingTag(false);
            }
         } else if (id.equals(Identifiers.TICKS_FROZEN)) {
            if (compoundTag.contains(Identifiers.TICKS_FROZEN.toString())) {
               entity.setTicksFrozen(compoundTag.getInt(Identifiers.TICKS_FROZEN.toString()));
            } else {
               entity.setTicksFrozen(0);
            }
         } else if (id.equals(Identifiers.TAGS)) {
            entity.getTags().clear();
            if (compoundTag.contains(Identifiers.TAGS.toString(), 9)) {
               ListTag list = compoundTag.getList(Identifiers.TAGS.toString(), 8);

               for (int i = 0; i < list.size(); i++) {
                  entity.getTags().add(list.getString(i));
               }
            }
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> LIVING_ENTITY = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof LivingEntity livingEntity) {
         if (id.equals(Identifiers.HEALTH)) {
            if (compoundTag.contains(Identifiers.HEALTH.toString())) {
               livingEntity.setHealth(compoundTag.getFloat(Identifiers.HEALTH.toString()));
            } else {
               livingEntity.setHealth(livingEntity.getMaxHealth());
            }
         } else if (id.equals(Identifiers.HURT_TIME) && compoundTag.contains(Identifiers.HURT_TIME.toString())) {
            livingEntity.hurtTime = compoundTag.getInt(Identifiers.HURT_TIME.toString());
         } else if (id.equals(Identifiers.DEATH_TIME) && compoundTag.contains(Identifiers.DEATH_TIME.toString())) {
            livingEntity.deathTime = compoundTag.getInt(Identifiers.DEATH_TIME.toString());
         } else if (id.equals(Identifiers.ABSORPTION_AMOUNT)) {
            if (compoundTag.contains(Identifiers.ABSORPTION_AMOUNT.toString())) {
               livingEntity.setAbsorptionAmount(compoundTag.getFloat(Identifiers.ABSORPTION_AMOUNT.toString()));
            } else {
               livingEntity.setAbsorptionAmount(0.0F);
            }
         } else if (id.equals(Identifiers.ATTRIBUTES) && compoundTag.contains(Identifiers.ATTRIBUTES.toString(), 9)) {
            livingEntity.getAttributes().load(compoundTag.getList(Identifiers.ATTRIBUTES.toString(), 10));
         } else if (id.equals(Identifiers.ACTIVE_EFFECTS)) {
            livingEntity.getActiveEffectsMap().clear();
            if (compoundTag.contains(Identifiers.ACTIVE_EFFECTS.toString())) {
               ListTag list = compoundTag.getList(Identifiers.ACTIVE_EFFECTS.toString(), 10);

               for (int i = 0; i < list.size(); i++) {
                  CompoundTag tag = list.getCompound(i);
                  MobEffectInstance mobEffectInstance = MobEffectInstance.load(tag);
                  if (mobEffectInstance != null) {
                     livingEntity.getActiveEffectsMap().put(mobEffectInstance.getEffect(), mobEffectInstance);
                  }
               }
            }
         } else if (id.equals(Identifiers.SLEEPING_POSITION) && compoundTag.contains(Identifiers.SLEEPING_POSITION.toString())) {
            livingEntity.setSleepingPos(new BlockPos(NbtUtils.getVec3i(compoundTag, Identifiers.SLEEPING_POSITION.toString())));
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> PLAYER = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof Player player) {
         if (id.equals(Identifiers.INVENTORY)) {
            player.getInventory().clearContent();
            if (compoundTag.contains(Identifiers.INVENTORY.toString())) {
               player.getInventory().load(compoundTag.getList(Identifiers.INVENTORY.toString(), 10));
            }
         } else if (id.equals(Identifiers.SELECTED_ITEM_SLOT)) {
            if (compoundTag.contains(Identifiers.SELECTED_ITEM_SLOT.toString())) {
               player.getInventory().selected = compoundTag.getInt(Identifiers.SELECTED_ITEM_SLOT.toString());
            } else {
               player.getInventory().selected = 0;
            }
         } else if (id.equals(Identifiers.XP_PROGRESS)) {
            if (compoundTag.contains(Identifiers.XP_PROGRESS.toString())) {
               player.experienceProgress = compoundTag.getFloat(Identifiers.XP_PROGRESS.toString());
            } else {
               player.experienceProgress = 0.0F;
            }
         } else if (id.equals(Identifiers.XP_LEVEL)) {
            if (compoundTag.contains(Identifiers.XP_LEVEL.toString())) {
               player.experienceLevel = compoundTag.getInt(Identifiers.XP_LEVEL.toString());
            } else {
               player.experienceLevel = 0;
            }
         } else if (id.equals(Identifiers.XP_TOTAL)) {
            if (compoundTag.contains(Identifiers.XP_TOTAL.toString())) {
               player.totalExperience = compoundTag.getInt(Identifiers.XP_TOTAL.toString());
            } else {
               player.totalExperience = 0;
            }
         } else if (id.equals(Identifiers.SCORE)) {
            if (compoundTag.contains(Identifiers.SCORE.toString())) {
               player.setScore(compoundTag.getInt(Identifiers.SCORE.toString()));
            } else {
               player.setScore(0);
            }
         } else if (id.equals(Identifiers.FOOD_DATA)) {
            player.getFoodData().readAdditionalSaveData(compoundTag);
         } else if (id.equals(Identifiers.PLAYER_ABILITIES)) {
            player.getAbilities().loadSaveData(compoundTag);
         } else if (id.equals(Identifiers.ENDER_CHEST)) {
            player.getEnderChestInventory().fromTag(compoundTag.getList(Identifiers.ENDER_CHEST.toString(), 10));
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> MOB = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof Mob mob) {
         if (id.equals(Identifiers.CAN_PICKUP_LOOT)) {
            if (compoundTag.contains(Identifiers.CAN_PICKUP_LOOT.toString())) {
               mob.setCanPickUpLoot(compoundTag.getBoolean(Identifiers.CAN_PICKUP_LOOT.toString()));
            } else {
               mob.setCanPickUpLoot(false);
            }
         } else if (id.equals(Identifiers.PERSISTENCE_REQUIRED)) {
            if (compoundTag.contains(Identifiers.PERSISTENCE_REQUIRED.toString()) && compoundTag.getBoolean(Identifiers.PERSISTENCE_REQUIRED.toString())) {
               mob.setPersistenceRequired();
            }
         } else if (id.equals(Identifiers.LEFT_HANDED_MOB) && compoundTag.contains(Identifiers.LEFT_HANDED_MOB.toString())) {
            mob.setLeftHanded(compoundTag.getBoolean(Identifiers.LEFT_HANDED_MOB.toString()));
         } else if (id.equals(Identifiers.NO_AI)) {
            if (compoundTag.contains(Identifiers.NO_AI.toString())) {
               mob.setNoAi(compoundTag.getBoolean(Identifiers.NO_AI.toString()));
            } else {
               mob.setNoAi(false);
            }
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> AGABLE_MOB = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof AgeableMob ageableMob) {
         if (id.equals(Identifiers.AGE)) {
            if (compoundTag.contains(Identifiers.AGE.toString())) {
               ageableMob.setAge(compoundTag.getInt(Identifiers.AGE.toString()));
            } else {
               ageableMob.setAge(0);
            }
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> VAMPIRE = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof LivingEntity livingEntity) {
         CommonVampireComponent vampire = JComponentPlatformUtils.getVampirism(livingEntity);
         if (vampire != null && vampire.isVampire() && id.equals(Identifiers.BLOOD_GAUGE)) {
            if (compoundTag.contains(Identifiers.BLOOD_GAUGE.toString())) {
               vampire.setBlood(compoundTag.getFloat(Identifiers.BLOOD_GAUGE.toString()));
            } else {
               vampire.resetBlood();
            }
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> HAMON = (id, entity, compoundTag) -> {
      if (id != null && entity instanceof LivingEntity livingEntity) {
         CommonHamonComponent hamon = JComponentPlatformUtils.getHamon(livingEntity);
         if (hamon != null && id.equals(Identifiers.HAMON_CHARGE)) {
            if (compoundTag.contains(Identifiers.HAMON_CHARGE.toString())) {
               hamon.setHamonCharge(compoundTag.getFloat(Identifiers.HAMON_CHARGE.toString()));
            } else {
               hamon.resetHamonCharge();
            }
         }
      }
   };
   TriConsumer<ResourceLocation, Entity, CompoundTag> ALL = (id, entity, compoundTag) -> {
      ENTITY.accept(id, entity, compoundTag);
      LIVING_ENTITY.accept(id, entity, compoundTag);
      PLAYER.accept(id, entity, compoundTag);
      MOB.accept(id, entity, compoundTag);
      AGABLE_MOB.accept(id, entity, compoundTag);
      VAMPIRE.accept(id, entity, compoundTag);
      HAMON.accept(id, entity, compoundTag);
   };
}
