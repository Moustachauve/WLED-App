import Shared
import SwiftUI

enum DevicePickerSelectionMode {
    case single(selectedMac: String?, onSelect: (DeviceWithState) -> Void)
    case multi(selectedMacs: Set<String>, onSave: (Set<String>) -> Void)
}

struct DevicePickerSheet: View {
    let visibleDevices: [DeviceWithState]
    let onlineDevices: [DeviceWithState]
    let offlineDevices: [DeviceWithState]
    let showOfflineDevicesLast: Bool
    let selectionMode: DevicePickerSelectionMode
    let title: LocalizedStringKey

    @Environment(\.activeHolidayTheme) private var activeHolidayTheme
    @Environment(\.dismiss) private var dismiss
    @State private var draftSelection: Set<String> = []

    init(
        visibleDevices: [DeviceWithState],
        onlineDevices: [DeviceWithState],
        offlineDevices: [DeviceWithState],
        showOfflineDevicesLast: Bool,
        selectionMode: DevicePickerSelectionMode,
        title: LocalizedStringKey = "Select a Device"
    ) {
        self.visibleDevices = visibleDevices
        self.onlineDevices = onlineDevices
        self.offlineDevices = offlineDevices
        self.showOfflineDevicesLast = showOfflineDevicesLast
        self.selectionMode = selectionMode
        self.title = title
        if case let .multi(selectedMacs, _) = selectionMode {
            _draftSelection = State(initialValue: selectedMacs)
        }
    }

    private var visibleMacs: Set<String> {
        Set(visibleDevices.map { $0.device.macAddress })
    }

    private var selectedVisibleCount: Int {
        visibleMacs.intersection(draftSelection).count
    }

    private var allVisibleSelected: Bool {
        !visibleMacs.isEmpty && selectedVisibleCount == visibleMacs.count
    }

    private var anyVisibleSelected: Bool {
        selectedVisibleCount > 0
    }

    var body: some View {
        NavigationStack {
            Group {
                if visibleDevices.isEmpty {
                    Text("You don't have any visible devices")
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(24)
                } else {
                    List {
                        if showOfflineDevicesLast {
                            deviceRows(for: onlineDevices)
                            if !offlineDevices.isEmpty {
                                Section(header: Text("Offline Devices")) {
                                    deviceRows(for: offlineDevices)
                                }
                            }
                        } else {
                            deviceRows(for: visibleDevices)
                        }
                    }
                    .listStyle(.plain)
                    .safeAreaInset(edge: .top, spacing: 0) {
                        if case .multi = selectionMode {
                            multiSelectHeader
                        }
                    }
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
                if case let .multi(_, onSave) = selectionMode {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Done") {
                            onSave(draftSelection)
                            dismiss()
                        }
                    }
                }
            }
        }
    }

    private var multiSelectHeader: some View {
        VStack(spacing: 0) {
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 12) {
                    selectedCountText
                    Spacer(minLength: 8)
                    selectionActionButtons
                }
                .lineLimit(1)
                .fixedSize(horizontal: false, vertical: true)
                VStack(alignment: .leading, spacing: 6) {
                    selectedCountText
                    selectionActionButtons
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            Divider()
        }
        .background(.bar)
    }

    private var selectedCountText: some View {
        Text(
            "\(selectedVisibleCount) devices selected",
            comment: "Count of selected devices shown at the top of the multi-select device picker."
        )
        .font(.subheadline)
        .foregroundStyle(.secondary)
    }

    private var selectionActionButtons: some View {
        HStack(spacing: 12) {
            Button("Select All") {
                draftSelection.formUnion(visibleMacs)
            }
            .disabled(allVisibleSelected)

            Button("Deselect All") {
                draftSelection.subtract(visibleMacs)
            }
            .disabled(!anyVisibleSelected)
        }
        .font(.subheadline.weight(.medium))
        .buttonStyle(.borderless)
    }

    @ViewBuilder
    private func deviceRows(for devices: [DeviceWithState]) -> some View {
        ForEach(devices) { device in
            let isSelected = isDeviceSelected(device)
            Button {
                handleTap(on: device)
            } label: {
                DeviceInfoCard(
                    device: device,
                    showWebsocketStatus: false,
                    isSelected: isSelected
                ) {
                    if case .multi = selectionMode {
                        Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                            .foregroundStyle(isSelected ? AnyShapeStyle(.tint) : AnyShapeStyle(.secondary))
                            .font(.title3)
                            .accessibilityHidden(true)
                    }
                } trailing: {
                    if case .single = selectionMode, isSelected {
                        Image(systemName: "checkmark")
                            .foregroundStyle(.tint)
                            .fontWeight(.semibold)
                            .accessibilityHidden(true)
                    }
                }
                .contentShape(RoundedRectangle(cornerRadius: 12))
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(isSelected ? .isSelected : [])
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
            .listRowInsets(EdgeInsets(
                top: WinterFrostLayout.cardTopPadding(for: activeHolidayTheme, baseTop: 4),
                leading: 16,
                bottom: 4,
                trailing: 16
            ))
        }
    }

    private func isDeviceSelected(_ device: DeviceWithState) -> Bool {
        let mac = device.device.macAddress
        switch selectionMode {
        case let .single(selectedMac, _):
            return mac == selectedMac
        case .multi:
            return draftSelection.contains(mac)
        }
    }

    private func handleTap(on device: DeviceWithState) {
        switch selectionMode {
        case let .single(_, onSelect):
            onSelect(device)
            dismiss()
        case .multi:
            let mac = device.device.macAddress
            if draftSelection.contains(mac) {
                draftSelection.remove(mac)
            } else {
                draftSelection.insert(mac)
            }
        }
    }
}
