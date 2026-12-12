#include <jni.h>
namespace node { int Start(int argc, char** argv); }
#include <vector>
#include <string>
#include <cstring>
#include <unistd.h>
#include <cstdlib>

extern "C" JNIEXPORT jint JNICALL Java_com_palma_vision_tv_PalmaRuntime_startNode(
        JNIEnv* env, jclass, jobjectArray arguments, jstring home) {
    const char* homePath = env->GetStringUTFChars(home, nullptr);
    if (chdir(homePath) != 0) { env->ReleaseStringUTFChars(home, homePath); return -1; }
    env->ReleaseStringUTFChars(home, homePath);
    const jsize count = env->GetArrayLength(arguments);
    std::vector<std::string> strings;
    size_t length = 0;
    for (jsize i = 0; i < count; ++i) {
        auto arg = (jstring)env->GetObjectArrayElement(arguments, i);
        const char* value = env->GetStringUTFChars(arg, nullptr);
        strings.emplace_back(value);
        length += strings.back().size() + 1;
        env->ReleaseStringUTFChars(arg, value);
        env->DeleteLocalRef(arg);
    }
    std::vector<char> storage(length);
    std::vector<char*> argv(count + 1, nullptr);
    char* next = storage.data();
    for (jsize i = 0; i < count; ++i) {
        argv[i] = next;
        std::memcpy(next, strings[i].c_str(), strings[i].size() + 1);
        next += strings[i].size() + 1;
    }
    return node::Start(count, argv.data());
}
