package com.blockclover.worldevent;

public enum EventPropMark {
   NONE,
   WARD_MAP,
   FIELD_MAP,
   GRAIN_SACK;

   private static final EventPropMark[] MARKS = values();

   public static EventPropMark decode(byte index) {
      return index > 0 && index < MARKS.length ? MARKS[index] : NONE;
   }
}
