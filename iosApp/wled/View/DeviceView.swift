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

    @State private var activeExport: ExportableDownload?
    @State private var pendingExports: [ExportableDownload] = []
    @State private var isPreparingExport = false
    @State private var savedToast: SavedDownloadToast?
    @State private var pendingErrorMessage: String?
    @State private var isShowingDownloadError = false
    @State private var downloadErrorMessage = ""
    @State var shouldWebViewRefresh = false
    @State private var isWebViewError = false
    @State private var isWebViewLoading = false
    @State private var isWebViewDownloading = false

    private var isShowingDownloadActivity: Bool {
        isWebViewDownloading || isPreparingExport
    }

    var body: some View {
        ZStack {
            if renderWebView {
                WebView(
                    url: getDeviceAddress(),
                    reload: $shouldWebViewRefresh,
                    isError: $isWebViewError,
                    isLoading: $isWebViewLoading,
                    isDownloading: $isWebViewDownloading,
                    downloadCompleted: handleDownloadCompleted,
                    downloadFailed: showDownloadError
                )
                .opacity(isWebViewError ? 0 : 1)
                .accessibilityHidden(isWebViewError)
                .overlay(alignment: .top) {
                    if (isWebViewLoading || isShowingDownloadActivity) && !isWebViewError {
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
                .animation(.default, value: isShowingDownloadActivity)
        }
        .background {
            DocumentExportPresenter(
                export: activeExport,
                onPresented: { isPreparingExport = false },
                onSaved: handleExportSaved,
                onCancelled: handleExportCancelled
            )
            .allowsHitTesting(false)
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
        .onChange(of: isShowingDownloadActivity) {
            if isShowingDownloadActivity {
                savedToast = nil
            }
        }
        .onChange(of: isShowingDownloadError) { presentNextDownloadPrompt() }
        .toolbar { toolbar }
    }

    @ViewBuilder
    private var downloadStatusToast: some View {
        if isShowingDownloadActivity {
            HStack(spacing: 8) {
                ProgressView()
                Text("Downloading…")
            }
            .font(.callout.weight(.medium))
            .adaptiveToastSurface()
            .padding(.horizontal)
            .padding(.bottom)
            .transition(.move(edge: .bottom).combined(with: .opacity))
            .allowsHitTesting(false)
        } else if let savedToast {
            Label("Saved \(savedToast.filename)", systemImage: "checkmark.circle.fill")
                .font(.callout.weight(.medium))
                .lineLimit(2)
                .multilineTextAlignment(.center)
                .adaptiveToastSurface()
                .padding(.horizontal)
                .padding(.bottom)
                .transition(.move(edge: .bottom).combined(with: .opacity))
                .allowsHitTesting(false)
                .task(id: savedToast.id) {
                    try? await Task.sleep(for: .seconds(4))
                    guard !Task.isCancelled else { return }
                    withAnimation {
                        self.savedToast = nil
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

    private func handleDownloadCompleted(_ fileURL: URL) {
        pendingExports.append(ExportableDownload(fileURL: fileURL))
        presentNextDownloadPrompt()
    }

    private func handleExportSaved(_ savedURL: URL) {
        isPreparingExport = false
        clearActiveExport()
        withAnimation {
            savedToast = SavedDownloadToast(filename: savedURL.lastPathComponent)
        }
        presentNextDownloadPrompt()
    }

    private func handleExportCancelled() {
        isPreparingExport = false
        clearActiveExport()
        presentNextDownloadPrompt()
    }

    private func clearActiveExport() {
        guard let activeExport else { return }
        ExportableDownload.removeTemporaryContainer(for: activeExport.fileURL)
        self.activeExport = nil
    }

    private func presentNextDownloadPrompt() {
        guard activeExport == nil, !isShowingDownloadError else {
            return
        }
        if let message = pendingErrorMessage {
            pendingErrorMessage = nil
            downloadErrorMessage = message
            isShowingDownloadError = true
        } else if !pendingExports.isEmpty {
            activeExport = pendingExports.removeFirst()
            isPreparingExport = true
        }
    }

    private func showDownloadError(_ error: Error) {
        pendingErrorMessage = error.localizedDescription
        presentNextDownloadPrompt()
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

private struct SavedDownloadToast {
    let id = UUID()
    let filename: String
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
