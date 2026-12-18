package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.DesertCoffinSpell;
import com.blockclover.relic.spell.EmberAshStormSpell;
import com.blockclover.relic.spell.ScrollTrioRuntime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jspecify.annotations.Nullable;

public final class ScrollTrioServerScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1440;
   private static final int HOME_Z = -1288;
   private static final String ALLY_TEAM = "qa_scroll_trio_ally";
   private final List<Mob> spawned = new ArrayList<>();
   private final Map<BlockPos, BlockState> coffinPatchBefore = new HashMap<>();
   private final int[] aimStreak = new int[]{0};
   private int arenaY;
   private long castStart = Long.MIN_VALUE;
   private Vec3 aimTarget = Vec3.ZERO;
   private Mob meteorFoe;
   private Mob meteorAlly;
   private long meteorHitAge = -1L;
   private float meteorHpAfterImpact;
   private Mob coffinStepFoe;
   private Mob coffinBossFoe;
   private Mob coffinArmourFoe;
   private Mob coffinAlly;
   private Mob npcCaster;
   private Mob npcCoffinVictim;
   private Mob npcAshVictim;
   private Mob ashWallFrontFoe;
   private Mob ashWallBehindFoe;
   private Mob ashStepFoe;
   private Mob ashAlly;

   @Override
   public String description() {
      return "Server side of Crimson Meteor (IMPACT=24), Desert Coffin, and Ember Ash Storm behind relics switch: uneven ground, walls/steps, allies, boss/armour resists, NPC casts, cleanup";
   }

   @Override
   public long timeoutSeconds() {
      return 210L;
   }

   private static ScrollTrioServerScenario.Probe probe(Minecraft mc, String scrollId) {
      try {
         return HageQa.onServer(
            mc,
            p -> {
               long now = p.level().getServer().overworld().getGameTime();
               CloverCastService.Running running = CloverCastService.casting(p);
               int count = RelicService.get(p).count(scrollId);
               return new ScrollTrioServerScenario.Probe(
                  count,
                  RelicService.get(p).isReady(Slot.SCROLL, now),
                  now,
                  running == null ? null : running.slot(),
                  running == null ? Long.MIN_VALUE : running.startTick()
               );
            }
         );
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private void pressScroll(ClientAudit.Script s, String name, float at) {
      s.action(name, GAME, at, (mc, audit) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
   }

   private void clearCooldown(ServerPlayer p, String scrollId) {
      RelicService.set(p, RelicService.get(p).equip(Slot.SCROLL, scrollId).startCooldown(Slot.SCROLL, p.level().getServer().overworld().getGameTime(), 0));
   }

   private void resetArena(ServerLevel level) {
      for (int x = 1430; x <= 1450; x++) {
         for (int z = -1292; z <= -1268; z++) {
            level.setBlockAndUpdate(new BlockPos(x, this.arenaY - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

            for (int h = 0; h < 6; h++) {
               level.setBlockAndUpdate(new BlockPos(x, this.arenaY + h, z), Blocks.AIR.defaultBlockState());
            }
         }
      }
   }

   private void discardSpawned(ServerLevel level) {
      for (Mob m : this.spawned) {
         if (m != null && !m.isRemoved()) {
            m.discard();
         }
      }

      this.spawned.clear();
   }

   private Mob spawnHusk(ServerPlayer p, double x, double y, double z, boolean ally, String kit) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, 180.0F, 0.0F);
      p.level().addFreshEntity(m);
      if (ally) {
         Scoreboard sb = p.level().getServer().getScoreboard();
         PlayerTeam team = sb.getPlayerTeam("qa_scroll_trio_ally");
         if (team == null) {
            team = sb.addPlayerTeam("qa_scroll_trio_ally");
         }

         sb.addPlayerToTeam(p.getScoreboardName(), team);
         sb.addPlayerToTeam(m.getStringUUID(), team);
      } else if (kit != null) {
         Combat.claim(m, kit, 11, null);
      }

      this.spawned.add(m);
      return m;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         } else if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }
      });
      s.waitFor("alive", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      int[] cmdIdx = new int[]{0};

      for (String c : new String[]{
         "tick unfreeze",
         "time set noon",
         "weather clear",
         "gamerule advance_time false",
         "gamemode adventure @p",
         "clear @p",
         "effect give @p minecraft:resistance 600 4 true"
      }) {
         s.command("stage_" + cmdIdx[0]++, GAME, 0.2F, c);
      }

      s.action(
         "stage_switch_and_meteor",
         GAME,
         0.3F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               ScrollTrioRuntime.clear();
               ServerLevel level = p.level().getServer().overworld();
               this.arenaY = level.getChunk(90, -81).getHeight(Types.MOTION_BLOCKING, 1440, -1288) + 1;
               this.resetArena(level);
               p.teleportTo(level, 1440.5, this.arenaY, -1287.5, Set.of(), 0.0F, 14.0F, true);
               p.setDeltaMovement(Vec3.ZERO);
               p.resetFallDistance();
               p.setHealth(p.getMaxHealth());
               RelicService.set(
                  p,
                  RelicState.EMPTY
                     .grant("scroll_crimson_meteor", 2)
                     .grant("scroll_desert_coffin", 2)
                     .grant("scroll_ember_ash_storm", 4)
                     .equip(Slot.SCROLL, "scroll_desert_coffin")
               );
               this.npcCaster = this.spawnHusk(p, 1446.5, this.arenaY, -1287.5, false, null);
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
      s.waitFor("ready_for_switch_check", GAME, 0.2F, 10.0F, mc -> "scroll_desert_coffin".equals(RelicClientState.equippedScroll()) && mc.player.onGround());
      s.action("switch_off", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         RelicSwitch.qaForceOff(true);
         return null;
      }));
      this.pressScroll(s, "press_while_switch_off", 0.1F);
      s.waitForTicks("wait_switch_off", GAME, 0.0F, 10, 4.0F, mc -> true);
      s.check(
         "switch_off_blocks_player_and_npc",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     boolean npcRefused = !CloverCastService.tryCastNpc(this.npcCaster, "scroll_desert_coffin", () -> p.position())
                        && !CloverCastService.tryCastNpc(this.npcCaster, "scroll_ember_ash_storm", () -> p.position());
                     boolean playerRefused = CloverCastService.casting(p) == null && RelicService.get(p).count("scroll_desert_coffin") == 2;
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
      s.action("stage_meteor_targets", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         this.discardSpawned(level);
         this.resetArena(level);
         this.meteorFoe = this.spawnHusk(p, 1440.5, this.arenaY, -1279.5, false, "road_mage_fire");
         this.meteorAlly = this.spawnHusk(p, 1442.0, this.arenaY, -1279.5, true, null);
         p.teleportTo(level, 1440.5, this.arenaY, -1287.5, Set.of(), 0.0F, 8.0F, true);
         this.aimTarget = new Vec3(1440.5, this.arenaY + 0.9, -1279.5);
         this.aimStreak[0] = 0;
         this.clearCooldown(p, "scroll_crimson_meteor");
         return null;
      }));
      s.waitFor("meteor_equipped", GAME, 0.2F, 10.0F, mc -> "scroll_crimson_meteor".equals(RelicClientState.equippedScroll()));
      s.waitFor("aim_meteor", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      this.pressScroll(s, "cast_meteor", 0.2F);
      s.waitForTicks("meteor_started", GAME, 0.0F, 20, 6.0F, mc -> {
         ScrollTrioServerScenario.Probe pr = probe(mc, "scroll_crimson_meteor");
         if (pr.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("meteor_descent_frame", GAME, 0.0F, 60, 8.0F, mc -> this.meteorFoe.level().getGameTime() - this.castStart >= 46L);
      s.capture("meteor_descent_shoulder", GAME, 0.0F);
      s.waitForTicks("meteor_impact_hit", GAME, 0.0F, 40, 8.0F, mc -> {
         if (this.meteorFoe != null && !(this.meteorFoe.getHealth() >= 99.5F)) {
            this.meteorHitAge = this.meteorFoe.level().getGameTime() - this.castStart;
            this.meteorHpAfterImpact = this.meteorFoe.getHealth();
            return true;
         } else {
            return false;
         }
      });
      s.waitForTicks("meteor_peak_frame", GAME, 0.0F, 20, 6.0F, mc -> this.meteorFoe.level().getGameTime() - this.castStart >= 59L);
      s.capture("meteor_peak_shoulder", GAME, 0.0F);
      s.check("meteor_hits_on_new_tick_56_and_spares_ally", GAME, 0.0F, mc -> {
         s.log("meteor hit at cast age " + this.meteorHitAge + ", foe hp=" + this.meteorHpAfterImpact + ", ally hp=" + this.meteorAlly.getHealth());
         return this.meteorHitAge >= 55L && this.meteorHitAge <= 57L && this.meteorHpAfterImpact <= 85.0F && this.meteorAlly.getHealth() >= 99.9F;
      });
      s.waitForTicks("meteor_crater_burn", GAME, 0.0F, 40, 8.0F, mc -> this.meteorFoe != null && this.meteorFoe.getHealth() < this.meteorHpAfterImpact - 0.5F);
      s.check(
         "meteor_crater_damages_foe_not_ally",
         GAME,
         0.0F,
         mc -> this.meteorFoe.getHealth() < this.meteorHpAfterImpact - 0.5F && this.meteorAlly.getHealth() >= 99.9F
      );
      s.action("drop_meteor_cast", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCastService.finishRelic(p);
         ScrollTrioRuntime.forget(p);
         return null;
      }));
      s.action("stage_coffin", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         this.discardSpawned(level);
         this.resetArena(level);

         for (int x = 1439; x <= 1441; x++) {
            level.setBlockAndUpdate(new BlockPos(x, this.arenaY, -1280), Blocks.STONE.defaultBlockState());
         }

         this.coffinPatchBefore.clear();

         for (int x = 1436; x <= 1444; x++) {
            for (int z = -1284; z <= -1276; z++) {
               for (int y = this.arenaY - 1; y <= this.arenaY + 3; y++) {
                  BlockPos bp = new BlockPos(x, y, z);
                  this.coffinPatchBefore.put(bp, level.getBlockState(bp));
               }
            }
         }

         this.coffinStepFoe = this.spawnHusk(p, 1440.5, this.arenaY + 1.0, -1279.5, false, "road_mage_fire");
         this.coffinBossFoe = this.spawnHusk(p, 1442.0, this.arenaY, -1280.0, false, "road_mage_fire");
         this.coffinBossFoe.addTag("blockclover_unbindable");
         this.coffinArmourFoe = this.spawnHusk(p, 1438.5, this.arenaY, -1280.0, false, "road_mage_fire");
         HitStun.hyperArmour(this.coffinArmourFoe, level.getGameTime() + 100L);
         this.coffinAlly = this.spawnHusk(p, 1439.0, this.arenaY, -1278.6, true, null);
         p.teleportTo(level, 1440.5, this.arenaY, -1287.5, Set.of(), 0.0F, 4.0F, true);
         this.aimTarget = new Vec3(1440.5, this.arenaY + 1.9, -1279.5);
         this.aimStreak[0] = 0;
         this.clearCooldown(p, "scroll_desert_coffin");
         return null;
      }));
      s.waitFor("coffin_equipped", GAME, 0.2F, 10.0F, mc -> "scroll_desert_coffin".equals(RelicClientState.equippedScroll()));
      s.waitFor("aim_coffin", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      this.pressScroll(s, "cast_coffin", 0.2F);
      s.waitForTicks("coffin_started", GAME, 0.0F, 20, 6.0F, mc -> {
         ScrollTrioServerScenario.Probe pr = probe(mc, "scroll_desert_coffin");
         if (pr.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("coffin_vortex_frame", GAME, 0.0F, 35, 6.0F, mc -> this.coffinStepFoe.level().getGameTime() - this.castStart >= 22L);
      s.capture("coffin_vortex_shoulder", GAME, 0.0F);
      s.waitForTicks("coffin_closed", GAME, 0.0F, 45, 6.0F, mc -> this.coffinStepFoe.level().getGameTime() - this.castStart >= 32L);
      s.capture("coffin_close_shoulder", GAME, 0.0F);
      s.check(
         "coffin_uneven_ground_no_blocks_resists_and_ally",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel level = p.level().getServer().overworld();
                     boolean blocksUntouched = this.coffinPatchBefore.entrySet().stream().allMatch(e -> level.getBlockState(e.getKey()).equals(e.getValue()));
                     boolean stepCaught = this.coffinStepFoe.getHealth() < 95.0F
                        && Binds.isBound(this.coffinStepFoe)
                        && this.coffinStepFoe.getY() >= this.arenaY + 0.95;
                     boolean bossResisted = this.coffinBossFoe.getHealth() < 95.0F
                        && !Binds.isBound(this.coffinBossFoe)
                        && DesertCoffinSpell.qaResisted(this.coffinBossFoe.getUUID());
                     boolean armourResisted = this.coffinArmourFoe.getHealth() < 95.0F
                        && !Binds.isBound(this.coffinArmourFoe)
                        && DesertCoffinSpell.qaResisted(this.coffinArmourFoe.getUUID());
                     boolean allySafe = this.coffinAlly.getHealth() >= 99.9F && !Binds.isBound(this.coffinAlly);
                     s.log(
                        "coffin check: centre="
                           + DesertCoffinSpell.qaLastCentre(p.getUUID())
                           + " blocks="
                           + blocksUntouched
                           + " step="
                           + stepCaught
                           + "(hp="
                           + this.coffinStepFoe.getHealth()
                           + ",y="
                           + this.coffinStepFoe.getY()
                           + ",bound="
                           + Binds.isBound(this.coffinStepFoe)
                           + ") boss="
                           + bossResisted
                           + "(hp="
                           + this.coffinBossFoe.getHealth()
                           + ") armour="
                           + armourResisted
                           + "(hp="
                           + this.coffinArmourFoe.getHealth()
                           + ") ally="
                           + allySafe
                           + "(hp="
                           + this.coffinAlly.getHealth()
                           + ")"
                     );
                     return blocksUntouched && stepCaught && bossResisted && armourResisted && allySafe;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.check("coffin_forget_releases_root", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               ScrollTrioRuntime.forget(p);
               CloverCastService.finishRelic(p);
               return !Binds.isBound(this.coffinStepFoe) && DesertCoffinSpell.qaRootedCount(p.getUUID()) == 0;
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.action("npc_cast_coffin", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.npcCaster = this.spawnHusk(p, 1446.5, this.arenaY, -1286.5, false, null);
         this.npcCoffinVictim = this.spawnHusk(p, 1446.5, this.arenaY, -1280.5, false, "road_mage_fire");
         boolean ok = CloverCastService.tryCastNpc(this.npcCaster, "scroll_desert_coffin", () -> this.npcCoffinVictim.position());
         if (!ok) {
            a.fail("NPC failed to cast scroll_desert_coffin");
         }

         return null;
      }));
      s.waitForTicks(
         "npc_coffin_hits",
         GAME,
         0.0F,
         45,
         6.0F,
         mc -> this.npcCoffinVictim != null && this.npcCoffinVictim.getHealth() < 95.0F && Binds.isBound(this.npcCoffinVictim)
      );
      s.check("npc_coffin_damaged_and_rooted", GAME, 0.0F, mc -> this.npcCoffinVictim.getHealth() < 95.0F && Binds.isBound(this.npcCoffinVictim));
      s.action("stage_ash_wall", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         ScrollTrioRuntime.clear();
         ServerLevel level = p.level().getServer().overworld();
         this.discardSpawned(level);
         this.resetArena(level);

         for (int x = 1438; x <= 1442; x++) {
            level.setBlockAndUpdate(new BlockPos(x, this.arenaY, -1283), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(x, this.arenaY + 1, -1283), Blocks.STONE.defaultBlockState());
         }

         this.ashWallFrontFoe = this.spawnHusk(p, 1440.5, this.arenaY, -1285.0, false, "road_mage_fire");
         this.ashWallBehindFoe = this.spawnHusk(p, 1440.5, this.arenaY, -1280.0, false, "road_mage_fire");
         p.teleportTo(level, 1440.5, this.arenaY, -1287.5, Set.of(), 0.0F, 8.0F, true);
         this.aimTarget = new Vec3(1440.5, this.arenaY + 0.9, -1285.0);
         this.aimStreak[0] = 0;
         this.clearCooldown(p, "scroll_ember_ash_storm");
         return null;
      }));
      s.waitFor("ash_equipped", GAME, 0.2F, 10.0F, mc -> "scroll_ember_ash_storm".equals(RelicClientState.equippedScroll()));
      s.waitFor("aim_ash_wall", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      this.pressScroll(s, "cast_ash_wall", 0.2F);
      s.waitForTicks("ash_wall_started", GAME, 0.0F, 20, 6.0F, mc -> {
         ScrollTrioServerScenario.Probe pr = probe(mc, "scroll_ember_ash_storm");
         if (pr.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("ash_wall_swept", GAME, 0.0F, 55, 8.0F, mc -> this.ashWallFrontFoe.level().getGameTime() - this.castStart >= 40L);
      s.check("ash_stops_at_wall_and_spares_behind_wall", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               double len = EmberAshStormSpell.qaLastPathLength(p.getUUID());
               s.log("ash wall pathLen=" + len + " frontHp=" + this.ashWallFrontFoe.getHealth() + " behindHp=" + this.ashWallBehindFoe.getHealth());
               return len > 2.5 && len < 5.0 && this.ashWallFrontFoe.getHealth() < 98.0F && this.ashWallBehindFoe.getHealth() >= 99.9F;
            });
         } catch (Exception var4) {
            throw new IllegalStateException(var4);
         }
      });
      s.action("drop_ash_wall_cast", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCastService.finishRelic(p);
         ScrollTrioRuntime.forget(p);
         return null;
      }));
      s.action("stage_ash_step_and_npc", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         this.discardSpawned(level);
         this.resetArena(level);

         for (int x = 1438; x <= 1442; x++) {
            for (int z = -1283; z <= -1272; z++) {
               level.setBlockAndUpdate(new BlockPos(x, this.arenaY, z), Blocks.STONE.defaultBlockState());
            }
         }

         this.ashStepFoe = this.spawnHusk(p, 1440.5, this.arenaY + 1.0, -1279.5, false, "road_mage_fire");
         this.ashAlly = this.spawnHusk(p, 1440.5, this.arenaY + 1.0, -1281.5, true, null);
         p.teleportTo(level, 1440.5, this.arenaY, -1287.5, Set.of(), 0.0F, 6.0F, true);
         this.aimTarget = new Vec3(1440.5, this.arenaY + 1.5, -1279.5);
         this.aimStreak[0] = 0;
         this.clearCooldown(p, "scroll_ember_ash_storm");
         return null;
      }));
      s.waitFor("aim_ash_step", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimTarget, this.aimStreak));
      this.pressScroll(s, "cast_ash_step", 0.2F);
      s.waitForTicks("ash_step_started", GAME, 0.0F, 20, 6.0F, mc -> {
         ScrollTrioServerScenario.Probe pr = probe(mc, "scroll_ember_ash_storm");
         if (pr.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("ash_step_hits", GAME, 0.0F, 65, 8.0F, mc -> this.ashStepFoe != null && this.ashStepFoe.getHealth() < 98.0F);
      s.capture("ash_sweep_shoulder", GAME, 0.0F);
      s.check("ash_climbs_step_spares_ally_and_cleans_up_on_forget", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               double len = EmberAshStormSpell.qaLastPathLength(p.getUUID());
               boolean climbed = len >= 13.75 && this.ashStepFoe.getHealth() < 98.0F && this.ashAlly.getHealth() >= 99.9F;
               ScrollTrioRuntime.forget(p);
               CloverCastService.finishRelic(p);
               boolean cleaned = !EmberAshStormSpell.qaActive(p.getUUID());
               s.log("ash step pathLen=" + len + " foeHp=" + this.ashStepFoe.getHealth() + " allyHp=" + this.ashAlly.getHealth() + " cleaned=" + cleaned);
               return climbed && cleaned;
            });
         } catch (Exception var4) {
            throw new IllegalStateException(var4);
         }
      });
      s.action("npc_cast_ash", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.npcCaster = this.spawnHusk(p, 1446.5, this.arenaY, -1286.5, false, null);
         this.npcAshVictim = this.spawnHusk(p, 1446.5, this.arenaY, -1281.5, false, "road_mage_fire");
         boolean ok = CloverCastService.tryCastNpc(this.npcCaster, "scroll_ember_ash_storm", () -> this.npcAshVictim.position());
         if (!ok) {
            a.fail("NPC failed to cast scroll_ember_ash_storm");
         }

         return null;
      }));
      s.waitForTicks("npc_ash_hits", GAME, 0.0F, 65, 8.0F, mc -> this.npcAshVictim != null && this.npcAshVictim.getHealth() < 98.0F);
      s.check("npc_ash_damaged_target", GAME, 0.0F, mc -> this.npcAshVictim.getHealth() < 98.0F);
      s.action("cleanup", GAME, 0.2F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.2F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      RelicSwitch.qaForceOff(false);
      if (mc.getSingleplayerServer() != null) {
         mc.getSingleplayerServer().execute(() -> {
            ScrollTrioRuntime.clear();

            for (Mob m : this.spawned) {
               if (m != null && !m.isRemoved()) {
                  m.discard();
               }
            }

            this.spawned.clear();
            ServerScoreboard sb = mc.getSingleplayerServer().getScoreboard();
            PlayerTeam team = sb.getPlayerTeam("qa_scroll_trio_ally");
            if (team != null) {
               sb.removePlayerTeam(team);
            }
         });
      }
   }

   private record Probe(int count, boolean ready, long now, @Nullable Slot casting, long start) {
   }
}
