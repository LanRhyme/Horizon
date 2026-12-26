package top.lanrhyme.horizon

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.*
import org.junit.Test

class TablerTest {
    @Test fun everyBundledIconParsesIntoANonemptyVector() {
        val icons = Tabler::class.java.declaredMethods.filter { it.returnType == ImageVector::class.java }
        assertTrue(icons.isNotEmpty())
        for (getter in icons) {
            val icon = getter.invoke(Tabler) as ImageVector
            val path = icon.root[0] as VectorPath
            assertTrue(icon.name, path.pathData.isNotEmpty())
            assertTrue(icon.name, path.fill != null || path.stroke != null)
            assertSame(icon.name, icon, getter.invoke(Tabler))
        }
    }

    @Test fun mirroringIsLimitedToDirectionalControls() {
        assertTrue(Tabler.ChevronLeft.autoMirror)
        assertTrue(Tabler.ChevronRight.autoMirror)
        assertFalse(Tabler.BoxMultiple.autoMirror)
        assertFalse(Tabler.Reload.autoMirror)
    }
}
