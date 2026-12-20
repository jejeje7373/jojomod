package com.jojo.mod.client.animation;

import com.jojo.mod.JojoMod;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.spin.SpinAnimationNames;
import com.jojo.mod.stand.tusk.TuskAnimationNames;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess.PlayerAssociatedAnimationData;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.MOD,
   value = {Dist.CLIENT}
)
public class ClientPlayerAnimationHandler {
   private static final ResourceLocation JOJO_PLAYER_LAYER_ID = new ResourceLocation("jojo", "jojo_player_layer");
   private static final ResourceLocation TUSK_ARM_LAYER_ID = new ResourceLocation("jojo", "tusk_arm_layer");
   private static final ResourceLocation RACE_FINALE_LAYER_ID = new ResourceLocation("jojo", "race_finale_layer");
   private static final ResourceLocation STONE_MASK_EQUIP_ANIMATION_ID = new ResourceLocation("jojo", "stone_mask_equip");
   private static final ResourceLocation STAND_ARROW_USE_ANIMATION_ID = new ResourceLocation("jojo", "stand_arrow_use");
   private static final Map<UUID, ResourceLocation> ACTIVE_ANIMATION_BY_PLAYER = new ConcurrentHashMap<>();
   private static final Map<UUID, ResourceLocation> ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER = new ConcurrentHashMap<>();
   private static final Map<UUID, ResourceLocation> ACTIVE_RACE_FINALE_ANIMATION_BY_PLAYER = new ConcurrentHashMap<>();
   private static final Map<UUID, ClientPlayerAnimationHandler.PendingTuskArmAnimation> PENDING_TUSK_ARM_ANIMATION_BY_PLAYER = new ConcurrentHashMap<>();
   private static final Set<UUID> PENDING_TUSK_ARM_STOP = ConcurrentHashMap.newKeySet();
   private static final Set<ResourceLocation> MISSING_ANIMATION_WARNED = ConcurrentHashMap.newKeySet();
   private static final Set<UUID> MISSING_LAYER_WARNED = ConcurrentHashMap.newKeySet();

   @SubscribeEvent
   public static void onClientSetup(FMLClientSetupEvent event) {
      event.enqueueWork(() -> {
         JojoMod.LOGGER.info("[JOJO] Registering PlayerAnimator layer");
         PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(JOJO_PLAYER_LAYER_ID, 90, player -> new ModifierLayer());
         PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(TUSK_ARM_LAYER_ID, 100, player -> new ModifierLayer());
         PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(RACE_FINALE_LAYER_ID, 110, player -> new ModifierLayer());
      });
   }

   public static void playStoneMaskEquipAnimation(Player player) {
      playAnimation(player, STONE_MASK_EQUIP_ANIMATION_ID);
   }

   public static boolean playStandArrowUseAnimation(Player player) {
      return playAnimation(player, STAND_ARROW_USE_ANIMATION_ID);
   }

   public static boolean playAnimation(Player player, String animationName) {
      return animationName != null && !animationName.isBlank() ? playAnimation(player, new ResourceLocation("jojo", animationName)) : false;
   }

   public static boolean playAnimationIfChanged(Player player, String animationName) {
      return animationName != null && !animationName.isBlank() ? playAnimationIfChanged(player, new ResourceLocation("jojo", animationName)) : false;
   }

   public static boolean playAnimationAtTick(Player player, String animationName, int startTick) {
      return animationName != null && !animationName.isBlank() ? playAnimationAtTick(player, new ResourceLocation("jojo", animationName), startTick) : false;
   }

   public static boolean playAnimationIfChangedWithFade(Player player, String animationName, int fadeTicks) {
      if (player != null && animationName != null && !animationName.isBlank()) {
         ResourceLocation animationId = new ResourceLocation("jojo", animationName);
         return animationId.equals(ACTIVE_ANIMATION_BY_PLAYER.get(player.getUUID())) ? true : playAnimationWithFade(player, animationId, fadeTicks);
      } else {
         return false;
      }
   }

