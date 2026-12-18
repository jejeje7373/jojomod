package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverYunoCombat;
import com.blockclover.combat.Combat;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverYunoKit;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillSave;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTrees;
import com.blockclover.stats.CloverMana;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team.Visibility;
import org.jspecify.annotations.Nullable;

public final class YunoSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static final String ALLY_TEAM = "yuno_qa_ally";
   private static final int RECAST_AT = 100;
   private static final int FALLING_LAND_SETTLE = 8;
   private static final int FIXED_CAST_DELAY = 100;
   private static final double LAB_TARGET = 10.0;
   private static boolean registered;
   private final Map<String, YunoSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<String, YunoSkillQaDriver.Metrics> taken = new HashMap<>();
   private final Map<Boolean, Double> splitDamage = new HashMap<>();
   private final Map<Boolean, Double> photographedPairDamage = new HashMap<>();
   private double hpBeforePair;
   private double splitPhotoEyeHeight;
   private double splitPhotoStep;
   private final Map<Boolean, String> splitKind = new HashMap<>();
   private final Map<Boolean, Double> huntedCrescentDamage = new HashMap<>();
   private double huntedHpBefore;
   private final String reviewCase = System.getenv().getOrDefault("CLOVER_QA_YUNO_CASE", "default");
   private final String comparisonMove = System.getenv().getOrDefault("CLOVER_QA_YUNO_COMPARISON_MOVE", "");
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private final List<LivingEntity> extraMobs = new ArrayList<>();
   @Nullable
   private Minecraft currentMc;
   @Nullable
   private LivingEntity extraFoe;
   @Nullable
   private LivingEntity attackerMob;
   private long castDelay;
   private boolean replayForWarning;
   @Nullable
   private YunoSkillQaDriver.Metrics impactSample;
   @Nullable
   private YunoSkillQaDriver.Metrics primarySample;
   private int primaryAge;
   private int sampleAge;
   private boolean allyDrifts;
   private final Set<Long> captureElapsed = new HashSet<>();
   private final List<Long> castAges = new ArrayList<>();
   private boolean primaryCastFired;
   private boolean primaryCastAccepted;
   private boolean secondaryCastFired;
   private boolean actionDone1;
   private boolean actionDone2;
   private volatile boolean sprintInWalk;
   private double targetStartHp;
   private double extraFoeStartHp;
   private Vec3 targetStartPos = Vec3.ZERO;
   private Vec3 aimTargetPoint = Vec3.ZERO;
   private double targetPeakY;
   private Vec3 playerStartPos = Vec3.ZERO;
   private Vec3 allyStartPos = Vec3.ZERO;
   private double allyBaseSpeed;
   private boolean arenaPrepared;
   private long visualCastStart;
   private long frozenCastAge;
   private String frozenWash = "";
   private double hit1Loss;
   private double hit2Loss;

   private SkillTreeDef.Node stagedNode(SkillTreeDef.Node purchased) {
      if (this.comparisonMove.isEmpty()) {
         return purchased;
      } else if (!Set.of("a_single_feather", "shepherds_wind").contains(purchased.id())) {
         throw new IllegalArgumentException("Yuno capstone comparison requires a level-ten node");
      } else {
         String var3 = this.comparisonMove;

         String host = switch (var3) {
            case "yuno_towering_tornado" -> "shepherds_wind";
            case "yuno_crescent_kamaitachi" -> "a_single_feather";
            default -> throw new IllegalArgumentException("Unknown Yuno capstone comparison page " + this.comparisonMove);
         };
         return SkillTrees.get("yuno").node(host);
      }
   }

   @Override
   public boolean expectVisualLayers(SkillTreeDef.Node node, boolean hasLayers) {
      boolean coveredLane = "clip_the_grass".equals(node.id()) && "cover".equals(this.reviewCase);
      return hasLayers && this.stagedNode(node).id().equals(node.id()) && !coveredLane;
   }

   private YunoSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("yuno", new YunoSkillQaDriver());
      }
   }

   @Override
   public int maxWaitTicks(SkillTreeDef.Node node, boolean isTaken) {
      return 260;
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      node = this.stagedNode(node);
      ServerLevel level = player.level();
      this.cleanupFixtures(level);
      if (!this.arenaPrepared) {
         prepareFlatArena(level, player.position());
         this.arenaPrepared = true;
      }

      this.extraFoe = null;
      this.attackerMob = null;
      this.castDelay = 0L;
      this.impactSample = null;
      this.primarySample = null;
      this.replayForWarning = false;
      this.allyDrifts = false;
      this.captureElapsed.clear();
      this.castAges.clear();
      this.visualCastStart = Long.MIN_VALUE;
      this.primaryCastFired = false;
      this.primaryCastAccepted = false;
      this.secondaryCastFired = false;
      this.actionDone1 = false;
      this.actionDone2 = false;
      if (isTaken) {
         this.sprintInWalk = false;
      }

      this.hit1Loss = 0.0;
      this.hit2Loss = 0.0;
      player.setGameMode(GameType.SURVIVAL);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.setDeltaMovement(Vec3.ZERO);
      player.setShiftKeyDown(false);
      player.setSprinting(false);
      player.setLastClientInput(Input.EMPTY);
      releaseMovementKeys(this.currentMc);
      CloverCastService.cancel(player);
      clearUnlockMoment(player);
      this.clearArenaClutter(level, player, target, ally);
      CloverYunoCombat.resetForQa(player);
      CloverYunoCombat.resetForQa(target);
      if (ally != null) {
         CloverYunoCombat.resetForQa(ally);
      }

      Combat.forgetKits(player);
      Combat.forgetKits(target);
      if (ally != null) {
         Combat.forgetKits(ally);
      }

      clearMoveCooldowns(player);
      CloverMana.fill(player);
      ensureAllyTeam(level, player, ally);
      AttributeInstance maxTargetHp = target.getAttribute(Attributes.MAX_HEALTH);
      if (maxTargetHp != null) {
         maxTargetHp.setBaseValue(200.0);
      }

      AttributeInstance targetArmor = target.getAttribute(Attributes.ARMOR);
      if (targetArmor != null) {
         targetArmor.setBaseValue(0.0);
      }

      target.setHealth(200.0F);
      target.setDeltaMovement(Vec3.ZERO);
      AttributeInstance kb = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kb != null) {
         kb.setBaseValue(1.0);
      }

      if ("split".equals(this.reviewCase) && target.getAttribute(Attributes.SCALE) != null) {
         target.getAttribute(Attributes.SCALE).setBaseValue(1.0);
         target.refreshDimensions();
      }

      if (ally != null) {
         AttributeInstance maxAllyHp = ally.getAttribute(Attributes.MAX_HEALTH);
         if (maxAllyHp != null) {
            maxAllyHp.setBaseValue(40.0);
         }

         ally.setHealth(40.0F);
         ally.setDeltaMovement(Vec3.ZERO);
      }

      Vec3 p = player.position();
      clearStaleFixtures(level, p);
      player.setYRot(0.0F);
      player.setXRot(0.0F);
      player.setYHeadRot(0.0F);
      player.setYBodyRot(0.0F);
      placeEntity(target, p.x, p.y, p.z + 8.0, 180.0F);
      if (ally != null) {
         placeEntity(ally, p.x + 2.2, p.y, p.z + 5.5, 180.0F);
      }

      String var11 = node.id();
      switch (var11) {
         case "needle_point":
            placeEntity(target, p.x, p.y, p.z + 8.0, 180.0F);
            this.extraFoe = this.spawnDummy(level, p.x + 0.65, p.y, p.z + 8.0, 1.0);
            break;
         case "back_to_the_wind":
            placeEntity(target, p.x, p.y, p.z + 8.0, 180.0F);
            this.attackerMob = this.spawnDummy(level, p.x, p.y, p.z + 2.5, 1.0);
            break;
         case "lingering_gale":
         case "tailwind_step":
         case "watch_my_back":
         case "falling_gale":
         case "rising_current":
            placeEntity(target, p.x, p.y, p.z + 10.0, 180.0F);
            this.labAlly(ally, p, 0.0, 1.3);
            this.allyDrifts = true;
            if ("tailwind_step".equals(node.id())) {
               this.placeSlopeSample(level, BlockPos.containing(p.x - 6.0, p.y, p.z + 4.0));
            }
            break;
         case "sweeping_sleeves":
         case "honing_wind":
         case "returning_crescent":
         case "swift_descent":
         case "hunted_prey":
            placeEntity(target, p.x, p.y, p.z + 10.0, 180.0F);
            this.labAlly(ally, p, 0.0, 1.3);
            this.huntedCrescentDamage.remove(isTaken);
            break;
         case "broad_crescent":
            placeEntity(target, p.x - 1.15, p.y, p.z + 10.0, 180.0F);
            this.labAlly(ally, p, 1.15, 4.0);
            break;
         case "clip_the_grass":
            String var20 = this.reviewCase;

            double distance = switch (var20) {
               case "base_edge" -> 15.5;
               case "out" -> 19.7;
               case "cover" -> 10.0;
               default -> 17.5;
            };
            placeEntity(target, p.x, p.y, p.z + distance, 180.0F);
            if (ally != null) {
               placeEntity(ally, p.x - 4.0, p.y, p.z + distance - 0.55, 180.0F);
            }

            if ("cover".equals(this.reviewCase)) {
               this.placeCover(level, BlockPos.containing(p.x, p.y, p.z + distance - 1.5));
            }
            break;
         case "a_single_feather":
            this.extraFoe = this.spawnDummy(level, p.x + 6.0, p.y, p.z + 8.0, 1.0);
            this.labAlly(ally, p, 0.0, 1.3);
            this.splitDamage.remove(isTaken);
            this.photographedPairDamage.remove(isTaken);
            this.splitKind.remove(isTaken);
            break;
         case "hawk_alone":
            placeEntity(target, p.x, p.y, p.z + 12.0, 180.0F);
            break;
         case "windward_friend":
            placeEntity(target, p.x, p.y, p.z + 10.0, 180.0F);
            if (ally != null) {
               placeEntity(ally, p.x - 1.3, p.y, p.z + 10.0 - 0.55, 180.0F);
            }
            break;
         case "shepherds_wind":
            String var15 = this.reviewCase;

            double offset = switch (var15) {
               case "out" -> 2.55;
               case "center" -> 0.0;
               default -> 2.1;
            };
            placeEntity(target, p.x - offset, p.y, p.z + 10.0, 180.0F);
            if (offset != 0.0) {
               this.extraFoe = this.spawnDummy(level, p.x, p.y, p.z + 10.0, 1.0);
            }

            this.labAlly(ally, p, offset, offset == 0.0 ? 1.3 : 4.0);
            this.allyDrifts = offset == 0.0;
            break;
         default:
            placeEntity(target, p.x, p.y, p.z + 8.0, 180.0F);
      }
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      String purchased = node.id();
      node = this.stagedNode(node);
      this.currentMc = mc;
      clearUnlockMoment(player);
      long now = player.level().getGameTime();
      long readyAt = CloverCastService.readyAt(player.getUUID());
      this.castDelay = readyAt > now ? Math.max(4L, readyAt - now + 2L) : 4L;
      List<Integer> extraAges = this.extraCaptureAges(purchased);
      if (!extraAges.isEmpty()) {
         if (this.castDelay > 100L) {
            throw new IllegalStateException("Yuno recovery " + this.castDelay + "t exceeds the fixed cast delay");
         }

         this.castDelay = 100L;
      }

      this.targetStartHp = target.getHealth();
      this.extraFoeStartHp = this.extraFoe == null ? 0.0 : this.extraFoe.getHealth();
      this.targetStartPos = target.position();
      this.targetPeakY = target.getY();
      this.playerStartPos = player.position();
      if (ally != null) {
         this.allyStartPos = ally.position();
         this.allyBaseSpeed = ally.getAttributeValue(Attributes.MOVEMENT_SPEED);
      }

      this.aimTargetPoint = this.initialAimPoint(player, target, node.id());
      this.aimAtPoint(player, this.aimTargetPoint, true);
      int captureTicks = this.captureAgeFor(purchased);
      this.primaryAge = captureTicks;
      this.sampleAge = ("returning_crescent".equals(node.id()) || "falling_gale".equals(node.id())) && !extraAges.isEmpty()
         ? extraAges.getLast()
         : captureTicks;
      this.replayForWarning = replaysForWarning(node.id(), captureTicks);
      long castAt = this.castDelay + (recasts(node.id(), captureTicks) ? 100 : 0);
      this.captureElapsed.add(castAt + captureTicks);

      for (int age : extraAges) {
         this.captureElapsed.add(castAt + age);
      }

      return (int)(castAt + captureTicks);
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      int primary = this.captureAgeFor(node.id());
      int castAt = 100 + (recasts(this.stagedNode(node).id(), primary) ? 100 : 0);
      return this.extraCaptureAges(node.id()).stream().map(age -> castAt + age).toList();
   }

   private static boolean replaysForWarning(String stagedId, int captureTicks) {
      return "shepherds_wind".equals(stagedId) && captureTicks < 45
         || ("clip_the_grass".equals(stagedId) || "broad_crescent".equals(stagedId)) && captureTicks < 35;
   }

   private static boolean recasts(String stagedId, int captureTicks) {
      return replaysForWarning(stagedId, captureTicks) || "a_single_feather".equals(stagedId);
   }

   @Override
   public void onTick(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken, long elapsedTicks) {
      node = this.stagedNode(node);
      if (!this.primaryCastFired) {
         this.aimAtPoint(player, this.aimTargetPoint, true);
         if (elapsedTicks < this.castDelay) {
            return;
         }

         this.firePrimaryCast(player, target, node.id());
      }

      if (this.primaryCastFired) {
         long age = elapsedTicks - this.castDelay;
         if (this.captureElapsed.contains(elapsedTicks)) {
            this.castAges.add(player.level().getGameTime() - this.visualCastStart);
         }

         String primaryMove = moveFor(node.id());
         boolean splitTrial = "a_single_feather".equals(node.id());
         if (splitTrial || this.replayForWarning) {
            if (splitTrial && age == 30L && this.extraFoe != null) {
               target.move(MoverType.SELF, new Vec3(4.0, 0.0, 0.0));
               placeEntity(this.extraFoe, this.targetStartPos.x, this.targetStartPos.y, this.targetStartPos.z, 180.0F);
            }

            if (age == 38L && splitTrial && this.extraFoe != null) {
               this.splitDamage.put(isTaken, this.extraFoeStartHp - this.extraFoe.getHealth());
               this.splitKind.put(isTaken, CloverYunoCombat.qaMetrics(player, ally).convergenceKind());
            }

            if (this.replayForWarning && age == ("yuno_towering_tornado".equals(primaryMove) ? 45 : 37)) {
               this.impactSample = this.sampleMetrics(player, target, ally, node.id());
            }

            if (age == 100L) {
               clearMoveCooldowns(player);
               CloverMana.fill(player);
               placeEntity(target, this.targetStartPos.x, this.targetStartPos.y, this.targetStartPos.z, 180.0F);
               target.setDeltaMovement(Vec3.ZERO);
               target.setHealth((float)this.targetStartHp);
               if ("center".equals(this.reviewCase) && "yuno_towering_tornado".equals(this.comparisonMove)) {
                  this.groundTornadoWitness(target);
                  this.aimTargetPoint = target.position().add(0.0, 1.1, 0.0);
               }

               if (this.extraFoe != null) {
                  Vec3 from = this.playerStartPos;
                  if (splitTrial) {
                     boolean split = "split".equals(this.reviewCase);
                     placeEntity(target, from.x, from.y, from.z + 10.0, 180.0F);
                     placeEntity(this.extraFoe, from.x + (split ? -2 : 30), from.y, from.z + 10.0, 180.0F);
                     if (split) {
                        this.labAlly(ally, from, 0.0, 4.0);
                        AttributeInstance scale = target.getAttribute(Attributes.SCALE);
                        if (scale != null) {
                           scale.setBaseValue(scale.getBaseValue() * 1.62 / target.getEyeHeight());
                           target.refreshDimensions();
                        }
                     }

                     this.aimTargetPoint = split ? target.position().add(0.0, 1.18, 0.0) : target.getBoundingBox().getCenter();
                  } else {
                     placeEntity(this.extraFoe, from.x, from.y, from.z + 10.0, 180.0F);
                  }

                  this.extraFoe.setDeltaMovement(Vec3.ZERO);
                  this.extraFoe.setHealth((float)this.extraFoeStartHp);
               }

               this.aimAtPoint(player, this.aimTargetPoint, true);
               this.primaryCastAccepted = this.castYuno(player, primaryMove) && this.primaryCastAccepted;
            }

            if (age == 122L && "center".equals(this.reviewCase) && "yuno_towering_tornado".equals(this.comparisonMove)) {
               this.groundTornadoWitness(target);
            }

            if (splitTrial) {
               if ("split".equals(this.reviewCase) && this.extraFoe != null) {
                  if (age == 117L) {
                     this.aimTargetPoint = this.extraFoe.position().add(0.0, 1.18, 0.0);
                  }

                  if (age == 121L) {
                     this.aimTargetPoint = target.position().add(0.0, 1.18, 0.0);
                  }

                  if (age == 132L) {
                     target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.0);
                  }
               }

               if (age == 132L) {
                  this.hpBeforePair = target.getHealth();
               }

               if (age == 133L) {
                  this.photographedPairDamage.put(isTaken, this.hpBeforePair - target.getHealth());
                  if ("split".equals(this.reviewCase) && this.hpBeforePair > target.getHealth()) {
                     Vec3 velocity = target.getDeltaMovement();
                     Vec3 before = target.position();
                     target.move(MoverType.SELF, new Vec3(velocity.x, 0.0, velocity.z));
                     target.setDeltaMovement(0.0, velocity.y, 0.0);
                     Vec3 after = target.position();
                     this.splitPhotoStep = after.distanceTo(before);
                     this.splitPhotoEyeHeight = target.getEyeHeight();
                     this.syncWitnessPosition(target, after);
                  }
               }
            }

            if (age >= 100L) {
               age -= 100L;
            }
         }

         if ("yuno_towering_tornado".equals(primaryMove) && age <= 24L) {
            this.aimAtPoint(player, this.aimTargetPoint, false);
         } else if ("yuno_crescent_kamaitachi".equals(primaryMove) && age <= 27L && !"sweeping_sleeves".equals(node.id())) {
            this.aimAtPoint(player, this.aimTargetPoint, false);
         } else if ("yuno_swift_white_hawk".equals(primaryMove) && age <= 39L) {
            this.aimAtPoint(player, this.aimTargetPoint, true);
         }

         if (age == this.sampleAge && !this.replayForWarning) {
            this.primarySample = this.sampleMetrics(player, target, ally, node.id());
         }

         if (this.allyDrifts && ally != null && age >= 25L && age <= 44L && "yuno_towering_tornado".equals(primaryMove)) {
            ally.move(MoverType.SELF, new Vec3(-this.allySide() * 0.08, 0.0, 0.0));
         }

         if (target.getY() > this.targetPeakY) {
            this.targetPeakY = target.getY();
         }

         if (this.extraFoe != null && this.extraFoe.getY() > this.targetPeakY && "shepherds_wind".equals(node.id())) {
            this.targetPeakY = this.extraFoe.getY();
         }

         ServerLevel level = player.level();
         String var21 = node.id();
         switch (var21) {
            case "falling_gale":
               Vec3 v = target.getDeltaMovement();
               if (age > 54L && !target.onGround() && v.lengthSqr() > 0.0) {
                  target.move(MoverType.SELF, v);
                  target.setDeltaMovement(v.x * 0.91, (v.y - 0.08) * 0.98, v.z * 0.91);
               }
               break;
            case "back_to_the_wind":
               if (age >= 24L && age <= 28L) {
                  this.holdBackpedal(player);
               } else if (age >= 29L && !this.actionDone1) {
                  this.releaseInputs(player);
               }

               if (age >= 30L && !this.actionDone1 && this.attackerMob != null) {
                  this.actionDone1 = true;
                  player.invulnerableTime = 0;
                  player.setHealth(player.getMaxHealth());
                  float before = player.getHealth();
                  player.hurtServer(level, level.damageSources().mobAttack(this.attackerMob), 16.0F);
                  this.hit1Loss = Math.max(0.0, (double)(before - player.getHealth()));
               }

               if (age >= 33L && this.actionDone1 && !this.actionDone2 && this.attackerMob != null) {
                  this.actionDone2 = true;
                  player.invulnerableTime = 0;
                  player.setHealth(player.getMaxHealth());
                  float before = player.getHealth();
                  player.hurtServer(level, level.damageSources().mobAttack(this.attackerMob), 16.0F);
                  this.hit2Loss = Math.max(0.0, (double)(before - player.getHealth()));
               }
               break;
            case "tailwind_step":
               if (age >= 24L && age <= 40L) {
                  this.holdStrafeRight(player);
               }
               break;
            case "watch_my_back":
               if (age == 30L && ally != null && !this.actionDone1) {
                  this.actionDone1 = true;
                  float face = (float)Math.toDegrees(Math.atan2(-(target.getX() - ally.getX()), target.getZ() - ally.getZ()));
                  ally.setYRot(face);
                  ally.setYHeadRot(face);
                  ally.setYBodyRot(face);
                  ally.swing(InteractionHand.MAIN_HAND, true);
                  target.invulnerableTime = 0;
                  float before = target.getHealth();
                  target.hurtServer(level, level.damageSources().mobAttack(ally), 10.0F);
                  this.hit1Loss = Math.max(0.0, (double)(before - target.getHealth()));
               }
               break;
            case "follow_the_draft":
               if (age >= 85L && !this.secondaryCastFired && level.getGameTime() >= CloverCastService.readyAt(player.getUUID())) {
                  this.secondaryCastFired = true;
                  CloverMana.fill(player);
                  Vec3 p = player.position();
                  placeEntity(target, p.x, p.y, p.z + 8.0, 180.0F);
                  target.setHealth(200.0F);
                  target.setDeltaMovement(Vec3.ZERO);
                  this.targetStartHp = target.getHealth();
                  player.setYRot(0.0F);
                  player.setXRot(0.0F);
                  player.setYHeadRot(0.0F);
                  player.setYBodyRot(0.0F);
                  this.aimTargetPoint = target.getBoundingBox().getCenter();
                  this.aimAtPoint(player, this.aimTargetPoint, true);
                  this.castYuno(player, "yuno_crescent_kamaitachi");
               } else if (this.secondaryCastFired && age <= 120L) {
                  this.aimAtPoint(player, this.aimTargetPoint, false);
               }
               break;
            case "sweeping_sleeves":
               if (age >= 10L && age <= 28L) {
                  this.holdStrafeRight(player);
                  Minecraft mc = this.currentMc;
                  if (mc != null && isTaken && age >= 12L && age <= 26L) {
                     mc.execute(() -> {
                        if (!ClientControlLock.blocksSprint()) {
                           this.sprintInWalk = true;
                        }
                     });
                  }
               }
               break;
            case "swift_descent":
               if (age >= 46L && age <= 51L) {
                  this.holdStrafeRight(player);
               } else if (age > 51L && !this.actionDone1) {
                  this.actionDone1 = true;
                  this.releaseInputs(player);
               }
               break;
            case "hunted_prey":
               int follow = huntedFollowAge();
               if (age == follow) {
                  CloverMana.fill(player);
                  clearMoveCooldowns(player);
                  Vec3 p = player.position();
                  placeEntity(target, p.x, p.y, p.z + 10.0, 180.0F);
                  target.setDeltaMovement(Vec3.ZERO);
                  this.labAlly(ally, p, 0.0, 1.3);
                  this.huntedHpBefore = target.getHealth();
                  this.aimTargetPoint = target.getBoundingBox().getCenter();
                  this.aimAtPoint(player, this.aimTargetPoint, true);
                  this.secondaryCastFired = this.castYuno(player, "yuno_crescent_kamaitachi");
               } else if (age > follow && age <= follow + 27) {
                  this.aimAtPoint(player, this.aimTargetPoint, false);
               }

               if (age == follow + moment("hunted_prey", 1)) {
                  this.huntedCrescentDamage.put(isTaken, this.secondaryCastFired ? this.huntedHpBefore - target.getHealth() : Double.NaN);
               }
               break;
            case "windward_friend":
               if (ally != null && age >= 25L && age <= 44L) {
                  ally.setYRot(180.0F);
                  ally.setYHeadRot(180.0F);
                  ally.setYBodyRot(180.0F);
                  double walk = ally.getAttributeValue(Attributes.MOVEMENT_SPEED) / this.allyBaseSpeed;
                  ally.move(MoverType.SELF, new Vec3(-0.08 * walk, -0.05, 0.0));
                  ally.setOnGround(true);
               }
         }
      }
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      node = this.stagedNode(node);
      this.frozenCastAge = player.level().getGameTime() - this.visualCastStart;
      this.frozenWash = "";

      for (SkillCueState cue : ClientSkills.cues(player.getId())) {
         if (cue.kind().endsWith("_heel_wash")) {
            this.frozenWash = this.frozenWash
               + " "
               + cue.kind()
               + "Age="
               + (player.level().getGameTime() - cue.from() + cue.number("clipAgeTicks", 0.0))
               + " data="
               + cue.data();
         }
      }

      YunoSkillQaDriver.Metrics sampled = this.replayForWarning
         ? this.impactSample
         : (this.primarySample != null ? this.primarySample : this.sampleMetrics(player, target, ally, node.id()));
      if (sampled != null && this.primaryCastAccepted) {
         if (isTaken) {
            this.taken.put(node.id(), sampled);
         } else {
            this.untaken.put(node.id(), sampled);
         }
      } else {
         throw new IllegalStateException("Yuno QA did not observe the staged cast for " + node.id());
      }
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      this.releaseInputs(player);
      String hostNode = this.stagedNode(node).id();
      YunoSkillQaDriver.Metrics base = this.untaken.get(hostNode);
      YunoSkillQaDriver.Metrics cur = this.taken.get(hostNode);
      if (base != null && cur != null && base.castAccepted() && cur.castAccepted()) {
         ServerLevel level = player.level();
         YunoSkillRules.Resolved rules = YunoSkillRules.Resolved.of(CloverSkills.of(player));
         double extraDamage = cur.targetHpLost() - base.targetHpLost();
         if (!hostNode.equals(node.id())) {
            this.cleanupFixtures(level);
            boolean ordinary = Math.abs(extraDamage) < 0.03 && cur.combat().convergenceKind() == null && !CloverSkills.of(player).active(hostNode);
            return this.check(
               ordinary,
               this.comparisonMove
                  + " with "
                  + node.id()
                  + " at cast tick "
                  + this.frozenCastAge
                  + ", hit HP "
                  + fmt(base.targetHpLost())
                  + "/"
                  + fmt(cur.targetHpLost())
            );
         } else {
            SkillTreeScenario.CheckOutcome var29;
            try {
               String ordinary = node.id();

               var29 = switch (ordinary) {
                  case "needle_point" -> this.check(
                     cur.castAccepted()
                        && Math.abs(extraDamage - rules.needleBonusHp()) < 0.03
                        && Math.abs(cur.extraFoeHpLost() - base.extraFoeHpLost()) <= 0.15,
                     "needle_point target hp base="
                        + fmt(base.targetHpLost())
                        + " taken="
                        + fmt(cur.targetHpLost())
                        + " foe2 base="
                        + fmt(base.extraFoeHpLost())
                        + " taken="
                        + fmt(cur.extraFoeHpLost())
                  );
                  case "back_to_the_wind" -> this.check(
                     cur.castAccepted()
                        && cur.combat().yieldingTriggers() >= 1
                        && base.hitLoss1() > 4.0
                        && Math.abs(cur.hitLoss1() - base.hitLoss1() * (1.0 - rules.backReducePct() / 100.0)) < 0.03
                        && Math.abs(cur.hitLoss2() - base.hitLoss1()) <= 0.15,
                     "back_to_the_wind hit1 base="
                        + fmt(base.hitLoss1())
                        + " taken="
                        + fmt(cur.hitLoss1())
                        + " hit2="
                        + fmt(cur.hitLoss2())
                        + " triggers="
                        + cur.combat().yieldingTriggers()
                  );
                  case "lingering_gale" -> {
                     int baseEnd = YunoSkillRules.tornadoEnd(YunoSkillRules.Resolved.EMPTY, true);
                     int takenEnd = YunoSkillRules.tornadoEnd(rules, true);
                     yield this.check(
                        cur.castAccepted()
                           && baseEnd <= this.primaryAge
                           && takenEnd > this.primaryAge
                           && Math.abs(extraDamage - rules.lingeringExtraPulsesPerFoe() * 6.0) < 0.03,
                        "lingering_gale hp base="
                           + fmt(base.targetHpLost())
                           + " taken="
                           + fmt(cur.targetHpLost())
                           + " funnelEnd base="
                           + baseEnd
                           + " taken="
                           + takenEnd
                     );
                  }
                  case "falling_gale" -> this.check(
                     cur.castAccepted()
                        && base.combat().fallingLandings() == 0
                        && cur.combat().fallingLandings() >= 1
                        && Math.abs(extraDamage - rules.fallingLandBonusHp()) < 0.03,
                     "falling_gale hp base="
                        + fmt(base.targetHpLost())
                        + " taken="
                        + fmt(cur.targetHpLost())
                        + " landings base="
                        + base.combat().fallingLandings()
                        + " taken="
                        + cur.combat().fallingLandings()
                  );
                  case "rising_current" -> {
                     int baseRise = YunoSkillRules.tornadoRise(YunoSkillRules.Resolved.EMPTY, true);
                     int takenRise = YunoSkillRules.tornadoRise(rules, true);
                     yield this.check(
                        cur.castAccepted()
                           && takenRise == baseRise - rules.risingEruptionTicksEarlier()
                           && takenRise <= this.primaryAge
                           && baseRise > this.primaryAge
                           && base.targetHpLost() < 0.03
                           && Math.abs(cur.targetHpLost() - 6.0) < 0.03,
                        "rising_current hp base="
                           + fmt(base.targetHpLost())
                           + " taken="
                           + fmt(cur.targetHpLost())
                           + " rise base="
                           + baseRise
                           + " taken="
                           + takenRise
                     );
                  }
                  case "tailwind_step" -> {
                     String slopeErr = this.verifySlopeGroundProbe(level, player);
                     yield this.check(
                        cur.castAccepted()
                           && base.combat().peakSpeed() <= 1.005
                           && cur.combat().peakSpeed() >= 1.11
                           && cur.playerMoved() > base.playerMoved() + 0.05
                           && cur.clientCuePresent()
                           && cur.washCuePresent()
                           && slopeErr == null,
                        "tailwind_step speed base="
                           + fmt(base.combat().peakSpeed())
                           + " taken="
                           + fmt(cur.combat().peakSpeed())
                           + " moved base="
                           + fmt(base.playerMoved())
                           + " taken="
                           + fmt(cur.playerMoved())
                           + " wash="
                           + cur.washCuePresent()
                           + (slopeErr == null ? " slope=OK" : " slopeErr=" + slopeErr)
                     );
                  }
                  case "second_turn" -> this.check(
                     cur.castAccepted() && Math.abs(extraDamage - rules.secondBonusHp()) < 0.03,
                     "second_turn 2-pulse hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
                  );
                  case "watch_my_back" -> this.check(
                     cur.castAccepted()
                        && base.hitLoss1() > 4.0
                        && base.combat().companionBoosts() == 0
                        && cur.combat().companionBoosts() >= 1
                        && Math.abs(cur.hitLoss1() - base.hitLoss1() * (1.0 + rules.watchAllyDamagePct() / 100.0)) < 0.05
                        && !base.clientCuePresent()
                        && cur.clientCuePresent(),
                     "watch_my_back ally blow base="
                        + fmt(base.hitLoss1())
                        + " taken="
                        + fmt(cur.hitLoss1())
                        + " boosts base="
                        + base.combat().companionBoosts()
                        + " taken="
                        + cur.combat().companionBoosts()
                        + " cue="
                        + cur.clientCuePresent()
                  );
                  case "follow_the_draft" -> this.check(
                     cur.castAccepted() && Math.abs(extraDamage - rules.draftBonusHp()) < 0.03,
                     "follow_the_draft crescent hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
                  );
                  case "sweeping_sleeves" -> {
                     SkillBuild empty = SkillBuild.EMPTY;
                     SkillBuild takenBuild = CloverSkills.of(player);
                     boolean b1Ok = Math.abs(CloverYunoKit.speed("yuno_crescent_kamaitachi", 28.0, empty) - 0.5) < 1.0E-6
                        && Math.abs(CloverYunoKit.speed("yuno_crescent_kamaitachi", 29.0, empty) - 1.0) < 1.0E-6
                        && Math.abs(CloverYunoKit.speed("yuno_crescent_kamaitachi", 28.0, takenBuild) - rules.sweepingWalkPct() / 100.0) < 1.0E-6
                        && Math.abs(CloverYunoKit.speed("yuno_crescent_kamaitachi", 29.0, takenBuild) - 1.0) < 1.0E-6;
                     yield this.check(
                        cur.castAccepted()
                           && b1Ok
                           && cur.playerMoved() > base.playerMoved() + 0.05
                           && cur.clientCuePresent()
                           && cur.washCuePresent()
                           && !this.sprintInWalk,
                        "sweeping_sleeves moved base="
                           + fmt(base.playerMoved())
                           + " taken="
                           + fmt(cur.playerMoved())
                           + " wash="
                           + cur.washCuePresent()
                           + " B1_to29="
                           + b1Ok
                           + " sprintFreed="
                           + this.sprintInWalk
                     );
                  }
                  case "honing_wind" -> {
                     double ramp = 0.0;

                     for (int earlier = 1; earlier < YunoSkillRules.CRESCENT_LAUNCH.length; earlier++) {
                        ramp += Math.min(earlier * rules.honingBonusPerHitHp(), rules.honingMaxBonusHp());
                     }

                     yield this.check(
                        cur.castAccepted()
                           && Math.abs(extraDamage - ramp) < 0.03
                           && base.combat().honingBonus() < 0.01
                           && Math.abs(cur.combat().honingBonus() - rules.honingMaxBonusHp()) < 0.01,
                        "honing_wind hp base="
                           + fmt(base.targetHpLost())
                           + " taken="
                           + fmt(cur.targetHpLost())
                           + " expectedRamp="
                           + fmt(ramp)
                           + " peakBonus="
                           + fmt(cur.combat().honingBonus())
                     );
                  }
                  case "returning_crescent" -> this.check(
                     cur.castAccepted()
                        && base.combat().returnLaunches() == 0
                        && cur.combat().returnLaunches() >= 1
                        && Math.abs(extraDamage - rules.returningDamageHp()) < 0.03,
                     "returning_crescent hp base="
                        + fmt(base.targetHpLost())
                        + " taken="
                        + fmt(cur.targetHpLost())
                        + " returns base="
                        + base.combat().returnLaunches()
                        + " taken="
                        + cur.combat().returnLaunches()
                  );
                  case "broad_crescent" -> this.check(
                     cur.castAccepted()
                        && Math.abs(extraDamage - 7.0) < 0.03
                        && Math.abs(YunoSkillRules.crescentRadius(rules, true, 3) - rules.broadPairWidthBlocks()) < 1.0E-6,
                     "broad_crescent hp base="
                        + fmt(base.targetHpLost())
                        + " taken="
                        + fmt(cur.targetHpLost())
                        + " pairReach="
                        + fmt(YunoSkillRules.crescentRadius(rules, true, 3))
                  );
                  case "clip_the_grass" -> {
                     boolean atLongEdge = !Set.of("base_edge", "out", "cover").contains(this.reviewCase);
                     boolean expectedHit = atLongEdge || "base_edge".equals(this.reviewCase);
                     boolean expectedBaseHit = "base_edge".equals(this.reviewCase);
                     String wallErr;
                     if ("cover".equals(this.reviewCase)) {
                        boolean blocked = !SpellClip.clear(level, player.getEyePosition(), target.getBoundingBox().getCenter(), player);
                        wallErr = blocked && untakenQuads > 0 && takenQuads > 0 ? null : "missing_cover_or_base_draw";
                     } else {
                        wallErr = this.verifyCrescentWallClipProbe(level, player);
                     }

                     yield this.check(
                        cur.castAccepted()
                           && base.targetHpLost() >= 6.5 == expectedBaseHit
                           && cur.targetHpLost() >= 6.5 == expectedHit
                           && cur.combat().horizonContact() == atLongEdge
                           && cur.clientCuePresent() == atLongEdge
                           && !cur.clientCueOwn()
                           && wallErr == null,
                        "clip_the_grass "
                           + this.reviewCase
                           + " baseHp="
                           + fmt(base.targetHpLost())
                           + " takenHp="
                           + fmt(cur.targetHpLost())
                           + " horizonCue="
                           + cur.clientCuePresent()
                           + (wallErr == null ? " wallClip=OK" : " wallErr=" + wallErr)
                     );
                  }
                  case "hawk_alone" -> this.check(
                     cur.castAccepted()
                        && Math.abs(base.targetHpLost() - 13.0) <= 0.25
                        && Math.abs(extraDamage - rules.hawkAloneBonusHp()) < 0.03
                        && untakenQuads > 0,
                     "hawk_alone hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost()) + " B4_baseQuads=" + untakenQuads
                  );
                  case "swift_descent" -> this.check(
                     cur.castAccepted()
                        && YunoSkillRules.hawkFreeTick(rules, true) == 56 - rules.swiftFreeTicksEarlier()
                        && base.playerDeltaX() - cur.playerDeltaX() > 0.05,
                     "swift_descent strafe dx base="
                        + fmt(base.playerDeltaX())
                        + " taken="
                        + fmt(cur.playerDeltaX())
                        + " freeTick="
                        + YunoSkillRules.hawkFreeTick(rules, true)
                  );
                  case "hunted_prey" -> {
                     double baseFollow = this.huntedCrescentDamage.getOrDefault(false, Double.NaN);
                     double takenFollow = this.huntedCrescentDamage.getOrDefault(true, Double.NaN);
                     double boosted = (takenFollow - baseFollow) / rules.huntedBonusHp();
                     yield this.check(
                        cur.castAccepted()
                           && !base.targetHunted()
                           && base.combat().huntedMarks() == 0
                           && cur.targetHunted()
                           && cur.combat().huntedMarks() >= 1
                           && Math.abs(extraDamage) < 0.03
                           && cur.clientCuePresent()
                           && !cur.clientCueOwn()
                           && boosted > 0.99
                           && Math.abs(boosted - Math.round(boosted)) < 0.03,
                        "hunted_prey marked base="
                           + base.targetHunted()
                           + " taken="
                           + cur.targetHunted()
                           + " marks="
                           + cur.combat().huntedMarks()
                           + " hawkHp base="
                           + fmt(base.targetHpLost())
                           + " taken="
                           + fmt(cur.targetHpLost())
                           + " followCrescentAt="
                           + huntedFollowAge()
                           + " followHp base="
                           + fmt(baseFollow)
                           + " taken="
                           + fmt(takenFollow)
                           + " cue="
                           + cur.clientCuePresent()
                           + " public="
                           + !cur.clientCueOwn()
                     );
                  }
                  case "windward_friend" -> this.check(
                     cur.castAccepted()
                        && !base.combat().allyTailwindActive()
                        && cur.combat().allyTailwindActive()
                        && cur.combat().allyPeakSpeed() >= 1.21
                        && cur.allyMoved() > base.allyMoved() + 0.1
                        && !base.clientCuePresent()
                        && cur.clientCuePresent()
                        && cur.washCuePresent()
                        && !cur.clientCueOwn(),
                     "windward_friend cast="
                        + cur.castAccepted()
                        + " hp="
                        + fmt(cur.targetHpLost())
                        + " allyActive="
                        + cur.combat().allyTailwindActive()
                        + " allySpd="
                        + fmt(cur.combat().allyPeakSpeed())
                        + " moved="
                        + fmt(base.allyMoved())
                        + "/"
                        + fmt(cur.allyMoved())
                        + " cue="
                        + cur.clientCuePresent()
                        + " wash="
                        + cur.washCuePresent()
                  );
                  case "a_single_feather" -> {
                     double baseSplit = this.splitDamage.getOrDefault(false, Double.NaN);
                     double trainedSplit = this.splitDamage.getOrDefault(true, Double.NaN);
                     boolean splitOk = "split_cut".equals(this.splitKind.get(true))
                        && Math.abs(baseSplit - 7.0) < 0.03
                        && Math.abs(baseSplit - trainedSplit - rules.convergenceSplitLossHp()) < 0.03;
                     double ordinaryPair = this.photographedPairDamage.getOrDefault(false, Double.NaN);
                     double trainedPair = this.photographedPairDamage.getOrDefault(true, Double.NaN);
                     if ("split".equals(this.reviewCase)) {
                        yield this.check(
                           splitOk && !cur.clientCuePresent() && Math.abs(ordinaryPair - baseSplit) < 0.03 && Math.abs(trainedPair - trainedSplit) < 0.03,
                           "split at t"
                              + this.primaryAge
                              + " steered pair HP "
                              + fmt(ordinaryPair)
                              + "/"
                              + fmt(trainedPair)
                              + " intercepted pair HP "
                              + fmt(baseSplit)
                              + "/"
                              + fmt(trainedSplit)
                              + " split defender eye="
                              + fmt(this.splitPhotoEyeHeight)
                              + " step="
                              + fmt(this.splitPhotoStep)
                        );
                     }

                     yield this.check(
                        cur.castAccepted()
                           && Math.abs(ordinaryPair - 7.0) < 0.03
                           && Math.abs(trainedPair - ordinaryPair - rules.convergenceBonusHp()) < 0.03
                           && Math.abs(base.targetHpLost() - 12.0 - ordinaryPair) < 0.03
                           && Math.abs(cur.targetHpLost() - 12.0 - trainedPair) < 0.03
                           && "focused_cut".equals(cur.combat().convergenceKind())
                           && cur.clientCuePresent()
                           && !cur.clientCueOwn()
                           && splitOk,
                        "a_single_feather hp base="
                           + fmt(base.targetHpLost())
                           + " taken="
                           + fmt(cur.targetHpLost())
                           + " focusedPacket="
                           + fmt(ordinaryPair)
                           + "/"
                           + fmt(trainedPair)
                           + " hpBeforePair="
                           + fmt(this.hpBeforePair)
                           + " maxHp="
                           + fmt(target.getMaxHealth())
                           + " kind="
                           + cur.combat().convergenceKind()
                           + " cue="
                           + cur.clientCuePresent()
                           + " splitHp="
                           + fmt(baseSplit)
                           + "/"
                           + fmt(trainedSplit)
                     );
                  }
                  case "shepherds_wind" -> {
                     String lifecycleErr = verifySwapAndSaveCodec(player);
                     String ceilingErr = this.verifyLowCeilingProbe(level, player);
                     double baseLift = base.targetPeakY() - this.playerStartPos.y;
                     double takenLift = cur.targetPeakY() - this.playerStartPos.y;
                     boolean atCentre = "center".equals(this.reviewCase);
                     boolean outside = "out".equals(this.reviewCase);
                     yield this.check(
                        cur.castAccepted()
                           && base.targetHpLost() >= 5.5 == atCentre
                           && cur.targetHpLost() >= 5.5 == !outside
                           && takenLift < baseLift - 0.5
                           && takenLift <= 3.6
                           && untakenQuads > 0
                           && takenQuads > 0
                           && lifecycleErr == null
                           && ceilingErr == null,
                        "shepherds_wind rimHp base="
                           + fmt(base.targetHpLost())
                           + " taken="
                           + fmt(cur.targetHpLost())
                           + " lift base="
                           + fmt(baseLift)
                           + " taken="
                           + fmt(takenLift)
                           + " B2_quads="
                           + untakenQuads
                           + "/"
                           + takenQuads
                           + (ceilingErr == null ? " ceiling=OK" : " ceilingErr=" + ceilingErr)
                           + (lifecycleErr == null ? " bookSwap+saveCodec=OK" : " lifecycleErr=" + lifecycleErr)
                     );
                  }
                  default -> SkillTreeScenario.CheckOutcome.fail("No native Yuno assertion for " + node.id());
               };
            } finally {
               this.cleanupFixtures(level);
            }

            return var29;
         }
      } else {
         return SkillTreeScenario.CheckOutcome.fail("Missing taken or untaken cast for " + node.id());
      }
   }

   private void groundTornadoWitness(LivingEntity target) {
      Vec3 ground = this.playerStartPos.add(0.0, 0.0, 10.0);
      placeEntity(target, ground.x, ground.y, ground.z, 180.0F);
      target.setDeltaMovement(Vec3.ZERO);
      this.syncWitnessPosition(target, ground);
   }

   private void syncWitnessPosition(LivingEntity target, Vec3 position) {
      Minecraft mc = this.currentMc;
      if (mc != null) {
         int entityId = target.getId();
         mc.execute(() -> {
            Entity witness = mc.level == null ? null : mc.level.getEntity(entityId);
            if (witness != null) {
               witness.snapTo(position.x, position.y, position.z, 180.0F, 0.0F);
               witness.setOldPosAndRot();
            }
         });
      }
   }

   private int allySide() {
      return "mirror".equals(this.reviewCase) ? -1 : 1;
   }

   private void firePrimaryCast(ServerPlayer player, LivingEntity target, String nodeId) {
      this.primaryCastFired = true;
      this.targetStartHp = target.getHealth();
      if (this.extraFoe != null) {
         this.extraFoeStartHp = this.extraFoe.getHealth();
      }

      this.aimAtPoint(player, this.aimTargetPoint, false);
      String moveId = moveFor(nodeId);
      this.primaryCastAccepted = this.castYuno(player, moveId);
   }

   private Vec3 initialAimPoint(ServerPlayer player, LivingEntity target, String nodeId) {
      Vec3 p = player.position();

      return switch (nodeId) {
         case "clip_the_grass" -> "cover".equals(this.reviewCase) ? target.getBoundingBox().getCenter() : new Vec3(p.x, target.getY() + 1.18, p.z + 22.0);
         case "shepherds_wind" -> this.extraFoe != null ? this.extraFoe.getBoundingBox().getCenter() : new Vec3(p.x, p.y + 1.1, p.z + 10.0);
         case "broad_crescent" -> new Vec3(p.x, p.y + 1.1, p.z + 10.0);
         default -> target.getBoundingBox().getCenter();
      };
   }

   private void aimAtPoint(ServerPlayer player, Vec3 point, boolean syncClientCamera) {
      Vec3 eye = player.getEyePosition();
      Vec3 d = point.subtract(eye);
      double horiz = Math.hypot(d.x, d.z);
      float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
      float pitch = (float)Math.toDegrees(-Math.atan2(d.y, Math.max(1.0E-6, horiz)));
      player.setYRot(yaw);
      player.setYHeadRot(yaw);
      player.setYBodyRot(yaw);
      player.setXRot(pitch);
      CloverAimServer.update(player, point, eye);
      Minecraft mc = this.currentMc;
      if (syncClientCamera && mc != null) {
         mc.execute(() -> {
            if (mc.player != null) {
               mc.player.setYRot(yaw);
               mc.player.setXRot(pitch);
               mc.player.yRotO = yaw;
               mc.player.xRotO = pitch;
               mc.player.setYHeadRot(yaw);
            }
         });
      }
   }

   private static String moveFor(String nodeId) {
      return switch (nodeId) {
         case "sweeping_sleeves", "honing_wind", "returning_crescent", "clip_the_grass", "broad_crescent", "a_single_feather" -> "yuno_crescent_kamaitachi";
         case "hawk_alone", "swift_descent", "hunted_prey" -> "yuno_swift_white_hawk";
         default -> "yuno_towering_tornado";
      };
   }

   private int captureAgeFor(String purchasedId) {
      int override = Integer.getInteger("blockclover.qa.yunoCaptureAge", -1);
      if (override <= 0) {
         String env = System.getenv("CLOVER_QA_YUNO_AGE");
         if (env != null && !env.isBlank()) {
            try {
               override = Integer.parseInt(env.trim());
            } catch (NumberFormatException var5) {
            }
         }
      }

      if (override > 0) {
         return override;
      } else {
         return switch (purchasedId) {
            case "needle_point" -> 27;
            case "back_to_the_wind" -> 34;
            case "second_turn" -> 37;
            case "follow_the_draft" -> 120;
            case "hawk_alone" -> 48;
            default -> moment(purchasedId, this.variantIndex(purchasedId));
         };
      }
   }

   private boolean comparing(String purchasedId) {
      return !this.comparisonMove.isEmpty()
         && Set.of("a_single_feather", "shepherds_wind").contains(purchasedId)
         && !this.stagedNode(SkillTrees.get("yuno").node(purchasedId)).id().equals(purchasedId);
   }

   private int variantIndex(String purchasedId) {
      boolean split = "split".equals(this.reviewCase);
      if (this.comparing(purchasedId)) {
         int first = "a_single_feather".equals(purchasedId) ? 2 : 4;
         return first + ("yuno_towering_tornado".equals(this.comparisonMove) ? 2 : (split ? 1 : 0));
      } else {
         return switch (purchasedId) {
            case "clip_the_grass" -> {
               String var5 = this.reviewCase;
               switch (var5) {
                  case "base_edge":
                     yield 1;
                  case "out":
                     yield 2;
                  case "cover":
                     yield 3;
                  default:
                     yield 0;
               }
            }
            case "a_single_feather" -> split ? 1 : 0;
            case "shepherds_wind" -> "out".equals(this.reviewCase) ? 2 : 0;
            default -> 0;
         };
      }
   }

   private List<Integer> extraCaptureAges(String purchasedId) {
      String other = "a_single_feather".equals(purchasedId) ? "shepherds_wind" : "a_single_feather";
      List<Integer> ages = new ArrayList<>();
      if (this.comparing(purchasedId)) {
         ages.add(moment(other, this.variantIndex(purchasedId) + ("a_single_feather".equals(purchasedId) ? 2 : -2)));
      } else if ("returning_crescent".equals(purchasedId)) {
         ages.add(moment(purchasedId, 1));
      } else if ("falling_gale".equals(purchasedId)) {
         ages.add(moment(purchasedId, 0) + 8);
      } else if ("hunted_prey".equals(purchasedId)) {
         ages.add(huntedFollowAge() + moment(purchasedId, 1));
      } else if ("a_single_feather".equals(purchasedId)) {
         ages.add(moment(other, "split".equals(this.reviewCase) ? 5 : 4));
      } else if ("shepherds_wind".equals(purchasedId) && !"out".equals(this.reviewCase)) {
         if (!"center".equals(this.reviewCase)) {
            ages.add(moment(purchasedId, 1));
         }

         ages.add(moment(other, 4));
         ages.add(moment(purchasedId, 3));
      }

      int primary = this.captureAgeFor(purchasedId);
      return ages.stream().filter(a -> a > 0 && a != primary).distinct().sorted().toList();
   }

   private static int huntedFollowAge() {
      CloverGrimoires.Move hawk = CloverGrimoires.move("yuno_swift_white_hawk");
      if (hawk == null) {
         throw new IllegalStateException("Yuno Hawk move is not loaded");
      } else {
         return Math.max(56, CloverCastRules.cooldownTicks(hawk)) + 1;
      }
   }

   private static int moment(String nodeId, int variant) {
      List<Integer> moments = SkillTreeScenario.reviewMoments("yuno", nodeId);
      if (variant >= moments.size()) {
         throw new IllegalStateException("No reviewed moment " + variant + " for " + nodeId + " in " + moments);
      } else {
         return moments.get(variant);
      }
   }

   private static String expectedCueKind(String nodeId) {
      return switch (nodeId) {
         case "clip_the_grass" -> "extended_contact";
         case "a_single_feather" -> "focused_cut";
         case "watch_my_back" -> "companion_wind";
         default -> nodeId;
      };
   }

   private YunoSkillQaDriver.Metrics sampleMetrics(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, String nodeId) {
      double targetHpLost = Math.max(0.0, this.targetStartHp - target.getHealth());
      double extraHpLost = this.extraFoe == null ? 0.0 : Math.max(0.0, this.extraFoeStartHp - this.extraFoe.getHealth());
      double targetDeltaX = target.getX() - this.targetStartPos.x;
      double playerMoved = Math.hypot(player.getX() - this.playerStartPos.x, player.getZ() - this.playerStartPos.z);
      String wantCue = expectedCueKind(nodeId);
      boolean cuePresent = false;
      boolean cueOwn = false;
      boolean washPresent = false;
      List<SkillCueState> cues = new ArrayList<>(ClientSkills.cues(player.getId()));
      if (ally != null) {
         cues.addAll(ClientSkills.cues(ally.getId()));
      }

      for (SkillCueState c : cues) {
         if (wantCue.equals(c.kind())) {
            cuePresent = true;
            cueOwn = c.own();
         }

         if ("caster_heel_wash".equals(c.kind()) || "ally_heel_wash".equals(c.kind())) {
            washPresent = true;
         }
      }

      double allyMoved = ally == null ? 0.0 : ally.position().subtract(this.allyStartPos).horizontalDistance();
      return new YunoSkillQaDriver.Metrics(
         targetHpLost,
         extraHpLost,
         this.targetPeakY,
         targetDeltaX,
         this.hit1Loss,
         this.hit2Loss,
         playerMoved,
         player.getX() - this.playerStartPos.x,
         allyMoved,
         this.primaryCastAccepted,
         cuePresent,
         cueOwn,
         washPresent,
         CloverYunoCombat.hunted(player, target),
         CloverYunoCombat.qaMetrics(player, ally)
      );
   }

   private boolean castYuno(ServerPlayer player, String moveId) {
      CloverGrimoires.Book book = CloverGrimoires.book("yuno");
      player.getRandom().setSeed(19077L);
      if (book != null && CloverCastService.tryCastSkillMove(player, book, moveId)) {
         this.visualCastStart = player.level().getGameTime();
         return true;
      } else {
         return false;
      }
   }

   private static void clearMoveCooldowns(ServerPlayer player) {
      player.getCooldowns().removeCooldown(BlockClover.id("yuno_towering_tornado"));
      player.getCooldowns().removeCooldown(BlockClover.id("yuno_crescent_kamaitachi"));
      player.getCooldowns().removeCooldown(BlockClover.id("yuno_swift_white_hawk"));
      player.getCooldowns().removeCooldown(BlockClover.id("yuno_wind_blades_shower"));
   }

   private void holdStrafeRight(ServerPlayer player) {
      player.setSprinting(false);
      player.setLastClientInput(new Input(false, false, false, true, false, false, false));
      Minecraft mc = this.currentMc;
      if (mc != null) {
         mc.execute(() -> {
            mc.options.keyRight.setDown(true);
            mc.options.keyDown.setDown(false);
            mc.options.keySprint.setDown(false);
         });
      }
   }

   private void holdBackpedal(ServerPlayer player) {
      player.setSprinting(false);
      player.setLastClientInput(new Input(false, true, false, false, false, false, false));
      Minecraft mc = this.currentMc;
      if (mc != null) {
         mc.execute(() -> {
            mc.options.keyDown.setDown(true);
            mc.options.keyRight.setDown(false);
            mc.options.keySprint.setDown(false);
         });
      }
   }

   private void releaseInputs(ServerPlayer player) {
      player.setLastClientInput(Input.EMPTY);
      releaseMovementKeys(this.currentMc);
   }

   private static void releaseMovementKeys(@Nullable Minecraft mc) {
      if (mc != null) {
         mc.execute(() -> {
            mc.options.keyRight.setDown(false);
            mc.options.keyLeft.setDown(false);
            mc.options.keyDown.setDown(false);
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            mc.options.keyJump.setDown(false);
         });
      }
   }

   private static void aimAtEntity(ServerPlayer player, LivingEntity target) {
      Vec3 eye = player.getEyePosition();
      Vec3 mid = target.getBoundingBox().getCenter();
      Vec3 d = mid.subtract(eye);
      double horiz = Math.hypot(d.x, d.z);
      float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
      float pitch = (float)Math.toDegrees(-Math.atan2(d.y, Math.max(1.0E-6, horiz)));
      player.setYRot(yaw);
      player.setYHeadRot(yaw);
      player.setYBodyRot(yaw);
      player.setXRot(pitch);
   }

   private static void ensureAllyTeam(ServerLevel level, ServerPlayer player, @Nullable LivingEntity ally) {
      Scoreboard sb = level.getScoreboard();
      PlayerTeam team = sb.getPlayerTeam("yuno_qa_ally");
      if (team == null) {
         team = sb.addPlayerTeam("yuno_qa_ally");
      }

      team.setAllowFriendlyFire(false);
      team.setNameTagVisibility(Visibility.NEVER);
      sb.addPlayerToTeam(player.getScoreboardName(), team);
      if (ally != null) {
         sb.addPlayerToTeam(ally.getScoreboardName(), team);
      }
   }

   private LivingEntity spawnDummy(ServerLevel level, double x, double y, double z, double kbResist) {
      Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (mob == null) {
         throw new IllegalStateException("Failed to create Husk QA dummy");
      } else {
         mob.setNoAi(true);
         mob.setInvulnerable(false);
         mob.setPersistenceRequired();
         AttributeInstance maxHp = mob.getAttribute(Attributes.MAX_HEALTH);
         if (maxHp != null) {
            maxHp.setBaseValue(200.0);
         }

         AttributeInstance armor = mob.getAttribute(Attributes.ARMOR);
         if (armor != null) {
            armor.setBaseValue(0.0);
         }

         AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
         if (kb != null) {
            kb.setBaseValue(kbResist);
         }

         mob.setHealth(200.0F);
         placeEntity(mob, x, y, z, 180.0F);
         level.addFreshEntity(mob);
         this.extraMobs.add(mob);
         return mob;
      }
   }

   private static void placeEntity(LivingEntity e, double x, double y, double z, float yaw) {
      e.snapTo(x, y, z, yaw, 0.0F);
      e.setYHeadRot(yaw);
      e.setYBodyRot(yaw);
   }

   private void placeStoneWall(ServerLevel level, BlockPos center) {
      for (int dx = -2; dx <= 2; dx++) {
         for (int dy = 0; dy <= 3; dy++) {
            this.saveAndSet(level, center.offset(dx, dy, 0), Blocks.STONE.defaultBlockState());
         }
      }
   }

   private static void prepareFlatArena(ServerLevel level, Vec3 start) {
      BlockPos feet = BlockPos.containing(start.x, Math.round(start.y), start.z);

      for (int x = -18; x <= 18; x++) {
         for (int z = -14; z <= 32; z++) {
            BlockPos surface = feet.offset(x, -1, z);
            if (!level.getBlockState(surface).is(Blocks.GRASS_BLOCK)) {
               level.setBlockAndUpdate(surface, Blocks.GRASS_BLOCK.defaultBlockState());
            }

            for (int y = 0; y <= 14; y++) {
               BlockPos pos = feet.offset(x, y, z);
               if (!level.getBlockState(pos).isAir()) {
                  level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
               }
            }
         }
      }
   }

   private static void clearStaleFixtures(ServerLevel level, Vec3 p) {
      List<BlockPos> spots = new ArrayList<>();

      for (int dx = -2; dx <= 2; dx++) {
         for (int dy = 0; dy <= 3; dy++) {
            for (double z : new double[]{4.0, 5.0, 6.0, 8.5, 11.0}) {
               spots.add(BlockPos.containing(p.x + dx, p.y + dy, p.z + z));
            }
         }
      }

      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            spots.add(BlockPos.containing(p.x + 6.0 + dx, p.y + 3.0, p.z + 4.0 + dz));
         }
      }

      for (BlockPos pos : spots) {
         if (level.getBlockState(pos).is(Blocks.STONE)) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
         }
      }
   }

   private void labAlly(@Nullable LivingEntity ally, Vec3 p, double right, double separation) {
      if (ally != null) {
         placeEntity(ally, p.x - right - this.allySide() * separation, p.y, p.z + 10.0 - 0.55, 180.0F);
      }
   }

   private void placeCover(ServerLevel level, BlockPos center) {
      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = 0; dy <= 1; dy++) {
            this.saveAndSet(level, center.offset(dx, dy, 0), Blocks.STONE.defaultBlockState());
         }
      }
   }

   private void placeSlopeSample(ServerLevel level, BlockPos base) {
      BlockState stair = (BlockState)Blocks.STONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
      this.saveAndSet(level, base, stair);
      this.saveAndSet(level, base.offset(0, 0, 1), Blocks.STONE.defaultBlockState());
      this.saveAndSet(level, base.offset(0, 1, 1), stair);
   }

   private void saveAndSet(ServerLevel level, BlockPos pos, BlockState state) {
      this.savedBlocks.putIfAbsent(pos, level.getBlockState(pos));
      level.setBlockAndUpdate(pos, state);
   }

   private void cleanupFixtures(ServerLevel level) {
      for (Entry<BlockPos, BlockState> e : this.savedBlocks.entrySet()) {
         level.setBlockAndUpdate(e.getKey(), e.getValue());
      }

      this.savedBlocks.clear();

      for (LivingEntity mob : this.extraMobs) {
         if (mob.isAlive()) {
            CloverYunoCombat.resetForQa(mob);
            mob.discard();
         }
      }

      this.extraMobs.clear();
   }

   @Nullable
   private String verifyCrescentWallClipProbe(ServerLevel level, ServerPlayer player) {
      Vec3 from = player.getEyePosition();
      this.placeStoneWall(level, BlockPos.containing(from.x, player.getY(), from.z + 11.0));
      BlockHitResult hit = SpellClip.clip(level, from, from.add(0.0, 0.0, 16.5), player);
      this.cleanupFixtures(level);
      if (hit.getType() != Type.BLOCK) {
         return "crescent_ray_missed_stone_wall";
      } else {
         double dist = from.distanceTo(hit.getLocation());
         return dist < 12.0 ? null : "wall_clip_dist=" + fmt(dist);
      }
   }

   @Nullable
   private String verifySlopeGroundProbe(ServerLevel level, ServerPlayer player) {
      BlockPos probePos = BlockPos.containing(this.playerStartPos.x - 6.0, this.playerStartPos.y, this.playerStartPos.z + 5.0);
      double ground = CloverCastService.ground(level, new Vec3(probePos.getX() + 0.5, this.playerStartPos.y + 2.5, probePos.getZ() + 0.5));
      return ground >= this.playerStartPos.y + 1.0 ? null : "slope_ground=" + fmt(ground) + " baseY=" + fmt(this.playerStartPos.y);
   }

   @Nullable
   private String verifyLowCeilingProbe(ServerLevel level, ServerPlayer player) {
      Vec3 base = player.position();
      BlockPos roofCenter = BlockPos.containing(base.x + 6.0, base.y + 3.0, base.z + 4.0);

      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            this.saveAndSet(level, roofCenter.offset(dx, 0, dz), Blocks.STONE.defaultBlockState());
         }
      }

      LivingEntity probe = this.spawnDummy(level, roofCenter.getX() + 0.5, base.y, roofCenter.getZ() + 0.5, 1.0);
      probe.move(MoverType.SELF, new Vec3(0.0, 3.15, 0.0));
      double liftedY = probe.getY() - base.y;
      this.cleanupFixtures(level);
      return liftedY < 1.5 ? null : "low_ceiling_not_clipped_dy=" + fmt(liftedY);
   }

   private static void clearUnlockMoment(ServerPlayer player) {
      UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
      if (!marks.pending().isEmpty() || !marks.fresh().isEmpty()) {
         player.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), List.of(), List.of()));
      }

      PagePresentation.clear(player);
      CloverPages.refresh(player);
   }

   private void clearArenaClutter(ServerLevel level, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally) {
      player.removeData(CloverAttachments.ROAD_TRINKETS);
      RewardChestEntity standingChest = RewardChests.standing(player);
      if (standingChest != null) {
         standingChest.discard();
      }

      AABB box = player.getBoundingBox().inflate(24.0);

      for (Entity e : level.getEntities(player, box)) {
         if (!(e instanceof Player) && e != target && e != ally && !this.extraMobs.contains(e) && (e instanceof RewardChestEntity || e instanceof LivingEntity)
            )
          {
            e.discard();
         }
      }
   }

   @Nullable
   private static String verifySwapAndSaveCodec(ServerPlayer player) {
      CloverGrimoires.Book magna = CloverGrimoires.book("magna");
      CloverGrimoires.Book yuno = CloverGrimoires.book("yuno");
      if (magna != null && yuno != null) {
         ItemStack prevHand = player.getMainHandItem().copy();
         player.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(magna));
         CloverPlayerGrimoire.bind(player, magna);
         CloverSkills.onContextChanged(player);
         boolean swappedOff = !"yuno".equals(CloverSkills.of(player).book());
         player.setItemInHand(InteractionHand.MAIN_HAND, prevHand);
         CloverPlayerGrimoire.bind(player, yuno);
         CloverSkills.onContextChanged(player);
         boolean restored = "yuno".equals(CloverSkills.of(player).book()) && CloverSkills.of(player).active("shepherds_wind");
         if (!swappedOff) {
            return "swap_off_failed";
         }

         if (!restored) {
            return "swap_restore_failed";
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
            return roundTripped.books().equals(saved.books()) && roundTripped.cooldownUntil().equals(saved.cooldownUntil()) ? null : "save_roundtrip_mismatch";
         }
      }
   }

   private SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      detail = detail
         + " visualCase="
         + this.reviewCase
         + (this.comparisonMove.isEmpty() ? "" : " comparison=" + this.comparisonMove)
         + " castAge="
         + this.frozenCastAge
         + " castAgesAtFreezes="
         + this.castAges
         + this.frozenWash;
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private record Metrics(
      double targetHpLost,
      double extraFoeHpLost,
      double targetPeakY,
      double targetDeltaX,
      double hitLoss1,
      double hitLoss2,
      double playerMoved,
      double playerDeltaX,
      double allyMoved,
      boolean castAccepted,
      boolean clientCuePresent,
      boolean clientCueOwn,
      boolean washCuePresent,
      boolean targetHunted,
      CloverYunoCombat.QaMetrics combat
   ) {
   }
}
