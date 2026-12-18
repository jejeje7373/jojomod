package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientGreatswordSounds;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.npc.PersonMotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.FootstepSurfaceRules;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket.Pos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent.Post;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class HumanoidFootstepsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X = 872;
   private static final int Z = 824;
   private static final JsonObject CLIPS = sheet("movement_sfx").getAsJsonObject("clips");
   private final List<HumanoidFootstepsScenario.Heard> channels = new CopyOnWriteArrayList<>();
   private final List<ClientGreatswordSounds.Played> steps = new ArrayList<>();
   private final List<HumanoidFootstepsScenario.TimedStep> awaitingDraw = new ArrayList<>();
   private final List<HumanoidFootstepsScenario.TimedStep> cameraPlants = new ArrayList<>();
   private HumanoidFootstepsScenario.TimedStep lastLoopPlant;
   private final Set<String> firstPersonFeet = new HashSet<>();
   private boolean checkingCamera;
   private boolean hiddenBody;
   private int hiddenBodyDraws;
   private int returnAt;
   private long sleeveDraws;
   private final Map<BlockPos, BlockState> stage = new HashMap<>();
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private final Set<String> visibleClips = new HashSet<>();
   private int actor;
   private int floor;
   private int alignedDraws;
   private int whileCasting;
   private int quietSteps;
   private int quietSounds;
   private int offscreenSteps;
   private long lastPersonDraw;
   private long turnedAway;
   private Vec3 planted;
   private double worstClockError;
   private volatile boolean recording;
   private volatile int walker = -1;
   private volatile boolean drivePerson;
   private boolean fighterTrial;
   private RemotePlayer peer;
   private boolean battle;
   private boolean flying;
   private CameraType camera;
   private CloverPlayerGrimoire books;
   private GameType mode;
   private Vec3 home;
   private ResourceKey<Level> dimension;
   private float yaw;
   private float pitch;
   private double mana;
   private ItemStack hand;

   @Override
   public String description() {
      return "Compare audible material footsteps against the source contact sheet during ordinary, spell, sword and NPC walking";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.action("stage_grass_and_stone_tracks", GAME, 0.3F, this::stage);
      s.waitFor(
         "ordinary_player_grounded",
         GAME,
         0.5F,
         10.0F,
         mc -> mc.player.onGround() && CloverPlayerGrimoire.equipped(mc.player) == null && Math.abs(mc.player.getX() - 872.0 - 0.5) < 0.2
      );
      this.walk(s, "ordinary_grass", false, false, false);
      s.action("move_to_stone_lane", GAME, 0.0F, (mc, a) -> this.teleport(mc, 879.5, 824.5));
      s.waitFor("stone_loaded", GAME, 0.3F, 5.0F, mc -> mc.level.getBlockState(mc.player.blockPosition().below()).is(Blocks.STONE));
      this.walk(s, "ordinary_stone", false, true, false);
      s.action("bind_magna_and_return_to_grass", GAME, 0.0F, (mc, a) -> {
         this.teleport(mc, 872.5, 824.5);
         HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            return null;
         });
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor(
         "magna_slots_open",
         GAME,
         0.4F,
         10.0F,
         mc -> CloverPlayerGrimoire.is(mc.player, "magna") && BattleMode.bookBar() && BattleMode.bar() != null && BattleMode.bar().open() >= 6
      );
      this.walk(s, "magna_strafe_and_fireball", true, false, false);
      s.action("press_strafe_and_grand_slam", GAME, 0.0F, (mc, a) -> {
         this.begin(mc.player.getId());
         mc.options.keyRight.setDown(true);
         HageQa.castPage(mc, "magna_grand_slam");
      });
      s.waitFor(
         "grand_slam_planted", GAME, 0.0F, 6.0F, mc -> slamAge(mc) >= 15L && slamAge(mc) < 25L && mc.player.getDeltaMovement().horizontalDistance() < 0.015
      );
      s.action("count_while_input_is_rooted", GAME, 0.0F, (mc, a) -> {
         this.quietSteps = this.steps.size();
         this.planted = mc.player.position();
      });
      s.waitFor("still_holding_strafe_near_release", GAME, 0.0F, 3.0F, mc -> slamAge(mc) >= 29L && slamAge(mc) < 34L);
      s.action(
         "verify_no_plants_during_root",
         GAME,
         0.0F,
         (mc, a) -> {
            double drift = mc.player.position().subtract(this.planted).horizontalDistance();
            HageQa.result(
               a,
               "rooted_with_strafe_held_is_silent",
               mc.options.keyRight.isDown() && drift < 0.05 && this.quietSteps == this.steps.size(),
               "horizontal movement " + drift + " blocks, extra footfalls " + (this.steps.size() - this.quietSteps)
            );
            mc.options.keyRight.setDown(false);
            this.recording = false;
         }
      );
      s.waitFor("grand_slam_released", GAME, 0.2F, 8.0F, mc -> slamAge(mc) < 0L);
      s.action("draw_asta_greatsword", GAME, 0.0F, (mc, a) -> {
         this.teleport(mc, 872.5, 824.5);
         HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            p.getCooldowns().removeCooldown(CloverItems.GRIMOIRE_COOLDOWN.orElseThrow());
            if (!CloverModeService.in(p, "asta_demon_slayer_sword")) {
               CloverModeService.keyToggle(p);
            }

            return null;
         });
      });
      s.waitFor("greatsword_mode_ready", GAME, 0.5F, 8.0F, mc -> CloverUnrealSword.held(mc.player));
      this.walk(s, "greatsword", false, false, true);
      s.action(
         "watch_walking_person",
         GAME,
         0.0F,
         (mc, a) -> {
            this.teleport(mc, 872.5, 812.5);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            this.walker = HageQa.onServer(
               mc, p -> Objects.requireNonNull(CloverNpcs.spawnPerson(p.level(), "lily", new Vec3(863.5, this.floor, 820.5), -90.0F, true)).getId()
            );
            this.drivePerson = true;
            this.begin(this.walker);
         }
      );
      s.waitFor(
         "person_walks_on_visible_native_gait",
         GAME,
         0.0F,
         12.0F,
         mc -> this.loopSteps() >= 4L && this.visibleClips.stream().anyMatch(id -> id.contains("loop"))
      );
      s.action("look_away_from_walking_person", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(180.0F);
         mc.player.yRotO = 180.0F;
         this.turnedAway = mc.level.getGameTime();
      });
      s.waitFor("contacts_after_person_left_camera", GAME, 0.0F, 6.0F, mc -> this.offscreenSteps >= 2);
      s.action("stop_person", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.drivePerson = false;
         if (p.level().getEntity(this.walker) instanceof CloverPerson person) {
            person.setNoAi(true);
            person.setDeltaMovement(Vec3.ZERO);
         }

         return null;
      }));
      s.action("check_person_world_sound_channels", GAME, 0.6F, (mc, a) -> {
         this.verify(a, "nearby_person", false, false, true);
         this.recording = false;
      });
      s.action("set_engaged_fighter_stance", GAME, 0.1F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.yRotO = 0.0F;
         HageQa.onServer(mc, p -> {
            CloverPerson person = (CloverPerson)p.level().getEntity(this.walker);
            person.teleportTo(863.5, this.floor, 820.5);
            person.setData(CloverAttachments.FIGHTER_STANCE, FighterStance.IDLE.engaged(true));
            return null;
         });
      });
      s.waitFor(
         "engaged_stance_arrived",
         GAME,
         0.4F,
         5.0F,
         mc -> mc.level.getEntity(this.walker) instanceof CloverPerson p
            && FighterStance.IDLE.engaged(true).equals(p.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE))
      );
      s.action("walk_in_engaged_stance", GAME, 0.15F, (mc, a) -> {
         this.fighterTrial = true;
         this.begin(this.walker);
         HageQa.onServer(mc, p -> {
            ((CloverPerson)p.level().getEntity(this.walker)).setNoAi(false);
            return null;
         });
         this.drivePerson = true;
      });
      s.waitFor(
         "fighter_feet_use_combat_gait",
         GAME,
         0.0F,
         8.0F,
         mc -> this.loopSteps() >= 4L && this.alignedDraws >= 3 && this.visibleClips.stream().anyMatch(id -> id.contains("combat") && id.contains("loop"))
      );
      s.action("dismiss_fighter", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.level().getEntity(this.walker).discard();
         this.walker = -1;
         this.drivePerson = false;
         return null;
      }));
      s.action("verify_fighter_stance_clocks", GAME, 0.6F, (mc, a) -> {
         this.verify(a, "engaged_fighter", false, false, true);
         this.recording = this.fighterTrial = false;
      });
      s.action("start_tracked_remote_player", GAME, 0.1F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.yRotO = 0.0F;
         this.peer = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "FootstepQA"));
         int id = 1100001;

         while (mc.level.getEntity(id) != null) {
            id++;
         }

         this.peer.setId(id);
         this.peer.snapTo(863.5, this.floor, 820.5, -90.0F, 0.0F);
         this.peer.syncPacketPositionCodec(this.peer.getX(), this.peer.getY(), this.peer.getZ());
         this.peer.setOnGround(true);
         mc.level.addEntity(this.peer);
         this.begin(id);
      });
      s.waitFor(
         "moving_remote_player_footfalls", GAME, 0.0F, 8.0F, mc -> this.loopSteps() >= 4L && this.visibleClips.stream().anyMatch(id -> id.contains("loop"))
      );
      s.action("remote_player_leaves_tracking_range", GAME, 0.0F, (mc, a) -> {
         this.peer.discard();
         this.peer = null;
      });
      s.action("verify_remote_player_positional_steps", GAME, 0.6F, (mc, a) -> {
         this.verify(a, "remote_player", false, false, true);
         this.recording = false;
      });
      s.action("restore_tracks_equipment_and_options", GAME, 0.0F, this::restore);
      s.done(GAME, 0.1F);
   }

   private void walk(ClientAudit.Script s, String label, boolean cast, boolean stone, boolean sword) {
      s.action("start_" + label, GAME, 0.0F, (mc, a) -> {
         this.begin(mc.player.getId());
         (cast ? mc.options.keyRight : mc.options.keyUp).setDown(true);
      });
      s.waitFor(label + "_alternating_walk", GAME, 0.0F, 8.0F, mc -> this.loopSteps() >= 4L);
      if (label.equals("ordinary_grass")) {
         this.switchViewWhileWalking(s);
      }

      if (cast) {
         s.action("fire_while_strafing", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, "magna_exploding_fireball"));
         s.waitFor("audible_stride_during_rendered_fireball", GAME, 0.0F, 5.0F, mc -> this.whileCasting > 0);
      }

      s.action("release_" + label, GAME, 0.0F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keyRight.setDown(false);
      });
      s.waitFor(
         label + "_fully_stopped",
         GAME,
         0.4F,
         6.0F,
         mc -> mc.player.getDeltaMovement().horizontalDistance() < 0.005
            && CharacterRenderer.locomotionDraws().bodyClip() != null
            && CharacterRenderer.locomotionDraws().bodyClip().contains("idle")
      );
      s.action("count_after_" + label, GAME, 0.25F, (mc, a) -> {
         this.quietSteps = this.steps.size();
         this.quietSounds = this.channels.size();
      });
      s.action(
         "verify_" + label,
         GAME,
         0.85F,
         (mc, a) -> {
            HageQa.result(
               a,
               label + "_silent_at_rest",
               this.quietSteps == this.steps.size() && this.quietSounds == this.channels.size(),
               "new footfalls " + (this.steps.size() - this.quietSteps) + ", decoded step sounds " + (this.channels.size() - this.quietSounds)
            );
            this.verify(a, label, stone, sword, false);
            this.recording = false;
         }
      );
   }

   private void switchViewWhileWalking(ClientAudit.Script s) {
      s.action("enter_first_person_mid_stride", GAME, 0.0F, (mc, a) -> {
         this.cameraPlants.clear();
         this.cameraPlants.add(Objects.requireNonNull(this.lastLoopPlant));
         this.checkingCamera = this.hiddenBody = true;
         this.sleeveDraws = CharacterRenderer.locomotionDraws().hands();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitFor(
         "both_feet_audible_with_local_body_hidden",
         GAME,
         0.0F,
         4.0F,
         mc -> this.firstPersonFeet.size() == 2
            && mc.options.getCameraType().isFirstPerson()
            && CharacterRenderer.locomotionDraws().hands() > this.sleeveDraws + 2L
      );
      s.action("return_to_f5_while_still_walking", GAME, 0.0F, (mc, a) -> {
         this.hiddenBody = false;
         this.returnAt = this.cameraPlants.size();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.waitFor("first_plant_back_in_f5", GAME, 0.0F, 3.0F, mc -> this.cameraPlants.size() > this.returnAt);
      s.action(
         "verify_camera_switch_kept_cadence",
         GAME,
         0.0F,
         (mc, a) -> {
            this.checkingCamera = false;
            boolean alternating = true;
            double worst = 0.0;

            for (int i = 1; i < this.cameraPlants.size(); i++) {
               HumanoidFootstepsScenario.TimedStep before = this.cameraPlants.get(i - 1);
               HumanoidFootstepsScenario.TimedStep after = this.cameraPlants.get(i);
               ClientGreatswordSounds.Played p = before.event();
               ClientGreatswordSounds.Played q = after.event();
               alternating &= !p.foot().equals(q.foot()) && p.clipId().equals(q.clipId());
               double spacing = q.contactSeconds() - p.contactSeconds();
               if (spacing <= 0.0) {
                  spacing += ComboOneMotion.locomotionDuration(q.clipId());
               }

               double elapsed = (after.at() - before.at()) / 20.0 + q.contactSeconds() - q.seconds() - p.contactSeconds() + p.seconds();
               worst = Math.max(worst, Math.abs(spacing - elapsed));
            }

            HageQa.result(
               a,
               "one_step_per_plant_through_both_camera_changes",
               alternating && worst < 0.075 && this.hiddenBodyDraws == 0 && this.firstPersonFeet.size() == 2 && mc.options.keyUp.isDown(),
               this.cameraPlants.size()
                  + " uninterrupted plants, first-person feet "
                  + this.firstPersonFeet
                  + ", local body submissions "
                  + this.hiddenBodyDraws
                  + ", maximum spacing error "
                  + worst
                  + " s"
            );
         }
      );
   }

   private long loopSteps() {
      return this.steps.stream().filter(p -> p.clipId().contains("loop")).count();
   }

   private static long slamAge(Minecraft mc) {
      long tick = mc.level.getGameTime();
      CastStartPayload cast = ClientCasts.active(mc.player.getId(), tick);
      return cast != null && "magna_grand_slam".equals(cast.moveId()) ? tick - cast.startTick() : -1L;
   }

   private void begin(int entity) {
      this.actor = entity;
      this.steps.clear();
      this.channels.clear();
      this.visibleClips.clear();
      this.awaitingDraw.clear();
      this.alignedDraws = this.whileCasting = 0;
      this.worstClockError = 0.0;
      this.recording = true;
   }

   private void stage(Minecraft mc, ClientAudit.Script s) throws Exception {
      this.camera = mc.options.getCameraType();
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      this.battle = BattleMode.on();
      if (this.battle) {
         KeyMapping.click(BattleMode.KEY.getKey());
      }

      for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS, SoundSource.NEUTRAL)) {
         OptionInstance<Double> volume = mc.options.getSoundSourceOptionInstance(bus);
         this.volumes.put(bus, (Double)volume.get());
         volume.set(bus == SoundSource.MASTER ? 1.0E-5 : 1.0);
      }

      HageQa.onServer(mc, p -> {
         this.home = p.position();
         this.dimension = p.level().dimension();
         this.mode = p.gameMode();
         this.flying = p.getAbilities().flying;
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.mana = CloverMana.current(p);
         this.books = CloverPlayerGrimoire.of(p);
         this.hand = p.getMainHandItem().copy();
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
         CloverMana.fill(p);
         ServerLevel level = p.level().getServer().overworld();
         this.floor = level.getChunk(54, 51).getHeight(Types.MOTION_BLOCKING, 872, 824) + 3;

         for (int dx = -22; dx <= 10; dx++) {
            for (int dz = -13; dz <= 25; dz++) {
               if (dz >= -5 && dz <= -2 || dz >= -13 && Math.abs(dx) <= 1 || dz >= -1 && (dx >= 6 && dx <= 8 || dz <= 2)) {
                  BlockPos pos = new BlockPos(872 + dx, this.floor - 1, 824 + dz);
                  this.stage.put(pos, level.getBlockState(pos));
                  level.setBlockAndUpdate(pos, dx >= 6 && dz >= -1 ? Blocks.STONE.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
               }
            }
         }

         return p.teleportTo(level, 872.5, this.floor, 824.5, Set.of(), 0.0F, 10.0F, true);
      });
      ClientGreatswordSounds.observe(this::played);
      CharacterRenderer.observeSwordDraws(this::drawn);
      NeoForge.EVENT_BUS.addListener(this::decoded);
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (this.recording && e.getRenderState() instanceof AvatarRenderState state && this.actor == state.id) {
            if (state.id == this.walker && mc.level.getEntity(this.walker) instanceof CloverPerson person) {
               this.lastPersonDraw = mc.level.getGameTime();
               String clip = PersonMotion.take(person);
               if (clip != null) {
                  this.visibleClips.add(clip);
               }

               ClientSwordLocomotion.Frame gait = (ClientSwordLocomotion.Frame)state.getRenderData(FighterPoses.WALKING);
               if (this.fighterTrial && gait != null) {
                  this.visibleClips.add(gait.clipId());
                  this.compareDrawClock((double)mc.level.getGameTime() + state.partialTick, gait, false);
               }
            } else if (this.peer != null && state.id == this.peer.getId()) {
               String clipx = CharacterRenderer.articulatedClip(state);
               if (clipx != null) {
                  this.visibleClips.add(clipx);
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (this.peer != null && mc.level.getGameTime() % 3L == 0L) {
            mc.getConnection().handleMoveEntity(new Pos(this.peer.getId(), (short)1720, (short)0, (short)0, true));
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (this.drivePerson && e.getEntity() instanceof CloverPerson p && p.getId() == this.walker && p.level() instanceof ServerLevel) {
            p.getMoveControl().setWantedPosition(881.5, this.floor, 820.5, Math.sqrt(0.07272727272727274) / p.getAttributeValue(Attributes.MOVEMENT_SPEED));
         }
      });
   }

   private void played(ClientGreatswordSounds.Played p) {
      if (this.recording && this.actor == p.entityId() && p.kind().equals("step")) {
         this.steps.add(p);
         Minecraft mc = Minecraft.getInstance();
         if (this.actor == this.walker && this.turnedAway != 0L && mc.level.getGameTime() - Math.max(this.lastPersonDraw, this.turnedAway) > 4L) {
            this.offscreenSteps++;
         }

         if ((mc.player.getId() == this.actor || this.fighterTrial) && p.clipId().contains("loop")) {
            HumanoidFootstepsScenario.TimedStep timed = new HumanoidFootstepsScenario.TimedStep(
               p, (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)
            );
            this.awaitingDraw.add(timed);
            this.lastLoopPlant = timed;
            if (this.checkingCamera) {
               this.cameraPlants.add(timed);
               if (this.hiddenBody && mc.options.getCameraType().isFirstPerson()) {
                  this.firstPersonFeet.add(p.foot());
               }
            }
         }
      }
   }

   private void drawn(double tick, float yaw, String body, ComboOneMotion.Pose pose, float partial) {
      Minecraft mc = Minecraft.getInstance();
      if (this.recording && this.actor == mc.player.getId() && pose != null && body != null) {
         if (this.hiddenBody) {
            this.hiddenBodyDraws++;
         }

         this.visibleClips.add(body);
         if (!this.awaitingDraw.isEmpty()) {
            ClientSwordLocomotion.Frame gait = CloverUnrealSword.held(mc.player)
               ? ClientSwordLocomotion.attachmentFrame(mc.player, partial)
               : ClientMeleeLocomotion.observedGait(mc.player, tick);
            CastStartPayload cast = ClientCasts.active(this.actor, mc.level.getGameTime());
            this.compareDrawClock(tick, gait, cast != null && "magna_exploding_fireball".equals(cast.moveId()) && ("move:" + cast.moveId()).equals(body));
         }
      }
   }

   private void compareDrawClock(double tick, ClientSwordLocomotion.Frame gait, boolean casting) {
      Iterator<HumanoidFootstepsScenario.TimedStep> events = this.awaitingDraw.iterator();

      while (events.hasNext()) {
         HumanoidFootstepsScenario.TimedStep timed = events.next();
         double delay = (tick - timed.at()) / 20.0;
         if (!(delay < -0.001)) {
            if (delay > 0.1) {
               events.remove();
            } else {
               ClientGreatswordSounds.Played step = timed.event();
               if (gait != null && gait.clipId().equals(step.clipId())) {
                  double duration = ComboOneMotion.locomotionDuration(step.clipId());
                  double error = Math.abs(Math.IEEEremainder(gait.seconds() - delay - step.seconds(), duration));
                  this.worstClockError = Math.max(this.worstClockError, error);
                  this.alignedDraws++;
                  if (casting) {
                     this.whileCasting++;
                  }

                  events.remove();
               }
            }
         }
      }
   }

   private void decoded(PlaySoundSourceEvent e) {
      if (this.recording) {
         SoundInstance sound = e.getSound();
         Identifier id = sound.getIdentifier();
         Vec3 pos = new Vec3(sound.getX(), sound.getY(), sound.getZ());
         if (sound.isRelative() || !(Math.abs(pos.y - this.floor) > 2.0) && !(Math.abs(pos.x - 872.0) > 26.0) && !(Math.abs(pos.z - 824.0) > 27.0)) {
            if (id.getNamespace().equals("minecraft") && id.getPath().startsWith("block.") && id.getPath().endsWith(".step")
               || id.getNamespace().equals("blockclover")
                  && (id.getPath().matches("greatsword/(player/)?grass[1-4]") || id.getPath().matches("footstep/(player/)?(grass_run|dirt|dirt_run)[1-4]"))) {
               this.channels.add(new HumanoidFootstepsScenario.Heard(id.toString(), sound.isRelative(), pos));
            }
         }
      }
   }

   private void verify(ClientAudit.Script s, String label, boolean stone, boolean sword, boolean npc) {
      Map<String, Integer> wanted = new TreeMap<>();
      Map<String, Integer> heard = new TreeMap<>();
      Set<String> feet = new HashSet<>();
      Set<String> source = new HashSet<>();
      int wrongMarkers = 0;
      double worstPeakError = 0.0;

      for (ClientGreatswordSounds.Played step : this.steps) {
         String event = "blockclover:" + FootstepSurfaceRules.eventPath(step.soundId(), !npc);
         wanted.merge(event, 1, Integer::sum);
         source.add(step.clipId());
         if (step.clipId().contains("loop")) {
            feet.add(step.foot());
         }

         JsonObject clip = CLIPS.getAsJsonObject(step.clipId());
         if (clip == null) {
            wrongMarkers++;
         } else {
            boolean match = clip.getAsJsonArray("events")
               .asList()
               .stream()
               .map(v -> v.getAsJsonObject())
               .anyMatch(
                  v -> v.has("foot")
                     && v.get("foot").getAsString().equals(step.foot())
                     && v.get("frame").getAsDouble() == step.frame()
                     && Math.abs(step.contactSeconds() - step.frame() / clip.get("fps").getAsDouble()) < 0.001
               );
            if (!match) {
               wrongMarkers++;
            }

            double predictedPeak = step.seconds() + (GreatswordCues.peak(step.soundId()) - step.offset()) / step.pitch();
            worstPeakError = Math.max(worstPeakError, Math.abs(predictedPeak - step.contactSeconds()));
         }
      }

      this.channels.forEach(it -> heard.merge(it.id(), 1, Integer::sum));
      boolean noVanillaSteps = heard.keySet().stream().noneMatch(id -> id.startsWith("minecraft:block."));
      boolean correctMaterial = !wanted.isEmpty()
         && noVanillaSteps
         && wanted.size() >= 2
         && wanted.keySet().stream().allMatch(id -> stone ? id.contains("/dirt") : id.contains("/grass"));
      HageQa.result(s, label + "_material_and_no_duplicate_channels", correctMaterial && wanted.equals(heard), "dispatched " + wanted + ", decoded " + heard);
      HageQa.result(
         s,
         label + "_both_feet_on_authored_frames",
         feet.equals(Set.of("left", "right")) && wrongMarkers == 0 && worstPeakError < 0.025,
         "feet " + feet + ", markers absent " + wrongMarkers + ", maximum peak error " + worstPeakError + " s"
      );
      String prefix = sword ? "ue_great_sword_" : "ue_melee_";
      HageQa.result(
         s,
         label + "_visible_gait",
         source.stream().anyMatch(id -> id.contains("loop") && id.startsWith(prefix) && this.visibleClips.contains(id)),
         "cue clips " + source + ", visible " + this.visibleClips + ", contacts during rendered fireball " + this.whileCasting
      );
      if (!npc || this.fighterTrial) {
         HageQa.result(
            s,
            label + "_rendered_source_clock",
            this.alignedDraws >= 3 && this.worstClockError < 0.055,
            this.alignedDraws + " submitted lower-body samples, maximum source clock error " + this.worstClockError + " s"
         );
      }

      if (npc) {
         boolean positional = !this.channels.isEmpty()
            && this.channels.stream().allMatch(c -> !c.relative() && this.steps.stream().anyMatch(p -> c.position().distanceTo(p.position()) < 0.75));
         HageQa.result(
            s,
            label + "_sound_at_its_feet",
            positional,
            "world-space channels " + this.channels.size() + (label.equals("nearby_person") ? ", off-camera contacts " + this.offscreenSteps : "")
         );
      }
   }

   private static JsonObject sheet(String name) {
      InputStream stream = HumanoidFootstepsScenario.class.getResourceAsStream("/assets/blockclover/animations/unreal/" + name + ".json");

      try {
         JsonObject var3;
         try (InputStreamReader reader = new InputStreamReader(Objects.requireNonNull(stream, name), StandardCharsets.UTF_8)) {
            var3 = JsonParser.parseReader(reader).getAsJsonObject();
         }

         return var3;
      } catch (IOException var7) {
         throw new IllegalStateException(name, var7);
      }
   }

   private void teleport(Minecraft mc, double x, double z) throws Exception {
      HageQa.onServer(mc, p -> p.teleportTo(p.level(), x, this.floor, z, Set.of(), 0.0F, 10.0F, true));
   }

   private void restore(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.recording = false;
      this.walker = -1;
      ClientGreatswordSounds.observe(null);
      CharacterRenderer.observeSwordDraws(null);
      this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
      mc.options.setCameraType(this.camera);
      if (BattleMode.on() != this.battle) {
         KeyMapping.click(BattleMode.KEY.getKey());
      }

      mc.options.keyRight.setDown(false);
      mc.options.keyUp.setDown(false);
      HageQa.onServer(mc, p -> {
         if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
            p.getCooldowns().removeCooldown(CloverItems.GRIMOIRE_COOLDOWN.orElseThrow());
            CloverModeService.keyToggle(p);
         }

         ServerLevel level = p.level().getServer().overworld();
         this.stage.forEach(level::setBlockAndUpdate);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         CloverMana.set(p, this.mana);
         p.setGameMode(this.mode);
         p.getAbilities().flying = this.flying;
         p.onUpdateAbilities();
         return p.teleportTo(level.getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
      });
   }

   private record Heard(String id, boolean relative, Vec3 position) {
   }

   private record TimedStep(ClientGreatswordSounds.Played event, double at) {
   }
}
