package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.stats.ClientStatReset;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.ResetResultPayload;
import com.blockclover.network.ResetStatsPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatPoints;
import com.blockclover.stats.StatResetRules;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatTutorial;
import com.blockclover.stats.TrainingRules;
import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class StatResetScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private boolean originalFocus;
   private long shortPress;
   private long acceptedTick;
   private long combatUntil;
   private long projectileLaunch;
   private float maximumBefore;
   private MouseButtonEvent mouse;
   private final int[] request = new int[1];
   private final ResetResultPayload[] firstAnswer = new ResetResultPayload[1];
   private final StatPoints[] totalBefore = new StatPoints[1];
   private final StatPoints trained = new StatPoints(5, 3, 0);

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean has(Minecraft mc, String id) {
      return sheet(mc).paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private MouseButtonEvent point(Minecraft mc, String id) {
      CloverStatSheetScreen screen = sheet(mc);
      StatSheetLayout.Region r = screen.paintedRegions().stream().filter(hit -> hit.id().equals(id)).findFirst().orElseThrow();
      int[] frame = screen.drawn();
      double scale = mc.getWindow().getGuiScale();
      double x = (frame[0] + (r.x() + r.w() / 2.0) * frame[2]) / scale;
      double y = (frame[1] + (r.y() + r.h() / 2.0) * frame[2]) / scale;
      screen.mouseMoved(x, y);
      return new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0));
   }

   private void click(Minecraft mc, String id) {
      MouseButtonEvent button = this.point(mc, id);
      sheet(mc).mouseClicked(button, false);
      sheet(mc).mouseReleased(button);
   }

   private static void focus(Minecraft mc, boolean on) throws ReflectiveOperationException {
      Field focused = mc.getWindow().getClass().getDeclaredField("focused");
      focused.setAccessible(true);
      focused.setBoolean(mc.getWindow(), on);
   }

   @Override
   public String description() {
      return "Stat reset: payload succeeds, totals before = after minus trained, refused when nothing spent and in combat";
   }

   @Override
   public long timeoutSeconds() {
      return 120L;
   }

   private void send() {
      this.request[0] = ClientStatReset.request();
   }

   private boolean answered(StatResetRules.Result expected, ClientAudit.Script s) {
      ResetResultPayload last = ClientStatReset.last();
      if (last != null && last.request() == this.request[0]) {
         HageQa.result(s, "answer_" + this.request[0], last.result() == expected, "got " + last.result() + ", expected " + expected);
         return true;
      } else {
         return false;
      }
   }

   private static boolean server(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         return false;
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      s.command("noon", GAME, 0.5F, "time set noon");
      s.command("survival", GAME, 1.0F, "gamemode survival @a");
      s.command("set_race", GAME, 1.0F, "clover stats race @a human commoner");
      s.command("set_level", GAME, 1.0F, "clover stats level @a 20");
      s.command("reset_start", GAME, 1.0F, "clover stats resetpoints @a");
      s.waitFor("combat_lull", GAME, 1.5F, 20.0F, mc -> server(mc, p -> !CloverStats.recentCombat(p)));
      s.action(
         "train",
         GAME,
         0.2F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               StatTutorial.reset(p, 2);
               boolean ok = CloverStats.train(p, Stat.BODY, this.trained.body()) == TrainingRules.Result.OK
                  && CloverStats.train(p, Stat.POWER, this.trained.power()) == TrainingRules.Result.OK;
               this.maximumBefore = p.getMaxHealth();
               p.setHealth(this.maximumBefore);
               this.totalBefore[0] = CloverStats.derived(p).total();
               HageQa.result(audit, "trained_before_reset", ok && CloverStats.stats(p).trained().equals(this.trained), CloverStats.stats(p).toString());
               return null;
            }
         )
      );
      s.action("reject_invalid_id", GAME, 0.1F, (mc, audit) -> ClientPacketDistributor.sendToServer(new ResetStatsPayload(0), new CustomPacketPayload[0]));
      s.check("invalid_request_preserved_training", GAME, 0.4F, mc -> server(mc, p -> CloverStats.stats(p).trained().equals(this.trained)));
      s.action("open_stats_sheet", GAME, 0.1F, (mc, audit) -> {
         this.originalFocus = mc.isWindowActive();
         focus(mc, true);
         mc.gui.setScreen(new CloverStatSheetScreen());
      });
      s.waitFor("ledger_control_shown", SHEET, 0.0F, 6.0F, mc -> has(mc, "reset.open"));
      s.capture("stat_reset_control", SHEET, 0.2F);
      s.action("preview", SHEET, 0.1F, (mc, audit) -> this.click(mc, "reset.open"));
      s.waitFor("preview_buttons", SHEET, 0.0F, 6.0F, mc -> has(mc, "reset.confirm") && !has(mc, "tab.race"));
      s.capture("stat_reset_preview", SHEET, 0.2F);
      s.action("release_short_hold", SHEET, 0.1F, (mc, audit) -> this.click(mc, "reset.confirm"));
      s.action("test_lost_focus", SHEET, 0.1F, (mc, audit) -> {
         this.mouse = this.point(mc, "reset.confirm");
         sheet(mc).mouseClicked(this.mouse, false);
         focus(mc, false);
         this.shortPress = System.nanoTime();
      });
      s.waitFor("focus_loss_hold_elapsed", SHEET, 0.0F, 5.0F, mc -> System.nanoTime() - this.shortPress > 750000000L);
      s.check("released_and_unfocused_holds_preserve_points", SHEET, 0.0F, mc -> server(mc, p -> CloverStats.stats(p).trained().equals(this.trained)));
      s.action("cancel_and_reopen", SHEET, 0.0F, (mc, audit) -> {
         focus(mc, true);
         sheet(mc).mouseReleased(this.mouse);
         this.click(mc, "reset.cancel");
      });
      s.waitFor("back_to_ledger", SHEET, 0.0F, 5.0F, mc -> has(mc, "reset.open"));
      s.action("open_again", SHEET, 0.0F, (mc, audit) -> this.click(mc, "reset.open"));
      s.waitFor("again_confirmable", SHEET, 0.0F, 5.0F, mc -> has(mc, "reset.confirm"));
      s.action("hold_to_reset", SHEET, 0.0F, (mc, audit) -> {
         this.mouse = this.point(mc, "reset.confirm");
         sheet(mc).mouseClicked(this.mouse, false);
      });
      s.waitFor("server_result_displayed", SHEET, 0.0F, 8.0F, mc -> has(mc, "reset.done"));
      s.capture("stat_reset_done", SHEET, 0.0F);
      s.action("dismiss_result", SHEET, 0.0F, (mc, audit) -> {
         sheet(mc).mouseReleased(this.mouse);
         this.request[0] = ClientStatReset.last().request();
         this.click(mc, "reset.done");
         sheet(mc).onClose();
         focus(mc, this.originalFocus);
      });
      s.waitFor("reset_answer_ok", GAME, 0.6F, 10.0F, mc -> this.answered(StatResetRules.Result.OK, s));
      s.action("keep_first_answer", GAME, 0.0F, (mc, audit) -> this.firstAnswer[0] = ClientStatReset.last());
      s.action(
         "reset_applied",
         GAME,
         0.1F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               PlayerStats st = CloverStats.stats(p);
               int earned = StatRules.pointsAvailable(
                  CloverStats.table(), st.level(), StatRules.findClass(StatRules.findRace(CloverStats.table(), st.race()), st.cls())
               );
               StatPoints after = CloverStats.derived(p).total();
               this.acceptedTick = (Long)p.getData(CloverAttachments.STAT_RESET_TICK);
               HageQa.result(
                  audit,
                  "current_health_fits_reduced_maximum",
                  p.getMaxHealth() < this.maximumBefore && p.getHealth() == p.getMaxHealth(),
                  this.maximumBefore + " -> " + p.getHealth() + "/" + p.getMaxHealth()
               );
               HageQa.result(audit, "trained_zero", st.trained().equals(StatPoints.ZERO), st.trained().toString());
               HageQa.result(audit, "unspent_equals_earned", st.unspent(CloverStats.table()) == earned, st.unspent(CloverStats.table()) + " vs " + earned);
               boolean totals = true;

               for (Stat stat : Stat.values()) {
                  totals &= this.totalBefore[0].get(stat) - this.trained.get(stat) == after.get(stat);
               }

               HageQa.result(audit, "totals_before_equal_after_minus_trained", totals, this.totalBefore[0] + " -> " + after);
               return null;
            }
         )
      );
      s.action("train_after_success", GAME, 0.1F, (mc, audit) -> HageQa.onServer(mc, p -> {
         HageQa.result(audit, "new_training", CloverStats.train(p, Stat.BODY, 1) == TrainingRules.Result.OK, "1 BODY");
         return null;
      }));
      s.action(
         "repeat_same_id", GAME, 0.3F, (mc, audit) -> ClientPacketDistributor.sendToServer(new ResetStatsPayload(this.request[0]), new CustomPacketPayload[0])
      );
      s.waitFor(
         "repeat_answer_ok_again",
         GAME,
         0.3F,
         10.0F,
         mc -> ClientStatReset.last() != null
            && ClientStatReset.last().request() == this.request[0]
            && ClientStatReset.last().result() == StatResetRules.Result.OK
            && ClientStatReset.last() != this.firstAnswer[0]
      );
      s.check(
         "duplicate_keeps_original_receipt_and_new_training",
         GAME,
         0.0F,
         mc -> this.firstAnswer[0].equals(ClientStatReset.last())
            && server(
               mc,
               p -> CloverStats.stats(p).trained().equals(new StatPoints(1, 0, 0)) && (Long)p.getData(CloverAttachments.STAT_RESET_TICK) == this.acceptedTick
            )
      );
      s.waitFor("second_refund_ready", GAME, 0.1F, 6.0F, mc -> server(mc, CloverStats::canRerollStats));
      s.action("new_confirmation", GAME, 0.1F, (mc, audit) -> this.send());
      s.waitFor("new_confirmation_succeeds", GAME, 0.1F, 6.0F, mc -> this.answered(StatResetRules.Result.OK, s));
      s.action("train_after_second_refund", GAME, 0.1F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.acceptedTick = (Long)p.getData(CloverAttachments.STAT_RESET_TICK);
         return CloverStats.train(p, Stat.BODY, 1);
      }));
      s.waitFor("stale_receipt_check_ready", GAME, 0.1F, 6.0F, mc -> server(mc, CloverStats::canRerollStats));
      s.action(
         "older_confirmation",
         GAME,
         0.1F,
         (mc, audit) -> ClientPacketDistributor.sendToServer(new ResetStatsPayload(this.firstAnswer[0].request()), new CustomPacketPayload[0])
      );
      s.check(
         "older_success_preserves_training_and_clock",
         GAME,
         0.3F,
         mc -> server(mc, p -> CloverStats.stats(p).trained().body() == 1 && (Long)p.getData(CloverAttachments.STAT_RESET_TICK) == this.acceptedTick)
      );
      s.command("clear_new_training", GAME, 0.1F, "clover stats resetpoints @a");
      s.action("second_request", GAME, 0.3F, (mc, audit) -> this.send());
      s.waitFor("second_answer_nothing_spent", GAME, 0.3F, 10.0F, mc -> this.answered(StatResetRules.Result.NOTHING_SPENT, s));
      s.action("train_and_hurt", GAME, 0.3F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverStats.train(p, Stat.BODY, 4);
         p.hurtServer(p.level(), p.damageSources().generic(), 1.0F);
         HageQa.result(audit, "in_combat", CloverStats.recentCombat(p), "player took damage");
         return null;
      }));
      s.action("combat_request", GAME, 0.4F, (mc, audit) -> this.send());
      s.waitFor("combat_answer_refused", GAME, 0.4F, 10.0F, mc -> this.answered(StatResetRules.Result.IN_COMBAT, s));
      s.check("combat_points_kept", GAME, 0.1F, mc -> server(mc, p -> CloverStats.stats(p).trained().equals(new StatPoints(4, 0, 0))));
      s.check("combat_window_synced_to_owner", GAME, 0.1F, mc -> ClientStatReset.blocked());
      s.action("open_combat_sheet", GAME, 0.0F, (mc, audit) -> mc.gui.setScreen(new CloverStatSheetScreen()));
      s.waitFor("combat_ledger", SHEET, 0.0F, 5.0F, mc -> has(mc, "reset.open"));
      s.action("try_blocked_control", SHEET, 0.0F, (mc, audit) -> this.click(mc, "reset.open"));
      s.check("combat_panel_stays_closed", SHEET, 0.1F, mc -> !has(mc, "reset.confirm") && has(mc, "reset.open"));
      s.capture("stat_reset_in_combat", SHEET, 0.0F);
      s.action("close_combat_sheet", SHEET, 0.1F, (mc, audit) -> sheet(mc).onClose());
      s.action(
         "save_load_combat_and_paid_rolls",
         GAME,
         0.1F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, p.registryAccess());
               p.saveWithoutId(out);
               FakePlayer loaded = new FakePlayer(p.level(), p.getGameProfile());
               loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, p.registryAccess(), out.buildResult()));
               this.combatUntil = (Long)p.getData(CloverAttachments.STAT_COMBAT_UNTIL);
               HageQa.result(
                  audit,
                  "saved_combat_clock_survives_player_reload",
                  CloverStats.recentCombat(loaded)
                     && (Long)loaded.getData(CloverAttachments.STAT_COMBAT_UNTIL) == this.combatUntil
                     && (Long)loaded.getData(CloverAttachments.STAT_RESET_TICK) == this.acceptedTick,
                  "overworld deadline " + this.combatUntil
               );
               return null;
            }
         )
      );

      for (RerollRules.Kind kind : List.of(RerollRules.Kind.RACE, RerollRules.Kind.STATUS)) {
         s.action(
            "protected_paid_roll_" + kind,
            GAME,
            0.4F,
            (mc, audit) -> HageQa.onServer(
               mc,
               p -> {
                  RerollState original = CloverRerolls.of(p);
                  CloverRerolls.set(p, RerollRules.give(original, kind, 1));
                  RerollState inventory = CloverRerolls.of(p);
                  PlayerStats stats = CloverStats.stats(p);
                  RerollRules.Action action = kind == RerollRules.Kind.RACE ? RerollRules.Action.ROLL_RACE : RerollRules.Action.ROLL_STATUS;
                  CloverRerolls.act(p, action.ordinal(), 0, "");
                  HageQa.result(
                     audit,
                     "refused_roll_keeps_token_and_stats_" + kind,
                     inventory.equals(CloverRerolls.of(p)) && stats.equals(CloverStats.stats(p)),
                     kind.toString()
                  );
                  CloverRerolls.set(p, original);
                  return null;
               }
            )
         );
      }

      s.command("spectate", GAME, 0.1F, "gamemode spectator @a");
      s.check(
         "spectator_cannot_allocate",
         GAME,
         0.2F,
         mc -> server(
            mc,
            p -> CloverStats.train(p, Stat.BODY, 1) == TrainingRules.Result.UNAVAILABLE
               && CloverStats.requestReset(p) == StatResetRules.Result.UNAVAILABLE
               && !CloverStats.canRerollStats(p)
         )
      );
      s.command("back_to_survival", GAME, 0.1F, "gamemode survival @a");
      s.command("death_in_combat", GAME, 0.1F, "kill @a");
      s.action(
         "death_gate_and_respawn",
         DeathScreen.class,
         0.3F,
         (mc, audit) -> {
            boolean blocked = server(
               mc,
               p -> CloverStats.train(p, Stat.BODY, 1) == TrainingRules.Result.UNAVAILABLE && CloverStats.requestReset(p) == StatResetRules.Result.UNAVAILABLE
            );
            HageQa.result(audit, "death_screen_cannot_allocate", blocked, "both services gated");
            mc.player.respawn();
         }
      );
      s.check(
         "combat_and_refund_clock_survive_respawn",
         GAME,
         0.4F,
         mc -> server(
            mc,
            p -> CloverStats.recentCombat(p)
               && (Long)p.getData(CloverAttachments.STAT_COMBAT_UNTIL) >= this.combatUntil
               && (Long)p.getData(CloverAttachments.STAT_RESET_TICK) == this.acceptedTick
               && CloverStats.stats(p).trained().equals(new StatPoints(4, 0, 0))
         )
      );
      s.waitFor("combat_expires_naturally", GAME, 0.1F, 20.0F, mc -> server(mc, p -> !CloverStats.recentCombat(p)));
      s.action(
         "bounded_refund_updates",
         GAME,
         0.1F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               StatResetRules.Result accepted = CloverStats.requestReset(p);
               CloverStats.train(p, Stat.BODY, 1);
               long original = (Long)p.getData(CloverAttachments.STAT_RESET_TICK);
               StatResetRules.Result next = CloverStats.requestReset(p);
               HageQa.result(
                  audit,
                  "minimum_refund_gap_is_shared_by_paid_roll",
                  accepted == StatResetRules.Result.OK
                     && next == StatResetRules.Result.COOLDOWN
                     && !CloverStats.canRerollStats(p)
                     && (Long)p.getData(CloverAttachments.STAT_RESET_TICK) == original
                     && CloverStats.resetWaitSeconds(p, true) >= 1
                     && CloverStats.stats(p).trained().body() == 1,
                  accepted + " then " + next
               );
               return null;
            }
         )
      );
      s.action(
         "launch_waterball",
         GAME,
         0.1F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               this.projectileLaunch = CloverStats.worldClock(p);
               Vec3 at = p.position();
               CastStartPayload lock = new CastStartPayload(
                  p.getId(), "noelle_sea_dragons_waterball", p.level().getGameTime(), at, 0.0F, 0.0F, at.add(0.0, 3.0, 12.0), at.y, 1
               );
               CloverNoelleCombat.launch(p, lock);
               return null;
            }
         )
      );
      s.waitFor(
         "live_projectile_refreshes_owners_combat_window",
         GAME,
         0.1F,
         6.0F,
         mc -> server(
            mc,
            p -> (Long)p.getData(CloverAttachments.STAT_COMBAT_UNTIL)
                  >= this.projectileLaunch + 2L + (long)Math.ceil(CloverStats.table().regen().restCombatSeconds() * 20.0)
               && CloverStats.requestReset(p) == StatResetRules.Result.IN_COMBAT
         )
      );
      s.command("cleanup_points", GAME, 0.3F, "clover stats resetpoints @a");
      s.command("cleanup_heal", GAME, 0.3F, "effect give @a minecraft:instant_health 1 5 true");
      s.done(GAME, 0.8F);
   }
}
