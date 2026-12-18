package com.blockclover.encounter;

import com.blockclover.BlockClover;
import com.blockclover.combat.TellPayload;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastLiveAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CastTrackingPayload;
import com.blockclover.network.GhostLookPayload;
import com.blockclover.network.GhostPosePayload;
import com.blockclover.skill.SkillCuePayload;
import com.google.gson.GsonBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import it.unimi.dsi.fastutil.ints.IntListIterator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload.EntityTarget;

public final class FightWireAudit {
   private static final Map<FightWireAudit.Key, Long> RECORDS = new HashMap<>();
   private static final Map<UUID, FightWireAudit.Traffic> TRAFFIC = new HashMap<>();
   private static Set<Integer> watchedBodies = Set.of();
   private static final List<FightWireAudit.BodyChange> bodyChanges = new ArrayList<>();
   private static final String PROBE = "blockclover_fight_wire";
   private static volatile boolean active = Boolean.getBoolean("blockclover.fightWireAudit");

   private FightWireAudit() {
   }

   public static boolean active() {
      return active;
   }

   public static synchronized void begin() {
      RECORDS.clear();
      bodyChanges.clear();
      watchedBodies = Set.of();
      TRAFFIC.values().forEach(v -> {
         v.writes.reset();
         v.bytes.reset();
      });
      active = true;
   }

   public static synchronized long count(ServerPlayer viewer, String type, int actor, boolean sent) {
      return RECORDS.getOrDefault(new FightWireAudit.Key(viewer.getUUID(), type, actor, sent), 0L);
   }

   public static synchronized void watchBodies(Set<Integer> actors) {
      bodyChanges.clear();
      watchedBodies = Set.copyOf(actors);
   }

   public static synchronized List<FightWireAudit.BodyChange> finishWatchingBodies() {
      watchedBodies = Set.of();
      return List.copyOf(bodyChanges);
   }

   public static void queued(ServerPlayer viewer, Packet<?> packet) {
      if (packet instanceof ClientboundBundlePacket bundle) {
         for (Packet<? super ClientGamePacketListener> child : bundle.subPackets()) {
            queued(viewer, child);
         }
      } else {
         record(viewer, packet, true);
      }
   }

   public static void atProducer(ServerPlayer viewer, Packet<?> packet) {
      if (active && !(viewer.connection instanceof FightWireAudit.ObservesSends)) {
         queued(viewer, packet);
      }
   }

   public static synchronized void record(ServerPlayer viewer, Packet<?> packet, boolean sent) {
      if (sent && !watchedBodies.isEmpty()) {
         if (packet instanceof ClientboundAddEntityPacket add) {
            recordBody(viewer, add.getId(), true);
         } else if (packet instanceof ClientboundRemoveEntitiesPacket remove) {
            IntListIterator actor = remove.getEntityIds().iterator();

            while (actor.hasNext()) {
               int id = (Integer)actor.next();
               recordBody(viewer, id, false);
            }
         }
      }

      ServerGamePacketListenerImpl connection = viewer.connection;
      if (connection != null) {
         Channel channel = connection.getConnection().channel();
         if (channel != null && channel.pipeline().get("blockclover_fight_wire") == null) {
            final FightWireAudit.Traffic traffic = TRAFFIC.computeIfAbsent(viewer.getUUID(), ignored -> new FightWireAudit.Traffic());
            channel.pipeline().addFirst("blockclover_fight_wire", new ChannelOutboundHandlerAdapter() {
               public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                  if (FightWireAudit.active && msg instanceof ByteBuf buf) {
                     traffic.writes.increment();
                     traffic.bytes.add(buf.readableBytes());
                  }

                  ctx.write(msg, promise);
               }
            });
         }
      }

