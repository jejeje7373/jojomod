package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverItems;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

public final class MoveVfxVisibleScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String MODE = "yuno_spirit_dive";
   private static final String WIND = "yuno_wind_blades_shower";
   private static final int HELD_TICK = 70;
   private static final int WIND_AGE = 27;
   private static final int SETTLE = 14;
   private static final int THRESHOLD = 14;
   private static final double MIN_SHARE = 0.002;
   private static final double OVER_NOISE = 3.0;
   private final AtomicInteger written = new AtomicInteger();
   private long castStart = -1L;

   @Override
   public String description() {
      return "Spirit Dive (F5 and first person) and Wind Blades in flight draw pixels: shots with and without the move VFX";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      CloverGrimoireItem yuno = CloverItems.GRIMOIRES
         .stream()
         .map(i -> (CloverGrimoireItem)i.get())
         .filter(i -> "yuno".equals(i.book().id()))
         .findFirst()
         .orElseThrow();
      s.command("noon", GAME, 1.0F, "time set noon");
      s.command("clear_mobs", GAME, 0.2F, "kill @e[type=!minecraft:player]");
      s.action("setup", GAME, 1.0F, (mc, x) -> HageQa.onServer(mc, player -> {
         player.setGameMode(GameType.CREATIVE);
         player.getAbilities().flying = false;
         player.onUpdateAbilities();
         player.getInventory().clearContent();
         player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(yuno));
         player.setXRot(0.0F);
         return null;
      }));
      s.waitFor("book_held", GAME, 0.5F, 5.0F, mc -> mc.player.getMainHandItem().is(yuno));
      s.action("dive_camera", GAME, 0.3F, (mc, x) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      s.action("dive_on", GAME, 0.5F, (mc, x) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      s.waitFor("dive_held", GAME, 0.0F, 8.0F, mc -> {
         ClientModes.Mode m = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
         return m != null && "yuno_spirit_dive".equals(m.state().moveId()) && m.s(mc.level.getGameTime()) >= 70.0;
      });
      freeze(s, "dive", true);
      this.shots(s, "dive_f5");
      s.action("dive_first_camera", GAME, 0.0F, (mc, x) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      this.shots(s, "dive_first");
      freeze(s, "dive", false);
      s.action("dive_off", GAME, 0.3F, (mc, x) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      s.waitFor("dive_gone", GAME, 0.0F, 8.0F, mc -> ClientModes.get(mc.player.getId(), mc.level.getGameTime()) == null);
      s.waitFor("dive_cooldown", GAME, 0.0F, 8.0F, mc -> !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      s.action("wind_camera", GAME, 0.3F, (mc, x) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      s.action("wind_cast", GAME, 0.3F, (mc, x) -> {
         this.castStart = -1L;
         HageQa.castPage(mc, "yuno_wind_blades_shower");
      });
      s.waitFor("wind_in_flight", GAME, 0.0F, 6.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && "yuno_wind_blades_shower".equals(cast.moveId())) {
            this.castStart = cast.startTick();
         }

         return this.castStart >= 0L && mc.level.getGameTime() - this.castStart >= 27L;
      });
      freeze(s, "wind", true);
      this.shots(s, "wind_f5");
      freeze(s, "wind", false);
      s.waitFor("wind_over", GAME, 0.0F, 12.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      s.action("cleanup", GAME, 0.5F, (mc, x) -> {
         CloverMoveVfxRenderer.qaHide(false);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, player -> {
            player.getInventory().clearContent();
            return null;
         });
      });
      s.done(GAME, 1.0F);
   }

   private static void freeze(ClientAudit.Script s, String name, boolean frozen) {
      s.action(name + (frozen ? "_freeze" : "_thaw"), GAME, 0.0F, (mc, x) -> HageQa.onServer(mc, p -> {
         p.level().getServer().tickRateManager().setFrozen(frozen);
         return null;
      }));
   }

   private void shots(ClientAudit.Script s, String view) {
      int[] ticks = new int[]{0};
      s.action(
         view + "_quads",
         GAME,
         0.0F,
         (mc, x) -> x.log(
            String.format(
               Locale.ROOT,
               "%s: %d quads, pack %s, %s",
               view,
               CloverMoveVfxRenderer.lastQuads(),
               CloverMoveVfxRenderer.packInUse(),
               CloverMoveVfxRenderer.handStats()
            )
         )
      );

      for (String shot : new String[]{"with", "again", "without"}) {
         if ("without".equals(shot)) {
            s.action(view + "_hide", GAME, 0.0F, (mc, x) -> CloverMoveVfxRenderer.qaHide(true));
         }

         s.waitFor(view + "_settle_" + shot, GAME, 0.0F, 5.0F, mc -> ++ticks[0] % 14 == 0);
         s.action(
            view + "_" + shot,
            GAME,
            0.0F,
            (mc, x) -> {
               this.written.set(0);
               Screenshot.grab(
                  x.output().toFile(), "vfx_" + view + "_" + shot + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> this.written.incrementAndGet()
               );
            }
         );
         s.waitFor(view + "_written_" + shot, GAME, 0.0F, 5.0F, mc -> this.written.get() > 0);
      }

      s.action(view + "_show", GAME, 0.0F, (mc, x) -> {
         CloverMoveVfxRenderer.qaHide(false);
         x.log(view + ": " + CloverMoveVfxRenderer.handStats());
         compare(x, view);
      });
   }

   private static void compare(ClientAudit.Script s, String view) {
      try {
         Path folder = s.output().resolve("screenshots");
         BufferedImage with = ImageIO.read(folder.resolve("vfx_" + view + "_with.png").toFile());
         BufferedImage again = ImageIO.read(folder.resolve("vfx_" + view + "_again.png").toFile());
         BufferedImage without = ImageIO.read(folder.resolve("vfx_" + view + "_without.png").toFile());
         double all = (double)with.getWidth() * with.getHeight();
         double noise = changed(with, again) / all;
         double signal = changed(again, without) / all;
         HageQa.result(
            s,
            "vfx_visible " + view,
            signal >= 0.002 && signal >= 3.0 * noise,
            String.format(Locale.ROOT, "hidden changes %.4f of the frame, noise %.4f", signal, noise)
         );
      } catch (Exception var12) {
         s.fail(view + " not compared: " + var12);
      }
   }

   private static int changed(BufferedImage a, BufferedImage b) {
      int n = 0;

      for (int y = 0; y < Math.min(a.getHeight(), b.getHeight()); y++) {
         for (int x = 0; x < Math.min(a.getWidth(), b.getWidth()); x++) {
            int p = a.getRGB(x, y);
            int q = b.getRGB(x, y);
            int d = Math.max(
               Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF)), Math.max(Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF)), Math.abs((p & 0xFF) - (q & 0xFF)))
            );
            n += d > 14 ? 1 : 0;
         }
      }

      return n;
   }
}
