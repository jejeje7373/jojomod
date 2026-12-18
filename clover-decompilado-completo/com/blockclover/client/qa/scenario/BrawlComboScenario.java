package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverFpArmPlayer;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.mixin.CastSoundChannelAccessor;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;
import org.lwjgl.openal.AL10;

public final class BrawlComboScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double GAP = 1.4;
   private static final int SPOT = 320;
   private static final int CLICK_EVERY = 3;
   private static final List<String> IMPACTS = List.of("jab_hit", "cross_hit", "hook_hit", "kick_hit", "overhand_hit");
   private static final String SOUND_PREFIX = "moves/brawl_";
   private final List<BrawlComboScenario.Start> starts = new CopyOnWriteArrayList<>();
   private final List<BrawlComboScenario.Hit> hits = new CopyOnWriteArrayList<>();
   private final List<BrawlComboScenario.Channel> channels = new CopyOnWriteArrayList<>();
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private final Consumer<PlaySoundSourceEvent> listen = event -> {
      SoundInstance sound = event.getSound();
      Identifier id = sound.getIdentifier();
      if ("blockclover".equals(id.getNamespace()) && id.getPath().startsWith("moves/brawl_") && id.equals(sound.getSound().getLocation())) {
         int source = ((CastSoundChannelAccessor)event.getChannel()).blockclover$source();
         int buffer = AL10.alGetSourcei(source, 4105);
         int bytesPerSecond = AL10.alGetBufferi(buffer, 8193) * AL10.alGetBufferi(buffer, 8195) * AL10.alGetBufferi(buffer, 8194) / 8;
         double seconds = bytesPerSecond > 0 ? (double)AL10.alGetBufferi(buffer, 8196) / bytesPerSecond : 0.0;
         String cue = id.getPath().substring("moves/brawl_".length());
         boolean overlap = cue.equals("swing")
            && this.channels
               .stream()
               .anyMatch(
                  earlier -> !earlier.cue().equals("swing")
                     && AL10.alIsSource(earlier.source())
                     && AL10.alGetSourcei(earlier.source(), 4105) == earlier.buffer()
                     && AL10.alGetSourcei(earlier.source(), 4112) == 4114
                     && AL10.alGetSourcef(earlier.source(), 4132) > 0.075F
               );
         this.channels.add(new BrawlComboScenario.Channel(sound, cue, source, buffer, seconds, overlap));
      }
   };
   @Nullable
   private volatile UUID target;
   private volatile int targetId = -1;
   private volatile int strawId = -1;
   private volatile Vec3 at = Vec3.ZERO;
   private volatile boolean recording;
   private volatile boolean idle = true;
   @Nullable
   private CloverComboService.Running last;
   private int age;
   private int from;
   private int idleTicks;
   private int grabbed = -1;
   private boolean clicked;
   private boolean lastClick;
   private boolean sawFp;
   private int bodySteps;
   @Nullable
   private ArmorStand sideCamera;

   @Override
   public String description() {
      return "Battle-grimoire and bandit-leader Basic Brawl: five poses, chain gates, server contacts and decoded swing/impact sounds";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      CloverComboDef combo = CloverComboDef.get("basic_brawl");
      Item grimoire = (Item)BuiltInRegistries.ITEM.getValue(BlockClover.id("magna_grimoire"));
      script.check("approved_rigid_overhand_tracks", GAME, 0.0F, mc -> BrawlNpcQa.approvedTracks(combo));
      script.action("alive", ClientAudit.AnyScreen.class, 0.5F, (mc, s) -> {
         if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      script.command("noon", GAME, 1.0F, "time set noon");
      script.action("prepare", GAME, 1.2F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS, SoundSource.NEUTRAL)) {
            OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
            this.volumes.put(bus, (Double)knob.get());
            knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
         }

         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.listen);
         NeoForge.EVENT_BUS.addListener(this::onServerTick);
         NeoForge.EVENT_BUS.addListener(this::onDamage);
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer player = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
            ServerLevel level = server.overworld();
            player.setGameMode(GameType.SURVIVAL);
            player.setHealth(player.getMaxHealth());
            player.getInventory().setItem(0, new ItemStack(grimoire));
            player.getInventory().setSelectedSlot(0);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.getInventory().setItem(1, new ItemStack(Items.STICK));
            this.at = new Vec3(320.5, level.getChunk(20, 20).getHeight(Types.MOTION_BLOCKING, 320, 320) + 1, 320.5);
            player.teleportTo(level, this.at.x, this.at.y, this.at.z, Set.of(), 0.0F, 10.0F, true);
            level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(48.0)).forEach(Entity::discard);
            Mob dummy = (Mob)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            dummy.setNoAi(true);
            dummy.setPersistenceRequired();
            dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
            dummy.setHealth(400.0F);
            dummy.snapTo(this.at.x, this.at.y, this.at.z + 1.4, 0.0F, 0.0F);
            level.addFreshEntity(dummy);
            this.target = dummy.getUUID();
            this.targetId = dummy.getId();
            this.recording = true;
         });
         mc.player.getInventory().setSelectedSlot(0);
      });
      script.waitFor(
         "target_ready", GAME, 2.5F, 15.0F, mc -> this.targetId >= 0 && this.look(mc) && mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem
      );
      battleMode(script, "grimoire_brawl", true);
      this.stage(script, "fp", 1.4, (mc, s) -> {});
      script.waitFor("five_steps", GAME, 0.5F, 15.0F, mc -> this.chain(mc, script, combo, "fp"));
      script.check("steps_in_order_on_chain_ticks", GAME, 0.1F, mc -> {
         List<BrawlComboScenario.Start> run = this.starts.subList(this.from, this.starts.size());
         script.log("steps " + run);

         for (int i = 0; i < combo.steps().size(); i++) {
            if (run.size() <= i || run.get(i).step() != i || i > 0 && run.get(i).tick() - run.get(i - 1).tick() != combo.step(i - 1).chain()) {
               return false;
            }
         }

         return run.size() == combo.steps().size();
      });
      script.check("one_combo_blow_per_contact", GAME, 0.15F, mc -> {
         long first = this.starts.get(this.from).tick();
         List<BrawlComboScenario.Hit> got = this.hits.stream().filter(h -> h.tick() >= first).toList();
         script.log("hits " + got);
         if (got.size() != combo.steps().size()) {
            return false;
         } else {
            for (int i = 0; i < got.size(); i++) {
               BrawlComboScenario.Start st = this.starts.get(this.from + i);
               if (!got.get(i).strike() || got.get(i).tick() != st.tick() + combo.step(i).hits()[0] || !(got.get(i).amount() > 0.0F)) {
                  return false;
               }
            }

            return true;
         }
      });
      script.check("first_person_arms", GAME, 0.2F, mc -> this.sawFp);
      this.audioCheck(script, "player_chain_decoded_sounds", SoundSource.PLAYERS, 5, IMPACTS);
      this.stage(script, "side", 1.4, (mc, s) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.sideCamera(mc);
      });
      script.waitFor("side_steps", GAME, 0.8F, 15.0F, mc -> {
         this.sideCamera(mc);
         return this.chain(mc, script, combo, "side");
      });
      script.action("own_camera", GAME, 0.1F, (mc, s) -> mc.setCameraEntity(mc.player));
      this.stage(script, "shoulder", 1.4, (mc, s) -> {});
      script.waitFor(
         "crosshair_on_target", GAME, 0.8F, 5.0F, mc -> this.aim(mc) && mc.hitResult instanceof EntityHitResult e && e.getEntity().getId() == this.targetId
      );
      script.waitFor("jab", GAME, 0.0F, 5.0F, mc -> this.clickOnce(mc));
      script.capture("third_person_jab", GAME, 0.1F);
      script.waitFor("jab_ended", GAME, 0.15F, 5.0F, mc -> {
         this.aim(mc);
         this.idleTicks = this.idle ? this.idleTicks + 1 : 0;
         return this.idleTicks > 6;
      });
      script.waitFor("click_after_the_window", GAME, 0.1F, 5.0F, mc -> this.clickOnce(mc));
      script.check("reset_to_step_1", GAME, 0.1F, mc -> {
         List<BrawlComboScenario.Start> tail = this.starts.subList(Math.max(0, this.starts.size() - 2), this.starts.size());
         script.log("after the window " + tail);
         return tail.size() == 2 && tail.get(0).step() == 0 && tail.get(1).step() == 0;
      });
      script.check("third_person_pose", GAME, 0.15F, mc -> {
         script.log("battle-grimoire rendered step mask " + Integer.toBinaryString(this.bodySteps));
         return this.bodySteps == (1 << combo.steps().size()) - 1;
      });
      this.stage(script, "near_block", 1.4, (mc, s) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      script.waitFor("aim_ground_near", GAME, 0.8F, 5.0F, BrawlComboScenario::ground);
      this.click(script, "click_ground_near");
      script.check("block_click_swings_at_a_close_target", GAME, 0.3F, mc -> this.starts.size() == this.from + 1);
      this.stage(script, "far_block", 8.0, (mc, s) -> {});
      battleMode(script, "book_mining", false);
      script.waitFor("aim_ground_far", GAME, 1.0F, 5.0F, mc -> ground(mc) && this.idle);
      this.click(script, "click_ground_far");
      script.check("block_click_mines_with_no_target", GAME, 0.4F, mc -> this.starts.size() == this.from && !attackEvent(mc, false));
      battleMode(script, "grimoire_miss", true);
      script.action("look_up", GAME, 0.45F, (mc, s) -> mc.player.setXRot(-60.0F));
      script.waitFor("sky", GAME, 0.5F, 3.0F, mc -> mc.hitResult != null && mc.hitResult.getType() == Type.MISS);
      this.click(script, "click_sky");
      script.waitFor("ground_in_a_step", GAME, 0.0F, 3.0F, mc -> {
         boolean on = ground(mc);
         return on && !this.idle;
      });
      script.action("click_ground_in_a_step", GAME, 0.0F, (mc, s) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      script.waitFor("second_step", GAME, 0.0F, 2.0F, mc -> this.starts.size() == this.from + 2);
      script.check("held_key_neither_mines_nor_swings", GAME, 0.0F, mc -> {
         boolean cancelled = true;

         for (int i = 0; i < 8; i++) {
            cancelled &= attackEvent(mc, true);
         }

         return cancelled;
      });
      script.check("no_auto_combo", GAME, 0.8F, mc -> this.idle && this.starts.size() == this.from + 2);
      this.audioCheck(script, "two_missed_attacks_only_swing", SoundSource.PLAYERS, 2, List.of());
      this.stage(
         script,
         "straw",
         12.0,
         (mc, s) -> {
            IntegratedServer server = mc.getSingleplayerServer();
            server.execute(
               () -> {
                  ServerPlayer player = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
                  QuestService.state(player).started = true;
                  Entity straw = ((EntityType)BuiltInRegistries.ENTITY_TYPE.getValue(BlockClover.id("training_dummy")))
                     .create(player.level(), EntitySpawnReason.COMMAND);
                  BlockPos post = BlockPos.containing(this.at.x, this.at.y, this.at.z + 3.0);

                  for (int up = 0; up < 2; up++) {
                     player.level().setBlockAndUpdate(post.above(up), Blocks.SPRUCE_FENCE.defaultBlockState());
                  }

                  straw.snapTo(post.getX() + 0.5, this.at.y, post.getZ() + 0.5, 0.0F, 0.0F);
                  player.level().addFreshEntity(straw);
                  this.strawId = straw.getId();
               }
            );
         }
      );
      script.waitFor("crosshair_on_straw", GAME, 0.8F, 5.0F, mc -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(10.0F);
         return mc.hitResult instanceof EntityHitResult e && e.getEntity().getId() == this.strawId;
      });
      this.click(script, "click_straw");
      script.capture("straw_dummy_jab", GAME, 0.4F);
      script.check(
         "straw_dummy_takes_the_combo",
         GAME,
         0.6F,
         mc -> this.starts.size() == this.from + 1 && mc.level.getEntity(this.strawId) instanceof DrillProp prop && prop.sinceHit() >= 0L
      );
      this.audioCheck(script, "straw_dummy_jab_sounds_once", SoundSource.PLAYERS, 1, List.of("jab_hit"));
      script.action("straw_gone", GAME, 0.2F, (mc, s) -> mc.getSingleplayerServer().execute(() -> {
         Entity straw = mc.getSingleplayerServer().overworld().getEntity(this.strawId);

         for (int up = 0; up < 2; up++) {
            straw.level().removeBlock(straw.blockPosition().above(up), false);
         }

         straw.discard();
      }));
      this.stage(script, "slot", 1.4, (mc, s) -> {});
      script.waitFor("kick", GAME, 0.8F, 10.0F, mc -> {
         this.look(mc);
         if (this.age == 0) {
            this.from = this.starts.size();
         }

         boolean kick = this.starts.stream().skip(this.from).anyMatch(st -> st.step() == 3);
         if (kick) {
            mc.player.getInventory().setSelectedSlot(1);
         } else if (this.age++ % 3 == 0) {
            KeyMapping.click(mc.options.keyAttack.getKey());
         }

         return kick;
      });
      script.check("slot_stops_the_combo", GAME, 0.8F, mc -> {
         BrawlComboScenario.Start kick = this.starts.getLast();
         script.log("slot: " + this.starts.subList(this.from, this.starts.size()) + " last hit " + this.hits.getLast());
         return this.idle && kick.step() == 3 && this.hits.getLast().tick() < kick.tick() + combo.step(3).hits()[0];
      });
      script.action("cleanup", GAME, 1.0F, (mc, s) -> {
         this.recording = false;
         mc.player.getInventory().setSelectedSlot(0);
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            Inventory inventory = ((ServerPlayer)server.getPlayerList().getPlayers().getFirst()).getInventory();
            inventory.setItem(0, ItemStack.EMPTY);
            inventory.setItem(1, ItemStack.EMPTY);
            Entity dummy = this.target == null ? null : server.overworld().getEntity(this.target);
            if (dummy != null) {
               dummy.discard();
            }
         });
      });
      script.action("listen_for_bandit", GAME, 0.0F, (mc, s) -> this.channels.clear());
      new BrawlNpcQa().add(script, combo, () -> this.at);
      this.audioCheck(script, "bandit_chain_decoded_sounds", SoundSource.NEUTRAL, 5, IMPACTS);
      script.action("restore_audio", GAME, 0.0F, (mc, s) -> {
         NeoForge.EVENT_BUS.unregister(this.listen);
         this.volumes.forEach((bus, volume) -> mc.options.getSoundSourceOptionInstance(bus).set(volume));
      });
      script.done(GAME, 1.5F);
   }

   private static void battleMode(ClientAudit.Script script, String name, boolean enabled) {
      script.action(name + "_toggle", GAME, 0.2F, (mc, s) -> {
         if (BattleMode.on() != enabled) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      script.waitFor(name + "_mode", GAME, 0.3F, 4.0F, mc -> BattleMode.on() == enabled && mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem);
   }

   private void audioCheck(ClientAudit.Script script, String name, SoundSource bus, int swings, List<String> impacts) {
      script.check(
         name,
         GAME,
         0.2F,
         mc -> {
            Map<String, Integer> actual = new TreeMap<>();
            Map<String, Double> lengths = new TreeMap<>();

            for (BrawlComboScenario.Channel channel : this.channels) {
               actual.merge(channel.cue(), 1, Integer::sum);
               lengths.put(channel.cue(), Math.round(channel.seconds() * 1000.0) / 1000.0);
            }

            Map<String, Integer> expected = new TreeMap<>();
            expected.put("swing", swings);

            for (String impact : impacts) {
               expected.merge(impact, 1, Integer::sum);
            }

            long overlaps = this.channels.stream().filter(BrawlComboScenario.Channel::overlapsPriorHit).count();
            script.log(name + " channels " + actual + ", decoded seconds " + lengths + ", overlapping steps " + overlaps);
            return actual.equals(expected)
               && this.channels.stream().allMatch(channel -> channel.sound().getSource() == bus && channel.seconds() >= 0.64 && channel.seconds() < 1.0)
               && (impacts.size() != IMPACTS.size() || overlaps > 0L);
         }
      );
      if (impacts.size() == IMPACTS.size()) {
         script.waitFor(
            name + "_finished_naturally",
            GAME,
            0.0F,
            4.0F,
            mc -> !this.channels.isEmpty() && this.channels.stream().noneMatch(channel -> mc.getSoundManager().isActive(channel.sound()))
         );
      }
   }

   private void stage(ClientAudit.Script script, String name, double gap, ClientAudit.Action then) {
      script.action("stage_" + name, GAME, 0.9F, (mc, s) -> {
         this.age = 0;
         this.lastClick = false;
         this.channels.clear();
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer player = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(player.level(), this.at.x, this.at.y, this.at.z, Set.of(), 0.0F, 10.0F, true);
            Entity dummy = player.level().getEntity(this.target);
            dummy.setDeltaMovement(Vec3.ZERO);
            dummy.snapTo(this.at.x, this.at.y, this.at.z + gap, 0.0F, 0.0F);
         });
         then.run(mc, s);
      });
      script.waitFor("staged_" + name, GAME, 0.95F, 5.0F, mc -> this.idle);
   }

   private void click(ClientAudit.Script script, String name) {
      script.action(name, GAME, 0.0F, (mc, s) -> {
         this.from = this.starts.size();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      script.waitFor(name + "_done", GAME, 0.0F, 1.0F, mc -> true);
   }

   private boolean chain(Minecraft mc, ClientAudit.Script script, CloverComboDef combo, String view) {
      this.look(mc);
      if (this.age == 0) {
         this.from = this.starts.size();
         this.grabbed = -1;
      }

      if (this.age++ % 3 == 0 && !this.lastClick) {
         this.lastClick = this.starts.stream().skip(this.from).anyMatch(st -> st.step() == combo.steps().size() - 2);
         KeyMapping.click(mc.options.keyAttack.getKey());
      }

      double now = mc.level.getGameTime();
      ClientCombos.Run run = ClientCombos.current(mc.player.getId(), now);
      if (run != null) {
         Vec3 ahead = mc.player.position().add(0.0, 0.0, 1.1);
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> server.overworld().getEntity(this.target).setPos(ahead));
         this.sawFp = this.sawFp | CloverPlayerAnimations.firstPersonMode() == CloverFpArmPlayer.Mode.FULL;
         if (view.equals("side") && BrawlNpcQa.rendered(mc, mc.player, run)) {
            this.bodySteps = this.bodySteps | 1 << run.start.step();
         }

         if (run.start.step() > this.grabbed && run.local(now) >= run.step.hits()[0]) {
            this.grabbed = run.start.step();
            script.log(view + " capture of step " + (this.grabbed + 1) + " at " + run.local(now));
            Screenshot.grab(script.output().toFile(), view + "_step" + (this.grabbed + 1) + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
         }
      }

      return this.starts.size() - this.from >= combo.steps().size() && this.idle;
   }

   private static boolean ground(Minecraft mc) {
      mc.player.setYRot(0.0F);
      mc.player.setXRot(75.0F);
      return mc.hitResult != null && mc.hitResult.getType() == Type.BLOCK;
   }

   private static boolean attackEvent(Minecraft mc, boolean held) {
      mc.options.keyAttack.setDown(held);
      boolean cancelled = ClientHooks.onClickInput(0, mc.options.keyAttack, InteractionHand.MAIN_HAND).isCanceled();
      mc.options.keyAttack.setDown(false);
      return cancelled;
   }

   private void sideCamera(Minecraft mc) {
      if (this.sideCamera == null) {
         this.sideCamera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      }

      Vec3 eye = mc.player.position().add(-0.2, 1.2, 0.6);
      this.sideCamera.snapTo(eye.x, eye.y - this.sideCamera.getEyeHeight(), eye.z, -90.0F, 0.0F);
      this.sideCamera.setYHeadRot(-90.0F);
      mc.setCameraEntity(this.sideCamera);
   }

   private boolean aim(Minecraft mc) {
      Entity e = mc.level.getEntity(this.targetId);
      if (e == null) {
         return false;
      } else {
         float[] wanted = CloverAimMath.rotation(e.getBoundingBox().getCenter().subtract(mc.gameRenderer.mainCamera().position()));
         float lo = -90.0F;
         float hi = 90.0F;

         for (int i = 0; i < 30; i++) {
            float mid = (lo + hi) / 2.0F;
            if (CloverCameraMath.cameraPitch(mid, CloverClientConfig.cameraTilt()) < wanted[1]) {
               lo = mid;
            } else {
               hi = mid;
            }
         }

         mc.player.setYRot(wanted[0]);
         mc.player.setXRot(lo);
         return true;
      }
   }

   private boolean clickOnce(Minecraft mc) {
      this.aim(mc);
      if (!this.clicked && !(mc.hitResult instanceof EntityHitResult)) {
         return false;
      } else if (!this.clicked) {
         this.clicked = true;
         this.from = this.starts.size();
         KeyMapping.click(mc.options.keyAttack.getKey());
         return false;
      } else if (this.starts.size() > this.from) {
         this.clicked = false;
         return true;
      } else {
         return false;
      }
   }

   private boolean look(Minecraft mc) {
      Entity e = mc.level != null && this.targetId >= 0 ? mc.level.getEntity(this.targetId) : null;
      if (e != null && mc.player != null) {
         Vec3 d = e.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
         mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
         mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
         return true;
      } else {
         return false;
      }
   }

   private void onServerTick(Post event) {
      if (this.recording && !event.getServer().getPlayerList().getPlayers().isEmpty()) {
         ServerPlayer player = (ServerPlayer)event.getServer().getPlayerList().getPlayers().getFirst();
         CloverComboService.Running now = CloverComboService.running(player);
         if (now != null && (this.last == null || now.startTick() != this.last.startTick())) {
            this.starts.add(new BrawlComboScenario.Start(now.startTick(), now.step()));
         }

         this.last = now;
         this.idle = now == null;
      }
   }

   private void onDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
      if (this.recording && event.getEntity().getUUID().equals(this.target) && event.getSource().getEntity() instanceof ServerPlayer) {
         this.hits.add(new BrawlComboScenario.Hit(event.getEntity().level().getGameTime(), event.getInflictedDamage(), event.getSource().is(Combat.STRIKE)));
      }
   }

   private record Channel(SoundInstance sound, String cue, int source, int buffer, double seconds, boolean overlapsPriorHit) {
   }

   private record Hit(long tick, float amount, boolean strike) {
   }

   private record Start(long tick, int step) {
   }
}
