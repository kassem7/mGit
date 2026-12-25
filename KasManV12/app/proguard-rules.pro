# مكتبات تعتمد على الأسماء أو الانعكاس. كودنا وحده يُعمّى.
-keep class com.itextpdf.** { *; }
-keep class me.legrange.** { *; }
-keep class jxl.** { *; }
-dontwarn com.itextpdf.**
-dontwarn org.slf4j.**
-dontwarn jxl.**
-dontwarn org.apache.log4j.**
-dontwarn java.awt.**
-dontwarn javax.**
-dontwarn org.bouncycastle.**
-dontwarn com.fasterxml.jackson.**
-dontwarn org.w3c.dom.**
# لا نترك في السجل ما قد يحمل تفاصيل الراوتر
-assumenosideeffects class java.lang.Throwable { public void printStackTrace(); }
-assumenosideeffects class android.util.Log { public static int v(...); public static int d(...); }
-repackageclasses ''
-allowaccessmodification
