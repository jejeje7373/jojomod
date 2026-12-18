package com.blockclover.combat;

import com.blockclover.encounter.FightGroups;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.jspecify.annotations.Nullable;

public final class FighterEvents {
   private static final ScopedValue<FighterEvents.DefeatAudience> DEFEAT = ScopedValue.newInstance();
   private static final List<FighterEvents.Defeated> LISTENERS = new CopyOnWriteArrayList<>();
   private static final List<FighterEvents.SparLost> LOST = new CopyOnWriteArrayList<>();
   private static final List<FighterEvents.SparSettled> SPAR_SETTLED = new CopyOnWriteArrayList<>();
   private static final List<FighterEvents.Spawned> SPAWNED = new CopyOnWriteArrayList<>();
   private static final List<FighterEvents.Engaged> ENGAGED = new CopyOnWriteArrayList<>();
   private static final List<FighterEvents.Disengaged> DISENGAGED = new CopyOnWriteArrayList<>();

   private FighterEvents() {
   }

   public static void onDefeated(FighterEvents.Defeated listener) {
      LISTENERS.add(listener);
   }

   public static void onSparLost(FighterEvents.SparLost listener) {
      LOST.add(listener);
   }

   public static void onSparSettled(FighterEvents.SparSettled listener) {
      SPAR_SETTLED.add(listener);
   }

   public static void onSpawned(FighterEvents.Spawned listener) {
      SPAWNED.add(listener);
   }

   public static void onEngaged(FighterEvents.Engaged listener) {
      ENGAGED.add(listener);
   }

   public static void onDisengaged(FighterEvents.Disengaged listener) {
      DISENGAGED.add(listener);
   }

   public static void fire(ServerLevel level, Mob fighter, @Nullable UUID owner, @Nullable UUID killer, String kit) {
      LISTENERS.forEach(listener -> listener.onDefeated(level, fighter, owner, killer, kit));
   }

   static Runnable sparVictory(ServerLevel level, Mob fighter, @Nullable UUID owner, @Nullable UUID killer, String kit, List<ServerPlayer> atBlow) {
      FighterEvents.DefeatAudience audience = new FighterEvents.DefeatAudience(fighter, List.copyOf(atBlow));
      return () -> ScopedValue.where(DEFEAT, audience).run(() -> fire(level, fighter, owner, killer, kit));
   }

   public static List<ServerPlayer> defeatParticipants(Mob fighter) {
      return DEFEAT.isBound() && DEFEAT.get().fighter() == fighter ? DEFEAT.get().members() : FightGroups.participants(fighter);
   }

   public static Runnable sparLoss(ServerPlayer host, Mob fighter, String kit, List<ServerPlayer> atBlow) {
      FighterEvents.DefeatAudience audience = new FighterEvents.DefeatAudience(fighter, List.copyOf(atBlow));
      return () -> ScopedValue.where(DEFEAT, audience).run(() -> LOST.forEach(listener -> listener.onSparLost(host, fighter, kit)));
   }

   public static boolean sparSettled(ServerPlayer player, Mob rival, String npc, String questId, String stepId, boolean playerWon) {
      boolean handled = false;

      for (FighterEvents.SparSettled listener : SPAR_SETTLED) {
         if (listener.onSparSettled(player, rival, npc, questId, stepId, playerWon)) {
            handled = true;
         }
      }

      return handled;
   }

   public static void spawned(ServerLevel level, Mob fighter, @Nullable UUID owner, String kit, int levelNum) {
      SPAWNED.forEach(listener -> listener.onSpawned(level, fighter, owner, kit, levelNum));
   }

   public static void engaged(ServerLevel level, Mob fighter, LivingEntity target, String kit) {
      ENGAGED.forEach(listener -> listener.onEngaged(level, fighter, target, kit));
   }

   public static void disengaged(ServerLevel level, Mob fighter, String kit) {
      DISENGAGED.forEach(listener -> listener.onDisengaged(level, fighter, kit));
   }

   private record DefeatAudience(Mob fighter, List<ServerPlayer> members) {
   }

   @FunctionalInterface
   public interface Defeated {
      void onDefeated(ServerLevel var1, Mob var2, @Nullable UUID var3, @Nullable UUID var4, String var5);
   }

   @FunctionalInterface
   public interface Disengaged {
      void onDisengaged(ServerLevel var1, Mob var2, String var3);
   }

   @FunctionalInterface
   public interface Engaged {
      void onEngaged(ServerLevel var1, Mob var2, LivingEntity var3, String var4);
   }

   @FunctionalInterface
   public interface SparLost {
      void onSparLost(ServerPlayer var1, Mob var2, String var3);
   }

   @FunctionalInterface
   public interface SparSettled {
      boolean onSparSettled(ServerPlayer var1, Mob var2, String var3, String var4, String var5, boolean var6);
   }

   @FunctionalInterface
   public interface Spawned {
      void onSpawned(ServerLevel var1, Mob var2, @Nullable UUID var3, String var4, int var5);
   }
}
