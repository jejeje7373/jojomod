package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientHiltWindup;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.vfx.CloverAntiMagicWardRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.MarsDefensePayload;
import com.blockclover.network.TestSwordSwingPayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class AstaWave2PvpClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "AstaQaA";
   private static final String USER_B = "AstaQaB";
   private static final String FLANK = "asta_demon_slayer_flank_lunge";
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25597");
   private final String role = System.getProperty("blockclover.qa.role", "A").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final int[] aimStreak = new int[]{0};
   private final ArrayDeque<Vec3> seenQueue = new ArrayDeque<>();
   private boolean sized;
   private boolean signalledReady;
   private String lastPhase = "";
   private int runIdx = -1;
   private int rep;
   private String trialId = "";
   private int phaseTicks;
   private boolean actionSent;
   private int castReqId;
   private boolean dodgeSent;
   private boolean turned;
   private boolean firstPerson;
   private int wardDrawsOn;
   private int wardTicks;
   private int wardDrawsInBurnout;
   private final List<String> shots = new ArrayList<>();

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 4200L;
   }

   @Override
   public String description() {
      return "Two-client Asta Wave 2 PvP rate QA (role=" + this.role + ", server=" + this.server + ")";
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
            Files.writeString(this.coordDir.resolve("loading" + this.role), "ok");
            audit.log("Role " + this.role + " connecting to " + this.server);
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_asta_wave2", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor("in_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor("run_trials", ANY, 0.0F, 3900.0F, this::tickClient);
      s.action("write_metrics", ANY, 0.0F, (mc, audit) -> {
         releaseKeys(mc);
         Map<String, Object> m = new LinkedHashMap<>();
         m.put("role", this.role);
         m.put("wardDrawsOn", this.wardDrawsOn);
         m.put("wardDrawsInBurnout", this.wardDrawsInBurnout);
         m.put("screenshots", this.shots);
         Files.writeString(this.coordDir.resolve("client_metrics_" + this.role + ".json"), JSON.toJson(m));
         String who = "A".equals(this.role) ? "" : "observer_";
         if (this.wardTicks > 0) {
            HageQa.result(audit, who + "ward_drawn_when_active", this.wardDrawsOn > 0, "wardDrawsOn=" + this.wardDrawsOn);
         }

         HageQa.result(audit, who + "ward_hidden_in_burnout", this.wardDrawsInBurnout == 0, "wardDrawsInBurnout=" + this.wardDrawsInBurnout);
      });
      s.done(ANY, 0.2F);
   }

   private boolean tickClient(Minecraft mc) {
      if (mc.player != null && mc.level != null) {
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         if (!this.sized) {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(2);
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            this.sized = true;
         }

         if (!this.signalledReady) {
            if ("A".equals(this.role) && !CloverUnrealSword.held(mc.player)) {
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

               if (this.runIdx < 0) {
                  return false;
               } else {
                  this.phaseTicks++;
                  if ("A".equals(this.role)) {
                     this.tickAsta(mc);
                  } else {
                     this.tickOpponent(mc);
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
      if (parts.length >= 4) {
         this.lastPhase = raw;
         releaseKeys(mc);
         this.runIdx = Integer.parseInt(parts[0]);
         this.trialId = parts[1];
         this.rep = Integer.parseInt(parts[3]);
         this.phaseTicks = 0;
         this.actionSent = false;
         this.dodgeSent = false;
         this.turned = false;
         this.aimStreak[0] = 0;
         this.seenQueue.clear();
         if ("A".equals(this.role)) {
            this.firstPerson = this.rep % 2 == 0
               && (
                  this.trialId.equals("sword_strafe")
                     || this.trialId.equals("flank_sprint")
                     || this.trialId.equals("flank_turn")
                     || this.trialId.equals("ward_bolt_45")
               );
            mc.options.setCameraType(this.firstPerson ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
         } else {
            boolean third = this.trialId.equals("flank_sprint") || this.trialId.equals("ward_bolt_45");
            mc.options.setCameraType(third ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         }
      }
   }

   @Nullable
   private Vec3 seen(@Nullable AbstractClientPlayer foe) {
      if (foe == null) {
         return null;
      } else {
         this.seenQueue.addLast(foe.position());

         while (this.seenQueue.size() > 3) {
            this.seenQueue.removeFirst();
         }

         return this.seenQueue.peekFirst();
      }
   }

   private void tickAsta(Minecraft mc) {
      AbstractClientPlayer foe = findPlayer(mc, "AstaQaB");
      long now = mc.level.getGameTime();
      int epoch = ClientComboOne.equipmentEpoch(mc.player);
      Vec3 foeSeen = this.seen(foe);
      int targetId = foe == null ? -1 : foe.getId();
      if (this.trialId.equals("ward_bolt_45")) {
         this.wardTicks++;
         if (CloverAntiMagicWardRenderer.lastDrawn() > 0) {
            this.wardDrawsOn++;
         }
      } else if (this.trialId.equals("ward_burnout_off") && this.actionSent && CloverAntiMagicWardRenderer.lastDrawn() > 0) {
         this.wardDrawsInBurnout++;
      }

      String var8 = this.trialId;
      switch (var8) {
         case "sword_close":
         case "sword_strafe":
         case "sword_sprint_away":
         case "sword_sprint_start":
         case "sword_sprint_start_far":
         case "sword_sprint_outside":
         case "sword_jump":
         case "sword_fly":
            if (foeSeen != null) {
               faceToward(mc, foeSeen.add(0.0, this.trialId.equals("sword_fly") ? 0.8 : 1.0, 0.0));
            }

            String var19 = this.trialId;

            int press = switch (var19) {
               case "sword_strafe" -> 11 + this.rep % 4;
               case "sword_sprint_away", "sword_sprint_start", "sword_sprint_start_far", "sword_sprint_outside" -> 7 + this.rep % 2;
               default -> 10 + this.rep % 3;
            };
            if (!this.actionSent && this.phaseTicks >= press) {
               this.actionSent = true;
               ClientPacketDistributor.sendToServer(new TestSwordSwingPayload(mc.player.getYRot(), 0, epoch, targetId), new CustomPacketPayload[0]);
            }

            CloverUnrealSword.Start cur = ClientComboOne.start(mc.player);
            if (this.rep == 0 && this.actionSent && cur.strike() >= 0 && now == CloverUnrealSword.contactTickOf(cur)) {
               this.grab(mc, "a_" + this.trialId);
            }

            if (this.rep == 0
               && this.trialId.equals("sword_sprint_start_far")
               && this.actionSent
               && cur.strike() == 0
               && now >= cur.strikeTick()
               && now < CloverUnrealSword.contactTickOf(cur)) {
               this.grab(mc, "a_chase_t" + (now - cur.strikeTick()));
            }
            break;
         case "sword_close_cone_wall":
            face(mc, 180.0F, 0.0F);
            if (!this.actionSent && this.phaseTicks >= 10) {
               this.actionSent = true;
               ClientPacketDistributor.sendToServer(new TestSwordSwingPayload(180.0F, 0, epoch, -1), new CustomPacketPayload[0]);
            }
            break;
         case "flank_sprint":
         case "flank_turn":
         case "flank_jump":
         case "flank_dodge":
         case "flank_wall":
         case "flank_ledge":
            if (foeSeen != null) {
               Vec3 chest = foeSeen.add(0.0, 1.0, 0.0);
               if (this.firstPerson) {
                  faceToward(mc, chest);
               } else {
                  ShoulderAimScenario.aimAt(mc, chest, this.aimStreak, true);
               }
            }

            if (!this.actionSent && this.phaseTicks >= 10 + this.rep % 3) {
               int page = pageIndex("asta", "asta_demon_slayer_flank_lunge");
               if (page >= 0) {
                  this.actionSent = true;
                  CloverShoulderAim.resend(mc.player);
                  ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
               }
            }

            CastStartPayload active = ClientCasts.active(mc.player.getId(), now);
            if (this.rep < 2 && active != null && "asta_demon_slayer_flank_lunge".equals(active.moveId()) && now - active.startTick() == 12L) {
               this.grab(mc, "a_" + this.trialId + "_" + (this.firstPerson ? "fp" : "shoulder"));
            }
            break;
         case "ward_bolt_45":
         case "ward_chains_45":
         case "ward_beam_45":
         case "ward_back_135":
         case "ward_burnout_off":
            face(mc, 180.0F, 0.0F);
            if (!this.actionSent) {
               String[] hp = readQuiet(this.coordDir.resolve("ward_fire.txt")).trim().split(":");
               if (hp.length >= 3 && hp[0].equals(this.trialId) && hp[1].equals(String.valueOf(this.runIdx)) && now >= Long.parseLong(hp[2])) {
                  this.actionSent = true;
                  ClientPacketDistributor.sendToServer(new TestSwordSwingPayload(180.0F, 0, epoch, -1), new CustomPacketPayload[0]);
               }
            }

            CloverUnrealSword.Start cur = ClientComboOne.start(mc.player);
            if (this.rep < 2 && this.actionSent && cur.strike() >= 0 && now == CloverUnrealSword.contactTickOf(cur)) {
               this.grab(mc, "a_" + this.trialId + "_" + (this.firstPerson ? "fp" : "3p"));
            }
            break;
         case "hilt_reach":
         case "hilt_slab":
         case "hilt_dodge":
         case "hilt_ledge":
            Vec3 lane = foeSeen != null && !this.trialId.equals("hilt_ledge")
               ? foeSeen.add(0.0, 1.0, 0.0)
               : new Vec3(0.5, mc.player.getY() + 1.0, mc.player.getZ() - 20.0);
            ShoulderAimScenario.aimAt(mc, lane, this.aimStreak, true);
            if (!this.actionSent && this.phaseTicks >= 10) {
               this.actionSent = true;
               ClientSkills.castMove("asta_hilt_check", ClientHiltWindup.request(++this.castReqId));
            }

            CastStartPayload active = ClientCasts.active(mc.player.getId(), now);
            if (this.rep == 0 && active != null && "asta_hilt_check".equals(active.moveId()) && now - active.startTick() == 10L) {
               this.grab(mc, "a_" + this.trialId);
            }
      }
   }

   private void tickOpponent(Minecraft mc) {
      AbstractClientPlayer asta = findPlayer(mc, "AstaQaA");
      long now = mc.level.getGameTime();
      CastStartPayload astaCast = asta == null ? null : ClientCasts.active(asta.getId(), now);
      long astaCastAge = astaCast == null ? -1L : now - astaCast.startTick();
      boolean flankCast = astaCast != null && "asta_demon_slayer_flank_lunge".equals(astaCast.moveId());
      boolean hiltCast = astaCast != null && "asta_hilt_check".equals(astaCast.moveId());
      if (this.trialId.equals("ward_bolt_45")) {
         this.wardTicks++;
         if (CloverAntiMagicWardRenderer.lastDrawn() > 0) {
            this.wardDrawsOn++;
         }
      } else if (this.trialId.equals("ward_burnout_off") && this.actionSent && CloverAntiMagicWardRenderer.lastDrawn() > 0) {
         this.wardDrawsInBurnout++;
      }

      if (this.phaseTicks < 5) {
         releaseKeys(mc);
      } else {
         String var10 = this.trialId;
         switch (var10) {
            case "sword_close":
            case "hilt_reach":
            case "hilt_slab":
               if (asta != null) {
                  faceToward(mc, asta.position().add(0.0, 1.1, 0.0));
               }

               if (this.rep == 0 && !this.actionSent && (this.trialId.equals("sword_close") ? this.phaseTicks == 16 : hiltCast && astaCastAge == 6L)) {
                  this.actionSent = true;
                  this.grab(mc, "b_" + this.trialId);
               }
               break;
            case "sword_strafe":
            case "flank_sprint":
               run(mc, -90.0F, true, false);
               break;
            case "sword_sprint_away":
               run(mc, 180.0F, true, false);
               break;
            case "sword_sprint_start":
            case "sword_sprint_start_far":
            case "sword_sprint_outside":
               if (this.phaseTicks >= 7 + this.rep % 2) {
                  run(mc, 180.0F, true, false);
               } else {
                  releaseKeys(mc);
               }
               break;
            case "sword_jump":
               if (asta != null) {
                  faceToward(mc, asta.position().add(0.0, 1.1, 0.0));
               }

               mc.options.keyLeft.setDown(this.rep % 2 == 0);
               mc.options.keyRight.setDown(this.rep % 2 != 0);
               mc.options.keyJump.setDown(true);
               break;
            case "flank_turn":
               if (!this.turned && flankCast && astaCastAge >= 4 + this.rep % 5) {
                  this.turned = true;
               }

               run(mc, this.turned ? (this.rep % 2 == 0 ? 0.0F : 180.0F) : -90.0F, true, false);
               break;
            case "flank_jump":
               run(mc, -90.0F, true, true);
               break;
            case "flank_dodge":
               face(mc, -90.0F, 10.0F);
               if (!this.dodgeSent && flankCast && astaCastAge >= 6 + this.rep % 5) {
                  this.dodgeSent = true;
                  int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                  int[] d = dirs[this.rep % 4];
                  ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, d[0], d[1]), new CustomPacketPayload[0]);
               }
               break;
            case "ward_bolt_45":
            case "ward_back_135":
            case "ward_burnout_off":
            case "ward_chains_45":
               if (asta != null) {
                  ShoulderAimScenario.aimAt(mc, asta.position().add(0.0, 1.0, 0.0), this.aimStreak, true);
               }

               if (!this.actionSent && this.phaseTicks >= 10) {
                  int page = this.trialId.equals("ward_chains_45")
                     ? pageIndex("revchi", "revchi_iron_chain_binding")
                     : pageIndex("magna", "magna_exploding_fireball");
                  if (page >= 0) {
                     this.actionSent = true;
                     CloverShoulderAim.resend(mc.player);
                     ClientPacketDistributor.sendToServer(new CastPagePayload(page, ++this.castReqId), new CustomPacketPayload[0]);
                  }
               }
               break;
            case "hilt_dodge":
               face(mc, 0.0F, 10.0F);
               if (!this.dodgeSent && hiltCast && astaCastAge >= 7L) {
                  this.dodgeSent = true;
                  ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, this.rep % 2 == 0 ? 1 : -1, 0), new CustomPacketPayload[0]);
               }
               break;
            default:
               releaseKeys(mc);
         }
      }
   }

   private static void run(Minecraft mc, float yaw, boolean sprint, boolean jump) {
      face(mc, yaw, 8.0F);
      mc.options.keyUp.setDown(true);
      mc.options.keySprint.setDown(sprint);
      mc.options.keyJump.setDown(jump);
      mc.player.setSprinting(sprint);
   }

   private static int pageIndex(String bookId, String moveId) {
      CloverGrimoires.Book book = CloverGrimoires.book(bookId);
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
      if (mc.level == null) {
         return null;
      } else {
         for (AbstractClientPlayer p : mc.level.players()) {
            if (name.equals(p.getPlainTextName())) {
               return p;
            }
         }

         return null;
      }
   }

   private static void face(Minecraft mc, float yaw, float pitch) {
      mc.player.setYRot(yaw);
      mc.player.yRotO = yaw;
      mc.player.setYHeadRot(yaw);
      mc.player.setXRot(pitch);
      mc.player.xRotO = pitch;
   }

   private static void faceToward(Minecraft mc, Vec3 target) {
      Vec3 eye = mc.player.getEyePosition();
      double dx = target.x - eye.x;
      double dy = target.y - eye.y;
      double dz = target.z - eye.z;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)));
      face(mc, yaw, pitch);
   }

   private static void releaseKeys(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyJump.setDown(false);
      mc.options.keyShift.setDown(false);
      if (mc.player != null) {
         mc.player.setSprinting(false);
      }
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
         if (p.getParent() != null) {
            Files.createDirectories(p.getParent());
         }

         Files.writeString(p, s);
      } catch (IOException var3) {
      }
   }
}
