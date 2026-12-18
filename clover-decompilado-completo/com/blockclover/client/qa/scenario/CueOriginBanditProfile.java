package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Encounters;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import jdk.jfr.Configuration;
import jdk.jfr.Recording;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class CueOriginBanditProfile implements ClientQaScenario {
   private static final String QUEST = "prelude/jul_wolves";
   private static final Class<?> WORLD = ClientAudit.AnyScreen.class;
   private static final long WINDOW_NS = 30000000000L;
   private static volatile boolean armed;
   private static volatile long tickStart;
   private static volatile long hitsOnPlayer;
   private static volatile long hitsOnBandits;
   private static volatile long armNs;
   private static final List<Long> TICKS = new ArrayList<>();
   private static boolean listening;
   private Recording recording;

   @Override
   public String description() {
      return "JFR and tick times of a 30 s July captain group fight (FightCueOrigin cost)";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(Pre.class, e -> tickStart = System.nanoTime());
         NeoForge.EVENT_BUS.addListener(Post.class, e -> {
            if (armed) {
               synchronized (TICKS) {
                  TICKS.add(System.nanoTime() - tickStart);
               }

               List<ServerPlayer> players = e.getServer().getPlayerList().getPlayers();
               if (!players.isEmpty() && e.getServer().getTickCount() % 20 == 0) {
                  ServerPlayer p = players.getFirst();
                  p.setHealth(p.getMaxHealth());

                  for (Mob m : bandits(p)) {
                     m.setHealth(m.getMaxHealth());
                  }
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, e -> {
            if (armed) {
               if (e.getEntity() instanceof ServerPlayer) {
                  hitsOnPlayer++;
               } else if (e.getEntity() instanceof Mob m && Combat.claimOf(m).role().contains("captain")) {
                  hitsOnBandits++;
               }
            }
         });
      }

      s.waitFor("world", WORLD, 0.0F, 60.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      s.action("reach_captain_group", WORLD, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         HageQa.pastTower(p);
         QuestQa.month(p, "july");
         QuestQa.start(p, "prelude/jul_wolves");

         for (int i = 0; i < 4; i++) {
            QuestQa.step(p, "prelude/jul_wolves");
         }

         QuestData.Step step = QuestService.currentStep(p, "prelude/jul_wolves");
         if (step != null && "s5".equals(step.id) && QuestQa.goTo(p, step.place)) {
            return null;
         } else {
            throw new IllegalStateException("July captain quest step or arena unavailable");
         }
      }));
      s.waitFor("captain_and_escorts", WORLD, 0.0F, 60.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);

         try {
            return HageQa.onServer(mc, p -> bandits(p).size() == 3);
         } catch (Exception var2) {
            throw new IllegalStateException(var2);
         }
      });
      s.action("arm_profile", WORLD, 0.0F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.SATURATION, -1, 0, false, false));
            return null;
         });
         this.recording = new Recording(Configuration.getConfiguration("profile"));
         this.recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(1L));
         this.recording.start();
         synchronized (TICKS) {
            TICKS.clear();
         }

         hitsOnBandits = 0L;
         hitsOnPlayer = 0L;
         armNs = System.nanoTime();
         armed = true;
      });
      s.capture("cue_origin_fight_midway", WORLD, 15.0F);
      s.waitFor("fight_window_30s", WORLD, 0.0F, 45.0F, mc -> System.nanoTime() - armNs >= 30000000000L);
      s.action(
         "write_profile",
         WORLD,
         0.0F,
         (mc, a) -> {
            armed = false;
            Path dir = Path.of(System.getProperty("blockclover.clientAuditOutput", "."));
            Path jfr = dir.resolve("cue_origin_bandit.jfr");
            this.recording.stop();
            this.recording.dump(jfr);
            this.recording.close();
            this.recording = null;
            long[] t;
            synchronized (TICKS) {
               t = TICKS.stream().mapToLong(Long::longValue).sorted().toArray();
            }

            int alive = HageQa.onServer(mc, p -> bandits(p).size());
            double mean = Arrays.stream(t).average().orElse(0.0) / 1000000.0;
            String json = String.format(
               Locale.ROOT,
               "{\"ticks\": %d, \"p50Ms\": %.3f, \"p95Ms\": %.3f, \"p99Ms\": %.3f, \"maxMs\": %.3f, \"meanMs\": %.3f, \"hitsOnPlayer\": %d, \"hitsOnBandits\": %d, \"banditsAliveAtEnd\": %d, \"jfr\": \"%s\"}%n",
               t.length,
               pct(t, 0.5),
               pct(t, 0.95),
               pct(t, 0.99),
               t.length == 0 ? 0.0 : t[t.length - 1] / 1000000.0,
               mean,
               hitsOnPlayer,
               hitsOnBandits,
               alive,
               jfr.getFileName()
            );
            Files.writeString(dir.resolve("cue_origin_bandit_ticks.json"), json);
            a.log("cue_origin_ticks " + json.trim());
            HageQa.result(
               a,
               "fight_stayed_live",
               t.length >= 500 && hitsOnPlayer > 0L && alive == 3,
               "ticks " + t.length + ", hits on player " + hitsOnPlayer + ", bandits alive " + alive
            );
         }
      );
      s.done(WORLD, 0.0F);
   }

   private static double pct(long[] sorted, double q) {
      return sorted.length == 0 ? 0.0 : sorted[(int)Math.min((double)(sorted.length - 1), Math.floor(q * sorted.length))] / 1000000.0;
   }

   private static List<Mob> bandits(ServerPlayer p) {
      ArrayList<Mob> out = new ArrayList<>();
      Encounters.foes(p).stream().filter(m -> m.isAlive() && "captain".equals(Combat.claimOf(m).role())).forEach(out::add);
      Encounters.helpers(p).stream().filter(LivingEntity::isAlive).forEach(out::add);
      return out;
   }

   @Override
   public void cleanup(Minecraft mc) {
      armed = false;
      if (this.recording != null) {
         this.recording.close();
         this.recording = null;
      }

      try {
         HageQa.onServer(mc, p -> {
            p.removeEffect(MobEffects.RESISTANCE);
            p.removeEffect(MobEffects.SATURATION);
            return null;
         });
      } catch (Exception var3) {
      }
   }
}
