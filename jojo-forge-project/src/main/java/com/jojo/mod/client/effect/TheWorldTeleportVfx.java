package com.jojo.mod.client.effect;

import com.jojo.mod.JojoMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.RenderGuiEvent.Pre;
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
public final class TheWorldTeleportVfx {
   private static final long NANOS_PER_TICK = 50000000L;
   private static final float FULL_INVERSION_HOLD_TICKS = 1.5F;
   private static final float DURATION_TICKS = 12.0F;
   private static final ResourceLocation SCREEN_CHAIN = new ResourceLocation("jojo", "shaders/post/the_world_teleport_chain.json");
   private static volatile long startedNanos;
   private static PostChain screenChain;
   private static PostPass screenEffectPass;
   private static int screenChainWidth = -1;
   private static int screenChainHeight = -1;
   private static boolean screenChainFailed;
   private static boolean screenChainCloseRequested;

   private TheWorldTeleportVfx() {
   }

   public static void start() {
      startedNanos = System.nanoTime();
      screenChainCloseRequested = false;
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END && startedNanos != 0L) {
         if (ageTicks() >= 13.0F) {
            startedNanos = 0L;
            screenChainCloseRequested = true;
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPre(Pre event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (startedNanos == 0L) {
         if (screenChainCloseRequested || screenChain != null) {
            closeScreenChain();
         }
      } else if (minecraft.level != null && !screenChainFailed && ensureScreenChain(minecraft)) {
         int width = minecraft.getWindow().getWidth();
         int height = minecraft.getWindow().getHeight();
         if (width != screenChainWidth || height != screenChainHeight) {
            screenChain.resize(width, height);
            screenChainWidth = width;
            screenChainHeight = height;
         }

         float returnProgress = Mth.clamp((ageTicks() - 1.5F) / 10.5F, 0.0F, 1.0F);
         float easedReturn = returnProgress * returnProgress * (3.0F - 2.0F * returnProgress);
         float intensity = 1.0F - easedReturn;
         EffectInstance shader = screenEffectPass.getEffect();
         shader.safeGetUniform("Intensity").set(intensity);
         screenChain.process(event.getPartialTick());
         minecraft.getMainRenderTarget().bindWrite(true);
      }
   }

   private static float ageTicks() {
      long started = startedNanos;
      return started == 0L ? 13.0F : Math.max(0.0F, (float)(System.nanoTime() - started) / 5.0E7F);
   }

   private static boolean ensureScreenChain(Minecraft minecraft) {
      if (screenChain != null && screenEffectPass != null) {
         return true;
      } else {
         try {
            RenderTarget mainTarget = minecraft.getMainRenderTarget();
            PostChain chain = new PostChain(minecraft.getTextureManager(), minecraft.getResourceManager(), mainTarget, SCREEN_CHAIN);
            RenderTarget swapTarget = chain.getTempTarget("swap");
            if (swapTarget == null) {
               chain.close();
               throw new IOException("Missing 'swap' target in " + SCREEN_CHAIN);
            } else {
               PostPass effectPass = chain.addPass("jojo_the_world_teleport", mainTarget, swapTarget);
               chain.addPass("blit", swapTarget, mainTarget);
               screenChain = chain;
               screenEffectPass = effectPass;
               screenChainWidth = minecraft.getWindow().getWidth();
               screenChainHeight = minecraft.getWindow().getHeight();
               screenChain.resize(screenChainWidth, screenChainHeight);
               screenChainCloseRequested = false;
               return true;
            }
         } catch (RuntimeException | IOException var5) {
            screenChainFailed = true;
            closeScreenChain();
            JojoMod.LOGGER.error("Failed to create The World teleport post shader", var5);
            return false;
         }
      }
   }

   private static void closeScreenChain() {
      if (screenChain != null) {
         screenChain.close();
      }

      screenChain = null;
      screenEffectPass = null;
      screenChainWidth = -1;
      screenChainHeight = -1;
      screenChainCloseRequested = false;
   }

   private static void reset() {
      startedNanos = 0L;
      screenChainCloseRequested = true;
      screenChainFailed = false;
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      reset();
   }
}
