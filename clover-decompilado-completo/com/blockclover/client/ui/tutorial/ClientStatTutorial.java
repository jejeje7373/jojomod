package com.blockclover.client.ui.tutorial;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.network.SkipStatTutorialPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StatTutorialRules;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientStatTutorial {
   public static final String QA_SCENARIO = "stat_tutorial";
   private static final String K = "blockclover.tutorial.stats.";
   private static final double REMINDER_SECONDS = 6.0;
   private static final int REMINDER_H = 34;
   private static final int REMINDER_TOP = 14;
   private static final CloverUiTexture REMINDER = new CloverUiTexture("stat_tutorial_reminder");
   private static final CloverTexelSurface.Text MICRO = CloverTexelSurface.Text.of("micro").tracking(1);
   private static boolean dismissed;
   private static boolean skipped;
   private static int calm;
   private static long clientTicks;
   private static long lastFightTick = -1073741824L;
   private static int lastHurtMob;
   private static double reminderAt = Double.NEGATIVE_INFINITY;
   private static int opens;
   private static int reminderWidth;
   private static int reminderLeftGui;
   private static int reminderBottomGui;
   private static String reminderKey = "";

   private ClientStatTutorial() {
   }

   public static void register(IEventBus modBus) {
      NeoForge.EVENT_BUS.addListener(ClientStatTutorial::tick);
      NeoForge.EVENT_BUS.addListener(e -> reset());
      modBus.addListener(e -> e.registerAbove(VanillaGuiLayers.HOTBAR, BlockClover.id("stat_tutorial_reminder"), ClientStatTutorial::renderReminder));
   }

   private static void reset() {
      dismissed = false;
      skipped = false;
      calm = 0;
      lastFightTick = -1073741824L;
      reminderAt = Double.NEGATIVE_INFINITY;
   }

   public static boolean active() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player != null
         && !skipped
         && StatTutorialRules.active((Integer)player.getData(CloverAttachments.STAT_TUTORIAL), CloverStats.stats(player).unspent(CloverStats.table()));
   }

   public static int state() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? 0 : (Integer)player.getData(CloverAttachments.STAT_TUTORIAL);
   }

   public static int opens() {
      return opens;
   }

   public static boolean reminding() {
      return seconds() - reminderAt < 6.0;
   }

   static boolean skipped() {
      return skipped;
   }

   static void skip() {
      skipped = true;
      ClientPacketDistributor.sendToServer(SkipStatTutorialPayload.INSTANCE, new CustomPacketPayload[0]);
   }

   static void dismissed() {
      dismissed = true;
      reminderAt = seconds();
   }

   private static double seconds() {
      return Util.getMillis() / 1000.0;
   }

   private static boolean autoOpenAllowed() {
      return !Boolean.getBoolean("blockclover.clientAudit") || "stat_tutorial".equals(System.getProperty("blockclover.clientAuditScenario"));
   }

   private static void tick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && mc.level != null) {
         clientTicks++;
         if (player.hurtTime > 0 || player.getLastHurtMobTimestamp() != lastHurtMob) {
            lastFightTick = clientTicks;
            lastHurtMob = player.getLastHurtMobTimestamp();
         }

         boolean active = active();
         if (active && !dismissed && autoOpenAllowed()) {
            boolean scene = ClientControlLock.locked()
               || ClientControlLock.bound()
               || ClientCeremony.active()
               || ClientRevchiCutscene.active()
               || ClientKikka.active()
               || UnlockMoment.active()
               || CloverTaskCamera.inTask()
               || QuestHud.talking()
               || GrimoireRevealScreen.due();
            StatTutorialRules.Moment moment = new StatTutorialRules.Moment(
               mc.gui.screen() != null,
               player.isAlive() && !player.isSpectator(),
               player.onGround(),
               player.isInWater() || player.isInLava(),
               player.isSleeping(),
               player.isPassenger(),
               BattleMode.on(),
               scene,
               (int)(clientTicks - lastFightTick)
            );
            calm = StatTutorialRules.calm(calm, StatTutorialRules.safe(moment));
            if (StatTutorialRules.shouldOpen(true, false, calm)) {
               calm = 0;
               opens++;
               BlockClover.LOGGER.info("Stat tutorial: opening the stat sheet for the first level-up");
               mc.gui.setScreen(new CloverStatSheetScreen());
            }
         } else {
            calm = 0;
         }
      }
   }

   private static void renderReminder(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      reminderBottomGui = 0;
      if (mc.player != null && !mc.gui.hud.isHidden() && (mc.gui.screen() == null || mc.gui.screen() instanceof ChatScreen) && reminding() && active()) {
         String key = mc.options.keyInventory.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
         if (!key.equals(reminderKey) || REMINDER.id() == null) {
            paintReminder(key);
            reminderKey = key;
         }

         CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
         int left = (f.cols() - reminderWidth >> 1) * f.t();
         if (mc.gui.screen() instanceof ChatScreen) {
            reminderLeftGui = left / f.guiScale();
            reminderBottomGui = Math.ceilDiv(48 * f.t(), f.guiScale());
         }

         f.push(g.pose(), left, 14 * f.t());
         REMINDER.draw(g, 0, 0);
         g.pose().popMatrix();
      }
   }

   public static int chatReminderBottom(int chatRight) {
      return chatRight > reminderLeftGui ? reminderBottomGui : 0;
   }

   private static void paintReminder(String key) {
      StatSheetPaint.Pal pal = StatSheetLayout.pal();
      String title = Component.translatable("blockclover.tutorial.stats.reminder.title").getString().toUpperCase(Locale.ROOT);
      String hint = Component.translatable("blockclover.tutorial.stats.reminder.hint").getString().toUpperCase(Locale.ROOT);
      int keyW = Math.max(9, CloverTexelSurface.measure(key, "micro", null, 1) + 6);
      int row = keyW + 4 + CloverTexelSurface.measure(hint, MICRO);
      int width = Math.max(row, CloverTexelSurface.measure(title, MICRO)) + 14 + 4;
      CloverTexelSurface s = new CloverTexelSurface(width, 34);
      int pw = width - 4;
      int ph = 30;
      StatSheetPaint.dropShadow(s, 0, 0, pw, ph, pal, 2);
      StatSheetPaint.panel(s, 0, 0, pw, ph, pal, "page", null, false, 61, 2, true);
      s.type(title, pw >> 1, 6, MICRO.colour(pal.gold.hOrL()).shadow(pal.ink).align(CloverTexelSurface.Align.CENTRE));
      int x = pw - row >> 1;
      StatSheetPaint.keycap(s, x, 15, key, pal);
      s.type(hint, x + keyW + 4, 17, MICRO.colour(pal.hi).shadow(pal.ink));
      reminderWidth = width;
      REMINDER.upload(s);
   }
}
