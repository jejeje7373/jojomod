package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class LotusDomeRunQa {
   static final boolean DOME_RUN = "1".equals(System.getenv("CLOVER_QA_LOTUS_DOME_RUN")) || "true".equalsIgnoreCase(System.getenv("CLOVER_QA_LOTUS_DOME_RUN"));
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double[] SPEEDS = new double[]{0.215, 0.28, 0.35};
   private static final int[] STARTS = new int[]{0, 30};
   private static final int PASSES = 4;
   private static final int LIVE_NOW = 66;
   private static final int LIVE_PROPOSED = 30;
   private static final Vec3 AIM = new Vec3(0.0, 0.12, 7.0);
   private static final Object[][] RUNNERS = new Object[][]{
      {"r0", 0.0, 0.0, 90.0}, {"r3_radial", 3.0, 50.0, 50.0}, {"r3_45", 3.0, 130.0, 175.0}, {"r6_radial", 6.0, 250.0, 250.0}, {"r6_45", 6.0, 300.0, 345.0}
   };
   private final Supplier<Vec3> ground;
   private final List<LotusDomeRunQa.Track> tracks = new CopyOnWriteArrayList<>();
   private final JsonArray rows = new JsonArray();
   private volatile long castStart = -1L;
   private long keyTick;
   private int casterId;
   private final int[] streak = new int[]{0};
   private final Consumer<Post> serverTick = e -> {
      for (LotusDomeRunQa.Track t : this.tracks) {
         if (!t.done) {
            this.step(t);
         }
      }
   };
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damageEvent = e -> {
      if (!e.getEntity().level().isClientSide()) {
         for (LotusDomeRunQa.Track t : this.tracks) {
            if (t.mob == e.getEntity()) {
               t.damage.add(new double[]{e.getEntity().level().getGameTime(), e.getHealthDamage(), e.getSource().is(CloverLotusCombat.SMOKE) ? 1.0 : 0.0});
            }
         }
      }
   };

   LotusDomeRunQa(Supplier<Vec3> ground) {
      this.ground = ground;
   }

   private static double flat(Vec3 a, Vec3 b) {
      return Math.sqrt(a.subtract(b).horizontalDistanceSqr());
   }

   private static double r2(double v) {
      return Math.round(v * 100.0) / 100.0;
   }

   private static Vec3 heading(double deg) {
      double a = Math.toRadians(deg);
      return new Vec3(Math.sin(a), 0.0, Math.cos(a));
   }

   private void step(LotusDomeRunQa.Track t) {
      Mob mob = t.mob;
      if (mob.isAlive() && !mob.isRemoved()) {
         long now = mob.level().getGameTime();
         CloverLotusStatus st = CloverLotusStatus.of(mob);
         if (t.begin != Long.MAX_VALUE) {
            t.samples.add(new LotusDomeRunQa.Sample(now, mob.position(), st.inside(), st.stacks()));
         }

         double run = now < t.begin ? 0.0 : (now + 1L - t.begin) * t.speed;
         mob.setPos(t.start.add(t.dir.scale(run)));
         mob.setDeltaMovement(Vec3.ZERO);
         if (now >= t.until) {
            t.done = true;
         }
      } else {
         t.done = true;
      }
   }

   private void listen(boolean on) {
      if (on) {
         NeoForge.EVENT_BUS.addListener(this.serverTick);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damageEvent);
      } else {
         NeoForge.EVENT_BUS.unregister(this.serverTick);
         NeoForge.EVENT_BUS.unregister(this.damageEvent);
      }
   }

   private static Mob spawn(ServerLevel level, Vec3 at) {
      Mob mob = (Mob)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      mob.addTag("clover_qa_lotus");
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120.0);
      mob.setHealth(120.0F);
      mob.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
      level.addFreshEntity(mob);
      return mob;
   }

   void run(ClientAudit.Script s) {
      CloverLotusKit.Page page = CloverLotusKit.page("lotus_degenerate_kings_smoke_prison");
      s.action(
         "dome_run_listeners",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.listen(true);
            audit.log(
               "lotus dome run: radius "
                  + page.radius()
                  + " inner "
                  + page.inner()
                  + " height "
                  + page.height()
                  + " pad "
                  + page.pad()
                  + " tell "
                  + page.tell()
                  + " active "
                  + page.active()
                  + "-"
                  + page.end()
                  + " pulse "
                  + page.pulse()
                  + " every "
                  + CloverLotusKit.exposure().every()
                  + " assistPull "
                  + page.assistPull()
            );
         }
      );

      for (double speed : SPEEDS) {
         for (int delay : STARTS) {
            for (int i = 0; i < 4; i++) {
               this.cast(s, speed, delay, i);
            }
         }
      }

      s.action(
         "dome_run_report",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.listen(false);
            audit.log(
               "lotus dome | speed | start | runner | hits/passes | first dmg age | damage | left hit vol age | left drawn 6.9 age | drawn@66+ | drawn@30+"
            );
            JsonArray summary = new JsonArray();
            List<String> keys = new ArrayList<>();

            for (JsonElement el : this.rows) {
               JsonObject r = el.getAsJsonObject();
               String k = r.get("speed").getAsDouble() + "|" + r.get("start").getAsInt() + "|" + r.get("runner").getAsString();
               if (!keys.contains(k)) {
                  keys.add(k);
               }
            }

            for (String k : keys) {
               int hits = 0;
               int n = 0;
               StringBuilder first = new StringBuilder();
               StringBuilder dmg = new StringBuilder();
               StringBuilder leftVol = new StringBuilder();
               StringBuilder leftDrawn = new StringBuilder();
               int d66 = 0;
               int d30 = 0;

               for (JsonElement elx : this.rows) {
                  JsonObject r = elx.getAsJsonObject();
                  if (k.equals(r.get("speed").getAsDouble() + "|" + r.get("start").getAsInt() + "|" + r.get("runner").getAsString())) {
                     n++;
                     if (r.get("hit").getAsBoolean()) {
                        hits++;
                     }

                     first.append(r.get("firstDamageAge").getAsLong()).append(' ');
                     dmg.append(r.get("damage").getAsDouble()).append(' ');
                     leftVol.append(r.get("leftHitVolumeAge").getAsLong()).append(' ');
                     leftDrawn.append(r.get("leftDrawnAge").getAsLong()).append(' ');
                     if (r.get("inDrawnWhileLiveNow").getAsBoolean()) {
                        d66++;
                     }

                     if (r.get("inDrawnFrom30").getAsBoolean()) {
                        d30++;
                     }
                  }
               }

               JsonObject o = new JsonObject();
               String[] p = k.split("\\|");
               o.addProperty("speed", Double.parseDouble(p[0]));
               o.addProperty("start", Integer.parseInt(p[1]));
               o.addProperty("runner", p[2]);
               o.addProperty("hits", hits);
               o.addProperty("passes", n);
               o.addProperty("inDrawnWhileLiveNow", d66);
               o.addProperty("inDrawnFrom30", d30);
               summary.add(o);
               audit.log(
                  "lotus dome | "
                     + p[0]
                     + " | "
                     + p[1]
                     + " | "
                     + p[2]
                     + " | "
                     + hits
                     + "/"
                     + n
                     + " | "
                     + first.toString().trim()
                     + " | "
                     + dmg.toString().trim()
                     + " | "
                     + leftVol.toString().trim()
                     + " | "
                     + leftDrawn.toString().trim()
                     + " | "
                     + d66
                     + "/"
                     + n
                     + " | "
                     + d30
                     + "/"
                     + n
               );
            }

            JsonObject json = new JsonObject();
            json.add("rows", this.rows);
            json.add("summary", summary);

            try {
               Files.writeString(audit.output().resolve("lotus_dome_run.json"), new GsonBuilder().setPrettyPrinting().create().toJson(json));
            } catch (IOException var18) {
               audit.log("lotus_dome_run.json not written: " + var18);
            }

            HageQa.result(audit, "dome_run_measured", this.rows.size() > 0, this.rows.size() + " runner passes");
            HageQa.onServer(
               mc,
               pl -> {
                  pl.level()
                     .getEntitiesOfClass(Mob.class, pl.getBoundingBox().inflate(40.0), m -> m.entityTags().contains("clover_qa_lotus"))
                     .forEach(Entity::discard);
                  pl.setGameMode(GameType.CREATIVE);
                  return null;
               }
            );
            mc.options.setCameraType(CameraType.FIRST_PERSON);
         }
      );
   }

   private void cast(ClientAudit.Script s, double speed, int delay, int pass) {
      String label = "dome_" + String.valueOf(speed).replace('.', 'p') + "_s" + delay + "_" + pass;
      double mirror = pass % 2 == 0 ? 1.0 : -1.0;
      s.action(label + "_setup", GAME, 0.0F, (mc, audit) -> {
         this.tracks.clear();
         this.castStart = -1L;
         this.streak[0] = 0;
         Vec3 g = this.ground.get();
         Vec3 c = g.add(AIM);
         HageQa.onServer(mc, p -> {
            p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40.0), m -> m.entityTags().contains("clover_qa_lotus")).forEach(Entity::discard);

            for (String id : CloverLotusKit.PAGES) {
               p.getCooldowns().removeCooldown(BlockClover.id(id));
            }

            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(p.level(), g.x, g.y, g.z, Set.of(), 0.0F, 0.0F, true);
            p.setHealth(p.getMaxHealth());
            CloverMana.fill(p);
            ServerLevel level = p.level();

            for (Object[] r : RUNNERS) {
               Vec3 start = c.add(heading((Double)r[2]).scale((Double)r[1]).multiply(mirror, 1.0, 1.0));
               Vec3 dir = heading((Double)r[3]).multiply(mirror, 1.0, 1.0);
               this.tracks.add(new LotusDomeRunQa.Track((String)r[0], spawn(level, start), start, dir, speed, delay));
            }

            if (delay == 30) {
               for (double off : new double[]{2.0, 5.0}) {
                  Vec3 start = c.add(-7.5 * mirror, 0.0, off);
                  Vec3 dir = new Vec3(mirror, 0.0, 0.0);
                  this.tracks.add(new LotusDomeRunQa.Track("cross_chord" + (int)off, spawn(level, start), start, dir, speed, delay));
               }
            }

            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.waitFor(
         label + "_aim",
         GAME,
         0.0F,
         12.0F,
         mc -> ShoulderAimScenario.aimAt(mc, this.ground.get().add(AIM), this.streak) && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
      );
      s.action(label + "_key", GAME, 0.0F, (mc, audit) -> {
         this.keyTick = mc.level.getGameTime();
         this.casterId = mc.player.getId();
         HageQa.castPage(mc, "lotus_degenerate_kings_smoke_prison");
      });
      s.waitFor(label + "_accepted", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "lotus_degenerate_kings_smoke_prison".equals(cast.moveId()) && cast.startTick() >= this.keyTick - 2L) {
            this.castStart = cast.startTick();

            for (LotusDomeRunQa.Track t : this.tracks) {
               t.until = this.castStart + 175L;
               t.begin = this.castStart + t.delay;
            }

            return true;
         } else {
            return mc.level.getGameTime() - this.keyTick > 60L;
         }
      });
      s.waitFor(label + "_measured", GAME, 0.0F, 20.0F, mc -> this.castStart < 0L || this.tracks.stream().allMatch(t -> t.done));
      s.action(label + "_read", GAME, 0.0F, (mc, audit) -> {
         if (this.castStart < 0L) {
            audit.log(label + " NOT FIRED");

            for (LotusDomeRunQa.Track t : this.tracks) {
               t.done = true;
            }
         } else {
            List<CloverLotusEventPayload> seen = ClientLotusEffects.events(this.casterId, this.castStart);
            Vec3 centre = null;

            for (CloverLotusEventPayload e : seen) {
               if (e.event().equals("tell") || e.event().equals("steer")) {
                  centre = e.pos();
               }
            }

            Vec3 aimed = this.ground.get().add(AIM);
            if (centre == null) {
               centre = aimed;
            }

            for (LotusDomeRunQa.Track t : this.tracks) {
               JsonObject r = this.row(t, seen, centre, aimed, speed, delay, pass);
               this.rows.add(r);
               audit.log(label + " " + t.label + " " + r.toString());
            }
         }
      });
   }

   private JsonObject row(LotusDomeRunQa.Track t, List<CloverLotusEventPayload> seen, Vec3 centre, Vec3 aimed, double speed, int delay, int pass) {
      CloverLotusKit.Page page = CloverLotusKit.page("lotus_degenerate_kings_smoke_prison");
      double drawn = page.radius() + page.pad();
      JsonObject r = new JsonObject();
      r.addProperty("speed", speed);
      r.addProperty("start", delay);
      r.addProperty("runner", t.label);
      r.addProperty("pass", pass);
      r.addProperty("centreError", r2(flat(centre, aimed)));
      r.addProperty("startRadius", r2(flat(t.start, centre)));
      List<double[]> smoke = t.damage.stream().filter(d -> d[2] == 1.0).toList();
      List<CloverLotusEventPayload> pulses = seen.stream().filter(e -> e.event().equals("pulse") && e.targetId() == t.mob.getId()).toList();
      r.addProperty("hit", !smoke.isEmpty() || !pulses.isEmpty());
      r.addProperty("firstDamageAge", smoke.isEmpty() ? -1L : (long)smoke.getFirst()[0] - this.castStart);
      r.addProperty("damage", r2(smoke.stream().mapToDouble(d -> d[1]).sum()));
      r.addProperty("pulses", pulses.stream().map(e -> e.value() + "@" + (e.tick() - this.castStart)).toList().toString());
      LotusDomeRunQa.Sample lastIn = null;
      LotusDomeRunQa.Sample lastDrawn = null;
      boolean live66 = false;
      boolean from30 = false;

      for (LotusDomeRunQa.Sample x : t.samples) {
         long age = x.tick() - this.castStart;
         if (x.inside()) {
            lastIn = x;
         }

         boolean inDrawn = flat(x.pos(), centre) <= drawn;
         if (inDrawn) {
            lastDrawn = x;
         }

         if (inDrawn && age >= 66L && age < page.end()) {
            live66 = true;
         }

         if (inDrawn && age >= 30L && age < page.end()) {
            from30 = true;
         }
      }

      r.addProperty("insideTicks", t.samples.stream().filter(LotusDomeRunQa.Sample::inside).count());
      r.addProperty("leftHitVolumeAge", lastIn == null ? -1L : lastIn.tick() + 1L - this.castStart);
      r.addProperty("leftHitVolumeR", lastIn == null ? -1.0 : r2(flat(lastIn.pos(), centre)));
      boolean stillDrawn = lastDrawn != null && lastDrawn == t.samples.getLast();
      r.addProperty("leftDrawnAge", lastDrawn == null ? -1L : (stillDrawn ? 999L : lastDrawn.tick() + 1L - this.castStart));
      r.addProperty("inDrawnWhileLiveNow", live66);
      r.addProperty("inDrawnFrom30", from30);
      return r;
   }

   private record Sample(long tick, Vec3 pos, boolean inside, int stacks) {
   }

   private static final class Track {
      final String label;
      final Mob mob;
      final Vec3 start;
      final Vec3 dir;
      final double speed;
      final int delay;
      final List<LotusDomeRunQa.Sample> samples = new ArrayList<>();
      final List<double[]> damage = new ArrayList<>();
      volatile long begin = Long.MAX_VALUE;
      volatile long until = Long.MAX_VALUE;
      volatile boolean done;

      Track(String label, Mob mob, Vec3 start, Vec3 dir, double speed, int delay) {
         this.label = label;
         this.mob = mob;
         this.start = start;
         this.dir = dir;
         this.speed = speed;
         this.delay = delay;
      }
   }
}
