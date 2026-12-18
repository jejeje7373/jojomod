package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.camera.CloverShoulderCamera;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class LuckBootsClearanceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 START = new Vec3(960.5, -60.0, 960.5);
   private static final List<LuckBootsClearanceScenario.Lane> LANES = List.of(
      new LuckBootsClearanceScenario.Lane("range_15", 1.5, 0.0, false, false),
      new LuckBootsClearanceScenario.Lane("range_20", 2.0, 0.0, false, false),
      new LuckBootsClearanceScenario.Lane("range_30", 3.0, 0.0, false, false),
      new LuckBootsClearanceScenario.Lane("range_40", 4.0, 0.0, false, false),
      new LuckBootsClearanceScenario.Lane("wall", 2.19, 0.0, true, false),
      new LuckBootsClearanceScenario.Lane("moving", 1.5, 0.0, false, true),
      new LuckBootsClearanceScenario.Lane("miss", 1.5, 6.0, false, false)
   );
   private final Map<String, List<LuckBootsClearanceScenario.Sample>> samples = new LinkedHashMap<>();
   private final List<String> failures = new ArrayList<>();
   private final Map<BlockPos, BlockState> wallBlocks = new LinkedHashMap<>();
   private final Consumer<Post> listener = this::sample;
   private final Consumer<Pre> hideHud = event -> event.setCanceled(true);
   private Vec3 home;
   private float yaw;
   private float pitch;
   private Difficulty difficulty;
   private GameType mode;
   private CameraType camera;
   private ItemStack held;
   private CloverPlayerGrimoire grimoire;
   private UUID owner;
   private Husk foe;
   private LuckBootsClearanceScenario.Lane lane;
   private long origin;
   private int nextKick;
   private boolean hooked;
   private volatile int frozenKick;
   private volatile long frozenTime;

   @Override
   public String description() {
      return "Solo Thunder God Boots four-kick contacts and clearance on seven native lanes";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> mc.player != null && mc.level != null);
      s.action(
         "prepare",
         ClientAudit.AnyScreen.class,
         0.0F,
         (mc, a) -> {
            if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }

            this.camera = mc.options.getCameraType();
            HageQa.onServer(
               mc,
               p -> {
                  this.owner = p.getUUID();
                  this.home = p.position();
                  this.yaw = p.getYRot();
                  this.pitch = p.getXRot();
                  this.mode = p.gameMode();
                  this.difficulty = p.level().getServer().getWorldData().getDifficulty();
                  this.grimoire = CloverPlayerGrimoire.of(p);
                  this.held = p.getMainHandItem().copy();
                  p.getInventory()
                     .setItem(p.getInventory().getSelectedSlot(), new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("luck_grimoire"))));
                  CloverPlayerGrimoire.bind(p, CloverGrimoires.book("luck"));
                  CloverPages.refresh(p);
                  p.setGameMode(GameType.SURVIVAL);
                  p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
                  p.level().getServer().tickRateManager().setFrozen(false);
                  return null;
               }
            );
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Post.class, this.listener);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, Pre.class, this.hideHud);
            this.hooked = true;
         }
      );

      for (LuckBootsClearanceScenario.Lane trial : LANES) {
         s.action("stage_" + trial.id(), GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            this.stage(p, trial);
            return null;
         }));
         s.waitFor(
            "equipped_" + trial.id(),
            GAME,
            0.0F,
            8.0F,
            mc -> mc.level.getEntity(this.foe.getId()) != null && CloverLuckStatus.of(mc.player).boots() && START.distanceTo(mc.player.position()) < 0.1
         );
         s.action("begin_" + trial.id(), GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            this.lane = trial;
            this.nextKick = 0;
            this.frozenKick = -1;
            this.origin = p.level().getGameTime();
            this.press(p);
            return null;
         }));

         for (int k = 0; k < 4; k++) {
            int index = k;
            String frame = trial.id() + "_kick_" + (k + 1);
            s.waitFor(frame + "_contact", GAME, 0.0F, 8.0F, mc -> this.frozenKick == index);
            s.action(frame + "_side", GAME, 0.0F, (mc, a) -> {
               mc.level.setTimeFromServer(this.frozenTime);
               Vec3 mid = START.add(0.0, 1.1, trial.range() / 2.0);
               ArmorStand side = new ArmorStand(mc.level, mid.x - 5.0, mid.y, mid.z);
               side.snapTo(mid.x - 5.0, mid.y - side.getEyeHeight() + 0.4, mid.z, -90.0F, 4.5F);
               side.setYHeadRot(-90.0F);
               CloverTaskCamera.setQaAllowFirstPerson(true);
               CloverShoulderCamera.setQaDisableShoulder(true);
               mc.setCameraEntity(side);
               mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
            s.capture(frame, GAME, 0.12F);
            if (trial.wall() || trial.moving() || trial.id().equals("range_15")) {
               s.action(frame + "_eyes", GAME, 0.0F, (mc, a) -> {
                  Husk defender = (Husk)mc.level.getEntity(this.foe.getId());
                  Vec3 toAttacker = mc.player.position().add(0.0, mc.player.getBbHeight() * 0.65, 0.0).subtract(defender.getEyePosition());
                  float bearing = (float)Math.toDegrees(Math.atan2(-toAttacker.x, toAttacker.z));
                  float incline = (float)(-Math.toDegrees(Math.atan2(toAttacker.y, toAttacker.horizontalDistance())));
                  defender.setYRot(bearing);
                  defender.yRotO = bearing;
                  defender.setYHeadRot(bearing);
                  defender.yHeadRotO = bearing;
                  defender.setXRot(incline);
                  defender.xRotO = incline;
                  mc.setCameraEntity(defender);
               });
               s.capture(frame + "_target_eyes", GAME, 0.12F);
            }

            s.action(frame + "_resume", GAME, 0.0F, (mc, a) -> {
               mc.setCameraEntity(mc.player);
               HageQa.onServer(mc, p -> {
                  if (index == 3) {
                     this.lane = null;
                  }

                  p.level().getServer().tickRateManager().setFrozen(false);
                  return null;
               });
            });
         }
      }

      s.action(
         "record",
         GAME,
         0.0F,
         (mc, a) -> {
            Files.writeString(
               a.output().resolve("luck-boots-clearance.json"),
               new GsonBuilder().setPrettyPrinting().create().toJson(Map.of("ticks", this.samples, "failures", this.failures))
            );
            HageQa.result(a, "boots_four_contact_clearance", this.failures.isEmpty(), String.join("; ", this.failures));
         }
      );
      s.done(GAME, 0.0F);
   }

   private void stage(ServerPlayer p, LuckBootsClearanceScenario.Lane trial) {
      ServerLevel level = p.level();
      this.restoreWall(level);
      if (this.foe != null) {
         this.foe.discard();
      }

      CloverLuckCombat.resetForQa(p);
      p.teleportTo(level, START.x, START.y, START.z, Set.of(), 0.0F, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
      p.setOnGround(true);
      p.setSprinting(false);
      p.setShiftKeyDown(false);
      CloverMana.fill(p);
      this.foe = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (this.foe == null) {
         throw new IllegalStateException("Cannot spawn Boots contact target");
      } else {
         this.foe.setNoAi(true);
         this.foe.setSilent(true);
         this.foe.setPersistenceRequired();
         this.foe.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
         this.foe.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
         this.foe.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
         this.foe.setHealth(200.0F);
         this.foe.snapTo(START.x + trial.lateral(), START.y, START.z + trial.range(), 180.0F, 0.0F);
         this.foe.setYHeadRot(180.0F);
         this.foe.setYBodyRot(180.0F);
         level.addFreshEntity(this.foe);
         if (trial.wall()) {
            BlockPos foot = BlockPos.containing(this.foe.getX(), this.foe.getY(), Math.ceil(this.foe.getBoundingBox().maxZ));

            for (BlockPos wall : List.of(foot, foot.above())) {
               this.wallBlocks.put(wall, level.getBlockState(wall));
               level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            }
         }

         CloverLuckCombat.qaPreEquip(p, "luck_thunder_god_boots");
         this.samples.put(trial.id(), new ArrayList<>());
      }
   }

   private void press(ServerPlayer p) {
      boolean accepted = CloverLuckCombat.melee(p, 0.0F, this.lane.lateral() == 0.0 ? this.foe.getId() : -1);
      if (!accepted) {
         this.failures.add(this.lane.id() + " kick " + (this.nextKick + 1) + " rejected");
      }
   }

   private void sample(Post event) {
      if (this.lane != null && !event.getServer().tickRateManager().isFrozen()) {
         ServerPlayer p = event.getServer().getPlayerList().getPlayer(this.owner);
         if (p != null) {
            long now = p.level().getGameTime();
            long elapsed = now - this.origin;
            List<CloverLuckKit.ComboStep> chain = CloverLuckKit.DATA.combos().boots();
            int start = 0;

            for (int i = 0; i < this.nextKick; i++) {
               start += chain.get(i).chain();
            }

            if (elapsed == start && this.nextKick > 0) {
               this.press(p);
            }

            double gap = this.foe.getZ() - p.getZ();
            List<LuckBootsClearanceScenario.Sample> ticks = this.samples.get(this.lane.id());
            if (ticks.isEmpty() || ticks.getLast().tick() != elapsed) {
               ticks.add(
                  new LuckBootsClearanceScenario.Sample(elapsed, this.nextKick + 1, p.getZ() - START.z, this.foe.getZ() - START.z, gap, this.foe.getHealth())
               );
               if (this.lane.lateral() == 0.0 && gap < 1.25 * p.getScale() - 0.001) {
                  this.failures.add(this.lane.id() + " crossed clearance on tick " + elapsed + ": " + gap);
               }

               if (elapsed == start + chain.get(this.nextKick).hit()) {
                  CloverLuckStatus st = CloverLuckStatus.of(p);
                  if (st.meleeForm() != 2 || st.meleeStep() != this.nextKick) {
                     this.failures.add(this.lane.id() + " expected Boots kick " + (this.nextKick + 1) + " at " + elapsed);
                  }

                  float before = ticks.size() < 2 ? 200.0F : ticks.get(ticks.size() - 2).hp();
                  boolean expectHit = this.lane.lateral() == 0.0 && (this.lane.range() < 4.0 || this.nextKick >= 2);
                  if (this.foe.getHealth() < before != expectHit) {
                     this.failures.add(this.lane.id() + " kick " + (this.nextKick + 1) + " damage on authored tick: " + (before - this.foe.getHealth()));
                  }

                  if (this.nextKick == 3 && this.lane.lateral() != 0.0) {
                     double travel = chain.stream().mapToDouble(CloverLuckKit.ComboStep::rootTravel).sum();
                     if (this.foe.getHealth() != 200.0F || Math.abs(p.getZ() - START.z - travel) > 0.05) {
                        this.failures.add("miss must retain full travel " + travel + ", observed " + (p.getZ() - START.z));
                     }
                  }

                  this.frozenTime = now;
                  this.frozenKick = this.nextKick++;
                  p.connection.send(new ClientboundSetTimePacket(now, Map.of()));
                  event.getServer().tickRateManager().setFrozen(true);
               }

               if (this.lane.moving() && elapsed < 28L && !event.getServer().tickRateManager().isFrozen()) {
                  this.foe.setPos(this.foe.position().add(0.0, 0.0, 0.035));
               }
            }
         }
      }
   }

   private void restoreWall(ServerLevel level) {
      this.wallBlocks.forEach(level::setBlockAndUpdate);
      this.wallBlocks.clear();
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.hooked) {
         NeoForge.EVENT_BUS.unregister(this.listener);
         NeoForge.EVENT_BUS.unregister(this.hideHud);
         this.hooked = false;
      }

      if (mc.player != null && this.home != null) {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.camera);
         CloverTaskCamera.setQaAllowFirstPerson(false);
         CloverShoulderCamera.setQaDisableShoulder(false);

         try {
            HageQa.onServer(mc, p -> {
               this.lane = null;
               p.level().getServer().tickRateManager().setFrozen(false);
               this.restoreWall(p.level());
               if (this.foe != null) {
                  this.foe.discard();
               }

               CloverLuckCombat.resetForQa(p);
               p.getInventory().setItem(p.getInventory().getSelectedSlot(), this.held);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.grimoire);
               CloverPages.refresh(p);
               p.setGameMode(this.mode);
               p.level().getServer().setDifficulty(this.difficulty, true);
               return p.teleportTo(p.level(), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
            });
         } catch (Exception var3) {
            throw new IllegalStateException("Could not restore Boots QA fixture", var3);
         }
      }
   }

   private record Lane(String id, double range, double lateral, boolean wall, boolean moving) {
   }

   private record Sample(long tick, int kick, double playerZ, double targetZ, double gap, float hp) {
   }
}
