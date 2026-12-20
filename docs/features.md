# Gart Features

There is really **a lot of features**, and I'm not sure how to organize them, but here's an attempt at categorization:

## Core Framework

- Gart — Factory/entry point (Gart.of("name", w, h))
- Gartvas — Canvas wrapper (Skia Surface)
- Gartmap — Bitmap-backed canvas with raw pixel access
- GartSnapshot — State capture, freeze/replay, saveImage
- Window / WindowView — Swing display with keyboard/mouse handlers
- Movie — MP4/GIF video recording (FFmpeg + GifSequenceWriter)
- Frames — Frame timing, FPS control
- Sprite — Image with chainable transforms (rotate, translate, scale, flip)
- DrawFrame / Drawing — Functional draw interface and abstract base class for rendering

## Color

- Color spaces: RGBA, HSL, HSV, HSI, LAB, LCH, OKLAB, OKLCH, CMYK
- Palettes: 258 cool + 15 mix + 112 colormaps (Carto, CET, ColorBrewer, Matplotlib, Ocean, Plotly, Tableau, etc.)
- Named colors: CssColors, NipponColors, RetroColors, MidCenturyColors, CyanotypeColors, BwColors
- Functions: blendColors, lerpColor, lerpColors, lerpColorsOklch, colorDistance, colorMatrix, toFillPaint, toStrokePaint
- PaletteGenerator — Dynamic palette generation
- NoiseColor — Noise-driven color generation

## Geometry & Graphics

- Primitives: Point, Line, DLine, Circle, Triangle, Poly4, Rect, GridRect, RectIsometric
- DLine — Parametric line (point + direction), perpendicular, pointFromStart/End
- Collections: Points, PointsTrail
- Intersections: line-line, line-circle, dline-line, segment-circle (line of sight), point-to-segment distance and nearest point
- Signed distance: sdRoundBox (box with a radius per corner), sdEllipsoid (3D)
- Drawing: drawCircle, drawLine, drawPoly4, drawTriangle, drawRotatedRect, drawPointsAsCircles, fatLine, n-gon, arc, ring, spiral, wave, grid, border, moon, tree, human
- Paint helpers: strokeOf, fillOf, hatchPaint, dashPaint
- Path utilities: pathOf, closedPathOf, toQuadPath, toPath, toClosedPath, pointsOn (with easing), combinePathsWithOp (boolean ops), deformPath, pathOutline
- Point operations: randomPoint, moveTowards, rotate, isCloseTo, isInside, dot product, operator overloads
- Easing functions: Linear, Quad, Cubic, Quart, Sine, Expo, Circ, Back, Elastic, Bounce (In/Out/InOut)
- Knot — Control points for wave/curve deformation

## Math & Vectors

- Vectors: Vector2/3/4, Vec2 (with dot, cross, rotation, normalization, angle), Vec3 (dot, cross, rotateX/Y/Z, perpendicular/basis), Matrix2, Matrix3
- Complex numbers: Complex, ComplexField, ComplexPolynomial, transcendental functions
- Curves: Lissajous, GaussianFunction
- Utilities: clamp, map, lerp, smoothstep, smin/smax, frac, mod, distance, primes, fastSqrt, stdev
- Henyey-Greenstein phase, for light through haze
- Grid3 — a 3D grid of floats with trilinear lookup
- Angles: Radians, Degrees with trig functions, middleAngle, degToRad
- Polar coordinates, affine transforms, tangent calculations
- Precalculated trig tables: MathCos, MathSin, MathPrecalcTable
- Z-function iteration for fractals (zfunc, ZFuncResult, Convergence)
- Binary entropy function

## Noise & Sampling

- Noise: Perlin, multi-octave PerlinNoise, SimplexNoise, OpenSimplexNoise, FBM, Worley (3D cellular)
- Sampling: Halton sequence, Poisson disk sampling
- Pixel sampling: sampleNearest, sampleBilinear with SampleMode (CLAMP, TILE, BACKGROUND)

## Curve Smoothing

- B-spline, Cardinal spline, Catmull-Rom spline, Chaikin, quadratic smoothing

## Brush Strokes

- Brush — stamped strokes along a Path (drawBrush): weight, scatter, sharpness, grain, opacity, spacing
- Tips: Dots, Spray, Marker, Image stamp, Custom draw — with NONE/NATURAL/RANDOM rotation
- Pressure: simulated Bell profile (randomized per stroke), custom Curve, Flat
- Brushes — stock presets: pen, rotring, pencil2B/HB/2H, colorPencil, pastel, crayon, charcoal, spray, marker, hatch
- Wobble — fields that bend strokes off the path: hand tremor, curved (simplex), waves
- Hatching: Hatch, hatchLines, drawBrushHatch — spacing gradient, jitter, overshoot, holes handled
- Watercolor — layered washes with bleeding edges, granulation, darkened rim (drawWatercolor)

## Marbling

