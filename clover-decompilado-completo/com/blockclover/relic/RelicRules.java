package com.blockclover.relic;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class RelicRules {
   private RelicRules() {
   }

   public static Optional<RelicRules.Refusal> canStart(Slot slot, RelicRules.Facts f) {
      RelicRules.Refusal r = !slot.relic()
         ? RelicRules.Refusal.BAD_SLOT
         : (
            !f.alive()
               ? RelicRules.Refusal.DEAD
               : (
                  f.spectator()
                     ? RelicRules.Refusal.SPECTATOR
                     : (
                        f.cutscene()
                           ? RelicRules.Refusal.CUTSCENE
                           : (
                              f.stunnedOrBound()
                                 ? RelicRules.Refusal.STUNNED
                                 : (
                                    f.casting() != null
                                       ? RelicRules.Refusal.CASTING
                                       : (
                                          !f.state().isReady(slot, f.now())
                                             ? RelicRules.Refusal.COOLDOWN
                                             : (
                                                f.state().equipped(slot).isEmpty()
                                                   ? RelicRules.Refusal.NOTHING_EQUIPPED
                                                   : (
                                                      slot == Slot.TOME && !f.state().owns(f.state().equippedTome())
                                                         ? RelicRules.Refusal.NOT_OWNED
                                                         : (
                                                            !f.known()
                                                               ? (slot == Slot.TOME ? RelicRules.Refusal.UNREADABLE : RelicRules.Refusal.UNKNOWN)
                                                               : (
                                                                  slot == Slot.SCROLL && f.state().count(f.state().equippedScroll()) <= 0
                                                                     ? RelicRules.Refusal.NO_SCROLLS
                                                                     : null
                                                               )
                                                         )
                                                   )
                                             )
                                       )
                                 )
                           )
                     )
               )
         );
      return Optional.ofNullable(r);
   }

   public static boolean isPress(Slot slot, RelicRules.Facts f) {
      return slot.relic() && f.alive() && !f.spectator() && !f.cutscene() && !f.stunnedOrBound() && f.casting() == slot;
   }

   public static Optional<RelicState> release(RelicState state, Slot slot, String id, long now, int cooldownTicks) {
      if (slot.relic() && state.equipped(slot).equals(id) && state.isReady(slot, now)) {
         if (slot == Slot.SCROLL) {
            RelicState spent = state.spendScroll(id);
            if (spent == state) {
               return Optional.empty();
            }

            state = spent;
         } else if (!state.owns(id)) {
            return Optional.empty();
         }

         return Optional.of(state.startCooldown(slot, now, cooldownTicks));
      } else {
         return Optional.empty();
      }
   }

   public static boolean ends(TomeDef.Interruptible interruptible, boolean released, EndReason reason) {
      return reason != EndReason.INTERRUPTED ? true : !released && interruptible == TomeDef.Interruptible.BEFORE_RELEASE;
   }

   public static Optional<RelicRules.Refusal> checkEquip(Slot slot, String id, RelicState state, boolean known, @Nullable Slot casting) {
      RelicRules.Refusal r = !slot.relic()
         ? RelicRules.Refusal.BAD_SLOT
         : (
            casting == slot
               ? RelicRules.Refusal.CASTING
               : (
                  id.isEmpty()
                     ? null
                     : (
                        !known
                           ? RelicRules.Refusal.UNKNOWN
                           : (
                              slot == Slot.TOME && !state.owns(id)
                                 ? RelicRules.Refusal.NOT_OWNED
                                 : (slot == Slot.SCROLL && state.count(id) <= 0 ? RelicRules.Refusal.NO_SCROLLS : null)
                           )
                     )
               )
         );
      return Optional.ofNullable(r);
   }

   public static boolean npcMayCast(RelicDefs defs, String moveId) {
      Boolean flag = defs.npcFlag(moveId);
      return flag == null || flag;
   }

   public static Optional<RelicState> grant(RelicState state, RelicDefs defs, Map<String, Integer> amounts) {
      if (amounts.isEmpty()) {
         return Optional.empty();
      } else {
         for (Entry<String, Integer> entry : amounts.entrySet()) {
            String id = entry.getKey();
            if (id == null || entry.getValue() == null || !defs.scrolls().containsKey(id) && !defs.tomes().containsKey(id)) {
               return Optional.empty();
            }

            RelicState next = state.grant(id, entry.getValue());
            if (next == state) {
               return Optional.empty();
            }

            state = next;
         }

         return Optional.of(state);
      }
   }

   public static RelicRules.PickResult pick(RelicState state, String pickId, int index, Set<String> known) {
      Optional<RelicState.PendingPick> pending = state.pick(pickId);
      if (!pending.isEmpty() && index >= 0 && index < pending.get().options().size()) {
         String id = pending.get().options().get(index);
         if (!known.contains(id)) {
            return new RelicRules.PickResult(state.withoutPick(pickId), null, RelicRules.Refusal.GONE);
         } else if (state.owns(id)) {
            return new RelicRules.PickResult(state.withoutPick(pickId), null, RelicRules.Refusal.OWNED);
         } else {
            RelicState next = state.grant(id, 1);
            return next == state
               ? new RelicRules.PickResult(state, null, RelicRules.Refusal.FULL)
               : new RelicRules.PickResult(next.withoutPick(pickId), id, null);
         }
      } else {
         return new RelicRules.PickResult(state, null, RelicRules.Refusal.UNKNOWN);
      }
   }

   public record Facts(
      boolean alive, boolean spectator, boolean cutscene, boolean stunnedOrBound, @Nullable Slot casting, long now, RelicState state, boolean known
   ) {
   }

   public record PickResult(RelicState state, @Nullable String relicId, @Nullable RelicRules.Refusal refusal) {
      public boolean consumed() {
         return this.refusal == RelicRules.Refusal.OWNED || this.refusal == RelicRules.Refusal.GONE;
      }
   }

   public static enum Refusal {
      DEAD,
      SPECTATOR,
      CUTSCENE,
      STUNNED,
      CASTING,
      COOLDOWN,
      NOTHING_EQUIPPED,
      NOT_OWNED,
      UNKNOWN,
      NO_SCROLLS,
      BAD_SLOT,
      FULL,
      OWNED,
      GONE,
      UNREADABLE,
      SPELL_BLOCKED,
      BUSY,
      NO_ROOM,
      ALREADY_ACTIVE,
      CAST_LIMIT;
   }
}
