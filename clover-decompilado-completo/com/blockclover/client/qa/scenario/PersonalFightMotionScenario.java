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
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.encounter.FightGroups;
import com.blockclover.network.GhostLookPayload;
import com.blockclover.network.GhostPosePayload;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestActionPayload;
import com.blockclover.quest.QuestQa;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;

public final class PersonalFightMotionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double LANE = -200.5;
   private static final int FIRST = -81900;
   private final Consumer<Post> gait = this::walk;
   private FightMotionCapture movie;
   private UUID owner;
   private int boss;
   private List<CloverAppearance> looks = List.of();
   private Vec3[] marks;
   private CameraType originalView;
   private int originalFov;
   private boolean originalHud;
   private GameType previousGameMode;
   private ItemStack previousBeltItem;
   private boolean stepping;
   private long walkStart;
   private Vec3 alternateStart;
   private Vec3 bossFeet;
   private volatile boolean sampling;

   @Override
   public String description() {
      return "Tower Lane crossing, ghost shapes and mana under day and night lighting";
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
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
      s.action(
         "real_private_boss",
         GAME,
         0.0F,
         (mc, audit) -> {
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            this.looks = List.of(
               look("back_braid", "hage_linen_apron", "elf_ears_long", "squad_crimson_lion"),
               look("tied_back", "hage_slate_shawl", "witch_hat_midnight", "squad_black_bulls"),
               look("tousled_crop", "hage_ochre_jerkin", "devil_horns_tall_black", "none")
            );
            HageQa.onServer(
               mc,
               p -> {
                  this.owner = p.getUUID();
                  stage(p, 129.0, -200.5, -90.0F, 0.0F);
                  CloverPerson actor = CloverNpcs.spawnPerson(p.level(), "", ground(p.level(), 161.5, -200.5), 90.0F, true);
                  if (actor == null) {
                     throw new IllegalStateException("Missing native boss");
                  } else {
                     actor.setLook("revchi");
                     actor.setNoAi(true);
                     this.bossFeet = actor.position();
                     this.boss = actor.getId();
                     FightGroups.claimBoss(actor, p);
                     this.marks = new Vec3[]{ground(p.level(), 148.0, -202.0), ground(p.level(), 149.0, -200.5), ground(p.level(), 148.0, -198.85)};

                     for (int i = 0; i < this.looks.size(); i++) {
                        PacketDistributor.sendToPlayer(
                           p, new GhostLookPayload(-81900 - i, GhostLookPayload.key(this.looks.get(i)), 1.0F), new CustomPacketPayload[0]
                        );
                     }

                     return null;
                  }
               }
            );
            NeoForge.EVENT_BUS.addListener(Post.class, this.gait);
            this.sampling = true;
         }
      );
      s.waitFor(
         "received_gate_and_three_shapes",
         GAME,
         0.3F,
         60.0F,
         mc -> ClientFightGroups.hasArena() && ClientFightGroups.hasGhost(-81902) && this.looks.stream().allMatch(CharacterRenderer::request)
      );

      for (boolean night : List.of(false, true)) {
         String light = night ? "night" : "day";
         s.command(light + "_clock", GAME, 0.0F, night ? "time set midnight" : "time set noon");
         s.action(light + "_story_clock", GAME, 0.0F, (mc, audit) -> HageQa.personalHour(mc, night ? 0 : 12));

         for (boolean previous : List.of(true, false)) {
            String version = light + (previous ? "_previous" : "_current");
            this.crossing(s, version, previous, false);
            this.shot(s, version + "_three_looks", 142.4, -200.5, -90.0F, 4.0F, false);
            this.shot(s, version + "_edge", 138.4, -203.7, -6.0F, -7.0F, false);
            this.shot(s, version + "_grazing", 139.9, -204.8, 29.0F, -6.0F, false);
            this.shot(s, version + "_shoulder", 150.7, -200.5, -90.0F, 3.0F, true);
            this.shot(s, version + "_target", 156.0, -200.2, 90.0F, 3.0F, false);
         }
      }

      s.action("second_entrance", GAME, 0.2F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.movie.expectView(false);
         HageQa.onServer(mc, p -> {
            for (int degrees : new int[]{0, 90, 180, 45, 135, -155, -25}) {
               double angle = Math.toRadians(degrees);
               Vec3 direction = new Vec3(Math.sin(angle), 0.0, Math.cos(angle));
               Vec3 near = this.bossFeet.add(direction.scale(20.0));
               double floor = ground(p.level(), near.x, near.z).y;
               boolean walkable = Math.abs(floor - this.bossFeet.y) < 3.0;

               for (int radius = 21; walkable && radius <= 32; radius++) {
                  Vec3 point = this.bossFeet.add(direction.scale(radius));
                  double height = ground(p.level(), point.x, point.z).y;
                  walkable = Math.abs(floor - height) < 0.6;
                  floor = height;
               }

               if (walkable) {
                  this.alternateStart = this.bossFeet.add(direction.scale(32.0));
                  float yaw = (float)Math.toDegrees(Math.atan2(direction.x, -direction.z));
                  stage(p, this.alternateStart.x, this.alternateStart.z, yaw, 3.0F);
                  return null;
               }
            }

            throw new IllegalStateException("No second walkable approach to the Hage encounter");
         });
      });
      s.waitFor(
         "second_entrance_ready",
         GAME,
         1.4F,
         15.0F,
         mc -> mc.player.position().subtract(this.alternateStart).horizontalDistanceSqr() < 0.5 && ClientFightGroups.hasArena() && this.movie.viewSettled()
      );
      s.action("second_entrance_walk", GAME, 0.1F, (mc, audit) -> {
         this.walkStart = mc.level.getGameTime();
         this.movie.start("night_current_second_entrance");
         mc.options.keyUp.setDown(true);
         this.stepping = true;
      });
      s.waitFor(
         "second_entrance_inside",
         GAME,
         0.2F,
         20.0F,
         mc -> mc.player.position().subtract(this.bossFeet).horizontalDistanceSqr() < Math.pow(22.0, 2.0)
            && ClientFightGroups.crossedEntranceSince(this.walkStart)
      );
      s.action("second_entrance_admission", GAME, 0.4F, (mc, audit) -> {
         mc.options.keyUp.setDown(false);
         this.stepping = false;
         if (!HageQa.onServer(mc, FightGroups::inPrivateArena)) {
            throw new IllegalStateException("Second entrance did not admit the player");
         }
      });
      s.action("hud_scene", GAME, 0.0F, (mc, audit) -> {
         this.movie.stop();
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            this.previousGameMode = p.gameMode.getGameModeForPlayer();
            this.previousBeltItem = p.getInventory().getItem(4).copy();
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().setItem(4, new ItemStack(Items.BREAD, 3));
            if (!QuestQa.start(p, "prelude/m1")) {
               throw new IllegalStateException("Missing Hage journal objective");
            } else {
               return null;
            }
         });
         ClientPacketDistributor.sendToServer(new QuestActionPayload(1, "prelude/m1"), new CustomPacketPayload[0]);
      });
      s.waitFor("hud_journal_ready", ClientAudit.AnyScreen.class, 0.3F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         return mc.gui.screen() == null && QuestUiQa.trackerShown();
      });

      for (boolean night : List.of(false, true)) {
         String version = (night ? "night" : "day") + "_current_hud";
         s.command(version + "_clock", GAME, 0.0F, night ? "time set midnight" : "time set noon");
         s.action(version + "_story_clock", GAME, 0.0F, (mc, audit) -> HageQa.personalHour(mc, night ? 0 : 12));
         this.crossing(s, version, false, true);
      }

      s.action("stop_recording", GAME, 0.0F, (mc, audit) -> {
         this.sampling = false;
         this.movie.stop();
      });
      s.waitFor("frames_written", GAME, 0.0F, 45.0F, mc -> this.movie.flushed());
      s.action("save_timing", GAME, 0.0F, (mc, audit) -> this.movie.save());
      s.done(GAME, 0.2F);
   }

   private void crossing(ClientAudit.Script s, String version, boolean previous, boolean hud) {
      s.action(version + "_start_outside", GAME, 0.3F, (mc, audit) -> {
         ClientFightGroups.previousPresentationForCapture(previous);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.movie.expectView(false);
         HageQa.onServer(mc, p -> {
            stage(p, 130.0, -200.5, -90.0F, 0.0F);
            return null;
         });
      });
      s.waitFor(version + "_outside", GAME, 0.5F, 25.0F, mc -> mc.player.getX() < 131.0 && ClientFightGroups.hasArena() && this.movie.viewSettled());
      long[] initialDraws = new long[3];
      if (hud) {
         s.waitFor(version + "_hud_visible", GAME, 0.2F, 15.0F, mc -> BaseBar.shown() && QuestUiQa.trackerShown() && CloverHudLayers.paintedVitals() != null);
      }

      s.action(version + "_walk", GAME, 0.1F, (mc, audit) -> {
         if (hud) {
            System.arraycopy(CloverHudLayers.DRAWS, 0, initialDraws, 0, 3);
         }

         this.walkStart = mc.level.getGameTime();
         this.movie.start(version + "_crossing");
         mc.options.keyUp.setDown(true);
         this.stepping = true;
      });
      s.waitFor(version + "_through", GAME, 0.1F, 18.0F, mc -> mc.player.getX() > 141.0);
      s.action(version + "_show_inside", GAME, 0.25F, (mc, audit) -> {
         mc.options.keyUp.setDown(false);
         this.stepping = false;
         if (!previous && !ClientFightGroups.crossedEntranceSince(this.walkStart)) {
            throw new IllegalStateException("The viewer passed the radius without crossing a fitted seal");
         } else {
            HageQa.onServer(mc, p -> {
               if (!FightGroups.inPrivateArena(p)) {
                  throw new IllegalStateException("Server did not admit the viewer");
               } else {
                  return null;
               }
            });
         }
      });
      if (hud) {
         s.check(
            version + "_hud_drawn_through_crossing",
            GAME,
            0.4F,
            mc -> !mc.gui.hud.isHidden()
               && BaseBar.shown()
               && QuestUiQa.trackerShown()
               && CloverHudLayers.DRAWS[0] - initialDraws[0] >= 10L
               && CloverHudLayers.DRAWS[1] - initialDraws[1] >= 10L
               && CloverHudLayers.DRAWS[2] - initialDraws[2] >= 10L
         );
      }

      s.action(version + "_finish_walk", GAME, 0.8F, (mc, audit) -> this.movie.stop());
   }

   private void shot(ClientAudit.Script s, String name, double x, double z, float yaw, float pitch, boolean shoulder) {
      s.action(name + "_camera", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(shoulder ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         this.movie.expectView(shoulder);
         HageQa.onServer(mc, p -> {
            stage(p, x, z, yaw, pitch);
            return null;
         });
      });
      s.waitFor(name + "_settled", GAME, 0.35F, 15.0F, mc -> Math.abs(mc.player.getX() - x) < 0.4 && this.movie.viewSettled());
      if (shoulder) {
         s.waitFor(name + "_near_visitor", GAME, 0.0F, 8.0F, mc -> nearestVisitor(mc) < 2.5 && ClientFightGroups.drewGhostAndBarrier());
      }

      s.action(name + "_begin", GAME, 0.1F, (mc, audit) -> {
         if (shoulder) {
            audit.log(name + " nearest ghost to shoulder camera = " + nearestVisitor(mc) + " blocks");
         }

         this.movie.start(name);
      });
      s.capture(name, GAME, 0.7F);
      s.waitFor(name + "_motion_interval", GAME, 0.0F, 12.0F, mc -> this.movie.hasMotionInterval());
      s.action(name + "_end", GAME, 0.0F, (mc, audit) -> this.movie.stop());
   }

   private static double nearestVisitor(Minecraft mc) {
      Vec3 camera = mc.gameRenderer.mainCamera().position();
      double tick = (float)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      return Math.min(
         ClientFightGroups.ghostDistance(-81900, camera, tick),
         Math.min(ClientFightGroups.ghostDistance(-81901, camera, tick), ClientFightGroups.ghostDistance(-81902, camera, tick))
      );
   }

   private static CloverAppearance look(String hair, String outfit, String race, String robe) {
      return CloverAppearanceRules.defaults().with("hairStyle", hair).with("outfit", outfit).with("raceMark", race).with("squadRobe", robe);
   }

   private void walk(Post event) {
      if (this.sampling && this.owner != null) {
         ServerPlayer viewer = event.getServer().getPlayerList().getPlayer(this.owner);
         if (viewer != null && (viewer.tickCount & 1) == 0) {
            for (int i = 0; i < this.marks.length; i++) {
               double phase = viewer.tickCount * 0.065 + i * 1.7;
               Vec3 feet = this.marks[i].add(Math.sin(phase) * 0.72, 0.0, 0.0);
               PacketDistributor.sendToPlayer(
                  viewer, new GhostPosePayload(-81900 - i, feet, Math.cos(phase) < 0.0 ? 90.0F : -90.0F, true, false, false), new CustomPacketPayload[0]
               );
            }
         }
      }
   }

   private static Vec3 ground(ServerLevel level, double x, double z) {
      return new Vec3(x, level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(z)), z);
   }

   private static void stage(ServerPlayer p, double x, double z, float yaw, float pitch) {
      p.teleportTo(p.level(), x, ground(p.level(), x, z).y, z, Set.of(), yaw, pitch, true);
   }

   @Override
   public void cleanup(Minecraft mc) {
      this.sampling = false;
      if (this.stepping) {
         mc.options.keyUp.setDown(false);
      }

      if (this.movie != null) {
         this.movie.close();
      }

      NeoForge.EVENT_BUS.unregister(this.gait);
      ClientFightGroups.previousPresentationForCapture(false);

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

      if (mc.getSingleplayerServer() != null && mc.level != null) {
         ServerLevel level = mc.getSingleplayerServer().getLevel(mc.level.dimension());
         if (level != null) {
            level.getServer().execute(() -> {
               Entity actor = level.getEntity(this.boss);
               if (actor != null) {
                  actor.discard();
               }

               ServerPlayer player = this.owner == null ? null : level.getServer().getPlayerList().getPlayer(this.owner);
               if (player != null && this.previousGameMode != null) {
                  player.setGameMode(this.previousGameMode);
                  player.getInventory().setItem(4, this.previousBeltItem);
               }
            });
         }
      }
   }
}
