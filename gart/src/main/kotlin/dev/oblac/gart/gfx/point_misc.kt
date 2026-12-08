package dev.oblac.gart.gfx

import dev.oblac.gart.Dimension
import dev.oblac.gart.angle.Radians
import dev.oblac.gart.math.dist
import dev.oblac.gart.math.distSquared
import dev.oblac.gart.math.rndf
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.math.atan2

fun Point.isInside(dimension: Dimension) =
    ((x >= 0f) && (x < dimension.w)) && ((y >= 0f) && (y < dimension.h))

fun Point.ifInside(dimension: Dimension): Point? = if (isInside(dimension)) this else null

fun Point.isInside(rect: Rect) =
    ((x >= rect.left) && (x < rect.right)) && ((y >= rect.top) && (y < rect.bottom))

fun Point.isInside(triangle: Triangle) =
    triangle.contains(this)

fun Point.offset(vec: Vec2) = this.offset(vec.x, vec.y)

/**
 * Returns the vector from this point to [p].
 */
fun Point.vecTo(p: Point): Vec2 = Vec2(p.x - x, p.y - y)

/**
 * Returns the direction from this point to [p], as an angle from the positive x-axis.
 * It is in `-PI..PI`. On screen, where y goes down, a positive angle turns clockwise.
 */
fun Point.angleTo(p: Point): Radians = Radians(atan2(p.y - y, p.x - x))

fun Point.fromCenter(d: Dimension, fl: Float = 1f): Point {
    val x = d.cx + x * fl
    val y = d.cy + y * fl
    return Point(x, y)
}

/**
 * Returns the distance between two points.
 * @see dist
 */
fun Point.distanceTo(p: Point) = dist(this, p)
fun Point.squaredDistanceTo(p: Point) = distSquared(this, p)

/**
 * Returns the point between two points.
 */
fun pointBetween(p1: Point, p2: Point): Point {
    val x = (p1.x + p2.x) / 2
    val y = (p1.y + p2.y) / 2
    return Point(x, y)
}

fun randomPointBetween(p1: Point, p2: Point): Point {
    if (p1.x != p2.x) {
        val slope = (p2.y - p1.y) / (p2.x - p1.x)
        val rndf = rndf(0f, 1f)
        val x = p1.x + rndf * (p2.x - p1.x)
        val y = slope * (x - p1.x) + p1.y
        return Point(x, y)
    }
    return Point(p1.x, rndf(p1.y, p2.y))
}

fun isCollinear(point1: Point, point2: Point, point3: Point) =
    (point2.x - point1.x) * (point3.y - point1.y) == (point2.y - point1.y) * (point3.x - point1.x)
