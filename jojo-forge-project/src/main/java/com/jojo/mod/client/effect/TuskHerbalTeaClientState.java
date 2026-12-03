package com.jojo.mod.client.effect;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public final class TuskHerbalTeaClientState {
   private static final Map<Integer, TuskHerbalTeaClientState.State> STATES = new HashMap<>();

   private TuskHerbalTeaClientState() {
   }

   public static void update(int playerId, boolean active, int durationTicks) {
      Minecraft minecraft = Minecraft.getInstance();
      if (active && minecraft.level != null) {
         STATES.put(playerId, new TuskHerbalTeaClientState.State(minecraft.level.getGameTime(), Math.max(1, durationTicks)));
      } else {
         STATES.remove(playerId);
      }
   }

   public static void clientTick() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         STATES.clear();
      } else {
         long gameTime = minecraft.level.getGameTime();
         Iterator<Entry<Integer, TuskHerbalTeaClientState.State>> iterator = STATES.entrySet().iterator();

         while (iterator.hasNext()) {
            TuskHerbalTeaClientState.State state = iterator.next().getValue();
            if (gameTime - state.startGameTime > (long)state.durationTicks + 4L) {
               iterator.remove();
            }
         }
      }
   }

   public static boolean isActive(LivingEntity entity) {
      return entity != null && STATES.containsKey(entity.getId());
   }

   public static boolean isLocalActive() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player != null && isActive(minecraft.player);
   }

   public static float getAgeTicks(LivingEntity entity, float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (entity != null && minecraft.level != null) {
         TuskHerbalTeaClientState.State state = STATES.get(entity.getId());
         return state == null
            ? -1.0F
            : Mth.clamp((float)(minecraft.level.getGameTime() - state.startGameTime) + partialTick, 0.0F, (float)state.durationTicks);
      } else {
         return -1.0F;
      }
   }

   public static int getDurationTicks(LivingEntity entity) {
      TuskHerbalTeaClientState.State state = entity == null ? null : STATES.get(entity.getId());
      return state == null ? 0 : state.durationTicks;
   }

   public static void reset() {
      STATES.clear();
   }

   private static record State(long startGameTime, int durationTicks) {
   }
}
