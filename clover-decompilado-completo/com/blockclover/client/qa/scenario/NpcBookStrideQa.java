package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.BanditMagic;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.magic.BanditRoll;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent.Pre;
import org.joml.Vector3f;

public final class NpcBookStrideQa implements ClientQaScenario {
   private static final Class<?> WORLD = ClientAudit.AnyScreen.class;
   private final boolean solas;
   private final Map<BlockPos, BlockState> lamps = new LinkedHashMap<>();
   private volatile CloverPerson walker;
   private volatile double pace;
   private volatile double measuredSpeed;
   private Vec3 previous;
   private Vec3 site;
   private Vec3 home;
   private GameType mode;
   private long originalTime;
   private long until;
   private long pairedTick;
   private float originalYaw;
   private float originalPitch;
   private CameraType camera;
   private int fov;
   private int solar;
   private boolean hidden;
   private boolean advanceTime;
   private boolean setup;
   private boolean listening;
   private boolean side;
   private ArmorStand lens;
   private Vec3 eye;
   private Vec3 pairedPosition;
   private Vec3 pairedBook;
   private double pairedSeconds;
   private double phase;
   private double initialPhase;
   private double strideCycle;
   private long loopSince;
   private long firstPhaseTick;
   private String strideClip;
   private NpcBookStrideQa.Draw draw;
   private Runnable pendingPlate;
   private final Consumer<Post> shutter = e -> {
      if (this.pendingPlate != null) {
         this.pendingPlate.run();
      }
   };
   private final Consumer<Pre> steer = e -> {
      CloverPerson actor = this.walker;
      if (actor != null && e.getEntity() == actor && actor.level() instanceof ServerLevel && !(this.pace <= 0.0)) {
         actor.getMoveControl()
            .setWantedPosition(this.site.x, this.site.y, this.site.z + 80.0, Math.sqrt(this.pace / 44.0) / actor.getAttributeValue(Attributes.MOVEMENT_SPEED));
      }
   };
   private final Consumer<net.neoforged.neoforge.event.tick.EntityTickEvent.Post> measure = e -> {
      CloverPerson actor = this.walker;
      if (actor != null && e.getEntity() == actor && actor.level() instanceof ServerLevel) {
         Vec3 now = actor.position();
         if (this.previous != null) {
            this.measuredSpeed = 20.0 * now.subtract(this.previous).horizontalDistance();
         }

         this.previous = now;
      }
   };
   private final Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> follow = e -> this.follow(Minecraft.getInstance());
   private final Consumer<net.neoforged.neoforge.client.event.RenderLivingEvent.Post> observe = e -> {
      CloverPerson actor = this.walker;
      if (actor != null && e.getRenderState() instanceof AvatarRenderState state && state.id == actor.getId()) {
         ClientSwordLocomotion.Frame gait = (ClientSwordLocomotion.Frame)state.getRenderData(FighterPoses.WALKING);
         ComboOneMotion.Pose pose = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
         if (gait != null && pose != null) {
            Vector3f wrist = new Vector3f(6.0F, 12.0F, 0.0F);
            pose.transform("bipedRightForearm", wrist, new Vector3f());
            long tick = Minecraft.getInstance().level.getGameTime();
            if (this.draw == null || !this.draw.clip().equals(gait.clipId()) || tick - this.draw.tick() > 5L) {
               this.loopSince = tick;
            }

            this.draw = new NpcBookStrideQa.Draw(
               tick,
               gait.clipId(),
               gait.seconds(),
               ComboOneMotion.locomotionDuration(gait.clipId()),
               state.bodyRot,
               new Vec3(state.x, state.y, state.z),
               new Vec3(wrist)
            );
         } else {
            this.draw = null;
         }
      }
   };

   public NpcBookStrideQa() {
      this(false);
   }

   public NpcBookStrideQa(boolean solas) {
      this.solas = solas;
   }

