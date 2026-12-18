package com.blockclover.client.worldevent;

final class FieldNoticeLayout {
   private FieldNoticeLayout() {
   }

   static int top(int taskBottom) {
      return Math.max(96, taskBottom + 4);
   }
}
