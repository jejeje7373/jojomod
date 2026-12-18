package com.blockclover.farming.kitchen;

import com.blockclover.farming.FarmCatalog;
import com.blockclover.network.KitchenCookPayload;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record KitchenView(
   String vessel,
   float water,
   float broth,
   float heat,
   List<KitchenView.Piece> pieces,
   String tool,
   String toolPart,
   float toolPhase,
   String carried,
   String dishware,
   float dishFill,
   String dish,
   String pan,
   float flipPhase,
   String mortar,
   float mortarLevel,
   float mortarTilt
) {
   private static final int SETTLE = 8;
   private static final int FLIP = 12;
   private static final int HEAT = 30;

   @Nullable
   public static KitchenView of(@Nullable KitchenPlan plan, KitchenCookPayload cook, double now) {
      return plan != null && cook.index() >= 0 && cook.index() < plan.steps().size() ? new KitchenView.Table(plan, cook, now).view() : null;
   }

   private static float clamp(double v) {
      return (float)Math.clamp(v, 0.0, 1.0);
   }

   public record Piece(String mesh, String part, float dx, float dy, float dz, float scale, float spin) {
   }

   private static final class Table {
      private final KitchenPlan plan;
      private final KitchenCookPayload cook;
      private final double now;
      private final List<String> ingredients;
      private final List<KitchenView.Piece> pieces = new ArrayList<>();
      private float water;
      private float broth;
      private float toolPhase;
      private float dishFill;
      private float flipPhase;
      private float mortarLevel;
      private float mortarTilt;
      private String tool = "none";
      private String toolPart = "";
      private String carried = "";
      private String dish = "";
      private String pan = "empty";
      private String mortar = "empty";
      private String onBoard = "";

      Table(KitchenPlan plan, KitchenCookPayload cook, double now) {
         this.plan = plan;
         this.cook = cook;
         this.now = now;
         this.ingredients = FarmCatalog.recipes().get(plan.recipe()).ingredients();

         for (int i = 0; i < this.ingredients.size(); i++) {
            this.add(mesh(this.ingredients.get(i)), "ing" + i, 0.0F, 0.0F, 0.0F, 1.0F);
         }
      }

      private static String mesh(String ingredient) {
         return ingredient.equals("wheat") ? "wheat_ears" : "icon_" + ingredient;
      }

      private boolean bread() {
         return this.plan.recipe().equals("hearth_flatbread");
      }

      private boolean tempura() {
         return this.plan.recipe().equals("tato_tempura");
      }

      private void add(String mesh, String part, float dx, float dy, float dz, float scale) {
         this.pieces.add(new KitchenView.Piece(mesh, part, dx, dy, dz, scale, 0.0F));
      }

      private void three(String mesh, String part, float radius, float dy) {
         for (int i = 0; i < 3; i++) {
            double a = i * Math.PI * 2.0 / 3.0 + 0.4;
            this.pieces.add(new KitchenView.Piece(mesh, part, (float)Math.cos(a) * radius, dy, (float)Math.sin(a) * radius, 1.0F, (float)a));
         }
      }

      private void clear(String part) {
         this.pieces.removeIf(p -> p.part().equals(part));
      }

      KitchenView view() {
         for (int i = 0; i < this.cook.index(); i++) {
            this.finish(this.plan.steps().get(i));
         }

         this.running(this.plan.steps().get(this.cook.index()));
         boolean lit = this.plan.heated(this.cook.index());
         float heat = !lit ? 0.0F : (this.plan.heated(this.cook.index() - 1) ? 1.0F : KitchenView.clamp((this.now - this.cook.changed()) / 30.0));
         return new KitchenView(
            this.plan.vessel(),
            this.water,
            this.broth,
            heat,
            List.copyOf(this.pieces),
            this.tool,
            this.toolPart,
            this.toolPhase,
            this.carried,
            this.plan.dishware(),
            this.dishFill,
            this.dish,
            this.pan,
            this.flipPhase,
            this.mortar,
            this.mortarLevel,
            this.mortarTilt
         );
      }

      private void finish(KitchenPlan.KitchenStep s) {
         switch (s.kind()) {
            case TAKE:
               this.take(s.part());
               break;
            case PUT:
               this.put(s.part());
               break;
            case HIT:
               this.hit(s, s.amount());
               break;
            case HOLD:
               this.hold(s, 1.0F);
               this.rest(s);
               break;
            case FLIP:
               this.browned();
               break;
            case WAIT:
               if (this.plan.vessel().equals("pot")) {
                  this.broth = 0.5F;
               }
            case PICK:
         }
      }

      private void running(KitchenPlan.KitchenStep s) {
         switch (s.kind()) {
            case HIT:
               this.hit(s, this.cook.beats());
               this.tool = s.cue().equals("chop") ? "knife" : "none";
               this.toolPart = s.part();
               this.toolPhase = this.cook.beats() == 0 ? 0.0F : KitchenView.clamp((this.now - this.cook.changed()) / 5.0);
               break;
            case HOLD:
               double k = KitchenView.clamp(this.cook.held(this.now) / s.amount());
               this.tool = this.tool(s);
               this.toolPart = s.part();
               this.toolPhase = (float)k;
               this.hold(s, (float)k);
            case FLIP:
            default:
               break;
            case WAIT:
               if (this.plan.vessel().equals("pot")) {
                  this.broth = 0.5F * KitchenView.clamp(1.0 - (this.cook.ready() - this.now) / s.amount());
               }

               if (this.cook.index() > 0
                  && this.plan.steps().get(this.cook.index() - 1).kind() == KitchenPlan.Kind.FLIP
                  && this.now - this.cook.changed() < 12.0) {
                  this.pan = "flipping";
                  this.flipPhase = KitchenView.clamp((this.now - this.cook.changed()) / 12.0);
               }
               break;
            case PICK:
               if (this.plan.vessel().equals("none")) {
                  this.dishFill = 1.0F;
               } else {
                  this.dishFill = KitchenView.clamp((this.now - this.cook.changed()) / 8.0);
               }
         }
      }

      private String tool(KitchenPlan.KitchenStep s) {
         String var2 = s.cue();

         return switch (var2) {
            case "grind" -> "pestle";
            case "pour" -> s.part().equals("serve") ? "none" : "jug";
            default -> "spoon";
         };
      }

      private void take(String part) {
         switch (part) {
            case "jug":
               this.carried = "jug";
               break;
            case "board":
               this.carried = this.bread() ? "dough_round" : (this.tempura() ? "slice_raw" : "carrot_cut_4");
               this.onBoard = "";
               this.clear(part);
               break;
            case "mortar":
               this.carried = this.bread() ? "dough_ball" : (this.tempura() ? "slice_coated" : "mortar");
               if (!this.carried.equals("mortar")) {
                  this.mortar = "empty";
                  this.mortarLevel = 0.0F;
               }

               this.clear(part);
               break;
            case "vessel":
               boolean pot = this.plan.vessel().equals("pot");
               this.carried = pot ? "ladle" : (this.bread() ? "bread_" : "slice_fried_") + (this.cook.late() ? 1 : 0);
               this.clear(part);
               this.pan = "empty";
               if (pot) {
                  this.broth = 1.0F;
               }
               break;
            default:
               this.carried = mesh(this.ingredients.get(part.charAt(3) - '0'));
               this.clear(part);
         }
      }

      private void put(String part) {
         switch (part) {
            case "board":
               this.onBoard = this.carried;
               if (this.pieces.stream().anyMatch(p -> p.part().equals(part))) {
                  this.clear(part);
                  this.add("tato_cut_4", part, -0.14F, 0.0F, -0.08F, 1.0F);
               }

               this.add(this.carried, part, 0.0F, 0.0F, 0.0F, 1.0F);
               break;
            case "mortar":
               if (this.carried.equals("wheat_ears")) {
                  this.mortar = "wheat";
                  this.mortarLevel = 0.6F;
               } else if (this.carried.equals("slice_raw")) {
                  this.three("slice_raw", part, 0.09F, 0.16F);
               } else {
                  long n = this.pieces.stream().filter(p -> p.part().equals(part)).count();
                  double a = n * Math.PI * 2.0 / 3.0;
                  this.add(this.carried, part, (float)Math.cos(a) * 0.09F, 0.16F, (float)Math.sin(a) * 0.09F, 0.8F);
               }
               break;
            case "vessel":
               if (this.carried.equals("slice_coated")) {
                  this.three(this.carried, part, 0.13F, 0.06F);
               } else if (this.carried.equals("carrot_cut_4")) {
                  this.add("tato_cut_4", part, -0.04F, 0.22F, 0.03F, 0.7F);
                  this.add("carrot_cut_4", part, 0.04F, 0.22F, -0.03F, 0.7F);
               } else {
                  this.add(this.carried, part, 0.0F, this.plan.vessel().equals("pot") ? 0.22F : 0.06F, 0.0F, 1.0F);
               }

               if (this.plan.vessel().equals("skillet")) {
                  this.pan = "raw";
               }
               break;
            case "serve":
               this.dish = this.plan.recipe();
               this.dishFill = 1.0F;
         }

         this.carried = "";
      }

      private void hit(KitchenPlan.KitchenStep s, int beats) {
         if (!this.onBoard.isEmpty()) {
            String crop = this.onBoard.startsWith("icon_") ? this.onBoard.substring(5) : "";
            this.pieces.removeIf(p -> p.part().equals(s.part()) && p.mesh().equals(this.onBoard));
            String mesh = crop.isEmpty()
               ? (beats >= s.amount() ? "dough_round" : this.onBoard)
               : (beats == 0 ? this.onBoard : crop + "_cut_" + Math.min(4, beats));
            this.add(mesh, s.part(), 0.0F, 0.0F, 0.0F, crop.isEmpty() && beats < s.amount() ? 1.0F + 0.12F * beats : 1.0F);
         }
      }

      private void hold(KitchenPlan.KitchenStep s, float k) {
         if (s.cue().equals("pour")) {
            if (s.part().equals("vessel")) {
               this.water = k;
            } else if (s.part().equals("serve")) {
               this.dish = this.plan.recipe();
               this.dishFill = k;
               this.mortarTilt = KitchenView.clamp((double)(k * 6.0F)) * KitchenView.clamp((double)((1.0F - k) * 6.0F));
               this.mortarLevel = 0.8F * (1.0F - k);
            } else if (k > 0.0F) {
               this.mortarLevel = Math.max(this.mortarLevel, 0.4F + 0.4F * k);
               if (k >= 0.5F) {
                  this.mortar = this.bread() ? "dough" : (this.tempura() ? "batter" : this.mortar);
               }
            }
         } else {
            String var3 = s.cue();
            switch (var3) {
               case "grind":
                  if (this.mortar.equals("wheat")) {
                     if (k >= 0.6F) {
                        this.mortar = "flour";
                     }

                     this.mortarLevel = 0.6F - 0.2F * k;
                  } else if (k > 0.0F) {
                     this.mortar = "pulp";
                     this.mortarLevel = 0.5F * k;
                     this.pieces
                        .replaceAll(
                           p -> p.part().equals(s.part()) ? new KitchenView.Piece(p.mesh(), p.part(), p.dx(), p.dy(), p.dz(), 0.6F * (1.0F - k), p.spin()) : p
                        );
                     if (k >= 1.0F) {
                        this.clear(s.part());
                     }
                  }
                  break;
               case "coat":
                  if (k >= 0.5F) {
                     this.pieces
                        .replaceAll(
                           p -> p.mesh().equals("slice_raw") ? new KitchenView.Piece("slice_coated", p.part(), p.dx(), p.dy(), p.dz(), p.scale(), p.spin()) : p
                        );
                  }
                  break;
               case "simmer":
                  this.broth = 0.5F + 0.5F * k;
                  break;
               case "water":
                  if (k >= 0.5F) {
                     this.mortar = "juice";
                  }
            }
         }
      }

      private void rest(KitchenPlan.KitchenStep s) {
         if (s.cue().equals("pour")) {
            this.carried = "";
         }

         this.mortarTilt = 0.0F;
         if (s.part().equals("serve")) {
            this.mortar = "empty";
            this.mortarLevel = 0.0F;
         }
      }

      private void browned() {
         this.pan = this.cook.late() ? "dark" : "browned";
         String mesh = (this.bread() ? "bread_" : "slice_fried_") + (this.cook.late() ? 1 : 0);
         this.pieces.replaceAll(p -> p.part().equals("vessel") ? new KitchenView.Piece(mesh, p.part(), p.dx(), p.dy(), p.dz(), p.scale(), p.spin()) : p);
      }
   }
}
