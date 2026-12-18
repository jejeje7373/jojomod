package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.world.KilnSmoke;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class KilnSmokeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private boolean hidden;
   private CameraType camera;
   private int fov;
   private int distance;

   @Override
   public String description() {
      return "Cinder Kiln smoke at the chimney lips and along the Hage south lane";
   }

   @Override
   public long timeoutSeconds() {
      return 400L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world_ready", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.player != null && mc.gui.screen() == null && mc.player.tickCount >= 20);
      script.action("prepare_kiln", GAME, 0.0F, (mc, audit) -> {
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.distance = (Integer)mc.options.renderDistance().get();
         this.hidden = mc.gui.hud.isHidden();
         mc.options.renderDistance().set(20);
         mc.options.broadcastOptions();
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }

         ClientAudit.Script.runCommand(mc, "weather clear");
      });
      KikkaCityScenario.visit(script, "kiln", new Vec3(149.0, 124.0, 226.0), new Vec3(169.0, 128.0, 264.0), 52, 5);
      script.action("noon", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.personalHour(mc, 12);
      });
      check(script, "near", 80);
      script.capture("kiln_near", GAME, 1.0F);
      script.capture("kiln_near_later", GAME, 3.0F);
      KikkaCityScenario.visit(script, "lip", new Vec3(159.0, 124.4, 256.5), new Vec3(161.1, 127.2, 264.5), 49, 5);
      check(script, "lip", 80);
      script.capture("kiln_lip", GAME, 1.0F);
      KikkaCityScenario.visit(script, "lane", new Vec3(68.5, 75.62, 93.0), new Vec3(169.0, 117.0, 264.0), 44, 5);
      script.waitFor(
         "both_stacks_loaded",
         GAME,
         0.0F,
         90.0F,
         mc -> mc.level != null && mc.level.getChunkSource().hasChunk(10, 16) && mc.level.getChunkSource().hasChunk(11, 16)
      );
      check(script, "lane", 40);
      script.capture("kiln_hage", GAME, 2.0F);
      script.action("leave_hage", GAME, 3.0F, (mc, audit) -> {
         mc.options.setCameraType(this.camera);
         mc.options.fov().set(this.fov);
         mc.options.renderDistance().set(this.distance);
         mc.options.broadcastOptions();
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, player -> {
            player.setGameMode(GameType.CREATIVE);
            return player.teleportTo(player.level().getServer().overworld(), 0.5, 80.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      script.waitFor("plumes_unloaded", GAME, 0.0F, 20.0F, mc -> mc.level != null && mc.level.dimension() == Level.OVERWORLD && KilnSmoke.lastParticles() == 0);
      script.done(GAME, 1.0F);
   }

   private static void check(ClientAudit.Script script, String name, int count) {
      script.action(
         "check_" + name,
         GAME,
         0.8F,
         (mc, audit) -> HageQa.result(
            audit,
            name,
            mc.options.getCameraType().isFirstPerson() && KilnSmoke.lastStacks() == 2 && KilnSmoke.lastParticles() == count,
            "stacks="
               + KilnSmoke.lastStacks()
               + " particles="
               + KilnSmoke.lastParticles()
               + " render distance="
               + mc.options.getEffectiveRenderDistance()
               + " camera="
               + mc.options.getCameraType()
         )
      );
   }
}
