package com.jojo.mod.mob;

import com.jojo.mod.registry.ModCreativeTabs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.MOD
)
public final class ModCustomMobs {
   private static final ResourceLocation SPAWN_EGGS_TAB = new ResourceLocation("minecraft", "spawn_eggs");
   public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, "jojo");
   public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, "jojo");
   public static final RegistryObject<EntityType<HumanStandUserEntity>> STAND_USER = ENTITY_TYPES.register(
      "stand_user", () -> Builder.of(HumanStandUserEntity::new, MobCategory.CREATURE).sized(0.6F, 1.8F).clientTrackingRange(64).build("jojo:stand_user")
   );
   public static final RegistryObject<EntityType<DioBossEntity>> DIO_BOSS = ENTITY_TYPES.register(
      "dio_boss", () -> Builder.of(DioBossEntity::new, MobCategory.MONSTER).sized(0.6F, 1.8F).clientTrackingRange(80).fireImmune().build("jojo:dio_boss")
   );
   public static final RegistryObject<EntityType<SbrRegistrarEntity>> SBR_REGISTRAR = ENTITY_TYPES.register(
      "sbr_registrar", () -> Builder.of(SbrRegistrarEntity::new, MobCategory.CREATURE).sized(0.6F, 1.8F).clientTrackingRange(64).build("jojo:sbr_registrar")
   );
   public static final RegistryObject<EntityType<StevenSteelEntity>> STEVEN_STEEL = ENTITY_TYPES.register(
      "steven_steel", () -> Builder.of(StevenSteelEntity::new, MobCategory.CREATURE).sized(0.6F, 1.8F).clientTrackingRange(64).build("jojo:steven_steel")
   );
   public static final RegistryObject<EntityType<SbrStableMasterEntity>> SBR_STABLE_MASTER = ENTITY_TYPES.register(
      "sbr_stable_master",
      () -> Builder.of(SbrStableMasterEntity::new, MobCategory.CREATURE).sized(0.6F, 1.95F).clientTrackingRange(64).build("jojo:sbr_stable_master")
   );
   public static final RegistryObject<EntityType<YefriEntity>> YEFRI = ENTITY_TYPES.register(
      "yefri", () -> Builder.of(YefriEntity::new, MobCategory.CREATURE).sized(0.6F, 1.8F).clientTrackingRange(64).build("jojo:yefri")
   );
   public static final RegistryObject<EntityType<HabitantEntity>> HABITANT = ENTITY_TYPES.register(
      "habitant", () -> Builder.of(HabitantEntity::new, MobCategory.CREATURE).sized(0.6F, 1.8F).clientTrackingRange(64).build("jojo:habitant")
   );
   public static final RegistryObject<Item> STAND_USER_SPAWN_EGG = ITEMS.register(
      "stand_user_spawn_egg", () -> new ForgeSpawnEggItem(STAND_USER, 3100559, 15120460, new Properties())
   );
   public static final RegistryObject<Item> DIO_BOSS_SPAWN_EGG = ITEMS.register(
      "dio_boss_spawn_egg", () -> new ForgeSpawnEggItem(DIO_BOSS, 15253556, 2271812, new Properties())
   );
   public static final RegistryObject<Item> SBR_REGISTRAR_SPAWN_EGG = ITEMS.register(
      "sbr_registrar_spawn_egg", () -> new ForgeSpawnEggItem(SBR_REGISTRAR, 4881476, 15063116, new Properties())
   );
   public static final RegistryObject<Item> STEVEN_STEEL_SPAWN_EGG = ITEMS.register(
      "steven_steel_spawn_egg", () -> new ForgeSpawnEggItem(STEVEN_STEEL, 8035202, 15790320, new Properties())
   );
   public static final RegistryObject<Item> YEFRI_SPAWN_EGG = ITEMS.register(
      "yefri_spawn_egg", () -> new ForgeSpawnEggItem(YEFRI, 1776415, 3713279, new Properties())
   );
   public static final RegistryObject<Item> HABITANT_SPAWN_EGG = ITEMS.register(
      "habitant_spawn_egg", () -> new ForgeSpawnEggItem(HABITANT, 9662542, 14334597, new Properties())
   );
   public static RegistryObject FUKO;
   public static RegistryObject FUKO_SPAWN_EGG;
   public static final RegistryObject GYRO_ZEPPELI = ENTITY_TYPES.register(
      "gyro_zeppeli", () -> Builder.of(GyroZeppeliEntity::new, MobCategory.CREATURE).sized(0.6F, 1.8F).clientTrackingRange(10).build("jojo:gyro_zeppeli")
   );
   public static final RegistryObject GYRO_ZEPPELI_SPAWN_EGG = ITEMS.register(
      "gyro_zeppeli_spawn_egg", () -> new ForgeSpawnEggItem(GYRO_ZEPPELI, 4929057, 5294200, new Properties())
   );

   private ModCustomMobs() {
   }

   public static void register(IEventBus var0) {
      ENTITY_TYPES.register(var0);
      ITEMS.register(var0);
   }

   @SubscribeEvent
   public static void onCreateAttributes(EntityAttributeCreationEvent var0) {
      var0.put(
         (EntityType)STAND_USER.get(),
         Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 40.0)
            .add(Attributes.MOVEMENT_SPEED, 0.3)
            .add(Attributes.ATTACK_DAMAGE, 5.0)
            .add(Attributes.FOLLOW_RANGE, 28.0)
            .build()
      );
      var0.put(
         (EntityType)DIO_BOSS.get(),
         Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 300.0)
            .add(Attributes.MOVEMENT_SPEED, 0.34)
            .add(Attributes.ATTACK_DAMAGE, 8.0)
            .add(Attributes.ARMOR, 8.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.65)
            .add(Attributes.FOLLOW_RANGE, 36.0)
            .build()
      );
      var0.put(
         (EntityType)SBR_REGISTRAR.get(),
         Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 24.0).build()
      );
      var0.put(
         (EntityType)STEVEN_STEEL.get(),
         Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 24.0).build()
      );
      var0.put(
         (EntityType)SBR_STABLE_MASTER.get(),
         Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 24.0).build()
      );
      FukoSupport.onCreateAttributes(var0);
      var0.put(
         (EntityType)GYRO_ZEPPELI.get(),
         Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 40.0)
            .add(Attributes.MOVEMENT_SPEED, 0.25)
            .add(Attributes.ATTACK_DAMAGE, 4.0)
            .add(Attributes.FOLLOW_RANGE, 24.0)
            .build()
      );
      var0.put(
         (EntityType)YEFRI.get(),
         Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 220.0)
            .add(Attributes.MOVEMENT_SPEED, 0.34)
            .add(Attributes.ATTACK_DAMAGE, 9.0)
            .add(Attributes.ARMOR, 10.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.55)
            .add(Attributes.FOLLOW_RANGE, 36.0)
            .build()
      );
      var0.put(
         (EntityType)HABITANT.get(),
         Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 32.0)
            .add(Attributes.MOVEMENT_SPEED, 0.28)
            .add(Attributes.ATTACK_DAMAGE, 4.5)
            .add(Attributes.FOLLOW_RANGE, 26.0)
            .build()
      );
   }

   @SubscribeEvent
   public static void onBuildCreativeTab(BuildCreativeModeTabContentsEvent var0) {
      if (var0.getTabKey().equals(ModCreativeTabs.JOJO_TAB.getKey()) || var0.getTabKey().location().equals(SPAWN_EGGS_TAB)) {
         var0.accept(STAND_USER_SPAWN_EGG);
         var0.accept(DIO_BOSS_SPAWN_EGG);
         var0.accept(SBR_REGISTRAR_SPAWN_EGG);
         var0.accept(STEVEN_STEEL_SPAWN_EGG);
         var0.accept(FUKO_SPAWN_EGG);
         var0.accept(YEFRI_SPAWN_EGG);
         var0.accept(HABITANT_SPAWN_EGG);
      }

      var0.accept(GYRO_ZEPPELI_SPAWN_EGG);
   }

   static {
      FukoSupport.registerMobs();
   }
}
