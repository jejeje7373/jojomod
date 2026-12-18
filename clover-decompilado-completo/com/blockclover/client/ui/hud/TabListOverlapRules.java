package com.blockclover.client.ui.hud;

public final class TabListOverlapRules {
   public static final int MAX_ROWS_PER_COL = 20;
   public static final int MAX_PLAYERS = 80;
   public static final int LIST_TOP_GUI = 10;
   public static final int LINE_HEIGHT_GUI = 9;
   public static final int COL_GAP_GUI = 5;
   public static final int HEAD_WIDTH_GUI = 9;
   public static final int PING_WIDTH_GUI = 13;
   public static final int HEART_SCORE_WIDTH_GUI = 90;

   private TabListOverlapRules() {
   }

   public static TabListOverlapRules.RectPx tabListBoundsPx(
      int guiWidth,
      int guiScale,
      int playerCount,
      boolean showHead,
      int maxNameWidth,
      int scoreWidth,
      int headerLines,
      int maxHeaderWidth,
      int footerLines,
      int maxFooterWidth
   ) {
      if (guiWidth > 0 && guiScale > 0 && playerCount > 0) {
         int total = Math.min(playerCount, 80);
         int rows = total;

         int cols;
         for (cols = 1; rows > 20; rows = (total + cols - 1) / cols) {
            cols++;
         }

         int head = showHead ? 9 : 0;
         int slotWidth = Math.min(cols * (head + Math.max(0, maxNameWidth) + Math.max(0, scoreWidth) + 13), Math.max(0, guiWidth - 50)) / cols;
         int listWidth = slotWidth * cols + (cols - 1) * 5;
         if (headerLines > 0) {
            listWidth = Math.max(listWidth, maxHeaderWidth);
         }

         if (footerLines > 0) {
            listWidth = Math.max(listWidth, maxFooterWidth);
         }

         int leftGui = guiWidth / 2 - listWidth / 2 - 1;
         int rightGui = guiWidth / 2 + listWidth / 2 + 1;
         int topGui = 9;
         int yGui = 10;
         if (headerLines > 0) {
            yGui += headerLines * 9 + 1;
         }

         yGui += rows * 9;
         if (footerLines > 0) {
            yGui += 1 + footerLines * 9;
         }

         return new TabListOverlapRules.RectPx(leftGui * guiScale, topGui * guiScale, rightGui * guiScale, yGui * guiScale);
      } else {
         return new TabListOverlapRules.RectPx(0, 0, 0, 0);
      }
   }

   public static boolean overlaps(TabListOverlapRules.RectPx a, TabListOverlapRules.RectPx b) {
      return a.left() < a.right()
         && a.top() < a.bottom()
         && b.left() < b.right()
         && b.top() < b.bottom()
         && a.left() < b.right()
         && a.right() > b.left()
         && a.top() < b.bottom()
         && a.bottom() > b.top();
   }

   public static int availableTabNameWidth(int slotWidth, boolean showHead, int scoreWidth) {
      return slotWidth - (showHead ? 9 : 0) - Math.max(0, scoreWidth) - 13;
   }

   public record RectPx(int left, int top, int right, int bottom) {
   }
}
