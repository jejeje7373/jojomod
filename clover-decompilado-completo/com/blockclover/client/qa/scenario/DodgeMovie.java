package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

final class DodgeMovie {
   private final List<DodgeMovie.Frame> frames = new ArrayList<>();
   private final Consumer<Post> listener = e -> this.frame();
   private final ClientAudit.Script audit;
   private final Path wave;
   private String segment;
   private long previous;
   private int written;

   DodgeMovie(ClientAudit.Script audit) {
      this.audit = audit;
      String file = System.getenv("CLOVER_DODGE_MIX");
      this.wave = file == null ? null : Path.of(file);
      if (this.wave != null) {
         NeoForge.EVENT_BUS.addListener(Post.class, this.listener);
      }
   }

   void segment(String name) {
      this.segment = name;
   }

   boolean flushed() {
      return this.written == this.frames.size();
   }

   private void frame() {
      long now = System.nanoTime();
      if (this.segment != null && now - this.previous >= 40000000L) {
         this.previous = now;

         try {
            long bytes = Files.size(this.wave);
            String file = String.format(Locale.ROOT, "dodge_frame_%04d.png", this.frames.size());
            this.frames.add(new DodgeMovie.Frame(this.segment, file, bytes, now));
            Minecraft mc = Minecraft.getInstance();
            Screenshot.grab(this.audit.output().toFile(), file, mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> this.written++));
         } catch (IOException var7) {
            this.audit.fail("OpenAL game recording: " + var7);
            this.segment = null;
         }
      }
   }

   void finish() throws IOException {
      if (this.wave != null) {
         NeoForge.EVENT_BUS.unregister(this.listener);
         if (this.frames.isEmpty() || !this.flushed()) {
            this.audit.fail("Incomplete game framebuffer capture");
         }

         Files.writeString(this.audit.output().resolve("dodge-movie-frames.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.frames));
      }
   }

   private record Frame(String segment, String file, long waveBytes, long nanos) {
   }
}
