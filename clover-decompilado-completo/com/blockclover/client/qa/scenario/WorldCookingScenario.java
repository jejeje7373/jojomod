package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmScreen;
import com.blockclover.client.farming.FieldArtwork;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.KitchenService;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.FarmActionPayload;
import com.blockclover.network.KitchenActPayload;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.registry.CloverAttachments;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.lwjgl.glfw.GLFW;

public final class WorldCookingScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> LEVEL = ClientAudit.InLevel.class;
   private final boolean night;
   private final Map<String, List<long[]>> cost = new TreeMap<>();
   private long before;
   private long laidOut;
   private long layout;
   private KitchenBot bot = new KitchenBot();
   private FarmBasket original;
   private Difficulty difficulty;
   private boolean keepInventory;
   private CameraType camera;
   private ItemStack hand;
   private ItemStack book;
   private FakePlayer neighbour;
   private ArmorStand side;
   private int savedW;
   private int savedH;
   private int slot;
   private int held;
   private int useWait;

   public WorldCookingScenario(boolean night) {
      this.night = night;
   }

   @Override
   public String description() {
      return "Cooking in the world at the churchyard kitchen: all recipes, refusals, interruptions, second cook";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Vec3 stand = KitchenParts.STAND;
      script.action("stage", GAME, 0.3F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.savedW = mc.getWindow().getScreenWidth();
         this.savedH = mc.getWindow().getScreenHeight();
         HageQa.onServer(mc, p -> {
            this.original = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            this.difficulty = p.level().getServer().getWorldData().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.PEACEFUL, true);
            this.keepInventory = (Boolean)HageQa.hage(p).getGameRules().get(GameRules.KEEP_INVENTORY);
            HageQa.hage(p).getGameRules().set(GameRules.KEEP_INVENTORY, true, p.level().getServer());
            p.setHealth(p.getMaxHealth());
            this.hand = p.getInventory().getItem(0).copy();
            this.book = p.getInventory().getItem(1).copy();
            p.getInventory().setItem(0, new ItemStack(Items.DIRT, 7));
            p.getInventory().setItem(1, new ItemStack(UiPortScenario.magna()));
            return null;
         });
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 22.0F, GameType.SURVIVAL);
      });
      script.command("noon", GAME, 0.4F, "execute in blockclover:hage run time set " + (this.night ? "midnight" : "noon"));
      script.waitFor("church", GAME, 0.5F, 85.0F, HageQa.settled(stand.x, stand.z, 2));
      script.action("select_dirt", GAME, 0.2F, (mc, s) -> mc.player.getInventory().setSelectedSlot(0));
      script.capture("idle_kitchen", GAME, 0.6F);
      script.action(
         "measure",
         GAME,
         0.7F,
         (mc, s) -> {
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, SubmitCustomGeometryEvent.class, e -> this.laidOut = System.nanoTime());
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SubmitCustomGeometryEvent.class, e -> this.layout = System.nanoTime() - this.laidOut);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AfterLevel.class, e -> this.before = System.nanoTime());
            NeoForge.EVENT_BUS
               .addListener(
                  EventPriority.LOWEST,
                  AfterLevel.class,
                  e -> {
                     KitchenCookPayload own = KitchenCooks.own();
                     String show = own != null ? own.recipe() : (mc.player.position().distanceTo(KitchenParts.STAND) > 48.0 ? "away" : "idle");
                     this.cost
                        .computeIfAbsent(show, k -> new ArrayList<>())
                        .add(new long[]{(System.nanoTime() - this.before + this.layout) / 1000L, FieldArtwork.draws()});
                  }
               );
            HageQa.teleport(mc, KitchenParts.STAND.x, 100.0, KitchenParts.STAND.z + 70.0, 180.0F, 0.0F, GameType.SPECTATOR);
         }
      );
      script.action("measured_away", GAME, 4.0F, (mc, s) -> HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 22.0F, GameType.SURVIVAL));
      script.waitFor("back_at_the_kitchen", GAME, 4.2F, 85.0F, HageQa.settled(stand.x, stand.z, 2));
      script.action("measured_idle", GAME, 3.0F, (mc, s) -> mc.player.getInventory().setSelectedSlot(0));
      this.list(script);

      for (String id : FarmCatalog.recipes().keySet()) {
         CameraType view = !id.equals("stewed_tatoes") && !id.equals("moguro_juice") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
         script.action(id + "_view", GAME, 0.1F, (mc, s) -> {
            if (id.equals("moguro_juice")) {
               CloverClientConfig.swapShoulder();
            }

            mc.options.setCameraType(view);
         });
         this.dish(script, id);
         if (id.equals("moguro_juice")) {
            script.action(id + "_shoulder_back", GAME, 0.2F, (mc, s) -> CloverClientConfig.swapShoulder());
         }
      }

      script.action("first_person", GAME, 0.2F, (mc, s) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      script.action("no_block_placed", GAME, 0.4F, (mc, s) -> HageQa.onServer(mc, p -> {
         HageQa.result(s, "use_stays_with_the_kitchen", p.getInventory().getItem(0).getCount() == 7, p.getInventory().getItem(0).toString());
         return null;
      }));
      this.refusals(script);
      this.interruptions(script);
      this.company(script);
      script.action(
         "cost",
         GAME,
         0.3F,
         (mc, s) -> this.cost
            .forEach(
               (show, frames) -> {
                  long[] time = frames.stream().mapToLong(f -> f[0]).sorted().toArray();
                  long most = frames.stream().mapToLong(f -> f[1]).max().orElse(0L);
                  s.log(
                     "cost "
                        + show
                        + ": "
                        + time.length
                        + " frames, median "
                        + time[time.length / 2]
                        + " us, p95 "
                        + time[time.length * 95 / 100]
                        + " us, most draws "
                        + most
                  );
                  HageQa.result(s, show + "_draws_capped", most <= 60L, most + " draws");
               }
            )
      );
      script.action("restore", GAME, 0.4F, (mc, s) -> {
         mc.options.setCameraType(this.camera);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedW, this.savedH);
         HageQa.onServer(mc, p -> {
            HageQa.hage(p).getGameRules().set(GameRules.KEEP_INVENTORY, this.keepInventory, p.level().getServer());
            p.level().getServer().setDifficulty(this.difficulty, true);
            p.setData(CloverAttachments.FARM_BASKET, this.original);
            p.getInventory().setItem(0, this.hand);
            p.getInventory().setItem(1, this.book);
            return null;
         });
      });
      script.done(GAME, 0.8F);
   }

   private void list(ClientAudit.Script script) {
      this.open(script, "list", List.of("tato", "wheat"));
      script.capture("list_1920", GAME, 0.4F);
      script.action(
         "wheel",
         GAME,
         0.5F,
         (mc, s) -> {
            this.slot = mc.player.getInventory().getSelectedSlot();
            String before = KitchenInput.selected();
            KitchenBot.wheel(mc, -1.0);
            HageQa.result(
               s,
               "wheel_moves_the_list_not_the_hotbar",
               !KitchenInput.selected().equals(before) && mc.player.getInventory().getSelectedSlot() == this.slot,
               KitchenInput.selected()
            );
            ClientAudit.Script.tapKey(mc, 265);
            HageQa.result(s, "arrow_moves_back", KitchenInput.selected().equals(before), KitchenInput.selected());
         }
      );
      script.action("battle", GAME, 0.8F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.check("battle_locked_at_the_stove", GAME, 0.9F, mc -> !BattleMode.on() && KitchenInput.list());
      script.action(
         "battle_wheel",
         GAME,
         0.3F,
         (mc, s) -> {
            this.slot = mc.player.getInventory().getSelectedSlot();
            String before = KitchenInput.selected();
            KitchenBot.wheel(mc, -1.0);
            HageQa.result(
               s,
               "battle_wheel_moves_the_list",
               KitchenInput.list() && !KitchenInput.selected().equals(before) && mc.player.getInventory().getSelectedSlot() == this.slot,
               KitchenInput.selected()
            );
         }
      );
      script.capture("list_battle_mode", GAME, 0.5F);
      script.action("battle_off", GAME, 0.7F, (mc, s) -> mc.player.getInventory().setSelectedSlot(0));
      script.waitFor("small_window", GAME, 1.0F, 6.0F, mc -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 854, 480);
         return mc.getWindow().getWidth() == 854;
      });
      script.capture("list_854", GAME, 0.6F);
      script.action("big_again", GAME, 0.8F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080));
      script.action("sneak_closes", GAME, 1.2F, (mc, s) -> mc.options.keyShift.setDown(true));
      script.waitFor("list_closed", GAME, 1.3F, 4.0F, mc -> !KitchenInput.list());
      script.action("sneak_off", GAME, 0.1F, (mc, s) -> mc.options.keyShift.setDown(false));
      script.action("wheel_is_the_hotbars_again", GAME, 0.4F, (mc, s) -> {
         KitchenBot.wheel(mc, -1.0);
         HageQa.result(s, "closed_list_gives_the_wheel_back", mc.player.getInventory().getSelectedSlot() == 1, mc.player.getInventory().getSelectedSlot() + "");
         mc.player.getInventory().setSelectedSlot(0);
      });
      this.open(script, "enter", List.of("tato"));
      script.waitFor("choose_boiled", GAME, 0.2F, 5.0F, mc -> {
         if (!KitchenInput.selected().equals("boiled_tatoes")) {
            KitchenBot.wheel(mc, -1.0);
         }

         return KitchenInput.selected().equals("boiled_tatoes");
      });
      script.action("enter_starts", GAME, 0.2F, (mc, s) -> ClientAudit.Script.tapKey(mc, 257));
      script.waitFor("enter_started", GAME, 0.2F, 4.0F, mc -> KitchenCooks.own() != null && !KitchenInput.list());
      putAway(script, "enter");
   }

   private void dish(ClientAudit.Script script, String id) {
      KitchenPlan plan = KitchenPlan.plans().get(id);
      List<String> before = new ArrayList<>(FarmCatalog.recipes().get(id).ingredients());
      if (id.equals("stewed_tatoes")) {
         while (before.size() < FarmCatalog.SECTION_SLOTS) {
            before.add("wheat");
         }
      }

      boolean late = id.equals("hearth_flatbread");
      script.action(id + "_basket", GAME, 0.3F, (mc, s) -> {
         basket(mc, before);
         this.bot = new KitchenBot();
         if (late) {
            this.bot.flipDelay = 60;
         }
      });
      script.waitFor(id + "_started", GAME, 0.4F, 20.0F, mc -> {
         if (KitchenCooks.own() == null) {
            this.bot.tick(mc, id);
         }

         return KitchenCooks.own() != null;
      });

      for (int i = 0; i < plan.steps().size(); i++) {
         int at = i;
         KitchenPlan.Kind kind = plan.steps().get(i).kind();
         if (kind == KitchenPlan.Kind.HOLD
            || kind == KitchenPlan.Kind.WAIT
            || kind == KitchenPlan.Kind.FLIP
            || kind == KitchenPlan.Kind.PICK
            || kind == KitchenPlan.Kind.HIT) {
            script.waitFor(id + "_step" + i, GAME, 0.0F, 30.0F, mc -> {
               if (KitchenCooks.own() != null && KitchenCooks.own().index() <= at) {
                  this.bot.tick(mc, id);
                  KitchenCookPayload own = KitchenCooks.own();
                  double k = plan.steps().get(at).amount();
                  if (own != null && own.index() == at) {
                     switch (kind) {
                        case HOLD:
                           if (own.held(mc.level.getGameTime()) > k * 0.5) {
                              return true;
                           }
                           break;
                        case WAIT:
                           if (own.ready() - mc.level.getGameTime() < k * 0.5) {
                              return true;
                           }
                           break;
                        case HIT:
                           if (own.beats() >= k / 2.0) {
                              return true;
                           }
                           break;
                        default:
                           if (mc.level.getGameTime() - own.changed() > 8L) {
                              return true;
                           }
                     }
                  }

                  return false;
               } else {
                  return true;
               }
            });
            script.optionalCapture(id + "_step" + i + "_" + kind, GAME, 0.0F);
            if (id.equals("tato_tempura") && kind == KitchenPlan.Kind.WAIT || id.equals("stewed_tatoes") && kind == KitchenPlan.Kind.HIT) {
               script.action(id + "_side" + i, GAME, 0.0F, (mc, s) -> this.sideCamera(mc));
               script.optionalCapture(id + "_step" + i + "_side", GAME, 0.15F);
               script.action(id + "_side_off" + i, GAME, 0.2F, (mc, s) -> mc.setCameraEntity(mc.player));
            }

            if (kind == KitchenPlan.Kind.WAIT) {
               script.action(id + "_lit" + i, GAME, 0.0F, (mc, s) -> lit(mc, s, id + "_fire_lit", true));
            }
         }
      }

      script.check(
         id + "_late_is_kept",
         GAME,
         0.0F,
         mc -> plan.steps().stream().noneMatch(st -> st.kind() == KitchenPlan.Kind.FLIP) || KitchenCooks.own() != null && KitchenCooks.own().late() == late
      );
      script.waitFor(id + "_packed", GAME, 0.0F, 20.0F, mc -> {
         if (KitchenCooks.own() != null) {
            this.bot.tick(mc, id);
         }

         return KitchenCooks.own() == null;
      });
      script.action(id + "_paid", GAME, 0.5F, (mc, s) -> {
         KitchenBot.release(mc);
         paid(mc, s, id, before);
         lit(mc, s, id + "_fire_out", false);
      });
      script.optionalCapture(id + "_notice", GAME, 0.6F);
   }

   private void refusals(ClientAudit.Script script) {
      this.start(script, "refuse", "hearth_flatbread", List.of("wheat"));
      press(script, "wrong_part", "board");
      script.check("wrong_part_shakes_and_changes_nothing", GAME, 0.2F, mc -> KitchenCooks.shaken().equals("board") && KitchenCooks.own().index() == 0);
      script.capture("wrong_part", GAME, 0.25F);
      script.action("skip_ahead", GAME, 0.4F, (mc, s) -> {
         for (int i = 1; i <= 16; i += 5) {
            send((byte)0, "mortar", i);
         }

         send((byte)0, "ing0", 0);
         send((byte)1, "ing0", 0);
      });
      script.check("skipped_packets_refused", GAME, 0.9F, mc -> KitchenCooks.own().index() == 0 && ClientFarming.state().basket().equals(List.of("wheat")));
      this.until(script, "to_grind", "hearth_flatbread", 2);
      script.waitFor("grinding", GAME, 0.0F, 10.0F, mc -> {
         this.bot.tick(mc, "hearth_flatbread");
         return KitchenCooks.own().hold() >= 0L && KitchenCooks.own().held(mc.level.getGameTime()) > 8.0;
      });
      script.action("look_away", GAME, 0.0F, (mc, s) -> mc.player.setXRot(-60.0F));
      script.waitFor("look_away_pauses", GAME, 0.1F, 4.0F, mc -> KitchenCooks.own().hold() < 0L);
      script.action("paused_at", GAME, 0.0F, (mc, s) -> {
         this.held = KitchenCooks.own().held();
         HageQa.result(s, "pause_keeps_the_work", this.held > 4, "held " + this.held);
         send((byte)0, "mortar", 2);
      });
      script.check("paused_hold_does_not_run", GAME, 1.2F, mc -> KitchenCooks.own().index() == 2 && KitchenCooks.own().held() == this.held);
      this.until(script, "to_wait", "hearth_flatbread", 10);
      press(script, "early_flip", "vessel");
      script.check("early_flip_shakes", GAME, 0.15F, mc -> KitchenCooks.shaken().equals("vessel") && KitchenCooks.own().index() == 10);
      script.capture("early_flip", GAME, 0.2F);
      putAway(script, "refusals");
      script.check("put_away_spends_nothing", GAME, 0.3F, mc -> ClientFarming.state().basket().equals(List.of("wheat")));
      this.start(script, "sped", "stewed_tatoes", List.of("tato", "carrot"));
      this.until(script, "to_chop", "stewed_tatoes", 4);
      script.action("aim_board", GAME, 0.2F, (mc, s) -> KitchenBot.look(mc, KitchenBot.part("board")));
      script.action("sped_hits", GAME, 0.6F, (mc, s) -> {
         for (int i = 0; i < 12; i++) {
            send((byte)0, "board", 4);
         }
      });
      script.check("sped_hits_count_once", GAME, 1.1F, mc -> KitchenCooks.own().index() == 4 && KitchenCooks.own().beats() == 1);
   }

   private void interruptions(ClientAudit.Script script) {
      List<String> stew = List.of("tato", "carrot");
      script.action("damage", GAME, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.hurtServer(HageQa.hage(p), p.damageSources().generic(), 2.0F);
         return null;
      }));
      script.check("damage_keeps_cooking", GAME, 0.6F, mc -> KitchenCooks.own() != null);
      script.action("open_basket", GAME, 0.7F, (mc, s) -> ClientAudit.Script.tapKey(mc, ClientFarming.BASKET));
      script.waitFor("basket_open", LEVEL, 0.0F, 6.0F, mc -> mc.gui.screen() instanceof FarmScreen);
      script.capture("basket_while_cooking", FarmScreen.class, 0.4F);
      script.action("basket_close", FarmScreen.class, 0.6F, (mc, s) -> mc.gui.screen().onClose());
      script.check("basket_keeps_cooking", GAME, 0.4F, mc -> KitchenCooks.own() != null && KitchenCooks.own().index() == 4);
      script.action(
         "walk_off", GAME, 0.5F, (mc, s) -> HageQa.teleport(mc, KitchenParts.STAND.x + 14.0, 73.0, KitchenParts.STAND.z + 4.0, 0.0F, 0.0F, GameType.SURVIVAL)
      );
      script.waitFor("walk_off_ends_without_loss", GAME, 0.1F, 8.0F, mc -> KitchenCooks.own() == null && ClientFarming.state().basket().equals(stew));
      back(script, "walk");
      this.start(script, "taken", "stewed_tatoes", stew);
      this.until(script, "taken_at", "stewed_tatoes", 3);
      script.action("take_ingredients", GAME, 0.1F, (mc, s) -> basket(mc, List.of("tato")));
      script.waitFor("ingredient_gone_ends_it", GAME, 0.1F, 12.0F, mc -> {
         if (KitchenCooks.own() != null) {
            this.bot.tick(mc, "stewed_tatoes");
         }

         return KitchenCooks.own() == null && ClientFarming.state().basket().equals(List.of("tato"));
      });
      script.capture("ingredients_changed", GAME, 0.3F);
      this.start(script, "death", "stewed_tatoes", stew);
      this.until(script, "death_at", "stewed_tatoes", 3);
      script.command("die", GAME, 0.1F, "kill @a");
      script.action("respawn", DeathScreen.class, 0.8F, (mc, s) -> mc.player.respawn());
      script.waitFor(
         "death_keeps_ingredients",
         GAME,
         0.2F,
         20.0F,
         mc -> KitchenCooks.own() == null && ClientFarming.state() != null && ClientFarming.state().basket().equals(stew)
      );
      back(script, "death");
   }

   private void company(ClientAudit.Script script) {
      this.start(script, "company", "boiled_tatoes", List.of("tato"));
      this.until(script, "company_at", "boiled_tatoes", 1);
      script.action(
         "second_cook",
         GAME,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               this.neighbour = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "StoveNeighbor")) {
                  {
                     Objects.requireNonNull(WorldCookingScenario.this);
                  }

                  public boolean broadcastToPlayer(ServerPlayer viewer) {
                     return false;
                  }
               };
               this.neighbour.setPos(KitchenParts.STAND.add(-0.4, 0.0, 0.0));
               face(this.neighbour, KitchenBot.STOVE);
               this.neighbour.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, List.of("moguro", "moguro", "moguro")));
               boolean used = CloverFarming.use(this.neighbour, null);
               CloverFarming.action(this.neighbour, new FarmActionPayload("cook", "moguro_juice", -1, CloverFarming.snapshot(this.neighbour).revision()));
               KitchenService.act(this.neighbour, new KitchenActPayload((byte)0, "ing0", 0));
               int far = CloverFarming.snapshot(this.neighbour).cookStep();
               face(this.neighbour, KitchenBot.part("ing0"));
               KitchenService.act(this.neighbour, new KitchenActPayload((byte)0, "ing0", 0));
               HageQa.result(
                  s,
                  "second_cook_has_their_own_dish",
                  used
                     && CloverFarming.snapshot(this.neighbour).recipe().equals("moguro_juice")
                     && far == 0
                     && CloverFarming.snapshot(this.neighbour).cookStep() == 1,
                  "step " + far + " then " + CloverFarming.snapshot(this.neighbour).cookStep()
               );
               return null;
            }
         )
      );
      script.waitFor("company_packed", GAME, 0.1F, 60.0F, mc -> {
         if (KitchenCooks.own() != null) {
            this.bot.tick(mc, "boiled_tatoes");
         }

         return KitchenCooks.own() == null;
      });
      script.action(
         "company_paid",
         GAME,
         0.4F,
         (mc, s) -> {
            KitchenBot.release(mc);
            paid(mc, s, "boiled_tatoes", List.of("tato"));
            HageQa.onServer(
               mc,
               p -> {
                  HageQa.result(
                     s,
                     "neighbour_still_cooks_and_paid_nothing",
                     CloverFarming.snapshot(this.neighbour).recipe().equals("moguro_juice") && CloverFarming.snapshot(this.neighbour).basket().size() == 3,
                     ""
                  );
                  KitchenService.act(this.neighbour, new KitchenActPayload((byte)3, "", 1));
                  return null;
               }
            );
            long now = mc.level.getGameTime();
            KitchenCooks.receive(new KitchenCookPayload(9000001, "stewed_tatoes", 10, 0, 0, now, -1L, now + 60L, false));
         }
      );
      script.check("onlooker_sees_the_others_dish", GAME, 0.5F, mc -> KitchenCooks.shown() != null && KitchenCooks.shown().recipe().equals("stewed_tatoes"));
      script.capture("onlooker", GAME, 1.2F);
      script.action("onlooker_off", GAME, 1.4F, (mc, s) -> KitchenCooks.leave(9000001));
   }

   private void open(ClientAudit.Script script, String name, List<String> portions) {
      script.action(name + "_basket", GAME, 0.4F, (mc, s) -> basket(mc, portions));
      script.action(name + "_use", GAME, 0.8F, (mc, s) -> this.useWait = 0);
      script.waitFor(name + "_open", GAME, 0.1F, 6.0F, mc -> {
         if (!KitchenInput.list() && --this.useWait <= 0) {
            KitchenBot.look(mc, KitchenBot.STOVE);
            new KitchenBot().click(mc, 0);
            this.useWait = 12;
         }

         return KitchenInput.list() && ClientFarming.state().basket().equals(portions);
      });
   }

   private void start(ClientAudit.Script script, String name, String id, List<String> portions) {
      script.action(name + "_basket", GAME, 0.4F, (mc, s) -> {
         basket(mc, portions);
         this.bot = new KitchenBot();
      });
      script.waitFor(name + "_start", GAME, 0.5F, 20.0F, mc -> {
         if (KitchenCooks.own() == null) {
            this.bot.tick(mc, id);
         }

         return KitchenCooks.own() != null;
      });
   }

   private void until(ClientAudit.Script script, String name, String id, int index) {
      script.waitFor(name, GAME, 0.1F, 60.0F, mc -> {
         if (KitchenCooks.own() != null && KitchenCooks.own().index() < index) {
            this.bot.tick(mc, id);
         }

         if (KitchenCooks.own() != null && KitchenCooks.own().index() < index) {
            return false;
         } else {
            KitchenBot.release(mc);
            return true;
         }
      });
   }

   private static void press(ClientAudit.Script script, String name, String part) {
      script.action(name + "_aim", GAME, 0.2F, (mc, s) -> KitchenBot.look(mc, KitchenBot.part(part)));
      script.action(name, GAME, 0.45F, (mc, s) -> new KitchenBot().click(mc, 0));
      script.waitFor(name + "_done", GAME, 0.5F, 3.0F, mc -> KitchenCooks.shaken().equals(part) && mc.level.getGameTime() - KitchenCooks.shakeTick() < 20L);
   }

   private static void putAway(ClientAudit.Script script, String name) {
      script.action(name + "_hold_sneak", GAME, 0.3F, (mc, s) -> mc.options.keyShift.setDown(true));
      script.optionalCapture(name + "_putting_away", GAME, 0.8F);
      script.waitFor(name + "_put_away", GAME, 0.9F, 5.0F, mc -> KitchenCooks.own() == null);
      script.action(name + "_sneak_off", GAME, 0.1F, (mc, s) -> mc.options.keyShift.setDown(false));
   }

   private static void back(ClientAudit.Script script, String name) {
      Vec3 stand = KitchenParts.STAND;
      script.action(name + "_back", GAME, 0.3F, (mc, s) -> HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 22.0F, GameType.SURVIVAL));
      Predicate<Minecraft> settled = HageQa.settled(stand.x, stand.z, 1);
      script.waitFor(name + "_there", GAME, 0.5F, 85.0F, settled);
   }

   private static void send(byte act, String part, int index) {
      ClientPacketDistributor.sendToServer(new KitchenActPayload(act, part, index), new CustomPacketPayload[0]);
   }

   private static void face(FakePlayer p, Vec3 at) {
      Vec3 d = at.subtract(p.getEyePosition());
      p.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
      p.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
   }

   private void sideCamera(Minecraft mc) {
      if (this.side == null) {
         this.side = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      }

      this.side.snapTo(76.9, 74.9 - this.side.getEyeHeight(), 48.9, 115.0F, 22.0F);
      this.side.setYHeadRot(115.0F);
      mc.setCameraEntity(this.side);
   }

   private static void basket(Minecraft mc, List<String> portions) throws Exception {
      HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, portions));
         return null;
      });
   }

   private static void lit(Minecraft mc, ClientAudit.Script s, String name, boolean want) throws Exception {
      HageQa.onServer(mc, p -> {
         boolean lit = (Boolean)HageQa.hage(p).getBlockState(FarmSites.STOVE).getValue(BlockStateProperties.LIT);
         HageQa.result(s, name, lit == want, "lit " + lit);
         return null;
      });
   }

   private static void paid(Minecraft mc, ClientAudit.Script s, String id, List<String> before) throws Exception {
      List<String> want = new ArrayList<>(before);
      FarmCatalog.recipes().get(id).ingredients().forEach(want::remove);
      want.add(id);
      HageQa.onServer(mc, p -> {
         List<String> got = ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).portions();
         HageQa.result(s, id + "_spent_and_packed_once", got.equals(want), "basket " + got + ", wanted " + want);
         return null;
      });
      if (!ClientFarming.state().basket().equals(want)) {
         s.fail(id + " client basket " + ClientFarming.state().basket());
      }
   }
}
