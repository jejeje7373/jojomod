package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientGreatswordSounds;
import com.blockclover.client.combat.ComboOneTrailRenderer;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.ModeStatePayload;
import com.blockclover.registry.CloverAttachments;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class UnrealSwordEffectsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String PREFIX = "ue_great_sword_s2_";
   private static final List<Integer> AIR_FRAMES = List.of(18, 22, 55, 100, 138, 166);
   private static final List<Integer> HIT_FRAMES = List.of(18, 55, 100, 138, 166);
   private final List<ClientGreatswordSounds.Played> sounds = new ArrayList<>();
   private final List<ComboOneTrailRenderer.Draw> draws = new ArrayList<>();
   private final Map<String, Integer> channels = new ConcurrentHashMap<>();
   private final Map<String, Integer> vanillaSteps = new ConcurrentHashMap<>();
   private final Map<SoundSource, Double> originalVolumes = new EnumMap<>(SoundSource.class);
   private final List<UnrealSwordEffectsScenario.Trial> trials = new ArrayList<>();
   private final List<Float> remainingHealth = new ArrayList<>();
   private final Map<String, ComboOneTrailRenderer.Draw> capturedFrames = new LinkedHashMap<>();
   private int capturedFiles;
   private UnrealSwordPaintPixels paintPixels;
   private RemotePlayer peer;
   private volatile Vec3 heardPeer;
   private String trialName;
   private final Consumer<PlaySoundSourceEvent> channelListener = event -> {
      Identifier id = event.getSound().getIdentifier();
      if (id.getNamespace().equals("blockclover") && id.getPath().startsWith("greatsword/")) {
         this.channels.merge(id.getPath(), 1, Integer::sum);
         if (id.getPath().equals("greatsword/whoosh_1_1") && !event.getSound().isRelative()) {
            this.heardPeer = new Vec3(event.getSound().getX(), event.getSound().getY(), event.getSound().getZ());
         }
      } else if (id.getNamespace().equals("minecraft")
         && id.getPath().startsWith("block.")
         && id.getPath().endsWith(".step")
         && event.getSound().getSource() == SoundSource.PLAYERS) {
         this.vanillaSteps.merge(id.getPath(), 1, Integer::sum);
      }
   };
   private UnrealSwordScenario.SavedPlayer saved;
   private CameraType camera;
   private boolean hidden;
   private Vec3 origin;
   private int entityId;
   private CloverBookFloatRenderer.MotionSample bookMotion;
   private Mob target;

   @Override
   public String description() {
      return "Equipped greatsword sound channels, world-space blade trails and detached ink during actual five-click hits and misses";
   }

   private void reset() {
      this.sounds.clear();
      this.draws.clear();
      this.channels.clear();
      this.vanillaSteps.clear();
   }

   private void save(String label) {
      this.trials.add(new UnrealSwordEffectsScenario.Trial(label, List.copyOf(this.sounds), List.copyOf(this.draws), Map.copyOf(this.channels)));
   }

   private static void aimForward(Minecraft mc) {
      mc.player.setYRot(0.0F);
      mc.player.setXRot(-5.0F);
   }

   private static void tapAttack(Minecraft mc) {
      aimForward(mc);
      KeyMapping.click(mc.options.keyAttack.getKey());
   }

   private void awaitClip(ClientAudit.Script s, String label, String clip) {
      s.waitFor(
         label,
         GAME,
         0.0F,
         7.0F,
         mc -> ("ue_great_sword_s2_" + clip).equals(CharacterRenderer.locomotionDraws().bodyClip()) && CloverUnrealSword.start(mc.player).strike() < 0
      );
   }

   private boolean drawnFiveLeaf() {
      CloverBookAuraPose aura = CloverBookAura.lastDrawn(this.entityId);
      return CloverBookFloatRenderer.drawn(this.entityId) && aura != null && "anti_magic".equals(aura.element()) && Math.abs(aura.strength() - 0.58) < 0.005;
   }

   private boolean bookAtLeftShoulder(Minecraft mc) {
      if (this.bookMotion != null && !this.bookMotion.firstPerson()) {
         Vec3 offset = this.bookMotion.book().subtract(this.bookMotion.feet());
         double yaw = Math.toRadians(mc.player.getYRot());
         double left = offset.x * Math.cos(yaw) + offset.z * Math.sin(yaw);
         double behind = offset.x * Math.sin(yaw) - offset.z * Math.cos(yaw);
         return left > 0.8 && left < 1.05 && behind > 0.1 && behind < 0.34 && Math.abs(offset.y - 1.42) < 0.06;
      } else {
         return false;
      }
   }

   private void movement(ClientAudit.Script s) {
      s.action("press_forward_with_sword_drawn", GAME, 0.0F, (mc, script) -> {
         this.reset();
         aimForward(mc);
         this.origin = mc.player.position();
         mc.options.keyUp.setDown(true);
      });
      this.awaitClip(s, "walking_body_submitted", "walk_combat_loop_f_0");
      s.waitFor(
         "three_footfalls_during_actual_travel",
         GAME,
         0.0F,
         6.0F,
         mc -> mc.player.position().distanceTo(this.origin) > 1.0
            && this.sounds.stream().filter(p -> p.kind().equals("step") && p.clipId().contains("walk_combat_loop")).count() >= 3L
      );
      s.capture("sword_walk_combat", GAME, 0.0F);
      s.action("release_forward", GAME, 0.0F, (mc, script) -> mc.options.keyUp.setDown(false));
      this.awaitClip(s, "held_sword_ready", "idle_combat");
      s.waitFor("drawn_five_leaf_and_usual_anti_magic", GAME, 0.0F, 3.0F, mc -> this.drawnFiveLeaf());
      s.capture("held_five_leaf_grimoire", GAME, 0.0F);
      s.check("five_leaf_above_left_arm_behind_shoulder", GAME, 0.0F, this::bookAtLeftShoulder);
      s.action("view_sword_from_behind", GAME, 0.0F, (mc, script) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.gui.hud.toggle();
      });
      s.capture("held_five_leaf_rear", GAME, 0.2F);
      s.action("return_to_front_view", GAME, 0.0F, (mc, script) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         mc.gui.hud.toggle();
      });
      s.action("sprint_in_combat_stance", GAME, 0.0F, (mc, script) -> {
         aimForward(mc);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      this.awaitClip(s, "fast_combat_run_submitted", "run_fast_combat_loop");
      s.waitFor(
         "four_sprint_footfalls",
         GAME,
         0.0F,
         6.0F,
         mc -> mc.player.isSprinting()
            && this.sounds.stream().filter(p -> p.kind().equals("step") && p.clipId().contains("run_fast_combat_loop")).count() >= 4L
      );
      s.capture("sword_sprint_combat", GAME, 0.0F);
      s.check("grimoire_follows_sprinting_holder", GAME, 0.0F, mc -> this.drawnFiveLeaf() && this.bookAtLeftShoulder(mc));
      s.action("release_sprint_and_brake", GAME, 0.0F, (mc, script) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
      });
      this.awaitClip(s, "brake_settles_in_combat_idle", "idle_combat");
      s.action(
         "verify_moving_audio_and_silent_steel",
         GAME,
         0.15F,
         (mc, script) -> {
            this.save("movement");
            List<String> transfers = this.sounds
               .stream()
               .filter(p -> p.kind().equals("draw") || p.kind().equals("sheathe"))
               .map(ClientGreatswordSounds.Played::soundId)
               .toList();
            List<String> steps = this.sounds.stream().filter(p -> p.kind().equals("step")).map(ClientGreatswordSounds.Played::soundId).distinct().toList();
            HageQa.result(script, "no carry draw or sheathe while drawn (no stance toggle)", transfers.isEmpty(), transfers.toString());
            HageQa.result(
               script,
               "alternating grass recordings",
               steps.size() >= 2 && List.of("grass1", "grass2", "grass3", "grass4").containsAll(steps),
               steps.toString()
            );
            HageQa.result(script, "authored grass replaces the player's vanilla step", this.vanillaSteps.isEmpty(), this.vanillaSteps.toString());
            HageQa.result(
               script, "walk has no attack ribbon", this.draws.stream().noneMatch(d -> d.ribbonVertices() > 0 || d.flecks() > 0), "draws " + this.draws.size()
            );
            this.verifyChannels(script);
         }
      );
   }

   private void clearTarget() {
      if (this.target != null) {
         this.remainingHealth.add(this.target.getHealth());
         this.target.discard();
         this.target = null;
      }
   }

   private void placeAtContact(ServerPlayer p, int strike) {
      this.clearTarget();
      this.target = targetAtContact(p, strike);
   }

   static Mob targetAtContact(ServerPlayer p, int strike) {
      CloverUnrealSword.Start start = CloverUnrealSword.start(p);
      if (start.strike() != strike) {
         throw new IllegalStateException("Expected strike " + strike + ", got " + start.strike());
      } else {
         double local = (ComboOneChain.contactFrame(strike) - ComboOneChain.startFrame(strike)) / 60.0;
         Vector3f travel = ComboOneMotion.strikeTravel(strike, local, new Vector3f());
         Vector3f steel = new Vector3f(0.0F, 0.0F, -21.0F);
         ComboOneMotion.sampleInPlace(ComboOneChain.phaseAt(strike, local)).sword(steel, new Vector3f());
         double yaw = Math.toRadians(start.yaw());
         double scale = 0.9375 * p.getScale();
         double x = scale * (travel.x + steel.x / 16.0F);
         double z = scale * (travel.z + steel.z / 16.0F);
         double wx = start.x() - Math.cos(yaw) * x + Math.sin(yaw) * z;
         double wz = start.z() - Math.sin(yaw) * x - Math.cos(yaw) * z;
         Husk target = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         if (target == null) {
            throw new IllegalStateException("Husk creation failed");
         } else {
            target.setNoAi(true);
            target.setNoGravity(true);
            target.setPersistenceRequired();
            target.setHealth(target.getMaxHealth());
            double feet = Math.max(p.getY(), p.getY() + scale * steel.y / 16.0 - target.getBbHeight() * 0.5);
            target.snapTo(wx, feet, wz, 180.0F, 0.0F);
            p.level().addFreshEntity(target);
            return target;
         }
      }
   }

   private void chain(ClientAudit.Script s, boolean withTargets) {
      String name = withTargets ? "enemy" : "empty";
      s.action(name + "_press_first_strike", GAME, 0.3F, (mc, script) -> {
         this.reset();
         this.trialName = name;
         tapAttack(mc);
      });

      for (int i = 0; i < ComboOneChain.COUNT; i++) {
         int index = i;
         int number = i + 1;
         s.waitFor(name + "_confirmed_" + number, GAME, 0.0F, 5.0F, mc -> CloverUnrealSword.start(mc.player).strike() == index);
         s.action(name + "_stage_contact_" + number, GAME, 0.0F, (mc, script) -> {
            if (index > 0) {
               HageQa.result(script, "five-leaf aura during swing " + number, this.drawnFiveLeaf(), "active steel, anti_magic");
            }

            if (withTargets) {
               HageQa.onServer(mc, p -> {
                  this.placeAtContact(p, index);
                  return null;
               });
            }

            if (index + 1 < ComboOneChain.COUNT) {
               tapAttack(mc);
            }

            if (!withTargets && index == 4) {
               mc.player.setYRot(55.0F);
            }
         });
         if (!withTargets && (number == 2 || number == 5) || withTargets && number == 3) {
            s.waitFor(
               name + "_visible_effect_" + number,
               GAME,
               0.0F,
               1.0F,
               mc -> this.draws.stream().anyMatch(d -> d.strike() == number && d.ribbonVertices() > 0 && d.emissiveVertices() > 0)
            );
            s.capture(name + "_painted_trail_" + number, GAME, 0.0F);
         }
      }

      s.waitFor(name + "_completed_finisher", GAME, 0.0F, 7.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      s.action(name + "_verify_effects", GAME, 0.3F, (mc, script) -> {
         if (withTargets) {
            HageQa.onServer(mc, p -> {
               this.clearTarget();
               return null;
            });
         }

         this.save(name);
         this.verifyChain(script, withTargets);
         this.trialName = null;
      });
   }

   private void recordDraw(Minecraft mc, ClientAudit.Script script, ComboOneTrailRenderer.Draw draw) {
      if (draw.entityId() == this.entityId) {
         this.draws.add(draw);
         if (this.trialName != null && draw.ribbonVertices() >= 3000 && draw.emissiveVertices() >= 1 && draw.flecks() >= 2) {
            int number = draw.strike();
            if ("empty".equals(this.trialName) && (number == 2 || number == 5) || "enemy".equals(this.trialName) && number == 3) {
               double frame = draw.sourceSeconds() * 60.0;
               if (!(frame < HIT_FRAMES.get(number - 1) - 1) && !(frame > HIT_FRAMES.get(number - 1) + 5)) {
                  String name = this.trialName + "_live_ink_" + number;
                  if (this.capturedFrames.putIfAbsent(name, draw) == null) {
                     Screenshot.grab(
                        script.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> mc.execute(() -> this.capturedFiles++)
                     );
                  }
               }
            }
         }
      }
   }

   private void verifyChannels(ClientAudit.Script s) {
      Map<String, Integer> expected = new LinkedHashMap<>();

      for (ClientGreatswordSounds.Played p : this.sounds) {
         String var6 = p.kind();

         String id = switch (var6) {
            case "whoosh" -> "whoosh_" + p.strike() + (p.frame() == 22.0 ? "_2" : "_1");
            case "draw" -> "draw_metal";
            case "sheathe" -> "sheathe_metal";
            default -> p.soundId();
         };
         expected.merge("greatsword/player/" + id, 1, Integer::sum);
      }

      HageQa.result(
         s,
         "actual decoded audio channels match every cue",
         !this.sounds.isEmpty() && expected.equals(this.channels),
         "native " + this.channels + ", expected " + expected
      );
   }

   private void remoteAudio(ClientAudit.Script s) {
      s.action(
         "stage_nearby_wielders_synchronized_first_strike",
         GAME,
         0.0F,
         (mc, script) -> {
            this.peer = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "SwordListenerQA"));
            int id = 1100000;

            while (mc.level.getEntity(id) != null) {
               id++;
            }

            this.peer.setId(id);
            this.peer.snapTo(mc.player.getX() + 3.0, mc.player.getY(), mc.player.getZ(), 0.0F, 0.0F);
            this.peer.setItemInHand(InteractionHand.MAIN_HAND, mc.player.getMainHandItem().copy());
            mc.level.addEntity(this.peer);
            ModeStatePayload held = ClientModes.get(mc.player.getId(), mc.level.getGameTime()).state();
            ClientModes.accept(ModeStatePayload.start(this.peer.getId(), held.moveId(), held.startTick(), this.peer.position(), 0.0F, this.peer.getY(), 0));
            this.peer
               .setData(CloverAttachments.TEST_SWORD_START, CloverUnrealSword.Start.first(mc.level.getGameTime(), 0.0F, this.peer.getX(), this.peer.getZ(), 0));
         }
      );
      s.waitFor(
         "world_space_mono_swing_comes_from_other_wielder",
         GAME,
         0.0F,
         3.0F,
         mc -> this.heardPeer != null && this.heardPeer.closerThan(this.peer.position(), 2.5) && !this.heardPeer.closerThan(mc.player.position(), 1.0)
      );
      s.action("remove_remote_wielder", GAME, 0.0F, (mc, script) -> this.peer.discard());
   }

   private void verifyChain(ClientAudit.Script s, boolean hit) {
      List<Integer> air = this.cueFrames("whoosh");
      List<Integer> hits = this.cueFrames("hit");
      List<Integer> ground = this.cueFrames("ground");
      HageQa.result(s, "six sword air passes", air.equals(AIR_FRAMES), air.toString());
      HageQa.result(s, "enemy contacts", hits.equals(hit ? HIT_FRAMES : List.of()), hits.toString());
      HageQa.result(s, "audible ground only on missed finisher", ground.equals(hit ? List.of() : List.of(170)), ground.toString());

      for (int i = 1; i <= ComboOneChain.COUNT; i++) {
         int strike = i;
         List<ComboOneTrailRenderer.Draw> visible = this.draws.stream().filter(d -> d.strike() == strike && d.ribbonVertices() > 0).toList();
         double maxError = visible.stream().mapToDouble(ComboOneTrailRenderer.Draw::attachmentError).max().orElse(100.0);
         boolean particles = this.draws
            .stream()
            .anyMatch(d -> d.strike() == strike && d.flecks() > 0 && d.globs() > 0 && d.emissiveVertices() > 0 && d.detachedDistance() > 0.005F);
         HageQa.result(
            s,
            "swing " + i + " paints attached emissive steel and detached ink",
            visible.stream().anyMatch(d -> d.emissiveVertices() > 0) && particles && maxError < 0.08,
            "ribbon draws=" + visible.size() + ", max anchor gap=" + maxError + ", detached=" + particles
         );
      }

      if (hit) {
         HageQa.result(
            s,
            "every contact wounds its target and the finisher hits hardest",
            this.remainingHealth.size() == 5
               && this.remainingHealth.stream().allMatch(hp -> hp < 20.0F)
               && this.remainingHealth.getLast() < this.remainingHealth.subList(0, 4).stream().min(Float::compare).orElse(0.0F),
            this.remainingHealth.toString()
         );
      }

      this.verifyChannels(s);
   }

   private List<Integer> cueFrames(String kind) {
      return this.sounds.stream().filter(p -> p.kind().equals(kind)).map(p -> (int)Math.round(p.frame())).sorted().toList();
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      NeoForge.EVENT_BUS.addListener(e -> this.clearTarget());
      s.command("daylight", GAME, 0.25F, "time set noon");
      s.command("clear", GAME, 0.25F, "weather clear");
      s.action(
         "equip_and_monitor_real_renderers",
         GAME,
         0.25F,
         (mc, script) -> {
            this.entityId = mc.player.getId();
            CloverBookFloatRenderer.observeMotion(sample -> {
               if (sample.entityId() == this.entityId) {
                  this.bookMotion = sample;
               }
            });
            this.camera = mc.options.getCameraType();
            this.hidden = mc.gui.hud.isHidden();
            if (this.hidden) {
               mc.gui.hud.toggle();
            }

            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);

            for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
               OptionInstance<Double> option = mc.options.getSoundSourceOptionInstance(bus);
               this.originalVolumes.put(bus, (Double)option.get());
               option.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
            }

            NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.channelListener);
            ClientGreatswordSounds.observe(p -> {
               if (p.entityId() == this.entityId) {
                  this.sounds.add(p);
               }
            });
            ComboOneTrailRenderer.observe(d -> this.recordDraw(mc, script, d));
            this.paintPixels = new UnrealSwordPaintPixels(
               script,
               "sword_pass",
               0.7F,
               draw -> {
                  double frame = draw.sourceSeconds() * 60.0;
                  return "empty".equals(this.trialName)
                     && draw.entityId() == this.entityId
                     && draw.strike() == 5
                     && frame >= 165.0
                     && frame <= 171.0
                     && draw.ribbonVertices() >= 3000
                     && draw.flecks() >= 2;
               }
            );
            ComboOneTrailRenderer.observePass(this.paintPixels);
            UnrealSwordScenario.equipAtQaSite(mc, p -> this.saved = p);
         }
      );
      s.waitFor("sword_equipped_and_grounded", GAME, 0.25F, 10.0F, mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround());
      HageQa.drawBook(s, "five_leaf", "asta");
      this.awaitClip(s, "initial_drawn_grimoire_sword", "idle_combat");
      this.movement(s);
      this.chain(s, false);
      s.action("enable_hostile_training_targets", GAME, 0.0F, (mc, script) -> HageQa.onServer(mc, p -> {
         p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
         return null;
      }));
      this.chain(s, true);
      s.waitFor("three_submitted_ribbon_framebuffers_written", GAME, 0.0F, 5.0F, mc -> this.capturedFiles == 3);
      s.waitFor("same_frame_paint_and_glow_readbacks_written", GAME, 0.0F, 5.0F, mc -> this.paintPixels.ready());
      s.action("measure_resolved_paint_and_halo", GAME, 0.0F, (mc, script) -> this.paintPixels.verify());
      this.remoteAudio(s);
      s.action(
         "archive_native_effect_diagnostics",
         GAME,
         0.25F,
         (mc, script) -> {
            CloverBookFloatRenderer.observeMotion(null);
            ClientGreatswordSounds.observe(null);
            ComboOneTrailRenderer.observe(null);
            ComboOneTrailRenderer.observePass(null);
            NeoForge.EVENT_BUS.unregister(this.channelListener);
            Files.writeString(
               script.output().resolve("unreal-sword-effects.json"),
               new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("trials", this.trials, "framebufferCaptures", this.capturedFrames))
            );
            this.originalVolumes.forEach((bus, level) -> mc.options.getSoundSourceOptionInstance(bus).set(level));
            mc.options.setCameraType(this.camera);
            if (mc.gui.hud.isHidden() != this.hidden) {
               mc.gui.hud.toggle();
            }
         }
      );
      UnrealSwordScenario.restoreHand(s, () -> this.saved);
      s.done(GAME, 0.1F);
   }

   private record Trial(String label, List<ClientGreatswordSounds.Played> sounds, List<ComboOneTrailRenderer.Draw> draws, Map<String, Integer> channels) {
   }
}
