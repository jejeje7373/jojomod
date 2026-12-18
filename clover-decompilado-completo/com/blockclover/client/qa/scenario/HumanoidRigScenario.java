package com.blockclover.client.qa.scenario;

import com.blockclover.client.appearance.AppearanceTextures;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.character.ComboOneEquipment;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ComboOneFirstPerson;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class HumanoidRigScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final Map<Integer, String> clips = new HashMap<>();
   private int person;
   private int peer;
   private int mannequin;
   private int boat;
   private int paperDollFrames;
   private int badWorldFrames;
   private int personWristFrames;
   private int loadingFrames;
   private long initialHands;
   private long initialOffhand;
   private long initialArmor;
   private ItemStack main;
   private ItemStack off;
   private ItemStack legs;
   private Vec3 home;
   private ResourceKey<Level> dimension;
   private float yaw;
   private float pitch;
   private GameType mode;
   private CameraType camera;
   private boolean active;
   private boolean checkingReload;
   private boolean restoredPortrait;
   private CharacterRenderer.CharacterLook lastPortrait;
   private HumanoidArm originalArm;
   private CloverPlayerGrimoire savedBooks;
   private double savedMana;
   private boolean savedBattle;
   private String expectedTake = "";
   private int swordArm;
   private int drawnLeft;
   private int drawnRight;
   private int checkedFrames;
   private int badHandFrames;
   private long shieldBefore;
   private final Set<String> observedHands = new TreeSet<>();

   @Override
   public String description() {
      return "Held tools, remote player, equipped NPC, crouch, E portrait and first-person sleeves on the jointed rig";
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverTaskCamera.setQaAllowFirstPerson(false);
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.command("daylight", GAME, 0.2F, "execute in minecraft:overworld run time set noon");
      s.action("stage_equipped_characters", GAME, 0.3F, (mc, audit) -> {
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.dimension = p.level().dimension();
            this.mode = p.gameMode();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.main = p.getMainHandItem().copy();
            this.off = p.getOffhandItem().copy();
            this.legs = p.getItemBySlot(EquipmentSlot.LEGS).copy();
            ServerLevel flat = p.level().getServer().overworld();
            int y = flat.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
            p.teleportTo(flat, 964.5, y, 964.5, Set.of(), 0.0F, 8.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            CloverPerson actor = CloverNpcs.spawnPerson(flat, "lily", p.position().add(-1.35, 0.0, 4.1), 160.0F, true);
            actor.setNoAi(true);
            actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            actor.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
            this.person = actor.getId();
            Mannequin standIn = (Mannequin)EntityTypes.MANNEQUIN.create(flat, EntitySpawnReason.COMMAND);
            standIn.snapTo(p.getX() + 2.75, y, p.getZ() + 4.4, 195.0F, 0.0F);
            flat.addFreshEntity(standIn);
            this.mannequin = standIn.getId();
            return null;
         });
         NeoForge.EVENT_BUS.addListener(Post.class, e -> {
            if (e.getRenderState() instanceof AvatarRenderState a && e.getRenderer().getModel() instanceof PlayerModel m) {
               this.inspect(a, m);
            }
         });
      });
      s.waitFor(
         "flat_world_and_pickaxe",
         GAME,
         0.0F,
         12.0F,
         mc -> mc.player.onGround() && mc.player.getMainHandItem().is(Items.IRON_PICKAXE) && mc.level.getEntity(this.person) != null
      );
      s.action("add_remote_player_holding_shovel", GAME, 0.0F, (mc, a) -> {
         RemotePlayer other = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "CloverRigQA"));
         this.peer = 1200000;

         while (mc.level.getEntity(this.peer) != null) {
            this.peer++;
         }

         other.setId(this.peer);
         Vec3 pos = mc.player.position().add(1.4, 0.0, 4.1);
         other.snapTo(pos.x, pos.y, pos.z, 190.0F, 0.0F);
         other.setYHeadRot(190.0F);
         other.setOnGround(true);
         other.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
         mc.level.addEntity(other);
         this.active = true;
      });
      s.waitFor(
         "ordinary_idle_on_local_and_remote_players",
         GAME,
         0.0F,
         15.0F,
         mc -> this.localClip(mc).startsWith("ue_")
            && this.clips.getOrDefault(this.peer, "").startsWith("ue_")
            && this.clips.getOrDefault(this.mannequin, "").startsWith("ue_")
      );
      s.waitFor(
         "npc_native_idle_and_both_item_grips",
         GAME,
         0.0F,
         10.0F,
         mc -> this.clips.getOrDefault(this.person, "").startsWith("ue_npc_idle_") && this.personWristFrames >= 4
      );
      s.capture("equipped_native_actors", GAME, 0.4F);
      s.waitFor("local_outfit_ready", GAME, 0.0F, 15.0F, mc -> this.lastPortrait != null);
      s.action("reload_appearance_textures", GAME, 0.0F, (mc, audit) -> {
         this.checkingReload = true;
         AppearanceTextures.clear();
      });
      s.waitFor("new_outfit_pages_submitted", GAME, 0.0F, 15.0F, mc -> this.restoredPortrait);
      s.check("no_skin_during_reload", GAME, 0.0F, mc -> this.loadingFrames == 0);
      s.action("walk_holding_tool", GAME, 0.0F, (mc, audit) -> mc.options.keyRight.setDown(true));
      s.waitFor("native_directional_gait_with_tool", GAME, 0.0F, 6.0F, mc -> this.localClip(mc).startsWith("ue_") && this.localClip(mc).contains("walk"));
      s.action("crouch_in_leggings", GAME, 0.0F, (mc, audit) -> {
         mc.options.keyRight.setDown(false);
         mc.options.keyShift.setDown(true);
         this.initialArmor = ComboOneEquipment.armorSubmits();
      });
      s.waitFor(
         "native_crouch_with_jointed_leggings",
         GAME,
         0.0F,
         6.0F,
         mc -> mc.player.isCrouching() && this.localClip(mc).contains("crouch") && ComboOneEquipment.armorSubmits() > this.initialArmor
      );
      s.capture("armored_crouch_holding_pickaxe", GAME, 0.3F);
      s.action("stand", GAME, 0.0F, (mc, audit) -> mc.options.keyShift.setDown(false));
      s.waitFor("standing_again", GAME, 0.0F, 6.0F, mc -> !mc.player.isCrouching() && this.localClip(mc).contains("idle"));
      s.action("open_stat_sheet", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor("drawn_gui_portrait", CloverStatSheetScreen.class, 0.0F, 8.0F, mc -> this.paperDollFrames > 1);
      s.capture("articulated_stat_sheet_portrait", CloverStatSheetScreen.class, 0.2F);
      s.key("close_stat_sheet", CloverStatSheetScreen.class, 0.0F, 69);
      s.action("first_person_view", GAME, 0.0F, (mc, audit) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.initialHands = ComboOneFirstPerson.heldItemSleeves(mc.player.getMainArm());
      });
      s.waitFor("equipped_first_person_sleeve", GAME, 0.0F, 9.0F, mc -> ComboOneFirstPerson.heldItemSleeves(mc.player.getMainArm()) > this.initialHands + 2L);
      s.capture("first_person_equipped_hand", GAME, 0.3F);
      s.action("equip_offhand_shield", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
         return null;
      }));
      s.waitFor("shield_arrives", GAME, 0.0F, 5.0F, mc -> mc.player.getOffhandItem().is(Items.SHIELD));
      s.action("use_shield", GAME, 0.0F, (mc, audit) -> {
         mc.options.keyUse.setDown(true);
         mc.gameMode.useItem(mc.player, InteractionHand.OFF_HAND);
         this.initialOffhand = ComboOneFirstPerson.heldItemSleeves(mc.player.getMainArm().getOpposite());
      });
      s.waitFor(
         "blocking_with_articulated_sleeves",
         GAME,
         0.3F,
         6.0F,
         mc -> mc.player.isUsingItem()
            && mc.player.getUseItem().is(Items.SHIELD)
            && ComboOneFirstPerson.heldItemSleeves(mc.player.getMainArm().getOpposite()) > this.initialOffhand + 2L
      );
      s.capture("first_person_blocking", GAME, 0.2F);
      this.checkIndependentOffhand(s);
      s.action("open_map", GAME, 0.0F, (mc, audit) -> {
         mc.options.keyUse.setDown(false);
         mc.gameMode.releaseUsingItem(mc.player);
         mc.player.setXRot(50.0F);
         mc.player.xRotO = 50.0F;
         HageQa.onServer(mc, p -> {
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.MAIN_HAND, MapItem.create(p.level(), p.getBlockX(), p.getBlockZ(), (byte)0, false, false));
            return null;
         });
      });
      s.waitFor("filled_map_equipped", GAME, 0.4F, 6.0F, mc -> mc.player.getMainHandItem().is(Items.FILLED_MAP) && mc.player.getOffhandItem().isEmpty());
      s.action("count_both_map_palms", GAME, 0.0F, (mc, audit) -> {
         this.initialHands = ComboOneFirstPerson.anchoredSleeves(HumanoidArm.RIGHT);
         this.initialOffhand = ComboOneFirstPerson.anchoredSleeves(HumanoidArm.LEFT);
      });
      s.waitFor(
         "map_uses_jointed_hands",
         GAME,
         0.0F,
         6.0F,
         mc -> ComboOneFirstPerson.anchoredSleeves(HumanoidArm.RIGHT) > this.initialHands + 1L
            && ComboOneFirstPerson.anchoredSleeves(HumanoidArm.LEFT) > this.initialOffhand + 1L
      );
      s.capture("first_person_two_handed_map", GAME, 0.2F);
      s.action("mount_on_flat_ground", GAME, 0.0F, (mc, audit) -> {
         mc.player.setXRot(4.0F);
         mc.player.xRotO = 4.0F;
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         HageQa.onServer(mc, p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            Boat vehicle = (Boat)EntityTypes.OAK_BOAT.create(p.level(), EntitySpawnReason.COMMAND);
            vehicle.setPos(p.position());
            p.level().addFreshEntity(vehicle);
            this.boat = vehicle.getId();
            return p.startRiding(vehicle);
         });
      });
      s.waitFor("seated_on_articulated_rig", GAME, 0.0F, 8.0F, mc -> mc.player.isPassenger() && this.localClip(mc).equals("player/riding"));
      s.capture("mounted_tool_user", GAME, 0.3F);
      s.action(
         "restore_characters_and_camera",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.active = false;
            HageQa.result(
               audit,
               "every_observed_body_had_a_jointed_pose",
               this.badWorldFrames == 0,
               "missing "
                  + this.badWorldFrames
                  + ", clips "
                  + this.clips
                  + ", two-hand NPC contact frames "
                  + this.personWristFrames
                  + ", GUI frames "
                  + this.paperDollFrames
                  + ", cold skin frames "
                  + this.loadingFrames
            );
            mc.options.setCameraType(this.camera);
            Entity other = mc.level.getEntity(this.peer);
            if (other != null) {
               other.discard();
            }

            HageQa.onServer(mc, p -> {
               p.stopRiding();

               for (int id : new int[]{this.person, this.mannequin, this.boat}) {
                  Entity actor = p.level().getEntity(id);
                  if (actor != null) {
                     actor.discard();
                  }
               }

               p.setItemInHand(InteractionHand.MAIN_HAND, this.main);
               p.setItemInHand(InteractionHand.OFF_HAND, this.off);
               p.setItemSlot(EquipmentSlot.LEGS, this.legs);
               p.setGameMode(this.mode);
               return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
            });
         }
      );
      s.done(GAME, 0.2F);
   }

   private String localClip(Minecraft mc) {
      return this.clips.getOrDefault(mc.player.getId(), "");
   }

   private void checkIndependentOffhand(ClientAudit.Script s) {
      s.action("draw_greatsword_with_offhand_shield", GAME, 0.0F, (mc, audit) -> {
         mc.options.keyUse.setDown(false);
         mc.gameMode.releaseUsingItem(mc.player);
         this.originalArm = (HumanoidArm)mc.options.mainHand().get();
         this.savedBattle = BattleMode.on();
         mc.options.mainHand().set(HumanoidArm.LEFT);
         mc.options.broadcastOptions();
         HageQa.onServer(mc, p -> {
            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedMana = CloverMana.current(p);
            CloverMana.fill(p);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            p.getCooldowns().removeCooldown(CloverItems.GRIMOIRE_COOLDOWN.orElseThrow());
            if (!CloverModeService.in(p, "asta_demon_slayer_sword")) {
               CloverModeService.keyToggle(p);
            }

            return null;
         });
         CharacterRenderer.observeSleeveDraws((clip, pose, hand) -> {
            if (!this.expectedTake.isEmpty()) {
               this.observedHands.add(clip + "/" + hand);
               if (hand <= 0) {
                  this.drawnLeft++;
               }

               if (hand >= 0) {
                  this.drawnRight++;
               }

               if (clip.equals(this.expectedTake) || this.expectedTake.equals("ue_great_sword_s2_idle") && clip.startsWith(this.expectedTake)) {
                  this.swordArm = hand;
               }
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            this.swordArm = 2;
            this.drawnLeft = this.drawnRight = 0;
            this.shieldBefore = ComboOneFirstPerson.heldItemSleeves(HumanoidArm.RIGHT);
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!this.expectedTake.isEmpty() && this.swordArm != 2) {
               boolean locked = this.expectedTake.equals("ue_great_sword_s2_combo_attack_01_all");
               long shields = ComboOneFirstPerson.heldItemSleeves(HumanoidArm.RIGHT) - this.shieldBefore;
               this.checkedFrames++;
               if (this.drawnRight != 1 || this.drawnLeft != 1 || this.swordArm != (locked ? 0 : -1) || shields != (locked ? 0 : 1)) {
                  this.badHandFrames++;
               }
            }
         });
      });
      s.waitFor("left_handed_sword_ready", GAME, 0.0F, 10.0F, mc -> mc.player.getMainArm() == HumanoidArm.LEFT && CloverUnrealSword.held(mc.player));
      s.action("count_sword_idle_hands", GAME, 0.0F, (mc, audit) -> this.watchHands("ue_great_sword_s2_idle"));
      this.handResult(s, "sword_idle_and_independent_shield");
      s.action("swing_two_handed_with_shield_equipped", GAME, 0.0F, (mc, audit) -> {
         this.watchHands("ue_great_sword_s2_combo_attack_01_all");
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      this.handResult(s, "two_handed_strike_owns_both_arms");
      s.waitFor("two_hand_strike_recovered", GAME, 0.3F, 8.0F, mc -> ClientComboOne.phase(mc.player.getId(), 0.0F) == null);
      s.action("switch_to_ice_for_left_handed_cast", GAME, 0.1F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
         p.getCooldowns().removeCooldown(CloverItems.GRIMOIRE_COOLDOWN.orElseThrow());
         return null;
      }));
      s.waitFor("ice_edition_ready", GAME, 0.2F, 10.0F, mc -> CloverPlayerGrimoire.is(mc.player, "heath") && !ClientModes.has(mc.player.getId()));
      s.action("open_ice_move_slots", GAME, 0.0F, (mc, audit) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor("ice_move_slots_open", GAME, 0.4F, 8.0F, mc -> BattleMode.bookBar() && BattleMode.bar() != null && BattleMode.bar().open() >= 6);
      s.action("cast_ice_with_right_shield", GAME, 0.4F, (mc, audit) -> {
         this.watchHands("heath_ground_freeze");
         HageQa.castPage(mc, "heath_ground_freeze");
      });
      this.handResult(s, "left_cast_arm_and_independent_right_shield");
      s.action("restore_handedness_and_book", GAME, 0.0F, (mc, audit) -> {
         this.expectedTake = "";
         CharacterRenderer.observeSleeveDraws(null);
         if (BattleMode.on() != this.savedBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.mainHand().set(this.originalArm);
         mc.options.broadcastOptions();
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            CloverMana.set(p, this.savedMana);
            return null;
         });
      });
      s.waitFor("ice_cast_finished", GAME, 0.0F, 12.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
   }

   private void watchHands(String clip) {
      this.expectedTake = clip;
      this.observedHands.clear();
      this.checkedFrames = this.badHandFrames = 0;
   }

   private void handResult(ClientAudit.Script s, String label) {
      s.waitFor(label + "_drawn", GAME, 0.0F, 10.0F, mc -> this.checkedFrames >= 3);
      s.action(
         label,
         GAME,
         0.0F,
         (mc, audit) -> {
            HageQa.result(
               audit,
               label,
               this.checkedFrames >= 3 && this.badHandFrames == 0,
               "actual hand passes " + this.checkedFrames + ", duplicate or missing sleeves " + this.badHandFrames + ", drawn " + this.observedHands
            );
            this.expectedTake = "";
         }
      );
   }

   private void inspect(AvatarRenderState state, PlayerModel model) {
      LocalPlayer self = Minecraft.getInstance().player;
      if (this.active && self != null && (state.id == self.getId() || state.id == this.peer || state.id == this.person || state.id == this.mannequin)) {
         ComboOneMotion.Pose pose = (ComboOneMotion.Pose)state.getRenderData(CharacterRenderer.COMBO_ONE);
         if (pose == null) {
            this.badWorldFrames++;
         } else if (CharacterRenderer.portrait(state)) {
            this.paperDollFrames++;
         } else {
            if (state.id == self.getId()) {
               CharacterRenderer.CharacterLook look = (CharacterRenderer.CharacterLook)state.getRenderData(CharacterRenderer.LOOK);
               if (!this.checkingReload) {
                  this.lastPortrait = look;
               } else if (look == null) {
                  this.loadingFrames++;
               } else if (look != this.lastPortrait && look.appearance().equals(this.lastPortrait.appearance())) {
                  this.restoredPortrait = true;
                  this.checkingReload = false;
               }
            }

            String clip = CharacterRenderer.articulatedClip(state);
            if (clip != null) {
               this.clips.put(state.id, clip);
            }

            if (state.id == this.person && "ue_npc_idle_2".equals(clip) && !state.rightHandItemState.isEmpty() && !state.leftHandItemState.isEmpty()) {
               for (HumanoidArm arm : HumanoidArm.values()) {
                  boolean right = arm == HumanoidArm.RIGHT;
                  PoseStack stack = new PoseStack();
                  model.translateToHand(state, arm, stack);
                  Vector3f grip = new Vector3f(right ? -1.0F : 1.0F, 10.0F, -2.0F).div(16.0F);
                  stack.last().pose().transformPosition(grip);
                  Vector3f palm = new Vector3f(right ? 6.0F : -6.0F, 12.0F, -2.0F);
                  pose.transform(right ? "bipedRightForearm" : "bipedLeftForearm", palm, new Vector3f(0.0F, 1.0F, 0.0F));
                  if (grip.distance(-palm.x / 16.0F, 1.501F - palm.y / 16.0F, palm.z / 16.0F) > 0.001F) {
                     return;
                  }

                  Vector3f ribs = new Vector3f(0.0F, 18.0F, 0.0F);
                  pose.transform("bipedBody", ribs, new Vector3f());
                  if (palm.y > ribs.y - 1.0F || Math.abs(palm.x - ribs.x) < 3.0F && palm.z > ribs.z - 2.0F) {
                     return;
                  }
               }

               this.personWristFrames++;
            }
         }
      }
   }
}
