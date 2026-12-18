package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.party.Parties;
import com.blockclover.party.PartyPayloads;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class GroupScalingCohortAudit {
   private final GroupScalingMatchAudit matches = new GroupScalingMatchAudit();
   private GroupScalingPeers leads;
   private boolean accepted;
   private boolean finished;
   private int ticks;

   static void register() {
      GroupScalingCohortAudit audit = new GroupScalingCohortAudit();
      NeoForge.EVENT_BUS.addListener(audit.matches::damaged);
      NeoForge.EVENT_BUS.addListener(audit::tick);
   }

   private void tick(Post event) {
      if (!this.finished) {
         MinecraftServer server = event.getServer();
         ServerLevel level = server.overworld();

         try {
            this.ticks++;
            if (this.leads == null) {
               level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
               level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
               this.leads = GroupScalingPeers.open(level, 2, 6);
               List<ServerPlayer> owners = this.leads.players();
               owners.forEach(p -> p.setGameMode(GameType.SURVIVAL));
               owners.getFirst()
                  .connection
                  .handleCustomPayload(
                     new ServerboundCustomPayloadPacket(PartyPayloads.ActionPayload.of(PartyPayloads.Action.INVITE, owners.getLast().getUUID()))
                  );
               return;
            }

            this.leads.tick();
            List<ServerPlayer> players = this.leads.players();
            ServerPlayer owner = players.getFirst();
            ServerPlayer helper = players.getLast();
            if (!this.accepted) {
               helper.connection
                  .handleCustomPayload(new ServerboundCustomPayloadPacket(PartyPayloads.ActionPayload.of(PartyPayloads.Action.ACCEPT, owner.getUUID())));
               this.accepted = true;
               return;
            }

            if (!Parties.together(owner, helper)) {
               if (this.ticks > 60) {
                  throw new IllegalStateException("Lead peers did not form a party");
               }

               return;
            }

            if (this.matches.tick(level, owner, helper)) {
               this.finish(server, true, this.matches.failures());
            } else if (this.ticks > 75000) {
               throw new IllegalStateException("Combat matrix timed out");
            }
         } catch (RuntimeException var7) {
            BlockClover.LOGGER.error("Group scaling cohorts stopped at tick {}", this.ticks, var7);
            this.finish(server, false, List.of(var7.toString()));
         }
      }
   }

   private void finish(MinecraftServer server, boolean completed, List<String> errors) {
      if (!this.finished) {
         this.finished = true;
         ArrayList<String> failures = new ArrayList<>(errors);
         LinkedHashMap<String, Object> report = new LinkedHashMap<>();
         report.put("dedicated", server.isDedicatedServer());
         report.put("ticks", this.ticks);
         report.put("matches", this.matches.results());
         report.put("flight", this.matches.flightResult());
         report.put("cappedHealth", this.matches.hazardResult());
         if (this.leads != null) {
            report.put("leadConnections", Map.of("connections", this.leads.players().size(), "receivedBytes", this.leads.receivedBytes()));
         }

         if (completed) {
            report.put("extraConnections", this.matches.loopbackResult());
            if (this.matches.results().size() != 24 || this.matches.flightResult().isEmpty() || this.matches.hazardResult().isEmpty()) {
               failures.add("Incomplete cohort, flight or health-cap results");
            }
         }

         report.put("status", completed && failures.isEmpty() ? "passed" : "failed");
         report.put("failures", failures);

         try {
            Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
         } catch (IOException var21) {
            throw new UncheckedIOException(var21);
         } finally {
            try {
               this.matches.close();
               if (this.leads != null) {
                  this.leads.close();
               }
            } finally {
               server.halt(false);
            }
         }
      }
   }
}
