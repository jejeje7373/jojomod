package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.network.GhostLookPayload;
import com.blockclover.network.GhostPosePayload;
import com.blockclover.quest.QuestQa;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;

public final class PersonalFightGhostFillScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double LANE = -200.5;
   private static final double ROW = -202.0;
   private static final double[] COLUMN = new double[]{147.3, 149.0, 150.7};
   private static final float[] TURN = new float[]{-28.0F, 0.0F, 28.0F};
   private static final int FIRST = -81900;
   private final Consumer<Post> gait = this::step;
   private final Map<Integer, Float> opacity = new ConcurrentHashMap<>();
   private FightMotionCapture movie;
   private UUID owner;
   private List<CloverAppearance> looks = List.of();
   private CameraType originalView;
   private int originalFov;
   private boolean originalHud;
   private volatile boolean fighting;
   private volatile boolean sampling;

   @Override
   public String description() {
      return "Ghost fill before and after on Tower Lane: three looks, standing and stepping, day and night";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.2F, 45.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      s.action("hage", GAME, 0.0F, (mc, audit) -> {
         this.originalView = mc.options.getCameraType();
         this.originalFov = (Integer)mc.options.fov().get();
         this.originalHud = mc.gui.hud.isHidden();
         if (!this.originalHud) {
            mc.gui.hud.toggle();
         }

         mc.options.fov().set(64);
         boolean shaders = CharacterOutline.shaderPackInUse();
         if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SHADERS_ENABLED")) != shaders) {
            throw new IllegalStateException("Unexpected shader state " + shaders);
         } else {
            audit.log("Native shader pack active = " + shaders);
            this.movie = new FightMotionCapture(audit);
            HageQa.onServer(mc, p -> QuestQa.goTo(p, "lane"));
         }
      });
      s.waitFor("terrain_ready", GAME, 0.0F, 45.0F, HageQa.settled(147.0, -200.5, 4));
      s.command("hold_time", GAME, 0.0F, "gamerule advance_time false");
      s.command("hold_weather", GAME, 0.0F, "weather clear 1000000");
      s.action(
         "three_visitors",
         GAME,
         0.0F,
         (mc, audit) -> {
            CloverTaskCamera.setQaAllowFirstPerson(true);
            this.looks = List.of(
               look("back_braid", "hage_linen_apron", "elf_ears_long", "squad_crimson_lion"),
               look("tied_back", "hage_slate_shawl", "witch_hat_midnight", "squad_black_bulls"),
               look("tousled_crop", "hage_ochre_jerkin", "devil_horns_tall_black", "none")
            );
            ClientFightGroups.observeGhostOpacity(this.opacity::put);
            HageQa.onServer(mc, p -> {
               this.owner = p.getUUID();

               for (int i = 0; i < this.looks.size(); i++) {
                  PacketDistributor.sendToPlayer(p, new GhostLookPayload(-81900 - i, GhostLookPayload.key(this.looks.get(i)), 1.0F), new CustomPacketPayload[0]);
               }

               return null;
            });
            NeoForge.EVENT_BUS.addListener(Post.class, this.gait);
            this.sampling = true;
         }
      );
      s.waitFor(
         "received_three_shapes", GAME, 0.3F, 60.0F, mc -> ClientFightGroups.hasGhost(-81902) && this.looks.stream().allMatch(CharacterRenderer::request)
      );

      for (boolean night : List.of(false, true)) {
         String light = night ? "night" : "day";
         s.command(light + "_clock", GAME, 0.0F, night ? "time set midnight" : "time set noon");
         s.action(light + "_story_clock", GAME, 0.0F, (mc, audit) -> HageQa.personalHour(mc, night ? 0 : 12));

         for (boolean stepping : List.of(false, true)) {
            for (boolean before : List.of(true, false)) {
               String name = light + (stepping ? "_fighting" : "_standing") + (before ? "_before" : "_after");
               s.action(name + "_fill", GAME, 0.0F, (mc, audit) -> {
                  this.fighting = stepping;
                  ClientFightGroups.flatGhostFillForCapture(before);
               });
               this.shot(s, name + "_front", 149.0, -198.6, 180.0F, 2.0F, false, before);
               this.shot(s, name + "_shoulder", 150.0, -200.1, 180.0F, 3.0F, true, before);
               this.shot(s, name + "_side", 153.2, -199.6, 120.0F, 3.0F, false, before);
            }
         }
      }

      s.action("stop_recording", GAME, 0.0F, (mc, audit) -> {
         this.sampling = false;
         this.movie.stop();
      });
      s.waitFor("frames_written", GAME, 0.0F, 45.0F, mc -> this.movie.flushed());
      s.action("save_timing", GAME, 0.0F, (mc, audit) -> this.movie.save());
      s.done(GAME, 0.2F);
   }

   private void shot(ClientAudit.Script s, String name, double x, double z, float yaw, float pitch, boolean shoulder, boolean before) {
      s.action(name + "_camera", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(shoulder ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         this.movie.expectView(shoulder);
         HageQa.onServer(mc, p -> {
            p.teleportTo(p.level(), x, ground(p.level(), x, z).y, z, Set.of(), yaw, pitch, true);
            return null;
         });
      });
      s.waitFor(name + "_settled", GAME, 0.35F, 15.0F, mc -> Math.abs(mc.player.getX() - x) < 0.4 && this.movie.viewSettled());
      s.action(name + "_exposure", GAME, 2.5F, (mc, audit) -> {});
      s.action(name + "_begin", GAME, 0.1F, (mc, audit) -> {
         this.opacity.clear();
         this.movie.start(name);
      });
      s.capture(name, GAME, 0.7F);
      s.waitFor(name + "_motion_interval", GAME, 0.0F, 12.0F, mc -> this.movie.hasMotionInterval());
      s.check(
         name + "_fill_alpha",
         GAME,
         0.0F,
         mc -> this.opacity.size() == 3
            && this.opacity.values().stream().allMatch(a -> a > 0.0F)
            && this.opacity.values().stream().max(Float::compare).get() > 0.2F != before
      );
      s.action(name + "_end", GAME, 0.0F, (mc, audit) -> {
         audit.log(name + " fill alpha = " + this.opacity);
         this.movie.stop();
      });
   }

   private static CloverAppearance look(String hair, String outfit, String race, String robe) {
      return CloverAppearanceRules.defaults().with("hairStyle", hair).with("outfit", outfit).with("raceMark", race).with("squadRobe", robe);
   }

   private void step(Post event) {
      if (this.sampling && this.owner != null) {
         ServerPlayer viewer = event.getServer().getPlayerList().getPlayer(this.owner);
         if (viewer != null && (viewer.tickCount & 1) == 0) {
            for (int i = 0; i < COLUMN.length; i++) {
               double angle = Math.toRadians(TURN[i]);
               double reach = this.fighting ? Math.sin(viewer.tickCount * 0.065 + i * 1.7) * 0.5 : 0.0;
               Vec3 feet = ground(viewer.level(), COLUMN[i], -202.0).add(-Math.sin(angle) * reach, 0.0, Math.cos(angle) * reach);
               PacketDistributor.sendToPlayer(viewer, new GhostPosePayload(-81900 - i, feet, TURN[i], this.fighting, false, false), new CustomPacketPayload[0]);
            }
         }
      }
   }

   private static Vec3 ground(ServerLevel level, double x, double z) {
      return new Vec3(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(z)), z);
   }

   @Override
   public void cleanup(Minecraft mc) {
      this.sampling = false;
      if (this.movie != null) {
         this.movie.close();
      }

      NeoForge.EVENT_BUS.unregister(this.gait);
      ClientFightGroups.flatGhostFillForCapture(false);
      ClientFightGroups.observeGhostOpacity(null);

      for (int i = 0; i < 3; i++) {
         ClientFightGroups.ghost(-81900 - i, Vec3.ZERO, 0.0F, false, false, true);
      }

      if (this.originalView != null) {
         mc.options.setCameraType(this.originalView);
         mc.options.fov().set(this.originalFov);
         if (mc.gui.hud.isHidden() != this.originalHud) {
            mc.gui.hud.toggle();
         }

         CloverTaskCamera.setQaAllowFirstPerson(false);
      }
   }
}
