package com.blockclover.cutscene;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

final class ScenePreload {
   static final long BUDGET_NS = Long.getLong("blockclover.scenePreloadBudgetUs", 2000L) * 1000L;
   static final int IN_FLIGHT = Integer.getInteger("blockclover.scenePreloadInFlight", 24);
   private static final long SLOW_TICK_NS = 30000000L;
   static final int TICKET_RADIUS = 1;
   static final int RELEASE_DELAY_TICKS = Integer.getInteger("blockclover.sceneReleaseDelayTicks", 60);
   static final int RELEASE_PER_TICK = Integer.getInteger("blockclover.sceneReleasePerTick", 8);
   final ServerLevel level;
   final ChunkPos centre;
   private final List<SceneFootprint.Offset> order;
   private final List<CompletableFuture<?>> loading = new ArrayList<>();
   private int added;
   private long startNs = -1L;
   private int lastTick = -1;
   private int releaseAt = -1;
   int users;
   double ms = -1.0;

   ScenePreload(ServerLevel level, ChunkPos centre, int radius) {
      this.level = level;
      this.centre = centre;
      this.order = SceneFootprint.order(radius);
   }

   boolean done() {
      return this.ms >= 0.0;
   }

   void advance(MinecraftServer server, boolean paused) {
      if (!this.done() && this.lastTick != server.getTickCount()) {
         this.lastTick = server.getTickCount();
         if (this.startNs < 0L) {
            this.startNs = System.nanoTime();
         }

         this.loading.removeIf(CompletableFuture::isDone);
         long lastTickNs = server.getTickTimesNanos()[(server.getTickCount() + 99) % 100];
         if (!paused && lastTickNs < 30000000L) {
            long t0 = System.nanoTime();

            while (this.added < this.order.size() && this.loading.size() < IN_FLIGHT && System.nanoTime() - t0 < BUDGET_NS) {
               int i = this.added++;
               ChunkPos pos = this.position(i);
               CompletableFuture<?> f = this.level.getChunkSource().addTicketAndLoadWithRadius((TicketType)SceneCamera.SCENE_TICKET.get(), pos, 1);
               if (!f.isDone()) {
                  this.loading.add(f);
               }
            }
         }

         if (this.added == this.order.size() && this.loading.isEmpty()) {
            this.ms = (System.nanoTime() - this.startNs) / 1000000.0;
         }
      }
   }

   void beginRelease(MinecraftServer server) {
      this.releaseAt = server.getTickCount() + RELEASE_DELAY_TICKS;
   }

   boolean releasing() {
      return this.releaseAt >= 0;
   }

   void revive() {
      this.releaseAt = -1;
      this.ms = -1.0;
      this.startNs = -1L;
   }

   boolean releaseStep(MinecraftServer server) {
      if (server.getTickCount() < this.releaseAt) {
         return false;
      } else {
         if (server.getTickTimesNanos()[(server.getTickCount() + 99) % 100] < 30000000L) {
            long t0 = System.nanoTime();

            for (int n = 0; this.added > 0 && n < RELEASE_PER_TICK && System.nanoTime() - t0 < BUDGET_NS; n++) {
               int i = --this.added;
               this.level.getChunkSource().removeTicketWithRadius((TicketType)SceneCamera.SCENE_TICKET.get(), this.position(i), 1);
            }
         }

         if (this.added > 0) {
            return false;
         } else {
            this.loading.clear();
            return true;
         }
      }
   }

   void release() {
      for (int i = 0; i < this.added; i++) {
         this.level.getChunkSource().removeTicketWithRadius((TicketType)SceneCamera.SCENE_TICKET.get(), this.position(i), 1);
      }

      this.added = 0;
      this.loading.clear();
   }

   private ChunkPos position(int index) {
      SceneFootprint.Offset offset = this.order.get(index);
      return new ChunkPos(this.centre.x() + offset.x(), this.centre.z() + offset.z());
   }

   int size() {
      return this.order.size();
   }
}
