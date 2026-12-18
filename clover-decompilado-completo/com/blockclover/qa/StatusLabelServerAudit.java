package com.blockclover.qa;

import com.blockclover.network.GhostPosePayload;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StatusLabels;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;

final class StatusLabelServerAudit {
   private final boolean toggleOnly = Boolean.parseBoolean(System.getenv("CLOVER_QA_STATUS_TOGGLE_ONLY"));
   private final boolean round3Only = Boolean.parseBoolean(System.getenv("CLOVER_QA_STATUS_ROUND3"));
   private final Path directory = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private boolean staged;
   private boolean squad;
   private boolean ghost;
   private boolean finished;
   private int galleryStage = -1;
   private long deadline;

   private StatusLabelServerAudit() {
   }

   static void register() {
      StatusLabelServerAudit audit = new StatusLabelServerAudit();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> {
         MinecraftServer server = event.getServer();
         CommandSourceStack source = server.createCommandSourceStack().withSuppressedOutput();

         for (String command : List.of("difficulty peaceful", "gamerule spawn_mobs false", "gamerule advance_time false", "time set noon", "weather clear")) {
            server.getCommands().performPrefixedCommand(source, command);
         }

         ServerLevel level = server.overworld();

         for (int x = 0; x < 18; x++) {
            for (int z = -13; z < 18; z++) {
               level.setBlockAndUpdate(new BlockPos(x, 79, z), Blocks.GRASS_BLOCK.defaultBlockState());
            }
         }

         audit.deadline = System.nanoTime() + 1080000000000L;
         audit.write("server_ready.txt");
      });
      NeoForge.EVENT_BUS.addListener(Post.class, event -> audit.tick(event.getServer()));
   }

   private void tick(MinecraftServer server) {
      if (!this.finished && server.getTickCount() % 5 == 0) {
         if (System.nanoTime() > this.deadline) {
            this.finish(server, "Clients did not finish the status label captures");
         } else {
            ServerPlayer a = server.getPlayerList().getPlayerByName("CloverQaA");
            ServerPlayer b = server.getPlayerList().getPlayerByName("CloverQaB");
            if (a != null && !Files.exists(this.directory.resolve("launch_b.txt"))) {
               this.write("launch_b.txt");
            }

            ServerPlayer c = server.getPlayerList().getPlayerByName("CloverQaC");
            if (this.squad && Files.exists(this.directory.resolve("A_observed")) && Files.exists(this.directory.resolve("B_observed"))) {
               if (!Files.exists(this.directory.resolve("launch_c.txt"))) {
                  this.write("launch_c.txt");
               }

               if (a != null && b != null && c != null && c.tickCount > 30) {
                  this.advanceGallery(server, a, b, c);
               }
            }

            if (Files.exists(this.directory.resolve("A_done"))
               && Files.exists(this.directory.resolve("B_done"))
               && (this.toggleOnly || this.round3Only || Files.exists(this.directory.resolve("C_done")))
               && a == null
               && b == null
               && c == null) {
               this.finish(server, "");
            } else if (a != null && b != null && a.tickCount > 30 && b.tickCount > 30) {
               if (!this.staged) {
                  prepare(a, "human", "royal", 5.5, -90.0F);
                  prepare(b, "devil", "mid", 11.5, 90.0F);
                  if (!"royal".equals(StatusLabels.id(a)) || !"devil_mid".equals(StatusLabels.id(b))) {
                     this.finish(server, "Incorrect server status");
                     return;
                  }

                  this.staged = true;
                  this.write("staged");
               } else if (!this.ghost && Files.exists(this.directory.resolve("A_social")) && Files.exists(this.directory.resolve("B_social"))) {
                  ghost(a, b, false);
                  ghost(b, a, false);
                  this.ghost = true;
               } else if (!this.squad && Files.exists(this.directory.resolve("A_ghost")) && Files.exists(this.directory.resolve("B_ghost"))) {
                  ghost(a, b, true);
                  ghost(b, a, true);
                  Squads.set(a, "black_bulls");
                  Squads.set(b, "black_bulls");
                  if (!"black_bulls".equals(StatusLabels.id(a)) || !"black_bulls".equals(StatusLabels.id(b))) {
                     this.finish(server, "Squad change did not update player label");
                     return;
                  }

                  this.squad = true;
                  this.write("squad");
               }
            }
         }
      }
   }

   private void advanceGallery(MinecraftServer server, ServerPlayer a, ServerPlayer b, ServerPlayer c) {
      if (this.galleryStage != 8 && (this.galleryStage < 0 || Files.exists(this.directory.resolve("captured_" + this.galleryStage)))) {
         this.galleryStage++;
         if (this.galleryStage == 8) {
            this.write("gallery_complete");
         } else {
            boolean plain = this.galleryStage < 4;
            ServerPlayer viewer = plain ? a : b;
            ServerPlayer witch = plain ? b : a;
            if (this.galleryStage % 4 == 0) {
               Squads.set(witch, "none");
               Squads.set(c, "none");
               CloverStats.setRace(witch, "witch", "royal");
               CloverStats.setRace(c, "devil", "mid");
            }

            ServerLevel level = server.overworld();
            witch.teleportTo(level, 9.85, 80.0, 8.5, Set.of(), 180.0F, 0.0F, true);
            c.teleportTo(level, 7.15, 80.0, 8.5, Set.of(), 180.0F, 0.0F, true);
            int distance = this.galleryStage % 2 == 0 ? 6 : 18;
            viewer.teleportTo(level, 8.5, 80.0, 8.5 - distance, Set.of(), 0.0F, -3.0F, true);
            String time = this.galleryStage % 4 < 2 ? "noon" : "midnight";
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set " + time);
            this.write("gallery_" + this.galleryStage);
         }
      }
   }

   private static void ghost(ServerPlayer viewer, ServerPlayer subject, boolean remove) {
      PacketDistributor.sendToPlayer(
         viewer, new GhostPosePayload(subject.getId(), subject.position(), subject.getYRot(), false, false, remove), new CustomPacketPayload[0]
      );
   }

   private static void prepare(ServerPlayer player, String race, String status, double x, float yaw) {
      player.setGameMode(GameType.SURVIVAL);
      CloverStats.setRace(player, race, status);
      player.teleportTo(player.level().getServer().overworld(), x, 80.0, 8.5, Set.of(), yaw, 0.0F, true);
   }

   private void write(String key) {
      try {
         Files.writeString(this.directory.resolve(key), "ok");
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private void finish(MinecraftServer server, String error) {
      this.finished = true;

      try {
         Map<String, Object> report = Map.of(
            "status",
            error.isEmpty() ? "passed" : "failed",
            "dedicated",
            server.isDedicatedServer(),
            "social",
            this.staged,
            "squad",
            this.squad,
            "toggle_only",
            this.toggleOnly,
            "completed_three_player_views",
            this.galleryStage == 8,
            "failures",
            error.isEmpty() ? List.of() : List.of(error)
         );
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (IOException var7) {
         throw new UncheckedIOException(var7);
      } finally {
         if (!error.isEmpty()) {
            this.write("failure.txt");
         }

         server.halt(false);
      }
   }
}
