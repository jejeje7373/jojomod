package com.blockclover.encounter;

import com.blockclover.combat.Combat;
import com.blockclover.registry.CloverAttachments;
import com.mojang.authlib.GameProfile;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.waypoints.WaypointTransmitter;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class LocatorPolicyAudit {
   private LocatorPolicyAudit() {
   }

   public static Map<String, Boolean> run(MinecraftServer server) {
      ServerLevel level = server.overworld();
      ServerPlayer viewer = new ServerPlayer(server, level, profile(1), ClientInformation.createDefault());
      var peer = new ServerPlayer(server, level, profile(2), ClientInformation.createDefault()) {};
      ServerPlayer stranger = new ServerPlayer(server, level, profile(3), ClientInformation.createDefault());
      ServerPlayer other = new ServerPlayer(server, server.getLevel(ServerLevel.NETHER), profile(4), ClientInformation.createDefault());
      peer.connection = (new FakePlayer(level, profile(5))).connection;
      viewer.setPos(0.0, 100.0, 0.0);
      peer.setPos(3.0, 100.0, 0.0);
      stranger.setPos(4.0, 100.0, 0.0);
      Map<String, Boolean> checks = new LinkedHashMap<>();
      check(checks, "self", viewer, viewer, true);
      check(checks, "public_subclass", viewer, peer, true);
      check(checks, "other_dimension", other, peer, false);
      checks.put("in_range_visible", !WaypointTransmitter.doesSourceIgnoreReceiver(peer, viewer));
      double range = Math.min(peer.getAttributeValue(Attributes.WAYPOINT_TRANSMIT_RANGE), viewer.getAttributeValue(Attributes.WAYPOINT_RECEIVE_RANGE));
      viewer.setPos(-range / 2.0, 100.0, 0.0);
      peer.setPos(range / 2.0, 100.0, 0.0);
      checks.put("range_boundary_ignored", WaypointTransmitter.doesSourceIgnoreReceiver(peer, viewer));
      viewer.setPos(0.0, 100.0, 0.0);
      peer.setPos(3.0, 100.0, 0.0);
      Combat.claim(peer, "boar", 2, viewer.getUUID(), false);
      check(checks, "legacy_owner", viewer, peer, true);
      check(checks, "legacy_stranger", stranger, peer, false);
      check(checks, "legacy_viewer", peer, stranger, false);
      checks.put("nearby_private_locator_hidden", WaypointTransmitter.doesSourceIgnoreReceiver(peer, stranger));
      FightVisibility.Claim cached = FightVisibility.claim(peer);
      peer.getData(CloverAttachments.STAT_RESET_TICK);
      peer.setData(CloverAttachments.STAT_RESET_TICK, 5L);
      peer.removeData(CloverAttachments.STAT_RESET_TICK);
      checks.put("unrelated_attachment_operations_keep_claim", cached == FightVisibility.claim(peer));
      peer.getData(FightGroups.CLAIM);
      check(checks, "default_insert_masks_legacy_immediately", stranger, peer, true);
      peer.removeData(FightGroups.CLAIM);
      check(checks, "default_removal_exposes_legacy_immediately", stranger, peer, false);
      peer.setData(FightGroups.CLAIM, FightClaim.PUBLIC);
      check(checks, "explicit_public_overrides_legacy", stranger, peer, true);
      checks.put("nearby_public_override_visible", !WaypointTransmitter.doesSourceIgnoreReceiver(peer, stranger));
      peer.setData(FightGroups.CLAIM, new FightClaim(Optional.of(viewer.getUUID()), Optional.of(new Vec3(0.0, 100.0, 0.0))));
      check(checks, "explicit_arena_owner_inside", viewer, peer, true);
      check(checks, "explicit_arena_stranger", stranger, peer, false);
      viewer.setPos(90.0, 100.0, 0.0);
      check(checks, "explicit_arena_owner_outside", viewer, peer, false);
      stranger.connection = peer.connection;
      stranger.copyAttachmentsFrom(peer, false);
      check(checks, "copy_replaces_previously_public_lookup", viewer, stranger, false);
      peer.removeData(FightGroups.CLAIM);
      check(checks, "remove_arena_exposes_legacy_owner", viewer, peer, true);
      Combat.claim(peer, "boar", 2, stranger.getUUID(), false);
      check(checks, "reassigned_legacy_claim_rejects_old_owner", viewer, peer, false);
      Combat.claim(peer, "boar", 2, null, false);
      check(checks, "cleared_legacy_owner_restores_visibility", viewer, peer, true);
      check(checks, "remaining_copied_claim_is_independent", peer, stranger, false);
      Cow animal = (Cow)EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
      if (animal == null) {
         throw new IllegalStateException("QA cow creation failed");
      } else {
         FightGroups.claim(animal, viewer);
         checks.put("private_npc_pairing", FightGroups.canTrack(viewer, animal) && !FightGroups.canTrack(peer, animal));
         FightGroups.claim(animal, peer);
         checks.put("reassigned_npc_pairing", !FightGroups.canTrack(viewer, animal) && FightGroups.canTrack(peer, animal));
         FightGroups.releaseClaim(animal);
         checks.put("released_npc_pairing", FightGroups.canTrack(viewer, animal) && FightGroups.canTrack(peer, animal));
         if (checks.containsValue(false)) {
            throw new IllegalStateException("Locator policy: " + checks);
         } else {
            return checks;
         }
      }
   }

   private static GameProfile profile(int id) {
      return new GameProfile(new UUID(74133005559154L, id), "LocatorQa" + id);
   }

   private static void check(Map<String, Boolean> result, String name, ServerPlayer viewer, ServerPlayer source, boolean expected) {
      result.put(name, FightGroups.canTrack(viewer, source) == expected && FightGroups.canReceive(viewer, source) == expected);
   }
}
