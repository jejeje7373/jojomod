package com.blockclover.magic;

import org.jspecify.annotations.Nullable;

public final class CloverCastCommit {
   private CloverCastCommit() {
   }

   public static double ticks(String id, @Nullable CloverCastRigCore rig) {
      CloverSwordAbility sword = CloverSwordAbility.of(id);
      if (sword != null) {
         return sword.arrival();
      } else {
         CloverMagnaKit.Page magna = CloverMagnaKit.page(id);
         if (magna != null) {
            return magna.busyTo();
         } else {
            CloverNoelleKit.Page noelle = CloverNoelleKit.page(id);
            if (noelle != null) {
               return noelle.busyTo();
            } else {
               CloverHeathKit.Page heath = CloverHeathKit.page(id);
               if (heath != null) {
                  double release = Math.max(heath.busyTo(), heath.commit());
                  if (rig != null && rig.hasTakes()) {
                     CloverUnrealMove.Keys lift = rig.takes(1).spec().lift();
                     if (lift != null) {
                        release = Math.max(release, lift.ticks()[lift.ticks().length - 1]);
                     }
                  }

                  return release;
               } else {
                  CloverLotusKit.Page lotus = CloverLotusKit.page(id);
                  if (lotus != null) {
                     return lotus.busyTo();
                  } else {
                     CloverSekkeKit.Page sekke = CloverSekkeKit.page(id);
                     if (sekke != null) {
                        return sekke.busyTo();
                     } else {
                        CloverMarsKit.Page mars = CloverMarsKit.page(id);
                        if (mars != null) {
                           return mars.busyTo();
                        } else {
                           CloverLuckKit.Page luck = CloverLuckKit.page(id);
                           if (luck != null) {
                              return !id.equals("luck_thunder_god_boots") && !id.equals("luck_thunder_god_gloves") ? luck.busyTo() : 10.0;
                           } else {
                              CloverMimosaKit.Page mimosa = CloverMimosaKit.page(id);
                              if (mimosa != null) {
                                 double release = mimosa.castAt();

                                 for (CloverMimosaKit.Window window : mimosa.motion()) {
                                    release = Math.max(release, (double)window.to());
                                 }

                                 return release;
                              } else {
                                 CloverGrimoires.Move move = CloverGrimoires.move(id);
                                 if (move == null) {
                                    return Double.POSITIVE_INFINITY;
                                 } else {
                                    double release = move.lockTick();
                                    CloverCastMobility.Page page = CloverCastMobility.page(id);
                                    if (page != null) {
                                       for (CloverCastMobility.Window window : page.windows()) {
                                          release = Math.max(release, (double)window.to());
                                       }
                                    }

                                    return release;
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public static double meleeFrom(String id, @Nullable CloverCastRigCore rig) {
      return rig != null && Double.isFinite(rig.interruptFrom()) ? rig.interruptFrom() : ticks(id, rig) + 1.0;
   }
}
