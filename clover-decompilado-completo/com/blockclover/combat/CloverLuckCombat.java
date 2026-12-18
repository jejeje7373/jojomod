package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverMeleeTarget;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverModeSyncRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.LuckSkillRules;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCue;
import com.blockclover.skill.SkillEvent;
import com.blockclover.skill.SkillListener;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverLuckCombat {
   private static final Identifier SPEED_MOD = BlockClover.id("luck_movement");
   private static final Identifier JUMP_MOD = BlockClover.id("luck_jump");
   private static final Identifier SKILL_SLOW_MOD = BlockClover.id("luck_current_break_slow");
   private static final Map<LivingEntity, CloverLuckCombat.State> STATES = new HashMap<>();
   private static final Map<LivingEntity, CloverLuckCombat.VictimSlow> VICTIM_SLOWS = new HashMap<>();
   private static volatile boolean listenersRegistered;
   @Nullable
   private static BiConsumer<ServerPlayer, CloverLuckCombat.PracticeSelection> practiceSelectionObserver;
   @Nullable
   private static CloverLuckCombat.FinisherObserver finisherObserver;
   @Nullable
   private static CloverLuckCombat.PracticeBurstObserver practiceBurstObserver;
   private static final List<String> ALL_SKILL_CUES = List.of(
      "leader",
      "leader_forked",
      "strike",
      "strike_forked",
      "warning",
      "warning_slow",
      "warning_self",
      "warning_slow_self",
      "hit",
      "hit_forked",
      "riposte",
      "cover",
      "slow",
      "slow_self",
      "normal_dodge",
      "counterbeat",
      "circuit",
      "overcharged_contact",
      "cuff",
      "absorb",
      "copper_toe",
      "copper_knuckles",
      "blue_afterglow",
      "dry_ground",
      "bright_sole",
      "clear_air",
      "dancing_heel",
      "laughing_retreat",
      "rain_runner"
   );

   public static void observePracticeSelection(@Nullable BiConsumer<ServerPlayer, CloverLuckCombat.PracticeSelection> observer) {
      practiceSelectionObserver = observer;
   }

   private CloverLuckCombat() {
   }

   public static double speedMultiplier(boolean boots, boolean gloves, double castFactor) {
      double mult = 1.0;
      if (boots) {
         mult += CloverLuckKit.DATA.equipment().boots().speedBonus();
      }

      if (boots && gloves) {
         mult += CloverLuckKit.DATA.equipment().synergy().extraSpeedBonus();
      }

      return mult * castFactor;
   }

   public static double upkeepPerSecond(boolean boots, boolean gloves) {
      if (boots && gloves) {
         return CloverLuckKit.DATA.equipment().synergy().upkeepPerSec();
      } else if (boots) {
         return CloverLuckKit.DATA.equipment().boots().upkeepPerSec();
      } else {
         return gloves ? CloverLuckKit.DATA.equipment().gloves().upkeepPerSec() : 0.0;
      }
   }

   public static double blitzRange(boolean boots, boolean overcharged) {
      CloverLuckKit.Page p = CloverLuckKit.page("luck_lightning_blitz");
      double r = p.baseRange();
      if (boots) {
         r += CloverLuckKit.DATA.equipment().boots().blitzRangeBonus();
      }

      if (overcharged) {
         r += p.overchargeRangeBonus();
      }

      return r;
   }

   public static double blitzDamage(boolean gloves, boolean overcharged) {
      CloverLuckKit.Page p = CloverLuckKit.page("luck_lightning_blitz");
      return overcharged ? p.overchargeDamage() : p.baseDamage() + (gloves ? CloverLuckKit.DATA.equipment().gloves().blitzDamageBonus() : 0.0);
   }

   public static double flickerCounterDamage(boolean boots, boolean gloves) {
      CloverLuckKit.Page p = CloverLuckKit.page("luck_mana_sense_flicker");
      if (boots && gloves) {
         return p.bothDamage();
      } else {
         return gloves ? p.glovesDamage() : p.baseDamage();
      }
   }

   public static int[] orbShotTicks(boolean gloves) {
      CloverLuckKit.Page p = CloverLuckKit.page("luck_thunderclap_crumbling_orb");
      return gloves ? p.shotsGloves() : p.shotsBare();
   }

   public static double orbDamagePerHit(boolean gloves, boolean overcharged) {
      CloverLuckKit.Page p = CloverLuckKit.page("luck_thunderclap_crumbling_orb");
      if (overcharged) {
         return p.overchargeDamagePerOrb();
      } else {
         return gloves ? p.glovesDamagePerOrb() : p.baseDamagePerOrb();
      }
   }

   public static double dodgeDistance(boolean boots) {
      return boots ? CloverLuckKit.DATA.combat().bootsDodgeDistance() : CloverLuckKit.DATA.combat().dodgeDistance();
   }

   public static int dodgeCooldown(boolean boots) {
      return boots ? CloverLuckKit.DATA.combat().bootsDodgeCooldown() : CloverLuckKit.DATA.combat().dodgeCooldown();
   }

   public static int fullChargeEquipMana(boolean hasBoots, boolean hasGloves) {
      if (hasBoots && hasGloves) {
         return 0;
      } else if (!hasBoots && !hasGloves) {
         return CloverLuckKit.DATA.equipment().synergy().fullEquipMana();
      } else {
         return hasBoots ? CloverLuckKit.DATA.equipment().gloves().equipMana() : CloverLuckKit.DATA.equipment().boots().equipMana();
      }
   }

   public static int selectMeleeForm(boolean boots, boolean gloves, boolean sprinting) {
      if (boots && sprinting) {
         return 4;
      } else if (boots && gloves) {
         return 3;
      } else if (boots) {
         return 2;
      } else {
         return gloves ? 1 : 0;
      }
   }

   public static int meleeCueStep(int form, int step) {
      return switch (form) {
         case 1 -> 10 + Math.clamp((long)step, 0, 3);
         case 2 -> Math.clamp((long)step, 0, 3);
         case 3 -> 20 + Math.clamp((long)step, 0, 3);
         case 4 -> 30;
         default -> Math.clamp((long)step, 0, 3);
      };
   }

   private static long now(LivingEntity e) {
      return e.level().getGameTime();
   }

   private static CloverLuckCombat.State state(LivingEntity e) {
      return STATES.computeIfAbsent(e, CloverLuckCombat.State::new);
   }

   public static boolean holds(LivingEntity e) {
      return CloverPlayerGrimoire.is(e, "luck");
   }

   public static boolean busy(LivingEntity e) {
      CloverLuckCombat.State s = STATES.get(e);
      if (s == null) {
         return false;
      } else {
         long t = now(e);
         return t < s.busy || t < s.whiffUntil || s.blitz != null || s.flicker != null;
      }
   }

   public static long busyUntil(LivingEntity e) {
      CloverLuckCombat.State s = STATES.get(e);
      if (s == null) {
         return Long.MIN_VALUE;
      } else {
         return s.blitz == null && s.flicker == null ? Math.max(s.busy, s.whiffUntil) : Long.MAX_VALUE;
      }
   }

   public static long dodgeReadyAt(LivingEntity e) {
      CloverLuckCombat.State s = STATES.get(e);
      return s == null ? Long.MIN_VALUE : s.dodgeReady;
   }

   public static long dodgeEndAt(LivingEntity e) {
      CloverLuckCombat.State s = STATES.get(e);
      return s == null ? Long.MIN_VALUE : s.dodgeEnd;
   }

   public static boolean dodgeHeld(ServerPlayer player) {
      CloverLuckCombat.State s = STATES.get(player);
      return !holds(player)
         || !player.isAlive()
         || player.isSpectator()
         || player.isPassenger()
         || !CloverPages.freeOfLocks(player)
         || CloverNoelleCombat.cannotCast(player)
         || CloverMagnaCombat.isCaged(player)
         || s != null && (now(player) < s.whiffUntil || s.blitz != null || s.flicker != null);
   }

   public static boolean handlesMelee(LivingEntity e) {
      if (!holds(e)) {
         return false;
      } else {
         CloverLuckCombat.State s = STATES.get(e);
         return s != null && (s.hasBoots() || s.hasGloves());
      }
   }

   public static boolean inFlicker(LivingEntity e) {
      CloverLuckCombat.State s = STATES.get(e);
      return s != null && s.flicker != null && now(e) < s.flicker.start + CloverLuckKit.page("luck_mana_sense_flicker").windowTicks();
   }

   private static boolean enemy(LivingEntity a, LivingEntity b) {
      return b != a && b.isAlive() && !CloverLotusCombat.ally(a, b) && Combat.canHarm(a, b) && CloverLotusCombat.canTarget(a, b);
   }

   private static boolean visible(LivingEntity a, Vec3 from, Vec3 to) {
      return a.level().isLoaded(BlockPos.containing(to)) && SpellClip.clear(a.level(), from, to, a);
   }

   private static void refreshAim(CloverLuckCombat.Cast c) {
      LivingEntity f = c.state.owner;
      Vec3 raw = c.directedAim != null
         ? c.directedAim.get()
         : (
            f instanceof ServerPlayer p
               ? CloverCastService.aim(p, p.level(), c.id)
               : (f instanceof Mob m && m.getTarget() != null ? m.getTarget().position() : f.position().add(f.getLookAngle().scale(12.0)))
         );
      if (raw == null || !Double.isFinite(raw.x + raw.y + raw.z)) {
         raw = f.position().add(f.getLookAngle().scale(12.0));
      }

      double range = c.page.range() > 0.0 ? c.page.range() : 12.0;
      Vec3 eye = f.getEyePosition();
      Vec3 delta = raw.subtract(eye);
      double dist = delta.length();
      double flat = Math.hypot(raw.x - f.getX(), raw.z - f.getZ());
      c.origin = f.position();
      c.yaw = flat < 0.05 ? f.getYRot() : (float)Math.toDegrees(Math.atan2(-(raw.x - f.getX()), raw.z - f.getZ()));
      if (dist > range && dist > 1.0E-5) {
         c.aim = eye.add(delta.scale(range / dist));
      } else {
         c.aim = raw;
      }
   }

   public static boolean cast(ServerPlayer p, String id) {
      ensureRegistered();
      if (holds(p)
         && CloverLuckKit.isPage(id)
         && CloverPages.unlocked(p, id)
         && p.isAlive()
         && !p.isSpectator()
         && !p.isPassenger()
         && !CloverMagnaCombat.isCaged(p)
         && !CloverNoelleCombat.cannotCast(p)
         && HitStun.canAct(p)) {
         CloverLuckCombat.State s = state(p);
         long t = now(p);
         if ("luck_thunder_god_boots".equals(id) && s.hasBoots()) {
            endEquipment(s, s.boots, -1, true);
            sync(s);
            return true;
         } else if ("luck_thunder_god_gloves".equals(id) && s.hasGloves()) {
            endEquipment(s, s.gloves, -1, true);
            sync(s);
            return true;
         } else if (t >= s.busy && t >= s.whiffUntil && s.blitz == null && s.flicker == null && !CloverModeService.active(p.getUUID())) {
            if (!(CloverLuckKit.cooldownLeft(p, id, 0.0F) > 0.0F) && s.cooldowns.getOrDefault(id, 0L) <= t) {
               boolean equipPiece = "luck_thunder_god_boots".equals(id) || "luck_thunder_god_gloves".equals(id);
               boolean swapped = false;
               double cost;
               if (equipPiece) {
                  if (!CloverMana.canCast(p)) {
                     return false;
                  }

                  syncCooldownsFromDurable(p, s.skills, t);
                  SkillBuild liveBuild = CloverSkills.of(p);
                  String piece = "luck_thunder_god_boots".equals(id) ? "boots" : "gloves";
                  double baseMana = "luck_thunder_god_boots".equals(id)
                     ? CloverLuckKit.DATA.equipment().boots().equipMana()
                     : CloverLuckKit.DATA.equipment().gloves().equipMana();
                  double effectiveBase = LuckSkillRules.equipManaCost(baseMana, s.skills, piece, s.hasBoots(), s.hasGloves(), t, liveBuild);
                  cost = p.isCreative() ? 0.0 : CloverCastRules.manaCost(effectiveBase, CloverStats.derived(p).manaCost());
                  if (cost > 0.0 && CloverCastRules.checkMana(cost, CloverMana.of(p).exhausted(), CloverMana.current(p)) != CloverCastRules.Refusal.NONE) {
                     return false;
                  }

                  swapped = LuckSkillRules.canArmQuickChange(s.skills, piece, s.hasBoots(), s.hasGloves(), t, liveBuild);
               } else {
                  if (CloverMana.refusal(p, id) != CloverCastRules.Refusal.NONE) {
                     return false;
                  }

                  cost = CloverMana.cost(p, id);
               }

               if (cost > 0.0) {
                  CloverMana.drain(p, cost);
               }

               if (!swappingSoloComboPage(s, id)) {
                  stopMelee(s);
               }

               endGuard(s);
               CloverComboService.stop(p);
               startSpell(s, id, t, null, swapped);
               if (!equipPiece) {
                  applyCooldown(s, id, CloverLuckKit.cooldown(p, id), t);
               }

               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean toggleFullCharge(ServerPlayer p) {
      ensureRegistered();
      if (holds(p)
         && p.isAlive()
         && !p.isSpectator()
         && !p.isPassenger()
         && CloverPages.unlocked(p, "luck_thunder_god_boots")
         && CloverPages.unlocked(p, "luck_thunder_god_gloves")
         && !CloverMagnaCombat.isCaged(p)
         && !CloverNoelleCombat.cannotCast(p)
         && HitStun.canAct(p)) {
         CloverLuckCombat.State s = state(p);
         long t = now(p);
         boolean hasB = s.hasBoots();
         boolean hasG = s.hasGloves();
         if (hasB && hasG) {
            endEquipment(s, s.boots, -1, true);
            endEquipment(s, s.gloves, -1, true);
            s.staticStacks = 0;
            s.staticUntil = 0L;
            sync(s);
            return true;
         } else if (t >= s.busy && t >= s.whiffUntil && s.blitz == null && s.flicker == null && !CloverModeService.active(p.getUUID())) {
            if (hasB || !(CloverLuckKit.cooldownLeft(p, "luck_thunder_god_boots", 0.0F) > 0.0F) && s.cooldowns.getOrDefault("luck_thunder_god_boots", 0L) <= t) {
               if (hasG
                  || !(CloverLuckKit.cooldownLeft(p, "luck_thunder_god_gloves", 0.0F) > 0.0F) && s.cooldowns.getOrDefault("luck_thunder_god_gloves", 0L) <= t) {
                  if (!CloverMana.canCast(p)) {
                     return false;
                  } else {
                     double baseMana = fullChargeEquipMana(hasB, hasG);
                     double cost = p.isCreative() ? 0.0 : CloverCastRules.manaCost(baseMana, CloverStats.derived(p).manaCost());
                     if (cost > 0.0) {
                        CloverCastRules.Refusal refusal = CloverCastRules.checkMana(cost, CloverMana.of(p).exhausted(), CloverMana.current(p));
                        if (refusal != CloverCastRules.Refusal.NONE) {
                           return false;
                        }

                        CloverMana.drain(p, cost);
                     }

                     stopMelee(s);
                     endGuard(s);
                     CloverComboService.stop(p);
                     s.skills.soloOffPiece = null;
                     s.skills.soloOffAt = -100000L;
                     if (!hasB) {
                        startSpell(s, "luck_thunder_god_boots", t, null, false);
                     }

                     if (!hasG) {
                        startSpell(s, "luck_thunder_god_gloves", t, null, false);
                     }

                     sync(s);
                     return true;
                  }
               } else {
                  return false;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean npcCast(LivingEntity owner, String id, Supplier<Vec3> aim) {
      if (!(owner instanceof Player)
         && owner.level() instanceof ServerLevel
         && CloverLuckKit.isPage(id)
         && owner.isAlive()
         && HitStun.canAct(owner)
         && !CloverMagnaCombat.isCaged(owner)
         && !CloverNoelleCombat.cannotCast(owner)) {
         CloverLuckCombat.State s = state(owner);
         long t = now(owner);
         if ("luck_thunder_god_boots".equals(id) && s.hasBoots()) {
            endEquipment(s, s.boots, -1, true);
            sync(s);
            return true;
         } else if ("luck_thunder_god_gloves".equals(id) && s.hasGloves()) {
            endEquipment(s, s.gloves, -1, true);
            sync(s);
            return true;
         } else if (t >= s.busy && t >= s.whiffUntil && s.blitz == null && s.flicker == null) {
            if (t < s.cooldowns.getOrDefault(id, 0L)) {
               return false;
            } else {
               startSpell(s, id, t, aim, false);
               if (!"luck_thunder_god_boots".equals(id) && !"luck_thunder_god_gloves".equals(id)) {
                  s.cooldowns.put(id, t + CloverLuckKit.page(id).cooldown());
               }

               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void applyCooldown(CloverLuckCombat.State s, String id, int ticks, long t) {
      int clamped = Math.max(1, ticks);
      s.cooldowns.put(id, t + clamped);
      if (s.owner instanceof ServerPlayer p) {
         p.getCooldowns().addCooldown(BlockClover.id(id), clamped);
      }
   }

   private static void startSpell(CloverLuckCombat.State s, String id, long t, @Nullable Supplier<Vec3> directedAim, boolean swapped) {
      boolean hadBoots = s.hasBoots();
      boolean hadGloves = s.hasGloves();
      boolean overcharged = ("luck_lightning_blitz".equals(id) || "luck_thunderclap_crumbling_orb".equals(id))
         && s.fullCharge()
         && s.staticStacks >= CloverLuckKit.DATA.staticRule().cap();
      if (overcharged) {
         s.staticStacks = 0;
         s.staticUntil = 0L;
      }

      int castId = CloverSkills.castId(t);
      SkillBuild build = SkillBuild.EMPTY;
      if (s.owner instanceof ServerPlayer sp) {
         CloverSkills.snapshotCast(sp, castId, id);
         build = CloverSkills.ofCast(sp, castId);
      }

      CloverLuckCombat.Cast c = new CloverLuckCombat.Cast(s, id, t, castId, build, hadGloves, overcharged, directedAim);
      s.casts.add(c);
      int busyTicks = "luck_thunderclap_crumbling_orb".equals(id) && hadGloves
         ? Math.max(1, c.page.busyTo() - CloverLuckKit.DATA.equipment().gloves().orbSpeedupTicks())
         : c.page.busyTo();
      if (!swappingSoloComboPage(s, id)) {
         s.busy = Math.max(s.busy, t + busyTicks);
      }

      c.emit("cast", -1, null, c.aim);
      switch (id) {
         case "luck_thunder_god_boots":
            c.committed = true;
            s.boots = c;
            if (s.owner instanceof ServerPlayer sp) {
               syncCooldownsFromDurable(sp, s.skills, t);
            }

            if (LuckSkillRules.onBootsOn(s.skills, hadGloves, swapped, t, build) && s.owner instanceof ServerPlayer sp) {
               commitCooldownsToDurable(sp, s.skills, t);
            }

            c.emit("release", -1, null, c.origin);
            break;
         case "luck_thunder_god_gloves":
            c.committed = true;
            s.gloves = c;
            if (s.owner instanceof ServerPlayer sp) {
               syncCooldownsFromDurable(sp, s.skills, t);
            }

            if (LuckSkillRules.onGlovesOn(s.skills, hadBoots, swapped, t, build) && s.owner instanceof ServerPlayer sp) {
               commitCooldownsToDurable(sp, s.skills, t);
            }

            c.emit("release", -1, null, c.origin);
            break;
         case "luck_lightning_blitz":
            s.blitz = c;
            c.emit("tell", -1, null, c.origin);
            break;
         case "luck_mana_sense_flicker":
            c.committed = true;
            s.flicker = c;
            c.emit("tell", -1, null, c.origin);
         case "luck_thunderclap_crumbling_orb":
      }

      sync(s);
   }

   private static void endEquipment(CloverLuckCombat.State s, @Nullable CloverLuckCombat.Cast c, int reason, boolean startCooldown) {
      if (c != null && c.off < 0L && !c.ended) {
         long t = now(s.owner);
         c.off = t;
         c.origin = s.owner.position();
         boolean wasBoots = s.boots == c;
         boolean wasGloves = s.gloves == c;
         if (wasBoots) {
            s.boots = null;
         }

         if (wasGloves) {
            s.gloves = null;
         }

         if (wasBoots) {
            LuckSkillRules.onBootsOff(s.skills, s.hasGloves(), t);
         }

         if (wasGloves) {
            LuckSkillRules.onGlovesOff(s.skills, s.hasBoots(), t);
         }

         if (!s.fullCharge()) {
            s.staticStacks = 0;
            s.staticUntil = 0L;
         }

         if (startCooldown) {
            int cd = s.owner instanceof Player p ? CloverLuckKit.cooldown(p, c.id) : c.page.cooldown();
            applyCooldown(s, c.id, cd, t);
         }

         c.emit("off", reason, null, c.origin);
      }
   }

   private static void cancel(CloverLuckCombat.Cast c) {
      CloverLuckCombat.State s = c.state;
      long t = now(s.owner);
      if (s.blitz == c) {
         s.blitz = null;
      }

      if (s.flicker == c) {
         s.flicker = null;
      }

      if (s.owner instanceof ServerPlayer p) {
         int remaining = (int)Math.max(1L, c.start + CloverLuckKit.cooldown(p, c.id) / 2 - t);
         applyCooldown(s, c.id, remaining, t);
         CloverSkills.endCast(p, c.castId);
      }

      c.emit("cancel", -1, null, s.owner.position());
      c.ended = true;
      s.busy = Math.min(s.busy, t);
   }

   public static void interrupted(LivingEntity e) {
      CloverLuckCombat.State s = STATES.get(e);
      if (s != null) {
         endGuard(s);
         s.dodgeEnd = 0L;
         stopMelee(s);
         long t = now(e);

         for (CloverLuckCombat.Cast c : List.copyOf(s.casts)) {
            if (!c.ended && c.off < 0L) {
               if (!c.committed && t < c.start + c.page.commit()) {
                  cancel(c);
               } else if (c == s.flicker) {
                  s.flicker = null;
                  c.ended = true;
                  c.emit("cancel", -1, null, e.position());
               }
            }
         }

         sync(s);
      }
   }

   public static boolean defend(ServerPlayer player, int action, int strafe, int forward) {
      return defend(player, action, strafe, forward, Float.NaN);
   }

   public static boolean defend(ServerPlayer player, int action, int strafe, int forward, float clientYaw) {
      ensureRegistered();
      if (action == 0) {
         CloverLuckCombat.State existing = STATES.get(player);
         if (existing != null && existing.guarding) {
            endGuard(existing);
            sync(existing);
            return true;
         } else {
            return false;
         }
      } else if ((action == 1 || action == 2)
         && Math.abs(strafe) <= 1
         && Math.abs(forward) <= 1
         && holds(player)
         && player.isAlive()
         && !player.isSpectator()
         && !player.isPassenger()
         && CloverPages.free(player)
         && !CloverNoelleCombat.cannotCast(player)
         && !CloverMagnaCombat.isCaged(player)) {
         CloverLuckCombat.State s = state(player);
         long t = now(player);
         if (t < s.whiffUntil || s.blitz != null || s.flicker != null) {
            return false;
         } else if (action == 1) {
            if (!s.guarding && s.guardPressed != t) {
               stopMelee(s);
               s.guarding = true;
               s.guardPressed = t;
               HitStun.guard(player, t + 2L);
               sync(s);
               return true;
            } else {
               return false;
            }
         } else if (t < s.dodgeReady) {
            return false;
         } else {
            stopMelee(s);
            endGuard(s);
            boolean boots = s.hasBoots();
            boolean gloves = s.hasGloves();
            int ticks = Math.max(1, CloverLuckKit.DATA.combat().dodgeTicks());
            int cd = dodgeCooldown(boots);
            SkillBuild build = CloverSkills.of(player);
            boolean dryGround = player.onGround() && !player.isInWaterOrRain() && !CloverNoelleStatus.of(player).soaked();
            Vec3 fromPos = player.position();
            LuckSkillRules.DodgeStart ds = LuckSkillRules.onDodgeStart(
               s.skills,
               boots,
               gloves,
               dryGround,
               fromPos.x,
               fromPos.y,
               fromPos.z,
               CloverLuckKit.DATA.combat().dodgeDistance(),
               CloverLuckKit.DATA.combat().bootsDodgeDistance(),
               ticks,
               t
            );
            double dist = ds.distance();
            Vec3 dir = new Vec3(strafe == 0 && forward == 0 ? 1.0 : strafe, 0.0, -forward).normalize();
            float yaw = CloverDefaultDodge.travelYaw(player, clientYaw);
            s.dodge = CloverMarsGeometry.world(Vec3.ZERO, yaw, dir).scale(dist / ticks);
            s.dodgeStartTick = t;
            s.dodgePlantTick = ds.plantTick();
            s.dodgeStartPos = fromPos;
            s.dodgeHitBy.clear();
            s.dodgeEnd = t + ticks;
            s.dodgeReady = t + cd;
            Vec3 intendedEnd = fromPos.add(s.dodge.scale(ticks));
            BlockHitResult dodgeWall = SpellClip.clip(player.level(), fromPos.add(0.0, 0.9, 0.0), intendedEnd.add(0.0, 0.9, 0.0), player);
            Vec3 predictedTo = dodgeWall.getType() == Type.MISS ? intendedEnd : new Vec3(dodgeWall.getLocation().x, fromPos.y, dodgeWall.getLocation().z);
            CloverDodgePayload.send(player, t, strafe, forward, ticks, s.dodge.scale(ticks), yaw);
            if (boots) {
               if (ds.emitStreak()) {
                  Map<String, String> cueData = new LinkedHashMap<>();
                  cueData.put("move", "luck_thunder_god_boots");
                  cueData.put("fromX", fmt(fromPos.x));
                  cueData.put("fromY", fmt(fromPos.y));
                  cueData.put("fromZ", fmt(fromPos.z));
                  cueData.put("toX", fmt(predictedTo.x));
                  cueData.put("toY", fmt(predictedTo.y));
                  cueData.put("toZ", fmt(predictedTo.z));
                  cueData.put("at", Long.toString(ds.plantTick()));
                  CloverSkills.cue(player, "normal_dodge", player, new SkillCue(9, fromPos, player.getYRot(), false, cueData));
               }

               PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                  player,
                  new CloverLuckEventPayload(player.getId(), "luck_melee", t, "dodge", -1, -1, fromPos, fromPos, player.getYRot(), t, 0),
                  new CustomPacketPayload[0]
               );
            }

            dodge(s, t);
            syncStatusCues(s, build, t);
            return true;
         }
      } else {
         return false;
      }
   }

   private static void endGuard(CloverLuckCombat.State s) {
      if (s.guarding) {
         s.guarding = false;
         HitStun.guard(s.owner, 0L);
      }
   }

   private static void dodge(CloverLuckCombat.State s, long t) {
      if (s.owner instanceof ServerPlayer p && t < s.dodgeEnd && s.dodge != Vec3.ZERO && s.lastDodgeStep != t) {
         s.lastDodgeStep = t;
         moveSafely(p, s.dodge);
      }
   }

   private static void moveSafely(ServerPlayer p, Vec3 delta) {
      if (p.level().isLoaded(BlockPos.containing(p.position().add(delta)))) {
         Vec3 from = p.position();
         p.move(MoverType.SELF, delta);
         if (p.position().distanceToSqr(from) > 1.0E-7) {
            p.connection
               .teleport(new PositionMoveRotation(p.position(), new Vec3(0.0, p.getDeltaMovement().y, 0.0), 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
         }
      }
   }

   private static boolean swappingSoloComboPage(CloverLuckCombat.State s, String id) {
      return s.melee != null && !s.hasBoots() && !s.hasGloves()
         ? s.melee.form == 2 && "luck_thunder_god_gloves".equals(id) || s.melee.form == 1 && "luck_thunder_god_boots".equals(id)
         : false;
   }

   public static int nextMeleeStep(int form, int nextForm, int step, int count) {
      boolean swap = form == 2 && nextForm == 1 || form == 1 && nextForm == 2;
      return form != nextForm && !swap ? 0 : (step + 1) % count;
   }

   public static boolean melee(ServerPlayer p, float aimYaw, int requestedTargetId) {
      ensureRegistered();
      if (Float.isFinite(aimYaw)
         && handlesMelee(p)
         && p.isAlive()
         && !p.isSpectator()
         && !p.isPassenger()
         && HitStun.canAct(p)
         && !busy(p)
         && !CloverMagnaCombat.isCaged(p)
         && !CloverNoelleCombat.cannotCast(p)) {
         CloverLuckCombat.State s = state(p);
         long t = now(p);
         endGuard(s);
         float yaw = Mth.wrapDegrees(aimYaw);
         int form = selectMeleeForm(s.hasBoots(), s.hasGloves(), p.isSprinting() && s.melee == null);
         if (form == 0) {
            return false;
         } else if (s.melee != null) {
            CloverLuckCombat.Melee m = s.melee;
            if (t >= m.chainTick) {
               int nextForm = selectMeleeForm(s.hasBoots(), s.hasGloves(), false);
               if (nextForm == 0) {
                  return false;
               } else {
                  List<CloverLuckKit.ComboStep> chain = comboSteps(nextForm);
                  int nextStep = t < m.endTick + 6L ? nextMeleeStep(m.form, nextForm, m.step, chain.size()) : 0;
                  Entity target = CloverMeleeTarget.select(p, yaw, requestedTargetId, m.targetId, false);
                  if (target != null) {
                     yaw = CloverMeleeTarget.yaw(p, target, yaw);
                  }

                  beginMeleeStep(s, nextForm, nextStep, yaw, target == null ? -1 : target.getId(), requestedTargetId, t);
                  return true;
               }
            } else if (m.queued) {
               return false;
            } else {
               Entity target = CloverMeleeTarget.select(p, yaw, requestedTargetId, m.targetId, false);
               m.queued = true;
               m.queuedYaw = target != null ? CloverMeleeTarget.yaw(p, target, yaw) : yaw;
               m.queuedTargetId = target == null ? -1 : target.getId();
               m.queuedAimId = requestedTargetId;
               if (practiceSelectionObserver != null) {
                  practiceSelectionObserver.accept(
                     p,
                     new CloverLuckCombat.PracticeSelection(
                        "queue",
                        m.startTick,
                        m.form,
                        m.step,
                        m.queuedYaw,
                        m.def.reach() + 0.85,
                        m.queuedTargetId,
                        requestedTargetId,
                        m.aimedPropId,
                        false,
                        -1,
                        -1,
                        false
                     )
                  );
               }

               return true;
            }
         } else {
            int startStep = t <= s.comboBridgeUntil && form != 4 ? 1 : 0;
            s.comboBridgeUntil = 0L;
            Entity target = CloverMeleeTarget.select(p, yaw, requestedTargetId, -1, false);
            if (target != null) {
               yaw = CloverMeleeTarget.yaw(p, target, yaw);
            }

            beginMeleeStep(s, form, startStep, yaw, target == null ? -1 : target.getId(), requestedTargetId, t);
            return true;
         }
      } else {
         return false;
      }
   }

   private static List<CloverLuckKit.ComboStep> comboSteps(int form) {
      return switch (form) {
         case 1 -> CloverLuckKit.DATA.combos().gloves();
         case 2 -> CloverLuckKit.DATA.combos().boots();
         case 3 -> CloverLuckKit.DATA.combos().both();
         case 4 -> List.of(CloverLuckKit.DATA.combos().sprint());
         default -> CloverLuckKit.DATA.combos().bare();
      };
   }

   private static void beginMeleeStep(CloverLuckCombat.State s, int form, int stepIndex, float yaw, int targetId, int requestedTargetId, long t) {
      List<CloverLuckKit.ComboStep> list = comboSteps(form);
      int idx = Math.floorMod(stepIndex, list.size());
      CloverLuckKit.ComboStep def = list.get(idx);
      CloverLuckCombat.Melee m = new CloverLuckCombat.Melee();
      m.form = form;
      m.step = idx;
      m.def = def;
      m.startTick = t;
      m.hitTick = t + def.hit();
      m.chainTick = t + def.chain();
      m.endTick = t + def.length();
      m.yaw = yaw;
      m.targetId = targetId;
      m.build = CloverSkills.of(s.owner);
      if (s.owner instanceof ServerPlayer player) {
         DrillProp aimed = requestedPracticeProp(player, requestedTargetId, def.reach() + 0.85);
         boolean triedFallback = aimed == null;
         if (triedFallback) {
            aimed = aimedPracticeProp(player, def.reach() + 0.85);
         }

         if (aimed != null) {
            m.aimedPropId = aimed.getId();
         }

         if (practiceSelectionObserver != null) {
            practiceSelectionObserver.accept(
               player,
               new CloverLuckCombat.PracticeSelection(
                  "commit",
                  t,
                  form,
                  idx,
                  yaw,
                  def.reach() + 0.85,
                  targetId,
                  requestedTargetId,
                  m.aimedPropId,
                  triedFallback,
                  triedFallback ? m.aimedPropId : -1,
                  m.aimedPropId,
                  false
               )
            );
         }
      }

      m.totalMoveTicks = Math.max(1, def.hit());
      m.forward = CloverMarsGeometry.world(Vec3.ZERO, yaw, new Vec3(0.0, 0.0, -1.0));
      m.originX = s.owner.getX();
      m.originZ = s.owner.getZ();
      if (def.rootTravel() <= 1.0E-8) {
         m.movedTicks = m.totalMoveTicks;
         m.travelSettled = true;
      }

      s.melee = m;
      CloverLotusCombat.swing(s.owner);
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         s.owner,
         new CloverLuckEventPayload(
            s.owner.getId(), "luck_melee", t, "swing", meleeCueStep(form, idx), targetId, s.owner.position(), s.owner.position(), yaw, t, 0
         ),
         new CustomPacketPayload[0]
      );
      sync(s);
   }

   private static void stopMelee(CloverLuckCombat.State s) {
      CloverLuckCombat.Melee m = s.melee;
      if (m != null) {
         if (!m.travelSettled
            && s.owner instanceof ServerPlayer p
            && (!m.hasClientPred || Math.hypot(m.clientPredX - p.getX(), m.clientPredZ - p.getZ()) > 0.08)) {
            syncTravelEndpoint(p);
         }

         s.melee = null;
      }
   }

   private static void syncTravelEndpoint(ServerPlayer p) {
      if (p.isAlive() && !p.isRemoved() && !p.isPassenger()) {
         PositionMoveRotation endpoint = new PositionMoveRotation(new Vec3(p.getX(), 0.0, p.getZ()), Vec3.ZERO, 0.0F, 0.0F);
         p.connection.teleport(endpoint, Set.of(Relative.Y, Relative.X_ROT, Relative.Y_ROT, Relative.DELTA_Y));
      }
   }

   public static boolean controlsTravel(ServerPlayer p) {
      CloverLuckCombat.State s = STATES.get(p);
      return s != null && s.melee != null && !s.melee.travelSettled;
   }

   public static void recordTravelPrediction(ServerPlayer p, double x, double z) {
      CloverLuckCombat.State s = STATES.get(p);
      if (s != null && s.melee != null) {
         CloverLuckCombat.Melee m = s.melee;
         m.clientPredX = x;
         m.clientPredZ = z;
         m.hasClientPred = true;
         if (m.movedTicks >= m.totalMoveTicks
            && !m.travelSettled
            && (m.form != 2 || m.hitDone || m.heldTravel <= 1.0E-8)
            && Math.hypot(x - p.getX(), z - p.getZ()) <= 0.08) {
            m.travelSettled = true;
         }
      }
   }

   public static double bootsDirectionalMultiplier(LivingEntity entity, double strafe, double forward) {
      CloverLuckStatus status = CloverLuckStatus.of(entity);
      if (!status.boots() && status.skillStrafePct() <= 0.0F && status.skillRetreatPct() <= 0.0F) {
         return 1.0;
      } else {
         boolean committedMelee = false;
         if (status.meleeStep() >= 0) {
            CloverLuckKit.ComboStep def = CloverLuckMeleeRules.stepDef(status.meleeForm(), status.meleeStep());
            if (def != null && def.rootTravel() > 1.0E-8) {
               committedMelee = entity.level().getGameTime() < status.meleeStart() + Math.max(1, def.hit());
            }
         }

         boolean blocked = !entity.isAlive()
            || entity.isSprinting()
            || entity.isShiftKeyDown()
            || entity.isCrouching()
            || entity.isUsingItem()
            || entity.isPassenger()
            || entity.isInWater()
            || entity.isInLava()
            || entity.isFallFlying()
            || entity.onClimbable()
            || entity.isSpectator()
            || entity instanceof Player p && (p.getAbilities().flying || CloverMana.of(p).exhausted())
            || status.guarding()
            || committedMelee
            || status.speed() < 1.0F
            || status.whiffUntil() > entity.level().getGameTime();
         return LuckSkillRules.directionalSpeedMultiplierFromSynced(
            status.boots(),
            blocked,
            strafe,
            forward,
            CloverLuckKit.DATA.equipment().boots().strafeBackBonus(),
            status.skillStrafePct(),
            status.skillRetreatPct()
         );
      }
   }

   private static void tickMelee(CloverLuckCombat.State s, long t) {
      CloverLuckCombat.Melee m = s.melee;
      if (m != null) {
         boolean bootsRelease = m.form == 2 && m.heldTravel > 1.0E-8 && !m.hitDone && t >= m.hitTick;
         if ((m.movedTicks < m.totalMoveTicks || bootsRelease) && s.owner instanceof ServerPlayer p) {
            double dist = m.movedTicks < m.totalMoveTicks ? CloverLuckMeleeRules.rootTravelDelta(m.movedTicks++, m.totalMoveTicks, m.def.rootTravel()) : 0.0;
            if (m.form == 2) {
               double requested = dist + m.heldTravel;
               CloverLuckMeleeRules.BootsKickResult res = CloverLuckMeleeRules.limitBootsKickStep(p, m.forward, requested, e -> enemy(p, e));
               m.heldTravel = res.heldTravel();
               Vec3 step = m.forward.scale(res.travel());
               if (step.horizontalDistanceSqr() > 1.0E-10 && p.level().isLoaded(BlockPos.containing(p.position().add(step)))) {
                  p.setDeltaMovement(0.0, p.getDeltaMovement().y, 0.0);
                  p.move(MoverType.SELF, step);
                  p.connection.resetPosition();
               }
            } else if (dist > 1.0E-8) {
               Vec3 step = CloverLuckMeleeRules.limitStep(p, m.step, m.yaw, m.targetId, m.forward.scale(dist), e -> enemy(p, e));
               if (step.horizontalDistanceSqr() > 1.0E-10 && p.level().isLoaded(BlockPos.containing(p.position().add(step)))) {
                  p.setDeltaMovement(0.0, p.getDeltaMovement().y, 0.0);
                  p.move(MoverType.SELF, step);
                  p.connection.resetPosition();
               }
            }
         }

         if (m.movedTicks >= m.totalMoveTicks && !m.travelSettled && (m.form != 2 || m.hitDone || m.heldTravel <= 1.0E-8) && s.owner instanceof ServerPlayer px
            )
          {
            if (m.hasClientPred && Math.hypot(m.clientPredX - px.getX(), m.clientPredZ - px.getZ()) <= 0.08) {
               m.travelSettled = true;
            } else if (t >= m.hitTick + 2L) {
               m.travelSettled = true;
               syncTravelEndpoint(px);
            }
         }

         if (!m.hitDone && t >= m.hitTick) {
            m.hitDone = true;
            resolveMeleeHit(s, m, t);
         }

         if (m.queued && t >= m.chainTick) {
            int nextForm = selectMeleeForm(s.hasBoots(), s.hasGloves(), false);
            if (nextForm == 0) {
               stopMelee(s);
            } else {
               List<CloverLuckKit.ComboStep> chain = comboSteps(nextForm);
               int nextStep = nextMeleeStep(m.form, nextForm, m.step, chain.size());
               beginMeleeStep(s, nextForm, nextStep, m.queuedYaw, m.queuedTargetId, m.queuedAimId, t);
            }
         } else {
            if (t >= m.endTick) {
               stopMelee(s);
            }
         }
      }
   }

   private static void resolveMeleeHit(CloverLuckCombat.State s, CloverLuckCombat.Melee m, long t) {
      LivingEntity owner = s.owner;
      double reach = m.def.reach();
      Vec3 eye = owner.getEyePosition();
      Vec3 propContact = owner instanceof ServerPlayer player ? practiceMeleeContact(player, m) : null;
      AABB box = owner.getBoundingBox().inflate(reach + 0.6, 0.8, reach + 0.6);
      List<LivingEntity> candidates = owner.level().getEntitiesOfClass(LivingEntity.class, box, e -> enemy(owner, e));
      LivingEntity best = null;
      double bestDist = Double.POSITIVE_INFINITY;

      for (LivingEntity cand : candidates) {
         double flat = Math.hypot(cand.getX() - owner.getX(), cand.getZ() - owner.getZ());
         if (!(flat > reach + cand.getBbWidth() * 0.5)
            && CombatRules.faces(m.yaw, cand.getX() - owner.getX(), cand.getZ() - owner.getZ(), 85.0)
            && visible(owner, eye, cand.getBoundingBox().getCenter())
            && flat < bestDist) {
            bestDist = flat;
            best = cand;
         }
      }

      boolean comboFinisher = m.form != 4 && m.step == comboSteps(m.form).size() - 1;
      boolean overchargedFinisher = m.def.finisher() && s.fullCharge() && s.staticStacks >= CloverLuckKit.DATA.staticRule().cap();
      boolean landed = false;
      boolean strikeGuarded = false;
      Vec3 primaryPrePos = best != null ? best.position() : Vec3.ZERO;
      double dealtHp = 0.0;
      LuckSkillRules.MeleePreHit skillPre = LuckSkillRules.MeleePreHit.NONE;
      if (best != null) {
         if (owner instanceof ServerPlayer sp) {
            syncCooldownsFromDurable(sp, s.skills, t);
         }

         boolean willGuard = isFrontGuarding(best, owner.position(), false);
         skillPre = LuckSkillRules.computeMeleePreHit(
            s.skills, s.hasBoots(), s.hasGloves(), m.form, comboFinisher, owner.isShiftKeyDown(), willGuard, t, m.build
         );
         double scaledBase = (m.def.damage() + (overchargedFinisher ? CloverLuckKit.DATA.equipment().synergy().finisherBonus() : 0.0))
            * CloverMagnaCombat.power(owner);
         double flatBonus = skillPre.finisherBonusHp() + skillPre.counterbeatBonusHp() + skillPre.quickChangeBonusHp();
         double focusMult = owner instanceof Player p ? RoadTrinkets.spellHit(p, "luck_melee", 1.0F) : 1.0;
         double adjustedFlat = focusMult > 1.0E-4 ? flatBonus / focusMult : flatBonus;
         float damage = (float)(scaledBase + adjustedFlat);
         long guardedBefore = Combat.guardedBlows(best);
         double hpBefore = best.getHealth() + best.getAbsorptionAmount();
         if (skillPre.quickChangeBonusHp() > 0.0) {
            HitFeelKey.next(owner, "luck_quick_change", -1, false);
         }

         landed = Combat.strike(
            owner,
            best,
            new Strike(damage, CloverLuckKit.DATA.combat().stun(), (float)m.def.knockback(), Strike.Kind.MOVE, 0.0, owner.position()),
            "luck_melee",
            m.startTick
         );
         if (landed) {
            strikeGuarded = Combat.guardedBlows(best) != guardedBefore;
            double hpAfter = best.getHealth() + best.getAbsorptionAmount();
            dealtHp = Math.max(0.0, hpBefore - hpAfter);
         }
      }

      if (finisherObserver != null && m.form == 3 && m.def.finisher() && owner instanceof ServerPlayer playerx) {
         finisherObserver.resolved(
            playerx,
            new CloverLuckCombat.FinisherDecision(
               t, m.startTick, m.yaw, reach, m.targetId, m.aimedPropId, best, landed, propContact, s.staticStacks, overchargedFinisher, candidates
            )
         );
      }

      if (landed || propContact != null) {
         Vec3 hitPos = landed ? best.getBoundingBox().getCenter() : propContact;
         int hitTargetId = landed ? best.getId() : -1;
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            owner,
            new CloverLuckEventPayload(
               owner.getId(),
               "luck_melee",
               m.startTick,
               "hit",
               meleeCueStep(m.form, m.step),
               hitTargetId,
               owner.position(),
               hitPos,
               m.yaw,
               t,
               landed && overchargedFinisher ? 2 : 0
            ),
            new CustomPacketPayload[0]
         );
         if (landed) {
            if (overchargedFinisher) {
               s.staticStacks = 0;
               s.staticUntil = 0L;
               s.zeroUpkeepUntil = t + CloverLuckKit.DATA.equipment().synergy().finisherZeroUpkeepTicks();
               double arcRadius = CloverLuckKit.DATA.equipment().synergy().finisherArcRadius();
               float arcDamage = (float)(CloverLuckKit.DATA.equipment().synergy().finisherBonus() * CloverMagnaCombat.power(owner));
               LivingEntity target = best;
               practiceBurst(owner, hitPos, arcRadius, true);

               for (LivingEntity other : owner.level()
                  .getEntitiesOfClass(
                     LivingEntity.class,
                     new AABB(hitPos, hitPos).inflate(arcRadius + 0.5),
                     e -> e != target && enemy(owner, e) && e.position().distanceTo(target.position()) <= arcRadius + e.getBbWidth() * 0.5
                  )) {
                  if (visible(owner, hitPos, other.getBoundingBox().getCenter())) {
                     Combat.strike(
                        owner, other, new Strike(arcDamage, CloverLuckKit.DATA.combat().stun(), 0.25, Strike.Kind.MOVE, 0.0, hitPos), "luck_melee", m.startTick
                     );
                  }
               }
            } else if (s.fullCharge()) {
               addStatic(s, CloverLuckKit.DATA.staticRule().meleeGain(), t);
            }

            if (owner instanceof ServerPlayer sp && !m.build.isEmpty()) {
               double curMana = CloverMana.current(sp);
               double maxMana = CloverMana.max(sp);
               LuckSkillRules.MeleePostHit post = LuckSkillRules.onMeleePostHit(
                  s.skills,
                  skillPre,
                  s.hasBoots(),
                  s.hasGloves(),
                  m.form,
                  comboFinisher,
                  overchargedFinisher,
                  strikeGuarded,
                  dealtHp,
                  curMana,
                  maxMana,
                  t,
                  m.build
               );
               applyMeleePostHit(s, sp, m.build, m.form, best, primaryPrePos, post, t);
               if (post.trySkippingSpark()) {
                  tryLaunchSpark(s, sp, m, best, primaryPrePos, t);
               }

               commitCooldownsToDurable(sp, s.skills, t);
               syncStatusCues(s, CloverSkills.of(sp), t);
            }
         }
      }
   }

   @Nullable
   private static DrillProp requestedPracticeProp(ServerPlayer player, int requestedTargetId, double reach) {
      if (requestedTargetId >= 0 && player.level().dimension() == HageWorld.LEVEL) {
         if (player.level().getEntity(requestedTargetId) instanceof DrillProp prop) {
            if (prop.isAlive() && prop.kind() != DrillProp.Kind.LOG && prop.isPickable() && prop.broadcastToPlayer(player) && prop.visibleFrom(player)) {
               Vec3 eye = player.getEyePosition();
               AABB box = prop.getBoundingBox();
               Vec3 closest = new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.clamp(eye.y, box.minY, box.maxY), Mth.clamp(eye.z, box.minZ, box.maxZ));
               return eye.distanceToSqr(closest) <= reach * reach + 1.0E-6 ? prop : null;
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   @Nullable
   private static DrillProp aimedPracticeProp(ServerPlayer player, double reach) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return null;
      } else {
         Vec3[] shoulder = CloverAimServer.ray(player);
         Vec3 eye = player.getEyePosition();
         Vec3 from = shoulder == null ? eye : shoulder[0];
         Vec3 dir = shoulder == null ? player.getLookAngle() : shoulder[1].subtract(from);
         if (dir.lengthSqr() < 1.0E-8) {
            return null;
         } else {
            dir = dir.normalize();
            Vec3 far = from.add(dir.scale(reach + from.distanceTo(eye) + 0.5));
            Vec3 to = CloverAimMath.onCrosshair(from, far, eye, reach);
            BlockHitResult wall = SpellClip.clip(player.level(), from, to, player);
            if (wall.getType() == Type.BLOCK) {
               to = wall.getLocation();
            }

            if (eye.distanceToSqr(to) <= reach * reach + 1.0E-6) {
               DrillProp direct = QuestTargets.practiceTarget(player, to);
               if (direct != null) {
                  return direct;
               }
            }

            AABB corridor = new AABB(from, to).inflate(0.35);
            DrillProp best = null;
            double nearest = Double.POSITIVE_INFINITY;

            for (DrillProp prop : player.level()
               .getEntitiesOfClass(
                  DrillProp.class,
                  corridor,
                  p -> p.kind() != DrillProp.Kind.LOG && p.kind() != DrillProp.Kind.TARGET && p.isPickable() && p.broadcastToPlayer(player)
               )) {
               double pad = prop.kind() == DrillProp.Kind.SWING ? 0.18 : 0.25;
               AABB box = prop.getBoundingBox().inflate(pad);
               Vec3 hit = box.contains(from) ? from : (Vec3)box.clip(from, to).orElse(null);
               if (hit != null && !(eye.distanceToSqr(hit) > reach * reach + 1.0E-6) && prop.visibleFrom(player)) {
                  double d = eye.distanceToSqr(hit);
                  if (d < nearest) {
                     nearest = d;
                     best = prop;
                  }
               }
            }

            return best;
         }
      }
   }

   @Nullable
   private static Vec3 practiceMeleeContact(ServerPlayer player, CloverLuckCombat.Melee m) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return null;
      } else {
         double propReach = m.def.reach() + 0.85;
         DrillProp hit = null;
         if (m.aimedPropId >= 0
            && player.level().getEntity(m.aimedPropId) instanceof DrillProp prop
            && prop.isAlive()
            && prop.kind() != DrillProp.Kind.LOG
            && prop.isPickable()
            && prop.broadcastToPlayer(player)
            && prop.visibleFrom(player)) {
            Vec3 eye = player.getEyePosition();
            AABB box = prop.getBoundingBox();
            Vec3 closest = new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.clamp(eye.y, box.minY, box.maxY), Mth.clamp(eye.z, box.minZ, box.maxZ));
            if (eye.distanceToSqr(closest) <= propReach * propReach + 1.0E-6) {
               hit = prop;
            }
         }

         boolean triedFallback = hit == null && CloverAimServer.ray(player) != null;
         if (triedFallback) {
            hit = aimedPracticeProp(player, propReach);
         }

         Vec3 contact = null;
         if (hit != null) {
            Vec3 center = hit.getBoundingBox().getCenter();
            if ((hit.kind() != DrillProp.Kind.SWING || CombatRules.faces(m.yaw, center.x - player.getX(), center.z - player.getZ(), 75.0))
               && QuestTargets.onMagicMeleeContact(player, hit)) {
               contact = center;
            }
         }

         if (practiceSelectionObserver != null) {
            int resolved = hit == null ? -1 : hit.getId();
            practiceSelectionObserver.accept(
               player,
               new CloverLuckCombat.PracticeSelection(
                  "impact",
                  m.startTick,
                  m.form,
                  m.step,
                  m.yaw,
                  propReach,
                  m.targetId,
                  -1,
                  m.aimedPropId,
                  triedFallback,
                  triedFallback ? resolved : -1,
                  resolved,
                  contact != null
               )
            );
         }

         return contact;
      }
   }

   private static void addStatic(CloverLuckCombat.State s, int gain, long t) {
      if (s.fullCharge() && gain > 0) {
         s.staticStacks = Math.min(CloverLuckKit.DATA.staticRule().cap(), s.staticStacks + gain);
         s.staticUntil = t + CloverLuckKit.DATA.staticRule().durationTicks();
      }
   }

   static void applyShocked(LivingEntity victim, long t) {
      CloverLuckCombat.State vs = state(victim);
      vs.shockedUntil = Math.max(vs.shockedUntil, t + CloverLuckKit.DATA.shocked().durationTicks());
      if (victim instanceof ServerPlayer sp && !sp.isCreative()) {
         CloverMana.drain(sp, CloverLuckKit.DATA.shocked().manaSap());
      }

      sync(vs);
   }

   static boolean tryFlickerEvade(LivingEntity victim, LivingEntity attacker, DamageSource source) {
      ensureRegistered();
      if (!STATES.isEmpty() && !source.is(DamageTypes.THORNS) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
         CloverLuckCombat.State s = STATES.get(victim);
         if (s != null && s.flicker != null && !s.flicker.ended) {
            long t = now(victim);
            CloverLuckKit.Page page = CloverLuckKit.page("luck_mana_sense_flicker");
            if (t >= s.flicker.start + page.windowTicks()) {
               return false;
            } else if (!enemy(victim, attacker)) {
               return false;
            } else {
               CloverLuckCombat.Cast c = s.flicker;
               s.flicker = null;
               s.busy = Math.min(s.busy, t + 4L);
               boolean ranged = source.is(DamageTypeTags.IS_PROJECTILE)
                  || source.getDirectEntity() instanceof Projectile
                  || victim.position().distanceTo(attacker.position()) > page.meleeCounterRange();
               Vec3 from = victim.position();
               if (ranged) {
                  Vec3 away = from.subtract(attacker.position()).multiply(1.0, 0.0, 1.0);
                  if (away.lengthSqr() < 1.0E-6) {
                     away = victim.getLookAngle().multiply(1.0, 0.0, 1.0);
                  }

                  Vec3 lateral = new Vec3(-away.z, 0.0, away.x).normalize();
                  Vec3 dest = safeBlinkTarget(victim, from, lateral, page.rangedBlinkDist());
                  if (dest.distanceToSqr(from) < 0.25) {
                     dest = safeBlinkTarget(victim, from, lateral.scale(-1.0), page.rangedBlinkDist());
                  }

                  teleportEntity(victim, dest, victim.getYRot());
                  addStatic(s, CloverLuckKit.DATA.staticRule().flickerGain(), t);
                  halveBlitzCooldown(s, t);
                  c.origin = from;
                  c.emit("counter", 1, attacker, dest, 4);
               } else {
                  Vec3 atkForward = attacker.getLookAngle().multiply(1.0, 0.0, 1.0);
                  if (atkForward.lengthSqr() < 1.0E-6) {
                     atkForward = from.subtract(attacker.position()).multiply(1.0, 0.0, 1.0);
                  }

                  atkForward = atkForward.normalize();
                  Vec3 behindDir = atkForward.scale(-1.0);
                  Vec3 dest = safeBlinkTarget(victim, attacker.position(), behindDir, page.meleeBlinkBehind());
                  float faceYaw = (float)Math.toDegrees(Math.atan2(-(attacker.getX() - dest.x), attacker.getZ() - dest.z));
                  teleportEntity(victim, dest, faceYaw);
                  double raw = flickerCounterDamage(s.hasBoots(), s.hasGloves());
                  float damage = (float)(raw * CloverMagnaCombat.power(victim));
                  int stun = !CloverNoelleCombat.boss(attacker) && !HitStun.armoured(attacker) ? page.staggerTicks() : -1;
                  Combat.strike(victim, attacker, new Strike(damage, stun, 0.2F, Strike.Kind.MOVE, 0.0, dest), "luck_mana_sense_flicker", c.start);
                  addStatic(s, CloverLuckKit.DATA.staticRule().flickerGain(), t);
                  c.origin = from;
                  c.yaw = faceYaw;
                  c.emit("counter", 0, attacker, attacker.getBoundingBox().getCenter());
               }

               c.off = t;
               sync(s);
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static Vec3 safeBlinkTarget(LivingEntity entity, Vec3 anchor, Vec3 dir, double dist) {
      Vec3 target = anchor.add(dir.scale(dist));
      Vec3 eyeFrom = anchor.add(0.0, 0.9, 0.0);
      Vec3 eyeTo = target.add(0.0, 0.9, 0.0);
      BlockHitResult wall = SpellClip.clip(entity.level(), eyeFrom, eyeTo, entity);
      if (wall.getType() != Type.MISS) {
         Vec3 hit = wall.getLocation();
         double safeDist = Math.max(0.4, Math.hypot(hit.x - anchor.x, hit.z - anchor.z) - 0.65);
         target = anchor.add(dir.scale(safeDist));
      }

      double ground = CloverCastService.ground(entity.level(), target.add(0.0, 0.6, 0.0));
      if (Math.abs(ground - anchor.y) <= 2.5) {
         target = new Vec3(target.x, ground, target.z);
      } else {
         target = new Vec3(target.x, anchor.y, target.z);
      }

      return entity instanceof ServerPlayer player ? SoftWalls.clipDestination(player, target) : target;
   }

   private static void teleportEntity(LivingEntity entity, Vec3 dest, float yaw) {
      if (entity instanceof ServerPlayer sp) {
         sp.connection.teleport(new PositionMoveRotation(dest, Vec3.ZERO, yaw, sp.getXRot()), Set.of(Relative.X_ROT));
      } else {
         entity.setPos(dest.x, dest.y, dest.z);
         entity.setYRot(yaw);
         entity.setYHeadRot(yaw);
      }
   }

   private static void halveBlitzCooldown(CloverLuckCombat.State s, long t) {
      long until = s.cooldowns.getOrDefault("luck_lightning_blitz", 0L);
      if (until > t) {
         long left = until - t;
         int reduced = Math.max(1, (int)Math.round(left * CloverLuckKit.page("luck_mana_sense_flicker").rangedBlitzRefund()));
         applyCooldown(s, "luck_lightning_blitz", reduced, t);
      }
   }

   static void tick() {
      ensureRegistered();
      tickVictimSlows();

      for (CloverLuckCombat.State s : List.copyOf(STATES.values())) {
         LivingEntity owner = s.owner;
         if (owner.isAlive() && !owner.isRemoved() && (!(owner instanceof ServerPlayer p) || !p.isSpectator())) {
            if (owner instanceof ServerPlayer && !holds(owner)) {
               stow(s);
            }

            long t = now(owner);
            SkillBuild liveBuild = CloverSkills.of(owner);
            if (s.guarding) {
               HitStun.guard(owner, t + 2L);
            }

            if (owner.isSprinting()) {
               LuckSkillRules.onSprintStart(s.skills);
            }

            dodge(s, t);
            tickDodgeEvade(s, liveBuild, t);
            tickRiposte(s, liveBuild, t);
            tickMelee(s, t);
            tickSparks(s, t);
            if (s.staticStacks > 0 && (t >= s.staticUntil || !s.fullCharge())) {
               s.staticStacks = 0;
               s.staticUntil = 0L;
            }

            if (s.shockedUntil > 0L && t >= s.shockedUntil) {
               s.shockedUntil = 0L;
            }

            boolean upkeepPaused = LuckSkillRules.isUpkeepPausedAt(s.skills, s.hasBoots(), s.hasGloves(), s.zeroUpkeepUntil, t);
            if ((s.hasBoots() || s.hasGloves()) && !upkeepPaused && owner instanceof ServerPlayer sp && !sp.isCreative()) {
               double upkeepMult = LuckSkillRules.upkeepMultiplier(CloverMana.current(sp), CloverMana.max(sp), liveBuild);
               double perTick = upkeepPerSecond(s.hasBoots(), s.hasGloves()) * upkeepMult / 20.0;
               if (perTick > 0.0) {
                  if (!CloverMana.upkeep(sp, perTick)) {
                     LuckSkillRules.onEquipmentShatter(s.skills);
                     endEquipment(s, s.boots, -2, true);
                     endEquipment(s, s.gloves, -2, true);
                  } else {
                     LuckSkillRules.recordUpkeepPaid(s.skills, s.hasBoots(), s.hasGloves(), perTick);
                  }
               }
            }

            for (CloverLuckCombat.Cast c : List.copyOf(s.casts)) {
               if (!c.ended) {
                  CloverStats.recordSpell(owner);
                  int age = (int)(t - c.start);
                  if (c.off >= 0L) {
                     String var11 = c.id;

                     int tail = switch (var11) {
                        case "luck_thunder_god_boots" -> 18;
                        case "luck_thunder_god_gloves" -> 24;
                        case "luck_mana_sense_flicker" -> 26;
                        default -> 16;
                     };
                     if (t - c.off >= tail) {
                        c.ended = true;
                     }
                  } else {
                     String var21 = c.id;
                     switch (var21) {
                        case "luck_thunder_god_boots":
                        case "luck_thunder_god_gloves":
                           break;
                        case "luck_lightning_blitz":
                           tickBlitz(s, c, age, t);
                           break;
                        case "luck_mana_sense_flicker":
                           tickFlicker(s, c, age, t);
                           break;
                        case "luck_thunderclap_crumbling_orb":
                           tickOrb(s, c, age, t);
                           break;
                        default:
                           c.ended = true;
                     }
                  }
               }
            }

            for (CloverLuckCombat.Cast cx : s.casts) {
               if (cx.ended && owner instanceof ServerPlayer spx) {
                  CloverSkills.endCast(spx, cx.castId);
               }
            }

            s.casts.removeIf(cxx -> cxx.ended);
            s.cooldowns.values().removeIf(end -> end <= t);
            if (owner instanceof ServerPlayer spx
               && !s.hasBoots()
               && !s.hasGloves()
               && s.melee == null
               && s.sparks.isEmpty()
               && t >= s.dodgeEnd
               && !CloverSkills.inCombat(spx)
               && (s.skills.singleUpkeepPaid > 0.0 || s.skills.bootsUpkeepPaid > 0.0)) {
               s.skills.singleUpkeepPaid = 0.0;
               s.skills.singleUpkeepReclaimed = 0.0;
               s.skills.bootsUpkeepPaid = 0.0;
               s.skills.bootsUpkeepReclaimed = 0.0;
            }

            syncStatusCues(s, liveBuild, t);
            sync(s);
            if (!s.guarding
               && t >= s.dodgeReady
               && s.staticStacks == 0
               && s.shockedUntil == 0L
               && s.casts.isEmpty()
               && s.cooldowns.isEmpty()
               && s.melee == null
               && s.sparks.isEmpty()
               && !hasActiveSkillWindow(s, t)
               && s.busy <= t
               && s.whiffUntil <= t) {
               STATES.remove(owner);
            }
         } else {
            forget(owner);
         }
      }
   }

   private static void tickBlitz(CloverLuckCombat.State s, CloverLuckCombat.Cast c, int age, long t) {
      LivingEntity owner = s.owner;
      CloverLuckKit.Page p = c.page;
      if (!c.committed) {
         refreshAim(c);
         if (age < p.tellTicks()) {
            return;
         }

         c.committed = true;
         c.dashRange = blitzRange(s.hasBoots(), c.overcharged);
         c.dashDamage = blitzDamage(s.hasGloves(), c.overcharged);
         Vec3 dir = CloverMarsGeometry.world(Vec3.ZERO, c.yaw, new Vec3(0.0, 0.0, -1.0));
         c.dashStep = dir.scale(c.dashRange / Math.max(1, p.dashTicks()));
         c.origin = owner.position();
         c.emit("dash", -1, null, c.origin.add(dir.scale(c.dashRange)));
      }

      if (!c.blitzHit && c.dashTicksDone < p.dashTicks()) {
         Vec3 from = owner.position();
         Vec3 intended = from.add(c.dashStep);
         Vec3 eyeFrom = from.add(0.0, 0.9, 0.0);
         Vec3 eyeTo = intended.add(0.0, 0.9, 0.0);
         BlockHitResult wall = SpellClip.clip(owner.level(), eyeFrom, eyeTo, owner);
         boolean wallHit = wall.getType() != Type.MISS;
         Vec3 stop = wallHit ? new Vec3(wall.getLocation().x, from.y, wall.getLocation().z) : intended;
         LivingEntity hitEnemy = null;
         double bestDist = Double.POSITIVE_INFINITY;

         for (LivingEntity cand : owner.level()
            .getEntitiesOfClass(LivingEntity.class, new AABB(from, stop).inflate(p.laneRadius() + 0.5, 1.2, p.laneRadius() + 0.5), e -> enemy(owner, e))) {
            double d = segmentDistanceXZ(from, stop, cand.position());
            if (!(d > p.laneRadius() + cand.getBbWidth() * 0.5) && !(Math.abs(cand.getY() - from.y) > 2.2)) {
               double along = from.distanceToSqr(cand.position());
               if (along < bestDist) {
                  bestDist = along;
                  hitEnemy = cand;
               }
            }
         }

         if (owner instanceof ServerPlayer player) {
            Vec3 end = stop;
            if (hitEnemy != null) {
               Vec3 lane = stop.subtract(from);
               double tHit = hitEnemy.position().subtract(from).dot(lane) / Math.max(1.0E-8, lane.lengthSqr());
               end = from.lerp(stop, Math.clamp(tHit, 0.0, 1.0));
            }

            QuestTargets.PathContact contact = QuestTargets.firstPathContact(player, from.add(0.0, 1.1, 0.0), end.add(0.0, 1.1, 0.0), p.laneRadius());
            if (contact != null) {
               Vec3 step = contact.point().subtract(from.add(0.0, 1.1, 0.0));
               moveSafely(player, step);
               QuestTargets.onSpellContact(player, contact.prop());
               c.emit("hit", -1, null, contact.point());
               c.blitzHit = true;
               if (s.blitz == c) {
                  s.blitz = null;
               }

               s.comboBridgeUntil = t + p.comboBridgeTicks();
               return;
            }
         }

         if (hitEnemy != null) {
            Vec3 toEnemy = hitEnemy.position().subtract(from).multiply(1.0, 0.0, 1.0);
            double dist = toEnemy.length();
            if (dist > 1.05) {
               Vec3 step = toEnemy.normalize().scale(dist - 1.05);
               if (owner instanceof ServerPlayer sp) {
                  moveSafely(sp, step);
               } else {
                  owner.move(MoverType.SELF, step);
               }
            }

            float dmg = (float)(c.dashDamage * CloverMagnaCombat.power(owner));
            boolean landed = Combat.strike(
               owner, hitEnemy, new Strike(dmg, CloverLuckKit.DATA.combat().stun(), 0.25, Strike.Kind.MOVE, 0.0, c.origin), "luck_lightning_blitz", c.start
            );
            c.blitzHit = true;
            if (s.blitz == c) {
               s.blitz = null;
            }

            s.comboBridgeUntil = t + p.comboBridgeTicks();
            if (landed) {
               if (c.overcharged) {
                  applyShocked(hitEnemy, t);
               } else if (s.fullCharge()) {
                  addStatic(s, CloverLuckKit.DATA.staticRule().blitzGain(), t);
               }
            }

            c.emit("hit", -1, hitEnemy, hitEnemy.getBoundingBox().getCenter());
         } else {
            Vec3 step = stop.subtract(from);
            if (owner instanceof ServerPlayer sp) {
               moveSafely(sp, step);
            } else {
               owner.move(MoverType.SELF, step);
            }

            c.dashTicksDone++;
            if (wallHit || c.dashTicksDone >= p.dashTicks()) {
               if (s.blitz == c) {
                  s.blitz = null;
               }

               c.emit("miss", -1, null, owner.position());
            }
         }
      } else {
         if (age >= p.beat("end")) {
            if (s.blitz == c) {
               s.blitz = null;
            }

            c.ended = true;
         }
      }
   }

   private static void tickFlicker(CloverLuckCombat.State s, CloverLuckCombat.Cast c, int age, long t) {
      if (s.flicker != c) {
         if (age >= c.page.beat("end")) {
            c.ended = true;
         }
      } else {
         if (age >= c.page.windowTicks()) {
            s.flicker = null;
            s.whiffUntil = t + c.page.whiffTicks();
            s.busy = Math.max(s.busy, s.whiffUntil);
            c.off = t;
            c.emit("whiff", -1, null, s.owner.position());
         }
      }
   }

   private static void tickOrb(CloverLuckCombat.State s, final CloverLuckCombat.Cast c, int age, long t) {
      LivingEntity owner = s.owner;
      final CloverLuckKit.Page p = c.page;
      int[] shots = orbShotTicks(c.gloved);

      for (int i = 0; i < shots.length; i++) {
         if (!c.orbFired[i] && age >= shots[i]) {
            c.orbFired[i] = true;
            c.committed = true;
            refreshAim(c);
            Vec3 eye = owner.getEyePosition();
            Vec3 dir = c.aim.subtract(eye);
            if (dir.lengthSqr() < 1.0E-6) {
               dir = owner.getLookAngle();
            }

            dir = dir.normalize();
            Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
            if (right.lengthSqr() > 1.0E-6) {
               right = right.normalize();
            }

            double side = i == 1 ? -0.35 : 0.35;
            Vec3 launchPos = eye.add(dir.scale(0.55)).add(right.scale(side)).add(0.0, -0.18, 0.0);
            final CloverLuckCombat.OrbBolt bolt = new CloverLuckCombat.OrbBolt(i, launchPos, dir.scale(p.projectileSpeed()));
            bolt.piece = new ClashIndex.Piece(owner, "luck_thunderclap_crumbling_orb", c.start, i, CloverMagnaCombat.power(owner)) {
               @Override
               protected Vec3[] segment(long tick) {
                  if (!bolt.done && !c.ended) {
                     double len = bolt.vel.length();
                     double left = p.range() - bolt.travelled;
                     return new Vec3[]{bolt.pos, bolt.pos.add(len > left && len > 1.0E-6 ? bolt.vel.scale(left / len) : bolt.vel)};
                  } else {
                     return null;
                  }
               }

               @Override
               protected boolean gone(long tick) {
                  return bolt.done || c.ended;
               }

               @Override
               protected void stop(Vec3 at) {
                  bolt.done = true;
                  c.emit("miss", bolt.step, null, at);
               }
            };
            ClashIndex.add(bolt.piece);
            c.bolts.add(bolt);
            c.emit("fire", i, null, launchPos);
         }
      }

      for (CloverLuckCombat.OrbBolt b : c.bolts) {
         if (!b.done) {
            Vec3 from = b.pos;
            Vec3 next = from.add(b.vel);
            double stepLen = b.vel.length();
            boolean maxRange = b.travelled + stepLen >= p.range();
            if (maxRange && stepLen > 1.0E-6) {
               next = from.add(b.vel.scale((p.range() - b.travelled) / stepLen));
            }

            BlockHitResult wall = SpellClip.clip(owner.level(), from, next, owner);
            boolean blocked = wall.getType() != Type.MISS;
            Vec3 stop = blocked ? wall.getLocation() : next;
            Vec3 shield = CloverNoelleCombat.intercept(owner, from, stop, "light", b.piece == null ? null : b.piece.key);
            if (shield != null) {
               stop = shield;
               blocked = true;
            }

            double nearest = blocked ? from.distanceToSqr(stop) : Double.POSITIVE_INFINITY;
            LivingEntity contact = null;
            Vec3 contactPos = null;

            for (LivingEntity v : owner.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, stop).inflate(0.55), e -> enemy(owner, e))) {
               AABB box = v.getBoundingBox().inflate(0.28);
               Vec3 hit = box.contains(from) ? from : (Vec3)box.clip(from, stop).orElse(null);
               if (hit != null && from.distanceToSqr(hit) < nearest) {
                  nearest = from.distanceToSqr(hit);
                  contact = v;
                  contactPos = hit;
               }
            }

            DrillProp propHit = null;
            Vec3 propHitPos = null;
            if (owner instanceof ServerPlayer player && player.level().dimension() == HageWorld.LEVEL) {
               for (DrillProp prop : player.level()
                  .getEntitiesOfClass(
                     DrillProp.class,
                     new AABB(from, stop).inflate(0.55),
                     pr -> pr.kind() != DrillProp.Kind.LOG && pr.isPickable() && pr.broadcastToPlayer(player)
                  )) {
                  double pad = prop.kind() == DrillProp.Kind.TARGET ? 0.12 : (prop.kind() == DrillProp.Kind.SWING ? 0.25 : 0.35);
                  AABB box = prop.getBoundingBox().inflate(pad);
                  Vec3 hit = box.contains(from) ? from : (Vec3)box.clip(from, stop).orElse(null);
                  if (hit != null && from.distanceToSqr(hit) <= nearest && prop.visibleFrom(player)) {
                     nearest = from.distanceToSqr(hit);
                     contact = null;
                     contactPos = null;
                     propHit = prop;
                     propHitPos = hit;
                  }
               }
            }

            if (SpellCancel.missilesInPlay(owner)
               && interceptedOrb(owner, c, b.step, from, contactPos != null ? contactPos : (propHitPos != null ? propHitPos : stop), stepLen)) {
               b.done = true;
            } else {
               b.pos = propHitPos != null ? propHitPos : stop;
               b.travelled = b.travelled + from.distanceTo(b.pos);
               if (contact != null) {
                  b.done = true;
                  double raw = orbDamagePerHit(c.gloved, c.overcharged);
                  float dmg = (float)(raw * CloverMagnaCombat.power(owner));
                  boolean landed = Combat.strike(
                     owner,
                     contact,
                     new Strike(dmg, CloverLuckKit.DATA.combat().stun(), 0.15F, Strike.Kind.MOVE, 0.0, from),
                     "luck_thunderclap_crumbling_orb",
                     c.start
                  );
                  c.emit("hit", b.step, contact, contactPos);
                  if (landed && c.overcharged) {
                     applyShocked(contact, t);
                     double splashR = p.overchargeSplashRadius();
                     practiceBurst(owner, contactPos, splashR, false);
                     float splashDmg = (float)(p.overchargeSplashDamage() * CloverMagnaCombat.power(owner));
                     LivingEntity hit = contact;

                     for (LivingEntity other : owner.level()
                        .getEntitiesOfClass(
                           LivingEntity.class,
                           new AABB(contactPos, contactPos).inflate(splashR + 0.5),
                           e -> e != hit && enemy(owner, e) && e.position().distanceTo(hit.position()) <= splashR + e.getBbWidth() * 0.5
                        )) {
                        if (visible(owner, contactPos, other.getBoundingBox().getCenter())
                           && Combat.strike(
                              owner,
                              other,
                              new Strike(splashDmg, CloverLuckKit.DATA.combat().stun(), 0.12F, Strike.Kind.MOVE, 0.0, contactPos),
                              "luck_thunderclap_crumbling_orb",
                              c.start
                           )) {
                           applyShocked(other, t);
                        }
                     }
                  }
               } else if (propHit != null && owner instanceof ServerPlayer player) {
                  b.done = true;
                  QuestTargets.onSpellContact(player, propHit);
                  if (c.overcharged) {
                     practiceBurst(owner, propHitPos, p.overchargeSplashRadius(), false);
                  }

                  c.emit("hit", b.step, null, propHitPos);
               } else if (blocked || maxRange) {
                  b.done = true;
                  c.emit("miss", b.step, null, stop);
               }
            }
         }
      }

      boolean allFired = c.orbFired[0] && c.orbFired[1] && c.orbFired[2];
      boolean allDone = allFired && c.bolts.stream().allMatch(bx -> bx.done);
      if (allDone && age >= p.beat("end")) {
         c.ended = true;
      }
   }

   public static void observeFinisher(@Nullable CloverLuckCombat.FinisherObserver observer) {
      finisherObserver = observer;
   }

   public static void observePracticeBurst(@Nullable CloverLuckCombat.PracticeBurstObserver observer) {
      practiceBurstObserver = observer;
   }

   private static void practiceBurst(LivingEntity owner, Vec3 center, double radius, boolean melee) {
      if (owner instanceof ServerPlayer player) {
         for (DrillProp prop : QuestTargets.candidates(player, new AABB(center, center).inflate(radius))) {
            if (HitShapes.sphere(center, radius, prop.getBoundingBox()) && prop.visibleFrom(player, center)) {
               boolean accepted = melee ? QuestTargets.onMagicMeleeContact(player, prop) : QuestTargets.onSpellContact(player, prop);
               if (accepted && practiceBurstObserver != null) {
                  practiceBurstObserver.hit(player, prop, melee);
               }
            }
         }
      }
   }

   private static boolean interceptedOrb(LivingEntity owner, CloverLuckCombat.Cast c, int step, Vec3 from, Vec3 to, double speed) {
      ClashContacts.Key key = new ClashContacts.Key(owner.getId(), c.id, c.start, step);
      SpellCancel.Contact contact = SpellCancel.missile(
         owner, key, from, to, 0.25, orbDamagePerHit(c.gloved, c.overcharged) * CloverMagnaCombat.power(owner), speed, true
      );
      if (contact == null) {
         return false;
      } else {
         c.emit("miss", step, contact.holder(), contact.at());
         return true;
      }
   }

   private static double segmentDistanceXZ(Vec3 a, Vec3 b, Vec3 p) {
      double abx = b.x - a.x;
      double abz = b.z - a.z;
      double len2 = abx * abx + abz * abz;
      if (len2 < 1.0E-8) {
         return Math.hypot(p.x - a.x, p.z - a.z);
      } else {
         double u = Math.clamp(((p.x - a.x) * abx + (p.z - a.z) * abz) / len2, 0.0, 1.0);
         return Math.hypot(p.x - (a.x + abx * u), p.z - (a.z + abz * u));
      }
   }

   private static void sync(CloverLuckCombat.State s) {
      LivingEntity f = s.owner;
      long t = now(f);
      double castFactor = 1.0;
      if (t < s.whiffUntil) {
         castFactor = Math.min(castFactor, 0.4);
      }

      for (CloverLuckCombat.Cast c : s.casts) {
         if (!c.ended && c.off < 0L) {
            if (c == s.blitz && !c.committed) {
               castFactor = Math.min(castFactor, 0.5);
            } else if (c == s.flicker) {
               castFactor = Math.min(castFactor, 0.4);
            } else if ("luck_thunderclap_crumbling_orb".equals(c.id) && !c.gloved && t < c.start + 20L) {
               castFactor = Math.min(castFactor, 0.75);
            }
         }
      }

      boolean boots = s.hasBoots();
      boolean gloves = s.hasGloves();
      double move = speedMultiplier(boots, gloves, castFactor);
      CloverLuckStatus old = CloverLuckStatus.of(f);
      CloverLuckCombat.Melee m = s.melee;
      boolean luckHeld = !(f instanceof ServerPlayer) || holds(f);
      long effectiveZeroUpkeep = luckHeld ? LuckSkillRules.upkeepFreeUntilAt(s.skills, boots, gloves, s.zeroUpkeepUntil, t) : 0L;
      float skillStrafePct = luckHeld ? (float)LuckSkillRules.activeStrafePct(s.skills, t) : 0.0F;
      float skillRetreatPct = luckHeld ? (float)LuckSkillRules.activeRetreatPct(s.skills, t) : 0.0F;
      CloverLuckStatus next = new CloverLuckStatus(
         boots,
         gloves,
         s.staticStacks,
         s.staticStacks > 0 ? s.staticUntil : 0L,
         s.shockedUntil > t ? s.shockedUntil : 0L,
         s.flicker != null ? s.flicker.start + CloverLuckKit.page("luck_mana_sense_flicker").windowTicks() : 0L,
         s.whiffUntil > t ? s.whiffUntil : 0L,
         effectiveZeroUpkeep > t ? effectiveZeroUpkeep : 0L,
         s.comboBridgeUntil > t ? s.comboBridgeUntil : 0L,
         (float)move,
         s.guarding,
         m == null ? 0 : m.form,
         m == null ? -1 : m.step,
         m == null ? 0L : m.startTick,
         m == null ? 0.0F : m.yaw,
         m == null ? -1 : m.targetId,
         m == null ? 0.0 : m.originX,
         m == null ? 0.0 : m.originZ,
         skillStrafePct,
         skillRetreatPct
      );
      if (!old.equals(next)) {
         f.setData(CloverAttachments.LUCK_STATUS, next);
         if (move != old.speed()) {
            applySpeed(f, move);
         }

         if (boots != old.boots()) {
            applyJump(f, boots);
         }
      }

      if (castFactor < 1.0) {
         f.setSprinting(false);
      }
   }

   private static void applySpeed(LivingEntity f, double factor) {
      AttributeInstance attr = f.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         if (Math.abs(factor - 1.0) < 1.0E-6) {
            attr.removeModifier(SPEED_MOD);
         } else {
            attr.addOrUpdateTransientModifier(new AttributeModifier(SPEED_MOD, factor - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
         }
      }
   }

   private static void applyJump(LivingEntity f, boolean boots) {
      AttributeInstance attr = f.getAttribute(Attributes.JUMP_STRENGTH);
      if (attr != null) {
         if (!boots) {
            attr.removeModifier(JUMP_MOD);
         } else {
            attr.addOrUpdateTransientModifier(
               new AttributeModifier(JUMP_MOD, CloverLuckKit.DATA.equipment().boots().jumpBonus(), Operation.ADD_MULTIPLIED_TOTAL)
            );
         }
      }
   }

   private static void stow(CloverLuckCombat.State s) {
      endGuard(s);
      s.dodgeEnd = 0L;
      s.dodgeHitBy.clear();
      s.zeroUpkeepUntil = 0L;
      s.comboBridgeUntil = 0L;
      stopMelee(s);

      for (CloverLuckCombat.Cast c : List.copyOf(s.casts)) {
         if (!c.ended && c.off < 0L) {
            if (c == s.boots || c == s.gloves) {
               endEquipment(s, c, -1, false);
            } else if (!c.committed) {
               cancel(c);
            }
         }
      }

      LuckSkillRules.clearActiveWindowsOnStow(s.skills);
      s.sparks.clear();
      if (s.owner instanceof ServerPlayer sp) {
         for (LuckSkillRules.ActiveStatusCue active : s.emittedStatusCues.values()) {
            CloverSkills.endCue(sp, active.kind(), sp);
         }

         s.emittedStatusCues.clear();
      }
   }

   static void tracking(StartTracking e) {
      ensureRegistered();
      if (e.getEntity() instanceof ServerPlayer p) {
         CloverLuckCombat.State s = STATES.get(e.getTarget());
         if (s != null) {
            for (CloverLuckCombat.Cast c : s.casts) {
               if (CloverModeSyncRules.shouldReplayToTracker(c.ended, c.off)) {
                  for (CloverLuckEventPayload packet : c.history) {
                     PacketDistributor.sendToPlayer(p, packet, new CustomPacketPayload[0]);
                  }
               }
            }
         }
      }
   }

   public static void clearCooldowns(ServerPlayer player) {
      CloverLuckCombat.State s = STATES.get(player);
      if (s != null) {
         s.cooldowns.clear();
         s.dodgeReady = 0L;
      }

      for (String page : List.of(
         "luck_thunder_god_boots", "luck_thunder_god_gloves", "luck_lightning_blitz", "luck_mana_sense_flicker", "luck_thunderclap_crumbling_orb"
      )) {
         player.getCooldowns().removeCooldown(BlockClover.id(page));
      }
   }

   public static void resetForQa(ServerPlayer player, LivingEntity... targets) {
      ensureRegistered();
      CloverLuckCombat.State existing = STATES.get(player);
      if (existing != null) {
         for (CloverLuckCombat.Cast c : List.copyOf(existing.casts)) {
            c.emit("cancel", -1, null, player.position());
            c.ended = true;
         }
      }

      forget(player);

      for (String kind : ALL_SKILL_CUES) {
         CloverSkills.endCue(player, kind, player);

         for (LivingEntity target : targets) {
            if (target != null) {
               CloverSkills.endCue(player, kind, target);
            }
         }
      }

      CombatState.forget(player);
      PacketDistributor.sendToPlayer(player, new ControlLockPayload(0, 0), new CustomPacketPayload[0]);
      PacketDistributor.sendToPlayer(player, new ControlLockPayload(1, 0), new CustomPacketPayload[0]);

      for (String page : List.of(
         "luck_thunder_god_boots", "luck_thunder_god_gloves", "luck_lightning_blitz", "luck_mana_sense_flicker", "luck_thunderclap_crumbling_orb"
      )) {
         player.getCooldowns().removeCooldown(BlockClover.id(page));
      }

      for (String fam : List.of(
         "luck_copper_toe",
         "luck_copper_knuckles",
         "luck_quick_change",
         "luck_skipping_spark",
         "luck_rain_runner",
         "luck_too_slow",
         "luck_counterbeat",
         "luck_lightning_riposte",
         "luck_dry_ground",
         "luck_live_ground",
         "luck_blue_afterglow",
         "luck_laughing_retreat"
      )) {
         CloverSkills.reduceCooldown(player, fam, 100000);
      }

      for (LivingEntity targetx : targets) {
         if (targetx != null) {
            clearVictimSlow(targetx);
            CombatState.forget(targetx);
         }
      }
   }

   public static void qaPreEquip(ServerPlayer player, String moveId) {
      ensureRegistered();
      if (cast(player, moveId)) {
         CloverLuckCombat.State s = STATES.get(player);
         if (s != null) {
            long t = now(player);
            CloverLuckCombat.Cast c = "luck_thunder_god_boots".equals(moveId) ? s.boots : ("luck_thunder_god_gloves".equals(moveId) ? s.gloves : null);
            if (c != null) {
               c.emit("cancel", -1, null, player.position());
               c.start = t - ("luck_thunder_god_boots".equals(moveId) ? 34L : 32L);
               c.history.clear();
               c.emit("cast", -1, null, c.origin);
               c.emit("release", -1, null, c.origin);
            }

            s.busy = 0L;
         }
      }
   }

   public static void qaClearBusy(ServerPlayer player) {
      CloverLuckCombat.State s = STATES.get(player);
      if (s != null) {
         s.busy = 0L;
      }
   }

   public static void qaAccrueUpkeep(ServerPlayer player, double manaAmount) {
      CloverLuckCombat.State s = STATES.get(player);
      if (s != null && s.hasBoots() && !s.hasGloves() && manaAmount > 0.0) {
         double cur = CloverMana.current(player);
         double spent = Math.min(cur, manaAmount);
         if (!(spent <= 1.0E-6)) {
            CloverMana.set(player, cur - spent);
            s.skills.singleUpkeepPaid += spent;
            s.skills.bootsUpkeepPaid += spent;
         }
      }
   }

   public static CloverLuckCombat.QaSnapshot qaSnapshot(ServerPlayer player) {
      CloverLuckCombat.State s = STATES.get(player);
      if (s == null) {
         return new CloverLuckCombat.QaSnapshot(false, false, 0.0, 0.0, false, 0L, 0.0, 0.0, 0.0, 0.0, false, 0.0, false, 0.0, 0L, false, 0, 0, 0);
      } else {
         long t = now(player);
         LuckSkillRules.FighterSkills sk = s.skills;
         double strafe = 0.0;
         if (t < sk.brightSoleUntil) {
            strafe = Math.max(strafe, sk.brightSolePct);
         }

         if (t < sk.clearAirUntil) {
            strafe = Math.max(strafe, sk.clearAirPct);
         }

         double retreat = 0.0;
         if (t < sk.dancingHeelUntil) {
            retreat = Math.max(retreat, sk.dancingHeelPct);
         }

         if (t < sk.laughingRetreatUntil) {
            retreat = Math.max(retreat, sk.laughingRetreatPct);
         }

         boolean paused = LuckSkillRules.isUpkeepPausedAt(sk, s.hasBoots(), s.hasGloves(), s.zeroUpkeepUntil, t);
         long freeUntil = LuckSkillRules.upkeepFreeUntilAt(sk, s.hasBoots(), s.hasGloves(), s.zeroUpkeepUntil, t);
         long freeTicks = paused ? Math.max(0L, freeUntil - t) : 0L;
         return new CloverLuckCombat.QaSnapshot(
            s.hasBoots(),
            s.hasGloves(),
            strafe,
            retreat,
            paused,
            freeTicks,
            sk.singleUpkeepPaid,
            sk.singleUpkeepReclaimed,
            sk.bootsUpkeepPaid,
            sk.bootsUpkeepReclaimed,
            t < sk.liveGroundUntil && sk.liveGroundAbsorb > 1.0E-6,
            sk.liveGroundAbsorb,
            t < sk.quickChangeUntil,
            sk.quickChangeBonus,
            s.dodgeReady,
            sk.riposteTargetEntityId >= 0,
            sk.bootsDodgeSuccessSeq,
            sk.dryBootsDodgeSuccessSeq,
            s.sparks.size()
         );
      }
   }

   public static double qaTargetSlowAmount(LivingEntity target) {
      CloverLuckCombat.VictimSlow vs = VICTIM_SLOWS.get(target);
      if (vs == null) {
         return 0.0;
      } else {
         return target.level().getGameTime() < vs.state.until && vs.state.amount > 1.0E-6 ? vs.state.amount : 0.0;
      }
   }

   public static long qaTargetSlowTicks(LivingEntity target) {
      CloverLuckCombat.VictimSlow vs = VICTIM_SLOWS.get(target);
      if (vs == null) {
         return 0L;
      } else {
         long rem = vs.state.until - target.level().getGameTime();
         return rem > 0L && vs.state.amount > 1.0E-6 ? rem : 0L;
      }
   }

   public static void clearEquipment(LivingEntity e) {
      CloverLuckCombat.State s = STATES.get(e);
      if (s == null) {
         if (e.hasData(CloverAttachments.LUCK_STATUS)) {
            CloverLuckStatus st = CloverLuckStatus.of(e);
            if (st.boots() || st.gloves()) {
               applySpeed(e, 1.0);
               applyJump(e, false);
               e.setData(CloverAttachments.LUCK_STATUS, CloverLuckStatus.NONE);
            }
         }
      } else {
         boolean changed = false;

         for (CloverLuckCombat.Cast c : List.copyOf(s.casts)) {
            if (("luck_thunder_god_boots".equals(c.id) || "luck_thunder_god_gloves".equals(c.id)) && !c.ended) {
               c.emit("cancel", -1, null, e.position());
               c.ended = true;
               if (e instanceof ServerPlayer sp) {
                  CloverSkills.endCast(sp, c.castId);
               }

               changed = true;
            }
         }

         if (s.boots != null || s.gloves != null) {
            s.boots = null;
            s.gloves = null;
            changed = true;
         }

         s.staticStacks = 0;
         s.staticUntil = 0L;
         s.zeroUpkeepUntil = 0L;
         s.comboBridgeUntil = 0L;
         s.casts.removeIf(cx -> cx.ended);
         if (changed) {
            LuckSkillRules.clearActiveWindowsOnStow(s.skills);
            if (e instanceof ServerPlayer sp) {
               for (LuckSkillRules.ActiveStatusCue active : s.emittedStatusCues.values()) {
                  CloverSkills.endCue(sp, active.kind(), sp);
               }

               s.emittedStatusCues.clear();
            }

            sync(s);
         }
      }
   }

   public static void forget(LivingEntity e) {
      clearVictimSlow(e);
      CloverLuckCombat.State s = STATES.remove(e);
      if (s != null) {
         endGuard(s);

         for (CloverLuckCombat.Cast c : s.casts) {
            if (!c.ended) {
               c.emit("cancel", -1, null, e.position());
               c.ended = true;
            }

            if (e instanceof ServerPlayer sp) {
               CloverSkills.endCast(sp, c.castId);
            }
         }

         if (e instanceof ServerPlayer sp) {
            for (LuckSkillRules.ActiveStatusCue active : s.emittedStatusCues.values()) {
               CloverSkills.endCue(sp, active.kind(), sp);
            }

            s.emittedStatusCues.clear();
         }

         applySpeed(e, 1.0);
         applyJump(e, false);
         e.setData(CloverAttachments.LUCK_STATUS, CloverLuckStatus.NONE);
      } else if (e.hasData(CloverAttachments.LUCK_STATUS) && !CloverLuckStatus.NONE.equals(CloverLuckStatus.of(e))) {
         applySpeed(e, 1.0);
         applyJump(e, false);
         e.setData(CloverAttachments.LUCK_STATUS, CloverLuckStatus.NONE);
      }
   }

   static void clear() {
      practiceSelectionObserver = null;
      practiceBurstObserver = null;
      finisherObserver = null;

      for (LivingEntity victim : List.copyOf(VICTIM_SLOWS.keySet())) {
         clearVictimSlow(victim);
      }

      for (LivingEntity e : List.copyOf(STATES.keySet())) {
         forget(e);
      }
   }

   private static void ensureRegistered() {
      if (!listenersRegistered) {
         listenersRegistered = true;
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, CloverLuckCombat::onIncomingBareCounterbeat);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CloverLuckCombat::onIncomingLuckDefense);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOW, CloverLuckCombat::onDamagePreLiveGround);
         NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, CloverLuckCombat::onDamagePostBareMelee);
         NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, CloverLuckCombat::onKnockback);
         CloverSkills.registerListener("luck", new SkillListener() {
            @Override
            public void dodge(SkillEvent.Dodge event) {
               if (event.evaded() && CloverLuckCombat.holds(event.player())) {
                  CloverLuckCombat.onExternalDodgeEvade(event.player(), event.attacker(), event.tick());
               }
            }
         });
      }
   }

   private static void onIncomingBareCounterbeat(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !(event.getAmount() <= 0.0F)) {
         DamageSource source = event.getSource();
         if (source.getEntity() instanceof ServerPlayer attacker && attacker != victim) {
            if (Combat.ownHand(source) && !source.is(Combat.MOVE) && holds(attacker)) {
               CloverLuckCombat.State s = STATES.get(attacker);
               if (s != null && !s.hasBoots() && !s.hasGloves()) {
                  SkillBuild build = CloverSkills.of(attacker);
                  if (!build.isEmpty()) {
                     long t = now(attacker);
                     s.bareLastVictimId = victim.getId();
                     s.bareLastTick = t;
                     s.bareGuardedBefore = Combat.guardedBlows(victim);
                     syncCooldownsFromDurable(attacker, s.skills, t);
                     boolean finisher = isBareMeleeFinisher(attacker);
                     boolean willGuard = isFrontGuarding(victim, attacker.position(), true);
                     LuckSkillRules.MeleePreHit pre = LuckSkillRules.computeMeleePreHit(
                        s.skills, false, false, 0, finisher, attacker.isShiftKeyDown(), willGuard, t, build
                     );
                     double bonus = pre.counterbeatBonusHp() + pre.quickChangeBonusHp();
                     if (bonus > 0.0) {
                        event.setAmount(event.getAmount() + (float)bonus);
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean isPeriodicOrDotSource(DamageSource source) {
      return source.is(CloverSekkeCombat.VENOM)
         || source.is(CloverNoelleCombat.DROWN)
         || source.is(CloverMagnaCombat.BURN)
         || source.is(CloverLotusCombat.SMOKE)
         || source.is(CloverRevchiCombat.REND)
         || source.is(DamageTypes.ON_FIRE)
         || source.is(DamageTypes.IN_FIRE)
         || source.is(DamageTypes.HOT_FLOOR)
         || source.is(DamageTypes.WITHER)
         || source.is(DamageTypes.MAGIC)
         || source.is(DamageTypes.INDIRECT_MAGIC)
         || source.is(DamageTypes.FREEZE)
         || source.is(DamageTypes.DRAGON_BREATH);
   }

   private static void onIncomingLuckDefense(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !(event.getAmount() <= 0.0F)) {
         DamageSource source = event.getSource();
         if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.is(DamageTypes.THORNS)) {
            CloverLuckCombat.State s = STATES.get(victim);
            if (s != null && (!(victim instanceof ServerPlayer) || holds(victim))) {
               long t = now(victim);
               if (!source.is(DamageTypeTags.IS_FALL)) {
                  if (source.getEntity() instanceof LivingEntity attacker && attacker != victim) {
                     if (enemy(victim, attacker) && !isPeriodicOrDotSource(source)) {
                        s.lastHostileHitTick = t;
                        s.lastHostileHitArea = source.is(DamageTypeTags.IS_EXPLOSION) || isAreaMoveId(Combat.currentMove);
                        if (t < s.dodgeEnd) {
                           s.dodgeHitBy.add(attacker.getId());
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void onDamagePreLiveGround(Pre event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !(event.getNewDamage() <= 0.0F)) {
         DamageSource source = event.getSource();
         if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
            && !source.is(DamageTypes.THORNS)
            && !source.is(DamageTypeTags.IS_FALL)
            && !isPeriodicOrDotSource(source)) {
            if (source.getEntity() instanceof LivingEntity attacker && attacker != victim) {
               CloverLuckCombat.State s = STATES.get(victim);
               if (s != null && (!(victim instanceof ServerPlayer) || holds(victim)) && enemy(victim, attacker)) {
                  long t = now(victim);
                  LuckSkillRules.IncomingAbsorb abs = LuckSkillRules.absorbIncomingDamage(s.skills, t, event.getNewDamage());
                  if (abs.absorbed() > 0.0) {
                     event.setNewDamage(PartyLevel.skillReduction(victim, event.getNewDamage(), (float)Math.max(0.0, abs.remaining())));
                     if (victim instanceof ServerPlayer sp) {
                        syncStatusCues(s, CloverSkills.of(sp), t);
                        CloverSkills.cue(sp, "absorb", sp, new SkillCue(7, sp.position(), 0.0F, false, Map.of("move", "luck_thunder_god_gloves")));
                        sendSkillSfx(sp, 8, sp.position(), t);
                     }
                  }
               }
            }
         }
      }
   }

   private static void onDamagePostBareMelee(Post event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !(event.getInflictedDamage() <= 0.0F)) {
         DamageSource source = event.getSource();
         if (source.getEntity() instanceof ServerPlayer attacker && attacker != victim) {
            if (Combat.ownHand(source) && !source.is(Combat.MOVE) && holds(attacker)) {
               CloverLuckCombat.State s = STATES.get(attacker);
               if (s != null && !s.hasBoots() && !s.hasGloves()) {
                  SkillBuild build = CloverSkills.of(attacker);
                  if (!build.isEmpty()) {
                     long t = now(attacker);
                     syncCooldownsFromDurable(attacker, s.skills, t);
                     boolean guarded = s.bareLastTick == t && s.bareLastVictimId == victim.getId() && Combat.guardedBlows(victim) != s.bareGuardedBefore;
                     boolean finisher = isBareMeleeFinisher(attacker);
                     LuckSkillRules.MeleePreHit pre = LuckSkillRules.computeMeleePreHit(
                        s.skills, false, false, 0, finisher, attacker.isShiftKeyDown(), guarded, t, build
                     );
                     LuckSkillRules.MeleePostHit post = LuckSkillRules.onMeleePostHit(
                        s.skills,
                        pre,
                        false,
                        false,
                        0,
                        finisher,
                        false,
                        guarded,
                        event.getInflictedDamage(),
                        CloverMana.current(attacker),
                        CloverMana.max(attacker),
                        t,
                        build
                     );
                     applyMeleePostHit(s, attacker, build, 0, victim, victim.position(), post, t);
                     commitCooldownsToDurable(attacker, s.skills, t);
                     syncStatusCues(s, build, t);
                  }
               }
            }
         }
      }
   }

   private static boolean isBareMeleeFinisher(ServerPlayer attacker) {
      MeleeComboChain.State combo = CloverMeleeCombo.state(attacker);
      if (combo.step() >= 0) {
         return CloverComboService.isFinisherStep(combo.step(), 5);
      } else {
         CloverComboService.Running run = CloverComboService.running(attacker);
         if (run != null) {
            CloverComboDef def = CloverComboDef.get(run.comboId());
            if (def != null && !def.steps().isEmpty()) {
               return CloverComboService.isFinisherStep(run.step(), def.steps().size());
            }
         }

         return false;
      }
   }

   private static void onKnockback(LivingKnockBackEvent event) {
      LivingEntity victim = event.getEntity();
      if (!victim.level().isClientSide() && !(event.getStrength() <= 0.0F)) {
         CloverLuckCombat.State s = STATES.get(victim);
         if (s != null && (!(victim instanceof ServerPlayer) || holds(victim))) {
            long t = now(victim);
            DamageSource last = victim.getLastDamageSource();
            boolean hostile = s.lastHostileHitTick == t
               || Combat.striking()
               || last != null && last.getEntity() instanceof LivingEntity att && att != victim && enemy(victim, att);
            if (hostile) {
               boolean area = s.lastHostileHitTick == t && s.lastHostileHitArea
                  || last != null && last.is(DamageTypeTags.IS_EXPLOSION)
                  || isAreaMoveId(Combat.currentMove);
               if (!area && s.hasGloves() && !s.hasBoots() && victim.onGround() && event.getStrength() > 0.0F) {
                  s.gloves.emit("shove", -1, null, victim.position());
               }
            }
         }
      }
   }

   private static boolean isAreaMoveId(@Nullable String mv) {
      return mv != null && !mv.isEmpty()
         ? mv.contains("slam")
            || mv.contains("explod")
            || mv.contains("burst")
            || mv.contains("tornado")
            || mv.contains("roar")
            || mv.contains("nova")
            || mv.contains("geyser")
            || mv.contains("quake")
            || mv.contains("shockwave")
            || mv.contains("blast")
            || mv.contains("dome")
            || mv.contains("storm")
            || mv.contains("pillar")
            || mv.contains("volley")
            || mv.contains("shower")
            || mv.contains("hail")
            || mv.contains("prison_kill")
         : false;
   }

   private static void onExternalDodgeEvade(ServerPlayer player, @Nullable LivingEntity attacker, long t) {
      CloverLuckCombat.State s = state(player);
      if (!s.dispatchingDodge) {
         if (s.skills.hasDodgeStart && t >= s.skills.dodgeStartTick && t < s.skills.dodgeUntil) {
            SkillBuild build = CloverSkills.of(player);
            syncCooldownsFromDurable(player, s.skills, t);
            int attackerId = attacker != null && enemy(player, attacker) ? attacker.getId() : -1;
            LuckSkillRules.DodgeEvade ev = LuckSkillRules.recordDodgeSuccess(s.skills, t, -1000L - t, attackerId, s.dodgeReady, build);
            if (ev.succeeded()) {
               if (ev.tooSlowTriggered()) {
                  s.dodgeReady = ev.nextDodgeReady();
                  CloverDefaultDodge.onLuckTooSlow(player, t, s.dodgeReady, (int)Math.max(0L, s.dodgeReady - t));
               }

               commitCooldownsToDurable(player, s.skills, t);
               syncStatusCues(s, build, t);
            }
         }
      }
   }

   private static void tickRiposte(CloverLuckCombat.State s, SkillBuild liveBuild, long t) {
      if (s.skills.riposteTargetEntityId >= 0 && t >= s.skills.riposteAt) {
         LivingEntity owner = s.owner;
         if (owner instanceof ServerPlayer sp) {
            syncCooldownsFromDurable(sp, s.skills, t);
         }

         int targetId = s.skills.riposteTargetEntityId;
         LivingEntity foe = owner.level().getEntity(targetId) instanceof LivingEntity le ? le : null;
         boolean targetAlive = foe != null && foe.isAlive() && enemy(owner, foe);
         double dist = targetAlive ? Math.hypot(foe.getX() - owner.getX(), foe.getZ() - owner.getZ()) : Double.POSITIVE_INFINITY;
         boolean los = targetAlive && visible(owner, owner.position().add(0.0, 0.9, 0.0), foe.position().add(0.0, 0.9, 0.0));
         LuckSkillRules.RiposteResolution res = LuckSkillRules.resolveRiposte(s.skills, owner.isAlive(), targetAlive, dist, los, t, liveBuild);
         if (res.fire() && foe != null) {
            float dmg = (float)(res.damageHp() * CloverMagnaCombat.power(owner));
            double hpBefore = foe.getHealth() + foe.getAbsorptionAmount();
            boolean landed = HitFeelKey.next(owner, "luck_lightning_riposte", -1, false)
               && Combat.strike(owner, foe, new Strike(dmg, -1, 0.0, Strike.Kind.MOVE, 0.0, owner.position()), "lightning_riposte", t);
            double dealt = landed ? Math.max(0.0, hpBefore - (foe.getHealth() + foe.getAbsorptionAmount())) : 0.0;
            if (owner instanceof ServerPlayer sp) {
               commitCooldownsToDurable(sp, s.skills, t);
               if (dealt > 0.0) {
                  Map<String, String> data = new LinkedHashMap<>();
                  data.put("move", "luck_thunder_god_boots");
                  data.put("fixed", "true");
                  data.put("dealtHp", fmt(dealt));
                  data.put("baseDamageHp", fmt(res.damageHp()));
                  CloverSkills.cue(sp, "riposte", foe, new SkillCue(7, foe.position(), sp.getYRot(), false, data));
                  sendSkillSfx(sp, 2, foe.position(), t);
               }
            }
         }
      }
   }

   private static void applyDodgeEvadeSuccess(
      CloverLuckCombat.State s, ServerPlayer sp, SkillBuild build, LivingEntity attacker, LuckSkillRules.DodgeEvade ev, long t
   ) {
      if (ev.tooSlowTriggered()) {
         s.dodgeReady = ev.nextDodgeReady();
         CloverDefaultDodge.onLuckTooSlow(sp, t, s.dodgeReady, (int)Math.max(0L, s.dodgeReady - t));
      }

      commitCooldownsToDurable(sp, s.skills, t);
      s.dispatchingDodge = true;

      try {
         CloverSkills.fireDodge(new SkillEvent.Dodge(sp, build, attacker, true, s.dodgeStartPos, sp.position(), t));
      } finally {
         s.dispatchingDodge = false;
      }
   }

   private static void tickDodgeEvade(CloverLuckCombat.State s, SkillBuild build, long t) {
      if (s.owner instanceof ServerPlayer sp && s.skills.hasDodgeStart && t >= s.skills.dodgeStartTick && t < s.skills.dodgeUntil) {
         syncCooldownsFromDurable(sp, s.skills, t);
         AABB box = new AABB(s.dodgeStartPos, s.dodgeStartPos).inflate(5.0, 2.5, 5.0);

         for (Projectile proj : sp.level().getEntitiesOfClass(Projectile.class, box, p -> p.isAlive() && !p.isRemoved())) {
            if (proj.getOwner() instanceof LivingEntity shooter && enemy(sp, shooter)) {
               Vec3 prev = new Vec3(proj.xo, proj.yo, proj.zo);
               Vec3 cur = proj.position();
               if (prev.distanceToSqr(cur) < 1.0E-6) {
                  cur = prev.add(proj.getDeltaMovement());
               }

               if (!(Math.min(prev.y, cur.y) > s.dodgeStartPos.y + 2.0)
                  && !(Math.max(prev.y, cur.y) < s.dodgeStartPos.y - 0.4)
                  && SpellClip.clear(sp.level(), prev, s.dodgeStartPos.add(0.0, 0.9, 0.0), sp)) {
                  long strikeId = 1000000L + proj.getId();
                  LuckSkillRules.DodgeEvade ev = LuckSkillRules.checkDodgeEvadeProjectile(
                     s.skills, t, strikeId, shooter.getId(), prev.x, prev.z, cur.x, cur.z, sp.getX(), sp.getZ(), s.dodgeReady, build
                  );
                  if (ev.succeeded()) {
                     applyDodgeEvadeSuccess(s, sp, build, shooter, ev, t);
                  }
               }
            }
         }

         for (CloverLuckCombat.State other : STATES.values()) {
            LivingEntity shooter = other.owner;
            if (shooter != sp && shooter.level() == sp.level() && enemy(sp, shooter)) {
               for (CloverLuckCombat.Cast c : other.casts) {
                  if (!c.ended && "luck_thunderclap_crumbling_orb".equals(c.id)) {
                     for (CloverLuckCombat.OrbBolt bolt : c.bolts) {
                        if (!bolt.done) {
                           Vec3 curx = bolt.pos;
                           Vec3 prevx = curx.subtract(bolt.vel);
                           if (!(Math.min(prevx.y, curx.y) > s.dodgeStartPos.y + 2.0)
                              && !(Math.max(prevx.y, curx.y) < s.dodgeStartPos.y - 0.4)
                              && SpellClip.clear(sp.level(), prevx, s.dodgeStartPos.add(0.0, 0.9, 0.0), sp)) {
                              long strikeId = 2000000L + ((long)shooter.getId() << 16) + ((c.start & 4095L) << 4) + bolt.step;
                              LuckSkillRules.DodgeEvade ev = LuckSkillRules.checkDodgeEvadeProjectile(
                                 s.skills, t, strikeId, shooter.getId(), prevx.x, prevx.z, curx.x, curx.z, sp.getX(), sp.getZ(), s.dodgeReady, build
                              );
                              if (ev.succeeded()) {
                                 applyDodgeEvadeSuccess(s, sp, build, shooter, ev, t);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         for (LivingEntity cand : sp.level().getEntitiesOfClass(LivingEntity.class, box, e -> enemy(sp, e))) {
            if (!s.dodgeHitBy.contains(cand.getId()) && !(cand instanceof Mob mob && mob.getTarget() != null && mob.getTarget() != sp)) {
               CloverComboService.Running run = CloverComboService.running(cand);
               MeleeComboChain.State playerCombo = cand instanceof Player p ? CloverMeleeCombo.state(p) : MeleeComboChain.State.NONE;
               CloverLuckStatus candLuck = CloverLuckStatus.of(cand);
               boolean playerSwinging = false;
               if (playerCombo.step() >= 0 && !playerCombo.released()) {
                  long contactTick = playerCombo.startTick() + Math.round(MeleeComboChain.playerFrames(MeleeComboChain.contactFrame(playerCombo.step())) / 3.0);
                  playerSwinging = Math.abs(t - contactTick) <= 1L;
               }

               boolean luckSwinging = false;
               if (candLuck.meleeStep() >= 0) {
                  CloverLuckKit.ComboStep candDef = CloverLuckMeleeRules.stepDef(candLuck.meleeForm(), candLuck.meleeStep());
                  if (candDef != null && Math.abs(t - candLuck.meleeStart() - candDef.hit()) <= 1L) {
                     luckSwinging = true;
                  }
               }

               boolean swingingNow = cand.swinging && cand.swingTime <= 2
                  || run != null && Math.abs(t - run.startTick() - CloverComboService.hitTick(run.comboId(), run.step())) <= 1L
                  || playerSwinging
                  || luckSwinging;
               if (swingingNow && CombatRules.faces(cand.getYHeadRot(), s.dodgeStartPos.x - cand.getX(), s.dodgeStartPos.z - cand.getZ(), 85.0)) {
                  double reach = 3.2 + cand.getBbWidth() * 0.5;
                  long swingKey = run != null
                     ? run.startTick()
                     : (luckSwinging ? candLuck.meleeStart() : (playerSwinging ? playerCombo.startTick() : t - Math.max(0, cand.swingTime)));
                  long strikeId = (long)cand.getId() << 24 ^ swingKey & 16777215L;
                  LuckSkillRules.DodgeEvade ev = LuckSkillRules.checkDodgeEvadeMelee(
                     s.skills, t, strikeId, cand.getId(), cand.getX(), cand.getZ(), sp.getX(), sp.getZ(), reach, s.dodgeReady, build
                  );
                  if (ev.succeeded()) {
                     applyDodgeEvadeSuccess(s, sp, build, cand, ev, t);
                  }
               }
            }
         }
      }
   }

   private static void applyMeleePostHit(
      CloverLuckCombat.State s, ServerPlayer sp, SkillBuild build, int form, LivingEntity victim, Vec3 primaryPrePos, LuckSkillRules.MeleePostHit post, long t
   ) {
      String formMove = form == 1 ? "luck_thunder_god_gloves" : "luck_thunder_god_boots";
      if (post.overchargedContact()) {
         double dx = sp.getX() - primaryPrePos.x;
         double dz = sp.getZ() - primaryPrePos.z;
         double flat = Math.hypot(dx, dz);
         double tx = flat > 1.0E-6 ? dx / flat : 0.0;
         double tz = flat > 1.0E-6 ? dz / flat : 1.0;
         Map<String, String> data = new LinkedHashMap<>();
         data.put("move", formMove);
         data.put("fixed", "true");
         data.put("towardX", fmt(tx));
         data.put("towardY", "0");
         data.put("towardZ", fmt(tz));
         data.put("bonusHp", fmt(post.overchargedBonusHp()));
         CloverSkills.cue(sp, "overcharged_contact", victim, new SkillCue(7, primaryPrePos, sp.getYRot(), false, data));
      }

      if (post.counterbeatTriggered()) {
         Map<String, String> data = new LinkedHashMap<>();
         data.put("move", "luck_thunder_god_boots");
         data.put("fixed", "true");
         CloverSkills.cue(sp, "counterbeat", victim, new SkillCue(6, primaryPrePos, sp.getYRot(), false, data));
      }

      if (post.closedCircuitTriggered()) {
         restoreMana(sp, post.closedCircuitCredited());
         CloverSkills.cue(sp, "circuit", sp, new SkillCue(10, sp.position(), 0.0F, false, Map.of("move", "luck_thunder_god_boots")));
         sendSkillSfx(sp, 9, sp.position(), t);
      }

      if (post.liveGroundArmed()) {
         sendSkillSfx(sp, 7, sp.position(), t);
      }

      applyCoalescedManaRefunds(sp, primaryPrePos, t, post.copperToeRefund(), post.copperKnucklesRefund(), post.dryGroundRefund());
   }

   private static void applyCoalescedManaRefunds(ServerPlayer sp, Vec3 originPos, long t, LuckSkillRules.ManaRefund... refs) {
      double totalCredited = 0.0;
      LuckSkillRules.ManaRefund primary = null;

      for (LuckSkillRules.ManaRefund ref : refs) {
         if (ref != null && !(ref.credited() <= 1.0E-6)) {
            totalCredited += ref.credited();
            if (primary == null) {
               primary = ref;
            }
         }
      }

      if (!(totalCredited <= 1.0E-6) && primary != null) {
         restoreMana(sp, totalCredited);
         emitManaRefundCueAndSfx(sp, primary, originPos, t);
      }
   }

   private static void applyManaRefund(ServerPlayer sp, LuckSkillRules.ManaRefund ref, Vec3 originPos, long t) {
      if (ref != null && !(ref.credited() <= 1.0E-6)) {
         restoreMana(sp, ref.credited());
         emitManaRefundCueAndSfx(sp, ref, originPos, t);
      }
   }

   private static void emitManaRefundCueAndSfx(ServerPlayer sp, LuckSkillRules.ManaRefund ref, Vec3 originPos, long t) {
      String move = ref.hook();

      String kind = switch (move) {
         case "luck_copper_toe" -> "copper_toe";
         case "luck_copper_knuckles" -> "copper_knuckles";
         case "luck_blue_afterglow" -> "blue_afterglow";
         case "luck_dry_ground" -> "dry_ground";
         default -> "";
      };
      if (!kind.isEmpty()) {
         move = "gloves".equals(ref.sourceForm()) ? "luck_thunder_god_gloves" : "luck_thunder_god_boots";
         Map<String, String> data = new LinkedHashMap<>();
         data.put("move", move);
         data.put("until", Long.toString(t + ref.strandTicks()));
         CloverSkills.cue(sp, kind, sp, new SkillCue(ref.strandTicks(), originPos, sp.getYRot(), false, data));
         sendSkillSfx(sp, 10, originPos, t);
      }
   }

   private static void restoreMana(ServerPlayer sp, double amount) {
      if (amount > 1.0E-6 && !sp.isCreative()) {
         double cur = CloverMana.current(sp);
         double max = CloverMana.max(sp);
         double next = Math.min(max, cur + amount);
         if (next > cur + 1.0E-6) {
            CloverMana.set(sp, next);
         }
      }
   }

   private static void tryLaunchSpark(CloverLuckCombat.State s, ServerPlayer sp, CloverLuckCombat.Melee m, LivingEntity primary, Vec3 primaryPrePos, long t) {
      double maxSearch = Math.max(m.build.maxParam("luck_far_conductor", "search_blocks", 7.2), m.build.maxParam("luck_skipping_spark", "search_blocks", 5.5))
         + 1.5;
      AABB box = new AABB(primaryPrePos, primaryPrePos).inflate(maxSearch, 3.0, maxSearch);
      List<LuckSkillRules.SparkCandidate> candidates = new ArrayList<>();
      Map<Integer, LivingEntity> entityById = new HashMap<>();

      for (LivingEntity cand : sp.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != primary && enemy(sp, e))) {
         double groundY = CloverCastService.ground(sp.level(), cand.position().add(0.0, 0.5, 0.0));
         if (!Double.isFinite(groundY)) {
            groundY = cand.getY();
         }

         candidates.add(new LuckSkillRules.SparkCandidate(cand.getUUID().toString(), cand.getId(), cand.getX(), cand.getY(), cand.getZ(), groundY));
         entityById.put(cand.getId(), cand);
      }

      if (!candidates.isEmpty()) {
         Vec3 primaryEye = primaryPrePos.add(0.0, 0.9, 0.0);
         LuckSkillRules.PendingSpark spark = LuckSkillRules.tryStartSkippingSpark(
            s.skills,
            s.nextSparkId++,
            sp.getUUID().toString(),
            s.hasBoots(),
            s.hasGloves(),
            m.form,
            sp.isShiftKeyDown(),
            primary.getUUID().toString(),
            primary.getId(),
            primaryPrePos.x,
            primaryPrePos.y,
            primaryPrePos.z,
            candidates,
            (cand, origin) -> SpellClip.clear(sp.level(), primaryEye, new Vec3(cand.x(), cand.y() + 0.9, cand.z()), sp),
            t,
            m.build
         );
         if (spark != null) {
            s.sparks.add(spark);
            LivingEntity secondary = entityById.get(spark.targetEntityId);
            if (secondary != null) {
               String hostMove = "gloves".equals(spark.sourceForm) ? "luck_thunder_god_gloves" : "luck_thunder_god_boots";
               Vec3 groundSpot = new Vec3(spark.spotX, spark.groundY, spark.spotZ);
               boolean forkedDamage = spark.forked && !spark.slowMode;
               Map<String, String> leaderData = sparkLeaderData(hostMove, spark, sp.getEyePosition());
               String leaderKind = forkedDamage ? "leader_forked" : "leader";
               LivingEntity leaderSubject = forkedDamage ? secondary : primary;
               CloverSkills.cue(sp, leaderKind, leaderSubject, new SkillCue(spark.delay, groundSpot, sp.getYRot(), false, leaderData));
               Map<String, String> warnData = new LinkedHashMap<>();
               warnData.put("move", hostMove);
               warnData.put("fixed", "true");
               warnData.put("trigger", Integer.toString(spark.id));
               warnData.put("radius", fmt(spark.radius));
               warnData.put("height", fmt(spark.height));
               String warnKind = spark.slowMode ? "warning_slow" : "warning";
               CloverSkills.cue(sp, warnKind, secondary, new SkillCue(spark.delay, groundSpot, sp.getYRot(), false, warnData));
               Map<String, String> warnSelfData = new LinkedHashMap<>(warnData);
               warnSelfData.put("recipient", Integer.toString(secondary.getId()));
               String warnSelfKind = spark.slowMode ? "warning_slow_self" : "warning_self";
               CloverSkills.cue(sp, warnSelfKind, secondary, new SkillCue(spark.delay, groundSpot, sp.getYRot(), false, warnSelfData));
               sendSkillSfx(sp, 1, groundSpot, t);
            }
         }
      }
   }

   private static void tickSparks(CloverLuckCombat.State s, long t) {
      if (!s.sparks.isEmpty()) {
         LivingEntity owner = s.owner;
         Iterator<LuckSkillRules.PendingSpark> it = s.sparks.iterator();

         while (it.hasNext()) {
            LuckSkillRules.PendingSpark sp = it.next();
            if (!sp.resolved && t >= sp.at) {
               resolveSpark(s, sp, t);
            }

            if (sp.resolved && t >= sp.end) {
               it.remove();
            }
         }

         if (owner instanceof ServerPlayer player) {
            commitCooldownsToDurable(player, s.skills, t);
         }
      }
   }

   private static void resolveSpark(CloverLuckCombat.State s, LuckSkillRules.PendingSpark sp, long t) {
      LivingEntity owner = s.owner;
      if (!(owner.level() instanceof ServerLevel level)) {
         sp.resolved = true;
         sp.end = t;
      } else {
         LivingEntity primary = level.getEntity(sp.primaryEntityId) instanceof LivingEntity pe && pe.isAlive() ? pe : null;
         LivingEntity target;
         LivingEntity var46 = target = level.getEntity(sp.targetEntityId) instanceof LivingEntity te && te.isAlive() ? te : null;
         Vec3 primaryPos = new Vec3(sp.primaryX, sp.primaryY, sp.primaryZ);
         boolean targetAlive = target != null && enemy(owner, target);
         double primaryGuardFrac = targetAlive ? frontGuardDamageFraction(target, primaryPos, false) : 1.0;
         boolean targetGuarded = primaryGuardFrac < 1.0;
         boolean targetSlowImmune = targetAlive && CloverNoelleCombat.boss(target);
         CloverLuckCombat.VictimSlow vs = targetAlive ? VICTIM_SLOWS.computeIfAbsent(target, ignored -> new CloverLuckCombat.VictimSlow()) : null;
         double ownerMana = owner instanceof ServerPlayer player ? CloverMana.current(player) : 0.0;
         double ownerMaxMana = owner instanceof ServerPlayer playerx ? CloverMana.max(playerx) : 0.0;
         if (owner instanceof ServerPlayer playerxx) {
            syncCooldownsFromDurable(playerxx, s.skills, t);
         }

         LuckSkillRules.CoverTrace trace = (x0, y0, z0, x1, y1, z1) -> {
            Vec3 from = new Vec3(x0, y0, z0);
            Vec3 to = new Vec3(x1, y1, z1);
            BlockHitResult hit = SpellClip.clip(level, from, to, owner);
            if (hit.getType() == Type.MISS) {
               return 1.0;
            } else {
               double total = from.distanceTo(to);
               return total > 1.0E-6 ? Math.clamp(from.distanceTo(hit.getLocation()) / total, 0.0, 0.999) : 0.0;
            }
         };
         LuckSkillRules.SparkSlowCallback slowCb = (slowPct, slowTicks) -> {
            if (targetAlive && target != null && vs != null) {
               int dur = CloverMagnaCombat.slowDuration(target, slowTicks);
               if (dur <= 0) {
                  return 0;
               } else {
                  double amount = slowPct / 100.0;
                  if (t >= vs.state.until) {
                     vs.state.start = t;
                  }

                  vs.state.amount = t < vs.state.until ? Math.max(vs.state.amount, amount) : amount;
                  vs.state.until = Math.max(vs.state.until, t + dur);
                  vs.state.resetAt = Math.max(vs.state.resetAt, t + 240L);
                  vs.state.source = sp.ownerId;
                  return dur;
               }
            } else {
               return 0;
            }
         };
         LuckSkillRules.SparkDamageCallback dmgCb = (rawDamage, guarded) -> {
            if (targetAlive && target != null) {
               float baseDmg = (float)(rawDamage * CloverMagnaCombat.power(owner));
               if (target instanceof Player defender) {
                  baseDmg *= (float)RoadTrinkets.takenMultiplier(defender, false, "lightning");
               }

               double ownerGuardFrac = frontGuardDamageFraction(target, owner.position(), false);
               float strikeDmg = baseDmg;
               if (guarded && ownerGuardFrac >= 1.0) {
                  strikeDmg = (float)(baseDmg * primaryGuardFrac);
               } else if (!guarded && ownerGuardFrac < 1.0 && ownerGuardFrac > 1.0E-4) {
                  strikeDmg = (float)(baseDmg / ownerGuardFrac);
               }

               CombatState csBefore = CombatState.peek(target);
               long prevGuardedAt = csBefore != null ? csBefore.clock.guardedAt : Long.MIN_VALUE;
               long prevGuardedBlows = csBefore != null ? csBefore.guardedBlows : 0L;
               double hpBefore = target.getHealth() + target.getAbsorptionAmount();
               boolean landed = Combat.strike(owner, target, new Strike(strikeDmg, -1, 0.0, Strike.Kind.MOVE, 0.0, primaryPos), "secondary_spark", sp.start);
               if (!landed) {
                  return 0.0;
               } else {
                  if (!guarded && ownerGuardFrac < 1.0) {
                     CombatState csAfter = CombatState.peek(target);
                     if (csAfter != null) {
                        csAfter.clock.guardedAt = prevGuardedAt;
                        csAfter.guardedBlows = prevGuardedBlows;
                     }
                  } else if (guarded && ownerGuardFrac >= 1.0) {
                     CombatState csAfter = CombatState.of(target);
                     csAfter.clock.guardedAt = t;
                     csAfter.guardedBlows++;
                  }

                  double hpAfter = target.getHealth() + target.getAbsorptionAmount();
                  return Math.max(0.0, hpBefore - hpAfter);
               }
            } else {
               return 0.0;
            }
         };
         LuckSkillRules.SparkResolution res = LuckSkillRules.resolveSpark(
            sp,
            s.skills,
            owner.isAlive(),
            targetAlive,
            target != null ? target.getX() : sp.spotX,
            target != null ? target.getY() : sp.spotY,
            target != null ? target.getZ() : sp.spotZ,
            targetGuarded,
            targetSlowImmune,
            vs == null ? null : vs.state,
            slowCb,
            trace,
            dmgCb,
            ownerMana,
            ownerMaxMana,
            t
         );
         if (owner instanceof ServerPlayer caster) {
            String hostMove = "gloves".equals(sp.sourceForm) ? "luck_thunder_god_gloves" : "luck_thunder_god_boots";
            Vec3 endSpot = res.snuffed() ? new Vec3(res.snuffX(), res.snuffY(), res.snuffZ()) : new Vec3(sp.spotX, sp.groundY, sp.spotZ);
            boolean forkedDamage = sp.forked && !sp.slowMode;
            boolean upgradedStrike = forkedDamage && !res.snuffed();
            Map<String, String> strikeData = new LinkedHashMap<>();
            strikeData.put("move", hostMove);
            strikeData.put("trigger", Integer.toString(sp.id));
            strikeData.put("primary", Integer.toString(sp.primaryEntityId));
            strikeData.put("target", Integer.toString(sp.targetEntityId));
            strikeData.put("radius", fmt(sp.radius));
            strikeData.put("height", fmt(sp.height));
            strikeData.put("start", Long.toString(t));
            strikeData.put("at", Long.toString(t));
            strikeData.put("primaryX", fmt(primaryPos.x));
            strikeData.put("primaryY", fmt(primaryPos.y));
            strikeData.put("primaryZ", fmt(primaryPos.z));
            Vec3 strikeCasterEye = caster.getEyePosition();
            strikeData.put("casterEyeX", fmt(strikeCasterEye.x));
            strikeData.put("casterEyeY", fmt(strikeCasterEye.y));
            strikeData.put("casterEyeZ", fmt(strikeCasterEye.z));
            String strikeKind = upgradedStrike ? "strike_forked" : "strike";
            if (!upgradedStrike && primary == null) {
               strikeData.put("primaryFallback", "true");
            }

            LivingEntity strikeSubject = (LivingEntity)(upgradedStrike && target != null ? target : (primary != null ? primary : caster));
            CloverSkills.cue(caster, strikeKind, strikeSubject, new SkillCue(4, endSpot, caster.getYRot(), false, strikeData));
            if (res.snuffed()) {
               Map<String, String> coverData = new LinkedHashMap<>();
               coverData.put("move", hostMove);
               coverData.put("fixed", "true");
               coverData.put("trigger", Integer.toString(sp.id));
               CloverSkills.cue(caster, "cover", (Entity)(target != null ? target : caster), new SkillCue(8, endSpot, caster.getYRot(), false, coverData));
               sendSkillSfx(caster, 5, endSpot, t);
            } else if (res.effectiveHit() && target != null) {
               if (res.slowMode()) {
                  applyVictimSlowModifier(target, vs);
                  int dur = res.slowDuration();
                  Map<String, String> slowData = new LinkedHashMap<>();
                  slowData.put("move", hostMove);
                  slowData.put("trigger", Integer.toString(sp.id));
                  slowData.put("until", Long.toString(t + dur));
                  CloverSkills.cue(caster, "slow", target, new SkillCue(dur, target.position(), caster.getYRot(), false, slowData));
                  Map<String, String> slowSelfData = new LinkedHashMap<>(slowData);
                  slowSelfData.put("recipient", Integer.toString(target.getId()));
                  CloverSkills.cue(caster, "slow_self", target, new SkillCue(dur, target.position(), caster.getYRot(), false, slowSelfData));
                  sendSkillSfx(caster, 4, target.position(), t);
               } else {
                  Map<String, String> hitData = new LinkedHashMap<>();
                  hitData.put("move", hostMove);
                  hitData.put("fixed", "true");
                  hitData.put("trigger", Integer.toString(sp.id));
                  hitData.put("dealtHp", fmt(res.damageDealt()));
                  hitData.put("baseDamageHp", fmt(sp.baseDamageHp));
                  String hitKind = forkedDamage ? "hit_forked" : "hit";
                  CloverSkills.cue(caster, hitKind, target, new SkillCue(14, endSpot, caster.getYRot(), false, hitData));
                  sendSkillSfx(caster, forkedDamage ? 3 : 2, endSpot, t);
               }

               applyManaRefund(caster, res.blueAfterglowRefund(), endSpot, t);
            }
         }
      }
   }

   private static void applyVictimSlowModifier(LivingEntity victim, @Nullable CloverLuckCombat.VictimSlow vs) {
      if (vs != null) {
         AttributeInstance attr = victim.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attr != null) {
            double amt = vs.state.amount;
            if (amt > 1.0E-6) {
               attr.addOrUpdateTransientModifier(new AttributeModifier(SKILL_SLOW_MOD, -amt, Operation.ADD_MULTIPLIED_TOTAL));
               vs.appliedAmount = amt;
            }
         }
      }
   }

   private static void tickVictimSlows() {
      if (!VICTIM_SLOWS.isEmpty()) {
         Iterator<Entry<LivingEntity, CloverLuckCombat.VictimSlow>> it = VICTIM_SLOWS.entrySet().iterator();

         while (it.hasNext()) {
            Entry<LivingEntity, CloverLuckCombat.VictimSlow> entry = it.next();
            LivingEntity victim = entry.getKey();
            CloverLuckCombat.VictimSlow vs = entry.getValue();
            if (victim.isAlive() && !victim.isRemoved()) {
               long t = now(victim);
               if (!vs.state.active(t) && vs.appliedAmount > 0.0) {
                  removeVictimSlowAttr(victim);
                  vs.appliedAmount = 0.0;
               }

               if (!vs.state.active(t) && t >= vs.state.resetAt) {
                  it.remove();
               }
            } else {
               removeVictimSlowAttr(victim);
               it.remove();
            }
         }
      }
   }

   static int ordinarySlowRemaining(LivingEntity victim) {
      CloverLuckCombat.VictimSlow vs = VICTIM_SLOWS.get(victim);
      return vs == null ? 0 : (int)Math.max(0L, vs.state.until - now(victim));
   }

   static void trimOrdinarySlow(LivingEntity victim, int trimTicks) {
      if (trimTicks > 0) {
         CloverLuckCombat.VictimSlow vs = VICTIM_SLOWS.get(victim);
         if (vs != null) {
            long now = now(victim);
            if (vs.state.until > now) {
               vs.state.until = Math.max(now, vs.state.until - trimTicks);
               if (!vs.state.active(now) && vs.appliedAmount > 0.0) {
                  removeVictimSlowAttr(victim);
                  vs.appliedAmount = 0.0;
               }
            }
         }
      }
   }

   private static void clearVictimSlow(LivingEntity victim) {
      if (VICTIM_SLOWS.remove(victim) != null) {
         removeVictimSlowAttr(victim);
      }
   }

   private static void removeVictimSlowAttr(LivingEntity victim) {
      AttributeInstance attr = victim.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attr != null) {
         attr.removeModifier(SKILL_SLOW_MOD);
      }
   }

   private static void syncStatusCues(CloverLuckCombat.State s, SkillBuild build, long t) {
      if (s.owner instanceof ServerPlayer sp) {
         boolean allowed = holds(sp) && !build.isEmpty() && "luck".equals(build.book());
         List<LuckSkillRules.ActiveStatusCue> desired = allowed ? LuckSkillRules.activeStatusCues(s.skills, s.hasBoots(), s.hasGloves(), t) : List.of();
         Map<String, LuckSkillRules.ActiveStatusCue> nextMap = new LinkedHashMap<>();

         for (LuckSkillRules.ActiveStatusCue cue : desired) {
            nextMap.put(cue.kind(), cue);
         }

         Iterator<Entry<String, LuckSkillRules.ActiveStatusCue>> it = s.emittedStatusCues.entrySet().iterator();

         while (it.hasNext()) {
            Entry<String, LuckSkillRules.ActiveStatusCue> entry = it.next();
            LuckSkillRules.ActiveStatusCue prev = entry.getValue();
            LuckSkillRules.ActiveStatusCue cur = nextMap.get(entry.getKey());
            if (cur == null || !cur.equals(prev)) {
               CloverSkills.endCue(sp, prev.kind(), sp);
               it.remove();
            }
         }

         for (Entry<String, LuckSkillRules.ActiveStatusCue> entry : nextMap.entrySet()) {
            LuckSkillRules.ActiveStatusCue cur = entry.getValue();
            if (!cur.equals(s.emittedStatusCues.get(entry.getKey()))) {
               int ticks = (int)Math.max(1L, cur.until() - t);
               Map<String, String> data = new LinkedHashMap<>();
               data.put("move", "gloves".equals(cur.host()) ? "luck_thunder_god_gloves" : "luck_thunder_god_boots");
               data.put("until", Long.toString(cur.until()));
               CloverSkills.cue(sp, cur.kind(), sp, new SkillCue(ticks, sp.position(), 0.0F, false, data));
               s.emittedStatusCues.put(entry.getKey(), cur);
            }
         }
      }
   }

   private static boolean hasActiveSkillWindow(CloverLuckCombat.State s, long t) {
      if (s.owner instanceof ServerPlayer && !holds(s.owner)) {
         return false;
      } else {
         LuckSkillRules.FighterSkills sk = s.skills;
         return t < sk.liveGroundUntil
            || t < sk.brightSoleUntil
            || t < sk.clearAirUntil
            || t < sk.dancingHeelUntil
            || t < sk.laughingRetreatUntil
            || t < sk.bootsUpkeepPauseUntil
            || t < sk.quickChangeUntil
            || sk.riposteTargetEntityId >= 0
            || sk.soloOffPiece != null
            || t <= sk.lastBootsDodgeSuccessAt + 40L
            || sk.singleUpkeepPaid - sk.singleUpkeepReclaimed > 1.0E-4
            || !s.emittedStatusCues.isEmpty();
      }
   }

   private static boolean isFrontGuarding(LivingEntity victim, Vec3 fromPos, boolean physical) {
      return frontGuardDamageFraction(victim, fromPos, physical) < 1.0;
   }

   private static double frontGuardDamageFraction(LivingEntity victim, Vec3 fromPos, boolean physical) {
      CombatState st = CombatState.peek(victim);
      double dx = fromPos.x - victim.getX();
      double dz = fromPos.z - victim.getZ();
      double arc = CombatTable.get().guard().arc();
      boolean shield = st != null && HitStun.shielded(victim) && CombatRules.faces(victim.getYHeadRot(), dx, dz, st.shieldArc);
      boolean front = CombatRules.faces(victim.getYHeadRot(), dx, dz, arc);
      boolean swordFront = victim instanceof ServerPlayer p && physical
         ? CombatRules.faces(victim.getYHeadRot(), dx, dz, CloverSwordGuard.physicalGuardArc(p, arc))
         : front;
      boolean sword = false;
      if (swordFront && victim instanceof ServerPlayer player) {
         DamageSource probe = physical
            ? player.damageSources().playerAttack(player)
            : new DamageSource(player.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(Combat.MOVE), player, player);
         sword = CloverSwordGuard.canDefend(player, probe);
      }

      if (shield || sword || front && HitStun.guarding(victim)) {
         return shield ? st.shieldDamage : CombatTable.get().guard().damage();
      } else {
         return 1.0;
      }
   }

   private static void syncCooldownsFromDurable(ServerPlayer sp, LuckSkillRules.FighterSkills sk, long t) {
      sk.copperToeLockoutUntil = syncCd(sp, "luck_copper_toe", sk.copperToeLockoutUntil, t);
      sk.copperKnucklesLockoutUntil = syncCd(sp, "luck_copper_knuckles", sk.copperKnucklesLockoutUntil, t);
      sk.quickChangeLockoutUntil = syncCd(sp, "luck_quick_change", sk.quickChangeLockoutUntil, t);
      sk.sparkLockoutUntil = syncCd(sp, "luck_skipping_spark", sk.sparkLockoutUntil, t);
      sk.rainRunnerLockoutUntil = syncCd(sp, "luck_rain_runner", sk.rainRunnerLockoutUntil, t);
      sk.tooSlowLockoutUntil = syncCd(sp, "luck_too_slow", sk.tooSlowLockoutUntil, t);
      sk.counterbeatLockoutUntil = syncCd(sp, "luck_counterbeat", sk.counterbeatLockoutUntil, t);
      sk.riposteLockoutUntil = syncCd(sp, "luck_lightning_riposte", sk.riposteLockoutUntil, t);
      sk.dryGroundLockoutUntil = syncCd(sp, "luck_dry_ground", sk.dryGroundLockoutUntil, t);
      sk.liveGroundLockoutUntil = syncCd(sp, "luck_live_ground", sk.liveGroundLockoutUntil, t);
      sk.blueAfterglowLockoutUntil = syncCd(sp, "luck_blue_afterglow", sk.blueAfterglowLockoutUntil, t);
      sk.laughingRetreatLockoutUntil = syncCd(sp, "luck_laughing_retreat", sk.laughingRetreatLockoutUntil, t);
   }

   private static long syncCd(ServerPlayer sp, String family, long localUntil, long t) {
      int left = CloverSkills.cooldownLeft(sp, family);
      return left > 0 ? Math.max(localUntil, t + left) : localUntil;
   }

   private static void commitCooldownsToDurable(ServerPlayer sp, LuckSkillRules.FighterSkills sk, long t) {
      commitCd(sp, "luck_copper_toe", sk.copperToeLockoutUntil, t);
      commitCd(sp, "luck_copper_knuckles", sk.copperKnucklesLockoutUntil, t);
      commitCd(sp, "luck_quick_change", sk.quickChangeLockoutUntil, t);
      commitCd(sp, "luck_skipping_spark", sk.sparkLockoutUntil, t);
      commitCd(sp, "luck_rain_runner", sk.rainRunnerLockoutUntil, t);
      commitCd(sp, "luck_too_slow", sk.tooSlowLockoutUntil, t);
      commitCd(sp, "luck_counterbeat", sk.counterbeatLockoutUntil, t);
      commitCd(sp, "luck_lightning_riposte", sk.riposteLockoutUntil, t);
      commitCd(sp, "luck_dry_ground", sk.dryGroundLockoutUntil, t);
      commitCd(sp, "luck_live_ground", sk.liveGroundLockoutUntil, t);
      commitCd(sp, "luck_blue_afterglow", sk.blueAfterglowLockoutUntil, t);
      commitCd(sp, "luck_laughing_retreat", sk.laughingRetreatLockoutUntil, t);
   }

   private static void commitCd(ServerPlayer sp, String family, long localUntil, long t) {
      long rem = localUntil - t;
      if (rem > 0L && rem > CloverSkills.cooldownLeft(sp, family)) {
         CloverSkills.startCooldown(sp, family, (int)Math.min(2147483647L, rem));
      }
   }

   private static void sendSkillSfx(ServerPlayer caster, int sfxStep, Vec3 pos, long t) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         caster,
         new CloverLuckEventPayload(caster.getId(), "luck_melee", t, "skill_sfx", sfxStep, -1, caster.position(), pos, caster.getYRot(), t, 0),
         new CustomPacketPayload[0]
      );
   }

   static Map<String, String> sparkLeaderData(String hostMove, LuckSkillRules.PendingSpark spark, Vec3 casterEye) {
      Map<String, String> leaderData = new LinkedHashMap<>();
      leaderData.put("move", hostMove);
      leaderData.put("trigger", Integer.toString(spark.id));
      leaderData.put("primary", Integer.toString(spark.primaryEntityId));
      leaderData.put("target", Integer.toString(spark.targetEntityId));
      leaderData.put("limb", spark.contactLimb);
      leaderData.put("radius", fmt(spark.radius));
      leaderData.put("height", fmt(spark.height));
      leaderData.put("start", Long.toString(spark.start));
      leaderData.put("at", Long.toString(spark.at));
      leaderData.put("primaryX", fmt(spark.primaryX));
      leaderData.put("primaryY", fmt(spark.primaryY));
      leaderData.put("primaryZ", fmt(spark.primaryZ));
      leaderData.put("casterEyeX", fmt(casterEye.x));
      leaderData.put("casterEyeY", fmt(casterEye.y));
      leaderData.put("casterEyeZ", fmt(casterEye.z));
      return leaderData;
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.4f", v);
   }

   private static final class Cast {
      final CloverLuckCombat.State state;
      final CloverLuckKit.Page page;
      final String id;
      long start;
      final int castId;
      final SkillBuild build;
      final boolean gloved;
      boolean overcharged;
      final int flags;
      @Nullable
      Supplier<Vec3> directedAim;
      final List<CloverLuckEventPayload> history = new ArrayList<>();
      Vec3 origin;
      Vec3 aim;
      float yaw;
      long off = -1L;
      boolean committed;
      boolean ended;
      Vec3 dashStep = Vec3.ZERO;
      double dashRange;
      double dashDamage;
      int dashTicksDone;
      boolean blitzHit;
      final boolean[] orbFired = new boolean[3];
      final List<CloverLuckCombat.OrbBolt> bolts = new ArrayList<>();

      Cast(
         CloverLuckCombat.State s,
         String id,
         long start,
         int castId,
         SkillBuild build,
         boolean gloved,
         boolean overcharged,
         @Nullable Supplier<Vec3> directedAim
      ) {
         this.state = s;
         this.id = id;
         this.page = CloverLuckKit.page(id);
         this.start = start;
         this.castId = castId;
         this.build = build == null ? SkillBuild.EMPTY : build;
         this.gloved = gloved;
         this.overcharged = overcharged;
         this.flags = (gloved ? 1 : 0) | (overcharged ? 2 : 0);
         this.directedAim = directedAim;
         CloverLuckCombat.refreshAim(this);
      }

      void emit(String event, int step, @Nullable LivingEntity target, Vec3 point) {
         this.send(event, step, target, point, CloverLuckCombat.now(this.state.owner), this.flags);
      }

      void emit(String event, int step, @Nullable LivingEntity target, Vec3 point, int extraFlags) {
         this.send(event, step, target, point, CloverLuckCombat.now(this.state.owner), this.flags | extraFlags);
      }

      void send(String event, int step, @Nullable LivingEntity target, Vec3 point, long at, int payloadFlags) {
         CloverLuckEventPayload p = new CloverLuckEventPayload(
            this.state.owner.getId(), this.id, this.start, event, step, target == null ? -1 : target.getId(), this.origin, point, this.yaw, at, payloadFlags
         );
         if (!event.equals("dodge") && !event.equals("shove")) {
            this.history.add(p);
            CloverModeSyncRules.trimHistoryPreservingFounders(this.history, 24, CloverLuckEventPayload::event);
         }

         PacketDistributor.sendToPlayersTrackingEntityAndSelf(this.state.owner, p, new CustomPacketPayload[0]);
      }
   }

   public record FinisherDecision(
      long tick,
      long start,
      float yaw,
      double reach,
      int movementTarget,
      int committedProp,
      @Nullable LivingEntity primary,
      boolean landed,
      @Nullable Vec3 practiceContact,
      int stacks,
      boolean charged,
      List<LivingEntity> candidates
   ) {
   }

   @FunctionalInterface
   public interface FinisherObserver {
      void resolved(ServerPlayer var1, CloverLuckCombat.FinisherDecision var2);
   }

   private static final class Melee {
      int form;
      int step;
      CloverLuckKit.ComboStep def;
      long startTick;
      long hitTick;
      long chainTick;
      long endTick;
      boolean hitDone;
      boolean queued;
      float yaw;
      float queuedYaw;
      int targetId;
      int queuedTargetId;
      int queuedAimId = -1;
      int aimedPropId = -1;
      Vec3 forward = Vec3.ZERO;
      double originX;
      double originZ;
      int movedTicks;
      int totalMoveTicks;
      double heldTravel;
      boolean travelSettled;
      boolean hasClientPred;
      double clientPredX;
      double clientPredZ;
      SkillBuild build = SkillBuild.EMPTY;
   }

   private static final class OrbBolt {
      final int step;
      Vec3 pos;
      final Vec3 vel;
      double travelled;
      boolean done;
      ClashIndex.Piece piece;

      OrbBolt(int step, Vec3 pos, Vec3 vel) {
         this.step = step;
         this.pos = pos;
         this.vel = vel;
      }
   }

   @FunctionalInterface
   public interface PracticeBurstObserver {
      void hit(ServerPlayer var1, DrillProp var2, boolean var3);
   }

   public record PracticeSelection(
      String event,
      long stepStart,
      int form,
      int step,
      float yaw,
      double reach,
      int movementTarget,
      int requestedTarget,
      int committedProp,
      boolean triedFallback,
      int fallbackProp,
      int resolvedProp,
      boolean accepted
   ) {
   }

   public record QaSnapshot(
      boolean boots,
      boolean gloves,
      double strafePct,
      double retreatPct,
      boolean upkeepPaused,
      long upkeepFreeTicks,
      double singleUpkeepPaid,
      double singleUpkeepReclaimed,
      double bootsUpkeepPaid,
      double bootsUpkeepReclaimed,
      boolean cuffArmed,
      double cuffAbsorb,
      boolean quickChangeArmed,
      double quickChangeBonus,
      long dodgeReady,
      boolean ripostePending,
      int dodgeSuccessSeq,
      int dryDodgeSuccessSeq,
      int activeSparks
   ) {
   }

   private static final class State {
      final LivingEntity owner;
      final List<CloverLuckCombat.Cast> casts = new ArrayList<>();
      final Map<String, Long> cooldowns = new HashMap<>();
      @Nullable
      CloverLuckCombat.Cast boots;
      @Nullable
      CloverLuckCombat.Cast gloves;
      @Nullable
      CloverLuckCombat.Cast blitz;
      @Nullable
      CloverLuckCombat.Cast flicker;
      int staticStacks;
      long staticUntil;
      long shockedUntil;
      long busy;
      long whiffUntil;
      long zeroUpkeepUntil;
      long comboBridgeUntil;
      boolean guarding;
      long guardPressed = -1L;
      long dodgeEnd;
      long dodgeReady;
      long lastDodgeStep = -1L;
      long dodgeStartTick = -1L;
      long dodgePlantTick = -1L;
      Vec3 dodgeStartPos = Vec3.ZERO;
      Vec3 dodge = Vec3.ZERO;
      final Set<Integer> dodgeHitBy = new HashSet<>();
      @Nullable
      CloverLuckCombat.Melee melee;
      final LuckSkillRules.FighterSkills skills = new LuckSkillRules.FighterSkills();
      final List<LuckSkillRules.PendingSpark> sparks = new ArrayList<>();
      final Map<String, LuckSkillRules.ActiveStatusCue> emittedStatusCues = new LinkedHashMap<>();
      int nextSparkId = 1;
      boolean dispatchingDodge;
      long lastHostileHitTick = -1L;
      boolean lastHostileHitArea;
      int bareLastVictimId = -1;
      long bareLastTick = -1L;
      long bareGuardedBefore;

      State(LivingEntity owner) {
         this.owner = owner;
      }

      boolean hasBoots() {
         return this.boots != null && this.boots.off < 0L && !this.boots.ended;
      }

      boolean hasGloves() {
         return this.gloves != null && this.gloves.off < 0L && !this.gloves.ended;
      }

      boolean fullCharge() {
         return this.hasBoots() && this.hasGloves();
      }
   }

   private static final class VictimSlow {
      final LuckSkillRules.SlowState state = new LuckSkillRules.SlowState();
      double appliedAmount;
   }
}