   @Override
   public String description() {
      return "Moving bandit grimoires at four native stride phases from the right shoulder and side";
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor(
         "stride_world", WORLD, 0.0F, 60.0F, mc -> mc.level != null && mc.player != null && mc.gui.screen() == null && mc.getSingleplayerServer() != null
      );
      s.action("stride_setup", WORLD, 0.0F, (mc, a) -> {
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.hidden = mc.gui.hud.isHidden();
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level();
            this.home = p.position();
            this.originalYaw = p.getYRot();
            this.originalPitch = p.getXRot();
            this.mode = p.gameMode.getGameModeForPlayer();
            this.advanceTime = (Boolean)level.getGameRules().get(GameRules.ADVANCE_TIME);
            this.originalTime = level.getDefaultClockTime();
            int x = 978;
            int z = 951;
            level.getChunk(x >> 4, z >> 4);
            this.site = new Vec3(x + 0.5, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);

            for (int dz = 0; dz <= 48; dz += 5) {
               BlockPos pos = BlockPos.containing(this.site.add(2.0, 0.0, dz));
               this.lamps.put(pos, level.getBlockState(pos));
               level.setBlockAndUpdate(pos, Blocks.LANTERN.defaultBlockState());
            }

            level.getGameRules().set(GameRules.ADVANCE_TIME, false, level.getServer());
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(level, this.site.x - 2.0, this.site.y, this.site.z + 6.0, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
         this.setup = true;
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(40);
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }

         this.lens = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         this.view(mc, this.site, 0.0F);
         NeoForge.EVENT_BUS.addListener(Pre.class, this.steer);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.EntityTickEvent.Post.class, this.measure);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, this.follow);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLivingEvent.Post.class, this.observe);
         NeoForge.EVENT_BUS.addListener(Post.class, this.shutter);
         this.listening = true;
      });

      for (String lighting : List.of("day", "night")) {
         int wanted = lighting.equals("day") ? 6000 : 18000;
         s.command("stride_" + lighting + "_clock", WORLD, 0.0F, "time set " + wanted);
         s.waitFor("stride_" + lighting + "_light", WORLD, 0.0F, 10.0F, mc -> Math.floorMod(mc.level.getDefaultClockTime(), 24000) == wanted);
         s.action("stride_" + lighting + "_solar", WORLD, 0.0F, (mc, a) -> this.solar = wanted);

         for (boolean alert : List.of(false, true)) {
            for (boolean run : List.of(false, true)) {
               if (!this.solas || alert && run) {
                  this.trial(s, lighting, alert, run);
               }
            }
         }
      }

      s.action("stride_restore", WORLD, 0.0F, (mc, a) -> this.restore(mc));
      if (!this.solas) {
         BanditWarningQa.append(s);
      }

      s.done(WORLD, 0.0F);
   }

   private void trial(ClientAudit.Script s, String lighting, boolean alert, boolean run) {
      String state = alert ? "alert" : "calm";
      String gait = run ? "run" : "walk";
      String name = "stride_" + lighting + "_" + state + "_" + gait;
      s.action(name + "_walker", WORLD, 0.0F, (mc, a) -> {
         this.draw = null;
         this.side = false;
         this.view(mc, this.site, 0.0F);
         HageQa.onServer(mc, p -> {
            this.previous = null;
            this.measuredSpeed = 0.0;

            for (int ix = 0; ix < 1024; ix++) {
               CloverPerson actor = (CloverPerson)((EntityType)CloverNpcs.PERSON.get()).create(p.level(), EntitySpawnReason.COMMAND);
               if (actor == null) {
                  throw new IllegalStateException("Missing stride actor");
               }

               actor.setNpc("bandit");
               actor.snapTo(this.site.x, this.site.y, this.site.z, 0.0F, 0.0F);
               actor.setYBodyRot(0.0F);
               actor.setYHeadRot(0.0F);
               if (!FighterKits.attach(actor, "bandit", 5, null, "", null, false)) {
                  throw new IllegalStateException("Native bandit kit");
               }

               BanditRoll roll = BanditMagic.roll(actor);
               if (roll.cover().equals("common_three_leaf_b") && roll.element().equals("ice")) {
                  actor.setBrain(null);
                  actor.setSprinting(run);
                  actor.setData(CloverAttachments.FIGHTER_STANCE, FighterStance.IDLE.engaged(alert));
                  p.level().addFreshEntity(actor);
                  this.walker = actor;
                  return null;
               }

               actor.discard();
            }

            throw new IllegalStateException("Missing blue ice grimoire");
         });
      });
      s.waitFor(name + "_tracked", WORLD, 0.0F, 10.0F, mc -> this.readyBook(state));
      s.action(name + "_travel", WORLD, 0.0F, (mc, a) -> this.pace = run ? 6.55 : 3.2);
      s.waitFor(
         name + "_native_loop",
         WORLD,
         0.0F,
         14.0F,
         mc -> this.nativeLoop(gait)
            && this.draw.tick() - this.loopSince >= 20L
            && mc.level.getEntity(this.walker.getId()).isSprinting() == run
            && this.measuredSpeed > (run ? 5.3 : 1.6)
      );
      s.action(name + "_freeze", WORLD, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.level().getServer().tickRateManager().setFrozen(true);
         this.until = p.level().getGameTime();
         return null;
      }));
      s.waitFor(
         name + "_frozen", WORLD, 0.12F, 5.0F, mc -> mc.level.tickRateManager().isFrozen() && this.nativeLoop(gait) && this.draw.tick() >= this.until - 1L
      );

      for (int i = 0; i < 4; i++) {
         int index = i;
         String id = name + "_0" + (i + 1);
         s.action(id + "_sample", WORLD, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            int steps = index == 0 ? 0 : (int)Math.max(0L, this.firstPhaseTick + Math.round(index * this.strideCycle * 5.0) - p.level().getGameTime());
            this.until = p.level().getGameTime() + steps;
            if (steps > 0 && !p.level().getServer().tickRateManager().stepGameIfPaused(steps)) {
               throw new IllegalStateException("Unfrozen stride");
            } else {
               return null;
            }
         }));
         s.waitFor(id + "_arrived", WORLD, 0.1F, 6.0F, mc -> this.nativeLoop(gait) && this.draw.tick() >= this.until && mc.level.getGameTime() >= this.until);
         s.action(
            id + "_phase",
            WORLD,
            0.1F,
            (mc, a) -> {
               this.phase = this.draw.phase();
               if (index == 0) {
                  this.initialPhase = this.phase;
                  this.firstPhaseTick = this.draw.tick();
                  this.strideCycle = this.draw.cycle();
                  this.strideClip = this.draw.clip();
               }

               double wanted = (this.initialPhase + 0.25 * index) % 1.0;
               HageQa.result(
                  a,
                  id + "_native_phase",
                  this.nativeLoop(gait) && this.draw.clip().equals(this.strideClip) && Math.abs(Math.IEEEremainder(this.phase - wanted, 1.0)) < 0.14,
                  String.format(
                     Locale.ROOT, "%s %.4f / %.4f s; requested %.3f actual %.3f", this.draw.clip(), this.draw.seconds(), this.draw.cycle(), wanted, this.phase
                  )
               );
            }
         );

         for (boolean profile : List.of(false, true)) {
            String shot = id + (profile ? "_side" : "_right_shoulder");
            s.action(shot + "_camera", WORLD, 0.0F, (mc, a) -> {
               this.side = profile;
               this.follow(mc);
            });
            s.waitFor(
               shot + "_framed",
               WORLD,
               0.1F,
               6.0F,
               mc -> this.readyBook(state) && this.nativeLoop(gait) && mc.gameRenderer.mainCamera().position().distanceTo(this.eye) < 0.08
            );
            s.action(
               shot + "_arm_camera",
               WORLD,
               0.0F,
               (mc, a) -> this.pendingPlate = () -> {
                  if (this.readyBook(state) && this.nativeLoop(gait) && !(mc.gameRenderer.mainCamera().position().distanceTo(this.eye) >= 0.08)) {
                     NpcBooks.Sample book = NpcBooks.sample(this.walker.getId());
                     if (!profile) {
                        this.pairedSeconds = this.draw.seconds();
                        this.pairedTick = this.draw.tick();
                        this.pairedPosition = this.draw.feet();
                        this.pairedBook = book.position();
                     } else if (book.position().distanceTo(this.pairedBook) > 0.025) {
                        return;
                     }

                     Vec3 local = book.position().subtract(this.draw.feet()).yRot((float)Math.toRadians(this.draw.yaw() - 180.0F));
                     Vec3 cover = NpcBooks.coverFrame(this.walker.getId()).center();
                     boolean same = this.draw.tick() == this.pairedTick
                        && this.draw.clip().equals(this.strideClip)
                        && Math.abs(this.draw.seconds() - this.pairedSeconds) < 0.0501
                        && this.draw.feet().distanceTo(this.pairedPosition) < 0.045
                        && Math.abs(Math.IEEEremainder(this.draw.phase() - this.initialPhase - 0.25 * index, 1.0)) < 0.14;
                     HageQa.result(
                        a,
                        shot + "_transform",
                        same && Math.floorMod(mc.level.getDefaultClockTime(), 24000) == this.solar && this.measuredSpeed > (run ? 5.3 : 1.6),
                        String.format(
                           Locale.ROOT,
                           "tick=%d sun=%d speed=%.3f blocks/s clip=%s seconds=%.4f phase=%.4f bodyYaw=%.2f feet=%s book=%s bodyLocalBook=%s frontBoard=%s rightWristModelPx=%s eye=%s pairedBookDelta=%.4f",
                           this.draw.tick(),
                           this.solar,
                           this.measuredSpeed,
                           this.draw.clip(),
                           this.draw.seconds(),
                           this.draw.phase(),
                           this.draw.yaw(),
                           this.draw.feet(),
                           book.position(),
                           local,
                           cover,
                           this.draw.rightWrist(),
                           this.eye,
                           book.position().distanceTo(this.pairedBook)
                        )
                     );
                     this.pendingPlate = null;
                     a.captureFrame(mc, shot);
                  }
               }
            );
            s.waitFor(shot + "_exposed", WORLD, 0.0F, 8.0F, mc -> this.pendingPlate == null);
         }
      }

      s.action(name + "_retire", WORLD, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.pace = 0.0;
         this.walker.discard();
         this.walker = null;
         p.level().getServer().tickRateManager().setFrozen(false);
         return null;
      }));
   }

   private boolean readyBook(String state) {
      if (this.walker == null) {
         return false;
      } else {
         NpcBooks.Sample book = NpcBooks.sample(this.walker.getId());
         return book != null && book.state().equals(state) && book.edition().equals("common_three_leaf_b") && book.open() == 0.0;
      }
   }

   private boolean nativeLoop(String gait) {
      return this.draw != null && this.draw.clip().contains(gait) && this.draw.clip().contains("loop") && this.draw.cycle() > 0.0;
   }

   private void follow(Minecraft mc) {
      CloverPerson actor = this.walker;
      if (this.lens != null && actor != null && mc.level != null && mc.level.getEntity(actor.getId()) instanceof CloverPerson client) {
         float var5 = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
         this.view(mc, client.getPosition(var5), Mth.rotLerp(var5, client.yBodyRotO, client.yBodyRot));
      }
   }

   private void view(Minecraft mc, Vec3 feet, float yaw) {
      Vec3 forward = new Vec3(-Math.sin(Math.toRadians(yaw)), 0.0, Math.cos(Math.toRadians(yaw)));
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      Vec3 focus = feet.add(right.scale(0.24)).add(0.0, 1.03, 0.0);
      this.eye = focus.add(right.scale(this.side ? 3.1 : 1.5)).add(forward.scale(this.side ? 0.08 : -2.73)).add(0.0, this.side ? 0.2 : 0.62, 0.0);
      float[] look = CloverAimMath.rotation(focus.subtract(this.eye));
      this.lens.snapTo(this.eye.x, this.eye.y - this.lens.getEyeHeight(), this.eye.z, look[0], look[1]);
      this.lens.setYHeadRot(look[0]);
      if (mc.getCameraEntity() != this.lens) {
         mc.setCameraEntity(this.lens);
      }
   }

   private void restore(Minecraft mc) throws Exception {
      if (this.listening) {
         NeoForge.EVENT_BUS.unregister(this.steer);
         NeoForge.EVENT_BUS.unregister(this.measure);
         NeoForge.EVENT_BUS.unregister(this.follow);
         NeoForge.EVENT_BUS.unregister(this.observe);
         NeoForge.EVENT_BUS.unregister(this.shutter);
         this.pendingPlate = null;
         this.listening = false;
      }

      if (this.setup) {
         this.pace = 0.0;
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.camera);
         mc.options.fov().set(this.fov);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         CloverTaskCamera.setQaAllowFirstPerson(false);
         HageQa.onServer(
            mc,
            p -> {
               if (this.walker != null) {
                  this.walker.discard();
               }

               this.walker = null;
               ServerLevel level = p.level();
               level.getServer().tickRateManager().setFrozen(false);
               this.lamps.forEach(level::setBlockAndUpdate);
               level.getServer()
                  .getCommands()
                  .performPrefixedCommand(
                     level.getServer().createCommandSourceStack().withSuppressedOutput(), "time set " + Math.floorMod(this.originalTime, 24000)
                  );
               level.getGameRules().set(GameRules.ADVANCE_TIME, this.advanceTime, level.getServer());
               p.setGameMode(this.mode);
               p.teleportTo(level, this.home.x, this.home.y, this.home.z, Set.of(), this.originalYaw, this.originalPitch, true);
               return null;
            }
         );
         this.setup = false;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (mc.player != null && mc.getSingleplayerServer() != null) {
         try {
            if (!this.solas) {
               BanditWarningQa.cleanupActive(mc);
            }

            this.restore(mc);
         } catch (Exception var3) {
            throw new IllegalStateException("Stride fixture cleanup", var3);
         }
      }
   }

   private record Draw(long tick, String clip, double seconds, double cycle, float yaw, Vec3 feet, Vec3 rightWrist) {
      double phase() {
         return this.seconds / this.cycle;
      }
   }
}
