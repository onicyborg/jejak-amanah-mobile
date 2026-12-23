package id.jejakamanah.feature

import androidx.compose.ui.text.AnnotatedString
import id.jejakamanah.core.format.ThousandsTransformation
import org.junit.Assert.assertEquals
import org.junit.Test

class ThousandsTest {
    @Test
    fun formatsAndMapsCursor() {
        val t = ThousandsTransformation.filter(AnnotatedString("1250000"))
        assertEquals("1.250.000", t.text.text)
        val m = t.offsetMapping
        assertEquals(0, m.originalToTransformed(0))
        assertEquals(5, m.originalToTransformed(4))
        assertEquals(9, m.originalToTransformed(7))
        assertEquals(4, m.transformedToOriginal(5))
        assertEquals(7, m.transformedToOriginal(9))
        assertEquals("", ThousandsTransformation.filter(AnnotatedString("")).text.text)
        assertEquals("500", ThousandsTransformation.format("500"))
    }
}
