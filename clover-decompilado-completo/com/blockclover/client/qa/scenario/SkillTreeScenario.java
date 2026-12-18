package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.camera.CloverShoulderCamera;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.EnemyBars;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.EnemyBarPayload;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.PagePresentation;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.quest.QuestQa;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCuePayload;
import com.blockclover.skill.SkillSave;
import com.blockclover.skill.SkillSlotRules;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTreeRules;
import com.blockclover.skill.SkillTrees;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Screenshot;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team.Visibility;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.client.event.RenderNameTagEvent.DoRender;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class SkillTreeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SETTLE_TICKS = 4;
   private static final int CLIENT_SYNC_TICKS = 3;
   private static final Set<String> ALLY_BOOKS = Set.of("asta", "heath", "lotus", "mars", "mimosa", "noelle", "yuno");
   private static final Identifier LAYER_FLASH = BlockClover.id("move_screen_flash");
   private static final Set<Identifier> METER_HUD_LAYERS = Set.of(BlockClover.id("hud_vitals"), BlockClover.id("hud_anti_magic"));
   private static final Map<String, Set<String>> BUILTIN_METER_NODES = Map.of(
      "asta",
      Set.of("quiet_breathing", "hold_the_flat"),
      "heath",
      Set.of("measured_breath", "second_hand"),
      "mars",
      Set.of("crystal_debt"),
      "luck",
      Set.of("rain_runner", "dry_ground", "copper_toe", "copper_knuckles", "blue_afterglow", "closed_circuit", "spare_current", "still_smiling")
   );
   private static final Map<String, SkillTreeScenario.BookDriver> DRIVERS = new ConcurrentHashMap<>();
   @Nullable
   private static volatile Map<String, Map<String, List<Integer>>> cachedReviewMoments;
   private static final Map<String, Set<String>> cachedManifestMeterNodes = new ConcurrentHashMap<>();
   private final String book;
   private final List<String> cameras;
   private final AtomicInteger written = new AtomicInteger();
   private final Map<String, Map<String, Object>> nodeReports = new LinkedHashMap<>();
   private final List<Map<String, Object>> checkEntries = new ArrayList<>();
   private final Map<String, Integer> untakenQuadsByNode = new LinkedHashMap<>();
   private final Map<String, Integer> takenQuadsByNode = new LinkedHashMap<>();
   private final Map<String, Integer> untakenSkillQuadsByNode = new LinkedHashMap<>();
   private final Map<String, Integer> takenSkillQuadsByNode = new LinkedHashMap<>();
   private final Map<String, Map<String, Integer>> untakenSkillByCamByNode = new LinkedHashMap<>();
   private final Map<String, Map<String, Integer>> takenSkillByCamByNode = new LinkedHashMap<>();
   private final Map<String, SkillTreeScenario.CaptureMoments> untakenMoments = new LinkedHashMap<>();
   private final Map<String, SkillTreeScenario.CaptureMoments> takenMoments = new LinkedHashMap<>();
   private final Map<String, Integer> capturedTickByNode = new LinkedHashMap<>();
   private final Map<String, Boolean> hasVisualLayersByNode = new LinkedHashMap<>();
   private final Map<String, Boolean> meterHudByNode = new LinkedHashMap<>();
   private final Map<String, List<String>> capturedPairs = new LinkedHashMap<>();
   @Nullable
   private volatile SkillTreeScenario.ArmedPhase activePhase;
   private volatile boolean captureSuppressGui;
   private volatile boolean captureKeepMeterHud;
   private double savedFovEffect = -1.0;
   private final Consumer<DoRender> nameTagHook = event -> {
      if (this.captureSuppressGui) {
         event.setCanceled(true);
      }
   };
   private boolean hooksRegistered;
   private final Consumer<Post> serverTickHook = this::onServerTickPost;
   private final Consumer<net.neoforged.neoforge.event.tick.PlayerTickEvent.Post> playerHoldHook = this::onPlayerTickPost;
   @Nullable
   private volatile SkillTreeScenario.Hold hold;
   private volatile String captureCamera = "";
   private final Consumer<Pre> guiLayerHook = this::onRenderGuiLayerPre;
   @Nullable
   private ArmorStand sideCamera;
   private int targetEntityId = -1;
   private int allyEntityId = -1;
   private double anchorX;
   private double anchorY;
   private double anchorZ;
   @Nullable
   private static Double savedDamageTilt;
   static final int MOMENT_TOLERANCE = 3;

   public static List<Integer> reviewMoments(String book, String nodeId) {
      Map<String, List<Integer>> byNode = loadReviewMoments().get(book == null ? "" : book.toLowerCase(Locale.ROOT));
      return byNode == null ? List.of() : byNode.getOrDefault(nodeId, List.of());
   }

   public static int primaryReviewMoment(String book, String nodeId) {
      List<Integer> list = reviewMoments(book, nodeId);
      return list.isEmpty() ? -1 : list.getFirst();
   }

   public static void registerDriver(String book, SkillTreeScenario.BookDriver driver) {
      if (book != null && !book.isEmpty() && driver != null) {
         DRIVERS.put(book.toLowerCase(Locale.ROOT), driver);
      }
   }

   public static void unregisterDriver(String book) {
      if (book != null) {
         DRIVERS.remove(book.toLowerCase(Locale.ROOT));
      }
   }

   public static SkillTreeScenario.BookDriver resolveDriver(String book) {
      String key = book.toLowerCase(Locale.ROOT);
      SkillTreeScenario.BookDriver existing = DRIVERS.get(key);
      if (existing != null) {
         return existing;
      } else {
         String cap = Character.toUpperCase(key.charAt(0)) + key.substring(1);
         String className = SkillTreeScenario.class.getPackageName() + "." + cap + "SkillQaDriver";

         try {
            Class<?> clazz = Class.forName(className);

            try {
               clazz.getMethod("register").invoke(null);
            } catch (NoSuchMethodException var8) {
               if (SkillTreeScenario.BookDriver.class.isAssignableFrom(clazz)) {
                  Constructor<?> ctor = clazz.getDeclaredConstructor();
                  ctor.setAccessible(true);
                  registerDriver(key, (SkillTreeScenario.BookDriver)ctor.newInstance());
               }
            }
         } catch (ClassNotFoundException var9) {
         } catch (ReflectiveOperationException var10) {
            throw new IllegalStateException("Failed to initialize QA driver " + className, var10);
         }

         return DRIVERS.getOrDefault(key, new SkillTreeScenario.BookDriver() {});
      }
   }

   public SkillTreeScenario() {
      this(System.getProperty("blockclover.qa.book", "asta"));
   }

   public SkillTreeScenario(String book) {
      String normalized = book != null && !book.isBlank() ? book.trim().toLowerCase(Locale.ROOT) : "asta";
      if (SkillTrees.get(normalized) == null) {
         throw new IllegalArgumentException("Unknown skill_tree book '" + normalized + "'; expected one of " + SkillTrees.BOOKS);
      } else {
         this.book = normalized;
         this.cameras = parseCameras(normalized);
      }
   }

   private static List<String> parseCameras(String book) {
      String raw = System.getProperty("blockclover.qa.cameras", "").trim();
      if (!raw.isEmpty()) {
         List<String> out = new ArrayList<>();

         for (String part : raw.split(",")) {
            String c = part.trim().toLowerCase(Locale.ROOT);
            if (!c.isEmpty()) {
               out.add(c);
            }
         }

         if (!out.isEmpty()) {
            return List.copyOf(out);
         }
      }

      List<String> defaults = new ArrayList<>(List.of("shoulder", "first_person", "f5", "side", "target_eyes"));
      if (ALLY_BOOKS.contains(book)) {
         defaults.add("ally_eyes");
      }

      return List.copyOf(defaults);
   }

   @Override
   public String description() {
      return "Skill tree QA for book '" + this.book + "': untaken vs taken rule assertions and multi-camera captures beside lab stills";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      SkillTreeDef.Tree tree = SkillTrees.get(this.book);
      if (tree == null) {
         throw new IllegalStateException("Missing skill tree for " + this.book);
      } else {
         List<SkillTreeDef.Node> nodes = this.selectNodes(tree);
         SkillTreeScenario.BookDriver driver = resolveDriver(this.book);
         this.stageArena(s);

         for (SkillTreeDef.Node node : nodes) {
            this.scheduleNode(s, tree, node, driver);
         }

         s.action("write_skill_tree_report", GAME, 0.2F, (mc, x) -> this.writeReportAndHtml(x, tree, nodes));
         s.action("cleanup", GAME, 0.3F, (mc, x) -> this.cleanup(mc));
         s.done(GAME, 0.5F);
      }
   }

   void stageArena(ClientAudit.Script s) {
      CloverGrimoireItem item = CloverItems.GRIMOIRES
         .stream()
         .map(h -> (CloverGrimoireItem)h.get())
         .filter(g -> this.book.equals(g.book().id()))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("Missing grimoire item for book " + this.book));
      HageQa.allPages(s);
      s.command("difficulty_easy", GAME, 0.2F, "difficulty easy");
      s.command("noon", GAME, 0.3F, "time set noon");
      s.command("clear_weather", GAME, 0.1F, "weather clear");
      s.command("clear_mobs", GAME, 0.2F, "kill @e[type=!minecraft:player]");
      s.command("skills_on", GAME, 0.2F, "clover skill on");
      s.action("stage_arena", GAME, 0.4F, (mc, x) -> {
         this.registerHooks();
         this.savedFovEffect = (Double)mc.options.fovEffectScale().get();
         mc.options.fovEffectScale().set(0.0);
         HageQa.onServer(mc, player -> {
            HageQa.pastChurch(player, 5);
            QuestQa.complete(player, "prelude/jul_wolves");
            clearUnlockAndChest(player);
            CloverSkills.setRuntimeOverride(Boolean.TRUE);
            player.setGameMode(GameType.CREATIVE);
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            player.getInventory().clearContent();
            CloverGrimoires.Book grimoireDef = CloverGrimoires.book(this.book);
            if (grimoireDef != null) {
               CloverPlayerGrimoire.bind(player, grimoireDef);
            }

            ServerLevel overworld = player.level().getServer().overworld();
            this.anchorX = 960.5;
            this.anchorY = -60.0;
            this.anchorZ = 960.5;
            player.teleportTo(overworld, this.anchorX, this.anchorY, this.anchorZ, Set.of(), 0.0F, 0.0F, true);
            player.setOnGround(true);
            player.setDeltaMovement(Vec3.ZERO);
            player.setYBodyRot(0.0F);
            player.setYHeadRot(0.0F);
            this.discardArenaStrays(overworld, player);
            hidePlayerNameTag(overworld, player);
            CloverSkills.onContextChanged(player);
            this.spawnActors(overworld);
            return null;
         });
      });
      s.command("level_10", GAME, 0.2F, "clover stats level @a 10");
      s.command("mana_fill_init", GAME, 0.2F, "clover stats mana @a fill");
      s.action(
         "grant_points",
         GAME,
         0.2F,
         (mc, x) -> {
            runSkillCommand(mc, "clover skill give 20");
            String summary = HageQa.onServer(
               mc,
               player -> {
                  clearUnlockAndChest(player);
                  this.discardArenaStrays(player.level(), player);
                  SkillSave save = CloverSkills.saveOf(player);
                  SkillTreeRules.BuildContext ctx = CloverSkills.contextOf(player, this.book, save.bankedPoints());
                  return "staged skill context: enabled="
                     + CloverSkills.enabled()
                     + " equipped="
                     + CloverSkills.equippedBookId(player)
                     + " level="
                     + ctx.level()
                     + " banked="
                     + save.bankedPoints()
                     + " milestones="
                     + ctx.milestones()
                     + " openPages="
                     + ctx.pages().size();
               }
            );
            x.log(summary);
         }
      );
      s.waitFor(
         "book_synced",
         GAME,
         0.2F,
         60.0F,
         mc -> mc.player != null
            && CloverPlayerGrimoire.is(mc.player, this.book)
            && ClientSkills.enabled()
            && Math.abs(mc.player.getX() - this.anchorX) < 2.0
            && Math.abs(mc.player.getZ() - this.anchorZ) < 2.0
            && mc.level != null
            && mc.level.getChunkSource().hasChunk((int)Math.floor(this.anchorX) >> 4, (int)Math.floor(this.anchorZ) >> 4)
      );
      s.action("purge_loaded_strays", GAME, 0.1F, (mc, x) -> HageQa.onServer(mc, player -> {
         this.discardArenaStrays(player.level(), player);
         return null;
      }));
      HageQa.drawBook(s, "battle_book", this.book);
      if ("asta".equals(this.book)) {
         s.waitFor("sword_drawn", GAME, 0.1F, 15.0F, mc -> {
            if (mc.player == null) {
               return false;
            } else if (CloverUnrealSword.held(mc.player)) {
               return true;
            } else {
               try {
                  HageQa.onServer(mc, player -> {
                     if (!CloverUnrealSword.held(player) && !CloverModeService.active(player.getUUID())) {
                        player.getCooldowns().removeCooldown(CloverItems.GRIMOIRE_COOLDOWN.orElseThrow());
                        CloverModeService.keyToggle(player);
                     }

                     return null;
                  });
               } catch (Exception var2x) {
               }

               return false;
            }
         });
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverMoveVfxRenderer.qaExactTick(false);
      this.activePhase = null;
      this.captureSuppressGui = false;
      this.captureKeepMeterHud = false;
      setHudHidden(mc, false);
      freezeDamageTilt(mc, false);
      EnemyBars.setQaMarksOnly(false);
      if (this.savedFovEffect >= 0.0) {
         mc.options.fovEffectScale().set(this.savedFovEffect);
         this.savedFovEffect = -1.0;
      }

      this.unregisterHooks();
      CloverMoveVfxRenderer.qaHide(false);
      CloverTaskCamera.setQaAllowFirstPerson(false);
      CloverShoulderCamera.setQaDisableShoulder(false);
      mc.setCameraEntity(mc.player);
      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      this.sideCamera = null;

      try {
         HageQa.onServer(mc, player -> {
            player.level().getServer().tickRateManager().setFrozen(false);
            CloverSkills.setRuntimeOverride(null);
            if (CloverModeService.active(player.getUUID())) {
               CloverModeService.keyToggle(player);
            }

            CloverCastService.cancel(player);
            Entity target = player.level().getEntity(this.targetEntityId);
            if (target != null) {
               target.discard();
            }

            Entity ally = player.level().getEntity(this.allyEntityId);
            if (ally != null) {
               ally.discard();
            }

            player.getInventory().clearContent();
            return null;
         });
      } catch (Exception var3) {
      }
   }

   private List<SkillTreeDef.Node> selectNodes(SkillTreeDef.Tree tree) {
      String filter = System.getProperty("blockclover.qa.node", "").trim();
      if (filter.isEmpty()) {
         return tree.nodes();
      } else {
         Set<String> wanted = new LinkedHashSet<>();

         for (String part : filter.split(",")) {
            String id = part.trim();
            if (!id.isEmpty()) {
               wanted.add(id);
            }
         }

         List<SkillTreeDef.Node> out = new ArrayList<>();

         for (SkillTreeDef.Node n : tree.nodes()) {
            if (wanted.contains(n.id())) {
               out.add(n);
            }
         }

         if (out.isEmpty()) {
            throw new IllegalArgumentException("No matching nodes in book '" + this.book + "' for filter '" + filter + "'");
         } else {
            return out;
         }
      }
   }

   private void scheduleNode(ClientAudit.Script s, SkillTreeDef.Tree tree, SkillTreeDef.Node node, SkillTreeScenario.BookDriver driver) {
      String prefix = this.book + "_" + node.id();
      List<String> prereqs = prereqChain(tree, node.id());
      String control = driver.controlKeystone(node);
      List<String> controlBuild = prereqs;
      if (control != null) {
         if (control.equals(node.id()) || tree.node(control) == null) {
            throw new IllegalArgumentException("Invalid control keystone for " + node.id() + ": " + control);
         }

         controlBuild = new ArrayList<>(prereqChain(tree, control));
         controlBuild.add(control);
      }

      boolean[] takenSkipped = new boolean[]{false};
      boolean[] takenFailed = new boolean[]{false};
      String[] learnRefusal = new String[]{null};
      s.action(prefix + "_reset_untaken", GAME, 0.1F, (mc, x) -> runSkillCommand(mc, "clover skill reset"));

      for (String pre : controlBuild) {
         s.action(prefix + "_pre_" + pre, GAME, 0.05F, (mc, x) -> {
            if (learnRefusal[0] == null) {
               String refusal = this.learnNode(mc, tree, pre);
               if (refusal != null) {
                  learnRefusal[0] = "prereq learn " + pre + " refused: " + refusal;
                  takenSkipped[0] = true;
                  takenFailed[0] = true;
                  x.fail(this.book + ":" + node.id() + ": " + learnRefusal[0]);
               }
            }
         });
      }

      s.waitFor(
         prefix + "_untaken_synced",
         GAME,
         0.1F,
         5.0F,
         mc -> learnRefusal[0] != null || !ClientSkills.own().active(node.id()) && (control == null || ClientSkills.own().active(control))
      );
      this.schedulePhase(s, node, driver, false, takenSkipped, null);
      s.action(prefix + "_learn", GAME, 0.1F, (mc, x) -> {
         if (learnRefusal[0] == null) {
            String refusal = null;
            if (control != null) {
               runSkillCommand(mc, "clover skill reset");

               for (String prex : prereqs) {
                  refusal = this.learnNode(mc, tree, prex);
                  if (refusal != null) {
                     break;
                  }
               }
            }

            if (refusal == null) {
               refusal = this.learnNode(mc, tree, node.id());
            }

            if (refusal != null) {
               learnRefusal[0] = "learn " + node.id() + " refused: " + refusal;
               takenSkipped[0] = true;
               takenFailed[0] = true;
               x.fail(this.book + ":" + node.id() + ": " + learnRefusal[0]);
            }
         }
      });
      s.waitFor(prefix + "_taken_synced", GAME, 0.1F, 5.0F, mc -> takenSkipped[0] || ClientSkills.own().active(node.id()));
      s.action(prefix + "_taken_gate", GAME, 0.0F, (mc, x) -> {
         if (!takenSkipped[0] && !ClientSkills.own().active(node.id())) {
            learnRefusal[0] = "taken sync failed: clientActive=false for " + node.id();
            takenSkipped[0] = true;
            takenFailed[0] = true;
         }
      });
      this.schedulePhase(s, node, driver, true, takenSkipped, takenFailed);
      s.action(
         prefix + "_verify",
         GAME,
         0.1F,
         (mc, x) -> {
            if (learnRefusal[0] != null) {
               x.log("rule " + this.book + ":" + node.id() + " FAIL " + learnRefusal[0]);
               this.buildPairsAndCopyLabStills(x, node, false, learnRefusal[0], false);
            } else {
               boolean[] buildOk = new boolean[]{false};
               SkillTreeScenario.CheckOutcome outcome = HageQa.onServer(mc, player -> {
                  SkillBuild build = CloverSkills.of(player);
                  boolean serverActive = build.active(node.id());
                  boolean allHooks = true;
                  StringBuilder missingHooks = new StringBuilder();

                  for (SkillTreeDef.Effect eff : node.effects()) {
                     if (!build.has(eff.hook())) {
                        allHooks = false;
                        if (!missingHooks.isEmpty()) {
                           missingHooks.append(", ");
                        }

                        missingHooks.append(eff.hook());
                     }
                  }

                  if (serverActive && allHooks) {
                     buildOk[0] = true;
                     LivingEntity target = living(player.level(), this.targetEntityId);
                     LivingEntity ally = living(player.level(), this.allyEntityId);
                     int uq = this.untakenQuadsByNode.getOrDefault(node.id(), 0);
                     int tq = this.takenQuadsByNode.getOrDefault(node.id(), 0);
                     return driver.assertTaken(mc, player, target, ally, node, uq, tq);
                  } else {
                     return SkillTreeScenario.CheckOutcome.fail("server active=" + serverActive + " missingHooks=[" + missingHooks + "]");
                  }
               });
               boolean clientActive = ClientSkills.own().active(node.id());
               boolean takenValid = !takenFailed[0] && buildOk[0] && clientActive;
               int untakenTotal = this.untakenQuadsByNode.getOrDefault(node.id(), 0);
               int takenTotal = this.takenQuadsByNode.getOrDefault(node.id(), 0);
               int untakenSkill = this.untakenSkillQuadsByNode.getOrDefault(node.id(), 0);
               int takenSkill = this.takenSkillQuadsByNode.getOrDefault(node.id(), 0);
               boolean hasVisualLayers = driver.expectVisualLayers(node, CloverMoveVfxRenderer.hasGatedVisualLayers(this.book, node.id()));
               this.hasVisualLayersByNode.put(node.id(), hasVisualLayers);
               boolean visualGateOk = !hasVisualLayers || takenSkill > 0 && untakenSkill == 0;
               boolean allMoments = driver.extraCaptureTicks(node).isEmpty()
                  || this.untakenMoments.get(node.id()) != null
                     && this.untakenMoments.get(node.id()).complete(this.captureCameras(node))
                     && this.takenMoments.get(node.id()) != null
                     && this.takenMoments.get(node.id()).complete(this.captureCameras(node));
               boolean passed = outcome.ok() && takenValid && visualGateOk && allMoments;
               StringBuilder detailBuf = new StringBuilder();
               if (takenFailed[0]) {
                  detailBuf.append("taken step failed before freeze; ");
               }

               detailBuf.append(outcome.detail());
               if (!allMoments) {
                  detailBuf.append("; missing capture tick or camera");
               }

               if (!visualGateOk) {
                  detailBuf.append("; visual gate failed: ");
                  if (untakenSkill > 0) {
                     detailBuf.append("gated layers for '")
                        .append(node.id())
                        .append("' leaked ")
                        .append(untakenSkill)
                        .append(" quads in untaken run ")
                        .append(this.untakenSkillByCamByNode.getOrDefault(node.id(), Map.of()));
                  }

                  if (takenSkill <= 0) {
                     if (untakenSkill > 0) {
                        detailBuf.append(" & ");
                     }

                     detailBuf.append("gated layers for '")
                        .append(node.id())
                        .append("' drew 0 quads in taken run (totalTakenQuads=")
                        .append(takenTotal)
                        .append(", byCam=")
                        .append(this.takenSkillByCamByNode.getOrDefault(node.id(), Map.of()))
                        .append(")");
                  }
               }

               String detail = detailBuf.toString();
               HageQa.result(
                  x,
                  this.book + ":" + node.id(),
                  passed,
                  detail
                     + " (clientActive="
                     + clientActive
                     + ", hasVisualLayers="
                     + hasVisualLayers
                     + ", untakenSkillQuads="
                     + untakenSkill
                     + ", takenSkillQuads="
                     + takenSkill
                     + ", untakenQuads="
                     + untakenTotal
                     + ", takenQuads="
                     + takenTotal
                     + ")"
               );
               this.buildPairsAndCopyLabStills(x, node, passed, detail, takenValid);
            }
         }
      );
   }

   private void schedulePhase(
      ClientAudit.Script s,
      SkillTreeDef.Node node,
      SkillTreeScenario.BookDriver driver,
      boolean taken,
      @Nullable boolean[] skipFlag,
      @Nullable boolean[] failFlag
   ) {
      String tag = this.book + "_" + node.id() + "_" + (taken ? "taken" : "untaken");
      SkillTreeScenario.CaptureMoments moments = new SkillTreeScenario.CaptureMoments(driver.extraCaptureTicks(node));
      int[] waitTicks = new int[]{10};
      long[] frozenTick = new long[]{-1L};
      boolean[] keyMomentReached = new boolean[]{false};
      int[] phaseMaxTotalQuads = new int[]{0};
      int[] phaseMaxSkillQuads = new int[]{0};
      Map<String, Integer> phaseSkillByCam = new LinkedHashMap<>();
      List<SkillTreeScenario.StagedActor> stagedActors = new ArrayList<>(2);
      int prepareTicks = driver.prepareTicks(node, taken);
      long[] readyAt = new long[]{-1L};
      s.action(tag + "_mana_fill", GAME, 0.05F, (mc, x) -> {
         if (skipFlag == null || !skipFlag[0]) {
            ClientAudit.Script.runCommand(mc, "clover stats mana @a fill");
         }
      });
      s.action(tag + "_prepare", GAME, 0.1F, (mc, x) -> {
         if (skipFlag == null || !skipFlag[0]) {
            this.activePhase = null;
            EnemyBars.setQaMarksOnly(false);
            this.captureSuppressGui = false;
            this.captureKeepMeterHud = false;
            setHudHidden(mc, false);
            freezeDamageTilt(mc, false);
            CloverActiveCasts.clear();
            CloverTaskCamera.setQaAllowFirstPerson(false);
            CloverShoulderCamera.setQaDisableShoulder(true);
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(mc, player -> {
               player.level().getServer().tickRateManager().setFrozen(false);
               this.resetActors(player);
               LivingEntity target = living(player.level(), this.targetEntityId);
               LivingEntity ally = living(player.level(), this.allyEntityId);
               driver.prepareNode(player, target, ally, node, taken);
               readyAt[0] = player.level().getGameTime() + prepareTicks;
               if (target != null) {
                  stagedActors.add(stageStatusHost(player, target));
               }

               if (ally != null) {
                  stagedActors.add(stageStatusHost(player, ally));
               }

               CloverAimServer.update(player, null, Vec3.ZERO);
               return null;
            });
         }
      });
      if (prepareTicks > 0) {
         s.waitForTicks(
            tag + "_precursor",
            GAME,
            0.0F,
            prepareTicks + 160,
            Math.max(45.0F, prepareTicks / 4.0F),
            mc -> skipFlag != null && skipFlag[0] || mc.level != null && mc.level.getGameTime() >= readyAt[0]
         );
      }

      s.action(
         tag + "_trigger",
         GAME,
         0.1F,
         (mc, x) -> {
            if (skipFlag == null || !skipFlag[0]) {
               for (SkillTreeScenario.StagedActor staged : stagedActors) {
                  staged.resetClientPose(mc);
               }

               if ("lotus".equals(this.book)) {
                  CloverActiveCasts.clear();
               }

               try {
                  int customTicks = HageQa.onServer(
                     mc,
                     player -> {
                        player.level().getServer().tickRateManager().setFrozen(false);
                        CloverAimServer.update(player, null, Vec3.ZERO);
                        LivingEntity target = living(player.level(), this.targetEntityId);
                        LivingEntity ally = living(player.level(), this.allyEntityId);

                        try {
                           int custom = driver.trigger(mc, player, target, ally, node, taken);
                           if (custom > 0) {
                              moments.start(player.level().getGameTime(), custom);
                              this.activePhase = new SkillTreeScenario.ArmedPhase(
                                 player.getUUID(), node, taken, driver, moments.start, moments.start + moments.ticks.getFirst().intValue()
                              );
                           }

                           return custom;
                        } catch (Exception var10x) {
                           throw new RuntimeException(var10x);
                        }
                     }
                  );
                  if (customTicks > 0) {
                     waitTicks[0] = customTicks;
                  } else {
                     waitTicks[0] = this.defaultTrigger(mc, node, taken);
                     int wt = Math.max(1, waitTicks[0]);
                     HageQa.onServer(
                        mc,
                        player -> {
                           moments.start(player.level().getGameTime(), wt);
                           this.activePhase = new SkillTreeScenario.ArmedPhase(
                              player.getUUID(), node, taken, driver, moments.start, moments.start + moments.ticks.getFirst().intValue()
                           );
                           return null;
                        }
                     );
                  }

                  this.capturedTickByNode.put(node.id(), waitTicks[0]);
                  x.log(tag + " waitTicks=" + waitTicks[0] + " reviewMoments=" + reviewMoments(this.book, node.id()));
               } catch (Exception var14x) {
                  this.activePhase = null;
                  if (failFlag != null) {
                     failFlag[0] = true;
                  }

                  throw var14x;
               }
            }
         }
      );
      int maxTicks = Math.max(360, driver.maxWaitTicks(node, taken));
      float maxWallSeconds = Math.max(45.0F, maxTicks / 4.0F);

      for (int i = 0; i < moments.count; i++) {
         int momentIndex = i;
         String stageTag = moments.count == 1 ? tag : tag + "_moment" + (i + 1);
         if (i > 0) {
            s.action(
               stageTag + "_resume",
               GAME,
               0.0F,
               (mc, x) -> {
                  CloverMoveVfxRenderer.qaExactTick(false);
                  if (skipFlag == null || !skipFlag[0]) {
                     if (!keyMomentReached[0]) {
                        throw new IllegalStateException("Previous cast moment was missed");
                     } else {
                        keyMomentReached[0] = false;
                        mc.setCameraEntity(mc.player);
                        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                        CloverTaskCamera.setQaAllowFirstPerson(false);
                        CloverShoulderCamera.setQaDisableShoulder(true);
                        HageQa.onServer(
                           mc,
                           player -> {
                              long previous = moments.ticks.get(momentIndex - 1).intValue();
                              if (player.level().getGameTime() != moments.start + previous) {
                                 throw new IllegalStateException("The cast advanced while its screenshots were taken");
                              } else {
                                 SkillTreeScenario.ArmedPhase next = new SkillTreeScenario.ArmedPhase(
                                    player.getUUID(), node, taken, driver, moments.start, moments.start + moments.ticks.get(momentIndex).intValue()
                                 );
                                 next.lastTicked = previous;
                                 this.activePhase = next;
                                 player.level().getServer().tickRateManager().setFrozen(false);
                                 return null;
                              }
                           }
                        );
                     }
                  }
               }
            );
         }

         s.waitForTicks(stageTag + "_key_moment", GAME, 0.0F, maxTicks, maxWallSeconds, mc -> {
            if (skipFlag != null && skipFlag[0]) {
               return true;
            } else {
               SkillTreeScenario.ArmedPhase phase = this.activePhase;
               if (phase == null) {
                  return true;
               } else if (phase.error != null) {
                  RuntimeException err = phase.error;
                  this.activePhase = null;
                  if (failFlag != null) {
                     failFlag[0] = true;
                  }

                  throw err;
               } else if (phase.frozen) {
                  frozenTick[0] = phase.frozenServerTick;
                  keyMomentReached[0] = true;
                  return true;
               } else {
                  return false;
               }
            }
         });
         s.action(stageTag + "_freeze", GAME, 0.0F, (mc, x) -> {
            this.activePhase = null;
            if (skipFlag == null || !skipFlag[0]) {
               if (!keyMomentReached[0]) {
                  if (failFlag != null) {
                     failFlag[0] = true;
                  }

                  if (taken && skipFlag != null) {
                     skipFlag[0] = true;
                  }

                  x.log(stageTag + " did not reach its scheduled capture");
               } else {
                  HageQa.onServer(mc, p -> {
                     LivingEntity target = living(p.level(), this.targetEntityId);
                     LivingEntity ally = living(p.level(), this.allyEntityId);
                     if (momentIndex + 1 == moments.count) {
                        driver.onFreeze(mc, p, target, ally, node, taken);
                     }

                     long serverNow = p.level().getGameTime();
                     if (moments.count > 1 && serverNow - moments.start != moments.ticks.get(momentIndex).intValue()) {
                        throw new IllegalStateException("Expected cast tick " + moments.ticks.get(momentIndex) + ", froze at " + (serverNow - moments.start));
                     } else {
                        frozenTick[0] = serverNow;
                        p.connection.send(new ClientboundSetTimePacket(serverNow, Map.of()));
                        this.holdPlayer(p);
                        p.level().getServer().tickRateManager().setFrozen(true);
                        return null;
                     }
                  });
               }
            }
         });
         int[] syncTicks = new int[]{0};
         s.waitFor(stageTag + "_client_sync", GAME, 0.0F, 2.0F, mc -> {
            if (skipFlag != null && skipFlag[0]) {
               return true;
            } else {
               CloverMoveVfxRenderer.qaExactTick(true);
               if (mc.level != null && frozenTick[0] >= 0L && mc.level.getGameTime() != frozenTick[0]) {
                  mc.level.setTimeFromServer(frozenTick[0]);
               }

               return ++syncTicks[0] >= 3;
            }
         });
         s.action(stageTag + "_gui_hide", GAME, 0.0F, (mc, x) -> {
            if (skipFlag == null || !skipFlag[0]) {
               if (mc.level != null && frozenTick[0] >= 0L && mc.level.getGameTime() != frozenTick[0]) {
                  mc.level.setTimeFromServer(frozenTick[0]);
               }

               if ("lotus".equals(this.book) && "sleeve_catch".equals(node.id()) && mc.player != null) {
                  CloverActiveCasts.Cast cast = CloverActiveCasts.get(mc.player.getId());
                  if (CloverActiveCasts.count() != 1 || cast == null || !"lotus_smoke_binding_cross_prison".equals(cast.move().id())) {
                     throw new IllegalStateException("Sleeve Catch must capture only the current Cross wind-up");
                  }
               }

               boolean keepMeter = isMeterSkill(this.book, node, driver);
               this.meterHudByNode.put(node.id(), keepMeter);
               this.captureKeepMeterHud = keepMeter;
               EnemyBars.setQaMarksOnly(true);
               this.captureSuppressGui = true;
            }
         });

         for (String cam : this.captureCameras(node)) {
            String shotName = "skill_tree_" + stageTag + "_" + cam;
            int[] settle = new int[]{0};
            s.action(shotName + "_cam", GAME, 0.0F, (mc, x) -> {
               if (skipFlag == null || !skipFlag[0]) {
                  boolean casterBars = driver.showEnemyBars(node) && ("shoulder".equals(cam) || "first_person".equals(cam));
                  EnemyBars.setQaMarksOnly(!casterBars);
                  this.applyCamera(mc, cam, casterBars, node.id());
               }
            });
            s.waitFor(shotName + "_settle", GAME, 0.0F, 4.0F, mc -> skipFlag != null && skipFlag[0] || ++settle[0] >= 4);
            s.action(shotName + "_grab", GAME, 0.0F, (mc, x) -> {
               if (skipFlag == null || !skipFlag[0]) {
                  driver.onCaptureFrame(mc, node, taken);
                  int camTotal = CloverMoveVfxRenderer.lastQuads();
                  int camSkill = CloverMoveVfxRenderer.lastSkillQuads(node.id());
                  phaseMaxTotalQuads[0] = Math.max(phaseMaxTotalQuads[0], camTotal);
                  phaseMaxSkillQuads[0] = Math.max(phaseMaxSkillQuads[0], camSkill);
                  phaseSkillByCam.merge(cam, camSkill, Math::max);
                  int tick = moments.ticks.get(momentIndex);
                  moments.draws.computeIfAbsent(tick, k -> new LinkedHashMap<>()).put(cam, new SkillTreeScenario.DrawCounts(camTotal, camSkill));
                  this.written.set(0);
                  String fileName = "skill_tree_" + tag + "_" + moments.cameraFile(tick, cam) + ".png";
                  Screenshot.grab(x.output().toFile(), fileName, mc.gameRenderer.mainRenderTarget(), 1, msg -> this.written.incrementAndGet());
               }
            });
            s.waitFor(shotName + "_saved", GAME, 0.0F, 30.0F, mc -> skipFlag != null && skipFlag[0] || this.written.get() > 0);
         }
      }

      s.action(tag + "_thaw", GAME, 0.0F, (mc, x) -> {
         CloverMoveVfxRenderer.qaExactTick(false);
         this.activePhase = null;
         EnemyBars.setQaMarksOnly(false);
         this.captureSuppressGui = false;
         this.captureKeepMeterHud = false;
         setHudHidden(mc, false);
         freezeDamageTilt(mc, false);
         if (moments.count > 1) {
            (taken ? this.takenMoments : this.untakenMoments).put(node.id(), moments);
         }

         if (taken) {
            this.takenQuadsByNode.put(node.id(), phaseMaxTotalQuads[0]);
            this.takenSkillQuadsByNode.put(node.id(), phaseMaxSkillQuads[0]);
            this.takenSkillByCamByNode.put(node.id(), new LinkedHashMap<>(phaseSkillByCam));
         } else {
            this.untakenQuadsByNode.put(node.id(), phaseMaxTotalQuads[0]);
            this.untakenSkillQuadsByNode.put(node.id(), phaseMaxSkillQuads[0]);
            this.untakenSkillByCamByNode.put(node.id(), new LinkedHashMap<>(phaseSkillByCam));
         }

         if (skipFlag == null || !skipFlag[0] || keyMomentReached[0]) {
            CloverTaskCamera.setQaAllowFirstPerson(false);
            CloverShoulderCamera.setQaDisableShoulder(false);
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            HageQa.onServer(mc, p -> {
               p.level().getServer().tickRateManager().setFrozen(false);
               CloverCastService.cancel(p);
               return null;
            });
         }
      });
   }

   private int defaultTrigger(Minecraft mc, SkillTreeDef.Node node, boolean taken) throws Exception {
      int reviewed = primaryReviewMoment(this.book, node.id());
      String activeMove = node.activeMoveId(this.book);
      if (activeMove != null && taken) {
         String reqMode = SkillSlotRules.requiresMode(activeMove);
         if (reqMode != null) {
            HageQa.onServer(mc, p -> {
               if (!CloverModeService.in(p, reqMode)) {
                  CloverModeService.keyToggle(p);
               }

               return null;
            });
         }

         HageQa.onServer(mc, p -> CloverSkills.tryCastSkillMove(p, activeMove));
         return reviewed > 0 ? reviewed : captureTickForMove(activeMove);
      } else {
         String moveId = this.resolveNodeMove(node);
         if (moveId != null) {
            CloverGrimoires.Book def = CloverGrimoires.book(this.book);
            if (def != null && moveId.equals(def.mode())) {
               HageQa.onServer(mc, p -> {
                  if (!CloverModeService.in(p, moveId)) {
                     CloverModeService.keyToggle(p);
                  }

                  return null;
               });
               return reviewed > 0 ? reviewed : 14;
            }

            if (def != null && def.page(moveId) != null) {
               HageQa.castPage(mc, moveId);
               return reviewed > 0 ? reviewed : captureTickForMove(moveId);
            }
         }

         CloverGrimoires.Book defx = CloverGrimoires.book(this.book);
         if (defx != null && !defx.moves().isEmpty()) {
            String first = defx.moves().getFirst().id();
            HageQa.castPage(mc, first);
            return reviewed > 0 ? reviewed : captureTickForMove(first);
         } else {
            HageQa.onServer(mc, p -> CloverMeleeCombo.press(p, p.getYRot()));
            return reviewed > 0 ? reviewed : 6;
         }
      }
   }

   @Nullable
   private String resolveNodeMove(SkillTreeDef.Node node) {
      CloverGrimoires.Book def = CloverGrimoires.book(this.book);
      if (def == null) {
         return null;
      } else {
         if (node.modifies() != null && !node.modifies().isEmpty()) {
            String mod = node.modifies();
            if (def.page(mod) != null || mod.equals(def.mode())) {
               return mod;
            }

            String prefixed = this.book + "_" + mod;
            if (def.page(prefixed) != null || prefixed.equals(def.mode())) {
               return prefixed;
            }
         }

         for (String p : node.pages()) {
            if (def.page(p) != null || p.equals(def.mode())) {
               return p;
            }
         }

         return null;
      }
   }

   private static int captureTickForMove(String moveId) {
      CloverGrimoires.Move m = CloverGrimoires.move(moveId);
      if (m != null) {
         int beat = m.impactTick() > 0 ? m.impactTick() : m.releaseTick();
         return Math.clamp((long)beat, 4, 30);
      } else {
         return 10;
      }
   }

   static void runSkillCommand(Minecraft mc, String baseCommand) throws Exception {
      HageQa.onServer(mc, player -> {
         MinecraftServer server = player.level().getServer();
         String full = baseCommand + " " + player.getScoreboardName();
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), full);
         return null;
      });
   }

   @Nullable
   private String learnNode(Minecraft mc, SkillTreeDef.Tree tree, String nodeId) throws Exception {
      return HageQa.onServer(
         mc,
         player -> {
            MinecraftServer server = player.level().getServer();
            String full = "clover skill learn " + nodeId + " " + player.getScoreboardName();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), full);
            if (CloverSkills.of(player).active(nodeId)) {
               return null;
            } else if (!CloverSkills.enabled()) {
               return "grimoireSkillTrees disabled";
            } else {
               String equipped = CloverSkills.equippedBookId(player);
               if (!this.book.equals(equipped)) {
                  return "equipped book '" + equipped + "' != '" + this.book + "'";
               } else {
                  SkillSave save = CloverSkills.saveOf(player);
                  SkillTreeRules.BuildContext ctx = CloverSkills.contextOf(player, this.book, save.bankedPoints());
                  SkillTreeRules.BuildState state = SkillTreeRules.sanitize(tree, save.nodesOf(this.book), ctx);
                  SkillTreeRules.CheckResult check = SkillTreeRules.canAllocate(tree, state, nodeId);
                  String reason = !check.ok() && check.reason() != null ? check.reason() : "node not active after /clover skill learn";
                  return reason
                     + " [level="
                     + ctx.level()
                     + ", pointsLeft="
                     + SkillTreeRules.pointsLeft(state)
                     + ", milestones="
                     + ctx.milestones()
                     + ", openPages="
                     + ctx.pages().size()
                     + "]";
               }
            }
         }
      );
   }

   private static void freezeDamageTilt(Minecraft mc, boolean frozen) {
      OptionInstance<Double> option = mc.options.damageTiltStrength();
      if (frozen && savedDamageTilt == null) {
         savedDamageTilt = (Double)option.get();
         option.set(0.0);
      } else if (!frozen && savedDamageTilt != null) {
         option.set(savedDamageTilt);
         savedDamageTilt = null;
      }
   }

   private static void setHudHidden(Minecraft mc, boolean hidden) {
      if (mc.gui != null && mc.gui.hud != null && mc.gui.hud.isHidden() != hidden) {
         mc.gui.hud.toggle();
      }
   }

   private List<String> captureCameras(SkillTreeDef.Node node) {
      return this.cameras;
   }

   private void applyCamera(Minecraft mc, String cam, boolean casterBars, String nodeId) {
      this.captureCamera = cam;
      if (mc.level != null && mc.player != null) {
         setHudHidden(mc, this.captureSuppressGui && !this.captureKeepMeterHud && !casterBars && !"first_person".equals(cam));
         freezeDamageTilt(mc, true);
         switch (cam) {
            case "shoulder":
               CloverTaskCamera.setQaAllowFirstPerson(false);
               CloverShoulderCamera.setQaDisableShoulder(false);
               mc.setCameraEntity(mc.player);
               mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
               break;
            case "first_person":
               CloverTaskCamera.setQaAllowFirstPerson(true);
               CloverShoulderCamera.setQaDisableShoulder(false);
               mc.setCameraEntity(mc.player);
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               break;
            case "f5":
               CloverTaskCamera.setQaAllowFirstPerson(false);
               CloverShoulderCamera.setQaDisableShoulder(true);
               mc.setCameraEntity(mc.player);
               mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
               break;
            case "side":
               if (this.sideCamera == null || this.sideCamera.level() != mc.level) {
                  this.sideCamera = new ArmorStand(mc.level, this.anchorX, this.anchorY, this.anchorZ);
                  this.sideCamera.setId(-10001);
               }

               Vec3 mid = new Vec3(this.anchorX, this.anchorY + 1.45, this.anchorZ + 3.2);
               if ("luck".equals(this.book) && "dancing_heel".equals(nodeId)) {
                  Entity foe = mc.level.getEntity(this.targetEntityId);
                  if (foe != null) {
                     mid = mc.player.position().lerp(foe.position(), 0.5).add(0.0, 1.45, 0.0);
                  }
               }

               this.sideCamera.snapTo(mid.x - 7.5, mid.y - this.sideCamera.getEyeHeight(), mid.z, -90.0F, 6.0F);
               this.sideCamera.setYHeadRot(-90.0F);
               CloverTaskCamera.setQaAllowFirstPerson(true);
               CloverShoulderCamera.setQaDisableShoulder(true);
               mc.setCameraEntity(this.sideCamera);
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               break;
            case "target_shoulder":
               Entity defender = mc.level.getEntity(this.targetEntityId);
               if (defender == null) {
                  throw new IllegalStateException("Missing defender for shoulder capture");
               }

               CloverTaskCamera.setQaAllowFirstPerson(false);
               CloverShoulderCamera.setQaDisableShoulder(true);
               CloverShoulderCamera.setQaDefender(defender);
               mc.setCameraEntity(defender);
               mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
               break;
            case "target_eyes":
               Entity target = mc.level.getEntity(this.targetEntityId);
               CloverTaskCamera.setQaAllowFirstPerson(true);
               CloverShoulderCamera.setQaDisableShoulder(true);
               if (target != null) {
                  mc.setCameraEntity(target);
                  mc.options.setCameraType(CameraType.FIRST_PERSON);
               } else {
                  mc.setCameraEntity(mc.player);
                  mc.options.setCameraType(CameraType.FIRST_PERSON);
               }
               break;
            case "ally_eyes":
               Entity ally = mc.level.getEntity(this.allyEntityId);
               CloverTaskCamera.setQaAllowFirstPerson(true);
               CloverShoulderCamera.setQaDisableShoulder(true);
               if (ally != null) {
                  mc.setCameraEntity(ally);
                  mc.options.setCameraType(CameraType.FIRST_PERSON);
               } else {
                  mc.setCameraEntity(mc.player);
                  mc.options.setCameraType(CameraType.FIRST_PERSON);
               }
               break;
            default:
               CloverTaskCamera.setQaAllowFirstPerson(false);
               CloverShoulderCamera.setQaDisableShoulder(false);
               mc.setCameraEntity(mc.player);
               mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      }
   }

   private void spawnActors(ServerLevel level) {
      Husk target = (Husk)EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
      if (target != null) {
         target.setNoAi(true);
         target.setInvulnerable(false);
         target.setPersistenceRequired();
         target.snapTo(this.anchorX, this.anchorY, this.anchorZ + 5.0, 180.0F, 0.0F);
         target.setYHeadRot(180.0F);
         target.setYBodyRot(180.0F);
         level.addFreshEntity(target);
         this.targetEntityId = target.getId();
      }

      if (ALLY_BOOKS.contains(this.book)) {
         Villager ally = (Villager)EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
         if (ally != null) {
            ally.setNoAi(true);
            ally.setPersistenceRequired();
            ally.snapTo(this.anchorX + 2.6, this.anchorY, this.anchorZ + 2.5, 90.0F, 0.0F);
            ally.setYHeadRot(90.0F);
            ally.setYBodyRot(90.0F);
            level.addFreshEntity(ally);
            this.allyEntityId = ally.getId();
         }
      }
   }

   private static SkillTreeScenario.StagedActor stageStatusHost(ServerPlayer viewer, LivingEntity actor) {
      PacketDistributor.sendToPlayer(viewer, new EnemyBarPayload(actor.getId(), "", 1, 0, 0.0F, 0.0F, 0, 0, 0.0F), new CustomPacketPayload[0]);
      return new SkillTreeScenario.StagedActor(actor.getId(), actor.position(), actor.getYRot(), actor.getXRot());
   }

   private void resetActors(ServerPlayer player) {
      ServerLevel level = player.level();
      CloverCastService.cancel(player);
      CloverAimServer.update(player, null, Vec3.ZERO);
      clearUnlockAndChest(player);
      player.teleportTo(level, this.anchorX, this.anchorY, this.anchorZ, Set.of(), 0.0F, 0.0F, true);
      player.setOnGround(true);
      player.setDeltaMovement(Vec3.ZERO);
      player.setYBodyRot(0.0F);
      player.setYHeadRot(0.0F);
      player.setHealth(player.getMaxHealth());
      this.discardArenaStrays(level, player);
      LivingEntity target = living(level, this.targetEntityId);
      if (target == null || !target.isAlive()) {
         this.spawnActors(level);
         target = living(level, this.targetEntityId);
      }

      if (target != null) {
         target.snapTo(this.anchorX, this.anchorY, this.anchorZ + 5.0, 180.0F, 0.0F);
         target.setYHeadRot(180.0F);
         target.setYBodyRot(180.0F);
         target.setHealth(target.getMaxHealth());
      }

      LivingEntity ally = living(level, this.allyEntityId);
      if (ally != null) {
         ally.snapTo(this.anchorX + 2.6, this.anchorY, this.anchorZ + 2.5, 90.0F, 0.0F);
         ally.setYHeadRot(90.0F);
         ally.setYBodyRot(90.0F);
         ally.setHealth(ally.getMaxHealth());
         ServerScoreboard sb = level.getScoreboard();
         PlayerTeam team = sb.getPlayerTeam("cloverQaAlly");
         if (team == null) {
            team = sb.addPlayerTeam("cloverQaAlly");
         }

         team.setNameTagVisibility(Visibility.NEVER);
         sb.addPlayerToTeam(player.getScoreboardName(), team);
         sb.addPlayerToTeam(ally.getScoreboardName(), team);
      } else {
         hidePlayerNameTag(level, player);
      }
   }

   private static void hidePlayerNameTag(ServerLevel level, ServerPlayer player) {
      ServerScoreboard sb = level.getScoreboard();
      PlayerTeam team = sb.getPlayerTeam("cloverQaAlly");
      if (team == null) {
         team = sb.addPlayerTeam("cloverQaAlly");
      }

      team.setNameTagVisibility(Visibility.NEVER);
      sb.addPlayerToTeam(player.getScoreboardName(), team);
   }

   @Nullable
   private static LivingEntity living(ServerLevel level, int id) {
      if (id < 0) {
         return null;
      } else {
         return level.getEntity(id) instanceof LivingEntity l ? l : null;
      }
   }

   public static List<String> prereqChain(SkillTreeDef.Tree tree, String nodeId) {
      List<String> order = new ArrayList<>();
      Set<String> visited = new LinkedHashSet<>();
      collectPrereqs(tree, nodeId, visited, order);
      order.remove(nodeId);
      return order;
   }

   private static void collectPrereqs(SkillTreeDef.Tree tree, String id, Set<String> visited, List<String> order) {
      if (visited.add(id)) {
         SkillTreeDef.Node n = tree.node(id);
         if (n != null) {
            for (String req : n.requires()) {
               collectPrereqs(tree, req, visited, order);
            }

            order.add(id);
         }
      }
   }

   private void buildPairsAndCopyLabStills(ClientAudit.Script x, SkillTreeDef.Node node, boolean passed, String detail, boolean allowPairs) {
      Path shotsDir = x.output().resolve("screenshots");
      String folder = resolveDriver(this.book).captureFolder(node);
      Path nodeDir = x.output().resolve("skill_tree").resolve(this.book).resolve(folder);
      List<String> pairs = new ArrayList<>();

      try {
         Files.createDirectories(nodeDir);
         SkillTreeScenario.CaptureMoments takenPlan = this.takenMoments.get(node.id());
         SkillTreeScenario.CaptureMoments untakenPlan = this.untakenMoments.get(node.id());

         for (int tick : takenPlan == null ? List.of(-1) : takenPlan.ticks) {
            for (String cam : this.captureCameras(node)) {
               String file = takenPlan == null ? cam : takenPlan.cameraFile(tick, cam);
               Path pair = nodeDir.resolve(file + "_pair.png");
               if (allowPairs
                  && (
                     takenPlan == null
                        || untakenPlan != null
                           && takenPlan.draws.getOrDefault(tick, Map.of()).containsKey(cam)
                           && untakenPlan.draws.getOrDefault(tick, Map.of()).containsKey(cam)
                  )) {
                  String prefix = "skill_tree_" + this.book + "_" + node.id() + "_";
                  Path untaken = shotsDir.resolve(prefix + "untaken_" + file + ".png");
                  Path taken = shotsDir.resolve(prefix + "taken_" + file + ".png");
                  if (Files.isRegularFile(untaken) && Files.isRegularFile(taken)) {
                     writeSideBySide(untaken, taken, pair);
                     pairs.add(folder + "/" + pair.getFileName());
                  }
               } else {
                  Files.deleteIfExists(pair);
               }
            }
         }

         Path labRoot = findLabPostersDir();
         String labBeforeRel = "";
         String labAfterRel = "";
         if (labRoot != null) {
            Path bookPosters = labRoot.resolve(this.book);
            Path before = bookPosters.resolve(node.id() + "-0-before.webp");
            Path after = bookPosters.resolve(node.id() + "-0-after.webp");
            Path poster = bookPosters.resolve(node.id() + ".webp");
            if (Files.isRegularFile(before)) {
               Files.copy(before, nodeDir.resolve("lab_before.webp"), StandardCopyOption.REPLACE_EXISTING);
               labBeforeRel = folder + "/lab_before.webp";
            }

            if (Files.isRegularFile(after)) {
               Files.copy(after, nodeDir.resolve("lab_after.webp"), StandardCopyOption.REPLACE_EXISTING);
               labAfterRel = folder + "/lab_after.webp";
            } else if (Files.isRegularFile(poster)) {
               Files.copy(poster, nodeDir.resolve("lab_after.webp"), StandardCopyOption.REPLACE_EXISTING);
               labAfterRel = folder + "/lab_after.webp";
            }

            for (int v = 1; v <= 3; v++) {
               Path vb = bookPosters.resolve(node.id() + "-" + v + "-before.webp");
               Path va = bookPosters.resolve(node.id() + "-" + v + "-after.webp");
               if (Files.isRegularFile(vb)) {
                  Files.copy(vb, nodeDir.resolve("lab_before_" + v + ".webp"), StandardCopyOption.REPLACE_EXISTING);
               }

               if (Files.isRegularFile(va)) {
                  Files.copy(va, nodeDir.resolve("lab_after_" + v + ".webp"), StandardCopyOption.REPLACE_EXISTING);
               }
            }
         }

         this.capturedPairs.put(node.id(), pairs);
         Map<String, Object> row = new LinkedHashMap<>();
         row.put("passed", passed);
         row.put("status", passed ? "passed" : "failed");
         row.put("cameras", this.captureCameras(node));
         row.put("pairs", pairs);
         row.put("folder", folder);
         row.put("labBefore", labBeforeRel);
         row.put("labAfter", labAfterRel);
         row.put("reviewMoments", reviewMoments(this.book, node.id()));
         row.put("capturedTick", this.capturedTickByNode.getOrDefault(node.id(), -1));
         int captured = this.capturedTickByNode.getOrDefault(node.id(), -1);
         List<Integer> reviewed = reviewMoments(this.book, node.id());
         if (captured >= 0 && !reviewed.isEmpty()) {
            int nearest = nearestMoment(captured, reviewed);
            row.put("nearestReviewMoment", nearest);
            if (Math.abs(captured - nearest) > 3) {
               row.put(
                  "captureMomentOff",
                  "captured t" + captured + ", nearest reviewed t" + nearest + " (" + (captured > nearest ? "+" : "") + (captured - nearest) + " ticks)"
               );
            }
         }

         if (takenPlan != null) {
            row.put("untakenDrawsByTickAndCamera", untakenPlan == null ? Map.of() : untakenPlan.draws);
            row.put("takenDrawsByTickAndCamera", takenPlan.draws);
         }

         row.put("meterHud", this.meterHudByNode.getOrDefault(node.id(), false));
         row.put("hasVisualLayers", this.hasVisualLayersByNode.getOrDefault(node.id(), false));
         row.put("untakenSkillQuads", this.untakenSkillQuadsByNode.getOrDefault(node.id(), 0));
         row.put("takenSkillQuads", this.takenSkillQuadsByNode.getOrDefault(node.id(), 0));
         row.put("untakenSkillQuadsByCamera", this.untakenSkillByCamByNode.getOrDefault(node.id(), Map.of()));
         row.put("takenSkillQuadsByCamera", this.takenSkillByCamByNode.getOrDefault(node.id(), Map.of()));
         row.put("untakenQuads", this.untakenQuadsByNode.getOrDefault(node.id(), 0));
         row.put("takenQuads", this.takenQuadsByNode.getOrDefault(node.id(), 0));
         row.put("detail", detail);
         this.nodeReports.put(node.id(), row);
         Map<String, Object> check = new LinkedHashMap<>();
         check.put("node", node.id());
         check.put("name", this.book + ":" + node.id());
         check.put("passed", passed);
         check.put("status", passed ? "passed" : "failed");
         check.put("detail", detail);
         this.checkEntries.add(check);
      } catch (IOException var23) {
         x.fail("skill_tree pair build failed for " + node.id() + ": " + var23);
      }
   }

   private static void writeSideBySide(Path leftFile, Path rightFile, Path outFile) throws IOException {
      BufferedImage left = ImageIO.read(leftFile.toFile());
      BufferedImage right = ImageIO.read(rightFile.toFile());
      if (left != null && right != null) {
         int gap = 4;
         int w = left.getWidth() + gap + right.getWidth();
         int h = Math.max(left.getHeight(), right.getHeight());
         BufferedImage combined = new BufferedImage(w, h, 1);
         Graphics2D g = combined.createGraphics();
         g.setColor(new Color(22, 24, 30));
         g.fillRect(0, 0, w, h);
         g.drawImage(left, 0, 0, null);
         g.drawImage(right, left.getWidth() + gap, 0, null);
         g.dispose();
         ImageIO.write(combined, "png", outFile.toFile());
      }
   }

   @Nullable
   private static Path findProjectRoot() {
      String prop = System.getProperty("blockclover.projectDir", "");
      List<Path> roots = new ArrayList<>();
      if (!prop.isEmpty()) {
         roots.add(Path.of(prop));
      }

      Path cwd = Path.of("").toAbsolutePath();
      roots.add(cwd);
      if (cwd.getParent() != null) {
         roots.add(cwd.getParent());
      }

      if (cwd.getParent() != null && cwd.getParent().getParent() != null) {
         roots.add(cwd.getParent().getParent());
      }

      for (Path r : roots) {
         if (Files.isDirectory(r.resolve("tools/labs/moves/skill-visuals"))) {
            return r;
         }
      }

      return null;
   }

   @Nullable
   private static Path findLabPostersDir() {
      Path root = findProjectRoot();
      if (root == null) {
         return null;
      } else {
         Path p = root.resolve("tools/labs/moves/skill-visuals/posters");
         return Files.isDirectory(p) ? p : null;
      }
   }

   private static Map<String, Map<String, List<Integer>>> loadReviewMoments() {
      Map<String, Map<String, List<Integer>>> cached = cachedReviewMoments;
      if (cached != null) {
         return cached;
      } else {
         Map<String, Map<String, List<Integer>>> parsed = new LinkedHashMap<>();
         Path root = findProjectRoot();
         if (root != null) {
            Path file = root.resolve("tools/labs/moves/skill-visuals/review-moments.json");
            if (Files.isRegularFile(file)) {
               try {
                  JsonObject obj = JsonParser.parseString(Files.readString(file)).getAsJsonObject();

                  for (Entry<String, JsonElement> b : obj.entrySet()) {
                     if (b.getValue().isJsonObject()) {
                        Map<String, List<Integer>> byNode = new LinkedHashMap<>();

                        for (Entry<String, JsonElement> n : b.getValue().getAsJsonObject().entrySet()) {
                           if (n.getValue().isJsonArray()) {
                              List<Integer> ticks = new ArrayList<>();

                              for (JsonElement t : n.getValue().getAsJsonArray()) {
                                 if (t.isJsonPrimitive() && t.getAsJsonPrimitive().isNumber()) {
                                    ticks.add(t.getAsInt());
                                 }
                              }

                              byNode.put(n.getKey(), List.copyOf(ticks));
                           }
                        }

                        parsed.put(b.getKey().toLowerCase(Locale.ROOT), Collections.unmodifiableMap(byNode));
                     }
                  }
               } catch (Exception var13) {
               }
            }
         }

         Map<String, Map<String, List<Integer>>> immutable = Collections.unmodifiableMap(parsed);
         cachedReviewMoments = immutable;
         return immutable;
      }
   }

   private static boolean isMeterSkill(String book, SkillTreeDef.Node node, SkillTreeScenario.BookDriver driver) {
      String key = book.toLowerCase(Locale.ROOT);
      boolean builtin = BUILTIN_METER_NODES.getOrDefault(key, Set.of()).contains(node.id());
      boolean manifest = manifestMeterNodes(key).contains(node.id());
      return driver.keepHudMeter(node, builtin || manifest);
   }

   private static Set<String> manifestMeterNodes(String book) {
      return cachedManifestMeterNodes.computeIfAbsent(book, b -> {
         Path root = findProjectRoot();
         if (root == null) {
            return Set.of();
         } else {
            Path file = root.resolve("tools/labs/moves/skill-visuals/" + b + ".json");
            if (!Files.isRegularFile(file)) {
               return Set.of();
            } else {
               Set<String> out = new LinkedHashSet<>();

               try {
                  JsonObject obj = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                  JsonObject entries = obj.has("entries") && obj.get("entries").isJsonObject() ? obj.getAsJsonObject("entries") : null;
                  if (entries != null) {
                     for (Entry<String, JsonElement> e : entries.entrySet()) {
                        if (e.getValue().isJsonObject()) {
                           JsonObject row = e.getValue().getAsJsonObject();
                           if (row.has("hud") && !row.get("hud").isJsonNull()) {
                              out.add(e.getKey());
                           }
                        }
                     }
                  }
               } catch (Exception var9) {
               }

               return Set.copyOf(out);
            }
         }
      });
   }

   private void registerHooks() {
      if (!this.hooksRegistered) {
         this.hooksRegistered = true;
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Post.class, this.serverTickHook);
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, Pre.class, this.guiLayerHook);
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, DoRender.class, this.nameTagHook);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, net.neoforged.neoforge.event.tick.PlayerTickEvent.Post.class, this.playerHoldHook);
      }
   }

   private void unregisterHooks() {
      if (this.hooksRegistered) {
         this.hooksRegistered = false;
         NeoForge.EVENT_BUS.unregister(this.serverTickHook);
         NeoForge.EVENT_BUS.unregister(this.guiLayerHook);
         NeoForge.EVENT_BUS.unregister(this.nameTagHook);
         NeoForge.EVENT_BUS.unregister(this.playerHoldHook);
         this.hold = null;
      }
   }

   private void onServerTickPost(Post event) {
      SkillTreeScenario.ArmedPhase phase = this.activePhase;
      if (phase != null && !phase.frozen && phase.error == null) {
         ServerPlayer player = event.getServer().getPlayerList().getPlayer(phase.playerId);
         if (player != null) {
            long serverNow = player.level().getGameTime();
            long elapsed = serverNow - phase.triggerTick;
            if (elapsed > phase.lastTicked) {
               phase.lastTicked = elapsed;

               try {
                  LivingEntity target = living(player.level(), this.targetEntityId);
                  LivingEntity ally = living(player.level(), this.allyEntityId);
                  phase.driver.onTick(player, target, ally, phase.node, phase.taken, elapsed);
               } catch (RuntimeException var10) {
                  phase.error = var10;
                  return;
               }
            }

            if (serverNow >= phase.targetTick) {
               phase.frozenServerTick = serverNow;
               phase.frozen = true;
               player.connection.send(new ClientboundSetTimePacket(serverNow, Map.of()));
               this.holdPlayer(player);
               event.getServer().tickRateManager().setFrozen(true);
            }
         }
      }
   }

   private void holdPlayer(ServerPlayer p) {
      this.hold = new SkillTreeScenario.Hold(p.getUUID(), p.position(), p.getYRot(), p.getXRot(), p.getYHeadRot(), p.yBodyRot);
   }

   private void onPlayerTickPost(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
      SkillTreeScenario.Hold h = this.hold;
      Player e = event.getEntity();
      if (h != null && e.getUUID().equals(h.id())) {
         if (!e.level().tickRateManager().isFrozen()) {
            if (!e.level().isClientSide()) {
               this.hold = null;
            }
         } else {
            e.setDeltaMovement(Vec3.ZERO);
            e.setPos(h.pos());
            e.xo = e.xOld = h.pos().x;
            e.yo = e.yOld = h.pos().y;
            e.zo = e.zOld = h.pos().z;
            e.setYRot(h.yRot());
            e.yRotO = h.yRot();
            e.setXRot(h.xRot());
            e.xRotO = h.xRot();
            e.setYHeadRot(h.headYaw());
            e.yHeadRotO = h.headYaw();
            e.yBodyRot = e.yBodyRotO = h.bodyYaw();
         }
      }
   }

   private void onRenderGuiLayerPre(Pre event) {
      if (this.captureSuppressGui) {
         Identifier layer = event.getName();
         if (!LAYER_FLASH.equals(layer)) {
            if (!this.captureKeepMeterHud || !METER_HUD_LAYERS.contains(layer)) {
               if (!"first_person".equals(this.captureCamera) || !VanillaGuiLayers.CAMERA_OVERLAYS.equals(layer)) {
                  event.setCanceled(true);
               }
            }
         }
      }
   }

   private void discardArenaStrays(ServerLevel level, ServerPlayer player) {
      AABB box = player.getBoundingBox().inflate(48.0);

      for (Entity e : level.getEntitiesOfClass(
         Entity.class, box, ent -> !(ent instanceof Player) && ent.getId() != this.targetEntityId && ent.getId() != this.allyEntityId
      )) {
         if (e instanceof LivingEntity || e instanceof RewardChestEntity || e instanceof ItemEntity || e instanceof ExperienceOrb) {
            e.discard();
         }
      }
   }

   private static void clearUnlockAndChest(ServerPlayer player) {
      UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
      if (!marks.pending().isEmpty() || !marks.fresh().isEmpty()) {
         player.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), List.of(), List.of()));
      }

      PagePresentation.clear(player);
      CloverPages.refresh(player);
      player.removeData(CloverAttachments.ROAD_TRINKETS);
      RewardChestEntity standingChest = RewardChests.standing(player);
      if (standingChest != null) {
         standingChest.discard();
      }

      player.level().getEntitiesOfClass(RewardChestEntity.class, player.getBoundingBox().inflate(48.0)).forEach(Entity::discard);
   }

   static int nearestMoment(int captured, List<Integer> moments) {
      int best = moments.getFirst();

      for (int m : moments) {
         if (Math.abs(m - captured) < Math.abs(best - captured)) {
            best = m;
         }
      }

      return best;
   }

   private void writeReportAndHtml(ClientAudit.Script x, SkillTreeDef.Tree tree, List<SkillTreeDef.Node> nodes) {
      List<String> cueOverflows = SkillCuePayload.reportedOverflows();
      boolean allPassed = !this.nodeReports.isEmpty()
         && cueOverflows.isEmpty()
         && this.nodeReports.values().stream().allMatch(m -> Boolean.TRUE.equals(m.get("passed")));
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", allPassed ? "passed" : "failed");
      report.put("cueOverflows", cueOverflows);
      report.put("scenario", "skill_tree");
      report.put("book", this.book);
      report.put("cameras", this.cameras);
      report.put("nodes", this.nodeReports);
      report.put("checks", this.checkEntries);
      Map<String, Object> momentOff = new LinkedHashMap<>();
      this.nodeReports.forEach((id, rowx) -> {
         if (rowx.get("captureMomentOff") != null) {
            momentOff.put(id, rowx.get("captureMomentOff"));
         }
      });
      report.put("captureMomentOff", momentOff);

      try {
         Path reportPath = x.output().resolve("skill_tree_" + this.book + "_report.json");
         Files.createDirectories(reportPath.getParent());
         Files.writeString(reportPath, new GsonBuilder().setPrettyPrinting().create().toJson(report));
         momentOff.forEach((id, why) -> x.log("WARNING capture moment off: " + this.book + ":" + id + " " + why));
         Path htmlDir = x.output().resolve("skill_tree").resolve(this.book);
         Files.createDirectories(htmlDir);
         StringBuilder html = new StringBuilder();
         html.append("<!doctype html><html><head><meta charset='utf-8'><title>Skill Tree QA — ")
            .append(this.book)
            .append("</title><style>")
            .append("body{background:#12141a;color:#e6e8ef;font-family:system-ui,sans-serif;margin:16px}")
            .append("section{border:1px solid #2b3040;border-radius:8px;padding:12px;margin:14px 0;background:#191c25}")
            .append(".row{display:flex;gap:10px;flex-wrap:wrap;align-items:flex-start}")
            .append("figure{margin:0}figcaption{font-size:12px;color:#9aa3b8;margin-top:4px}")
            .append("img{max-height:260px;border:1px solid #30374a;border-radius:4px}")
            .append(".pass{color:#6ee7b7}.fail{color:#f87171}</style></head><body><h1>Skill Tree QA: ")
            .append(this.book)
            .append("</h1>");

         for (SkillTreeDef.Node n : nodes) {
            Map<String, Object> row = this.nodeReports.getOrDefault(n.id(), Collections.emptyMap());
            boolean ok = Boolean.TRUE.equals(row.get("passed"));
            html.append("<section><h2>")
               .append(n.name())
               .append(" (<code>")
               .append(n.id())
               .append("</code>) — <span class='")
               .append(ok ? "pass'>PASS" : "fail'>FAIL")
               .append("</span></h2><p>")
               .append(row.getOrDefault("detail", ""))
               .append(" · <code>skillQuads ")
               .append(row.getOrDefault("untakenSkillQuads", 0))
               .append(" → ")
               .append(row.getOrDefault("takenSkillQuads", 0))
               .append("</code> · <code>tick ")
               .append(row.getOrDefault("capturedTick", -1))
               .append(" (lab ")
               .append(row.getOrDefault("reviewMoments", List.of()))
               .append(")</code>")
               .append(row.get("captureMomentOff") == null ? "" : " · <span class='fail'>capture moment off: " + row.get("captureMomentOff") + "</span>")
               .append("</p><div class='row'>");
            String lb = String.valueOf(row.getOrDefault("labBefore", ""));
            String la = String.valueOf(row.getOrDefault("labAfter", ""));
            if (!lb.isEmpty()) {
               html.append("<figure><img src='").append(lb).append("'><figcaption>Lab before</figcaption></figure>");
            }

            if (!la.isEmpty()) {
               html.append("<figure><img src='").append(la).append("'><figcaption>Lab after</figcaption></figure>");
            }

            for (String p : this.capturedPairs.getOrDefault(n.id(), List.of())) {
               html.append("<figure><img src='").append(p).append("'><figcaption>").append(p).append("</figcaption></figure>");
            }

            html.append("</div></section>");
         }

         html.append("</body></html>");
         Files.writeString(htmlDir.resolve("review.html"), html.toString());
         x.log("wrote skill_tree report: " + reportPath);
      } catch (IOException var19) {
         x.fail("Could not write skill_tree report: " + var19);
      }
   }

   private static final class ArmedPhase {
      final UUID playerId;
      final SkillTreeDef.Node node;
      final boolean taken;
      final SkillTreeScenario.BookDriver driver;
      final long triggerTick;
      final long targetTick;
      long lastTicked = -1L;
      volatile long frozenServerTick = -1L;
      volatile boolean frozen;
      @Nullable
      volatile RuntimeException error;

      ArmedPhase(UUID playerId, SkillTreeDef.Node node, boolean taken, SkillTreeScenario.BookDriver driver, long triggerTick, long targetTick) {
         this.playerId = playerId;
         this.node = node;
         this.taken = taken;
         this.driver = driver;
         this.triggerTick = triggerTick;
         this.targetTick = targetTick;
      }
   }

   public interface BookDriver {
      @Nullable
      default String controlKeystone(SkillTreeDef.Node node) {
         return null;
      }

      default int prepareTicks(SkillTreeDef.Node node, boolean taken) {
         return 0;
      }

      default void prepareNode(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean taken) {
      }

      default int trigger(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean taken) throws Exception {
         return -1;
      }

      default List<Integer> extraCaptureTicks(SkillTreeDef.Node node) {
         return List.of();
      }

      default int maxWaitTicks(SkillTreeDef.Node node, boolean taken) {
         return 240;
      }

      default void onTick(ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean taken, long elapsedTicks) {
      }

      default void onFreeze(Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, boolean taken) {
      }

      default void onCaptureFrame(Minecraft mc, SkillTreeDef.Node node, boolean taken) {
      }

      default SkillTreeScenario.CheckOutcome assertTaken(
         Minecraft mc, ServerPlayer player, LivingEntity target, @Nullable LivingEntity ally, SkillTreeDef.Node node, int untakenQuads, int takenQuads
      ) {
         return SkillTreeScenario.CheckOutcome.pass("default build + VFX check passed");
      }

      default boolean showEnemyBars(SkillTreeDef.Node node) {
         return false;
      }

      default boolean keepHudMeter(SkillTreeDef.Node node, boolean defaultMeter) {
         return defaultMeter;
      }

      default String captureFolder(SkillTreeDef.Node node) {
         return node.id();
      }

      default boolean expectVisualLayers(SkillTreeDef.Node node, boolean defaultHasLayers) {
         return defaultHasLayers;
      }
   }

   private static final class CaptureMoments {
      final List<Integer> ticks;
      final int count;
      long start;
      int primary;
      final Map<Integer, Map<String, SkillTreeScenario.DrawCounts>> draws = new LinkedHashMap<>();

      CaptureMoments(List<Integer> extra) {
         this.ticks = new ArrayList<>(extra);
         this.count = this.ticks.size() + 1;
         if (this.ticks.stream().anyMatch(t -> t <= 0) || new LinkedHashSet<>(this.ticks).size() != this.ticks.size()) {
            throw new IllegalArgumentException("Extra capture ticks must be positive and unique: " + extra);
         }
      }

      void start(long gameTime, int primaryTick) {
         if (this.ticks.contains(primaryTick)) {
            throw new IllegalArgumentException("Repeated primary capture tick " + primaryTick);
         } else {
            this.start = gameTime;
            this.primary = primaryTick;
            this.ticks.add(primaryTick);
            this.ticks.sort(Integer::compareTo);
         }
      }

      boolean complete(List<String> cameras) {
         return this.draws.size() == this.count && this.ticks.stream().allMatch(t -> this.draws.getOrDefault(t, Map.of()).keySet().containsAll(cameras));
      }

      String cameraFile(int tick, String camera) {
         return tick == this.primary ? camera : "t" + tick + "_" + camera;
      }
   }

   public record CheckOutcome(boolean ok, String detail) {
      public static SkillTreeScenario.CheckOutcome pass(String detail) {
         return new SkillTreeScenario.CheckOutcome(true, detail);
      }

      public static SkillTreeScenario.CheckOutcome fail(String detail) {
         return new SkillTreeScenario.CheckOutcome(false, detail);
      }
   }

   private record DrawCounts(int totalQuads, int skillQuads) {
   }

   private record Hold(UUID id, Vec3 pos, float yRot, float xRot, float headYaw, float bodyYaw) {
   }

   private record StagedActor(int id, Vec3 pos, float yaw, float pitch) {
      void resetClientPose(Minecraft mc) {
         if (mc.level != null && mc.level.getEntity(this.id) instanceof LivingEntity actor) {
            actor.getInterpolation().cancel();
            actor.snapTo(this.pos, this.yaw, this.pitch);
            actor.walkAnimation.stop();
         }
      }
   }
}
