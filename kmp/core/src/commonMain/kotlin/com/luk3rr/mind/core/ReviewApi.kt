/*
 * Filename: ReviewApi.kt
 * Created on: November 30, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core

import com.luk3rr.mind.core.contract.BulkInput
import com.luk3rr.mind.core.contract.BulkResult
import com.luk3rr.mind.core.contract.DiscardedFlag
import com.luk3rr.mind.core.contract.RestoredStatus
import com.luk3rr.mind.core.contract.Result
import com.luk3rr.mind.core.contract.ReviewDetail
import com.luk3rr.mind.core.contract.ReviewEditInput
import com.luk3rr.mind.core.contract.ReviewIdsInput
import com.luk3rr.mind.core.contract.ReviewItem
import com.luk3rr.mind.core.contract.ReviewItemInput
import com.luk3rr.mind.core.contract.ReviewList
import com.luk3rr.mind.core.contract.ReviewListInput
import com.luk3rr.mind.core.contract.ReviewResult
import com.luk3rr.mind.core.contract.ReviewRunInput
import com.luk3rr.mind.core.contract.RunList
import com.luk3rr.mind.core.contract.WorkspaceOnlyInput
import com.luk3rr.mind.core.images.ImageService
import com.luk3rr.mind.core.review.ReviewService

/** The review channels: `review:*` and `items:bulk`. */
interface ReviewApi {
    /** `generation:list`: the generations that can be reviewed. */
    suspend fun generations(input: WorkspaceOnlyInput): Result<RunList>

    suspend fun list(input: ReviewListInput): Result<ReviewList>

    suspend fun get(input: ReviewItemInput): Result<ReviewDetail>

    suspend fun approve(input: ReviewIdsInput): Result<ReviewResult>

    suspend fun discard(input: ReviewIdsInput): Result<ReviewResult>

    suspend fun approveAll(input: ReviewRunInput): Result<ReviewResult>

    suspend fun edit(input: ReviewEditInput): Result<ReviewItem>

    suspend fun discardApproved(input: ReviewItemInput): Result<DiscardedFlag>

    suspend fun restore(input: ReviewItemInput): Result<RestoredStatus>

    suspend fun bulk(input: BulkInput): Result<BulkResult>
}

/** The review channels over the open workspaces. */
internal class ReviewApiImpl(private val stores: OpenWorkspaces, nowMs: () -> Long, pictures: ImageService) :
    ReviewApi {
    private val review = ReviewService(nowMs, pictures)

    override suspend fun generations(input: WorkspaceOnlyInput) =
        stores.reading(input.workspaceId) { Result.Ok(review.runs(it)) }

    override suspend fun list(input: ReviewListInput) = stores.reading(input.workspaceId) { review.list(it, input) }

    override suspend fun get(input: ReviewItemInput) = stores.reading(input.workspaceId) {
        review.get(it, input.itemId)
    }

    override suspend fun approve(input: ReviewIdsInput) =
        stores.writing(input.workspaceId) { Result.Ok(review.review(it, input.ids, emptyList())) }

    override suspend fun discard(input: ReviewIdsInput) =
        stores.writing(input.workspaceId) { Result.Ok(review.review(it, emptyList(), input.ids)) }

    override suspend fun approveAll(input: ReviewRunInput) =
        stores.writing(input.workspaceId) { Result.Ok(review.approveAll(it, input.runId)) }

    override suspend fun edit(input: ReviewEditInput) = stores.writing(input.workspaceId) { review.edit(it, input) }

    override suspend fun discardApproved(input: ReviewItemInput) =
        stores.writing(input.workspaceId) { review.discardApproved(it, input.itemId) }

    override suspend fun restore(input: ReviewItemInput) =
        stores.writing(input.workspaceId) { review.restore(it, input.itemId) }

    override suspend fun bulk(input: BulkInput) =
        stores.writing(input.workspaceId) { Result.Ok(review.bulk(it, input.ids, input.action, input.topic)) }
}
