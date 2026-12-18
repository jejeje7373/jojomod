package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmScreen;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.hud.HudVitalsRules;
import com.blockclover.client.ui.wheel.FoodWheelScreen;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FoodCooldowns;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.network.EatFoodPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MoguroJuiceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String M3 = "prelude/m3";
   private static final String JUICE = "moguro_juice";
   private FarmBasket savedBasket = FarmBasket.EMPTY;
   private QuestSave savedQuest;
   private float savedHealth;
   private int savedFood;
   private float healthBefore;
   private boolean savedRegen = true;

   @Override
   public String description() {
      return "Moguro juice: cooked early still counts for prelude/m3 after more cooking; heal in HUD numbers; 10 s drinking cooldown";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.command("peaceful", GAME, 0.0F, "difficulty peaceful");
      script.command("noon", GAME, 0.0F, "time set noon");
      script.action(
         "stage",
         GAME,
         0.2F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               p -> {
                  this.savedBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
                  this.savedQuest = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
                  this.savedHealth = p.getHealth();
                  this.savedFood = p.getFoodData().getFoodLevel();
                  QuestQa.load(
                     p,
                     "{\"schema\":4,\"started\":true,\"month\":0,\"day\":1,\"monthStartDay\":1,\"quests\":{\"prelude/m3\":{\"status\":\"active\",\"step\":1,\"count\":0}},\"flags\":{\"prelude.m1.done\":true,\"prelude.m2.done\":true}}"
                  );
                  stage(p, List.of(new FarmBasket.Slot("moguro", 3), new FarmBasket.Slot("tato", 2), new FarmBasket.Slot("wheat", 1)));
                  return null;
               }
            );
            HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 22.0F, GameType.ADVENTURE);
         }
      );
      script.waitFor("stove_ready", GAME, 0.2F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      script.check("quest_at_tempura_step", GAME, 0.0F, mc -> "s2".equals(step(mc)));
      cook(script, "juice", "moguro_juice", List.of(new FarmBasket.Slot("tato", 2), new FarmBasket.Slot("wheat", 1), new FarmBasket.Slot("moguro_juice", 1)));
      script.action("juice_remembered", GAME, 0.2F, (mc, s) -> {
         String why = HageQa.onServer(mc, p -> step(p) + " flag=" + QuestService.state(p).flags.get("farm.cooked.moguro_juice"));
         HageQa.result(s, "juice_cooked_early_is_remembered", why.equals("s2 flag=true"), why);
      });
      cook(
         script,
         "tempura",
         "tato_tempura",
         List.of(new FarmBasket.Slot("tato", 1), new FarmBasket.Slot("moguro_juice", 1), new FarmBasket.Slot("tato_tempura", 1))
      );
      script.action("juice_counted", GAME, 0.2F, (mc, s) -> {
         String why = HageQa.onServer(mc, p -> step(p) + " flag=" + QuestService.state(p).flags.get("farm.cooked.moguro_juice"));
         HageQa.result(s, "early_juice_counts_once_its_step_comes", why.equals("s4 flag=null"), why);
      });
      cook(
         script,
         "boiled",
         "boiled_tatoes",
         List.of(new FarmBasket.Slot("moguro_juice", 1), new FarmBasket.Slot("tato_tempura", 1), new FarmBasket.Slot("boiled_tatoes", 1))
      );
      script.action("still_counted", GAME, 0.2F, (mc, s) -> {
         String why = HageQa.onServer(mc, p -> {
            QuestData.Step st = QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/m3");
            return step(p) + " missing=" + (st == null ? null : QuestRules.missing(QuestLoader.data(), QuestService.state(p), st));
         });
         HageQa.result(s, "juice_still_counted_after_more_cooking", why.equals("s4 missing=null"), why);
      });
      script.action("hurt_two_flasks", GAME, 0.3F, (mc, s) -> {
         KitchenBot.release(mc);
         HageQa.onServer(mc, p -> {
            p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(FoodCooldowns.stack("moguro_juice")));
            this.savedRegen = (Boolean)p.level().getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION);
            p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, p.level().getServer());
            p.setHealth(p.getMaxHealth() - 10.0F);
            p.getFoodData().setFoodLevel(20);
            stage(p, List.of(new FarmBasket.Slot("moguro_juice", 2)));
            return null;
         });
      });
      script.waitFor(
         "hurt_synced",
         GAME,
         0.2F,
         5.0F,
         mc -> mc.player.getHealth() <= mc.player.getMaxHealth() - 9.0F && ClientFarming.state() != null && ClientFarming.state().countOf("moguro_juice") == 2
      );
      script.action("drink_one", GAME, 0.1F, (mc, s) -> {
         this.healthBefore = HageQa.onServer(mc, p -> p.getHealth());
         ClientPacketDistributor.sendToServer(new EatFoodPayload(true, 0, "moguro_juice"), new CustomPacketPayload[0]);
      });
      script.waitFor(
         "first_flask_drunk", GAME, 0.0F, 5.0F, mc -> ClientFarming.state().countOf("moguro_juice") == 1 && ClientFarming.notice().startsWith("ate|")
      );
      script.action(
         "heal_in_hud_units",
         GAME,
         0.15F,
         (mc, s) -> {
            float now = HageQa.onServer(mc, p -> p.getHealth());
            String shown = ClientFarming.noticeText();
            String want = "Recovered 2 health. Health " + HudVitalsRules.fmt(now) + "/" + HudVitalsRules.fmt(mc.player.getMaxHealth()) + ".";
            HageQa.result(
               s,
               "heal_shown_as_the_hud_number",
               Math.abs(now - this.healthBefore - 2.0F) < 0.001 && shown.equals(want) && !shown.toLowerCase().contains("heart"),
               "'" + shown + "' want '" + want + "'"
            );
            HageQa.result(
               s,
               "cooldown_on_server_and_client",
               HageQa.onServer(mc, p -> FoodCooldowns.secondsLeft(p, "moguro_juice")) >= 9 && FoodCooldowns.secondsLeft(mc.player, "moguro_juice") >= 8,
               "server "
                  + HageQa.onServer(mc, p -> FoodCooldowns.secondsLeft(p, "moguro_juice"))
                  + " s, client "
                  + FoodCooldowns.secondsLeft(mc.player, "moguro_juice")
                  + " s"
            );
         }
      );
      script.capture("drank_notice", GAME, 0.1F);
      script.waitFor("first_motion_done", GAME, 0.0F, 4.0F, mc -> ClientFarming.motion(mc.player.getId()) == null);
      script.action(
         "drink_again_early",
         GAME,
         0.1F,
         (mc, s) -> ClientPacketDistributor.sendToServer(new EatFoodPayload(true, 0, "moguro_juice"), new CustomPacketPayload[0])
      );
      script.waitFor("early_refused_notice", GAME, 0.0F, 3.0F, mc -> ClientFarming.notice().startsWith("cooldown|"));
      script.action(
         "early_refused_checks",
         GAME,
         0.1F,
         (mc, s) -> {
            String server = HageQa.onServer(mc, p -> ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).countOf("moguro_juice") + " " + p.getHealth());
            String shown = ClientFarming.noticeText();
            HageQa.result(
               s,
               "second_flask_blocked_with_notice",
               server.equals("1 " + (this.healthBefore + 2.0F)) && shown.matches("Too soon for another\\. Ready again in \\d+ s\\."),
               "basket+health " + server + ", notice '" + shown + "'"
            );
         }
      );
      script.capture("blocked_notice", GAME, 0.1F);
      script.action("open_basket", GAME, 0.1F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverFarming.openBasket(p);
         return null;
      }));
      script.capture("basket_cooldown", FarmScreen.class, 0.4F);
      script.action("close_basket", ANY, 0.1F, (mc, s) -> mc.gui.setScreen(null));
      script.action("open_wheel", GAME, 0.2F, (mc, s) -> ClientAudit.Script.keyEvent(mc, 82, true));
      script.waitFor("wheel_open", FoodWheelScreen.class, 0.0F, 3.0F, mc -> mc.gui.screen() instanceof FoodWheelScreen w && w.entries().size() == 1);
      script.action("light_flask", FoodWheelScreen.class, 0.1F, (mc, s) -> mc.gui.screen().keyPressed(new KeyEvent(262, 0, 0)));
      script.capture("wheel_cooldown", FoodWheelScreen.class, 0.3F);
      script.action("close_wheel", ANY, 0.1F, (mc, s) -> {
         mc.gui.setScreen(null);
         ClientAudit.Script.keyEvent(mc, 82, false);
      });
      script.command("held_flask", GAME, 0.1F, "item replace entity @a hotbar.4 with blockclover:moguro_juice");
      script.action("select_flask", GAME, 0.2F, (mc, s) -> {
         mc.player.getInventory().setSelectedSlot(4);
         ClientFarming.say(mc.level, "");
      });
      script.action("use_held_flask", GAME, 0.2F, (mc, s) -> KeyMapping.click(mc.options.keyUse.getKey()));
      script.action(
         "held_flask_checks",
         GAME,
         0.3F,
         (mc, s) -> {
            String server = HageQa.onServer(mc, p -> p.getInventory().getItem(4).getCount() + " " + p.isUsingItem() + " " + p.getHealth());
            boolean sweep = mc.player.getCooldowns().getCooldownPercent(mc.player.getInventory().getItem(4), 0.0F) > 0.0F;
            HageQa.result(
               s,
               "held_flask_blocked_with_notice",
               server.equals("1 false " + (this.healthBefore + 2.0F)) && sweep && ClientFarming.notice().startsWith("cooldown|"),
               "slot/using/health " + server + ", sweep " + sweep + ", notice '" + ClientFarming.noticeText() + "'"
            );
         }
      );
      script.capture("held_flask_cooldown", GAME, 0.1F);
      script.waitFor("cooldown_over", GAME, 0.0F, 12.0F, mc -> FoodCooldowns.secondsLeft(mc.player, "moguro_juice") == 0);
      script.action(
         "server_cooldown_over",
         GAME,
         0.1F,
         (mc, s) -> HageQa.result(
            s, "server_cooldown_over", HageQa.onServer(mc, p -> FoodCooldowns.secondsLeft(p, "moguro_juice")) == 0, "server still cooling"
         )
      );
      script.action(
         "drink_after", GAME, 0.1F, (mc, s) -> ClientPacketDistributor.sendToServer(new EatFoodPayload(true, 0, "moguro_juice"), new CustomPacketPayload[0])
      );
      script.waitFor(
         "second_flask_drunk", GAME, 0.0F, 5.0F, mc -> ClientFarming.state().countOf("moguro_juice") == 0 && ClientFarming.notice().startsWith("ate|")
      );
      script.action("second_flask_checks", GAME, 0.2F, (mc, s) -> {
         float now = HageQa.onServer(mc, p -> p.getHealth());
         HageQa.result(s, "flask_allowed_after_cooldown", Math.abs(now - this.healthBefore - 4.0F) < 0.001, "health " + this.healthBefore + " -> " + now);
      });
      script.action("restore", GAME, 0.3F, (mc, s) -> {
         mc.player.getInventory().setSelectedSlot(0);
         HageQa.onServer(mc, p -> {
            p.getInventory().setItem(4, ItemStack.EMPTY);
            p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(FoodCooldowns.stack("moguro_juice")));
            p.level().getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, this.savedRegen, p.level().getServer());
            p.setHealth(this.savedHealth);
            p.getFoodData().setFoodLevel(this.savedFood);
            stage(p, this.savedBasket.slots());
            p.setData(CloverQuests.QUEST_SAVE, this.savedQuest);
            QuestQa.load(p, null);
            return null;
         });
      });
   }

   private static void cook(ClientAudit.Script script, String tag, String dish, List<FarmBasket.Slot> after) {
      KitchenBot bot = new KitchenBot();
      script.waitFor("cook_" + tag, GAME, 0.2F, 70.0F, mc -> {
         bot.tick(mc, dish);
         return KitchenCooks.own() == null && ClientFarming.state() != null && ClientFarming.state().slots().equals(after);
      });
   }

   private static void stage(ServerPlayer p, List<FarmBasket.Slot> slots) {
      p.setData(CloverAttachments.FARM_BASKET, new FarmBasket(1, slots, 0));
      PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
   }

   private static String step(Minecraft mc) {
      try {
         return HageQa.onServer(mc, MoguroJuiceScenario::step);
      } catch (Exception var2) {
         return "error " + var2;
      }
   }

   private static String step(ServerPlayer p) {
      QuestData.Step st = QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/m3");
      return st == null ? "none" : st.id;
   }
}
