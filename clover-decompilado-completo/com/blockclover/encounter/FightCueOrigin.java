package com.blockclover.encounter;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.jspecify.annotations.Nullable;

public final class FightCueOrigin {
   private static final ScopedValue<Entity> SOURCE = ScopedValue.newInstance();
   @Nullable
   private static volatile Thread serverThread;
   @Nullable
   private static Entity serverSource;

   private FightCueOrigin() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class, e -> {
         serverSource = null;
         serverThread = e.getServer().getRunningThread();
      });
   }

   @Nullable
   public static Entity current() {
      if (Thread.currentThread() == serverThread) {
         return serverSource;
      } else {
         return SOURCE.isBound() ? SOURCE.get() : null;
      }
   }

   public static void run(@Nullable Entity actor, Runnable action) {
      if (Thread.currentThread() == serverThread) {
         Entity previous = serverSource;
         if (previous == actor) {
            action.run();
         } else {
            serverSource = actor;

            try {
               action.run();
            } finally {
               serverSource = previous;
            }
         }
      } else {
         if ((SOURCE.isBound() ? SOURCE.get() : null) == actor) {
            action.run();
         } else {
            ScopedValue.where(SOURCE, actor).run(action);
         }
      }
   }

   @Nullable
   public static Entity enter(Entity actor) {
      if (Thread.currentThread() != serverThread) {
         return null;
      } else {
         Entity previous = serverSource;
         serverSource = actor;
         return previous;
      }
   }

   public static void exit(@Nullable Entity previous) {
      if (Thread.currentThread() == serverThread) {
         serverSource = previous;
      }
   }

   public static void sound(ServerLevel level, Entity actor, Vec3 at, SoundEvent sound, SoundSource bus, float gain, float pitch) {
      run(actor, () -> level.playSound(null, at.x, at.y, at.z, sound, bus, gain, pitch));
   }
}
