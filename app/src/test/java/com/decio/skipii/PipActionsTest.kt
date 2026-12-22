package com.decio.skipii

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PipActionsTest {
    @Test
    fun `LTR keeps previous, play-pause, next order`() {
        assertEquals(
            listOf(PipActionKind.Previous, PipActionKind.PlayPause, PipActionKind.Next),
            pipActionOrder(systemRtl = false),
        )
    }

    @Test
    fun `RTL reverses action list so System UI renders previous on left and next on right`() {
        assertEquals(
            listOf(PipActionKind.Next, PipActionKind.PlayPause, PipActionKind.Previous),
            pipActionOrder(systemRtl = true),
        )
    }

    @Test
    fun `PiP vector drawables exist and never enable autoMirrored`() {
        val dir = listOf(
            File("src/main/res/drawable"),
            File("app/src/main/res/drawable"),
        ).first(File::isDirectory)
        for (name in listOf("ic_pip_previous.xml", "ic_pip_next.xml", "ic_pip_play.xml", "ic_pip_pause.xml")) {
            val file = File(dir, name)
            assertTrue("Missing drawable $name", file.isFile)
            val xml = file.readText()
            assertFalse("$name must not set autoMirrored", xml.contains("autoMirrored"))
        }
    }
}
