//
// Veryon Launcher - native performance helpers
//
// 1. Frame statistics : cheap, always on. Java polls the smoothed frame time
//                       to drive Dynamic Resolution Scaling.
// 2. Frame pacing     : optional. Presents frames on an even cadence instead
//                       of "as soon as they are ready".
//
#define _GNU_SOURCE

#include <jni.h>
#include <stdatomic.h>
#include <stdint.h>
#include <time.h>
#include <errno.h>
#include <android/log.h>
#include "veryon_perf.h"

#define LOG_TAG "VeryonPerf"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

#define NS_PER_SEC   1000000000LL
#define NS_PER_US    1000LL
// never hold a frame longer than this, whatever the cadence says (keeps input latency bounded)
#define MAX_HOLD_NS  (40LL * 1000 * 1000)
// frames longer than this are treated as hitches (loading, pause...) and are not averaged in
#define HITCH_NS     (500LL * 1000 * 1000)

static atomic_int  g_pacing_enabled = 0;
static atomic_llong g_display_interval_ns = NS_PER_SEC / 60;

// statistics shared with the Java side
static atomic_llong g_avg_frame_ns = 0;     // exponential moving average of the frame period
static atomic_llong g_worst_frame_ns = 0;   // worst frame since the last read
static atomic_llong g_frame_total = 0;

// state touched only by the render thread
static long long s_last_swap_ns = 0;
static long long s_avg_work_ns = 0;
static long long s_deadline_ns = 0;

static inline long long now_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (long long) ts.tv_sec * NS_PER_SEC + ts.tv_nsec;
}

static void sleep_until_ns(long long deadline_ns) {
    struct timespec ts;
    ts.tv_sec = deadline_ns / NS_PER_SEC;
    ts.tv_nsec = deadline_ns % NS_PER_SEC;
    while (clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, &ts, NULL) == EINTR) { /* retry */ }
}

void veryon_on_swap_begin(void) {
    long long now = now_ns();

    // ---- statistics (frame period = time between two consecutive swaps) ----
    if (s_last_swap_ns != 0) {
        long long period = now - s_last_swap_ns;
        if (period > 0 && period < HITCH_NS) {
            long long avg = atomic_load_explicit(&g_avg_frame_ns, memory_order_relaxed);
            avg = (avg == 0) ? period : (avg * 7 + period) / 8;
            atomic_store_explicit(&g_avg_frame_ns, avg, memory_order_relaxed);

            long long worst = atomic_load_explicit(&g_worst_frame_ns, memory_order_relaxed);
            if (period > worst) atomic_store_explicit(&g_worst_frame_ns, period, memory_order_relaxed);
        }
    }
    atomic_fetch_add_explicit(&g_frame_total, 1, memory_order_relaxed);

    // ---- frame pacing ----
    if (atomic_load_explicit(&g_pacing_enabled, memory_order_relaxed)) {
        long long display = atomic_load_explicit(&g_display_interval_ns, memory_order_relaxed);

        // "work time" = how long the game needed to produce this frame (excluding our own sleep)
        long long work = (s_last_swap_ns != 0) ? now - s_last_swap_ns : display;
        if (work > 0 && work < HITCH_NS) {
            s_avg_work_ns = (s_avg_work_ns == 0) ? work : (s_avg_work_ns * 7 + work) / 8;
        }

        // Cadence: never faster than the display, never faster than what the game can sustain.
        // Fast frames are held back to the cadence, slow frames pass through untouched.
        long long interval = s_avg_work_ns > display ? s_avg_work_ns : display;

        if (s_deadline_ns == 0 || now > s_deadline_ns + interval) {
            // first frame, or we fell behind by more than a frame: re-sync, don't try to catch up
            s_deadline_ns = now + interval;
        } else {
            if (now < s_deadline_ns) {
                long long wait = s_deadline_ns - now;
                if (wait > MAX_HOLD_NS) wait = MAX_HOLD_NS;
                sleep_until_ns(now + wait);
                now = now_ns();
            }
            s_deadline_ns += interval;
        }
    } else {
        s_deadline_ns = 0;
        s_avg_work_ns = 0;
    }

    // measured *after* the optional sleep so that the period includes the pacing delay
    s_last_swap_ns = now;
}

// ---------------------------------------------------------------------------
// JNI  (com.movtery.zalithlauncher.feature.performance.VeryonNative)
// ---------------------------------------------------------------------------

JNIEXPORT void JNICALL
Java_com_movtery_zalithlauncher_feature_performance_VeryonNative_nativeConfigure(
        JNIEnv *env, jclass clazz, jboolean pacing, jfloat displayHz) {
    float hz = displayHz;
    if (hz < 24.f || hz > 240.f) hz = 60.f;
    atomic_store(&g_display_interval_ns, (long long) (NS_PER_SEC / hz));
    atomic_store(&g_pacing_enabled, pacing ? 1 : 0);
    LOGI("configure: pacing=%d displayHz=%.1f", pacing ? 1 : 0, hz);
}

JNIEXPORT jlong JNICALL
Java_com_movtery_zalithlauncher_feature_performance_VeryonNative_nativeGetAvgFrameTimeUs(
        JNIEnv *env, jclass clazz) {
    return (jlong) (atomic_load(&g_avg_frame_ns) / NS_PER_US);
}

JNIEXPORT jlong JNICALL
Java_com_movtery_zalithlauncher_feature_performance_VeryonNative_nativeTakeWorstFrameTimeUs(
        JNIEnv *env, jclass clazz) {
    return (jlong) (atomic_exchange(&g_worst_frame_ns, 0) / NS_PER_US);
}

JNIEXPORT jlong JNICALL
Java_com_movtery_zalithlauncher_feature_performance_VeryonNative_nativeGetFrameTotal(
        JNIEnv *env, jclass clazz) {
    return (jlong) atomic_load(&g_frame_total);
}
