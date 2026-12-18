package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.magic.ClientYunoSound;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.vfx.CloverYunoCrescentSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.SpellCancel;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.Action;
import com.blockclover.combat.ai.FootworkRules;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.combat.telemetry.CombatTelemetry;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class SoulslikeCombatScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int SITE = 1240;
   private Vec3 arenaOrigin = Vec3.ZERO;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private Path previousCombatLog;
   private Mob liveMob;
   private Mob sparAsta;
   private Vec3 lastMobPos;
   private long lastSampledTick = -1L;
   private long lastCastStartTick = -1L;
   private int ticksRun;
   private int activeMoveTicks;
   private int curPostCastStill;
   private int maxPostCastStill;
   private int sinceCastEnded = 999;
   private boolean wasCastBusy;
   private int castsSeen;
   private double maxGaleFanDist;
   private int movingFrames;
   private int legsMovingFrames;
   private Vec3 pursuitStartPos = Vec3.ZERO;
   private int razorbackAttacks;
   private double razorbackMaxHit;
   private String lastOptionSeen = "";
   private long kiteStartTick;
   private double astaKiteHitSec = -1.0;
   private float lastPlayerHp;
   private int lookoutAttacks;
   private boolean lookoutPushReacted;
   private boolean lookoutStaggered;
   private long lastLookoutStrikeTick = -100L;
   private final List<Float> astaTellYaws = new ArrayList<>();
   private final List<Float> astaTargetBearings = new ArrayList<>();
   private long lastAstaTellTick = -1L;
   private int astaCirclePhase;
   private float hpBeforeSword;
   private boolean swordHitConfirmed;
   private int castAttempts;
   private long nextCastTick;
   private static volatile Mob watchedCancelMob;
   private static volatile UUID watchedCancelCaster;
   private static final AtomicInteger SPELLS_CANCELLED = new AtomicInteger();
   private static volatile boolean captureSparHandoff;
   private static final AtomicBoolean SPAR_HANDED_OFF = new AtomicBoolean();
   private static volatile Mob handedOffRival;
   private static final AtomicInteger HOOK_SPAWNS = new AtomicInteger();
   private static final AtomicInteger HOOK_ENGAGES = new AtomicInteger();
   private static final AtomicInteger HOOK_DISENGAGES = new AtomicInteger();
   private static boolean hooksRegistered;
   private int w4Ticks;
   private int w4HitsOnMoving;
   private int w4EnemyActions;
   private int w4PauseCur;
   private boolean w4HadAction;
   private final List<Integer> w4Pauses = new ArrayList<>();
   private String w4LastOpt = "";
   private float w4LastHp;
   private long w4LastTick = -1L;
   private boolean w4CapturedBolt;
   private double w4Angle;
   private int w5BoltTells;
   private int w5BoltsCast;
   private int w5HitsDodging;
   private int w5HitsStanding;
   private long w5LastTellTick = -1L;
   private long w5LastCastTick = -1L;
   private int w5ConsecPush;
   private int w5MaxConsecPush;
   private int w5Disengages;
   private int w5MeleeReacts;
   private final List<String> w5SeenOpts = new ArrayList<>();
   private List<Mob> w6Group = new ArrayList<>();
   private double w6InitialSpread;
   private double w6MaxSpreadDeg;
   private int w6OverlapTicks;
   private int w6LongRangeCasts;
   private int w6HitsOnKiter;
   private final int[] w6Actions = new int[2];
   private final String[] w6LastOpt = new String[]{"", ""};
   private final long[] w6LastCastStart = new long[]{-1L, -1L};
   private CameraType w6SavedCamera = CameraType.FIRST_PERSON;
   private static final Map<Integer, String> TRACED_KITS = new ConcurrentHashMap<>();
   private final Queue<FighterPoses.TraceSample> poseSamples = new ConcurrentLinkedQueue<>();
   private int yunoCrescentCasts;
   private int yunoOtherCasts;
   private int yunoCrescentLineTells;
   private int yunoCrescentHitsDodging;
   private int yunoCrescentHitsStanding;
   private int yunoCrescentVfxShots;
   private int yunoCrescentVfxCuts;
   private int yunoCrescentSounds;
   private long yunoLastCrescentStart = -1L;
   private long yunoLastOtherStart = -1L;
   private long yunoLastTellStart = -1L;
   private boolean yunoDodgePhaseDone;
   private Vec3 yunoDodgeDir;
   private long yunoDodgeForCast = -1L;
   private final Map<SoundSource, Double> yunoSavedVolumes = new EnumMap<>(SoundSource.class);

   @Override
   public String description() {
      return "Verify Camp Ember/Gust caster flow & range, Asta tracking/sword contact/anti-magic cuts, west fence wolf pair, and Progression hooks";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   private static void ensureHooks() {
      if (!hooksRegistered) {
         hooksRegistered = true;
         SpellCancel.onCancelled((level, caster, holder, moveId, at) -> {
            if (holder == watchedCancelMob && caster.getUUID().equals(watchedCancelCaster)) {
               SPELLS_CANCELLED.incrementAndGet();
            }
         });
         FighterEvents.onSparSettled((player, rival, npc, questId, stepId, playerWon) -> {
            if (captureSparHandoff && "asta".equals(npc)) {
               SPAR_HANDED_OFF.set(true);
               handedOffRival = rival;
               return true;
            } else {
               return false;
            }
         });
         FighterEvents.onSpawned((level, fighter, owner, kit, lv) -> {
            HOOK_SPAWNS.incrementAndGet();
            if (fighter != null && kit != null && !kit.isEmpty()) {
               TRACED_KITS.put(fighter.getId(), kit);
            }
         });
         FighterEvents.onEngaged((level, fighter, target, kit) -> HOOK_ENGAGES.incrementAndGet());
         FighterEvents.onDisengaged((level, fighter, kit) -> HOOK_DISENGAGES.incrementAndGet());
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      ensureHooks();
      s.waitFor("world_loaded", ANY, 0.0F, 60.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.command("flat_arena", ANY, 0.0F, "execute in minecraft:overworld run tp @a 1240.5 -60 1240.5");
      s.action("normal_diff", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, player -> {
         MinecraftServer server = player.level().getServer();
         this.savedDifficulty = server.getWorldData().getDifficulty();
         server.setDifficulty(Difficulty.NORMAL, true);
         return null;
      }));
      s.command("daylight", ANY, 0.0F, "time set noon");
      s.command("unfreeze", ANY, 0.0F, "tick unfreeze");
      s.waitFor("in_overworld", ANY, 0.2F, 40.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().contains("GrimoireRoll")) {
            mc.gui.setScreen(null);
         }

         return mc.gui.screen() == null && mc.level != null && mc.level.dimension() == Level.OVERWORLD && mc.level.isLoaded(new BlockPos(1240, -60, 1250));
      });
      s.waitFor("clear_unlock_moment", ANY, 0.1F, 25.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      s.action(
         "prepare_player_and_hooks",
         ANY,
         0.1F,
         (mc, log) -> {
            this.poseSamples.clear();
            TRACED_KITS.clear();
            FighterPoses.setTraceListener(this.poseSamples::add);
            HageQa.onServer(
               mc,
               player -> {
                  player.setGameMode(GameType.SURVIVAL);
                  player.getAbilities().flying = false;
                  player.onUpdateAbilities();
                  player.setInvulnerable(false);
                  player.removeAllEffects();
                  int y = player.level().getChunk(77, 77).getHeight(Types.MOTION_BLOCKING, 1240, 1240) + 1;
                  this.arenaOrigin = new Vec3(1240.5, y, 1240.5);
                  player.teleportTo(player.level(), this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
                  player.setHealth(player.getMaxHealth());
                  player.getFoodData().setFoodLevel(20);
                  CloverMana.fill(player);
                  int s0 = HOOK_SPAWNS.get();
                  int e0 = HOOK_ENGAGES.get();
                  int d0 = HOOK_DISENGAGES.get();
                  Mob probe = FighterKits.spawnEncounter(
                     player.level(),
                     "wolf",
                     6,
                     this.arenaOrigin.add(0.0, 0.0, 8.0),
                     180.0F,
                     player.getUUID(),
                     "",
                     Component.literal("QA Probe Wolf"),
                     true,
                     player
                  );
                  boolean engagedNow = probe != null && FighterKits.isEngaged(probe) && player.getUUID().equals(FighterKits.targetId(probe));
                  if (probe instanceof CloverFighter cf && cf.brain() != null) {
                     cf.brain().stop();
                  }

                  if (probe != null) {
                     probe.discard();
                  }

                  HageQa.result(
                     log,
                     "random_encounter_hooks",
                     HOOK_SPAWNS.get() > s0 && HOOK_ENGAGES.get() > e0 && HOOK_DISENGAGES.get() > d0 && engagedNow,
                     "spawn="
                        + (HOOK_SPAWNS.get() - s0)
                        + " engage="
                        + (HOOK_ENGAGES.get() - e0)
                        + " disengage="
                        + (HOOK_DISENGAGES.get() - d0)
                        + " engaged="
                        + engagedNow
                  );
                  this.resetMetrics();
                  this.pursuitStartPos = this.arenaOrigin.add(0.0, 0.0, 10.0);
                  this.liveMob = FighterKits.spawnEncounter(
                     player.level(),
                     "bandit",
                     7,
                     this.pursuitStartPos,
                     180.0F,
                     player.getUUID(),
                     "dynamic_qa_looters",
                     Component.literal("QA Looter"),
                     true,
                     player,
                     64.0
                  );
                  Vec3 farSpot = this.arenaOrigin.add(0.0, 0.0, -35.0);
                  player.teleportTo(player.level(), farSpot.x, farSpot.y, farSpot.z, Set.of(), 0.0F, 0.0F, true);
                  return null;
               }
            );
         }
      );
      s.waitFor("measure_random_encounter_pursuit", ANY, 0.0F, 6.0F, mc -> serverBool(mc, player -> {
         if (this.liveMob != null && this.liveMob.isAlive()) {
            long now = this.liveMob.level().getGameTime();
            if (now == this.lastSampledTick) {
               return false;
            } else {
               this.lastSampledTick = now;
               this.ticksRun++;
               return this.ticksRun >= 60;
            }
         } else {
            return true;
         }
      }));
      s.action(
         "verify_random_encounter_pursuit",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               double chased = this.liveMob == null ? 0.0 : this.pursuitStartPos.z - this.liveMob.getZ();
               boolean ok = this.liveMob != null && FighterKits.isPursuing(this.liveMob) && FighterKits.isEngaged(this.liveMob) && chased >= 5.0;
               HageQa.result(
                  log,
                  "random_encounter_pursuit_chase",
                  ok,
                  "pursuing="
                     + (this.liveMob != null && FighterKits.isPursuing(this.liveMob))
                     + " engaged="
                     + (this.liveMob != null && FighterKits.isEngaged(this.liveMob))
                     + " chasedBlocks="
                     + String.format("%.2f", chased)
               );
               this.cleanupMob();
               player.teleportTo(player.level(), this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               return null;
            }
         )
      );
      s.action(
         "spawn_ember_caster",
         ANY,
         0.4F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.resetMetrics();
               this.liveMob = FighterKits.spawnEncounter(
                  player.level(),
                  "hage_camp_ember",
                  5,
                  this.arenaOrigin.add(0.0, 0.0, 6.5),
                  180.0F,
                  player.getUUID(),
                  "",
                  Component.translatable("blockclover.prelude.enemy.hage_camp_ember"),
                  true,
                  player
               );
               HageQa.result(
                  log,
                  "ember_caster_hp_buffed",
                  this.liveMob != null && Math.abs(this.liveMob.getMaxHealth() - 115.0) < 0.1,
                  "hp=" + (this.liveMob == null ? 0.0F : this.liveMob.getMaxHealth())
               );
               player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               return null;
            }
         )
      );
      s.waitFor("measure_ember_caster_flow", ANY, 0.0F, 16.0F, mc -> {
         this.sampleClientLegs(mc, this.liveMob);
         return serverBool(mc, player -> {
            if (this.liveMob != null && this.liveMob.isAlive()) {
               player.setHealth(player.getMaxHealth());
               this.sampleCaster(player, this.liveMob, "mage_ember_bolt");
               return this.ticksRun >= 150 && this.castsSeen >= 2 && this.activeMoveTicks >= 20 || this.ticksRun >= 220;
            } else {
               return true;
            }
         });
      });
      s.capture("soulslike_ember_caster", ANY, 0.1F);
      s.action(
         "verify_ember_caster_flow",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               HageQa.result(
                  log,
                  "ember_caster_no_post_cast_freeze",
                  this.castsSeen >= 2 && this.maxPostCastStill <= 18 && this.activeMoveTicks >= 20,
                  "casts=" + this.castsSeen + " maxPostCastStill=" + this.maxPostCastStill + "t activeMoveTicks=" + this.activeMoveTicks + "/" + this.ticksRun
               );
               double legRatio = this.movingFrames == 0 ? 0.0 : (double)this.legsMovingFrames / this.movingFrames;
               HageQa.result(
                  log,
                  "ember_caster_legs_move_when_walking",
                  this.movingFrames >= 10 && legRatio >= 0.8,
                  "legsMoving=" + this.legsMovingFrames + "/" + this.movingFrames + " (" + String.format("%.0f%%", legRatio * 100.0) + ")"
               );
               this.cleanupMob();
               return null;
            }
         )
      );
      s.action(
         "spawn_razorback",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.resetMetrics();
               this.razorbackAttacks = 0;
               this.razorbackMaxHit = 0.0;
               this.lastOptionSeen = "";
               player.teleportTo(player.level(), this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               player.setHealth(player.getMaxHealth());
               this.lastPlayerHp = player.getHealth();
               this.liveMob = FighterKits.spawnEncounter(
                  player.level(),
                  "hage_rush_matriarch",
                  8,
                  this.arenaOrigin.add(0.0, 0.0, 7.5),
                  180.0F,
                  player.getUUID(),
                  "",
                  Component.translatable("blockclover.prelude.enemy.hage_rush_matriarch"),
                  true,
                  player
               );
               HageQa.result(
                  log,
                  "razorback_hp_buffed",
                  this.liveMob != null && Math.abs(this.liveMob.getMaxHealth() - 185.0) < 0.1,
                  "hp=" + (this.liveMob == null ? 0.0F : this.liveMob.getMaxHealth())
               );
               player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               return null;
            }
         )
      );
      s.waitFor(
         "measure_razorback_pressure",
         ANY,
         0.0F,
         10.0F,
         mc -> serverBool(
            mc,
            player -> {
               if (this.liveMob != null && this.liveMob.isAlive()) {
                  long now = this.liveMob.level().getGameTime();
                  if (now == this.lastSampledTick) {
                     return false;
                  } else {
                     this.lastSampledTick = now;
                     this.ticksRun++;
                     float hp = player.getHealth();
                     if (hp < this.lastPlayerHp - 0.1F) {
                        this.razorbackMaxHit = Math.max(this.razorbackMaxHit, (double)(this.lastPlayerHp - hp));
                        player.setHealth(player.getMaxHealth());
                     }

                     this.lastPlayerHp = player.getHealth();
                     String opt = this.liveMob instanceof CloverFighter cf && cf.brain() instanceof McBrain b ? b.kit().option() : "";
                     if (!opt.isEmpty()
                        && !opt.equals(this.lastOptionSeen)
                        && (
                           "charge".equals(opt)
                              || "charge_second".equals(opt)
                              || "gore".equals(opt)
                              || "gore_end".equals(opt)
                              || "stomp".equals(opt)
                              || "lunge".equals(opt)
                        )) {
                        this.razorbackAttacks++;
                     }

                     this.lastOptionSeen = opt;
                     return this.ticksRun >= 130 && this.razorbackAttacks >= 2 && this.razorbackMaxHit >= 6.0;
                  }
               } else {
                  return true;
               }
            }
         )
      );
      s.capture("soulslike_razorback", ANY, 0.1F);
      s.action(
         "verify_razorback_pressure",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               HageQa.result(
                  log,
                  "razorback_fights_like_apex_boar",
                  this.razorbackAttacks >= 2 && this.razorbackMaxHit >= 6.0,
                  "attacks=" + this.razorbackAttacks + " maxHit=" + String.format("%.2f", this.razorbackMaxHit) + " ticks=" + this.ticksRun
               );
               this.cleanupMob();
               return null;
            }
         )
      );
      s.action(
         "spawn_tower_lookout",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.resetMetrics();
               this.lookoutAttacks = 0;
               this.lookoutPushReacted = false;
               this.lookoutStaggered = false;
               this.lastOptionSeen = "";
               this.lastLookoutStrikeTick = -100L;
               player.teleportTo(player.level(), this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               player.setHealth(player.getMaxHealth());
               this.liveMob = FighterKits.spawnEncounter(
                  player.level(),
                  "road_bandit",
                  7,
                  this.arenaOrigin.add(0.0, 0.0, 5.5),
                  180.0F,
                  player.getUUID(),
                  "caster",
                  Component.translatable("blockclover.prelude.q.jun_tower_road.lookout_name"),
                  true,
                  player
               );
               HageQa.result(
                  log,
                  "tower_lookout_hp_buffed",
                  this.liveMob != null && Math.abs(this.liveMob.getMaxHealth() - 95.0) < 0.1,
                  "hp=" + (this.liveMob == null ? 0.0F : this.liveMob.getMaxHealth())
               );
               player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               return null;
            }
         )
      );
      s.waitFor(
         "measure_tower_lookout_push_and_stagger",
         ANY,
         0.0F,
         16.0F,
         mc -> {
            this.sampleClientLegs(mc, this.liveMob);
            return serverBool(
               mc,
               player -> {
                  if (this.liveMob != null && this.liveMob.isAlive()) {
                     long now = this.liveMob.level().getGameTime();
                     if (now == this.lastSampledTick) {
                        return false;
                     } else {
                        this.lastSampledTick = now;
                        this.ticksRun++;
                        player.setHealth(player.getMaxHealth());
                        player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
                        String opt = this.liveMob instanceof CloverFighter cf && cf.brain() instanceof McBrain b ? b.kit().option() : "";
                        if (!opt.isEmpty() && !opt.equals(this.lastOptionSeen)) {
                           if ("bolt".equals(opt)
                              || "jab".equals(opt)
                              || "string".equals(opt)
                              || "kick".equals(opt)
                              || "shove_kick".equals(opt)
                              || "lunge".equals(opt)
                              || "counter".equals(opt)
                              || "rush_hit".equals(opt)) {
                              this.lookoutAttacks++;
                           }

                           if ("shove_kick".equals(opt) || "hop_back".equals(opt) || "guard".equals(opt) || "kick".equals(opt) || "dodge".equals(opt)) {
                              this.lookoutPushReacted = true;
                           }
                        }

                        this.lastOptionSeen = opt;
                        if (HitStun.staggered(this.liveMob)) {
                           this.lookoutStaggered = true;
                        }

                        if ((this.ticksRun >= 75 || this.lookoutAttacks >= 2) && this.ticksRun >= 45 && this.liveMob.getHealth() > 20.0F) {
                           Vec3 toward = FootworkRules.flat(this.liveMob.position().subtract(player.position()));
                           double d = this.liveMob.position().subtract(player.position()).horizontalDistance();
                           if (d > 2.0) {
                              Vec3 step = player.position().add(toward.scale(0.28));
                              player.teleportTo(player.level(), step.x, step.y, step.z, Set.of(), player.getYRot(), player.getXRot(), true);
                           } else if (now - this.lastLookoutStrikeTick >= 8L) {
                              this.lastLookoutStrikeTick = now;
                              Combat.strike(player, this.liveMob, Strike.hand(4.0, 6, 0.35));
                           }
                        }

                        return this.ticksRun >= 150 && this.lookoutAttacks >= 2 && this.lookoutPushReacted && this.lookoutStaggered;
                     }
                  } else {
                     return true;
                  }
               }
            );
         }
      );
      s.capture("soulslike_tower_lookout", ANY, 0.1F);
      s.action(
         "verify_tower_lookout",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               HageQa.result(
                  log,
                  "tower_lookout_dynamic_and_staggers_on_push",
                  this.lookoutAttacks >= 2 && this.lookoutPushReacted && this.lookoutStaggered && this.legsMovingFrames > 0,
                  "attacks="
                     + this.lookoutAttacks
                     + " pushReact="
                     + this.lookoutPushReacted
                     + " staggered="
                     + this.lookoutStaggered
                     + " legsMoving="
                     + this.legsMovingFrames
                     + "/"
                     + this.movingFrames
               );
               this.cleanupMob();
               return null;
            }
         )
      );
      s.action(
         "spawn_gust_caster",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.resetMetrics();
               player.teleportTo(player.level(), this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               this.liveMob = FighterKits.spawnEncounter(
                  player.level(),
                  "hage_camp_gale",
                  5,
                  this.arenaOrigin.add(0.0, 0.0, 11.5),
                  180.0F,
                  player.getUUID(),
                  "",
                  Component.translatable("blockclover.prelude.enemy.hage_camp_gale"),
                  true,
                  player
               );
               HageQa.result(
                  log,
                  "gust_caster_hp_buffed",
                  this.liveMob != null && Math.abs(this.liveMob.getMaxHealth() - 135.0) < 0.1,
                  "hp=" + (this.liveMob == null ? 0.0F : this.liveMob.getMaxHealth())
               );
               player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               return null;
            }
         )
      );
      s.waitFor("measure_gust_caster_closing", ANY, 0.0F, 12.0F, mc -> serverBool(mc, player -> {
         if (this.liveMob != null && this.liveMob.isAlive()) {
            player.setHealth(player.getMaxHealth());
            this.sampleCaster(player, this.liveMob, "mage_gale_fan");
            return this.ticksRun >= 140 && this.castsSeen >= 1;
         } else {
            return true;
         }
      }));
      s.capture("soulslike_gust_caster", ANY, 0.1F);
      s.action(
         "verify_gust_caster_closing",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               HageQa.result(
                  log,
                  "gust_caster_closes_before_casting",
                  this.castsSeen >= 1 && this.maxGaleFanDist > 0.0 && this.maxGaleFanDist <= 7.6 && this.maxPostCastStill <= 18,
                  "casts="
                     + this.castsSeen
                     + " maxGaleFanDist="
                     + String.format("%.2f", this.maxGaleFanDist)
                     + " maxPostCastStill="
                     + this.maxPostCastStill
                     + "t"
               );
               this.cleanupMob();
               return null;
            }
         )
      );
      s.action(
         "spawn_asta_kite_test",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.resetMetrics();
               this.astaKiteHitSec = -1.0;
               player.teleportTo(player.level(), this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               player.setHealth(player.getMaxHealth());
               this.lastPlayerHp = player.getHealth();
               this.liveMob = FighterKits.spawnEncounter(
                  player.level(),
                  "hage_may_asta",
                  5,
                  this.arenaOrigin.add(0.0, 0.0, 5.5),
                  180.0F,
                  player.getUUID(),
                  "",
                  Component.translatable("blockclover.prelude.npc.asta"),
                  true,
                  player
               );
               this.kiteStartTick = player.level().getGameTime();
               player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               return null;
            }
         )
      );
      s.waitFor("measure_asta_catches_kiter", ANY, 0.0F, 15.0F, mc -> serverBool(mc, player -> {
         if (this.liveMob != null && this.liveMob.isAlive()) {
            long now = this.liveMob.level().getGameTime();
            if (now == this.lastSampledTick) {
               return false;
            } else {
               this.lastSampledTick = now;
               if (player.getHealth() < this.lastPlayerHp - 0.1F) {
                  this.astaKiteHitSec = (now - this.kiteStartTick) / 20.0;
                  return true;
               } else {
                  Vec3 away = FootworkRules.flat(player.position().subtract(this.liveMob.position()));
                  Vec3 side = new Vec3(-away.z, 0.0, away.x);
                  Vec3 step = away.scale(0.8).add(side.scale(0.6)).normalize().scale(0.21000000000000002);
                  Vec3 next = player.position().add(step);
                  player.teleportTo(player.level(), next.x, next.y, next.z, Set.of(), player.getYRot(), player.getXRot(), true);
                  player.setDeltaMovement(step);
                  player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
                  return false;
               }
            }
         } else {
            return true;
         }
      }));
      s.action(
         "verify_asta_anti_kite_and_start_tracking",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               HageQa.result(
                  log,
                  "asta_catches_kiting_player",
                  this.astaKiteHitSec >= 0.0 && this.astaKiteHitSec <= 8.0,
                  "timeToHitWhileKiting=" + (this.astaKiteHitSec < 0.0 ? "NEVER" : String.format("%.2fs", this.astaKiteHitSec))
               );
               this.cleanupMob();
               this.resetMetrics();
               this.astaTellYaws.clear();
               this.astaTargetBearings.clear();
               this.lastAstaTellTick = -1L;
               this.astaCirclePhase = 0;
               player.teleportTo(player.level(), this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               player.setHealth(player.getMaxHealth());
               this.liveMob = FighterKits.spawnEncounter(
                  player.level(),
                  "hage_may_asta",
                  5,
                  this.arenaOrigin.add(0.0, 0.0, 2.2),
                  180.0F,
                  player.getUUID(),
                  "",
                  Component.translatable("blockclover.prelude.npc.asta"),
                  false,
                  player
               );
               player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               return null;
            }
         )
      );
      s.waitFor("measure_asta_combo_tracking", ANY, 0.0F, 14.0F, mc -> serverBool(mc, player -> {
         if (this.liveMob != null && this.liveMob.isAlive()) {
            player.setHealth(player.getMaxHealth());
            TellPayload tell = Tells.active(this.liveMob);
            if (tell != null && tell.startTick() != this.lastAstaTellTick && tell.shape().kind().name().equals("CONE")) {
               this.lastAstaTellTick = tell.startTick();
               float bearing = FootworkRules.yaw(this.liveMob.position(), player.position());
               this.astaTellYaws.add(tell.shape().yaw());
               this.astaTargetBearings.add(bearing);
               this.astaCirclePhase++;
               if (this.astaCirclePhase == 1) {
                  Vec3 side = this.liveMob.position().add(2.2, 0.0, 0.0);
                  player.teleportTo(player.level(), side.x, side.y, side.z, Set.of(), 90.0F, 0.0F, true);
               } else if (this.astaCirclePhase == 2) {
                  Vec3 back = this.liveMob.position().add(1.6, 0.0, 1.6);
                  player.teleportTo(player.level(), back.x, back.y, back.z, Set.of(), 135.0F, 0.0F, true);
               }
            }

            return this.astaTellYaws.size() >= 3;
         } else {
            return true;
         }
      }));
      s.capture("soulslike_asta_spar", ANY, 0.1F);
      s.action(
         "verify_asta_tracking_and_contact_setup",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               boolean pivoted = false;
               double delta12 = 0.0;
               double err2 = 999.0;
               if (this.astaTellYaws.size() >= 3) {
                  delta12 = Math.abs(Mth.wrapDegrees(this.astaTellYaws.get(1) - this.astaTellYaws.get(0)));
                  err2 = Math.abs(Mth.wrapDegrees(this.astaTellYaws.get(1) - this.astaTargetBearings.get(1)));
                  pivoted = delta12 >= 25.0 && err2 <= 50.0;
               }

               HageQa.result(
                  log,
                  "asta_tracks_between_swings",
                  pivoted,
                  "yaws="
                     + this.astaTellYaws
                     + " bearings="
                     + this.astaTargetBearings
                     + " delta12="
                     + String.format("%.1f", delta12)
                     + " err2="
                     + String.format("%.1f", err2)
               );
               Vec3 front = this.liveMob.position().add(FootworkRules.direction(this.liveMob.getYRot() + 25.0F).scale(2.1));
               player.teleportTo(player.level(), front.x, front.y, front.z, Set.of(), 0.0F, 0.0F, true);
               player.setHealth(player.getMaxHealth());
               this.hpBeforeSword = player.getHealth();
               this.swordHitConfirmed = false;
               return null;
            }
         )
      );
      s.waitFor("verify_asta_sword_contact", ANY, 0.0F, 8.0F, mc -> serverBool(mc, player -> {
         if (player.getHealth() < this.hpBeforeSword) {
            this.swordHitConfirmed = true;
            return true;
         } else {
            return false;
         }
      }));
      s.action("setup_asta_antimagic_cut_test", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         HageQa.result(log, "asta_sword_contact_lands", this.swordHitConfirmed, "hpBefore=" + this.hpBeforeSword + " hpAfter=" + player.getHealth());
         player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(UiPortScenario.grimoire("hage_three_leaf")));
         CloverMana.fill(player);
         player.setHealth(player.getMaxHealth());
         Vec3 castSpot = this.liveMob.position().add(0.0, 0.0, -6.0);
         player.teleportTo(player.level(), castSpot.x, castSpot.y, castSpot.z, Set.of(), 0.0F, 0.0F, true);
         player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
         SPELLS_CANCELLED.set(0);
         watchedCancelMob = this.liveMob;
         watchedCancelCaster = player.getUUID();
         this.castAttempts = 0;
         this.nextCastTick = player.level().getGameTime() + 5L;
         return null;
      }));
      s.waitFor("asta_cuts_player_spell", ANY, 0.0F, 14.0F, mc -> serverBool(mc, player -> {
         if (SPELLS_CANCELLED.get() > 0) {
            return true;
         } else if (this.liveMob != null && this.liveMob.isAlive()) {
            long now = player.level().getGameTime();
            player.setHealth(player.getMaxHealth());
            CloverMana.fill(player);
            Vec3 castSpot = this.liveMob.position().add(0.0, 0.0, -6.0);
            if (player.position().distanceTo(this.liveMob.position()) < 4.5 || player.position().distanceTo(this.liveMob.position()) > 8.5) {
               player.teleportTo(player.level(), castSpot.x, castSpot.y, castSpot.z, Set.of(), 0.0F, 0.0F, true);
            }

            player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
            if (now >= this.nextCastTick && this.castAttempts < 6 && CloverPages.cast(player, 0)) {
               this.castAttempts++;
               this.nextCastTick = now + 40L;
            }

            return this.castAttempts >= 6 && now >= this.nextCastTick;
         } else {
            return true;
         }
      }));
      s.action(
         "verify_asta_antimagic_cut",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               HageQa.result(
                  log, "asta_cuts_spells_with_antimagic", SPELLS_CANCELLED.get() >= 1, "cancelled=" + SPELLS_CANCELLED.get() + " casts=" + this.castAttempts
               );
               watchedCancelMob = null;
               watchedCancelCaster = null;
               this.cleanupMob();
               return null;
            }
         )
      );
      s.action("setup_hage_west_wolves", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, player -> {
         QuestQa.reset(player);
         QuestQa.month(player, "may");
         QuestQa.complete(player, "prelude/may_mark");
         QuestQa.start(player, "prelude/may_west_fence");
         QuestQa.step(player, "prelude/may_west_fence");
         QuestQa.goTo(player, "farmstead");
         return null;
      }));
      s.waitFor(
         "west_fence_both_wolves_spawn_together",
         ANY,
         0.1F,
         12.0F,
         mc -> serverBool(mc, player -> Encounters.foes(player).stream().filter(m -> m instanceof CloverBeast && m.isAlive()).count() >= 2L)
      );
      s.action("frame_west_wolves", ANY, 1.2F, (mc, log) -> HageQa.onServer(mc, player -> {
         List<Mob> wolves = Encounters.foes(player).stream().filter(m -> m instanceof CloverBeast && m.isAlive()).toList();
         if (!wolves.isEmpty()) {
            player.lookAt(Anchor.EYES, wolves.getFirst().getEyePosition());
         }

         return null;
      }));
      s.capture("soulslike_west_wolves", ANY, 0.3F);
      s.action(
         "verify_west_wolves_and_spar_handoff",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               List<Mob> wolves = Encounters.foes(player).stream().filter(m -> m instanceof CloverBeast && m.isAlive()).toList();
               HageQa.result(
                  log,
                  "west_fence_both_wolves_spawn_simultaneously",
                  wolves.size() == 2,
                  "aliveWolves=" + wolves.size() + " kits=" + wolves.stream().map(Combat::kitOf).toList()
               );
               SPAR_HANDED_OFF.set(false);
               handedOffRival = null;
               this.sparAsta = null;
               captureSparHandoff = true;
               QuestQa.start(player, "prelude/may_first_to_yield");
               QuestQa.step(player, "prelude/may_first_to_yield");
               ServerLevel hage = HageQa.hage(player);
               Vec3 raw = SiteGround.anchor("square", "player");
               hage.getChunkAt(BlockPos.containing(raw));
               Vec3 at = SiteGround.near(hage, raw, 4);
               Vec3 land = at != null ? at : raw;
               player.teleportTo(hage, land.x, land.y, land.z, Set.of(), 0.0F, 0.0F, true);
               return null;
            }
         )
      );
      s.waitFor("wait_for_spar_asta", ANY, 0.1F, 12.0F, mc -> serverBool(mc, player -> HageFieldEncounters.activeFoe(player, "footwork") != null));
      s.action("knockdown_spar_asta", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, player -> {
         this.sparAsta = HageFieldEncounters.activeFoe(player, "footwork");
         if (this.sparAsta != null) {
            Combat.strike(player, this.sparAsta, Strike.hand(500.0, 0, 0.0));
         }

         return null;
      }));
      s.waitFor("wait_spar_settled_handoff", ANY, 0.05F, 8.0F, mc -> SPAR_HANDED_OFF.get());
      s.action(
         "verify_spar_settled_hook_keeps_entity_alive",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               boolean ok = SPAR_HANDED_OFF.get()
                  && handedOffRival == this.sparAsta
                  && this.sparAsta != null
                  && !this.sparAsta.isRemoved()
                  && this.sparAsta.isAlive();
               HageQa.result(
                  log,
                  "asta_spar_settled_handoff_hook",
                  ok,
                  "handedOff="
                     + SPAR_HANDED_OFF.get()
                     + " alive="
                     + (this.sparAsta != null && this.sparAsta.isAlive())
                     + " removed="
                     + (this.sparAsta != null && this.sparAsta.isRemoved())
               );
               captureSparHandoff = false;
               if (handedOffRival != null && !handedOffRival.isRemoved()) {
                  handedOffRival.discard();
               }

               handedOffRival = null;
               this.sparAsta = null;
               return null;
            }
         )
      );
      s.action("remember_previous_combat_log", ANY, 0.0F, (mc, log) -> this.previousCombatLog = CombatTelemetry.lastWrittenFile());
      s.command("enable_combat_log", ANY, 0.0F, "clover combatlog on");
      this.addWave5BanditFairBoltBout(s);
      this.addWave4ArchetypeBout(s, "zoner_ember", "hage_camp_ember", 6, 7.5, 7.0, 120, "mage_ember_bolt", "wave5_ember_zoner");
      this.addWave5AntiMagicBout(s, "gale_antimagic", "hage_camp_gale", 6, 5.5, 2.2, 140, "wave5_gale_vs_antimagic", true);
      this.addWave5AntiMagicBout(s, "bandit_antimagic", "bandit", 5, 5.0, 2.3, 130, "wave5_bandit_vs_antimagic", false);
      this.addWave4ArchetypeBout(s, "revchi_kiter", "chain_bandit", 8, 8.0, 7.5, 140, "revchi_chain_viper", "wave5_revchi_kiter");
      this.addWave4ArchetypeBout(s, "warden_enforcer", "portal_warden", 8, 5.5, 4.2, 120, "", "wave5_warden_enforcer");
      this.addWave6GroupKiteBout(
         s,
         "2v1_bandit_ember",
         List.of(FighterKits.GroupMember.of("bandit", 5), FighterKits.GroupMember.of("hage_camp_ember", 5)),
         "qa_w6_bandit_ember",
         false,
         12.5,
         280,
         "wave6_2v1_bandit_ember_kiting"
      );
      this.addWave6GroupKiteBout(
         s,
         "2v1_bandit_pair",
         List.of(FighterKits.GroupMember.of("bandit", 5), FighterKits.GroupMember.of("bandit", 5)),
         "qa_w6_bandit_pair",
         true,
         12.0,
         220,
         "wave6_2v1_bandit_pair_kiting"
      );
      this.addYunoSparCrescentBout(s);
      s.command("restore_combat_log_default", ANY, 0.0F, "clover combatlog default");
      s.action(
         "verify_wave4_telemetry_logs_and_restore_difficulty",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               HageQa.result(log, "combat_log_default_off", !CombatTelemetry.isEnabled(), "after /clover combatlog default");
               CombatTelemetry.awaitPendingWrites(3000L);
               Path latest = CombatTelemetry.lastWrittenFile();
               boolean validSchema = false;
               String detail = "dir=" + CombatTelemetry.logDirectory().toAbsolutePath() + " previous=" + this.previousCombatLog;
               if (latest != null && !latest.equals(this.previousCombatLog)) {
                  try {
                     JsonObject root = JsonParser.parseString(Files.readString(latest)).getAsJsonObject();
                     validSchema = root.has("schemaVersion")
                        && root.get("schemaVersion").getAsInt() == 1
                        && root.has("distanceBands")
                        && root.has("movement")
                        && root.has("kiting")
                        && root.has("pauseGaps")
                        && root.has("targeting")
                        && root.has("timeline")
                        && root.getAsJsonArray("timeline").size() > 0;
                     detail = detail
                        + " latest="
                        + latest.getFileName()
                        + " kit="
                        + root.get("kit").getAsString()
                        + " moveHit="
                        + root.getAsJsonObject("targeting").get("movingHitRate").getAsDouble()
                        + " pauseAvg="
                        + root.getAsJsonObject("pauseGaps").get("avgTicks").getAsDouble()
                        + " pauseMax="
                        + root.getAsJsonObject("pauseGaps").get("maxTicks").getAsInt()
                        + " timeline="
                        + root.getAsJsonArray("timeline").size();
                  } catch (Exception var11) {
                     detail = detail + " parseErr=" + var11.getMessage();
                  }
               }

               HageQa.result(log, "wave4_combat_telemetry_json_written", validSchema, detail);

               try {
                  this.verifyPoseHandoffTrace(log);
               } finally {
                  FighterPoses.setTraceListener(null);
               }

               player.level().getServer().setDifficulty(this.savedDifficulty, true);
               return null;
            }
         )
      );
      s.done(ANY, 0.2F);
   }

   private void verifyPoseHandoffTrace(ClientAudit.Script log) {
      FighterPoses.setTraceListener(null);
      Map<Integer, List<FighterPoses.TraceSample>> byEntity = new LinkedHashMap<>();

      for (FighterPoses.TraceSample sample : this.poseSamples) {
         byEntity.computeIfAbsent(sample.entityId(), k -> new ArrayList<>()).add(sample);
      }

      int totalFrames = 0;
      int totalHumanoids = 0;
      int emberFrames = 0;
      int emberEntities = 0;
      int emberAbilityRuns = 0;
      int emberPingPongs = 0;
      int emberStaleCastRuns = 0;
      int emberKeyedAfterOpt = 0;
      int emberKeyedAfterPlay = 0;
      int emberZombieHits = 0;
      int emberBlendedHandoffs = 0;
      int emberTotalHandoffs = 0;
      int allPingPongs = 0;
      int allStaleCastRuns = 0;
      int allKeyedAfterOpt = 0;
      int allKeyedAfterPlay = 0;
      int allZombieHits = 0;
      int allAbilityRuns = 0;
      int allBlendedHandoffs = 0;
      int allTotalHandoffs = 0;
      Set<String> tracedKitSet = new LinkedHashSet<>();
      JsonObject report = new JsonObject();
      JsonArray entitiesJson = new JsonArray();

      for (Entry<Integer, List<FighterPoses.TraceSample>> entry : byEntity.entrySet()) {
         int entityId = entry.getKey();
         String kit = TRACED_KITS.getOrDefault(entityId, "unknown");
         List<FighterPoses.TraceSample> raw = entry.getValue();
         if (!raw.isEmpty()) {
            List<SoulslikeCombatScenario.PoseRun> runs = new ArrayList<>();
            String curSource = null;
            String curClip = null;
            double curStart = 0.0;
            double curEnd = 0.0;
            int curFrames = 0;
            boolean curBlended = false;
            double lastNow = Double.NEGATIVE_INFINITY;
            String lastSrc = "";

            for (FighterPoses.TraceSample s : raw) {
               if (!(Math.abs(s.now() - lastNow) < 1.0E-4) || !s.source().equals(lastSrc)) {
                  lastNow = s.now();
                  lastSrc = s.source();
                  totalFrames++;
                  if (curSource == null) {
                     curSource = s.source();
                     curClip = s.clip();
                     curStart = s.now();
                     curEnd = s.now();
                     curFrames = 1;
                     curBlended = s.blending();
                  } else if (curSource.equals(s.source()) && Math.abs(s.now() - curEnd) <= 4.0) {
                     curEnd = Math.max(curEnd, s.now());
                     curFrames++;
                     if (Math.abs(s.now() - curStart) <= 2.5 && s.blending()) {
                        curBlended = true;
                     }
                  } else {
                     runs.add(new SoulslikeCombatScenario.PoseRun(curSource, curClip, curStart, curEnd, curFrames, curBlended));
                     curSource = s.source();
                     curClip = s.clip();
                     curStart = s.now();
                     curEnd = s.now();
                     curFrames = 1;
                     curBlended = s.blending();
                  }
               }
            }

            if (curSource != null) {
               runs.add(new SoulslikeCombatScenario.PoseRun(curSource, curClip, curStart, curEnd, curFrames, curBlended));
            }

            totalHumanoids++;
            tracedKitSet.add(kit);
            int entityFrames = runs.stream().mapToInt(SoulslikeCombatScenario.PoseRun::frames).sum();
            int pingPongs = 0;
            int staleCasts = 0;
            int keyedAfterOpt = 0;
            int keyedAfterPlay = 0;
            int zombieHits = 0;
            int abilityRuns = 0;
            int handoffs = 0;
            int blendedHandoffs = 0;
            Set<String> seenHits = new HashSet<>();

            for (int i = 0; i < runs.size(); i++) {
               SoulslikeCombatScenario.PoseRun r = runs.get(i);
               boolean isAbility = !"ground".equals(r.source()) && !"death".equals(r.source()) && !r.source().startsWith("hit@");
               if (isAbility) {
                  abilityRuns++;
               }

               if (r.source().startsWith("mage_ember_bolt@") && r.durationTicks() > 36.0
                  || r.source().startsWith("mage_flame_ring@") && r.durationTicks() > 34.0
                  || r.source().startsWith("mage_gale_fan@") && r.durationTicks() > 36.0
                  || r.source().startsWith("mage_gust_push@") && r.durationTicks() > 22.0
                  || r.source().startsWith("mage_water_lash@") && r.durationTicks() > 33.0) {
                  staleCasts++;
               }

               if (r.source().startsWith("hit@") && !seenHits.add(r.source())) {
                  zombieHits++;
               }

               if (i > 0) {
                  SoulslikeCombatScenario.PoseRun prev = runs.get(i - 1);
                  double gap = r.startNow() - prev.endNow();
                  if (gap <= 2.5 && !"death".equals(r.source())) {
                     handoffs++;
                     if (r.blendedOnEntry()) {
                        blendedHandoffs++;
                     }
                  }

                  if (r.source().startsWith("keyed:hage_three_leaf_mana_bolt@")
                     && (prev.source().startsWith("bolt@") || prev.source().startsWith("bolt_after@"))) {
                     keyedAfterOpt++;
                  }

                  if (r.source().startsWith("keyed:") && prev.source().equals(r.source().substring(6))) {
                     keyedAfterPlay++;
                  }
               }

               if (i > 0 && i < runs.size() - 1) {
                  SoulslikeCombatScenario.PoseRun prevx = runs.get(i - 1);
                  SoulslikeCombatScenario.PoseRun next = runs.get(i + 1);
                  if (prevx.source().equals(next.source()) && r.durationTicks() <= 2.0 && next.startNow() - prevx.endNow() <= 4.0) {
                     pingPongs++;
                  }
               }
            }

            allPingPongs += pingPongs;
            allStaleCastRuns += staleCasts;
            allKeyedAfterOpt += keyedAfterOpt;
            allKeyedAfterPlay += keyedAfterPlay;
            allZombieHits += zombieHits;
            allAbilityRuns += abilityRuns;
            allTotalHandoffs += handoffs;
            allBlendedHandoffs += blendedHandoffs;
            if ("hage_camp_ember".equals(kit)) {
               emberEntities++;
               emberFrames += entityFrames;
               emberAbilityRuns += abilityRuns;
               emberPingPongs += pingPongs;
               emberStaleCastRuns += staleCasts;
               emberKeyedAfterOpt += keyedAfterOpt;
               emberKeyedAfterPlay += keyedAfterPlay;
               emberZombieHits += zombieHits;
               emberTotalHandoffs += handoffs;
               emberBlendedHandoffs += blendedHandoffs;
            }

            JsonObject entObj = new JsonObject();
            entObj.addProperty("entityId", entityId);
            entObj.addProperty("kit", kit);
            entObj.addProperty("frames", entityFrames);
            entObj.addProperty("runs", runs.size());
            entObj.addProperty("abilityRuns", abilityRuns);
            entObj.addProperty("handoffs", handoffs);
            entObj.addProperty("blendedHandoffs", blendedHandoffs);
            entObj.addProperty("pingPongs", pingPongs);
            entObj.addProperty("staleCasts", staleCasts);
            entObj.addProperty("keyedAfterOpt", keyedAfterOpt);
            entObj.addProperty("keyedAfterPlay", keyedAfterPlay);
            entObj.addProperty("zombieHits", zombieHits);
            JsonArray runsArr = new JsonArray();

            for (SoulslikeCombatScenario.PoseRun rx : runs) {
               JsonObject ro = new JsonObject();
               ro.addProperty("source", rx.source());
               ro.addProperty("clip", rx.clip());
               ro.addProperty("startNow", Math.round(rx.startNow() * 100.0) / 100.0);
               ro.addProperty("endNow", Math.round(rx.endNow() * 100.0) / 100.0);
               ro.addProperty("durationTicks", Math.round(rx.durationTicks() * 100.0) / 100.0);
               ro.addProperty("frames", rx.frames());
               ro.addProperty("blendedOnEntry", rx.blendedOnEntry());
               runsArr.add(ro);
            }

            entObj.add("timeline", runsArr);
            entitiesJson.add(entObj);
         }
      }

      report.addProperty("totalFrames", totalFrames);
      report.addProperty("totalHumanoids", totalHumanoids);
      report.addProperty("kits", String.join(",", tracedKitSet));
      report.addProperty("emberFrames", emberFrames);
      report.addProperty("emberAbilityRuns", emberAbilityRuns);
      report.addProperty("emberPingPongs", emberPingPongs);
      report.addProperty("emberStaleCasts", emberStaleCastRuns);
      report.addProperty("emberKeyedAfterOpt", emberKeyedAfterOpt);
      report.addProperty("emberKeyedAfterPlay", emberKeyedAfterPlay);
      report.addProperty("emberZombieHits", emberZombieHits);
      report.addProperty("emberBlendedHandoffs", emberBlendedHandoffs);
      report.addProperty("emberTotalHandoffs", emberTotalHandoffs);
      report.addProperty("allAbilityRuns", allAbilityRuns);
      report.addProperty("allPingPongs", allPingPongs);
      report.addProperty("allStaleCasts", allStaleCastRuns);
      report.addProperty("allKeyedAfterOpt", allKeyedAfterOpt);
      report.addProperty("allKeyedAfterPlay", allKeyedAfterPlay);
      report.addProperty("allZombieHits", allZombieHits);
      report.addProperty("allBlendedHandoffs", allBlendedHandoffs);
      report.addProperty("allTotalHandoffs", allTotalHandoffs);
      report.add("entities", entitiesJson);
      Path traceFile = Path.of("audit", "pose-handoff-trace.json");

      try {
         Files.createDirectories(traceFile.getParent());
         Files.writeString(traceFile, new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (Exception var59) {
      }

      boolean emberOk = emberEntities >= 1
         && emberFrames >= 60
         && emberAbilityRuns >= 2
         && emberPingPongs == 0
         && emberStaleCastRuns == 0
         && emberKeyedAfterOpt == 0
         && emberKeyedAfterPlay == 0
         && emberZombieHits == 0
         && (emberTotalHandoffs == 0 || emberBlendedHandoffs >= Math.max(1, (int)Math.floor(emberTotalHandoffs * 0.85)));
      HageQa.result(
         log,
         "native_ember_animation_handoffs_smooth",
         emberOk,
         "entities="
            + emberEntities
            + " frames="
            + emberFrames
            + " abilityRuns="
            + emberAbilityRuns
            + " blended="
            + emberBlendedHandoffs
            + "/"
            + emberTotalHandoffs
            + " pingPongs="
            + emberPingPongs
            + " staleCasts="
            + emberStaleCastRuns
            + " keyedAfterOpt="
            + emberKeyedAfterOpt
            + " keyedAfterPlay="
            + emberKeyedAfterPlay
            + " zombieHits="
            + emberZombieHits
      );
      boolean allOk = totalHumanoids >= 4
         && tracedKitSet.size() >= 3
         && allAbilityRuns >= 8
         && allPingPongs == 0
         && allStaleCastRuns == 0
         && allKeyedAfterOpt == 0
         && allKeyedAfterPlay == 0
         && allZombieHits == 0
         && (allTotalHandoffs == 0 || allBlendedHandoffs >= Math.max(1, (int)Math.floor(allTotalHandoffs * 0.85)));
      HageQa.result(
         log,
         "native_all_humanoids_animation_handoffs_smooth",
         allOk,
         "humanoids="
            + totalHumanoids
            + " kits="
            + tracedKitSet
            + " frames="
            + totalFrames
            + " abilityRuns="
            + allAbilityRuns
            + " blended="
            + allBlendedHandoffs
            + "/"
            + allTotalHandoffs
            + " pingPongs="
            + allPingPongs
            + " staleCasts="
            + allStaleCastRuns
            + " keyedAfterOpt="
            + allKeyedAfterOpt
            + " keyedAfterPlay="
            + allKeyedAfterPlay
            + " zombieHits="
            + allZombieHits
      );
   }

   private void addWave5BanditFairBoltBout(ClientAudit.Script s) {
      s.action(
         "wave5_spawn_bandit_bolts",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.cleanupMob();
               ServerLevel overworld = player.level().getServer().overworld();
               player.setGameMode(GameType.SURVIVAL);
               player.getAbilities().mayfly = false;
               player.getAbilities().flying = false;
               player.getAbilities().invulnerable = false;
               player.onUpdateAbilities();
               player.removeAllEffects();
               player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(UiPortScenario.grimoire("hage_three_leaf")));
               player.teleportTo(overworld, this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               player.setHealth(player.getMaxHealth());
               CloverMana.fill(player);
               this.liveMob = FighterKits.spawnEncounter(
                  overworld,
                  "bandit",
                  5,
                  this.arenaOrigin.add(0.0, 0.0, 7.5),
                  180.0F,
                  player.getUUID(),
                  "",
                  Component.literal("QA bandit_bolts"),
                  true,
                  player,
                  48.0
               );
               if (this.liveMob != null) {
                  player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               }

               this.w4Ticks = 0;
               this.w4EnemyActions = 0;
               this.w4PauseCur = 0;
               this.w4HadAction = false;
               this.w4Pauses.clear();
               this.w4LastOpt = "";
               this.w4LastHp = player.getHealth();
               this.w4LastTick = -1L;
               this.w4Angle = 0.0;
               this.w5BoltTells = 0;
               this.w5BoltsCast = 0;
               this.w5HitsDodging = 0;
               this.w5HitsStanding = 0;
               this.w5LastTellTick = -1L;
               this.w5LastCastTick = -1L;
               return null;
            }
         )
      );
      s.waitFor("wave5_bandit_dodge_phase", ANY, 0.05F, 14.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().contains("GrimoireRoll")) {
            mc.gui.setScreen(null);
         }

         return serverBool(mc, player -> {
            if (this.liveMob != null && this.liveMob.isAlive()) {
               long now = player.level().getGameTime();
               if (now == this.w4LastTick) {
                  return false;
               } else {
                  this.w4LastTick = now;
                  this.w4Ticks++;
                  TellPayload tell = Tells.active(this.liveMob);
                  boolean lineTellLive = tell != null && tell.shape().kind().name().equals("LINE");
                  if (lineTellLive && tell.startTick() != this.w5LastTellTick) {
                     this.w5LastTellTick = tell.startTick();
                     this.w5BoltTells++;
                  }

                  CloverCastService.Running cast = CloverCastService.casting(this.liveMob);
                  if (cast != null && "hage_three_leaf_mana_bolt".equals(cast.moveId()) && cast.startTick() != this.w5LastCastTick) {
                     this.w5LastCastTick = cast.startTick();
                     this.w5BoltsCast++;
                  }

                  Vec3 moveVec;
                  if (lineTellLive && tell.shape().distance(player.getX(), player.getZ()) < 1.1) {
                     Vec3 perp = FootworkRules.direction(tell.shape().yaw() + 90.0F);
                     Vec3 aPos = player.position().add(perp.scale(0.22));
                     Vec3 bPos = player.position().add(perp.scale(-0.22));
                     moveVec = tell.shape().distance(aPos.x, aPos.z) >= tell.shape().distance(bPos.x, bPos.z) ? perp.scale(0.22) : perp.scale(-0.22);
                  } else {
                     this.w4Angle += 0.028;
                     Vec3 center = this.liveMob.position();
                     double tx = center.x + Math.sin(this.w4Angle) * 7.5;
                     double tz = center.z - Math.cos(this.w4Angle) * 7.5;
                     Vec3 step = new Vec3(tx - player.getX(), 0.0, tz - player.getZ());
                     double len = step.horizontalDistance();
                     moveVec = len > 0.02 ? step.scale(Math.min(0.22, len) / len) : Vec3.ZERO;
                  }

                  if (moveVec.horizontalDistanceSqr() > 1.0E-4) {
                     player.setDeltaMovement(moveVec.x, player.getDeltaMovement().y, moveVec.z);
                     player.setPos(player.getX() + moveVec.x, player.getY(), player.getZ() + moveVec.z);
                     player.hurtMarked = true;
                  }

                  player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
                  float hp = player.getHealth();
                  if (hp < this.w4LastHp - 0.01F) {
                     this.w5HitsDodging++;
                     if (hp < player.getMaxHealth() * 0.45F) {
                        player.setHealth(player.getMaxHealth());
                        hp = player.getHealth();
                     }
                  }

                  this.w4LastHp = hp;
                  this.sampleWave4Brain();
                  return this.w4Ticks >= 115 && lineTellLive && this.w5BoltsCast >= 2 ? true : this.w4Ticks >= 165;
               }
            } else {
               return true;
            }
         });
      });
      s.capture("wave5_bandit_mana_bolt_tell", ANY, 0.05F);
      s.action("wave5_bandit_setup_standing", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         if (this.liveMob != null && this.liveMob.isAlive()) {
            Vec3 stand = this.liveMob.position().add(0.0, 0.0, -7.0);
            player.teleportTo(player.level(), stand.x, stand.y, stand.z, Set.of(), 0.0F, 0.0F, true);
            player.setDeltaMovement(Vec3.ZERO);
            player.setHealth(player.getMaxHealth());
            player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
            this.w4LastHp = player.getHealth();
         }

         this.w4Ticks = 0;
         this.w4LastTick = -1L;
         return null;
      }));
      s.waitFor("wave5_bandit_standing_phase", ANY, 0.05F, 12.0F, mc -> serverBool(mc, player -> {
         if (this.liveMob != null && this.liveMob.isAlive()) {
            long now = player.level().getGameTime();
            if (now == this.w4LastTick) {
               return false;
            } else {
               this.w4LastTick = now;
               this.w4Ticks++;
               player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0);
               player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               TellPayload tell = Tells.active(this.liveMob);
               if (tell != null && tell.shape().kind().name().equals("LINE") && tell.startTick() != this.w5LastTellTick) {
                  this.w5LastTellTick = tell.startTick();
                  this.w5BoltTells++;
               }

               CloverCastService.Running cast = CloverCastService.casting(this.liveMob);
               if (cast != null && "hage_three_leaf_mana_bolt".equals(cast.moveId()) && cast.startTick() != this.w5LastCastTick) {
                  this.w5LastCastTick = cast.startTick();
                  this.w5BoltsCast++;
               }

               float hp = player.getHealth();
               if (hp < this.w4LastHp - 0.01F) {
                  this.w5HitsStanding++;
                  if (hp < player.getMaxHealth() * 0.45F) {
                     player.setHealth(player.getMaxHealth());
                     hp = player.getHealth();
                  }
               }

               this.w4LastHp = hp;
               return this.w5HitsStanding >= 1 && this.w4Ticks >= 45 || this.w4Ticks >= 110;
            }
         } else {
            return true;
         }
      }));
      s.action(
         "wave5_finish_bandit_bolts",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               if (this.w4HadAction && this.w4PauseCur > 0) {
                  this.w4Pauses.add(this.w4PauseCur);
               }

               double avgPause = this.w4Pauses.stream().mapToInt(Integer::intValue).average().orElse(0.0);
               int maxPause = this.w4Pauses.stream().mapToInt(Integer::intValue).max().orElse(0);
               if (this.liveMob != null && this.liveMob.isAlive()) {
                  Combat.strike(player, this.liveMob, Strike.hand(500.0, 0, 0.0));
               }

               this.cleanupMob();
               boolean dodgeable = this.w5BoltTells >= 2 && this.w5BoltsCast >= 2 && this.w5HitsDodging < this.w5BoltsCast && this.w5HitsDodging <= 1;
               HageQa.result(
                  log,
                  "wave5_bandit_bolt_fair_and_dodgeable",
                  dodgeable,
                  "tells="
                     + this.w5BoltTells
                     + " boltsCast="
                     + this.w5BoltsCast
                     + " hitsDodging="
                     + this.w5HitsDodging
                     + " actions="
                     + this.w4EnemyActions
                     + " avgPause="
                     + String.format(Locale.ROOT, "%.1f", avgPause)
                     + "t maxPause="
                     + maxPause
                     + "t"
               );
               HageQa.result(
                  log,
                  "wave5_bandit_bolt_still_threatens_standing_player",
                  this.w5HitsStanding >= 1,
                  "hitsStanding=" + this.w5HitsStanding + " boltsCast=" + this.w5BoltsCast + " tells=" + this.w5BoltTells
               );
               return null;
            }
         )
      );
   }

   private void addWave5AntiMagicBout(
      ClientAudit.Script s, String tag, String kitId, int level, double spawnDist, double pressDist, int durationTicks, String captureName, boolean isGale
   ) {
      s.action(
         "wave5_spawn_" + tag,
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.cleanupMob();
               ServerLevel overworld = player.level().getServer().overworld();
               player.setGameMode(GameType.SURVIVAL);
               player.getAbilities().mayfly = false;
               player.getAbilities().flying = false;
               player.getAbilities().invulnerable = false;
               player.onUpdateAbilities();
               player.removeAllEffects();
               CloverPages.qaOpenAll(player);
               CloverGrimoireItem astaBook = UiPortScenario.grimoire("asta");
               ItemStack fiveLeaf = new ItemStack(astaBook);
               player.setItemInHand(InteractionHand.MAIN_HAND, fiveLeaf);
               player.getCooldowns().removeCooldown(BlockClover.id(astaBook.book().item()));
               if (!CloverModeService.isMode(player.getUUID(), "asta_demon_slayer_sword")) {
                  CloverModeService.keyToggle(player);
               }

               player.teleportTo(overworld, this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               player.setHealth(player.getMaxHealth());
               CloverMana.fill(player);
               this.liveMob = FighterKits.spawnEncounter(
                  overworld,
                  kitId,
                  level,
                  this.arenaOrigin.add(0.0, 0.0, spawnDist),
                  180.0F,
                  player.getUUID(),
                  "",
                  Component.literal("QA " + tag),
                  true,
                  player,
                  48.0
               );
               if (this.liveMob != null) {
                  player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               }

               this.w4Ticks = 0;
               this.w4EnemyActions = 0;
               this.w4PauseCur = 0;
               this.w4HadAction = false;
               this.w4Pauses.clear();
               this.w4LastOpt = "";
               this.w4LastHp = player.getHealth();
               this.w4LastTick = -1L;
               this.w4Angle = 0.0;
               this.w5ConsecPush = 0;
               this.w5MaxConsecPush = 0;
               this.w5Disengages = 0;
               this.w5MeleeReacts = 0;
               this.w5SeenOpts.clear();
               return null;
            }
         )
      );
      s.waitFor(
         "wave5_melee_" + tag,
         ANY,
         0.05F,
         Math.max(12, durationTicks / 12 + 8),
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            if (mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().contains("GrimoireRoll")) {
               mc.gui.setScreen(null);
            }

            return serverBool(
               mc,
               player -> {
                  if (this.liveMob != null && this.liveMob.isAlive()) {
                     long now = player.level().getGameTime();
                     if (now == this.w4LastTick) {
                        return false;
                     } else {
                        this.w4LastTick = now;
                        this.w4Ticks++;
                        Vec3 toMob = this.liveMob.position().subtract(player.position());
                        double dist = toMob.horizontalDistance();
                        Vec3 move = Vec3.ZERO;
                        if (dist > pressDist + 0.25) {
                           move = FootworkRules.flat(toMob).scale(0.22);
                        } else {
                           this.w4Angle += 0.14;
                           Vec3 side = new Vec3(-toMob.z, 0.0, toMob.x);
                           if (side.horizontalDistance() > 0.01) {
                              move = side.normalize().scale(0.14 * Math.sin(this.w4Angle));
                           }
                        }

                        if (move.horizontalDistance() > 0.01) {
                           player.setDeltaMovement(move.x, player.getDeltaMovement().y, move.z);
                           player.setPos(player.getX() + move.x, player.getY(), player.getZ() + move.z);
                           player.hurtMarked = true;
                        }

                        player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
                        if (this.w4Ticks % 22 == 10 && dist <= 3.6) {
                           player.swing(InteractionHand.MAIN_HAND, true);
                        }

                        float hp = player.getHealth();
                        if (hp < player.getMaxHealth() * 0.45F) {
                           player.setHealth(player.getMaxHealth());
                           hp = player.getHealth();
                        }

                        this.w4LastHp = hp;
                        if (this.liveMob instanceof CloverFighter cf && cf.brain() instanceof McBrain b) {
                           String opt = b.kit().option();
                           boolean busy = !opt.isEmpty();
                           if (busy && !opt.equals(this.w4LastOpt)) {
                              this.w4EnemyActions++;
                              this.w5SeenOpts.add(opt);
                              if (!"gale_push".equals(opt) && !"gale_push_react".equals(opt)) {
                                 this.w5ConsecPush = 0;
                              } else {
                                 this.w5ConsecPush++;
                                 if (this.w5ConsecPush > this.w5MaxConsecPush) {
                                    this.w5MaxConsecPush = this.w5ConsecPush;
                                 }
                              }

                              if ("glide_after".equals(opt) || "glide".equals(opt) || "gale_fan".equals(opt) || "hop_back".equals(opt)) {
                                 this.w5Disengages++;
                              }

                              if ("guard".equals(opt)
                                 || "hop_back".equals(opt)
                                 || "shove_kick".equals(opt)
                                 || "counter".equals(opt)
                                 || "jab".equals(opt)
                                 || "rush".equals(opt)
                                 || "kick".equals(opt)
                                 || "glide_after".equals(opt)
                                 || "glide".equals(opt)) {
                                 this.w5MeleeReacts++;
                              }
                           }

                           this.w4LastOpt = opt;
                           boolean cc = HitStun.isStunned(this.liveMob) || HitStun.staggered(this.liveMob) || HitStun.opening(this.liveMob);
                           if (busy) {
                              if (this.w4HadAction && this.w4PauseCur > 0) {
                                 this.w4Pauses.add(this.w4PauseCur);
                              }

                              this.w4PauseCur = 0;
                              this.w4HadAction = true;
                           } else if (this.w4HadAction && !cc) {
                              this.w4PauseCur++;
                           }
                        }

                        return this.w4Ticks >= durationTicks;
                     }
                  } else {
                     return true;
                  }
               }
            );
         }
      );
      s.capture(captureName, ANY, 0.05F);
      s.action(
         "wave5_finish_" + tag,
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               if (this.w4HadAction && this.w4PauseCur > 0) {
                  this.w4Pauses.add(this.w4PauseCur);
               }

               double avgPause = this.w4Pauses.stream().mapToInt(Integer::intValue).average().orElse(0.0);
               int maxPause = this.w4Pauses.stream().mapToInt(Integer::intValue).max().orElse(0);
               boolean meleeRecognized = CloverPlayerGrimoire.is(player, "asta") || CloverModeService.isMode(player.getUUID(), "asta_demon_slayer_sword");
               boolean swordMode = CloverModeService.isMode(player.getUUID(), "asta_demon_slayer_sword");
               if (this.liveMob != null && this.liveMob.isAlive()) {
                  Combat.strike(player, this.liveMob, Strike.hand(500.0, 0, 0.0));
               }

               this.cleanupMob();
               if (isGale) {
                  boolean ok = meleeRecognized && this.w5MaxConsecPush <= 2 && this.w5Disengages >= 1 && this.w4EnemyActions >= 2 && avgPause <= 20.0;
                  HageQa.result(
                     log,
                     "wave5_gale_antimagic_no_push_loop",
                     ok,
                     "meleeStance="
                        + meleeRecognized
                        + " swordMode="
                        + swordMode
                        + " maxConsecPush="
                        + this.w5MaxConsecPush
                        + " disengages="
                        + this.w5Disengages
                        + " actions="
                        + this.w4EnemyActions
                        + " avgPause="
                        + String.format(Locale.ROOT, "%.1f", avgPause)
                        + "t maxPause="
                        + maxPause
                        + "t opts="
                        + this.w5SeenOpts
                  );
               } else {
                  boolean ok = meleeRecognized && this.w5MeleeReacts >= 1 && this.w4EnemyActions >= 2 && avgPause <= 20.0;
                  HageQa.result(
                     log,
                     "wave5_bandit_antimagic_adaptation",
                     ok,
                     "meleeStance="
                        + meleeRecognized
                        + " swordMode="
                        + swordMode
                        + " meleeReacts="
                        + this.w5MeleeReacts
                        + " actions="
                        + this.w4EnemyActions
                        + " avgPause="
                        + String.format(Locale.ROOT, "%.1f", avgPause)
                        + "t maxPause="
                        + maxPause
                        + "t opts="
                        + this.w5SeenOpts
                  );
               }

               return null;
            }
         )
      );
   }

   private void sampleWave4Brain() {
      if (this.liveMob instanceof CloverFighter cf && cf.brain() instanceof McBrain b) {
         String opt = b.kit().option();
         boolean busy = !opt.isEmpty();
         if (busy && !opt.equals(this.w4LastOpt)) {
            this.w4EnemyActions++;
         }

         this.w4LastOpt = opt;
         boolean cc = HitStun.isStunned(this.liveMob) || HitStun.staggered(this.liveMob) || HitStun.opening(this.liveMob);
         if (busy) {
            if (this.w4HadAction && this.w4PauseCur > 0) {
               this.w4Pauses.add(this.w4PauseCur);
            }

            this.w4PauseCur = 0;
            this.w4HadAction = true;
         } else if (this.w4HadAction && !cc) {
            this.w4PauseCur++;
         }
      }
   }

   private void addWave4ArchetypeBout(
      ClientAudit.Script s, String tag, String kitId, int level, double spawnDist, double orbitDist, int durationTicks, String watchedMove, String captureName
   ) {
      s.action(
         "wave4_spawn_" + tag,
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               this.cleanupMob();
               ServerLevel overworld = player.level().getServer().overworld();
               player.setGameMode(GameType.SURVIVAL);
               player.getAbilities().mayfly = false;
               player.getAbilities().flying = false;
               player.getAbilities().invulnerable = false;
               player.onUpdateAbilities();
               player.removeAllEffects();
               player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(UiPortScenario.grimoire("hage_three_leaf")));
               player.teleportTo(overworld, this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
               player.setHealth(player.getMaxHealth());
               CloverMana.fill(player);
               Vec3 mobPos = this.arenaOrigin.add(0.0, 0.0, spawnDist);
               this.liveMob = FighterKits.spawnEncounter(
                  overworld, kitId, level, mobPos, 180.0F, player.getUUID(), "", Component.literal("QA " + tag), true, player, 48.0
               );
               if (this.liveMob != null) {
                  player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               }

               this.w4Ticks = 0;
               this.w4HitsOnMoving = 0;
               this.w4EnemyActions = 0;
               this.w4PauseCur = 0;
               this.w4HadAction = false;
               this.w4Pauses.clear();
               this.w4LastOpt = "";
               this.w4LastHp = player.getHealth();
               this.w4LastTick = -1L;
               this.w4CapturedBolt = false;
               this.w4Angle = 0.0;
               return null;
            }
         )
      );
      s.waitFor("wave4_strafe_" + tag, ANY, 0.05F, Math.max(12, durationTicks / 12 + 8), mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().contains("GrimoireRoll")) {
            mc.gui.setScreen(null);
         }

         return serverBool(mc, player -> {
            if (this.liveMob != null && this.liveMob.isAlive()) {
               long now = player.level().getGameTime();
               if (now == this.w4LastTick) {
                  return false;
               } else {
                  this.w4LastTick = now;
                  this.w4Ticks++;
                  this.w4Angle = this.w4Angle + 0.19 / Math.max(2.5, orbitDist);
                  Vec3 center = this.liveMob.position();
                  double tx = center.x + Math.sin(this.w4Angle) * orbitDist;
                  double tz = center.z - Math.cos(this.w4Angle) * orbitDist;
                  Vec3 step = new Vec3(tx - player.getX(), 0.0, tz - player.getZ());
                  double len = step.horizontalDistance();
                  if (len > 0.02) {
                     Vec3 v = step.scale(Math.min(0.21, len) / len);
                     player.setDeltaMovement(v.x, player.getDeltaMovement().y, v.z);
                     player.setPos(player.getX() + v.x, player.getY(), player.getZ() + v.z);
                     player.hurtMarked = true;
                  }

                  player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
                  float hp = player.getHealth();
                  if (hp < this.w4LastHp - 0.01F) {
                     this.w4HitsOnMoving++;
                     if (hp < player.getMaxHealth() * 0.45F) {
                        player.setHealth(player.getMaxHealth());
                        hp = player.getHealth();
                     }
                  }

                  this.w4LastHp = hp;
                  if (this.liveMob instanceof CloverFighter cf && cf.brain() instanceof McBrain b) {
                     String opt = b.kit().option();
                     boolean busy = !opt.isEmpty();
                     if (busy && !opt.equals(this.w4LastOpt)) {
                        this.w4EnemyActions++;
                     }

                     this.w4LastOpt = opt;
                     boolean cc = HitStun.isStunned(this.liveMob) || HitStun.staggered(this.liveMob) || HitStun.opening(this.liveMob);
                     if (busy) {
                        if (this.w4HadAction && this.w4PauseCur > 0) {
                           this.w4Pauses.add(this.w4PauseCur);
                        }

                        this.w4PauseCur = 0;
                        this.w4HadAction = true;
                     } else if (this.w4HadAction && !cc) {
                        this.w4PauseCur++;
                     }
                  }

                  boolean boltMidFlight = false;
                  if (!watchedMove.isEmpty()) {
                     CloverCastService.Running cast = CloverCastService.casting(this.liveMob);
                     if (cast != null && watchedMove.equals(cast.moveId()) && now >= cast.startTick() + 5L && now <= cast.startTick() + 10L) {
                        this.w4CapturedBolt = true;
                        boltMidFlight = true;
                     }
                  }

                  if (this.w4Ticks < 80 || !boltMidFlight || this.w4HitsOnMoving < 1 && this.w4Ticks < durationTicks - 25) {
                     return this.w4Ticks >= durationTicks;
                  } else {
                     this.w4Ticks = durationTicks;
                     return true;
                  }
               }
            } else {
               return true;
            }
         });
      });
      s.capture(captureName, ANY, 0.05F);
      s.waitFor("wave4_settle_" + tag, ANY, 0.05F, 4.0F, mc -> serverBool(mc, player -> {
         if (this.liveMob != null && this.liveMob.isAlive()) {
            long now = player.level().getGameTime();
            if (now == this.w4LastTick) {
               return false;
            } else {
               this.w4LastTick = now;
               this.w4Ticks++;
               this.w4Angle = this.w4Angle + 0.19 / Math.max(2.5, orbitDist);
               Vec3 center = this.liveMob.position();
               double tx = center.x + Math.sin(this.w4Angle) * orbitDist;
               double tz = center.z - Math.cos(this.w4Angle) * orbitDist;
               Vec3 step = new Vec3(tx - player.getX(), 0.0, tz - player.getZ());
               double len = step.horizontalDistance();
               if (len > 0.02) {
                  Vec3 v = step.scale(Math.min(0.21, len) / len);
                  player.setDeltaMovement(v.x, player.getDeltaMovement().y, v.z);
                  player.setPos(player.getX() + v.x, player.getY(), player.getZ() + v.z);
                  player.hurtMarked = true;
               }

               player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
               float hp = player.getHealth();
               if (hp < this.w4LastHp - 0.01F) {
                  this.w4HitsOnMoving++;
               }

               this.w4LastHp = hp;
               return this.w4Ticks >= durationTicks + 14;
            }
         } else {
            return true;
         }
      }));
      s.action(
         "wave4_finish_" + tag,
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               if (this.w4HadAction && this.w4PauseCur > 0) {
                  this.w4Pauses.add(this.w4PauseCur);
               }

               double avgPause = this.w4Pauses.stream().mapToInt(Integer::intValue).average().orElse(0.0);
               int maxPause = this.w4Pauses.stream().mapToInt(Integer::intValue).max().orElse(0);
               if (this.liveMob != null && this.liveMob.isAlive()) {
                  Combat.strike(player, this.liveMob, Strike.hand(500.0, 0, 0.0));
               }

               this.cleanupMob();
               double maxAvg = "chain_bandit".equals(kitId) ? 24.0 : 18.0;
               int maxGap = "chain_bandit".equals(kitId) ? 44 : 36;
               boolean activeOk = this.w4EnemyActions >= 2 && avgPause <= maxAvg && maxPause <= maxGap;
               HageQa.result(
                  log,
                  "wave4_" + tag + "_flow_and_pauses",
                  activeOk,
                  "kit="
                     + kitId
                     + " ticks="
                     + this.w4Ticks
                     + " actions="
                     + this.w4EnemyActions
                     + " hitsOnMoving="
                     + this.w4HitsOnMoving
                     + " avgPause="
                     + String.format(Locale.ROOT, "%.1f", avgPause)
                     + "t maxPause="
                     + maxPause
                     + "t"
               );
               return null;
            }
         )
      );
   }

   private void resetMetrics() {
      this.ticksRun = 0;
      this.activeMoveTicks = 0;
      this.curPostCastStill = 0;
      this.maxPostCastStill = 0;
      this.sinceCastEnded = 999;
      this.wasCastBusy = false;
      this.castsSeen = 0;
      this.maxGaleFanDist = 0.0;
      this.movingFrames = 0;
      this.legsMovingFrames = 0;
      this.lastMobPos = null;
      this.lastSampledTick = -1L;
      this.lastCastStartTick = -1L;
   }

   private void sampleClientLegs(Minecraft mc, Mob serverMob) {
      if (mc.level != null && serverMob != null) {
         if (mc.level.getEntity(serverMob.getId()) instanceof LivingEntity living) {
            double speed = Math.hypot(living.getX() - living.xo, living.getZ() - living.zo);
            if (speed >= 0.04) {
               FighterPoses.Shown shown = FighterPoses.shown(living.getId());
               if (shown != null) {
                  this.movingFrames++;
                  if (shown.legsMoving()) {
                     this.legsMovingFrames++;
                  }
               }
            }
         }
      }
   }

   private void sampleCaster(ServerPlayer player, Mob mob, String watchedMove) {
      long now = mob.level().getGameTime();
      if (now != this.lastSampledTick) {
         this.lastSampledTick = now;
         this.ticksRun++;
         Vec3 pos = mob.position();
         double moved = this.lastMobPos == null ? 0.0 : pos.subtract(this.lastMobPos).horizontalDistance();
         this.lastMobPos = pos;
         CloverCastService.Running cast = CloverCastService.casting(mob);
         if (cast != null && cast.startTick() != this.lastCastStartTick) {
            this.lastCastStartTick = cast.startTick();
            this.castsSeen++;
            if (watchedMove.equals(cast.moveId())) {
               double d = mob.position().subtract(player.position()).horizontalDistance();
               if (d > this.maxGaleFanDist) {
                  this.maxGaleFanDist = d;
               }
            }
         }

         Action.Phase phase = mob instanceof CloverFighter cf && cf.brain() instanceof McBrain b ? b.kit().actionPhase() : null;
         boolean castBusy = phase == Action.Phase.WINDUP || phase == Action.Phase.ACTIVE;
         if (this.wasCastBusy && !castBusy) {
            this.sinceCastEnded = 0;
            this.curPostCastStill = 0;
         }

         this.wasCastBusy = castBusy;
         boolean cc = HitStun.isStunned(mob) || HitStun.staggered(mob);
         if (moved >= 0.03) {
            this.activeMoveTicks++;
         }

         if (this.sinceCastEnded < 30 && !cc && !castBusy) {
            if (moved < 0.015) {
               this.curPostCastStill++;
               if (this.curPostCastStill > this.maxPostCastStill) {
                  this.maxPostCastStill = this.curPostCastStill;
               }
            } else {
               this.curPostCastStill = 0;
            }
         }

         this.sinceCastEnded++;
      }
   }

   private void addWave6GroupKiteBout(
      ClientAudit.Script s,
      String tag,
      List<FighterKits.GroupMember> members,
      String groupId,
      boolean useHomogeneousOverload,
      double spawnDist,
      int durationTicks,
      String captureName
   ) {
      s.action(
         "wave6_spawn_" + tag,
         ANY,
         0.1F,
         (mc, log) -> {
            this.w6SavedCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(
               mc,
               player -> {
                  this.cleanupMob();
                  this.cleanupGroup();
                  ServerLevel overworld = player.level().getServer().overworld();
                  player.setGameMode(GameType.SURVIVAL);
                  player.getAbilities().mayfly = false;
                  player.getAbilities().flying = false;
                  player.getAbilities().invulnerable = false;
                  player.onUpdateAbilities();
                  player.removeAllEffects();
                  player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(UiPortScenario.grimoire("hage_three_leaf")));
                  player.teleportTo(overworld, this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
                  player.setHealth(player.getMaxHealth());
                  CloverMana.fill(player);
                  Vec3 center = this.arenaOrigin.add(0.0, 0.0, spawnDist);
                  List<Mob> spawned = useHomogeneousOverload
                     ? FighterKits.spawnGroup(
                        overworld,
                        members.getFirst().kit(),
                        members.size(),
                        members.getFirst().level(),
                        center,
                        180.0F,
                        player.getUUID(),
                        groupId,
                        true,
                        player,
                        48.0
                     )
                     : FighterKits.spawnGroup(overworld, members, center, 180.0F, player.getUUID(), groupId, true, player, 48.0);
                  this.w6Group = new ArrayList<>(spawned);
                  this.w6InitialSpread = spawned.size() >= 2 ? FootworkRules.distance(spawned.get(0).position(), spawned.get(1).position()) : 0.0;
                  boolean groupIdsMatch = spawned.size() == members.size()
                     && spawned.stream().allMatch(m -> groupId.equals(Combat.claimOf(m).groupId()) && FighterKits.isEngaged(m));
                  HageQa.result(
                     log,
                     "wave6_" + tag + "_spawn_group_api",
                     groupIdsMatch && this.w6InitialSpread >= 2.6,
                     "spawned=" + spawned.size() + " spread=" + String.format(Locale.ROOT, "%.2fb", this.w6InitialSpread) + " groupId=" + groupId
                  );
                  if (!spawned.isEmpty()) {
                     player.lookAt(Anchor.EYES, center.add(0.0, 1.3, 0.0));
                  }

                  this.w4Ticks = 0;
                  this.w4LastTick = -1L;
                  this.w4LastHp = player.getHealth();
                  this.w6MaxSpreadDeg = 0.0;
                  this.w6OverlapTicks = 0;
                  this.w6LongRangeCasts = 0;
                  this.w6HitsOnKiter = 0;
                  this.w6Actions[0] = 0;
                  this.w6Actions[1] = 0;
                  this.w6LastOpt[0] = "";
                  this.w6LastOpt[1] = "";
                  this.w6LastCastStart[0] = -1L;
                  this.w6LastCastStart[1] = -1L;
                  return null;
               }
            );
         }
      );
      s.waitFor(
         "wave6_kite_" + tag,
         ANY,
         0.05F,
         Math.max(22, durationTicks / 8 + 8),
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            if (mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().contains("GrimoireRoll")) {
               mc.gui.setScreen(null);
            }

            return serverBool(
               mc,
               player -> {
                  if (this.w6Group.size() >= 2 && !this.w6Group.stream().noneMatch(LivingEntity::isAlive)) {
                     long now = player.level().getGameTime();
                     if (now == this.w4LastTick) {
                        return false;
                     } else {
                        this.w4LastTick = now;
                        this.w4Ticks++;
                        Mob a = this.w6Group.get(0);
                        Mob b = this.w6Group.get(1);
                        Vec3 mid = a.position().add(b.position()).scale(0.5);
                        Vec3 fromMid = player.position().subtract(mid);
                        double distMid = Math.max(0.1, fromMid.horizontalDistance());
                        Vec3 away = new Vec3(fromMid.x / distMid, 0.0, fromMid.z / distMid);
                        Vec3 lateral = new Vec3(-away.z, 0.0, away.x).scale(this.w4Ticks / 100 % 2 == 0 ? 0.35 : -0.35);
                        Vec3 moveDir = distMid < 13.5 ? away.add(lateral) : lateral;
                        double len = moveDir.horizontalDistance();
                        if (len > 0.02) {
                           Vec3 v = moveDir.scale(0.22 / len);
                           player.setDeltaMovement(v.x, player.getDeltaMovement().y, v.z);
                           player.setPos(player.getX() + v.x, player.getY(), player.getZ() + v.z);
                           player.hurtMarked = true;
                        }

                        player.lookAt(Anchor.EYES, mid.add(0.0, 1.3, 0.0));
                        float hp = player.getHealth();
                        if (hp < this.w4LastHp - 0.01F) {
                           this.w6HitsOnKiter++;
                           if (hp < player.getMaxHealth() * 0.45F) {
                              player.setHealth(player.getMaxHealth());
                              hp = player.getHealth();
                           }
                        }

                        this.w4LastHp = hp;
                        double angA = Math.atan2(a.getZ() - player.getZ(), a.getX() - player.getX());
                        double angB = Math.atan2(b.getZ() - player.getZ(), b.getX() - player.getX());
                        double spreadDeg = Math.toDegrees(Math.abs(Math.atan2(Math.sin(angA - angB), Math.cos(angA - angB))));
                        if (spreadDeg > this.w6MaxSpreadDeg) {
                           this.w6MaxSpreadDeg = spreadDeg;
                        }

                        int liveTells = 0;

                        for (int i = 0; i < 2; i++) {
                           Mob m = this.w6Group.get(i);
                           if (m.isAlive()) {
                              if (Tells.active(m) != null) {
                                 liveTells++;
                              }

                              if (m instanceof CloverFighter cf && cf.brain() instanceof McBrain brain) {
                                 String opt = brain.kit().option();
                                 if (!opt.isEmpty() && !opt.equals(this.w6LastOpt[i])) {
                                    this.w6Actions[i]++;
                                 }

                                 this.w6LastOpt[i] = opt;
                              }

                              CloverCastService.Running cast = CloverCastService.casting(m);
                              if (cast != null && cast.startTick() != this.w6LastCastStart[i]) {
                                 this.w6LastCastStart[i] = cast.startTick();
                                 if (FootworkRules.distance(m.position(), player.position()) >= 7.5) {
                                    this.w6LongRangeCasts++;
                                 }
                              }
                           }
                        }

                        if (liveTells > 1) {
                           this.w6OverlapTicks++;
                        }

                        return this.w4Ticks >= 120
                              && this.w6HitsOnKiter >= 1
                              && this.w6MaxSpreadDeg >= 30.0
                              && this.w6LongRangeCasts >= 1
                              && this.w6Actions[0] >= 1
                              && this.w6Actions[1] >= 1
                           ? true
                           : this.w4Ticks >= durationTicks;
                     }
                  } else {
                     return true;
                  }
               }
            );
         }
      );
      s.capture(captureName, ANY, 0.05F);
      s.action(
         "wave6_finish_" + tag,
         ANY,
         0.1F,
         (mc, log) -> {
            mc.options.setCameraType(this.w6SavedCamera);
            HageQa.onServer(
               mc,
               player -> {
                  for (Mob m : this.w6Group) {
                     if (m != null && m.isAlive()) {
                        Combat.strike(player, m, Strike.hand(500.0, 0, 0.0));
                     }
                  }

                  this.cleanupGroup();
                  boolean ok = this.w6HitsOnKiter >= 1
                     && this.w6MaxSpreadDeg >= 25.0
                     && this.w6OverlapTicks == 0
                     && this.w6Actions[0] >= 1
                     && this.w6Actions[1] >= 1
                     && this.w6LongRangeCasts >= 1;
                  HageQa.result(
                     log,
                     "wave6_" + tag + "_coordinated_anti_kite",
                     ok,
                     "hitsOnKiter="
                        + this.w6HitsOnKiter
                        + " maxSpreadDeg="
                        + String.format(Locale.ROOT, "%.1f", this.w6MaxSpreadDeg)
                        + " overlapTicks="
                        + this.w6OverlapTicks
                        + " longRangeCasts="
                        + this.w6LongRangeCasts
                        + " actions="
                        + this.w6Actions[0]
                        + "+"
                        + this.w6Actions[1]
                  );
                  return null;
               }
            );
         }
      );
   }

   private void addYunoSparCrescentBout(ClientAudit.Script s) {
      s.action(
         "yuno_spar_crescent_spawn",
         ANY,
         0.1F,
         (mc, log) -> {
            this.w6SavedCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.yunoSavedVolumes.clear();

            for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.NEUTRAL, SoundSource.PLAYERS)) {
               OptionInstance<Double> opt = mc.options.getSoundSourceOptionInstance(bus);
               this.yunoSavedVolumes.put(bus, (Double)opt.get());
               opt.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
            }

            HageQa.onServer(
               mc,
               player -> {
                  this.cleanupMob();
                  this.cleanupGroup();
                  ServerLevel overworld = player.level().getServer().overworld();
                  player.setGameMode(GameType.SURVIVAL);
                  player.getAbilities().mayfly = false;
                  player.getAbilities().flying = false;
                  player.getAbilities().invulnerable = false;
                  player.onUpdateAbilities();
                  player.removeAllEffects();
                  player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(UiPortScenario.grimoire("hage_three_leaf")));
                  player.teleportTo(overworld, this.arenaOrigin.x, this.arenaOrigin.y, this.arenaOrigin.z, Set.of(), 0.0F, 0.0F, true);
                  player.setHealth(player.getMaxHealth());
                  CloverMana.fill(player);
                  this.liveMob = FighterKits.spawnEncounter(
                     overworld,
                     "yuno",
                     7,
                     this.arenaOrigin.add(0.0, 0.0, 7.0),
                     180.0F,
                     player.getUUID(),
                     "",
                     Component.translatable("blockclover.prelude.npc.yuno"),
                     true,
                     player,
                     48.0
                  );
                  if (this.liveMob != null) {
                     player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
                  }

                  this.w4Ticks = 0;
                  this.w4LastTick = -1L;
                  this.w4LastHp = player.getHealth();
                  this.yunoCrescentCasts = 0;
                  this.yunoOtherCasts = 0;
                  this.yunoCrescentLineTells = 0;
                  this.yunoCrescentHitsDodging = 0;
                  this.yunoCrescentHitsStanding = 0;
                  this.yunoCrescentVfxShots = 0;
                  this.yunoCrescentVfxCuts = 0;
                  this.yunoCrescentSounds = 0;
                  this.yunoLastCrescentStart = -1L;
                  this.yunoLastOtherStart = -1L;
                  this.yunoLastTellStart = -1L;
                  this.yunoDodgePhaseDone = false;
                  this.yunoDodgeDir = null;
                  this.yunoDodgeForCast = -1L;
                  return null;
               }
            );
         }
      );
      s.waitFor(
         "yuno_spar_dodge_phase",
         ANY,
         0.05F,
         26.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            if (mc.gui.screen() != null && mc.gui.screen().getClass().getSimpleName().contains("GrimoireRoll")) {
               mc.gui.setScreen(null);
            }

            this.sampleYunoCrescentClient(mc);
            return serverBool(
               mc,
               player -> {
                  if (this.liveMob != null && this.liveMob.isAlive()) {
                     long now = player.level().getGameTime();
                     if (now == this.w4LastTick) {
                        return false;
                     } else {
                        this.w4LastTick = now;
                        this.w4Ticks++;
                        TellPayload tell = Tells.active(this.liveMob);
                        if (tell != null && tell.shape().kind().name().equals("LINE") && tell.startTick() != this.yunoLastTellStart) {
                           this.yunoLastTellStart = tell.startTick();
                           this.yunoCrescentLineTells++;
                        }

                        CloverCastService.Running cast = CloverCastService.casting(this.liveMob);
                        if (cast != null) {
                           if ("yuno_crescent_kamaitachi".equals(cast.moveId()) && cast.startTick() != this.yunoLastCrescentStart) {
                              this.yunoLastCrescentStart = cast.startTick();
                              this.yunoCrescentCasts++;
                           } else if (("yuno_towering_tornado".equals(cast.moveId()) || "yuno_swift_white_hawk".equals(cast.moveId()))
                              && cast.startTick() != this.yunoLastOtherStart) {
                              this.yunoLastOtherStart = cast.startTick();
                              this.yunoOtherCasts++;
                           }
                        }

                        Vec3 moveVec = Vec3.ZERO;
                        boolean lineTellLive = tell != null && tell.shape().kind().name().equals("LINE");
                        if (lineTellLive && tell.shape().distance(player.getX(), player.getZ()) < 1.85) {
                           if (this.yunoDodgeDir == null || this.yunoDodgeForCast != this.yunoLastCrescentStart) {
                              Vec3 perp = FootworkRules.direction(tell.shape().yaw() + 90.0F);
                              Vec3 aPos = player.position().add(perp.scale(0.25));
                              Vec3 bPos = player.position().add(perp.scale(-0.25));
                              this.yunoDodgeDir = tell.shape().distance(aPos.x, aPos.z) >= tell.shape().distance(bPos.x, bPos.z) ? perp : perp.scale(-1.0);
                              this.yunoDodgeForCast = this.yunoLastCrescentStart;
                           }

                           moveVec = this.yunoDodgeDir.scale(0.36);
                        } else if (tell != null
                           && tell.shape().kind().name().equals("CIRCLE")
                           && tell.shape().distance(player.getX(), player.getZ()) < tell.shape().radius() + 0.8) {
                           Vec3 away = FootworkRules.flat(player.position().subtract(tell.shape().origin()));
                           if (away.horizontalDistance() < 0.05) {
                              away = new Vec3(1.0, 0.0, 0.0);
                           }

                           moveVec = away.normalize().scale(0.24);
                        } else if (this.yunoLastCrescentStart < 0L || now - this.yunoLastCrescentStart > 36L) {
                           this.yunoDodgeDir = null;
                           Vec3 toYuno = this.liveMob.position().subtract(player.position());
                           double dist = toYuno.horizontalDistance();
                           Vec3 radial = dist > 0.1 ? FootworkRules.flat(toYuno).scale((dist - 7.0) * 0.05) : Vec3.ZERO;
                           Vec3 tangent = dist > 0.1 ? new Vec3(-toYuno.z / dist, 0.0, toYuno.x / dist).scale(0.11) : Vec3.ZERO;
                           moveVec = radial.add(tangent);
                           double len = moveVec.horizontalDistance();
                           if (len > 0.16) {
                              moveVec = moveVec.scale(0.16 / len);
                           }
                        }

                        if (moveVec.horizontalDistance() > 0.005) {
                           player.setDeltaMovement(moveVec.x, player.getDeltaMovement().y, moveVec.z);
                           player.setPos(player.getX() + moveVec.x, player.getY(), player.getZ() + moveVec.z);
                           player.hurtMarked = true;
                        }

                        player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
                        float hp = player.getHealth();
                        boolean inCrescentCut = this.yunoLastCrescentStart >= 0L
                           && now - this.yunoLastCrescentStart >= 19L
                           && now - this.yunoLastCrescentStart <= 36L;
                        if (hp < this.w4LastHp - 0.01F) {
                           if (inCrescentCut) {
                              this.yunoCrescentHitsDodging++;
                           }

                           player.setHealth(player.getMaxHealth());
                           hp = player.getHealth();
                        }

                        this.w4LastHp = hp;
                        boolean crescentFinished = this.yunoCrescentCasts >= 1 && this.yunoLastCrescentStart >= 0L && now - this.yunoLastCrescentStart >= 36L;
                        if (crescentFinished && this.yunoOtherCasts >= 1 && this.w4Ticks >= 90) {
                           this.yunoDodgePhaseDone = true;
                           return true;
                        } else {
                           return this.w4Ticks >= 420;
                        }
                     }
                  } else {
                     return true;
                  }
               }
            );
         }
      );
      s.action("yuno_spar_setup_standing", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, player -> {
         if (this.liveMob != null && this.liveMob.isAlive()) {
            Vec3 spot = this.liveMob.position().add(0.0, 0.0, -7.0);
            player.teleportTo(player.level(), spot.x, this.liveMob.getY(), spot.z, Set.of(), 0.0F, 0.0F, true);
            player.setDeltaMovement(Vec3.ZERO);
            player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
            player.setHealth(player.getMaxHealth());
            this.w4LastHp = player.getHealth();
         }

         this.w4Ticks = 0;
         this.w4LastTick = -1L;
         return null;
      }));
      s.waitFor(
         "yuno_spar_standing_phase",
         ANY,
         0.05F,
         36.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            this.sampleYunoCrescentClient(mc);
            return serverBool(
               mc,
               player -> {
                  if (this.liveMob != null && this.liveMob.isAlive()) {
                     long now = player.level().getGameTime();
                     if (now == this.w4LastTick) {
                        return false;
                     } else {
                        this.w4LastTick = now;
                        this.w4Ticks++;
                        double dist = FootworkRules.distance(player.position(), this.liveMob.position());
                        if ((dist < 4.5 || dist > 10.5) && (this.yunoLastCrescentStart < 0L || now - this.yunoLastCrescentStart > 38L)) {
                           Vec3 dir = FootworkRules.flat(player.position().subtract(this.liveMob.position()));
                           if (dir.horizontalDistance() < 0.05) {
                              dir = new Vec3(0.0, 0.0, -1.0);
                           }

                           Vec3 spot = this.liveMob.position().add(dir.normalize().scale(7.0));
                           player.teleportTo(player.level(), spot.x, this.liveMob.getY(), spot.z, Set.of(), player.getYRot(), player.getXRot(), true);
                        }

                        player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0);
                        player.lookAt(Anchor.EYES, this.liveMob.getEyePosition());
                        TellPayload tell = Tells.active(this.liveMob);
                        if (tell != null && tell.shape().kind().name().equals("LINE") && tell.startTick() != this.yunoLastTellStart) {
                           this.yunoLastTellStart = tell.startTick();
                           this.yunoCrescentLineTells++;
                        }

                        CloverCastService.Running cast = CloverCastService.casting(this.liveMob);
                        if (cast != null) {
                           if ("yuno_crescent_kamaitachi".equals(cast.moveId()) && cast.startTick() != this.yunoLastCrescentStart) {
                              this.yunoLastCrescentStart = cast.startTick();
                              this.yunoCrescentCasts++;
                           } else if (("yuno_towering_tornado".equals(cast.moveId()) || "yuno_swift_white_hawk".equals(cast.moveId()))
                              && cast.startTick() != this.yunoLastOtherStart) {
                              this.yunoLastOtherStart = cast.startTick();
                              this.yunoOtherCasts++;
                           }
                        }

                        float hp = player.getHealth();
                        boolean inCrescentCut = this.yunoLastCrescentStart >= 0L
                           && now - this.yunoLastCrescentStart >= 19L
                           && now - this.yunoLastCrescentStart <= 36L;
                        if (hp < this.w4LastHp - 0.01F) {
                           if (inCrescentCut) {
                              this.yunoCrescentHitsStanding++;
                           }

                           player.setHealth(player.getMaxHealth());
                           hp = player.getHealth();
                        }

                        this.w4LastHp = hp;
                        return this.yunoCrescentHitsStanding >= 2 && this.yunoLastCrescentStart >= 0L && now - this.yunoLastCrescentStart >= 24L
                           ? true
                           : this.w4Ticks >= 600;
                     }
                  } else {
                     return true;
                  }
               }
            );
         }
      );
      s.capture("yuno_spar_crescent_barrage", ANY, 0.05F);
      s.action(
         "yuno_spar_crescent_finish",
         ANY,
         0.1F,
         (mc, log) -> {
            this.sampleYunoCrescentClient(mc);
            mc.options.setCameraType(this.w6SavedCamera);

            for (Entry<SoundSource, Double> e : this.yunoSavedVolumes.entrySet()) {
               mc.options.getSoundSourceOptionInstance(e.getKey()).set(e.getValue());
            }

            this.yunoSavedVolumes.clear();
            HageQa.onServer(
               mc,
               player -> {
                  if (this.liveMob != null && this.liveMob.isAlive()) {
                     Combat.strike(player, this.liveMob, Strike.hand(500.0, 0, 0.0));
                  }

                  this.cleanupMob();
                  boolean naturalUse = this.yunoCrescentCasts >= 2
                     && this.yunoOtherCasts >= 1
                     && this.yunoCrescentLineTells >= 1
                     && this.yunoCrescentVfxShots >= 4
                     && this.yunoCrescentSounds >= 2;
                  HageQa.result(
                     log,
                     "yuno_spar_uses_crescent_naturally",
                     naturalUse,
                     "crescentCasts="
                        + this.yunoCrescentCasts
                        + " otherYunoCasts="
                        + this.yunoOtherCasts
                        + " lineTells="
                        + this.yunoCrescentLineTells
                        + " vfxShots="
                        + this.yunoCrescentVfxShots
                        + " decodedSounds="
                        + this.yunoCrescentSounds
                  );
                  boolean landsStill = this.yunoCrescentHitsStanding >= 2 && this.yunoCrescentVfxCuts >= 2;
                  HageQa.result(
                     log,
                     "yuno_spar_crescent_lands_on_still_player",
                     landsStill,
                     "hitsStanding=" + this.yunoCrescentHitsStanding + " vfxCuts=" + this.yunoCrescentVfxCuts
                  );
                  boolean dodgeable = this.yunoDodgePhaseDone && this.yunoCrescentHitsDodging == 0;
                  HageQa.result(
                     log,
                     "yuno_spar_crescent_dodgeable",
                     dodgeable,
                     "dodgePhaseDone=" + this.yunoDodgePhaseDone + " hitsDodging=" + this.yunoCrescentHitsDodging
                  );
                  return null;
               }
            );
         }
      );
   }

   private void sampleYunoCrescentClient(Minecraft mc) {
      if (this.liveMob != null && this.yunoLastCrescentStart >= 0L) {
         int id = this.liveMob.getId();
         int shots = 0;
         int cuts = 0;

         for (int n = 0; n < 5; n++) {
            int c = CloverYunoCrescentSource.contact(id, this.yunoLastCrescentStart, n);
            if (c >= 0) {
               shots++;
            }

            if (c == 1) {
               cuts++;
            }
         }

         if (shots > this.yunoCrescentVfxShots) {
            this.yunoCrescentVfxShots = shots;
         }

         if (cuts > this.yunoCrescentVfxCuts) {
            this.yunoCrescentVfxCuts = cuts;
         }

         int decoded = ClientYunoSound.decoded(id, this.yunoLastCrescentStart);
         if (decoded > this.yunoCrescentSounds) {
            this.yunoCrescentSounds = decoded;
         }
      }
   }

   private void cleanupGroup() {
      for (Mob m : this.w6Group) {
         if (m != null && !m.isRemoved()) {
            m.discard();
         }
      }

      this.w6Group.clear();
   }

   private void cleanupMob() {
      if (this.liveMob != null && !this.liveMob.isRemoved()) {
         this.liveMob.discard();
      }

      this.liveMob = null;
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         Boolean res = HageQa.onServer(mc, fn);
         return Boolean.TRUE.equals(res);
      } catch (Exception var3) {
         throw new RuntimeException(var3);
      }
   }

   private record PoseRun(String source, String clip, double startNow, double endNow, int frames, boolean blendedOnEntry) {
      double durationTicks() {
         return Math.max(0.0, this.endNow - this.startNow);
      }
   }
}
