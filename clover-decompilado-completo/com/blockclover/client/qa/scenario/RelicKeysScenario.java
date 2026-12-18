package com.blockclover.client.qa.scenario;

import com.blockclover.client.loot.ClientLoot;
import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.reward.ScrollRewardState;
import com.blockclover.relic.reward.ScrollRewards;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.GameType;

public final class RelicKeysScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String TOME = "tome_reversal";
   private static final String SCROLL = "scroll_judgment_pillars";
   private int sentBefore;

   @Override
   public String description() {
      return "Relic keys V/C, refusal notices, switch off, reveal scroll rows, scroll arrival notice";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   private static boolean blocked() {
      return QuestHud.hasLiveToastKind("blocked");
   }

   private void tap(ClientAudit.Script s, String name, float at, boolean tome, boolean scroll) {
      s.action(name, GAME, at, (mc, audit) -> {
         this.sentBefore = RelicKeys.sent();
         if (tome) {
            ClientAudit.Script.tapKey(mc, RelicKeys.TOME);
         }

         if (scroll) {
            ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL);
         }
      });
   }

   private void server(ClientAudit.Script s, String name, float at, Function<RelicState, RelicState> next) {
      s.action(name, GAME, at, (mc, audit) -> HageQa.onServer(mc, p -> {
         RelicService.set(p, next.apply(RelicService.get(p)));
         return null;
      }));
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ANY, 0.0F, 60.0F, mc -> mc.player != null && mc.gui.screen() == null && mc.player.tickCount >= 20);
      s.action("fresh_player", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         p.getInventory().clearContent();
         RelicService.set(p, RelicState.EMPTY);
         ScrollRewards.set(p, ScrollRewardState.EMPTY);
         return null;
      }));
      s.waitFor("client_empty", GAME, 0.2F, 10.0F, mc -> RelicClientState.ownedTomes().isEmpty() && RelicClientState.equippedScroll().isEmpty());
      this.tap(s, "tap_no_relic", 0.5F, true, true);
      s.check("no_relic_sends_nothing", GAME, 2.0F, mc -> RelicKeys.sent() == this.sentBefore && !blocked());
      this.server(
         s,
         "grant_tome_equip_scroll",
         2.2F,
         st -> st.grantTome("tome_reversal").equip(Slot.TOME, "tome_reversal").equip(Slot.SCROLL, "scroll_judgment_pillars")
      );
      s.waitFor(
         "client_has_relics",
         GAME,
         2.3F,
         10.0F,
         mc -> RelicClientState.tier("tome_reversal") == 1 && "scroll_judgment_pillars".equals(RelicClientState.equippedScroll())
      );
      this.tap(s, "tap_scroll_none_held", 0.3F, false, true);
      s.waitForTicks("none_held_notice", GAME, 0.4F, 60, 10.0F, mc -> RelicKeys.sent() == this.sentBefore + 1 && blocked());
      s.capture("refused_none_held", GAME, 0.6F);
      s.waitFor("notice_gone_1", GAME, 0.7F, 12.0F, mc -> !blocked());
      s.action("tome_cooldown", GAME, 0.1F, (mc, audit) -> HageQa.onServer(mc, p -> {
         long now = p.level().getServer().overworld().getGameTime();
         RelicService.set(p, RelicService.get(p).startCooldown(Slot.TOME, now, 1200));
         return null;
      }));
      s.waitFor("client_cooling", GAME, 0.2F, 10.0F, mc -> RelicClientState.cooldownLeft(Slot.TOME) > 0L);
      this.tap(s, "tap_tome_cooldown", 0.3F, true, false);
      s.waitForTicks("cooldown_notice", GAME, 0.4F, 60, 10.0F, mc -> RelicKeys.sent() == this.sentBefore + 1 && blocked());
      s.capture("refused_cooldown", GAME, 0.6F);
      s.waitFor("notice_gone_2", GAME, 0.7F, 12.0F, mc -> !blocked());
      s.action("switch_off", GAME, 0.1F, (mc, audit) -> RelicSwitch.qaForceOff(true));
      this.tap(s, "tap_switch_off", 0.2F, true, true);
      s.check("switch_off_sends_nothing", GAME, 2.0F, mc -> RelicKeys.sent() == this.sentBefore && !blocked());
      s.action("switch_on", GAME, 2.1F, (mc, audit) -> RelicSwitch.qaForceOff(false));
      s.action(
         "stage_reveal",
         GAME,
         2.3F,
         (mc, audit) -> ClientLoot.receive(
            new LootRevealPayload(
               false,
               "skirmish",
               "",
               List.of(new LootRevealPayload.Piece("qa_relic_1", "ox_hide_cuff", "common", false)),
               List.of(new LootRevealPayload.Scroll("scroll_judgment_pillars", false))
            )
         )
      );
      s.waitFor("reveal_open", ANY, 0.0F, 10.0F, mc -> LootRevealScreen.current() != null && LootRevealScreen.current().showing());
      s.capture("reveal_scroll_rows", ANY, 0.8F);
      s.action("close_reveal", ANY, 1.0F, (mc, audit) -> mc.gui.setScreen(null));
      s.action("pending_scroll", GAME, 0.5F, (mc, audit) -> HageQa.onServer(mc, p -> {
         ScrollRewards.set(p, ScrollRewards.state(p).plusPending("scroll_judgment_pillars"));
         return null;
      }));
      s.waitForTicks("arrived_notice", GAME, 0.6F, 120, 15.0F, mc -> QuestHud.hasLiveToastKind("relic_stored"));
      s.capture("scroll_arrived", GAME, 0.5F);
      s.check("scroll_in_relics_only", GAME, 0.6F, mc -> RelicClientState.scrollCount("scroll_judgment_pillars") == 1 && mc.player.getInventory().isEmpty());
      s.done(GAME, 1.0F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      RelicSwitch.qaForceOff(false);
   }
}
