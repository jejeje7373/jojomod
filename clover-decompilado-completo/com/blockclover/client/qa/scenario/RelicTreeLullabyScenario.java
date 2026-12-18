package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.GreatTreeEntity;
import com.blockclover.relic.spell.GreatTreeSanctuarySpell;
import com.blockclover.relic.spell.LullabyOfDreamsSpell;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

public final class RelicTreeLullabyScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1520;
   private static final int HOME_Z = -1288;
   private static final String ALLY_TEAM = "qa_tree_lullaby_ally";
   private static final String NPC_TEAM = "qa_tree_lullaby_npc";
   private static final String BOSS_TAG = "blockclover_relic_boss";
   private final List<Mob> spawned = new ArrayList<>();
   private final int[] aimStreak = new int[]{0};
   private int arenaY;
   private long castStart = Long.MIN_VALUE;
   private Vec3 aimTarget = Vec3.ZERO;
   private Mob treeAlly;
   private Mob treeEnemy;
   private float treePlayerPreHeal;
   private float treeAllyPreHeal;
   private float treeEnemyPreHeal;
   private Mob lullabySleepFoe;
   private Mob lullabyBossFoe;
   private Mob lullabyWallFoe;
   private Mob lullabyAlly;
   private double bossBaseSpeed;
   private boolean sawConeTell;
   private Mob npcTreeCaster;
   private Mob npcTreeAlly;
   private Mob npcTreeFoe;
   private Mob npcLullabyCaster;
   private Mob npcLullabyFoe;

   @Override
   public String description() {
      return "Server side of Sanctuary of the Great Tree and Lullaby of Dreams behind relics switch: uneven ground + ceiling, no-collision tree entity, ally heal/cleanse/DR, cone tell, sleep + wake-on-damage, boss 30% slow, LOS, NPC casts, cleanup";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private void resetArena(ServerLevel level) {
      for (int x = 1510; x <= 1530; x++) {
         for (int z = -1292; z <= -1270; z++) {
            level.setBlockAndUpdate(new BlockPos(x, this.arenaY - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

            for (int h = 0; h < 7; h++) {
               level.setBlockAndUpdate(new BlockPos(x, this.arenaY + h, z), Blocks.AIR.defaultBlockState());
            }
         }
      }
   }

   private void discardSpawned() {
      for (Mob m : this.spawned) {
         if (m != null && !m.isRemoved()) {
            m.discard();
         }
      }

      this.spawned.clear();
   }

   private void clearCooldown(ServerPlayer p, String scrollId) {
      RelicService.set(p, RelicService.get(p).equip(Slot.SCROLL, scrollId).startCooldown(Slot.SCROLL, p.level().getServer().overworld().getGameTime(), 0));
   }

   private Mob spawnHusk(ServerPlayer p, double x, double y, double z, String teamName) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, 180.0F, 0.0F);
      p.level().addFreshEntity(m);
      if (teamName != null) {
         Scoreboard sb = p.level().getServer().getScoreboard();
         PlayerTeam team = sb.getPlayerTeam(teamName);
         if (team == null) {
            team = sb.addPlayerTeam(teamName);
         }

         sb.addPlayerToTeam(m.getStringUUID(), team);
      }

      this.spawned.add(m);
      return m;
   }

   private static void addPlayerToTeam(ServerPlayer p, String teamName) {
      Scoreboard sb = p.level().getServer().getScoreboard();
      PlayerTeam team = sb.getPlayerTeam(teamName);
      if (team == null) {
         team = sb.addPlayerTeam(teamName);
      }

      sb.addPlayerToTeam(p.getScoreboardName(), team);
   }

   private static void waitTicks(ClientAudit.Script s, String name, int ticks) {
      long[] start = new long[]{Long.MIN_VALUE};
      s.waitForTicks(name, GAME, 0.0F, ticks + 40, Math.max(10.0F, ticks * 0.25F + 10.0F), mc -> {
         if (mc.level == null) {
            return false;
         } else {
            long now = mc.level.getGameTime();
            if (start[0] == Long.MIN_VALUE) {
               start[0] = now;
            }

            return now - start[0] >= ticks;
         }
      });
   }

   private void recordCastStart(ClientAudit.Script s, String name) {
      s.waitForTicks(name, GAME, 0.0F, 25, 10.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               CloverCastService.Running running = CloverCastService.casting(p);
               if (running != null && running.slot() == Slot.SCROLL) {
                  this.castStart = running.startTick();
                  return true;
               } else {
                  return false;
               }
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
   }

   private void waitCastAge(ClientAudit.Script s, String name, int targetAge) {
      s.waitForTicks(
         name,
         GAME,
         0.0F,
         targetAge + 50,
         Math.max(12.0F, targetAge * 0.25F + 10.0F),
         mc -> mc.level != null && mc.level.getGameTime() - this.castStart >= targetAge
      );
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.waitFor("alive", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
            return false;
         } else if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
            return false;
         } else {
            return mc.player != null && mc.player.isAlive();
         }
      });
      int[] cmdIdx = new int[]{0};

      for (String c : new String[]{"tick unfreeze", "time set noon", "weather clear", "gamerule advance_time false", "clear @p"}) {
         s.command("stage_" + cmdIdx[0]++, GAME, 0.2F, c);
      }

      s.action(
         "stage_switch_and_tree",
         GAME,
         0.3F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               GreatTreeSanctuarySpell.clearAll();
               LullabyOfDreamsSpell.clearAll();
               p.setGameMode(GameType.ADVENTURE);
               ServerLevel level = p.level().getServer().overworld();
               this.arenaY = level.getChunk(95, -81).getHeight(Types.MOTION_BLOCKING, 1520, -1288) + 1;
               this.resetArena(level);

               for (int x = 1517; x <= 1523; x++) {
                  for (int z = -1284; z <= -1281; z++) {
                     level.setBlockAndUpdate(new BlockPos(x, this.arenaY, z), Blocks.GRASS_BLOCK.defaultBlockState());
                     level.setBlockAndUpdate(new BlockPos(x, this.arenaY + 4, z), Blocks.STONE.defaultBlockState());
                  }
               }

               p.teleportTo(level, 1520.5, this.arenaY, -1285.5, Set.of(), 0.0F, 12.0F, true);
               p.setDeltaMovement(Vec3.ZERO);
               p.resetFallDistance();
               p.setHealth(14.0F);
               p.removeAllEffects();
               addPlayerToTeam(p, "qa_tree_lullaby_ally");
               RelicService.set(
                  p,
                  RelicState.EMPTY
                     .grant("scroll_great_tree_sanctuary", 3)
                     .grant("scroll_lullaby_of_dreams", 3)
                     .equip(Slot.SCROLL, "scroll_great_tree_sanctuary")
               );
               this.npcTreeCaster = this.spawnHusk(p, 1528.5, this.arenaY, -1285.5, "qa_tree_lullaby_npc");
               return null;
            }
         )
      );
      s.action("shoulder_cam", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.check(
         "sounds_registered",
         GAME,
         0.0F,
         mc -> {
            ArrayList<String> missing = new ArrayList<>();

            for (String sound : new String[]{
               "scroll_great_tree_burst",
               "scroll_great_tree_rustle",
               "scroll_great_tree_choir",
               "scroll_great_tree_wither",
               "scroll_lullaby_hum",
               "scroll_lullaby_chime",
               "scroll_lullaby_sleep",
               "scroll_lullaby_fade"
            }) {
               if (CloverSounds.move("road/" + sound) == null) {
                  missing.add(sound);
               }
            }

            s.log("unregistered scroll sounds: " + missing);
            return missing.isEmpty();
         }
      );
      s.waitFor("ready_for_switch", GAME, 0.2F, 10.0F, mc -> "scroll_great_tree_sanctuary".equals(RelicClientState.equippedScroll()) && mc.player.onGround());
      s.action("switch_off", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         RelicSwitch.qaForceOff(true);
         return null;
      }));
      s.action("press_while_switch_off", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      waitTicks(s, "wait_switch_off", 4);
      s.check(
         "switch_off_refuses_both_scrolls",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     boolean npcRefused = !CloverCastService.tryCastNpc(this.npcTreeCaster, "scroll_great_tree_sanctuary", () -> p.position())
                        && !CloverCastService.tryCastNpc(this.npcTreeCaster, "scroll_lullaby_of_dreams", () -> p.position());
                     boolean playerRefused = CloverCastService.casting(p) == null && RelicService.get(p).count("scroll_great_tree_sanctuary") == 3;
                     RelicSwitch.qaForceOff(false);
                     return npcRefused && playerRefused;
                  }
               );
            } catch (Exception var3) {
               RelicSwitch.qaForceOff(false);
               throw new IllegalStateException(var3);
            }
         }
      );
      s.action("stage_tree_actors", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.discardSpawned();
         p.setHealth(14.0F);
         p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 1));
         this.treeAlly = this.spawnHusk(p, 1521.5, this.arenaY + 1, -1282.5, "qa_tree_lullaby_ally");
         this.treeAlly.setHealth(80.0F);
         this.treeAlly.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 1));
         this.treeEnemy = this.spawnHusk(p, 1518.5, this.arenaY + 1, -1282.5, null);
         this.treeEnemy.setHealth(80.0F);
         this.treeEnemy.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 1));
         CloverMagnaCombat.applyBurnForQa(this.treeEnemy, p, 2);
         CloverMagnaCombat.applyBurnForQa(this.treeEnemy, this.treeAlly, 2);
         CloverMagnaCombat.applyBurnForQa(p, this.treeEnemy, 2);
         this.aimTarget = new Vec3(1520.5, this.arenaY + 1.0, -1282.5);
         this.aimStreak[0] = 0;
         return null;
      }));
      s.waitFor("aim_tree", GAME, 0.0F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      s.action("cast_tree", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      this.recordCastStart(s, "tree_cast_started");
      this.waitCastAge(s, "wait_tree_canopy", 31);
      s.action("record_pre_heal_hp", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.treePlayerPreHeal = p.getHealth();
         this.treeAllyPreHeal = this.treeAlly.getHealth();
         this.treeEnemyPreHeal = this.treeEnemy.getHealth();
         return null;
      }));
      s.capture("great_tree_under_ceiling_shoulder", GAME, 0.0F);
      this.waitCastAge(s, "wait_tree_heal", 42);
      s.check(
         "great_tree_entity_heal_cleanse_and_dr",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel level = p.level().getServer().overworld();
                     GreatTreeEntity entity = GreatTreeSanctuarySpell.qaEntity(p.getUUID());
                     if (entity != null && !entity.isRemoved()) {
                        boolean spent = RelicService.get(p).count("scroll_great_tree_sanctuary") == 2;
                        boolean onStepUnderCeiling = Math.abs(entity.getY() - (this.arenaY + 1.0)) < 0.05 && entity.headroom() <= 3.1F;
                        boolean plainNoCollision = !entity.canBeCollidedWith(p)
                           && !entity.canBeCollidedWith(this.treeEnemy)
                           && !entity.isPickable()
                           && !entity.canBeHitByProjectile()
                           && !entity.isPushable()
                           && !entity.isAttackable();
                        boolean healedAlliesOnly = p.getHealth() >= this.treePlayerPreHeal + 0.9F
                           && this.treeAlly.getHealth() >= this.treeAllyPreHeal + 0.9F
                           && this.treeEnemy.getHealth() <= this.treeEnemyPreHeal + 0.01F;
                        boolean cleansedAlliesOnly = !p.hasEffect(MobEffects.SLOWNESS)
                           && !this.treeAlly.hasEffect(MobEffects.SLOWNESS)
                           && CloverMagnaCombat.burnStacksForQa(p) == 0
                           && CloverMagnaCombat.burnStacksForQa(this.treeAlly) == 0
                           && this.treeEnemy.hasEffect(MobEffects.SLOWNESS);
                        float allyBefore = this.treeAlly.getHealth();
                        float enemyBefore = this.treeEnemy.getHealth();
                        this.treeAlly.hurtServer(level, level.damageSources().generic(), 10.0F);
                        this.treeEnemy.hurtServer(level, level.damageSources().generic(), 10.0F);
                        float allyLost = allyBefore - this.treeAlly.getHealth();
                        float enemyLost = enemyBefore - this.treeEnemy.getHealth();
                        boolean drWorks = Math.abs(allyLost - 8.5F) < 0.15F && Math.abs(enemyLost - 10.0F) < 0.15F;
                        this.treeAlly.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 0));
                        s.log(
                           "great_tree: spent="
                              + spent
                              + " stepCeil="
                              + onStepUnderCeiling
                              + " y="
                              + entity.getY()
                              + " headroom="
                              + entity.headroom()
                              + " plain="
                              + plainNoCollision
                              + " heal="
                              + healedAlliesOnly
                              + " pHp="
                              + p.getHealth()
                              + " allyHp="
                              + allyBefore
                              + " enemyHp="
                              + enemyBefore
                              + " cleanse="
                              + cleansedAlliesOnly
                              + " dr="
                              + drWorks
                              + " allyLost="
                              + allyLost
                              + " enemyLost="
                              + enemyLost
                        );
                        return spent && onStepUnderCeiling && plainNoCollision && healedAlliesOnly && cleansedAlliesOnly && drWorks;
                     } else {
                        s.log("great_tree: missing helper entity");
                        return false;
                     }
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      waitTicks(s, "wait_cleanse_once", 6);
      s.check("great_tree_cleanse_once_and_cleanup", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               boolean notReCleansed = this.treeAlly.hasEffect(MobEffects.SLOWNESS);
               GreatTreeEntity before = GreatTreeSanctuarySpell.qaEntity(p.getUUID());
               GreatTreeSanctuarySpell.dropIds(List.of(p.getUUID()));
               boolean cleaned = !GreatTreeSanctuarySpell.qaHasActive(p.getUUID()) && (before == null || before.isRemoved());
               s.log("great_tree_cleanup: notReCleansed=" + notReCleansed + " cleaned=" + cleaned);
               return notReCleansed && cleaned;
            });
         } catch (Exception var4) {
            throw new IllegalStateException(var4);
         }
      });
      s.action("stage_tree_open_sky", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCastService.finishRelic(p);
         this.discardSpawned();
         ServerLevel level = p.level().getServer().overworld();
         this.resetArena(level);
         p.teleportTo(level, 1520.5, this.arenaY, -1287.5, Set.of(), 0.0F, 10.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.setHealth(p.getMaxHealth());
         this.clearCooldown(p, "scroll_great_tree_sanctuary");
         this.treeAlly = this.spawnHusk(p, 1522.0, this.arenaY, -1279.5, "qa_tree_lullaby_ally");
         this.aimTarget = new Vec3(1520.5, this.arenaY + 0.2, -1279.5);
         this.aimStreak[0] = 0;
         return null;
      }));
      s.waitFor("aim_tree_open", GAME, 0.0F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      s.action("cast_tree_open", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      this.recordCastStart(s, "tree_open_started");
      this.waitCastAge(s, "wait_tree_open_canopy", 55);
      s.capture("great_tree_open_shoulder", GAME, 0.0F);
      s.action("cleanup_tree_open", GAME, 0.05F, (mc, a) -> HageQa.onServer(mc, p -> {
         GreatTreeSanctuarySpell.dropIds(List.of(p.getUUID()));
         return null;
      }));
      s.action("stage_lullaby", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCastService.finishRelic(p);
         this.discardSpawned();
         ServerLevel level = p.level().getServer().overworld();
         this.resetArena(level);
         level.setBlockAndUpdate(new BlockPos(1521, this.arenaY, -1285), Blocks.STONE.defaultBlockState());
         level.setBlockAndUpdate(new BlockPos(1521, this.arenaY + 1, -1285), Blocks.STONE.defaultBlockState());
         level.setBlockAndUpdate(new BlockPos(1521, this.arenaY + 2, -1285), Blocks.STONE.defaultBlockState());
         p.teleportTo(level, 1520.5, this.arenaY, -1287.0, Set.of(), 0.0F, 4.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.setHealth(p.getMaxHealth());
         this.clearCooldown(p, "scroll_lullaby_of_dreams");
         LullabyOfDreamsSpell.qaResetCounters();
         this.sawConeTell = false;
         this.lullabySleepFoe = this.spawnHusk(p, 1520.5, this.arenaY, -1283.2, null);
         this.lullabyBossFoe = this.spawnHusk(p, 1519.4, this.arenaY, -1283.0, null);
         this.lullabyBossFoe.addTag("blockclover_relic_boss");
         this.bossBaseSpeed = this.lullabyBossFoe.getAttributeValue(Attributes.MOVEMENT_SPEED);
         this.lullabyWallFoe = this.spawnHusk(p, 1522.3, this.arenaY, -1283.0, null);
         this.lullabyAlly = this.spawnHusk(p, 1518.8, this.arenaY, -1283.4, "qa_tree_lullaby_ally");
         this.aimTarget = new Vec3(1520.5, this.arenaY + 1.0, -1283.2);
         this.aimStreak[0] = 0;
         return null;
      }));
      s.waitFor("ready_lullaby", GAME, 0.2F, 10.0F, mc -> "scroll_lullaby_of_dreams".equals(RelicClientState.equippedScroll()) && mc.player.onGround());
      s.waitFor("aim_lullaby", GAME, 0.0F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      s.action("cast_lullaby", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      this.recordCastStart(s, "lullaby_cast_started");
      this.waitCastAge(s, "wait_lullaby_tell", 32);
      s.capture("lullaby_cone_shoulder", GAME, 0.0F);
      s.action(
         "probe_cone_tell",
         GAME,
         0.0F,
         (mc, a) -> {
            CastStartPayload cc = ClientCasts.current(mc.player.getId(), this.castStart, "scroll_lullaby_of_dreams");
            if (cc != null) {
               a.log(
                  String.format(
                     "lullaby_client_cast: origin=(%.2f,%.2f,%.2f) groundY=%.2f yaw=%.1f pitch=%.1f aim=(%.2f,%.2f,%.2f)",
                     cc.origin().x,
                     cc.origin().y,
                     cc.origin().z,
                     cc.groundY(),
                     cc.yaw(),
                     cc.pitch(),
                     cc.aim().x,
                     cc.aim().y,
                     cc.aim().z
                  )
               );
            } else {
               a.log("lullaby_client_cast: null");
            }

            HageQa.onServer(
               mc,
               p -> {
                  TellPayload tell = Tells.active(p);
                  this.sawConeTell = tell != null
                     && tell.shape().kind() == TellShape.Kind.CONE
                     && Math.abs(tell.shape().length() - 6.0) < 0.05
                     && Math.abs(tell.shape().halfAngle() - 30.0) < 0.05;
                  return null;
               }
            );
         }
      );
      this.waitCastAge(s, "wait_lullaby_sleep", 46);
      s.capture("lullaby_sleep_shoulder", GAME, 0.0F);
      s.check(
         "lullaby_sleep_wake_boss_slow_los_and_cleanup",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel level = p.level().getServer().overworld();
                     boolean spent = RelicService.get(p).count("scroll_lullaby_of_dreams") == 2;
                     boolean foeAsleep = LullabyOfDreamsSpell.isSleeping(this.lullabySleepFoe) && !HitStun.canAct(this.lullabySleepFoe);
                     boolean bossSlowed = !LullabyOfDreamsSpell.isSleeping(this.lullabyBossFoe)
                        && LullabyOfDreamsSpell.hasBossSlow(this.lullabyBossFoe)
                        && Math.abs(this.lullabyBossFoe.getAttributeValue(Attributes.MOVEMENT_SPEED) - this.bossBaseSpeed * 0.7) < 0.01;
                     boolean wallBlocked = !LullabyOfDreamsSpell.isSleeping(this.lullabyWallFoe);
                     boolean allySpared = !LullabyOfDreamsSpell.isSleeping(this.lullabyAlly);
                     this.lullabySleepFoe.hurtServer(level, level.damageSources().generic(), 2.0F);
                     boolean wokeImmediately = !LullabyOfDreamsSpell.isSleeping(this.lullabySleepFoe)
                        && HitStun.canAct(this.lullabySleepFoe)
                        && LullabyOfDreamsSpell.qaWokeByDamage() >= 1;
                     LullabyOfDreamsSpell.dropIds(List.of(p.getUUID(), this.lullabyBossFoe.getUUID()));
                     boolean cleaned = !LullabyOfDreamsSpell.qaActive(p.getUUID())
                        && Tells.active(p) == null
                        && !LullabyOfDreamsSpell.hasBossSlow(this.lullabyBossFoe)
                        && Math.abs(this.lullabyBossFoe.getAttributeValue(Attributes.MOVEMENT_SPEED) - this.bossBaseSpeed) < 0.005;
                     s.log(
                        "lullaby: spent="
                           + spent
                           + " tell="
                           + this.sawConeTell
                           + " sleep="
                           + foeAsleep
                           + " bossSlow="
                           + bossSlowed
                           + " (has="
                           + LullabyOfDreamsSpell.hasBossSlow(this.lullabyBossFoe)
                           + " spd="
                           + String.format("%.3f/%.3f", this.lullabyBossFoe.getAttributeValue(Attributes.MOVEMENT_SPEED), this.bossBaseSpeed)
                           + " yaw="
                           + String.format("%.1f", p.getYRot())
                           + ") wall="
                           + wallBlocked
                           + " ally="
                           + allySpared
                           + " woke="
                           + wokeImmediately
                           + " cleaned="
                           + cleaned
                     );
                     return spent && this.sawConeTell && foeAsleep && bossSlowed && wallBlocked && allySpared && wokeImmediately && cleaned;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.action("stage_and_cast_npcs", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.discardSpawned();
         ServerLevel level = p.level().getServer().overworld();
         this.resetArena(level);
         this.npcTreeCaster = this.spawnHusk(p, 1515.5, this.arenaY, -1283.5, "qa_tree_lullaby_npc");
         this.npcTreeAlly = this.spawnHusk(p, 1515.5, this.arenaY, -1279.5, "qa_tree_lullaby_npc");
         this.npcTreeAlly.setHealth(80.0F);
         this.npcTreeFoe = this.spawnHusk(p, 1517.0, this.arenaY, -1279.5, null);
         this.npcTreeFoe.setHealth(80.0F);
         boolean treeStarted = CloverCastService.tryCastNpc(this.npcTreeCaster, "scroll_great_tree_sanctuary", () -> this.npcTreeAlly.position());
         this.npcLullabyCaster = this.spawnHusk(p, 1524.5, this.arenaY, -1283.5, "qa_tree_lullaby_npc");
         this.npcLullabyFoe = this.spawnHusk(p, 1524.5, this.arenaY, -1280.0, null);
         boolean lullabyStarted = CloverCastService.tryCastNpc(this.npcLullabyCaster, "scroll_lullaby_of_dreams", () -> this.npcLullabyFoe.position());
         s.log("npc_starts: tree=" + treeStarted + " lullaby=" + lullabyStarted);
         return null;
      }));
      waitTicks(s, "wait_npc_casts", 50);
      s.check(
         "npc_both_scrolls_work_and_cleanup",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     GreatTreeEntity npcTree = GreatTreeSanctuarySpell.qaEntity(this.npcTreeCaster.getUUID());
                     boolean npcTreeOk = npcTree != null
                        && !npcTree.isRemoved()
                        && this.npcTreeAlly.getHealth() >= 81.0F
                        && this.npcTreeFoe.getHealth() <= 80.0F;
                     boolean npcLullabyOk = LullabyOfDreamsSpell.isSleeping(this.npcLullabyFoe);
                     GreatTreeSanctuarySpell.clearAll();
                     LullabyOfDreamsSpell.clearAll();
                     this.discardSpawned();
                     boolean cleaned = !GreatTreeSanctuarySpell.qaHasActive(this.npcTreeCaster.getUUID())
                        && (npcTree == null || npcTree.isRemoved())
                        && !LullabyOfDreamsSpell.isSleeping(this.npcLullabyFoe);
                     s.log(
                        "npc_casts: treeOk="
                           + npcTreeOk
                           + " allyHp="
                           + this.npcTreeAlly.getHealth()
                           + " foeHp="
                           + this.npcTreeFoe.getHealth()
                           + " lullabyOk="
                           + npcLullabyOk
                           + " cleaned="
                           + cleaned
                     );
                     return npcTreeOk && npcLullabyOk && cleaned;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
   }
}
