package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.WarningMotion;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.network.MarsDefensePayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class RevchiBindingPvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "RevchiQaA";
   private static final String USER_B = "RevchiQaB";
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25597");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
   private int clearScreenTicks;
   private boolean signalledReady;
   private String lastPhase = "";
   private int trialIdx = -1;
   private String mode = "";
   private String trialId = "";
   private int phaseTicks;
   private boolean castSent;
   private int castReqId;
   private boolean dodgeSent;
   private long lockSeenAt = Long.MIN_VALUE;
   private final Map<String, long[]> reactionDodges = new LinkedHashMap<>();
   private final Map<String, String> reactionTapState = new LinkedHashMap<>();
   private int activeCasterId = -1;
   private long activeCastStart = -1L;
   private long trialStartTick = Long.MIN_VALUE;
   private boolean sawCasterWarningBug;
   private final Set<String> boundInMissModes = new LinkedHashSet<>();
   private int defenderWarningTicks;
   private int smoothFrameSamples;
   private double maxFrameJump;
   private boolean sawLockedWarning;
   private String maxFrameJumpTrial = "";
   private int prevWarnCaster = -1;
   private long prevWarnStart = Long.MIN_VALUE;
   private double prevWarnNow;
   @Nullable
   private Vec3 prevWarnPos;
   private final Map<String, double[]> lockRings = new LinkedHashMap<>();
   private long lockCastStart = Long.MIN_VALUE;
   private long staleCastStart = Long.MIN_VALUE;
   private boolean shotMidTaken;
   private boolean shotLockTaken;
   private boolean shotImpactTaken;
   private final List<String> shots = new ArrayList<>();

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public String description() {
      return "Two-client Revchi Iron Chain Binding PvP QA (role=" + this.role + ", server=" + this.server + ")";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title", ANY, 0.0F, 120.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      s.action(
         "connect",
         ANY,
         0.0F,
         (mc, audit) -> {
            Files.createDirectories(this.coordDir.resolve("screenshots"));
            if ("B".equals(this.role)) {
               ClientWarnings.observe(this::onWarningFrame);
            }

            Files.writeString(this.coordDir.resolve("loading" + this.role), "ok");
            audit.log("Role " + this.role + " connecting to " + this.server);
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_revchi_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 540.0F, this::tickClient);
      s.action(
         "write_metrics",
         ANY,
         0.0F,
         (mc, audit) -> {
            releaseKeys(mc);
            if ("B".equals(this.role)) {
               ClientWarnings.observe(null);
            }

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", this.role);
            m.put("sawCasterWarningBug", this.sawCasterWarningBug);
            m.put("boundInMissModes", new ArrayList<>(this.boundInMissModes));
            m.put("reactionDodges", this.reactionDodges);
            m.put("reactionTapState", this.reactionTapState);
            m.put("defenderWarningTicks", this.defenderWarningTicks);
            m.put("smoothFrameSamples", this.smoothFrameSamples);
            m.put("maxFrameJump", Math.round(this.maxFrameJump * 1000.0) / 1000.0);
            m.put("maxFrameJumpTrial", this.maxFrameJumpTrial);
            m.put("lockRings", this.lockRings);
            m.put("sawLockedWarning", this.sawLockedWarning);
            m.put("screenshots", this.shots);
            Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
            HageQa.result(
               audit, "caster_warning_hidden", !"A".equals(this.role) || !this.sawCasterWarningBug, "sawCasterWarningBug=" + this.sawCasterWarningBug
            );
            if ("B".equals(this.role)) {
               HageQa.result(audit, "defender_saw_warning", this.defenderWarningTicks > 0, "defenderWarningTicks=" + this.defenderWarningTicks);
               HageQa.result(
                  audit,
                  "defender_saw_locked_warning",
                  this.sawLockedWarning,
                  "sawLockedWarning="
                     + this.sawLockedWarning
                     + ", smoothSamples="
                     + this.smoothFrameSamples
                     + ", maxJump="
                     + Math.round(this.maxFrameJump * 1000.0) / 1000.0
               );
            }
         }
      );
      s.done(ANY, 0.2F);
   }

   private void onWarningFrame(int casterId, long castStart, String key, double now, WarningMotion.State state) {
      if ("tell".equals(key) && state != null) {
         this.smoothFrameSamples++;
         if (state.locked()) {
            this.sawLockedWarning = true;
         }

         Vec3 pos = new Vec3(state.x(), state.y(), state.z());
         if (this.prevWarnCaster == casterId && this.prevWarnStart == castStart && this.prevWarnPos != null) {
            double jump = Math.hypot(pos.x - this.prevWarnPos.x, pos.z - this.prevWarnPos.z) / Math.max(1.0, now - this.prevWarnNow);
            if (jump > this.maxFrameJump) {
               this.maxFrameJump = jump;
               this.maxFrameJumpTrial = this.trialId;
            }
         }

         this.prevWarnCaster = casterId;
         this.prevWarnStart = castStart;
         this.prevWarnNow = now;
         this.prevWarnPos = pos;
         if (state.locked() && casterId == this.activeCasterId && castStart != this.staleCastStart && !this.trialId.isEmpty()) {
            if (this.lockCastStart == Long.MIN_VALUE) {
               this.lockCastStart = castStart;
               ClientLevel lvl = Minecraft.getInstance().level;
               this.lockSeenAt = lvl == null ? Long.MIN_VALUE : lvl.getGameTime();
               this.lockRings.put(this.trialId, new double[]{state.x(), state.z(), 0.0});
            } else if (castStart == this.lockCastStart) {
               double[] ring = this.lockRings.get(this.trialId);
               ring[2] = Math.max(ring[2], Math.hypot(state.x() - ring[0], state.z() - ring[1]));
            }
         }
      }
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.sized = true;
         }

         if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
            this.clearScreenTicks = 0;
            if (!this.signalledReady) {
               return false;
            }
         } else {
            this.clearScreenTicks++;
         }

         if (!this.signalledReady) {
            if (this.clearScreenTicks < 5) {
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

               if (this.trialIdx < 0) {
                  return false;
               } else {
                  this.phaseTicks++;
                  if ("A".equals(this.role)) {
                     this.tickCaster(mc);
                  } else {
                     this.tickDefender(mc);
                  }

                  return false;
               }
            }
         }
      } else {
         return Files.exists(this.coordDir.resolve("done"));
      }
   }

   private void onNewPhase(Minecraft mc, String raw) {
      String[] parts = raw.split(":");
      if (parts.length >= 3) {
         this.lastPhase = raw;
         releaseKeys(mc);
         this.trialIdx = Integer.parseInt(parts[0]);
         this.mode = parts[1];
         this.trialId = parts[2];
         this.phaseTicks = 0;
         this.castSent = false;
         this.dodgeSent = false;
         this.lockSeenAt = Long.MIN_VALUE;
         this.activeCasterId = -1;
         this.activeCastStart = -1L;
         this.trialStartTick = mc.level == null ? Long.MIN_VALUE : mc.level.getGameTime();
         if (this.lockCastStart != Long.MIN_VALUE) {
            this.staleCastStart = this.lockCastStart;
         }

         this.lockCastStart = Long.MIN_VALUE;
         this.shotMidTaken = false;
         this.shotLockTaken = false;
         this.shotImpactTaken = false;
         this.aimStreak[0] = 0;
         if ("A".equals(this.role)) {
            mc.options.setCameraType("sprint_diag_1".equals(this.trialId) ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
         } else {
            mc.options.setCameraType("sprint_jump_2".equals(this.trialId) ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
         }
      }
   }

   private void tickCaster(Minecraft mc) {
      if ("npc_revchi_story".equals(this.mode)) {
         face(mc, 128.0F, 12.0F);
         if (!this.shotImpactTaken && this.phaseTicks >= 42) {
            this.shotImpactTaken = true;
            this.grab(mc, "side_npc_revchi_t28_bind");
         }
      } else {
         AbstractClientPlayer foe = findPlayer(mc, "RevchiQaB");
         if (foe != null) {
            Vec3 targetPt = "bad_aim".equals(this.mode) ? foe.position().add(4.2, 1.0, 0.0) : foe.position().add(0.0, 1.0, 0.0);
            ShoulderAimScenario.aimAt(mc, targetPt, this.aimStreak, true);
            if (!this.castSent && this.phaseTicks >= 10) {
               int page = bindingPageIndex();
               if (page >= 0) {
                  this.castSent = true;
                  CloverShoulderAim.resend(mc.player);
                  ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
               }
            }

            if (this.castSent && ClientTells.auditWarning(mc.player.getId(), mc.level.getGameTime())) {
               this.sawCasterWarningBug = true;
            }

            CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            long castAge = active != null && "revchi_iron_chain_binding".equals(active.moveId()) ? mc.level.getGameTime() - active.startTick() : -1L;
            if ("sprint_strafe_1".equals(this.trialId) && castAge >= 0L) {
               if (!this.shotLockTaken && castAge >= 16L) {
                  this.shotLockTaken = true;
                  this.grab(mc, "a_sprint_t16_shoulder");
               }

               if (!this.shotImpactTaken && castAge >= 24L) {
                  this.shotImpactTaken = true;
                  this.grab(mc, "a_sprint_t24_shoulder_caught");
               }
            } else if ("sprint_diag_1".equals(this.trialId) && castAge >= 0L) {
               if (!this.shotLockTaken && castAge >= 16L) {
                  this.shotLockTaken = true;
                  this.grab(mc, "a_diag_t16_firstperson");
               }

               if (!this.shotImpactTaken && castAge >= 24L) {
                  this.shotImpactTaken = true;
                  this.grab(mc, "a_diag_t24_firstperson_caught");
               }
            } else if ("ledge_elevated_1".equals(this.trialId) && castAge >= 0L && !this.shotImpactTaken && castAge >= 24L) {
               this.shotImpactTaken = true;
               this.grab(mc, "a_ledge_t24_shoulder_caught");
            } else if ("wall_cover_1".equals(this.trialId) && castAge >= 0L && !this.shotImpactTaken && castAge >= 22L) {
               this.shotImpactTaken = true;
               this.grab(mc, "a_wall_cover_t22_blocked");
            }
         }
      }
   }

   private void tickDefender(Minecraft mc) {
      this.resolveActiveCast(mc);
      long castAge = this.activeCastStart >= 0L ? mc.level.getGameTime() - this.activeCastStart : -1L;
      if (this.activeCasterId >= 0 && castAge >= 10L && castAge <= 19L && ClientTells.auditWarning(this.activeCasterId, mc.level.getGameTime())) {
         this.defenderWarningTicks++;
      }

      if (this.activeCasterId >= 0
         && castAge >= 21L
         && (this.mode.startsWith("escape_") || "wall_cover".equals(this.mode) || "bad_aim".equals(this.mode))
         && CloverRevchiStatus.of(mc.player).bound(mc.level.getGameTime())) {
         this.boundInMissModes.add(this.trialId);
      }

      if ("npc_revchi_story".equals(this.mode)) {
         releaseKeys(mc);
         face(mc, 0.0F, 10.0F);
      } else if (this.phaseTicks < 6) {
         releaseKeys(mc);
      } else {
         String var4 = this.mode;
         switch (var4) {
            case "walk_strafe":
            case "ledge_elevated":
            case "bad_aim":
               face(mc, -90.0F, 16.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(false);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_strafe":
               face(mc, -90.0F, 16.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_diag":
               face(mc, -135.0F, 14.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "sprint_jump":
               face(mc, -90.0F, "sprint_jump_2".equals(this.trialId) ? 32.0F : 16.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(true);
               break;
            case "escape_juke_lock":
               face(mc, castAge >= 15L ? 90.0F : -90.0F, 16.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            case "escape_dodge":
               face(mc, -90.0F, 16.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(false);
               if (castAge >= 15L && !this.dodgeSent) {
                  this.dodgeSent = true;
                  ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, 1, 0), new CustomPacketPayload[0]);
               }
               break;
            case "escape_reaction_200":
            case "escape_reaction_250":
               int n = Integer.parseInt(this.trialId.substring(this.trialId.lastIndexOf(95) + 1));
               face(mc, -90.0F, 16.0F);
               if (!BattleMode.on() && this.phaseTicks % 6 == 3) {
                  tapKey(mc, BattleMode.KEY);
               }

               boolean dodgeNow = !this.dodgeSent
                  && this.lockSeenAt != Long.MIN_VALUE
                  && mc.level.getGameTime() >= this.lockSeenAt + ("escape_reaction_200".equals(this.mode) ? 4 : 5);
               mc.options.keyUp.setDown(n % 2 == 0 || dodgeNow || this.dodgeSent && mc.level.getGameTime() <= this.lockSeenAt + 8L);
               mc.options.keySprint.setDown(false);
               if (dodgeNow) {
                  this.dodgeSent = true;
                  tapKey(mc, ClientMarsDefense.DODGE);
                  this.reactionDodges.put(this.trialId, new long[]{this.lockSeenAt, mc.level.getGameTime(), -1L});
                  CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
                  this.reactionTapState
                     .put(this.trialId, "battle=" + BattleMode.on() + " screen=" + (mc.gui.screen() != null) + " book=" + (book == null ? "none" : book.id()));
               }

               CloverDodgePayload dodge = ClientDodge.accepted(mc.player);
               long[] rec = this.reactionDodges.get(this.trialId);
               if (rec != null && rec[2] < 0L && dodge != null && dodge.startTick() >= rec[1] - 1L) {
                  rec[2] = dodge.startTick();
               }
               break;
            case "wall_cover":
               face(mc, -90.0F, 14.0F);
               mc.options.keyUp.setDown(castAge >= 6L || this.phaseTicks >= 16);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               mc.options.keyJump.setDown(false);
               break;
            default:
               releaseKeys(mc);
         }

         if ("sprint_strafe_1".equals(this.trialId) && castAge >= 0L) {
            if (!this.shotMidTaken && castAge >= 13L) {
               this.shotMidTaken = true;
               this.grab(mc, "b_sprint_t13_warn_glide");
            }

            if (!this.shotLockTaken && castAge >= 17L) {
               this.shotLockTaken = true;
               this.grab(mc, "b_sprint_t17_warn_locked");
            }

            if (!this.shotImpactTaken && castAge >= 24L) {
               this.shotImpactTaken = true;
               this.grab(mc, "b_sprint_t24_caught");
            }
         } else if ("sprint_jump_1".equals(this.trialId) && castAge >= 0L) {
            if (!this.shotLockTaken && castAge >= 16L) {
               this.shotLockTaken = true;
               this.grab(mc, "b_jump_t16_air_warn_side");
            }

            if (!this.shotImpactTaken && castAge >= 23L) {
               this.shotImpactTaken = true;
               this.grab(mc, "b_jump_t23_air_caught");
            }
         } else if ("sprint_jump_2".equals(this.trialId) && castAge >= 0L && !this.shotLockTaken && castAge >= 16L) {
            this.shotLockTaken = true;
            this.grab(mc, "b_jump_t16_target_eyes");
         } else if ("escape_juke_lock_1".equals(this.trialId) && castAge >= 0L && !this.shotImpactTaken && castAge >= 23L) {
            this.shotImpactTaken = true;
            this.grab(mc, "b_juke_t23_escaped");
         } else if ("escape_dodge_1".equals(this.trialId) && castAge >= 0L && !this.shotImpactTaken && castAge >= 23L) {
            this.shotImpactTaken = true;
            this.grab(mc, "b_dodge_t23_escaped");
         } else if ("wall_cover_1".equals(this.trialId) && castAge >= 0L && !this.shotImpactTaken && castAge >= 22L) {
            this.shotImpactTaken = true;
            this.grab(mc, "b_wall_cover_t22_safe");
         }
      }
   }

   private void resolveActiveCast(Minecraft mc) {
      if (this.activeCasterId < 0 || this.activeCastStart < 0L) {
         AbstractClientPlayer caster = findPlayer(mc, "RevchiQaA");
         if (caster != null) {
            CastStartPayload cast = ClientCasts.active(caster.getId(), mc.level.getGameTime());
            if (cast != null && "revchi_iron_chain_binding".equals(cast.moveId()) && cast.startTick() >= this.trialStartTick) {
               this.activeCasterId = caster.getId();
               this.activeCastStart = cast.startTick();
            }
         }
      }
   }

   private static int bindingPageIndex() {
      CloverGrimoires.Book book = CloverGrimoires.book("revchi");
      if (book == null) {
         return -1;
      } else {
         List<CloverGrimoires.Move> moves = book.moves();

         for (int i = 0; i < moves.size(); i++) {
            if ("revchi_iron_chain_binding".equals(moves.get(i).id())) {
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

   private static void face(Minecraft mc, float yaw, float pitch) {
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
      mc.options.keyShift.setDown(false);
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

   private static void tapKey(Minecraft mc, KeyMapping key) {
      try {
         ClientAudit.Script.tapKey(mc, key);
      } catch (ReflectiveOperationException var3) {
         throw new IllegalStateException(var3);
      }
   }
}
