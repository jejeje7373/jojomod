package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxHalo;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Encounters;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;

public final class RevchiBossChainsScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String QUEST = "prelude/m7";
   private static final String BOSS_KIT = "chain_bandit";
   private static final String TAG = "clover_qa_revchi_boss_chains";
   private static final double LANE_Z = -200.5;
   private final AtomicInteger pendingShots = new AtomicInteger();
   private final Map<Long, Integer> livePhaseMask = new HashMap<>();
   private ClientAudit.Script audit;
   private volatile int liveBossId = -1;
   private volatile Vec3 latestBookPos = null;
   private volatile int latestBookEntity = -1;
   private long liveStartTick = -1L;
   private int lastReply = -100;
   private int liveCastsCaptured = 0;
   private int liveShotsTaken = 0;
   private int stagedBossId = -1;
   private int stagedTargetId = -1;
   private int stagedIceId = -1;
   private double groundY = 107.0;
   private long castStart = -1L;
   private int savedFov = 70;
   private CameraType savedCamera = CameraType.THIRD_PERSON_BACK;
   private boolean savedHudHidden;

   @Override
   public String description() {
      return "Live prelude/m7 Revchi boss encounter + range/motion/obstruction chain continuity matrix";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      HageQa.allPages(s);
      s.waitFor("enter_world", ANY, 0.2F, 35.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            RoadQuestScenario.closeChapterCards(mc);
            return mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.action("prepare_live_quest_encounter", ANY, 0.2F, (mc, a) -> {
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedCamera = mc.options.getCameraType();
         this.savedHudHidden = mc.gui.hud.isHidden();
         logEnvironment(mc, a);
         CloverBookFloatRenderer.observeMotion(sample -> {
            if (sample.entityId() == this.liveBossId || sample.entityId() == this.stagedBossId) {
               this.latestBookEntity = sample.entityId();
               this.latestBookPos = sample.book();
            }
         });
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            HageQa.pastChurch(p, 5);
            MinecraftServer server = p.level().getServer();
            ServerLevel hage = HageQa.hage(p);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
            hage.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, true, server);
            hage.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            hage.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
            hage.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
            p.removeData(CloverAttachments.ROAD_TRINKETS);
            p.removeAllEffects();
            p.setAbsorptionAmount(0.0F);
            CloverRevchiCombat.forget(p);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.resetPoints(p);
            CloverStats.setLevel(p, 4);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("hage_three_leaf"));
            p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("hage_three_leaf")));
            CloverMana.fill(p);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(5.0F);
            QuestQa.start(p, "prelude/m7");
            QuestQa.goTo(p, "orphanage");
            this.lastReply = -100;
            return null;
         });
      });
      s.command("resume_ticks", ANY, 0.0F, "tick unfreeze");
      s.command("daylight_noon", ANY, 0.0F, "time set 6000");
      s.command("clear_weather", ANY, 0.0F, "weather clear");
      s.waitFor(
         "sister_lily_sends_to_lane",
         ANY,
         0.0F,
         60.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            QuestDialoguePayload conversation = QuestClientModel.dialogue();
            if (conversation != null && !conversation.replies().isEmpty() && mc.player.tickCount - this.lastReply >= 8) {
               QuestClientModel.reply(conversation.replies().getFirst().index());
               this.lastReply = mc.player.tickCount;
            }

            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
                     if (step == null) {
                        return false;
                     } else if (step.id.equals("s1")) {
                        return true;
                     } else {
                        if (conversation == null && p.tickCount % 8 == 0) {
                           p.level()
                              .getEntitiesOfClass(CloverPerson.class, p.getBoundingBox().inflate(50.0), e -> "lily".equals(e.npcId()) && e.broadcastToPlayer(p))
                              .stream()
                              .findFirst()
                              .ifPresent(lily -> {
                                 Vec3 at = lily.position().add(0.9, 0.0, 0.0);
                                 p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), p.getYRot(), 0.0F, true);
                                 NeoForge.EVENT_BUS.post(new EntityInteract(p, InteractionHand.MAIN_HAND, lily, Vec3.ZERO));
                              });
                        }

                        return false;
                     }
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.action("go_to_quest_lane", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> QuestQa.goTo(p, "lane")));
      s.waitFor("live_boss_spawned", ANY, 0.0F, 45.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);

         try {
            return HageQa.onServer(mc, p -> {
               QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
               if (step != null && step.id.equals("s2")) {
                  Mob boss = Encounters.foes(p).stream().filter(e -> "chain_bandit".equals(Combat.kitOf(e)) && e.isAlive()).findFirst().orElse(null);
                  if (boss == null) {
                     return false;
                  } else {
                     this.liveBossId = boss.getId();
                     this.liveStartTick = p.level().getGameTime();
                     return true;
                  }
               } else {
                  return false;
               }
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.waitFor("observe_live_quest_combat", ANY, 0.0F, 32.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.level == null || mc.player == null) {
            return false;
         } else if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else if (mc.level.getEntity(this.liveBossId) instanceof LivingEntity boss && boss.isAlive()) {
            long now = mc.level.getGameTime();
            long elapsed = now - this.liveStartTick;
            if (elapsed % 10L == 0L) {
               try {
                  HageQa.onServer(mc, p -> {
                     if (p.getHealth() < p.getMaxHealth() * 0.5F) {
                        p.setHealth(p.getMaxHealth());
                     }

                     if (p.level().getEntity(this.liveBossId) instanceof LivingEntity lb && lb.isAlive() && lb.getHealth() < lb.getMaxHealth() * 0.35F) {
                        lb.setHealth(lb.getMaxHealth());
                     }

                     return null;
                  });
               } catch (Exception var19) {
               }
            }

            CameraType wantCam = this.liveCastsCaptured % 2 == 0 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON;
            if (mc.options.getCameraType() != wantCam) {
               mc.options.setCameraType(wantCam);
            }

            Vec3 toBoss = boss.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-toBoss.x, toBoss.z)));
            mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(toBoss.y, toBoss.horizontalDistance()))));
            boolean left = elapsed / 22L % 2L == 0L;
            mc.options.keyLeft.setDown(left);
            mc.options.keyRight.setDown(!left);
            mc.options.keyUp.setDown(toBoss.horizontalDistance() > 8.5);
            mc.options.keyDown.setDown(toBoss.horizontalDistance() < 4.0);
            if (elapsed % 35L == 0L && mc.gui.screen() == null) {
               HageQa.castPage(mc, 0);
            }

            CastStartPayload cast = ClientCasts.active(this.liveBossId, now);
            if (cast != null && CloverRevchiKit.isPage(cast.moveId())) {
               int age = (int)(now - cast.startTick());
               int mask = this.livePhaseMask.getOrDefault(cast.startTick(), 0);
               boolean isBind = "revchi_iron_chain_binding".equals(cast.moveId());
               int phaseBit = 0;
               String phaseName = null;
               if (age >= 17 && age <= 20 && (mask & 1) == 0) {
                  phaseBit = 1;
                  phaseName = "tell";
               } else if (age >= 24 && age <= 27 && (mask & 2) == 0) {
                  phaseBit = 2;
                  phaseName = "launch";
               } else if (age >= 30 && age <= 34 && (mask & 4) == 0) {
                  phaseBit = 4;
                  phaseName = isBind ? "coil" : "rakes";
               } else if (age >= 39 && age <= 44 && (mask & 8) == 0) {
                  phaseBit = 8;
                  phaseName = isBind ? "hold" : "converge";
               } else if (age >= 47 && age <= 54 && (mask & 16) == 0) {
                  phaseBit = 16;
                  phaseName = "late";
               }

               if (phaseBit != 0 && this.liveShotsTaken < 20) {
                  if (mask == 0) {
                     this.liveCastsCaptured++;
                  }

                  this.livePhaseMask.put(cast.startTick(), mask | phaseBit);
                  this.liveShotsTaken++;
                  String shortMove = isBind ? "bind" : "viper";
                  String name = String.format(Locale.ROOT, "live_c%d_%s_%s_t%d", this.liveCastsCaptured, shortMove, phaseName, age);
                  this.grabWithTelemetry(mc, name, boss, cast, age);
               }
            }

            return elapsed >= 440L || this.liveCastsCaptured >= 4 && this.liveShotsTaken >= 14 && elapsed >= 200L;
         } else {
            return true;
         }
      });
      s.action(
         "finish_live_quest_combat",
         ANY,
         0.2F,
         (mc, a) -> {
            mc.options.keyUp.setDown(false);
            mc.options.keyDown.setDown(false);
            mc.options.keyLeft.setDown(false);
            mc.options.keyRight.setDown(false);
            a.log("live quest summary: castsCaptured=" + this.liveCastsCaptured + " shotsTaken=" + this.liveShotsTaken);
            HageQa.onServer(
               mc,
               p -> {
                  ServerLevel hage = HageQa.hage(p);
                  QuestQa.complete(p, "prelude/m7");

                  for (Mob foe : Encounters.foes(p)) {
                     foe.discard();
                  }

                  for (Mob e : hage.getEntitiesOfClass(
                     Mob.class,
                     p.getBoundingBox().inflate(80.0),
                     m -> Set.of("asta_ally", "yuno_ally", "chain_bandit").contains(String.valueOf(Combat.kitOf(m)))
                  )) {
                     e.discard();
                  }

                  this.liveBossId = -1;
                  p.setGameMode(GameType.CREATIVE);
                  p.getAbilities().flying = false;
                  p.onUpdateAbilities();
                  p.setHealth(p.getMaxHealth());
                  QuestQa.goTo(p, "lane");
                  return null;
               }
            );
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }
         }
      );
      s.waitFor("dismiss_quest_card", ANY, 0.2F, 15.0F, mc -> {
         dismissScreens(mc);
         return mc.gui.screen() == null;
      });
      s.waitFor("lane_settled_for_matrix", ANY, 0.2F, 15.0F, mc -> {
         dismissScreens(mc);
         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      s.action(
         "spawn_matrix_actors",
         GAME,
         0.2F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel hage = HageQa.hage(p);

               for (LivingEntity e : hage.getEntitiesOfClass(
                  LivingEntity.class, p.getBoundingBox().inflate(80.0), ent -> ent.entityTags().contains("clover_qa_revchi_boss_chains")
               )) {
                  e.discard();
               }

               this.groundY = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 147, (int)Math.floor(-200.5));
               p.getAbilities().mayfly = true;
               p.getAbilities().flying = true;
               p.onUpdateAbilities();
               p.teleportTo(hage, 147.0, this.groundY + 14.0, -214.5, Set.of(), 0.0F, 0.0F, true);
               CloverPerson boss = CloverNpcs.spawnPerson(hage, "", new Vec3(143.5, this.groundY, -200.5), -90.0F, true);
               if (boss == null) {
                  throw new IllegalStateException("Failed to spawn matrix boss");
               } else {
                  FighterKits.attach(boss, "chain_bandit", 5, null);
                  if (boss instanceof CloverFighter) {
                     boss.setBrain(null);
                  }

                  boss.setLook("revchi");
                  boss.addTag("clover_qa_revchi_boss_chains");
                  boss.setNoAi(true);
                  boss.setPersistenceRequired();
                  setMaxHealth(boss, 500.0);
                  this.stagedBossId = boss.getId();
                  CloverPerson target = CloverNpcs.spawnPerson(hage, "", new Vec3(151.5, this.groundY, -200.5), 90.0F, true);
                  if (target == null) {
                     throw new IllegalStateException("Failed to spawn matrix target");
                  } else {
                     FighterKits.attach(target, "yuno_ally", 5, null);
                     if (target instanceof CloverFighter) {
                        target.setBrain(null);
                     }

                     target.setLook("yuno");
                     target.addTag("clover_qa_revchi_boss_chains");
                     target.setNoAi(true);
                     target.setPersistenceRequired();
                     setMaxHealth(target, 500.0);
                     this.stagedTargetId = target.getId();
                     CloverPerson ice = CloverNpcs.spawnPerson(hage, "", new Vec3(130.0, this.groundY, -212.5), 15.0F, true);
                     if (ice == null) {
                        throw new IllegalStateException("Failed to spawn overlap ice caster");
                     } else {
                        FighterKits.attach(ice, "yuno_ally", 5, null);
                        if (ice instanceof CloverFighter) {
                           ice.setBrain(null);
                        }

                        ice.setLook("heath");
                        ice.addTag("clover_qa_revchi_boss_chains");
                        ice.setNoAi(true);
                        ice.setPersistenceRequired();
                        setMaxHealth(ice, 500.0);
                        this.stagedIceId = ice.getId();
                        return null;
                     }
                  }
               }
            }
         )
      );
      s.waitFor(
         "matrix_actors_tracked",
         GAME,
         0.2F,
         15.0F,
         mc -> mc.level != null
            && mc.level.getEntity(this.stagedBossId) != null
            && mc.level.getEntity(this.stagedTargetId) != null
            && mc.level.getEntity(this.stagedIceId) != null
      );
      s.command("night_reference_time", GAME, 0.0F, "time set 18000");
      this.matrixCase(
         s,
         "night_wall_viper_alone",
         "revchi_pitless_viper",
         159.5,
         -196.8,
         161.8,
         -202.2,
         0.0,
         162.5,
         2.5,
         -204.5,
         160.2,
         1.5,
         -197.5,
         72,
         new int[]{19, 28, 32, 37, 42, 48},
         null,
         null
      );
      boolean[] overlapFired = new boolean[]{false, false};
      s.action("night_wall_viper_overlap_cast", ANY, 0.15F, (mc, a) -> {
         dismissScreens(mc);
         overlapFired[0] = false;
         overlapFired[1] = false;
         placeThirdPersonCam(mc, new Vec3(162.5, this.groundY + 2.5, -204.5), new Vec3(160.2, this.groundY + 1.5, -197.5), 72);
         boolean started = HageQa.onServer(mc, p -> {
            LivingEntity boss = (LivingEntity)p.level().getEntity(this.stagedBossId);
            LivingEntity yuno = (LivingEntity)p.level().getEntity(this.stagedTargetId);
            LivingEntity ice = (LivingEntity)p.level().getEntity(this.stagedIceId);
            if (boss != null && yuno != null && ice != null) {
               CloverRevchiCombat.forget(yuno);
               yuno.setHealth(yuno.getMaxHealth());
               boss.snapTo(159.5, this.groundY, -196.8, -160.0F, 0.0F);
               face(boss, -160.0F);
               yuno.snapTo(158.4, this.groundY, -201.4, -10.0F, 0.0F);
               face(yuno, -10.0F);
               ice.snapTo(161.8, this.groundY, -202.4, 20.0F, 0.0F);
               face(ice, 20.0F);
               this.castStart = p.level().getGameTime();
               return CloverCastService.tryCastNpc(boss, "revchi_pitless_viper", ice::position);
            } else {
               return false;
            }
         });
         HageQa.result(a, "night_wall_viper_overlap_started", started, "revchi_pitless_viper");
      });

      for (int targetAge : new int[]{30, 37, 42, 48}) {
         String shotName = "night_wall_viper_overlap_t" + targetAge;
         s.waitFor(shotName + "_wait", ANY, 0.0F, 12.0F, mc -> {
            dismissScreens(mc);
            if (this.castStart >= 0L && mc.level != null) {
               int age = (int)(mc.level.getGameTime() - this.castStart);
               if (!overlapFired[0] && age >= 12) {
                  overlapFired[0] = true;

                  try {
                     HageQa.onServer(mc, p -> {
                        LivingEntity boss = (LivingEntity)p.level().getEntity(this.stagedBossId);
                        LivingEntity yuno = (LivingEntity)p.level().getEntity(this.stagedTargetId);
                        if (boss != null && yuno != null) {
                           CloverCastService.tryCastNpc(yuno, "yuno_towering_tornado", boss::position);
                        }

                        return null;
                     });
                  } catch (Exception var7x) {
                  }
               }

               if (!overlapFired[1] && age >= 22) {
                  overlapFired[1] = true;

                  try {
                     HageQa.onServer(mc, p -> {
                        LivingEntity boss = (LivingEntity)p.level().getEntity(this.stagedBossId);
                        LivingEntity ice = (LivingEntity)p.level().getEntity(this.stagedIceId);
                        if (boss != null && ice != null) {
                           CloverCastService.tryCastNpc(ice, "heath_ground_freeze", boss::position);
                        }

                        return null;
                     });
                  } catch (Exception var6x) {
                  }
               }

               return age >= targetAge;
            } else {
               return false;
            }
         });
         s.action(shotName + "_grab", GAME, 0.0F, (mc, a) -> {
            LivingEntity boss = mc.level == null ? null : (LivingEntity)mc.level.getEntity(this.stagedBossId);
            CastStartPayload cast = ClientCasts.active(this.stagedBossId, mc.level.getGameTime());
            this.grabWithTelemetry(mc, shotName, boss, cast, (int)(mc.level.getGameTime() - this.castStart));
         });
      }

      s.waitFor("night_wall_viper_overlap_done", ANY, 0.0F, 15.0F, mc -> {
         dismissScreens(mc);
         return ClientCasts.active(this.stagedBossId, mc.level.getGameTime()) == null;
      });
      s.action("park_overlap_ice", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Entity ice = p.level().getEntity(this.stagedIceId);
         if (ice != null) {
            ice.snapTo(130.0, this.groundY, -212.5, 0.0F, 0.0F);
         }

         return null;
      }));
      this.matrixCase(
         s,
         "night_wall_bind_alone",
         "revchi_iron_chain_binding",
         159.5,
         -196.8,
         161.8,
         -202.2,
         0.0,
         162.5,
         2.5,
         -204.5,
         160.2,
         1.5,
         -197.5,
         72,
         new int[]{19, 26, 31, 42},
         null,
         null
      );
      s.command("daylight_matrix_time", GAME, 0.0F, "time set 6000");
      this.matrixCase(
         s,
         "bind_far_12m",
         "revchi_iron_chain_binding",
         141.0,
         -200.5,
         152.8,
         -200.5,
         0.0,
         147.0,
         3.0,
         -194.1,
         146.9,
         1.2,
         -200.5,
         62,
         new int[]{25, 28, 33},
         null,
         null
      );
      this.matrixCase(
         s,
         "viper_far_13m",
         "revchi_pitless_viper",
         140.5,
         -200.5,
         153.3,
         -200.5,
         0.0,
         147.0,
         3.1,
         -193.9,
         146.9,
         1.3,
         -200.5,
         64,
         new int[]{29, 36, 42},
         null,
         null
      );
      this.matrixCase(
         s,
         "bind_boss_moved",
         "revchi_iron_chain_binding",
         143.5,
         -200.5,
         151.5,
         -200.5,
         0.0,
         147.5,
         2.6,
         -194.7,
         147.0,
         1.15,
         -200.5,
         58,
         new int[]{27, 34, 42},
         new RevchiBossChainsScenario.MoveEvent(25, 141.0, -202.9, -20.0F),
         null
      );
      this.matrixCase(
         s,
         "viper_boss_moved",
         "revchi_pitless_viper",
         143.5,
         -200.5,
         151.5,
         -200.5,
         0.0,
         147.5,
         2.8,
         -194.5,
         147.0,
         1.25,
         -200.5,
         60,
         new int[]{30, 37, 42},
         new RevchiBossChainsScenario.MoveEvent(26, 141.0, -202.9, -20.0F),
         null
      );
      this.matrixCase(
         s,
         "bind_target_moved",
         "revchi_iron_chain_binding",
         143.5,
         -200.5,
         151.0,
         -200.5,
         0.0,
         148.0,
         2.5,
         -194.9,
         149.2,
         1.15,
         -200.5,
         58,
         new int[]{27, 31, 35},
         null,
         new RevchiBossChainsScenario.MoveEvent(28, 153.5, -202.5, 90.0F)
      );
      s.action("bind_to_viper_start", ANY, 0.15F, (mc, a) -> {
         dismissScreens(mc);
         placeThirdPersonCam(mc, new Vec3(147.5, this.groundY + 2.6, -194.7), new Vec3(147.5, this.groundY + 1.15, -200.5), 58);
         HageQa.onServer(mc, p -> {
            LivingEntity boss = (LivingEntity)p.level().getEntity(this.stagedBossId);
            LivingEntity target = (LivingEntity)p.level().getEntity(this.stagedTargetId);
            if (boss != null && target != null) {
               CloverRevchiCombat.forget(target);
               Binds.free(target);
               target.discard();
               CloverPerson fresh = spawnTarget(HageQa.hage(p), new Vec3(151.5, this.groundY, -200.5), 90.0F);
               this.stagedTargetId = fresh.getId();
               boss.snapTo(143.5, this.groundY, -200.5, -90.0F, 0.0F);
               face(boss, -90.0F);
               this.castStart = p.level().getGameTime();
               CloverCastService.tryCastNpc(boss, "revchi_iron_chain_binding", fresh::position);
            }

            return null;
         });
      });
      s.waitFor("bind_to_viper_pre_wait", GAME, 0.0F, 12.0F, mc -> mc.level != null && mc.level.getGameTime() - this.castStart >= 44L);
      s.action("bind_to_viper_pre_grab", GAME, 0.0F, (mc, a) -> {
         LivingEntity boss = mc.level == null ? null : (LivingEntity)mc.level.getEntity(this.stagedBossId);
         CastStartPayload cast = ClientCasts.active(this.stagedBossId, mc.level.getGameTime());
         this.grabWithTelemetry(mc, "bind_to_viper_t44_pre", boss, cast, (int)(mc.level.getGameTime() - this.castStart));
      });
      s.waitFor("bind_to_viper_cast_wait", GAME, 0.0F, 12.0F, mc -> mc.level != null && mc.level.getGameTime() - this.castStart >= 46L);
      s.action("bind_to_viper_fire", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         LivingEntity boss = (LivingEntity)p.level().getEntity(this.stagedBossId);
         LivingEntity target = (LivingEntity)p.level().getEntity(this.stagedTargetId);
         if (boss != null && target != null) {
            this.castStart = p.level().getGameTime();
            CloverCastService.tryCastNpc(boss, "revchi_pitless_viper", target::position);
         }

         return null;
      }));
      s.waitFor("bind_to_viper_post_wait", GAME, 0.0F, 12.0F, mc -> mc.level != null && mc.level.getGameTime() - this.castStart >= 4L);
      s.action("bind_to_viper_post_grab", GAME, 0.0F, (mc, a) -> {
         LivingEntity boss = mc.level == null ? null : (LivingEntity)mc.level.getEntity(this.stagedBossId);
         CastStartPayload cast = ClientCasts.active(this.stagedBossId, mc.level.getGameTime());
         this.grabWithTelemetry(mc, "bind_to_viper_t50_post", boss, cast, (int)(mc.level.getGameTime() - this.castStart));
      });
      s.waitFor("bind_to_viper_done", GAME, 0.0F, 15.0F, mc -> ClientCasts.active(this.stagedBossId, mc.level.getGameTime()) == null);
      s.waitFor("all_screenshots_written", ANY, 0.2F, 15.0F, mc -> this.pendingShots.get() <= 0);
      s.action("cleanup", ANY, 0.2F, (mc, a) -> {
         CloverBookFloatRenderer.observeMotion(null);
         mc.options.keyUp.setDown(false);
         mc.options.keyDown.setDown(false);
         mc.options.keyLeft.setDown(false);
         mc.options.keyRight.setDown(false);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.savedCamera);
         mc.options.fov().set(this.savedFov);
         if (mc.gui.hud.isHidden() != this.savedHudHidden) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            MinecraftServer server = p.level().getServer();
            hage.getGameRules().set(GameRules.ADVANCE_TIME, true, server);
            hage.getGameRules().set(GameRules.ADVANCE_WEATHER, true, server);

            for (int id : new int[]{this.stagedBossId, this.stagedTargetId, this.stagedIceId}) {
               if (id >= 0) {
                  Entity e = hage.getEntity(id);
                  if (e != null) {
                     e.discard();
                  }
               }
            }

            return null;
         });
         a.log("final haloFrames=" + CloverVfxHalo.INSTANCE.frames() + " packInUse=" + CloverMoveVfxRenderer.packInUse());
      });
      s.done(ANY, 0.25F);
   }

   private void matrixCase(
      ClientAudit.Script s,
      String id,
      String move,
      double bx,
      double bz,
      double tx,
      double tz,
      double tyOff,
      double camX,
      double camYOff,
      double camZ,
      double aimX,
      double aimYOff,
      double aimZ,
      int fov,
      int[] ages,
      RevchiBossChainsScenario.MoveEvent bossMove,
      RevchiBossChainsScenario.MoveEvent targetMove
   ) {
      boolean[] moved = new boolean[]{false, false};
      s.action(id + "_cast", ANY, 0.15F, (mc, a) -> {
         dismissScreens(mc);
         moved[0] = false;
         moved[1] = false;
         placeThirdPersonCam(mc, new Vec3(camX, this.groundY + camYOff, camZ), new Vec3(aimX, this.groundY + aimYOff, aimZ), fov);
         boolean started = HageQa.onServer(mc, p -> {
            LivingEntity boss = (LivingEntity)p.level().getEntity(this.stagedBossId);
            LivingEntity target = (LivingEntity)p.level().getEntity(this.stagedTargetId);
            if (boss != null && target != null) {
               CloverRevchiCombat.forget(target);
               Binds.free(target);
               Vec3 tPos = new Vec3(tx, this.groundY + tyOff, tz);
               Vec3 bPos = new Vec3(bx, this.groundY, bz);
               float yawToTarget = (float)Math.toDegrees(Math.atan2(-(tPos.x - bPos.x), tPos.z - bPos.z));
               float yawToBoss = (float)Math.toDegrees(Math.atan2(-(bPos.x - tPos.x), bPos.z - tPos.z));
               if ("revchi_iron_chain_binding".equals(move)) {
                  target.discard();
                  target = spawnTarget(HageQa.hage(p), tPos, yawToBoss);
                  this.stagedTargetId = target.getId();
               } else {
                  target.setHealth(target.getMaxHealth());
                  target.snapTo(tPos.x, tPos.y, tPos.z, yawToBoss, 0.0F);
                  face(target, yawToBoss);
               }

               boss.snapTo(bPos.x, bPos.y, bPos.z, yawToTarget, 0.0F);
               face(boss, yawToTarget);
               this.castStart = p.level().getGameTime();
               return CloverCastService.tryCastNpc(boss, move, target::position);
            } else {
               return false;
            }
         });
         HageQa.result(a, id + "_started", started, move);
      });

      for (int targetAge : ages) {
         String shotName = id + "_t" + targetAge;
         s.waitFor(shotName + "_wait", ANY, 0.0F, 12.0F, mc -> {
            dismissScreens(mc);
            if (this.castStart >= 0L && mc.level != null) {
               int age = (int)(mc.level.getGameTime() - this.castStart);
               if (bossMove != null && !moved[0] && age >= bossMove.atAge()) {
                  moved[0] = true;

                  try {
                     HageQa.onServer(mc, p -> {
                        LivingEntity boss = (LivingEntity)p.level().getEntity(this.stagedBossId);
                        if (boss != null) {
                           boss.snapTo(bossMove.x(), this.groundY, bossMove.z(), bossMove.yaw(), 0.0F);
                           face(boss, bossMove.yaw());
                        }

                        return null;
                     });
                  } catch (Exception var9) {
                     throw new IllegalStateException(var9);
                  }
               }

               if (targetMove != null && !moved[1] && age >= targetMove.atAge()) {
                  moved[1] = true;

                  try {
                     HageQa.onServer(mc, p -> {
                        LivingEntity target = (LivingEntity)p.level().getEntity(this.stagedTargetId);
                        if (target != null) {
                           target.snapTo(targetMove.x(), this.groundY, targetMove.z(), targetMove.yaw(), 0.0F);
                           face(target, targetMove.yaw());
                        }

                        return null;
                     });
                  } catch (Exception var8x) {
                     throw new IllegalStateException(var8x);
                  }
               }

               return age >= targetAge;
            } else {
               return false;
            }
         });
         s.action(shotName + "_grab", ANY, 0.0F, (mc, a) -> {
            dismissScreens(mc);
            LivingEntity boss = mc.level == null ? null : (LivingEntity)mc.level.getEntity(this.stagedBossId);
            CastStartPayload cast = ClientCasts.active(this.stagedBossId, mc.level.getGameTime());
            int age = (int)(mc.level.getGameTime() - this.castStart);
            this.grabWithTelemetry(mc, shotName, boss, cast, age);
         });
      }

      s.waitFor(id + "_done", ANY, 0.0F, 15.0F, mc -> {
         dismissScreens(mc);
         return ClientCasts.active(this.stagedBossId, mc.level.getGameTime()) == null;
      });
   }

   private void grabWithTelemetry(Minecraft mc, String name, LivingEntity boss, CastStartPayload cast, int age) {
      Vec3 bossPos = boss == null ? Vec3.ZERO : boss.position();
      Vec3 lockOrigin = cast == null ? Vec3.ZERO : cast.origin();
      Vec3 aim = cast == null ? Vec3.ZERO : cast.aim();
      double bossDrift = boss != null && cast != null ? bossPos.distanceTo(lockOrigin) : 0.0;
      double aimDist = cast == null ? 0.0 : aim.subtract(lockOrigin).horizontalDistance();
      double aimDy = cast == null ? 0.0 : aim.y - lockOrigin.y;
      double bookDrift = this.latestBookPos != null && boss != null && this.latestBookEntity == boss.getId() && cast != null
         ? this.latestBookPos.distanceTo(lockOrigin)
         : -1.0;
      int spent = boss instanceof CloverPerson cp && cast != null ? cp.revchiSpentMask(cast.startTick()) : -99;
      int bound = boss instanceof CloverPerson cpx ? cpx.revchiBoundEntityId() : -1;
      Vec3 camPos = mc.gameRenderer.mainCamera().position();
      this.audit
         .log(
            String.format(
               Locale.ROOT,
               "shot %s move=%s age=%d aimDist=%.2f aimDy=%.2f bossDrift=%.2f bookToLock=%.2f bossYaw=%.1f castYaw=%.1f spent=%d bound=%d quads=%d pack=%s cam=(%.1f,%.1f,%.1f)",
               name,
               cast == null ? "none" : cast.moveId(),
               age,
               aimDist,
               aimDy,
               bossDrift,
               bookDrift,
               boss == null ? 0.0F : boss.getYRot(),
               cast == null ? 0.0F : cast.yaw(),
               spent,
               bound,
               CloverMoveVfxRenderer.lastQuads(),
               CloverMoveVfxRenderer.packInUse(),
               camPos.x,
               camPos.y,
               camPos.z
            )
         );
      this.pendingShots.incrementAndGet();
      Screenshot.grab(this.audit.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> this.pendingShots.decrementAndGet());
   }

   static void placeThirdPersonCam(Minecraft mc, Vec3 desiredEye, Vec3 aim, int fov) {
      Vec3 dir = aim.subtract(desiredEye).normalize();
      Vec3 anchorEye = desiredEye.add(dir.scale(4.0));
      float yaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(dir.y, Math.hypot(dir.x, dir.z))));
      ArmorStand cam = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      cam.setInvisible(true);
      cam.snapTo(anchorEye.x, anchorEye.y - cam.getEyeHeight(), anchorEye.z, yaw, pitch);
      cam.setYHeadRot(yaw);
      cam.yRotO = yaw;
      cam.xRotO = pitch;
      cam.yHeadRotO = yaw;
      mc.options.fov().set(fov);
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      mc.setCameraEntity(cam);
   }

   private static void logEnvironment(Minecraft mc, ClientAudit.Script audit) {
      StringBuilder mods = new StringBuilder();

      for (String modId : List.of("iris", "sodium", "distanthorizons", "immediatelyfast", "geckolib")) {
         ModList.get().getModContainerById(modId).ifPresent(c -> mods.append(modId).append('=').append(c.getModInfo().getVersion()).append(' '));
      }

      DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
      String backend = device.backendName() + " / " + device.name() + " (" + device.vendorName() + ", " + device.driverInfo() + ")";
      String irisCfg = "none";

      try {
         Path props = mc.gameDirectory.toPath().resolve("config/iris.properties");
         if (Files.isRegularFile(props)) {
            irisCfg = String.join("; ", Files.readAllLines(props).stream().filter(l -> !l.startsWith("#") && !l.isBlank()).toList());
         }
      } catch (Exception var7) {
      }

      audit.log(
         "env packInUse=" + CloverMoveVfxRenderer.packInUse() + " mods=[" + mods.toString().trim() + "] backend=[" + backend + "] iris=[" + irisCfg + "]"
      );
   }

   private static CloverPerson spawnTarget(ServerLevel hage, Vec3 pos, float yaw) {
      CloverPerson target = CloverNpcs.spawnPerson(hage, "", pos, yaw, true);
      if (target == null) {
         throw new IllegalStateException("Failed to spawn matrix target");
      } else {
         FighterKits.attach(target, "yuno_ally", 5, null);
         if (target instanceof CloverFighter) {
            target.setBrain(null);
         }

         target.setLook("yuno");
         target.addTag("clover_qa_revchi_boss_chains");
         target.setNoAi(true);
         target.setPersistenceRequired();
         setMaxHealth(target, 500.0);
         face(target, yaw);
         return target;
      }
   }

   private static void setMaxHealth(LivingEntity entity, double max) {
      AttributeInstance attr = entity.getAttribute(Attributes.MAX_HEALTH);
      if (attr != null) {
         attr.setBaseValue(max);
      }

      entity.setHealth((float)max);
   }

   private static void dismissScreens(Minecraft mc) {
      if (mc.gui.screen() instanceof QuestMonthScreen month) {
         month.onClose();
      }

      RoadQuestScenario.closeChapterCards(mc);
   }

   private static void face(LivingEntity entity, float yaw) {
      entity.setYRot(yaw);
      entity.setYBodyRot(yaw);
      entity.setYHeadRot(yaw);
      entity.yRotO = yaw;
      entity.yBodyRotO = yaw;
      entity.yHeadRotO = yaw;
   }

   private record MoveEvent(int atAge, double x, double z, float yaw) {
   }
}
