package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.npc.PersonFade;
import com.blockclover.client.npc.PersonMotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.joml.Vector3f;

public final class NpcGenericMotionScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int WINDOW_FRAMES = 400;
   private static final int WINDOWS = 9;
   private static final int CROWD = 20;
   private static final double X = 16.5;
   private static final double Z = 22.5;
   private ClientAudit.Script script;
   private double floor;
   private int savedFov;
   private final List<List<Double>> frames = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
   private int frame = -1;
   private long lastFrame;
   private float lowFoot = Float.POSITIVE_INFINITY;
   private float highFoot = Float.NEGATIVE_INFINITY;
   private final Set<String> takes = new HashSet<>();
   private int feetSamples;

   @Override
   public String description() {
      return "Story people play Generic NPC idle, greeting, talking and native walk/run takes on the articulated rig";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      s.command("stage", ANY, 0.4F, "execute in minecraft:overworld run tp @a 16.5 -59 16.5 0 0");

      for (String command : List.of(
         "gamemode creative @a",
         "clear @a",
         "time set noon",
         "weather clear",
         "gamerule spawn_mobs false",
         "gamerule advance_time false",
         "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s ~ ~ ~ 0 8"
      )) {
         s.command("prepare", ANY, 0.8F, command);
      }

      s.action("view", ANY, 2.0F, (mc, x) -> {
         this.floor = mc.player.getY();
         this.savedFov = (Integer)mc.options.fov().get();
         mc.options.fov().set(50);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, true);
         NeoForge.EVENT_BUS.addListener(this::frame);
         NeoForge.EVENT_BUS.addListener(NpcGenericMotionScenario::faceTalkers);
         server(mc, player -> clear(player));
         server(mc, player -> CloverNpcs.spawnPerson(player.level(), "lily", new Vec3(16.5, player.getY(), 22.5), 180.0F, true));
      });
      s.waitFor(
         "idle_drawn", ANY, 0.5F, 30.0F, mc -> one(mc) != null && CharacterRenderer.drawnTier(one(mc).getId()) >= 0 && startsWith(one(mc), "ue_npc_idle_")
      );
      s.action("look_front", ANY, 0.2F, (mc, x) -> this.look(mc, 16.5, 19.3, 0.0F, 8.0F));
      s.waitFor("feet_sampled", ANY, 0.2F, 10.0F, mc -> this.sampleFeet(mc) >= 60);
      s.check("idle_feet_on_floor", ANY, 0.0F, mc -> {
         s.log(String.format("idle soles from %.2f to %.2f px above the floor", this.lowFoot, this.highFoot));
         return this.lowFoot > -1.2F && this.lowFoot < 1.2F;
      });
      s.capture("idle_front", ANY, 0.3F);
      s.action("look_side", ANY, 0.2F, (mc, x) -> this.look(mc, 19.7, 22.5, 90.0F, 8.0F));
      s.capture("idle_side", ANY, 1.2F);
      s.action("talk", ANY, 0.2F, (mc, x) -> {
         this.look(mc, 18.9, 21.5, (float)Math.toDegrees(Math.atan2(2.4, 1.0)), 10.0F);
         server(mc, player -> talker(player, player.getId()));
      });
      s.waitFor("turned_to_talker", ANY, 0.3F, 6.0F, mc -> facing(one(mc), mc.player, 20.0, 50.0));
      s.check("faces_talker", ANY, 0.0F, mc -> {
         CloverPerson p = one(mc);
         s.log(String.format("talking: head %.0f, body %.0f degrees off the talker", off(p, mc.player, p.getYHeadRot()), off(p, mc.player, p.yBodyRot)));
         return facing(p, mc.player, 20.0, 50.0);
      });
      s.capture("talk_turned", ANY, 0.2F);
      s.waitFor("greets", ANY, 0.0F, 5.0F, mc -> startsWith(one(mc), "ue_npc_wave_"));
      s.capture("greet_front", ANY, 0.9F);
      s.waitFor("talks", ANY, 0.0F, 8.0F, mc -> startsWith(one(mc), "ue_npc_talking_"));
      s.capture("talk_front", ANY, 1.5F);
      s.action("look_talk_side", ANY, 0.2F, (mc, x) -> this.look(mc, 19.1, 22.5, 90.0F, 10.0F));
      s.capture("talk_side", ANY, 1.0F);
      s.action("talk_over", ANY, 0.2F, (mc, x) -> server(mc, player -> talker(player, -1)));
      s.waitFor("back_to_idle", ANY, 0.0F, 8.0F, mc -> startsWith(one(mc), "ue_npc_idle_"));
      s.action("fade_out", ANY, 0.2F, (mc, x) -> {
         this.look(mc, 16.5, 19.3, 0.0F, 8.0F);
         server(mc, player -> faded(player, true));
      });
      s.waitFor("half_faded", ANY, 0.0F, 5.0F, mc -> PersonFade.of(one(mc)) < 0.6F && PersonFade.of(one(mc)) > 0.1F && PersonMotion.take(one(mc)) != null);
      s.capture("fading", ANY, 0.0F);
      s.action("fade_in", ANY, 0.4F, (mc, x) -> server(mc, player -> faded(player, false)));
      s.waitFor("shown_again", ANY, 0.0F, 5.0F, mc -> PersonFade.of(one(mc)) >= 1.0F && PersonMotion.take(one(mc)) != null);
      s.action("run", ANY, 0.2F, (mc, x) -> {
         this.look(mc, 16.5, 13.5, 0.0F, 4.0F);
         server(mc, player -> {
            clear(player);
            CloverNpcs.spawnPerson(player.level(), "nash", new Vec3(2.5, player.getY(), 22.5), -90.0F, true);
            return null;
         });
      });
      s.waitFor("runs", ANY, 0.5F, 8.0F, mc -> this.drive(mc, 4.8) && startsWith(one(mc), "ue_melee_s2_run"));
      s.waitFor("run_middle", ANY, 0.0F, 8.0F, mc -> this.drive(mc, 4.8) && one(mc).getX() > 15.0);
      s.capture("run_side", ANY, 0.0F);
      s.check("run_take", ANY, 0.1F, mc -> this.log(one(mc)));
      s.action("child", ANY, 0.4F, (mc, x) -> {
         this.look(mc, 16.5, 15.5, 0.0F, 6.0F);
         server(mc, player -> {
            clear(player);
            CloverNpcs.spawnPerson(player.level(), "child", new Vec3(8.5, player.getY(), 22.5), -90.0F, true);
            return null;
         });
      });
      s.waitFor("child_walks", ANY, 0.5F, 8.0F, mc -> this.drive(mc, 1.4) && startsWith(one(mc), "ue_melee_s2_walk"));
      s.waitFor("child_middle", ANY, 0.0F, 10.0F, mc -> this.drive(mc, 1.4) && one(mc).getX() > 15.5);
      s.capture("child_walk", ANY, 0.0F);
      s.check("child_take", ANY, 0.1F, mc -> this.log(one(mc)));
      s.waitFor("child_stops", ANY, 0.0F, 12.0F, mc -> one(mc) != null && startsWith(one(mc), "ue_npc_idle_"));
      s.capture("child_idle", ANY, 0.5F);
      s.command("bench_spectate", ANY, 0.3F, "gamemode spectator @a");
      s.action("crowd", ANY, 0.4F, (mc, x) -> {
         this.look(mc, 16.5, 8.5, 0.0F, 6.0F);
         server(mc, player -> {
            clear(player);
            List<String> looks = List.of("lily", "orsi", "farmer", "merchant", "knight", "drouot", "asta", "yuno", "recca", "child");

            for (int i = 0; i < 20; i++) {
               CloverNpcs.spawnPerson(player.level(), looks.get(i % looks.size()), new Vec3(10.5 + i % 5 * 3, player.getY(), 22.5 + i / 5 * 2.5), 180.0F, true);
            }

            return null;
         });
      });
      s.waitFor("crowd_drawn", ANY, 1.0F, 40.0F, mc -> people(mc).size() == 20 && people(mc).stream().allMatch(p -> PersonMotion.take(p) != null));
      s.capture("crowd_twenty", ANY, 0.5F);
      s.action("measure", ANY, 0.1F, (mc, x) -> {
         mc.options.enableVsync().set(false);
         mc.options.framerateLimit().set(260);
         this.frame = 0;
      });
      s.waitFor("measured", ANY, 0.0F, 180.0F, mc -> this.frame >= 3600);
      s.check(
         "twenty_people_cost",
         ANY,
         0.1F,
         mc -> {
            PersonMotion.enabled = true;
            PersonMotion.grouped = true;
            double off = median(this.frames.get(0));
            double perVertex = median(this.frames.get(1));
            double on = median(this.frames.get(2));
            s.log(
               String.format(
                  "twenty people: median frame vanilla clips %.0f us (%d), Generic NPC takes per-vertex skin %.0f us (%d, added %.0f), grouped skin %.0f us (%d), added %.0f us; takes %s",
                  off,
                  this.frames.get(0).size(),
                  perVertex,
                  this.frames.get(1).size(),
                  perVertex - off,
                  on,
                  this.frames.get(2).size(),
                  on - off,
                  this.takes
               )
            );
            return on - off < 1500.0;
         }
      );
      s.action("enter_hage", ANY, 0.5F, (mc, x) -> {
         server(mc, player -> clear(player));
         HageQa.onServer(mc, player -> {
            QuestQa.reset(player);
            return null;
         });
         HageQa.teleport(mc, 82.5, 75.0, 40.5, 0.0F, 0.0F, GameType.SURVIVAL);
      });
      s.command("hage_noon", ANY, 0.5F, "execute in blockclover:hage run time set 6000");
      s.action("take_up_story", ANY, 0.5F, (mc, x) -> server(mc, QuestService::begin));
      s.waitFor("story_begins", ANY, 0.0F, 90.0F, mc -> server(mc, player -> QuestService.state(player) != null && QuestService.state(player).started));
      s.action("hage_spectate", ANY, 0.3F, (mc, x) -> HageQa.teleport(mc, 82.5, 76.0, 40.5, 0.0F, 10.0F, GameType.SPECTATOR));
      s.waitFor("hage_settled", ANY, 0.5F, 90.0F, HageQa.settled(82.5, 40.5, 3));
      s.waitFor("hage_people", ANY, 2.0F, 60.0F, mc -> near(mc, 24.0).stream().anyMatch(p -> startsWith(p, "ue_npc_")));
      s.check("hage_people_takes", ANY, 0.5F, mc -> near(mc, 24.0).stream().filter(this::log).count() > 0L);
      s.action("face_hage_person", ANY, 0.2F, (mc, x) -> {
         CloverPerson p = near(mc, 24.0).getFirst();
         double yaw = p.getYRot() * Math.PI / 180.0;
         this.look(mc, p.getX() - Math.sin(yaw) * 3.0, p.getZ() + Math.cos(yaw) * 3.0, p.getYRot() + 180.0F, 8.0F);
      });
      s.capture("hage_person_front", ANY, 1.5F);
      s.check("no_render_failures", ANY, 0.2F, mc -> CharacterRenderer.stats().failures() == 0);
      s.action("restore", ANY, 0.4F, (mc, x) -> {
         mc.options.fov().set(this.savedFov);
         hideHud(mc, false);
         server(mc, player -> {
            player.setGameMode(GameType.CREATIVE);
            return player.teleportTo(player.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      s.done(ANY, 2.0F);
   }

   private void frame(Pre event) {
      long now = System.nanoTime();
      if (this.frame >= 0 && this.frame < 3600) {
         int window = this.frame / 400;
         PersonMotion.enabled = window % 3 != 0;
         PersonMotion.grouped = window % 3 == 2;
         if (this.frame % 400 > 50) {
            this.frames.get(window % 3).add((now - this.lastFrame) / 1000.0);
         }

         Minecraft.getInstance().getFramerateLimitTracker().onInputReceived();
         this.frame++;
      }

      this.lastFrame = now;
   }

   private int sampleFeet(Minecraft mc) {
      CloverPerson person = one(mc);
      ComboOneMotion.Pose pose = person == null ? null : PersonMotion.pose(person);
      if (pose == null) {
         return this.feetSamples;
      } else {
         float low = Float.POSITIVE_INFINITY;
         Vector3f point = new Vector3f();
         Vector3f normal = new Vector3f();

         for (String shin : List.of("bipedRightShin", "bipedLeftShin")) {
            float x = shin.contains("Right") ? 2.0F : -2.0F;

            for (float z : new float[]{-2.0F, 2.0F}) {
               pose.transform(shin, point.set(x, 0.0F, z), normal.set(0.0F, 1.0F, 0.0F));
               low = Math.min(low, point.y);
            }
         }

         this.lowFoot = Math.min(this.lowFoot, low);
         this.highFoot = Math.max(this.highFoot, low);
         return ++this.feetSamples;
      }
   }

   private boolean drive(Minecraft mc, double pace) {
      server(
         mc,
         player -> {
            player.level()
               .getEntitiesOfClass(CloverPerson.class, new AABB(-40.0, -80.0, -40.0, 80.0, 320.0, 80.0))
               .forEach(
                  p -> p.getMoveControl().setWantedPosition(32.5, p.getY(), 22.5, Math.sqrt(pace / 44.0) / p.getAttributeValue(Attributes.MOVEMENT_SPEED))
               );
            return null;
         }
      );
      return one(mc) != null;
   }

   private boolean log(CloverPerson person) {
      String take = PersonMotion.take(person);
      this.takes.add(take);
      this.script
         .log(
            person.npcId()
               + " plays "
               + take
               + " at "
               + String.format("%.2f", Math.hypot(person.getX() - person.xo, person.getZ() - person.zo) * 20.0)
               + " blocks/s"
         );
      return take != null;
   }

   private static boolean startsWith(CloverPerson person, String prefix) {
      String take = person == null ? null : PersonMotion.take(person);
      return take != null && take.startsWith(prefix);
   }

   private void look(Minecraft mc, double x, double z, float yaw, float pitch) {
      server(mc, player -> player.teleportTo(player.level(), x, this.floor, z, Set.of(), yaw, pitch, true));
   }

   private static CloverPerson one(Minecraft mc) {
      List<CloverPerson> all = people(mc);
      return all.isEmpty() ? null : all.getFirst();
   }

   private static List<CloverPerson> people(Minecraft mc) {
      return mc.level.getEntitiesOfClass(CloverPerson.class, new AABB(-20.0, -80.0, -20.0, 60.0, 320.0, 60.0));
   }

   private static List<CloverPerson> near(Minecraft mc, double radius) {
      return mc.level.getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(radius), p -> !p.isInvisible() && p.brain() == null);
   }

   private static Object clear(ServerPlayer player) {
      player.level().getEntitiesOfClass(CloverPerson.class, new AABB(-40.0, -80.0, -40.0, 80.0, 320.0, 80.0)).forEach(Entity::discard);
      return null;
   }

   private static void faceTalkers(Post event) {
      ServerLevel level = event.getServer().overworld();

      for (CloverPerson p : level.getEntitiesOfClass(CloverPerson.class, new AABB(-40.0, -80.0, -40.0, 80.0, 320.0, 80.0), px -> px.talkerId() >= 0)) {
         Entity talker = level.getEntity(p.talkerId());
         if (talker != null) {
            p.getNavigation().stop();
            p.getLookControl().setLookAt(talker, 9.0F, p.getMaxHeadXRot());
         }
      }
   }

   private static double off(CloverPerson p, Entity player, float yaw) {
      double to = Math.toDegrees(Math.atan2(-(player.getX() - p.getX()), player.getZ() - p.getZ()));
      return Math.abs(Math.IEEEremainder(yaw - to, 360.0));
   }

   private static boolean facing(CloverPerson p, Entity player, double head, double body) {
      return p != null && off(p, player, p.getYHeadRot()) < head && off(p, player, p.yBodyRot) < body;
   }

   private static Object talker(ServerPlayer player, int id) {
      player.level().getEntitiesOfClass(CloverPerson.class, new AABB(-40.0, -80.0, -40.0, 80.0, 320.0, 80.0)).forEach(p -> p.setTalkerId(id));
      return null;
   }

   private static Object faded(ServerPlayer player, boolean faded) {
      try {
         Field field = CloverPerson.class.getDeclaredField("FADED");
         field.setAccessible(true);
         EntityDataAccessor<Boolean> accessor = (EntityDataAccessor<Boolean>)field.get(null);
         player.level()
            .getEntitiesOfClass(CloverPerson.class, new AABB(-40.0, -80.0, -40.0, 80.0, 320.0, 80.0))
            .forEach(p -> p.getEntityData().set(accessor, faded));
         return null;
      } catch (ReflectiveOperationException var4) {
         throw new IllegalStateException(var4);
      }
   }

   private static double median(List<Double> values) {
      double[] sorted = values.stream().mapToDouble(v -> v).sorted().toArray();
      return sorted.length == 0 ? Double.NaN : sorted[sorted.length / 2];
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }
}
