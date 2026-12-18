package com.guardian.parental.child.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.guardian.core.data.GuardianRepository
import com.guardian.core.notifications.NotificationHelper
import com.guardian.parental.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors
import javax.inject.Inject

/**
 * Guardian website filter (v1.3.0): a transparent, child-visible DNS filter.
 *
 * How it works: the VPN routes ONLY DNS traffic to 8.8.8.8 (advertised as
 * the DNS server) into a TUN interface. Each DNS query is checked against
 * the parent's blocked_domains list and the enabled filter_categories
 * (small built-in sample lists). Blocked domains get an NXDOMAIN answer;
 * everything else is forwarded to 8.8.8.8 through a protect()ed socket and
 * the real answer is relayed back. When the parent turns internet_pause
 * on, every DNS lookup is answered NXDOMAIN (Guardian itself is excluded
 * via addDisallowedApplication so sync/SOS keep working).
 *
 * Honest limits (also labelled in the child UI): this filters DNS only.
 * Apps that use DNS-over-HTTPS/TLS, Android Private DNS, hardcoded IPs or
 * IPv6 DNS can bypass it, and the category lists are small samples, not a
 * commercial blocklist. The child must grant Android's VPN consent, a
 * "Safenest filter on" notification + the system VPN key icon stay visible
 * the whole time, and the child can turn it off in Guardian Settings.
 */
@AndroidEntryPoint
class FilterVpnService : VpnService() {

    @Inject lateinit var repository: GuardianRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private var packetThread: Thread? = null
    // Recreated on each start: shutdown() kills it, and a reused service
    // instance must not keep a dead executor (allowed DNS would fail).
    private var forwardExecutor = Executors.newFixedThreadPool(2)
    private val writeLock = Any()

