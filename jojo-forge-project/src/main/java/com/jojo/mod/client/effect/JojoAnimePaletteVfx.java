package com.jojo.mod.client.effect;

import com.jojo.mod.JojoMod;
import com.jojo.mod.cinematic.TuskAct2CinematicTiming;
import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.finale.RaceFinaleClientDirector;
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

/**
 * Post-procesado GLSL (PostChain) estilo JoJo's Bizarre Adventure:
 * - Remapeo real de paleta por luminancia (Gradient Map LUT de 4 paradas) + desplazamiento HSV agresivo.
 * - Transiciones suaves (lerp) entre paleta normal y paletas predefinidas o entre dos paletas.
 * - Paleta B&N de alto contraste para Impact Frames.
 * - Deteccion opcional de bordes cel-shading (Sobel) y viñeta optica dramatica.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class JojoAnimePaletteVfx {
   private static final ResourceLocation SCREEN_CHAIN = new ResourceLocation("jojo", "shaders/post/jojo_anime_palette_chain.json");

   public enum PalettePreset {
      NORMAL(
         0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F,
         new float[]{0.00F, 0.00F, 0.00F}, new float[]{0.33F, 0.33F, 0.33F},
         new float[]{0.67F, 0.67F, 0.67F}, new float[]{1.00F, 1.00F, 1.00F},
         0.0F, new float[]{0.00F, 0.00F, 0.00F}, 0.00F, 0.00F
      ),
      FILM_35MM(
         0.0F, 0.85F, 0.0F, 1.0F, 1.12F, 0.0F,
         new float[]{0.07F, 0.06F, 0.10F}, new float[]{0.34F, 0.28F, 0.24F},
         new float[]{0.76F, 0.66F, 0.50F}, new float[]{1.00F, 0.90F, 0.74F},
         0.08F, new float[]{0.04F, 0.02F, 0.05F}, 0.26F, 0.04F
      ),
      PURPLE_YELLOW(
         1.0F, 0.92F, 0.38F, 1.55F, 1.38F, 0.72F,
         new float[]{0.09F, 0.02F, 0.22F}, new float[]{0.48F, 0.08F, 0.70F},
         new float[]{0.98F, 0.72F, 0.12F}, new float[]{1.00F, 0.96F, 0.56F},
         0.36F, new float[]{0.08F, 0.01F, 0.15F}, 0.34F, 0.14F
      ),
      GREEN_MAGENTA(
         1.0F, 0.92F, 0.72F, 1.58F, 1.40F, 0.70F,
         new float[]{0.02F, 0.16F, 0.14F}, new float[]{0.08F, 0.66F, 0.42F},
         new float[]{0.94F, 0.16F, 0.64F}, new float[]{1.00F, 0.82F, 0.96F},
         0.38F, new float[]{0.02F, 0.11F, 0.09F}, 0.34F, 0.14F
      ),
      COBALT_GOLD(
         1.0F, 0.94F, 0.58F, 1.52F, 1.42F, 0.68F,
         new float[]{0.03F, 0.07F, 0.24F}, new float[]{0.08F, 0.48F, 0.88F},
         new float[]{0.28F, 0.92F, 0.98F}, new float[]{1.00F, 0.92F, 0.42F},
         0.40F, new float[]{0.02F, 0.05F, 0.18F}, 0.30F, 0.18F
      ),
      CRIMSON_TEAL(
         1.0F, 0.92F, 0.86F, 1.52F, 1.38F, 0.70F,
         new float[]{0.18F, 0.02F, 0.06F}, new float[]{0.78F, 0.10F, 0.28F},
         new float[]{0.18F, 0.84F, 0.78F}, new float[]{1.00F, 0.94F, 0.62F},
         0.38F, new float[]{0.14F, 0.01F, 0.05F}, 0.34F, 0.14F
      ),
      IMPACT_BW(
         1.0F, 1.00F, 0.00F, 0.00F, 3.10F, 1.00F,
         new float[]{0.00F, 0.00F, 0.01F}, new float[]{0.02F, 0.02F, 0.04F},
         new float[]{0.96F, 0.96F, 0.99F}, new float[]{1.00F, 1.00F, 1.00F},
         0.92F, new float[]{0.00F, 0.00F, 0.00F}, 0.44F, 0.55F
      );

      final float mode;
      final float strength;
      final float hueShift;
      final float satBoost;
      final float contrast;
      final float lutMix;
      final float[] colorDark;
      final float[] colorMidLow;
      final float[] colorMidHigh;
      final float[] colorLight;
      final float edgeStrength;
      final float[] edgeColor;
      final float vignette;
      final float chromaSplit;

      PalettePreset(
         float mode,
         float strength,
         float hueShift,
         float satBoost,
         float contrast,
         float lutMix,
         float[] colorDark,
         float[] colorMidLow,
         float[] colorMidHigh,
         float[] colorLight,
         float edgeStrength,
         float[] edgeColor,
         float vignette,
         float chromaSplit
      ) {
         this.mode = mode;
         this.strength = strength;
         this.hueShift = hueShift;
         this.satBoost = satBoost;
         this.contrast = contrast;
         this.lutMix = lutMix;
         this.colorDark = colorDark;
         this.colorMidLow = colorMidLow;
         this.colorMidHigh = colorMidHigh;
         this.colorLight = colorLight;
         this.edgeStrength = edgeStrength;
         this.edgeColor = edgeColor;
         this.vignette = vignette;
         this.chromaSplit = chromaSplit;
      }
   }

   private static final PalettePreset[] SCENE3_SPOTLIGHT_PRESETS = {
      PalettePreset.COBALT_GOLD,
      PalettePreset.GREEN_MAGENTA,
      PalettePreset.PURPLE_YELLOW,
      PalettePreset.GREEN_MAGENTA,
      PalettePreset.COBALT_GOLD,
      PalettePreset.CRIMSON_TEAL
   };

   // Estado scriptado opcional para uso general fuera o dentro de cinematicas
   private static PalettePreset scriptedFrom = PalettePreset.NORMAL;
   private static PalettePreset scriptedTo = PalettePreset.NORMAL;
   private static float scriptedBlendTicks = 0.0F;
   private static float scriptedElapsedTicks = 0.0F;
   private static int impactRemainingTicks = 0;
   private static int impactTotalTicks = 0;

   private static PostChain screenChain;
   private static PostPass screenEffectPass;
   private static int screenChainWidth = -1;
   private static int screenChainHeight = -1;
   private static boolean screenChainFailed;

   private JojoAnimePaletteVfx() {
   }

   /** Dispara un impact frame B&N de alto contraste con desvanecimiento suave. */
   public static void triggerImpactFrame(int durationTicks) {
      impactTotalTicks = Math.max(2, durationTicks);
      impactRemainingTicks = impactTotalTicks;
   }

   /** Cambia suavemente hacia una paleta predefinida durante transitionTicks. */
   public static void setScriptedPalette(PalettePreset target, float transitionTicks) {
      PalettePreset safeTarget = target == null ? PalettePreset.NORMAL : target;
      scriptedFrom = scriptedTo;
      scriptedTo = safeTarget;
      scriptedBlendTicks = Math.max(1.0F, transitionTicks);
      scriptedElapsedTicks = 0.0F;
   }

   public static void clearScriptedPalette() {
      scriptedFrom = PalettePreset.NORMAL;
      scriptedTo = PalettePreset.NORMAL;
      scriptedBlendTicks = 0.0F;
      scriptedElapsedTicks = 0.0F;
      impactRemainingTicks = 0;
      impactTotalTicks = 0;
   }

   public static void forceCleanup() {
      if (screenChain != null) {
         closeScreenChain();
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc != null && mc.getMainRenderTarget() != null) {
         mc.getMainRenderTarget().bindWrite(true);
      }
   }

   public static float[] getWinnerAuraRgb(int winnerSlot) {
      return switch (Mth.clamp(winnerSlot, 0, 5)) {
         case 1, 3 -> new float[]{0.32F, 1.00F, 0.56F};
         case 2 -> new float[]{1.00F, 0.84F, 0.22F};
         case 5 -> new float[]{1.00F, 0.24F, 0.48F};
         default -> new float[]{0.30F, 0.94F, 1.00F};
      };
   }

   private static PalettePreset getWinnerPalette(int winnerSlot) {
      return switch (Mth.clamp(winnerSlot, 0, 5)) {
         case 1, 3 -> PalettePreset.GREEN_MAGENTA;
         case 2 -> PalettePreset.PURPLE_YELLOW;
         case 5 -> PalettePreset.CRIMSON_TEAL;
         default -> PalettePreset.COBALT_GOLD;
      };
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase != Phase.END) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.isPaused()) {
         return;
      }
      if (impactRemainingTicks > 0) {
         impactRemainingTicks--;
      }
      if (scriptedElapsedTicks < scriptedBlendTicks) {
         scriptedElapsedTicks = Math.min(scriptedBlendTicks, scriptedElapsedTicks + 1.0F);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPre(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         if (screenChain != null) {
            closeScreenChain();
         }
         return;
      }

      float age = RaceCinematicClientState.getAge(event.getPartialTick());
      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      ShaderParams params = null;
      if (RaceFinaleClientDirector.isActive()) {
         params = computeRaceFinaleParams(
            RaceFinaleClientDirector.getAudioElapsedSeconds(),
            RaceFinaleClientDirector.getWinnerSlot()
         );
      } else if (view != null && (view.sceneId() == 3 || view.sceneId() == 8 || view.sceneId() == 11)) {
         params = computeCinematicParams(view.sceneId(), age);
      } else if (scriptedTo != PalettePreset.NORMAL || scriptedFrom != PalettePreset.NORMAL || impactRemainingTicks > 0) {
         params = computeScriptedParams(event.getPartialTick());
      }

      if (params == null || params.strength <= 0.005F) {
         if (screenChain != null) {
            closeScreenChain();
         }
         return;
      }

      if (screenChainFailed || !ensureScreenChain(mc)) {
         return;
      }

      int width = mc.getWindow().getWidth();
      int height = mc.getWindow().getHeight();
      if (width != screenChainWidth || height != screenChainHeight) {
         screenChain.resize(width, height);
         screenChainWidth = width;
         screenChainHeight = height;
      }

      EffectInstance effect = screenEffectPass.getEffect();
      effect.safeGetUniform("Mode").set(params.mode);
      effect.safeGetUniform("Strength").set(params.strength);
      effect.safeGetUniform("HueShift").set(params.hueShift);
      effect.safeGetUniform("SatBoost").set(params.satBoost);
      effect.safeGetUniform("Contrast").set(params.contrast);
      effect.safeGetUniform("LutMix").set(params.lutMix);
      effect.safeGetUniform("ColorDark").set(params.darkR, params.darkG, params.darkB);
      effect.safeGetUniform("ColorMidLow").set(params.midLowR, params.midLowG, params.midLowB);
      effect.safeGetUniform("ColorMidHigh").set(params.midHighR, params.midHighG, params.midHighB);
      effect.safeGetUniform("ColorLight").set(params.lightR, params.lightG, params.lightB);
      effect.safeGetUniform("EdgeStrength").set(params.edgeStrength);
      effect.safeGetUniform("EdgeColor").set(params.edgeR, params.edgeG, params.edgeB);
      effect.safeGetUniform("Vignette").set(params.vignette);
      effect.safeGetUniform("ChromaSplit").set(params.chromaSplit);
      effect.safeGetUniform("TimeSeconds").set((float)(System.nanoTime() % 10000000000L) / 1.0E9F);

      screenChain.process(event.getPartialTick());
      mc.getMainRenderTarget().bindWrite(true);
   }

   private static ShaderParams computeRaceFinaleParams(float t, int winnerSlot) {
      ShaderParams normal = ShaderParams.fromPreset(PalettePreset.NORMAL);
      ShaderParams film35 = ShaderParams.fromPreset(PalettePreset.FILM_35MM);
      ShaderParams purpleYellow = ShaderParams.fromPreset(PalettePreset.PURPLE_YELLOW);
      ShaderParams greenMagenta = ShaderParams.fromPreset(PalettePreset.GREEN_MAGENTA);
      ShaderParams crimsonTeal = ShaderParams.fromPreset(PalettePreset.CRIMSON_TEAL);
      ShaderParams impact = ShaderParams.fromPreset(PalettePreset.IMPACT_BW);
      ShaderParams winnerPal = ShaderParams.fromPreset(getWinnerPalette(winnerSlot));

      if (t < 0.80F) {
         return ShaderParams.lerp(normal, film35, smoothStep(t / 0.80F));
      } else if (t < 169.85F) {
         return film35;
      } else if (t < 170.00F) {
         return ShaderParams.lerp(film35, impact, smoothStep((t - 169.85F) / 0.15F));
      } else if (t < 170.30F) {
         return ShaderParams.lerp(impact, purpleYellow, smoothStep((t - 170.00F) / 0.30F));
      } else if (t < 196.00F) {
         return purpleYellow;
      } else if (t < 196.18F) {
         return impact;
      } else if (t < 198.20F) {
         return ShaderParams.lerp(impact, greenMagenta, smoothStep((t - 196.18F) / 0.14F));
      } else if (t < 198.38F) {
         return impact;
      } else if (t < 200.00F) {
         return ShaderParams.lerp(impact, crimsonTeal, smoothStep((t - 198.38F) / 0.14F));
      } else if (t < 200.50F) {
         return ShaderParams.lerp(crimsonTeal, winnerPal, smoothStep((t - 200.00F) / 0.50F));
      } else if (t < 223.95F) {
         return winnerPal;
      } else if (t < 224.20F) {
         return ShaderParams.lerp(winnerPal, impact, smoothStep((t - 223.95F) / 0.25F));
      } else if (t < 224.75F) {
         return ShaderParams.lerp(impact, winnerPal, smoothStep((t - 224.20F) / 0.55F));
      } else if (t < 227.00F) {
         return winnerPal;
      } else if (t < 228.85F) {
         return ShaderParams.lerp(winnerPal, normal, smoothStep((t - 227.00F) / 1.85F));
      } else {
         return null;
      }
   }

   private static ShaderParams computeScriptedParams(float partialTick) {
      float t = scriptedBlendTicks <= 0.0F
         ? 1.0F
         : smoothStep((scriptedElapsedTicks + partialTick) / scriptedBlendTicks);
      ShaderParams base = ShaderParams.lerp(
         ShaderParams.fromPreset(scriptedFrom),
         ShaderParams.fromPreset(scriptedTo),
         t
      );
      if (impactRemainingTicks > 0 && impactTotalTicks > 0) {
         float impT = smoothStep((float)impactRemainingTicks / (float)impactTotalTicks);
         return ShaderParams.lerp(base, ShaderParams.fromPreset(PalettePreset.IMPACT_BW), impT);
      }
      return base;
   }

   private static ShaderParams computeCinematicParams(byte sceneId, float age) {
      if (sceneId == 8) {
         float sec = age / 20.0F;
         float p3End = TuskAct2CinematicTiming.PHASE3_END;
         float hitEnd = p3End + TuskAct2CinematicTiming.HIT_STOP_SECONDS;
         float fadeStart = TuskAct2CinematicTiming.TOTAL_SECONDS - TuskAct2CinematicTiming.FADE_OUT_SECONDS;
         float closeAt = TuskAct2CinematicTiming.TOTAL_SECONDS - 0.06F;
         // Fases 1, 2 y 3 sin shader JoJo; explota en Fase 4 (6.8s+)
         if (sec < p3End || sec >= closeAt) {
            return null;
         }
         ShaderParams normal = ShaderParams.fromPreset(PalettePreset.NORMAL);
         ShaderParams goldViolet = ShaderParams.fromPreset(PalettePreset.PURPLE_YELLOW);
         ShaderParams impact = ShaderParams.fromPreset(PalettePreset.IMPACT_BW);

         if (sec < hitEnd) {
            return impact;
         } else if (sec < hitEnd + 0.18F) {
            return ShaderParams.lerp(impact, goldViolet, smoothStep((sec - hitEnd) / 0.18F));
         } else if (sec < fadeStart) {
            return goldViolet;
         } else {
            return ShaderParams.lerp(goldViolet, normal, smoothStep((sec - fadeStart) / Math.max(0.1F, closeAt - fadeStart)));
         }
      }

      if (sceneId == 3) {
         if (age < 30.0F || age >= 354.0F) {
            return null;
         }
         int slot = Mth.clamp((int)((age - 30.0F) / 54.0F), 0, 5);
         float localAge = (age - 30.0F) - (float)slot * 54.0F;
         ShaderParams normal = ShaderParams.fromPreset(PalettePreset.NORMAL);
         ShaderParams target = ShaderParams.fromPreset(SCENE3_SPOTLIGHT_PRESETS[slot]);
         ShaderParams impact = ShaderParams.fromPreset(PalettePreset.IMPACT_BW);

         if (localAge < 3.5F) {
            return ShaderParams.lerp(impact, target, smoothStep(localAge / 3.5F));
         } else if (localAge >= 46.0F) {
            return ShaderParams.lerp(target, normal, smoothStep((localAge - 46.0F) / 8.0F));
         }
         return target;
      }

      if (sceneId == 11) {
         ShaderParams normal = ShaderParams.fromPreset(PalettePreset.NORMAL);
         ShaderParams film35 = ShaderParams.fromPreset(PalettePreset.FILM_35MM);
         ShaderParams purpleYellow = ShaderParams.fromPreset(PalettePreset.PURPLE_YELLOW);
         ShaderParams greenMagenta = ShaderParams.fromPreset(PalettePreset.GREEN_MAGENTA);
         ShaderParams cobaltGold = ShaderParams.fromPreset(PalettePreset.COBALT_GOLD);
         ShaderParams impact = ShaderParams.fromPreset(PalettePreset.IMPACT_BW);

         if (age < 1175.0F) {
            return ShaderParams.lerp(normal, film35, smoothStep(age / 18.0F));
         } else if (age < 1178.0F) {
            // Golpe a blanco y negro de alto contraste entrando al minuto 1:00
            return ShaderParams.lerp(film35, impact, smoothStep((age - 1175.0F) / 3.0F));
         } else if (age < 1184.0F) {
            return ShaderParams.lerp(impact, purpleYellow, smoothStep((age - 1178.0F) / 6.0F));
         } else if (age < 1310.0F) {
            // Paleta Purpura / Amarillo con bordes cel-shading
            return purpleYellow;
         } else if (age < 1332.0F) {
            // Transicion lerp suave entre Purpura/Amarillo -> Verde/Magenta
            return ShaderParams.lerp(purpleYellow, greenMagenta, smoothStep((age - 1310.0F) / 22.0F));
         } else if (age < 1435.0F) {
            // Paleta Verde / Magenta en la batalla de primeros planos
            return greenMagenta;
         } else if (age < 1438.0F) {
            // Impact frame B&N cuando el #1 rompe el limite
            return ShaderParams.lerp(greenMagenta, impact, smoothStep((age - 1435.0F) / 3.0F));
         } else if (age < 1444.0F) {
            return ShaderParams.lerp(impact, cobaltGold, smoothStep((age - 1438.0F) / 6.0F));
         } else if (age < 1640.0F) {
            // Paleta Cobalto / Cian / Oro durante el rebase supersonico
            return cobaltGold;
         } else if (age < 1643.0F) {
            // Impact frame B&N justo al cruzar la Meta
            return ShaderParams.lerp(cobaltGold, impact, smoothStep((age - 1640.0F) / 3.0F));
         } else if (age < 1672.0F) {
            return ShaderParams.lerp(impact, film35, smoothStep((age - 1643.0F) / 29.0F));
         } else {
            return ShaderParams.lerp(film35, normal, smoothStep((age - 1724.0F) / 26.0F));
         }
      }

      return null;
   }

   private static boolean ensureScreenChain(Minecraft mc) {
      if (screenChain != null && screenEffectPass != null) {
         return true;
      }
      try {
         RenderTarget mainTarget = mc.getMainRenderTarget();
         PostChain chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mainTarget, SCREEN_CHAIN);
         RenderTarget swapTarget = chain.getTempTarget("swap");
         if (swapTarget == null) {
            chain.close();
            throw new IOException("Missing 'swap' target in " + SCREEN_CHAIN);
         }
         PostPass effectPass = chain.addPass("jojo_anime_palette", mainTarget, swapTarget);
         chain.addPass("blit", swapTarget, mainTarget);
         screenChain = chain;
         screenEffectPass = effectPass;
         screenChainWidth = mc.getWindow().getWidth();
         screenChainHeight = mc.getWindow().getHeight();
         screenChain.resize(screenChainWidth, screenChainHeight);
         return true;
      } catch (RuntimeException | IOException ex) {
         screenChainFailed = true;
         closeScreenChain();
         JojoMod.LOGGER.error("Failed to create JoJo anime palette post shader", ex);
         return false;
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
   }

   private static float smoothStep(float v) {
      float t = Mth.clamp(v, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      clearScriptedPalette();
      if (screenChain != null) {
         closeScreenChain();
      }
      screenChainFailed = false;
   }

   private record ShaderParams(
      float mode,
      float strength,
      float hueShift,
      float satBoost,
      float contrast,
      float lutMix,
      float darkR,
      float darkG,
      float darkB,
      float midLowR,
      float midLowG,
      float midLowB,
      float midHighR,
      float midHighG,
      float midHighB,
      float lightR,
      float lightG,
      float lightB,
      float edgeStrength,
      float edgeR,
      float edgeG,
      float edgeB,
      float vignette,
      float chromaSplit
   ) {
      private static ShaderParams fromPreset(PalettePreset p) {
         return new ShaderParams(
            p.mode,
            p.strength,
            p.hueShift,
            p.satBoost,
            p.contrast,
            p.lutMix,
            p.colorDark[0], p.colorDark[1], p.colorDark[2],
            p.colorMidLow[0], p.colorMidLow[1], p.colorMidLow[2],
            p.colorMidHigh[0], p.colorMidHigh[1], p.colorMidHigh[2],
            p.colorLight[0], p.colorLight[1], p.colorLight[2],
            p.edgeStrength,
            p.edgeColor[0], p.edgeColor[1], p.edgeColor[2],
            p.vignette,
            p.chromaSplit
         );
      }

      private static ShaderParams lerp(ShaderParams a, ShaderParams b, float t) {
         float k = Mth.clamp(t, 0.0F, 1.0F);
         float hue = b.mode > 0.5F && a.mode < 0.5F
            ? b.hueShift
            : (a.mode > 0.5F && b.mode < 0.5F ? a.hueShift : Mth.lerp(k, a.hueShift, b.hueShift));
         float lut = b.mode > 0.5F && a.mode < 0.5F
            ? b.lutMix
            : (a.mode > 0.5F && b.mode < 0.5F ? a.lutMix : Mth.lerp(k, a.lutMix, b.lutMix));
         return new ShaderParams(
            Mth.lerp(k, a.mode, b.mode),
            Mth.lerp(k, a.strength, b.strength),
            hue,
            Mth.lerp(k, a.satBoost, b.satBoost),
            Mth.lerp(k, a.contrast, b.contrast),
            lut,
            Mth.lerp(k, a.darkR, b.darkR), Mth.lerp(k, a.darkG, b.darkG), Mth.lerp(k, a.darkB, b.darkB),
            Mth.lerp(k, a.midLowR, b.midLowR), Mth.lerp(k, a.midLowG, b.midLowG), Mth.lerp(k, a.midLowB, b.midLowB),
            Mth.lerp(k, a.midHighR, b.midHighR), Mth.lerp(k, a.midHighG, b.midHighG), Mth.lerp(k, a.midHighB, b.midHighB),
            Mth.lerp(k, a.lightR, b.lightR), Mth.lerp(k, a.lightG, b.lightG), Mth.lerp(k, a.lightB, b.lightB),
            Mth.lerp(k, a.edgeStrength, b.edgeStrength),
            Mth.lerp(k, a.edgeR, b.edgeR), Mth.lerp(k, a.edgeG, b.edgeG), Mth.lerp(k, a.edgeB, b.edgeB),
            Mth.lerp(k, a.vignette, b.vignette),
            Mth.lerp(k, a.chromaSplit, b.chromaSplit)
         );
      }
   }
}