      String type = packet.type().id().getPath();
      int actor;
      if (packet instanceof ClientboundCustomPayloadPacket custom) {
         CustomPacketPayload payload = custom.payload();
         type = payload.type().id().getPath();
         if (payload instanceof GhostPosePayload ghost && ghost.remove()) {
            type = "remove_ghost";
         }

         Objects.requireNonNull(payload);

         actor = switch (payload) {
            case SyncAttachmentsPayload p when p.target() instanceof EntityTarget target -> target.entity();
            case CastStartPayload px -> px.entityId();
            case CastTrackingPayload pxx -> pxx.cast().entityId();
            case CastAimPayload pxxx -> pxxx.entityId();
            case CastLiveAimPayload pxxxx -> pxxxx.entityId();
            case TellPayload pxxxxx -> pxxxxx.caster();
            case GhostPosePayload pxxxxxx -> pxxxxxx.id();
            case GhostLookPayload pxxxxxxx -> pxxxxxxx.id();
            case SkillCuePayload pxxxxxxxx -> pxxxxxxxx.casterId();
            case AppearanceSyncPayload pxxxxxxxxx -> {
               Entity subject = viewer.level().getEntity(pxxxxxxxxx.player());
               yield subject == null ? -1 : subject.getId();
            }
            default -> -1;
         };
      } else {
         actor = switch (packet) {
            case ClientboundAddEntityPacket p -> p.getId();
            case ClientboundSoundEntityPacket px -> px.getId();
            case ClientboundEntityPositionSyncPacket pxx -> pxx.id();
            case ClientboundSetEntityDataPacket pxxx -> pxxx.id();
            case ClientboundSetEquipmentPacket pxxxx -> pxxxx.getEntity();
            case ClientboundSoundPacket pxxxxx -> origin();
            case ClientboundLevelParticlesPacket pxxxxxx -> origin();
            default -> -1;
         };
      }

      RECORDS.merge(new FightWireAudit.Key(viewer.getUUID(), type, actor, sent), 1L, Long::sum);
   }

   private static void recordBody(ServerPlayer viewer, int actor, boolean added) {
      if (watchedBodies.contains(actor)) {
         bodyChanges.add(new FightWireAudit.BodyChange(viewer.getUUID(), actor, added, viewer.level().getGameTime()));
      }
   }

   private static int origin() {
      Entity actor = FightCueOrigin.current();
      return actor == null ? -1 : actor.getId();
   }

   public static synchronized Map<String, Object> snapshot() {
      ArrayList<Map<String, Object>> packets = new ArrayList<>();
      RECORDS.forEach(
         (key, value) -> packets.add(Map.of("viewer", key.viewer.toString(), "type", key.type, "actor", key.actor, "sent", key.sent, "count", value))
      );
      LinkedHashMap<String, Object> sockets = new LinkedHashMap<>();
      TRAFFIC.forEach((id, traffic) -> sockets.put(id.toString(), Map.of("writes", traffic.writes.sum(), "bytes", traffic.bytes.sum())));
      return Map.of("packets", packets, "outboundTcp", sockets);
   }

   public static synchronized void end() {
      if (active) {
         active = false;
         String destination = System.getProperty("blockclover.fightWireReport", "");
         if (!destination.isBlank()) {
            Map<String, Object> report = snapshot();
            Thread.ofPlatform().daemon(false).name("blockclover-fight-wire-report").start(() -> {
               try {
                  Path file = Path.of(destination).toAbsolutePath();
                  Files.createDirectories(file.getParent());
                  Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(report));
               } catch (RuntimeException | IOException var3) {
                  BlockClover.LOGGER.error("Could not write fight wire report {}", destination, var3);
               }
            });
         }
      }
   }

   public record BodyChange(UUID viewer, int actor, boolean added, long gameTick) {
   }

   private record Key(UUID viewer, String type, int actor, boolean sent) {
   }

   public interface ObservesSends {
   }

   private static final class Traffic {
      final LongAdder writes = new LongAdder();
      final LongAdder bytes = new LongAdder();
   }
}
