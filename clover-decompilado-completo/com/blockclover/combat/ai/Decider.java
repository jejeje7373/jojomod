package com.blockclover.combat.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class Decider {
   private static final double NOISE = 0.12;
   private final FighterDef def;
   private double pace = 1.0;
   private final Map<String, Long> ready = new HashMap<>();
   private final Set<String> spent = new HashSet<>();
   private String last = "";
   long lastFeint = -4611686018427387904L;

   public Decider(FighterDef def) {
      this.def = def;
   }

   public Decider.Why choose(Situation s, DoubleSupplier random, Predicate<FighterDef.Option> grant) {
      return this.choose(s, random, grant, true);
   }

   public Decider.Why choose(Situation s, DoubleSupplier random, Predicate<FighterDef.Option> grant, boolean allowAttack) {
      List<Decider.Judged> judged = new ArrayList<>(this.def.options().size());

      for (FighterDef.Option o : this.def.options()) {
         double noise = 1.0 + (random.getAsDouble() - 0.5) * 2.0 * 0.12;
         String failed = o.use() == FighterDef.Use.FOLLOW_UP
            ? "follow-up only"
            : (o.held() ? "held stance" : (!allowAttack && o.use() == FighterDef.Use.ATTACK ? "cadence" : this.blocked(o, s)));
         double score = failed == null ? this.score(o, s) * noise : 0.0;
         if (failed == null && o.use() != FighterDef.Use.COUNTER && o.use() != FighterDef.Use.ESCAPE && score < this.needed(s)) {
            failed = "patience %.2f".formatted(this.needed(s));
         }

         double chance = o.num("chance", 1.0);
         if (failed == null && chance < 1.0 && random.getAsDouble() >= chance) {
            this.rest(o, s.now());
            failed = "chance %.2f".formatted(chance);
         }

         judged.add(new Decider.Judged(o.id(), score, failed == null ? "" : failed));
      }

      judged.sort(Comparator.comparingDouble(Decider.Judged::score).reversed());

      for (int i = 0; i < judged.size(); i++) {
         Decider.Judged j = judged.get(i);
         if (j.failed.isEmpty() && !(j.score <= 0.0)) {
            FighterDef.Option o = this.def.option(j.option);
            if (o.token() == FighterDef.Token.NONE || grant.test(o)) {
               return new Decider.Why(s.now(), o.id(), "score", judged);
            }

            judged.set(i, new Decider.Judged(j.option, j.score, "waits its turn"));
         }
      }

      return new Decider.Why(s.now(), "", "nothing to do", judged);
   }

   private double needed(Situation s) {
      return this.def.patience().threshold() * Math.max(0.0, 1.0 - (double)s.sinceAttack() / Math.max(1, this.def.patience().relax()));
   }

   @Nullable
   public String blocked(FighterDef.Option o, Situation s) {
      if (!this.enabled(o, s)) {
         return "disabled";
      } else if (o.use() == FighterDef.Use.OPENER && !s.opening()) {
         return "opener only";
      } else if (this.spent.contains(o.id())) {
         return "once a fight";
      } else if (o.flag("noRepeat") && o.id().equals(this.last)) {
         return "not twice in a row";
      } else if (o.flag("feint") && s.now() - this.lastFeint < this.def.patience().feintGap()) {
         return "feint gap";
      } else if (o.token() != FighterDef.Token.NONE && this.def.group().waitOnBind() && s.allies().targetBound()) {
         return "target bound";
      } else {
         long wait = this.ready.getOrDefault(o.id(), Long.MIN_VALUE) - s.now();
         if (this.ready.containsKey(o.id()) && wait > 0L) {
            return "cooldown " + wait;
         } else {
            double minimum = o.min();

            for (FighterDef.Phase phase : this.def.phases()) {
               if (s.phases().contains(phase.name())) {
                  minimum = phase.minRange().getOrDefault(o.id(), minimum);
               }
            }

            if (s.distance() < minimum || s.distance() > o.max()) {
               return "range %.1f".formatted(s.distance());
            } else if (s.angle() > o.facing()) {
               return "facing %.0f".formatted(s.angle());
            } else {
               for (Condition c : o.when()) {
                  if (!c.holds(s)) {
                     return "when " + c;
                  }
               }

               return null;
            }
         }
      }
   }

   private boolean enabled(FighterDef.Option o, Situation s) {
      boolean on = o.enabled();

      for (FighterDef.Phase p : this.def.phases()) {
         if (s.phases().contains(p.name())) {
            on = (on || p.enable().contains(o.id())) && !p.disable().contains(o.id());
         }
      }

      return on;
   }

   public double score(FighterDef.Option o, Situation s) {
      double score = o.weight();

      for (FighterDef.Boost b : o.boosts()) {
         score *= b.when().holds(s) ? b.times() : 1.0;
      }

      for (FighterDef.Phase p : this.def.phases()) {
         score *= s.phases().contains(p.name()) ? p.weights().getOrDefault(o.id(), 1.0) : 1.0;
      }

      FighterDef.Role role = this.def.roles().isEmpty() ? null : this.def.role(s.allies().role());
      score *= role == null ? 1.0 : role.weights().getOrDefault(o.id(), role.weights().getOrDefault(o.use().name(), 1.0));
      double answer = 1.0;
      double cap = 1.0;

      for (FighterDef.Answer a : this.def.answers()) {
         double times = a.times().getOrDefault(o.id(), a.times().getOrDefault(o.use().name(), 1.0));
         if (times != 1.0) {
            answer *= 1.0 + (times - 1.0) * s.habit().applyAsDouble(a);
            cap = Math.max(cap, a.cap());
         }
      }

      return score * Math.clamp(answer, 1.0 / cap, cap);
   }

   void pace(double factor) {
      this.pace = factor;
   }

   public void done(FighterDef.Option o, long now) {
      this.rest(o, now);
      this.last = o.id();
      if (o.flag("once")) {
         this.spent.add(o.id());
      }
   }

   void rest(FighterDef.Option o, long now) {
      this.ready.put(o.id(), now + Math.round(o.cooldown() / this.pace));
   }

   public void refresh() {
      this.spent.clear();
   }

   public record Judged(String option, double score, String failed) {
   }

   public record Why(long tick, String option, String rule, List<Decider.Judged> judged) {
   }
}
