package com.blockclover.client.npc;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.character.SceneNpcMotion;
import com.blockclover.client.combat.ClientGreatswordSounds;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.combat.PlayerFootsteps;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.people.TownResidentRules;
import com.blockclover.registry.CloverAttachments;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

public final class PersonMotion {
   private static final double BLEND = 0.25;
   private static final double BLEND_GAIT = 0.3;
   private static final double MOVE_ON = 0.55;
   private static final double MOVE_OFF = 0.3;
   private static final PersonMotion.Move[] MOVES;
   private static final double[] MOVE_SPEEDS;
   private static final WeakHashMap<CloverPerson, PersonMotion.Motion> MOTIONS;
   private static final AvatarRenderState OFFSCREEN;
   private static final Quaternionf LOOK;
   public static boolean enabled;
   public static boolean grouped;
   private static long evaluations;
   private static final double FINE = 12.0;
   private static final double COARSE = 24.0;
   private static final double HYSTERESIS = 1.0;

   private PersonMotion() {
   }

   public static long evaluations() {
      return evaluations;
   }

   static int skinStep(CloverPerson person, AvatarRenderState state) {
      PersonMotion.Motion m = MOTIONS.computeIfAbsent(person, PersonMotion.Motion::new);
      double d = Math.sqrt(state.distanceToCameraSq);
      double fine = 12.0 + (m.skin == 1 ? 1.0 : -1.0);
      double coarse = 24.0 + (m.skin <= 2 ? 1.0 : -1.0);
      m.skin = d < fine ? 1 : (d < coarse ? 2 : 4);
      return m.skin;
   }

   @Nullable
   public static ComboOneMotion.Pose pose(CloverPerson person) {
      PersonMotion.Motion m = MOTIONS.get(person);
      return m != null && m.drawn ? m.last : null;
   }

   @Nullable
   public static String take(CloverPerson person) {
      PersonMotion.Motion m = MOTIONS.get(person);
      return enabled && m != null && !m.fought ? m.take : null;
   }

   public static double smoothedSpeed(CloverPerson person) {
      PersonMotion.Motion m = MOTIONS.get(person);
      return m == null ? 0.0 : m.speed;
   }

   public static int lastUpdateTick(CloverPerson person) {
      PersonMotion.Motion m = MOTIONS.get(person);
      return m == null ? Integer.MIN_VALUE : Math.max(m.lastRenderTick, m.lastSpeedTick);
   }

   static void apply(CloverPerson person, AvatarRenderState state) {
      if (enabled) {
         PersonMotion.Motion m = MOTIONS.computeIfAbsent(person, PersonMotion.Motion::new);
         m.lastRenderTick = person.tickCount;
         double tick = (double)person.level().getGameTime() + state.partialTick;
         if (FighterPoses.extract(person, state, state.partialTick)) {
            ComboOneMotion.Pose fight = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
            if (fight != null) {
               m.from.setBlend(fight, fight, 0.0F);
            }

            m.fought = fight != null;
            m.kind = PersonMotion.Kind.IDLE;
            m.take = null;
            m.melee = false;
            m.lastSpeedTick = Integer.MIN_VALUE;
            m.lowSpeedTicks = 0;
            fighterSteps(person, m, (ClientSwordLocomotion.Frame)state.getRenderData(FighterPoses.WALKING), tick);
         } else {
            double now = tick / 20.0;
            advance(person, m, now);
            if (now != m.seen || !m.drawn) {
               double step = Double.isNaN(m.seen) ? 1.0 : Math.clamp(now - m.seen, 0.0, 1.0);
               m.seen = now;
               evaluate(m, now, state, step);
            }

            CharacterRenderer.poseArticulated(state, m.last, Objects.requireNonNull(m.take));
            walkingSteps(person, m, tick);
         }
      }
   }

   private static void advance(CloverPerson person, PersonMotion.Motion m, double now) {
      if (now != m.chosenAt || m.take == null) {
         m.chosenAt = now;
         choose(person, m, now);
      }
   }

   private static boolean audible(CloverPerson person) {
      Minecraft mc = Minecraft.getInstance();
      Entity listener = mc.getCameraEntity();
      return !mc.isPaused()
         && !person.isSilent()
         && !person.faded()
         && PlayerFootsteps.grounded(person)
         && listener != null
         && person.level() == mc.level
         && person.distanceToSqr(listener) < 576.0;
   }

