package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.wheel.FoodWheelScreen;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FoodWheelRules;
import com.blockclover.network.EatFoodPayload;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.registry.CloverAttachments;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class FoodWheelScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> W = FoodWheelScreen.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String Q = "blockclover.quest.";
   private static final List<String> BASKET = List.of("tato", "boiled_tatoes", "boiled_tatoes", "moguro_juice", "tato_tempura");
   private static final String[] MORE = new String[]{
      "apple", "carrot", "cooked_beef", "cookie", "melon_slice", "baked_potato", "cooked_chicken", "pumpkin_pie", "dried_kelp"
   };
   private int savedWidth;
   private int savedHeight;
   private int savedGuiScale;
   private FarmBasket savedBasket = FarmBasket.EMPTY;
   private long pickedAt;
   private double walkedFrom;
   private boolean actionBarSeen;
   private Path saveFile;
   private byte[] autosave;

   @Override
   public String description() {
      return "The food wheel on R: hold and tap, basket and inventory foods, pages, shading, movement, death, forged requests";
   }

   @Override
   public long timeoutSeconds() {
      return 540L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("clear", GAME, 0.7F, "clear @a");
      script.action("setup", GAME, 0.8F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         this.savedGuiScale = (Integer)mc.options.guiScale().get();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         mc.player.getInventory().setSelectedSlot(0);
         this.savedBasket = HageQa.onServer(mc, p -> (FarmBasket)p.getData(CloverAttachments.FARM_BASKET));
         stage(mc, List.of(), 10, 20.0F);
      });
      script.waitFor("window_1080", GAME, 0.9F, 5.0F, mc -> mc.getWindow().getWidth() == 1920 && basket(mc).isEmpty());
      tap(script, "empty");
      script.check("empty_tap_says_so", GAME, 0.4F, mc -> ClientFarming.notice().equals("wheel_none"));
      this.open(script, "empty", 0);
      script.capture("empty_1080", W, 0.5F);
      script.key("empty_r_closes", W, 0.7F, 82);
      script.command("sword", GAME, 0.3F, "item replace entity @a hotbar.0 with minecraft:iron_sword");
      script.command("bread", GAME, 0.3F, "item replace entity @a hotbar.2 with minecraft:bread 5");
      script.command("apples", GAME, 0.3F, "item replace entity @a hotbar.5 with minecraft:golden_apple 2");
      script.command("stew", GAME, 0.3F, "item replace entity @a inventory.11 with minecraft:mushroom_stew");
      script.action("basket", GAME, 0.4F, (mc, s) -> stage(mc, BASKET, 10, 20.0F));
      script.waitFor(
         "foods_synced",
         GAME,
         0.5F,
         5.0F,
         mc -> basket(mc).equals(BASKET) && mc.player.getInventory().getItem(20).is(Items.MUSHROOM_STEW) && mc.player.getFoodData().getFoodLevel() <= 12
      );
      this.open(script, "tap", 6);
      script.check(
         "tap_order",
         W,
         0.2F,
         mc -> ids(mc).equals(List.of("boiled_tatoes", "moguro_juice", "tato_tempura", "minecraft:bread", "minecraft:golden_apple", "minecraft:mushroom_stew"))
            && wheel(mc).entries().get(0).count() == 2
            && wheel(mc).selected() == -1
      );
      script.capture("tap_idle_1080", W, 0.5F);
      script.action("point_dish", W, 0.6F, (mc, s) -> point(mc, 0));
      script.check("pointer_lights_dish", W, 0.7F, mc -> wheel(mc).selected() == 0);
      script.capture("lit_dish_1080", W, 1.0F);
      script.action("arrows", W, 1.1F, (mc, s) -> {
         wheel(mc).keyPressed(new KeyEvent(262, 0, 0));
         wheel(mc).keyPressed(new KeyEvent(262, 0, 0));
         wheel(mc).keyPressed(new KeyEvent(263, 0, 0));
      });
      script.check("arrows_rotate", W, 1.2F, mc -> wheel(mc).selected() == 1);
      script.capture("lit_flask_full_health_1080", W, 1.5F);
      script.action("wheel_rotates_one_page", W, 1.6F, (mc, s) -> wheel(mc).mouseScrolled(0.0, 0.0, 0.0, 1.0));
      script.check("wheel_rotated", W, 1.7F, mc -> wheel(mc).selected() == 0 && wheel(mc).page() == 0);
      script.action("damage_while_open", W, 1.8F, (mc, s) -> ClientAudit.Script.runCommand(mc, "execute as @a run damage @s 4"));
      script.check("damage_keeps_it_open", W, 2.1F, mc -> mc.player.getHealth() < mc.player.getMaxHealth());
      script.action("click_dish", W, 2.5F, (mc, s) -> click(mc, 0, 0));
      script.waitFor("dish_eaten", GAME, 0.1F, 5.0F, mc -> count(basket(mc), "boiled_tatoes") == 1 && consuming(mc, "boiled_tatoes"));
      script.action("bread_beside_the_dish", GAME, 0.1F, (mc, s) -> send(false, 2, "minecraft:bread"));
      script.capture("eating_dish", GAME, 0.4F);
      script.check("no_bread_beside_the_dish", GAME, 0.45F, mc -> !mc.player.isUsingItem() && consuming(mc, "boiled_tatoes"));
      script.check("dish_fed", GAME, 0.5F, mc -> server(mc, p -> p.getFoodData().getFoodLevel() >= 14));
      script.waitFor("dish_done", GAME, 0.6F, 5.0F, mc -> ClientFarming.motion(mc.player.getId()) == null);
      hungry(script, "bread");
      this.open(script, "keys", 6);
      script.action("key_4_bread", W, 0.3F, (mc, s) -> {
         this.pickedAt = mc.level.getGameTime();
         ClientAudit.Script.press(mc, 52);
      });
      script.waitFor(
         "bread_in_hand",
         GAME,
         0.0F,
         4.0F,
         mc -> mc.player.isUsingItem()
            && mc.player.getUseItem().is(Items.BREAD)
            && mc.player.getOffhandItem().is(Items.BREAD)
            && mc.player.getMainHandItem().is(Items.IRON_SWORD)
            && mc.player.getInventory().getItem(2).isEmpty()
      );
      script.action("dish_beside_the_bread", GAME, 0.2F, (mc, s) -> ClientFarming.send("eat", "boiled_tatoes", 1));
      script.capture("eating_bread", GAME, 0.6F);
      script.check(
         "no_dish_beside_the_bread",
         GAME,
         0.65F,
         mc -> mc.player.isUsingItem() && server(mc, p -> count(((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).portions(), "boiled_tatoes") == 1)
      );
      script.waitFor(
         "bread_eaten",
         GAME,
         0.7F,
         6.0F,
         mc -> !mc.player.isUsingItem()
            && mc.player.getOffhandItem().isEmpty()
            && mc.player.getInventory().getItem(0).is(Items.IRON_SWORD)
            && mc.player.getInventory().getItem(2).is(Items.BREAD)
            && mc.player.getInventory().getItem(2).getCount() == 4
      );
      script.check(
         "bread_took_vanillas_time",
         GAME,
         0.0F,
         mc -> mc.level.getGameTime() - this.pickedAt >= 31L
            && !mc.options.keyUse.isDown()
            && server(mc, p -> p.getFoodData().getFoodLevel() >= 15 && has(p, Items.BREAD) == 4 && has(p, Items.IRON_SWORD) == 1)
      );
      hungry(script, "stew");
      this.open(script, "stew", 6);
      script.action("click_stew", W, 0.3F, (mc, s) -> click(mc, 5, 0));
      script.waitFor("stew_in_hand", GAME, 0.0F, 4.0F, mc -> mc.player.isUsingItem() && mc.player.getUseItem().is(Items.MUSHROOM_STEW));
      script.waitFor(
         "stew_eaten",
         GAME,
         0.5F,
         6.0F,
         mc -> !mc.player.isUsingItem() && mc.player.getOffhandItem().isEmpty() && mc.player.getInventory().getItem(20).is(Items.BOWL)
      );
      script.check(
         "bowl_left_no_dupe",
         GAME,
         0.2F,
         mc -> server(mc, p -> has(p, Items.MUSHROOM_STEW) == 0 && has(p, Items.BOWL) == 1 && has(p, Items.IRON_SWORD) == 1 && has(p, Items.BREAD) == 4)
      );
      script.action("full", GAME, 0.5F, (mc, s) -> stage(mc, null, 20, 20.0F));
      script.waitFor("full_synced", GAME, 0.6F, 5.0F, mc -> mc.player.getFoodData().getFoodLevel() == 20 && mc.player.getHealth() >= 20.0F);
      this.open(script, "full", 5);
      script.check(
         "full_blocks",
         W,
         0.2F,
         mc -> block(mc, "tato_tempura") == FoodWheelRules.Block.FULL
            && block(mc, "moguro_juice") == FoodWheelRules.Block.RECOVERED
            && block(mc, "minecraft:bread") == FoodWheelRules.Block.FULL
            && block(mc, "minecraft:golden_apple") == FoodWheelRules.Block.NONE
      );
      script.action("point_bread_full", W, 0.3F, (mc, s) -> point(mc, 3));
      script.capture("full_hunger_1080", W, 0.7F);
      script.key("pick_shaded_bread", W, 0.8F, 52);
      script.waitFor("bread_refused_full", GAME, 0.1F, 4.0F, mc -> ClientFarming.state().notice().equals("wheel_full"));
      script.check("bread_not_eaten", GAME, 0.8F, mc -> !mc.player.isUsingItem() && server(mc, p -> has(p, Items.BREAD) == 4));
      this.open(script, "own_use", 5);
      script.key("pick_bread_then_own_use", W, 0.3F, 52);
      script.action("own_apple_begins", GAME, 0.05F, (mc, s) -> {
         mc.player.getInventory().setSelectedSlot(5);
         mc.options.keyUse.setDown(true);
      });
      script.check("own_apple_in_use", GAME, 0.25F, mc -> mc.player.isUsingItem() && mc.player.getUseItem().is(Items.GOLDEN_APPLE));
      script.action("own_apple_let_go", GAME, 0.3F, (mc, s) -> mc.options.keyUse.setDown(false));
      script.check(
         "own_use_cancelled",
         GAME,
         0.5F,
         mc -> !mc.player.isUsingItem() && !mc.options.keyUse.isDown() && server(mc, p -> !p.isUsingItem() && has(p, Items.GOLDEN_APPLE) == 2)
      );
      script.action("sword_in_hand", GAME, 1.5F, (mc, s) -> mc.player.getInventory().setSelectedSlot(0));
      this.open(script, "talk", 5);
      script.action(
         "talk_begins",
         W,
         0.3F,
         (mc, s) -> {
            QuestUiQa.hold(true);
            QuestUiQa.dialogue(
               new QuestDialoguePayload(
                  9001,
                  "lily",
                  mc.player.getId(),
                  "lily",
                  "blockclover.quest.npc.lily",
                  "blockclover.quest.dlg.m1_lily.n1",
                  List.of(
                     new QuestDialoguePayload.Reply(0, "blockclover.quest.ui.continue"), new QuestDialoguePayload.Reply(1, "blockclover.quest.ui.farewell")
                  )
               )
            );
         }
      );
      script.check("talk_closes_the_wheel", GAME, 0.0F, mc -> QuestUiQa.talking());
      script.action("r_while_talking", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, 82));
      script.action("reply_key", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 49));
      script.check("reply_taken", GAME, 0.4F, mc -> QuestUiQa.talking() && QuestUiQa.answered());
      script.action("talk_ends", GAME, 0.5F, (mc, s) -> {
         QuestUiQa.endDialogue();
         QuestUiQa.hold(false);
      });
      script.command("shield", GAME, 0.2F, "item replace entity @a weapon.offhand with minecraft:shield");
      script.waitFor("shield_synced", GAME, 0.3F, 5.0F, mc -> mc.player.getOffhandItem().is(Items.SHIELD));
      this.open(script, "apple", 5);
      script.action("point_apple", W, 0.3F, (mc, s) -> point(mc, 4));
      script.capture("lit_golden_apple_1080", W, 0.7F);
      script.key("key_5_apple", W, 0.8F, 53);
      script.waitFor(
         "apple_in_hand",
         GAME,
         0.0F,
         4.0F,
         mc -> mc.player.isUsingItem()
            && mc.player.getUseItem().is(Items.GOLDEN_APPLE)
            && mc.player.getMainHandItem().is(Items.GOLDEN_APPLE)
            && mc.player.getInventory().getItem(5).is(Items.IRON_SWORD)
      );
      script.waitFor(
         "apple_eaten",
         GAME,
         0.5F,
         6.0F,
         mc -> !mc.player.isUsingItem()
            && mc.player.getInventory().getItem(5).getCount() == 1
            && mc.player.getInventory().getItem(0).is(Items.IRON_SWORD)
            && mc.player.getOffhandItem().is(Items.SHIELD)
      );
      script.check("apple_effects", GAME, 0.2F, mc -> server(mc, p -> p.hasEffect(MobEffects.REGENERATION) && p.hasEffect(MobEffects.ABSORPTION)));
      script.command("clear_effects", GAME, 0.3F, "effect clear @a");
      script.command("no_shield", GAME, 0.3F, "item replace entity @a weapon.offhand with minecraft:air");
      script.action("hurt", GAME, 0.5F, (mc, s) -> stage(mc, null, 20, 9.0F));
      script.waitFor("hurt_synced", GAME, 0.6F, 5.0F, mc -> mc.player.getHealth() < 14.0F);
      this.open(script, "flask", 5);
      script.check("flask_open_when_hurt", W, 0.2F, mc -> block(mc, "moguro_juice") == FoodWheelRules.Block.NONE);
      script.action("point_flask", W, 0.3F, (mc, s) -> point(mc, 1));
      script.capture("lit_flask_hurt_1080", W, 0.7F);
      script.key("key_2_flask", W, 0.8F, 50);
      script.waitFor("flask_drunk", GAME, 0.0F, 5.0F, mc -> count(basket(mc), "moguro_juice") == 0 && consuming(mc, "moguro_juice"));
      script.waitFor("flask_done", GAME, 0.5F, 5.0F, mc -> ClientFarming.motion(mc.player.getId()) == null);
      hungry(script, "hold");
      script.action("hold_open", GAME, 0.3F, (mc, s) -> r(mc, true));
      script.check("held", W, 0.1F, mc -> ids(mc).size() == 4);
      script.action("hold_point", W, 0.3F, (mc, s) -> point(mc, 1));
      script.capture("hold_lit_1080", W, 0.6F);
      script.action("hold_release", W, 0.7F, (mc, s) -> r(mc, false));
      script.waitFor("hold_ate_tempura", GAME, 0.0F, 5.0F, mc -> count(basket(mc), "tato_tempura") == 0 && consuming(mc, "tato_tempura"));
      script.waitFor("tempura_done", GAME, 0.5F, 5.0F, mc -> ClientFarming.motion(mc.player.getId()) == null);
      script.action("hold_again", GAME, 0.3F, (mc, s) -> r(mc, true));
      script.action("release_at_centre", W, 0.5F, (mc, s) -> r(mc, false));
      script.check("centre_release_eats_nothing", GAME, 0.6F, mc -> basket(mc).equals(List.of("tato", "boiled_tatoes")) && !mc.player.isUsingItem());
      script.action("hold_third", GAME, 0.7F, (mc, s) -> r(mc, true));
      script.action("right_click", W, 0.6F, (mc, s) -> click(mc, 0, 1));

      for (String n : List.of("next", "again")) {
         hungry(script, "tap_" + n);
         tap(script, n);
         script.waitFor(n + "_bread_in_hand", GAME, 0.0F, 4.0F, mc -> mc.player.isUsingItem() && mc.player.getUseItem().is(Items.BREAD));
         tap(script, n + "_while_eating");
         script.waitFor(n + "_eaten", GAME, 0.1F, 6.0F, mc -> !mc.player.isUsingItem() && mc.player.getOffhandItem().isEmpty());
         script.check(
            n + "_ate_one",
            GAME,
            1.0F,
            mc -> !mc.player.isUsingItem()
               && basket(mc).equals(List.of("tato", "boiled_tatoes"))
               && server(mc, p -> has(p, Items.BREAD) == (n.equals("next") ? 3 : 2))
               && new FoodWheelRules.Food(false, "minecraft:bread").equals(FoodWheelScreen.last())
         );
      }

      script.action("full_tap_stage", GAME, 0.2F, (mc, s) -> stage(mc, null, 20, 20.0F));
      script.waitFor("full_tap_synced", GAME, 0.3F, 5.0F, mc -> mc.player.getFoodData().getFoodLevel() == 20 && mc.player.getHealth() >= 20.0F);
      tap(script, "full");
      script.waitFor("full_tap_says_so", GAME, 0.1F, 4.0F, mc -> ClientFarming.notice().equals("already_full"));
      script.check("full_tap_ate_nothing", GAME, 0.5F, mc -> !mc.player.isUsingItem() && server(mc, p -> has(p, Items.GOLDEN_APPLE) == 1));
      script.command("apple_to_eat", GAME, 0.1F, "item replace entity @a hotbar.7 with minecraft:apple 3");
      hungry(script, "own");
      script.action("own_meal", GAME, 0.1F, (mc, s) -> {
         mc.player.getInventory().setSelectedSlot(7);
         mc.options.keyUse.setDown(true);
      });
      script.waitFor("own_meal_remembered", GAME, 0.1F, 5.0F, mc -> new FoodWheelRules.Food(false, "minecraft:apple").equals(FoodWheelScreen.last()));
      script.action("own_meal_stop", GAME, 0.0F, (mc, s) -> {
         mc.options.keyUse.setDown(false);
         mc.player.getInventory().setSelectedSlot(0);
      });
      script.command("no_apple", GAME, 0.5F, "item replace entity @a hotbar.7 with minecraft:air");

      for (int i = 0; i < MORE.length; i++) {
         script.command("more_" + MORE[i], GAME, 0.3F, "item replace entity @a inventory." + (12 + i) + " with minecraft:" + MORE[i] + " " + (i + 2));
      }

      script.waitFor("more_synced", GAME, 0.4F, 5.0F, mc -> mc.player.getInventory().getItem(29).is(Items.DRIED_KELP));
      this.open(script, "pages", 12);
      script.action("point_page_1", W, 0.3F, (mc, s) -> point(mc, 1));
      script.capture("pages_first_1080", W, 0.7F);
      script.action("scroll_to_page_2", W, 0.8F, (mc, s) -> wheel(mc).mouseScrolled(0.0, 0.0, 0.0, -1.0));
      script.check("page_2", W, 0.9F, mc -> wheel(mc).page() == 1 && wheel(mc).selected() == 9);
      script.capture("pages_second_1080", W, 1.2F);
      script.action("arrow_wraps_pages", W, 1.3F, (mc, s) -> {
         for (int ix = 0; ix < 3; ix++) {
            wheel(mc).keyPressed(new KeyEvent(262, 0, 0));
         }
      });
      script.check("wrapped_to_page_1", W, 1.4F, mc -> wheel(mc).selected() == 0 && wheel(mc).page() == 0);
      script.action("point_bread", W, 1.5F, (mc, s) -> point(mc, ids(mc).indexOf("minecraft:bread")));
      script.check("bread_lit", W, 1.6F, mc -> wheel(mc).entries().get(wheel(mc).selected()).id().equals("minecraft:bread"));
      script.command("bread_vanishes", W, 1.7F, "clear @a minecraft:bread");
      script.waitFor("vanished_food_lets_go", W, 1.8F, 5.0F, mc -> !ids(mc).contains("minecraft:bread") && wheel(mc).selected() == -1 && ids(mc).size() == 11);
      script.key("pages_esc", W, 0.3F, 256);
      script.action("walk", GAME, 0.4F, (mc, s) -> {
         mc.player.setYRot(0.0F);
         mc.options.keyUp.setDown(true);
         this.walkedFrom = mc.player.getZ();
      });
      script.action("open_walking", GAME, 0.8F, (mc, s) -> r(mc, true));
      script.action("mark_walk", W, 0.1F, (mc, s) -> this.walkedFrom = mc.player.getZ());
      script.check("walks_while_open", W, 1.1F, mc -> mc.player.getZ() - this.walkedFrom > 2.5 && mc.player.input.keyPresses.forward() && !mc.isPaused());
      script.capture("walking_open_1080", W, 1.2F);
      script.action("jump_and_stop", W, 1.3F, (mc, s) -> {
         wheel(mc).keyPressed(new KeyEvent(32, 0, 0));
         wheel(mc).keyReleased(new KeyEvent(87, 0, 0));
      });
      script.check("movement_keys_forwarded", W, 1.5F, mc -> mc.player.input.keyPresses.jump() && !mc.player.input.keyPresses.forward());
      script.action("release_jump", W, 1.6F, (mc, s) -> wheel(mc).keyReleased(new KeyEvent(32, 0, 0)));
      script.key("walk_esc", W, 1.8F, 256);
      script.command("restage", GAME, 0.3F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.action("window_854", GAME, 0.5F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 854, 480));
      script.waitFor("window_854_on", GAME, 0.6F, 5.0F, mc -> mc.getWindow().getWidth() == 854);
      this.open(script, "small", 11);
      script.action("point_small", W, 0.3F, (mc, s) -> point(mc, 0));
      script.capture("lit_dish_854", W, 0.7F);
      script.action("point_small_item", W, 0.8F, (mc, s) -> point(mc, 2));
      script.capture("lit_item_854", W, 1.2F);
      script.key("small_esc", W, 1.3F, 256);
      script.action("window_1080_gui_2", GAME, 0.3F, (mc, s) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         mc.options.guiScale().set(2);
      });
      script.waitFor("gui_2_on", GAME, 0.4F, 5.0F, mc -> mc.getWindow().getWidth() == 1920 && mc.getWindow().getGuiScale() == 2);
      this.open(script, "gui2", 11);
      script.action("point_gui2", W, 0.3F, (mc, s) -> point(mc, 2));
      script.check("pointer_right_at_gui_2", W, 0.4F, mc -> wheel(mc).selected() == 2);
      script.capture("lit_item_1080_gui2", W, 0.8F);
      script.key("gui2_esc", W, 0.9F, 256);
      script.command("bread_again", GAME, 0.3F, "item replace entity @a hotbar.2 with minecraft:bread 5");
      script.action("hungry_forged", GAME, 0.4F, (mc, s) -> stage(mc, null, 6, 20.0F));
      script.waitFor(
         "forged_synced", GAME, 0.5F, 5.0F, mc -> mc.player.getInventory().getItem(2).is(Items.BREAD) && mc.player.getFoodData().getFoodLevel() < 12
      );
      Object[][] forged = new Object[][]{
         {false, 0, "minecraft:bread"},
         {false, 5, "minecraft:bread"},
         {false, 99, "minecraft:bread"},
         {false, -3, "minecraft:bread"},
         {false, 36, "minecraft:bread"},
         {true, 0, "tato"},
         {true, 9, "boiled_tatoes"},
         {true, 1, "tato_tempura"}
      };

      for (int i = 0; i < forged.length; i++) {
         Object[] f = forged[i];
         script.action("forged_" + i, GAME, 0.2F + i * 0.35F, (mc, s) -> send((Boolean)f[0], (Integer)f[1], (String)f[2]));
      }

      script.check("raw_ingredient_says_why", GAME, 3.3F, mc -> ClientFarming.state().notice().equals("prepare_first"));
      script.check(
         "forged_refused",
         GAME,
         3.4F,
         mc -> !mc.player.isUsingItem()
            && basket(mc).equals(List.of("tato", "boiled_tatoes"))
            && server(mc, p -> has(p, Items.BREAD) == 5 && has(p, Items.GOLDEN_APPLE) == 1 && has(p, Items.IRON_SWORD) == 1)
      );
      this.open(script, "spam", 12);
      script.action("thirty_requests", W, 0.3F, (mc, s) -> {
         ClientAudit.Script.press(mc, 50);

         for (int ix = 0; ix < 29; ix++) {
            send(false, 2, "minecraft:bread");
         }
      });
      script.waitFor("spam_started_one_meal", GAME, 0.0F, 4.0F, mc -> mc.player.isUsingItem());
      script.waitFor("spam_meal_done", GAME, 0.5F, 6.0F, mc -> !mc.player.isUsingItem() && mc.player.getInventory().getItem(0).is(Items.IRON_SWORD));
      script.check("spam_ate_one", GAME, 1.5F, mc -> !mc.player.isUsingItem() && server(mc, p -> has(p, Items.BREAD) == 4 && has(p, Items.IRON_SWORD) == 1));
      script.action("keep_inventory", GAME, 0.3F, (mc, s) -> keepInventory(mc, true));
      this.open(script, "death", 12);
      script.command("kill_open", W, 0.5F, "kill @a");
      script.action("respawn", DeathScreen.class, 1.0F, (mc, s) -> mc.player.respawn());
      script.waitFor("respawned", GAME, 0.5F, 10.0F, mc -> mc.player.isAlive() && mc.player.getInventory().getItem(2).is(Items.BREAD));
      script.action("hungry_after_death", GAME, 0.5F, (mc, s) -> stage(mc, null, 6, 20.0F));
      script.waitFor("hungry_after_death_synced", GAME, 0.6F, 5.0F, mc -> mc.player.getFoodData().getFoodLevel() < 12);
      this.open(script, "before_death", 12);
      script.key("meal_before_death", W, 0.3F, 50);
      script.waitFor("meal_running", GAME, 0.0F, 4.0F, mc -> mc.player.isUsingItem());
      script.command("kill_mid_meal", GAME, 0.5F, "kill @a");
      script.action("respawn_again", DeathScreen.class, 1.0F, (mc, s) -> mc.player.respawn());
      script.waitFor("respawned_again", GAME, 0.5F, 10.0F, mc -> mc.player.isAlive() && !mc.player.isUsingItem());
      script.check(
         "death_kept_every_stack",
         GAME,
         1.0F,
         mc -> !mc.options.keyUse.isDown()
            && server(
               mc,
               p -> has(p, Items.BREAD) == 4
                  && has(p, Items.IRON_SWORD) == 1
                  && p.getInventory().getItem(0).is(Items.IRON_SWORD)
                  && p.getInventory().getItem(2).is(Items.BREAD)
            )
      );
      script.action("hungry_last", GAME, 1.1F, (mc, s) -> stage(mc, null, 6, 20.0F));
      script.waitFor("hungry_last_synced", GAME, 1.2F, 5.0F, mc -> mc.player.getFoodData().getFoodLevel() < 12);
      this.open(script, "after_death", 12);
      script.key("meal_after_death", W, 0.3F, 50);
      script.waitFor("meal_after_death_runs", GAME, 0.0F, 4.0F, mc -> mc.player.isUsingItem());
      script.waitFor("meal_after_death_done", GAME, 0.5F, 6.0F, mc -> !mc.player.isUsingItem() && server(mc, p -> has(p, Items.BREAD) == 3));
      script.action("hungry_relog", GAME, 0.8F, (mc, s) -> stage(mc, null, 6, 20.0F));
      script.waitFor("hungry_relog_synced", GAME, 0.9F, 5.0F, mc -> mc.player.getFoodData().getFoodLevel() < 12);
      this.open(script, "relog", 12);
      script.key("meal_before_relog", W, 0.3F, 50);
      script.waitFor("relog_meal_runs", GAME, 0.0F, 4.0F, mc -> mc.player.isUsingItem() && mc.player.getOffhandItem().is(Items.BREAD));
      script.action("autosave_then_quit", GAME, 0.3F, (mc, s) -> {
         this.saveFile = HageQa.onServer(mc, p -> {
            p.level().getServer().getPlayerList().saveAll();
            return p.level().getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(p.getStringUUID() + ".dat");
         });
         this.autosave = Files.readAllBytes(this.saveFile);
         mc.disconnectFromWorld(Component.empty());
      });
      script.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action("quit_saved_the_stacks_back", ANY, 1.0F, (mc, s) -> {
         CompoundTag quit = NbtIo.readCompressed(this.saveFile, NbtAccounter.unlimitedHeap());
         CompoundTag mid = NbtIo.readCompressed(new ByteArrayInputStream(this.autosave), NbtAccounter.unlimitedHeap());
         if (!bread(quit) || quit.getCompoundOrEmpty("equipment").contains("offhand") || quit.toString().contains("food_meal")) {
            s.fail("quit_saved_the_stacks_back: " + quit);
         }

         if (bread(mid) || !mid.getCompoundOrEmpty("equipment").contains("offhand") || !mid.toString().contains("food_meal")) {
            s.fail("autosave_was_mid_meal: " + mid);
         }

         Files.write(this.saveFile, this.autosave);
      });
      script.action(
         "relog_in", ANY, 2.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor("back_in", GAME, 0.5F, 120.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      script.check(
         "relog_every_stack_back",
         GAME,
         1.5F,
         mc -> !mc.player.isUsingItem()
            && !mc.options.keyUse.isDown()
            && mc.player.getInventory().getItem(2).is(Items.BREAD)
            && server(
               mc,
               p -> has(p, Items.BREAD) == 3
                  && has(p, Items.IRON_SWORD) == 1
                  && p.getInventory().getItem(0).is(Items.IRON_SWORD)
                  && p.getInventory().getItem(2).getCount() == 3
                  && p.getOffhandItem().isEmpty()
                  && !p.hasData(CloverAttachments.FOOD_MEAL)
            )
      );
      script.action("hungry_tap_relog", GAME, 1.6F, (mc, s) -> stage(mc, null, 6, 20.0F));
      script.waitFor("hungry_tap_relog_synced", GAME, 1.7F, 5.0F, mc -> mc.player.getFoodData().getFoodLevel() < 12);
      tap(script, "relog");
      script.waitFor("relog_tap_bread", GAME, 0.0F, 4.0F, mc -> mc.player.isUsingItem() && mc.player.getUseItem().is(Items.BREAD));
      script.waitFor("relog_tap_done", GAME, 0.1F, 6.0F, mc -> !mc.player.isUsingItem() && mc.player.getOffhandItem().isEmpty());
      script.command("creative", GAME, 0.5F, "gamemode creative @a");
      script.waitFor("creative_on", GAME, 0.6F, 5.0F, mc -> mc.player.isCreative());
      script.action("r_in_creative", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 82));
      script.check("no_wheel_in_creative", GAME, 1.0F, mc -> mc.gui.screen() == null && !this.actionBarSeen);
      script.action("restore", GAME, 1.1F, (mc, s) -> {
         mc.options.guiScale().set(this.savedGuiScale);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.FARM_BASKET, this.savedBasket);
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            return null;
         });
      });
      script.action("keep_inventory_off", GAME, 1.2F, (mc, s) -> keepInventory(mc, false));
      script.command("clear_end", GAME, 1.2F, "clear @a");
      script.command("normal", GAME, 1.3F, "difficulty normal");
      script.done(GAME, 1.6F);
   }

   private static void tap(ClientAudit.Script script, String name) {
      script.action(name + "_tap", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 82));
      script.check(name + "_tap_shows_no_wheel", GAME, 0.35F, mc -> mc.gui.screen() == null);
   }

   private void open(ClientAudit.Script script, String name, int foods) {
      script.action(name + "_hold_r", GAME, 0.5F, (mc, s) -> {
         this.actionBarSeen = this.actionBarSeen | UiPortScenario.actionBar(mc);
         r(mc, true);
      });
      script.waitFor(name + "_wheel_open", W, 0.1F, 5.0F, mc -> wheel(mc).entries().size() == foods);
   }

   private static void hungry(ClientAudit.Script script, String name) {
      script.action("hungry_" + name, GAME, 0.4F, (mc, s) -> stage(mc, null, 8, 20.0F));
      script.waitFor("hungry_" + name + "_synced", GAME, 0.5F, 5.0F, mc -> mc.player.getFoodData().getFoodLevel() < 14);
   }

   private static void stage(Minecraft mc, @Nullable List<String> basket, int food, float health) throws Exception {
      HageQa.onServer(mc, p -> {
         if (basket != null) {
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, basket));
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
         }

         p.getFoodData().setFoodLevel(food);
         p.getFoodData().setSaturation(0.0F);
         p.setHealth(health >= 20.0F ? p.getMaxHealth() : health);
         return null;
      });
   }

   private static void keepInventory(Minecraft mc, boolean keep) throws Exception {
      HageQa.onServer(mc, p -> {
         p.level().getGameRules().set(GameRules.KEEP_INVENTORY, keep, p.level().getServer());
         return null;
      });
   }

   private static void r(Minecraft mc, boolean down) throws ReflectiveOperationException {
      ClientAudit.Script.keyEvent(mc, 82, down);
   }

   private static boolean bread(CompoundTag player) {
      return player.getListOrEmpty("Inventory")
         .compoundStream()
         .anyMatch(t -> t.getIntOr("Slot", -1) == 2 && t.getStringOr("id", "").equals("minecraft:bread"));
   }

   private static void send(boolean basket, int slot, String item) {
      ClientPacketDistributor.sendToServer(new EatFoodPayload(basket, slot, item), new CustomPacketPayload[0]);
   }

   private static FoodWheelScreen wheel(Minecraft mc) {
      return (FoodWheelScreen)mc.gui.screen();
   }

   private static List<String> ids(Minecraft mc) {
      return wheel(mc).entries().stream().map(FoodWheelRules.Entry::id).toList();
   }

   private static void point(Minecraft mc, int sector) {
      double[] at = wheel(mc).sectorAt(sector);
      wheel(mc).mouseMoved(at[0], at[1]);
   }

   private static void click(Minecraft mc, int sector, int button) {
      double[] at = wheel(mc).sectorAt(sector);
      wheel(mc).mouseClicked(new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(button, 0)), false);
   }

   private static FoodWheelRules.Block block(Minecraft mc, String id) {
      FoodWheelRules.Entry e = wheel(mc).entries().get(ids(mc).indexOf(id));
      return FoodWheelRules.preview(
            e, mc.player.getFoodData().getFoodLevel(), mc.player.getFoodData().getSaturationLevel(), mc.player.getHealth(), mc.player.getMaxHealth(), false
         )
         .block();
   }

   private static List<String> basket(Minecraft mc) {
      return ClientFarming.state() == null ? List.of() : ClientFarming.state().basket();
   }

   private static int count(List<String> basket, String id) {
      return (int)basket.stream().filter(id::equals).count();
   }

   private static boolean consuming(Minecraft mc, String id) {
      FarmMotionPayload m = ClientFarming.motion(mc.player.getId());
      return m != null && m.task().equals("consume") && m.crop().equals(id);
   }

   private static int has(ServerPlayer p, Item item) {
      int n = 0;

      for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
         n += p.getInventory().getItem(i).is(item) ? p.getInventory().getItem(i).getCount() : 0;
      }

      return n;
   }

   private static boolean server(Minecraft mc, Function<ServerPlayer, Boolean> test) {
      try {
         return HageQa.onServer(mc, test);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
