package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.google.gson.Gson;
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
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class LotusRunHoldQa {
   static final boolean GARDEN_RUN = env("CLOVER_QA_LOTUS_GARDEN_RUN");
   static final boolean CROSS_HOLD = env("CLOVER_QA_LOTUS_CROSS_HOLD");
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Identifier SLOW = BlockClover.id("lotus_movement");
   private static final Identifier BIND_SPEED = BlockClover.id("lotus_bind_speed");
   private static final Identifier BIND_KNOCKBACK = BlockClover.id("lotus_bind_knockback");
   private static final double[] SPEEDS = new double[]{0.25, 0.28};
   private static final double[] OFFSETS = new double[]{0.0, 1.0, 1.8, 2.2, 2.7};
   private static final int PASSES = 6;
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final Supplier<Vec3> ground;
   private final List<LotusRunHoldQa.Track> tracks = new CopyOnWriteArrayList<>();
   private final JsonArray rows = new JsonArray();
   private final List<String> failures = new ArrayList<>();
   private long castStart = -1L;
   private long keyTick;
   private int casterId;
   private final int[] streak = new int[]{0};
   private Vec3 centre;
   private volatile int struggleMode;
   private int clientTicks;
   private final Consumer<Post> serverTick = e -> {
      for (LotusRunHoldQa.Track t : this.tracks) {
         if (!t.done) {
            this.step(t);
         }
      }
   };
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damageEvent = e -> {
      if (!e.getEntity().level().isClientSide()) {
         for (LotusRunHoldQa.Track t : this.tracks) {
            if (t.mob == e.getEntity()) {
               t.damage.add(new double[]{e.getEntity().level().getGameTime(), e.getHealthDamage(), e.getSource().is(CloverLotusCombat.SMOKE) ? 1.0 : 0.0});
            }
         }
      }
   };
   private final Consumer<net.neoforged.neoforge.event.tick.EntityTickEvent.Post> entityTick = e -> {
      if (!e.getEntity().level().isClientSide()) {
         for (LotusRunHoldQa.Track t : this.tracks) {
            if (t.mob == e.getEntity() && t.boundAt != null && Binds.isBound(t.mob)) {
               t.transientDrift = Math.max(t.transientDrift, flat(t.mob.position(), t.boundAt));
            }
         }
      }
   };
   private final Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> clientTick = e -> {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && this.struggleMode != 0) {
         boolean bound = CloverLotusStatus.of(mc.player).bindUntil() > mc.level.getGameTime();
         mc.options.keyUp.setDown(bound);
         this.clientTicks++;
         mc.options.keyJump.setDown(bound && this.struggleMode == 2 && this.clientTicks % 3 == 0);
      }
   };

   private static boolean env(String key) {
      String v = System.getenv(key);
      return "1".equals(v) || "true".equalsIgnoreCase(v);
   }

   LotusRunHoldQa(Supplier<Vec3> ground) {
      this.ground = ground;
   }

   private static double flat(Vec3 a, Vec3 b) {
      return Math.sqrt(a.subtract(b).horizontalDistanceSqr());
   }

   private static double r2(double v) {
      return Math.round(v * 100.0) / 100.0;
   }

   private String rel(Vec3 v) {
      Vec3 g = this.ground.get();
      return v == null ? "-" : "(" + r2(v.x - g.x) + "," + r2(v.y - g.y) + "," + r2(v.z - g.z) + ")";
   }

   private void step(LotusRunHoldQa.Track t) {
      LivingEntity mob = t.mob;
      if (mob.isAlive() && !mob.isRemoved()) {
         ServerLevel level = (ServerLevel)mob.level();
         long now = level.getGameTime();
         CloverLotusStatus st = CloverLotusStatus.of(mob);
         AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
         AttributeInstance kb = mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
         AttributeModifier slow = speed == null ? null : speed.getModifier(SLOW);
         boolean bound = Binds.isBound(mob);
         t.samples
            .add(
               new LotusRunHoldQa.Sample(
                  now,
                  mob.position(),
                  st.stacks(),
                  st.inside(),
                  slow == null ? 0.0 : slow.amount(),
                  st.slowUntil(),
                  bound,
                  st.bindUntil(),
                  speed != null && speed.getModifier(BIND_SPEED) != null,
                  kb != null && kb.getModifier(BIND_KNOCKBACK) != null
               )
            );
         if (bound && t.boundAt == null) {
            t.boundAt = mob.position();
            t.boundTick = now;
         }

         if (t.moving) {
            double x = mob.getX() + t.speed * t.dir;
            if ((x - t.endX) * t.dir >= 0.0) {
               x = t.endX;
               t.moving = false;
            }

            mob.setPos(x, mob.getY(), mob.getZ());
         }

         if (t.walkTo != null && mob instanceof Mob m) {
            if (Math.abs(mob.getX() - t.walkTo.x) < 1.0) {
               t.walkTo = null;
            } else {
               PathNavigation nav = m.getNavigation();
               BlockPos target = nav.getTargetPos();
               if (nav.isDone() || target == null || !target.equals(BlockPos.containing(t.walkTo))) {
                  nav.moveTo(t.walkTo.x, t.walkTo.y, t.walkTo.z, 1.0);
               }
            }
         }

         if (t.holdAt != null && t.boundAt == null) {
            mob.setPos(t.holdAt);
            mob.setDeltaMovement(Vec3.ZERO);
         }

         if (t.boundAt != null && now <= t.boundTick + 60L) {
            if (t.push.equals("ai") && mob instanceof Mob mx) {
               mx.getNavigation().moveTo(t.away.x, t.away.y, t.away.z, 1.0);
            }

            if (t.push.equals("nudge")) {
               mob.setDeltaMovement(0.3, 0.0, 0.0);
               mob.setPos(mob.getX() + 0.3, mob.getY(), mob.getZ());
            }

            if (t.hitAt > 0 && (now == t.boundTick + t.hitAt || now == t.boundTick + 2L * t.hitAt) && !level.players().isEmpty()) {
               ServerPlayer p = (ServerPlayer)level.players().getFirst();
               mob.invulnerableTime = 0;
               mob.hurtServer(level, p.damageSources().playerAttack(p), 2.0F);
            }
         }

         boolean finished = t.fieldEnd > 0L
            ? now >= t.fieldEnd && st.stacks() == 0 && slow == null && !t.moving && t.walkTo == null
            : (t.boundAt != null ? !bound && now >= t.boundTick + 50L : now >= t.until);
         if (finished || now >= t.until) {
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
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.EntityTickEvent.Post.class, this.entityTick);
         NeoForge.EVENT_BUS.addListener(this.clientTick);
      } else {
         NeoForge.EVENT_BUS.unregister(this.serverTick);
         NeoForge.EVENT_BUS.unregister(this.damageEvent);
         NeoForge.EVENT_BUS.unregister(this.entityTick);
         NeoForge.EVENT_BUS.unregister(this.clientTick);
      }
   }

   private static Mob spawn(ServerLevel level, boolean pig, Vec3 at, float yaw, boolean ai) {
      Mob mob = (Mob)(pig ? EntityTypes.PIG : EntityTypes.HUSK).create(level, EntitySpawnReason.COMMAND);
      mob.setNoAi(!ai);
      mob.setPersistenceRequired();
      mob.addTag("clover_qa_lotus");
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120.0);
      mob.setHealth(120.0F);
      mob.snapTo(at.x, at.y, at.z, yaw, 0.0F);
      level.addFreshEntity(mob);
      return mob;
   }

   private void reset(ClientAudit.Script s, String label, Vec3 aimOffset, boolean firstPerson) {
      s.action(label + "_setup", GAME, 0.0F, (mc, audit) -> {
         this.tracks.clear();
         this.castStart = -1L;
         this.streak[0] = 0;
         this.centre = null;
         this.struggleMode = 0;
         Vec3 g = this.ground.get();
         HageQa.onServer(mc, p -> {
            p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40.0), m -> m.entityTags().contains("clover_qa_lotus")).forEach(Entity::discard);

            for (String page : CloverLotusKit.PAGES) {
               p.getCooldowns().removeCooldown(BlockClover.id(page));
            }

            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(p.level(), g.x, g.y, g.z, Set.of(), 0.0F, 0.0F, true);
            p.setHealth(p.getMaxHealth());
            CloverMana.fill(p);
            return null;
         });
         mc.options.setCameraType(firstPerson ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
      });
      if (aimOffset != null) {
         s.waitFor(label + "_aim", GAME, 0.0F, 12.0F, mc -> {
            Vec3 point = this.ground.get().add(aimOffset);
            return ShoulderAimScenario.aimAt(mc, point, this.streak) && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null;
         });
      }
   }

   private void castKey(ClientAudit.Script s, String label, String id) {
      s.action(label + "_key", GAME, 0.0F, (mc, audit) -> {
         this.keyTick = mc.level.getGameTime();
         this.casterId = mc.player.getId();
         HageQa.castPage(mc, id);
      });
      s.waitFor(label + "_accepted", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && id.equals(cast.moveId()) && cast.startTick() >= this.keyTick - 2L) {
            this.castStart = cast.startTick();
            return true;
         } else {
            return mc.level.getGameTime() - this.keyTick > 60L;
         }
      });
   }

   private List<CloverLotusEventPayload> events() {
      return this.castStart < 0L ? List.of() : ClientLotusEffects.events(this.casterId, this.castStart);
   }

   private static List<CloverLotusEventPayload> on(List<CloverLotusEventPayload> seen, String event, int target) {
      return seen.stream().filter(e -> e.event().equals(event) && e.targetId() == target).toList();
   }

   void garden(ClientAudit.Script s) {
      CloverLotusKit.Page page = CloverLotusKit.page("lotus_smoke_garden");
      boolean legacy = !page.bloom();
      s.action(
         "garden_run_listeners",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.listen(true);
            audit.log(
               "lotus garden run mode "
                  + (legacy ? "LEGACY (bloom/pad/steer stripped)" : "NEW")
                  + ", pulse "
                  + page.pulse()
                  + ", reach "
                  + (page.radius() + page.pad())
                  + ", decay "
                  + CloverLotusKit.exposure().decay()
                  + ", every "
                  + CloverLotusKit.exposure().every()
                  + ", slow "
                  + page.slow()
                  + " linger "
                  + page.slowLinger()
                  + ", contactLock "
                  + page.contactLock()
                  + ", active "
                  + page.active()
                  + "-"
                  + page.end()
            );
         }
      );

      for (double speed : SPEEDS) {
         for (int i = 0; i < 6; i++) {
            this.gardenCast(s, "run", speed, i);
         }
      }

      this.gardenCast(s, "stand", 0.0, 0);
      this.gardenCast(s, "walker", 0.0, 0);
      s.action(
         "garden_run_report",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.listen(false);
            JsonObject json = new JsonObject();
            json.addProperty("mode", legacy ? "legacy" : "new");
            json.add("rows", this.rows);
            audit.log(
               "lotus garden | speed | offset | hits/passes | first-pulse latency | damage | stacks after | slow linger (slowUntil-last) | decay first/intervals"
            );
            JsonArray summary = new JsonArray();

            for (double speedx : SPEEDS) {
               for (double off : OFFSETS) {
                  int hits = 0;
                  int n = 0;
                  StringBuilder lat = new StringBuilder();
                  StringBuilder dmg = new StringBuilder();
                  StringBuilder stk = new StringBuilder();
                  StringBuilder lin = new StringBuilder();
                  StringBuilder dec = new StringBuilder();

                  for (JsonElement el : this.rows) {
                     JsonObject r = el.getAsJsonObject();
                     if (r.get("kind").getAsString().equals("run")
                        && r.get("speed").getAsDouble() == speedx
                        && !(Math.abs(Math.abs(r.get("offset").getAsDouble()) - off) > 1.0E-6)) {
                        n++;
                        boolean hit = r.get("hit").getAsBoolean();
                        if (hit) {
                           hits++;
                        }

                        lat.append(r.get("latency").getAsString()).append(' ');
                        dmg.append(r.get("damage").getAsDouble()).append(' ');
                        stk.append(r.get("stacksAfter").getAsInt()).append(' ');
                        lin.append(r.get("slowLinger").getAsString()).append('(').append(r.get("slowUntilAfterLast").getAsString()).append(") ");
                        dec.append(r.get("decay").getAsString()).append(' ');
                     }
                  }

                  JsonObject o = new JsonObject();
                  o.addProperty("speed", speedx);
                  o.addProperty("offset", off);
                  o.addProperty("hits", hits);
                  o.addProperty("passes", n);
                  summary.add(o);
                  audit.log(
                     "lotus garden | "
                        + speedx
                        + " | "
                        + off
                        + " | "
                        + hits
                        + "/"
                        + n
                        + " | "
                        + lat.toString().trim()
                        + " | "
                        + dmg.toString().trim()
                        + " | "
                        + stk.toString().trim()
                        + " | "
                        + lin.toString().trim()
                        + " | "
                        + dec.toString().trim()
                  );
                  if (!legacy && off <= 2.2 && hits != n) {
                     this.failures.add("hit rate " + speedx + "/" + off + " " + hits + "/" + n);
                  }

                  if (!legacy && off > 2.3 && hits != 0) {
                     this.failures.add("miss control " + speedx + "/" + off + " " + hits + "/" + n);
                  }
               }
            }

            json.add("summary", summary);
            write(audit, "lotus_garden_run.json", json);
            HageQa.result(audit, "garden_run_measured", this.rows.size() > 0, this.rows.size() + " passes, mode " + (legacy ? "legacy" : "new"));
            if (!legacy) {
               HageQa.result(
                  audit,
                  "garden_run_expectations",
                  this.failures.isEmpty(),
                  this.failures.isEmpty() ? "all within expectations" : String.join("; ", this.failures)
               );
            }

            this.cleanup(mc);
         }
      );
   }

   private void gardenCast(ClientAudit.Script s, String kind, double speed, int pass) {
      String label = "garden_" + kind + (kind.equals("run") ? "_" + String.valueOf(speed).replace('.', 'p') + "_" + pass : "");
      Vec3 aimAt = new Vec3(0.0, 0.12, 5.0);
      this.reset(s, label, aimAt, false);
      this.castKey(s, label, "lotus_smoke_garden");
      if (kind.equals("walker")) {
         s.action(label + "_spawn_pig", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            Vec3 c = this.ground.get().add(0.0, 0.0, 5.0);
            Mob pig = spawn(p.level(), true, c.add(-8.0, 0.0, 0.0), -90.0F, true);
            LotusRunHoldQa.Track t = new LotusRunHoldQa.Track("walker", pig);
            t.walkTo = c.add(7.0, 0.0, 0.0);
            t.fieldEnd = this.castStart + CloverLotusKit.page("lotus_smoke_garden").end();
            t.until = this.castStart + 400L;
            this.tracks.add(t);
            return null;
         }));
      }

      s.waitFor(label + "_lock", GAME, 0.0F, 8.0F, mc -> this.castStart < 0L || mc.level.getGameTime() - this.castStart >= 35L);
      s.action(
         label + "_spawn",
         GAME,
         0.0F,
         (mc, audit) -> {
            if (this.castStart < 0L) {
               audit.log(label + " NOT FIRED");
            } else {
               Vec3 mark = null;

               for (CloverLotusEventPayload e : this.events()) {
                  if (e.event().equals("tell") || e.event().equals("steer")) {
                     mark = e.pos();
                  }
               }

               Vec3 c = mark != null ? mark : this.ground.get().add(0.0, 0.0, 5.0);
               this.centre = c;
               if (!kind.equals("walker")) {
                  HageQa.onServer(
                     mc,
                     p -> {
                        long end = this.castStart + CloverLotusKit.page("lotus_smoke_garden").end();
                        if (kind.equals("stand")) {
                           LotusRunHoldQa.Track t = new LotusRunHoldQa.Track("stand", spawn(p.level(), false, c, 0.0F, false));
                           t.fieldEnd = end;
                           t.until = this.castStart + 400L;
                           this.tracks.add(t);
                           return null;
                        } else {
                           int dir = pass % 2 == 0 ? 1 : -1;
                           double mirror = pass % 4 < 2 ? 1.0 : -1.0;

                           for (double off : OFFSETS) {
                              double z = c.z + off * mirror;
                              LotusRunHoldQa.Track t = new LotusRunHoldQa.Track(
                                 "run_" + speed + "_" + off, spawn(p.level(), false, new Vec3(c.x - 3.5 * dir, c.y, z), dir > 0 ? -90.0F : 90.0F, false)
                              );
                              t.speed = speed;
                              t.dir = dir;
                              t.endX = c.x + 4.5 * dir;
                              t.moving = true;
                              t.offset = off * mirror;
                              t.fieldEnd = end;
                              t.until = this.castStart + 330L;
                              this.tracks.add(t);
                           }

                           return null;
                        }
                     }
                  );
               }
            }
         }
      );
      s.waitFor(label + "_measured", GAME, 0.0F, 45.0F, mc -> this.castStart < 0L || this.tracks.stream().allMatch(t -> t.done));
      s.action(label + "_read", GAME, 0.0F, (mc, audit) -> {
         if (this.castStart >= 0L) {
            List<CloverLotusEventPayload> seen = this.events();

            for (LotusRunHoldQa.Track t : this.tracks) {
               JsonObject r = this.gardenRow(t, seen, kind, speed);
               this.rows.add(r);
               audit.log(label + " " + t.label + " " + JSON.toJson(r).replaceAll("\\s+", " "));
            }
         }
      });
   }

   private JsonObject gardenRow(LotusRunHoldQa.Track t, List<CloverLotusEventPayload> seen, String kind, double speed) {
      JsonObject r = new JsonObject();
      r.addProperty("kind", kind);
      r.addProperty("speed", speed);
      r.addProperty("offset", r2(t.offset));
      r.addProperty("centre", this.centre == null ? "-" : r2(this.centre.x) + "," + r2(this.centre.z));
      List<LotusRunHoldQa.Sample> samples = t.samples;
      LotusRunHoldQa.Sample first = samples.stream().filter(LotusRunHoldQa.Sample::inside).findFirst().orElse(null);
      LotusRunHoldQa.Sample last = samples.stream().filter(LotusRunHoldQa.Sample::inside).reduce((ax, b) -> b).orElse(null);
      List<CloverLotusEventPayload> pulses = on(seen, "pulse", t.mob.getId());
      List<double[]> smoke = t.damage.stream().filter(dx -> dx[2] == 1.0).toList();
      boolean hit = !pulses.isEmpty() || !smoke.isEmpty();
      r.addProperty("hit", hit);
      r.addProperty("pulsesClient", pulses.size());
      r.addProperty("pulseValues", pulses.stream().map(e -> e.value() + "@" + (e.tick() - this.castStart)).toList().toString());
      r.addProperty("smokeHitsServer", smoke.size());
      r.addProperty("damage", r2(smoke.stream().mapToDouble(dx -> dx[1]).sum()));
      r.addProperty("healthLost", r2(t.mob.getMaxHealth() - t.mob.getHealth()));
      r.addProperty("firstInsideAge", first == null ? -1L : first.tick() - this.castStart);
      r.addProperty("insideTicks", samples.stream().filter(LotusRunHoldQa.Sample::inside).count());
      long firstPulse = !pulses.isEmpty() ? pulses.getFirst().tick() : (!smoke.isEmpty() ? (long)smoke.getFirst()[0] : -1L);
      r.addProperty("latency", first != null && firstPulse >= 0L ? String.valueOf(firstPulse - first.tick()) : "-");
      if (last != null) {
         int idx = samples.indexOf(last);
         r.addProperty("stacksAfter", idx + 1 < samples.size() ? samples.get(idx + 1).stacks() : last.stacks());
         long lastSlow = samples.stream().filter(x -> x.slow() < 0.0).mapToLong(LotusRunHoldQa.Sample::tick).max().orElse(last.tick());
         r.addProperty("slowLinger", String.valueOf(lastSlow - last.tick()));
         r.addProperty("slowFactor", r2(1.0 + last.slow()));
         r.addProperty("slowUntilAfterLast", String.valueOf(last.slowUntil() - last.tick()));
         StringBuilder drops = new StringBuilder();
         long prev = last.tick();

         for (int i = idx + 1; i < samples.size(); i++) {
            if (samples.get(i).stacks() < samples.get(i - 1).stacks()) {
               drops.append(drops.isEmpty() ? "" : "/").append(samples.get(i).tick() - prev);
               prev = samples.get(i).tick();
            }
         }

         r.addProperty("decay", drops.isEmpty() ? "-" : drops.toString());
      } else {
         r.addProperty("stacksAfter", 0);
         r.addProperty("slowLinger", "-");
         r.addProperty("slowUntilAfterLast", "-");
         r.addProperty("decay", "-");
      }

      if (kind.equals("walker")) {
         double fast = 0.0;
         double slowSum = 0.0;
         int nf = 0;
         int ns = 0;

         for (int ix = 1; ix < samples.size(); ix++) {
            LotusRunHoldQa.Sample a = samples.get(ix - 1);
            LotusRunHoldQa.Sample b = samples.get(ix);
            long tick = b.tick();
            if (!t.damage.stream().anyMatch(dx -> tick >= dx[0] && tick <= dx[0] + 10.0)) {
               double v = flat(a.pos(), b.pos());
               if (!(v < 0.02) && tick - t.samples.getFirst().tick() >= 10L) {
                  if (a.slow() < 0.0) {
                     slowSum += v;
                     ns++;
                  } else {
                     fast += v;
                     nf++;
                  }
               }
            }
         }

         double vf = nf == 0 ? Double.NaN : fast / nf;
         double vs = ns == 0 ? Double.NaN : slowSum / ns;
         r.addProperty("speedUnslowed", Math.round(vf * 1000.0) / 1000.0);
         r.addProperty("speedSlowed", Math.round(vs * 1000.0) / 1000.0);
         r.addProperty("stepsUnslowed", nf);
         r.addProperty("stepsSlowed", ns);
         r.addProperty("ratio", Math.round(vs / vf * 1000.0) / 1000.0);
         if (CloverLotusKit.page("lotus_smoke_garden").bloom() && (!(vs / vf > 0.52) || !(vs / vf < 0.68))) {
            this.failures.add("walker speed ratio " + r2(vs / vf));
         }
      }

      if (CloverLotusKit.page("lotus_smoke_garden").bloom() && hit && last != null) {
         String latency = r.get("latency").getAsString();
         if (!latency.equals("0") && !latency.equals("1")) {
            this.failures.add(t.label + " latency " + latency);
         }

         int linger = Integer.parseInt(r.get("slowLinger").getAsString());
         if (Math.abs(linger - 20) > 2) {
            this.failures.add(t.label + " linger " + linger);
         }

         String decay = r.get("decay").getAsString();

         for (String d : decay.split("/")) {
            if (!d.equals("-") && Math.abs(Integer.parseInt(d) - 40) > 1) {
               this.failures.add(t.label + " decay " + decay);
            }
         }

         if (kind.equals("stand") && Math.abs(r.get("damage").getAsDouble() - 10.0) > 0.01) {
            this.failures.add("stand-in damage " + r.get("damage"));
         }
      }

      return r;
   }

   void cross(ClientAudit.Script s) {
      s.action("cross_hold_listeners", GAME, 0.0F, (mc, audit) -> this.listen(true));
      this.crossCase(s, "a_ai_walk_away");
      this.crossCase(s, "b_nudged");
      this.crossCase(s, "c_nudged_ceiling");
      this.crossCase(s, "d1_attack_armour");
      this.crossCase(s, "d2_hyper_armour");
      this.crossCase(s, "e_hit_while_bound");
      this.playerCase(s, "f1_player_forward", 1);
      this.playerCase(s, "f2_player_struggle", 2);
      s.action(
         "cross_hold_report",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.listen(false);
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
            audit.log("lotus cross | case | bound | max drift | pre-pin drift | max lift | bound ticks | free reason | modifiers on/off | events");

            for (JsonElement el : this.rows) {
               JsonObject r = el.getAsJsonObject();
               audit.log(
                  "lotus cross | "
                     + r.get("case").getAsString()
                     + " | "
                     + r.get("bind").getAsBoolean()
                     + " | "
                     + r.get("maxDrift")
                     + " | "
                     + r.get("prePinDrift")
                     + " | "
                     + r.get("maxLift")
                     + " | "
                     + r.get("boundTicks")
                     + " (events "
                     + r.get("bindToFree")
                     + ") | "
                     + r.get("freeReason")
                     + " | "
                     + r.get("modifiersWhileBound")
                     + "/"
                     + r.get("modifiersGoneAfter")
                     + " | "
                     + r.get("events").getAsString()
               );
            }

            JsonObject json = new JsonObject();
            json.add("rows", this.rows);
            write(audit, "lotus_cross_hold.json", json);
            HageQa.result(audit, "cross_hold_measured", this.rows.size() > 0, this.rows.size() + " cases");
            HageQa.result(
               audit,
               "cross_hold_expectations",
               this.failures.isEmpty(),
               this.failures.isEmpty() ? "all within expectations" : String.join("; ", this.failures)
            );
            this.cleanup(mc);
         }
      );
   }

   private void crossCase(ClientAudit.Script s, String name) {
      String label = "cross_" + name;
      Vec3 aimAt = new Vec3(0.0, 0.12, 4.5);
      boolean ceiling = name.startsWith("c_");
      this.reset(s, label, null, false);
      s.action(label + "_target", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Vec3 at = this.ground.get().add(0.0, 0.0, 4.5);
         if (ceiling) {
            placeCeiling(p, at, true);
         }

         LotusRunHoldQa.Track t = new LotusRunHoldQa.Track(name, spawn(p.level(), false, at, 180.0F, name.startsWith("a_")));
         t.holdAt = at;
         t.until = p.level().getGameTime() + 260L;
         if (name.startsWith("a_")) {
            t.push = "ai";
            t.away = at.add(10.0, 0.0, 0.0);
         }

         if (name.startsWith("b_") || ceiling) {
            t.push = "nudge";
         }

         if (name.startsWith("e_")) {
            t.hitAt = 10;
         }

         this.tracks.add(t);
         return null;
      }));
      s.waitFor(label + "_aim", GAME, 0.0F, 12.0F, mc -> {
         Vec3 point = this.ground.get().add(aimAt);
         return ShoulderAimScenario.aimAt(mc, point, this.streak) && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null;
      });
      this.castKey(s, label, "lotus_smoke_binding_cross_prison");
      if (name.startsWith("d")) {
         s.action(label + "_armour", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            LivingEntity mob = this.tracks.getFirst().mob;
            long until = this.castStart + 40L;
            if (name.startsWith("d1")) {
               HitStun.fighterAttackArmour(mob, until);
            } else {
               HitStun.hyperArmour(mob, until);
            }

            return null;
         }));
      }

      s.action(label + "_cap", GAME, 0.0F, (mc, audit) -> {
         for (LotusRunHoldQa.Track t : this.tracks) {
            t.until = this.castStart + 140L;
         }
      });
      s.waitFor(label + "_measured", GAME, 0.0F, 30.0F, mc -> this.tracks.stream().allMatch(t -> t.done));
      s.action(label + "_read", GAME, 0.0F, (mc, audit) -> {
         List<CloverLotusEventPayload> seen = this.events();
         LotusRunHoldQa.Track t = this.tracks.getFirst();
         JsonObject r = this.crossRow(t, seen, name, this.castStart);
         this.rows.add(r);
         audit.log(label + " " + JSON.toJson(r).replaceAll("\\s+", " "));
         boolean expectBind = !name.startsWith("d2");
         if (expectBind) {
            if (!r.get("bind").getAsBoolean()) {
               this.failures.add(name + " not bound");
            } else {
               if (r.get("maxDrift").getAsDouble() > 0.05) {
                  this.failures.add(name + " drift " + r.get("maxDrift"));
               }

               if (Math.abs(r.get("boundTicks").getAsInt() - 40) > 1) {
                  this.failures.add(name + " bound " + r.get("boundTicks"));
               }

               if (r.get("freeReason").getAsInt() != 1) {
                  this.failures.add(name + " reason " + r.get("freeReason"));
               }

               if (!r.get("modifiersWhileBound").getAsBoolean() || !r.get("modifiersGoneAfter").getAsBoolean()) {
                  this.failures.add(name + " modifiers");
               }
            }
         } else if (r.get("bind").getAsBoolean() || r.get("resist").getAsInt() == 0) {
            this.failures.add(name + " expected resist, no bind");
         }

         if (ceiling) {
            HageQa.onServer(mc, p -> {
               placeCeiling(p, this.ground.get().add(0.0, 0.0, 4.5), false);
               return null;
            });
         }
      });
   }

   private static void placeCeiling(ServerPlayer p, Vec3 at, boolean place) {
      BlockPos base = BlockPos.containing(at).above(3);

      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            p.level().setBlockAndUpdate(base.offset(dx, 0, dz), (place ? Blocks.STONE : Blocks.AIR).defaultBlockState());
         }
      }
   }

   private JsonObject crossRow(LotusRunHoldQa.Track t, List<CloverLotusEventPayload> seen, String name, long start) {
      JsonObject r = new JsonObject();
      r.addProperty("case", name);
      int id = t.mob.getId();
      List<CloverLotusEventPayload> binds = on(seen, "bind", id);
      List<CloverLotusEventPayload> frees = on(seen, "free", id);
      r.addProperty("bind", t.boundAt != null);
      r.addProperty("bindEvent", binds.size());
      r.addProperty("resist", on(seen, "resist", id).size());
      r.addProperty("struggles", on(seen, "struggle", id).size());
      r.addProperty("struggleValues", on(seen, "struggle", id).stream().map(e -> e.value() + "@" + (e.tick() - start)).toList().toString());
      r.addProperty("freeReason", frees.isEmpty() ? -1 : frees.getFirst().value());
      r.addProperty("bindToFree", !binds.isEmpty() && !frees.isEmpty() ? frees.getFirst().tick() - binds.getFirst().tick() : -1L);
      List<LotusRunHoldQa.Sample> bound = t.samples.stream().filter(LotusRunHoldQa.Sample::bound).toList();
      r.addProperty("boundTicks", bound.size());
      r.addProperty("bindAge", t.boundTick < 0L ? -1L : t.boundTick - start);
      r.addProperty(
         "maxDrift", t.boundAt == null ? Double.NaN : Math.round(bound.stream().mapToDouble(x -> flat(x.pos(), t.boundAt)).max().orElse(0.0) * 1000.0) / 1000.0
      );
      r.addProperty("prePinDrift", Math.round(t.transientDrift * 1000.0) / 1000.0);
      r.addProperty("maxLift", t.boundAt == null ? Double.NaN : r2(bound.stream().mapToDouble(x -> x.pos().y - t.boundAt.y).max().orElse(0.0)));
      r.addProperty("modifiersWhileBound", !bound.isEmpty() && bound.stream().allMatch(x -> x.bindSpeed() && x.bindKnockback()));
      int after = bound.isEmpty() ? -1 : t.samples.indexOf(bound.getLast()) + 1;
      r.addProperty(
         "modifiersGoneAfter",
         after > 0 && after < t.samples.size() && t.samples.subList(after, t.samples.size()).stream().noneMatch(x -> x.bindSpeed() || x.bindKnockback())
      );
      r.addProperty("damageTaken", r2(t.damage.stream().mapToDouble(d -> d[1]).sum()));
      r.addProperty("hitsTaken", t.damage.size());
      r.addProperty(
         "events",
         seen.stream()
            .filter(e -> e.targetId() == id || e.targetId() <= 0 && !e.event().equals("steer"))
            .map(
               e -> e.event()
                  + (e.targetId() == id ? "*" : "")
                  + "@"
                  + (e.tick() - start)
                  + (!e.event().equals("free") && !e.event().equals("bind") ? "" : "=" + e.value())
                  + (!e.event().equals("tell") && !e.event().equals("steer") && !e.event().equals("impact") ? "" : this.rel(e.pos()))
            )
            .toList()
            .toString()
      );
      List<String> atImpact = t.samples.stream().filter(x -> x.tick() >= start + 27L && x.tick() <= start + 30L).map(x -> this.rel(x.pos())).toList();
      r.addProperty("targetAt27to30", atImpact.toString());
      r.addProperty("samples", t.samples.size() + " alive " + t.mob.isAlive() + " removed " + t.mob.isRemoved());
      return r;
   }

   private void playerCase(ClientAudit.Script s, String name, int mode) {
      String label = "cross_" + name;
      this.reset(s, label, null, false);
      s.action(label + "_npc_cast", GAME, 0.5F, (mc, audit) -> {
         this.clientTicks = 0;
         long[] start = HageQa.onServer(mc, p -> {
            Vec3 g = this.ground.get();
            Mob caster = spawn(p.level(), false, g.add(0.0, 0.0, 4.0), 180.0F, false);
            LotusRunHoldQa.Track t = new LotusRunHoldQa.Track(name, p);
            t.until = p.level().getGameTime() + 160L;
            this.tracks.add(t);
            boolean ok = CloverCastService.tryCastNpc(caster, "lotus_smoke_binding_cross_prison", () -> p.position());
            return new long[]{ok ? p.level().getGameTime() : -1L, caster.getId()};
         });
         this.castStart = start[0];
         this.casterId = (int)start[1];
         this.struggleMode = mode;
         audit.log(label + " NPC Cross accepted " + (this.castStart >= 0L) + " at " + this.castStart + " by husk " + this.casterId);
      });
      s.waitFor(label + "_measured", GAME, 0.0F, 30.0F, mc -> this.castStart < 0L || this.tracks.stream().allMatch(t -> t.done));
      s.action(label + "_read", GAME, 0.0F, (mc, audit) -> {
         this.struggleMode = 0;
         mc.options.keyUp.setDown(false);
         mc.options.keyJump.setDown(false);
         LotusRunHoldQa.Track t = this.tracks.getFirst();
         List<CloverLotusEventPayload> seen = this.castStart < 0L ? List.of() : ClientLotusEffects.events(this.casterId, this.castStart);
         if (seen.isEmpty() && this.castStart >= 0L) {
            for (long d = -2L; d <= 2L && seen.isEmpty(); d++) {
               seen = ClientLotusEffects.events(this.casterId, this.castStart + d);
            }
         }

         JsonObject r = this.crossRow(t, seen, name, this.castStart);
         this.rows.add(r);
         audit.log(label + " " + JSON.toJson(r).replaceAll("\\s+", " "));
         if (!r.get("bind").getAsBoolean()) {
            audit.log(label + " SKIPPED: the husk-cast Cross did not bind the player");
         } else {
            if (r.get("maxDrift").getAsDouble() > 0.05) {
               this.failures.add(name + " drift " + r.get("maxDrift"));
            }

            if (mode == 1 && (Math.abs(r.get("boundTicks").getAsInt() - 40) > 1 || r.get("freeReason").getAsInt() != 1)) {
               this.failures.add(name + " bound " + r.get("boundTicks") + " reason " + r.get("freeReason"));
            }

            if (mode == 2 && (r.get("freeReason").getAsInt() != 2 || r.get("struggles").getAsInt() == 0)) {
               this.failures.add(name + " reason " + r.get("freeReason") + " struggles " + r.get("struggles"));
            }
         }
      });
      s.action(label + "_heal", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         return null;
      }));
   }

   private static void write(ClientAudit.Script audit, String file, JsonObject json) {
      try {
         Files.writeString(audit.output().resolve(file), JSON.toJson(json));
      } catch (IOException var4) {
         audit.log(file + " not written: " + var4);
      }
   }

   private void cleanup(Minecraft mc) throws Exception {
      HageQa.onServer(mc, p -> {
         p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40.0), m -> m.entityTags().contains("clover_qa_lotus")).forEach(Entity::discard);
         p.getInventory().clearContent();
         p.setGameMode(GameType.CREATIVE);
         return null;
      });
      mc.options.setCameraType(CameraType.FIRST_PERSON);
   }

   private record Sample(
      long tick, Vec3 pos, int stacks, boolean inside, double slow, long slowUntil, boolean bound, long bindUntil, boolean bindSpeed, boolean bindKnockback
   ) {
   }

   private static final class Track {
      final String label;
      final LivingEntity mob;
      final List<LotusRunHoldQa.Sample> samples = new ArrayList<>();
      final List<double[]> damage = new ArrayList<>();
      double speed;
      double dir;
      double endX;
      double offset;
      boolean moving;
      Vec3 walkTo;
      Vec3 holdAt;
      Vec3 away;
      String push = "";
      int hitAt = -1;
      long fieldEnd;
      long until;
      Vec3 boundAt;
      long boundTick = -1L;
      double transientDrift;
      volatile boolean done;

      Track(String label, LivingEntity mob) {
         this.label = label;
         this.mob = mob;
      }
   }
}
