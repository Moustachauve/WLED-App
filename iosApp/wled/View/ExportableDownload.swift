import CoreTransferable
import Foundation
import UniformTypeIdentifiers

struct ExportableDownload: Transferable, Sendable, Equatable {
    static let temporaryFolderName = "wled-downloads"

    let fileURL: URL

    var suggestedFilename: String {
        fileURL.lastPathComponent
    }

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(exportedContentType: .data) { item in
            SentTransferredFile(item.fileURL)
        }
        .suggestedFileName { $0.suggestedFilename }
    }

    static func makeTemporaryDownloadURL(
        suggestedFilename: String,
        baseDirectory: URL = FileManager.default.temporaryDirectory
    ) throws -> URL {
        let safeFilename = sanitizedFilename(suggestedFilename)
        let directory = baseDirectory
            .appending(path: temporaryFolderName, directoryHint: .isDirectory)
            .appending(path: UUID().uuidString, directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        return directory.appending(path: safeFilename, directoryHint: .notDirectory)
    }

    static func removeTemporaryContainer(for fileURL: URL) {
        let container = fileURL.deletingLastPathComponent()
        guard container.deletingLastPathComponent().lastPathComponent == temporaryFolderName else {
            return
        }
        try? FileManager.default.removeItem(at: container)
    }

    static func sanitizedFilename(_ rawFilename: String) -> String {
        let normalized = rawFilename.replacing("\\", with: "/")
        let candidate = (normalized as NSString).lastPathComponent
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if candidate.isEmpty || candidate == "." || candidate == ".." || candidate == "/" {
            return "download"
        }
        return candidate
    }
}
