package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.DiscontinuousMovement;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class LuckSmoothM1AndStrafeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int LANE_X = 400;
   private static final int LANE_Z = 400;
   private static final float START_YAW = 0.0F;
   private static final float START_PITCH = 8.0F;
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final Map<String, Double> measuredSpeeds = new LinkedHashMap<>();
   private final List<LuckSmoothM1AndStrafeScenario.FrameSample> frameTrace = new ArrayList<>();
   private final Map<Long, LuckSmoothM1AndStrafeScenario.MoveTickSample> clientLane = new ConcurrentHashMap<>();
   private final Map<Long, LuckSmoothM1AndStrafeScenario.MoveTickSample> serverLane = new ConcurrentHashMap<>();
   private volatile boolean recordingFrames;
   private volatile long laneT0 = Long.MIN_VALUE;
   private volatile int laneDuration;
   private volatile boolean holdW;
   private volatile boolean holdS;
   private volatile boolean holdA;
   private volatile boolean holdD;
   private volatile boolean holdSprint;
   private Vec3 home;
   private float homeYaw;
   private float homePitch;
   private GameType oldMode;
   private CameraType oldView;
   private boolean oldToggleSprint;
   private double laneY;
   private CloverPlayerGrimoire oldBooks = CloverPlayerGrimoire.NONE;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private float restCamYaw;
   private float restCamPitch;
   private int startMoveRev;
   private Vec3 startPos;
   private double bootsWalkAttr;
   private double bootsStrafeAttr;
   private double bootsBackAttr;
   private Consumer<Post> frameListener;
   private Consumer<Pre> clientPreListener;
   private Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> clientPostListener;
   private Consumer<net.neoforged.neoforge.event.tick.PlayerTickEvent.Post> serverPostListener;

   @Override
   public String description() {
      return "Luck M1 per-frame camera/body smoothness (Boots, Gloves, Full Charge, free look) and Boots strafe/backpedal speeds";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("load_saved_player", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_saved_player", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.action("stage_luck_flat", GAME, 0.3F, this::stage);
      s.waitFor(
         "in_flat_lane",
         GAME,
         0.2F,
         15.0F,
         mc -> mc.level != null
            && mc.level.dimension() == Level.OVERWORLD
            && mc.gui.screen() == null
            && mc.player.onGround()
            && Math.hypot(mc.player.getX() - 400.5, mc.player.getZ() - 400.5) < 0.25
            && mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book
            && book.book().id().equals("luck")
      );
      s.waitForTicks("flat_settled", GAME, 0.0F, 20, 6.0F, mc -> {
         if (UnlockMoment.active()) {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         } else {
            return mc.gui.screen() == null;
         }
      });
      HageQa.drawBook(s, "luck_book", "luck");
      this.traceM1Loadout(s, "boots", true, false, 2, CloverLuckKit.DATA.combos().boots(), false);
      this.traceM1Loadout(s, "gloves", false, true, 1, CloverLuckKit.DATA.combos().gloves(), false);
      this.traceM1Loadout(s, "full_charge", true, true, 3, CloverLuckKit.DATA.combos().both(), false);
      this.traceM1Loadout(s, "boots_wasd_held", true, false, 2, CloverLuckKit.DATA.combos().boots(), true);
      this.testFreeLookDuringM1(s);
      this.measureSpeedLane(s, "bare_strafe_left", false, false, false, false, true, false, false);
      this.measureSpeedLane(s, "bare_backpedal", false, false, false, true, false, false, false);
      this.measureSpeedLane(s, "boots_walk_forward", true, false, true, false, false, false, false);
      this.measureSpeedLane(s, "boots_strafe_left", true, false, false, false, true, false, false);
      this.measureSpeedLane(s, "boots_strafe_right", true, false, false, false, false, true, false);
      this.measureSpeedLane(s, "boots_backpedal", true, false, false, true, false, false, false);
      this.measureSpeedLane(s, "boots_sprint_forward", true, false, true, false, false, false, true);
      this.measureSpeedLane(s, "full_charge_strafe_left", true, true, false, false, true, false, false);
      this.measureSpeedLane(s, "full_charge_backpedal", true, true, false, true, false, false, false);
      this.measureSpeedLane(s, "full_charge_sprint_forward", true, true, true, false, false, false, true);
      s.action("verify_speed_relations", GAME, 0.0F, this::verifySpeedRelations);
      s.action(
         "write_metrics",
         GAME,
         0.1F,
         (mc, a) -> Files.writeString(a.output().resolve("luck-m1-strafe-metrics.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.report))
      );
      s.action("restore", GAME, 0.2F, this::restore);
      s.done(GAME, 0.2F);
   }

   private void stage(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.oldView = mc.options.getCameraType();
      this.oldToggleSprint = (Boolean)mc.options.toggleSprint().get();
      mc.options.toggleSprint().set(false);
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("luck_grimoire"));
      HageQa.onServer(mc, p -> {
         this.home = p.position();
         this.homeYaw = p.getYRot();
         this.homePitch = p.getXRot();
         this.oldMode = p.gameMode();
         this.oldBooks = CloverPlayerGrimoire.of(p);
         Inventory inv = p.getInventory();

         for (int i = 0; i < inv.getContainerSize(); i++) {
            this.savedSlots.add(inv.getItem(i).copy());
         }

         inv.clearContent();
         inv.setSelectedSlot(0);
         inv.setItem(0, new ItemStack(item));
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("luck"));
         CloverPages.refresh(p);
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.removeAllEffects();
         p.getFoodData().setFoodLevel(20);
         p.setHealth(p.getMaxHealth());
         CloverMana.fill(p);
         ServerLevel level = p.level().getServer().overworld();
         this.laneY = level.getChunk(25, 25).getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 0, 0) + 1;
         p.setDeltaMovement(Vec3.ZERO);
         p.teleportTo(level, 400.5, this.laneY, 400.5, Set.of(), 0.0F, 8.0F, true);
         return null;
      });
      this.frameListener = e -> this.sampleFrame(Minecraft.getInstance());
      this.clientPreListener = e -> this.driveKeys(Minecraft.getInstance());
      this.clientPostListener = e -> this.sampleClientLane(Minecraft.getInstance());
      this.serverPostListener = e -> {
         if (e.getEntity() instanceof ServerPlayer sp && this.laneT0 != Long.MIN_VALUE) {
            long rel = sp.level().getGameTime() - this.laneT0;
            if (rel >= 0L && rel <= this.laneDuration + 4) {
               this.serverLane
                  .put(
                     rel,
                     new LuckSmoothM1AndStrafeScenario.MoveTickSample(
                        sp.getX(), sp.getZ(), sp.onGround(), sp.isSprinting(), sp.horizontalCollision, moveRev(sp)
                     )
                  );
            }
         }
      };
      NeoForge.EVENT_BUS.addListener(Post.class, this.frameListener);
      NeoForge.EVENT_BUS.addListener(Pre.class, this.clientPreListener);
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, this.clientPostListener);
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post.class, this.serverPostListener);
   }

   private void equipLoadout(ClientAudit.Script s, String prefix, boolean boots, boolean gloves) {
      int[] retry = new int[]{0};
      s.waitFor(prefix + "_equip", GAME, 0.0F, 14.0F, mc -> {
         CloverLuckStatus st = CloverLuckStatus.of(mc.player);
         if (st.boots() == boots && st.gloves() == gloves) {
            long now = mc.level.getGameTime();
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
            boolean castFree = cast == null || !CloverLuckKit.isPage(cast.moveId()) || now - cast.startTick() >= CloverLuckKit.page(cast.moveId()).busyTo();
            return castFree && st.meleeStep() < 0 && !server(mc, CloverLuckCombat::busy);
         } else {
            if (retry[0]++ % 10 == 0) {
               server(mc, p -> {
                  CloverMana.fill(p);
                  return null;
               });
               HageQa.castPage(mc, st.boots() != boots ? "luck_thunder_god_boots" : "luck_thunder_god_gloves");
            }

            return false;
         }
      });
   }

   private void resetOnLane(ClientAudit.Script s, String name) {
      s.action(name + "_reset_lane", GAME, 0.0F, (mc, a) -> {
         this.clearKeys(mc);
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            p.setDeltaMovement(Vec3.ZERO);
            p.setSprinting(false);
            ServerLevel level = p.level().getServer().overworld();
            return p.teleportTo(level, 400.5, this.laneY, 400.5, Set.of(), 0.0F, 8.0F, true);
         });
      });
      s.waitForTicks(
         name + "_lane_settled",
         GAME,
         0.0F,
         12,
         8.0F,
         mc -> mc.player.onGround()
            && Math.hypot(mc.player.getX() - 400.5, mc.player.getZ() - 400.5) < 0.08
            && Math.abs(Mth.wrapDegrees(mc.player.getYRot() - 0.0F)) < 0.05F
      );
   }

   private void traceM1Loadout(
      ClientAudit.Script s, String name, boolean boots, boolean gloves, int form, List<CloverLuckKit.ComboStep> chain, boolean holdForwardKey
   ) {
      this.equipLoadout(s, name, boots, gloves);
      this.resetOnLane(s, name);
      s.action(name + "_begin_trace", GAME, 0.25F, (mc, a) -> {
         Camera cam = mc.gameRenderer.mainCamera();
         this.restCamYaw = cam.yRot();
         this.restCamPitch = cam.xRot();
         this.startMoveRev = moveRev(mc.player);
         this.startPos = mc.player.position();
         this.frameTrace.clear();
         this.recordingFrames = true;
         if (holdForwardKey) {
            mc.options.keyUp.setDown(true);
         }

         KeyMapping.click(mc.options.keyAttack.getKey());
      });

      for (int i = 0; i < chain.size(); i++) {
         int step = i;
         CloverLuckKit.ComboStep def = chain.get(i);
         s.waitFor(name + "_step_" + step + "_seen", GAME, 0.0F, 4.0F, mc -> {
            CloverLuckStatus st = CloverLuckStatus.of(mc.player);
            return st.meleeForm() == form && st.meleeStep() == step;
         });
         if (i + 1 < chain.size()) {
            s.waitFor(name + "_step_" + step + "_chain_ready", GAME, 0.0F, 4.0F, mc -> {
               CloverLuckStatus st = CloverLuckStatus.of(mc.player);
               return st.meleeForm() == form && st.meleeStep() == step && mc.level.getGameTime() >= st.meleeStart() + Math.max(1, def.hit() - 1);
            });
            s.action(name + "_step_" + (step + 1) + "_click", GAME, 0.0F, (mc, a) -> KeyMapping.click(mc.options.keyAttack.getKey()));
         }
      }

      s.waitFor(name + "_chain_ended", GAME, 0.0F, 5.0F, mc -> CloverLuckStatus.of(mc.player).meleeStep() < 0);
      s.action(name + "_release_held", GAME, 0.0F, (mc, a) -> this.clearKeys(mc));
      s.waitForTicks(name + "_exit_settled", GAME, 0.0F, 14, 10.0F, mc -> true);
      s.action(
         name + "_check",
         GAME,
         0.0F,
         (mc, a) -> {
            this.recordingFrames = false;
            this.clearKeys(mc);
            List<LuckSmoothM1AndStrafeScenario.FrameSample> samples = new ArrayList<>(this.frameTrace);
            int endRev = moveRev(mc.player);
            int teleports = endRev - this.startMoveRev;
            Vec3 serverEnd = HageQa.onServer(mc, Entity::position);
            Vec3 clientEnd = mc.player.position();
            double csDiff = Math.hypot(serverEnd.x - clientEnd.x, serverEnd.z - clientEnd.z);
            double maxPlayerYawDrift = 0.0;
            double maxPlayerPitchDrift = 0.0;
            double maxCamYawDrift = 0.0;
            double maxCamPitchDrift = 0.0;
            double maxBodyFrameStep = 0.0;
            double maxCamFrameStep = 0.0;
            int activeFrames = 0;
            int subTickSmoothTicks = 0;
            int lastCountedTick = Integer.MIN_VALUE;
            double prevTickBodyZ = Double.NaN;
            int distinctInTick = 0;

            for (int ix = 0; ix < samples.size(); ix++) {
               LuckSmoothM1AndStrafeScenario.FrameSample f = samples.get(ix);
               maxPlayerYawDrift = Math.max(maxPlayerYawDrift, (double)Math.abs(Mth.wrapDegrees(f.playerYaw - 0.0F)));
               maxPlayerPitchDrift = Math.max(maxPlayerPitchDrift, (double)Math.abs(f.playerPitch - 8.0F));
               maxCamYawDrift = Math.max(maxCamYawDrift, (double)Math.abs(Mth.wrapDegrees(f.camYaw - this.restCamYaw)));
               maxCamPitchDrift = Math.max(maxCamPitchDrift, (double)Math.abs(f.camPitch - this.restCamPitch));
               if (f.meleeStep >= 0) {
                  activeFrames++;
                  if (f.tickCount != lastCountedTick) {
                     if (distinctInTick >= 2) {
                        subTickSmoothTicks++;
                     }

                     lastCountedTick = f.tickCount;
                     prevTickBodyZ = f.bodyZ;
                     distinctInTick = 1;
                  } else if (Math.abs(f.bodyZ - prevTickBodyZ) > 1.0E-4) {
                     distinctInTick++;
                     prevTickBodyZ = f.bodyZ;
                  }
               }

               if (ix > 0) {
                  LuckSmoothM1AndStrafeScenario.FrameSample prev = samples.get(ix - 1);
                  maxBodyFrameStep = Math.max(maxBodyFrameStep, Math.hypot(f.bodyX - prev.bodyX, f.bodyZ - prev.bodyZ));
                  maxCamFrameStep = Math.max(maxCamFrameStep, Math.hypot(f.camX - prev.camX, f.camZ - prev.camZ));
               }
            }

            if (distinctInTick >= 2) {
               subTickSmoothTicks++;
            }

            double expectedTravel = chain.stream().mapToDouble(CloverLuckKit.ComboStep::rootTravel).sum();
            double actualTravel = Math.hypot(clientEnd.x - this.startPos.x, clientEnd.z - this.startPos.z);
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("frames", samples.size());
            summary.put("activeFrames", activeFrames);
            summary.put("subTickSmoothTicks", subTickSmoothTicks);
            summary.put("teleports", teleports);
            summary.put("actualTravel", actualTravel);
            summary.put("expectedTravel", expectedTravel);
            summary.put("clientServerDiff", csDiff);
            summary.put("maxPlayerYawDriftDeg", maxPlayerYawDrift);
            summary.put("maxPlayerPitchDriftDeg", maxPlayerPitchDrift);
            summary.put("maxCamYawDriftDeg", maxCamYawDrift);
            summary.put("maxCamPitchDriftDeg", maxCamPitchDrift);
            summary.put("maxBodyFrameStep", maxBodyFrameStep);
            summary.put("maxCamFrameStep", maxCamFrameStep);
            if ("boots".equals(name) || "full_charge".equals(name)) {
               summary.put("sampleActiveFrames", samples.stream().filter(fx -> fx.meleeStep >= 0).limit(45L).toList());
            }

            this.report.put("m1_" + name, summary);
            boolean ok = samples.size() >= 30
               && activeFrames >= 15
               && teleports == 0
               && maxPlayerYawDrift <= 0.02
               && maxPlayerPitchDrift <= 0.02
               && maxCamYawDrift <= 0.02
               && maxCamPitchDrift <= 0.02
               && maxBodyFrameStep <= 0.22
               && maxCamFrameStep <= 0.22
               && csDiff <= 0.1
               && (holdForwardKey ? actualTravel >= expectedTravel * 0.85 : Math.abs(actualTravel - expectedTravel) <= 0.15);
            HageQa.result(
               a,
               "m1_smooth_" + name,
               ok,
               String.format(
                  Locale.ROOT,
                  "frames=%d active=%d subTickTicks=%d teleports=%d travel=%.2f/%.2f csDiff=%.3f yawDrift=%.3f camYawDrift=%.3f maxBodyStep=%.3f maxCamStep=%.3f",
                  samples.size(),
                  activeFrames,
                  subTickSmoothTicks,
                  teleports,
                  actualTravel,
                  expectedTravel,
                  csDiff,
                  maxPlayerYawDrift,
                  maxCamYawDrift,
                  maxBodyFrameStep,
                  maxCamFrameStep
               )
            );
         }
      );
   }

   private void testFreeLookDuringM1(ClientAudit.Script s) {
      this.equipLoadout(s, "freelook", true, true);
      this.resetOnLane(s, "freelook");
      float[] beforeYaw = new float[]{0.0F};
      float[] afterTurnYaw = new float[]{0.0F};
      float[] endYaw = new float[]{0.0F};
      float[] endCamYaw = new float[]{0.0F};
      s.action("freelook_start_m1", GAME, 0.2F, (mc, a) -> {
         beforeYaw[0] = mc.player.getYRot();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("freelook_in_m1", GAME, 0.0F, 4.0F, mc -> CloverLuckStatus.of(mc.player).meleeStep() >= 0);
      s.action("freelook_turn_mouse", GAME, 0.0F, (mc, a) -> {
         mc.player.turn(120.0, 0.0);
         afterTurnYaw[0] = mc.player.getYRot();
      });
      s.waitForTicks("freelook_mid_wait", GAME, 0.0F, 8, 5.0F, mc -> true);
      s.action(
         "freelook_check",
         GAME,
         0.0F,
         (mc, a) -> {
            endYaw[0] = mc.player.getYRot();
            endCamYaw[0] = mc.gameRenderer.mainCamera().yRot();
            double turned = Math.abs(Mth.wrapDegrees(afterTurnYaw[0] - beforeYaw[0]));
            double heldDrift = Math.abs(Mth.wrapDegrees(endYaw[0] - afterTurnYaw[0]));
            double camDelta = Math.abs(Mth.wrapDegrees(endCamYaw[0] - afterTurnYaw[0]));
            boolean ok = turned >= 15.0 && heldDrift <= 0.02 && camDelta <= 0.5;
            this.report
               .put(
                  "freelook_during_m1",
                  Map.of(
                     "beforeYaw",
                     beforeYaw[0],
                     "afterTurnYaw",
                     afterTurnYaw[0],
                     "endYaw",
                     endYaw[0],
                     "endCamYaw",
                     endCamYaw[0],
                     "turnedDeg",
                     turned,
                     "heldDriftDeg",
                     heldDrift,
                     "camDeltaDeg",
                     camDelta
                  )
               );
            HageQa.result(
               a, "m1_freelook_freedom", ok, String.format(Locale.ROOT, "turned=%.2f deg heldDrift=%.3f deg camDelta=%.3f deg", turned, heldDrift, camDelta)
            );
         }
      );
   }

   private void measureSpeedLane(
      ClientAudit.Script s, String name, boolean boots, boolean gloves, boolean w, boolean back, boolean left, boolean right, boolean sprint
   ) {
      this.equipLoadout(s, name, boots, gloves);
      this.resetOnLane(s, name);
      int duration = 38;
      s.action(name + "_start", GAME, 0.1F, (mc, a) -> {
         this.clientLane.clear();
         this.serverLane.clear();
         this.startMoveRev = moveRev(mc.player);
         this.holdW = w;
         this.holdS = back;
         this.holdA = left;
         this.holdD = right;
         this.holdSprint = sprint;
         this.laneDuration = duration;
         this.laneT0 = mc.level.getGameTime() + 1L;
      });
      s.waitForTicks(
         name + "_run", GAME, 0.0F, duration + 35, 25.0F, mc -> this.laneT0 != Long.MIN_VALUE && mc.level.getGameTime() >= this.laneT0 + duration + 12L
      );
      s.action(
         name + "_measure",
         GAME,
         0.0F,
         (mc, a) -> {
            this.laneT0 = Long.MIN_VALUE;
            this.clearKeys(mc);
            int endRev = moveRev(mc.player);
            int teleports = endRev - this.startMoveRev;
            double clientSpd = steadySpeed(this.clientLane, 12L, 32L);
            double serverSpd = steadySpeed(this.serverLane, 12L, 32L);
            Vec3 cEnd = mc.player.position();
            Vec3 sEnd = HageQa.onServer(mc, Entity::position);
            double endDiff = Math.hypot(cEnd.x - sEnd.x, cEnd.z - sEnd.z);
            double moveAttr = mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED);
            if ("boots_walk_forward".equals(name)) {
               this.bootsWalkAttr = moveAttr;
            }

            if ("boots_strafe_left".equals(name)) {
               this.bootsStrafeAttr = moveAttr;
            }

            if ("boots_backpedal".equals(name)) {
               this.bootsBackAttr = moveAttr;
            }

            this.measuredSpeeds.put(name + "_client", clientSpd);
            this.measuredSpeeds.put(name + "_server", serverSpd);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("clientBlocksPerSec", clientSpd);
            row.put("serverBlocksPerSec", serverSpd);
            row.put("teleports", teleports);
            row.put("clientServerSettledDiff", endDiff);
            row.put("movementSpeedAttr", moveAttr);
            this.report.put("speed_" + name, row);
            boolean ok = Double.isFinite(clientSpd)
               && Double.isFinite(serverSpd)
               && teleports == 0
               && Math.abs(clientSpd - serverSpd) <= 0.15
               && endDiff <= 0.1;
            HageQa.result(
               a,
               "lane_" + name,
               ok,
               String.format(
                  Locale.ROOT, "client=%.3f b/s server=%.3f b/s teleports=%d csDiff=%.3f attr=%.4f", clientSpd, serverSpd, teleports, endDiff, moveAttr
               )
            );
         }
      );
   }

   private void verifySpeedRelations(Minecraft mc, ClientAudit.Script a) {
      double bareStrafe = this.measuredSpeeds.getOrDefault("bare_strafe_left_server", Double.NaN);
      double bareBack = this.measuredSpeeds.getOrDefault("bare_backpedal_server", Double.NaN);
      double bootsWalk = this.measuredSpeeds.getOrDefault("boots_walk_forward_server", Double.NaN);
      double bootsLeft = this.measuredSpeeds.getOrDefault("boots_strafe_left_server", Double.NaN);
      double bootsRight = this.measuredSpeeds.getOrDefault("boots_strafe_right_server", Double.NaN);
      double bootsBack = this.measuredSpeeds.getOrDefault("boots_backpedal_server", Double.NaN);
      double bootsSprint = this.measuredSpeeds.getOrDefault("boots_sprint_forward_server", Double.NaN);
      double fcLeft = this.measuredSpeeds.getOrDefault("full_charge_strafe_left_server", Double.NaN);
      double fcBack = this.measuredSpeeds.getOrDefault("full_charge_backpedal_server", Double.NaN);
      double fcSprint = this.measuredSpeeds.getOrDefault("full_charge_sprint_forward_server", Double.NaN);
      boolean bootsBoosted = bootsLeft > bareStrafe * 1.45
         && bootsRight > bareStrafe * 1.45
         && bootsBack > bareBack * 1.45
         && bootsLeft > bootsWalk * 1.12
         && bootsBack > bootsWalk * 1.12;
      boolean bootsBelowSprint = bootsLeft < bootsSprint - 0.15 && bootsRight < bootsSprint - 0.15 && bootsBack < bootsSprint - 0.15;
      boolean fcValid = fcLeft > bootsLeft + 0.15 && fcBack > bootsBack + 0.15 && fcLeft < fcSprint - 0.15 && fcBack < fcSprint - 0.15;
      boolean noAttrThrash = Math.abs(this.bootsWalkAttr - this.bootsStrafeAttr) < 1.0E-6 && Math.abs(this.bootsWalkAttr - this.bootsBackAttr) < 1.0E-6;
      HageQa.result(
         a,
         "boots_strafe_backpedal_boost_below_sprint",
         bootsBoosted && bootsBelowSprint && fcValid && noAttrThrash,
         String.format(
            Locale.ROOT,
            "bare(S=%.2f B=%.2f) boots(W=%.2f L=%.2f R=%.2f B=%.2f Spr=%.2f) fc(L=%.2f B=%.2f Spr=%.2f) attrConst=%s",
            bareStrafe,
            bareBack,
            bootsWalk,
            bootsLeft,
            bootsRight,
            bootsBack,
            bootsSprint,
            fcLeft,
            fcBack,
            fcSprint,
            noAttrThrash
         )
      );
   }

   private void sampleFrame(Minecraft mc) {
      if (this.recordingFrames && mc.player != null && mc.level != null) {
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         LocalPlayer p = mc.player;
         Camera cam = mc.gameRenderer.mainCamera();
         Vec3 phys = p.getPosition(partial);
         Vec3 body = ClientDodgePose.renderFeet(p, partial, phys);
         CloverLuckStatus st = CloverLuckStatus.of(p);
         ClientSwordLocomotion.Frame frame = ClientLuckEffects.meleeFrame(p, partial);
         if (frame == null) {
            frame = ClientMeleeLocomotion.observedGait(p, (double)mc.level.getGameTime() + partial);
         }

         this.frameTrace
            .add(
               new LuckSmoothM1AndStrafeScenario.FrameSample(
                  mc.level.getGameTime(),
                  p.tickCount,
                  partial,
                  p.getYRot(),
                  p.getXRot(),
                  cam.yRot(),
                  cam.xRot(),
                  body.x,
                  body.z,
                  phys.x,
                  phys.z,
                  cam.position().x,
                  cam.position().y,
                  cam.position().z,
                  st.meleeStep(),
                  frame != null ? frame.bodyYaw() : p.yBodyRot,
                  frame != null ? frame.clipId() : "",
                  moveRev(p)
               )
            );
      }
   }

   private void driveKeys(Minecraft mc) {
      if (mc.player != null && mc.level != null && this.laneT0 != Long.MIN_VALUE) {
         long rel = mc.level.getGameTime() - this.laneT0;
         boolean active = rel >= 0L && rel < this.laneDuration;
         mc.player.setYRot(0.0F);
         mc.player.setXRot(8.0F);
         mc.options.keyUp.setDown(active && this.holdW);
         mc.options.keyDown.setDown(active && this.holdS);
         mc.options.keyLeft.setDown(active && this.holdA);
         mc.options.keyRight.setDown(active && this.holdD);
         mc.options.keySprint.setDown(active && this.holdSprint);
      }
   }

   private void sampleClientLane(Minecraft mc) {
      if (mc.player != null && mc.level != null && this.laneT0 != Long.MIN_VALUE) {
         long rel = mc.level.getGameTime() - this.laneT0;
         if (rel >= 0L && rel <= this.laneDuration + 4) {
            LocalPlayer p = mc.player;
            this.clientLane
               .put(rel, new LuckSmoothM1AndStrafeScenario.MoveTickSample(p.getX(), p.getZ(), p.onGround(), p.isSprinting(), p.horizontalCollision, moveRev(p)));
         }
      }
   }

   private void clearKeys(Minecraft mc) {
      this.holdW = this.holdS = this.holdA = this.holdD = this.holdSprint = false;
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keySprint.setDown(false);
   }

   private void restore(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.recordingFrames = false;
      this.laneT0 = Long.MIN_VALUE;
      this.clearKeys(mc);
      if (this.frameListener != null) {
         NeoForge.EVENT_BUS.unregister(this.frameListener);
      }

      if (this.clientPreListener != null) {
         NeoForge.EVENT_BUS.unregister(this.clientPreListener);
      }

      if (this.clientPostListener != null) {
         NeoForge.EVENT_BUS.unregister(this.clientPostListener);
      }

      if (this.serverPostListener != null) {
         NeoForge.EVENT_BUS.unregister(this.serverPostListener);
      }

      mc.options.setCameraType(this.oldView);
      mc.options.toggleSprint().set(this.oldToggleSprint);
      HageQa.onServer(mc, p -> {
         CloverLuckCombat.forget(p);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.oldBooks);
         CloverPages.refresh(p);

         for (int i = 0; i < this.savedSlots.size(); i++) {
            p.getInventory().setItem(i, this.savedSlots.get(i));
         }

         p.setGameMode(this.oldMode);
         return p.teleportTo(p.level(), this.home.x, this.home.y, this.home.z, Set.of(), this.homeYaw, this.homePitch, true);
      });
   }

   private static double steadySpeed(Map<Long, LuckSmoothM1AndStrafeScenario.MoveTickSample> samples, long a, long b) {
      LuckSmoothM1AndStrafeScenario.MoveTickSample from = samples.get(a);
      LuckSmoothM1AndStrafeScenario.MoveTickSample to = samples.get(b);
      return from != null && to != null && b > a ? Math.hypot(to.x - from.x, to.z - from.z) / (b - a) * 20.0 : Double.NaN;
   }

   private static int moveRev(Entity e) {
      return e instanceof DiscontinuousMovement dm ? dm.blockclover$movementRevision() : 0;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private record FrameSample(
      long gameTime,
      int tickCount,
      float partial,
      float playerYaw,
      float playerPitch,
      float camYaw,
      float camPitch,
      double bodyX,
      double bodyZ,
      double physX,
      double physZ,
      double camX,
      double camY,
      double camZ,
      int meleeStep,
      float bodyRot,
      String clipId,
      int moveRev
   ) {
   }

   private record MoveTickSample(double x, double z, boolean onGround, boolean sprinting, boolean collided, int moveRev) {
   }
}
