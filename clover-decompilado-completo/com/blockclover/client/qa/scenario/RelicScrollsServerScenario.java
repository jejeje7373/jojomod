package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitStun;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.magic.CloverCastService;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.GlacierBreathSpell;
import com.blockclover.relic.spell.MurmurationSpell;
import com.blockclover.relic.spell.ScrollControlServer;
import com.blockclover.relic.spell.ScrollServer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jspecify.annotations.Nullable;

public final class RelicScrollsServerScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1480;
   private static final int HOME_Z = -1320;
   private static final String TEAM_NAME = "qa_scroll_allies";
   private static final String[] ALL_SOUNDS = new String[]{
      "road/gb_breath_burst",
      "road/gb_breath_gale",
      "road/gb_breath_low",
      "road/gb_crust_grow",
      "road/gb_crust_spread",
      "road/gb_drake_roar",
      "road/gb_frost_spray",
      "road/gb_inhale_breath",
      "road/gb_inhale_frost",
      "road/gb_inhale_swell",
      "road/gb_mist_settle",
      "road/gb_seize",
      "road/gb_thaw_tick_1",
      "road/gb_thaw_tick_2",
      "road/gb_thaw_tick_3",
      "road/rq_air_tremble",
      "road/rq_choir_high",
      "road/rq_choir_low",
      "road/rq_choir_mid",
      "road/rq_chord_echo",
      "road/rq_chord_pad",
      "road/rq_dust_settle",
      "road/rq_hum_gather",
      "road/rq_ring1_tone",
      "road/rq_ring1_whum",
      "road/rq_ring2_tone",
      "road/rq_ring2_whum",
      "road/rq_ring3_tone",
      "road/rq_ring3_whum",
      "road/rq_silence_hold",
      "road/rq_silence_release",
      "road/rq_silence_ring",
      "road/rq_silence_suck",
      "road/rq_silence_thup",
      "road/rq_voice_gather",
      "road/mm_bite_1",
      "road/mm_bite_2",
      "road/mm_bite_3",
      "road/mm_erupt_chitter",
      "road/mm_gather_1",
      "road/mm_gather_2",
      "road/mm_gather_3",
      "road/mm_launch_shriek",
      "road/mm_launch_whoosh",
      "road/mm_orbit_murmur",
      "road/mm_orbit_squeak",
      "road/mm_orbit_wings",
      "road/mm_scatter",
      "road/mm_shadow_wake",
      "road/mm_swoop_1",
      "road/mm_swoop_2",
      "road/mm_swoop_3"
   };
   private final List<Mob> spawned = new ArrayList<>();
   private final int[] aimStreak = new int[]{0};
   private int arenaY;
   private Vec3 aimSpot = Vec3.ZERO;
   private long castStart = Long.MIN_VALUE;
   private int sentBefore;
   private Mob gbOpen;
   private Mob gbWalled;
   private Mob gbBoss;
   private Mob gbAlly;
   private BlockPos gbWaterSample;
   private Mob rqOpen;
   private Mob rqThinWall;
   private Mob rqThickWall;
   private Mob rqBoss;
   private Mob rqArmoured;
   private Mob rqAlly;
   private Mob rqNpcCaster;
   private Mob mmTarget;
   private Mob mmAlly;
   private Mob mmShooterA;
   private Mob mmShooterB;
   private float mmPlayerHpBefore;

   @Override
   public String description() {
      return "Server port of Glacier Breath, Requiem of Echoes, and Murmuration: walls, boss/armour resists, allies, shared missile catch, NPC casts, cleanup";
   }

   @Override
   public long timeoutSeconds() {
      return 210L;
   }

   private static RelicScrollsServerScenario.Probe probe(Minecraft mc, String scrollId) {
      try {
         return HageQa.onServer(
            mc,
            p -> {
               long now = p.level().getServer().overworld().getGameTime();
               CloverCastService.Running running = CloverCastService.casting(p);
               int count = RelicService.get(p).count(scrollId);
               return new RelicScrollsServerScenario.Probe(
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
      s.action(name, GAME, at, (mc, audit) -> {
         this.sentBefore = RelicKeys.sent();
         ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL);
      });
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      int[] n = new int[]{0};

      for (String c : new String[]{"tick unfreeze", "time set noon", "weather clear", "gamerule advance_time false", "clear @p", "effect clear @p"}) {
         s.command("stage_" + n[0]++, GAME, 0.2F, c);
      }

      s.check("all_scroll_sounds_registered", GAME, 0.0F, mc -> {
         List<String> missing = new ArrayList<>();

         for (String key : ALL_SOUNDS) {
            if (CloverSounds.move(key) == null) {
               missing.add(key);
            }
         }

         s.log("scroll sounds checked=" + ALL_SOUNDS.length + " missing=" + missing);
         return missing.isEmpty();
      });
      s.action(
         "stage_glacier_breath",
         GAME,
         0.3F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               ScrollServer.clear();
               RelicSwitch.qaForceOff(false);
               p.setGameMode(GameType.ADVENTURE);
               ServerLevel level = p.level().getServer().overworld();
               this.arenaY = level.getChunk(92, -83).getHeight(Types.MOTION_BLOCKING, 1480, -1320) + 1;
               resetArena(level, this.arenaY);
               ensureAllyTeam(p);

               for (int x = 1481; x <= 1483; x++) {
                  for (int h = 0; h < 3; h++) {
                     level.setBlockAndUpdate(new BlockPos(x, this.arenaY + h, -1317), Blocks.STONE.defaultBlockState());
                  }
               }

               for (int x = 1479; x <= 1480; x++) {
                  for (int z = -1316; z <= -1314; z++) {
                     level.setBlockAndUpdate(new BlockPos(x, this.arenaY - 1, z), Blocks.WATER.defaultBlockState());
                  }
               }

               this.gbWaterSample = new BlockPos(1480, this.arenaY - 1, -1315);
               p.teleportTo(level, 1480.5, this.arenaY, -1319.5, Set.of(), 0.0F, 14.0F, true);
               p.setDeltaMovement(Vec3.ZERO);
               p.resetFallDistance();
               p.setHealth(p.getMaxHealth());
               this.gbOpen = this.spawnHusk(p, 1480.5, this.arenaY, -1315.0);
               this.gbWalled = this.spawnHusk(p, 1482.0, this.arenaY, -1314.5);
               this.gbBoss = this.spawnHusk(p, 1478.7, this.arenaY, -1315.0);
               this.gbBoss.addTag("blockclover_relic_boss");
               this.gbAlly = this.spawnAllyHusk(p, 1480.5, this.arenaY, -1316.5);
               this.aimSpot = new Vec3(1480.5, this.arenaY + 0.4, -1314.5);
               this.aimStreak[0] = 0;
               RelicService.set(
                  p,
                  RelicState.EMPTY
                     .grant("scroll_glacier_breath", 2)
                     .grant("scroll_requiem_of_echoes", 2)
                     .grant("scroll_murmuration", 2)
                     .equip(Slot.SCROLL, "scroll_glacier_breath")
               );
               return null;
            }
         )
      );
      s.action("shoulder", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.waitFor("gb_client_ready", GAME, 0.2F, 10.0F, mc -> "scroll_glacier_breath".equals(RelicClientState.equippedScroll()) && mc.player.onGround());
      s.waitFor("gb_aim", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimSpot, this.aimStreak));
      this.pressScroll(s, "press_glacier_breath", 0.2F);
      s.waitForTicks("gb_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicScrollsServerScenario.Probe pr = probe(mc, "scroll_glacier_breath");
         if (pr.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("gb_released", GAME, 0.0F, 40, 6.0F, mc -> probe(mc, "scroll_glacier_breath").count() == 1);
      s.waitForTicks("gb_peak_tick", GAME, 0.0F, 30, 5.0F, mc -> mc.level.getGameTime() - this.castStart >= 40L);
      s.capture("glacier_breath_peak", GAME, 0.0F);
      s.waitForTicks("gb_freeze_tick", GAME, 0.0F, 40, 8.0F, mc -> mc.level.getGameTime() - this.castStart >= 59L);
      s.capture("glacier_breath_freeze", GAME, 0.0F);
      s.check(
         "glacier_breath_rules_verified",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel level = p.level().getServer().overworld();
                     boolean openHurt = this.gbOpen.getHealth() < 95.0F;
                     boolean openFrozen = Binds.isBound(this.gbOpen) || ScrollControlServer.qaIsFrozenByGlacier(this.gbOpen.getUUID());
                     double openSlow = ScrollControlServer.qaLastEffectiveSlow(this.gbOpen.getUUID());
                     boolean walledSafe = this.gbWalled.getHealth() == 100.0F && !Binds.isBound(this.gbWalled);
                     boolean bossHurt = this.gbBoss.getHealth() < 95.0F;
                     boolean bossResisted = ScrollControlServer.qaFreezeResisted(this.gbBoss.getUUID()) && !Binds.isBound(this.gbBoss);
                     double bossSlow = ScrollControlServer.qaLastEffectiveSlow(this.gbBoss.getUUID());
                     boolean allySafe = this.gbAlly.getHealth() == 100.0F && !Binds.isBound(this.gbAlly);
                     boolean waterFrosted = ScrollControlServer.qaFrostedWaterCount() > 0 && level.getBlockState(this.gbWaterSample).is(Blocks.FROSTED_ICE);
                     s.log(
                        String.format(
                           Locale.ROOT,
                           "GlacierBreath: openHp=%.1f frozen=%s slow=%.2f walledHp=%.1f bossHp=%.1f bossResisted=%s bossSlow=%.2f allyHp=%.1f frosted=%s",
                           this.gbOpen.getHealth(),
                           openFrozen,
                           openSlow,
                           this.gbWalled.getHealth(),
                           this.gbBoss.getHealth(),
                           bossResisted,
                           bossSlow,
                           this.gbAlly.getHealth(),
                           waterFrosted
                        )
                     );
                     return openHurt
                        && openFrozen
                        && openSlow >= 0.55
                        && walledSafe
                        && bossHurt
                        && bossResisted
                        && bossSlow > 0.0
                        && bossSlow <= 0.30000099999999996
                        && allySafe
                        && waterFrosted;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.check("glacier_breath_cleanup_thaws_and_frees", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               ServerLevel level = p.level().getServer().overworld();
               ScrollServer.forget(p);
               boolean thawed = ScrollControlServer.qaFrostedWaterCount() == 0 && level.getBlockState(this.gbWaterSample).is(Blocks.WATER);
               boolean freed = !Binds.isBound(this.gbOpen);
               s.log("GlacierBreath cleanup: thawed=" + thawed + " freed=" + freed);
               return thawed && freed;
            });
         } catch (Exception var4) {
            throw new IllegalStateException(var4);
         }
      });
      s.action("stage_requiem", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCastService.finishRelic(p);
         this.clearSpawned();
         ScrollServer.clear();
         ServerLevel level = p.level().getServer().overworld();
         resetArena(level, this.arenaY);
         long now = level.getGameTime();

         for (int z = -1321; z <= -1319; z++) {
            for (int h = 0; h < 3; h++) {
               level.setBlockAndUpdate(new BlockPos(1484, this.arenaY + h, z), Blocks.STONE.defaultBlockState());
            }
         }

         for (int z = -1321; z <= -1319; z++) {
            for (int h = 0; h < 3; h++) {
               level.setBlockAndUpdate(new BlockPos(1476, this.arenaY + h, z), Blocks.STONE.defaultBlockState());
               level.setBlockAndUpdate(new BlockPos(1475, this.arenaY + h, z), Blocks.STONE.defaultBlockState());
            }
         }

         p.teleportTo(level, 1480.5, this.arenaY, -1319.5, Set.of(), 0.0F, 14.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         this.rqOpen = this.spawnHusk(p, 1480.5, this.arenaY, -1316.0);
         this.rqThinWall = this.spawnHusk(p, 1486.0, this.arenaY, -1319.5);
         this.rqThickWall = this.spawnHusk(p, 1474.0, this.arenaY, -1319.5);
         this.rqBoss = this.spawnHusk(p, 1480.5, this.arenaY, -1317.5);
         this.rqBoss.addTag("blockclover_relic_boss");
         this.rqArmoured = this.spawnHusk(p, 1480.5, this.arenaY, -1322.5);
         HitStun.hyperArmour(this.rqArmoured, now + 240L);
         this.rqAlly = this.spawnAllyHusk(p, 1481.5, this.arenaY, -1318.0);
         RelicService.set(p, RelicService.get(p).equip(Slot.SCROLL, "scroll_requiem_of_echoes").startCooldown(Slot.SCROLL, now, 0));
         return null;
      }));
      s.waitFor(
         "rq_client_ready",
         GAME,
         0.2F,
         10.0F,
         mc -> "scroll_requiem_of_echoes".equals(RelicClientState.equippedScroll()) && probe(mc, "scroll_requiem_of_echoes").ready()
      );
      this.pressScroll(s, "press_requiem", 0.2F);
      s.waitForTicks("rq_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicScrollsServerScenario.Probe pr = probe(mc, "scroll_requiem_of_echoes");
         if (pr.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("rq_released", GAME, 0.0F, 40, 6.0F, mc -> probe(mc, "scroll_requiem_of_echoes").count() == 1);
      s.waitForTicks("rq_ring2_tick", GAME, 0.0F, 25, 4.0F, mc -> mc.level.getGameTime() - this.castStart >= 35L);
      s.capture("requiem_ring2_wave", GAME, 0.0F);
      s.waitForTicks("rq_ring3_tick", GAME, 0.0F, 20, 4.0F, mc -> mc.level.getGameTime() - this.castStart >= 42L);
      s.capture("requiem_ring3_silence", GAME, 0.0F);
      s.waitForTicks("rq_rings_finished", GAME, 0.0F, 30, 6.0F, mc -> mc.level.getGameTime() - this.castStart >= 47L);
      s.check(
         "requiem_walls_silence_and_resists",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     boolean openHurt = this.rqOpen.getHealth() <= 88.0F;
                     boolean openSilenced = ScrollControlServer.isSilenced(this.rqOpen);
                     boolean silencedNpcBlocked = !CloverCastService.tryCastNpc(this.rqOpen, "mage_ember_bolt", p::position);
                     boolean thinWallHit = this.rqThinWall.getHealth() < 100.0F;
                     boolean thickWallSafe = this.rqThickWall.getHealth() == 100.0F && !ScrollControlServer.isSilenced(this.rqThickWall);
                     boolean bossHurt = this.rqBoss.getHealth() < 90.0F;
                     boolean bossResisted = ScrollControlServer.qaSilenceResisted(this.rqBoss.getUUID()) && !ScrollControlServer.isSilenced(this.rqBoss);
                     boolean armHurt = this.rqArmoured.getHealth() < 90.0F;
                     boolean armResisted = ScrollControlServer.qaSilenceResisted(this.rqArmoured.getUUID()) && !ScrollControlServer.isSilenced(this.rqArmoured);
                     boolean allySafe = this.rqAlly.getHealth() == 100.0F && !ScrollControlServer.isSilenced(this.rqAlly);
                     s.log(
                        String.format(
                           Locale.ROOT,
                           "Requiem: openHp=%.1f silenced=%s npcBlocked=%s thinHp=%.1f thickHp=%.1f bossHp=%.1f bossRes=%s armHp=%.1f armRes=%s allyHp=%.1f",
                           this.rqOpen.getHealth(),
                           openSilenced,
                           silencedNpcBlocked,
                           this.rqThinWall.getHealth(),
                           this.rqThickWall.getHealth(),
                           this.rqBoss.getHealth(),
                           bossResisted,
                           this.rqArmoured.getHealth(),
                           armResisted,
                           this.rqAlly.getHealth()
                        )
                     );
                     return openHurt
                        && openSilenced
                        && silencedNpcBlocked
                        && thinWallHit
                        && thickWallSafe
                        && bossHurt
                        && bossResisted
                        && armHurt
                        && armResisted
                        && allySafe;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.action("stage_npc_requiem", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCastService.finishRelic(p);
         this.clearSpawned();
         ScrollServer.clear();
         ServerLevel level = p.level().getServer().overworld();
         resetArena(level, this.arenaY);
         p.teleportTo(level, 1480.5, this.arenaY, -1319.5, Set.of(), 0.0F, 8.0F, true);
         p.setHealth(p.getMaxHealth());
         this.rqNpcCaster = this.spawnHusk(p, 1480.5, this.arenaY, -1316.0);
         Combat.claim(this.rqNpcCaster, "toll_sentinel", 10, null);
         boolean started = CloverCastService.tryCastNpc(this.rqNpcCaster, "scroll_requiem_of_echoes", p::position);
         if (!started) {
            a.fail("NPC Toll Sentinel failed to cast scroll_requiem_of_echoes");
         }

         this.castStart = level.getGameTime();
         return null;
      }));
      s.waitForTicks("npc_requiem_silenced_player", GAME, 0.0F, 60, 8.0F, mc -> {
         try {
            return HageQa.onServer(mc, ScrollControlServer::isSilenced);
         } catch (Exception var2x) {
            throw new IllegalStateException(var2x);
         }
      });
      s.check("silenced_player_cannot_cast_but_can_dodge", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               long now = p.level().getServer().overworld().getGameTime();
               RelicService.set(p, RelicService.get(p).startCooldown(Slot.SCROLL, now, 0));
               boolean spellBlocked = !CloverCastService.tryCastRelic(p, Slot.SCROLL, "scroll_requiem_of_echoes");
               boolean dodgeAllowed = CloverDefaultDodge.dodge(p, 0, -1, p.getYRot());
               s.log("Silenced player: spellBlocked=" + spellBlocked + " dodgeAllowed=" + dodgeAllowed);
               return spellBlocked && dodgeAllowed;
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.action("stage_murmuration", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCastService.finishRelic(p);
         this.clearSpawned();
         ScrollServer.clear();
         ServerLevel level = p.level().getServer().overworld();
         resetArena(level, this.arenaY);
         long now = level.getGameTime();
         p.teleportTo(level, 1480.5, this.arenaY, -1319.5, Set.of(), 0.0F, 8.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         this.mmPlayerHpBefore = p.getHealth();
         this.mmTarget = this.spawnHusk(p, 1480.5, this.arenaY, -1311.5);
         this.mmAlly = this.spawnAllyHusk(p, 1481.4, this.arenaY, -1311.5);
         this.mmShooterA = this.spawnHusk(p, 1474.5, this.arenaY, -1317.0);
         this.mmShooterB = this.spawnHusk(p, 1485.5, this.arenaY, -1317.0);
         this.aimSpot = new Vec3(1480.5, this.arenaY + 1.0, -1311.5);
         this.aimStreak[0] = 0;
         RelicService.set(p, RelicService.get(p).equip(Slot.SCROLL, "scroll_murmuration").startCooldown(Slot.SCROLL, now, 0));
         return null;
      }));
      s.waitFor(
         "mm_client_ready", GAME, 0.2F, 10.0F, mc -> "scroll_murmuration".equals(RelicClientState.equippedScroll()) && probe(mc, "scroll_murmuration").ready()
      );
      s.waitFor("mm_aim", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimSpot, this.aimStreak));
      this.pressScroll(s, "press_murmuration", 0.2F);
      s.waitForTicks("mm_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicScrollsServerScenario.Probe pr = probe(mc, "scroll_murmuration");
         if (pr.casting() != Slot.SCROLL) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.action("fire_hostile_lane_into_orbit", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         boolean lane = CloverCastService.tryCastNpc(this.mmShooterB, "mage_ember_bolt", p::position);
         if (!lane) {
            a.fail("Shooter B failed to cast mage_ember_bolt");
         }

         return null;
      }));
      s.waitForTicks("mm_orbit_live", GAME, 0.0F, 30, 5.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> MurmurationSpell.orbitInPlay());
         } catch (Exception var2x) {
            throw new IllegalStateException(var2x);
         }
      });
      s.action("fire_hostile_swept_into_orbit", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         boolean swept = CloverCastService.tryCastNpc(this.mmShooterA, "hage_three_leaf_mana_bolt", p::getEyePosition);
         if (!swept) {
            a.fail("Shooter A failed to cast hage_three_leaf_mana_bolt");
         }

         return null;
      }));
      s.waitForTicks("mm_orbit_pic_tick", GAME, 0.0F, 25, 4.0F, mc -> mc.level.getGameTime() - this.castStart >= 26L);
      s.capture("murmuration_orbit", GAME, 0.0F);
      s.waitForTicks("mm_caught_missiles", GAME, 0.0F, 45, 6.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> MurmurationSpell.qaLastCatches(p.getUUID()) >= 2);
         } catch (Exception var2x) {
            throw new IllegalStateException(var2x);
         }
      });
      s.waitForTicks("mm_swoop_pic_tick", GAME, 0.0F, 60, 6.0F, mc -> mc.level.getGameTime() - this.castStart >= 69L);
      s.capture("murmuration_swoop_bite", GAME, 0.0F);
      s.waitForTicks("mm_passes_complete", GAME, 0.0F, 90, 8.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> !MurmurationSpell.qaActive(p.getUUID()) && p.level().getGameTime() - this.castStart >= 110L);
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.check(
         "murmuration_catches_passes_and_npc_casts",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     int catches = MurmurationSpell.qaLastCatches(p.getUUID());
                     int batsLeft = MurmurationSpell.qaLastBatsLeft(p.getUUID());
                     int passHits = MurmurationSpell.qaLastPassHits(p.getUUID());
                     boolean targetHurt = this.mmTarget.getHealth() <= 90.0F;
                     boolean allySafe = this.mmAlly.getHealth() == 100.0F;
                     boolean playerProtected = p.getHealth() >= this.mmPlayerHpBefore - 0.1F;
                     Mob npcGb = this.spawnHusk(p, 1477.0, this.arenaY, -1308.0);
                     Mob npcMm = this.spawnHusk(p, 1483.0, this.arenaY, -1308.0);
                     boolean npcCastGb = CloverCastService.tryCastNpc(npcGb, "scroll_glacier_breath", p::position);
                     boolean npcCastMm = CloverCastService.tryCastNpc(npcMm, "scroll_murmuration", p::position);
                     ScrollServer.clear();
                     RelicSwitch.qaForceOff(true);
                     boolean switchBlocksNpc = !CloverCastService.tryCastNpc(
                        this.spawnHusk(p, 1480.0, this.arenaY, -1307.0), "scroll_glacier_breath", p::position
                     );
                     RelicSwitch.qaForceOff(false);
                     boolean clean = !GlacierBreathSpell.qaActive(npcGb.getUUID())
                        && !MurmurationSpell.qaActive(npcMm.getUUID())
                        && ScrollControlServer.qaFrostedWaterCount() == 0;
                     s.log(
                        String.format(
                           Locale.ROOT,
                           "Murmuration: catches=%d batsLeft=%d passHits=%d targetHp=%.1f allyHp=%.1f playerProtected=%s npcGb=%s npcMm=%s switchBlocks=%s clean=%s",
                           catches,
                           batsLeft,
                           passHits,
                           this.mmTarget.getHealth(),
                           this.mmAlly.getHealth(),
                           playerProtected,
                           npcCastGb,
                           npcCastMm,
                           switchBlocksNpc,
                           clean
                        )
                     );
                     return catches == 2
                        && batsLeft == 8
                        && passHits == 3
                        && targetHurt
                        && allySafe
                        && playerProtected
                        && npcCastGb
                        && npcCastMm
                        && switchBlocksNpc
                        && clean;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.action("cleanup", GAME, 0.2F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.2F);
   }

   private static void resetArena(ServerLevel level, int y) {
      AABB box = new AABB(1456.0, y - 6, -1336.0, 1504.0, y + 16, -1292.0);

      for (Entity e : level.getEntities((Entity)null, box, ent -> ent instanceof Mob || ent instanceof RewardChestEntity)) {
         e.discard();
      }

      for (int x = 1470; x <= 1490; x++) {
         for (int z = -1326; z <= -1304; z++) {
            level.setBlockAndUpdate(new BlockPos(x, y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

            for (int h = 0; h < 6; h++) {
               level.setBlockAndUpdate(new BlockPos(x, y + h, z), Blocks.AIR.defaultBlockState());
            }
         }
      }
   }

   private static void ensureAllyTeam(ServerPlayer p) {
      Scoreboard sb = p.level().getScoreboard();
      PlayerTeam team = sb.getPlayerTeam("qa_scroll_allies");
      if (team == null) {
         team = sb.addPlayerTeam("qa_scroll_allies");
      }

      team.setAllowFriendlyFire(false);
      sb.addPlayerToTeam(p.getScoreboardName(), team);
   }

   private Mob spawnHusk(ServerPlayer p, double x, double y, double z) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, 180.0F, 0.0F);
      p.level().addFreshEntity(m);
      Combat.claim(m, "road_mage_fire", 11, null);
      this.spawned.add(m);
      return m;
   }

   private Mob spawnAllyHusk(ServerPlayer p, double x, double y, double z) {
      Mob m = this.spawnHusk(p, x, y, z);
      Scoreboard sb = p.level().getScoreboard();
      PlayerTeam team = sb.getPlayerTeam("qa_scroll_allies");
      if (team != null) {
         sb.addPlayerToTeam(m.getStringUUID(), team);
      }

      return m;
   }

   private void clearSpawned() {
      for (Mob m : this.spawned) {
         if (m != null && !m.isRemoved()) {
            m.discard();
         }
      }

      this.spawned.clear();
      this.gbOpen = this.gbWalled = this.gbBoss = this.gbAlly = null;
      this.rqOpen = this.rqThinWall = this.rqThickWall = this.rqBoss = this.rqArmoured = this.rqAlly = this.rqNpcCaster = null;
      this.mmTarget = this.mmAlly = this.mmShooterA = this.mmShooterB = null;
   }

   @Override
   public void cleanup(Minecraft mc) {
      RelicSwitch.qaForceOff(false);
      if (mc.getSingleplayerServer() != null) {
         mc.getSingleplayerServer().execute(() -> {
            ScrollServer.clear();
            this.clearSpawned();
            Scoreboard sb = mc.getSingleplayerServer().overworld().getScoreboard();
            PlayerTeam team = sb.getPlayerTeam("qa_scroll_allies");
            if (team != null) {
               sb.removePlayerTeam(team);
            }
         });
      }
   }

   private record Probe(int count, boolean ready, long now, @Nullable Slot casting, long start) {
   }
}
