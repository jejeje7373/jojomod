package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

final class FightMotionCapture implements AutoCloseable {
   private final List<FightMotionCapture.Frame> frames = new ArrayList<>();
   private final Consumer<Post> listener = event -> this.record();
   private final ClientAudit.Script audit;
   private final long period;
   private String clip;
   private long next;
   private int firstFrame;
   private int pending;
   private boolean shoulder;
   private int matchingViewFrames;

   FightMotionCapture(ClientAudit.Script audit) {
      this(audit, 30);
   }

   FightMotionCapture(ClientAudit.Script audit, int framesPerSecond) {
      this.audit = audit;
      this.period = 1000000000L / framesPerSecond;
      NeoForge.EVENT_BUS.addListener(Post.class, this.listener);
   }

   void start(String name) {
      this.clip = name;
      this.next = 0L;
      this.firstFrame = this.frames.size();
   }

   void stop() {
      this.clip = null;
   }

   boolean flushed() {
      return this.pending == 0;
   }

   boolean hasMotionInterval() {
      return this.clip != null
         && this.frames.size() - this.firstFrame >= 24
         && this.frames.getLast().nanos() - this.frames.get(this.firstFrame).nanos() >= 1000000000L;
   }

   void expectView(boolean shoulder) {
      this.shoulder = shoulder;
      this.matchingViewFrames = 0;
   }

   boolean viewSettled() {
      return this.matchingViewFrames >= 8;
   }

   private void record() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         Vec3 pos = mc.gameRenderer.mainCamera().position();
         double distance = pos.distanceTo(mc.player.getEyePosition());
         boolean rightView = mc.options.getCameraType().isFirstPerson() != this.shoulder && (this.shoulder ? distance > 2.0 : distance < 0.25);
         this.matchingViewFrames = rightView ? this.matchingViewFrames + 1 : 0;
         long now = System.nanoTime();
         if (this.clip != null && now >= this.next && this.pending < 8) {
            this.next = Math.max(this.next + this.period, now + this.period / 2L);
            String file = String.format(Locale.ROOT, "motion_%05d.png", this.frames.size());
            this.frames
               .add(
                  new FightMotionCapture.Frame(this.clip, file, now, pos.x, pos.y, pos.z, mc.level.getGameTime(), mc.options.getCameraType().name(), distance)
               );
            this.pending++;
            Screenshot.grab(this.audit.output().toFile(), file, mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> this.pending--));
         }
      }
   }

   void save() throws IOException {
      if (this.pending == 0 && !this.frames.isEmpty()) {
         Files.writeString(this.audit.output().resolve("fight-motion.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.frames));
      } else {
         throw new IllegalStateException("Incomplete personal fight film");
      }
   }

   @Override
   public void close() {
      this.stop();
      NeoForge.EVENT_BUS.unregister(this.listener);
   }

   private record Frame(String clip, String file, long nanos, double x, double y, double z, long gameTick, String camera, double eyeDistance) {
   }
}
