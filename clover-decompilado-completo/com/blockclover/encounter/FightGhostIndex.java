package com.blockclover.encounter;

import java.util.BitSet;
import org.jspecify.annotations.Nullable;

public final class FightGhostIndex {
   private static final BitSet occupied = new BitSet();
   @Nullable
   private BitSet viewers;
   private int slot = -1;

   public static boolean watching(FightGhostIndex.Holder subject, FightGhostIndex.Holder viewer) {
      FightGhostIndex source = subject.blockclover$ghostIndex();
      if (source != null && source.viewers != null) {
         FightGhostIndex receiver = viewer.blockclover$ghostIndex();
         return receiver != null && receiver.slot >= 0 && source.viewers.get(receiver.slot);
      } else {
         return false;
      }
   }

   static void open(FightGhostIndex.Holder subject, FightGhostIndex.Holder viewer) {
      FightGhostIndex receiver = viewer.blockclover$ensureGhostIndex();
      if (receiver.slot < 0) {
         receiver.slot = occupied.nextClearBit(0);
         occupied.set(receiver.slot);
      }

      FightGhostIndex source = subject.blockclover$ensureGhostIndex();
      if (source.viewers == null) {
         source.viewers = new BitSet();
      }

      source.viewers.set(receiver.slot);
   }

   static void close(FightGhostIndex.Holder subject, FightGhostIndex.Holder viewer, boolean lastForSubject) {
      FightGhostIndex source = subject.blockclover$ensureGhostIndex();
      if (lastForSubject) {
         source.viewers = null;
      } else {
         source.viewers.clear(viewer.blockclover$ensureGhostIndex().slot);
      }
   }

   static void forgetSubject(FightGhostIndex.Holder subject) {
      FightGhostIndex state = subject.blockclover$ghostIndex();
      if (state != null) {
         state.viewers = null;
      }
   }

   static void release(FightGhostIndex.Holder viewer) {
      FightGhostIndex state = viewer.blockclover$ghostIndex();
      if (state != null && state.slot >= 0) {
         occupied.clear(state.slot);
         state.slot = -1;
      }
   }

   public interface Holder {
      @Nullable
      FightGhostIndex blockclover$ghostIndex();

      FightGhostIndex blockclover$ensureGhostIndex();
   }
}
