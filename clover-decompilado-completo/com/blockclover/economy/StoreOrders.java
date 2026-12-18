package com.blockclover.economy;

import com.blockclover.BlockClover;
import com.blockclover.admin.AdminEvents;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class StoreOrders {
   private static final String K = "blockclover.store.";
   private static final Pattern ORDER_ID = Pattern.compile("[A-Za-z0-9_.:-]{1,128}");

   private StoreOrders() {
   }

   public static Set<String> packIds() {
      return StoreOrder.packIds();
   }

   public static StoreOrders.Reply essence(MinecraftServer server, UUID player, long amount, String id) {
      return issue(server, player, "", amount, id);
   }

   public static StoreOrders.Reply pack(MinecraftServer server, UUID player, String pack, String id) {
      return issue(server, player, pack, 0L, id);
   }

   private static StoreOrders.Reply issue(MinecraftServer server, UUID player, String pack, long amount, String id) {
      if (!ORDER_ID.matcher(id).matches()) {
         return refused("bad_id");
      } else {
         GrantLedger ledger = GrantLedger.of(server);
         if (ledger.order(id) != null) {
            return duplicate(id);
         } else {
            StoreOrder order = StoreOrder.quote(id, player, System.currentTimeMillis(), pack, amount);
            if (order == null) {
               return refused("bad_item");
            } else {
               return !ledger.submit(order) ? duplicate(id) : schedule(server, ledger, order);
            }
         }
      }
   }

   public static StoreOrders.Reply revoke(MinecraftServer server, String id) {
      if (!ORDER_ID.matcher(id).matches()) {
         return refused("bad_id");
      } else {
         GrantLedger ledger = GrantLedger.of(server);
         if (ledger.order(id) == null) {
            return refused("unknown_order");
         } else {
            StoreOrder order = ledger.reverse(id, System.currentTimeMillis());
            return order == null ? duplicate(id) : schedule(server, ledger, order);
         }
      }
   }

   private static StoreOrders.Reply refused(String reason) {
      return new StoreOrders.Reply(Wallet.Grant.REFUSED, Component.translatable("blockclover.store." + reason));
   }

   private static StoreOrders.Reply duplicate(String id) {
      return new StoreOrders.Reply(Wallet.Grant.DUPLICATE, Component.translatable("blockclover.store.duplicate", new Object[]{id}));
   }

   private static StoreOrders.Reply schedule(MinecraftServer server, GrantLedger ledger, StoreOrder order) {
      server.overworld().getDataStorage().scheduleSave();
      ServerPlayer player = server.getPlayerList().getPlayer(order.player());
      if (player != null) {
         StoreOrders.Reply reply = deliver(ledger, player, order);
         if (reply != null) {
            ShopService.sendState(player);
            return reply;
         }
      }

      log(order, "QUEUED", order.contents(), player == null ? "offline" : "waiting for space");
      String reason = order.revoked() != 0L ? "queued_refund" : (player == null ? "queued" : "waiting");
      return new StoreOrders.Reply(
         Wallet.Grant.QUEUED, Component.translatable("blockclover.store." + reason, new Object[]{order.id(), order.player().toString()})
      );
   }

   public static void login(ServerPlayer player) {
      GrantLedger ledger = GrantLedger.of(player.level().getServer());
      List<StoreOrder> pending = ledger.pending(player.getUUID());

      for (StoreOrder order : pending) {
         if (order.revoked() != 0L) {
            deliver(ledger, player, order);
         }
      }

      for (StoreOrder orderx : pending) {
         if (orderx.revoked() == 0L) {
            deliver(ledger, player, orderx);
         }
      }
   }

   public static void spent(ServerPlayer player, RerollState before, RerollState after) {
      WalletState wallet = Wallet.state(player);
      WalletState next = wallet.spentRolls(
         Math.max(0, before.grimoire() - after.grimoire()), Math.max(0, before.race() - after.race()), Math.max(0, before.status() - after.status())
      );
      if (next != wallet) {
         Wallet.set(player, next);
      }
   }

   public static void retryWaiting(ServerPlayer player) {
      if (!GrantLedger.of(player.level().getServer()).pending(player.getUUID()).isEmpty()) {
         login(player);
         ShopService.sendState(player);
      }
   }

   @Nullable
   private static StoreOrders.Reply deliver(GrantLedger ledger, ServerPlayer player, StoreOrder order) {
      WalletState wallet = Wallet.state(player);
      if (order.settled(wallet)) {
         ledger.delivered(order);
         return duplicate(order.id());
      } else {
         RerollState stock = CloverRerolls.of(player);
         StoreOrder.Delivery result = order.apply(wallet, stock, System.currentTimeMillis());
         if (result == null) {
            return null;
         } else {
            boolean refund = order.revoked() != 0L;
            StoreGrant actual = result.actual();
            Wallet.set(player, result.wallet());
            if (!stock.equals(result.stock())) {
               CloverRerolls.setFromOrder(player, result.stock());
            }

            ledger.delivered(order);
            if (refund && !actual.outfit().isEmpty()) {
               StoreOutfits.removed(player, actual.outfit());
            }

            boolean swapped = !refund && !order.contents().outfit().isEmpty() && actual.outfit().isEmpty();
            String action = result.cancelled() ? "cancelled" : (refund ? "refunded" : (swapped ? "compensated" : "delivered"));
            log(order, "APPLIED", actual, Wallet.who(player) + " " + action);
            if (!result.cancelled()) {
               AdminEvents.pack(player, actual, refund);
               String name = order.pack().isEmpty() ? "blockclover.economy.premium" : "blockclover.store.pack." + order.pack();
               QuestState.Notice notice = new QuestState.Notice(refund ? "store_revoke" : "store_grant", name, null, null, null, null, actual.essence(), 0);
               PacketDistributor.sendToPlayer(player, new QuestNoticesPayload(List.of(notice)), new CustomPacketPayload[0]);
            }

            MutableComponent detail = Component.translatable(
               "blockclover.store." + action,
               new Object[]{
                  order.id(),
                  order.player().toString(),
                  actual.essence(),
                  actual.grimoire(),
                  actual.race(),
                  actual.status(),
                  actual.outfit().isEmpty() ? "-" : actual.outfit(),
                  order.contents().outfit()
               }
            );
            return new StoreOrders.Reply(Wallet.Grant.APPLIED, detail);
         }
      }
   }

   private static void log(StoreOrder order, String status, StoreGrant contents, String detail) {
      BlockClover.LOGGER
         .info(
            "Store {} time={} player={} order={} product={} revoke={} contents={} ({})",
            new Object[]{
               status,
               System.currentTimeMillis(),
               order.player(),
               order.id(),
               order.pack().isEmpty() ? "essence" : order.pack(),
               order.revoked() != 0L,
               contents,
               detail
            }
         );
   }

   public record Reply(Wallet.Grant status, Component detail) {
   }
}
