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

#define LOG_TAG "ModMenu"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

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

static void initGroups() {
    if (g_groupsInited) return;
    g_groupsInited = true;
    g_groups.resize(7);

    // 0: God Mode
    uint64_t godOff[] = {
        0x1E9444C, 0x1E97D74, 0x1E9A338, 0x1E9AE90, 0x1E9AEE4,
        0x1E9AF50, 0x1E9AFBC, 0x1E9B0C8, 0x1E9B858, 0x1E9B938,
        0x1E9B9C4, 0x1E9BAB4, 0x1E9BB20, 0x1E9BC30, 0x1E9C048,
        0x1E9C484, 0x1E9D408
    };
    for (uint64_t off : godOff)
        g_groups[0].items.push_back({off, {0xC0, 0x03, 0x5F, 0xD6}});

    // 1: Infinite Double Jump
    uint64_t jumpOff[] = {0x1E8F780, 0x1E8F788, 0x1E8FA80, 0x1E8FA88};
    for (uint64_t off : jumpOff)
        g_groups[1].items.push_back({off, {0x1F, 0x20, 0x03, 0xD5}});

    // 2: Zero Skill Timers
    g_groups[2].items.push_back({0x1E8FE90, {0x7F, 0xDE, 0x04, 0xB9}});
    g_groups[2].items.push_back({0x1E8FEAC, {0x7F, 0xCA, 0x04, 0xB9}});
    g_groups[2].items.push_back({0x1E8FEC8, {0x7F, 0xCE, 0x04, 0xB9}});
    g_groups[2].items.push_back({0x1E8FEE4, {0x7F, 0xD6, 0x04, 0xB9}});
    g_groups[2].items.push_back({0x1E8FF00, {0x7F, 0xDA, 0x04, 0xB9}});
    g_groups[2].items.push_back({0x1E8FF1C, {0x7F, 0xD2, 0x04, 0xB9}});

    // 3: Multi Kunai
    g_groups[3].items.push_back({0x1E97FDC, {0x1F, 0x20, 0x03, 0xD5}});
    g_groups[3].items.push_back({0x1E9804C, {0x1F, 0x20, 0x03, 0xD5}});

    // 4: Free Purchase
    uint64_t freeOff[] = {
        0x1E313C8, 0x1E30D20, 0x1E30FDC, 0x1E31184,
        0x1F52278, 0x1F523A8, 0x1F52448, 0x1F52580
    };
    for (uint64_t off : freeOff)
        g_groups[4].items.push_back({off, {0xC0, 0x03, 0x5F, 0xD6}});

    // 5: Free IAP (correct offsets, NO unsafe raw pointer writes)
    uint64_t iapOff[] = {
        0x1ED9F50, // IAPController.BuyGemProduct
        0x1F9F904, // ShopManager.BuyGemPackage
        0x1F9F994, // ShopManager.BuyGoldPackage
        0x1E89B38, // MainEventsLog.IapDiamondBuyClick
        0x1E7E3A4, // InappCanvas.AddGolds
        0x1F52278, // AntiCheat.OnGemGained
        0x1F523A8, // AntiCheat.CheckGemBalance
        0x1F52448, // AntiCheat.OnGoldGained
        0x1F52580  // AntiCheat.CheckGoldBalance
    };
    for (uint64_t off : iapOff)
        g_groups[5].items.push_back({off, {0xC0, 0x03, 0x5F, 0xD6}});

    // 6: Speed Boost (static fallback: keep group valid; dynamic speed removed to prevent crash)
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
    if (mprotect((void*)start, size, PROT_READ | PROT_WRITE) != 0) return false;
    memcpy((void*)addr, bytes, 4);
    __builtin___clear_cache((char*)addr, (char*)addr + 4);
    mprotect((void*)start, size, PROT_READ | PROT_EXEC);
    return true;
}

static void ensureLib() {
    if (g_libReady) return;
    g_lib = LibInfo{};
    dl_iterate_phdr(phdr_cb, &g_lib);
    if (!g_lib.found) return;
    initGroups();
    for (auto& g : g_groups) {
        g.memAddrs.clear();
        g.origBytes.clear();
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

extern "C" JNIEXPORT void JNICALL
Java_com_modmenu_Menu_nativeToggle(JNIEnv*, jclass, jint id, jboolean state) {
    setGroup(id, state == JNI_TRUE);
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
    while (true) {
        pthread_mutex_lock(&g_lock);
        ensureLib();
        bool ready = g_libReady;
        pthread_mutex_unlock(&g_lock);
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
