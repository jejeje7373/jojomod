package net.arna.jcraft.client.gravity.util;

import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.NetworkManager.Side;
import io.netty.buffer.Unpooled;
import java.util.function.Function;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.gravity.util.GravityVerifierRegistry;
import net.arna.jcraft.common.gravity.util.packet.DefaultGravityPacket;
import net.arna.jcraft.common.gravity.util.packet.GravityPacket;
import net.arna.jcraft.common.gravity.util.packet.InvertGravityPacket;
import net.arna.jcraft.common.gravity.util.packet.OverwriteGravityPacket;
import net.arna.jcraft.common.gravity.util.packet.UpdateGravityPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

public class GravityChannelClient<P extends GravityPacket> {
   public static GravityChannelClient<OverwriteGravityPacket> OVERWRITE_GRAVITY = new GravityChannelClient<>(
      OverwriteGravityPacket::new, JCraft.id("g_overwrite_gravity_list")
   );
   public static GravityChannelClient<UpdateGravityPacket> UPDATE_GRAVITY = new GravityChannelClient<>(
      UpdateGravityPacket::new, JCraft.id("g_update_gravity_list")
   );
   public static GravityChannelClient<DefaultGravityPacket> DEFAULT_GRAVITY = new GravityChannelClient<>(
      DefaultGravityPacket::new, JCraft.id("g_default_gravity")
   );
   public static GravityChannelClient<InvertGravityPacket> INVERT_GRAVITY = new GravityChannelClient<>(InvertGravityPacket::new, JCraft.id("g_inverted"));
   private final Function<FriendlyByteBuf, P> packetFactory;
   private final ResourceLocation channel;
   private final GravityVerifierRegistry<P> gravityVerifierRegistry;

   GravityChannelClient(Function<FriendlyByteBuf, P> _packetFactory, ResourceLocation _channel) {
      this.packetFactory = _packetFactory;
      this.channel = _channel;
      this.gravityVerifierRegistry = new GravityVerifierRegistry<>();
   }

   public void receiveFromServer(Minecraft client, FriendlyByteBuf buf) {
      int entityId = buf.readInt();
      P packet = this.packetFactory.apply(buf);
      client.execute(() -> NetworkUtilClient.getGravityComponent(client, entityId).ifPresent(packet::run));
   }

   public void sendToServer(P packet, ResourceLocation verifier, FriendlyByteBuf verifierInfoBuf) {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      packet.write(buf);
      buf.writeResourceLocation(verifier);
      buf.writeByteArray(verifierInfoBuf.array());
      NetworkManager.sendToServer(this.channel, buf);
   }

   public GravityVerifierRegistry<P> getVerifierRegistry() {
      return this.gravityVerifierRegistry;
   }

   public void registerClientReceiver() {
      NetworkManager.registerReceiver(Side.S2C, this.channel, (buf, d) -> this.receiveFromServer(Minecraft.getInstance(), buf));
   }

   public static void init() {
      DEFAULT_GRAVITY.registerClientReceiver();
      UPDATE_GRAVITY.registerClientReceiver();
      OVERWRITE_GRAVITY.registerClientReceiver();
      INVERT_GRAVITY.registerClientReceiver();
   }
}
