import Foundation
import Network
import OSLog
import Shared

private let logger = Logger(
    subsystem: Bundle.main.bundleIdentifier ?? "ca.cgagnier.wled-native",
    category: "UdpSoundSyncSender"
)

/// Unicast UDP destination resolved for a single WLED device.
struct SoundSyncTarget: Hashable, Sendable {
    let address: String
    let port: UInt16

    init(address: String, port: UInt16 = UInt16(UdpSoundSyncPacket.Companion.shared.DEFAULT_PORT)) {
        self.address = address
        self.port = port
    }

    init?(from target: Shared.SoundSyncUnicastTarget) {
        guard let port = UInt16(exactly: target.port), port > 0 else { return nil }
        self.address = target.address
        self.port = port
    }
}

/// Sends UDP Sound Sync V2 packets to WLED devices.
///
/// Sends unicast UDP datagrams to each selected visible WLED device on its detected Sound Sync UDP
/// port (defaulting to 11988). On iOS 14+, sending IP multicast to `239.0.0.1` requires the
/// restricted `com.apple.developer.networking.multicast` entitlement; because WLED's Sound Sync V2
/// receiver accepts both multicast and unicast packets on its configured UDP port, unicast delivery
/// works reliably across all discovered devices without requiring special entitlements.
actor UdpSoundSyncSender {

    // MARK: - Constants

    private static let frameCounterOffset = Int(UdpSoundSyncPacket.Companion.shared.OFFSET_FRAME_COUNTER)
    private static let reconnectBackoff: Duration = .seconds(2)

    // MARK: - Properties

    private var targetEndpoints: Set<SoundSyncTarget> = []
    private var unicastConnections: [SoundSyncTarget: NWConnection] = [:]
    private var retryAfter: [SoundSyncTarget: ContinuousClock.Instant] = [:]
    private var frameCounter: UInt8 = 0
    private var isClosed = false

    // MARK: - Public API

    /// Sends a sound sync packet to all unicast targets.
    /// The packet's frame counter is overridden with an auto-incrementing value.
    func sendPacket(packetData: Data) {
        guard !isClosed, packetData.count > Self.frameCounterOffset else { return }

        reconnectFailedTargetsIfNeeded()

        var payload = packetData
        payload[Self.frameCounterOffset] = frameCounter
        frameCounter &+= 1

        for (_, connection) in unicastConnections where connection.state == .ready {
            connection.send(
                content: payload,
                completion: .contentProcessed { error in
                    if let error {
                        logger.warning("Failed to send unicast packet: \(error.localizedDescription)")
                    }
                }
            )
        }
    }

    /// Updates the list of unicast target endpoints (e.g., when the device list or ports change).
    func updateUnicastTargets(_ targets: [SoundSyncTarget]) {
        guard !isClosed else { return }

        let newTargetSet = Set(targets)
        targetEndpoints = newTargetSet

        for (target, connection) in unicastConnections where !newTargetSet.contains(target) {
            connection.stateUpdateHandler = nil
            connection.cancel()
            unicastConnections.removeValue(forKey: target)
        }
        retryAfter = retryAfter.filter { newTargetSet.contains($0.key) }

        for target in newTargetSet where unicastConnections[target] == nil {
            retryAfter.removeValue(forKey: target)
            guard let connection = createConnection(to: target) else { continue }
            unicastConnections[target] = connection
        }
    }

    /// Closes all connections and releases resources.
    func close() {
        guard !isClosed else { return }
        isClosed = true
        targetEndpoints.removeAll()
        retryAfter.removeAll()
        for (_, connection) in unicastConnections {
            connection.stateUpdateHandler = nil
            connection.cancel()
        }
        unicastConnections.removeAll()
    }

    // MARK: - Private

    private func reconnectFailedTargetsIfNeeded() {
        guard !retryAfter.isEmpty else { return }
        let now = ContinuousClock.now
        for target in targetEndpoints where unicastConnections[target] == nil {
            if let nextRetry = retryAfter[target], now < nextRetry {
                continue
            }
            retryAfter.removeValue(forKey: target)
            if let connection = createConnection(to: target) {
                unicastConnections[target] = connection
            }
        }
    }

    private func createConnection(to target: SoundSyncTarget) -> NWConnection? {
        guard let nwPort = NWEndpoint.Port(rawValue: target.port) else {
            logger.error("Invalid UDP port: \(target.port)")
            return nil
        }
        let endpoint = NWEndpoint.hostPort(host: NWEndpoint.Host(target.address), port: nwPort)
        let connection = NWConnection(to: endpoint, using: .udp)
        connection.stateUpdateHandler = { [weak self] state in
            Task { [weak self] in
                await self?.handleConnectionState(state, for: target)
            }
        }
        connection.start(queue: .global(qos: .userInitiated))
        return connection
    }

    private func handleConnectionState(_ state: NWConnection.State, for target: SoundSyncTarget) {
        guard !isClosed else { return }
        switch state {
        case .ready:
            logger.debug("Connection ready: \(target.address):\(target.port)")
        case .failed(let error):
            logger.warning("Connection failed (\(target.address):\(target.port)): \(error.localizedDescription)")
            if let connection = unicastConnections.removeValue(forKey: target) {
                connection.stateUpdateHandler = nil
                connection.cancel()
                if targetEndpoints.contains(target) {
                    retryAfter[target] = ContinuousClock.now + Self.reconnectBackoff
                }
            }
        default:
            break
        }
    }
}
