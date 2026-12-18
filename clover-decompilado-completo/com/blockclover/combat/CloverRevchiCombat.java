package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.RevchiChainLead;
import com.blockclover.magic.RevchiRelayPositions;
import com.blockclover.magic.RevchiSkillRules;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.skill.SkillEvent;
import com.blockclover.skill.SkillListener;
import com.blockclover.skill.SkillMoveCaster;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Supplier;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverRevchiCombat {
   public static final ResourceKey<DamageType> REND = ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("revchi_rend"));
   public static final String CUE_PRIMARY_BIND_HOLD = "revchi_primary_bind_hold";
   public static final String CUE_PRIMARY_BIND_END = "revchi_primary_bind_end";
   public static final String CUE_LOOSE_END_CAST = "revchi_loose_end_cast";
   private static final Identifier SPEED = BlockClover.id("revchi_movement");
   private static final Identifier DRAG_SLOW = BlockClover.id("revchi_chain_drag");
   private static final int NPC_DEFAULT_MANA = 100;
   public static final SkillMoveCaster RANSOM_CASTER = CloverRevchiCombat::tryCastRansom;
   private static final SkillListener SKILL_LISTENER = new SkillListener() {
      @Override
      public void cast(SkillEvent.Cast event) {
         CloverRevchiCombat.State s = CloverRevchiCombat.state(event.caster());
         s.lastCastPaidTick = event.tick();
         s.lastCastPaidMove = event.moveId();
         s.lastCastPaidMana = event.manaPaid();
      }
   };
   private static boolean skillsRegistered;
   private static boolean combatBusRegistered;
   private static final List<CloverRevchiCombat.Cast> CASTS = new ArrayList<>();
   private static final List<CloverRevchiCombat.PendingRelay> PENDING_RELAYS = new ArrayList<>();
   private static final Map<LivingEntity, CloverRevchiCombat.State> ACTORS = new HashMap<>();
   private static int qaInterrupts;
   private static int qaSealedExecutions;
   private static int qaPredations;
   private static int qaChainBreaks;
   private static int qaRendTicks;
   private static int qaRelayWarns;
   private static int qaRelayCatches;
   private static int qaRelayMisses;
   private static int qaRelayBreaks;
   private static int qaIronKnuckles;
   private static int qaRansomCommits;
   private static double qaLastRansomRefund;
   private static int qaDebtProcs;
   private static int qaRecoils;
   private static int qaLastRecoilCut;
   private static int qaFesterings;
   private static int qaMeasuredCuts;
   private static int qaPartingCuts;
   private static int qaPaidInFull;
   private static double qaInterestDrained;
   private static int qaTautWires;
   private static int qaManaRefunds;
   private static boolean internalChainDamage;
   private static String qaBindOutcome = "";
   private static final int BINDING_CANDIDATES = 32;
   private static final int BINDING_SIGHT_TRIES = 8;

   private CloverRevchiCombat() {
   }

   public static void registerSkills() {
      if (!skillsRegistered) {
         skillsRegistered = true;
         CloverSkills.registerMoveCaster("revchi_loose_end", RANSOM_CASTER);
         CloverSkills.registerListener("revchi", SKILL_LISTENER);
      }
   }

   private static void ensureCombatBus() {
      registerSkills();
      if (!combatBusRegistered) {
         combatBusRegistered = true;
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, CloverRevchiCombat::beginSkillDamage);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CloverRevchiCombat::onIncomingSkillDamage);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CloverRevchiCombat::onPreSkillDamage);
         NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, CloverRevchiCombat::onPostSkillDamage);
      }
   }

   private static CloverRevchiCombat.State state(LivingEntity e) {
      return ACTORS.computeIfAbsent(e, ignored -> new CloverRevchiCombat.State());
   }

   private static long now(LivingEntity e) {
      return e.level().getGameTime();
   }

   private static SkillBuild snapshotBuild(LivingEntity caster, long startTick) {
      return caster instanceof ServerPlayer player && CloverSkills.enabled() ? CloverSkills.ofCast(player, CloverSkills.castId(startTick)) : SkillBuild.EMPTY;
   }

   private static void syncDurableCooldowns(ServerPlayer player, RevchiSkillRules.Memory mem, long now) {
      syncFamily(player, mem, now, "revchi_second_link");
      syncFamily(player, mem, now, "revchi_spare_loop");
      syncFamily(player, mem, now, "revchi_iron_knuckle");
      syncFamily(player, mem, now, "revchi_close_accounts");
      syncFamily(player, mem, now, "revchi_debt");
      syncFamily(player, mem, now, "revchi_taut_wire");
      syncFamily(player, mem, now, "revchi_careful_measure");
      syncFamily(player, mem, now, "revchi_paid_in_full");
      int ransomLeft = CloverSkills.cooldownLeft(player, "revchi_loose_end");
      if (ransomLeft > 0) {
         mem.syncReleaseReadyAt(now + ransomLeft);
      }
   }

   private static void syncFamily(ServerPlayer player, RevchiSkillRules.Memory mem, long now, String family) {
      int left = CloverSkills.cooldownLeft(player, family);
      if (left > 0) {
         mem.syncReadyAt(family, now + left);
      }
   }

   private static void persistCooldown(LivingEntity caster, String family, int ticks) {
      if (caster instanceof ServerPlayer player && ticks > 0) {
         CloverSkills.startCooldown(player, family, ticks);
      }
   }

   private static void creditMana(LivingEntity caster, double amount) {
      if (!(amount <= 0.0) && caster instanceof ServerPlayer player) {
         double max = CloverMana.max(player);
         double cur = CloverMana.current(player);
         if (cur < 0.0) {
            cur = max;
         }

         CloverMana.set(player, Math.min(max, cur + amount));
         qaManaRefunds++;
      }
   }

   private static double manaOf(LivingEntity entity) {
      if (entity instanceof Player p) {
         double cur = CloverMana.current(p);
         return cur < 0.0 ? CloverMana.max(p) : cur;
      } else {
         CloverRevchiCombat.State s = ACTORS.get(entity);
         return s != null && s.npcManaInit ? s.npcMana : 100.0;
      }
   }

   private static double maxManaOf(LivingEntity entity) {
      return entity instanceof Player p ? CloverMana.max(p) : 100.0;
   }

   private static double power(LivingEntity caster) {
      return caster instanceof Player p ? CloverStats.derived(p).spellDamage() : Combat.moveScale(caster);
   }

   private static boolean enemy(LivingEntity caster, LivingEntity target) {
      return target != caster && target.isAlive() && !CloverLotusCombat.ally(caster, target) && Combat.canHarm(caster, target);
   }

   private static boolean isRevchi(LivingEntity entity) {
      if (!(entity instanceof Player player)) {
         return "chain_bandit".equals(Combat.kitOf(entity));
      } else {
         CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
         return book != null && "revchi".equals(book.id());
      }
   }

   public static boolean cannotCast(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s != null && s.manaSealUntil > now(entity);
   }

   public static boolean busy(LivingEntity entity) {
      return busy(entity, false);
   }

   public static boolean busy(LivingEntity entity, boolean releasingOwnStakes) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      if (s == null) {
         return false;
      } else {
         long now = now(entity);
         if (s.skills.releaseBusyAt(now)) {
            return true;
         } else if (s.hands != null && !s.hands.stopped) {
            int busyTo = s.hands.encounter != null && "revchi_iron_chain_binding".equals(s.hands.moveId)
               ? s.hands.page.encounterBusyTo()
               : s.hands.page.busyTo();
            return (
                  !releasingOwnStakes
                     || !"revchi_iron_chain_binding".equals(s.hands.moveId)
                     || s.hands.age() < (s.hands.encounter != null ? s.hands.page.encounterImpact() : s.hands.page.impact())
               )
               && s.hands.age() < busyTo;
         } else {
            return false;
         }
      }
   }

   public static boolean isChainBound(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s != null && s.boundUntil > now(entity);
   }

   public static void settle(LivingEntity caster) {
      for (CloverRevchiCombat.Cast c : List.copyOf(CASTS)) {
         if (c.caster == caster && !c.stopped && caster.isAlive() && caster.level() == c.level) {
            advanceCast(c);
         }
      }
   }

   public static void start(LivingEntity caster, CastStartPayload opening, @Nullable Supplier<Vec3> aimSupplier) {
      if (CloverRevchiKit.isPage(opening.moveId()) && caster.level() instanceof ServerLevel level) {
         ensureCombatBus();
         CloverRevchiCombat.State var7 = state(caster);
         if (caster instanceof ServerPlayer sp) {
            syncDurableCooldowns(sp, var7.skills, level.getGameTime());
         }

         if (var7.hands != null && !var7.hands.stopped) {
            var7.hands.stopped = true;
         }

         qaBindOutcome = "";
         CloverRevchiKit.MoveSpec page = CloverRevchiKit.page(opening.moveId());
         CloverRevchiCombat.Cast cast = new CloverRevchiCombat.Cast(
            caster, level, opening.moveId(), page, opening.startTick(), aimSupplier, opening.aim(), opening.groundY()
         );
         CASTS.add(cast);
         var7.hands = cast;
         advanceCast(cast);
         syncActor(caster, var7);
      }
   }

   public static boolean tryCastRansom(ServerPlayer player, SkillBuild build, int castId) {
      ServerLevel now = player.level();
      if (now instanceof ServerLevel) {
         ensureCombatBus();
         long var15 = now.getGameTime();
         CloverRevchiCombat.State s = state(player);
         syncDurableCooldowns(player, s.skills, var15);
         LivingEntity target = pickRansomTarget(now, player, build, var15);
         String refusal = RevchiSkillRules.ransomRefusal(
            build,
            s.skills,
            var15,
            player.isAlive(),
            isChainBound(player),
            !HitStun.canAct(player),
            cannotCast(player),
            busy(player, true),
            isExhausted(player),
            target != null
         );
         if (refusal.isEmpty() && target != null) {
            CloverRevchiCombat.State ts = ACTORS.get(target);
            if (ts == null) {
               return false;
            } else {
               long actionId = castId != 0 ? castId : s.nextRansomActionId++;
               RevchiSkillRules.ReleaseCast rel = RevchiSkillRules.startRansom(
                  build, s.skills, var15, player.getStringUUID(), target.getStringUUID(), ts.boundCastStart, actionId, posArray(target.position())
               );
               s.ransomTarget = target;
               s.ransomBuild = build;
               int dur = (int)Math.max(1L, rel.recoverAt - var15);
               Map<String, String> castData = new LinkedHashMap<>();
               castData.put("commitAt", Long.toString(rel.commitAt));
               castData.put("recoverAt", Long.toString(rel.recoverAt));
               castData.put("targetId", Integer.toString(target.getId()));
               CloverSkills.cue(player, "revchi_loose_end_cast", player, new SkillCue(dur, player.position(), player.getYRot(), false, castData));
               syncActor(player, s);
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Nullable
   private static LivingEntity pickRansomTarget(ServerLevel level, ServerPlayer player, SkillBuild build, long now) {
      double range = RevchiSkillRules.ransomRange(build);
      if (range <= 0.0) {
         return null;
      } else {
         Vec3 eye = player.getEyePosition();
         Vec3 look = player.getLookAngle().normalize();
         LivingEntity best = null;
         double bestScore = Double.POSITIVE_INFINITY;

         for (Entry<LivingEntity, CloverRevchiCombat.State> entry : ACTORS.entrySet()) {
            LivingEntity candidate = entry.getKey();
            CloverRevchiCombat.State ts = entry.getValue();
            if (candidate.level() == level && candidate.isAlive() && enemy(player, candidate) && ts.boundUntil > now && !ts.relayBind && ts.boundBy == player) {
               boolean visible = clear(level, eye, candidate)
                  && CloverNoelleCombat.intercept(player, eye, candidate.getBoundingBox().getCenter(), "spell") == null;
               if (RevchiSkillRules.validRansomTarget(
                  build,
                  posArray(player.position()),
                  candidate.isAlive(),
                  visible,
                  true,
                  true,
                  false,
                  true,
                  ts.boundCastStart,
                  ts.boundCastStart,
                  posArray(candidate.position())
               )) {
                  Vec3 to = candidate.getBoundingBox().getCenter().subtract(eye);
                  double dist = to.length();
                  double align = dist > 1.0E-6 ? to.normalize().dot(look) : 1.0;
                  if (!(align < 0.7)) {
                     double score = (1.0 - Math.max(-1.0, align)) * 20.0 + dist * 0.1;
                     if (score < bestScore) {
                        bestScore = score;
                        best = candidate;
                     }
                  }
               }
            }
         }

         return best;
      }
   }

   public static Vec3 lockAim(LivingEntity caster, String moveId, int lockTick, Vec3 aim) {
      if (caster instanceof Player && "revchi_iron_chain_binding".equals(moveId) && caster.level() instanceof ServerLevel level) {
         CloverRevchiCombat.State s = ACTORS.get(caster);
         if (s != null && s.hands != null && !s.hands.stopped && s.hands.liveTrack && "revchi_iron_chain_binding".equals(s.hands.moveId)) {
            advanceCast(s.hands);
            return s.hands.aim;
         } else {
            CloverRevchiKit.MoveSpec page = CloverRevchiKit.page(moveId);
            LivingEntity target = pickTarget(level, caster, aim, page.radius(), page.height(), null);
            if (target != null && !(target instanceof Player)) {
               Vec3 perTick = new Vec3(target.getX() - target.xo, 0.0, target.getZ() - target.zo);
               Vec3 led = RevchiChainLead.lead(target.position(), perTick, page.impact() - lockTick, page.leadMax(), caster.position(), page.leadStopGap());
               return new Vec3(led.x, aim.y, led.z);
            } else {
               return aim;
            }
         }
      } else {
         return aim;
      }
   }

   public static void launch(LivingEntity caster, CastStartPayload locked) {
      if (CloverRevchiKit.isPage(locked.moveId()) && caster.level() instanceof ServerLevel level) {
         CloverRevchiCombat.Cast var8 = null;

         for (CloverRevchiCombat.Cast c : CASTS) {
            if (c.caster == caster && c.start == locked.startTick() && c.moveId.equals(locked.moveId())) {
               var8 = c;
               break;
            }
         }

         if (var8 == null) {
            CloverRevchiKit.MoveSpec page = CloverRevchiKit.page(locked.moveId());
            var8 = new CloverRevchiCombat.Cast(caster, level, locked.moveId(), page, locked.startTick(), null, locked.aim(), locked.groundY());
            CASTS.add(var8);
            state(caster).hands = var8;
         }

         var8.launchOrigin = locked.origin();
         var8.launchYaw = locked.yaw();
         var8.launchPitch = locked.pitch();
         if (!var8.liveTrack) {
            var8.aim = clampAim(caster, locked.aim(), var8.reach());
         }

         if (var8.encounter != null) {
            var8.encounter.lock(locked);
         }

         var8.locked = true;
         if (caster instanceof Player && "revchi_iron_chain_binding".equals(var8.moveId) && !var8.liveTrack) {
            double gy = CloverCastService.ground(level, var8.aim);
            TellShape aimed = TellShape.circle(new Vec3(var8.aim.x, gy, var8.aim.z), var8.page.radius());
            TellShape shown = Tells.lock(caster, aimed, var8.start + var8.page.tellFrom());
            if (shown != aimed) {
               var8.aim = shown.origin();
            }
         }

         advanceCast(var8);
      }
   }

   public static boolean interrupt(LivingEntity caster, long startTick) {
      CloverRevchiCombat.State s = ACTORS.get(caster);
      if (s != null && s.hands != null && s.hands.start == startTick && !s.hands.stopped) {
         CloverRevchiCombat.Cast c = s.hands;
         advanceCast(c);
         int age = c.age();
         int commitTick = c.encounter != null && "revchi_iron_chain_binding".equals(c.moveId) ? c.page.encounterCommit() : c.page.commit();
         if (age < commitTick) {
            c.stopped = true;
            if (c.encounter != null) {
               c.encounter.spend("revchi_iron_chain_binding".equals(c.moveId) ? 1 : 31);
            }

            Tells.drop(caster);
            s.hands = null;
            CloverCastService.dropRevchi(caster, startTick, true);
            syncActor(caster, s);
            return true;
         } else {
            if ("revchi_pitless_viper".equals(c.moveId) && age < c.page.finalAt()) {
               c.convergenceDropped = true;
               if (c.encounter != null) {
                  c.encounter.spend(16);
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   public static void onStruggle(ServerPlayer player) {
      CloverRevchiCombat.State s = ACTORS.get(player);
      long now = now(player);
      if (s != null && s.boundUntil > now) {
         if (s.relayBind) {
            s.relayStruggled = true;
         }

         CombatState cs = CombatState.peek(player);
         if (cs != null && cs.clock.bound(now)) {
            s.boundUntil = Math.min(s.boundUntil, cs.clock.bindUntil);
            if (s.boundUntil <= now) {
               releaseBind(player, s, now, true, "struggle");
            } else {
               syncActor(player, s);
            }
         } else {
            releaseBind(player, s, now, true, "struggle");
         }
      }
   }

   public static void onDirectHit(LivingEntity attacker, LivingEntity victim, float damage, DamageSource source) {
      if (!internalChainDamage && !(damage <= 0.0F) && !source.is(REND)) {
         CloverRevchiCombat.State s = ACTORS.get(victim);
         long now = now(victim);
         if (s != null && s.boundUntil > now && s.boundBy != null) {
            if (!CloverLotusCombat.ally(s.boundBy, attacker)) {
               ClashContacts.Key key = new ClashContacts.Key(s.boundBy.getId(), "revchi_iron_chain_binding", s.boundCastStart, victim.getId());
               Vec3 centre = victim.getBoundingBox().getCenter();
               if (!"asta_returned_spell".equals(Combat.currentMove)
                  && SpellCancel.active(attacker)
                  && (Combat.ownHand(source) || Combat.currentMove.startsWith("asta_"))
                  && SpellCancel.touches(attacker, centre, centre, victim.getBbWidth() * 0.5 + 0.2)
                  && SpellCancel.cut((ServerLevel)victim.level(), s.boundBy, attacker, key, centre, false, true)) {
                  s.chainHp = 0.0F;
                  qaChainBreaks++;
                  releaseBind(victim, s, now, true, "anti_magic");
               } else {
                  s.chainHp = Math.max(0.0F, s.chainHp - damage);
                  if (s.chainHp <= 1.0E-4F) {
                     qaChainBreaks++;
                     releaseBind(victim, s, now, true, "broken");
                  } else {
                     syncActor(victim, s);
                  }
               }
            }
         }
      }
   }

   public static double beforeMeleeHit(LivingEntity attacker, LivingEntity victim, boolean guarded) {
      if (!guarded && victim.isAlive() && enemy(attacker, victim) && attacker instanceof ServerPlayer player && CloverSkills.enabled() && isRevchi(player)) {
         long now = now(victim);
         CloverRevchiCombat.State vs = ACTORS.get(victim);
         boolean ownsRead = vs != null && vs.manaReadUntil > now && vs.manaReadBy == player;
         if (!ownsRead) {
            return 0.0;
         } else {
            CloverRevchiCombat.State as = state(player);
            syncDurableCooldowns(player, as.skills, now);
            return RevchiSkillRules.beforeMeleeHit(CloverSkills.of(player), as.skills, now, true, false);
         }
      } else {
         return 0.0;
      }
   }

   public static void onMeleeHit(LivingEntity attacker, LivingEntity victim, boolean finisher) {
      if (isRevchi(attacker)) {
         long now = now(victim);
         if (attacker instanceof ServerPlayer player) {
            CloverRevchiCombat.State as = ACTORS.get(player);
            if (as == null || as.lastDirectHitVictim != victim || as.lastDirectHitTick != now) {
               return;
            }

            boolean dealtDamage = as.lastDirectHitTaken > 1.0E-4F;
            as.lastDirectHitVictim = null;
            if (!dealtDamage) {
               return;
            }

            SkillBuild build = CloverSkills.of(player);
            syncDurableCooldowns(player, as.skills, now);
            RevchiSkillRules.MeleeLandedResult landed = RevchiSkillRules.onMeleeHitLanded(
               build, as.skills, now, as.directHitRead, as.directHitGuarded, finisher, 0.0, manaOf(player), maxManaOf(player)
            );
            if (landed.closeAccountsRefund().credited() > 0.0) {
               int lock = RevchiSkillRules.wholeParam(build, "close_accounts", "revchi_close_accounts", "lockout_ticks", 180);
               creditMana(player, landed.closeAccountsRefund().credited());
               persistCooldown(player, "revchi_close_accounts", lock);
               emitRefundCue(player, "close_accounts_refund", victim.position());
            }
         }

         if (enemy(attacker, victim)) {
            if (attacker instanceof ServerPlayer player) {
               collectInterest(player, victim, now);
            }

            applyManaRead(attacker, victim, now, 0, false);
            if (finisher && rendStacks(victim, now) > 0 && victim.level() instanceof ServerLevel level) {
               double pop = CloverRevchiKit.finisherRendPop(rendStacks(victim, now), power(attacker));
               if (pop > 0.0) {
                  dealRendDamage(level, attacker, victim, (float)pop);
               }
            }
         }
      }
   }

   private static void collectInterest(ServerPlayer player, LivingEntity victim, long now) {
      CloverRevchiCombat.State as = ACTORS.get(player);
      CloverRevchiCombat.State vs = ACTORS.get(victim);
      if (as != null && vs != null && as.directHitRead && !as.directHitGuarded && vs.manaReadUntil > now && vs.manaReadBy == player) {
         double drained = RevchiSkillRules.collectingInterestDrain(CloverSkills.of(player), true, manaOf(victim), maxManaOf(victim), vs.readInterestDrained);
         if (!(drained <= 0.0)) {
            burnMana(victim, vs, drained);
            vs.readInterestDrained += drained;
            qaInterestDrained += drained;
            CloverSkills.cue(
               player, "collecting_interest", victim, new SkillCue(10, victim.position(), victim.getYRot(), false, Map.of("drained", Double.toString(drained)))
            );
            syncActor(victim, vs);
         }
      }
   }

   public static float reduceIncomingDamage(LivingEntity victim, @Nullable LivingEntity attacker, float damage, boolean periodic) {
      if (!periodic && !(damage <= 0.0F) && attacker != null && victim instanceof ServerPlayer player && CloverSkills.enabled()) {
         CloverRevchiCombat.State s = ACTORS.get(player);
         if (s != null && s.skills.tautWire != null) {
            long now = now(player);
            double reduction = RevchiSkillRules.onDirectHitTaken(CloverSkills.of(player), s.skills, now, attacker.getStringUUID(), damage, false);
            if (reduction <= 0.0) {
               return damage;
            } else {
               qaTautWires++;
               CloverSkills.cue(player, "taut_wire", player, new SkillCue(14, player.position(), player.yBodyRot, false, Map.of("sound", "wire_twang")));
               return (float)Math.max(0.0, damage - reduction);
            }
         } else {
            return damage;
         }
      } else {
         return damage;
      }
   }

   private static void beginSkillDamage(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide()) {
         DamageSource source = event.getSource();
         if (source.getEntity() instanceof ServerPlayer player && source.is(Combat.STRIKE) && isRevchi(player)) {
            CloverRevchiCombat.State as = state(player);
            CloverRevchiCombat.State vs = ACTORS.get(victim);
            as.directHitSource = source;
            as.directHitRead = vs != null && vs.manaReadUntil > now(victim) && vs.manaReadBy == player;
            as.directHitGuarded = false;
            as.lastDirectHitVictim = victim;
            as.lastDirectHitTick = now(victim);
            as.lastDirectHitTaken = 0.0F;
            as.pendingIronKnuckleBonus = 0.0;
            as.pendingPaidInFullBonus = 0.0;
            as.directGuardCountBefore = CombatState.guardedBlows(victim);
         }
      }
   }

   private static void onIncomingSkillDamage(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      DamageSource source = event.getSource();
      if (!victim.level().isClientSide() && source.getEntity() instanceof LivingEntity attacker) {
         long var7 = CombatState.guardedBlows(victim);
         CloverRevchiCombat.State as = ACTORS.get(attacker);
         if (as != null && as.directHitSource == source && !(event.getAmount() <= 0.0F)) {
            as.directHitGuarded = var7 > as.directGuardCountBefore;
            as.pendingIronKnuckleBonus = beforeMeleeHit(attacker, victim, as.directHitGuarded);
            as.pendingPaidInFullBonus = paidInFullBonus(attacker, victim, as, source);
            event.setAmount(event.getAmount() + (float)(as.pendingIronKnuckleBonus + as.pendingPaidInFullBonus));
         }
      }
   }

   private static void onPostSkillDamage(Post event) {
      DamageSource source = event.getSource();
      LivingEntity victim = event.getEntity();
      if (source.getEntity() instanceof ServerPlayer player) {
         CloverRevchiCombat.State as = ACTORS.get(player);
         if (as != null) {
            if (as.directHitSource == source) {
               as.directHitSource = null;
               as.lastDirectHitTaken = event.getInflictedDamage();
               if (as.lastDirectHitTaken > 1.0E-4F && as.pendingIronKnuckleBonus > 0.0) {
                  SkillBuild build = CloverSkills.of(player);
                  RevchiSkillRules.MeleeLandedResult landed = RevchiSkillRules.onMeleeHitLanded(
                     build, as.skills, now(victim), as.directHitRead, as.directHitGuarded, false, as.pendingIronKnuckleBonus, manaOf(player), maxManaOf(player)
                  );
                  if (landed.ironKnuckleTriggered()) {
                     qaIronKnuckles++;
                     int lock = RevchiSkillRules.wholeParam(build, "iron_knuckle", "revchi_iron_knuckle", "lockout_ticks", 180);
                     persistCooldown(player, "revchi_iron_knuckle", lock);
                     CloverSkills.cue(
                        player, "iron_knuckle", victim, new SkillCue(16, victim.position(), victim.getYRot(), false, Map.of("sound", "iron_knock"))
                     );
                  }
               }

               if (as.lastDirectHitTaken > 1.0E-4F && as.pendingPaidInFullBonus > 0.0) {
                  persistCooldown(player, "revchi_paid_in_full", RevchiSkillRules.onPaidInFullLanded(CloverSkills.of(player), as.skills, now(victim)));
                  qaPaidInFull++;
                  CloverSkills.cue(player, "paid_in_full", victim, new SkillCue(10, victim.position(), victim.getYRot(), false, Map.of()));
               }

               as.pendingIronKnuckleBonus = 0.0;
               as.pendingPaidInFullBonus = 0.0;
               as.nextMeleeFinisher = false;
            }
         }
      }
   }

   public static void meleeFinisherNext(ServerPlayer player, boolean finisher) {
      if (finisher || ACTORS.containsKey(player)) {
         state(player).nextMeleeFinisher = finisher;
      }
   }

   private static double paidInFullBonus(LivingEntity attacker, LivingEntity victim, CloverRevchiCombat.State as, DamageSource source) {
      if (as.nextMeleeFinisher
         && !as.directHitGuarded
         && as.directHitRead
         && Combat.ownHand(source)
         && attacker instanceof ServerPlayer player
         && CloverSkills.enabled()) {
         long now = now(victim);
         syncDurableCooldowns(player, as.skills, now);
         return RevchiSkillRules.paidInFullBonus(CloverSkills.of(player), as.skills, now, true, true, manaOf(victim), maxManaOf(victim), isExhausted(victim));
      } else {
         return 0.0;
      }
   }

   private static void onPreSkillDamage(Pre event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !(event.getNewDamage() <= 0.0F)) {
         DamageSource source = event.getSource();
         if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            boolean periodic = source.is(REND)
               || source.is(CloverMagnaCombat.BURN)
               || source.is(CloverSekkeCombat.VENOM)
               || source.is(CloverNoelleCombat.DROWN)
               || source.is(CloverLotusCombat.SMOKE)
               || source.is(DamageTypes.THORNS)
               || source.is(DamageTypes.ON_FIRE)
               || source.is(DamageTypes.IN_FIRE)
               || source.is(DamageTypes.HOT_FLOOR)
               || source.is(DamageTypes.WITHER)
               || source.is(DamageTypes.MAGIC)
               || source.is(DamageTypes.INDIRECT_MAGIC)
               || source.is(DamageTypes.STARVE)
               || source.is(DamageTypes.DROWN);
            if (source.getEntity() instanceof LivingEntity attacker && attacker != victim) {
               float adjusted = PartyLevel.skillReduction(victim, event.getNewDamage(), reduceIncomingDamage(victim, attacker, event.getNewDamage(), periodic));
               if (adjusted != event.getNewDamage()) {
                  event.setNewDamage(adjusted);
               }
            }
         }
      }
   }

   public static void death(LivingEntity dead) {
      long now = now(dead);
      CloverRevchiCombat.State ds = ACTORS.get(dead);
      if (ds != null) {
         if (ds.skills.releaseCast != null && !ds.skills.releaseCast.committed) {
            ds.skills.releaseCast = null;
            ds.ransomTarget = null;
         }

         if (ds.boundBy != null) {
            releaseBind(dead, ds, now, false, "target_died");
         }
      }

      for (Entry<LivingEntity, CloverRevchiCombat.State> entry : List.copyOf(ACTORS.entrySet())) {
         LivingEntity target = entry.getKey();
         CloverRevchiCombat.State s = entry.getValue();
         if (s.boundBy == dead && s.boundUntil > now) {
            releaseBind(target, s, now, false, "caster_died");
         }
      }

      forget(dead);
   }

   static int ordinarySlowRemaining(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s == null ? 0 : (int)Math.max(0L, s.dragSlowUntil - now(entity));
   }

   static void trimOrdinarySlow(LivingEntity entity, int trimTicks) {
      if (trimTicks > 0) {
         CloverRevchiCombat.State s = ACTORS.get(entity);
         if (s != null) {
            long now = now(entity);
            if (s.dragSlowUntil > now) {
               s.dragSlowUntil = Math.max(now, s.dragSlowUntil - trimTicks);
               if (s.dragSlowUntil <= now) {
                  s.dragSlowUntil = 0L;
               }

               syncActor(entity, s);
            }
         }
      }
   }

   public static void forget(LivingEntity entity) {
      long now = now(entity);

      for (CloverRevchiCombat.Cast c : CASTS) {
         if (c.caster == entity) {
            if (c.tellShown) {
               Tells.drop(entity);
               c.tellShown = false;
            }

            c.stopped = true;
         }
      }

      CASTS.removeIf(cx -> cx.caster == entity);

      for (int i = PENDING_RELAYS.size() - 1; i >= 0; i--) {
         CloverRevchiCombat.PendingRelay r = PENDING_RELAYS.get(i);
         if (r.caster == entity || r.primary == entity || r.target == entity) {
            PENDING_RELAYS.remove(i);
            if (r.caster instanceof ServerPlayer sp && sp.isAlive() && !sp.isRemoved()) {
               CloverSkills.endCue(sp, "second_link", r.target);
            }
         }
      }

      for (Entry<LivingEntity, CloverRevchiCombat.State> entry : List.copyOf(ACTORS.entrySet())) {
         LivingEntity target = entry.getKey();
         CloverRevchiCombat.State ts = entry.getValue();
         if (target != entity && ts.boundBy == entity && ts.boundUntil > now) {
            releaseBind(target, ts, now, false, "caster_left");
         }
      }

      CloverRevchiCombat.State s = ACTORS.get(entity);
      if (s != null && s.boundBy != null) {
         releaseBind(entity, s, now, false, "target_left");
      }

      ACTORS.remove(entity);
      if (s != null) {
         if (entity instanceof ServerPlayer sp && s.skills.releaseCast != null) {
            CloverSkills.endCue(sp, "revchi_loose_end_cast", sp);
         }

         clearEncounterBind(s);
         removeModifier(entity, SPEED);
         removeModifier(entity, DRAG_SLOW);
         CloverRevchiStatus.set(entity, CloverRevchiStatus.NONE);
      }
   }

   public static void clear() {
      CASTS.clear();
      PENDING_RELAYS.clear();
      ACTORS.clear();
      resetQa();
   }

   public static void tick() {
      ensureCombatBus();
      if (!CASTS.isEmpty() || !PENDING_RELAYS.isEmpty() || !ACTORS.isEmpty()) {
         advanceRansoms();

         for (CloverRevchiCombat.Cast c : List.copyOf(CASTS)) {
            if (!c.stopped && c.caster.isAlive() && !c.caster.isRemoved() && c.caster.level() == c.level) {
               CloverStats.recordSpell(c.caster);
               advanceCast(c);
               int endBeat = c.encounter != null && "revchi_iron_chain_binding".equals(c.moveId) ? c.page.beat("end") + 7 : c.page.beat("end");
               if (c.stopped || c.age() >= endBeat) {
                  c.stopped = true;
                  CASTS.remove(c);
               }
            } else {
               c.stopped = true;
               CASTS.remove(c);
            }
         }

         advanceRelays();

         for (Entry<LivingEntity, CloverRevchiCombat.State> entry : List.copyOf(ACTORS.entrySet())) {
            LivingEntity entity = entry.getKey();
            CloverRevchiCombat.State s = entry.getValue();
            if (!entity.isAlive()) {
               death(entity);
            } else if (entity.isRemoved()) {
               forget(entity);
            } else {
               tickActor(entity, s);
            }
         }
      }
   }

   private static void advanceRansoms() {
      for (Entry<LivingEntity, CloverRevchiCombat.State> entry : List.copyOf(ACTORS.entrySet())) {
         LivingEntity caster = entry.getKey();
         CloverRevchiCombat.State cs = entry.getValue();
         if (cs.skills.releaseCast != null) {
            if (caster instanceof ServerPlayer player) {
               ServerLevel now = player.level();
               if (now instanceof ServerLevel && isRevchi(player)) {
                  long nowx = now.getGameTime();
                  LivingEntity target = cs.ransomTarget;
                  CloverRevchiCombat.State ts = target != null ? ACTORS.get(target) : null;
                  RevchiSkillRules.ReleaseCast rel = cs.skills.releaseCast;
                  boolean stillPrimaryBound = target != null
                     && target.isAlive()
                     && target.level() == now
                     && ts != null
                     && ts.boundUntil > nowx
                     && !ts.relayBind
                     && ts.boundBy == player
                     && ts.boundCastStart == rel.bindingCastId;
                  boolean incapacitated = !player.isAlive() || isChainBound(player) || !HitStun.canAct(player) || cannotCast(player);
                  boolean validAtCommit = false;
                  Vec3 targetPos = target != null ? target.position() : Vec3.ZERO;
                  if (stillPrimaryBound && nowx >= rel.commitAt) {
                     Vec3 eye = player.getEyePosition();
                     boolean visible = clear(now, eye, target)
                        && CloverNoelleCombat.intercept(player, eye, target.getBoundingBox().getCenter(), "spell") == null;
                     validAtCommit = RevchiSkillRules.validRansomTarget(
                        cs.ransomBuild,
                        posArray(player.position()),
                        target.isAlive(),
                        visible,
                        enemy(player, target),
                        true,
                        false,
                        true,
                        ts.boundCastStart,
                        rel.bindingCastId,
                        posArray(targetPos)
                     );
                  }

                  RevchiSkillRules.ReleaseStepResult step = RevchiSkillRules.advanceRansom(
                     cs.ransomBuild,
                     cs.skills,
                     nowx,
                     posArray(player.position()),
                     incapacitated,
                     stillPrimaryBound,
                     validAtCommit,
                     posArray(targetPos),
                     manaOf(player),
                     maxManaOf(player)
                  );
                  if (step.kind() == RevchiSkillRules.ReleaseStepKind.CANCELLED) {
                     cs.ransomTarget = null;
                     CloverSkills.endCue(player, "revchi_loose_end_cast", player);
                  } else if (step.kind() == RevchiSkillRules.ReleaseStepKind.RECOVERED) {
                     cs.ransomTarget = null;
                  } else if (step.kind() == RevchiSkillRules.ReleaseStepKind.COMMITTED && target != null && ts != null) {
                     qaRansomCommits++;
                     int cd = RevchiSkillRules.wholeParam(cs.ransomBuild, "loose_end", "revchi_loose_end", "cooldown_ticks", 200);
                     persistCooldown(player, "revchi_loose_end", cd);
                     if (ts.manaSealBy == player && ts.manaSealCastStart == rel.bindingCastId && ts.manaSealUntil > nowx) {
                        ts.manaSealUntil = nowx;
                     }

                     releaseBind(target, ts, nowx, false, "loose_end");
                     double manaBeforeRefund = CloverMana.current(player);
                     if (step.manaRefund().credited() > 0.0) {
                        creditMana(player, step.manaRefund().credited());
                        emitRefundCue(player, "loose_end_refund", targetPos);
                     }

                     qaLastRansomRefund = CloverMana.current(player) - manaBeforeRefund;
                     partingCut(player, cs.ransomBuild, target, nowx);
                     double yawRad = Math.toRadians(player.yBodyRot);
                     double fx = -Math.sin(yawRad);
                     double fz = Math.cos(yawRad);
                     double rx = -fz;
                     Map<String, String> data = new LinkedHashMap<>();
                     data.put("castId", Long.toString(rel.bindingCastId));
                     data.put("fixed", "1");
                     data.put("casterX", Double.toString(player.getX()));
                     data.put("casterY", Double.toString(player.getY()));
                     data.put("casterZ", Double.toString(player.getZ()));
                     data.put("casterPalmX", Double.toString(player.getX() + fx * 0.65 + rx * 0.32));
                     data.put("casterPalmY", Double.toString(player.getY() + 1.28));
                     data.put("casterPalmZ", Double.toString(player.getZ() + fz * 0.65 + fx * 0.32));
                     data.put("sound", "loose_tail");
                     data.put("sound2", "wrist_drop");
                     data.put("sound2Delay", "2");
                     CloverSkills.cue(player, "loose_release", target, new SkillCue(16, targetPos, target.yBodyRot, false, data));
                  }
                  continue;
               }
            }

            if (caster instanceof ServerPlayer sp) {
               CloverSkills.endCue(sp, "revchi_loose_end_cast", sp);
            }

            cs.skills.releaseCast = null;
            cs.ransomTarget = null;
         }
      }
   }

   private static void partingCut(ServerPlayer player, SkillBuild build, LivingEntity target, long now) {
      RevchiSkillRules.PartingCut cut = RevchiSkillRules.partingCut(build);
      if (cut != null && target.isAlive()) {
         long guardsBefore = CombatState.guardedBlows(target);
         float health = target.getHealth() + target.getAbsorptionAmount();
         boolean landed = Combat.strike(
            player, target, new Strike((float)(cut.damageHp() * power(player)), -1, 0.0, Strike.Kind.MOVE, 0.0, target.position()), "revchi_loose_end", now
         );
         boolean dealt = landed && (health - target.getHealth() - target.getAbsorptionAmount() > 1.0E-4F || !target.isAlive());
         if (dealt) {
            if (CombatState.guardedBlows(target) == guardsBefore && target.isAlive()) {
               addRendStack(player, target, cut.rendStacks(), now);
            }

            qaPartingCuts++;
            CloverSkills.cue(
               player,
               "parting_cut",
               target,
               new SkillCue(14, target.position(), target.yBodyRot, false, Map.of("rend", Integer.toString(rendStacks(target, now))))
            );
         }
      }
   }

   private static void advanceRelays() {
      for (int i = PENDING_RELAYS.size() - 1; i >= 0; i--) {
         CloverRevchiCombat.PendingRelay r = PENDING_RELAYS.get(i);
         long now = r.level.getGameTime();
         CloverRevchiCombat.State ps = ACTORS.get(r.primary);
         boolean held = r.caster.isAlive()
            && r.caster.level() == r.level
            && r.primary.isAlive()
            && r.primary.level() == r.level
            && ps != null
            && ps.boundUntil > now
            && !ps.relayBind
            && ps.boundBy == r.caster
            && ps.boundCastStart == r.plan.castId();
         if (held && now < r.plan.impactAt()) {
            CloverStats.recordSpell(r.caster);
         } else {
            PENDING_RELAYS.remove(i);
            if (r.caster instanceof ServerPlayer sp) {
               CloverSkills.endCue(sp, "second_link", r.target);
            }

            RevchiSkillRules.RelayCandidate targetNow = buildRelayCandidate(r.level, r.caster, r.primary, r.target, now);
            RevchiSkillRules.RelayResolution resolution = RevchiSkillRules.resolveRelay(r.plan, held, targetNow);
            if (!resolution.caught()) {
               qaRelayMisses++;
               if (r.caster instanceof ServerPlayer sp) {
                  emitRelayMissCue(sp, r, now, resolution.reason());
               }
            } else {
               Vec3 ringPos = new Vec3(r.plan.ringGround()[0], r.plan.ringGround()[1], r.plan.ringGround()[2]);
               double bindRad = r.plan.radius() + r.target.getBbWidth() * 0.5 + 0.25;
               if (!Binds.bind(r.caster, r.target, ringPos, bindRad, r.plan.rootTicks(), r.caster instanceof Player)) {
                  if (r.caster instanceof ServerPlayer sp) {
                     emitRelayMissCue(sp, r, now, "miss");
                  }
               } else {
                  qaRelayCatches++;
                  CloverRevchiCombat.State ts = state(r.target);
                  ts.boundUntil = now + r.plan.rootTicks();
                  ts.bindDuration = r.plan.rootTicks();
                  ts.chainHp = (float)r.plan.breakHp();
                  ts.boundBy = r.caster;
                  ts.boundCastStart = r.plan.castId();
                  ts.relayBind = true;
                  ts.relayStruggled = false;
                  ts.relayPlan = r.plan;
                  ts.relayCasterPos = r.casterPosAtWarn;
                  ts.relayPrimaryPos = r.primary.isAlive()
                     ? r.primary.position()
                     : new Vec3(r.plan.originGround()[0], r.plan.originGround()[1], r.plan.originGround()[2]);
                  ts.relayPrimaryEntityId = r.primary.getId();
                  ts.bindBuild = r.build;
                  HitStun.guard(r.target, 0L);
                  syncActor(r.target, ts);
                  if (r.caster instanceof ServerPlayer sp) {
                     emitRelayHeldCue(sp, r, now);
                     CloverRevchiCombat.State cs = state(sp);
                     syncDurableCooldowns(sp, cs.skills, now);
                     RevchiSkillRules.RefundResult spare = RevchiSkillRules.onRelayCatch(
                        r.build, cs.skills, now, r.plan.castId(), now - r.plan.start(), manaOf(sp), maxManaOf(sp)
                     );
                     if (spare.credited() > 0.0) {
                        int lock = RevchiSkillRules.wholeParam(r.build, "spare_loop", "revchi_spare_loop", "lockout_ticks", 200);
                        creditMana(sp, spare.credited());
                        persistCooldown(sp, "revchi_spare_loop", lock);
                        emitRefundCue(sp, "spare_loop_refund", r.target.position());
                     }
                  }
               }
            }
         }
      }
   }

   private static void advanceCast(CloverRevchiCombat.Cast c) {
      int nowAge = c.age();
      if (c.encounter != null) {
         c.encounter.soundTick(c.level.getGameTime());
      }

      if (!c.liveTrack && !c.locked && c.aimSupplier != null && nowAge < c.page.commit()) {
         Vec3 fresh = c.aimSupplier.get();
         if (fresh != null) {
            c.aim = clampAim(c.caster, fresh, c.reach());
         }
      }

      while (c.lastAge < nowAge && !c.stopped) {
         c.lastAge++;
         int age = c.lastAge;
         if (c.encounter != null) {
            if (c.locked) {
               for (RevchiChainSweep.Contact<LivingEntity> hit : c.encounter.contacts(c.level, age, c.viperTarget)) {
                  if (c.encounter.consume(hit)) {
                     if ("revchi_iron_chain_binding".equals(c.moveId)) {
                        applyBindingImpact(c, hit.victim());
                     } else if (hit.bit() == 16) {
                        applyViperFinal(c, hit.victim());
                     } else {
                        applyViperRake(c, hit.strand(), hit.victim());
                     }
                  }
               }
            }

            List<Integer> encTugs = "revchi_iron_chain_binding".equals(c.moveId) ? c.page.encounterTugs() : c.page.tugs();
            if (encTugs != null && encTugs.contains(age)) {
               resolveBindingTug(c);
            }
         } else if (!"revchi_iron_chain_binding".equals(c.moveId)) {
            if ("revchi_pitless_viper".equals(c.moveId)) {
               if (age == c.page.commit()) {
                  c.sneakAtCommit = c.caster.isShiftKeyDown();
               }

               if (c.page.rakes() != null) {
                  int rakeIdx = c.page.rakes().indexOf(age);
                  if (rakeIdx >= 0) {
                     resolveViperRake(c, rakeIdx);
                  }
               }

               if (age == c.page.finalAt() && !c.convergenceDropped) {
                  resolveViperFinal(c);
               }
            }
         } else {
            int homingEnd = c.page.effectiveHomingEnd();
            if (c.liveTrack && age <= homingEnd) {
               stepBindingTracking(c, age, homingEnd);
            } else if (c.liveTrack && age > homingEnd) {
               c.homingLocked = true;
            }

            if (age >= c.page.tellFrom() && age < c.page.impact()) {
               if (c.liveTrack) {
                  publishBindingTell(c, age, homingEnd);
               } else if (age == c.page.tellFrom()) {
                  double gy = CloverCastService.ground(c.level, c.aim);
                  c.tellGroundY = gy;
                  Tells.show(c.caster, TellShape.circle(new Vec3(c.aim.x, gy, c.aim.z), c.page.radius()), Math.max(1, c.page.impact() - c.page.tellFrom()));
               }
            }

            if (age == c.page.impact()) {
               resolveBindingImpact(c);
            }

            if (c.page.tugs() != null && c.page.tugs().contains(age)) {
               resolveBindingTug(c);
            }
         }
      }
   }

   private static void stepBindingTracking(CloverRevchiCombat.Cast c, int age, int homingEnd) {
      CloverRevchiKit.AimSpec cfg = c.page.aim();
      if (cfg != null) {
         double reach = c.reach();
         Vec3 eye = c.caster.getEyePosition();
         Vec3 unclampedAim = c.aimSupplier != null ? c.aimSupplier.get() : null;
         Vec3 rawAim = unclampedAim != null ? clampAim(c.caster, unclampedAim, reach) : null;
         if (!c.coverBlocked && !c.homingLocked) {
            if (c.trackedTarget != null) {
               boolean stillVis = c.trackedTarget.isAlive()
                  && c.trackedTarget.level() == c.level
                  && enemy(c.caster, c.trackedTarget)
                  && c.trackedTarget.position().subtract(c.caster.position()).horizontalDistance() <= reach + 1.0E-8
                  && hasBindingSight(c.level, c.caster, eye, c.trackedTarget);
               if (!stillVis) {
                  if (age >= c.page.tellFrom()) {
                     c.coverBlocked = true;
                     c.homingLocked = true;
                  } else {
                     c.trackedTarget = null;
                     c.smoothVel = null;
                  }
               }
            }

            if (!c.coverBlocked) {
               boolean inFlight = age >= c.page.commit();
               if (!inFlight) {
                  Vec3 dir = unclampedAim != null && unclampedAim.distanceToSqr(eye) > 1.0E-8 ? unclampedAim.subtract(eye) : c.caster.getLookAngle();
                  LivingEntity next = acquireVisible(c, eye, dir, reach, cfg);
                  if (next != c.trackedTarget) {
                     c.trackedTarget = next;
                     c.smoothVel = null;
                  }
               }

               double maxTurn = inFlight ? cfg.flightTurnDeg() : cfg.windupTurnDeg();
               double maxRadial = inFlight ? cfg.flightRadial() : cfg.windupRadial();
               double maxLat = inFlight ? cfg.flightLatMax() : cfg.windupLatMax();
               if (c.trackedTarget != null) {
                  Vec3 curPos = c.trackedTarget.position();
                  int rev = ((DiscontinuousMovement)c.trackedTarget).blockclover$movementRevision();
                  CloverRevchiCombat.PosSample prev = c.prevPositions.get(c.trackedTarget.getUUID());
                  Vec3 prevPos = prev != null && prev.revision() == rev ? prev.pos() : c.trackedTarget.oldPosition();
                  c.smoothVel = RevchiBindingAimRules.smoothTargetVelocity(c.smoothVel, curPos, prevPos, cfg.velSmooth());
                  Vec3 desired = RevchiBindingAimRules.bindingDesiredAim(
                     c.caster.position(), curPos, c.smoothVel, cfg.leadTicks(), cfg.leadMax(), c.page.leadStopGap(), reach
                  );
                  c.aim = RevchiBindingAimRules.bendBindingAim(c.caster.position(), c.aim, desired, maxTurn, maxRadial, maxLat, cfg.vertMax(), reach);
                  c.tellGroundY = CloverCastService.ground(c.level, curPos);
               } else if (!inFlight && rawAim != null) {
                  c.aim = RevchiBindingAimRules.bendBindingAim(c.caster.position(), c.aim, rawAim, maxTurn, maxRadial * 1.4, maxLat * 1.6, cfg.vertMax(), reach);
                  c.tellGroundY = CloverCastService.ground(c.level, c.aim);
               }
            }
         }

         c.prevPositions.clear();
         if (c.trackedTarget != null) {
            c.prevPositions
               .put(
                  c.trackedTarget.getUUID(),
                  new CloverRevchiCombat.PosSample(c.trackedTarget.position(), ((DiscontinuousMovement)c.trackedTarget).blockclover$movementRevision())
               );
         }

         if (age >= homingEnd || c.coverBlocked) {
            c.homingLocked = true;
         }
      }
   }

   @Nullable
   private static LivingEntity acquireVisible(CloverRevchiCombat.Cast c, Vec3 eye, Vec3 dir, double reach, CloverRevchiKit.AimSpec cfg) {
      Vec3 feet = c.caster.position();
      AABB box = c.caster.getBoundingBox().inflate(reach + 2.0, 24.0, reach + 2.0);
      List<LivingEntity> nearby = c.level
         .getEntitiesOfClass(LivingEntity.class, box, e -> enemy(c.caster, e) && e.position().subtract(feet).horizontalDistance() <= reach + 1.0E-8);
      nearby.sort(Comparator.comparingDouble(e -> e.distanceToSqr(c.caster)));
      if (nearby.size() > 32) {
         nearby = nearby.subList(0, 32);
      }

      Map<Integer, LivingEntity> byId = new HashMap<>(nearby.size());
      List<RevchiBindingAimRules.Candidate> candidates = new ArrayList<>(nearby.size());

      for (LivingEntity e : nearby) {
         byId.put(e.getId(), e);
         candidates.add(new RevchiBindingAimRules.Candidate(e.getId(), e.position(), e.getBbHeight(), true));
      }

      for (int t = 0; t < 8; t++) {
         int id = RevchiBindingAimRules.acquireBindingTarget(feet, eye, dir, reach, candidates, cfg);
         LivingEntity pick = id >= 0 ? byId.get(id) : null;
         if (pick == null || hasBindingSight(c.level, c.caster, eye, pick)) {
            return pick;
         }

         candidates.replaceAll(k -> k.id() == id ? new RevchiBindingAimRules.Candidate(k.id(), k.pos(), k.height(), false) : k);
      }

      return null;
   }

   private static void publishBindingTell(CloverRevchiCombat.Cast c, int age, int homingEnd) {
      if (!c.homingLocked || !c.lastSentLocked) {
         boolean shouldPublish = age == c.page.tellFrom() || age <= homingEnd || c.homingLocked;
         if (shouldPublish) {
            boolean airborne = RevchiBindingAimRules.isAirborneTell(c.aim.y, c.tellGroundY);
            TellShape shape = TellShape.circle(airborne ? c.aim : new Vec3(c.aim.x, c.tellGroundY, c.aim.z), c.page.radius());
            TellShape shown;
            if (!c.tellShown) {
               c.tellStartTick = c.start + c.page.tellFrom();
               int totalTicks = Math.max(1, c.page.impact() - c.page.tellFrom());
               shown = airborne
                  ? Tells.followAir(c.caster, shape, c.tellStartTick, totalTicks, c.start + homingEnd)
                  : Tells.follow(c.caster, shape, c.tellStartTick, totalTicks, c.start + homingEnd);
               c.tellShown = true;
               if (c.homingLocked) {
                  shown = Tells.lock(c.caster, shape, c.tellStartTick, airborne);
               }
            } else if (c.homingLocked) {
               shown = Tells.lock(c.caster, shape, c.tellStartTick, airborne);
            } else {
               int totalTicks = Math.max(1, (int)(c.start + c.page.impact() - c.tellStartTick));
               shown = airborne
                  ? Tells.followAir(c.caster, shape, c.tellStartTick, totalTicks, c.start + homingEnd)
                  : Tells.follow(c.caster, shape, c.tellStartTick, totalTicks, c.start + homingEnd);
            }

            if (shown != shape) {
               TellPayload told = Tells.active(c.caster);
               c.aim = shown.origin();
               c.tellGroundY = told != null && told.airborne() ? CloverCastService.ground(c.level, c.aim) : c.aim.y;
            }

            boolean skipCommitDuplicate = age == c.page.commit() && !c.locked && !c.homingLocked;
            if (!skipCommitDuplicate) {
               Vec3 origin = c.launchOrigin != null ? c.launchOrigin : c.caster.position();
               Vec3 delta = c.aim.subtract(origin);
               float yaw = delta.horizontalDistanceSqr() < 1.0E-8 ? c.caster.getYRot() : CloverAimMath.rotation(delta)[0];
               Vec3 eyeToAim = c.aim.subtract(c.caster.getEyePosition());
               float pitch = eyeToAim.lengthSqr() < 1.0E-8 ? c.caster.getXRot() : CloverAimMath.rotation(eyeToAim)[1];
               CloverCastService.relock(c.caster, new CastAimPayload(c.caster.getId(), c.start, yaw, pitch, c.aim, c.tellGroundY, false, origin));
            }

            c.lastSentLocked = c.homingLocked;
         }
      }
   }

   private static boolean hasBindingSight(ServerLevel level, LivingEntity caster, Vec3 eye, LivingEntity target) {
      return clear(level, eye, target) && CloverNoelleCombat.intercept(caster, eye, target.getBoundingBox().getCenter(), "spell") == null;
   }

   private static void resolveBindingImpact(CloverRevchiCombat.Cast c) {
      Tells.drop(c.caster);
      c.tellShown = false;
      LivingEntity victim = c.liveTrack
         ? pickBindingTarget(
            c.level,
            c.caster,
            c.aim,
            c.tellGroundY,
            c.page.radius(),
            c.page.height(),
            c.page.effectiveAirHeight(),
            c.page.effectiveHeightBelow(),
            c.trackedTarget
         )
         : pickTarget(c.level, c.caster, c.aim, c.page.radius(), c.page.height(), null);
      if (victim == null) {
         qaBindOutcome = "no target in the chains";
         c.boundProp = practiceContact(c, c.page.radius());
         if (c.boundProp == null) {
            recoil(c);
         }
      } else {
         applyBindingImpact(c, victim);
      }
   }

   private static void applyBindingImpact(CloverRevchiCombat.Cast c, LivingEntity victim) {
      long now = c.level.getGameTime();
      float contactDmg = (float)(c.page.contactDamage() * power(c.caster));
      internalChainDamage = true;

      try {
         boolean landed = Combat.strike(c.caster, victim, new Strike(contactDmg, -1, 0.0, Strike.Kind.MOVE, 0.0, c.aim), "revchi_iron_chain_binding", c.start);
         qaBindOutcome = landed ? "struck" : "strike refused";
         if (!landed) {
            recoil(c);
            return;
         }

         c.boundTarget = victim;
      } finally {
         internalChainDamage = false;
      }

      if (!victim.isAlive()) {
         applyManaRead(c.caster, victim, now, 0);
      } else if (CloverNoelleCombat.boss(victim)) {
         applyManaRead(c.caster, victim, now, 0);
         applyBossDragSlow(victim, now);
         applyManaSeal(c.caster, victim, CloverRevchiKit.DATA.seal().bossTicks(), now, c.start);
         if (c.caster instanceof Player) {
            showBindResist(victim, now);
         }

         qaBindOutcome = "boss: resisted";
      } else {
         applyManaSeal(c.caster, victim, CloverRevchiKit.DATA.seal().ticks(), now, c.start);
         CloverRevchiCombat.State vs = state(victim);
         if (vs.immuneUntil <= now && vs.boundUntil <= now) {
            int bindTicks = CloverRevchiKit.DATA.bind().ticks();
            Vec3 bindCenter = victim.position();
            if (Binds.bind(c.caster, victim, bindCenter, c.page.radius() + victim.getBbWidth() * 0.5 + 0.25, bindTicks, c.caster instanceof Player)) {
               int readBonus = RevchiSkillRules.bindingReadBonusTicks(c.build, false, false);
               applyManaRead(c.caster, victim, now, readBonus);
               vs.boundUntil = now + bindTicks;
               vs.bindDuration = bindTicks;
               vs.chainHp = (float)CloverRevchiKit.DATA.bind().breakHp();
               vs.boundBy = c.caster;
               vs.boundCastStart = c.start;
               vs.relayBind = false;
               vs.relayStruggled = false;
               vs.relayPlan = null;
               vs.bindBuild = c.build;
               state(c.caster).skills.lastBinding = c.receipt;
               if (c.encounter != null) {
                  c.encounter.bind(victim);
                  c.encounter.contactSound(victim, c.page.encounterImpact());
               } else if (c.liveTrack) {
                  Vec3 origin = c.launchOrigin != null ? c.launchOrigin : c.caster.position();
                  double victimGround = CloverCastService.ground(c.level, bindCenter);
                  CloverCastService.relock(
                     c.caster, new CastAimPayload(c.caster.getId(), c.start, c.launchYaw, c.launchPitch, bindCenter, victimGround, false, origin)
                  );
               }

               HitStun.guard(victim, 0L);
               if (c.caster instanceof ServerPlayer sp && CloverSkills.enabled()) {
                  int holdRemaining = (int)Math.max(1L, vs.boundUntil - now);
                  CloverSkills.cue(
                     sp,
                     "revchi_primary_bind_hold",
                     victim,
                     new SkillCue(holdRemaining + 10, victim.position(), victim.yBodyRot, false, Map.of("castStart", Long.toString(c.start)))
                  );
                  if (!c.build.isEmpty()) {
                     scheduleRelayForPrimary(sp, c, victim, vs, now);
                     if (RevchiSkillRules.active(c.build, "loose_end")) {
                        CloverSkills.cue(
                           sp,
                           "loose_wrist",
                           victim,
                           new SkillCue(holdRemaining, victim.position(), victim.yBodyRot, false, Map.of("castId", Long.toString(c.start)))
                        );
                     }
                  }
               }

               syncActor(victim, vs);
               qaBindOutcome = "bound";
            } else {
               applyManaRead(c.caster, victim, now, 0);
               if (c.caster instanceof Player) {
                  qaBindOutcome = "bind refused: "
                     + (qaArmoured(victim) ? "breakout armour" : (Binds.isBound(victim) ? "bound by another move" : "bind grace or out of range"));
                  showBindResist(victim, now);
               }

               recoil(c);
            }
         } else {
            applyManaRead(c.caster, victim, now, 0);
            qaBindOutcome = vs.boundUntil > now ? "already chain-bound" : "bind-immune";
            syncActor(victim, vs);
            recoil(c);
         }
      }
   }

   private static void recoil(CloverRevchiCombat.Cast c) {
      if (c.caster instanceof ServerPlayer player && c.encounter == null && RevchiSkillRules.active(c.build, "recoiling_chains")) {
         long now = c.level.getGameTime();
         long readyAt = c.start + CloverRevchiKit.cooldown(player, "revchi_iron_chain_binding");
         long next = RevchiSkillRules.recoiledReadyAt(c.build, now, readyAt);
         if (next < readyAt) {
            qaLastRecoilCut = (int)(readyAt - next);
            Identifier group = BlockClover.id("revchi_iron_chain_binding");
            if (next <= now) {
               player.getCooldowns().removeCooldown(group);
            } else {
               player.getCooldowns().addCooldown(group, (int)(next - now));
            }

            qaRecoils++;
         }
      }
   }

   private static void scheduleRelayForPrimary(
      ServerPlayer sp, CloverRevchiCombat.Cast c, LivingEntity primary, CloverRevchiCombat.State primaryState, long now
   ) {
      if (RevchiSkillRules.active(c.build, "second_link")) {
         CloverRevchiCombat.State cs = state(sp);
         syncDurableCooldowns(sp, cs.skills, now);
         double maxSearch = Math.max(2.25, 2.8) + 1.0;
         AABB box = primary.getBoundingBox().inflate(maxSearch, maxSearch, maxSearch);
         List<RevchiSkillRules.RelayCandidate> candidates = new ArrayList<>();
         Map<String, LivingEntity> byId = new HashMap<>();

         for (LivingEntity e : c.level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (e != primary && e != sp && e.isAlive()) {
               RevchiSkillRules.RelayCandidate rc = buildRelayCandidate(c.level, sp, primary, e, now);
               if (rc != null) {
                  candidates.add(rc);
                  byId.put(rc.id(), e);
               }
            }
         }

         double primaryGround = CloverCastService.ground(c.level, primary.position());
         RevchiSkillRules.RelayPlan plan = RevchiSkillRules.scheduleRelay(
            c.build, cs.skills, now, sp.getStringUUID(), c.start, primary.getStringUUID(), posArray(primary.position()), primaryGround, candidates
         );
         if (plan != null) {
            LivingEntity secondary = byId.get(plan.targetId());
            if (secondary != null) {
               qaRelayWarns++;
               int lock = RevchiSkillRules.wholeParam(c.build, "second_link", "revchi_second_link", "lockout_ticks", 200);
               persistCooldown(sp, "revchi_second_link", lock);
               if (plan.primaryRootCostTicks() > 0) {
                  primaryState.boundUntil = Math.max(now + 1L, primaryState.boundUntil - plan.primaryRootCostTicks());
                  primaryState.bindDuration = Math.max(1, primaryState.bindDuration - plan.primaryRootCostTicks());
                  CombatState pcs = CombatState.peek(primary);
                  if (pcs != null && pcs.clock.bindUntil > primaryState.boundUntil) {
                     pcs.clock.bindUntil = primaryState.boundUntil;
                     pcs.clock.bindFreeUntil = Math.min(pcs.clock.bindFreeUntil, primaryState.boundUntil + CloverRevchiKit.DATA.bind().immune());
                     if (primary instanceof ServerPlayer vp) {
                        PacketDistributor.sendToPlayer(vp, new ControlLockPayload(1, (int)Math.max(0L, pcs.clock.bindUntil - now)), new CustomPacketPayload[0]);
                     }
                  }
               }

               Vec3 casterWarnPos = sp.position();
               PENDING_RELAYS.add(new CloverRevchiCombat.PendingRelay(plan, sp, primary, secondary, c.level, c.build, casterWarnPos));
               Map<String, String> data = relayCueData(plan, primary.getId(), casterWarnPos, primary.position());
               data.put("sound", "relay_depart");
               CloverSkills.cue(
                  sp,
                  "second_link",
                  secondary,
                  new SkillCue(
                     (int)(plan.impactAt() - plan.start()),
                     new Vec3(plan.ringGround()[0], plan.ringGround()[1], plan.ringGround()[2]),
                     secondary.getYRot(),
                     false,
                     data
                  )
               );
            }
         }
      }
   }

   @Nullable
   private static RevchiSkillRules.RelayCandidate buildRelayCandidate(ServerLevel level, LivingEntity caster, LivingEntity primary, LivingEntity e, long now) {
      if (e != null && e.isAlive() && e.level() == level) {
         CloverRevchiCombat.State es = ACTORS.get(e);
         boolean hostile = enemy(caster, e);
         boolean visible = hostile
            && clear(level, primary.getBoundingBox().getCenter(), e)
            && CloverNoelleCombat.intercept(caster, primary.getBoundingBox().getCenter(), e.getBoundingBox().getCenter(), "spell") == null;
         boolean boss = CloverNoelleCombat.boss(e);
         boolean armoured = qaArmoured(e);
         CombatState cs = CombatState.peek(e);
         boolean bindImmune = es != null && es.immuneUntil > now || cs != null && cs.clock.bindFreeUntil > now;
         boolean alreadyBound = Binds.isBound(e) || es != null && es.boundUntil > now;
         double groundY = CloverCastService.ground(level, e.position());
         return new RevchiSkillRules.RelayCandidate(
            e.getStringUUID(), posArray(e.position()), groundY, hostile, visible, boss, armoured, bindImmune, alreadyBound
         );
      } else {
         return null;
      }
   }

   private static void showBindResist(LivingEntity victim, long now) {
      CloverRevchiCombat.State vs = state(victim);
      vs.immuneUntil = Math.max(vs.immuneUntil, now + CloverRevchiKit.DATA.bind().immune());
      syncActor(victim, vs);
   }

   private static void resolveBindingTug(CloverRevchiCombat.Cast c) {
      if (c.boundProp != null
         && c.caster instanceof ServerPlayer player
         && c.boundProp.isAlive()
         && c.boundProp.level() == c.level
         && c.boundProp.visibleFrom(player)
         && practiceInArea(c, c.boundProp, c.page.radius())) {
         QuestTargets.onSpellContact(player, c.boundProp);
      }

      LivingEntity victim = c.boundTarget;
      if (victim != null && victim.isAlive() && victim.level() == c.level) {
         if (c.encounter == null || RevchiEncounterCast.eligible(c.caster, victim)) {
            CloverRevchiCombat.State vs = ACTORS.get(victim);
            long now = c.level.getGameTime();
            if (vs != null && vs.boundUntil > now && vs.boundBy == c.caster && vs.boundCastStart == c.start && !vs.relayBind) {
               float tugDmg = (float)(c.page.tugDamage() * power(c.caster));
               internalChainDamage = true;

               try {
                  float health = victim.getHealth();
                  long guards = CombatState.guardedBlows(victim);
                  boolean landed = Combat.strike(
                     c.caster, victim, new Strike(tugDmg, -1, 0.0, Strike.Kind.MOVE, 0.0, null), "revchi_iron_chain_binding", c.start
                  );
                  if (c.encounter != null && landed && victim.getHealth() < health && guards == CombatState.guardedBlows(victim)) {
                     c.encounter.contactSound(victim, c.lastAge);
                  }
               } finally {
                  internalChainDamage = false;
               }
            }
         }
      }
   }

   private static void resolveViperRake(CloverRevchiCombat.Cast c, int rakeIdx) {
      LivingEntity victim = pickTarget(c.level, c.caster, c.aim, c.page.rakeRadius(), c.page.height(), c.viperTarget);
      if (victim == null) {
         practiceContact(c, c.page.rakeRadius());
      } else {
         applyViperRake(c, rakeIdx, victim);
      }
   }

   private static void applyViperRake(CloverRevchiCombat.Cast c, int rakeIdx, LivingEntity victim) {
      long now = c.level.getGameTime();
      long guardsBefore = CombatState.guardedBlows(victim);
      CloverRevchiCombat.State vs = ACTORS.get(victim);
      boolean marked = vs != null && vs.manaReadUntil > now && vs.manaReadBy == c.caster && !isGuardingAgainst(c.caster, victim, now);
      double cutBonus = RevchiSkillRules.measuredCutsBonus(c.build, marked);
      float dmg = (float)((c.page.rakeDamage() + cutBonus) * power(c.caster));
      float health = victim.getHealth() + victim.getAbsorptionAmount();
      boolean landed = Combat.strike(
         c.caster, victim, new Strike(dmg, rakeIdx == 0 ? 7 : -1, 0.0, Strike.Kind.MOVE, 0.0, c.aim), "revchi_pitless_viper", c.start
      );
      if (landed && !(health - victim.getHealth() - victim.getAbsorptionAmount() <= 1.0E-4F)) {
         if (cutBonus > 0.0) {
            qaMeasuredCuts++;
         }

         c.viperTarget = victim;
         if (rakeIdx >= 0 && rakeIdx < c.rakeHits.length) {
            c.rakeHits[rakeIdx] = true;
         }

         applyManaRead(c.caster, victim, now, 0);
         boolean guarded = CombatState.guardedBlows(victim) > guardsBefore;
         if (c.encounter != null && !guarded && victim.getHealth() < health) {
            c.encounter.contactSound(victim, c.page.rakes().get(rakeIdx));
         }

         if (landed && !guarded && victim.isAlive()) {
            c.rakesLanded++;
            if (c.rakesLanded % 2 == 0) {
               addRendStack(c.caster, victim, 1, now);
            }
         }
      }
   }

   private static void resolveViperFinal(CloverRevchiCombat.Cast c) {
      LivingEntity victim = pickTarget(c.level, c.caster, c.aim, c.page.finalRadius(), c.page.height(), c.viperTarget);
      if (victim == null) {
         practiceContact(c, c.page.finalRadius());
      } else {
         applyViperFinal(c, victim);
      }
   }

   private static void applyViperFinal(CloverRevchiCombat.Cast c, LivingEntity victim) {
      long now = c.level.getGameTime();
      CloverRevchiCombat.State vs = state(victim);
      CloverRevchiCombat.State cs = state(c.caster);
      if (c.caster instanceof ServerPlayer sp) {
         syncDurableCooldowns(sp, cs.skills, now);
      }

      boolean guarded = isGuardingAgainst(c.caster, victim, now);
      boolean boundOrSealed = vs.boundUntil > now && !vs.relayBind || vs.manaSealUntil > now;
      boolean alreadyRead = vs.manaReadUntil > now && vs.manaReadBy == c.caster;
      int existingRend = rendStacks(victim, now);
      double manaShare = currentManaShare(victim, vs);
      boolean exhausted = isExhausted(victim);
      double totalRaw = c.page.finalDamage();
      boolean sealedExec = !guarded && boundOrSealed;
      if (sealedExec) {
         totalRaw += CloverRevchiKit.sealedExecutionBonus(true, existingRend);
      }

      if (!guarded) {
         double predBonus = CloverRevchiKit.lowManaPredationBonus(vs.manaReadUntil > now, manaShare, exhausted);
         if (predBonus > 0.0) {
            totalRaw += predBonus;
            qaPredations++;
         }
      }

      RevchiSkillRules.ViperBeforeResult debtBefore = RevchiSkillRules.beforeViperConvergence(
         c.build, cs.skills, now, guarded, existingRend, c.sneakAtCommit, sealedExec
      );
      totalRaw += debtBefore.bonusHp();
      long guardsBefore = CombatState.guardedBlows(victim);
      float dmg = (float)(totalRaw * power(c.caster));
      float health = victim.getHealth() + victim.getAbsorptionAmount();
      HitFeelKey.lastContact(c.caster);
      boolean landed = Combat.strike(c.caster, victim, new Strike(dmg, 7, 0.15, Strike.Kind.MOVE, 0.0, c.aim), "revchi_pitless_viper", c.start);
      boolean actualGuarded = CombatState.guardedBlows(victim) > guardsBefore;
      boolean dealtDamage = landed && (health - victim.getHealth() - victim.getAbsorptionAmount() > 1.0E-4F || !victim.isAlive());
      if (c.encounter != null) {
         if (!landed) {
            return;
         }

         if (victim.getHealth() < health && !actualGuarded) {
            c.encounter.contactSound(victim, c.page.finalAt());
         }
      }

      if (dealtDamage && sealedExec && !actualGuarded) {
         burnMana(victim, vs, CloverRevchiKit.sealedManaShred(true));
         qaSealedExecutions++;
      }

      int readBonus = dealtDamage ? RevchiSkillRules.viperReadBonusTicks(c.build, actualGuarded, existingRend) : 0;
      if (landed) {
         applyManaRead(c.caster, victim, now, readBonus);
      }

      if (dealtDamage && !actualGuarded && victim.isAlive()) {
         addRendStack(c.caster, victim, 1, now);
      }

      if (dealtDamage) {
         long festered = RevchiSkillRules.festeringRendUntil(c.build, actualGuarded, vs.rendBy == c.caster, rendStacks(victim, now), vs.rendUntil);
         if (festered != vs.rendUntil && victim.isAlive()) {
            vs.rendUntil = festered;
            qaFesterings++;
            if (c.caster instanceof ServerPlayer sp) {
               CloverSkills.cue(
                  sp, "festering_rend", victim, new SkillCue(10, victim.position(), victim.getYRot(), false, Map.of("until", Long.toString(festered)))
               );
            }

            syncActor(victim, vs);
         }

         boolean allRakesMissed = !c.rakeHits[0] && !c.rakeHits[1] && !c.rakeHits[2] && !c.rakeHits[3];
         RevchiSkillRules.ViperBeforeResult effectiveBefore = actualGuarded ? RevchiSkillRules.ViperBeforeResult.NONE : debtBefore;
         RevchiSkillRules.ViperLandedResult res = RevchiSkillRules.onViperConvergenceLanded(
            c.build, cs.skills, now, effectiveBefore, alreadyRead, allRakesMissed, c.receipt, manaOf(c.caster), maxManaOf(c.caster)
         );
         if (res.rendToSpend() > 0 && victim.isAlive()) {
            vs.rendStacks = Math.max(0, vs.rendStacks - res.rendToSpend());
            if (vs.rendStacks == 0) {
               vs.rendUntil = 0L;
               vs.rendNextTick = 0L;
               vs.rendBy = null;
            }

            syncActor(victim, vs);
         }

         if (res.debtCueKind() != null) {
            qaDebtProcs++;
            boolean spend = "last_account".equals(res.debtCueKind());
            int lock = spend
               ? RevchiSkillRules.wholeParam(c.build, "last_account", "revchi_last_account", "lockout_ticks", 180)
               : RevchiSkillRules.wholeParam(c.build, "vipers_due", "revchi_vipers_due", "lockout_ticks", 180);
            persistCooldown(c.caster, "revchi_debt", lock);
            if (c.caster instanceof ServerPlayer sp) {
               int cueTicks = spend ? 20 : 16;
               String sound = spend ? "rend_tear" : "viper_bite";
               CloverSkills.cue(
                  sp,
                  res.debtCueKind(),
                  victim,
                  new SkillCue(
                     cueTicks,
                     victim.position(),
                     victim.getYRot(),
                     false,
                     Map.of("castId", Long.toString(c.start), "stacks", Integer.toString(vs.rendStacks), "sound", sound)
                  )
               );
            }
         }

         if (res.carefulMeasureRefund().credited() > 0.0) {
            int lock = RevchiSkillRules.wholeParam(c.build, "careful_measure", "revchi_careful_measure", "lockout_ticks", 240);
            creditMana(c.caster, res.carefulMeasureRefund().credited());
            persistCooldown(c.caster, "revchi_careful_measure", lock);
            if (c.caster instanceof ServerPlayer sp) {
               emitRefundCue(sp, "careful_measure_refund", victim.position());
            }
         }
      }
   }

   private static void applyManaRead(LivingEntity caster, LivingEntity victim, long now, int bonusTicks) {
      applyManaRead(caster, victim, now, bonusTicks, true);
   }

   private static void applyManaRead(LivingEntity caster, LivingEntity victim, long now, int bonusTicks, boolean fromSpell) {
      if (victim.isAlive()) {
         CloverRevchiCombat.State vs = state(victim);
         boolean wasOwn = vs.manaReadUntil > now && vs.manaReadBy == caster;
         if (!wasOwn || fromSpell) {
            vs.readInterestDrained = 0.0;
         }

         int duration = CloverRevchiKit.DATA.manaRead().ticks() + Math.max(0, bonusTicks);
         if (!wasOwn || vs.manaReadUntil < now + duration) {
            vs.manaReadStart = now;
            vs.manaReadUntil = now + duration;
            vs.manaReadDuration = duration;
         }

         vs.manaReadBy = caster;
         refreshReadMana(victim, vs);
         syncActor(victim, vs);
      }
   }

   private static void applyManaSeal(LivingEntity caster, LivingEntity victim, int baseTicks, long now, long castStart) {
      if (victim.isAlive()) {
         CloverRevchiCombat.State vs = state(victim);
         CloverRevchiKit.Seal seal = CloverRevchiKit.DATA.seal();
         int dur = CloverNoelleCombat.boss(victim) ? Math.min(baseTicks, seal.bossTicks()) : baseTicks;
         boolean interrupted = CloverCastService.cancel(victim);
         if (interrupted) {
            Tells.interrupt(victim);
            dur += seal.interruptBonusTicks();
            burnMana(victim, vs, seal.interruptManaBurn());
            qaInterrupts++;
         }

         long nextUntil = now + dur;
         if (nextUntil > vs.manaSealUntil) {
            vs.manaSealStart = now;
            vs.manaSealUntil = nextUntil;
            vs.manaSealDuration = dur;
            vs.manaSealBy = caster;
            vs.manaSealCastStart = castStart;
         }

         refreshReadMana(victim, vs);
         syncActor(victim, vs);
      }
   }

   private static void applyBossDragSlow(LivingEntity victim, long now) {
      CloverRevchiCombat.State vs = state(victim);
      CloverRevchiKit.Slow slowRule = CloverRevchiKit.DATA.slow();
      CloverRevchiKit.Bind bindRule = CloverRevchiKit.DATA.bind();
      if (now >= vs.dragSlowResetAt) {
         vs.dragSlowCount = 0;
      }

      double mult = CloverRevchiKit.slowShare(vs.dragSlowCount);
      vs.dragSlowResetAt = now + slowRule.reset();
      if (!(mult <= 0.0)) {
         int dur = (int)Math.round(bindRule.bossSlowTicks() * mult);
         vs.dragSlowCount++;
         vs.dragSlowAmount = bindRule.bossSlow();
         vs.dragSlowUntil = Math.max(vs.dragSlowUntil, now + dur);
         vs.dragSlowDuration = dur;
         syncActor(victim, vs);
      }
   }

   private static void addRendStack(LivingEntity caster, LivingEntity victim, int add, long now) {
      if (victim.isAlive() && add > 0) {
         CloverRevchiCombat.State vs = state(victim);
         CloverRevchiKit.Rend rend = CloverRevchiKit.DATA.rend();
         int prev = rendStacks(victim, now);
         vs.rendStacks = Math.min(rend.maxStacks(), prev + add);
         vs.rendUntil = now + rend.ticks();
         vs.rendBy = caster;
         vs.rendPower = power(caster);
         if (prev == 0) {
            vs.rendNextTick = now + rend.every();
         }

         syncActor(victim, vs);
      }
   }

   private static int rendStacks(LivingEntity victim, long now) {
      CloverRevchiCombat.State vs = ACTORS.get(victim);
      return vs != null && vs.rendUntil > now ? vs.rendStacks : 0;
   }

   private static void releaseBind(LivingEntity target, CloverRevchiCombat.State s, long now, boolean earlyBreak, String reason) {
      clearEncounterBind(s);
      LivingEntity by = s.boundBy;
      long castStart = s.boundCastStart;
      boolean relay = s.relayBind;
      RevchiSkillRules.RelayPlan plan = s.relayPlan;
      Vec3 relayCasterPos = s.relayCasterPos;
      Vec3 relayPrimaryPos = s.relayPrimaryPos;
      int relayPrimaryId = s.relayPrimaryEntityId;
      SkillBuild build = s.bindBuild;
      s.boundUntil = now;
      s.bindDuration = 0;
      s.chainHp = 0.0F;
      s.boundBy = null;
      s.boundCastStart = -1L;
      s.relayBind = false;
      s.relayStruggled = false;
      s.relayPlan = null;
      s.relayCasterPos = null;
      s.relayPrimaryPos = null;
      s.relayPrimaryEntityId = -1;
      s.bindBuild = SkillBuild.EMPTY;
      s.immuneUntil = Math.max(s.immuneUntil, now + CloverRevchiKit.DATA.bind().immune());
      Binds.free(target);
      CombatState tcs = CombatState.peek(target);
      if (tcs != null) {
         tcs.clock.bindFreeUntil = Math.min(tcs.clock.bindFreeUntil, now + CloverRevchiKit.DATA.bind().immune());
      }

      boolean liveCaster = by instanceof ServerPlayer spCheck && spCheck.isAlive() && !spCheck.isRemoved() && spCheck.level() == target.level();
      if (relay && liveCaster && by instanceof ServerPlayer sp && plan != null) {
         CloverSkills.endCue(sp, "relay_held", target);
         boolean broke = RevchiSkillRules.isEarlyRelayEscape(reason);
         double groundY = target.level() instanceof ServerLevel sl ? CloverCastService.ground(sl, target.position()) : target.getY();
         Map<String, String> data = relayCueData(
            plan,
            relayPrimaryId,
            relayCasterPos != null ? relayCasterPos : sp.position(),
            relayPrimaryPos != null ? relayPrimaryPos : new Vec3(plan.originGround()[0], plan.originGround()[1], plan.originGround()[2])
         );
         data.put("fixed", "1");
         data.put("reason", reason);
         data.put("endPos", RevchiRelayPositions.pack(posArray(target.position())));
         data.put("endGroundY", Double.toString(groundY));
         data.put("clip", RevchiSkillRules.relayBreakClip(now, plan.impactAt()));
         if (broke) {
            qaRelayBreaks++;
            data.put("sound", "link_snap");
         }

         CloverSkills.cue(sp, broke ? "relay_broken" : "relay_expired", target, new SkillCue(16, target.position(), target.yBodyRot, false, data));
         CloverRevchiCombat.State cs = state(sp);
         syncDurableCooldowns(sp, cs.skills, now);
         if (RevchiSkillRules.onRelayEnd(build, cs.skills, now, target.getStringUUID(), reason)) {
            int lock = RevchiSkillRules.wholeParam(build, "taut_wire", "revchi_taut_wire", "lockout_ticks", 180);
            persistCooldown(sp, "revchi_taut_wire", lock);
         }
      } else if (!relay) {
         if (liveCaster && by instanceof ServerPlayer sp) {
            CloverSkills.endCue(sp, "revchi_primary_bind_hold", target);
            CloverSkills.endCue(sp, "loose_wrist", target);
            Map<String, String> endData = new LinkedHashMap<>();
            endData.put("castStart", Long.toString(castStart));
            endData.put("reason", reason);
            endData.put("playEndingAudio", RevchiSkillRules.shouldPlayPrimaryEndingAudio(true, reason) ? "1" : "0");
            CloverSkills.cue(sp, "revchi_primary_bind_end", target, new SkillCue(24, target.position(), target.yBodyRot, false, endData));
         }

         if (earlyBreak) {
            long cap = now + CloverRevchiKit.DATA.seal().afterBreakTicks();
            if (s.manaSealUntil > cap) {
               s.manaSealUntil = cap;
               s.manaSealDuration = (int)Math.max(1L, cap - s.manaSealStart);
            }
         }
      }

      syncActor(target, s);
   }

   private static void clearEncounterBind(CloverRevchiCombat.State s) {
      if (s.boundBy instanceof CloverPerson person) {
         int spent = person.revchiSpentMask(s.boundCastStart);
         if (spent >= 0) {
            person.setRevchiChainState(s.boundCastStart, spent, -1);
         }
      }
   }

   private static void tickActor(LivingEntity entity, CloverRevchiCombat.State s) {
      long now = now(entity);
      if (s.hands != null) {
         int handsBusy = s.hands.encounter != null && "revchi_iron_chain_binding".equals(s.hands.moveId)
            ? s.hands.page.encounterBusyTo()
            : s.hands.page.busyTo();
         if (s.hands.stopped || now >= s.hands.start + handsBusy) {
            s.hands = null;
         }
      }

      if (s.boundBy != null && s.boundUntil <= now) {
         releaseBind(entity, s, now, false, s.relayBind && s.relayStruggled ? "struggle" : "expired");
      } else if (s.boundBy != null && !Binds.isBound(entity)) {
         releaseBind(entity, s, now, true, "broken");
      } else if (s.boundBy != null && SpellCancel.used()) {
         ClashContacts.Key key = new ClashContacts.Key(s.boundBy.getId(), "revchi_iron_chain_binding", s.boundCastStart, entity.getId());
         Vec3 centre = entity.getBoundingBox().getCenter();
         if (SpellCancel.field(s.boundBy, key, centre, centre, entity.getBbWidth() * 0.5 + 0.2, false, true) != null) {
            qaChainBreaks++;
            releaseBind(entity, s, now, true, "anti_magic");
         }
      }

      if (s.rendStacks > 0) {
         if (now >= s.rendUntil) {
            s.rendStacks = 0;
            s.rendUntil = 0L;
            s.rendNextTick = 0L;
            s.rendBy = null;
         } else if (now >= s.rendNextTick) {
            s.rendNextTick = now + CloverRevchiKit.DATA.rend().every();
            if (entity.level() instanceof ServerLevel level) {
               LivingEntity owner = s.rendBy != null && s.rendBy.isAlive() && s.rendBy.level() == level ? s.rendBy : null;
               float dmg = (float)CloverRevchiKit.rendTickDamage(s.rendStacks, s.rendPower);
               if (dmg > 0.0F) {
                  dealRendDamage(level, owner, entity, dmg);
                  qaRendTicks++;
               }
            }
         }
      }

      if (s.manaReadUntil > now) {
         refreshReadMana(entity, s);
      }

      if (!entity.isAlive()) {
         death(entity);
      } else {
         syncActor(entity, s);
         if (isIdle(entity, s, now)) {
            ACTORS.remove(entity);
         }
      }
   }

   private static boolean hasActiveSkillMemory(RevchiSkillRules.Memory m, long now) {
      return m.releaseCast != null || m.tautWire != null && m.tautWire.until() > now || m.lastBinding != null && m.lastBinding.remaining > 1.0E-8;
   }

   private static boolean isIdle(LivingEntity entity, CloverRevchiCombat.State s, long now) {
      if (s.hands == null
         && s.boundUntil <= now
         && s.immuneUntil <= now
         && s.manaSealUntil <= now
         && s.rendStacks == 0
         && s.manaReadUntil <= now
         && s.dragSlowUntil <= now
         && s.dragSlowResetAt <= now
         && s.appliedSpeed == 1.0
         && s.appliedDragSlow == 0.0
         && !hasActiveSkillMemory(s.skills, now)) {
         for (CloverRevchiCombat.PendingRelay r : PENDING_RELAYS) {
            if (r.caster == entity || r.primary == entity || r.target == entity) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static void syncActor(LivingEntity entity, CloverRevchiCombat.State s) {
      long now = now(entity);
      double castSpeed = s.hands == null || s.hands.stopped
         ? 1.0
         : (
            s.hands.encounter != null
               ? CloverRevchiKit.speed(s.hands.moveId, s.hands.age(), true)
               : CloverRevchiKit.speed(s.hands.moveId, s.hands.age(), s.hands.build)
         );
      double drag = s.dragSlowUntil > now ? s.dragSlowAmount : 0.0;
      if (entity instanceof ServerPlayer player && !isRevchi(player)) {
         s.skills.tautWire = null;
         if (s.skills.releaseCast != null) {
            s.skills.releaseCast = null;
            s.ransomTarget = null;
            CloverSkills.endCue(player, "revchi_loose_end_cast", player);
         }
      }

      if (Math.abs(castSpeed - s.appliedSpeed) > 1.0E-6) {
         applySpeedModifier(entity, SPEED, castSpeed - 1.0);
         s.appliedSpeed = castSpeed;
      }

      if (drag != s.appliedDragSlow) {
         applySpeedModifier(entity, DRAG_SLOW, -drag);
         s.appliedDragSlow = drag;
      }

      boolean active = s.boundUntil > now
         || s.immuneUntil > now
         || s.manaSealUntil > now
         || s.rendStacks > 0 && s.rendUntil > now
         || s.manaReadUntil > now
         || s.dragSlowUntil > now
         || Math.abs(castSpeed - 1.0) > 1.0E-6;
      CloverRevchiStatus status = !active
         ? CloverRevchiStatus.NONE
         : new CloverRevchiStatus(
            s.boundUntil > now ? s.boundUntil : 0L,
            s.immuneUntil > now ? s.immuneUntil : 0L,
            s.manaSealUntil > now ? s.manaSealUntil : 0L,
            s.manaSealUntil > now ? s.manaSealDuration : 0,
            s.rendUntil > now ? s.rendStacks : 0,
            s.rendUntil > now ? s.rendUntil : 0L,
            s.manaReadUntil > now ? s.manaReadUntil : 0L,
            s.manaReadUntil > now ? s.readMana : 0,
            s.manaReadUntil > now ? s.readManaMax : 0,
            s.boundUntil > now ? s.chainHp : 0.0F,
            (float)castSpeed,
            s.dragSlowUntil > now ? s.dragSlowUntil : 0L,
            s.dragSlowUntil > now ? s.dragSlowDuration : 0,
            s.manaReadUntil > now ? s.manaReadStart : 0L,
            s.manaReadUntil > now ? s.manaReadDuration : 0,
            s.boundUntil > now ? s.bindDuration : 0,
            s.boundUntil > now && s.relayBind
         );
      CloverRevchiStatus.set(entity, status);
   }

   private static Map<String, String> relayCueData(RevchiSkillRules.RelayPlan plan, int primaryEntityId, @Nullable Vec3 casterPos, @Nullable Vec3 primaryPos) {
      Map<String, String> data = new LinkedHashMap<>();
      data.put("castId", Long.toString(plan.castId()));
      if (primaryEntityId >= 0) {
         data.put("primaryEntityId", Integer.toString(primaryEntityId));
      }

      data.put("origin", RevchiRelayPositions.pack(plan.originGround()));
      data.put("ring", RevchiRelayPositions.pack(plan.ringGround()));
      if (casterPos != null) {
         data.put("caster", RevchiRelayPositions.pack(posArray(casterPos)));
      }

      if (primaryPos != null) {
         data.put("primary", RevchiRelayPositions.pack(posArray(primaryPos)));
      }

      data.put("radius", Double.toString(plan.radius()));
      data.put("start", Long.toString(plan.start()));
      data.put("impactAt", Long.toString(plan.impactAt()));
      return data;
   }

   private static void emitRelayHeldCue(ServerPlayer sp, CloverRevchiCombat.PendingRelay r, long now) {
      Map<String, String> data = relayCueData(r.plan, r.primary.getId(), r.casterPosAtWarn, r.primary.isAlive() ? r.primary.position() : null);
      data.put("sound", "cuff_seat");
      CloverSkills.cue(sp, "relay_held", r.target, new SkillCue(r.plan.rootTicks(), r.target.position(), r.target.getYRot(), false, data));
   }

   private static void emitRelayMissCue(ServerPlayer sp, CloverRevchiCombat.PendingRelay r, long now, String reason) {
      Map<String, String> data = relayCueData(r.plan, r.primary.getId(), r.casterPosAtWarn, r.primary.isAlive() ? r.primary.position() : null);
      data.put("fixed", "1");
      data.put("from", Long.toString(now));
      data.put("reason", reason);
      CloverSkills.cue(
         sp,
         "relay_missed",
         r.target,
         new SkillCue(16, new Vec3(r.plan.ringGround()[0], r.plan.ringGround()[1], r.plan.ringGround()[2]), r.target.getYRot(), false, data)
      );
   }

   private static void emitRefundCue(ServerPlayer sp, String cueKind, Vec3 victimFeet) {
      Map<String, String> data = new LinkedHashMap<>();
      data.put("sourceX", Double.toString(victimFeet.x));
      data.put("sourceY", Double.toString(victimFeet.y));
      data.put("sourceZ", Double.toString(victimFeet.z));
      data.put("sound", "refund_clink");
      data.put("soundDelay", "1");
      CloverSkills.cue(sp, cueKind, sp, new SkillCue(16, sp.position(), sp.yBodyRot, false, data));
   }

   private static double[] posArray(Vec3 v) {
      return new double[]{v.x, v.y, v.z};
   }

   private static void dealRendDamage(ServerLevel level, @Nullable LivingEntity attacker, LivingEntity victim, float dmg) {
      Reference<DamageType> type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(REND);
      int hurt = victim.hurtTime;
      int duration = victim.hurtDuration;
      victim.hurtServer(level, new DamageSource(type, attacker, attacker), RoadTrinkets.focusHit(attacker, "chain", dmg));
      victim.hurtTime = hurt;
      victim.hurtDuration = duration;
   }

   private static void applySpeedModifier(LivingEntity entity, Identifier id, double amount) {
      AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         if (Math.abs(amount) < 1.0E-6) {
            attr.removeModifier(id);
         } else {
            attr.addOrUpdateTransientModifier(new AttributeModifier(id, amount, Operation.ADD_MULTIPLIED_TOTAL));
         }
      }
   }

   private static void removeModifier(LivingEntity entity, Identifier id) {
      AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         attr.removeModifier(id);
      }
   }

   private static void refreshReadMana(LivingEntity victim, CloverRevchiCombat.State vs) {
      if (victim instanceof Player player) {
         double max = CloverMana.max(player);
         double cur = CloverMana.current(player);
         if (cur < 0.0) {
            cur = max;
         }

         vs.readMana = (int)Math.round(Math.max(0.0, cur));
         vs.readManaMax = (int)Math.round(Math.max(1.0, max));
      } else {
         if (!vs.npcManaInit) {
            vs.npcManaInit = true;
            vs.npcMana = 100.0;
         }

         vs.readMana = (int)Math.round(Math.max(0.0, vs.npcMana));
         vs.readManaMax = 100;
      }
   }

   private static double currentManaShare(LivingEntity victim, CloverRevchiCombat.State vs) {
      refreshReadMana(victim, vs);
      return vs.readManaMax <= 0 ? 1.0 : (double)vs.readMana / vs.readManaMax;
   }

   private static boolean isExhausted(LivingEntity victim) {
      return victim instanceof Player player && CloverMana.of(player).exhausted();
   }

   private static void burnMana(LivingEntity victim, CloverRevchiCombat.State vs, double amount) {
      if (!(amount <= 0.0)) {
         if (victim instanceof ServerPlayer player) {
            CloverMana.drain(player, amount);
         } else {
            if (!vs.npcManaInit) {
               vs.npcManaInit = true;
               vs.npcMana = 100.0;
            }

            vs.npcMana = Math.max(0.0, vs.npcMana - amount);
         }

         refreshReadMana(victim, vs);
      }
   }

   private static boolean isGuardingAgainst(LivingEntity caster, LivingEntity victim, long now) {
      if (!isChainBound(victim) && HitStun.canAct(victim)) {
         double dx = caster.getX() - victim.getX();
         double dz = caster.getZ() - victim.getZ();
         CombatState cs = CombatState.peek(victim);
         if (cs != null && HitStun.shielded(victim) && CombatRules.faces(victim.getYHeadRot(), dx, dz, cs.shieldArc)) {
            return true;
         } else {
            boolean front = CombatRules.faces(victim.getYHeadRot(), dx, dz, CombatTable.get().guard().arc());
            if (front && HitStun.guarding(victim)) {
               return true;
            } else if (front && victim instanceof ServerPlayer vp && victim.level() instanceof ServerLevel sl) {
               DamageSource probe = new DamageSource(sl.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Combat.MOVE), caster, caster);
               return CloverSwordGuard.canDefend(vp, probe);
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static Vec3 clampAim(LivingEntity caster, Vec3 aim, double range) {
      Vec3 delta = aim.subtract(caster.position());
      double horiz = Math.hypot(delta.x, delta.z);
      if (!(horiz <= range) && !(horiz < 1.0E-6)) {
         double scale = range / horiz;
         return new Vec3(caster.getX() + delta.x * scale, aim.y, caster.getZ() + delta.z * scale);
      } else {
         return aim;
      }
   }

   private static boolean practiceInArea(CloverRevchiCombat.Cast c, DrillProp prop, double radius) {
      double height = c.page.height();
      return HitShapes.column(c.aim.add(0.0, -height, 0.0), radius, 0.0, 0.0, height * 2.0, height * 2.0, prop.getBoundingBox());
   }

   @Nullable
   private static DrillProp practiceContact(CloverRevchiCombat.Cast c, double radius) {
      if (!(c.caster instanceof ServerPlayer player)) {
         return null;
      } else {
         AABB var14 = new AABB(c.aim, c.aim).inflate(radius, c.page.height(), radius);
         List candidates = QuestTargets.candidates(player, var14);
         DrillProp target = null;
         double best = Double.POSITIVE_INFINITY;

         for (DrillProp prop : candidates) {
            Vec3 center = prop.getBoundingBox().getCenter();
            double distance = center.distanceToSqr(c.aim);
            if (!(distance >= best)
               && practiceInArea(c, prop, radius)
               && prop.visibleFrom(player, c.aim.add(0.0, 1.0, 0.0))
               && CloverNoelleCombat.intercept(c.caster, c.caster.getEyePosition(), center, "spell") == null) {
               best = distance;
               target = prop;
            }
         }

         return target != null && QuestTargets.onSpellContact(player, target) ? target : null;
      }
   }

   @Nullable
   private static LivingEntity pickBindingTarget(
      ServerLevel level,
      LivingEntity caster,
      Vec3 center,
      double groundY,
      double radius,
      double heightAbove,
      double airHeight,
      double heightBelow,
      @Nullable LivingEntity preferred
   ) {
      double maxV = Math.max(Math.max(heightAbove, airHeight), heightBelow) + 1.0;
      AABB box = new AABB(center.x - radius - 0.5, center.y - maxV, center.z - radius - 0.5, center.x + radius + 0.5, center.y + maxV, center.z + radius + 0.5);
      List<LivingEntity> candidates = new ArrayList<>();
      Vec3 sightFrom = center.add(0.0, 1.0, 0.0);
      Vec3 eye = caster.getEyePosition();

      for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
         if (enemy(caster, e)) {
            double flat = Math.hypot(e.getX() - center.x, e.getZ() - center.z);
            if (!(flat > radius + e.getBbWidth() * 0.5 + 1.0E-8)
               && RevchiBindingAimRules.bindingVerticalHit(e.getY(), center.y, groundY, heightAbove, airHeight, heightBelow)
               && clear(level, eye, e)
               && clear(level, sightFrom, e)
               && CloverNoelleCombat.intercept(caster, eye, e.getBoundingBox().getCenter(), "spell") == null) {
               candidates.add(e);
            }
         }
      }

      if (candidates.isEmpty()) {
         return null;
      } else if (preferred != null && candidates.contains(preferred)) {
         return preferred;
      } else {
         candidates.sort(Comparator.<LivingEntity>comparingDouble(ex -> Math.hypot(ex.getX() - center.x, ex.getZ() - center.z)).thenComparingInt(Entity::getId));
         return candidates.getFirst();
      }
   }

   @Nullable
   private static LivingEntity pickTarget(ServerLevel level, LivingEntity caster, Vec3 center, double radius, double height, @Nullable LivingEntity preferred) {
      AABB box = new AABB(
         center.x - radius - 0.5, center.y - height, center.z - radius - 0.5, center.x + radius + 0.5, center.y + height, center.z + radius + 0.5
      );
      List<LivingEntity> candidates = new ArrayList<>();
      Vec3 sightFrom = center.add(0.0, 1.0, 0.0);

      for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
         if (enemy(caster, e)) {
            double flat = Math.hypot(e.getX() - center.x, e.getZ() - center.z);
            if (!(flat > radius + e.getBbWidth() * 0.5 + 1.0E-4)
               && !(Math.abs(e.getY() - center.y) > height + 1.0E-4)
               && clear(level, sightFrom, e)
               && CloverNoelleCombat.intercept(caster, caster.getEyePosition(), e.getBoundingBox().getCenter(), "spell") == null) {
               candidates.add(e);
            }
         }
      }

      if (candidates.isEmpty()) {
         return null;
      } else if (preferred != null && candidates.contains(preferred)) {
         return preferred;
      } else {
         candidates.sort(Comparator.<LivingEntity>comparingDouble(ex -> Math.hypot(ex.getX() - center.x, ex.getZ() - center.z)).thenComparingInt(Entity::getId));
         return candidates.getFirst();
      }
   }

   private static boolean clear(ServerLevel level, Vec3 from, LivingEntity victim) {
      return SpellClip.clear(level, from, victim.getBoundingBox().getCenter(), victim) || SpellClip.clear(level, from, victim.getEyePosition(), victim);
   }

   @Nullable
   public static Vec3 qaAim(LivingEntity caster) {
      CloverRevchiCombat.State s = ACTORS.get(caster);
      return s != null && s.hands != null && !s.hands.stopped ? s.hands.aim : null;
   }

   public static boolean qaBindingSight(LivingEntity caster, LivingEntity target) {
      return caster.level() instanceof ServerLevel level && hasBindingSight(level, caster, caster.getEyePosition(), target);
   }

   public static boolean qaHomingLocked(LivingEntity caster) {
      CloverRevchiCombat.State s = ACTORS.get(caster);
      return s != null && s.hands != null && !s.hands.stopped && s.hands.homingLocked;
   }

   public static boolean qaCoverBlocked(LivingEntity caster) {
      CloverRevchiCombat.State s = ACTORS.get(caster);
      return s != null && s.hands != null && !s.hands.stopped && s.hands.coverBlocked;
   }

   public static boolean qaArmoured(LivingEntity e) {
      CombatState s = CombatState.peek(e);
      return s != null && s.clock.armoured(now(e));
   }

   public static String qaBindOutcome() {
      return qaBindOutcome;
   }

   public static int qaInterrupts() {
      return qaInterrupts;
   }

   public static int qaSealedExecutions() {
      return qaSealedExecutions;
   }

   public static int qaPredations() {
      return qaPredations;
   }

   public static int qaChainBreaks() {
      return qaChainBreaks;
   }

   public static int qaRendTicks() {
      return qaRendTicks;
   }

   public static int qaRelayWarns() {
      return qaRelayWarns;
   }

   public static int qaRelayCatches() {
      return qaRelayCatches;
   }

   public static int qaRelayMisses() {
      return qaRelayMisses;
   }

   public static int qaRelayBreaks() {
      return qaRelayBreaks;
   }

   public static int qaIronKnuckles() {
      return qaIronKnuckles;
   }

   public static int qaRansomCommits() {
      return qaRansomCommits;
   }

   public static double qaLastRansomRefund() {
      return qaLastRansomRefund;
   }

   public static int qaDebtProcs() {
      return qaDebtProcs;
   }

   public static int qaRecoils() {
      return qaRecoils;
   }

   public static int qaFesterings() {
      return qaFesterings;
   }

   public static int qaMeasuredCuts() {
      return qaMeasuredCuts;
   }

   public static int qaPartingCuts() {
      return qaPartingCuts;
   }

   public static int qaPaidInFull() {
      return qaPaidInFull;
   }

   public static double qaInterestDrained() {
      return qaInterestDrained;
   }

   public static int qaTautWires() {
      return qaTautWires;
   }

   public static int qaManaRefunds() {
      return qaManaRefunds;
   }

   public static void resetQa() {
      qaInterrupts = 0;
      qaSealedExecutions = 0;
      qaPredations = 0;
      qaChainBreaks = 0;
      qaRendTicks = 0;
      qaRelayWarns = 0;
      qaRelayCatches = 0;
      qaRelayMisses = 0;
      qaRelayBreaks = 0;
      qaIronKnuckles = 0;
      qaRansomCommits = 0;
      qaLastRansomRefund = 0.0;
      qaDebtProcs = 0;
      qaRecoils = 0;
      qaLastRecoilCut = 0;
      qaFesterings = 0;
      qaMeasuredCuts = 0;
      qaPartingCuts = 0;
      qaPaidInFull = 0;
      qaInterestDrained = 0.0;
      qaTautWires = 0;
      qaManaRefunds = 0;
   }

   public static void resetActorForQa(LivingEntity entity) {
      forget(entity);
      Binds.free(entity);
      CombatState cs = CombatState.peek(entity);
      if (cs != null) {
         cs.clock.bindUntil = 0L;
         cs.clock.bindFreeUntil = 0L;
         cs.clock.stunUntil = 0L;
         cs.clock.guardUntil = 0L;
      }
   }

   public static void setNpcManaForQa(LivingEntity npc, double mana) {
      CloverRevchiCombat.State s = state(npc);
      s.npcManaInit = true;
      s.npcMana = Math.max(0.0, Math.min(100.0, mana));
      refreshReadMana(npc, s);
   }

   public static double qaAppliedSpeed(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s == null ? 1.0 : s.appliedSpeed;
   }

   public static int qaReadDuration(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s != null && s.manaReadUntil > now(entity) ? s.manaReadDuration : 0;
   }

   public static int qaBindDuration(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s != null && s.boundUntil > now(entity) ? s.bindDuration : 0;
   }

   public static boolean qaIsBound(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s != null && s.boundUntil > now(entity);
   }

   public static boolean qaIsRelayBound(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s != null && s.boundUntil > now(entity) && s.relayBind;
   }

   public static boolean qaIsManaSealed(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      return s != null && s.manaSealUntil > now(entity);
   }

   public static boolean qaHasTautWire(LivingEntity player) {
      CloverRevchiCombat.State s = ACTORS.get(player);
      return s != null && s.skills.tautWire != null && s.skills.tautWire.until() > now(player);
   }

   public static int qaRendStacks(LivingEntity entity) {
      return rendStacks(entity, now(entity));
   }

   public static int qaRendLeft(LivingEntity entity) {
      CloverRevchiCombat.State s = ACTORS.get(entity);
      long now = now(entity);
      return s != null && s.rendStacks > 0 && s.rendUntil > now ? (int)(s.rendUntil - now) : 0;
   }

   public static int qaLastRecoilCut() {
      return qaLastRecoilCut;
   }

   static {
      registerSkills();
   }

   private static final class Cast {
      final LivingEntity caster;
      final ServerLevel level;
      final String moveId;
      final CloverRevchiKit.MoveSpec page;
      final long start;
      final SkillBuild build;
      final RevchiSkillRules.ManaReceipt receipt;
      @Nullable
      final RevchiEncounterCast encounter;
      @Nullable
      final Supplier<Vec3> aimSupplier;
      final boolean liveTrack;
      final boolean[] rakeHits = new boolean[4];
      final Map<UUID, CloverRevchiCombat.PosSample> prevPositions = new HashMap<>();
      Vec3 aim;
      double tellGroundY;
      @Nullable
      Vec3 launchOrigin;
      float launchYaw;
      float launchPitch;
      @Nullable
      LivingEntity trackedTarget;
      @Nullable
      Vec3 smoothVel;
      boolean homingLocked;
      boolean coverBlocked;
      boolean tellShown;
      long tellStartTick;
      boolean lastSentLocked;
      @Nullable
      DrillProp boundProp;
      boolean locked;
      boolean stopped;
      boolean convergenceDropped;
      boolean sneakAtCommit;
      int lastAge = -1;
      int rakesLanded;
      @Nullable
      LivingEntity boundTarget;
      @Nullable
      LivingEntity viperTarget;

      Cast(
         LivingEntity caster,
         ServerLevel level,
         String moveId,
         CloverRevchiKit.MoveSpec page,
         long start,
         @Nullable Supplier<Vec3> aimSupplier,
         Vec3 aim,
         double groundY
      ) {
         this.caster = caster;
         this.level = level;
         this.moveId = moveId;
         this.page = page;
         this.start = start;
         this.build = CloverRevchiCombat.snapshotBuild(caster, start);
         CloverRevchiCombat.State cs = CloverRevchiCombat.ACTORS.get(caster);
         double paid;
         if (cs != null && cs.lastCastPaidTick == start && moveId.equals(cs.lastCastPaidMove)) {
            paid = cs.lastCastPaidMana;
         } else {
            paid = caster instanceof Player p ? CloverMana.cost(p, moveId) : page.mana();
         }

         this.receipt = new RevchiSkillRules.ManaReceipt(start, paid);
         this.encounter = caster instanceof CloverPerson person && "chain_bandit".equals(Combat.kitOf(caster))
            ? new RevchiEncounterCast(person, moveId, start)
            : null;
         this.aimSupplier = aimSupplier;
         this.liveTrack = this.encounter == null && "revchi_iron_chain_binding".equals(moveId) && page.aim() != null && caster instanceof ServerPlayer;
         this.aim = CloverRevchiCombat.clampAim(caster, aim, this.reach());
         this.tellGroundY = groundY;
         this.launchYaw = caster.getYRot();
         this.launchPitch = caster.getXRot();
      }

      int age() {
         return (int)(this.level.getGameTime() - this.start);
      }

      double reach() {
         return RevchiSkillRules.reach(this.build, this.moveId, this.page.reach(this.caster instanceof Player));
      }
   }

   private static final class PendingRelay {
      final RevchiSkillRules.RelayPlan plan;
      final LivingEntity caster;
      final LivingEntity primary;
      final LivingEntity target;
      final ServerLevel level;
      final SkillBuild build;
      final Vec3 casterPosAtWarn;

      PendingRelay(
         RevchiSkillRules.RelayPlan plan,
         LivingEntity caster,
         LivingEntity primary,
         LivingEntity target,
         ServerLevel level,
         SkillBuild build,
         Vec3 casterPosAtWarn
      ) {
         this.plan = plan;
         this.caster = caster;
         this.primary = primary;
         this.target = target;
         this.level = level;
         this.build = build;
         this.casterPosAtWarn = casterPosAtWarn;
      }
   }

   private record PosSample(Vec3 pos, int revision) {
   }

   private static final class State {
      final RevchiSkillRules.Memory skills = new RevchiSkillRules.Memory();
      @Nullable
      CloverRevchiCombat.Cast hands;
      long boundUntil;
      int bindDuration;
      long immuneUntil;
      float chainHp;
      @Nullable
      LivingEntity boundBy;
      long boundCastStart = -1L;
      boolean relayBind;
      boolean relayStruggled;
      @Nullable
      RevchiSkillRules.RelayPlan relayPlan;
      @Nullable
      Vec3 relayCasterPos;
      @Nullable
      Vec3 relayPrimaryPos;
      int relayPrimaryEntityId = -1;
      SkillBuild bindBuild = SkillBuild.EMPTY;
      long manaSealStart;
      long manaSealUntil;
      int manaSealDuration;
      @Nullable
      LivingEntity manaSealBy;
      long manaSealCastStart = -1L;
      int rendStacks;
      long rendUntil;
      long rendNextTick;
      @Nullable
      LivingEntity rendBy;
      double rendPower = 1.0;
      long manaReadStart;
      long manaReadUntil;
      int manaReadDuration;
      @Nullable
      LivingEntity manaReadBy;
      int readMana;
      int readManaMax;
      boolean npcManaInit;
      double npcMana = 100.0;
      @Nullable
      DamageSource directHitSource;
      boolean directHitRead;
      boolean directHitGuarded;
      long directGuardCountBefore;
      double pendingIronKnuckleBonus;
      double pendingPaidInFullBonus;
      boolean nextMeleeFinisher;
      double readInterestDrained;
      @Nullable
      LivingEntity lastDirectHitVictim;
      long lastDirectHitTick = -1L;
      float lastDirectHitTaken;
      long lastCastPaidTick = -1L;
      @Nullable
      String lastCastPaidMove;
      double lastCastPaidMana;
      @Nullable
      LivingEntity ransomTarget;
      SkillBuild ransomBuild = SkillBuild.EMPTY;
      long nextRansomActionId = 1L;
      long dragSlowUntil;
      int dragSlowDuration;
      double dragSlowAmount;
      int dragSlowCount;
      long dragSlowResetAt;
      double appliedSpeed = 1.0;
      double appliedDragSlow;
   }
}
