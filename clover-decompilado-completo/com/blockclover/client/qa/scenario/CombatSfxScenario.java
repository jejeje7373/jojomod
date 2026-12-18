package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientGreatswordSounds;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.vfx.CloverFlankEchoes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMovePickRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.MovePicks;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class CombatSfxScenario implements ClientQaScenario {
   private final boolean slamOnly;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SWORD = "asta_demon_slayer_sword";
   private static final String SLAM = "asta_demon_slayer_leap_slam";
   private static final String FLANK = "asta_demon_slayer_flank_lunge";
   private static final List<String> PUNCHES = List.of("brawl_jab_hit", "brawl_cross_hit", "brawl_hook_hit", "brawl_kick_hit", "brawl_overhand_hit");
   private static final int SPOT = 752;
   private final Map<String, Integer> heard = new ConcurrentHashMap<>();
   private final List<ClientGreatswordSounds.Played> played = new CopyOnWriteArrayList<>();
   private final Map<String, Float> pitches = new ConcurrentHashMap<>();
   private final Set<SoundInstance> trackedHawks = ConcurrentHashMap.newKeySet();
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private final Consumer<PlaySoundSourceEvent> listen = e -> {
      Identifier id = e.getSound().getIdentifier();
      if ("blockclover".equals(id.getNamespace()) && id.equals(e.getSound().getSound().getLocation())) {
         this.pitches.put(id.getPath(), e.getSound().getPitch());
         this.heard.merge(id.getPath(), 1, Integer::sum);
         if (id.getPath().equals("moves/yuno_swift_white_hawk") && e.getSound().getSource() == SoundSource.NEUTRAL) {
            this.trackedHawks.add(e.getSound());
         }
      }
   };
   private ClientAudit.Script script;
   private Vec3 arena;
   private Vec3 oldPosition;
   private ServerLevel oldLevel;
   private GameType oldMode;
   private boolean oldFlying;
   private Difficulty oldDifficulty;
   private float oldHealth;
   private float oldYaw;
   private float oldPitch;
   private MovePicks oldPicks;
   private ItemStack oldHand;
   private Mob dummy;
   private Mob brawler;
   private volatile int brawlerHits;
   private Mob interrupted;
   private Mob continuing;
   private long windStart;
   private long lateStart;
   private boolean forcedChunk;
   private CloverBeast boar;
   private int drawTicks;
   private CameraType oldCamera;
   private volatile long due;
   private final Consumer<Post> watchBrawler = e -> {
      if (this.brawler != null && e.getEntity() instanceof ServerPlayer && e.getSource().getEntity() == this.brawler && e.getInflictedDamage() > 0.0F) {
         CloverComboService.Running run = CloverComboService.running(this.brawler);
         if (run != null && "basic_brawl".equals(run.comboId())) {
            this.brawlerHits++;
         }
      }
   };

   public CombatSfxScenario() {
      this(false);
   }

   public CombatSfxScenario(boolean slamOnly) {
      this.slamOnly = slamOnly;
   }

   @Override
   public String description() {
      return this.slamOnly
         ? "Decoded takeoff, sword and landing sounds during Asta's Leap Slam"
         : "Native playback of three Yuno spells, the Demon-Slayer draw, two pages, the drawn sword's five-strike cues, and boar combat";
   }

   @Override
   public void build(ClientAudit.Script steps) {
      HageQa.allPages(steps);
      this.script = steps;
      steps.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      steps.action("respawn_if_needed", ClientAudit.AnyScreen.class, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      steps.action("listen_to_decoded_buffers", GAME, 0.0F, (mc, s) -> {
         this.drawTicks = CloverMoveDef.load("asta_demon_slayer_sword").mode().hold();
         this.oldCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS, SoundSource.NEUTRAL, SoundSource.HOSTILE)) {
            OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
            this.volumes.put(bus, (Double)knob.get());
            knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
         }

         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.listen);
         NeoForge.EVENT_BUS.addListener(Post.class, this.watchBrawler);
      });
      this.server("stage", p -> {
         this.oldLevel = p.level();
         this.oldPosition = p.position();
         this.oldMode = p.gameMode.getGameModeForPlayer();
         this.oldFlying = p.getAbilities().flying;
         this.oldHealth = p.getHealth();
         this.oldYaw = p.getYRot();
         this.oldPitch = p.getXRot();
         this.oldHand = p.getMainHandItem().copy();
         this.oldPicks = (MovePicks)p.getData(CloverAttachments.MOVE_PICKS);
         MinecraftServer server = this.oldLevel.getServer();
         this.oldDifficulty = server.getWorldData().getDifficulty();
         server.setDifficulty(Difficulty.NORMAL, true);
         ServerLevel flat = server.overworld();
         int y = flat.getChunk(47, 47).getHeight(Types.MOTION_BLOCKING, 752, 752) + 1;
         this.arena = new Vec3(752.5, y, 752.5);
         p.setGameMode(GameType.CREATIVE);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.teleportTo(flat, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
      });
      steps.waitFor("arena_loaded", GAME, 0.0F, 15.0F, mc -> mc.player.position().distanceToSqr(this.arena) < 2.0 && mc.player.onGround());
      if (!this.slamOnly) {
         for (String spell : List.of("yuno_swift_white_hawk", "yuno_towering_tornado", "yuno_wind_blades_shower")) {
            this.cast(spell, spell, 0.0, spell);
         }

         this.windTracking();
      }

      this.server("draw_sword", p -> {
         this.heard.clear();
         hold(p, "asta_demon_slayer_sword");
         CloverModeService.keyToggle(p);
         require(CloverModeService.in(p, "asta_demon_slayer_sword"), "five-leaf mode did not start");
         this.due = p.level().getGameTime() + this.drawTicks + 4L;
      });
      this.endOf("draw");
      this.checkMoves("draw", "asta_draw_emerge", "asta_draw_pull", "asta_draw_clear", "asta_draw_throw");
      this.cast(
         "leap_slam",
         "asta_demon_slayer_leap_slam",
         0.0,
         "asta_slam_load",
         "asta_slam_push",
         "asta_slam_windup",
         "asta_slam_fall",
         "asta_slam_landing",
         "asta_slam_impact"
      );
      steps.check("leap_slam_has_no_jump_grunt", GAME, 0.0F, mc -> this.count("moves/asta_slam_effort") == 0);
      if (this.slamOnly) {
         this.server("sheathe_sword", CloverModeService::keyToggle);
      } else {
         this.remainingCombat(steps);
      }

      this.restore(steps);
   }

   private void remainingCombat(ClientAudit.Script steps) {
      steps.action("aim_from_eye", GAME, 0.0F, (mc, s) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      this.server(
         "flank_without_target",
         p -> {
            this.stage(p, 0.0);
            CloverGrimoires.Book book = hold(p, "asta_demon_slayer_flank_lunge");
            require(
               CloverPages.pick(p, book.moves().indexOf(book.page("asta_demon_slayer_flank_lunge"))) == CloverMovePickRules.Refusal.NONE, "flank pick refused"
            );
            require(!CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, book), "flank accepted without a target");
            this.due = p.level().getGameTime() + book.page("asta_demon_slayer_flank_lunge").endTick() + 4L;
         }
      );
      this.endOf("empty_flank");
      steps.check("empty_flank_is_quiet", GAME, 0.0F, mc -> this.count("moves/asta_flank_launch") + this.count("moves/asta_flank_plant") == 0);
      this.cast("flank", "asta_demon_slayer_flank_lunge", 4.7, "asta_flank_raise", "asta_flank_launch", "asta_flank_air", "asta_flank_plant");
      this.greatswordChain();
      this.server("wild_boar", p -> {
         this.clearTarget();
         this.position(p);
         CloverModeService.keyToggle(p);
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setGameMode(GameType.SURVIVAL);
         p.setHealth(p.getMaxHealth());
         this.heard.clear();
         this.boar = CloverNpcs.spawnBeast(p.level(), (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), this.arena.add(0.0, 0.0, 9.5), 180.0F, true);
         FighterKits.attach(this.boar, "boar", 3, p.getUUID());
      });
      steps.waitFor(
         "boar_charges_and_recovers",
         GAME,
         0.0F,
         35.0F,
         mc -> this.count("boar/boar_alert") > 0 && this.boarFamily("charge") && this.count("boar/boar_recover") > 0
      );
      steps.action("charge_and_hoof_sources", GAME, 0.0F, (mc, s) -> {
         boolean hoof = IntStream.rangeClosed(1, 6).anyMatch(i -> this.count("boar/boar_hoof_" + i) > 0);
         boolean outcome = this.boarFamily("impact") || this.count("boar/boar_skid") > 0;
         HageQa.result(s, "gait_and_resolved_charge", hoof && outcome, new TreeMap<>(this.heard).toString());
      });
      this.server("strike_boar", p -> {
         float before = this.boar.getHealth();
         this.boar.hurtServer(p.level(), p.damageSources().playerAttack(p), 3.0F);
         require(this.boar.getHealth() < before, "boar did not take incoming damage");
      });
      steps.waitFor("struck_and_hurt_sources", GAME, 0.0F, 6.0F, mc -> this.boarFamily("struck") && this.boarFamily("hurt"));
      steps.action("boar_playback", GAME, 0.0F, (mc, s) -> s.log("boar audio channels " + new TreeMap<String, Integer>(this.heard)));
      this.server("matriarch_fatal_blow", p -> {
         this.boar.discard();
         this.heard.clear();
         this.pitches.clear();
         this.boar = CloverNpcs.spawnBeast(p.level(), (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), p.position().add(2.0, 0.0, 0.0), 180.0F, true);
         require(FighterKits.attach(this.boar, "boar_matriarch", 3, p.getUUID()), "matriarch kit refused");
         this.boar.hurtServer(p.level(), p.damageSources().playerAttack(p), this.boar.getMaxHealth() * 4.0F);
         require(!this.boar.isAlive(), "matriarch survived lethal test damage");
      });
      steps.waitFor("matriarch_struck_and_death", GAME, 0.0F, 6.0F, mc -> this.boarFamily("struck") && this.boarFamily("hurt"));
      steps.action(
         "matriarch_real_channel_pitch",
         GAME,
         0.0F,
         (mc, s) -> HageQa.result(
            s,
            "heavy_death_voice_and_contact",
            Math.abs(this.pitches.getOrDefault("boar/boar_struck", 0.0F) - 0.87F) < 0.001F
               && Math.abs(this.pitches.getOrDefault("boar/boar_hurt", 0.0F) - 0.7656F) < 0.001F,
            new TreeMap<>(this.pitches).toString()
         )
      );
      this.fists(0, false);

      for (int step = 0; step < PUNCHES.size(); step++) {
         this.fists(step, true);
      }

      this.server("bandit_brawler", p -> {
         this.stage(p, 0.0);
         p.setHealth(p.getMaxHealth());
         this.brawler = CloverNpcs.spawnPerson(p.level(), "", this.arena.add(0.0, 0.0, 1.6), 180.0F, true);
         require(this.brawler != null && FighterKits.attach(this.brawler, "bandit", 1, p.getUUID()), "bandit kit refused");
      });
      steps.waitFor("npc_brawl_contact", GAME, 0.0F, 28.0F, mc -> this.brawlerHits > 0 && this.fistContacts() > 0 && this.count("moves/brawl_swing") > 0);
      steps.action(
         "npc_brawl_channels",
         GAME,
         0.0F,
         (mc, s) -> s.log("bandit basic brawl, damage events " + this.brawlerHits + ", audio channels " + new TreeMap<String, Integer>(this.heard))
      );
   }

   private void restore(ClientAudit.Script steps) {
      this.server("restore_player", p -> {
         if (this.boar != null) {
            this.boar.discard();
         }

         if (this.brawler != null) {
            this.brawler.discard();
         }

         this.clearWindCasters();
         this.clearTarget();
         p.setData(CloverAttachments.MOVE_PICKS, this.oldPicks);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.oldHand);
         p.setGameMode(this.oldMode);
         p.getAbilities().flying = this.oldFlying;
         p.onUpdateAbilities();
         p.setHealth(this.oldHealth);
         p.teleportTo(this.oldLevel, this.oldPosition.x, this.oldPosition.y, this.oldPosition.z, Set.of(), this.oldYaw, this.oldPitch, true);
         p.level().getServer().setDifficulty(this.oldDifficulty, true);
      });
      steps.action("restore_audio", GAME, 0.0F, (mc, s) -> {
         NeoForge.EVENT_BUS.unregister(this.listen);
         NeoForge.EVENT_BUS.unregister(this.watchBrawler);
         mc.options.setCameraType(this.oldCamera);
         this.volumes.forEach((bus, volume) -> mc.options.getSoundSourceOptionInstance(bus).set(volume));
      });
      steps.done(GAME, 0.0F);
   }

   private void windTracking() {
      String hawk = "yuno_swift_white_hawk";
      this.server("two_wind_casters", p -> {
         this.interrupted = this.target(p, -3.0, 3.0);
         this.continuing = this.target(p, 3.0, 3.0);
         ChunkPos chunk = this.interrupted.chunkPosition();
         this.forcedChunk = p.level().setChunkForced(chunk.x(), chunk.z(), true);
         this.heard.clear();
      });
      this.script
         .waitFor(
            "both_casters_tracked",
            GAME,
            0.0F,
            8.0F,
            mc -> mc.level.getEntity(this.interrupted.getId()) != null && mc.level.getEntity(this.continuing.getId()) != null
         );
      this.server("simultaneous_observed_casts", p -> {
         this.windStart = p.level().getGameTime();

         for (Mob caster : List.of(this.interrupted, this.continuing)) {
            require(CloverCastService.tryCastNpc(caster, hawk, () -> this.arena.add(0.0, 2.0, 14.0)), "NPC cast refused");
         }
      });
      this.script
         .waitFor(
            "two_real_hawk_channels",
            GAME,
            0.0F,
            5.0F,
            mc -> this.count("moves/" + hawk) == 2
               && this.trackedHawks.size() == 2
               && ClientCasts.masterActive(this.interrupted.getId(), this.windStart)
               && ClientCasts.masterActive(this.continuing.getId(), this.windStart)
         );
      this.server("interrupt_first_caster", p -> require(CloverCastService.cancel(this.interrupted), "prelaunch cancellation refused"));
      this.script
         .waitFor(
            "only_one_caster_interrupted",
            GAME,
            0.0F,
            3.0F,
            mc -> !ClientCasts.masterActive(this.interrupted.getId(), this.windStart)
               && ClientCasts.masterActive(this.continuing.getId(), this.windStart)
               && this.trackedHawks.stream().filter(mc.getSoundManager()::isActive).count() == 1L
         );
      this.server("leave_tracking_range", p -> {
         CloverCastService.cancel(this.continuing);
         p.teleportTo(p.level(), this.arena.x + 256.0, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
      });
      this.script.waitFor("untracked", GAME, 0.0F, 12.0F, mc -> mc.level.getEntity(this.interrupted.getId()) == null);
      this.server("cast_before_observer_returns", p -> {
         this.heard.clear();
         this.lateStart = p.level().getGameTime();
         require(CloverCastService.tryCastNpc(this.interrupted, hawk, () -> this.arena.add(0.0, 2.0, 14.0)), "late-tracked NPC cast refused");
         this.position(p);
      });
      this.script.waitFor("joined_running_visual", GAME, 0.0F, 6.0F, mc -> ClientCasts.current(this.interrupted.getId(), this.lateStart, hawk) != null);
      this.script
         .check(
            "tracking_does_not_replay_opening",
            GAME,
            0.25F,
            mc -> this.count("moves/" + hawk) == 0 && !ClientCasts.masterActive(this.interrupted.getId(), this.lateStart)
         );
      this.server("clear_wind_casters", p -> this.clearWindCasters());
   }

   private void fists(int step, boolean target) {
      String name = target ? "player_" + PUNCHES.get(step) : "player_fists_whiff";
      this.server(name, p -> {
         this.stage(p, target ? 1.4 : 0.0);
         hold(p, "hage_three_leaf_mana_bolt");
         if (step == 0) {
            CloverComboService.swing(p);
         } else {
            CloverComboService.play(p, "basic_brawl", step);
         }

         CloverComboService.Running run = CloverComboService.running(p);
         require(run != null && "basic_brawl".equals(run.comboId()) && run.step() == step, "grimoire Basic Brawl step refused");
         this.due = run.startTick() + CloverComboDef.get("basic_brawl").step(step).length() + 6L;
      });
      this.endOf(name);
      this.script
         .action(
            name + "_sources",
            GAME,
            0.0F,
            (mc, s) -> HageQa.result(
               s,
               name,
               this.count("moves/brawl_swing") == 1 && this.fistContacts() == (target ? 1 : 0) && this.count("moves/" + PUNCHES.get(step)) == (target ? 1 : 0),
               new TreeMap<>(this.heard).toString()
            )
         );
      if (target) {
         this.checkDamage(name);
      }
   }

   private int fistContacts() {
      return PUNCHES.stream().mapToInt(key -> this.count("moves/" + key)).sum();
   }

   private void clearWindCasters() {
      if (this.interrupted != null) {
         if (this.forcedChunk && this.interrupted.level() instanceof ServerLevel flat) {
            ChunkPos chunk = this.interrupted.chunkPosition();
            flat.setChunkForced(chunk.x(), chunk.z(), false);
         }

         this.interrupted.discard();
         this.interrupted = null;
      }

      if (this.continuing != null) {
         this.continuing.discard();
      }

      this.continuing = null;
   }

   private void cast(String name, String id, double distance, String... cues) {
      this.server(name + "_cast", p -> {
         this.stage(p, distance);
         CloverGrimoires.Book book = hold(p, id);
         CloverGrimoires.Move move = book.page(id);
         require(CloverPages.pick(p, book.moves().indexOf(move)) == CloverMovePickRules.Refusal.NONE, "page refused: " + id);
         require(CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, book), "cast refused: " + id);
         this.due = p.level().getGameTime() + move.endTick() + 6L;
      });
      if (id.equals("asta_demon_slayer_flank_lunge")) {
         this.script.action("flank_chase_view", GAME, 0.0F, (mc, s) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
         this.script.waitFor("flank_trail_on_frame", GAME, 0.0F, 3.0F, mc -> CloverFlankEchoes.drawn() > 0);
         this.script.capture("flank_trail", GAME, 0.0F);
      }

      this.endOf(name);
      this.checkMoves(name, cues);
      if (id.equals("asta_demon_slayer_flank_lunge")) {
         this.server(
            "flank_ends_beside_target",
            p -> require(
               Math.abs(p.getX() - this.arena.x) > 0.75 && p.getZ() - this.arena.z > distance - 1.0 && this.dummy.getHealth() == this.dummy.getMaxHealth(),
               "expected sideways travel beside an unharmed target, ended at " + p.position()
            )
         );
      }
   }

   private void greatswordChain() {
      this.server("greatsword_stage", p -> this.stage(p, 0.0));
      this.script.waitFor("greatsword_drawn", GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.combatStance(mc.player));
      this.script.action("greatsword_first_click", GAME, 0.2F, (mc, s) -> {
         this.played.clear();
         int self = mc.player.getId();
         ClientGreatswordSounds.observe(p -> {
            if (p.entityId() == self) {
               this.played.add(p);
            }
         });
         KeyMapping.click(mc.options.keyAttack.getKey());
      });

      for (int i = 0; i < ComboOneChain.COUNT; i++) {
         int index = i;
         this.script.waitFor("greatsword_strike_" + (i + 1), GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() == index);
         if (i + 1 < ComboOneChain.COUNT) {
            this.script.action("greatsword_click_" + (i + 2), GAME, 0.0F, (mc, s) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         }
      }

      this.script.waitFor("greatsword_finisher_done", GAME, 0.0F, 7.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.script
         .action(
            "greatsword_cues",
            GAME,
            0.3F,
            (mc, s) -> {
               ClientGreatswordSounds.observe(null);

               for (int ix = 0; ix < ComboOneChain.COUNT; ix++) {
                  int number = ix + 1;
                  List<String> expected = GreatswordCues.strike(ix).airs().stream().map(GreatswordCues.Cue::sound).toList();
                  List<String> whooshes = this.played
                     .stream()
                     .filter(p -> p.strike() == number && p.kind().equals("whoosh"))
                     .map(ClientGreatswordSounds.Played::soundId)
                     .toList();
                  HageQa.result(s, "greatsword_strike_" + number + "_whooshes", whooshes.equals(expected), "played " + whooshes + ", expected " + expected);
               }

               HageQa.result(
                  s,
                  "greatsword_whiff_has_no_hit",
                  this.played.stream().noneMatch(p -> p.kind().equals("hit")),
                  this.played.stream().map(p -> p.strike() + ":" + p.kind() + ":" + p.soundId()).toList().toString()
               );
            }
         );
   }

   private void stage(ServerPlayer p, double distance) {
      this.clearTarget();
      this.position(p);
      this.heard.clear();
      if (!(distance <= 0.0)) {
         this.dummy = this.target(p, 0.0, distance);
      }
   }

   private Mob target(ServerPlayer p, double x, double forward) {
      Mob mob = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
      mob.setHealth(200.0F);
      mob.snapTo(this.arena.x + x, this.arena.y, this.arena.z + forward, 180.0F, 0.0F);
      p.level().addFreshEntity(mob);
      return mob;
   }

   private void clearTarget() {
      if (this.dummy != null) {
         this.dummy.discard();
      }

      this.dummy = null;
   }

   private void position(ServerPlayer p) {
      p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private static CloverGrimoires.Book hold(ServerPlayer player, String move) {
      CloverGrimoireItem item = CloverItems.GRIMOIRES
         .stream()
         .map(entry -> (CloverGrimoireItem)entry.get())
         .filter(i -> move.equals(i.book().mode()) || i.book().page(move) != null)
         .findFirst()
         .orElseThrow();
      player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
      return item.book();
   }

   private void server(String name, Consumer<ServerPlayer> run) {
      this.script.action(name, GAME, 0.0F, (mc, s) -> {
         try {
            HageQa.onServer(mc, p -> {
               run.accept(p);
               return true;
            });
         } catch (ExecutionException var5) {
            s.fail(name + ": " + var5.getCause());
         }
      });
   }

   private void endOf(String name) {
      this.script.waitFor(name + "_finished", GAME, 0.0F, 18.0F, mc -> mc.level.getGameTime() >= this.due);
   }

   private void checkMoves(String name, String... expected) {
      this.script
         .action(
            name + "_audio",
            GAME,
            0.0F,
            (mc, s) -> HageQa.result(
               s, name + "_sources", List.of(expected).stream().allMatch(key -> this.count("moves/" + key) == 1), new TreeMap<>(this.heard).toString()
            )
         );
   }

   private void checkDamage(String name) {
      this.server(
         name + "_damage", p -> require(this.dummy != null && this.dummy.getHealth() < this.dummy.getMaxHealth(), name + " played without damaging the target")
      );
   }

   private boolean boarFamily(String key) {
      return this.count("boar/boar_" + key) + this.count("boar/boar_" + key + "_2") > 0;
   }

   private int count(String key) {
      return this.heard.getOrDefault(key, 0);
   }

   private static void require(boolean success, String failure) {
      if (!success) {
         throw new IllegalStateException(failure);
      }
   }
}
