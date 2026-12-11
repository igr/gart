package dev.oblac.gart.math

/**
 * The Fibonacci numbers 1, 1, 2, 3, 5, 8... The sequence ends at 1836311903, the last one an `Int` holds.
 *
 * The seeds of a sunflower head that touch each other are a Fibonacci number of seeds apart.
 * For the numbers without the double 1: `fibonacci().drop(1)`.
 */
fun fibonacci(): Sequence<Int> = sequence {
    var a = 1
    var b = 1
    while (a > 0) { // the sum past the last one overflows to a negative number
        yield(a)
        val next = a + b
        a = b
        b = next
    }
}
