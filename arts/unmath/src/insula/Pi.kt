package insula

import java.io.File

internal val root = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
    .first { it.resolve("gradlew").isFile }

internal fun piDigits(): ByteArray {
    val module = root.resolve("arts").resolve("unmath")
    val file = module.resolve("build").resolve("insula").resolve("pi.txt")
    val count = 100_000_000L
    if (file.length() != count) {
        println("computing $count digits of pi. this can take a few minutes.")
        val script = module.resolve("src").resolve("insula").resolve("generate-pi.sh")
        val job = ProcessBuilder(script.absolutePath, count.toString(), file.absolutePath).inheritIO().start()
        check(job.waitFor() == 0) { "could not generate the digits of pi" }
    }
    return file.readBytes()
}
