package com.jojo.mod.client.network;

import com.jojo.mod.client.effect.SpinCorpseBindingClientEffect;
import com.jojo.mod.client.screen.SpinLessonBookScreen;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.spin.SpinPlayerPresentationData;
import com.jojo.mod.network.S2COpenSpinLessonBookPacket;
import com.jojo.mod.network.S2CSpinPlayerPresentationPacket;
import com.jojo.mod.network.S2CSyncSpinDataPacket;
import net.minecraft.client.Minecraft;

public final class SpinClientPacketHandlers {
   private SpinClientPacketHandlers() {
   }

   public static void handleSync(S2CSyncSpinDataPacket packet) {
      SpinClientData.set(packet);
   }

   public static void handlePlayerPresentation(S2CSpinPlayerPresentationPacket packet) {
      SpinPlayerPresentationData.update(packet);
   }

   public static void handleOpenLessonBook(S2COpenSpinLessonBookPacket packet) {
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.setScreen(
         new SpinLessonBookScreen(
            packet.completedLessons(),
            packet.corpseLeftArmBound(),
            packet.sunflowerObserved(),
            packet.nautilusObserved(),
            packet.unlockedTuskAct()
         )
      );
   }

   public static void handleCorpseBinding() {
      SpinCorpseBindingClientEffect.start();
   }
}
