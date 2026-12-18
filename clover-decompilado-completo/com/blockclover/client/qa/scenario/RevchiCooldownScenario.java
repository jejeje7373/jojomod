package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

public final class RevchiCooldownScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String MOVE = "revchi_iron_chain_binding";
   private long start = -1L;
   private int total;

   @Override
   public String description() {
      return "Revchi Binding cooldown: server, client and move bar agree; recast when ready";
   }

   @Override
   public long timeoutSeconds() {
      return 120L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("setup", GAME, 0.0F, (mc, log) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("revchi"));
            CloverPages.qaOpenAll(p);
            Combat.forgetKits(p);
            p.getCooldowns().removeCooldown(BlockClover.id("revchi_iron_chain_binding"));
            CloverMana.fill(p);
            p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), Set.of(), 0.0F, 10.0F, true);
            this.total = CloverRevchiKit.cooldown(p, "revchi_iron_chain_binding");
            return null;
         });
      });
      HageQa.drawBook(s, "revchi_book", "revchi");
      s.action("cast_binding", GAME, 0.0F, (mc, log) -> HageQa.castPage(mc, "revchi_iron_chain_binding"));
      s.waitFor("cast_started", GAME, 0.0F, 3.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "revchi_iron_chain_binding".equals(cast.moveId())) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });

      for (int at : new int[]{20, 80, 140}) {
         this.sample(s, at);
      }

      s.waitFor("cooldown_ends", GAME, 0.0F, 12.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> CloverRevchiKit.cooldownLeft(p, "revchi_iron_chain_binding", 0.0F) <= 0.0F && CloverCastService.casting(p) == null);
         } catch (Exception var2) {
            throw new IllegalStateException(var2);
         }
      });
      s.action(
         "ends_on_time",
         GAME,
         0.0F,
         (mc, log) -> {
            long ended = mc.level.getGameTime() - this.start;
            HageQa.result(
               log,
               "binding_cooldown_160_ticks",
               this.total == 160 && Math.abs(ended - this.total) <= 3L,
               "kit cooldown=" + this.total + " ticks, ready after " + ended + " ticks"
            );
            HageQa.onServer(mc, p -> {
               CloverMana.fill(p);
               return null;
            });
         }
      );
      s.action("recast_binding", GAME, 0.0F, (mc, log) -> HageQa.castPage(mc, "revchi_iron_chain_binding"));
      s.waitFor("recast_started", GAME, 0.0F, 3.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return cast != null && "revchi_iron_chain_binding".equals(cast.moveId()) && cast.startTick() > this.start;
      });
      s.done(GAME, 0.2F);
   }

   private void sample(ClientAudit.Script s, int at) {
      s.waitFor("tick_" + at, GAME, 0.0F, 10.0F, mc -> mc.level.getGameTime() - this.start >= at);
      s.action(
         "agree_at_" + at,
         GAME,
         0.0F,
         (mc, log) -> {
            float client = CloverRevchiKit.cooldownLeft(mc.player, "revchi_iron_chain_binding", 0.0F);
            float server = HageQa.onServer(mc, p -> CloverRevchiKit.cooldownLeft(p, "revchi_iron_chain_binding", 0.0F));
            long age = mc.level.getGameTime() - this.start;
            float expected = 1.0F - (float)age / this.total;
            MoveBarPaint.Bar bar = BattleMode.bar();
            CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
            int page = book == null ? -1 : book.moves().indexOf(book.page("revchi_iron_chain_binding"));
            Double done = bar != null && page >= 0 ? bar.slots().get(page).done() : null;
            boolean ok = Math.abs(client - server) < 0.03F && Math.abs(server - expected) < 0.03F && done != null && Math.abs(done - (1.0F - client)) < 0.05;
            HageQa.result(
               log, "cooldown_agrees_at_" + at, ok, "age=" + age + " server=" + server + " client=" + client + " expected=" + expected + " barDone=" + done
            );
         }
      );
   }
}
