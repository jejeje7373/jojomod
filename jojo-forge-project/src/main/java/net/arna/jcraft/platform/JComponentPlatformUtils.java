package net.arna.jcraft.platform;

import dev.architectury.injectables.annotations.ExpectPlatform;
import dev.architectury.injectables.annotations.ExpectPlatform.Transformed;
import java.util.Optional;
import net.arna.jcraft.api.component.entity.CommonGrabComponent;
import net.arna.jcraft.api.component.entity.CommonGravityComponent;
import net.arna.jcraft.api.component.entity.CommonTimeStopComponent;
import net.arna.jcraft.api.component.living.CommonBombTrackerComponent;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.component.living.CommonGravityShiftComponent;
import net.arna.jcraft.api.component.living.CommonGunslingerComponent;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.component.living.CommonMiscComponent;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.component.living.CommonVampireComponent;
import net.arna.jcraft.api.component.player.CommonPhComponent;
import net.arna.jcraft.api.component.player.CommonSpecComponent;
import net.arna.jcraft.api.component.world.CommonShockwaveHandlerComponent;
import net.arna.jcraft.api.component.world.CommonTexasHoldEmComponent;
import net.arna.jcraft.platform.forge.JComponentPlatformUtilsImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class JComponentPlatformUtils {
   @ExpectPlatform
   @Transformed
   public static CommonStandComponent getStandComponent(LivingEntity entity) {
      return JComponentPlatformUtilsImpl.getStandComponent(entity);
   }

   @ExpectPlatform
   @Transformed
   public static CommonSpecComponent getSpecData(LivingEntity livingEntity) {
      return JComponentPlatformUtilsImpl.getSpecData(livingEntity);
   }

   @ExpectPlatform
   @Transformed
   public static CommonPhComponent getPhData(Player player) {
      return JComponentPlatformUtilsImpl.getPhData(player);
   }

   @ExpectPlatform
   @Transformed
   public static CommonCooldownsComponent getCooldowns(LivingEntity entity) {
      return JComponentPlatformUtilsImpl.getCooldowns(entity);
   }

   @ExpectPlatform
   @Transformed
   public static Optional<CommonTimeStopComponent> getTimeStopData(Entity entity) {
      return JComponentPlatformUtilsImpl.getTimeStopData(entity).map(c -> (CommonTimeStopComponent)c);
   }

   @ExpectPlatform
   @Transformed
   public static CommonMiscComponent getMiscData(LivingEntity entity) {
      return JComponentPlatformUtilsImpl.getMiscData(entity);
   }

   @ExpectPlatform
   @Transformed
   public static CommonBombTrackerComponent getBombTracker(LivingEntity entity) {
      return JComponentPlatformUtilsImpl.getBombTracker(entity);
   }

   @ExpectPlatform
   @Transformed
   public static CommonGrabComponent getGrab(LivingEntity entity) {
      return JComponentPlatformUtilsImpl.getGrab(entity);
   }

   @ExpectPlatform
   @Transformed
   public static CommonHitPropertyComponent getHitProperties(LivingEntity livingEntity) {
      return JComponentPlatformUtilsImpl.getHitProperties(livingEntity);
   }

   @ExpectPlatform
   @Transformed
   public static Optional<CommonGravityComponent> getGravity(Entity entity) {
      return JComponentPlatformUtilsImpl.getGravity(entity).map(c -> (CommonGravityComponent)c);
   }

   @ExpectPlatform
   @Transformed
   public static CommonGravityShiftComponent getGravityShift(LivingEntity entity) {
      return JComponentPlatformUtilsImpl.getGravityShift(entity);
   }

   @ExpectPlatform
   @Transformed
   public static CommonShockwaveHandlerComponent getShockwaveHandler(Level world) {
      return JComponentPlatformUtilsImpl.getShockwaveHandler(world);
   }

   @ExpectPlatform
   @Transformed
   public static CommonTexasHoldEmComponent getTexasHoldEmComponent(Level world) {
      return JComponentPlatformUtilsImpl.getTexasHoldEmHandler(world);
   }

   @ExpectPlatform
   @Transformed
   public static CommonHamonComponent getHamon(LivingEntity living) {
      return JComponentPlatformUtilsImpl.getHamon(living);
   }

   @ExpectPlatform
   @Transformed
   public static CommonVampireComponent getVampirism(LivingEntity living) {
      return JComponentPlatformUtilsImpl.getVampirism(living);
   }

   @ExpectPlatform
   @Transformed
   public static CommonGunslingerComponent getGunslinger(LivingEntity living) {
      return JComponentPlatformUtilsImpl.getGunslinger(living);
   }
}
