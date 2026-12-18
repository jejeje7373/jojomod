package com.blockclover.aim;

import com.blockclover.magic.CloverMeleeTarget;
import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class CloverMeleeFocus {
   public static final int HIT_HOLD_TICKS = 40;

   private CloverMeleeFocus() {
   }

   public static CloverMeleeFocus.State of(Player player) {
      CloverMeleeFocus.State state = (CloverMeleeFocus.State)player.getExistingDataOrNull(CloverAttachments.MELEE_FOCUS);
      return state == null ? CloverMeleeFocus.State.NONE : state;
   }

   public static void clear(ServerPlayer player) {
      if (player.hasData(CloverAttachments.MELEE_FOCUS)) {
         player.removeData(CloverAttachments.MELEE_FOCUS);
      }
   }

   public static void onConfirmedContact(ServerPlayer player, Entity victim, boolean sword, long strikeStart, int strikeTargetId) {
      if (victim != null && victim != player && CloverMeleeTarget.continueTarget(player, victim.getId(), sword) != null) {
         long now = player.level().getGameTime();
         CloverMeleeFocus.State current = of(player);
         boolean sameStrike = current.targetId() >= 0 && current.sword() == sword && current.strikeStart() == strikeStart;
         int chosen = chooseContactTarget(current.targetId(), sameStrike, strikeTargetId, victim.getId());
         if (chosen >= 0) {
            int replaced = resolveReplacedTarget(current, sameStrike, strikeTargetId, chosen);
            CloverMeleeFocus.State next = new CloverMeleeFocus.State(chosen, now, strikeStart, sword, replaced);
            if (!next.equals(current)) {
               player.setData(CloverAttachments.MELEE_FOCUS, next);
            }
         }
      }
   }

   public static int chooseContactTarget(int currentFocusId, boolean currentFocusFromThisStrike, int strikeTargetId, int victimId) {
      if (victimId < 0) {
         return currentFocusId;
      } else {
         int prior = strikeTargetId >= 0 ? strikeTargetId : currentFocusId;
         if (!currentFocusFromThisStrike) {
            return victimId;
         } else {
            return prior >= 0 && victimId == prior && currentFocusId != prior ? prior : currentFocusId;
         }
      }
   }

   static int resolveReplacedTarget(CloverMeleeFocus.State current, boolean sameStrike, int strikeTargetId, int chosen) {
      if (sameStrike) {
         if (current.targetId() == chosen) {
            return current.replacedTargetId();
         } else {
            return chosen == strikeTargetId ? -1 : current.replacedTargetId();
         }
      } else if (strikeTargetId >= 0 && strikeTargetId != chosen) {
         return strikeTargetId;
      } else {
         return current.targetId() >= 0 && current.targetId() != chosen ? current.targetId() : -1;
      }
   }

   public static int effectivePrevious(
      CloverMeleeFocus.State focus, boolean sword, long now, long activeStrikeStartTick, long activeStrikeStartKey, int chainPrevious
   ) {
      boolean matchingWeapon = focus.targetId() >= 0 && focus.sword() == sword;
      if (matchingWeapon && activeStrikeStartKey != Long.MIN_VALUE && focus.strikeStart() == activeStrikeStartKey) {
         return focus.targetId();
      } else {
         boolean fresh = matchingWeapon && now >= focus.hitTick() && now - focus.hitTick() <= 40L;
         if (chainPrevious >= 0) {
            return fresh && activeStrikeStartTick >= 0L && focus.hitTick() >= activeStrikeStartTick ? focus.targetId() : chainPrevious;
         } else {
            return fresh ? focus.targetId() : -1;
         }
      }
   }

   public static int previousTarget(Player player, boolean sword, long now, long activeStrikeStartTick, long activeStrikeStartKey, int chainPrevious) {
      return effectivePrevious(of(player), sword, now, activeStrikeStartTick, activeStrikeStartKey, chainPrevious);
   }

   public static boolean isConfirmedTarget(CloverMeleeFocus.State focus, int targetId, boolean sword, long now, long activeStrikeStartKey) {
      if (targetId < 0 || focus.targetId() != targetId || focus.sword() != sword) {
         return false;
      } else {
         return activeStrikeStartKey != Long.MIN_VALUE && focus.strikeStart() == activeStrikeStartKey
            ? true
            : now >= focus.hitTick() && now - focus.hitTick() <= 40L;
      }
   }

   public static boolean holdsOverStationaryReplaced(CloverMeleeFocus.State focus, int directTargetId, boolean sword, long now, boolean cameraMovedSinceHit) {
      return !cameraMovedSinceHit
         && directTargetId >= 0
         && focus.targetId() >= 0
         && focus.sword() == sword
         && directTargetId == focus.replacedTargetId()
         && directTargetId != focus.targetId()
         && now >= focus.hitTick()
         && now - focus.hitTick() <= 40L;
   }

   public static int activeContactTarget(Player player, boolean sword, long activeStrikeStartKey, int strikeTargetId) {
      CloverMeleeFocus.State focus = of(player);
      return focus.targetId() >= 0 && focus.sword() == sword && focus.strikeStart() == activeStrikeStartKey ? focus.targetId() : strikeTargetId;
   }

   public static int bufferedTarget(CloverMeleeFocus.State focus, boolean sword, long activeStrikeStartKey, int queuedTargetId) {
      return focus.targetId() < 0
            || focus.sword() != sword
            || activeStrikeStartKey == Long.MIN_VALUE
            || focus.strikeStart() != activeStrikeStartKey
            || queuedTargetId >= 0 && queuedTargetId != focus.replacedTargetId()
         ? queuedTargetId
         : focus.targetId();
   }

   public static int bufferedTarget(Player player, boolean sword, long activeStrikeStartKey, int queuedTargetId) {
      return bufferedTarget(of(player), sword, activeStrikeStartKey, queuedTargetId);
   }

   public record State(int targetId, long hitTick, long strikeStart, boolean sword, int replacedTargetId) {
      public static final CloverMeleeFocus.State NONE = new CloverMeleeFocus.State(-1, Long.MIN_VALUE, Long.MIN_VALUE, false, -1);
      public static final StreamCodec<ByteBuf, CloverMeleeFocus.State> CODEC = StreamCodec.of(
         (buf, s) -> buf.writeInt(s.targetId).writeLong(s.hitTick).writeLong(s.strikeStart).writeBoolean(s.sword).writeInt(s.replacedTargetId),
         buf -> new CloverMeleeFocus.State(buf.readInt(), buf.readLong(), buf.readLong(), buf.readBoolean(), buf.readInt())
      );
   }
}
