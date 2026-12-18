package com.blockclover.client.qa.scenario;

import com.blockclover.client.ceremony.CeremonyVisuals;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookInk;
import com.blockclover.client.magic.book.CloverBookTextures;
import com.blockclover.client.qa.ClientAudit;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

final class TowerCeremonyLightChecks {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final List<TowerCeremonyLightChecks.Shot> shots = new ArrayList<>();
   private final Set<String> crowdElements = new HashSet<>();
   private final List<TowerCeremonyLightChecks.Probe> probes = new ArrayList<>();
   private int readbacks;
   private Vec3 inFlight;
   private boolean playerAuraInView;

   void reset() {
      this.crowdElements.clear();
      this.inFlight = null;
      this.playerAuraInView = false;
   }

   void frame(Minecraft mc, ClientAudit.Script log, String id, String kind) throws Exception {
      ArrayList<TowerCeremonyLightChecks.Draw> draws = new ArrayList<>();
      int matching = 0;
      boolean focus = false;

      for (int i = 0; i < 24; i++) {
         CeremonyVisuals.AuraBook tower = CeremonyVisuals.auraBook(i);
         if (tower != null) {
            CloverBookAuraPose gpu = CloverBookAura.lastDrawn(CeremonyVisuals.auraId(i));
            Vec3 ndc = mc.gameRenderer.projectPointToScreen(tower.world());
            double pixelX = (1.0 + ndc.x) * mc.gameRenderer.mainRenderTarget().width * 0.5;
            double pixelY = (1.0 - ndc.y) * mc.gameRenderer.mainRenderTarget().height * 0.5;
            Camera camera = mc.gameRenderer.mainCamera();
            Vector3fc forward = camera.forwardVector();
            boolean onScreen = Math.abs(ndc.x) < 1.0
               && Math.abs(ndc.y) < 1.0
               && tower.world().subtract(camera.position()).dot(new Vec3(forward.x(), forward.y(), forward.z())) > 0.0;
            int surfaces = gpu == null ? 0 : gpu.surfaces().size();
            CloverBookInk.Mesh ink = gpu == null ? null : gpu.ink();
            String map = ink == null ? "" : ink.map().toString();
            boolean shared = gpu != null
               && gpu.element().equals(tower.element())
               && gpu.foilOnly() == tower.foilOnly()
               && gpu.strength() > 0.0F
               && surfaces >= 2
               && ink != null
               && (i < 23 || ink.vertices() >= 4);
            if (shared) {
               matching++;
               if (i < 23) {
                  this.crowdElements.add(gpu.element());
               }

               if (i == 23 && onScreen && ink.map().equals(CloverBookTextures.foil(id))) {
                  this.playerAuraInView = true;
               }

               if ((
                     "recipient".equals(kind) && i == 0 && "candidate_1".equals(tower.recipient()) && "water".equals(tower.element())
                        || "friend".equals(kind) && i == 22 && "friend".equals(tower.recipient()) && "fire".equals(tower.element())
                  )
                  && onScreen
                  && tower.seconds() >= tower.receipt()) {
                  focus = true;
               }
            }

            draws.add(
               new TowerCeremonyLightChecks.Draw(
                  i,
                  tower.edition(),
                  tower.recipient(),
                  tower.element(),
                  tower.foilOnly(),
                  tower.receipt(),
                  tower.strength(),
                  tower.world().x,
                  tower.world().y,
                  tower.world().z,
                  pixelX,
                  pixelY,
                  gpu != null,
                  surfaces,
                  map,
                  ink == null ? 0 : ink.vertices()
               )
            );
            if (i == 23 && kind.equals("player_in_flight")) {
               this.inFlight = tower.world();
            }
         }
      }

      if (kind.equals("recipient") || kind.equals("player_receipt")) {
         this.probe(mc, log, id + "_" + kind, CeremonyVisuals.auraId(kind.equals("recipient") ? 0 : 23));
      }

      this.shots.add(new TowerCeremonyLightChecks.Shot(id, kind, ClientCeremony.seconds(0.0F), CeremonyVisuals.lastSparkleCount(), draws));
      Files.writeString(log.output().resolve("tower-books.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.shots));
      if (kind.equals("busy_orbit")) {
         HageQa.result(
            log,
            "busy_hall_shared_book_renderer",
            draws.size() == 24 && matching >= 4 && this.crowdElements.size() >= 3,
            draws.size() + " staged, " + matching + " shared GPU book submissions, visible styles " + this.crowdElements
         );
      }

      if (kind.equals("recipient") || kind.equals("friend")) {
         HageQa.result(
            log,
            "named_" + kind + "_open_book_in_camera",
            focus,
            "t=" + ClientCeremony.seconds(0.0F) + ", close-up " + ClientCeremony.shot() + ", matching GPU submissions=" + matching
         );
      }
   }

   void receipt(Minecraft mc, ClientAudit.Script log, String id, String element) {
      CeremonyVisuals.AuraBook player = CeremonyVisuals.auraBook(23);
      boolean delivered = player != null
         && id.equals(player.edition())
         && "player".equals(player.recipient())
         && element.equals(player.element())
         && player.foilOnly() == "chain".equals(element)
         && player.world().distanceTo(mc.player.position()) < 2.4
         && this.inFlight != null
         && this.inFlight.distanceTo(player.world()) > 0.08;
      HageQa.result(
         log,
         id + "_same_edition_flies_into_hand",
         delivered && this.playerAuraInView,
         "edition="
            + id
            + " element="
            + element
            + " rendered="
            + this.playerAuraInView
            + " positional trace="
            + (player != null && this.inFlight != null ? this.inFlight + " to " + player.world() : "missing")
      );
   }

   private void probe(Minecraft mc, ClientAudit.Script log, String label, int holder) {
      RenderTarget target = mc.gameRenderer.mainRenderTarget();
      CloverBookAura.probePixels(
         holder,
         () -> Screenshot.grab(log.output().toFile(), "tower_pass_" + label + "_before.png", target, 1, ignored -> mc.execute(() -> this.readbacks++)),
         () -> {
            CloverBookAuraPose pose = CloverBookAura.lastDrawn(holder);
            Matrix4fc matrix = CloverBookAura.lastClip(holder);
            if (pose != null && matrix != null) {
               Rectangle box = new Rectangle();
               boolean first = true;

               for (List<Vector3f> board : pose.surfaces()) {
                  for (Vector3f corner : board) {
                     Vector4f projected = matrix.transform(new Vector4f(corner, 1.0F));
                     if (!(projected.w <= 0.0F)) {
                        int x = (int)Math.round((1.0 + projected.x / projected.w) * target.width * 0.5);
                        int y = (int)Math.round((1.0 - projected.y / projected.w) * target.height * 0.5);
                        if (first) {
                           box.setBounds(x, y, 1, 1);
                           first = false;
                        } else {
                           box.add(x, y);
                        }
                     }
                  }
               }

               box.grow(8, 8);
               this.probes.add(new TowerCeremonyLightChecks.Probe(label, box.intersection(new Rectangle(0, 0, target.width, target.height)), 0, 0));
               Screenshot.grab(log.output().toFile(), "tower_pass_" + label + "_after.png", target, 1, ignored -> mc.execute(() -> this.readbacks++));
            }
         }
      );
   }

   void finish(ClientAudit.Script s) {
      s.waitFor("six_same_frame_book_aura_pairs_written", GAME, 0.0F, 8.0F, mc -> this.probes.size() == 6 && this.readbacks == 12);
      s.action(
         "measure_light_at_submitted_book_corners",
         GAME,
         0.0F,
         (mc, log) -> {
            ArrayList<TowerCeremonyLightChecks.Probe> measured = new ArrayList<>();

            for (TowerCeremonyLightChecks.Probe probe : this.probes) {
               Path dir = log.output().resolve("screenshots");
               String name = "tower_pass_" + probe.label;
               BufferedImage before = read(dir, name + "_before.png");
               BufferedImage after = read(dir, name + "_after.png");
               int changed = 0;
               int max = 0;
               Rectangle box = probe.bounds;

               for (int y = box.y; y < box.y + box.height; y++) {
                  for (int x = box.x; x < box.x + box.width; x++) {
                     int a = before.getRGB(x, y);
                     int b = after.getRGB(x, y);
                     int delta = Math.max(
                        Math.abs((a & 0xFF) - (b & 0xFF)),
                        Math.max(Math.abs((a >>> 8 & 0xFF) - (b >>> 8 & 0xFF)), Math.abs((a >>> 16 & 0xFF) - (b >>> 16 & 0xFF)))
                     );
                     if (delta > 5) {
                        changed++;
                     }

                     max = Math.max(max, delta);
                  }
               }

               measured.add(new TowerCeremonyLightChecks.Probe(probe.label, box, changed, max));
               HageQa.result(
                  log,
                  probe.label + "_book_light_visible_in_framebuffer",
                  changed >= 4,
                  changed + " changed pixels around the submitted boards, peak RGB channel difference " + max + ", box " + box
               );
            }

            Files.writeString(log.output().resolve("tower-aura-pixels.json"), new GsonBuilder().setPrettyPrinting().create().toJson(measured));
         }
      );
   }

   void busyComparison(ClientAudit.Script script) {
      String off = "tower_pass_sparkles_before.png";
      String on = "tower_pass_sparkles_after.png";
      int[] captures = new int[]{0};
      script.action(
         "probe_busy_sparkle_draw",
         GAME,
         0.0F,
         (mc, log) -> {
            RenderTarget target = mc.gameRenderer.mainRenderTarget();
            CeremonyVisuals.probeSparkles(
               () -> Screenshot.grab(log.output().toFile(), "tower_pass_sparkles_before.png", target, 1, message -> mc.execute(() -> captures[0]++)),
               () -> Screenshot.grab(log.output().toFile(), "tower_pass_sparkles_after.png", target, 1, message -> mc.execute(() -> captures[0]++))
            );
         }
      );
      script.waitFor("same_frame_sparkle_captures_written", GAME, 0.0F, 8.0F, mc -> captures[0] == 2);
      script.action(
         "measure_only_sparkle_pass",
         GAME,
         0.0F,
         (mc, log) -> {
            Path dir = log.output().resolve("screenshots");
            BufferedImage before = read(dir, "tower_pass_sparkles_before.png");
            BufferedImage after = read(dir, "tower_pass_sparkles_after.png");
            int lit = 0;
            int dimmed = 0;
            HashSet<Integer> cells = new HashSet<>();

            for (int y = 0; y < after.getHeight(); y++) {
               for (int x = 0; x < after.getWidth(); x++) {
                  double delta = luma(after.getRGB(x, y)) - luma(before.getRGB(x, y));
                  if (delta > 9.0) {
                     lit++;
                     cells.add(y / 16 * ((after.getWidth() + 15) / 16) + x / 16);
                  } else if (delta < -5.0) {
                     dimmed++;
                  }
               }
            }

            HageQa.result(
               log,
               "native_same_frame_sparkle_light",
               lit >= 32 && cells.size() >= 6 && dimmed == 0,
               lit
                  + " pixels brighter by >9 luma across "
                  + cells.size()
                  + " distinct 16x16 regions, "
                  + dimmed
                  + " pixels dimmer by >5 after the isolated additive draw, "
                  + after.getWidth()
                  + "x"
                  + after.getHeight()
            );
         }
      );
   }

   private static BufferedImage read(Path dir, String name) throws Exception {
      return ImageIO.read(dir.resolve(name).toFile());
   }

   private static double luma(int rgb) {
      return 0.2126 * (rgb >>> 16 & 0xFF) + 0.7152 * (rgb >>> 8 & 0xFF) + 0.0722 * (rgb & 0xFF);
   }

   private record Draw(
      int index,
      String binding,
      String recipient,
      String element,
      boolean foilOnly,
      double receiptSeconds,
      float strength,
      double worldX,
      double worldY,
      double worldZ,
      double screenX,
      double screenY,
      boolean gpuDrawn,
      int boardSurfaces,
      String inkMap,
      int inkVertices
   ) {
   }

   private record Probe(String label, Rectangle bounds, int changed, int maxDifference) {
   }

   private record Shot(String award, String shot, double seconds, int submittedMotes, List<TowerCeremonyLightChecks.Draw> books) {
   }
}
