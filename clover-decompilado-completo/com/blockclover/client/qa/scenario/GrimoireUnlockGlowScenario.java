package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.magic.UnlockMomentMotion;
import com.blockclover.registry.CloverAttachments;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class GrimoireUnlockGlowScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String BOOK = "mimosa";
   private final List<GrimoireUnlockGlowScenario.Sample> samples = new ArrayList<>();
   private final Consumer<Post> listener = e -> this.frame();
   private ClientAudit.Script audit;
   private boolean recording;
   private long started;
   private long previous;
   private int saved;
   private CloverPlayerGrimoire savedBooks;
   private UnlockMarks savedMarks;
   private GameType savedMode;
   private String move = "";

   @Override
   public String description() {
      return "Unlock moment page light: every frame from the leaf's turn to the lit page at 854x480, steady clock and foil; stills at two sizes";
   }

   private static UnlockMomentMotion.Plan plan() {
      return UnlockMomentMotion.momentPlan(UnlockMomentMotion.data(), 1);
   }

   private static double seconds() {
      return UnlockMoment.state()[0];
   }

   private void frame() {
      UnlockMomentMotion.Page page = plan().pages().getFirst();
      CloverBookFloatRenderer.UnlockSample u = CloverBookFloatRenderer.unlockSample();
      double t = seconds();
      long now = System.nanoTime();
      if (this.recording && u != null && UnlockMoment.active() && !(t < page.turn() - 0.15) && !(t > page.lit() + 0.6) && now - this.previous >= 15000000L) {
         if (this.samples.isEmpty()) {
            this.started = now;
         }

         this.previous = now;
         String file = String.format(Locale.ROOT, "glow_%04d.png", this.samples.size());
         this.samples
            .add(
               new GrimoireUnlockGlowScenario.Sample(
                  file, t, UnlockMoment.state()[5], (now - this.started) * 1.0E-9, u.foil(), u.aura(), u.face(), u.head(), u.pen()
               )
            );
         Minecraft mc = Minecraft.getInstance();
         Screenshot.grab(this.audit.output().toFile(), file, mc.gameRenderer.mainRenderTarget(), 1, message -> mc.execute(() -> this.saved++));
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_needed", ANY, 0.0F, (mc, log) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("screens_closed", ANY, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         return mc.gui.screen() == null;
      });
      s.action("clear_unlock_moment", GAME, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.savedBooks = CloverPlayerGrimoire.of(p);
         this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
         this.savedMode = p.gameMode.getGameModeForPlayer();
         p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(this.savedMarks.books(), this.savedMarks.known(), this.savedMarks.fresh(), List.of()));
         p.removeData(CloverAttachments.PAGE_BOOKMARKS);
         CloverPages.refresh(p);
         return null;
      }));
      s.waitFor("unlock_clear", GAME, 0.2F, 40.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.command("peaceful", GAME, 0.2F, "difficulty peaceful");
      s.command("clear_mobs", GAME, 0.2F, "kill @e[type=!minecraft:player]");
      s.command("noon", GAME, 0.1F, "time set noon");
      s.command("clear_sky", GAME, 0.1F, "weather clear");
      s.command("ground", GAME, 0.2F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      s.action("stage", GAME, 0.8F, (mc, log) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.resetFallDistance();
            p.setHealth(p.getMaxHealth());
            List<String> path = GrimoirePathRules.paths().get("mimosa");
            this.move = path.get(1);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("mimosa")));
            p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(Set.of("mimosa"), Set.copyOf(path), List.of(), List.of()));
            CloverPages.refresh(p);
            return null;
         });
      });
      s.waitFor("book_equipped", GAME, 0.2F, 5.0F, mc -> {
         CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(mc.player);
         return book != null && book.id().equals("mimosa") && UnlockMomentQueue.queue().isEmpty();
      });
      this.pass(s, 854, 480, true);
      this.pass(s, 1920, 1080, false);
      s.action("restore", GAME, 0.3F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
         p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);
         p.removeData(CloverAttachments.PAGE_BOOKMARKS);
         p.setGameMode(this.savedMode);
         CloverPages.refresh(p);
         return null;
      }));
      s.done(ANY, 1.0F);
   }

   private void pass(ClientAudit.Script s, int w, int h, boolean record) {
      String tag = w + "x" + h;
      UnlockMomentMotion.Plan plan = plan();
      UnlockMomentMotion.Page page = plan.pages().getFirst();
      s.action(tag + "_window", GAME, 0.3F, (mc, log) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h));
      s.waitFor(tag + "_window_on", GAME, 0.2F, 5.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
      s.action(tag + "_earn_page", GAME, 0.5F, (mc, log) -> {
         if (record) {
            this.samples.clear();
            this.saved = 0;
            this.recording = true;
            NeoForge.EVENT_BUS.addListener(Post.class, this.listener);
         }

         HageQa.onServer(mc, p -> {
            UnlockMarks m = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(m.books(), m.known(), m.fresh(), List.of(this.move)));
            CloverPages.refresh(p);
            return null;
         });
      });
      s.waitFor(
         tag + "_moment_opens",
         GAME,
         0.0F,
         15.0F,
         mc -> UnlockMoment.active() && UnlockMoment.state()[6] == 0.0 && UnlockMoment.moves().equals(List.of(this.move))
      );
      s.waitFor(tag + "_rising", GAME, 0.0F, 3.0F, mc -> seconds() >= 0.3);
      s.capture(tag + "_third_rise", GAME, 0.0F);
      s.waitFor(tag + "_leaf_up", GAME, 0.0F, 4.0F, mc -> seconds() >= page.turn() + 0.26);
      s.capture(tag + "_first_leaf", GAME, 0.0F);
      s.waitFor(tag + "_pen_down", GAME, 0.0F, 4.0F, mc -> seconds() >= page.write() + 0.9);
      s.capture(tag + "_first_writing", GAME, 0.0F);
      s.waitFor(tag + "_page_lit", GAME, 0.0F, 5.0F, mc -> seconds() >= page.lit() + 0.7);
      s.capture(tag + "_first_lit", GAME, 0.0F);
      if (record) {
         s.waitFor(tag + "_frames_saved", GAME, 0.0F, 30.0F, mc -> {
            this.recording = false;
            return this.saved == this.samples.size();
         });
         s.action(tag + "_light_numbers", GAME, 0.0F, (mc, log) -> {
            NeoForge.EVENT_BUS.unregister(this.listener);
            this.numbers(log, tag);
         });
      }

      s.waitFor(tag + "_continue_shown", GAME, 0.0F, 5.0F, mc -> UnlockMoment.state()[4] == 1.0);
      s.action(tag + "_continue", GAME, 0.1F, (mc, log) -> ClientAudit.Script.tapKey(mc, 257));
      s.waitFor(tag + "_going_back", GAME, 0.0F, 5.0F, mc -> !UnlockMoment.active() || seconds() >= plan.closing().zoomOut() + 0.26);
      s.capture(tag + "_third_return", GAME, 0.0F);
      s.waitFor(
         tag + "_moment_over",
         GAME,
         0.0F,
         8.0F,
         mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty() && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK
      );
   }

   private void numbers(ClientAudit.Script log, String tag) throws Exception {
      UnlockMomentMotion.Page page = plan().pages().getFirst();
      int n = this.samples.size();
      if (n < 60) {
         HageQa.result(log, tag + "_frames", false, n + " frames");
      } else {
         double drawnOff = 0.0;
         double serverOff = 0.0;
         double rate = 0.0;
         int back = 0;
         int ramp = 0;
         int held = 0;
         int early = 0;
         int earlyWrong = 0;

         for (int i = 1; i < n; i++) {
            GrimoireUnlockGlowScenario.Sample a = this.samples.get(i - 1);
            GrimoireUnlockGlowScenario.Sample b = this.samples.get(i);
            double wall = b.wall() - a.wall();
            drawnOff = Math.max(drawnOff, Math.abs(b.t() - a.t() - wall));
            serverOff = Math.max(serverOff, Math.abs(b.server() - a.server() - wall));
            if (b.t() <= a.t()) {
               back++;
            }

            rate = Math.max(rate, Math.abs(b.foil() - a.foil()) / Math.max(wall, 1.0E-4));
            if (b.t() > page.written() + 0.05 && b.t() < page.lit() - 0.05) {
               ramp++;
               if (b.foil() == a.foil()) {
                  held++;
               }
            }

            if (b.t() > page.turn() && b.t() < page.turn() + 0.03) {
               early++;
               if (b.face() != 0 || b.head() != 255) {
                  earlyWrong++;
               }
            }
         }

         GrimoireUnlockGlowScenario.Sample first = this.samples.getFirst();
         GrimoireUnlockGlowScenario.Sample last = this.samples.getLast();
         UnlockMomentMotion.Data D = UnlockMomentMotion.data();
         float resting = (float)(0.97 * D.layer() * D.aura());
         float full = (float)(0.97 * D.layer());
         HageQa.result(
            log,
            tag + "_frames",
            true,
            String.format(Locale.ROOT, "%d frames over %.2f s (%.1f fps), t %.2f to %.2f", n, last.wall(), (n - 1) / last.wall(), first.t(), last.t())
         );
         HageQa.result(
            log,
            tag + "_drawn_clock_follows_the_frame",
            drawnOff < Math.max(0.015, 0.4 * serverOff) && back == 0,
            String.format(
               Locale.ROOT,
               "largest step off the frame's own time: drawn %.1f ms, the server clock's reading %.1f ms; %d frames not forward",
               drawnOff * 1000.0,
               serverOff * 1000.0,
               back
            )
         );
         HageQa.result(
            log,
            tag + "_foil_light_never_steps",
            rate < 2.6 && ramp >= 12 && held <= ramp * 0.2,
            String.format(Locale.ROOT, "fastest change %.2f per second; on the lit ramp %d of %d frames held still", rate, held, ramp)
         );
         HageQa.result(
            log,
            tag + "_page_under_the_books_light",
            Math.abs(first.foil() - resting) < 0.01 && Math.abs(last.foil() - full) < 0.01 && this.samples.stream().allMatch(x -> x.foil() >= resting - 0.01),
            String.format(Locale.ROOT, "foil %.3f at the turn (aura %.3f), %.3f lit (%.3f)", first.foil(), resting, last.foil(), full)
         );
         HageQa.result(
            log,
            tag + "_page_keeps_its_face_until_the_leaf_is_up",
            earlyWrong == 0,
            earlyWrong + " of " + early + " frames in the turn's first 30 ms changed face"
         );
         Files.writeString(
            this.audit.output().resolve("screenshots").resolve("glow-frames.json"),
            new GsonBuilder()
               .setPrettyPrinting()
               .create()
               .toJson(
                  Map.of(
                     "book",
                     "mimosa",
                     "size",
                     tag,
                     "ramp",
                     List.<Double>of(page.written(), page.lit()),
                     "turn",
                     List.<Double>of(page.turn(), page.landed()),
                     "frames",
                     this.samples
                  )
               )
         );
      }
   }

   private record Sample(String file, double t, double server, double wall, float foil, float aura, int face, int head, boolean pen) {
   }
}
