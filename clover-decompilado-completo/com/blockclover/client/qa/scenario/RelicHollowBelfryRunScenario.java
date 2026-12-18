package com.blockclover.client.qa.scenario;

import com.blockclover.client.audio.CloverCombatMusic;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.hideout.HideoutFightRules;
import com.blockclover.combat.hideout.HideoutFightService;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicRunService;
import com.blockclover.relic.RelicRuns;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceRun;
import com.blockclover.relic.place.PlaceService;
import com.blockclover.relic.place.RoomRules;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;

public final class RelicHollowBelfryRunScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String PLACE = "hideout_hollow_belfry";
   private static volatile String runId;
   private static volatile List<UUID> waveIds = List.of();
   private static volatile UUID bossId;
   private static volatile List<UUID> addIds = List.of();

   @Override
   public String description() {
      return "Hollow Belfry hideout run in real Hage: room wave, Bell Colossus phases, 40% bat adds, boss music, and 60 min hourly lockout";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private static PlaceDef placeDef() {
      return RelicData.places().places().get("hideout_hollow_belfry");
   }

   private static void at(ServerPlayer p, double x, double y, double z) {
      at(p, x, y, z, 180.0F, 2.0F);
   }

   private static void at(ServerPlayer p, double x, double y, double z, float yaw, float pitch) {
      p.teleportTo(HageQa.hage(p), x, y, z, Set.of(), yaw, pitch, true);
   }

   private static void frameBoss(ServerPlayer p, UUID id, double dist, double lookY) {
      LivingEntity boss = living(p, id);
      if (boss != null) {
         double px = Math.clamp(boss.getX(), -240.5, -222.5);
         double pz = Math.clamp(boss.getZ() + dist, -251.5, -235.5);
         double py = 126.5;
         double dx = boss.getX() - px;
         double dy = boss.getY() + lookY - (py + p.getEyeHeight());
         double dz = boss.getZ() - pz;
         float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
         float pitch = (float)(-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))));
         at(p, px, py, pz, yaw, pitch);
      }
   }

   private static void door(ServerPlayer p) {
      PlaceDef.Box d = placeDef().door();
      at(p, d.centerX(), d.min().y(), d.centerZ());
   }

   private static Optional<RelicRun> run(ServerPlayer p) {
      return runId == null ? Optional.empty() : RelicRunData.of(p.level().getServer()).runs().get(runId);
   }

   private static Optional<PlaceRun> place() {
      return PlaceService.get(runId);
   }

   private static LivingEntity living(ServerPlayer p, UUID id) {
      if (id == null) {
         return null;
      } else {
         ServerLevel level = HageQa.hage(p);
         return level.getEntity(id) instanceof LivingEntity le ? le : null;
      }
   }

   private static int aliveCount(ServerPlayer p, List<UUID> ids) {
      int n = 0;

      for (UUID id : ids) {
         LivingEntity le = living(p, id);
         if (le != null && le.isAlive()) {
            n++;
         }
      }

      return n;
   }

   private void server(ClientAudit.Script s, String name, float at, Consumer<ServerPlayer> work) {
      s.action(name, GAME, at, (mc, audit) -> HageQa.onServer(mc, p -> {
         work.accept(p);
         return null;
      }));
   }

   private void rule(ClientAudit.Script s, String name, float at, Function<ServerPlayer, String> fail) {
      s.action(name, GAME, at, (mc, audit) -> {
         String why = HageQa.onServer(mc, fail::apply);
         HageQa.result(s, name, why == null, why == null ? "" : why);
      });
   }

   private void until(ClientAudit.Script s, String name, float max, Predicate<ServerPlayer> done) {
      s.waitFor(name, ANY, 0.0F, max, mc -> {
         try {
            return HageQa.onServer(mc, done::test);
         } catch (Exception var3x) {
            return false;
         }
      });
   }

   private void dismissScreen(ClientAudit.Script s, String name) {
      s.waitFor(name, ANY, 0.25F, 4.0F, mc -> {
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }

         return mc.gui.screen() == null;
      });
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ANY, 0.0F, 60.0F, mc -> mc.player != null && mc.gui.screen() == null && mc.player.tickCount >= 20);
      s.check("relic_switch_on", GAME, 0.0F, mc -> RelicSwitch.onHere());
      s.action("fresh", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(74);
         mc.options.fovEffectScale().set(0.0);
         mc.options.broadcastOptions();
         ClientAudit.Script.runCommand(mc, "time set noon");
         ClientAudit.Script.runCommand(mc, "weather clear");
         HageQa.onServer(mc, p -> {
            runId = null;
            bossId = null;
            waveIds = List.of();
            addIds = List.of();
            RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
            PlaceService.clear();
            HideoutFightService.clear();
            RelicService.set(p, RelicState.EMPTY);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            at(p, -232.0, 99.0, -215.0, 180.0F, 0.0F);
            return null;
         });
      });
      s.waitFor("hage_loaded", GAME, 0.3F, 20.0F, mc -> mc.level != null && mc.level.dimension() == HageWorld.LEVEL);
      this.rule(s, "real_belfry_blocks_on_map", 0.4F, p -> {
         if (RelicData.places() != null && placeDef() != null) {
            ServerLevel level = HageQa.hage(p);
            int[][] checks = new int[][]{{-232, 98, -241}, {-232, 125, -248}};

            for (int[] c : checks) {
               BlockPos pos = new BlockPos(c[0], c[1], c[2]);
               if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                  return "missing built Belfry floor at " + pos.toShortString() + " (" + level.getBlockState(pos) + ")";
               }
            }

            return null;
         } else {
            return "missing hideout_hollow_belfry place data";
         }
      });
      this.server(s, "to_door", 0.3F, RelicHollowBelfryRunScenario::door);
      this.until(s, "run_started", 6.0F, p -> (runId = RelicRunService.runOf(p.getUUID())) != null);
      this.dismissScreen(s, "dismiss_gate_panel");
      this.rule(
         s,
         "door_started_hideout_run",
         0.0F,
         p -> run(p).filter(r -> r.running() && r.kind() == RelicRun.Kind.HIDEOUT && r.dungeonId().equals("hideout_hollow_belfry")).isPresent()
            ? null
            : "unexpected run " + run(p)
      );
      this.server(s, "trip_rope_vault", 0.3F, p -> at(p, -232.0, 99.2, -234.5, 180.0F, 4.0F));
      this.until(s, "rope_vault_wave_spawned", 6.0F, p -> place().map(pr -> pr.actors().getOrDefault("rope_vault", Set.of()).size() == 4).orElse(false));
      this.rule(s, "rope_vault_kits_verified", 0.0F, p -> {
         Set<UUID> actors = place().map(pr -> pr.actors().getOrDefault("rope_vault", Set.of())).orElse(Set.of());
         waveIds = new ArrayList<>(actors);
         int sentinels = 0;
         int bats = 0;

         for (UUID id : actors) {
            LivingEntity mob = living(p, id);
            if (mob != null && mob.isAlive()) {
               String kit = Combat.kitOf(mob);
               if ("toll_sentinel".equals(kit)) {
                  if (mob instanceof CloverBeast && mob.getType() == CloverNpcs.TOLL_SENTINEL.get()) {
                     sentinels++;
                     continue;
                  }

                  return "sentinel not real entity " + mob.getType();
               }

               if (!"echo_bat".equals(kit)) {
                  return "unexpected kit " + kit;
               }

               if (mob instanceof CloverBeast && mob.getType() == CloverNpcs.ECHO_BAT.get()) {
                  if (!mob.entityTags().contains("blockclover_relic_bat")) {
                     return "echo_bat missing BAT tag";
                  }

                  bats++;
                  continue;
               }

               return "bat not real entity " + mob.getType();
            }

            return "actor missing/dead " + id;
         }

         return sentinels == 2 && bats == 2 ? null : "expected 2 sentinels + 2 bats, got " + sentinels + "/" + bats;
      });
      s.waitFor("rope_vault_walls_up", GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() >= 1);
      this.server(s, "frame_rope_vault", 0.2F, p -> at(p, -232.0, 99.6, -238.5, 180.0F, 2.0F));
      s.capture("belfry_wave_sentinels_bats", GAME, 0.5F);
      this.server(s, "clear_rope_vault", 0.3F, p -> {
         ServerLevel level = HageQa.hage(p);

         for (UUID id : waveIds) {
            LivingEntity mob = living(p, id);
            if (mob != null && mob.isAlive()) {
               mob.hurtServer(level, level.damageSources().playerAttack(p), 10000.0F);
            }
         }
      });
      this.until(s, "rope_vault_cleared", 6.0F, p -> place().map(pr -> RoomRules.phase(pr, "rope_vault") == RoomRules.Phase.CLEARED).orElse(false));
      HideoutPressureQa pressure = new HideoutPressureQa("bell_loft", p -> living(p, bossId));
      this.server(s, "enter_bell_loft", 0.4F, p -> {
         p.setGameMode(GameType.SURVIVAL);
         if (HideoutPressureQa.ENABLED) {
            pressure.start(p);
         } else {
            p.setInvulnerable(true);
            at(p, -232.0, 126.0, -240.0, 180.0F, -6.0F);
         }
      });
      this.until(s, "bell_colossus_spawned", 6.0F, p -> {
         Set<UUID> actors = place().map(pr -> pr.actors().getOrDefault("bell_loft", Set.of())).orElse(Set.of());
         if (actors.size() == 1) {
            bossId = actors.iterator().next();
            return true;
         } else {
            return false;
         }
      });
      this.rule(s, "bell_colossus_kit_and_model", 0.0F, p -> {
         LivingEntity boss = living(p, bossId);
         if (boss != null && boss.isAlive()) {
            if (!(boss instanceof CloverBeast) || boss.getType() != CloverNpcs.BELL_COLOSSUS.get()) {
               return "Bell Colossus not real entity " + boss.getType();
            } else if (!"bell_colossus".equals(Combat.kitOf(boss))) {
               return "wrong boss kit " + Combat.kitOf(boss);
            } else {
               return boss.getMaxHealth() >= 350.0F ? null : "unexpected max HP " + boss.getMaxHealth();
            }
         } else {
            return "Bell Colossus missing";
         }
      });
      if (HideoutPressureQa.ENABLED) {
         pressure.build(s);
      }

      this.server(s, "poke_bell_colossus", 0.4F, p -> {
         LivingEntity boss = living(p, bossId);
         ServerLevel level = HageQa.hage(p);
         if (boss != null) {
            boss.hurtServer(level, level.damageSources().playerAttack(p), 5.0F);
         }
      });
      s.waitFor("bell_colossus_music_active", GAME, 0.0F, 8.0F, mc -> CloverCombatMusic.phase() == CloverCombatMusic.Phase.FIGHT);
      this.server(s, "frame_belfry_p1", 0.65F, p -> frameBoss(p, bossId, 7.0, 1.8));
      s.capture("bell_colossus_phase1", GAME, 0.85F);
      this.server(s, "trigger_unwound_phase", 0.4F, p -> {
         LivingEntity boss = living(p, bossId);
         ServerLevel level = HageQa.hage(p);
         if (boss != null) {
            boss.invulnerableTime = 0;
            float targetHp = boss.getMaxHealth() * 0.45F;
            float dmg = Math.max(1.0F, boss.getHealth() - targetHp);
            boss.hurtServer(level, level.damageSources().playerAttack(p), dmg);
            if (boss.isAlive() && boss.getHealth() > targetHp) {
               boss.setHealth(targetHp);
            }
         }
      });
      this.until(s, "unwound_phase_active", 5.0F, p -> {
         LivingEntity boss = living(p, bossId);
         FighterPhase fp = boss == null ? null : FighterPhase.of(boss);
         return HideoutFightService.qaPhase(bossId) == HideoutFightRules.BossPhase.PHASE_2 && fp != null && fp.index() >= 1;
      });
      this.server(s, "trigger_bat_adds", 0.4F, p -> {
         LivingEntity boss = living(p, bossId);
         ServerLevel level = HageQa.hage(p);
         if (boss != null) {
            boss.invulnerableTime = 0;
            float targetHp = boss.getMaxHealth() * 0.34F;
            float dmg = Math.max(1.0F, boss.getHealth() - targetHp);
            boss.hurtServer(level, level.damageSources().playerAttack(p), dmg);
            if (boss.isAlive() && boss.getHealth() > targetHp) {
               boss.setHealth(targetHp);
            }
         }
      });
      this.until(s, "bat_adds_spawned", 5.0F, p -> HideoutFightService.qaAddsSummoned(bossId) && HideoutFightService.qaAdds(bossId).size() == 2);
      this.rule(
         s,
         "bat_adds_verified",
         0.0F,
         p -> {
            addIds = new ArrayList<>(HideoutFightService.qaAdds(bossId));
            if (addIds.size() != 2) {
               return "expected 2 bat adds, got " + addIds.size();
            } else {
               for (UUID id : addIds) {
                  LivingEntity add = living(p, id);
                  if (add == null
                     || !add.isAlive()
                     || !"echo_bat".equals(Combat.kitOf(add))
                     || add.getType() != CloverNpcs.ECHO_BAT.get()
                     || !add.entityTags().contains("blockclover_relic_bat")) {
                     return "bad bat add " + id;
                  }
               }

               return null;
            }
         }
      );
      this.server(s, "frame_belfry_p2", 0.7F, p -> frameBoss(p, bossId, 7.5, 1.9));
      s.capture("bell_colossus_unwound_adds", GAME, 0.9F);
      this.server(s, "kill_bell_colossus", 0.4F, p -> {
         LivingEntity boss = living(p, bossId);
         ServerLevel level = HageQa.hage(p);
         if (boss != null) {
            boss.hurtServer(level, level.damageSources().playerAttack(p), 10000.0F);
         }
      });
      this.until(
         s,
         "bell_colossus_won_and_adds_gone",
         6.0F,
         p -> aliveCount(p, addIds) == 0 && RelicService.get(p).lockedOut("hideout_hollow_belfry", System.currentTimeMillis()).isPresent()
      );
      this.dismissScreen(s, "dismiss_win_panel");
      this.rule(s, "belfry_hourly_lockout", 0.0F, p -> {
         RelicState st = RelicService.get(p);
         Optional<RelicState.Lockout> lock = st.lockedOut("hideout_hollow_belfry", System.currentTimeMillis());
         long mins = lock.<Long>map(l -> (l.untilEpochMs() - System.currentTimeMillis()) / 60000L).orElse(-1L);
         if (!lock.isEmpty() && lock.get().reason() == RelicState.Reason.WIN && mins >= 58L && mins <= 60L) {
            return aliveCount(p, addIds) == 0 ? null : "adds still alive after kill";
         } else {
            return "expected 60m WIN lockout, got " + lock + " (" + mins + "m)";
         }
      });
      this.server(s, "leave_and_test_lockout", 0.4F, p -> {
         p.setInvulnerable(false);
         p.setGameMode(GameType.CREATIVE);
         p.getAbilities().flying = true;
         p.onUpdateAbilities();
         RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
         PlaceService.clear();
         door(p);
      });
      this.dismissScreen(s, "dismiss_locked_gate");
      this.rule(s, "belfry_locked_door_refuses", 1.2F, p -> {
         boolean out = RelicRunService.runOf(p.getUUID()) == null;
         return out ? null : "locked player entered run " + RelicRunService.runOf(p.getUUID());
      });
      this.server(s, "tidy", 0.4F, p -> {
         p.setInvulnerable(false);
         RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
         PlaceService.clear();
         HideoutFightService.clear();
         RelicService.set(p, RelicState.EMPTY);
         p.setGameMode(GameType.SURVIVAL);
         p.teleportTo(p.level().getServer().overworld(), 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      });
      s.done(GAME, 0.6F);
   }
}
