package com.jojo.mod.client.cinematic;

import com.jojo.mod.cinematic.TuskAct2CinematicTiming;
import com.jojo.mod.client.animation.ClientPlayerAnimationHandler;
import com.jojo.mod.client.effect.CinematicKanjiRenderer;
import com.jojo.mod.client.finale.RaceFinaleGeckoBridge;
import com.jojo.mod.client.finale.RaceFinaleHudEffects;
import com.jojo.mod.network.S2CRaceCinematicPacket;
import com.jojo.mod.registry.ModSounds;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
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
   private static final ResourceLocation SFX_GOGOGO = new ResourceLocation("jojo", "textures/gui/sfx/gogogo.png");
   private static final ResourceLocation SFX_DODODO = new ResourceLocation("jojo", "textures/gui/sfx/dododo.png");

   public record ActiveView(
      byte sceneId,
      int durationTicks,
      Vec3 anchorA,
      Vec3 anchorB,
      Vec3 anchorC,
      int entityId0,
      int entityId1,
      int entityId2,
      int entityId3,
      int entityId4,
      int entityId5,
      int entityId6,
      int extraFlags
   ) {
      public int entityIdForSlot(int slot) {
         return switch (slot) {
            case 0 -> entityId0;
            case 1 -> entityId1;
            case 2 -> entityId2;
            case 3 -> entityId3;
            case 4 -> entityId4;
            case 5 -> entityId5;
            case 6 -> entityId6;
            default -> -1;
         };
      }
   }

   private static volatile ActiveView activeView = null;
   private static int elapsedTicks = 0;
   private static SoundInstance activeCinematicMusic = null;
   private static RaceFinaleGeckoBridge scene8HorseGeckoBridge = null;

   private RaceCinematicClientState() {
   }

   public static void handlePacket(S2CRaceCinematicPacket packet) {
      if (packet == null || !packet.active()) {
         clear();
         return;
      }
      stopCinematicMusic();
      Minecraft mc = Minecraft.getInstance();
      if (mc != null && mc.player != null) {
         ClientPlayerAnimationHandler.stopRaceFinaleAnimation(mc.player, 0);
      }
      scene8HorseGeckoBridge = null;
      activeView = new ActiveView(
         packet.sceneId(),
         Math.max(1, packet.durationTicks()),
         packet.anchorA(),
         packet.anchorB(),
         packet.anchorC(),
         packet.entityId0(),
         packet.entityId1(),
         packet.entityId2(),
         packet.entityId3(),
         packet.entityId4(),
         packet.entityId5(),
         packet.entityId6(),
         packet.extraFlags()
      );
      elapsedTicks = 0;
      if (packet.sceneId() == 11) {
         if (mc != null) {
            mc.getMusicManager().stopPlaying();
            SimpleSoundInstance music = SimpleSoundInstance.forUI(ModSounds.SBR_FINAL_STRETCH.get(), 1.0F, 0.92F);
            mc.getSoundManager().play(music);
            activeCinematicMusic = music;
         }
      } else if (packet.sceneId() == 8) {
         scene8HorseGeckoBridge = new RaceFinaleGeckoBridge(0);
      }
   }

   public static void clear() {
      stopCinematicMusic();
      scene8HorseGeckoBridge = null;
      Minecraft mc = Minecraft.getInstance();
      if (mc != null && mc.player != null) {
         ClientPlayerAnimationHandler.stopRaceFinaleAnimation(mc.player, 6);
      }
      activeView = null;
      elapsedTicks = 0;
   }

   private static void stopCinematicMusic() {
      if (activeCinematicMusic != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc != null && mc.getSoundManager() != null) {
            mc.getSoundManager().stop(activeCinematicMusic);
         }
         activeCinematicMusic = null;
      }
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
         if (view.sceneId() == 8) {
            float sec = (float)elapsedTicks / 20.0F;
            float p2End = TuskAct2CinematicTiming.PHASE2_END;
            float p3End = TuskAct2CinematicTiming.PHASE3_END;
            float hitEnd = p3End + TuskAct2CinematicTiming.HIT_STOP_SECONDS;
            float fadeStart = TuskAct2CinematicTiming.TOTAL_SECONDS - TuskAct2CinematicTiming.FADE_OUT_SECONDS;
            if (scene8HorseGeckoBridge != null) {
               float speedScale = (sec >= p3End && sec < hitEnd)
                  ? 0.06F
                  : (sec >= hitEnd && sec < fadeStart ? 0.24F : (sec >= p2End && sec < p3End ? 1.28F : 1.05F));
               scene8HorseGeckoBridge.advanceWithScale(1.0F, speedScale, sec >= p2End);
            }
            if (elapsedTicks == TuskAct2CinematicTiming.AIM_START_TICK) {
               ClientPlayerAnimationHandler.playRaceFinaleAnimation(minecraft.player, "tusk_aim_nail", 9);
            } else if (elapsedTicks == TuskAct2CinematicTiming.ANIM_FADE_OUT_TICK) {
               ClientPlayerAnimationHandler.stopRaceFinaleAnimation(minecraft.player, 10);
            }
         }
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
      ActiveView view = activeView;
      if (view == null) {
         return;
      }
      if (view.sceneId() == 8) {
         event.setCanceled(true);
         return;
      }
      ResourceLocation id = event.getOverlay().id();
      if (id.equals(VanillaGuiOverlay.CROSSHAIR.id())
         || id.equals(VanillaGuiOverlay.RECORD_OVERLAY.id())
         || id.equals(VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id())) {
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
      float age = getAge(event.getPartialTick());
      float amount = computeCinematicBarAmount(age, view.durationTicks());
      if (amount > 0.001F) {
         renderCinematicBars(event.getGuiGraphics(), amount);
      }
      renderSceneOverlays(event.getGuiGraphics(), minecraft, view, age);
   }

   private static void renderSceneOverlays(GuiGraphics graphics, Minecraft mc, ActiveView view, float age) {
      int width = mc.getWindow().getGuiScaledWidth();
      int height = mc.getWindow().getGuiScaledHeight();
      float progress = Mth.clamp(age / Math.max(1.0F, (float)view.durationTicks()), 0.0F, 1.0F);

      String subtitle = null;
      int subColor = 0xFFF7E4A6;
      if (view.sceneId() == 3) {
         if (age < 30.0F) {
            subtitle = "Steven Steel: «¡Damas y caballeros! ¡He aquí a los protagonistas de la Steel Ball Run!»";
         } else if (age < 354.0F) {
            int slot = Mth.clamp((int)((age - 30.0F) / 54.0F), 0, 5);
            float localAge = (age - 30.0F) - (float)slot * 54.0F;
            String pName = mc.player != null ? mc.player.getScoreboardName() : "JOHNNY";
            JojoCinematicHudRenderer.renderRaceStartParticipantCard(graphics, mc, width, height, slot, localAge, pName);
            subtitle = "PRESENTACIÓN OFICIAL — " + JojoCinematicHudRenderer.winnerDisplayName(slot, pName).toUpperCase();
            subColor = 0xFFFFE680;
         } else if (age < 414.0F) {
            subtitle = "Steven Steel: «¡Corredores, a sus puestos! ¡Prepárense para la señal de salida!»";
         } else {
            subtitle = "¡COMIENZA LA STEEL BALL RUN — STAGE 1!";
            subColor = 0xFF8CFF7A;
         }
         renderRaceStartCountdown(graphics, mc, width, height, age);
         if (age >= 412.0F) {
            float rushFade = smoothStep((age - 412.0F) / 8.0F) * (1.0F - smoothStep((age - 440.0F) / 10.0F));
            JojoCinematicHudRenderer.renderWhiteAnimeWindLines(graphics, width, height, 0.45F * rushFade, age);
         }
      } else if (view.sceneId() == 11) {
         String pName = mc.player != null ? mc.player.getScoreboardName() : "Johnny";
         JojoCinematicHudRenderer.renderRaceFinishOverlay(graphics, mc, width, height, age, view.extraFlags(), pName);
         if (age >= 1180.0F && age < 1645.0F) {
            float kanjiAlpha = smoothStep(Mth.clamp((age - 1180.0F) / 14.0F, 0.0F, 1.0F));
            renderFramingHudKanjis(
               graphics,
               width,
               height,
               age,
               age >= 1440.0F ? CinematicKanjiRenderer.KANJI_GO_GOLD : CinematicKanjiRenderer.KANJI_GO_PURPLE,
               CinematicKanjiRenderer.KANJI_DO_CRIMSON,
               kanjiAlpha
            );
         }
         String winName = JojoCinematicHudRenderer.winnerDisplayName(view.extraFlags(), pName);
         if (age < 280.0F) {
            subtitle = "¡ÚLTIMA RECTA DE LA ETAPA 1 — LA META ESTÁ A LA VISTA!";
            subColor = 0xFFFFE394;
         } else if (age < 680.0F) {
            subtitle = "¡LOS CORREDORES APRIETAN EL PASO ENTRE POLVO Y GALOPES AL LÍMITE!";
            subColor = 0xFFFFDF84;
         } else if (age < 1180.0F) {
            subtitle = "¡NADIE CONCEDE UN SOLO METRO — TODOS SE ACERCAN CABEZA A CABEZA!";
            subColor = 0xFFFFC96E;
         } else if (age < 1440.0F) {
            subtitle = "¡EL DUELO FINAL ESTALLA AL MÁXIMO — CADA SEGUNDO DECIDE LA GLORIA!";
            subColor = 0xFFFF78D2;
         } else if (age < 1645.0F) {
            subtitle = "¡" + winName.toUpperCase() + " ROMPE EL LÍMITE Y SOBREPASA A TODOS CON VELOCIDAD IMPARABLE!";
            subColor = 0xFF7DFFEC;
         } else {
            subtitle = "★ ¡VICTORIA EN LA STEEL BALL RUN — " + winName.toUpperCase() + " CRUZA LA META EN 1° LUGAR! ★";
            subColor = 0xFFFFE666;
         }
      } else if (view.sceneId() == 4) {
         if (progress < 0.65F) {
            subtitle = "¡Los habitantes salen a animar a los corredores al llegar a la aldea del trayecto!";
         } else {
            subtitle = "Silas Vance: «Interesante... primero me ganaré su confianza.»";
         }
      } else if (view.sceneId() == 5) {
         subtitle = "Gyro Zeppeli: «¿Corriendo la Steel Ball Run? Nyo-ho-ho... necesitarás dominar el Spin.»";
      } else if (view.sceneId() == 6) {
         if (age < 55.0F) {
            subtitle = "Silas Vance: «¿De verdad creíste que era un simple habitante? Qué ingenuo...»";
         } else if (age < 125.0F) {
            subtitle = "Silas Vance: «¡En verdad siempre fui tu enemigo... un asesino enviado para cazar corredores!»";
            subColor = 0xFFFF6E7F;
         } else {
            subtitle = "Silas — Asesino de la SBR: «¡Contempla la verdadera forma de mi Stand!»";
            subColor = 0xFFFF6E7F;
         }
         if (age >= 80.0F) {
            renderFramingHudKanjis(graphics, width, height, age, CinematicKanjiRenderer.KANJI_DO_CRIMSON, CinematicKanjiRenderer.KANJI_GO_PURPLE);
         }
         if (age >= 80.0F && age < 88.0F) {
            int alpha = Math.round((1.0F - (age - 80.0F) / 8.0F) * 120.0F);
            renderScreenFlash(graphics, width, height, (alpha << 24) | 0xB8245E);
         }
      } else if (view.sceneId() == 7) {
         if (age < 92.0F) {
            subtitle = "Has encontrado la Aldea de la Steel Ball Run... un aura misteriosa envuelve el lugar.";
            subColor = 0xFFD9A6FF;
         } else {
            subtitle = "Entre sus calles aguardan secretos, usuarios de Stand y el punto de partida de la gran carrera...";
            subColor = 0xFFE6C2FF;
         }
         renderFramingHudKanjis(graphics, width, height, age, CinematicKanjiRenderer.KANJI_GO_PURPLE, CinematicKanjiRenderer.KANJI_GO_PURPLE);
      } else if (view.sceneId() == 8) {
         float sec = age / 20.0F;
         float p1End = TuskAct2CinematicTiming.PHASE1_END;
         float p2End = TuskAct2CinematicTiming.PHASE2_END;
         float p3End = TuskAct2CinematicTiming.PHASE3_END;
         float hitEnd = p3End + TuskAct2CinematicTiming.HIT_STOP_SECONDS;
         float fadeStart = TuskAct2CinematicTiming.TOTAL_SECONDS - TuskAct2CinematicTiming.FADE_OUT_SECONDS;

         if (sec < p1End) {
            subtitle = "Respira... siente el giro natural en el galope...";
            subColor = 0xFFE6EEFF;
         } else if (sec < p2End) {
            subtitle = "¡El poder de Tusk despierta en la punta de los dedos!";
            subColor = 0xFF9CEFFF;
         } else if (sec < p3End) {
            subtitle = "¡El Rectángulo Dorado converge en tu brazo!";
            subColor = 0xFFFFDF73;
         } else {
            subtitle = "¡TUSK ACT 2 — LA ROTACIÓN ÁUREA!";
            subColor = 0xFFFFE97A;
         }

         // Kanjis pixel-art en los bordes: aparecen recien en Fase 3 mientras crece la tension
         if (sec >= p2End + 0.12F && sec < fadeStart + 0.15F) {
            float kanjiIn = smoothStep((sec - (p2End + 0.12F)) / 0.40F);
            float kanjiOut = sec > (fadeStart - 0.35F) ? 1.0F - smoothStep((sec - (fadeStart - 0.35F)) / 0.50F) : 1.0F;
            renderScene8EdgePixelKanjis(graphics, width, height, sec, kanjiIn * kanjiOut);
         }

         // Lineas de viento radiales (Speedlines): explotan recien en Fase 4 (climax)
         if (sec >= p3End && sec < fadeStart + 0.15F) {
            float speedIn = smoothStep((sec - p3End) / 0.15F);
            float speedOut = sec > (fadeStart - 0.40F) ? 1.0F - smoothStep((sec - (fadeStart - 0.40F)) / 0.55F) : 1.0F;
            RaceFinaleHudEffects.renderFlickeringRadialSpeedlines(graphics, width, height, sec, speedIn * speedOut * 0.85F);
         }

         // Breve flash blanco/dorado al salir del hit-stop
         if (sec >= hitEnd - 0.04F && sec < hitEnd + 0.28F) {
            float peak = sec < hitEnd + 0.04F
               ? smoothStep((sec - (hitEnd - 0.04F)) / 0.08F)
               : (1.0F - smoothStep((sec - (hitEnd + 0.04F)) / 0.24F));
            int alpha = Math.round(peak * 118.0F);
            int flashRgb = sec < hitEnd + 0.06F ? 0xFFFCE8 : 0xFFE45C;
            renderScreenFlash(graphics, width, height, (Mth.clamp(alpha, 0, 140) << 24) | flashRgb);
         }
      } else if (view.sceneId() == 9) {
         if (age >= 56.0F && age < 224.0F) {
            float fadeIn = smoothStep((age - 56.0F) / 36.0F);
            float fadeOut = age > 205.0F ? Mth.clamp((224.0F - age) / 19.0F, 0.0F, 1.0F) : 1.0F;
            renderFramingHudKanjis(graphics, width, height, age, CinematicKanjiRenderer.KANJI_GO_PURPLE, CinematicKanjiRenderer.KANJI_GO_PURPLE, fadeIn * fadeOut);
         }
         if (age >= 10.0F && age < 172.0F) {
            subtitle = "«Si tu corazón duda, no dispares. Crece… y una vez más, se abrirá ante ti la puerta hacia un nuevo camino»";
            subColor = 0xFFEBCCFF;
         } else if (age >= 172.0F && age < 200.0F) {
            subtitle = "¡El disparo de rotación infinita abre un agujero dimensional...!";
            subColor = 0xFFD699FF;
         } else if (age >= 200.0F) {
            subtitle = "¡TUSK ACT 3 DESPIERTA — EL AGUJERO DE LA ROTACIÓN!";
            subColor = 0xFFFFE08A;
         }
         if (age >= 84.0F && age < 92.0F) {
            int alpha = Math.round((1.0F - (age - 84.0F) / 8.0F) * 90.0F);
            renderScreenFlash(graphics, width, height, (alpha << 24) | 0x28D4FF);
         } else if (age >= 158.0F && age < 164.0F) {
            int alpha = Math.round((1.0F - (age - 158.0F) / 6.0F) * 90.0F);
            renderScreenFlash(graphics, width, height, (alpha << 24) | 0x6EEBFF);
         } else if (age >= 200.0F && age < 209.0F) {
            int alpha = Math.round((1.0F - (age - 200.0F) / 9.0F) * 140.0F);
            renderScreenFlash(graphics, width, height, (alpha << 24) | 0xFFF2FF);
         }
      } else if (view.sceneId() == 10) {
         if (age < 42.0F) {
            subtitle = "El Brazo Derecho del Cadáver Sagrado resuena con el Spin...";
            subColor = 0xFFFFB5EC;
         } else {
            subtitle = "¡TUSK ACT 1 DESPIERTA!";
            subColor = 0xFFFF9CE8;
         }
      }

      if (subtitle != null && !subtitle.isEmpty()) {
         int barH = Math.round((float)height * CINEMATIC_BAR_HEIGHT_RATIO);
         int maxLineW = Math.min(width - 40, 360);
         List<FormattedCharSequence> lines = mc.font.split(Component.literal(subtitle), maxLineW);
         int boxW = 0;
         for (FormattedCharSequence line : lines) {
            boxW = Math.max(boxW, mc.font.width(line));
         }
         int lineH = 11;
         int totalH = lines.size() * lineH;
         int startY = height - barH - 8 - totalH;
         graphics.pose().pushPose();
         graphics.pose().translate(0.0F, 0.0F, CINEMATIC_BAR_GUI_Z + 10.0F);
         graphics.fill(width / 2 - boxW / 2 - 10, startY - 4, width / 2 + boxW / 2 + 10, startY + totalH + 3, 0xA8080410);
         for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence line = lines.get(i);
            int lw = mc.font.width(line);
            graphics.drawString(mc.font, line, width / 2 - lw / 2, startY + i * lineH, subColor, true);
         }
         graphics.pose().popPose();
      }
   }

   private static void renderFramingHudKanjis(
      GuiGraphics graphics, int width, int height, float age, ResourceLocation texA, ResourceLocation texB
   ) {
      renderFramingHudKanjis(graphics, width, height, age, texA, texB, 1.0F);
   }

   private static void renderFramingHudKanjis(
      GuiGraphics graphics, int width, int height, float age, ResourceLocation texA, ResourceLocation texB, float alpha
   ) {
      if (alpha <= 0.01F) {
         return;
      }
      int barH = Math.round((float)height * CINEMATIC_BAR_HEIGHT_RATIO);
      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, CINEMATIC_BAR_GUI_Z + 6.0F);
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, Mth.clamp(alpha, 0.0F, 1.0F));
      try {
         for (int i = 0; i < 4; i++) {
            ResourceLocation tex = (i % 2 == 0) ? texA : texB;
            boolean leftSide = i < 2;
            int baseX = leftSide ? 10 + (i % 2) * 18 : width - 42 - (i % 2) * 18;
            int baseY = barH + 14 + (i % 2) * 44;
            float jx = Mth.sin(age * 2.2F + i * 1.9F) * 2.0F;
            float jy = Mth.cos(age * 2.6F + i * 1.3F) * 2.0F - ((age * 0.65F + i * 14.0F) % 18.0F);
            int size = 32;
            graphics.blit(tex, Math.round(baseX + jx), Math.round(baseY + jy), 0.0F, 0.0F, size, size, size, size);
         }
      } finally {
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
      graphics.pose().popPose();
   }

   private static void renderScene8EdgePixelKanjis(GuiGraphics graphics, int width, int height, float sec, float masterAlpha) {
      if (masterAlpha <= 0.01F) {
         return;
      }
      int barH = Math.round((float)height * CINEMATIC_BAR_HEIGHT_RATIO);
      int safeTop = barH + 10;
      int safeBottom = Math.max(safeTop + 36, height - barH - 42);
      float spanY = (float)(safeBottom - safeTop);

      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, CINEMATIC_BAR_GUI_Z - 2.0F);
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      try {
         for (int i = 0; i < 6; i++) {
            boolean leftEdge = (i % 2) == 0;
            int row = i / 2;
            float baseX = leftEdge ? (12.0F + (row == 1 ? 14.0F : 0.0F)) : ((float)width - 46.0F - (row == 1 ? 14.0F : 0.0F));
            float baseY = (float)safeTop + (spanY * ((float)row + 0.15F) / 2.6F);
            float jitterX = Mth.sin(sec * 38.0F + (float)i * 2.1F) * 1.0F;
            float jitterY = Mth.cos(sec * 42.0F + (float)i * 1.7F) * 1.0F;
            float pulse = 0.94F + 0.12F * Mth.sin(sec * 7.5F + (float)i * 1.4F);
            float itemAlpha = Mth.clamp(masterAlpha * (0.78F + 0.22F * Mth.sin(sec * 6.0F + (float)i)), 0.0F, 0.95F);
            ResourceLocation tex = (i % 3 == 1) ? SFX_DODODO : SFX_GOGOGO;

            RenderSystem.setShaderColor(1.0F, 0.92F, 0.56F, itemAlpha);
            graphics.pose().pushPose();
            graphics.pose().translate(baseX + jitterX + 16.0F, baseY + jitterY + 16.0F, 0.0F);
            graphics.pose().scale(pulse, pulse, 1.0F);
            graphics.blit(tex, -16, -16, 0.0F, 0.0F, 32, 32, 32, 32);
            graphics.pose().popPose();
         }
      } finally {
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
         RenderSystem.disableBlend();
         graphics.pose().popPose();
      }
   }

   private static void renderScreenFlash(GuiGraphics graphics, int width, int height, int argb) {
      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, CINEMATIC_BAR_GUI_Z - 5.0F);
      graphics.fill(0, 0, width, height, argb);
      graphics.pose().popPose();
   }

   private static void renderRaceStartCountdown(GuiGraphics graphics, Minecraft mc, int width, int height, float age) {
      String text = null;
      int color = 0xFFFFD147;
      float localT = 0.0F;
      if (age >= 354.0F && age < 374.0F) {
         text = "3";
         localT = (age - 354.0F) / 20.0F;
      } else if (age >= 374.0F && age < 394.0F) {
         text = "2";
         localT = (age - 374.0F) / 20.0F;
      } else if (age >= 394.0F && age < 414.0F) {
         text = "1";
         localT = (age - 394.0F) / 20.0F;
      } else if (age >= 414.0F && age < 446.0F) {
         text = "¡SALIDA!";
         color = 0xFF7DFF6B;
         localT = (age - 414.0F) / 32.0F;
      }
      if (text == null) {
         return;
      }

      float scale = text.length() > 1 ? 2.6F - 0.5F * localT : 4.6F - 1.2F * localT;
      int cx = width / 2;
      int cy = Math.round(height * 0.36F);
      graphics.pose().pushPose();
      graphics.pose().translate(cx, cy, CINEMATIC_BAR_GUI_Z + 20.0F);
      graphics.pose().scale(scale, scale, 1.0F);
      int tw = mc.font.width(text);
      graphics.drawString(mc.font, text, -tw / 2 + 1, -4 + 1, 0xAA000000, false);
      graphics.drawString(mc.font, text, -tw / 2, -4, color, false);
      graphics.pose().popPose();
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
