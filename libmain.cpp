#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>
#include <link.h>
#include <elf.h>
#include <sys/mman.h>
#include <unistd.h>
#include <pthread.h>
#include <cstring>
#include <cstdint>
#include <vector>
#include <atomic>
#include <cmath>

#define LOG_TAG "ModMenu"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

struct Patch { uint64_t offset; uint8_t bytes[4]; };
struct PatchGroup {
    std::vector<Patch> items;
    std::vector<uint8_t> origBytes;
    std::vector<uintptr_t> memAddrs;
    bool applied = false;
    bool initialized = false;
};

static std::vector<PatchGroup> g_groups;
static bool g_groupsInited = false;
static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static pthread_mutex_t g_il2cppLock = PTHREAD_MUTEX_INITIALIZER;
static std::atomic<float> g_speedMult{1.0f};
static std::atomic<bool> g_speedThreadStarted{false};

static void initGroups() {
    if (g_groupsInited) return;
    g_groupsInited = true;
    g_groups.resize(7);

    uint64_t godOff[] = {
        0x1E9444C, 0x1E97D74, 0x1E9A338, 0x1E9AE90, 0x1E9AEE4,
        0x1E9AF50, 0x1E9AFBC, 0x1E9B0C8, 0x1E9B858, 0x1E9B938,
        0x1E9B9C4, 0x1E9BAB4, 0x1E9BB20, 0x1E9BC30, 0x1E9C048,
        0x1E9C484, 0x1E9D408
    };
    for (uint64_t off : godOff)
        g_groups[0].items.push_back({off, {0xC0,0x03,0x5F,0xD6}});

    for (uint64_t off : {0x1E8F780ULL,0x1E8F788ULL,0x1E8FA80ULL,0x1E8FA88ULL})
        g_groups[1].items.push_back({off, {0x1F,0x20,0x03,0xD5}});

    g_groups[2].items.push_back({0x1E8FE90,{0x7F,0xDE,0x04,0xB9}});
    g_groups[2].items.push_back({0x1E8FEAC,{0x7F,0xCA,0x04,0xB9}});
    g_groups[2].items.push_back({0x1E8FEC8,{0x7F,0xCE,0x04,0xB9}});
    g_groups[2].items.push_back({0x1E8FEE4,{0x7F,0xD6,0x04,0xB9}});
    g_groups[2].items.push_back({0x1E8FF00,{0x7F,0xDA,0x04,0xB9}});
    g_groups[2].items.push_back({0x1E8FF1C,{0x7F,0xD2,0x04,0xB9}});

    g_groups[3].items.push_back({0x1E97FDC,{0x1F,0x20,0x03,0xD5}});
    g_groups[3].items.push_back({0x1E9804C,{0x1F,0x20,0x03,0xD5}});

    for (uint64_t off : {0x1E313C8ULL,0x1E30D20ULL,0x1E30FDCULL,0x1E31184ULL,
                         0x1F52278ULL,0x1F523A8ULL,0x1F52448ULL,0x1F52580ULL})
        g_groups[4].items.push_back({off, {0xC0,0x03,0x5F,0xD6}});

    for (uint64_t off : {0x1E8A8E8ULL,0x1F9F904ULL,0x1E8DD90ULL,0x1E7E358ULL})
        g_groups[5].items.push_back({off, {0xC0,0x03,0x5F,0xD6}});

    for (uint64_t off : {0x1E8E8E8ULL,0x1E8A844ULL})
        g_groups[6].items.push_back({off, {0xC0,0x03,0x5F,0xD6}});
}

struct LibInfo { uintptr_t base = 0; std::vector<ElfW(Phdr)> phdrs; bool found = false; };
static int phdr_cb(struct dl_phdr_info* info, size_t, void* data) {
    if (info->dlpi_name && strstr(info->dlpi_name, "libil2cpp.so")) {
        auto* li = (LibInfo*)data;
        li->base = info->dlpi_addr;
        li->phdrs.assign(info->dlpi_phdr, info->dlpi_phdr + info->dlpi_phnum);
        li->found = true;
        return 1;
    }
    return 0;
}
static LibInfo g_lib;
static bool g_libReady = false;

static uintptr_t fileOffsetToAddr(const LibInfo& li, uint64_t off) {
    for (const auto& ph : li.phdrs) {
        if (ph.p_type == PT_LOAD && off >= ph.p_offset && off < ph.p_offset + ph.p_filesz)
            return li.base + ph.p_vaddr + (off - ph.p_offset);
    }
    return 0;
}

