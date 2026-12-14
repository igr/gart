package autobiography

import dev.oblac.gart.io.ps
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * the history of this repo as a table, one row a commit. Autobiography.kt draws it.
 * run it from the repo root, it needs a full clone and no network:
 *
 *   ./gradlew :arts:igor:classes :arts:igor:writeClasspath -q
 *   java @arts/igor/build/classpath.txt autobiography.HistoryKt
 *
 * a row is: local time, sha, lines added, lines deleted, new arts folders (or -).
 */

// the drawing is pinned here. -Drev=HEAD moves on, but then the picture is a different one
private const val SNAPSHOT = "d9c492437d0321133b1f43f75c457a7e4d1d9e81"
private val HOME = ZoneId.of("Europe/Belgrade")
private val FOLDER = Regex("arts/([a-z0-9]+)/.*[.]kt")

internal const val FIRST = 2022
internal const val YEARS = 5 // the colours and the grain are set per year, so the window is fixed

internal class Event(time: OffsetDateTime, val sha: String, val adds: Int, val dels: Int, val births: List<String>) {
    val day: LocalDate = time.toLocalDate()
    val year = time.year - FIRST
    val turn = (time.dayOfYear - 1 + time.toLocalTime().toSecondOfDay() / 86400.0) / day.lengthOfYear() // jan 1st is 0
}

internal fun readHistory(file: File): List<Event> {
    val events = file.readLines().drop(1).filter { it.isNotEmpty() }.map { line ->
        val (t, sha, a, d, names) = line.split('\t')
        Event(OffsetDateTime.parse(t), sha, a.toInt(), d.toInt(), if (names == "-") emptyList() else names.split(','))
    }
    require(events.isNotEmpty() && events.all { it.year in 0 until YEARS }) { "the history must stay in $FIRST..${FIRST + YEARS - 1}" }
    return events
}

// git side

private class Commit(val sha: String, val at: OffsetDateTime, val lines: List<String>)

private fun git(repo: String, vararg args: String): String {
    val p = ProcessBuilder("git", "-C", repo, *args).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
    check(p.waitFor() == 0) { "git ${args.first()} failed" }
    return out
}

// oldest first. the 0x1e in front of each header is the record mark, git quotes it inside a path.
// rename detection goes in before any path filter, so a moved folder is not a new one
private fun log(repo: String, sha: String, vararg opts: String): List<Commit> =
    git(
        repo, "log", "--reverse", "--date-order", "--no-color", "--no-ext-diff", "--no-textconv",
        "--no-show-signature", "--no-notes", "--format=%x1e%H %at", "-M55%", "-l0", *opts, sha, "--"
    ).split('\u001e').drop(1).map { rec ->
        val lines = rec.lines()
        val (id, at) = lines.first().split(' ')
        Commit(id, OffsetDateTime.ofInstant(Instant.ofEpochSecond(at.toLong()), HOME), lines.drop(1).filter { it.isNotEmpty() })
    }

fun main() {
    val repo = ps("repo", ".")
    val out = File(ps("to", "arts/igor/res/autobiography/history.tsv"))
    // a shallow clone moves the first appearances
    require(git(repo, "rev-parse", "--is-shallow-repository").trim() != "true") { "use a full clone" }
    val sha = git(repo, "rev-parse", "--verify", "--end-of-options", ps("rev", SNAPSHOT) + "^{commit}").trim()

    // a birth is the first kotlin file ever added to an arts folder. the name stays taken
    // even when the folder is gone later
    val births = HashMap<String, MutableList<String>>()
    val seen = hashSetOf("example")
    for (c in log(repo, sha, "--diff-filter=A", "--name-only")) for (path in c.lines) {
        val name = FOLDER.matchEntire(path)?.groupValues?.get(1) ?: continue
        if (seen.add(name)) births.getOrPut(c.sha) { ArrayList() } += name
    }

    val stamp = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    val rows = log(repo, sha, "--numstat").map { c ->
        var adds = 0
        var dels = 0
        for (change in c.lines) {
            val (a, d) = change.split('\t', limit = 3)
            adds += a.toIntOrNull() ?: 0 // a binary file says "-"
            dels += d.toIntOrNull() ?: 0
        }
        listOf(stamp.format(c.at), c.sha, adds, dels, births[c.sha]?.joinToString(",") ?: "-").joinToString("\t")
    }.sortedBy { it.substringBefore('\t') } // by local time. the sort is stable, same-second commits keep git order

    out.parentFile.mkdirs()
    out.writeText("authored\tsha\tadded\tdeleted\tprojects\n" + rows.joinToString("") { it + "\n" })
    println("history: ${rows.size} commits up to ${sha.take(8)} -> $out")
}
