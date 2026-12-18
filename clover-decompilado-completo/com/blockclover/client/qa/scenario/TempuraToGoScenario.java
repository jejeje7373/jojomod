package com.blockclover.client.qa.scenario;

import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmGoods;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class TempuraToGoScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String QUEST = "prelude/er_tempura";
   private static final String DISH = "tato_tempura";
   private static final String STOVE = "Cook a tato tempura at the churchyard stove.";
   private static final String WHEAT = "You need wheat first. Harvest some in the Southern wheatfield.";
   private final KitchenBot kitchen = new KitchenBot();
   private final List<ItemStack> inventory = new ArrayList<>();
   private FarmBasket basket;
   private PlayerStats stats;
   private String save;
   private Vec3 origin;
   private Vec3 drop;
   private ResourceKey<Level> dimension;
   private GameType mode;
   private CameraType camera;
   private int slot;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "Tempura to Go from Nash through ingredient loss, pickup and the real stove";
   }

   @Override
   public long timeoutSeconds() {
      return 230L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("fresh_daily_offer_with_both_ingredients_in_inventory", GAME, 0.0F, (mc, log) -> {
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.save = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.stats = CloverStats.stats(p);
            this.basket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            this.origin = p.position();
            this.dimension = p.level().dimension();
            this.mode = p.gameMode.getGameModeForPlayer();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.slot = p.getInventory().getSelectedSlot();

            for (int i = 0; i <= 40; i++) {
               this.inventory.add(p.getInventory().getItem(i).copy());
               if (i < 36 || i == 40) {
                  p.getInventory().setItem(i, ItemStack.EMPTY);
               }
            }

            p.getInventory().setItem(8, new ItemStack((ItemLike)CloverItems.FARM_FOODS.get("wheat").get()));
            p.getInventory().setItem(9, new ItemStack((ItemLike)CloverItems.FARM_FOODS.get("tato").get()));
            p.getInventory().setSelectedSlot(0);
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            QuestQa.goTo(p, "orphanage");
            p.setGameMode(GameType.SURVIVAL);
            if (((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).newer()) {
               QuestQa.load(p, "{}");
            }

            if (!QuestQa.reset(p)) {
               throw new IllegalStateException("Could not stage the QA story");
            } else {
               CloverStats.setRace(p, "human", "commoner");
               CloverStats.setLevel(p, 5);
               QuestQa.month(p, "april");
               Map<String, QuestState.Progress> quests = QuestService.state(p).quests;
               quests.remove("prelude/er_carrots");
               quests.remove("prelude/er_practice");
               QuestQa.start(p, "prelude/er_tempura");
               return null;
            }
         });
      });
      s.command("daytime_for_nash", ClientAudit.AnyScreen.class, 0.0F, "execute in blockclover:hage run time set noon");
      talk(s, "first", "take");
      guide(s, "full_at_acceptance", "Cook a tato tempura at the churchyard stove.", Vec3.atCenterOf(FarmSites.STOVE));
      s.action("approach_churchyard_for_ingredient_drop", GAME, 0.0F, (mc, log) -> {
         HageQa.teleport(mc, 72.5, 73.0, 49.5, 180.0F, 20.0F, GameType.SURVIVAL);
         mc.player.getInventory().setSelectedSlot(8);
      });
      s.waitFor("wheat_ready_to_drop", GAME, 0.5F, 8.0F, mc -> mc.player.getMainHandItem().is((Item)CloverItems.FARM_FOODS.get("wheat").get()));
      s.action("drop_physical_wheat", GAME, 0.0F, (mc, log) -> mc.player.drop(false));
      s.waitFor("locate_real_dropped_wheat", GAME, 0.1F, 8.0F, mc -> {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ItemEntity it && it.getItem().is((Item)CloverItems.FARM_FOODS.get("wheat").get()) && it.distanceToSqr(mc.player) < 64.0) {
               this.drop = it.position();
               return true;
            }
         }

         return false;
      });
      s.action("leave_wheat_on_ground", GAME, 0.0F, (mc, log) -> HageQa.teleport(mc, 76.5, 73.0, 55.5, 180.0F, 15.0F, GameType.SURVIVAL));
      guide(s, "missing_wheat", "You need wheat first. Harvest some in the Southern wheatfield.", FarmSites.row("f_s2", "wheat").work().get(1));
      s.action("walk_over_dropped_wheat", GAME, 0.0F, (mc, log) -> {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof ItemEntity it && it.getItem().is((Item)CloverItems.FARM_FOODS.get("wheat").get()) && it.distanceToSqr(this.drop) < 25.0) {
               this.drop = it.position();
            }
         }

         HageQa.teleport(mc, this.drop.x, this.drop.y, this.drop.z, 0.0F, 0.0F, GameType.SURVIVAL);
      });
      guide(s, "pickup_restores_stove", "Cook a tato tempura at the churchyard stove.", Vec3.atCenterOf(FarmSites.STOVE));
      s.action(
         "follow_marker_to_stove",
         GAME,
         0.0F,
         (mc, log) -> {
            Vec3 at = KitchenParts.STAND;
            HageQa.teleport(mc, at.x, at.y, at.z, 180.0F, 24.0F, GameType.SURVIVAL);
            HageQa.result(
               log,
               "ingredients_span_two_real_stores",
               HageQa.onServer(
                  mc, p -> ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).countOf("wheat") == 1 && FarmGoods.inventoryCount(p, "tato") == 1
               ),
               "basket wheat and carried tato"
            );
         }
      );
      s.waitFor("use_stove_and_start_tempura", GAME, 0.5F, 25.0F, mc -> {
         this.kitchen.tick(mc, "tato_tempura");
         return KitchenCooks.own() != null && "tato_tempura".equals(KitchenCooks.own().recipe());
      });
      s.capture("cooking_at_churchyard_stove", GAME, 0.2F);
      s.waitFor("finish_all_real_cooking_steps", GAME, 0.0F, 75.0F, mc -> {
         if (onStep("s3")) {
            return true;
         } else {
            this.kitchen.tick(mc, "tato_tempura");
            return false;
         }
      });
      s.action("check_actual_ingredients_spent_and_dish_packed", GAME, 0.0F, (mc, log) -> {
         KitchenBot.release(mc);
         HageQa.result(log, "exact_recipe_debit_on_serving", HageQa.onServer(mc, p -> {
            FarmBasket b = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            return b.countOf("tato_tempura") == 1 && b.countOf("wheat") == 0 && FarmGoods.inventoryCount(p, "tato") == 0;
         }), QuestClientModel.waypoint().toString());
      });
      s.capture("cooked_return_to_nash", GAME, 0.4F);
      talk(s, "return", "give");
      s.action(
         "check_one_dish_paid_and_one_errand_completed",
         GAME,
         0.5F,
         (mc, log) -> HageQa.result(
            log,
            "one_nash_handin",
            HageQa.onServer(
               mc,
               p -> {
                  QuestState state = QuestService.state(p);
                  return QuestRules.isDone(state, "prelude/er_tempura")
                     && state.quests.get("prelude/er_tempura").completions == 1
                     && ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).countOf("tato_tempura") == 0;
               }
            ),
            "one physical dish delivered"
         )
      );
      s.capture("nash_completed", GAME, 0.3F);
      s.action("new_daily_offer_with_only_an_offhand_tato", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.getInventory().setItem(40, new ItemStack((ItemLike)CloverItems.FARM_FOODS.get("tato").get()));
         QuestQa.start(p, "prelude/er_tempura");
         return null;
      }));
      talk(s, "partial", "take");
      guide(s, "partial_at_acceptance", "You need wheat first. Harvest some in the Southern wheatfield.", FarmSites.row("f_s2", "wheat").work().get(1));
      s.action("restore_survival_fixture", GAME, 0.0F, (mc, log) -> {
         mc.options.setCameraType(this.camera);
         HageQa.onServer(mc, p -> {
            p.teleportTo(p.level().getServer().getLevel(this.dimension), this.origin.x, this.origin.y, this.origin.z, Set.of(), this.yaw, this.pitch, true);
            p.setGameMode(this.mode);

            for (int i = 0; i < this.inventory.size(); i++) {
               p.getInventory().setItem(i, this.inventory.get(i));
            }

            p.getInventory().setSelectedSlot(this.slot);
            p.setData(CloverAttachments.FARM_BASKET, this.basket);
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            CloverStats.set(p, this.stats);
            QuestQa.load(p, this.save);
            return null;
         });
      });
      s.done(GAME, 0.5F);
   }

   private static boolean onStep(String id) {
      QuestView.TrackerView t = QuestClientModel.view().tracker();
      return t != null && "prelude/er_tempura".equals(t.quest()) && id.equals(t.step());
   }

   private static void guide(ClientAudit.Script s, String phase, String text, Vec3 target) {
      s.waitFor(
         phase + "_tracker_and_world_marker",
         GAME,
         0.0F,
         16.0F,
         mc -> {
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            return onStep("s2")
               && wp.shown()
               && target.distanceToSqr(wp.x(), wp.y(), wp.z()) < 0.25
               && String.join(" ", QuestUiQa.trackerLines()).replaceAll("\\s+", " ").contains(text);
         }
      );
      s.action(
         phase + "_record_destination", GAME, 0.0F, (mc, log) -> log.log(String.join(" ", QuestUiQa.trackerLines()) + " | " + QuestClientModel.waypoint())
      );
      s.capture(phase + "_tracker", GAME, 0.2F);
      s.action(phase + "_press_J", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
      s.waitFor(
         phase + "_rendered_journal", QuestJournalScreen.class, 0.2F, 7.0F, mc -> ((QuestJournalScreen)mc.gui.screen()).displayedObjective().equals(text)
      );
      s.capture(phase + "_journal", QuestJournalScreen.class, 0.2F);
      s.key(phase + "_close_J", QuestJournalScreen.class, 0.2F, 74);
   }

   private static void talk(ClientAudit.Script s, String phase, String action) {
      Vec3[] at = new Vec3[]{null};
      s.waitFor(phase + "_find_nash_at_orphanage", ClientAudit.AnyScreen.class, 0.0F, 24.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.level == null) {
            return false;
         } else {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson n && "nash".equals(n.npcId()) && !n.faded() && n.position().distanceToSqr(79.0, 74.0, 66.0) < 300.0) {
                  at[0] = n.position();
                  return true;
               }
            }

            return false;
         }
      });
      s.action(phase + "_approach_nash", GAME, 0.0F, (mc, log) -> {
         Vec3 pos = at[0];
         HageQa.teleport(mc, pos.x - 1.6, pos.y, pos.z, -90.0F, 0.0F, GameType.SURVIVAL);
      });
      long[] retry = new long[]{0L};
      s.waitFor(phase + "_right_click_nash", GAME, 0.4F, 20.0F, mc -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null) {
            return box.text().equals("blockclover.prelude.dlg.er_tempura." + action);
         } else {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson n && "nash".equals(n.npcId()) && !n.faded() && n.distanceToSqr(mc.player) < 16.0) {
                  Vec3 aim = n.getEyePosition().add(0.0, -0.3, 0.0);
                  PreludeBot.look(mc, aim);
                  if (mc.player.hasLineOfSight(n) && mc.level.getGameTime() >= retry[0]) {
                     mc.gameMode.interact(mc.player, n, new EntityHitResult(n, aim), InteractionHand.MAIN_HAND);
                     retry[0] = mc.level.getGameTime() + 8L;
                  }
               }
            }

            return false;
         }
      });
      s.capture(phase + "_nash_dialogue", GAME, 0.3F);
      s.waitFor(phase + "_finish_dialogue", GAME, 0.3F, 7.0F, mc -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box == null) {
            return true;
         } else {
            if (mc.level.getGameTime() >= retry[0]) {
               QuestClientModel.reply(box.replies().getFirst().index());
               retry[0] = mc.level.getGameTime() + 8L;
            }

            return false;
         }
      });
   }
}
