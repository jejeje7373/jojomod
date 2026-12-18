package com.blockclover.client.qa.scenario;

import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.NpcLooks;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class CloakMotionScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final List<String> LOOKS = List.of("revchi", "rill", "kaiser", "charlotte", "dorothy", "fuegoleon", "nozel", "william");
   private static final int GROUP = 4;
   private static final double WALK = 0.21585000000000001;
   private static final double SPRINT = 0.2806;
   private static final List<String> MOVES = List.of(
      "walk 36s 42b", "sprint 36s 40s 46b 50b", "stop 39s 43b", "turn 28s 32b", "jump 17s 23s 25b", "fall 16s 22b 60s", "cast 20s 25b", "stand 30s 34b"
   );
   private static final int WINDOW_TICKS = 80;
   private static final int WINDOWS = 12;
   private static final int CROWD = 20;
   private final List<LivingEntity> figures = new ArrayList<>();
   private final List<CloverPerson> served = new CopyOnWriteArrayList<>();
   private int localId;
   private ClientAudit.Script script;
   private String run = "";
   private String move = "";
   private String[] shots = new String[0];
   private int tick;
   private int shot;
   private int savedFov;
   private int savedLimit;
   private boolean savedVsync;
   private double floor;
   private double travelled;
   private double heading;
   private Vec3 camera = Vec3.ZERO;
   private Vec3 spot = Vec3.ZERO;
   private long lastFrame;
   private final List<List<Double>> frames = List.of(new ArrayList<>(), new ArrayList<>());
   private float cameraYaw;
   private static int nextId = 1000000;

   @Override
   public String description() {
      return "Cloak motion: eight outfits on players and persons, each move from the side and behind; twenty capes' frame time on and off";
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
         "time set 9000",
         "weather clear",
         "gamerule spawn_mobs false",
         "gamerule advance_time false",
         "kill @e[type=minecraft:slime]",
         "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s ~ ~ ~ 0 8"
      )) {
         s.command("prepare", ANY, 0.8F, command);
      }

      s.action("view", ANY, 2.0F, (mc, x) -> {
         this.floor = mc.player.getY();
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedVsync = (Boolean)mc.options.enableVsync().get();
         this.savedLimit = (Integer)mc.options.framerateLimit().get();
         mc.options.fov().set(40);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, true);
         motion(true);
         NeoForge.EVENT_BUS.addListener(this::tick);
         NeoForge.EVENT_BUS.addListener(this::hold);
         NeoForge.EVENT_BUS.addListener(this::frame);
      });
      s.command("spectate", ANY, 0.2F, "gamemode spectator @a");

      for (boolean player : new boolean[]{true, false}) {
         for (int from = 0; from < LOOKS.size(); from += 4) {
            List<String> looks = LOOKS.subList(from, from + 4);
            String who = (player ? "player_" : "person_") + from / 4;
            s.action(who, ANY, 0.4F, (mc, x) -> {
               this.clear(mc);

               for (String look : looks) {
                  this.figures.add((LivingEntity)(player ? player(mc, look) : person(mc, look)));
               }

               this.start(who, "stand");
            });
            s.waitFor(who + "_drawn", ANY, 0.5F, 30.0F, mc -> this.figures.stream().allMatch(f -> CharacterRenderer.drawnTier(f.getId()) >= 0));

            for (String entry : MOVES) {
               String name = entry.substring(0, entry.indexOf(32));
               s.action(who + "_" + name, ANY, 0.1F, (mc, x) -> this.start(who + "_" + name, entry));
               s.waitFor(who + "_" + name + "_shot", ANY, 0.0F, 20.0F, mc -> this.shot == this.shots.length);
               if (name.equals("sprint")) {
                  s.check(who + "_trails", ANY, 0.0F, mc -> this.figures.stream().allMatch(f -> {
                     double tip = CharacterRenderer.cloakTip(f.getId());
                     this.x(who + " sprint hem " + f.getName().getString() + " " + tip);
                     return tip > 0.3;
                  }));
               }
            }
         }
      }

      s.action("run_up", ANY, 0.1F, (mc, x) -> this.start("reset", "sprint 60s"));
      s.waitFor("run_up_shot", ANY, 0.0F, 20.0F, mc -> this.shot == this.shots.length);
      s.action("teleport", ANY, 0.0F, (mc, x) -> {
         if (this.figures.stream().anyMatch(f -> !(CharacterRenderer.cloakTip(f.getId()) > 0.3))) {
            x.fail("a cape hung still before the teleport");
         }

         this.start("reset", "away");
      });
      s.check("teleport_rests", ANY, 0.25F, mc -> {
         List<Double> tips = this.figures.stream().map(f -> CharacterRenderer.cloakTip(f.getId())).toList();
         this.x("after a teleport: tips " + tips);
         return tips.stream().allMatch(tip -> tip < 0.12);
      });
      s.action("gone", ANY, 0.1F, (mc, x) -> {
         List<LivingEntity> were = List.copyOf(this.figures);
         this.clear(mc);
         if (were.stream().anyMatch(f -> !Double.isNaN(CharacterRenderer.cloakTip(f.getId())))) {
            x.fail("a removed figure kept its cloak state");
         }
      });
      s.action("served", ANY, 0.1F, (mc, x) -> {
         this.start("served", "served");
         HageQa.onServer(mc, playerx -> {
            for (int i = 0; i < LOOKS.size(); i++) {
               this.served.add(CloverNpcs.spawnPerson(playerx.level(), LOOKS.get(i), new Vec3(16.5, this.floor, 12.0 + i * 1.3), -90.0F, true));
            }

            return null;
         });
      });
      s.waitFor("served_drawn", ANY, 0.0F, 30.0F, mc -> this.served.stream().allMatch(p -> CharacterRenderer.drawnTier(p.getId()) >= 0));
      s.action("served_run", ANY, 0.2F, (mc, x) -> this.start("served", "served 40b"));
      s.waitFor("served_shot", ANY, 0.0F, 20.0F, mc -> this.shot == this.shots.length);
      s.check("served_trails", ANY, 0.0F, mc -> {
         List<Double> tips = this.served.stream().map(p -> CharacterRenderer.cloakTip(p.getId())).toList();
         this.x("served people: tips " + tips);
         return tips.stream().allMatch(tip -> tip > 0.3);
      });
      s.action("served_gone", ANY, 0.1F, (mc, x) -> {
         this.move = "";
         HageQa.onServer(mc, playerx -> {
            this.served.forEach(Entity::discard);
            return null;
         });
      });
      s.check("served_dropped", ANY, 1.0F, mc -> this.served.stream().allMatch(p -> Double.isNaN(CharacterRenderer.cloakTip(p.getId()))));
      s.command("creative", ANY, 0.2F, "gamemode creative @a");
      s.command("wear", ANY, 0.4F, "clover appearance set outfit fuegoleon_crimson_lions @p");
      s.command("to_run", ANY, 0.6F, "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s 16.5 ~ 16.5 -90 10");
      s.action("local_run", ANY, 2.0F, (mc, x) -> {
         this.move = "";
         mc.player.getAbilities().flying = false;
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.check("local_trails", ANY, 2.8F, mc -> CharacterRenderer.cloakTip(mc.player.getId()) > 0.3);
      s.capture("local_sprint", ANY, 3.2F);
      s.action("local_stop", ANY, 3.6F, (mc, x) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
      });
      s.capture("local_stop", ANY, 3.9F);
      s.action("local_first_person", ANY, 4.6F, (mc, x) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         hideHud(mc, false);
      });
      s.capture("local_first_person", ANY, 5.6F);
      s.command("bench_spectate", ANY, 5.8F, "gamemode spectator @a");
      s.action("crowd", ANY, 6.4F, (mc, x) -> {
         hideHud(mc, true);

         for (int i = 0; i < 20; i++) {
            this.figures.add(person(mc, LOOKS.get(i % LOOKS.size())));
         }

         mc.options.enableVsync().set(false);
         mc.options.framerateLimit().set(260);
         this.start("crowd", "crowd");
      });
      s.waitFor("crowd_measured", ANY, 1.0F, 180.0F, mc -> this.tick > 1060);
      s.capture("crowd_twenty", ANY, 0.1F);
      s.action(
         "cost",
         ANY,
         0.4F,
         (mc, x) -> {
            motion(true);
            double off = median(this.frames.get(0));
            double on = median(this.frames.get(1));
            HageQa.result(
               x,
               "twenty_capes_cost",
               on - off < 1000.0,
               String.format(
                  "median frame off %.0f us (%d), on %.0f us (%d), added %.0f us", off, this.frames.get(0).size(), on, this.frames.get(1).size(), on - off
               )
            );
            this.move = "";
            this.clear(mc);
            mc.options.fov().set(this.savedFov);
            mc.options.enableVsync().set(this.savedVsync);
            mc.options.framerateLimit().set(this.savedLimit);
            hideHud(mc, false);
         }
      );
      s.action("wear_out", ANY, 0.6F, (mc, x) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.localId = mc.player.getId();
      });
      s.command("visible", ANY, 0.7F, "gamemode creative @a");
      s.check("local_cape", ANY, 2.0F, mc -> !Double.isNaN(CharacterRenderer.cloakTip(this.localId)));
      s.action("log_out", ANY, 2.1F, (mc, x) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.check("log_out_drops", ANY, 0.0F, mc -> Double.isNaN(CharacterRenderer.cloakTip(this.localId)));
      s.action("log_in", ANY, 2.0F, (mc, x) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         motion(null);
         mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {});
      });
      s.waitFor("back_in", ANY, 0.0F, 120.0F, mc -> mc.level != null && mc.player != null);
      s.command("restore_look", ANY, 0.6F, "clover appearance reset @p");
      s.command("restore_mode", ANY, 0.8F, "gamemode creative @a");
      s.done(ANY, 2.0F);
   }

   private void x(String line) {
      this.script.log(line);
   }

   private void start(String name, String entry) {
      String[] parts = entry.split(" ");
      this.run = name;
      this.move = parts[0];
      this.shots = Arrays.copyOfRange(parts, 1, parts.length);
      this.tick = this.shot = 0;
      this.travelled = this.heading = 0.0;
      this.spot = Vec3.ZERO;
   }

   private void tick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (!this.move.isEmpty() && mc.level != null && !mc.isPaused()) {
         if (this.shot < this.shots.length && this.tick == Integer.parseInt(this.shots[this.shot].substring(0, this.shots[this.shot].length() - 1))) {
            Screenshot.grab(
               this.script.output().toFile(),
               this.run + "_" + this.shot + this.shots[this.shot].substring(this.shots[this.shot].length() - 1) + ".png",
               mc.gameRenderer.mainRenderTarget(),
               1,
               message -> {}
            );
            this.shot++;
         }

         this.tick++;
         double t = this.tick / 20.0;
         String up = this.move;

         double speed = switch (up) {
            case "walk" -> 0.21585000000000001;
            case "sprint", "turn", "served" -> 0.2806;
            case "stop" -> this.tick <= 32 ? 0.2806 : 0.0;
            default -> 0.0;
         };
         this.heading = this.move.equals("turn") ? (Math.PI / 2) * Mth.smoothstep(Mth.clamp((t - 1.0) / 0.3, 0.0, 1.0)) : 0.0;
         this.spot = this.spot.add(Math.cos(this.heading) * speed, 0.0, Math.sin(this.heading) * speed);
         String yaw = this.move;

         double up = switch (yaw) {
            case "jump" -> this.tick < 12 ? 0.0 : flight(0.0, 0.42, this.tick - 12);
            case "fall" -> flight(10.0, 0.0, this.tick);
            default -> 0.0;
         };
         float yaw = (float)Math.toDegrees(this.heading) - 90.0F;

         for (int i = 0; i < this.figures.size(); i++) {
            LivingEntity figure = this.figures.get(i);
            Vec3 at;
            if (this.move.equals("crowd")) {
               double back = Math.abs((this.tick + i * 7) % 80 - 40) * 0.21585000000000001;
               at = new Vec3(20.0 + i / 5 * 1.6 + back * 0.4, this.floor, 13.3 + i % 5 * 1.6);
            } else if (this.move.equals("away")) {
               at = new Vec3(16.5 + i * 1.7, this.floor, 56.5 + i * 1.3);
            } else {
               at = new Vec3(16.5 + i * 1.7 + this.spot.x, this.floor + up, 16.5 + i * 1.3 + this.spot.z);
            }

            if (this.tick == 1) {
               figure.snapTo(at.x, at.y, at.z, yaw, 0.0F);
               figure.setYBodyRot(yaw);
               figure.setYHeadRot(yaw);
            }

            figure.moveOrInterpolateTo(at, yaw, 0.0F);
            figure.lerpHeadTo(yaw, 3);
            figure.setOnGround(up <= 0.0);
            figure.setSprinting(speed == 0.2806);
            if (this.move.equals("cast") && this.tick == 16) {
               cast(mc, figure, yaw);
            }
         }

         if (this.move.equals("served") && mc.getSingleplayerServer() != null) {
            Vec3 to = this.spot;
            mc.getSingleplayerServer().execute(() -> {
               for (int i = 0; i < this.served.size(); i++) {
                  CloverPerson person = this.served.get(i);
                  person.setPos(16.5 + i * 0.4 + to.x, this.floor, 12.0 + i * 1.3);
                  person.setYRot(yaw);
                  person.setYBodyRot(yaw);
                  person.setYHeadRot(yaw);
               }
            });
         }

         char view = this.shots.length == 0
            ? 98
            : this.shots[Math.min(this.shot, this.shots.length - 1)].charAt(this.shots[Math.min(this.shot, this.shots.length - 1)].length() - 1);
         Vec3 middle = new Vec3(19.05 + this.spot.x, this.floor + up, 18.45 + this.spot.z);
         this.camera = this.move.equals("crowd")
            ? new Vec3(13.5, this.floor + 1.2, 16.5)
            : (view == 's' ? middle.add(-0.8, 0.4, -9.5) : middle.add(-9.0, 1.0, -0.8));
         this.cameraYaw = view == 's' && !this.move.equals("crowd") ? -5.0F : -95.0F;
         if (this.move.equals("crowd")) {
            this.cameraYaw = -90.0F;
            mc.getFramerateLimitTracker().onInputReceived();
            if (this.tick >= 100 && (this.tick - 100) % 80 == 0) {
               motion((this.tick - 100) / 80 % 2 == 1);
            }
         }
      }
   }

   private void hold(Post event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (!this.move.isEmpty() && player != null) {
         player.setDeltaMovement(Vec3.ZERO);
         player.setPos(this.camera);
         player.setYRot(this.cameraYaw);
         player.setXRot(5.0F);
         player.setOldPosAndRot();
      }
   }

   private void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
      long now = System.nanoTime();
      int in = this.tick - 100;
      if (this.move.equals("crowd") && in >= 0 && in < 960 && in % 80 > 20) {
         this.frames.get(in / 80 % 2).add((now - this.lastFrame) / 1000.0);
      }

      this.lastFrame = now;
   }

   private static double median(List<Double> values) {
      double[] sorted = values.stream().mapToDouble(v -> v).sorted().toArray();
      return sorted.length == 0 ? Double.NaN : sorted[sorted.length / 2];
   }

   private static double flight(double y, double v, int ticks) {
      for (int i = 0; i < ticks; i++) {
         y += v;
         if (y <= 0.0) {
            return 0.0;
         }

         v = (v - 0.08) * 0.98;
      }

      return y;
   }

   private static RemotePlayer player(Minecraft mc, String look) throws ReflectiveOperationException {
      RemotePlayer player = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), look));
      Method sync = ClientAppearances.class.getDeclaredMethod("onSync", AppearanceSyncPayload.class, IPayloadContext.class);
      sync.setAccessible(true);
      sync.invoke(null, new AppearanceSyncPayload(player.getUUID(), NpcLooks.get(look).appearance()), null);
      player.setId(nextId++);
      player.snapTo(16.5, -60.0, 16.5, -90.0F, 0.0F);
      mc.level.addEntity(player);
      return player;
   }

   private static CloverPerson person(Minecraft mc, String look) {
      CloverPerson person = new CloverPerson((EntityType<? extends CloverPerson>)CloverNpcs.PERSON.get(), mc.level);
      person.setId(nextId++);
      person.setLook(look);
      person.snapTo(16.5, -60.0, 16.5, -90.0F, 0.0F);
      mc.level.addEntity(person);
      return person;
   }

   private static void cast(Minecraft mc, Entity caster, float yaw) {
      try {
         String move = CloverGrimoires.books().stream().map(CloverGrimoires.Book::move).filter(m -> m != null).findFirst().orElseThrow().id();
         Method start = ClientCasts.class.getDeclaredMethod("onCastStart", CastStartPayload.class, IPayloadContext.class);
         start.setAccessible(true);
         Vec3 aim = caster.getEyePosition().add(12.0, 0.0, 0.0);
         start.invoke(null, new CastStartPayload(caster.getId(), move, mc.level.getGameTime(), caster.position(), yaw, 0.0F, aim, caster.getY(), 7), null);
      } catch (ReflectiveOperationException var6) {
         throw new IllegalStateException(var6);
      }
   }

   private static void motion(@Nullable Boolean on) {
      try {
         Field field = CloverClientConfig.class.getDeclaredField("CLOAK_MOTION");
         field.setAccessible(true);
         DoubleValue value = (DoubleValue)field.get(null);
         value.set(on == null ? (Double)value.getDefault() : (on ? 32.0 : 0.0));
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException(var3);
      }
   }

   private void clear(Minecraft mc) {
      this.figures.forEach(figure -> mc.level.removeEntity(figure.getId(), RemovalReason.DISCARDED));
      this.figures.clear();
   }

   private static void hideHud(Minecraft mc, boolean hidden) {
      if (mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }
}
