package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatSwings;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillSave;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.stats.CloverMana;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RevchiSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static boolean registered;
   private final Map<String, RevchiSkillQaDriver.PhaseMetrics> untaken = new HashMap<>();
   private final Map<String, RevchiSkillQaDriver.PhaseMetrics> taken = new HashMap<>();
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private final List<LivingEntity> extraMobs = new ArrayList<>();
   private Vec3 anchor = Vec3.ZERO;
   private long phaseStartTick;
   private long lastHandledServerTick = -1L;
   @Nullable
   private LivingEntity primaryActor;
   @Nullable
   private LivingEntity secondaryActor;
   private double peakSpeed;
   private double damageDelta;
   private double manaBeforeBeat;
   private double manaDelta;
   private double playerDmgTaken;
   private double hpBeforeBeat;
   private int rendBefore;
   private int rendAfter;
   private int observedReadDuration;
   private int observedPrimaryBindDur;
   private int observedSecondaryBindDur;
   private boolean observedRelayBound;
   private int relayLockoutAtCatch;
   private boolean ransomAccepted;
   private boolean wasBoundBeforeRansom;
   private boolean boundAfterRansom;
   private boolean sealedAfterRansom;
   private boolean secondaryMissObserved;
   private boolean stepA;
   private boolean stepB;
   private boolean stepC;
   private boolean stepD;
   private boolean stepE;
   private int baseRelayWarns;
   private int baseRelayCatches;
   private int baseRelayMisses;
   private int baseRelayBreaks;
   private int baseIronKnuckles;
   private int baseRansomCommits;
   @Nullable
   private volatile SkillCueState capturedCue;
   private int baseDebtProcs;
   private int baseTautWires;
   private double baseSkillProcs;

   private RevchiSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("revchi", new RevchiSkillQaDriver());
      }
   }

   @Override
   public boolean showEnemyBars(SkillTreeDef.Node node) {
      return "appraisers_eye".equals(node.id()) || "barbed_ledger".equals(node.id()) || "last_account".equals(node.id());
   }

   @Override
   public int maxWaitTicks(SkillTreeDef.Node node, boolean isTaken) {
      return 240;
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      String var2 = node.id();

      return switch (var2) {
         case "second_link" -> List.of(38, 42, 83, 86, 91, 103, 117);
         case "long_chain" -> List.of(52, 57, 73, 91);
         case "last_account" -> List.of(44, 48);
         case "appraisers_eye" -> List.of(27, 29);
         case "barbed_ledger" -> List.of(44, 46);
         case "careful_measure" -> List.of(96);
         case "loose_end" -> List.of(54, 56);
         default -> List.of();
      };
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      this.cleanupFixtures(level);
      this.resetPhaseTrackers();
      player.setGameMode(GameType.SURVIVAL);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.setDeltaMovement(Vec3.ZERO);
      player.clearFire();
      player.setShiftKeyDown(false);
      player.setLastClientInput(Input.EMPTY);
      player.invulnerableTime = 0;
      AttributeInstance playerKb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (playerKb != null) {
         playerKb.setBaseValue(0.0);
      }

      CloverCastService.cancel(player);
      CloverRevchiCombat.resetActorForQa(player);
      CloverRevchiCombat.resetActorForQa(target);
      clearAllCooldowns(player, target);
      this.anchor = player.position();
      this.clearTestLane(level, this.anchor, player, target, ally);
      prepareMob(target);
      placeMob(target, this.anchor.x, this.anchor.y, this.anchor.z + 8.0, 180.0F);
      this.primaryActor = target;
      this.secondaryActor = null;
      String var8 = node.id();
      switch (var8) {
         case "second_link":
         case "spare_loop":
         case "taut_wire":
         case "long_chain":
            this.primaryActor = this.spawnExtraHusk(level, this.anchor.x, this.anchor.y, this.anchor.z + 8.0, 180.0F);
            placeMob(target, this.anchor.x - 1.8, this.anchor.y, this.anchor.z + 8.6, 155.0F);
            this.secondaryActor = target;
            if ("spare_loop".equals(node.id())) {
               CloverMana.set(player, 50.0);
            } else {
               CloverMana.fill(player);
            }
            break;
         case "pay_out":
            this.primaryActor = this.spawnExtraHusk(level, this.anchor.x, this.anchor.y, this.anchor.z + 8.0, 180.0F);
            Vec3 feet = this.anchor.add(-2.52, 0.0, 8.56);
            BlockPos step = BlockPos.containing(feet);
            this.saveAndSet(level, step, Blocks.STONE_SLAB.defaultBlockState());
            this.saveAndSet(level, step.above(3), Blocks.STONE.defaultBlockState());
            double ground = CloverCastService.ground(level, feet.add(0.0, 1.0, 0.0));
            if (Math.abs(ground - (step.getY() + 0.5)) > 1.0E-6) {
               throw new IllegalStateException("Relay floor missed the slab beneath its ceiling: " + ground);
            }

            placeMob(target, feet.x, ground, feet.z, 155.0F);
            this.secondaryActor = target;
            CloverMana.fill(player);
            break;
         case "close_accounts":
         case "loose_end":
            CloverMana.set(player, 50.0);
            break;
         case "careful_measure":
            CloverMana.set(player, 70.0);
            break;
         case "long_shackle":
            placeMob(target, this.anchor.x, this.anchor.y, this.anchor.z + 17.0, 180.0F);
            CloverMana.fill(player);
            break;
         case "recoiling_chains":
            placeMob(target, this.anchor.x + 10.0, this.anchor.y, this.anchor.z + 8.0, 180.0F);
            CloverMana.fill(player);
            break;
         default:
            CloverMana.fill(player);
      }

      CloverAimServer.update(player, null, Vec3.ZERO);
      player.teleportTo(level, this.anchor.x, this.anchor.y, this.anchor.z, Set.of(), 0.0F, 0.0F, true);
      player.setYRot(0.0F);
      player.setXRot(0.0F);
      player.setYHeadRot(0.0F);
      player.setYBodyRot(0.0F);
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      this.capturedCue = null;
      this.phaseStartTick = player.level().getGameTime();
      this.lastHandledServerTick = -1L;
      this.snapshotCounters();
      this.baseSkillProcs = skillProcs(node.id());
      mc.execute(() -> {
         if (mc.player != null) {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(0.0F);
         }
      });
      String var7 = node.id();

      return switch (var7) {
         case "appraisers_eye" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "iron_knuckle" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "second_link" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield 45 + SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "close_accounts" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "hollow_rattle" -> {
            setClientKey(mc, player, RevchiSkillQaDriver.KeyKind.RIGHT, true);
            castRevchi(player, "revchi_pitless_viper");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "barbed_ledger" -> {
            castRevchi(player, "revchi_pitless_viper");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "spare_loop" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "vipers_due" -> {
            castRevchi(player, "revchi_pitless_viper");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "loose_end" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "pay_out" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "taut_wire" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "careful_measure" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield 8 + SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "long_chain" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "last_account" -> {
            castRevchi(player, "revchi_pitless_viper");
            yield SkillTreeScenario.primaryReviewMoment("revchi", node.id());
         }
         case "long_shackle", "recoiling_chains" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield CloverRevchiKit.binding().busyTo() + 2;
         }
         case "measured_cuts" -> {
            castRevchi(player, "revchi_pitless_viper");
            yield CloverRevchiKit.viper().finalAt() - 1;
         }
         case "festering_rend" -> {
            castRevchi(player, "revchi_pitless_viper");
            yield CloverRevchiKit.viper().finalAt() + 3;
         }
         case "collecting_interest" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield 68;
         }
         case "parting_cut" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield 52;
         }
         case "paid_in_full" -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield 48;
         }
         default -> {
            castRevchi(player, "revchi_iron_chain_binding");
            yield 30;
         }
      };
   }

   @Override
   public void onTick(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken, long elapsedTicks) {
      long now = player.level().getGameTime();
      if (now != this.lastHandledServerTick) {
         this.lastHandledServerTick = now;
         long age = now - this.phaseStartTick;
         Minecraft mc = Minecraft.getInstance();
         if ("appraisers_eye".equals(node.id()) && age >= 26L && age <= 31L || "barbed_ledger".equals(node.id()) && age >= 43L && age <= 48L) {
            int id = target.getId();
            mc.execute(
               () -> {
                  if (mc.level != null && mc.level.getEntity(id) instanceof LivingEntity captive) {
                     CloverRevchiStatus var10x = CloverRevchiStatus.of(captive);
                     CombatStatusMarks.Row marks = CombatStatusMarks.row(captive);
                     boolean extended = marks.cues().stream().anyMatch(c -> c.kind() == CombatStatusMarks.RimKind.EXTEND);
                     BlockClover.LOGGER
                        .info(
                           "Revchi HUD node={} taken={} castTick={} readAge={} duration={} rim={}",
                           new Object[]{node.id(), isTaken, age, mc.level.getGameTime() - var10x.manaReadStart(), var10x.manaReadDuration(), extended}
                        );
                  }
               }
            );
         }

         CloverAimServer.update(player, null, Vec3.ZERO);
         player.setYRot(0.0F);
         player.setXRot(0.0F);
         player.setYHeadRot(0.0F);
         player.setYBodyRot(0.0F);
         this.observedReadDuration = Math.max(this.observedReadDuration, CloverRevchiCombat.qaReadDuration(this.primaryActor));
         if (this.secondaryActor != null && CloverRevchiCombat.qaIsRelayBound(this.secondaryActor)) {
            if (!this.observedRelayBound) {
               this.relayLockoutAtCatch = CloverSkills.cooldownLeft(player, "revchi_second_link");
            }

            this.observedRelayBound = true;
            this.observedPrimaryBindDur = Math.max(this.observedPrimaryBindDur, CloverRevchiCombat.qaBindDuration(this.primaryActor));
            this.observedSecondaryBindDur = Math.max(this.observedSecondaryBindDur, CloverRevchiCombat.qaBindDuration(this.secondaryActor));
         }

         String var17 = node.id();
         switch (var17) {
            case "hollow_rattle":
               player.setLastClientInput(new Input(false, false, false, true, false, false, false));
               if (age >= 2L && age <= 18L) {
                  this.peakSpeed = Math.max(this.peakSpeed, CloverRevchiCombat.qaAppliedSpeed(player));
               }
               break;
            case "iron_knuckle":
               if (!this.stepA && age >= 40L) {
                  this.stepA = true;
                  player.teleportTo(player.level(), this.anchor.x, this.anchor.y, this.anchor.z + 6.3, Set.of(), 0.0F, 0.0F, true);
                  player.setYHeadRot(0.0F);
                  player.setYBodyRot(0.0F);
               }

               if (!this.stepB && age >= 44L) {
                  this.stepB = true;
                  double hpBefore = target.getHealth();
                  CombatSwings.meleeLand(player, 0, 0.0F, List.of(target), List.of(), true);
                  this.damageDelta = Math.max(0.0, hpBefore - target.getHealth());
               }
               break;
            case "second_link":
               if (this.secondaryActor != null) {
                  if (!this.stepA && age >= 33L) {
                     this.stepA = true;
                     placeMob(this.secondaryActor, this.anchor.x - 3.6, this.anchor.y, this.anchor.z + 8.6, 155.0F);
                  }

                  if (!this.stepB && age >= 43L) {
                     this.stepB = true;
                     this.secondaryMissObserved = CloverRevchiCombat.qaRelayMisses() - this.baseRelayMisses > 0
                        && !CloverRevchiCombat.qaIsRelayBound(this.secondaryActor);
                  }

                  if (!this.stepC && age >= 45L) {
                     this.stepC = true;
                     CloverCastService.cancel(player);
                     CloverRevchiCombat.resetActorForQa(player);
                     CloverRevchiCombat.resetActorForQa(this.primaryActor);
                     CloverRevchiCombat.resetActorForQa(this.secondaryActor);
                     clearAllCooldowns(player, target);
                     CloverMana.fill(player);
                     this.primaryActor.setHealth(this.primaryActor.getMaxHealth());
                     this.secondaryActor.setHealth(this.secondaryActor.getMaxHealth());
                     placeMob(this.primaryActor, this.anchor.x, this.anchor.y, this.anchor.z + 8.0, 180.0F);
                     placeMob(this.secondaryActor, this.anchor.x - 1.8, this.anchor.y, this.anchor.z + 8.6, 155.0F);
                     castRevchi(player, "revchi_iron_chain_binding");
                  }
               }
               break;
            case "close_accounts":
               if (!this.stepA && age >= 41L) {
                  this.stepA = true;
                  player.teleportTo(player.level(), this.anchor.x, this.anchor.y, this.anchor.z + 6.3, Set.of(), 0.0F, 0.0F, true);
                  player.setYHeadRot(0.0F);
                  player.setYBodyRot(0.0F);
                  CombatSwings.meleeLand(player, 0, 0.0F, List.of(target), List.of(), true);
               }

               if (!this.stepB && age >= 51L) {
                  this.stepB = true;
                  CombatSwings.meleeLand(player, 1, 0.0F, List.of(target), List.of(), true);
               }

               if (!this.stepC && age >= 61L) {
                  this.stepC = true;
                  CombatSwings.meleeLand(player, 2, 0.0F, List.of(target), List.of(), true);
               }

               if (!this.stepD && age >= 73L) {
                  this.stepD = true;
                  this.manaBeforeBeat = CloverMana.current(player);
                  CombatSwings.meleeLand(player, 4, 0.0F, List.of(target), List.of(), true);
                  this.manaDelta = CloverMana.current(player) - this.manaBeforeBeat;
               }
               break;
            case "spare_loop":
               if (!this.stepA && age >= 40L) {
                  this.stepA = true;
                  this.manaBeforeBeat = CloverMana.current(player);
               }

               if (!this.stepB && age >= 42L) {
                  this.stepB = true;
                  this.manaDelta = CloverMana.current(player) - this.manaBeforeBeat;
               }
               break;
            case "vipers_due":
               if (!this.stepA && age >= 43L) {
                  this.stepA = true;
                  this.hpBeforeBeat = target.getHealth();
               }

               if (!this.stepB && age >= 45L) {
                  this.stepB = true;
                  this.damageDelta = Math.max(0.0, this.hpBeforeBeat - target.getHealth());
               }
               break;
            case "loose_end":
               if (!this.stepA && age >= 47L) {
                  this.stepA = true;
                  this.wasBoundBeforeRansom = CloverRevchiCombat.qaIsBound(target);
               }

               if (!this.stepB && age >= 48L) {
                  this.stepB = true;
                  this.ransomAccepted = CloverSkills.tryCastSkillMove(player, "revchi_loose_end");
               }

               if (!this.stepC && age >= 55L) {
                  this.stepC = true;
                  this.manaDelta = CloverRevchiCombat.qaRansomCommits() > this.baseRansomCommits ? CloverRevchiCombat.qaLastRansomRefund() : 0.0;
                  this.boundAfterRansom = CloverRevchiCombat.qaIsBound(target);
                  this.sealedAfterRansom = CloverRevchiCombat.qaIsManaSealed(target);
               }
               break;
            case "taut_wire":
               if (!this.stepA && age >= 43L && this.secondaryActor != null) {
                  this.stepA = true;
                  Combat.strike(this.primaryActor, this.secondaryActor, new Strike(2.0F, 0, 0.0, Strike.Kind.MOVE, 0.0, null));
               }

               if (!this.stepB && age >= 44L && this.secondaryActor != null) {
                  this.stepB = true;
                  HitStun.breakout(this.secondaryActor);
               }

               if (!this.stepC && age >= 45L && this.secondaryActor != null) {
                  this.stepC = true;
                  HitStun.breakout(this.secondaryActor);
                  placeMob(this.secondaryActor, this.anchor.x, this.anchor.y, this.anchor.z + 1.5, 180.0F);
                  player.invulnerableTime = 0;
                  double hpBefore = player.getHealth();
                  Combat.strike(this.secondaryActor, player, Strike.hand(4.0, 0, 0.0));
                  this.playerDmgTaken = Math.max(0.0, hpBefore - player.getHealth());
               }
               break;
            case "careful_measure":
               if (!this.stepA && age >= 50L) {
                  this.stepA = true;
                  player.getCooldowns().removeCooldown(BlockClover.id("revchi_pitless_viper"));
                  castRevchi(player, "revchi_pitless_viper");
               }

               if (!this.stepB && age >= 78L) {
                  this.stepB = true;
                  placeMob(target, this.anchor.x, this.anchor.y, this.anchor.z + 13.0, 180.0F);
               }

               if (!this.stepC && age >= 90L) {
                  this.stepC = true;
                  placeMob(target, this.anchor.x, this.anchor.y, this.anchor.z + 8.0, 180.0F);
                  this.manaBeforeBeat = CloverMana.current(player);
               }

               if (!this.stepD && age >= 96L) {
                  this.stepD = true;
                  this.manaDelta = CloverMana.current(player) - this.manaBeforeBeat;
               }
               break;
            case "last_account":
               if (!this.stepA && age >= 18L) {
                  this.stepA = true;
                  setClientKey(mc, player, RevchiSkillQaDriver.KeyKind.SHIFT, true);
               }

               if (!this.stepB && age >= 27L) {
                  this.stepB = true;
                  setClientKey(mc, player, RevchiSkillQaDriver.KeyKind.SHIFT, false);
               }

               if (!this.stepC && age >= 43L) {
                  this.stepC = true;
                  this.hpBeforeBeat = target.getHealth();
                  this.rendBefore = CloverRevchiCombat.qaRendStacks(target);
               }

               if (!this.stepD && age >= 45L) {
                  this.stepD = true;
                  this.damageDelta = Math.max(0.0, this.hpBeforeBeat - target.getHealth());
                  this.rendAfter = CloverRevchiCombat.qaRendStacks(target);
               }
               break;
            case "measured_cuts":
               if (!this.stepA && age >= 1L) {
                  this.stepA = true;
                  this.hpBeforeBeat = target.getHealth();
               }

               this.damageDelta = Math.max(0.0, this.hpBeforeBeat - target.getHealth());
               break;
            case "festering_rend":
               if (!this.stepA && age >= CloverRevchiKit.viper().finalAt() + 1) {
                  this.stepA = true;
                  this.rendAfter = CloverRevchiCombat.qaRendStacks(target);
               }
               break;
            case "collecting_interest":
               int[] at = new int[]{41, 47, 53, 59, 65};

               for (int i = 0; i < at.length; i++) {
                  if (age == at[i]) {
                     if (i == 0) {
                        player.teleportTo(player.level(), this.anchor.x, this.anchor.y, this.anchor.z + 6.3, Set.of(), 0.0F, 0.0F, true);
                        player.setYHeadRot(0.0F);
                        player.setYBodyRot(0.0F);
                     }

                     target.invulnerableTime = 0;
                     CombatSwings.meleeLand(player, i % 5, 0.0F, List.of(target), List.of(), true);
                  }
               }
               break;
            case "parting_cut":
               if (!this.stepA && age >= 40L) {
                  this.stepA = true;
                  this.ransomAccepted = CloverSkills.tryCastSkillMove(player, "revchi_loose_end");
                  this.hpBeforeBeat = target.getHealth();
               }

               if (!this.stepB && age >= 49L) {
                  this.stepB = true;
                  this.damageDelta = Math.max(0.0, this.hpBeforeBeat - target.getHealth());
                  this.rendAfter = CloverRevchiCombat.qaRendStacks(target);
               }
               break;
            case "paid_in_full":
               if (!this.stepA && age >= 41L) {
                  this.stepA = true;
                  CloverRevchiCombat.setNpcManaForQa(target, 40.0);
                  player.teleportTo(player.level(), this.anchor.x, this.anchor.y, this.anchor.z + 6.3, Set.of(), 0.0F, 0.0F, true);
                  player.setYHeadRot(0.0F);
                  player.setYBodyRot(0.0F);
               }

               if (!this.stepB && age >= 45L) {
                  this.stepB = true;
                  target.invulnerableTime = 0;
                  double hpBefore = target.getHealth();
                  CombatSwings.meleeLand(player, 4, 0.0F, List.of(target), List.of(), true);
                  this.damageDelta = Math.max(0.0, hpBefore - target.getHealth());
               }
         }
      }
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      releaseAllKeys(mc, player);
      RevchiSkillQaDriver.PhaseMetrics m = this.samplePhaseMetrics(player, target, node);
      if (isTaken) {
         this.taken.put(node.id(), m);
      } else {
         this.untaken.put(node.id(), m);
      }
   }

   @Override
   public void onCaptureFrame(Minecraft mc, SkillTreeDef.Node node, boolean takenPhase) {
      if (takenPhase && this.capturedCue == null && mc.player != null) {
         String expected = cueKindFor(node.id());
         if (expected != null) {
            for (SkillCueState cue : ClientSkills.cues(mc.player.getId())) {
               if (expected.equals(cue.kind()) && cue.from() >= this.phaseStartTick) {
                  this.capturedCue = cue;
                  return;
               }
            }
         }
      }
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      releaseAllKeys(mc, player);
      RevchiSkillQaDriver.PhaseMetrics base = this.untaken.getOrDefault(node.id(), RevchiSkillQaDriver.PhaseMetrics.EMPTY);
      RevchiSkillQaDriver.PhaseMetrics cur = this.taken.getOrDefault(node.id(), RevchiSkillQaDriver.PhaseMetrics.EMPTY);
      SkillCueState cue = this.capturedCue;
      boolean cueSeen = cue != null;
      boolean cueOwn = cue != null && cue.own();
      this.cleanupFixtures(player.level());
      String var13 = node.id();

      return switch (var13) {
         case "appraisers_eye" -> check(
            base.readDuration() == 160 && cur.readDuration() == 200, "appraisers_eye readTicks base=" + base.readDuration() + " taken=" + cur.readDuration()
         );
         case "iron_knuckle" -> check(
            cur.damageDelta() - base.damageDelta() >= 0.95 && cur.ironKnuckles() > base.ironKnuckles() && cur.lockoutLeft() > 160 && cueSeen && !cueOwn,
            "iron_knuckle dmg base="
               + fmt(base.damageDelta())
               + " taken="
               + fmt(cur.damageDelta())
               + " procs="
               + cur.ironKnuckles()
               + " cd="
               + cur.lockoutLeft()
               + " cue="
               + cueSeen
         );
         case "second_link" -> {
            String wallCheck = this.verifyTerrainWallBlocksLos(player);
            yield check(
               base.relayCatches() == 0
                  && cur.relayWarns() > 0
                  && cur.relayCatches() > 0
                  && cur.primaryBindDur() == 50
                  && cur.secondaryBindDur() == 16
                  && cur.secondaryRelayBound()
                  && cur.secondaryMissObserved()
                  && cur.lockoutLeft() > 180
                  && wallCheck == null,
               "second_link 50/16="
                  + cur.primaryBindDur()
                  + "/"
                  + cur.secondaryBindDur()
                  + " catches="
                  + cur.relayCatches()
                  + " missCheck="
                  + cur.secondaryMissObserved()
                  + " cd="
                  + cur.lockoutLeft()
                  + (wallCheck == null ? " wallLOS=OK" : " wallFail=" + wallCheck)
            );
         }
         case "close_accounts" -> check(
            cur.manaDelta() - base.manaDelta() >= 1.9 && cur.lockoutLeft() > 160 && cueSeen && !cueOwn,
            "close_accounts manaDelta base=" + fmt(base.manaDelta()) + " taken=" + fmt(cur.manaDelta()) + " cd=" + cur.lockoutLeft() + " cue=" + cueSeen
         );
         case "hollow_rattle" -> check(
            Math.abs(base.peakSpeed() - 0.7) < 0.02 && Math.abs(cur.peakSpeed() - 1.0) < 0.02,
            "hollow_rattle walk base=" + fmt(base.peakSpeed()) + " taken=" + fmt(cur.peakSpeed())
         );
         case "barbed_ledger" -> check(
            base.readDuration() == 160 && cur.readDuration() == 192, "barbed_ledger readTicks base=" + base.readDuration() + " taken=" + cur.readDuration()
         );
         case "spare_loop" -> check(
            cur.manaDelta() - base.manaDelta() >= 2.9 && cur.lockoutLeft() > 180 && cueSeen && !cueOwn,
            "spare_loop manaDelta base=" + fmt(base.manaDelta()) + " taken=" + fmt(cur.manaDelta()) + " cd=" + cur.lockoutLeft() + " cue=" + cueSeen
         );
         case "vipers_due" -> check(
            cur.damageDelta() - base.damageDelta() >= 1.4 && cur.debtProcs() > base.debtProcs() && cur.lockoutLeft() > 160 && cueSeen && !cueOwn,
            "vipers_due dmg base="
               + fmt(base.damageDelta())
               + " taken="
               + fmt(cur.damageDelta())
               + " debtProcs="
               + cur.debtProcs()
               + " cd="
               + cur.lockoutLeft()
               + " cue="
               + cueSeen
         );
         case "loose_end" -> check(
            !base.ransomAccepted()
               && cur.ransomAccepted()
               && cur.wasBoundBeforeRansom()
               && !cur.boundAfterRansom()
               && !cur.sealedAfterRansom()
               && base.manaDelta() == 0.0
               && Math.abs(cur.manaDelta() - 4.0) < 1.0E-6
               && cur.ransomCommits() == 1
               && cur.lockoutLeft() > 180
               && cueSeen
               && !cueOwn,
            "loose_end accepted="
               + cur.ransomAccepted()
               + " freedBind="
               + !cur.boundAfterRansom()
               + " freedSeal="
               + !cur.sealedAfterRansom()
               + " mana="
               + fmt(cur.manaDelta() - base.manaDelta())
               + " cd="
               + cur.lockoutLeft()
               + " cue="
               + cueSeen
               + " own="
               + cueOwn
               + " wasBound="
               + cur.wasBoundBeforeRansom()
               + " commits="
               + cur.ransomCommits()
         );
         case "pay_out" -> {
            boolean gate = this.verifyDisabledRelay(player);
            yield check(
               !base.secondaryRelayBound()
                  && base.relayCatches() == 0
                  && cur.secondaryRelayBound()
                  && cur.secondaryBindDur() == 16
                  && cur.relayCatches() > 0
                  && gate,
               "pay_out horizontal=2.58b step=0.5b ceiling=3b baseBound="
                  + base.secondaryRelayBound()
                  + " takenBound="
                  + cur.secondaryRelayBound()
                  + " dur="
                  + cur.secondaryBindDur()
                  + " disabledGate="
                  + gate
            );
         }
         case "taut_wire" -> check(
            cur.relayBreaks() > 0
               && cur.tautWires() > 0
               && base.playerDmgTaken() - cur.playerDmgTaken() >= 1.4
               && cur.lockoutLeft() > 160
               && cueSeen
               && !cueOwn,
            "taut_wire breaks="
               + cur.relayBreaks()
               + " procs="
               + cur.tautWires()
               + " playerDmg base="
               + fmt(base.playerDmgTaken())
               + " taken="
               + fmt(cur.playerDmgTaken())
               + " cd="
               + cur.lockoutLeft()
               + " cue="
               + cueSeen
         );
         case "careful_measure" -> check(
            cur.manaAtFreeze() - base.manaAtFreeze() >= 2.8 && cur.lockoutLeft() > 220 && cueSeen && !cueOwn,
            "careful_measure mana base="
               + fmt(base.manaAtFreeze())
               + " taken="
               + fmt(cur.manaAtFreeze())
               + " diff="
               + fmt(cur.manaAtFreeze() - base.manaAtFreeze())
               + " cd="
               + cur.lockoutLeft()
               + " cue="
               + cueSeen
         );
         case "long_chain" -> check(
            base.primaryBindDur() == 50
               && base.secondaryBindDur() == 16
               && cur.primaryBindDur() == 36
               && cur.secondaryBindDur() == 22
               && cur.relayCatches() > 0,
            "long_chain hold base=" + base.primaryBindDur() + "/" + base.secondaryBindDur() + " taken=" + cur.primaryBindDur() + "/" + cur.secondaryBindDur()
         );
         case "last_account" -> check(
            base.rendAfter() == 3 && cur.rendAfter() == 1 && cur.damageDelta() - base.damageDelta() >= 2.2 && cur.lockoutLeft() > 160 && cueSeen && !cueOwn,
            "last_account rend base="
               + base.rendAfter()
               + " taken="
               + cur.rendAfter()
               + " convergence base="
               + fmt(base.damageDelta())
               + " taken="
               + fmt(cur.damageDelta())
               + " diff="
               + fmt(cur.damageDelta() - base.damageDelta())
               + " cd="
               + cur.lockoutLeft()
               + " cue="
               + cueSeen
         );
         case "long_shackle" -> check(
            !base.primaryBound() && cur.primaryBound(), "long_shackle foe at 17b bound base=" + base.primaryBound() + " taken=" + cur.primaryBound()
         );
         case "recoiling_chains" -> check(
            base.skillProcs() == 0 && cur.skillProcs() == 1 && !cur.primaryBound() && CloverRevchiCombat.qaLastRecoilCut() == 60,
            "recoiling_chains misses base=" + base.skillProcs() + " taken=" + cur.skillProcs() + " cut=" + CloverRevchiCombat.qaLastRecoilCut()
         );
         case "measured_cuts" -> check(
            base.skillProcs() == 0 && cur.skillProcs() == 3 && cur.damageDelta() - base.damageDelta() >= 2.7,
            "measured_cuts rakes base=" + fmt(base.damageDelta()) + " taken=" + fmt(cur.damageDelta()) + " bonusRakes=" + cur.skillProcs()
         );
         case "festering_rend" -> check(
            base.skillProcs() == 0 && cur.skillProcs() == 1 && cur.rendAfter() > 0 && cur.rendLeft() - base.rendLeft() == 40 && cueSeen && !cueOwn,
            "festering_rend rendLeft base=" + base.rendLeft() + " taken=" + cur.rendLeft() + " stacks=" + cur.rendAfter() + " cue=" + cueSeen
         );
         case "collecting_interest" -> check(
            base.skillProcs() == 0 && cur.skillProcs() == 12 && Math.abs(cur.manaDelta() - base.manaDelta()) < 1.0E-6 && cueSeen && !cueOwn,
            "collecting_interest drained base="
               + base.skillProcs()
               + " taken="
               + cur.skillProcs()
               + " revchiMana base="
               + fmt(base.manaDelta())
               + " taken="
               + fmt(cur.manaDelta())
               + " cue="
               + cueSeen
         );
         case "parting_cut" -> check(
            cur.ransomAccepted()
               && cur.skillProcs() == 1
               && base.skillProcs() == 0
               && cur.damageDelta() - base.damageDelta() >= 2.7
               && cur.rendAfter() >= 1
               && base.rendAfter() == 0
               && cueSeen
               && !cueOwn,
            "parting_cut dmg base="
               + fmt(base.damageDelta())
               + " taken="
               + fmt(cur.damageDelta())
               + " rend base="
               + base.rendAfter()
               + " taken="
               + cur.rendAfter()
               + " cue="
               + cueSeen
         );
         case "paid_in_full" -> {
            String lifecycle = verifySwapAndSaveRoundTrip(player);
            yield check(
               base.skillProcs() == 0
                  && cur.skillProcs() == 1
                  && cur.damageDelta() - base.damageDelta() >= 2.7
                  && cur.lockoutLeft() > 140
                  && cueSeen
                  && !cueOwn
                  && lifecycle == null,
               "paid_in_full finisher base="
                  + fmt(base.damageDelta())
                  + " taken="
                  + fmt(cur.damageDelta())
                  + " cd="
                  + cur.lockoutLeft()
                  + " cue="
                  + cueSeen
                  + (lifecycle == null ? " swap+saveRoundTrip=OK" : " lifecycleFail=" + lifecycle)
            );
         }
         default -> SkillTreeScenario.CheckOutcome.pass("ok");
      };
   }

   private RevchiSkillQaDriver.PhaseMetrics samplePhaseMetrics(ServerPlayer player, LivingEntity target, SkillTreeDef.Node node) {
      LivingEntity primary = this.primaryActor != null ? this.primaryActor : target;
      LivingEntity secondary = this.secondaryActor;
      int readDur = Math.max(this.observedReadDuration, CloverRevchiCombat.qaReadDuration(primary));
      int priBindDur = Math.max(this.observedPrimaryBindDur, CloverRevchiCombat.qaBindDuration(primary));
      int secBindDur = Math.max(this.observedSecondaryBindDur, secondary != null ? CloverRevchiCombat.qaBindDuration(secondary) : 0);
      boolean secBound = this.observedRelayBound || secondary != null && CloverRevchiCombat.qaIsRelayBound(secondary);
      String cdFamily = cooldownFamilyFor(node.id(), target);
      int cdLeft = cdFamily == null ? 0 : CloverSkills.cooldownLeft(player, cdFamily);
      if ("second_link".equals(node.id()) && this.observedRelayBound) {
         cdLeft = this.relayLockoutAtCatch;
      }

      return new RevchiSkillQaDriver.PhaseMetrics(
         this.peakSpeed,
         readDur,
         priBindDur,
         secBindDur,
         secBound,
         this.damageDelta,
         this.manaDelta,
         CloverMana.current(player),
         this.playerDmgTaken,
         this.rendBefore,
         this.rendAfter != 0 ? this.rendAfter : CloverRevchiCombat.qaRendStacks(target),
         this.ransomAccepted,
         this.wasBoundBeforeRansom,
         this.boundAfterRansom,
         this.sealedAfterRansom,
         CloverRevchiCombat.qaRelayWarns() - this.baseRelayWarns,
         CloverRevchiCombat.qaRelayCatches() - this.baseRelayCatches,
         CloverRevchiCombat.qaRelayMisses() - this.baseRelayMisses,
         CloverRevchiCombat.qaRelayBreaks() - this.baseRelayBreaks,
         CloverRevchiCombat.qaIronKnuckles() - this.baseIronKnuckles,
         CloverRevchiCombat.qaRansomCommits() - this.baseRansomCommits,
         CloverRevchiCombat.qaDebtProcs() - this.baseDebtProcs,
         CloverRevchiCombat.qaTautWires() - this.baseTautWires,
         (int)Math.round(skillProcs(node.id()) - this.baseSkillProcs),
         CloverRevchiCombat.qaIsBound(primary),
         CloverRevchiCombat.qaRendLeft(target),
         cdLeft,
         this.secondaryMissObserved
      );
   }

   @Nullable
   private static String cooldownFamilyFor(String nodeId, LivingEntity target) {
      return switch (nodeId) {
         case "iron_knuckle" -> "revchi_iron_knuckle";
         case "second_link" -> "revchi_second_link";
         case "close_accounts" -> "revchi_close_accounts";
         case "spare_loop" -> "revchi_spare_loop";
         case "vipers_due", "last_account" -> "revchi_debt";
         case "loose_end" -> "revchi_loose_end";
         case "taut_wire" -> "revchi_taut_wire";
         case "careful_measure" -> "revchi_careful_measure";
         case "paid_in_full" -> "revchi_paid_in_full";
         default -> null;
      };
   }

   private static double skillProcs(String nodeId) {
      return switch (nodeId) {
         case "recoiling_chains" -> CloverRevchiCombat.qaRecoils();
         case "measured_cuts" -> CloverRevchiCombat.qaMeasuredCuts();
         case "festering_rend" -> CloverRevchiCombat.qaFesterings();
         case "collecting_interest" -> CloverRevchiCombat.qaInterestDrained();
         case "parting_cut" -> CloverRevchiCombat.qaPartingCuts();
         case "paid_in_full" -> CloverRevchiCombat.qaPaidInFull();
         default -> 0.0;
      };
   }

   @Nullable
   private static String cueKindFor(String nodeId) {
      return switch (nodeId) {
         case "iron_knuckle" -> "iron_knuckle";
         case "close_accounts" -> "close_accounts_refund";
         case "spare_loop" -> "spare_loop_refund";
         case "vipers_due" -> "vipers_due";
         case "loose_end" -> "loose_release";
         case "festering_rend" -> "festering_rend";
         case "collecting_interest" -> "collecting_interest";
         case "parting_cut" -> "parting_cut";
         case "taut_wire" -> "taut_wire";
         case "careful_measure" -> "careful_measure_refund";
         case "last_account" -> "last_account";
         case "paid_in_full" -> "paid_in_full";
         default -> null;
      };
   }

   @Nullable
   private String verifyTerrainWallBlocksLos(ServerPlayer player) {
      ServerLevel level = player.level();
      Vec3 from = new Vec3(this.anchor.x, this.anchor.y + 1.0, this.anchor.z + 8.0);
      Vec3 to = new Vec3(this.anchor.x - 1.8, this.anchor.y + 1.0, this.anchor.z + 8.6);
      BlockPos wallCenter = BlockPos.containing(this.anchor.x - 1.0, this.anchor.y, this.anchor.z + 8.3);

      String var11;
      try {
         if (!SpellClip.clear(level, from, to, player)) {
            return "open_air_not_clear";
         }

         for (int dz = -1; dz <= 1; dz++) {
            for (int dy = 0; dy <= 2; dy++) {
               this.saveAndSet(level, wallCenter.offset(0, dy, dz), Blocks.STONE.defaultBlockState());
            }
         }

         if (!SpellClip.clear(level, from, to, player)) {
            return null;
         }

         var11 = "stone_wall_did_not_block_los";
      } finally {
         this.cleanupFixtures(level);
      }

      return var11;
   }

   private boolean verifyDisabledRelay(ServerPlayer player) {
      int castId = CloverSkills.castId(this.phaseStartTick);
      if (CloverSkills.of(player).active("pay_out") && CloverSkills.ofCast(player, castId).active("second_link")) {
         Boolean previous = CloverSkills.runtimeOverride();

         boolean var4;
         try {
            CloverSkills.setRuntimeOverride(false);
            var4 = CloverSkills.of(player).isEmpty() && CloverSkills.ofCast(player, castId).isEmpty();
         } finally {
            CloverSkills.setRuntimeOverride(previous);
         }

         return var4;
      } else {
         return false;
      }
   }

   @Nullable
   private static String verifySwapAndSaveRoundTrip(ServerPlayer player) {
      int cdBefore = CloverSkills.cooldownLeft(player, "revchi_paid_in_full");
      if (cdBefore <= 100) {
         return "missing_paid_in_full_cd=" + cdBefore;
      } else {
         CloverGrimoires.Book yuno = CloverGrimoires.book("yuno");
         CloverGrimoires.Book revchi = CloverGrimoires.book("revchi");
         if (yuno != null && revchi != null) {
            ItemStack prevHand = player.getMainHandItem().copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(yuno));
            CloverPlayerGrimoire.bind(player, yuno);
            CloverSkills.onContextChanged(player);
            CloverRevchiCombat.tick();
            boolean swappedOff = !"revchi".equals(CloverSkills.of(player).book());
            boolean buffsCleared = !CloverRevchiCombat.qaHasTautWire(player);
            player.setItemInHand(InteractionHand.MAIN_HAND, prevHand);
            CloverPlayerGrimoire.bind(player, revchi);
            CloverSkills.onContextChanged(player);
            if (!swappedOff) {
               return "book_swap_did_not_switch";
            }

            if (!buffsCleared) {
               return "transient_buffs_leaked_after_swap";
            }

            if (CloverSkills.cooldownLeft(player, "revchi_paid_in_full") <= 100) {
               return "durable_cd_lost_after_swap";
            }
         }

         SkillSave saved = CloverSkills.saveOf(player);
         Optional<JsonElement> encoded = SkillSave.CODEC.codec().encodeStart(JsonOps.INSTANCE, saved).result();
         if (encoded.isEmpty()) {
            return "save_encode_failed";
         } else {
            Optional<SkillSave> decoded = SkillSave.CODEC.codec().parse(JsonOps.INSTANCE, encoded.get()).result();
            if (decoded.isEmpty()) {
               return "save_decode_failed";
            } else {
               SkillSave roundTripped = decoded.get();
               return roundTripped.books().equals(saved.books()) && roundTripped.cooldownUntil().equals(saved.cooldownUntil())
                  ? null
                  : "save_roundtrip_mismatch";
            }
         }
      }
   }

   private static void castRevchi(ServerPlayer player, String moveId) {
      CloverAimServer.update(player, null, Vec3.ZERO);
      player.setYRot(0.0F);
      player.setXRot(0.0F);
      player.setYHeadRot(0.0F);
      player.setYBodyRot(0.0F);
      CloverGrimoires.Book book = CloverGrimoires.book("revchi");
      if (book != null) {
         CloverCastService.tryCastSkillMove(player, book, moveId);
      }
   }

   private static void clearAllCooldowns(ServerPlayer player, LivingEntity target) {
      for (String family : new String[]{
         "revchi_second_link",
         "revchi_spare_loop",
         "revchi_iron_knuckle",
         "revchi_close_accounts",
         "revchi_debt",
         "revchi_loose_end",
         "revchi_loose_end",
         "revchi_taut_wire",
         "revchi_careful_measure",
         "revchi_paid_in_full"
      }) {
         CloverSkills.reduceCooldown(player, family, 10000);
      }

      player.getCooldowns().removeCooldown(BlockClover.id("revchi_iron_chain_binding"));
      player.getCooldowns().removeCooldown(BlockClover.id("revchi_pitless_viper"));
      player.getCooldowns().removeCooldown(BlockClover.id("revchi_loose_end"));
   }

   private void resetPhaseTrackers() {
      this.peakSpeed = 0.0;
      this.damageDelta = 0.0;
      this.manaBeforeBeat = 0.0;
      this.manaDelta = 0.0;
      this.playerDmgTaken = 0.0;
      this.hpBeforeBeat = 0.0;
      this.rendBefore = 0;
      this.rendAfter = 0;
      this.observedReadDuration = 0;
      this.observedPrimaryBindDur = 0;
      this.observedSecondaryBindDur = 0;
      this.observedRelayBound = false;
      this.relayLockoutAtCatch = 0;
      this.ransomAccepted = false;
      this.wasBoundBeforeRansom = false;
      this.boundAfterRansom = false;
      this.sealedAfterRansom = false;
      this.secondaryMissObserved = false;
      this.stepA = false;
      this.stepB = false;
      this.stepC = false;
      this.stepD = false;
      this.stepE = false;
   }

   private void snapshotCounters() {
      this.baseRelayWarns = CloverRevchiCombat.qaRelayWarns();
      this.baseRelayCatches = CloverRevchiCombat.qaRelayCatches();
      this.baseRelayMisses = CloverRevchiCombat.qaRelayMisses();
      this.baseRelayBreaks = CloverRevchiCombat.qaRelayBreaks();
      this.baseIronKnuckles = CloverRevchiCombat.qaIronKnuckles();
      this.baseRansomCommits = CloverRevchiCombat.qaRansomCommits();
      this.baseDebtProcs = CloverRevchiCombat.qaDebtProcs();
      this.baseTautWires = CloverRevchiCombat.qaTautWires();
   }

   private static void setClientKey(Minecraft mc, ServerPlayer player, RevchiSkillQaDriver.KeyKind kind, boolean down) {
      switch (kind) {
         case UP:
            player.setLastClientInput(down ? new Input(true, false, false, false, false, false, false) : Input.EMPTY);
            mc.execute(() -> mc.options.keyUp.setDown(down));
            break;
         case DOWN:
            player.setLastClientInput(down ? new Input(false, true, false, false, false, false, false) : Input.EMPTY);
            mc.execute(() -> mc.options.keyDown.setDown(down));
            break;
         case RIGHT:
            player.setLastClientInput(down ? new Input(false, false, false, true, false, false, false) : Input.EMPTY);
            mc.execute(() -> mc.options.keyRight.setDown(down));
            break;
         case SHIFT:
            player.setShiftKeyDown(down);
            mc.execute(() -> mc.options.keyShift.setDown(down));
      }
   }

   private static void releaseAllKeys(Minecraft mc, ServerPlayer player) {
      player.setShiftKeyDown(false);
      player.setLastClientInput(Input.EMPTY);
      mc.execute(() -> {
         mc.options.keyUp.setDown(false);
         mc.options.keyDown.setDown(false);
         mc.options.keyLeft.setDown(false);
         mc.options.keyRight.setDown(false);
         mc.options.keyShift.setDown(false);
      });
   }

   private static void prepareMob(LivingEntity mob) {
      AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
      if (maxHp != null) {
         maxHp.setBaseValue(200.0);
      }

      AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kb != null) {
         kb.setBaseValue(1.0);
      }

      mob.setHealth(200.0F);
      mob.setDeltaMovement(Vec3.ZERO);
      mob.clearFire();
      mob.invulnerableTime = 0;
   }

   private LivingEntity spawnExtraHusk(ServerLevel level, double x, double y, double z, float yaw) {
      Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (mob == null) {
         throw new IllegalStateException("Failed to create Husk for Revchi QA");
      } else {
         mob.setNoAi(true);
         mob.setInvulnerable(false);
         mob.setPersistenceRequired();
         prepareMob(mob);
         placeMob(mob, x, y, z, yaw);
         level.addFreshEntity(mob);
         this.extraMobs.add(mob);
         return mob;
      }
   }

   private static void placeMob(LivingEntity mob, double x, double y, double z, float yaw) {
      mob.snapTo(x, y, z, yaw, 0.0F);
      mob.setYHeadRot(yaw);
      mob.setYBodyRot(yaw);
      mob.setDeltaMovement(Vec3.ZERO);
   }

   private void clearTestLane(ServerLevel level, Vec3 origin, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally) {
      BlockPos base = BlockPos.containing(origin.x, origin.y, origin.z);

      for (int dx = -4; dx <= 4; dx++) {
         for (int dy = 0; dy <= 3; dy++) {
            for (int dz = -1; dz <= 14; dz++) {
               BlockPos pos = base.offset(dx, dy, dz);
               BlockState state = level.getBlockState(pos);
               if (!state.isAir()) {
                  this.saveAndSet(level, pos, Blocks.AIR.defaultBlockState());
               }
            }
         }
      }

      AABB box = new AABB(origin, origin).inflate(18.0, 6.0, 18.0);

      for (Entity e : level.getEntitiesOfClass(Entity.class, box)) {
         if (e != player && e != target && e != ally && !this.extraMobs.contains(e) && !(e instanceof ServerPlayer)) {
            e.discard();
         }
      }
   }

   private void saveAndSet(ServerLevel level, BlockPos pos, BlockState state) {
      this.savedBlocks.putIfAbsent(pos, level.getBlockState(pos));
      level.setBlockAndUpdate(pos, state);
   }

   private void cleanupFixtures(ServerLevel level) {
      for (Entry<BlockPos, BlockState> entry : this.savedBlocks.entrySet()) {
         level.setBlockAndUpdate(entry.getKey(), entry.getValue());
      }

      this.savedBlocks.clear();

      for (LivingEntity mob : this.extraMobs) {
         CloverRevchiCombat.resetActorForQa(mob);
         if (mob.isAlive()) {
            mob.discard();
         }
      }

      this.extraMobs.clear();
   }

   private static SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private static enum KeyKind {
      UP,
      DOWN,
      RIGHT,
      SHIFT;
   }

   private record PhaseMetrics(
      double peakSpeed,
      int readDuration,
      int primaryBindDur,
      int secondaryBindDur,
      boolean secondaryRelayBound,
      double damageDelta,
      double manaDelta,
      double manaAtFreeze,
      double playerDmgTaken,
      int rendBefore,
      int rendAfter,
      boolean ransomAccepted,
      boolean wasBoundBeforeRansom,
      boolean boundAfterRansom,
      boolean sealedAfterRansom,
      int relayWarns,
      int relayCatches,
      int relayMisses,
      int relayBreaks,
      int ironKnuckles,
      int ransomCommits,
      int debtProcs,
      int tautWires,
      int skillProcs,
      boolean primaryBound,
      int rendLeft,
      int lockoutLeft,
      boolean secondaryMissObserved
   ) {
      static final RevchiSkillQaDriver.PhaseMetrics EMPTY = new RevchiSkillQaDriver.PhaseMetrics(
         1.0, 0, 0, 0, false, 0.0, 0.0, 0.0, 0.0, 0, 0, false, false, false, false, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 0, 0, false
      );
   }
}
