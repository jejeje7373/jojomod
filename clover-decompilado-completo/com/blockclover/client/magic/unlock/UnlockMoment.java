package com.blockclover.client.magic.unlock;

import com.blockclover.BlockClover;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMomentMotion;
import com.blockclover.registry.CloverAttachments;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

public final class UnlockMoment {
   private static final String[] TURNS = new String[]{
      "grimoire/book_pages_1_1", "grimoire/book_pages_1_2", "grimoire/book_pages_2_1", "grimoire/book_pages_3_1"
   };
   private static final int[] PRESS_KEYS = new int[]{257, 335, 32, 256};
   private static final double CLOCK_SNAP = 0.3;
   private static final double CLOCK_PULL = 5.0;
   private static boolean active;
   private static String book = "";
   private static List<String> moves = List.of();
   @Nullable
   private static UnlockMomentMotion.Plan plan;
   private static boolean newBook;
   private static double t;
   private static double serverSeconds;
   @Nullable
   private static CameraType previousView;
   private static boolean resumeBattle;
   private static int acked = -1;
   private static long lastNanos;
   private static double lookYaw;
   private static double lookPitch;
   private static double arcYaw;
   private static final List<Integer> STALE = new ArrayList<>();
   private static int turns;
   @Nullable
   private static UnlockMoment.View view;
   private static int opened;
   private static boolean opening;