static bool writeMem(uintptr_t addr, const uint8_t* bytes) {
    if (!addr) return false;
    long pageSize = sysconf(_SC_PAGESIZE);
    uintptr_t start = addr & ~(uintptr_t)(pageSize - 1);
    uintptr_t end = (addr + 4 + pageSize - 1) & ~(uintptr_t)(pageSize - 1);
    size_t size = end - start;
    if (mprotect((void*)start, size, PROT_READ | PROT_WRITE | PROT_EXEC) != 0) return false;
    memcpy((void*)addr, bytes, 4);
    __builtin___clear_cache((char*)addr, (char*)addr + 4);
    return true;
}

static void ensureLib() {
    if (g_libReady) return;
    g_lib = LibInfo{};
    dl_iterate_phdr(phdr_cb, &g_lib);
    if (!g_lib.found) return;
    initGroups();
    for (auto& g : g_groups) {
        g.memAddrs.clear(); g.origBytes.clear();
        for (auto& p : g.items) {
            uintptr_t addr = fileOffsetToAddr(g_lib, p.offset);
            g.memAddrs.push_back(addr);
            g.origBytes.resize(g.origBytes.size() + 4);
            if (addr) memcpy(&g.origBytes[g.origBytes.size() - 4], (void*)addr, 4);
        }
        g.initialized = true;
    }
    g_libReady = true;
}

typedef void* (*il2cpp_domain_get_t)();
typedef void* (*il2cpp_thread_attach_t)(void*);
typedef const void** (*il2cpp_domain_get_assemblies_t)(const void*, size_t*);
typedef void* (*il2cpp_assembly_get_image_t)(const void*);
typedef void* (*il2cpp_class_from_name_t)(const void*, const char*, const char*);
typedef void* (*il2cpp_class_get_field_from_name_t)(void*, const char*);
typedef void (*il2cpp_field_static_get_value_t)(void*, void*);
typedef void* (*il2cpp_resolve_icall_t)(const char*);
typedef void* (*il2cpp_class_get_method_from_name_t)(void*, const char*, int);
typedef void* (*il2cpp_runtime_invoke_t)(void*, void*, void**, void**);

static il2cpp_domain_get_t p_domain_get = nullptr;
static il2cpp_thread_attach_t p_thread_attach = nullptr;
static il2cpp_domain_get_assemblies_t p_get_assemblies = nullptr;
static il2cpp_assembly_get_image_t p_get_image = nullptr;
static il2cpp_class_from_name_t p_class_from_name = nullptr;
static il2cpp_class_get_field_from_name_t p_class_get_field = nullptr;
static il2cpp_field_static_get_value_t p_field_static_get = nullptr;
static il2cpp_resolve_icall_t p_resolve_icall = nullptr;
static il2cpp_class_get_method_from_name_t p_get_method = nullptr;
static il2cpp_runtime_invoke_t p_runtime_invoke = nullptr;
static bool g_symbolsResolved = false;
static thread_local bool g_threadAttached = false;
static void* g_charStatsInstance = nullptr;
static float g_origMoveSpeed = 0.0f;
static float g_origAtkSpeed = 0.0f;
static bool g_haveSpeedOrig = false;

static void resolveSymbols() {
    pthread_mutex_lock(&g_il2cppLock);
    if (g_symbolsResolved) { pthread_mutex_unlock(&g_il2cppLock); return; }
    void* h = dlopen("libil2cpp.so", RTLD_NOW);
    if (h) {
        p_domain_get = (il2cpp_domain_get_t)dlsym(h, "il2cpp_domain_get");
        p_thread_attach = (il2cpp_thread_attach_t)dlsym(h, "il2cpp_thread_attach");
        p_get_assemblies = (il2cpp_domain_get_assemblies_t)dlsym(h, "il2cpp_domain_get_assemblies");
        p_get_image = (il2cpp_assembly_get_image_t)dlsym(h, "il2cpp_assembly_get_image");
        p_class_from_name = (il2cpp_class_from_name_t)dlsym(h, "il2cpp_class_from_name");
        p_class_get_field = (il2cpp_class_get_field_from_name_t)dlsym(h, "il2cpp_class_get_field_from_name");
        p_field_static_get = (il2cpp_field_static_get_value_t)dlsym(h, "il2cpp_field_static_get_value");
        p_resolve_icall = (il2cpp_resolve_icall_t)dlsym(h, "il2cpp_resolve_icall");
        p_get_method = (il2cpp_class_get_method_from_name_t)dlsym(h, "il2cpp_class_get_method_from_name");
        p_runtime_invoke = (il2cpp_runtime_invoke_t)dlsym(h, "il2cpp_runtime_invoke");
        g_symbolsResolved = true;
    }
    pthread_mutex_unlock(&g_il2cppLock);
}