   public static boolean isAnimationActive(Player player, String animationName) {
      return player != null && animationName != null && !animationName.isBlank()
         ? new ResourceLocation("jojo", animationName).equals(ACTIVE_ANIMATION_BY_PLAYER.get(player.getUUID()))
         : false;
   }

   public static boolean hasActiveAnimation(Player player) {
      return player != null && ACTIVE_ANIMATION_BY_PLAYER.containsKey(player.getUUID());
   }

   public static String getActiveAnimationName(Player player) {
      if (player == null) {
         return "";
      } else {
         ResourceLocation animationId = ACTIVE_ANIMATION_BY_PLAYER.get(player.getUUID());
         return animationId == null ? "" : animationId.getPath();
      }
   }

   public static float getActiveAnimationTick(Player player, float partialTick) {
      if (player instanceof AbstractClientPlayer clientPlayer) {
         ModifierLayer<IAnimation> layer = getJojoPlayerLayer(clientPlayer);
         return layer != null && layer.getAnimation() instanceof KeyframeAnimationPlayer animation
            ? (float)animation.getCurrentTick() + Mth.clamp(partialTick, 0.0F, 1.0F)
            : -1.0F;
      } else {
         return -1.0F;
      }
   }

   public static boolean hasActiveTuskArmAnimation(Player player) {
      if (player instanceof AbstractClientPlayer clientPlayer && ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.containsKey(player.getUUID())) {
         ModifierLayer<IAnimation> layer = getTuskArmLayer(clientPlayer);
         return layer != null && layer.isActive();
      }

      return false;
   }

   public static String getActiveTuskArmAnimationName(Player player) {
      if (player == null) {
         return "";
      } else {
         ResourceLocation animationId = ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.get(player.getUUID());
         return animationId == null ? "" : animationId.getPath();
      }
   }

   public static boolean playTuskArmAnimation(Player player, String animationName, boolean restart) {
      return playArmLayerAnimation(player, animationName, restart, false);
   }

   public static boolean playArmRotationOnlyAnimation(Player player, String animationName, boolean restart) {
      return playArmLayerAnimation(player, animationName, restart, true);
   }

