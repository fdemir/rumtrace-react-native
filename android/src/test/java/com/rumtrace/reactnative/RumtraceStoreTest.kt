package com.rumtrace.reactnative

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RumtraceStoreTest {
  @get:Rule val temporary = TemporaryFolder()

  @Test
  fun `the install id stays the same`() {
    val id = RumtraceStore(temporary.root).installId()

    assertEquals(id, RumtraceStore(temporary.root).installId())
  }

  @Test
  fun `gives an install id when the folder cannot be written`() {
    // A file in the place of the folder. This also fails for a test that runs as root.
    val blocked = temporary.newFile()
    val store = RumtraceStore(blocked)

    assertEquals(36, store.installId().length)
    assertNotEquals(store.installId(), store.installId())
  }

  @Test
  fun `saves the install id when the folder can be written again`() {
    val parent = File(temporary.root, "later").apply { writeText("") }
    val store = RumtraceStore(parent)
    store.installId()
    parent.delete()

    assertEquals(store.installId(), store.installId())
  }
}
