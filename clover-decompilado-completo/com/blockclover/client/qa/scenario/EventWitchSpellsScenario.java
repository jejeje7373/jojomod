package com.blockclover.client.qa.scenario;

import com.blockclover.bench.FrameTimeRules;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.TellShape;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.worldevent.WitchFlight;
import com.blockclover.worldevent.WorldEventPerfBridge;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class EventWitchSpellsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double SX = 96.5;
   private static final double SZ = 96.5;
   private static final int AREA = 14;
   private static final boolean NIGHT_ONLY = "night".equals(System.getProperty("blockclover.qa.variant"));
   private static final int LEAD = 4;
   private static final List<EventWitchSpellsScenario.Spell> SPELLS = List.of(
      new EventWitchSpellsScenario.Spell("ash", "witch_ash_volley", 0, 5, 23, 41, true, "travel"),
      new EventWitchSpellsScenario.Spell("thread", "witch_thread_snare", 1, 4, 28, 44, true, "dissipate"),
      new EventWitchSpellsScenario.Spell("rake", "witch_cinder_rake", 2, 4, 20, 34, true, "travel"),
      new EventWitchSpellsScenario.Spell("curse", "witch_curse_bloom", 1, 4, 24, 44, false, "")
   );
   private static final int LAND_END = 280;
   private static final String[] VIEWS = new String[]{"first", "shoulder", "side", "target"};
   private final List<EventWitchSpellsScenario.Actor> actors = new CopyOnWriteArrayList<>();
   private volatile Vec3 aim = Vec3.ZERO;
   private volatile Vec3 sideEye = Vec3.ZERO;
   private volatile Vec3 sideFocus = Vec3.ZERO;
   private volatile Vec3 castAt = Vec3.ZERO;
   private volatile int expectedId = -1;
   private volatile boolean swarmCasting;
   private final Map<CloverPerson, Long> nextCast = new LinkedHashMap<>();
   private int baseY = Integer.MIN_VALUE;
   private int savedFov;
   private int savedLimit;
   private boolean savedVsync;
   private boolean savedHud;
   private InactivityFpsLimit savedIdle;
   private CameraType savedCamera;
   private final Consumer<Post> hold = this::hold;
   private volatile boolean sampling;
   private long lastFrame;
   private final long[] frames = new long[200000];
   private int frameCount;
   private long quadSum;
   private long quadMax;
   private final Consumer<Pre> onFrame = e -> {
      long now = System.nanoTime();
      if (this.sampling && this.lastFrame != 0L && this.frameCount < this.frames.length) {
         this.frames[this.frameCount++] = now - this.lastFrame;
         int q = CloverMoveVfxRenderer.lastQuads();
         this.quadSum += q;
         this.quadMax = Math.max(this.quadMax, (long)q);
      }

      this.lastFrame = now;
   };
   private final Map<String, List<Map<String, Object>>> samples = new LinkedHashMap<>();

   @Override
   public String description() {
      return "Witch raid spells in game: strips, impact views day and night, swarm frame cost";
   }

   @Override
   public long timeoutSeconds() {
      return NIGHT_ONLY ? 600L : 1800L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("close_calendar", ClientAudit.AnyScreen.class, 0.2F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen calendar) {
            calendar.onClose();
         }

         return mc.player != null && mc.gui.screen() == null;
      });
      s.command("creative", GAME, 0.0F, "gamemode creative @p");
      s.command("stage_overworld", GAME, 0.2F, "execute in minecraft:overworld run tp @p 96.5 -40 82.5");
      s.command("weather", GAME, 0.3F, "weather clear");
      s.command("no_ticks", GAME, 0.3F, "gamerule random_tick_speed 0");
      s.waitFor("clock_ready", GAME, 0.0F, 90.0F, mc -> mc.level != null && mc.level.getGameTime() >= 360L);
      s.action("setup", GAME, 0.5F, (mc, x) -> {
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedHud = mc.gui.hud.isHidden();
         this.savedCamera = mc.options.getCameraType();
         this.savedVsync = (Boolean)mc.options.enableVsync().get();
         this.savedLimit = (Integer)mc.options.framerateLimit().get();
         this.savedIdle = (InactivityFpsLimit)mc.options.inactivityFpsLimit().get();
         CloverTaskCamera.setQaAllowFirstPerson(true);
         if (!this.savedHud) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();
            level.getGameRules().set(GameRules.SPAWN_MOBS, false, level.getServer());

            for (Mob mob : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(96.0))) {
               mob.discard();
            }

            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            this.terrain(level, true);
            return null;
         });
         NeoForge.EVENT_BUS.addListener(Post.class, this.hold);
         NeoForge.EVENT_BUS.addListener(Pre.class, this.onFrame);
         CloverMoveVfxRenderer.qaExactTick(true);
      });
      settle(s, "terrain_drawn", 40);
      if (!NIGHT_ONLY) {
         s.command("day", GAME, 0.0F, "time set 6000");

         for (EventWitchSpellsScenario.Spell spell : SPELLS) {
            this.pass(s, spell, "day", true);
         }
      }

      s.command("night", GAME, 0.0F, "time set 18000");

      for (EventWitchSpellsScenario.Spell spell : SPELLS) {
         this.pass(s, spell, "night", false);
      }

      s.check("no_plain_witch_tell", GAME, 0.0F, mc -> ClientTells.auditPeakFallbacks() == 0);
      if (!NIGHT_ONLY) {
         s.command("day_bench", GAME, 0.0F, "time set 6000");
         this.bench(s);
      }

      s.action("restore", GAME, 0.2F, (mc, x) -> {
         this.sampling = false;
         CloverMoveVfxRenderer.qaHide(false);
         CloverMoveVfxRenderer.qaExactTick(false);
         HageQa.onServer(mc, p -> {
            p.level().getServer().tickRateManager().setFrozen(false);
            this.swarmCasting = false;
            this.clearActors();
            this.terrain(p.level(), false);
            return null;
         });
         NeoForge.EVENT_BUS.unregister(this.hold);
         NeoForge.EVENT_BUS.unregister(this.onFrame);
         CloverClientConfig.clearFramingPreview();
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.options.fov().set(this.savedFov);
         mc.options.setCameraType(this.savedCamera);
         mc.options.enableVsync().set(this.savedVsync);
         mc.options.framerateLimit().set(this.savedLimit);
         mc.options.inactivityFpsLimit().set(this.savedIdle);
         if (mc.gui.hud.isHidden() != this.savedHud) {
            mc.gui.hud.toggle();
         }

         if (!this.samples.isEmpty()) {
            Files.writeString(x.output().resolve("witch-frame-cost.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.samples));
         }
      });
      s.command("day_again", GAME, 0.0F, "time set 6000");
      s.done(GAME, 0.4F);
   }

   private void pass(ClientAudit.Script s, EventWitchSpellsScenario.Spell spell, String light, boolean strip) {
      String tag = spell.key + "_" + light;
      s.action("stage_" + tag, GAME, 0.0F, (mc, x) -> HageQa.onServer(mc, p -> {
         this.stage(p, spell);
         return null;
      }));
      s.waitFor("tracked_" + tag, GAME, 0.0F, 12.0F, mc -> this.expectedId >= 0 && mc.level.getEntity(this.expectedId) instanceof CloverPerson);
      this.view(s, tag + "_frame", "side");
      settle(s, tag + "_chunks", 30);
      s.action(
         "cast_" + tag,
         GAME,
         0.0F,
         (mc, x) -> HageQa.onServer(
            mc,
            p -> {
               CloverPerson witch = this.actors.getFirst().person();
               TellShape tell = WorldEventPerfBridge.witchCast(witch, spell.moveId, this.aim);
               this.castAt = witch.position();
               x.log(
                  tag
                     + ": server time "
                     + witch.level().getGameTime()
                     + ", witch at "
                     + fmt(witch.position())
                     + ", aim "
                     + fmt(this.aim)
                     + ", tell "
                     + tell.kind()
               );
               return null;
            }
         )
      );
      int tick = 4;
      if (spell.firstTick > tick) {
         this.advance(s, tag + "_to_" + spell.firstTick, spell.firstTick - tick);
         tick = spell.firstTick;
      }

      int end = strip ? spell.last : spell.impact;

      while (true) {
         if (tick != spell.impact) {
            if (strip) {
               settle(s, tag + "_strip_settle_" + tick, 3);
            }
         } else {
            for (String v : VIEWS) {
               this.view(s, tag + "_" + v + "_t" + tick, v);
               settle(s, tag + "_" + v + "_settle", 8);
               s.action(tag + "_" + v + "_probe", GAME, 0.0F, (mc, x) -> x.log(this.probe(mc, tag + " " + v)));
               s.capture("game_" + tag + "_" + v + "_t" + tick, GAME, 0.0F);
            }

            if (strip) {
               this.view(s, tag + "_back_side", "side");
               settle(s, tag + "_back_settle", 8);
            }
         }

         if (strip) {
            s.capture("strip_" + spell.key + "_t" + String.format(Locale.ROOT, "%02d", tick), GAME, 0.0F);
         }

         if (spell.mounted) {
            this.hovering(s, tag + "_hover_t" + tick, spell, tick);
         }

         if (tick >= end) {
            return;
         }

         int step = tick < spell.impact && tick + 2 > spell.impact ? spell.impact - tick : 2;
         if (!strip) {
            step = spell.mounted && tick < 6 ? 6 - tick : spell.impact - tick;
         }

         this.advance(s, tag + "_step_" + tick, step);
         tick += step;
      }
   }

   private void stage(ServerPlayer p, EventWitchSpellsScenario.Spell spell) {
      ServerLevel level = p.level();
      level.getServer().tickRateManager().setFrozen(true);
      this.clearActors();
      long now = level.getGameTime();
      this.aim = ground(level, 96.5, 96.5);
      EventWitchSpellsScenario.Actor actor;
      if (spell.mounted) {
         int age = castAge(spell, level);
         actor = this.spawn(level, spell.lane, now - age, true, Vec3.ZERO, 0.0F);
      } else {
         Vec3 at = ground(level, 92.0, 97.0);
         float yaw = (float)Math.toDegrees(Math.atan2(-(this.aim.x - at.x), this.aim.z - at.z));
         actor = this.spawn(level, spell.lane, now - 340L, false, at, yaw);
      }

      Vec3 w = actor.person().position();
      if (spell.key.equals("rake")) {
         Vec3 run = new Vec3(this.aim.x - w.x, 0.0, this.aim.z - w.z).normalize();
         this.aim = ground(level, w.x + run.x * 6.0, w.z + run.z * 6.0);
      }

      Vec3 dir = new Vec3(w.x - this.aim.x, 0.0, w.z - this.aim.z).normalize();
      Vec3 side = new Vec3(dir.z, 0.0, -dir.x);
      double length = Math.hypot(w.x - this.aim.x, w.z - this.aim.z);
      this.sideFocus = new Vec3((w.x + this.aim.x) / 2.0, Math.max(this.aim.y, Math.min(w.y, this.aim.y + 2.0)) + 0.9, (w.z + this.aim.z) / 2.0);
      this.sideEye = this.sideFocus.add(side.scale(length * 0.95 + 4.5)).add(0.0, 0.4, 0.0);
      this.expectedId = actor.person().getId();
   }

   private void hovering(ClientAudit.Script s, String name, EventWitchSpellsScenario.Spell spell, int tick) {
      s.action(name, GAME, 0.0F, (mc, x) -> {
         CloverMoveDef def = CloverMoveVfxRenderer.def(spell.moveId);
         double until = def == null ? Double.NaN : def.beat(spell.hover);
         double moved = HageQa.onServer(mc, p -> this.actors.getFirst().person().position().distanceTo(this.castAt));
         x.log(String.format(Locale.ROOT, "%s: moved %.3f from the cast spot (hover until t%.0f)", name, moved, until));
         if (!Double.isFinite(until)) {
            x.fail(name + ": no " + spell.hover + " beat");
         } else if (tick <= until && moved > 0.02) {
            x.fail(name + ": she left her cast spot by " + moved);
         } else if (tick >= until + 8.0 && moved < 0.05) {
            x.fail(name + ": she still hovers " + (tick - until) + " ticks after t" + until);
         }
      });
   }

   private static int castAge(EventWitchSpellsScenario.Spell spell, ServerLevel level) {
      String var2 = spell.key;
      switch (var2) {
         case "ash":
            for (int axx = 0; axx < 600; axx++) {
               if (WitchFlight.ashVolley(spell.lane, axx)) {
                  return axx;
               }
            }
            break;
         case "thread":
            for (int ax = 0; ax < 600; ax++) {
               if (WitchFlight.threadSnap(spell.lane, ax)) {
                  return ax;
               }
            }
            break;
         default:
            int best = -1;
            double bestAlt = 99.0;

            for (int a = 1; a < 2400; a++) {
               if (WitchFlight.ashVolley(spell.lane, a) && a >= 100) {
                  WitchFlight.Sample pose = WitchFlight.sample(spell.lane, a);
                  double d = Math.hypot(pose.x(), pose.z());
                  if (pose.altitude() <= 1.85 && d <= 9.0 && d >= 6.5) {
                     return a;
                  }

                  if (pose.altitude() < bestAlt) {
                     bestAlt = pose.altitude();
                     best = a;
                  }
               }
            }

            return best;
      }

      throw new IllegalStateException("No cast age for " + spell.key);
   }

   private EventWitchSpellsScenario.Actor spawn(ServerLevel level, int lane, long birth, boolean mounted, Vec3 at, float yaw) {
      WitchFlight.Sample pose = WitchFlight.sample(lane, level.getGameTime() - birth);
      Vec3 pos = mounted ? flightPos(level, pose) : at;
      CloverPerson person = CloverNpcs.spawnPerson(level, "event_witch", pos, mounted ? pose.yaw() : yaw, true);
      if (person == null) {
         throw new IllegalStateException("Witch spawn");
      } else {
         person.setLook(lane % 2 == 0 ? "event_witch" : "event_witch_thread");
         person.setNoAi(true);
         person.setNoGravity(true);
         person.setWitchFlight(lane, birth);
         if (!mounted) {
            person.setYRot(yaw);
            person.setYBodyRot(yaw);
            person.setYHeadRot(yaw);
         }

         EventWitchSpellsScenario.Actor actor = new EventWitchSpellsScenario.Actor(person, lane, birth, mounted);
         this.actors.add(actor);
         return actor;
      }
   }

   private static Vec3 flightPos(ServerLevel level, WitchFlight.Sample pose) {
      double x = 96.5 + pose.x();
      double z = 96.5 + pose.z();
      return new Vec3(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z)) + pose.altitude(), z);
   }

   private static Vec3 ground(ServerLevel level, double x, double z) {
      return new Vec3(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z)), z);
   }

   private void hold(Post event) {
      for (EventWitchSpellsScenario.Actor a : this.actors) {
         CloverPerson person = a.person();
         if (!person.isRemoved() && person.level() instanceof ServerLevel level && level.getServer() == event.getServer()) {
            long now = level.getGameTime();
            if (a.mounted()) {
               WitchFlight.Sample pose = WitchFlight.sample(a.lane(), person.witchFlightAge(now));
               Vec3 at = flightPos(level, pose);
               person.setDeltaMovement(Vec3.ZERO);
               person.setPos(at.x, at.y, at.z);
               person.setYRot(pose.yaw());
               person.setYBodyRot(pose.yaw());
               person.setYHeadRot(pose.yaw());
            }

            if (this.swarmCasting && level.getServer().tickRateManager().runsNormally() && now >= this.nextCast.getOrDefault(person, 0L)) {
               int i = this.actors.indexOf(a);
               String var10000;
               if (!a.mounted()) {
                  var10000 = "witch_curse_bloom";
               } else {
                  switch (i % 3) {
                     case 0:
                        var10000 = "witch_ash_volley";
                        break;
                     case 1:
                        var10000 = "witch_thread_snare";
                        break;
                     default:
                        var10000 = "witch_cinder_rake";
                  }
               }

               String move = var10000;
               Vec3 target = ground(level, 96.5 + (i % 3 - 1) * 2.0, 96.5 + (i % 2 == 0 ? 1.5 : -1.5));
               WorldEventPerfBridge.witchCast(person, move, target);
               this.nextCast.put(person, now + 60L + i * 7 % 20);
            }
         }
      }
   }

   private void clearActors() {
      for (EventWitchSpellsScenario.Actor a : this.actors) {
         a.person().discard();
      }

      this.actors.clear();
      this.nextCast.clear();
      this.expectedId = -1;
   }

   private void terrain(ServerLevel level, boolean build) {
      if (this.baseY == Integer.MIN_VALUE) {
         this.baseY = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(96.5) + 40, Mth.floor(96.5) + 40);
      }

      for (int dx = -14; dx <= 14; dx++) {
         for (int dz = -14; dz <= 14; dz++) {
            int x = Mth.floor(96.5) + dx;
            int z = Mth.floor(96.5) + dz;
            int h = build ? Mth.clamp((int)Math.round(0.9 * Math.sin(0.62 * x + 0.3) + 0.8 * Math.cos(0.47 * z) + 0.55), 0, 2) : 0;

            for (int y = 0; y < 3; y++) {
               BlockState state = y < h ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
               level.setBlock(new BlockPos(x, this.baseY + y, z), state, 2);
            }

            level.setBlock(new BlockPos(x, this.baseY - 1, z), (h > 0 ? Blocks.DIRT : Blocks.GRASS_BLOCK).defaultBlockState(), 2);
         }
      }
   }

   private void view(ClientAudit.Script s, String name, String view) {
      s.action("view_" + name, GAME, 0.0F, (mc, x) -> {
         mc.options.setCameraType(view.equals("shoulder") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         if (view.equals("shoulder")) {
            CloverClientConfig.previewFraming(new CloverClientConfig.Framing(2.3, 0.9, 1.5));
         } else {
            CloverClientConfig.clearFramingPreview();
         }

         OptionInstance var10000 = mc.options.fov();

         var10000.set(switch (view) {
            case "side" -> 50;
            case "target" -> 60;
            default -> 70;
         });
         HageQa.onServer(mc, p -> {
            Vec3 w = this.actors.isEmpty() ? this.aim.add(0.0, 3.0, 6.0) : this.actors.getFirst().person().position().add(0.0, 1.1, 0.0);
            Vec3 dir = new Vec3(w.x - this.aim.x, 0.0, w.z - this.aim.z).normalize();
            Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
            boolean shoulder = view.equals("shoulder");
            Vec3 eye;
            Vec3 focus;
            switch (view) {
               case "first":
               case "shoulder":
                  eye = this.aim.add(0.0, 1.62, 0.0);
                  focus = shoulder ? w.lerp(this.aim.add(0.0, 1.0, 0.0), 0.35) : w;
                  break;
               case "target":
                  Vec3 off = dir.yRot((float)Math.toRadians(70.0));
                  eye = this.aim.add(off.scale(6.5)).add(0.0, 2.4, 0.0);
                  focus = this.aim.add(0.0, 0.8, 0.0);
                  break;
               default:
                  eye = this.sideEye;
                  focus = this.sideFocus;
            }

            Vec3 lens = shoulder ? eye.add(dir.scale(-2.3)).add(right.scale(0.9)).add(0.0, 0.1, 0.0) : eye;
            Vec3 look = focus.subtract(lens);
            float yaw = (float)Math.toDegrees(Math.atan2(-look.x, look.z));
            float pitch = (float)(-Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z))));
            if (shoulder) {
               pitch = EventWitchArtScenario.shoulderPlayerPitch(pitch);
            }

            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(p.level(), eye.x, eye.y - p.getEyeHeight(), eye.z, Set.of(), yaw, pitch, true);
            return null;
         });
      });
   }

   private void advance(ClientAudit.Script s, String name, int ticks) {
      long[] goal = new long[]{Long.MAX_VALUE};
      s.action(name, GAME, 0.0F, (mc, x) -> {
         goal[0] = mc.level.getGameTime() + ticks;
         HageQa.onServer(mc, p -> {
            if (!p.level().getServer().tickRateManager().stepGameIfPaused(ticks)) {
               throw new IllegalStateException("QA clock not frozen");
            } else {
               return null;
            }
         });
      });
      s.waitFor(name + "_reached", GAME, 0.0F, 15.0F, mc -> mc.level.getGameTime() >= goal[0]);
   }

   private static void settle(ClientAudit.Script s, String name, int clientTicks) {
      int[] n = new int[]{0};
      s.waitFor(name, GAME, 0.0F, 10.0F, mc -> ++n[0] >= clientTicks);
   }

   private void bench(ClientAudit.Script s) {
      s.action(
         "bench_setup",
         GAME,
         0.0F,
         (mc, x) -> {
            Options o = mc.options;
            o.enableVsync().set(false);
            o.framerateLimit().set(260);
            o.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
            o.setCameraType(CameraType.FIRST_PERSON);
            o.fov().set(70);
            CloverClientConfig.clearFramingPreview();
            HageQa.onServer(
               mc,
               p -> {
                  ServerLevel level = p.level();
                  level.getServer().tickRateManager().setFrozen(false);
                  this.clearActors();
                  long now = level.getGameTime();

                  for (int lane = 0; lane < 16; lane += 2) {
                     this.spawn(level, lane, now - 40L - lane * 9, true, Vec3.ZERO, 0.0F);
                  }

                  for (int k = 0; k < 2; k++) {
                     double a = Math.toRadians(150 + k * 60);
                     Vec3 at = ground(level, 96.5 + Math.sin(a) * 4.5, 96.5 + Math.cos(a) * 4.5);
                     float yaw = (float)Math.toDegrees(Math.atan2(-(96.5 - at.x), 96.5 - at.z));
                     this.spawn(level, 1 + k * 2, now - 400L, false, at, yaw);
                  }

                  this.aim = ground(level, 96.5, 96.5);
                  Vec3 eye = new Vec3(96.5, this.aim.y + 7.0, 79.5);
                  Vec3 look = this.aim.add(0.0, 2.2, 0.0).subtract(eye);
                  p.teleportTo(
                     level,
                     eye.x,
                     eye.y - p.getEyeHeight(),
                     eye.z,
                     Set.of(),
                     (float)Math.toDegrees(Math.atan2(-look.x, look.z)),
                     (float)(-Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)))),
                     true
                  );
                  return null;
               }
            );
            x.log("swarm: " + this.actors.size() + " witches (EventBattleRules.liveCap caps live raiders at 10)");
         }
      );
      settle(s, "swarm_tracked", 60);

      for (int round = 0; round < 2; round++) {
         this.sample(s, "idle_" + round, false, false, round == 0 ? 2 : 110);
         this.sample(s, "casting_" + round, true, false, 70);
         this.sample(s, "casting_hidden_" + round, true, true, 20);
      }

      s.action("curse_cost_stage", GAME, 0.0F, (mc, x) -> HageQa.onServer(mc, p -> {
         this.swarmCasting = false;
         this.stage(p, SPELLS.get(3));
         return null;
      }));
      s.waitFor("curse_cost_tracked", GAME, 0.0F, 12.0F, mc -> this.expectedId >= 0 && mc.level.getEntity(this.expectedId) instanceof CloverPerson);
      this.view(s, "curse_cost_view", "side");
      settle(s, "curse_cost_chunks", 20);
      s.action("curse_cost_cast", GAME, 0.0F, (mc, x) -> HageQa.onServer(mc, p -> {
         WorldEventPerfBridge.witchCast(this.actors.getFirst().person(), "witch_curse_bloom", this.aim);
         return null;
      }));
      this.advance(s, "curse_cost_to_impact", 20);

      for (int round = 0; round < 2; round++) {
         this.frozenSample(s, "curse_frozen_drawn_" + round, false);
         this.frozenSample(s, "curse_frozen_hidden_" + round, true);
      }
   }

   private void sample(ClientAudit.Script s, String name, boolean casting, boolean hidden, int settleTicks) {
      s.action(name + "_mode", GAME, 0.0F, (mc, x) -> {
         this.swarmCasting = casting;
         CloverMoveVfxRenderer.qaHide(hidden);
      });
      settle(s, name + "_warm", settleTicks);
      this.window(s, name, 120);
   }

   private void frozenSample(ClientAudit.Script s, String name, boolean hidden) {
      s.action(name + "_mode", GAME, 0.0F, (mc, x) -> CloverMoveVfxRenderer.qaHide(hidden));
      settle(s, name + "_warm", 20);
      this.window(s, name, 80);
   }

   private void window(ClientAudit.Script s, String name, int clientTicks) {
      s.action(name + "_start", GAME, 0.0F, (mc, x) -> {
         this.frameCount = 0;
         this.quadSum = 0L;
         this.quadMax = 0L;
         this.lastFrame = 0L;
         this.sampling = true;
      });
      settle(s, name + "_window", clientTicks);
      s.action(name + "_stop", GAME, 0.0F, (mc, x) -> {
         this.sampling = false;
         if (this.frameCount < 30) {
            x.fail("frame cost " + name + ": only " + this.frameCount + " frames");
         } else {
            long[] sorted = Arrays.copyOf(this.frames, this.frameCount);
            Arrays.sort(sorted);
            FrameTimeRules.Summary summary = FrameTimeRules.summarize(this.frames, this.frameCount);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("frames", this.frameCount);
            row.put("p50_ms", round(FrameTimeRules.percentile(sorted, this.frameCount, 50.0) / 1000000.0));
            row.put("p95_ms", round(FrameTimeRules.percentile(sorted, this.frameCount, 95.0) / 1000000.0));
            row.put("p99_ms", round(summary.p99Ms()));
            row.put("avg_fps", round(summary.avgFps()));
            row.put("vfx_quads_avg", this.frameCount == 0 ? 0L : this.quadSum / this.frameCount);
            row.put("vfx_quads_max", this.quadMax);
            row.put("witches", this.actors.size());
            row.put("pack", CloverMoveVfxRenderer.packInUse());
            this.samples.computeIfAbsent(name.replaceAll("_\\d+$", ""), k -> new ArrayList<>()).add(row);
            x.log("frame cost " + name + ": " + row);
         }
      });
   }

   private String probe(Minecraft mc, String what) {
      long now = mc.level.getGameTime();
      CastStartPayload run = ClientCasts.active(this.expectedId, now);
      CloverActiveCasts.Cast drawn = CloverActiveCasts.get(this.expectedId);
      return String.format(
         Locale.ROOT,
         "probe %s: client time %d, run %s, drawn %s, quads %d",
         what,
         now,
         run == null ? "none" : run.moveId() + "@" + run.startTick() + " origin " + fmt(run.origin()),
         drawn == null ? "none" : drawn.move().id() + "@" + drawn.startTick(),
         CloverMoveVfxRenderer.lastQuads()
      );
   }

   private static double round(double v) {
      return Math.round(v * 100.0) / 100.0;
   }

   private static String fmt(Vec3 v) {
      return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", v.x, v.y, v.z);
   }

   private record Actor(CloverPerson person, int lane, long birth, boolean mounted) {
   }

   private record Spell(String key, String moveId, int lane, int firstTick, int impact, int last, boolean mounted, String hover) {
   }
}
