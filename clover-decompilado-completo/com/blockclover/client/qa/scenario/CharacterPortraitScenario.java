package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import java.util.List;
import net.minecraft.client.CameraType;

public final class CharacterPortraitScenario implements ClientQaScenario {
   private CharacterRenderMode previousMode = CharacterRenderMode.DEFAULT;
   private CameraType previousCamera = CameraType.FIRST_PERSON;
   private int previousFov;
   private long drawsBefore;
   private int failuresBefore;

   @Override
   public String description() {
      return "Select and render seven Studio portraits on CloverQaFlat, then restore the default look";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.command("daylight", game, 0.1F, "time set noon");
      script.command("clear_sky", game, 0.2F, "weather clear");
      script.action("portrait_camera", game, 0.3F, (mc, s) -> {
         this.previousMode = CharacterRenderMode.get();
         this.previousCamera = mc.options.getCameraType();
         this.previousFov = (Integer)mc.options.fov().get();
         this.failuresBefore = CharacterRenderer.stats().failures();
         CharacterRenderMode.set(CharacterRenderMode.FULL);
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         mc.options.fov().set(38);
      });

      for (String name : List.of("orsi", "lily", "hage_field_blue", "hage_field_russet", "hage_field_sage", "drouot", "revchi")) {
         CloverAppearance look = AppearanceCatalog.get().portraits().get(name);
         script.command("select_" + name, game, 0.4F, "clover appearance preset " + name + " @p");
         script.waitFor("sync_" + name, game, 0.1F, 10.0F, mc -> look.equals(ClientAppearances.effective(mc.player.getUUID())));
         script.waitFor("ready_" + name, game, 0.1F, 12.0F, mc -> CharacterRenderer.isReady(look));
         script.action("begin_draw_" + name, game, 0.1F, (mc, s) -> this.drawsBefore = CharacterRenderer.stats().bodySubmits());
         script.waitFor(
            "draw_" + name,
            game,
            0.2F,
            8.0F,
            mc -> CharacterRenderer.stats().bodySubmits() > this.drawsBefore && CharacterRenderer.drawnTier(mc.player.getId()) == 0
         );
         script.capture("portrait_" + name, game, 0.15F);
      }

      script.command("restore_default", game, 0.3F, "clover appearance reset @p");
      script.waitFor("synced_default", game, 0.2F, 10.0F, mc -> ClientAppearances.defaults().equals(ClientAppearances.effective(mc.player.getUUID())));
      script.check("no_render_failures", game, 0.2F, mc -> CharacterRenderer.stats().failures() == this.failuresBefore);
      script.action("restore_camera", game, 0.3F, (mc, s) -> {
         CharacterRenderMode.set(this.previousMode);
         mc.options.fov().set(this.previousFov);
         mc.options.setCameraType(this.previousCamera);
      });
      script.done(game, 0.5F);
   }
}
