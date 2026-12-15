package ca.cgagnier.wlednativeandroid.ui.homeScreen

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DeviceListDetailNavigationTest {

    private val macA = "AA:BB:CC:DD:EE:01"
    private val macB = "AA:BB:CC:DD:EE:02"

    @Test
    fun `navigateToDeviceDetail replaces current selection instead of stacking devices`() {
        val backStack = NavBackStack<NavKey>(DeviceListPaneKey)

        backStack.navigateToDeviceDetail(macA)
        backStack.navigateToDeviceDetail(macB)

        assertEquals(listOf(DeviceListPaneKey, DeviceDetailPaneKey(macB)), backStack.toList())
        assertEquals(macB, backStack.selectedDeviceMacAddress())
    }

    @Test
    fun `navigateToDeviceEdit ensures matching detail entry precedes edit entry`() {
        val backStack = NavBackStack<NavKey>(DeviceListPaneKey, DeviceDetailPaneKey(macA))

        backStack.navigateToDeviceEdit(macB)

        assertEquals(
            listOf(DeviceListPaneKey, DeviceDetailPaneKey(macB), DeviceEditPaneKey(macB)),
            backStack.toList(),
        )
    }

    @Test
    fun `toggleDeviceEdit closes edit pane when already editing target device`() {
        val backStack = NavBackStack<NavKey>(
            DeviceListPaneKey,
            DeviceDetailPaneKey(macA),
            DeviceEditPaneKey(macA),
        )

        backStack.toggleDeviceEdit(macA)

        assertEquals(listOf(DeviceListPaneKey, DeviceDetailPaneKey(macA)), backStack.toList())
    }

    @Test
    fun `closeDeviceEdit leaves detail pane intact when edit is not active`() {
        val backStack = NavBackStack<NavKey>(DeviceListPaneKey, DeviceDetailPaneKey(macA))

        backStack.closeDeviceEdit()

        assertEquals(listOf(DeviceListPaneKey, DeviceDetailPaneKey(macA)), backStack.toList())
    }

    @Test
    fun `clampDragDelta bounds list width between minimum list and remaining sizes`() {
        listOf(-200f to -120f, 600f to 424f, 50f to 50f).forEach { (delta, expected) ->
            val tracker = PaneWidthTracker(scaffoldWidthPx = 1200, listWidthPx = 400)
            assertEquals(
                expected,
                tracker.clampDragDelta(
                    delta = delta,
                    minListWidthPx = 280,
                    minRemainingWidthPx = 376,
                    halfSpacerPx = 8,
                ),
            )
        }
    }

    @Test
    fun `clampDragDelta stays pinned at minimum width across consecutive drag events without layout pass`() {
        val tracker = PaneWidthTracker(scaffoldWidthPx = 1200, listWidthPx = 290)

        val deltas = listOf(-15f, -12f, -0.4f).map { delta ->
            tracker.clampDragDelta(delta, minListWidthPx = 280, minRemainingWidthPx = 376, halfSpacerPx = 8)
        }

        assertEquals(listOf(-10f, 0f, 0f), deltas)
        assertEquals(280, tracker.listWidthPx)
    }
}
