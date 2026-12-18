package com.blockclover.qa;

import com.blockclover.appearance.Customization;
import com.blockclover.combat.MimosaPlantTarget;
import com.blockclover.network.AppearanceAnswerPayload;
import com.blockclover.network.SkipStatTutorialPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.performance.PerfPopulation;
import com.blockclover.performance.PerfTraffic;
import com.blockclover.registry.CloverEntities;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.common.ServerboundPongPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerGamePacketListener;
import net.minecraft.network.protocol.game.GameProtocols.Context;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;

public final class PerfTrafficAudit {
   private PerfTrafficAudit() {
   }

   public static Map<String, Object> run(ServerLevel level, BlockPos pos) {
      MinecraftServer server = level.getServer();
      PerfPopulation.Population before = PerfPopulation.read(server);
      CloverPerson npc = new CloverPerson((EntityType<? extends CloverPerson>)CloverNpcs.PERSON.get(), level);
      MimosaPlantTarget plant = new MimosaPlantTarget(CloverEntities.MIMOSA_PLANT.get(), level);
      npc.setPos(Vec3.atCenterOf(pos));
      plant.setPos(Vec3.atCenterOf(pos));
      Map<String, Object> report = new LinkedHashMap<>();

      try {
         if (!level.addFreshEntity(npc) || !level.addFreshEntity(plant)) {
            throw new IllegalStateException("Could not add QA entities to the arena");
         }

         PerfTraffic.start(server);
         PerfPopulation.Population present = PerfPopulation.read(server);
         if (present.npcs() != before.npcs() + 1 || present.effectEntities() != before.effectEntities() + 1) {
            throw new IllegalStateException("Pre-existing entity census " + before + " -> " + present);
         }

         report.put("before_spawn", before);
         report.put("recording_start", present);
         Map<String, PerfTraffic.Traffic> expected = exerciseCodecs(server);
         Map<String, PerfTraffic.Traffic> observed = PerfTraffic.drain();

         for (Entry<String, PerfTraffic.Traffic> entry : expected.entrySet()) {
            if (!entry.getValue().equals(observed.get(entry.getKey()))) {
               throw new IllegalStateException("Packet counters " + observed + ", expected " + expected);
            }
         }

         if (observed.keySet().stream().anyMatch(key -> key.contains("example:unregistered"))) {
            throw new IllegalStateException("Unregistered channel id exposed");
         }

         report.put("minecraft_and_custom_packets", expected);
      } finally {
         PerfTraffic.stop();
         npc.discard();
         plant.discard();
      }

      PerfPopulation.Population var15 = PerfPopulation.read(server);
      if (!before.equals(var15)) {
         throw new IllegalStateException("Census after discard " + before + " -> " + var15);
      } else {
         report.put("after_discard", var15);
         return report;
      }
   }

   static Map<String, PerfTraffic.Traffic> exerciseCodecs(MinecraftServer server) {
      Function<ByteBuf, RegistryFriendlyByteBuf> buf = RegistryFriendlyByteBuf.decorator(server.registryAccess(), ConnectionType.NEOFORGE);
      ProtocolInfo<ClientGamePacketListener> toClient = GameProtocols.CLIENTBOUND_TEMPLATE.bind(buf);
      ProtocolInfo<ServerGamePacketListener> toServer = GameProtocols.SERVERBOUND_TEMPLATE.bind(buf, (Context)() -> false);
      return Map.of(
         "clientbound/minecraft:ping",
         roundTrip(toClient, new ClientboundPingPacket(37)),
         "serverbound/minecraft:pong",
         roundTrip(toServer, new ServerboundPongPacket(37)),
         "clientbound/payload/blockclover:appearance_answer",
         roundTrip(toClient, new AppearanceAnswerPayload(Customization.Answer.REFUSED_BAD).toVanillaClientbound()),
         "serverbound/payload/blockclover:skip_stat_tutorial",
         roundTrip(toServer, SkipStatTutorialPayload.INSTANCE.toVanillaServerbound()),
         "serverbound/unregistered_payload",
         roundTrip(toServer, new DiscardedPayload(Identifier.fromNamespaceAndPath("example", "unregistered")).toVanillaServerbound())
      );
   }

   private static PerfTraffic.Traffic roundTrip(ProtocolInfo<?> protocol, Packet<?> packet) {
      EmbeddedChannel channel = new EmbeddedChannel(new ChannelHandler[]{new PacketEncoder(protocol), new PacketDecoder(protocol)});

      PerfTraffic.Traffic var6;
      try {
         channel.writeOutbound(new Object[]{packet});
         ByteBuf encoded = (ByteBuf)channel.readOutbound();
         int bytes = encoded.readableBytes();
         channel.writeInbound(new Object[]{encoded});
         Packet<?> decoded = (Packet<?>)channel.readInbound();
         if (decoded == null || decoded.type() != packet.type()) {
            throw new IllegalStateException("Codec round trip failed for " + packet.type());
         }

         var6 = new PerfTraffic.Traffic(1L, bytes);
      } finally {
         channel.finishAndReleaseAll();
      }

      return var6;
   }
}
