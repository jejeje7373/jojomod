package com.blockclover.client.qa.scenario;

import com.blockclover.client.CloverKeyClash;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmScreen;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.wheel.FoodWheelScreen;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.FarmActionPayload;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.registry.CloverAttachments;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class BasketControlsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> LEVEL = ClientAudit.InLevel.class;
   private static final Class<?> WHEEL = FoodWheelScreen.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final FarmSites.Row starter = FarmSites.row("f_s1", "tato");
   private ResourceKey<Level> originalDimension;
   private Vec3 originalPos;
   private GameType originalMode;
   private float originalYaw;
   private float originalPitch;
   private float originalHealth;
   private float originalSaturation;
   private int originalFood;
   private FarmBasket originalBasket = FarmBasket.EMPTY;
   private CloverPlayerGrimoire originalBooks;
   private CameraType originalCamera;
   private boolean originalHud;
   private Key savedBattleKey;
   private Key savedBasketKey;
   private KeyModifier savedBattleMod;
   private KeyModifier savedBasketMod;
   private int savedWidth;
   private int savedHeight;

   @Override
   public String description() {
      return "3-per-slot field basket stacking and B/Z battle-mode/basket controls + migration";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Vec3 work = this.starter.work().get(1);
      Vec3 fieldStanding = work.add(0.0, 0.08, -2.45);
      script.command("easy", GAME, 0.0F, "difficulty easy");
      script.command("noon", GAME, 0.0F, "time set noon");
      script.action(
         "stage_start",
         GAME,
         0.2F,
         (mc, s) -> {
            this.savedWidth = mc.getWindow().getScreenWidth();
            this.savedHeight = mc.getWindow().getScreenHeight();
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
            this.originalCamera = mc.options.getCameraType();
            this.originalHud = mc.gui.hud.isHidden();
            this.savedBattleKey = BattleMode.KEY.getKey();
            this.savedBattleMod = BattleMode.KEY.getKeyModifier();
            this.savedBasketKey = ClientFarming.BASKET.getKey();
            this.savedBasketMod = ClientFarming.BASKET.getKeyModifier();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (this.originalHud) {
               mc.gui.hud.toggle();
            }

            HageQa.onServer(
               mc,
               p -> {
                  this.originalDimension = p.level().dimension();
                  this.originalPos = p.position();
                  this.originalMode = p.gameMode();
                  this.originalYaw = p.getYRot();
                  this.originalPitch = p.getXRot();
                  this.originalHealth = p.getHealth();
                  this.originalFood = p.getFoodData().getFoodLevel();
                  this.originalSaturation = p.getFoodData().getSaturationLevel();
                  this.originalBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
                  this.originalBooks = CloverPlayerGrimoire.of(p);
                  CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
                  p.setHealth(p.getMaxHealth());
                  p.getFoodData().setFoodLevel(6);
                  p.getFoodData().setSaturation(0.0F);
                  p.setData(
                     CloverAttachments.FARM_BASKET,
                     new FarmBasket(
                        1,
                        List.of(
                           new FarmBasket.Slot("tato", 2),
                           new FarmBasket.Slot("boiled_tatoes", 3),
                           new FarmBasket.Slot("boiled_tatoes", 1),
                           new FarmBasket.Slot("moguro", 3),
                           new FarmBasket.Slot("hearth_flatbread", 2)
                        ),
                        0
                     )
                  );
                  PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
                  return null;
               }
            );
            HageQa.teleport(mc, fieldStanding.x, fieldStanding.y, fieldStanding.z, 0.0F, 20.0F, GameType.ADVENTURE);
         }
      );
      Predicate<Minecraft> initialSettled = HageQa.settled(fieldStanding.x, fieldStanding.z, 2);
      script.waitFor(
         "window_and_chunks_ready",
         GAME,
         0.2F,
         85.0F,
         mc -> mc.getWindow().getWidth() == 1920 && ClientFarming.state() != null && ClientFarming.state().totalPortions() == 11 && initialSettled.test(mc)
      );
      script.action(
         "check_keybind_migration_paths",
         GAME,
         0.1F,
         (mc, s) -> {
            Key b = key(66);
            Key z = key(90);
            Key n = key(78);
            Key v = key(86);
            Key k = key(75);
            boolean defaultsOk = BattleMode.KEY.getDefaultKey().equals(b) && ClientFarming.BASKET.getDefaultKey().equals(z);
            HageQa.result(
               s, "default_keys_b_and_z", defaultsOk, "battle=" + BattleMode.KEY.getDefaultKey() + ", basket=" + ClientFarming.BASKET.getDefaultKey()
            );
            bind(z, b);
            boolean[] marked = new boolean[]{false};
            boolean changedOld = CloverKeyClash.apply(BattleMode.KEY, ClientFarming.BASKET, false, () -> marked[0] = true);
            HageQa.result(
               s,
               "migrate_old_zb_defaults",
               changedOld && marked[0] && BattleMode.KEY.getKey().equals(b) && ClientFarming.BASKET.getKey().equals(z),
               "battle=" + BattleMode.KEY.getKey() + ", basket=" + ClientFarming.BASKET.getKey()
            );
            bind(b, n);
            boolean changedBn = CloverKeyClash.apply(BattleMode.KEY, ClientFarming.BASKET, false, () -> {});
            HageQa.result(
               s,
               "migrate_intermediate_bn_defaults",
               changedBn && BattleMode.KEY.getKey().equals(b) && ClientFarming.BASKET.getKey().equals(z),
               "battle=" + BattleMode.KEY.getKey() + ", basket=" + ClientFarming.BASKET.getKey()
            );
            bind(b, b);
            boolean changedBb = CloverKeyClash.apply(BattleMode.KEY, ClientFarming.BASKET, false, () -> {});
            boolean okBb = changedBb && BattleMode.KEY.getKey().equals(b) && ClientFarming.BASKET.getKey().equals(z);
            bind(z, z);
            boolean changedZz = CloverKeyClash.apply(BattleMode.KEY, ClientFarming.BASKET, false, () -> {});
            boolean okZz = changedZz && BattleMode.KEY.getKey().equals(b) && ClientFarming.BASKET.getKey().equals(z);
            HageQa.result(s, "migrate_clashing_defaults", okBb && okZz, "bb=" + okBb + ", zz=" + okZz);
            bind(b, z);
            boolean changedFresh = CloverKeyClash.apply(BattleMode.KEY, ClientFarming.BASKET, false, () -> {});
            HageQa.result(s, "fresh_profile_unchanged", !changedFresh && BattleMode.KEY.getKey().equals(b) && ClientFarming.BASKET.getKey().equals(z), "");
            bind(v, k);
            boolean changedCustom = CloverKeyClash.apply(BattleMode.KEY, ClientFarming.BASKET, false, () -> {});
            boolean okCustom = !changedCustom && BattleMode.KEY.getKey().equals(v) && ClientFarming.BASKET.getKey().equals(k);
            bind(z, b);
            boolean changedPost = CloverKeyClash.apply(BattleMode.KEY, ClientFarming.BASKET, true, () -> {});
            boolean okPost = !changedPost && BattleMode.KEY.getKey().equals(z) && ClientFarming.BASKET.getKey().equals(b);
            HageQa.result(s, "custom_and_post_migration_binds_preserved", okCustom && okPost, "custom=" + okCustom + ", post=" + okPost);
            bind(v, k);
         }
      );
      script.action("rebound_old_keys_do_nothing", GAME, 0.2F, (mc, s) -> {
         ClientAudit.Script.tapKey(mc, 66);
         ClientAudit.Script.tapKey(mc, 90);
      });
      script.check("rebound_b_z_inactive", GAME, 0.3F, mc -> !BattleMode.on() && mc.gui.screen() == null);
      script.action("rebound_v_opens_battle", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, 86));
      script.waitFor(
         "rebound_battle_active",
         GAME,
         0.0F,
         4.0F,
         mc -> BattleMode.on() && BattleMode.bookDrawn(mc.player) && BattleMode.bar() != null && "V".equals(BattleMode.bar().key()) && mc.gui.screen() == null
      );
      script.action("rebound_v_leaves_battle", GAME, 0.2F, (mc, s) -> ClientAudit.Script.tapKey(mc, 86));
      script.waitFor("rebound_battle_off", GAME, 0.0F, 4.0F, mc -> !BattleMode.on() && !BattleMode.bookDrawn(mc.player));
      script.action("rebound_k_opens_basket", GAME, 0.2F, (mc, s) -> ClientAudit.Script.tapKey(mc, 75));
      script.waitFor("rebound_basket_open", LEVEL, 0.0F, 6.0F, mc -> mc.gui.screen() instanceof FarmScreen && !BattleMode.on());
      script.action("close_rebound_basket_and_restore_defaults", FarmScreen.class, 0.2F, (mc, s) -> {
         mc.gui.screen().onClose();
         bind(key(66), key(90));
      });
      script.action("press_b_battle_only", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 66));
      script.waitFor(
         "b_opens_battle_draws_book_no_basket",
         GAME,
         0.0F,
         5.0F,
         mc -> BattleMode.on() && BattleMode.bookDrawn(mc.player) && mc.gui.screen() == null && BattleMode.bar() != null && "B".equals(BattleMode.bar().key())
      );
      script.capture("battle_mode_b", GAME, 0.5F);
      script.action("press_b_leave_battle", GAME, 0.2F, (mc, s) -> ClientAudit.Script.tapKey(mc, 66));
      script.waitFor("b_leaves_battle", GAME, 0.0F, 5.0F, mc -> !BattleMode.on() && !BattleMode.bookDrawn(mc.player));
      script.action("press_z_basket_only", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 90));
      script.waitFor(
         "z_opens_basket_only", LEVEL, 0.0F, 6.0F, mc -> mc.gui.screen() instanceof FarmScreen && !BattleMode.on() && !BattleMode.bookDrawn(mc.player)
      );
      script.capture("basket_stacks_slot0", FarmScreen.class, 0.3F);
      script.action("select_full_meal_stack", FarmScreen.class, 0.2F, (mc, s) -> ((FarmScreen)mc.gui.screen()).press("slot-6"));
      script.capture("basket_stacks_slot1", FarmScreen.class, 0.3F);
      script.action("eat_one_from_stack", FarmScreen.class, 0.2F, (mc, s) -> ((FarmScreen)mc.gui.screen()).press("eat"));
      script.waitFor(
         "basket_ate_one_unit_only",
         LEVEL,
         0.0F,
         6.0F,
         mc -> ClientFarming.state()
               .slots()
               .equals(
                  List.of(
                     new FarmBasket.Slot("tato", 2),
                     new FarmBasket.Slot("boiled_tatoes", 2),
                     new FarmBasket.Slot("boiled_tatoes", 1),
                     new FarmBasket.Slot("moguro", 3),
                     new FarmBasket.Slot("hearth_flatbread", 2)
                  )
               )
            && mc.player.getFoodData().getFoodLevel() == 10
      );
      script.action("close_basket_with_z", FarmScreen.class, 0.2F, (mc, s) -> mc.gui.screen().keyPressed(new KeyEvent(90, 0, 0)));
      script.waitFor("z_closed_basket_no_battle", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !BattleMode.on());
      script.waitFor("first_meal_motion_done", GAME, 0.2F, 6.0F, mc -> ClientFarming.motion(mc.player.getId()) == null);
      script.action("hold_r_for_wheel", GAME, 0.2F, (mc, s) -> ClientAudit.Script.keyEvent(mc, 82, true));
      script.waitFor(
         "wheel_opened_with_stacked_counts",
         WHEEL,
         0.0F,
         5.0F,
         mc -> {
            FoodWheelScreen wheel = (FoodWheelScreen)mc.gui.screen();
            return wheel.entries().size() == 2
               && wheel.entries().get(0).id().equals("boiled_tatoes")
               && wheel.entries().get(0).count() == 3
               && wheel.entries().get(1).id().equals("hearth_flatbread")
               && wheel.entries().get(1).count() == 2;
         }
      );
      script.capture("food_wheel_stacked", WHEEL, 0.4F);
      script.action("click_stacked_meal_on_wheel", WHEEL, 0.2F, (mc, s) -> {
         FoodWheelScreen wheel = (FoodWheelScreen)mc.gui.screen();
         double[] at = wheel.sectorAt(0);
         wheel.mouseClicked(new MouseButtonEvent(at[0], at[1], new MouseButtonInfo(0, 0)), false);
         ClientAudit.Script.keyEvent(mc, 82, false);
      });
      script.waitFor(
         "wheel_ate_one_unit_only",
         GAME,
         0.0F,
         6.0F,
         mc -> ClientFarming.state()
               .slots()
               .equals(
                  List.of(
                     new FarmBasket.Slot("tato", 2),
                     new FarmBasket.Slot("boiled_tatoes", 1),
                     new FarmBasket.Slot("boiled_tatoes", 1),
                     new FarmBasket.Slot("moguro", 3),
                     new FarmBasket.Slot("hearth_flatbread", 2)
                  )
               )
            && mc.player.getFoodData().getFoodLevel() == 14
      );
      script.waitFor("wheel_meal_done", GAME, 0.2F, 6.0F, mc -> ClientFarming.motion(mc.player.getId()) == null);
      script.action("to_stove", GAME, 0.2F, (mc, s) -> {
         stageSlots(mc, List.of(new FarmBasket.Slot("moguro", 3), new FarmBasket.Slot("tato", 2)), 0);
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 22.0F, GameType.ADVENTURE);
      });
      script.waitFor("stove_chunks_ready", GAME, 0.2F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      KitchenBot juiceBot = new KitchenBot();
      script.waitFor(
         "cook_juice_from_single_stack_of_3",
         GAME,
         0.2F,
         70.0F,
         mc -> {
            juiceBot.tick(mc, "moguro_juice");
            return KitchenCooks.own() == null
               && ClientFarming.state().slots().equals(List.of(new FarmBasket.Slot("tato", 2), new FarmBasket.Slot("moguro_juice", 1)));
         }
      );
      script.action(
         "stage_partial_dish",
         GAME,
         0.3F,
         (mc, s) -> {
            KitchenBot.release(mc);
            stageSlots(
               mc,
               List.of(
                  new FarmBasket.Slot("tato", 2),
                  new FarmBasket.Slot("wheat", 3),
                  new FarmBasket.Slot("carrot", 3),
                  new FarmBasket.Slot("moguro", 3),
                  new FarmBasket.Slot("hearth_flatbread", 3),
                  new FarmBasket.Slot("boiled_tatoes", 2)
               ),
               0
            );
         }
      );
      script.waitFor("partial_dish_stove_staged", GAME, 0.0F, 5.0F, mc -> ClientFarming.state().countOf("boiled_tatoes") == 2);
      KitchenBot boiledBot = new KitchenBot();
      script.waitFor(
         "cook_into_partial_dish_stack",
         GAME,
         0.4F,
         60.0F,
         mc -> {
            boiledBot.tick(mc, "boiled_tatoes");
            return KitchenCooks.own() == null
               && ClientFarming.state()
                  .slots()
                  .equals(
                     List.of(
                        new FarmBasket.Slot("tato", 1),
                        new FarmBasket.Slot("wheat", 3),
                        new FarmBasket.Slot("carrot", 3),
                        new FarmBasket.Slot("moguro", 3),
                        new FarmBasket.Slot("hearth_flatbread", 3),
                        new FarmBasket.Slot("boiled_tatoes", 3)
                     )
                  );
         }
      );
      script.action("return_to_field_for_harvest", GAME, 0.3F, (mc, s) -> {
         KitchenBot.release(mc);
         stageSlots(mc, List.of(new FarmBasket.Slot("tato", 2)), 0);
         HageQa.teleport(mc, fieldStanding.x, fieldStanding.y, fieldStanding.z, 0.0F, 30.0F, GameType.ADVENTURE);
      });
      script.waitFor("field_ready_for_harvest", GAME, 0.2F, 85.0F, HageQa.settled(fieldStanding.x, fieldStanding.z, 2));
      aimAndClick(script, "start_hoe", work.add(0.0, 0.15, 0.0), "work");
      script.waitFor("wait_water", GAME, 0.0F, 24.0F, mc -> HageFarmingScenario.waiting(mc, "water"));
      aimAndClick(script, "start_water", work.add(0.0, 0.15, 0.0), "work");
      script.waitFor("wait_harvest", GAME, 0.0F, 24.0F, mc -> HageFarmingScenario.waiting(mc, "harvest"));
      aimAndClick(script, "start_harvest", this.starter.ripe().get(1).add(0.0, 0.42, 0.0), "ripe");
      script.waitFor(
         "harvest_stacks_to_3_and_spills_4th",
         GAME,
         0.0F,
         24.0F,
         mc -> ClientFarming.state().slots().equals(List.of(new FarmBasket.Slot("tato", 3), new FarmBasket.Slot("tato", 1)))
            && ClientFarming.state().visits() == 1
      );
      script.action("stage_full_18", GAME, 0.2F, (mc, s) -> stageSlots(mc, Collections.nCopies(6, new FarmBasket.Slot("tato", 3)), 1));
      script.waitFor(
         "full_18_synced",
         GAME,
         0.0F,
         5.0F,
         mc -> ClientFarming.state().totalPortions() == FarmCatalog.SECTION_SLOTS * FarmCatalog.MAX_STACK
            && ClientFarming.state().roomFor("tato") == 0
            && ClientFarming.state().roomFor("boiled_tatoes") == 18
      );
      aimAndClick(script, "use_row_when_full_18", work.add(0.0, 0.15, 0.0), "work");
      script.waitFor(
         "full_18_opens_basket", LEVEL, 0.0F, 6.0F, mc -> mc.gui.screen() instanceof FarmScreen && ClientFarming.state().notice().equals("basket_full")
      );
      script.capture("basket_full_18", FarmScreen.class, 0.3F);
      script.action("drop_one_from_full_18", FarmScreen.class, 0.2F, (mc, s) -> {
         ((FarmScreen)mc.gui.screen()).press("slot-5");
         ((FarmScreen)mc.gui.screen()).press("drop");
      });
      script.waitFor(
         "dropped_1_leaves_17",
         FarmScreen.class,
         0.0F,
         6.0F,
         mc -> ClientFarming.state().totalPortions() == 17 && ClientFarming.state().slots().get(5).count() == 2
      );
      script.action("pickup_back_to_18", FarmScreen.class, 0.2F, (mc, s) -> {
         mc.gui.screen().onClose();
         HageQa.onServer(mc, p -> {
            for (ItemEntity e : lying(p)) {
               e.setPos(p.position());
               e.setNoPickUpDelay();
            }

            return null;
         });
      });
      script.waitFor("picked_up_back_to_18", GAME, 0.0F, 6.0F, mc -> ClientFarming.state().totalPortions() == 18);
      script.action("stage_multi_stack_drop_all", GAME, 0.2F, (mc, s) -> {
         stageSlots(mc, List.of(new FarmBasket.Slot("tato", 3), new FarmBasket.Slot("wheat", 2), new FarmBasket.Slot("tato", 1)), 1);
         ClientAudit.Script.tapKey(mc, 90);
      });
      script.waitFor("multi_stack_basket_open", LEVEL, 0.0F, 6.0F, mc -> mc.gui.screen() instanceof FarmScreen && ClientFarming.state().countOf("tato") == 4);
      script.action("ctrl_q_drop_all_4", FarmScreen.class, 0.2F, (mc, s) -> {
         ((FarmScreen)mc.gui.screen()).press("slot-0");
         mc.gui.screen().keyPressed(new KeyEvent(81, 0, 2));
      });
      script.waitFor("dropped_all_4_tatoes", FarmScreen.class, 0.0F, 6.0F, mc -> ClientFarming.state().slots().equals(List.of(new FarmBasket.Slot("wheat", 2))));
      script.action("verify_dropped_stack_of_4_and_pickup", FarmScreen.class, 0.3F, (mc, s) -> {
         mc.gui.screen().onClose();
         HageQa.onServer(mc, p -> {
            int ground = lying(p).stream().mapToInt(ex -> ex.getItem().getCount()).sum();
            HageQa.result(s, "drop_all_dropped_4_portions", ground == 4, "ground=" + ground);

            for (ItemEntity e : lying(p)) {
               e.setPos(p.position());
               e.setNoPickUpDelay();
            }

            return null;
         });
      });
      script.waitFor(
         "pickup_repacked_4_into_3_and_1",
         GAME,
         0.0F,
         6.0F,
         mc -> ClientFarming.state().slots().equals(List.of(new FarmBasket.Slot("wheat", 2), new FarmBasket.Slot("tato", 3), new FarmBasket.Slot("tato", 1)))
      );
      script.action(
         "check_stacked_sharing",
         GAME,
         0.2F,
         (mc, s) -> HageQa.onServer(
            mc,
            giver -> {
               var receiver = new FakePlayer(giver.level(), new GameProfile(UUID.randomUUID(), "StackNeighbor")) {
                  {
                     Objects.requireNonNull(BasketControlsScenario.this);
                  }

                  public boolean broadcastToPlayer(ServerPlayer viewer) {
                     return false;
                  }
               };
               receiver.setPos(giver.position().add(0.25, 0.0, 0.0));
               giver.level().addNewPlayer(receiver);

               try {
                  giver.setData(
                     CloverAttachments.FARM_BASKET, new FarmBasket(1, List.of(new FarmBasket.Slot("tato", 2), new FarmBasket.Slot("boiled_tatoes", 3)), 4)
                  );
                  receiver.setData(
                     CloverAttachments.FARM_BASKET,
                     new FarmBasket(
                        1,
                        List.of(
                           new FarmBasket.Slot("wheat", 3),
                           new FarmBasket.Slot("wheat", 3),
                           new FarmBasket.Slot("wheat", 3),
                           new FarmBasket.Slot("wheat", 3),
                           new FarmBasket.Slot("wheat", 3),
                           new FarmBasket.Slot("wheat", 3),
                           new FarmBasket.Slot("hearth_flatbread", 3),
                           new FarmBasket.Slot("hearth_flatbread", 3),
                           new FarmBasket.Slot("hearth_flatbread", 3),
                           new FarmBasket.Slot("hearth_flatbread", 3),
                           new FarmBasket.Slot("hearth_flatbread", 3),
                           new FarmBasket.Slot("boiled_tatoes", 2)
                        ),
                        0
                     )
                  );
                  CloverFarming.openBasket(giver);
                  CloverFarming.openBasket(receiver);
                  CloverFarming.action(giver, new FarmActionPayload("offer", "tato", 0, CloverFarming.snapshot(giver).revision()));
                  boolean refusedOther = CloverFarming.snapshot(receiver).offerItem().isEmpty();
                  CloverFarming.action(giver, new FarmActionPayload("offer", "boiled_tatoes", 1, CloverFarming.snapshot(giver).revision()));
                  FarmStatePayload incoming = CloverFarming.snapshot(receiver);
                  boolean offeredMeal = incoming.incoming() && incoming.offerItem().equals("boiled_tatoes");
                  CloverFarming.action(receiver, new FarmActionPayload("accept", "", -1, incoming.revision()));
                  boolean giverOk = ((FarmBasket)giver.getData(CloverAttachments.FARM_BASKET))
                     .slots()
                     .equals(List.of(new FarmBasket.Slot("tato", 2), new FarmBasket.Slot("boiled_tatoes", 2)));
                  boolean receiverOk = ((FarmBasket)receiver.getData(CloverAttachments.FARM_BASKET)).isFull()
                     && ((FarmBasket)receiver.getData(CloverAttachments.FARM_BASKET)).countOf("boiled_tatoes") == 3;
                  HageQa.result(
                     s,
                     "stacked_sharing_respects_item_room_and_moves_one_unit",
                     refusedOther && offeredMeal && giverOk && receiverOk,
                     "refusedOther="
                        + refusedOther
                        + ", offered="
                        + offeredMeal
                        + ", giver="
                        + ((FarmBasket)giver.getData(CloverAttachments.FARM_BASKET)).slots()
                        + ", receiver="
                        + ((FarmBasket)receiver.getData(CloverAttachments.FARM_BASKET)).slots()
                  );
               } finally {
                  CloverFarming.action(giver, new FarmActionPayload("close", "", -1, CloverFarming.snapshot(giver).revision()));
                  giver.level().removePlayerImmediately(receiver, RemovalReason.DISCARDED);
               }

               return null;
            }
         )
      );
      script.action("close_after_share_and_stage_rejoin", LEVEL, 0.2F, (mc, s) -> {
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }

         stageSlots(mc, List.of(new FarmBasket.Slot("tato", 3), new FarmBasket.Slot("boiled_tatoes", 2), new FarmBasket.Slot("tato", 1)), 4);
      });
      script.waitFor(
         "rejoin_staged",
         GAME,
         0.0F,
         5.0F,
         mc -> ClientFarming.state()
               .slots()
               .equals(List.of(new FarmBasket.Slot("tato", 3), new FarmBasket.Slot("boiled_tatoes", 2), new FarmBasket.Slot("tato", 1)))
            && ClientFarming.state().visits() == 4
      );
      script.action("disconnect_for_save", GAME, 0.3F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("title_after_save", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "reopen_world",
         ANY,
         1.5F,
         (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor("rejoined_world", GAME, 0.5F, 120.0F, HageQa.settled(fieldStanding.x, fieldStanding.z, 2));
      script.action(
         "verify_saved_stacks_after_rejoin",
         GAME,
         0.3F,
         (mc, s) -> {
            List<FarmBasket.Slot> want = List.of(new FarmBasket.Slot("tato", 3), new FarmBasket.Slot("boiled_tatoes", 2), new FarmBasket.Slot("tato", 1));
            FarmBasket serverBasket = HageQa.onServer(mc, p -> (FarmBasket)p.getData(CloverAttachments.FARM_BASKET));
            boolean ok = serverBasket.slots().equals(want)
               && serverBasket.visits() == 4
               && ClientFarming.state() != null
               && ClientFarming.state().slots().equals(want)
               && ClientFarming.state().visits() == 4;
            HageQa.result(
               s,
               "stacked_basket_persists_across_save_and_rejoin",
               ok,
               "server=" + serverBasket + ", client=" + (ClientFarming.state() == null ? "null" : ClientFarming.state().slots())
            );
         }
      );
      script.action(
         "restore",
         GAME,
         0.3F,
         (mc, s) -> {
            if (mc.gui.screen() != null) {
               mc.gui.screen().onClose();
            }

            BattleMode.KEY.setKeyModifierAndCode(this.savedBattleMod, this.savedBattleKey);
            ClientFarming.BASKET.setKeyModifierAndCode(this.savedBasketMod, this.savedBasketKey);
            KeyMapping.resetMapping();
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
            mc.options.setCameraType(this.originalCamera);
            if (mc.gui.hud.isHidden() != this.originalHud) {
               mc.gui.hud.toggle();
            }

            HageQa.onServer(
               mc,
               p -> {
                  lying(p).forEach(Entity::discard);
                  p.setData(CloverAttachments.FARM_BASKET, this.originalBasket);
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, this.originalBooks);
                  PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
                  p.setGameMode(this.originalMode);
                  p.setHealth(this.originalHealth);
                  p.getFoodData().setFoodLevel(this.originalFood);
                  p.getFoodData().setSaturation(this.originalSaturation);
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.originalDimension),
                     this.originalPos.x,
                     this.originalPos.y,
                     this.originalPos.z,
                     Set.of(),
                     this.originalYaw,
                     this.originalPitch,
                     true
                  );
               }
            );
         }
      );
      script.done(GAME, 0.8F);
   }

   private static void aimAndClick(ClientAudit.Script script, String name, Vec3 target, String kind) {
      script.waitFor(name + "_aim", GAME, 0.0F, 8.0F, mc -> {
         KitchenBot.look(mc, target);
         FarmSites.Target hit = ClientFarming.aim(mc.player);
         return hit != null && kind.equals(hit.kind());
      });
      script.action(name, GAME, 0.05F, (mc, s) -> {
         KitchenBot.look(mc, target);
         KeyMapping.click(mc.options.keyUse.getKey());
      });
   }

   private static Key key(int code) {
      return Type.KEYSYM.getOrCreate(code);
   }

   private static void bind(Key battle, Key basket) {
      BattleMode.KEY.setKeyModifierAndCode(KeyModifier.NONE, battle);
      ClientFarming.BASKET.setKeyModifierAndCode(KeyModifier.NONE, basket);
      KeyMapping.resetMapping();
   }

   private static void stageSlots(Minecraft mc, List<FarmBasket.Slot> slots, int visits) throws Exception {
      HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.FARM_BASKET, new FarmBasket(1, slots, visits));
         PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
         return null;
      });
   }

   private static List<ItemEntity> lying(ServerPlayer p) {
      return p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(12.0));
   }
}
