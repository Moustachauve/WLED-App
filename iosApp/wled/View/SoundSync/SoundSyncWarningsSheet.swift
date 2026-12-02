import Shared
import SwiftUI

struct SoundSyncWarningsSheet: View {
    let warnings: [SoundSyncDeviceWarning]
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            List(warnings) { warning in
                VStack(alignment: .leading, spacing: 4) {
                    Text(warning.device.device.displayName)
                        .font(.headline)
                    Text(warning.issue.localizedReason)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .padding(.vertical, 2)
            }
            .listStyle(.insetGrouped)
            .navigationTitle("Sound Sync Warnings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        dismiss()
                    }
                }
            }
        }
    }
}

extension SoundSyncReceiveIssue {
    var localizedReason: LocalizedStringResource {
        switch self {
        case .audioReactiveMissing:
            "This device's firmware does not include AudioReactive."
        case .audioReactiveDisabled:
            "AudioReactive is disabled in this device's usermod settings."
        case .syncDisabled:
            "AudioReactive is enabled, but UDP Sound Sync is disabled."
        case .syncSendMode:
            "UDP Sound Sync is set to Send mode instead of Receive mode."
        case .invalidPort:
            "No valid UDP Sound Sync port is configured on this device."
        case .configUnreachable:
            "Could not read AudioReactive settings from this device. Sound Sync will try the default port (11988)."
        }
    }
}
