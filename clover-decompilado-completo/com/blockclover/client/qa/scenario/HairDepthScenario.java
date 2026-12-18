package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderPath;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.customize.CustomizeView;
import com.blockclover.registry.CloverAttachments;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.Submit;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class HairDepthScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> CREATE = CustomizeScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
   private GameType mode;
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private Vec3 cameraEye;
   private float yaw;
   private float pitch;
   private CloverAppearance savedLook;
   private CloverAppearance expected;
   private CameraType camera;
   private int fov;
   private int rendererFailures;
   private int worldFrames;
   private int portraitFrames;
   private boolean hudHidden;

   @Override
   public String description() {
      return "First two hairstyle pages on the creation model, face close-up, E portrait, and rotating near/far world camera";
   }

   @Override
   public long timeoutSeconds() {
      return 720L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      List<String> styles = List.copyOf(Customization.get().fields().get("hairStyle").options().subList(0, 16));
      s.action(
         "stage_flat_and_record_player",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.camera = mc.options.getCameraType();
            this.fov = (Integer)mc.options.fov().get();
            this.hudHidden = mc.gui.hud.isHidden();
            this.rendererFailures = CharacterRenderer.stats().failures();
            HageQa.onServer(
               mc,
               p -> {
                  this.mode = p.gameMode();
                  this.dimension = p.level().dimension();
                  this.home = p.position();
                  this.yaw = p.getYRot();
                  this.pitch = p.getXRot();
                  this.savedLook = (CloverAppearance)p.getExistingDataOrNull(CloverAttachments.PLAYER_APPEARANCE);

                  for (EquipmentSlot slot : List.of(
                     EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
                  )) {
                     this.equipment.put(slot, p.getItemBySlot(slot).copy());
                     p.setItemSlot(slot, ItemStack.EMPTY);
                  }

                  ServerLevel flat = p.level().getServer().overworld();
                  int y = flat.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
                  p.setGameMode(GameType.CREATIVE);
                  return p.teleportTo(flat, 964.5, y, 964.5, Set.of(), 0.0F, 0.0F, true);
               }
            );
            NeoForge.EVENT_BUS.addListener(Post.class, event -> {
               if (mc.player != null && event.getRenderState() instanceof AvatarRenderState state && state.id == mc.player.getId() && this.expected != null) {
                  CharacterRenderer.CharacterLook lookx = (CharacterRenderer.CharacterLook)state.getRenderData(CharacterRenderer.LOOK);
                  if (lookx != null && this.expected.equals(lookx.appearance())) {
                     if (CharacterRenderer.portrait(state)) {
                        this.portraitFrames++;
                     } else {
                        this.worldFrames++;
                     }
                  }
               }
            });
            audit.log("First two pages: " + styles);
         }
      );
      s.waitFor(
         "standing_on_flat",
         GAME,
         0.2F,
         25.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.position().distanceToSqr(964.5, mc.player.getY(), 964.5) < 0.05 && mc.player.onGround()
      );
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.command("clear_sky", GAME, 0.0F, "weather clear");

      for (String style : styles) {
         CloverAppearance look = Customization.get().startingLook().with("hairStyle", style);
         int page = styles.indexOf(style) / 8;
         s.action(style + "_open_creation", GAME, 0.0F, (mc, audit) -> {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }

            mc.gui.setScreen(CustomizeScreen.start());
         });
         s.waitFor(
            style + "_hair_grid_visible", CREATE, 0.0F, 12.0F, mc -> creation(mc).view().layers().stream().anyMatch(layer -> layer.field().equals("hairStyle"))
         );
         s.action(style + "_show_page", CREATE, 0.0F, (mc, audit) -> {
            CustomizeView view = creation(mc).view();
            int current = view.layers().stream().filter(layer -> layer.field().equals("hairStyle")).findFirst().orElseThrow().page();
            if (current != page) {
               view.click("page.hairStyle." + Integer.signum(page - current));
            }
         });
         s.waitFor(
            style + "_cell_visible",
            CREATE,
            0.0F,
            8.0F,
            mc -> creation(mc)
               .view()
               .layers()
               .stream()
               .anyMatch(
                  layer -> layer.page() == page
                     && creation(mc).view().slideOf(layer) == 0
                     && layer.cells().stream().anyMatch(cell -> cell.id().equals("hairStyle." + style))
               )
         );
         s.action(style + "_select_cell", CREATE, 0.0F, (mc, audit) -> creation(mc).view().click("pick.hairStyle." + style));
         s.waitFor(style + "_creation_drawn", CREATE, 0.25F, 45.0F, mc -> creation(mc).drawn() && creation(mc).view().look().equals(look));
         s.capture(style + "_creation_hair", CREATE, 0.5F);
         s.action(style + "_face_tab", CREATE, 0.0F, (mc, audit) -> creation(mc).view().click("tab.face"));
         s.waitFor(style + "_close_drawn", CREATE, 0.0F, 30.0F, mc -> creation(mc).drawn() && Math.abs(creation(mc).view().liveView().cy() - 1.59375) < 0.003);
         s.capture(style + "_creation_close", CREATE, 0.0F);
         s.action(style + "_turn_face", CREATE, 0.0F, (mc, audit) -> creation(mc).view().click("turn.r"));
         s.waitFor(style + "_face_turned", CREATE, 0.0F, 8.0F, mc -> Math.abs(creation(mc).view().liveView().yaw() - 1.0853981633974483) < 0.01);
         s.capture(style + "_creation_close_turned", CREATE, 0.0F);
         s.action(style + "_wear_same_hair", CREATE, 0.0F, (mc, audit) -> {
            mc.gui.setScreen(null);
            this.expected = look;
            HageQa.onServer(mc, p -> CloverAppearances.set(p, look));
         });
         this.world(s, style, "near_front", 14.0, 2.1);
         this.world(s, style, "near_turn", 64.0, 2.1);
         this.world(s, style, "near_turn_detail", 64.65, 2.1);
         this.world(s, style, "far_turn", 64.0, 9.0);
         s.action(style + "_press_E", GAME, 0.0F, (mc, audit) -> {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if (mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }

            CloverClientConfig.clearFramingPreview();
            this.portraitFrames = 0;
            ClientAudit.Script.tapKey(mc, mc.options.keyInventory);
         });
         s.waitFor(style + "_E_drew_selected_hair", SHEET, 0.25F, 12.0F, mc -> this.portraitFrames >= 2);
         s.capture(style + "_E", SHEET, 0.3F);
         s.capture(style + "_E_second_frame", SHEET, 0.65F);
         if (style.equals(styles.getFirst())) {
            s.check("E_owns_its_depth_buffer", SHEET, 0.0F, HairDepthScenario::portraitOwnsDepth);
         }

         s.key(style + "_close_E", SHEET, 0.0F, 69);
      }

      s.check("renderer_failure_count_unchanged", GAME, 0.0F, mc -> CharacterRenderer.stats().failures() == this.rendererFailures);
      s.action("restore_player_and_view", GAME, 0.0F, (mc, audit) -> {
         this.expected = null;
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.camera);
         mc.options.fov().set(this.fov);
         if (mc.gui.hud.isHidden() != this.hudHidden) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            if (this.savedLook == null) {
               CloverAppearances.reset(p);
            } else {
               CloverAppearances.set(p, this.savedLook);
            }

            this.equipment.forEach(p::setItemSlot);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(GAME, 0.0F);
   }

   private static CustomizeScreen creation(Minecraft mc) {
      return (CustomizeScreen)mc.gui.screen();
   }

   private static boolean portraitOwnsDepth(Minecraft mc) {
      CharacterRenderPath path = CharacterRenderPath.get();
      CharacterRenderMode mode = CharacterRenderMode.get();

      try {
         CharacterRenderPath.set(CharacterRenderPath.PACKED);
         CharacterRenderMode.set(CharacterRenderMode.FULL_OUTLINE);
         AvatarRenderer<AbstractClientPlayer> renderer = mc.getEntityRenderDispatcher().getPlayerRenderer(mc.player);

         for (boolean portrait : List.of(false, true)) {
            AvatarRenderState state = portrait
               ? CharacterRenderer.guiPreview(() -> (AvatarRenderState)renderer.createRenderState(mc.player, 1.0F))
               : (AvatarRenderState)renderer.createRenderState(mc.player, 1.0F);
            if (state.getRenderData(CharacterRenderer.LOOK) == null) {
               return false;
            }

            SubmitNodeStorage submits = new SubmitNodeStorage();
            renderer.submit(state, new PoseStack(), submits, new CameraRenderState());
            HashSet<Identifier> pipelines = new HashSet<>();
            ObjectIterator depth = submits.getSubmitsPerOrder().values().iterator();

            while (depth.hasNext()) {
               SubmitNodeCollection order = (SubmitNodeCollection)depth.next();
               order.solid.sortInto((node, ordered) -> {
                  if (node instanceof Submit<?> model) {
                     pipelines.add(model.renderType().pipeline().getLocation());
                  }
               });
            }

            boolean depthx = pipelines.remove(BlockClover.id("pipeline/character_outline_depth"));
            boolean expectDepth = !portrait && !CharacterOutline.shaderPackInUse();
            if (pipelines.isEmpty() || depthx != expectDepth) {
               return false;
            }
         }

         return true;
      } finally {
         CharacterRenderMode.set(mode);
         CharacterRenderPath.set(path);
      }
   }

   private void world(ClientAudit.Script s, String style, String view, double degrees, double distance) {
      String id = style + "_world_" + view;
      s.action(id + "_camera", GAME, 0.0F, (mc, audit) -> {
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         double a = Math.toRadians(degrees);
         Vec3 center = mc.player.position().add(0.0, distance < 3.0 ? 1.68 : 1.05, 0.0);
         Vec3 at = center.add(distance * Math.sin(a), distance * 0.13, distance * Math.cos(a));
         Vec3 aim = center.subtract(at);
         float lookYaw = (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
         float lookPitch = (float)(-Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())));
         ArmorStand eye = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         eye.snapTo(at.x, at.y - eye.getEyeHeight(), at.z, lookYaw, lookPitch);
         eye.setYHeadRot(lookYaw);
         this.cameraEye = at;
         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         mc.options.fov().set(35);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.setCameraEntity(eye);
         this.worldFrames = 0;
      });
      s.waitFor(
         id + "_player_drawn",
         GAME,
         0.0F,
         15.0F,
         mc -> {
            Vec3 eye = mc.gameRenderer.mainCamera().position();
            if (this.worldFrames >= 3
               && mc.options.getCameraType().isFirstPerson()
               && !(eye.distanceToSqr(this.cameraEye) >= 0.0025)
               && this.expected.equals(ClientAppearances.effective(mc.player.getUUID()))) {
               int tier = CharacterRenderer.drawnTier(mc.player.getId());
               s.log(id + " camera=" + eye + " tier=" + tier + " packed=" + CharacterRenderer.isPacked(this.expected, tier));
               return true;
            } else {
               return false;
            }
         }
      );
      s.capture(id, GAME, 0.0F);
   }
}
