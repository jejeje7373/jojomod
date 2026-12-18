package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverScreenFlash;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.blockclover.network.MarsDefensePayload;
import com.blockclover.skill.CastSkillMovePayload;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import com.blockclover.skill.SkillTrees;
import com.blockclover.worldgen.HageWorld;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

public final class SkillTwoPlayerClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String USER_A = "CloverQaA";
   private static final Set<String> PRIVATE_OR_PARTY_CUES = Set.of("reservoir", "ground_bead", "dial_friendly", "evening_dew", "walk_beside_me");
   private final String server = System.getProperty("blockclover.qa.server", "127.0.0.1:25590");
   private final String role = System.getProperty("blockclover.qa.role", "B").toUpperCase(Locale.ROOT);
   private final Path coordDir = Path.of(System.getProperty("blockclover.qa.coordDir", "coord"));
   private final Set<String> acked = new HashSet<>();
   private String activePhase = "";
   private long phaseEnteredAtNs;
   private int phaseTicks;
   private boolean capturePending;
   private boolean captureDoneForPhase;
   private boolean sentGuardOn;
   private boolean sentDodge;
   private boolean respecRequestedAdd;
   private boolean respecRequestedBlocked;
   private boolean respecRequestedReset;
   private boolean dimSignaledLeave;
   private boolean dimSawHage;
   private boolean reconnectDisconnected;
   private boolean reconnectClearedMaps;
   private boolean reconnectRequested;
   private int lastCueEntries = -1;
   private long outlinePassesAtPhaseStart;
   private long duplicateDrawsAtPhaseStart;
   private long phaseWorldTick;
   private Path idleShotPath;

   @Override
   public String description() {
      return "Two-client dedicated-server skill-tree integration (role=" + this.role + ", server=" + this.server + ")";
   }

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 720L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title_ready", ANY, 0.5F, 60.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() != null && mc.level == null);
      if ("B".equals(this.role)) {
         s.action("observer_ready_at_title", ANY, 0.0F, (mc, x) -> this.writeSignal("b_at_title.txt"));
         s.waitFor("observer_connect_for_ward", ANY, 0.0F, 60.0F, mc -> this.hasSignal("connect_b.txt"));
      }

      s.action(
         "connect_dedicated",
         ANY,
         0.2F,
         (mc, x) -> {
            x.log("Role " + this.role + " connecting to " + this.server);
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_2p_qa", this.server, Type.OTHER), false, null
            );
         }
      );
      s.waitFor(
         "joined_dedicated", ANY, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null && mc.getSingleplayerServer() == null && mc.gui.screen() == null
      );
      s.action(
         "configure_client_view",
         ANY,
         0.2F,
         (mc, x) -> {
            CharacterRenderMode.set(CharacterOutline.shaderPackInUse() ? CharacterRenderMode.FULL_OUTLINE : CharacterRenderMode.FULL);
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(70);
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }

            x.log(
               "Role "
                  + this.role
                  + " ready: packInUse="
                  + CharacterOutline.shaderPackInUse()
                  + " vfxPack="
                  + CloverMoveVfxRenderer.packInUse()
                  + " grimoireSkillTrees="
                  + ClientSkills.enabled()
            );
         }
      );
      s.waitFor("run_coordinated_phases", ANY, 0.0F, 660.0F, mc -> this.tickPhaseLoop(mc, s));
      s.done(ANY, 0.2F);
   }

   private boolean tickPhaseLoop(Minecraft mc, ClientAudit.Script x) {
      if (this.capturePending) {
         return false;
      } else {
         String phase = this.readPhase();
         if (phase.isEmpty()) {
            return false;
         } else {
            if (!this.activePhase.isEmpty()
               && !this.activePhase.equals(phase)
               && !this.activePhase.endsWith("_setup")
               && !this.acked.contains(this.activePhase)) {
               x.fail("Role " + this.role + " missed " + this.activePhase + " before " + phase);
            }

            if ("done".equals(phase)) {
               this.ack("done");
               return true;
            } else {
               if (!phase.equals(this.activePhase)) {
                  this.activePhase = phase;
                  this.phaseEnteredAtNs = System.nanoTime();
                  this.phaseTicks = 0;
                  this.captureDoneForPhase = false;
                  this.sentGuardOn = false;
                  this.sentDodge = false;
                  this.respecRequestedAdd = false;
                  this.respecRequestedBlocked = false;
                  this.respecRequestedReset = false;
                  this.dimSignaledLeave = false;
                  this.dimSawHage = false;
                  this.reconnectDisconnected = false;
                  this.reconnectClearedMaps = false;
                  this.reconnectRequested = false;
                  this.outlinePassesAtPhaseStart = CharacterRenderer.stats().outlinePasses();
                  this.phaseWorldTick = mc.level == null ? 0L : mc.level.getGameTime();
                  this.duplicateDrawsAtPhaseStart = CloverMoveVfxRenderer.duplicateCueDrawsForAudit();
                  x.log("Role " + this.role + " entering phase: " + phase);
               }

               if (this.acked.contains(phase)) {
                  return false;
               } else {
                  this.phaseTicks++;
                  if ("magna_flash_hit".equals(phase)) {
                     double wash = CloverScreenFlash.weight();
                     if (wash > 0.1 || this.phaseTicks >= 140) {
                        String name = "A".equals(this.role) ? "a_magna_caster_flash" : "b_magna_hit_flash";
                        HageQa.result(x, name, wash > 0.1, "participant wash=" + wash);
                        this.grabThenAck(mc, x, name, phase);
                     }

                     return false;
                  } else if ("luck_pvp_dodge".equals(phase)) {
                     AbstractClientPlayer luck = (AbstractClientPlayer)("A".equals(this.role) ? mc.player : findPeerA(mc));
                     boolean zap = luck != null && cueKinds(luck.getId()).contains("riposte");
                     if (zap || this.phaseTicks >= 200) {
                        String name = "A".equals(this.role) ? "a_luck_riposte_caster" : "b_luck_riposte_target";
                        HageQa.result(x, name, zap, "riposte cue seen=" + zap);
                        this.grabThenAck(mc, x, name, phase);
                     }

                     return false;
                  } else if ("revchi_pvp_reach".equals(phase)) {
                     AbstractClientPlayer revchi = (AbstractClientPlayer)("A".equals(this.role) ? mc.player : findPeerA(mc));
                     boolean cut = revchi != null && cueKinds(revchi.getId()).contains("parting_cut");
                     if (cut || this.phaseTicks >= 200) {
                        String name = "A".equals(this.role) ? "a_revchi_parting_cut_caster" : "b_revchi_parting_cut_target";
                        HageQa.result(x, name, cut, "parting_cut cue seen=" + cut);
                        this.grabThenAck(mc, x, name, phase);
                     }

                     return false;
                  } else {
                     if ("A".equals(this.role)) {
                        this.tickRoleA(mc, x, phase);
                     } else {
                        this.tickRoleB(mc, x, phase);
                     }

                     return false;
                  }
               }
            }
         }
      }
   }

   private void tickRoleA(Minecraft mc, ClientAudit.Script x, String phase) {
      if (mc.level != null && mc.player != null) {
         int selfId = mc.player.getId();
         if ("visibility_filter".equals(phase)) {
            List<String> own = cueKinds(selfId);
            if (own.contains("reservoir") || this.phaseTicks > 100) {
               HageQa.result(x, "caster_private_mark_and_hidden_tell", own.contains("reservoir") && !own.contains("tell_royal"), own.toString());
               this.grabThenAck(mc, x, "a_private_mark", phase);
            }
         } else if (phase.startsWith("yuno_transition_")) {
            AbstractClientPlayer peerB = mc.level
               .players()
               .stream()
               .filter(p -> p != mc.player && "CloverQaB".equals(p.getGameProfile().name()))
               .findFirst()
               .orElse(null);
            if (peerB != null && ClientSkills.ofPlayer(peerB.getId()).active("hunted_prey")) {
               if (!this.hasSignal(phase + "_observer_ready.txt")) {
                  this.writeSignal(phase + "_observer_ready.txt");
               }

               if (this.hasSignal(phase + "_owner_saw.txt") && cueKinds(peerB.getId()).contains("hunted_prey")) {
                  HageQa.result(x, phase + "_public_at_observer", true, "peer=" + peerB.getId() + " cues=" + cueKinds(peerB.getId()));
                  this.ack(phase);
               }
            }
         } else if ("yuno_book_swap".equals(phase)) {
            if ("noelle".equals(ClientSkills.equippedBook()) && !cueKinds(selfId).contains("hunted_prey")) {
               HageQa.result(x, "yuno_mark_removed_from_owner", true, "book=noelle cues=" + cueKinds(selfId));
               this.ack(phase);
            }
         } else if (phase.startsWith("book_") || phase.startsWith("recast_")) {
            boolean recast = phase.startsWith("recast_");
            String book = phase.substring(recast ? 7 : 5);
            ServerSkillTwoPlayerDirector.Showcase sample = ServerSkillTwoPlayerDirector.SHOWCASES.get(book);
            if (this.hasSignal("ready_" + phase + ".txt")
               && (recast || this.hasSignal("server_ready_" + phase + ".txt"))
               && ClientSkills.own().active(sample.node())
               && this.phaseTicks >= ("asta".equals(book) ? 56 : 8)) {
               if (!this.hasSignal("cast_" + phase + ".txt")) {
                  CloverShoulderAim.used(mc.player);
                  CloverShoulderAim.resend(mc.player);
                  if (SkillTrees.nodeOfMove(sample.move()) != null) {
                     ClientPacketDistributor.sendToServer(new CastSkillMovePayload(sample.move(), this.phaseTicks), new CustomPacketPayload[0]);
                  } else {
                     List<CloverGrimoires.Move> moves = CloverGrimoires.book(book).moves();
                     int page = IntStream.range(0, moves.size()).filter(i -> sample.move().equals(moves.get(i).id())).findFirst().orElseThrow();
                     ClientPacketDistributor.sendToServer(new CastPagePayload(page, this.phaseTicks), new CustomPacketPayload[0]);
                  }

                  this.writeSignal("cast_" + phase + ".txt");
                  x.log("Caster requested " + sample.move() + " with " + sample.node());
               }

               if (recast) {
                  if (this.hasSignal("response_" + phase + ".txt")) {
                     this.ack(phase);
                  }
               } else if (this.hasSignal("ack_B_" + phase + ".txt")) {
                  this.grabThenAck(mc, x, "a_" + book + "_fp", phase);
               }
            }
         } else if ("respec_between_two".equals(phase)) {
            if (!this.respecRequestedAdd && "magna".equals(ClientSkills.equippedBook())) {
               this.respecRequestedAdd = true;
               ClientSkills.clearRefusal();
               ClientSkills.request(Set.of("hot_stitch", "loose_laces"), ClientSkills.revision());
            } else if (this.respecRequestedAdd && !this.respecRequestedBlocked && this.hasSignal("respec_combat_locked.txt")) {
               this.respecRequestedBlocked = true;
               ClientSkills.clearRefusal();
               ClientSkills.request(Set.of(), ClientSkills.revision());
            } else if (this.respecRequestedBlocked
               && !this.hasSignal("respec_refusal_seen.txt")
               && ClientSkills.lastRefusal() != null
               && ClientSkills.own().active("hot_stitch")) {
               HageQa.result(
                  x,
                  "a_combat_respec_refused",
                  "blockclover.command.skill.refuse.combat".equals(ClientSkills.lastRefusal()),
                  "refusal=" + ClientSkills.lastRefusal()
               );
               this.writeSignal("respec_refusal_seen.txt");
            } else if (this.hasSignal("respec_combat_cleared.txt") && !this.respecRequestedReset) {
               this.respecRequestedReset = true;
               ClientSkills.clearRefusal();
               ClientSkills.request(Set.of(), ClientSkills.revision());
            } else if (this.respecRequestedReset && ClientSkills.lastRefusal() != null && !this.acked.contains(phase)) {
               HageQa.result(
                  x,
                  "a_respec_reset_accepted",
                  false,
                  "refusal=" + ClientSkills.lastRefusal() + " inCombat=" + ClientSkills.inCombat() + " nodes=" + ClientSkills.own().nodes()
               );
               this.ack(phase);
            } else {
               if (this.respecRequestedReset && ClientSkills.own().isEmpty()) {
                  HageQa.result(x, "a_respec_reset_accepted", true, "rev=" + ClientSkills.revision());
                  this.ack(phase);
               }
            }
         } else {
            if (this.phaseTicks >= 30 || "late_join_verify".equals(phase) && this.phaseTicks >= 10) {
               this.ack(phase);
            }
         }
      }
   }

   private void tickRoleB(Minecraft mc, ClientAudit.Script x, String phase) {
      if (phase.startsWith("yuno_transition_")) {
         if (mc.level != null && mc.player != null && ClientSkills.own().active("hunted_prey") && !this.hasSignal(phase + "_owner_ready.txt")) {
            this.writeSignal(phase + "_owner_ready.txt");
         }

         if (mc.level != null && mc.player != null && !this.hasSignal(phase + "_owner_saw.txt") && cueKinds(mc.player.getId()).contains("hunted_prey")) {
            HageQa.result(x, phase + "_mark_received", true, "cues=" + cueKinds(mc.player.getId()));
            this.writeSignal(phase + "_owner_saw.txt");
         }

         if (phase.endsWith("dimension") && mc.level != null && mc.level.dimension() == HageWorld.LEVEL) {
            this.writeSignal("yuno_hage_seen.txt");
         }

         if (phase.endsWith("death") && mc.player != null && mc.player.isDeadOrDying() && mc.player.deathTime > 10) {
            mc.player.respawn();
         }

         if (phase.endsWith("relog") && this.hasSignal("yuno_relog_disconnect.txt")) {
            if (!this.reconnectDisconnected && mc.level != null) {
               this.reconnectDisconnected = true;
               mc.disconnectFromWorld(Component.empty());
            } else if (mc.level == null && mc.gui.screen() != null && !this.reconnectRequested) {
               HageQa.result(
                  x,
                  "yuno_logout_client_maps_empty",
                  ClientSkills.diagnosticSizes().values().stream().allMatch(i -> i == 0),
                  ClientSkills.diagnosticSizes().toString()
               );
               this.reconnectRequested = true;
               ConnectScreen.startConnecting(
                  new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_yuno_qa", this.server, Type.OTHER), false, null
               );
            } else if (this.reconnectRequested && mc.level != null && mc.player != null && ClientSkills.enabled()) {
               this.writeSignal("yuno_rejoined.txt");
            }
         }

         if (mc.level != null
            && mc.player != null
            && mc.level.dimension() == Level.OVERWORLD
            && this.hasSignal(phase + "_returned.txt")
            && ClientSkills.own().active("hunted_prey")
            && !cueKinds(mc.player.getId()).contains("hunted_prey")) {
            HageQa.result(x, phase + "_client_clean_and_trained", true, "nodes=" + ClientSkills.own().nodes() + " transient=" + cueKinds(mc.player.getId()));
            this.ack(phase);
         }
      } else if ("reconnect_mid_effect".equals(phase)) {
         this.handleReconnectB(mc, x, phase);
      } else if (mc.level != null && mc.player != null) {
         AbstractClientPlayer peerA = findPeerA(mc);
         if (phase.startsWith("solas_idle_")) {
            if (this.phaseTicks >= 20 && peerA != null) {
               CharacterRenderer.Stats stats = CharacterRenderer.stats();
               boolean packOk = CharacterOutline.shaderPackInUse() && CloverMoveVfxRenderer.packInUse();
               boolean outlineOk = !stats.outlineOff() && stats.outlinePasses() > this.outlinePassesAtPhaseStart && stats.batchedDepthDraws() > 0L;
               checkDistantHorizons(x);
               HageQa.result(
                  x,
                  "solas_pack_and_outline_active",
                  packOk && outlineOk,
                  "pack="
                     + packOk
                     + " passes="
                     + (stats.outlinePasses() - this.outlinePassesAtPhaseStart)
                     + " depthDraws="
                     + stats.batchedDepthDraws()
                     + " off="
                     + stats.outlineOff()
               );
               this.idleShotPath = x.output().resolve("screenshots").resolve(phase + ".png");
               this.grabThenAck(mc, x, phase, phase);
            }
         } else if ("late_join_verify".equals(phase)) {
            int entries = ClientSkills.diagnosticSizes().getOrDefault("cueEntries", 0);
            if (entries != this.lastCueEntries) {
               x.log("late join cue rows " + this.lastCueEntries + " -> " + entries + " at " + mc.level.getGameTime() + " peerA=" + (peerA != null));
               this.lastCueEntries = entries;
            }

            if (peerA != null && this.phaseTicks >= 1) {
               SkillBuild bA = ClientSkills.ofPlayer(peerA.getId());
               List<String> kinds = cueKinds(peerA.getId());
               boolean ok = ClientSkills.enabled()
                  && "heath".equals(bA.book())
                  && bA.active("rime_dial")
                  && kinds.contains("dial_ground")
                  && !kinds.contains("dial_friendly")
                  && CloverMoveVfxRenderer.activeSkillCueSpans() > 0;
               if (!ok && this.phaseTicks < 100) {
                  return;
               }

               HageQa.result(
                  x,
                  "b_late_join_sees_public_hides_party",
                  ok,
                  "book="
                     + bA.book()
                     + " nodes="
                     + bA.nodes()
                     + " cues="
                     + ClientSkills.cues(peerA.getId()).stream().map(c -> c.kind() + "@" + c.until()).toList()
                     + " clientNow="
                     + mc.level.getGameTime()
                     + " maps="
                     + ClientSkills.diagnosticSizes()
                     + " spans="
                     + CloverMoveVfxRenderer.activeSkillCueSpans()
                     + " ticks="
                     + this.phaseTicks
               );
               this.grabThenAck(mc, x, "b_late_join_mid_effect", phase);
            }
         } else if ("visibility_filter".equals(phase) && peerA != null) {
            List<String> received = cueKinds(peerA.getId());
            if (received.contains("tell_royal") || this.phaseTicks > 100) {
               HageQa.result(
                  x, "observer_received_tell_without_private_mark", received.contains("tell_royal") && !received.contains("reservoir"), received.toString()
               );
               this.grabThenAck(mc, x, "b_public_tell", phase);
            }
         } else if (phase.startsWith("recast_")) {
            if (this.hasSignal("response_" + phase + ".txt")) {
               this.ack(phase);
            }
         } else if ("yuno_book_swap".equals(phase) && peerA != null) {
            if (!ClientSkills.ofPlayer(peerA.getId()).active("shepherds_wind") && !cueKinds(peerA.getId()).contains("hunted_prey")) {
               HageQa.result(x, "yuno_peer_book_swap_synced", true, "previousYunoBuildWithdrawn cues=" + cueKinds(peerA.getId()));
               this.ack(phase);
            }
         } else if (phase.startsWith("book_") && peerA != null) {
            String book = phase.substring(5);
            ServerSkillTwoPlayerDirector.Showcase sample = ServerSkillTwoPlayerDirector.SHOWCASES.get(book);
            SkillBuild build = ClientSkills.ofPlayer(peerA.getId());
            if (book.equals(build.book()) && build.active(sample.node())) {
               if (!this.hasSignal("ready_" + phase + ".txt")) {
                  this.writeSignal("ready_" + phase + ".txt");
               }

               if (this.hasSignal("cast_" + phase + ".txt")) {
                  int quads = CloverMoveVfxRenderer.lastSkillQuads(sample.node());
                  List<String> leaked = cueKinds(peerA.getId()).stream().filter(PRIVATE_OR_PARTY_CUES::contains).toList();
                  if (!leaked.isEmpty()) {
                     x.fail("Owner or party cues reached hostile B: " + leaked);
                  }

                  CloverMagnaScorchPayload impact = CloverMoveVfxRenderer.magnaImpactForAudit();
                  boolean matchedImpact = !"magna".equals(book)
                     || impact != null && impact.entityId() == peerA.getId() && impact.start() >= this.phaseWorldTick;
                  boolean wardVisible = !"heath".equals(book) || cueKinds(peerA.getId()).contains("dial_ground");
                  if (quads > 0 && matchedImpact && wardVisible || this.phaseTicks > 175) {
                     boolean solas = CharacterOutline.shaderPackInUse();
                     boolean outline = !solas
                        || !CharacterRenderer.stats().outlineOff() && CharacterRenderer.stats().outlinePasses() > this.outlinePassesAtPhaseStart;
                     String shot = (solas ? "solas_" : "b_") + book + "_ext";
                     int hand = CloverMoveVfxRenderer.lastHandQuads("");
                     long duplicates = CloverMoveVfxRenderer.duplicateCueDrawsForAudit() - this.duplicateDrawsAtPhaseStart;
                     if ("magna".equals(book)) {
                        double wash = CloverScreenFlash.weight();
                        HageQa.result(x, shot + "_observer_flash", wash <= 0.1, "bystander wash=" + wash);
                     }

                     HageQa.result(
                        x,
                        shot + "_visibility",
                        quads > 0 && matchedImpact && wardVisible && hand == 0 && leaked.isEmpty() && outline && duplicates == 0L,
                        "node="
                           + sample.node()
                           + " attributedQuads="
                           + quads
                           + " observerHandQuads="
                           + hand
                           + ("magna".equals(book) ? " impact=" + impact : "")
                           + " duplicateCueDraws="
                           + duplicates
                           + " outline="
                           + outline
                           + " cues="
                           + cueKinds(peerA.getId())
                     );
                     this.grabThenAck(mc, x, shot, phase, solas && this.idleShotPath != null);
                  }
               }
            }
         } else if ("combat_guard".equals(phase)) {
            if (!this.sentGuardOn && this.phaseTicks >= 6) {
               this.sentGuardOn = true;
               ClientPacketDistributor.sendToServer(new MarsDefensePayload(1, 0, 0), new CustomPacketPayload[0]);
            }

            if (this.hasSignal("guard_struck.txt") && !this.captureDoneForPhase) {
               this.captureDoneForPhase = true;
               this.grabThenAck(mc, x, "b_guard_vs_a", phase);
               ClientPacketDistributor.sendToServer(new MarsDefensePayload(0, 0, 0), new CustomPacketPayload[0]);
            }
         } else if ("combat_dodge".equals(phase)) {
            if (!this.hasSignal("dodge_lane_ready.txt")) {
               this.writeSignal("dodge_lane_ready.txt");
            }

            if (!this.sentDodge && this.hasSignal("dodge_arrow_live.txt")) {
               this.sentDodge = true;
               ClientPacketDistributor.sendToServer(new MarsDefensePayload(2, 1, 0), new CustomPacketPayload[0]);
            }

            if (this.sentDodge && this.phaseTicks >= 24 && !this.captureDoneForPhase) {
               this.captureDoneForPhase = true;
               boolean accepted = ClientDodge.accepted(mc.player) != null;
               HageQa.result(x, "b_dodge_accepted_client", accepted, "dodge=" + ClientDodge.accepted(mc.player));
               this.grabThenAck(mc, x, "b_dodge_vs_a", phase);
            }
         } else if ("ally_heal_shield".equals(phase)) {
            if (peerA != null && this.phaseTicks >= 76 && !this.captureDoneForPhase) {
               float hp = mc.player.getHealth();
               float shield = CloverNoelleStatus.of(mc.player).shieldPool();
               if ((hp <= 12.2F || shield <= 0.0F) && this.phaseTicks < 170) {
                  return;
               }

               this.captureDoneForPhase = true;
               HageQa.result(
                  x, "b_ally_heal_and_shield_synced", hp > 12.2F && shield > 0.0F, "hp=" + hp + " shield=" + shield + " cues=" + cueKinds(peerA.getId())
               );
               this.grabThenAck(mc, x, "b_ally_heal_shield", phase);
            }
         } else if ("respec_between_two".equals(phase)) {
            if (peerA != null) {
               SkillBuild bA = ClientSkills.ofPlayer(peerA.getId());
               if (bA.active("hot_stitch") && bA.active("loose_laces")) {
                  this.respecRequestedAdd = true;
               }

               if (this.respecRequestedAdd && this.hasSignal("respec_combat_cleared.txt") && bA.isEmpty()) {
                  HageQa.result(x, "b_observed_a_respec_add_and_reset", true, "finalNodes=" + bA.nodes());
                  this.ack(phase);
               }
            }
         } else if ("respawn_cooldown".equals(phase)) {
            if (mc.player.isDeadOrDying()) {
               if (mc.player.deathTime > 10) {
                  mc.player.respawn();
               }
            } else {
               if (this.hasSignal("respawn_back.txt") && !this.captureDoneForPhase) {
                  this.captureDoneForPhase = true;
                  HageQa.result(x, "b_respawned_after_death", mc.player.getHealth() > 0.0F, "hp=" + mc.player.getHealth());
                  this.grabThenAck(mc, x, "b_after_respawn", phase);
               }
            }
         } else {
            if ("dim_change_mid_effect".equals(phase)) {
               if (!this.dimSignaledLeave && this.phaseTicks >= 12) {
                  this.dimSignaledLeave = true;
                  this.writeSignal("dim_b_ready_to_leave.txt");
                  return;
               }

               if (this.dimSignaledLeave && !this.dimSawHage && mc.level.dimension() == HageWorld.LEVEL) {
                  this.dimSawHage = true;
                  boolean cleared = peerA == null || ClientSkills.cues(peerA.getId()).isEmpty();
                  HageQa.result(
                     x, "b_dim_change_clears_old_cues", cleared, "dim=" + mc.level.dimension().identifier() + " maps=" + ClientSkills.diagnosticSizes()
                  );
                  this.writeSignal("dim_b_in_hage_ok.txt");
                  return;
               }

               if (this.dimSawHage && mc.level.dimension() == Level.OVERWORLD && peerA != null) {
                  List<String> kinds = cueKinds(peerA.getId());
                  if (kinds.contains("dial_ground") && ClientSkills.ofPlayer(peerA.getId()).active("rime_dial")) {
                     HageQa.result(x, "b_dim_return_resyncs_mid_effect", true, "cues=" + kinds);
                     this.grabThenAck(mc, x, "b_after_dim_change", phase);
                  }
               }
            }
         }
      }
   }

   private void handleReconnectB(Minecraft mc, ClientAudit.Script x, String phase) {
      if (!this.reconnectDisconnected) {
         if (mc.level != null && this.phaseTicks >= 10 && this.hasSignal("reconnect_cooldown_ready.txt")) {
            this.reconnectDisconnected = true;
            mc.disconnectFromWorld(Component.empty());
         }
      } else if (!this.reconnectClearedMaps) {
         if (mc.level == null) {
            Map<String, Integer> maps = ClientSkills.diagnosticSizes();
            boolean allZero = maps.values().stream().allMatch(v -> v == 0);
            HageQa.result(x, "b_disconnect_clears_client_maps", allZero, "maps=" + maps);
            this.reconnectClearedMaps = true;
         }
      } else if (!this.reconnectRequested) {
         if (mc.level == null && mc.gui.screen() != null) {
            this.reconnectRequested = true;
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(this.server), new ServerData("clover_2p_qa", this.server, Type.OTHER), false, null
            );
         }
      } else {
         if (mc.level != null && mc.player != null && mc.gui.screen() == null) {
            AbstractClientPlayer peerA = findPeerA(mc);
            if (peerA != null && ClientSkills.enabled()) {
               List<String> kinds = cueKinds(peerA.getId());
               if (ClientSkills.ofPlayer(peerA.getId()).active("rime_dial")
                  && kinds.contains("dial_ground")
                  && !kinds.contains("dial_friendly")
                  && CloverMoveVfxRenderer.activeSkillCueSpans() > 0) {
                  HageQa.result(x, "b_reconnect_mid_effect_resynced", true, "cues=" + kinds + " spans=" + CloverMoveVfxRenderer.activeSkillCueSpans());
                  this.grabThenAck(mc, x, "b_reconnect_mid_effect", phase);
               }
            }
         }
      }
   }

   private void grabThenAck(Minecraft mc, ClientAudit.Script x, String name, String phase) {
      this.grabThenAck(mc, x, name, phase, false);
   }

   private void grabThenAck(Minecraft mc, ClientAudit.Script x, String name, String phase, boolean checkSolasPixels) {
      this.capturePending = true;
      Path outFile = x.output().resolve("screenshots").resolve(name + ".png");
      Screenshot.grab(x.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> {
         x.log("captured " + outFile);
         if (checkSolasPixels && this.idleShotPath != null) {
            verifySolasPixels(x, name, this.idleShotPath, outFile);
         }

         this.capturePending = false;
         this.ack(phase);
      }));
   }

   private static void checkDistantHorizons(ClientAudit.Script x) {
      try {
         Class<?> api = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
         Field proxy = api.getField("renderProxy");
         Object result = proxy.getType().getMethod("getDhDepthTextureGlId").invoke(proxy.get(null));
         Object texture = result.getClass().getField("payload").get(result);
         boolean active = result.getClass().getField("success").getBoolean(result) && texture instanceof Integer id && id > 0;
         HageQa.result(x, "distant_horizons_depth_texture", active, "GL texture=" + texture);
      } catch (RuntimeException | ReflectiveOperationException var7) {
         x.fail("Distant Horizons depth texture unavailable: " + var7);
      }
   }

   private static void verifySolasPixels(ClientAudit.Script x, String name, Path idlePath, Path activePath) {
      try {
         if (!Files.isRegularFile(idlePath) || !Files.isRegularFile(activePath)) {
            x.fail("Missing shader capture " + name);
            return;
         }

         BufferedImage base = ImageIO.read(idlePath.toFile());
         BufferedImage active = ImageIO.read(activePath.toFile());
         if (base == null || active == null || base.getWidth() != active.getWidth() || base.getHeight() != active.getHeight()) {
            x.fail("Unusable shader capture " + name);
            return;
         }

         int changed = 0;
         int brightNonBlack = 0;
         int pureBlackDelta = 0;

         for (int y = 0; y < base.getHeight(); y += 2) {
            for (int px = 0; px < base.getWidth(); px += 2) {
               int a = base.getRGB(px, y);
               int b = active.getRGB(px, y);
               int r1 = a >> 16 & 0xFF;
               int g1 = a >> 8 & 0xFF;
               int b1 = a & 0xFF;
               int r2 = b >> 16 & 0xFF;
               int g2 = b >> 8 & 0xFF;
               int b2 = b & 0xFF;
               int diff = Math.abs(r2 - r1) + Math.abs(g2 - g1) + Math.abs(b2 - b1);
               if (diff >= 36) {
                  changed++;
                  int lum = (r2 + g2 + b2) / 3;
                  if (lum >= 28) {
                     brightNonBlack++;
                  } else {
                     pureBlackDelta++;
                  }
               }
            }
         }

         boolean ok = changed >= 120 && brightNonBlack > pureBlackDelta;
         HageQa.result(x, name + "_solas_pixels_non_black", ok, "changed=" + changed + " bright=" + brightNonBlack + " dark=" + pureBlackDelta);
      } catch (IOException var21) {
         x.fail("Could not read shader pixels for " + name + ": " + var21.getMessage());
      }
   }

   @Nullable
   private static AbstractClientPlayer findPeerA(Minecraft mc) {
      if (mc.level == null) {
         return null;
      } else {
         for (AbstractClientPlayer p : mc.level.players()) {
            if ("CloverQaA".equals(p.getGameProfile().name())) {
               return p;
            }
         }

         return null;
      }
   }

   private static List<String> cueKinds(int casterId) {
      return ClientSkills.cues(casterId).stream().map(SkillCueState::kind).toList();
   }

   private String readPhase() {
      Path p = this.coordDir.resolve("phase.txt");
      if (!Files.isRegularFile(p)) {
         return "";
      } else {
         try {
            return Files.readString(p).trim();
         } catch (IOException var3) {
            return "";
         }
      }
   }

   private void ack(String phase) {
      if (this.acked.add(phase)) {
         this.writeSignal("ack_" + this.role + "_" + phase + ".txt");
      }
   }

   private void writeSignal(String name) {
      try {
         Files.createDirectories(this.coordDir);
         Files.writeString(this.coordDir.resolve(name), "ok\n");
      } catch (IOException var3) {
      }
   }

   private boolean hasSignal(String name) {
      return Files.isRegularFile(this.coordDir.resolve(name));
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverTaskCamera.setQaAllowFirstPerson(false);
   }
}