   private static boolean playArmLayerAnimation(Player player, String animationName, boolean restart, boolean rotationOnly) {
      if (player == null || animationName == null || animationName.isBlank()) {
         return false;
      } else if (StandArrowUseSequence.isActiveFor(player)) {
         return false;
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && player instanceof AbstractClientPlayer clientPlayer) {
            ModifierLayer<IAnimation> layer = getTuskArmLayer(clientPlayer);
            if (layer == null) {
               if (MISSING_LAYER_WARNED.add(player.getUUID())) {
                  JojoMod.LOGGER.warn("[JOJO] Tusk arm PlayerAnimator layer is null for {}: {}", player.getName().getString(), TUSK_ARM_LAYER_ID);
               }

               return false;
            } else {
               tickTuskArmAnimation(player);
               ResourceLocation animationId = new ResourceLocation("jojo", animationName);
               UUID playerId = player.getUUID();
               ResourceLocation currentId = ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.get(playerId);
               boolean currentFireStillPlaying = currentId != null && TuskAnimationNames.isArmFire(currentId.getPath()) && layer.isActive();
               if (currentFireStillPlaying) {
                  PENDING_TUSK_ARM_STOP.remove(playerId);
                  PENDING_TUSK_ARM_ANIMATION_BY_PLAYER.put(
                     playerId, new ClientPlayerAnimationHandler.PendingTuskArmAnimation(animationId, restart, rotationOnly)
                  );
                  return true;
               } else {
                  return !restart && animationId.equals(currentId) && layer.isActive()
                     ? true
                     : startTuskArmAnimation(player, layer, animationId, restart, rotationOnly);
               }
            }
         } else {
            return false;
         }
      }
   }

   private static boolean startTuskArmAnimation(
      Player player, ModifierLayer<IAnimation> layer, ResourceLocation animationId, boolean restart, boolean rotationOnly
   ) {
      boolean moving = rotationOnly && isTuskMoving(player);
      ResourceLocation clipId = rotationOnly ? new ResourceLocation("jojo", SpinAnimationNames.tuskArmVariant(animationId.getPath(), moving)) : animationId;
      KeyframeAnimation animation = PlayerAnimationRegistry.getAnimation(clipId);
      if (animation == null) {
         if (MISSING_ANIMATION_WARNED.add(clipId)) {
            JojoMod.LOGGER.warn("[JOJO] Missing Tusk arm animation id: {}", clipId);
         }

         return false;
      } else {
         KeyframeAnimationPlayer keyframePlayer = new KeyframeAnimationPlayer(animation);
         IAnimation animationPlayer = new TuskArmRotationOnlyWrapper(keyframePlayer);
         if (rotationOnly) {
            IAnimation previousAnimation = layer.getAnimation();
            if (previousAnimation != null && !previousAnimation.isActive()) {
               previousAnimation = null;
            }

            animationPlayer = new ClientPlayerAnimationHandler.TuskSpinArmBlendAnimation(
               keyframePlayer, previousAnimation, "spin_steel_ball_charge_right".equals(animationId.getPath()), moving, false
            );
            layer.setAnimation(animationPlayer);
         } else if (!restart && ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.get(player.getUUID()) != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(2, Ease.INOUTSINE), animationPlayer);
         } else {
            layer.setAnimation(animationPlayer);
         }

         ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.put(player.getUUID(), animationId);
         return true;
      }
   }

   public static void updateTuskSpinLocomotionVariant(Player player, boolean moving) {
      if (player instanceof AbstractClientPlayer clientPlayer) {
         UUID playerId = player.getUUID();
         ResourceLocation sourceId = ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.get(playerId);
         if (sourceId != null && SpinAnimationNames.isTuskArmSource(sourceId.getPath())) {
            ModifierLayer<IAnimation> layer = getTuskArmLayer(clientPlayer);
            if (layer != null
               && layer.getAnimation() instanceof ClientPlayerAnimationHandler.TuskSpinArmBlendAnimation current
               && current.isActive()
               && current.usesMovingVariant() != moving) {
               if (!current.isThrowing()) {
                  ResourceLocation variantId = new ResourceLocation("jojo", SpinAnimationNames.tuskArmVariant(sourceId.getPath(), moving));
                  KeyframeAnimation animation = PlayerAnimationRegistry.getAnimation(variantId);
                  if (animation == null) {
                     if (MISSING_ANIMATION_WARNED.add(variantId)) {
                        JojoMod.LOGGER.warn("[JOJO] Missing Tusk Spin locomotion variant: {}", variantId);
                     }
                  } else {
                     KeyframeAnimationPlayer replacementSource = new KeyframeAnimationPlayer(animation, current.getCurrentTick());
                     layer.setAnimation(
                        new ClientPlayerAnimationHandler.TuskSpinArmBlendAnimation(
                           replacementSource, current, "spin_steel_ball_charge_right".equals(sourceId.getPath()), moving, true
                        )
                     );
                  }
               }
            }
         }
      }
   }

   public static void stopTuskArmAnimation(Player player) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && player instanceof AbstractClientPlayer clientPlayer) {
         ModifierLayer<IAnimation> layer = getTuskArmLayer(clientPlayer);
         if (layer != null) {
            UUID playerId = player.getUUID();
            ResourceLocation currentId = ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.get(playerId);
            if (currentId != null
               && SpinAnimationNames.isTuskArmSource(currentId.getPath())
               && layer.getAnimation() instanceof ClientPlayerAnimationHandler.TuskSpinArmBlendAnimation spinAnimation
               && spinAnimation.isActive()) {
               spinAnimation.beginFadeOut();
               ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.remove(playerId);
               PENDING_TUSK_ARM_ANIMATION_BY_PLAYER.remove(playerId);
               PENDING_TUSK_ARM_STOP.remove(playerId);
            } else if (currentId != null && TuskAnimationNames.isArmFire(currentId.getPath()) && layer.isActive()) {
               PENDING_TUSK_ARM_ANIMATION_BY_PLAYER.remove(playerId);
               PENDING_TUSK_ARM_STOP.add(playerId);
            } else {
               forceStopTuskArmAnimation(layer, playerId);
            }
         }
      }
   }

   public static void tickTuskArmAnimation(Player player) {
      if (player instanceof AbstractClientPlayer clientPlayer) {
         UUID playerId = player.getUUID();
         ResourceLocation currentId = ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.get(playerId);
         if (currentId != null && SpinAnimationNames.isTuskArmSource(currentId.getPath())) {
            updateTuskSpinLocomotionVariant(player, isTuskMoving(player));
         } else if (currentId != null && TuskAnimationNames.isArmFire(currentId.getPath())) {
            ModifierLayer<IAnimation> layer = getTuskArmLayer(clientPlayer);
            if (layer != null && !layer.isActive()) {
               if (PENDING_TUSK_ARM_STOP.remove(playerId)) {
                  forceStopTuskArmAnimation(layer, playerId);
               } else {
                  ClientPlayerAnimationHandler.PendingTuskArmAnimation pending = PENDING_TUSK_ARM_ANIMATION_BY_PLAYER.remove(playerId);
                  if (pending != null) {
                     startTuskArmAnimation(player, layer, pending.animationId(), pending.restart(), pending.rotationOnly());
                  } else {
                     forceStopTuskArmAnimation(layer, playerId);
                  }
               }
            }
         }
      }
   }

   private static boolean isTuskMoving(Player player) {
      ResourceLocation bodyAnimation = ACTIVE_ANIMATION_BY_PLAYER.get(player.getUUID());
      return bodyAnimation != null && TuskAnimationNames.isMovement(bodyAnimation.getPath())
         ? !"tusk_idle".equals(bodyAnimation.getPath())
         : player.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4;
   }

   private static void forceStopTuskArmAnimation(ModifierLayer<IAnimation> layer, UUID playerId) {
      layer.setAnimation(null);
      ACTIVE_TUSK_ARM_ANIMATION_BY_PLAYER.remove(playerId);
      PENDING_TUSK_ARM_ANIMATION_BY_PLAYER.remove(playerId);
      PENDING_TUSK_ARM_STOP.remove(playerId);
   }

   public static boolean playAnimationIfChanged(Player player, ResourceLocation animationId) {
      if (player == null || animationId == null) {
         return false;
      } else if (isStandArrowAnimationProtected(player, animationId)) {
         return false;
      } else {
         ResourceLocation current = ACTIVE_ANIMATION_BY_PLAYER.get(player.getUUID());
         return animationId.equals(current) ? true : playAnimation(player, animationId);
      }
   }

   public static boolean playAnimationAtTick(Player player, ResourceLocation animationId, int startTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null || animationId == null) {
         return false;
      } else if (isStandArrowAnimationProtected(player, animationId)) {
         return false;
      } else if (player instanceof AbstractClientPlayer clientPlayer) {
         ModifierLayer<IAnimation> layer = getJojoPlayerLayer(clientPlayer);
         if (layer == null) {
            if (MISSING_LAYER_WARNED.add(player.getUUID())) {
               JojoMod.LOGGER.warn("[JOJO] PlayerAnimator layer is null for {}: {}", player.getName().getString(), JOJO_PLAYER_LAYER_ID);
            }

            return false;
         } else {
            KeyframeAnimation animation = PlayerAnimationRegistry.getAnimation(animationId);
            if (animation == null) {
               if (MISSING_ANIMATION_WARNED.add(animationId)) {
                  JojoMod.LOGGER.warn("[JOJO] Missing player animation id: {}", animationId);
               }

               return false;
            } else {
               layer.setAnimation(new KeyframeAnimationPlayer(animation, Math.max(0, startTick)));
               ACTIVE_ANIMATION_BY_PLAYER.put(player.getUUID(), animationId);
               forceStopTuskArmIfWormhole(player, animationId);
               return true;
            }
         }
      } else {
         return false;
      }
   }

   public static boolean playAnimation(Player player, ResourceLocation animationId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null || animationId == null) {
         return false;
      } else if (isStandArrowAnimationProtected(player, animationId)) {
         return false;
      } else if (player instanceof AbstractClientPlayer clientPlayer) {
         ModifierLayer<IAnimation> layer = getJojoPlayerLayer(clientPlayer);
         if (layer == null) {
            if (MISSING_LAYER_WARNED.add(player.getUUID())) {
               JojoMod.LOGGER.warn("[JOJO] PlayerAnimator layer is null for {}: {}", player.getName().getString(), JOJO_PLAYER_LAYER_ID);
            }

            return false;
         } else {
            KeyframeAnimation animation = PlayerAnimationRegistry.getAnimation(animationId);
            if (animation == null) {
               if (MISSING_ANIMATION_WARNED.add(animationId)) {
                  JojoMod.LOGGER
                     .warn(
                        "[JOJO] Missing player animation id: {}. Put it in assets/{}/player_animation/vampire.json, vampire_skill.json, or a matching exported json.",
                        animationId,
                        "jojo"
                     );
               }

               return false;
            } else {
               layer.setAnimation(new KeyframeAnimationPlayer(animation));
               ACTIVE_ANIMATION_BY_PLAYER.put(player.getUUID(), animationId);
               forceStopTuskArmIfWormhole(player, animationId);
               return true;
            }
         }
      } else {
         return false;
      }
   }

   private static boolean playAnimationWithFade(Player player, ResourceLocation animationId, int fadeTicks) {
      if (fadeTicks <= 0) {
         return playAnimation(player, animationId);
      } else {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null || animationId == null) {
            return false;
         } else if (isStandArrowAnimationProtected(player, animationId)) {
            return false;
         } else if (player instanceof AbstractClientPlayer clientPlayer) {
            ModifierLayer<IAnimation> layer = getJojoPlayerLayer(clientPlayer);
            if (layer == null) {
               if (MISSING_LAYER_WARNED.add(player.getUUID())) {
                  JojoMod.LOGGER.warn("[JOJO] PlayerAnimator layer is null for {}: {}", player.getName().getString(), JOJO_PLAYER_LAYER_ID);
               }

               return false;
            } else {
               KeyframeAnimation animation = PlayerAnimationRegistry.getAnimation(animationId);
               if (animation == null) {
                  if (MISSING_ANIMATION_WARNED.add(animationId)) {
                     JojoMod.LOGGER.warn("[JOJO] Missing player animation id: {}", animationId);
                  }

                  return false;
               } else {
                  layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.INOUTSINE), new KeyframeAnimationPlayer(animation));
                  ACTIVE_ANIMATION_BY_PLAYER.put(player.getUUID(), animationId);
                  forceStopTuskArmIfWormhole(player, animationId);
                  return true;
               }
            }
         } else {
            return false;
         }
      }
   }

   public static void stopJojoAnimation(Player player) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null && player instanceof AbstractClientPlayer clientPlayer) {
         ModifierLayer<IAnimation> layer = getJojoPlayerLayer(clientPlayer);
         if (layer != null) {
            layer.setAnimation(null);
            ACTIVE_ANIMATION_BY_PLAYER.remove(player.getUUID());
         }
      }
   }

   private static boolean isStandArrowAnimationProtected(Player player, ResourceLocation requested) {
      return player != null && requested != null && StandArrowUseSequence.isActiveFor(player) && !STAND_ARROW_USE_ANIMATION_ID.equals(requested);
   }

   private static ModifierLayer<IAnimation> getJojoPlayerLayer(AbstractClientPlayer player) {
      PlayerAssociatedAnimationData animationData = PlayerAnimationAccess.getPlayerAssociatedData(player);
      if (animationData == null) {
         return null;
      } else {
         IAnimation layer = animationData.get(JOJO_PLAYER_LAYER_ID);
         return layer instanceof ModifierLayer ? (ModifierLayer)layer : null;
      }
   }

   private static ModifierLayer<IAnimation> getTuskArmLayer(AbstractClientPlayer player) {
      PlayerAssociatedAnimationData animationData = PlayerAnimationAccess.getPlayerAssociatedData(player);
      if (animationData == null) {
         return null;
      } else {
         IAnimation layer = animationData.get(TUSK_ARM_LAYER_ID);
         return layer instanceof ModifierLayer ? (ModifierLayer)layer : null;
      }
   }

   public static boolean playRaceFinaleAnimation(Player player, String animationName, int fadeTicks) {
      if (!(player instanceof AbstractClientPlayer clientPlayer) || animationName == null || animationName.isBlank()) {
         return false;
      }
      ResourceLocation animationId = new ResourceLocation("jojo", animationName);
      if (animationId.equals(ACTIVE_RACE_FINALE_ANIMATION_BY_PLAYER.get(player.getUUID()))) {
         return true;
      }
      PlayerAssociatedAnimationData animationData = PlayerAnimationAccess.getPlayerAssociatedData(clientPlayer);
      IAnimation rawLayer = animationData == null ? null : animationData.get(RACE_FINALE_LAYER_ID);
      if (!(rawLayer instanceof ModifierLayer<?> rawMod)) {
         if (MISSING_LAYER_WARNED.add(player.getUUID())) {
            JojoMod.LOGGER.warn("[JOJO] PlayerAnimator race finale layer is null for {}: {}", player.getName().getString(), RACE_FINALE_LAYER_ID);
         }
         return false;
      }
      @SuppressWarnings("unchecked")
      ModifierLayer<IAnimation> layer = (ModifierLayer<IAnimation>)rawMod;
      KeyframeAnimation animation = PlayerAnimationRegistry.getAnimation(animationId);
      if (animation == null) {
         if (MISSING_ANIMATION_WARNED.add(animationId)) {
            JojoMod.LOGGER.warn(
               "[JOJO] Missing player_animation json '{}' (assets/jojo/player_animation/{}.json). Usando postura procedural jockey.",
               animationId,
               animationName
            );
         }
         return false;
      }
      if (fadeTicks > 0) {
         layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.INOUTSINE), new KeyframeAnimationPlayer(animation));
      } else {
         layer.setAnimation(new KeyframeAnimationPlayer(animation));
      }
      ACTIVE_RACE_FINALE_ANIMATION_BY_PLAYER.put(player.getUUID(), animationId);
      return true;
   }

   public static boolean hasActiveRaceFinaleAnimation(Player player) {
      if (!(player instanceof AbstractClientPlayer clientPlayer) || !ACTIVE_RACE_FINALE_ANIMATION_BY_PLAYER.containsKey(player.getUUID())) {
         return false;
      }
      PlayerAssociatedAnimationData animationData = PlayerAnimationAccess.getPlayerAssociatedData(clientPlayer);
      IAnimation layer = animationData == null ? null : animationData.get(RACE_FINALE_LAYER_ID);
      return layer instanceof ModifierLayer<?> mod && mod.isActive();
   }

   public static void stopRaceFinaleAnimation(Player player, int fadeTicks) {
      if (player == null) {
         return;
      }
      ACTIVE_RACE_FINALE_ANIMATION_BY_PLAYER.remove(player.getUUID());
      if (player instanceof AbstractClientPlayer clientPlayer) {
         PlayerAssociatedAnimationData animationData = PlayerAnimationAccess.getPlayerAssociatedData(clientPlayer);
         IAnimation rawLayer = animationData == null ? null : animationData.get(RACE_FINALE_LAYER_ID);
         if (rawLayer instanceof ModifierLayer<?> rawMod) {
            @SuppressWarnings("unchecked")
            ModifierLayer<IAnimation> layer = (ModifierLayer<IAnimation>)rawMod;
            if (fadeTicks > 0) {
               layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.INOUTSINE), null);
            } else {
               layer.setAnimation(null);
            }
         }
      }
   }

   private static void forceStopTuskArmIfWormhole(Player var0, ResourceLocation var1) {
      if (!(var0 instanceof AbstractClientPlayer var2) || var1 == null) {
         return;
      }

      if (TuskAnimationNames.isAct3WormholeBodyAnimation(var1.getPath())) {
         ModifierLayer var3 = getTuskArmLayer(var2);
         if (var3 != null) {
            forceStopTuskArmAnimation(var3, var2.getUUID());
         }
      }
   }

   private static record PendingTuskArmAnimation(ResourceLocation animationId, boolean restart, boolean rotationOnly) {
   }

   private static final class TuskSpinArmBlendAnimation implements IAnimation {
      private static final Vec3f ZERO = new Vec3f(0.0F, 0.0F, 0.0F);
      private static final int ENTER_BLEND_TICKS = 5;
      private static final int ACTION_REPLACEMENT_BLEND_TICKS = 3;
      private static final int LOCOMOTION_VARIANT_BLEND_TICKS = 3;
      private static final int THROW_WINDUP_BLEND_TICKS = 2;
      private static final int EXIT_BLEND_TICKS = 5;
      private static final int THROW_RECOVERY_TICKS = 2;
      private static final float CHARGE_ACTION_WEIGHT = 0.9F;
      private final KeyframeAnimationPlayer source;
      private final int transitionTicks;
      private final float actionWeight;
      private final boolean throwing;
      private final boolean movingVariant;
      private final boolean holdSourceDuringTransition;
      private IAnimation transitionFrom;
      private int transitionAge;
      private boolean fadingOut;
      private int fadeOutAge;

      private TuskSpinArmBlendAnimation(
         KeyframeAnimationPlayer source, IAnimation transitionFrom, boolean charging, boolean movingVariant, boolean locomotionVariantChange
      ) {
         this.source = source;
         this.transitionFrom = transitionFrom;
         this.throwing = !charging;
         this.movingVariant = movingVariant;
         this.transitionTicks = locomotionVariantChange ? 3 : (this.throwing ? 2 : (transitionFrom == null ? 5 : 3));
         this.holdSourceDuringTransition = this.throwing && !locomotionVariantChange;
         this.actionWeight = charging ? 0.9F : 1.0F;
      }

      private int getCurrentTick() {
         return this.source.getCurrentTick();
      }

      private boolean usesMovingVariant() {
         return this.movingVariant;
      }

      private boolean isThrowing() {
         return this.throwing;
      }

      private void beginFadeOut() {
         if (!this.fadingOut) {
            this.fadingOut = true;
            this.fadeOutAge = 0;
         }
      }

      public void tick() {
         boolean holdingThrowWindup = this.holdSourceDuringTransition && this.transitionAge < this.transitionTicks;
         if (!holdingThrowWindup) {
            this.source.tick();
         }

         if (this.transitionAge < this.transitionTicks) {
            this.transitionAge++;
            if (this.transitionAge >= this.transitionTicks) {
               this.transitionFrom = null;
            }
         }

         if (this.fadingOut && this.fadeOutAge < 5) {
            this.fadeOutAge++;
         }
      }

      public boolean isActive() {
         return this.fadingOut ? this.fadeOutAge < 5 : this.source.isActive() || this.transitionAge < this.transitionTicks;
      }

      public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
         boolean isRightArm = "rightArm".equals(modelName);
         boolean isLeftArm = "leftArm".equals(modelName);
         if ((isRightArm || isLeftArm) && type == TransformType.ROTATION) {
            Vec3f authoredTarget = this.source.get3DTransform(modelName, type, tickDelta, ZERO);
            if (this.throwing) {
               Vec3f result = authoredTarget;
               float transitionProgress = easedProgress((float)this.transitionAge + tickDelta, this.transitionTicks);
               if (transitionProgress < 1.0F) {
                  Vec3f previous = value0;
                  if (this.transitionFrom != null && this.transitionFrom.isActive()) {
                     previous = this.transitionFrom.get3DTransform(modelName, type, tickDelta, value0);
                  }

                  result = lerpComponents(previous, authoredTarget, transitionProgress);
               }

               if (this.fadingOut) {
                  float exitProgress = easedProgress((float)this.fadeOutAge + tickDelta, 5);
                  result = lerpComponents(result, value0, exitProgress);
               }

               return result;
            } else {
               Quaternionf baseRotation = rotation(value0);
               Quaternionf actionTarget = rotation(authoredTarget);
               float weightedAction = this.actionWeight * this.recoveryWeight(tickDelta);
               Quaternionf resultx = new Quaternionf(baseRotation).slerp(actionTarget, weightedAction).normalize();
               float transitionProgressx = easedProgress((float)this.transitionAge + tickDelta, this.transitionTicks);
               if (transitionProgressx < 1.0F) {
                  Quaternionf previousRotation = new Quaternionf(baseRotation);
                  if (this.transitionFrom != null && this.transitionFrom.isActive()) {
                     previousRotation = rotation(this.transitionFrom.get3DTransform(modelName, type, tickDelta, value0));
                  }

                  resultx = previousRotation.slerp(resultx, transitionProgressx).normalize();
               }

               if (this.fadingOut) {
                  float exitProgress = easedProgress((float)this.fadeOutAge + tickDelta, 5);
                  resultx.slerp(baseRotation, exitProgress).normalize();
               }

               return euler(resultx);
            }
         } else {
            return value0;
         }
      }

      private float recoveryWeight(float tickDelta) {
         if (this.source.isInfinite()) {
            return 1.0F;
         } else {
            int animationEndTick = Math.max(this.source.getData().endTick, this.source.getStopTick());
            float remainingTicks = (float)animationEndTick - ((float)this.source.getCurrentTick() + tickDelta);
            return easedProgress(remainingTicks, 2);
         }
      }

      public void setupAnim(float tickDelta) {
         this.source.setupAnim(tickDelta);
         if (this.transitionFrom != null) {
            this.transitionFrom.setupAnim(tickDelta);
         }
      }

      public FirstPersonMode getFirstPersonMode(float tickDelta) {
         return this.source.getFirstPersonMode(tickDelta);
      }

      public FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
         return this.source.getFirstPersonConfiguration(tickDelta);
      }

      private static Vec3f lerpComponents(Vec3f from, Vec3f to, float progress) {
         return new Vec3f(
            Mth.lerp(progress, value(from.getX()), value(to.getX())),
            Mth.lerp(progress, value(from.getY()), value(to.getY())),
            Mth.lerp(progress, value(from.getZ()), value(to.getZ()))
         );
      }

      private static float easedProgress(float elapsed, int duration) {
         if (duration <= 0) {
            return 1.0F;
         } else {
            float progress = Mth.clamp(elapsed / (float)duration, 0.0F, 1.0F);
            return 0.5F - 0.5F * Mth.cos(3.1415927F * progress);
         }
      }

      private static Quaternionf rotation(Vec3f rotation) {
         return new Quaternionf().rotationZYX(value(rotation.getZ()), value(rotation.getY()), value(rotation.getX()));
      }

      private static Vec3f euler(Quaternionf rotation) {
         Vector3f angles = rotation.getEulerAnglesZYX(new Vector3f());
         return new Vec3f(angles.x, angles.y, angles.z);
      }

      private static float value(Number value) {
         return value == null ? 0.0F : value.floatValue();
      }
   }
}
