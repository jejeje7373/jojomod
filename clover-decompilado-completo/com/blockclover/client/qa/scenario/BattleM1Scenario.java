package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class BattleM1Scenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final BlockPos FEET = new BlockPos(340, -60, 340);
   private static final BlockPos BLOCK = FEET.offset(0, 1, 2);

   @Override
   public String description() {
      return "Battle mode: left click on a block is the combat M1 (fists bare or with a grimoire, a weapon's swing), never mining";
   }

   @Override
   public void build(ClientAudit.Script script) {
      int[] clear = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      script.command("flat_world", GAME, 0.2F, "execute in minecraft:overworld run tp @a 340.5 -60 340.5 0 0");
      script.waitFor("in_flat_world", GAME, 0.6F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.getX() > 300.0);
      Item book = BuiltInRegistries.ITEM
         .stream()
         .filter(i -> i instanceof CloverGrimoireItem && BuiltInRegistries.ITEM.getKey(i).getPath().contains("magna"))
         .findFirst()
         .orElseThrow();
      CloverPlayerGrimoire[] before = new CloverPlayerGrimoire[1];
      script.action("set_up_unbound_player", GAME, 0.0F, (mc, s) -> before[0] = HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire original = CloverPlayerGrimoire.of(p);
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         return original;
      }));
      this.each(script, "mine_bare", Items.AIR, false, false, true);
      this.each(script, "battle_bare", Items.AIR, true, true, false);
      this.each(script, "battle_book", book, true, true, false);
      this.each(script, "mine_book", book, false, false, true);
      this.each(script, "battle_sword", Items.IRON_SWORD, true, false, false);
      script.action("bind_magna_to_player", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
         return true;
      }));
      this.each(script, "battle_bound", Items.STONE_PICKAXE, true, true, false);
      script.action("restore_bound_books", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, before[0]);
         return true;
      }));
      script.command("restore", GAME, 0.2F, "gamemode creative @a");
      script.done(GAME, 0.5F);
   }

   private void each(ClientAudit.Script script, String name, Item hand, boolean battle, boolean fists, boolean mined) {
      script.action(name + "_setup", GAME, 0.2F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, new ItemStack(hand));
            level.setBlockAndUpdate(BLOCK, Blocks.SLIME_BLOCK.defaultBlockState());
            return p.teleportTo(level, FEET.getX() + 0.5, FEET.getY(), FEET.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
         });
         mc.player.getInventory().setSelectedSlot(0);
         mc.options.keyAttack.setDown(false);
      });
      script.action(name + "_mode", GAME, 1.2F, (mc, s) -> {
         if (BattleMode.on() != battle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      boolean[] ran = new boolean[]{false};
      script.action(name + "_click", GAME, 1.8F, (mc, s) -> {
         HageQa.result(s, name + "_mode", BattleMode.on() == battle, "battle mode " + BattleMode.on() + ", hand " + mc.player.getMainHandItem());
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      int[] n = new int[]{0};
      script.waitFor(name + "_seen", GAME, 1.85F, 3.0F, mc -> {
         ClientCombos.Run run = ClientCombos.current(mc.player.getId(), mc.level.getGameTime());
         ran[0] |= run != null && run.combo.id().equals("basic_brawl");
         ran[0] |= CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime());
         return ++n[0] >= 20;
      });
      script.action(name + "_check", GAME, 0.1F, (mc, s) -> {
         boolean gone = HageQa.onServer(mc, p -> p.level().getBlockState(BLOCK).isAir());
         HageQa.result(s, name, ran[0] == fists && gone == mined, "fists " + ran[0] + ", block gone " + gone);
      });
      if (name.equals("battle_bound")) {
         script.action(
            "grimoire_combat_keeps_pickaxe_in_slot",
            GAME,
            0.0F,
            (mc, s) -> HageQa.result(
               s,
               "pickaxe_held_native_combat",
               mc.player.getMainHandItem().is(Items.STONE_PICKAXE) && CloverMeleeCombo.bookBattle(mc.player),
               "selected " + mc.player.getMainHandItem()
            )
         );
         this.movingBookRecovery(script, CameraType.THIRD_PERSON_BACK);
         this.movingBookRecovery(script, CameraType.FIRST_PERSON);
      }

      script.action(name + "_leave", GAME, 0.2F, (mc, s) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      script.waitFor(name + "_left", GAME, 0.5F, 3.0F, mc -> !BattleMode.on());
   }

   private void movingBookRecovery(ClientAudit.Script script, CameraType camera) {
      String view = camera == CameraType.FIRST_PERSON ? "hand" : "body";
      script.waitFor(view + "_prior_book_punch_settled", GAME, 0.0F, 4.0F, mc -> !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime()));
      double[] initialX = new double[1];
      script.action(view + "_walk_and_punch_with_grimoire", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(camera);
         initialX[0] = mc.player.getX();
         mc.options.keyRight.setDown(true);
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      script.waitFor(
         view + "_draws_walking_during_punch_recovery",
         GAME,
         0.0F,
         4.0F,
         mc -> {
            long now = mc.level.getGameTime();
            MeleeComboChain.State stroke = CloverMeleeCombo.state(mc.player);
            if (stroke.active(now) && stroke.released()) {
               double stride = Math.abs(mc.player.getX() - mc.player.xo);
               CharacterRenderer.LocomotionDraws draws = CharacterRenderer.locomotionDraws();
               String clip = camera == CameraType.FIRST_PERSON ? draws.handClip() : draws.bodyClip();
               if (!(stride < 0.015) && clip != null && clip.startsWith("ue_melee_s2_walk_combat")) {
                  script.log(
                     view
                        + " resumed "
                        + clip
                        + " at tick "
                        + (now - stroke.startTick())
                        + ", "
                        + stride
                        + " blocks this recovery tick, total strafe "
                        + Math.abs(mc.player.getX() - initialX[0])
                        + " blocks"
                  );
                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      );
      script.capture("grimoire_" + view + "_moving_recovery", GAME, 0.0F);
      script.action(view + "_release_strafe", GAME, 0.0F, (mc, s) -> mc.options.keyRight.setDown(false));
   }
}