   private static void resetSteps(PersonMotion.Motion m) {
      if (m.footsteps != null) {
         m.footsteps.reset();
         m.footsteps = null;
      }
   }

   private static void step(CloverPerson person, PersonMotion.Motion m, String clip, double seconds, double tick) {
      if (!GreatswordCues.movement(clip, 0L).isEmpty() && audible(person)) {
         if (m.footsteps == null) {
            m.footsteps = new ClientGreatswordSounds.Footsteps();
         }

         m.footsteps.update(person, clip, seconds, tick);
      } else {
         resetSteps(m);
      }
   }

   private static void walkingSteps(CloverPerson person, PersonMotion.Motion m, double tick) {
      if (m.kind == PersonMotion.Kind.MOVE && m.take != null) {
         step(person, m, m.take, (tick / 20.0 - m.start) % m.length, tick);
      } else {
         resetSteps(m);
      }
   }

   private static void fighterSteps(CloverPerson person, PersonMotion.Motion m, @Nullable ClientSwordLocomotion.Frame gait, double tick) {
      FighterStance stance = (FighterStance)person.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
      if (gait != null && (stance == null || stance.kit().isEmpty())) {
         step(person, m, gait.clipId(), gait.seconds(), tick);
      } else {
         resetSteps(m);
      }
   }

   static void tickFootsteps(CloverPerson person) {
      PersonMotion.Motion m = MOTIONS.get(person);
      if (!audible(person)) {
         if (m != null) {
            resetSteps(m);
         }
      } else if (m == null || person.tickCount - m.lastRenderTick > 1) {
         if (!(Math.hypot(person.getX() - person.xo, person.getZ() - person.zo) < 0.01) || m != null && m.footsteps != null) {
            if (m == null) {
               m = MOTIONS.computeIfAbsent(person, PersonMotion.Motion::new);
            }

            long tick = person.level().getGameTime();
            if (person.hasData(CloverAttachments.FIGHTER_STANCE) || ClientCasts.active(person.getId(), tick) != null || ClientModes.has(person.getId())) {
               OFFSCREEN.resetRenderData();
               CloverPlayerAnimations.extractLiving(person, OFFSCREEN);
               if (FighterPoses.extract(person, OFFSCREEN, 0.0F)) {
                  m.kind = PersonMotion.Kind.IDLE;
                  m.take = null;
                  m.melee = false;
                  m.lastSpeedTick = Integer.MIN_VALUE;
                  m.lowSpeedTicks = 0;
                  fighterSteps(person, m, (ClientSwordLocomotion.Frame)OFFSCREEN.getRenderData(FighterPoses.WALKING), tick);
                  return;
               }
            }

            advance(person, m, tick / 20.0);
            walkingSteps(person, m, tick);
         }
      }
   }

   static void forget(CloverPerson person) {
      PersonMotion.Motion m = MOTIONS.remove(person);
      if (m != null) {
         resetSteps(m);
      }
   }

