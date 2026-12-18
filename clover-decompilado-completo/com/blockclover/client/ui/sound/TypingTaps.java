package com.blockclover.client.ui.sound;

final class TypingTaps {
   static final int LETTERS_PER_TAP = 3;
   private final String text;
   private int seen;
   private int letters = 2;

   TypingTaps(String text) {
      this.text = text;
   }

   boolean frame(int shown) {
      if (shown >= this.text.length()) {
         this.seen = this.text.length();
         return false;
      } else {
         boolean tap;
         for (tap = false; this.seen < shown; this.seen++) {
            char c = this.text.charAt(this.seen);
            if (Character.isLetterOrDigit(c)) {
               if (++this.letters >= 3) {
                  this.letters = 0;
                  tap = true;
               }
            } else if (c == '.' || c == '!' || c == '?' || c == 8230) {
               this.letters = -4;
            } else if (c == ',' || c == ';' || c == ':') {
               this.letters = -2;
            }
         }

         return tap;
      }
   }
}
