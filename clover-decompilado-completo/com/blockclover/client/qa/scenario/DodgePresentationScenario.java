package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

public final class DodgePresentationScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String PREFIX = "ue_melee_s2_dodge_";
   private static final String BASIC_SOUND = "blockclover:movement/dodge";
   private static final String DEFAULT_SOUND = "blockclover:movement/dodge_default";
   private static final String BOOT_SOUND = "blockclover:luck/luck_u_flicker_decoy_snap";
   private final List<DodgePresentationScenario.Voice> voices = new CopyOnWriteArrayList<>();
   private final Map<String, Object> cases = new LinkedHashMap<>();
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private final Consumer<PlaySoundSourceEvent> listen = e -> {
      SoundInstance s = e.getSound();
      String name = s.getIdentifier().toString();
      if (name.equals("blockclover:movement/dodge")
         || name.equals("blockclover:movement/dodge_default")
         || name.equals("blockclover:luck/luck_u_flicker_decoy_snap")) {
         ClientLevel level = Minecraft.getInstance().level;
         this.voices
            .add(
               new DodgePresentationScenario.Voice(
                  name, s.getX(), s.getY(), s.getZ(), s.isRelative(), s.getVolume(), s.getPitch(), System.nanoTime(), level == null ? -1L : level.getGameTime()
               )
            );
      }
   };
   private int actor;
   private int draws;
   private String expected = "";
   private String recovered = "";
   private double firstDraw;
   private double lastDraw;
   private double knee;
   private Quaternionf[] firstJoints;
   private long lastPress;
   private long before;
   private long acceptedTick;
   private int voicesAtPress;
   private boolean boots;
   private Vec3 lane;
   private Vec3 home;
   private ResourceKey<Level> dimension;
   private float yaw;
   private float pitch;
   private float health;
   private float serverHeading;
   private final List<DodgePresentationScenario.PoseFrame> poseFrames = new ArrayList<>();
   private final List<DodgePresentationScenario.BookFrame> bookFrames = new ArrayList<>();
   private final List<DodgePresentationScenario.ServerFrame> serverFrames = new CopyOnWriteArrayList<>();
   private volatile int trackedServerActor = -1;
   private final Consumer<Post> listenServer = e -> {
      if (e.getEntity() instanceof ServerPlayer p && p.getId() == this.trackedServerActor) {
         this.serverFrames.add(new DodgePresentationScenario.ServerFrame(p.level().getGameTime(), p.getYRot(), p.onGround()));
      }
   };
   private boolean inAir;
   private int food;
   private double mana;
   private GameType mode;
   private CloverPlayerGrimoire books;
   private UnlockMarks marks;
   private ItemStack hand;
   private CameraType camera;
   private boolean oldBattle;
   private Key savedKey;
   private KeyModifier savedMod;
   private DodgeMovie movie;
   private FakePlayer peer;
   private Mob iceCaster;
   private int frostAtPress;
   private Method keyboard;
   private final Map<BlockPos, BlockState> wall = new LinkedHashMap<>();
   private final Map<BlockPos, BlockState> landmarks = new LinkedHashMap<>();
   private boolean nearWall;

   @Override
   public String description() {
      return "Physical Alt and remapped Dodge, eight authored poses, accepted travel and positional game sound on owner and observer";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("live_traveler", ClientAudit.AnyScreen.class, 0.0F, 12.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.player.isDeadOrDying()) {
               mc.player.respawn();
            }

            return mc.player.isAlive() && mc.gui.screen() == null;
         }
      });
      s.action("stage_and_attach_native_probes", GAME, 0.0F, (mc, a) -> this.setup(mc, a));
      this.equip(s, "heath");
      HageQa.firstPersonRefused(s);
      this.trial(s, "heath_neutral", "r", 0, 0, true);
      this.trial(s, "heath_forward", "front", 0, 1, false);
      this.trial(s, "heath_back_left", "back_l_45", -1, -1, false);
      s.action("jump_for_ground_only_ice", GAME, 0.0F, (mc, a) -> ClientAudit.Script.keyEvent(mc, mc.options.keyJump.getKey().getValue(), true));
      s.waitFor("ice_owner_airborne", GAME, 0.0F, 3.0F, mc -> !mc.player.onGround() && mc.player.getY() > this.lane.y + 0.5);
      s.action("release_jump", GAME, 0.0F, (mc, a) -> ClientAudit.Script.keyEvent(mc, mc.options.keyJump.getKey().getValue(), false));
      this.denied(s, "heath_airborne", 342);
      this.rimed(s);
      this.equip(s, "mars");
      this.trial(s, "mars_left", "l", -1, 0, true);
      this.trial(s, "mars_back", "back", 0, -1, false);
      this.trial(s, "mars_forward_right", "front_r_45", 1, 1, false);
      this.airborneTrial(s, "mars_air", "back", 0, -1);
      this.wall(s);
      this.titan(s);
      s.action("remap_to_v", GAME, 0.0F, (mc, a) -> bind(KeyModifier.NONE, Type.KEYSYM.getOrCreate(86)));
      this.denied(s, "old_alt_after_remap", 342);
      this.equip(s, "luck");
      this.trial(s, "luck_bare_remapped", "front_l_45", -1, 1, true);
      this.equipment(s, "luck_thunder_god_gloves", false, true);
      this.trial(s, "luck_gloves", "back_r_45", 1, -1, false);
      this.equipment(s, "luck_thunder_god_boots", true, true);
      this.trial(s, "luck_full_charge", "r", 1, 0, false);
      this.equipment(s, "luck_thunder_god_gloves", true, false);
      this.trial(s, "luck_boots", "front", 0, 1, true);
      this.airborneTrial(s, "luck_boots_air", "r", 1, 0);
      this.equipment(s, "luck_thunder_god_boots", false, false);
      s.action("combat_off", GAME, 0.0F, (mc, a) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      s.waitFor("combat_bar_closed", GAME, 0.0F, 5.0F, mc -> !BattleMode.on());
      this.denied(s, "combat_off_alt_mapping", 86);
      this.equip(s, "magna");
      this.trial(s, "magna_default_neutral", "back", 0, 0, false);
      this.equip(s, "heath");
      this.observer(s);
      s.waitFor("movie_written", GAME, 0.0F, 15.0F, mc -> this.movie.flushed());
      s.action("save_evidence_restore", GAME, 0.0F, (mc, a) -> this.restore(mc, a));
      s.done(GAME, 0.2F);
   }

   private void setup(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.camera = mc.options.getCameraType();
      this.oldBattle = BattleMode.on();
      this.savedKey = ClientMarsDefense.DODGE.getKey();
      this.savedMod = ClientMarsDefense.DODGE.getKeyModifier();
      bind(KeyModifier.NONE, ClientMarsDefense.DODGE.getDefaultKey());
      if (ClientMarsDefense.DODGE.getKey().getValue() != 342) {
         a.fail("Default Dodge mapping is not physical Left Alt");
      }

      this.keyboard = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
      this.keyboard.setAccessible(true);

      for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS, SoundSource.MUSIC)) {
         OptionInstance<Double> slider = mc.options.getSoundSourceOptionInstance(bus);
         this.volumes.put(bus, (Double)slider.get());
         slider.set(bus == SoundSource.MUSIC ? 0.0 : (bus == SoundSource.MASTER ? 0.75 : 1.0));
      }

      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      HageQa.onServer(mc, p -> {
         this.home = p.position();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.dimension = p.level().dimension();
         this.mode = p.gameMode();
         this.health = p.getHealth();
         this.food = p.getFoodData().getFoodLevel();
         this.mana = CloverMana.current(p);
         this.books = CloverPlayerGrimoire.of(p);
         this.hand = p.getMainHandItem().copy();
         this.marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
         HashSet<String> quiet = new HashSet<>(this.marks.books());
         quiet.removeAll(List.of("heath", "mars", "luck", "magna"));
         p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(quiet, this.marks.known(), this.marks.fresh(), List.of()));
         p.setGameMode(GameType.SURVIVAL);
         p.setHealth(p.getMaxHealth());
         p.getFoodData().setFoodLevel(20);
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         ServerLevel level = p.level().getServer().overworld();
         int x = 980;
         int z = 956;
         int y = level.getChunk(x >> 4, z >> 4).getHeight(Types.MOTION_BLOCKING, x, z) + 1;
         this.lane = new Vec3(x + 0.5, y, z + 0.5);

         for (int dx = -5; dx <= 5; dx++) {
            BlockPos pos = BlockPos.containing(this.lane).offset(dx, 0, 6);
            this.landmarks.put(pos, level.getBlockState(pos));
            Block block = Math.abs(dx) == 5 ? Blocks.STRIPPED_OAK_LOG : Blocks.OAK_FENCE;
            level.setBlockAndUpdate(pos, block.defaultBlockState());
         }

         for (int dx : new int[]{-5, 5}) {
            BlockPos pos = BlockPos.containing(this.lane).offset(dx, 0, 1);
            this.landmarks.put(pos, level.getBlockState(pos));
            level.setBlockAndUpdate(pos, Blocks.HAY_BLOCK.defaultBlockState());
         }

         p.teleportTo(level, this.lane.x, this.lane.y, this.lane.z, Set.of(), 0.0F, 9.0F, true);
         return null;
      });
      NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.listen);
      NeoForge.EVENT_BUS.addListener(Post.class, this.listenServer);
      CharacterRenderer.observeAvatarDraws(this::draw);
      CloverBookFloatRenderer.observeMotion(book -> {
         if (book.entityId() == this.actor && !this.expected.isEmpty() && !(this.firstDraw < 0.0) && this.recovered.isEmpty()) {
            double partial = book.holderTicks() - Math.floor(book.holderTicks());
            this.bookFrames.add(new DodgePresentationScenario.BookFrame(mc.level.getGameTime() + partial, book.feet(), book.book()));
         }
      });
      this.movie = new DodgeMovie(a);
   }

   private static void bind(KeyModifier modifier, Key key) {
      ClientMarsDefense.DODGE.setKeyModifierAndCode(modifier, key);
      KeyMapping.resetMapping();
   }

   private void equip(ClientAudit.Script s, String edition) {
      s.action("bind_" + edition, GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book(edition));
         CloverPages.refresh(p);
         CloverMana.fill(p);
         return null;
      }));
      s.waitFor(edition + "_accessible", GAME, 0.0F, 25.0F, mc -> {
         if (!CloverPlayerGrimoire.is(mc.player, edition)) {
            return false;
         } else if (UnlockMoment.active()) {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var3) {
               throw new IllegalStateException(var3);
            }
         } else {
            return mc.player.onGround() && mc.player.getMainHandItem().isEmpty();
         }
      });
      HageQa.drawBook(s, edition, edition);
   }

   private void equipment(ClientAudit.Script s, String page, boolean wantBoots, boolean wantGloves) {
      String label = page + "_" + wantBoots + "_" + wantGloves;
      s.waitFor(label + "_page_available", GAME, 0.0F, 16.0F, mc -> CloverLuckKit.cooldownLeft(mc.player, page, 0.0F) <= 0.0F);
      s.action(label + "_press_page", GAME, 0.0F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         ClientAudit.Script.tapKey(mc, BattleMode.slotKey(HageQa.page(mc, page)));
      });
      s.waitFor(label + "_active", GAME, 0.0F, 8.0F, mc -> {
         CloverLuckStatus state = CloverLuckStatus.of(mc.player);
         this.boots = state.boots();
         return this.boots == wantBoots && state.gloves() == wantGloves;
      });
   }

   private void key(Minecraft mc, int key, boolean down) throws Exception {
      int modifiers = key == 342 && down ? 4 : 0;
      this.keyboard.invoke(mc.keyboardHandler, mc.getWindow().handle(), down ? 1 : 0, new KeyEvent(key, GLFW.glfwGetKeyScancode(key), modifiers));
   }

   private void tap(Minecraft mc, int key) throws Exception {
      this.key(mc, key, true);
      this.key(mc, key, false);
   }

   private void directions(Minecraft mc, int side, int forward, boolean down) throws Exception {
      if (side != 0) {
         this.key(mc, (side > 0 ? mc.options.keyRight : mc.options.keyLeft).getKey().getValue(), down);
      }

      if (forward != 0) {
         this.key(mc, (forward > 0 ? mc.options.keyUp : mc.options.keyDown).getKey().getValue(), down);
      }
   }

   private void resetDraw(int id, String clip) {
      this.actor = id;
      this.expected = "ue_melee_s2_dodge_" + clip;
      this.draws = 0;
      this.knee = 0.0;
      this.recovered = "";
      this.firstJoints = null;
      this.firstDraw = -1.0;
      this.lastDraw = -1.0;
      this.poseFrames.clear();
      this.bookFrames.clear();
      this.serverFrames.clear();
   }

   private void draw(int id, double tick, float heading, String clip, ComboOneMotion.Pose pose, float partial, Vec3 submittedFeet) {
      if (id == this.actor && clip != null) {
         if (!this.expected.equals(clip)) {
            if (this.draws > 0 && !clip.startsWith("ue_melee_s2_dodge_")) {
               this.recovered = clip;
            }
         } else if (pose != null) {
            int[] joints = new int[]{3, 4, 8, 10};
            if (this.firstJoints == null) {
               this.firstJoints = new Quaternionf[joints.length];

               for (int i = 0; i < joints.length; i++) {
                  this.firstJoints[i] = new Quaternionf(pose.boneRotation(joints[i]));
               }

               this.firstDraw = tick;
            }

            for (int i = 0; i < joints.length; i++) {
               double dot = Math.abs(this.firstJoints[i].dot(pose.boneRotation(joints[i])));
               this.knee = Math.max(this.knee, Math.toDegrees(2.0 * Math.acos(Math.min(1.0, dot))));
            }

            this.lastDraw = tick;
            this.draws++;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level.getEntity(id) instanceof Player player) {
               CloverDodgePayload e = ClientDodge.accepted(player);
               if (e != null) {
                  Vec3 feet = player.getPosition(partial).subtract(e.origin());
                  Vector3f root = pose.boneOffset(0);
                  Vec3 rootWorld = CloverMarsGeometry.world(Vec3.ZERO, heading, new Vec3(root.x, 0.0, root.z).scale(player.getScale() / 16.0));
                  Vec3 axis = e.travel().normalize();
                  double presented = submittedFeet.subtract(e.origin()).dot(axis);
                  this.poseFrames
                     .add(
                        new DodgePresentationScenario.PoseFrame(
                           tick, System.nanoTime(), heading, mc.player.getYRot(), feet.dot(axis), presented, presented + rootWorld.dot(axis), submittedFeet
                        )
                     );
               }
            }
         }
      }
   }

   private static long stamp(CloverDodgePayload event) {
      return event == null ? Long.MIN_VALUE : event.startTick();
   }

   private DodgePresentationScenario.Draws submitted() {
      return new DodgePresentationScenario.Draws(this.draws, this.firstDraw, this.lastDraw, this.knee, this.recovered);
   }

   private void trial(ClientAudit.Script s, String label, String clip, int side, int forward, boolean record) {
      s.action(label + "_lane", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setDeltaMovement(Vec3.ZERO);
         return p.teleportTo(p.level(), this.lane.x, this.lane.y, this.lane.z, Set.of(), 0.0F, 9.0F, true);
      }));
      s.waitFor(
         label + "_ready",
         GAME,
         0.0F,
         7.0F,
         mc -> mc.player.onGround() && mc.player.position().distanceTo(this.lane) < 0.12 && mc.level.getGameTime() - this.lastPress >= 41L
      );
      s.action(label + "_preroll", GAME, 0.0F, (mc, a) -> {
         this.before = stamp(ClientDodge.accepted(mc.player));
         this.resetDraw(mc.player.getId(), clip);
         this.trackedServerActor = mc.player.getId();
         if (record) {
            this.movie.segment(label);
         }

         if (this.inAir) {
            ClientAudit.Script.keyEvent(mc, mc.options.keyJump.getKey().getValue(), true);
         }
      });
      if (label.endsWith("_air")) {
         s.waitFor(label + "_left_ground", GAME, 0.0F, 3.0F, mc -> !mc.player.onGround() && mc.player.getY() > this.lane.y + 0.55);
         s.action(label + "_release_jump", GAME, 0.0F, (mc, a) -> ClientAudit.Script.keyEvent(mc, mc.options.keyJump.getKey().getValue(), false));
      }

      s.action(label + "_physical_press", GAME, label.endsWith("_air") ? 0.0F : 0.3F, (mc, a) -> {
         this.directions(mc, side, forward, true);
         this.serverHeading = HageQa.<Float>onServer(mc, Entity::getYRot);
         this.frostAtPress = CloverHeathStatus.of(mc.player).frost();
         this.voicesAtPress = this.voices.size();
         this.lastPress = mc.level.getGameTime();
         this.tap(mc, ClientMarsDefense.DODGE.getKey().getValue());
      });
      s.waitFor(label + "_accept", GAME, 0.0F, 3.0F, mc -> stamp(ClientDodge.accepted(mc.player)) > this.before);
      s.action(label + "_physical_release_and_cooldown_press", GAME, 0.0F, (mc, a) -> {
         this.directions(mc, side, forward, false);
         this.acceptedTick = stamp(ClientDodge.accepted(mc.player));
         if (this.nearWall) {
            mc.player.setYRot(65.0F);
            mc.player.setXRot(-8.0F);
         }

         this.tap(mc, ClientMarsDefense.DODGE.getKey().getValue());
      });
      s.waitFor(label + "_finish_recovery", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() >= this.lastPress + 25L);
      s.action(
         label + "_evidence",
         GAME,
         0.0F,
         (mc, a) -> {
            this.movie.segment(null);
            this.trackedServerActor = -1;
            CloverDodgePayload e = ClientDodge.accepted(mc.player);
            CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(mc.player);
            boolean enhanced = ClientMarsDefense.hasDodge(equipped);
            int normalSide = side == 0 && forward == 0 ? (enhanced ? 1 : 0) : side;
            int normalForward = side == 0 && forward == 0 ? (enhanced ? 0 : -1) : forward;
            String book = equipped.id();

            int ticks = switch (book) {
               case "luck" -> CloverLuckKit.DATA.combat().dodgeTicks();
               case "mars" -> CloverMarsKit.DATA.combat().dodgeTicks();
               default -> enhanced ? 1 : 5;
            };

            double range = switch (book) {
               case "luck" -> CloverLuckCombat.dodgeDistance(this.boots);
               case "mars" -> CloverMarsKit.DATA.combat().dodgeSpeed() * ticks;
               default -> enhanced ? CloverHeathKit.DATA.walk().dodgeDistance() * (1.0 - this.frostAtPress * CloverHeathKit.DATA.rime().slow()) : 2.2;
            };
            double rad = Math.toRadians(e == null ? this.serverHeading : e.yaw());
            Vec3 dir = new Vec3(-normalSide * Math.cos(rad) - normalForward * Math.sin(rad), 0.0, -normalSide * Math.sin(rad) + normalForward * Math.cos(rad))
               .normalize();
            Vec3 travel = e == null ? Vec3.ZERO : HageQa.onServer(mc, p -> p.position().subtract(e.origin()));
            double along = travel.dot(dir);
            List<DodgePresentationScenario.Voice> recent = List.copyOf(this.voices.subList(this.voicesAtPress, this.voices.size()));
            String expectedSound = enhanced ? "blockclover:movement/dodge" : "blockclover:movement/dodge_default";
            List<DodgePresentationScenario.Voice> basic = recent.stream().filter(v -> v.sound.equals(expectedSound)).toList();
            boolean one = basic.size() == 1 && e != null && positional(basic.getFirst(), e.origin());
            long snap = recent.stream().filter(v -> v.sound.equals("blockclover:luck/luck_u_flicker_decoy_snap")).count();
            LinkedHashMap<String, Object> measurements = new LinkedHashMap<>();
            measurements.put("key", ClientMarsDefense.DODGE.getKey().getName());
            measurements.put("inputTick", this.lastPress);
            measurements.put("accepted", e);
            measurements.put("expectedClip", this.expected);
            measurements.put("submitted", this.submitted());
            measurements.put("serverHeadingBeforeInput", this.serverHeading);
            measurements.put("drawnFrames", List.copyOf(this.poseFrames));
            measurements.put("frostStacksAtPress", this.frostAtPress);
            List<DodgePresentationScenario.ServerFrame> acceptedFrames = e == null
               ? List.of()
               : this.serverFrames.stream().filter(f -> Math.abs(f.tick() - e.startTick()) <= 1L).toList();
            measurements.put("serverAtAcceptance", acceptedFrames);
            measurements.put("bookFrames", List.copyOf(this.bookFrames));
            measurements.put("observedTravel", travel);
            measurements.put("decoded", recent);
            this.cases.put(label, measurements);
            HageQa.result(
               a,
               label + "_accepted_once",
               e != null
                  && e.startTick() == this.acceptedTick
                  && this.acceptedTick > this.before
                  && e.entityId() == mc.player.getId()
                  && e.strafe() == normalSide
                  && e.forward() == normalForward
                  && acceptedFrames.stream().anyMatch(f -> Math.abs(Mth.wrapDegrees(e.yaw() - f.heading())) < 6.0F && (!this.inAir || !f.onGround()))
                  && e.travelTicks() == ticks
                  && e.travel().subtract(dir.scale(range)).length() < 0.02,
               String.valueOf(e)
            );
            HageQa.result(
               a,
               label + "_world_travel",
               this.nearWall
                  ? along > 0.55 && along < 1.45 && mc.player.getYRot() > 60.0F
                  : along > range - 0.55 && along < range + 0.75 && travel.subtract(dir.scale(along)).horizontalDistance() < 0.38,
               "before collision " + range + ", actual " + travel + ", look " + mc.player.getYRot()
            );
            HageQa.result(
               a,
               label + "_native_pose_and_recovery",
               this.draws >= 3
                  && this.knee > 2.0
                  && !this.recovered.isEmpty()
                  && this.firstDraw >= this.acceptedTick - 1L
                  && this.lastDraw - this.firstDraw >= 3.0
                  && this.lastDraw < this.acceptedTick + 19L,
               this.expected + " " + this.submitted()
            );
            HageQa.result(a, label + "_decoded_once", one && snap == (this.boots && book.equals("luck") ? 1 : 0), recent.toString());
            if (e != null) {
               this.sameFeet(a, label, book);
            }

            if (this.nearWall && e != null) {
               boolean bodyStays = this.poseFrames
                  .stream()
                  .anyMatch(
                     f -> f.tick() - e.startTick() >= 2.0
                        && f.tick() - e.startTick() < 7.0
                        && Math.abs(Mth.wrapDegrees(f.bodyYaw() - e.yaw())) < 5.0F
                        && Math.abs(f.lookYaw() - 65.0F) < 1.0F
                  );
               HageQa.result(a, label + "_yaw_and_wall", bodyStays, "accepted yaw " + e.yaw() + ", camera yaw " + mc.player.getYRot());
            }
         }
      );
      s.waitFor(label + "_cooldown_elapsed", GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() >= this.lastPress + (label.startsWith("magna_") ? 72 : 41));
   }

   private void airborneTrial(ClientAudit.Script s, String label, String clip, int side, int forward) {
      s.action(label + "_stage_jump", GAME, 0.0F, (mc, a) -> this.inAir = true);
      this.trial(s, label, clip, side, forward, false);
      s.action(label + "_end_jump", GAME, 0.0F, (mc, a) -> this.inAir = false);
   }

   private void sameFeet(ClientAudit.Script a, String label, String book) {
      int matched = 0;
      double maxError = 0.0;
      double maxLag = 0.0;

      for (DodgePresentationScenario.BookFrame at : this.bookFrames) {
         DodgePresentationScenario.PoseFrame body = this.poseFrames.stream().filter(f -> Math.abs(f.tick - at.tick) < 0.002).findFirst().orElse(null);
         if (body != null) {
            matched++;
            maxError = Math.max(maxError, at.feet.distanceTo(body.submittedFeet));
            maxLag = Math.max(maxLag, body.entityAlong - body.drawnFeetAlong);
         }
      }

      HageQa.result(
         a,
         label + "_body_shadow_and_book_share_interpolated_feet",
         matched >= 3 && maxError < 0.05 && (!book.equals("heath") || maxLag > 0.1),
         "matched=" + matched + ", max book/shadow origin error=" + maxError + ", max presentation lag behind physics=" + maxLag
      );
   }

   private static boolean positional(DodgePresentationScenario.Voice voice, Vec3 at) {
      return !voice.relative
         && Math.abs(voice.gain - 0.75) < 0.01
         && Math.abs(voice.pitch - 1.0F) < 0.01
         && new Vec3(voice.x, voice.y, voice.z).distanceTo(at) < 0.12;
   }

   private void denied(ClientAudit.Script s, String label, int button) {
      s.action(label + "_physical_press", GAME, 0.0F, (mc, a) -> {
         this.before = stamp(ClientDodge.accepted(mc.player));
         this.lastPress = mc.level.getGameTime();
         this.voicesAtPress = this.voices.size();
         this.resetDraw(mc.player.getId(), "r");
         this.tap(mc, button);
      });
      s.waitFor(label + "_server_and_mixer_settle", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() >= this.lastPress + 12L);
      s.action(label + "_silent", GAME, 0.0F, (mc, a) -> {
         boolean unchanged = this.before == stamp(ClientDodge.accepted(mc.player));
         Map result = Map.of("acceptedStampUnchanged", unchanged, "newChannels", this.voices.size() - this.voicesAtPress, "dodgeDraws", this.draws);
         this.cases.put(label, result);
         HageQa.result(a, label + "_no_presentation", unchanged && this.voices.size() == this.voicesAtPress && this.draws == 0, result.toString());
      });
   }

   private void wall(ClientAudit.Script s) {
      s.action("place_wall_at_two_blocks", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.nearWall = true;

         for (int y = 0; y < 2; y++) {
            for (int z = -2; z <= 2; z++) {
               BlockPos pos = BlockPos.containing(this.lane).offset(-2, y, z);
               this.wall.put(pos, p.level().getBlockState(pos));
               p.level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
         }

         return null;
      }));
      this.trial(s, "mars_wall_turn", "r", 1, 0, false);
      s.action("restore_collision_wall", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.nearWall = false;
         this.wall.forEach((pos, state) -> p.level().setBlockAndUpdate(pos, state));
         return null;
      }));
   }

   private void titan(ClientAudit.Script s) {
      s.action("raise_nemean_armor", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         HageQa.castPage(mc, "mars_nemean_armor");
      });
      s.waitFor("nemean_windup_slows_owner", GAME, 0.0F, 3.0F, mc -> CloverMarsStatus.of(mc.player).speed() < 1.0F);
      this.denied(s, "mars_nemean_windup", 342);
      s.waitFor("frontal_nemean_armor", GAME, 0.0F, 6.0F, mc -> CloverMarsStatus.of(mc.player).armorHp() > 0.0F);
      s.action("earn_two_facets_from_frontal_hits", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         Husk foe = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         foe.setNoAi(true);
         foe.snapTo(p.getX(), p.getY(), p.getZ() + 4.0, 180.0F, 0.0F);
         p.level().addFreshEntity(foe);

         for (int i = 0; i < 2; i++) {
            p.invulnerableTime = 0;
            p.hurtServer(p.level(), p.damageSources().mobAttack(foe), 3.0F);
         }

         foe.discard();
         return null;
      }));
      s.waitFor("titan_earned", GAME, 0.0F, 5.0F, mc -> CloverMarsStatus.of(mc.player).facets() >= 2);
      s.action("activate_titan", GAME, 0.0F, (mc, a) -> ClientAudit.Script.tapKey(mc, ClientModes.SPIRIT_DIVE));
      s.waitFor("titan_is_active", GAME, 0.0F, 8.0F, mc -> CloverMarsStatus.of(mc.player).titanHp() > 0.0F);
      this.denied(s, "mars_mounted_titan", 342);
      s.action("dismount_titan", GAME, 0.0F, (mc, a) -> ClientAudit.Script.tapKey(mc, ClientModes.SPIRIT_DIVE));
      s.waitFor("titan_gone", GAME, 0.0F, 8.0F, mc -> CloverMarsStatus.of(mc.player).titanHp() <= 0.0F);
   }

   private void rimed(ClientAudit.Script s) {
      s.action("stage_opposing_ice_spells", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         p.teleportTo(p.level(), this.lane.x, this.lane.y, this.lane.z, Set.of(), 0.0F, 9.0F, true);
         this.iceCaster = (Mob)EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
         this.iceCaster.setNoAi(true);
         this.iceCaster.snapTo(this.lane.x, this.lane.y, this.lane.z - 4.0, 0.0F, 0.0F);
         p.level().addFreshEntity(this.iceCaster);
         HageQa.result(a, "opponent_cast_ground_freeze", CloverHeathCombat.npcCast(this.iceCaster, "heath_ground_freeze", p::position), "real ice cast");
         return null;
      }));
      s.waitFor("two_live_rime_stacks", GAME, 0.0F, 8.0F, mc -> CloverHeathStatus.of(mc.player).frost() == 2);
      s.waitFor("enemy_ready_for_fang", GAME, 0.0F, 9.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> !CloverHeathCombat.busy(this.iceCaster));
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.action("oppose_with_heavenly_ice_fang", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         HageQa.result(a, "opponent_cast_fang", CloverHeathCombat.npcCast(this.iceCaster, "heath_heavenly_ice_fang", p::position), "real ice cast");
         return null;
      }));
      s.waitFor("grounded_thawed_with_three_rime_stacks", GAME, 0.0F, 9.0F, mc -> {
         CloverHeathStatus state = CloverHeathStatus.of(mc.player);
         return state.frost() == 3 && state.frozenEnd() <= mc.level.getGameTime() && state.speed() > 0.0F && mc.player.onGround();
      });
      s.action("remove_enemy_caster", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.iceCaster.discard();
         return null;
      }));
      this.trial(s, "heath_three_rime", "l", -1, 0, false);
      s.waitFor("rime_naturally_clears", GAME, 0.0F, 10.0F, mc -> CloverHeathStatus.of(mc.player).frost() == 0);
   }

   private void observer(ClientAudit.Script s) {
      s.action("spectate_peer_in_first_person", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SPECTATOR);
         p.teleportTo(p.level(), this.lane.x, this.lane.y + 1.0, this.lane.z - 3.0, Set.of(), 0.0F, 9.0F, true);
         this.peer = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "DodgePeer"));
         CloverPlayerGrimoire.bind(this.peer, CloverGrimoires.book("heath"));
         this.peer.snapTo(this.lane.x + 1.0, this.lane.y, this.lane.z + 3.0, 0.0F, 0.0F);
         this.peer.setOnGround(true);
         p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.peer)));
         p.level().addNewPlayer(this.peer);
         return null;
      }));
      s.waitFor("spectator_mode_synced", GAME, 0.0F, 7.0F, mc -> mc.player.isSpectator());
      s.action("choose_spectator_first_person", GAME, 0.0F, (mc, a) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      s.waitFor(
         "first_person_view_of_tracked_player",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.player.isSpectator()
            && mc.options.getCameraType() == CameraType.FIRST_PERSON
            && mc.level.getEntity(this.peer.getId()) instanceof RemotePlayer
      );
      this.denied(s, "spectator_own_dodge", 86);
      s.action("start_remote_native_ice_dodge", GAME, 0.0F, (mc, a) -> {
         this.resetDraw(this.peer.getId(), "l");
         this.voicesAtPress = this.voices.size();
         this.lastPress = mc.level.getGameTime();
         boolean accepted = HageQa.onServer(mc, p -> CloverHeathCombat.defend(this.peer, 2, -1, 0));
         HageQa.result(a, "peer_server_accepted", accepted, "server player " + this.peer.getId());
      });
      s.waitFor(
         "spectator_received_and_rendered_remote_dodge",
         GAME,
         0.0F,
         5.0F,
         mc -> mc.level.getEntity(this.peer.getId()) instanceof RemotePlayer remote && ClientDodge.accepted(remote) != null && this.draws >= 2
      );
      s.capture("tracked_ice_dodge_first_person_spectator", GAME, 0.0F);
      s.waitFor("remote_recovery", GAME, 0.0F, 5.0F, mc -> mc.level.getGameTime() >= this.lastPress + 24L);
      s.action(
         "verify_tracked_pose_position_and_real_world_channel",
         GAME,
         0.0F,
         (mc, a) -> {
            RemotePlayer remote = (RemotePlayer)mc.level.getEntity(this.peer.getId());
            CloverDodgePayload e = ClientDodge.accepted(remote);
            List<DodgePresentationScenario.Voice> recent = List.copyOf(this.voices.subList(this.voicesAtPress, this.voices.size()));
            Vec3 position = HageQa.onServer(mc, p -> this.peer.position());
            LinkedHashMap<String, Object> m = new LinkedHashMap<>();
            m.put("event", e);
            m.put("remoteDraws", this.submitted());
            m.put("observedFeet", remote.position());
            m.put("serverFeet", position);
            m.put("decoded", recent);
            m.put("camera", mc.options.getCameraType());
            m.put("drawnFrames", List.copyOf(this.poseFrames));
            this.cases.put("tracked_heath", m);
            HageQa.result(
               a,
               "spectator_sees_and_hears_real_remote_ice_dodge",
               e != null
                  && e.entityId() == remote.getId()
                  && e.strafe() == -1
                  && e.forward() == 0
                  && e.origin().add(e.travel()).distanceTo(position) < 0.05
                  && position.distanceTo(remote.position()) < 0.15
                  && this.draws >= 3
                  && this.knee > 2.0
                  && !this.recovered.isEmpty()
                  && recent.size() == 1
                  && positional(recent.getFirst(), e.origin())
                  && e.origin().distanceTo(mc.player.position()) > 4.0
                  && mc.options.getCameraType() == CameraType.FIRST_PERSON,
               m.toString()
            );
         }
      );
   }

   private void restore(Minecraft mc, ClientAudit.Script a) throws Exception {
      CharacterRenderer.observeAvatarDraws(null);
      CloverBookFloatRenderer.observeMotion(null);
      NeoForge.EVENT_BUS.unregister(this.listen);
      NeoForge.EVENT_BUS.unregister(this.listenServer);
      this.movie.finish();
      Files.writeString(a.output().resolve("dodge-cases.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.cases));
      bind(this.savedMod, this.savedKey);
      HageQa.onServer(mc, p -> {
         if (this.peer != null) {
            p.level().removePlayerImmediately(this.peer, RemovalReason.UNLOADED_WITH_PLAYER);
            p.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.peer.getUUID())));
         }

         p.setData(CloverAttachments.UNLOCK_MARKS, this.marks);
         this.landmarks.forEach((pos, state) -> p.level().setBlockAndUpdate(pos, state));
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
         p.setGameMode(this.mode);
         p.setHealth(this.health);
         p.getFoodData().setFoodLevel(this.food);
         CloverMana.set(p, this.mana);
         CloverPages.refresh(p);
         return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
      });
      if (BattleMode.on() != this.oldBattle) {
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      }

      mc.options.setCameraType(this.camera);
      this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
   }

   private record BookFrame(double tick, Vec3 feet, Vec3 book) {
   }

   private record Draws(int count, double firstTick, double lastTick, double jointDegrees, String recovered) {
   }

   private record PoseFrame(
      double tick, long nanoTime, float bodyYaw, float lookYaw, double entityAlong, double drawnFeetAlong, double drawnRootAlong, Vec3 submittedFeet
   ) {
   }

   private record ServerFrame(long tick, float heading, boolean onGround) {
   }

   private record Voice(String sound, double x, double y, double z, boolean relative, float gain, float pitch, long nanoTime, long levelTick) {
   }
}
