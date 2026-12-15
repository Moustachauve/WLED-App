import Foundation
import SwiftUI
import Testing
import WebKit
@testable import WLED

@MainActor
struct WebViewCoordinatorTests {

    @Test func didFailProvisionalNavigationSetsIsErrorTrue() {
        var isError = false
        let sut = makeCoordinator(isError: Binding(get: { isError }, set: { isError = $0 }))
        let error = NSError(domain: NSURLErrorDomain, code: NSURLErrorCannotConnectToHost)

        sut.webView(WKWebView(), didFailProvisionalNavigation: nil, withError: error)

        #expect(isError == true)
    }

    @Test func didFailNavigationSetsIsErrorTrue() {
        var isError = false
        let sut = makeCoordinator(isError: Binding(get: { isError }, set: { isError = $0 }))
        let error = NSError(domain: NSURLErrorDomain, code: NSURLErrorTimedOut)

        sut.webView(WKWebView(), didFail: nil, withError: error)

        #expect(isError == true)
    }

    @Test(arguments: [
        NSError(domain: NSURLErrorDomain, code: NSURLErrorCancelled),
        NSError(domain: WKErrorDomain, code: WLED.WebView.Coordinator.frameLoadInterruptedByPolicyChangeErrorCode)
    ])
    func nonFatalNavigationInterruptionDoesNotSetIsError(error: NSError) {
        var isError = false
        let sut = makeCoordinator(isError: Binding(get: { isError }, set: { isError = $0 }))

        sut.webView(WKWebView(), didFailProvisionalNavigation: nil, withError: error)

        #expect(isError == false)
    }

    @Test func didStartProvisionalNavigationResetsIsErrorAndSetsIsLoading() {
        var isError = true
        var isLoading = false
        let sut = makeCoordinator(
            isError: Binding(get: { isError }, set: { isError = $0 }),
            isLoading: Binding(get: { isLoading }, set: { isLoading = $0 })
        )

        sut.webView(WKWebView(), didStartProvisionalNavigation: nil)

        #expect(isError == false)
        #expect(isLoading == true)
    }

    @Test func didFinishNavigationSetsIsLoadingFalse() {
        var isLoading = true
        let sut = makeCoordinator(
            isLoading: Binding(get: { isLoading }, set: { isLoading = $0 })
        )

        sut.webView(WKWebView(), didFinish: nil)

        #expect(isLoading == false)
    }

    @Test(arguments: [
        NSError(domain: NSURLErrorDomain, code: NSURLErrorTimedOut),
        NSError(domain: WKErrorDomain, code: WLED.WebView.Coordinator.frameLoadInterruptedByPolicyChangeErrorCode)
    ])
    func navigationFailureOrDownloadInterruptionClearsIsLoading(error: NSError) {
        var isLoading = true
        let sut = makeCoordinator(
            isLoading: Binding(get: { isLoading }, set: { isLoading = $0 })
        )

        sut.webView(WKWebView(), didFailProvisionalNavigation: nil, withError: error)

        #expect(isLoading == false)
    }

    @Test func makeConfigurationAppendsWledNativePreservingMobileToken() throws {
        let configuration = WLED.WebView.makeConfiguration()
        let appName = try #require(configuration.applicationNameForUserAgent)

        #expect(appName.contains("Mobi"))
        #expect(appName.hasSuffix(WLED.WebView.userAgentApplicationName))
    }

