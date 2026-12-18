package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.KitchenCookPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

final class KitchenBot {
   static final Vec3 STOVE = new Vec3(74.5, 73.8, 47.95);
   private int cool;
   private int on;
   private int index = -1;
   int flipDelay = 4;

   void tick(Minecraft mc, String dish) {
      if (--this.cool <= 0) {
         KitchenCookPayload own = KitchenCooks.own();
         if (own == null) {
            release(mc);
            look(mc, STOVE);
            if (!KitchenInput.list()) {
               this.click(mc, 12);
            } else if (!KitchenInput.selected().equals(dish)) {
               wheel(mc, -1.0);
               this.cool = 2;
            } else {
               this.click(mc, 12);
            }
         } else {
            KitchenPlan.KitchenStep step = KitchenPlan.plans().get(own.recipe()).steps().get(own.index());
            if (this.index != own.index()) {
               this.index = own.index();
               this.on = 0;
               release(mc);
               this.cool = 2;
            } else if (step.kind() != KitchenPlan.Kind.WAIT) {
               look(mc, part(step.part()));
               this.on = step.part().equals(KitchenCooks.aimed()) ? this.on + 1 : 0;
               if (this.on >= (step.kind() == KitchenPlan.Kind.FLIP ? 4 + this.flipDelay : 4)) {
                  if (step.kind() == KitchenPlan.Kind.HOLD) {
                     mc.options.keyUse.setDown(true);
                  } else {
                     this.click(mc, step.kind() == KitchenPlan.Kind.HIT ? 7 : 12);
                  }
               }
            }
         }
      }
   }

   void click(Minecraft mc, int wait) {
      KeyMapping.click(mc.options.keyUse.getKey());
      this.cool = wait;
   }

   static void release(Minecraft mc) {
      mc.options.keyUse.setDown(false);
   }

   static Vec3 part(String id) {
      return KitchenParts.PARTS.get(id).box().getCenter();
   }

   static void look(Minecraft mc, Vec3 at) {
      if (mc.options.getCameraType().isFirstPerson()) {
         Vec3 d = at.subtract(mc.player.getEyePosition());
         mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
         mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
      } else {
         ShoulderAimScenario.aimAt(mc, at, new int[1]);
      }
   }

   static void wheel(Minecraft mc, double y) {
      try {
         UiPortScenario.scroll(mc, y);
      } catch (ReflectiveOperationException var4) {
         throw new IllegalStateException(var4);
      }
   }
}
