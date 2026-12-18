package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.world.DropGlint;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.Errands;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.lwjgl.glfw.GLFW;

public final class DropGlintScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String TUSKS = "prelude/er_tusks";
   private static final String PELTS = "prelude/er_pelts";
   private static final double[] RANGES = new double[]{4.0, 12.0, 20.0};
   private UUID hunter;
   private volatile int kills;
   private final List<ItemEntity> held = new ArrayList<>();
   private final List<String> engine = new ArrayList<>();
   private final Vec3[] eyes = new Vec3[RANGES.length];
   private final Map<SoundSource, Double> volumes = new HashMap<>();
   private Vec3 subject;
   private ItemEntity stranger;
   private String savedQuests;
   private PlayerStats savedStats;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private Difficulty difficulty;
   private boolean oldTime;
   private int oldWidth;
   private int oldHeight;
   private final Consumer<LivingDeathEvent> seed = event -> {
      if (event.getEntity() instanceof Mob foe && !foe.level().isClientSide()) {
         FighterClaim claim = Combat.claimOf(foe);
         if (claim.present() && this.hunter.equals(claim.owner()) && this.hunter.equals(Combat.creditOf(event.getSource().getEntity()))) {
            this.kills++;
            foe.getRandom().setSeed(4096L);
         }
      }
   };
   private final Consumer<EntityJoinLevelEvent> keep = event -> {
      if (!event.getLevel().isClientSide() && event.getEntity() instanceof ItemEntity item && this.hunter.equals(item.getTarget())) {
         item.setNeverPickUp();
         this.held.add(item);
      }
   };
   private final Consumer<PlaySoundEvent> heard = event -> {
      SoundInstance s = event.getOriginalSound();
      if (s != null && s.getIdentifier().toString().equals("blockclover:world/drop_land")) {
         this.engine.add(s.getSource().getName() + "@" + String.format("%.1f,%.1f,%.1f", s.getX(), s.getY(), s.getZ()));
      }
   };

   @Override
   public String description() {
      return "Enemy drop glint: real boar/wolf kills, the owner's sign on the dropped item, one landing cue, gone on pickup";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static boolean capturing() {
      String conf = System.getenv("ALSOFT_CONF");

      try {
         return conf != null && Files.readString(Path.of(conf)).replace(" ", "").contains("drivers=wave");
      } catch (RuntimeException | IOException var2) {
         return false;
      }
   }

   private static boolean marked(String item, String state) {
      return DropGlint.tracked().stream().anyMatch(t -> t.startsWith(item + "#") && t.endsWith(state));
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_dead", ANY, 0.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen || mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      s.waitFor("no_unlock_moment", GAME, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty()) {
            return true;
         } else {
            try {
               if (UnlockMoment.active()) {
                  ClientAudit.Script.tapKey(mc, 257);
               }

               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      s.action("stage", GAME, 0.2F, (mc, a) -> {
         this.oldWidth = mc.getWindow().getWidth();
         this.oldHeight = mc.getWindow().getHeight();
         server(mc, p -> {
            this.hunter = p.getUUID();
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedStats = CloverStats.stats(p);

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               this.savedSlots.add(p.getInventory().getItem(i).copy());
            }

            for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
               this.savedSlots.add(p.getItemBySlot(slot).copy());
            }

            this.dimension = p.level().dimension();
            this.home = p.position();
            this.mode = p.gameMode.getGameModeForPlayer();
            MinecraftServer srv = p.level().getServer();
            this.difficulty = srv.getWorldData().getDifficulty();
            srv.setDifficulty(Difficulty.EASY, true);
            ServerLevel hage = HageQa.hage(p);
            this.oldTime = (Boolean)hage.getGameRules().get(GameRules.ADVANCE_TIME);
            hage.getGameRules().set(GameRules.ADVANCE_TIME, false, srv);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            if (((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).newer()) {
               QuestQa.load(p, "{}");
            }

            if (!QuestQa.reset(p)) {
               throw new IllegalStateException("Cannot reset the story");
            } else {
               CloverStats.setRace(p, "human", "commoner");
               CloverStats.setLevel(p, 9);
               p.setHealth(p.getMaxHealth());
               QuestQa.month(p, "june");

               for (String q : List.of("prelude/er_tusks", "prelude/er_pelts")) {
                  boolean started = QuestQa.start(p, q);
                  boolean stepped = QuestQa.step(p, q);
                  QuestData.Step now = QuestService.currentStep(p, q);
                  if (now == null || !now.id.equals("s2")) {
                     throw new IllegalStateException("Cannot open the hunt of " + q + " (start " + started + ", step " + stepped + ")\n" + QuestQa.show(p));
                  }
               }

               NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingDeathEvent.class, this.seed);
               NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, this.keep);
               return null;
            }
         });
         NeoForge.EVENT_BUS.addListener(PlaySoundEvent.class, this.heard);
         if (capturing()) {
            for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.NEUTRAL)) {
               OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
               this.volumes.put(bus, (Double)knob.get());
               knob.set(1.0);
            }
         }
      });
      s.command("morning", GAME, 0.0F, "execute in blockclover:hage run time set 3000");
      go(s, "boars", "f_sv");
      this.hunt(s, "one_boar", 1);
      this.dropped(s, "tusk", "boar_tusk", 1);
      this.shoot(s, "tusk", true);
      this.pickUp(s, "tusk", "boar_tusk", 1);
      s.command("morning_again", GAME, 0.0F, "execute in blockclover:hage run time set 3000");
      go(s, "wolves", "rib_edge");
      this.hunt(s, "one_wolf", 2);
      this.dropped(s, "pelt", "wolf_pelt", 2);
      this.shoot(s, "pelt", false);
      this.pickUp(s, "pelt", "wolf_pelt", 2);
      s.action("strangers_tusk", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         this.stranger = new ItemEntity(p.level(), p.getX() + 1.5, p.getY() + 0.4, p.getZ(), new ItemStack(Errands.item("boar_tusk")));
         this.stranger.setTarget(UUID.randomUUID());
         this.stranger.setDefaultPickUpDelay();
         p.level().addFreshEntity(this.stranger);
         return null;
      }));
      s.waitFor("strangers_tusk_seen", GAME, 0.0F, 10.0F, mc -> mc.level.getEntity(this.stranger.getId()) != null);
      s.action("strangers_tusk_checks", GAME, 1.5F, (mc, a) -> {
         HageQa.result(a, "not_marked_for_a_non_owner", DropGlint.tracked().isEmpty() && DropGlint.lastQuads() == 0, DropGlint.tracked().toString());
         HageQa.result(a, "no_cue_for_a_non_owner", DropGlint.landings().size() == 2 && this.engine.size() == 2, DropGlint.landings() + " " + this.engine);
         HageQa.result(a, "drawing_never_failed", !DropGlint.failed(), "");
      });
      s.action("restore", ANY, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.heard);
         this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.oldWidth, this.oldHeight);
         server(mc, p -> {
            NeoForge.EVENT_BUS.unregister(this.seed);
            NeoForge.EVENT_BUS.unregister(this.keep);
            ServerLevel hage = HageQa.hage(p);
            this.held.forEach(Entity::discard);
            if (this.stranger != null) {
               this.stranger.discard();
            }

            MinecraftServer srv = p.level().getServer();
            hage.getGameRules().set(GameRules.ADVANCE_TIME, this.oldTime, srv);
            srv.setDifficulty(this.difficulty, true);
            int n = p.getInventory().getContainerSize();

            for (int i = 0; i < n; i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            List<EquipmentSlot> armour = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

            for (int i = 0; i < armour.size(); i++) {
               p.setItemSlot(armour.get(i), this.savedSlots.get(n + i));
            }

            CloverStats.set(p, this.savedStats);
            QuestQa.load(p, this.savedQuests);
            p.setGameMode(this.mode);
            p.teleportTo(srv.getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), p.getYRot(), p.getXRot(), true);
            return null;
         });
         a.log("landings " + DropGlint.landings() + "\nengine cues " + this.engine);
      });
      s.done(GAME, 0.2F);
   }

   private void dropped(ClientAudit.Script s, String tag, String item, int nth) {
      s.waitFor(tag + "_marked", GAME, 0.0F, 10.0F, mc -> marked(item, ""));
      s.capture(tag + "_dropping", GAME, 0.0F);
      s.waitFor(tag + "_landed", GAME, 0.0F, 10.0F, mc -> marked(item, " landed"));
      s.capture(tag + "_landing", GAME, 0.15F);
      s.action(
         tag + "_checks",
         GAME,
         0.6F,
         (mc, a) -> {
            ItemEntity drop = this.held.get(this.held.size() - 1);
            Entity seen = mc.level.getEntity(drop.getId());
            HageQa.result(
               a,
               tag + "_one_drop_marked",
               this.held.size() == nth && DropGlint.tracked().size() == 1 && seen != null,
               "held " + this.held.size() + " marked " + DropGlint.tracked()
            );
            HageQa.result(a, tag + "_sign_drawn", DropGlint.lastQuads() >= 2 && !DropGlint.failed(), "cards " + DropGlint.lastQuads());
            HageQa.result(
               a,
               tag + "_one_landing_cue",
               DropGlint.landings().size() == nth && this.engine.size() == nth && this.engine.get(nth - 1).startsWith("neutral@"),
               DropGlint.landings() + " " + this.engine
            );
            String[] at = this.engine.size() < nth ? new String[0] : this.engine.get(nth - 1).substring(8).split(",");
            HageQa.result(
               a,
               tag + "_cue_at_the_item",
               at.length == 3
                  && seen != null
                  && seen.position().distanceTo(new Vec3(Double.parseDouble(at[0]), Double.parseDouble(at[1]), Double.parseDouble(at[2]))) < 2.0,
               this.engine.toString()
            );
            a.log(tag + " light " + DropGlint.lightOf(drop.getId()));
         }
      );
   }

   private void shoot(ClientAudit.Script s, String tag, boolean all) {
      s.action(tag + "_views", GAME, 0.0F, (mc, a) -> {
         PreludeBot.release(mc);
         this.subject = mc.level.getEntity(this.held.get(this.held.size() - 1).getId()).position();
         if (!this.views(mc)) {
            HageQa.result(a, tag + "_clear_view", false, "no clear line of 20 blocks to " + this.subject);
         }

         server(mc, p -> p.setGameMode(GameType.SPECTATOR));
      });
      if (!all) {
         viewport(s, tag + "_day", 1920, 1080);

         for (int i = 0; i < 2; i++) {
            this.stand(s, tag + "_day", i, "1920x1080");
         }
      } else {
         viewport(s, tag + "_day", 1920, 1080);

         for (int i = 0; i < RANGES.length; i++) {
            this.stand(s, tag + "_day", i, "1920x1080");
         }

         viewport(s, tag + "_day_small", 854, 480);

         for (int i = 0; i < RANGES.length; i++) {
            this.stand(s, tag + "_day", i, "854x480");
         }

         s.command(tag + "_night", GAME, 0.0F, "execute in blockclover:hage run time set 18000");

         for (int i = 0; i < RANGES.length; i++) {
            this.stand(s, tag + "_night", i, "854x480");
         }

         viewport(s, tag + "_night_large", 1920, 1080);

         for (int i = 0; i < RANGES.length; i++) {
            this.stand(s, tag + "_night", i, "1920x1080");
         }

         s.action(tag + "_night_light", GAME, 0.0F, (mc, a) -> a.log(tag + " night light " + DropGlint.lightOf(this.held.get(this.held.size() - 1).getId())));
      }

      s.action(
         tag + "_shot",
         GAME,
         0.0F,
         (mc, a) -> HageQa.result(
            a, tag + "_still_marked_after_the_shots", DropGlint.tracked().size() == 1 && DropGlint.lastQuads() >= 2, DropGlint.tracked().toString()
         )
      );
   }

   private boolean views(Minecraft mc) {
      Vec3 target = this.subject.add(0.0, 0.7, 0.0);

      for (double slope : new double[]{0.0, 0.08, 0.2, 0.4, 0.7}) {
         for (int i = 0; i < 16; i++) {
            double angle = (Math.PI * 2) * i / 16.0;
            boolean clear = true;

            for (int r = 0; r < RANGES.length && clear; r++) {
               double d = RANGES[r];
               this.eyes[r] = this.subject.add(Math.cos(angle) * d, 1.62 + slope * d, Math.sin(angle) * d);
               Vec3 camera = this.eyes[r].add(Math.cos(angle) * 4.14 + Math.sin(angle) * 1.5, 1.76, Math.sin(angle) * 4.14 - Math.cos(angle) * 1.5);
               clear = mc.level.getBlockState(BlockPos.containing(this.eyes[r])).isAir() && mc.level.getBlockState(BlockPos.containing(camera)).isAir();

               for (Vec3 from : new Vec3[]{this.eyes[r], camera}) {
                  clear &= mc.level.clip(new ClipContext(from, target, Block.COLLIDER, Fluid.NONE, mc.player)).getType() == Type.MISS;
               }
            }

            if (clear) {
               return true;
            }
         }
      }

      return false;
   }

   private void stand(ClientAudit.Script s, String tag, int range, String size) {
      s.action(tag + "_" + (int)RANGES[range] + "_" + size + "_stand", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         Vec3 eye = this.eyes[range];
         Vec3 d = this.subject.add(0.0, 0.7, 0.0).subtract(eye);
         float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
         float pitch = (float)(-Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
         return p.teleportTo(p.level(), eye.x, eye.y - p.getEyeHeight(), eye.z, Set.of(), yaw, pitch, true);
      }));
      s.capture(tag + "_" + (int)RANGES[range] + "_" + size, GAME, 1.0F);
   }

   private static void viewport(ClientAudit.Script s, String tag, int w, int h) {
      s.action(tag + "_viewport", GAME, 0.0F, (mc, a) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h));
      s.waitFor(tag + "_viewport_ready", GAME, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
   }

   private void pickUp(ClientAudit.Script s, String tag, String item, int nth) {
      s.action(tag + "_let_go", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         ItemEntity drop = this.held.get(this.held.size() - 1);
         Vec3 at = SiteGround.near(p.level(), drop.position().add(1.2, 0.0, 0.0), 2);
         if (at == null) {
            at = drop.position().add(1.2, 0.0, 0.0);
         }

         p.setGameMode(GameType.SURVIVAL);
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), p.getYRot(), 20.0F, true);
         drop.teleportTo(p.level(), at.x + 0.6, at.y + 0.1, at.z, Set.of(), 0.0F, 0.0F, false);
         drop.setDeltaMovement(Vec3.ZERO);
         drop.setNoPickUpDelay();
         return null;
      }));
      s.waitFor(tag + "_picked_up", GAME, 0.0F, 10.0F, mc -> server(mc, p -> p.getInventory().countItem(Errands.item(item)) == 1));
      s.capture(tag + "_picked_up", GAME, 0.4F);
      s.action(
         tag + "_gone_checks",
         GAME,
         0.3F,
         (mc, a) -> {
            HageQa.result(
               a,
               tag + "_sign_gone_after_pickup",
               DropGlint.tracked().isEmpty() && DropGlint.lastQuads() == 0,
               "marked " + DropGlint.tracked() + " cards " + DropGlint.lastQuads()
            );
            HageQa.result(
               a, tag + "_no_cue_on_pickup", DropGlint.landings().size() == nth && this.engine.size() == nth, DropGlint.landings() + " " + this.engine
            );
         }
      );
   }

   private static void go(ClientAudit.Script s, String phase, String place) {
      s.action(phase, GAME, 0.2F, (mc, a) -> server(mc, p -> {
         if (!QuestQa.goTo(p, place)) {
            throw new IllegalStateException("Missing site " + place);
         } else {
            return null;
         }
      }));
      s.waitFor(phase + "_on_ground", GAME, 0.5F, 20.0F, mc -> mc.player.onGround());
   }

   private void hunt(ClientAudit.Script s, String phase, int goal) {
      int[] ticks = new int[]{0};
      s.waitFor(
         phase,
         GAME,
         0.15F,
         150.0F,
         mc -> {
            if (this.kills < goal && !mc.player.isDeadOrDying()) {
               List<Integer> ids = server(mc, p -> Encounters.foes(p).stream().filter(LivingEntity::isAlive).<Integer>map(Entity::getId).toList());
               Entity foe = ids.stream()
                  .<Entity>map(mc.level::getEntity)
                  .filter(e -> e != null && e.isAlive())
                  .min(Comparator.comparingDouble(mc.player::distanceToSqr))
                  .orElse(null);
               if (foe == null) {
                  PreludeBot.release(mc);
                  return false;
               } else {
                  PreludeBot.look(mc, foe.getBoundingBox().getCenter());
                  double distance = foe.distanceTo(mc.player);
                  mc.options.keyUp.setDown(distance > 1.7);
                  mc.options.keySprint.setDown(distance > 4.0);
                  mc.options.keyJump.setDown(mc.player.horizontalCollision);
                  if (distance < 3.1 && mc.player.hasLineOfSight(foe) && mc.player.getAttackStrengthScale(0.0F) > 0.93F) {
                     mc.gameMode.attack(mc.player, foe);
                     mc.player.swing(InteractionHand.MAIN_HAND);
                  }

                  if (++ticks[0] % 70 == 0 && distance > 1.4) {
                     Vec3 pos = foe.position();
                     server(mc, p -> {
                        Vec3 at = SiteGround.near(p.level(), pos.add(1.4, 0.0, 0.0), 2);
                        if (at != null) {
                           p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), p.getYRot(), 0.0F, true);
                        }

                        return null;
                     });
                  }

                  return false;
               }
            } else {
               PreludeBot.release(mc);
               return this.kills >= goal;
            }
         }
      );
   }
}
