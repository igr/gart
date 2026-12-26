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

# The picture of a work, from its name or its path. For the recipes below.
[no-exit-message]
[positional-arguments]
_picture work:
    #!/usr/bin/env bash
    set -e
    if [ -f "$1" ]; then echo "$1"; exit; fi
    name="$(basename "$1" .png)"
    found="$(find arts -name "$name.png" -not -path '*/build/*')"
    if [ -z "$found" ] || [ "$(echo "$found" | wc -l)" -ne 1 ]; then
        near="$(find arts -iname "*$name*.png" -not -name '*_thumb.png' -not -path '*/build/*' | sort)"
        echo "not one picture called $name.png in arts. ${near:+give me the path, one of these?}" >&2
        echo "$near" >&2
        exit 1
    fi
    echo "$found"

# Makes an Instagram reel of a work from its picture: just reel cogs. Keys go after it: just reel cogs move=sand seed=7
[positional-arguments]
reel work *keys:
    #!/usr/bin/env bash
    set -e
    img="$(just _picture "$1")"
    shift
    # a new seed every time, so no two reels move the same. seed=7 in the keys wins, it comes later
    keys=("-Dseed=$(( RANDOM % 9999 + 1 ))")
    for key in "$@"; do keys+=("-D$key"); done
    ./gradlew :media:classes :media:writeClasspath -q
    java @media/build/classpath.txt -Djava.awt.headless=true "-Dimg=$img" "${keys[@]}" reel.ReelKt

# Hangs a work on a wall, at its real size, to post it: just promo tower02 shows it in all the rooms, just promo tower02 room=brutalist makes the pictures
[positional-arguments]
promo work *keys:
    #!/usr/bin/env bash
    set -e
    img="$(just _picture "$1")"
    shift
    keys=()
    for key in "$@"; do keys+=("-D$key"); done
    ./gradlew :media:classes :media:writeClasspath -q
    java @media/build/classpath.txt -Djava.awt.headless=true "-Dimg=$img" "${keys[@]}" promo.PromoKt

# Dev session: continuous compile + classloader-based hot restart.
mod dev 'just/dev.just'

# Print renders: the print sweeps that have no output yet.
mod print 'just/print.just'

# Square prints in the shop: hidden products on gart.work.
mod shop 'just/shop.just'
