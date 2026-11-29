_default:
  @just --list

# Cleans the project.
clean:
    ./gradlew clean

# Builds the project.
build:
    ./gradlew build

# Runs the tests.
test:
    ./gradlew test

## Runs the hot reload for Kotlin files.
#hotreload:
#    ./gradlew compileKotlin --continuous -Dorg.gradle.continuous.quietperiod=100

# Make NEW thumbnails (restores git state!).
[group('docs')]
thumbs:
    fd -g '*.png' arts/* -x magick {} -thumbnail 240x240 -unsharp 0x0.75+0.75+0.008 {.}_thumb.png
    rm arts/z/etc/*_thumb.png
    git restore .

# Generates README file.
[group('docs')]
readme:
    ./gradlew :example:run

# Dev session: continuous compile + classloader-based hot restart.
mod dev 'just/dev.just'

# Print renders: the print sweeps that have no output yet.
mod print 'just/print.just'
