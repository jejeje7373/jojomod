package com.blockclover.client.ceremony;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.network.CeremonyStatePayload;
import com.blockclover.worldgen.HageWorld;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class ClientCeremony {
   private static final Identifier LAYER = BlockClover.id("tower_ceremony");
   @Nullable
   private static CeremonyStatePayload progress;
   @Nullable
   private static CeremonyDirector director;
   @Nullable
   private static CeremonyDirector.Frame frame;
   private static long canceled = Long.MIN_VALUE;
   private static boolean insideMark;
   private static boolean heldUse;
   private static long departureTick = -1L;

   private ClientCeremony() {
   }

   public static void register(IEventBus bus) {
      SceneMenus.register();
      bus.addListener(ClientCeremony::handlers);
      bus.addListener(ClientCeremony::layers);
      IEventBus events = NeoForge.EVENT_BUS;
      events.addListener(ClientCeremony::tick);
      events.addListener(EventPriority.HIGHEST, ClientCeremony::use);
      events.addListener(EventPriority.HIGHEST, event -> {
         if (storyActive() && event.getAction() == 1 && Minecraft.getInstance().gui.screen() == null) {
            event.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, event -> {
         if (storyActive() && Minecraft.getInstance().gui.screen() == null) {
            event.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, ClientCeremony::hand);
      events.addListener(EventPriority.HIGHEST, ClientCeremony::player);
      events.addListener(ClientCeremony::fov);
      events.addListener(EventPriority.LOW, ClientCeremony::music);
      events.addListener(ClientCeremony::hideHud);
      events.addListener(ClientCeremony::logout);
      events.addListener(ClientCeremony::unload);
   }

   private static void handlers(RegisterClientPayloadHandlersEvent event) {
      event.register(CeremonyStatePayload.TYPE, (p, ctx) -> receive(p));
   }

   private static void layers(RegisterGuiLayersEvent event) {
      event.registerAboveAll(LAYER, CeremonyHud::draw);
   }

   private static void receive(CeremonyStatePayload p) {
      CeremonyStatePayload old = progress;
      if (!p.departed()) {
         departureTick = -1L;
      } else if (old != null
         && old.received()
         && !old.departed()
         && hage()
         && Minecraft.getInstance().player.position().distanceToSqr(CeremonySite.MARK) < 2304.0) {
         departureTick = clockTick();
      }

      if (old == null || old.startTick() != p.startTick() || old.leaf() != p.leaf()) {
         resetTake();
         if (p.startTick() >= 0L) {
            CeremonyAudio.start();
         }
      } else if (!p.feet().equals(old.feet()) || p.yaw() != old.yaw()) {
         director = null;
      }

      boolean changedStory = old == null || old.preview() != p.preview();
      if (changedStory) {
         insideMark = p.spoken() && atMark(1.35);
      }

      progress = p;
   }

   @Nullable
   public static CeremonyStatePayload state() {
      return progress;
   }

   public static int guideShown() {
      return CeremonyHud.shown;
   }

   private static boolean hage() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null && mc.level.dimension() == HageWorld.LEVEL && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator();
   }

   private static long clockTick() {
      ClientLevel level = Minecraft.getInstance().level;
      return level == null ? 0L : level.getGameTime();
   }

   public static boolean scheduled() {
      return progress != null && progress.leaf() >= 3 && progress.leaf() <= 5 && progress.startTick() >= 0L && progress.startTick() != canceled && hage();
   }

   public static boolean active() {
      if (!scheduled()) {
         return false;
      } else {
         long elapsed = clockTick() - progress.startTick();
         return elapsed >= 0L && elapsed < CeremonyDirector.duration(leaf()) * 20.0;
      }
   }

   public static boolean storyActive() {
      return active() && !progress.preview();
   }

   public static boolean inHall() {
      return hage() && CeremonySite.inHall(Minecraft.getInstance().player.position());
   }

   public static boolean completed() {
      return progress != null && progress.received();
   }

   public static float cohortOpacity(float partial) {
      if (progress == null) {
         return 0.0F;
      } else if (!progress.departed()) {
         return 1.0F;
      } else {
         return departureTick < 0L ? 0.0F : Math.clamp(1.0F - ((float)(clockTick() - departureTick) + partial) / 16.0F, 0.0F, 1.0F);
      }
   }

   public static boolean conversing() {
      return hage() && progress != null && progress.talkTick() >= 0L && clockTick() - progress.talkTick() < CeremonySite.CANDIDATE_TICKS && !active();
   }

   public static int focusedCaptionTop() {
      return CeremonyHud.focusedCaptionTop;
   }

   public static int chatObjectiveBottom(int chatRight) {
      return chatRight > CeremonyHud.objectiveLeft ? CeremonyHud.objectiveBottom : 0;
   }

   public static double anticipation(float partial) {
      return scheduled() && !active()
         ? Math.clamp(1.0F + ((float)clockTick() + partial - (float)progress.startTick()) / CeremonySite.ANTICIPATION_TICKS, 0.0F, 1.0F)
         : 0.0;
   }

   public static int leaf() {
      return progress != null && progress.leaf() >= 3 && progress.leaf() <= 5 ? progress.leaf() : 3;
   }

   public static String book() {
      return progress == null ? "" : progress.book();
   }

   public static double seconds(float partial) {
      return scheduled() ? Math.clamp(((float)(clockTick() - progress.startTick()) + partial) / 20.0, 0.0, CeremonyDirector.duration(leaf())) : 0.0;
   }

   public static Vec3 localPlayerFeet() {
      Minecraft mc = Minecraft.getInstance();
      return CeremonySite.toLocal(active() ? progress.feet() : (mc.player == null ? CeremonySite.MARK : mc.player.position()));
   }

   public static double localPlayerYaw() {
      LocalPlayer player = Minecraft.getInstance().player;
      return CeremonySite.localYaw(active() ? progress.yaw() : (player == null ? 0.0F : player.getYRot()));
   }

   public static String shot() {
      return active() && frame != null ? frame.shot() : "";
   }

   @Nullable
   public static CeremonyDirector.Frame currentFrame() {
      return frame;
   }

   public static boolean showPlayer() {
      return active() && frame != null && frame.showPlayer();
   }

   public static boolean musicPlaying() {
      return CeremonyAudio.musicPlaying();
   }

   public static List<String> playedCues() {
      return CeremonyAudio.played();
   }

   public static float musicGain() {
      return CeremonyAudio.musicGain();
   }

   public static float roomGain() {
      return CeremonyAudio.roomGain();
   }

   @Nullable
   public static CeremonyDirector.Frame camera(Camera vanilla, float partial) {
      if (active() && vanilla.entity() == Minecraft.getInstance().player) {
         if (director == null) {
            Vec3 eye = CeremonySite.toLocal(vanilla.position());
            Vector3fc v = vanilla.forwardVector();
            Vec3 at = eye.add(CeremonySite.localDirection(new Vec3(v.x(), v.y(), v.z())));
            double fov = vanilla.getFov() > 1.0F ? vanilla.getFov() : ((Integer)Minecraft.getInstance().options.fov().get()).intValue();
            director = new CeremonyDirector(localPlayerFeet(), localPlayerYaw(), new CeremonyDirector.View(eye, at, fov, vanilla.isDetached()), leaf());
         }

         frame = director.sample(seconds(partial));
         return frame;
      } else {
         frame = null;
         return null;
      }
   }

   private static void fov(ComputeFov e) {
      if (frame != null && active()) {
         e.setFOV((float)frame.fov());
      }
   }

   private static void music(SelectMusicEvent e) {
      if (progress != null && (active() || inHall() && !completed())) {
         e.overrideMusic(null);
      }
   }

   private static void hideHud(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre e) {
      if (active() && !e.getName().equals(LAYER)) {
         e.setCanceled(true);
      }
   }

   private static void hand(RenderHandEvent e) {
      if (active()) {
         e.setCanceled(true);
      }
   }

   private static void player(Pre<?> e) {
      LocalPlayer viewer = Minecraft.getInstance().player;
      if (viewer != null && viewer.getId() == ((AvatarRenderState)e.getRenderState()).id && active()) {
         e.setCanceled(true);
      }
   }

   private static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) {
      Minecraft mc = Minecraft.getInstance();
      if (hage() && progress != null) {
         if (!mc.options.keyUse.isDown()) {
            heldUse = false;
         }

         boolean mark = atMark(1.15);
         if (!insideMark && mark && progress.spoken() && !progress.received() && progress.startTick() < 0L && mc.gui.screen() == null) {
            send(1);
         }

         insideMark = mark && progress.spoken();
         CeremonyAudio.update(inHall(), active(), conversing(), completed(), leaf(), seconds(0.0F));
      } else {
         resetTake();
         CeremonyAudio.stop();
      }
   }

   static boolean atMark(double radius) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         return false;
      } else {
         Vec3 d = mc.player.position().subtract(CeremonySite.MARK);
         return Math.abs(d.y) < 0.61 && d.horizontalDistanceSqr() <= radius * radius;
      }
   }

   static boolean nearFriend() {
      Minecraft mc = Minecraft.getInstance();
      return inHall() && mc.player.position().distanceToSqr(CeremonySite.TALKER) <= 12.96;
   }

   public static boolean interact() {
      if (!hage() || progress == null || completed() || Minecraft.getInstance().gui.screen() != null || scheduled()) {
         return false;
      } else if (!progress.spoken() && nearFriend()) {
         send(0);
         return true;
      } else if (progress.spoken() && atMark(1.35)) {
         send(3);
         return true;
      } else {
         return false;
      }
   }

   private static void send(int action) {
      if (progress != null && Minecraft.getInstance().getConnection() != null) {
         ClientPacketDistributor.sendToServer(new CeremonyActionPayload(action, progress.startTick()), new CustomPacketPayload[0]);
      }
   }

   private static void interruptPreview() {
      if (scheduled() && progress.preview()) {
         send(2);
         canceled = progress.startTick();
         resetTake();
      }
   }

   public static boolean key(int action, KeyEvent key) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.gui.screen() != null || action == 0) {
         return false;
      } else if (active()) {
         if (key.key() == 256 && action == 1) {
            interruptPreview();
         }

         return key.key() != 291 && key.key() != 300;
      } else {
         return action == 1 && mc.options.keyInventory.matches(key) && interact();
      }
   }

   private static void use(InteractionKeyMappingTriggered e) {
      if (active()) {
         e.setSwingHand(false);
         e.setCanceled(true);
      } else {
         if (e.isUseItem() && e.getHand() == InteractionHand.MAIN_HAND && !heldUse && interact()) {
            heldUse = true;
            e.setSwingHand(false);
            e.setCanceled(true);
         }
      }
   }

   private static void resetTake() {
      director = null;
      frame = null;
      CeremonyAudio.stopEffects();
   }

   private static void clear() {
      progress = null;
      canceled = Long.MIN_VALUE;
      insideMark = false;
      heldUse = false;
      departureTick = -1L;
      resetTake();
      CeremonyAudio.stop();
   }

   private static void logout(LoggingOut e) {
      clear();
   }

   private static void unload(Unload e) {
      if (e.getLevel().isClientSide()) {
         clear();
      }
   }
}
