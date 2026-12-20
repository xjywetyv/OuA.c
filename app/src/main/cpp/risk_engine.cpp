#include <jni.h>
#include <string>

// 本地风险规则引擎：对操作名做关键词匹配，作为 Kotlin 层风险判定的补充。
// 放在 native 层可避免规则被轻易篡改，也延续本项目的 C++ SO 技术栈。
static int assess(const std::string& text) {
    static const char* dangerous[] = {
        "shell", "install_apk", "uninstall_app", "make_call",
        "send_sms", "pm install", "pm uninstall", "pm clear", "rm -rf", "reboot",
        "clear_app_cache", "force_stop"
    };
    for (const char* key : dangerous) {
        if (text.find(key) != std::string::npos) return 2; // DANGEROUS
    }

    static const char* moderate[] = {
        "click", "swipe", "input_text", "monkey", "set_mobile_data",
        "lock_screen", "set_screen_timeout", "clipboard_write", "set_alarm"
    };
    for (const char* key : moderate) {
        if (text.find(key) != std::string::npos) return 1; // MODERATE
    }

    return 0; // SAFE
}

extern "C" JNIEXPORT jint JNICALL
Java_com_ouac_app_security_RiskEvaluator_assessNative(
        JNIEnv* env, jobject /* this */, jstring action) {
    if (action == nullptr) return 0;
    const char* chars = env->GetStringUTFChars(action, nullptr);
    std::string text(chars != nullptr ? chars : "");
    env->ReleaseStringUTFChars(action, chars);
    return assess(text);
}
