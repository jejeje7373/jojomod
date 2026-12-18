package com.blockclover.client.loot;

import com.blockclover.loot.LootPopupRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.network.LootRevealPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientLoot {
   public static final Deque<ClientLoot.Reveal> PENDING = new ArrayDeque<>();
   private static boolean unseenGear;

   public static boolean unseenGear() {
      return unseenGear;
   }

   public static void equipmentViewed() {
      unseenGear = false;
   }

   private ClientLoot() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(ClientLoot::handlers);
      NeoForge.EVENT_BUS.addListener(Post.class, e -> LootRevealScreen.showPending(Minecraft.getInstance()));
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> {
         PENDING.clear();
         unseenGear = false;
      });
   }

   private static void handlers(RegisterClientPayloadHandlersEvent event) {
      event.register(LootRevealPayload.TYPE, (payload, context) -> receive(payload));
   }

   public static void receive(LootRevealPayload payload) {
      if (!payload.pieces().isEmpty()) {
         unseenGear = true;
      }

      if (PENDING.size() < 16) {
         LocalPlayer player = Minecraft.getInstance().player;
         List<String> added = payload.pieces().stream().map(LootRevealPayload.Piece::id).toList();
         List<LootPopupRules.Item> before = new ArrayList<>();
         if (player != null) {
            for (RoadTrinkets.Owned o : RoadTrinkets.of(player).pieces()) {
               if (!added.contains(o.id())) {
                  before.add(new LootPopupRules.Item(o.id(), o.base(), o.rarity()));
               }
            }
         }

         PENDING.addLast(new ClientLoot.Reveal(payload, List.copyOf(before), Util.getMillis()));
      }
   }

   public record Reveal(LootRevealPayload payload, List<LootPopupRules.Item> ownedBefore, long received) {
   }
}
