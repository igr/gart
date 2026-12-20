package dev.oblac.gart.whfast

/**
 *   | File                          | Description                                            |
 *   |-------------------------------|--------------------------------------------------------|
 *   | whfast/NBodySystem2D.kt       | High-level simulation manager                          |
 *   | whfast/Track.kt               | The way of the bodies, for dust to follow              |
 *   | whfast/Grain.kt               | One grain of dust in doubles, and its exact orbit      |
 *   | whfast/WHIntegrator2D.kt      | WHFAST integrator with DKD/KDK schemes, on plain bodies |
 *   | whfast/Orbits.kt              | The steps themselves, in doubles (internal)            |
 *   | whfast/Body2D.kt              | Celestial body with position, velocity, mass           |
 *   | whfast/OrbitalElements2D.kt   | Keplerian orbital elements (a, e, ω, M, μ, direction)  |
 *   | whfast/KeplerSolver.kt        | Newton-Raphson solver for Kepler's equation            |
 *   | whfast/CoordinateTransform.kt | Cartesian ↔ orbital element conversions, Jacobi coords |
 *
 *   Key Features
 *
 *   - Symplectic integration - the energy error stays small and does not grow, however long it runs
 *   - Two schemes: Drift-Kick-Drift (DKD) and Kick-Drift-Kick (KDK)
 *   - Analytical Kepler drift - solves 2-body problem exactly, for ellipses and hyperbolas, both directions
 *   - Runs back in time with a negative step
 *   - Dust: massless grains, as many as you like, each one on its own
 *   - Conservation tracking - energy, angular momentum, center of mass
 *
 */
