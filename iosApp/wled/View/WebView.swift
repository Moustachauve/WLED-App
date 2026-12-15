import SwiftUI
@preconcurrency import WebKit

struct WebView: UIViewRepresentable {

    var url: URL?
    @Binding var reload: Bool
    @Binding var isError: Bool
    @Binding var isLoading: Bool
    @Binding var isDownloading: Bool
    let downloadCompleted: (URL) -> Void
    var downloadFailed: (Error) -> Void = { _ in }

    static let userAgentApplicationName = "wled-native/1"

    static func makeConfiguration() -> WKWebViewConfiguration {
        let configuration = WKWebViewConfiguration()
        // Append to WebKit's default applicationNameForUserAgent (e.g. "Mobile/15E148")
        // instead of replacing customUserAgent so WLED's /Mobi/ check still treats iPhones
        // as mobile while keeping the "wled-native" token expected by integrations like FPP.
        configuration.applicationNameForUserAgent = [
            configuration.applicationNameForUserAgent,
            userAgentApplicationName
        ]
        .compactMap { $0 }
        .filter { !$0.isEmpty }
        .joined(separator: " ")

        // Match the Enhanced Security process level that iOS 27.2 WebKit automatically swaps
        // plain-HTTP LAN responses into. Leaving this at .none causes same-document hash
        // navigations (#Colors, #Effects, #Segments, #Presets) to swap WebContent processes
        // and trigger a full HTTP GET reload on every tab switch.
        if #available(iOS 26.4, *) {
            configuration.defaultWebpagePreferences.securityRestrictionMode = .maximizeCompatibility
        }
        return configuration
    }

    static func shouldReloadCurrentPage(
        isError: Bool,
        hasCurrentItem: Bool,
        currentUrl: URL?,
        targetUrl: URL?
    ) -> Bool {
        guard !isError, hasCurrentItem, let currentUrl, let targetUrl else {
            return false
        }
        return currentUrl.scheme?.lowercased() == targetUrl.scheme?.lowercased()
            && currentUrl.host?.lowercased() == targetUrl.host?.lowercased()
            && currentUrl.port == targetUrl.port
    }

    func makeUIView(context: Context) -> WKWebView {
        print("WebView makeUIView")
        let webView = WKWebView(frame: .zero, configuration: Self.makeConfiguration())

        webView.isOpaque = false
        webView.backgroundColor = UIColor.clear
        webView.uiDelegate = context.coordinator
        webView.navigationDelegate = context.coordinator
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        print("WebView updateUIView, current url: \(url, default: "[unknown]")")
        context.coordinator.parent = self
        webView.underPageBackgroundColor = .systemBackground

        if let url = self.url, url != context.coordinator.lastLoadedUrl {
            context.coordinator.lastLoadedUrl = url
            let request = URLRequest(url: url)
            webView.load(request)
        }

        if reload {
            performReloadIfNeeded(on: webView, coordinator: context.coordinator)
        } else {
            context.coordinator.isReloadPending = false
        }
    }

    func performReloadIfNeeded(on webView: WKWebView, coordinator: Coordinator) {
        guard !coordinator.isReloadPending else { return }
        coordinator.isReloadPending = true
        if Self.shouldReloadCurrentPage(
            isError: isError,
            hasCurrentItem: webView.backForwardList.currentItem != nil,
            currentUrl: webView.url,
            targetUrl: url
        ) {
            webView.reload()
        } else if let url {
            coordinator.lastLoadedUrl = url
            webView.load(URLRequest(url: url))
        }
        DispatchQueue.main.async {
            coordinator.isReloadPending = false
            isError = false
            isLoading = true
            reload = false
        }
    }

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }
}

extension WebView {
    @MainActor
    class Coordinator: NSObject, WKUIDelegate, WKNavigationDelegate, WKDownloadDelegate, UIDocumentPickerDelegate {
        /// WebKit error code (`WebKitErrorFrameLoadInterruptedByPolicyChange`) emitted when a navigation
        /// is converted into a `WKDownload` (e.g. exporting `presets.json` or `cfg.json` from WLED).
        nonisolated static let frameLoadInterruptedByPolicyChangeErrorCode = 102

        var parent: WebView
        var lastLoadedUrl: URL?
        var isReloadPending = false
        private var activeDownloads: Set<ObjectIdentifier> = []
        private var downloadDestinations: [ObjectIdentifier: URL] = [:]
        private var exportedFileURL: URL?
        private var isPresentingPicker = false

        init(_ parent: WebView) {
            self.parent = parent
        }

