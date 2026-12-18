package com.blockclover.economy;

import com.blockclover.BlockClover;
import com.blockclover.admin.AdminEvents;
import com.blockclover.registry.CloverAttachments;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class Wallet {
   public static final long MAX_GRANT = 1000000000L;

   private Wallet() {
   }

   public static long premium(ServerPlayer player) {
      return state(player).premium();
   }

   public static long yule(ServerPlayer player) {
      return 0L;
   }

   public static WalletState state(ServerPlayer player) {
      return (WalletState)player.getData(CloverAttachments.WALLET);
   }

   public static void set(ServerPlayer player, WalletState state) {
      WalletState before = state(player);
      player.setData(CloverAttachments.WALLET, state);
      AdminEvents.wallet(player, before, state);
   }

   public static Wallet.Grant grantPremium(MinecraftServer server, UUID id, long amount, String source, String reference) {
      if (amount >= 1L && amount <= 1000000000L && source.length() <= 64 && reference.length() <= 128) {
         GrantLedger ledger = GrantLedger.of(server);
         ServerPlayer player = server.getPlayerList().getPlayer(id);
         String playerWho = player != null ? who(player) : who(server.services().nameToIdCache().get(id).<String>map(NameAndId::name).orElse("?"), id);
         Wallet.GrantOutcome outcome = evaluateGrant(
            ledger, id, amount, source, reference, player != null ? state(player) : null, playerWho, System.currentTimeMillis()
         );
         if (outcome.ledgerChanged()) {
            server.overworld().getDataStorage().scheduleSave();
         }

         if (player != null && outcome.nextWallet() != null) {
            set(player, outcome.nextWallet());
            ShopService.sendState(player);
         }

         return outcome.result();
      } else {
         return Wallet.Grant.REFUSED;
      }
   }

   static Wallet.GrantOutcome evaluateGrant(
      GrantLedger ledger, UUID id, long amount, String source, String reference, @Nullable WalletState onlineWallet, String playerWho, long time
   ) {
      if (amount >= 1L && amount <= 1000000000L && source.length() <= 64 && reference.length() <= 128) {
         String key = reference.isEmpty() ? UUID.randomUUID().toString() : reference;
         if (!ledger.waiting(id, key) && (onlineWallet == null || !onlineWallet.applied(key))) {
            WalletState.Entry entry = new WalletState.Entry(time, "grant", amount, source, key);
            ledger.add(id, entry);
            if (onlineWallet == null) {
               BlockClover.LOGGER
                  .info(
                     "Mana Essence: {} granted to {} by {}, reference {}: offline, {}",
                     new Object[]{
                        amount,
                        playerWho,
                        source,
                        key,
                        reference.isEmpty() ? "waits for login" : "settled at login, where a reference the save already has is not paid again"
                     }
                  );
               return new Wallet.GrantOutcome(Wallet.Grant.QUEUED, null, true);
            } else {
               WalletState next = onlineWallet.with(entry);
               BlockClover.LOGGER
                  .info(
                     "Mana Essence: {} granted to {} by {}, reference {}: {} to {}",
                     new Object[]{amount, playerWho, source, key, onlineWallet.premium(), next.premium()}
                  );
               return new Wallet.GrantOutcome(Wallet.Grant.APPLIED, next, true);
            }
         } else {
            return new Wallet.GrantOutcome(Wallet.Grant.DUPLICATE, null, false);
         }
      } else {
         return new Wallet.GrantOutcome(Wallet.Grant.REFUSED, null, false);
      }
   }

   static String who(Player player) {
      return who(player.getPlainTextName(), player.getUUID());
   }

   static String who(String name, UUID id) {
      return name + " (" + id + ")";
   }

   public static void correct(ServerPlayer player, String kind, long balance, String source) {
      MinecraftServer server = player.level().getServer();
      Wallet.CorrectOutcome outcome = evaluateCorrect(
         GrantLedger.of(server), player.getUUID(), who(player), state(player), kind, balance, source, System.currentTimeMillis()
      );
      set(player, outcome.nextWallet());
      if (outcome.ledgerChanged()) {
         server.overworld().getDataStorage().scheduleSave();
      }

      ShopService.sendState(player);
   }

   static Wallet.CorrectOutcome evaluateCorrect(
      GrantLedger ledger, UUID id, String playerWho, WalletState wallet, String kind, long balance, String source, long time
   ) {
      long nextBalance = Math.max(0L, balance);
      long delta = nextBalance - wallet.premium();
      WalletState next = wallet.with(new WalletState.Entry(time, kind, delta, source, ""));
      boolean ledgerChanged = delta < 0L && ledger.revoke(id, -delta);
      BlockClover.LOGGER.info("Mana Essence: {} {} by {}, {} to {}", new Object[]{kind, playerWho, source, wallet.premium(), next.premium()});
      return new Wallet.CorrectOutcome(next, ledgerChanged);
   }

   record CorrectOutcome(WalletState nextWallet, boolean ledgerChanged) {
   }

   public static enum Grant {
      APPLIED,
      QUEUED,
      DUPLICATE,
      REFUSED;
   }

   record GrantOutcome(Wallet.Grant result, @Nullable WalletState nextWallet, boolean ledgerChanged) {
   }
}
