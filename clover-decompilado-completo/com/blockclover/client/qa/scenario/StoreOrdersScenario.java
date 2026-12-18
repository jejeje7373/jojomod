package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.qa.TradeQaPeer;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.rcon.RconConsoleSource;

public final class StoreOrdersScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final UUID buyer = UUID.randomUUID();
   private final String name = "Order_" + this.buyer.toString().substring(0, 8);
   private final String prefix = "qa:" + UUID.randomUUID() + "-";
   private static final List<StoreOrdersScenario.Pack> PACKS = List.of(
      new StoreOrdersScenario.Pack("mage", 2, 0, 2, "drouot_tower_keeper", 800L),
      new StoreOrdersScenario.Pack("royal_knight", 5, 0, 5, "klaus_golden_dawn", 800L),
      new StoreOrdersScenario.Pack("devil", 10, 10, 0, "", 0L),
      new StoreOrdersScenario.Pack("wizard_king", 15, 12, 12, "julius", 3600L)
   );

   @Override
   public String description() {
      return "Store console orders, offline delivery, retries, outfit compensation, revocations and owner notices";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("queue_and_cancel_offline", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, host -> {
         MinecraftServer server = host.level().getServer();
         HageQa.result(log, "buyer_offline", server.getPlayerList().getPlayer(this.buyer) == null, this.buyer.toString());

         for (StoreOrdersScenario.Pack pack : PACKS) {
            String queued = "pack " + this.buyer + " " + pack.id() + " " + this.prefix + "offline-" + pack.id();
            rcon(log, server, Wallet.Grant.QUEUED, queued);
            rcon(log, server, Wallet.Grant.DUPLICATE, queued);
         }

         rcon(log, server, Wallet.Grant.REFUSED, "essence " + this.buyer + " 0 " + this.prefix + "invalid");
         command(server, "essence " + this.buyer + " 137 " + this.prefix + "credit");
         command(server, "pack " + this.buyer + " mage " + this.prefix + "cancel");
         command(server, "revoke " + this.prefix + "cancel");
         return null;
      }));
      script.action("save_orders", ANY, 0.5F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("server_stopped", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "reopen_world",
         ANY,
         1.0F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor("server_ready", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && mc.getSingleplayerServer() != null);
      script.action("login_and_online_orders", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, host -> {
         try (TradeQaPeer peer = TradeQaPeer.spawn(host, this.buyer, this.name, "commoner", 2.0)) {
            ServerPlayer player = peer.player();

            try {
               this.orders(player, log);
            } finally {
               Wallet.set(player, WalletState.EMPTY);
               player.setData(CloverAttachments.REROLLS, RerollState.NONE);
            }
         }

         HageQa.result(log, "buyer_disconnected", host.level().getServer().getPlayerList().getPlayer(this.buyer) == null, this.name);
         return null;
      }));
      script.done(ANY, 0.1F);
   }

   private void orders(ServerPlayer player, ClientAudit.Script log) {
      MinecraftServer server = player.level().getServer();
      expect(log, player, "saved_orders_settled_once", 137L, 32, 22, 19, "drouot_tower_keeper", "klaus_golden_dawn", "julius");
      retry(log, player, "essence " + this.buyer + " 137 " + this.prefix + "credit");

      for (StoreOrdersScenario.Pack pack : PACKS) {
         String id = this.prefix + "offline-" + pack.id();
         retry(log, player, "pack " + this.name + " " + pack.id() + " " + id);
         command(server, "revoke " + id);
      }

      expect(log, player, "revoke_leaves_other_orders", 137L, 0, 0, 0);
      command(server, "revoke " + this.prefix + "credit");
      expect(log, player, "credit_revoked", 0L, 0, 0, 0);
      final ArrayList<QuestState.Notice> notices = new ArrayList<>();
      Channel channel = player.connection.getConnection().channel();
      var probe = new ChannelOutboundHandlerAdapter() {
         {
            Objects.requireNonNull(StoreOrdersScenario.this);
         }

         public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            if (msg instanceof ClientboundCustomPayloadPacket packet && packet.payload() instanceof QuestNoticesPayload payload) {
               for (QuestState.Notice n : payload.notices()) {
                  if (n.kind().startsWith("store_")) {
                     notices.add(n);
                  }
               }
            }

            super.write(ctx, msg, promise);
         }
      };
      channel.eventLoop().submit(() -> channel.pipeline().addLast(new ChannelHandler[]{probe})).syncUninterruptibly();

      try {
         String credit = "essence " + this.name + " 241 " + this.prefix + "online";
         rcon(log, server, Wallet.Grant.APPLIED, credit);
         expect(log, player, "online_credit", 241L, 0, 0, 0);
         retry(log, player, credit);
         command(server, "revoke " + this.prefix + "online");
         expect(log, player, "online_credit_revoked", 0L, 0, 0, 0);
         retry(log, player, "revoke " + this.prefix + "online");
         retry(log, player, credit);

         for (StoreOrdersScenario.Pack pack : PACKS) {
            this.pack(player, log, pack);
         }
      } finally {
         channel.eventLoop().submit(() -> channel.pipeline().remove(probe)).syncUninterruptibly();
      }

      receipts(log, notices, "blockclover.economy.premium", List.of(241L));

      for (StoreOrdersScenario.Pack pack : PACKS) {
         receipts(log, notices, "blockclover.store.pack." + pack.id(), pack.outfit().isEmpty() ? List.of(0L) : List.of(0L, pack.compensation()));
      }
   }

   private void pack(ServerPlayer player, ClientAudit.Script log, StoreOrdersScenario.Pack pack) {
      MinecraftServer server = player.level().getServer();
      String id = this.prefix + pack.id();
      String first = "pack " + this.name + " " + pack.id() + " " + id;
      command(server, first);
      expect(log, player, pack.id(), 0L, pack.grimoire(), pack.race(), pack.status(), pack.outfit());
      retry(log, player, first);
      if (!pack.outfit().isEmpty()) {
         rcon(
            log,
            server,
            Wallet.Grant.APPLIED,
            "pack " + this.buyer + " " + pack.id() + " " + id + "-second",
            id + "-second",
            pack.outfit(),
            pack.compensation() + " Mana Essence"
         );
         expect(log, player, pack.id() + "_owned", pack.compensation(), pack.grimoire() * 2, pack.race() * 2, pack.status() * 2, pack.outfit());
         command(server, "revoke " + id + "-second");
         expect(log, player, pack.id() + "_keeps_original", 0L, pack.grimoire(), pack.race(), pack.status(), pack.outfit());
      }

      command(server, "revoke " + id);
      expect(log, player, pack.id() + "_revoked", 0L, 0, 0, 0);
   }

   private static void command(MinecraftServer server, String args) {
      int result = execute(server.createCommandSourceStack().withSuppressedOutput(), args);
      if (result != 1) {
         throw new IllegalStateException("clover store " + args + " returned " + result);
      }
   }

   private static void rcon(ClientAudit.Script log, MinecraftServer server, Wallet.Grant expected, String args, String... details) {
      RconConsoleSource console = new RconConsoleSource(server);
      int result = execute(console.createCommandSourceStack(), args);
      String reply = console.getCommandResponse().strip();
      HageQa.result(
         log,
         "rcon_" + expected,
         result == (expected == Wallet.Grant.REFUSED ? 0 : 1) && reply.startsWith(expected.name() + " ") && Arrays.stream(details).allMatch(reply::contains),
         "result=" + result + " reply=" + reply
      );
   }

   private static int execute(CommandSourceStack source, String args) {
      String line = "clover store " + args;

      try {
         return source.getServer().getCommands().getDispatcher().execute(line, source);
      } catch (CommandSyntaxException var4) {
         throw new IllegalStateException(line, var4);
      }
   }

   private static void retry(ClientAudit.Script log, ServerPlayer player, String args) {
      WalletState wallet = Wallet.state(player);
      RerollState rolls = CloverRerolls.of(player);
      command(player.level().getServer(), args);
      HageQa.result(log, "retry_unchanged", wallet.equals(Wallet.state(player)) && rolls.equals(CloverRerolls.of(player)), args);
   }

   private static void expect(ClientAudit.Script log, ServerPlayer player, String label, long essence, int grimoire, int race, int status, String... outfits) {
      WalletState wallet = Wallet.state(player);
      RerollState inventory = CloverRerolls.of(player);
      List<String> expected = Arrays.stream(outfits).filter(id -> !id.isEmpty()).toList();
      HageQa.result(
         log,
         label,
         wallet.premium() == essence
            && wallet.yule() == 0L
            && wallet.owned().size() == expected.size()
            && wallet.owned().containsAll(expected)
            && inventory.equals(new RerollState(grimoire, race, status, false, 0, List.of(), "")),
         "essence=" + wallet.premium() + " outfits=" + wallet.owned() + " rolls=" + inventory
      );
   }

   private static void receipts(ClientAudit.Script log, List<QuestState.Notice> notices, String key, List<Long> expected) {
      List<Long> grants = notices.stream().filter(n -> key.equals(n.key()) && n.kind().equals("store_grant")).map(QuestState.Notice::amount).toList();
      List<Long> removed = notices.stream().filter(n -> key.equals(n.key()) && n.kind().equals("store_revoke")).map(QuestState.Notice::amount).toList();
      HageQa.result(
         log, "owner_receipts", grants.equals(expected) && removed.equals(expected.reversed()), key + " grants=" + grants + " revocations=" + removed
      );
   }

   private record Pack(String id, int grimoire, int race, int status, String outfit, long compensation) {
   }
}
