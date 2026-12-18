package com.blockclover.client.relic;

import com.blockclover.client.magic.vfx.VeilOfNightSource;
import com.blockclover.client.party.ClientParties;
import com.blockclover.relic.net.VeilOfNightPayload;
import com.blockclover.relic.spell.VeilOfNightRules;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeFogColor;
import net.neoforged.neoforge.client.event.ViewportEvent.RenderFog;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientVeilOfNight {
   private static final long FORGET_AFTER = 400L;
   private static final float FOG_R = 0.043137256F;
   private static final float FOG_G = 0.023529412F;
   private static final float FOG_B = 0.08627451F;
   private static final float FOG_NEAR = 0.45F;
   private static final float FOG_FAR = 3.0F;
   private static final Map<ClientVeilOfNight.Key, VeilOfNightPayload> STATES = new HashMap<>();

   private ClientVeilOfNight() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.register(VeilOfNightPayload.TYPE, (p, ctx) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(e -> tick());
      NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ClientVeilOfNight::onFogColor);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ClientVeilOfNight::onRenderFog);
      NeoForge.EVENT_BUS.addListener(e -> STATES.clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            STATES.clear();
         }
      });
   }

   @Nullable
   public static VeilOfNightPayload state(int caster, long castStart) {
      return STATES.get(new ClientVeilOfNight.Key(caster, castStart));
   }

   public static boolean isFriendly(int casterEntityId) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player == null) {
         return false;
      } else if (player.getId() == casterEntityId) {
         return true;
      } else if (mc.level == null) {
         return false;
      } else {
         return !(mc.level.getEntity(casterEntityId) instanceof LivingEntity le) ? false : ClientParties.isMember(le.getUUID()) || le.isAlliedTo(player);
      }
   }

   public static Vec3 viewerEye(Minecraft mc, Vec3 camPos) {
      return mc.player != null && mc.getCameraEntity() == mc.player ? mc.player.getEyePosition() : camPos;
   }

   public static double cameraBoom(Minecraft mc, Vec3 camPos) {
      return mc.gameRenderer != null && mc.gameRenderer.mainCamera().isDetached() && mc.player != null && mc.getCameraEntity() == mc.player
         ? camPos.distanceTo(mc.player.getEyePosition())
         : 0.0;
   }

   public static boolean isCameraBlinded(Vec3 camPos) {
      if (STATES.isEmpty()) {
         return false;
      } else {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.player != null && !mc.player.isSpectator()) {
            long now = mc.level.getGameTime();
            Vec3 eye = viewerEye(mc, camPos);
            double[] p = new double[]{eye.x, eye.y, eye.z};

            for (VeilOfNightPayload dome : STATES.values()) {
               if (!dome.gone()) {
                  int age = (int)(now - dome.castStart());
                  if (VeilOfNightRules.active(age) && !isFriendly(dome.caster()) && VeilOfNightRules.inside(new double[]{dome.x(), dome.y(), dome.z()}, p)) {
                     return true;
                  }
               }
            }

            return false;
         } else {
            return false;
         }
      }
   }

   private static void onFogColor(ComputeFogColor event) {
      if (!STATES.isEmpty()) {
         if (isCameraBlinded(event.getCamera().position())) {
            event.setRed(0.043137256F);
            event.setGreen(0.023529412F);
            event.setBlue(0.08627451F);
         }
      }
   }

   private static void onRenderFog(RenderFog event) {
      if (!STATES.isEmpty()) {
         Vec3 camPos = event.getCamera().position();
         if (isCameraBlinded(camPos)) {
            float boom = (float)cameraBoom(Minecraft.getInstance(), camPos);
            float near = boom + 0.45F;
            float far = boom + 3.0F;
            FogData data = event.getFogData();
            data.environmentalStart = Math.min(data.environmentalStart, near);
            data.environmentalEnd = Math.min(data.environmentalEnd, far);
            data.renderDistanceStart = Math.min(data.renderDistanceStart, near);
            data.renderDistanceEnd = Math.min(data.renderDistanceEnd, far);
            data.skyEnd = Math.min(data.skyEnd, far);
            data.cloudEnd = Math.min(data.cloudEnd, far);
            event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), near));
            event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), far));
         }
      }
   }

   private static void receive(VeilOfNightPayload p) {
      ClientVeilOfNight.Key key = new ClientVeilOfNight.Key(p.caster(), p.castStart());
      if (p.gone()) {
         STATES.remove(key);
         VeilOfNightSource.drop(p.caster(), p.castStart());
      } else {
         STATES.put(key, p);
         VeilOfNightSource.sync(p);
      }
   }

   private static void tick() {
      if (!STATES.isEmpty()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            long now = level.getGameTime();
            STATES.values().removeIf(p -> now - p.castStart() > 400L);
            STATES.values().forEach(VeilOfNightSource::sync);
         }
      }
   }

   public static boolean qaLocalBlinded() {
      Minecraft mc = Minecraft.getInstance();
      return mc.gameRenderer != null && isCameraBlinded(mc.gameRenderer.mainCamera().position());
   }

   public static int qaActiveCount() {
      return STATES.size();
   }

   public static String qaDebug() {
      Minecraft mc = Minecraft.getInstance();
      Vec3 cam = mc.gameRenderer != null ? mc.gameRenderer.mainCamera().position() : Vec3.ZERO;
      Vec3 pos = mc.player != null ? mc.player.position() : Vec3.ZERO;
      long now = mc.level != null ? mc.level.getGameTime() : 0L;
      StringBuilder sb = new StringBuilder();
      sb.append(String.format(Locale.ROOT, "player=(%.2f,%.2f,%.2f) cam=(%.2f,%.2f,%.2f) states=%d", pos.x, pos.y, pos.z, cam.x, cam.y, cam.z, STATES.size()));

      for (VeilOfNightPayload d : STATES.values()) {
         int age = (int)(now - d.castStart());
         double dist = Math.hypot(Math.hypot(cam.x - d.x(), cam.y - d.y()), cam.z - d.z());
         sb.append(
            String.format(
               Locale.ROOT,
               " [caster=%d age=%d active=%s friendly=%s dist=%.2f anchor=(%.2f,%.2f,%.2f)]",
               d.caster(),
               age,
               VeilOfNightRules.active(age),
               isFriendly(d.caster()),
               dist,
               d.x(),
               d.y(),
               d.z()
            )
         );
      }

      return sb.toString();
   }

   private record Key(int caster, long start) {
   }
}
