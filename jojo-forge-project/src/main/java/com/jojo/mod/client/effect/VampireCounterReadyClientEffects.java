package com.jojo.mod.client.effect;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireCounterReadyClientEffects {
   private static final Map<Integer, Integer> COUNTER_READY_TICKS = new HashMap<>();

   private VampireCounterReadyClientEffects() {
   }

   public static void setCounterReady(int entityId, int durationTicks) {
      if (entityId >= 0 && durationTicks > 0) {
         COUNTER_READY_TICKS.put(entityId, durationTicks);
      } else {
         COUNTER_READY_TICKS.remove(entityId);
      }
   }

   public static boolean isCounterReady(int entityId) {
      return getCounterReadyTicks(entityId) > 0;
   }

   public static int getCounterReadyTicks(int entityId) {
      return Math.max(0, COUNTER_READY_TICKS.getOrDefault(entityId, 0));
   }

   public static float pulse(int entityId, float partialTick) {
      int ticks = getCounterReadyTicks(entityId);
      if (ticks <= 0) {
         return 0.0F;
      } else {
         float time = (float)(Minecraft.getInstance().level == null ? (long)ticks : Minecraft.getInstance().level.getGameTime()) + partialTick;
         return 0.5F + 0.5F * (float)Math.sin((double)(time * 0.55F));
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         if (!COUNTER_READY_TICKS.isEmpty()) {
            if (Minecraft.getInstance().level == null) {
               COUNTER_READY_TICKS.clear();
            } else {
               Iterator<Entry<Integer, Integer>> iterator = COUNTER_READY_TICKS.entrySet().iterator();

               while (iterator.hasNext()) {
                  Entry<Integer, Integer> entry = iterator.next();
                  int remaining = entry.getValue() - 1;
                  if (remaining > 0 && Minecraft.getInstance().level.getEntity(entry.getKey()) != null) {
                     entry.setValue(remaining);
                  } else {
                     iterator.remove();
                  }
               }
            }
         }
      }
   }
}
