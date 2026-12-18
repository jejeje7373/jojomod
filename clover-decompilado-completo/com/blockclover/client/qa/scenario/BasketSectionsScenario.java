package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmScreen;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.network.FarmActionPayload;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class BasketSectionsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SCREEN = FarmScreen.class;
   private static final String OLD_SAVE = "{\"schema\":1, \"visits\":17, \"pending\":\"stewed_tatoes\",\n \"portions\":[\"tato\",\"boiled_tatoes\",\"wheat\",\"tato_tempura\",\"carrot\",\"moguro_juice\"],\n \"counts\":[2,2,3,3,3,3]}\n";
   private final List<ItemStack> inventory = new ArrayList<>();
   private FarmBasket original;
   private GameType mode;
   private int width;
   private int height;
   private int hunger;
   private float saturation;
   private String story;
   private FarmBasket packed;

   @Override
   public String description() {
      return "Legacy field basket, separate ingredient and cooked food slots, inventory quick move and meal use";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action(
         "load_old_six_place_basket",
         GAME,
         0.4F,
         (mc, log) -> {
            this.width = mc.getWindow().getScreenWidth();
            this.height = mc.getWindow().getScreenHeight();
            HageQa.onServer(
               mc,
               p -> {
                  this.original = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
                  this.mode = p.gameMode();
                  this.hunger = p.getFoodData().getFoodLevel();
                  this.saturation = p.getFoodData().getSaturationLevel();
                  this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();

                  for (int i = 0; i < 36; i++) {
                     this.inventory.add(p.getInventory().getItem(i).copy());
                  }

                  p.setGameMode(GameType.SURVIVAL);
                  p.getFoodData().setFoodLevel(8);
                  p.getFoodData().setSaturation(0.0F);
                  FarmBasket old = (FarmBasket)FarmBasket.CODEC
                     .codec()
                     .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString(
                           "{\"schema\":1, \"visits\":17, \"pending\":\"stewed_tatoes\",\n \"portions\":[\"tato\",\"boiled_tatoes\",\"wheat\",\"tato_tempura\",\"carrot\",\"moguro_juice\"],\n \"counts\":[2,2,3,3,3,3]}\n"
                        )
                     )
                     .getOrThrow();
                  HageQa.result(
                     log,
                     "old_six_stacks_and_waiting_dish",
                     old.visits() == 17
                        && old.pending().equals("stewed_tatoes")
                        && old.slotItems().equals(List.of("tato", "boiled_tatoes", "wheat", "tato_tempura", "carrot", "moguro_juice"))
                        && old.slotCounts().equals(List.of(2, 2, 3, 3, 3, 3))
                        && old.equals(roundTrip(old)),
                     old.toString()
                  );
                  p.setData(CloverAttachments.FARM_BASKET, old);
                  PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
                  return null;
               }
            );
         }
      );
      script.waitFor(
         "old_contents_synced",
         GAME,
         0.0F,
         8.0F,
         mc -> ClientFarming.state() != null && ClientFarming.state().visits() == 17 && ClientFarming.state().totalPortions() == 16
      );
      open(script, "legacy");
      resize(script, "legacy", 1920, 1080);
      script.check("first_ingredient_has_no_eat", SCREEN, 0.3F, mc -> {
         FarmScreen screen = (FarmScreen)mc.gui.screen();
         return screen.press("slot-0") && screen.hasControl("drop") && !screen.hasControl("eat");
      });
      script.capture("basket_legacy_1920", SCREEN, 0.55F);
      script.action(
         "reject_bad_meal_requests",
         SCREEN,
         0.7F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               FarmBasket saved = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
               int priorFood = p.getFoodData().getFoodLevel();
               long revision = CloverFarming.snapshot(p).revision();
               CloverFarming.action(p, new FarmActionPayload("eat", "boiled_tatoes", 1, revision - 1L));
               CloverFarming.action(p, new FarmActionPayload("eat", "boiled_tatoes", 0, CloverFarming.snapshot(p).revision()));
               HageQa.result(
                  log,
                  "stale_and_wrong_kind_rejected",
                  saved.equals(p.getData(CloverAttachments.FARM_BASKET)) && p.getFoodData().getFoodLevel() == priorFood,
                  "revision=" + revision
               );
               return null;
            }
         )
      );
      script.key("close_legacy_basket", SCREEN, 0.9F, 256);
      script.action(
         "shift_click_ingredients_then_food",
         GAME,
         0.25F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               p.getFoodData().setFoodLevel(8);
               quickMove(p, log, 9, "moguro", 6, 0);
               quickMove(p, log, 9, "tato", 5, 1);
               FarmBasket rawFull = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
               HageQa.result(
                  log,
                  "ingredients_full_food_available",
                  rawFull.roomFor("wheat") == 0 && rawFull.roomFor("boiled_tatoes") == 10 && rawFull.countOf("tato") == 6,
                  rawFull.toString()
               );
               quickMove(p, log, 10, "hearth_flatbread", 3, 0);
               quickMove(p, log, 10, "stewed_tatoes", 3, 0);
               quickMove(p, log, 10, "boiled_tatoes", 5, 1);
               this.packed = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
               FarmStatePayload snapshot = CloverFarming.snapshot(p);
               HageQa.result(
                  log,
                  "both_six_place_sections_saved",
                  this.packed.isFull()
                     && this.packed.slots().size() == 12
                     && this.packed.totalPortions() == 36
                     && this.packed.countOf("boiled_tatoes") == 6
                     && this.packed.visits() == 17
                     && this.packed.pending().equals("stewed_tatoes")
                     && this.packed.equals(roundTrip(this.packed))
                     && snapshot.slots().equals(this.packed.slots())
                     && p.getInventory().getItem(9).getCount() == 1,
                  this.packed.toString()
               );
               return null;
            }
         )
      );
      script.waitFor(
         "all_twelve_stacks_synced",
         GAME,
         0.0F,
         8.0F,
         mc -> ClientFarming.state() != null && ClientFarming.state().slots().equals(this.packed.slots()) && ClientFarming.state().isFull()
      );
      open(script, "packed");
      resize(script, "full", 2560, 1369);
      script.check("select_first_food", SCREEN, 0.3F, mc -> {
         FarmScreen screen = (FarmScreen)mc.gui.screen();
         return screen.press("slot-6") && screen.hasControl("eat");
      });
      script.capture("basket_full_2560", SCREEN, 0.65F);
      resize(script, "small", 854, 480);
      script.capture("basket_full_854", SCREEN, 0.5F);
      script.check("eat_from_food_section", SCREEN, 0.7F, mc -> ((FarmScreen)mc.gui.screen()).press("eat"));
      script.waitFor(
         "only_one_meal_spent",
         SCREEN,
         0.0F,
         7.0F,
         mc -> ClientFarming.state().totalPortions() == 35
            && ClientFarming.state().countOf("boiled_tatoes") == 5
            && ClientFarming.state().countOf("tato") == 6
            && ClientFarming.state().roomFor("tato") == 0
            && ClientFarming.state().roomFor("boiled_tatoes") == 1
      );
      script.key("close_basket", SCREEN, 0.9F, 256);
      script.action("restore_player", GAME, 0.3F, (mc, log) -> this.restore(mc));
      script.done(GAME, 0.65F);
   }

   private static void open(ClientAudit.Script script, String name) {
      script.action(name + "_basket_key", GAME, 0.2F, (mc, log) -> ClientAudit.Script.tapKey(mc, ClientFarming.BASKET));
      script.waitFor(name + "_basket_opened", ClientAudit.InLevel.class, 0.0F, 7.0F, mc -> mc.gui.screen() instanceof FarmScreen);
   }

   private static void resize(ClientAudit.Script script, String name, int w, int h) {
      script.action(name + "_resize", SCREEN, 0.0F, (mc, log) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h));
      script.waitFor(name + "_size_ready", SCREEN, 0.2F, 8.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   private static FarmBasket roundTrip(FarmBasket basket) {
      Codec<FarmBasket> codec = FarmBasket.CODEC.codec();
      JsonElement save = (JsonElement)codec.encodeStart(JsonOps.INSTANCE, basket).getOrThrow();
      return (FarmBasket)codec.parse(JsonOps.INSTANCE, save).getOrThrow();
   }

   private static void quickMove(ServerPlayer p, ClientAudit.Script log, int slot, String id, int amount, int left) {
      Item item = (Item)CloverItems.FARM_FOODS.get(id).get();
      int before = ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).countOf(id);
      p.getInventory().setItem(slot, new ItemStack(item, amount));
      p.inventoryMenu.clicked(slot, 0, ContainerInput.QUICK_MOVE, p);
      ItemStack remainder = p.getInventory().getItem(slot);
      int added = ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).countOf(id) - before;
      HageQa.result(
         log,
         "shift_click_" + id,
         added == amount - left && remainder.getCount() == left && (left == 0 || remainder.is(item)),
         "added=" + added + ", left=" + remainder
      );
   }

   private void restore(Minecraft mc) throws Exception {
      if (this.original != null) {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.FARM_BASKET, this.original);

            for (int i = 0; i < this.inventory.size(); i++) {
               p.getInventory().setItem(i, this.inventory.get(i));
            }

            p.inventoryMenu.broadcastChanges();
            p.getFoodData().setFoodLevel(this.hunger);
            p.getFoodData().setSaturation(this.saturation);
            p.setGameMode(this.mode);
            QuestQa.load(p, this.story);
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            return null;
         });
         this.original = null;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.original != null && mc.getSingleplayerServer() != null) {
         try {
            this.restore(mc);
         } catch (Exception var3) {
            throw new IllegalStateException("Could not restore basket QA player", var3);
         }
      }
   }
}
