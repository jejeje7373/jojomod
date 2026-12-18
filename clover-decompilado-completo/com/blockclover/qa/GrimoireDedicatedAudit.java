package com.blockclover.qa;

import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.blockclover.rerolls.RerollStore;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class GrimoireDedicatedAudit {
   private static final String PRODUCT = "grimoire_reroll";
   private static final Path DIR = Path.of(System.getenv("CLOVER_QA_COORD_DIR"));
   private static final Set<String> PLAYERS = Set.of("CloverQaA", "CloverQaB");
   private static final Map<String, Object> results = new LinkedHashMap<>();
   private static final List<String> failures = new ArrayList<>();
   private static boolean finished;

   private GrimoireDedicatedAudit() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         MinecraftServer server = e.getServer();
         if (server.isDedicatedServer() && !CloverRerolls.privateWorld(server)) {
            ServerLevel level = server.overworld();
            level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);

            for (int x = -5; x <= 5; x++) {
               for (int z = -5; z <= 5; z++) {
                  level.setBlock(new BlockPos(x, 149, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
               }
            }

            try {
               Files.writeString(DIR.resolve("server_ready.txt"), "ready");
            } catch (IOException var5) {
               throw new IllegalStateException(var5);
            }
         } else {
            throw new IllegalStateException("Dedicated server required");
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && PLAYERS.contains(p.getScoreboardName())) {
            boolean buyer = p.getScoreboardName().equals("CloverQaB");
            CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
            p.setData(CloverAttachments.HAGE_PLACED, true);
            p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
            CloverAppearances.set(p, Customization.get().startingLook());
            p.setData(CloverAttachments.WALLET, new WalletState(RerollStore.price("grimoire_reroll"), 0L, List.of(), List.of(), List.of()));
            CloverRerolls.set(p, new RerollState(buyer ? 0 : 1, 1, 1, false, 0, List.of(), ""));
            CloverPlayerGrimoire.bind(p, Objects.requireNonNull(CloverGrimoires.book("sekke")));
            p.setGameMode(GameType.SURVIVAL);
            p.setInvulnerable(true);
            p.teleportTo(p.level().getServer().overworld(), buyer ? 2.5 : -2.5, 150.0, 0.5, Set.of(), 0.0F, 0.0F, true);
            if (!buyer) {
               try {
                  Files.writeString(DIR.resolve("launch_b.txt"), "ready");
               } catch (IOException var4) {
                  throw new IllegalStateException(var4);
               }
            }
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            PlayerLoggedOutEvent.class,
            e -> {
               if (e.getEntity() instanceof ServerPlayer p && PLAYERS.contains(p.getScoreboardName())) {
                  boolean buyer = p.getScoreboardName().equals("CloverQaB");
                  List<String> books = CloverPlayerGrimoire.of(p).books();
                  RerollState stock = CloverRerolls.of(p);
                  WalletState wallet = Wallet.state(p);
                  int price = RerollStore.price("grimoire_reroll");
                  boolean charged = wallet.history().size() == 1
                     && wallet.history().getFirst().kind().equals("purchase")
                     && wallet.history().getFirst().subject().equals("grimoire_reroll")
                     && wallet.history().getFirst().amount() == -price;
                  if (!books.equals(List.of("sekke"))
                     || !stock.equals(new RerollState(1, 1, 1, false, 0, List.of(), ""))
                     || wallet.premium() != (buyer ? 0 : price)
                     || (buyer ? !charged : !wallet.history().isEmpty())) {
                     failures.add(p.getScoreboardName() + " changed book, stock or wallet unexpectedly");
                  }

                  results.put(p.getScoreboardName(), Map.of("books", books, "stock", stock, "balance", wallet.premium(), "purchases", wallet.history()));
               }
            }
         );
      NeoForge.EVENT_BUS
         .addListener(
            Post.class,
            e -> {
               if (!finished) {
                  MinecraftServer server = e.getServer();
                  if (!results.keySet().containsAll(PLAYERS)) {
                     if (server.getTickCount() < 7200) {
                        return;
                     }

                     failures.add("Timed out waiting for both clients to finish");
                  }

                  finished = true;
                  Map<String, Object> report = Map.of(
                     "status",
                     failures.isEmpty() ? "passed" : "failed",
                     "dedicated",
                     server.isDedicatedServer(),
                     "privateWorld",
                     CloverRerolls.privateWorld(server),
                     "players",
                     results,
                     "failures",
                     failures
                  );

                  try {
                     Files.writeString(
                        Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report)
                     );
                  } catch (IOException var7) {
                     throw new IllegalStateException(var7);
                  } finally {
                     server.halt(false);
                  }
               }
            }
         );
   }
}
