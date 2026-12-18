package com.blockclover.economy;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.appearance.OutfitHeadwear;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class OutfitHeadwearPairAudit {
   public static final String BUY = "vanessa_black_bulls";
   public static final String OWNED = "lily_hage_sister";
   public static final List<String> STAGES = List.of("default", "hidden", "respawn", "rejoin", "shown");
   public static final List<OutfitHeadwearPairAudit.Fit> FITS = List.of(
      new OutfitHeadwearPairAudit.Fit("william_hamon", "william_golden_dawn", "hamon"),
      new OutfitHeadwearPairAudit.Fit("william_nacht", "william_golden_dawn", "nacht"),
      new OutfitHeadwearPairAudit.Fit("william_crop", "william_golden_dawn", "william"),
      new OutfitHeadwearPairAudit.Fit("klaus", "klaus_golden_dawn", "hamon"),
      new OutfitHeadwearPairAudit.Fit("magna", "magna_black_bulls", "nacht"),
      new OutfitHeadwearPairAudit.Fit("gueldre", "gueldre_purple_orcas", "hamon"),
      new OutfitHeadwearPairAudit.Fit("rades", "rades_midnight_sun", "nacht"),
      new OutfitHeadwearPairAudit.Fit("sekke", "sekke_entrance_exam", "hamon"),
      new OutfitHeadwearPairAudit.Fit("lotus", "lotus_diamond_kingdom", "hamon")
   );
   private static int fitIndex = -1;
   private static boolean rear;
   private static CloverAppearance purchased;
   private static final long SEALS = 5000L;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Map<String, Object> report = new LinkedHashMap<>();
   private static MinecraftServer server;
   private static int joins;
   private static int stage = -1;
   private static int respawnAt;
   private static boolean finished;
   private static boolean loggedOut;
   private static boolean placed;

   private OutfitHeadwearPairAudit() {
   }

   public static String expected(String stage) {
      return !stage.equals("default") && !stage.equals("shown") ? "none" : "vanessa_hat";
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         ServerLevel level = server.overworld();
         level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
         level.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, server);

         for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
               level.setBlock(new BlockPos(x, 149, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            }
         }

         long now = ShopShelf.now();
         long day = RotationRules.dayOf(now);
         if (RotationRules.secondsLeft(day, now) < 300) {
            day++;
         }

         List<String> shelf = List.of("drouot_tower_keeper", "lily_hage_sister", "vanessa_black_bulls");
         ((ShopShelf)level.getDataStorage().computeIfAbsent(ShopShelf.TYPE)).state = new RotationRules.State(431, day, shelf, shelf);
         require(ShopShelf.today(server).shelf().equals(shelf), "fixture no longer fits the shop");
         report.put("shelf", shelf);
         signal("server_ready.txt");
         signal("launch_b.txt");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            boolean buyer = p.getScoreboardName().equals("CloverQaA");
            if (buyer || p.getScoreboardName().equals("CloverQaB")) {
               if (!buyer || ++joins == 1) {
                  CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
                  p.setData(CloverAttachments.HAGE_PLACED, true);
                  p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
                  CloverAppearances.set(p, Customization.get().startingLook().with("hairStyle", "hamon").with("hairColor", "black"));
                  if (buyer) {
                     p.setData(CloverAttachments.WALLET, new WalletState(5000L, 0L, List.of("lily_hage_sister"), List.of(), List.of()));
                  }
               }

               place(p, buyer);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerRespawnEvent.class, e -> {
         if (e.getEntity().getScoreboardName().equals("CloverQaA")) {
            respawnAt = server.getTickCount();
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Post.class, e -> {
         if (!finished && server != null && server.getTickCount() % 4 == 0) {
            try {
               tick();
            } catch (RuntimeException var2) {
               finish(List.of(var2.toString()));
            }
         }
      });
   }

   private static void place(ServerPlayer p, boolean buyer) {
      p.setGameMode(GameType.SURVIVAL);
      p.teleportTo(server.overworld(), 0.5, 150.0, buyer ? 0.5 : 4.75, Set.of(), buyer ? 0.0F : 180.0F, buyer ? 0.0F : 6.0F, true);
   }

   private static void tick() {
      ServerPlayer a = server.getPlayerList().getPlayerByName("CloverQaA");
      ServerPlayer b = server.getPlayerList().getPlayerByName("CloverQaB");
      require(server.getTickCount() < 8400, "timeout at stage " + stage);
      if (stage == STAGES.size()) {
         if (rear && fitIndex == FITS.size()) {
            if (a == null && b == null) {
               finish(List.of());
            }
         } else if (a != null && b != null) {
            fitCheck(a, b);
         }
      } else if (stage < 0) {
         if (a != null && b != null && Math.min(a.tickCount, b.tickCount) >= 20) {
            place(a, true);
            place(b, false);
            CloverAppearance before = CloverAppearances.stored(a);

            for (CloverAppearanceRules.Choice choice : List.of(
               new CloverAppearanceRules.Choice("headpiece", "vanessa_hat"), new CloverAppearanceRules.Choice("outfit", "vanessa_black_bulls")
            )) {
               Customization.Answer answer = CloverAppearances.customize(a, List.of(choice));
               require(answer != Customization.Answer.OK && before.equals(CloverAppearances.stored(a)), "accepted " + choice);
               report.put("unowned_" + choice.field(), answer);
            }

            stage = 0;
            signal("ready");
         }
      } else {
         String name = STAGES.get(stage);
         if (name.equals("respawn") && !placed) {
            if (a == null || !a.isAlive() || respawnAt == 0 || server.getTickCount() - respawnAt < 10) {
               return;
            }

            place(a, true);
            placed = true;
            signal("respawned");
         }

         if (name.equals("rejoin") && !loggedOut && a == null) {
            loggedOut = true;
            signal("logged_out");
         }

         if (Files.exists(DIR.resolve("seen_" + name))) {
            require(a != null && b != null, "missing participant at " + name);
            if (name.equals("rejoin")) {
               require(loggedOut && joins == 2, "expected fresh login");
            }

            CloverAppearance look = CloverAppearances.stored(a);
            require("vanessa_black_bulls".equals(look.outfit()) && expected(name).equals(look.headpiece()), name + " saved " + look);
            WalletState wallet = Wallet.state(a);
            int price = OutfitShop.get().item("vanessa_black_bulls").price();
            require(wallet.owns("vanessa_black_bulls") && wallet.owns("lily_hage_sister") && wallet.premium() == 5000L - price, name + " wallet " + wallet);
            long paid = wallet.history()
               .stream()
               .filter(x -> "purchase".equals(x.kind()) && "vanessa_black_bulls".equals(x.subject()) && x.amount() == -price)
               .count();
            require(paid == 1L && !Wallet.state(b).owns("vanessa_black_bulls"), name + " purchase must occur once for A only");
            report.put(name, Map.of("look", look, "remaining", wallet.premium(), "receipts", paid, "joins", joins));
            stage++;
            signal("checked_" + name);
            if (name.equals("hidden")) {
               a.kill(a.level());
            }
         }
      }
   }

   private static void fitCheck(ServerPlayer a, ServerPlayer b) {
      if (fitIndex < 0) {
         purchased = CloverAppearances.stored(a);
         b.teleportTo(server.overworld(), 0.5, 150.0, 3.25, Set.of(), 180.0F, 3.0F, true);
      } else if (!Files.exists(DIR.resolve((rear ? "rear_" : "front_") + FITS.get(fitIndex).id()))) {
         return;
      }

      if (++fitIndex == FITS.size()) {
         if (rear) {
            CloverAppearances.set(a, purchased);
            report.put("frontAndRearFits", FITS);
            signal("fits_done");
            return;
         }

         fitIndex = 0;
         rear = true;
         b.teleportTo(server.overworld(), 0.5, 150.0, -2.25, Set.of(), 0.0F, 3.0F, true);
      }

      OutfitHeadwearPairAudit.Fit fit = FITS.get(fitIndex);
      CloverAppearances.set(a, OutfitHeadwear.wear(purchased.with("hairStyle", fit.hair()).with("hairColor", "brown"), fit.outfit(), true));
   }

   private static void require(boolean ok, String message) {
      if (!ok) {
         throw new IllegalStateException(message);
      }
   }

   private static void signal(String file) {
      try {
         Files.writeString(DIR.resolve(file), "ok");
      } catch (IOException var2) {
         throw new IllegalStateException(var2);
      }
   }

   private static void finish(List<String> failures) {
      finished = true;
      report.put("dedicated", server.isDedicatedServer());
      report.put("failures", failures);
      report.put("status", failures.isEmpty() ? "passed" : "failed");

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (IOException var5) {
         throw new IllegalStateException(var5);
      } finally {
         server.halt(false);
      }
   }

   public record Fit(String id, String outfit, String hair) {
   }
}
