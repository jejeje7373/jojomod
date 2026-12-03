package net.arna.jcraft.common.util;

import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.kinds.Applicative;
import com.mojang.datafixers.kinds.K1;
import com.mojang.datafixers.util.Function16;
import com.mojang.datafixers.util.Function3;
import com.mojang.datafixers.util.Function4;
import java.util.function.BiFunction;
import java.util.function.Function;

public interface ExtraProducts {
   default <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17> ExtraProducts.P17<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17> group(
      App<F, T1> t1,
      App<F, T2> t2,
      App<F, T3> t3,
      App<F, T4> t4,
      App<F, T5> t5,
      App<F, T6> t6,
      App<F, T7> t7,
      App<F, T8> t8,
      App<F, T9> t9,
      App<F, T10> t10,
      App<F, T11> t11,
      App<F, T12> t12,
      App<F, T13> t13,
      App<F, T14> t14,
      App<F, T15> t15,
      App<F, T16> t16,
      App<F, T17> t17
   ) {
      return new ExtraProducts.P17<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17);
   }

   default <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18> ExtraProducts.P18<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18> group(
      App<F, T1> t1,
      App<F, T2> t2,
      App<F, T3> t3,
      App<F, T4> t4,
      App<F, T5> t5,
      App<F, T6> t6,
      App<F, T7> t7,
      App<F, T8> t8,
      App<F, T9> t9,
      App<F, T10> t10,
      App<F, T11> t11,
      App<F, T12> t12,
      App<F, T13> t13,
      App<F, T14> t14,
      App<F, T15> t15,
      App<F, T16> t16,
      App<F, T17> t17,
      App<F, T18> t18
   ) {
      return new ExtraProducts.P18<>(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17, t18);
   }

   public static final class P17<F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17> {
      private final App<F, T1> t1;
      private final App<F, T2> t2;
      private final App<F, T3> t3;
      private final App<F, T4> t4;
      private final App<F, T5> t5;
      private final App<F, T6> t6;
      private final App<F, T7> t7;
      private final App<F, T8> t8;
      private final App<F, T9> t9;
      private final App<F, T10> t10;
      private final App<F, T11> t11;
      private final App<F, T12> t12;
      private final App<F, T13> t13;
      private final App<F, T14> t14;
      private final App<F, T15> t15;
      private final App<F, T16> t16;
      private final App<F, T17> t17;

      public P17(
         App<F, T1> t1,
         App<F, T2> t2,
         App<F, T3> t3,
         App<F, T4> t4,
         App<F, T5> t5,
         App<F, T6> t6,
         App<F, T7> t7,
         App<F, T8> t8,
         App<F, T9> t9,
         App<F, T10> t10,
         App<F, T11> t11,
         App<F, T12> t12,
         App<F, T13> t13,
         App<F, T14> t14,
         App<F, T15> t15,
         App<F, T16> t16,
         App<F, T17> t17
      ) {
         this.t1 = t1;
         this.t2 = t2;
         this.t3 = t3;
         this.t4 = t4;
         this.t5 = t5;
         this.t6 = t6;
         this.t7 = t7;
         this.t8 = t8;
         this.t9 = t9;
         this.t10 = t10;
         this.t11 = t11;
         this.t12 = t12;
         this.t13 = t13;
         this.t14 = t14;
         this.t15 = t15;
         this.t16 = t16;
         this.t17 = t17;
      }

      public <R> App<F, R> apply(
         Applicative<F, ?> instance, ExtraProducts.P17.Function17<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, R> function
      ) {
         return this.apply(instance, instance.point(function));
      }

      public <R> App<F, R> apply(
         Applicative<F, ?> instance,
         App<F, ExtraProducts.P17.Function17<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, R>> function
      ) {
         return instance.ap(
            instance.ap16(
               instance.map(ExtraProducts.P17.Function17::curry16, function),
               this.t1,
               this.t2,
               this.t3,
               this.t4,
               this.t5,
               this.t6,
               this.t7,
               this.t8,
               this.t9,
               this.t10,
               this.t11,
               this.t12,
               this.t13,
               this.t14,
               this.t15,
               this.t16
            ),
            this.t17
         );
      }

      @FunctionalInterface
      public interface Function17<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, R> {
         R apply(
            T1 var1,
            T2 var2,
            T3 var3,
            T4 var4,
            T5 var5,
            T6 var6,
            T7 var7,
            T8 var8,
            T9 var9,
            T10 var10,
            T11 var11,
            T12 var12,
            T13 var13,
            T14 var14,
            T15 var15,
            T16 var16,
            T17 var17
         );

         default Function16<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, Function<T17, R>> curry16() {
            return (t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16) -> t17 -> this.apply(
                     (T1)t1,
                     (T2)t2,
                     (T3)t3,
                     (T4)t4,
                     (T5)t5,
                     (T6)t6,
                     (T7)t7,
                     (T8)t8,
                     (T9)t9,
                     (T10)t10,
                     (T11)t11,
                     (T12)t12,
                     (T13)t13,
                     (T14)t14,
                     (T15)t15,
                     (T16)t16,
                     (T17)t17
                  );
         }
      }
   }

   public static final class P18<F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18> {
      private final App<F, T1> t1;
      private final App<F, T2> t2;
      private final App<F, T3> t3;
      private final App<F, T4> t4;
      private final App<F, T5> t5;
      private final App<F, T6> t6;
      private final App<F, T7> t7;
      private final App<F, T8> t8;
      private final App<F, T9> t9;
      private final App<F, T10> t10;
      private final App<F, T11> t11;
      private final App<F, T12> t12;
      private final App<F, T13> t13;
      private final App<F, T14> t14;
      private final App<F, T15> t15;
      private final App<F, T16> t16;
      private final App<F, T17> t17;
      private final App<F, T18> t18;

      public P18(
         App<F, T1> t1,
         App<F, T2> t2,
         App<F, T3> t3,
         App<F, T4> t4,
         App<F, T5> t5,
         App<F, T6> t6,
         App<F, T7> t7,
         App<F, T8> t8,
         App<F, T9> t9,
         App<F, T10> t10,
         App<F, T11> t11,
         App<F, T12> t12,
         App<F, T13> t13,
         App<F, T14> t14,
         App<F, T15> t15,
         App<F, T16> t16,
         App<F, T17> t17,
         App<F, T18> t18
      ) {
         this.t1 = t1;
         this.t2 = t2;
         this.t3 = t3;
         this.t4 = t4;
         this.t5 = t5;
         this.t6 = t6;
         this.t7 = t7;
         this.t8 = t8;
         this.t9 = t9;
         this.t10 = t10;
         this.t11 = t11;
         this.t12 = t12;
         this.t13 = t13;
         this.t14 = t14;
         this.t15 = t15;
         this.t16 = t16;
         this.t17 = t17;
         this.t18 = t18;
      }

      public <R> App<F, R> apply(
         Applicative<F, ?> instance, ExtraProducts.P18.Function18<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, R> function
      ) {
         return this.apply(instance, instance.point(function));
      }

      public <R> App<F, R> apply(
         Applicative<F, ?> instance,
         App<F, ExtraProducts.P18.Function18<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, R>> function
      ) {
         return instance.ap2(
            instance.ap16(
               instance.map(ExtraProducts.P18.Function18::curry16, function),
               this.t1,
               this.t2,
               this.t3,
               this.t4,
               this.t5,
               this.t6,
               this.t7,
               this.t8,
               this.t9,
               this.t10,
               this.t11,
               this.t12,
               this.t13,
               this.t14,
               this.t15,
               this.t16
            ),
            this.t17,
            this.t18
         );
      }

      @FunctionalInterface
      public interface Function18<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, R> {
         R apply(
            T1 var1,
            T2 var2,
            T3 var3,
            T4 var4,
            T5 var5,
            T6 var6,
            T7 var7,
            T8 var8,
            T9 var9,
            T10 var10,
            T11 var11,
            T12 var12,
            T13 var13,
            T14 var14,
            T15 var15,
            T16 var16,
            T17 var17,
            T18 var18
         );

         default Function16<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, BiFunction<T17, T18, R>> curry16() {
            return (t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16) -> (t17, t18) -> this.apply(
                     (T1)t1,
                     (T2)t2,
                     (T3)t3,
                     (T4)t4,
                     (T5)t5,
                     (T6)t6,
                     (T7)t7,
                     (T8)t8,
                     (T9)t9,
                     (T10)t10,
                     (T11)t11,
                     (T12)t12,
                     (T13)t13,
                     (T14)t14,
                     (T15)t15,
                     (T16)t16,
                     (T17)t17,
                     (T18)t18
                  );
         }
      }
   }

   public static final class P19<F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19> {
      private final App<F, T1> t1;
      private final App<F, T2> t2;
      private final App<F, T3> t3;
      private final App<F, T4> t4;
      private final App<F, T5> t5;
      private final App<F, T6> t6;
      private final App<F, T7> t7;
      private final App<F, T8> t8;
      private final App<F, T9> t9;
      private final App<F, T10> t10;
      private final App<F, T11> t11;
      private final App<F, T12> t12;
      private final App<F, T13> t13;
      private final App<F, T14> t14;
      private final App<F, T15> t15;
      private final App<F, T16> t16;
      private final App<F, T17> t17;
      private final App<F, T18> t18;
      private final App<F, T19> t19;

      public P19(
         App<F, T1> t1,
         App<F, T2> t2,
         App<F, T3> t3,
         App<F, T4> t4,
         App<F, T5> t5,
         App<F, T6> t6,
         App<F, T7> t7,
         App<F, T8> t8,
         App<F, T9> t9,
         App<F, T10> t10,
         App<F, T11> t11,
         App<F, T12> t12,
         App<F, T13> t13,
         App<F, T14> t14,
         App<F, T15> t15,
         App<F, T16> t16,
         App<F, T17> t17,
         App<F, T18> t18,
         App<F, T19> t19
      ) {
         this.t1 = t1;
         this.t2 = t2;
         this.t3 = t3;
         this.t4 = t4;
         this.t5 = t5;
         this.t6 = t6;
         this.t7 = t7;
         this.t8 = t8;
         this.t9 = t9;
         this.t10 = t10;
         this.t11 = t11;
         this.t12 = t12;
         this.t13 = t13;
         this.t14 = t14;
         this.t15 = t15;
         this.t16 = t16;
         this.t17 = t17;
         this.t18 = t18;
         this.t19 = t19;
      }

      public <R> App<F, R> apply(
         Applicative<F, ?> instance,
         ExtraProducts.P19.Function19<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, R> function
      ) {
         return this.apply(instance, instance.point(function));
      }

      public <R> App<F, R> apply(
         Applicative<F, ?> instance,
         App<F, ExtraProducts.P19.Function19<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, R>> function
      ) {
         return instance.ap3(
            instance.ap16(
               instance.map(ExtraProducts.P19.Function19::curry16, function),
               this.t1,
               this.t2,
               this.t3,
               this.t4,
               this.t5,
               this.t6,
               this.t7,
               this.t8,
               this.t9,
               this.t10,
               this.t11,
               this.t12,
               this.t13,
               this.t14,
               this.t15,
               this.t16
            ),
            this.t17,
            this.t18,
            this.t19
         );
      }

      @FunctionalInterface
      public interface Function19<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, R> {
         R apply(
            T1 var1,
            T2 var2,
            T3 var3,
            T4 var4,
            T5 var5,
            T6 var6,
            T7 var7,
            T8 var8,
            T9 var9,
            T10 var10,
            T11 var11,
            T12 var12,
            T13 var13,
            T14 var14,
            T15 var15,
            T16 var16,
            T17 var17,
            T18 var18,
            T19 var19
         );

         default Function16<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, Function3<T17, T18, T19, R>> curry16() {
            return (t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16) -> (t17, t18, t19) -> this.apply(
                     (T1)t1,
                     (T2)t2,
                     (T3)t3,
                     (T4)t4,
                     (T5)t5,
                     (T6)t6,
                     (T7)t7,
                     (T8)t8,
                     (T9)t9,
                     (T10)t10,
                     (T11)t11,
                     (T12)t12,
                     (T13)t13,
                     (T14)t14,
                     (T15)t15,
                     (T16)t16,
                     (T17)t17,
                     (T18)t18,
                     (T19)t19
                  );
         }
      }
   }

   public static final class P20<F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, T20> {
      private final App<F, T1> t1;
      private final App<F, T2> t2;
      private final App<F, T3> t3;
      private final App<F, T4> t4;
      private final App<F, T5> t5;
      private final App<F, T6> t6;
      private final App<F, T7> t7;
      private final App<F, T8> t8;
      private final App<F, T9> t9;
      private final App<F, T10> t10;
      private final App<F, T11> t11;
      private final App<F, T12> t12;
      private final App<F, T13> t13;
      private final App<F, T14> t14;
      private final App<F, T15> t15;
      private final App<F, T16> t16;
      private final App<F, T17> t17;
      private final App<F, T18> t18;
      private final App<F, T19> t19;
      private final App<F, T20> t20;

      public P20(
         App<F, T1> t1,
         App<F, T2> t2,
         App<F, T3> t3,
         App<F, T4> t4,
         App<F, T5> t5,
         App<F, T6> t6,
         App<F, T7> t7,
         App<F, T8> t8,
         App<F, T9> t9,
         App<F, T10> t10,
         App<F, T11> t11,
         App<F, T12> t12,
         App<F, T13> t13,
         App<F, T14> t14,
         App<F, T15> t15,
         App<F, T16> t16,
         App<F, T17> t17,
         App<F, T18> t18,
         App<F, T19> t19,
         App<F, T20> t20
      ) {
         this.t1 = t1;
         this.t2 = t2;
         this.t3 = t3;
         this.t4 = t4;
         this.t5 = t5;
         this.t6 = t6;
         this.t7 = t7;
         this.t8 = t8;
         this.t9 = t9;
         this.t10 = t10;
         this.t11 = t11;
         this.t12 = t12;
         this.t13 = t13;
         this.t14 = t14;
         this.t15 = t15;
         this.t16 = t16;
         this.t17 = t17;
         this.t18 = t18;
         this.t19 = t19;
         this.t20 = t20;
      }

      public <R> App<F, R> apply(
         Applicative<F, ?> instance,
         ExtraProducts.P20.Function20<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, T20, R> function
      ) {
         return this.apply(instance, instance.point(function));
      }

      public <R> App<F, R> apply(
         Applicative<F, ?> instance,
         App<F, ExtraProducts.P20.Function20<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, T20, R>> function
      ) {
         return instance.ap4(
            instance.ap16(
               instance.map(ExtraProducts.P20.Function20::curry16, function),
               this.t1,
               this.t2,
               this.t3,
               this.t4,
               this.t5,
               this.t6,
               this.t7,
               this.t8,
               this.t9,
               this.t10,
               this.t11,
               this.t12,
               this.t13,
               this.t14,
               this.t15,
               this.t16
            ),
            this.t17,
            this.t18,
            this.t19,
            this.t20
         );
      }

      @FunctionalInterface
      public interface Function20<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, T20, R> {
         R apply(
            T1 var1,
            T2 var2,
            T3 var3,
            T4 var4,
            T5 var5,
            T6 var6,
            T7 var7,
            T8 var8,
            T9 var9,
            T10 var10,
            T11 var11,
            T12 var12,
            T13 var13,
            T14 var14,
            T15 var15,
            T16 var16,
            T17 var17,
            T18 var18,
            T19 var19,
            T20 var20
         );

         default Function16<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, Function4<T17, T18, T19, T20, R>> curry16() {
            return (t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16) -> (t17, t18, t19, t20) -> this.apply(
                     (T1)t1,
                     (T2)t2,
                     (T3)t3,
                     (T4)t4,
                     (T5)t5,
                     (T6)t6,
                     (T7)t7,
                     (T8)t8,
                     (T9)t9,
                     (T10)t10,
                     (T11)t11,
                     (T12)t12,
                     (T13)t13,
                     (T14)t14,
                     (T15)t15,
                     (T16)t16,
                     (T17)t17,
                     (T18)t18,
                     (T19)t19,
                     (T20)t20
                  );
         }
      }
   }
}
