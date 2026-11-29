/*
 * Filename: practice/FeedbackPolicy.kt
 * Created on: December 1, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.practice

import com.luk3rr.mind.core.clock.StudyDay
import com.luk3rr.mind.core.clock.TzOffset
import com.luk3rr.mind.core.contract.FeedbackMode
import com.luk3rr.mind.core.fsrs.Iso

/** When the feedback of one answer becomes visible and whether the student already saw it. */
internal data class FeedbackRelease(
    /** `null` while the feedback waits for the end of the block. */
    val releaseAt: String?,
    /** True when the feedback is shown together with the answer. */
    val seen: Boolean,
)

/**
 * Decides, for an answer given at [answeredAtMs], when its feedback becomes visible. Immediate feedback is shown with
 * the answer; the end-of-block feedback waits until the block is released; the next-day feedback is released when the
 * study day turns over (at 4:00 local time).
 */
internal fun releaseFor(mode: FeedbackMode, answeredAtMs: Long, tz: TzOffset): FeedbackRelease = when (mode) {
    FeedbackMode.IMMEDIATE -> FeedbackRelease(Iso.format(answeredAtMs), seen = true)
    FeedbackMode.BLOCK -> FeedbackRelease(null, seen = false)
    FeedbackMode.NEXT_DAY -> FeedbackRelease(Iso.format(StudyDay.end(answeredAtMs, tz)), seen = false)
}
