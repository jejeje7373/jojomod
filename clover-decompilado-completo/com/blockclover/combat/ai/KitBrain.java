package com.blockclover.combat.ai;

import com.blockclover.combat.CombatTable;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.Strike;
import com.blockclover.scaling.GroupScaling;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class KitBrain {
   private static final int PLAN_EVERY = 3;
   private static final int LOST = 15;
   private static final int HISTORY = 40;
   private static final int SHEATHE = 100;
   private static final int DISENGAGE_TICKS = 100;
   private static final int DISENGAGE_HEAL_DELAY = 40;
   private static final double BAND_EDGE = 0.4;
   private static final double ENGAGED_LEASH_EXTRA = 24.0;
   private static final double ENGAGED_REACH = 20.0;
   private static final double ACTIVE_FIGHT_REACH = 16.0;
   final FighterBody body;
   final FightArena arena;
   private final CombatTable.Kit kit;
   private final int level;
   private final CombatTable.Level row;
   @Nullable
   private final UUID owner;
   private Vec3 home;
   private final int salt;
   private FighterDef def;
   private Decider decider;
   private KitBrain.State state = KitBrain.State.IDLE;
   @Nullable
   private FightBody target;
   @Nullable
   private Snapshot seen;
   @Nullable
   private FightMemory.Track track;
   @Nullable
   private Action action;
   @Nullable
   private FighterDef.Band band;
   @Nullable
   private Vec3 stroll;
   @Nullable
   private UUID hurtBy;
   private final Set<String> phases = new LinkedHashSet<>();
   private String phaseMode = "";
   private final ArrayDeque<Decider.Why> history = new ArrayDeque<>();
   private String group = "";
   private String explicitGroup = "";
   private String intro = "";
   private String role = "";
   private boolean visible;
   private boolean shielded;
   private boolean relentlessPursuit;
   private boolean wasCloseRange;
   private double pursuitLeash;
   private int spin;
   private int attacks;
   private int blows;
   private int shieldBlocks;
   private int interruptedCasts;
   private long lastCastInterrupt;
   private long lastSeen;
   private long noticed;
   private long lastAttack;
   private long lastHit;
   private long lastMiss;
   private long nextPlan;
   private long calmFrom;
   private long hurtAt = -4611686018427387904L;
   private GroupScaling.Scale scaling = GroupScaling.SOLO;
   private Set<UUID> scaledPlayers = Set.of();
   private final Map<UUID, Long> lastPursued = new HashMap<>();
   @Nullable
   private Vec3 surroundExit;
   private long engagePaceUntil = Long.MIN_VALUE;
   private long campFrom = Long.MIN_VALUE;
   private long attackFreeAt = Long.MIN_VALUE;
   private long quietUntil = Long.MIN_VALUE;
   private int quietPending;
   private String pendingPhaseCast = "";
   private String afterQuiet = "";
   private long phaseCastRetryAt;
   private long punishEnds;
   private int releasedTrialPhases;
   @Nullable
   private KnightTrialRecovery.Guard trialGuard;
   private long nextGuardFlash;
   private final Set<UUID> punishClaims = new LinkedHashSet<>();

   void bigSpellRecovered(String move, int recovery) {
      if (recovery > 0 && KnightTrialRecovery.knight(this.def.id()) && KnightTrialRecovery.opens(move)) {
         this.punishEnds = this.arena.now() + recovery;
         this.punishClaims.clear();
      }
   }

   public long punishUntil() {
      return this.arena.now() < this.punishEnds ? this.punishEnds : 0L;
   }

   public boolean claimPunish(UUID participant) {
      return this.punishUntil() != 0L && this.punishClaims.add(participant);
   }

   public KitBrain(KitBrain.Setup setup) {
      this.body = setup.body();
      this.arena = setup.arena();
      this.calmFrom = this.arena.now();
      this.def = setup.def();
      if (KnightTrialRecovery.knight(this.def.id())) {
         this.trialGuard = new KnightTrialRecovery.Guard();
      }

      this.decider = new Decider(this.def);
      this.kit = setup.kit();
      this.level = setup.level();
      this.row = this.kit.at(this.level);
      this.owner = setup.owner();
      this.home = setup.home();
      this.salt = Math.floorMod(this.body.id().hashCode(), 10);
      this.spin = (this.salt & 1) == 0 ? 1 : -1;
   }

   public void groupScaling(GroupScaling.Scale scale, Set<UUID> players, @Nullable Vec3 exit) {
      this.scaling = scale;
      this.decider.pace(scale.pace());
      if (players != this.scaledPlayers && !this.lastPursued.isEmpty()) {
         this.lastPursued.keySet().retainAll(players);
      }

      this.scaledPlayers = players;
      this.surroundExit = exit;
   }

   public void role(String name) {
      this.role = name;
      this.band = null;
   }

   public String role() {
      return this.role;
   }

   public void setGroup(@Nullable String groupId) {
      String next = groupId == null ? "" : groupId.trim();
      if (!this.explicitGroup.equals(next)) {
         String oldGroup = this.group;
         this.explicitGroup = next;
         if (this.target != null) {
            if (!oldGroup.isEmpty() && !this.stillTelling()) {
               this.arena.memory().group(oldGroup).leave(this.body.id());
            }

            this.group = this.groupKey(this.target);
         }
      }
   }

   public String groupId() {
      return this.explicitGroup;
   }

   private String groupKey(FightBody foe) {
      return !this.explicitGroup.isEmpty() ? this.side() + ":g:" + this.explicitGroup : this.side() + ":" + (this.owner != null ? this.owner : foe.id());
   }

   int groupSize() {
      return this.group.isEmpty() ? 1 : this.arena.memory().group(this.group).size();
   }

   Vec3 flankApproach(Vec3 targetPos, double flankDeg) {
      if (this.humanoid() && !this.group.isEmpty()) {
         GroupTokens g = this.arena.memory().group(this.group);
         if (g.size() < 2) {
            return targetPos;
         } else {
            int side = (g.index(this.body.id()) & 1) == 0 ? 1 : -1;
            Vec3 wanted = FootworkRules.flankApproach(targetPos, this.body.pos(), g.others(this.body.id()), side, flankDeg);
            Vec3 clamped = this.arenaDestination(wanted);
            return this.arena.safe(this.body, this.step(clamped)) ? clamped : this.arenaDestination(targetPos);
         }
      } else {
         return targetPos;
      }
   }

   public String option() {
      return this.action == null ? "" : this.action.option.id();
   }

   @Nullable
   public FighterDef.Option currentOptionDef() {
      return this.action == null ? null : this.action.option;
   }

   @Nullable
   public Action.Phase actionPhase() {
      return this.action == null ? null : this.action.phase();
   }

   public int windup() {
      return this.action == null ? 0 : this.action.windupTicks();
   }

   @Nullable
   PhaseRules.Shown shownPhase() {
      return this.def.phases().isEmpty() ? null : PhaseRules.shown(this.def, this.phases);
   }

   public double poise() {
      double poise = this.kit.num("poise", 0.0);

      for (FighterDef.Phase p : this.def.phases()) {
         poise = this.phases.contains(p.name()) && p.poise() > 0.0 ? p.poise() : poise;
      }

      return poise;
   }

   private List<FighterDef.Band> bands() {
      FighterDef.Role r = this.def.role(this.role);
      return r != null && !r.bands().isEmpty() ? r.bands() : this.def.bands();
   }

   private FighterDef.Focus focus() {
      FighterDef.Role r = this.def.role(this.role);
      return r != null && r.focus() != null ? r.focus() : this.def.focus();
   }

   public void blocked() {
      if (!this.body.frozen()) {
         FighterDef.Option held = this.held(null);
         if (held != null && ++this.shieldBlocks >= held.num("blows", 99.0)) {
            this.shieldBlocks = 0;
            Action next = this.seen != null && this.action == null ? this.chain(held.id(), "onHit", held.onHit()) : null;
            if (next != null && (next.option.token() == FighterDef.Token.NONE || this.take(next.option, this.arena.now()))) {
               this.lowerShield();
               this.action = next;
            }
         }
      }
   }

   public void wardBroken(String burst) {
      if (!this.body.frozen() && this.def.option(burst) != null) {
         this.abort();
         this.intro = burst;
         this.nextPlan = this.arena.now();
      }
   }

   @Nullable
   FightBody wardAlly(double range) {
      FightBody best = null;

      for (FightBody b : this.arena.memory().group(this.group).bodies(this.body.id())) {
         if (!b.warded()
            && FootworkRules.distance(b.pos(), this.body.pos()) <= range
            && this.seen != null
            && (best == null || b.pos().distanceToSqr(this.seen.pos()) < best.pos().distanceToSqr(this.seen.pos()))) {
            best = b;
         }
      }

      return best;
   }

   public void reload(FighterDef edited) {
      this.abort();
      this.def = edited;
      this.decider = new Decider(edited);
      this.band = null;
      this.resetPhases();
      this.dropPhaseMode();
   }

   Snapshot seen() {
      return this.seen;
   }

   boolean humanoid() {
      return (
            this.def.clips() == null
               || this.def.id().equals("vault_rune_husk")
               || this.def.id().equals("vault_inkbound_scribe")
               || this.def.id().equals("vault_chain_warden")
               || this.def.id().equals("vault_mana_moth")
               || this.def.id().equals("kiln_golem")
               || this.def.id().equals("cinder_moth")
               || this.def.id().equals("kiln_mother")
               || this.def.id().equals("toll_sentinel")
               || this.def.id().equals("echo_bat")
               || this.def.id().equals("bell_colossus")
         )
         && !this.def.id().equals("chain_bandit");
   }

   int level() {
      return this.level;
   }

   private boolean hasRangedCast() {
      for (FighterDef.Option o : this.def.options()) {
         if (o.kind().equals("cast") && o.max() >= 6.0) {
            return true;
         }
      }

      return false;
   }

   float meleeLockYaw() {
      Vec3 aim = this.visible && this.target != null ? this.target.pos() : this.trackPos();
      return FootworkRules.distance(this.body.pos(), aim) < 0.001 ? this.body.yaw() : FootworkRules.yaw(this.body.pos(), aim);
   }

   Vec3 trackPos() {
      if (this.visible && this.track != null) {
         long lag = this.humanoid() ? 1L : 2L;
         Snapshot fresh = this.track.seen.at(Math.min(Math.max(this.noticed, this.arena.now() - lag), this.lastSeen));
         if (fresh != null) {
            return fresh.pos();
         }
      }

      return this.seen != null ? this.seen.pos() : this.body.pos();
   }

   Vec3 trackVelocity() {
      if (this.visible && this.track != null) {
         long tNow = Math.min(this.lastSeen, this.arena.now());
         Snapshot s1 = this.track.seen.at(Math.max(this.noticed, tNow - 1L));
         Snapshot s2 = this.track.seen.at(Math.max(this.noticed, tNow - 2L));
         Snapshot s3 = this.track.seen.at(Math.max(this.noticed, tNow - 3L));
         if (s1 != null && s2 != null && s3 != null) {
            return s1.velocity().scale(0.55).add(s2.velocity().scale(0.3)).add(s3.velocity().scale(0.15));
         }

         if (s1 != null) {
            return s1.velocity();
         }
      }

      return this.seen != null ? this.seen.velocity() : Vec3.ZERO;
   }

   double walkSpeed() {
      return this.def.speed("walk", 3.4) * this.speedFactor();
   }

   double runSpeed() {
      return this.def.speed("run", 5.4) * this.speedFactor();
   }

   void flowStep(double pace, double turnDeg) {
      if (this.seen != null && !this.body.stunned() && !this.body.bound() && !this.body.staggered()) {
         this.carry(this.situation(this.arena.now()), pace, turnDeg, true);
      } else {
         this.body.halt();
      }
   }

   void recoveryFlow(double pace, double turnDeg) {
      if (this.punishUntil() == 0L && this.seen != null && !this.body.stunned() && !this.body.bound() && !this.body.staggered()) {
         this.carry(this.situation(this.arena.now()), pace, turnDeg, false);
      } else {
         this.body.halt();
      }
   }

   public void enablePursuit(double chaseRadius) {
      this.relentlessPursuit = true;
      this.pursuitLeash = Math.max(chaseRadius, this.def.home().leash());
   }

   public void disablePursuit() {
      this.relentlessPursuit = false;
      this.pursuitLeash = 0.0;
   }

   public void setHome(Vec3 pos) {
      this.home = pos;
      this.stroll = null;
   }

   public Vec3 home() {
      return this.home;
   }

   int leash() {
      return (int)this.def.home().leash();
   }

   public void pursue(FightBody foe, double chaseRadius) {
      this.enablePursuit(chaseRadius);
      this.engage(foe);
   }

   public boolean pursuing() {
      return this.relentlessPursuit;
   }

   public void engage(FightBody foe) {
      if (foe.alive() && this.arena.canHarm(this.body, foe)) {
         long now = this.arena.now();
         boolean joined = this.target == null;
         if (this.target == null || !this.target.id().equals(foe.id())) {
            this.forget();
            this.target = foe;
            this.group = this.groupKey(foe);
            this.lastSeen = this.noticed = now;
            this.visible = true;
            this.lastAttack = now - 40L;
            this.lastHit = this.lastMiss = -4611686018427387904L;
            this.attacks = 0;
            this.nextPlan = now;
            if (joined) {
               this.call(this.def.group().call());
            }
         }
      }
   }

   int blows() {
      return this.blows;
   }

   boolean friend(FightBody b) {
      return b.id().equals(this.owner) || !b.kit().isEmpty() && !this.arena.canHarm(this.body, b);
   }

   @Nullable
   FightBody nearest(double range, Predicate<FightBody> which) {
      FightBody best = null;

      for (FightBody b : this.arena.near(this.body.pos(), range)) {
         if (!b.id().equals(this.body.id())
            && which.test(b)
            && (best == null || b.pos().distanceToSqr(this.body.pos()) < best.pos().distanceToSqr(this.body.pos()))) {
            best = b;
         }
      }

      return best;
   }

   double gaussian() {
      return this.arena.random().nextGaussian();
   }

   double error(FighterDef.Option o) {
      if (this.humanoid()) {
         double base = o.error().at(this.level, AimRules.humanoidError(this.level, 1.0));
         return Math.max(0.75, base * this.arena.difficultyScale());
      } else {
         return o.error().at(this.level, AimRules.error(this.level));
      }
   }

   Vec3 lead(FighterDef.Option o, Vec3 from, Vec3 at, double speed) {
      return this.humanoid()
         ? this.lead(o, from, at, speed, 0.0)
         : AimRules.lead(from, at, this.seen.velocity(), speed, o.lead().at(this.level, AimRules.maxLead(this.level)));
   }

   Vec3 lead(FighterDef.Option o, Vec3 from, Vec3 at, double speed, double extraTicks) {
      double maxLead = o.lead().at(this.level, AimRules.maxLead(this.level) + (this.humanoid() ? 3.0 : 0.0));
      Vec3 vel = this.humanoid() ? this.trackVelocity() : this.seen.velocity();
      return AimRules.lead(from, at, vel, speed, extraTicks, maxLead);
   }

   Vec3 aim(FighterDef.Option o, Vec3 from, Vec3 at, double speed) {
      return AimRules.off(from, this.lead(o, from, at, speed), this.gaussian() * this.error(o), 0.0);
   }

   int windupVariant(FighterDef.Option o) {
      List<Integer> variants = o.windups();
      if (o.flag("feint")) {
         this.decider.lastFeint = this.arena.now();
      }

      if (variants.isEmpty()) {
         return o.windup();
      } else {
         int pick = variants.get(this.arena.random().nextInt(variants.size()));
         int least = Collections.min(variants);
         int gap = this.def.patience().feintGap();
         if (gap > 0 && pick > least) {
            if (this.arena.now() - this.decider.lastFeint < gap) {
               return least;
            }

            this.decider.lastFeint = this.arena.now();
         }

         return pick;
      }
   }

   public boolean invulnerable() {
      float floor = this.trialPhaseFloor();
      return floor > 0.0F && (float)this.body.health() <= floor
         || this.action != null && this.action.option.flag("invulnerable") && !(this.action instanceof CastAction cast && !cast.accepted());
   }

   private float trialPhaseFloor() {
      return KnightTrialRecovery.knight(this.def.id()) && this.releasedTrialPhases < this.def.phases().size()
         ? (float)(this.body.maxHealth() * this.def.phases().get(this.releasedTrialPhases).below())
         : 0.0F;
   }

   public float limitTrialDamage(float amount) {
      float floor = this.trialPhaseFloor();
      return floor == 0.0F ? amount : Math.min(amount, Math.max(0.0F, (float)this.body.health() - floor));
   }

   public float trialHitDamage(float amount, boolean melee) {
      if (this.trialGuard == null) {
         return amount;
      } else if (this.punishUntil() != 0L) {
         return (float)KnightTrialRecovery.damage(amount, melee);
      } else {
         return melee ? this.trialGuard.damage(amount, this.arena.now(), this.scaling.health()) : amount;
      }
   }

   public void trialMeleeLanded(float amount) {
      if (this.trialGuard != null && this.punishUntil() == 0L) {
         long now = this.arena.now();
         if (now >= this.nextGuardFlash && this.trialGuard.damage(amount, now, this.scaling.health()) < amount - 0.001) {
            this.nextGuardFlash = now + 5L;
            this.body.lightGuardContact();
         }

         this.trialGuard.landed(amount, now, this.scaling.health());
      }
   }

   private int[] attackGap() {
      int lo = this.def.patience().gapMin();
      int hi = this.def.patience().gapMax();

      for (FighterDef.Phase p : this.def.phases()) {
         if (this.phases.contains(p.name()) && p.gapMax() > 0) {
            lo = p.gapMin();
            hi = p.gapMax();
         }
      }

      return new int[]{lo, Math.max(lo, hi)};
   }

   public double phaseDamage() {
      double damage = 1.0;

      for (FighterDef.Phase phase : this.def.phases()) {
         if (this.phases.contains(phase.name())) {
            damage = phase.outgoingDamage();
         }
      }

      return damage;
   }

   double windupFactor() {
      double k = 1.0;

      for (FighterDef.Phase p : this.def.phases()) {
         k *= this.phases.contains(p.name()) ? p.windup() : 1.0;
      }

      return k;
   }

   double speedFactor() {
      double k = 1.0;

      for (FighterDef.Phase p : this.def.phases()) {
         k *= this.phases.contains(p.name()) ? p.speed() : 1.0;
      }

      return k;
   }

   List<FightBody> withinReach(Vec3 point, double radius) {
      List<FightBody> near = this.arena.near(point, radius);
      if (this.target != null && !(this.target.pos().distanceToSqr(point) > radius * radius) && !near.stream().anyMatch(b -> b.id().equals(this.target.id()))) {
         List<FightBody> withTarget = new ArrayList<>(near);
         withTarget.add(this.target);
         return withTarget;
      } else {
         return near;
      }
   }

   boolean hit(FightBody victim, FighterDef.Option o) {
      return this.hit(victim, o, -1, false);
   }

   boolean hit(FightBody victim, FighterDef.Option o, int contact, boolean last) {
      if (this.def.group().waitOnBind() && victim.bound()) {
         return false;
      } else {
         FightBody ward = this.arena.ward(this.body);
         if (ward == null || !victim.id().equals(ward.id()) || this.target != null && this.target.id().equals(ward.id())) {
            boolean landed = !victim.id().equals(this.body.id())
               && this.arena.canHarm(this.body, victim)
               && this.arena.sees(this.body, victim)
               && HitFeelKey.next(o.combo().isEmpty() ? o.id() : o.combo(), contact, last)
               && this.body
                  .strike(
                     victim,
                     new Strike(
                        (float)(this.row.damage() * o.damage()),
                        o.stun(),
                        o.knockback(),
                        Strike.Kind.HAND,
                        o.lift(),
                        null,
                        o.num("poise", -1.0),
                        o.flag("breaksGuard")
                     )
                  );
            if (landed) {
               this.lastHit = this.arena.now();
               if (o.knockback() >= 0.5) {
                  this.arena.memory().group(this.group).knocked(this.arena.now());
               }
            }

            return landed;
         } else {
            return false;
         }
      }
   }

   void call(double range) {
      if (this.target != null) {
         this.arena.memory().call(this.side(), this.target.id(), this.body.pos(), range, this.arena.now());
      }
   }

   void circle(double radius, double speed, boolean strafe) {
      Vec3 at = this.arenaDestination(FootworkRules.circle(this.seen.pos(), this.body.pos(), this.others(), radius, this.spin * 0.5));
      if (!this.arena.safe(this.body, this.step(at))) {
         this.spin = -this.spin;
         at = this.arenaDestination(FootworkRules.circle(this.seen.pos(), this.body.pos(), this.others(), radius, this.spin * 0.5));
         if (!this.arena.safe(this.body, this.step(at))) {
            this.stand();
            return;
         }
      }

      this.go(at, speed, strafe);
   }

   void retreat(double blocks, double speed) {
      Vec3 at = this.arenaDestination(FootworkRules.away(this.body.pos(), this.seen.pos(), blocks));
      if (this.arena.safe(this.body, this.step(at))) {
         this.body.moveTo(at, speed);
      } else {
         this.circle(Math.max(3.0, FootworkRules.distance(this.body.pos(), this.seen.pos())), speed, false);
      }
   }

   private List<Vec3> others() {
      List<Vec3> others = this.arena.memory().group(this.group).others(this.body.id());
      FightBody leader = this.leader();
      if (leader != null) {
         others.add(leader.pos());
      }

      return others;
   }

   @Nullable
   private FightBody leader() {
      FightBody b = this.def.home().follow() > 0.0 && this.owner != null ? this.arena.find(this.owner) : null;
      return b != null && b.alive() ? b : null;
   }

   private Vec3 step(Vec3 to) {
      return this.body.pos().add(FootworkRules.flat(to.subtract(this.body.pos())).scale(1.5));
   }

   Vec3 arenaDestination(Vec3 wanted) {
      double radius = this.def.home().footworkRadius().at(this.level, this.def.home().contestRadius() > 0.0 ? this.def.home().leash() - 4.0 : 0.0);
      if (radius <= 0.0) {
         return wanted;
      } else {
         Vec3 self = this.body.pos();
         double here = FootworkRules.distance(this.home, self);
         double there = FootworkRules.distance(this.home, wanted);
         double stride = Math.min(4.0, FootworkRules.distance(self, wanted));
         if (!(there <= radius) && !(there <= here - stride * 0.4)) {
            if (here < radius - 4.0) {
               Vec3 radial = FootworkRules.flat(wanted.subtract(this.home)).scale(radius);
               return new Vec3(this.home.x + radial.x, wanted.y, this.home.z + radial.z);
            } else {
               Vec3 inward = FootworkRules.flat(this.home.subtract(self));
               Vec3 tangent = new Vec3(-inward.z, 0.0, inward.x);
               double bias = wanted.subtract(self).dot(tangent);
               int side = Math.abs(bias) > 0.1 ? (bias > 0.0 ? 1 : -1) : this.spin;
               Vec3 mid = self.add(inward.scale(stride * 0.6));
               Vec3 along = tangent.scale(stride * 0.8 * side);

               for (Vec3 candidate : new Vec3[]{mid.add(along), mid.subtract(along)}) {
                  if (this.arena.safe(this.body, this.step(candidate)) && this.arena.safe(this.body, candidate)) {
                     return candidate;
                  }
               }

               return self.add(inward.scale(stride));
            }
         } else {
            return wanted;
         }
      }
   }

   private void stand() {
      this.stand(14.0);
   }

   private void stand(double turnDeg) {
      this.body.halt();
      this.body.face(FootworkRules.yaw(this.body.pos(), this.trackPos()), turnDeg);
   }

   @Nullable
   Action chain(Action from, String link, List<FighterDef.Chain> chain) {
      return this.chain(from.option.id(), link, chain);
   }

   @Nullable
   private Action chain(String from, String link, List<FighterDef.Chain> chain) {
      for (FighterDef.Chain c : chain) {
         FighterDef.Option o = this.def.option(c.option());
         Situation s = this.situation(this.arena.now());
         if (o != null && (!(c.chance() < 1.0) || !(this.arena.random().nextDouble() >= c.chance()))) {
            String failed = this.decider.blocked(o, s);
            Action next = failed == null ? Motors.start(this, o) : null;
            if (next != null) {
               this.say(
                  new Decider.Why(
                     s.now(), o.id(), "chain: " + link + " of " + from + (c.chance() < 1.0 ? " (%.0f%%)".formatted(c.chance() * 100.0) : ""), List.of()
                  )
               );
               return next.after(c.delay());
            }
         }
      }

      return null;
   }

   void follow(Action done, Action next) {
      this.score(done);
      this.decider.done(done.option, this.arena.now());
      this.action = next;
   }

   public void tick() {
      long now = this.arena.now();
      if (!this.body.alive() || this.body.yielded()) {
         this.forget();
         this.sheathe();
         this.body.halt();
      } else if (!this.body.frozen()) {
         if (this.body.stunned() || this.body.bound() || this.body.staggered()) {
            if (this.action instanceof CastAction cast
               && cast.windingUpCast()
               && this.target != null
               && this.target.id().equals(this.hurtBy)
               && now - this.hurtAt <= 2L) {
               this.interruptedCasts = now - this.lastCastInterrupt <= 120L ? this.interruptedCasts + 1 : 1;
               this.lastCastInterrupt = now;
            }

            this.abort();
            this.lowerShield();
            if (this.target != null && this.stillTelling()) {
               this.arena.memory().group(this.group).beat(this.body, now, true);
            }

            FighterDef.Option out = this.def.option(this.def.breakout());
            if (this.punishUntil() != 0L || !this.body.stunned() || !this.body.breakoutDue() || this.seen == null) {
               return;
            }

            this.body.breakout();
            if (out != null) {
               this.body.face(FootworkRules.yaw(this.body.pos(), this.seen.pos()), 180.0);
               this.begin(Motors.start(this, out), new Decider.Why(now, out.id(), "breakout", List.of()));
            }
         }

         if (this.action == null && this.punishUntil() != 0L) {
            this.body.halt();
         } else {
            this.watch(now);
            if (this.seen != null) {
               boolean off = FootworkRules.distance(this.body.pos(), this.seen.pos()) >= 8.0 || this.seen.cast() != Snapshot.Cast.NONE;
               this.campFrom = !off ? Long.MIN_VALUE : (this.campFrom == Long.MIN_VALUE ? now : this.campFrom);
            }

            if (this.target == null) {
               if (!this.group.isEmpty() && this.stillTelling()) {
                  this.arena.memory().group(this.group).beat(this.body, now, false);
               }

               this.calm(now);
            } else {
               GroupTokens g = this.arena.memory().group(this.group);
               g.beat(this.body, now, this.body.opening() || this.action != null && this.action.phase() == Action.Phase.RECOVERY);
               if (this.action == null && g.telling(this.body.id()) && !this.stillTelling()) {
                  g.release(this.body.id());
               }

               this.wearPhaseMode();
               boolean drawing = this.action == null && this.phaseMode.isEmpty() && !this.def.mode().isEmpty() && !this.body.held(this.def.mode());
               if (drawing) {
                  this.body.mode(this.def.mode(), true);
               } else if (this.seen != null && this.state == KitBrain.State.FIGHT) {
                  Snapshot spellView = this.visible && this.track != null ? this.track.seen.at(Math.min(now - 1L, this.lastSeen)) : null;
                  if (spellView == null) {
                     spellView = this.seen;
                  }

                  double liveDist = FootworkRules.distance(this.body.pos(), spellView.pos());
                  Vec3 flatToMe = FootworkRules.flat(this.body.pos().subtract(spellView.pos()));
                  double liveClosing = spellView.velocity().x * flatToMe.x + spellView.velocity().z * flatToMe.z;
                  boolean closeNow = liveDist <= 8.5;
                  boolean pressured = now - this.hurtAt <= 14L || liveDist <= 4.2 && liveClosing > 0.14;
                  boolean usesBaitCadence = !this.humanoid()
                     && (
                        this.def.option("feint") != null
                           || this.def.id().startsWith("hage_camp_")
                           || this.def.id().startsWith("road_mage_")
                           || this.def.id().equals("road_bandit")
                           || this.def.id().equals("road_hunter")
                     );
                  if (usesBaitCadence && closeNow && !this.wasCloseRange && !pressured && spellView.cast() == Snapshot.Cast.NONE && now - this.lastAttack > 30L
                     )
                   {
                     this.engagePaceUntil = now + 4L + this.arena.random().nextInt(9);
                  }

                  this.wasCloseRange = closeNow;
                  if (this.humanoid() || pressured && this.def.clips() == null) {
                     this.engagePaceUntil = Long.MIN_VALUE;
                     if (this.action == null && !this.body.opening()) {
                        this.nextPlan = now;
                     }
                  }

                  if (spellView.cast() != Snapshot.Cast.NONE
                     && this.punishUntil() == 0L
                     && (this.action == null && !this.body.opening() || this.action != null && this.action.canCounterInterrupt())) {
                     this.trySpellCounter(now, spellView);
                  }

                  if (this.action == null && !this.body.opening()) {
                     this.phase(now);
                     if (now >= this.nextPlan) {
                        this.nextPlan = now + (this.humanoid() ? 1 : 3);
                        this.plan(this.situation(now), now, now >= this.engagePaceUntil);
                     }
                  }
               }

               this.shield(now);
               if (this.action != null) {
                  Action running = this.action;
                  if (running.tick()) {
                     this.finish(running, now);
                  }
               } else if (this.seen == null) {
                  this.body.halt();
               } else if (this.state == KitBrain.State.SEARCH) {
                  this.body.moveTo(this.arenaDestination(this.seen.pos()), this.def.speed("run", 5.0));
               } else if (!this.body.opening() && !drawing) {
                  this.carry(this.situation(now));
               } else {
                  this.stand();
               }
            }
         }
      }
   }

   private void shield(long now) {
      FighterDef.Option held = this.action == null
            && this.seen != null
            && this.state == KitBrain.State.FIGHT
            && !this.body.opening()
            && this.held(null) != null
         ? this.held(this.situation(now))
         : null;
      if (held != null) {
         this.shielded = this.body.shield(held.num("arc", 50.0), held.num("block", 0.0), 2);
      } else {
         this.lowerShield();
      }
   }

   private void lowerShield() {
      if (this.shielded) {
         this.shielded = false;
         this.shieldBlocks = 0;
         this.body.shield(0.0, 0.0, 0);
      }
   }

   @Nullable
   private FighterDef.Option held(@Nullable Situation s) {
      for (FighterDef.Option o : this.def.options()) {
         if (o.held() && (s == null || this.decider.blocked(o, s) == null)) {
            return o;
         }
      }

      return null;
   }

   private void phase(long now) {
      if (this.intro.isEmpty() && this.pendingPhaseCast.isEmpty() && this.afterQuiet.isEmpty() && this.quietPending <= 0 && now >= this.quietUntil) {
         Situation s = null;

         for (FighterDef.Phase p : this.def.phases()) {
            boolean reached = KnightTrialRecovery.knight(this.def.id())
               ? (float)this.body.health() <= (float)(this.body.maxHealth() * p.below())
               : this.body.health() < this.body.maxHealth() * p.below();
            if (!this.phases.contains(p.name()) && reached) {
               if (!p.when().isEmpty()) {
                  if (s == null) {
                     s = this.situation(now);
                  }

                  Situation at = s;
                  if (!p.when().stream().allMatch(c -> c.holds(at))) {
                     continue;
                  }
               }

               this.phases.add(p.name());
               if (KnightTrialRecovery.knight(this.def.id())) {
                  this.body.restoreTrialPhaseResources(0.5, 0.35);
               }

               FighterDef.Option entry = this.def.option(p.intro());
               if (entry != null && entry.kind().equals("cast")) {
                  this.pendingPhaseCast = entry.id();
                  this.phaseCastRetryAt = now;
               } else {
                  this.intro = p.intro();
               }

               this.quietPending = p.quiet();
               FighterDef.Option follow = this.def.option(p.afterQuiet());
               this.afterQuiet = follow != null && follow.kind().equals("cast") ? follow.id() : "";
               if (!this.intro.isEmpty() || !this.pendingPhaseCast.isEmpty() || this.quietPending > 0) {
                  break;
               }
            }
         }
      }
   }

   private void plan(Situation s, long now, boolean allowAttack) {
      if (!this.pendingPhaseCast.isEmpty()) {
         FightBody.Cast previous = this.body.cast();
         if (now >= this.phaseCastRetryAt && (previous == null || previous.end() <= now)) {
            FighterDef.Option entry = this.def.option(this.pendingPhaseCast);
            if (entry != null) {
               this.begin(Motors.start(this, entry), new Decider.Why(now, entry.id(), "phase", List.of()));
            }

            this.phaseCastRetryAt = now + 4L;
         }
      } else {
         FighterDef.Option first = this.def.option(this.intro);
         this.intro = "";
         if (first == null || !this.begin(Motors.start(this, first), new Decider.Why(now, first.id(), "phase", List.of()))) {
            if (this.quietPending > 0) {
               this.quietUntil = now + this.quietPending;
               this.quietPending = 0;
               this.say(new Decider.Why(now, "", "quiet " + (this.quietUntil - now), List.of()));
            }

            if (now >= this.quietUntil) {
               if (!this.afterQuiet.isEmpty()) {
                  this.pendingPhaseCast = this.afterQuiet;
                  this.afterQuiet = "";
                  this.phaseCastRetryAt = now;
               } else {
                  Decider.Why why = this.decider.choose(s, this.arena.random()::nextDouble, ox -> this.take(ox, now), allowAttack && now >= this.attackFreeAt);
                  FighterDef.Option o = this.def.option(why.option());
                  if (o != null && !this.begin(Motors.start(this, o), why)) {
                     this.arena.memory().group(this.group).release(this.body.id());
                     this.decider.done(o, now);
                  } else if (o != null || !this.history.isEmpty() && this.history.getLast().option().isEmpty()) {
                     if (o == null) {
                        this.history.removeLast();
                        this.say(why);
                     }
                  } else {
                     this.say(why);
                  }
               }
            }
         }
      }
   }

   boolean mayTell(FighterDef.Option o) {
      return !tells(o) || this.arena.memory().group(this.group).takeTell(this.body.id(), this.def.group().tells());
   }

   private boolean stillTelling() {
      FightBody.Cast c = this.body.cast();
      return this.body.telling() || c != null && CombatTable.get().groundTells().contains(c.moveId());
   }

   static boolean tells(FighterDef.Option o) {
      return o.shape() != null && o.shape().show() || o.num("tell", 0.0) > 0.0 || !o.move().isEmpty() && CombatTable.get().groundTells().contains(o.move());
   }

   private boolean take(FighterDef.Option o, long now) {
      FightBody ward = this.arena.ward(this.body);
      boolean onWard = ward != null && this.target != null && ward.id().equals(this.target.id());
      return this.arena
         .memory()
         .group(this.group)
         .take(
            this.body.id(),
            now,
            o.token() == FighterDef.Token.TELL,
            this.def.group().attackers() + this.scaling.extraAttackers(),
            this.def.group().tells(),
            (int)Math.round(this.def.group().beat() / this.scaling.pace()),
            onWard,
            this.def.group().wardAttackers(),
            this.target == null ? null : this.target.id(),
            this.def.group().attackers()
         );
   }

   private boolean begin(@Nullable Action next, Decider.Why why) {
      if (next == null) {
         return false;
      } else {
         this.action = next;
         this.say(why);
         return true;
      }
   }

   private void say(Decider.Why why) {
      this.history.addLast(why);
      if (this.history.size() > 40) {
         this.history.removeFirst();
      }
   }

   private void trySpellCounter(long now, Snapshot spellView) {
      Situation s = null;

      for (FighterDef.Option o : this.def.options()) {
         boolean allowedKind = o.kind().equals("combo")
            || this.humanoid() && (o.kind().equals("sidestep") || o.kind().equals("guard") || o.kind().equals("retreat") || o.kind().equals("close"));
         if ((o.use() == FighterDef.Use.COUNTER || o.use() == FighterDef.Use.ESCAPE) && allowedKind) {
            boolean spellReact = o.when().stream().anyMatch(c -> c.is().equals("cast_at_me") || c.is().equals("target_casting"));
            if (spellReact) {
               if (s == null) {
                  s = this.situation(now, spellView);
               }

               if (this.decider.blocked(o, s) == null) {
                  double chance = o.num("chance", 1.0);
                  if (!(chance < 1.0) || !(this.arena.random().nextDouble() >= chance)) {
                     if (this.action != null) {
                        this.abort();
                     }

                     if (o.token() != FighterDef.Token.NONE && !this.take(o, now)) {
                        return;
                     } else {
                        this.body.face(FootworkRules.yaw(this.body.pos(), this.trackPos()), o.turn());
                        if (!this.begin(Motors.start(this, o), new Decider.Why(now, o.id(), "spell_counter", List.of()))) {
                           this.arena.memory().group(this.group).release(this.body.id());
                           this.decider.done(o, now);
                        }

                        return;
                     }
                  }

                  this.decider.rest(o, now);
               }
            }
         }
      }
   }

   private void carry(Situation s) {
      if (this.surroundExit != null && !this.body.opening() && !this.stillTelling()) {
         Vec3 to = this.arenaDestination(this.surroundExit);
         if (this.body.pos().distanceToSqr(to) > 0.25
            && this.arena.safe(this.body, this.step(to))
            && !this.arena.wall(this.body, this.body.eye(), to.add(0.0, 1.0, 0.0))) {
            this.go(to, this.walkSpeed(), true);
            return;
         }
      }

      this.carry(s, 1.0, 14.0, true);
   }

   private void carry(Situation s, double pace, double turnDeg, boolean allowApproach) {
      if (this.band == null || s.distance() < this.band.min() - 0.4 || s.distance() > this.band.max() + 0.4) {
         this.band = null;

         for (FighterDef.Band b : this.bands()) {
            if (this.band == null && s.distance() >= b.min() && s.distance() <= b.max()) {
               this.band = b;
            }
         }
      }

      if (this.band == null) {
         this.stand(turnDeg);
      } else {
         FighterDef.Option held = this.shielded ? this.held(null) : null;
         double speed = this.band.speed() * pace * this.speedFactor() * (held == null ? 1.0 : held.num("walk", 0.6));
         GroupTokens groupTokens = this.humanoid() && !this.group.isEmpty() ? this.arena.memory().group(this.group) : null;
         boolean inGroup = groupTokens != null && groupTokens.size() >= 2;
         FightBody partner = inGroup ? groupTokens.attacker(this.body.id()) : null;
         switch (this.band.stance()) {
            case HOLD:
               this.stand(turnDeg);
               break;
            case APPROACH:
               if (allowApproach) {
                  double runSpeed = speed;
                  Vec3 dest;
                  if (partner != null) {
                     double targetRadius = this.hasRangedCast()
                        ? Math.min(9.5, Math.max(5.5, s.distance() * 0.72))
                        : Math.max(2.4, Math.min(3.4, s.distance() * 0.6));
                     double deg = this.hasRangedCast() ? 70.0 : 95.0;
                     Vec3 pincer = this.arenaDestination(FootworkRules.pincer(this.trackPos(), partner.pos(), this.body.pos(), targetRadius, deg));
                     dest = this.arena.safe(this.body, this.step(pincer)) ? pincer : this.flankApproach(this.trackPos(), 46.0);
                     runSpeed = speed * 1.12;
                  } else if (inGroup) {
                     dest = this.flankApproach(this.trackPos(), 46.0);
                  } else {
                     dest = this.arenaDestination(this.humanoid() ? this.trackPos() : this.seen.pos());
                  }

                  this.go(dest, runSpeed, this.band.strafe() && runSpeed <= 3.2);
               } else {
                  this.stand(turnDeg);
               }
               break;
            case CIRCLE:
               if (partner != null && allowApproach) {
                  double targetRadius = this.hasRangedCast() ? Math.max(5.5, this.band.radius()) : Math.max(2.3, this.band.radius() * 0.85);
                  double deg = this.hasRangedCast() ? 72.0 : 105.0;
                  Vec3 pincer = this.arenaDestination(FootworkRules.pincer(this.trackPos(), partner.pos(), this.body.pos(), targetRadius, deg));
                  if (this.arena.safe(this.body, this.step(pincer))) {
                     double flankSpeed = speed * 1.1;
                     this.go(pincer, flankSpeed, this.band.strafe() && flankSpeed <= 3.2);
                     break;
                  }
               }

               this.circle(this.meleeSpacingRadius(this.band.radius(), s), speed, this.band.strafe());
               break;
            case KEEP_AWAY:
               Vec3 at = this.arenaDestination(FootworkRules.away(this.body.pos(), this.seen.pos(), 4.0));
               if (this.band.strafe() && this.arena.safe(this.body, this.step(at))) {
                  this.body.strafe(this.trackPos(), at, speed);
               } else {
                  this.retreat(4.0, speed);
               }
               break;
            case FLANK:
               if (partner != null && allowApproach) {
                  double targetRadius = Math.max(2.4, this.band.radius() * 0.8);
                  Vec3 pincer = this.arenaDestination(FootworkRules.pincer(this.trackPos(), partner.pos(), this.body.pos(), targetRadius, 110.0));
                  if (this.arena.safe(this.body, this.step(pincer))) {
                     double flankSpeed = speed * 1.12;
                     this.go(pincer, flankSpeed, this.band.strafe() && flankSpeed <= 3.2);
                     break;
                  }
               }

               Vec3 out = FootworkRules.flat(this.body.pos().subtract(this.seen.pos()));
               Vec3 look = FootworkRules.flat(this.seen.look());
               double cross = out.x * look.z - out.z * look.x;
               if (out.dot(look) > -0.9) {
                  this.spin = cross > 0.0 ? -1 : 1;
               }

               this.circle(this.meleeSpacingRadius(this.band.radius(), s), speed, this.band.strafe());
               break;
            case PINCER:
               FightBody pincerPartner = this.arena.memory().group(this.group).attacker(this.body.id());
               if (pincerPartner == null) {
                  this.circle(this.band.radius(), speed, this.band.strafe());
               } else {
                  this.go(
                     FootworkRules.pincer(this.seen.pos(), pincerPartner.pos(), this.body.pos(), this.band.radius(), this.band.angle()),
                     speed,
                     this.band.strafe()
                  );
               }
               break;
            case COVER:
               FightBody ally = this.arena.memory().group(this.group).recoverer(this.body.id());
               if (ally == null) {
                  this.stand(turnDeg);
               } else {
                  this.go(FootworkRules.cover(this.seen.pos(), ally.pos(), this.band.radius()), speed, true);
               }
         }
      }
   }

   private double meleeSpacingRadius(double radius, Situation s) {
      if (!this.humanoid() || !s.targetMelee()) {
         return radius;
      } else if (this.hasRangedCast() && radius < 4.6) {
         return 4.6;
      } else {
         return radius >= 2.0 && radius <= 3.5 && s.sinceAttack() < 26L ? 3.8 : radius;
      }
   }

   private void go(Vec3 to, double speed, boolean strafe) {
      if (strafe) {
         this.body.strafe(this.trackPos(), to, speed);
      } else {
         this.body.moveTo(to, speed);
      }
   }

   private Situation situation(long now) {
      return this.situation(now, this.seen);
   }

   private Situation situation(long now, Snapshot view) {
      Vec3 to = this.body.pos().subtract(view.pos());
      Vec3 flat = FootworkRules.flat(to);
      Vec3 look = FootworkRules.flat(view.look());
      Vec3 front = FootworkRules.direction(this.body.yaw());
      double closing = view.velocity().x * flat.x + view.velocity().z * flat.z;
      return new Situation(
         now,
         Math.hypot(to.x, to.z),
         Math.toDegrees(Math.acos(Math.clamp(-front.dot(flat), -1.0, 1.0))),
         look.dot(flat),
         -view.velocity().dot(look),
         view.cast(),
         this.track.seen.swungWithin(view.tick(), 10),
         view.health(),
         this.body.health() / Math.max(1.0, this.body.maxHealth()),
         view.held(),
         view.airborne(),
         view.melee(),
         this.arena.memory().group(this.group).size(),
         this.attacks == 0 && now - this.noticed < 100L,
         now - this.lastAttack,
         now - this.lastHit,
         now - this.lastMiss,
         now - this.lastCastInterrupt <= 120L ? this.interruptedCasts : 0,
         Math.max(0L, now - this.hurtAt),
         closing,
         this.phases,
         blocks -> this.arena.wall(this.body, view.pos().add(0.0, 1.0, 0.0), view.pos().add(flat.scale(-blocks)).add(0.0, 1.0, 0.0)),
         a -> this.track.habits.level(a.habit(), a.learn(), a.forget()),
         Situation.once(() -> this.allies(now, look)),
         this.campFrom == Long.MIN_VALUE ? 0L : now - this.campFrom
      );
   }

   private Situation.Allies allies(long now, Vec3 look) {
      GroupTokens g = this.arena.memory().group(this.group);
      List<FightBody> others = g.bodies(this.body.id());
      boolean faced = false;

      for (FightBody b : others) {
         Vec3 to = b.pos().subtract(this.seen.pos());
         faced |= FootworkRules.distance(b.pos(), this.seen.pos()) < 4.0 && FootworkRules.flat(to).dot(look) > 0.8;
      }

      Vec3 from = this.body.pos();
      Vec3 to = this.seen.pos();
      FightBody ward = this.arena.ward(this.body);
      FightBody protector = ward != null && this.owner != null && ward.alive() ? this.arena.find(this.owner) : null;
      double gap = protector == null ? -1.0 : FootworkRules.distance(ward.pos(), protector.pos());
      return new Situation.Allies(
         this.role,
         g.engaged(this.body.id()) || faced,
         g.recovering(this.body.id()),
         g.down(),
         blocks -> others.stream().noneMatch(b -> FootworkRules.offLine(from, to, b.pos()) < blocks),
         g.sinceKnocked(now),
         gap,
         this.target != null && this.target.bound(),
         this.def.group().waitOnBind()
      );
   }

   private void watch(long now) {
      if ((now + this.salt) % 10L == 0L || (this.target == null ? now - this.hurtAt < 2L : !this.valid(this.target, 1.0))) {
         this.retarget(now);
      }

      if (this.target != null) {
         this.track = this.arena.memory().track(this.target, this.body.pos(), this.attacking(), now);
         if ((now + this.salt) % 2L == 0L) {
            this.visible = this.arena.sees(this.body, this.target);
         }

         if (this.visible) {
            this.lastSeen = now;
         } else if (this.relentlessPursuit
            && FootworkRules.distance(this.body.pos(), this.target.pos()) <= Math.max(this.pursuitLeash, this.def.home().leash())) {
            this.lastSeen = now;
         }

         if (this.relentlessPursuit && now % 20L == 0L && FootworkRules.distance(this.body.pos(), this.home) > 6.0) {
            this.home = this.body.pos();
         }

         long readTick = Math.min(Math.max(this.noticed, now - (long)this.def.senses().reaction().at(this.level, this.row.reaction())), this.lastSeen);
         Snapshot s = this.track.seen.at(readTick);
         if (s == null || s.tick() < this.noticed) {
            s = this.track.seen.at(this.lastSeen);
         }

         if (s != null) {
            this.seen = s;
         }

         this.state = now - this.lastSeen > 15L && this.action == null ? KitBrain.State.SEARCH : KitBrain.State.FIGHT;
         if (now - this.lastSeen > this.def.senses().lose()) {
            this.forget();
         }
      }
   }

   private boolean valid(FightBody t, double share) {
      double leash = this.def.home().leash() * share;
      FightBody leader = this.leader();
      Vec3 at = leader == null ? this.home : leader.pos();
      if (!t.alive() || !this.arena.canHarm(this.body, t)) {
         return false;
      } else if (this.relentlessPursuit) {
         double chase = Math.max(this.pursuitLeash, leash);
         return FootworkRules.distance(t.pos(), this.body.pos()) <= chase;
      } else {
         double targetRadius = FootworkRules.distance(t.pos(), at);
         double selfRadius = FootworkRules.distance(this.body.pos(), at);
         if (targetRadius <= leash && selfRadius <= leash + 8.0) {
            return true;
         } else {
            double contest = this.def.home().contestRadius();
            if (contest > 0.0) {
               return t.id().equals(this.owner)
                  && targetRadius <= contest
                  && selfRadius <= contest
                  && FootworkRules.distance(t.pos(), this.body.pos()) <= this.def.home().contestReach()
                  && this.arena.sees(this.body, t);
            } else if (this.target != null && t.id().equals(this.target.id()) && share >= 1.0) {
               long now = this.arena.now();
               double between = FootworkRules.distance(t.pos(), this.body.pos());
               long sinceCombat = now - Math.max(this.hurtAt, this.lastHit);
               double extended = Math.max(leash * 1.75, leash + 24.0);
               return targetRadius <= extended && selfRadius <= extended + 8.0 ? between <= 20.0 || sinceCombat <= 100L : between <= 16.0 && sinceCombat <= 60L;
            } else {
               return false;
            }
         }
      }
   }

   private boolean notices(FightBody b) {
      double d = this.body.pos().distanceTo(b.pos());
      Vec3 to = FootworkRules.flat(b.pos().subtract(this.body.pos()));
      boolean inCone = to.dot(FootworkRules.direction(this.body.yaw())) >= Math.cos(Math.toRadians(Math.min(180.0, this.def.senses().cone())));
      return d <= this.def.senses().hearing() || d <= this.def.senses().notice() && (inCone || this.target != null) && this.arena.sees(this.body, b);
   }

   private void retarget(long now) {
      List<FightBody> near = new ArrayList<>(this.arena.near(this.body.pos(), Math.max(this.def.senses().notice(), this.def.senses().hearing())));
      FightBody old = this.target != null && this.valid(this.target, 1.0) ? this.target : null;
      UUID called = old == null ? this.arena.memory().called(this.side(), this.body.pos(), now) : null;

      for (UUID id : new UUID[]{old == null ? null : old.id(), called, now - this.hurtAt < 100L ? this.hurtBy : null}) {
         FightBody b = id != null && !near.stream().anyMatch(o -> o.id().equals(id)) ? this.arena.find(id) : null;
         if (b != null) {
            near.add(b);
         }
      }

      UUID threat = this.arena.threatTarget(this.body);
      FightBody focused = this.focused();
      if (focused != null && near.stream().noneMatch(o -> o.id().equals(focused.id()))) {
         near.add(focused);
      }

      boolean rotating = old != null && focused == null && this.scaledPlayers.contains(old.id()) && this.scaling.switchTicks() > 0;
      if (!rotating || this.action == null && !this.stillTelling() && now - this.noticed >= this.scaling.switchTicks()) {
         FightBody rotated = null;
         long oldest = Long.MAX_VALUE;
         double mostThreat = Double.NEGATIVE_INFINITY;
         int tied = 0;
         FightBody best = null;
         double most = Double.NEGATIVE_INFINITY;

         for (FightBody b : near) {
            boolean current = old != null && b.id().equals(old.id());
            long hurtAgo = b.id().equals(this.hurtBy) ? now - this.hurtAt : Long.MAX_VALUE;
            boolean focus = focused != null && b.id().equals(focused.id());
            if (!b.id().equals(this.body.id())
               && this.valid(b, current ? 1.0 : 0.85)
               && (current || hurtAgo <= 100L || b.id().equals(called) || focus || this.notices(b))) {
               double ownerPriority = b.id().equals(this.owner) ? this.def.senses().ownerPriority() : 0.0;
               double score = targetScore(ownerPriority, current, FootworkRules.distance(b.pos(), this.body.pos()), hurtAgo);
               if (focused != null) {
                  score += (focus ? 20 : 0) + (hurtAgo < 100L ? 14 : 0);
               }

               if (!rotating) {
                  if (b.id().equals(threat)) {
                     best = b;
                     break;
                  }

                  if (score > most) {
                     most = score;
                     best = b;
                  }
               } else {
                  if (!current && this.scaledPlayers.contains(b.id()) && this.arena.sees(this.body, b)) {
                     long last = this.lastPursued.getOrDefault(b.id(), Long.MIN_VALUE);
                     double threatScore = targetScore(0.0, false, FootworkRules.distance(b.pos(), this.body.pos()), hurtAgo) + (b.id().equals(threat) ? 24 : 0);
                     if (last >= oldest && (last != oldest || !(threatScore > mostThreat))) {
                        if (last == oldest && threatScore == mostThreat) {
                           if (this.arena.random().nextInt(++tied) == 0) {
                              rotated = b;
                           }
                        }
                     } else {
                        oldest = last;
                        mostThreat = threatScore;
                        rotated = b;
                        tied = 1;
                     }
                  }

                  if (current) {
                     best = b;
                  }
               }
            }
         }

         if (rotated != null) {
            this.lastPursued.put(old.id(), now);
            String nextGroup = this.groupKey(rotated);
            if (!nextGroup.equals(this.group)) {
               this.arena.memory().group(this.group).leave(this.body.id());
            }

            this.group = nextGroup;
            this.target = rotated;
            this.seen = null;
            this.track = null;
            this.band = null;
            this.noticed = this.lastSeen = now;
            this.visible = true;
         } else {
            if (best == null) {
               this.forget();
            } else if (old == null || !best.id().equals(old.id())) {
               boolean joined = this.target == null;
               this.forget();
               this.target = best;
               this.group = this.groupKey(best);
               this.lastSeen = this.noticed = now;
               this.visible = true;
               this.lastAttack = now - 40L;
               this.lastHit = this.lastMiss = -4611686018427387904L;
               this.attacks = 0;
               if (joined && called == null) {
                  this.call(this.def.group().call());
               }
            }
         }
      }
   }

   @Nullable
   private FightBody focused() {
      FighterDef.Focus f = this.focus();
      FightBody ward = f.any() ? this.arena.ward(this.body) : null;
      if (ward != null && ward.alive()) {
         GroupTokens g = this.arena.memory().group(this.group);
         if (g.size() > 0 && g.index(this.body.id()) >= Math.ceil(f.share() * g.size())) {
            return null;
         } else {
            FightBody protector = this.owner == null ? null : this.arena.find(this.owner);
            if (f.exposed() > 0.0 && protector != null && protector.alive() && FootworkRules.distance(protector.pos(), ward.pos()) <= f.exposed()) {
               return null;
            } else {
               return f.on().equals("rear")
                     && protector != null
                     && protector.alive()
                     && protector.pos().distanceToSqr(this.body.pos()) > ward.pos().distanceToSqr(this.body.pos())
                  ? protector
                  : ward;
            }
         }
      } else {
         return null;
      }
   }

   private String side() {
      return this.kit.side() + (this.owner == null ? "" : this.owner);
   }

   static double targetScore(double ownerPriority, boolean current, double distance, long hurtAgo) {
      return ownerPriority + (current ? 4 : 0) + (hurtAgo < 60L ? 6 : 0) - distance;
   }

   public void hurtBy(@Nullable UUID attacker) {
      if (attacker != null) {
         this.hurtBy = attacker;
         this.hurtAt = this.arena.now();
         this.blows++;
         this.spin = -this.spin;
      }
   }

   private void calm(long now) {
      if (now - this.calmFrom == 100L) {
         this.sheathe();
      }

      FightBody leader = this.leader();
      double keep = this.def.home().follow();
      double far = leader == null ? 0.0 : FootworkRules.distance(this.body.pos(), leader.pos());
      this.state = leader != null
         ? (far > keep ? KitBrain.State.RETURN : KitBrain.State.IDLE)
         : (FootworkRules.distance(this.body.pos(), this.home) > 6.0 ? KitBrain.State.RETURN : KitBrain.State.IDLE);
      long sinceCombat = now - Math.max(this.hurtAt, this.lastHit);
      if (now % 10L == 0L && sinceCombat >= 100L && now - this.calmFrom >= 40L && this.body.health() < this.body.maxHealth()) {
         this.body.heal(this.body.maxHealth() * this.def.home().heal());
         if (this.body.health() >= this.body.maxHealth()) {
            this.resetPhases();
            this.dropPhaseMode();
            this.decider.refresh();
         }
      }

      if (leader != null) {
         if (far > keep) {
            this.body.moveTo(leader.pos(), this.def.speed(far > keep * 2.0 ? "run" : "walk", 4.0));
         } else {
            this.body.halt();
         }
      } else if (this.state == KitBrain.State.RETURN) {
         this.stroll = null;
         this.body.moveTo(this.home, this.def.speed("walk", 3.0));
      } else if (this.stroll != null) {
         this.body.moveTo(this.stroll, this.def.speed("stroll", 1.2));
         if (FootworkRules.distance(this.body.pos(), this.stroll) < 0.8 || (now + this.salt) % 100L == 0L) {
            this.stroll = null;
         }
      } else {
         this.body.halt();
         if ((now + this.salt * 17) % 160L == 0L && this.def.home().stroll() > 0.0) {
            double span = this.def.home().stroll() * 2.0;
            Vec3 p = this.home.add((this.arena.random().nextDouble() - 0.5) * span, 0.0, (this.arena.random().nextDouble() - 0.5) * span);
            this.stroll = this.arena.safe(this.body, p) ? p : null;
         }
      }
   }

   private void finish(Action done, long now) {
      done.end(false);
      this.close(done, now);
      this.nextPlan = now;
      if (done.attacks() && this.arena.random().nextDouble() < 0.45) {
         this.spin = -this.spin;
      }

      Action next = this.seen != null && !done.dropped ? this.chain(done, "then", done.option.then()) : null;
      if (next == null && done.attacks() && !done.dropped) {
         int[] gap = this.attackGap();
         if (gap[1] > 0) {
            this.attackFreeAt = now + gap[0] + this.arena.random().nextInt(gap[1] - gap[0] + 1);
         }
      }

      if (next == null || next.option.token() != FighterDef.Token.NONE && !this.take(next.option, now)) {
         if (this.seen != null && this.state == KitBrain.State.FIGHT && !this.body.opening()) {
            if (this.scaling.switchTicks() > 0 && now - this.noticed >= this.scaling.switchTicks() && !this.stillTelling()) {
               this.retarget(now);
               if (this.seen == null) {
                  return;
               }
            }

            if (this.humanoid()) {
               this.phase(now);
               this.nextPlan = now + 1L;
               this.plan(this.situation(now), now, true);
            }

            if (this.action == null) {
               this.carry(this.situation(now));
            }
         }
      } else {
         this.action = next;
      }
   }

   private void close(Action done, long now) {
      this.action = null;
      this.arena.memory().group(this.group).release(this.body.id(), this.stillTelling());
      if (this.pendingPhaseCast.equals(done.option.id())) {
         if (done.phase() == Action.Phase.WINDUP) {
            done.dropped = true;
            this.phaseCastRetryAt = now + 4L;
         } else {
            this.pendingPhaseCast = "";
            List<FighterDef.Chain> links = done.option.then();
            if (links.size() == 1
               && links.getFirst().chance() == 1.0
               && links.getFirst().delay() == 0
               && this.def.phases().stream().anyMatch(p -> p.intro().equals(done.option.id()))) {
               FighterDef.Option follow = this.def.option(links.getFirst().option());
               if (follow != null && follow.kind().equals("cast")) {
                  this.pendingPhaseCast = follow.id();
                  this.phaseCastRetryAt = now + 1L;
               }
            }
         }
      }

      if (done.dropped) {
         this.decider.rest(done.option, now);
      } else {
         this.score(done);
         this.decider.done(done.option, now);
      }
   }

   private void score(Action done) {
      if (done.attacks()) {
         long now = this.arena.now();
         this.attacks++;
         this.lastAttack = now;
         if (done.landed) {
            this.lastHit = now;
         } else {
            this.lastMiss = now;
         }
      }
   }

   public void interruptAttack() {
      this.intro = "";
      if (this.action == null) {
         this.body.stopAction();
      } else {
         this.abort();
      }

      this.lowerShield();
      this.body.stopCombo();
      this.body.halt();
      this.body.drive(Vec3.ZERO);
   }

   private void abort() {
      if (this.action != null) {
         this.body.dropTell();
         this.body.stopAction();
         this.action.cut();
         this.close(this.action, this.arena.now());
      }
   }

   private void forget() {
      this.abort();
      this.punishEnds = 0L;
      this.punishClaims.clear();
      this.interruptedCasts = 0;
      if (this.target != null) {
         if (!this.stillTelling()) {
            this.arena.memory().group(this.group).leave(this.body.id());
         }

         this.calmFrom = this.arena.now();
      }

      this.target = null;
      this.seen = null;
      this.track = null;
      this.band = null;
      this.wasCloseRange = false;
      this.engagePaceUntil = Long.MIN_VALUE;
   }

   void castCommitted(String option) {
      this.interruptedCasts = 0;
      if (KnightTrialRecovery.knight(this.def.id()) && this.releasedTrialPhases < this.def.phases().size()) {
         FighterDef.Phase phase = this.def.phases().get(this.releasedTrialPhases);
         String release = phase.name().equals("enraged") ? "divine_intro" : phase.intro();
         if (this.phases.contains(phase.name()) && release.equals(option)) {
            this.releasedTrialPhases++;
         }
      }
   }

   private void wearPhaseMode() {
      if (!this.phases.isEmpty()) {
         String mode = PhaseRules.shown(this.def, this.phases).mode();
         if (!mode.equals(this.phaseMode)) {
            this.sheathe();
            this.phaseMode = mode;
         }

         if (!mode.isEmpty() && !this.body.held(mode)) {
            this.body.mode(mode, true);
         }
      }
   }

   private void dropPhaseMode() {
      if (!this.phaseMode.isEmpty()) {
         this.body.dropMode(this.phaseMode);
         this.phaseMode = "";
      }
   }

   private void sheathe() {
      this.dropPhaseMode();
      if (!this.def.mode().isEmpty() && this.body.held(this.def.mode())) {
         this.body.mode(this.def.mode(), false);
      }
   }

   public void stop() {
      this.forget();
      this.resetPhases();
      this.sheathe();
      this.body.halt();
   }

   private void resetPhases() {
      this.phases.clear();
      this.releasedTrialPhases = 0;
      this.trialGuard = KnightTrialRecovery.knight(this.def.id()) ? new KnightTrialRecovery.Guard() : null;
      this.pendingPhaseCast = "";
      this.afterQuiet = "";
      this.quietPending = 0;
      this.quietUntil = Long.MIN_VALUE;
      this.intro = "";
   }

   @Nullable
   public UUID targetId() {
      return this.target == null ? null : this.target.id();
   }

   public boolean attacking() {
      return this.action != null && this.action.option.token() != FighterDef.Token.NONE && this.action.phase() != Action.Phase.RECOVERY;
   }

   public KitBrain.View view() {
      GroupTokens g = this.arena.memory().group(this.group);
      List<KitBrain.Learned> learned = new ArrayList<>();

      for (FighterDef.Answer a : this.def.answers()) {
         learned.add(new KitBrain.Learned(a.habit(), this.track == null ? 0.0 : this.track.habits.level(a.habit(), a.learn(), a.forget())));
      }

      return new KitBrain.View(
         this.state,
         this.band == null ? "" : this.band.name(),
         this.action == null ? "" : this.action.option.id(),
         this.action == null ? null : this.action.phase(),
         this.action == null ? 0 : this.action.phaseTick(),
         this.target == null ? null : this.target.id(),
         this.seen,
         this.seen == null ? 0.0 : FootworkRules.distance(this.body.pos(), this.seen.pos()),
         learned,
         Set.copyOf(this.phases),
         g.attacking(this.body.id()),
         g.telling(this.body.id()),
         g.size(),
         this.history.peekLast(),
         this.role,
         this.action == null ? 0 : this.action.windupTicks(),
         this.shielded
      );
   }

   public List<Decider.Why> history() {
      return List.copyOf(this.history);
   }

   public record Learned(PlayerHabits.Habit habit, double level) {
   }

   public record Setup(FighterBody body, FightArena arena, FighterDef def, CombatTable.Kit kit, int level, @Nullable UUID owner, Vec3 home) {
   }

   public static enum State {
      IDLE,
      FIGHT,
      SEARCH,
      RETURN;
   }

   public record View(
      KitBrain.State state,
      String band,
      String option,
      @Nullable Action.Phase phase,
      int phaseTick,
      @Nullable UUID target,
      @Nullable Snapshot seen,
      double distance,
      List<KitBrain.Learned> learned,
      Set<String> phases,
      boolean attackToken,
      boolean tellToken,
      int group,
      @Nullable Decider.Why why,
      String role,
      int windup,
      boolean shield
   ) {
   }
}
