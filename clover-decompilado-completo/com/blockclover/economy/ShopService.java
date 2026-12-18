package com.blockclover.economy;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverRaceRoll;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class ShopService {
   private static final int COOLDOWN_TICKS = 10;

   private ShopService() {
   }

   public static void register() {
      StoreOrders.packIds();
      NeoForge.EVENT_BUS.addListener(e -> login(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(e -> sendState(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(e -> sendState(e.getEntity()));
   }

   private static void login(Player entity) {
      if (entity instanceof ServerPlayer player) {
         WalletState loaded = Wallet.state(player);
         WalletState settled = settleLogin(player.getUUID(), Wallet.who(player), GrantLedger.of(player.level().getServer()), loaded);
         if (!settled.equals(loaded)) {
            Wallet.set(player, settled);
         }

         StoreOrders.login(player);
         sendState(player);
      }
   }

   static WalletState settleLogin(UUID playerId, String who, GrantLedger ledger, WalletState loaded) {
      WalletState settled = ledger.settle(playerId, loaded);
      if (!settled.equals(loaded)) {
         BlockClover.LOGGER
            .info(
               "Mana Essence: {} received waiting grants {}: {} to {}",
               new Object[]{who, settled.references().subList(loaded.references().size(), settled.references().size()), loaded.premium(), settled.premium()}
            );
      }

      return settled;
   }

   public static void sendState(Player entity) {
      if (entity instanceof ServerPlayer player) {
         RotationRules.State shelf = ShopShelf.today(player.level().getServer());
         PacketDistributor.sendToPlayer(
            player,
            new ShopPayloads.State(OutfitShop.get().offers(shelf.shelf()), RotationRules.secondsLeft(shelf.day(), ShopShelf.now()), Wallet.state(player)),
            new CustomPacketPayload[0]
         );
      }
   }

   static boolean allowRequest(ShopService.RequestLimit limit, int now, boolean spectator, boolean removed) {
      if (!spectator && !removed && now >= limit.nextState) {
         limit.nextState = now + 10;
         return true;
      } else {
         return false;
      }
   }

   public static void request(ShopPayloads.Request request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         ShopService.RequestLimit limit = (ShopService.RequestLimit)player.getData(CloverAttachments.SHOP_LIMIT);
         if (allowRequest(limit, player.level().getServer().getTickCount(), player.isSpectator(), player.isRemoved())) {
            sendState(player);
         }
      }
   }

   public static void buy(ShopPayloads.Buy request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         MinecraftServer server = player.level().getServer();
         ShopService.BuyOutcome outcome = evaluateBuy(
            (ShopService.RequestLimit)player.getData(CloverAttachments.SHOP_LIMIT),
            server.getTickCount(),
            player.isSpectator(),
            player.isRemoved(),
            CloverTaskLock.sceneActive(player),
            CloverRaceRoll.stage(player),
            player.isAlive(),
            OutfitShop.get(),
            Wallet.state(player),
            ShopShelf.today(server).shelf(),
            request.id(),
            request.price(),
            System.currentTimeMillis(),
            Wallet.who(player)
         );
         if (outcome.nextWallet() != null) {
            Wallet.set(player, outcome.nextWallet());
         }

         if (outcome.answer() != null) {
            PacketDistributor.sendToPlayer(player, new ShopPayloads.Answer(request.id(), outcome.answer()), new CustomPacketPayload[0]);
            if (outcome.answer() != OutfitShop.Result.BUSY) {
               sendState(player);
            }
         }
      }
   }

   static ShopService.BuyOutcome evaluateBuy(
      ShopService.RequestLimit limit,
      int now,
      boolean spectator,
      boolean removed,
      boolean sceneActive,
      int rollStage,
      boolean alive,
      OutfitShop shop,
      WalletState wallet,
      List<String> shelf,
      String id,
      int seenPrice,
      long epochMillis,
      String who
   ) {
      ShopService.BuyGate gate = limit.beginBuy(now, !spectator && !removed && !sceneActive && rollStage == 3);
      if (gate != ShopService.BuyGate.ALLOW) {
         return new ShopService.BuyOutcome(gate == ShopService.BuyGate.BUSY ? OutfitShop.Result.BUSY : null, null);
      } else if (!alive) {
         return new ShopService.BuyOutcome(OutfitShop.Result.DEAD, null);
      } else {
         OutfitShop.Result result = shop.check(wallet, shelf, id, seenPrice);
         if (result == OutfitShop.Result.OK) {
            WalletState bought = wallet.bought(id, seenPrice, epochMillis);
            BlockClover.LOGGER
               .info(
                  "Outfit shop: {} bought {} for {} Mana Essence, history time {}: {} to {}",
                  new Object[]{who, id, seenPrice, bought.history().getLast().time(), wallet.premium(), bought.premium()}
               );
            return new ShopService.BuyOutcome(result, bought);
         } else {
            return new ShopService.BuyOutcome(result, null);
         }
      }
   }

   public static enum BuyGate {
      ALLOW,
      BUSY,
      DROP;
   }

   record BuyOutcome(@Nullable OutfitShop.Result answer, @Nullable WalletState nextWallet) {
   }

   public static final class RequestLimit {
      private int nextState = Integer.MIN_VALUE;
      private int nextBuy = Integer.MIN_VALUE;
      private boolean buyBusySent;

      public ShopService.BuyGate beginBuy(int now, boolean ready) {
         if (now < this.nextBuy) {
            if (this.buyBusySent) {
               return ShopService.BuyGate.DROP;
            } else {
               this.buyBusySent = true;
               return ShopService.BuyGate.BUSY;
            }
         } else {
            this.nextBuy = now + 10;
            this.buyBusySent = !ready;
            return ready ? ShopService.BuyGate.ALLOW : ShopService.BuyGate.BUSY;
         }
      }
   }
}
