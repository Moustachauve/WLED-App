package ca.cgagnier.wlednativeandroid.ui.homeScreen

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import ca.cgagnier.wlednativeandroid.model.AP_MODE_MAC_ADDRESS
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
    fun `selectDevice keeps edit pane open when switching to another regular device`() {
        val backStack = NavBackStack<NavKey>(
            DeviceListPaneKey,
            DeviceDetailPaneKey(macA),
            DeviceEditPaneKey(macA),
        )

        backStack.selectDevice(macB)

        assertEquals(
            listOf(DeviceListPaneKey, DeviceDetailPaneKey(macB), DeviceEditPaneKey(macB)),
            backStack.toList(),
        )
    }

    @Test
    fun `selectDevice closes edit pane when switching to AP mode device`() {
        val backStack = NavBackStack<NavKey>(
            DeviceListPaneKey,
            DeviceDetailPaneKey(macA),
            DeviceEditPaneKey(macA),
        )

        backStack.selectDevice(AP_MODE_MAC_ADDRESS)

        assertEquals(
            listOf(DeviceListPaneKey, DeviceDetailPaneKey(AP_MODE_MAC_ADDRESS)),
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
    fun `clampDragDelta bounds pane width between minimum pane and remaining sizes`() {
        listOf(-200f to -120f, 600f to 504f, 50f to 50f).forEach { (delta, expected) ->
            val tracker = PaneWidthTracker(scaffoldWidthPx = 1200, firstPaneWidthPx = 400)
            assertEquals(
                expected,
                tracker.clampDragDelta(
                    delta = delta,
                    minFirstPaneWidthPx = 280,
                    minRemainingWidthPx = 296,
                    halfSpacerPx = 8,
                ),
            )
        }
    }

    @Test
    fun `clampDragDelta stays pinned at minimum width and preserves userResizedWidthPx across layout scaling`() {
        val tracker = PaneWidthTracker(scaffoldWidthPx = 1200, firstPaneWidthPx = 290)

        val deltas = listOf(-15f, -12f, -0.4f).map { delta ->
            tracker.clampDragDelta(delta, minFirstPaneWidthPx = 280, minRemainingWidthPx = 296, halfSpacerPx = 8)
        }
        // Simulates 3-pane scaling changing rendered firstPaneWidthPx without overwriting user's chosen 2-pane width.
        tracker.firstPaneWidthPx = 240

        assertEquals(listOf(-10f, 0f, 0f), deltas)
        assertEquals(280, tracker.userResizedWidthPx)
    }
}
