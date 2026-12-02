import Shared
import SwiftUI

struct SoundSyncWarningsSheet: View {
    let warnings: [SoundSyncDeviceWarning]
    let isRechecking: Bool
    let onRecheck: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Group {
                if warnings.isEmpty {
                    VStack(spacing: 16) {
                        Image(.akemi042CheerfulRgb)
                            .resizable()
                            .scaledToFit()
                            .frame(width: 72, height: 72)
                            .accessibilityHidden(true)

                        VStack(spacing: 6) {
                            Text(
                                "No issues detected",
                                comment: "Heading shown in the Sound Sync warnings sheet when all selected devices are ready."
                            )
                            .font(.title3.weight(.semibold))
                            Text(
                                "All selected devices are ready to receive Sound Sync.",
                                comment: "Subtitle shown in the Sound Sync warnings sheet when all selected devices are ready."
                            )
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        }
                    }
                    .padding(32)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .background(Color(uiColor: .systemGroupedBackground))
                } else {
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
                }
            }
            .navigationTitle("Sound Sync Warnings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(action: onRecheck) {
                        if isRechecking {
                            ProgressView()
                        } else {
                            Label {
                                Text(
                                    "Check Again",
                                    comment: "Button to re-check Sound Sync device compatibility immediately."
                                )
                            } icon: {
                                Image(systemName: "arrow.clockwise")
                            }
                        }
                    }
                    .disabled(isRechecking)
                }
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
