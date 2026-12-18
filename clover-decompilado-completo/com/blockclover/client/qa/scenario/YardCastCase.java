package com.blockclover.client.qa.scenario;

import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

record YardCastCase(
   String book,
   String id,
   double distance,
   int window,
   int lead,
   YardCastCase.Input input,
   YardCastCase.Setup setup,
   int earliestCredit,
   boolean expectsCredit,
   BooleanSupplier confirmation,
   LongSupplier requiredImpact,
   boolean pageTiming
) {
   YardCastCase(String book, String id, double distance, int window, int lead, YardCastCase.Input input) {
      this(book, id, distance, window, lead, input, mc -> {}, 0, true, () -> true, null, false);
   }

   static YardCastCase page(String book, String move, double distance, int window, int lead) {
      return new YardCastCase(book, move, distance, window, lead, (mc, tick) -> {
         aim(mc, Math.max(0, lead - tick));
         if (tick == 0) {
            HageQa.castPage(mc, move);
         }
      }, mc -> {}, 0, true, () -> true, null, true);
   }

   YardCastCase withSetup(YardCastCase.Setup value) {
      return new YardCastCase(
         this.book,
         this.id,
         this.distance,
         this.window,
         this.lead,
         this.input,
         value,
         this.earliestCredit,
         this.expectsCredit,
         this.confirmation,
         this.requiredImpact,
         this.pageTiming
      );
   }

   YardCastCase after(int tick) {
      return new YardCastCase(
         this.book,
         this.id,
         this.distance,
         this.window,
         this.lead,
         this.input,
         this.setup,
         tick,
         this.expectsCredit,
         this.confirmation,
         this.requiredImpact,
         this.pageTiming
      );
   }

   YardCastCase withoutCredit() {
      return new YardCastCase(
         this.book,
         this.id,
         this.distance,
         this.window,
         this.lead,
         this.input,
         this.setup,
         this.earliestCredit,
         false,
         this.confirmation,
         this.requiredImpact,
         this.pageTiming
      );
   }

   YardCastCase confirmedBy(BooleanSupplier check) {
      return new YardCastCase(
         this.book,
         this.id,
         this.distance,
         this.window,
         this.lead,
         this.input,
         this.setup,
         this.earliestCredit,
         this.expectsCredit,
         check,
         this.requiredImpact,
         this.pageTiming
      );
   }

   YardCastCase impactAt(LongSupplier tick) {
      return new YardCastCase(
         this.book,
         this.id,
         this.distance,
         this.window,
         this.lead,
         this.input,
         this.setup,
         this.earliestCredit,
         this.expectsCredit,
         this.confirmation,
         tick,
         this.pageTiming
      );
   }

   static DrillProp target(Minecraft mc) {
      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof DrillProp prop && prop.kind() == DrillProp.Kind.SWING && prop.spot() == 0) {
            return prop;
         }
      }

      return null;
   }

   static void aim(Minecraft mc, int lead) {
      DrillProp prop = target(mc);
      if (prop != null) {
         double angle = DrillRules.swing(mc.level.getGameTime() + lead, prop.spot());
         Vec3 face = prop.position().add(-0.07, -1.125 * Math.cos(angle), -1.125 * Math.sin(angle));
         ShoulderAimScenario.aimAt(mc, face, new int[1]);
      }
   }

   @FunctionalInterface
   interface Input {
      void press(Minecraft var1, int var2) throws Exception;
   }

   @FunctionalInterface
   interface Setup {
      void run(Minecraft var1) throws Exception;
   }
}