- Marbling — a bath as an ordered list of invertible ops: drop, tine, stroke, comb (straight or wavy), whirl, vortex, wave, shift, custom
- Raster: colorAt / render(pixels, aa) walk the history backwards per pixel — exact at any size, banded across cores
- Ink — the bath before anything lands: Ink.flat(color), or Ink.image(pixels) so a finished render gets raked
- Vector: contours(step) — every drop's rim carried forward as a closed Path, refined adaptively, in placement order
- map / unmap — where a point of paint went, where it came from

## Physics & Simulation

- Attractors (18): Lorenz, Lorenz84, Clifford, Rossler, Duffing, Thomas, Chen, Sprott, Langford-Aizawa, Halvorsen,
  Rabinovitch-Fabrikant, Dadras, Four-Wing, Symmetric Icon, Three-Scroll, Cubic, Quadratic, Peter de Jong
- N-body: BarnesHut simulation, QuadTree, GravityParticles (10^6+)
- Orbital mechanics (WHFast): Wisdom-Holman integrator for planets round a star, also back in time; dust that follows them, millions of grains on all cores; Kepler solver, orbital elements
- Fluid dynamics: Navier-Stokes solver, Lattice Boltzmann, FluidSolver with particle rendering
- Cellular automata: Elementary rules, Belousov-Zhabotinsky reaction
- Reaction-diffusion (continuous): Gray-Scott, FitzHugh-Nagumo, Belousov-Zhabotinsky continuous, with 5-stop gradient coloring
- Flow fields (`flow2`): VectorField (angles, curl, vortex; baked grids with bilinear reads), Euler/RK2/RK4 tracing by direction or velocity, moving point crowds, evenly-spaced streamlines with per-point clearance for tapering, smear (line integral convolution: noise or any grid smeared along the flow, a grain like silk or brushed metal), debug arrows (old `flow` package deprecated)
- Particles: Particle system, Gravitron
- Box2D integration (gart-box2d module): JBox2D rigid body and particle physics, createContainer, World.particles()

## Spatial & Triangulation

- Delaunay triangulation (Mapbox Delaunator port)
- Voronoi diagrams
- HashGrid — Spatial hash for fast neighbor queries
- Circle packing — CirclePacker
- Multigrid — tilings that never repeat (Penrose, eight pointed stars, any number of line sets from 3 up) as a list of rhombs
- Jump Flooding Algorithm — Distance fields, outlinePath, marching squares contour tracing

## Stippling

- stippleDots — Dot-based dithering with configurable cell size and gap
- stippleVoronoi — Weighted Voronoi stippling using Lloyd relaxation
- stippleWangTile — Wang Tile-based recursive stippling for blue noise generation
- NoisyDotDensity, VoronoiStippling, WangTile/WangTileSet

## Pixel Processing

- Filters: Gaussian blur, motion blur, grayscale, liquify, moire, pixel sorting, flood fill, scaling
- Advanced filters: uniformFilter, laplacianFilter, maximumFilter, minimumFilter, adaptiveMedianFilter, PadMode (REFLECT, WRAP)
- Dithering: Floyd-Steinberg, Bayer (2x2-8x8), Atkinson, Burkes, Jarvis-Judice-Ninke, Sierra, Stucki, Threshold, WhiteNoise, ShiauFan, Marcu, Fedoseev, Ostromoukhov, ZhangPang, ZhouFang, WongAllebach, EntropyConstrained, VisualDifference, ContrastAware, BlueNoise, ErrorDiffusionSerpentine, ErrorDiffusionModulated
- Contour lines: contours — the lines of equal value in any grid (reaction-diffusion, physarum, noise) as complete paths, to stroke with a brush, fill or hatch
- Halftone: CMYK separation, configurable screening
- Conformal warp — Log-polar ring mapping using complex plane transformations with bilinear interpolation

## Shaders & Effects

- Shaders: neuro, marbled texture, noise grain, risograph, sketching paper
- Pixader — CPU pixel shader (shader-like per-pixel computation)
- FX: blur, borderize, pixelate, scale
- Glass/refraction: glassBall, glassPath
- Ray tracing: Ray, Mirror, traceRayWithReflections

## 3D Graphics

- Perspective: block3d (two-point perspective)
- Scene rendering: Scene, Camera, LightSource, ZBuffer (per-pixel depth buffer)
- Ray casting: RayMesh, MeshTree (box tree over a mesh), Lens (pinhole, stereographic) with Scene.renderLens
- Meshes: cube, box, sphere (UV), Face/Mesh primitives, 3D rotation matrices

## Generators

- Spirograph, harmonograph, midpoint displacement (terrain)
- Möbius maps: mobiusLace (a disc of circles that touch, in spirals and rosettes, one for each fraction), mobiusLine (one closed, endlessly curled line from two complex numbers)

## Hot Reload

- GartLauncher — Classloader-based hot restart: watches `.class` files, re-invokes `main()` with a fresh
  `URLClassLoader` while reusing the existing Swing window (no flicker). Started with
  `just dev run <module> <main-class>` or a per-piece shortcut like `just dev unda`, see [Hot Reload](hotreload.md)

## Utilities

- Font loading, text rendering
- Image conversion, resource loading
- Array/list/loop/range/sequence helpers (countSequence, forSequence, repeatSequence)
- Stopwatch / timed for the progress prints in main
