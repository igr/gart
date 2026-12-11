package dev.oblac.gart.math

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class FibonacciTest {

    @Test
    fun startsWithTheDoubleOne() {
        assertEquals(listOf(1, 1, 2, 3, 5, 8, 13, 21, 34, 55), fibonacci().take(10).toList())
    }

    @Test
    fun endsAtTheLastOneAnIntHolds() {
        val all = fibonacci().toList()
        assertEquals(46, all.size)
        assertEquals(1836311903, all.last())
    }
}
