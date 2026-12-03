import Shared
import SwiftUI

struct DeviceInfoCard<Leading: View, Trailing: View>: View {
    let device: DeviceWithState
    var showWebsocketStatus: Bool = true
    var isSelected: Bool = false
    @ViewBuilder let leading: () -> Leading
    @ViewBuilder let trailing: () -> Trailing

    var body: some View {
        Card(
            style: .device(color: device.currentColor),
            border: isSelected ? .tint(lineWidth: 1.5) : .none,
            winterSeed: WinterFrostSeed.from(device.device.macAddress),
            winterLedColor: device.isOnline ? device.currentColor : nil
        ) {
            HStack(spacing: 12) {
                leading()
                DeviceInfoTwoRows(device: device, showWebsocketStatus: showWebsocketStatus)
                trailing()
            }
        }
    }
}

extension DeviceInfoCard where Leading == EmptyView, Trailing == EmptyView {
    init(
        device: DeviceWithState,
        showWebsocketStatus: Bool = true,
        isSelected: Bool = false
    ) {
        self.device = device
        self.showWebsocketStatus = showWebsocketStatus
        self.isSelected = isSelected
        self.leading = { EmptyView() }
        self.trailing = { EmptyView() }
    }
}
