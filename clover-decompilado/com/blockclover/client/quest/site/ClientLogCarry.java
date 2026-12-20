package com.blockclover.client.quest.site;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.paint.CloverTexelSurface.Text;
import com.blockclover.client.ui.paint.StatSheetPaint.Pal;
import com.blockclover.network.DropCarryLogPayload;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.Drills;
import java.util.Arrays;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class ClientLogCarry {
   private static final Identifier LAYER = BlockClover.id("log_carry_prompt");
   private static final int PROMPT_W = 240;
   private static final int PROMPT_H = 17;
   private static final CloverTexelSurface SURFACE = new CloverTexelSurface(240, 17);
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("log_carry_prompt");
   private static boolean dropWasDown;
   private static boolean promptShown;
   private static String paintedKey = "";
   private static String paintedLabel = "";

   private ClientLogCarry() {
   }

   public static boolean promptShown() {
      return promptShown;
   }

   public static String promptKey() {
      return paintedKey;
   }

   public static String promptLabel() {
      return paintedLabel;
   }

   private static boolean canDropNow(Minecraft mc) {
      LocalPlayer player = mc.player;
      return player != null
         && mc.level != null
         && Drills.carrying(player)
         && mc.gui.screen() == null
         && !QuestHud.talking()
         && !CloverTaskCamera.blocksCombat()
         && player.isAlive()
         && !player.isSpectator();
   }

   private static void paintPrompt(String key, String label) {
      Pal P = StatSheetLayout.pal();
      Arrays.fill(SURFACE.data, 0);
      int kw = Math.max(9, CloverTexelSurface.measure(key, "micro", null, 1) + 6);
      int w = kw + CloverTexelSurface.measure(label, "text", null, 1) + 18;
      int x = (240 - w) / 2;
      StatSheetPaint.panel(SURFACE, x, 0, w, 15, P, "parchment", null, false, 83, 2, true);
      StatSheetPaint.keycap(SURFACE, x + 5, 3, key, P);
      SURFACE.type(label, x + kw + 11, 4, Text.of("text").colour(P.ink));
      TEXTURE.upload(SURFACE);
   }

   private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      if (!CloverHudLayers.hidden() && canDropNow(mc)) {
         String key = BattleMode.keyName(mc.options.keyDrop);
         String label = Component.translatable("blockclover.hud.log_carry.drop").getString();
         if (!key.equals(paintedKey) || !label.equals(paintedLabel) || TEXTURE.id() == null) {
            paintPrompt(key, label);
            paintedKey = key;
            paintedLabel = label;
         }

         CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
         int row = DrillRules.logCarryPromptRow(f.rows(), 55, 17);
         f.push(g.pose(), f.centreX(240), row * f.t());
         TEXTURE.draw(g, 0, 0);
         g.pose().popMatrix();
         promptShown = true;
      } else {
         promptShown = false;
      }
   }

   @EventBusSubscriber(
      modid = "blockclover",
      value = {Dist.CLIENT}
   )
   static final class Registration {
      private Registration() {
      }

      @SubscribeEvent
      static void layers(RegisterGuiLayersEvent event) {
         event.registerAbove(VanillaGuiLayers.HOTBAR, ClientLogCarry.LAYER, ClientLogCarry::render);
      }

      @SubscribeEvent(
         priority = EventPriority.HIGH
      )
      static void onTick(Pre event) {
         Minecraft mc = Minecraft.getInstance();
         if (!ClientLogCarry.canDropNow(mc)) {
            ClientLogCarry.dropWasDown = mc.options != null && mc.options.keyDrop.isDown();
            if (mc.player == null || !Drills.carrying(mc.player)) {
               ClientLogCarry.promptShown = false;
            }
         } else {
            boolean clicked = false;

            while (mc.options.keyDrop.consumeClick()) {
               clicked = true;
            }

            boolean edge = clicked && !ClientLogCarry.dropWasDown;
            ClientLogCarry.dropWasDown = mc.options.keyDrop.isDown();
            if (edge) {
               ClientPacketDistributor.sendToServer(DropCarryLogPayload.INSTANCE, new CustomPacketPayload[0]);
            }
         }
      }

      @SubscribeEvent
      static void onLogout(LoggingOut event) {
         ClientLogCarry.dropWasDown = false;
         ClientLogCarry.promptShown = false;
         ClientLogCarry.paintedKey = "";
         ClientLogCarry.paintedLabel = "";
      }
   }
}
