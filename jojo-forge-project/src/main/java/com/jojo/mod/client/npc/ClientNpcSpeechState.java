package com.jojo.mod.client.npc;

import com.jojo.mod.network.S2CNpcSpeechPacket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE, value = Dist.CLIENT)
public final class ClientNpcSpeechState {
   public record SpeechBubble(String speakerLabel, String text, long expireTick) {
   }

   private static final Map<Integer, SpeechBubble> BUBBLES = new ConcurrentHashMap<>();

   private ClientNpcSpeechState() {
   }

   public static void handlePacket(S2CNpcSpeechPacket packet) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null || packet == null || packet.text().isEmpty()) {
         return;
      }
      long expire = mc.level.getGameTime() + Math.max(20, packet.durationTicks());
      BUBBLES.put(packet.entityId(), new SpeechBubble(packet.speakerLabel(), packet.text(), expire));
   }

   @Nullable
   public static SpeechBubble getActiveBubble(int entityId, long gameTime) {
      SpeechBubble bubble = BUBBLES.get(entityId);
      if (bubble == null) {
         return null;
      }
      if (gameTime >= bubble.expireTick()) {
         BUBBLES.remove(entityId);
         return null;
      }
      return bubble;
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase != Phase.END || BUBBLES.isEmpty()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         BUBBLES.clear();
         return;
      }
      long now = mc.level.getGameTime();
      BUBBLES.entrySet().removeIf(entry -> now >= entry.getValue().expireTick());
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      BUBBLES.clear();
   }
}
