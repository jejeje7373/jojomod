package net.arna.jcraft.common.tickable;

import dev.architectury.event.events.common.TickEvent;
import java.util.LinkedList;
import java.util.Queue;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.server.MinecraftServer;

public class MoveTickQueue {
   private static final Queue<MoveTickQueue.MoveTick<?>> queue = new LinkedList<>();

   public static void registerMoveTickQueue() {
      TickEvent.SERVER_POST.register(MoveTickQueue::tick);
   }

   private static void tick(MinecraftServer server) {
      synchronized (queue) {
         while (!queue.isEmpty()) {
            queue.poll().tick();
         }
      }
   }

   public static <A extends IAttacker<? extends A, ?>> void queueTick(A attacker, AbstractMove<?, ? super A> move, int moveStun) {
      attacker.setPerformedThisTick(false);
      move.activeTick(attacker, moveStun);
   }

   private static record MoveTick<A extends IAttacker<? extends A, ?>>(A attacker, AbstractMove<?, ? super A> move, int moveStun) {
      public void tick() {
         this.move.activeTick(this.attacker, this.moveStun);
      }
   }
}
