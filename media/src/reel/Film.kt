package reel

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

// every frame goes straight down the pipe. Movie keeps them all, and a whole reel of these is 2.8 GB.
// the bt709 part is for the colors, without it the player has to guess them
internal fun film(file: File, frames: Int, fps: Int, frame: (Int) -> IntArray) {
    val ffmpeg = ProcessBuilder(
        "ffmpeg", "-y", "-loglevel", "error",
        "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "${W}x$H", "-r", "$fps", "-i", "-",
        "-vf", "scale=in_range=full:out_range=tv:out_color_matrix=bt709:flags=accurate_rnd+full_chroma_int,format=yuv420p",
        "-color_primaries", "bt709", "-color_trc", "bt709", "-colorspace", "bt709", "-color_range", "tv",
        "-c:v", "libx264", "-preset", "medium", "-crf", "16", "-movflags", "+faststart",
        file.path,
    ).redirectError(ProcessBuilder.Redirect.INHERIT).start()

    val bytes = ByteBuffer.allocate(W * H * 4).order(ByteOrder.LITTLE_ENDIAN)
    ffmpeg.outputStream.use { pipe ->
        for (i in 0 until frames) {
            bytes.asIntBuffer().put(frame(i))
            pipe.write(bytes.array())
            if (i % 15 == 0) print("${i * 100 / frames}% \r")
        }
    }
    check(ffmpeg.waitFor() == 0) { "ffmpeg did not finish, see above" }
}
