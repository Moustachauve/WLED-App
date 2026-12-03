import AVFAudio
import Foundation
import Shared
import Testing
@testable import WLED

@MainActor
struct SoundSyncViewModelTests {

    let database: AppDatabase

    init() {
        self.database = AppDatabase(inMemory: true, deviceApiFactory: .stubbed)
    }

    @Test func observeLoadsPersistedGainWhenNotRunning() async throws {
        try await database.userPreferencesRepository.updateSoundSyncGain(gain: 4.5)
        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)

        try await runObserveUntil(viewModel: viewModel, manager: manager) {
            viewModel.gain == 4.5
        }

        #expect(await manager.getState().gain == 4.5)
    }

    @Test func observeLoadsPersistedAgcModeWhileAgcDisabled() async throws {
        try await database.userPreferencesRepository.updateSoundSyncAgcEnabled(enabled: false)
        try await database.userPreferencesRepository.updateSoundSyncAgcMode(mode: .vivid)
        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)

        try await runObserveUntil(viewModel: viewModel, manager: manager) {
            !viewModel.agcEnabled && viewModel.agcMode == .vivid
        }

        let managerState = await manager.getState()
        #expect(!managerState.agcEnabled)
        #expect(managerState.agcMode == .vivid)
    }

    @Test func observeLoadsPersistedSquelchWhenNotRunning() async throws {
        try await database.userPreferencesRepository.updateSoundSyncSquelch(squelch: 35)
        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)

        try await runObserveUntil(viewModel: viewModel, manager: manager) {
            viewModel.squelch == 35
        }

        #expect(await manager.getState().squelch == 35)
    }

    @Test func observePreservesLiveGainWhenAlreadyRunning() async throws {
        try await database.userPreferencesRepository.updateSoundSyncGain(gain: 1.0)
        let runningState = SoundSyncState(isRunning: true, gain: 7.5, agcEnabled: false)
        let manager = FakeSoundSyncManager(initialState: runningState)
        let viewModel = makeViewModel(manager: manager)

        try await runObserveUntil(viewModel: viewModel, manager: manager) {
            viewModel.isRunning && viewModel.gain == 7.5
        }

        #expect(await manager.getState().gain == 7.5)
    }

    @Test func observePreservesLiveAgcModeWhenAlreadyRunning() async throws {
        try await database.userPreferencesRepository.updateSoundSyncAgcEnabled(enabled: false)
        try await database.userPreferencesRepository.updateSoundSyncAgcMode(mode: .normal)
        let runningState = SoundSyncState(isRunning: true, gain: 1.0, agcEnabled: true, agcMode: .lazy)
        let manager = FakeSoundSyncManager(initialState: runningState)
        let viewModel = makeViewModel(manager: manager)

        try await runObserveUntil(viewModel: viewModel, manager: manager) {
            viewModel.isRunning && viewModel.agcEnabled && viewModel.agcMode == .lazy
        }

        let managerState = await manager.getState()
        #expect(managerState.agcEnabled)
        #expect(managerState.agcMode == .lazy)
    }

    @Test func observePreservesLiveSquelchWhenAlreadyRunning() async throws {
        try await database.userPreferencesRepository.updateSoundSyncSquelch(squelch: 10)
        let runningState = SoundSyncState(isRunning: true, squelch: 48)
        let manager = FakeSoundSyncManager(initialState: runningState)
        let viewModel = makeViewModel(manager: manager)

        try await runObserveUntil(viewModel: viewModel, manager: manager) {
            viewModel.isRunning && viewModel.squelch == 48
        }

        #expect(await manager.getState().squelch == 48)
    }

    @Test func setAgcModeUpdatesManagerAndPersistsPreference() async throws {
        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)

        viewModel.setAgcMode(.lazy)

        try await waitUntil {
            let managerMode = await manager.getState().agcMode
            let persistedMode = await database.userPreferencesRepository.soundSyncAgcMode.firstValue()
            return managerMode == .lazy && persistedMode == .lazy
        }
        #expect(viewModel.agcMode == .lazy)
    }

    @Test func stepSquelchUpdatesManagerAndPersistsPreference() async throws {
        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)

        viewModel.stepSquelch(to: 42)

        try await waitUntil {
            let managerSquelch = await manager.getState().squelch
            let persistedSquelch = await database.userPreferencesRepository.soundSyncSquelch.firstValue()?.int32Value
            return managerSquelch == 42 && persistedSquelch == 42
        }
        #expect(viewModel.squelch == 42)
    }

    @Test func saveSquelchPersistsLiveSquelchValue() async throws {
        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)

        viewModel.updateLiveSquelch(65)
        viewModel.saveSquelch()

        try await waitUntil {
            let managerSquelch = await manager.getState().squelch
            let persistedSquelch = await database.userPreferencesRepository.soundSyncSquelch.firstValue()?.int32Value
            return managerSquelch == 65 && persistedSquelch == 65
        }
        #expect(viewModel.squelch == 65)
    }

    @Test func startWhenPermissionDeniedOpensSettingsAndDoesNotStart() async throws {
        var didOpenSettings = false
        let manager = FakeSoundSyncManager(permission: .denied)
        let viewModel = try await makeReadyToStartViewModel(manager: manager) {
            didOpenSettings = true
        }

        await viewModel.start()

        #expect(didOpenSettings)
        #expect(!viewModel.isRunning)
        #expect(await manager.startCallCount == 0)
    }

    @Test func startWhenPermissionRequestRefusedDoesNotStart() async throws {
        let manager = FakeSoundSyncManager(
            permission: .undetermined,
            requestPermissionResult: false
        )
        let viewModel = try await makeReadyToStartViewModel(manager: manager)

        await viewModel.start()

        #expect(!viewModel.isRunning)
        #expect(await manager.startCallCount == 0)
    }

    @Test func startWhenNoDevicesSelectedDoesNotStart() async throws {
        let device = Shared.Device(macAddress: "aabbccddeeff", address: "192.168.1.50", isHidden: false)
        try await database.insertDevicesAndSetStatuses([(device, .connected)])
        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)

        await viewModel.start()

        #expect(!viewModel.canStart)
        #expect(!viewModel.isRunning)
        #expect(await manager.startCallCount == 0)
    }

    @Test func startWhenManagerFailsToStartSetsErrorMessageAndKeepsRunningFalse() async throws {
        let manager = FakeSoundSyncManager(startResult: false)
        let viewModel = try await makeReadyToStartViewModel(manager: manager)

        await viewModel.start()

        #expect(!viewModel.isRunning)
        #expect(viewModel.errorMessage == "Capture failed")
    }

    @Test func startFiltersOutUnselectedHiddenAndOfflineDevicesAndUpdatesRunningState() async throws {
        let selectedOnline = Shared.Device(
            macAddress: "aabbccddeeff",
            address: "192.168.1.50",
            isHidden: false
        )
        let unselectedOnline = Shared.Device(
            macAddress: "001122334455",
            address: "192.168.1.51",
            isHidden: false
        )
        let hiddenOnline = Shared.Device(
            macAddress: "112233445566",
            address: "192.168.1.52",
            isHidden: true
        )
        let offlineSelected = Shared.Device(
            macAddress: "665544332211",
            address: "192.168.1.53",
            isHidden: false
        )
        try await database.insertDevicesAndSetStatuses([
            (selectedOnline, .connected),
            (unselectedOnline, .connected),
            (hiddenOnline, .connected),
            (offlineSelected, .disconnected)
        ])

        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)
        viewModel.setSelectedDeviceMacs(["aabbccddeeff", "112233445566", "665544332211"])

        await viewModel.start()

        #expect(viewModel.isRunning)
        #expect(await manager.lastStartedTargets == [SoundSyncTarget(address: "192.168.1.50")])
        await viewModel.stop()
    }

    @Test func startFetchesPerDevicePortAndUpdatesTargetLive() async throws {
        let host = "soundsync-port-\(UUID().uuidString.lowercased()).test"
        StubURLProtocol.register(
            .http(statusCode: 200, body: #"{"um":{"AudioReactive":{"enabled":true,"sync":{"port":12345,"mode":2}}}}"#),
            for: host
        )
        let device = Shared.Device(macAddress: "aabbccddeeff", address: host, isHidden: false)
        try await database.insertDevicesAndSetStatuses([(device, .connected)])

        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)
        viewModel.setSelectedDeviceMacs(["aabbccddeeff"])

        await viewModel.start()

        #expect(viewModel.isRunning)
        try await waitUntil {
            await manager.lastStartedTargets == [SoundSyncTarget(address: host, port: 12345)]
        }
        #expect(viewModel.incompatibleSelectedDevices.isEmpty)
        await viewModel.stop()
    }

    @Test func recheckTargetConfigsBypassesFreshCacheAndClearsResolvedWarnings() async throws {
        let host = "soundsync-recheck-\(UUID().uuidString.lowercased()).test"
        StubURLProtocol.register(
            .http(statusCode: 200, body: #"{"um":{"AudioReactive":{"enabled":true,"sync":{"port":11988,"mode":2}}}}"#),
            for: host
        )
        let device = Shared.Device(macAddress: "01", address: host, isHidden: false, originalName: "Desk")
        try await database.insertDevicesAndSetStatuses([(device, .connected)])

        let viewModel = makeViewModel(manager: FakeSoundSyncManager())
        viewModel.setSelectedDeviceMacs(["01"])

        await viewModel.refreshTargetConfigs()
        #expect(viewModel.deviceConfigs["01"]?.port == 11988)

        StubURLProtocol.register(
            .http(statusCode: 200, body: #"{"um":{"AudioReactive":{"enabled":true,"sync":{"port":12345,"mode":2}}}}"#),
            for: host
        )
        await viewModel.recheckTargetConfigs()

        #expect(viewModel.deviceConfigs["01"]?.port == 12345)
        #expect(!viewModel.isRecheckingConfigs)
        #expect(viewModel.incompatibleSelectedDevices.isEmpty)
    }

    @Test func refreshTargetConfigsPopulatesWarningsOnlyForOnlineSelectedDevices() async throws {
        let onlineHost = "soundsync-warn-online-\(UUID().uuidString.lowercased()).test"
        let offlineHost = "soundsync-warn-offline-\(UUID().uuidString.lowercased()).test"
        StubURLProtocol.register(
            .http(statusCode: 200, body: #"{"um":{"AudioReactive":{"enabled":true,"sync":{"port":11988,"mode":0}}}}"#),
            for: onlineHost
        )
        let online = Shared.Device(macAddress: "01", address: onlineHost, isHidden: false, originalName: "Desk")
        let offline = Shared.Device(macAddress: "02", address: offlineHost, isHidden: false, originalName: "Shelf")
        try await database.insertDevicesAndSetStatuses([(online, .connected), (offline, .disconnected)])

        let viewModel = makeViewModel(manager: FakeSoundSyncManager())
        viewModel.setSelectedDeviceMacs(["01", "02"])

        await viewModel.refreshTargetConfigs()

        #expect(viewModel.incompatibleSelectedDevices.count == 1)
        #expect(viewModel.incompatibleSelectedDevices.first?.device.device.macAddress == "01")
        #expect(viewModel.incompatibleSelectedDevices.first?.issue == .syncDisabled)
    }

    @Test(
        arguments: [
            (true, true, Float(5.5)),
            (true, false, Float(2.0)),
            (false, true, Float(2.0))
        ]
    )
    func observeReflectsDisplayedGainForRunningAndAgcStates(
        isRunning: Bool,
        agcEnabled: Bool,
        expectedDisplayedGain: Float
    ) async throws {
        try await database.userPreferencesRepository.updateSoundSyncGain(gain: 2.0)
        try await database.userPreferencesRepository.updateSoundSyncAgcEnabled(enabled: agcEnabled)
        let initialState = SoundSyncState(
            isRunning: isRunning,
            gain: 2.0,
            effectiveGain: 5.5,
            agcEnabled: agcEnabled
        )
        let manager = FakeSoundSyncManager(initialState: initialState)
        let viewModel = makeViewModel(manager: manager)

        try await runObserveUntil(viewModel: viewModel, manager: manager) {
            viewModel.isRunning == isRunning &&
                viewModel.agcEnabled == agcEnabled &&
                viewModel.displayedGain == expectedDisplayedGain
        }

        #expect(viewModel.gain == 2.0)
    }
}

@MainActor
struct SoundSyncViewModelSelectionTests {

    let database: AppDatabase

    init() {
        self.database = AppDatabase(inMemory: true, deviceApiFactory: .stubbed)
    }

    @Test func setSelectedDeviceMacsPersistsPreference() async throws {
        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)

        viewModel.setSelectedDeviceMacs(["01", "02"])

        try await waitUntil {
            let persisted = await database.userPreferencesRepository.soundSyncTargetMacs.firstValue()
            return persisted == Set(["01", "02"])
        }
    }

    @Test func canStartBecomesTrueWhenVisibleDeviceSelected() async throws {
        let device = Shared.Device(macAddress: "01", address: "192.168.1.10", isHidden: false, originalName: "Beta")
        try await database.insertDevicesAndSetStatuses([(device, .connected)])
        let viewModel = makeViewModel(manager: FakeSoundSyncManager())

        viewModel.setSelectedDeviceMacs(["01"])

        #expect(viewModel.canStart)
    }

    @Test(arguments: [
        (true, ["01", "02"]),
        (false, ["02", "01"])
    ])
    func selectedDevicesOrdersByShowOfflineDevicesLast(
        showOfflineDevicesLast: Bool,
        expectedMacs: [String]
    ) async throws {
        let online = Shared.Device(macAddress: "01", address: "192.168.1.10", isHidden: false, originalName: "Beta")
        let offline = Shared.Device(
            macAddress: "02",
            address: "192.168.1.11",
            isHidden: false,
            originalName: "Alpha",
            lastSeen: 0
        )
        try await database.insertDevicesAndSetStatuses([(online, .connected), (offline, .disconnected)])
        let viewModel = makeViewModel(manager: FakeSoundSyncManager())
        viewModel.showOfflineDevicesLast = showOfflineDevicesLast
        viewModel.setSelectedDeviceMacs(["01", "02"])

        #expect(viewModel.selectedDevices.map { $0.device.macAddress } == expectedMacs)
    }

    @Test func stopResetsRunningState() async throws {
        let manager = FakeSoundSyncManager()
        let viewModel = try await makeReadyToStartViewModel(manager: manager)
        await viewModel.start()

        await viewModel.stop()

        #expect(!viewModel.isRunning)
    }

    @Test func externalStopCancelsDeviceObservation() async throws {
        let manager = FakeSoundSyncManager()
        let viewModel = try await makeReadyToStartViewModel(manager: manager)
        let observeTask = Task { await viewModel.observe() }
        defer { observeTask.cancel() }

        await viewModel.start()
        try await waitUntil { viewModel.isRunning }
        #expect(viewModel.deviceObservationTask != nil)

        await manager.stop()
        try await waitUntil { !viewModel.isRunning }
        #expect(viewModel.deviceObservationTask == nil)
    }

    @Test func observeFetchesConfigPortWhenOfflineSelectedDeviceComesOnline() async throws {
        let host1 = "soundsync-online-\(UUID().uuidString.lowercased()).test"
        let host2 = "soundsync-rejoin-\(UUID().uuidString.lowercased()).test"
        StubURLProtocol.register(
            .http(statusCode: 200, body: #"{"um":{"AudioReactive":{"enabled":true,"sync":{"port":12000,"mode":2}}}}"#),
            for: host1
        )
        StubURLProtocol.register(
            .http(statusCode: 200, body: #"{"um":{"AudioReactive":{"enabled":true,"sync":{"port":12001,"mode":2}}}}"#),
            for: host2
        )
        let device1 = Shared.Device(macAddress: "01", address: host1, isHidden: false)
        let device2 = Shared.Device(macAddress: "02", address: host2, isHidden: false)
        try await database.insertDevicesAndSetStatuses([(device1, .connected), (device2, .disconnected)])
        try await database.userPreferencesRepository.updateSoundSyncTargetMacs(macAddresses: ["01", "02"])

        let manager = FakeSoundSyncManager()
        let viewModel = makeViewModel(manager: manager)
        let observeTask = Task { await viewModel.observe() }
        defer { observeTask.cancel() }

        try await waitUntil { viewModel.selectedDeviceMacs == ["01", "02"] }
        await viewModel.start()
        try await waitUntil {
            await manager.lastStartedTargets == [SoundSyncTarget(address: host1, port: 12000)]
        }

        database.deviceConnectionManager.updateDeviceState(
            deviceWithState: Shared.DeviceWithState(
                device: device2,
                stateInfo: nil,
                websocketStatus: .connected,
                updateVersionTag: nil
            )
        )

        try await waitUntil {
            await manager.lastStartedTargets == [
                SoundSyncTarget(address: host1, port: 12000),
                SoundSyncTarget(address: host2, port: 12001)
            ]
        }
        await viewModel.stop()
    }

    private func makeViewModel(manager: FakeSoundSyncManager) -> SoundSyncViewModel {
        SoundSyncViewModel(
            soundSyncManager: manager,
            userPreferencesRepository: database.userPreferencesRepository,
            deviceConnectionManager: database.deviceConnectionManager,
            deviceConfigService: database.soundSyncDeviceConfigService
        )
    }

    private func makeReadyToStartViewModel(manager: FakeSoundSyncManager) async throws -> SoundSyncViewModel {
        let device = Shared.Device(macAddress: "aabbccddeeff", address: "192.168.1.50", isHidden: false)
        try await database.insertDevicesAndSetStatuses([(device, .connected)])
        let viewModel = makeViewModel(manager: manager)
        viewModel.setSelectedDeviceMacs(["aabbccddeeff"])
        return viewModel
    }
}

// MARK: - Helpers

private extension SoundSyncViewModelTests {
    func makeReadyToStartViewModel(
        manager: FakeSoundSyncManager,
        openSettings: @escaping @MainActor () -> Void = {}
    ) async throws -> SoundSyncViewModel {
        let device = Shared.Device(macAddress: "aabbccddeeff", address: "192.168.1.50", isHidden: false)
        try await database.insertDevicesAndSetStatuses([(device, .connected)])
        let viewModel = makeViewModel(manager: manager, openSettings: openSettings)
        viewModel.setSelectedDeviceMacs(["aabbccddeeff"])
        return viewModel
    }

    func makeViewModel(
        manager: FakeSoundSyncManager,
        openSettings: @escaping @MainActor () -> Void = {}
    ) -> SoundSyncViewModel {
        SoundSyncViewModel(
            soundSyncManager: manager,
            userPreferencesRepository: database.userPreferencesRepository,
            deviceConnectionManager: database.deviceConnectionManager,
            deviceConfigService: database.soundSyncDeviceConfigService,
            openSettings: openSettings
        )
    }

    func runObserveUntil(
        viewModel: SoundSyncViewModel,
        manager: FakeSoundSyncManager,
        condition: @escaping @MainActor () -> Bool
    ) async throws {
        let observeTask = Task {
            await viewModel.observe()
        }
        defer { observeTask.cancel() }
        try await waitUntil(condition)
        await manager.finishStream()
        await observeTask.value
    }
}
