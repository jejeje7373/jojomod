package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.ClientMoveLocks;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class DodgeManaScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1000;
   @Nullable
   private CloverDodgePayload last;
   private double before;
   private double cost;

   @Override
   public String description() {
      return "Dodge costs mana: drains its cost, refused (charm dim) with too little, taken again once refilled (Heath, Mars, Luck)";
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
      s.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 1000.5 -60 1000.5");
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

      for (String book : List.of("heath", "mars", "luck")) {
         this.kit(s, book);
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

   private void kit(ClientAudit.Script s, String book) {
      this.equip(s, book);
      ready(s, book + "_ready_full");
      s.action(book + "_dodge_full", GAME, 0.0F, (mc, a) -> {
         double[] at = server(mc, p -> {
            CloverMana.fill(p);
            return new double[]{CloverMana.current(p), CloverMana.dodgeCost(p)};
         });
         this.before = at[0];
         this.cost = at[1];
         this.last = ClientDodge.accepted(mc.player);
         dodgeKey(mc);
      });
      s.waitForTicks(book + "_taken", GAME, 0.0F, 10, 5.0F, mc -> ClientDodge.accepted(mc.player) != this.last);
      s.action(
         book + "_paid",
         GAME,
         0.1F,
         (mc, a) -> {
            double now = server(mc, CloverMana::current);
            HageQa.result(
               s,
               book + "_dodge_paid",
               this.cost > 0.0 && Math.abs(this.before - this.cost - now) < 0.6,
               String.format(Locale.ROOT, "mana %.2f -> %.2f, cost %.2f", this.before, now, this.cost)
            );
         }
      );
      ready(s, book + "_ready_low");
      s.action(book + "_drain_below_cost", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMana.set(p, Math.max(0.5, CloverMana.dodgeCost(p) - 1.0));
         return null;
      }));
      s.waitForTicks(book + "_charm_dims", GAME, 0.0F, 6, 3.0F, mc -> {
         MoveBarPaint.Dodge charm = BattleMode.qaDodge();
         return charm != null && charm.held();
      });
      s.action(book + "_dodge_low", GAME, 0.0F, (mc, a) -> {
         this.before = server(mc, CloverMana::current);
         this.last = ClientDodge.accepted(mc.player);
         dodgeKey(mc);
      });
      s.action(
         book + "_refused",
         GAME,
         0.5F,
         (mc, a) -> {
            double now = server(mc, CloverMana::current);
            boolean unspent = server(mc, p -> readyAt(book, p) <= p.level().getGameTime());
            HageQa.result(
               s,
               book + "_dodge_refused",
               ClientDodge.accepted(mc.player) == this.last && now >= this.before - 1.0E-6 && unspent,
               String.format(Locale.ROOT, "no dodge, mana %.2f -> %.2f, recharge unspent %b", this.before, now, unspent)
            );
         }
      );
      s.action(book + "_refill", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return null;
      }));
      s.waitForTicks(book + "_charm_lights", GAME, 0.0F, 6, 3.0F, mc -> {
         MoveBarPaint.Dodge charm = BattleMode.qaDodge();
         return charm != null && !charm.held();
      });
      s.action(book + "_dodge_again", GAME, 0.0F, (mc, a) -> {
         this.last = ClientDodge.accepted(mc.player);
         dodgeKey(mc);
      });
      s.waitForTicks(book + "_taken_again", GAME, 0.0F, 10, 5.0F, mc -> ClientDodge.accepted(mc.player) != this.last);
   }

   private static void ready(ClientAudit.Script s, String label) {
      s.waitForTicks(label, GAME, 0.2F, 200, 20.0F, mc -> mc.player.onGround() && ClientMoveLocks.dodge() == null && !ClientMoveLocks.dodgeHeld());
   }

   private static void dodgeKey(Minecraft mc) throws Exception {
      int key = ClientMarsDefense.DODGE.getKey().getValue();
      press(mc, key, true);
      press(mc, key, false);
   }

   private static void press(Minecraft mc, int key, boolean down) throws Exception {
      Method keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
      keyPress.setAccessible(true);
      int modifiers = key == 342 && down ? 4 : 0;
      keyPress.invoke(mc.keyboardHandler, mc.getWindow().handle(), down ? 1 : 0, new KeyEvent(key, GLFW.glfwGetKeyScancode(key), modifiers));
   }

   private void equip(ClientAudit.Script s, String book) {
      s.action(book + "_leave_battle", GAME, 0.0F, (mc, a) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.action(book + "_equip", GAME, 0.2F, (mc, a) -> {
         CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id(book + "_grimoire"));
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(62, 62).getHeight(Types.MOTION_BLOCKING, 1000, 1000) + 1;
            p.teleportTo(level, 1000.5, y, 1000.5, Set.of(), 0.0F, 25.0F, true);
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
      });
      HageQa.drawBook(s, book, book);
      HageQa.putAwayReveal(s, book);
   }

   private static long readyAt(String book, ServerPlayer p) {
      return switch (book) {
         case "heath" -> CloverHeathCombat.dodgeReadyAt(p);
         case "luck" -> CloverLuckCombat.dodgeReadyAt(p);
         default -> CloverMarsCombat.dodgeReadyAt(p);
      };
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
