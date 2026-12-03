package net.arna.jcraft.api.attack.enums;

import com.google.common.collect.ImmutableMap;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.annotations.Nullable;

public enum MoveInputType {
   LIGHT(MoveClass.LIGHT, true),
   HEAVY(MoveClass.HEAVY, false),
   BARRAGE(MoveClass.BARRAGE),
   SPECIAL1(MoveClass.SPECIAL1),
   SPECIAL2(MoveClass.SPECIAL2),
   SPECIAL3(MoveClass.SPECIAL3),
   ULTIMATE(MoveClass.ULTIMATE),
   UTILITY(MoveClass.UTILITY),
   STAND_SUMMON(null),
   TOSS(MoveClass.TOSS);

   public static final int types = 10;
   private static final AtomicReference<Object> fromMoveType = new AtomicReference<>();
   @Nullable
   private final MoveClass moveClass;
   private final boolean holdable;

   private MoveInputType(@Nullable final MoveClass moveClass) {
      this(moveClass, false);
   }

   private MoveInputType(@Nullable final MoveClass moveClass, final boolean holdable) {
      this.moveClass = moveClass;
      this.holdable = holdable;
   }

   @Nullable
   public static MoveInputType fromMoveClass(MoveClass moveClass) {
      return getFromMoveType().get(moveClass);
   }

   @Nullable
   public MoveClass getMoveClass() {
      return this.moveClass;
   }

   public boolean isHoldable() {
      return this.holdable;
   }

   private static Map<MoveClass, MoveInputType> getFromMoveType() {
      Object $value = fromMoveType.get();
      if ($value == null) {
         synchronized (fromMoveType) {
            $value = fromMoveType.get();
            if ($value == null) {
               Map<MoveClass, MoveInputType> actualValue = Arrays.stream(values())
                  .filter(v -> v.getMoveClass() != null)
                  .collect(ImmutableMap.toImmutableMap(MoveInputType::getMoveClass, v -> v));
               $value = actualValue == null ? fromMoveType : actualValue;
               fromMoveType.set($value);
            }
         }
      }

      return (Map<MoveClass, MoveInputType>)($value == fromMoveType ? null : $value);
   }
}
