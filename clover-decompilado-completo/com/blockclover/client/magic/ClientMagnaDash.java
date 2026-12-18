package com.blockclover.client.magic;

import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.MagnaSkillRules;
import com.blockclover.magic.motion.MagnaCinderStepMotion;
import com.blockclover.skill.SkillCueState;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientMagnaDash {
   public static final int MOVE_END_TICK = 27;
   public static final List<String> TAKES = List.of(
      "mv_magna_cinder_step",
      "mv_magna_cinder_step_slide",
      "mv_magna_cinder_step_turn",
      "mv_magna_cinder_step_turn_left",
      "mv_magna_cinder_step_slide_turn",
      "mv_magna_cinder_step_slide_turn_left",
      "mv_magna_cinder_step_crash"
   );
   private static final String CRASH_TAKE = "mv_magna_cinder_step_crash";
   private static final Map<Integer, ClientMagnaDash.Run> RUNS = new HashMap<>();
   private static final Map<String, Boolean> TAKE_AVAILABLE = new ConcurrentHashMap<>();
   private static boolean registered;

   private ClientMagnaDash() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(ClientMagnaDash::onClientTick);
         NeoForge.EVENT_BUS.addListener(ClientMagnaDash::holdFlight);
         NeoForge.EVENT_BUS.addListener(e -> clear());
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getLevel().isClientSide()) {
               clear();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getLevel().isClientSide()) {
               RUNS.remove(e.getEntity().getId());
            }
         });
      }
   }

   public static void clear() {
      RUNS.clear();
   }

   public static boolean active() {
      return !RUNS.isEmpty();
   }

   public static Collection<ClientMagnaDash.Run> runs() {
      return RUNS.values();
   }

   @Nullable
   public static ClientMagnaDash.Run active(int entityId, double now) {
      ClientMagnaDash.Run run = RUNS.get(entityId);
      if (run == null) {
         return null;
      } else {
         double age = now - run.startTick;
         return age >= 0.0 && age <= 27.0 ? run : null;
      }
   }

   public static boolean hasTake(String takeId) {
      return TAKE_AVAILABLE.computeIfAbsent(takeId, id -> CloverUnrealMove.class.getResource("/assets/blockclover/animations/unreal/" + id + ".json") != null);
   }

   @Nullable
   public static ComboOneMotion.Pose pose(LivingEntity entity, double at) {
      ClientMagnaDash.Run run = active(entity.getId(), at);
      if (run != null && entity.isAlive() && !entity.isSpectator()) {
         if (at >= run.feetFree) {
            double speed = Math.hypot(entity.getX() - entity.xo, entity.getZ() - entity.zo);
            if (speed >= 0.025 || at >= run.startTick + 19L) {
               return null;
            }
         }

         double age = at - run.startTick;
         ComboOneMotion.Pose dash = inPlaceTake(MagnaSkillRules.cinderStepTakeId(run.travelAdd, 0.0, false), age);
         if (dash != null && run.turnMax != 0.0 && run.lean != 0.0) {
            ComboOneMotion.Pose banked = inPlaceTake(MagnaSkillRules.cinderStepTakeId(run.travelAdd, run.turnMax, run.lean < 0.0), age);
            if (banked != null) {
               dash = ComboOneMotion.blend(dash, banked, (float)Math.abs(run.lean));
            }
         }

         double c = run.crashAge;
         double brace = age > c ? smooth(age - c) : 0.0;
         if (dash != null && run.ahead >= 0 && (!run.ended || !Double.isNaN(c)) && entity.level().getEntity(run.ahead) instanceof LivingEntity foe) {
            float partial = (float)(at - Math.floor(at));
            Vec3 a = entity.getPosition(partial);
            Vec3 b = foe.getPosition(partial);
            double contact = CloverMagnaKit.crashReach() - CloverMagnaKit.bodyRadius() + foe.getBbWidth() / 2.0;
            brace = Math.max(brace, MagnaSkillRules.crashBrace(Math.hypot(a.x - b.x, a.z - b.z), contact));
         }

         if (dash != null && brace > 0.0) {
            ComboOneMotion.Pose crashed = inPlaceTake("mv_magna_cinder_step_crash", Double.isNaN(c) ? 0.0 : Math.max(0.0, age - c - 1.0));
            if (crashed != null) {
               dash = ComboOneMotion.blend(dash, crashed, (float)brace);
            }
         }

         return dash;
      } else {
         return null;
      }
   }

   private static double smooth(double x) {
      double u = Math.clamp(x, 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   @Nullable
   private static ComboOneMotion.Pose inPlaceTake(String id, double age) {
      return !hasTake(id) ? null : ComboOneMotion.take(CloverUnrealMove.fighterPose(id, age / 20.0), false);
   }

   public static float bodyYaw(LivingEntity entity, double at, float fallback) {
      ClientMagnaDash.Run run = active(entity.getId(), at);
      return run == null ? fallback : run.heading + (float)run.turnedDeg;
   }

   public static void observe(ClientLevel level, long gameTime) {
      if (ClientSkills.enabled() || !RUNS.isEmpty()) {
         for (AbstractClientPlayer player : level.players()) {
            int id = player.getId();

            for (SkillCueState cue : ClientSkills.cues(id)) {
               if ("magna_dash_run".equals(cue.kind())) {
                  long start = Math.round(cue.number("start", cue.from()));
                  ClientMagnaDash.Run cur = RUNS.get(id);
                  if (cur == null || cur.startTick < start) {
                     RUNS.put(id, new ClientMagnaDash.Run(id, cue));
                  }
               } else if ("magna_dash_aim".equals(cue.kind())) {
                  ClientMagnaDash.Run cur = RUNS.get(id);
                  if (cur != null && cur.startTick == Math.round(cue.number("start", Double.NaN))) {
                     cur.applyAim(cue);
                  }
               } else if ("dash_crash".equals(cue.kind())) {
                  ClientMagnaDash.Run cur = RUNS.get(id);
                  if (cur != null && Double.isNaN(cur.crashAge) && cur.startTick == Math.round(cue.number("start", Double.NaN))) {
                     cur.crashAge = cue.from() - cur.startTick;
                  }
               } else if ("magna_dash_end".equals(cue.kind())) {
                  long start = Math.round(cue.number("start", cue.from()));
                  ClientMagnaDash.Run cur = RUNS.get(id);
                  if (cur != null && cur.startTick == start) {
                     cur.applyEnd(cue);
                  }
               }
            }

            ClientMagnaDash.Run run = RUNS.get(id);
            if (run != null && run.lastSteerTick != gameTime) {
               run.lastSteerTick = gameTime;
               Vec3 previous = run.history.isEmpty() ? run.startPos : run.history.lastEntry().getValue();
               run.record(gameTime, player.position());
               double steerTarget = 0.0;
               long age = gameTime - run.startTick;
               if (!run.ended && age >= 4L && age <= 8L) {
                  double dx = player.getX() - previous.x;
                  double dz = player.getZ() - previous.z;
                  if (Math.hypot(dx, dz) > 0.015) {
                     double heading = Math.toDegrees(Math.atan2(run.dirX * dz - run.dirZ * dx, run.dirX * dx + run.dirZ * dz));
                     double max = run.turnMax + CloverMagnaKit.dashTrack().maxDeg();
                     heading = Math.clamp(heading, -max, max);
                     double turnStep = run.turnMax
                        * (MagnaCinderStepMotion.fraction(age + 1.0) - MagnaCinderStepMotion.fraction(age))
                        / MagnaCinderStepMotion.fraction(9.0);
                     if (turnStep > 0.0) {
                        steerTarget = Math.clamp((heading - run.turnedDeg) / turnStep, -1.0, 1.0);
                     }

                     run.turnedDeg = heading;
                  }

                  Minecraft mc = Minecraft.getInstance();
                  if (player == mc.player && mc.player.input != null && run.turnMax > 0.0) {
                     Input mv = mc.player.input.keyPresses;
                     steerTarget = (mv.right() ? 1.0 : 0.0) - (mv.left() ? 1.0 : 0.0);
                  }
               }

               run.lean = run.lean + Math.clamp(steerTarget - run.lean, -0.34, 0.34);
            }
         }

         Iterator<Entry<Integer, ClientMagnaDash.Run>> it = RUNS.entrySet().iterator();

         while (it.hasNext()) {
            ClientMagnaDash.Run run = it.next().getValue();
            if (gameTime - run.startTick > 31L || gameTime < run.startTick - 40L) {
               it.remove();
            }
         }
      }
   }

   private static void holdFlight(MovementInputUpdateEvent event) {
      if (event.getEntity() instanceof LocalPlayer player) {
         ClientMagnaDash.Run run = RUNS.get(player.getId());
         if (run != null) {
            long age = player.level().getGameTime() - run.startTick;
            if (age >= 4L && age <= (run.ended ? run.endAge : 12)) {
               player.setDeltaMovement(Vec3.ZERO);
            }
         }
      }
   }

   private static void onClientTick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && !mc.isPaused()) {
         observe(mc.level, mc.level.getGameTime());
      }
   }

   public static final class Run {
      public final int entityId;
      public final long startTick;
      public final int castId;
      public final Vec3 startPos;
      public float heading;
      public final double travelAdd;
      public final double turnMax;
      public double dirX;
      public double dirZ;
      private long aimFrom = Long.MIN_VALUE;
      public int ahead = -1;
      public double crashAge = Double.NaN;
      public boolean ended;
      public boolean full;
      public int endAge = Integer.MAX_VALUE;
      public double turnedDeg;
      private long lastSteerTick = Long.MIN_VALUE;
      public long feetFree;
      public double lean;
      @Nullable
      public Vec3 endPos;
      private final NavigableMap<Long, Vec3> history = new TreeMap<>();

      Run(int entityId, SkillCueState cue) {
         this.entityId = entityId;
         this.startTick = Math.round(cue.number("start", cue.from()));
         this.castId = (int)Math.round(cue.number("cast", (int)this.startTick));
         this.startPos = cue.pos();
         this.heading = cue.yaw();
         this.travelAdd = cue.number("travelAdd", 0.0);
         this.turnMax = cue.number("turnMax", 0.0);
         this.dirX = cue.number("dirX", 0.0);
         this.dirZ = cue.number("dirZ", -1.0);
         this.feetFree = this.startTick + 19L;
         this.history.put(this.startTick, this.startPos);
      }

      void applyAim(SkillCueState cue) {
         if (cue.from() >= this.aimFrom) {
            this.aimFrom = cue.from();
            this.heading = cue.yaw();
            this.dirX = cue.number("dirX", this.dirX);
            this.dirZ = cue.number("dirZ", this.dirZ);
            this.ahead = (int)Math.round(cue.number("ahead", -1.0));
         }
      }

      void applyEnd(SkillCueState cue) {
         this.ended = true;
         this.full = "1".equals(cue.text("full", "0"));
         this.endAge = (int)Math.round(cue.number("age", 12.0));
         this.turnedDeg = cue.number("turned", 0.0);
         this.feetFree = Math.round(cue.number("feetFree", this.startTick + 19L));
         this.endPos = cue.pos();
         this.history.put(this.startTick + Math.max(0, this.endAge), cue.pos());
      }

      void record(long tick, Vec3 pos) {
         this.history.put(tick, pos);

         while (this.history.size() > 64) {
            this.history.pollFirstEntry();
         }
      }

      public Vec3 posAt(double worldTick, @Nullable Entity live, float partial) {
         if (this.ended && this.endPos != null && worldTick >= this.startTick + this.endAge) {
            return this.endPos;
         } else {
            long floor = (long)Math.floor(worldTick);
            Entry<Long, Vec3> a = this.history.floorEntry(floor);
            Entry<Long, Vec3> b = this.history.ceilingEntry(floor + 1L);
            if (a != null && b != null && b.getKey() > a.getKey()) {
               double u = Math.clamp((worldTick - a.getKey().longValue()) / (b.getKey() - a.getKey()), 0.0, 1.0);
               return a.getValue().lerp(b.getValue(), u);
            } else if (a != null) {
               return live != null && worldTick > a.getKey().longValue()
                  ? a.getValue().lerp(live.getPosition(partial), Math.clamp(worldTick - a.getKey().longValue(), 0.0, 1.0))
                  : a.getValue();
            } else {
               return live != null ? live.getPosition(partial) : this.startPos;
            }
         }
      }
   }
}