        func webView(_ webView: WKWebView, didStartProvisionalNavigation navigation: WKNavigation!) {
            parent.isError = false
            parent.isLoading = true
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            parent.isLoading = false
        }

        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
            handleNavigationError(error, isStillLoading: webView.isLoading)
        }

        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
            handleNavigationError(error, isStillLoading: webView.isLoading)
        }

        func handleNavigationError(_ error: Error, isStillLoading: Bool) {
            let nsError = error as NSError
            if nsError.domain == NSURLErrorDomain && nsError.code == NSURLErrorCancelled {
                parent.isLoading = isStillLoading
                return
            }
            if nsError.domain == WKErrorDomain && nsError.code == Self.frameLoadInterruptedByPolicyChangeErrorCode {
                parent.isLoading = false
                return
            }
            parent.isLoading = false
            parent.isError = true
        }

        func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction, preferences: WKWebpagePreferences, decisionHandler: @escaping @MainActor (WKNavigationActionPolicy, WKWebpagePreferences) -> Void) {
            if navigationAction.shouldPerformDownload {
                decisionHandler(.download, preferences)
            } else {
                decisionHandler(.allow, preferences)
            }
        }

        func webView(_ webView: WKWebView, decidePolicyFor navigationResponse: WKNavigationResponse, decisionHandler: @escaping @MainActor (WKNavigationResponsePolicy) -> Void) {
            if navigationResponse.canShowMIMEType {
                decisionHandler(.allow)
            } else {
                decisionHandler(.download)
            }
        }

        func download(_ download: WKDownload, decideDestinationUsing response: URLResponse, suggestedFilename: String, completionHandler: @escaping @MainActor @Sendable (URL?) -> Void) {
            do {
                let destination = try Self.makeTemporaryDownloadURL(suggestedFilename: suggestedFilename)
                downloadDestinations[ObjectIdentifier(download)] = destination
                completionHandler(destination)
            } catch {
                _ = finishTrackingDownload(download)
                completionHandler(nil)
                parent.downloadFailed(error)
            }
        }

        func webView(_ webView: WKWebView, navigationAction: WKNavigationAction, didBecome download: WKDownload) {
            trackDownload(download)
        }

        func webView(_ webView: WKWebView, navigationResponse: WKNavigationResponse, didBecome download: WKDownload) {
            trackDownload(download)
        }

        func download(_ download: WKDownload, didFailWithError error: Error, resumeData: Data?) {
            if let destination = finishTrackingDownload(download) {
                Self.removeTemporaryDownloadContainer(for: destination)
            }
            let nsError = error as NSError
            guard !(nsError.domain == NSURLErrorDomain && nsError.code == NSURLErrorCancelled) else {
                return
            }
            parent.downloadFailed(error)
        }

        func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration, for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
            if navigationAction.targetFrame == nil, let url = navigationAction.request.url {
                UIApplication.shared.open(url, options: [:], completionHandler: nil)
            }

            return nil
        }

        func downloadDidFinish(_ download: WKDownload) {
            let id = ObjectIdentifier(download)
            activeDownloads.remove(id)
            guard let destination = downloadDestinations.removeValue(forKey: id) else {
                updateDownloadingState()
                return
            }
            presentExportPicker(for: destination)
        }

        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            finishExport(savedURL: urls.first)
        }

        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
            finishExport(savedURL: nil)
        }

        private func trackDownload(_ download: WKDownload) {
            download.delegate = self
            activeDownloads.insert(ObjectIdentifier(download))
            updateDownloadingState()
        }

        private func finishTrackingDownload(_ download: WKDownload) -> URL? {
            let id = ObjectIdentifier(download)
            activeDownloads.remove(id)
            updateDownloadingState()
            return downloadDestinations.removeValue(forKey: id)
        }

        private func updateDownloadingState() {
            parent.isDownloading = !activeDownloads.isEmpty || isPresentingPicker
        }

        private func presentExportPicker(for fileURL: URL) {
            guard let controller = topMostViewController() else {
                Self.removeTemporaryDownloadContainer(for: fileURL)
                updateDownloadingState()
                return
            }
            if let previous = exportedFileURL {
                Self.removeTemporaryDownloadContainer(for: previous)
            }
            exportedFileURL = fileURL
            isPresentingPicker = true
            updateDownloadingState()
            let picker = UIDocumentPickerViewController(forExporting: [fileURL], asCopy: true)
            picker.delegate = self
            controller.present(picker, animated: true) { [weak self] in
                self?.isPresentingPicker = false
                self?.updateDownloadingState()
            }
        }

        private func finishExport(savedURL: URL?) {
            isPresentingPicker = false
            updateDownloadingState()
            guard let tempURL = exportedFileURL else { return }
            exportedFileURL = nil
            Self.removeTemporaryDownloadContainer(for: tempURL)
            if let savedURL {
                parent.downloadCompleted(savedURL)
            }
        }

        // MARK: - WKUIDelegate JavaScript Alerts (Async)

        func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo) async {
            await withCheckedContinuation { continuation in
                var alertStyle = UIAlertController.Style.actionSheet
                if UIDevice.current.userInterfaceIdiom == .pad {
                    alertStyle = UIAlertController.Style.alert
                }
                let alertController = UIAlertController(title: nil, message: message, preferredStyle: alertStyle)
                alertController.addAction(
                    UIAlertAction(title: "OK", style: .default, handler: { (_) in
                        continuation.resume()
                    })
                )
                if let controller = self.topMostViewController() {
                    controller.present(alertController, animated: true, completion: nil)
                } else {
                    // Resume if we can't present, to avoid hanging the webview
                    continuation.resume()
                }
            }
        }

        func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String, initiatedByFrame frame: WKFrameInfo) async -> Bool {
            await withCheckedContinuation { continuation in
                var alertStyle = UIAlertController.Style.actionSheet
                if UIDevice.current.userInterfaceIdiom == .pad {
                    alertStyle = UIAlertController.Style.alert
                }
                let alertController = UIAlertController(title: nil, message: message, preferredStyle: alertStyle)
                alertController.addAction(
                    UIAlertAction(title: "OK", style: .default, handler: { (_) in
                        continuation.resume(returning: true)
                    })
                )
                alertController.addAction(
                    UIAlertAction(title: "Cancel", style: .default, handler: { (_) in
                        continuation.resume(returning: false)
                    })
                )

                if let controller = self.topMostViewController() {
                    controller.present(alertController, animated: true, completion: nil)
                } else {
                    continuation.resume(returning: false)
                }
            }
        }

        func webView(_ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt prompt: String, defaultText: String?, initiatedByFrame frame: WKFrameInfo) async -> String? {
            await withCheckedContinuation { continuation in
                var alertStyle = UIAlertController.Style.actionSheet
                if UIDevice.current.userInterfaceIdiom == .pad {
                    alertStyle = UIAlertController.Style.alert
                }
                let alertController = UIAlertController(title: nil, message: prompt, preferredStyle: alertStyle)

                alertController.addTextField { (textField) in
                    textField.text = defaultText
                }

                alertController.addAction(UIAlertAction(title: "OK", style: .default, handler: { (_) in
                    if let text = alertController.textFields?.first?.text {
                        continuation.resume(returning: text)
                    } else {
                        continuation.resume(returning: defaultText)
                    }
                }))

                alertController.addAction(UIAlertAction(title: "Cancel", style: .default, handler: { (_) in
                    continuation.resume(returning: nil)
                }))

                if let controller = self.topMostViewController() {
                    controller.present(alertController, animated: true, completion: nil)
                } else {
                    continuation.resume(returning: nil)
                }
            }
        }

        private func topMostViewController() -> UIViewController? {
            guard let rootController = keyWindow()?.rootViewController else {
                return nil
            }
            return topMostViewController(for: rootController)
        }

        private func keyWindow() -> UIWindow? {
            return UIApplication.shared.connectedScenes
                .filter {$0.activationState == .foregroundActive}
                .compactMap {$0 as? UIWindowScene}
                .first?.windows.filter {$0.isKeyWindow}.first
        }

        private func topMostViewController(for controller: UIViewController) -> UIViewController {
            if let presentedController = controller.presentedViewController {
                return topMostViewController(for: presentedController)
            } else if let navigationController = controller as? UINavigationController {
                guard let topController = navigationController.topViewController else {
                    return navigationController
                }
                return topMostViewController(for: topController)
            } else if let tabController = controller as? UITabBarController {
                guard let topController = tabController.selectedViewController else {
                    return tabController
                }
                return topMostViewController(for: topController)
            }
            return controller
        }

    }
}

extension WebView.Coordinator {
    nonisolated private static let temporaryDownloadFolderName = "wled-downloads"

    nonisolated static func makeTemporaryDownloadURL(
        suggestedFilename: String,
        baseDirectory: URL = FileManager.default.temporaryDirectory
    ) throws -> URL {
        let safeFilename = sanitizedFilename(suggestedFilename)
        let directory = baseDirectory
            .appending(path: temporaryDownloadFolderName, directoryHint: .isDirectory)
            .appending(path: UUID().uuidString, directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        return directory.appending(path: safeFilename, directoryHint: .notDirectory)
    }

    nonisolated static func removeTemporaryDownloadContainer(for fileURL: URL) {
        let container = fileURL.deletingLastPathComponent()
        guard container.deletingLastPathComponent().lastPathComponent == temporaryDownloadFolderName else {
            return
        }
        try? FileManager.default.removeItem(at: container)
    }

    nonisolated static func sanitizedFilename(_ rawFilename: String) -> String {
        let normalized = rawFilename.replacing("\\", with: "/")
        let candidate = (normalized as NSString).lastPathComponent
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if candidate.isEmpty || candidate == "." || candidate == ".." || candidate == "/" {
            return "download"
        }
        return candidate
    }
}
