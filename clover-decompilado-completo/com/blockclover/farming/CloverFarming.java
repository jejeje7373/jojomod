package com.blockclover.farming;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.encounter.FightGroups;
import com.blockclover.network.FarmActionPayload;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.FarmStatePayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.people.StoryHooks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.blockclover.trade.TradeService;
import com.blockclover.worldgen.HageWorld;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.neoforged.neoforge.event.level.ChunkEvent.Load;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverFarming {
   private static final Set<UUID> ACTIVE = new HashSet<>();
   private static final Set<UUID> HEATING = new HashSet<>();
   private static long nextRevision;
   public static Predicate<String> clientRoom = id -> false;

   private CloverFarming() {
   }

   public static void register() {
      BlockClover.LOGGER.info("Loaded {} Hage field rows and {} recipes", FarmSites.rows().size(), FarmCatalog.recipes().size());
      NeoForge.EVENT_BUS.addListener(CloverFarming::onBlock);
      NeoForge.EVENT_BUS.addListener(CloverFarming::onTick);
      NeoForge.EVENT_BUS.addListener(CloverFarming::onTrack);
      NeoForge.EVENT_BUS.addListener(CloverFarming::onChunk);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverFarming::onPickup);
      NeoForge.EVENT_BUS.addListener(CloverFarming::onUse);
      NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            forget(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && e.getHealthDamage() > 0.0F && p.isAlive() && inKitchenTask(p) && shared(p)) {
            FarmVisit v = visit(p);
            v.screen = "";
            cancelCook(p);
            sync(p, "closed", "stove_hurt");
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerLoggedOutEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            forget(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerChangedDimensionEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            forget(p);
            sync(p, "closed", "");
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            sync(p, "", basket(p).hasPending() ? "dish_waiting" : "");
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerRespawnEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            sync(p, "closed", "");
         }
      });
      NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
         ACTIVE.clear();
         HEATING.clear();
      });
   }

   static FarmBasket basket(ServerPlayer p) {
      return (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
   }

   static FarmVisit visit(ServerPlayer p) {
      return (FarmVisit)p.getData(CloverAttachments.FARM_VISIT);
   }

   public static boolean inKitchenTask(ServerPlayer p) {
      FarmVisit v = (FarmVisit)p.getExistingDataOrNull(CloverAttachments.FARM_VISIT);
      return v != null && (v.cook != null || v.screen.equals("stove"));
   }

   private static boolean eligible(ServerPlayer p) {
      return p.isAlive() && !p.isSpectator() && basket(p).schema() == 1 && !TradeService.isCommitting(p.getUUID());
   }

   private static void save(ServerPlayer p, FarmBasket next, boolean harvest) {
      int visits = basket(p).visits();
      if (harvest && visits < Integer.MAX_VALUE) {
         visits++;
      }

      p.setData(CloverAttachments.FARM_BASKET, next.withVisits(visits));
   }

   public static FarmStatePayload snapshot(ServerPlayer p) {
      return snapshot(p, "", "");
   }

   private static FarmStatePayload snapshot(ServerPlayer p, String screen, String notice) {
      FarmVisit v = visit(p);
      FarmVisit.Offer offer = v.offer;
      boolean incoming = offer != null && offer.receiver().equals(p.getUUID());
      ServerPlayer partner = offer == null ? null : other(p, offer);
      List<FarmBasket.Slot> contents = basket(p).schema() == 1 ? basket(p).slots() : List.of();
      return new FarmStatePayload(
         contents,
         basket(p).visits(),
         screen,
         v.cook == null ? "" : v.cook.plan.recipe(),
         v.cook == null ? 0 : v.cook.index,
         offer == null ? "" : offer.item(),
         partner == null ? "" : partner.getPlainTextName(),
         incoming,
         v.revision,
         notice
      );
   }

   static void sync(ServerPlayer p, String screen, String notice) {
      visit(p).revision = ++nextRevision;
      PacketDistributor.sendToPlayer(p, snapshot(p, screen, notice), new CustomPacketPayload[0]);
      stoveGhost(p);
   }

   private static void stoveGhost(ServerPlayer p) {
      FightGroups.setCooking(p, p.isAlive() && !p.hasDisconnected() && inKitchenTask(p));
   }

   private static boolean shared(ServerPlayer p) {
      return p.level().getServer().getPlayerCount() > 1;
   }

   public static FarmMotionPayload motion(ServerPlayer p) {
      FarmVisit v = visit(p);
      if (v.briefMotion != null) {
         return v.briefMotion;
      } else if (v.row == null) {
         return new FarmMotionPayload(p.getId(), "", "", "", 0, 0, -1L, 0);
      } else {
         String task = FarmCatalog.task(v.rotation, v.step);
         return new FarmMotionPayload(p.getId(), v.row.site(), v.row.crop(), task, v.step, v.rotation, v.started, FarmCatalog.tasks().get(task).ticks());
      }
   }

   static void showMotion(ServerPlayer p) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, motion(p), new CustomPacketPayload[0]);
   }

   private static void onTrack(StartTracking e) {
      if (e.getEntity() instanceof ServerPlayer tracker && e.getTarget() instanceof ServerPlayer worker && ACTIVE.contains(worker.getUUID())) {
         PacketDistributor.sendToPlayer(tracker, motion(worker), new CustomPacketPayload[0]);
         if (visit(worker).cook != null) {
            PacketDistributor.sendToPlayer(tracker, KitchenService.payload(worker), new CustomPacketPayload[0]);
         }
      }
   }

   private static void onBlock(RightClickBlock e) {
      if (e.getHand() == InteractionHand.MAIN_HAND && e.getEntity() instanceof ServerPlayer p) {
         if (use(p, e.getPos())) {
            e.setCancellationResult(InteractionResult.SUCCESS);
            e.setCanceled(true);
         }
      }
   }

   public static boolean use(ServerPlayer p, @Nullable BlockPos clicked) {
      if (eligible(p) && p.containerMenu == p.inventoryMenu && CloverServerConfig.farmingEnabled()) {
         FarmSites.Target target = FarmSites.aim(p, CloverAimServer.ray(p));
         if (target == null && clicked != null && FarmSites.stoveBlockHit(p, clicked)) {
            target = FarmSites.stoveTarget();
         }

         if (target != null && (clicked == null || clicked.equals(target.block()) || clicked.equals(target.block().above()))) {
            FarmVisit v = visit(p);
            long now = p.level().getGameTime();
            if (v.lastUse >= 0L && now - v.lastUse < 4L) {
               return true;
            } else {
               v.lastUse = now;
               if (target.kind().equals("basket")) {
                  openBasket(p);
               } else if (target.kind().equals("stove")) {
                  if (!nearStove(p)) {
                     return false;
                  }

                  if (v.cook != null) {
                     return true;
                  }

                  if (v.screen.isEmpty() && shared(p) && (CloverStats.recentCombat(p) || FightGroups.inPrivateArena(p))) {
                     sync(p, "", "stove_in_combat");
                     return true;
                  }

                  if (v.row != null) {
                     v.leaveRow();
                     showMotion(p);
                  }

                  if (claim(p)) {
                     return true;
                  }

                  v.screen = "stove";
                  CloverTaskLock.enter(p);
                  ACTIVE.add(p.getUUID());
                  sync(p, "stove", "");
               } else if (target.row() != null) {
                  if (!v.screen.isEmpty() || v.cook != null) {
                     return true;
                  }

                  if (v.row == null) {
                     String crop = target.row().crop();
                     FarmBasket trial = basket(p);

                     int count;
                     for (count = 0; count < FarmCatalog.HARVEST_YIELD; count++) {
                        FarmBasket after = pack(p, trial, crop, false);
                        if (after == null) {
                           break;
                        }

                        trial = after;
                     }

                     if (count <= 0) {
                        v.screen = "basket";
                        sync(p, "basket", "basket_full");
                        return true;
                     }

                     v.row = target.row();
                     v.reserve = count;
                     v.keptCrop = crop;
                     v.kept = Math.min(count, basket(p).roomFor(crop));
                     v.rotation = FarmCatalog.rotation(basket(p).visits());
                     v.step = 0;
                  } else if (v.row != target.row() || v.started >= 0L || target.ripe() != FarmCatalog.task(v.rotation, v.step).equals("harvest")) {
                     return true;
                  }

                  v.started = now;
                  v.briefMotion = null;
                  ACTIVE.add(p.getUUID());
                  showMotion(p);
               }

               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Nullable
   private static FarmBasket pack(ServerPlayer p, FarmBasket current, String crop, boolean live) {
      if (current.roomFor(crop) > 0) {
         return current.withAdded(crop, 1).basket();
      } else {
         int slot = StoryHooks.spareSlot(p, crop, current);
         if (slot < 0) {
            return null;
         } else {
            FarmBasket freed = current.slots().get(slot).item().equals(crop)
               ? (live ? CloverFarming.FarmSharing.spendOne(p, current, slot) : current.takeOneAt(slot).basket())
               : (live ? CloverFarming.FarmSharing.removeSlot(p, current, slot) : current.removeSlot(slot));
            return freed.withAdded(crop, 1).basket();
         }
      }
   }

   public static void openBasket(ServerPlayer p) {
      if (eligible(p) && p.containerMenu == p.inventoryMenu) {
         FarmVisit v = visit(p);
         v.screen = "basket";
         sound(p, p.position(), "basket");
         sync(p, "basket", "");
      }
   }

   public static void action(ServerPlayer p, FarmActionPayload request) {
      if (eligible(p)) {
         FarmVisit v = visit(p);
         long now = p.level().getGameTime();
         if (request.action().equals("close")) {
            if (!v.screen.isEmpty()) {
               v.screen = "";
               sync(p, "", "");
            }
         } else if (v.acceptsRequest(now) && p.containerMenu == p.inventoryMenu) {
            String var5 = request.action();
            switch (var5) {
               case "use":
                  use(p, request.value().equals("stove") ? FarmSites.STOVE : null);
                  return;
               case "basket":
                  openBasket(p);
                  return;
               default:
                  if (!v.screen.isEmpty()) {
                     if (request.revision() != v.revision) {
                        sync(p, "", "stale");
                     } else {
                        var5 = request.action();
                        switch (var5) {
                           case "cook":
                              if (v.screen.equals("stove") && nearStove(p) && v.cook == null) {
                                 if (claim(p)) {
                                    return;
                                 }

                                 if (FarmGoods.recipe(p, basket(p), request.value()) == FarmGoods.Availability.MISSING) {
                                    sync(p, "", "missing_ingredients");
                                    return;
                                 }

                                 v.screen = "";
                                 KitchenService.start(p, request.value(), now);
                                 sync(p, "closed", "");
                              }
                              break;
                           case "eat":
                              eat(p, request.slot(), request.value());
                              break;
                           case "drop":
                           case "drop_all":
                              drop(p, request.slot(), request.value(), request.action().equals("drop_all"));
                              break;
                           case "offer":
                              CloverFarming.FarmSharing.offer(p, request.slot(), request.value());
                              break;
                           case "accept":
                              CloverFarming.FarmSharing.accept(p);
                              break;
                           case "decline":
                              CloverFarming.FarmSharing.clear(p);
                        }
                     }
                  }
            }
         }
      }
   }

   static boolean nearStove(ServerPlayer p) {
      return CloverServerConfig.farmingEnabled() && p.isAlive() && FarmSites.stoveInRange(p);
   }

   static void serve(ServerPlayer p, String id) {
      if (!claim(p)) {
         FarmBasket current = basket(p);
         FarmCatalog.Recipe recipe = FarmCatalog.recipes().get(id);
         if (FarmGoods.recipe(p, current, id) == FarmGoods.Availability.MISSING) {
            cancelCook(p);
            sync(p, "", "ingredients_changed");
         } else {
            for (String ingredient : recipe.ingredients()) {
               int idx = current.spendIndex(ingredient);
               if (idx >= 0) {
                  current = CloverFarming.FarmSharing.spendOne(p, current, idx);
               } else {
                  FarmGoods.takeInventory(p, ingredient, 1);
               }
            }

            current = current.withDish(id);
            save(p, current, false);
            if (current.hasPending()) {
               sync(p, "", "dish_waiting");
               tellStory(p);
            } else {
               packed(p, id);
            }
         }
      }
   }

   static boolean claim(ServerPlayer p) {
      FarmBasket current = basket(p);
      if (!current.hasPending()) {
         return false;
      } else {
         String id = current.pending();
         FarmBasket next = current.claimPending();
         if (next == current) {
            sync(p, "", "dish_waiting");
            return true;
         } else {
            save(p, next, false);
            packed(p, id);
            return true;
         }
      }
   }

   private static void packed(ServerPlayer p, String id) {
      cancelCook(p);
      sound(p, p.position(), "basket");
      FarmVisit v = visit(p);
      boolean stay = nearStove(p) && !v.screen.equals("basket");
      if (stay) {
         if (!v.screen.equals("stove")) {
            CloverTaskLock.enter(p);
         }

         v.screen = "stove";
         ACTIVE.add(p.getUUID());
      }

      sync(p, stay ? "stove" : "", "cooked");
      StoryHooks.cooked(p, id);
   }

   static void setHeating(ServerPlayer p, boolean heating) {
      FarmVisit v = visit(p);
      if (v.heating != heating) {
         v.heating = heating;
         if (heating) {
            HEATING.add(p.getUUID());
         } else {
            HEATING.remove(p.getUUID());
         }

         ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
         if (level != null && FarmSites.stovePresent(level)) {
            BlockState state = level.getBlockState(FarmSites.STOVE);
            boolean lit = !HEATING.isEmpty();
            if (state.hasProperty(BlockStateProperties.LIT) && (Boolean)state.getValue(BlockStateProperties.LIT) != lit) {
               level.setBlock(FarmSites.STOVE, (BlockState)state.setValue(BlockStateProperties.LIT, lit), 3);
            }
         }
      }
   }

   private static void onChunk(Load e) {
      if (e.getChunk() instanceof LevelChunk chunk
         && chunk.getLevel() instanceof ServerLevel level
         && level.dimension() == HageWorld.LEVEL
         && HEATING.isEmpty()
         && chunk.getPos().x() == FarmSites.STOVE.getX() >> 4
         && chunk.getPos().z() == FarmSites.STOVE.getZ() >> 4) {
         BlockState state = chunk.getBlockState(FarmSites.STOVE);
         if (state.hasProperty(BlockStateProperties.LIT)
            && (Boolean)state.getValue(BlockStateProperties.LIT)
            && BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(BlockClover.id("hage_yard_stove"))) {
            chunk.setBlockState(FarmSites.STOVE, (BlockState)state.setValue(BlockStateProperties.LIT, false), 2);
         }
      }
   }

   static void cancelCook(ServerPlayer p) {
      FarmVisit v = visit(p);
      if (v.cook != null) {
         v.cook = null;
         KitchenService.endMotion(p);
         KitchenService.show(p);
         stoveGhost(p);
      }
   }

   private static boolean canEat(ServerPlayer p, String id) {
      FarmCatalog.Item food = FarmCatalog.items().get(id);
      return food != null
         && food.hunger() > 0
         && (p.getFoodData().needsFood() || food.healing() > 0.0F && p.getHealth() < p.getMaxHealth() || StoryHooks.wantsMeal(p));
   }

   static void eat(ServerPlayer p, int slot, String id) {
      if (!TradeService.isCommitting(p.getUUID())) {
         FarmVisit v = visit(p);
         FarmBasket current = basket(p);
         if (slot >= 0 && slot < current.slots().size() && current.slots().get(slot).item().equals(id) && v.mealEnd <= p.level().getGameTime()) {
            FarmCatalog.Item food = FarmCatalog.items().get(id);
            if (!canEat(p, id)) {
               sync(p, "", food.hunger() == 0 ? "prepare_first" : (food.healing() > 0.0F ? "already_recovered" : "already_full"));
            } else {
               ItemStack kind = FoodCooldowns.stack(id);
               if (FoodCooldowns.cooling(p, kind)) {
                  sync(p, "", FoodCooldowns.notice(p, kind));
               } else {
                  save(p, CloverFarming.FarmSharing.spendOne(p, current, slot), false);
                  int hungerBefore = p.getFoodData().getFoodLevel();
                  float healthBefore = p.getHealth();
                  p.getFoodData().eat(new FoodProperties(food.hunger(), food.saturation(), food.healing() > 0.0F));
                  if (food.healing() > 0.0F) {
                     p.heal(food.healing());
                  }

                  FoodCooldowns.start(p, id);
                  sound(p, p.position(), food.kind().equals("drink") ? "drink" : "eat");

                  int ticks = switch (id) {
                     case "moguro_juice" -> 37;
                     case "boiled_tatoes" -> 28;
                     case "stewed_tatoes" -> 30;
                     default -> 27;
                  };
                  long now = p.level().getGameTime();
                  v.mealEnd = now + ticks;
                  v.briefMotion = new FarmMotionPayload(p.getId(), "", id, "consume", 0, 0, now, ticks);
                  ACTIVE.add(p.getUUID());
                  showMotion(p);
                  sync(p, "", "ate|" + id + "|" + (p.getFoodData().getFoodLevel() - hungerBefore) + "|" + (p.getHealth() - healthBefore));
                  tellStory(p);
                  StoryHooks.ate(p);
               }
            }
         }
      }
   }

   private static void drop(ServerPlayer p, int slot, String id, boolean all) {
      if (!CloverRaceRoll.held(p)) {
         FarmBasket current = basket(p);
         FarmBasket.DropPlan plan = current.dropPlan(slot, id, all);
         if (plan.isEmpty()) {
            sync(p, "", "stale");
         } else if (p.drop(new ItemStack((ItemLike)CloverItems.FARM_FOODS.get(id).get(), plan.totalCount()), true) == null) {
            sync(p, "", "");
         } else {
            for (int place : plan.slots()) {
               current = all ? CloverFarming.FarmSharing.removeSlot(p, current, place) : CloverFarming.FarmSharing.spendOne(p, current, place);
            }

            save(p, current, false);
            sync(p, "", "dropped");
            tellStory(p);
         }
      }
   }

   private static String food(ItemStack stack) {
      Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
      return key.getNamespace().equals("blockclover") && CloverItems.FARM_FOODS.containsKey(key.getPath()) ? key.getPath() : "";
   }

   private static void onPickup(Pre e) {
      ItemEntity item = e.getItemEntity();
      ItemStack stack = item.getItem();
      String id = food(stack);
      if (!id.isEmpty() && e.getPlayer() instanceof ServerPlayer p && !e.canPickup().isFalse() && basket(p).schema() == 1) {
         e.setCanPickup(TriState.FALSE);
         if (!item.hasPickUpDelay() && (item.getTarget() == null || item.getTarget().equals(p.getUUID())) && eligible(p) && !CloverRaceRoll.held(p)) {
            int count = Math.min(stack.getCount(), CloverFarming.FarmSharing.free(p, id));
            if (count <= 0) {
               tellFull(p, id);
            } else {
               p.take(item, count);
               p.awardStat(Stats.ITEM_PICKED_UP.get(stack.getItem()), count);
               p.onItemPickup(item);
               item.setItem(stack.copyWithCount(stack.getCount() - count));
               if (item.getItem().isEmpty()) {
                  item.discard();
               }

               receive(p, id, count);
            }
         }
      }
   }

   public static boolean quickPack(Player player, Slot source) {
      if (source.container == player.getInventory() && source.mayPickup(player)) {
         ItemStack stack = source.getItem();
         String id = food(stack);
         if (!id.isEmpty() && FarmCatalog.items().containsKey(id)) {
            if (player instanceof ServerPlayer p
               && eligible(p)
               && !CloverRaceRoll.held(p)
               && !FoodWheelService.serving(p)
               && visit(p).acceptsRequest(p.level().getGameTime())) {
               int count = Math.min(stack.getCount(), CloverFarming.FarmSharing.free(p, id));
               if (count == 0) {
                  tellFull(p, id);
               } else {
                  ItemStack taken = source.safeTake(count, count, p);
                  if (!taken.isEmpty()) {
                     receive(p, id, taken.getCount());
                  }
               }
            }

            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void onUse(RightClickItem e) {
      ItemStack stack = e.getItemStack();
      String id = food(stack);
      FarmCatalog.Item item = FarmCatalog.items().get(id);
      if (item != null) {
         boolean ingredient = item.kind().equals("ingredient");
         if (ingredient || e.getEntity().isSecondaryUseActive()) {
            if (!e.getLevel().isClientSide() || !ingredient || clientRoom.test(id)) {
               if (e.getEntity() instanceof ServerPlayer p) {
                  if (!eligible(p) || FoodWheelService.serving(p)) {
                     return;
                  }

                  int count = Math.min(stack.getCount(), CloverFarming.FarmSharing.free(p, id));
                  if (count <= 0) {
                     tellFull(p, id);
                  } else {
                     stack.shrink(count);
                     receive(p, id, count);
                  }
               }

               e.setCancellationResult(InteractionResult.SUCCESS);
               e.setCanceled(true);
            }
         }
      }
   }

   private static void receive(ServerPlayer p, String id, int count) {
      save(p, basket(p).withAdded(id, count).basket(), false);
      visit(p).tellFull(p.level().getGameTime());
      sync(p, "", "received");
      tellStory(p);
   }

   public static void setTradedBasket(ServerPlayer p, FarmBasket next) {
      CloverFarming.FarmSharing.clear(p);
      p.setData(CloverAttachments.FARM_BASKET, next);
   }

   public static void basketChanged(ServerPlayer p) {
      sync(p, "", "");
      tellStory(p);
   }

   public static FarmBasket withHarvestSpace(ServerPlayer p, FarmBasket basket) {
      FarmVisit v = visit(p);
      return v.kept > 0 ? basket.withAdded(v.keptCrop, v.kept).basket() : basket;
   }

   private static void tellFull(ServerPlayer p, String id) {
      if (visit(p).tellFull(p.level().getGameTime())) {
         String notice = FarmCatalog.items().get(id).ingredient() ? "basket_full" : "food_full";
         PacketDistributor.sendToPlayer(p, snapshot(p, "", notice), new CustomPacketPayload[0]);
      }
   }

   private static void tellStory(ServerPlayer p) {
      QuestService.goodsChanged(p);
   }

   private static void onTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      Iterator<UUID> iterator = ACTIVE.iterator();

      while (iterator.hasNext()) {
         ServerPlayer p = event.getServer().getPlayerList().getPlayer(iterator.next());
         if (p == null) {
            iterator.remove();
         } else {
            FarmVisit v = visit(p);
            long now = p.level().getGameTime();
            if (v.row != null) {
               tickField(p, v, now);
            }

            if ((v.cook != null || v.screen.equals("stove")) && !nearStove(p)) {
               cancelCook(p);
               boolean list = v.screen.equals("stove");
               if (list) {
                  v.screen = "";
               }

               sync(p, list ? "closed" : "", "approach_stove");
            } else if (v.cook != null) {
               KitchenService.KitchenSession cook = v.cook;
               FightCueOrigin.run(p, () -> KitchenService.tick(p, cook, now));
            }

            if (v.briefMotion != null && v.briefMotion.task().equals("consume") && now >= v.mealEnd) {
               v.briefMotion = null;
               showMotion(p);
            }

            if (v.briefMotion != null && v.briefMotion.task().equals("cook") && now >= v.briefMotion.startTick() + v.briefMotion.ticks()) {
               v.briefMotion = null;
            }

            if (v.offer != null && !CloverFarming.FarmSharing.near(p, other(p, v.offer))) {
               CloverFarming.FarmSharing.clear(p);
            }

            if (!v.active()) {
               iterator.remove();
            }
         }
      }
   }

   private static void tickField(ServerPlayer p, FarmVisit v, long now) {
      Vec3 delta = p.position().subtract(v.row.work().get(1));
      if (!eligible(p)
         || !CloverServerConfig.farmingEnabled()
         || p.level().dimension() != HageWorld.LEVEL
         || delta.x * delta.x + delta.z * delta.z >= 49.0
         || Math.abs(delta.y) >= 2.7) {
         v.leaveRow();
         showMotion(p);
         sync(p, "", "left_row");
      } else if (v.started >= 0L) {
         String id = FarmCatalog.task(v.rotation, v.step);
         FarmCatalog.Task task = FarmCatalog.tasks().get(id);
         int elapsed = (int)(now - v.started);
         int target = elapsed / task.ticks();
         int age = elapsed % task.ticks();
         boolean harvest = id.equals("harvest");
         if (target < task.targets()) {
            if (age == Math.ceil(task.ticks() * 0.28) || id.equals("hoe") && age == Math.ceil(task.ticks() * 0.7)) {
               Vec3 location = (harvest ? v.row.ripe() : v.row.work()).get(target);
               sound(p, location, harvest ? "harvest_" + v.row.crop() : id);
            }
         } else {
            if (!harvest) {
               v.started = -1L;
               v.step++;
            } else {
               FarmBasket current = basket(p);

               int count;
               for (count = 0; count < v.reserve; count++) {
                  FarmBasket after = pack(p, current, v.row.crop(), true);
                  if (after == null) {
                     break;
                  }

                  current = after;
               }

               save(p, current, count > 0);
               String site = v.row.site();
               v.leaveRow();
               sync(p, "", "harvested");
               StoryHooks.farmVisit(p, site);
            }

            showMotion(p);
         }
      }
   }

   private static void forget(ServerPlayer p) {
      FarmVisit v = visit(p);
      CloverFarming.FarmSharing.clear(p);
      v.screen = "";
      cancelCook(p);
      v.leaveRow();
      v.briefMotion = null;
      v.mealEnd = -1L;
      v.lastUse = -1L;
      ACTIVE.remove(p.getUUID());
      showMotion(p);
      stoveGhost(p);
   }

   @Nullable
   private static ServerPlayer other(ServerPlayer p, FarmVisit.Offer offer) {
      UUID id = offer.giver().equals(p.getUUID()) ? offer.receiver() : offer.giver();
      return p.level().getServer().getPlayerList().getPlayer(id);
   }

   static void sound(ServerPlayer p, Vec3 at, String cue) {
      BuiltInRegistries.SOUND_EVENT
         .getOptional(BlockClover.id("farm_" + cue))
         .ifPresent(sound -> p.level().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, 0.8F, 1.0F));
   }

   public static boolean canOfferTo(Player p, Player peer) {
      return peer != p
         && peer.level() == p.level()
         && p.isAlive()
         && peer.isAlive()
         && !p.isSpectator()
         && !peer.isSpectator()
         && p.distanceToSqr(peer) < 28.09
         && CloverFarming.FarmSharing.site(p).equals(CloverFarming.FarmSharing.site(peer));
   }

   private static final class FarmSharing {
      private static boolean near(ServerPlayer p, @Nullable ServerPlayer other) {
         return other != null && CloverFarming.canOfferTo(p, other) && CloverFarming.eligible(p) && CloverFarming.eligible(other);
      }

      private static String site(Player p) {
         if (p.level().dimension() != HageWorld.LEVEL) {
            return "";
         } else if (p.position().distanceToSqr(FarmSites.STAND) < 12.96) {
            return "stove";
         } else {
            String site = "";
            double nearest = 32.49;

            for (FarmSites.Row row : FarmSites.rows()) {
               double d = p.position().distanceToSqr(row.work().get(1));
               if (d < nearest) {
                  nearest = d;
                  site = row.site();
               }
            }

            return site;
         }
      }

      private static int free(ServerPlayer p, String id) {
         FarmVisit v = CloverFarming.visit(p);
         return CloverFarming.basket(p).roomFor(id, v.keptCrop, v.kept);
      }

      private static boolean room(ServerPlayer p, String id) {
         return free(p, id) > 0;
      }

      private static void offer(ServerPlayer p, int slot, String id) {
         List<FarmBasket.Slot> slots = CloverFarming.basket(p).slots();
         if (slot >= 0 && slot < slots.size() && slots.get(slot).item().equals(id)) {
            if (CloverFarming.visit(p).offer != null) {
               CloverFarming.sync(p, "", "existing_offer");
            } else {
               List<ServerPlayer> neighbors = p.level().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(5.3), q -> near(p, q));
               ServerPlayer peer = neighbors.stream().min(Comparator.comparingDouble(q -> p.distanceToSqr(q))).orElse(null);
               if (peer == null) {
                  CloverFarming.sync(p, "", "stand_beside");
               } else if (CloverFarming.visit(peer).offer != null) {
                  CloverFarming.sync(p, "", "existing_offer");
               } else if (!room(peer, id)) {
                  CloverFarming.sync(p, "", "recipient_full");
               } else {
                  FarmVisit.Offer proposal = new FarmVisit.Offer(p.getUUID(), peer.getUUID(), slot, id);
                  CloverFarming.visit(p).offer = proposal;
                  CloverFarming.visit(peer).offer = proposal;
                  CloverFarming.ACTIVE.add(p.getUUID());
                  CloverFarming.ACTIVE.add(peer.getUUID());
                  CloverFarming.sync(p, "", "");
                  CloverFarming.sync(peer, "", "offered");
               }
            }
         }
      }

      private static void clear(ServerPlayer p) {
         FarmVisit.Offer offer = CloverFarming.visit(p).offer;
         if (offer != null) {
            CloverFarming.visit(p).offer = null;
            ServerPlayer peer = CloverFarming.other(p, offer);
            if (peer != null && offer.equals(CloverFarming.visit(peer).offer)) {
               CloverFarming.visit(peer).offer = null;
               CloverFarming.sync(peer, "", "");
            }

            CloverFarming.sync(p, "", "");
         }
      }

      private static void accept(ServerPlayer p) {
         FarmVisit.Offer offer = CloverFarming.visit(p).offer;
         if (offer != null && p.getUUID().equals(offer.receiver())) {
            ServerPlayer peer = CloverFarming.other(p, offer);
            if (near(p, peer) && room(p, offer.item()) && offer.equals(CloverFarming.visit(peer).offer)) {
               FarmBasket from = CloverFarming.basket(peer);
               FarmBasket.SpendResult taken = from.takeOne(offer.slot(), offer.item());
               if (taken == null) {
                  clear(p);
               } else {
                  FarmBasket to = CloverFarming.basket(p).withAdded(offer.item(), 1).basket();
                  CloverFarming.visit(p).offer = null;
                  CloverFarming.visit(peer).offer = null;
                  CloverFarming.save(peer, taken.basket(), false);
                  CloverFarming.save(p, to, false);
                  CloverFarming.sound(p, p.position(), "share");
                  CloverFarming.sync(p, "", "received");
                  CloverFarming.sync(peer, "", "");
                  CloverFarming.tellStory(p);
                  CloverFarming.tellStory(peer);
               }
            } else {
               clear(p);
            }
         }
      }

      private static FarmBasket spendOne(ServerPlayer p, FarmBasket current, int slot) {
         FarmBasket.SpendResult result = current.takeOneAt(slot);
         if (result.removedSlot()) {
            adjustOfferAfterSlotRemoved(p, slot);
         }

         return result.basket();
      }

      private static FarmBasket removeSlot(ServerPlayer p, FarmBasket current, int slot) {
         FarmBasket next = current.removeSlot(slot);
         adjustOfferAfterSlotRemoved(p, slot);
         return next;
      }

      private static void adjustOfferAfterSlotRemoved(ServerPlayer p, int slot) {
         FarmVisit.Offer offer = CloverFarming.visit(p).offer;
         if (offer != null && p.getUUID().equals(offer.giver()) && slot <= offer.slot()) {
            if (slot == offer.slot()) {
               clear(p);
            } else {
               ServerPlayer peer = CloverFarming.other(p, offer);
               if (peer != null && offer.equals(CloverFarming.visit(peer).offer)) {
                  FarmVisit.Offer shifted = new FarmVisit.Offer(offer.giver(), offer.receiver(), offer.slot() - 1, offer.item());
                  CloverFarming.visit(p).offer = shifted;
                  CloverFarming.visit(peer).offer = shifted;
               } else {
                  clear(p);
               }
            }
         }
      }
   }
}
