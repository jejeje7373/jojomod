package com.blockclover.client.quest;

import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.ui.raceroll.RaceRollScreen;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.client.ui.sound.StatSheetSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.Clone;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class ProgressCues {
   private static final ProgressCueRules RULES = new ProgressCueRules();
   private static final List<String> PLAYED = new ArrayList<>();
   private static long tick;

   private ProgressCues() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> onTick());
      NeoForge.EVENT_BUS.addListener(LoggingIn.class, e -> RULES.clear());
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> RULES.clear());
      NeoForge.EVENT_BUS.addListener(Clone.class, e -> RULES.clear());
   }

   static void noticed(String kind) {
      RULES.noticed(kind, tick);
   }

   static void toastShown(String kind) {
      String cue = ProgressCueRules.cueOf(kind);
      if (cue != null) {
         RULES.request(cue, tick);
      }
   }

   public static void request(String cue) {
      RULES.request(cue, tick);
   }

   public static List<String> played() {
      return List.copyOf(PLAYED);
   }

   public static long now() {
      return tick;
   }

   private static void onTick() {
      tick++;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         boolean blocked = UnlockMoment.active()
            || ClientCeremony.active()
            || ClientRevchiCutscene.active()
            || mc.gui.screen() instanceof GrimoireRevealScreen
            || mc.gui.screen() instanceof RaceRollScreen;
         String cue = RULES.poll(tick, blocked);
         if (cue != null) {
            StatSheetSounds.play(cue);
            if (PLAYED.size() >= 64) {
               PLAYED.remove(0);
            }

            PLAYED.add(cue + "@" + tick);
         }
      }
   }
}