static void ensureIl2cppAttached() {
    resolveSymbols();
    if (g_threadAttached || !p_domain_get || !p_thread_attach) return;
    void* dom = p_domain_get();
    if (dom) {
        p_thread_attach(dom);
        g_threadAttached = true;
    }
}

static void* getCharacterStatsInstance() {
    ensureIl2cppAttached();
    if (!p_domain_get || !p_get_assemblies || !p_get_image || !p_class_from_name || !p_class_get_field || !p_field_static_get) return nullptr;
    if (g_charStatsInstance) return g_charStatsInstance;
    void* dom = p_domain_get(); if (!dom) return nullptr;
    size_t count = 0;
    const void** assemblies = p_get_assemblies(dom, &count);
    if (!assemblies) return nullptr;
    for (size_t i = 0; i < count; i++) {
        void* img = p_get_image(assemblies[i]); if (!img) continue;
        void* klass = p_class_from_name(img, "", "CharacterStats");
        if (!klass) klass = p_class_from_name(img, nullptr, "CharacterStats");
        if (!klass) continue;
        void* field = p_class_get_field(klass, "instance");
        if (field) {
            void* inst = nullptr;
            p_field_static_get(field, &inst);
            if (inst) { g_charStatsInstance = inst; LOGI("Found CharacterStats %p", inst); return inst; }
        }
    }
    return nullptr;
}

static void setTimeScale(float mult) {
    ensureIl2cppAttached();
    // 1) direct icall
    if (p_resolve_icall) {
        typedef void (*set_timeScale_t)(float);
        static set_timeScale_t fn = nullptr;
        if (!fn) fn = (set_timeScale_t)p_resolve_icall("UnityEngine.Time::set_timeScale");
        if (fn) {
            fn(mult);
            LOGI("icall Time.timeScale = %.2f", mult);
            return;
        }
    }
    // 2) runtime_invoke UnityEngine.Time.set_timeScale
    if (p_get_method && p_runtime_invoke && p_domain_get && p_get_assemblies && p_get_image && p_class_from_name) {
        void* dom = p_domain_get();
        size_t count = 0;
        const void** assemblies = p_get_assemblies(dom, &count);
        for (size_t i = 0; i < count; i++) {
            void* img = p_get_image(assemblies[i]);
            void* timeClass = p_class_from_name(img, "UnityEngine", "Time");
            if (!timeClass) continue;
            void* setMethod = p_get_method(timeClass, "set_timeScale", 1);
            if (setMethod) {
                float val = mult;
                void* args[1] = { &val };
                p_runtime_invoke(setMethod, nullptr, args, nullptr);
                LOGI("invoke Time.timeScale = %.2f", mult);
                return;
            }
        }
    }
    LOGE("Failed to set Time.timeScale");
}

static void applySpeed(float mult) {
    ensureIl2cppAttached();
    if (mult < 1.0f) mult = 1.0f;
    if (mult > 9999.0f) mult = 9999.0f;

    setTimeScale(mult);

    void* inst = getCharacterStatsInstance();
    if (inst) {
        float* atk = (float*)((char*)inst + 0x64);
        float* move = (float*)((char*)inst + 0x68);
        if (!g_haveSpeedOrig && (*move > 0.0f || *atk > 0.0f)) {
            g_origAtkSpeed = *atk;
            g_origMoveSpeed = *move;
            g_haveSpeedOrig = true;
        }
        if (g_haveSpeedOrig) {
            float statMult = mult > 50.0f ? 50.0f : mult;
            *atk = g_origAtkSpeed * statMult;
            *move = g_origMoveSpeed * statMult;
        }
    }
}

static void* speedThread(void*) {
    ensureIl2cppAttached();
    while (true) {
        float m = g_speedMult.load();
        if (m != 1.0f) applySpeed(m);
        usleep(500000);
    }
    return nullptr;
}

