package net.samuel.softandwet.fabric.client;

import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.NetworkManager.Side;
import io.netty.buffer.Unpooled;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;
import net.samuel.softandwet.util.PlunderPlayerData;
import net.samuel.softandwet.util.SoftAndWetNetworking;

public final class SoftAndWetClientNetworking {
   private static Object connection;
   private static Integer pendingSelection;

   private SoftAndWetClientNetworking() {
   }

   public static void register() {
      NetworkManager.registerReceiver(Side.S2C, SoftAndWetNetworking.S2C_PLUNDER_SELECTION, (buffer, context) -> {
         int kind = buffer.readVarInt();
         context.queue(() -> pendingSelection = kind);
      });
   }

   public static void tick(Minecraft client) {
      if (client.getConnection() == null) {
         pendingSelection = null;
      } else if (client.player instanceof PlunderPlayerData data && pendingSelection != null) {
         data.saw$setBubbleKind(pendingSelection);
         if (JUtils.getStand(client.player) instanceof SoftAndWetStandEntity stand) {
            stand.setSelectedBubbleKind(BubbleKind.byId(pendingSelection));
         }

         pendingSelection = null;
      }

      Object current = client.player == null ? null : client.getConnection();
      if (connection != current) {
         connection = current;
         if (current != null) {
            syncOptions();
         }
      }
   }

   public static void syncOptions() {
      if (Minecraft.getInstance().getConnection() != null) {
         FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
         buffer.writeBoolean(SoftAndWetClientConfig.get().plunderWithoutStand);
         NetworkManager.sendToServer(SoftAndWetNetworking.C2S_CLIENT_OPTIONS, buffer);
      }
   }
}
