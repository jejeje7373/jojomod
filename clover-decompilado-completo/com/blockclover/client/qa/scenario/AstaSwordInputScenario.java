package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.registry.CloverItems;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class AstaSwordInputScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String FLANK = "asta_demon_slayer_flank_lunge";
   private static final int PLAIN_CLICKS = 3;
   private ClientAudit.Script script;
   private CloverGrimoires.Book book;
   private Vec3 arena;
   private Mob target;
   private long stanceTick;
   private long raisedTick = -1L;
   private long pressTick;
   private long lungeTick;
   private long castStart = -1L;

   @Override
   public String description() {
      return "Demon-Slayer Sword input: right-click blocks, held sprint lunge, early M1 after lunge and flank, G return";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      HageQa.allPages(s);
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      this.server(
         "draw_sword",
         p -> {
            int x = 824;
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(x >> 4, x >> 4).getHeight(Types.MOTION_BLOCKING, x, x) + 1;
            this.arena = new Vec3(x + 0.5, y, x + 0.5);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
            CloverGrimoireItem item = CloverItems.GRIMOIRES
               .stream()
               .map(entry -> (CloverGrimoireItem)entry.get())
               .filter(ix -> "asta_demon_slayer_sword".equals(ix.book().mode()))
               .findFirst()
               .orElseThrow();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            this.book = item.book();
            p.setHealth(p.getMaxHealth());
            CloverModeService.keyToggle(p);
         }
      );
      s.waitFor(
         "drawn_in_combat_stance",
         GAME,
         0.0F,
         15.0F,
         mc -> CloverUnrealSword.held(mc.player) && CloverUnrealSword.combatStance(mc.player) && mc.player.onGround()
      );
      s.action("level_aim", GAME, 0.3F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(-CloverClientConfig.cameraTilt() - 1);
         this.stanceTick = CloverUnrealSword.stance(mc.player).tick();
      });
      this.server(
         "guard_preconditions",
         p -> s.log(
            "guard probe: onGround "
               + p.onGround()
               + ", shift "
               + p.isShiftKeyDown()
               + ", strike "
               + CloverUnrealSword.start(p).strike()
               + ", combo "
               + CloverComboService.running(p)
               + ", cast "
               + CloverCastService.casting(p)
               + ", passenger "
               + p.isPassenger()
               + ", water "
               + p.isInWater()
               + ", flying "
               + p.getAbilities().flying
         )
      );
      s.action("tap_right_click", GAME, 0.0F, (mc, a) -> {
         this.pressTick = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      this.script.action("guard_after_tap", GAME, 0.1F, (mc, a) -> HageQa.onServer(mc, p -> {
         s.log("server guard after tap: " + CloverSwordGuard.state(p) + " at " + p.level().getGameTime());
         return true;
      }));
      s.waitFor("tap_raises_block", GAME, 0.0F, 2.0F, mc -> {
         CloverSwordGuard.State st = CloverSwordGuard.state(mc.player);
         if (st.mode() == CloverSwordGuard.Mode.RAISE) {
            this.raisedTick = st.tick();
         }

         return this.raisedTick >= 0L;
      });
      s.waitFor("tap_block_lowers", GAME, 0.0F, 3.0F, mc -> CloverSwordGuard.state(mc.player).mode() == CloverSwordGuard.Mode.END);
      s.check("tap_block_held_through_return_window", GAME, 0.0F, mc -> {
         long held = CloverSwordGuard.state(mc.player).tick() - this.raisedTick;
         this.check("tap raised within a tick of the press", this.raisedTick - this.pressTick <= 2L, "press " + this.pressTick + ", raise " + this.raisedTick);
         this.check("tap block lasts the return window", held == CloverSwordGuard.TAP_TICKS, held + " ticks");
         return true;
      });
      s.waitFor(
         "tap_never_stows",
         GAME,
         0.2F,
         3.0F,
         mc -> CloverSwordGuard.state(mc.player).mode() == CloverSwordGuard.Mode.NONE
            && CloverUnrealSword.combatStance(mc.player)
            && CloverUnrealSword.stance(mc.player).tick() == this.stanceTick
      );
      s.action("start_sprint", GAME, 0.0F, (mc, a) -> {
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });

      for (int i = 0; i < 3; i++) {
         String n = "plain_click_" + (i + 1);
         s.waitFor(n + "_sprinting", GAME, 0.0F, 4.0F, mc -> mc.player.isSprinting() && mc.player.onGround() && CloverUnrealSword.start(mc.player).strike() < 0);
         s.action(n, GAME, 0.0F, (mc, a) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         s.waitFor(n + "_accepted", GAME, 0.0F, 2.0F, mc -> CloverUnrealSword.start(mc.player).strike() >= 0);
         s.check(n + "_is_first_strike", GAME, 0.0F, mc -> {
            CloverUnrealSword.Start st = CloverUnrealSword.start(mc.player);
            this.check(n + " is not the lunge", st.strike() == 0 && !st.runAttack(), "strike " + st.strike());
            return true;
         });
         s.waitFor(n + "_recovered", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      }

      s.waitFor("sprinting_for_lunge", GAME, 0.0F, 4.0F, mc -> mc.player.isSprinting() && mc.player.onGround());
      s.action("hold_m1_while_sprinting", GAME, 0.0F, (mc, a) -> {
         this.pressTick = mc.level.getGameTime();
         SwordQaInput.lunge(mc);
      });
      s.waitFor("lunge_after_hold", GAME, 0.0F, 2.0F, mc -> CloverUnrealSword.start(mc.player).runAttack());
      s.action("press_m1_during_lunge", GAME, 0.0F, (mc, a) -> {
         this.lungeTick = CloverUnrealSword.start(mc.player).strikeTick();
         this.check("lunge waits for the hold", this.lungeTick - this.pressTick >= 7L, "press " + this.pressTick + ", lunge " + this.lungeTick);
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.keyAttack.setDown(false);
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("melee_after_lunge", GAME, 0.0F, 3.0F, mc -> {
         CloverUnrealSword.Start st = CloverUnrealSword.start(mc.player);
         return st.strike() == 0 && st.strikeTick() > this.lungeTick;
      });
      s.check("melee_after_lunge_at_cancel_tick", GAME, 0.0F, mc -> {
         long at = CloverUnrealSword.start(mc.player).strikeTick() - this.lungeTick;
         this.check("M1 cuts the lunge recovery", at >= 12L && at <= 14L, "first strike at lunge tick " + at + " (cancel 12, old 32)");
         return true;
      });
      s.waitFor("strike_after_lunge_recovered", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.server("cast_flank", p -> {
         p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 10.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         this.target = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         this.target.setNoAi(true);
         this.target.setPersistenceRequired();
         this.target.snapTo(this.arena.x, this.arena.y, this.arena.z + 4.4, 180.0F, 0.0F);
         p.level().addFreshEntity(this.target);
         CloverAimServer.update(p, null, p.getEyePosition());
         CloverPages.pick(p, this.book.moves().indexOf(this.book.page("asta_demon_slayer_flank_lunge")));
         boolean cast = CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, this.book);
         this.check("flank cast", cast, "target " + this.target.getId());
         if (cast) {
            this.castStart = CloverCastService.casting(p).startTick();
         }
      });
      s.waitFor("flank_travelling", GAME, 0.0F, 2.0F, mc -> this.castStart >= 0L && mc.level.getGameTime() - this.castStart >= 4L);
      s.action("press_m1_during_flank_travel", GAME, 0.0F, (mc, a) -> {
         this.pressTick = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("m1_after_flank", GAME, 0.0F, 3.0F, mc -> {
         CloverUnrealSword.Start st = CloverUnrealSword.start(mc.player);
         return st.strike() == 0 && st.strikeTick() >= this.castStart;
      });
      s.check(
         "m1_starts_at_flank_plant",
         GAME,
         0.0F,
         mc -> {
            long at = CloverUnrealSword.start(mc.player).strikeTick() - this.castStart;
            this.check(
               "flank follow-up at the plant",
               at >= 12L && at <= 13L,
               "first strike at flank tick " + at + " (press at " + (this.pressTick - this.castStart) + "; plant 12, old 27)"
            );
            return true;
         }
      );
      s.waitFor("flank_follow_up_recovered", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.server("return_sword_to_book", CloverModeService::keyToggle);
      s.waitFor("sword_returned", GAME, 0.0F, 10.0F, mc -> !CloverUnrealSword.held(mc.player));
      this.server("clear_arena", p -> {
         if (this.target != null) {
            this.target.discard();
         }
      });
      s.done(GAME, 0.1F);
   }

   private void check(String name, boolean pass, String detail) {
      HageQa.result(this.script, name, pass, detail);
   }

   private void server(String name, Consumer<ServerPlayer> action) {
      this.script.action(name, GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         action.accept(p);
         return true;
      }));
   }
}