   private UnlockMoment() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> frame());
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
         if (active && e.getAction() == 1 && Minecraft.getInstance().gui.screen() == null) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
         if (active && Minecraft.getInstance().gui.screen() == null) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (cameraIn()) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
         if (active && !e.getName().equals(UnlockCaption.LAYER)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         reset();
         restoreView();
         resumeBattle = false;
      });
   }

   public static boolean active() {
      return active;
   }

   public static boolean cameraIn() {
      return active && plan != null && t >= UnlockMomentMotion.data().zoomDelay() && t < plan.closing().zoomOut();
   }

   @Nullable
   public static UnlockMoment.View view(String bookId) {
      return active && view != null && bookId.equals(book) ? view : null;
   }

   @Nullable
   public static UnlockMoment.View current() {
      return active ? view : null;
   }

   public static List<String> moves() {
      return moves;
   }

   public static boolean newBook() {
      return active && newBook;
   }

   public static double[] state() {
      UnlockMomentMotion.Frame f = view == null ? null : view.frame();
      return new double[]{
         t, f == null ? -1.0 : f.page(), acked + 1, opened, active && f != null && f.captionReady() ? 1.0 : 0.0, serverSeconds, active && newBook ? 1.0 : 0.0
      };
   }

   static boolean open(String bookId, List<String> queue, boolean newGrimoire) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (!active && !queue.isEmpty() && player != null) {
         CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(player);
         if (equipped != null && equipped.id().equals(bookId)) {
            PagePresentation.Clock clock = (PagePresentation.Clock)player.getData(CloverAttachments.PAGE_CLOCK);
            if (previousView == null) {
               previousView = clock.frontView() ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK;
            }

            resumeBattle = clock.battle() && !BattleMode.on();
            active = true;
            book = bookId;
            moves = List.copyOf(queue);
            newBook = newGrimoire;
            plan = UnlockMomentMotion.momentPlan(UnlockMomentMotion.data(newBook), moves.size());
            t = 0.0;
            acked = -1;
            lastNanos = 0L;
            opened++;
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            lookYaw = arcYaw = labYaw(player.getViewYRot(partial));
            lookPitch = -Math.toRadians(player.getViewXRot(partial));
            STALE.clear();

            for (int key : PRESS_KEYS) {
               if (InputConstants.isKeyDown(mc.getWindow(), key)) {
                  STALE.add(key);
               }
            }

            player.setSprinting(false);
            view = null;
            opening = true;
            frame();
            opening = false;
            BlockClover.LOGGER.info("Unlocks: the moment opens for {} {}", bookId, moves);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static double labYaw(double minecraftYawDegrees) {
      return Math.PI - Math.toRadians(minecraftYawDegrees);
   }

   static boolean hasRestore() {
      return previousView != null || resumeBattle;
   }

   static void restoreView() {
      if (previousView != null) {
         Minecraft.getInstance().options.setCameraType(previousView);
         previousView = null;
      }
   }

   static void resumeBattle(LocalPlayer player) {
      if (resumeBattle) {
         resumeBattle = false;
         BattleMode.resumeBook(player);
      }
   }

   static void reset() {
      active = false;
      view = null;
      plan = null;
      moves = List.of();
      book = "";
      STALE.clear();
   }

   private static void frame() {
      UnlockMomentMotion.Plan p = plan;
      if (active && p != null) {
         Minecraft mc = Minecraft.getInstance();
         LocalPlayer player = mc.player;
         if (player != null && mc.level != null) {
            long nanos = System.nanoTime();
            double dt = lastNanos == 0L ? 0.0 : Math.clamp((nanos - lastNanos) * 1.0E-9, 0.0, 0.1);
            lastNanos = nanos;
            UnlockMomentMotion.Data D = UnlockMomentMotion.data(newBook);
            PagePresentation.Clock clock = (PagePresentation.Clock)player.getData(CloverAttachments.PAGE_CLOCK);
            if (clock.book().equals(book) && clock.moves().equals(moves)) {
               float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
               double before = t;
               serverSeconds = Math.min(p.end(), (clock.age(mc.level.getGameTime()) + partial) / 20.0);
               boolean jumped = opening || dt == 0.0 || Math.abs(serverSeconds - t) > 0.3;
               if (jumped) {
                  t = serverSeconds;
               } else {
                  double next = t + dt;
                  t = Math.max(t, Math.min(p.end(), next + (serverSeconds - next) * (1.0 - Math.exp(-5.0 * dt))));
               }

               for (int i = 0; i < p.pages().size(); i++) {
                  UnlockMomentMotion.Page page = p.pages().get(i);
                  if (before <= page.turn() && t > page.turn() && t - page.turn() < 0.2) {
                     mc.getSoundManager()
                        .play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(BlockClover.id(TURNS[turns++ % TURNS.length])), 1.0F, 0.58F));
                  }

                  if (!jumped && before < page.write() && t >= page.write()) {
                     StatSheetSounds.play("written");
                  }

                  if (t >= page.hold()) {
                     acked = i;
                  }
               }

               double k = 1.0 - Math.exp(-D.lookOmega() * dt);
               double yaw = labYaw(player.getViewYRot(partial));
               double pitch = -Math.toRadians(player.getViewXRot(partial));
               lookYaw = lookYaw + Math.toRadians(Mth.wrapDegrees(Math.toDegrees(yaw - lookYaw))) * k;
               lookPitch = lookPitch + (pitch - lookPitch) * k;
               double seconds = t;
               Matrix4f read = new Matrix4f()
                  .set(floats(UnlockMomentMotion.readMatrix(D, new double[3], lookYaw, lookPitch, UnlockMomentMotion.bobAt(D, seconds))));
               double[] a = D.arc();
               double c = Math.cos(arcYaw);
               double s = Math.sin(arcYaw);
               float[] leaves = new float[p.pages().size()];

               for (int i = 0; i < leaves.length; i++) {
                  leaves[i] = (float)UnlockMomentMotion.leafYaw(D, p, i + 1, t);
               }

               view = new UnlockMoment.View(
                  book,
                  UnlockMomentMotion.momentAt(D, p, t),
                  player.getEyePosition(partial),
                  new Vector3d(read.m30(), read.m31(), read.m32()),
                  read.getUnnormalizedRotation(new Quaternionf()).normalize(),
                  (float)D.readScale(),
                  new Vector3d(a[0] * c + a[2] * s, a[1], -a[0] * s + a[2] * c),
                  leaves,
                  D.elements().get(book),
                  seconds
               );
            } else {
               reset();
            }
         } else {
            reset();
         }
      }
   }

   private static float[] floats(double[] m) {
      float[] out = new float[m.length];

      for (int i = 0; i < m.length; i++) {
         out[i] = (float)m[i];
      }

      return out;
   }

   private static void advance() {
      UnlockMomentMotion.Plan p = plan;
      if (active && view != null && p != null) {
         UnlockMomentMotion.Frame f = view.frame();
         if (newBook ? !Double.isNaN(UnlockMomentMotion.continueAt(UnlockMomentMotion.data(true), p, t)) : f.captionReady()) {
            UnlockMomentQueue.advance(moves.get(newBook ? Math.max(0, f.page()) : f.captionPage()));
         }
      }
   }

   public static boolean key(int action, KeyEvent key) {
      if (active && Minecraft.getInstance().gui.screen() == null) {
         int code = key.key();
         if (action == 0) {
            STALE.remove(Integer.valueOf(code));
            return false;
         } else if (code == 291) {
            return false;
         } else {
            if (UnlockMomentRules.keyCounts(code, action == 2, STALE) && (code == 257 || code == 335 || code == 32)) {
               advance();
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public record View(
      String book,
      UnlockMomentMotion.Frame frame,
      Vec3 eye,
      Vector3d read,
      Quaternionf readRotation,
      float readScale,
      Vector3d arc,
      float[] leaves,
      @Nullable String element,
      double seconds
   ) {
   }
}
