package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.magic.CloverCastService;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.AbyssalWhirlpoolSpell;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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

public final class RelicWhirlpoolScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1600;
   private static final int HOME_Z = -1288;
   private static final String ALLY_TEAM = "qa_whirlpool_ally";
   private static final String NPC_TEAM = "qa_whirlpool_npc";
   private static final String BOSS_TAG = "blockclover_relic_boss";
   private final List<Mob> spawned = new ArrayList<>();
   private final int[] aimStreak = new int[]{0};
   private int arenaY;
   private long castStart = Long.MIN_VALUE;
   private Vec3 aimTarget = Vec3.ZERO;
   private Mob pullFoe;
   private Mob bossFoe;
   private Mob armourFoe;
   private Mob allyHusk;
   private Mob wallFoe;
   private Mob dropFoe;
   private Mob npcCaster;
   private Mob npcFoe;
   private double pullStartDist;
   private double bossSpawnX;
   private double bossSpawnZ;
   private double armourSpawnX;
   private double armourSpawnZ;
   private double bossBaseSpeed;
   private double pullBaseSpeed;
   private double wallStartX;
   private double dropStartY;
   private boolean sawWarnCircle;

   @Override
   public String description() {
      return "Abyssal Whirlpool in-game: sounds, switch gate, churn & t108 spray column captures, smooth pull & slow, wall/drop safety, boss/armour resists, ally spared, NPC cast, cleanup";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private void resetArena(ServerLevel level) {
      for (int x = 1590; x <= 1610; x++) {
         for (int z = -1292; z <= -1270; z++) {
            for (int y = this.arenaY - 4; y <= this.arenaY - 1; y++) {
               level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.GRASS_BLOCK.defaultBlockState());
            }

            for (int h = 0; h < 9; h++) {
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

   private void clearCooldown(ServerPlayer p) {
      RelicService.set(
         p, RelicService.get(p).equip(Slot.SCROLL, "scroll_abyssal_whirlpool").startCooldown(Slot.SCROLL, p.level().getServer().overworld().getGameTime(), 0)
      );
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

      s.action("stage_whirlpool", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         AbyssalWhirlpoolSpell.clearAll();
         p.setGameMode(GameType.ADVENTURE);
         ServerLevel level = p.level().getServer().overworld();
         this.arenaY = level.getChunk(100, -81).getHeight(Types.MOTION_BLOCKING, 1600, -1288) + 1;
         this.resetArena(level);
         p.teleportTo(level, 1600.5, this.arenaY, -1287.5, Set.of(), 0.0F, 10.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         addPlayerToTeam(p, "qa_whirlpool_ally");
         RelicService.set(p, RelicState.EMPTY.grant("scroll_abyssal_whirlpool", 4).equip(Slot.SCROLL, "scroll_abyssal_whirlpool"));
         this.npcCaster = this.spawnHusk(p, 1607.5, this.arenaY, -1286.5, "qa_whirlpool_npc");
         return null;
      }));
      s.action("shoulder_cam", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.check("sounds_registered", GAME, 0.0F, mc -> {
         ArrayList<String> missing = new ArrayList<>();

         for (String sound : new String[]{"scroll_whirlpool_warn", "scroll_whirlpool_open", "scroll_whirlpool_roar", "scroll_whirlpool_drain"}) {
            if (CloverSounds.move("road/" + sound) == null) {
               missing.add(sound);
            }
         }

         s.log("unregistered whirlpool sounds: " + missing);
         return missing.isEmpty();
      });
      s.waitFor("ready_for_switch", GAME, 0.2F, 10.0F, mc -> "scroll_abyssal_whirlpool".equals(RelicClientState.equippedScroll()) && mc.player.onGround());
      s.action("switch_off", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         RelicSwitch.qaForceOff(true);
         return null;
      }));
      s.action("press_while_switch_off", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      waitTicks(s, "wait_switch_off", 4);
      s.check("switch_off_refuses_player_and_npc", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               boolean npcRefused = !CloverCastService.tryCastNpc(this.npcCaster, "scroll_abyssal_whirlpool", () -> p.position());
               boolean playerRefused = CloverCastService.casting(p) == null && RelicService.get(p).count("scroll_abyssal_whirlpool") == 4;
               RelicSwitch.qaForceOff(false);
               return npcRefused && playerRefused;
            });
         } catch (Exception var3) {
            RelicSwitch.qaForceOff(false);
            throw new IllegalStateException(var3);
         }
      });
      s.action("stage_open_actors", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.discardSpawned();
         ServerLevel level = p.level().getServer().overworld();
         long now = level.getGameTime();
         double cx = 1600.5;
         double cz = -1277.5;
         this.pullFoe = this.spawnHusk(p, cx + 2.8, this.arenaY, cz, null);
         this.bossFoe = this.spawnHusk(p, cx - 2.6, this.arenaY, cz, null);
         this.bossFoe.addTag("blockclover_relic_boss");
         this.armourFoe = this.spawnHusk(p, cx, this.arenaY, cz + 2.6, null);
         HitStun.hyperArmour(this.armourFoe, now + 200L);
         this.allyHusk = this.spawnHusk(p, cx - 2.3, this.arenaY, cz - 1.8, "qa_whirlpool_ally");
         this.pullStartDist = Math.hypot(this.pullFoe.getX() - cx, this.pullFoe.getZ() - cz);
         this.bossSpawnX = this.bossFoe.getX();
         this.bossSpawnZ = this.bossFoe.getZ();
         this.armourSpawnX = this.armourFoe.getX();
         this.armourSpawnZ = this.armourFoe.getZ();
         this.pullBaseSpeed = this.pullFoe.getAttributeValue(Attributes.MOVEMENT_SPEED);
         this.bossBaseSpeed = this.bossFoe.getAttributeValue(Attributes.MOVEMENT_SPEED);
         this.sawWarnCircle = false;
         this.aimTarget = new Vec3(cx, this.arenaY + 0.2, cz);
         this.aimStreak[0] = 0;
         return null;
      }));
      s.waitFor("aim_open", GAME, 0.0F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      s.action("cast_open", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      this.recordCastStart(s, "open_cast_started");
      this.waitCastAge(s, "wait_warn", 24);
      s.action("probe_warn_tell", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         TellPayload tell = Tells.active(p);
         this.sawWarnCircle = tell != null && tell.shape().kind() == TellShape.Kind.CIRCLE && Math.abs(tell.shape().radius() - 4.0) < 0.05;
         return null;
      }));
      this.waitCastAge(s, "wait_churn", 68);
      s.capture("whirlpool_churn_shoulder", GAME, 0.0F);
      s.check(
         "whirlpool_pull_slow_resists_and_ally",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     Vec3 cx = AbyssalWhirlpoolSpell.qaCentre(p.getUUID());
                     if (cx == null) {
                        s.log("whirlpool: missing active pool at churn");
                        return false;
                     } else {
                        boolean spent = RelicService.get(p).count("scroll_abyssal_whirlpool") == 3;
                        double pullDist = Math.hypot(this.pullFoe.getX() - cx.x, this.pullFoe.getZ() - cx.z);
                        double bossMoved = Math.hypot(this.bossFoe.getX() - this.bossSpawnX, this.bossFoe.getZ() - this.bossSpawnZ);
                        double armourMoved = Math.hypot(this.armourFoe.getX() - this.armourSpawnX, this.armourFoe.getZ() - this.armourSpawnZ);
                        boolean foePulledAndSlowed = pullDist < this.pullStartDist - 0.8
                           && AbyssalWhirlpoolSpell.isSlowed(this.pullFoe)
                           && Math.abs(this.pullFoe.getAttributeValue(Attributes.MOVEMENT_SPEED) - this.pullBaseSpeed * 0.5) < 0.01
                           && this.pullFoe.getHealth() < 100.0F;
                        boolean bossResisted = bossMoved < 0.15
                           && !AbyssalWhirlpoolSpell.isSlowed(this.bossFoe)
                           && Math.abs(this.bossFoe.getAttributeValue(Attributes.MOVEMENT_SPEED) - this.bossBaseSpeed) < 0.005
                           && this.bossFoe.getHealth() < 100.0F;
                        boolean armourResistedPull = armourMoved < 0.15 && this.armourFoe.getHealth() < 100.0F;
                        boolean allyUntouched = this.allyHusk.getHealth() == 100.0F && !AbyssalWhirlpoolSpell.isSlowed(this.allyHusk);
                        s.log(
                           "whirlpool: spent="
                              + spent
                              + " warn="
                              + this.sawWarnCircle
                              + " pull="
                              + foePulledAndSlowed
                              + " (d:"
                              + String.format("%.2f->%.2f", this.pullStartDist, pullDist)
                              + ", hp:"
                              + this.pullFoe.getHealth()
                              + ") boss="
                              + bossResisted
                              + " (moved:"
                              + String.format("%.2f", bossMoved)
                              + ", hp:"
                              + this.bossFoe.getHealth()
                              + ") armour="
                              + armourResistedPull
                              + " (moved:"
                              + String.format("%.2f", armourMoved)
                              + ", hp:"
                              + this.armourFoe.getHealth()
                              + ") ally="
                              + allyUntouched
                        );
                        return spent && this.sawWarnCircle && foePulledAndSlowed && bossResisted && armourResistedPull && allyUntouched;
                     }
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      this.waitCastAge(s, "wait_geyser", 108);
      s.capture("whirlpool_peak_geyser_shoulder", GAME, 0.0F);
      this.waitCastAge(s, "wait_expiry", 118);
      s.check(
         "whirlpool_expiry_cleans_up_slows",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> !AbyssalWhirlpoolSpell.qaActive(p.getUUID())
                     && !AbyssalWhirlpoolSpell.isSlowed(this.pullFoe)
                     && Math.abs(this.pullFoe.getAttributeValue(Attributes.MOVEMENT_SPEED) - this.pullBaseSpeed) < 0.005
               );
            } catch (Exception var3) {
               throw new IllegalStateException(var3);
            }
         }
      );
      s.action("stage_safety_and_npc", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCastService.finishRelic(p);
         this.discardSpawned();
         ServerLevel level = p.level().getServer().overworld();
         this.resetArena(level);
         double cx = 1600.5;
         double cz = -1278.5;

         for (int dz = -1; dz <= 1; dz++) {
            level.setBlockAndUpdate(new BlockPos(1601, this.arenaY, -1279 + dz), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(1601, this.arenaY + 1, -1279 + dz), Blocks.STONE.defaultBlockState());
         }

         for (int dz = -1; dz <= 1; dz++) {
            for (int dy = 1; dy <= 4; dy++) {
               level.setBlockAndUpdate(new BlockPos(1599, this.arenaY - dy, -1279 + dz), Blocks.AIR.defaultBlockState());
            }
         }

         this.wallFoe = this.spawnHusk(p, 1602.35, this.arenaY, cz, null);
         this.dropFoe = this.spawnHusk(p, 1597.95, this.arenaY, cz, null);
         this.wallStartX = this.wallFoe.getX();
         this.dropStartY = this.dropFoe.getY();
         this.npcCaster = this.spawnHusk(p, 1606.5, this.arenaY, -1284.5, "qa_whirlpool_npc");
         this.npcFoe = this.spawnHusk(p, 1608.5, this.arenaY, -1278.5, null);
         this.clearCooldown(p);
         this.aimTarget = new Vec3(cx, this.arenaY + 0.2, cz);
         this.aimStreak[0] = 0;
         return null;
      }));
      s.waitFor("aim_safety", GAME, 0.0F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      s.action("cast_safety", GAME, 0.1F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            boolean npcStarted = CloverCastService.tryCastNpc(this.npcCaster, "scroll_abyssal_whirlpool", () -> new Vec3(1606.5, this.arenaY, -1278.5));
            s.log("npc_whirlpool_start=" + npcStarted);
            return null;
         });
         ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL);
      });
      this.recordCastStart(s, "safety_cast_started");
      this.waitCastAge(s, "wait_safety_and_npc", 62);
      s.check(
         "wall_drop_safety_npc_cast_and_cleanup",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     boolean notInWall = this.wallFoe.getX() >= 1602.0 && !this.wallFoe.isInWall();
                     boolean notOverDrop = this.dropFoe.getY() >= this.dropStartY - 0.1 && this.dropFoe.getX() <= 1598.95;
                     boolean npcWorked = AbyssalWhirlpoolSpell.qaActive(this.npcCaster.getUUID())
                        && this.npcFoe.getHealth() < 100.0F
                        && AbyssalWhirlpoolSpell.isSlowed(this.npcFoe);
                     AbyssalWhirlpoolSpell.clearAll();
                     this.discardSpawned();
                     boolean cleaned = !AbyssalWhirlpoolSpell.qaActive(p.getUUID())
                        && !AbyssalWhirlpoolSpell.qaActive(this.npcCaster.getUUID())
                        && !AbyssalWhirlpoolSpell.isSlowed(this.npcFoe);
                     s.log(
                        "safety_npc: notInWall="
                           + notInWall
                           + " (x:"
                           + String.format("%.2f->%.2f", this.wallStartX, this.wallFoe.getX())
                           + ") notOverDrop="
                           + notOverDrop
                           + " (y:"
                           + this.dropFoe.getY()
                           + ", x:"
                           + String.format("%.2f", this.dropFoe.getX())
                           + ") npcWorked="
                           + npcWorked
                           + " (npcFoeHp:"
                           + this.npcFoe.getHealth()
                           + ") cleaned="
                           + cleaned
                     );
                     return notInWall && notOverDrop && npcWorked && cleaned;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
   }
}
