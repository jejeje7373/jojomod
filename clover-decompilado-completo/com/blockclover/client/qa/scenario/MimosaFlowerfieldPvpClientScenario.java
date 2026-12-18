package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.combat.ClientTells;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.vfx.CloverMoveVfx;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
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
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class MimosaFlowerfieldPvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "FieldQaA";
   private static final String USER_B = "FieldQaB";
   private static final double FLOOR_Y = 151.0;
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25595");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] aimStreak = new int[]{0};
   private boolean sized;
   private int clearScreenTicks;
   private boolean signalledReady;
   private String lastPhase = "";
   private int trialIdx = -1;
   private String mode = "";
   private long phaseServerTick;
   private int phaseTicks;
   private boolean fieldSent;
   private boolean truthSent;
   private boolean dodgeSent;
   private int castReqId;
   private int activeCasterId = -1;
   private long activeCastStart = -1L;
   private boolean sawCasterWarningBug;
   private int defenderWarningTicks;
   private int maxSteerCount;
   @Nullable
   private Vec3 prevOnlookerCenter;
   private long prevOnlookerCastStart = Long.MIN_VALUE;
   private double maxOnlookerTickJump;
   private double prevOnlookerClock;
   private int smoothSamples;
   private static final int AIM_LAG = 3;
   private final ArrayDeque<Vec3> foeTrail = new ArrayDeque<>();
   private static final int GLIDE_AGE = 20;
   private static final int TURN_AGE = 42;
   private static final int REST_AGE = 28;
   private static final int SIDE_DELAY = 2;
   private final List<Map<String, Object>> renderTrace = new ArrayList<>();
   private double maxTellRenderGap;
   private int tellRenderSamples;
   private boolean lensOn;
   private boolean hudWasHidden;
   private long lensAge = Long.MIN_VALUE;
   private String lensMoment = "";
   private final Set<String> momentsTaken = new HashSet<>();
   private double maxFrameTellGap;
   private int frameTellSamples;
   private int deathScreenTicks;
   private Method keyboard;
   private int fadeAtKillPieces = -1;
   private int fadeAtMidPieces = -1;
   private int fadeAtEndPieces = -1;
   private boolean shot1Taken;
   private boolean shot2Taken;
   private final List<String> shots = new ArrayList<>();

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   @Override
   public String description() {
      return "Two-client Mimosa Flowerfield PvP QA (role=" + this.role + ", server=" + this.server + ")";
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
            if ("B".equals(this.role)) {
               NeoForge.EVENT_BUS.addListener(Post.class, e -> this.frameTell());
            }

            Files.createDirectories(this.coordDir.resolve("screenshots"));
            Files.writeString(this.coordDir.resolve("loading" + this.role), "ok");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_flowerfield_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 420.0F, this::tickClient);
      s.action(
         "write_metrics",
         ANY,
         0.0F,
         (mc, audit) -> {
            releaseKeys(mc);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", this.role);
            m.put("sawCasterWarningBug", this.sawCasterWarningBug);
            m.put("defenderWarningTicks", this.defenderWarningTicks);
            m.put("maxSteerCount", this.maxSteerCount);
            m.put("smoothSamples", this.smoothSamples);
            m.put("maxOnlookerTickJump", Math.round(this.maxOnlookerTickJump * 1000.0) / 1000.0);
            m.put("maxWarningVsRenderedCentre", Math.round(this.maxTellRenderGap * 1000.0) / 1000.0);
            m.put("warningRenderSamples", this.tellRenderSamples);
            m.put("maxWarningVsFieldSameFrame", Math.round(this.maxFrameTellGap * 1000.0) / 1000.0);
            m.put("warningSameFrameSamples", this.frameTellSamples);
            Map<String, Object> gap = "B".equals(this.role) ? this.renderVsServer() : Map.of();
            m.put("renderVsServer", gap);
            m.put("fadeAtKillPieces", this.fadeAtKillPieces);
            m.put("fadeAtMidPieces", this.fadeAtMidPieces);
            m.put("fadeAtEndPieces", this.fadeAtEndPieces);
            m.put("screenshots", this.shots);
            Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
            HageQa.result(
               audit, "caster_warning_hidden", !"A".equals(this.role) || !this.sawCasterWarningBug, "sawCasterWarningBug=" + this.sawCasterWarningBug
            );
            if ("B".equals(this.role)) {
               HageQa.result(audit, "onlooker_saw_warning", this.defenderWarningTicks > 0, "defenderWarningTicks=" + this.defenderWarningTicks);
               HageQa.result(audit, "onlooker_received_steers", this.maxSteerCount >= 4, "maxSteerCount=" + this.maxSteerCount);
               HageQa.result(
                  audit,
                  "onlooker_smooth_glide",
                  this.smoothSamples >= 40 && this.maxOnlookerTickJump <= 0.35,
                  "samples=" + this.smoothSamples + " maxJump=" + this.maxOnlookerTickJump
               );
               double maxGap = gap.get("maxGap") instanceof Double d ? d : Double.NaN;
               int matched = gap.get("matched") instanceof Integer n ? n : 0;
               HageQa.result(
                  audit,
                  "onlooker_render_vs_server",
                  matched >= 40 && maxGap <= 0.6,
                  "matched=" + matched + " maxGap=" + maxGap + " meanGap=" + gap.get("meanGap")
               );
               HageQa.result(
                  audit,
                  "onlooker_warning_on_field",
                  this.frameTellSamples >= 40 && this.maxFrameTellGap <= 0.6,
                  "sameFrameSamples=" + this.frameTellSamples + " maxGap=" + this.maxFrameTellGap + " (tick-sampled max " + this.maxTellRenderGap + ")"
               );
               HageQa.result(
                  audit,
                  "early_end_smooth_fade_client",
                  this.fadeAtKillPieces > 0 && this.fadeAtMidPieces > 0 && this.fadeAtEndPieces == 0,
                  "kill=" + this.fadeAtKillPieces + " mid=" + this.fadeAtMidPieces + " end=" + this.fadeAtEndPieces
               );
            }
         }
      );
      s.done(ANY, 0.2F);
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            mc.options.setCameraType("A".equals(this.role) ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
            this.sized = true;
         }

         if (mc.gui.screen() instanceof DeathScreen) {
            if (++this.deathScreenTicks >= 20) {
               this.deathScreenTicks = 0;
               mc.player.respawn();
               mc.gui.setScreen(null);
            }
         } else if (mc.gui.screen() != null) {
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
            this.restoreLens(mc);
            releaseKeys(mc);
            return true;
         } else {
            String raw = readQuiet(this.coordDir.resolve("phase.txt")).trim();
            if (raw.startsWith("DONE:")) {
               this.restoreLens(mc);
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
      this.lastPhase = raw;
      releaseKeys(mc);
      String[] parts = raw.split(":");
      this.restoreLens(mc);
      this.foeTrail.clear();
      this.momentsTaken.clear();
      this.trialIdx = Integer.parseInt(parts[0]);
      this.mode = parts[1];
      this.phaseServerTick = parts.length > 2 ? Long.parseLong(parts[2]) : mc.level.getGameTime();
      this.phaseTicks = 0;
      this.fieldSent = false;
      this.truthSent = false;
      this.dodgeSent = false;
      this.activeCasterId = -1;
      this.activeCastStart = -1L;
      this.prevOnlookerCastStart = Long.MIN_VALUE;
      this.prevOnlookerCenter = null;
      this.shot1Taken = false;
      this.shot2Taken = false;
      this.aimStreak[0] = 0;
      if ("A".equals(this.role)) {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      } else {
         mc.options.setCameraType("caster_freedom_truth_hitstun".equals(this.mode) ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
      }
   }

   private void tickCaster(Minecraft mc) {
      AbstractClientPlayer foe = findPlayer(mc, "FieldQaB");
      Vec3 lagged = null;
      if (foe != null) {
         this.foeTrail.addLast(foe.position());

         while (this.foeTrail.size() > 4) {
            this.foeTrail.removeFirst();
         }

         lagged = this.foeTrail.peekFirst();
      }

      Vec3 aimTarget = null;
      String castAge = this.mode;
      switch (castAge) {
         case "pvp_sprint_chase":
         case "pvp_dodge_escape":
         case "early_end_smooth_fade":
            if (lagged != null) {
               aimTarget = lagged.add(0.0, 0.25, 0.0);
            }
            break;
         case "caster_freedom_truth_hitstun":
            if (foe != null) {
               aimTarget = foe.position().add(0.0, 0.25, 0.0);
            }

            if (this.fieldSent && this.phaseTicks >= 24 && this.phaseTicks <= 56) {
               mc.options.keyRight.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
            } else {
               mc.options.keyRight.setDown(false);
               mc.options.keySprint.setDown(false);
            }

            if (this.fieldSent && !this.truthSent && this.phaseTicks >= 38) {
               int truthPage = pageIndex("mimosa_flower_of_truth");
               if (truthPage >= 0) {
                  this.truthSent = true;
                  CloverShoulderAim.resend(mc.player);
                  ClientPacketDistributor.sendToServer(new CastPagePayload(truthPage, ++this.castReqId), new CustomPacketPayload[0]);
               }
            }
            break;
         case "terrain_steps_wall_water":
            if (this.phaseTicks < 34) {
               aimTarget = new Vec3(11.0, 151.0, 2.5);
            } else if (this.phaseTicks < 48) {
               aimTarget = new Vec3(11.0, 152.0, -3.5);
            } else if (this.phaseTicks < 60) {
               aimTarget = new Vec3(14.0, 150.0, -4.0);
            } else if (this.phaseTicks < 72) {
               aimTarget = new Vec3(18.5, 151.0, -6.5);
            } else {
               aimTarget = new Vec3(14.5, 150.0, -10.5);
            }
      }

      if (aimTarget != null) {
         ShoulderAimScenario.aimAt(mc, aimTarget, this.aimStreak, true);
      }

      if (!this.fieldSent && this.phaseTicks >= 10) {
         int fieldPage = pageIndex("mimosa_flowerbud_shot");
         if (fieldPage >= 0) {
            this.fieldSent = true;
            CloverShoulderAim.resend(mc.player);
            ClientPacketDistributor.sendToServer(new CastPagePayload(fieldPage, ++this.castReqId), new CustomPacketPayload[0]);
         }
      }

      if (this.fieldSent && ClientTells.auditWarning(mc.player.getId(), mc.level.getGameTime())) {
         this.sawCasterWarningBug = true;
      }

      this.resolveActiveCast(mc);
      long castAge = this.activeCastStart >= 0L ? mc.level.getGameTime() - this.activeCastStart : -1L;
      String moment = this.moment(castAge);
      if (moment != null) {
         this.grab(mc, "a_" + moment + "_shoulder");
      }
   }

   @Nullable
   private String moment(long castAge) {
      String m = null;
      if ("pvp_sprint_chase".equals(this.mode)) {
         if (castAge >= 42L) {
            m = "2_turning";
         } else if (castAge >= 20L) {
            m = "1_gliding";
         }
      } else if ("pvp_dodge_escape".equals(this.mode) && castAge >= 28L) {
         m = "3_rest";
      }

      return m != null && this.momentsTaken.add(m) ? m : null;
   }

   private void sheetShots(Minecraft mc, long castAge) {
      if (this.lensOn && castAge >= this.lensAge + 2L) {
         this.grab(mc, "b_" + this.lensMoment + "_side");
         this.restoreLens(mc);
      }

      String now = this.moment(castAge);
      if (now != null) {
         this.grab(mc, "b_" + now + "_eyes");
         AbstractClientPlayer caster = findPlayer(mc, "FieldQaA");
         Vec3 c = CloverMoveVfx.auditFlowerfieldCenter(this.activeCasterId, this.activeCastStart, castAge);
         if (caster != null && c != null) {
            this.placeLens(mc, caster.position(), c);
            this.lensAge = castAge;
            this.lensMoment = now;
         }
      }
   }

   private void placeLens(Minecraft mc, Vec3 caster, Vec3 field) {
      Vec3 mid = caster.add(field).scale(0.5);
      double dx = field.x - caster.x;
      double dz = field.z - caster.z;
      double len = Math.sqrt(dx * dx + dz * dz);
      if (len < 0.001) {
         dx = 0.0;
         dz = -1.0;
         len = 1.0;
      }

      Vec3 eye = mid.add(dz / len * 10.0, 4.0, -dx / len * 10.0);
      Vec3 focus = mid.add(0.0, 0.6, 0.0);
      ArmorStand lens = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      float[] look = CloverAimMath.rotation(focus.subtract(eye));
      lens.snapTo(eye.x, eye.y - lens.getEyeHeight(), eye.z, look[0], look[1]);
      lens.setYHeadRot(look[0]);
      if (!this.lensOn) {
         this.hudWasHidden = mc.gui.hud.isHidden();
      }

      if (!mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }

      mc.setCameraEntity(lens);
      this.lensOn = true;
   }

   private void restoreLens(Minecraft mc) {
      if (this.lensOn) {
         this.lensOn = false;
         mc.setCameraEntity(mc.player);
         if (mc.gui.hud.isHidden() != this.hudWasHidden) {
            mc.gui.hud.toggle();
         }
      }
   }

   private Map<String, Object> renderVsServer() {
      Map<String, Object> out = new LinkedHashMap<>();

      try {
         Path file = this.coordDir.resolve("server_trace.json");
         if (!Files.exists(file)) {
            out.put("error", "no server_trace.json");
            return out;
         }

         JsonObject all = (JsonObject)JSON.fromJson(Files.readString(file), JsonObject.class);
         Map<String, double[]> server = new LinkedHashMap<>();

         for (Entry<String, JsonElement> trial : all.entrySet()) {
            for (JsonElement el : trial.getValue().getAsJsonArray()) {
               JsonObject row = el.getAsJsonObject();
               JsonArray c = row.getAsJsonArray("c");
               server.put(trial.getKey() + "@" + row.get("t").getAsLong(), new double[]{c.get(0).getAsDouble(), c.get(1).getAsDouble(), c.get(2).getAsDouble()});
            }
         }

         double max = 0.0;
         double sum = 0.0;
         int n = 0;
         Map<String, Double> perTrial = new LinkedHashMap<>();

         for (Map<String, Object> row : this.renderTrace) {
            double shown = (Double)row.get("shownTick");
            long t0 = (long)Math.floor(shown);
            double[] a = server.get(row.get("mode") + "@" + t0);
            double[] b2 = server.get(row.get("mode") + "@" + (t0 + 1L));
            if (a != null) {
               double f = b2 == null ? 0.0 : shown - t0;
               double[] sv = b2 == null ? a : new double[]{a[0] + (b2[0] - a[0]) * f, a[1] + (b2[1] - a[1]) * f, a[2] + (b2[2] - a[2]) * f};
               double[] cv = (double[])row.get("c");
               double gap = Math.sqrt((cv[0] - sv[0]) * (cv[0] - sv[0]) + (cv[2] - sv[2]) * (cv[2] - sv[2]));
               row.put("server", sv);
               row.put("gap", Math.round(gap * 1000.0) / 1000.0);
               max = Math.max(max, gap);
               sum += gap;
               n++;
               perTrial.merge((String)row.get("mode"), gap, Math::max);
            }
         }

         out.put("matched", n);
         out.put("maxGap", Math.round(max * 1000.0) / 1000.0);
         out.put("meanGap", n == 0 ? Double.NaN : Math.round(sum / n * 1000.0) / 1000.0);
         out.put("maxGapByTrial", perTrial);
         Files.writeString(this.coordDir.resolve("client_trace_B.json"), JSON.toJson(this.renderTrace));
      } catch (Exception var25) {
         out.put("error", var25.toString());
      }

      return out;
   }

   private void tickDefender(Minecraft mc) {
      this.resolveActiveCast(mc);
      long now = mc.level.getGameTime();
      long castAge = this.activeCastStart >= 0L ? now - this.activeCastStart : -1L;
      if (this.activeCasterId >= 0 && this.activeCastStart >= 0L) {
         ClientMimosaEffects.Events evs = ClientMimosaEffects.events(this.activeCasterId, this.activeCastStart, "mimosa_flowerbud_shot");
         int steers = evs.all("field_steer").size();
         if (steers > this.maxSteerCount) {
            this.maxSteerCount = steers;
         }

         if (castAge >= 12L && castAge <= 65L && ClientTells.auditWarning(this.activeCasterId, now)) {
            this.defenderWarningTicks++;
         }

         if (("pvp_sprint_chase".equals(this.mode) || "pvp_dodge_escape".equals(this.mode)) && castAge >= 0L && castAge <= 75L) {
            double[] drawn = CloverMoveVfx.auditFlowerfieldDrawn(this.activeCasterId, this.activeCastStart);
            Vec3 center = drawn == null ? null : new Vec3(drawn[2], drawn[3], drawn[4]);
            if (center != null && evs.ended() == null) {
               Map<String, Object> row = new LinkedHashMap<>();
               row.put("mode", this.mode);
               row.put("t", now);
               row.put("castAge", castAge);
               row.put("clock", r3(drawn[0]));
               row.put("shownTick", r3(drawn[1]));
               row.put("c", new double[]{r3(center.x), r3(center.y), r3(center.z)});
               Vec3 tell = ClientTells.auditMovingCentre(this.activeCasterId);
               if (tell != null) {
                  double tg = Math.sqrt((tell.x - center.x) * (tell.x - center.x) + (tell.z - center.z) * (tell.z - center.z));
                  this.maxTellRenderGap = Math.max(this.maxTellRenderGap, tg);
                  this.tellRenderSamples++;
                  row.put("tell", new double[]{r3(tell.x), r3(tell.y), r3(tell.z)});
               }

               this.renderTrace.add(row);
               if (this.prevOnlookerCastStart == this.activeCastStart && this.prevOnlookerCenter != null && drawn[0] - this.prevOnlookerClock > 0.05) {
                  double jump = center.subtract(this.prevOnlookerCenter).horizontalDistance() / (drawn[0] - this.prevOnlookerClock);
                  if (jump > this.maxOnlookerTickJump) {
                     this.maxOnlookerTickJump = jump;
                  }

                  this.smoothSamples++;
               }

               this.prevOnlookerCastStart = this.activeCastStart;
               this.prevOnlookerCenter = center;
               this.prevOnlookerClock = drawn[0];
            }
         }

         if ("early_end_smooth_fade".equals(this.mode)) {
            CloverMimosaEventPayload end = evs.ended();
            if (end != null) {
               long sinceEnd = now - end.tick();
               if (sinceEnd >= 0L && sinceEnd <= 2L && this.fadeAtKillPieces < 0) {
                  MimosaFlowerfieldFrame f = MimosaFlowerfieldFrame.sample(this.activeCasterId, this.activeCastStart, (int)castAge);
                  this.fadeAtKillPieces = f.leaves + f.flowers.size() + f.petals;
                  this.grab(mc, "b_early_end_kill");
               } else if (sinceEnd >= 3L && sinceEnd <= 5L && this.fadeAtMidPieces < 0) {
                  MimosaFlowerfieldFrame f = MimosaFlowerfieldFrame.sample(this.activeCasterId, this.activeCastStart, (int)castAge);
                  this.fadeAtMidPieces = f.leaves + f.flowers.size() + f.petals;
                  this.grab(mc, "b_early_end_mid_fade");
               } else if (sinceEnd >= 7L && this.fadeAtEndPieces < 0) {
                  MimosaFlowerfieldFrame f = MimosaFlowerfieldFrame.sample(this.activeCasterId, this.activeCastStart, (int)castAge);
                  this.fadeAtEndPieces = f.leaves + f.flowers.size() + f.petals;
               }
            }
         }
      }

      if (this.phaseTicks < 8) {
         releaseKeys(mc);
      } else {
         String var14 = this.mode;
         switch (var14) {
            case "pvp_sprint_chase":
               float runYaw = castAge >= 34L ? 90.0F : -90.0F;
               face(mc, runYaw, 8.0F);
               mc.options.keyUp.setDown(true);
               mc.options.keySprint.setDown(true);
               mc.player.setSprinting(true);
               boolean left = castAge >= 0L && castAge / 8L % 2L == 0L;
               mc.options.keyLeft.setDown(left);
               mc.options.keyRight.setDown(!left);
               this.sheetShots(mc, castAge);
               break;
            case "pvp_dodge_escape":
               face(mc, 90.0F, 0.0F);
               this.sheetShots(mc, castAge);
               if (!BattleMode.on() && this.phaseTicks == 9) {
                  this.tapKey(mc, BattleMode.KEY.getKey().getValue());
               }

               if (castAge >= 31L) {
                  if (!this.dodgeSent) {
                     this.dodgeSent = true;
                     this.pressKey(mc, mc.options.keyRight.getKey().getValue(), true);
                     this.tapKey(mc, ClientMarsDefense.DODGE.getKey().getValue());
                     this.pressKey(mc, mc.options.keyRight.getKey().getValue(), false);
                  }

                  mc.options.keyUp.setDown(true);
                  mc.options.keySprint.setDown(true);
                  mc.player.setSprinting(true);
               } else {
                  releaseKeys(mc);
               }
               break;
            case "terrain_steps_wall_water":
               releaseKeys(mc);
               face(mc, -90.0F, 18.0F);
               if (!this.shot1Taken && castAge == 36L) {
                  this.shot1Taken = true;
                  this.grab(mc, "b_terrain_step_side");
               }

               if (!this.shot2Taken && castAge == 58L) {
                  this.shot2Taken = true;
                  this.grab(mc, "b_terrain_wall_drop_side");
               }
               break;
            default:
               releaseKeys(mc);
               face(mc, 0.0F, 12.0F);
         }
      }
   }

   private void frameTell() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && this.activeCasterId >= 0 && this.activeCastStart >= 0L) {
         if ("pvp_sprint_chase".equals(this.mode) || "pvp_dodge_escape".equals(this.mode)) {
            if (ClientMimosaEffects.events(this.activeCasterId, this.activeCastStart, "mimosa_flowerbud_shot").ended() == null) {
               double[] c = CloverMoveVfx.auditFlowerfieldDrawn(this.activeCasterId, this.activeCastStart);
               Vec3 tell = ClientTells.auditMovingCentre(this.activeCasterId);
               if (c != null && tell != null) {
                  double dx = tell.x - c[2];
                  double dz = tell.z - c[4];
                  this.maxFrameTellGap = Math.max(this.maxFrameTellGap, Math.sqrt(dx * dx + dz * dz));
                  this.frameTellSamples++;
               }
            }
         }
      }
   }

   private void tapKey(Minecraft mc, int key) {
      this.pressKey(mc, key, true);
      this.pressKey(mc, key, false);
   }

   private void pressKey(Minecraft mc, int key, boolean down) {
      try {
         this.keyboard
            .invoke(mc.keyboardHandler, mc.getWindow().handle(), down ? 1 : 0, new KeyEvent(key, GLFW.glfwGetKeyScancode(key), key == 342 && down ? 4 : 0));
      } catch (ReflectiveOperationException var5) {
         throw new IllegalStateException(var5);
      }
   }

   private static double r3(double v) {
      return Math.round(v * 1000.0) / 1000.0;
   }

   private void resolveActiveCast(Minecraft mc) {
      if (this.activeCasterId < 0 || this.activeCastStart < 0L) {
         AbstractClientPlayer caster = findPlayer(mc, "FieldQaA");
         if (caster != null) {
            long now = mc.level.getGameTime();

            for (long t = Math.max(this.phaseServerTick, now - 40L); t <= now + 2L; t++) {
               ClientMimosaEffects.Events evs = ClientMimosaEffects.events(caster.getId(), t, "mimosa_flowerbud_shot");
               if (evs.last("field_open") != null) {
                  this.activeCasterId = caster.getId();
                  this.activeCastStart = t;
                  return;
               }
            }
         }
      }
   }

   private static int pageIndex(String moveId) {
      CloverGrimoires.Book book = CloverGrimoires.book("mimosa");
      if (book == null) {
         return -1;
      } else {
         List<CloverGrimoires.Move> moves = book.moves();

         for (int i = 0; i < moves.size(); i++) {
            if (moveId.equals(moves.get(i).id())) {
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
