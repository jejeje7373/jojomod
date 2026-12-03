package com.jojo.mod.client.cinematic;

import com.jojo.mod.network.S2CRaceCinematicPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Estado cliente, bloqueo de controles y renderizado de barras cinematograficas
 * para las escenas nativas de la carrera Steel Ball Run.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class RaceCinematicClientState {
   private static final int BAR_ENTER_TICKS = 12;
   private static final int BAR_EXIT_TICKS = 16;
   private static final float CINEMATIC_BAR_HEIGHT_RATIO = 0.11F;
   private static final float CINEMATIC_BAR_GUI_Z = 540.0F;

   public record ActiveView(
      byte sceneId,
      int durationTicks,
      Vec3 anchorA,
      Vec3 anchorB,
      Vec3 anchorC,
      int entityId0,
      int entityId1,
      int entityId2
   ) {
   }

   private static volatile ActiveView activeView = null;
   private static int elapsedTicks = 0;

   private RaceCinematicClientState() {
   }

   public static void handlePacket(S2CRaceCinematicPacket packet) {
      if (packet == null || !packet.active()) {
         clear();
         return;
      }
      activeView = new ActiveView(
         packet.sceneId(),
         Math.max(1, packet.durationTicks()),
         packet.anchorA(),
         packet.anchorB(),
         packet.anchorC(),
         packet.entityId0(),
         packet.entityId1(),
         packet.entityId2()
      );
      elapsedTicks = 0;
   }

   public static void clear() {
      activeView = null;
      elapsedTicks = 0;
   }

   public static boolean isActive() {
      return activeView != null;
   }

   public static ActiveView getActiveView() {
      return activeView;
   }

   public static float getAge(float partialTick) {
      return (float)elapsedTicks + Mth.clamp(partialTick, 0.0F, 1.0F);
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase != Phase.END) {
         return;
      }
      ActiveView view = activeView;
      if (view == null) {
         return;
      }
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null || minecraft.player == null) {
         clear();
         return;
      }
      if (!minecraft.isPaused()) {
         elapsedTicks++;
         if (elapsedTicks > view.durationTicks() + 20) {
            clear();
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onMovementInput(MovementInputUpdateEvent event) {
      if (!isActive()) {
         return;
      }
      Input input = event.getInput();
      if (input != null) {
         input.leftImpulse = 0.0F;
         input.forwardImpulse = 0.0F;
         input.up = false;
         input.down = false;
         input.left = false;
         input.right = false;
         input.jumping = false;
         // Impide que el jugador se desmonte accidentalmente del asiento con Shift en la Escena 2
         input.shiftKeyDown = false;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onInteractionKey(InteractionKeyMappingTriggered event) {
      if (isActive()) {
         event.setCanceled(true);
         event.setSwingHand(false);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
      if (isActive() && event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPost(RenderGuiEvent.Post event) {
      ActiveView view = activeView;
      if (view == null) {
         return;
      }
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null || minecraft.player == null) {
         return;
      }
      float age = getAge(minecraft.getFrameTime());
      float amount = computeCinematicBarAmount(age, view.durationTicks());
      if (amount > 0.001F) {
         renderCinematicBars(event.getGuiGraphics(), amount);
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      clear();
   }

   private static float computeCinematicBarAmount(float age, int durationTicks) {
      float duration = Math.max(1.0F, (float)durationTicks);
      if (age < 0.0F || age >= duration) {
         return 0.0F;
      }
      float enter = Mth.clamp(age / (float)BAR_ENTER_TICKS, 0.0F, 1.0F);
      float exitWindow = Math.min((float)BAR_EXIT_TICKS, duration * 0.25F);
      float exitStart = duration - exitWindow;
      float exit = age > exitStart ? Mth.clamp((duration - age) / Math.max(1.0F, exitWindow), 0.0F, 1.0F) : 1.0F;
      return Math.min(enter, exit);
   }

   private static void renderCinematicBars(GuiGraphics graphics, float amount) {
      Minecraft minecraft = Minecraft.getInstance();
      int width = minecraft.getWindow().getGuiScaledWidth();
      int height = minecraft.getWindow().getGuiScaledHeight();
      int fullHeight = Math.max(1, Math.round((float)height * CINEMATIC_BAR_HEIGHT_RATIO));
      float progress = smoothStep(amount);
      int topY = Math.round((float)(-fullHeight) + (float)fullHeight * progress);
      int bottomY = Math.round((float)height - (float)fullHeight * progress);
      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, CINEMATIC_BAR_GUI_Z);
      graphics.fill(0, topY, width, topY + fullHeight, 0xFF000000);
      graphics.fill(0, bottomY, width, bottomY + fullHeight, 0xFF000000);
      graphics.pose().popPose();
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }
}
