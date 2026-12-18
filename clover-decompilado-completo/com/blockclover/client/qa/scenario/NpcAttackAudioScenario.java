package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class NpcAttackAudioScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final NpcAttackAudioScenario.Coverage coverage;
   private final List<NpcPrepAudio.Dispatch> emitted = new ArrayList<>();
   private final Consumer<AtPosition> levelSound = this::emitted;
   private final List<NpcAttackAudioScenario.Voice> voices = new CopyOnWriteArrayList<>();
   private final List<NpcAttackAudioScenario.Beat> beats = new ArrayList<>();
   private final List<NpcAttackAudioScenario.Hit> hits = new ArrayList<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final Map<SoundSource, Double> sliders = new EnumMap<>(SoundSource.class);
   private final Consumer<PlaySoundSourceEvent> sound = e -> {
      SoundInstance source = e.getSound();
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && source.getIdentifier().getNamespace().equals("blockclover")) {
         this.voices
            .add(
               new NpcAttackAudioScenario.Voice(
                  level.getGameTime(),
                  source.getIdentifier().getPath(),
                  source.getSource().name(),
                  source.getAttenuation().name(),
                  source.isRelative(),
                  source.getX(),
                  source.getY(),
                  source.getZ(),
                  source.getVolume(),
                  source.getPitch()
               )
            );
      }
   };
   private final Consumer<Post> tick = e -> this.sample();
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damage = this::recordDamage;
   private ServerPlayer player;
   private ServerLevel home;
   private GameType mode;
   private Vec3 homeAt;
   private Vec3 stage;
   private float yaw;
   private float pitch;
   private float health;
   private int food;
   private CameraType camera;
   private PlayerStats stats;
   private QuestSave save;
   private boolean natural;
   private boolean acted;
   private boolean escaped;
   private boolean stopped;
   private boolean rescued;
   private boolean observing;
   private String naturalKit = "wolf";
   private volatile boolean found;
   private volatile long start;
   private volatile long end;
   private volatile long began;
   private volatile NpcAudioTrials.Trial trial;
   private final List<Mob> wolves = new ArrayList<>();
   private Mob actor;
   private Mob other;
   private Mob ally;
   private LivingEntity target;
   private DodgeMovie movie;

   private void recordDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
      if (e.getHealthDamage() > 0.0F && e.getSource().getEntity() instanceof Mob foe && (foe == this.actor || this.natural && this.wolves.contains(foe))) {
         this.hits.add(new NpcAttackAudioScenario.Hit(foe.level().getGameTime(), foe.getId(), e.getEntity().getId(), e.getHealthDamage()));
      }
   }

   public NpcAttackAudioScenario() {
      this(NpcAttackAudioScenario.Coverage.ENCOUNTERS);
   }

   public NpcAttackAudioScenario(NpcAttackAudioScenario.Coverage coverage) {
      this.coverage = coverage;
   }

   @Override
   public String description() {
      return switch (this.coverage) {
         case ENCOUNTERS -> "Quest wolves and positional NPC attack, contact and interruption audio";
         case PREPARATIONS -> "NPC attack preparation, air and confirmed contact";
         case SEASONAL_SPARS -> "May practice and September examiner attack sounds";
      };
   }

   @Override
   public long timeoutSeconds() {
      return 850L;
   }

   // $VF: One or more variable merging failures!
   // $VF: Could not properly define all variable types!
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   @Override
   public void build(ClientAudit.Script s) {
      boolean prepOnly = this.coverage == NpcAttackAudioScenario.Coverage.PREPARATIONS;
      s.waitFor("world_and_player_ready", ANY, 0.0F, 80.0F, mc -> mc.level != null && mc.player != null && mc.getSingleplayerServer() != null);

      String opening = switch (this.coverage) {
         case ENCOUNTERS -> "enter_owned_hage_hunt";
         case PREPARATIONS -> "enter_owned_m7_lane";
         case SEASONAL_SPARS -> "prepare_seasonal_spar_owner";
      };
      s.action(opening, ANY, 0.1F, (mc, a) -> {
         if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }

         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.HOSTILE, SoundSource.NEUTRAL, SoundSource.PLAYERS, SoundSource.MUSIC)) {
            OptionInstance<Double> option = mc.options.getSoundSourceOptionInstance(bus);
            this.sliders.put(bus, (Double)option.get());
            option.set(bus == SoundSource.MUSIC ? 0.0 : (bus == SoundSource.MASTER ? 0.8 : 1.0));
         }

         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.sound);
         NeoForge.EVENT_BUS.addListener(Post.class, this.tick);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damage);
         if (this.coverage != NpcAttackAudioScenario.Coverage.ENCOUNTERS) {
            NeoForge.EVENT_BUS.addListener(AtPosition.class, this.levelSound);
         }

         this.movie = new DodgeMovie(a);
         HageQa.onServer(mc, p -> {
            this.player = p;
            this.home = p.level();
            this.homeAt = p.position();
            this.mode = p.gameMode();
            this.health = p.getHealth();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.food = p.getFoodData().getFoodLevel();
            this.stats = CloverStats.stats(p);
            this.save = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
            p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
            QuestQa.load(p, null);
            p.setGameMode(GameType.SURVIVAL);
            CloverStats.setLevel(p, 7);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(14);
            if (this.coverage == NpcAttackAudioScenario.Coverage.SEASONAL_SPARS) {
               return null;
            } else {
               String quest = prepOnly ? "prelude/m7" : "prelude/er_pelts";
               String place = prepOnly ? "lane" : "rib_edge";
               this.naturalKit = prepOnly ? "chain_bandit" : "wolf";
               QuestQa.reset(p);
               QuestQa.start(p, quest);
               QuestQa.step(p, quest);
               if (prepOnly) {
                  QuestQa.step(p, quest);
               }

               if (!QuestQa.goTo(p, place)) {
                  throw new IllegalStateException(place);
               } else {
                  this.natural = true;
                  this.start = p.level().getGameTime();
                  return null;
               }
            }
         });
      });
      if (prepOnly) {
         s.waitFor("m7_tracking_real_boss", ANY, 0.0F, 35.0F, mc -> this.found);
         s.action("record_m7_attack", ANY, 0.0F, (mc, a) -> {
            if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }

            this.movie.segment("m7_kick");
         });
         s.waitFor("m7_boss_engages_owner_and_uses_kick", ANY, 0.0F, 50.0F, mc -> this.end > 0L && mc.level != null && mc.level.getGameTime() >= this.end + 12L);
         s.capture("m7_kick_encounter", ANY, 0.0F);
         s.action(
            "m7_kick_channels",
            ANY,
            0.15F,
            (mc, a) -> {
               this.movie.segment(null);
               HageQa.onServer(
                  mc,
                  p -> {
                     NpcAudioTrials.Trial kick = NpcPrepAudio.trial("chain_bandit", "kick", "hit");
                     Optional<NpcPrepAudio.Dispatch> first = this.emitted
                        .stream()
                        .filter(e -> e.option().equals("kick") && NpcPrepAudio.preparation(kick, e.sound()))
                        .filter(
                           e -> this.hits
                              .stream()
                              .anyMatch(
                                 h -> h.attacker() == e.actor()
                                    && h.tick() > e.tick()
                                    && h.tick() < e.tick() + 42L
                                    && this.emitted.stream().anyMatch(snd -> snd.tick() == h.tick() && kick.impact(snd.sound()))
                              )
                        )
                        .findFirst();
                     List<NpcPrepAudio.Dispatch> motor = first.stream()
                        .flatMap(
                           e -> this.emitted
                              .stream()
                              .filter(
                                 snd -> snd.actor() == e.actor()
                                    && snd.tick() >= e.tick()
                                    && snd.tick() < e.tick() + 42L
                                    && snd.option().equals("kick")
                                    && (NpcPrepAudio.preparation(kick, snd.sound()) || kick.motion(snd.sound()) || kick.impact(snd.sound()))
                              )
                        )
                        .toList();
                     List<NpcAttackAudioScenario.Hit> blows = this.hits
                        .stream()
                        .filter(h -> motor.stream().anyMatch(snd -> snd.tick() == h.tick() && kick.impact(snd.sound())))
                        .toList();
                     boolean ok = blows.stream().anyMatch(h -> h.victim() == this.player.getId()) && NpcPrepAudio.complete(kick, motor, this.voices, blows);
                     HageQa.result(a, "ordinary_m7_kick", ok, "owned enemies=" + this.wolves.size() + ", kicks=" + blows + ", phases=" + motor);
                     this.report
                        .put(
                           "m7_lane_kick",
                           Map.of(
                              "passed",
                              ok,
                              "quest",
                              "prelude/m7",
                              "place",
                              "lane",
                              "voices",
                              List.<NpcAttackAudioScenario.Voice>copyOf(this.voices),
                              "dispatch",
                              motor,
                              "hits",
                              blows,
                              "beats",
                              List.<NpcAttackAudioScenario.Beat>copyOf(this.beats)
                           )
                        );
                     this.natural = false;
                     this.wolves.clear();
                     return null;
                  }
               );
            }
         );
      } else if (this.coverage == NpcAttackAudioScenario.Coverage.SEASONAL_SPARS) {
         this.ordinary(s, "may_ring", "prelude/may_first_to_yield", "square", "hage_may_asta", 7);
         this.ordinary(s, "skull_trial", "prelude/sep_final_trial", "skull", "hage_trial_knight", 8);
      } else {
         this.hunt(s);
      }

      s.action("move_to_motor_test_ground", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         QuestQa.reset(p);
         ServerLevel flat = p.level().getServer().overworld();
         int x = 1372;
         int z = 1358;
         flat.getChunk(x >> 4, z >> 4);
         this.stage = new Vec3(x + 0.5, flat.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
         p.teleportTo(flat, this.stage.x, this.stage.y, this.stage.z, Set.of(), 0.0F, 0.0F, true);
         return null;
      }));

      <unknown> var7;
      for (NpcAudioTrials.Trial c : var7_1) {
         this.run(s, c);
      }

      s.waitFor("frames_written", ANY, 0.0F, 20.0F, mc -> this.movie.flushed());
      s.action("write_channel_receipts_and_restore", ANY, 0.0F, (mc, a) -> {
         if (this.coverage != NpcAttackAudioScenario.Coverage.ENCOUNTERS) {
            NeoForge.EVENT_BUS.unregister(this.levelSound);
         }

         this.movie.finish();

         String file = switch (this.coverage) {
            case ENCOUNTERS -> "npc-attack-audio.json";
            case PREPARATIONS -> "npc-attack-preparation.json";
            case SEASONAL_SPARS -> "npc-season-spar-audio.json";
         };
         Files.writeString(a.output().resolve(file), new GsonBuilder().setPrettyPrinting().create().toJson(this.report));
         NeoForge.EVENT_BUS.unregister(this.damage);
         NeoForge.EVENT_BUS.unregister(this.tick);
         NeoForge.EVENT_BUS.unregister(this.sound);
         HageQa.onServer(mc, p -> {
            this.tidy();
            p.teleportTo(this.home, this.homeAt.x, this.homeAt.y, this.homeAt.z, Set.of(), this.yaw, this.pitch, true);
            p.setData(CloverQuests.QUEST_SAVE, this.save);
            QuestQa.load(p, null);
            CloverStats.set(p, this.stats);
            p.setGameMode(this.mode);
            p.setHealth(this.health);
            p.getFoodData().setFoodLevel(this.food);
            return null;
         });
         mc.options.setCameraType(this.camera);
         this.sliders.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
      });
      s.done(ANY, 0.0F);
   }

   private void hunt(ClientAudit.Script s) {
      s.waitFor("owned_wolves_reach_the_player", ANY, 0.0F, 45.0F, mc -> this.found && mc.player != null && mc.level != null);
      s.action("record_real_wolf_fight", ANY, 0.0F, (mc, a) -> {
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         this.movie.segment("hage_wolves");
      });
      s.waitFor("film_natural_wolf_attack", ANY, 0.0F, 15.0F, mc -> this.end > 0L);
      s.capture("hage_wolf_engagement", ANY, 0.0F);
      s.action("verify_hunt_and_move_to_test_ground", ANY, 0.0F, (mc, a) -> {
         this.movie.segment(null);
         HageQa.onServer(mc, p -> {
            this.verifyOrdinary(a, "two_pelts", "prelude/er_pelts", "rib_edge");
            return null;
         });
      });
      this.ordinary(s, "forest_kin", "journey/forest_kin", "road_forest_ambush", "road_wolf", 9);
      this.ordinary(s, "august_ring", "prelude/aug_spar", "square", "asta", 8);
   }

   private void emitted(AtPosition event) {
      if (this.actor != null) {
         NpcPrepAudio.Dispatch entry = NpcPrepAudio.emitted(event, this.actor);
         if (entry != null) {
            this.emitted.add(entry);
         }
      } else if (this.natural) {
         for (Mob m : this.wolves) {
            NpcPrepAudio.Dispatch entry = NpcPrepAudio.emitted(event, m);
            if (entry != null) {
               this.emitted.add(entry);
            }
         }
      }
   }

   private void ordinary(ClientAudit.Script s, String label, String quest, String place, String kit, int level) {
      s.action(label + "_enter_quest_site", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.naturalKit = kit;
         this.voices.clear();
         this.beats.clear();
         this.hits.clear();
         this.wolves.clear();
         this.emitted.clear();
         this.found = false;
         this.end = -1L;
         this.began = -1L;
         QuestQa.reset(p);
         CloverStats.setLevel(p, level);
         p.setHealth(p.getMaxHealth());
         if (this.coverage == NpcAttackAudioScenario.Coverage.SEASONAL_SPARS) {
            boolean may = kit.equals("hage_may_asta");
            QuestQa.month(p, may ? "may" : "september");
            QuestQa.complete(p, may ? "prelude/may_mark" : "prelude/sep_inspect");
         }

         QuestQa.start(p, quest);
         QuestQa.step(p, quest);
         if (kit.equals("hage_trial_knight")) {
            QuestQa.step(p, quest);
         }

         if (!QuestQa.goTo(p, place)) {
            throw new IllegalStateException(place);
         } else {
            this.start = p.level().getGameTime();
            this.natural = true;
            return null;
         }
      }));
      if (this.coverage == NpcAttackAudioScenario.Coverage.SEASONAL_SPARS) {
         s.waitFor(label + "_owned_rival_acquires_player", ANY, 0.0F, 40.0F, mc -> this.found);
         s.action(label + "_record_bout", ANY, 0.0F, (mc, a) -> this.movie.segment(label));
      }

      s.waitFor(label + "_untouched_opponents_fight", ANY, 0.0F, 50.0F, mc -> this.end > 0L);
      s.capture(label + "_ordinary_encounter", ANY, 0.0F);
      s.action(label + "_live_voice_and_damage", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         if (this.coverage == NpcAttackAudioScenario.Coverage.SEASONAL_SPARS) {
            this.movie.segment(null);
         }

         this.verifyOrdinary(a, label, quest, place);
         return null;
      }));
   }

   private void verifyOrdinary(ClientAudit.Script a, String label, String quest, String place) {
      List<NpcAttackAudioScenario.Beat> active = this.beats.stream().filter(b -> !b.option.isEmpty()).toList();
      if (this.coverage == NpcAttackAudioScenario.Coverage.SEASONAL_SPARS) {
         List<NpcPrepAudio.Dispatch> confirmed = this.emitted
            .stream()
            .filter(
               dispatch -> NpcPrepAudio.seasonalImpact(this.naturalKit, dispatch.option(), dispatch.sound())
                  && this.hits
                     .stream()
                     .anyMatch(hit -> hit.attacker() == dispatch.actor() && hit.victim() == this.player.getId() && hit.tick() == dispatch.tick())
            )
            .toList();
         boolean ok = !active.isEmpty()
            && !confirmed.isEmpty()
            && confirmed.stream().allMatch(dispatch -> this.voices.stream().filter(channel -> NpcPrepAudio.decoded(dispatch, channel)).count() == 1L);
         HageQa.result(a, "ordinary_" + label, ok, quest + " / " + place + "; owned rivals=" + this.wolves.size() + ", contacts=" + confirmed.size());
         this.report
            .put(
               label,
               Map.of(
                  "passed",
                  ok,
                  "quest",
                  quest,
                  "place",
                  place,
                  "kit",
                  this.naturalKit,
                  "hits",
                  List.<NpcAttackAudioScenario.Hit>copyOf(this.hits),
                  "beats",
                  active,
                  "dispatch",
                  List.<NpcPrepAudio.Dispatch>copyOf(this.emitted),
                  "voices",
                  List.<NpcAttackAudioScenario.Voice>copyOf(this.voices)
               )
            );
         this.natural = false;
         this.wolves.clear();
      } else {
         List<NpcAttackAudioScenario.Voice> heard = this.voices
            .stream()
            .filter(
               v -> v.tick >= this.start
                  && !v.relative
                  && v.gain > 0.0F
                  && (
                     this.naturalKit.equals("asta")
                        ? v.sound.contains("greatsword/") || v.sound.contains("/thrust_")
                        : v.sound.contains("wolf_") || v.sound.contains("/bite_") || v.sound.contains("/dodge_")
                  )
                  && active.stream().anyMatch(b -> close(v, b))
            )
            .toList();
         HageQa.result(
            a,
            "ordinary_" + label,
            !active.isEmpty() && !this.hits.isEmpty() && !heard.isEmpty(),
            quest + " / " + place + ", " + this.naturalKit + "=" + this.wolves.size() + ", hits=" + this.hits.size() + ", channels=" + heard.size()
         );
         this.report
            .put(
               label,
               Map.of(
                  "quest",
                  quest,
                  "place",
                  place,
                  "level",
                  CloverStats.stats(this.player).level(),
                  "voices",
                  List.<NpcAttackAudioScenario.Voice>copyOf(this.voices),
                  "attacks",
                  active,
                  "hits",
                  List.<NpcAttackAudioScenario.Hit>copyOf(this.hits)
               )
            );
         this.natural = false;
         this.wolves.clear();
      }
   }

   private static boolean close(NpcAttackAudioScenario.Voice v, NpcAttackAudioScenario.Beat b) {
      return Math.abs(v.tick - b.tick) <= 8L && (v.at().distanceToSqr(b.actor) < 2.25 || v.at().distanceToSqr(b.target) < 2.25);
   }

   private void run(ClientAudit.Script s, NpcAudioTrials.Trial c) {
      String label = c.label();
      s.action(label + "_setup", ANY, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.tidy();
         this.voices.clear();
         this.beats.clear();
         this.hits.clear();
         this.emitted.clear();
         double range = c.range();
         boolean friendly = c.kit().endsWith("_ally");
         p.setGameMode(friendly ? GameType.CREATIVE : GameType.SURVIVAL);
         if (this.coverage == NpcAttackAudioScenario.Coverage.SEASONAL_SPARS) {
            CloverStats.setLevel(p, c.kit().equals("hage_may_asta") ? 7 : 8);
         }

         p.teleportTo(this.stage.x, this.stage.y, this.stage.z - (friendly ? 4 : 0));
         p.setHealth(p.getMaxHealth());
         p.setDeltaMovement(Vec3.ZERO);
         this.actor = body(p, c.kit(), this.stage.add(0.0, 0.0, range));
         this.other = friendly ? body(p, "bandit", this.stage) : null;
         if (this.other != null) {
            this.other.setNoAi(true);
         }

         this.target = (LivingEntity)(friendly ? this.other : p);
         this.actor.setYRot(180.0F);
         this.actor.setYHeadRot(180.0F);
         McBrain brain = (McBrain)((CloverFighter)this.actor).brain();
         this.observing = c.option().startsWith("bolt") || c.option().equals("lash");
         brain.kit().reload(NpcAudioTrials.only(c, this.observing));
         brain.kit().hurtBy(this.target.getUUID());
         if (c.option().equals("cut_loose")) {
            this.ally = NpcAudioReactions.setupRescue(p, this.actor);
         }

         p.lookAt(Anchor.EYES, this.actor.getEyePosition());
         this.start = p.level().getGameTime();
         this.began = -1L;
         this.end = -1L;
         this.acted = this.escaped = this.stopped = this.rescued = false;
         this.trial = c;
         return null;
      }));
      s.waitFor(label + "_motor_window", ANY, 0.0F, 16.0F, mc -> this.end > 0L && mc.level != null && mc.level.getGameTime() >= this.end + 5L);
      s.action(
         label + "_actual_channels",
         ANY,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               List<NpcAttackAudioScenario.Voice> channels = this.voices
                  .stream()
                  .filter(
                     v -> v.tick >= this.start - 6L
                        && !v.relative
                        && v.gain > 0.0F
                        && v.attenuation.equals("LINEAR")
                        && this.beats.stream().anyMatch(b -> close(v, b))
                  )
                  .toList();
               boolean motion = channels.stream().anyMatch(v -> c.motion(v.sound));
               if (this.coverage != NpcAttackAudioScenario.Coverage.ENCOUNTERS && c.mode().equals("interrupt")) {
                  motion = channels.stream().anyMatch(v -> NpcPrepAudio.preparation(c, v.sound));
               }

               List<NpcAttackAudioScenario.Voice> contacts = channels.stream().filter(v -> c.impact(v.sound)).toList();
               boolean realHit = !this.hits.isEmpty();
               boolean contactsCorrect = contacts.stream().allMatch(v -> this.hits.stream().anyMatch(h -> Math.abs(v.tick - h.tick) <= 8L));
               if (c.mode().equals("hit") && !c.contact().isEmpty()) {
                  boolean oncePerCast = c.option().startsWith("bolt") || c.option().equals("lash");
                  contactsCorrect &= contacts.size() == (oncePerCast ? 1 : this.hits.size());
               }

               boolean hageWolf = c.kit().equals("wolf") && !c.option().equals("feint");
               boolean wolfChannels = !hageWolf || channels.stream().filter(v -> v.sound.startsWith("npc/wolf_")).allMatch(v -> v.bus.equals("HOSTILE"));
               if (hageWolf && c.mode().equals("hit")) {
                  String s0$ = c.option();

                  String air = switch (s0$) {
                     case "pounce" -> "/wolf_leap_";
                     case "lunge" -> "/wolf_lunge_rush";
                     default -> "";
                  };
                  if (!air.isEmpty()) {
                     wolfChannels &= channels.stream().filter(v -> v.sound.contains(air)).count() == 1L;
                  }
               }

               boolean var20;
               label149: {
                  label148: {
                     if (this.began >= this.start && motion && contactsCorrect && wolfChannels) {
                        String s0$ = c.mode();
                        switch (s0$) {
                           case "hit":
                              if (realHit && (c.contact().isEmpty() || !contacts.isEmpty())) {
                                 break label148;
                              }
                              break;
                           case "miss":
                           case "evade_cast":
                              if (this.escaped && !realHit && contacts.isEmpty()) {
                                 break label148;
                              }
                              break;
                           case "interrupt":
                              if (this.stopped && !realHit && contacts.isEmpty() && channels.stream().noneMatch(v -> v.sound.contains("/wolf_leap_"))) {
                                 break label148;
                              }
                              break;
                           case "rescue":
                              if (this.rescued) {
                                 break label148;
                              }
                              break;
                           case "double":
                              if (channels.stream().filter(v -> c.motion(v.sound)).map(NpcAttackAudioScenario.Voice::tick).distinct().count() >= 2L) {
                                 break label148;
                              }
                              break;
                           case "parry":
                              if (this.acted) {
                                 break label148;
                              }
                              break;
                           default:
                              break label148;
                        }
                     }

                     var20 = false;
                     break label149;
                  }

                  var20 = true;
               }

               boolean ok = var20;
               if (this.coverage != NpcAttackAudioScenario.Coverage.ENCOUNTERS) {
                  ok &= NpcPrepAudio.complete(c, this.emitted, channels, this.hits);
               }

               HageQa.result(
                  a,
                  label,
                  ok,
                  "motor="
                     + this.began
                     + ", hits="
                     + this.hits.size()
                     + ", channels="
                     + channels.stream().map(NpcAttackAudioScenario.Voice::sound).distinct().toList()
               );
               Map<String, Object> evidence = new LinkedHashMap<>(
                  Map.of(
                     "passed",
                     ok,
                     "start",
                     this.start,
                     "motorStart",
                     this.began,
                     "end",
                     this.end,
                     "beats",
                     List.copyOf(this.beats),
                     "voices",
                     List.copyOf(this.voices),
                     "hits",
                     List.copyOf(this.hits),
                     "escaped",
                     this.escaped,
                     "interrupted",
                     this.stopped,
                     "rescued",
                     this.rescued
                  )
               );
               if (this.coverage != NpcAttackAudioScenario.Coverage.ENCOUNTERS) {
                  evidence.put("dispatch", List.copyOf(this.emitted));
               }

               this.report.put(label, evidence);
               this.trial = null;
               this.tidy();
               return null;
            }
         )
      );
   }

   private void sample() {
      if (this.player != null && this.player.isAlive()) {
         long now = this.player.level().getGameTime();
         if (this.natural) {
            if (this.wolves.isEmpty() || now % 10L == 0L) {
               for (Mob m : this.player
                  .level()
                  .getEntitiesOfClass(
                     Mob.class,
                     this.player.getBoundingBox().inflate(40.0),
                     e -> Combat.claimOf(e).kit().equals(this.naturalKit) && this.player.getUUID().equals(Combat.claimOf(e).owner())
                  )) {
                  if (!this.wolves.contains(m)) {
                     this.wolves.add(m);
                  }
               }
            }

            Mob nearest = null;

            for (Mob w : this.wolves) {
               if (w.isAlive() && ((CloverFighter)w).brain() instanceof McBrain b) {
                  this.capture(now, w, this.player, b);
                  if (this.player.getUUID().equals(b.kit().targetId()) && (nearest == null || w.distanceTo(this.player) < nearest.distanceTo(this.player))) {
                     nearest = w;
                  }
               }
            }

            if (this.coverage == NpcAttackAudioScenario.Coverage.PREPARATIONS && !this.wolves.isEmpty()) {
               Mob boss = this.wolves.getFirst();
               if (boss.isAlive()) {
                  if (!this.found) {
                     this.found = true;
                     this.began = now;
                  }

                  this.player.lookAt(Anchor.EYES, boss.getEyePosition());
                  if (boss.onGround() && now % 5L == 0L && boss.distanceTo(this.player) > 1.8) {
                     Vec3 toward = boss.position().add(this.player.position().subtract(boss.position()).horizontal().normalize().scale(1.45));
                     this.player.teleportTo(toward.x, toward.y, toward.z);
                  }

                  if (this.end <= 0L
                     && (
                        this.emitted
                              .stream()
                              .anyMatch(
                                 e -> e.option().equals("kick")
                                    && e.sound().equals("moves/melee_punch_heavy")
                                    && this.hits.stream().anyMatch(h -> h.attacker() == e.actor() && h.victim() == this.player.getId() && h.tick() == e.tick())
                              )
                           || now - this.began >= 650L
                     )) {
                     this.end = now;
                  }
               } else if (this.found && this.end <= 0L) {
                  this.end = now;
               }
            } else {
               if (nearest != null) {
                  if (!this.found) {
                     this.found = true;
                     this.began = now;
                  }

                  this.player.lookAt(Anchor.EYES, nearest.getEyePosition());
                  if (!this.naturalKit.equals("asta") && this.coverage != NpcAttackAudioScenario.Coverage.SEASONAL_SPARS) {
                     if (now - this.began >= 100L && (!this.hits.isEmpty() || now - this.began >= 195L)) {
                        this.end = now;
                     }
                  } else {
                     if (nearest.onGround() && nearest.distanceTo(this.player) > 2.3 && now % 10L == 0L) {
                        Vec3 beside = nearest.position().add(this.player.position().subtract(nearest.position()).horizontal().normalize().scale(1.7));
                        this.player.teleportTo(beside.x, beside.y, beside.z);
                     }

                     if (this.coverage == NpcAttackAudioScenario.Coverage.SEASONAL_SPARS
                        ? this.hits.isEmpty() || now < this.hits.getFirst().tick() + 20L
                        : !this.voices.stream().anyMatch(v -> v.sound.contains("greatsword/hit"))) {
                        if (now - this.began >= 420L) {
                           this.end = now;
                        }
                     } else {
                        this.end = now;
                     }
                  }
               }
            }
         } else {
            NpcAudioTrials.Trial c = this.trial;
            if (c != null && this.actor != null && this.actor instanceof CloverFighter f && f.brain() instanceof McBrain bx) {
               if (this.observing && now - this.start >= 32L) {
                  bx.kit().reload(NpcAudioTrials.only(c, false));
                  this.observing = false;
               }

               KitBrain.View v = bx.kit().view();
               this.capture(now, this.actor, this.target, bx);
               if (c.option().equals(v.option())) {
                  if (this.began < 0L) {
                     this.began = now;
                  }

                  if (v.phase() != null && v.phase().name().equals("WINDUP") && v.phaseTick() >= 1) {
                     boolean sidestep = c.mode().equals("miss") || c.mode().equals("evade_cast") && v.phaseTick() >= v.windup() - 2;
                     if (sidestep && !this.escaped) {
                        this.target.teleportTo(this.stage.x + 11.0, this.stage.y, this.stage.z);
                        this.escaped = true;
                     } else if (c.mode().equals("interrupt") && !this.stopped) {
                        if (this.coverage != NpcAttackAudioScenario.Coverage.ENCOUNTERS) {
                           FighterKits.interruptAttack(this.actor);
                           this.stopped = !c.option().equals(bx.kit().view().option());
                        } else {
                           this.stopped = HitStun.stun(this.actor, 40);
                        }
                     }
                  }

                  if (c.mode().equals("parry") && HitStun.parrying(this.actor) && !this.acted) {
                     NpcAudioReactions.tryParry(this.player, this.actor);
                     this.acted = true;
                  }
               }

               if (this.ally != null && this.began >= 0L && now - this.began < 35L && !Binds.isBound(this.ally)) {
                  this.rescued = true;
               }

               if (this.end < 0L && (now - this.start >= 185L || this.began >= 0L && now - this.began >= c.window())) {
                  this.end = now;
                  this.actor.setNoAi(true);
               }
            }
         }
      }
   }

   private void capture(long now, Mob m, LivingEntity victim, McBrain b) {
      KitBrain.View v = b.kit().view();
      this.beats
         .add(
            new NpcAttackAudioScenario.Beat(
               now, m.getId(), v.option(), String.valueOf(v.phase()), m.position(), victim.position(), v.seen() == null ? null : v.seen().pos()
            )
         );
   }

   private static Mob body(ServerPlayer p, String kit, Vec3 where) {
      Mob m = FighterKits.spawn(p.level(), kit, where, 180.0F);

      int level = switch (kit) {
         case "hage_may_asta" -> 5;
         case "hage_trial_knight" -> 8;
         default -> 7;
      };
      if (m != null && FighterKits.attach(m, kit, level, p.getUUID(), "", null, false)) {
         return m;
      } else {
         throw new IllegalStateException("Missing fighter " + kit);
      }
   }

   private void tidy() {
      if (this.actor != null) {
         this.actor.discard();
      }

      if (this.other != null) {
         this.other.discard();
      }

      if (this.ally != null) {
         this.ally.discard();
      }

      this.actor = this.other = this.ally = null;
   }

   private record Beat(long tick, int entity, String option, String phase, Vec3 actor, Vec3 target, Vec3 perceivedTarget) {
   }

   public static enum Coverage {
      ENCOUNTERS,
      PREPARATIONS,
      SEASONAL_SPARS;
   }

   record Hit(long tick, int attacker, int victim, float damage) {
   }

   record Voice(long tick, String sound, String bus, String attenuation, boolean relative, double x, double y, double z, float gain, float pitch) {
      Vec3 at() {
         return new Vec3(this.x, this.y, this.z);
      }
   }
}
