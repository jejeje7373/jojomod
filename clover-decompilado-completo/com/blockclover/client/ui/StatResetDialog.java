package com.blockclover.client.ui;

import com.blockclover.client.stats.ClientStatReset;
import com.blockclover.client.ui.paint.StatResetPaint;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.network.ResetResultPayload;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatResetRules;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatsTable;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

final class StatResetDialog {
   private static final long HOLD_MS = 600L;
   private static final long RESULT_MS = 2400L;
   private static final long RESPONSE_MS = 6000L;
   @Nullable
   private StatResetPaint.Snapshot snapshot;
   @Nullable
   private PlayerStats previewStats;
   private StatResetPaint.Phase phase = StatResetPaint.Phase.ASK;
   @Nullable
   private StatResetDialog.Hold source;
   private long heldFrom;
   private long phaseFrom;
   private int request;
   private int returned;
   private long cooldownEndsAt;

   static StatResetPaint.Gate gate(LocalPlayer player, boolean pending) {
      if (player.isAlive() && !player.isSpectator() && !player.isRemoved()) {
         PlayerStats stats = CloverStats.stats(player);
         long now = player.level().getGameTime();
         StatResetRules.Window window = ClientStatReset.window();
         long cooldown = Math.max(0L, window.cooldownUntil() - now);
         StatResetRules.Result result = StatResetRules.check(stats, window.combatUntil() > now, cooldown);
         if (result != StatResetRules.Result.OK) {
            return new StatResetPaint.Gate(false, switch (result) {
               case NOT_ROLLED -> StatResetPaint.words("off.not_rolled");
               case NOTHING_SPENT -> StatResetPaint.words("off.nothing_spent");
               case IN_COMBAT -> StatResetPaint.words("off.in_combat", seconds(window.combatUntil() - now));
               case COOLDOWN -> StatResetPaint.words("off.cooldown", duration(seconds(cooldown)));
               default -> StatResetPaint.words("unknown");
            });
         } else if (pending) {
            return new StatResetPaint.Gate(false, StatResetPaint.words("off.pending"));
         } else {
            StatResetRules.Applied plan = StatResetRules.apply(CloverStats.table(), stats);
            long refund = Math.clamp(plan.spentBefore(), 0L, (long)plan.earned());
            return new StatResetPaint.Gate(true, StatResetPaint.words(refund == 1L ? "gives_one" : "gives", refund));
         }
      } else {
         return new StatResetPaint.Gate(false, StatResetPaint.words("off.unavailable"));
      }
   }

   private static long seconds(long ticks) {
      return (ticks + 19L) / 20L;
   }

   private static String duration(long seconds) {
      if (seconds < 120L) {
         return StatResetPaint.words("seconds", seconds);
      } else if (seconds < 7200L) {
         return StatResetPaint.words("minutes", Math.ceilDiv(seconds, 60));
      } else {
         return seconds < 172800L ? StatResetPaint.words("hours", Math.ceilDiv(seconds, 3600)) : StatResetPaint.words("days", Math.ceilDiv(seconds, 86400));
      }
   }

   boolean open() {
      return this.snapshot != null;
   }

   void show(LocalPlayer player) {
      this.snapshot = this.preview(player);
      this.phase = StatResetPaint.Phase.ASK;
      this.source = null;
      StatSheetSounds.play("page");
   }

   private StatResetPaint.Snapshot preview(LocalPlayer player) {
      PlayerStats stats = CloverStats.stats(player);
      this.previewStats = stats;
      StatsTable table = CloverStats.table();
      StatResetRules.Applied applied = StatResetRules.apply(table, stats);
      StatRules.Derived before = CloverStats.derived(player);
      StatRules.Derived after = RoadTrinkets.derive(player, StatRules.derive(table, applied.stats()));
      ArrayList<StatResetPaint.Value> rows = new ArrayList<>();

      for (Stat stat : Stat.values()) {
         String key = "blockclover.stat." + stat.id() + (CloverStats.antiMagic(player) && stat != Stat.BODY ? ".anti" : "");
         rows.add(new StatResetPaint.Value(Component.translatable(key).getString(), stats.trained().get(stat), 0L, null));
      }

      List<StatResetPaint.Value> resources = List.of(
         new StatResetPaint.Value(StatResetPaint.sheetWords("status.to_spend_row"), applied.earned() - applied.spentBefore(), applied.earned(), "xp"),
         new StatResetPaint.Value(StatResetPaint.sheetWords("attr.health"), (int)Math.round(before.health()), (int)Math.round(after.health()), "health"),
         new StatResetPaint.Value(StatResetPaint.sheetWords("attr.mana"), (int)Math.round(before.mana()), (int)Math.round(after.mana()), "mana")
      );
      return new StatResetPaint.Snapshot(
         List.copyOf(rows),
         resources,
         stats.level(),
         applied.earned(),
         Math.max(0L, applied.spentBefore() - applied.earned()),
         applied.repaired(),
         StatRules.findRace(table, stats.race()).ranked()
      );
   }

   void close() {
      this.source = null;
      this.snapshot = null;
   }

