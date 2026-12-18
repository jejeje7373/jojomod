package com.blockclover.cutscene;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestEvents;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageWorld;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

public final class RevchiAmbushCutscene {
   private static final DustParticleOptions ANTI_MAGIC = new DustParticleOptions(12066084, 0.45F);
   private static final DustParticleOptions CHAIN_SPARK = new DustParticleOptions(13162216, 0.4F);
   public static final String WATCHED_FLAG = "prelude.m7.ambush_watched";
   private static final double LANE_TRIGGER_RANGE = 34.0;
   private static final int BIND_IMPACT_TICKS = 27;
   private static final int CLEAVE_SOUND_TICKS = 60;
   private static final Map<UUID, RevchiAmbushCutscene.Session> SESSIONS = new HashMap<>();
   private static final Set<UUID> PLAYED_THIS_ATTEMPT = new HashSet<>();
   private static boolean registered;

   private RevchiAmbushCutscene() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         QuestEvents.onCutscenePoint((player, id) -> {
            if ("chains_in_the_lane".equals(id)) {
               triggerStory(player);
            }
         });
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
            if (e.getEntity() instanceof ServerPlayer p && active(p)) {
               e.setCanceled(true);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> tick(e.getServer()));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
               stop(p, true);
               QuestState state = QuestService.state(p);
               if (state == null || !QuestRules.isDone(state, "prelude/m7")) {
                  PLAYED_THIS_ATTEMPT.remove(p.getUUID());
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
               stop(p, false);
               PLAYED_THIS_ATTEMPT.remove(p.getUUID());
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getTo() != HageWorld.LEVEL) {
               stop(p, true);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            for (RevchiAmbushCutscene.Session s : SESSIONS.values()) {
               discardCast(s);
            }

            SESSIONS.clear();
            PLAYED_THIS_ATTEMPT.clear();
         });
      }
   }

   public static boolean active(ServerPlayer player) {
      return active(player.getUUID());
   }

   public static boolean active(UUID playerId) {
      return SESSIONS.containsKey(playerId);
   }

   public static void resetAttempt(ServerPlayer player) {
      PLAYED_THIS_ATTEMPT.remove(player.getUUID());
   }

   public static boolean triggerStory(ServerPlayer player) {
      if (!active(player) && nearLane(player) && !PLAYED_THIS_ATTEMPT.contains(player.getUUID())) {
         QuestState state = QuestService.state(player);
         if (state != null && !QuestRules.isDone(state, "prelude/m7")) {
            boolean watchedBefore = state.flags.getOrDefault("prelude.m7.ambush_watched", false);
            return start(player, false, watchedBefore);
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean start(ServerPlayer player, boolean preview) {
      return start(player, preview, preview);
   }

   public static boolean start(ServerPlayer player, boolean preview, boolean skippable) {
      if (player.isAlive() && !player.isSpectator() && player.level().dimension() == HageWorld.LEVEL) {
         if (!SESSIONS.containsKey(player.getUUID()) && !CloverCeremony.storyActive(player) && !HageOverlookCutscene.active(player)) {
            ServerLevel level = player.level();
            RevchiCutsceneData data = RevchiCutsceneData.get();
            Vec3 lane = SiteGround.place(level, "lane");
            Vec3 origin = lane != null ? lane : data.origin;
            long startTick = level.getGameTime();
            RevchiAmbushCutscene.Session session = new RevchiAmbushCutscene.Session(startTick, origin, preview, preview || skippable);
            Map<String, RevchiCutsceneData.ActorPose> initial = data.sampleActors(0.0, origin);

            for (Entry<String, RevchiCutsceneData.ActorPose> entry : initial.entrySet()) {
               RevchiCutsceneData.ActorPose pose = entry.getValue();
               if (pose.visible()) {
                  spawnActor(level, player, session, entry.getKey(), pose);
               }
            }

            SESSIONS.put(player.getUUID(), session);
            CloverTaskLock.enter(player);
            PacketDistributor.sendToPlayer(player, new RevchiCutscenePayload(true, startTick, origin, preview, session.skippable), new CustomPacketPayload[0]);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean cancel(ServerPlayer player) {
      RevchiAmbushCutscene.Session session = SESSIONS.get(player.getUUID());
      if (session != null && session.skippable) {
         if (!session.preview) {
            PLAYED_THIS_ATTEMPT.add(player.getUUID());
            handoffLiveFight(player, session, RevchiCutsceneData.get());
         }

         return stop(player, true);
      } else {
         return false;
      }
   }

   public static boolean stopCommand(ServerPlayer player) {
      return stop(player, true);
   }

   private static boolean stop(ServerPlayer player, boolean notifyClient) {
      RevchiAmbushCutscene.Session session = SESSIONS.remove(player.getUUID());
      if (session == null) {
         return false;
      } else {
         discardCast(session);
         if (notifyClient) {
            PacketDistributor.sendToPlayer(player, RevchiCutscenePayload.STOP, new CustomPacketPayload[0]);
         }

         return true;
      }
   }

   public static boolean nearLane(ServerPlayer player) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return false;
      } else {
         Vec3 lane = SiteGround.place(player.level(), "lane");
         Vec3 origin = lane != null ? lane : RevchiCutsceneData.get().origin;
         return origin.subtract(player.position()).horizontalDistance() <= 34.0;
      }
   }

   private static void spawnActor(ServerLevel level, ServerPlayer player, RevchiAmbushCutscene.Session session, String id, RevchiCutsceneData.ActorPose pose) {
      Vec3 grounded = groundAt(level, pose.worldFeet(), session.origin.y);
      CloverPerson actor = CloverNpcs.spawnPerson(level, "cutscene_" + id, grounded, pose.yaw(), true, player.getUUID());
      if (actor != null) {
         actor.setLook(resolveLook(pose.look()));
         actor.setNoAi(true);
         actor.setInvulnerable(true);
         actor.setNoGravity(true);
         actor.setSilent(true);
         session.cast.put(id, actor);
      }
   }

   private static void discardCast(RevchiAmbushCutscene.Session session) {
      for (CloverPerson actor : session.cast.values()) {
         if (!actor.isRemoved()) {
            CloverRevchiStatus.set(actor, CloverRevchiStatus.NONE);
            actor.setRevchiChainState(-1L, 0, -1);
            actor.discard();
         }
      }

      session.cast.clear();
   }

   private static void handoffLiveFight(ServerPlayer player, RevchiAmbushCutscene.Session session, RevchiCutsceneData data) {
      if (!session.handedOff && !session.preview) {
         session.handedOff = true;
         Map<String, RevchiCutsceneData.ActorPose> endPoses = data.sampleActors(data.duration, session.origin);
         ServerLevel level = player.level();
         Vec3 revchiAt = groundAt(level, endPoses.get("revchi").worldFeet(), session.origin.y);
         Vec3 astaAt = groundAt(level, endPoses.get("asta").worldFeet(), session.origin.y);
         Vec3 yunoAt = groundAt(level, endPoses.get("yuno").worldFeet(), session.origin.y);
         discardCast(session);
         Encounters.handoffRevchiFight(player, revchiAt, astaAt, yunoAt);
      }
   }

   private static void tick(MinecraftServer server) {
      if (!SESSIONS.isEmpty()) {
         RevchiCutsceneData data = RevchiCutsceneData.get();
         int maxTicks = data.durationTicks();
         double handoffAt = data.handoffSeconds();

         for (UUID playerId : List.copyOf(SESSIONS.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            RevchiAmbushCutscene.Session session = SESSIONS.get(playerId);
            if (session != null) {
               if (player != null && player.isAlive() && !player.isSpectator() && player.level().dimension() == HageWorld.LEVEL) {
                  ServerLevel level = player.level();
                  long elapsedTicks = level.getGameTime() - session.startTick;
                  if (elapsedTicks >= maxTicks) {
                     if (!session.preview) {
                        PLAYED_THIS_ATTEMPT.add(playerId);
                        QuestState state = QuestService.state(player);
                        if (state != null && !state.flags.getOrDefault("prelude.m7.ambush_watched", false)) {
                           state.flags.put("prelude.m7.ambush_watched", true);
                           QuestService.saveSiteState(player);
                        }

                        handoffLiveFight(player, session, data);
                     }

                     stop(player, true);
                  } else {
                     double seconds = Math.max(0.0, elapsedTicks / 20.0);
                     if (!session.preview && !session.handedOff && seconds >= handoffAt) {
                        PLAYED_THIS_ATTEMPT.add(playerId);
                        handoffLiveFight(player, session, data);
                     } else {
                        Map<String, RevchiCutsceneData.ActorPose> poses = data.sampleActors(seconds, session.origin);

                        for (Entry<String, RevchiCutsceneData.ActorPose> entry : poses.entrySet()) {
                           RevchiCutsceneData.ActorPose pose = entry.getValue();
                           if (pose.visible()) {
                              CloverPerson actor = session.cast.get(entry.getKey());
                              if (actor == null || actor.isRemoved()) {
                                 spawnActor(level, player, session, entry.getKey(), pose);
                                 if ("asta".equals(entry.getKey())) {
                                    session.swordModeSent = false;
                                 }

                                 actor = session.cast.get(entry.getKey());
                                 if (actor == null) {
                                    continue;
                                 }
                              }

                              Vec3 grounded = groundAt(level, pose.worldFeet(), session.origin.y);
                              actor.setPos(grounded.x, grounded.y, grounded.z);
                              actor.setYRot(pose.yaw());
                              actor.setYHeadRot(pose.yaw());
                              actor.setYBodyRot(pose.yaw());
                              actor.setDeltaMovement(Vec3.ZERO);
                           }
                        }

                        driveVfxBeats(player, level, session, seconds);
                     }
                  }
               } else if (player != null) {
                  stop(player, true);
               } else {
                  discardCast(session);
                  SESSIONS.remove(playerId);
               }
            }
         }
      }
   }

   private static void driveVfxBeats(ServerPlayer player, ServerLevel level, RevchiAmbushCutscene.Session session, double seconds) {
      long now = level.getGameTime();
      CloverPerson revchi = session.cast.get("revchi");
      CloverPerson yuno = session.cast.get("yuno");
      CloverPerson asta = session.cast.get("asta");
      if (!session.bindCastSent && seconds >= 4.2 && revchi != null && yuno != null) {
         session.bindCastSent = true;
         session.bindCastTick = now;
         Vec3 from = revchi.position();
         Vec3 aim = yuno.position();
         float yaw = yawToward(from, aim);
         revchi.setRevchiChainState(now, 0, -1);
         PacketDistributor.sendToPlayer(
            player, new CastStartPayload(revchi.getId(), "revchi_iron_chain_binding", now, from, yaw, 0.0F, aim, aim.y, 101), new CustomPacketPayload[0]
         );
         PacketDistributor.sendToPlayer(player, new CastAimPayload(revchi.getId(), now, yaw, 0.0F, aim, aim.y, false), new CustomPacketPayload[0]);
      }

      if (session.bindCastSent && !session.bindImpactApplied && revchi != null && yuno != null && now >= session.bindCastTick + 27L) {
         session.bindImpactApplied = true;
         long shatterTick = session.startTick + Math.round(394.0);
         revchi.setRevchiChainState(session.bindCastTick, 1, yuno.getId());
         CloverRevchiStatus.set(yuno, new CloverRevchiStatus(shatterTick, 0L, shatterTick, 300, 0, 0L, 0L, 0, 0, 1.0F, 1.0F, 0L, 0));
      }

      if (!session.viperCastSent && seconds >= 10.0 && revchi != null && asta != null && yuno != null) {
         session.viperCastSent = true;
         Vec3 from = revchi.position();
         Vec3 aim = asta.position();
         float yaw = yawToward(from, aim);
         revchi.setRevchiChainState(now, 0, yuno.getId());
         PacketDistributor.sendToPlayer(
            player, new CastStartPayload(revchi.getId(), "revchi_pitless_viper", now, from, yaw, 0.0F, aim, aim.y, 202), new CustomPacketPayload[0]
         );
         PacketDistributor.sendToPlayer(player, new CastAimPayload(revchi.getId(), now, yaw, 0.0F, aim, aim.y, false), new CustomPacketPayload[0]);
      }

      if (!session.swordModeSent && seconds >= 15.4 && asta != null) {
         session.swordModeSent = CutsceneAstaSword.draw(asta);
      }

      if (session.cleaveTick < 0L && asta != null && yuno != null && seconds >= 19.7 - CutsceneAstaSword.cleaveContactTicks() / 20.0) {
         session.cleaveTick = now;
         CutsceneAstaSword.cleave(asta, player, yuno.position());
      }

      if (session.cleaveTick >= 0L && asta != null && now - session.cleaveTick <= 60L) {
         CutsceneAstaSword.cleaveSounds(asta, player, now - 1L - session.cleaveTick, now - session.cleaveTick);
      }

      if (!session.shatterBurstSent && seconds >= 19.7 && yuno != null) {
         session.shatterBurstSent = true;
         CloverRevchiStatus.set(yuno, CloverRevchiStatus.NONE);
         if (revchi != null) {
            revchi.setRevchiChainState(-1L, 0, -1);
         }

         Vec3 p = yuno.position().add(0.0, 1.1, 0.0);
         level.sendParticles(player, ANTI_MAGIC, false, false, p.x, p.y, p.z, 14, 0.45, 0.45, 0.45, 0.05);
         level.sendParticles(player, CHAIN_SPARK, false, false, p.x, p.y, p.z, 14, 0.55, 0.45, 0.55, 0.08);
      }
   }

   private static String resolveLook(String look) {
      return "revchi".equals(look) ? "chain_bandit" : look;
   }

   private static Vec3 groundAt(ServerLevel level, Vec3 worldFeet, double originY) {
      Vec3 near = SiteGround.near(level, worldFeet, 2);
      return near != null && Math.abs(near.y - originY) <= 1.5 ? new Vec3(worldFeet.x, near.y, worldFeet.z) : worldFeet;
   }

   private static float yawToward(Vec3 from, Vec3 to) {
      return (float)Math.toDegrees(Math.atan2(from.x - to.x, to.z - from.z));
   }

   private static final class Session {
      final long startTick;
      final Vec3 origin;
      final boolean preview;
      final boolean skippable;
      final Map<String, CloverPerson> cast = new HashMap<>();
      long bindCastTick = -1L;
      boolean bindCastSent;
      boolean bindImpactApplied;
      boolean viperCastSent;
      boolean swordModeSent;
      long cleaveTick = -1L;
      boolean shatterBurstSent;
      boolean handedOff;

      Session(long startTick, Vec3 origin, boolean preview, boolean skippable) {
         this.startTick = startTick;
         this.origin = origin;
         this.preview = preview;
         this.skippable = skippable;
      }
   }
}
