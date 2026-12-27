#include <list>
#include <vector>
#include <cstring>
#include <pthread.h>
#include <thread>
#include <cstring>
#include <string>
#include <jni.h>
#include <unistd.h>
#include <fstream>
#include <iostream>
#include <dlfcn.h>
#include "Includes/Logger.h"
#include "Includes/obfuscate.h"
#include "Includes/Utils.hpp"
#include "Menu/Menu.hpp"
#include "Menu/Jni.hpp"
#include "Includes/Macros.h"
#include <utility>
#include "KittyMemory/MemoryPatch.h"

#define targetLibName OBFUSCATE("libil2cpp.so")
using namespace KittyMemory;

static std::vector<MemoryPatch> godPatches;
static std::vector<MemoryPatch> jumpPatches;
static std::vector<MemoryPatch> timerPatches;
static std::vector<MemoryPatch> kunaiPatches;
static std::vector<MemoryPatch> freePurchasePatches;

static bool patchesReady = false;
static bool libLoaded = false;

static bool isLibraryLoaded(const char* name) {
    void* handle = dlopen(name, RTLD_LAZY);
    if (handle) {
        dlclose(handle);
        return true;
    }
    return false;
}

static void initPatches() {
    if (patchesReady) return;

    int godOffsets[] = {
        0x1E9444C, 0x1E97D74, 0x1E9A338, 0x1E9AE90, 0x1E9AEE4,
        0x1E9AF50, 0x1E9AFBC, 0x1E9B0C8, 0x1E9B858, 0x1E9B938,
        0x1E9B9C4, 0x1E9BAB4, 0x1E9BB20, 0x1E9BC30, 0x1E9C048,
        0x1E9C484, 0x1E9D408
    };
    for (int off : godOffsets)
        godPatches.push_back(MemoryPatch::createWithHex("libil2cpp.so", off, "C0 03 5F D6"));

    int jumpOffsets[] = {0x1E8F780, 0x1E8F788, 0x1E8FA80, 0x1E8FA88};
    for (int off : jumpOffsets)
        jumpPatches.push_back(MemoryPatch::createWithHex("libil2cpp.so", off, "1F 20 03 D5"));

    std::pair<int, const char*> timers[] = {
        {0x1E8FE90, "7F DE 04 B9"},
        {0x1E8FEAC, "7F CA 04 B9"},
        {0x1E8FEC8, "7F CE 04 B9"},
        {0x1E8FEE4, "7F D6 04 B9"},
        {0x1E8FF00, "7F DA 04 B9"},
        {0x1E8FF1C, "7F D2 04 B9"}
    };
    for (auto &t : timers)
        timerPatches.push_back(MemoryPatch::createWithHex("libil2cpp.so", t.first, t.second));

    int kunaiOffsets[] = {0x1E97FDC, 0x1E9804C};
    for (int off : kunaiOffsets)
        kunaiPatches.push_back(MemoryPatch::createWithHex("libil2cpp.so", off, "1F 20 03 D5"));

    int freeOffsets[] = {
        0x1E313C8, 0x1E30D20, 0x1E30FDC, 0x1E31184,
        0x1F52278, 0x1F523A8, 0x1F52448, 0x1F52580
    };
    for (int off : freeOffsets)
        freePurchasePatches.push_back(MemoryPatch::createWithHex("libil2cpp.so", off, "C0 03 5F D6"));

    patchesReady = true;
}

static void* hack_thread(void*) {
    while (!isLibraryLoaded("libil2cpp.so")) sleep(1);
    libLoaded = true;
    initPatches();
    return nullptr;
}

jobjectArray GetFeatureList(JNIEnv* env, jobject context) {
    const char* features[] = {
        OBFUSCATE("Category_Ninja Arashi 3 Mod Menu"),
        OBFUSCATE("Toggle_God Mode (Unlimited HP)"),
        OBFUSCATE("Toggle_Infinite Double Jump"),
        OBFUSCATE("Toggle_Zero Skill Timers (Dash + Bush + Log)"),
        OBFUSCATE("Toggle_Multi Kunai (Helper Card Spam)"),
        OBFUSCATE("Toggle_Free Purchase (Unlimited Currency)")
    };

    int Total = sizeof(features) / sizeof(features[0]);
    jobjectArray ret = (jobjectArray)env->NewObjectArray(
        Total, env->FindClass("java/lang/String"), env->NewStringUTF("")
    );

    for (int i = 0; i < Total; i++)
        env->SetObjectArrayElement(ret, i, env->NewStringUTF(features[i]));

    return ret;
}

void Changes(JNIEnv* env, jclass clazz, jobject obj,
             jint featNum, jstring featName, jint value,
             jlong Lvalue, jboolean boolean, jstring text) {

    if (!libLoaded) return;
    if (!patchesReady) initPatches();

    switch (featNum) {
        case 1:
            for (auto &p : godPatches) boolean ? p.Modify() : p.Restore();
            break;
        case 2:
            for (auto &p : jumpPatches) boolean ? p.Modify() : p.Restore();
            break;
        case 3:
            for (auto &p : timerPatches) boolean ? p.Modify() : p.Restore();
            break;
        case 4:
            for (auto &p : kunaiPatches) boolean ? p.Modify() : p.Restore();
            break;
        case 5:
            for (auto &p : freePurchasePatches) boolean ? p.Modify() : p.Restore();
            break;
    }
}

__attribute__((constructor))
void lib_main() {
    pthread_t ptid;
    pthread_create(&ptid, NULL, hack_thread, NULL);
}