   void cancel() {
      if (this.phase != StatResetPaint.Phase.WAITING) {
         this.close();
         StatSheetSounds.play("click");
      }
   }

   void press(StatResetDialog.Hold hold, StatResetPaint.Gate gate) {
      if (this.phase == StatResetPaint.Phase.DONE) {
         this.cancel();
      } else if (this.phase == StatResetPaint.Phase.ASK && this.source == null) {
         if (gate.enabled()) {
            this.source = hold;
            this.heldFrom = Util.getMillis();
         } else {
            StatSheetSounds.play("refused");
         }
      }
   }

   void release(StatResetDialog.Hold hold) {
      if (this.source == hold) {
         this.source = null;
         StatSheetSounds.play("refused");
      }
   }

   @Nullable
   String update(LocalPlayer player, boolean focused, StatResetPaint.Gate gate) {
      if (!this.open()) {
         return null;
      } else {
         long now = Util.getMillis();
         if (this.phase == StatResetPaint.Phase.ASK && !CloverStats.stats(player).equals(this.previewStats)) {
            this.source = null;
            this.snapshot = this.preview(player);
         }

         if (this.phase == StatResetPaint.Phase.ASK && this.source != null) {
            if (focused && gate.enabled()) {
               if (now - this.heldFrom >= 600L) {
                  this.source = null;
                  this.phaseFrom = now;
                  this.phase = StatResetPaint.Phase.WAITING;
                  this.request = ClientStatReset.request();
               }
            } else {
               this.release(this.source);
            }
         } else if (this.phase == StatResetPaint.Phase.WAITING) {
            ResetResultPayload answer = ClientStatReset.last();
            if (answer != null && answer.request() == this.request) {
               if (answer.result() != StatResetRules.Result.OK) {
                  this.close();
                  if (answer.result() == StatResetRules.Result.IN_COMBAT) {
                     return StatResetPaint.words("refused.in_combat");
                  }

                  Object[] var10001 = new Object[1];
                  String var10004;
                  if (answer.result() == null) {
                     var10004 = StatResetPaint.words("unknown");
                  } else {
                     switch (answer.result()) {
                        case NOT_ROLLED:
                           var10004 = StatResetPaint.words("off.not_rolled");
                           break;
                        case NOTHING_SPENT:
                           var10004 = StatResetPaint.words("off.nothing_spent");
                           break;
                        case IN_COMBAT:
                        default:
                           var10004 = StatResetPaint.words("unknown");
                           break;
                        case COOLDOWN:
                           var10004 = StatResetPaint.words("off.cooldown", duration(answer.waitSeconds()));
                     }
                  }

                  var10001[0] = var10004;
                  return StatResetPaint.words("refused", var10001);
               }

               this.returned = answer.unspent();
               this.cooldownEndsAt = player.level().getGameTime() + 20L * answer.waitSeconds();
               StatResetPaint.Snapshot after = this.preview(player);
               ArrayList<StatResetPaint.Value> resources = new ArrayList<>();

               for (int i = 0; i < this.snapshot.resources().size(); i++) {
                  StatResetPaint.Value old = this.snapshot.resources().get(i);
                  resources.add(new StatResetPaint.Value(old.label(), old.before(), i == 0 ? this.returned : after.resources().get(i).after(), old.icon()));
               }

               this.snapshot = new StatResetPaint.Snapshot(
                  this.snapshot.trained(),
                  List.copyOf(resources),
                  after.level(),
                  this.returned,
                  this.snapshot.excess(),
                  this.snapshot.repaired(),
                  after.ranked()
               );
               this.phase = StatResetPaint.Phase.DONE;
               this.phaseFrom = now;
               StatSheetSounds.play("saved");
            } else if (now - this.phaseFrom >= 6000L) {
               this.close();
               return StatResetPaint.words("timeout");
            }
         } else if (this.phase == StatResetPaint.Phase.DONE && now - this.phaseFrom >= 2400L) {
            this.close();
         }

         return null;
      }
   }

   @Nullable
   StatResetPaint.Panel view(StatResetPaint.Gate gate, long gameTick) {
      if (this.snapshot == null) {
         return null;
      } else {
         long now = Util.getMillis();
         long cooldown = this.phase == StatResetPaint.Phase.DONE
            ? seconds(Math.max(0L, this.cooldownEndsAt - gameTick))
            : CloverServerConfig.resetCooldownSeconds();
         String nextReset = cooldown > 0L ? StatResetPaint.words("next_reset", duration(cooldown)) : "";
         return new StatResetPaint.Panel(
            this.phase,
            this.snapshot,
            this.source == null ? 0 : (int)Math.min(64L, (now - this.heldFrom) * 64L / 600L),
            this.phase == StatResetPaint.Phase.DONE ? (int)Math.min(6L, (now - this.phaseFrom) / 125L) : 0,
            this.phase == StatResetPaint.Phase.ASK && !gate.enabled() ? gate.reason() : "",
            this.returned,
            nextReset
         );
      }
   }

   static enum Hold {
      POINTER,
      KEY;
   }
}
