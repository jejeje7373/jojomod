package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.FarmScreen;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.FoodWheelService;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.network.EatFoodPayload;
import com.blockclover.network.FarmActionPayload;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.PlayerStats;
import com.blockclover.worldgen.HageFarmUpgrade;
import com.blockclover.worldgen.HageStampUpgrade;
import com.mojang.authlib.GameProfile;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Rot;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class HageFarmingScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> LEVEL = ClientAudit.InLevel.class;
   private final FarmSites.Row starter = FarmSites.row("f_s1", "tato");
   private ResourceKey<Level> originalDimension;
   private Vec3 originalPos;
   private Vec3 workingPos;
   private GameType originalMode;
   private float originalYaw;
   private float originalPitch;
   private float originalHealth;
   private float originalSaturation;
   private int originalFood;
   private boolean keepInventory;
   private FarmBasket originalBasket;
   private CameraType originalCamera;
   private boolean originalHud;
   private long startTick;

   @Override
   public String description() {
      return "Hage valley field to church stove, including movement, basket, cooking, recovery and death";
   }

   @Override
   public long timeoutSeconds() {
      return 540L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Vec3 work = this.starter.work().get(1);
      Vec3 standing = work.add(0.0, 0.08, -2.45);
      script.command("hunger_counts", GAME, 0.0F, "difficulty easy");
      script.action("stage_valley", GAME, 0.25F, (mc, s) -> {
         this.originalCamera = mc.options.getCameraType();
         this.originalHud = mc.gui.hud.isHidden();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (this.originalHud) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            this.originalDimension = p.level().dimension();
            this.originalPos = p.position();
            this.originalMode = p.gameMode();
            this.originalYaw = p.getYRot();
            this.originalPitch = p.getXRot();
            this.originalHealth = p.getHealth();
            this.originalFood = p.getFoodData().getFoodLevel();
            this.originalSaturation = p.getFoodData().getSaturationLevel();
            this.keepInventory = (Boolean)HageQa.hage(p).getGameRules().get(GameRules.KEEP_INVENTORY);
            this.originalBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
            PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(8);
            p.getFoodData().setSaturation(0.0F);
            return null;
         });
         HageQa.teleport(mc, standing.x, standing.y, standing.z, 0.0F, 30.0F, GameType.ADVENTURE);
      });
      script.command("sunlight", GAME, 0.0F, "time set noon");
      script.waitFor("starter_chunks", GAME, 0.2F, 85.0F, HageQa.settled(standing.x, standing.z, 2));
      script.action("migrate_existing_hage", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         checkExistingChunks(HageQa.hage(player), s);
         return null;
      }));
      script.action("use_first_soil", GAME, 0.1F, (mc, s) -> use(mc, work.add(0.0, 0.15, 0.0), "work"));
      script.waitFor("hoe_released", GAME, 0.0F, 10.0F, mc -> running(mc, "hoe") && age(mc) >= 6L);
      script.capture("field_first_person", GAME, 0.0F);
      script.action(
         "two_workers_one_row",
         GAME,
         0.0F,
         (mc, s) -> HageQa.onServer(
            mc,
            worker -> {
               FakePlayer neighbor = peer(worker);
               neighbor.setYRot(worker.getYRot());
               neighbor.setXRot(worker.getXRot());
               FarmMotionPayload current = CloverFarming.motion(worker);
               boolean joined = CloverFarming.use(neighbor, null);
               FarmMotionPayload other = CloverFarming.motion(neighbor);
               HageQa.result(
                  s,
                  "overlapping_chores_remain_independent",
                  joined
                     && current.task().equals("hoe")
                     && other.task().equals(current.task())
                     && other.site().equals(current.site())
                     && other.crop().equals(current.crop())
                     && other.startTick() > current.startTick()
                     && CloverFarming.motion(worker).equals(current),
                  "same row and crop with separate start times " + current.startTick() + " and " + other.startTick()
               );
               return null;
            }
         )
      );
      script.action(
         "walk_while_hoeing",
         GAME,
         0.1F,
         (mc, s) -> {
            this.startTick = motion(mc).startTick();
            this.workingPos = mc.player.position();
            mc.player.move(MoverType.SELF, new Vec3(0.64, 0.0, 0.0));
            mc.player.setYRot(mc.player.getYRot() + 80.0F);
            mc.player
               .connection
               .send(new PosRot(mc.player.position(), mc.player.getYRot(), mc.player.getXRot(), mc.player.onGround(), mc.player.horizontalCollision));
         }
      );
      script.action(
         "verify_free_camera_and_stride",
         GAME,
         0.45F,
         (mc, s) -> {
            boolean ok = HageQa.onServer(
               mc,
               p -> p.position().distanceTo(this.workingPos) > 0.35 && Math.abs(p.getYRot()) > 65.0F && CloverFarming.motion(p).startTick() == this.startTick
            );
            HageQa.result(s, "moved_and_looked_away_during_hoe", ok, mc.player.position().toString());
            face(mc, work.add(0.0, 0.2, 0.0));
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      );
      script.capture("field_third_person", GAME, 0.75F);
      script.waitFor("water_requires_second_use", GAME, 0.0F, 24.0F, mc -> waiting(mc, "water"));
      script.action("water_real_soil", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         use(mc, work.add(0.0, 0.12, 0.0), "work");
      });
      script.waitFor("water_shower", GAME, 0.0F, 10.0F, mc -> running(mc, "water") && age(mc) >= 10L);
      script.capture("field_water", GAME, 0.0F);
      script.waitFor("harvest_requires_third_use", GAME, 0.0F, 24.0F, mc -> waiting(mc, "harvest"));
      script.action("reject_unripe_strip", GAME, 0.0F, (mc, s) -> use(mc, work.add(0.0, 0.2, 0.0), "work"));
      script.check("no_credit_from_wrong_strip", GAME, 0.45F, mc -> waiting(mc, "harvest") && ClientFarming.state().basket().isEmpty());
      script.action("lift_roots", GAME, 0.55F, (mc, s) -> use(mc, this.starter.ripe().get(1).add(0.0, 0.42, 0.0), "ripe"));
      script.waitFor("harvest_spade", GAME, 0.0F, 10.0F, mc -> running(mc, "harvest") && age(mc) >= 9L);
      script.capture("field_harvest", GAME, 0.0F);
      script.waitFor("two_tatoes_earned", GAME, 0.0F, 24.0F, mc -> has(List.of("tato", "tato")) && ClientFarming.state().visits() == 1);
      script.action("open_basket", GAME, 0.0F, (mc, s) -> ClientFarming.send("basket", "", -1));
      screenReady(script, "earned_basket");
      script.capture("basket", FarmScreen.class, 0.3F);
      script.action("check_neighbor_transfer", FarmScreen.class, 0.0F, (mc, s) -> HageQa.onServer(mc, giver -> {
         checkSharing(giver, s);
         return null;
      }));
      dropping(script);
      script.action("close_and_visit_stove", FarmScreen.class, 0.6F, (mc, s) -> {
         mc.gui.screen().onClose();
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 22.0F, GameType.ADVENTURE);
      });
      script.waitFor("church_loaded", GAME, 0.2F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      script.action("use_real_church_stove", GAME, 0.0F, (mc, s) -> use(mc, KitchenBot.STOVE, "stove"));
      script.waitFor("dish_list_open", GAME, 0.0F, 8.0F, mc -> KitchenInput.list());
      script.capture("church_stove_list", GAME, 0.3F);
      KitchenBot spoiled = new KitchenBot();
      script.action("one_tato_to_cook", GAME, 0.4F, (mc, s) -> stage(mc, List.of("tato")));
      script.waitFor("cooking_started", GAME, 0.2F, 30.0F, mc -> {
         spoiled.tick(mc, "boiled_tatoes");
         return KitchenCooks.own() != null && KitchenCooks.own().index() >= 1;
      });
      script.action("basket_while_cooking", GAME, 0.2F, (mc, s) -> {
         KitchenBot.release(mc);
         ClientFarming.send("basket", "", -1);
      });
      screenReady(script, "basket_open_while_cooking");
      press(script, "drop_while_cooking", "drop");
      script.waitFor("dropped_while_cooking", FarmScreen.class, 0.0F, 8.0F, mc -> has(List.of()) && KitchenCooks.own() != null);
      script.action("pick_up_while_cooking", FarmScreen.class, 0.1F, (mc, s) -> underfoot(mc));
      script.waitFor(
         "mid_cooking_back_in_the_basket", FarmScreen.class, 0.0F, 6.0F, mc -> has(List.of("tato")) && on(mc, p -> foods(p) == 0) && KitchenCooks.own() != null
      );
      press(script, "drop_while_cooking_again", "drop");
      script.waitFor("dropped_while_cooking_again", FarmScreen.class, 0.0F, 8.0F, mc -> has(List.of()) && KitchenCooks.own() != null);
      script.command("clear_dropped_tato", FarmScreen.class, 0.1F, "kill @e[type=item]");
      script.action("back_to_the_pot", FarmScreen.class, 0.2F, (mc, s) -> mc.gui.screen().onClose());
      script.waitFor("dropped_ingredient_ends_the_dish", GAME, 0.2F, 15.0F, mc -> {
         if (KitchenCooks.own() != null) {
            spoiled.tick(mc, "boiled_tatoes");
         }

         return KitchenCooks.own() == null && has(List.of());
      });
      script.action("two_tatoes_again", GAME, 0.4F, (mc, s) -> {
         KitchenBot.release(mc);
         stage(mc, List.of("tato", "tato"));
      });
      KitchenBot bot = new KitchenBot();
      script.waitFor("meal_paid_once", GAME, 0.4F, 60.0F, mc -> {
         bot.tick(mc, "boiled_tatoes");
         return has(List.of("tato", "boiled_tatoes")) && KitchenCooks.own() == null;
      });
      script.action("open_basket_with_meal", GAME, 0.3F, (mc, s) -> ClientFarming.send("basket", "", -1));
      screenReady(script, "basket_after_cooking");
      script.action("drop_the_dish", FarmScreen.class, 0.2F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            act(p, "drop", "boiled_tatoes", 1);
            return null;
         });
         underfoot(mc);
      });
      script.waitFor(
         "dish_back_in_the_basket",
         FarmScreen.class,
         0.2F,
         6.0F,
         mc -> has(List.of("tato", "boiled_tatoes")) && on(mc, p -> lying(p).isEmpty() && foods(p) == 0)
      );
      press(script, "select_serving", "slot-6");
      press(script, "eat_serving", "eat");
      script.waitFor("meal_eaten", LEVEL, 0.0F, 8.0F, mc -> has(List.of("tato")) && mc.player.getFoodData().getFoodLevel() == 12);
      script.action(
         "verify_server_nutrition_and_stage_flask",
         LEVEL,
         0.0F,
         (mc, s) -> {
            if (mc.gui.screen() != null) {
               mc.gui.screen().onClose();
            }

            HageQa.onServer(
               mc,
               p -> {
                  HageQa.result(
                     s,
                     "meal_hunger_and_saturation",
                     p.getFoodData().getFoodLevel() == 12 && p.getFoodData().getSaturationLevel() > 2.0F,
                     "food=" + p.getFoodData().getFoodLevel() + ", saturation=" + p.getFoodData().getSaturationLevel()
                  );
                  p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "moguro_juice")));
                  PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
                  p.setHealth(p.getMaxHealth() - 4.0F);
                  p.getFoodData().setFoodLevel(20);
                  p.getFoodData().setSaturation(0.0F);
                  return null;
               }
            );
         }
      );
      script.action("quick_drink_at_full_hunger", GAME, 2.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 82));
      script.waitFor(
         "injury_recovery", GAME, 0.0F, 8.0F, mc -> motion(mc) != null && motion(mc).task().equals("consume") && motion(mc).crop().equals("moguro_juice")
      );
      script.capture("recovery_flask", GAME, 0.45F);
      script.action(
         "check_flask_and_protect_equipment",
         GAME,
         0.6F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  s,
                  "flask_consumed_at_full_hunger",
                  p.getFoodData().getFoodLevel() == 20
                     && p.getHealth() >= p.getMaxHealth() - 2.0F
                     && ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).portions().equals(List.of("tato")),
                  "health=" + p.getHealth() + " basket=" + p.getData(CloverAttachments.FARM_BASKET)
               );
               HageQa.hage(p).getGameRules().set(GameRules.KEEP_INVENTORY, true, p.level().getServer());
               return null;
            }
         )
      );
      script.command("test_real_death", GAME, 0.75F, "kill @a");
      script.action("respawn", DeathScreen.class, 0.8F, (mc, s) -> mc.player.respawn());
      script.waitFor(
         "contents_and_visits_after_respawn",
         GAME,
         0.0F,
         20.0F,
         mc -> ClientFarming.state() != null && ClientFarming.state().screen().equals("closed") && has(List.of("tato")) && ClientFarming.state().visits() == 1
      );
      script.action(
         "restore_qa_player",
         GAME,
         0.3F,
         (mc, s) -> {
            HageQa.onServer(
               mc,
               p -> {
                  HageQa.hage(p).getGameRules().set(GameRules.KEEP_INVENTORY, this.keepInventory, p.level().getServer());
                  HageQa.result(
                     s,
                     "durable_basket_after_death",
                     ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).equals(FarmBasket.packed(1, List.of("tato"))),
                     ((FarmBasket)p.getData(CloverAttachments.FARM_BASKET)).toString()
                  );
                  p.setData(CloverAttachments.FARM_BASKET, this.originalBasket);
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
            mc.options.setCameraType(this.originalCamera);
            if (mc.gui.hud.isHidden() != this.originalHud) {
               mc.gui.hud.toggle();
            }
         }
      );
      script.done(GAME, 0.8F);
   }

   private static void checkExistingChunks(ServerLevel level, ClientAudit.Script script) {
      BlockPos wheat = new BlockPos(-201, 73, -120);
      LevelChunk field = sample(level, wheat);
      BlockState oldWheat = (BlockState)Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 6);
      write(field, wheat, oldWheat);
      write(field, wheat.east(), Blocks.GOLD_BLOCK.defaultBlockState());
      HageFarmUpgrade.apply(field);
      BlockState updated = field.getBlockState(wheat);
      HageQa.result(
         script,
         "existing_valley_keeps_age_and_edits",
         blockIs(updated, "hage_field_wheat")
            && (Integer)updated.getValue(BlockStateProperties.AGE_7) == 6
            && field.getBlockState(wheat.east()).is(Blocks.GOLD_BLOCK)
            && field.getBlockState(wheat.east(2)).isAir(),
         "updated crop=" + updated + ", neighboring player block and excavation preserved"
      );
      write(field, wheat, oldWheat);
      HageQa.result(
         script,
         "existing_field_upgrade_runs_once",
         Boolean.TRUE.equals(field.getExistingDataOrNull(CloverAttachments.HAGE_FARMING_V1))
            && HageFarmUpgrade.apply(field) == 0
            && field.getBlockState(wheat) == oldWheat,
         "old wheat replanted after first load remains at " + wheat
      );
      BlockPos barrel = new BlockPos(99, 73, 25);
      BlockPos water = new BlockPos(105, 72, 25);
      LevelChunk kitchen = sample(level, barrel);
      write(kitchen, water, Blocks.WATER.defaultBlockState());
      BlockState barrelState = (BlockState)Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP);
      write(kitchen, barrel, barrelState);
      BarrelBlockEntity storage = new BarrelBlockEntity(barrel, barrelState);
      storage.setItem(0, new ItemStack(Items.SUGAR, 3));
      kitchen.setBlockEntity(storage);
      HageFarmUpgrade.apply(kitchen);
      HageQa.result(
         script,
         "existing_church_garden_reclaimed",
         blockIs(kitchen.getBlockState(water), "hage_shaded_grass")
            && kitchen.getBlockState(barrel) == barrelState
            && kitchen.getBlockEntity(barrel) == storage
            && storage.getItem(0).is(Items.SUGAR)
            && storage.getItem(0).getCount() == 3,
         "irrigation=" + kitchen.getBlockState(water) + ", existing barrel contents=" + storage.getItem(0)
      );
      BlockPos stove = FarmSites.STOVE;
      LevelChunk church = sample(level, stove);
      write(church, stove, (BlockState)Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
      write(church, stove.above(), (BlockState)Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
      HageFarmUpgrade.apply(church);
      BlockState masonry = church.getBlockState(stove);
      HageQa.result(
         script,
         "existing_campfire_becomes_stove",
         blockIs(masonry, "hage_yard_stove")
            && masonry.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.SOUTH
            && !(Boolean)masonry.getValue(BlockStateProperties.LIT)
            && church.getBlockState(stove.above()).isAir(),
         "masonry=" + masonry + ", former grate=" + church.getBlockState(stove.above())
      );
      BlockPos pantry = stove.west(3);
      BlockPos edited = stove.west(2);
      BlockPos serving = stove.east();
      LevelChunk yard = sample(level, stove);
      write(yard, pantry, Blocks.SHORT_GRASS.defaultBlockState());
      write(yard, edited, Blocks.GOLD_BLOCK.defaultBlockState());
      int placed = HageStampUpgrade.KITCHEN.apply(yard);
      HageQa.result(
         script,
         "existing_yard_gets_its_kitchen",
         placed == 3
            && blockIs(yard.getBlockState(pantry), "hage_kitchen_pantry")
            && blockIs(yard.getBlockState(stove.west()), "hage_kitchen_board_counter")
            && blockIs(yard.getBlockState(serving), "hage_kitchen_serving_counter")
            && yard.getBlockState(edited).is(Blocks.GOLD_BLOCK),
         placed + " placed, player's block kept as " + yard.getBlockState(edited)
      );
      write(yard, serving, Blocks.AIR.defaultBlockState());
      HageQa.result(script, "existing_yard_kitchen_runs_once", HageStampUpgrade.KITCHEN.apply(yard) == 0 && yard.getBlockState(serving).isAir(), "");
   }

   private static boolean blockIs(BlockState state, String id) {
      return BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(BlockClover.id(id));
   }

   private static LevelChunk sample(ServerLevel level, BlockPos pos) {
      return new LevelChunk(level, new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4));
   }

   private static void write(LevelChunk chunk, BlockPos pos, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
   }

   private static FakePlayer peer(ServerPlayer real) {
      var peer = new FakePlayer(real.level(), new GameProfile(UUID.randomUUID(), "FieldNeighbor")) {
         public boolean broadcastToPlayer(ServerPlayer viewer) {
            return false;
         }
      };
      peer.setPos(real.position());
      return peer;
   }

   private static void checkSharing(ServerPlayer giver, ClientAudit.Script script) {
      FakePlayer receiver = peer(giver);
      receiver.setPos(giver.position().add(0.25, 0.0, 0.0));
      FarmBasket earned = (FarmBasket)giver.getData(CloverAttachments.FARM_BASKET);
      FarmBasket offered = FarmBasket.packed(earned.visits(), List.of("tato", "tato", "boiled_tatoes"));
      giver.level().addNewPlayer(receiver);

      try {
         giver.setData(CloverAttachments.FARM_BASKET, offered);
         receiver.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, Collections.nCopies(15, "tato")));
         CloverFarming.openBasket(receiver);
         CloverFarming.action(giver, new FarmActionPayload("offer", "boiled_tatoes", 1, CloverFarming.snapshot(giver).revision()));
         FarmStatePayload incoming = CloverFarming.snapshot(receiver);
         HageQa.result(
            script,
            "neighbor_offer_needs_acceptance",
            incoming.incoming()
               && incoming.offerItem().equals("boiled_tatoes")
               && incoming.slots().size() == 5
               && ((FarmBasket)giver.getData(CloverAttachments.FARM_BASKET)).equals(offered),
            "offered slot stays with the giver until the recipient accepts"
         );
         FarmActionPayload accept = new FarmActionPayload("accept", "", -1, incoming.revision());
         CloverFarming.action(receiver, accept);
         CloverFarming.action(receiver, accept);
         FarmStatePayload paid = CloverFarming.snapshot(receiver);
         HageQa.result(
            script,
            "neighbor_accept_transfers_once",
            ((FarmBasket)giver.getData(CloverAttachments.FARM_BASKET)).equals(earned)
               && paid.slots().size() == 6
               && paid.countOf("tato") == 15
               && paid.countOf("boiled_tatoes") == 1
               && paid.offerItem().isEmpty()
               && CloverFarming.snapshot(giver).offerItem().isEmpty(),
            "recipient's sixth slot and giver's original harvest after replay: " + paid.slots()
         );
         receiver.setData(CloverAttachments.FARM_BASKET, offered);
         act(receiver, "offer", "boiled_tatoes", 1);
         act(receiver, "drop", "tato", 0);
         boolean keptAfterDecrement = CloverFarming.snapshot(giver).offerItem().equals("boiled_tatoes");
         act(receiver, "drop", "tato", 0);
         boolean keptAfterShift = CloverFarming.snapshot(giver).offerItem().equals("boiled_tatoes");
         act(receiver, "drop", "boiled_tatoes", 0);
         HageQa.result(
            script,
            "dropping_the_offered_portion_withdraws_it",
            keptAfterDecrement
               && keptAfterShift
               && CloverFarming.snapshot(giver).offerItem().isEmpty()
               && CloverFarming.snapshot(receiver).offerItem().isEmpty()
               && CloverFarming.snapshot(receiver).slots().isEmpty(),
            "kept " + keptAfterDecrement + "/" + keptAfterShift + ", neighbor has " + CloverFarming.snapshot(receiver).slots()
         );
         lying(giver).forEach(Entity::discard);
      } finally {
         CloverFarming.action(receiver, new FarmActionPayload("decline", "", -1, CloverFarming.snapshot(receiver).revision()));
         giver.level().removePlayerImmediately(receiver, RemovalReason.DISCARDED);
         giver.setData(CloverAttachments.FARM_BASKET, earned);
         CloverFarming.openBasket(giver);
      }
   }

   private static void dropping(ClientAudit.Script script) {
      script.action("stage_drop", FarmScreen.class, 0.3F, (mc, s) -> stage(mc, List.of("wheat", "tato", "boiled_tatoes", "tato")));
      script.waitFor("drop_staged", FarmScreen.class, 0.0F, 6.0F, mc -> has(List.of("wheat", "tato", "tato", "boiled_tatoes")));
      press(script, "select_drop_meal", "slot-6");
      script.capture("basket_drop_meal", FarmScreen.class, 0.3F);

      for (int width : List.of(854, 500)) {
         script.waitFor("window_" + width, FarmScreen.class, 0.5F, 6.0F, mc -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), width, width == 854 ? 480 : 620);
            return mc.getWindow().getWidth() == width;
         });
         script.capture("basket_drop_" + width, FarmScreen.class, 0.5F);
      }

      script.waitFor("window_back", FarmScreen.class, 0.8F, 6.0F, mc -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         return mc.getWindow().getWidth() == 1920;
      });
      press(script, "drop_button", "drop");
      script.waitFor("button_dropped_one", FarmScreen.class, 0.0F, 6.0F, mc -> has(List.of("wheat", "tato", "tato")));
      script.capture("basket_dropped", FarmScreen.class, 0.2F);
      script.action("hold_dropped", FarmScreen.class, 0.3F, (mc, s) -> hold(mc));
      press(script, "select_drop_tato", "slot-1");
      script.key("drop_key", FarmScreen.class, 0.2F, 81);
      script.waitFor("key_dropped_selected", FarmScreen.class, 0.0F, 6.0F, mc -> has(List.of("wheat", "tato")));
      script.action("drop_key_hovering", FarmScreen.class, 0.1F, (mc, s) -> {
         hold(mc);
         AbstractWidget slot = (AbstractWidget)mc.gui.screen().children().getFirst();
         mc.gui.screen().mouseMoved(slot.getX() + 6, slot.getY() + 6);
         ClientAudit.Script.press(mc, 81);
      });
      script.waitFor("key_dropped_hovered", FarmScreen.class, 0.0F, 6.0F, mc -> has(List.of("tato")));
      script.action("stage_ctrl", FarmScreen.class, 0.1F, (mc, s) -> {
         hold(mc);
         stage(mc, List.of("tato", "wheat", "tato"));
      });
      script.waitFor("ctrl_staged", FarmScreen.class, 0.0F, 6.0F, mc -> has(List.of("tato", "tato", "wheat")));
      press(script, "select_ctrl", "slot-0");
      script.action("ctrl_drop_key", FarmScreen.class, 0.2F, (mc, s) -> mc.gui.screen().keyPressed(new KeyEvent(81, 0, 2)));
      script.waitFor("ctrl_dropped_every_tato", FarmScreen.class, 0.0F, 6.0F, mc -> has(List.of("wheat")));
      script.action(
         "count_dropped",
         FarmScreen.class,
         0.6F,
         (mc, s) -> {
            hold(mc);
            HageQa.result(
               s,
               "every_dropped_portion_is_on_the_ground",
               HageQa.onServer(mc, p -> lying(p).stream().mapToInt(e -> e.getItem().getCount()).sum()) == 5,
               "one meal, one wheat, three tatoes"
            );
            mc.gui.screen().onClose();
         }
      );
      script.action("look_at_dropped", GAME, 0.4F, (mc, s) -> face(mc, HageQa.onServer(mc, p -> lying(p).getFirst().position())));
      script.capture("dropped_on_the_field", GAME, 0.8F);
      script.action("walk_into_dropped", GAME, 1.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         for (ItemEntity e : lying(p)) {
            e.setPos(p.position());
            e.setNoPickUpDelay();
         }

         return null;
      }));
      script.waitFor("picked_up_into_basket", GAME, 0.0F, 8.0F, mc -> ClientFarming.state().totalPortions() == 6 && ClientFarming.state().visits() == 1);
      script.capture("picked_back_up", GAME, 0.2F);
      script.action("back_in_the_basket_once", GAME, 1.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         HageQa.result(s, "back_in_the_basket_once", lying(p).isEmpty() && foods(p) == 0, "nothing on the ground or in the inventory");
         return null;
      }));
      playtestFlow(script);
      script.action("verify_drop_rules", GAME, 1.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         checkDropping(p, s);
         checkNoQuestCredit(p, s);
         return null;
      }));
      script.action("verify_pickup_rules", LEVEL, 1.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         checkPickup(p, s);
         CloverFarming.openBasket(p);
         p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "tato")));
         return null;
      }));
   }

   private static void playtestFlow(ClientAudit.Script script) {
      Vec3 work = FarmSites.row("f_s1", "tato").work().get(1);
      Vec3 standing = work.add(0.0, 0.08, -2.45);
      script.action("full_basket_at_a_quest_harvest", GAME, 0.2F, (mc, s) -> {
         HageQa.teleport(mc, standing.x, standing.y, standing.z, 0.0F, 30.0F, GameType.ADVENTURE);
         HageQa.onServer(mc, p -> {
            QuestQa.reset(p);
            QuestQa.start(p, "prelude/m2");

            while (!QuestService.currentStep(p, "prelude/m2").type.equals("farm_visit")) {
               QuestQa.step(p, "prelude/m2");
            }

            return null;
         });
         stage(mc, Collections.nCopies(18, "tato"));
      });
      script.action("start_the_harvest", GAME, 1.0F, (mc, s) -> use(mc, work.add(0.0, 0.2, 0.0), "work"));
      script.waitFor("harvest_under_way", GAME, 0.0F, 8.0F, mc -> motion(mc) != null && motion(mc).startTick() >= 0L);
      script.action("drop_one_mid_harvest", GAME, 0.2F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            CloverFarming.openBasket(p);
            act(p, "drop", "tato", 5);
            return null;
         });
         underfoot(mc);
      });
      script.waitFor("mid_harvest_back_in_the_basket", LEVEL, 0.0F, 6.0F, mc -> on(mc, p -> lying(p).isEmpty()));
      script.action(
         "close_mid_harvest",
         LEVEL,
         0.1F,
         (mc, s) -> {
            HageQa.result(
               s,
               "mid_harvest_drop_returns_to_the_basket",
               on(mc, p -> basket(p).totalPortions() == 18 && foods(p) == 0),
               on(mc, p -> foods(p) == 0) ? "" : "went to the inventory"
            );
            mc.gui.screen().onClose();
         }
      );
      script.action("full_basket_over_food", GAME, 0.3F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            p.drop(new ItemStack(food("tato"), 2), true);
            return null;
         });
         underfoot(mc);
      });
      script.waitFor("basket_full_notice", GAME, 0.0F, 6.0F, mc -> ClientFarming.state().notice().equals("basket_full"));
      script.capture("stays_on_the_ground", GAME, 0.3F);
      script.action("full_basket_leaves_it", GAME, 1.5F, (mc, s) -> {
         HageQa.result(s, "full_basket_leaves_it_on_the_ground", on(mc, p -> grounded(p) == 2 && foods(p) == 0 && basket(p).totalPortions() == 18), "");
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, Collections.nCopies(17, "tato")));
            return null;
         });
      });
      script.waitFor("freed_place_takes_one", GAME, 0.2F, 6.0F, mc -> on(mc, p -> grounded(p) == 1 && foods(p) == 0 && basket(p).totalPortions() == 18));
      script.action("clear_the_rest", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         lying(p).forEach(Entity::discard);
         QuestQa.reset(p);
         return null;
      }));
      script.action("relog_out", GAME, 0.5F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("title", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "relog_in",
         ClientAudit.AnyScreen.class,
         2.0F,
         (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor("back_in", GAME, 0.5F, 120.0F, HageQa.settled(standing.x, standing.z, 2));
      script.action("drop_after_relog", GAME, 0.5F, (mc, s) -> {
         HageQa.onServer(mc, p -> {
            CloverFarming.openBasket(p);
            act(p, "drop_all", "tato", 0);
            return null;
         });
         underfoot(mc);
      });
      script.waitFor("relog_back_in_the_basket", LEVEL, 0.2F, 6.0F, mc -> on(mc, p -> lying(p).isEmpty() && foods(p) == 0 && basket(p).totalPortions() == 18));
      script.action("ingredients_in_hand", LEVEL, 0.2F, (mc, s) -> {
         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
         }

         hand(mc, "tato", 3, 16);
      });
      script.action("use_ingredient", GAME, 0.6F, (mc, s) -> {
         face(mc, mc.player.getEyePosition().add(0.0, 5.0, 1.0));
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      script.waitFor(
         "ingredients_to_the_basket",
         GAME,
         0.0F,
         4.0F,
         mc -> on(mc, p -> basket(p).totalPortions() == 18 && foods(p) == 1) && mc.player.getMainHandItem().getCount() == 1
      );
      script.action("meal_in_hand", GAME, 0.3F, (mc, s) -> hand(mc, "boiled_tatoes", 1, 4));
      script.action("plain_use_eats", GAME, 0.6F, (mc, s) -> mc.options.keyUse.setDown(true));
      script.waitFor("plain_use_still_eats", GAME, 0.0F, 1.2F, mc -> on(mc, p -> p.isUsingItem() && foods(p) == 1 && basket(p).totalPortions() == 4));
      script.action("stop_eating", GAME, 0.1F, (mc, s) -> mc.options.keyUse.setDown(false));
      script.action("sneak", GAME, 0.4F, (mc, s) -> mc.options.keyShift.setDown(true));
      script.action("sneak_use_meal", GAME, 0.4F, (mc, s) -> KeyMapping.click(mc.options.keyUse.getKey()));
      script.waitFor(
         "meal_to_the_basket",
         GAME,
         0.0F,
         4.0F,
         mc -> on(mc, p -> foods(p) == 0 && !p.isUsingItem() && basket(p).portions().equals(List.of("tato", "tato", "tato", "tato", "boiled_tatoes")))
      );
      script.action("stand_up", GAME, 0.2F, (mc, s) -> mc.options.keyShift.setDown(false));
   }

   private static void checkPickup(ServerPlayer p, ClientAudit.Script script) {
      for (String id : CloverItems.FARM_FOODS.keySet()) {
         take(p, script, "kind_" + id, put(p, id, 1), 0, 1);
      }

      ItemEntity named = put(p, "tato", 1);
      named.getItem().set(DataComponents.CUSTOM_NAME, Component.literal("Best tato"));
      take(p, script, "named_stack", named, 0, 1);
      take(p, script, "merged_stack_near_full", put(p, "wheat", 3), 17, 1);
      GameType mode = p.gameMode();
      p.setGameMode(GameType.CREATIVE);
      take(p, script, "creative", put(p, "tato", 2), 12, 2);
      take(p, script, "creative_full", put(p, "tato", 2), 18, 0);
      p.setGameMode(GameType.SPECTATOR);
      take(p, script, "spectator", put(p, "tato", 1), 0, 0);
      p.setGameMode(mode);
      float health = p.getHealth();
      p.setHealth(0.0F);
      take(p, script, "dead", put(p, "tato", 1), 0, 0);
      p.setHealth(health);
      PlayerStats stats = (PlayerStats)p.getData(CloverAttachments.PLAYER_STATS);
      p.setData(CloverAttachments.PLAYER_STATS, PlayerStats.UNROLLED);
      take(p, script, "race_roll", put(p, "tato", 1), 0, 0);
      p.setData(CloverAttachments.PLAYER_STATS, stats);
      ItemEntity targeted = put(p, "tato", 1);
      targeted.setTarget(UUID.randomUUID());
      take(p, script, "another_players_target", targeted, 0, 0);
      TriState[] answer = new TriState[]{TriState.TRUE};
      Consumer<Pre> mod = e -> e.setCanPickup(answer[0]);
      NeoForge.EVENT_BUS.addListener(Pre.class, mod);

      try {
         take(p, script, "allowed_by_a_mod", put(p, "wheat", 2), 17, 1);
         ItemEntity waiting = put(p, "tato", 1);
         waiting.setPickUpDelay(40);
         take(p, script, "allowed_by_a_mod_in_the_delay", waiting, 0, 0);
         answer[0] = TriState.FALSE;
         take(p, script, "refused_by_a_mod", put(p, "tato", 1), 0, 0);
      } finally {
         NeoForge.EVENT_BUS.unregister(mod);
      }

      take(p, script, "full_once", put(p, "tato", 1), 18, 0);
      long var17 = CloverFarming.snapshot(p).revision();
      take(p, script, "full_again", put(p, "tato", 1), 18, 0);
      HageQa.result(script, "full_notice_keeps_the_revision", CloverFarming.snapshot(p).revision() == var17, "");
      FarmBasket later = FarmBasket.ofSingleSlots(2, List.of(), 1);
      p.setData(CloverAttachments.FARM_BASKET, later);
      ItemEntity vanilla = put(p, "tato", 1);
      vanilla.playerTouch(p);
      HageQa.result(script, "newer_basket_is_left_to_vanilla", basket(p).equals(later) && foods(p) == 1, "inventory foods " + foods(p));
      clearFoods(p);
      p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of()));
      p.getInventory().setItem(20, new ItemStack(food("boiled_tatoes")));
      p.setShiftKeyDown(true);
      FoodWheelService.request(p, new EatFoodPayload(false, 20, "blockclover:boiled_tatoes"));
      HageQa.result(script, "food_wheel_eats_while_sneaking", p.isUsingItem() && foods(p) == 1 && basket(p).portions().isEmpty(), "using " + p.isUsingItem());
      p.stopUsingItem();
      p.setShiftKeyDown(false);
      clearFoods(p);
   }

   private static void take(ServerPlayer p, ClientAudit.Script script, String name, ItemEntity item, int held, int taken) {
      p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, Collections.nCopies(held, "wheat")));
      int count = item.getItem().getCount();
      item.playerTouch(p);
      HageQa.result(
         script,
         "pickup_" + name,
         basket(p).totalPortions() == held + taken && foods(p) == 0 && (item.isRemoved() ? 0 : item.getItem().getCount()) == count - taken,
         basket(p).slots() + ", inventory foods " + foods(p)
      );
      item.discard();
      clearFoods(p);
   }

   private static ItemEntity put(ServerPlayer p, String id, int count) {
      ItemEntity item = new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), new ItemStack(food(id), count));
      p.level().addFreshEntity(item);
      return item;
   }

   private static Item food(String id) {
      return (Item)CloverItems.FARM_FOODS.get(id).get();
   }

   private static void clearFoods(ServerPlayer p) {
      p.getInventory()
         .clearOrCountMatchingItems(st -> CloverItems.FARM_FOODS.values().stream().anyMatch(i -> st.is((Item)i.get())), -1, p.inventoryMenu.getCraftSlots());
   }

   private static int grounded(ServerPlayer p) {
      return lying(p).stream().mapToInt(e -> e.getItem().getCount()).sum();
   }

   private static void underfoot(Minecraft mc) throws Exception {
      HageQa.onServer(mc, p -> {
         lying(p).forEach(e -> {
            e.setPos(p.position());
            e.setDeltaMovement(Vec3.ZERO);
         });
         return null;
      });
   }

   private static boolean on(Minecraft mc, Predicate<ServerPlayer> test) {
      try {
         return HageQa.onServer(mc, test::test);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void hand(Minecraft mc, String id, int count, int held) throws Exception {
      HageQa.onServer(mc, p -> {
         clearFoods(p);
         p.getFoodData().setFoodLevel(8);
         p.getInventory().setItem(p.getInventory().getSelectedSlot(), new ItemStack(food(id), count));
         return null;
      });
      stage(mc, Collections.nCopies(held, "tato"));
   }

   private static void checkDropping(ServerPlayer p, ClientAudit.Script script) {
      CloverFarming.openBasket(p);
      FarmBasket before = FarmBasket.ofSingleSlots(1, List.of("tato", "boiled_tatoes", "tato"), 1);
      p.setData(CloverAttachments.FARM_BASKET, before);
      act(p, "drop", "wheat", 0);
      act(p, "drop", "tato", 9);
      act(p, "drop_all", "boiled_tatoes", -1);
      CloverFarming.action(p, new FarmActionPayload("drop", "tato", 0, CloverFarming.snapshot(p).revision() - 1L));
      PlayerStats stats = (PlayerStats)p.getData(CloverAttachments.PLAYER_STATS);
      p.setData(CloverAttachments.PLAYER_STATS, PlayerStats.UNROLLED);
      act(p, "drop", "tato", 0);
      p.setData(CloverAttachments.PLAYER_STATS, stats);
      GameType mode = p.gameMode();
      p.setGameMode(GameType.SPECTATOR);
      act(p, "drop", "tato", 0);
      p.setGameMode(mode);
      float health = p.getHealth();
      p.setHealth(0.0F);
      act(p, "drop", "tato", 0);
      p.setHealth(health);
      CloverFarming.openBasket(p);
      HageQa.result(script, "forged_stale_held_spectator_and_dead_drops_refused", basket(p).equals(before) && lying(p).isEmpty(), basket(p).toString());
      FarmActionPayload request = new FarmActionPayload("drop", "boiled_tatoes", 1, CloverFarming.snapshot(p).revision());
      CloverFarming.action(p, request);
      CloverFarming.action(p, request);
      List<ItemEntity> meal = lying(p);
      HageQa.result(
         script,
         "drop_is_a_vanilla_toss_once",
         basket(p).portions().equals(List.of("tato", "tato"))
            && meal.size() == 1
            && meal.getFirst().getItem().getCount() == 1
            && meal.getFirst().getOwner() == p
            && meal.getFirst().hasPickUpDelay(),
         basket(p).toString()
      );
      meal.getFirst().playerTouch(p);
      HageQa.result(script, "pickup_waits_for_the_delay", lying(p).size() == 1 && basket(p).totalPortions() == 2, "");
      FakePlayer friend = peer(p);
      friend.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, Collections.nCopies(18, "hearth_flatbread")));
      touch(meal.getFirst(), friend);
      HageQa.result(
         script,
         "full_basket_leaves_the_meal",
         lying(p).size() == 1 && foods(friend) == 0 && basket(friend).totalPortions() == 18,
         "inventory foods " + foods(friend)
      );
      meal.getFirst().discard();
      act(p, "drop_all", "tato", 0);
      List<ItemEntity> pair = lying(p);
      boolean stacked = pair.size() == 1 && pair.getFirst().getItem().getCount() == 2 && basket(p).portions().isEmpty();
      friend.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(0, Collections.nCopies(15, "wheat")).withAdded("tato", 2).basket());
      touch(pair.getFirst(), friend);
      HageQa.result(
         script,
         "second_player_fills_the_basket_and_leaves_the_rest",
         stacked && grounded(p) == 1 && foods(friend) == 0 && basket(friend).totalPortions() == 18 && basket(friend).countOf("tato") == 3,
         basket(friend) + " inventory foods " + foods(friend)
      );
      pair.getFirst().discard();
      p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato")));
      act(p, "drop", "tato", 0);
      ItemEntity own = lying(p).getFirst();
      touch(own, p);
      touch(own, p);
      HageQa.result(
         script,
         "own_portion_returns_once",
         basket(p).equals(FarmBasket.packed(1, List.of("tato"))) && foods(p) == 0 && lying(p).isEmpty(),
         basket(p).toString()
      );
   }

   private static void checkNoQuestCredit(ServerPlayer p, ClientAudit.Script script) {
      QuestQa.reset(p);
      QuestQa.start(p, "prelude/m2");

      while (!QuestService.currentStep(p, "prelude/m2").type.equals("farm_visit")) {
         QuestQa.step(p, "prelude/m2");
      }

      QuestState state = QuestService.state(p);
      int step = state.quests.get("prelude/m2").step;
      long xp = state.xpEarned;

      for (int i = 0; i < 2; i++) {
         act(p, "drop", "tato", 0);
         boolean told = !state.basket.containsKey("tato");
         touch(lying(p).getFirst(), p);
         HageQa.result(
            script,
            "drop_and_pickup_earns_no_quest_credit_" + i,
            told
               && state.basket.get("tato") == 1
               && state.quests.get("prelude/m2").step == step
               && state.quests.get("prelude/m2").count == 0
               && state.xpEarned == xp
               && basket(p).visits() == 1,
            "step " + step + ", xp " + xp + " -> " + state.xpEarned
         );
      }

      p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "tato")));
      QuestService.goodsChanged(p);
      QuestQa.start(p, "prelude/er_tatoes");
      QuestQa.step(p, "prelude/er_tatoes");
      QuestState.Progress errand = state.quests.get("prelude/er_tatoes");
      int handIn = errand.step;
      act(p, "drop_all", "tato", 0);
      boolean back = errand.step == 1;
      touch(lying(p).getFirst(), p);
      HageQa.result(
         script,
         "dropped_errand_goods_never_soft_lock_or_pay",
         handIn == 2 && back && errand.step == 2 && errand.completions == 0 && state.xpEarned == xp,
         "hand-in " + handIn + ", back " + back + ", now " + errand.step
      );
      QuestQa.reset(p);
   }

   private static void act(ServerPlayer p, String action, String id, int slot) {
      CloverFarming.action(p, new FarmActionPayload(action, id, slot, CloverFarming.snapshot(p).revision()));
   }

   private static FarmBasket basket(ServerPlayer p) {
      return (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
   }

   private static int foods(ServerPlayer p) {
      return CloverItems.FARM_FOODS.values().stream().mapToInt(i -> p.getInventory().countItem((Item)i.get())).sum();
   }

   private static List<ItemEntity> lying(ServerPlayer p) {
      return p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(12.0));
   }

   private static void touch(ItemEntity item, ServerPlayer p) {
      item.setNoPickUpDelay();
      item.playerTouch(p);
   }

   private static void hold(Minecraft mc) throws Exception {
      HageQa.onServer(mc, p -> {
         lying(p).forEach(ItemEntity::setNeverPickUp);
         return null;
      });
   }

   private static void stage(Minecraft mc, List<String> portions) throws Exception {
      HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(basket(p).visits(), portions));
         PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
         return null;
      });
   }

   private static boolean has(List<String> portions) {
      return ClientFarming.state() != null && ClientFarming.state().basket().equals(portions);
   }

   private static FarmMotionPayload motion(Minecraft mc) {
      return ClientFarming.motion(mc.player.getId());
   }

   private static long age(Minecraft mc) {
      return mc.level.getGameTime() - motion(mc).startTick();
   }

   private static boolean running(Minecraft mc, String task) {
      FarmMotionPayload m = motion(mc);
      return m != null && m.task().equals(task) && m.startTick() >= 0L;
   }

   static boolean waiting(Minecraft mc, String task) {
      FarmMotionPayload m = motion(mc);
      return m != null && m.task().equals(task) && m.startTick() < 0L;
   }

   static void face(Minecraft mc, Vec3 target) {
      Vec3 d = target.subtract(mc.player.getEyePosition());
      mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
      mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
      mc.player.connection.send(new Rot(mc.player.getYRot(), mc.player.getXRot(), mc.player.onGround(), mc.player.horizontalCollision));
   }

   static void use(Minecraft mc, Vec3 at, String kind) {
      face(mc, at);
      FarmSites.Target hit = FarmSites.aim(mc.player);
      if (hit == null || !kind.equals(hit.kind())) {
         throw new IllegalStateException("Expected " + kind + " at " + at + ", aimed at " + hit + " from " + mc.player.position());
      } else if (!ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND).isCanceled()) {
         throw new IllegalStateException("Farm Use did not claim the mapped target");
      }
   }

   private static void press(ClientAudit.Script script, String name, String id) {
      script.waitFor(name + "_available", FarmScreen.class, 0.0F, 6.0F, mc -> mc.gui.screen() instanceof FarmScreen f && f.hasControl(id));
      script.action(name, FarmScreen.class, 0.05F, (mc, s) -> {
         if (!((FarmScreen)mc.gui.screen()).press(id)) {
            throw new IllegalStateException("Cannot press " + id);
         }
      });
   }

   private static void screenReady(ClientAudit.Script script, String name) {
      script.waitFor(name, LEVEL, 0.0F, 8.0F, mc -> mc.gui.screen() instanceof FarmScreen);
   }
}
