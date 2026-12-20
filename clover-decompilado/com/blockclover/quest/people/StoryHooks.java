package com.blockclover.quest.people;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.ceremony.GrimoirePoolRules.Entry;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.FarmBasket.Slot;
import com.blockclover.farming.FarmCatalog.Item;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverGrimoires.Book;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestWaypoints;
import com.blockclover.quest.site.Errands;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

public final class StoryHooks {
   private static final String TOWER = "tower";
   public static final String FOUR_LEAF = "grimoire.four_leaf";
   public static final String FIVE_LEAF = "grimoire.five_leaf";
   private static final String ANTI_MAGIC = "grimoire.anti_magic";
   private static final String BOOK = "grimoire.book.";

   private StoryHooks() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            if (e.getItem().has(DataComponents.FOOD)) {
               ate(player);
            }

            if (Errands.isTrackedGood(e.getItem())) {
               QuestService.markGoodsDirty(player);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player && !player.isSpectator() && QuestWaypoints.isBunk(e.getLevel(), e.getPos()) && started(player)) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            if (e.getHand() == InteractionHand.MAIN_HAND) {
               QuestService.rest(player);
            }
         }
      });
   }

   private static boolean started(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      return state != null && state.started;
   }

   private static boolean on(ServerPlayer player, Predicate<QuestData.Step> kind) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      if (state != null && data != null && state.started) {
         for (QuestData.Quest q : QuestRules.activeQuests(data, state)) {
            QuestData.Step step = QuestRules.currentStep(data, state, q.id);
            if (step != null && kind.test(step)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   static void poll(ServerPlayer player) {
      if (onStepType(player, "ceremony_received") && hasGrimoire(player)) {
         received(player);
      }

      if (onStepType(player, "spend_points") && CloverStats.stats(player).unspent(CloverStats.table()) <= 0) {
         spentPoints(player);
      }
   }

   private static boolean onStepType(ServerPlayer player, String type) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      return state != null && state.started && data != null && data.hasActiveStep(state, type);
   }

   public static void farmVisit(ServerPlayer player, String site) {
      QuestService.goodsChanged(player);
      QuestService.event(player, "farm_visit", null, farmGrimoire(player), farmPlace(site, QuestLoader.data()));
   }

   public static boolean farmGrimoire(Player player) {
      return CloverPlayerGrimoire.equipped(player) != null || player.getOffhandItem().getItem() instanceof CloverGrimoireItem;
   }

   static String farmPlace(String site, QuestData data) {
      return site.equals("f_se1") ? "farmstead" : (data != null && data.place(site) != null ? site : null);
   }

   public static void cooked(ServerPlayer player, String dish) {
      QuestService.goodsChanged(player);
      if (!QuestService.event(player, "cook", dish, false, "stove")) {
         QuestService.cookedEarly(player, dish);
      }
   }

   public static int spareSlot(ServerPlayer player, String crop, FarmBasket basket) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      String spare = state != null && data != null && state.started ? QuestRules.spareCrop(data, state, crop, QuestRules.held(data, basket.portions())) : null;
      if (spare == null) {
         return -1;
      } else {
         int best = -1;
         int bestCount = Integer.MAX_VALUE;

         for (int i = basket.slots().size() - 1; i >= 0; i--) {
            Slot s = basket.slots().get(i);
            if (s.item().equals(spare) && s.count() < bestCount) {
               best = i;
               bestCount = s.count();
            }
         }

         return best;
      }
   }

   public static void ate(ServerPlayer player) {
      QuestService.event(player, "eat", null);
   }

   public static boolean wantsMeal(ServerPlayer player) {
      FarmBasket basket = (FarmBasket)player.getData(CloverAttachments.FARM_BASKET);
      return on(player, s -> s.type.equals("eat") || s.type.equals("cook") && s.dish != null && basket.roomFor(s.dish) == 0);
   }

   public static boolean mealStep(ServerPlayer player) {
      return on(player, s -> s.type.equals("eat"));
   }

   static boolean moreBread(ServerPlayer player, String npc) {
      if (on(player, s -> npc.equals(s.feeder()))
         && !player.getInventory().contains(s -> s.has(DataComponents.FOOD))
         && !((FarmBasket)player.getData(CloverAttachments.FARM_BASKET)).portions().stream().anyMatch(id -> {
            Item food = FarmCatalog.items().get(id);
            return food != null && food.hunger() > 0;
         })) {
         Errands.give(player, "hearth_flatbread");
         QuestService.goodsChanged(player);
         PacketDistributor.sendToPlayer(
            player,
            new QuestNoticesPayload(
               List.of(new QuestState.Notice("said", "blockclover.prelude.bread.more", null, null, null, "blockclover.prelude.npc." + npc, 0L, 0))
            ),
            new CustomPacketPayload[0]
         );
         return true;
      } else {
         return false;
      }
   }

   public static void spentPoints(ServerPlayer player) {
      QuestService.event(player, "spend_points", null);
   }

   public static boolean hasGrimoire(ServerPlayer player) {
      return CloverPlayerGrimoire.owned(player) != null
         || CloverCeremony.progress(player).received()
         || player.getInventory().contains(s -> s.getItem() instanceof CloverGrimoireItem);
   }

   public static int grimoireLeaf(ServerPlayer player) {
      CeremonyProgress award = CloverCeremony.extraAward(player);
      CeremonyProgress ceremony = CloverCeremony.progress(player);
      String book = activeBookId(player, award, ceremony);
      int leaf = leafOfBook(book);
      if (leaf > 0) {
         return leaf;
      } else if (award != null && award.received() && CeremonyProgress.validLeaf(award.leaf())) {
         return award.leaf();
      } else {
         return ceremony.received() && CeremonyProgress.validLeaf(ceremony.leaf()) ? ceremony.leaf() : 0;
      }
   }

   static int leafOfBook(String book) {
      if (book != null && !book.isEmpty()) {
         Entry entry = GrimoirePoolRules.entry(book);
         if (entry != null) {
            return entry.leaf();
         } else if ("asta".equals(book)) {
            return 5;
         } else if ("yuno".equals(book)) {
            return 4;
         } else {
            return "hage_three_leaf".equals(book) ? 3 : 3;
         }
      } else {
         return 0;
      }
   }

   private static String activeBookId(ServerPlayer player, CeremonyProgress award, CeremonyProgress ceremony) {
      Book equipped = CloverPlayerGrimoire.equipped(player);
      String book = equipped != null ? equipped.id() : (award != null && award.received() && !award.book().isEmpty() ? award.book() : null);

      for (int i = 0; i < player.getInventory().getContainerSize() && book == null; i++) {
         if (player.getInventory().getItem(i).getItem() instanceof CloverGrimoireItem item) {
            book = item.book().id();
         }
      }

      if (book == null && ceremony.received() && !ceremony.book().isEmpty()) {
         book = ceremony.book();
      }

      return book;
   }

   public static void bookFlags(ServerPlayer player, QuestState state) {
      CeremonyProgress award = CloverCeremony.extraAward(player);
      CeremonyProgress ceremony = CloverCeremony.progress(player);
      String book = activeBookId(player, award, ceremony);
      int leaf = leafOfBook(book);
      if (leaf == 0 && award != null && award.received() && CeremonyProgress.validLeaf(award.leaf())) {
         leaf = award.leaf();
      }

      if (leaf == 0 && ceremony.received() && CeremonyProgress.validLeaf(ceremony.leaf())) {
         leaf = ceremony.leaf();
      }

      if (book != null || leaf != 0) {
         boolean wantFour = leaf == 4;
         boolean wantFive = leaf == 5;
         boolean wantAntiMagic = "asta".equals(book) || wantFive;
         boolean bookMatches = book == null || state.flags.getOrDefault("grimoire.book." + book, false);
         boolean leafMatches = state.flags.getOrDefault("grimoire.four_leaf", false) == wantFour
            && state.flags.getOrDefault("grimoire.five_leaf", false) == wantFive
            && state.flags.getOrDefault("grimoire.anti_magic", false) == wantAntiMagic;
         if (!bookMatches || !leafMatches) {
            if (book != null) {
               state.flags.keySet().removeIf(k -> k.startsWith("grimoire.book."));
               state.flags.put("grimoire.book." + book, true);
            }

            if (wantFour) {
               state.flags.put("grimoire.four_leaf", true);
            } else {
               state.flags.remove("grimoire.four_leaf");
            }

            if (wantFive) {
               state.flags.put("grimoire.five_leaf", true);
            } else {
               state.flags.remove("grimoire.five_leaf");
            }

            if (wantAntiMagic) {
               state.flags.put("grimoire.anti_magic", true);
            } else {
               state.flags.remove("grimoire.anti_magic");
            }
         }
      }
   }

   public static void received(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      if (state != null) {
         bookFlags(player, state);
         CeremonyProgress ceremony = CloverCeremony.progress(player);
         boolean five = ceremony.received()
            ? ceremony.leaf() == 5
            : player.getInventory().contains(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().equals(CeremonyProgress.item(5)));
         if (five) {
            state.flags.put("grimoire.anti_magic", true);
            state.flags.put("grimoire.five_leaf", true);
            state.flags.remove("grimoire.four_leaf");
         } else if (ceremony.received() && ceremony.leaf() == 4) {
            state.flags.put("grimoire.four_leaf", true);
            state.flags.remove("grimoire.five_leaf");
            state.flags.remove("grimoire.anti_magic");
         }
      }

      QuestService.event(player, "ceremony_received", null, false, "tower");
   }
}
