package com.blockclover.combat;

import com.blockclover.aim.SpellClip;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverAntiMagicStrain;
import com.blockclover.magic.CloverAstaKit;
import com.blockclover.magic.CloverBladeSweep;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverDemonSlayerRules;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.relic.spell.TomePowersServer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CombatSwings {
   private static final double DEFAULT_REACH = 1.5;
   private static final double PROP_REACH = 1.5;
   @Nullable
   private static CombatSwings.Table table;
   public static final String DEMON_SLAYER = "asta_demon_slayer";
   static final String FLANK_LUNGE = "asta_demon_slayer_flank_lunge";
   @Nullable
   private static volatile CombatSwings.MeleeProbe meleeProbe;

   private CombatSwings() {
   }

   public static void register() {
      SpellCancel.setBlade(
         new SpellCancel.Blade() {
            @Override
            public boolean any() {
               return CloverComboService.any(CombatSwings.table().antiMagic())
                  || CloverUnrealSword.swinging()
                  || CloverCastService.anyCasting(CombatSwings.table().pages().keySet());
            }

            @Override
            public boolean active(LivingEntity holder) {
               return CombatSwings.blade(holder) != null || CombatSwings.wardCut(holder) != null;
            }

            @Nullable
            @Override
            public Vec3 contact(LivingEntity holder, Vec3 from, Vec3 to, double radius) {
               CombatSwings.Arc arc = CombatSwings.blade(holder);
               CloverUnrealSword.Cut ward = CombatSwings.wardCut(holder);
               if (arc == null && ward == null) {
                  return null;
               } else {
                  float arcYaw = arc == null ? 0.0F : CombatSwings.yaw(holder);
                  float wardYaw = ward == null ? 0.0F : ward.yaw();
                  Vec3 pos = holder.position();
                  Vec3 seg = to.subtract(from);
                  Vec3 relFrom = from.subtract(pos);
                  boolean arcRear = arc != null && isRearApproach(arcYaw, relFrom, seg);
                  boolean wardRear = ward != null && isRearApproach(wardYaw, relFrom, seg);
                  int n = Math.max(1, (int)Math.ceil(from.distanceTo(to) / 0.25));

                  for (int i = 0; i <= n; i++) {
                     Vec3 point = from.lerp(to, (double)i / n);
                     Vec3 rel = point.subtract(pos);
                     if (arc != null && !arcRear && arc.meets(rel, radius, arcYaw)) {
                        return point;
                     }

                     if (ward != null && !wardRear && CloverAntiMagicRules.wardTouches(wardYaw, rel, radius)) {
                        return point;
                     }
                  }

                  return null;
               }
            }

            private static boolean isRearApproach(float yawDeg, Vec3 relFrom, Vec3 seg) {
               double rad = Math.toRadians(yawDeg);
               double fx = -Math.sin(rad);
               double fz = Math.cos(rad);
               double startAlong = fx * relFrom.x + fz * relFrom.z;
               double moveAlong = fx * seg.x + fz * seg.z;
               return startAlong < -1.0E-4 && moveAlong > 1.0E-4;
            }

            @Override
            public long swingStart(LivingEntity holder) {
               CloverComboService.Running combo = CloverComboService.running(holder);
               if (combo != null) {
                  return combo.startTick();
               } else {
                  CloverUnrealSword.Cut swing = holder instanceof ServerPlayer p ? CloverUnrealSword.cut(p, holder.level().getGameTime()) : null;
                  if (swing != null) {
                     return swing.swingStart();
                  } else {
                     CloverCastService.Running cast = CloverCastService.casting(holder);
                     return cast != null ? cast.startTick() : holder.level().getGameTime();
                  }
               }
            }
         }
      );
   }

   private static synchronized CombatSwings.Table table() {
      if (table == null) {
         try (Reader in = new InputStreamReader(CombatSwings.class.getResourceAsStream("/blockclover/combat_table.json"), StandardCharsets.UTF_8)) {
            table = parse(JsonParser.parseReader(in).getAsJsonObject());
         } catch (IOException var5) {
            throw new UncheckedIOException(var5);
         }
      }

      return table;
   }

   private static CombatSwings.Table parse(JsonObject j) {
      Map<String, List<CombatSwings.Arc>> combos = new HashMap<>();
      Set<String> antiMagic = new HashSet<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("swings").entrySet()) {
         JsonObject combo = e.getValue().getAsJsonObject();
         List<CombatSwings.Arc> steps = new ArrayList<>();
         combo.getAsJsonArray("steps").forEach(s -> steps.add(arc(s.getAsJsonObject())));
         combos.put(e.getKey(), List.copyOf(steps));
         if (combo.has("antiMagic") && combo.get("antiMagic").getAsBoolean()) {
            antiMagic.add(e.getKey());
         }
      }

      Map<String, CombatSwings.Arc> pages = new HashMap<>();

      for (Entry<String, JsonElement> ex : j.getAsJsonObject("moves").entrySet()) {
         if (ex.getValue().getAsJsonObject().has("swing")) {
            pages.put(ex.getKey(), arc(ex.getValue().getAsJsonObject().getAsJsonObject("swing")));
         }
      }

      return new CombatSwings.Table(Map.copyOf(combos), Map.copyOf(pages), Set.copyOf(antiMagic));
   }

   private static CombatSwings.Arc arc(JsonObject o) {
      return new CombatSwings.Arc(
         num(o, "reach", 1.5),
         num(o, "angle", 60.0),
         num(o, "base", -0.5),
         num(o, "top", 2.4),
         num(o, "damage", 0.0),
         (int)num(o, "stun", 0.0),
         num(o, "knockback", 0.0),
         num(o, "lift", 0.0),
         (int)num(o, "before", 3.0),
         (int)num(o, "after", 2.0),
         num(o, "poise", -1.0),
         o.has("breaksGuard") && o.get("breaksGuard").getAsBoolean()
      );
   }

   private static double num(JsonObject o, String key, double fallback) {
      return o.has(key) ? o.get(key).getAsDouble() : fallback;
   }

   @Nullable
   private static CombatSwings.Arc arc(String comboId, int step) {
      List<CombatSwings.Arc> steps = table().combos().get(comboId);
      return steps != null && step >= 0 && step < steps.size() ? steps.get(step) : null;
   }

   public static void contact(LivingEntity fighter, CloverComboService.Running at) {
      CombatSwings.Arc arc = fighter instanceof ServerPlayer ? arc(at.comboId(), at.step()) : null;
      if (arc != null && !(arc.damage() <= 0.0)) {
         Vec3 feet = fighter.position();
         double yaw = Math.toRadians(at.yaw());
         boolean fists = at.comboId().equals("basic_brawl");
         if (!fists) {
            QuestTargets.onComboPath(
               (ServerPlayer)fighter, feet.add(0.0, 1.1, 0.0), feet.add(-Math.sin(yaw) * arc.reach(), 1.1, Math.cos(yaw) * arc.reach()), 0.9
            );
         }

         AABB box = new AABB(feet, feet)
            .inflate(arc.reach() + 1.0, 0.0, arc.reach() + 1.0)
            .expandTowards(0.0, arc.top(), 0.0)
            .expandTowards(0.0, arc.base(), 0.0);
         if (fists) {
            practiceContacts((ServerPlayer)fighter, arc, at.yaw());
         }

         if (TomePowersServer.confinementInPlay()) {
            TomePowersServer.hitWallMelee(fighter, arc.reach(), arc.angle(), arc.damage() * Combat.moveScale(fighter));
         }

         for (LivingEntity e : fighter.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (e != fighter
               && HitShapes.column(feet.add(0.0, arc.base(), 0.0), arc.reach(), 0.0, 0.0, arc.top() - arc.base(), arc.top() - arc.base(), e.getBoundingBox())
               && facing(arc, e, feet, at.yaw())
               && clear(fighter, e)) {
               strike(fighter, e, arc, null, new HitFeelKey(at.comboId(), at.step(), at.step() == table().combos().get(at.comboId()).size() - 1));
            }
         }
      }
   }

   private static boolean facing(CombatSwings.Arc arc, Entity e, Vec3 feet, float yaw) {
      AABB body = e.getBoundingBox();
      Vec3 to = body.getCenter().subtract(feet);
      double halfWidth = Math.max(body.getXsize(), body.getZsize()) / 2.0;
      return new CombatSwings.Arc(Double.MAX_VALUE, arc.angle(), 0.0, 0.0, 0.0, 0, 0.0, 0.0, 0, 0).meets(new Vec3(to.x, 0.0, to.z), halfWidth, yaw);
   }

   @Nullable
   private static Vec3 practiceContacts(ServerPlayer player, CombatSwings.Arc arc, float yaw) {
      Vec3 feet = player.position();
      Vec3 base = feet.add(0.0, arc.base(), 0.0);
      Vec3 point = null;
      double reach = arc.reach() + 1.5;
      double height = arc.top() - arc.base();
      AABB bounds = new AABB(base, base).inflate(reach + 1.0, 0.0, reach + 1.0).expandTowards(0.0, height, 0.0);

      for (DrillProp prop : QuestTargets.candidates(player, bounds)) {
         if (HitShapes.column(base, reach, 0.0, 0.0, height, height, prop.getBoundingBox())
            && facing(arc, prop, feet, yaw)
            && prop.visibleFrom(player)
            && QuestTargets.onFistContact(player, prop)) {
            CloverComboService.confirmedContact(player, prop);
            if (point == null) {
               point = prop.getBoundingBox().getCenter();
            }
         }
      }

      return point;
   }

   public static void impact(String moveId, LivingEntity caster, float yawDeg) {
      CloverSwordAbility sword = CloverSwordAbility.of(moveId);
      CombatSwings.Arc arc = table().pages().get(moveId);
      if (sword != null && !sword.kind().equals("dash") && arc != null && caster.level() instanceof ServerLevel level) {
         Vec3 var22 = sword.impactPoint(caster.position(), yawDeg).add(0.0, arc.base(), 0.0);
         double height = arc.top() - arc.base();
         AABB impact = new AABB(var22, var22).inflate(arc.reach(), 0.0, arc.reach()).expandTowards(0.0, height, 0.0);
         if (caster instanceof ServerPlayer player) {
            for (DrillProp prop : QuestTargets.candidates(player, impact)) {
               if (HitShapes.column(var22, arc.reach(), 0.0, 0.0, height, height, prop.getBoundingBox()) && prop.visibleFrom(player)) {
                  QuestTargets.onSpellContact(player, prop);
               }
            }
         }

         if (TomePowersServer.confinementInPlay()) {
            TomePowersServer.hitWallArea(caster, var22, arc.reach(), arc.damage() * Combat.moveScale(caster));
         }

         ServerPlayer wielder = caster instanceof ServerPlayer p && moveId.equals("asta_demon_slayer_leap_slam") ? p : null;
         boolean strained = wielder != null
            && (CloverUnrealSword.held(wielder) ? CloverDemonSlayerRpg.refreshHeld(wielder) : CloverDemonSlayerRpg.active(wielder));
         NpcSpellContacts.Cue npcCue = NpcSpellContacts.forCast(Combat.claimOf(caster).kit(), moveId);
         HitFeelKey feel = new HitFeelKey(moveId, 0, true);

         for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, impact)) {
            if (e != caster && HitShapes.column(var22, arc.reach(), 0.0, 0.0, height, height, e.getBoundingBox()) && clear(caster, e)) {
               if (wielder != null) {
                  int marks = CloverDemonSlayerRpg.fractures(wielder, e);
                  float before = vitality(e);
                  long guards = CombatState.guardedBlows(e);
                  double damage = CloverDemonSlayerRules.damage(strained, marks);
                  if (strike(wielder, e, arc, caster.position(), damage, feel) && vitality(e) < before) {
                     if (CombatState.guardedBlows(e) == guards) {
                        CloverAstaKit.onNonStandingSwordHit(wielder, e, false);
                     }

                     if (marks > 0) {
                        CloverDemonSlayerRpg.consume(wielder, e);
                     }
                  }
               } else if (npcCue != null) {
                  float before = vitality(e);
                  long guards = CombatState.guardedBlows(e);
                  if (strike(caster, e, arc, caster.position(), feel) && vitality(e) < before && guards == CombatState.guardedBlows(e)) {
                     NpcSpellContacts.play(caster, e, npcCue.sound(), npcCue.gain());
                     npcCue = null;
                  }
               } else {
                  strike(caster, e, arc, caster.position(), feel);
               }
            }
         }
      }
   }

   public static void dash(String move, LivingEntity caster, CloverBladeSweep.Window window, Set<UUID> passed) {
      CombatSwings.Arc arc = table().pages().get(move);
      if (arc != null && caster.level() instanceof ServerLevel level) {
         for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, window.bounds())) {
            if (!passed.contains(victim.getUUID()) && Combat.canHarm(caster, victim) && window.hits(victim.getBoundingBox()) && clear(caster, victim)) {
               passed.add(victim.getUUID());
               if (strike(caster, victim, arc, caster.position(), new HitFeelKey(move, 0, true))) {
                  CloverMoveSounds.contact(caster, move, victim.getBoundingBox().getCenter());
               }
            }
         }

         if (caster instanceof ServerPlayer player) {
            for (DrillProp prop : level.getEntitiesOfClass(DrillProp.class, window.bounds())) {
               if (prop.kind() != DrillProp.Kind.LOG
                  && prop.isPickable()
                  && !passed.contains(prop.getUUID())
                  && window.hits(prop.getBoundingBox())
                  && prop.visibleFrom(caster)
                  && QuestTargets.onSwordContact(player, prop)) {
                  passed.add(prop.getUUID());
                  CloverMoveSounds.contact(caster, move, prop.getBoundingBox().getCenter());
               }
            }
         }
      }
   }

   private static boolean strike(LivingEntity fighter, LivingEntity victim, CombatSwings.Arc arc, @Nullable Vec3 from, HitFeelKey feel) {
      return strike(fighter, victim, arc, from, 1.0, feel);
   }

   private static float vitality(LivingEntity entity) {
      return entity.getHealth() + entity.getAbsorptionAmount();
   }

   private static boolean strike(LivingEntity fighter, LivingEntity victim, CombatSwings.Arc arc, @Nullable Vec3 from, double multiplier, HitFeelKey feel) {
      return strike(fighter, victim, arc, from, multiplier, 0.0, feel);
   }

   private static boolean strike(
      LivingEntity fighter, LivingEntity victim, CombatSwings.Arc arc, @Nullable Vec3 from, double multiplier, double bonusHp, HitFeelKey feel
   ) {
      double damage = arc.damage() * multiplier * Combat.moveScale(fighter);
      if (fighter instanceof ServerPlayer player) {
         damage = RoadTrinkets.meleeHit(player, damage);
      }

      damage = Math.max(0.0, damage + bonusHp);
      HitFeelKey.next(fighter, feel.move(), feel.contact(), feel.last());
      return Combat.strike(
         fighter, victim, new Strike((float)damage, arc.stun(), arc.knockback(), Strike.Kind.HAND, arc.lift(), from, arc.poise(), arc.breaksGuard())
      );
   }

   static int demonSlayerStep(int strike, int steps) {
      return strike >= ComboOneChain.COUNT - 1 ? steps - 1 : strike % (steps - 1);
   }

   @Nullable
   private static CombatSwings.Arc greatswordArc(int strike) {
      List<CombatSwings.Arc> steps = table().combos().get("asta_demon_slayer");
      return steps != null && strike >= 0 && strike < ComboOneChain.COUNT ? steps.get(demonSlayerStep(strike, steps.size())) : null;
   }

   public static int greatswordCutTail(int strike) {
      CombatSwings.Arc arc = greatswordArc(strike);
      return arc == null ? 0 : arc.after();
   }

   public static boolean greatsword(ServerPlayer player, LivingEntity victim, int strike) {
      return greatsword(player, victim, strike, CloverDemonSlayerRpg.active(player), false);
   }

   public static boolean greatsword(ServerPlayer player, LivingEntity victim, int strike, boolean strained, boolean flank) {
      CombatSwings.Arc arc = greatswordArc(strike);
      if (arc != null && !(arc.damage() <= 0.0)) {
         CloverAstaKit.SwordHitPlan plan = CloverAstaKit.takeCurrentSwordPlan();
         float before = vitality(victim);
         long guards = CombatState.guardedBlows(victim);
         boolean landed = strike(
            player,
            victim,
            arc,
            null,
            CloverDemonSlayerRules.damage(strained, 0),
            plan.bonusHp(),
            flank ? new HitFeelKey("asta_demon_slayer_flank_lunge", 0, true) : new HitFeelKey("asta_demon_slayer", strike, strike == ComboOneChain.COUNT - 1)
         );
         if (landed && vitality(victim) < before && CombatState.guardedBlows(victim) == guards && CloverUnrealSword.held(player)) {
            CloverDemonSlayerRpg.gain(player, victim, flank ? 2 : 1);
         }

         return landed;
      } else {
         return false;
      }
   }

   public static void greatswordPath(ServerPlayer player, float yawDeg, int strike) {
      CombatSwings.Arc arc = greatswordArc(strike);
      if (arc != null) {
         Vec3 feet = player.position();
         double yaw = Math.toRadians(yawDeg);
         QuestTargets.onNativeSwordPath(player, feet.add(0.0, 1.1, 0.0), feet.add(-Math.sin(yaw) * arc.reach(), 1.1, Math.cos(yaw) * arc.reach()), 0.9);
         if (TomePowersServer.confinementInPlay()) {
            TomePowersServer.hitWallMelee(player, arc.reach(), arc.angle(), arc.damage() * Combat.moveScale(player));
         }
      }
   }

   public static void probeMelee(@Nullable CombatSwings.MeleeProbe probe) {
      meleeProbe = probe;
   }

   @Nullable
   public static Vec3 meleeContact(ServerPlayer player, int step, float yaw, List<MeleeContactShape.Box> sweep) {
      return meleeLand(player, step, yaw, meleeTouched(player, step, sweep), sweep, true);
   }

   public static List<LivingEntity> meleeTouched(ServerPlayer player, int step, List<MeleeContactShape.Box> sweep) {
      if (meleeProbe != null) {
         meleeProbe.contact(player, step, List.copyOf(sweep));
      }

      List<LivingEntity> touched = new ArrayList<>();
      if (sweep.isEmpty()) {
         return touched;
      } else {
         AABB bounds = sweep.getFirst().bounds();

         for (MeleeContactShape.Box shape : sweep) {
            bounds = bounds.minmax(shape.bounds());
         }

         for (LivingEntity victim : player.level().getEntitiesOfClass(LivingEntity.class, bounds)) {
            if (victim != player && victim.isAlive() && victim.isPickable() && CloverComboService.fistTarget(victim)) {
               AABB box = victim.getBoundingBox();

               for (MeleeContactShape.Box shape : sweep) {
                  if (shape.touches(box)) {
                     touched.add(victim);
                     break;
                  }
               }
            }
         }

         return touched;
      }
   }

   @Nullable
   public static Vec3 meleeLand(ServerPlayer player, int step, float yaw, List<LivingEntity> victims, List<MeleeContactShape.Box> sweep, boolean contactFrame) {
      return meleeLand(player, step, yaw, victims, sweep, contactFrame, 1.0, true);
   }

   @Nullable
   public static Vec3 meleeLand(
      ServerPlayer player, int step, float yaw, List<LivingEntity> victims, List<MeleeContactShape.Box> sweep, boolean contactFrame, double share, boolean main
   ) {
      List<CombatSwings.Arc> fists = table().combos().get("basic_brawl");
      CombatSwings.Arc row = fists.get(step == 4 ? fists.size() - 1 : step);
      CombatSwings.Arc arc = main
         ? row
         : new CombatSwings.Arc(row.reach(), row.angle(), row.base(), row.top(), row.damage(), 0, 0.0, 0.0, row.before(), row.after());
      Vec3 audible = contactFrame ? practiceContacts(player, arc, yaw) : null;
      if (contactFrame && TomePowersServer.confinementInPlay()) {
         TomePowersServer.hitWallMelee(player, arc.reach(), arc.angle(), arc.damage() * share * Combat.moveScale(player));
      }

      for (LivingEntity victim : victims) {
         if (victim.isAlive() && !victim.isRemoved()) {
            CloverRevchiCombat.meleeFinisherNext(player, main && step == 4);
            if (clear(player, victim) && strike(player, victim, arc, null, share, new HitFeelKey("basic_brawl", step, step == 4))) {
               CloverRevchiCombat.onMeleeHit(player, victim, main && step == 4);
               if (audible == null) {
                  audible = impactPoint(victim.getBoundingBox(), sweep);
               }
            }

            if (!HitStun.canAct(player)) {
               break;
            }
         }
      }

      return audible;
   }

   private static Vec3 impactPoint(AABB box, List<MeleeContactShape.Box> sweep) {
      for (MeleeContactShape.Box shape : sweep) {
         if (shape.touches(box)) {
            return shape.center();
         }
      }

      return box.getCenter();
   }

   private static boolean clear(LivingEntity fighter, Entity victim) {
      return SpellClip.clear(fighter.level(), fighter.getEyePosition(), victim.getBoundingBox().getCenter(), fighter);
   }

   @Nullable
   private static CombatSwings.Arc blade(LivingEntity holder) {
      long now = holder.level().getGameTime();
      CloverComboService.Running combo = CloverComboService.running(holder);
      if (combo != null && table().antiMagic().contains(combo.comboId())) {
         CombatSwings.Arc arc = arc(combo.comboId(), combo.step());
         long since = now - combo.startTick() - CloverComboService.hitTick(combo.comboId(), combo.step());
         return arc != null && since >= -arc.before() && since <= arc.after() ? arc : null;
      } else {
         CloverUnrealSword.Cut cut = holder instanceof Player p ? CloverUnrealSword.cut(p, now) : null;
         if (cut != null) {
            if (holder instanceof ServerPlayer sp && CloverAntiMagicStrain.state(sp).burnoutTicks(now) > 0L) {
               return null;
            } else {
               CombatSwings.Arc arc = greatswordArc(cut.strike());
               return arc != null && cut.sinceContact() >= -arc.before() && cut.sinceContact() <= arc.after() ? arc : null;
            }
         } else {
            CloverCastService.Running cast = CloverCastService.casting(holder);
            CombatSwings.Arc arc = cast == null ? null : table().pages().get(cast.moveId());
            return arc != null && now >= cast.impactTick() - arc.before() && now <= cast.impactTick() + arc.after()
               ? new CombatSwings.Arc(arc.reach() + 1.5, 70.0, arc.base(), arc.top(), 0.0, 0, 0.0, 0.0, 0, 0)
               : null;
         }
      }
   }

   @Nullable
   private static CloverUnrealSword.Cut wardCut(LivingEntity holder) {
      if (holder instanceof ServerPlayer p) {
         long now = p.level().getGameTime();
         if (CloverAntiMagicStrain.state(p).burnoutTicks(now) > 0L) {
            return null;
         } else {
            CloverUnrealSword.Cut cut = CloverUnrealSword.cut(p, now);
            return cut != null && CloverAntiMagicRules.wardActive(cut.sinceContact()) ? cut : null;
         }
      } else {
         return null;
      }
   }

   private static float yaw(LivingEntity holder) {
      CloverComboService.Running combo = CloverComboService.running(holder);
      if (combo != null) {
         return combo.yaw();
      } else {
         CloverUnrealSword.Cut cut = holder instanceof Player p ? CloverUnrealSword.cut(p, holder.level().getGameTime()) : null;
         return cut != null ? cut.yaw() : holder.yBodyRot;
      }
   }

   record Arc(
      double reach,
      double angle,
      double base,
      double top,
      double damage,
      int stun,
      double knockback,
      double lift,
      int before,
      int after,
      double poise,
      boolean breaksGuard
   ) {
      Arc(double reach, double angle, double base, double top, double damage, int stun, double knockback, double lift, int before, int after) {
         this(reach, angle, base, top, damage, stun, knockback, lift, before, after, -1.0, false);
      }

      boolean meets(Vec3 at, double radius, double yawDeg) {
         if (!(at.y + radius < this.base) && !(at.y - radius > this.top)) {
            double flat = Math.sqrt(at.x * at.x + at.z * at.z);
            if (flat <= 1.0E-6) {
               return true;
            } else {
               double yaw = Math.toRadians(yawDeg);
               double along = (-Math.sin(yaw) * at.x + Math.cos(yaw) * at.z) / flat;
               if (along < 0.0) {
                  return false;
               } else if (flat <= radius + 0.4) {
                  return true;
               } else {
                  double half = Math.toRadians(this.angle / 2.0) + Math.asin(Math.min(1.0, radius / flat));
                  return flat - radius <= this.reach && Math.acos(Math.max(-1.0, Math.min(1.0, along))) <= half;
               }
            }
         } else {
            return false;
         }
      }
   }

   public interface MeleeProbe {
      void contact(ServerPlayer var1, int var2, List<MeleeContactShape.Box> var3);
   }

   private record Table(Map<String, List<CombatSwings.Arc>> combos, Map<String, CombatSwings.Arc> pages, Set<String> antiMagic) {
   }
}
