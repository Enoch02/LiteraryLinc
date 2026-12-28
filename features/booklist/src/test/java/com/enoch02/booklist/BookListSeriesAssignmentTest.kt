package com.enoch02.booklist

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BookListSeriesAssignmentTest {

    @Test
    fun returnsSuccessWhenBlockCompletes() = runBlocking {
        var ran = false

        val result = runBooklistSeriesAssignment { ran = true }

        assertTrue(result.isSuccess)
        assertTrue(ran)
    }

    @Test
    fun returnsFailureWithoutThrowing() = runBlocking {
        val failure = IllegalStateException("database unavailable")

        val result = runBooklistSeriesAssignment { throw failure }

        assertTrue(result.isFailure)
        assertSame(failure, result.exceptionOrNull())
    }

    @Test
    fun rethrowsCancellation() = runBlocking {
        val cancellation = CancellationException("cancelled")
        var thrown: CancellationException? = null

        try {
            runBooklistSeriesAssignment { throw cancellation }
        } catch (e: CancellationException) {
            thrown = e
        }

        assertSame(cancellation, thrown)
    }
}
