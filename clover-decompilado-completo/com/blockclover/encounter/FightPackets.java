package com.blockclover.encounter;

import com.blockclover.combat.EnemyBarPayload;
import com.blockclover.combat.TellPayload;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastLiveAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CastTrackingPayload;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.network.CloverNoelleEventPayload;
import com.blockclover.network.CloverSekkeEventPayload;
import com.blockclover.network.CloverSpellReturnPayload;
import com.blockclover.network.ComboStepPayload;
import com.blockclover.network.DashContactPayload;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.network.GreatswordContactPayload;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.network.ModeStatePayload;
import com.blockclover.network.SlamLandingPayload;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.network.YunoKnifePayload;
import com.blockclover.skill.SkillCastSyncPayload;
import com.blockclover.skill.SkillCuePayload;
import com.blockclover.skill.SkillTrackerSyncPayload;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityLinkPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerEntity.Synchronizer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload;
import net.neoforged.neoforge.network.payload.SyncAttachmentsPayload.EntityTarget;
import org.jspecify.annotations.Nullable;

public final class FightPackets {
   private FightPackets() {
   }

   public static boolean send(ServerPlayer viewer, Packet<?> packet) {
      if (FightPairingPackets.collect(viewer.getId(), packet)) {
         return true;
      } else {
         Packet<?> permitted = prepare(viewer, packet);
         if (permitted == null) {
            return false;
         } else {
            sendApproved(viewer, permitted);
            return true;
         }
      }
   }

   static void sendApproved(ServerPlayer viewer, Packet<?> packet) {
      viewer.connection.send(packet);
      FightWireAudit.atProducer(viewer, packet);
   }

   public static void sendToTracking(ServerChunkCache cache, Entity entity, Packet<? super ClientGamePacketListener> packet, boolean includeSelf) {
      cache.chunkMap.sendToTrackingPlayersFiltered(entity, packet, viewer -> sendOriginal(viewer, packet));
      if (includeSelf && entity instanceof ServerPlayer self && cache.hasEntityWithId(entity.getId())) {
         send(self, packet);
      }
   }

   public static void sendToTracking(Synchronizer audience, Packet<? super ClientGamePacketListener> packet, Predicate<ServerPlayer> nativeAudience) {
      audience.sendToTrackingPlayersFiltered(packet, viewer -> nativeAudience.test(viewer) && sendOriginal(viewer, packet));
   }

   private static boolean sendOriginal(ServerPlayer viewer, Packet<?> packet) {
      if (FightPairingPackets.collect(viewer.getId(), packet)) {
         return false;
      } else {
         Packet<?> permitted = prepare(viewer, packet);
         if (permitted == packet) {
            FightWireAudit.atProducer(viewer, packet);
            return true;
         } else {
            if (permitted != null) {
               sendApproved(viewer, permitted);
            }

            return false;
         }
      }
   }

   @Nullable
   private static Packet<?> prepare(ServerPlayer viewer, Packet<?> packet) {
      if (packet instanceof ClientboundBundlePacket bundle) {
         return filterBundle(viewer, bundle);
      } else {
         return allow(viewer, packet) ? packet : null;
      }
   }

   @Nullable
   private static Packet<?> filterBundle(ServerPlayer viewer, ClientboundBundlePacket bundle) {
      ArrayList<Packet<? super ClientGamePacketListener>> filtered = null;

      for (Packet<? super ClientGamePacketListener> entry : bundle.subPackets()) {
         if (allow(viewer, entry)) {
            if (filtered != null) {
               filtered.add(entry);
            }
         } else if (filtered == null) {
            filtered = new ArrayList<>();

            for (Packet<? super ClientGamePacketListener> previous : bundle.subPackets()) {
               if (previous == entry) {
                  break;
               }

               filtered.add(previous);
            }
         }
      }

      if (filtered == null) {
         return bundle;
      } else {
         return filtered.isEmpty() ? null : new ClientboundBundlePacket(filtered);
      }
   }