    @Volatile private var blockedDomains: Set<String> = emptySet()
    @Volatile private var filterCategories: Set<String> = emptySet()
    @Volatile private var internetPaused: Boolean = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        NotificationHelper.ensureChannels(this)
        // Foreground with a visible notification (specialUse on Android 14+,
        // dataSync below that; both declared in the manifest).
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    NOTIFICATION_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, buildNotification())
            }
        } catch (e: Exception) {
            // If FGS start is refused the VPN can still run; the system VPN
            // icon remains visible either way.
        }
        if (forwardExecutor.isShutdown) {
            forwardExecutor = Executors.newFixedThreadPool(2)
        }
        if (tunInterface == null) {
            if (!establishTunnel()) {
                // Keep the desired-state preference ON: clearing it here
                // silently undid a parent's remote enable whenever consent
                // was missing/revoked. The UI shows lastError + a
                // "Grant VPN permission" button instead.
                isRunning = false
                _lastError.value =
                    "Website filter could not start. Android VPN permission " +
                        "may be missing — open Safenest > Settings and tap " +
                        "\"Grant VPN permission\"."
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            observeRules()
            startPacketLoop()
        }
        isRunning = true
        _lastError.value = null
        return START_STICKY
    }

    override fun onRevoke() {
        // Child revoked VPN consent in Android Settings: stop cleanly.
        // Keep the desired-state preference; the UI shows the filter as
        // "needs VPN permission" with a grant button (turning it fully
        // off in Guardian Settings still needs the parent PIN).
        _lastError.value =
            "VPN permission was removed in Android Settings, so the " +
                "website filter is not running."

        shutdown()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        scope.cancel()
        super.onDestroy()
    }

    private fun establishTunnel(): Boolean {
        val configureIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = Builder()
            .setSession("Safenest filter")
            .setMtu(1500)
            .addAddress("10.8.0.2", 32)
            .addDnsServer(DNS_SERVER)
            .addRoute(DNS_SERVER, 32) // DNS only; other traffic is untouched
            .setConfigureIntent(configureIntent)
            .setBlocking(true)
        try {
            // Guardian's own traffic (sync, SOS, messages) never goes through
            // the filter, so internet pause can't cut the child off from us.
            builder.addDisallowedApplication(packageName)
        } catch (e: PackageManager.NameNotFoundException) {
            // Own package always exists; ignore.
        }
        tunInterface = try {
            builder.establish()
        } catch (e: Exception) {
            null
        }
        return tunInterface != null
    }

    /** Live rule updates: blocked domains, categories, internet pause. */
    private fun observeRules() {
        scope.launch {
            try {
                applyConfig(ChildRuleConfig.parse(repository.safetyRules.first()))
            } catch (e: Exception) {
                // Collector below will deliver the config.
            }
            repository.safetyRules.collect { rules ->
                val wasPaused = internetPaused
                applyConfig(ChildRuleConfig.parse(rules))
                if (isRunning && wasPaused != internetPaused) {
                    // Refresh the visible notification text.
                    try {
                        val manager = getSystemService(Context.NOTIFICATION_SERVICE)
                            as android.app.NotificationManager
                        manager.notify(NOTIFICATION_ID, buildNotification())
                    } catch (e: Exception) {
                        // Notification refresh is best-effort.
                    }
                }
            }
        }
    }

    private fun applyConfig(config: ChildRuleConfig) {
        blockedDomains = config.blockedDomains.toSet()
        filterCategories = config.filterCategories
        internetPaused = config.internetPaused
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (internetPaused) {
            "Internet is paused by your parent. Safenest messages and SOS still work."
        } else {
            "Website filter is on. Tap to open Safenest."
        }
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_SHARING)
            .setSmallIcon(com.guardian.core.R.drawable.ic_stat_guardian)
            .setContentTitle("Safenest filter on")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun shutdown() {
        isRunning = false
        try {
            tunInterface?.close()
        } catch (e: Exception) {
            // Already closed.
        }
        tunInterface = null
        packetThread?.interrupt()
        packetThread = null
        forwardExecutor.shutdownNow()
    }

    // ---- TUN packet handling (IPv4 / UDP / DNS only) ----

    private fun startPacketLoop() {
        val tun = tunInterface ?: return
        val input = FileInputStream(tun.fileDescriptor)
        val output = FileOutputStream(tun.fileDescriptor)
        packetThread = Thread({
            val buffer = ByteArray(32767)
            while (!Thread.currentThread().isInterrupted && tunInterface != null) {
                val length = try {
                    input.read(buffer)
                } catch (e: Exception) {
                    break
                }
                if (length <= 0) {
                    if (length < 0) break else continue
                }
                try {
                    handlePacket(buffer.copyOf(length), output)
                } catch (e: Exception) {
                    // One malformed packet must never kill the filter.
                }
            }
        }, "guardian-dns-filter").apply {
            isDaemon = true
            start()
        }
    }

    private fun handlePacket(packet: ByteArray, output: FileOutputStream) {
        if (packet.size < 20) return
        val version = (packet[0].toInt() shr 4) and 0x0F
        if (version != 4) return // IPv6 is not routed into this tunnel
        val headerLength = (packet[0].toInt() and 0x0F) * 4
        if (headerLength < 20 || packet.size < headerLength + 8) return
        if (packet[9].toInt() != 17) return // UDP only
        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val udpOffset = headerLength
        val srcPort = readShort(packet, udpOffset)
        val dstPort = readShort(packet, udpOffset + 2)
        if (dstPort != 53) return // only DNS enters the tunnel by route
        val udpLength = readShort(packet, udpOffset + 4)
        val dnsOffset = udpOffset + 8
        val dnsLength = minOf(udpLength - 8, packet.size - dnsOffset)
        if (dnsLength < 12) return
        val dnsQuery = packet.copyOfRange(dnsOffset, dnsOffset + dnsLength)

        val domain = parseQuestionName(dnsQuery)
        if (internetPaused || (domain != null && isBlocked(domain))) {
            writePacket(output, buildUdpPacket(dstIp, srcIp, 53, srcPort, nxDomainResponse(dnsQuery)))
            return
        }
        // Allowed: forward to the real DNS server off the read thread so a
        // slow lookup doesn't stall other queries.
        forwardExecutor.execute {
            val response = forwardQuery(dnsQuery)
            if (response != null) {
                try {
                    writePacket(output, buildUdpPacket(dstIp, srcIp, 53, srcPort, response))
                } catch (e: Exception) {
                    // Tunnel closed while forwarding.
                }
            }
        }
    }

    private fun forwardQuery(dnsQuery: ByteArray): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            protect(socket) // bypass the VPN so we don't loop into ourselves
            socket.soTimeout = 5000
            val server = InetAddress.getByName(DNS_SERVER)
            socket.send(DatagramPacket(dnsQuery, dnsQuery.size, server, 53))
            val buffer = ByteArray(2048)
            val responsePacket = DatagramPacket(buffer, buffer.size)
            socket.receive(responsePacket)
            buffer.copyOf(responsePacket.length)
        } catch (e: Exception) {
            null // timeout/network error: client resolver will retry
        } finally {
            try {
                socket?.close()
            } catch (e: Exception) {
                // Already closed.
            }
        }
    }

    private fun writePacket(output: FileOutputStream, packet: ByteArray) {
        synchronized(writeLock) {
            output.write(packet)
            output.flush()
        }
    }

    private fun isBlocked(domain: String): Boolean {
        val host = domain.lowercase().removeSuffix(".")
        if (blockedDomains.any { host == it || host.endsWith(".$it") }) return true
        return filterCategories.any { category ->
            CATEGORY_DOMAINS[category]?.any { host == it || host.endsWith(".$it") } == true
        }
    }

    /** Extracts the QNAME of the first DNS question, or null if malformed. */
    private fun parseQuestionName(dns: ByteArray): String? {
        if (dns.size < 13) return null
        val questionCount = readShort(dns, 4)
        if (questionCount < 1) return null
        val labels = mutableListOf<String>()
        var offset = 12
        while (offset < dns.size) {
            val labelLength = dns[offset].toInt() and 0xFF
            if (labelLength == 0) break
            if (labelLength and 0xC0 != 0) return null // compression: not in queries
            offset++
            if (offset + labelLength > dns.size) return null
            labels.add(String(dns, offset, labelLength, Charsets.US_ASCII))
            offset += labelLength
        }
        if (labels.isEmpty()) return null
        return labels.joinToString(".")
    }

    /** NXDOMAIN response echoing the question section of [query]. */
    private fun nxDomainResponse(query: ByteArray): ByteArray {
        // Find the end of the question section (QNAME + QTYPE + QCLASS).
        var offset = 12
        var questionEnd = -1
        while (offset < query.size) {
            val labelLength = query[offset].toInt() and 0xFF
            if (labelLength == 0) {
                questionEnd = offset + 1 + 4
                break
            }
            if (labelLength and 0xC0 != 0) break
            offset += 1 + labelLength
        }
        val response = if (questionEnd in 13..query.size) {
            query.copyOf(questionEnd)
        } else {
            query.copyOf(12)
        }
        // Flags: QR=1, RD copied by construction, RA=1, RCODE=3 (NXDOMAIN).
        response[2] = 0x81.toByte()
        response[3] = 0x83.toByte()
        if (response.size == 12) {
            response[4] = 0
            response[5] = 0 // QDCOUNT
        }
        response[6] = 0; response[7] = 0   // ANCOUNT
        response[8] = 0; response[9] = 0   // NSCOUNT
        response[10] = 0; response[11] = 0 // ARCOUNT
        return response
    }

    /** Wraps [payload] in a minimal IPv4/UDP packet (UDP checksum 0). */
    private fun buildUdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLength = 20 + 8 + payload.size
        val packet = ByteArray(totalLength)
        packet[0] = 0x45 // IPv4, 20-byte header
        packet[1] = 0
        writeShort(packet, 2, totalLength)
        writeShort(packet, 4, 0) // identification
        writeShort(packet, 6, 0x4000) // don't fragment
        packet[8] = 64 // TTL
        packet[9] = 17 // UDP
        System.arraycopy(srcIp, 0, packet, 12, 4)
        System.arraycopy(dstIp, 0, packet, 16, 4)
        writeShort(packet, 10, ipChecksum(packet, 20))
        writeShort(packet, 20, srcPort)
        writeShort(packet, 22, dstPort)
        writeShort(packet, 24, 8 + payload.size)
        writeShort(packet, 26, 0) // UDP checksum disabled (valid for IPv4)
        System.arraycopy(payload, 0, packet, 28, payload.size)
        return packet
    }

    private fun ipChecksum(header: ByteArray, length: Int): Int {
        var sum = 0
        var i = 0
        while (i < length - 1) {
            sum += readShort(header, i)
            i += 2
        }
        while (sum shr 16 != 0) {
            sum = (sum and 0xFFFF) + (sum shr 16)
        }
        return sum.inv() and 0xFFFF
    }

    private fun readShort(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    private fun writeShort(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value shr 8).toByte()
        bytes[offset + 1] = value.toByte()
    }

    companion object {
        const val ACTION_STOP = "com.guardian.parental.child.STOP_FILTER_VPN"
        private const val NOTIFICATION_ID = 4201
        private const val DNS_SERVER = "8.8.8.8"

        /**
         * Small built-in sample lists per category. Deliberately labelled
         * as samples in the UI — this is not a commercial blocklist, and
         * parents can add exact domains via blocked_domains.
         */
        val CATEGORY_DOMAINS: Map<String, List<String>> = mapOf(
            "adult" to listOf(
                "pornhub.com", "xvideos.com", "xnxx.com", "redtube.com",
                "youporn.com", "onlyfans.com", "xhamster.com", "spankbang.com"
            ),
            "gambling" to listOf(
                "bet365.com", "pokerstars.com", "betway.com", "1xbet.com",
                "stake.com", "casino.com", "888casino.com", "draftkings.com"
            ),
            "social" to listOf(
                "facebook.com", "instagram.com", "tiktok.com", "twitter.com",
                "x.com", "snapchat.com", "reddit.com"
            )
        )

        /** True only while the tunnel is actually established. */
        @Volatile
        var isRunning: Boolean = false
            private set

        private val _lastError = MutableStateFlow<String?>(null)
        /** Why the last start attempt failed, for the child UI. Null = ok. */
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        fun clearError() {
            _lastError.value = null
        }

        /** Returns false (and sets [lastError]) if Android refused the start. */
        fun start(context: Context): Boolean {
            return try {
                val intent = Intent(context, FilterVpnService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                // Background-start restrictions (e.g. after reboot): the
                // toggle stays on and the filter starts next app open.
                _lastError.value =
                    "Website filter could not start (${e.message ?: "Android refused"}). " +
                        "Open Safenest and try again."
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.startService(
                    Intent(context, FilterVpnService::class.java).setAction(ACTION_STOP)
                )
            } catch (e: Exception) {
                try {
                    context.stopService(Intent(context, FilterVpnService::class.java))
                } catch (ignored: Exception) {
                    // Service not running.
                }
            }
        }
    }
}
