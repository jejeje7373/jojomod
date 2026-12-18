package com.blockclover.client.ui.battle;

import java.util.Locale;
import java.util.function.IntPredicate;

public final class BattleModeRules {
   public static final int HOTBAR = 9;
   public static final int NEVER = Integer.MAX_VALUE;
   public static final int NOTICE_GAP = 6;
   public static final int HANDOFF = 2;

   private BattleModeRules() {
   }

   public static int steps(long ticks) {
      return ticks < 0L ? 0 : (int)Math.min(2147483647L, ticks * 2L / 5L);
   }

   public static int bookSlot(int selected, IntPredicate holdsGrimoire) {
      if (selected >= 0 && selected < 9 && holdsGrimoire.test(selected)) {
         return selected;
      } else {
         for (int i = 0; i < 9; i++) {
            if (holdsGrimoire.test(i)) {
               return i;
            }
         }

         return -1;
      }
   }

   public static boolean mayEnter(boolean alive, boolean spectator, boolean screenOpen) {
      return alive && !spectator && !screenOpen;
   }

   public static BattleModeRules.Shown shown(boolean bookOnHotbar, boolean belt) {
      return bookOnHotbar ? BattleModeRules.Shown.BOOK : (belt ? BattleModeRules.Shown.BELT : BattleModeRules.Shown.NONE);
   }

   public static boolean gained(BattleModeRules.Shown from, BattleModeRules.Shown to) {
      return to.ordinal() > BattleModeRules.Shown.BELT.ordinal() && to.ordinal() >= from.ordinal();
   }

   public static int gainGlow(int age) {
      return age >= 2 && age != 6 && age != 7 ? (age < 6 ? 2 : 0) : 1;
   }

   public static boolean mustLeave(boolean alive, boolean spectator, int selected, int handSlot, boolean shows, boolean hotbarScreen) {
      return !alive || spectator || handSlot >= 0 && selected != handSlot || !shows || hotbarScreen;
   }

   public static boolean hotbarHidden(boolean belt, boolean bookBar) {
      return belt || bookBar;
   }

   public static boolean tagFits(String name) {
      return !name.isEmpty()
         && name.chars().allMatch(c -> c >= 32 && c <= 126)
         && MoveBarPieces.tagWidth(new MoveBarPaint.Tag(0, null, name, 0, null, null)) <= BaseBarPaint.TAG_MAX;
   }

   public static int barLift(int strip) {
      return Math.max(0, strip + 1 - 24);
   }

   public static int stackHeight(int strip, boolean contextualBar) {
      return strip + (contextualBar ? 7 : 1) + 9;
   }

   public static int restoreSlot(int previous, int current) {
      return previous >= 0 && previous < 9 ? previous : current;
   }

   public static int keyPick(int page, int written) {
      return page >= 0 && page < Math.min(written, 9) ? page : -1;
   }

   public static boolean bookBarOwnsSlotInput(boolean battleOn, boolean onBelt) {
      return battleOn && !onBelt;
   }

   public static boolean consumesBattleSlot(boolean battleOn, boolean onBelt, boolean taskLocked, boolean clicked, boolean wasDown) {
      return bookBarOwnsSlotInput(battleOn, onBelt) && !taskLocked && clicked && !wasDown;
   }

   public static boolean blocksInventoryDrop(boolean wasBattleOn, boolean battleOn) {
      return wasBattleOn || battleOn;
   }

   public static boolean blocksContainerDrop(boolean battleOn, boolean playerInventorySlot) {
      return battleOn && playerInventorySlot;
   }

