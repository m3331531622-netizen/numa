package com.numa.study.ui

import org.junit.Assert.*
import org.junit.Test
import com.numa.study.data.Practice

class CardFilterTest {
    private val draw = Practice("1", "note", 10)
    private val done = draw.copy(reviewedAt = 20)

    @Test fun drawAndReviewAreSeparate() {
        assertTrue(CardFilter.NEW.accepts(emptyList()))
        assertFalse(CardFilter.NEW.accepts(listOf(draw)))
        assertTrue(CardFilter.WAITING.accepts(listOf(draw)))
        assertFalse(CardFilter.ONCE.accepts(listOf(draw)))
        assertTrue(CardFilter.DRAWN_ONCE.accepts(listOf(done)))
        assertFalse(CardFilter.WAITING.accepts(listOf(done)))
    }

    @Test fun repeatedDrawDoesNotCountAsAnotherReview() {
        val second = draw.copy(id = "2", drawnAt = 30)
        assertTrue(CardFilter.ONCE.accepts(listOf(done, second)))
        assertFalse(CardFilter.DRAWN_ONCE.accepts(listOf(done, second)))
        assertTrue(CardFilter.MORE.accepts(listOf(done, second.copy(reviewedAt = 40))))
    }
}
