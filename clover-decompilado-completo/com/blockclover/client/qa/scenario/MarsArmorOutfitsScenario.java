package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.network.CloverMarsEventPayload;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public final class MarsArmorOutfitsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String ARMOR = "mars_nemean_armor";
   private static final int SITE = 1392;
   private static final List<String> OUTFITS = List.of(
      "commoner", "hage_field_blue", "hage_field_russet", "hage_field_sage", "torn_shawl", "old_woman", "seihi", "asta_black_bulls", "mars_diamond_kingdom"
   );
   private static final double CLOSE = 1.9;
   private static final String[] BONES = new String[]{"bipedBody", "bipedBody", "bipedRightArm", "bipedLeftArm", "bipedRightForearm", "bipedLeftForearm"};
   private static final float[] HEIGHTS = new float[]{15.0F, 22.0F, 22.0F, 22.0F, 12.0F, 12.0F};
   private static boolean listening;
   private static MarsArmorOutfitsScenario live;
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private final Map<String, List<Double>> errors = new LinkedHashMap<>();
   private final Map<String, Integer> castFrames = new LinkedHashMap<>();
   private final Map<String, Integer> clipless = new LinkedHashMap<>();
   private final Map<String, Set<String>> clips = new LinkedHashMap<>();
   private final Matrix4f ma = new Matrix4f();
   private final Matrix4f mb = new Matrix4f();
   private CloverAppearance savedLook;
   private Vec3 home;
   private ServerLevel homeLevel;
   private float homeYaw;
   private float homePitch;
   private GameType mode;
   private CameraType oldView;
   private long pressed;
   private long start = -1L;
   private long armorCast;
   private long armoredBefore;
   private String phase;
   private boolean meleeSeen;
   private boolean airborne;
   private boolean hudHidden;
   private int draws;
   private int fov;
   private int fpFrames;
   private int fpArmFrames;
   private String handsBefore = "";
   private double viewAngle = Double.NaN;
   private String worstBone = "";
   private static final double BLEND = 8.0;
   private final List<double[]> blendOut = new ArrayList<>();
   private double blendOutTicks;
   private final Map<String, Integer> worstBones = new LinkedHashMap<>();
   private ArmorStand observer;

   @Override
   public String description() {
      return "Nemean Armor: plain locomotion right after forming (pose match) and the plates over every starter outfit";
   }

   @Override
   public void build(ClientAudit.Script s) {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.frame();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (live != null) {
               live.firstPersonProbe();
            }
         });
      }

      live = this;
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
      s.command("clear_weather", GAME, 0.0F, "weather clear");
      s.action("equip_mars_on_open_ground", GAME, 0.3F, (mc, a) -> {
         this.oldView = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.hudHidden = mc.gui.hud.isHidden();
         Item item = (Item)BuiltInRegistries.ITEM.getValue(BlockClover.id("mars_grimoire"));
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.homeLevel = p.level();
            this.homeYaw = p.getYRot();
            this.homePitch = p.getXRot();
            this.mode = p.gameMode();
            this.savedLook = CloverAppearances.stored(p);
            Inventory inventory = p.getInventory();

            for (int ix = 0; ix < inventory.getContainerSize(); ix++) {
               this.savedSlots.add(inventory.getItem(ix).copy());
            }

            p.setGameMode(GameType.SURVIVAL);
            inventory.clearContent();
            inventory.setSelectedSlot(0);
            inventory.setItem(0, new ItemStack(item));
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            CloverMana.fill(p);
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(87, 87).getHeight(Types.MOTION_BLOCKING, 1392, 1392) + 1;
            p.teleportTo(level, 1392.5, y, 1392.5, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         CharacterRenderer.observeAvatarDraws(this::drawn);
      });
      s.waitFor(
         "book_equipped", GAME, 0.2F, 12.0F, mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book && book.book().id().equals("mars")
      );
      HageQa.drawBook(s, "mars_book", "mars");
      s.action("compose_outfit_looks", GAME, 0.0F, (mc, a) -> {
         for (String ox : OUTFITS) {
            CharacterRenderer.request(look(mc, ox));
         }
      });
      s.waitFor(
         "outfit_looks_ready", GAME, 0.0F, 90.0F, mc -> OUTFITS.stream().map(ox -> CharacterRenderer.request(look(mc, ox))).toList().stream().allMatch(b -> b)
      );
      this.outfit(s, "torn_shawl");
      s.command("clear_mobs_pose", GAME, 0.0F, "kill @e[type=minecraft:slime]");
      s.action("face_north", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(10.0F);
      });
      s.action("base_idle", GAME, 0.3F, (mc, a) -> this.phase = "base_idle");
      s.action("base_walk", GAME, 0.6F, (mc, a) -> {
         this.phase = "base_walk";
         mc.options.keyUp.setDown(true);
      });
      s.action("base_stop", GAME, 1.0F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         this.phase = "base_settle";
         mc.player.setYRot(180.0F);
      });
      s.action("base_jump", GAME, 0.6F, (mc, a) -> {
         this.phase = "base_jump";
         mc.options.keyJump.setDown(true);
      });
      s.waitForTicks("base_in_the_air", GAME, 0.0F, 12, 2.0F, mc -> {
         mc.options.keyJump.setDown(false);
         return !mc.player.onGround();
      });
      s.waitForTicks("base_landed", GAME, 0.0F, 30, 3.0F, mc -> mc.player.onGround());
      s.action("base_done", GAME, 0.5F, (mc, a) -> {
         this.phase = null;
         mc.player.setYRot(0.0F);
         mc.player.setXRot(10.0F);
      });
      this.cast(s);
      s.waitForTicks("armor_formed", GAME, 0.0F, 60, 6.0F, mc -> this.formed(mc));
      s.action("idle_after_forming", GAME, 0.0F, (mc, a) -> this.phase = "idle");
      s.capture("pose_idle_third", GAME, 0.5F);
      s.action("walk_after_forming", GAME, 0.5F, (mc, a) -> {
         this.phase = "walk";
         mc.options.keyUp.setDown(true);
      });
      s.capture("pose_walk_third", GAME, 1.0F);
      s.action("stop_walking", GAME, 0.5F, (mc, a) -> {
         mc.options.keyUp.setDown(false);
         this.phase = "settle";
      });
      s.action("jump_after_forming", GAME, 0.5F, (mc, a) -> {
         this.phase = "jump";
         this.airborne = false;
         mc.options.keyJump.setDown(true);
      });
      s.waitForTicks("in_the_air", GAME, 0.0F, 12, 2.0F, mc -> {
         mc.options.keyJump.setDown(false);
         return !mc.player.onGround();
      });
      s.capture("pose_jump_third", GAME, 0.0F);
      s.waitForTicks("landed", GAME, 0.0F, 30, 3.0F, mc -> mc.player.onGround());
      s.action("pose_report", GAME, 0.5F, (mc, a) -> {
         this.phase = null;
         this.poseReport(mc, a);
      });
      s.action("close_views_on", GAME, 0.0F, (mc, a) -> {
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         mc.options.fov().set(70);
      });

      for (int i = 0; i < OUTFITS.size(); i += 2) {
         s.waitFor(
            "armor_ready_" + i, GAME, 0.0F, 25.0F, mc -> mc.level.getGameTime() - this.armorCast >= 325L && !ClientMarsEffects.wearing(mc.player.getId())
         );
         s.action("third_for_cast_" + i, GAME, 0.0F, (mc, a) -> {
            mc.setCameraEntity(mc.player);
            this.viewAngle = Double.NaN;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(0.0F);
            mc.player.setXRot(10.0F);
         });
         s.action("book_out_" + i, GAME, 0.0F, (mc, a) -> {
            if (!BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }
         });
         s.waitFor("book_drawn_" + i, GAME, 0.3F, 10.0F, mc -> BattleMode.bookDrawn(mc.player));
         this.cast(s);
         s.waitForTicks("armor_formed_" + i, GAME, 0.0F, 60, 6.0F, mc -> this.formed(mc));
         s.action("book_away_" + i, GAME, 1.2F, (mc, a) -> {
            if (BattleMode.on()) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }
         });

         for (String o : OUTFITS.subList(i, Math.min(i + 2, OUTFITS.size()))) {
            this.views(s, o);
         }
      }

      s.action("restore_player", GAME, 0.2F, (mc, a) -> {
         CharacterRenderer.observeAvatarDraws(null);
         mc.options.keyUp.setDown(false);
         mc.options.keyJump.setDown(false);
         this.viewAngle = Double.NaN;
         this.phase = null;
         CloverClientConfig.clearFramingPreview();
         if (this.fov > 0) {
            mc.options.fov().set(this.fov);
         }

         if (mc.gui.hud.isHidden() != this.hudHidden) {
            mc.gui.hud.toggle();
         }

         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldView);
         live = null;
         HageQa.onServer(mc, p -> {
            CloverAppearances.set(p, this.savedLook);
            Inventory inventory = p.getInventory();
            inventory.clearContent();

            for (int k = 0; k < this.savedSlots.size(); k++) {
               inventory.setItem(k, this.savedSlots.get(k));
            }

            p.setGameMode(this.mode);
            p.teleportTo(this.homeLevel, this.home.x, this.home.y, this.home.z, Set.of(), this.homeYaw, this.homePitch, true);
            return null;
         });
      });
      s.done(GAME, 0.2F);
   }

   private void outfit(ClientAudit.Script s, String outfit) {
      s.command("outfit_" + outfit, GAME, 0.0F, "clover appearance outfit " + outfit + " @a");
      s.waitFor("outfit_" + outfit + "_drawn", GAME, 0.1F, 20.0F, mc -> {
         CloverAppearance look = ClientAppearances.effective(mc.player.getUUID());
         return look.outfit().equals(outfit) && CharacterRenderer.request(look);
      });
   }

   private void views(ClientAudit.Script s, String outfit) {
      this.outfit(s, outfit);
      s.action(outfit + "_count_tucked", GAME, 0.0F, (mc, a) -> this.armoredBefore = CharacterRenderer.armoredBodySubmits());
      s.action(outfit + "_face_north", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(0.0F);
         mc.player.setXRot(10.0F);
      });
      s.action(outfit + "_front_view", GAME, 0.5F, (mc, a) -> {
         this.view(mc, 0.0);
         mc.options.keyUp.setDown(true);
         a.log(outfit + " close-ups: battle mode " + BattleMode.on() + ", body clip " + CharacterRenderer.locomotionDraws().bodyClip());
      });
      s.capture(outfit + "_front_chest", GAME, 0.3F);
      s.action(outfit + "_back_view", GAME, 0.0F, (mc, a) -> this.view(mc, 180.0));
      s.capture(outfit + "_back_chest", GAME, 0.3F);
      s.action(outfit + "_side_walk_view", GAME, 0.0F, (mc, a) -> this.view(mc, 90.0));
      s.capture(outfit + "_side_walk", GAME, 0.3F);
      s.action(
         outfit + "_stop_walking",
         GAME,
         0.0F,
         (mc, a) -> {
            mc.options.keyUp.setDown(false);
            boolean worn = ClientMarsEffects.wearing(mc.player.getId()) && CloverMarsStatus.of(mc.player).armorHp() > 0.0F;
            long tucked = CharacterRenderer.armoredBodySubmits() - this.armoredBefore;
            HageQa.result(
               a,
               outfit + "_plates_over_tucked_outfit",
               worn && tucked > 3L,
               "worn " + worn + ", tucked body draws " + tucked + ", outfit " + ClientAppearances.effective(mc.player.getUUID()).outfit()
            );
         }
      );
      s.action(outfit + "_first_view", GAME, 0.4F, (mc, a) -> {
         this.viewAngle = Double.NaN;
         mc.setCameraEntity(mc.player);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         mc.options.setCameraType(CameraType.FIRST_PERSON);
         this.fpFrames = this.fpArmFrames = 0;
         this.handsBefore = CloverMoveVfxRenderer.handStats();
      });
      s.capture(outfit + "_first_person", GAME, 0.3F);
      s.action(
         outfit + "_checks",
         GAME,
         0.0F,
         (mc, a) -> {
            String hands = CloverMoveVfxRenderer.handStats();
            HageQa.result(
               a,
               outfit + "_first_person_gauntlets",
               submitted(hands) > submitted(this.handsBefore),
               this.fpArmFrames
                  + " of "
                  + this.fpFrames
                  + " first-person frames drew an arm the gauntlets ride; hand pass "
                  + this.handsBefore
                  + " -> "
                  + hands
            );
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            if (!mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }
         }
      );
   }

   private void cast(ClientAudit.Script s) {
      s.action("refill_mana", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         return null;
      }));
      s.action("armor_key", GAME, 0.1F, (mc, a) -> {
         this.pressed = mc.level.getGameTime();
         this.start = -1L;
         HageQa.castPage(mc, "mars_nemean_armor");
      });
      s.waitFor("armor_cast", GAME, 0.0F, 9.0F, mc -> {
         CloverMarsEventPayload event = ClientMarsEffects.latest(mc.player.getId(), "mars_nemean_armor");
         if (event != null && event.start() >= this.pressed - 5L) {
            this.start = event.start();
            this.armorCast = this.start;
            return true;
         } else {
            return false;
         }
      });
   }

   private boolean formed(Minecraft mc) {
      ClientMarsEffects.Run run = ClientMarsEffects.run(mc.player.getId(), this.start, "mars_nemean_armor");
      return run != null && run.formed != null && CloverMarsStatus.of(mc.player).armorHp() > 0.0F;
   }

   private static CloverAppearance look(Minecraft mc, String outfit) {
      CloverAppearance b = ClientAppearances.effective(mc.player.getUUID());
      return new CloverAppearance(
         b.v(), b.skinTone(), b.hairStyle(), b.hairColor(), b.eyeShape(), b.eyeColor(), outfit, b.facialHair(), b.necklace(), b.headpiece()
      );
   }

   private void drawn(int id, double at, float bodyYaw, String clip, ComboOneMotion.Pose pose, float partial, Vec3 feet) {
      Minecraft mc = Minecraft.getInstance();
      if (this.phase != null && mc.player != null && id == mc.player.getId()) {
         double sinceFormed = Double.NaN;
         if (this.phase.startsWith("base")) {
            if (ClientMarsEffects.wearing(id)) {
               return;
            }
         } else {
            ClientMarsEffects.Run run = ClientMarsEffects.run(id, this.start, "mars_nemean_armor");
            if (run == null || run.formed == null || at < run.formed.tick() + 2L) {
               return;
            }

            sinceFormed = at - run.formed.tick();
         }

         if (CloverMeleeCombo.state(mc.player).active(at) || ClientCombos.current(id, at) != null) {
            this.meleeSeen = true;
         }

         if (!mc.player.onGround()) {
            this.airborne = true;
         }

         if (clip != null && pose != null) {
            this.clips.computeIfAbsent(this.phase, k -> new TreeSet<>()).add(clip);
            if (clip.startsWith("move:")) {
               this.castFrames.merge(this.phase, 1, Integer::sum);
            } else if (this.draws++ % 2 == 0) {
               double best = Double.MAX_VALUE;

               try {
                  double length = ComboOneMotion.locomotionDuration(clip);
                  String bestBone = "";

                  for (double t = 0.0; t <= length; t += 0.016666666666666666) {
                     double e = this.error(pose, ComboOneMotion.sampleLocomotion(clip, t));
                     if (e < best) {
                        best = e;
                        bestBone = this.worstBone;
                     }
                  }

                  this.worstBone = bestBone;
               } catch (RuntimeException var21) {
                  this.clipless.merge(this.phase + ":" + clip, 1, Integer::sum);
                  return;
               }

               if (sinceFormed < 8.0) {
                  this.blendOut.add(new double[]{sinceFormed, best});
               } else {
                  this.errors.computeIfAbsent(this.phase, k -> new ArrayList<>()).add(best);
                  if (best > 1.0) {
                     this.worstBones.merge(this.phase + ":" + this.worstBone, 1, Integer::sum);
                  }
               }
            }
         } else {
            this.clipless.merge(this.phase, 1, Integer::sum);
         }
      }
   }

   private double error(ComboOneMotion.Pose a, ComboOneMotion.Pose b) {
      double worst = 0.0;
      Quaternionf ra = a.boneMatrix("biped", 0.0F, this.ma).getNormalizedRotation(new Quaternionf()).conjugate();
      Quaternionf rb = b.boneMatrix("biped", 0.0F, this.mb).getNormalizedRotation(new Quaternionf()).conjugate();
      Quaternionf qa = new Quaternionf();
      Quaternionf qb = new Quaternionf();

      for (int i = 0; i < BONES.length; i++) {
         new Quaternionf(ra).mul(a.boneMatrix(BONES[i], HEIGHTS[i], this.ma).getNormalizedRotation(qa), qa);
         new Quaternionf(rb).mul(b.boneMatrix(BONES[i], HEIGHTS[i], this.mb).getNormalizedRotation(qb), qb);
         double w = Math.min(1.0F, Math.abs(qa.conjugate().mul(qb).w));
         double d = Math.toDegrees(2.0 * Math.acos(w));
         if (d > worst) {
            worst = d;
            this.worstBone = BONES[i] + "@" + HEIGHTS[i];
         }
      }

      return worst;
   }

   private void poseReport(Minecraft mc, ClientAudit.Script a) throws Exception {
      Map<String, Object> out = new LinkedHashMap<>();
      boolean ok = !this.meleeSeen;
      Map<String, double[]> stats = new LinkedHashMap<>();

      for (String p : List.of("base_idle", "base_walk", "base_settle", "base_jump", "idle", "walk", "settle", "jump")) {
         List<Double> e = new ArrayList<>(this.errors.getOrDefault(p, List.of()));
         e.sort(null);
         double median = e.isEmpty() ? Double.NaN : e.get(e.size() / 2);
         double p90 = e.isEmpty() ? Double.NaN : e.get((int)(e.size() * 0.9));
         double max = e.isEmpty() ? Double.NaN : e.getLast();
         int cast = this.castFrames.getOrDefault(p, 0);
         int none = this.clipless.getOrDefault(p, 0);
         Map<String, Object> row = new LinkedHashMap<>();
         row.put("samples", e.size());
         row.put("median_deg", median);
         row.put("p90_deg", p90);
         row.put("max_deg", max);
         row.put("cast_take_frames", cast);
         row.put("no_clip_frames", none);
         row.put("clips", this.clips.getOrDefault(p, Set.of()));
         out.put(p, row);
         stats.put(p, new double[]{median, p90});
         double[] base = stats.get("base_" + p);
         boolean phaseOk = cast == 0
            && none == 0
            && (
               p.startsWith("base")
                  || p.equals("settle")
                  || e.size() >= 5 && base != null && median <= base[0] + 1.5 && p90 <= base[1] + (p.equals("jump") ? 7.0 : 3.0)
            );
         ok &= phaseOk;
         if (base != null) {
            row.put("vs_base_median_deg", median - base[0]);
         }

         a.log(
            String.format(
               "pose %s: %d samples, median %.2f, p90 %.2f, max %.2f deg; cast-take frames %d, no-clip frames %d; clips %s",
               p,
               e.size(),
               median,
               p90,
               max,
               cast,
               none,
               this.clips.getOrDefault(p, Set.of())
            )
         );
      }

      double steady = stats.get("base_idle")[0] + 5.0;

      for (double[] b : this.blendOut) {
         if (b[1] > steady) {
            this.blendOutTicks = Math.max(this.blendOutTicks, b[0]);
         }
      }

      out.put("blend_out", this.blendOut);
      out.put("blend_out_last_tick_off_idle", this.blendOutTicks);
      a.log(
         String.format(
            "blend out of the cast take: last frame over %.1f deg at %.2f ticks after the plates closed (%d samples)",
            steady,
            this.blendOutTicks,
            this.blendOut.size()
         )
      );
      ok &= this.blendOutTicks <= 6.0;
      out.put("other", this.clipless);
      out.put("worst_bones_over_1_deg", this.worstBones);
      out.put("melee_seen", this.meleeSeen);
      out.put("airborne", this.airborne);
      ok &= this.airborne && this.clips.getOrDefault("walk", Set.of()).stream().anyMatch(c -> c.contains("walk") || c.contains("run"));
      Files.writeString(a.output().resolve("mars-armor-pose.json"), new GsonBuilder().setPrettyPrinting().create().toJson(out));
      HageQa.result(
         a,
         "plain_locomotion_after_forming",
         ok,
         "idle/walk/jump arms and spine match the plain locomotion (no-armor baseline); no melee "
            + !this.meleeSeen
            + ", airborne "
            + this.airborne
            + " (mars-armor-pose.json)"
      );
   }

   private void view(Minecraft mc, double angle) {
      this.viewAngle = angle;
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      this.place(mc);
      mc.setCameraEntity(this.observer);
   }

   private void place(Minecraft mc) {
      LocalPlayer p = mc.player;
      float part = CloverEffectClock.partial();
      double yaw = Math.toRadians(p.getYRot() + this.viewAngle);
      Vec3 feet = ClientDodgePose.renderFeet(p, part, p.getPosition(part));
      Vec3 chest = feet.add(0.0, 1.15, 0.0);
      Vec3 eye = chest.add(-Math.sin(yaw) * 1.9, 0.05, Math.cos(yaw) * 1.9);
      if (this.observer == null) {
         this.observer = new ArmorStand(mc.level, eye.x, eye.y, eye.z);
      }

      float[] look = CloverAimMath.rotation(chest.subtract(eye));
      this.observer.snapTo(eye.x, eye.y - this.observer.getEyeHeight(), eye.z, look[0], look[1]);
      this.observer.setYHeadRot(look[0]);
   }

   private void frame() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && !Double.isNaN(this.viewAngle) && mc.getCameraEntity() == this.observer) {
         this.place(mc);
      }
   }

   private static long submitted(String stats) {
      Matcher m = Pattern.compile("(\\d+) submitted").matcher(stats);
      return m.find() ? Long.parseLong(m.group(1)) : -1L;
   }

   private void firstPersonProbe() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson()) {
         this.fpFrames++;
         double now = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         if (CloverModeBones.firstPersonArm(HumanoidArm.RIGHT, now) != null || CloverModeBones.firstPersonArm(HumanoidArm.LEFT, now) != null) {
            this.fpArmFrames++;
         }
      }
   }
}
