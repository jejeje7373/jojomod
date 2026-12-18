package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.AstaStrainSurface;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverFlankTrail;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.RenderPipeline.Snippet;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderSystem.AutoStorageIndexBuffer;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.DynamicUniformStorage;
import net.minecraft.client.renderer.DynamicUniformStorage.DynamicUniform;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class CloverFlankEchoes {
   private static final String MOVE = "asta_demon_slayer_flank_lunge";
   private static final ColorTargetState COLOR = new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 7);
   private static final VertexFormat FORMAT = VertexFormat.builder(0)
      .addAttribute("Position", GpuFormat.RGB32_FLOAT)
      .addAttribute("UV0", GpuFormat.RG32_FLOAT)
      .addAttribute("Shade", GpuFormat.R32_FLOAT)
      .build();
   private static final RenderPipeline BODY = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/flank_echo"))
      .withVertexShader(BlockClover.id("core/flank_echo"))
      .withFragmentShader(BlockClover.id("core/flank_echo"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("FlankEcho", UniformType.UNIFORM_BUFFER).withSampler("Skin").build())
      .withVertexBinding(0, FORMAT)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withColorTargetState(COLOR)
      .withDepthStencilState(DepthStencilState.DEFAULT)
      .withCull(false)
      .build();
   private static final RenderPipeline EDGE = RenderPipeline.builder(new Snippet[0])
      .withLocation(BlockClover.id("pipeline/flank_edge"))
      .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
      .withFragmentShader(BlockClover.id("post/flank_edge"))
      .withBindGroupLayout(BindGroupLayout.builder().withUniform("FlankEcho", UniformType.UNIFORM_BUFFER).build())
      .withColorTargetState(COLOR)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();
   private static final Map<Integer, CloverFlankEchoes.Run> RUNS = new HashMap<>();
   private static final List<CloverFlankEchoes.Draw> DRAWS = new ArrayList<>();
   @Nullable
   private static DynamicUniformStorage<CloverFlankEchoes.Clock> uniforms;
   @Nullable
   private static CloverFlankTrail trail;
   private static int drawn;
   private static boolean edgeDrawn;
   private static boolean disabled;

   private CloverFlankEchoes() {
   }

   static void register(RegisterRenderPipelinesEvent event) {
      event.registerPipeline(BODY);
      event.registerPipeline(EDGE);
   }

   static void render(AfterLevel event) {
      drawn = 0;
      edgeDrawn = false;
      DRAWS.clear();
      if (!disabled && !CloverMoveVfxRenderer.suppressed()) {
         try {
            renderCasts(event);
         } catch (RuntimeException var2) {
            clear();
            disabled = true;
            BlockClover.LOGGER.error("Flank Lunge afterimages could not draw", var2);
         }
      }
   }

   private static void renderCasts(AfterLevel event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         long now = mc.level.getGameTime();
         double partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         RUNS.entrySet()
            .removeIf(
               entry -> {
                  CloverActiveCasts.Cast castx = CloverActiveCasts.get(entry.getKey());
                  if (castx != null
                     && castx.startTick() == entry.getValue().startTick
                     && castx.move().id().equals("asta_demon_slayer_flank_lunge")
                     && trail != null
                     && castx.tick(now, partial) < trail.end()) {
                     return false;
                  } else {
                     entry.getValue().close();
                     return true;
                  }
               }
            );
         CloverFlankEchoes.Clock edge = null;

         for (CloverActiveCasts.Cast cast : CloverActiveCasts.all()) {
            if (cast.move().id().equals("asta_demon_slayer_flank_lunge")) {
               CloverMoveDef def = CloverMoveVfxRenderer.def("asta_demon_slayer_flank_lunge");
               if (def != null) {
                  if (trail == null) {
                     trail = CloverFlankTrail.read(def.json().getAsJsonObject("swordAbility"));
                  }

                  double tick = cast.tick(now, partial);
                  CloverSwordAbility route = CloverSwordAbility.of("asta_demon_slayer_flank_lunge");
                  if (route != null && !(tick < route.launch()) && !(tick >= trail.end())) {
                     CastStartPayload start = ClientCasts.current(cast.entityId(), cast.startTick(), "asta_demon_slayer_flank_lunge");
                     Entity caster = mc.level.getEntity(cast.entityId());
                     if (start != null && caster != null && !caster.isInvisible()) {
                        int side = CloverSwordAbility.side(start.seed());
                        if (!mc.options.getCameraType().isFirstPerson() || mc.gameRenderer.mainCamera().entity() != caster) {
                           CloverFlankEchoes.Run run = RUNS.get(caster.getId());
                           boolean strained = caster instanceof AbstractClientPlayer player && AstaStrainSurface.amount(player, now + partial) > 0.0F;
                           double distance = Math.hypot(start.aim().x - start.origin().x, start.aim().z - start.origin().z);
                           if (run != null && (strained != run.strained || tick < route.arrival() && Math.abs(distance - run.distance) > 0.35)) {
                              RUNS.remove(caster.getId());
                              run.close();
                              run = null;
                           }

                           if (run == null) {
                              CloverCastRigCore core = CloverPlayerAnimations.rig("asta_demon_slayer_flank_lunge");
                              if (core == null || !core.hasTakes()) {
                                 continue;
                              }

                              CloverAppearance look = caster instanceof CloverPerson npc ? npc.appearance() : ClientAppearances.effective(caster.getUUID());
                              CloverCastRigCore.Situation situation = new CloverCastRigCore.Situation(
                                 distance, start.aim().y - start.groundY(), start.origin().y - start.groundY(), null, 0.0, start.startTick(), side
                              );
                              List<FlankEchoMesh> mesh = FlankEchoMesh.bake(core, situation, look, trail, strained);
                              if (mesh.isEmpty()) {
                                 continue;
                              }

                              run = new CloverFlankEchoes.Run(start.startTick(), mesh, strained, distance);
                              RUNS.put(caster.getId(), run);
                           }

                           Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
                           Matrix4f clip = new Matrix4f(CloverBookViewProjection.worldProjection())
                              .mul(event.getModelViewMatrix())
                              .translate((float)(start.origin().x - camera.x), (float)(start.groundY() - camera.y), (float)(start.origin().z - camera.z))
                              .rotateY((float)Math.toRadians(180.0F - start.yaw()));
                           int last = -1;

                           for (FlankEchoMesh mesh : run.mesh) {
                              int stamp = mesh.stamp();
                              if (trail.visible(stamp, tick, false)) {
                                 GpuTextureView skin = mc.getTextureManager().getTexture(mesh.texture()).getTextureView();
                                 DRAWS.add(
                                    new CloverFlankEchoes.Draw(
                                       mesh, skin, new CloverFlankEchoes.Clock(clip, (float)trail.age(stamp, tick), (float)(stamp * 31))
                                    )
                                 );
                                 if (last != stamp) {
                                    last = stamp;
                                    drawn++;
                                 }
                              }
                           }
                        } else if (tick <= route.arrival() + 0.35) {
                           float t = (float)((tick - route.launch()) / (route.arrival() + 0.35 - route.launch()));
                           edge = new CloverFlankEchoes.Clock(new Matrix4f(), t, (float)side);
                        }
                     }
                  }
               }
            }
         }

         if (!DRAWS.isEmpty() || edge != null) {
            submit(mc, edge);
         }
      }
   }

   private static void submit(Minecraft mc, @Nullable CloverFlankEchoes.Clock edge) {
      RenderTarget target = mc.gameRenderer.mainRenderTarget();
      if (target.getDepthTextureView() != null && target.getColorTextureView() != null) {
         if (uniforms == null) {
            uniforms = new DynamicUniformStorage("Flank echo clocks", 80, 16);
         }

         ArrayList<CloverFlankEchoes.Clock> clocks = new ArrayList<>(DRAWS.size() + 1);

         for (CloverFlankEchoes.Draw draw : DRAWS) {
            clocks.add(draw.clock);
         }

         if (edge != null) {
            clocks.add(edge);
         }

         GpuBufferSlice[] slices = uniforms.writeUniforms(clocks.toArray(CloverFlankEchoes.Clock[]::new));
         AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
         int biggest = 0;

         for (CloverFlankEchoes.Draw draw : DRAWS) {
            biggest = Math.max(biggest, draw.mesh.indices());
         }

         GpuBuffer index = biggest == 0 ? null : indices.getBuffer(biggest);
         GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
         CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

         try {
            if (index != null) {
               RenderPass pass = encoder.createRenderPass(
                  () -> "Flank Lunge afterimages", target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty()
               );

               try {
                  pass.setPipeline(BODY);
                  pass.setIndexBuffer(index, indices.type());

                  for (int i = 0; i < DRAWS.size(); i++) {
                     CloverFlankEchoes.Draw draw = DRAWS.get(i);
                     pass.setUniform("FlankEcho", slices[i]);
                     pass.setVertexBuffer(0, draw.mesh.vertices().slice());
                     pass.bindTexture("Skin", draw.skin, sampler);
                     pass.drawIndexed(draw.mesh.indices(), 1, 0, 0, 0);
                  }
               } catch (Throwable var22) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var20) {
                        var22.addSuppressed(var20);
                     }
                  }

                  throw var22;
               }

               if (pass != null) {
                  pass.close();
               }
            }

            if (edge != null) {
               RenderPass pass = encoder.createRenderPass(() -> "Flank Lunge first-person edge", target.getColorTextureView(), Optional.empty());

               try {
                  pass.setPipeline(EDGE);
                  pass.setUniform("FlankEcho", slices[DRAWS.size()]);
                  pass.draw(3, 1, 0, 0);
               } catch (Throwable var21) {
                  if (pass != null) {
                     try {
                        pass.close();
                     } catch (Throwable var19) {
                        var21.addSuppressed(var19);
                     }
                  }

                  throw var21;
               }

               if (pass != null) {
                  pass.close();
               }

               edgeDrawn = true;
            }
         } finally {
            uniforms.endFrame();
         }
      }
   }

   public static int drawn() {
      return drawn;
   }

   public static boolean edgeDrawn() {
      return edgeDrawn;
   }

   static void clear() {
      RUNS.values().forEach(CloverFlankEchoes.Run::close);
      RUNS.clear();
      DRAWS.clear();
      trail = null;
      drawn = 0;
      edgeDrawn = false;
      disabled = false;
      if (uniforms != null) {
         uniforms.close();
         uniforms = null;
      }
   }

   private record Clock(Matrix4f matrix, float age, float seed) implements DynamicUniform {
      public void write(ByteBuffer bytes) {
         Std140Builder.intoBuffer(bytes).putMat4f(this.matrix).putVec4(new Vector4f(this.age, this.seed, 0.0F, 0.0F));
      }
   }

   private record Draw(FlankEchoMesh mesh, GpuTextureView skin, CloverFlankEchoes.Clock clock) {
   }

   private record Run(long startTick, List<FlankEchoMesh> mesh, boolean strained, double distance) {
      void close() {
         this.mesh.forEach(FlankEchoMesh::close);
      }
   }
}
