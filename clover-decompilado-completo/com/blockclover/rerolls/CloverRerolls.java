package com.blockclover.rerolls;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.economy.ShopService;
import com.blockclover.economy.StoreOrders;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.loot.WorldEventRewards;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PagePresentation;
import com.blockclover.network.GrimoireRevealPayload;
import com.blockclover.network.RerollAnswerPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatRules;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverRerolls {
   private static final int GAP_TICKS = 4;
   private static final Map<UUID, Long> LAST = new HashMap<>();
   @Nullable
   private static String nextRoll;

   private CloverRerolls() {
   }

   public static void register() {
      RerollStore.validate();
      NeoForge.EVENT_BUS.addListener(PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && !privateWorld(p.level().getServer()) && !of(p).pending().isEmpty()) {
            sendRoll(p, of(p).pending());
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerLoggedOutEvent.class, e -> LAST.remove(e.getEntity().getUUID()));
   }

   public static RerollState of(Player player) {
      return (RerollState)player.getData(CloverAttachments.REROLLS);
   }

   public static boolean privateWorld(MinecraftServer server) {
      return !server.isDedicatedServer() && server.isSingleplayer() && !server.isPublished();
   }

   public static void set(ServerPlayer player, RerollState state) {
      RerollState before = of(player);
      boolean spent = before.grimoire() > state.grimoire() || before.race() > state.race() || before.status() > state.status();
      if (spent) {
         StoreOrders.spent(player, before, state);
      }

      setFromOrder(player, state);
      if (spent) {
         StoreOrders.retryWaiting(player);
      }
   }

   public static void setFromOrder(ServerPlayer player, RerollState state) {
      player.setData(CloverAttachments.REROLLS, WorldEventRewards.refill(player, state));
   }

   private static boolean idle(ServerPlayer p) {
      QuestState story = QuestService.state(p);
      return p.isAlive()
         && !p.isSpectator()
         && !p.isRemoved()
         && !CloverCeremony.planted(p)
         && (story == null || story.session == null)
         && !CloverRaceRoll.held(p)
         && CloverStats.rollDone(p);
   }

   public static void act(ServerPlayer p, int actionId, int slot, String expect) {
      RerollRules.Action action = RerollRules.Action.byId(actionId);
      if (action != null) {
         if (action != RerollRules.Action.BUY && action != RerollRules.Action.CHOOSE_GRIMOIRE) {
            long now = CloverStats.worldClock(p);
            Long last = LAST.get(p.getUUID());
            if (last != null && now - last < 4L && now >= last) {
               return;
            }

            LAST.put(p.getUUID(), now);
         }

         RerollState s = of(p);
         int[] held = new int[]{-1};
         MinecraftServer server = p.level().getServer();
         boolean allowed = RerollRules.allowedInWorld(privateWorld(server), action, expect)
            && (action != RerollRules.Action.CHOOSE_GRIMOIRE || server.isSingleplayerOwner(p.nameAndId()))
            && (action == RerollRules.Action.BUY || p.isAlive() && !p.isSpectator() && !p.isRemoved());
         RerollRules.Result var10000;
         if (!allowed) {
            var10000 = RerollRules.Result.BUSY;
         } else {
            switch (action) {
               case BUY:
                  var10000 = buy(p, s, expect, slot);
                  break;
               case CHOOSE_GRIMOIRE:
                  var10000 = chooseGrimoire(p, s, slot, expect);
                  break;
               case ROLL_GRIMOIRE:
                  var10000 = rollGrimoire(p, s, held);
                  break;
               case ROLL_RACE:
               case ROLL_STATUS:
                  var10000 = rollStats(p, s, action == RerollRules.Action.ROLL_RACE ? RerollRules.Kind.RACE : RerollRules.Kind.STATUS);
                  break;
               case ACCEPT:
               case STORE:
               case DENY:
                  var10000 = decide(p, s, action, slot, expect);
                  break;
               case BAG_EQUIP:
                  var10000 = bagEquip(p, s, slot);
                  break;
               case BAG_DISCARD:
                  if (!idle(p)) {
                     var10000 = RerollRules.Result.BUSY;
                  } else {
                     RerollState next = RerollRules.discard(s, slot);
                     if (next != null) {
                        set(p, next);
                     }

                     var10000 = next == null ? RerollRules.Result.EMPTY_SLOT : RerollRules.Result.OK;
                  }
                  break;
               default:
                  throw new MatchException(null, null);
            }
         }

         RerollRules.Result result = var10000;
         if (result != null) {
            PlayerStats stats = CloverStats.stats(p);
            PacketDistributor.sendToPlayer(
               p,
               new RerollAnswerPayload(
                  action.ordinal(), result.name().toLowerCase(Locale.ROOT), stats.race(), stats.cls(), result == RerollRules.Result.DUPLICATE ? held[0] : -1
               ),
               new CustomPacketPayload[0]
            );
         }
      }
   }

   @Nullable
   private static RerollRules.Result buy(ServerPlayer p, RerollState state, String id, int seenPrice) {
      WalletState before = Wallet.state(p);
      RerollStore.Purchase purchase = RerollStore.buy(
         (ShopService.RequestLimit)p.getData(CloverAttachments.SHOP_LIMIT),
         p.level().getServer().getTickCount(),
         idle(p) && !CloverTaskLock.sceneActive(p),
         state,
         before,
         id,
         seenPrice,
         System.currentTimeMillis()
      );
      RerollRules.Result result = purchase.answer();
      if (result != null && result != RerollRules.Result.BUSY) {
         if (result == RerollRules.Result.OK) {
            Wallet.set(p, purchase.wallet());
            set(p, purchase.state());
            BlockClover.LOGGER
               .info(
                  "Reroll store: {} ({}) bought {} for {} Mana Essence, history time {}: {} to {}",
                  new Object[]{
                     p.getPlainTextName(),
                     p.getUUID(),
                     id,
                     seenPrice,
                     purchase.wallet().history().getLast().time(),
                     before.premium(),
                     purchase.wallet().premium()
                  }
               );
         }

         ShopService.sendState(p);
         return result;
      } else {
         return result;
      }
   }

   public static void qaNextRoll(@Nullable String book) {
      nextRoll = book;
   }

   private static RerollRules.Result rollGrimoire(ServerPlayer p, RerollState s, int[] held) {
      CloverGrimoires.Book equipped = CloverPlayerGrimoire.owned(p);
      RerollRules.Result check = RerollRules.canRoll(s, RerollRules.Kind.GRIMOIRE, equipped != null);
      if (check == RerollRules.Result.PENDING) {
         sendRoll(p, s.pending());
      }

      if (check != RerollRules.Result.OK) {
         return check;
      } else if (!idle(p)) {
         return RerollRules.Result.BUSY;
      } else {
         String forced = nextRoll;
         nextRoll = null;
         String book = forced != null && CloverGrimoires.book(forced) != null ? forced : CloverCeremony.roll(p).id();
         RerollRules.GrimoireRoll roll = RerollRules.rollGrimoire(s, equipped.id(), book);
         set(p, roll.state());
         held[0] = roll.held();
         boolean duplicate = roll.held() != -2;
         BlockClover.LOGGER
            .info("Rerolls: {} used a Grimoire reroll and rolled {}{}", new Object[]{p.getPlainTextName(), book, duplicate ? " (duplicate)" : ""});
         sendRoll(p, book);
         return duplicate ? RerollRules.Result.DUPLICATE : RerollRules.Result.OK;
      }
   }

   private static RerollRules.Result rollStats(ServerPlayer p, RerollState s, RerollRules.Kind kind) {
      RerollRules.Result check = RerollRules.canRoll(s, kind, true);
      if (check != RerollRules.Result.OK) {
         return check;
      } else if (idle(p) && CloverStats.canRerollStats(p)) {
         set(p, RerollRules.give(s, kind, -1));
         StatRules.Roll roll = kind == RerollRules.Kind.RACE ? CloverStats.reroll(p) : CloverStats.rerollStatus(p);
         CloverStats.recordReset(p);
         BlockClover.LOGGER.info("Rerolls: {} used a {} reroll: {} {}", new Object[]{p.getPlainTextName(), kind, roll.race(), roll.cls()});
         return RerollRules.Result.OK;
      } else {
         return RerollRules.Result.BUSY;
      }
   }

   private static RerollRules.Result decide(ServerPlayer p, RerollState s, RerollRules.Action action, int slot, String expect) {
      if (s.pending().isEmpty()) {
         return RerollRules.Result.NO_PENDING;
      } else {
         RerollRules.Result result = idle(p) && (action != RerollRules.Action.ACCEPT || CloverPages.canChangeBook(p))
            ? RerollRules.Result.OK
            : RerollRules.Result.BUSY;
         RerollRules.Outcome out = result == RerollRules.Result.OK ? RerollRules.decide(s, action, slot, expect) : null;
         if (out == null) {
            sendRoll(p, s.pending());
            return result == RerollRules.Result.OK ? RerollRules.Result.NO_SLOT : result;
         } else {
            if (action == RerollRules.Action.STORE) {
               BlockClover.LOGGER
                  .info(
                     "Rerolls: {} stored {} in bag slot {}{}",
                     new Object[]{p.getPlainTextName(), s.pending(), slot + 1, expect.isEmpty() ? "" : ", over " + expect + " (lost)"}
                  );
            }

            apply(p, out);
            if (action == RerollRules.Action.ACCEPT && out.equip() != null && CloverGrimoires.book(out.equip()) != null) {
               PagePresentation.accepted(p, out.equip());
            }

            return RerollRules.Result.OK;
         }
      }
   }

   private static RerollRules.Result bagEquip(ServerPlayer p, RerollState s, int slot) {
      if (idle(p) && CloverPages.canChangeBook(p)) {
         CloverGrimoires.Book equipped = CloverPlayerGrimoire.owned(p);
         RerollRules.Outcome out = RerollRules.bagEquip(s, slot, equipped == null ? "" : equipped.id());
         if (out == null) {
            return RerollRules.Result.EMPTY_SLOT;
         } else {
            apply(p, out);
            return RerollRules.Result.OK;
         }
      } else {
         return RerollRules.Result.BUSY;
      }
   }

   private static RerollRules.Result chooseGrimoire(ServerPlayer p, RerollState s, int slot, String book) {
      CloverGrimoires.Book equipped = CloverPlayerGrimoire.owned(p);
      if (equipped == null) {
         return RerollRules.Result.NO_BOOK;
      } else if (slot != -1) {
         return RerollRules.Result.BUSY;
      } else {
         RerollRules.Outcome out = RerollRules.chooseGrimoire(s, equipped.id(), book);
         if (out != null && CloverGrimoires.book(book) != null && idle(p) && CloverPages.canChangeBook(p)) {
            apply(p, out);
            return RerollRules.Result.OK;
         } else {
            return RerollRules.Result.BUSY;
         }
      }
   }

   private static void apply(ServerPlayer p, RerollRules.Outcome out) {
      if (!out.state().equals(of(p))) {
         set(p, out.state());
      }

      if (out.equip() != null && CloverGrimoires.book(out.equip()) != null) {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(RerollRules.replaceFirst(CloverPlayerGrimoire.of(p).books(), out.equip())));
         CloverPages.refresh(p);
         CloverStats.grimoireChanged(p);
      }
   }

   private static void sendRoll(ServerPlayer p, String id) {
      if (CloverGrimoires.book(id) != null) {
         double chance = GrimoirePoolRules.tierChanceForBook(id, CloverCeremony.rarityWeights());
         PacketDistributor.sendToPlayer(p, GrimoireRevealPayload.forPlayer(p, id, chance, true), new CustomPacketPayload[0]);
      }
   }
}
