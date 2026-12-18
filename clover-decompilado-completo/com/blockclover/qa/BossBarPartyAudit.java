package com.blockclover.qa;

import com.blockclover.combat.EnemyBarPayload;
import com.blockclover.combat.FighterKits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.party.Parties;
import com.blockclover.party.PartyPayloads;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

final class BossBarPartyAudit {
   private static final Vec3 CENTER = new Vec3(8.5, 240.0, 8.5);
   private static final String KIT = "chain_bandit";
   private final List<List<EnemyBarPayload>> packets = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
   private final Map<String, Object> report = new LinkedHashMap<>();
   private GroupScalingPeers peers;
   private Mob boss;
   private int ticks;
   private int spawned;
   private boolean left;
   private boolean done;

   Map<String, Object> report() {
      return this.report;
   }

   boolean passed() {
      return this.done && !this.report.containsKey("failure");
   }

   boolean tick(ServerLevel level) {
      if (this.done) {
         return true;
      } else {
         try {
            if (++this.ticks > 400) {
               throw new IllegalStateException("Timed out waiting for party or chunk tracking");
            }

            if (!this.advance(level)) {
               return false;
            }
         } catch (RuntimeException var3) {
            this.report.put("failure", var3.toString());
         }

         this.done = true;
         this.report.put("ticks", this.ticks);
         this.report.put("packets_owner_member_outsider", this.packets.stream().map(List::size).toList());
         if (this.boss != null) {
            this.boss.discard();
         }

         if (this.peers != null) {
            List<ServerPlayer> ps = this.peers.players();
            if (Parties.together((Entity)ps.get(0), (Entity)ps.get(1))) {
               action(ps.get(0), PartyPayloads.Action.DISBAND, ps.get(0));
            }

            this.peers.close();
         }

         return true;
      }
   }

   private boolean advance(ServerLevel level) {
      if (this.peers == null) {
         this.peers = GroupScalingPeers.open(level, 3, 900);
         List<ServerPlayer> ps = this.peers.players();

         for (int i = 0; i < ps.size(); i++) {
            int slot = i;
            ServerPlayer p = ps.get(i);
            ((LoadClientConnection)p.connection.getConnection()).observe = packet -> this.observe(slot, packet);
            p.setGameMode(GameType.SURVIVAL);
            p.setNoGravity(true);
            place(p, CENTER.add(i * 2 - 2, 0.0, 4.0));
         }

         if (!Parties.together((Entity)ps.get(0), (Entity)ps.get(1))) {
            action(ps.get(0), PartyPayloads.Action.INVITE, ps.get(1));
         }

         return false;
      } else {
         this.peers.tick();
         List<ServerPlayer> ps = this.peers.players();
         ServerPlayer owner = ps.get(0);
         ServerPlayer member = ps.get(1);
         ServerPlayer outsider = ps.get(2);
         ChunkMap chunks = level.getChunkSource().chunkMap;
         if (this.boss == null) {
            if (this.ticks == 2 && !Parties.together(owner, member)) {
               action(member, PartyPayloads.Action.ACCEPT, owner);
            }

            if (Parties.together(owner, member) && ps.stream().allMatch(p -> chunks.isChunkTracked(p, 0, 0))) {
               this.check("party", !Parties.together(owner, outsider) && ps.stream().allMatch(p -> p.position().distanceTo(CENTER) < 6.0));
               this.boss = FighterKits.spawnEncounter(level, "chain_bandit", 6, CENTER, 0.0F, owner.getUUID(), "", null, false, null);
               if (this.boss == null) {
                  throw new IllegalStateException("Could not spawn Revchi");
               } else {
                  this.boss.setNoGravity(true);
                  this.boss.setNoAi(true);
                  this.spawned = this.ticks;
                  return false;
               }
            } else {
               return false;
            }
         } else {
            int age = this.ticks - this.spawned;
            if (age == 12 || age == 40) {
               Set<ServerPlayer> both = Set.of(owner, member);
               this.check(
                  age == 12 ? "silent_party" : "reentry",
                  Set.copyOf(chunks.getPlayersWatching(this.boss)).equals(both)
                     && Set.copyOf(FightGroups.participants(this.boss)).equals(both)
                     && !FightGroups.canTrack(outsider, this.boss)
                     && this.headers(0, 1)
                     && this.headers(1, age == 12 ? 1 : 2)
                     && this.packets.get(2).isEmpty()
               );
               if (age == 12) {
                  place(member, CENTER.add(30.0, 0.0, 0.0));
               } else {
                  FighterKits.yieldFight(this.boss);
               }
            } else if (age == 25) {
               this.check(
                  "exit", this.left && Set.copyOf(chunks.getPlayersWatching(this.boss)).equals(Set.of(owner)) && !FightGroups.canTrack(member, this.boss)
               );
               place(member, CENTER.add(0.0, 0.0, 4.0));
            } else if (age == 45) {
               this.check("yield", this.closed(0, 1) && this.closed(1, 2) && this.packets.get(2).isEmpty() && FightGroups.arenaCenter(this.boss).isEmpty());
               return true;
            }

            return false;
         }
      }
   }

   private void observe(int slot, Packet<?> packet) {
      if (packet instanceof ClientboundBundlePacket bundle) {
         for (Packet<? super ClientGamePacketListener> child : bundle.subPackets()) {
            this.observe(slot, child);
         }
      } else if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof EnemyBarPayload bar && bar.is(16)) {
         this.packets.get(slot).add(bar);
      } else if (slot == 1
         && this.boss != null
         && packet instanceof ClientboundRemoveEntitiesPacket remove
         && remove.getEntityIds().contains(this.boss.getId())) {
         this.left = true;
      }
   }

   private boolean headers(int slot, int count) {
      List<EnemyBarPayload> bars = this.packets.get(slot);
      return bars.size() == count && bars.stream().allMatch(p -> p.entity() == this.boss.getId() && "chain_bandit".equals(p.kit()) && !p.is(4));
   }

   private boolean closed(int slot, int opens) {
      List<EnemyBarPayload> bars = this.packets.get(slot);
      return bars.size() == opens + 1 && bars.getLast().entity() == this.boss.getId() && bars.getLast().is(4) && bars.getLast().kit().isEmpty();
   }

   private static void place(ServerPlayer player, Vec3 pos) {
      player.removeData(CloverAttachments.HAGE_RESPAWN_PENDING);
      player.teleportTo(player.level(), pos.x, pos.y, pos.z, Set.of(), 0.0F, 0.0F, true);
      player.connection.resetPosition();
      player.connection.markClientLoaded();
   }

   private static void action(ServerPlayer player, PartyPayloads.Action action, ServerPlayer target) {
      player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(PartyPayloads.ActionPayload.of(action, target.getUUID())));
   }

   private void check(String step, boolean passed) {
      this.report.put(step, passed);
      if (!passed) {
         throw new IllegalStateException(step + " failed at tick " + this.ticks);
      }
   }
}
