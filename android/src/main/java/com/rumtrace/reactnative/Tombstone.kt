package com.rumtrace.reactnative

/** The parts of a native crash report that help to find the cause. */
internal class NativeCrash(
    val signal: String,
    val message: String,
    val thread: String?,
    val stack: String,
)

/**
 * Reads Android's native crash report. It is a protocol buffer, described in the Android source as
 * `system/core/debuggerd/proto/tombstone.proto`. Reading the few fields here avoids a library.
 */
internal object Tombstone {
  private const val MAX_FRAMES = 64

  fun read(bytes: ByteArray): NativeCrash? =
      try {
        val report = fields(bytes)
        val tid = report.number(6)
        val signal = report.message(10)
        val name = signal?.text(2) ?: "NativeCrash"
        val code = signal?.text(4)
        val crashed =
            report
                .filter { it.number == 16 && it.bytes != null }
                .map { fields(it.bytes!!) }
                .firstOrNull { it.number(1) == tid }
                ?.message(2)
        val cause = report.message(15)?.text(1)
        val abort = report.text(14)

        NativeCrash(
            signal = name,
            message = abort ?: cause ?: listOfNotNull(name, code).joinToString(" "),
            thread = crashed?.text(2),
            stack =
                crashed
                    ?.filter { it.number == 4 && it.bytes != null }
                    ?.take(MAX_FRAMES)
                    ?.mapIndexed { index, frame -> line(index, fields(frame.bytes!!)) }
                    ?.joinToString("\n") ?: "",
        )
      } catch (_: IndexOutOfBoundsException) {
        null
      } catch (_: IllegalArgumentException) {
        null
      }

  private fun line(index: Int, frame: List<Field>): String {
    val function = frame.text(4)
    val place = if (function == null) "" else " ($function+${frame.number(5) ?: 0})"
    return "#%02d pc %016x %s%s".format(index, frame.number(1) ?: 0, frame.text(6) ?: "", place)
  }

  private class Field(val number: Int, val value: Long?, val bytes: ByteArray?)

  private fun List<Field>.number(field: Int) = firstOrNull { it.number == field }?.value

  private fun List<Field>.text(field: Int) =
      firstOrNull { it.number == field }?.bytes?.let { String(it) }?.ifEmpty { null }

  private fun List<Field>.message(field: Int) =
      firstOrNull { it.number == field }?.bytes?.let(::fields)

  private fun fields(bytes: ByteArray): List<Field> {
    val out = ArrayList<Field>()
    var at = 0

    fun varint(): Long {
      var result = 0L
      var shift = 0
      while (true) {
        val next = bytes[at++].toInt()
        result = result or ((next and 0x7f).toLong() shl shift)
        if (next and 0x80 == 0) return result
        shift += 7
        require(shift < 64)
      }
    }

    while (at < bytes.size) {
      val key = varint().toInt()
      when (key and 7) {
        0 -> out += Field(key ushr 3, varint(), null)
        1 -> at += 8
        2 -> {
          val length = varint().toInt()
          out += Field(key ushr 3, null, bytes.copyOfRange(at, at + length))
          at += length
        }
        5 -> at += 4
        else -> throw IllegalArgumentException("Unknown field")
      }
    }
    return out
  }
}
