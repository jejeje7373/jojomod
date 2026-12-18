package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatSwings;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MeleeContactRules;
import com.blockclover.combat.MeleeContactShape;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class M1FullComboScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1560;
   private static final double NEAR = 0.05;
   private final List<M1FullComboScenario.Case> cases = List.of(
      new M1FullComboScenario.Case("queued", clicks(true), false, 1.23),
      new M1FullComboScenario.Case("late", clicks(false), false, 1.23),
      new M1FullComboScenario.Case("queued_knockback", clicks(true), true, 1.23),
      new M1FullComboScenario.Case("range_2_0", clicks(true), true, 2.0),
      new M1FullComboScenario.Case("moving_enemy", clicks(true), true, 1.65, 0.035, 0.055)
   );
   private final Set<Integer> drawnSteps = new HashSet<>();
   private final Set<Integer> capturedSteps = new HashSet<>();
   private final List<String> rows = Collections.synchronizedList(new ArrayList<>());
   private final List<String> summary = new ArrayList<>();
   private final List<String> audioLog = Collections.synchronizedList(new ArrayList<>());
   private volatile String lastClip = "";
   private final List<M1FullComboScenario.Touch> touches = new ArrayList<>();
   private final List<M1FullComboScenario.Blow> blows = new ArrayList<>();
   private final List<M1FullComboScenario.HeardSound> sounds = new ArrayList<>();
   private final List<Long> dummyHits = new ArrayList<>();
   private final Map<SoundSource, Double> savedVolumes = new EnumMap<>(SoundSource.class);
   private final Consumer<Pre> clientPreTick = this::clientPreTick;
   private final Consumer<Post> clientTick = this::clientTick;
   private final Consumer<net.neoforged.neoforge.client.event.RenderFrameEvent.Post> frameEnd = this::captureFrame;
   private final Consumer<net.neoforged.neoforge.event.tick.ServerTickEvent.Post> serverTick = this::serverTick;
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damage = this::damage;
   private final Consumer<PlaySoundSourceEvent> soundPlayed = this::soundPlayed;
   private volatile M1FullComboScenario.Case current;
   private volatile String label = "";
   private volatile Mob target;
   private volatile DrillProp dummyTarget;
   private volatile int targetId = -1;
   private volatile double minClearance = Double.POSITIVE_INFINITY;
   private volatile long lastDummyHitTick = Long.MIN_VALUE;
   private volatile long audioEpochNanos;
   private volatile boolean running;
   private volatile boolean crouchTesting;
   private volatile boolean sneakDown;
   private volatile boolean serverShiftDown;
   private volatile boolean sawCrouchBefore;
   private volatile boolean sawJabAfterCrouch;
   private volatile boolean sawCrouchAfterJab;
   private volatile boolean wantCrouchToPunchShot;
   private volatile boolean wantPunchToCrouchShot;
   private volatile boolean capturedFollowThrough;
   private volatile boolean capturedRecovery;
   private volatile boolean capturedIdle;
   private volatile boolean sawFinisherDrawn;
   private volatile boolean finisherReturnedToIdle;
   @Nullable
   private volatile Vec3 finisherApexFist;
   @Nullable
   private volatile Vec3 finisherSlamFist;
   @Nullable
   private volatile Vec3 finisherRecoveryFist;
   @Nullable
   private volatile String captureName;
   private int tick;
   private int t0 = -1;
   private int captureStep = -1;
   private ClientAudit.Script script;
   private Vec3 arena;
   private ServerPlayer owner;
   private CameraType camera;
   private CloverClientConfig.Framing framing;
   private Difficulty difficulty;
   private M1FullComboScenario.SavedPlayer saved;
   private boolean wasBattle;

   private static int[] clicks(boolean early) {
      int[] clicks = new int[5];
      int start = 0;

      for (int i = 0; i + 1 < clicks.length; i++) {
         int handoff = start + (int)MeleeComboChain.playerFrames(MeleeComboChain.chainFrames(i));
         int press = early ? (start + handoff) / 2 : handoff + 6;
         clicks[i + 1] = Math.ceilDiv(press, 3);
         start = early ? handoff : 3 * clicks[i + 1];
      }

      return clicks;
   }

   @Override
   public String description() {
      return "Whole unarmed M1 combo: every drawn limb contact against server windows, blows, dummy, moving enemy and SFX timing";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 1.0F, 90.0F, mc -> mc.level != null && mc.player != null);

      for (String command : List.of("gamerule spawn_mobs false", "weather clear", "time set noon", "gamerule advance_time false")) {
         s.command(command, GAME, 0.5F, command);
      }

      s.action(
         "stage",
         GAME,
         0.5F,
         (mc, a) -> {
            this.camera = mc.options.getCameraType();
            this.framing = CloverClientConfig.savedFraming();
            CloverClientConfig.saveFraming(new CloverClientConfig.Framing(this.framing.distance(), 0.0, 0.0));
            this.wasBattle = BattleMode.on();
            if (BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(
               mc,
               p -> {
                  this.owner = p;
                  this.saved = new M1FullComboScenario.SavedPlayer(
                     p.level().dimension(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode(),
                     p.getAbilities().flying,
                     p.getInventory().getSelectedSlot(),
                     p.getInventory().getItem(0).copy(),
                     p.getOffhandItem().copy(),
                     p.getHealth(),
                     (CloverPlayerGrimoire)p.getExistingDataOrNull(CloverAttachments.BOUND_GRIMOIRES)
                  );
                  this.difficulty = p.level().getServer().getWorldData().getDifficulty();
                  p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
                  p.setGameMode(GameType.SURVIVAL);
                  p.getAbilities().flying = false;
                  p.onUpdateAbilities();
                  p.getInventory().setSelectedSlot(0);
                  p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                  p.removeData(CloverAttachments.BOUND_GRIMOIRES);
                  ServerLevel level = p.level().getServer().overworld();
                  int y = level.getChunk(97, 97).getHeight(Types.MOTION_BLOCKING, 8, 8) + 1;
                  this.arena = new Vec3(1560.5, y, 1560.5);

                  for (int x = -6; x <= 6; x++) {
                     for (int z = -4; z <= 10; z++) {
                        level.setBlockAndUpdate(new BlockPos(1560 + x, y - 1, 1560 + z), Blocks.GRASS_BLOCK.defaultBlockState());

                        for (int h = 0; h < 4; h++) {
                           level.setBlockAndUpdate(new BlockPos(1560 + x, y + h, 1560 + z), Blocks.AIR.defaultBlockState());
                        }
                     }
                  }

                  for (Entity stale : level.getEntities(p, new AABB(this.arena, this.arena).inflate(32.0))) {
                     stale.discard();
                  }

                  p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
                  return null;
               }
            );
            mc.player.getInventory().setSelectedSlot(0);
            boolean waveCapture = System.getenv("ALSOFT_CONF") != null;

            for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
               OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
               this.savedVolumes.put(bus, (Double)knob.get());
               knob.set(waveCapture ? 1.0 : (bus == SoundSource.MASTER ? 1.0E-6 : 1.0));
            }

            this.audioEpochNanos = System.nanoTime();
            this.audioLog.add("case\twallMs\ttick\tstep\tlocal\tsound");
            NeoForge.EVENT_BUS.addListener(this.clientPreTick);
            NeoForge.EVENT_BUS.addListener(this.clientTick);
            NeoForge.EVENT_BUS.addListener(this.frameEnd);
            NeoForge.EVENT_BUS.addListener(this.serverTick);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damage);
            NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.soundPlayed);
            CharacterRenderer.observeSwordDraws(this::drawn);
            CombatSwings.probeMelee(this::probe);
            this.rows.add("case\tkind\ttick\tstep\tstart\tlocal\tdetail");
         }
      );
      s.waitFor("at_arena", GAME, 0.1F, 10.0F, mc -> mc.player.position().distanceTo(this.arena) < 0.3 && mc.player.onGround());
      boolean multiBlow = IntStream.range(0, 5).anyMatch(i -> MeleeComboChain.contacts(i).size() > 1);

      for (M1FullComboScenario.Case c : this.cases) {
         if (multiBlow) {
            this.run(s, c, "former_");
         }

         this.run(s, c, "");
      }

      this.run(s, new M1FullComboScenario.Case("out_of_reach", clicks(true), false, 18.0), "");
      this.run(s, new M1FullComboScenario.Case("finisher_front", clicks(true), false, 18.0), "");
      this.dummyTrial(s);
      this.crouchHandoff(s, "");
      s.action("bind_book_for_battle", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("lotus"));
         return null;
      }));
      HageQa.drawBook(s, "battle", "lotus");
      if (multiBlow) {
         this.run(s, this.cases.getFirst(), "battle_former_");
      }

      this.run(s, this.cases.getFirst(), "battle_");
      this.crouchHandoff(s, "battle_");
      s.action(
         "restore_and_report",
         GAME,
         0.0F,
         (mc, a) -> {
            this.crouchTesting = false;
            this.sneakDown = false;
            mc.options.keyShift.setDown(false);
            NeoForge.EVENT_BUS.unregister(this.clientPreTick);
            NeoForge.EVENT_BUS.unregister(this.clientTick);
            NeoForge.EVENT_BUS.unregister(this.frameEnd);
            NeoForge.EVENT_BUS.unregister(this.serverTick);
            NeoForge.EVENT_BUS.unregister(this.damage);
            NeoForge.EVENT_BUS.unregister(this.soundPlayed);
            this.savedVolumes.forEach((b, v) -> mc.options.getSoundSourceOptionInstance(b).set(v));
            MeleeContactRules.qaMainOnly = false;
            CharacterRenderer.observeSwordDraws(null);
            CombatSwings.probeMelee(null);
            if (BattleMode.on() != this.wasBattle) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            mc.options.setCameraType(this.camera);
            CloverClientConfig.saveFraming(this.framing);
            HageQa.onServer(
               mc,
               p -> {
                  if (this.target != null) {
                     this.target.discard();
                  }

                  if (this.saved.books() == null) {
                     p.removeData(CloverAttachments.BOUND_GRIMOIRES);
                  } else {
                     p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.books());
                  }

                  p.getInventory().setItem(0, this.saved.first());
                  p.getInventory().setSelectedSlot(this.saved.slot());
                  p.setItemInHand(InteractionHand.OFF_HAND, this.saved.offhand());
                  p.setGameMode(this.saved.mode());
                  p.getAbilities().flying = this.saved.flying();
                  p.onUpdateAbilities();
                  p.setHealth(this.saved.health());
                  p.teleportTo(
                     p.level().getServer().getLevel(this.saved.level()),
                     this.saved.feet().x,
                     this.saved.feet().y,
                     this.saved.feet().z,
                     Set.of(),
                     this.saved.yaw(),
                     this.saved.pitch(),
                     true
                  );
                  p.level().getServer().setDifficulty(this.difficulty, true);
                  return null;
               }
            );
            mc.player.getInventory().setSelectedSlot(this.saved.slot());
            Files.write(a.output().resolve("m1_full_combo.tsv"), this.rows);
            Files.write(a.output().resolve("m1_full_combo_summary.txt"), this.summary);
            Files.write(a.output().resolve("m1_full_combo_audio.tsv"), this.audioLog);
         }
      );
      s.done(GAME, 0.25F);
   }

   private void run(ClientAudit.Script s, M1FullComboScenario.Case c, String prefix) {
      String name = prefix + c.name();
      s.action(name + "_place", GAME, 0.1F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            CloverMeleeCombo.stop(p);
            ServerLevel level = p.level().getServer().overworld();

            for (Entity stale : level.getEntities(p, new AABB(this.arena, this.arena).inflate(32.0))) {
               stale.discard();
            }

            p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            p.setHealth(p.getMaxHealth());
            Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
            if (!c.knockback()) {
               mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            }

            mob.setHealth(mob.getMaxHealth());
            mob.snapTo(this.arena.x, this.arena.y, this.arena.z + c.distance(), 180.0F, 0.0F);
            level.addFreshEntity(mob);
            this.target = mob;
            this.targetId = mob.getId();
            return null;
         });
         synchronized (this.touches) {
            this.touches.clear();
            this.blows.clear();
            this.sounds.clear();
            this.dummyHits.clear();
         }

         this.dummyTarget = null;
         this.minClearance = Double.POSITIVE_INFINITY;
         this.drawnSteps.clear();
         this.capturedSteps.clear();
         this.captureStep = -1;
         this.captureName = null;
         this.capturedFollowThrough = this.capturedRecovery = this.capturedIdle = false;
         this.sawFinisherDrawn = this.finisherReturnedToIdle = false;
         this.finisherApexFist = this.finisherSlamFist = this.finisherRecoveryFist = null;
         mc.options.setCameraType(c.name().equals("finisher_front") ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
         this.current = c;
         this.label = name;
         this.t0 = -1;
         this.tick = 0;
         MeleeContactRules.qaMainOnly = prefix.contains("former");
      });
      int[] steady = new int[]{0};
      s.waitFor(
         name + "_ready",
         GAME,
         0.2F,
         20.0F,
         mc -> {
            Entity foe = mc.level.getEntity(this.targetId);
            if (foe != null
               && mc.player.onGround()
               && !(mc.player.position().distanceTo(this.arena) > 0.3)
               && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())) {
               boolean noHitCase = c.name().equals("out_of_reach") || c.name().equals("finisher_front");
               float[] look = CloverAimMath.rotation(foe.getBoundingBox().getCenter().subtract(mc.player.getEyePosition()));
               mc.player.setYRot(look[0]);
               mc.player.yRotO = look[0];
               mc.player.setYHeadRot(look[0]);
               float pitch = c.name().equals("finisher_front") ? 0.0F : (c.name().equals("out_of_reach") ? -10.0F : look[1]);
               mc.player.setXRot(pitch);
               mc.player.xRotO = pitch;
               if (noHitCase) {
                  return ++steady[0] >= 20;
               } else {
                  CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
                  boolean on = pick.targetId() == this.targetId && mc.hitResult instanceof EntityHitResult e && e.getEntity() == foe;
                  steady[0] = on ? steady[0] + 1 : 0;
                  return steady[0] >= 5;
               }
            } else {
               return false;
            }
         }
      );
      s.action(
         name + "_go",
         GAME,
         0.0F,
         (mc, a) -> {
            a.log(
               "M1FULL "
                  + name
                  + " arena "
                  + v(this.arena)
                  + " feet "
                  + v(mc.player.position())
                  + " ground "
                  + mc.player.onGround()
                  + " dimension "
                  + String.valueOf(mc.level.dimension())
                  + " target visible "
                  + (mc.level.getEntity(this.targetId) != null)
                  + " aim yaw "
                  + f(mc.player.getYRot())
                  + " pitch "
                  + f(mc.player.getXRot())
                  + " pick "
                  + (
                     mc.hitResult instanceof EntityHitResult e
                        ? "entity " + e.getEntity().getId()
                        : String.valueOf(mc.hitResult == null ? null : mc.hitResult.getType())
                  )
            );
            this.running = true;
         }
      );
      int last = c.clicks()[c.clicks().length - 1];
      s.waitFor(
         name + "_finished",
         GAME,
         0.0F,
         14.0F,
         mc -> this.t0 >= 0 && this.tick - this.t0 > last + 50 && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
      );
      s.action(name + "_record", GAME, 0.0F, (mc, a) -> {
         this.running = false;
         if (c.name().equals("finisher_front")) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }

         HageQa.onServer(mc, p -> null);
         MeleeContactRules.qaMainOnly = false;
         this.report(a, name, prefix.contains("former"), c.name().equals("out_of_reach") || c.name().equals("finisher_front"));
      });
   }

   private void dummyTrial(ClientAudit.Script s) {
      String name = "dummy_5hit";
      M1FullComboScenario.Case dummyCase = new M1FullComboScenario.Case(name, clicks(true), false, 1.8);
      Vec3[] anchorRef = new Vec3[]{null};
      s.action(name + "_enter_hage_yard", GAME, 0.2F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
               this.target = null;
            }

            CloverMeleeCombo.stop(p);
            ServerLevel hage = HageQa.hage(p);
            List<Vec3> anchors = SiteGround.anchors("yard", "dummy");
            Vec3 post = anchors.getFirst();
            anchorRef[0] = post;
            p.teleportTo(hage, post.x, post.y, post.z - 1.8, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            return null;
         });
         synchronized (this.touches) {
            this.touches.clear();
            this.blows.clear();
            this.sounds.clear();
            this.dummyHits.clear();
         }

         this.dummyTarget = null;
         this.targetId = -1;
         this.minClearance = Double.POSITIVE_INFINITY;
         this.lastDummyHitTick = Long.MIN_VALUE;
         this.drawnSteps.clear();
         this.capturedSteps.clear();
         this.captureStep = -1;
         this.captureName = null;
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.current = dummyCase;
         this.label = name;
         this.t0 = -1;
         this.tick = 0;
      });
      int[] steady = new int[]{0};
      s.waitFor(
         name + "_dummy_ready",
         GAME,
         0.2F,
         25.0F,
         mc -> {
            if (anchorRef[0] != null && mc.level.dimension() == HageWorld.LEVEL && mc.player.onGround()) {
               List<DrillProp> props = mc.level
                  .getEntitiesOfClass(DrillProp.class, new AABB(anchorRef[0], anchorRef[0]).inflate(0.6), propx -> propx.kind() == DrillProp.Kind.DUMMY);
               if (props.isEmpty()) {
                  return false;
               } else {
                  DrillProp prop = props.getFirst();
                  this.targetId = prop.getId();
                  float[] look = CloverAimMath.rotation(prop.getBoundingBox().getCenter().subtract(mc.player.getEyePosition()));
                  mc.player.setYRot(look[0]);
                  mc.player.yRotO = look[0];
                  mc.player.setYHeadRot(look[0]);
                  mc.player.setXRot(look[1]);
                  mc.player.xRotO = look[1];
                  CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
                  boolean on = pick.targetId() == prop.getId();
                  steady[0] = on ? steady[0] + 1 : 0;
                  return steady[0] >= 5;
               }
            } else {
               return false;
            }
         }
      );
      s.action(
         name + "_go",
         GAME,
         0.0F,
         (mc, a) -> {
            HageQa.onServer(
               mc,
               p -> {
                  List<DrillProp> serverProps = p.level()
                     .getEntitiesOfClass(DrillProp.class, new AABB(anchorRef[0], anchorRef[0]).inflate(0.6), dp -> dp.kind() == DrillProp.Kind.DUMMY);
                  if (!serverProps.isEmpty()) {
                     this.dummyTarget = serverProps.getFirst();
                  }

                  return null;
               }
            );
            a.log("M1FULL " + name + " feet " + v(mc.player.position()) + " dummy " + v(anchorRef[0]) + " serverDummy " + (this.dummyTarget != null));
            this.running = true;
         }
      );
      int last = dummyCase.clicks()[dummyCase.clicks().length - 1];
      s.waitFor(
         name + "_finished",
         GAME,
         0.0F,
         14.0F,
         mc -> this.t0 >= 0 && this.tick - this.t0 > last + 50 && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
      );
      s.action(
         name + "_record",
         GAME,
         0.0F,
         (mc, a) -> {
            this.running = false;
            List<Long> hits;
            List<M1FullComboScenario.HeardSound> heard;
            synchronized (this.touches) {
               hits = new ArrayList<>(this.dummyHits);
               heard = new ArrayList<>(this.sounds);
            }

            List<String> impactSounds = heard.stream().filter(hs -> hs.key().startsWith("melee_punch_")).map(M1FullComboScenario.HeardSound::key).toList();
            List<String> airSounds = heard.stream().filter(hs -> hs.key().startsWith("melee_air_")).map(M1FullComboScenario.HeardSound::key).toList();
            String line = name
               + ": dummyHits="
               + hits.size()
               + " "
               + hits
               + " minClearance="
               + f(this.minClearance)
               + " impactSounds="
               + impactSounds
               + " airSounds="
               + airSounds;
            this.summary.add(line);
            a.log("M1FULL " + line);
            HageQa.result(a, name + "_all_5_registered", hits.size() == 5, line);
            HageQa.result(a, name + "_no_overlap", this.minClearance >= 0.14, "minClearance=" + f(this.minClearance));
            HageQa.result(
               a,
               name + "_impact_sounds",
               impactSounds.equals(List.of("melee_punch_snap", "melee_punch_body", "melee_punch_body", "melee_punch_body", "melee_punch_heavy")),
               impactSounds.toString()
            );
            this.dummyTarget = null;
            HageQa.onServer(mc, p -> {
               ServerLevel overworld = p.level().getServer().overworld();
               p.teleportTo(overworld, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
               return null;
            });
         }
      );
      s.waitFor(
         name + "_back_at_arena",
         GAME,
         0.2F,
         15.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.position().distanceTo(this.arena) < 0.5 && mc.player.onGround()
      );
   }

   private void crouchHandoff(ClientAudit.Script s, String prefix) {
      String name = prefix + "crouch_handoff";
      s.action(name + "_place", GAME, 0.1F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            if (this.target != null) {
               this.target.discard();
            }

            CloverMeleeCombo.stop(p);
            ServerLevel level = p.level().getServer().overworld();

            for (Entity stale : level.getEntities(p, new AABB(this.arena, this.arena).inflate(32.0))) {
               stale.discard();
            }

            p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            p.setHealth(p.getMaxHealth());
            Husk mob = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            mob.setNoAi(true);
            mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
            mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            mob.setHealth(mob.getMaxHealth());
            mob.snapTo(this.arena.x, this.arena.y, this.arena.z + 1.23, 180.0F, 0.0F);
            level.addFreshEntity(mob);
            this.target = mob;
            this.targetId = mob.getId();
            return null;
         });
         synchronized (this.touches) {
            this.touches.clear();
            this.blows.clear();
         }

         this.label = name;
         this.current = null;
         this.running = false;
         this.crouchTesting = true;
         this.sneakDown = false;
         this.sawCrouchBefore = this.sawJabAfterCrouch = this.sawCrouchAfterJab = false;
         this.wantCrouchToPunchShot = this.wantPunchToCrouchShot = false;
         this.captureName = null;
      });
      int[] steady = new int[]{0};
      s.waitFor(
         name + "_ready",
         GAME,
         0.2F,
         20.0F,
         mc -> {
            Entity foe = mc.level.getEntity(this.targetId);
            if (foe != null
               && mc.player.onGround()
               && !(mc.player.position().distanceTo(this.arena) > 0.3)
               && !mc.player.isCrouching()
               && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())) {
               float[] look = CloverAimMath.rotation(foe.getBoundingBox().getCenter().subtract(mc.player.getEyePosition()));
               mc.player.setYRot(look[0]);
               mc.player.yRotO = look[0];
               mc.player.setYHeadRot(look[0]);
               mc.player.setXRot(look[1]);
               mc.player.xRotO = look[1];
               CloverShoulderAim.StrikeAim pick = CloverShoulderAim.strikeAim(mc.player);
               boolean on = pick.targetId() == this.targetId && mc.hitResult instanceof EntityHitResult e && e.getEntity() == foe;
               steady[0] = on ? steady[0] + 1 : 0;
               return steady[0] >= 5;
            } else {
               return false;
            }
         }
      );
      long[] phaseTick = new long[]{0L};
      s.action(name + "_enter_crouch", GAME, 0.0F, (mc, a) -> {
         phaseTick[0] = mc.level.getGameTime();
         this.sneakDown = true;
      });
      s.waitFor(
         name + "_crouched",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.level.getGameTime() >= phaseTick[0] + 8L && mc.player.isCrouching() && mc.player.onGround() && this.sawCrouchBefore
      );
      s.action(name + "_release_crouch", GAME, 0.0F, (mc, a) -> {
         this.sneakDown = false;
         mc.options.keyShift.setDown(false);
      });
      s.waitFor(name + "_stand_for_jab", GAME, 0.0F, 6.0F, mc -> !mc.player.isShiftKeyDown() && !this.serverShiftDown && CloverMeleeCombo.supported(mc.player));
      s.action(name + "_press_m1", GAME, 0.0F, (mc, a) -> {
         this.wantCrouchToPunchShot = true;
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor(name + "_jab_landed", GAME, 0.0F, 6.0F, mc -> {
         MeleeComboChain.State st = CloverMeleeCombo.state(mc.player);
         boolean hit;
         synchronized (this.touches) {
            hit = this.blows.stream().anyMatch(b -> b.step() == 0 && b.amount() > 0.0F);
         }

         return this.sawJabAfterCrouch && hit && st.step() == 0 && st.localFrames(mc.level.getGameTime()) >= MeleeComboChain.contactFrame(0) + 1;
      });
      s.action(name + "_cancel_into_crouch", GAME, 0.0F, (mc, a) -> {
         phaseTick[0] = mc.level.getGameTime();
         this.wantPunchToCrouchShot = true;
         this.sneakDown = true;
      });
      s.waitFor(
         name + "_back_in_crouch",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.level.getGameTime() >= phaseTick[0] + 8L
            && !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime())
            && mc.player.isCrouching()
            && mc.player.onGround()
            && this.sawCrouchAfterJab
            && !this.wantPunchToCrouchShot
      );
      s.action(name + "_stand_again", GAME, 0.0F, (mc, a) -> {
         this.sneakDown = false;
         mc.options.keyShift.setDown(false);
      });
      s.waitFor(name + "_settled", GAME, 0.0F, 8.0F, mc -> !mc.player.isCrouching() && !this.serverShiftDown);
      s.action(
         name + "_record",
         GAME,
         0.0F,
         (mc, a) -> {
            this.crouchTesting = false;
            List<M1FullComboScenario.Blow> landed;
            synchronized (this.touches) {
               landed = new ArrayList<>(this.blows);
            }

            boolean hit = landed.size() == 1 && landed.getFirst().step() == 0 && landed.getFirst().amount() > 0.0F;
            String line = name
               + ": crouchBefore="
               + this.sawCrouchBefore
               + " jabAfterCrouch="
               + this.sawJabAfterCrouch
               + " crouchAfterJab="
               + this.sawCrouchAfterJab
               + " blows="
               + landed;
            this.summary.add(line);
            a.log("M1FULL " + line);
            HageQa.result(a, name + "_enter", this.sawCrouchBefore, line);
            HageQa.result(a, name + "_to_punch", this.sawJabAfterCrouch && hit, line);
            HageQa.result(a, name + "_to_crouch", this.sawCrouchAfterJab && mc.player.onGround(), line);
         }
      );
   }

   private void clientPreTick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.crouchTesting && mc.player != null) {
         mc.options.keyShift.setDown(this.sneakDown);
      }
   }

   private void clientTick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      M1FullComboScenario.Case c = this.current;
      if (this.running && c != null && mc.player != null && mc.level != null) {
         this.tick++;
         if (this.t0 < 0) {
            this.t0 = this.tick;
         }

         for (int at : c.clicks()) {
            if (at == this.tick - this.t0) {
               KeyMapping.click(mc.options.keyAttack.getKey());
            }
         }
      }
   }

   private void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      Mob mob = this.target;
      DrillProp prop = this.dummyTarget;
      ServerPlayer p = this.owner;
      if (p != null) {
         this.serverShiftDown = p.isShiftKeyDown();
      }

      if (this.running && p != null) {
         long now = p.level().getGameTime();
         MeleeComboChain.State st = CloverMeleeCombo.state(p);
         String strike = st.step() < 0 ? "-" : String.valueOf(st.step());
         double local = st.step() < 0 ? -1.0 : st.localFrames(now);
         if (prop != null && !prop.isRemoved() && prop.level() == p.level()) {
            double g = gap(p.getBoundingBox(), prop.getBoundingBox());
            if (g < this.minClearance) {
               this.minClearance = g;
            }

            long since = prop.sinceHit();
            if (since >= 0L) {
               long hitAt = now - since;
               if (hitAt > this.lastDummyHitTick && since <= 1L) {
                  this.lastDummyHitTick = hitAt;
                  synchronized (this.touches) {
                     this.dummyHits.add(hitAt);
                  }

                  this.rows
                     .add(this.label + "\tdummy_hit\t" + now + "\t" + strike + "\t" + st.startFrame() + "\t" + f(local) + "\thitAt " + hitAt + " gap " + f(g));
               }
            }
         } else if (mob != null) {
            M1FullComboScenario.Case c = this.current;
            if (c != null && (c.vx() != 0.0 || c.vz() != 0.0) && mob.isAlive() && this.t0 >= 0) {
               mob.setPos(mob.getX() + c.vx(), mob.getY(), mob.getZ() + c.vz());
            }

            double gx = gap(p.getBoundingBox(), mob.getBoundingBox());
            if (gx < this.minClearance) {
               this.minClearance = gx;
            }

            this.rows
               .add(
                  this.label
                     + "\tserver\t"
                     + now
                     + "\t"
                     + strike
                     + "\t"
                     + st.startFrame()
                     + "\t"
                     + f(local)
                     + "\thp "
                     + f(mob.getHealth())
                     + " hurtTime "
                     + mob.hurtTime
                     + " invulnerable "
                     + mob.invulnerableTime
                     + " foe "
                     + v(mob.position())
                     + " feet "
                     + v(p.position())
                     + " gap "
                     + f(gx)
                     + (st.queued() ? " queued" : "")
                     + " alive "
                     + mob.isAlive()
                     + " harm "
                     + Combat.canHarm(p, mob)
                     + " pose "
                     + mob.getPose()
                     + " focus "
                     + st.targetId()
               );
         }
      }
   }

   private void soundPlayed(PlaySoundSourceEvent event) {
      if (this.running) {
         Identifier id = event.getSound().getIdentifier();
         if (id.getNamespace().equals("blockclover")) {
            String path = id.getPath();
            if (path.startsWith("moves/melee_") || path.startsWith("moves/brawl_")) {
               String key = path.substring("moves/".length());
               Minecraft mc = Minecraft.getInstance();
               long tickNow = mc.level == null ? -1L : mc.level.getGameTime();
               MeleeComboChain.State st = mc.player == null ? MeleeComboChain.State.NONE : CloverMeleeCombo.state(mc.player);
               int step = st.step();
               double local = step >= 0 && tickNow >= 0L ? st.localFrames(tickNow) : -1.0;
               double wallMs = (System.nanoTime() - this.audioEpochNanos) / 1000000.0;
               synchronized (this.touches) {
                  this.sounds.add(new M1FullComboScenario.HeardSound(tickNow, step, local, wallMs, key));
               }

               this.audioLog.add(this.label + "\t" + String.format("%.1f", wallMs) + "\t" + tickNow + "\t" + step + "\t" + f(local) + "\t" + key);
               this.rows
                  .add(
                     this.label
                        + "\tsound\t"
                        + tickNow
                        + "\t"
                        + step
                        + "\t"
                        + st.startFrame()
                        + "\t"
                        + f(local)
                        + "\t"
                        + key
                        + " wallMs "
                        + String.format("%.1f", wallMs)
                  );
            }
         }
      }
   }

   private void probe(ServerPlayer p, int step, List<MeleeContactShape.Box> sweep) {
      Mob mob = this.target;
      if (mob != null && p == this.owner && this.running) {
         MeleeComboChain.State st = CloverMeleeCombo.state(p);
         long now = p.level().getGameTime();
         boolean touched = false;
         double nearest = Double.POSITIVE_INFINITY;

         for (MeleeContactShape.Box shape : sweep) {
            touched |= shape.touches(mob.getBoundingBox());
            Vec3 c = shape.center();
            AABB b = mob.getBoundingBox();
            nearest = Math.min(
               nearest,
               Math.sqrt(
                  Math.pow(Math.max(0.0, Math.max(b.minX - c.x, c.x - b.maxX)), 2.0)
                     + Math.pow(Math.max(0.0, Math.max(b.minY - c.y, c.y - b.maxY)), 2.0)
                     + Math.pow(Math.max(0.0, Math.max(b.minZ - c.z, c.z - b.maxZ)), 2.0)
               )
            );
         }

         this.rows
            .add(
               this.label
                  + "\tprobe\t"
                  + now
                  + "\t"
                  + step
                  + "\t"
                  + st.startFrame()
                  + "\t"
                  + f(st.localFrames(now))
                  + "\ttouch "
                  + touched
                  + " centreGap "
                  + f(nearest)
                  + " limb "
                  + (sweep.isEmpty() ? "-" : v(sweep.getLast().center()))
            );
      }
   }

   private void damage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
      Mob mob = this.target;
      if (event.getEntity() == mob && this.owner != null && event.getSource().getEntity() == this.owner) {
         MeleeComboChain.State st = CloverMeleeCombo.state(this.owner);
         long now = this.owner.level().getGameTime();
         M1FullComboScenario.Blow blow = new M1FullComboScenario.Blow(now, st.step(), st.localFrames(now), event.getInflictedDamage(), mob.getHealth());
         synchronized (this.touches) {
            this.blows.add(blow);
         }

         this.rows
            .add(
               this.label
                  + "\tdamage\t"
                  + now
                  + "\t"
                  + st.step()
                  + "\t"
                  + st.startFrame()
                  + "\t"
                  + f(blow.local())
                  + "\tamount "
                  + f(blow.amount())
                  + " source "
                  + event.getSource().getMsgId()
                  + " hpAfter "
                  + f(mob.getHealth())
            );
      }
   }

   private void drawn(double gameTick, float bodyYaw, @Nullable String clip, @Nullable ComboOneMotion.Pose pose, float partial) {
      Minecraft mc = Minecraft.getInstance();
      if ((this.running || this.crouchTesting) && mc.player != null) {
         if (!String.valueOf(clip).equals(this.lastClip)) {
            this.lastClip = String.valueOf(clip);
            this.rows
               .add(
                  this.label
                     + "\tclip\t"
                     + f(gameTick)
                     + "\t-\t-\t-\t"
                     + clip
                     + " pose "
                     + (pose != null)
                     + " foe "
                     + (mc.level.getEntity(this.targetId) != null)
               );
         }

         if (clip != null && pose != null) {
            if (this.crouchTesting) {
               if (clip.startsWith("player/crouch")) {
                  if (!this.sawJabAfterCrouch) {
                     this.sawCrouchBefore = true;
                  } else {
                     this.sawCrouchAfterJab = true;
                     if (this.wantPunchToCrouchShot && this.captureName == null && clip.equals("player/crouch")) {
                        this.captureName = "m1_" + this.label.replace("crouch_handoff", "punch_to_crouch") + ".png";
                        this.wantPunchToCrouchShot = false;
                     }
                  }
               } else if (MeleeComboChain.clip(0).equals(clip)) {
                  this.sawJabAfterCrouch = true;
                  MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
                  double local = state.step() == 0 ? state.localFrames(gameTick) : -1.0;
                  if (this.wantCrouchToPunchShot
                     && this.captureName == null
                     && local >= MeleeComboChain.contactFrame(0) - 1
                     && local <= MeleeComboChain.contactFrame(0) + 4) {
                     this.captureName = "m1_" + this.label.replace("crouch_handoff", "crouch_to_punch") + ".png";
                     this.wantCrouchToPunchShot = false;
                  }
               }
            } else {
               MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
               if (this.sawFinisherDrawn && clip.startsWith("ue_melee_s2_idle")) {
                  this.finisherReturnedToIdle = true;
                  if (this.label.equals("finisher_front") && !this.capturedIdle && this.captureName == null) {
                     this.capturedIdle = true;
                     this.captureName = "m1_finisher_front_idle.png";
                     this.rows.add(this.label + "\tcapture\t" + f(gameTick) + "\t-\t-\t-\t" + clip + "_idle");
                  }
               }

               if (state.step() >= 0) {
                  boolean advanced = state.queued() && gameTick * 3.0 >= state.handoffFrame();
                  int step = advanced ? (state.step() + 1) % 5 : state.step();
                  if (MeleeComboChain.clip(step).equals(clip)) {
                     this.drawnSteps.add(step);
                     Entity foe = mc.level.getEntity(this.targetId);
                     if (foe != null) {
                        long start = advanced ? state.handoffFrame() : state.startFrame();
                        double local = (gameTick * 3.0 - start) * MeleeComboChain.playerRate();
                        if (!(local < 0.0) && !(local > MeleeComboChain.durationFrames(step))) {
                           Vec3 feet = mc.player.getPosition(partial);
                           if (step == 4) {
                              this.sawFinisherDrawn = true;
                              Vec3 rf = MeleeContactShape.at(pose, MeleeContactShape.Limb.RIGHT_FIST, feet, bodyYaw, mc.player.getScale())
                                 .center()
                                 .subtract(feet);
                              if (local >= 24.0 && local <= 32.0 && (this.finisherApexFist == null || rf.y > this.finisherApexFist.y)) {
                                 this.finisherApexFist = rf;
                              }

                              if (local >= 34.0 && local <= 39.0 && (this.finisherSlamFist == null || rf.y < this.finisherSlamFist.y)) {
                                 this.finisherSlamFist = rf;
                              }

                              if (local >= 84.0 && local <= 95.0 && (this.finisherRecoveryFist == null || rf.y > this.finisherRecoveryFist.y)) {
                                 this.finisherRecoveryFist = rf;
                              }
                           }

                           AABB body = foe.getBoundingBox().move(foe.getPosition(partial).subtract(foe.position()));
                           if (this.label.equals("queued")
                              && this.captureName == null
                              && !this.capturedSteps.contains(step)
                              && local >= MeleeComboChain.contactFrame(step) - 1
                              && local <= MeleeComboChain.contactFrame(step) + 4) {
                              this.captureStep = step;
                              this.captureName = "m1_full_strike_" + (step + 1) + ".png";
                              this.rows.add(this.label + "\tcapture\t" + f(gameTick) + "\t" + step + "\t" + start + "\t" + f(local) + "\t" + clip);
                           } else if (this.label.equals("queued")
                              && this.captureName == null
                              && step == 4
                              && !this.capturedFollowThrough
                              && local >= 27.0
                              && local <= 32.0) {
                              this.capturedFollowThrough = true;
                              this.captureName = "m1_full_strike_5_apex.png";
                              this.rows.add(this.label + "\tcapture\t" + f(gameTick) + "\t" + step + "\t" + start + "\t" + f(local) + "\t" + clip + "_apex");
                           } else if (this.label.equals("queued")
                              && this.captureName == null
                              && step == 4
                              && this.capturedSteps.contains(step)
                              && !this.capturedRecovery
                              && local >= 84.0
                              && local <= 95.0) {
                              this.capturedRecovery = true;
                              this.captureName = "m1_full_strike_5_recovery.png";
                              this.rows
                                 .add(this.label + "\tcapture\t" + f(gameTick) + "\t" + step + "\t" + start + "\t" + f(local) + "\t" + clip + "_recovery");
                           } else if ((this.label.equals("moving_enemy") || this.label.equals("dummy_5hit"))
                              && this.captureName == null
                              && step == 4
                              && !this.capturedSteps.contains(step)
                              && local >= MeleeComboChain.contactFrame(step) - 1
                              && local <= MeleeComboChain.contactFrame(step) + 4) {
                              this.captureStep = step;
                              this.captureName = "m1_" + this.label + "_strike_5.png";
                              this.rows.add(this.label + "\tcapture\t" + f(gameTick) + "\t" + step + "\t" + start + "\t" + f(local) + "\t" + clip);
                           } else if (this.label.equals("finisher_front") && this.captureName == null && step == 4) {
                              if (!this.capturedFollowThrough && local >= 27.0 && local <= 32.0) {
                                 this.capturedFollowThrough = true;
                                 this.captureName = "m1_finisher_front_apex.png";
                                 this.rows.add(this.label + "\tcapture\t" + f(gameTick) + "\t" + step + "\t" + start + "\t" + f(local) + "\tfront_apex");
                              } else if (!this.capturedSteps.contains(step) && local >= 35.0 && local <= 39.0) {
                                 this.captureStep = step;
                                 this.captureName = "m1_finisher_front_slam.png";
                                 this.rows.add(this.label + "\tcapture\t" + f(gameTick) + "\t" + step + "\t" + start + "\t" + f(local) + "\tfront_slam");
                              } else if (this.capturedSteps.contains(step) && !this.capturedRecovery && local >= 84.0 && local <= 95.0) {
                                 this.capturedRecovery = true;
                                 this.captureName = "m1_finisher_front_recovery.png";
                                 this.rows.add(this.label + "\tcapture\t" + f(gameTick) + "\t" + step + "\t" + start + "\t" + f(local) + "\tfront_recovery");
                              }
                           }

                           for (MeleeContactShape.Limb limb : MeleeContactShape.Limb.values()) {
                              MeleeContactShape.Box box = MeleeContactShape.at(pose, limb, feet, bodyYaw, mc.player.getScale());
                              double gap = box.touches(body) ? 0.0 : (box.touches(body.inflate(0.05)) ? 0.05 : -1.0);
                              if (!(gap < 0.0)) {
                                 double relY = box.center().y - feet.y;
                                 synchronized (this.touches) {
                                    this.touches.add(new M1FullComboScenario.Touch(start, step, limb, local, gap, relY));
                                 }

                                 this.rows
                                    .add(
                                       this.label
                                          + "\tdrawn\t"
                                          + f(gameTick)
                                          + "\t"
                                          + step
                                          + "\t"
                                          + start
                                          + "\t"
                                          + f(local)
                                          + "\t"
                                          + limb
                                          + (gap == 0.0 ? " overlap" : " within 0.05")
                                          + " limb "
                                          + v(box.center())
                                    );
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private void captureFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
      String image = this.captureName;
      if (image != null) {
         Minecraft mc = Minecraft.getInstance();
         Screenshot.grab(this.script.output().toFile(), image, mc.gameRenderer.mainRenderTarget(), 1, message -> {});
         if (this.captureStep >= 0) {
            this.capturedSteps.add(this.captureStep);
         }

         this.captureStep = -1;
         this.captureName = null;
      }
   }

   private void report(ClientAudit.Script a, String name, boolean mainOnly, boolean miss) {
      List<M1FullComboScenario.Touch> seen;
      List<M1FullComboScenario.Blow> landed;
      synchronized (this.touches) {
         seen = new ArrayList<>(this.touches);
         landed = new ArrayList<>(this.blows);
      }

      TreeMap<String, List<double[]>> groups = new TreeMap<>();

      for (M1FullComboScenario.Touch t : seen) {
         if (!(t.gap() > 0.0)) {
            List<double[]> list = groups.computeIfAbsent(t.start() + "|" + t.step() + "|" + t.limb(), k -> new ArrayList<>());
            if (!list.isEmpty() && !(t.frame() - list.getLast()[1] > 3.0)) {
               list.getLast()[1] = Math.max(list.getLast()[1], t.frame());
            } else {
               list.add(new double[]{t.frame(), t.frame()});
            }
         }
      }

      int contacts = 0;
      float total = 0.0F;

      for (M1FullComboScenario.Blow b : landed) {
         total += b.amount();
      }

      for (Entry<String, List<double[]>> entry : groups.entrySet()) {
         String[] key = entry.getKey().split("\\|");

         for (double[] span : entry.getValue()) {
            contacts++;
            String line = name
               + " contact step "
               + (Integer.parseInt(key[1]) + 1)
               + " "
               + key[2]
               + " frames "
               + f(span[0])
               + "-"
               + f(span[1])
               + " (strike start "
               + key[0]
               + ")";
            this.summary.add(line);
            a.log("M1FULL " + line);
         }
      }

      for (M1FullComboScenario.Blow b : landed) {
         String line = name
            + " blow tick "
            + b.tick()
            + " step "
            + (b.step() + 1)
            + " frame "
            + f(b.local())
            + " amount "
            + f(b.amount())
            + " hp "
            + f(b.health());
         this.summary.add(line);
         a.log("M1FULL " + line);
      }

      String line = name + " totals: " + contacts + " drawn limb contacts, " + landed.size() + " blows, " + f(total) + " damage";
      this.summary.add(line);
      a.log("M1FULL " + line);
      HageQa.result(a, name + "_all_steps_drawn", this.drawnSteps.size() == 5, "Submitted strike steps " + this.drawnSteps);
      if (name.equals("queued")) {
         HageQa.result(a, name + "_impact_frames", this.capturedSteps.size() == 5, "Captured strike steps " + this.capturedSteps);
         HageQa.result(
            a,
            name + "_finisher_followthrough",
            this.capturedFollowThrough && this.capturedRecovery,
            "Captured finisher follow-through=" + this.capturedFollowThrough + " recovery=" + this.capturedRecovery
         );
      }

      if (name.equals("queued") || name.equals("finisher_front")) {
         double apexY = this.finisherApexFist != null ? this.finisherApexFist.y : -1.0;
         double slamY = this.finisherSlamFist != null ? this.finisherSlamFist.y : 99.0;
         double drop = this.finisherApexFist != null && this.finisherSlamFist != null ? this.finisherApexFist.y - this.finisherSlamFist.y : -1.0;
         double recoverRise = this.finisherRecoveryFist != null && this.finisherSlamFist != null ? this.finisherRecoveryFist.y - this.finisherSlamFist.y : -1.0;
         String arcDetail = "apex="
            + v(this.finisherApexFist)
            + " slam="
            + v(this.finisherSlamFist)
            + " recovery="
            + v(this.finisherRecoveryFist)
            + " apexY="
            + f(apexY)
            + " slamY="
            + f(slamY)
            + " slamDrop="
            + f(drop)
            + " recoverRise="
            + f(recoverRise)
            + " idleReturn="
            + this.finisherReturnedToIdle;
         this.summary.add(name + " finisher_arc: " + arcDetail);
         a.log("M1FULL " + name + " finisher_arc: " + arcDetail);
         HageQa.result(a, name + "_finisher_arc", apexY >= 1.8 && slamY <= 0.35 && drop >= 1.5, arcDetail);
         HageQa.result(a, name + "_finisher_recovery", recoverRise >= 0.45 && this.finisherReturnedToIdle, arcDetail);
         if (name.equals("finisher_front")) {
            HageQa.result(
               a,
               name + "_front_captures",
               this.capturedSteps.contains(4) && this.capturedFollowThrough && this.capturedRecovery && this.capturedIdle,
               "slam="
                  + this.capturedSteps.contains(4)
                  + " apex="
                  + this.capturedFollowThrough
                  + " recovery="
                  + this.capturedRecovery
                  + " idle="
                  + this.capturedIdle
            );
         }
      }

      List<M1FullComboScenario.HeardSound> heard;
      synchronized (this.touches) {
         heard = new ArrayList<>(this.sounds);
      }

      List<String> impactSounds = heard.stream().filter(hs -> hs.key().startsWith("melee_punch_")).map(M1FullComboScenario.HeardSound::key).toList();
      if (miss && name.equals("out_of_reach")) {
         HageQa.result(a, name + "_no_impact_sfx", impactSounds.isEmpty(), "Expected 0 impact sounds on miss, got " + impactSounds);
      } else if (!miss && (name.equals("queued") || name.equals("range_2_0") || name.equals("moving_enemy"))) {
         HageQa.result(
            a,
            name + "_impact_sfx",
            impactSounds.equals(List.of("melee_punch_snap", "melee_punch_body", "melee_punch_body", "melee_punch_body", "melee_punch_heavy")),
            impactSounds.toString()
         );
         HageQa.result(a, name + "_no_hitbox_overlap", this.minClearance >= 0.14, "minClearance=" + f(this.minClearance));
      }

      if (!miss) {
         List<M1FullComboScenario.Touch> kicks = seen.stream()
            .filter(
               tx -> tx.gap() == 0.0
                  && tx.limb() != MeleeContactShape.Limb.LEFT_FIST
                  && tx.limb() != MeleeContactShape.Limb.RIGHT_FIST
                  && (
                     tx.step() < 4
                        ? tx.y() > 0.55
                        : (tx.limb() == MeleeContactShape.Limb.LEFT_FOOT || tx.limb() == MeleeContactShape.Limb.RIGHT_FOOT) && tx.y() > 0.55
                  )
            )
            .toList();
         boolean authoredFistsOnly = IntStream.range(0, 5)
            .allMatch(
               st -> MeleeComboChain.contacts(st)
                  .stream()
                  .allMatch(b -> b.limb() == MeleeContactShape.Limb.LEFT_FIST || b.limb() == MeleeContactShape.Limb.RIGHT_FIST)
            );
         HageQa.result(
            a,
            name + "_punches_only",
            kicks.isEmpty() && authoredFistsOnly,
            kicks.isEmpty() && authoredFistsOnly ? "Zero kick contacts across all 5 strikes" : "Unexpected kick contacts " + kicks
         );
         if (!name.contains("knockback") && !name.contains("moving") && !name.contains("range")) {
            boolean fistsMatch = true;

            for (int step = 0; step < 5; step++) {
               MeleeContactShape.Limb expectedLimb = MeleeComboChain.mainLimb(step);
               fistsMatch &= seen.stream().anyMatch(tx -> tx.gap() == 0.0 && tx.step() == step && tx.limb() == expectedLimb);
            }

            HageQa.result(a, name + "_authored_fists", fistsMatch, "Expected drawn fist contacts LEFT_FIST, RIGHT_FIST, LEFT_FIST, RIGHT_FIST, RIGHT_FIST");
         }
      }

      for (int step = 0; step < 5; step++) {
         int which = step;
         List<M1FullComboScenario.Blow> stage = landed.stream().filter(b -> b.step() == which).toList();
         List<MeleeContactRules.Contact> expected = MeleeComboChain.contacts(step).stream().filter(c -> !miss && (!mainOnly || c.main())).toList();
         boolean onTime = stage.size() == expected.size();

         for (int i = 0; onTime && i < stage.size(); i++) {
            double delay = stage.get(i).local() - expected.get(i).frame();
            onTime = delay >= 0.0 && delay <= 6.0 && stage.get(i).amount() > 0.0F;
         }

         HageQa.result(a, name + "_step_" + (step + 1), onTime, "Expected " + expected + ", server damage " + stage);
      }

      HageQa.result(
         a,
         name + "_target_hp",
         Math.abs(400.0F - this.target.getHealth() - total) < 0.01,
         "Damage events " + f(total) + ", target HP " + f(this.target.getHealth())
      );
   }

   private static double gap(AABB a, AABB b) {
      double dx = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
      double dz = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
      return Math.hypot(dx, dz);
   }

   private static String f(double d) {
      return String.format("%.2f", d);
   }

   private static String v(@Nullable Vec3 p) {
      return p == null ? "-" : String.format("(%.3f,%.3f,%.3f)", p.x, p.y, p.z);
   }

   private record Blow(long tick, int step, double local, float amount, float health) {
   }

   private record Case(String name, int[] clicks, boolean knockback, double distance, double vx, double vz) {
      Case(String name, int[] clicks, boolean knockback, double distance) {
         this(name, clicks, knockback, distance, 0.0, 0.0);
      }
   }

   private record HeardSound(long tick, int step, double local, double wallMs, String key) {
   }

   private record SavedPlayer(
      ResourceKey<Level> level,
      Vec3 feet,
      float yaw,
      float pitch,
      GameType mode,
      boolean flying,
      int slot,
      ItemStack first,
      ItemStack offhand,
      float health,
      @Nullable CloverPlayerGrimoire books
   ) {
   }

   private record Touch(long start, int step, MeleeContactShape.Limb limb, double frame, double gap, double y) {
   }
}
