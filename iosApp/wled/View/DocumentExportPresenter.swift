import SwiftUI
import UIKit

struct DocumentExportPresenter: UIViewControllerRepresentable {
    let export: ExportableDownload?
    let onPresented: () -> Void
    let onSaved: (URL) -> Void
    let onCancelled: () -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIViewController(context: Context) -> AnchorViewController {
        let controller = AnchorViewController()
        controller.onAppear = { [weak coordinator = context.coordinator, weak controller] in
            guard let coordinator, let controller, let export = coordinator.parent.export else { return }
            coordinator.presentIfNeeded(export, on: controller)
        }
        return controller
    }

    func updateUIViewController(_ uiViewController: AnchorViewController, context: Context) {
        context.coordinator.parent = self
        guard let export else {
            context.coordinator.reset()
            return
        }
        context.coordinator.presentIfNeeded(export, on: uiViewController)
    }

    static func dismantleUIViewController(_ uiViewController: AnchorViewController, coordinator: Coordinator) {
        coordinator.cancelPendingTasks()
    }

    final class AnchorViewController: UIViewController {
        private(set) var isVisible = false
        var onAppear: (() -> Void)?

        override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            isVisible = true
            onAppear?()
        }

        override func viewWillDisappear(_ animated: Bool) {
            super.viewWillDisappear(animated)
            isVisible = false
        }
    }

    @MainActor
    final class Coordinator: NSObject, UIDocumentPickerDelegate {
        var parent: DocumentExportPresenter
        private var presentedFileURL: URL?
        private var retryTask: Task<Void, Never>?
        private var dismissTask: Task<Void, Never>?

        init(_ parent: DocumentExportPresenter) {
            self.parent = parent
        }

        func reset() {
            cancelPendingTasks()
            presentedFileURL = nil
        }

        func cancelPendingTasks() {
            retryTask?.cancel()
            retryTask = nil
            dismissTask?.cancel()
            dismissTask = nil
        }

        func presentIfNeeded(_ export: ExportableDownload, on presenter: AnchorViewController) {
            guard presentedFileURL != export.fileURL, presenter.isVisible, presenter.viewIfLoaded?.window != nil else {
                return
            }
            if isBusy(presenter) {
                scheduleRetry(for: export, on: presenter)
                return
            }

            retryTask?.cancel()
            retryTask = nil
            presentedFileURL = export.fileURL
            let picker = UIDocumentPickerViewController(forExporting: [export.fileURL], asCopy: true)
            picker.delegate = self
            presenter.present(picker, animated: true) { [weak self] in
                self?.parent.onPresented()
            }
        }

        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            guard let sourceURL = presentedFileURL else { return }
            let savedURL = urls.first ?? sourceURL
            completeAfterDismissal(of: controller) { [weak self] in
                self?.parent.onSaved(savedURL)
            }
        }

        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
            guard presentedFileURL != nil else { return }
            completeAfterDismissal(of: controller) { [weak self] in
                self?.parent.onCancelled()
            }
        }

        private func isBusy(_ presenter: UIViewController) -> Bool {
            presenter.presentedViewController != nil || presenter.transitionCoordinator != nil
        }

        private func scheduleRetry(for export: ExportableDownload, on presenter: AnchorViewController) {
            guard retryTask == nil else { return }
            retryTask = Task { [weak self, weak presenter] in
                while !Task.isCancelled,
                      let self,
                      let presenter,
                      self.parent.export == export,
                      self.isBusy(presenter) {
                    try? await Task.sleep(for: .milliseconds(50))
                }
                guard !Task.isCancelled, let self else { return }
                self.retryTask = nil
                guard let presenter, self.parent.export == export else { return }
                self.presentIfNeeded(export, on: presenter)
            }
        }

        // UIDocumentPickerViewController can invoke delegate methods before self-dismissal finishes;
        // wait until dismissal completes so queued exports or error alerts do not collide with it.
        private func completeAfterDismissal(
            of controller: UIDocumentPickerViewController,
            action: @escaping @MainActor () -> Void
        ) {
            guard dismissTask == nil else { return }
            if controller.presentingViewController == nil {
                presentedFileURL = nil
                action()
                return
            }
            dismissTask = Task { [weak self, weak controller] in
                while !Task.isCancelled, let controller, controller.presentingViewController != nil {
                    try? await Task.sleep(for: .milliseconds(50))
                }
                guard !Task.isCancelled, let self else { return }
                self.dismissTask = nil
                self.presentedFileURL = nil
                action()
            }
        }
    }
}
