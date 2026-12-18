package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.book.CloverBookInk;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.registry.CloverItems;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class GrimoirePagesScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private CameraType oldCamera;
   private int oldFov;
   private ItemStack oldHand;
   private CloverBookInk.Mesh mesh;
   private String openMap;
   private final Vector3f focus = new Vector3f();
   private float yawOffset;
   private boolean aiming;
   private boolean written;
   private boolean trackingLeaves;
   private int maxLeaves;
   private double smallestSeparation;
   private String request;
   private ClientAudit.Script audit;
   private GrimoirePageImage shot;
   private final Map<BlockPos, BlockState> backdrop = new HashMap<>();

   @Override
   public String description() {
      return "Written grimoire pages at rest and during a cast, viewed from two first-person camera angles";
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      this.audit = script;
      NeoForge.EVENT_BUS.addListener(this::camera);
      NeoForge.EVENT_BUS.addListener(this::frame);
      script.action("page_setup", GAME, 1.0F, (mc, s) -> {
         this.oldCamera = mc.options.getCameraType();
         this.oldFov = (Integer)mc.options.fov().get();
         this.oldHand = HageQa.onServer(mc, player -> player.getMainHandItem().copy());
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(38);
         CloverBookFloatRenderer.observePageMesh((idx, posed) -> {
            if (mc.player != null && idx == mc.player.getId()) {
               this.mesh = posed;
               this.openMap = GrimoirePageImage.openSpread(posed, this.focus) ? posed.map().getPath() : null;
               if (this.trackingLeaves) {
                  GrimoirePageImage.LeafGauge gauge = GrimoirePageImage.leafGauge(posed);
                  this.maxLeaves = Math.max(this.maxLeaves, gauge.sheets());
                  this.smallestSeparation = Math.min(this.smallestSeparation, gauge.minThickness());
               }
            }
         });
         this.aiming = true;

         for (DeferredItem<CloverGrimoireItem> entryx : CloverItems.GRIMOIRES) {
            for (String suffix : new String[]{".png", "_glow.png"}) {
               Identifier id = BlockClover.id("textures/grimoire/" + ((CloverGrimoireItem)entryx.get()).book().id() + suffix);
               AbstractTexture texture = mc.getTextureManager().getTexture(id);
               GpuSampler sampler = texture.getSampler();
               if (texture.getTexture().getMipLevels() < 3 || sampler.getMinFilter() != FilterMode.LINEAR || sampler.getMagFilter() != FilterMode.NEAREST) {
                  s.fail("Incorrect held print sampler for " + id);
               }
            }
         }
      });
      script.command("page_daylight", GAME, 0.0F, "time set noon");
      script.command("page_clock_running", GAME, 0.0F, "tick unfreeze");

      for (DeferredItem<CloverGrimoireItem> entry : CloverItems.GRIMOIRES) {
         CloverGrimoireItem item = (CloverGrimoireItem)entry.get();
         CloverGrimoires.Book book = item.book();
         String expectedMap = "textures/grimoire/" + book.id() + "_glow.png";
         script.action(book.id() + "_equip", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            return null;
         }));
         HageQa.drawBook(script, book.id(), book.id());
         script.waitFor(
            book.id() + "_idle_open_spread",
            GAME,
            0.0F,
            10.0F,
            mc -> expectedMap.equals(this.openMap)
               && mc.player.getMainHandItem().is(item)
               && CloverBookFloatRenderer.drawn(mc.player.getId())
               && CloverBookAura.lastDrawn(mc.player.getId()) == null
         );
         this.pair(script, item, false);
         if (book.move() != null) {
            script.action(book.id() + "_cast", GAME, 0.0F, (mc, s) -> {
               this.maxLeaves = 0;
               this.smallestSeparation = Double.POSITIVE_INFINITY;
               this.trackingLeaves = true;
               HageQa.castPage(mc, 0);
            });
            script.waitFor(book.id() + "_charge", GAME, 0.0F, 6.0F, mc -> {
               CloverBookAuraPose pose = CloverBookAura.lastDrawn(mc.player.getId());
               return expectedMap.equals(this.openMap) && pose != null && pose.tick() >= book.move().glowTick() && pose.strength() > 0.5;
            });
            this.pair(script, item, true);
            script.waitFor(
               book.id() + "_cooled",
               GAME,
               0.0F,
               15.0F,
               mc -> !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()) && CloverBookAura.lastDrawn(mc.player.getId()) == null
            );
            script.action(
               book.id() + "_turning_sheet_clearance",
               GAME,
               0.0F,
               (mc, s) -> {
                  this.trackingLeaves = false;
                  HageQa.result(
                     s,
                     book.id() + "_leaf_materials",
                     this.maxLeaves >= 1 && Double.isFinite(this.smallestSeparation) && this.smallestSeparation > 5.0E-4,
                     this.maxLeaves + " sheets exposed; minimum front/back print clearance " + this.smallestSeparation + " blocks"
                  );
               }
            );
         }
      }

      script.action("page_restore", GAME, 0.0F, (mc, s) -> {
         this.aiming = false;
         CloverBookFloatRenderer.observePageMesh(null);
         mc.options.fov().set(this.oldFov);
         mc.options.setCameraType(this.oldCamera);
         HageQa.onServer(mc, player -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, this.oldHand);
            return null;
         });
      });
      script.done(GAME, 0.5F);
   }

   private void pair(ClientAudit.Script script, CloverGrimoireItem item, boolean casting) {
      String book = item.book().id();
      String name = book + (casting ? "_casting_pages" : "_idle_pages");
      script.command(name + "_hold", GAME, 0.0F, "tick freeze");
      GrimoirePageImage[] print = this.capturePair(script, name, false);
      GrimoirePageImage[] binding = this.capturePair(script, name + "_binding", true);
      script.action(name + "_remove_backdrop", GAME, 0.0F, (mc, s) -> {
         this.backdrop.forEach((pos, state) -> mc.level.setBlock(pos, state, 3));
         this.backdrop.clear();
      });
      script.command(name + "_resume", GAME, 0.0F, "tick unfreeze");
      script.action(name + "_checks", GAME, 0.0F, (mc, s) -> {
         Path frames = s.output().resolve("screenshots");
         if (print[0] != null && print[1] != null) {
            BufferedImage left = ImageIO.read(frames.resolve(name + "_left.png").toFile());
            BufferedImage right = ImageIO.read(frames.resolve(name + "_right.png").toFile());

            try (InputStream in = this.getClass().getResourceAsStream("/assets/blockclover/textures/grimoire/" + book + ".png")) {
               GrimoirePageImage.compare(s, name, ImageIO.read(in), print[0], left, print[1], right, casting);
            }
         } else {
            s.fail(name + " missing a natural-light page capture");
         }

         if (binding[0] != null && binding[1] != null) {
            BufferedImage magenta = ImageIO.read(frames.resolve(name + "_binding_magenta.png").toFile());
            BufferedImage cyan = ImageIO.read(frames.resolve(name + "_binding_cyan.png").toFile());
            GrimoirePageImage.checkBinding(s, name, binding[0], magenta, binding[1], cyan);
         } else {
            s.fail(name + " missing a binding color capture");
         }
      });
   }

   private GrimoirePageImage[] capturePair(ClientAudit.Script script, String name, boolean card) {
      GrimoirePageImage[] pair = new GrimoirePageImage[2];

      for (int i = 0; i < 2; i++) {
         int index = i;
         String label = name + (card ? (i == 0 ? "_magenta" : "_cyan") : (i == 0 ? "_left" : "_right"));
         script.action(label + "_look", GAME, 0.0F, (mc, s) -> {
            this.yawOffset = index == 0 ? -3.0F : 3.0F;
            if (card) {
               this.setBackdrop(mc, ((Block)Blocks.CONCRETE.pick(index == 0 ? DyeColor.MAGENTA : DyeColor.CYAN)).defaultBlockState());
            }
         });
         script.waitFor(label + "_scene", GAME, 0.2F, 12.0F, mc -> mc.levelRenderer.hasRenderedAllSections());
         script.action(label + "_arm", GAME, card ? 0.35F : 0.8F, (mc, s) -> {
            this.request = label;
            this.written = false;
            this.shot = null;
         });
         script.waitFor(label + "_readback", GAME, 0.0F, 12.0F, mc -> this.written && this.shot != null);
         script.action(label + "_sample", GAME, 0.0F, (mc, s) -> pair[index] = this.shot);
      }

      return pair;
   }

   private void setBackdrop(Minecraft mc, BlockState color) {
      if (this.backdrop.isEmpty()) {
         Vec3 eye = mc.gameRenderer.mainCamera().position();
         Vector3f at = new Vector3f(this.focus).normalize().mul(2.8F);
         BlockPos center = BlockPos.containing(eye.x + at.x, eye.y + at.y, eye.z + at.z);
         int axis = at.absolute(new Vector3f()).maxComponent();

         for (int u = -3; u <= 3; u++) {
            for (int v = -3; v <= 3; v++) {
               BlockPos pos = switch (axis) {
                  case 0 -> center.offset(0, u, v);
                  case 1 -> center.offset(u, 0, v);
                  default -> center.offset(u, v, 0);
               };
               this.backdrop.put(pos, mc.level.getBlockState(pos));
            }
         }
      }

      for (BlockPos pos : this.backdrop.keySet()) {
         mc.level.setBlock(pos, color, 3);
      }
   }

   private void camera(ComputeCameraAngles event) {
      if (this.aiming && !(this.focus.lengthSquared() < 0.001F)) {
         event.setYaw((float)Math.toDegrees(Math.atan2(-this.focus.x, this.focus.z)) + this.yawOffset);
         event.setPitch((float)(-Math.toDegrees(Math.atan2(this.focus.y, Math.hypot(this.focus.x, this.focus.z)))));
      }
   }

   private void frame(Post event) {
      CloverBookInk.Mesh posed = this.mesh;
      this.mesh = null;
      if (posed != null && this.request != null && this.openMap != null) {
         Minecraft mc = Minecraft.getInstance();
         RenderTarget target = mc.gameRenderer.mainRenderTarget();
         String label = this.request;
         this.request = null;
         CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
         this.shot = new GrimoirePageImage(
            posed,
            mc.gameRenderer.mainCamera().getViewRotationProjectionMatrix(new Matrix4f()),
            target.width,
            target.height,
            aura == null ? 0.0F : aura.strength()
         );
         Path png = this.audit.output().resolve("screenshots").resolve(label + ".png");
         Screenshot.grab(this.audit.output().toFile(), label + ".png", target, 1, message -> mc.execute(() -> {
            this.written = true;
            this.audit.log(label + " capture " + png);
         }));
      }
   }
}
