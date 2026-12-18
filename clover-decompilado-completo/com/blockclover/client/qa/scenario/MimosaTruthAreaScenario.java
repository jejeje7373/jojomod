package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MimosaTruthAreaScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String TRUTH = "mimosa_flower_of_truth";
   private static final String TEAM = "qaMimosaTruth";
   private static final String TAG = "clover_qa_truth_area";
   private static final int SITE = 1570;
   private static final double[][] INSIDE = new double[][]{{1.0, 0.1}, {-1.25, 0.35}, {0.85, 1.55}, {-2.65, 0.3}};
   private Vec3 center;
   private long start = -1L;
   private final int[] enemies = new int[4];
   private int ally;
   private Difficulty difficulty;
   private String oldTeam;

   @Override
   public String description() {
      return "Earned Flower of Truth on ground, through one, three, four and moving targets";
   }

   @Override
   public long timeoutSeconds() {
      return 215L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
      });
      s.action("stage_earned_book_in_flat_world", GAME, 0.0F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            HageQa.pastChurch(p, 3);
            CloverCeremony.qaRestore(p, new CeremonyProgress(2, true, 3, true, false, "mimosa"));
            CloverStats.setLevel(p, 3);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mimosa"));
            p.setGameMode(GameType.SURVIVAL);
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(98, 98).getHeight(Types.MOTION_BLOCKING, 1570, 1570) + 1;
            p.teleportTo(level, 1570.5, y, 1570.5, Set.of(), 0.0F, 10.0F, true);
            this.center = p.position().add(0.0, 0.0, 6.0);
            this.difficulty = level.getDifficulty();
            if (this.difficulty == Difficulty.PEACEFUL) {
               level.getServer().setDifficulty(Difficulty.NORMAL, true);
            }

            ServerScoreboard board = level.getScoreboard();
            this.oldTeam = p.getTeam() == null ? null : p.getTeam().getName();
            if (board.getPlayerTeam("qaMimosaTruth") == null) {
               board.addPlayerTeam("qaMimosaTruth");
            }

            board.addPlayerToTeam(p.getScoreboardName(), board.getPlayerTeam("qaMimosaTruth"));
            CloverMana.fill(p);
            return null;
         });
         a.log("Renderer shader pack active=" + CharacterOutline.shaderPackInUse());
      });
      s.command("noon", GAME, 0.0F, "time set noon");
      s.command("clear_weather", GAME, 0.0F, "weather clear");
      HageQa.putAwayReveal(s, "area");
      s.waitFor("accept_quest_history", ClientAudit.AnyScreen.class, 0.2F, 12.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null;
      });
      HageQa.drawBook(s, "area_book", "mimosa");
      s.check("earned_truth_on_key_two", GAME, 0.0F, mc -> HageQa.page(mc, "mimosa_flower_of_truth") == 1);

      for (int count : List.of(0, 1, 3, 4)) {
         this.exercise(s, count);
      }

      s.action("clean_arena", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.clearActors(p);
         ServerScoreboard board = p.level().getScoreboard();
         if (board.getPlayerTeam("qaMimosaTruth") != null) {
            board.removePlayerTeam(board.getPlayerTeam("qaMimosaTruth"));
         }

         if (this.oldTeam != null && board.getPlayerTeam(this.oldTeam) != null) {
            board.addPlayerToTeam(p.getScoreboardName(), board.getPlayerTeam(this.oldTeam));
         }

         if (this.difficulty == Difficulty.PEACEFUL) {
            p.level().getServer().setDifficulty(this.difficulty, true);
         }

         return null;
      }));
      s.done(GAME, 0.2F);
   }

   private void exercise(ClientAudit.Script s, int count) {
      String name = "opponents_" + count;
      s.action(name + "_arrange", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.clearActors(p);

         for (int i = 0; i < this.enemies.length; i++) {
            boolean in = count == 0 ? i == 0 : count != 1 && i < count;
            this.enemies[i] = this.actor(p, in ? this.spot(i) : this.outside(i), false);
         }

         this.ally = this.actor(p, this.center.add(1.3, 0.0, -1.15), true);
         return null;
      }));
      int[] steady = new int[]{0};
      s.waitFor(
         name + "_normal_crosshair_and_cooldown",
         GAME,
         0.0F,
         28.0F,
         mc -> CloverMimosaKit.cooldownLeft(mc.player, "mimosa_flower_of_truth", 0.0F) == 0.0F && ShoulderAimScenario.aimAt(mc, this.center, steady)
      );
      s.action(name + "_press_key_two", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, 1));
      s.waitFor(name + "_cast", GAME, 0.0F, 6.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "mimosa_flower_of_truth".equals(cast.moveId()) && cast.startTick() > this.start) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(name + "_planted_tell", GAME, 0.0F, 6.0F, mc -> this.events(mc).last("tell") != null);
      s.action(
         name + "_release_point",
         GAME,
         0.0F,
         (mc, a) -> {
            CloverMimosaEventPayload tell = this.events(mc).last("tell");
            HageQa.result(
               a,
               name + "_aimed_floor",
               tell.tick() - this.start == 24L && tell.pos().distanceTo(this.center) < 0.7,
               "requested=" + this.center + " fixed=" + tell.pos() + " release=" + (tell.tick() - this.start)
            );
            if (count == 0 || count == 1) {
               HageQa.onServer(
                  mc,
                  p -> {
                     move(this.foe(p, 0), count == 0 ? this.outside(0) : this.spot(0));
                     HageQa.result(
                        a,
                        name + "_crossed_before_selection",
                        p.level().getGameTime() - this.start < 38L,
                        "crossing age=" + (p.level().getGameTime() - this.start)
                     );
                     return null;
                  }
               );
            }
         }
      );
      if (count == 1) {
         s.capture("truth_growing_warning", GAME, 0.0F);
      }

      s.waitFor(
         name + "_selection",
         GAME,
         0.0F,
         7.0F,
         mc -> mc.level.getGameTime() - this.start >= 41L
            && (count == 0 ? this.events(mc).last("miss") != null : this.events(mc).all("sprout_bind").size() >= Math.min(count, 3))
      );
      s.action(
         name + "_actual_root_recipients",
         GAME,
         0.0F,
         (mc, a) -> {
            List<CloverMimosaEventPayload> binds = this.events(mc).all("sprout_bind");
            Set<Integer> wanted = new HashSet<>();
            Set<Integer> selected = new HashSet<>();

            for (int i = 0; i < Math.min(count, 3); i++) {
               wanted.add(this.enemies[i]);
            }

            binds.forEach(e -> selected.add(e.targetId()));
            HageQa.result(
               a,
               name + "_capped_nearest",
               wanted.equals(selected) && binds.size() == wanted.size() && binds.stream().allMatch(e -> e.tick() - this.start == 38L),
               "selected=" + selected + " expected=" + wanted + " release=" + this.events(mc).last("tell").pos() + " " + binds
            );
            Vec3 planted = this.events(mc).last("tell").pos();
            HageQa.onServer(
               mc,
               p -> {
                  int present = 0;

                  for (int i = 0; i < this.enemies.length; i++) {
                     if (inArea(this.foe(p, i), planted)) {
                        present++;
                     }
                  }

                  HageQa.result(
                     a,
                     name + "_inside_at_selection",
                     present == count && inArea((LivingEntity)p.level().getEntity(this.ally), planted),
                     "opponents inside=" + present + ", ally feet=" + p.level().getEntity(this.ally).position() + ", field=" + planted
                  );
                  if (count == 3) {
                     LivingEntity exiting = this.foe(p, 0);
                     Binds.free(exiting);
                     move(exiting, this.outside(0));
                  }

                  return null;
               }
            );
            if (count == 4) {
               float yaw = mc.player.getYRot() + 5.0F;
               mc.player.setYRot(yaw);
               mc.player.yRotO = yaw;
               mc.player.setYHeadRot(yaw);
            }
         }
      );
      if (count == 4) {
         s.action(
            "ground_bed_and_three_independent_meshes",
            GAME,
            0.0F,
            (mc, a) -> {
               CloverActiveCasts.Cast rendered = CloverActiveCasts.get(mc.player.getId(), this.start, "mimosa_flower_of_truth");
               MimosaTruthAreaScenario.Frame sample = new MimosaTruthAreaScenario.Frame(rendered);
               if (rendered != null) {
                  rendered.source().evaluate(mc.level.getGameTime() - this.start, sample);
               }

               Vec3 fixed = this.events(mc).last("tell").pos();
               HageQa.result(
                  a, "stationary_planting", sample.ground.stream().anyMatch(pos -> pos.distanceTo(fixed) < 0.4), "ground=" + sample.ground + " tell=" + fixed
               );
               List<CloverMimosaEventPayload> sprouts = this.events(mc).all("sprout_bind");
               HageQa.result(
                  a,
                  "one_drawn_coil_per_root",
                  sprouts.size() == 3 && sprouts.stream().allMatch(sprout -> sample.roots.stream().anyMatch(pos -> pos.distanceTo(sprout.pos()) < 0.35)),
                  "roots=" + sample.roots + " bound=" + sprouts
               );
            }
         );
         s.capture("truth_three_coils_in_flower_ring", GAME, 0.0F);
      }

      s.waitFor(name + "_after_bloom", GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() - this.start >= 65L);
      s.action(
         name + "_check_health_and_weakening",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               for (int i = 0; i < this.enemies.length; i++) {
                  LivingEntity target = this.foe(p, i);
                  boolean hit = i < Math.min(count, 3) && (count != 3 || i != 0);
                  boolean weakened = CloverMimosaStatus.of(target).weakenUntil() > p.level().getGameTime();
                  HageQa.result(
                     a,
                     name + "_foe_" + (i + 1),
                     target.getHealth() < 100.0F == hit && weakened == hit,
                     "hp=" + target.getHealth() + " weakened=" + weakened + " insideAtBloom=" + hit
                  );
               }

               LivingEntity friend = (LivingEntity)p.level().getEntity(this.ally);
               HageQa.result(
                  a,
                  name + "_ally_safe",
                  friend.getHealth() == 100.0F && !Binds.isBound(friend) && CloverMimosaStatus.of(friend).weakenUntil() <= p.level().getGameTime(),
                  "ally=" + this.ally + " hp=" + friend.getHealth()
               );
               return null;
            }
         )
      );
      if (count == 4) {
         s.capture("truth_bloom_after_aim_change", GAME, 0.0F);
      }
   }

   private Vec3 spot(int i) {
      return this.center.add(INSIDE[i][0], 0.0, INSIDE[i][1]);
   }

   private static boolean inArea(LivingEntity e, Vec3 center) {
      Vec3 delta = e.position().subtract(center);
      return delta.horizontalDistanceSqr() <= 9.0 && Math.abs(delta.y) <= 2.0;
   }

   private Vec3 outside(int i) {
      return this.center.add(-5 - i, 0.0, 2 + i);
   }

   private LivingEntity foe(ServerPlayer p, int i) {
      return (LivingEntity)p.level().getEntity(this.enemies[i]);
   }

   private static void move(LivingEntity e, Vec3 place) {
      e.snapTo(place.x, place.y, place.z, 180.0F, 0.0F);
   }

   private ClientMimosaEffects.Events events(Minecraft mc) {
      return ClientMimosaEffects.events(mc.player.getId(), this.start, "mimosa_flower_of_truth");
   }

   private void clearActors(ServerPlayer p) {
      for (Entity e : p.level().getEntities(p, new AABB(this.center, this.center).inflate(18.0), ex -> ex.entityTags().contains("clover_qa_truth_area"))) {
         e.discard();
      }
   }

   private int actor(ServerPlayer p, Vec3 where, boolean friend) {
      Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      mob.addTag("clover_qa_truth_area");
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      mob.setHealth(100.0F);
      move(mob, where);
      p.level().addFreshEntity(mob);
      ServerScoreboard board = p.level().getScoreboard();
      if (friend) {
         board.addPlayerToTeam(mob.getScoreboardName(), board.getPlayerTeam("qaMimosaTruth"));
      }

      return mob.getId();
   }

   private static final class Frame implements CloverVfxSource.Sink {
      final List<Vec3> ground = new ArrayList<>();
      final List<Vec3> roots = new ArrayList<>();
      final CloverActiveCasts.Cast cast;

      Frame(CloverActiveCasts.Cast cast) {
         this.cast = cast;
      }

      void read(int layer, double x, double y, double z) {
         String id = CloverMoveVfxRenderer.def("mimosa_flower_of_truth").layers().get(layer).id();
         Vec3 at = new Vec3(x, y, z).yRot((float)Math.toRadians(180.0F - this.cast.yaw())).add(this.cast.x(), this.cast.groundY(), this.cast.z());
         if ("vines".equals(id)) {
            this.roots.add(at);
         }

         if ("field_rim".equals(id) || "field_flowers".equals(id) || "meadow_leaves".equals(id)) {
            this.ground.add(at);
         }
      }

      @Override
      public void model(
         int l,
         double x,
         double y,
         double z,
         double rx,
         double ry,
         double rz,
         boolean face,
         double yaw,
         double pitch,
         double roll,
         double scale,
         String clip,
         double t,
         int f,
         String a,
         String b,
         double m,
         int shift,
         double d
      ) {
         if (scale > 0.02 && d < 0.99) {
            this.read(l, x, y, z);
         }
      }

      @Override
      public void sprite(
         int l,
         double x,
         double y,
         double z,
         int w,
         int h,
         int f,
         String a,
         String b,
         double m,
         int shift,
         double d,
         boolean span,
         double sx,
         double sy,
         double sz,
         double reveal
      ) {
         if (d < 0.99) {
            this.read(l, x, y, z);
         }
      }

      @Override
      public void particle(
         int l, double x, double y, double z, int size, int f, String a, String b, double m, int shift, double d, int seed, int r, double[] span
      ) {
      }

      @Override
      public void screen(int l, double x, double y, double z, String mode, double power, double near, double far, double rays) {
      }
   }
}
