package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.rules.HageSpawn;
import com.sun.management.GarbageCollectionNotificationInfo;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import javax.management.NotificationEmitter;
import javax.management.openmbean.CompositeData;
import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.ServerPlayer.RespawnConfig;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class RespawnHitchScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int REPEATS = Integer.parseInt(System.getenv().getOrDefault("CLOVER_RESPAWN_REPEATS", "2"));
   private static final boolean JFR = "true".equals(System.getenv("CLOVER_RESPAWN_JFR"));
   private static final String ROAD_PLACE = "road_forest_exit";
   private static volatile boolean armed;
   private static volatile long clickNs;
   private static volatile long tickStart;
   private static volatile long worstTick;
   private static volatile long positionEventNs;
   private static volatile long respawnEventNs;
   private static final List<long[]> SLOW_TICKS = new ArrayList<>();
   private static final List<Long> FRAMES = new ArrayList<>();
   private static final List<double[]> GCS = new ArrayList<>();
   private static long lastFrame;
   private static boolean done;
   private Vec3 expected;
   private String label;
   private QuestSave originalStory;
   private PlayerStats originalStats;
   private CeremonyProgress originalCeremony;
   private CeremonyProgress originalAward;
   private RespawnConfig originalSpawn;
   private GameType originalMode;
   private boolean originalKeep;
   private boolean originalImmediate;
   private Recording recording;

   @Override
   public String description() {
      return "Death-screen Respawn timing: Hage landmark and road checkpoint, loaded and cold";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> this.onFrame());
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> tickStart = System.nanoTime());
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> {
         if (armed) {
            long now = System.nanoTime();
            long time = now - tickStart;
            worstTick = Math.max(worstTick, time);
            if (time > 50000000L) {
               synchronized (SLOW_TICKS) {
                  SLOW_TICKS.add(new long[]{tickStart - clickNs, time});
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerRespawnPositionEvent.class, e -> {
         if (armed) {
            positionEventNs = System.nanoTime();
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerRespawnEvent.class, e -> {
         if (armed) {
            respawnEventNs = System.nanoTime();
         }
      });
      ManagementFactory.getGarbageCollectorMXBeans().forEach(bean -> ((NotificationEmitter)bean).addNotificationListener((n, h) -> {
         GarbageCollectionNotificationInfo info = GarbageCollectionNotificationInfo.from((CompositeData)n.getUserData());
         if (armed && !info.getGcName().contains("Concurrent") && !info.getGcName().contains("Cycles")) {
            synchronized (GCS) {
               GCS.add(new double[]{info.getGcInfo().getDuration()});
            }
         }
      }, null, null));
      NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> {
         List<ServerPlayer> players = e.getServer().getPlayerList().getPlayers();
         if (!players.isEmpty()) {
            this.restore(players.getFirst());
         }
      });
      script.action("prepare_story_traveler", ClientAudit.InGame.class, 0.2F, (mc, log) -> {
         if (JFR) {
            this.recording = new Recording(Configuration.getConfiguration("profile"));
            this.recording.start();
         }

         HageQa.onServer(mc, p -> {
            this.originalStory = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
            this.originalStats = CloverStats.stats(p);
            this.originalCeremony = CloverCeremony.progress(p);
            this.originalAward = CloverCeremony.extraAward(p);
            this.originalSpawn = p.getRespawnConfig();
            this.originalMode = p.gameMode.getGameModeForPlayer();
            ServerLevel hage = HageQa.hage(p);
            this.originalKeep = (Boolean)hage.getGameRules().get(GameRules.KEEP_INVENTORY);
            this.originalImmediate = (Boolean)hage.getGameRules().get(GameRules.IMMEDIATE_RESPAWN);
            hage.getGameRules().set(GameRules.KEEP_INVENTORY, true, hage.getServer());
            hage.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, false, hage.getServer());
            p.setGameMode(GameType.SURVIVAL);
            p.setRespawnPosition(null, false);
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
            CloverStats.set(p, this.originalStats.withGrimoire("none").withProgress(1, 0L));
            p.removeData(CloverQuests.QUEST_SAVE);
            QuestQa.reset(p);
            CloverStats.setRace(p, "human", "commoner");
            QuestQa.start(p, "prelude/m6");
            return null;
         });
      });

      for (int i = 0; i < REPEATS; i++) {
         this.death(script, "hage_loaded_" + i, null);
         this.death(script, "hage_cold_" + i, "road_tunnel_end");
      }

      script.action("reach_road_checkpoint", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.complete(p, "journey/forest_kin");
         String place = QuestRules.respawnPlace(QuestLoader.data(), QuestService.state(p));
         HageQa.result(log, "road_checkpoint_reached", "road_forest_exit".equals(place), "respawn place " + place);
         return null;
      }));

      for (int i = 0; i < REPEATS; i++) {
         this.death(script, "road_loaded_" + i, null);
         this.death(script, "road_cold_" + i, "yard");
      }

      script.action("restore_qa_save", ANY, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            this.restore(p);
            QuestQa.goTo(p, "yard");
            return null;
         });
         if (this.recording != null) {
            Path out = Path.of(System.getProperty("blockclover.clientAuditOutput", "."), "respawn_hitch.jfr");
            this.recording.dump(out);
            this.recording.close();
            log.log("jfr " + out.toAbsolutePath());
         }
      });
      script.done(ANY, 0.0F);
   }

   private void restore(ServerPlayer p) {
      if (this.originalStory != null) {
         ServerLevel hage = HageQa.hage(p);
         hage.getGameRules().set(GameRules.KEEP_INVENTORY, this.originalKeep, hage.getServer());
         hage.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, this.originalImmediate, hage.getServer());
         p.setRespawnPosition(this.originalSpawn, false);
         p.setGameMode(this.originalMode);
         CloverCeremony.qaRestore(p, this.originalCeremony, this.originalAward);
         p.setData(CloverQuests.QUEST_SAVE, this.originalStory);
         CloverStats.set(p, this.originalStats);
         QuestQa.load(p, null);
         this.originalStory = null;
      }
   }

   private void death(ClientAudit.Script script, String title, String away) {
      script.action("stage_" + title, ANY, 0.0F, (mc, log) -> {
         this.expected = server(mc, HageSpawn::landmark);
         Vec3 destination = this.expected;
         this.label = title;
         HageQa.onServer(mc, p -> {
            if (away == null) {
               ServerLevel hage = HageQa.hage(p);
               hage.getChunkSource().addTicketWithRadius(TicketType.FORCED, chunk(destination), 1);
               hage.getChunk(chunk(destination).x(), chunk(destination).z());
               Vec3 stand = SiteGround.near(hage, destination.add(3.0, 0.0, 3.0), 6);
               if (stand == null) {
                  throw new IllegalStateException("No ground by " + destination);
               }

               p.teleportTo(hage, stand.x, stand.y, stand.z, Set.of(), p.getYRot(), p.getXRot(), true);
            } else if (!QuestQa.goTo(p, away)) {
               throw new IllegalStateException("Could not travel to " + away);
            }

            return null;
         });
      });
      script.waitFor("ready_" + title, ANY, 0.0F, away == null ? 20.0F : 45.0F, mc -> server(mc, p -> {
         boolean cold = !HageQa.hage(p).hasChunk(chunk(this.expected).x(), chunk(this.expected).z());
         return !p.isChangingDimension() && p.connection.hasClientLoaded() && away == null != cold;
      }) && mc.levelRenderer.hasRenderedAllSections());
      script.waitFor("death_" + title, ANY, 0.0F, 20.0F, mc -> server(mc, p -> {
         if (!p.isAlive()) {
            return true;
         } else {
            p.kill(p.level());
            return !p.isAlive();
         }
      }));
      script.action(
         "click_respawn_" + title,
         DeathScreen.class,
         1.2F,
         (mc, log) -> {
            String state = server(
               mc,
               p -> {
                  ServerLevel hage = HageQa.hage(p);
                  ServerLevel overworld = p.level().getServer().overworld();
                  BlockPos spawn = overworld.getRespawnData().pos();
                  return "destinationLoaded="
                     + hage.hasChunk(chunk(this.expected).x(), chunk(this.expected).z())
                     + " overworldSpawnLoaded="
                     + overworld.hasChunk(spawn.getX() >> 4, spawn.getZ() >> 4);
               }
            );
            Button respawn = mc.gui
               .screen()
               .children()
               .stream()
               .filter(c -> c instanceof Button b && b.active && b.getMessage().equals(Component.translatable("deathScreen.respawn")))
               .map(c -> (Button)c)
               .findFirst()
               .orElseThrow(() -> new IllegalStateException("No active Respawn button"));
            log.log("respawn_click " + title + " " + state);
            synchronized (SLOW_TICKS) {
               SLOW_TICKS.clear();
            }

            synchronized (GCS) {
               GCS.clear();
            }

            FRAMES.clear();
            done = false;
            worstTick = 0L;
            respawnEventNs = 0L;
            positionEventNs = 0L;
            clickNs = System.nanoTime();
            lastFrame = clickNs;
            armed = true;
            mc.gui
               .screen()
               .mouseClicked(
                  new MouseButtonEvent(respawn.getX() + respawn.getWidth() / 2.0, respawn.getY() + respawn.getHeight() / 2.0, new MouseButtonInfo(0, 0)), false
               );
         }
      );
      script.waitFor("responsive_" + title, ANY, 0.0F, 25.0F, mc -> {
         this.check(System.nanoTime(), false);
         return done;
      });
      script.action(
         "report_" + title,
         ANY,
         0.0F,
         (mc, log) -> {
            if (away == null) {
               server(mc, p -> {
                  HageQa.hage(p).getChunkSource().removeTicketWithRadius(TicketType.FORCED, chunk(this.expected), 1);
                  return null;
               });
            }

            if (!done) {
               armed = false;
               log.fail(
                  title
                     + ": never responsive after the click; frames "
                     + FRAMES.size()
                     + ", screen "
                     + mc.gui.screen()
                     + ", player "
                     + (mc.player == null ? null : mc.player.position() + " alive " + mc.player.isAlive())
                     + " in "
                     + (mc.level == null ? null : mc.level.dimension().identifier())
                     + ", expected "
                     + this.expected
               );
            }
         }
      );
   }

   private static ChunkPos chunk(Vec3 at) {
      return ChunkPos.containing(BlockPos.containing(at));
   }

   private void onFrame() {
      if (armed) {
         long now = System.nanoTime();
         FRAMES.add(now - lastFrame);
         lastFrame = now;
         this.check(now, true);
      }
   }

   private void check(long now, boolean frame) {
      if (armed) {
         Minecraft mc = Minecraft.getInstance();
         Vec3 at = mc.player == null ? null : mc.player.position();
         if (mc.gui.screen() == null
            && mc.level != null
            && mc.player != null
            && mc.player.isAlive()
            && mc.level.dimension() == HageWorld.LEVEL
            && !(Math.abs(at.x - this.expected.x) > 8.0)
            && !(Math.abs(at.z - this.expected.z) > 8.0)) {
            armed = false;
            double ms = (now - clickNs) / 1000000.0;
            long over50 = FRAMES.stream().filter(f -> f > 50000000L).count();
            long over100 = FRAMES.stream().filter(f -> f > 100000000L).count();
            long over500 = FRAMES.stream().filter(f -> f > 500000000L).count();
            long maxFrame = FRAMES.stream().mapToLong(Long::longValue).max().orElse(0L);
            StringBuilder ticks = new StringBuilder();
            synchronized (SLOW_TICKS) {
               SLOW_TICKS.forEach(t -> ticks.append(String.format(Locale.ROOT, " %.0f@%.0f", t[1] / 1000000.0, t[0] / 1000000.0)));
            }

            double gcMax;
            int gcCount;
            double gcSum;
            synchronized (GCS) {
               gcCount = GCS.size();
               gcSum = GCS.stream().mapToDouble(g -> g[0]).sum();
               gcMax = GCS.stream().mapToDouble(g -> g[0]).max().orElse(0.0);
            }

            BlockClover.LOGGER
               .info(
                  String.format(
                     Locale.ROOT,
                     "RESPAWN %s click_to_responsive %.0f ms; frames %d, >50 %d, >100 %d, >500 %d, max %.0f ms; worst server tick %.0f ms; slow ticks (ms@ms after click)%s; position event at %.0f ms, respawn event at %.0f ms; gc %d sum %.0f max %.0f ms",
                     this.label + (frame ? "" : " (tick)"),
                     ms,
                     FRAMES.size(),
                     over50,
                     over100,
                     over500,
                     maxFrame / 1000000.0,
                     worstTick / 1000000.0,
                     ticks,
                     positionEventNs == 0L ? -1.0 : (positionEventNs - clickNs) / 1000000.0,
                     respawnEventNs == 0L ? -1.0 : (respawnEventNs - clickNs) / 1000000.0,
                     gcCount,
                     gcSum,
                     gcMax
                  )
               );
            done = true;
         }
      }
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
