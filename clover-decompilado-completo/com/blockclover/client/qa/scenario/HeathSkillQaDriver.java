package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.HeathSkillRules;
import com.blockclover.quest.QuestQa;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillEngine;
import com.blockclover.skill.SkillSave;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTreeRules;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class HeathSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static final String TEAM = "cloverQaHeathSkill";
   private static final String VARIANT = System.getProperty("blockclover.qa.variant", "");
   private static final HeathSkillQaDriver INSTANCE = new HeathSkillQaDriver();
   private static boolean registered;
   private final List<HeathSkillQaDriver.Scheduled> preStepTasks = new ArrayList<>();
   private final List<HeathSkillQaDriver.Scheduled> postStepTasks = new ArrayList<>();
   private final Map<String, HeathSkillQaDriver.Metrics> untakenMetrics = new HashMap<>();
   private final Map<String, HeathSkillQaDriver.Metrics> takenMetrics = new HashMap<>();
   private final List<UUID> extraEnemyIds = new ArrayList<>();
   @Nullable
   private UUID meleeAttackerId;
   private double anchorX;
   private double anchorY;
   private double anchorZ;

   private HeathSkillQaDriver() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("heath", INSTANCE);
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, INSTANCE::onServerTickPre);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOW, INSTANCE::onServerTickPost);
      }
   }

   private void onServerTickPre(Post event) {
      runDue(event.getServer(), this.preStepTasks);
   }

   private void onServerTickPost(Post event) {
      runDue(event.getServer(), this.postStepTasks);
   }

   private static void runDue(MinecraftServer server, List<HeathSkillQaDriver.Scheduled> queue) {
      if (!queue.isEmpty()) {
         long now = server.overworld().getGameTime();
         List<HeathSkillQaDriver.Scheduled> due = new ArrayList<>();
         queue.removeIf(sx -> {
            if (sx.tick <= now) {
               due.add(sx);
               return true;
            } else {
               return false;
            }
         });

         for (HeathSkillQaDriver.Scheduled s : due) {
            s.task.run();
         }
      }
   }

   private void clearTemporaryWorld(ServerLevel level) {
      for (UUID uid : this.extraEnemyIds) {
         Entity e = level.getEntity(uid);
         if (e != null) {
            e.discard();
         }
      }

      this.extraEnemyIds.clear();
      this.meleeAttackerId = null;
   }

   @Nullable
   private UUID spawnExtraHusk(ServerLevel level, double x, double y, double z, float yaw) {
      Husk husk = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (husk == null) {
         return null;
      } else {
         husk.setNoAi(true);
         husk.setPersistenceRequired();
         setHealthy(husk, 60.0);
         place(husk, x, y, z, yaw);
         level.addFreshEntity(husk);
         UUID uid = husk.getUUID();
         this.extraEnemyIds.add(uid);
         return uid;
      }
   }

   @Nullable
   private static LivingEntity entityById(ServerLevel level, @Nullable UUID uid) {
      if (uid == null) {
         return null;
      } else {
         return level.getEntity(uid) instanceof LivingEntity l ? l : null;
      }
   }

   private static void aimHeadAt(LivingEntity viewer, Vec3 lookAt) {
      Vec3 eye = viewer.getEyePosition();
      double dx = lookAt.x - eye.x;
      double dy = lookAt.y - eye.y;
      double dz = lookAt.z - eye.z;
      double flat = Math.hypot(dx, dz);
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.max(1.0E-6, flat)));
      viewer.setYRot(yaw);
      viewer.setXRot(pitch);
      viewer.setYHeadRot(yaw);
      viewer.setYBodyRot(yaw);
   }

   private void ensureUnlocked(ServerPlayer player, @Nullable LivingEntity ally) {
      if (CloverStats.stats(player).level() < 10) {
         for (String quest : SkillTreeRules.MILESTONE_QUESTS.values()) {
            QuestQa.complete(player, quest);
         }

         CloverStats.setLevel(player, 10);
         CloverGrimoires.Book heath = CloverGrimoires.book("heath");
         if (heath != null) {
            CloverPlayerGrimoire.acquire(player, heath);
         }

         CloverSkills.onContextChanged(player);
      }

      if (ally != null && !player.isAlliedTo(ally)) {
         ServerScoreboard board = player.level().getScoreboard();
         PlayerTeam team = board.getPlayerTeam("cloverQaHeathSkill");
         if (team == null) {
            team = board.addPlayerTeam("cloverQaHeathSkill");
         }

         board.addPlayerToTeam(player.getScoreboardName(), team);
         board.addPlayerToTeam(ally.getScoreboardName(), team);
      }
   }

   private static void setHealthy(LivingEntity e, double maxHp) {
      AttributeInstance attr = e.getAttribute(Attributes.MAX_HEALTH);
      if (attr != null) {
         attr.setBaseValue(maxHp);
      }

      e.setHealth((float)maxHp);
      e.invulnerableTime = 0;
      e.setDeltaMovement(Vec3.ZERO);
   }

   private static void facePoint(ServerPlayer player, Vec3 target) {
      Vec3 eye = player.getEyePosition();
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      double flat = Math.hypot(dx, dz);
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.max(1.0E-6, flat)));
      player.setYRot(yaw);
      player.setXRot(pitch);
      player.setYHeadRot(yaw);
      player.setYBodyRot(yaw);
      CloverAimServer.update(player, target, eye);
   }

   private static void stepGrounded(LivingEntity e, double dx, double dz) {
      double ox = e.getX();
      double oy = e.getY();
      double oz = e.getZ();
      e.xo = ox;
      e.yo = oy;
      e.zo = oz;
      e.setSprinting(false);
      e.setOnGround(true);
      e.setPos(ox + dx, oy, oz + dz);
      if (e instanceof ServerPlayer sp) {
         sp.connection.teleport(new PositionMoveRotation(sp.position(), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
      }
   }

   private static void place(LivingEntity e, double x, double y, double z, float yaw) {
      e.snapTo(x, y, z, yaw, 0.0F);
      e.setYHeadRot(yaw);
      e.setYBodyRot(yaw);
      e.setOnGround(true);
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean taken) {
      ServerLevel level = player.level();
      this.preStepTasks.clear();
      this.postStepTasks.clear();
      this.clearTemporaryWorld(level);
      this.ensureUnlocked(player, ally);
      player.setGameMode(GameType.SURVIVAL);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.getFoodData().setFoodLevel(20);
      player.setHealth(player.getMaxHealth());
      player.invulnerableTime = 0;
      player.setDeltaMovement(Vec3.ZERO);
      if (target != null) {
         setHealthy(target, 60.0);
      }

      if (ally != null) {
         setHealthy(ally, 60.0);
      }

      Combat.forgetKits(player);
      if (target != null) {
         Combat.forgetKits(target);
      }

      if (ally != null) {
         Combat.forgetKits(ally);
      }

      CloverHeathCombat.qaReset(player, target, ally);
      CloverMana.set(player, CloverMana.max(player));
      this.anchorX = player.getX();
      this.anchorY = player.getY();
      this.anchorZ = player.getZ();

      for (Entity stray : level.getEntities(
         (Entity)null, player.getBoundingBox().inflate(18.0, 8.0, 18.0), e -> !(e instanceof Player) && e != target && e != ally
      )) {
         stray.discard();
      }

      String id = node.id();
      switch (id) {
         case "biting_rime":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 6.5, 180.0F);
            }

            this.meleeAttackerId = this.spawnExtraHusk(level, this.anchorX - 1.5, this.anchorY, this.anchorZ + 1.0, 120.0F);
            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 6.5));
            break;
         case "freeze_mantle":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 4.5, 180.0F);
            }

            this.meleeAttackerId = this.spawnExtraHusk(level, this.anchorX - 1.2, this.anchorY, this.anchorZ - 0.8, 300.0F);
            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.5, this.anchorZ + 4.5));
            break;
         case "brittle_frost":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 2.2, 180.0F);
               CloverHeathCombat.qaSeedFrost(target, 3, 140);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 2.2));
            break;
         case "clean_break":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 6.5, 180.0F);
            }

            this.meleeAttackerId = this.spawnExtraHusk(level, this.anchorX - 1.5, this.anchorY, this.anchorZ + 1.0, 120.0F);
            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 6.5));
            break;
         case "measured_breath":
            CloverMana.set(player, Math.max(20.0, CloverMana.max(player) - 10.0));
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 7.5, 180.0F);
               CloverHeathCombat.qaSeedFrost(target, 2, 140);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 7.5));
            break;
         case "hour_hand":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 4.5, 180.0F);
               CloverHeathCombat.qaSeedFrost(target, 1, 140);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.5, this.anchorZ + 4.5));
            break;
         case "blue_needle":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 7.5, 180.0F);
               CloverHeathCombat.qaSeedFrost(target, 2, 140);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 7.5));
            break;
         case "rime_dial":
         case "rime_burst":
         case "twin_rime":
         case "unbroken_rime":
            if (ally != null) {
               place(ally, this.anchorX + 2.2, this.anchorY, this.anchorZ + 4.6, 150.0F);
            }

            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 6.5, 180.0F);
            }

            this.meleeAttackerId = this.spawnExtraHusk(level, this.anchorX - 1.2, this.anchorY, this.anchorZ + 3.5, 90.0F);
            LivingEntity second = entityById(level, this.meleeAttackerId);
            if (id.equals("twin_rime") && second != null) {
               ServerScoreboard board = level.getScoreboard();
               PlayerTeam team = player.getTeam();
               if (team == null) {
                  team = board.getPlayerTeam("cloverQaHeathSkill") != null
                     ? board.getPlayerTeam("cloverQaHeathSkill")
                     : board.addPlayerTeam("cloverQaHeathSkill");
                  board.addPlayerToTeam(player.getScoreboardName(), team);
               }

               board.addPlayerToTeam(second.getScoreboardName(), team);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY, this.anchorZ + 3.5));
            break;
         case "minute_glass":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 7.5, 180.0F);
               CloverHeathCombat.qaSeedFrost(target, 1, 42);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 7.5));
            break;
         case "second_hand":
            CloverMana.set(player, Math.max(30.0, CloverMana.max(player) - 10.0));
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 8.0, 180.0F);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 8.0));
            break;
         case "cooled_nerves":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 3.0, 180.0F);
            }

            this.spawnExtraHusk(level, this.anchorX + 1.0, this.anchorY, this.anchorZ + 3.2, 180.0F);
            this.meleeAttackerId = this.spawnExtraHusk(level, this.anchorX + 0.3, this.anchorY, this.anchorZ - 1.8, 0.0F);
            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.5, this.anchorZ + 3.2));
            break;
         case "cold_ledger":
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + (VARIANT.equals("grounded") ? 8.0 : 11.8), 180.0F);
               CloverHeathCombat.qaSeedFrost(target, 3, 140);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 7.5));
            break;
         default:
            if (target != null) {
               place(target, this.anchorX, this.anchorY, this.anchorZ + 7.5, 180.0F);
            }

            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 7.5));
      }
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean taken) {
      String id = node.id();
      HeathSkillQaDriver.Metrics m = new HeathSkillQaDriver.Metrics();
      (taken ? this.takenMetrics : this.untakenMetrics).put(id, m);
      ServerLevel level = player.level();
      long t0 = level.getGameTime();
      double targetHp0 = target != null ? target.getHealth() : 0.0;
      m.manaBefore = CloverMana.current(player);
      switch (id) {
         case "last_grain": {
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 164L, () -> {
               if (target != null) {
                  CloverHeathCombat.qaSeedFrost(target, 1, 42);
                  facePoint(player, target.position().add(0.0, 0.9, 0.0));
                  m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
               }
            }));
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 195L, () -> {
               if (target != null) {
                  m.frostDuration = CloverHeathStatus.of(target).frostDuration();
               }
            }));
            int moment = SkillTreeScenario.primaryReviewMoment("heath", id);
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + moment, () -> {
               if (target != null) {
                  m.frost = CloverHeathStatus.of(target).frost();
               }
            }));
            return moment;
         }
         case "white_minute": {
            facePoint(player, target != null ? target.position().add(0.0, 0.9, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 5.0));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
            int wait = 30;
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + wait - 1L, () -> {
               if (target != null) {
                  CloverHeathStatus st = CloverHeathStatus.of(target);
                  m.frost = st.frost();
                  m.frostDuration = st.frostDuration();
               }
            }));
            return wait;
         }
         case "first_snow":
         case "minute_glass": {
            facePoint(player, target != null ? target.position().add(0.0, 0.9, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 5.0));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
            int wait = 34;
            String lockFamily = id.equals("first_snow") ? "heath_first_snow" : "heath_minute_glass";
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + wait - 1L, () -> {
               if (target != null) {
                  CloverHeathStatus st = CloverHeathStatus.of(target);
                  m.frost = st.frost();
                  m.frostDuration = st.frostDuration();
               }

               m.lockoutLeft = CloverSkills.cooldownLeft(player, lockFamily);
            }));
            return wait;
         }
         case "biting_rime":
            facePoint(player, target != null ? target.position().add(0.0, 0.9, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 6.5));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 31L, () -> {
               LivingEntity attacker = entityById(level, this.meleeAttackerId);
               if (attacker != null) {
                  m.frostBefore = CloverHeathCombat.qaFrostStacks(attacker);
                  m.playerDamage = strike(level, level.damageSources().mobAttack(attacker), player, 2.0);
                  m.frost = CloverHeathCombat.qaFrostStacks(attacker);
                  m.lockoutLeft = CloverSkills.cooldownLeft(player, "heath_biting_rime");
               }
            }));
            return SkillTreeScenario.primaryReviewMoment("heath", id);
         case "freeze_mantle": {
            facePoint(player, target != null ? target.position().add(0.0, 0.5, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.5, this.anchorZ + 4.5));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_ground_freeze");
            int moment = SkillTreeScenario.primaryReviewMoment("heath", id);
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + moment - 6L, () -> {
               LivingEntity attacker = entityById(level, this.meleeAttackerId);
               if (attacker != null) {
                  m.frostBefore = CloverHeathCombat.qaFrostStacks(attacker);
                  m.playerDamage = strike(level, level.damageSources().mobAttack(attacker), player, 1.0);
                  m.frost = CloverHeathCombat.qaFrostStacks(attacker);
               }
            }));
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + moment - 1L, () -> {
               m.coatPool = CloverHeathCombat.qaCoatPool(player);
               m.coatLeft = CloverHeathCombat.qaCoatLeft(player);
               if (target != null) {
                  m.freezeDuration = (int)Math.max(0L, CloverHeathStatus.of(target).frozenEnd() - level.getGameTime());
               }
            }));
            return moment;
         }
         case "brittle_frost": {
            int moment = SkillTreeScenario.primaryReviewMoment("heath", id);
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + moment - 2L, () -> {
               if (target != null) {
                  CloverHeathCombat.qaSeedFrost(target, 3, 140);
                  facePoint(player, target.position().add(0.0, 0.9, 0.0));
                  m.targetDamage = strike(level, level.damageSources().playerAttack(player), target, 4.0);
                  m.frost = CloverHeathCombat.qaFrostStacks(target);
               }
            }));
            m.castAccepted = true;
            return moment;
         }
         case "heel_prints":
            facePoint(player, target != null ? target.position().add(0.0, 0.9, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 5.0));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");

            for (int dt = 28; dt <= 36; dt++) {
               this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + dt, () -> stepGrounded(player, 0.0, -0.22)));
            }

            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 35L, () -> m.moveSpeed = CloverHeathStatus.of(player).speed()));
            return 37;
         case "measured_breath": {
            facePoint(player, target != null ? target.position().add(0.0, 0.9, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 5.0));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
            int wait = 30;
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + wait - 1L, () -> {
               m.manaAfter = CloverMana.current(player);
               m.lockoutLeft = CloverSkills.cooldownLeft(player, "heath_measured_breath");
            }));
            return wait;
         }
         case "clean_break":
            facePoint(player, target != null ? target.position().add(0.0, 0.9, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 6.5));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 30L, () -> {
               LivingEntity attacker = entityById(level, this.meleeAttackerId);
               if (attacker != null) {
                  facePoint(player, attacker.position().add(0.0, 1.0, 0.0));
               }

               CloverHeathCombat.defend(player, 1, 0, 0);
               HitStun.parry(player, 0L);
            }));
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 30L, () -> {
               LivingEntity attacker = entityById(level, this.meleeAttackerId);
               if (attacker != null) {
                  player.invulnerableTime = 0;
                  double hpBefore = player.getHealth();
                  player.hurtServer(level, level.damageSources().mobAttack(attacker), 16.0F);
                  m.playerDamage = Math.max(0.0, hpBefore - player.getHealth());
               }
            }));
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 30L, () -> m.lockoutLeft = CloverSkills.cooldownLeft(player, "heath_clean_break")));
            return SkillTreeScenario.primaryReviewMoment("heath", id);
         case "hour_hand": {
            facePoint(player, target != null ? target.position().add(0.0, 0.5, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.5, this.anchorZ + 4.5));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_ground_freeze");
            int wait = 30;
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + wait - 1L, () -> {
               if (target != null) {
                  CloverHeathStatus st = CloverHeathStatus.of(target);
                  m.frost = st.frost();
                  m.frostDuration = st.frostDuration();
                  m.freezeDuration = (int)Math.max(0L, st.frozenEnd() - level.getGameTime());
               }
            }));
            return wait;
         }
         case "held_stamp":
            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.5, this.anchorZ + 5.0));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_ground_freeze");

            for (int dt = 1; dt <= 9; dt++) {
               this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + dt, () -> stepGrounded(player, 0.0, 0.16)));
            }

            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 5L, () -> m.castSpeed = CloverHeathStatus.of(player).castSpeed()));
            return 10;
         case "blue_needle": {
            facePoint(player, target != null ? target.position().add(0.0, 0.9, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.9, this.anchorZ + 5.0));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
            int wait = 34;
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + wait - 1L, () -> {
               if (target != null) {
                  m.targetDamage = Math.max(0.0, targetHp0 - target.getHealth());
               }

               m.lockoutLeft = CloverSkills.cooldownLeft(player, "heath_blue_needle");
            }));
            return wait;
         }
         case "rime_dial":
         case "rime_burst":
         case "twin_rime":
         case "unbroken_rime":
            facePoint(player, new Vec3(this.anchorX, this.anchorY, this.anchorZ + 3.5));
            if (taken && id.equals("rime_dial")) {
               int wx = (int)Math.floor(this.anchorX);
               int wy = (int)Math.floor(this.anchorY);
               int wz = (int)Math.floor(this.anchorZ + 2.0);
               BlockPos p0 = new BlockPos(wx, wy, wz);
               BlockPos p1 = new BlockPos(wx, wy + 1, wz);
               BlockPos p2 = new BlockPos(wx, wy + 2, wz);
               BlockState s0 = level.getBlockState(p0);
               BlockState s1 = level.getBlockState(p1);
               BlockState s2 = level.getBlockState(p2);
               level.setBlockAndUpdate(p0, Blocks.STONE.defaultBlockState());
               level.setBlockAndUpdate(p1, Blocks.STONE.defaultBlockState());
               level.setBlockAndUpdate(p2, Blocks.STONE.defaultBlockState());
               double manaPre = CloverMana.current(player);
               boolean behindWall = CloverSkills.tryCastSkillMove(player, "heath_rime_dial");
               m.wallRefusedFree = !behindWall
                  && Math.abs(CloverMana.current(player) - manaPre) < 1.0E-6
                  && !CloverSkills.onCooldown(player, "heath_rime_dial");
               level.setBlockAndUpdate(p0, s0);
               level.setBlockAndUpdate(p1, s1);
               level.setBlockAndUpdate(p2, s2);
               facePoint(player, new Vec3(this.anchorX, this.anchorY, this.anchorZ + 3.5));
            }

            m.castAccepted = CloverSkills.tryCastSkillMove(player, "heath_rime_dial");
            boolean twin = id.equals("twin_rime");
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 19L, () -> {
               if (ally != null) {
                  place(ally, this.anchorX + (twin ? 0.25 : 0.0), this.anchorY, this.anchorZ + 3.5, 180.0F);
               }

               LivingEntity second = entityById(level, this.meleeAttackerId);
               if (twin && second != null) {
                  place(second, this.anchorX - 0.25, this.anchorY, this.anchorZ + 3.5, 180.0F);
               }
            }));
            this.postStepTasks
               .add(
                  new HeathSkillQaDriver.Scheduled(
                     t0 + 22L,
                     () -> {
                        if (ally != null) {
                           m.coatPool = CloverHeathCombat.qaCoatPool(ally);
                           m.coatLeft = CloverHeathCombat.qaCoatLeft(ally);
                        }

                        LivingEntity second = entityById(level, this.meleeAttackerId);
                        m.coated = (ally != null && CloverHeathCombat.qaCoatPool(ally) > 0.0 ? 1 : 0)
                           + (twin && second != null && CloverHeathCombat.qaCoatPool(second) > 0.0 ? 1 : 0);
                        if (twin && ally != null && second != null) {
                           m.note = String.format(
                              "ally coat=%.2f at %.2f,%.2f; second coat=%.2f at %.2f,%.2f allied=%s",
                              CloverHeathCombat.qaCoatPool(ally),
                              ally.getX() - this.anchorX,
                              ally.getZ() - this.anchorZ,
                              CloverHeathCombat.qaCoatPool(second),
                              second.getX() - this.anchorX,
                              second.getZ() - this.anchorZ,
                              player.isAlliedTo(second)
                           );
                        }

                        m.dialLifetime = CloverHeathCombat.qaDialLifetime(player);
                        m.lockoutLeft = CloverSkills.cooldownLeft(player, "heath_rime_dial");
                     }
                  )
               );
            HeathSkillRules.CoatSpec coat = HeathSkillRules.dialCoat(CloverSkills.of(player));
            double pool = coat == null ? 0.0 : coat.pool();
            int lockout = coat == null ? 0 : coat.frostLockoutTicks();
            switch (id) {
               case "rime_dial":
                  this.coatHit(level, m, 0, t0 + 23L, target, ally, pool * 0.4, target);
                  this.coatHit(level, m, 1, t0 + 25L, target, ally, pool * 0.2, target);
                  this.coatHit(level, m, 2, t0 + 27L, entityById(level, this.meleeAttackerId), ally, pool * 0.2, entityById(level, this.meleeAttackerId));
                  this.coatHit(level, m, 3, t0 + 23L + lockout, target, ally, pool * 0.2 + 0.5, target);
                  this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 24L + lockout, () -> {
                     if (ally != null) {
                        m.coatAfter = CloverHeathCombat.qaCoatPool(ally);
                     }
                  }));
                  break;
               case "rime_burst":
                  HeathSkillRules.BurstSpec burst = HeathSkillRules.burstSpec(CloverSkills.of(player));
                  int warn = burst == null ? 6 : burst.warningTicks();
                  this.coatHit(level, m, 0, t0 + 24L, target, ally, pool + 0.5, target);
                  this.bystanderFrost(level, m, 0, t0 + 24L + warn - 2L);
                  this.bystanderFrost(level, m, 1, t0 + 24L + warn + 2L);
                  break;
               case "unbroken_rime":
                  this.coatHit(level, m, 0, t0 + 24L, target, ally, 1.5, target);
                  this.coatHit(level, m, 1, t0 + 26L, target, ally, 1.5, target);
                  this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 27L, () -> {
                     if (ally != null) {
                        m.coatAfter = CloverHeathCombat.qaCoatPool(ally);
                     }
                  }));
                  int expiry = 20 + (coat == null ? 100 : coat.ticks());
                  this.bystanderFrost(level, m, 0, t0 + expiry - 8L);
                  this.bystanderFrost(level, m, 1, t0 + SkillTreeScenario.reviewMoments("heath", id).get(1).intValue() - 1L);
            }

            return SkillTreeScenario.primaryReviewMoment("heath", id);
         case "second_hand": {
            facePoint(player, target != null ? target.position().add(0.0, 0.5, 0.0) : new Vec3(this.anchorX, this.anchorY + 0.5, this.anchorZ + 2.5));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_ground_freeze");
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 42L, () -> {
               if (target != null) {
                  facePoint(player, target.position().add(0.0, 0.9, 0.0));
               }

               m.castAccepted = m.castAccepted & CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
            }));
            int wait = SkillTreeScenario.primaryReviewMoment("heath", id);
            int hit = 42 + CloverHeathKit.page("heath_heavenly_ice_fang").beat("impact");
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + hit - 1L, () -> m.manaBefore = CloverMana.current(player)));
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + hit + 1L, () -> {
               m.manaAfter = CloverMana.current(player);
               m.lockoutLeft = CloverSkills.cooldownLeft(player, "heath_second_hand");
            }));
            return wait;
         }
         case "cooled_nerves":
            facePoint(player, new Vec3(this.anchorX, this.anchorY + 0.5, this.anchorZ + 3.2));
            m.castAccepted = CloverHeathCombat.cast(player, "heath_ground_freeze");
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 35L, () -> {
               LivingEntity attacker = entityById(level, this.meleeAttackerId);
               if (attacker != null) {
                  player.invulnerableTime = 0;
                  double hpBefore = player.getHealth();
                  player.hurtServer(level, level.damageSources().mobAttack(attacker), 6.0F);
                  m.playerDamage = Math.max(0.0, hpBefore - player.getHealth());
               }
            }));
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 37L, () -> m.lockoutLeft = CloverSkills.cooldownLeft(player, "heath_cooled_nerves")));
            return SkillTreeScenario.primaryReviewMoment("heath", id);
         case "cold_ledger": {
            this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + 78L, () -> {
               if (target != null) {
                  if (VARIANT.equals("grounded")) {
                     HitStun.hyperArmour(target, t0 + 130L);
                  }

                  facePoint(player, target.position().add(0.0, 0.9, 0.0));
                  m.castAccepted = CloverHeathCombat.cast(player, "heath_heavenly_ice_fang");
               }
            }));
            int wait = SkillTreeScenario.reviewMoments("heath", id).get(VARIANT.equals("grounded") ? 1 : 0);
            this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(t0 + wait - 1L, () -> {
               if (target != null) {
                  m.targetDamage = Math.max(0.0, targetHp0 - target.getHealth());
                  m.frost = CloverHeathStatus.of(target).frost();
               }

               m.lockoutLeft = CloverSkills.cooldownLeft(player, "heath_cold_ledger");
            }));
            return wait;
         }
         default:
            return -1;
      }
   }

   private static double strike(ServerLevel level, DamageSource source, @Nullable LivingEntity victim, double hp) {
      if (victim == null) {
         return -1.0;
      } else {
         Vec3 at = victim.position();
         double before = victim.getHealth();
         victim.invulnerableTime = 0;
         victim.hurtServer(level, source, (float)hp);
         victim.setDeltaMovement(Vec3.ZERO);
         if (!(victim instanceof Player)) {
            victim.setPos(at.x, at.y, at.z);
         }

         return Math.max(0.0, before - victim.getHealth());
      }
   }

   private void coatHit(
      ServerLevel level,
      HeathSkillQaDriver.Metrics m,
      int i,
      long tick,
      @Nullable LivingEntity attacker,
      @Nullable LivingEntity wearer,
      double hp,
      @Nullable LivingEntity frostOf
   ) {
      this.preStepTasks.add(new HeathSkillQaDriver.Scheduled(tick, () -> {
         if (attacker != null && wearer != null) {
            m.hitDamage[i] = strike(level, level.damageSources().mobAttack(attacker), wearer, hp);
            m.hitFrost[i] = frostOf == null ? -1 : CloverHeathCombat.qaFrostStacks(frostOf);
         }
      }));
   }

   private void bystanderFrost(ServerLevel level, HeathSkillQaDriver.Metrics m, int i, long tick) {
      this.postStepTasks.add(new HeathSkillQaDriver.Scheduled(tick, () -> {
         LivingEntity bystander = entityById(level, this.meleeAttackerId);
         m.bystander[i] = bystander == null ? -1 : CloverHeathCombat.qaFrostStacks(bystander);
      }));
   }

   @Override
   public int maxWaitTicks(SkillTreeDef.Node node, boolean taken) {
      return Math.max(240, SkillTreeScenario.primaryReviewMoment("heath", node.id()) + 20);
   }

   @Override
   public boolean showEnemyBars(SkillTreeDef.Node node) {
      return node.id().equals("last_grain");
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      if (!node.id().equals("rime_dial") && !node.id().equals("unbroken_rime")) {
         return List.of();
      } else {
         List<Integer> moments = SkillTreeScenario.reviewMoments("heath", node.id());
         return moments.size() > 1 ? moments.subList(1, moments.size()) : List.of();
      }
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean taken) {
      Vec3 heathChest = player.position().add(0.0, 1.1, 0.0);
      if (target != null) {
         aimHeadAt(target, heathChest);
      }

      if (ally != null) {
         aimHeadAt(ally, heathChest);
      }
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      this.clearTemporaryWorld(player.level());
      String id = node.id();
      HeathSkillQaDriver.Metrics u = this.untakenMetrics.get(id);
      HeathSkillQaDriver.Metrics t = this.takenMetrics.get(id);
      if (u != null && t != null) {
         SkillBuild build = CloverSkills.of(player);
         HeathSkillRules.CoatSpec coat = HeathSkillRules.dialCoat(build);

         return switch (id) {
            case "white_minute" -> {
               int extra = (int)HeathSkillRules.param(build, "heath_white_minute", "extra_ticks");
               yield check(
                  u.frostDuration > 0 && t.frostDuration - u.frostDuration == extra && t.frost == 1,
                  "frostDuration untaken=" + u.frostDuration + " taken=" + t.frostDuration + " (+" + extra + ") stacks=" + t.frost
               );
            }
            case "biting_rime" -> {
               int frost = (int)HeathSkillRules.param(build, "heath_biting_rime", "attacker_frost");
               int lockout = (int)HeathSkillRules.param(build, "heath_biting_rime", "lockout_ticks");
               yield check(
                  u.castAccepted
                     && t.castAccepted
                     && u.frost - u.frostBefore == 0
                     && t.frost - t.frostBefore == frost
                     && Math.abs(t.playerDamage - u.playerDamage) < 0.05
                     && t.lockoutLeft > lockout - 5,
                  String.format(
                     "attacker Frost gain untaken=%d taken=%d (want %d) dmg untaken=%.2f taken=%.2f lockout=%d",
                     u.frost - u.frostBefore,
                     t.frost - t.frostBefore,
                     frost,
                     u.playerDamage,
                     t.playerDamage,
                     t.lockoutLeft
                  )
               );
            }
            case "first_snow" -> check(
               u.frost == 1 && t.frost == 2 && t.lockoutLeft > 180, "stacks untaken=" + u.frost + " taken=" + t.frost + " lockout=" + t.lockoutLeft
            );
            case "heel_prints" -> {
               double want = 1.0 + HeathSkillRules.param(build, "heath_heel_prints", "backward_speed_pct") / 100.0;
               yield check(
                  u.moveSpeed <= 1.01F && Math.abs(t.moveSpeed - want) < 0.02,
                  String.format("retreat speed untaken=%.3f taken=%.3f want=%.3f", u.moveSpeed, t.moveSpeed, want)
               );
            }
            case "measured_breath" -> {
               double refund = HeathSkillRules.param(build, "heath_measured_breath", "refund_mana");
               int lockout = (int)HeathSkillRules.param(build, "heath_measured_breath", "lockout_ticks");
               yield check(
                  Math.abs(t.manaAfter - u.manaAfter - refund) < 0.2 && t.lockoutLeft > lockout - 40,
                  String.format("mana untaken=%.2f taken=%.2f want +%.1f lockout=%d", u.manaAfter, t.manaAfter, refund, t.lockoutLeft)
               );
            }
            case "clean_break" -> {
               double shave = HeathSkillRules.param(build, "heath_clean_break", "max_absorbed_hp");
               int lockout = (int)HeathSkillRules.param(build, "heath_clean_break", "lockout_ticks");
               yield check(
                  u.playerDamage > shave && Math.abs(u.playerDamage - t.playerDamage - shave) < 0.25 && t.lockoutLeft > lockout - 30,
                  String.format("guarded dmg untaken=%.2f taken=%.2f want -%.1f lockout=%d", u.playerDamage, t.playerDamage, shave, t.lockoutLeft)
               );
            }
            case "hour_hand" -> {
               int bonus = (int)HeathSkillRules.param(build, "heath_hour_hand", "bonus_ticks");
               yield check(
                  u.frostDuration > 0 && t.frostDuration - u.frostDuration == bonus && t.freezeDuration > 0 && t.freezeDuration <= u.freezeDuration,
                  "frostDuration untaken="
                     + u.frostDuration
                     + " taken="
                     + t.frostDuration
                     + " (+"
                     + bonus
                     + ") freezeLeft untaken="
                     + u.freezeDuration
                     + " taken="
                     + t.freezeDuration
               );
            }
            case "held_stamp" -> {
               double want = HeathSkillRules.param(build, "heath_held_stamp", "walk_pct") / 100.0;
               yield check(
                  u.castSpeed < want - 0.05 && Math.abs(t.castSpeed - want) < 0.02,
                  String.format("freeze walk speed untaken=%.2f taken=%.2f want=%.2f", u.castSpeed, t.castSpeed, want)
               );
            }
            case "blue_needle" -> check(
               t.targetDamage - u.targetDamage >= 1.2 && t.lockoutLeft > 90,
               String.format("fang dmg untaken=%.2f taken=%.2f lockout=%d", u.targetDamage, t.targetDamage, t.lockoutLeft)
            );
            case "rime_dial" -> {
               SkillCueState friendlyCue = new SkillCueState(
                  player.getId(),
                  "dial_friendly",
                  player.level().getGameTime(),
                  80,
                  player.position(),
                  player.getYRot(),
                  false,
                  Map.of("move", "heath_rime_dial", "friendly", "true", "visibility", "party")
               );
               boolean privacyOk = SkillEngine.cueVisibleTo(friendlyCue, player.getId(), player.getId(), false)
                  && SkillEngine.cueVisibleTo(friendlyCue, player.getId(), player.getId() + 100, true)
                  && !SkillEngine.cueVisibleTo(friendlyCue, player.getId(), player.getId() + 100, false);
               CloverSkills.setRuntimeOverride(Boolean.FALSE);
               boolean offRefused = !CloverSkills.tryCastSkillMove(player, "heath_rime_dial");
               CloverSkills.setRuntimeOverride(Boolean.TRUE);
               if (coat == null) {
                  yield SkillTreeScenario.CheckOutcome.fail("taken build has no Rime Ward coat");
               } else {
                  int af = coat.attackerFrost();
                  boolean coatOk = Math.abs(t.coatPool - coat.pool()) < 1.0E-6
                     && t.coatLeft > coat.ticks() - 5
                     && t.coatLeft <= coat.ticks()
                     && t.hitDamage[0] < 0.01
                     && t.hitDamage[1] < 0.01
                     && t.hitDamage[2] < 0.01
                     && Math.abs(t.hitDamage[3] - 0.5) < 0.05
                     && t.hitFrost[0] == af
                     && t.hitFrost[1] == af
                     && t.hitFrost[2] == af
                     && t.hitFrost[3] == Math.min(3, 2 * af)
                     && t.coatAfter < 0.0;
                  yield check(
                     !u.castAccepted
                        && u.coatPool < 0.0
                        && t.castAccepted
                        && t.wallRefusedFree
                        && t.dialLifetime == -1
                        && t.lockoutLeft > 0
                        && privacyOk
                        && offRefused
                        && coatOk,
                     "cast untaken="
                        + u.castAccepted
                        + " taken="
                        + t.castAccepted
                        + " wallRefusedFree="
                        + t.wallRefusedFree
                        + " dialLife="
                        + t.dialLifetime
                        + " cd="
                        + t.lockoutLeft
                        + " friendlyPrivacy="
                        + privacyOk
                        + " offRefused="
                        + offRefused
                        + String.format(
                           " coat=%.2f/%dt (want %.2f/%dt) hitDmg=%s attackerFrost=%s lockout=%dt coatAfter=%.2f",
                           t.coatPool,
                           t.coatLeft,
                           coat.pool(),
                           coat.ticks(),
                           Arrays.toString(t.hitDamage),
                           Arrays.toString(t.hitFrost),
                           coat.frostLockoutTicks(),
                           t.coatAfter
                        )
                  );
               }
            }
            case "last_grain" -> {
               int bonus = (int)HeathSkillRules.param(build, "heath_last_grain", "bonus_ticks");
               yield check(
                  u.castAccepted && t.castAccepted && u.frostDuration > 0 && t.frostDuration - u.frostDuration == bonus && u.frost == 0 && t.frost > 0,
                  "frostDuration untaken="
                     + u.frostDuration
                     + " taken="
                     + t.frostDuration
                     + " (+"
                     + bonus
                     + "); stacks at expiry review untaken="
                     + u.frost
                     + " taken="
                     + t.frost
               );
            }
            case "freeze_mantle" -> {
               double pool = HeathSkillRules.param(build, "heath_freeze_mantle", "coat_absorb_hp");
               int ticks = (int)HeathSkillRules.param(build, "heath_freeze_mantle", "coat_ticks");
               int gain = coat == null ? 1 : coat.attackerFrost();
               yield check(
                  u.castAccepted
                     && t.castAccepted
                     && t.freezeDuration > 0
                     && u.coatPool < 0.0
                     && Math.abs(u.playerDamage - 1.0) < 0.05
                     && t.playerDamage < 0.01
                     && Math.abs(t.coatPool - (pool - 1.0)) < 1.0E-6
                     && t.coatLeft > 0L
                     && t.coatLeft <= ticks
                     && u.frost == u.frostBefore
                     && t.frost - t.frostBefore == gain,
                  String.format(
                     "hit dmg untaken=%.2f taken=%.2f; self coat untaken=%.2f taken=%.2f left=%dt (want %.2f after the hit, <=%dt) attacker Frost gain untaken=%d taken=%d freezeLeft=%d",
                     u.playerDamage,
                     t.playerDamage,
                     u.coatPool,
                     t.coatPool,
                     t.coatLeft,
                     pool - 1.0,
                     ticks,
                     u.frost - u.frostBefore,
                     t.frost - t.frostBefore,
                     t.freezeDuration
                  )
               );
            }
            case "minute_glass" -> check(
               u.frost == 2 && t.frost == 3 && t.frostDuration == u.frostDuration && t.lockoutLeft > 160,
               "stacks untaken=" + u.frost + " taken=" + t.frost + " dur=" + t.frostDuration + " lockout=" + t.lockoutLeft
            );
            case "rime_burst" -> {
               HeathSkillRules.BurstSpec burst = HeathSkillRules.burstSpec(build);
               int frost = burst == null ? -1 : burst.frost();
               yield check(
                  coat != null && t.hitDamage[0] > 0.4 && t.bystander[0] == 0 && t.bystander[1] == frost && u.bystander[1] == 0,
                  "coat broke (leak "
                     + t.hitDamage[0]
                     + " HP); bystander Frost before/after warning untaken="
                     + u.bystander[0]
                     + "/"
                     + u.bystander[1]
                     + " taken="
                     + t.bystander[0]
                     + "/"
                     + t.bystander[1]
                     + " (want 0/"
                     + frost
                     + ")"
               );
            }
            case "second_hand" -> {
               double ordinary = u.manaAfter - u.manaBefore;
               double trained = t.manaAfter - t.manaBefore;
               yield check(
                  u.castAccepted && t.castAccepted && Math.abs(trained - ordinary - 2.0) < 0.15 && t.lockoutLeft > 180,
                  String.format("Fang hit mana change untaken=%.2f taken=%.2f lockout=%d", ordinary, trained, t.lockoutLeft)
               );
            }
            case "cooled_nerves" -> check(
               u.playerDamage > 3.5 && u.playerDamage - t.playerDamage >= 1.45 && t.lockoutLeft > 160,
               String.format("melee dmg untaken=%.2f taken=%.2f lockout=%d", u.playerDamage, t.playerDamage, t.lockoutLeft)
            );
            case "brittle_frost" -> {
               double want = 1.0 + HeathSkillRules.param(build, "heath_brittle_frost", "melee_bonus_pct") / 100.0;
               double ratio = u.targetDamage > 0.0 ? t.targetDamage / u.targetDamage : 0.0;
               yield check(
                  u.targetDamage > 0.0 && Math.abs(ratio - want) < 0.04 && t.frost == 3,
                  String.format(
                     "melee on 3 Frost untaken=%.2f taken=%.2f ratio=%.3f want=%.2f frostAfter=%d", u.targetDamage, t.targetDamage, ratio, want, t.frost
                  )
               );
            }
            case "twin_rime" -> {
               int claims = (int)HeathSkillRules.param(build, "heath_twin_rime", "claims");
               yield check(
                  u.coated == 1 && t.coated == claims, "coated claimants untaken=" + u.coated + " taken=" + t.coated + " want=" + claims + " (" + t.note + ")"
               );
            }
            case "unbroken_rime" -> {
               HeathSkillRules.UnbrokenSpec spec = HeathSkillRules.unbrokenSpec(build);
               HeathSkillRules.BurstSpec burst = HeathSkillRules.burstSpec(build);
               if (spec != null && burst != null && coat != null) {
                  double leak = 1.5 - spec.absorbPerHitHp();
                  int af = coat.attackerFrost();
                  yield check(
                     Math.abs(t.hitDamage[0] - leak) < 0.05
                        && Math.abs(t.hitDamage[1] - leak) < 0.05
                        && t.hitFrost[1] - t.hitFrost[0] == af
                        && u.hitFrost[1] - u.hitFrost[0] == 0
                        && u.coatAfter < 0.0
                        && Math.abs(t.coatAfter - coat.pool()) < 1.0E-6
                        && t.bystander[0] == 0
                        && t.bystander[1] == burst.frost(),
                     String.format(
                        "hit dmg untaken=%s taken=%s (want %.2f each) attacker Frost untaken=%s taken=%s coatAfter untaken=%.2f taken=%.2f bystander before/after expiry taken=%d/%d (want 0/%d)",
                        Arrays.toString(u.hitDamage),
                        Arrays.toString(t.hitDamage),
                        leak,
                        Arrays.toString(u.hitFrost),
                        Arrays.toString(t.hitFrost),
                        u.coatAfter,
                        t.coatAfter,
                        t.bystander[0],
                        t.bystander[1],
                        burst.frost()
                     )
                  );
               } else {
                  yield SkillTreeScenario.CheckOutcome.fail("taken build lacks Unbroken Rime/Rime Burst/Rime Ward");
               }
            }
            case "cold_ledger" -> {
               ItemStack heathBook = player.getMainHandItem().copy();
               CloverGrimoires.Book magna = CloverGrimoires.book("magna");
               int cdAfterSwap = t.lockoutLeft;
               if (magna != null) {
                  player.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(magna));
                  CloverSkills.onContextChanged(player);
                  cdAfterSwap = CloverSkills.cooldownLeft(player, "heath_cold_ledger");
                  player.setItemInHand(InteractionHand.MAIN_HAND, heathBook);
                  CloverSkills.onContextChanged(player);
               }

               SkillSave saveBefore = CloverSkills.saveOf(player);
               Optional<JsonElement> encoded = SkillSave.CODEC.codec().encodeStart(JsonOps.INSTANCE, saveBefore).result();
               Optional<SkillSave> decoded = encoded.flatMap(el -> SkillSave.CODEC.codec().parse(JsonOps.INSTANCE, el).result());
               boolean relogOk = decoded.isPresent()
                  && decoded.get().nodesOf("heath").contains("cold_ledger")
                  && decoded.get().cooldownUntil().containsKey("heath_cold_ledger");
               yield check(
                  t.targetDamage - u.targetDamage >= 2.7 && u.frost == 3 && t.frost == 1 && t.lockoutLeft > 120 && cdAfterSwap > 100 && relogOk,
                  String.format(
                     "dmg untaken=%.2f taken=%.2f frost untaken=%d taken=%d lockout=%d swapLockout=%d relogCodec=%s",
                     u.targetDamage,
                     t.targetDamage,
                     u.frost,
                     t.frost,
                     t.lockoutLeft,
                     cdAfterSwap,
                     relogOk
                  )
               );
            }
            default -> SkillTreeScenario.CheckOutcome.pass("default check");
         };
      } else {
         return SkillTreeScenario.CheckOutcome.fail("missing untaken/taken metrics for " + id);
      }
   }

   private static SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private static final class Metrics {
      int frost;
      int frostBefore;
      int frostDuration;
      int freezeDuration;
      double targetDamage;
      double playerDamage;
      double manaBefore;
      double manaAfter;
      float castSpeed;
      float moveSpeed;
      boolean castAccepted;
      boolean wallRefusedFree = true;
      int dialLifetime = -1;
      int lockoutLeft;
      double coatPool = -1.0;
      long coatLeft;
      double coatAfter = -1.0;
      int coated;
      String note = "";
      final double[] hitDamage = new double[]{-1.0, -1.0, -1.0, -1.0};
      final int[] hitFrost = new int[]{-1, -1, -1, -1};
      final int[] bystander = new int[]{-1, -1};
   }

   private record Scheduled(long tick, Runnable task) {
   }
}
