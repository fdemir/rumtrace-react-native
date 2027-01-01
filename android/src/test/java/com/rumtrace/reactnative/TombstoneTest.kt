package com.rumtrace.reactnative

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TombstoneTest {
  @Test
  fun `reads the signal and the frames of the thread that crashed`() {
    val frame = number(1, 0x1a2b) + text(4, "crash_here") + number(5, 16) + text(6, "/lib/libapp.so")
    val crashed = number(1, 77) + text(2, "mqt_js") + bytes(4, frame)
    val other = number(1, 12) + text(2, "main")
    val report =
        number(6, 77) +
            bytes(10, number(1, 11) + text(2, "SIGSEGV") + text(4, "SEGV_MAPERR")) +
            bytes(16, number(1, 12) + bytes(2, other)) +
            bytes(16, number(1, 77) + bytes(2, crashed))

    val crash = Tombstone.read(report)!!

    assertEquals("SIGSEGV", crash.signal)
    assertEquals("SIGSEGV SEGV_MAPERR", crash.message)
    assertEquals("mqt_js", crash.thread)
    assertTrue(crash.stack, crash.stack.contains("#00 pc 0000000000001a2b /lib/libapp.so (crash_here+16)"))
  }

  @Test
  fun `damaged data gives nothing`() {
    assertNull(Tombstone.read(byteArrayOf(0x52, 0x7f, 1)))
  }

  private fun varint(value: Long): ByteArray {
    val out = ByteArrayOutputStream()
    var rest = value
    while (rest >= 0x80) {
      out.write((rest and 0x7f or 0x80).toInt())
      rest = rest ushr 7
    }
    out.write(rest.toInt())
    return out.toByteArray()
  }

  private fun number(field: Int, value: Long) = varint((field shl 3).toLong()) + varint(value)

  private fun bytes(field: Int, value: ByteArray) =
      varint((field shl 3 or 2).toLong()) + varint(value.size.toLong()) + value

  private fun text(field: Int, value: String) = bytes(field, value.toByteArray())
}
