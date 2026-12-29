// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    id("com.android.application") version "8.10.1" apply false
    id("com.android.library") version "8.10.1" apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.buildDir)
}

// مكتبات Kotlin متعددة المنصات (تعتمد عليها Firebase): نطلب نسخة أندرويد، ونقبل نسخة jvm للمكتبات التي لا نسخة أندرويد لها.
// بدون هذا ينهار التطبيق عند التشغيل لأن المشروع لا يستعمل إضافة Kotlin التي تفعل ذلك تلقائياً.
abstract class AcceptJvmVariant : AttributeCompatibilityRule<String> {
    override fun execute(d: CompatibilityCheckDetails<String>) {
        if (d.consumerValue == "androidJvm" && d.producerValue == "jvm") d.compatible()
    }
}

subprojects {
    val kotlinPlatform = Attribute.of("org.jetbrains.kotlin.platform.type", String::class.java)
    dependencies.attributesSchema {
        attribute(kotlinPlatform) { compatibilityRules.add(AcceptJvmVariant::class.java) }
    }
    configurations.configureEach {
        // تعليقات للمترجم فقط، ولا تستطيع أداة التحويل في AGP 8.0 قراءتها
        exclude(group = "com.google.j2objc", module = "j2objc-annotations")
        if (name.endsWith("CompileClasspath") || name.endsWith("RuntimeClasspath")) {
            attributes { attribute(kotlinPlatform, "androidJvm") }
        }
    }
}
