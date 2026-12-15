import SwiftUI
import Shared

private typealias State = SwiftUI.State

/// Screens that can be pushed on top of a device's webview in the detail `NavigationStack`.
/// Routes carry the device id so that switching devices replaces the pushed screen.
enum DeviceDetailRoute: Hashable {
    case edit(deviceId: String)
    case updateDetails(deviceId: String)
    case firmwareBrowser(deviceId: String)
    case firmwareVersionDetails(deviceId: String, repositoryId: Int64, tagName: String)
}

extension EnvironmentValues {
    @Entry var renderWebView: Bool = true
}

struct DeviceView: View {
    @Environment(\.colorScheme) var colorScheme
    @Environment(\.renderWebView) private var renderWebView
    var device: DeviceWithState
    var database: AppDatabase = .shared

    @State private var savedFilename: String?
    @State private var isShowingDownloadError = false
    @State private var downloadErrorMessage = ""
    @State var shouldWebViewRefresh = false
    @State private var isWebViewError = false
    @State private var isWebViewLoading = false
    @State private var isWebViewDownloading = false

    var body: some View {
        ZStack {
            if renderWebView {
                WebView(
                    url: getDeviceAddress(),
                    reload: $shouldWebViewRefresh,
                    isError: $isWebViewError,
                    isLoading: $isWebViewLoading,
                    isDownloading: $isWebViewDownloading,
                    downloadCompleted: { savedURL in
                        withAnimation {
                            savedFilename = savedURL.lastPathComponent
                        }
                    },
                    downloadFailed: { error in
                        downloadErrorMessage = error.localizedDescription
                        isShowingDownloadError = true
                    }
                )
                .opacity(isWebViewError ? 0 : 1)
                .accessibilityHidden(isWebViewError)
                .overlay(alignment: .top) {
                    if (isWebViewLoading || isWebViewDownloading) && !isWebViewError {
                        IndeterminateProgressBar()
                    }
                }
            }

            if isWebViewError {
                DeviceErrorView(onRetry: refreshWebView)
            }
        }
        .overlay(alignment: .bottom) {
            downloadStatusToast
                .animation(.default, value: isWebViewDownloading)
        }
        .navigationTitle(device.device.displayName)
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(for: DeviceDetailRoute.self) { route in
            switch route {
            case .edit:
                DeviceEditView(device: device, database: database)
                    .id(device.id)
            case .updateDetails:
                DeviceUpdateDetails(device: device, database: database)
                    .id(device.id)
            case .firmwareBrowser:
                DeviceFirmwareBrowserView(device: device, database: database)
                    .id(device.id)
            case .firmwareVersionDetails(_, let repositoryId, let tagName):
                DeviceUpdateDetails(
                    device: device,
                    target: .specificVersion(repositoryId: repositoryId, tagName: tagName),
                    database: database
                )
                .id("\(device.id):\(repositoryId):\(tagName)")
            }
        }
        .onChange(of: device.device.address) {
            isWebViewError = false
        }
        .alert("Download failed", isPresented: $isShowingDownloadError) {
        } message: {
            Text(downloadErrorMessage)
        }
        .onChange(of: isWebViewDownloading) {
            if isWebViewDownloading {
                savedFilename = nil
            }
        }
        .toolbar { toolbar }
    }

    @ViewBuilder
    private var downloadStatusToast: some View {
        if isWebViewDownloading || savedFilename != nil {
            Group {
                if isWebViewDownloading {
                    HStack(spacing: 8) {
                        ProgressView()
                        Text("Downloading…")
                    }
                } else if let savedFilename {
                    Label("Saved \(savedFilename)", systemImage: "checkmark.circle.fill")
                        .lineLimit(2)
                        .multilineTextAlignment(.center)
                }
            }
            .font(.callout.weight(.medium))
            .adaptiveToastSurface()
            .padding(.horizontal)
            .padding(.bottom)
            .transition(.move(edge: .bottom).combined(with: .opacity))
            .allowsHitTesting(false)
            .task(id: savedFilename) {
                guard savedFilename != nil, !isWebViewDownloading else { return }
                try? await Task.sleep(for: .seconds(4))
                guard !Task.isCancelled else { return }
                withAnimation {
                    savedFilename = nil
                }
            }
        }
    }

    @ToolbarContentBuilder
    var toolbar: some ToolbarContent {
        ToolbarItem(placement: .principal) {
            DeviceInfoTwoRows(device: device)
        }
        ToolbarItemGroup(placement: .primaryAction) {
            Button("Refresh", systemImage: "arrow.clockwise", action: refreshWebView)

            NavigationLink(value: DeviceDetailRoute.edit(deviceId: device.id)) {
                Label("Settings", systemImage: "gear")
                    // This badge only works on iOS 26+, but that's fine.
                    .badge(getToolbarBadgeCount())
            }
        }
    }

    private func refreshWebView() {
        shouldWebViewRefresh = true
    }

    func getDeviceAddress() -> URL? {
        let deviceAddress = device.device.address
        guard let url = URL(string: "http://\(deviceAddress)") else {
            return nil
        }
        return url
    }

    func getToolbarBadgeCount() -> Int {
        return device.hasUpdateAvailable ? 1 : 0
    }
}

private struct IndeterminateProgressBar: View {
    @State private var progress: CGFloat = 0

    var body: some View {
        GeometryReader { geometry in
            let barWidth = geometry.size.width * 0.35
            ZStack(alignment: .leading) {
                Rectangle()
                    .fill(.tint.opacity(0.2))
                Capsule()
                    .fill(.tint)
                    .frame(width: barWidth)
                    .offset(x: (geometry.size.width + barWidth) * progress - barWidth)
            }
        }
        .frame(height: 3)
        .clipped()
        .onAppear {
            withAnimation(.easeInOut(duration: 1.2).repeatForever(autoreverses: false)) {
                progress = 1
            }
        }
        .accessibilityHidden(true)
    }
}

private extension View {
    @ViewBuilder
    func adaptiveToastSurface() -> some View {
        if #available(iOS 26.0, *) {
            padding(.horizontal, 16)
                .padding(.vertical, 10)
                .glassEffect(.regular, in: .capsule)
        } else {
            padding()
                .background(.regularMaterial)
                .clipShape(.rect(cornerRadius: 15))
        }
    }
}

#if DEBUG
#Preview {
    NavigationStack {
        DeviceView(device: PreviewData.onlineDevice)
    }
}
#endif
