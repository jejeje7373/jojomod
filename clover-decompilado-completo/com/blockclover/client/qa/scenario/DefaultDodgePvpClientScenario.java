package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.BoarDust;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.ClientMoveLocks;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverHeathEventPayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class DefaultDodgePvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25597");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final List<String> decodedSounds = new CopyOnWriteArrayList<>();
   private final Consumer<PlaySoundSourceEvent> soundListener = e -> {
      String id = e.getSound().getIdentifier().toString();
      if (id.contains("movement/dodge")) {
         this.decodedSounds.add(id);
      }
   };
   private Method keyboard;
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
   private int clearTicks;
   private boolean signalledReady;
   private String lastPhase = "";
   private String lastSubphase = "";
   private String phase = "";
   private long phaseServerTick;
   private int phaseTicks;
   private boolean action1;
   private boolean action2;
   private boolean action3;
   private boolean castSent;
   private int castReqId;
   private int activeCasterId = -1;
   private final int[] heldDirKeys = new int[]{-1, -1};
   private int releaseDirAt = -1;
   private int dodgeTaps;
   private String pendingSub = "";
   private int subSeenAt = -1;
   private long activeCastStart = -1L;
   private static final double PVP_AIM_OFFSET = 1.2;
   private Vec3 pvpAim = Vec3.ZERO;
   private boolean sawFirstTimeHint;
   private boolean sawPlainBaseBarCharm;
   private boolean sawCalmBeltCooldownCharm;
   private boolean sawDeepWaterHeld;
   private boolean hintDidNotReshowAfterRespawn = true;
   private boolean observerSawDefaultDodgeVfx;
   private int dodgesEmittedBefore;
   private final List<String> shots = new ArrayList<>();

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 720L;
   }

   @Override
   public String description() {
      return "Two-client Default Dodge PvP, cooldown, anti-swap, terrain, HUD & hint QA (role=" + this.role + ")";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 120.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action(
         "connect",
         ANY,
         0.0F,
         (mc, audit) -> {
            this.keyboard = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
            this.keyboard.setAccessible(true);
            NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.soundListener);
            Files.createDirectories(this.coordDir.resolve("screenshots"));
            Files.writeString(this.coordDir.resolve("loading" + this.role), "ok");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_dodge_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_phases", ANY, 0.0F, 600.0F, this::tickClient);
      s.action("write_metrics", ANY, 0.0F, (mc, audit) -> {
         NeoForge.EVENT_BUS.unregister(this.soundListener);
         releaseKeys(mc);
         mc.options.mainHand().set(HumanoidArm.RIGHT);
         boolean heardDefault = this.decodedSounds.contains("blockclover:movement/dodge_default");
         boolean heardWater = this.decodedSounds.contains("blockclover:movement/dodge_water");
         boolean heardEnhanced = this.decodedSounds.contains("blockclover:movement/dodge");
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("role", this.role);
         m.put("sawFirstTimeHint", this.sawFirstTimeHint);
         m.put("sawPlainBaseBarCharm", this.sawPlainBaseBarCharm);
         m.put("sawCalmBeltCooldownCharm", this.sawCalmBeltCooldownCharm);
         m.put("sawDeepWaterHeld", this.sawDeepWaterHeld);
         m.put("hintDidNotReshowAfterRespawn", this.hintDidNotReshowAfterRespawn);
         m.put("observerSawDefaultDodgeVfx", this.observerSawDefaultDodgeVfx);
         m.put("dodgesEmitted", BoarDust.dodgesEmitted());
         m.put("decodedSounds", List.copyOf(this.decodedSounds));
         m.put("screenshots", this.shots);
         Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
         HageQa.result(audit, "decoded_default_dodge_sound", heardDefault, "sounds=" + this.decodedSounds);
         if ("A".equals(this.role)) {
            HageQa.result(audit, "observer_saw_default_dodge_vfx", this.observerSawDefaultDodgeVfx, "emitted=" + BoarDust.dodgesEmitted());
         } else {
            HageQa.result(audit, "saw_first_time_dodge_hint", this.sawFirstTimeHint, "sawFirstTimeHint=" + this.sawFirstTimeHint);
            HageQa.result(audit, "saw_plain_basebar_charm", this.sawPlainBaseBarCharm, "sawPlain=" + this.sawPlainBaseBarCharm);
            HageQa.result(audit, "saw_calm_belt_cooldown_charm", this.sawCalmBeltCooldownCharm, "sawCalm=" + this.sawCalmBeltCooldownCharm);
            HageQa.result(audit, "saw_deep_water_held", this.sawDeepWaterHeld, "held=" + this.sawDeepWaterHeld);
            HageQa.result(audit, "decoded_water_dodge_sound", heardWater, "sounds=" + this.decodedSounds);
            HageQa.result(audit, "decoded_enhanced_mars_sound", heardEnhanced, "sounds=" + this.decodedSounds);
            HageQa.result(audit, "hint_no_reshow_after_respawn", this.hintDidNotReshowAfterRespawn, "noReshow=" + this.hintDidNotReshowAfterRespawn);
         }
      });
      s.done(ANY, 0.2F);
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0E-4);
            mc.options.getSoundSourceOptionInstance(SoundSource.PLAYERS).set(1.0);
            mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
            this.sized = true;
         }

         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
            return false;
         } else {
            if (mc.gui.screen() != null) {
               mc.gui.screen().onClose();
               this.clearTicks = 0;
               if (!this.signalledReady) {
                  return false;
               }
            } else {
               this.clearTicks++;
            }

            if (!this.signalledReady) {
               if (this.clearTicks < 12) {
                  return false;
               }

               this.signalledReady = true;
               writeQuiet(this.coordDir.resolve("ready" + this.role), "ok");
            }

            if (Files.exists(this.coordDir.resolve("done"))) {
               releaseKeys(mc);
               return true;
            } else {
               String raw = readQuiet(this.coordDir.resolve("phase.txt")).trim();
               if (raw.startsWith("DONE:")) {
                  releaseKeys(mc);
                  return true;
               } else {
                  if (!raw.isEmpty() && !raw.equals(this.lastPhase)) {
                     this.onNewPhase(mc, raw);
                  }

                  if (this.phase.isEmpty()) {
                     return false;
                  } else {
                     this.phaseTicks++;
                     if (this.releaseDirAt >= 0 && this.phaseTicks >= this.releaseDirAt) {
                        this.releaseDirKeys(mc);
                     }

                     if ("A".equals(this.role)) {
                        this.tickA(mc);
                     } else {
                        this.tickB(mc);
                     }

                     return false;
                  }
               }
            }
         }
      } else {
         return Files.exists(this.coordDir.resolve("done"));
      }
   }

   private void onNewPhase(Minecraft mc, String raw) {
      this.lastPhase = raw;
      this.releaseDirKeys(mc);
      releaseKeys(mc);
      this.pendingSub = "";
      this.subSeenAt = -1;
      String[] parts = raw.split(":");
      this.phase = parts[1];
      this.phaseServerTick = parts.length > 2 ? Long.parseLong(parts[2]) : mc.level.getGameTime();
      this.phaseTicks = 0;
      this.action1 = this.action2 = this.action3 = false;
      this.castSent = false;
      this.activeCasterId = -1;
      this.activeCastStart = -1L;
      this.aimStreak[0] = 0;
      this.dodgesEmittedBefore = BoarDust.dodgesEmitted();
      if ("A".equals(this.role)) {
         mc.options.setCameraType("hud_asta_fp_observer".equals(this.phase) ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
      } else {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.mainHand().set("hud_lefthand_respawn".equals(this.phase) ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
      }
   }

   private void tickA(Minecraft mc) {
      AbstractClientPlayer b = findPlayer(mc, "DodgeQaB");
      if (b != null) {
         if (BoarDust.dodgesEmitted() > this.dodgesEmittedBefore && "bookless_hint".equals(this.phase)) {
            this.observerSawDefaultDodgeVfx = true;
         }

         String var3 = this.phase;
         switch (var3) {
            case "bookless_hint":
               ShoulderAimScenario.aimAt(mc, b.position().add(0.0, 0.9, 0.0), this.aimStreak, true);
               if (!this.action1 && ClientDodge.accepted(b) != null && ClientDodge.accepted(b).startTick() >= this.phaseServerTick) {
                  long age = mc.level.getGameTime() - ClientDodge.accepted(b).startTick();
                  if (age >= 2L) {
                     this.action1 = true;
                     this.observerSawDefaultDodgeVfx = this.observerSawDefaultDodgeVfx | BoarDust.dodgesEmitted() > this.dodgesEmittedBefore;
                     this.grab(mc, "03_observer_side_dust_cloth");
                  }
               }
               break;
            case "pvp_control_stand":
            case "pvp_default_evade":
            case "pvp_late_zero_iframes":
               if (!BattleMode.on() && this.phaseTicks == 3) {
                  this.tapBattle(mc);
               }

               if (!this.castSent) {
                  this.pvpAim = new Vec3(b.getX() + 1.2, b.getY(), b.getZ());
               }

               ShoulderAimScenario.aimAt(mc, this.pvpAim, this.aimStreak, true);
               if (!this.castSent && this.phaseTicks >= 10) {
                  int page = pvpPageIndex();
                  if (page >= 0) {
                     this.castSent = true;
                     CloverShoulderAim.resend(mc.player);
                     ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
                  }
               } else if (this.castSent) {
                  CloverShoulderAim.resend(mc.player);
               }

               this.resolveActiveCast(mc, mc.player.getId());
               if ("pvp_default_evade".equals(this.phase) && this.activeCasterId >= 0 && this.activeCastStart >= 0L) {
                  long castAge = mc.level.getGameTime() - this.activeCastStart;
                  if (!this.action1 && castAge >= 25L) {
                     this.action1 = true;
                     this.grab(mc, "07_pvp_caster_target_view");
                  }
               }
               break;
            case "hud_asta_fp_observer":
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               faceToward(mc, b.position().add(0.0, 0.9, 0.0));
               if (!this.action1 && ClientDodge.accepted(b) != null && ClientDodge.accepted(b).startTick() >= this.phaseServerTick) {
                  long age = mc.level.getGameTime() - ClientDodge.accepted(b).startTick();
                  if (age >= 2L) {
                     this.action1 = true;
                     this.grab(mc, "09_first_person_observer_dodge");
                  }
               }
         }
      }
   }

   private void tickB(Minecraft mc) {
      AbstractClientPlayer a = findPlayer(mc, "DodgeQaA");
      if (!"hud_lefthand_respawn".equals(this.phase) && mc.player.isAlive()) {
         face(mc, "terrain_shallow_water".equals(this.phase) ? -90.0F : 0.0F, 8.0F);
      }

      String var3 = this.phase;
      switch (var3) {
         case "bookless_hint":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 12) {
               MoveBarPaint.Dodge charm = BattleMode.qaDodge();
               if (charm != null && charm.plain()) {
                  this.sawPlainBaseBarCharm = true;
               }

               if (QuestHud.hasLiveToastKind("dodge_hint")) {
                  this.sawFirstTimeHint = true;
               }

               this.grab(mc, "01_hud_bookless_hint");
            }

            if (this.phaseTicks == 17) {
               this.tapDodge(mc, 0, 0);
            }

            if (this.phaseTicks == 20) {
               this.grab(mc, "02_default_dodge_shoulder");
            }
            break;
         case "cooldown_refuse_70t":
            if (this.phaseTicks == 4 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 7) {
               this.tapDodge(mc, 0, 0);
            }

            if (this.phaseTicks == 12 && BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 18) {
               MoveBarPaint.Dodge charm = BattleMode.qaDodge();
               if (charm != null && charm.done() != null) {
                  this.sawCalmBeltCooldownCharm = true;
               }

               this.grab(mc, "04_hud_calm_belt_cooldown");
            }
            break;
         case "book_swap_refuse_70t":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 10) {
               this.tapDodge(mc, 1, 0);
            }

            String sub = readQuiet(this.coordDir.resolve("subphase.txt")).trim();
            if (!sub.isEmpty() && !sub.equals(this.lastSubphase)) {
               this.lastSubphase = sub;
               this.pendingSub = sub;
               this.subSeenAt = this.phaseTicks;
            }

            if (!this.pendingSub.isEmpty() && this.phaseTicks == this.subSeenAt + 2 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (!this.pendingSub.isEmpty() && this.phaseTicks >= this.subSeenAt + 4) {
               if (this.pendingSub.startsWith("swap_mars_ready:")) {
                  this.tapDodge(mc, 1, 0);
                  this.action3 = true;
               } else {
                  this.tapDodge(mc, 0, 0);
               }

               this.pendingSub = "";
            }

            if (this.action3 && !this.action2 && ClientDodge.accepted(mc.player) != null) {
               long age = mc.level.getGameTime() - ClientDodge.accepted(mc.player).startTick();
               if (age >= 2L && age <= 6L) {
                  this.action2 = true;
                  this.grab(mc, "05_enhanced_mars_contrast");
               }
            }
            break;
         case "pvp_control_stand":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }
            break;
         case "pvp_default_evade":
         case "pvp_late_zero_iframes":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (a != null) {
               this.resolveActiveCast(mc, a.getId());
            }

            if (this.activeCasterId >= 0 && this.activeCastStart >= 0L) {
               long castAge = mc.level.getGameTime() - this.activeCastStart;
               CloverHeathKit.Page page = CloverHeathKit.page("heath_ice_block");
               if ("pvp_default_evade".equals(this.phase)) {
                  if (!this.action1 && castAge >= page.beat("release") + 2) {
                     this.action1 = true;
                     this.tapDodge(mc, 1, 0);
                  }

                  if (this.action1 && !this.action2 && castAge >= 25L) {
                     this.action2 = true;
                     this.grab(mc, "06_pvp_evade_shoulder");
                  }
               } else if (!this.action1 && castAge >= page.beat("impact") - 2) {
                  this.action1 = true;
                  this.tapDodge(mc, 0, 0);
               }
            }
            break;
         case "terrain_stairs":
         case "terrain_door":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 9) {
               this.tapDodge(mc, 0, 1);
            }
            break;
         case "terrain_ledge":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 9) {
               this.tapDodge(mc, 0, 0);
            }
            break;
         case "terrain_shallow_water":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 9) {
               this.tapDodge(mc, 0, 1);
            }
            break;
         case "terrain_deep_water":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 9) {
               if (ClientMoveLocks.dodgeHeld()) {
                  this.sawDeepWaterHeld = true;
               }

               this.tapDodge(mc, 0, 1);
            }
            break;
         case "hud_asta_fp_observer":
            if (this.phaseTicks == 3 && !BattleMode.on()) {
               this.tapBattle(mc);
            }

            if (this.phaseTicks == 10) {
               this.grab(mc, "08_hud_asta_strain_plain");
            }

            if (this.phaseTicks == 13) {
               this.tapDodge(mc, 0, 0);
            }
            break;
         case "eight_way":
            String subx = readQuiet(this.coordDir.resolve("subphase.txt")).trim();
            if (subx.startsWith("dir8:") && !subx.equals(this.lastSubphase)) {
               this.lastSubphase = subx;
               this.pendingSub = subx;
               this.subSeenAt = -1;
            }

            if (!this.pendingSub.isEmpty()) {
               String[] f = this.pendingSub.split(":");
               int trial = Integer.parseInt(f[1]);
               double tx = trial / 8 % 2 == 1 ? 18.5 : 0.5;
               boolean arrived = mc.level.dimension() == Level.OVERWORLD && Math.hypot(mc.player.getX() - tx, mc.player.getZ() - -14.5) < 1.0;
               if (!arrived) {
                  this.subSeenAt = -1;
               } else if (this.subSeenAt < 0) {
                  this.subSeenAt = this.phaseTicks;
               } else {
                  if (this.phaseTicks == this.subSeenAt + 4 && !BattleMode.on()) {
                     this.tapBattle(mc);
                  }

                  if (this.phaseTicks >= this.subSeenAt + 8) {
                     writeQuiet(this.coordDir.resolve("dir8_cam.txt"), f[1] + "|" + mc.gameRenderer.mainCamera().yRot());
                     this.tapDodge(mc, Integer.parseInt(f[2]), Integer.parseInt(f[3]));
                     this.pendingSub = "";
                  }
               }
            }
            break;
         case "hud_lefthand_respawn":
            if (mc.player.isAlive() && this.phaseTicks >= 16) {
               if (!this.action1) {
                  this.action1 = true;
                  if (!BattleMode.on()) {
                     this.tapBattle(mc);
                  }
               } else if (!this.action2 && this.phaseTicks >= 24) {
                  this.action2 = true;
                  if (QuestHud.hasLiveToastKind("dodge_hint")) {
                     this.hintDidNotReshowAfterRespawn = false;
                  }

                  this.grab(mc, "10_hud_lefthanded_offhand");
               }
            }
      }
   }

   private void tapBattle(Minecraft mc) {
      try {
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException(var3);
      }
   }

   private void tapDodge(Minecraft mc, int strafe, int forward) {
      try {
         this.releaseDirKeys(mc);
         if (strafe != 0) {
            this.heldDirKeys[0] = (strafe > 0 ? mc.options.keyRight : mc.options.keyLeft).getKey().getValue();
         }

         if (forward != 0) {
            this.heldDirKeys[1] = (forward > 0 ? mc.options.keyUp : mc.options.keyDown).getKey().getValue();
         }

         for (int k : this.heldDirKeys) {
            if (k >= 0) {
               this.pressKey(mc, k, true);
            }
         }

         int key = ClientMarsDefense.DODGE.getKey().getValue();
         this.pressKey(mc, key, true);
         this.pressKey(mc, key, false);
         this.releaseDirAt = this.phaseTicks + 2;
         if (BattleMode.on()) {
            writeQuiet(this.coordDir.resolve("dodge_tap.txt"), this.lastPhase + "|" + ++this.dodgeTaps);
         }
      } catch (Exception var8) {
         throw new IllegalStateException(var8);
      }
   }

   private void releaseDirKeys(Minecraft mc) {
      try {
         for (int i = 0; i < this.heldDirKeys.length; i++) {
            if (this.heldDirKeys[i] >= 0) {
               this.pressKey(mc, this.heldDirKeys[i], false);
            }

            this.heldDirKeys[i] = -1;
         }
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }

      this.releaseDirAt = -1;
   }

   private static void face(Minecraft mc, float yaw, float pitch) {
      mc.player.setYRot(yaw);
      mc.player.yRotO = yaw;
      mc.player.setYHeadRot(yaw);
      mc.player.setXRot(pitch);
   }

   private void pressKey(Minecraft mc, int key, boolean down) throws Exception {
      int mods = key == 342 && down ? 4 : 0;
      this.keyboard.invoke(mc.keyboardHandler, mc.getWindow().handle(), down ? 1 : 0, new KeyEvent(key, GLFW.glfwGetKeyScancode(key), mods));
   }

   private void resolveActiveCast(Minecraft mc, int casterId) {
      if (this.activeCasterId < 0 || this.activeCastStart < 0L) {
         long now = mc.level.getGameTime();

         for (long t = Math.max(this.phaseServerTick, now - 40L); t <= now + 2L; t++) {
            List<CloverHeathEventPayload> evs = ClientHeathEffects.events(casterId, t);
            if (!evs.isEmpty()) {
               this.activeCasterId = casterId;
               this.activeCastStart = t;
               return;
            }
         }
      }
   }

   private static int pvpPageIndex() {
      CloverGrimoires.Book book = CloverGrimoires.book("heath");
      if (book == null) {
         return -1;
      } else {
         for (int i = 0; i < book.moves().size(); i++) {
            if ("heath_ice_block".equals(book.moves().get(i).id())) {
               return i;
            }
         }

         return -1;
      }
   }

   @Nullable
   private static AbstractClientPlayer findPlayer(Minecraft mc, String name) {
      for (AbstractClientPlayer p : mc.level.players()) {
         if (name.equals(p.getPlainTextName())) {
            return p;
         }
      }

      return null;
   }

   private static void faceToward(Minecraft mc, Vec3 target) {
      Vec3 d = target.subtract(mc.player.getEyePosition());
      double h = Math.hypot(d.x, d.z);
      float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(d.y, Math.max(1.0E-6, h))));
      mc.player.setYRot(yaw);
      mc.player.setYHeadRot(yaw);
      mc.player.setYBodyRot(yaw);
      mc.player.setXRot(pitch);
   }

   private static void releaseKeys(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyJump.setDown(false);
   }

   private void grab(Minecraft mc, String name) {
      this.shots.add(name + ".png");
      Screenshot.grab(this.coordDir.toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
   }

   private static String readQuiet(Path p) {
      try {
         return Files.exists(p) ? Files.readString(p) : "";
      } catch (IOException var2) {
         return "";
      }
   }

   private static void writeQuiet(Path p, String s) {
      try {
         Files.createDirectories(p.getParent());
         Files.writeString(p, s);
      } catch (IOException var3) {
      }
   }
}
