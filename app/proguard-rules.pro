# 保留 JNI native 方法所在类
-keep class com.ouac.app.security.RiskEvaluator { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
# Shizuku / Gson 模型
-keep class rikka.shizuku.** { *; }
-keep class com.ouac.app.ai.** { *; }
