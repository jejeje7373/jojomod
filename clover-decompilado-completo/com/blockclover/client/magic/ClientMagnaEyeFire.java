package com.blockclover.client.magic;

import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.magic.MagnaSkillRules;
import com.blockclover.skill.SkillCueState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent;
import net.neoforged.neoforge.client.event.RenderBlockScreenEffectEvent.OverlayType;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientMagnaEyeFire {
   private static final int PALETTE_1 = 11019290;
   private static final int PALETTE_2 = 15493662;
   private static final int PALETTE_3 = 16300074;
   private static boolean registered;
   private static long lastCutCueFrom = Long.MIN_VALUE;
   private static long lastCutLocalStart = Long.MIN_VALUE;
   private static int lastCutRemoved;
   private static long lastShedOutCueFrom = Long.MIN_VALUE;
   private static long lastShedOutLocalStart = Long.MIN_VALUE;

   private ClientMagnaEyeFire() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(ClientMagnaEyeFire::onBlockScreenEffect);
         NeoForge.EVENT_BUS.addListener(ClientMagnaEyeFire::onGuiLayerPost);
         NeoForge.EVENT_BUS.addListener(e -> clear());
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getLevel().isClientSide()) {
               clear();
            }
         });
      }
   }

   public static void clear() {
      lastCutCueFrom = Long.MIN_VALUE;
      lastCutLocalStart = Long.MIN_VALUE;
      lastCutRemoved = 0;
      lastShedOutCueFrom = Long.MIN_VALUE;
      lastShedOutLocalStart = Long.MIN_VALUE;
   }

   private static boolean managesFireOverlay(LocalPlayer player) {
      if (!ClientSkills.enabled()) {
         return false;
      } else {
         return !"magna".equals(ClientSkills.equippedBook()) && !"magna".equals(ClientSkills.own().book())
            ? lastCutLocalStart != Long.MIN_VALUE || lastShedOutLocalStart != Long.MIN_VALUE
            : true;
      }
   }

   private static void observeCues(LocalPlayer player, long now) {
      if (player.isInLava()) {
         lastCutCueFrom = Long.MIN_VALUE;
         lastCutLocalStart = Long.MIN_VALUE;
         lastCutRemoved = 0;
      }

      for (SkillCueState cue : ClientSkills.cues(player.getId())) {
         String kind = cue.kind();
         if ("cold_cuff_cut".equals(kind) || "singe_the_hem_cut".equals(kind)) {
            if (cue.from() > lastCutCueFrom) {
               lastCutCueFrom = cue.from();
               lastCutLocalStart = now;
               lastCutRemoved = (int)Math.round(cue.number("removed", 0.0));
            }
         } else if ("singe_the_hem_out".equals(kind) && cue.from() > lastShedOutCueFrom) {
            lastShedOutCueFrom = cue.from();
            lastShedOutLocalStart = now;
         }
      }

      if (!player.isOnFire() && CloverMagnaStatus.of(player).burnStacks() == 0) {
         lastCutLocalStart = Long.MIN_VALUE;
         lastCutRemoved = 0;
      } else if (lastCutLocalStart != Long.MIN_VALUE && now - lastCutLocalStart > 120L) {
         lastCutLocalStart = Long.MIN_VALUE;
         lastCutRemoved = 0;
      }

      if (lastShedOutLocalStart != Long.MIN_VALUE && now - lastShedOutLocalStart > 20L) {
         lastShedOutLocalStart = Long.MIN_VALUE;
      }
   }

   private static void onBlockScreenEffect(RenderBlockScreenEffectEvent event) {
      if (event.getOverlayType() == OverlayType.FIRE) {
         Minecraft mc = Minecraft.getInstance();
         LocalPlayer player = mc.player;
         if (player != null && mc.level != null) {
            observeCues(player, mc.level.getGameTime());
            if (managesFireOverlay(player)) {
               event.setCanceled(true);
            }
         }
      }
   }

   private static void onGuiLayerPost(Post event) {
      if (VanillaGuiLayers.CAMERA_OVERLAYS.equals(event.getName())) {
         Minecraft mc = Minecraft.getInstance();
         LocalPlayer player = mc.player;
         if (player != null && mc.level != null && !player.isSpectator() && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == player) {
            if (ClientSkills.enabled()) {
               long gameTime = mc.level.getGameTime();
               observeCues(player, gameTime);
               if (managesFireOverlay(player)) {
                  double partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
                  double tick = gameTime + partial;
                  int burnStacks = CloverMagnaStatus.of(player).burnStacks();
                  boolean burning = player.isOnFire();
                  if (!burning && burnStacks <= 0) {
                     if (lastShedOutLocalStart != Long.MIN_VALUE) {
                        double age = tick - lastShedOutLocalStart;
                        if (age >= 0.0 && age < 6.0) {
                           double fade = MagnaSkillRules.eyeFireShedFade(age);
                           if (fade > 0.004) {
                              drawEyeFire(event.getGuiGraphics(), tick, 1, 0.0, fade);
                           }
                        }
                     }
                  } else {
                     double age = lastCutLocalStart == Long.MIN_VALUE ? -1.0 : tick - lastCutLocalStart;
                     int remaining = burning ? 1 : 0;
                     double pull = MagnaSkillRules.eyeFirePull(age, lastCutRemoved, remaining, burnStacks);
                     int rank = Math.max(1, burnStacks);
                     drawEyeFire(event.getGuiGraphics(), tick, rank, pull, 1.0);
                  }
               }
            }
         }
      }
   }

   static void drawEyeFire(GuiGraphicsExtractor g, double tick, int rank, double pull, double fade) {
      CloverTexelFrame f = CloverTexelFrame.of(Minecraft.getInstance().getWindow());
      int width = f.cols();
      int height = f.rows();
      if (width > 0 && height > 0) {
         int pixel = Math.max(1, Math.min(4, Math.min(width / 125, height / 90)));
         int columns = Math.max(1, (int)Math.round(24.0 * (1.0 - 0.4 * pull)));
         double strength = (1.0 + (rank - 1) * 0.14) * (1.0 - pull) * fade;
         int alpha = (int)Math.clamp(Math.round(fade * 255.0), 0L, 255L);
         if (alpha > 0 && !(strength <= 1.0E-4)) {
            int c1 = alpha << 24 | 11019290;
            int c2 = alpha << 24 | 15493662;
            int c3 = alpha << 24 | 16300074;
            f.push(g.pose(), 0, 0);

            for (int side = 0; side <= 1; side++) {
               double phase = tick * Math.PI / 7.0 + side * 2.3;

               for (int i = 0; i < columns; i++) {
                  double taper = StrictMath.pow(1.0 - (double)i / columns, 0.85);
                  double crest = (1.0 + StrictMath.cos(i * 0.77 + 0.8 * StrictMath.sin(phase - i * 0.14))) * 0.5;
                  double tongue = taper * strength * (3.0 + 17.0 * crest * crest + 2.0 * StrictMath.sin(phase + i * 0.3));
                  int x = side == 1 ? width - (i + 1) * pixel : i * pixel;
                  band(g, x, height, pixel, tongue, c1);
                  band(g, x, height, pixel, tongue * 0.79, c2);
                  band(g, x, height, pixel, tongue * (0.3 + 0.19 * StrictMath.sin(i * 0.55 - phase)), c3);
               }
            }

            g.pose().popMatrix();
         }
      }
   }

   private static void band(GuiGraphicsExtractor g, int x, int height, int pixel, double cells, int argb) {
      int h = (int)Math.round(cells) * pixel;
      if (h > 0) {
         g.fill(x, height - h, x + pixel, height, argb);
      }
   }
}
