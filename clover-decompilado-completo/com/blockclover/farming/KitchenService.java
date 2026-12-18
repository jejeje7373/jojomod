package com.blockclover.farming;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.KitchenActPayload;
import com.blockclover.network.KitchenCookPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class KitchenService {
   private static final int HIT_SPACING = 4;
   private static final int GESTURE = 10;
   private static final int HOLD_SOUND = 20;

   private KitchenService() {
   }

   static KitchenCookPayload payload(ServerPlayer p) {
      KitchenService.KitchenSession s = CloverFarming.visit(p).cook;
      return s == null
         ? new KitchenCookPayload(p.getId(), "", 0, 0, 0, 0L, -1L, -1L, false)
         : new KitchenCookPayload(p.getId(), s.plan.recipe(), s.index, s.beats, s.held, s.changed, s.hold, s.ready, s.late);
   }

   static void show(ServerPlayer p) {
      KitchenService.KitchenSession s = CloverFarming.visit(p).cook;
      CloverFarming.setHeating(p, s != null && s.plan.heated(s.index));
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, payload(p), new CustomPacketPayload[0]);
   }

   static void start(ServerPlayer p, String recipe, long now) {
      CloverTaskLock.enter(p);
      CloverFarming.visit(p).cook = new KitchenService.KitchenSession(KitchenPlan.plans().get(recipe), now);
      show(p);
   }

   public static void act(ServerPlayer p, KitchenActPayload act) {
      FarmVisit v = CloverFarming.visit(p);
      long now = p.level().getGameTime();
      KitchenService.KitchenSession s = v.cook;
      if (s != null && v.acceptsRequest(now)) {
         if (act.act() == 3) {
            putAway(p);
         } else if (act.index() != s.index) {
            PacketDistributor.sendToPlayer(p, payload(p), new CustomPacketPayload[0]);
         } else {
            KitchenPlan.KitchenStep step = s.step();
            if (act.act() == 2) {
               pause(p, s, now);
            } else {
               boolean hold = act.act() == 1;
               if (p.containerMenu == p.inventoryMenu
                  && step.kind() != KitchenPlan.Kind.WAIT
                  && hold == (step.kind() == KitchenPlan.Kind.HOLD)
                  && s.hold < 0L
                  && act.part().equals(step.part())
                  && CloverFarming.nearStove(p)
                  && step.part().equals(pick(p, step.part()))) {
                  FarmGoods.Availability available = FarmGoods.recipe(p, CloverFarming.basket(p), s.plan.recipe());
                  if (step.kind() != KitchenPlan.Kind.PICK && available == FarmGoods.Availability.MISSING) {
                     CloverFarming.cancelCook(p);
                     CloverFarming.sync(p, "", "ingredients_changed");
                  } else if (step.kind() != KitchenPlan.Kind.HIT || s.lastHit < 0L || now - s.lastHit >= 4L) {
                     s.acted = now;
                     switch (step.kind()) {
                        case HOLD:
                           s.hold = now - s.held;
                           s.quiet = now - s.lastSound < 20L;
                           if (s.quiet) {
                              PacketDistributor.sendToPlayer(p, payload(p), new CustomPacketPayload[0]);
                           } else {
                              announceHold(p, s, now);
                           }
                           break;
                        case HIT:
                           s.lastHit = s.changed = now;
                           s.beats++;
                           CloverFarming.sound(p, KitchenParts.PARTS.get(step.part()).anchor(), step.cue());
                           motion(p, s, now, 10);
                           if (s.beats >= step.amount()) {
                              advance(p, s, now);
                           } else {
                              show(p);
                           }
                           break;
                        case FLIP:
                           s.late = now - s.ready > step.amount();
                           CloverFarming.sound(p, KitchenParts.PARTS.get(step.part()).anchor(), step.cue());
                           motion(p, s, now, 10);
                           advance(p, s, now);
                           break;
                        case PICK:
                           CloverFarming.serve(p, s.plan.recipe());
                           break;
                        default:
                           if (!step.cue().isEmpty()) {
                              CloverFarming.sound(p, KitchenParts.PARTS.get(step.part()).anchor(), step.cue());
                           }

                           advance(p, s, now);
                     }
                  }
               }
            }
         }
      }
   }

   private static void putAway(ServerPlayer p) {
      CloverFarming.cancelCook(p);
      CloverFarming.sync(p, "", CloverFarming.basket(p).hasPending() ? "dish_waiting" : "stove_put_away");
   }

   static void tick(ServerPlayer p, KitchenService.KitchenSession s, long now) {
      KitchenPlan.KitchenStep step = s.step();
      if (now - s.acted >= KitchenPlan.IDLE) {
         putAway(p);
      } else if (step.kind() == KitchenPlan.Kind.WAIT && now >= s.ready) {
         advance(p, s, now);
      } else if (s.hold >= 0L) {
         if (p.containerMenu != p.inventoryMenu || !step.part().equals(pick(p, step.part()))) {
            pause(p, s, now);
         } else if (s.held(now) >= step.amount()) {
            advance(p, s, now);
         } else if (now - s.lastSound >= 20L) {
            if (s.quiet) {
               announceHold(p, s, now);
            } else {
               sound(p, s, now);
            }
         }
      }
   }

   private static void advance(ServerPlayer p, KitchenService.KitchenSession s, long now) {
      if (s.hold >= 0L) {
         endMotion(p);
      }

      s.index++;
      s.beats = s.held = 0;
      s.hold = s.lastHit = s.lastSound = -1L;
      s.quiet = false;
      s.changed = now;
      KitchenPlan.KitchenStep step = s.step();
      if (step.kind() == KitchenPlan.Kind.FLIP) {
         s.ready = now;
      } else if (step.kind() == KitchenPlan.Kind.WAIT) {
         s.ready = now + step.amount();
         if (!step.cue().isEmpty()) {
            sound(p, s, now);
         }
      } else {
         s.ready = -1L;
      }

      show(p);
   }

   private static void pause(ServerPlayer p, KitchenService.KitchenSession s, long now) {
      if (s.hold >= 0L) {
         s.held = s.held(now);
         s.hold = -1L;
         endMotion(p);
         if (s.quiet) {
            PacketDistributor.sendToPlayer(p, payload(p), new CustomPacketPayload[0]);
         } else {
            show(p);
         }
      }
   }

   private static void announceHold(ServerPlayer p, KitchenService.KitchenSession s, long now) {
      s.quiet = false;
      sound(p, s, now);
      motion(p, s, now, s.step().amount() - s.held(now));
      show(p);
   }

   private static void sound(ServerPlayer p, KitchenService.KitchenSession s, long now) {
      s.lastSound = now;
      CloverFarming.sound(p, KitchenParts.PARTS.get(s.step().part()).anchor(), s.step().cue());
   }

   private static void motion(ServerPlayer p, KitchenService.KitchenSession s, long now, int ticks) {
      FarmVisit v = CloverFarming.visit(p);
      if (v.briefMotion == null || !v.briefMotion.task().equals("consume")) {
         v.briefMotion = new FarmMotionPayload(p.getId(), "stove", s.plan.recipe(), "cook", s.index, 0, now, ticks);
         CloverFarming.showMotion(p);
      }
   }

   static void endMotion(ServerPlayer p) {
      FarmVisit v = CloverFarming.visit(p);
      if (v.briefMotion != null && v.briefMotion.task().equals("cook")) {
         v.briefMotion = null;
         CloverFarming.showMotion(p);
      }
   }

   @Nullable
   private static String pick(ServerPlayer p, String wanted) {
      return FarmSites.kitchen(p, CloverAimServer.ray(p), wanted);
   }

   static final class KitchenSession {
      final KitchenPlan plan;
      int index;
      int beats;
      int held;
      long changed;
      long hold = -1L;
      long ready = -1L;
      long lastHit = -1L;
      long lastSound = -1L;
      boolean late;
      boolean quiet;
      long acted;

      KitchenSession(KitchenPlan plan, long now) {
         this.plan = plan;
         this.changed = this.acted = now;
      }

      KitchenPlan.KitchenStep step() {
         return this.plan.steps().get(this.index);
      }

      int held(long now) {
         return this.hold >= 0L ? (int)(now - this.hold) : this.held;
      }
   }
}