    @Test func makeConfigurationEnablesMaximizeCompatibilitySecurityMode() {
        let configuration = WLED.WebView.makeConfiguration()

        if #available(iOS 26.4, *) {
            #expect(configuration.defaultWebpagePreferences.securityRestrictionMode == .maximizeCompatibility)
        }
    }

    @Test(arguments: [
        ("http://192.168.1.50/", "http://192.168.1.50"),
        ("http://192.168.1.50/#Presets", "http://192.168.1.50"),
        ("http://192.168.1.50/settings", "http://192.168.1.50")
    ])
    func shouldReloadCurrentPageReturnsTrueForSameOriginVariations(
        currentUrlString: String,
        targetUrlString: String
    ) throws {
        let currentUrl = try #require(URL(string: currentUrlString))
        let targetUrl = try #require(URL(string: targetUrlString))

        let result = WLED.WebView.shouldReloadCurrentPage(
            isError: false,
            hasCurrentItem: true,
            currentUrl: currentUrl,
            targetUrl: targetUrl
        )

        #expect(result == true)
    }

    @Test(arguments: [
        (true, true, "http://192.168.1.50/", "http://192.168.1.50"),
        (false, false, "http://192.168.1.50/", "http://192.168.1.50"),
        (false, true, nil as String?, "http://192.168.1.50"),
        (false, true, "http://192.168.1.99/", "http://192.168.1.50"),
        (false, true, "http://192.168.1.50:8080/", "http://192.168.1.50"),
        (false, true, "https://192.168.1.50/", "http://192.168.1.50")
    ])
    func shouldReloadCurrentPageReturnsFalseWhenFreshLoadIsRequired(
        isError: Bool,
        hasCurrentItem: Bool,
        currentUrlString: String?,
        targetUrlString: String
    ) throws {
        let currentUrl = currentUrlString.flatMap(URL.init(string:))
        let targetUrl = try #require(URL(string: targetUrlString))

        let result = WLED.WebView.shouldReloadCurrentPage(
            isError: isError,
            hasCurrentItem: hasCurrentItem,
            currentUrl: currentUrl,
            targetUrl: targetUrl
        )

        #expect(result == false)
    }

    @Test func performReloadIfNeededDeduplicatesConsecutiveCallsWhilePending() {
        var reload = true
        let webView = WLED.WebView(
            url: URL(string: "http://192.168.1.50"),
            reload: Binding(get: { reload }, set: { reload = $0 }),
            isError: .constant(false),
            isLoading: .constant(false),
            isDownloading: .constant(false),
            downloadCompleted: { _ in }
        )
        let coordinator = webView.makeCoordinator()
        let spyWebView = SpyWKWebView()

        webView.performReloadIfNeeded(on: spyWebView, coordinator: coordinator)
        webView.performReloadIfNeeded(on: spyWebView, coordinator: coordinator)

        #expect(spyWebView.loadCount == 1)
        #expect(coordinator.isReloadPending == true)
    }

    // MARK: - Temporary Download Files

    @Test(arguments: [
        ("cfg.json", "cfg.json"),
        ("README", "README"),
        ("wled_cfg_mini sapin de noël.json", "wled_cfg_mini sapin de noël.json"),
        ("../../etc/passwd", "passwd"),
        ("..\\..\\backup.json", "backup.json"),
        ("", "download"),
        ("   ", "download"),
        (".", "download"),
        ("..", "download"),
        ("/", "download")
    ])
    func sanitizedFilenameNormalizesPathsAndFallbacks(input: String, expected: String) {
        #expect(WLED.WebView.Coordinator.sanitizedFilename(input) == expected)
    }

    @Test func makeTemporaryDownloadURLCreatesUniqueContainersAndPreservesFilename() throws {
        let base = makeTemporaryBaseDirectory()
        defer { try? FileManager.default.removeItem(at: base) }

        let first = try WLED.WebView.Coordinator.makeTemporaryDownloadURL(suggestedFilename: "cfg.json", baseDirectory: base)
        let second = try WLED.WebView.Coordinator.makeTemporaryDownloadURL(suggestedFilename: "cfg.json", baseDirectory: base)

        #expect(first.lastPathComponent == "cfg.json")
        #expect(second.lastPathComponent == "cfg.json")
        #expect(first.deletingLastPathComponent() != second.deletingLastPathComponent())
        #expect(FileManager.default.fileExists(atPath: first.deletingLastPathComponent().path(percentEncoded: false)))
    }

    @Test func removeTemporaryContainerDeletesWledDownloadDirectory() throws {
        let base = makeTemporaryBaseDirectory()
        defer { try? FileManager.default.removeItem(at: base) }

        let tempFile = try WLED.WebView.Coordinator.makeTemporaryDownloadURL(suggestedFilename: "presets.json", baseDirectory: base)
        try Data("{}".utf8).write(to: tempFile)

        WLED.WebView.Coordinator.removeTemporaryDownloadContainer(for: tempFile)

        #expect(!FileManager.default.fileExists(atPath: tempFile.deletingLastPathComponent().path(percentEncoded: false)))
    }

    @Test func removeTemporaryContainerPreservesFilesOutsideWledDownloads() throws {
        let base = makeTemporaryBaseDirectory()
        defer { try? FileManager.default.removeItem(at: base) }
        try FileManager.default.createDirectory(at: base, withIntermediateDirectories: true)

        let outsideFile = base.appending(path: "keep.json", directoryHint: .notDirectory)
        try Data("{}".utf8).write(to: outsideFile)

        WLED.WebView.Coordinator.removeTemporaryDownloadContainer(for: outsideFile)

        #expect(FileManager.default.fileExists(atPath: outsideFile.path(percentEncoded: false)))
    }

    // MARK: - Helpers

    private func makeTemporaryBaseDirectory() -> URL {
        FileManager.default.temporaryDirectory
            .appending(path: "wled-tests-\(UUID().uuidString)", directoryHint: .isDirectory)
    }

    private final class SpyWKWebView: WKWebView {
        private(set) var loadCount = 0

        override func load(_ request: URLRequest) -> WKNavigation? {
            loadCount += 1
            return nil
        }
    }

    private func makeCoordinator(
        isError: Binding<Bool> = .constant(false),
        isLoading: Binding<Bool> = .constant(false)
    ) -> WLED.WebView.Coordinator {
        let webView = WLED.WebView(
            url: URL(string: "http://192.168.1.50"),
            reload: .constant(false),
            isError: isError,
            isLoading: isLoading,
            isDownloading: .constant(false),
            downloadCompleted: { _ in }
        )
        return webView.makeCoordinator()
    }
}
