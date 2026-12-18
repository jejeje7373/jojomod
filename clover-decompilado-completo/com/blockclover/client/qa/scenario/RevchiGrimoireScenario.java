package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.book.CloverBookTextures;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.magic.CloverCastService;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class RevchiGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String MOVE = "revchi_iron_chain_binding";
   private static final int SITE = 1160;
   private int revchiId = -1;
   private long castStart = -1L;
   private Vec3 revchiPos = Vec3.ZERO;
   private Vec3 bookPos;
   private int savedFov = 70;
   private CameraType savedCamera = CameraType.FIRST_PERSON;

   @Override
   public String description() {
      return "Revchi's 1024x512 illustrated grimoire, 40-face binding and Episode 1 ice-blue cast foil";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 18.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("flat", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1160.5 -60 1154.5");
      s.command("resume", GAME, 0.0F, "tick unfreeze");
      s.command("light", GAME, 0.0F, "time set noon");
      s.command("weather_clear", GAME, 0.0F, "weather clear");
      s.command("clean_prev", GAME, 0.0F, "kill @e[tag=clover_qa_revchi_book]");
      s.waitFor("arrive", GAME, 0.2F, 15.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.action(
         "check_resources_and_spawn",
         GAME,
         0.3F,
         (mc, audit) -> {
            this.savedFov = (Integer)mc.options.fov().get();
            this.savedCamera = mc.options.getCameraType();

            for (String asset : List.of(
               "textures/grimoire/revchi.png",
               "textures/grimoire/revchi_glow.png",
               "geckolib/models/grimoire/revchi.geo.json",
               "geckolib/animations/grimoire/revchi.animation.json"
            )) {
               HageQa.result(audit, "resource_present_" + asset, mc.getResourceManager().getResource(BlockClover.id(asset)).isPresent(), asset);
            }

            for (String tex : List.of("textures/grimoire/revchi.png", "textures/grimoire/revchi_glow.png")) {
               Resource res = (Resource)mc.getResourceManager().getResource(BlockClover.id(tex)).orElseThrow();

               try (InputStream in = res.open()) {
                  NativeImage img = NativeImage.read(in);

                  try {
                     HageQa.result(audit, "density_1024x512_" + tex, img.getWidth() == 1024 && img.getHeight() == 512, img.getWidth() + "x" + img.getHeight());
                  } catch (Throwable var12) {
                     if (img != null) {
                        try {
                           img.close();
                        } catch (Throwable var11) {
                           var12.addSuppressed(var11);
                        }
                     }

                     throw var12;
                  }

                  if (img != null) {
                     img.close();
                  }
               } catch (IOException var14) {
                  throw new IllegalStateException(var14);
               }
            }

            this.bookPos = null;
            this.castStart = -1L;
            CloverBookFloatRenderer.observeMotion(sample -> {
               if (sample.entityId() == this.revchiId && "revchi".equals(sample.bookId()) && sample.drawWeight() > 0.5) {
                  this.bookPos = sample.book();
               }
            });
            this.revchiPos = HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.CREATIVE);
               p.getAbilities().flying = false;
               p.onUpdateAbilities();
               int y = p.level().getChunk(72, 72).getHeight(Types.MOTION_BLOCKING, 1160, 1160) + 1;
               p.teleportTo(p.level(), 1160.5, y, 1155.0, Set.of(), 0.0F, 0.0F, true);
               Vec3 pos = new Vec3(1160.5, y, 1160.5);
               CloverPerson person = CloverNpcs.spawnPerson(p.level(), "", pos, 0.0F, true);
               if (person == null) {
                  throw new IllegalStateException("Failed to spawn Revchi NPC");
               } else {
                  person.setLook("revchi");
                  person.addTag("clover_qa_revchi_book");
                  person.setNoAi(true);
                  person.setPersistenceRequired();
                  person.setYRot(0.0F);
                  person.setYBodyRot(0.0F);
                  person.setYHeadRot(0.0F);
                  this.revchiId = person.getId();
                  return pos;
               }
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
         }
      );
      s.waitFor("revchi_tracked", GAME, 0.2F, 10.0F, mc -> mc.level.getEntity(this.revchiId) != null);
      s.action("start_chain_cast", GAME, 0.1F, (mc, audit) -> {
         boolean started = HageQa.onServer(mc, p -> {
            if (p.level().getEntity(this.revchiId) instanceof CloverPerson revchi) {
               Vec3 aim = revchi.position().add(0.0, 1.0, 8.0);
               return CloverCastService.tryCastNpc(revchi, "revchi_iron_chain_binding", () -> aim);
            } else {
               return false;
            }
         });
         HageQa.result(audit, "npc_cast_started", started, "revchi_iron_chain_binding");
      });
      s.waitFor(
         "book_open_with_chain_foil",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            CastStartPayload cast = ClientCasts.active(this.revchiId, mc.level.getGameTime());
            if (cast != null && "revchi_iron_chain_binding".equals(cast.moveId())) {
               this.castStart = cast.startTick();
               long age = mc.level.getGameTime() - this.castStart;
               CloverBookAuraPose aura = CloverBookAura.lastDrawn(this.revchiId);
               return age >= 16L
                  && this.bookPos != null
                  && CloverBookFloatRenderer.drawn(this.revchiId)
                  && aura != null
                  && "chain".equals(aura.element())
                  && aura.foilOnly()
                  && aura.strength() > 0.5F
                  && aura.ink().vertices() > 0
                  && CloverBookTextures.foil("revchi").equals(aura.ink().map());
            } else {
               return false;
            }
         }
      );
      freeze(s, "spread", true);
      s.action(
         "verify_foil_and_frame_spread",
         GAME,
         0.0F,
         (mc, audit) -> {
            CloverBookAuraPose aura = CloverBookAura.lastDrawn(this.revchiId);
            HageQa.result(
               audit,
               "chain_foil_active",
               aura != null && "chain".equals(aura.element()) && aura.foilOnly() && aura.strength() > 0.5F && aura.ink().vertices() > 0,
               aura == null ? "null" : aura.element() + " str=" + aura.strength() + " verts=" + aura.ink().vertices()
            );
            lookAt(mc, this.bookPos.add(-0.35, 0.08, -0.95), this.bookPos, 40);
         }
      );
      s.capture("revchi_grimoire_spread_closeup", GAME, 0.25F);
      s.action("frame_exterior", GAME, 0.0F, (mc, audit) -> lookAt(mc, this.bookPos.add(0.45, 0.06, 0.95), this.bookPos, 40));
      s.capture("revchi_grimoire_exterior_closeup", GAME, 0.25F);
      freeze(s, "spread", false);
      s.waitFor("chains_erupt", GAME, 0.0F, 10.0F, mc -> this.castStart >= 0L && mc.level.getGameTime() - this.castStart >= 22L);
      freeze(s, "cast", true);
      s.action("frame_cast_scene", GAME, 0.0F, (mc, audit) -> lookAt(mc, this.revchiPos.add(-2.2, 1.85, 3.2), this.revchiPos.add(0.25, 1.35, 0.9), 54));
      s.capture("revchi_grimoire_cast_scene", GAME, 0.25F);
      freeze(s, "cast", false);
      s.action("cleanup", GAME, 0.1F, (mc, audit) -> {
         CloverBookFloatRenderer.observeMotion(null);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.savedCamera);
         mc.options.fov().set(this.savedFov);
         HageQa.onServer(mc, p -> {
            Entity e = p.level().getEntity(this.revchiId);
            if (e != null) {
               e.discard();
            }

            return null;
         });
      });
      s.done(GAME, 0.3F);
   }

   private static void freeze(ClientAudit.Script s, String name, boolean frozen) {
      s.action(name + (frozen ? "_freeze" : "_thaw"), GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.level().getServer().tickRateManager().setFrozen(frozen);
         return null;
      }));
   }

   private static void lookAt(Minecraft mc, Vec3 eye, Vec3 target, int fov) {
      Vec3 delta = target.subtract(eye);
      float yaw = (float)Math.toDegrees(Math.atan2(-delta.x, delta.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
      ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      camera.snapTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, yaw, pitch);
      camera.setYHeadRot(yaw);
      camera.xRotO = pitch;
      camera.yRotO = yaw;
      camera.yHeadRotO = yaw;
      mc.options.fov().set(fov);
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.setCameraEntity(camera);
   }
}
