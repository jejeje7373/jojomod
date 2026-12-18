package com.blockclover.client.qa.scenario;

import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicChoiceRules;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.ui.relic.RelicChoiceScreens;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.vault.VaultFightService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicRunService;
import com.blockclover.relic.RelicRuns;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.net.RelicCastPayload;
import com.blockclover.relic.net.RelicEnterPayload;
import com.blockclover.relic.place.PillarRules;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceOverlay;
import com.blockclover.relic.place.PlaceRun;
import com.blockclover.relic.place.PlaceService;
import com.blockclover.relic.place.RoomRules;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class RelicVaultFullScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String VAULT = "vault_three_vows";
   private static final String PICK_TOME = "tome_binding";
   private static volatile String runId;
   private static volatile UUID bossId;
   private static volatile long revBeforeGate;

   @Override
   public String description() {
      return "Full real Vault of Three Vows run in Hage: gate enter, all 6 rooms, Warden win, tome pick, cast state, and 24h lockout";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   private static PlaceDef vault() {
      return RelicData.places().places().get("vault_three_vows");
   }

   private static Optional<RelicRun> run(ServerPlayer p) {
      return runId == null ? Optional.empty() : RelicRunData.of(p.level().getServer()).runs().get(runId);
   }

   private static Optional<PlaceRun> place() {
      return PlaceService.get(runId);
   }

   private static void at(ServerPlayer p, double x, double y, double z) {
      p.teleportTo(HageQa.hage(p), x, y, z, Set.of(), 180.0F, 0.0F, true);
   }

   private static void killMob(ServerLevel level, ServerPlayer p, LivingEntity mob) {
      for (int i = 0; i < 4 && mob.isAlive(); i++) {
         mob.invulnerableTime = 0;
         mob.hurtServer(level, level.damageSources().playerAttack(p), 10000.0F);
      }
   }

   private static void killRoom(ServerPlayer p, String roomId) {
      ServerLevel level = HageQa.hage(p);
      Set<UUID> actors = place().map(pr -> pr.actors().getOrDefault(roomId, Set.of())).orElse(Set.of());

      for (UUID id : new ArrayList<>(actors)) {
         if (level.getEntity(id) instanceof LivingEntity mob && mob.isAlive()) {
            killMob(level, p, mob);
         }
      }
   }

   private static String verifyWave(ServerPlayer p, String roomId, Map<String, Integer> wantKits, boolean checkGround) {
      ServerLevel level = HageQa.hage(p);
      Set<UUID> actors = place().map(pr -> pr.actors().getOrDefault(roomId, Set.of())).orElse(Set.of());
      int totalWant = wantKits.values().stream().mapToInt(Integer::intValue).sum();
      if (actors.size() != totalWant) {
         return roomId + ": expected " + totalWant + " actors, got " + actors.size();
      } else {
         PlaceDef.Box box = vault().room(roomId).orElseThrow().box();
         Map<String, Integer> seen = new HashMap<>();

         for (UUID id : actors) {
            if (!(level.getEntity(id) instanceof LivingEntity mob) || !mob.isAlive()) {
               return roomId + ": missing/dead actor " + id;
            }

            String kit = Combat.kitOf(mob);
            seen.merge(kit == null ? "null" : kit, 1, Integer::sum);
            if (!box.contains(mob.getX(), mob.getY(), mob.getZ())) {
               return roomId + ": " + kit + " outside box at " + mob.position();
            }

            if (checkGround && !"vault_mana_moth".equals(kit)) {
               BlockPos feet = mob.blockPosition();
               boolean floor = !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()
                  || !level.getBlockState(feet.below(2)).getCollisionShape(level, feet.below(2)).isEmpty();
               if (!floor) {
                  return roomId + ": " + kit + " has no solid floor below " + feet.toShortString();
               }
            }
         }

         return seen.equals(wantKits) ? null : roomId + ": kits=" + seen + " want=" + wantKits;
      }
   }

   private void server(ClientAudit.Script s, String name, float at, Consumer<ServerPlayer> work) {
      s.action(name, GAME, at, (mc, audit) -> HageQa.onServer(mc, p -> {
         work.accept(p);
         return null;
      }));
   }

   private void rule(ClientAudit.Script s, String name, float at, Function<ServerPlayer, String> fail) {
      this.ruleOn(s, GAME, name, at, fail);
   }

   private void ruleOn(ClientAudit.Script s, Class<?> screen, String name, float at, Function<ServerPlayer, String> fail) {
      s.action(name, screen, at, (mc, audit) -> {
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

   private void clearCombatRoom(ClientAudit.Script s, String roomId, double x, double y, double z, Map<String, Integer> wantKits, boolean checkGround) {
      int wantCount = wantKits.values().stream().mapToInt(Integer::intValue).sum();
      this.server(s, "enter_" + roomId, 0.25F, p -> at(p, x, y, z));
      this.until(s, "spawn_" + roomId, 8.0F, p -> place().map(pr -> pr.actors().getOrDefault(roomId, Set.of()).size() == wantCount).orElse(false));
      this.rule(s, "verify_" + roomId, 0.0F, p -> verifyWave(p, roomId, wantKits, checkGround));
      s.waitFor("walls_" + roomId, GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() >= 1);
      this.server(s, "kill_" + roomId, 0.2F, p -> killRoom(p, roomId));
      this.until(s, "cleared_" + roomId, 8.0F, p -> place().map(pr -> RoomRules.phase(pr, roomId) == RoomRules.Phase.CLEARED).orElse(false));
      s.waitFor("walls_clear_" + roomId, GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() == 0);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ANY, 0.0F, 60.0F, mc -> {
         if (mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().equals("RelicChoiceScreen")) {
            mc.gui.setScreen(null);
         }

         return mc.player != null && mc.gui.screen() == null && mc.player.tickCount >= 20;
      });
      s.check("relic_switch_on", GAME, 0.0F, mc -> RelicSwitch.onHere());
      this.server(s, "setup_hage", 0.0F, p -> {
         runId = null;
         bossId = null;
         RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
         PlaceService.clear();
         VaultFightService.clear();
         RelicService.set(p, RelicState.EMPTY);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
         p.getInventory().clearContent();
         p.setGameMode(GameType.SURVIVAL);
         p.setInvulnerable(true);
         p.setHealth(p.getMaxHealth());
         at(p, -19.5, 111.0, -242.0);
      });
      s.waitFor(
         "hage_loaded",
         GAME,
         0.5F,
         20.0F,
         mc -> mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && Math.abs(mc.player.getX() - -19.5) < 4.0
            && Math.abs(mc.player.getZ() - -242.0) < 4.0
      );
      this.until(s, "vault_map_ready", 30.0F, p -> {
         if (RelicData.places() != null && vault() != null) {
            ServerLevel level = HageQa.hage(p);
            int[][] floorChecks = new int[][]{{-20, 95, -278}, {-20, 92, -294}, {-20, 89, -315}, {-20, 85, -331}, {-20, 81, -347}, {-20, 75, -371}};

            for (int[] c : floorChecks) {
               BlockPos pos = new BlockPos(c[0], c[1], c[2]);
               if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                  return false;
               }
            }

            for (PlaceDef.Pos lp : vault().vowWall().orElseThrow().lecterns()) {
               BlockPos dais = new BlockPos(lp.x(), lp.y() - 2, lp.z());
               if (level.getBlockState(dais).getCollisionShape(level, dais).isEmpty()) {
                  return false;
               }
            }

            return true;
         } else {
            return false;
         }
      });
      this.rule(s, "real_vault_blocks_on_map", 0.0F, p -> {
         ServerLevel level = HageQa.hage(p);
         int[][] floorChecks = new int[][]{{-20, 95, -278}, {-20, 92, -294}, {-20, 89, -315}, {-20, 85, -331}, {-20, 81, -347}, {-20, 75, -371}};

         for (int[] c : floorChecks) {
            BlockPos pos = new BlockPos(c[0], c[1], c[2]);
            if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
               return "missing built floor block at " + pos.toShortString() + " (" + level.getBlockState(pos) + ")";
            }
         }

         for (PlaceDef.Pos lp : vault().vowWall().orElseThrow().lecterns()) {
            BlockPos dais = new BlockPos(lp.x(), lp.y() - 2, lp.z());
            if (level.getBlockState(dais).getCollisionShape(level, dais).isEmpty()) {
               return "missing lectern dais block at " + dais.toShortString();
            }
         }

         return null;
      });
      s.action("step_to_door_threshold", GAME, 0.2F, (mc, audit) -> {
         revBeforeGate = RelicClientState.partyRevision();
         HageQa.onServer(mc, p -> {
            at(p, -19.5, 98.0, -269.6);
            return null;
         });
      });
      s.waitFor("gate_panel_opened", ANY, 0.0F, 8.0F, mc -> mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().equals("RelicChoiceScreen"));
      s.waitFor("gate_party_synced", ANY, 0.0F, 6.0F, mc -> RelicClientState.partyRevision() > revBeforeGate);
      s.action("not_started_before_enter", ANY, 0.0F, (mc, audit) -> {
         String cur = HageQa.onServer(mc, p -> RelicRunService.runOf(p.getUUID()));
         HageQa.result(s, "not_started_before_enter", cur == null, "runOf before ENTER=" + cur);
      });
      s.check("click_gate_enter", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("enter"));
      s.waitFor("gate_closed_after_enter", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
      this.until(s, "enter_started_run", 6.0F, p -> (runId = RelicRunService.runOf(p.getUUID())) != null);
      this.rule(
         s,
         "vault_run_active",
         0.0F,
         p -> run(p).filter(r -> r.running() && r.kind() == RelicRun.Kind.TOME && r.dungeonId().equals("vault_three_vows")).isPresent() && place().isPresent()
            ? null
            : "run=" + run(p)
      );
      this.clearCombatRoom(s, "antechamber", -19.5, 96.0, -277.5, Map.of("vault_rune_husk", 3), true);
      this.clearCombatRoom(s, "scriptorium", -19.5, 93.0, -289.5, Map.of("vault_rune_husk", 2, "vault_inkbound_scribe", 2), true);
      this.server(s, "enter_vows_hall", 0.25F, p -> at(p, -19.5, 90.0, -311.5));
      s.waitFor("seal_wall_up", GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() >= 1);

      for (int round = 0; round < 2; round++) {
         this.server(s, "turn_pillars_" + round, 1.0F + round, p -> vault().pillars().orElseThrow().list().forEach(pl -> {
            PillarRules.Face now = place().orElseThrow().pillars().faces().get(pl.id());
            int need = (PillarRules.Face.of(pl.solution()).orElseThrow().ordinal() - now.ordinal() + 3) % 3;
            if (need > 0) {
               PlaceService.useAt(p, new BlockPos(pl.pos().x(), pl.pos().y(), pl.pos().z()));
            }
         }));
      }

      this.until(s, "tri_seal_opened", 6.0F, p -> place().map(pr -> pr.pillars().doorOpen()).orElse(false));
      s.waitFor("seal_wall_gone", GAME, 0.0F, 5.0F, mc -> ClientFightGroups.softWallCount() == 0);
      this.clearCombatRoom(s, "cistern", -19.5, 86.0, -326.5, Map.of("vault_ridge_hound", 4, "vault_mana_moth", 3, "vault_inkbound_scribe", 1), true);
      this.clearCombatRoom(s, "chained_stair", -19.5, 82.0, -344.5, Map.of("vault_chain_warden", 2), true);
      this.server(s, "enter_rotunda", 0.25F, p -> at(p, -19.5, 76.0, -360.0));
      this.until(s, "warden_spawned", 8.0F, p -> {
         Set<UUID> actors = place().map(pr -> pr.actors().getOrDefault("rotunda", Set.of())).orElse(Set.of());
         if (actors.size() == 1) {
            bossId = actors.iterator().next();
            return true;
         } else {
            return false;
         }
      });
      this.rule(s, "warden_kit_verified", 0.0F, p -> {
         if (!(HageQa.hage(p).getEntity(bossId) instanceof LivingEntity boss && boss.isAlive())) {
            return "warden missing/dead";
         } else if (!"vault_warden".equals(Combat.kitOf(boss))) {
            return "wrong boss kit " + Combat.kitOf(boss);
         } else {
            return boss.entityTags().contains("blockclover_relic_boss") ? null : "missing boss tag";
         }
      });
      this.server(s, "engage_warden", 0.3F, p -> {
         ServerLevel level = HageQa.hage(p);
         if (level.getEntity(bossId) instanceof LivingEntity boss && boss.isAlive()) {
            boss.hurtServer(level, level.damageSources().playerAttack(p), 10.0F);
         }
      });
      this.server(s, "defeat_warden", 0.7F, p -> {
         ServerLevel level = HageQa.hage(p);
         if (level.getEntity(bossId) instanceof LivingEntity boss && boss.isAlive()) {
            killMob(level, p, boss);
         }
      });
      this.until(s, "vault_won", 8.0F, p -> place().map(PlaceRun::won).orElse(false));
      this.ruleOn(s, ANY, "vow_wall_awake_and_win_lockout", 0.0F, p -> {
         PlaceRun pr = place().orElseThrow();
         boolean wall = PlaceOverlay.of(vault(), RelicData.places().rules(), pr, 0L).stream().anyMatch(m -> m.key().equals("vow_wall_awake"));
         Optional<RelicState.Lockout> lock = RelicService.get(p).lockedOut("vault_three_vows", System.currentTimeMillis());
         long mins = lock.<Long>map(l -> (l.untilEpochMs() - System.currentTimeMillis()) / 60000L).orElse(-1L);
         if (!wall) {
            return "vow wall did not wake on boss win";
         } else if (!lock.isEmpty() && lock.get().reason() == RelicState.Reason.WIN && mins >= 1438L && mins <= 1440L) {
            return RelicService.get(p).picks().size() == 1 ? null : "expected 1 pending pick, got " + RelicService.get(p).picks().size();
         } else {
            return "expected 24h WIN lockout, got " + lock + " (" + mins + "m)";
         }
      });
      s.waitFor("choice_party_synced", ANY, 0.0F, 6.0F, mc -> RelicClientState.choiceParty() != null);
      s.check(
         "lectern_air_kept_for_props",
         ANY,
         0.0F,
         mc -> mc.level != null && mc.level.getBlockState(new BlockPos(-20, 78, -375)).isAir() && mc.level.getBlockState(new BlockPos(-20, 77, -375)).isAir()
      );
      s.waitFor("tome_choice_opened", ANY, 0.0F, 10.0F, mc -> RelicChoiceScreens.qaChoice() != null && RelicChoiceScreens.qaChoice().opened());
      s.check("pick_select_tome", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("card.tome_binding"));
      s.check("pick_click_take", ANY, 0.2F, mc -> RelicChoiceScreens.qaClick("take") && RelicChoiceScreens.qaChoice().asking());
      s.waitFor("pick_ask_ready", ANY, 0.0F, 3.0F, mc -> RelicChoiceScreens.qaChoice() != null && RelicChoiceScreens.qaChoice().askReady());
      s.check("pick_confirm_yes", ANY, 0.1F, mc -> RelicChoiceScreens.qaClick("ask.yes") && RelicChoiceScreens.qaChoice().stage == RelicChoiceRules.Stage.TAKEN);
      s.waitFor(
         "tome_owned_and_equipped",
         ANY,
         0.0F,
         6.0F,
         mc -> RelicClientState.ownedTomes().containsKey("tome_binding")
            && "tome_binding".equals(RelicClientState.equippedTome())
            && RelicClientState.state().picks().isEmpty()
      );
      s.waitFor("tome_choice_closed", ANY, 0.0F, 8.0F, mc -> mc.gui.screen() == null);
      this.server(s, "clear_controls_before_cast", 0.1F, Binds::free);
      s.action(
         "cast_picked_tome",
         GAME,
         0.15F,
         (mc, audit) -> ClientPacketDistributor.sendToServer(new RelicCastPayload(Slot.TOME.ordinal()), new CustomPacketPayload[0])
      );
      s.waitFor("client_cast_state_active", GAME, 0.0F, 5.0F, mc -> {
         RelicClientState.Casting c = RelicClientState.casting();
         return c != null && c.slot() == Slot.TOME && "tome_binding".equals(c.relicId()) && "tome".equals(RelicClientState.castingSlotKey());
      });
      s.waitFor("client_cast_state_clears", GAME, 0.0F, 10.0F, mc -> RelicClientState.casting() == null);
      this.server(s, "leave_vault_bounds", 0.2F, p -> at(p, -19.5, 111.0, -240.0));
      s.waitFor("choice_party_cleared", GAME, 0.5F, 8.0F, mc -> RelicClientState.choiceParty() == null);
      this.server(s, "return_to_door_locked", 0.5F, p -> at(p, -19.5, 98.0, -269.6));
      s.waitFor("locked_gate_opened", ANY, 0.0F, 8.0F, mc -> mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().equals("RelicChoiceScreen"));
      s.action("close_and_send_locked_enter", ANY, 0.2F, (mc, audit) -> {
         mc.gui.setScreen(null);
         ClientPacketDistributor.sendToServer(RelicEnterPayload.enter("vault_three_vows"), new CustomPacketPayload[0]);
      });
      s.waitFor("locked_refusal_received", GAME, 0.0F, 6.0F, mc -> {
         RelicClientState.Refusal r = RelicClientState.lastRefusal("door");
         return r != null && "LOCKED".equals(r.code()) && "vault_three_vows".equals(r.scope()) && RelicClientState.gateRefusal("vault_three_vows") != null;
      });
      this.rule(
         s,
         "locked_player_stays_out",
         0.0F,
         p -> RelicRunService.runOf(p.getUUID()) == null ? null : "locked player entered run " + RelicRunService.runOf(p.getUUID())
      );
      this.server(s, "tidy", 0.2F, p -> {
         p.setInvulnerable(false);
         RelicRunData.of(p.level().getServer()).set(RelicRuns.EMPTY);
         PlaceService.clear();
         VaultFightService.clear();
         RelicService.set(p, RelicState.EMPTY);
         p.setGameMode(GameType.SURVIVAL);
         p.teleportTo(p.level().getServer().overworld(), 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      });
      s.done(GAME, 0.5F);
   }
}
