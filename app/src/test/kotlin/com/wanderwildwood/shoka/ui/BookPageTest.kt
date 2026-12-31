package com.wanderwildwood.shoka.ui

import com.wanderwildwood.shoka.Book
import com.wanderwildwood.shoka.Status
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPageTest {
    @Test
    fun aBookOpensOnItsPage() {
        assertFalse(opensOnFields(Book(id = 1, title = "Emma", status = Status.FOUND)))
        assertFalse(opensOnFields(Book(id = 1, status = Status.LOOKING)))
        assertFalse(opensOnFields(Book(id = 1, title = "Emma", status = Status.NOT_FOUND)))
    }

    @Test
    fun aBookToBeFilledInOpensOnItsFields() {
        assertTrue(opensOnFields(Book(id = 1, status = Status.NOT_FOUND)))
    }
}
