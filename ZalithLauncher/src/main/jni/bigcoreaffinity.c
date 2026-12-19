//
// Created by maks on 19.06.2023.
// Reworked for Veryon Launcher: pins to *all* performance cores instead of a single one.
//

#define _GNU_SOURCE // we are GNU GPLv3

#include <linux/limits.h>
#include <unistd.h>
#include <stdio.h>
#include <fcntl.h>
#include <stdlib.h>
#include <sched.h>
#include <string.h>
#include <errno.h>
#include <android/log.h>
#include "veryon_perf.h"

#define FREQ_MAX 64
#define MAX_CPUS 32
#define LOG_TAG "VeryonAffinity"

static long read_max_freq_khz(unsigned int cpu) {
    char path[PATH_MAX];
    char buf[FREQ_MAX];
    snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%u/cpufreq/cpuinfo_max_freq", cpu);
    int fd = open(path, O_RDONLY);
    if (fd == -1) return -1;
    ssize_t n = read(fd, buf, FREQ_MAX - 1);
    close(fd);
    if (n <= 0) return -1;
    buf[n] = 0;
    return strtol(buf, NULL, 10);
}

/**
 * Selects every core whose max frequency is at least 70% of the fastest core
 * (prime + performance cluster on big.LITTLE / tri-cluster SoCs) and pins the
 * calling thread to them. Threads created afterwards inherit the mask.
 * Does nothing on symmetric CPUs.
 */
void bigcore_set_affinity(void) {
    long freqs[MAX_CPUS];
    unsigned int count = 0;
    long max_freq = 0, min_freq = 0;

    for (; count < MAX_CPUS; count++) {
        long f = read_max_freq_khz(count);
        if (f < 0) break;
        freqs[count] = f;
        if (f > max_freq) max_freq = f;
        if (min_freq == 0 || f < min_freq) min_freq = f;
    }

    if (count == 0 || max_freq == 0) {
        __android_log_print(ANDROID_LOG_WARN, LOG_TAG, "cannot read CPU frequencies, affinity unchanged");
        return;
    }
    if (max_freq == min_freq) {
        __android_log_print(ANDROID_LOG_INFO, LOG_TAG, "symmetric CPU, affinity unchanged");
        return;
    }

    long threshold = (max_freq * 70) / 100;
    cpu_set_t set;
    CPU_ZERO(&set);
    unsigned int selected = 0;
    for (unsigned int i = 0; i < count; i++) {
        if (freqs[i] >= threshold) {
            CPU_SET(i, &set);
            selected++;
        }
    }
    if (selected == 0 || selected == count) return;

    if (sched_setaffinity(0, sizeof(set), &set) != 0) {
        __android_log_print(ANDROID_LOG_WARN, LOG_TAG, "sched_setaffinity failed: %s", strerror(errno));
        printf("bigcore: setting affinity failed: %s\n", strerror(errno));
    } else {
        __android_log_print(ANDROID_LOG_INFO, LOG_TAG,
                            "pinned to %u of %u cores (>= %ld kHz)", selected, count, threshold);
        printf("bigcore: pinned to %u of %u cores\n", selected, count);
    }
}
