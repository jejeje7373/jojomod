package com.blockclover.client.qa.scenario;

import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.geckolib.constant.DataTickets;
import com.geckolib.event.entity.GeoEntityPreRenderEvent;
import com.geckolib.renderer.base.RenderPassInfo;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

final class WolfPoseProbe {
   private static final Consumer<GeoEntityPreRenderEvent> LISTENER = WolfPoseProbe::frame;
   private static Consumer<WolfPoseProbe.Sample> sink;

   private WolfPoseProbe() {
   }

   static void start(Consumer<WolfPoseProbe.Sample> accept) {
      if (sink == null) {
         NeoForge.EVENT_BUS.addListener(GeoEntityPreRenderEvent.class, LISTENER);
      }

      sink = accept;
   }

   static void stop() {
      if (sink != null) {
         NeoForge.EVENT_BUS.unregister(LISTENER);
      }

      sink = null;
   }

   private static void frame(GeoEntityPreRenderEvent<?, ?> event) {
      ClientLevel level = Minecraft.getInstance().level;
      RenderPassInfo<?> pass = event.getRenderPassInfo();
      Long id = (Long)pass.getOrDefaultGeckolibData(DataTickets.ANIMATABLE_INSTANCE_ID, -1L);
      if (level != null && pass.willRender() && level.getEntity(id.intValue()) instanceof CloverBeast wolf && wolf.getType() == CloverNpcs.WOLF.get()) {
         EntityRenderState state = event.getRenderState();
         Vec3 origin = new Vec3(state.x, state.y, state.z);
         Vec3 client = wolf.position();
         long tick = level.getGameTime();
         long nanos = System.nanoTime();
         UUID uuid = wolf.getUUID();
         String action = wolf.action();
         float yaw = (Float)pass.getOrDefaultGeckolibData(DataTickets.ENTITY_BODY_YAW, 0.0F);
         float partial = pass.renderState().getPartialTick();
         Vec3[] joints = new Vec3[3];
         pass.addBonePositionListener("root", (world, model, offset) -> joints[0] = origin.add(offset));
         pass.addBonePositionListener("body", (world, model, offset) -> joints[1] = origin.add(offset));
         pass.addBonePositionListener("head", (world, model, offset) -> {
            if (joints[0] != null && joints[1] != null && joints[2] == null && sink != null) {
               joints[2] = origin.add(offset);
               sink.accept(new WolfPoseProbe.Sample(uuid, id.intValue(), tick, nanos, partial, client, origin, joints[0], joints[1], joints[2], yaw, action));
            }
         });
      }
   }

   record Sample(
      UUID uuid, int entity, long tick, long nanos, float partial, Vec3 client, Vec3 origin, Vec3 feet, Vec3 body, Vec3 head, float yaw, String action
   ) {
   }
}
