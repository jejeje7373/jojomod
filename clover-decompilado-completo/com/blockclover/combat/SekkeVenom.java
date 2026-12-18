package com.blockclover.combat;

import com.blockclover.magic.CloverSekkeKit;

final class SekkeVenom {
   int stacks;
   int span;
   long until;
   long next;
   double power;

   int activeStacks(long now) {
      return this.stacks > 0 && now < this.until ? this.stacks : 0;
   }

   void bite(long now, double spellPower, CloverSekkeKit.Venom rules) {
      this.bite(now, spellPower, rules, rules.ticks());
   }

   void bite(long now, double spellPower, CloverSekkeKit.Venom rules, int durationTicks) {
      if (this.stacks == 0 || now >= this.until) {
         this.stacks = 0;
         this.next = now + rules.every();
      }

      this.stacks = Math.min(rules.maxStacks(), this.stacks + rules.stacksPerBite());
      this.span = Math.max(1, durationTicks);
      this.until = now + this.span;
      this.power = spellPower;
   }

   double drain(long now, CloverSekkeKit.Venom rules) {
      if (now >= this.next && this.next <= this.until) {
         this.next = this.next + rules.every();
         return this.power * this.stacks * rules.perSecondPerStack();
      } else {
         return 0.0;
      }
   }
}
