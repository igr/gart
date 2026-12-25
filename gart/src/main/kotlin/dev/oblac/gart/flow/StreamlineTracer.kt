@file:Suppress("DEPRECATION")

package dev.oblac.gart.flow

import dev.oblac.gart.Dimension
import dev.oblac.gart.gfx.isInside
import dev.oblac.gart.gfx.toPath
import dev.oblac.gart.hashgrid.HashGrid
import dev.oblac.gart.math.rndf
import org.jetbrains.skia.Path
import org.jetbrains.skia.Point
import kotlin.random.Random

/**
 * Streamline tracer using HashGrid for spatial indexing.
 * Generates streamlines by following the flow field and seeding new streamlines at regular intervals.
 * This approach creates a dense and visually appealing flow pattern while ensuring streamlines are well-spaced.
 * I used a paper: "Creating evenly-spaced Streamlines of Arbitrary Density" by Bruno Jobard and Wilfred Lefer.
 * https://web.cs.ucdavis.edu/~ma/SIGGRAPH02/course23/notes/papers/Jobard.pdf
 *
 * @param d canvas dimension
 * @param flowField the flow field that defines the vector direction at each point
 * @param dSep separation distance between streamlines; larger values produce sparser output
 * @param maxSteps maximum number of integration steps per streamline direction (forward/backward)
 * @param seedInterval how often (in steps) to generate perpendicular seed candidates for new streamlines
 * @param rnd picks where the lines start. Pass a seeded one to get the same lines in every run
 */
@Deprecated("Use flow2.VectorField.streamlines.")
class StreamlineTracer(
    private val d: Dimension,
    private val flowField: FlowField,
    private val dSep: Float = D_SEP,
    private val maxSteps: Int = MAX_STEPS,
    private val seedInterval: Int = SEED_INTERVAL,
    private val rnd: Random = Random,
) {
    companion object {
        const val D_SEP = 18f
        const val STEP_SIZE = 1f
        const val MAX_STEPS = 300
        const val SEED_INTERVAL = 4
    }

    private val grid = HashGrid(dSep)
    private val seedQueue = ArrayDeque<Point>()
    private var streamlineId = 0

    fun trace(): List<Path> {
        val paths = mutableListOf<Path>()
        seedQueue.addLast(Point(rnd.rndf(0f, d.wf), rnd.rndf(0f, d.hf)))

        while (seedQueue.isNotEmpty()) {
            val seed = seedQueue.removeAt(rnd.nextInt(seedQueue.size))

            if (!grid.isFree(seed)) continue
            if (!seed.isInside(d)) continue

            streamlineId++
            val owner = streamlineId

            val forwardPath = traceStreamline(seed, forward = true, owner = owner)
            val backwardPath = traceStreamline(seed, forward = false, owner = owner)

            // merge into single path: reverse backward + forward
            val allPoints = backwardPath.reversed() + forwardPath.drop(1)
            if (allPoints.size >= 2) {
                paths.add(allPoints.toPath())
            }
        }

        return paths
    }

    private fun traceStreamline(
        seed: Point,
        forward: Boolean,
        owner: Int
    ): List<Point> {
        val ignore = setOf(owner)
        var current = seed
        grid.insert(current, owner)

        val points = mutableListOf(current)

        for (step in 0 until maxSteps) {
            if (!current.isInside(d)) break

            val flow = flowField[current]
            val vec = flow(current)

            val next = if (forward) {
                Point(current.x + vec.x, current.y + vec.y)
            } else {
                Point(current.x - vec.x, current.y - vec.y)
            }

            if (!next.isInside(d)) break
            if (!isFreeAsBefore(next, ignore)) break

            points.add(next)
            grid.insert(next, owner)

            if (step % seedInterval == 0) {
                val perpScale = dSep / STEP_SIZE
                val leftSeed = Point(next.x - vec.y * perpScale, next.y + vec.x * perpScale)
                val rightSeed = Point(next.x + vec.y * perpScale, next.y - vec.x * perpScale)

                if (leftSeed.isInside(d)) seedQueue.addLast(leftSeed)
                if (rightSeed.isInside(d)) seedQueue.addLast(rightSeed)
            }

            current = next
        }

        return points
    }

    // HashGrid.isFree used to skip the cells around when the own cell held only this line's
    // points, so a line was checked against the others only as it entered a new cell. that leak
    // is the look of this tracer: with the fixed test the lines get shorter and holes open up
    private fun isFreeAsBefore(p: Point, ignore: Set<Any>): Boolean {
        val own = grid.cell(p) ?: return grid.isFree(p, ignore)
        return own.points.all { it.second != null && it.second in ignore }
    }
}
