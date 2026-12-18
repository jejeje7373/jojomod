package com.blockclover.client.qa.scenario;

import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.SteelBulwarkPlate;
import com.blockclover.relic.spell.SteelBulwarkSpell;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RelicSteelBulwarkScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SCROLL = "scroll_steel_bulwark";
   private static final int HOME_X = 1340;
   private static final int HOME_Z = -1288;
   private static final int FIRST = 4;
   private static final int LAST = 204;
   private Mob husk;
   private Mob npc;
   private AbstractArrow arrow;
   private int floorY;
   private final int[] aimStreak = new int[]{0};
   private long castStart = Long.MIN_VALUE;
   private float playerHealth;

   @Override
   public String description() {
      return "Steel Bulwark: rises on the ground, blocks a foe and a shot, lets the caster pass, breaks at 0 health, topples onto the band, NPC cast, gone on death";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static SteelBulwarkSpell.QaView wall(Minecraft mc) {
      return server(mc, SteelBulwarkSpell::qa);
   }

   private static void run(ServerPlayer p, String command) {
      MinecraftServer server = p.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
   }

   private long age(Minecraft mc) {
      return mc.level.getGameTime() - this.castStart;
   }

   private void cast(ClientAudit.Script s, String name) {
      s.action(name + "_ready", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         RelicService.set(p, RelicService.get(p).startCooldown(Slot.SCROLL, p.level().getServer().overworld().getGameTime(), 0));
         return null;
      }));
      s.waitFor(
         name + "_idle",
         GAME,
         0.2F,
         20.0F,
         mc -> server(
            mc, p -> CloverCastService.casting(p) == null && RelicService.get(p).isReady(Slot.SCROLL, p.level().getServer().overworld().getGameTime())
         )
      );
      s.waitFor(name + "_aim", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, new Vec3(1340.5, this.floorY + 0.9, -1279.5), this.aimStreak));
      s.action(name + "_press", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      s.waitForTicks(name + "_started", GAME, 0.0F, 20, 5.0F, mc -> server(mc, p -> {
         CloverCastService.Running running = CloverCastService.casting(p);
         if (running != null && running.slot() == Slot.SCROLL) {
            this.castStart = running.startTick();
            return true;
         } else {
            return false;
         }
      }));
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      int[] n = new int[]{0};

      for (String c : new String[]{
         "tick unfreeze",
         "time set noon",
         "weather clear",
         "gamerule advance_time false",
         "gamemode adventure @p",
         "clear @p",
         "effect give @p minecraft:resistance 600 4 true"
      }) {
         s.command("stage_" + n[0]++, GAME, 0.3F, c);
      }

      s.action("arena", GAME, 0.5F, (mc, a) -> server(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         this.floorY = level.getChunk(83, -81).getHeight(Types.MOTION_BLOCKING, 1340, -1288) + 1;

         for (int x = 1328; x <= 1352; x++) {
            for (int z = -1292; z <= -1270; z++) {
               level.setBlockAndUpdate(new BlockPos(x, this.floorY - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

               for (int h = 0; h < 8; h++) {
                  level.setBlockAndUpdate(new BlockPos(x, this.floorY + h, z), Blocks.AIR.defaultBlockState());
               }
            }
         }

         p.teleportTo(level, 1340.5, this.floorY, -1287.5, Set.of(), 0.0F, 14.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         this.husk = spawnHusk(p, 1340.5, this.floorY, -1282.5, 180.0F);
         RelicService.set(p, RelicState.EMPTY.grant("scroll_steel_bulwark", 4).equip(Slot.SCROLL, "scroll_steel_bulwark"));
         return null;
      }));
      s.action("shoulder", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.check(
         "sounds_registered",
         GAME,
         0.0F,
         mc -> {
            ArrayList<String> missing = new ArrayList<>();

            for (String sound : new String[]{
               "steel_bulwark_gather",
               "steel_bulwark_slam",
               "steel_bulwark_crack",
               "steel_bulwark_clang_key",
               "steel_bulwark_ring_key",
               "steel_bulwark_clang_a",
               "steel_bulwark_clang_b",
               "steel_bulwark_clang_c",
               "steel_bulwark_clang_d",
               "steel_bulwark_ring_a",
               "steel_bulwark_ring_b",
               "steel_bulwark_grit",
               "steel_bulwark_struck",
               "steel_bulwark_groan",
               "steel_bulwark_strain",
               "steel_bulwark_fall",
               "steel_bulwark_crash_key",
               "steel_bulwark_crash_earth",
               "steel_bulwark_crash_a",
               "steel_bulwark_crash_b",
               "steel_bulwark_crash_c",
               "steel_bulwark_crash_d",
               "steel_bulwark_rubble",
               "steel_bulwark_rust",
               "steel_broken_break",
               "steel_broken_burst",
               "steel_broken_panels_a",
               "steel_broken_panels_b",
               "steel_broken_panels_c",
               "steel_broken_settle"
            }) {
               if (CloverSounds.move("road/" + sound) == null) {
                  missing.add(sound);
               }
            }

            s.log("unregistered bulwark sounds: " + missing);
            return missing.isEmpty();
         }
      );
      s.waitFor(
         "client_has_scrolls",
         GAME,
         0.3F,
         10.0F,
         mc -> RelicClientState.scrollCount("scroll_steel_bulwark") == 4
            && "scroll_steel_bulwark".equals(RelicClientState.equippedScroll())
            && mc.player.onGround()
      );
      this.cast(s, "cast1");
      s.command("freeze", GAME, 0.0F, "tick freeze");
      s.action("health_before", GAME, 0.0F, (mc, a) -> this.playerHealth = server(mc, p -> p.getHealth()));

      for (int age = 4; age <= 204; age += 2) {
         int target = age;
         s.action("step_" + age, GAME, 0.0F, (mc, a) -> server(mc, p -> {
            long left = this.castStart + target - p.level().getServer().overworld().getGameTime();
            if (left > 0L) {
               run(p, "tick step " + left);
            }

            return null;
         }));
         s.waitForTicks("at_" + age, GAME, 0.0F, 40, 8.0F, mc -> this.age(mc) >= target);
         s.capture(String.format(Locale.ROOT, "bulwark_t%03d", age), GAME, 0.05F);
         if (age == 12) {
            s.check("placed_on_lock", GAME, 0.0F, mc -> {
               SteelBulwarkSpell.QaView w = wall(mc);
               return w != null && w.plates() == 9 && !w.released();
            });
         }

         if (age == 40) {
            s.check("standing_nine", GAME, 0.0F, mc -> {
               SteelBulwarkSpell.QaView w = wall(mc);
               s.log("at 40: " + w);
               return w != null && w.standing() == 9 && w.health() == 70.0;
            });
         }
      }

      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.check(
         "topple_hit_the_husk",
         GAME,
         0.3F,
         mc -> {
            s.log(
               String.format(Locale.ROOT, "husk %.1f of 100, caster %.1f (was %.1f)", this.husk.getHealth(), server(mc, p -> p.getHealth()), this.playerHealth)
            );
            return this.husk.getHealth() <= 90.01 && this.husk.getHealth() >= 85.0;
         }
      );
      s.check("caster_not_hit", GAME, 0.0F, mc -> server(mc, p -> p.getHealth()) >= this.playerHealth);
      s.waitForTicks("wall_gone", GAME, 0.0F, 20, 4.0F, mc -> wall(mc) == null);
      s.waitForTicks("cast1_over", GAME, 0.0F, 80, 10.0F, mc -> server(mc, p -> CloverCastService.casting(p) == null));
      s.action("husk_back", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.husk.setHealth(100.0F);
         this.husk.snapTo(1340.5, this.floorY, -1281.5, 180.0F, 0.0F);
         return null;
      }));
      this.cast(s, "cast2");
      s.waitForTicks("cast2_standing", GAME, 0.0F, 60, 8.0F, mc -> {
         SteelBulwarkSpell.QaView w = wall(mc);
         return w != null && w.standing() == 9;
      });
      s.action("foe_walks_in", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         for (int i = 0; i < 16; i++) {
            this.husk.move(MoverType.SELF, new Vec3(0.0, 0.0, -0.25));
         }

         return null;
      }));
      s.check("foe_blocked", GAME, 0.1F, mc -> {
         double z = this.husk.getZ() - -1288.0;
         s.log(String.format(Locale.ROOT, "foe stopped %.2f blocks ahead (would reach 2.5 unblocked)", z));
         return z > 3.6875;
      });
      s.action("shoot", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.arrow = (AbstractArrow)EntityTypes.ARROW.create(p.level(), EntitySpawnReason.COMMAND);
         this.arrow.setOwner(this.husk);
         this.arrow.snapTo(1341.5, this.floorY + 1.5, -1278.5, 180.0F, 0.0F);
         this.arrow.shoot(0.0, 0.0, -1.0, 2.0F, 0.0F);
         p.level().addFreshEntity(this.arrow);
         return null;
      }));
      s.waitForTicks(
         "arrow_flew",
         GAME,
         0.2F,
         20,
         4.0F,
         mc -> mc.level.getGameTime() > 0L && (this.arrow.isRemoved() || this.arrow.getDeltaMovement().lengthSqr() < 0.01 || this.arrow.getZ() < -1287.0)
      );
      s.check("arrow_blocked", GAME, 0.2F, mc -> {
         SteelBulwarkSpell.QaView w = wall(mc);
         s.log(String.format(Locale.ROOT, "arrow at z %.2f removed %s, wall health %s", this.arrow.getZ() - -1288.0, this.arrow.isRemoved(), w));
         return (this.arrow.isRemoved() || this.arrow.getZ() - -1288.0 > 3.0) && w != null && w.health() < 70.0;
      });
      s.capture("bulwark_blocked", GAME, 0.0F);
      s.action("caster_walks_through", GAME, 0.0F, (mc, a) -> {
         for (int i = 0; i < 18; i++) {
            mc.player.move(MoverType.SELF, new Vec3(0.0, 0.0, 0.35));
         }
      });
      s.waitForTicks("server_caught_up", GAME, 0.3F, 10, 3.0F, mc -> true);
      s.check("caster_passed", GAME, 0.0F, mc -> {
         double z = server(mc, p -> p.getZ()) - -1288.0;
         s.log(String.format(Locale.ROOT, "caster at %.2f blocks ahead after walking through", z));
         return z > 4.5;
      });
      s.action("break_it", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         SteelBulwarkPlate plate = (SteelBulwarkPlate)SteelBulwarkSpell.qaPlate(p, 4);
         if (plate != null) {
            plate.hurtServer(p.level(), p.level().damageSources().mobAttack(this.husk), 80.0F);
         }

         return null;
      }));
      s.check("broken", GAME, 0.1F, mc -> {
         SteelBulwarkSpell.QaView w = wall(mc);
         s.log("after 80 on a plate: " + w);
         return w != null && w.brokenAt() >= 0 && w.health() <= 0.0 && w.standing() == 0;
      });
      s.capture("bulwark_broken", GAME, 0.15F);
      s.check(
         "no_blockers_left",
         GAME,
         0.5F,
         mc -> server(
            mc,
            p -> p.level().getEntitiesOfClass(SteelBulwarkPlate.class, new AABB(1328.0, this.floorY - 4, -1292.0, 1352.0, this.floorY + 8, -1270.0)).isEmpty()
         )
      );
      s.action("home", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         p.teleportTo(p.level(), 1340.5, this.floorY, -1287.5, Set.of(), 0.0F, 14.0F, true);
         return null;
      }));
      s.waitForTicks("cast2_over", GAME, 0.0F, 260, 20.0F, mc -> server(mc, p -> CloverCastService.casting(p) == null));
      s.action("npc_cast", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.npc = spawnHusk(p, 1340.5, this.floorY, -1273.5, 180.0F);
         return null;
      }));
      s.waitForTicks("npc_settled", GAME, 0.1F, 10, 3.0F, mc -> true);
      s.check("npc_cast_started", GAME, 0.0F, mc -> server(mc, p -> CloverCastService.tryCastNpc(this.npc, "scroll_steel_bulwark", p::position)));
      s.waitForTicks("npc_wall_standing", GAME, 0.0F, 80, 10.0F, mc -> {
         SteelBulwarkSpell.QaView w = server(mc, p -> SteelBulwarkSpell.qa(this.npc));
         return w != null && w.released() && w.standing() > 0;
      });
      s.capture("bulwark_npc", GAME, 0.0F);
      s.action("npc_removed", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.npc.discard();
         return null;
      }));
      s.waitForTicks("npc_wall_gone", GAME, 0.0F, 10, 3.0F, mc -> server(mc, p -> SteelBulwarkSpell.qa(this.npc) == null));
      this.cast(s, "cast3");
      s.waitForTicks("cast3_standing", GAME, 0.0F, 60, 8.0F, mc -> {
         SteelBulwarkSpell.QaView w = wall(mc);
         return w != null && w.standing() > 0;
      });
      s.command("die", GAME, 0.0F, "kill @p");
      s.waitForTicks("death_wall_gone", GAME, 0.2F, 10, 4.0F, mc -> wall(mc) == null);
      s.check(
         "death_no_blockers",
         GAME,
         0.2F,
         mc -> server(
            mc,
            p -> p.level().getEntitiesOfClass(SteelBulwarkPlate.class, new AABB(1328.0, this.floorY - 4, -1292.0, 1352.0, this.floorY + 8, -1270.0)).isEmpty()
         )
      );
      s.action("respawn", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.player != null && !mc.player.isAlive()) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive_again", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      s.action("cleanup", GAME, 0.2F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.3F);
   }

   private static Mob spawnHusk(ServerPlayer p, double x, double y, double z, float yaw) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, yaw, 0.0F);
      p.level().addFreshEntity(m);
      Combat.claim(m, "road_mage_fire", 11, null);
      return m;
   }

   @Override
   public void cleanup(Minecraft mc) {
      Mob m = this.husk;
      Mob c = this.npc;
      this.husk = null;
      this.npc = null;
      IntegratedServer server = mc.getSingleplayerServer();
      if (server != null) {
         server.execute(() -> {
            if (m != null) {
               m.discard();
            }

            if (c != null) {
               c.discard();
            }

            if (this.arrow != null) {
               this.arrow.discard();
            }

            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "tick unfreeze");
         });
      }
   }
}