   public static String compactKeyName(String raw) {
      if (raw == null) {
         return "-";
      } else {
         String s = raw.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
         if (!s.isEmpty() && !s.equals("NOT BOUND") && !s.equals("UNBOUND") && !s.equals("NONE")) {
            return switch (s) {
               case "LEFT BUTTON", "MOUSE 1", "BUTTON 1", "MOUSE BUTTON 1" -> "LMB";
               case "RIGHT BUTTON", "MOUSE 2", "BUTTON 2", "MOUSE BUTTON 2" -> "RMB";
               case "MIDDLE BUTTON", "MOUSE 3", "BUTTON 3", "MOUSE BUTTON 3" -> "M3";
               case "LEFT SHIFT" -> "LSH";
               case "RIGHT SHIFT" -> "RSH";
               case "LEFT CONTROL" -> "LCT";
               case "RIGHT CONTROL" -> "RCT";
               case "LEFT ALT" -> "ALT";
               case "RIGHT ALT" -> "RAL";
               case "SPACE" -> "SPC";
               case "BACKSPACE" -> "BSP";
               case "CAPS LOCK" -> "CAP";
               case "ENTER", "RETURN" -> "ENT";
               case "ESCAPE" -> "ESC";
               case "INSERT" -> "INS";
               case "DELETE" -> "DEL";
               case "PAGE UP" -> "PGU";
               case "PAGE DOWN" -> "PGD";
               case "GRAVE ACCENT" -> "`";
               case "MINUS" -> "-";
               case "EQUALS" -> "=";
               case "LEFT BRACKET" -> "[";
               case "RIGHT BRACKET" -> "]";
               case "BACKSLASH" -> "\\";
               case "SEMICOLON" -> ";";
               case "APOSTROPHE" -> "'";
               case "COMMA" -> ",";
               case "PERIOD" -> ".";
               case "SLASH" -> "/";
               default -> {
                  if (s.startsWith("MOUSE BUTTON ")) {
                     yield "M" + s.substring("MOUSE BUTTON ".length()).trim();
                  } else if (s.startsWith("BUTTON ")) {
                     yield "M" + s.substring("BUTTON ".length()).trim();
                  } else if (s.startsWith("MOUSE ")) {
                     yield "M" + s.substring("MOUSE ".length()).trim();
                  } else if (s.startsWith("NUMPAD ")) {
                     yield "KP" + compactSuffix(s.substring("NUMPAD ".length()).trim());
                  } else if (s.startsWith("KEYPAD ")) {
                     yield "KP" + compactSuffix(s.substring("KEYPAD ".length()).trim());
                  } else if (s.length() <= 4) {
                     yield s;
                  } else {
                     StringBuilder compact = new StringBuilder(3);

                     for (int i = 0; i < s.length() && compact.length() < 3; i++) {
                        char ch = s.charAt(i);
                        if (Character.isLetterOrDigit(ch)) {
                           compact.append(ch);
                        }
                     }

                     yield compact.isEmpty() ? s.substring(0, 3) : compact.toString();
                  }
               }
            };
         } else {
            return "-";
         }
      }
   }

   private static String compactSuffix(String tail) {
      return switch (tail) {
         case "ENTER" -> "E";
         case "ADD" -> "+";
         case "SUBTRACT" -> "-";
         case "MULTIPLY" -> "*";
         case "DIVIDE" -> "/";
         case "DECIMAL" -> ".";
         default -> tail.length() <= 2 ? tail : tail.substring(0, 2);
      };
   }

   public static int wheelPick(int selected, int wheel, int written) {
      return written <= 0 ? -1 : Math.floorMod(selected - Integer.signum(wheel), Math.min(written, 9));
   }

   public static int wheelPick(int selected, int wheel, int written, IntPredicate unlocked) {
      int page = selected;

      for (int i = 0; i < Math.min(written, 9); i++) {
         page = wheelPick(page, wheel, written);
         if (unlocked.test(page)) {
            return page;
         }
      }

      return -1;
   }

   public static double opening(boolean on, double from, double elapsedSeconds, int open) {
      double travel = Math.max(0.0, elapsedSeconds) * 8.0;
      return on ? Math.min((double)open, from + travel) : Math.max(0.0, from - travel);
   }

   public static double handoff(double opening) {
      double u = Math.clamp(opening / 2.0, 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   public static int beltDrop(double k) {
      return (int)Math.round(61.0 * k);
   }

   public static int noticeY(int guiHeight, int guiScale, int t) {
      return Math.floorDiv((guiHeight - 23) * guiScale, t) - 6 - 13;
   }

   public static int barX(int cols) {
      return cols - 334 >> 1;
   }

   public static int barY(int rows) {
      return rows - 6 - 55;
   }

   public static int beltNoticeY(int rows) {
      return barY(rows) - 13;
   }

   public static enum Shown {
      NONE,
      BELT,
      BOOK;
   }
}
