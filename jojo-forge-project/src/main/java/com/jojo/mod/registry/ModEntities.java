package com.jojo.mod.registry;

import com.jojo.mod.entity.RoadRollerEntity;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.jojo.mod.entity.projectile.SteelBallProjectile;
import com.jojo.mod.entity.projectile.ThrownKnifeEntity;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
   public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, "jojo");
   public static final RegistryObject<EntityType<TheWorldStandEntity>> THE_WORLD_STAND = ENTITY_TYPES.register(
      "the_world_stand",
      () -> Builder.<TheWorldStandEntity>of(TheWorldStandEntity::new, MobCategory.MISC)
            .sized(0.78F, 1.95F)
            .clientTrackingRange(12)
            .updateInterval(1)
            .fireImmune()
            .build("jojo:the_world_stand")
   );
   public static final RegistryObject<EntityType<ThrownKnifeEntity>> THROWN_KNIFE = ENTITY_TYPES.register(
      "thrown_knife",
      () -> Builder.<ThrownKnifeEntity>of(ThrownKnifeEntity::new, MobCategory.MISC).sized(0.24F, 0.24F).clientTrackingRange(64).updateInterval(1).build("jojo:thrown_knife")
   );
   public static final RegistryObject<EntityType<SteelBallProjectile>> STEEL_BALL_PROJECTILE = ENTITY_TYPES.register(
      "steel_ball_projectile",
      () -> Builder.<SteelBallProjectile>of(SteelBallProjectile::new, MobCategory.MISC).sized(0.34F, 0.34F).clientTrackingRange(64).updateInterval(1).build("jojo:steel_ball_projectile")
   );
   public static final RegistryObject<EntityType<TuskStandEntity>> TUSK_STAND = ENTITY_TYPES.register(
      "tusk_stand",
      () -> Builder.<TuskStandEntity>of(TuskStandEntity::new, MobCategory.MISC).sized(0.68F, 1.75F).clientTrackingRange(12).updateInterval(1).fireImmune().build("jojo:tusk_stand")
   );
   public static final RegistryObject<EntityType<TuskNailProjectile>> TUSK_NAIL_PROJECTILE = ENTITY_TYPES.register(
      "tusk_nail_projectile",
      () -> Builder.<TuskNailProjectile>of(TuskNailProjectile::new, MobCategory.MISC).sized(0.16F, 0.16F).clientTrackingRange(64).updateInterval(1).build("jojo:tusk_nail_projectile")
   );
   public static final RegistryObject<EntityType<TuskRotationHoleEntity>> TUSK_ROTATION_HOLE = ENTITY_TYPES.register(
      "tusk_rotation_hole",
      () -> Builder.<TuskRotationHoleEntity>of(TuskRotationHoleEntity::new, MobCategory.MISC).sized(1.2F, 1.2F).clientTrackingRange(64).updateInterval(1).build("jojo:tusk_rotation_hole")
   );
   public static final RegistryObject<EntityType<RoadRollerEntity>> ROAD_ROLLER = ENTITY_TYPES.register(
      "road_roller",
      () -> Builder.<RoadRollerEntity>of(RoadRollerEntity::new, MobCategory.MISC).sized(5.9F, 3.85F).clientTrackingRange(128).updateInterval(1).fireImmune().build("jojo:road_roller")
   );

   private ModEntities() {
   }

   public static void register(IEventBus eventBus) {
      ENTITY_TYPES.register(eventBus);
   }
}
