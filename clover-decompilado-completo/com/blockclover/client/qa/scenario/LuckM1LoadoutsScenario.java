package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class LuckM1LoadoutsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1520;
   private static final double HUSK_RADIUS = 0.3;
   private static final double[][] TIP = new double[][]{{0.91, 0.73, 0.8, 0.57}, {0.64, 0.74, 0.81, 0.77}, {0.68, 0.67, 0.8, 0.31}};
   private int foeId;
   private Vec3 home;
   private float homeYaw;
   private float homePitch;
   private GameType mode;
   private Difficulty oldDifficulty;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private CameraType oldView;
   private long start;
   private float health;
   private int bareFrame;
   private int bareStep;
   private final List<String> failures = new ArrayList<>();
   private volatile long hitTick = -1L;
   private final Consumer<Post> damage = event -> {
      if (this.hitTick < 0L && event.getEntity().getId() == this.foeId && event.getSource().getEntity() instanceof Player) {
         this.hitTick = event.getEntity().level().getGameTime();
      }
   };

   @Override
   public String description() {
      return "Luck M1 by loadout from the attack key: none, Gloves, Boots, both and a mid-chain switch; hits on authored contacts";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("load_saved_player", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_saved_player", ClientAudit.AnyScreen.class, 0.2F, (mc, a) -> {
         if (mc.player.isDeadOrDying() || mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("unfreeze", GAME, 0.0F, "tick unfreeze");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.action("stage_luck_and_husk", GAME, 0.3F, (mc, a) -> {
         this.oldView = mc.options.getCameraType();
         NeoForge.EVENT_BUS.addListener(Post.class, this.damage);
         CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("luck_grimoire"));
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.homeYaw = p.getYRot();
            this.homePitch = p.getXRot();
            this.mode = p.gameMode();
            this.oldDifficulty = p.level().getServer().getWorldData().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            Inventory inventory = p.getInventory();

            for (int i = 0; i < inventory.getContainerSize(); i++) {
               this.savedSlots.add(inventory.getItem(i).copy());
            }

            inventory.clearContent();
            inventory.setSelectedSlot(0);
            inventory.setItem(0, new ItemStack(item));
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            CloverMana.fill(p);
            ServerLevel level = p.level();
            int y = level.getChunk(95, 95).getHeight(Types.MOTION_BLOCKING, 1520, 1520) + 1;
            p.teleportTo(level, 1520.5, y, 1520.5, Set.of(), 0.0F, 0.0F, true);

            for (Mob old : level.getEntitiesOfClass(Mob.class, new AABB(p.blockPosition()).inflate(8.0), m -> m.entityTags().contains("clover_qa_luck_m1"))) {
               old.discard();
            }

            Husk husk = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            husk.setNoAi(true);
            husk.setPersistenceRequired();
            husk.addTag("clover_qa_luck_m1");
            husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
            husk.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
            husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
            husk.setHealth(1000.0F);
            husk.snapTo(1520.5, y, 1522.5, 180.0F, 0.0F);
            level.addFreshEntity(husk);
            this.foeId = husk.getId();
            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.waitFor(
         "book_in_hand",
         GAME,
         0.2F,
         12.0F,
         mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book && book.book().id().equals("luck") && this.foe(mc) != null
      );
      HageQa.drawBook(s, "luck_m1_book", "luck");
      int[] steady = new int[]{0};
      s.waitFor(
         "aim_down_the_lane",
         GAME,
         0.0F,
         12.0F,
         mc -> this.foe(mc) != null && MagnaGrimoireScenario.aimAt(mc, this.foe(mc).getBoundingBox().getCenter(), steady)
      );
      this.bare(s);
      this.loadout(s, "gloves", false, true, 1, CloverLuckKit.DATA.combos().gloves(), TIP[0], 4);
      this.loadout(s, "boots", true, false, 2, CloverLuckKit.DATA.combos().boots(), TIP[1], 4);
      this.loadout(s, "both", true, true, 3, CloverLuckKit.DATA.combos().both(), TIP[2], 2);
      this.loadout(s, "switch_to_gloves", false, true, 1, CloverLuckKit.DATA.combos().gloves(), TIP[0], 1);
      s.action("report", GAME, 0.0F, (mc, a) -> HageQa.result(a, "every_m1_on_its_contact", this.failures.isEmpty(), String.join("; ", this.failures)));
      s.action("restore_player", GAME, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.damage);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldView);
         HageQa.onServer(mc, p -> {
            p.level().getServer().tickRateManager().setFrozen(false);
            if (p.level().getEntity(this.foeId) instanceof Mob m) {
               m.discard();
            }

            for (int i = 0; i < this.savedSlots.size(); i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            p.setGameMode(this.mode);
            p.level().getServer().setDifficulty(this.oldDifficulty, true);
            return p.teleportTo(p.level(), this.home.x, this.home.y, this.home.z, Set.of(), this.homeYaw, this.homePitch, true);
         });
      });
      s.done(GAME, 0.0F);
   }

   private void bare(ClientAudit.Script s) {
      for (int i = 0; i < 5; i++) {
         int step = i;
         s.action("bare_" + i + "_press", GAME, 0.0F, (mc, a) -> {
            this.place(mc, 1.12);
            this.bareStep = -1;
            KeyMapping.click(mc.options.keyAttack.getKey());
         });
         s.waitFor(
            "bare_" + i + "_lands",
            GAME,
            0.0F,
            4.0F,
            mc -> {
               int[] seen = server(
                  mc,
                  p -> {
                     MeleeComboChain.State state = CloverMeleeCombo.state(p);
                     Mob husk = (Mob)p.level().getEntity(this.foeId);
                     return state.step() == step && !(husk.getHealth() >= this.health)
                        ? new int[]{state.step(), (int)(p.level().getGameTime() * 3L - state.startFrame())}
                        : null;
                  }
               );
               if (seen == null) {
                  return false;
               } else {
                  this.bareStep = seen[0];
                  this.bareFrame = seen[1];
                  return true;
               }
            }
         );
         s.action(
            "bare_" + i + "_check",
            GAME,
            0.0F,
            (mc, a) -> {
               int contact = MeleeComboChain.contactFrame(step);
               this.check(
                  "bare[" + step + "] " + MeleeComboChain.clip(step) + " damage at frame " + this.bareFrame + ", contact " + contact,
                  this.bareStep == step && this.bareFrame >= contact && this.bareFrame <= contact + 5
               );
            }
         );
         if (i == 0) {
            this.holdSide(s, "bare", "luck_m1_bare_contact", mc -> true);
         }
      }

      s.waitFor("bare_combo_over", GAME, 0.6F, 4.0F, mc -> server(mc, p -> !CloverMeleeCombo.state(p).active(p.level().getGameTime())));
   }

   private void loadout(
      ClientAudit.Script s, String name, boolean boots, boolean gloves, int form, List<CloverLuckKit.ComboStep> chain, double[] tip, int presses
   ) {
      int[] retry = new int[]{0};
      s.waitFor(name + "_equipped", GAME, 0.0F, 12.0F, mc -> {
         CloverLuckStatus st = CloverLuckStatus.of(mc.player);
         if (st.boots() == boots && st.gloves() == gloves) {
            long now = mc.level.getGameTime();
            CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
            boolean castFree = cast == null || !CloverLuckKit.isPage(cast.moveId()) || now - cast.startTick() >= CloverLuckKit.page(cast.moveId()).busyTo();
            return castFree && !server(mc, CloverLuckCombat::busy) && (st.meleeStep() < 0 || st.meleeForm() != form);
         } else {
            if (retry[0]++ % 10 == 0) {
               server(mc, p -> {
                  CloverMana.fill(p);
                  return null;
               });
               HageQa.castPage(mc, st.boots() != boots ? "luck_thunder_god_boots" : "luck_thunder_god_gloves");
            }

            return false;
         }
      });

      for (int i = 0; i < presses; i++) {
         int step = i;
         CloverLuckKit.ComboStep def = chain.get(i);
         s.action(name + "_" + i + "_press", GAME, 0.0F, (mc, a) -> {
            this.place(mc, def.rootTravel() + tip[step] + 0.3);
            this.start = -1L;
            this.hitTick = -1L;
            KeyMapping.click(mc.options.keyAttack.getKey());
         });
         s.waitFor(name + "_" + i + "_swing", GAME, 0.0F, 3.0F, mc -> {
            CloverLuckStatus st = CloverLuckStatus.of(mc.player);
            ClientSwordLocomotion.Frame frame = ClientLuckEffects.meleeFrame(mc.player, 0.0F);
            if (st.meleeForm() == form && st.meleeStep() == step && frame != null) {
               this.start = st.meleeStart();
               this.check(name + "[" + step + "] plays " + frame.clipId() + ", expected " + def.clip(), def.clip().equals(frame.clipId()));
               return true;
            } else {
               return false;
            }
         });
         if (i == 0) {
            this.holdSide(s, name, "luck_m1_" + name + "_contact", mc -> mc.level.getGameTime() >= this.start + def.hit() - 1L);
         }

         s.waitFor(name + "_" + i + "_hit", GAME, 0.0F, 3.0F, mc -> this.hitTick >= 0L);
         s.action(
            name + "_" + i + "_check",
            GAME,
            0.0F,
            (mc, a) -> {
               long hit = this.hitTick;
               if (hit < 0L) {
                  this.check(name + "[" + step + "] " + def.clip() + " never damaged the husk", false);
               } else {
                  this.check(
                     name + "[" + step + "] " + def.clip() + " hit at tick " + (hit - this.start) + ", contact tick " + def.hit(),
                     hit - this.start == def.hit()
                  );
               }

               if (name.equals("both") && step == 1) {
                  HageQa.castPage(mc, "luck_thunder_god_boots");
               }
            }
         );
      }
   }

   private void holdSide(ClientAudit.Script s, String name, String capture, Predicate<Minecraft> when) {
      s.waitFor(name + "_contact_tick", GAME, 0.0F, 3.0F, mc -> {
         if (!when.test(mc)) {
            return false;
         } else {
            server(mc, p -> {
               p.level().getServer().tickRateManager().setFrozen(true);
               return null;
            });
            Vec3 center = mc.player.position().add(0.0, 0.95, 1.0);
            ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
            Vec3 eye = center.add(-3.6, 0.4, 0.0);
            float[] look = CloverAimMath.rotation(center.subtract(eye));
            camera.snapTo(eye.x, eye.y - camera.getEyeHeight(), eye.z, look[0], look[1]);
            camera.setYHeadRot(look[0]);
            mc.setCameraEntity(camera);
            return true;
         }
      });
      s.capture(capture, GAME, 0.25F);
      s.action(name + "_contact_thaw", GAME, 0.0F, (mc, a) -> {
         mc.setCameraEntity(mc.player);
         HageQa.onServer(mc, p -> {
            p.level().getServer().tickRateManager().setFrozen(false);
            return null;
         });
      });
   }

   private void place(Minecraft mc, double gap) throws Exception {
      this.health = HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         Mob husk = (Mob)p.level().getEntity(this.foeId);
         husk.snapTo(p.getX(), p.getY(), p.getZ() + gap, 180.0F, 0.0F);
         husk.setDeltaMovement(Vec3.ZERO);
         return husk.getHealth();
      });
   }

   private void check(String what, boolean ok) {
      BlockClover.LOGGER.info("[luck_m1] {} {}", ok ? "OK" : "FAIL", what);
      if (!ok) {
         this.failures.add(what);
      }
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private Mob foe(Minecraft mc) {
      return (Mob)mc.level.getEntity(this.foeId);
   }
}
