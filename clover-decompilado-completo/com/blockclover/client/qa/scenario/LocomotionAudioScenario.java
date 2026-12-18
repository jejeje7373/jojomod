package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientGreatswordSounds;
import com.blockclover.client.combat.ClientJumpSounds;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.combat.LocomotionAudioRules;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket.Pos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

public final class LocomotionAudioScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X = 872;
   private static final int Z = 824;
   private static final int LANE = 60;
   private static final int MIN_STEPS = 12;
   private static final int JUMPS = 4;
   private static final String STEP_ID = "blockclover:(greatsword/(player/)?grass[1-4]|footstep/(player/)?(grass_run|dirt|dirt_run)[1-4])";
   private final List<LocomotionAudioScenario.Step> steps = new CopyOnWriteArrayList<>();
   private final List<LocomotionAudioScenario.Hop> hops = new CopyOnWriteArrayList<>();
   private final List<LocomotionAudioScenario.Heard> heard = new CopyOnWriteArrayList<>();
   private final List<Double> leaves = new ArrayList<>();
   private final List<Double> lands = new ArrayList<>();
   private int stepUps;
   private int drops;
   private int peerTick = -1;
   private double airApex;
   private double wasY;
   private double leaveTick;
   private double leaveY;
   private boolean wasGround = true;
   private volatile boolean recording;
   private long mark;
   private int floor;
   private RemotePlayer peer;
   private final List<int[]> peerPath = new ArrayList<>();
   private final JsonObject evidence = new JsonObject();
   private final Map<BlockPos, BlockState> stage = new HashMap<>();
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private CameraType camera;
   private boolean battle;
   private GameType mode;
   private Vec3 home;
   private CloverPlayerGrimoire books;
   private ItemStack hand;

   @Override
   public String description() {
      return "Footstep take variation on walk/run and one takeoff plus one landing per jump, ordinary and battle mode";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.action("stage_lanes", GAME, 0.3F, this::stage);
      s.waitFor("player_on_lane", GAME, 0.5F, 10.0F, mc -> mc.player.onGround() && Math.abs(mc.player.getZ() - 824.0 - 1.5) < 0.3);
      this.modeRound(s, "ordinary");
      this.remoteJump(s);
      s.action("enter_battle_mode", GAME, 0.0F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            return null;
         });
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor(
         "battle_book_bar_open", GAME, 0.4F, 10.0F, mc -> BattleMode.on() && BattleMode.bookBar() && BattleMode.bar() != null && BattleMode.bar().open() >= 6
      );
      this.modeRound(s, "battle");
      s.action("write_evidence_and_restore", GAME, 0.0F, this::restore);
      s.done(GAME, 0.1F);
   }

   private void modeRound(ClientAudit.Script s, String m) {
      this.gait(s, m + "_walk_grass", 872, false);
      this.gait(s, m + "_run_grass", 872, true);
      this.gait(s, m + "_walk_stone", 878, false);
      this.gait(s, m + "_run_stone", 878, true);
      this.jumps(s, m + "_standing_jumps", false);
      this.jumps(s, m + "_running_jumps", true);
      this.stepUp(s, m + "_step_up_and_ledge");
   }

   private void start(ClientAudit.Script s, String label, int x) {
      s.action("to_" + label, GAME, 0.0F, (mc, a) -> {
         release(mc);
         HageQa.onServer(mc, p -> {
            p.getFoodData().setFoodLevel(20);
            return p.teleportTo(p.level(), x + 0.5, this.floor, 825.5, Set.of(), 0.0F, 10.0F, true);
         });
      });
      s.waitFor(
         label + "_settled",
         GAME,
         0.6F,
         6.0F,
         mc -> mc.player.onGround() && Math.abs(mc.player.getZ() - 824.0 - 1.5) < 0.3 && mc.player.getDeltaMovement().horizontalDistance() < 0.005
      );
      s.action("begin_" + label, GAME, 0.0F, (mc, a) -> this.begin(mc));
   }

   private void gait(ClientAudit.Script s, String label, int x, boolean run) {
      this.start(s, label, x);
      s.action("move_" + label, GAME, 0.0F, (mc, a) -> {
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(run);
      });
      s.waitFor(label + "_steps", GAME, 0.0F, 15.0F, mc -> this.loopSteps() >= 14L || mc.player.getZ() > 881.0);
      this.stop(s, label);
      s.action("verify_" + label, GAME, 0.0F, (mc, a) -> this.verifyGait(a, label, run, x != 872));
   }

   private void jumps(ClientAudit.Script s, String label, boolean run) {
      this.start(s, label, 872);
      if (run) {
         s.action("sprint_" + label, GAME, 0.0F, (mc, a) -> {
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
            this.mark = mc.level.getGameTime();
         });
         s.waitFor(label + "_up_to_speed", GAME, 0.0F, 3.0F, mc -> mc.level.getGameTime() >= this.mark + 16L);
      }

      for (int i = 1; i <= 4; i++) {
         s.action(label + "_press_" + i, GAME, 0.0F, (mc, a) -> mc.options.keyJump.setDown(true));
         s.waitFor(label + "_airborne_" + i, GAME, 0.0F, 2.0F, mc -> !mc.player.onGround());
         s.action(label + "_release_" + i, GAME, 0.0F, (mc, a) -> mc.options.keyJump.setDown(false));
         s.waitFor(label + "_landed_" + i, GAME, 0.0F, 3.0F, mc -> mc.player.onGround());
         s.action(label + "_mark_" + i, GAME, 0.0F, (mc, a) -> this.mark = mc.level.getGameTime());
         s.waitFor(label + "_settle_" + i, GAME, 0.0F, 3.0F, mc -> mc.level.getGameTime() >= this.mark + (run ? 8 : 14));
      }

      this.stop(s, label);
      s.action("verify_" + label, GAME, 0.0F, (mc, a) -> this.verifyJumps(a, label, run));
   }

   private void stepUp(ClientAudit.Script s, String label) {
      this.start(s, label, 884);
      s.action("walk_" + label, GAME, 0.0F, (mc, a) -> mc.options.keyUp.setDown(true));
      s.waitFor(label + "_past_drop", GAME, 0.0F, 8.0F, mc -> mc.player.getZ() > 838.0 && mc.player.onGround());
      this.stop(s, label);
      s.action(
         "verify_" + label,
         GAME,
         0.0F,
         (mc, a) -> {
            List<LocomotionAudioScenario.Hop> mine = this.mine(mc);
            HageQa.result(
               a,
               label + "_no_jump_cues",
               this.stepUps >= 1 && this.drops >= 1 && mine.isEmpty() && this.leaves.isEmpty(),
               "step-ups " + this.stepUps + ", ledge drops " + this.drops + ", jump cues " + mine + ", airborne spells " + this.leaves.size()
            );
            HageQa.result(a, label + "_steps_continue", this.loopSteps() >= 4L && this.noRepeat(), "steps " + this.ids());
            this.close(label);
         }
      );
   }

   private void stop(ClientAudit.Script s, String label) {
      s.action("release_" + label, GAME, 0.0F, (mc, a) -> release(mc));
      s.waitFor(label + "_stopped", GAME, 0.2F, 6.0F, mc -> mc.player.onGround() && mc.player.getDeltaMovement().horizontalDistance() < 0.005);
      s.action("tail_" + label, GAME, 0.5F, (mc, a) -> this.recording = false);
   }

   private void remoteJump(ClientAudit.Script s) {
      s.action("tracked_remote_player_jumps", GAME, 0.0F, (mc, a) -> {
         this.begin(mc);
         this.peer = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "JumpQA"));
         int id = 1100101;

         while (mc.level.getEntity(id) != null) {
            id++;
         }

         this.peer.setId(id);
         this.peer.snapTo(875.5, this.floor, 828.5, 180.0F, 0.0F);
         this.peer.syncPacketPositionCodec(this.peer.getX(), this.peer.getY(), this.peer.getZ());
         this.peer.setOnGround(true);
         mc.level.addEntity(this.peer);
         this.peerPath.clear();

         for (int i = 0; i < 10; i++) {
            this.peerPath.add(new int[]{0, 1});
         }

         double y = 0.0;
         double vy = 0.42;
         int sent = 0;

         while (true) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            if (y <= 0.0) {
               this.peerPath.add(new int[]{-sent, 1});

               for (int var11 = 0; var11 < 20; var11++) {
                  this.peerPath.add(new int[]{0, 1});
               }

               this.peerTick = 0;
               return;
            }

            int q = (int)Math.round(y * 4096.0);
            this.peerPath.add(new int[]{q - sent, 0});
            sent = q;
         }
      });
      s.waitFor("remote_path_sent", GAME, 0.0F, 5.0F, mc -> this.peerTick < 0);
      s.action(
         "verify_remote_player_jump",
         GAME,
         0.4F,
         (mc, a) -> {
            int id = this.peer.getId();
            List<LocomotionAudioScenario.Hop> cues = this.hops.stream().filter(h -> h.entity() == id).toList();
            long positional = this.heard
               .stream()
               .filter(h -> !h.relative() && h.id().matches("blockclover:(greatsword/(player/)?grass[1-4]|footstep/(player/)?(grass_run|dirt|dirt_run)[1-4])"))
               .count();
            HageQa.result(
               a,
               "remote_player_one_takeoff_one_landing",
               kinds(cues).equals(List.of(LocomotionAudioRules.Jump.TAKEOFF, LocomotionAudioRules.Jump.LANDING)) && positional == cues.size(),
               "cues " + cues + ", positional decoded " + positional
            );
            this.peer.discard();
            this.peer = null;
            this.close("remote_player_jump");
         }
      );
   }

   private void begin(Minecraft mc) {
      this.steps.clear();
      this.hops.clear();
      this.heard.clear();
      this.leaves.clear();
      this.lands.clear();
      this.stepUps = this.drops = 0;
      this.wasGround = mc.player.onGround();
      this.wasY = mc.player.getY();
      this.recording = true;
   }

   private static void release(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyJump.setDown(false);
      mc.player.setSprinting(false);
   }

   private long loopSteps() {
      return this.steps.stream().filter(p -> p.clip().contains("loop")).count();
   }

   private List<String> ids() {
      return this.steps.stream().map(LocomotionAudioScenario.Step::id).toList();
   }

   private boolean noRepeat() {
      for (int i = 1; i < this.steps.size(); i++) {
         if (this.steps.get(i).id().equals(this.steps.get(i - 1).id())) {
            return false;
         }
      }

      return true;
   }

   private List<LocomotionAudioScenario.Hop> mine(Minecraft mc) {
      int id = mc.player.getId();
      return this.hops.stream().filter(h -> h.entity() == id).toList();
   }

   private static List<LocomotionAudioRules.Jump> kinds(List<LocomotionAudioScenario.Hop> cues) {
      return cues.stream().map(LocomotionAudioScenario.Hop::kind).toList();
   }

   private static Map<String, Integer> counts(List<String> ids) {
      TreeMap<String, Integer> out = new TreeMap<>();
      ids.forEach(id -> out.merge(id, 1, Integer::sum));
      return out;
   }

   private long decodedSteps() {
      return this.heard
         .stream()
         .filter(h -> h.id().matches("blockclover:(greatsword/(player/)?grass[1-4]|footstep/(player/)?(grass_run|dirt|dirt_run)[1-4])"))
         .count();
   }

   private long vanillaLandings() {
      return this.heard
         .stream()
         .filter(
            h -> h.id().startsWith("minecraft:")
               && (h.id().endsWith(".step") || h.id().endsWith(".fall") || h.id().contains("small_fall") || h.id().contains("big_fall"))
         )
         .count();
   }

   private void verifyGait(ClientAudit.Script a, String label, boolean run, boolean stone) {
      List<LocomotionAudioScenario.Step> loop = this.steps.stream().filter(p -> p.clip().contains("loop")).toList();
      boolean family = !loop.isEmpty() && loop.stream().allMatch(p -> {
         boolean runClip = GreatswordCues.running(p.clip());
         String bank = (stone ? "dirt" : "grass") + (runClip ? "_run" : "");
         return p.id().matches(bank + "[1-4]") && runClip == run;
      });
      boolean jitter = this.steps
         .stream()
         .allMatch(
            p -> Math.abs(p.pitch() - 1.0F) <= 0.0401F
               && p.volume() <= (GreatswordCues.running(p.clip()) ? 1.0F : 0.8F) + 1.0E-4F
               && p.volume() >= (GreatswordCues.running(p.clip()) ? 1.0F : 0.8F) * LocomotionAudioRules.gain(1.5F) - 1.0E-4F
         );
      Map<String, Integer> used = counts(this.ids());
      HageQa.result(a, label + "_extended_gait", loop.size() >= 12, loop.size() + " loop steps");
      HageQa.result(a, label + "_no_immediate_repeat", this.noRepeat() && used.size() >= 3, "sequence " + this.ids());
      HageQa.result(a, label + "_surface_and_gait_bank", family, "takes " + used);
      HageQa.result(
         a,
         label + "_pitch_and_level_bounds",
         jitter,
         "pitch/volume " + this.steps.stream().map(p -> String.format("%.3f/%.3f", p.pitch(), p.volume())).toList()
      );
      HageQa.result(
         a,
         label + "_each_take_decoded_once",
         this.decodedSteps() == this.steps.size() && this.vanillaLandings() == 0L && this.mine(Minecraft.getInstance()).isEmpty(),
         "dispatched " + this.steps.size() + ", decoded " + this.decodedSteps() + ", vanilla " + this.vanillaLandings() + ", jump cues " + this.hops.size()
      );
      this.close(label);
   }

   private void verifyJumps(ClientAudit.Script a, String label, boolean run) {
      List<LocomotionAudioScenario.Hop> cues = this.mine(Minecraft.getInstance());
      ArrayList<LocomotionAudioRules.Jump> expected = new ArrayList<>();

      for (int i = 0; i < 4; i++) {
         expected.add(LocomotionAudioRules.Jump.TAKEOFF);
         expected.add(LocomotionAudioRules.Jump.LANDING);
      }

      List<Double> takeoffs = cues.stream().filter(h -> h.kind() == LocomotionAudioRules.Jump.TAKEOFF).map(LocomotionAudioScenario.Hop::at).toList();
      List<Double> landings = cues.stream().filter(h -> h.kind() == LocomotionAudioRules.Jump.LANDING).map(LocomotionAudioScenario.Hop::at).toList();
      boolean timed = takeoffs.size() == this.leaves.size() && landings.size() == this.lands.size();

      for (int i = 0; timed && i < takeoffs.size(); i++) {
         timed = Math.abs(takeoffs.get(i) - this.leaves.get(i)) <= 1.0;
      }

      for (int i = 0; timed && i < landings.size(); i++) {
         timed = Math.abs(landings.get(i) - this.lands.get(i)) <= 1.0;
      }

      int doubled = 0;

      for (double land : landings) {
         for (LocomotionAudioScenario.Step p : this.steps) {
            if (Math.abs(p.at() - land) <= 3.0) {
               doubled++;
            }
         }
      }

      boolean gaitBank = cues.stream().allMatch(h -> h.running() == run || h.kind() == LocomotionAudioRules.Jump.LANDING);
      HageQa.result(
         a,
         label + "_one_takeoff_one_landing_each",
         this.leaves.size() == 4 && kinds(cues).equals(expected) && timed && gaitBank,
         "jumps measured " + this.leaves.size() + " (left ground " + this.leaves + ", touched down " + this.lands + "), cues " + cues
      );
      HageQa.result(
         a,
         label + "_landing_not_doubled",
         doubled == 0 && this.vanillaLandings() == 0L,
         "gait steps within 3.0 ticks of a landing " + doubled + ", vanilla step/fall sounds " + this.vanillaLandings()
      );
      HageQa.result(
         a,
         label + "_cues_decoded_once",
         this.decodedSteps() == this.steps.size() + cues.size() && this.noRepeat(),
         "dispatched steps " + this.steps.size() + " + jump cues " + cues.size() + ", decoded " + this.decodedSteps() + ", steps " + this.ids()
      );
      this.close(label);
   }

   private void close(String label) {
      this.recording = false;
      JsonObject row = new JsonObject();
      JsonArray seq = new JsonArray();
      this.steps.forEach(p -> {
         JsonObject o = new JsonObject();
         o.addProperty("tick", Math.round(p.at() * 100.0) / 100.0);
         o.addProperty("sound", p.id());
         o.addProperty("clip", p.clip());
         o.addProperty("foot", p.foot());
         o.addProperty("pitch", p.pitch());
         o.addProperty("volume", p.volume());
         seq.add(o);
      });
      row.add("steps", seq);
      JsonObject counts = new JsonObject();
      counts(this.ids()).forEach(counts::addProperty);
      row.add("stepCounts", counts);
      JsonArray jumps = new JsonArray();
      this.hops.forEach(h -> {
         JsonObject o = new JsonObject();
         o.addProperty("tick", h.at());
         o.addProperty("kind", h.kind().name());
         o.addProperty("sound", h.id());
         o.addProperty("pitch", h.pitch());
         o.addProperty("volume", h.volume());
         o.addProperty("running", h.running());
         o.addProperty("entity", h.entity());
         jumps.add(o);
      });
      row.add("jumpCues", jumps);
      JsonObject decoded = new JsonObject();
      counts(this.heard.stream().map(h -> h.id() + (h.relative() ? " (listener)" : " (world)")).toList()).forEach(decoded::addProperty);
      row.add("decodedChannels", decoded);
      row.addProperty("leftGroundTicks", this.leaves.toString());
      row.addProperty("touchdownTicks", this.lands.toString());
      row.addProperty("stepUps", this.stepUps);
      row.addProperty("ledgeDrops", this.drops);
      this.evidence.add(label, row);
   }

   private void stage(Minecraft mc, ClientAudit.Script s) throws Exception {
      this.camera = mc.options.getCameraType();
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      this.battle = BattleMode.on();
      if (this.battle) {
         KeyMapping.click(BattleMode.KEY.getKey());
      }

      for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
         OptionInstance<Double> volume = mc.options.getSoundSourceOptionInstance(bus);
         this.volumes.put(bus, (Double)volume.get());
         volume.set(bus == SoundSource.MASTER ? 1.0E-5 : 1.0);
      }

      HageQa.onServer(
         mc,
         p -> {
            this.home = p.position();
            this.mode = p.gameMode();
            this.books = CloverPlayerGrimoire.of(p);
            this.hand = p.getMainHandItem().copy();
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
            ServerLevel level = p.level().getServer().overworld();
            int top = 0;

            for (int dz = 0; dz <= 60; dz += 6) {
               for (int dx = 0; dx <= 12; dx += 6) {
                  top = Math.max(top, level.getChunk(872 + dx >> 4, 824 + dz >> 4).getHeight(Types.MOTION_BLOCKING, 872 + dx, 824 + dz));
               }
            }

            this.floor = top + 2;

            for (int dx = -2; dx <= 14; dx++) {
               for (int dz = -2; dz <= 62; dz++) {
                  for (int dy = -1; dy <= 3; dy++) {
                     BlockPos pos = new BlockPos(872 + dx, this.floor + dy, 824 + dz);
                     BlockState want = dy == -1
                        ? (dx >= 5 && dx <= 7 ? Blocks.STONE : Blocks.GRASS_BLOCK).defaultBlockState()
                        : (
                           dx >= 11 && dx <= 13 && dy == 0 && dz == 6
                              ? Blocks.SMOOTH_STONE_SLAB.defaultBlockState()
                              : (dx >= 11 && dx <= 13 && dy == 0 && dz >= 7 && dz <= 10 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState())
                        );
                     this.stage.put(pos, level.getBlockState(pos));
                     level.setBlock(pos, want, 2);
                  }
               }
            }

            return p.teleportTo(level, 872.5, this.floor, 825.5, Set.of(), 0.0F, 10.0F, true);
         }
      );
      ClientGreatswordSounds.observe(p -> {
         if (this.recording && p.kind().equals("step") && p.entityId() == mc.player.getId()) {
            this.steps.add(new LocomotionAudioScenario.Step(now(mc), p.soundId(), p.clipId(), p.foot(), p.pitch(), p.volume()));
         }
      });
      ClientJumpSounds.observe(h -> {
         if (this.recording) {
            this.hops.add(new LocomotionAudioScenario.Hop(now(mc), h.kind(), h.soundId(), h.pitch(), h.volume(), h.running(), h.entityId()));
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (this.recording) {
            SoundInstance sound = e.getSound();
            this.heard.add(new LocomotionAudioScenario.Heard(now(mc), sound.getIdentifier().toString(), sound.isRelative()));
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (mc.player != null && mc.level != null) {
            if (this.peer != null && this.peerTick >= 0) {
               if (this.peerTick < this.peerPath.size()) {
                  int[] step = this.peerPath.get(this.peerTick++);
                  mc.getConnection().handleMoveEntity(new Pos(this.peer.getId(), (short)0, (short)step[0], (short)0, step[1] == 1));
               } else {
                  this.peerTick = -1;
               }
            }

            if (this.recording) {
               boolean ground = mc.player.onGround();
               double y = mc.player.getY();
               double t = mc.level.getGameTime();
               if (ground && this.wasGround && y - this.wasY > 0.3) {
                  this.stepUps++;
               }

               if (!ground && this.wasGround) {
                  this.leaveTick = t;
                  this.leaveY = this.wasY;
                  this.airApex = this.wasY;
               }

               if (!ground) {
                  this.airApex = Math.max(this.airApex, y);
               }

               if (ground && !this.wasGround) {
                  if (this.airApex >= this.leaveY + 1.0) {
                     this.leaves.add(this.leaveTick);
                     this.lands.add(t);
                  } else if (y < this.leaveY - 0.4) {
                     this.drops++;
                  }
               }

               this.wasGround = ground;
               this.wasY = y;
            }
         }
      });
   }

   private static double now(Minecraft mc) {
      return (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
   }

   private void restore(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.recording = false;
      ClientGreatswordSounds.observe(null);
      ClientJumpSounds.observe(null);
      release(mc);
      Files.writeString(a.output().resolve("locomotion-audio.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.evidence));
      this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
      mc.options.setCameraType(this.camera);
      if (BattleMode.on() != this.battle) {
         KeyMapping.click(BattleMode.KEY.getKey());
      }

      HageQa.onServer(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         this.stage.forEach((pos, state) -> level.setBlock(pos, state, 2));
         p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         p.setGameMode(this.mode);
         return p.teleportTo(level, this.home.x, this.home.y, this.home.z, Set.of(), 0.0F, 0.0F, true);
      });
   }

   private record Heard(double at, String id, boolean relative) {
   }

   private record Hop(double at, LocomotionAudioRules.Jump kind, String id, float pitch, float volume, boolean running, int entity) {
   }

   private record Step(double at, String id, String clip, String foot, float pitch, float volume) {
   }
}
