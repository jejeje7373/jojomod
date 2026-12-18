package com.blockclover.quest.people;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageWorld;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class RevchiFarewell {
   private static final String QUEST = "prelude/m7";
   private static final String LANE = "lane";
   private static final String LEAVE = "companions_depart";
   private static final List<String> COMPANIONS = List.of("asta", "yuno");
   private static final int[] BEARINGS = new int[]{0, -35, 35, -70, 70, -115, 115, 180};
   private static final double[] DISTANCES = new double[]{3.9, 2.6, 1.55};
   private static final Map<UUID, RevchiFarewell> MEETINGS = new HashMap<>();
   private final Map<String, StoryPerson> people = new HashMap<>();
   private final Map<String, Vec3> marks = new HashMap<>();
   private String introduced = "";
   private boolean leaving;
   private int approaches;
   @Nullable
   private Vec3 plannedFrom;
   private int retryGround;

   private RevchiFarewell() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p && p.tickCount % 5 == 0 && p.level().dimension() == HageWorld.LEVEL && p.isAlive() && !p.isSpectator()) {
            tick(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            clear(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            clear(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            clear(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> MEETINGS.clear());
   }

   private static boolean speaking(@Nullable QuestData.Step step) {
      return step != null && step.type.equals("talk") && "lane".equals(step.place) && COMPANIONS.contains(step.npc);
   }

   private static boolean departing(@Nullable QuestData.Step step) {
      return step != null && "companions_depart".equals(step.type);
   }

   public static boolean presenting(ServerPlayer p) {
      if (p.level().dimension() != HageWorld.LEVEL) {
         return false;
      } else {
         QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
         if (!speaking(step) && !departing(step)) {
            return false;
         } else {
            RevchiFarewell meeting = MEETINGS.get(p.getUUID());
            if (meeting != null && meeting.leaving) {
               return true;
            } else if (meeting != null && meeting.retryGround > 0) {
               return false;
            } else if (meeting != null && step.id.equals(meeting.introduced) && !QuestService.dialogueOpen(p)) {
               return false;
            } else {
               Vec3 site = SiteGround.place(p.level(), "lane");
               return site != null && site.subtract(p.position()).horizontalDistance() <= 72.0;
            }
         }
      }
   }

   public static boolean victory(ServerPlayer p, List<Mob> allies) {
      if (!speaking(QuestService.currentStep(p, "prelude/m7"))) {
         return false;
      } else {
         RevchiFarewell meeting = MEETINGS.computeIfAbsent(p.getUUID(), id -> new RevchiFarewell());

         for (Mob ally : allies) {
            if (ally instanceof CloverPerson person && ally.isAlive() && person.npcId().startsWith("fighter_")) {
               String npc = person.npcId().substring("fighter_".length());
               if (COMPANIONS.contains(npc)) {
                  meeting.spawn(p, npc, ally.position(), ally.getYRot());
               }
            }

            ally.discard();
         }

         return true;
      }
   }

   static List<String> companionsFor(String quest, @Nullable QuestData.Step step) {
      return !"prelude/m7".equals(quest) || !speaking(step) && !departing(step) ? List.of() : COMPANIONS;
   }

   static List<String> companionsFor(ServerPlayer p) {
      return companionsFor("prelude/m7", QuestService.currentStep(p, "prelude/m7"));
   }

   @Nullable
   static Vec3 locate(ServerPlayer p, String npc) {
      if (COMPANIONS.contains(npc) && companionsFor(p).contains(npc)) {
         RevchiFarewell meeting = MEETINGS.get(p.getUUID());
         StoryPerson body = meeting == null ? null : meeting.people.get(npc);
         return body != null && !body.isRemoved() ? body.position() : SiteGround.place(p.level(), "lane");
      } else {
         return null;
      }
   }

   static boolean canTalk(ServerPlayer p, StoryPerson body) {
      RevchiFarewell meeting = MEETINGS.get(p.getUUID());
      QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
      return meeting != null && speaking(step) && body == meeting.people.get(step.npc);
   }

   private static void clear(ServerPlayer p) {
      RevchiFarewell meeting = MEETINGS.remove(p.getUUID());
      if (meeting != null) {
         meeting.people.values().forEach(Entity::discard);
      }
   }

   private static void tick(ServerPlayer p) {
      QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
      if (!speaking(step) && !departing(step)) {
         if (MEETINGS.containsKey(p.getUUID())) {
            clear(p);
         }
      } else {
         RevchiFarewell meeting = MEETINGS.get(p.getUUID());
         if (meeting != null && meeting.leaving) {
            if (meeting.people.values().stream().allMatch(Entity::isRemoved)) {
               QuestService.event(p, "companions_depart", null, false, "lane");
               clear(p);
            }
         } else {
            Vec3 site = SiteGround.place(p.level(), "lane");
            if (site != null && !(site.subtract(p.position()).horizontalDistance() > 72.0)) {
               if (meeting == null) {
                  meeting = new RevchiFarewell();
                  MEETINGS.put(p.getUUID(), meeting);
               }

               meeting.present(p, step);
            }
         }
      }
   }

   private void spawn(ServerPlayer p, String npc, Vec3 at, float yaw) {
      StoryPerson actor = StoryPerson.spawn(p.level(), npc, at, yaw, Set.of(p.getUUID()), false, true);
      if (actor != null) {
         this.people.put(npc, actor);
      }
   }

   private void present(ServerPlayer p, QuestData.Step step) {
      if (this.marks.isEmpty() || this.plannedFrom == null || this.plannedFrom.distanceToSqr(p.position()) > 12.25) {
         if (p.tickCount < this.retryGround) {
            return;
         }

         this.marks.clear();
         this.plannedFrom = p.position();
         Vec3[] ray = CloverAimServer.ray(p);
         Vec3 view = ray == null ? p.getLookAngle() : ray[1].subtract(ray[0]);
         float viewYaw = view.horizontalDistanceSqr() < 1.0E-4 ? p.getYRot() : (float)Math.toDegrees(Math.atan2(-view.x, view.z));
         Vec3 center = ray == null ? this.plannedFrom : new Vec3(ray[0].x, this.plannedFrom.y, ray[0].z);
         List<Vec3> pair = findMarks(center, viewYaw, near -> {
            Vec3 at = SiteGround.near(p.level(), near, 1);
            if (at != null && !(Math.abs(at.y - p.getY()) > 1.5)) {
               return clearTo(p, p.getEyePosition(), at) ? at : null;
            } else {
               return null;
            }
         });
         if (pair.isEmpty()) {
            this.retryGround = p.tickCount + 20;
            return;
         }

         for (int i = 0; i < COMPANIONS.size(); i++) {
            this.marks.put(COMPANIONS.get(i), pair.get(i));
         }

         this.retryGround = 0;
         this.approaches = 0;
      }

      boolean together = true;

      for (String npc : COMPANIONS) {
         Vec3 mark = this.marks.get(npc);
         StoryPerson actor = this.people.get(npc);
         if (actor != null && !actor.isRemoved() && actor.isAlive()) {
            double distance = actor.distanceToSqr(mark);
            if (distance > 0.2025) {
               actor.talker = null;
               if (this.approaches <= 40 && (this.approaches <= 24 || !PeopleDirector.unseen(p, actor.position()))) {
                  if (distance <= 9.0 && clearTo(p, actor.getEyePosition(), mark)) {
                     actor.getNavigation().stop();
                     actor.run(mark, 2.0);
                  } else {
                     actor.run(null, 0.0);
                     actor.getNavigation().moveTo(mark.x, mark.y, mark.z, 1.1);
                  }
               } else {
                  actor.run(null, 0.0);
                  actor.getNavigation().stop();
                  actor.snapTo(mark.x, mark.y, mark.z, p.getYRot() + 180.0F, 0.0F);
               }

               together &= this.approaches > 24 && distance < 1.44;
            } else {
               actor.run(null, 0.0);
               actor.talker = p;
            }
         } else {
            this.spawn(p, npc, mark, p.getYRot() + 180.0F);
            together = false;
         }
      }

      this.approaches++;
      if (together) {
         if (departing(step)) {
            for (StoryPerson actor : this.people.values()) {
               actor.talker = null;
               actor.run(null, 0.0);
               actor.getNavigation().stop();
               actor.leaveAfterTalk(p);
               actor.retire();
            }

            this.leaving = true;
         } else if (!this.introduced.equals(step.id)
            && !QuestService.dialogueOpen(p)
            && QuestService.openDialogue(p, step.npc, (Entity)this.people.get(step.npc), "lane")) {
            this.introduced = step.id;
         }
      }
   }

   static List<Vec3> findMarks(Vec3 feet, float yaw, Function<Vec3, Vec3> ground) {
      Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      Vec3 first = null;
      Vec3 second = null;

      for (int turn : BEARINGS) {
         for (double distance : DISTANCES) {
            Vec3 center = feet.add(Vec3.directionFromRotation(0.0F, yaw + turn).scale(distance));
            Vec3 offset = right.scale(distance >= 3.0 ? 1.65 : 1.1);
            Vec3 left = ground.apply(center.add(offset));
            Vec3 other = ground.apply(center.subtract(offset));
            if (left != null && other != null && separated(left, other)) {
               return List.of(left, other);
            }

            if (first == null) {
               first = left != null ? left : other;
            }

            if (first != null && second == null) {
               if (left != null && separated(first, left)) {
                  second = left;
               } else if (other != null && separated(first, other)) {
                  second = other;
               }
            }
         }
      }

      return first != null && second != null ? List.of(first, second) : List.of();
   }

   private static boolean separated(Vec3 a, Vec3 b) {
      return a.subtract(b).horizontalDistanceSqr() >= 2.25;
   }

   private static boolean clearTo(ServerPlayer p, Vec3 eyes, Vec3 feet) {
      return p.level().clip(new ClipContext(eyes, feet.add(0.0, 1.4, 0.0), Block.COLLIDER, Fluid.NONE, p)).getType() == Type.MISS;
   }
}
