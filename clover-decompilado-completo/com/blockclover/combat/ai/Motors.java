package com.blockclover.combat.ai;

import com.blockclover.combat.CombatTable;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.WardRules;
import com.blockclover.magic.CloverComboDef;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class Motors {
   private static final Map<String, Motors.Motor> KINDS = new HashMap<>();

   private Motors() {
   }

   static boolean known(String kind) {
      return KINDS.containsKey(kind);
   }

   @Nullable
   static Action start(KitBrain brain, FighterDef.Option option) {
      Motors.Motor motor = KINDS.get(option.kind());
      return motor == null ? null : motor.start(brain, option);
   }

   static {
      for (String kind : new String[]{"charge", "pounce"}) {
         KINDS.put(kind, Rush::new);
      }

      for (String kind : new String[]{"gore", "bite", "stomp", "shout"}) {
         KINDS.put(kind, Blow::new);
      }

      for (String kind : new String[]{"guard", "parry", "counter"}) {
         KINDS.put(kind, Motors.Guard::new);
      }

      KINDS.put("combo", ComboAction::of);
      KINDS.put("cast", CastAction::of);
      KINDS.put("close", Motors.Close::new);
      KINDS.put("rescue", Motors.Rescue::of);
      KINDS.put("sidestep", Motors.Hop::of);
      KINDS.put("blink", Motors.Blink::new);
      KINDS.put("retreat", Motors.Run::new);
      KINDS.put("feint", Motors.Run::new);
      KINDS.put("call", Motors.Call::new);
      KINDS.put("ward", Motors.Ward::of);
   }

   private static final class Blink extends Action {
      @Nullable
      private Vec3 to;
      private boolean scored;

      Blink(KitBrain brain, FighterDef.Option option) {
         super(brain, option);
         this.windup = this.prep + option.windup();
         this.active = 1;
      }

      @Override
      protected void windup(int t) {
         super.windup(t);
         if (t == this.prep) {
            Vec3 at = this.brain.trackPos();
            Vec3 off = FootworkRules.across(at, this.body.pos(), this.brain.arena.random().nextBoolean() ? 1 : -1).scale(this.option.num("beside", 1.5));
            Vec3 side = at.add(off);
            Vec3 other = at.subtract(off);
            Vec3 front = at.add(FootworkRules.flat(this.body.pos().subtract(at)).scale(off.length()));
            this.to = this.brain.arena.safe(this.body, side) ? side : (this.brain.arena.safe(this.body, other) ? other : front);
            TellShape mark = TellShape.circle(this.to, this.option.num("mark", 1.4));
            int remaining = this.windup - t + 1;
            this.scored = this.body.showStep(this.option.move(), mark, t, remaining);
            if (!this.scored) {
               this.body.tell(mark, remaining);
            }
         }
      }

      @Override
      protected boolean active(int t) {
         this.body.halt();
         this.body.drive(this.to.subtract(this.body.pos()).multiply(1.0, 0.0, 1.0));
         return false;
      }

      @Nullable
      @Override
      protected Action followUp() {
         this.body.drive(Vec3.ZERO);
         return super.followUp();
      }

      @Override
      protected boolean attacks() {
         return false;
      }

      @Override
      protected void end(boolean interrupted) {
         if (interrupted && this.scored && this.phase() == Action.Phase.WINDUP) {
            this.body.cancelCast();
         }
      }
   }

   private static final class Call extends Action {
      Call(KitBrain brain, FighterDef.Option option) {
         super(brain, option);
      }

      @Override
      protected void launch() {
         this.brain.call(this.option.num("range", 20.0));
      }
   }

   private static final class Close extends Action {
      private boolean reached;

      Close(KitBrain brain, FighterDef.Option option) {
         super(brain, option);
      }

      @Override
      protected boolean active(int t) {
         boolean trackLive = this.option.num("track", 0.0) > 0.0 || this.brain.humanoid();
         Vec3 base = trackLive ? this.brain.trackPos() : this.brain.seen().pos();
         Vec3 vel = trackLive ? this.brain.trackVelocity() : this.brain.seen().velocity();
         Vec3 lead = vel.multiply(1.0, 0.0, 1.0).scale(this.option.num("ahead", 0.0));
         if (trackLive && lead.lengthSqr() > 9.0) {
            lead = lead.normalize().scale(3.0);
         }

         Vec3 to = base.add(lead);
         double stop = this.option.num("stop", 1.8);
         this.reached = FootworkRules.distance(this.body.pos(), to) <= stop || trackLive && FootworkRules.distance(this.body.pos(), base) <= stop;
         if (!this.reached) {
            Vec3 target = this.brain.groupSize() >= 2 ? this.brain.flankApproach(to, 38.0) : to;
            double off = Math.toRadians(this.option.num("weave", 0.0) * (t / 8 % 2 == 0 ? 1 : -1));
            this.body
               .moveTo(
                  this.brain.arenaDestination(this.body.pos().add(target.subtract(this.body.pos()).yRot((float)off))),
                  this.option.num("speed", 5.0) * this.brain.speedFactor()
               );
         }

         return this.reached;
      }

      @Nullable
      @Override
      protected Action followUp() {
         return this.brain.chain(this, this.reached ? "onHit" : "onMiss", this.reached ? this.option.onHit() : this.option.onMiss());
      }

      @Override
      protected boolean attacks() {
         return false;
      }

      @Override
      protected boolean canCounterInterrupt() {
         return true;
      }
   }

   private static final class Guard extends Action {
      private int from;

      Guard(KitBrain brain, FighterDef.Option option) {
         super(brain, option);
      }

      @Override
      protected void launch() {
         this.from = this.brain.blows();
         if (this.option.kind().equals("guard")) {
            this.body.guard(this.active);
         } else {
            this.body.parry(this.active);
         }
      }

      @Override
      protected boolean active(int t) {
         this.body.halt();
         this.faceTarget();
         int blows = this.brain.blows() - this.from;
         this.landed |= blows > 0;
         return blows >= this.option.num("blows", this.option.kind().equals("counter") ? 1.0 : 99.0);
      }

      @Override
      protected void end(boolean interrupted) {
         this.body.guard(0);
         this.body.parry(0);
      }
   }

   private static final class Hop extends Action {
      private final Vec3 step;

      private Hop(KitBrain brain, FighterDef.Option option, Vec3 step) {
         super(brain, option);
         this.step = step;
      }

      @Nullable
      static Motors.Hop of(KitBrain brain, FighterDef.Option option) {
         Vec3 pos = brain.body.pos();
         Vec3 back = FootworkRules.flat(pos.subtract(brain.seen().pos()));
         Vec3 left = new Vec3(-back.z, 0.0, back.x);
         int first = brain.arena.random().nextBoolean() ? 1 : -1;
         String blocks = option.text("to", "side");

         Vec3[] ways = switch (blocks) {
            case "back" -> new Vec3[]{back, left.scale(first), left.scale(-first)};
            case "left" -> new Vec3[]{left};
            case "right" -> new Vec3[]{left.scale(-1.0)};
            default -> new Vec3[]{left.scale(first), left.scale(-first)};
         };
         double blocks = option.num("blocks", 2.6);

         for (Vec3 way : ways) {
            Vec3 requested = pos.add(way.scale(blocks));
            Vec3 end = brain.arenaDestination(requested);
            if (brain.arena.safe(brain.body, pos.lerp(end, 0.5))
               && brain.arena.safe(brain.body, end)
               && (option.text("spell", "").isEmpty() || !(end.distanceToSqr(requested) > 0.01))) {
               Vec3 step = end == requested ? way.scale(blocks / Math.max(1, option.active())) : end.subtract(pos).scale(1.0 / Math.max(1, option.active()));
               return new Motors.Hop(brain, option, step);
            }
         }

         return null;
      }

      @Override
      protected boolean begin() {
         String spell = this.option.text("spell", "");
         if (spell.isEmpty()) {
            return true;
         } else {
            Vec3 face = this.body.eye().subtract(this.step.normalize().scale(6.0));
            return this.body.startCast(spell, () -> face);
         }
      }

      private boolean nativeStep() {
         return this.body.playsAuthoritativeCasts() && !this.option.text("spell", "").isEmpty();
      }

      @Override
      protected void launch() {
         if (!this.nativeStep()) {
            this.body.jump(this.option.num("up", 0.22));
         }
      }

      @Override
      protected boolean active(int t) {
         this.body.halt();
         if (!this.nativeStep()) {
            this.body.drive(this.step);
         }

         return false;
      }
   }

   @FunctionalInterface
   public interface Motor {
      @Nullable
      Action start(KitBrain var1, FighterDef.Option var2);
   }

   private static final class Rescue extends Action {
      private final FightBody friend;
      private final int hit;
      private int swing = -1;

      private Rescue(KitBrain brain, FighterDef.Option option, FightBody friend, int hit) {
         super(brain, option);
         this.friend = friend;
         this.hit = hit;
      }

      @Nullable
      static Action of(KitBrain brain, FighterDef.Option option) {
         CloverComboDef combo = CloverComboDef.get(option.combo());
         double range = option.num("range", 14.0);
         FightBody friend = brain.nearest(range, b -> b.bound() && brain.friend(b));
         if (friend == null && binds(brain)) {
            friend = brain.nearest(range, b -> b.kit().equals(option.text("ward", "")) && brain.friend(b));
         }

         return friend != null && combo != null ? new Motors.Rescue(brain, option, friend, combo.steps().getFirst().hits()[0]) : null;
      }

      private static boolean binds(KitBrain brain) {
         return CombatTable.get().moves().getOrDefault(brain.seen().castMove(), List.of()).stream().anyMatch(s -> s.kind().equals("bind"));
      }

      @Override
      protected boolean active(int t) {
         if (this.swing >= 0) {
            this.body.halt();
            if (t == this.swing + this.hit) {
               this.body.free(this.friend);
            }

            return t > this.swing + this.hit + 6;
         } else if (!this.friend.bound() && !binds(this.brain)) {
            return true;
         } else if (FootworkRules.distance(this.body.pos(), this.friend.pos()) > 1.9) {
            this.body.moveTo(this.friend.pos(), this.option.num("speed", 5.6));
            return false;
         } else {
            this.body.halt();
            this.body.face(FootworkRules.yaw(this.body.pos(), this.friend.pos()), 30.0);
            if (this.friend.bound()) {
               this.swing = t;
               this.body.playCombo(this.option.combo(), 0);
            }

            return false;
         }
      }

      @Override
      protected void end(boolean interrupted) {
         if (interrupted) {
            this.body.stopCombo();
         }
      }
   }

   private static final class Run extends Action {
      Run(KitBrain brain, FighterDef.Option option) {
         super(brain, option);
      }

      @Override
      protected boolean active(int t) {
         double speed = this.option.num("speed", 5.0) * this.brain.speedFactor();
         if (!this.option.kind().equals("feint") || !(t < this.option.num("in", 8.0))) {
            this.brain.retreat(4.0, speed);
         } else if (FootworkRules.distance(this.body.pos(), this.brain.seen().pos()) > this.option.num("stop", 2.6)) {
            this.body.moveTo(this.brain.seen().pos(), speed);
         } else {
            this.body.halt();
         }

         return false;
      }
   }

   private static final class Ward extends Action {
      private final FightBody on;

      private Ward(KitBrain brain, FighterDef.Option option, FightBody on) {
         super(brain, option);
         this.on = on;
      }

      @Nullable
      static Motors.Ward of(KitBrain brain, FighterDef.Option option) {
         String at = option.text("at", "self");
         FightBody ally = at.equals("self") ? null : brain.wardAlly(option.max());
         FightBody on = (FightBody)(ally != null ? ally : (at.equals("ally") ? null : brain.body));
         return on != null && !on.warded() ? new Motors.Ward(brain, option, on) : null;
      }

      @Override
      protected boolean begin() {
         if (!this.option.move().isEmpty()) {
            if (this.option.move().equals("bandit_rock_wall")) {
               Vec3 face = this.brain.trackPos();
               return this.body.startCast(this.option.move(), () -> face);
            }

            this.body.startCast(this.option.move(), () -> this.on.pos().add(0.0, 1.0, 0.0));
         }

         return true;
      }

      @Override
      protected void launch() {
         if (this.on.alive() && (!this.body.playsAuthoritativeCasts() || !this.option.move().equals("bandit_rock_wall"))) {
            this.body
               .ward(
                  this.on,
                  new WardRules.Ward(
                     this.body.id(),
                     this.option.num("absorb", 999.0),
                     (int)this.option.num("blows", 1.0),
                     this.brain.arena.now() + (int)this.option.num("ticks", 100.0),
                     (int)this.option.num("stagger", 0.0),
                     this.option.text("burst", ""),
                     this.option.move()
                  )
               );
         }
      }

      @Override
      protected boolean attacks() {
         return false;
      }
   }
}
