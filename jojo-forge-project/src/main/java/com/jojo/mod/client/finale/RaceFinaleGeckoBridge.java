package com.jojo.mod.client.finale;

import com.jojo.mod.JojoMod;
import com.jojo.mod.cinematic.RaceFinaleTimeline;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Controlador de animacion GeckoLib 4.8.4 con prioridad cinematica y transitionLength suave (7 ticks)
 * para disparar "gallop" (0:00-0:59) y "sprint_finale" (desde 1:00).
 * Si falta el .animation.json correspondiente en assets/jojo/animations/, emite un warning sin crashear.
 */
public final class RaceFinaleGeckoBridge implements GeoAnimatable {
   private static final ResourceLocation HORSE_ANIM_JSON = new ResourceLocation("jojo", "animations/sbr_race_horse.animation.json");
   private static final RawAnimation ANIM_GALLOP = RawAnimation.begin().thenLoop("gallop");
   private static final RawAnimation ANIM_SPRINT_FINALE = RawAnimation.begin().thenLoop("sprint_finale");
   private static boolean missingJsonWarned = false;
   private static boolean checkedJsonAvailability = false;
   private static boolean jsonAvailable = false;

   private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
   private final int slotIndex;
   private double animTick = 0.0;
   private float speedMultiplier = 1.0F;
   private boolean effortMode = false;

   public RaceFinaleGeckoBridge(int slotIndex) {
      this.slotIndex = slotIndex;
      checkJsonOnce();
   }

   private static void checkJsonOnce() {
      if (checkedJsonAvailability) {
         return;
      }
      checkedJsonAvailability = true;
      Minecraft mc = Minecraft.getInstance();
      if (mc != null && mc.getResourceManager() != null) {
         jsonAvailable = mc.getResourceManager().getResource(HORSE_ANIM_JSON).isPresent();
         if (!jsonAvailable && !missingJsonWarned) {
            missingJsonWarned = true;
            JojoMod.LOGGER.warn(
               "[JOJO] GeckoLib race horse animation json no encontrado en '{}'. Usando animacion procedural organica de galope/sprint.",
               HORSE_ANIM_JSON
            );
         }
      }
   }

   public static boolean hasExternalGeckoAnimationJson() {
      checkJsonOnce();
      return jsonAvailable;
   }

   public void advance(float deltaTicks, float audioElapsedSeconds, boolean isWinner) {
      float timeScale = RaceFinaleTimeline.getVisualTimeScale(audioElapsedSeconds);
      boolean effort = RaceFinaleTimeline.isEffortMode(audioElapsedSeconds);
      float baseSpeed = effort ? 1.48F : 1.08F;
      if (isWinner && RaceFinaleTimeline.isWinnerSurging(audioElapsedSeconds)) {
         baseSpeed = 1.72F;
      }
      advanceWithScale(deltaTicks, baseSpeed * timeScale, effort);
   }

   public void advanceWithScale(float deltaTicks, float speedScale, boolean effort) {
      this.effortMode = effort;
      this.speedMultiplier = speedScale;
      this.animTick += (double)(deltaTicks * Math.max(0.04F, this.speedMultiplier));
   }

   public float getSpeedMultiplier() {
      return this.speedMultiplier;
   }

   public int getSlotIndex() {
      return this.slotIndex;
   }

   @Override
   public void registerControllers(ControllerRegistrar controllers) {
      controllers.add(
         new AnimationController<>(this, "race_finale_controller", 7, this::predicate)
            .setAnimationSpeedHandler(anim -> (double)anim.getSpeedMultiplier())
      );
   }

   private PlayState predicate(AnimationState<RaceFinaleGeckoBridge> state) {
      state.setAndContinue(this.effortMode ? ANIM_SPRINT_FINALE : ANIM_GALLOP);
      return PlayState.CONTINUE;
   }

   @Override
   public AnimatableInstanceCache getAnimatableInstanceCache() {
      return this.cache;
   }

   @Override
   public double getTick(Object object) {
      return this.animTick;
   }
}
