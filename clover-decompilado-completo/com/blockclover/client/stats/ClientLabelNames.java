package com.blockclover.client.stats;

import com.blockclover.stats.StatusLabelText;
import com.google.common.collect.MapMaker;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.ChatType.Bound;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent.Player;

public final class ClientLabelNames {
   private static final Map<Component, ClientLabelNames.Sender> SENDERS = new MapMaker().weakKeys().makeMap();
   private static final Map<PlayerInfo, ClientLabelNames.TabName> TAB = new WeakHashMap<>();

   private ClientLabelNames() {
   }

   public static void rememberSender(Player event) {
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      Bound bound = event.getBoundChatType();
      if (connection != null && bound != null) {
         PlayerInfo info = connection.getPlayerInfo(event.getSender());
         String id = info == null ? null : StatusLabelText.leadingId(info.getTabListDisplayName());
         if (id != null) {
            SENDERS.put(event.getMessage(), new ClientLabelNames.Sender(new WeakReference<>(bound.name()), id));
         }
      }
   }

   public static Component chat(Component message) {
      ClientLabelNames.Sender sender = ClientStatusLabels.enabled() ? SENDERS.get(message) : null;
      return StatusLabelText.render(message, sender == null ? null : sender.name().get(), sender == null ? "" : sender.id());
   }

   public static MutableComponent tab(PlayerInfo player, MutableComponent formattedName) {
      Component source = player.getTabListDisplayName();
      if (source == null) {
         Component clean = StatusLabelText.render(formattedName, null, "");
         return clean == formattedName ? formattedName : clean.copy();
      } else {
         boolean enabled = ClientStatusLabels.enabled();
         ClientLabelNames.TabName cached = TAB.get(player);
         if (cached == null || cached.source() != source || cached.enabled() != enabled) {
            String id = enabled ? StatusLabelText.leadingId(source) : null;
            Component display = StatusLabelText.render(source, source, id == null ? "" : id);
            cached = new ClientLabelNames.TabName(source, enabled, display);
            TAB.put(player, cached);
         }

         return cached.display().copy();
      }
   }

   private record Sender(WeakReference<Component> name, String id) {
   }

   private record TabName(Component source, boolean enabled, Component display) {
   }
}
