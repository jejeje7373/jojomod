package com.blockclover.worldevent;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.EnemyFights;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.motion.WitchSpellsMotion;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.FighterBrain;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.scaling.GroupScaling;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

final class WitchRaiderBrain implements FighterBrain {
   private static final int RELEASE_LEAD = 4;
   private static final int RAKE_WINDUP = 20;
   private static final int RAKE_TRAVEL = 12;
   private static final int CURSE_WINDUP = 20;
   private static final int CURSE_COOLDOWN = 120;
   private static final Logger LOGGER = LogUtils.getLogger();
   private static final Map<WitchRaiderBrain.Spell, Double> LIFTS = new ConcurrentHashMap<>();
   static final Map<WitchRaiderBrain.Spell, Integer> HOVERS = new ConcurrentHashMap<>();
   static WitchRaiderBrain.BeatReader beatReader = (moveId, beat) -> CloverMoveDef.load(moveId).beat(beat);
   private final EventBattle battle;
   private final CloverPerson witch;
   private final ServerLevel level;
   private final FighterBrain foot;
   private final Vec3 center;
   private final WitchRoute route;
   private final int lane;
   private final long start;
   @Nullable
   private TellShape mark;
   @Nullable
   private Vec3 release;
   @Nullable
   private WitchRaiderBrain.Spell activeSpell;
   private long castStartTick = -1L;
   private long impact;
   private long nextCurseTick;
   private int lastAge = -1;
   private int lastAirCast = -1;
   @Nullable
   private Vec3 landing;
   private int landingTicks;
   private boolean grounded;
   @Nullable
   private Vec3 rakeFeet;
   private Vec3 rakeHeading = Vec3.ZERO;
   private final Set<UUID> struck = new HashSet<>();
   @Nullable
   private UUID barTargetId;
   private int lastBarBeat = -1;

   private WitchRaiderBrain(EventBattle battle, CloverPerson witch, Vec3 center, int lane, int slot, boolean overhead) {
      this.battle = battle;
      this.witch = witch;
      this.center = center;
      this.route = new WitchRoute(battle.route(center), lane, slot, overhead);
      this.lane = lane;
      this.level = (ServerLevel)witch.level();
      this.foot = Objects.requireNonNull(witch.brain());
      this.start = this.level.getGameTime();
   }

   static void attach(EventBattle battle, CloverPerson witch, Vec3 center, int lane, int slot, boolean overhead) {
      WitchRaiderBrain flight = new WitchRaiderBrain(battle, witch, center, lane, slot, overhead);
      witch.setNpc("event_witch");
      witch.setLook(lane % 2 == 0 ? "event_witch" : "event_witch_thread");
      witch.setWitchFlight(lane, flight.start);
      witch.setBrain(flight);
      witch.setWitchMounted(true);
      witch.setNoGravity(true);
      witch.setOnGround(false);
   }

   boolean casting() {
      return this.mark != null;
   }

   boolean launched() {
      return this.mark != null && this.release != null;
   }

   boolean grounded() {
      return this.grounded;
   }

   boolean missedLanding() {
      return !this.grounded && this.landingTicks >= 100;
   }

   boolean overhead() {
      return this.route.overhead();
   }

   boolean inTransit() {
      return this.route.inTransit();
   }

   Vec3 currentPost() {
      return this.route.currentPost();
   }

   Vec3 destination() {
      return this.route.destination();
   }

   @Nullable
   @Override
   public GroupScaling.Encounter scaling() {
      return this.foot.scaling();
   }

