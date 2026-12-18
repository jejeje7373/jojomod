package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.character.AstaStrainSurface;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.google.gson.Gson;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice.MappedView;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline.Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class CloverAstaStrainAura {
   private static final int SITES = 8;
   private static final int ACTOR_FLOATS = 40;
   private static final int BATCH = 32;
   private static final int UNIFORM_BYTES = 5120;
   private static final RenderPipeline PAINT = pipeline(false);
   private static final RenderPipeline EMISSION = pipeline(true);
   private static final ArrayList<float[]> pool = new ArrayList<>();
   private static final Int2ObjectOpenHashMap<float[]> bodies = new Int2ObjectOpenHashMap();
   private static final Int2BooleanOpenHashMap submitted = new Int2BooleanOpenHashMap();
   private static CloverAstaStrainAura.Source[] sources = new CloverAstaStrainAura.Source[0];
   private static final Matrix4f torso = new Matrix4f();
   private static final Matrix4f bone = new Matrix4f();
   private static final Matrix4f pixelToWorld = new Matrix4f();
   private static final Vector3f point = new Vector3f();
   private static MappableRingBuffer instances;
   private static int batchStride;
   private static int capacity;

   private CloverAstaStrainAura() {
   }

   private static RenderPipeline pipeline(boolean glow) {
      Identifier shader = BlockClover.id("core/asta_strain_aura");
      Builder builder = RenderPipeline.builder(new Snippet[0])
         .withLocation(BlockClover.id(glow ? "pipeline/asta_strain_emission" : "pipeline/asta_strain_paint"))
         .withVertexShader(shader)
         .withFragmentShader(shader)
         .withBindGroupLayout(
            BindGroupLayout.builder().withUniform("SwordView", UniformType.UNIFORM_BUFFER).withUniform("StrainBodies", UniformType.UNIFORM_BUFFER).build()
         )
         .withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), glow ? GpuFormat.RGBA16_FLOAT : GpuFormat.RGBA8_UNORM, 7))
         .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
         .withCull(false)
         .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
      if (glow) {
         builder.withShaderDefine("EMISSION");
      }

      return builder.build();
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(PAINT);
      event.registerPipeline(EMISSION);
   }

   static void reload(ResourceManager resources) throws IOException {
      Identifier file = BlockClover.id("vfx_models/moves/asta_demon_slayer_sword/strain_aura_sites.json");

      try (BufferedReader reader = resources.openAsReader(file)) {
         CloverAstaStrainAura.Source[] next = (CloverAstaStrainAura.Source[])new Gson().fromJson(reader, CloverAstaStrainAura.Source[].class);
         if (next == null || next.length != 8) {
            throw new IOException("Expected eight posed aura sites in " + file);
         }

         for (CloverAstaStrainAura.Source site : next) {
            if (site == null || site.bone == null || !Float.isFinite(site.x) || !Float.isFinite(site.y) || !Float.isFinite(site.z)) {
               throw new IOException("Invalid posed aura site in " + file);
            }
         }

         sources = next;
      }
   }

   static void beginFrame() {
      bodies.clear();
   }

   static boolean visible() {
      return !bodies.isEmpty();
   }

   public static boolean lastDrawn(int entityId, boolean firstPerson) {
      return submitted.containsKey(entityId) && submitted.get(entityId) == firstPerson;
   }

   public static void capture(AvatarRenderState state, PoseStack feet, ComboOneMotion.Pose pose, float amount) {
      Minecraft mc = Minecraft.getInstance();
      if (!CharacterOutline.renderingShadowPass()
         && !state.isInvisible
         && !state.isSpectator
         && mc.level != null
         && mc.level.getEntity(state.id) instanceof AbstractClientPlayer player
         && (player != mc.getCameraEntity() || !mc.options.getCameraType().isFirstPerson())) {
         double now = (double)mc.level.getGameTime() + state.partialTick;
         capture(player, now, amount, false, feet.last().pose(), pose);
      }
   }

   static void firstPerson(Vec3 camera, float partial) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.getCameraEntity() instanceof AbstractClientPlayer player && !player.isInvisible() && !player.isSpectator()) {
         double now = (double)player.level().getGameTime() + partial;
         float amount = AstaStrainSurface.amount(player, now);
         if (!(amount <= 0.0F)) {
            ComboOneChain.Phase phase = ClientComboOne.phase(player.getId(), partial);
            ClientSwordLocomotion.Frame frame = phase == null ? ClientSwordLocomotion.sample(player, partial) : null;
            if (phase != null || frame != null) {
               ComboOneMotion.Pose pose = frame == null ? ComboOneMotion.sampleInPlace(phase) : frame.pose();
               float yaw = frame == null ? ClientComboOne.bodyYaw(player.getId(), partial) : frame.bodyYaw();
               Vec3 feet = player.getPosition(partial).subtract(camera);
               Matrix4f world = new Matrix4f()
                  .translation((float)feet.x, (float)feet.y, (float)feet.z)
                  .rotateY((float)Math.toRadians(180.0F - yaw))
                  .scale(0.9375F * player.getScale());
               capture(player, now, amount, true, world, pose);
            }
         }
      }
   }

   private static void capture(AbstractClientPlayer player, double now, float amount, boolean firstPerson, Matrix4f world, ComboOneMotion.Pose pose) {
      if (sources.length != 0) {
         float[] values = (float[])bodies.get(player.getId());
         if (values == null) {
            int index = bodies.size();
            if (pool.size() == index) {
               pool.add(new float[40]);
            }

            values = pool.get(index);
            bodies.put(player.getId(), values);
         }

         pixelToWorld.set(world).scale(0.0625F);
         pose.bodyAttachmentMatrix(torso);

         for (int i = 0; i < 8; i++) {
            CloverAstaStrainAura.Source site = sources[i];
            Matrix4f attachment = site.bone.equals("bipedBody") ? torso : pose.boneMatrix(site.bone, site.y, bone);
            attachment.transformPosition(site.x, site.y, site.z, point);
            pixelToWorld.transformPosition(point);
            write(values, i, point, firstPerson ? 1.0F : 0.0F);
         }

         torso.transformDirection(1.0F, 0.0F, 0.0F, point);
         world.transformDirection(point);
         if (point.x * point.x + point.z * point.z < 1.0E-5F) {
            world.transformDirection(1.0F, 0.0F, 0.0F, point);
         }

         point.y = 0.0F;
         point.normalize();
         ClientModes.Mode mode = ClientModes.get(player.getId(), now);
         double phase = mode == null ? player.tickCount + (now - Math.floor(now)) : mode.s(now) - mode.def().mode().hold();
         write(values, 8, point, (float)phase);
         point.set(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo).mul(-2.8F);
         if (point.lengthSquared() > 0.0529F) {
            point.normalize(0.23F);
         }

         write(values, 9, point, amount);
      }
   }

   private static void write(float[] values, int site, Vector3f position, float w) {
      int offset = 4 * site;
      values[offset] = position.x;
      values[offset + 1] = position.y;
      values[offset + 2] = position.z;
      values[offset + 3] = w;
   }

   static void startPaint() {
      submitted.clear();
   }

   static void upload() {
      if (visible()) {
         int batches = Math.ceilDiv(bodies.size(), 32);
         if (capacity < batches) {
            if (instances != null) {
               instances.close();
            }

            int alignment = Math.max(16, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment());
            batchStride = Math.ceilDiv(5120, alignment) * alignment;
            capacity = batches;
            instances = new MappableRingBuffer(() -> "Demon-Slayer strain aura bodies", 130, capacity * batchStride);
         }

         MappedView mapped = instances.currentBuffer().map(false, true);

         try {
            FloatBuffer buffer = mapped.data().order(ByteOrder.nativeOrder()).asFloatBuffer();

            for (int i = 0; i < bodies.size(); i++) {
               if (i % 32 == 0) {
                  buffer.position(i / 32 * (batchStride / 4));
               }

               buffer.put(pool.get(i));
            }
         } catch (Throwable var5) {
            if (mapped != null) {
               try {
                  mapped.close();
               } catch (Throwable var4) {
                  var5.addSuppressed(var4);
               }
            }

            throw var5;
         }

         if (mapped != null) {
            mapped.close();
         }
      }
   }

   static void draw(RenderPass pass, GpuBuffer view, boolean emission) {
      if (visible()) {
         pass.setPipeline(emission ? EMISSION : PAINT);
         pass.setUniform("SwordView", view);

         for (int i = 0; i < bodies.size(); i += 32) {
            pass.setUniform("StrainBodies", instances.currentBuffer().slice((long)(i / 32) * batchStride, 5120L));
            pass.draw(84, Math.min(32, bodies.size() - i) * 8 * 4, 0, 0);
         }
      }
   }

   static void finishPaint() {
      if (visible()) {
         instances.rotate();
         ObjectIterator var0 = bodies.int2ObjectEntrySet().iterator();

         while (var0.hasNext()) {
            Entry<float[]> entry = (Entry<float[]>)var0.next();
            submitted.put(entry.getIntKey(), ((float[])entry.getValue())[3] > 0.0F);
         }
      }
   }

   static void clear() {
      if (instances != null) {
         instances.close();
      }

      instances = null;
      capacity = 0;
      bodies.clear();
      pool.clear();
      submitted.clear();
   }

   private record Source(String bone, float x, float y, float z) {
   }
}
