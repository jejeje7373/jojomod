package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.ClientMoveLocks;
import com.blockclover.client.ui.battle.MoveCooldownRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatPoints;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.neoforged.neoforge.common.NeoForge;

public final class MoveCooldownsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 940;
   private static volatile int lagMillis;
   private static boolean lagHooked;
   private PlayerStats savedStats;
   private static double filled = -1.0;

   @Override
   public String description() {
      return "Move bar cooldown sweep ends exactly when the server accepts the page again (plain, Control-scaled, kit busy, lagging server)";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.player.isDeadOrDying()) {
               mc.player.respawn();
            }

            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            return mc.gui.screen() == null && mc.player.isAlive();
         }
      });
      HageQa.allPages(s);
      s.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 940.5 -60 940.5");
      s.waitFor("arrive_on_flat", GAME, 0.3F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.1F, "time set noon");
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.waitFor("no_unlock_moment", GAME, 0.2F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      s.action("stage", GAME, 0.2F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.savedStats = HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            int y = p.level().getChunk(58, 58).getHeight(Types.MOTION_BLOCKING, 940, 940) + 1;
            p.teleportTo(p.level(), 940.5, y, 940.5, Set.of(), 0.0F, 25.0F, true);
            return (PlayerStats)p.getData(CloverAttachments.PLAYER_STATS);
         });
      });
      this.equip(s, "hage_three_leaf", 0);
      this.probeCycle(s, "plain", "hage_three_leaf_mana_bolt", "hage_three_leaf_mana_bolt");
      this.respawnMidCooldown(s);
      this.equip(s, "magna", 40);
      this.probeCycle(s, "magna_other_page", "magna_exploding_fireball", "magna_exploding_buckshot");
      this.probe(s, "magna_scaled_own", "magna_exploding_fireball");
      this.equip(s, "heath", 0);
      this.probeCycle(s, "heath_other_page", "heath_ground_freeze", "heath_heavenly_ice_fang");
      this.probe(s, "heath_own", "heath_ground_freeze");
      this.equip(s, "hage_three_leaf", 0);
      s.action("lag_on", GAME, 0.0F, (mc, a) -> lag(50));
      this.probeCycle(s, "plain_lagging_server", "hage_three_leaf_mana_bolt", "hage_three_leaf_mana_bolt");
      s.action("lag_off", GAME, 0.0F, (mc, a) -> lag(0));
      s.action("clean_up", GAME, 0.2F, (mc, a) -> {
         lag(0);
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            if (this.savedStats != null) {
               CloverStats.set(p, this.savedStats);
            }

            p.getInventory().clearContent();
            p.setGameMode(GameType.CREATIVE);
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.3F);
   }

   private void equip(ClientAudit.Script s, String book, int control) {
      s.action(book + "_leave_battle", GAME, 0.1F, (mc, a) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitForTicks(book + "_hands_free", GAME, 0.2F, 400, 40.0F, mc -> !BattleMode.on() && bookLock(mc) == null);
      s.action(
         book + "_equip",
         GAME,
         0.2F,
         (mc, a) -> {
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id(item(book)));
            HageQa.onServer(
               mc,
               p -> {
                  PlayerStats st = this.savedStats;
                  StatPoints t = st.trained();
                  CloverStats.set(
                     p,
                     new PlayerStats(st.race(), st.cls(), st.grimoire(), st.level(), st.xp(), new StatPoints(t.body(), t.power(), control), st.gatesCleared())
                  );
                  p.getInventory().clearContent();
                  p.getInventory().setSelectedSlot(0);
                  p.getInventory().setItem(0, new ItemStack(item));
                  CloverPages.refresh(p);
                  UnlockMarks marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
                  if (!marks.pending().isEmpty()) {
                     p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), marks.fresh(), List.of()));
                     CloverPages.refresh(p);
                  }

                  CloverMana.fill(p);
                  return null;
               }
            );
            mc.player.getInventory().setSelectedSlot(0);
            a.log("equip " + book + " control=" + control);
         }
      );
      HageQa.drawBook(s, book, book);
      HageQa.putAwayReveal(s, book);
   }

   private static String item(String book) {
      return "hage_three_leaf".equals(book) ? "hage_three_leaf_grimoire" : book + "_grimoire";
   }

   private void respawnMidCooldown(ClientAudit.Script s) {
      String bolt = "hage_three_leaf_mana_bolt";
      s.waitForTicks("respawn_ready", GAME, 0.1F, 900, 90.0F, mc -> BattleMode.qaSweep(mc.player, bolt) == null);
      s.action("respawn_cast", GAME, 0.0F, (mc, a) -> press(mc, bolt));
      s.waitForTicks("respawn_cast_taken", GAME, 0.0F, 10, 5.0F, mc -> manaSpent(mc) && bookLock(mc) != null);
      s.action("respawn_die", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.kill(p.level());
         return null;
      }));
      boolean[] died = new boolean[]{false};
      s.waitFor("respawn_back", ClientAudit.AnyScreen.class, 0.0F, 10.0F, mc -> {
         if (mc.player.isDeadOrDying()) {
            died[0] = true;
            mc.player.respawn();
            return false;
         } else {
            return died[0] && mc.player.isAlive() && mc.gui.screen() == null;
         }
      });
      s.command("respawn_clear_drops", GAME, 0.0F, "kill @e[type=item]");
      s.action(
         "respawn_locks_dropped",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(s, "respawn_locks_dropped", bookLock(mc) == null && own(bolt) == null, "book=" + bookLock(mc) + " own=" + own(bolt))
      );
      s.action("respawn_stage", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         int y = level.getChunk(58, 58).getHeight(Types.MOTION_BLOCKING, 940, 940) + 1;
         p.teleportTo(level, 940.5, y, 940.5, Set.of(), 0.0F, 25.0F, true);
         p.setGameMode(GameType.SURVIVAL);
         return null;
      }));
      this.equip(s, "hage_three_leaf", 0);
      s.waitForTicks("respawn_bar_empties", GAME, 0.0F, 900, 90.0F, mc -> {
         if (BattleMode.qaSweep(mc.player, bolt) != null) {
            return false;
         } else {
            try {
               press(mc, bolt);
               return true;
            } catch (Exception var3x) {
               throw new IllegalStateException(var3x);
            }
         }
      });
      s.waitForTicks("respawn_cast_at_bar_empty", GAME, 0.0F, 6, 5.0F, mc -> manaSpent(mc));
   }

   private void probeCycle(ClientAudit.Script s, String label, String cast, String probe) {
      s.waitForTicks(
         label + "_ready",
         GAME,
         0.1F,
         900,
         90.0F,
         mc -> MoveCooldownRules.latest(ClientMoveLocks.now(), own(cast), bookLock(mc), ClientMoveLocks.hands()) == null
            && BattleMode.qaSweep(mc.player, cast) == null
      );
      s.action(label + "_cast_" + cast, GAME, 0.0F, (mc, a) -> press(mc, cast));
      s.waitForTicks(label + "_cast_taken", GAME, 0.0F, 10, 5.0F, mc -> manaSpent(mc));
      this.probe(s, label, probe);
   }

   private void probe(ClientAudit.Script s, String label, String move) {
      long[] t = new long[]{Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE};
      boolean[] earlyRefused = new boolean[]{true};
      StringBuilder trace = new StringBuilder();
      s.waitForTicks(
         label + "_bar_empties",
         GAME,
         0.0F,
         900,
         90.0F,
         mc -> {
            long now = ClientMoveLocks.now();
            Double sweep = BattleMode.qaSweep(mc.player, move);
            if (t[0] == Long.MIN_VALUE) {
               if (sweep == null) {
                  return false;
               }

               t[0] = now;
            }

            long rel = now - t[0];
            long ownLeft = left(own(move), now);
            long bookLeft = left(bookLock(mc), now);
            long handsLeft = left(ClientMoveLocks.hands(), now);
            boolean kit = !move.startsWith("hage_");
            if (t[1] == Long.MIN_VALUE && (kit ? ownLeft : bookLeft) == 0L) {
               t[1] = rel;
            }

            trace.append(rel)
               .append(':')
               .append(sweep == null ? "-" : String.format("%.2f", sweep))
               .append('/')
               .append(ownLeft)
               .append('/')
               .append(bookLeft)
               .append('/')
               .append(handsLeft)
               .append(' ');
            long left = Math.max(ownLeft, Math.max(bookLeft, handsLeft));
            if (left == 2L && t[2] == Long.MIN_VALUE && sweep != null) {
               t[2] = rel;

               try {
                  earlyRefused[0] = !HageQa.onServer(mc, p -> {
                     CloverMana.fill(p);
                     CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(p);
                     int page = book.moves().indexOf(book.page(move));
                     p.setData(CloverAttachments.MOVE_PICKS, ((MovePicks)p.getData(CloverAttachments.MOVE_PICKS)).with(book.id(), page));
                     return CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, book);
                  });
               } catch (Exception var23) {
                  throw new IllegalStateException(var23);
               }
            }

            if (sweep != null) {
               return false;
            } else {
               try {
                  press(mc, move);
               } catch (Exception var22) {
                  throw new IllegalStateException(var22);
               }

               s.log(
                  "probe "
                     + label
                     + " move="
                     + move
                     + " barEmpty="
                     + rel
                     + " oldBarEmpty="
                     + (t[1] == Long.MIN_VALUE ? "never" : t[1])
                     + " serverAskedAt="
                     + (t[2] == Long.MIN_VALUE ? "none" : t[2])
                     + " earlyRefused="
                     + earlyRefused[0]
               );
               s.log("trace " + label + " (tick:sweep/own/book/hands left) " + trace);
               HageQa.result(
                  s, label + "_refused_2_ticks_early", t[2] != Long.MIN_VALUE && earlyRefused[0], "server asked at " + t[2] + ", bar empty at " + rel
               );
               return true;
            }
         }
      );
      s.waitForTicks(label + "_cast_at_bar_empty", GAME, 0.0F, 6, 5.0F, mc -> manaSpent(mc));
      s.action(label + "_cast_at_bar_empty_logged", GAME, 0.0F, (mc, a) -> a.log("rule " + label + "_cast_at_bar_empty PASS"));
   }

   private static MoveCooldownRules.Lock own(String move) {
      return ClientMoveLocks.group(BlockClover.id(move));
   }

   private static MoveCooldownRules.Lock bookLock(Minecraft mc) {
      return ClientMoveLocks.group(CloverItems.GRIMOIRE_COOLDOWN.get());
   }

   private static long left(MoveCooldownRules.Lock lock, long now) {
      return lock == null ? 0L : Math.min(9999L, lock.left(now));
   }

   private static void press(Minecraft mc, String move) throws Exception {
      filled = HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return CloverMana.current(p);
      });
      String edition = CloverPlayerGrimoire.equipped(mc.player).id();
      ClientAudit.Script.tapKey(mc, BattleMode.slotKey(GrimoireUnlockRules.slotOfPage(edition, HageQa.page(mc, move))));
   }

   private static boolean manaSpent(Minecraft mc) {
      try {
         return HageQa.onServer(mc, p -> CloverMana.current(p) < filled - 1.0);
      } catch (Exception var2) {
         throw new IllegalStateException(var2);
      }
   }

   private static void lag(int millis) {
      lagMillis = millis;
      if (!lagHooked) {
         lagHooked = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (lagMillis > 0) {
               try {
                  Thread.sleep(lagMillis);
               } catch (InterruptedException var2) {
                  Thread.currentThread().interrupt();
               }
            }
         });
      }
   }
}