   void interrupt() {
      if (this.mark != null) {
         this.mark = null;
         this.release = null;
         this.activeSpell = null;
         this.rakeFeet = null;
         this.struck.clear();
         Tells.drop(this.witch);
         this.witch.setWitchCast(-1L, BlockPos.ZERO, false);
         this.witch.endWitchFlightHold(this.level.getGameTime());
         if (this.castStartTick >= 0L) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(
               this.witch, CastAimPayload.cancel(this.witch.getId(), this.castStartTick), new CustomPacketPayload[0]
            );
            this.castStartTick = -1L;
         }
      }
   }

   @Override
   public void tick() {
      GroupScaling.Scale scale = GroupScaling.forNpc(this.witch);
      long now = this.level.getGameTime();
      double flightAge = this.witch.witchFlightAge(now);
      int age = (int)Math.floor(flightAge);
      boolean freshAge = age != this.lastAge;
      this.lastAge = age;
      boolean canMove = HitStun.canAct(this.witch) && !Binds.isBound(this.witch);
      boolean silenced = CloverRevchiCombat.cannotCast(this.witch) || CloverNoelleCombat.cannotCast(this.witch);
      if ((!canMove || silenced) && !this.launched()) {
         this.interrupt();
      }

      if (this.mark != null && this.activeSpell == WitchRaiderBrain.Spell.CINDER_RAKE && now < this.impact) {
         this.sweepRake(now);
      }

      if (this.mark != null && now >= this.impact) {
         this.resolveImpact();
      }

      if (this.grounded) {
         this.foot.tick();
         if (canMove && !silenced && this.mark == null && now >= this.nextCurseTick) {
            this.tryStartCurseBloom(now, age, scale);
         }
      } else if (canMove) {
         WitchFlight.Sample pose = WitchFlight.sample(this.lane, flightAge);
         if (!pose.mounted()) {
            this.land(pose, now);
         } else {
            Vec3 point = this.route.sample(flightAge, pose, this::flightSpace, this.battle::available);
            if (freshAge || this.mark == null) {
               this.flyPatrol(point);
            }

            if (!this.overhead()) {
               int barBeat = (int)Math.floor(age * scale.targetSwitching() / 240.0);
               if (barBeat != this.lastBarBeat || Math.floorMod(now + this.witch.getId(), 20) == 0) {
                  ServerPlayer barTarget = this.battle.target(this.lane + barBeat, this.witch);
                  this.barTargetId = barTarget == null ? null : barTarget.getUUID();
                  this.lastBarBeat = barBeat;
               }

               EnemyFights.targets(this.witch, this.barTargetId, this.casting());
               if (this.mark != null && this.activeSpell == WitchRaiderBrain.Spell.ASH_VOLLEY && now == this.impact - WitchFlight.ASH_WINDUP + 7L) {
                  this.witch.markWitchLaunch();
                  this.release = this.witch.getEyePosition();
               } else if (this.mark != null && this.activeSpell == WitchRaiderBrain.Spell.CINDER_RAKE && now == this.impact - 20L + 12L) {
                  this.release = this.witch.getEyePosition();
               }

               if (!silenced) {
                  WitchRoute.Lock lock = this.route.lock(age, this.lastAirCast);
                  if (this.mark == null && freshAge && lock != WitchRoute.Lock.NONE && this.battle.canCast(this.witch)) {
                     int targetBeat = (int)Math.floor(age * scale.targetSwitching() / 240.0);
                     ServerPlayer target = this.battle.target(this.lane + targetBeat, this.witch);
                     if (target == null) {
                        return;
                     }

                     Vec3 ground = this.spellGround(target);
                     if (ground == null) {
                        return;
                     }

                     if (lock == WitchRoute.Lock.THREAD) {
                        this.startSpell(WitchRaiderBrain.Spell.THREAD_SNARE, ground, now);
                     } else if (this.lastAirCast >= 0
                        && point.y <= 1.85
                        && Math.abs(this.witch.getY() - ground.y) <= 2.5
                        && this.witch.distanceToSqr(ground) <= 81.0) {
                        this.startSpell(WitchRaiderBrain.Spell.CINDER_RAKE, ground, now);
                     } else {
                        if (lock != WitchRoute.Lock.VOLLEY) {
                           return;
                        }

                        this.startSpell(WitchRaiderBrain.Spell.ASH_VOLLEY, ground, now);
                     }

                     this.lastAirCast = age;
                  }
               }
            }
         }
      }
   }

   @Nullable
   private Vec3 spellGround(ServerPlayer target) {
      Vec3 ground = SiteGround.near(this.level, target.position(), 0);
      return ground != null ? ground : SiteGround.near(this.level, Vec3.atBottomCenterOf(target.blockPosition()), 0);
   }

   private void tryStartCurseBloom(long now, int age, GroupScaling.Scale scale) {
      int targetBeat = (int)Math.floor(age * scale.targetSwitching() / 240.0);
      ServerPlayer target = this.battle.target(this.lane + targetBeat, this.witch);
      if (target != null) {
         double d2 = this.witch.distanceToSqr(target);
         if (!(d2 < 2.25) && !(d2 > 81.0) && this.battle.canCast(this.witch)) {
            Vec3 ground = this.spellGround(target);
            if (ground != null) {
               this.nextCurseTick = now + 120L;
               this.startSpell(WitchRaiderBrain.Spell.CURSE_BLOOM, ground, now);
            }
         }
      }
   }

   private void land(WitchFlight.Sample pose, long now) {
      int attempt = this.landingTicks++;
      if (attempt == 20 || this.landing != null && !this.flightSpace(this.landing)) {
         this.landing = null;
      }

      if (this.landing == null && attempt % 20 == 0) {
         EntityDimensions body = this.witch.getType().getDimensions();
         if (attempt == 0) {
            this.landing = SiteGround.nearReachable(this.level, this.center.add(pose.x(), 0.0, pose.z()), 2, body, this.center, null);
         }

         if (this.landing == null) {
            this.landing = SiteGround.nearReachable(this.level, this.center, 2, body, this.center, null);
         }
      }

      if (this.landing != null && this.flightSpace(this.landing)) {
         if (attempt >= 20 && this.witch.position().subtract(this.landing).horizontalDistanceSqr() > 0.16) {
            this.flyPatrol(new Vec3(this.landing.x, 3.0, this.landing.z));
         } else {
            this.flyTo(this.landing, pose.yaw());
            if (this.witch.distanceToSqr(this.landing) < 0.36 && this.mark == null) {
               this.witch.setWitchMounted(false);
               this.witch.setNoGravity(false);
               this.grounded = true;
               this.nextCurseTick = now + 45L;
            }
         }
      }
   }

   private void startSpell(WitchRaiderBrain.Spell spell, Vec3 ground, long now) {
      this.activeSpell = spell;
      this.mark = begin(this.witch, spell, ground, now);
      this.impact = now + spell.windup;
      this.castStartTick = Math.max(0L, now - 4L);
      if (spell == WitchRaiderBrain.Spell.CINDER_RAKE) {
         this.rakeFeet = this.witch.position();
         this.rakeHeading = rakeHeading(this.rakeFeet, ground, this.witch.getYRot());
      }
   }

   static TellShape begin(CloverPerson witch, String moveId, Vec3 ground, long now) {
      return begin(witch, WitchRaiderBrain.Spell.of(moveId), ground, now);
   }

   private static TellShape begin(CloverPerson witch, WitchRaiderBrain.Spell spell, Vec3 ground, long now) {
      TellShape tell;
      Vec3 aim;
      if (spell == WitchRaiderBrain.Spell.CINDER_RAKE) {
         Vec3 feet = witch.position();
         Vec3 heading = rakeHeading(feet, ground, witch.getYRot());
         double floorY = ground.y;
         Vec3 startPos = new Vec3(feet.x + heading.x * 1.0, floorY, feet.z + heading.z * 1.0);
         Vec3 endPos = new Vec3(feet.x + heading.x * 9.0, floorY, feet.z + heading.z * 9.0);
         tell = TellShape.line(startPos, endPos, 1.15);
         aim = ground;
      } else {
         aim = Vec3.atBottomCenterOf(BlockPos.containing(ground));
         tell = TellShape.circle(aim, spell.radius);
      }

      if (spell.hoverBeat != null) {
         witch.setWitchCast(now, BlockPos.containing(aim), spell.thread);
         witch.holdWitchFlight(now, hover(spell));
      }

      long startTick = Math.max(0L, now - 4L);
      Tells.show(witch, tell, spell.windup, spell.tellMoveId, new TellPayload.Authored(spell.moveId, startTick));
      broadcastVfx(witch, spell, aim, ground.y, startTick, now);
      return tell;
   }

   private static Vec3 rakeHeading(Vec3 feet, Vec3 target, float yaw) {
      Vec3 dir = new Vec3(target.x - feet.x, 0.0, target.z - feet.z);
      double len = dir.horizontalDistance();
      return len > 1.0E-4 ? dir.scale(1.0 / len) : Vec3.directionFromRotation(0.0F, yaw);
   }

   private static double authoredLift(WitchRaiderBrain.Spell spell) {
      return LIFTS.computeIfAbsent(spell, s -> {
         try {
            CloverUnrealMove.Spec unreal = CloverUnrealMove.parse(CloverMoveDef.load(s.moveId).json());
            return unreal == null ? 0.0 : CloverUnrealMove.liftAt(unreal.lift(), 4.0);
         } catch (RuntimeException | IOException var2) {
            LOGGER.warn("Witch spell {} has no readable unreal.lift; casting from her feet", s.moveId, var2);
            return 0.0;
         }
      });
   }

   static int hover(WitchRaiderBrain.Spell spell) {
      Integer known = HOVERS.get(spell);
      if (known != null) {
         return known;
      } else {
         try {
            double beat = beatReader.beat(spell.moveId, spell.hoverBeat);
            if (Double.isFinite(beat)) {
               int ticks = Math.max(0, (int)Math.round(beat) - 4);
               HOVERS.put(spell, ticks);
               return ticks;
            }

            LOGGER.warn("Witch spell {} has no '{}' beat; hovering {} ticks", new Object[]{spell.moveId, spell.hoverBeat, spell.fallbackHover});
         } catch (RuntimeException | IOException var5) {
            LOGGER.warn("Witch spell {} beats unreadable; hovering {} ticks", new Object[]{spell.moveId, spell.fallbackHover, var5});
         }

         return spell.fallbackHover;
      }
   }

   private static void broadcastVfx(CloverPerson witch, WitchRaiderBrain.Spell spell, Vec3 aim, double groundY, long startTick, long now) {
      Vec3 origin = witch.position().subtract(0.0, authoredLift(spell), 0.0);
      double dx = aim.x - origin.x;
      double dz = aim.z - origin.z;
      float yaw = Math.hypot(dx, dz) > 1.0E-4 ? (float)Math.toDegrees(Math.atan2(-dx, dz)) : witch.getYRot();
      int seed = (int)(now ^ witch.getId() * 31L);
      CastStartPayload payload = new CastStartPayload(witch.getId(), spell.moveId, startTick, origin, yaw, 0.0F, aim, groundY, seed);
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(witch, payload, new CustomPacketPayload[0]);
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         witch, new CastAimPayload(witch.getId(), startTick, yaw, 0.0F, aim, groundY, false), new CustomPacketPayload[0]
      );
   }

   private void sweepRake(long now) {
      long k = now - (this.impact - 20L + 12L);
      if (k >= 0L && this.rakeFeet != null) {
         for (ServerPlayer player : this.battle.volunteers(this.witch)) {
            if (!this.struck.contains(player.getUUID())) {
               AABB box = player.getBoundingBox();
               double along = (box.getCenter().x - this.rakeFeet.x) * this.rakeHeading.x + (box.getCenter().z - this.rakeFeet.z) * this.rakeHeading.z;
               double near = along - box.getXsize() * 0.5 * Math.abs(this.rakeHeading.x) - box.getZsize() * 0.5 * Math.abs(this.rakeHeading.z);
               if (WitchSpellsMotion.rakeCrestReached(near, k) && this.mark.hits(box)) {
                  this.strike(WitchRaiderBrain.Spell.CINDER_RAKE, player);
               }
            }
         }
      }
   }

   private boolean strike(WitchRaiderBrain.Spell spell, ServerPlayer player) {
      if (this.mark != null && !this.struck.contains(player.getUUID()) && this.mark.hits(player.getBoundingBox())) {
         Vec3 from = this.release == null ? this.witch.getEyePosition() : this.release;
         Vec3 to = player.getEyePosition();
         BlockPos a = BlockPos.containing(from);
         BlockPos b = BlockPos.containing(to);
         if (this.level.hasChunksAt(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()))
            && SpellClip.clear(this.level, from, to, this.witch)) {
            this.struck.add(player.getUUID());

            double damage = this.witch.getAttributeValue(Attributes.ATTACK_DAMAGE) * switch (spell) {
               case ASH_VOLLEY -> 1.05;
               case THREAD_SNARE -> 0.85;
               case CINDER_RAKE -> 1.1;
               case CURSE_BLOOM -> 0.9;
            };
            HitFeelKey.next(this.witch, spell.moveId, -1, false);
            boolean landed = Combat.strike(
               this.witch,
               player,
               new Strike(
                  (float)damage,
                  spell == WitchRaiderBrain.Spell.THREAD_SNARE ? 7 : 2,
                  spell == WitchRaiderBrain.Spell.THREAD_SNARE ? 0.08 : (spell == WitchRaiderBrain.Spell.CINDER_RAKE ? 0.32 : 0.24),
                  Strike.Kind.MOVE,
                  0.0,
                  this.mark.origin()
               )
            );
            if (landed && spell == WitchRaiderBrain.Spell.CURSE_BLOOM) {
               player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0, false, false));
            }

            return landed;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void resolveImpact() {
      WitchRaiderBrain.Spell spell = this.activeSpell == null ? WitchRaiderBrain.Spell.ASH_VOLLEY : this.activeSpell;
      int hitCount = 0;

      for (ServerPlayer player : this.battle.volunteers(this.witch)) {
         if (this.strike(spell, player)) {
            hitCount++;
         }
      }

      if (spell == WitchRaiderBrain.Spell.CURSE_BLOOM && hitCount > 0 && this.witch.isAlive()) {
         this.witch.heal((float)Math.min(this.witch.getMaxHealth() * 0.06 * hitCount, this.witch.getMaxHealth() * 0.14));
      }

      this.mark = null;
      this.release = null;
      this.activeSpell = null;
      this.castStartTick = -1L;
      this.rakeFeet = null;
      this.struck.clear();
   }

   private boolean flightSpace(Vec3 at) {
      BlockPos pos = BlockPos.containing(at);
      int x = pos.getX();
      int z = pos.getZ();
      return this.level.isPositionEntityTicking(pos) && this.level.hasChunksAt(x - 3, z - 3, x + 3, z + 3);
   }

   private void flyPatrol(Vec3 point) {
      Vec3 here = this.witch.position();
      Vec3 goal = this.flightSpace(point) ? point : this.currentPost();
      Vec3 bearing = new Vec3(goal.x - here.x, 0.0, goal.z - here.z);
      double distance = bearing.horizontalDistance();
      Vec3 probe = distance <= 1.5 ? goal : here.add(bearing.scale(1.5 / distance));
      if (this.flightSpace(probe)) {
         BlockPos col = BlockPos.containing(probe);
         int x = col.getX();
         int z = col.getZ();
         LevelChunk chunk = this.level.getChunkSource().getChunkNow(x >> 4, z >> 4);
         if (chunk != null) {
            double floor = chunk.getHeight(Types.MOTION_BLOCKING, x, z) + 1;
            float yaw = distance < 0.005 ? this.witch.getYRot() : (float)Math.toDegrees(Math.atan2(-bearing.x, bearing.z));
            this.flyTo(new Vec3(probe.x, floor + point.y, probe.z), yaw);
         }
      }
   }

   private void flyTo(Vec3 target, float yaw) {
      Vec3 delta = target.subtract(this.witch.position());
      if (delta.lengthSqr() > 0.81) {
         delta = delta.normalize().scale(0.9);
      }

      if (this.flightSpace(this.witch.position().add(delta))) {
         this.witch.setDeltaMovement(Vec3.ZERO);
         this.witch.move(MoverType.SELF, delta);
         if (this.witch.witchMounted()) {
            this.witch.setOnGround(false);
         }

         this.witch.setYRot(yaw);
         this.witch.setYBodyRot(yaw);
         this.witch.setYHeadRot(yaw);
         this.witch.fallDistance = 0.0;
      }
   }

   @Override
   public boolean onHurt(DamageSource source, float amount) {
      return this.grounded ? this.foot.onHurt(source, amount) : true;
   }

   @Override
   public void stop() {
      this.interrupt();
      this.witch.setWitchMounted(false);
      if (this.grounded) {
         this.foot.stop();
      }
   }

   static {
      for (WitchRaiderBrain.Spell spell : WitchRaiderBrain.Spell.values()) {
         if (spell.hoverBeat != null) {
            hover(spell);
         }
      }
   }

   interface BeatReader {
      double beat(String var1, String var2) throws IOException;
   }

   static enum Spell {
      ASH_VOLLEY("witch_ash_volley", WitchFlight.ASH_WINDUP, false, WitchFlight.ASH_RADIUS, "event_ash_volley", "travel", 7),
      THREAD_SNARE("witch_thread_snare", WitchFlight.THREAD_WINDUP, true, WitchFlight.THREAD_RADIUS, "event_thread_snap", "dissipate", 56),
      CINDER_RAKE("witch_cinder_rake", 20, false, 0.0, "event_cinder_rake", "travel", 12),
      CURSE_BLOOM("witch_curse_bloom", 20, false, 2.2, "event_curse_bloom", null, 0);

      final String moveId;
      final int windup;
      final boolean thread;
      final double radius;
      final String tellMoveId;
      @Nullable
      final String hoverBeat;
      final int fallbackHover;

      private Spell(String moveId, int windup, boolean thread, double radius, String tellMoveId, @Nullable String hoverBeat, int fallbackHover) {
         this.moveId = moveId;
         this.windup = windup;
         this.thread = thread;
         this.radius = radius;
         this.tellMoveId = tellMoveId;
         this.hoverBeat = hoverBeat;
         this.fallbackHover = fallbackHover;
      }

      static WitchRaiderBrain.Spell of(String moveId) {
         for (WitchRaiderBrain.Spell spell : values()) {
            if (spell.moveId.equals(moveId)) {
               return spell;
            }
         }

         throw new IllegalArgumentException("Not a witch spell: " + moveId);
      }
   }
}
