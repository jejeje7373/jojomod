package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearances;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.joml.Vector3f;

public final class GrimoireHipScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X = 964;
   private static final int Z = 964;
   private final GameProfile profile = new GameProfile(UUID.randomUUID(), "CloverBookQA");
   private final List<Double> transition = new ArrayList<>();
   private final List<Double> movingError = new ArrayList<>();
   private CloverBookFloatRenderer.MotionSample local;
   private CloverBookFloatRenderer.MotionSample remote;
   private CloverBookFloatRenderer.MotionSample frameBook;
   private Vec3 expectedHip;
   private Vec3 home;
   private Vec3 walkStart;
   private String measuring = "";
   private int peerId = -1;
   private int frameLocalDraws;
   private int duplicateFrames;
   private int hiddenFrames;
   private int hiddenSubmissions;
   private FakePlayer serverPeer;
   private CompoundTag reconnectData;
   private boolean firstHidden;
   private boolean watching;
   private boolean savedBattle;
   private boolean flying;
   private ItemStack item;
   private CloverPlayerGrimoire books;
   private CameraType camera;
   private GameType mode;
   private ResourceKey<Level> dimension;
   private float yaw;
   private float pitch;
   private int fov;
   private double mana;

   @Override
   public String description() {
      return "A bound grimoire closes on the articulated hip, draws through the combat key, casts, and travels with its owner";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.command("day", GAME, 0.2F, "time set noon");
      s.action("bind_magna_with_pickaxe_selected", GAME, 0.2F, this::stage);
      s.waitFor(
         "bound_and_closed_on_waist",
         GAME,
         0.4F,
         10.0F,
         mc -> closed(this.local, "magna") && mc.player.onGround() && mc.player.getMainHandItem().is(Items.IRON_PICKAXE)
      );
      s.capture("earned_closed_book_f5", GAME, 0.3F);
      s.action("inspect_standing_cover_from_worn_side", GAME, 0.0F, (mc, a) -> sideCamera(mc, this.local, 0.0F));
      s.capture("closed_grimoire_standing_side", GAME, 0.3F);
      s.action("inspect_standing_cover_front_edge", GAME, 0.0F, (mc, a) -> sideCamera(mc, this.local, 28.0F));
      s.capture("closed_grimoire_standing_three_quarter", GAME, 0.15F);
      s.action("return_to_owner_f5", GAME, 0.0F, (mc, a) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.action("walk_with_holstered_grimoire", GAME, 0.0F, (mc, a) -> {
         this.measuring = "walk";
         this.movingError.clear();
         this.walkStart = mc.player.position();
         mc.options.keyUp.setDown(true);
      });
      s.waitFor(
         "walk_moves_the_hip_attachment",
         GAME,
         0.2F,
         6.0F,
         mc -> this.movingError.size() >= 6 && mc.player.position().distanceTo(this.walkStart) > 1.0 && closed(this.local, "magna")
      );
      s.capture("closed_book_walking_f5", GAME, 0.1F);
      s.action("measure_walk_and_crouch", GAME, 0.0F, (mc, a) -> {
         this.checkHip(a, "walking");
         this.measuring = "crouch";
         this.movingError.clear();
         mc.options.keyUp.setDown(false);
         mc.options.keyShift.setDown(true);
         mc.player.setYRot(115.0F);
         mc.player.setYHeadRot(115.0F);
      });
      s.waitFor(
         "turned_and_crouched_on_native_rig",
         GAME,
         0.6F,
         6.0F,
         mc -> mc.player.isCrouching() && Math.abs(mc.player.yBodyRot) > 35.0F && this.movingError.size() >= 8 && closed(this.local, "magna")
      );
      s.action("inspect_hip_from_the_side", GAME, 0.0F, (mc, a) -> {
         this.checkHip(a, "turning_and_crouching");
         this.measuring = "";
         sideCamera(mc, this.local, 0.0F);
      });
      s.capture("closed_grimoire_crouched_side", GAME, 0.4F);
      s.action("ordinary_first_person_view", GAME, 0.0F, (mc, a) -> {
         mc.options.keyShift.setDown(false);
         mc.setCameraEntity(mc.player);
         mc.player.setXRot(0.0F);
         mc.player.xRotO = 0.0F;
         mc.options.fov().set(75);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.firstHidden = true;
      });
      s.waitFor("only_ordinary_hands_in_first_person", GAME, 0.7F, 4.0F, mc -> this.hiddenFrames >= 4);
      s.capture("holstered_first_person", GAME, 0.0F);
      s.action(
         "draw_bound_book_with_combat_key",
         GAME,
         0.0F,
         (mc, a) -> {
            HageQa.result(
               a,
               "no_floating_book_in_calm_first_person",
               this.hiddenFrames >= 4 && this.hiddenSubmissions == 0,
               this.hiddenFrames + " rendered frames, " + this.hiddenSubmissions + " book submissions"
            );
            this.firstHidden = false;
            this.measuring = "draw";
            this.transition.clear();
            this.local = null;
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      );
      s.waitFor(
         "first_person_book_deployed_and_move_slots_open",
         GAME,
         0.3F,
         10.0F,
         mc -> opened(this.local, "magna") && this.local.firstPerson() && BattleMode.bookBar() && BattleMode.bar() != null && BattleMode.bar().open() >= 6
      );
      s.capture("opened_grimoire_first_person", GAME, 0.15F);
      s.action("check_opening_and_return_f5", GAME, 0.0F, (mc, a) -> {
         this.checkTransition(a, "combat_draw", true);
         HageQa.result(a, "server_accepted_battle_key", HageQa.onServer(mc, CloverMeleeCombo::bookBattle), "owner carry state");
         this.measuring = "";
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.fov().set(58);
      });
      s.waitFor("same_open_book_in_f5", GAME, 0.2F, 4.0F, mc -> opened(this.local, "magna") && !this.local.firstPerson());
      s.capture("deployed_grimoire_f5", GAME, 0.15F);
      s.action("cast_real_fireball_page", GAME, 0.0F, (mc, a) -> HageQa.castPage(mc, "magna_exploding_fireball"));
      s.waitFor(
         "earned_edition_uses_its_cast_and_glow",
         GAME,
         0.0F,
         5.0F,
         mc -> {
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            return cast != null
               && "magna_exploding_fireball".equals(cast.moveId())
               && opened(this.local, "magna")
               && CloverBookAura.lastDrawn(mc.player.getId()) != null;
         }
      );
      s.capture("magna_bound_edition_cast", GAME, 0.0F);
      s.waitFor("page_finished", GAME, 0.1F, 9.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      s.action("holster_with_same_combat_binding", GAME, 0.0F, (mc, a) -> {
         this.measuring = "stow";
         this.transition.clear();
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      s.waitFor("closed_again_at_hip", GAME, 0.1F, 6.0F, mc -> !BattleMode.on() && closed(this.local, "magna"));
      s.action("check_stowing", GAME, 0.0F, (mc, a) -> {
         this.checkTransition(a, "combat_stow", false);
         this.measuring = "";
         HageQa.result(a, "exactly_one_world_book_each_frame", this.duplicateFrames == 0, this.duplicateFrames + " duplicate frames");
      });
      s.action("open_e", GAME, 0.0F, (mc, a) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor("same_bound_edition_in_e", CloverStatSheetScreen.class, 0.2F, 6.0F, mc -> "magna".equals(((CloverStatSheetScreen)mc.gui.screen()).drawnBook()));
      s.capture("bound_grimoire_in_e", CloverStatSheetScreen.class, 0.2F);
      s.key("close_e", CloverStatSheetScreen.class, 0.1F, 69);
      this.remote(s);
      s.action("hold_creative_book_with_no_bound_edition", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.CREATIVE);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
         p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CloverPlayerGrimoire.stack(CloverGrimoires.book("noelle")).getItem()));
         return null;
      }));
      s.waitFor("creative_edition_holsters_too", GAME, 0.4F, 6.0F, mc -> closed(this.local, "noelle") && CloverPlayerGrimoire.owned(mc.player) == null);
      s.action("restore_original_player", GAME, 0.0F, this::restore);
      s.done(GAME, 0.2F);
   }

   private void remote(ClientAudit.Script s) {
      s.action("track_remote_bound_book_owner", GAME, 0.0F, (mc, a) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.player.setYRot(0.0F);
         mc.player.yRotO = 0.0F;
         mc.player.setXRot(7.0F);
         this.peerId = HageQa.onServer(mc, p -> this.spawnPeer(p, false));
      });
      s.waitFor(
         "tracker_draws_closed_noelle_book",
         GAME,
         0.3F,
         8.0F,
         mc -> closed(this.remote, "noelle")
            && "yuno_golden_dawn".equals(ClientAppearances.effective(this.profile.id()).outfit())
            && CharacterRenderer.isReady(ClientAppearances.effective(this.profile.id()))
      );
      s.action("inspect_golden_dawn_worn_side", GAME, 0.0F, (mc, a) -> sideCamera(mc, this.remote, 0.0F));
      s.capture("tracked_player_hip", GAME, 0.15F);
      s.action("golden_dawn_three_quarter", GAME, 0.0F, (mc, a) -> sideCamera(mc, this.remote, -30.0F));
      s.capture("golden_dawn_worn_side", GAME, 0.15F);
      s.action("resume_owner_witness_view", GAME, 0.0F, (mc, a) -> mc.setCameraEntity(mc.player));
      s.check("golden_dawn_holder_uses_physical_right_hip", GAME, 0.0F, mc -> {
         LivingEntity person = (LivingEntity)mc.level.getEntity(this.peerId);
         if (person != null && this.remote != null) {
            Vec3 hip = this.remote.anchor().subtract(this.remote.feet()).yRot((float)Math.toRadians(person.yBodyRot - 180.0F));
            s.log("Tracked outfit hip in character axes " + hip);
            return hip.x > 0.15 && hip.y > 0.5 && hip.y < 1.2;
         } else {
            return false;
         }
      });
      s.action("remote_player_accepts_combat", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMeleeCombo.bookBattle(this.serverPeer, true);
         return null;
      }));
      s.waitFor("remote_deploys_while_local_is_calm", GAME, 0.2F, 6.0F, mc -> opened(this.remote, "noelle") && !BattleMode.on());
      s.capture("tracked_player_deployed", GAME, 0.15F);
      s.action("remote_player_exits_combat", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMeleeCombo.bookBattle(this.serverPeer, false);
         return null;
      }));
      s.waitFor("tracker_sees_remote_reholster", GAME, 0.2F, 6.0F, mc -> closed(this.remote, "noelle"));
      s.action("save_and_remove_remote_player", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMeleeCombo.bookBattle(this.serverPeer, true);
         TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, p.registryAccess());
         this.serverPeer.saveWithoutId(out);
         this.reconnectData = out.buildResult();
         this.removePeer(p);
         return null;
      }));
      s.waitFor("remote_untracked", GAME, 0.0F, 6.0F, mc -> mc.level.getEntity(this.peerId) == null);
      s.action("same_remote_profile_logs_back_in", GAME, 0.0F, (mc, a) -> {
         this.remote = null;
         this.peerId = HageQa.onServer(mc, p -> this.spawnPeer(p, true));
      });
      s.waitFor(
         "returned_profile_holstered_on_initial_tracking",
         GAME,
         0.4F,
         7.0F,
         mc -> closed(this.remote, "noelle") && mc.level.getEntity(this.peerId) instanceof Player p && !CloverMeleeCombo.bookBattle(p)
      );
      s.action("remove_remote_fixture", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.removePeer(p);
         return null;
      }));
      s.action("resume_third_person", GAME, 0.0F, (mc, a) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
   }

   private int spawnPeer(ServerPlayer owner, boolean restore) {
      ServerLevel level = owner.level();
      this.serverPeer = new FakePlayer(level, this.profile);
      if (restore) {
         this.serverPeer.load(TagValueInput.create(ProblemReporter.DISCARDING, owner.registryAccess(), this.reconnectData));
      } else {
         CloverPlayerGrimoire.bind(this.serverPeer, CloverGrimoires.book("noelle"));
         CloverAppearances.set(this.serverPeer, CloverAppearances.effective(this.serverPeer).with("outfit", "yuno_golden_dawn"));
      }

      this.serverPeer.snapTo(owner.getX(), owner.getY(), owner.getZ() + 3.5, 116.0F, 0.0F);
      this.serverPeer.setYHeadRot(116.0F);
      this.serverPeer.setYBodyRot(116.0F);
      owner.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.serverPeer)));
      level.addNewPlayer(this.serverPeer);
      return this.serverPeer.getId();
   }

   private void removePeer(ServerPlayer owner) {
      owner.level().removePlayerImmediately(this.serverPeer, RemovalReason.UNLOADED_WITH_PLAYER);
      owner.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.profile.id())));
      this.serverPeer = null;
   }

   private void stage(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.camera = mc.options.getCameraType();
      this.savedBattle = BattleMode.on();
      this.fov = (Integer)mc.options.fov().get();
      mc.options.fov().set(58);
      if (this.savedBattle) {
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      }

      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      HageQa.onServer(mc, p -> {
         this.home = p.position();
         this.dimension = p.level().dimension();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.mode = p.gameMode();
         this.flying = p.getAbilities().flying;
         this.mana = CloverMana.current(p);
         this.books = CloverPlayerGrimoire.of(p);
         this.item = p.getMainHandItem().copy();
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
         CloverMana.fill(p);
         ServerLevel level = p.level().getServer().overworld();
         int y = level.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
         return p.teleportTo(level, 964.5, y, 964.5, Set.of(), 0.0F, 8.0F, true);
      });
      this.watching = true;
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, e -> {
         if (this.watching && e.getCamera().entity() == mc.player) {
            if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
               e.setYaw(mc.player.yBodyRot + 42.0F);
               e.setPitch(6.0F);
            } else if (mc.options.getCameraType().isFirstPerson()) {
               e.setPitch(4.0F);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         this.frameBook = null;
         this.expectedHip = null;
         this.frameLocalDraws = 0;
      });
      CloverBookFloatRenderer.observeMotion(sample -> {
         if (sample.entityId() == mc.player.getId()) {
            this.frameBook = this.local = sample;
            this.frameLocalDraws++;
            if (this.measuring.equals("draw") || this.measuring.equals("stow")) {
               this.transition.add(sample.drawWeight());
            }
         } else if (sample.entityId() == this.peerId) {
            this.remote = sample;
         }
      });
      CharacterRenderer.observeSwordDraws((tick, bodyYaw, clip, pose, partial) -> {
         if (pose != null && (this.measuring.equals("walk") || this.measuring.equals("crouch"))) {
            Vector3f point = new Vector3f(-4.4F, 13.0F, 0.0F);
            pose.transform("bipedBody", point, new Vector3f());
            point.mul(mc.player.getScale() * 0.9375F / 16.0F).rotateY((float)Math.toRadians(180.0F - bodyYaw));
            this.expectedHip = mc.player.getPosition(partial).add(point.x, point.y, point.z);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (this.watching) {
            if (this.frameLocalDraws > 1) {
               this.duplicateFrames++;
            }

            if (this.firstHidden) {
               this.hiddenFrames++;
               this.hiddenSubmissions = this.hiddenSubmissions + this.frameLocalDraws;
            }

            if (this.expectedHip != null && this.frameBook != null && this.frameBook.anchor() != null) {
               this.movingError.add(this.expectedHip.distanceTo(this.frameBook.anchor()));
            }
         }
      });
   }

   private void checkHip(ClientAudit.Script s, String part) {
      double worst = this.movingError.stream().mapToDouble(Double::doubleValue).max().orElse(1.0);
      HageQa.result(
         s,
         part + "_book_follows_submitted_body",
         this.movingError.size() >= 4 && worst < 0.005 && closed(this.local, "magna"),
         this.movingError.size() + " hip samples, maximum distance to posed pelvis anchor " + worst + " blocks"
      );
   }

   private void checkTransition(ClientAudit.Script s, String name, boolean opening) {
      int intermediate = 0;
      int reversals = 0;

      for (int i = 0; i < this.transition.size(); i++) {
         double w = this.transition.get(i);
         if (w > 0.01 && w < 0.99) {
            intermediate++;
         }

         if (i > 0 && (w - this.transition.get(i - 1)) * (opening ? 1 : -1) < -0.01) {
            reversals++;
         }
      }

      HageQa.result(s, name + "_blends_in_order", intermediate >= 2 && reversals == 0, intermediate + " intermediate poses, " + reversals + " reversals");
   }

   private static boolean closed(CloverBookFloatRenderer.MotionSample sample, String id) {
      return sample != null
         && sample.bookId().equals(id)
         && sample.drawWeight() <= 0.001
         && sample.openDegrees() <= 1.5
         && sample.anchor() != null
         && sample.book().distanceTo(sample.anchor()) < 0.65;
   }

   private static boolean opened(CloverBookFloatRenderer.MotionSample sample, String id) {
      return sample != null && sample.bookId().equals(id) && sample.drawWeight() >= 0.999 && sample.openDegrees() >= 50.0;
   }

   static void sideCamera(Minecraft mc, CloverBookFloatRenderer.MotionSample book, float angle) {
      Vec3 side = book.anchor().subtract(book.feet()).multiply(1.0, 0.0, 1.0).normalize().yRot((float)Math.toRadians(angle));
      Vec3 focus = book.feet().add(0.0, 0.95, 0.0);
      Vec3 at = focus.add(side.scale(3.1)).add(0.0, -0.09, 0.0);
      Vec3 aim = focus.subtract(at);
      float look = (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())));
      ArmorStand eye = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      eye.snapTo(at.x, at.y - eye.getEyeHeight(), at.z, look, pitch);
      eye.setYHeadRot(look);
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.setCameraEntity(eye);
   }

   private void restore(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.watching = false;
      CloverBookFloatRenderer.observeMotion(null);
      CharacterRenderer.observeSwordDraws(null);
      mc.setCameraEntity(mc.player);
      mc.options.setCameraType(this.camera);
      mc.options.fov().set(this.fov);
      mc.options.keyUp.setDown(false);
      mc.options.keyShift.setDown(false);
      HageQa.onServer(mc, p -> {
         if (this.serverPeer != null) {
            this.removePeer(p);
         }

         p.setItemInHand(InteractionHand.MAIN_HAND, this.item);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         p.setGameMode(this.mode);
         p.getAbilities().flying = this.flying;
         p.onUpdateAbilities();
         CloverMana.set(p, this.mana);
         return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
      });
      if (BattleMode.on() != this.savedBattle) {
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      }
   }
}
