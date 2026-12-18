package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.mixin.CastSoundChannelAccessor;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.openal.AL10;

public final class LocalPlayerAudioScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int X = 928;
   private static final int Z = 824;
   private final List<LocalPlayerAudioScenario.ChannelSample> samples = new CopyOnWriteArrayList<>();
   private final Map<BlockPos, BlockState> stage = new HashMap<>();
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private volatile boolean recording;
   private volatile int walker = -1;
   private volatile boolean drivePerson;
   private int floor;
   private Mob target;
   private CameraType camera;
   private boolean battle;
   private boolean flying;
   private CloverPlayerGrimoire books;
   private GameType mode;
   private Vec3 home;
   private ResourceKey<Level> dimension;
   private float yaw;
   private float pitch;
   private double mana;
   private ItemStack hand;

   @Override
   public String description() {
      return "Local player running, crouching, M1 and casting SFX stay centered on OpenAL with right shoulder camera while NPC SFX stay positional";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.action("stage_arena_and_right_shoulder_camera", GAME, 0.3F, this::stage);
      s.waitFor("player_grounded_on_grass", GAME, 0.4F, 10.0F, mc -> mc.player.onGround() && Math.abs(mc.player.getX() - 928.5) < 0.3);
      s.action(
         "verify_right_shoulder_camera_active",
         GAME,
         0.2F,
         (mc, a) -> {
            Vec3 camPos = mc.gameRenderer.mainCamera().position();
            Vec3 playerPos = mc.player.position();
            double lateral = playerPos.x - camPos.x;
            HageQa.result(
               a,
               "right_shoulder_camera_offset",
               mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK && lateral > 1.0,
               "lateral offset " + lateral + " blocks, camera " + camPos + ", player " + playerPos
            );
         }
      );
      s.action("run_on_grass", GAME, 0.0F, (mc, a) -> {
         this.clearSamples();
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.waitFor("grass_run_steps_decoded", GAME, 0.0F, 8.0F, mc -> this.count(c -> c.id().startsWith("blockclover:footstep/player/grass_run")) >= 2L);
      s.action(
         "check_grass_run_centered",
         GAME,
         0.0F,
         (mc, a) -> {
            releaseMovement(mc);
            this.verifyCentered(a, "run_grass_centered", c -> c.id().startsWith("blockclover:footstep/player/grass_run"));
            List<LocalPlayerAudioScenario.ChannelSample> vanilla = this.samples
               .stream()
               .filter(c -> c.id().startsWith("minecraft:block.") && c.id().endsWith(".step"))
               .toList();
            HageQa.result(a, "run_grass_no_vanilla_steps", vanilla.isEmpty(), "vanilla=" + vanilla);
         }
      );
      s.action("move_to_stone_and_run", GAME, 0.2F, (mc, a) -> this.teleport(mc, 935.5, 824.5, 0.0F, 10.0F));
      s.waitFor("on_stone_lane", GAME, 0.3F, 6.0F, mc -> mc.player.onGround() && mc.level.getBlockState(mc.player.blockPosition().below()).is(Blocks.STONE));
      s.action("start_stone_run", GAME, 0.0F, (mc, a) -> {
         this.clearSamples();
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.waitFor("stone_run_steps_decoded", GAME, 0.0F, 8.0F, mc -> this.count(c -> c.id().startsWith("blockclover:footstep/player/dirt_run")) >= 2L);
      s.action(
         "check_stone_run_centered",
         GAME,
         0.0F,
         (mc, a) -> {
            releaseMovement(mc);
            this.verifyCentered(a, "run_stone_centered", c -> c.id().startsWith("blockclover:footstep/player/dirt_run"));
            List<LocalPlayerAudioScenario.ChannelSample> vanilla = this.samples
               .stream()
               .filter(c -> c.id().startsWith("minecraft:block.") && c.id().endsWith(".step"))
               .toList();
            HageQa.result(a, "run_stone_no_vanilla_steps", vanilla.isEmpty(), "vanilla=" + vanilla);
         }
      );
      s.action("wade_in_water", GAME, 0.2F, (mc, a) -> {
         this.teleport(mc, 935.5, 836.5, 0.0F, 10.0F);
         this.clearSamples();
         mc.options.keyUp.setDown(true);
      });
      s.waitFor(
         "water_swim_sounds_decoded",
         GAME,
         0.0F,
         10.0F,
         mc -> this.count(
               c -> c.id().equals("minecraft:entity.player.swim")
                  || c.id().equals("minecraft:entity.player.splash")
                  || c.id().equals("minecraft:entity.player.splash.high_speed")
            )
            >= 1L
      );
      s.action(
         "check_water_swim_centered",
         GAME,
         0.0F,
         (mc, a) -> {
            releaseMovement(mc);
            this.verifyCentered(
               a,
               "local_player_swim_centered",
               c -> c.id().equals("minecraft:entity.player.swim")
                  || c.id().equals("minecraft:entity.player.splash")
                  || c.id().equals("minecraft:entity.player.splash.high_speed")
            );
         }
      );
      s.action("empty_hand_m1", GAME, 0.2F, (mc, a) -> {
         this.teleport(mc, 928.5, 824.5, 0.0F, 0.0F);
         this.clearSamples();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor(
         "empty_hand_m1_decoded",
         GAME,
         0.0F,
         6.0F,
         mc -> this.count(c -> c.id().startsWith("blockclover:moves/melee_") || c.id().startsWith("blockclover:moves/brawl_")) >= 1L
      );
      s.action(
         "check_empty_hand_m1_centered",
         GAME,
         0.0F,
         (mc, a) -> this.verifyCentered(
            a, "empty_hand_m1_centered", c -> c.id().startsWith("blockclover:moves/melee_") || c.id().startsWith("blockclover:moves/brawl_")
         )
      );
      s.action("vanilla_sword_m1", GAME, 0.3F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_SWORD));
            Mob cow = (Mob)EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
            cow.setNoAi(true);
            cow.setNoGravity(true);
            cow.snapTo(928.5, this.floor, 826.5, 180.0F, 0.0F);
            p.level().addFreshEntity(cow);
            this.target = cow;
            return null;
         });
         this.clearSamples();
      });
      s.waitFor(
         "sword_held_and_target_ready",
         GAME,
         0.3F,
         6.0F,
         mc -> mc.player.getMainHandItem().is(Items.WOODEN_SWORD) && this.target != null && mc.level.getEntity(this.target.getId()) != null
      );
      s.action("swing_vanilla_sword", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(5.0F);
         HageQa.onServer(mc, p -> {
            p.attack(this.target);
            return null;
         });
      });
      s.waitFor("vanilla_m1_decoded", GAME, 0.0F, 6.0F, mc -> this.count(c -> c.id().startsWith("minecraft:entity.player.attack.")) >= 1L);
      s.action("check_vanilla_m1_centered", GAME, 0.0F, (mc, a) -> {
         this.verifyCentered(a, "vanilla_m1_centered", c -> c.id().startsWith("minecraft:entity.player.attack."));
         HageQa.onServer(mc, p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            if (this.target != null) {
               this.target.discard();
               this.target = null;
            }

            return null;
         });
      });
      s.action("prepare_casts", GAME, 0.1F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            CloverMana.refundLotus(p, 1.0);
            CloverMana.fill(p);
            return null;
         });
         this.teleport(mc, 928.5, 824.5, 0.0F, 5.0F);
      });
      this.castCheck(s, "magna", "magna_exploding_fireball", "cast_magna_centered", c -> c.id().equals("blockclover:moves/magna_exploding_fireball"));
      this.castCheck(s, "yuno", "yuno_towering_tornado", "cast_yuno_centered", c -> c.id().startsWith("blockclover:yuno/"));
      this.castCheck(s, "noelle", "noelle_sea_dragons_waterball", "cast_noelle_centered", c -> c.id().startsWith("blockclover:noelle/"));
      this.castCheck(s, "sekke", "sekke_mana_whip", "cast_sekke_centered", c -> c.id().startsWith("blockclover:sekke/"));
      this.castCheck(s, "heath", "heath_ground_freeze", "cast_heath_centered", c -> c.id().startsWith("blockclover:heath/"));
      this.castCheck(s, "mars", "mars_harpe", "cast_mars_centered", c -> c.id().startsWith("blockclover:mars/"));
      this.castCheck(s, "lotus", "lotus_smoke_garden", "cast_lotus_centered", c -> c.id().startsWith("blockclover:lotus/"));
      this.castCheck(
         s,
         "mimosa",
         "mimosa_magic_flower_guidepost",
         "cast_mimosa_centered",
         c -> c.id().startsWith("blockclover:mimosa/") || c.id().startsWith("blockclover:grimoire/book_pages_")
      );
      s.action(
         "spawn_walking_npc_on_stone",
         GAME,
         0.3F,
         (mc, a) -> {
            if (BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            this.teleport(mc, 928.5, 824.5, -90.0F, 5.0F);
            this.clearSamples();
            this.walker = HageQa.onServer(
               mc, p -> Objects.requireNonNull(CloverNpcs.spawnPerson(p.level(), "lily", new Vec3(935.5, this.floor, 824.5), 0.0F, true)).getId()
            );
            this.drivePerson = true;
         }
      );
      s.waitFor("npc_stone_steps_decoded", GAME, 0.0F, 12.0F, mc -> this.count(c -> c.id().startsWith("blockclover:footstep/dirt")) >= 2L);
      s.action(
         "check_npc_steps_remain_positional",
         GAME,
         0.0F,
         (mc, a) -> {
            this.drivePerson = false;
            List<LocalPlayerAudioScenario.ChannelSample> matches = this.samples.stream().filter(c -> c.id().startsWith("blockclover:footstep/dirt")).toList();
            List<LocalPlayerAudioScenario.ChannelSample> vanilla = this.samples
               .stream()
               .filter(c -> c.id().startsWith("minecraft:block.") && c.id().endsWith(".step"))
               .toList();
            boolean positional = !matches.isEmpty()
               && vanilla.isEmpty()
               && matches.stream()
                  .allMatch(
                     c -> !c.relative() && !c.alRelative() && c.alPos().distanceTo(new Vec3(935.5, this.floor, 824.5)) < 18.0 && c.alPos().lengthSqr() > 1.0
                  );
            HageQa.result(a, "npc_steps_stay_positional", positional, "samples=" + matches + ", vanilla=" + vanilla);
            HageQa.onServer(mc, p -> {
               Entity e = p.level().getEntity(this.walker);
               if (e != null) {
                  e.discard();
               }

               this.walker = -1;
               return null;
            });
         }
      );
      s.action("restore", GAME, 0.0F, this::restore);
      s.done(GAME, 0.1F);
   }

   private void castCheck(ClientAudit.Script s, String bookId, String moveId, String ruleName, Predicate<LocalPlayerAudioScenario.ChannelSample> matcher) {
      s.waitFor(bookId + "_prior_cast_done", GAME, 0.1F, 18.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      s.action("bind_" + bookId, GAME, 0.1F, (mc, a) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book(bookId));
            p.getCooldowns().removeCooldown(CloverItems.GRIMOIRE_COOLDOWN.orElseThrow());
            p.getCooldowns().removeCooldown(BlockClover.id(moveId));
            CloverMana.fill(p);
            return null;
         });
      });
      s.waitFor(bookId + "_bound_and_closed", GAME, 0.1F, 6.0F, mc -> !BattleMode.on() && CloverPlayerGrimoire.is(mc.player, bookId));
      s.action("open_" + bookId, GAME, 0.0F, (mc, a) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor(
         bookId + "_ready",
         GAME,
         0.1F,
         10.0F,
         mc -> BattleMode.on()
            && CloverPlayerGrimoire.is(mc.player, bookId)
            && BattleMode.bookBar()
            && BattleMode.bar() != null
            && BattleMode.bar().open() >= 6
      );
      s.action("cast_" + bookId, GAME, 0.0F, (mc, a) -> {
         this.clearSamples();
         HageQa.castPage(mc, moveId);
      });
      s.waitFor(bookId + "_audio_decoded", GAME, 0.0F, 8.0F, mc -> this.count(matcher) >= 1L);
      s.action("check_" + bookId + "_centered", GAME, 0.2F, (mc, a) -> this.verifyCentered(a, ruleName, matcher));
   }

   private void clearSamples() {
      this.samples.clear();
      this.recording = true;
   }

   private long count(Predicate<LocalPlayerAudioScenario.ChannelSample> matcher) {
      return this.samples.stream().filter(matcher).count();
   }

   private void verifyCentered(ClientAudit.Script a, String ruleName, Predicate<LocalPlayerAudioScenario.ChannelSample> matcher) {
      this.recording = false;
      List<LocalPlayerAudioScenario.ChannelSample> matches = this.samples.stream().filter(matcher).toList();
      boolean ok = !matches.isEmpty() && matches.stream().allMatch(LocalPlayerAudioScenario.ChannelSample::centered);
      HageQa.result(a, ruleName, ok, "count=" + matches.size() + ", samples=" + matches);
   }

   private static void releaseMovement(Minecraft mc) {
      mc.options.keyUp.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyShift.setDown(false);
   }

   private void stage(Minecraft mc, ClientAudit.Script s) throws Exception {
      this.camera = mc.options.getCameraType();
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      CloverClientConfig.previewFraming(new CloverClientConfig.Framing(4.5, 1.5, 0.0));
      this.battle = BattleMode.on();
      if (this.battle) {
         KeyMapping.click(BattleMode.KEY.getKey());
      }

      for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS, SoundSource.NEUTRAL)) {
         OptionInstance<Double> volume = mc.options.getSoundSourceOptionInstance(bus);
         this.volumes.put(bus, (Double)volume.get());
         volume.set(bus == SoundSource.MASTER ? 1.0E-5 : 1.0);
      }

      HageQa.onServer(mc, p -> {
         this.home = p.position();
         this.dimension = p.level().dimension();
         this.mode = p.gameMode();
         this.flying = p.getAbilities().flying;
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.mana = CloverMana.current(p);
         this.books = CloverPlayerGrimoire.of(p);
         this.hand = p.getMainHandItem().copy();
         p.setGameMode(GameType.SURVIVAL);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
         CloverMana.fill(p);
         ServerLevel level = p.level().getServer().overworld();
         this.floor = level.getChunk(58, 51).getHeight(Types.MOTION_BLOCKING, 928, 824) + 3;

         for (int dx = -2; dx <= 10; dx++) {
            for (int dz = -2; dz <= 22; dz++) {
               BlockPos pos = new BlockPos(928 + dx, this.floor - 1, 824 + dz);
               this.stage.put(pos, level.getBlockState(pos));
               boolean puddle = dx >= 6 && dx <= 8 && dz >= 12 && dz <= 18;
               if (puddle) {
                  BlockPos under = pos.below();
                  this.stage.put(under, level.getBlockState(under));
                  level.setBlockAndUpdate(under, Blocks.STONE.defaultBlockState());
                  level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
               } else {
                  level.setBlockAndUpdate(pos, dx >= 5 ? Blocks.STONE.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
               }
            }
         }

         return p.teleportTo(level, 928.5, this.floor, 824.5, Set.of(), 0.0F, 10.0F, true);
      });
      NeoForge.EVENT_BUS.addListener(this::onDecoded);
      NeoForge.EVENT_BUS.addListener(e -> {
         if (this.drivePerson && e.getEntity() instanceof CloverPerson p && p.getId() == this.walker && p.level() instanceof ServerLevel) {
            p.getMoveControl().setWantedPosition(935.5, this.floor, 842.5, Math.sqrt(0.07272727272727274) / p.getAttributeValue(Attributes.MOVEMENT_SPEED));
         }
      });
   }

   private void onDecoded(PlaySoundSourceEvent e) {
      if (this.recording) {
         SoundInstance sound = e.getSound();
         int source = ((CastSoundChannelAccessor)e.getChannel()).blockclover$source();
         boolean alRelative = AL10.alGetSourcei(source, 514) == 1;
         float[] pos = new float[3];
         AL10.alGetSourcefv(source, 4100, pos);
         this.samples
            .add(
               new LocalPlayerAudioScenario.ChannelSample(
                  sound.getIdentifier().toString(), sound.isRelative(), sound.getAttenuation(), alRelative, new Vec3(pos[0], pos[1], pos[2])
               )
            );
      }
   }

   private void teleport(Minecraft mc, double x, double z, float yRot, float xRot) throws Exception {
      HageQa.onServer(mc, p -> p.teleportTo(p.level(), x, this.floor, z, Set.of(), yRot, xRot, true));
   }

   private void restore(Minecraft mc, ClientAudit.Script a) throws Exception {
      this.recording = false;
      this.drivePerson = false;
      releaseMovement(mc);
      CloverClientConfig.clearFramingPreview();
      this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
      mc.options.setCameraType(this.camera);
      if (BattleMode.on() != this.battle) {
         KeyMapping.click(BattleMode.KEY.getKey());
      }

      HageQa.onServer(mc, p -> {
         if (this.walker >= 0) {
            Entity e = p.level().getEntity(this.walker);
            if (e != null) {
               e.discard();
            }

            this.walker = -1;
         }

         if (this.target != null) {
            this.target.discard();
            this.target = null;
         }

         ServerLevel level = p.level().getServer().overworld();
         this.stage.forEach(level::setBlockAndUpdate);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         CloverMana.set(p, this.mana);
         p.setGameMode(this.mode);
         p.getAbilities().flying = this.flying;
         p.onUpdateAbilities();
         return p.teleportTo(level.getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
      });
   }

   private record ChannelSample(String id, boolean relative, Attenuation attenuation, boolean alRelative, Vec3 alPos) {
      boolean centered() {
         return this.relative && this.attenuation == Attenuation.NONE && this.alRelative && this.alPos.lengthSqr() < 1.0E-6;
      }
   }
}
