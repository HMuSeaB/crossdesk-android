/*
 * @Author: DI JUNKUN
 * @Date: 2026-11-30
 * Copyright (c) 2026 by DI JUNKUN, All Rights Reserved.
 */

#ifndef _VIDEO_FRAME_RATES_H_
#define _VIDEO_FRAME_RATES_H_

#include <algorithm>
#include <array>
#include <cstdint>

namespace crossdesk {

<<<<<<< local-pro
// Pro: preference is user-selected again (default 1, quality-first); the
// upstream kAutomaticVideoPreference=2 (Balanced) hard-coding is removed.
=======
>>>>>>> upstream-new (v1.7.13-4-20261221)
inline constexpr std::array<int, 4> kVideoFrameRates{30, 60, 120, 144};

inline bool IsVideoFrameRate(int64_t fps) {
  return std::find(kVideoFrameRates.begin(), kVideoFrameRates.end(), fps) !=
         kVideoFrameRates.end();
}

}  // namespace crossdesk

#endif
