package net.arna.jcraft.common.marker;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.Multimaps;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.arna.jcraft.api.attack.moves.BlockMarkerMove;
import net.arna.jcraft.api.stand.StandEntity;

public final class BlockMarkerMoves {
   private static boolean iterating = false;
   private static final Multimap<StandEntity<?, ?>, BlockMarkerMove> ADD_QUEUE = Multimaps.synchronizedMultimap(HashMultimap.create());
   private static final Queue<StandEntity<?, ?>> REMOVE_QUEUE = new LinkedBlockingQueue<>();
   private static final Multimap<StandEntity<?, ?>, BlockMarkerMove> MOVES = HashMultimap.create();

   public static void mergeQueues() {
      MOVES.putAll(ADD_QUEUE);
      ADD_QUEUE.clear();

      for (StandEntity<?, ?> stand : REMOVE_QUEUE) {
         MOVES.removeAll(stand);
      }

      REMOVE_QUEUE.clear();
   }

   public static void forEach(Consumer<BlockMarkerMove> consumer) {
      iterating = true;
      MOVES.forEach((stand, move) -> consumer.accept(move));
      iterating = false;
   }

   public static Optional<BlockMarkerMove> findFirst(Predicate<BlockMarkerMove> predicate) {
      iterating = true;
      Optional<BlockMarkerMove> result = MOVES.values().stream().filter(predicate).findFirst();
      iterating = false;
      return result;
   }

   public static void add(StandEntity<?, ?> stand, BlockMarkerMove move) {
      if (!MOVES.containsEntry(stand, move) && !ADD_QUEUE.containsEntry(stand, move)) {
         if (iterating) {
            ADD_QUEUE.put(stand, move);
         } else {
            MOVES.put(stand, move);
         }
      }
   }

   public static void remove(StandEntity<?, ?> stand) {
      if (iterating) {
         REMOVE_QUEUE.add(stand);
      } else {
         MOVES.removeAll(stand);
      }
   }

   private BlockMarkerMoves() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
