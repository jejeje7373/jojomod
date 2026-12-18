package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.combat.CloverReturnedSpells;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.GreatswordContacts;
import com.blockclover.combat.Strike;
import com.blockclover.combat.SwordContactRules;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverAntiMagicStrain;
import com.blockclover.magic.CloverAstaKit;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillTreeDef;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class AstaSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static final String ALLY_TEAM = "asta_qa_ally";
   private static final String FLANK_MOVE = "asta_demon_slayer_flank_lunge";
   private static final String BOLT_MOVE = "hage_three_leaf_mana_bolt";
   private static final int SWORD_DRAW_TICKS = 52;
   private static final int GUARD_RAISE_TICKS = 8;
   private static final int LEAD_TICKS = 30;
   private static final int PRESET_STRAIN = 40;
   private static final double DEFLECTED_DAMAGE = 20.0;
   private static boolean registered;
   private final Map<String, AstaSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<String, AstaSkillQaDriver.Metrics> taken = new HashMap<>();
   @Nullable
   private volatile AstaSkillQaDriver.PendingTrigger pendingTrigger;
   @Nullable
   private volatile AstaSkillQaDriver.PendingSample pendingSample;
   private long drawStartedAt = Long.MIN_VALUE;
   private double targetStartHp;
   private Vec3 targetStartPos = Vec3.ZERO;
   private Vec3 playerStartPos = Vec3.ZERO;
   private double playerStartHp;
   private int strainBefore;
   private boolean lastCastAccepted;
   @Nullable
   private Wolf pincerAlly;

   private AstaSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         AstaSkillQaDriver driver = new AstaSkillQaDriver();
         SkillTreeScenario.registerDriver("asta", driver);
         NeoForge.EVENT_BUS.addListener(driver::onServerTick);
      }
   }

   private void onServerTick(Post event) {
      AstaSkillQaDriver.PendingTrigger pt = this.pendingTrigger;
      if (pt != null) {
         ServerPlayer player = event.getServer().getPlayerList().getPlayer(pt.playerId());
         if (player == null) {
            this.pendingTrigger = null;
         } else {
            long now = player.level().getGameTime();
            if (isGuardNode(pt.nodeId())
               && now >= pt.fireAtTick()
               && CloverUnrealSword.held(player)
               && CloverSwordGuard.guardRaisedAt(player) == Long.MIN_VALUE) {
               CloverSwordGuard.input(player, true, player.getInventory().getSelectedSlot(), 0);
            }

            boolean ready = now >= pt.fireAtTick() && (!isGuardNode(pt.nodeId()) || CloverSwordGuard.state(player).defends(now));
            if (ready) {
               this.pendingTrigger = null;
               if (player.level().getEntity(pt.targetId()) instanceof LivingEntity target) {
                  this.executeAction(player, target, pt.nodeId(), pt.isTaken(), pt.captureOffset());
               }
            }
         }
      }

      AstaSkillQaDriver.PendingSample ps = this.pendingSample;
      if (ps != null) {
         ServerPlayer player = event.getServer().getPlayerList().getPlayer(ps.playerId());
         if (player == null) {
            this.pendingSample = null;
            return;
         }

         if (player.level().getEntity(ps.targetId()) instanceof LivingEntity target) {
            long nowx = player.level().getGameTime();
            if (nowx >= ps.sampleAtTick()) {
               this.pendingSample = null;
               AstaSkillQaDriver.Metrics m = this.sampleMetrics(ps.nodeId(), player, target, nowx);
               (ps.isTaken() ? this.taken : this.untaken).put(ps.nodeId(), m);
            }
         } else {
            this.pendingSample = null;
         }
      }
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      this.pendingTrigger = null;
      this.pendingSample = null;
      ensureAllyTeam(level, player, ally);
      player.setGameMode(GameType.SURVIVAL);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.setDeltaMovement(Vec3.ZERO);
      level.getEntitiesOfClass(RewardChestEntity.class, player.getBoundingBox().inflate(16.0)).forEach(Entity::discard);
      if (CloverUnrealSword.held(player)) {
         this.drawStartedAt = Long.MIN_VALUE;
      } else if (!CloverModeService.active(player.getUUID())) {
         CloverModeService.keyToggle(player);
         this.drawStartedAt = level.getGameTime();
      }

      CloverSwordGuard.cancel(player);
      CloverUnrealSword.stopSwing(player);
      CloverAstaKit.forget(player.getUUID(), false);
      CloverSkills.reduceCooldown(player, "asta_hilt_check", 1000);
      CloverSkills.reduceCooldown(player, "asta_braced_wrists", 1000);
      player.setData(CloverAttachments.ANTI_MAGIC_STRAIN, CloverAntiMagicRules.Meter.EMPTY);
      CloverDemonSlayerRpg.consume(player, target);
      AttributeInstance maxHpAttr = target.getAttribute(Attributes.MAX_HEALTH);
      if (maxHpAttr != null) {
         maxHpAttr.setBaseValue(200.0);
      }

      target.setHealth(200.0F);
      target.setDeltaMovement(Vec3.ZERO);
      target.invulnerableTime = 0;
      player.invulnerableTime = 0;
      AttributeInstance kbAttr = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kbAttr != null) {
         kbAttr.setBaseValue(0.0);
      }

      Vec3 pPos = player.position();
      String slot = node.id();

      double dist = switch (slot) {
         case "hilt_check", "marking_hilt", "again_and_again" -> 1.54;
         case "all_five", "breaking_point", "swing_through_it", "heavy_last_stroke" -> 2.0;
         case "braced_wrists", "steady_blade", "narrow_guard" -> 2.1;
         case "no_escape" -> noEscapeDistance(player, target);
         case "branded_flank", "cut_through" -> 6.0;
         default -> 2.35;
      };
      target.snapTo(pPos.x, pPos.y, pPos.z + dist, 180.0F, 0.0F);
      target.setYHeadRot(180.0F);
      target.setYBodyRot(180.0F);
      if (ally != null) {
         ally.snapTo(pPos.x + 4.2, pPos.y, pPos.z + dist, 90.0F, 0.0F);
         ally.setYHeadRot(90.0F);
         ally.setYBodyRot(90.0F);
      }

      if (this.pincerAlly != null) {
         this.pincerAlly.discard();
         this.pincerAlly = null;
      }

      if ("bulls_pincer".equals(node.id())) {
         Wolf pet = (Wolf)EntityTypes.WOLF.create(level, EntitySpawnReason.COMMAND);
         if (pet != null) {
            pet.setNoAi(true);
            pet.tame(player);
            pet.snapTo(pPos.x + 1.8, pPos.y, pPos.z + dist, 270.0F, 0.0F);
            level.addFreshEntity(pet);
            this.pincerAlly = pet;
         }
      }

      if (isFlankNode(node.id())) {
         CloverDemonSlayerRpg.gain(player, target, 1);
      }

      if (isGuardNode(node.id()) && CloverUnrealSword.held(player)) {
         int slot = player.getInventory().getSelectedSlot();
         CloverSwordGuard.input(player, true, slot, 0);
      }
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      long now = player.level().getGameTime();
      String id = node.id();
      int captureOffset = captureOffsetFor(id);
      if (!CloverUnrealSword.held(player)) {
         int rem = this.drawStartedAt == Long.MIN_VALUE ? 52 : Math.max(0, (int)(52L - (now - this.drawStartedAt)));
         if ("quiet_breathing".equals(id) || "hold_the_flat".equals(id) || "hilt_check".equals(id) && !isTaken) {
            this.executeAction(player, target, id, isTaken, captureOffset);
            return Math.min(56, Math.max(captureOffset, rem));
         }

         if (rem > 0) {
            this.pendingTrigger = new AstaSkillQaDriver.PendingTrigger(id, isTaken, player.getUUID(), target.getId(), now + rem, captureOffset);
            return rem + (isGuardNode(id) ? 8 : 0) + captureOffset;
         }
      }

      if (isGuardNode(id) && !CloverSwordGuard.state(player).defends(now)) {
         long raised = CloverSwordGuard.guardRaisedAt(player);
         if (raised == Long.MIN_VALUE) {
            int slot = player.getInventory().getSelectedSlot();
            CloverSwordGuard.input(player, true, slot, 0);
            raised = now;
         }

         int guardWait = Math.max(1, (int)(raised + 6L - now));
         this.pendingTrigger = new AstaSkillQaDriver.PendingTrigger(id, isTaken, player.getUUID(), target.getId(), now + guardWait, captureOffset);
         return guardWait + captureOffset;
      } else if (needsLead(id)) {
         this.pendingTrigger = new AstaSkillQaDriver.PendingTrigger(id, isTaken, player.getUUID(), target.getId(), now + 30L, captureOffset);
         return 30 + captureOffset;
      } else {
         this.executeAction(player, target, id, isTaken, captureOffset);
         return captureOffset;
      }
   }

   private static boolean needsLead(String id) {
      return "swatted_back".equals(id) || "branded_flank".equals(id) || "cut_through".equals(id);
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      String var2 = node.id();

      return switch (var2) {
         case "hilt_check", "marking_hilt", "again_and_again" -> List.of(14);
         case "stubborn_mark" -> SkillTreeScenario.reviewMoments("asta", node.id()).stream().skip(1L).toList();
         default -> List.of();
      };
   }

   private static int captureOffsetFor(String id) {
      return switch (id) {
         case "all_five", "breaking_point", "swing_through_it", "heavy_last_stroke" -> 11;
         case "hilt_check", "marking_hilt", "again_and_again" -> 10;
         case "braced_wrists", "steady_blade", "narrow_guard" -> 2;
         case "quiet_breathing" -> 39;
         case "hold_the_flat" -> 3;
         case "branded_flank", "cut_through" -> 16;
         default -> 9;
      };
   }

   private void executeAction(ServerPlayer player, LivingEntity target, String id, boolean isTaken, int captureOffset) {
      long now = player.level().getGameTime();
      if ("steady_blade".equals(id) || "swing_through_it".equals(id)) {
         player.setData(CloverAttachments.ANTI_MAGIC_STRAIN, CloverAntiMagicRules.Meter.EMPTY.spend(now, 40));
      }

      this.targetStartHp = target.getHealth();
      this.targetStartPos = target.position();
      this.playerStartHp = player.getHealth();
      this.playerStartPos = player.position();
      this.strainBefore = (int)Math.round(CloverAntiMagicStrain.state(player).heatAt(now));
      this.lastCastAccepted = false;
      switch (id) {
         case "opening_cut":
         case "stubborn_mark":
            CloverUnrealSword.swing(player, 0.0F, 0);
            break;
         case "no_escape":
            CloverDemonSlayerRpg.gain(player, target, 1);
            CloverUnrealSword.swing(player, 0.0F, 0);
            break;
         case "all_five":
         case "breaking_point":
         case "swing_through_it":
         case "heavy_last_stroke":
            int marks = "breaking_point".equals(id) ? 3 : 2;
            CloverDemonSlayerRpg.gain(player, target, marks);
            SkillBuild build = CloverSkills.of(player);

            for (int step = 0; step < 4; step++) {
               CloverAstaKit.commitSwordHit(player, target, step, 1L, true, true, true, false, true, Math.min(3, step), build, null);
            }

            CloverUnrealSword.swingStepForQa(player, 4, 1L, 0.0F, target.getId());
            break;
         case "hilt_check":
         case "marking_hilt":
         case "again_and_again":
            int marks = "marking_hilt".equals(id) ? 2 : ("again_and_again".equals(id) ? 1 : 0);
            if (marks > 0) {
               CloverDemonSlayerRpg.gain(player, target, marks);
            }

            player.setOnGround(true);
            this.lastCastAccepted = CloverSkills.tryCastSkillMove(player, "asta_hilt_check");
            break;
         case "braced_wrists":
         case "steady_blade":
         case "narrow_guard":
            Combat.strike(target, player, new Strike(10.0F, 0, 0.8, Strike.Kind.HAND, 0.0, target.position(), 0.0, false));
            break;
         case "quiet_breathing":
            CloverAntiMagicStrain.tryCut(player, new ClashContacts.Key(target.getId(), "hage_three_leaf_mana_bolt", now, 0), now, false);
            break;
         case "hold_the_flat":
            for (int piece = 0; piece < 3; piece++) {
               CloverAntiMagicStrain.tryCut(player, new ClashContacts.Key(target.getId(), "magna_exploding_buckshot", now, piece), now, false);
            }
            break;
         case "swatted_back":
            Vec3 at = player.getEyePosition().add(player.getLookAngle().scale(0.6));
            CloverReturnedSpells.launch(player, new ClashContacts.Key(target.getId(), "hage_three_leaf_mana_bolt", now, 0), at, 1.0, 0.3, 20.0);
            break;
         case "inside_edge":
         case "bulls_pincer":
            CloverDemonSlayerRpg.armFlankForQa(player, target, now);
            CloverUnrealSword.swing(player, 0.0F, 0);
            break;
         case "branded_flank":
         case "cut_through":
            if ("branded_flank".equals(id)) {
               CloverDemonSlayerRpg.gain(player, target, 1);
            }

            CloverAimServer.update(player, null, player.getEyePosition());
            CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
            int page = book == null ? -1 : book.moves().indexOf(book.page("asta_demon_slayer_flank_lunge"));
            this.lastCastAccepted = page >= 0 && CloverPages.cast(player, page);
            if ("cut_through".equals(id)) {
               Vec3 chest = player.position().add(0.0, 1.0, 0.0);
               CloverCastService.tryCastNpc(target, "hage_three_leaf_mana_bolt", () -> chest);
            }
      }

      this.pendingSample = new AstaSkillQaDriver.PendingSample(id, isTaken, player.getUUID(), target.getId(), now + captureOffset);
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      long now = player.level().getGameTime();
      AstaSkillQaDriver.Metrics base = this.untaken.getOrDefault(node.id(), AstaSkillQaDriver.Metrics.EMPTY);
      AstaSkillQaDriver.Metrics cur = this.taken.getOrDefault(node.id(), this.sampleMetrics(node.id(), player, target, now));
      this.pendingTrigger = null;
      this.pendingSample = null;
      String id = node.id();
      double hpGain = cur.healthLost() - base.healthLost();
      int strainShed = base.strainAdded() - cur.strainAdded();

      return switch (id) {
         case "opening_cut" -> check(hpGain >= 0.95, "opening_cut hp base=" + base.healthLost() + " taken=" + cur.healthLost());
         case "no_escape" -> check(
            base.healthLost() == 0.0 && cur.healthLost() > 0.0, "no_escape reach hit hp base=" + base.healthLost() + " taken=" + cur.healthLost()
         );
         case "stubborn_mark" -> check(
            base.fractureSpan() == 160 && cur.fractureSpan() == 184, "fractureSpan base=" + base.fractureSpan() + " taken=" + cur.fractureSpan()
         );
         case "all_five" -> check(hpGain >= 2.2, "all_five finisher hp base=" + base.healthLost() + " taken=" + cur.healthLost());
         case "breaking_point" -> check(hpGain >= 2.95, "breaking_point 3-Fracture fifth hp base=" + base.healthLost() + " taken=" + cur.healthLost());
         case "swing_through_it" -> check(
            cur.healthLost() > 0.0 && strainShed == 15, "swing_through_it strain base=" + base.strainAdded() + " taken=" + cur.strainAdded()
         );
         case "heavy_last_stroke" -> check(hpGain >= 4.35, "heavy_last_stroke finisher hp base=" + base.healthLost() + " taken=" + cur.healthLost());
         case "braced_wrists" -> check(
            cur.cooldownLeft() > 0 && base.healthLost() > 0.0 && Math.abs(cur.healthLost() / base.healthLost() - 0.52) <= 0.03,
            "braced_wrists chip base=" + base.healthLost() + " taken=" + cur.healthLost() + " cd=" + cur.cooldownLeft()
         );
         case "steady_blade" -> check(
            cur.cooldownLeft() > 0 && strainShed == 20,
            "steady_blade strain base=" + base.strainAdded() + " taken=" + cur.strainAdded() + " cd=" + cur.cooldownLeft()
         );
         case "quiet_breathing" -> check(
            base.earlyTicks() == 0 && cur.earlyTicks() == 20, "Meter.earlyTicks base=" + base.earlyTicks() + " taken=" + cur.earlyTicks()
         );
         case "hilt_check" -> check(
            !base.castAccepted() && cur.castAccepted() && cur.healthLost() >= 1.9 && cur.pushDist() >= 0.14 && cur.cooldownLeft() >= 144,
            "hilt_check accepted=" + cur.castAccepted() + " hp=" + cur.healthLost() + " push=" + cur.pushDist() + " cd=" + cur.cooldownLeft()
         );
         case "marking_hilt" -> check(
            base.castAccepted() && cur.castAccepted() && hpGain >= 1.95 && cur.fractures() >= base.fractures(),
            "marking_hilt hp base=" + base.healthLost() + " taken=" + cur.healthLost() + " fractures base=" + base.fractures() + " taken=" + cur.fractures()
         );
         case "again_and_again" -> check(
            base.castAccepted() && cur.castAccepted() && base.cooldownLeft() - cur.cooldownLeft() == 60,
            "again_and_again hilt cd base=" + base.cooldownLeft() + " taken=" + cur.cooldownLeft()
         );
         case "hold_the_flat" -> check(
            base.strainAdded() == 30 && cur.strainAdded() == 20, "volley 3-piece strain base=" + base.strainAdded() + " taken=" + cur.strainAdded()
         );
         case "swatted_back" -> check(
            base.healthLost() > 0.0 && Math.abs(cur.healthLost() / base.healthLost() - 1.25) <= 0.02 && cur.healthLost() <= 18.75,
            "swatted_back return hp base=" + base.healthLost() + " taken=" + cur.healthLost()
         );
         case "narrow_guard" -> check(
            Math.abs(base.guardArc() - 75.0) < 1.0E-6 && Math.abs(cur.guardArc() - 55.0) < 1.0E-6 && cur.healthLost() < base.healthLost() - 0.3,
            "narrow_guard arc base=" + base.guardArc() + " taken=" + cur.guardArc() + " chipHp base=" + base.healthLost() + " taken=" + cur.healthLost()
         );
         case "inside_edge" -> check(hpGain >= 1.25, "inside_edge hp base=" + base.healthLost() + " taken=" + cur.healthLost());
         case "bulls_pincer" -> check(hpGain >= 2.45, "bulls_pincer ally-near follow-up hp base=" + base.healthLost() + " taken=" + cur.healthLost());
         case "branded_flank" -> check(
            base.castAccepted() && cur.castAccepted() && base.healthLost() > 0.0 && Math.abs(hpGain - 2.0) <= 0.05 && cur.fractures() == base.fractures(),
            "branded_flank passing cut on a 1-mark foe hp base="
               + base.healthLost()
               + " taken="
               + cur.healthLost()
               + " fractures base="
               + base.fractures()
               + " taken="
               + cur.fractures()
         );
         case "cut_through" -> check(
            base.castAccepted() && cur.castAccepted() && base.strainAdded() == 0 && cur.strainAdded() == 10,
            "cut_through dash strain base="
               + base.strainAdded()
               + " taken="
               + cur.strainAdded()
               + " asta hp lost base="
               + base.healthLost()
               + " taken="
               + cur.healthLost()
         );
         default -> SkillTreeScenario.CheckOutcome.pass("checked " + id);
      };
   }

   private AstaSkillQaDriver.Metrics sampleMetrics(String nodeId, ServerPlayer player, LivingEntity target, long now) {
      boolean onAsta = isGuardNode(nodeId) || "cut_through".equals(nodeId);
      double targetLost = Math.max(0.0, this.targetStartHp - target.getHealth());
      double playerLost = Math.max(0.0, this.playerStartHp - player.getHealth());
      double targetPush = target.position().subtract(this.targetStartPos).horizontalDistance();
      double playerPush = player.position().subtract(this.playerStartPos).horizontalDistance();
      int hiltCd = CloverSkills.cooldownLeft(player, "asta_hilt_check");
      int bracedCd = CloverSkills.cooldownLeft(player, "asta_braced_wrists");
      CloverAntiMagicRules.Meter meter = CloverAntiMagicStrain.state(player);
      return new AstaSkillQaDriver.Metrics(
         onAsta ? playerLost : targetLost,
         onAsta ? playerPush : targetPush,
         CloverDemonSlayerRpg.fractureSpan(player, target),
         CloverDemonSlayerRpg.fractures(player, target),
         hiltCd > 0 ? hiltCd : bracedCd,
         meter.earlyTicks(),
         (int)Math.round(meter.heatAt(now)) - this.strainBefore,
         CloverSwordGuard.physicalGuardArc(player, 75.0),
         this.lastCastAccepted
      );
   }

   private static double noEscapeDistance(ServerPlayer player, LivingEntity target) {
      double scale = player.getScale();
      double pixel = 0.05859375 * scale;
      double half = target.getBbWidth() / 2.0;
      int[] window = GreatswordContacts.cutWindow(0);
      double far = 0.0;
      Vector3f travel = new Vector3f();

      for (int f = window[0]; f <= window[1]; f++) {
         ComboOneMotion.strikeTravel(0, (f - ComboOneChain.startFrame(0)) / 60.0, travel);
         double[] feet = new double[]{-travel.x * 0.9375 * scale, 0.0, -travel.z * 0.9375 * scale};
         double[] pose = swordPose(ComboOneMotion.sampleInPlace(f / 60.0));
         far = Math.max(far, laneReach(SwordContactRules.point(pose, 0.0, -36.5, feet, 0.0, scale), 2.4 * pixel, half, target.getBbHeight()));
         far = Math.max(far, laneReach(SwordContactRules.point(pose, 0.0, -26.0, feet, 0.0, scale), 4.82 * pixel, half, target.getBbHeight()));
      }

      return far + half + 0.25;
   }

   private static double laneReach(double[] p, double radius, double half, double height) {
      boolean inLane = Math.abs(p[0]) <= half + radius && p[1] >= -radius && p[1] <= height + radius;
      return inLane ? p[2] + radius : 0.0;
   }

   private static double[] swordPose(ComboOneMotion.Pose pose) {
      Vector3f socket = new Vector3f();
      pose.sword(socket, new Vector3f());
      Vector3f y = new Vector3f(0.0F, 1.0F, 0.0F);
      pose.sword(y, new Vector3f());
      y.sub(socket);
      Vector3f z = new Vector3f(0.0F, 0.0F, 1.0F);
      pose.sword(z, new Vector3f());
      z.sub(socket);
      return new double[]{socket.x, socket.y, socket.z, y.x, y.y, y.z, z.x, z.y, z.z};
   }

   private static SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private static boolean isGuardNode(String id) {
      return "braced_wrists".equals(id) || "steady_blade".equals(id) || "narrow_guard".equals(id);
   }

   private static boolean isFlankNode(String id) {
      return "inside_edge".equals(id) || "bulls_pincer".equals(id) || "branded_flank".equals(id) || "cut_through".equals(id);
   }

   private static void ensureAllyTeam(ServerLevel level, ServerPlayer player, @Nullable LivingEntity ally) {
      if (ally != null) {
         Scoreboard sb = level.getScoreboard();
         PlayerTeam team = sb.getPlayerTeam("asta_qa_ally");
         if (team == null) {
            team = sb.addPlayerTeam("asta_qa_ally");
         }

         sb.addPlayerToTeam(player.getScoreboardName(), team);
         sb.addPlayerToTeam(ally.getScoreboardName(), team);
      }
   }

   private record Metrics(
      double healthLost,
      double pushDist,
      int fractureSpan,
      int fractures,
      int cooldownLeft,
      int earlyTicks,
      int strainAdded,
      double guardArc,
      boolean castAccepted
   ) {
      static final AstaSkillQaDriver.Metrics EMPTY = new AstaSkillQaDriver.Metrics(0.0, 0.0, 0, 0, 0, 0, 0, 75.0, false);
   }

   private record PendingSample(String nodeId, boolean isTaken, UUID playerId, int targetId, long sampleAtTick) {
   }

   private record PendingTrigger(String nodeId, boolean isTaken, UUID playerId, int targetId, long fireAtTick, int captureOffset) {
   }
}
