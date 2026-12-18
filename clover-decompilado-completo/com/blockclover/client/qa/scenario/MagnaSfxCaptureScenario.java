package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.network.CastStartPayload;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class MagnaSfxCaptureScenario implements ClientQaScenario {
   private ClientAudit.Script audit;
   private final Consumer<PlaySoundSourceEvent> heard = event -> {
      Minecraft mc = Minecraft.getInstance();
      if (this.audit != null && mc.level != null && mc.player != null) {
         SoundInstance voice = event.getSound();
         long tick = mc.level.getGameTime();
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), tick);
         this.audit
            .log(
               "SFX_EVENT {\"ms\":"
                  + System.nanoTime() / 1000000L
                  + ",\"tick\":"
                  + tick
                  + ",\"id\":\""
                  + voice.getIdentifier()
                  + "\",\"src\":\""
                  + voice.getSource().name()
                  + "\",\"cast\":\""
                  + (cast == null ? "" : cast.moveId())
                  + "\",\"castStart\":"
                  + (cast == null ? -1L : cast.startTick())
                  + "}"
            );
      }
   };

   @Override
   public String description() {
      return "Magna's five cast masters recorded in game with every started sound logged";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("capture_audio", ClientAudit.AnyScreen.class, 0.0F, (mc, a) -> {
         this.audit = a;
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0);
         mc.options.getSoundSourceOptionInstance(SoundSource.PLAYERS).set(1.0);
         a.log("SFX_CLOCK {\"ms\":" + System.nanoTime() / 1000000L + "}");
         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.heard);
      });
      new MagnaGrimoireScenario().build(s);
   }
}
