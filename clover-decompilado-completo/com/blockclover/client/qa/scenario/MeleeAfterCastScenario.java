package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;

public final class MeleeAfterCastScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 980;
   private static final List<String[]> CASES = List.of(
      new String[]{"hage_three_leaf", "hage_three_leaf_mana_bolt"},
      new String[]{"magna", "magna_exploding_fireball"},
      new String[]{"yuno", "yuno_towering_tornado"},
      new String[]{"luck", "luck_thunderclap_crumbling_orb"},
      new String[]{"noelle", "noelle_sea_dragons_waterball"},
      new String[]{"mimosa", "mimosa_flower_of_truth"},
      new String[]{"sekke", "sekke_mana_blast"},
      new String[]{"lotus", "lotus_smoke_garden"},
      new String[]{"heath", "heath_heavenly_ice_fang"},
      new String[]{"mars", "mars_harpe"}
   );
   private long castStart;
   private long oldEnd;
   private long firstStep;
   private long firstSend;
   private long gateOpen;
   private double mana;

   @Override
   public String description() {
      return "Cast to first punch per player book: the first fist step starts when the cast's committed frames end";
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
      s.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 980.5 -60 980.5");
      s.waitFor("arrive_on_flat", GAME, 0.3F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.1F, "time set noon");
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
      s.action("stage", GAME, 0.2F, (mc, a) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));

      for (String[] c : CASES) {
         this.kit(s, c[0], c[1]);
      }

      s.action("clean_up", GAME, 0.2F, (mc, a) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.setGameMode(GameType.CREATIVE);
            CloverMana.fill(p);
            return null;
         });
      });
      s.done(GAME, 0.3F);
   }

   private void kit(ClientAudit.Script s, String book, String page) {
      this.equip(s, book);
      s.waitForTicks(
         book + "_hands_free",
         GAME,
         0.0F,
         300,
         30.0F,
         mc -> query(
               mc,
               p -> CloverMeleeCombo.canUseFistCombo(p)
                  && CloverCastService.casting(p) == null
                  && CloverCastService.readyAt(p.getUUID()) <= p.level().getGameTime()
            )
            && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
      );
      s.action(book + "_cast", GAME, 0.0F, (mc, a) -> {
         this.firstStep = this.gateOpen = this.firstSend = Long.MIN_VALUE;
         this.mana = HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return CloverMana.current(p);
         });
         HageQa.castPage(mc, page);
      });
      s.waitForTicks(
         book + "_cast_taken",
         GAME,
         0.0F,
         20,
         5.0F,
         mc -> {
            long[] at = server(
               mc,
               p -> {
                  CloverCastService.Running cast = CloverCastService.casting(p);
                  boolean taken = cast != null
                     || CloverMana.current(p) < this.mana - 1.0
                     || CloverHeathCombat.busy(p)
                     || CloverMarsCombat.busy(p)
                     || CloverLuckCombat.busy(p);
                  return taken ? new long[]{p.level().getGameTime(), cast == null ? Long.MIN_VALUE : cast.endTick()} : null;
               }
            );
            if (at == null) {
               return false;
            } else {
               this.castStart = at[0];
               this.oldEnd = at[1];
               return true;
            }
         }
      );
      s.action(book + "_watch_sends", GAME, 0.0F, (mc, a) -> ClientCombos.observeMeleeInput((physical, aim) -> {
         if (this.firstSend == Long.MIN_VALUE) {
            this.firstSend = mc.level.getGameTime();
         }
      }));
      s.waitForTicks(book + "_first_punch", GAME, 0.0F, 240, 24.0F, mc -> {
         KeyMapping.click(mc.options.keyAttack.getKey());
         long[] at = server(mc, p -> {
            MeleeComboChain.State state = CloverMeleeCombo.state(p);
            boolean started = state.step() >= 0 && state.startTick() >= this.castStart;
            return new long[]{p.level().getGameTime(), started ? 1L : 0L, started ? state.startTick() : 0L, CloverMeleeCombo.canUseFistCombo(p) ? 1L : 0L};
         });
         if (this.gateOpen == Long.MIN_VALUE && (at[3] == 1L || at[1] == 1L)) {
            this.gateOpen = at[1] == 1L ? Math.min(at[0], at[2]) : at[0];
         }

         if (at[1] == 0L) {
            return false;
         } else {
            this.firstStep = at[2];
            return true;
         }
      });
      s.action(
         book + "_timing",
         GAME,
         0.0F,
         (mc, a) -> {
            ClientCombos.observeMeleeInput(null);
            long punch = this.firstStep - this.castStart;
            long gate = this.gateOpen - this.castStart;
            long send = this.firstSend - this.castStart;
            String old = this.oldEnd == Long.MIN_VALUE ? "kit busy window" : String.valueOf(this.oldEnd - this.castStart);
            boolean ok = this.firstStep != Long.MIN_VALUE
               && this.gateOpen != Long.MIN_VALUE
               && this.firstStep >= this.gateOpen
               && this.firstStep <= this.gateOpen + 2L;
            HageQa.result(
               s,
               book + "_cast_to_punch",
               ok,
               String.format(
                  Locale.ROOT,
                  "%s: M1 gate opened %d ticks after the cast, first punch %d, aimed strike packet at %s (old cast-service gate %s)",
                  page,
                  gate,
                  punch,
                  this.firstSend == Long.MIN_VALUE ? "none (plain swing)" : String.valueOf(send),
                  old
               )
            );
         }
      );
      s.waitForTicks(book + "_punch_done", GAME, 0.0F, 120, 12.0F, mc -> !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime()));
   }

   private void equip(ClientAudit.Script s, String book) {
      s.action(book + "_leave_battle", GAME, 0.0F, (mc, a) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.action(
         book + "_equip",
         GAME,
         0.2F,
         (mc, a) -> {
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM
               .getValue(BlockClover.id("hage_three_leaf".equals(book) ? "hage_three_leaf_grimoire" : book + "_grimoire"));
            HageQa.onServer(mc, p -> {
               ServerLevel level = p.level().getServer().overworld();
               int y = level.getChunk(61, 61).getHeight(Types.MOTION_BLOCKING, 980, 980) + 1;
               p.teleportTo(level, 980.5, y, 980.5, Set.of(), 0.0F, 25.0F, true);
               p.setGameMode(GameType.SURVIVAL);
               p.setHealth(p.getMaxHealth());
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
            });
            mc.player.getInventory().setSelectedSlot(0);
         }
      );
      HageQa.drawBook(s, book, book);
      HageQa.putAwayReveal(s, book);
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static boolean query(Minecraft mc, Predicate<ServerPlayer> test) {
      try {
         return HageQa.onServer(mc, test::test);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
