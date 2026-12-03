package com.jojo.mod.client.hud;

import com.jojo.mod.client.effect.VampireBloodsuckingClientEffects;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.vampire.VampireClientData;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent.Post;
import net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireVanillaHudTransformHandler {
   private static final int HOTBAR_HIDE_OFFSET = 44;
   private static final int COMBAT_HUD_TRANSITION_TICKS = 10;
   public static final int STAND_ARROW_HOTBAR_HIDE_OFFSET = 44;
   public static final int STAND_ARROW_HOTBAR_TRANSITION_TICKS = 10;
   private static int previousStandArrowHotbarTransitionTicks;
   private static int standArrowHotbarTransitionTicks;
   private static int previousCombatHudTransitionTicks;
   private static int combatHudTransitionTicks;
   private static final int SURVIVAL_STATUS_OFFSET = 18;
   private static final int VANILLA_HEALTH_LEFT_FROM_CENTER = -91;
   private static final int VANILLA_HEALTH_BOTTOM_OFFSET = 39;
   private static final int CINEMATIC_HEALTH_RIGHT_MARGIN = 18;
   private static final int CINEMATIC_HEALTH_CENTER_Y_OFFSET = -54;

   private VampireVanillaHudTransformHandler() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         previousCombatHudTransitionTicks = combatHudTransitionTicks;
         boolean supportedCombatMode = VampireClientData.isCombatMode() && (VampireClientData.isVampire() || StandClientState.isLocalStandOwned());
         if (supportedCombatMode) {
            combatHudTransitionTicks = Math.min(10, combatHudTransitionTicks + 1);
         } else {
            combatHudTransitionTicks = Math.max(0, combatHudTransitionTicks - 1);
         }

         previousStandArrowHotbarTransitionTicks = standArrowHotbarTransitionTicks;
         if (StandArrowUseSequence.isActive()) {
            standArrowHotbarTransitionTicks = Math.min(10, standArrowHotbarTransitionTicks + 1);
         } else {
            standArrowHotbarTransitionTicks = Math.max(0, standArrowHotbarTransitionTicks - 1);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onOverlayPre(Pre event) {
      VampireVanillaHudTransformHandler.OverlayTransform transform = transformFor(event);
      if (!transform.isZero()) {
         PoseStack poseStack = event.getGuiGraphics().pose();
         poseStack.pushPose();
         poseStack.translate(transform.x, transform.y, 0.0F);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onOverlayPost(Post event) {
      VampireVanillaHudTransformHandler.OverlayTransform transform = transformFor(event);
      if (!transform.isZero()) {
         event.getGuiGraphics().pose().popPose();
      }
   }

   private static VampireVanillaHudTransformHandler.OverlayTransform transformFor(RenderGuiOverlayEvent event) {
      String overlayPath = overlayPath(event);
      if (overlayPath.isEmpty()) {
         return VampireVanillaHudTransformHandler.OverlayTransform.ZERO;
      } else {
         float x = 0.0F;
         float y = 0.0F;
         int combatOffset = 0;
         float combatProgress = getCombatHudProgress(event.getPartialTick());
         if (combatProgress > 0.01F) {
            combatOffset = offsetForOverlay(overlayPath, combatProgress);
            y += (float)combatOffset;
         }

         if (isHotbarOverlay(overlayPath)) {
            int standArrowOffset = Math.round(44.0F * getStandArrowHotbarProgress(event.getPartialTick()));
            if (standArrowOffset > combatOffset) {
               y += (float)(standArrowOffset - combatOffset);
            }
         }

         if ("player_health".equals(overlayPath)) {
            float bars = VampireBloodsuckingClientEffects.getLocalCinematicBarAmount(event.getPartialTick());
            if (bars > 0.001F) {
               Minecraft minecraft = Minecraft.getInstance();
               int width = minecraft.getWindow().getGuiScaledWidth();
               int height = minecraft.getWindow().getGuiScaledHeight();
               int originalLeft = width / 2 + -91;
               int originalTop = height - 39;
               int targetLeft = width - 18 - 81;
               int targetTop = height / 2 + -54;
               float progress = smoothStep(bars);
               x += (float)(targetLeft - originalLeft) * progress;
               y += (float)(targetTop - (originalTop + combatOffset)) * progress;
            }
         }

         return new VampireVanillaHudTransformHandler.OverlayTransform(x, y);
      }
   }

   private static String overlayPath(RenderGuiOverlayEvent event) {
      return event.getOverlay() != null && event.getOverlay().id() != null ? event.getOverlay().id().getPath() : "";
   }

   private static int offsetForOverlay(String overlayPath, float progress) {
      if (isHotbarOverlay(overlayPath)) {
         return Math.round(44.0F * eased(progress));
      } else {
         return isSurvivalStatusOverlay(overlayPath) ? Math.round(18.0F * eased(progress)) : 0;
      }
   }

   private static boolean isHotbarOverlay(String path) {
      return "hotbar".equals(path) || "item_name".equals(path) || "selected_item_name".equals(path);
   }

   private static boolean isSurvivalStatusOverlay(String path) {
      return "player_health".equals(path)
         || "armor_level".equals(path)
         || "food_level".equals(path)
         || "air_level".equals(path)
         || "vehicle_health".equals(path)
         || "mount_health".equals(path)
         || "experience_bar".equals(path)
         || "jump_bar".equals(path);
   }

   public static float getStandArrowHotbarProgress(float partialTick) {
      float interpolated = Mth.lerp(
         Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousStandArrowHotbarTransitionTicks, (float)standArrowHotbarTransitionTicks
      );
      float raw = Mth.clamp(interpolated / 10.0F, 0.0F, 1.0F);
      return smoothStep(raw);
   }

   private static float getCombatHudProgress(float partialTick) {
      float interpolated = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), (float)previousCombatHudTransitionTicks, (float)combatHudTransitionTicks);
      return Mth.clamp(interpolated / 10.0F, 0.0F, 1.0F);
   }

   private static float eased(float progress) {
      float p = Mth.clamp(progress, 0.0F, 1.0F);
      return 1.0F - (1.0F - p) * (1.0F - p);
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static record OverlayTransform(float x, float y) {
      private static final VampireVanillaHudTransformHandler.OverlayTransform ZERO = new VampireVanillaHudTransformHandler.OverlayTransform(0.0F, 0.0F);

      private boolean isZero() {
         return Math.abs(this.x) < 0.001F && Math.abs(this.y) < 0.001F;
      }
   }
}
