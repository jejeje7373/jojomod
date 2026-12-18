package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.character.PlayerContextPose;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class RevchiStrideScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String QUEST = "prelude/m7";
   private final List<RevchiStrideScenario.Sample> samples = new ArrayList<>();
   private final AtomicInteger pending = new AtomicInteger();
   private ClientAudit.Script log;
   private String scene = "";
   private String queuedShot;
   private long start;
   private long last = -1L;
   private int actor = -1;
   private volatile String option = "";
   private CameraType camera;
   private int playFov;
   private double volume;
   private Vec3 plain;
   private Vec3 releaseGoal;
   private long controlledStart;
   private boolean sentPath;
   private int crossings;
   private double observedTravel;
   private int kickFrames;
   private int sampledHands;
   private double maxHandError;
   private long nextMark;

   @Override
   public String description() {
      return "Rendered M7 boss footwork, chain recovery, rejoin and NPC path reversal";
   }

   @Override
   public long timeoutSeconds() {
      return 380L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.log = s;
      s.waitFor("live_qa_player", ANY, 0.0F, 60.0F, mc -> {
         if (mc.player == null || mc.level == null) {
            return false;
         } else if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.getSingleplayerServer() != null;
         }
      });
      s.action("stage_m7_before_lane_arrival", ANY, 0.0F, (mc, a) -> {
         this.camera = mc.options.getCameraType();
         this.playFov = (Integer)mc.options.fov().get();
         this.volume = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
         s.log("renderer=" + device.backendName() + " " + device.name() + " shader=" + CloverMoveVfxRenderer.packInUse());
         NeoForge.EVENT_BUS.addListener(Post.class, e -> {
            if (!this.scene.isEmpty() && e.getRenderState() instanceof AvatarRenderState state && state.id == this.actor) {
               this.record(mc, state);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (this.queuedShot != null) {
               this.pending.incrementAndGet();
               Screenshot.grab(this.log.output().toFile(), this.queuedShot, mc.gameRenderer.mainRenderTarget(), 1, msg -> this.pending.decrementAndGet());
               this.queuedShot = null;
            }
         });
         HageQa.onServer(mc, p -> {
            p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
            QuestQa.load(p, null);
            p.setGameMode(GameType.SURVIVAL);
            HageQa.pastChurch(p, 5);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 4);
            CloverGrimoires.Book book = CloverGrimoires.book("hage_three_leaf");
            CloverPlayerGrimoire.bind(p, book);
            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
            p.setHealth(p.getMaxHealth());
            QuestQa.start(p, "prelude/m7");
            QuestQa.step(p, "prelude/m7");
            return QuestQa.goTo(p, "lane");
         });
      });
      this.acquire(s, "lane");
      this.bossScene(s, "approach", 133.5, -200.5, 74);
      this.bossScene(s, "turn", 166.5, -201.5, 86);
      this.bossScene(s, "close_attack", Double.NaN, 0.0, 0);
      this.bossScene(s, "chase_resume", 161.5, -203.5, 120);
      s.action("disconnect_from_active_m7", ANY, 0.0F, (mc, a) -> {
         this.actor = -1;
         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("save_closed", ANY, 0.0F, 55.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "reopen_same_quest_save",
         ANY,
         0.0F,
         (mc, a) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      this.acquire(s, "rejoin");
      this.bossScene(s, "rejoin", 135.5, -203.5, 110);
      this.bindingPath(s);
      s.action("ordinary_person_on_flat_ground", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         QuestQa.reset(p);
         ServerLevel level = p.level().getServer().overworld();
         level.getChunk(20, 20);
         double y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 328, 328);
         this.plain = new Vec3(328.5, y, 328.5);
         p.teleportTo(level, this.plain.x, y, this.plain.z - 6.0, Set.of(), 0.0F, 8.0F, true);
         CloverPerson person = CloverNpcs.spawnPerson(level, "nash", this.plain.add(-4.0, 0.0, 0.0), -90.0F, true);
         if (person == null) {
            throw new IllegalStateException("Ordinary person failed to spawn");
         } else {
            this.actor = person.getId();
            this.option = "";
            return null;
         }
      }));
      s.waitFor(
         "ordinary_person_visible_at_rest",
         ANY,
         0.0F,
         30.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.level != null
               && mc.level.getEntity(this.actor) instanceof CloverPerson person
               && face(mc, person)
               && CharacterRenderer.drawnTier(this.actor) >= 0;
         }
      );

      for (int direction : new int[]{1, -1}) {
         String label = direction > 0 ? "ordinary_walk" : "ordinary_reverse";
         s.action(label + "_navigation", ANY, 0.0F, (mc, a) -> {
            this.scene = label;
            this.start = mc.level.getGameTime();
            HageQa.onServer(mc, p -> {
               CloverPerson person = (CloverPerson)p.level().getEntity(this.actor);
               if (!person.getNavigation().moveTo(this.plain.x + direction * 5, this.plain.y, this.plain.z, 0.94)) {
                  throw new IllegalStateException("Missing ordinary navigation path");
               } else {
                  return null;
               }
            });
         });
         s.waitFor(label + "_crosses_on_foot", ANY, 0.0F, 15.0F, mc -> {
            CloverPerson person = (CloverPerson)mc.level.getEntity(this.actor);
            face(mc, person);
            if (direction * (person.getX() - this.plain.x) < 3.0) {
               return false;
            } else {
               this.crossings++;
               this.scene = "";
               return true;
            }
         });
      }

      s.waitFor("native_frames_saved", ANY, 0.0F, 45.0F, mc -> this.pending.get() == 0);
      s.action(
         "score_actual_draws",
         ANY,
         0.0F,
         (mc, a) -> {
            Files.writeString(s.output().resolve("revchi-stride.json"), new Gson().toJson(this.samples));

            for (String labelx : List.of("approach", "turn", "chase_resume", "rejoin", "ordinary_walk", "ordinary_reverse")) {
               this.scoreMotion(labelx);
            }

            long visibleCast = this.samples.stream().filter(row -> !row.cast.isEmpty() && row.keyed && row.vfxQuads > 0).count();
            HageQa.result(s, "owned_boss_kick", this.kickFrames >= 4, "submitted attack_04 ticks=" + this.kickFrames);
            HageQa.result(s, "chain_body_and_visible_fx", visibleCast >= 2L, "drawn ticks=" + visibleCast);
            HageQa.result(
               s,
               "moving_cast_hand_contacts",
               this.sampledHands >= 3 && this.maxHandError < 0.05,
               "moving cast samples=" + this.sampledHands + " maximum hand error in model pixels=" + this.maxHandError
            );
            this.scoreRelease();
            HageQa.result(s, "ordinary_navigation_reversed", this.crossings == 2, "crossings=" + this.crossings);
            HageQa.onServer(mc, p -> {
               Entity person = p.level().getEntity(this.actor);
               if (person != null) {
                  person.discard();
               }

               return null;
            });
            mc.options.setCameraType(this.camera);
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.volume);
         }
      );
      s.done(ANY, 0.0F);
   }

   private void bindingPath(ClientAudit.Script s) {
      s.command("matched_daylight_for_side_view", ANY, 0.0F, "time set 6000");
      s.action(
         "place_owned_boss_for_controlled_release",
         ANY,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               CloverPerson boss = (CloverPerson)p.level().getEntity(this.actor);

               for (CloverPerson ally : p.level()
                  .getEntitiesOfClass(
                     CloverPerson.class,
                     boss.getBoundingBox().inflate(60.0),
                     person -> Set.of("asta_ally", "yuno_ally").contains(String.valueOf(Combat.kitOf(person))) && p.getUUID().equals(person.storyOwner())
                  )) {
                  ally.setNoAi(true);
                  ally.getNavigation().stop();
               }

               FighterStance stance = (FighterStance)boss.getData(CloverAttachments.FIGHTER_STANCE);
               boss.setBrain(null);
               boss.setData(CloverAttachments.FIGHTER_STANCE, new FighterStance(stance.engaged(), 0, p.level().getGameTime(), 0.0F));
               Vec3 at = SiteGround.near(p.level(), new Vec3(144.5, 107.0, -200.5), 2);
               if (at == null) {
                  throw new IllegalStateException("Tower Lane cast mark unavailable");
               } else {
                  this.releaseGoal = SiteGround.near(p.level(), at.add(11.0, 0.0, 0.0), 2);
                  Vec3 viewer = SiteGround.near(p.level(), at.add(4.0, 0.0, -5.0), 2);
                  if (this.releaseGoal != null && viewer != null) {
                     boss.teleportTo(at.x, at.y, at.z);
                     float yaw = (float)Math.toDegrees(Math.atan2(at.x - viewer.x, viewer.z - at.z));
                     boss.setYRot(yaw);
                     boss.setYHeadRot(yaw);
                     boss.setYBodyRot(yaw);
                     boss.setDeltaMovement(Vec3.ZERO);
                     p.teleportTo(p.level(), viewer.x, viewer.y, viewer.z, Set.of(), p.getYRot(), 0.0F, true);
                     p.setHealth(p.getMaxHealth());
                     this.option = "directed_binding";
                     return null;
                  } else {
                     throw new IllegalStateException("Tower Lane path unavailable");
                  }
               }
            }
         )
      );
      s.waitFor("normal_binding_dispatch_after_previous_cast", ANY, 0.0F, 20.0F, mc -> {
         CloverPerson boss = (CloverPerson)mc.level.getEntity(this.actor);
         face(mc, boss);
         return server(mc, p -> {
            CloverPerson live = (CloverPerson)p.level().getEntity(this.actor);
            boolean opened = CloverCastService.tryCastNpc(live, "revchi_iron_chain_binding", p::position);
            if (opened) {
               this.controlledStart = p.level().getGameTime();
            }

            return opened;
         });
      });
      s.action("record_cast_before_path", ANY, 0.0F, (mc, a) -> {
         this.scene = "controlled_binding";
         this.start = this.controlledStart;
      });
      s.waitFor("follow_path_through_binding_recovery", ANY, 0.0F, 12.0F, mc -> {
         CloverPerson boss = (CloverPerson)mc.level.getEntity(this.actor);
         face(mc, boss);
         Vec3 at = boss.position();
         RevchiBossChainsScenario.placeThirdPersonCam(mc, at.add(1.8, 2.25, 4.8), at.add(0.0, 1.0, 0.0), 47);
         long age = mc.level.getGameTime() - this.controlledStart;
         if (age >= 25L && !this.sentPath) {
            this.sentPath = server(mc, p -> {
               CloverPerson live = (CloverPerson)p.level().getEntity(this.actor);
               return live.getNavigation().moveTo(this.releaseGoal.x, this.releaseGoal.y, this.releaseGoal.z, 0.95);
            });
         }

         if (age < 77L) {
            return false;
         } else {
            mc.setCameraEntity(mc.player);
            mc.options.fov().set(this.playFov);
            this.scene = "";
            return true;
         }
      });
   }

   private void acquire(ClientAudit.Script s, String name) {
      s.waitFor(
         name + "_live_owned_boss",
         ANY,
         0.0F,
         65.0F,
         mc -> {
            if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null) {
               RoadQuestScenario.closeChapterCards(mc);
               return server(
                     mc,
                     p -> {
                        QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
                        if (step != null && "s2".equals(step.id)) {
                           Mob boss = Encounters.foes(p)
                              .stream()
                              .filter(e -> e.isAlive() && "chain_bandit".equals(Combat.kitOf(e)) && p.getUUID().equals(Combat.claimOf(e).owner()))
                              .findFirst()
                              .orElse(null);
                           if (boss == null) {
                              return false;
                           } else {
                              this.actor = boss.getId();
                              return true;
                           }
                        } else {
                           return false;
                        }
                     }
                  )
                  && mc.level.getEntity(this.actor) instanceof CloverPerson;
            } else {
               return false;
            }
         }
      );
   }

   private void bossScene(ClientAudit.Script s, String label, double x, double z, int ticks) {
      s.action(label + "_player_position", ANY, 0.0F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverPerson boss = (CloverPerson)p.level().getEntity(this.actor);
            Vec3 requested = Double.isNaN(x) ? boss.position().add(1.8, 0.0, 0.0) : new Vec3(x, boss.getY(), z);
            Vec3 target = SiteGround.near(p.level(), requested, 3);
            if (target == null) {
               throw new IllegalStateException("No safe player mark for " + label);
            } else {
               p.teleportTo(p.level(), target.x, target.y, target.z, Set.of(), p.getYRot(), 0.0F, true);
               return null;
            }
         });
         this.scene = label;
         this.start = mc.level.getGameTime();
         this.observedTravel = 0.0;
         this.nextMark = this.start + 145L;
      });
      s.waitFor(label + "_rendered", ANY, 0.0F, 46.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.level != null && mc.level.getEntity(this.actor) instanceof CloverPerson boss) {
            face(mc, boss);
            long var8 = mc.level.getGameTime();
            server(mc, p -> {
               CloverPerson live = (CloverPerson)p.level().getEntity(this.actor);
               if (live == null) {
                  return false;
               } else {
                  this.option = live.brain() instanceof McBrain brain ? String.valueOf(brain.kit().view().option()) : "";
                  if (label.equals("close_attack") && live.onGround() && p.distanceTo(live) > 2.2 && p.tickCount % 5 == 0) {
                     Vec3 beside = live.position().add(p.position().subtract(live.position()).horizontal().normalize().scale(1.6));
                     p.teleportTo(beside.x, beside.y, beside.z);
                  } else if (!label.equals("close_attack") && var8 >= this.nextMark && this.observedTravel < 3.0) {
                     Vec3 mark = SiteGround.near(p.level(), new Vec3(live.getX() < 149.0 ? 166.5 : 133.5, live.getY(), -200.5), 3);
                     if (mark != null) {
                        p.teleportTo(p.level(), mark.x, mark.y, mark.z, Set.of(), p.getYRot(), 0.0F, true);
                     }

                     this.nextMark = var8 + 100L;
                  }

                  if (live.getHealth() < live.getMaxHealth() * 0.5) {
                     live.setHealth(live.getMaxHealth());
                  }

                  if (p.getHealth() < p.getMaxHealth() * 0.7) {
                     p.setHealth(p.getMaxHealth());
                  }

                  return true;
               }
            });
            boolean covered = label.equals("close_attack") ? this.kickFrames >= 4 : this.observedTravel >= 3.0 && var8 - this.start >= ticks;
            if (!covered && var8 - this.start < 650L) {
               return false;
            } else {
               this.scene = "";
               return true;
            }
         } else {
            return false;
         }
      });
   }

   private void record(Minecraft mc, AvatarRenderState state) {
      if (mc.level != null && mc.level.getEntity(this.actor) instanceof CloverPerson person) {
         long var16 = mc.level.getGameTime();
         if (this.last != var16 && mc.gui.screen() == null) {
            this.last = var16;
            ClientSwordLocomotion.Frame gait = (ClientSwordLocomotion.Frame)state.getRenderData(FighterPoses.WALKING);
            CloverPlayerAnimations.PoseFrame keyed = (CloverPlayerAnimations.PoseFrame)state.getRenderData(CloverPlayerAnimations.POSE);
            CastStartPayload cast = ClientCasts.active(this.actor, var16);
            ComboOneMotion.Pose pose = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
            String clip = CharacterRenderer.articulatedClip(state);
            if ("controlled_binding".equals(this.scene)
               && pose != null
               && gait != null
               && walking(gait.clipId())
               && keyed != null
               && keyed.cast()
               && cast != null
               && "revchi_iron_chain_binding".equals(cast.moveId())) {
               ComboOneMotion.Pose original = PlayerContextPose.fromKeyed(keyed.pose(), state.ageInTicks);
               this.maxHandError = Math.max(this.maxHandError, Math.max(handError(original, pose, true), handError(original, pose, false)));
               this.sampledHands++;
            }

            if ("close_attack".equals(this.scene) && "ue_melee_s2_attack_04".equals(clip)) {
               this.kickFrames++;
            }

            if (!this.samples.isEmpty()) {
               RevchiStrideScenario.Sample previous = this.samples.getLast();
               long gap = var16 - previous.tick;
               if (previous.scene.equals(this.scene) && gap > 0L && gap <= 2L && person.onGround()) {
                  double delta = Math.hypot(person.getX() - previous.x, person.getZ() - previous.z);
                  if (delta > 0.035 * gap && delta < 0.8 * gap) {
                     this.observedTravel += delta;
                  }
               }
            }

            Vector3f left = new Vector3f(-2.0F, 0.0F, 0.0F);
            Vector3f right = new Vector3f(2.0F, 0.0F, 0.0F);
            if (pose != null) {
               pose.transform("bipedLeftShin", left, new Vector3f());
               pose.transform("bipedRightShin", right, new Vector3f());
            } else if (keyed != null) {
               CloverClipCore.BonePose l = keyed.pose().get("bipedLeftLeg");
               CloverClipCore.BonePose r = keyed.pose().get("bipedRightLeg");
               if (l != null) {
                  left.z = (float)(12.0 * Math.sin(l.rot()[0]));
               }

               if (r != null) {
                  right.z = (float)(12.0 * Math.sin(r.rot()[0]));
               }
            }

            String shot = "";
            if ((var16 - this.start) % 2L == 0L) {
               shot = String.format(Locale.ROOT, "stride_%s_%03d.png", this.scene, var16 - this.start);
               this.queuedShot = shot;
            }

            this.samples
               .add(
                  new RevchiStrideScenario.Sample(
                     this.scene,
                     person.getStringUUID(),
                     var16,
                     person.getX(),
                     person.getY(),
                     person.getZ(),
                     person.onGround(),
                     clip == null ? "" : clip,
                     gait == null ? "" : gait.clipId(),
                     keyed != null && keyed.cast(),
                     cast == null ? "" : cast.moveId(),
                     cast == null ? -1 : (int)(var16 - cast.startTick()),
                     this.option,
                     (double)left.z,
                     (double)right.z,
                     (double)left.y,
                     (double)right.y,
                     cast != null && CloverRevchiKit.isPage(cast.moveId()) ? CloverRevchiKit.speed(cast.moveId(), var16 - cast.startTick()) : 1.0,
                     chainQuads(cast == null ? "" : cast.moveId()),
                     shot
                  )
               );
         }
      }
   }

   private static int chainQuads(String move) {
      if ("revchi_iron_chain_binding".equals(move)) {
         return CloverMoveVfxRenderer.lastQuads("/revchi_iron_chain_binding/unit.png");
      } else {
         return "revchi_pitless_viper".equals(move) ? CloverMoveVfxRenderer.lastQuads("/revchi_pitless_viper/seg.png") : 0;
      }
   }

   private static double handError(ComboOneMotion.Pose original, ComboOneMotion.Pose shown, boolean right) {
      String forearm = right ? "bipedRightForearm" : "bipedLeftForearm";
      Vector3f reference = new Vector3f(right ? 6.0F : -6.0F, 13.3F, 0.0F);
      Vector3f actual = new Vector3f(reference);
      original.transform(forearm, reference, new Vector3f());
      shown.transform(forearm, actual, new Vector3f());
      return reference.distance(actual);
   }

   private void scoreRelease() {
      int planted = 0;
      int mobile = 0;
      int layered = 0;
      int firstStep = -1;
      int firstGait = -1;
      double low = Double.POSITIVE_INFINITY;
      double high = Double.NEGATIVE_INFINITY;
      RevchiStrideScenario.Sample previous = null;

      for (RevchiStrideScenario.Sample row : this.samples) {
         if (row.scene.equals("controlled_binding")) {
            if (previous != null && row.tick - previous.tick <= 2L && "revchi_iron_chain_binding".equals(row.cast) && row.keyed) {
               double speed = Math.hypot(row.x - previous.x, row.z - previous.z) / (row.tick - previous.tick);
               boolean walks = walking(row.gait);
               if (row.speedFactor == 0.0 && speed < 0.015 && !walks) {
                  planted++;
               }

               if (row.speedFactor > 0.0 && row.age >= 24 && row.grounded && speed > 0.035 && speed < 0.8) {
                  if (firstStep < 0) {
                     firstStep = row.age;
                  }

                  mobile++;
                  if (walks) {
                     if (firstGait < 0) {
                        firstGait = row.age;
                     }

                     layered++;
                     low = Math.min(low, row.leftZ - row.rightZ);
                     high = Math.max(high, row.leftZ - row.rightZ);
                  }
               }
            }

            previous = row;
         }
      }

      HageQa.result(this.log, "binding_plant", planted >= 3, "stationary keyed plant ticks=" + planted);
      HageQa.result(
         this.log,
         "binding_walks_under_cast",
         this.sentPath && layered >= 4 && layered >= mobile * 0.8 && firstGait - firstStep <= 3 && high - low > 1.0,
         "mobile keyed ticks="
            + mobile
            + " layered="
            + layered
            + " firstMove="
            + firstStep
            + " firstStride="
            + firstGait
            + " ankle excursion="
            + (layered == 0 ? 0.0 : high - low)
      );
   }

   private static boolean walking(String clip) {
      return clip.contains("walk") || clip.contains("run") || clip.contains("strafe");
   }

   private void scoreMotion(String name) {
      int moves = 0;
      int gait = 0;
      long firstGroundMove = -1L;
      long firstStride = -1L;
      double min = Double.POSITIVE_INFINITY;
      double max = Double.NEGATIVE_INFINITY;
      RevchiStrideScenario.Sample previous = null;

      for (RevchiStrideScenario.Sample row : this.samples) {
         if (name.equals(row.scene)) {
            if (previous != null && row.tick > previous.tick && row.tick - previous.tick <= 2L) {
               double speed = Math.hypot(row.x - previous.x, row.z - previous.z) / (row.tick - previous.tick);
               if (speed > 0.035 && speed < 0.8 && row.grounded) {
                  moves++;
                  String clip = row.gait.isEmpty() ? row.clip : row.gait;
                  boolean gaitOwnsLegs = !row.gait.isEmpty()
                     || row.clip.startsWith("ue_npc_")
                     || walking(row.clip)
                     || row.keyed && !row.cast.isEmpty() && row.speedFactor > 0.0;
                  if (gaitOwnsLegs && firstGroundMove < 0L) {
                     firstGroundMove = row.tick;
                  }

                  if (walking(clip)) {
                     if (firstStride < 0L) {
                        firstStride = row.tick;
                     }

                     gait++;
                     min = Math.min(min, row.leftZ - row.rightZ);
                     max = Math.max(max, row.leftZ - row.rightZ);
                  }
               }
            }

            previous = row;
         }
      }

      long lag = firstStride - firstGroundMove;
      HageQa.result(
         this.log,
         name + "_native_stride",
         gait >= 3 && max - min > 0.8 && firstGroundMove >= 0L && lag <= 3L,
         "moving ticks="
            + moves
            + " gait ticks="
            + gait
            + " first eligible step to stride="
            + lag
            + " ticks, fore/aft ankle excursion="
            + (gait == 0 ? 0.0 : max - min)
      );
   }

   private static boolean face(Minecraft mc, CloverPerson person) {
      if (mc.player != null && person != null) {
         Vec3 aim = person.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
         mc.player.setYRot((float)Math.toDegrees(Math.atan2(-aim.x, aim.z)));
         mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance()))));
         return true;
      } else {
         return false;
      }
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private record Sample(
      String scene,
      String uuid,
      long tick,
      double x,
      double y,
      double z,
      boolean grounded,
      String clip,
      String gait,
      boolean keyed,
      String cast,
      int age,
      String option,
      double leftZ,
      double rightZ,
      double leftY,
      double rightY,
      double speedFactor,
      int vfxQuads,
      String screenshot
   ) {
   }
}