   private static void choose(CloverPerson person, PersonMotion.Motion m, double now) {
      if (person.tickCount != m.lastSpeedTick) {
         double raw = Math.hypot(person.getX() - person.xo, person.getZ() - person.zo) * 20.0;
         int elapsed = m.lastSpeedTick == Integer.MIN_VALUE ? 0 : person.tickCount - m.lastSpeedTick;
         if (m.lastSpeedTick != Integer.MIN_VALUE && elapsed > 0 && elapsed <= 4) {
            m.lowSpeedTicks = raw < 0.3 ? Math.min(4, m.lowSpeedTicks + 1) : 0;
            m.speed = TownResidentRules.smoothClientSpeed(m.speed, raw, m.lowSpeedTicks);
         } else {
            m.speed = raw;
            m.lowSpeedTicks = raw < 0.3 ? 1 : 0;
         }

         m.lastSpeedTick = person.tickCount;
      }

      boolean wasMoving = m.kind == PersonMotion.Kind.MOVE && m.take != null;
      boolean moving = m.speed > (wasMoving ? 0.3 : 0.55);
      boolean local = QuestHud.talkingTo() == person.getId();
      boolean talking = local || person.talkerId() >= 0;
      boolean ended = m.take == null || now - m.start >= m.length;
      if (moving) {
         int curIdx = wasMoving ? currentIndex(m) : -1;
         int nextIdx;
         if (wasMoving && curIdx >= 0 && m.lowSpeedTicks >= 2 && person.gait().isEmpty()) {
            nextIdx = curIdx;
         } else {
            nextIdx = TownResidentRules.chooseMoveTakeIndex(m.speed, MOVE_SPEEDS, curIdx, now - m.gaitChangedAt, person.gait());
         }

         PersonMotion.Move target = MOVES[nextIdx];
         if (!wasMoving || nextIdx != curIdx) {
            boolean gaitSwitch = wasMoving && curIdx >= 0 && nextIdx != curIdx;
            double blend = gaitSwitch ? 0.3 : 0.25;
            if (gaitSwitch || !person.gait().isEmpty()) {
               m.gaitChangedAt = now;
            }

            start(m, PersonMotion.Kind.MOVE, target.take, true, target.cycle, now, blend);
         }

         m.choreKey = null;
      } else {
         if (wasMoving) {
            m.gaitChangedAt = Double.NEGATIVE_INFINITY;
         }

         String chore = person.chore();
         if (!chore.isEmpty() && !talking) {
            String[] choreTakes = PersonIdleRules.choreTakes(chore);
            if (choreTakes != null && choreTakes.length > 0) {
               m.talking = false;
               if (m.kind != PersonMotion.Kind.CHORE || !chore.equals(m.choreKey) || ended) {
                  m.choreKey = chore;
                  String take = choreTakes[(m.seed + m.chores++) % choreTakes.length];
                  start(m, PersonMotion.Kind.CHORE, take, false, SceneNpcMotion.duration(take), now);
               }

               return;
            }
         }

         m.choreKey = null;
         if (!person.getMainHandItem().isEmpty() || !person.getOffhandItem().isEmpty()) {
            String carry = "ue_npc_idle_2";
            if (m.kind != PersonMotion.Kind.IDLE || !carry.equals(m.take) || ended) {
               start(m, PersonMotion.Kind.IDLE, carry, false, SceneNpcMotion.duration(carry), now);
            }

            m.talking = false;
         } else if (talking) {
            long line = local ? QuestHud.lineShownAt() : 0L;
            if (!m.talking) {
               m.talking = true;
               m.line = line;
               String greet = PersonIdleRules.greetFor(m.seed, m.talks);
               start(m, PersonMotion.Kind.GREET, greet, false, SceneNpcMotion.duration(greet), now);
            } else if (m.kind == PersonMotion.Kind.GREET && ended
               || m.kind == PersonMotion.Kind.TALK && (ended || line != m.line)
               || m.kind != PersonMotion.Kind.GREET && m.kind != PersonMotion.Kind.TALK) {
               m.line = line;
               String talk = PersonIdleRules.talkFor(m.seed, m.talks++);
               start(m, PersonMotion.Kind.TALK, talk, false, SceneNpcMotion.duration(talk), now);
            }
         } else {
            m.talking = false;
            if (m.kind == PersonMotion.Kind.MOVE
               || m.kind == PersonMotion.Kind.GREET
               || m.kind == PersonMotion.Kind.TALK
               || m.kind == PersonMotion.Kind.CHORE
               || ended) {
               if (m.take == null) {
                  m.nextVariation = now + 12.0 + m.seed % 13;
               }

               PersonMotion.Kind kind;
               PersonIdleRules.Take chosen;
               if (m.kind == PersonMotion.Kind.IDLE && ended && now >= m.nextVariation) {
                  chosen = PersonIdleRules.variationFor(person.npcId(), m.seed, m.variations++);
                  kind = PersonMotion.Kind.VARIATION;
                  m.nextVariation = now + 20.0 + (m.seed / 3 + 11 * m.variations) % 25;
               } else {
                  chosen = PersonIdleRules.idleFor(person.npcId(), m.seed);
                  kind = PersonMotion.Kind.IDLE;
               }

               start(m, kind, chosen.id(), chosen.melee(), chosen.duration(), now);
            }
         }
      }
   }

   private static int currentIndex(PersonMotion.Motion m) {
      for (int i = 0; i < MOVES.length; i++) {
         if (MOVES[i].take.equals(m.take)) {
            return i;
         }
      }

      return -1;
   }

   private static void start(PersonMotion.Motion m, PersonMotion.Kind kind, String take, boolean melee, double length, double now) {
      start(m, kind, take, melee, length, now, 0.25);
   }

