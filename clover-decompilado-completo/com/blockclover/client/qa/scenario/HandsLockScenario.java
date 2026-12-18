package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.ClientMoveLocks;
import com.blockclover.client.ui.battle.MoveCooldownRules;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.util.List;
import java.util.Set;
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

public final class HandsLockScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 960;
   private long heldUntil;
   private long killedAt;
   private double filled = -1.0;

   @Override
   public String description() {
      return "Hands lock: die mid-lock (cast recovery, Heath busy) and cast again on respawn; a stun and a mode activation hold the bar until they end";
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
      s.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 960.5 -60 960.5");
      s.waitFor("arrive_on_flat", GAME, 0.3F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.1F, "time set noon");
      s.waitFor("no_unlock_moment", GAME, 0.2F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2x) {
               throw new IllegalStateException(var2x);
            }
         }
      });
      s.action("stage", GAME, 0.2F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            stand(p);
            return null;
         });
      });
      String bolt = "hage_three_leaf_mana_bolt";
      this.equip(s, "bolt", "hage_three_leaf");
      s.action("bolt_cast", GAME, 0.0F, (mc, a) -> this.press(mc, bolt));
      s.waitForTicks("bolt_hands_held", GAME, 0.0F, 10, 5.0F, mc -> this.manaSpent(mc) && serverHeld(mc) && ClientMoveLocks.hands() != null);
      this.dieAndRespawn(s, "bolt");
      this.equip(s, "bolt_again", "hage_three_leaf");
      s.action("bolt_cast_again", GAME, 0.0F, (mc, a) -> this.press(mc, bolt));
      s.waitForTicks("bolt_cast_taken_again", GAME, 0.0F, 10, 5.0F, this::manaSpent);
      this.equip(s, "freeze", "heath");
      s.action("freeze_cast", GAME, 0.0F, (mc, a) -> this.press(mc, "heath_ground_freeze"));
      s.waitForTicks("freeze_hands_held", GAME, 0.0F, 20, 5.0F, mc -> serverHeld(mc) && ClientMoveLocks.hands() != null);
      this.dieAndRespawn(s, "freeze");
      this.equip(s, "fang", "heath");
      s.action("fang_cast", GAME, 0.0F, (mc, a) -> this.press(mc, "heath_heavenly_ice_fang"));
      s.waitForTicks("fang_cast_taken", GAME, 0.0F, 20, 5.0F, mc -> this.casting(mc, "heath_heavenly_ice_fang"));
      this.equip(s, "stun", "hage_three_leaf");
      s.waitForTicks("stun_hands_free_first", GAME, 0.0F, 200, 20.0F, mc -> ClientMoveLocks.hands() == null);
      s.action("stun_hit", GAME, 0.0F, (mc, a) -> HageQa.result(s, "stun_taken", HageQa.onServer(mc, p -> HitStun.stun(p, 40)), "40-tick stun"));
      s.waitForTicks("stun_bar_held", GAME, 0.0F, 4, 3.0F, mc -> {
         MoveCooldownRules.Lock hands = ClientMoveLocks.hands();
         return hands != null && hands.end() == Long.MAX_VALUE && BattleMode.qaSweep(mc.player, bolt) != null;
      });
      s.action("stun_press_refused", GAME, 0.0F, (mc, a) -> this.press(mc, bolt));
      s.check("stun_server_refused", GAME, 0.25F, mc -> !this.manaSpent(mc));
      s.waitForTicks("stun_bar_freed", GAME, 0.0F, 60, 6.0F, mc -> query(mc, HitStun::canAct) && ClientMoveLocks.hands() == null);
      s.action("stun_cast_after", GAME, 0.0F, (mc, a) -> this.press(mc, bolt));
      s.waitForTicks("stun_cast_taken", GAME, 0.0F, 10, 5.0F, this::manaSpent);
      this.equip(s, "dive", "yuno");
      s.waitForTicks("dive_hands_free_first", GAME, 0.0F, 200, 20.0F, mc -> ClientMoveLocks.hands() == null);
      s.action("dive_on", GAME, 0.0F, (mc, a) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      s.waitForTicks("dive_activation_holds_bar", GAME, 0.0F, 10, 5.0F, mc -> {
         MoveCooldownRules.Lock hands = ClientMoveLocks.hands();
         return hands != null && hands.end() == Long.MAX_VALUE;
      });
      s.waitForTicks("dive_held_frees_bar", GAME, 0.0F, 120, 12.0F, mc -> ClientMoveLocks.hands() == null);
      s.action("dive_cast_page", GAME, 0.0F, (mc, a) -> this.press(mc, "yuno_wind_blades_shower"));
      s.waitForTicks("dive_cast_taken", GAME, 0.0F, 20, 5.0F, mc -> this.casting(mc, "yuno_wind_blades_shower"));
      s.action("dive_off", GAME, 0.1F, (mc, a) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      String post = "mimosa_magic_flower_guidepost";
      this.equip(s, "post", "mimosa");
      s.waitForTicks("post_hands_free_first", GAME, 0.0F, 200, 20.0F, mc -> ClientMoveLocks.hands() == null);
      s.action("post_cast", GAME, 0.0F, (mc, a) -> this.press(mc, post));
      s.waitForTicks("post_effect_lives", GAME, 0.0F, 80, 8.0F, mc -> ClientMimosaEffects.ownsLive(mc.player, post) && ClientMoveLocks.hands() == null);
      s.check("post_page_held_on_bar", GAME, 0.0F, mc -> BattleMode.qaSweep(mc.player, post) != null);
      s.action("post_press_again", GAME, 0.0F, (mc, a) -> this.press(mc, post));
      s.check("post_recast_refused", GAME, 0.25F, mc -> !this.manaSpent(mc) && ClientMimosaEffects.ownsLive(mc.player, post));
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

   private void dieAndRespawn(ClientAudit.Script s, String label) {
      s.action(label + "_die", GAME, 0.0F, (mc, a) -> {
         this.heldUntil = HageQa.onServer(mc, p -> {
            long until = handsUntil(p);
            this.killedAt = p.level().getGameTime();
            p.kill(p.level());
            return until;
         });
         a.log(label + " died with the hands held until " + (this.heldUntil == Long.MAX_VALUE ? "no end" : this.heldUntil));
      });
      boolean[] died = new boolean[]{false};
      s.waitFor(label + "_respawned", ClientAudit.AnyScreen.class, 0.0F, 10.0F, mc -> {
         if (mc.player.isDeadOrDying()) {
            died[0] = true;
            mc.player.respawn();
            return false;
         } else {
            return died[0] && mc.player.isAlive() && mc.gui.screen() == null;
         }
      });
      s.action(
         label + "_server_hands_free",
         GAME,
         0.0F,
         (mc, a) -> {
            long[] at = HageQa.onServer(mc, p -> new long[]{p.level().getGameTime(), handsUntil(p)});
            HageQa.result(
               s,
               label + "_server_hands_free",
               at[1] <= at[0] && this.heldUntil > this.killedAt,
               "now " + at[0] + ", hands until " + at[1] + ", died at " + this.killedAt + " with the hands held until " + this.heldUntil
            );
         }
      );
      s.waitForTicks(label + "_client_told_free", GAME, 0.0F, 5, 3.0F, mc -> ClientMoveLocks.hands() == null);
      s.command(label + "_clear_drops", GAME, 0.0F, "kill @e[type=item]");
   }

   private void equip(ClientAudit.Script s, String label, String book) {
      s.action(label + "_leave_battle", GAME, 0.0F, (mc, a) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.action(
         label + "_equip",
         GAME,
         0.2F,
         (mc, a) -> {
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM
               .getValue(BlockClover.id("hage_three_leaf".equals(book) ? "hage_three_leaf_grimoire" : book + "_grimoire"));
            HageQa.onServer(mc, p -> {
               stand(p);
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
      HageQa.drawBook(s, label, book);
      HageQa.putAwayReveal(s, label);
   }

   private static void stand(ServerPlayer p) {
      ServerLevel level = p.level().getServer().overworld();
      int y = level.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 960, 960) + 1;
      p.teleportTo(level, 960.5, y, 960.5, Set.of(), 0.0F, 25.0F, true);
      p.setGameMode(GameType.SURVIVAL);
      p.setHealth(p.getMaxHealth());
   }

   private static long handsUntil(ServerPlayer p) {
      return Math.max(
         Math.max(CloverCastService.readyAt(p.getUUID()), CloverHeathCombat.busyUntil(p)),
         Math.max(CloverMarsCombat.busyUntil(p), CloverLuckCombat.busyUntil(p))
      );
   }

   private static boolean serverHeld(Minecraft mc) {
      return query(mc, p -> handsUntil(p) > p.level().getGameTime());
   }

   private static boolean query(Minecraft mc, Predicate<ServerPlayer> test) {
      try {
         return HageQa.onServer(mc, test::test);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private boolean casting(Minecraft mc, String move) {
      CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
      return this.manaSpent(mc) || cast != null && move.equals(cast.moveId()) || ClientMoveLocks.group(BlockClover.id(move)) != null;
   }

   private void press(Minecraft mc, String move) throws Exception {
      this.filled = HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return CloverMana.current(p);
      });
      HageQa.castPage(mc, move);
   }

   private boolean manaSpent(Minecraft mc) {
      try {
         return HageQa.onServer(mc, p -> CloverMana.current(p) < this.filled - 1.0);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
