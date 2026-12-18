package com.blockclover.qa;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.nio.NioSocketChannel;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.UnconfiguredPipelineHandler.Inbound;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jspecify.annotations.Nullable;

final class LoadClientConnection extends Connection {
   private final Channel receiver;
   private final LongAdder received = new LongAdder();
   private int teleport = -1;
   private int batches;
   private Long keepAlive;
   @Nullable
   Consumer<Packet<?>> observe;

   private LoadClientConnection(Channel receiver) {
      super(PacketFlow.SERVERBOUND);
      this.receiver = receiver;
   }

   static LoadClientConnection open(MinecraftServer server, ServerSocketChannel acceptor) throws IOException {
      EventLoopGroup loops = EventLoopGroupHolder.remote(false).eventLoopGroup();
      SocketChannel outgoing = SocketChannel.open(acceptor.getLocalAddress());
      NioSocketChannel inbound = new NioSocketChannel(acceptor.accept());
      NioSocketChannel sink = new NioSocketChannel(outgoing);
      final LoadClientConnection link = new LoadClientConnection(sink);

      try {
         sink.pipeline().addLast(new ChannelHandler[]{new SimpleChannelInboundHandler<ByteBuf>() {
            protected void channelRead0(ChannelHandlerContext ctx, ByteBuf bytes) {
               link.received.add(bytes.readableBytes());
            }
         }});
         loops.register(sink).syncUninterruptibly();
         Connection.configureSerialization(inbound.pipeline(), PacketFlow.SERVERBOUND, false, null);
         inbound.pipeline().replace("decoder", "inbound_config", new Inbound());
         link.configurePacketHandler(inbound.pipeline());
         loops.register(inbound).syncUninterruptibly();
         inbound.eventLoop().submit(() -> {}).syncUninterruptibly();
         NetworkRegistry.configureMockConnection(link);
         link.setupOutboundProtocol(
            GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(server.registryAccess(), ConnectionType.NEOFORGE))
         );
         link.setupCompression(256, true);
         return link;
      } catch (RuntimeException var8) {
         sink.close();
         inbound.close();
         throw var8;
      }
   }

   static ServerSocketChannel listen() throws IOException {
      ServerSocketChannel listener = ServerSocketChannel.open();
      listener.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
      return listener;
   }

   public void send(Packet<?> packet, @Nullable ChannelFutureListener listener, boolean flush) {
      if (this.observe != null) {
         this.observe.accept(packet);
      }

      if (packet instanceof ClientboundPlayerPositionPacket p) {
         this.teleport = p.id();
      }

      if (packet instanceof ClientboundChunkBatchFinishedPacket) {
         this.batches++;
      }

      if (packet instanceof ClientboundKeepAlivePacket p) {
         this.keepAlive = p.getId();
      }

      super.send(packet, listener, flush);
   }

   void advance(ServerPlayer player) {
      if (!this.isConnected()) {
         throw new IllegalStateException("Unexpected simulated player disconnect: " + this.getDisconnectionDetails());
      } else {
         if (this.teleport >= 0) {
            player.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(this.teleport));
            this.teleport = -1;
         }

         while (this.batches > 0) {
            player.connection.handleChunkBatchReceived(new ServerboundChunkBatchReceivedPacket(8.0F));
            this.batches--;
         }

         if (this.keepAlive != null) {
            player.connection.handleKeepAlive(new ServerboundKeepAlivePacket(this.keepAlive));
            this.keepAlive = null;
         }

         this.tick();
      }
   }

   long receivedBytes() {
      return this.received.sum();
   }

   void closePair() {
      this.channel().close();
      this.receiver.close();
   }
}