   public static boolean allow(ServerPlayer viewer, Packet<?> packet) {
      boolean allowed = switch (packet) {
         case ClientboundCustomPayloadPacket p -> allow(viewer, p.payload());
         case ClientboundAddEntityPacket px -> visible(viewer, px.getId());
         case ClientboundSetEquipmentPacket pxx -> visible(viewer, pxx.getEntity());
         case ClientboundSetEntityDataPacket pxxx -> visible(viewer, pxxx.id());
         case ClientboundUpdateAttributesPacket pxxxx -> visible(viewer, pxxxx.getEntityId());
         case ClientboundUpdateMobEffectPacket pxxxxx -> visible(viewer, pxxxxx.getEntityId());
         case ClientboundRemoveMobEffectPacket pxxxxxx -> visible(viewer, pxxxxxx.entityId());
         case ClientboundAnimatePacket pxxxxxxx -> visible(viewer, pxxxxxxx.getId());
         case ClientboundSoundEntityPacket pxxxxxxxx -> visible(viewer, pxxxxxxxx.getId()) && permittedOrigin(viewer);
         case ClientboundSoundPacket pxxxxxxxxx -> permittedOrigin(viewer);
         case ClientboundLevelParticlesPacket pxxxxxxxxxx -> permittedOrigin(viewer);
         case ClientboundLevelEventPacket pxxxxxxxxxxx -> permittedOrigin(viewer);
         case ClientboundDamageEventPacket pxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxx.entityId())
            && optional(viewer, pxxxxxxxxxxxx.sourceCauseId())
            && optional(viewer, pxxxxxxxxxxxx.sourceDirectId());
         case ClientboundTakeItemEntityPacket pxxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxxx.getPlayerId())
            && visibleTail(viewer, pxxxxxxxxxxxxx.getItemId());
         case ClientboundBlockDestructionPacket pxxxxxxxxxxxxxx -> permittedOrigin(viewer)
            && (viewer.level().getEntity(pxxxxxxxxxxxxxx.getId()) == null || visible(viewer, pxxxxxxxxxxxxxx.getId()));
         case ClientboundSetEntityLinkPacket pxxxxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxxxxx.getSourceId())
            && optional(viewer, pxxxxxxxxxxxxxxx.getDestId());
         case ClientboundSetPassengersPacket pxxxxxxxxxxxxxxxx -> passengersVisible(viewer, pxxxxxxxxxxxxxxxx);
         default -> true;
      };
      if (!allowed && FightWireAudit.active()) {
         FightWireAudit.record(viewer, packet, false);
      }

      return allowed;
   }

   private static boolean passengersVisible(ServerPlayer viewer, ClientboundSetPassengersPacket packet) {
      if (!visible(viewer, packet.getVehicle())) {
         return false;
      } else {
         for (int passenger : packet.getPassengers()) {
            if (!visible(viewer, passenger)) {
               return false;
            }
         }

         return true;
      }
   }

   public static boolean permittedOrigin(ServerPlayer viewer) {
      Entity source = FightCueOrigin.current();
      if (source != null && source != viewer) {
         return source.isRemoved() ? FightTracking.maySeeTail(viewer, source.getId()) : FightGroups.canTrack(viewer, source);
      } else {
         return true;
      }
   }

   @Nullable
   public static Set<UUID> privateCueRoster(@Nullable Entity actor) {
      if (actor != null && !(actor instanceof ServerPlayer) && !actor.isRemoved() && !FightWireAudit.active()) {
         FightVisibility.Claim claim = FightVisibility.claim(actor);
         return claim.owner() != null && !claim.followsActor() ? claim.members() : null;
      } else {
         return null;
      }
   }

   public static boolean allow(ServerPlayer viewer, CustomPacketPayload payload) {
      Objects.requireNonNull(payload);

      return switch (payload) {
         case SyncAttachmentsPayload p when p.target() instanceof EntityTarget target -> visible(viewer, target.entity());
         case AppearanceSyncPayload px -> viewer.getUUID().equals(px.player()) || visible(viewer, viewer.level().getEntity(px.player()));
         case CastAimPayload pxx -> visible(viewer, pxx.entityId());
         case CastLiveAimPayload pxxx -> visible(viewer, pxxx.entityId());
         case CastStartPayload pxxxx -> visible(viewer, pxxxx.entityId());
         case CastTrackingPayload pxxxxx -> visible(viewer, pxxxxx.cast().entityId());
         case CloverDodgePayload pxxxxxx -> visible(viewer, pxxxxxx.entityId());
         case ComboStepPayload pxxxxxxx -> visible(viewer, pxxxxxxx.entityId());
         case GreatswordContactPayload pxxxxxxxx -> visible(viewer, pxxxxxxxx.caster());
         case DashContactPayload pxxxxxxxxx -> visible(viewer, pxxxxxxxxx.caster());
         case FarmMotionPayload pxxxxxxxxxx -> visible(viewer, pxxxxxxxxxx.entityId());
         case KitchenCookPayload pxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxx.entityId());
         case SlamLandingPayload pxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxx.cast().entityId());
         case ModeStatePayload pxxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxxx.entityId());
         case YunoKnifePayload pxxxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxxxx.casterId());
         case CloverMagnaScorchPayload pxxxxxxxxxxxxxxx -> (
               pxxxxxxxxxxxxxxx.kind() == CloverMagnaScorchPayload.Kind.IMPACT
                  ? visibleTail(viewer, pxxxxxxxxxxxxxxx.entityId())
                  : visible(viewer, pxxxxxxxxxxxxxxx.entityId())
            )
            && (pxxxxxxxxxxxxxxx.kind() != CloverMagnaScorchPayload.Kind.FLARE || FightCueOrigin.current() != null && permittedOrigin(viewer));
         case CloverHeathEventPayload pxxxxxxxxxxxxxxxx -> tailPair(viewer, pxxxxxxxxxxxxxxxx.casterId(), pxxxxxxxxxxxxxxxx.targetId());
         case CloverLotusEventPayload pxxxxxxxxxxxxxxxxx -> pair(viewer, pxxxxxxxxxxxxxxxxx.casterId(), pxxxxxxxxxxxxxxxxx.targetId());
         case CloverLuckEventPayload pxxxxxxxxxxxxxxxxxx -> pair(viewer, pxxxxxxxxxxxxxxxxxx.casterId(), pxxxxxxxxxxxxxxxxxx.targetId());
         case CloverMarsEventPayload pxxxxxxxxxxxxxxxxxxx -> pair(viewer, pxxxxxxxxxxxxxxxxxxx.casterId(), pxxxxxxxxxxxxxxxxxxx.targetId());
         case CloverMimosaEventPayload pxxxxxxxxxxxxxxxxxxxx -> pair(viewer, pxxxxxxxxxxxxxxxxxxxx.casterId(), pxxxxxxxxxxxxxxxxxxxx.targetId());
         case CloverNoelleEventPayload pxxxxxxxxxxxxxxxxxxxxx -> pair(viewer, pxxxxxxxxxxxxxxxxxxxxx.ownerId(), pxxxxxxxxxxxxxxxxxxxxx.targetId());
         case CloverSekkeEventPayload pxxxxxxxxxxxxxxxxxxxxxx -> pair(viewer, pxxxxxxxxxxxxxxxxxxxxxx.casterId(), pxxxxxxxxxxxxxxxxxxxxxx.targetId());
         case SpellContactPayload pxxxxxxxxxxxxxxxxxxxxxxx -> tailPair(viewer, pxxxxxxxxxxxxxxxxxxxxxxx.a().entity(), pxxxxxxxxxxxxxxxxxxxxxxx.b().entity());
         case CloverSpellReturnPayload pxxxxxxxxxxxxxxxxxxxxxxxx -> tailPair(
            viewer, pxxxxxxxxxxxxxxxxxxxxxxxx.wielder(), pxxxxxxxxxxxxxxxxxxxxxxxx.incoming().entity()
         );
         case EnemyBarPayload pxxxxxxxxxxxxxxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxxxxxxxxxxxxxxx.entity());
         case TellPayload pxxxxxxxxxxxxxxxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxxxxxxxxxxxxxxxx.caster());
         case SkillCastSyncPayload pxxxxxxxxxxxxxxxxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxxxxxxxxxxxxxxxxx.casterId());
         case SkillTrackerSyncPayload pxxxxxxxxxxxxxxxxxxxxxxxxxxxx -> visible(viewer, pxxxxxxxxxxxxxxxxxxxxxxxxxxxx.entityId());
         case SkillCuePayload pxxxxxxxxxxxxxxxxxxxxxxxxxxxxx -> pair(
            viewer, pxxxxxxxxxxxxxxxxxxxxxxxxxxxxx.casterId(), pxxxxxxxxxxxxxxxxxxxxxxxxxxxxx.cue().id()
         );
         default -> true;
      };
   }

   private static boolean pair(ServerPlayer viewer, int source, int target) {
      return visible(viewer, source) && (target == source || optional(viewer, target));
   }

   private static boolean optional(ServerPlayer viewer, int id) {
      return id <= 0 || visible(viewer, id);
   }

   private static boolean tailPair(ServerPlayer viewer, int source, int target) {
      return visibleTail(viewer, source) && (target <= 0 || target == source || visibleTail(viewer, target));
   }

   private static boolean visibleTail(ServerPlayer viewer, int id) {
      if (id == viewer.getId()) {
         return true;
      } else {
         Entity live = viewer.level().getEntity(id);
         return live == null ? FightTracking.maySeeTail(viewer, id) : FightGroups.canTrack(viewer, live);
      }
   }

   private static boolean visible(ServerPlayer viewer, int id) {
      return id == viewer.getId() || visible(viewer, viewer.level().getEntity(id));
   }

   private static boolean visible(ServerPlayer viewer, @Nullable Entity entity) {
      return entity != null && FightGroups.canTrack(viewer, entity);
   }
}
