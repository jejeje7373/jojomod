package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MeleeContactShape;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.EnemyProfile;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class HeathFangMeleeScenario implements ClientQaScenario {
   private static final String FANG = "heath_heavenly_ice_fang";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1872;
   private final List<HeathFangMeleeScenario.Trial> trials = List.of(
      new HeathFangMeleeScenario.Trial("tap", false), new HeathFangMeleeScenario.Trial("held", true)
   );
   private final Consumer<Post> serverTick = this::sampleServer;
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> hurt = this::sampleDamage;
   private final Consumer<InteractionKeyMappingTriggered> attackInput = this::recordAttackInput;
   private final Consumer<Pre> preInput = this::firstEligibleInput;
   private final int recovery = Math.max(CloverHeathKit.DATA.sharedRecovery(), CloverHeathKit.page("heath_heavenly_ice_fang").busyTo());
   private volatile HeathFangMeleeScenario.Trial current;
   private ServerPlayer player;
   private Mob enemy;
   private Vec3 arena;
   private ClientAudit.Script script;
   private HeathFangMeleeScenario.SavedPlayer saved;
   private Difficulty oldDifficulty;
   private CameraType oldCamera;
   private CloverClientConfig.Framing oldFraming;
   private boolean oldBattle;
   private long lastTick = -1L;
   private int nextPress;
   private boolean firstClicked;

   @Override
   public String description() {
      return "Heavenly Ice Fang to a real four-hit M1 combo in shoulder view";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      HageQa.allPages(s);
      s.waitFor("ordinary_world", ClientAudit.AnyScreen.class, 0.1F, 60.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.level != null && mc.gui.screen() == null;
      });
      s.action(
         "stage_bound_grimoire",
         GAME,
         0.1F,
         (mc, log) -> {
            this.oldCamera = mc.options.getCameraType();
            this.oldBattle = BattleMode.on();
            this.oldFraming = CloverClientConfig.savedFraming();
            CloverClientConfig.saveFraming(new CloverClientConfig.Framing(this.oldFraming.distance(), 0.0, 0.0));
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(
               mc,
               p -> {
                  this.player = p;
                  this.saved = new HeathFangMeleeScenario.SavedPlayer(
                     p.level().dimension(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode(),
                     p.getAbilities().flying,
                     p.getInventory().getSelectedSlot(),
                     p.getInventory().getItem(0).copy(),
                     p.getHealth(),
                     CloverMana.current(p),
                     (CloverPlayerGrimoire)p.getExistingDataOrNull(CloverAttachments.BOUND_GRIMOIRES)
                  );
                  this.oldDifficulty = p.level().getServer().getWorldData().getDifficulty();
                  p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
                  p.setGameMode(GameType.SURVIVAL);
                  p.getAbilities().flying = false;
                  p.onUpdateAbilities();
                  CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
                  p.getInventory().setSelectedSlot(0);
                  p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(CloverGrimoires.book("heath")));
                  ServerLevel level = p.level().getServer().overworld();
                  int y = level.getChunk(117, 117).getHeight(Types.MOTION_BLOCKING, 0, 0) + 1;
                  this.arena = new Vec3(1872.5, y, 1872.5);

                  for (int x = -5; x <= 5; x++) {
                     for (int z = -7; z <= 7; z++) {
                        level.setBlockAndUpdate(new BlockPos(1872 + x, y - 1, 1872 + z), Blocks.GRASS_BLOCK.defaultBlockState());

                        for (int h = 0; h < 6; h++) {
                           level.setBlockAndUpdate(new BlockPos(1872 + x, y + h, 1872 + z), Blocks.AIR.defaultBlockState());
                        }
                     }
                  }

                  p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
                  return null;
               }
            );
            mc.player.getInventory().setSelectedSlot(0);
            NeoForge.EVENT_BUS.addListener(this.serverTick);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.hurt);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, InteractionKeyMappingTriggered.class, this.attackInput);
            NeoForge.EVENT_BUS.addListener(Pre.class, this.preInput);
            CharacterRenderer.observeSwordDraws(this::draw);
         }
      );
      s.command("daylight_for_visible_swings", GAME, 0.0F, "time set noon");
      s.command("clear_weather_for_visible_swings", GAME, 0.0F, "weather clear");
      HageQa.drawBook(s, "heath", "heath");
      s.action(
         "read_bound_page",
         GAME,
         0.0F,
         (mc, audit) -> {
            int page = HageQa.page(mc, "heath_heavenly_ice_fang") + 1;
            String label = Component.translatable("blockclover.hud.move.heath_heavenly_ice_fang").getString();
            HageQa.result(
               audit,
               "bound_page",
               page == 1 && "Heavenly Ice Fang".equals(label),
               "key=" + page + " display=" + label + " move=heath_heavenly_ice_fang busyTo=" + this.recovery
            );
         }
      );
      this.run(s, new HeathFangMeleeScenario.Trial("control", false));

      for (HeathFangMeleeScenario.Trial trial : this.trials) {
         this.run(s, trial);
      }

      s.action("unhook_and_save", GAME, 0.0F, (mc, audit) -> {
         this.current = null;
         NeoForge.EVENT_BUS.unregister(this.serverTick);
         NeoForge.EVENT_BUS.unregister(this.hurt);
         NeoForge.EVENT_BUS.unregister(this.attackInput);
         NeoForge.EVENT_BUS.unregister(this.preInput);
         CharacterRenderer.observeSwordDraws(null);
         mc.options.keyAttack.setDown(false);
         CloverClientConfig.saveFraming(this.oldFraming);
         mc.options.setCameraType(this.oldCamera);
         if (BattleMode.on() != this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            if (this.enemy != null) {
               this.enemy.discard();
            }

            p.setGameMode(this.saved.mode());
            p.getAbilities().flying = this.saved.flying();
            p.onUpdateAbilities();
            p.setHealth(this.saved.hp());
            CloverMana.set(p, this.saved.mana());
            p.getInventory().setItem(0, this.saved.first());
            p.getInventory().setSelectedSlot(this.saved.slot());
            if (this.saved.books() == null) {
               p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            } else {
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.books());
            }

            ServerLevel level = p.level().getServer().getLevel(this.saved.dimension());
            if (level != null) {
               p.teleportTo(level, this.saved.pos().x, this.saved.pos().y, this.saved.pos().z, Set.of(), this.saved.yaw(), this.saved.pitch(), true);
            }

            p.level().getServer().setDifficulty(this.oldDifficulty, true);
            return null;
         });
         this.save();
      });
      s.done(GAME, 0.25F);
   }

   private void run(ClientAudit.Script s, HeathFangMeleeScenario.Trial t) {
      s.action(t.name + "_stage", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         if (this.enemy != null) {
            this.enemy.discard();
         }

         p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.setHealth(p.getMaxHealth());
         CloverMana.fill(p);
         this.enemy = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
         this.enemy.setNoAi(true);
         this.enemy.setPersistenceRequired();
         this.enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
         this.enemy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
         this.enemy.setHealth(this.enemy.getMaxHealth());
         this.enemy.setData(CloverAttachments.ENEMY_PROFILE, new EnemyProfile(1, t.boss ? "boss" : "standard"));
         this.enemy.snapTo(this.arena.x, this.arena.y, this.arena.z + 1.23, 180.0F, 0.0F);
         p.level().addFreshEntity(this.enemy);
         return null;
      }));
      int[] stable = new int[]{0};
      int[] tries = new int[]{0};
      float[] look = new float[]{0.0F, 25.0F};
      s.waitFor(t.name + "_face_enemy", GAME, 0.2F, 22.0F, mc -> {
         Entity foe = mc.level.getEntity(this.enemy.getId());
         if (foe != null && mc.player.onGround() && !(mc.player.position().distanceTo(this.arena) > 0.3)) {
            mc.player.setYRot(look[0]);
            mc.player.setYHeadRot(look[0]);
            mc.player.yRotO = look[0];
            mc.player.setXRot(look[1]);
            mc.player.xRotO = look[1];
            if (++tries[0] < 15) {
               return false;
            } else {
               CloverShoulderAim.used(mc.player);
               CloverShoulderAim.resend(mc.player);

               try {
                  float[] error = HageQa.onServer(mc, p -> {
                     AABB box = this.enemy.getBoundingBox();
                     Vec3 raw = CloverCastService.aim(p, p.level());
                     double yawError = Math.abs(Mth.wrapDegrees(CloverAimMath.rotation(box.getCenter().subtract(p.getEyePosition()))[0] - p.getYRot()));
                     float[] want = CloverAimMath.rotation(box.getCenter().add(0.0, 0.12, 0.0).subtract(p.getEyePosition()));
                     return new float[]{box.inflate(0.012).contains(raw) && yawError <= 6.0 ? 1.0F : 0.0F, want[1] - p.getXRot()};
                  });
                  stable[0] = error[0] > 0.0F ? stable[0] + 1 : 0;
                  if (stable[0] == 0 && tries[0] % 7 == 0) {
                     look[1] = Mth.clamp(look[1] + Mth.clamp(error[1] * 0.75F, -4.0F, 4.0F), 0.0F, 55.0F);
                  }

                  if (tries[0] % 50 == 0) {
                     this.script.log(t.name + " sight probe " + tries[0] + " raw look=" + look[0] + "," + look[1] + " server pitch error=" + error[1]);
                  }

                  return stable[0] >= 4 && CloverHeathKit.cooldownLeft(mc.player, "heath_heavenly_ice_fang", 0.0F) == 0.0F;
               } catch (Exception var8) {
                  throw new IllegalStateException(var8);
               }
            }
         } else {
            return false;
         }
      });
      if (t.name.equals("control")) {
         float[] hp = new float[]{0.0F};
         s.action("control_real_attack", GAME, 0.0F, (mc, a) -> {
            hp[0] = HageQa.onServer(mc, p -> this.enemy.getHealth());
            KeyMapping.click(mc.options.keyAttack.getKey());
         });
         s.waitFor("control_real_melee_contact", GAME, 0.0F, 5.0F, mc -> this.enemy.getHealth() < hp[0]);
         s.action("control_body_check", GAME, 0.0F, (mc, a) -> {
            String physical = HageQa.onServer(mc, p -> this.placement(p));
            HageQa.result(a, "control_health_drop", this.enemy.getHealth() < hp[0], "hp=" + hp[0] + "->" + this.enemy.getHealth() + " " + physical);
         });
         s.waitFor("control_recovered", GAME, 0.3F, 5.0F, mc -> !CloverMeleeCombo.state(mc.player).active(mc.level.getGameTime()));
      } else {
         s.action(t.name + "_page", GAME, 0.0F, (mc, a) -> {
            this.lastTick = -1L;
            this.nextPress = 0;
            this.firstClicked = false;
            t.atPress = HageQa.onServer(mc, this::placement);
            this.current = t;
            HageQa.castPage(mc, "heath_heavenly_ice_fang");
         });
         s.waitFor(t.name + "_cast_and_attack", GAME, 0.0F, 15.0F, mc -> this.drive(mc, t));
         s.action(t.name + "_score", GAME, 0.0F, (mc, a) -> {
            this.current = null;
            HageQa.onServer(mc, p -> null);
            this.verify(a, t);
            this.save();
         });
      }
   }

   private String placement(ServerPlayer p) {
      return "dimension="
         + p.level().dimension().identifier()
         + " feet="
         + p.position()
         + " eye="
         + p.getEyePosition()
         + " yaw="
         + p.getYRot()
         + " targetFeet="
         + this.enemy.position()
         + " targetCenter="
         + this.enemy.getBoundingBox().getCenter()
         + " serverAim="
         + CloverCastService.aim(p, p.level())
         + " harm="
         + Combat.canHarm(p, this.enemy)
         + " allies="
         + p.isAlliedTo(this.enemy)
         + " lineOfSight="
         + p.hasLineOfSight(this.enemy);
   }

   private boolean drive(Minecraft mc, HeathFangMeleeScenario.Trial t) {
      long now = mc.level.getGameTime();
      if (now == this.lastTick) {
         return false;
      } else {
         this.lastTick = now;
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
         if (t.cast < 0L) {
            if (cast == null || !"heath_heavenly_ice_fang".equals(cast.moveId()) || now - cast.startTick() > this.recovery - 5) {
               return false;
            }

            t.cast = cast.startTick();
            t.acceptedCast = "origin=" + cast.origin() + " yaw=" + cast.yaw() + " aim=" + cast.aim() + " ground=" + cast.groundY();
         }

         long age = now - t.cast;
         t.fangHit = t.fangHit
            | ClientHeathEffects.events(mc.player.getId(), t.cast).stream().anyMatch(e -> e.event().equals("hit") && e.targetId() == this.enemy.getId());
         if (t.boss && age == this.recovery - 5) {
            mc.options.keyAttack.setDown(true);
            click(mc, t, now, "hold-start");
         }

         if (t.boss && age == this.recovery + 5) {
            mc.options.keyAttack.setDown(false);
            t.presses.add(new HeathFangMeleeScenario.Press(now, "release"));
         }

         if (t.boss && !this.firstClicked && now >= t.cast + this.recovery + 7L) {
            click(mc, t, now, "attack");
            this.firstClicked = true;
         }

         if (t.firstAttack >= 0L && this.nextPress < 4) {
            MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
            if (state.step() == this.nextPress && state.localFrames(now) >= MeleeComboChain.chainFrames(this.nextPress) / 2.0) {
               click(mc, t, now, "buffer-" + (this.nextPress + 2));
               this.nextPress++;
            }
         }

         if (age >= 10L && age <= 69L && (t.frames.isEmpty() || now - t.frames.getLast().tick >= 2L)) {
            String file = String.format(Locale.ROOT, "fang-m1-%s-t%03d.png", t.name, age);
            t.frames.add(new HeathFangMeleeScenario.Capture(now, file));
            Screenshot.grab(this.script.output().toFile(), file, mc.gameRenderer.mainRenderTarget(), 1, msg -> {});
         }

         return age >= 103L;
      }
   }

   private static void click(Minecraft mc, HeathFangMeleeScenario.Trial t, long now, String what) {
      t.presses.add(new HeathFangMeleeScenario.Press(now, what));
      KeyMapping.click(mc.options.keyAttack.getKey());
   }

   private void recordAttackInput(InteractionKeyMappingTriggered event) {
      HeathFangMeleeScenario.Trial t = this.current;
      Minecraft mc = Minecraft.getInstance();
      if (t != null && event.isAttack() && mc.level != null) {
         t.presses.add(new HeathFangMeleeScenario.Press(mc.level.getGameTime(), "dispatch (server tick " + this.player.level().getGameTime() + ")"));
      }
   }

   private void firstEligibleInput(Pre event) {
      HeathFangMeleeScenario.Trial t = this.current;
      if (t != null && !t.boss && !this.firstClicked && t.cast >= 0L && t.lastServerTick >= t.cast + this.recovery - 2L) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.gui.screen() == null) {
            try {
               t.unlocked.get(250L, TimeUnit.MILLISECONDS);
            } catch (TimeoutException var5) {
               return;
            } catch (Exception var6) {
               throw new IllegalStateException(var6);
            }

            click(mc, t, mc.level.getGameTime(), "attack");
            this.firstClicked = true;
         }
      }
   }

   private void sampleServer(Post event) {
      HeathFangMeleeScenario.Trial t = this.current;
      if (t != null && t.cast >= 0L) {
         MeleeComboChain.State state = CloverMeleeCombo.state(this.player);
         long now = this.player.level().getGameTime();
         boolean busy = CloverHeathCombat.busy(this.player);
         t.lastServerTick = now;
         if (!busy && t.firstAllowed < 0L) {
            t.firstAllowed = now;
            t.unlocked.complete(now);
         }

         if (state.step() == 0 && t.firstAttack < 0L) {
            t.firstAttack = state.startTick();
         }

         t.server
            .add(
               new HeathFangMeleeScenario.Sample(
                  now, busy, state.step(), state.startFrame(), state.queued(), state.targetId(), this.enemy.getHealth(), this.enemy.getY() - this.arena.y
               )
            );
      }
   }

   private void sampleDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post evt) {
      HeathFangMeleeScenario.Trial t = this.current;
      if (t != null && evt.getEntity() == this.enemy && evt.getSource().getEntity() == this.player) {
         MeleeComboChain.State state = CloverMeleeCombo.state(this.player);
         t.damage
            .add(
               new HeathFangMeleeScenario.Blow(
                  this.player.level().getGameTime(),
                  evt.getSource().getMsgId(),
                  state.step(),
                  state.startFrame(),
                  evt.getHealthDamage(),
                  this.enemy.getHealth()
               )
            );
      }
   }

   private void draw(double tick, float yaw, @Nullable String clip, @Nullable ComboOneMotion.Pose pose, float partial) {
      HeathFangMeleeScenario.Trial t = this.current;
      if (t != null && t.cast >= 0L && pose != null) {
         LocalPlayer p = Minecraft.getInstance().player;
         MeleeComboChain.State st = CloverMeleeCombo.state(p);
         Vec3 feet = p.getPosition(partial);
         t.body
            .add(
               new HeathFangMeleeScenario.Draw(
                  tick,
                  String.valueOf(clip),
                  st.step(),
                  st.startFrame(),
                  point(pose, MeleeContactShape.Limb.LEFT_FIST, feet, yaw, p.getScale()),
                  point(pose, MeleeContactShape.Limb.RIGHT_FIST, feet, yaw, p.getScale()),
                  point(pose, MeleeContactShape.Limb.LEFT_FOOT, feet, yaw, p.getScale()),
                  point(pose, MeleeContactShape.Limb.RIGHT_FOOT, feet, yaw, p.getScale()),
                  feet.y
               )
            );
      }
   }

   private static List<Double> point(ComboOneMotion.Pose pose, MeleeContactShape.Limb limb, Vec3 feet, float yaw, float scale) {
      Vec3 p = MeleeContactShape.at(pose, limb, feet, yaw, scale).center();
      return List.of(p.x, p.y, p.z);
   }

   private void verify(ClientAudit.Script a, HeathFangMeleeScenario.Trial t) {
      HageQa.result(a, t.name + "_fang_hit", t.fangHit, "cast=" + t.cast + " target=" + this.enemy.getId());
      HageQa.result(
         a,
         t.name + "_handoff",
         t.firstAllowed == t.cast + this.recovery && (t.boss ? t.firstAttack >= t.cast + this.recovery + 7L : t.firstAttack == t.firstAllowed),
         "cast=" + t.cast + " firstAllowed=" + t.firstAllowed + " firstAccepted=" + t.firstAttack + " key=" + t.presses
      );

      for (int step = 0; step < 5; step++) {
         int which = step;
         boolean accepted = t.server.stream().anyMatch(f -> f.step == which);
         boolean drawn = t.body.stream().anyMatch(f -> f.clip.equals(MeleeComboChain.clip(which)));
         HageQa.result(a, t.name + "_strike_" + (step + 1), accepted && drawn, "server=" + accepted + " submitted=" + drawn);
      }

      long blows = t.damage.stream().filter(d -> d.step >= 0 && d.amount > 0.0F && !d.source.endsWith("move")).count();
      HageQa.result(a, t.name + "_m1_damage", blows > 0L, "health-damaging melee contacts=" + blows + " events=" + t.damage);

      for (HeathFangMeleeScenario.Blow hit : t.damage) {
         if ("blockclover.strike".equals(hit.source) && hit.step >= 0 && !(hit.amount <= 0.0F)) {
            String intended = MeleeComboChain.clip(hit.step);
            boolean inContact = t.body.stream().anyMatch(f -> intended.equals(f.clip) && Math.abs(f.tick - hit.tick) <= 1.6);
            HageQa.result(
               a,
               t.name + "_visible_damage_" + hit.tick,
               inContact,
               "HP=" + hit.health + " amount=" + hit.amount + " tick=" + hit.tick + " expected drawn clip=" + intended
            );
         }
      }
   }

   private void save() throws IOException {
      Files.writeString(this.script.output().resolve("fang-melee.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.trials));
   }

   private record Blow(long tick, String source, int step, long startFrame, float amount, float health) {
   }

   private record Capture(long tick, String file) {
   }

   private record Draw(
      double tick, String clip, int step, long startFrame, List<Double> left, List<Double> right, List<Double> leftFoot, List<Double> rightFoot, double feetY
   ) {
   }

   private record Press(long tick, String action) {
   }

   private record Sample(long tick, boolean busy, int step, long startFrame, boolean queued, int focus, float hp, double targetHeight) {
   }

   private record SavedPlayer(
      ResourceKey<Level> dimension,
      Vec3 pos,
      float yaw,
      float pitch,
      GameType mode,
      boolean flying,
      int slot,
      ItemStack first,
      float hp,
      double mana,
      @Nullable CloverPlayerGrimoire books
   ) {
   }

   private static final class Trial {
      final String name;
      final boolean boss;
      volatile long cast = -1L;
      volatile long firstAttack = -1L;
      long firstAllowed = -1L;
      transient volatile long lastServerTick = -1L;
      final transient CompletableFuture<Long> unlocked = new CompletableFuture<>();
      boolean fangHit;
      String atPress;
      String acceptedCast;
      final List<HeathFangMeleeScenario.Press> presses = new ArrayList<>();
      final List<HeathFangMeleeScenario.Sample> server = Collections.synchronizedList(new ArrayList<>());
      final List<HeathFangMeleeScenario.Blow> damage = Collections.synchronizedList(new ArrayList<>());
      final List<HeathFangMeleeScenario.Draw> body = new ArrayList<>();
      final List<HeathFangMeleeScenario.Capture> frames = new ArrayList<>();

      Trial(String name, boolean boss) {
         this.name = name;
         this.boss = boss;
      }
   }
}
