package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.magic.ClientMarsSound;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillSave;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTrees;
import com.blockclover.stats.CloverMana;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class MarsSkillQaDriver implements SkillTreeScenario.BookDriver {
   private static final String ALLY_TEAM = "mars_qa_ally";
   private static final int REVIEW_VARIANT = captureVariant();
   private static boolean registered;
   private final Map<String, MarsSkillQaDriver.Metrics> untaken = new HashMap<>();
   private final Map<String, MarsSkillQaDriver.Metrics> taken = new HashMap<>();
   private final Map<BlockPos, BlockState> savedBlocks = new HashMap<>();
   private final List<MarsSkillQaDriver.Action> scheduled = new ArrayList<>();
   @Nullable
   private LivingEntity secondEnemy;
   private String lastNodeId = "";
   private boolean lastWasTaken;
   private double targetStartHp;
   private double secondStartHp;
   private double allyStartHp;
   private double playerStartHp;
   private double manaAfterCast;
   private double meleeHpLostMeasured;
   private final Map<Boolean, double[]> harvestArmor = new HashMap<>();
   private Vec3 marchStart = Vec3.ZERO;
   private double untakenMarchDistance;
   private double takenMarchDistance;
   private int marchFormingTicks;
   private boolean marchSprinted;
   private double marchRise;
   private final Map<Boolean, String> marchLock = new HashMap<>();
   private boolean lastCastAccepted;
   private boolean tickHooked;
   private Vec3 harpeOrigin = Vec3.ZERO;
   private double takenLaunchTurn;
   private double untakenLaunchTurn;
   private final List<Double> controlDebtRefunds = new ArrayList<>();
   private final List<Double> purchasedDebtRefunds = new ArrayList<>();

   private MarsSkillQaDriver() {
   }

   @Override
   public boolean showEnemyBars(SkillTreeDef.Node node) {
      return false;
   }

   @Override
   public boolean keepHudMeter(SkillTreeDef.Node node, boolean defaultMeter) {
      return defaultMeter && !"crystal_debt".equals(node.id());
   }

   @Override
   public int maxWaitTicks(SkillTreeDef.Node node, boolean taken) {
      return 360;
   }

   @Override
   public List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
      String var2 = node.id();

      return switch (var2) {
         case "chisel_edge" -> REVIEW_VARIANT == 4 ? List.of(49) : List.of();
         case "sheltering_shoulder" -> REVIEW_VARIANT == 2 ? List.of(82) : List.of();
         default -> List.of();
      };
   }

   private void stageKeystonePreset(ServerPlayer player, SkillTreeDef.Node node, boolean taken) {
      String preset;
      if (REVIEW_VARIANT == 4 && node.id().equals("chisel_edge")) {
         preset = "Blade Vanguard";
      } else {
         if (REVIEW_VARIANT != 2 || !node.id().equals("sheltering_shoulder")) {
            return;
         }

         preset = "Allied Bulwark";
      }

      SkillTreeDef.Preset route = SkillTrees.get("mars").build(preset);
      MinecraftServer server = player.level().getServer();

      for (String id : route.order()) {
         if ((taken || !id.equals(node.id())) && !CloverSkills.of(player).active(id)) {
            server.getCommands()
               .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "clover skill learn " + id + " " + player.getScoreboardName());
            if (!CloverSkills.of(player).active(id)) {
               throw new IllegalStateException("Could not learn " + id + " for " + preset);
            }
         }
      }
   }

   public static void register() {
      if (!registered) {
         registered = true;
         SkillTreeScenario.registerDriver("mars", new MarsSkillQaDriver());
      }
   }

   private void ensureTickListener() {
      if (!this.tickHooked) {
         this.tickHooked = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (!this.scheduled.isEmpty()) {
               long now = e.getServer().overworld().getGameTime();
               Iterator<MarsSkillQaDriver.Action> it = this.scheduled.iterator();

               while (it.hasNext()) {
                  MarsSkillQaDriver.Action a = it.next();
                  if (now >= a.atTick()) {
                     it.remove();
                     a.run().run();
                  }
               }
            }
         });
      }
   }

   @Override
   public void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      this.ensureTickListener();
      ServerLevel level = player.level();
      this.lastNodeId = node.id();
      this.lastWasTaken = isTaken;
      this.scheduled.clear();
      this.restoreTempBlocks(level);
      this.discardSecondEnemy();
      ensureAllyTeam(level, player, ally);
      clearUnlockPresentation(player);
      this.stageKeystonePreset(player, node, isTaken);
      CloverMarsCombat.clearForQa(player, target, ally);

      for (String page : CloverMarsKit.ALL) {
         player.getCooldowns().removeCooldown(BlockClover.id(page));
      }

      player.setGameMode(GameType.SURVIVAL);
      player.getAbilities().flying = false;
      player.onUpdateAbilities();
      player.setHealth(player.getMaxHealth());
      player.setDeltaMovement(Vec3.ZERO);
      AttributeInstance pKb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (pKb != null) {
         pKb.setBaseValue(0.0);
      }

      double maxMana = CloverMana.max(player);
      CloverMana.set(player, Math.max(30.0, maxMana - 20.0));
      prepMob(target, 200.0F, 1.0);
      CloverMarsCombat.clearClaimForQa(target);
      if (ally != null) {
         prepMob(ally, 40.0F, 1.0);
      }

      Vec3 pPos = player.position();
      this.harpeOrigin = pPos;
      String id = node.id();
      switch (id) {
         case "set_the_edge":
         case "chisel_edge":
            double distance = switch (REVIEW_VARIANT) {
               case 0 -> 9.2;
               default -> 6.3;
               case 2 -> 10.1;
               case 3 -> 2.3;
            };
            place(target, pPos.x, pPos.y, pPos.z + distance, 180.0F);
            parkAlly(ally, pPos);
            aimAt(player, chest(target));
            break;
         case "ceaseless_blades":
            place(target, pPos.x, pPos.y, pPos.z + 6.3, 180.0F);
            parkAlly(ally, pPos);
            aimAt(player, chest(target));
            break;
         case "overflowing_crystal":
            place(target, pPos.x, pPos.y, pPos.z + 3.2, 180.0F);
            parkAlly(ally, pPos);
            CloverMarsCombat.setFacetsForQa(player, 3);
            aimAt(player, chest(target));
            break;
         case "tall_cut":
         case "thin_blades":
            boolean steer = "thin_blades".equals(id) && REVIEW_VARIANT == 1;
            place(target, pPos.x + (steer ? 0.0 : 0.65), pPos.y, pPos.z + (steer ? 8.0 : 15.0), 180.0F);
            parkAlly(ally, pPos);
            aimAt(player, chest(target));
            break;
         case "split_the_seam":
         case "sweeping_challenge":
            place(target, pPos.x - 0.75, pPos.y, pPos.z + 6.0, 180.0F);
            Husk foe2 = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            if (foe2 != null) {
               foe2.setNoAi(true);
               foe2.setSilent(true);
               foe2.setPersistenceRequired();
               prepMob(foe2, 200.0F, 1.0);
               place(foe2, pPos.x + 0.75, pPos.y, pPos.z + 6.0, 180.0F);
               level.addFreshEntity(foe2);
               this.secondEnemy = foe2;
            }

            if (ally != null && "sweeping_challenge".equals(id)) {
               place(ally, pPos.x + 5.0, pPos.y, pPos.z + 6.0, 90.0F);
               if (target instanceof Mob mob) {
                  mob.setTarget(ally);
               }

               if (this.secondEnemy instanceof Mob mob2) {
                  mob2.setTarget(ally);
               }
            } else {
               parkAlly(ally, pPos);
            }

            aimAt(player, chest(target));
            break;
         case "crystal_provocation":
            place(target, pPos.x, pPos.y, pPos.z + 8.5, 180.0F);
            if (ally != null) {
               place(ally, pPos.x - 3.0, pPos.y, pPos.z + 2.0, 0.0F);
               if (target instanceof Mob mob) {
                  mob.setTarget(ally);
               }
            }

            aimAt(player, chest(target));
            break;
         case "diamond_skin":
         case "spiked_plates":
            boolean spiked = "spiked_plates".equals(id);
            place(target, pPos.x - (spiked ? 1.55 : 0.0), pPos.y, pPos.z + (spiked ? 1.45 : 2.0), 180.0F);
            parkAlly(ally, pPos);
            aimAt(player, chest(target));
            if ("diamond_skin".equals(id)) {
               CloverMarsCombat.setFacetsForQa(player, 2);
            }
            break;
         case "return_stroke":
            place(target, pPos.x, pPos.y, pPos.z + 3.0, 180.0F);
            parkAlly(ally, pPos);
            aimAt(player, chest(target));
            break;
         case "shoulder_to_shoulder":
         case "second_rank":
         case "crystal_debt":
         case "sheltering_shoulder":
            player.teleportTo(level, pPos.x, pPos.y, pPos.z + 3.0, Set.of(), 0.0F, 0.0F, false);
            boolean rear = "second_rank".equals(id);
            boolean reverse = reverseCoverScene(id);
            Vec3 feet = player.position();
            place(target, feet.x, feet.y, feet.z + (reverse ? 7.0 : (rear ? 8.7 : 8.5)), 180.0F);
            if (ally != null) {
               place(ally, feet.x - (reverse ? 0.25 : (rear ? 0.0 : 1.85)), feet.y, feet.z + (reverse ? 2.4 : (rear ? -4.12 : -2.1)), 0.0F);
               if (target instanceof Mob mob) {
                  mob.setTarget(ally);
               }
            }

            aimAt(player, chest(target));
            if ("crystal_debt".equals(id)) {
               player.teleportTo(level, feet.x, feet.y, feet.z, Set.of(), player.getYRot(), 10.3F, false);
            }
            break;
         case "sure_footing":
            for (int dz = 0; dz <= 4; dz += 2) {
               this.buildWall(level, pPos, dz, 4, 4, 0, 1);
            }

            place(target, pPos.x, pPos.y, pPos.z + 8.0, 180.0F);
            parkAlly(ally, pPos);
            aimAt(player, chest(target));
            break;
         default:
            place(target, pPos.x, pPos.y, pPos.z + 5.5, 180.0F);
            parkAlly(ally, pPos);
            aimAt(player, chest(target));
      }
   }

   @Override
   public int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      long now = player.level().getGameTime();
      mc.execute(() -> {
         OptionInstance<Double> master = mc.options.getSoundSourceOptionInstance(SoundSource.MASTER);
         if ((Double)master.get() <= 0.0) {
            master.set(1.0E-6);
         }

         OptionInstance<Double> players = mc.options.getSoundSourceOptionInstance(SoundSource.PLAYERS);
         if ((Double)players.get() <= 0.0) {
            players.set(1.0);
         }
      });
      this.targetStartHp = target.getHealth();
      this.secondStartHp = this.secondEnemy != null ? this.secondEnemy.getHealth() : 0.0;
      this.allyStartHp = ally != null ? ally.getHealth() : 0.0;
      this.playerStartHp = player.getHealth();
      this.meleeHpLostMeasured = 0.0;
      String id = node.id();
      aimAt(player, this.desiredAim(player, target, id, 0L), false);

      int wait = switch (id) {
         case "diamond_skin" -> {
            this.lastCastAccepted = true;
            this.manaAfterCast = CloverMana.current(player);
            this.schedule(now + 8L, () -> {
               this.playerStartHp = player.getHealth();
               Combat.strike(target, player, new Strike(10.0F, 0, 0.0, Strike.Kind.HAND, 0.0, target.position()));
            });
            yield 14;
         }
         case "sure_footing" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_nemean_armor");
            this.manaAfterCast = CloverMana.current(player);
            this.marchStart = player.position();
            this.marchFormingTicks = 0;
            this.marchSprinted = false;
            this.marchRise = 0.0;
            mc.execute(() -> {
               mc.options.keyUp.setDown(true);
               mc.options.keyRight.setDown(true);
            });
            this.schedule(now + 2L, () -> mc.execute(() -> {
               mc.options.keySprint.setDown(true);
               mc.options.keyJump.setDown(true);
            }));
            this.schedule(now + 27L, () -> mc.execute(() -> {
               mc.options.keyUp.setDown(false);
               mc.options.keyRight.setDown(false);
               mc.options.keySprint.setDown(false);
               mc.options.keyJump.setDown(false);
            }));
            yield 27;
         }
         case "fitted_plates" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_nemean_armor");
            this.manaAfterCast = CloverMana.current(player);
            yield 34;
         }
         case "spiked_plates" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_nemean_armor");
            this.manaAfterCast = CloverMana.current(player);
            this.schedule(now + 42L, () -> {
               this.targetStartHp = target.getHealth();
               Combat.strike(target, player, new Strike(8.0F, 0, 0.0, Strike.Kind.HAND, 0.0, target.position()));
            });
            yield 45;
         }
         case "shoulder_to_shoulder", "second_rank", "crystal_debt", "sheltering_shoulder" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_nemean_armor");
            this.manaAfterCast = CloverMana.current(player);
            yield this.stageCoverEncounter(now, player, target, ally, id, isTaken);
         }
         case "cracked_point" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_nemean_armor");
            this.schedule(now + 30L, () -> {
               player.getCooldowns().removeCooldown(BlockClover.id("mars_harpe"));
               aimAt(player, chest(target));
               this.lastCastAccepted = this.lastCastAccepted & CloverMarsCombat.cast(player, "mars_harpe");
               this.manaAfterCast = CloverMana.current(player);
            });
            yield 100;
         }
         case "stone_heel" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            this.schedule(now + 76L, () -> CloverMarsCombat.defend(player, 1, 0, 0));
            this.schedule(now + 77L, () -> {
               this.playerStartHp = player.getHealth();
               Combat.strike(target, player, new Strike(8.0F, 0, 0.0, Strike.Kind.HAND, 0.0, target.position()));
            });
            yield 78;
         }
         case "return_stroke" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            this.schedule(now + 58L, () -> {
               double before = target.getHealth();
               Combat.strike(player, target, new Strike(2.0F, 0, 0.0, Strike.Kind.HAND, 0.0, player.position()));
               this.meleeHpLostMeasured = Math.max(0.0, before - target.getHealth());
            });
            yield 59;
         }
         case "split_the_seam" -> {
            double[] read = new double[2];
            this.harvestArmor.put(isTaken, read);
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            this.schedule(now + 75L, () -> this.lastCastAccepted = this.lastCastAccepted & CloverMarsCombat.cast(player, "mars_nemean_armor"));
            this.schedule(now + 106L, () -> {
               read[0] = CloverMarsStatus.of(player).armorHp();
               CloverMarsCombat.setArmorHpForQa(player, 12.0F);
            });
            this.schedule(now + 110L, () -> {
               player.getCooldowns().removeCooldown(BlockClover.id("mars_harpe"));
               aimAt(player, chest(target));
               this.lastCastAccepted = this.lastCastAccepted & CloverMarsCombat.cast(player, "mars_harpe");
            });
            this.schedule(now + 190L, () -> read[1] = CloverMarsStatus.of(player).armorHp());
            yield 192;
         }
         case "sweeping_challenge" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            this.schedule(now + 54L, () -> {
               if (this.secondEnemy != null) {
                  aimAt(player, chest(this.secondEnemy));
               }
            });
            yield 82;
         }
         case "thin_blades" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            yield 56;
         }
         case "overflowing_crystal" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_nemean_armor");
            this.manaAfterCast = CloverMana.current(player);

            for (int at : new int[]{36, 54}) {
               this.schedule(now + at, () -> {
                  player.invulnerableTime = 0;
                  Combat.strike(target, player, new Strike(6.0F, 0, 0.0, Strike.Kind.HAND, 0.0, target.position()));
               });
            }

            yield 62;
         }
         case "ceaseless_blades" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);

            for (int at : new int[]{80, 100}) {
               this.schedule(now + at, () -> {
                  if (CloverMarsCombat.harpeCooldownTicksForQa(player) == 0L) {
                     player.getCooldowns().removeCooldown(BlockClover.id("mars_harpe"));
                  }

                  aimAt(player, chest(target));
                  CloverMarsCombat.cast(player, "mars_harpe");
               });
            }

            yield 108;
         }
         case "crystal_provocation" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            yield 76;
         }
         case "set_the_edge" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            yield 78;
         }
         case "chisel_edge" -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            yield 82;
         }
         default -> {
            this.lastCastAccepted = CloverMarsCombat.cast(player, "mars_harpe");
            this.manaAfterCast = CloverMana.current(player);
            yield 71;
         }
      };
      List<Integer> reviewed = SkillTreeScenario.reviewMoments("mars", id);
      if (!reviewed.isEmpty()) {
         int canonical = switch (id) {
            case "set_the_edge", "chisel_edge" -> 1;
            default -> 0;
         };
         int index = REVIEW_VARIANT < 0 ? canonical : REVIEW_VARIANT;
         if (index >= reviewed.size() || Math.abs(wait - reviewed.get(index)) > 3) {
            throw new IllegalStateException("Mars " + id + " variant " + index + " freezes at " + wait + ", reviewed ticks " + reviewed);
         }
      }

      Map<String, MarsSkillQaDriver.Metrics> bucket = isTaken ? this.taken : this.untaken;
      bucket.remove(id);
      int snapA = Math.max(1, wait - 1);
      this.schedule(now + snapA, () -> bucket.put(id, this.sampleMetrics(player, target, ally, player.level().getGameTime())));
      this.schedule(now + wait, () -> bucket.put(id, this.sampleMetrics(player, target, ally, player.level().getGameTime())));
      return wait;
   }

   @Override
   public void onTick(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken, long elapsedTicks) {
      String id = node.id();
      if ("sure_footing".equals(id) && CloverMarsStatus.of(player).forming()) {
         LocalPlayer local = Minecraft.getInstance().player;
         this.marchFormingTicks++;
         this.marchSprinted = this.marchSprinted | (player.isSprinting() || local != null && local.isSprinting());
         this.marchRise = Math.max(this.marchRise, player.getY() - this.marchStart.y);
      }

      if (!"shoulder_to_shoulder".equals(id) && !"second_rank".equals(id) && !"crystal_debt".equals(id) && !"sheltering_shoulder".equals(id)) {
         this.moveHarpeEncounter(player, target, id, elapsedTicks);
         aimAt(player, this.desiredAim(player, target, id, elapsedTicks), false);
      }
   }

   @Override
   public void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean isTaken) {
      if ("sure_footing".equals(node.id())) {
         double distance = player.position().subtract(this.marchStart).horizontalDistance();
         if (isTaken) {
            this.takenMarchDistance = distance;
         } else {
            this.untakenMarchDistance = distance;
         }

         boolean refused = this.marchFormingTicks >= 20 && !this.marchSprinted && this.marchRise < 0.05;
         this.marchLock
            .put(
               isTaken,
               (refused ? "refused" : "LEAKED")
                  + " formingTicks="
                  + this.marchFormingTicks
                  + " sprinted="
                  + this.marchSprinted
                  + " rise="
                  + fmt(this.marchRise)
            );
      }

      (isTaken ? this.taken : this.untaken).put(node.id(), this.sampleMetrics(player, target, ally, player.level().getGameTime()));
      if ("thin_blades".equals(node.id())) {
         double turn = CloverMarsCombat.harpeLargestLaunchTurnForQa(player);
         if (isTaken) {
            this.takenLaunchTurn = turn;
         } else {
            this.untakenLaunchTurn = turn;
         }
      }
   }

   @Override
   public SkillTreeScenario.CheckOutcome assertTaken(
      Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
   ) {
      long now = player.level().getGameTime();
      MarsSkillQaDriver.Metrics cur = this.taken.getOrDefault(node.id(), this.sampleMetrics(player, target, ally, now));
      this.taken.put(node.id(), cur);
      MarsSkillQaDriver.Metrics prev = this.untaken.getOrDefault(node.id(), MarsSkillQaDriver.Metrics.EMPTY);
      String id = node.id();
      boolean relogOk = true;
      if ("sweeping_challenge".equals(id) || "sheltering_shoulder".equals(id)) {
         SkillSave saved = (SkillSave)player.getData(CloverSkills.SKILL_SAVE);
         Optional<JsonElement> encoded = SkillSave.CODEC.codec().encodeStart(JsonOps.INSTANCE, saved).result();
         Optional<SkillSave> decoded = encoded.flatMap(el -> SkillSave.CODEC.codec().parse(JsonOps.INSTANCE, el).result());
         if (decoded.isPresent() && decoded.get().books().equals(saved.books())) {
            player.setData(CloverSkills.SKILL_SAVE, decoded.get());
            CloverSkills.onContextChanged(player);
            relogOk = CloverSkills.of(player).active(id);
         } else {
            relogOk = false;
         }
      }

      this.scheduled.clear();
      this.restoreTempBlocks(player.level());
      this.discardSecondEnemy();
      CloverMarsCombat.clearClaimForQa(target);

      return switch (id) {
         case "set_the_edge" -> check(
            cur.targetHpLost() >= prev.targetHpLost() + 0.45 && ClientMarsSound.decodedTree("mars/mars_tree_edge_tick"),
            "set_the_edge hpLost taken="
               + fmt(cur.targetHpLost())
               + " untaken="
               + fmt(prev.targetHpLost())
               + " sound="
               + ClientMarsSound.decodedTree("mars/mars_tree_edge_tick")
         );
         case "stone_heel" -> check(
            cur.playerHpLost() <= prev.playerHpLost() - 1.35 && cur.playerHpLost() > 0.0,
            "stone_heel guardedLoss taken=" + fmt(cur.playerHpLost()) + " untaken=" + fmt(prev.playerHpLost())
         );
         case "ceaseless_blades" -> check(
            cur.harpeCooldownLeft() <= prev.harpeCooldownLeft() - 18L,
            "ceaseless_blades harpeCooldownLeft taken=" + cur.harpeCooldownLeft() + " untaken=" + prev.harpeCooldownLeft()
         );
         case "diamond_skin" -> check(
            cur.playerHpLost() <= prev.playerHpLost() * 0.92 && cur.playerHpLost() > 0.0,
            "diamond_skin directLoss taken=" + fmt(cur.playerHpLost()) + " untaken=" + fmt(prev.playerHpLost())
         );
         case "tall_cut" -> check(
            cur.targetHpLost() > 0.5 && prev.targetHpLost() < 0.01,
            "tall_cut 13.0b hpLost taken=" + fmt(cur.targetHpLost()) + " untaken=" + fmt(prev.targetHpLost())
         );
         case "overflowing_crystal" -> check(
            cur.manaDelta() >= prev.manaDelta() + 2.8, "overflowing_crystal manaDelta taken=" + fmt(cur.manaDelta()) + " untaken=" + fmt(prev.manaDelta())
         );
         case "crystal_provocation" -> check(
            cur.targetProvoked() && !prev.targetProvoked(), "crystal_provocation provoked taken=" + cur.targetProvoked() + " untaken=" + prev.targetProvoked()
         );
         case "fitted_plates" -> check(
            Math.abs(cur.armorHp() - 21.0) < 0.05 && Math.abs(prev.armorHp() - 18.0) < 0.05,
            "fitted_plates armorHp taken=" + fmt(cur.armorHp()) + " untaken=" + fmt(prev.armorHp())
         );
         case "cracked_point" -> check(
            cur.targetHpLost() >= prev.targetHpLost() + 1.0, "cracked_point hpLost taken=" + fmt(cur.targetHpLost()) + " untaken=" + fmt(prev.targetHpLost())
         );
         case "shoulder_to_shoulder" -> check(
            Math.abs(cur.allyHpLost() - 3.0) < 0.1 && Math.abs(prev.allyHpLost() - 6.0) < 0.1,
            "shoulder_to_shoulder allyLoss at t45 flank crossing taken=" + fmt(cur.allyHpLost()) + " untaken=" + fmt(prev.allyHpLost())
         );
         case "split_the_seam" -> {
            double[] t = this.harvestArmor.getOrDefault(true, new double[2]);
            double[] u = this.harvestArmor.getOrDefault(false, new double[2]);
            yield check(
               cur.castAccepted() && u[0] > 0.0 && Math.abs(t[0] - u[0] - 3.0) < 0.05 && Math.abs(u[1] - 12.0) < 0.05 && Math.abs(t[1] - 15.0) < 0.05,
               "split_the_seam bankedSuit taken=" + fmt(t[0]) + " untaken=" + fmt(u[0]) + " mendedSuit taken=" + fmt(t[1]) + " untaken=" + fmt(u[1])
            );
         }
         case "sure_footing" -> check(
            Math.abs(cur.castSpeed() - 1.0) < 0.02
               && Math.abs(prev.castSpeed() - 0.6) < 0.02
               && this.untakenMarchDistance > 0.5
               && this.takenMarchDistance > this.untakenMarchDistance
               && this.takenMarchDistance >= 4.6
               && this.takenMarchDistance <= 6.0
               && this.marchLock.getOrDefault(true, "").startsWith("refused")
               && this.marchLock.getOrDefault(false, "").startsWith("refused"),
            "sure_footing walkFactor taken="
               + fmt(cur.castSpeed())
               + " untaken="
               + fmt(prev.castSpeed())
               + " walked blocks taken="
               + fmt(this.takenMarchDistance)
               + " untaken="
               + fmt(this.untakenMarchDistance)
               + " sprint+jump held: taken "
               + this.marchLock.get(true)
               + ", untaken "
               + this.marchLock.get(false)
         );
         case "return_stroke" -> check(
            cur.meleeHpLost() >= prev.meleeHpLost() + 0.75, "return_stroke meleeLoss taken=" + fmt(cur.meleeHpLost()) + " untaken=" + fmt(prev.meleeHpLost())
         );
         case "second_rank" -> check(
            Math.abs(cur.allyHpLost() - 3.0) < 0.1 && Math.abs(prev.allyHpLost() - 6.0) < 0.1,
            "second_rank allyLoss at t45 rear crossing taken=" + fmt(cur.allyHpLost()) + " untaken=" + fmt(prev.allyHpLost())
         );
         case "sweeping_challenge" -> check(
            cur.targetProvoked() && cur.secondProvoked() && !prev.secondProvoked() && relogOk,
            "sweeping_challenge provoked target="
               + cur.targetProvoked()
               + " second="
               + cur.secondProvoked()
               + " untakenSecond="
               + prev.secondProvoked()
               + " relog="
               + relogOk
         );
         case "spiked_plates" -> check(
            cur.targetHpLost() >= prev.targetHpLost() + 1.4 && ClientMarsSound.decodedTree("mars/mars_harpe_bite"),
            "spiked_plates reflectHp taken="
               + fmt(cur.targetHpLost())
               + " untaken="
               + fmt(prev.targetHpLost())
               + " sound="
               + ClientMarsSound.decodedTree("mars/mars_harpe_bite")
         );
         case "thin_blades" -> check(
            Math.abs(this.untakenLaunchTurn - 12.0) < 0.1 && Math.abs(this.takenLaunchTurn - 14.5) < 0.1,
            "thin_blades largest actual blade turn at t56 taken=" + fmt(this.takenLaunchTurn) + " untaken=" + fmt(this.untakenLaunchTurn)
         );
         case "crystal_debt" -> check(
            debtHitsMatch(this.controlDebtRefunds, 0.0)
               && debtHitsMatch(this.purchasedDebtRefunds, CloverSkills.of(player).param("mars_crystal_debt", "refund_mana"))
               && ClientMarsSound.decodedTree("mars/mars_tree_debt_glint"),
            "crystal_debt mana refunded by each ally hit: taken="
               + this.purchasedDebtRefunds
               + " untaken="
               + this.controlDebtRefunds
               + " sound="
               + ClientMarsSound.decodedTree("mars/mars_tree_debt_glint")
         );
         case "chisel_edge" -> check(
            cur.targetHpLost() >= prev.targetHpLost() + 2.4 && ClientMarsSound.decodedTree("mars/mars_tree_chisel_tick"),
            "chisel_edge hpLost taken="
               + fmt(cur.targetHpLost())
               + " untaken="
               + fmt(prev.targetHpLost())
               + " sound="
               + ClientMarsSound.decodedTree("mars/mars_tree_chisel_tick")
         );
         case "sheltering_shoulder" -> check(
            Math.abs(cur.allyHpLost() - expectedShelterLoss(true)) < 0.15
               && Math.abs(prev.allyHpLost() - expectedShelterLoss(false)) < 0.15
               && ClientMarsSound.decodedTree("mars/mars_tree_shelter_chip")
               && relogOk,
            "sheltering_shoulder allyLoss taken="
               + fmt(cur.allyHpLost())
               + " untaken="
               + fmt(prev.allyHpLost())
               + " sound="
               + ClientMarsSound.decodedTree("mars/mars_tree_shelter_chip")
               + " relog="
               + relogOk
         );
         default -> check(cur.castAccepted(), "mars node " + id + " castAccepted=" + cur.castAccepted());
      };
   }

   private MarsSkillQaDriver.Metrics sampleMetrics(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, long now) {
      CloverMarsStatus status = CloverMarsStatus.of(player);
      double targetLost = Math.max(0.0, this.targetStartHp - target.getHealth());
      double secondLost = this.secondEnemy == null ? 0.0 : Math.max(0.0, this.secondStartHp - this.secondEnemy.getHealth());
      double allyLost = ally == null ? 0.0 : Math.max(0.0, this.allyStartHp - ally.getHealth());
      double playerLost = Math.max(0.0, this.playerStartHp - player.getHealth());
      double manaDelta = CloverMana.current(player) - this.manaAfterCast;
      return new MarsSkillQaDriver.Metrics(
         targetLost,
         secondLost,
         allyLost,
         playerLost,
         manaDelta,
         (double)status.armorHp(),
         (double)status.speed(),
         CloverMarsCombat.harpeCooldownTicksForQa(player),
         this.meleeHpLostMeasured,
         CloverMarsCombat.isProvokedByForQa(target, player),
         this.secondEnemy != null && CloverMarsCombat.isProvokedByForQa(this.secondEnemy, player),
         this.lastCastAccepted,
         status.facets()
      );
   }

   private static boolean debtHitsMatch(List<Double> refunds, double thresholdRefund) {
      return refunds.size() == 2 && Math.abs(refunds.get(0)) < 1.0E-4 && Math.abs(refunds.get(1) - thresholdRefund) < 1.0E-4;
   }

   private static boolean reverseCoverScene(String id) {
      return "sheltering_shoulder".equals(id) && REVIEW_VARIANT == 1;
   }

   private static int captureVariant() {
      String index = System.getenv("CLOVER_MARS_QA_VARIANT");
      return index != null && !index.isBlank() ? Integer.parseInt(index) : -1;
   }

   private static double expectedShelterLoss(boolean purchased) {
      double incoming = switch (REVIEW_VARIANT) {
         case 1 -> 8.0;
         case 2 -> 18.0;
         default -> 6.0;
      };
      return incoming * (purchased ? 0.35 : 0.5);
   }

   private int stageCoverEncounter(long start, ServerPlayer player, LivingEntity foe, @Nullable LivingEntity ally, String id, boolean purchased) {
      boolean rear = "second_rank".equals(id);
      boolean reverse = reverseCoverScene(id);
      boolean debt = "crystal_debt".equals(id);
      int primary = rear ? 61 : (reverse ? 78 : (debt ? 67 : ("shoulder_to_shoulder".equals(id) ? 46 : 49)));
      int last = debt ? 68 : ("sheltering_shoulder".equals(id) && REVIEW_VARIANT == 2 ? 82 : primary);
      if (ally == null) {
         return primary;
      } else {
         List<Double> debtRefunds = purchased ? this.purchasedDebtRefunds : this.controlDebtRefunds;
         if (debt) {
            debtRefunds.clear();
         }

         Vec3 origin = player.position();
         foe.hurtServer(player.level(), foe.damageSources().mobAttack(ally), reverse ? 30.0F : 35.0F);
         foe.setHealth((float)this.targetStartHp);
         if (foe instanceof Mob mob) {
            mob.setTarget(ally);
         }

         for (int offset = 0; offset < last; offset++) {
            int tick = offset;
            this.schedule(start + tick, () -> {
               double allyX = reverse ? 0.25 : (rear ? 0.0 : 1.85);
               double allyZ = reverse ? -2.4 : (rear ? 4.12 : 2.1);
               int steps = Math.max(0, Math.min(tick - 38, rear ? 15 : 12));
               if (reverse) {
                  allyX += 0.01188 * (Math.clamp((long)(tick - 54), 0, 12) - Math.clamp((long)(tick - 66), 0, 14));
               } else if (rear) {
                  allyZ -= 0.07776 * steps;
               } else {
                  allyX -= 0.1296 * steps;
               }

               place(ally, origin.x - allyX, origin.y, origin.z - allyZ, reverse ? 180.0F : 0.0F);
               if (reverse) {
                  aimAt(player, chest(foe), true);
               }

               double dx = reverse ? (tick < 14 ? 0.45 : (tick < 34 ? -0.35 : 0.0)) : 0.0;
               double dz = reverse ? 1.0 : -0.49;
               double speed = 0.216 / Math.max(1.0, Math.hypot(dx, dz));
               Vec3 steered = foe.position().add(-dx * speed, 0.0, -dz * speed);
               Vec3 toward = ally.position().subtract(steered).multiply(1.0, 0.0, 1.0);
               double chase = Math.clamp(toward.length() - 1.98, 0.0, 0.11);
               Vec3 next = steered.add(toward.normalize().scale(chase));
               float yaw = CloverAimMath.rotation(ally.position().subtract(next))[0];
               place(foe, next.x, origin.y, next.z, yaw);
               if (!reverse && (tick == 45 || tick == 64 || tick == 73) || reverse && tick == 64) {
                  ally.invulnerableTime = 0;
                  double manaBeforeHit = debt ? CloverMana.current(player) : 0.0;
                  ally.hurtServer(player.level(), ally.damageSources().mobAttack(foe), reverse ? 8.0F : 6.0F);
                  if (debt) {
                     debtRefunds.add(CloverMana.current(player) - manaBeforeHit);
                  }
               }
            });
         }

         return primary;
      }
   }

   private void schedule(long atTick, Runnable r) {
      this.scheduled.add(new MarsSkillQaDriver.Action(atTick, r));
   }

   private static Vec3 chest(LivingEntity e) {
      return e.position().add(0.0, e.getBbHeight() * 0.62, 0.0);
   }

   private void moveHarpeEncounter(ServerPlayer player, LivingEntity foe, String id, long t) {
      double speed = 0.216;
      double x;
      double z;
      if ("set_the_edge".equals(id) || "chisel_edge".equals(id)) {
         switch (REVIEW_VARIANT) {
            case 0:
               double steps = Math.clamp(t - 10L, 0, 49) * speed;
               x = -0.05 * steps;
               z = 9.2 - 0.45 * steps;
               break;
            case 1:
            default:
               return;
            case 2:
               x = -0.17 * Math.clamp(t - 8L, 0, 44) * speed;
               z = 10.1;
               break;
            case 3:
               x = -0.22 * Math.clamp(t - 74L, 0, 16) * speed;
               z = 2.3;
         }
      } else if ("thin_blades".equals(id) && REVIEW_VARIANT == 1) {
         x = -0.64 * Math.clamp(t - 44L, 0, 20) * speed;
         z = 8.0;
      } else if ("crystal_provocation".equals(id)) {
         x = 0.0;
         z = 8.5 - 0.25 * Math.clamp(t, 0, 50) * speed;
      } else {
         if (!"tall_cut".equals(id) && !"thin_blades".equals(id)) {
            return;
         }

         long steps = Math.clamp(t - 24L, 0, 40);
         if (foe.getHealth() < this.targetStartHp) {
            return;
         }

         x = 0.65 - 0.31 * steps * speed;
         z = 15.0 - 0.52 * Math.min(t, 24L) * speed + 0.15 * steps * speed;
      }

      place(foe, this.harpeOrigin.x + x, this.harpeOrigin.y, this.harpeOrigin.z + z, 180.0F);
   }

   private Vec3 desiredAim(ServerPlayer player, LivingEntity target, String id, long elapsedTicks) {
      if ("thin_blades".equals(id) && REVIEW_VARIANT == 1) {
         return elapsedTicks < 54L ? this.harpeOrigin.add(7.25046, 1.1, 3.38095) : chest(target);
      } else if (!"tall_cut".equals(id) && !"thin_blades".equals(id)) {
         long volleyTick = "split_the_seam".equals(id) && elapsedTicks >= 110L ? elapsedTicks - 110L : elapsedTicks;
         return ("split_the_seam".equals(id) || "sweeping_challenge".equals(id)) && volleyTick >= 54L && this.secondEnemy != null
            ? chest(this.secondEnemy)
            : chest(target);
      } else {
         return elapsedTicks < 51L ? this.harpeOrigin.add(0.0, 1.1, 23.0) : this.harpeOrigin.add(-18.0, 1.1, 6.0);
      }
   }

   private static void aimAt(ServerPlayer player, Vec3 point) {
      aimAt(player, point, true);
   }

   private static void aimAt(ServerPlayer player, Vec3 point, boolean syncClientView) {
      Vec3 eye = player.getEyePosition();
      float[] rot = CloverAimMath.rotation(point.subtract(eye));
      float viewPitch = Math.clamp(rot[1], -8.0F, 0.0F);
      player.setYRot(rot[0]);
      player.setXRot(viewPitch);
      player.setYHeadRot(rot[0]);
      player.setYBodyRot(rot[0]);
      if (syncClientView) {
         player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), rot[0], viewPitch, false);
      }

      CloverAimServer.update(player, point, eye);
   }

   private static void prepMob(LivingEntity e, float maxHp, double kbResist) {
      AttributeInstance hp = e.getAttribute(Attributes.MAX_HEALTH);
      if (hp != null) {
         hp.setBaseValue(maxHp);
      }

      AttributeInstance armor = e.getAttribute(Attributes.ARMOR);
      if (armor != null) {
         armor.setBaseValue(0.0);
      }

      AttributeInstance kb = e.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (kb != null) {
         kb.setBaseValue(kbResist);
      }

      e.setHealth(maxHp);
      e.setDeltaMovement(Vec3.ZERO);
      e.invulnerableTime = 0;
   }

   private static void place(LivingEntity e, double x, double y, double z, float yaw) {
      e.snapTo(x, y, z, yaw, 0.0F);
      e.setYHeadRot(yaw);
      e.setYBodyRot(yaw);
   }

   private static void parkAlly(@Nullable LivingEntity ally, Vec3 pPos) {
      if (ally != null) {
         place(ally, pPos.x + 5.0, pPos.y, pPos.z - 2.0, 0.0F);
      }
   }

   private void buildWall(ServerLevel level, Vec3 origin, int dz, int dx0, int dx1, int dy0, int dy1) {
      this.buildWall(level, origin, dz, dx0, dx1, dy0, dy1, Blocks.STONE.defaultBlockState());
   }

   private void buildChipWall(ServerLevel level, Vec3 origin, int dz, int dx0, int dx1) {
      this.buildWall(level, origin, dz, dx0, dx1, 0, 2);
      this.buildWall(level, origin, dz, dx0, dx1, 3, 3, Blocks.IRON_TRAPDOOR.defaultBlockState());
   }

   private void buildWall(ServerLevel level, Vec3 origin, int dz, int dx0, int dx1, int dy0, int dy1, BlockState state) {
      int bx = (int)Math.floor(origin.x);
      int by = (int)Math.floor(origin.y);
      int bz = (int)Math.floor(origin.z) + dz;

      for (int dx = dx0; dx <= dx1; dx++) {
         for (int dy = dy0; dy <= dy1; dy++) {
            BlockPos bp = new BlockPos(bx + dx, by + dy, bz);
            this.savedBlocks.putIfAbsent(bp, level.getBlockState(bp));
            level.setBlockAndUpdate(bp, state);
         }
      }
   }

   private void restoreTempBlocks(ServerLevel level) {
      for (Entry<BlockPos, BlockState> entry : this.savedBlocks.entrySet()) {
         level.setBlockAndUpdate(entry.getKey(), entry.getValue());
      }

      this.savedBlocks.clear();
   }

   private void discardSecondEnemy() {
      if (this.secondEnemy != null) {
         this.secondEnemy.discard();
         this.secondEnemy = null;
      }
   }

   private static void clearUnlockPresentation(ServerPlayer player) {
      player.removeData(CloverAttachments.PAGE_CLOCK);
      player.removeData(CloverAttachments.PAGE_BOOKMARKS);
      UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
      if (!marks.pending().isEmpty() || !marks.fresh().isEmpty() || !marks.books().contains("mars")) {
         Set<String> books = new HashSet<>(marks.books());
         books.add("mars");
         Set<String> known = new HashSet<>(marks.known());
         known.addAll(CloverMarsKit.ALL);
         player.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(books, known, List.of(), List.of()));
         CloverPages.refresh(player);
      }
   }

   private static void ensureAllyTeam(ServerLevel level, ServerPlayer player, @Nullable LivingEntity ally) {
      if (ally != null) {
         Scoreboard sb = level.getScoreboard();
         PlayerTeam team = sb.getPlayerTeam("mars_qa_ally");
         if (team == null) {
            team = sb.addPlayerTeam("mars_qa_ally");
         }

         sb.addPlayerToTeam(player.getScoreboardName(), team);
         sb.addPlayerToTeam(ally.getScoreboardName(), team);
      }
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private static SkillTreeScenario.CheckOutcome check(boolean ok, String detail) {
      return ok ? SkillTreeScenario.CheckOutcome.pass(detail) : SkillTreeScenario.CheckOutcome.fail(detail);
   }

   private record Action(long atTick, Runnable run) {
   }

   private record Metrics(
      double targetHpLost,
      double secondHpLost,
      double allyHpLost,
      double playerHpLost,
      double manaDelta,
      double armorHp,
      double castSpeed,
      long harpeCooldownLeft,
      double meleeHpLost,
      boolean targetProvoked,
      boolean secondProvoked,
      boolean castAccepted,
      int facets
   ) {
      static final MarsSkillQaDriver.Metrics EMPTY = new MarsSkillQaDriver.Metrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0L, 0.0, false, false, false, 0);
   }
}
