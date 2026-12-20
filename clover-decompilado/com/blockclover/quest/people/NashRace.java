package com.blockclover.quest.people;

import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageWorld;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class NashRace {
   public static final String DRILL = "hill_loop";
   static final String NPC = "nash";
   static final String PLACE = "overlook";
   private static final double TOP = 6.0;
   private static final List<Integer> BACK = List.of(10, 12, 8);
   private static final double OFF = 7.0;
   private static final double COME = 40.0;
   private static final double APART = 6.0;
   private static final double BESIDE = 2.4;
   private static final int STUCK_TICKS = 100;
   private static final int RUN_OFF_TICKS = 100;
   private static final double MEET = 28.0;
   private static final double READY = 8.0;
   private static final int COUNT_TICKS = 60;
   private static final int LIMIT_TICKS = 4800;
   private static final double ASTRAY = 120.0;
   private static final int LINGER_TICKS = 1200;
   private static final int OFF_TICKS = 160;
   private static final Map<UUID, NashRace.Race> RACES = new HashMap<>();

   private NashRace() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            tick(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer player) {
            off(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         NashRace.Race r = RACES.remove(e.getEntity().getUUID());
         if (r != null) {
            r.drop();
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> RACES.clear());
   }

   public static void settle(ServerPlayer player, QuestData data, List<QuestState.Notice> notices) {
      for (QuestState.Notice n : notices) {
         QuestData.Step now = n.kind().equals("step_done") ? QuestService.currentStep(player, n.quest()) : null;
         NashRace.Race at = RACES.get(player.getUUID());
         if (n.kind().equals("step_done")
            && at != null
            && at.phase == NashRace.Phase.TALK
            && data.quest(n.quest()).steps.stream().anyMatch(s -> s.id.equals(n.step()) && topTalk(s))) {
            at.to(NashRace.Phase.LEAVE, player.level().getGameTime());
            at.way = new RaceRules(SiteGround.anchors("overlook", "race").reversed());
            at.top = false;
            if (at.there()) {
               at.body.talker = null;
               at.body.getNavigation().stop();
               at.done = at.way.nearest(at.body.position());
               say(player, "bye");
            }
         }

         if (n.kind().equals("race_asked") || now != null && "hill_loop".equals(now.drill)) {
            List<Vec3> points = SiteGround.anchors("overlook", "race");
            NashRace.Race old = RACES.remove(player.getUUID());
            if (old != null) {
               old.fade(player);
            }

            if (points.size() > 1) {
               RaceRules way = new RaceRules(points);
               NashRace.Race r = new NashRace.Race(way, player.level().getGameTime());
               RACES.put(player.getUUID(), r);
               r.ready = way.start().distanceTo(player.position()) <= 9.0;
               meet(player, r);
               if (!r.ready) {
                  say(player, "meet");
               }
            }
         }
      }
   }

   static boolean standsIn(ServerPlayer player) {
      NashRace.Race r = RACES.get(player.getUUID());
      return r == null ? waits(player) : r.phase != NashRace.Phase.MEET || r.body != null || r.way.start().distanceTo(player.position()) < 28.0;
   }

   private static boolean topTalk(QuestData.Step step) {
      return step.type.equals("talk") && "nash".equals(step.npc) && "overlook".equals(step.place);
   }

   private static boolean waits(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      if (state != null && data != null && state.started && SiteGround.anchors("overlook", "race").size() >= 2) {
         for (QuestData.Quest q : QuestRules.activeQuests(data, state)) {
            QuestData.Step step = QuestRules.currentStep(data, state, q.id);
            if (step != null && topTalk(step)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   static boolean waits(ServerPlayer player, StoryPerson body) {
      NashRace.Race r = RACES.get(player.getUUID());
      return r != null && r.phase == NashRace.Phase.TALK && r.body == body;
   }

   @Nullable
   static Vec3 waitsAt(ServerPlayer player) {
      NashRace.Race r = RACES.get(player.getUUID());
      if (r != null && r.phase == NashRace.Phase.TALK && r.there()) {
         return r.body.position();
      } else {
         return (r != null || !waits(player)) && (r == null || r.phase != NashRace.Phase.TALK) ? null : SiteGround.anchors("overlook", "race").getLast();
      }
   }

   private static void tick(ServerPlayer player) {
      NashRace.Race r = RACES.get(player.getUUID());
      ServerLevel level = player.level();
      long now = level.getGameTime();
      if ((r == null || r.phase == NashRace.Phase.OVER) && (player.tickCount + player.getId()) % 10 == 0) {
         if (Drills.wanted(player).contains("hill_loop")) {
            QuestService.raceOff(player, "hill_loop");
         } else if (level.dimension() == HageWorld.LEVEL && waits(player)) {
            if (r != null) {
               r.fade(player);
            }

            r = new NashRace.Race(new RaceRules(SiteGround.anchors("overlook", "race")), now);
            r.to(NashRace.Phase.TALK, now);
            r.top = true;
            RACES.put(player.getUUID(), r);
         }
      }

      if (r != null) {
         long t = now - r.since;
         boolean here = level.dimension() == HageWorld.LEVEL && player.isAlive() && !player.isSpectator();
         if (!here && r.running()) {
            off(player);
         }

         if (level.dimension() != HageWorld.LEVEL) {
            r.drop();
            RACES.remove(player.getUUID());
         } else {
            switch (r.phase) {
               case MEET:
                  double away = r.way.start().distanceTo(player.position());
                  if (t > 4800L) {
                     off(player);
                  } else if (r.body == null && away < 28.0) {
                     meet(player, r);
                  } else if (r.body != null && (away < 8.0 || r.ready) && !talking(player)) {
                     r.to(NashRace.Phase.COUNT, now);
                     count(player, "count_3", 0.6F);
                  }
                  break;
               case COUNT:
                  if (t >= 60L || r.way.start().distanceTo(player.position()) > 8.0) {
                     r.to(NashRace.Phase.RUN, now);
                     count(player, "go", 1.2F);
                  } else if (t == 20L || t == 40L) {
                     count(player, t == 20L ? "count_2" : "count_1", 0.6F);
                  }
                  break;
               case RUN:
                  r.ticks++;
                  run(player, r);
                  Vec3 top = SiteGround.place(level, "overlook");
                  Vec3 off = top == null ? null : top.subtract(player.position());
                  if (off != null && off.horizontalDistance() < 6.0 && Math.abs(off.y) < 4.0) {
                     finish(player, r, now);
                  } else if (t > 4800L || t % 20L == 0L && r.way.at(r.way.nearest(player.position())).distanceTo(player.position()) > 120.0) {
                     off(player);
                  }
                  break;
               case OVER:
                  if (!r.off) {
                     run(player, r);
                  }

                  boolean settled = r.off || r.top || r.way.at(r.way.length()).distanceTo(player.position()) > 28.0;
                  if (r.body == null
                     || r.body.isRemoved()
                     || t > (r.off ? 160 : 1200)
                     || settled && t > 40L && PeopleDirector.unseen(player, r.body.position())) {
                     r.fade(player);
                     RACES.remove(player.getUUID());
                  }
                  break;
               case TALK:
                  if (here) {
                     wait(player, r, t);
                  }
                  break;
               case LEAVE:
                  run(player, r);
                  if (!r.there() || r.top || t > 100L) {
                     if (r.there()) {
                        r.body.run(r.way.at(r.done + 8.0), 4.8);
                     }

                     r.fade(player);
                     RACES.remove(player.getUUID());
                  }
            }
         }
      }
   }

   private static void wait(ServerPlayer player, NashRace.Race r, long t) {
      ServerLevel level = player.level();
      Vec3 top = r.way.at(r.way.length());
      double off = top.distanceTo(player.position());
      if (r.there() && off > 64.0) {
         r.fade(player);
         r.below = false;
      }

      if (!r.there()) {
         if (off < 40.0 && t > 20L) {
            appear(player, r);
         }
      } else if (talking(player)) {
         stand(r);
         r.body.talker = player;
      } else {
         double away = r.body.distanceTo(player);
         if (!r.top && away > 2.4) {
            run(player, r);
         } else {
            if (!r.top) {
               r.top = true;
               stand(r);
            }

            r.comes = off < 40.0 && away > (r.comes ? 2.4 : 6.0);
            if (!r.comes) {
               r.slow = 0;
               r.best = away;
               r.body.getNavigation().stop();
               r.body.talker = away < 12.0 ? player : null;
            } else {
               r.body.talker = null;
               r.body.rest = Float.NaN;
               r.slow = away < r.best - 0.5 ? 0 : r.slow + 1;
               r.best = r.slow == 0 ? away : r.best;
               if (r.slow > 100 && player.onGround()) {
                  r.fade(player);
                  Vec3 to = top.subtract(player.position()).multiply(1.0, 0.0, 1.0);
                  Vec3 at = StoryPerson.ground(level, player.position().add(to.lengthSqr() < 1.0 ? Vec3.ZERO : to.normalize().scale(4.0)));
                  r.body = StoryPerson.spawn(level, "nash", at, 0.0F, Set.of(player.getUUID()), false);
                  r.slow = 0;
                  r.best = Double.MAX_VALUE;
               } else if (t % 10L == 0L) {
                  r.body.getNavigation().moveTo(player, 1.5);
               }
            }
         }
      }
   }

   private static void stand(NashRace.Race r) {
      r.body.run(null, 0.0);
      r.body.getNavigation().stop();
   }

   private static void appear(ServerPlayer player, NashRace.Race r) {
      double length = r.way.length();
      r.done = !r.below
         ? length
         : BACK.stream()
            .map(back -> length - back.intValue())
            .filter(d -> r.way.at(d).distanceTo(player.position()) >= 7.0)
            .min(Comparator.comparing(d -> !PeopleDirector.unseen(player, r.way.at(d))))
            .orElse(length - 16.0);
      r.top = !r.below;
      r.comes = true;
      r.below = false;
      r.slow = 0;
      r.best = Double.MAX_VALUE;
      spawn(player, r);
   }

   private static boolean talking(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      return state != null && state.session != null;
   }

   private static void meet(ServerPlayer player, NashRace.Race r) {
      Vec3 start = r.way.start();
      if (player.level().dimension() == HageWorld.LEVEL
         && start.distanceTo(player.position()) < 28.0
         && player.level().isPositionEntityTicking(BlockPos.containing(start))) {
         Vec3 from = PeopleDirector.handOver(player, "nash", start);
         spawn(player, r, from == start ? null : from);
         if (r.body != null && from != start) {
            r.body.getNavigation().moveTo(start.x, start.y, start.z, 1.0);
         }
      }
   }

   private static void spawn(ServerPlayer player, NashRace.Race r) {
      spawn(player, r, null);
   }

   private static void spawn(ServerPlayer player, NashRace.Race r, @Nullable Vec3 from) {
      Vec3 at = r.way.at(r.done);
      Vec3 ahead = r.way.at(r.done + 4.0).subtract(at);
      if (player.level().isPositionEntityTicking(BlockPos.containing(at))) {
         float yaw = (float)Math.toDegrees(Mth.atan2(-ahead.x, ahead.z));
         r.body = StoryPerson.spawn(
            player.level(),
            "nash",
            from != null ? from : (r.done == 0.0 ? at : StoryPerson.ground(player.level(), at)),
            yaw,
            Set.of(player.getUUID()),
            false,
            from != null
         );
         if (r.body != null && r.done == 0.0) {
            r.body.rest = yaw;
         }
      }
   }

   private static void run(ServerPlayer player, NashRace.Race r) {
      if (!r.top) {
         double pace = r.way.pace(r.done, player.position());
         boolean ticks = r.body != null && !r.body.isRemoved() && player.level().isPositionEntityTicking(r.body.blockPosition());
         if (!ticks) {
            r.done += pace / 20.0;
            if (player.level().isPositionEntityTicking(BlockPos.containing(r.way.at(r.done)))) {
               r.drop();
               spawn(player, r);
            }
         } else {
            double done = r.way.advance(r.done, r.body.position());
            r.stuck = done > r.done + 0.02 ? 0 : r.stuck + 1;
            r.worstStuck = Math.max(r.worstStuck, r.stuck);
            r.done = done;
            r.body.rest = Float.NaN;
            r.body.run(r.way.at(done + 1.5), pace);
         }

         if (r.done >= r.way.length() - 1.0) {
            r.top = true;
            if (r.body != null) {
               r.body.run(null, 0.0);
            }

            if (r.phase == NashRace.Phase.RUN) {
               say(player, "top");
            }
         } else if (r.phase == NashRace.Phase.RUN && r.done > r.way.length() * (r.lines + 1) / 3.0) {
            r.lines++;
            say(player, r.way.nearest(player.position()) < r.done ? "ahead" : "behind");
         }
      }
   }

   private static void finish(ServerPlayer player, NashRace.Race r, long now) {
      r.to(NashRace.Phase.OVER, now);
      r.won = !r.top;
      boolean first = QuestService.raceOver(player, r.won, "nash", "moguro_juice");
      QuestService.event(player, "drill", "hill_loop", false, "overlook");
      if (!waits(player)) {
         say(player, !r.won ? "lost" : (first ? "won" : "won_again"));
      } else {
         r.to(NashRace.Phase.TALK, now);
         r.comes = r.below = r.won;
         if (r.won && r.way.length() - r.done > BACK.get(1).intValue()) {
            r.fade(player);
         }
      }
   }

   private static void off(ServerPlayer player) {
      NashRace.Race r = RACES.get(player.getUUID());
      if (r != null && r.running()) {
         r.to(NashRace.Phase.OVER, player.level().getGameTime());
         r.off = true;
         if (r.body != null) {
            r.body.run(null, 0.0);
         }

         say(player, "off");
      }
   }

   private static void count(ServerPlayer player, String line, float pitch) {
      send(player, new QuestState.Notice("race", "blockclover.prelude.race." + line, null, null, null, null, 0L, 0));
      player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, pitch);
   }

   private static void say(ServerPlayer player, String line) {
      send(player, new QuestState.Notice("said", "blockclover.prelude.race." + line, null, null, null, "blockclover.prelude.npc.nash", 0L, 0));
   }

   private static void send(ServerPlayer player, QuestState.Notice notice) {
      if (player.connection != null) {
         PacketDistributor.sendToPlayer(player, new QuestNoticesPayload(List.of(notice)), new CustomPacketPayload[0]);
      }
   }

   @Nullable
   public static NashRace.Seen seen(ServerPlayer player) {
      NashRace.Race r = RACES.get(player.getUUID());
      return r == null
         ? null
         : new NashRace.Seen(
            r.phase.name(), r.done, r.way.length(), r.ticks, r.worstStuck, r.top, r.won, r.body != null && !r.body.isRemoved() ? r.body.getId() : 0
         );
   }

   private static enum Phase {
      MEET,
      COUNT,
      RUN,
      OVER,
      TALK,
      LEAVE;
   }

   private static final class Race {
      RaceRules way;
      NashRace.Phase phase = NashRace.Phase.MEET;
      long since;
      @Nullable
      StoryPerson body;
      double done;
      boolean ready;
      boolean top;
      boolean off;
      boolean won;
      boolean below;
      boolean comes;
      int slow;
      double best;
      int lines;
      int stuck;
      int worstStuck;
      int ticks;

      Race(RaceRules way, long now) {
         this.way = way;
         this.since = now;
      }

      void to(NashRace.Phase next, long now) {
         this.phase = next;
         this.since = now;
      }

      boolean running() {
         return this.phase.compareTo(NashRace.Phase.OVER) < 0;
      }

      boolean there() {
         return this.body != null && !this.body.isRemoved();
      }

      void drop() {
         if (this.there()) {
            this.body.discard();
         }

         this.body = null;
      }

      void fade(ServerPlayer player) {
         if (this.there()) {
            this.body.leave(player);
            this.body.retire();
         }

         this.body = null;
      }
   }

   public record Seen(String phase, double done, double length, int ticks, int stuck, boolean top, boolean won, int entity) {
   }
}
