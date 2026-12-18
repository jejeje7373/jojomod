package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.camera.CloverShoulderCamera;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.NoelleSkillRules;
import com.blockclover.magic.PagePresentation;
import com.blockclover.registry.CloverItems;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillCuePayload;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillSave;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTrees;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class NoelleSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static final String REVIEW_VARIANT = System.getProperty("blockclover.qa.variant", "");
   private static final String ALLY_TEAM = "noelle_qa_ally";
   private static final double TARGET_HP = 120.0;
   private static final double ALLY_MAX_HP = 52.5;
   private static boolean registered;
   private final Map<String, NoelleSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<Boolean, NoelleSkillQaDriver.Metrics> crownAtImpact = new HashMap<>();
   private final Map<String, NoelleSkillQaDriver.Metrics> taken = new HashMap<>();
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private final List<LivingEntity> extraMobs = new ArrayList<>();
   private final List<NoelleSkillQaDriver.ScheduledAction> scheduled = new ArrayList<>();
   private Map<String, SkillCueState> phaseSeenCues = new ConcurrentHashMap<>();
   @Nullable
   private String activeNodeId;
   private boolean activeTaken;
   private long activeStartTick = Long.MIN_VALUE;
   private long activeCaptureTick = Long.MIN_VALUE;
   @Nullable
   private Minecraft activeMc;
   @Nullable
   private ServerPlayer activePlayer;
   @Nullable
   private LivingEntity activeTarget;
   @Nullable
   private LivingEntity activeAlly;
   @Nullable
   private LivingEntity activeInnerSplash;
   private boolean castAccepted;
   private float preparedYaw;
   private float preparedPitch;
   private double spellPower = 1.0;
   private double targetStartHp;
   private Vec3 targetStartPos = Vec3.ZERO;
   private double innerSplashStartHp;
   private double manaAfterCast;
   private double playerHpLostOnMelee;
   private double allyHpLostOnMelee;
   private double allyStartHp;
   private double peakCastSpeed = 1.0;
   private float allyPeakShieldPool;
   private float allyPeakShieldMax;
   private long allyPeakShieldLeft;
   private float allyPeakSprayPool;
   private long allyPeakFireproofLeft;
   private boolean royalBaseCaught;
   private boolean royalTakenCaught;
   private boolean castExtendedReach;
   private long castLead;
   private long impactAge = -1L;
   private double castHostileCatchRadius = 2.5;

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      String var2 = node.id();

      return switch (var2) {
         case "catch_the_crown" -> List.of(171);
         case "sharp_centre" -> List.of(40);
         case "royal_promise" -> List.of(REVIEW_VARIANT.isEmpty() ? 40 : 31);
         default -> List.of();
      };
   }

   private NoelleSkillQaDriver() {
      NeoForge.EVENT_BUS.addListener(this::onServerTick);
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("noelle", new NoelleSkillQaDriver());
      }
   }

   private void onServerTick(Post event) {
      if (this.activePlayer != null && this.activeNodeId != null) {
         long now = this.activePlayer.level().getGameTime();
         if (!this.scheduled.isEmpty()) {
            Iterator<NoelleSkillQaDriver.ScheduledAction> it = this.scheduled.iterator();

            while (it.hasNext()) {
               NoelleSkillQaDriver.ScheduledAction act = it.next();
               if (now >= act.atTick()) {
                  it.remove();
                  act.action().run();
               }
            }
         }

         if (now >= this.activeStartTick && now <= this.activeCaptureTick + 2L) {
            this.observeLiveMetrics(now);
            this.recordPhaseSnapshot(this.activeNodeId, this.activeTaken);
         }
      }
   }

   private void observeLiveMetrics(long now) {
      ServerPlayer player = this.activePlayer;
      if (player != null) {
         CloverNoelleCombat.QaState ps = CloverNoelleCombat.qaState(player);
         long age = now - this.activeStartTick;
         if (age >= 13L && age < 28L && ps.castSpeed() > 0.0F && ps.castSpeed() < 0.99F && (this.peakCastSpeed >= 0.99 || ps.castSpeed() > this.peakCastSpeed)) {
            this.peakCastSpeed = ps.castSpeed();
         }

         if (this.impactAge < 0L && this.activeTarget != null && this.targetStartHp - this.activeTarget.getHealth() > 0.01) {
            this.impactAge = age + this.castLead;
         }

         if (ps.extendedReach()) {
            this.castExtendedReach = true;
         }

         if (ps.hostileCatchRadius() > 0.0) {
            this.castHostileCatchRadius = ps.hostileCatchRadius();
         }

         if (this.activeAlly != null) {
            CloverNoelleCombat.QaState as = CloverNoelleCombat.qaState(this.activeAlly);
            if (as.shieldPool() > this.allyPeakShieldPool) {
               this.allyPeakShieldPool = as.shieldPool();
            }

            if (as.shieldMax() > this.allyPeakShieldMax) {
               this.allyPeakShieldMax = as.shieldMax();
            }

            if (as.shieldLeft() > this.allyPeakShieldLeft) {
               this.allyPeakShieldLeft = as.shieldLeft();
            }

            if (as.sprayPool() > this.allyPeakSprayPool) {
               this.allyPeakSprayPool = as.sprayPool();
            }

            if (as.fireproofLeft() > this.allyPeakFireproofLeft) {
               this.allyPeakFireproofLeft = as.fireproofLeft();
            }
         }

         if (this.activeMc != null) {
            int casterId = player.getId();
            Map<String, SkillCueState> bucket = this.phaseSeenCues;
            this.activeMc.execute(() -> {
               for (SkillCueState c : ClientSkills.cues(casterId)) {
                  bucket.put(c.kind(), c);
               }
            });
         }
      }
   }

   private void recordPhaseSnapshot(String nodeId, boolean isTaken) {
      NoelleSkillQaDriver.Metrics snap = this.buildMetrics();
      if ("catch_the_crown".equals(nodeId) && this.activePlayer.level().getGameTime() == this.activeStartTick + 48L) {
         this.crownAtImpact.put(isTaken, snap);
      }

      if (isTaken) {
         this.taken.put(nodeId, snap);
      } else {
         this.untaken.put(nodeId, snap);
      }
   }

   private NoelleSkillQaDriver.Metrics buildMetrics() {
      ServerPlayer player = this.activePlayer;
      LivingEntity target = this.activeTarget;
      LivingEntity ally = this.activeAlly;
      CloverNoelleCombat.QaState ps = CloverNoelleCombat.qaState(player);
      CloverNoelleCombat.QaState ts = CloverNoelleCombat.qaState(target);
      CloverNoelleCombat.QaState is = CloverNoelleCombat.qaState(this.activeInnerSplash);
      double targetLost = target == null ? 0.0 : Math.max(0.0, this.targetStartHp - target.getHealth());
      double targetPush = target == null ? 0.0 : target.position().subtract(this.targetStartPos).horizontalDistance();
      double splashLost = this.activeInnerSplash == null ? 0.0 : Math.max(0.0, this.innerSplashStartHp - this.activeInnerSplash.getHealth());
      double manaDelta = player == null ? 0.0 : CloverMana.current(player) - this.manaAfterCast;
      double allyHpGained = ally == null ? 0.0 : Math.max(0.0, ally.getHealth() - this.allyStartHp);
      int allyFire = ally == null ? 0 : Math.max(0, ally.getRemainingFireTicks());
      boolean allySlowed = ally != null && ally.hasEffect(MobEffects.SLOWNESS);
      float shieldPool = ally == null ? 0.0F : Math.max(this.allyPeakShieldPool, CloverNoelleCombat.qaState(ally).shieldPool());
      float shieldMax = ally == null ? 0.0F : Math.max(this.allyPeakShieldMax, CloverNoelleCombat.qaState(ally).shieldMax());
      long shieldLeft = ally == null ? 0L : Math.max(this.allyPeakShieldLeft, CloverNoelleCombat.qaState(ally).shieldLeft());
      float sprayPool = ally == null ? 0.0F : Math.max(this.allyPeakSprayPool, CloverNoelleCombat.qaState(ally).sprayPool());
      long fireproofLeft = ally == null ? 0L : Math.max(this.allyPeakFireproofLeft, CloverNoelleCombat.qaState(ally).fireproofLeft());
      return new NoelleSkillQaDriver.Metrics(
         this.castAccepted,
         this.spellPower,
         targetLost,
         targetPush,
         ts.soakLeft(),
         splashLost,
         is.soakLeft(),
         this.playerHpLostOnMelee,
         this.allyHpLostOnMelee,
         allyHpGained,
         allyFire,
         allySlowed,
         this.peakCastSpeed,
         manaDelta,
         shieldPool,
         shieldMax,
         shieldLeft,
         sprayPool,
         fireproofLeft,
         ps.shieldCooldownLeft(),
         this.castExtendedReach,
         this.castHostileCatchRadius,
         this.castLead,
         this.impactAge,
         Set.copyOf(this.phaseSeenCues.keySet())
      );
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      ServerLevel level = player.level();
      this.clearActivePhase();
      this.cleanupFixtures(level);
      BlockPos origin = player.blockPosition();

      for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-5, 0, 0), origin.offset(5, 4, 14))) {
         if (!level.getBlockState(pos).isAir()) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
         }
      }

      this.purgeArenaNoise(level, player, target, ally);
      ensureAllyTeam(level, player, ally);
      CloverCastService.cancel(player);
      PagePresentation.clear(player);
      CloverNoelleCombat.resetForQa(player);
      CloverNoelleCombat.resetForQa(target);
      CloverNoelleCombat.resetForQa(ally);
      CloverAimServer.update(player, null, Vec3.ZERO);
      boolean survival = needsSurvival(node.id());
      player.setGameMode(survival ? GameType.SURVIVAL : GameType.CREATIVE);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.setDeltaMovement(Vec3.ZERO);
      player.clearFire();
      player.setShiftKeyDown(false);
      player.setSprinting(false);
      player.setLastClientInput(Input.EMPTY);
      player.invulnerableTime = 0;
      AttributeInstance playerKb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (playerKb != null) {
         playerKb.setBaseValue(0.0);
      }

      CloverMana.set(player, Math.min(CloverMana.max(player), 40.0));
      configureHusk(target, 120.0, 0.0);
      if (ally != null) {
         AttributeInstance maxHp = ally.getAttribute(Attributes.MAX_HEALTH);
         if (maxHp != null) {
            maxHp.setBaseValue(52.5);
         }

         AttributeInstance armor = ally.getAttribute(Attributes.ARMOR);
         if (armor != null) {
            armor.setBaseValue(0.0);
         }

         AttributeInstance kb = ally.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
         if (kb != null) {
            kb.setBaseValue(0.0);
         }

         ally.setHealth(52.5F);
         ally.setDeltaMovement(Vec3.ZERO);
         ally.clearFire();
         ally.removeEffect(MobEffects.SLOWNESS);
         ally.invulnerableTime = 0;
      }

      Vec3 p = player.position();
      float yaw = 0.0F;
      float pitch = 0.0F;
      String id = node.id();
      if ("sharp_centre".equals(id) || "royal_promise".equals(id)) {
         String build = "sharp_centre".equals(id) ? "Flawless Torrent" : "Noble Protector";
         SkillTreeDef.Preset preset = SkillTrees.get("noelle").build(build);
         MinecraftServer server = level.getServer();

         for (String leaf : preset.order()) {
            if (!leaf.equals(id) && !CloverSkills.of(player).active(leaf)) {
               server.getCommands()
                  .performPrefixedCommand(
                     server.createCommandSourceStack().withSuppressedOutput(), "clover skill learn " + leaf + " " + player.getScoreboardName()
                  );
               if (!CloverSkills.of(player).active(leaf)) {
                  throw new IllegalStateException("Missing " + build + " leaf " + leaf);
               }
            }
         }
      }

      switch (id) {
         case "catch_the_crown":
            placeTarget(target, p.x, p.y, p.z + 8.0, 180.0F);
            this.activeInnerSplash = this.spawnHusk(level, p.x + 1.5, p.y, p.z + 8.0, 180.0F);
            if (ally != null) {
               placeEntity(ally, p.x + 5.0, p.y, p.z + 5.0, 90.0F);
            }

            float[] rot = aimAt(player, target);
            yaw = rot[0];
            pitch = rot[1];
            break;
         case "drenching_crown":
            placeTarget(target, p.x, p.y, p.z + 8.0, 180.0F);
            this.activeInnerSplash = this.spawnHusk(level, p.x + 3.9, p.y, p.z + 8.0, 180.0F);
            if (ally != null) {
               placeEntity(ally, p.x + 6.0, p.y, p.z + 4.0, 90.0F);
            }

            float[] rot = aimAt(player, target);
            yaw = rot[0];
            pitch = rot[1];
            break;
         case "sharp_centre":
            placeTarget(target, p.x, p.y, p.z + 8.0, 180.0F);
            this.activeInnerSplash = this.spawnHusk(level, p.x + 1.0, p.y, p.z + 8.0, 180.0F);
            this.spawnHusk(level, p.x - 2.8, p.y, p.z + 8.0, 180.0F);
            if (ally != null) {
               placeEntity(ally, p.x + 4.8, p.y, p.z + 5.0, 90.0F);
            }

            float[] rot = aimAt(player, target);
            yaw = rot[0];
            pitch = rot[1];
            break;
         case "sheltering_spray":
         case "merciful_tide":
         case "purifying_spray":
         case "noble_retribution":
         case "noble_rebuke":
            placeTarget(target, p.x, p.y, p.z + 8.0, 180.0F);
            if (ally != null) {
               placeEntity(ally, p.x - 1.45, p.y, p.z + 7.15, -60.0F);
               if ("merciful_tide".equals(id)) {
                  ally.setHealth(21.0F);
               }
            }

            float[] rot = aimAt(player, target);
            yaw = rot[0];
            pitch = rot[1];
            break;
         case "still_waters":
         case "grace_renewed":
         case "silver_veil":
            if (ally != null) {
               placeEntity(ally, p.x, p.y, p.z + 6.0, 180.0F);
               if ("still_waters".equals(id)) {
                  ally.setHealth(26.25F);
               }

               float[] rot = aimAt(player, ally);
               yaw = rot[0];
               pitch = rot[1];
            }

            placeTarget(target, p.x + 2.0, p.y, p.z + 6.0, 90.0F);
            break;
         case "chosen_ward":
            if (ally != null) {
               placeEntity(ally, p.x, p.y, p.z + 13.0, 180.0F);
               ally.setHealth(21.0F);
               float[] rot = aimAt(player, ally);
               yaw = rot[0];
               pitch = rot[1];
            }

            placeTarget(target, p.x + 10.0, p.y, p.z + 10.0, 180.0F);
            break;
         case "royal_promise":
            if (hostileRoyal()) {
               placeTarget(target, p.x, p.y, p.z + 8.0, 180.0F);
               if (ally != null) {
                  placeEntity(ally, p.x + 3.0, p.y, p.z + 8.0, 90.0F);
               }

               float[] rot = aimAt(player, target);
               yaw = rot[0];
               pitch = rot[1];
            } else if (ally != null) {
               placeTarget(target, p.x + 8.0, p.y, p.z + 8.0, 180.0F);
               placeEntity(ally, p.x, p.y, p.z + 6.0, 180.0F);
               float[] rot = aimAt(player, ally);
               yaw = rot[0];
               pitch = rot[1];
            }
            break;
         default:
            placeTarget(target, p.x, p.y, p.z + 8.0, 180.0F);
            if (ally != null) {
               placeEntity(ally, p.x + 1.45, p.y, p.z + 7.15, 60.0F);
            }

            float[] rot = aimAt(player, target);
            yaw = rot[0];
            pitch = rot[1];
      }

      this.preparedYaw = yaw;
      this.preparedPitch = pitch;
      player.teleportTo(level, p.x, p.y, p.z, Set.of(), yaw, pitch, true);
      player.setYRot(yaw);
      player.setXRot(pitch);
      player.setYHeadRot(yaw);
      player.setYBodyRot(yaw);
      CloverAimServer.update(player, null, Vec3.ZERO);
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      long now = player.level().getGameTime();
      String id = node.id();
      this.resetPhaseTracking(mc, player, target, ally, id, isTaken, now);
      PagePresentation.clear(player);
      player.setYRot(this.preparedYaw);
      player.setXRot(this.preparedPitch);
      player.setYHeadRot(this.preparedYaw);
      player.setYBodyRot(this.preparedYaw);
      float cy = this.preparedYaw;
      float cp = this.preparedPitch;
      mc.execute(() -> {
         mc.options.keyRight.setDown(false);
         mc.options.keyLeft.setDown(false);
         CloverShoulderCamera.setQaDisableShoulder(true);
         if (mc.player != null) {
            mc.player.setYRot(cy);
            mc.player.setYHeadRot(cy);
            mc.player.setXRot(cp);
         }
      });
      CloverAimServer.update(player, null, Vec3.ZERO);
      CloverMana.set(player, Math.min(CloverMana.max(player), 40.0));
      if (!isShieldNode(id)) {
         for (long t = 26L; t <= 29L; t++) {
            this.scheduled.add(new NoelleSkillQaDriver.ScheduledAction(now + t, () -> {
               if (player.isAlive()) {
                  player.setYRot(this.preparedYaw);
                  player.setXRot(this.preparedPitch);
                  player.setYHeadRot(this.preparedYaw);
                  player.setYBodyRot(this.preparedYaw);
                  CloverAimServer.update(player, null, Vec3.ZERO);
               }
            }));
         }
      }

      if ("a_second_drop".equals(id) || "thread_the_spray".equals(id) || "sharp_centre".equals(id)) {
         CloverNoelleCombat.primeDirectHitForQa(player, target, now - 40L);
      }

      if ("royal_reservoir".equals(id)) {
         CloverNoelleCombat.soakForQa(target, 120);
      }

      if ("purifying_spray".equals(id) && ally != null) {
         ally.setRemainingFireTicks(120);
         ally.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 120, 0));
      }

      if (ally != null && ("noble_retribution".equals(id) || "sheltering_spray".equals(id) || "merciful_tide".equals(id) || "purifying_spray".equals(id))) {
         Combat.strike(target, ally, new Strike(2.0F, -1, 0.0, Strike.Kind.HAND, 0.0, target.position(), 0.0, false));
      }

      String moveId = isShieldNode(id) ? "noelle_water_shield" : "noelle_sea_dragons_waterball";
      CloverGrimoires.Book book = CloverGrimoires.book("noelle");
      this.castAccepted = book != null && CloverCastService.tryCastSkillMove(player, book, moveId);
      CloverCastService.Running running = this.castAccepted ? CloverCastService.casting(player) : null;
      this.castLead = running == null ? 0L : player.level().getGameTime() - running.startTick();
      this.manaAfterCast = CloverMana.current(player);

      int waitTicks = switch (id) {
         case "distant_bead" -> 43;
         case "swift_current" -> 36;
         case "a_second_drop" -> 46;
         case "catch_the_crown" -> 48;
         case "drenching_crown" -> 42;
         case "royal_reservoir" -> 42;
         case "sharp_centre" -> 48;
         case "thread_the_spray", "wading_step" -> {
            Input strafe = new Input(false, false, true, false, false, false, false);
            this.scheduled.add(new NoelleSkillQaDriver.ScheduledAction(now + 13L, () -> mc.execute(() -> mc.options.keyLeft.setDown(true))));

            for (long t = 13L; t <= 24L; t++) {
               this.scheduled.add(new NoelleSkillQaDriver.ScheduledAction(now + t, () -> player.setLastClientInput(strafe)));
            }

            yield 22;
         }
         case "stand_behind_me" -> {
            this.scheduled.add(new NoelleSkillQaDriver.ScheduledAction(now + 50L, () -> {
               if (target.isAlive() && player.isAlive()) {
                  Vec3 p = player.position();
                  placeTarget(target, p.x, p.y, p.z + 1.4, 180.0F);
                  player.invulnerableTime = 0;
                  double before = player.getHealth();
                  Combat.strike(target, player, new Strike(8.0F, -1, 0.0, Strike.Kind.HAND, 0.0, target.position(), 0.0, false));
                  this.playerHpLostOnMelee = Math.max(0.0, before - player.getHealth());
               }
            }));
            yield 54;
         }
         case "noble_rebuke" -> {
            this.scheduled.add(new NoelleSkillQaDriver.ScheduledAction(now + 50L, () -> {
               if (ally != null && target.isAlive() && ally.isAlive()) {
                  ally.invulnerableTime = 0;
                  double before = ally.getHealth();
                  Combat.strike(target, ally, new Strike(10.0F, -1, 0.0, Strike.Kind.HAND, 0.0, target.position(), 0.0, false));
                  this.allyHpLostOnMelee = Math.max(0.0, before - ally.getHealth());
               }
            }));
            yield 54;
         }
         case "sheltering_spray", "merciful_tide", "purifying_spray", "noble_retribution" -> 44;
         case "chosen_ward" -> 35;
         case "silver_veil" -> 35;
         case "still_waters" -> 196;
         case "grace_renewed" -> {
            if (ally != null) {
               this.scheduled.add(new NoelleSkillQaDriver.ScheduledAction(now + 42L, () -> {
                  if (ally.isAlive() && target.isAlive()) {
                     ally.invulnerableTime = 0;
                     Combat.strike(target, ally, new Strike(20.0F, -1, 0.0, Strike.Kind.HAND, 0.0, target.position(), 0.0, false));
                  }
               }));
            }

            yield 46;
         }
         case "royal_promise" -> {
            if (!hostileRoyal()) {
               yield 39;
            } else {
               int tellAt = CloverNoelleKit.page("noelle_water_shield").tellAt();
               this.scheduled.add(new NoelleSkillQaDriver.ScheduledAction(now + tellAt + 1L, () -> {
                  for (SkillCueState cue : CloverSkills.cuesVisibleTo(player, target)) {
                     if ("observers".equals(cue.text("visibleTo", ""))) {
                        PacketDistributor.sendToPlayer(player, new SkillCuePayload(player.getId(), false, cue), new CustomPacketPayload[0]);
                     }
                  }
               }));
               if ("standing".equals(REVIEW_VARIANT)) {
                  yield 22;
               } else {
                  for (int step = 1; step <= 10; step++) {
                     this.scheduled
                        .add(new NoelleSkillQaDriver.ScheduledAction(now + tellAt + step, () -> target.move(MoverType.SELF, new Vec3(-0.216, 0.0, 0.0))));
                  }

                  yield 25;
               }
            }
         }
         default -> 42;
      };
      this.activeCaptureTick = now + Math.max(waitTicks, this.extraCaptureTicks(node).stream().mapToInt(Integer::intValue).max().orElse(waitTicks));
      return waitTicks;
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      this.scheduled.clear();
      long now = player.level().getGameTime();
      this.observeLiveMetrics(now);

      for (SkillCueState c : readClientCues(mc, player.getId())) {
         this.phaseSeenCues.put(c.kind(), c);
      }

      this.recordPhaseSnapshot(node.id(), isTaken);
      if ("royal_promise".equals(node.id()) && hostileRoyal()) {
         if (isTaken) {
            this.royalTakenCaught = CloverNoelleCombat.drowning(target);
         } else {
            this.royalBaseCaught = CloverNoelleCombat.drowning(target);
         }
      }

      if (target instanceof Mob mob) {
         mob.setNoAi(true);
      }

      player.setLastClientInput(Input.EMPTY);
      releaseMovement(mc);
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      for (SkillCueState c : readClientCues(mc, player.getId())) {
         this.phaseSeenCues.put(c.kind(), c);
      }

      if (this.activeNodeId != null) {
         this.recordPhaseSnapshot(this.activeNodeId, this.activeTaken);
      }

      player.setLastClientInput(Input.EMPTY);
      releaseMovement(mc);
      this.clearActivePhase();
      this.cleanupFixtures(player.level());
      String id = node.id();
      NoelleSkillQaDriver.Metrics base = this.untaken.getOrDefault(id, NoelleSkillQaDriver.Metrics.EMPTY);
      NoelleSkillQaDriver.Metrics cur = this.taken.getOrDefault(id, NoelleSkillQaDriver.Metrics.EMPTY);

      return switch (id) {
         case "distant_bead" -> check(
            cur.castAccepted() && cur.targetHpLost() - base.targetHpLost() >= 0.9 && cur.seenCues().contains("precision_tier_1"),
            "distant_bead hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
         );
         case "swift_current" -> check(
            cur.castAccepted() && base.impactAge() > 0L && cur.impactAge() > 0L && cur.impactAge() < base.impactAge(),
            "swift_current impact tick base="
               + base.impactAge()
               + " taken="
               + cur.impactAge()
               + " hp base="
               + fmt(base.targetHpLost())
               + " taken="
               + fmt(cur.targetHpLost())
         );
         case "a_second_drop" -> check(
            cur.castAccepted() && cur.targetHpLost() - base.targetHpLost() >= 1.15 && cur.seenCues().contains("precision_tier_2"),
            "a_second_drop hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
         );
         case "drenching_crown" -> check(
            cur.castAccepted()
               && base.splashInnerSoakLeft() == 0L
               && cur.splashInnerSoakLeft() > 0L
               && base.splashInnerHpLost() < 0.01
               && cur.splashInnerHpLost() >= 1.8
               && cur.splashInnerHpLost() <= 2.05
               && cur.seenCues().contains("drench_crown"),
            "drenching_crown outerSoak base="
               + base.splashInnerSoakLeft()
               + " taken="
               + cur.splashInnerSoakLeft()
               + " outerHp base="
               + fmt(base.splashInnerHpLost())
               + " taken="
               + fmt(cur.splashInnerHpLost())
         );
         case "thread_the_spray" -> check(
            cur.castAccepted() && base.castLead() == 0L && cur.castLead() == NoelleSkillRules.THREAD_THE_SPRAY_LEAD_TICKS,
            "thread_the_spray castLead base=" + base.castLead() + " taken=" + cur.castLead()
         );
         case "catch_the_crown" -> {
            NoelleSkillQaDriver.Metrics earlyBase = this.crownAtImpact.getOrDefault(false, NoelleSkillQaDriver.Metrics.EMPTY);
            NoelleSkillQaDriver.Metrics earlyTaken = this.crownAtImpact.getOrDefault(true, NoelleSkillQaDriver.Metrics.EMPTY);
            yield check(
               cur.castAccepted()
                  && earlyTaken.targetSoakLeft() - earlyBase.targetSoakLeft() >= 22L
                  && earlyTaken.splashInnerSoakLeft() > 0L
                  && base.targetSoakLeft() == 0L
                  && cur.targetSoakLeft() > 0L
                  && cur.seenCues().contains("catch_the_crown"),
               "catch_the_crown direct at 171 base=" + base.targetSoakLeft() + " taken=" + cur.targetSoakLeft()
            );
         }
         case "royal_reservoir" -> check(
            cur.castAccepted() && cur.manaDelta() - base.manaDelta() >= 2.8,
            "royal_reservoir manaDelta base=" + fmt(base.manaDelta()) + " taken=" + fmt(cur.manaDelta())
         );
         case "sharp_centre" -> check(
            cur.castAccepted()
               && cur.targetHpLost() - base.targetHpLost() >= 1.8
               && base.splashInnerHpLost() - cur.splashInnerHpLost() >= 1.8
               && cur.seenCues().contains("precision_tier_3")
               && cur.seenCues().contains("sharp_contact"),
            "sharp_centre direct base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
         );
         case "stand_behind_me" -> check(
            cur.castAccepted()
               && base.playerHpLostOnMelee() > 0.0
               && cur.playerHpLostOnMelee() < base.playerHpLostOnMelee() * 0.93
               && cur.seenCues().contains("stand_behind_me"),
            "stand_behind_me meleeHp base=" + fmt(base.playerHpLostOnMelee()) + " taken=" + fmt(cur.playerHpLostOnMelee())
         );
         case "noble_rebuke" -> check(
            cur.castAccepted()
               && base.allyHpLostOnMelee() > 0.0
               && cur.allyHpLostOnMelee() < base.allyHpLostOnMelee() * 0.85
               && cur.seenCues().contains("stand_behind_me"),
            "noble_rebuke allyMeleeHp base=" + fmt(base.allyHpLostOnMelee()) + " taken=" + fmt(cur.allyHpLostOnMelee())
         );
         case "wading_step" -> check(
            cur.castAccepted() && Math.abs(base.peakCastSpeed() - 0.6) < 0.02 && Math.abs(cur.peakCastSpeed() - 0.85) < 0.02,
            "wading_step castSpeed base=" + fmt(base.peakCastSpeed()) + " taken=" + fmt(cur.peakCastSpeed())
         );
         case "sheltering_spray" -> check(
            cur.castAccepted() && base.allySprayPool() <= 0.01F && Math.abs(cur.allySprayPool() - 2.0F) < 0.05F && cur.seenCues().contains("shelter"),
            "sheltering_spray pool base=" + fmt(base.allySprayPool()) + " taken=" + fmt(cur.allySprayPool())
         );
         case "merciful_tide" -> check(
            cur.castAccepted() && Math.abs(cur.allySprayPool() - 4.0F) < 0.05F && cur.seenCues().contains("shelter_merciful"),
            "merciful_tide pool base=" + fmt(base.allySprayPool()) + " taken=" + fmt(cur.allySprayPool())
         );
         case "purifying_spray" -> check(
            cur.castAccepted() && cur.allyFireTicks() == 0 && !cur.allySlowed() && cur.allyFireproofLeft() > 0L && cur.seenCues().contains("purify"),
            "purifying_spray fire=" + cur.allyFireTicks() + " slow=" + cur.allySlowed() + " fp=" + cur.allyFireproofLeft()
         );
         case "noble_retribution" -> check(
            cur.castAccepted() && cur.targetHpLost() - base.targetHpLost() >= 1.4 && cur.seenCues().contains("retribution"),
            "noble_retribution hp base=" + fmt(base.targetHpLost()) + " taken=" + fmt(cur.targetHpLost())
         );
         case "still_waters" -> check(
            cur.castAccepted() && base.allyHpGained() < 0.1 && cur.allyHpGained() >= 3.5 && cur.seenCues().contains("still_waters"),
            "still_waters heal base=" + fmt(base.allyHpGained()) + " taken=" + fmt(cur.allyHpGained())
         );
         case "chosen_ward" -> check(
            cur.castAccepted()
               && base.allyShieldPool() <= 0.01F
               && cur.allyShieldPool() >= 10.0F
               && cur.extendedReach()
               && cur.seenCues().contains("chosen_ward"),
            "chosen_ward allyPool base=" + fmt(base.allyShieldPool()) + " taken=" + fmt(cur.allyShieldPool())
         );
         case "grace_renewed" -> check(
            cur.castAccepted() && base.shieldCooldownLeft() - cur.shieldCooldownLeft() >= 55L,
            "grace_renewed cdLeft base=" + base.shieldCooldownLeft() + " taken=" + cur.shieldCooldownLeft()
         );
         case "silver_veil" -> check(
            cur.castAccepted() && cur.allyShieldLeft() - base.allyShieldLeft() >= 55L,
            "silver_veil shieldLeft base=" + base.allyShieldLeft() + " taken=" + cur.allyShieldLeft()
         );
         case "royal_promise" -> {
            if (hostileRoyal()) {
               boolean standing = "standing".equals(REVIEW_VARIANT);
               yield check(
                  base.castAccepted()
                     && cur.castAccepted()
                     && this.royalBaseCaught
                     && this.royalTakenCaught == standing
                     && Math.abs(base.hostileCatchRadius() - 2.5) < 0.02
                     && Math.abs(cur.hostileCatchRadius() - 1.75) < 0.02,
                  "royal_promise caught base=" + this.royalBaseCaught + " taken=" + this.royalTakenCaught
               );
            } else {
               String lifecycleErr = verifyLifecycle(player);
               yield check(
                  cur.castAccepted()
                     && Math.abs(base.allyShieldMax() - 10.5) < 0.25
                     && Math.abs(cur.allyShieldMax() - 13.65) < 0.25
                     && cur.seenCues().contains("royal_crest")
                     && lifecycleErr == null,
                  "royal_promise poolMax base="
                     + fmt(base.allyShieldMax())
                     + " taken="
                     + fmt(cur.allyShieldMax())
                     + (lifecycleErr == null ? " lifecycle=OK" : " lifecycleErr=" + lifecycleErr)
               );
            }
         }
         default -> SkillTreeScenario.CheckOutcome.pass("checked " + id);
      };
   }

   private void resetPhaseTracking(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, String nodeId, boolean isTaken, long now
   ) {
      this.scheduled.clear();
      this.phaseSeenCues = new ConcurrentHashMap<>();
      this.activeMc = mc;
      this.activeNodeId = nodeId;
      this.activeTaken = isTaken;
      this.activeStartTick = now;
      this.activeCaptureTick = now + 45L;
      this.activePlayer = player;
      this.activeTarget = target;
      this.activeAlly = ally;
      this.castAccepted = false;
      this.spellPower = CloverStats.derived(player).spellDamage();
      this.targetStartHp = target.getHealth();
      this.targetStartPos = target.position();
      this.innerSplashStartHp = this.activeInnerSplash == null ? 0.0 : this.activeInnerSplash.getHealth();
      this.manaAfterCast = CloverMana.current(player);
      this.playerHpLostOnMelee = 0.0;
      this.allyHpLostOnMelee = 0.0;
      this.allyStartHp = ally == null ? 0.0 : ally.getHealth();
      this.peakCastSpeed = 1.0;
      this.allyPeakShieldPool = 0.0F;
      this.allyPeakShieldMax = 0.0F;
      this.allyPeakShieldLeft = 0L;
      this.allyPeakSprayPool = 0.0F;
      this.allyPeakFireproofLeft = 0L;
      this.castExtendedReach = false;
      this.castLead = 0L;
      this.impactAge = -1L;
      this.castHostileCatchRadius = 2.5;
   }

   private void clearActivePhase() {
      this.scheduled.clear();
      this.activeNodeId = null;
      this.activeMc = null;
      this.activePlayer = null;
      this.activeTarget = null;
      this.activeAlly = null;
   }

   private static void releaseMovement(Minecraft mc) {
      mc.execute(() -> {
         mc.options.keyRight.setDown(false);
         mc.options.keyLeft.setDown(false);
      });
   }

   private void cleanupFixtures(ServerLevel level) {
      for (Entry<BlockPos, BlockState> entry : this.savedBlocks.entrySet()) {
         level.setBlockAndUpdate(entry.getKey(), entry.getValue());
      }

      this.savedBlocks.clear();

      for (LivingEntity mob : this.extraMobs) {
         CloverNoelleCombat.resetForQa(mob);
         if (!mob.isRemoved()) {
            mob.discard();
         }
      }

      this.extraMobs.clear();
      this.activeInnerSplash = null;
   }

   private void purgeArenaNoise(ServerLevel level, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally) {
      RewardChestEntity standing = RewardChests.standing(player);
      if (standing != null) {
         standing.discard();
      }

      AABB box = player.getBoundingBox().inflate(36.0);

      for (Entity e : level.getEntities(player, box)) {
         if (e != target
            && e != ally
            && !this.extraMobs.contains(e)
            && (e instanceof RewardChestEntity || e instanceof ItemEntity || e instanceof LivingEntity)) {
            e.discard();
         }
      }

      for (int slot = 1; slot < player.getInventory().getContainerSize(); slot++) {
         if (!player.getInventory().getItem(slot).isEmpty()) {
            player.getInventory().setItem(slot, ItemStack.EMPTY);
         }
      }
   }

   private static List<SkillCueState> readClientCues(Minecraft mc, int casterId) {
      return ClientSkills.cues(casterId);
   }

   private Husk spawnHusk(ServerLevel level, double x, double y, double z, float yaw) {
      Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (mob == null) {
         throw new IllegalStateException("Failed to create QA Husk");
      } else {
         mob.setNoAi(true);
         mob.setInvulnerable(false);
         mob.setPersistenceRequired();
         configureHusk(mob, 120.0, 0.0);
         placeTarget(mob, x, y, z, yaw);
         level.addFreshEntity(mob);
         this.extraMobs.add(mob);
         return mob;
      }
   }

   private static void configureHusk(LivingEntity target, double maxHp, double kbResist) {
      if (target instanceof Mob mob) {
         mob.setNoAi(true);
      }

      AttributeInstance spd = target.getAttribute(Attributes.MOVEMENT_SPEED);
      if (spd != null) {
         spd.setBaseValue(0.23);
      }

      AttributeInstance hp = target.getAttribute(Attributes.MAX_HEALTH);
      if (hp != null) {
         hp.setBaseValue(maxHp);
      }

      AttributeInstance armor = target.getAttribute(Attributes.ARMOR);
      if (armor != null) {
         armor.setBaseValue(0.0);
      }

      AttributeInstance kb = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kb != null) {
         kb.setBaseValue(kbResist);
      }

      target.setHealth((float)maxHp);
      target.setDeltaMovement(Vec3.ZERO);
      target.clearFire();
      target.invulnerableTime = 0;
   }

   private static void placeTarget(LivingEntity target, double x, double y, double z, float yaw) {
      placeEntity(target, x, y, z, yaw);
   }

   private static void placeEntity(LivingEntity entity, double x, double y, double z, float yaw) {
      entity.snapTo(x, y, z, yaw, 0.0F);
      entity.setYHeadRot(yaw);
      entity.setYBodyRot(yaw);
      entity.setDeltaMovement(Vec3.ZERO);
   }

   private static float[] aimAt(ServerPlayer player, LivingEntity entity) {
      return CloverAimMath.rotation(entity.getBoundingBox().getCenter().subtract(player.getEyePosition()));
   }

   private static void ensureAllyTeam(ServerLevel level, ServerPlayer player, @Nullable LivingEntity ally) {
      Scoreboard sb = level.getScoreboard();
      PlayerTeam team = sb.getPlayerTeam("noelle_qa_ally");
      if (team == null) {
         team = sb.addPlayerTeam("noelle_qa_ally");
      }

      sb.addPlayerToTeam(player.getScoreboardName(), team);
      if (ally != null) {
         sb.addPlayerToTeam(ally.getScoreboardName(), team);
      }
   }

   private static boolean hostileRoyal() {
      return "alternate".equals(REVIEW_VARIANT) || "standing".equals(REVIEW_VARIANT);
   }

   @Override
   public int prepareTicks(SkillTreeDef.Node node, boolean isTaken) {
      if (isTaken && "royal_promise".equals(node.id()) && hostileRoyal()) {
         CloverNoelleKit.Bind bind = CloverNoelleKit.bind();
         return Math.min(CloverNoelleKit.page("noelle_water_shield").drown().ticks(), bind.maxTicks()) + bind.immune();
      } else {
         return 0;
      }
   }

   private static boolean isShieldNode(String id) {
      return "still_waters".equals(id) || "chosen_ward".equals(id) || "grace_renewed".equals(id) || "silver_veil".equals(id) || "royal_promise".equals(id);
   }

   private static boolean needsSurvival(String id) {
      return "stand_behind_me".equals(id) || "royal_reservoir".equals(id) || "still_waters".equals(id);
   }

   @Nullable
   private static String verifyLifecycle(ServerPlayer player) {
      CloverGrimoires.Book noelle = CloverGrimoires.book("noelle");
      CloverGrimoires.Book other = CloverGrimoires.book("yuno");
      CloverGrimoireItem otherItem = CloverItems.GRIMOIRES
         .stream()
         .map(h -> (CloverGrimoireItem)h.get())
         .filter(g -> "yuno".equals(g.book().id()))
         .findFirst()
         .orElse(null);
      if (noelle != null && other != null && otherItem != null) {
         ItemStack savedMain = player.getMainHandItem().copy();
         player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(otherItem));
         CloverPlayerGrimoire.bind(player, other);
         CloverSkills.onContextChanged(player);
         boolean swappedOff = !"noelle".equals(CloverSkills.of(player).book());
         player.setItemInHand(InteractionHand.MAIN_HAND, savedMain);
         CloverPlayerGrimoire.bind(player, noelle);
         CloverSkills.onContextChanged(player);
         boolean restored = "noelle".equals(CloverSkills.of(player).book()) && CloverSkills.of(player).active("royal_promise");
         if (!swappedOff) {
            return "book_swap_did_not_switch";
         }

         if (!restored) {
            return "book_swap_did_not_restore_nodes";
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

   private static SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private record Metrics(
      boolean castAccepted,
      double spellPower,
      double targetHpLost,
      double targetPush,
      long targetSoakLeft,
      double splashInnerHpLost,
      long splashInnerSoakLeft,
      double playerHpLostOnMelee,
      double allyHpLostOnMelee,
      double allyHpGained,
      int allyFireTicks,
      boolean allySlowed,
      double peakCastSpeed,
      double manaDelta,
      float allyShieldPool,
      float allyShieldMax,
      long allyShieldLeft,
      float allySprayPool,
      long allyFireproofLeft,
      long shieldCooldownLeft,
      boolean extendedReach,
      double hostileCatchRadius,
      long castLead,
      long impactAge,
      Set<String> seenCues
   ) {
      static final NoelleSkillQaDriver.Metrics EMPTY = new NoelleSkillQaDriver.Metrics(
         false, 1.0, 0.0, 0.0, 0L, 0.0, 0L, 0.0, 0.0, 0.0, 0, false, 1.0, 0.0, 0.0F, 0.0F, 0L, 0.0F, 0L, 0L, false, 2.5, 0L, -1L, Set.of()
      );
   }

   private record ScheduledAction(long atTick, Runnable action) {
   }
}
