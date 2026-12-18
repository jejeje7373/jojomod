package com.blockclover.client.stats;

import com.blockclover.network.ResetResultPayload;
import com.blockclover.network.ResetStatsPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.StatResetRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

public final class ClientStatReset {
   private static int nextRequest = 1;
   @Nullable
   private static ResetResultPayload last;

   private ClientStatReset() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(event -> event.register(ResetResultPayload.TYPE, (payload, context) -> last = payload));
   }

   public static int request() {
      int id = nextRequest;
      nextRequest = id == Integer.MAX_VALUE ? 1 : id + 1;
      ClientPacketDistributor.sendToServer(new ResetStatsPayload(id), new CustomPacketPayload[0]);
      return id;
   }

   public static StatResetRules.Window window() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? StatResetRules.Window.NONE : (StatResetRules.Window)player.getData(CloverAttachments.STAT_RESET_WINDOW);
   }

   public static boolean blocked() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null && window().blocked(mc.level.getGameTime());
   }

   @Nullable
   public static ResetResultPayload last() {
      return last;
   }
}
