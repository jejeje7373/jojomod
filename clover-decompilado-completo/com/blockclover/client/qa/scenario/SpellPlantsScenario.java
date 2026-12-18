package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.FighterBrain;
import com.blockclover.registry.CloverItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SpellPlantsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String BOLT = "hage_three_leaf_mana_bolt";
   private static final String TORNADO = "yuno_towering_tornado";
   private static final String HAWK = "yuno_swift_white_hawk";
   private static final String[] PLANTS = new String[]{
      "minecraft:tall_grass",
      "minecraft:wheat",
      "blockclover:hage_field_wheat",
      "minecraft:rose_bush",
      "minecraft:oak_leaves",
      "minecraft:vine",
      "blockclover:hage_oak_crown"
   };
   private static final String[] WALLS = new String[]{"minecraft:oak_fence", "minecraft:cobblestone_wall", "minecraft:oak_log"};
   private BlockPos base = BlockPos.ZERO;
   private volatile Mob target;
   private float before;

   @Override
   public String description() {
      return "Plants never block a spell, the player's or a bandit's; fences, walls and trunks still do";
   }

   @Override
   public long timeoutSeconds() {
      return 400L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      int[] clear = new int[]{0};
      s.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      s.command("flat", GAME, 0.5F, "execute in minecraft:overworld run tp @a 840.5 -60 840.5");
      s.waitFor("in_flat", GAME, 1.5F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("noon", GAME, 1.0F, "time set noon");
      s.action("setup", GAME, 0.3F, (mc, x) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.base = HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            return p.blockPosition();
         });
         mc.player.getInventory().setSelectedSlot(0);
      });

      for (String plant : PLANTS) {
         this.shot(s, plant, "hage_three_leaf_mana_bolt", true);
      }

      for (String plant : new String[]{"minecraft:tall_grass", "minecraft:oak_leaves"}) {
         this.shot(s, plant, "yuno_towering_tornado", true);
         this.shot(s, plant, "yuno_swift_white_hawk", true);
      }

      for (String wall : WALLS) {
         this.shot(s, wall, "hage_three_leaf_mana_bolt", false);
      }

      this.aimed(s, "aim_key", "hage_three_leaf_mana_bolt", false);
      this.aimed(s, "aim_after_use", "hage_three_leaf_mana_bolt", true);
      this.aimed(s, "aim_after_use_tornado", "yuno_towering_tornado", true);
      this.bandit(s, "minecraft:tall_grass", true);
      this.bandit(s, "minecraft:cobblestone_wall", false);
      s.action("cleanup", GAME, 0.3F, (mc, x) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.screen(p.level(), null);
            this.target.discard();
            p.getInventory().clearContent();
            return null;
         });
      });
      s.done(GAME, 0.5F);
   }

   private void shot(ClientAudit.Script s, String block, String move, boolean hits) {
      String n = block.substring(block.indexOf(58) + 1) + "_" + move.substring(move.lastIndexOf(95) + 1);
      this.stage(s, n, block, "boar", move);
      int[] streak = new int[]{0};
      s.waitFor(n + "_aimed", GAME, 0.6F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.target.getBoundingBox().getCenter(), streak) && ready(mc));
      s.action(n + "_cast", GAME, 0.4F, (mc, x) -> HageQa.castPage(mc, move));
      s.waitFor(n + "_launched", GAME, 0.0F, 6.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return cast != null && cast.moveId().equals(move) && mc.level.getGameTime() - cast.startTick() >= CloverGrimoires.move(move).launchTick() + 1;
      });
      s.capture(n, GAME, 0.0F);
      s.waitFor(n + "_over", GAME, 0.8F, 12.0F, mc -> ready(mc));
      this.check(s, n, hits);
   }

   private void aimed(ClientAudit.Script s, String n, String move, boolean use) {
      this.stage(s, n, "minecraft:tall_grass", "boar", move);
      int[] streak = new int[]{0};
      s.waitFor(n + "_aimed", GAME, 0.6F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, this.target.getBoundingBox().getCenter(), streak) && ready(mc));
      if (use) {
         s.action(n + "_use", GAME, 0.3F, (mc, x) -> KeyMapping.click(mc.options.keyUse.getKey()));
      }

      s.action(n + "_cast", GAME, 0.0F, (mc, x) -> HageQa.castPage(mc, move));
      Vec3[] got = new Vec3[2];
      s.waitFor(n + "_started", GAME, 0.0F, 3.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast == null) {
            return false;
         } else {
            try {
               got[0] = HageQa.onServer(mc, p -> CloverAimServer.castTarget(p, 16.0));
            } catch (Exception var4x) {
               throw new IllegalStateException(var4x);
            }

            got[1] = ClientCasts.started(mc.player.getId());
            return true;
         }
      });
      s.action(n + "_aim", GAME, 0.0F, (mc, x) -> {
         AABB box = this.target.getBoundingBox().inflate(0.4);
         HageQa.result(x, n + "_cast_target", got[0] != null && box.contains(got[0]), "server castTarget " + got[0] + ", boar " + box.getCenter());
         HageQa.result(x, n + "_start_aim", got[1] != null && box.contains(got[1]), "start payload aim " + got[1]);
      });
      s.waitFor(n + "_over", GAME, 0.8F, 14.0F, SpellPlantsScenario::ready);
      this.check(s, n, true);
      s.action(n + "_close", GAME, 0.2F, (mc, x) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
   }

   private static boolean ready(Minecraft mc) {
      return !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()) && ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null;
   }

   private void bandit(ClientAudit.Script s, String block, boolean hits) {
      String n = "bandit_" + block.substring(block.indexOf(58) + 1);
      this.stage(s, n, block, "bandit", "hage_three_leaf_mana_bolt");
      s.action(n + "_cast", GAME, 0.6F, (mc, x) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(5.0F);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            this.before = p.getHealth();
            if (!CloverCastService.tryCastNpc(this.target, "hage_three_leaf_mana_bolt", () -> p.getBoundingBox().getCenter())) {
               throw new IllegalStateException("cast refused");
            } else {
               return null;
            }
         });
      });
      s.capture(n, GAME, 0.55F);
      s.action(n + "_check", GAME, 2.0F, (mc, x) -> {
         float now = HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            return p.getHealth();
         });
         HageQa.result(x, n, now < this.before == hits, "player health " + this.before + " -> " + now);
      });
   }

   private void check(ClientAudit.Script s, String n, boolean hits) {
      s.action(n + "_check", GAME, 0.0F, (mc, x) -> {
         float now = HageQa.onServer(mc, p -> this.target.getHealth());
         HageQa.result(x, n, now < this.before == hits, "health " + this.before + " -> " + now);
      });
   }

   private void stage(ClientAudit.Script s, String n, String block, String of, String move) {
      s.action(
         n + "_stage",
         GAME,
         0.2F,
         (mc, x) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = p.level();
               p.setItemInHand(
                  InteractionHand.MAIN_HAND,
                  new ItemStack(
                     (ItemLike)CloverItems.GRIMOIRES
                        .stream()
                        .map(i -> (CloverGrimoireItem)i.get())
                        .filter(i -> i.book().id().equals(CloverGrimoires.bookOf(move).id()))
                        .findFirst()
                        .orElseThrow()
                  )
               );
               p.teleportTo(level, this.base.getX() + 0.5, this.base.getY(), this.base.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
               level.getEntitiesOfClass(Mob.class, new AABB(this.base).inflate(40.0)).forEach(Entity::discard);
               this.screen(level, (Block)BuiltInRegistries.BLOCK.getValue(Identifier.parse(block)));
               Vec3 at = new Vec3(this.base.getX() + 0.5, this.base.getY(), this.base.getZ() + 8.5);
               Mob mob = (Mob)(of.equals("boar")
                  ? CloverNpcs.spawnBeast(level, (EntityType<CloverBeast>)CloverNpcs.BOAR.get(), at, 180.0F, true)
                  : CloverNpcs.spawnPerson(level, "", at, 180.0F, true));
               Combat.claim(mob, of, 5, p.getUUID(), false);
               ((CloverFighter)mob).setBrain(new SpellPlantsScenario.Still());
               mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
               mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
               mob.setHealth(400.0F);
               this.before = 400.0F;
               this.target = mob;
               return null;
            }
         )
      );
   }

   private void screen(ServerLevel level, Block block) {
      List<BlockPos> cells = new ArrayList<>();

      for (int z = 3; z <= 4; z++) {
         for (int x = -4; x <= 4; x++) {
            for (int y = 0; y <= 2; y++) {
               cells.add(this.base.offset(x, y, z));
            }
         }
      }

      for (BlockPos pos : cells) {
         level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
      }

      if (block != null) {
         for (BlockPos pos : cells) {
            BlockState state = block.defaultBlockState();
            int y = pos.getY() - this.base.getY();
            if (block instanceof DoublePlantBlock) {
               if (y == 2) {
                  continue;
               }

               state = (BlockState)state.setValue(DoublePlantBlock.HALF, y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
            } else if (block instanceof VineBlock) {
               state = (BlockState)state.setValue(VineBlock.NORTH, true);
            } else if (state.hasProperty(BlockStateProperties.PERSISTENT)) {
               state = (BlockState)state.setValue(BlockStateProperties.PERSISTENT, true);
            } else if (state.hasProperty(BlockStateProperties.AGE_7)) {
               state = (BlockState)state.setValue(BlockStateProperties.AGE_7, 7);
            }

            level.setBlock(pos, state, block != Blocks.OAK_FENCE && block != Blocks.COBBLESTONE_WALL ? 18 : 3);
         }

         if (block == Blocks.OAK_FENCE || block == Blocks.COBBLESTONE_WALL) {
            for (BlockPos pos : cells) {
               level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), 3);
            }
         }
      }
   }

   private static final class Still implements FighterBrain {
      @Override
      public void tick() {
      }

      @Override
      public boolean onHurt(DamageSource source, float amount) {
         return true;
      }

      @Override
      public void stop() {
      }
   }
}
