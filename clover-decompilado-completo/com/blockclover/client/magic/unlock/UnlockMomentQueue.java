package com.blockclover.client.magic.unlock;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.PageLocks;
import com.blockclover.magic.PagePresentation;
import com.blockclover.network.UnlockDisplayPayload;
import com.blockclover.network.UnlockShownPayload;
import com.blockclover.registry.CloverAttachments;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class UnlockMomentQueue {
   private static int retryTicks;
   private static long displayed;

   private UnlockMomentQueue() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> tick(Minecraft.getInstance()));
      NeoForge.EVENT_BUS.addListener(e -> {
         retryTicks = 0;
         displayed = 0L;
      });
   }

   public static List<String> queue() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? List.of() : ClientUnlocks.locks(player).pending();
   }

   @Nullable
   public static String head() {
      List<String> queue = queue();
      return queue.isEmpty() ? null : queue.getFirst();
   }

   static void advance(String move) {
      ClientPacketDistributor.sendToServer(new UnlockShownPayload(move), new CustomPacketPayload[0]);
   }

   private static boolean available(Minecraft mc) {
      return mc.player != null
         && mc.player.isAlive()
         && !mc.player.isSpectator()
         && !mc.player.isSleeping()
         && !mc.player.isPassenger()
         && mc.gui.screen() == null
         && !GrimoireRevealScreen.due()
         && !QuestHud.talking()
         && !ClientCeremony.scheduled()
         && !ClientKikka.active();
   }

   public static boolean mayOpen() {
      return !queue().isEmpty() && available(Minecraft.getInstance());
   }

   private static void tick(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (retryTicks > 0) {
            retryTicks--;
         }

         PagePresentation.Clock clock = (PagePresentation.Clock)mc.player.getData(CloverAttachments.PAGE_CLOCK);
         boolean free = available(mc);
         if (displayed != 0L) {
            if (displayed == clock.token() && UnlockMoment.active()) {
               return;
            }

            displayed = 0L;
            UnlockMoment.reset();
         }

         if (UnlockMoment.hasRestore()
            && !CloverTaskCamera.inTask()
            && CloverTaskCamera.state()[0] <= 0.001
            && !ClientCeremony.active()
            && !ClientRevchiCutscene.active()
            && !ClientKikka.active()) {
            UnlockMoment.restoreView();
            if (free) {
               UnlockMoment.resumeBattle(mc.player);
            }
         }

         PageLocks locks = ClientUnlocks.locks(mc.player);
         if (free && !locks.pending().isEmpty() && !CloverTaskCamera.inTask()) {
            if (clock.token() != 0L && clock.matches(locks.book(), locks.pending())) {
               if (UnlockMoment.open(clock.book(), clock.moves(), clock.newBook())) {
                  displayed = clock.token();
                  ClientPacketDistributor.sendToServer(new UnlockDisplayPayload(displayed, true), new CustomPacketPayload[0]);
               }
            } else if (retryTicks == 0) {
               retryTicks = 10;
               ClientPacketDistributor.sendToServer(
                  new UnlockShownPayload("", mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT), new CustomPacketPayload[0]
               );
            }
         }
      }
   }
}
