package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class LotusSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static final String ALLY_TEAM = "lotus_qa_ally";
   private static final double STEP = 0.216;
   private static final Vec3 EDGE_FORWARD = new Vec3(-0.4, 0.0, Math.sqrt(0.84));
   private static final Vec3 EDGE_RIGHT = new Vec3(-EDGE_FORWARD.z, 0.0, EDGE_FORWARD.x);
   private static final String VARIANT = System.getProperty("blockclover.qa.variant", "");
   private static boolean registered;
   private final Map<String, LotusSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<String, LotusSkillQaDriver.Metrics> taken = new HashMap<>();
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private final List<LotusSkillQaDriver.Action> scheduled = new ArrayList<>();
   @Nullable
   private LivingEntity secondEnemy;
   @Nullable
   private LivingEntity tempAlly;
   private Vec3 playerOrigin = Vec3.ZERO;
   private double targetStartHp;
   private double secondStartHp;
   private double manaAfterCast;
   private double reducedHitMeasured;
   private long bindDuration;
   private boolean struggleReleased;
   private int sampledExposureDecay = -1;
   private boolean lastCastAccepted;
   private boolean tickHooked;

   private LotusSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("lotus", new LotusSkillQaDriver());
      }
   }

   private void ensureTickListener() {
      if (!this.tickHooked) {
         this.tickHooked = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!this.scheduled.isEmpty()) {
               long now = e.getServer().overworld().getGameTime();
               Iterator<LotusSkillQaDriver.Action> it = this.scheduled.iterator();

               while (it.hasNext()) {
                  LotusSkillQaDriver.Action a = it.next();
                  if (now >= a.atTick()) {
                     it.remove();
                     a.run().run();
                  }
               }
            }
         });
      }
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      this.ensureTickListener();
      ServerLevel level = player.level();
      this.scheduled.clear();
      this.restoreTempBlocks(level);
      this.discardExtras();
      LivingEntity activeAlly = ally;
      if (ally == null && "open_palm".equals(node.id())) {
         Villager spawned = (Villager)EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
         if (spawned != null) {
            spawned.setNoAi(true);
            spawned.setSilent(true);
            level.addFreshEntity(spawned);
            this.tempAlly = spawned;
            activeAlly = spawned;
         }
      }

      ensureAllyTeam(level, player, activeAlly);
      CloverCastService.cancel(player);
      CloverLotusCombat.clearForQa(player, target, activeAlly);
      CloverSkills.reduceCooldown(player, "lotus_shallow_breath", 1000);
      CloverSkills.reduceCooldown(player, "lotus_spare_a_breath", 1000);

      for (String page : CloverLotusKit.PAGES) {
         player.getCooldowns().removeCooldown(BlockClover.id(page));
      }

      boolean needsSurvival = isSurvivalNode(node.id());
      player.setGameMode(needsSurvival ? GameType.SURVIVAL : GameType.CREATIVE);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.setDeltaMovement(Vec3.ZERO);
      CloverMana.set(player, Math.min(CloverMana.max(player), 40.0));
      prepMob(target, 200.0F);
      if (activeAlly != null) {
         prepMob(activeAlly, 40.0F);
         activeAlly.setHealth(18.0F);
      }

      Vec3 pPos = player.position();
      this.playerOrigin = pPos;
      String id = node.id();
      switch (id) {
         case "long_reach":
         case "twisted_stem":
            if (!"alternate".equals(VARIANT)) {
               boolean reach = "long_reach".equals(id);
               Vec3 foe = pPos.add(EDGE_FORWARD.scale(reach ? 10.42 : 9.25)).add(EDGE_RIGHT.scale(reach ? 1.83 : 2.55));
               placeFacing(target, foe, pPos);
               if (activeAlly != null) {
                  placeFacing(activeAlly, pPos.add(6.0, 0.0, -3.0), foe);
               }

               this.aimAt(player, pPos.add(EDGE_FORWARD.scale(12.25)));
            } else if ("long_reach".equals(id)) {
               placeFacing(target, pPos.add(0.0, 0.0, 11.1), pPos);
               this.aimAt(player, pPos.add(0.0, 0.0, 9.25));
            } else {
               placeFacing(target, pPos.add(-2.6, 0.0, 6.0), pPos);
               this.aimAt(player, pPos.add(0.0, 0.0, 6.0));
            }
            break;
         case "spare_a_breath":
            placeFacing(target, pPos.add(0.0, 0.0, 12.0), pPos);
            this.aimAt(player, pPos.add(0.0, 0.0, 5.5));
            break;
         case "grey_furrow":
            Husk second = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            if (second != null) {
               second.setNoAi(true);
               second.setSilent(true);
               prepMob(second, 200.0F);
               placeFacing(second, pPos.add(0.7, 0.0, 5.5), pPos);
               level.addFreshEntity(second);
               this.secondEnemy = second;
            }

            placeFacing(target, pPos.add(-0.7, 0.0, 5.5), pPos);
            this.aimAt(player, pPos.add(0.0, 0.0, 5.5));
            break;
         case "bitter_crop":
            if ("ceiling".equals(VARIANT)) {
               this.buildCeiling(level, pPos, 2, 2, 8, -3, 3);
            }

            placeFacing(target, pPos.add(0.0, 0.0, 5.5), pPos);
            this.aimAt(player, pPos.add(0.0, 0.0, 5.5));
            break;
         case "seeping_cross":
         case "smoke_collapse":
         case "open_palm":
         case "smoke_at_my_back":
            Vec3 captive = pPos.add(-0.45, 0.0, 4.45);
            placeFacing(target, captive, pPos);
            if (activeAlly != null) {
               placeFacing(activeAlly, pPos.add(-2.25, 0.0, 4.45), "open_palm".equals(id) ? pPos : captive);
            }

            this.aimAt(player, pPos.add(-0.8, 0.0, 6.0));
            break;
         case "choking_return":
         case "evening_dew":
         case "soot_ribbon":
            placeFacing(target, pPos.add(0.0, 0.0, 6.0), pPos);
            this.aimAt(player, pPos.add(0.0, 0.0, 6.0));
            break;
         case "crosswind":
            place(target, pPos.x + 1.2, pPos.y, pPos.z + 6.0, 180.0F);
            this.aimAt(player, new Vec3(pPos.x + 1.2, pPos.y, pPos.z + 1.5));
            break;
         default:
            place(target, pPos.x, pPos.y, pPos.z + 5.5, 180.0F);
            if (ally != null) {
               place(ally, pPos.x + 5.0, pPos.y, pPos.z + 5.5, 90.0F);
            }

            this.aimAt(player, new Vec3(pPos.x, pPos.y, pPos.z + 5.5));
      }
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      long now = player.level().getGameTime();
      this.targetStartHp = target.getHealth();
      this.secondStartHp = this.secondEnemy != null ? this.secondEnemy.getHealth() : 0.0;
      this.reducedHitMeasured = 0.0;
      this.bindDuration = 0L;
      this.struggleReleased = false;
      this.sampledExposureDecay = -1;
      String id = node.id();
      String move = isCrossNode(id) ? "lotus_smoke_binding_cross_prison" : "lotus_smoke_garden";
      LivingEntity activeAlly = ally != null ? ally : this.tempAlly;
      if ("stitch_the_root".equals(id)) {
         this.lastCastAccepted = this.castLotusPage(player, "lotus_smoke_garden");
         this.manaAfterCast = CloverMana.current(player);
         this.schedule(now + 40L, () -> {
            player.getCooldowns().removeCooldown(BlockClover.id("lotus_smoke_binding_cross_prison"));
            this.castLotusPage(player, "lotus_smoke_binding_cross_prison");
         });
         return 70;
      } else {
         this.lastCastAccepted = this.castLotusPage(player, move);
         this.manaAfterCast = CloverMana.current(player);

         return switch (id) {
            case "sleeve_catch" -> 6;
            case "seeping_cross" -> 65;
            case "spare_a_breath" -> 32;
            case "loose_sleeves" -> 35;
            case "choking_return" -> {
               Vec3 in = target.position();
               this.schedule(now + 40L, () -> place(target, in.x + 5.0, in.y, in.z, 180.0F));
               this.schedule(now + 50L, () -> place(target, in.x, in.y, in.z, 180.0F));
               yield 72;
            }
            case "coughing_fit" -> {
               this.schedule(now + 44L, () -> {
                  float before = player.getHealth();
                  Combat.strike(target, player, new Strike(5.0F, -1, 0.0, Strike.Kind.HAND, 0.0, target.position()));
                  this.reducedHitMeasured = Math.max(0.0, (double)(before - player.getHealth()));
               });
               yield 51;
            }
            case "smoke_at_my_back" -> {
               this.schedule(now + 44L, () -> this.struggleReleased = CloverLotusCombat.forceStruggleFreeForQa(target));
               this.schedule(now + 61L, () -> {
                  float before = player.getHealth();
                  Combat.strike(target, player, new Strike(5.0F, -1, 0.0, Strike.Kind.HAND, 0.0, target.position()));
                  this.reducedHitMeasured = Math.max(0.0, (double)(before - player.getHealth()));
               });
               yield 63;
            }
            case "open_palm" -> {
               this.schedule(now + 32L, () -> this.bindDuration = Math.max(0L, CloverLotusStatus.of(target).bindUntil() - now));
               this.schedule(now + 41L, () -> this.struggleReleased = CloverLotusCombat.forceStruggleFreeForQa(target));
               this.schedule(now + 56L, () -> {
                  if (activeAlly != null) {
                     float before = activeAlly.getHealth();
                     Combat.strike(target, activeAlly, new Strike(5.0F, -1, 0.0, Strike.Kind.HAND, 0.0, target.position()));
                     this.reducedHitMeasured = Math.max(0.0, (double)(before - activeAlly.getHealth()));
                  }
               });
               yield 59;
            }
            case "smoke_collapse" -> {
               this.schedule(now + 42L, () -> CloverLotusCombat.seedExposureForQa(target, 3));
               this.schedule(now + 44L, () -> this.struggleReleased = CloverLotusCombat.forceStruggleFreeForQa(target));
               yield 52;
            }
            case "evening_dew" -> {
               this.schedule(now + 78L, () -> this.sampledExposureDecay = CloverLotusStatus.of(target).exposureDecay());
               yield 108;
            }
            case "crosswind" -> {
               this.schedule(now + 48L, () -> {
                  Vec3 pp = player.position();
                  player.teleportTo(player.level(), pp.x - 1.6, pp.y, pp.z, Set.of(), 0.0F, 0.0F, true);
               });
               yield 54;
            }
            case "shallow_breath" -> {
               this.schedule(now + 42L, () -> {
                  Vec3 tp = target.position();
                  place(target, tp.x, tp.y, tp.z + 3.5, 180.0F);
               });
               yield 90;
            }
            case "long_reach" -> "alternate".equals(VARIANT) ? 65 : 46;
            case "twisted_stem" -> "alternate".equals(VARIANT) ? 61 : 46;
            case "heavy_ash", "grey_furrow" -> 72;
            case "bitter_crop" -> 78;
            case "soot_ribbon" -> 85;
            case "cold_ash" -> 90;
            default -> 48;
         };
      }
   }

   @Override
   public void onTick(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken, long elapsedTicks) {
      String id = node.id();
      if (("long_reach".equals(id) || "twisted_stem".equals(id)) && !"alternate".equals(VARIANT) && elapsedTicks >= 39L && elapsedTicks < 58L) {
         Vec3 pos = this.playerOrigin.add(EDGE_RIGHT.scale(0.216 * (elapsedTicks - 38L)));
         player.teleportTo(player.level(), pos.x, pos.y, pos.z, Set.of(), player.getYRot(), player.getXRot(), true);
         placeFacing(target, target.position(), pos);
      } else if ("evening_dew".equals(id)) {
         if (elapsedTicks >= 57L && elapsedTicks < 78L) {
            placeFacing(target, target.position().add(-0.216, 0.0, 0.0), player.position());
         } else if (elapsedTicks >= 102L && elapsedTicks < 118L) {
            placeFacing(target, target.position().add(0.0, 0.0, 0.216), player.position());
         }
      }

      if ("crosswind".equals(id) && elapsedTicks >= 49L && elapsedTicks <= 54L) {
         player.setDeltaMovement(-0.24, player.getDeltaMovement().y, 0.0);
         player.hurtMarked = true;
      } else if ("loose_sleeves".equals(id) && elapsedTicks >= 31L && elapsedTicks <= 35L) {
         player.setDeltaMovement(0.18, player.getDeltaMovement().y, 0.08);
         player.hurtMarked = true;
      } else if ("soot_ribbon".equals(id) && elapsedTicks >= 65L && elapsedTicks <= 85L) {
         Vec3 motion = elapsedTicks < 74L ? new Vec3(-0.216, 0.0, 0.0) : (elapsedTicks < 80L ? new Vec3(0.0, 0.0, 0.216) : new Vec3(0.216, 0.0, 0.0));
         player.setDeltaMovement(motion.x, player.getDeltaMovement().y, motion.z);
         player.hurtMarked = true;
      }
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      String var2 = node.id();

      return switch (var2) {
         case "open_palm" -> List.of(50);
         case "twisted_stem" -> "alternate".equals(VARIANT) ? List.of(76) : List.of(61, 76);
         case "long_reach" -> "alternate".equals(VARIANT) ? List.of() : List.of(65);
         default -> List.of();
      };
   }

   @Override
   public boolean keepHudMeter(SkillTreeDef.Node node, boolean defaultMeter) {
      return defaultMeter || "shallow_breath".equals(node.id()) || "spare_a_breath".equals(node.id()) || "cold_ash".equals(node.id());
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      LotusSkillQaDriver.Metrics m = this.sampleMetrics(player, target, player.level().getGameTime());
      if (isTaken) {
         this.taken.put(node.id(), m);
      } else {
         this.untaken.put(node.id(), m);
      }
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      long now = player.level().getGameTime();
      LotusSkillQaDriver.Metrics cur = this.taken.getOrDefault(node.id(), this.sampleMetrics(player, target, now));
      this.restoreTempBlocks(player.level());
      this.discardExtras();
      this.scheduled.clear();
      LotusSkillQaDriver.Metrics prev = this.untaken.getOrDefault(node.id(), LotusSkillQaDriver.Metrics.EMPTY);
      String id = node.id();
      double refundGain = cur.manaDelta() - prev.manaDelta();

      return switch (id) {
         case "heavy_ash" -> check(
            cur.targetHpLost() >= prev.targetHpLost() + 0.9, "heavy_ash hpLost taken=" + cur.targetHpLost() + " untaken=" + prev.targetHpLost()
         );
         case "coughing_fit" -> check(
            Math.abs(prev.reducedHit() - cur.reducedHit() - 1.05) < 0.08,
            "coughing_fit 5.0->taken=" + cur.reducedHit() + " untaken=" + prev.reducedHit() + " (expected -1.05 HP)"
         );
         case "choking_return" -> check(
            cur.targetHpLost() >= prev.targetHpLost() + 1.4,
            "choking_return hpLost taken=" + cur.targetHpLost() + " untaken=" + prev.targetHpLost() + " (expected +1.5 HP)"
         );
         case "crosswind" -> check(
            cur.strafeExtra() >= 0.34 && prev.strafeExtra() < 0.01, "crosswind strafeExtra taken=" + cur.strafeExtra() + " untaken=" + prev.strafeExtra()
         );
         case "long_reach" -> check(
            cur.targetHpLost() > prev.targetHpLost() && cur.targetHpLost() > 0.0,
            "long_reach at 9.25b hpLost taken=" + cur.targetHpLost() + " untaken=" + prev.targetHpLost()
         );
         case "shallow_breath" -> check(
            refundGain >= 2.9, "shallow_breath refund gain=" + refundGain + " (taken=" + cur.manaDelta() + " untaken=" + prev.manaDelta() + ")"
         );
         case "stitch_the_root" -> check(
            cur.targetHpLost() >= prev.targetHpLost() + 0.7, "stitch_the_root hpLost taken=" + cur.targetHpLost() + " untaken=" + prev.targetHpLost()
         );
         case "sleeve_catch" -> check(
            Math.abs(cur.castSpeed() - 1.0) < 0.02 && Math.abs(prev.castSpeed() - 0.5) < 0.02,
            "sleeve_catch castSpeed taken=" + cur.castSpeed() + " untaken=" + prev.castSpeed()
         );
         case "grey_furrow" -> check(
            cur.targetHpLost() + cur.secondHpLost() >= prev.targetHpLost() + prev.secondHpLost() + 0.8,
            "grey_furrow 2-foe hpLost=(" + cur.targetHpLost() + "," + cur.secondHpLost() + ")"
         );
         case "smoke_at_my_back" -> check(
            this.struggleReleased && Math.abs(prev.reducedHit() - cur.reducedHit() - 1.5) < 0.08,
            "smoke_at_my_back 5.0->taken=" + cur.reducedHit() + " untaken=" + prev.reducedHit() + " (expected -1.50 HP)"
         );
         case "twisted_stem" -> check(
            cur.targetHpLost() > prev.targetHpLost() && cur.targetHpLost() > 0.0,
            "twisted_stem edge hpLost taken=" + cur.targetHpLost() + " untaken=" + prev.targetHpLost()
         );
         case "spare_a_breath" -> check(refundGain >= 2.9, "spare_a_breath empty-miss refund gain=" + refundGain + " (expected 3.0)");
         case "evening_dew" -> check(
            cur.exposureDecay() == 70 && prev.exposureDecay() == 40,
            "evening_dew exposureDecay taken=" + cur.exposureDecay() + " untaken=" + prev.exposureDecay()
         );
         case "loose_sleeves" -> check(
            Math.abs(cur.castSpeed() - 1.0) < 0.02 && Math.abs(prev.castSpeed() - 0.6) < 0.02,
            "loose_sleeves castSpeed taken=" + cur.castSpeed() + " untaken=" + prev.castSpeed()
         );
         case "soot_ribbon" -> check(
            cur.walkBoost() >= 0.19 && prev.walkBoost() < 0.01, "soot_ribbon walkBoost taken=" + cur.walkBoost() + " untaken=" + prev.walkBoost()
         );
         case "seeping_cross" -> check(
            cur.castAccepted() && cur.stacks() >= 2 && prev.stacks() == 0, "seeping_cross stacks taken=" + cur.stacks() + " untaken=" + prev.stacks()
         );
         case "cold_ash" -> check(refundGain >= 1.9, "cold_ash 3-pulse refund gain=" + refundGain + " (expected 2.0)");
         case "smoke_collapse" -> check(
            cur.castAccepted() && this.struggleReleased && cur.targetHpLost() >= prev.targetHpLost() + 2.8 && cur.stacks() == 2,
            "smoke_collapse hpLost taken=" + cur.targetHpLost() + " untaken=" + prev.targetHpLost() + " stacks=" + cur.stacks()
         );
         case "bitter_crop" -> check(
            cur.targetHpLost() >= prev.targetHpLost() + 0.8 && takenQuads >= untakenQuads,
            "bitter_crop "
               + ("ceiling".equals(VARIANT) ? "low ceiling" : "open sky")
               + " hpLost taken="
               + cur.targetHpLost()
               + " untaken="
               + prev.targetHpLost()
         );
         case "open_palm" -> check(
            this.struggleReleased && Math.abs(prev.reducedHit() - cur.reducedHit() - 2.5) < 0.08 && cur.bindLeft() == prev.bindLeft() - 10L,
            "open_palm ally 5.0->taken="
               + cur.reducedHit()
               + " untaken="
               + prev.reducedHit()
               + " bindLeft taken="
               + cur.bindLeft()
               + " untaken="
               + prev.bindLeft()
         );
         default -> check(cur.castAccepted(), "node " + id + " castAccepted=" + cur.castAccepted());
      };
   }

   private LotusSkillQaDriver.Metrics sampleMetrics(ServerPlayer player, LivingEntity target, long now) {
      CloverLotusStatus tStatus = CloverLotusStatus.of(target);
      CloverLotusStatus pStatus = CloverLotusStatus.of(player);
      double hpLost = Math.max(0.0, this.targetStartHp - target.getHealth());
      double hpLost2 = this.secondEnemy == null ? 0.0 : Math.max(0.0, this.secondStartHp - this.secondEnemy.getHealth());
      double manaDelta = CloverMana.current(player) - this.manaAfterCast;
      long bindLeft = this.bindDuration;
      Vec3 locked = CloverLotusCombat.lockedTargetForQa(player);
      double lockedPullZ = locked == null ? 0.0 : locked.z - this.playerOrigin.z;
      int decay = this.sampledExposureDecay >= 0 ? this.sampledExposureDecay : tStatus.exposureDecay();
      return new LotusSkillQaDriver.Metrics(
         hpLost,
         hpLost2,
         manaDelta,
         tStatus.stacks(),
         decay,
         (double)pStatus.castSpeed(),
         CloverLotusCombat.walkBoostFraction(player),
         CloverLotusCombat.strafeExtraFraction(player),
         bindLeft,
         this.reducedHitMeasured,
         lockedPullZ,
         this.lastCastAccepted
      );
   }

   private boolean castLotusPage(ServerPlayer player, String moveId) {
      CloverGrimoires.Book book = CloverGrimoires.book("lotus");
      if (book == null) {
         return false;
      } else {
         CloverGrimoires.Move move = book.page(moveId);
         if (move == null) {
            return false;
         } else {
            int idx = book.moves().indexOf(move);
            return idx >= 0 && CloverPages.cast(player, idx);
         }
      }
   }

   private void schedule(long atTick, Runnable r) {
      this.scheduled.add(new LotusSkillQaDriver.Action(atTick, r));
   }

   private void aimAt(ServerPlayer player, Vec3 point) {
      Vec3 eye = player.getEyePosition();
      float[] rot = CloverAimMath.rotation(point.subtract(eye));
      player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), rot[0], rot[1], true);
      player.setYHeadRot(rot[0]);
      player.setYBodyRot(rot[0]);
      Minecraft mc = Minecraft.getInstance();
      mc.execute(() -> {
         if (mc.player != null) {
            mc.player.setYRot(rot[0]);
            mc.player.setXRot(rot[1]);
            mc.player.yRotO = rot[0];
            mc.player.xRotO = rot[1];
            mc.player.setYHeadRot(rot[0]);
         }
      });
   }

   private static void prepMob(LivingEntity e, float maxHp) {
      AttributeInstance attr = e.getAttribute(Attributes.MAX_HEALTH);
      if (attr != null) {
         attr.setBaseValue(maxHp);
      }

      e.setHealth(maxHp);
      e.setDeltaMovement(Vec3.ZERO);
   }

   private static void placeFacing(LivingEntity actor, Vec3 pos, Vec3 lookAt) {
      place(actor, pos.x, pos.y, pos.z, CloverAimMath.rotation(lookAt.subtract(pos))[0]);
   }

   private static void place(LivingEntity e, double x, double y, double z, float yaw) {
      e.snapTo(x, y, z, yaw, 0.0F);
      e.setYHeadRot(yaw);
      e.setYBodyRot(yaw);
   }

   private void buildCeiling(ServerLevel level, Vec3 origin, int height, int dz0, int dz1, int dx0, int dx1) {
      int bx = (int)Math.floor(origin.x);
      int by = (int)Math.floor(origin.y) + height;
      int bz = (int)Math.floor(origin.z);

      for (int dx = dx0; dx <= dx1; dx++) {
         for (int dz = dz0; dz <= dz1; dz++) {
            BlockPos bp = new BlockPos(bx + dx, by, bz + dz);
            this.savedBlocks.putIfAbsent(bp, level.getBlockState(bp));
            level.setBlockAndUpdate(bp, Blocks.STONE.defaultBlockState());
         }
      }
   }

   private void restoreTempBlocks(ServerLevel level) {
      for (Entry<BlockPos, BlockState> entry : this.savedBlocks.entrySet()) {
         level.setBlockAndUpdate(entry.getKey(), entry.getValue());
      }

      this.savedBlocks.clear();
   }

   private void discardExtras() {
      if (this.secondEnemy != null) {
         this.secondEnemy.discard();
         this.secondEnemy = null;
      }

      if (this.tempAlly != null) {
         this.tempAlly.discard();
         this.tempAlly = null;
      }
   }

   private static void ensureAllyTeam(ServerLevel level, ServerPlayer player, @Nullable LivingEntity ally) {
      if (ally != null) {
         Scoreboard sb = level.getScoreboard();
         PlayerTeam team = sb.getPlayerTeam("lotus_qa_ally");
         if (team == null) {
            team = sb.addPlayerTeam("lotus_qa_ally");
         }

         sb.addPlayerToTeam(player.getScoreboardName(), team);
         sb.addPlayerToTeam(ally.getScoreboardName(), team);
      }
   }

   private static boolean isCrossNode(String id) {
      return switch (id) {
         case "stitch_the_root", "sleeve_catch", "smoke_at_my_back", "spare_a_breath", "loose_sleeves", "seeping_cross", "smoke_collapse", "open_palm" -> true;
         default -> false;
      };
   }

   private static boolean isSurvivalNode(String id) {
      return "shallow_breath".equals(id) || "spare_a_breath".equals(id) || "cold_ash".equals(id) || "coughing_fit".equals(id) || "smoke_at_my_back".equals(id);
   }

   private static SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private record Action(long atTick, Runnable run) {
   }

   private record Metrics(
      double targetHpLost,
      double secondHpLost,
      double manaDelta,
      int stacks,
      int exposureDecay,
      double castSpeed,
      double walkBoost,
      double strafeExtra,
      long bindLeft,
      double reducedHit,
      double lockedPullZ,
      boolean castAccepted
   ) {
      static final LotusSkillQaDriver.Metrics EMPTY = new LotusSkillQaDriver.Metrics(0.0, 0.0, 0.0, 0, 40, 1.0, 0.0, 0.0, 0L, 0.0, 0.0, false);
   }
}