static void setGroup(int id, bool enable) {
    pthread_mutex_lock(&g_lock);
    ensureLib();
    if (g_libReady && id >= 0 && id < (int)g_groups.size()) {
        PatchGroup& g = g_groups[id];
        if (g.applied != enable) {
            for (size_t i = 0; i < g.items.size(); i++) {
                if (enable) writeMem(g.memAddrs[i], g.items[i].bytes);
                else writeMem(g.memAddrs[i], &g.origBytes[i * 4]);
            }
            g.applied = enable;
        }
    }
    pthread_mutex_unlock(&g_lock);
}

static JavaVM* g_vm = nullptr;
static void* g_origHandle = nullptr;
static jclass g_menuClass = nullptr;
static jmethodID g_showMenu = nullptr;
static jclass g_unityPlayerClass = nullptr;
static jfieldID g_currentActivityField = nullptr;

extern "C" JNIEXPORT void JNICALL Java_com_modmenu_Menu_nativeToggle(JNIEnv*, jclass, jint id, jboolean state) {
    setGroup(id, state == JNI_TRUE);
}

extern "C" JNIEXPORT void JNICALL Java_com_modmenu_Menu_nativeSetSpeed(JNIEnv*, jclass, jfloat scale) {
    g_speedMult = scale;
    ensureIl2cppAttached();
    if (scale != 1.0f) applySpeed(scale);
    if (!g_speedThreadStarted.exchange(true)) {
        pthread_t t;
        pthread_create(&t, nullptr, speedThread, nullptr);
    }
}

static void* startMenuThread(void*) {
    if (!g_vm) return nullptr;
    JNIEnv* env = nullptr;
    if (g_vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return nullptr;
    while (true) {
        if (g_unityPlayerClass && g_currentActivityField && g_menuClass && g_showMenu) {
            jobject act = env->GetStaticObjectField(g_unityPlayerClass, g_currentActivityField);
            if (env->ExceptionCheck()) env->ExceptionClear();
            if (act) {
                env->CallStaticVoidMethod(g_menuClass, g_showMenu, act);
                if (env->ExceptionCheck()) env->ExceptionClear();
                env->DeleteLocalRef(act);
                break;
            }
        }
        sleep(1);
    }
    g_vm->DetachCurrentThread();
    return nullptr;
}

static void* patchThread(void*) {
    ensureIl2cppAttached();
    while (true) {
        pthread_mutex_lock(&g_lock); ensureLib(); bool ready = g_libReady; pthread_mutex_unlock(&g_lock);
        if (ready) break;
        sleep(1);
    }
    return nullptr;
}

__attribute__((constructor))
static void onLoad() {
    if (!g_origHandle) g_origHandle = dlopen("libmain_orig.so", RTLD_NOW | RTLD_GLOBAL);
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    g_vm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv((void**)&env, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    if (!g_origHandle) g_origHandle = dlopen("libmain_orig.so", RTLD_NOW | RTLD_GLOBAL);
    jclass up = env->FindClass("com/unity3d/player/UnityPlayer");
    if (up) {
        g_unityPlayerClass = (jclass)env->NewGlobalRef(up);
        g_currentActivityField = env->GetStaticFieldID(up, "currentActivity", "Landroid/app/Activity;");
    }
    if (env->ExceptionCheck()) env->ExceptionClear();
    jclass mc = env->FindClass("com/modmenu/Menu");
    if (mc) {
        g_menuClass = (jclass)env->NewGlobalRef(mc);
        g_showMenu = env->GetStaticMethodID(mc, "show", "(Landroid/content/Context;)V");
    }
    if (env->ExceptionCheck()) env->ExceptionClear();
    pthread_t tMenu, tPatch;
    pthread_create(&tMenu, nullptr, startMenuThread, nullptr);
    pthread_create(&tPatch, nullptr, patchThread, nullptr);
    if (g_origHandle) {
        auto origOnLoad = (jint(*)(JavaVM*, void*))dlsym(g_origHandle, "JNI_OnLoad");
        if (origOnLoad) return origOnLoad(vm, nullptr);
    }
    return JNI_VERSION_1_6;
}
extern "C" JNIEXPORT void JNICALL JNI_OnUnload(JavaVM* vm, void*) {
    if (g_origHandle) {
        auto origUnload = (void(*)(JavaVM*, void*))dlsym(g_origHandle, "JNI_OnUnload");
        if (origUnload) origUnload(vm, nullptr);
    }
}
