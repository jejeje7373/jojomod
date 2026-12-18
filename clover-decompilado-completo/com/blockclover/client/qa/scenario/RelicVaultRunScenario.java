package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.audio.CloverCombatMusic;
import com.blockclover.client.combat.WardenPresentation;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.relic.ClientTomeBinding;
import com.blockclover.client.relic.ClientTomeConfinement;
import com.blockclover.client.relic.ClientTomeReversal;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterPhase;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicRunRules;
import com.blockclover.relic.RelicRunService;
import com.blockclover.relic.RelicRuns;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.net.TomeBindingPayload;
import com.blockclover.relic.place.PillarRules;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceOverlay;
import com.blockclover.relic.place.PlaceRun;
import com.blockclover.relic.place.PlaceService;
import com.blockclover.relic.place.RoomRules;
import com.blockclover.relic.spell.TomePowersServer;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RelicVaultRunScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String VAULT = "vault_three_vows";
   private static final UUID PARTNER = new UUID(24256L, 29L);
   private static volatile String runId;
   private static volatile String wipeRunId;
   private static volatile String freshRunId;
   private static volatile String postBossRunId;
   private static volatile UUID wardenUuid;
   private static volatile int wardenEntityId = -1;
   private static volatile long phaseCastStart = Long.MIN_VALUE;
   private static volatile List<UUID> waveIds = List.of();
   private static volatile List<UUID> wipeWaveIds = List.of();
   private static volatile List<UUID> lineupIds = List.of();
   @Nullable
   private VaultWardenProbe probe;

   @Override
   public String description() {
      return "Vault end-to-end: waves, Warden pressure, evasion, rotunda containment, 3 phases/Tomes/music, pillars, leave/rejoin, death lockout, wipe reset";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void cleanup(Minecraft mc) {
      mc.options.keyRight.setDown(false);
      mc.options.keyUp.setDown(false);
      VaultWardenProbe.stop();
      this.probe = null;
   }

   @Nullable
   private static Mob findWarden(ServerPlayer p) {
      ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
      if (level != null && wardenUuid != null) {
         return level.getEntity(wardenUuid) instanceof Mob m && m.isAlive() ? m : null;
      } else {
         return null;
      }
   }

   private static void face(ServerPlayer p, double x, double y, double z, float yaw, float pitch) {
      p.teleportTo(p.level().getServer().getLevel(HageWorld.LEVEL), x, y, z, Set.of(), yaw, pitch, true);
   }

   private static int aliveWaveCount(ServerPlayer p, List<UUID> ids) {
      ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
      if (level == null) {
         return 0;
      } else {
         int n = 0;

         for (UUID id : ids) {
            Entity e = level.getEntity(id);
            if (e != null && e.isAlive()) {
               n++;
            }
         }

         return n;
      }
   }

   private static void killWaveEntities(ServerPlayer p, List<UUID> ids, int maxCount) {
      ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
      if (level != null) {
         int killed = 0;

         for (UUID id : ids) {
            if (killed >= maxCount) {
               break;
            }

            if (level.getEntity(id) instanceof LivingEntity mob && mob.isAlive()) {
               mob.hurtServer(level, level.damageSources().playerAttack(p), 10000.0F);
               killed++;
            }
         }
      }
   }

   private static PlaceDef vault() {
      return RelicData.places().places().get("vault_three_vows");
   }

   private static void at(ServerPlayer p, double x, double y, double z) {
      p.teleportTo(p.level().getServer().getLevel(HageWorld.LEVEL), x, y, z, Set.of(), 180.0F, 0.0F, true);
   }

   private static void door(ServerPlayer p) {
      PlaceDef.Box d = vault().door();
      at(p, d.centerX(), d.min().y(), d.centerZ());
   }

   private static Optional<RelicRun> run(ServerPlayer p) {
      return runId == null ? Optional.empty() : RelicRunData.of(p.level().getServer()).runs().get(runId);
   }

   private static Optional<PlaceRun> place() {
      return PlaceService.get(runId);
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
      s.waitFor(name, ANY, 0.35F, 4.0F, mc -> {
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }

         return mc.gui.screen() == null;
      });
   }

   private static void unprotected(ServerPlayer p) {
      p.removeAllEffects();
      p.setHealth(p.getMaxHealth());
      p.setAbsorptionAmount(0.0F);
      p.invulnerableTime = 0;
      p.getFoodData().setFoodLevel(10);
   }

   private void volley(ClientAudit.Script s, String name, String move, boolean natural, boolean dodge) {
      if (!natural) {
         this.rule(s, name + "_cast", 0.0F, p -> {
            Mob boss = findWarden(p);
            if (boss == null) {
               return "Warden missing";
            } else {
               unprotected(p);
               face(p, -19.5, 76.0, -364.2, 180.0F, 10.0F);
               boss.setPos(-19.5, 76.0, -371.0);
               boss.setYRot(0.0F);
               boss.setYHeadRot(0.0F);
               boss.setYBodyRot(0.0F);
               boss.setDeltaMovement(Vec3.ZERO);
               this.probe = new VaultWardenProbe(boss, p, move);
               return CloverCastService.tryCastNpc(boss, move, p::getEyePosition) ? null : "cast refused";
            }
         });
      }

      this.until(s, name + "_warned", natural ? 18.0F : 5.0F, p -> this.probe != null && this.probe.warned(move.equals("warden_seal_brands") ? 3 : 1));
      if (dodge) {
         s.waitFor(name + "_sidestep", GAME, 0.0F, 3.0F, mc -> {
            boolean clear = mc.player != null && Math.abs(mc.player.getX() + 19.5) >= 3.8;
            mc.options.keyRight.setDown(!clear);
            return clear;
         });
         s.action(name + "_release", GAME, 0.0F, (mc, audit) -> mc.options.keyRight.setDown(false));
      } else {
         s.capture("vault_" + name, GAME, 0.12F);
      }

      this.until(s, name + "_resolved", 5.0F, p -> this.probe != null && this.probe.finished());
      this.rule(s, name + "_marks_and_damage", 0.0F, p -> {
         if (this.probe == null) {
            return "no cast probe";
         } else {
            String detail = name + " " + this.probe.observations(p);
            s.log(detail);
            String fail = this.probe.check(p, dodge);
            VaultWardenProbe.stop();
            this.probe = null;
            return fail == null ? null : fail + " " + detail;
         }
      });
      if (!natural) {
         this.until(s, name + "_recovered", 6.0F, p -> {
            Mob boss = findWarden(p);
            return boss != null && CloverCastService.casting(boss) == null;
         });
         this.server(s, name + "_restore_photo_effects", 0.0F, p -> {
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 2400, 4, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 2400, 4, false, false));
         });
      }
   }

   @Nullable
   private static String edge(ClientAudit.Script s, LivingEntity actor, double x, boolean knockback) {
      Vec3 saved = actor.position();
      Vec3 speed = actor.getDeltaMovement();
      boolean grounded = actor.onGround();

      try {
         actor.setPos(x, 76.0, -356.5);
         actor.setOnGround(true);
         actor.setDeltaMovement(Vec3.ZERO);
         if (knockback) {
            actor.knockback(4.0, 0.0, -1.0, actor.damageSources().generic(), 1.0F);
            if (actor.getDeltaMovement().z < 3.0) {
               return "missing knockback " + actor.getDeltaMovement();
            }

            actor.move(MoverType.SELF, actor.getDeltaMovement());
         } else {
            for (int i = 0; i < 20; i++) {
               actor.move(MoverType.SELF, new Vec3(0.0, -0.08, 0.215));
            }
         }

         double leadingEdge = actor.getBoundingBox().maxZ;
         actor.move(MoverType.SELF, new Vec3(0.0, -6.0, 0.0));
         String sample = String.format(
            Locale.ROOT,
            "rotunda %s %s x=%.1f z=%.3f front=%.3f y=%.3f",
            actor instanceof ServerPlayer ? "player" : "warden",
            knockback ? "knockback" : "walk",
            x,
            actor.getZ(),
            leadingEdge,
            actor.getY()
         );
         s.log(sample);
         double limit = x == -19.5 ? -354.5 : -354.0;
         return actor.getZ() > -356.4 && leadingEdge <= limit + 0.002 && actor.getY() >= 75.99 ? null : sample;
      } finally {
         actor.setPos(saved);
         actor.setDeltaMovement(speed);
         actor.setOnGround(grounded);
         actor.resetFallDistance();
      }
   }

   private void rotunda(ClientAudit.Script s) {
      this.server(s, "rotunda_face_stairs", 0.0F, p -> face(p, -19.5, 76.0, -356.5, 0.0F, 12.0F));
      s.waitFor(
         "rotunda_seal_active", GAME, 0.3F, 5.0F, mc -> mc.player != null && Math.abs(mc.player.getZ() + 356.5) < 0.2 && ClientFightGroups.softWallCount() > 0
      );
      s.action("rotunda_walk_at_stairs", GAME, 0.0F, (mc, audit) -> mc.options.keyUp.setDown(true));
      s.capture("vault_rotunda_stairs", GAME, 0.85F);
      s.action("rotunda_stop", GAME, 1.0F, (mc, audit) -> mc.options.keyUp.setDown(false));
      s.check("rotunda_client_stays_on_floor", GAME, 1.1F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            s.log("Rotunda client at " + mc.player.position());
            return mc.player.getZ() > -356.2 && mc.player.getBoundingBox().maxZ <= -354.498 && mc.player.getY() >= 75.99;
         }
      });
      this.rule(s, "rotunda_server_stays_on_floor", 1.15F, p -> {
         s.log("Rotunda server at " + p.position());
         return p.getZ() > -356.2 && p.getBoundingBox().maxZ <= -354.498 && p.getY() >= 75.99 ? null : "at " + p.position();
      });
      this.server(s, "rotunda_clear_lane", 0.0F, p -> face(p, -19.5, 76.0, -362.0, 0.0F, 12.0F));

      for (double x : new double[]{-24.5, -19.5, -14.5}) {
         String lane = x == -19.5 ? "stair" : (x < -19.5 ? "west" : "east");

         for (boolean knockback : new boolean[]{false, true}) {
            String test = "rotunda_" + lane + (knockback ? "_knockback" : "_walk");
            this.rule(s, test + "_player", 0.0F, p -> edge(s, p, x, knockback));
            this.rule(s, test + "_warden", 0.0F, p -> {
               Mob boss = findWarden(p);
               return boss == null ? "Warden missing" : edge(s, boss, x, knockback);
            });
         }
      }

      this.rule(s, "rotunda_warden_direct_relocation", 0.0F, p -> {
         Mob boss = findWarden(p);
         if (boss == null) {
            return "Warden missing";
         } else {
            boss.setPos(-19.5, 70.0, -349.0);
            s.log("Rotunda direct relocation stopped at " + boss.position());
            return boss.position().distanceTo(new Vec3(-19.5, 76.0, -354.98)) < 0.02 ? null : "at " + boss.position();
         }
      });
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ANY, 0.0F, 60.0F, mc -> mc.player != null && mc.player.tickCount >= 20);
      s.action("fresh", ANY, 0.0F, (mc, audit) -> {
         HageQa.onServer(mc, p -> {
            runId = null;
            wipeRunId = null;
            freshRunId = null;
            postBossRunId = null;
            wardenUuid = null;
            wardenEntityId = -1;
            waveIds = List.of();
            wipeWaveIds = List.of();
            lineupIds = List.of();
            QuestQa.goTo(p, "lane");
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            RelicService.set(p, RelicState.EMPTY);
            return null;
         });
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }
      });
      this.dismissScreen(s, "clear_login_screen");
      this.rule(s, "place_data_loaded", 0.5F, p -> RelicData.places() != null && vault() != null ? null : "no vault place data");
      this.until(s, "vault_real_floors_loaded", 30.0F, p -> {
         ServerLevel level = HageQa.hage(p);

         for (BlockPos floor : List.of(new BlockPos(-20, 95, -278), new BlockPos(-20, 75, -371))) {
            if (level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()) {
               return false;
            }
         }

         return true;
      });
      this.server(s, "to_door", 0.5F, RelicVaultRunScenario::door);
      this.until(s, "run_started", 5.0F, p -> (runId = RelicRunService.runOf(p.getUUID())) != null);
      this.rule(
         s,
         "door_started_run",
         0.0F,
         p -> run(p).filter(rx -> rx.running() && rx.alive().contains(p.getUUID()) && rx.dungeonId().equals("vault_three_vows")).isPresent()
               && place().isPresent()
            ? null
            : "run " + runId + " state " + run(p)
      );
      this.dismissScreen(s, "dismiss_gate_panel");
      this.server(s, "trip_antechamber", 0.3F, p -> at(p, -19.5, 96.0, -277.5));
      this.until(s, "wave_spawned", 6.0F, p -> place().map(pr -> pr.actors().getOrDefault("antechamber", Set.of()).size() == 3).orElse(false));
      this.rule(
         s,
         "wave_on_safe_ground",
         0.0F,
         p -> {
            ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
            Set<UUID> actors = place().map(pr -> pr.actors().getOrDefault("antechamber", Set.of())).orElse(Set.of());
            waveIds = new ArrayList<>(actors);
            if (actors.size() == 3 && level != null) {
               PlaceDef.Box box = vault().room("antechamber").orElseThrow().box();

               for (UUID id : actors) {
                  if (level.getEntity(id) instanceof LivingEntity mob && mob.isAlive()) {
                     if (!"vault_rune_husk".equals(Combat.kitOf(mob))) {
                        return "unexpected kit " + Combat.kitOf(mob);
                     }

                     if (!box.contains(mob.getX(), mob.getY(), mob.getZ())) {
                        return "outside box " + mob.position();
                     }

                     BlockPos feet = mob.blockPosition();
                     if (level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()) {
                        return "no solid floor below " + feet;
                     }

                     if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                        && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                        continue;
                     }

                     return "obstructed head/feet " + feet;
                  }

                  return "actor missing/dead " + id;
               }

               return null;
            } else {
               return "expected 3 antechamber actors, got " + actors.size();
            }
         }
      );
      this.server(s, "frame_husks", 0.1F, p -> face(p, -19.5, 96.5, -275.2, 180.0F, 6.0F));
      s.capture("vault_wave_husks", GAME, 0.45F);
      s.waitFor("room_walls_shown", GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() >= 1);
      this.server(s, "face_forward_gate", 0.2F, p -> at(p, -19.5, 97.0, -282.5));
      s.action("walk_out_forward", GAME, 0.5F, (mc, audit) -> mc.options.keyUp.setDown(true));
      s.capture("room_wall_push", GAME, 0.9F);
      s.action("stop_walk", GAME, 1.3F, (mc, audit) -> mc.options.keyUp.setDown(false));
      this.rule(s, "fighting_room_pushes_back", 1.5F, p -> {
         boolean fighting = place().map(pr -> RoomRules.phase(pr, "antechamber") == RoomRules.Phase.FIGHTING).orElse(false);
         return fighting && p.getZ() > -284.5 ? null : "fighting=" + fighting + " z=" + p.getZ() + " (wall at -284.5)";
      });
      this.server(s, "kill_two_husks", 1.7F, p -> killWaveEntities(p, waveIds, 2));
      this.until(s, "two_down_one_left", 5.0F, p -> aliveWaveCount(p, waveIds) == 1);
      this.rule(s, "room_stays_shut_with_one_alive", 0.6F, p -> {
         boolean fighting = place().map(pr -> RoomRules.phase(pr, "antechamber") == RoomRules.Phase.FIGHTING).orElse(false);
         int left = aliveWaveCount(p, waveIds);
         return fighting && left == 1 ? null : "expected FIGHTING with 1 left, got fighting=" + fighting + " left=" + left;
      });
      s.check("walls_still_up_with_one_alive", GAME, 0.6F, mc -> ClientFightGroups.softWallCount() >= 1);
      this.server(s, "kill_last_husk", 0.8F, p -> killWaveEntities(p, waveIds, 3));
      this.until(s, "room_cleared", 5.0F, p -> place().map(pr -> RoomRules.phase(pr, "antechamber") == RoomRules.Phase.CLEARED).orElse(false));
      s.waitFor("room_walls_gone", GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() == 0);
      this.server(s, "to_hall", 0.3F, p -> at(p, -19.5, 91.0, -312.5));
      s.waitFor("seal_wall_shown", GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() >= 1);
      s.capture("seal_shut", GAME, 0.5F);

      for (int round = 0; round < 2; round++) {
         int r = round;
         this.server(s, "turn_round_" + round, 1.0F + round, p -> vault().pillars().orElseThrow().list().forEach(pl -> {
            PillarRules.Face now = place().orElseThrow().pillars().faces().get(pl.id());
            int need = (PillarRules.Face.of(pl.solution()).orElseThrow().ordinal() - now.ordinal() + 3) % 3;
            if (need > 0) {
               PlaceService.useAt(p, new BlockPos(pl.pos().x(), pl.pos().y(), pl.pos().z()));
            }

            s.log("round " + r + " " + pl.id() + " was " + now + " turns left " + need);
         }));
      }

      this.until(s, "door_open", 5.0F, p -> place().map(pr -> pr.pillars().doorOpen()).orElse(false));
      this.rule(
         s,
         "solve_opens_seal_overlay",
         0.0F,
         p -> {
            PlaceRun pr = place().orElseThrow();
            boolean mark = PlaceOverlay.of(vault(), RelicData.places().rules(), pr, 0L)
               .stream()
               .anyMatch(m -> m.key().equals("seal_door_open") && m.pos().equals(vault().pillars().orElseThrow().door()));
            return mark ? null : "door open but no seal_door_open overlay mark";
         }
      );
      s.waitFor("seal_wall_gone", GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() == 0);
      s.capture("seal_open", GAME, 0.5F);
      this.server(s, "out_of_bounds", 0.3F, p -> at(p, -19.5, 140.0, -230.5));
      this.until(s, "left_run", 5.0F, p -> RelicRunService.runOf(p.getUUID()) == null);
      this.rule(
         s,
         "bounds_leave_marks_away",
         0.0F,
         p -> run(p).filter(rx -> rx.away().containsKey(p.getUUID()) && !rx.alive().contains(p.getUUID())).isPresent() ? null : "state " + run(p)
      );
      this.server(s, "back_to_door", 0.3F, RelicVaultRunScenario::door);
      this.until(s, "rejoined", 5.0F, p -> runId.equals(RelicRunService.runOf(p.getUUID())));
      this.dismissScreen(s, "dismiss_rejoin_panel");
      this.server(
         s,
         "partner_and_die",
         0.3F,
         p -> {
            RelicRunData data = RelicRunData.of(p.level().getServer());
            RelicRunRules.Entry join = RelicRunRules.enter(
               data.runs(),
               "vault_three_vows",
               RelicRun.Kind.TOME,
               PARTNER,
               List.of(PARTNER, p.getUUID()),
               Optional.empty(),
               System.currentTimeMillis(),
               RelicData.defs().rules().relogGraceMs(),
               "unused"
            );
            data.set(join.runs());
            s.log("partner " + join.door());
            p.setGameMode(GameType.SURVIVAL);
            p.hurtServer(p.level(), p.level().damageSources().genericKill(), Float.MAX_VALUE);
         }
      );
      s.waitFor("respawned", ANY, 0.5F, 10.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
      });
      this.rule(
         s,
         "death_lockout_and_out",
         0.5F,
         p -> {
            Optional<RelicState.Lockout> lock = RelicService.get(p).lockedOut("vault_three_vows", System.currentTimeMillis());
            long min = lock.<Long>map(l -> (l.untilEpochMs() - System.currentTimeMillis()) / 60000L).orElse(-1L);
            boolean dead = run(p).map(rx -> rx.running() && rx.dead().contains(p.getUUID())).orElse(false);
            return lock.isPresent() && lock.get().reason() == RelicState.Reason.DEATH && min >= 88L && min <= 90L && dead
               ? null
               : "lockout " + lock + " (" + min + " min), run " + run(p);
         }
      );
      this.server(s, "door_while_locked", 0.3F, p -> {
         p.setGameMode(GameType.CREATIVE);
         p.getAbilities().flying = true;
         p.onUpdateAbilities();
         door(p);
      });
      this.dismissScreen(s, "dismiss_locked_panel");
      this.rule(s, "locked_door_refuses", 1.2F, p -> {
         PlaceDef.Pos e = vault().entry();
         boolean out = RelicRunService.runOf(p.getUUID()) == null;
         boolean atEntry = p.blockPosition().closerThan(new BlockPos(e.x(), e.y(), e.z()), 3.0);
         return out && atEntry ? null : "inRun=" + !out + " pos=" + p.blockPosition();
      });
      s.check("locked_notice_shown", GAME, 0.0F, mc -> QuestHud.hasLiveToastKind("blocked"));
      this.server(s, "clear_lockout_and_door", 0.3F, p -> {
         RelicService.set(p, RelicState.EMPTY);
         door(p);
      });
      this.dismissScreen(s, "dismiss_died_panel");
      this.rule(
         s,
         "died_here_refuses",
         1.2F,
         p -> {
            RelicRunData data = RelicRunData.of(p.level().getServer());
            RelicRunRules.Entry again = RelicRunRules.enter(
               data.runs(),
               "vault_three_vows",
               RelicRun.Kind.TOME,
               p.getUUID(),
               List.of(p.getUUID()),
               Optional.empty(),
               System.currentTimeMillis(),
               RelicData.defs().rules().relogGraceMs(),
               "unused"
            );
            return again.door() == RelicRunRules.Door.DIED_HERE && RelicRunService.runOf(p.getUUID()) == null ? null : "door " + again.door();
         }
      );
      this.server(s, "start_wipe_run", 1.8F, p -> {
         run(p).ifPresent(rx -> PlaceService.end(p.level().getServer(), rx, false));
         RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
         RelicService.set(p, RelicState.EMPTY);
         door(p);
      });
      this.until(s, "wipe_run_started", 5.0F, p -> (wipeRunId = RelicRunService.runOf(p.getUUID())) != null);
      this.dismissScreen(s, "dismiss_wipe_gate_panel");
      this.server(s, "wipe_trip_antechamber", 0.3F, p -> at(p, -19.5, 96.0, -277.5));
      this.until(
         s, "wipe_wave_spawned", 6.0F, p -> PlaceService.get(wipeRunId).map(pr -> pr.actors().getOrDefault("antechamber", Set.of()).size() == 3).orElse(false)
      );
      this.server(s, "solo_wipe", 0.2F, p -> {
         wipeWaveIds = new ArrayList<>(PlaceService.get(wipeRunId).orElseThrow().actors().getOrDefault("antechamber", Set.of()));
         p.setGameMode(GameType.SURVIVAL);
         p.hurtServer(p.level(), p.level().damageSources().genericKill(), Float.MAX_VALUE);
      });
      s.waitFor("wipe_respawned", ANY, 0.5F, 10.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
      });
      this.rule(s, "wipe_despawns_wave_and_ends_run", 0.6F, p -> {
         boolean out = RelicRunService.runOf(p.getUUID()) == null && PlaceService.get(wipeRunId).isEmpty();
         int left = aliveWaveCount(p, wipeWaveIds);
         return out && left == 0 ? null : "out=" + out + " actorsLeft=" + left;
      });
      this.server(s, "reenter_after_wipe", 0.9F, p -> {
         p.setGameMode(GameType.CREATIVE);
         p.getAbilities().flying = true;
         p.onUpdateAbilities();
         RelicService.set(p, RelicState.EMPTY);
         door(p);
      });
      this.until(s, "fresh_run_after_wipe", 5.0F, p -> (freshRunId = RelicRunService.runOf(p.getUUID())) != null && !freshRunId.equals(wipeRunId));
      this.dismissScreen(s, "dismiss_fresh_gate_panel");
      this.rule(
         s,
         "room_reset_dormant_after_wipe",
         0.3F,
         p -> PlaceService.get(freshRunId)
               .filter(pr -> RoomRules.phase(pr, "antechamber") == RoomRules.Phase.DORMANT && pr.actors().getOrDefault("antechamber", Set.of()).isEmpty())
               .isPresent()
            ? null
            : "antechamber not reset to DORMANT"
      );
      this.server(s, "enter_rotunda", 0.2F, p -> {
         p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
         RewardChestEntity chest = RewardChests.standing(p);
         if (chest != null) {
            chest.discard();
         }

         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         unprotected(p);
         face(p, -19.5, 76.0, -364.2, 180.0F, 10.0F);
      });
      this.until(s, "warden_spawned", 6.0F, p -> PlaceService.get(freshRunId).map(pr -> !pr.actors().getOrDefault("rotunda", Set.of()).isEmpty()).orElse(false));
      this.rule(s, "warden_look_and_scale_ok", 0.4F, p -> {
         ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
         Set<UUID> actors = PlaceService.get(freshRunId).map(pr -> pr.actors().getOrDefault("rotunda", Set.of())).orElse(Set.of());
         if (actors.size() == 1 && level != null) {
            wardenUuid = actors.iterator().next();
            Entity e = level.getEntity(wardenUuid);
            if (e instanceof CloverPerson boss && boss.isAlive()) {
               wardenEntityId = boss.getId();
               if (!"vault_warden".equals(Combat.kitOf(boss))) {
                  return "kit=" + Combat.kitOf(boss);
               } else if (!"vault_warden".equals(boss.look())) {
                  return "look=" + boss.look();
               } else {
                  CloverAppearance app = boss.appearance();
                  if ("warden".equals(app.outfit()) && "warden_mask".equals(app.headpiece()) && "warden_tomes".equals(app.necklace())) {
                     double scale = boss.getAttributeValue(Attributes.SCALE);
                     if (Math.abs(scale - 1.6) > 0.05) {
                        return "expected 1.6 scale, got " + scale;
                     } else if (!(boss.getBbHeight() < 2.8F) && !(boss.getBbWidth() < 0.9F)) {
                        EntityDimensions dims = FighterKits.dimensions("vault_warden");
                        if (dims != null && !(dims.height() < 2.8F)) {
                           boss.setPos(-19.5, 76.0, -371.0);
                           boss.setYRot(0.0F);
                           boss.setYHeadRot(0.0F);
                           boss.setYBodyRot(0.0F);
                           boss.setTarget(p);
                           this.probe = new VaultWardenProbe(boss, p, "warden_ink_lances");
                           return null;
                        } else {
                           return "FighterKits.dimensions=" + dims;
                        }
                     } else {
                        return String.format(Locale.ROOT, "expected 1.6x hitbox (>=0.90x2.80), got %.2fx%.2f", boss.getBbWidth(), boss.getBbHeight());
                     }
                  } else {
                     return "unexpected wardrobe " + app;
                  }
               }
            } else {
               return "Warden is not a live CloverPerson: " + e;
            }
         } else {
            return "expected 1 Warden in rotunda, got " + actors.size();
         }
      });
      s.waitFor("warden_rendered_and_music", GAME, 0.3F, 8.0F, mc -> WardenPresentation.propFrames() > 0L && CloverCombatMusic.bossId() == wardenEntityId);
      s.check("warden_client_scale_synced", GAME, 0.0F, mc -> {
         if (!((mc.level == null ? null : mc.level.getEntity(wardenEntityId)) instanceof CloverPerson cb)) {
            return false;
         } else {
            s.log(String.format(Locale.ROOT, "Client Warden scale=%.2f bb=%.2fx%.2f", cb.getScale(), cb.getBbWidth(), cb.getBbHeight()));
            return cb.getScale() >= 1.55F && cb.getBbHeight() >= 2.8F && cb.getBbWidth() >= 0.9F;
         }
      });
      this.volley(s, "warden_ai_lances", "warden_ink_lances", true, false);
      this.server(s, "warden_p1_hold", 0.1F, p -> {
         Mob boss = findWarden(p);
         if (boss != null) {
            boss.setNoAi(true);
            boss.getNavigation().stop();
            boss.setDeltaMovement(Vec3.ZERO);
            CloverCastService.finishRelic(boss);
            FighterKits.interruptAttack(boss);
            CloverCastService.cancel(boss);
         }
      });
      this.until(s, "warden_p1_cast_ready", 5.0F, p -> {
         Mob boss = findWarden(p);
         return boss != null && CloverCastService.casting(boss) == null;
      });
      this.volley(s, "warden_replay_lances", "warden_ink_lances", false, true);
      this.rotunda(s);
      this.rule(s, "warden_tome_reversal_runs", 0.1F, p -> {
         Mob boss = findWarden(p);
         if (boss == null) {
            return "Warden missing";
         } else {
            face(p, -18.7, 76.0, -364.2, 174.0F, -4.0F);
            boss.setPos(-19.5, 76.0, -371.0);
            boss.setYRot(0.0F);
            boss.setYHeadRot(0.0F);
            boss.setYBodyRot(0.0F);
            boolean started = CloverCastService.tryCastNpc(boss, "tome_reversal", p::getEyePosition);
            phaseCastStart = p.level().getServer().getLevel(HageWorld.LEVEL).getGameTime();
            boolean live = TomePowersServer.activeReversals() >= 1;
            return started && live ? null : "started=" + started + " activeReversals=" + TomePowersServer.activeReversals();
         }
      });
      s.waitFor(
         "warden_reversal_gate_open",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.level != null && mc.level.getGameTime() - phaseCastStart >= 32L && ClientTomeReversal.state(wardenEntityId, phaseCastStart) != null
      );
      s.capture("vault_warden_phase1", GAME, 0.0F);
      this.server(s, "warden_to_phase2", 0.2F, p -> {
         Mob boss = findWarden(p);
         if (boss != null) {
            CloverCastService.finishRelic(boss);
            TomePowersServer.forget(boss);
            FighterKits.interruptAttack(boss);
            CloverCastService.cancel(boss);
            boss.setNoAi(false);
            boss.setHealth(boss.getMaxHealth() * 0.62F);
            boss.setPos(-19.1, 76.0, -370.0);
            boss.setYRot(14.0F);
            boss.setYHeadRot(14.0F);
            boss.setYBodyRot(14.0F);
         }

         face(p, -19.9, 76.0, -364.0, 186.0F, -4.0F);
      });
      this.until(s, "warden_phase2_synced", 8.0F, p -> {
         Mob boss = findWarden(p);
         FighterPhase ph = boss == null ? null : FighterPhase.of(boss);
         return ph != null && ph.index() == 1;
      });
      this.server(s, "warden_p2_hold", 0.05F, p -> {
         Mob boss = findWarden(p);
         if (boss != null) {
            boss.setNoAi(true);
            boss.getNavigation().stop();
            boss.setDeltaMovement(Vec3.ZERO);
            CloverCastService.finishRelic(boss);
            FighterKits.interruptAttack(boss);
            CloverCastService.cancel(boss);
         }
      });
      this.until(s, "warden_p2_cast_ready", 5.0F, p -> {
         Mob boss = findWarden(p);
         return boss != null && CloverCastService.casting(boss) == null;
      });
      this.volley(s, "warden_replay_brands", "warden_seal_brands", false, false);
      this.rule(s, "warden_tome_confinement_runs", 0.1F, p -> {
         Mob boss = findWarden(p);
         if (boss == null) {
            return "Warden missing";
         } else {
            face(p, -19.9, 76.0, -364.0, 186.0F, -4.0F);
            boss.setPos(-19.1, 76.0, -370.0);
            boss.setYRot(14.0F);
            boss.setYHeadRot(14.0F);
            boss.setYBodyRot(14.0F);
            boolean started = CloverCastService.tryCastNpc(boss, "tome_confinement", p::position);
            phaseCastStart = p.level().getServer().getLevel(HageWorld.LEVEL).getGameTime();
            boolean live = TomePowersServer.activeConfinements() >= 1;
            return started && live ? null : "started=" + started + " activeConfinements=" + TomePowersServer.activeConfinements();
         }
      });
      s.waitFor("warden_confinement_risen", GAME, 0.0F, 8.0F, mc -> {
         if (mc.level == null || mc.level.getGameTime() - phaseCastStart < 35L) {
            return false;
         } else if (ClientTomeConfinement.state(wardenEntityId, phaseCastStart) == null) {
            return false;
         } else {
            try {
               return HageQa.onServer(mc, p -> TomePowersServer.standingSegments(wardenUuid) >= 4);
            } catch (Exception var2x) {
               return false;
            }
         }
      });
      this.server(s, "frame_warden_p2", 0.05F, p -> face(p, -20.5, 76.0, -368.0, 196.0F, -8.0F));
      s.capture("vault_warden_phase2", GAME, 0.35F);
      this.server(s, "warden_to_phase3", 0.6F, p -> {
         Mob boss = findWarden(p);
         if (boss != null) {
            CloverCastService.finishRelic(boss);
            TomePowersServer.forget(boss);
            FighterKits.interruptAttack(boss);
            CloverCastService.cancel(boss);
            boss.setNoAi(false);
            boss.setHealth(boss.getMaxHealth() * 0.32F);
            boss.setPos(-19.8, 76.0, -371.0);
            boss.setYRot(-12.0F);
            boss.setYHeadRot(-12.0F);
            boss.setYBodyRot(-12.0F);
         }

         face(p, -18.2, 76.0, -364.8, 166.0F, -6.0F);
      });
      this.until(s, "warden_phase3_synced", 8.0F, p -> {
         Mob boss = findWarden(p);
         FighterPhase ph = boss == null ? null : FighterPhase.of(boss);
         return ph != null && ph.index() == 2;
      });
      this.server(s, "warden_p3_hold", 0.05F, p -> {
         Mob boss = findWarden(p);
         if (boss != null) {
            boss.setNoAi(true);
            boss.getNavigation().stop();
            boss.setDeltaMovement(Vec3.ZERO);
            CloverCastService.finishRelic(boss);
            FighterKits.interruptAttack(boss);
            CloverCastService.cancel(boss);
         }
      });
      this.until(s, "warden_p3_cast_ready", 5.0F, p -> {
         Mob boss = findWarden(p);
         return boss != null && CloverCastService.casting(boss) == null;
      });
      this.rule(s, "warden_tome_binding_runs", 0.15F, p -> {
         Mob boss = findWarden(p);
         if (boss == null) {
            return "Warden missing";
         } else {
            face(p, -18.2, 76.0, -364.8, 166.0F, -6.0F);
            boss.setPos(-19.8, 76.0, -371.0);
            boss.setYRot(-12.0F);
            boss.setYHeadRot(-12.0F);
            boss.setYBodyRot(-12.0F);
            boolean started = CloverCastService.tryCastNpc(boss, "tome_binding", p::position);
            phaseCastStart = p.level().getServer().getLevel(HageWorld.LEVEL).getGameTime();
            boolean live = TomePowersServer.activeBindings() >= 1;
            return started && live ? null : "started=" + started + " activeBindings=" + TomePowersServer.activeBindings();
         }
      });
      s.waitFor("warden_binding_chains_live", GAME, 0.0F, 8.0F, mc -> {
         if (mc.level != null && mc.level.getGameTime() - phaseCastStart >= 38L) {
            TomeBindingPayload st = ClientTomeBinding.state(wardenEntityId, phaseCastStart);
            if (st == null) {
               return false;
            } else if (mc.level.getGameTime() - phaseCastStart >= 44L) {
               return true;
            } else {
               try {
                  return HageQa.onServer(mc, p -> TomePowersServer.isBoundByTome(p.getUUID()));
               } catch (Exception var3x) {
                  return false;
               }
            }
         } else {
            return false;
         }
      });
      s.capture("vault_warden_phase3", GAME, 0.0F);
      this.server(s, "frame_warden_close", 0.4F, p -> {
         Mob boss = findWarden(p);
         if (boss != null) {
            CloverCastService.finishRelic(boss);
            TomePowersServer.forget(boss);
            FighterKits.interruptAttack(boss);
            CloverCastService.cancel(boss);
            boss.setNoAi(true);
            boss.getNavigation().stop();
            boss.setDeltaMovement(Vec3.ZERO);
            boss.setPos(-20.44, 76.0, -371.0);
            boss.setYRot(0.0F);
            boss.setYHeadRot(0.0F);
            boss.setYBodyRot(0.0F);
         }

         p.setDeltaMovement(Vec3.ZERO);
         face(p, -18.35, 76.0, -371.0, 14.0F, 3.0F);
      });
      s.action("front_camera_close", GAME, 0.5F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
      s.capture("vault_warden_close", GAME, 0.95F);
      s.action("restore_camera_after_close", GAME, 1.05F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      this.server(s, "restore_warden_ai", 1.1F, p -> {
         Mob boss = findWarden(p);
         if (boss != null) {
            boss.setNoAi(false);
         }
      });
      this.server(s, "boss_wipe", 1.3F, p -> {
         p.removeAllEffects();
         p.hurtServer(p.level(), p.level().damageSources().genericKill(), Float.MAX_VALUE);
      });
      s.waitFor("boss_wipe_respawned", ANY, 0.5F, 10.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
      });
      this.rule(s, "boss_wipe_cleans_warden_and_tomes", 0.6F, p -> {
         boolean out = RelicRunService.runOf(p.getUUID()) == null && PlaceService.get(freshRunId).isEmpty();
         Mob boss = findWarden(p);
         int activeTomes = TomePowersServer.activeConfinements() + TomePowersServer.activeBindings() + TomePowersServer.activeReversals();
         return out && boss == null && activeTomes == 0 ? null : "out=" + out + " bossAlive=" + (boss != null) + " activeTomes=" + activeTomes;
      });
      this.server(s, "spawn_vault_lineup", 0.4F, p -> {
         p.setGameMode(GameType.CREATIVE);
         p.getAbilities().flying = true;
         p.onUpdateAbilities();
         RelicService.set(p, RelicState.EMPTY);
         ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
         List<UUID> spawned = new ArrayList<>();
         String[] kits = new String[]{"vault_ridge_hound", "vault_mana_moth", "vault_inkbound_scribe", "vault_rune_husk", "vault_chain_warden"};
         double[] xs = new double[]{-24.0, -21.8, -19.5, -17.2, -14.8};

         for (int i = 0; i < kits.length; i++) {
            Mob m = FighterKits.spawnEncounter(level, kits[i], 10, new Vec3(xs[i], 76.0, -371.0), 0.0F, null, "", (Component)null, false, null);
            if (m != null) {
               m.setNoAi(true);
               m.setYRot(0.0F);
               m.setYHeadRot(0.0F);
               spawned.add(m.getUUID());
            }
         }

         lineupIds = spawned;
         face(p, -19.4, 76.4, -363.2, 180.0F, -2.0F);
      });
      s.capture("vault_enemies_lineup", GAME, 1.0F);
      this.server(s, "tidy", 0.6F, p -> {
         ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
         if (level != null) {
            for (UUID id : lineupIds) {
               Entity e = level.getEntity(id);
               if (e != null) {
                  e.discard();
               }
            }
         }

         lineupIds = List.of();
         if (postBossRunId != null) {
            RelicRunData.of(p.level().getServer()).runs().get(postBossRunId).ifPresent(rx -> PlaceService.end(p.level().getServer(), rx, false));
         }

         RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
         p.removeAllEffects();
         p.setGameMode(GameType.SURVIVAL);
         QuestQa.goTo(p, "lane");
      });
      s.done(GAME, 1.0F);
   }
}
