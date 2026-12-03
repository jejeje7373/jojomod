package net.arna.jcraft.client.gui.hud;

import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.client.ClientTickEvent.Client;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.rendering.FrameCounter;
import net.arna.jcraft.client.rendering.HUDAnimation;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

@OnlyIn(Dist.CLIENT)
public class EpitaphOverlay {
   public static final long FRAME_TIME = 16666666L;
   private static final float VIGNETTE_INTENSITY = 5.0F;
   private static final float VIGNETTE_EXTEND = 0.5F;
   private static FrameCounter frameCounter;
   private static int lastFrame;
   private static EpitaphOverlay.State state = EpitaphOverlay.State.NONE;
   private static boolean shouldStop = false;
   private static int countdown;

   public static void preload() {
      TextureManager texMan = Minecraft.getInstance().getTextureManager();
      ExecutorService executor = Executors.newCachedThreadPool();

      for (EpitaphOverlay.State state : EpitaphOverlay.State.values()) {
         state.preload(texMan, executor);
      }
   }

   public static void start() {
      state = EpitaphOverlay.State.INTRO;
      frameCounter = state.getFrameCounter();
      Objects.requireNonNull(frameCounter).start();
      countdown = 100;
   }

   public static void stop() {
      if (state != EpitaphOverlay.State.NONE) {
         shouldStop = true;
         countdown = -1;
      }
   }

   public static void render() {
      if (shouldRender() && frameCounter != null && state.getAnimation() != null) {
         if (Minecraft.getInstance().isPaused()) {
            frameCounter.pause();
         } else {
            frameCounter.unpause();
         }

         int currentFrame = frameCounter.getCurrentFrame();
         if (currentFrame < 0 || shouldStop && currentFrame < lastFrame) {
            state = state.nextState(shouldStop);
            frameCounter = state.getFrameCounter();
            if (frameCounter != null) {
               frameCounter.start();
            }

            currentFrame = 0;
            shouldStop = false;
         }

         if (state != EpitaphOverlay.State.NONE) {
            EpitaphOverlay.State var10000 = state;
            lastFrame = currentFrame;
            var10000.getFrame(currentFrame).render();
         }
      }
   }

   public static boolean shouldRender() {
      return state != EpitaphOverlay.State.NONE && Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON;
   }

   public static boolean shouldRenderVignette() {
      return shouldRender() && (state != EpitaphOverlay.State.INTRO || lastFrame > 10);
   }

   public static float getVignetteIntensity() {
      return state == EpitaphOverlay.State.INTRO
         ? Mth.lerp(getIntroProgress(), 0.0F, 5.0F)
         : (state == EpitaphOverlay.State.OUTRO ? Mth.lerp(getOutroProgress(), 5.0F, 150.0F) : 5.0F);
   }

   public static float getVignetteExtend() {
      return state == EpitaphOverlay.State.INTRO
         ? Mth.lerp(getIntroProgress(), 0.0F, 0.5F)
         : (state == EpitaphOverlay.State.OUTRO ? Mth.lerp(getOutroProgress(), 0.5F, 0.0F) : 0.5F);
   }

   private static float getIntroProgress() {
      return (float)(lastFrame - 11) / 9.0F;
   }

   private static float getOutroProgress() {
      return (float)lastFrame / 9.0F;
   }

   public static EpitaphOverlay.State getState() {
      return state;
   }

   static {
      ClientTickEvent.CLIENT_POST.register((Client)client -> {
         if (countdown == 0) {
            stop();
         }

         if (countdown >= 0) {
            countdown--;
         }
      });
   }

   public static enum State {
      NONE(null, false),
      INTRO("intro", false),
      LOOP("loop", true),
      OUTRO("outro", false);

      @Nullable
      private final HUDAnimation animation;
      @Nullable
      private final FrameCounter frameCounter;

      private State(@Nullable final String path, final boolean looping) {
         String prefix = "textures/gui/epitaph_overlay/";
         this.animation = path == null
            ? null
            : HUDAnimation.create(
               JCraft.id("textures/gui/epitaph_overlay/" + path + "/atlas.png"), JCraft.id("textures/gui/epitaph_overlay/" + path + "/atlas.json")
            );
         this.frameCounter = this.animation == null ? null : this.animation.createFrameCounter(60.0F, looping);
      }

      private void preload(TextureManager textureManager, Executor executor) {
         if (this.animation != null) {
            this.animation.preload(textureManager, executor);
         }
      }

      public HUDAnimation.Frame getFrame(int index) {
         if (this.animation == null) {
            throw new IllegalStateException("NONE state has no animation.");
         } else {
            return this.animation.getFrame(index);
         }
      }

      public EpitaphOverlay.State nextState(boolean forceOutro) {
         if (this.animation == null) {
            return this;
         } else {
            return forceOutro ? (this == OUTRO ? NONE : OUTRO) : (this == LOOP ? this : values()[(this.ordinal() + 1) % values().length]);
         }
      }

      @Nullable
      public HUDAnimation getAnimation() {
         return this.animation;
      }

      @Nullable
      public FrameCounter getFrameCounter() {
         return this.frameCounter;
      }
   }
}
