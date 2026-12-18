package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ai.Action;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class RevchiStoryScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/m7";
   private static final String BOSS = "chain_bandit";
   private static final String BOOK = "hage_three_leaf";
   private static final Gson JSON = new Gson();
   private static final int LIMIT = 1200;
   private final boolean verify;
   private final List<String> modes;
   private ClientAudit.Script audit;
   private volatile RevchiStoryScenario.Trial trial;
   private volatile boolean finished;
   private int lastReply;

   public RevchiStoryScenario(boolean verify) {
      this.verify = verify;
      this.modes = verify ? List.of("active", "idle", "evasive", "edge") : List.of("active", "idle", "evasive");
   }

   public RevchiStoryScenario(String mode) {
      this.verify = true;
      this.modes = List.of(mode);
   }

   @Override
   public String description() {
      return "Revchi at Sister Lily's lane, three traveler behaviors and timed chain contacts";
   }

   @Override
   public long timeoutSeconds() {
      return 1100L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      Class<?> any = ClientAudit.AnyScreen.class;
      s.action("instrument_native_damage", any, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.addListener(this::damage);
         NeoForge.EVENT_BUS.addListener(this::tick);
      });

      for (String mode : this.modes) {
         s.waitFor(mode + "_live_player", any, 0.0F, 40.0F, mc -> {
            if (mc.player == null) {
               return false;
            } else if (mc.player.isDeadOrDying()) {
               mc.player.respawn();
               return false;
            } else {
               RoadQuestScenario.closeChapterCards(mc);
               return mc.getSingleplayerServer() != null;
            }
         });
         s.action(mode + "_canonical_save", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            HageQa.pastChurch(p, 5);
            MinecraftServer server = p.level().getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
            HageQa.hage(p).getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, true, server);
            HageQa.hage(p).getGameRules().set(GameRules.SPAWN_MOBS, false, server);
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
            this.finished = false;
            return null;
         }));
         s.waitFor(
            mode + "_sister_lily_sends_traveler",
            any,
            0.0F,
            100.0F,
            mc -> {
               RoadQuestScenario.closeChapterCards(mc);
               QuestDialoguePayload conversation = QuestClientModel.dialogue();
               if (conversation != null && !conversation.replies().isEmpty() && mc.player.tickCount - this.lastReply >= 10) {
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
                                 .getEntitiesOfClass(
                                    CloverPerson.class, p.getBoundingBox().inflate(50.0), e -> "lily".equals(e.npcId()) && e.broadcastToPlayer(p)
                                 )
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
               } catch (Exception var4x) {
                  throw new IllegalStateException(var4x);
               }
            }
         );
         s.action(mode + "_reach_the_lane", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> QuestQa.goTo(p, "lane")));
         s.waitFor(
            mode + "_own_boss_and_allies",
            any,
            0.0F,
            90.0F,
            mc -> {
               RoadQuestScenario.closeChapterCards(mc);

               try {
                  return HageQa.onServer(
                     mc,
                     p -> {
                        QuestData.Step step = QuestService.currentStep(p, "prelude/m7");
                        if (step != null && step.id.equals("s2")) {
                           Mob boss = Encounters.foes(p).stream().filter(e -> "chain_bandit".equals(Combat.kitOf(e)) && e.isAlive()).findFirst().orElse(null);
                           if (boss == null) {
                              return false;
                           } else {
                              List<Mob> allies = p.level()
                                 .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(40.0),
                                    e -> Set.of("asta_ally", "yuno_ally").contains(String.valueOf(Combat.kitOf(e)))
                                       && p.getUUID().equals(Combat.claimOf(e).owner())
                                 );
                              if (allies.size() != 2) {
                                 return false;
                              } else {
                                 this.trial = new RevchiStoryScenario.Trial(mode, p, boss, allies);
                                 return true;
                              }
                           }
                        } else {
                           return false;
                        }
                     }
                  );
               } catch (Exception var4x) {
                  throw new IllegalStateException(var4x);
               }
            }
         );
         s.waitFor(mode + "_native_fight", any, 0.0F, 100.0F, mc -> this.drive(mc, mode));
         if (this.verify && mode.equals("active")) {
            s.waitFor(
               "active_story_outcome",
               any,
               0.0F,
               95.0F,
               mc -> {
                  RevchiStoryScenario.Trial t = this.trial;
                  if (t == null) {
                     return false;
                  } else {
                     this.fightControls(mc, t, mode);
                     QuestDialoguePayload farewell = QuestClientModel.dialogue();
                     if (farewell != null
                        && farewell.text().contains("m7_after_")
                        && !farewell.replies().isEmpty()
                        && mc.player.tickCount - this.lastReply >= 10) {
                        QuestClientModel.reply(farewell.replies().getFirst().index());
                        this.lastReply = mc.player.tickCount;
                     }

                     try {
                        return HageQa.onServer(
                           mc,
                           p -> {
                              long elapsed = p.level().getGameTime() - t.start;
                              if (t.boss.isAlive() && p.isAlive() && elapsed < 2600L) {
                                 return false;
                              } else {
                                 QuestState.Progress progress = QuestService.state(p).quests.get("prelude/m7");
                                 boolean done = QuestRules.isDone(QuestService.state(p), "prelude/m7");
                                 if (!t.boss.isAlive() && p.isAlive() && !done && elapsed < 2600L) {
                                    return false;
                                 } else {
                                    this.audit
                                       .log(
                                          "REVCHI_OUTCOME "
                                             + JSON.toJson(
                                                Map.of(
                                                   "ticks",
                                                   elapsed,
                                                   "completed",
                                                   done,
                                                   "bossHp",
                                                   t.boss.getHealth(),
                                                   "travelerHp",
                                                   p.getHealth(),
                                                   "step",
                                                   progress.step,
                                                   "relocations",
                                                   t.relocations
                                                )
                                             )
                                       );
                                    return true;
                                 }
                              }
                           }
                        );
                     } catch (Exception var6) {
                        throw new IllegalStateException(var6);
                     }
                  }
               }
            );
         }

         s.action(mode + "_release_inputs", any, 0.0F, (mc, a) -> {
            keys(mc, false, false, false);
            HageQa.onServer(mc, p -> {
               RevchiStoryScenario.Trial ended = this.trial;
               this.trial = null;
               if (ended != null) {
                  ended.cleanup();
               }

               ServerLevel world = p.level().getServer().overworld();
               p.teleportTo(world, 600.5, -60.0, 600.5, Set.of(), 0.0F, 0.0F, true);
               return null;
            });
         });
      }

      s.done(any, 0.5F);
   }

   private boolean drive(Minecraft mc, String mode) {
      RoadQuestScenario.closeChapterCards(mc);
      RevchiStoryScenario.Trial t = this.trial;
      if (!this.finished && t != null) {
         this.fightControls(mc, t, mode);
         return false;
      } else {
         return true;
      }
   }

   private void fightControls(Minecraft mc, RevchiStoryScenario.Trial t, String mode) {
      Entity boss = mc.level.getEntity(t.boss.getId());
      if (boss != null && !mode.equals("idle") && !mc.player.isDeadOrDying()) {
         Vec3 d = boss.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
         mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
         mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
         boolean left = (mc.level.getGameTime() - t.start) / 18L % 2L == 0L;
         boolean fighting = mode.equals("active") || mode.equals("edge");
         keys(mc, d.horizontalDistance() > (fighting ? 3.1 : 6.0), left, !left);
         if (fighting && mc.player.tickCount - t.lastAttempt >= 28 && mc.gui.screen() == null) {
            t.lastAttempt = mc.player.tickCount;
            HageQa.castPage(mc, 0);
         }
      }
   }

   private static void keys(Minecraft mc, boolean up, boolean left, boolean right) {
      mc.options.keyUp.setDown(up);
      mc.options.keyLeft.setDown(left);
      mc.options.keyRight.setDown(right);
   }

   private static List<Double> point(Vec3 p) {
      return List.of(p.x, p.y, p.z);
   }

   private void tick(Post event) {
      RevchiStoryScenario.Trial t = this.trial;
      if (t != null && !this.finished) {
         t.sample();
      } else if (t != null && t.mode.equals("active") && t.owner.level() == t.boss.level() && t.boss.isAlive() && t.owner.isAlive()) {
         int elapsed = (int)(t.owner.level().getGameTime() - t.start);
         t.recordPosition(elapsed);
         t.swingIfCharged(elapsed);
      }
   }

   private void damage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
      RevchiStoryScenario.Trial t = this.trial;
      Entity from = e.getSource().getEntity();
      if (t != null && !this.finished && e.getEntity() == t.owner && !e.getEntity().level().isClientSide()) {
         t.damageInTick = t.damageInTick + e.getHealthDamage();
      }

      if (t != null
         && !this.finished
         && from != null
         && !e.getEntity().level().isClientSide()
         && !(e.getInflictedDamage() <= 0.0F)
         && (from == t.boss || e.getEntity() == t.boss)) {
         CloverCastService.Running cast = CloverCastService.casting(t.boss);
         String move = Combat.resolvingMove();
         t.hits
            .add(
               Map.of(
                  "t",
                  t.owner.level().getGameTime() - t.start,
                  "from",
                  from == t.boss ? "revchi" : t.actors.getOrDefault(from.getUUID(), "other"),
                  "to",
                  e.getEntity() == t.boss ? "revchi" : t.actors.getOrDefault(e.getEntity().getUUID(), "other"),
                  "move",
                  move != null && !move.isEmpty() ? move : e.getSource().type().msgId(),
                  "castStart",
                  cast == null ? -1L : cast.startTick() - t.start,
                  "damage",
                  e.getHealthDamage(),
                  "inflicted",
                  e.getInflictedDamage()
               )
            );
      }
   }

   private final class Trial {
      final String mode;
      final ServerPlayer owner;
      final Mob boss;
      final FakePlayer observer;
      final McBrain brain;
      final Map<UUID, String> actors;
      final Map<String, Integer> targets;
      final Map<String, Integer> casts;
      final Map<String, Integer> options;
      final List<Map<String, Object>> hits;
      final List<Map<String, Object>> fired;
      final List<Map<String, Object>> course;
      final List<Map<String, Object>> relocations;
      final List<Map<String, Object>> targetChanges;
      Map<String, Object> currentCast;
      final List<Integer> gaps;
      final long start;
      final Vec3 site;
      Vec3 lastBoss;
      final RevchiLaneEdgeProbe edge;
      int adjacentUntargetedTicks;
      int longestAdjacentHealGap;
      boolean bossHealedDuringGap;
      float previousBossHp;
      String previousTarget;
      String previousOption;
      long lastCast;
      long lastPlayerCast;
      int switches;
      int losses;
      int pressure;
      int gap;
      int ownerCasts;
      int lineOfSightTicks;
      int sightSamples;
      float hpAtStart;
      float lastHp;
      float damageInTick;
      float healthRemoved;
      float healthRestored;
      volatile int ticks;
      volatile int lastAttempt;

      Trial(String mode, ServerPlayer p, Mob boss, List<Mob> allies) {
         Objects.requireNonNull(RevchiStoryScenario.this);
         super();
         this.actors = new LinkedHashMap<>();
         this.targets = new LinkedHashMap<>();
         this.casts = new LinkedHashMap<>();
         this.options = new LinkedHashMap<>();
         this.hits = new ArrayList<>();
         this.fired = new ArrayList<>();
         this.course = new ArrayList<>();
         this.relocations = new ArrayList<>();
         this.targetChanges = new ArrayList<>();
         this.gaps = new ArrayList<>();
         this.previousTarget = "";
         this.previousOption = "";
         this.lastCast = -1L;
         this.lastPlayerCast = -1L;
         this.lastAttempt = -100;
         this.mode = mode;
         this.owner = p;
         this.boss = boss;
         this.site = SiteGround.place(p.level(), "lane");
         this.lastBoss = boss.position();
         this.previousBossHp = boss.getHealth();
         this.edge = mode.equals("edge") ? new RevchiLaneEdgeProbe(p, boss, this.site) : null;
         this.brain = (McBrain)((CloverFighter)boss).brain();
         this.start = p.level().getGameTime();
         this.lastHp = this.hpAtStart = p.getHealth();
         this.actors.put(p.getUUID(), "traveler");

         for (Mob ally : allies) {
            this.actors.put(ally.getUUID(), Combat.kitOf(ally));
         }

         this.observer = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "LaneBystander"));
         this.observer.setInvulnerable(false);
         this.observer.setGameMode(GameType.SURVIVAL);
         this.observer.connection.markClientLoaded();
         Vec3 near = SiteGround.near(p.level(), boss.position().add(1.8, 0.0, 1.8));
         if (near == null) {
            near = p.position();
         }

         this.observer.snapTo(near.x, near.y, near.z, 0.0F, 0.0F);
         p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.observer)));
         p.level().addNewPlayer(this.observer);
         this.actors.put(this.observer.getUUID(), "bystander");
         boolean stats = Combat.claimOf(boss).level() == 5
            && p.getUUID().equals(Combat.claimOf(boss).owner())
            && boss.getMaxHealth() == 165.0F
            && CloverStats.stats(p).level() == 4
            && CloverPlayerGrimoire.is(p, "hage_three_leaf")
            && p.level().getDifficulty() == Difficulty.NORMAL
            && this.observer.distanceTo(boss) < 6.0F
            && !this.observer.isInvulnerableTo(p.level(), p.damageSources().generic());
         HageQa.result(
            RevchiStoryScenario.this.audit,
            mode + "_story_loadout",
            stats,
            "bossHP="
               + boss.getMaxHealth()
               + " damage="
               + boss.getAttributeValue(Attributes.ATTACK_DAMAGE)
               + " ownerHP="
               + p.getHealth()
               + " ownerMana="
               + CloverMana.current(p)
               + " ownerDamage="
               + p.getAttributeValue(Attributes.ATTACK_DAMAGE)
               + " difficulty="
               + p.level().getDifficulty()
               + " food="
               + p.getFoodData().getFoodLevel()
               + " saturation="
               + p.getFoodData().getSaturationLevel()
               + " absorption="
               + p.getAbsorptionAmount()
               + " effects="
               + p.getActiveEffects()
               + " gear="
               + ((RoadTrinkets.Collection)p.getData(CloverAttachments.ROAD_TRINKETS)).worn()
               + " bystanderDistance="
               + this.observer.distanceTo(boss)
               + " stats="
               + CloverStats.stats(p)
               + " bossClaim="
               + Combat.claimOf(boss)
               + " allies="
               + this.actors.values()
         );
         if (RevchiStoryScenario.this.verify) {
            HageQa.result(
               RevchiStoryScenario.this.audit,
               mode + "_lane_home",
               boss.hasHome() && boss.getHomePosition().equals(BlockPos.containing(this.site)),
               "home=" + boss.getHomePosition() + " lane=" + this.site
            );
         }
      }

      void recordPosition(int elapsed) {
         Vec3 at = this.boss.position();
         if (at.distanceTo(this.lastBoss) > 8.0) {
            this.relocations
               .add(
                  Map.of(
                     "t",
                     elapsed,
                     "from",
                     RevchiStoryScenario.point(this.lastBoss),
                     "to",
                     RevchiStoryScenario.point(at),
                     "owner",
                     RevchiStoryScenario.point(this.owner.position()),
                     "previousSiteDistance",
                     this.lastBoss.distanceTo(this.site),
                     "ownerSiteDistance",
                     this.owner.position().distanceTo(this.site),
                     "hpAfter",
                     this.boss.getHealth()
                  )
               );
         }

         this.lastBoss = at;
         if (elapsed % 20 == 0) {
            this.course
               .add(
                  Map.of(
                     "t",
                     elapsed,
                     "bossSiteDistance",
                     at.distanceTo(this.site),
                     "ownerSiteDistance",
                     this.owner.position().distanceTo(this.site),
                     "separation",
                     this.boss.distanceTo(this.owner),
                     "bossHp",
                     this.boss.getHealth(),
                     "target",
                     String.valueOf(this.brain.kit().targetId())
                  )
               );
         }
      }

      void sample() {
         this.ticks = (int)(this.owner.level().getGameTime() - this.start);
         if (this.edge != null && this.ticks == 80) {
            this.edge.place();
            this.lastBoss = this.boss.position();
            this.previousBossHp = this.boss.getHealth();
         }

         this.recordPosition(this.ticks);
         float afterDamage = Math.max(0.0F, this.lastHp - this.damageInTick);
         this.healthRemoved = this.healthRemoved + (this.lastHp - afterDamage);
         this.healthRestored = this.healthRestored + Math.max(0.0F, this.owner.getHealth() - afterDamage);
         this.lastHp = this.owner.getHealth();
         this.damageInTick = 0.0F;
         if (this.ticks < (this.edge == null ? 1200 : 400) && this.boss.isAlive() && this.owner.isAlive() && this.owner.level() == this.boss.level()) {
            KitBrain.View v = this.brain.kit().view();
            if (this.edge != null) {
               this.edge.observe(this.ticks, v);
            }

            boolean closeAndVisible = this.owner.distanceTo(this.boss) <= 8.0F
               && this.boss.hasLineOfSight(this.owner)
               && this.owner.position().subtract(this.site).horizontalDistance() < 48.0
               && this.boss.position().subtract(this.site).horizontalDistance() < 48.0;
            if (closeAndVisible && !this.owner.getUUID().equals(v.target())) {
               this.adjacentUntargetedTicks++;
               this.bossHealedDuringGap = this.bossHealedDuringGap | this.boss.getHealth() > this.previousBossHp + 0.01F;
               if (this.bossHealedDuringGap) {
                  this.longestAdjacentHealGap = Math.max(this.longestAdjacentHealGap, this.adjacentUntargetedTicks);
               }
            } else {
               this.adjacentUntargetedTicks = 0;
               this.bossHealedDuringGap = false;
            }

            this.previousBossHp = this.boss.getHealth();
            if (this.ticks % 4 == 0) {
               this.sightSamples++;
               if (this.boss.hasLineOfSight(this.owner)) {
                  this.lineOfSightTicks++;
               }
            }

            String target = v.target() == null ? "none" : this.actors.getOrDefault(v.target(), "other");
            this.targets.merge(target, 1, Integer::sum);
            if (!target.equals(this.previousTarget)) {
               this.targetChanges
                  .add(
                     Map.of(
                        "t",
                        this.ticks,
                        "from",
                        this.previousTarget,
                        "to",
                        target,
                        "separation",
                        this.boss.distanceTo(this.owner),
                        "bossSiteDistance",
                        this.boss.position().distanceTo(this.site),
                        "ownerSiteDistance",
                        this.owner.position().distanceTo(this.site),
                        "ownerVisible",
                        this.boss.hasLineOfSight(this.owner)
                     )
                  );
               if (!this.previousTarget.isEmpty() && !this.previousTarget.equals("none")) {
                  if (target.equals("none")) {
                     this.losses++;
                  } else {
                     this.switches++;
                  }
               }

               this.previousTarget = target;
            }

            if (!v.option().equals(this.previousOption) && !v.option().isEmpty()) {
               this.options.merge(v.option(), 1, Integer::sum);
            }

            this.previousOption = v.option();
            boolean pressing = target.equals("traveler")
               && !v.option().isEmpty()
               && !Set.of("size_up", "bind_yuno").contains(v.option())
               && v.phase() != Action.Phase.RECOVERY;
            if (pressing) {
               this.pressure++;
               if (this.gap > 0) {
                  this.gaps.add(this.gap);
               }

               this.gap = 0;
            } else {
               this.gap++;
            }

            CloverCastService.Running cast = CloverCastService.casting(this.boss);
            if (this.currentCast != null && (cast == null || cast.startTick() != this.lastCast)) {
               this.currentCast.put("endedAt", this.ticks);
               this.currentCast = null;
            }

            if (cast != null && cast.startTick() != this.lastCast) {
               this.lastCast = cast.startTick();
               this.casts.merge(cast.moveId(), 1, Integer::sum);
               this.currentCast = new LinkedHashMap<>();
               this.currentCast.put("t", this.lastCast - this.start);
               this.currentCast.put("move", cast.moveId());
               this.currentCast.put("target", target);
               this.currentCast.put("option", v.option());
               this.currentCast.put("scheduledLaunch", cast.launchTick() - this.start);
               this.currentCast.put("scheduledImpact", cast.impactTick() - this.start);
               this.currentCast.put("scheduledEnd", cast.endTick() - this.start);
               this.fired.add(this.currentCast);
            }

            if (this.currentCast != null) {
               this.currentCast.put("lastObserved", this.ticks);
            }

            CloverCastService.Running playerCast = CloverCastService.casting(this.owner);
            if (playerCast != null && playerCast.startTick() != this.lastPlayerCast) {
               this.lastPlayerCast = playerCast.startTick();
               this.ownerCasts++;
            }

            this.swingIfCharged(this.ticks);
         } else {
            if (this.gap > 0) {
               this.gaps.add(this.gap);
            }

            Map<String, Object> report = new LinkedHashMap<>();
            report.put("mode", this.mode);
            report.put("ticks", this.ticks);
            report.put("result", !this.owner.isAlive() ? "traveler_down" : (!this.boss.isAlive() ? "revchi_down" : "time_limit"));
            report.put("travelerHp", this.owner.getHealth());
            report.put("revchiHp", this.boss.getHealth());
            report.put("travelerStartHp", this.hpAtStart);
            report.put("healthDamage", this.healthRemoved);
            report.put("healthRestored", this.healthRestored);
            report.put("finalFood", this.owner.getFoodData().getFoodLevel());
            report.put("targets", this.targets);
            report.put("switches", this.switches);
            report.put("lostSightOrTarget", this.losses);
            report.put("targetChanges", this.targetChanges);
            report.put("ownerVisibleSamples", this.lineOfSightTicks);
            report.put("ownerSightSamples", this.sightSamples);
            report.put("playerPressureTicks", this.pressure);
            report.put("pressureGapTicks", this.gaps);
            report.put("options", this.options);
            report.put("casts", this.casts);
            report.put("castTimeline", this.fired);
            report.put("playerCasts", this.ownerCasts);
            report.put("hits", this.hits);
            report.put("course", this.course);
            report.put("relocations", this.relocations);
            report.put("longestCloseUntargetedGapWithHealingTicks", this.longestAdjacentHealGap);
            if (this.edge != null) {
               report.put("edgeProbe", this.edge.report());
            }

            RevchiStoryScenario.this.audit.log("REVCHI_FIGHT " + RevchiStoryScenario.JSON.toJson(report));
            HageQa.result(
               RevchiStoryScenario.this.audit,
               this.mode + "_measured",
               this.ticks > 10 && !this.options.isEmpty(),
               "ticks=" + this.ticks + " options=" + this.options
            );
            if (RevchiStoryScenario.this.verify) {
               HageQa.result(
                  RevchiStoryScenario.this.audit,
                  this.mode + "_bystander_safe",
                  !this.targets.containsKey("bystander") && this.hits.stream().noneMatch(h -> h.get("to").equals("bystander")),
                  "targets=" + this.targets
               );
            }

            if (RevchiStoryScenario.this.verify && (this.mode.equals("active") || this.edge != null)) {
               HageQa.result(
                  RevchiStoryScenario.this.audit,
                  this.mode + "_no_idle_heal_in_combat",
                  this.longestAdjacentHealGap <= 100,
                  "longest initially contested gap with healing=" + this.longestAdjacentHealGap
               );
            }

            if (this.edge != null) {
               HageQa.result(
                  RevchiStoryScenario.this.audit,
                  "edge_reengages_within_lane",
                  this.edge.passed() && this.relocations.isEmpty(),
                  "probe=" + this.edge.report() + " relocations=" + this.relocations
               );
            }

            RevchiStoryScenario.this.finished = true;
         }
      }

      void swingIfCharged(int elapsed) {
         if ((this.mode.equals("active") || this.edge != null)
            && elapsed % 20 == 0
            && this.owner.distanceTo(this.boss) < 3.1
            && this.owner.hasLineOfSight(this.boss)
            && this.owner.getAttackStrengthScale(0.0F) >= 0.9F) {
            this.owner.attack(this.boss);
            this.owner.swing(InteractionHand.MAIN_HAND);
         }
      }

      void cleanup() {
         this.observer.level().removePlayerImmediately(this.observer, RemovalReason.UNLOADED_WITH_PLAYER);
         this.owner.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.observer.getUUID())));
      }
   }
}
