pluginManagement {
    val kotlinVersion: String by settings
    plugins {
        id("org.jetbrains.kotlin.jvm") version kotlinVersion
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include("gart")
include("gart-box2d")

include("example")
include("media")

include("work")

include("arts")
include("arts:plasma")
include("arts:circledots")
include("arts:joydiv")
include("arts:skyscraper")
include("arts:falllines")
include("arts:kaleiircle")
include("arts:ticktiletock")
include("arts:bubbles")
include("arts:lettero")
include("arts:palecircles")
include("arts:lissajous")
include("arts:harmongraph")
include("arts:flowforce")
include("arts:rects")
include("arts:metro")
include("arts:cotton")
include("arts:igor")
include("arts:rectapart")
include("arts:legoo")
include("arts:stripes")
include("arts:sea")
include("arts:sun")
include("arts:hills")
include("arts:rotoro")
include("arts:alien")
include("arts:rayz")
include("arts:z")
include("arts:spirograph")
include("arts:sf")
include("arts:monet")
include("arts:lines")
include("arts:cell")
include("arts:pixelmania")
include("arts:rule")
include("arts:sixsix")
include("arts:shad")
include("arts:neuromancer")
include("arts:orbitr")
include("arts:fluid")
include("arts:td")
include("arts:mathy")
include("arts:unmath")
include("arts:layers")
include("arts:clouds")
include("arts:retro")
include("arts:mimic")
