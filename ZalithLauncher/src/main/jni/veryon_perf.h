//
// Veryon Launcher - native performance helpers
// (frame pacing, frame statistics, performance-core affinity)
//
#ifndef VERYON_PERF_H
#define VERYON_PERF_H

#include <stdbool.h>

/** Called from the swap-buffers hook right before the frame is presented. */
void veryon_on_swap_begin(void);

/** Pins the calling thread (and threads it creates afterwards) to the performance cores. */
void bigcore_set_affinity(void);

#endif //VERYON_PERF_H
