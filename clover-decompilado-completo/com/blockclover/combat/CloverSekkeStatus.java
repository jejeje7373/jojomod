package com.blockclover.combat;

import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.VarInt;
import net.minecraft.network.VarLong;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record CloverSekkeStatus(
   List<CloverSekkeStatus.Venom> venom,
   float ward,
   long wardUntil,
   float castSpeed,
   long cuffUntil,
   int cuffSpan,
   long gloveUntil,
   int gloveSpan,
   List<CloverSekkeStatus.Mark> nickMarks
) {
   public static final CloverSekkeStatus NONE = new CloverSekkeStatus(List.of(), 0.0F, 0L, 1.0F, 0L, 0, 0L, 0, List.of());
   public static final StreamCodec<ByteBuf, CloverSekkeStatus> CODEC = StreamCodec.of((buf, s) -> {
      VarInt.write(buf, s.venom.size());

      for (CloverSekkeStatus.Venom v : s.venom) {
         CloverSekkeStatus.Venom.write(buf, v);
      }

      buf.writeFloat(s.ward);
      VarLong.write(buf, s.wardUntil);
      buf.writeFloat(s.castSpeed);
      VarLong.write(buf, s.cuffUntil);
      VarInt.write(buf, s.cuffSpan);
      VarLong.write(buf, s.gloveUntil);
      VarInt.write(buf, s.gloveSpan);
      writeMarks(buf, s.nickMarks);
   }, buf -> {
      int vn = VarInt.read(buf);
      List<CloverSekkeStatus.Venom> venoms = new ArrayList<>(vn);

      for (int i = 0; i < vn; i++) {
         venoms.add(CloverSekkeStatus.Venom.read(buf));
      }

      float ward = buf.readFloat();
      long wardUntil = VarLong.read(buf);
      float castSpeed = buf.readFloat();
      long cuffUntil = VarLong.read(buf);
      int cuffSpan = VarInt.read(buf);
      long gloveUntil = VarLong.read(buf);
      int gloveSpan = VarInt.read(buf);
      return new CloverSekkeStatus(venoms, ward, wardUntil, castSpeed, cuffUntil, cuffSpan, gloveUntil, gloveSpan, readMarks(buf));
   });

   public CloverSekkeStatus(
      List<CloverSekkeStatus.Venom> venom,
      float ward,
      long wardUntil,
      float castSpeed,
      long cuffUntil,
      int cuffSpan,
      long gloveUntil,
      int gloveSpan,
      List<CloverSekkeStatus.Mark> nickMarks
   ) {
      venom = List.copyOf(venom);
      nickMarks = List.copyOf(nickMarks);
      this.venom = venom;
      this.ward = ward;
      this.wardUntil = wardUntil;
      this.castSpeed = castSpeed;
      this.cuffUntil = cuffUntil;
      this.cuffSpan = cuffSpan;
      this.gloveUntil = gloveUntil;
      this.gloveSpan = gloveSpan;
      this.nickMarks = nickMarks;
   }

   public CloverSekkeStatus(List<CloverSekkeStatus.Venom> venom, float ward, long wardUntil, float castSpeed) {
      this(venom, ward, wardUntil, castSpeed, 0L, 0, 0L, 0, List.of());
   }

   private static void writeMarks(ByteBuf buf, List<CloverSekkeStatus.Mark> marks) {
      VarInt.write(buf, marks.size());

      for (CloverSekkeStatus.Mark m : marks) {
         CloverSekkeStatus.Mark.write(buf, m);
      }
   }

   private static List<CloverSekkeStatus.Mark> readMarks(ByteBuf buf) {
      int n = VarInt.read(buf);
      if (n == 0) {
         return List.of();
      } else {
         List<CloverSekkeStatus.Mark> out = new ArrayList<>(n);

         for (int i = 0; i < n; i++) {
            out.add(CloverSekkeStatus.Mark.read(buf));
         }

         return out;
      }
   }

   public static CloverSekkeStatus of(LivingEntity actor) {
      return actor.hasData(CloverAttachments.SEKKE_STATUS) ? (CloverSekkeStatus)actor.getData(CloverAttachments.SEKKE_STATUS) : NONE;
   }

   public record Mark(int owner, long until, int span) {
      private static void write(ByteBuf buf, CloverSekkeStatus.Mark m) {
         VarInt.write(buf, m.owner);
         VarLong.write(buf, m.until);
         VarInt.write(buf, m.span);
      }

      private static CloverSekkeStatus.Mark read(ByteBuf buf) {
         return new CloverSekkeStatus.Mark(VarInt.read(buf), VarLong.read(buf), VarInt.read(buf));
      }
   }

   public record Venom(int source, int stacks, long until, int span, float perSecond) {
      public Venom(int source, int stacks, long until, float perSecond) {
         this(source, stacks, until, 240, perSecond);
      }

      private static void write(ByteBuf buf, CloverSekkeStatus.Venom v) {
         VarInt.write(buf, v.source);
         VarInt.write(buf, v.stacks);
         VarLong.write(buf, v.until);
         VarInt.write(buf, v.span);
         buf.writeFloat(v.perSecond);
      }

      private static CloverSekkeStatus.Venom read(ByteBuf buf) {
         return new CloverSekkeStatus.Venom(VarInt.read(buf), VarInt.read(buf), VarLong.read(buf), VarInt.read(buf), buf.readFloat());
      }
   }
}
