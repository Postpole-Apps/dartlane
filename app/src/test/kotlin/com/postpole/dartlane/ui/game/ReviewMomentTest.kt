package com.postpole.dartlane.ui.game

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewMomentTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private suspend fun kotlinx.coroutines.test.TestScope.clear(
        level: Int,
        review: FakeReview,
        alreadyCleared: Set<Int> = emptySet(),
    ): GameViewModel {
        val vm = newGameViewModel(level = level, progress = FakeProgress(alreadyCleared), review = review)
        advanceUntilIdle()
        listOf(3, 2, 1, 4).forEach { vm.onTap(it) }
        advanceUntilIdle()
        assertTrue(vm.state.value!!.cleared)
        return vm
    }

    @Test fun firstClearOfLevel14_doesNotCountAsAPositiveAction() = runTest(dispatcher) {
        val review = FakeReview(answer = true)
        val vm = clear(14, review)
        assertEquals(0, review.calls.size)
        assertFalse(vm.state.value!!.reviewRequested)
    }

    @Test fun firstClearOfLevel15_countsAndRequestsTheReviewOnTheCard() = runTest(dispatcher) {
        val review = FakeReview(answer = true)
        val vm = clear(15, review)
        assertEquals(1, review.calls.size)
        assertTrue(vm.state.value!!.reviewRequested)
        vm.onReviewHandled()
        assertFalse(vm.state.value!!.reviewRequested)
    }

    @Test fun firstClearOfLevel15_whenThePolicySaysNo_requestsNothing() = runTest(dispatcher) {
        val review = FakeReview(answer = false)
        val vm = clear(15, review)
        assertEquals(1, review.calls.size)
        assertFalse(vm.state.value!!.reviewRequested)
    }

    @Test fun replayOfLevel15_doesNotCount() = runTest(dispatcher) {
        val review = FakeReview(answer = true)
        val vm = clear(15, review, alreadyCleared = setOf(15))
        assertEquals(0, review.calls.size)
        assertFalse(vm.state.value!!.reviewRequested)
    }
}
