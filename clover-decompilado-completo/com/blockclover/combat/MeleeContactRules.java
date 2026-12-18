package com.blockclover.combat;

import java.util.List;

public final class MeleeContactRules {
   public static final int SWING_BEFORE = 6;
   public static final int SWING_AFTER = 4;
   public static volatile boolean qaFormerWindow;
   public static volatile boolean qaMainOnly;

   private MeleeContactRules() {
   }

   public static boolean inSwing(int frame, int contact) {
      return qaFormerWindow ? frame >= contact - 2 && frame <= contact : frame >= contact - 6 && frame <= contact + 4;
   }

   public static boolean resolves(int frame, int contact) {
      return qaFormerWindow ? frame == contact : frame >= contact && frame <= contact + 4;
   }

   public static int from(List<MeleeContactRules.Contact> contacts, int i) {
      MeleeContactRules.Contact c = contacts.get(i);
      int from = c.frame() - (qaFormerWindow ? 2 : 6);

      for (MeleeContactRules.Contact other : contacts) {
         if (!qaMainOnly && other != c && other.limb() == c.limb() && other.frame() < c.frame()) {
            from = Math.max(from, (other.frame() + c.frame()) / 2 + 1);
         }
      }

      return from;
   }

   public static int to(List<MeleeContactRules.Contact> contacts, int i) {
      MeleeContactRules.Contact c = contacts.get(i);
      int to = c.frame() + (qaFormerWindow ? 0 : 4);

      for (MeleeContactRules.Contact other : contacts) {
         if (!qaMainOnly && other != c && other.limb() == c.limb() && other.frame() > c.frame()) {
            to = Math.min(to, (other.frame() + c.frame()) / 2);
         }
      }

      return to;
   }

   public static boolean inSwing(int frame, List<MeleeContactRules.Contact> contacts, int i) {
      return (!qaMainOnly || contacts.get(i).main()) && frame >= from(contacts, i) && frame <= to(contacts, i);
   }

   public static boolean resolves(int frame, List<MeleeContactRules.Contact> contacts, int i) {
      return frame >= contacts.get(i).frame() && frame <= to(contacts, i);
   }

   public static double share(List<MeleeContactRules.Contact> contacts) {
      return qaMainOnly ? 1.0 : 1.0 / contacts.size();
   }

   public record Contact(MeleeContactShape.Limb limb, int frame, boolean main) {
   }
}
