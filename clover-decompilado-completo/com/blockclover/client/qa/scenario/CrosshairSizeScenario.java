package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class CrosshairSizeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int[] SCALES = new int[]{2, 3};
   private static final int[] SIZES = new int[]{50, 75, 100, 125, 150, 175, 200};
   private static final BlockPos FEET = new BlockPos(420, -60, 420);
   private int oldScale;
   private int oldSize;

   @Override
   public String description() {
      return "Crosshair size: 3 sizes x 2 GUI scales, whole texels, the server aim point unchanged";
   }

   @Override
   public void build(ClientAudit.Script script) {
      int[] clear = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      script.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 420.5 -60 420.5 0 10");
      script.waitFor("in_flat_world", GAME, 0.6F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.getX() > 410.0);
      script.action("stage", GAME, 0.2F, (mc, s) -> {
         this.oldScale = (Integer)mc.options.guiScale().get();
         this.oldSize = CloverClientConfig.crosshairSize();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);

            for (BlockPos pos : BlockPos.betweenClosed(FEET.offset(-3, 0, 3), FEET.offset(3, 4, 10))) {
               p.level().setBlockAndUpdate(pos, pos.getZ() == FEET.getZ() + 9 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }

            return p.teleportTo(p.level(), FEET.getX() + 0.5, FEET.getY(), FEET.getZ() + 0.5, Set.of(), 0.0F, 10.0F, true);
         });
      });

      for (int scale : SCALES) {
         for (int size : SIZES) {
            String name = "crosshair_" + scale + "_" + size;
            script.action(name + "_set", GAME, 0.6F, (mc, s) -> {
               mc.options.guiScale().set(scale);
               mc.resizeGui();
               CloverClientConfig.saveCrosshair(size);
            });
            script.capture(name, GAME, 1.4F);
            script.action(
               name + "_check",
               GAME,
               1.5F,
               (mc, s) -> {
                  Vec3 crosshair = CloverShoulderAim.target(mc.player, 1.0F);
                  Vec3 server = HageQa.onServer(mc, CloverAimServer::aimPoint);
                  int width = CloverCameraMath.crosshairPixels(mc.getWindow().getGuiScale(), CloverClientConfig.crosshairSize());
                  boolean same = crosshair != null && server != null && server.distanceTo(crosshair) < 0.1;
                  int smaller = size == SIZES[0] ? 0 : CloverCameraMath.crosshairPixels(scale, size - 25);
                  HageQa.result(
                     s,
                     name,
                     same && CloverClientConfig.crosshairSize() == size && width == CloverCameraMath.crosshairPixels(scale, size) && width > smaller,
                     String.format(
                        Locale.ROOT,
                        "GUI scale %d, %d%%: %d px wide (the step below: %d); crosshair %s, server aim %s",
                        mc.getWindow().getGuiScale(),
                        size,
                        width,
                        smaller,
                        crosshair,
                        server
                     )
                  );
               }
            );
         }
      }

      script.action("restore", GAME, 0.2F, (mc, s) -> {
         CloverClientConfig.saveCrosshair(this.oldSize);
         mc.options.guiScale().set(this.oldScale);
         mc.resizeGui();
      });
      script.done(GAME, 0.6F);
   }
}