   private static void start(PersonMotion.Motion m, PersonMotion.Kind kind, String take, boolean melee, double length, double now, double blendSeconds) {
      if (m.drawn || m.fought) {
         if (!m.fought) {
            m.from.setBlend(m.last, m.last, 0.0F);
         }

         m.blendAt = now;
         m.blendDuration = Math.max(0.05, blendSeconds);
      }

      m.fought = false;
      m.kind = kind;
      m.take = take;
      m.melee = melee;
      m.start = now;
      m.length = length;
   }

   private static void evaluate(PersonMotion.Motion m, double now, AvatarRenderState state, double step) {
      double t = now - m.start;
      if (m.melee) {
         ComboOneMotion.Pose pose = ComboOneMotion.sampleLocomotion(m.take, t % m.length, true);
         m.sample.setBlend(pose, pose, 0.0F);
      } else {
         SceneNpcMotion.sampleInto(m.take, t, m.sample);
      }

      evaluations++;
      double u = Math.clamp((now - m.blendAt) / m.blendDuration, 0.0, 1.0);
      if (u < 1.0) {
         m.shown.setBlend(m.from, m.sample, (float)(u * u * (3.0 - 2.0 * u)));
         m.last = m.shown;
      } else {
         m.last = m.sample;
      }

      m.drawn = true;
      LocalPlayer player = Minecraft.getInstance().player;
      boolean near = player != null && state.distanceToCameraSq < 64.0;
      double wanted = m.kind == PersonMotion.Kind.MOVE ? 0.35 : (m.talking ? 1.0 : (near ? 0.75 : 0.0));
      m.head = m.head + (wanted - m.head) * Math.min(1.0, step * 4.0);
      if (m.head > 0.001) {
         LOOK.rotationZYX(0.0F, -((float)Math.toRadians(state.yRot)), -((float)Math.toRadians(state.xRot)));
         Quaternionf head = m.last.boneRotation(2);
         head.slerp(LOOK, (float)m.head);
      }
   }

   static {
      JsonArray moves = PersonIdleRules.peopleManifest().getAsJsonArray("move");
      MOVES = new PersonMotion.Move[moves.size()];
      MOVE_SPEEDS = new double[moves.size()];

      for (int i = 0; i < MOVES.length; i++) {
         JsonObject move = moves.get(i).getAsJsonObject();
         String take = ComboOneMotion.meleeTake(move.get("alias").getAsString());
         double spd = move.get("speed").getAsDouble();
         MOVES[i] = new PersonMotion.Move(take, spd, ComboOneMotion.locomotionDuration(take));
         MOVE_SPEEDS[i] = spd;
      }

      MOTIONS = new WeakHashMap<>();
      OFFSCREEN = new AvatarRenderState();
      LOOK = new Quaternionf();
      enabled = !Boolean.getBoolean("blockclover.vanillaPeople");
      grouped = !Boolean.getBoolean("blockclover.perVertexPeople");
   }

   private static enum Kind {
      IDLE,
      VARIATION,
      GREET,
      TALK,
      MOVE,
      CHORE;
   }

   private static final class Motion {
      final ComboOneMotion.Pose sample = ComboOneMotion.writable();
      final ComboOneMotion.Pose from = ComboOneMotion.writable();
      final ComboOneMotion.Pose shown = ComboOneMotion.writable();
      final int seed;
      @Nullable
      String take;
      boolean melee;
      @Nullable
      String choreKey;
      @Nullable
      ClientGreatswordSounds.Footsteps footsteps;
      int lastRenderTick = -10;
      int lastSpeedTick = Integer.MIN_VALUE;
      int lowSpeedTicks;
      double chosenAt = Double.NaN;
      PersonMotion.Kind kind = PersonMotion.Kind.IDLE;
      double start;
      double length;
      double blendAt = Double.NEGATIVE_INFINITY;
      double blendDuration = 0.25;
      double gaitChangedAt = Double.NEGATIVE_INFINITY;
      double seen = Double.NaN;
      double nextVariation;
      double speed;
      double head;
      ComboOneMotion.Pose last;
      boolean drawn;
      boolean fought;
      boolean talking;
      int talks;
      int variations;
      int chores;
      int skin = 1;
      long line;

      Motion(CloverPerson person) {
         this.seed = PersonIdleRules.seed(person.npcId(), person.getId());
         this.last = this.sample;
      }
   }

   private record Move(String take, double speed, double cycle) {
   }
}
