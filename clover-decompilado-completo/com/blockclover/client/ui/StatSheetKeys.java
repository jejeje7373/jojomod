package com.blockclover.client.ui;

import com.blockclover.client.CloverPressGate;
import com.blockclover.client.stats.ClientStatReset;
import com.blockclover.client.stats.ClientStatusLabels;
import com.blockclover.network.RerollAnswerPayload;
import com.blockclover.network.TrainResultPayload;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class StatSheetKeys {
   @Nullable
   private static TrainResultPayload last;
   @Nullable
   private static LocalPlayer stageOwner;
   private static PlayerStats previousStats = PlayerStats.UNROLLED;
   private static boolean stageNoticePending;

   private StatSheetKeys() {
   }

   @Nullable
   public static TrainResultPayload lastResult() {
      return last;
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(StatSheetKeys::handlers);
      NeoForge.EVENT_BUS.addListener(StatSheetKeys::tick);
      ClientStatReset.register(modBus);
      ClientStatusLabels.register(modBus);
   }

   private static void handlers(RegisterClientPayloadHandlersEvent event) {
      event.register(TrainResultPayload.TYPE, (payload, context) -> {
         last = payload;
         CloverStatSheetScreen.receive(payload);
      });
      event.register(RerollAnswerPayload.TYPE, (payload, context) -> CloverStatSheetScreen.reroll(payload));
   }

   private static void tick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      PlayerStats stats = player == null ? PlayerStats.UNROLLED : CloverStats.stats(player);
      if (player != stageOwner || !stats.rolled() || !StageTabRules.unlocked(stats.level())) {
         stageNoticePending = false;
      } else if (stats != previousStats && StageTabRules.justUnlocked(previousStats, stats)) {
         stageNoticePending = true;
      }

      stageOwner = player;
      previousStats = stats;
      if (stageNoticePending && CloverStatSheetScreen.showStagesUnlock(mc)) {
         stageNoticePending = false;
      }

      if (player != null && mc.gameMode != null && mc.gui.screen() == null) {
         if (player.isAlive() && !player.isSpectator() && !mc.gameMode.isServerControlledInventory() && !mc.options.keyShift.isDown()) {
            if (CloverPressGate.fresh(mc.options.keyInventory)) {
               mc.gui.setScreen(new CloverStatSheetScreen());
            }
         }
      }
   }
}
