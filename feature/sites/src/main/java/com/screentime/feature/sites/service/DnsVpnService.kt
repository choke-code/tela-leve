package com.screentime.feature.sites.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.screentime.core.common.Constants
import com.screentime.core.database.AppDatabase
import com.screentime.core.domain.model.SiteAccessAttempt
import com.screentime.feature.sites.data.DnsPacketParser
import com.screentime.feature.sites.data.DomainTrie
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.Calendar

/**
 * VpnService local que intercepta apenas consultas DNS.
 * Nao inspeciona HTTPS: apenas responde NXDOMAIN para dominios bloqueados
 * e encaminha as demais consultas para um DNS upstream.
 */
class DnsVpnService : VpnService() {

    companion object {
        private const val TAG = "DnsVpnService"
        private const val NOTIFICATION_ID = 1002
        private const val CHANNEL_ID = "vpn_service"

        private const val VPN_ADDRESS = "10.111.222.1"
        private const val VPN_DNS = "10.111.222.2"
        private const val VPN_PREFIX = 24

        private val UPSTREAM_DNS = listOf("8.8.8.8", "1.1.1.1", "9.9.9.9")

        @Volatile
        var isRunning: Boolean = false
            private set

        val vpnStatus = MutableStateFlow(false)

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, DnsVpnService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DnsVpnService::class.java))
        }

        fun isVpnActive(): Boolean = isRunning

        /** Retorna a Intent de consentimento da VPN, ou null se ja autorizada. */
        fun prepareIntent(context: Context): Intent? = VpnService.prepare(context)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database by lazy { AppDatabase.getInstance(this) }
    private var tun: ParcelFileDescriptor? = null
    private var readerJob: Job? = null
    private var writeLock = Any()

    @Volatile
    private var domainTrie: DomainTrie = DomainTrie()

    private val refreshReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            scope.launch { rebuildTrie() }
        }
    }

    private fun prefs() =
        getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate")
        createNotificationChannel()
        runCatching {
            registerReceiver(
                refreshReceiver,
                IntentFilter(Constants.ACTION_REFRESH_DOMAIN_TRIE)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand")
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        startVpn()
        return START_STICKY
    }

    override fun onRevoke() {
        Log.i(TAG, "VPN revogada pelo sistema")
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        runCatching { unregisterReceiver(refreshReceiver) }
        stopVpn()
        scope.cancel()
        super.onDestroy()
    }

    private fun startVpn() {
        if (isRunning) return

        try {
            val builder = Builder()
            builder.setSession("Tela Leve - Filtro DNS")
            builder.setMtu(1500)
            builder.addAddress(VPN_ADDRESS, VPN_PREFIX)
            builder.addDnsServer(VPN_DNS)
            builder.addRoute(VPN_ADDRESS, VPN_PREFIX)

            val pfd = builder.establish() ?: run {
                Log.e(TAG, "Nao foi possivel estabelecer a VPN")
                stopSelf()
                return
            }

            tun = pfd
            isRunning = true
            vpnStatus.value = true
            prefs().edit().putBoolean("vpn_enabled", true).apply()

            readerJob = scope.launch { readLoop(pfd) }
            scope.launch { rebuildTrie() }
            scope.launch {
                while (isActive && isRunning) {
                    delay(60_000)
                    rebuildTrie()
                }
            }

            Log.i(TAG, "VPN iniciada")
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao iniciar VPN", e)
            isRunning = false
            vpnStatus.value = false
            stopSelf()
        }
    }

    private fun stopVpn() {
        if (!isRunning && tun == null) return
        isRunning = false
        vpnStatus.value = false
        prefs().edit().putBoolean("vpn_enabled", false).apply()
        readerJob?.cancel()
        readerJob = null
        runCatching { tun?.close() }
        tun = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private suspend fun readLoop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buffer = ByteArray(32767)

        while (scope.isActive && isRunning) {
            val length = try {
                input.read(buffer)
            } catch (e: Exception) {
                if (isRunning) Log.e(TAG, "Erro lendo do TUN", e)
                break
            }
            if (length <= 0) continue

            val packet = buffer.copyOf(length)
            handlePacket(packet, output)
        }
    }

    private suspend fun handlePacket(packet: ByteArray, output: FileOutputStream) {
        try {
            if (packet.size < 28) return
            val version = (packet[0].toInt() ushr 4) and 0x0F
            if (version != 4) return

            val ihl = (packet[0].toInt() and 0x0F) * 4
            if (ihl < 20 || packet.size < ihl + 8) return

            val protocol = packet[9].toInt() and 0xFF
            if (protocol != 17) return // apenas UDP

            val srcIp = packet.copyOfRange(12, 16)
            val dstIp = packet.copyOfRange(16, 20)

            val srcPort = u16(packet, ihl)
            val dstPort = u16(packet, ihl + 2)
            if (dstPort != 53) return

            val dnsStart = ihl + 8
            if (dnsStart >= packet.size) return
            val payload = packet.copyOfRange(dnsStart, packet.size)

            val query = runCatching {
                DnsPacketParser.parseQuery(ByteBuffer.wrap(payload))
            }.getOrNull()

            if (query != null && domainTrie.matches(query.domain)) {
                val blockedPayload = runCatching {
                    DnsPacketParser.buildBlockedResponse(query)
                }.getOrNull()

                if (blockedPayload != null) {
                    val bytes = ByteArray(blockedPayload.remaining())
                    blockedPayload.get(bytes)
                    writePacket(output, srcIp, srcPort, dstIp, dstPort, bytes)
                }
                logAttempt(query.domain, true)
                return
            }

            val response = queryUpstream(payload)
            if (response != null) {
                writePacket(output, srcIp, srcPort, dstIp, dstPort, response)
            } else if (query != null) {
                val fail = runCatching {
                    DnsPacketParser.buildServFailResponse(query)
                }.getOrNull()
                if (fail != null) {
                    val bytes = ByteArray(fail.remaining())
                    fail.get(bytes)
                    writePacket(output, srcIp, srcPort, dstIp, dstPort, bytes)
                }
            }

            if (query != null) logAttempt(query.domain, false)
        } catch (e: Exception) {
            Log.e(TAG, "Erro processando pacote", e)
        }
    }

    private fun queryUpstream(payload: ByteArray): ByteArray? {
        for (upstream in UPSTREAM_DNS) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket()
                protect(socket)
                socket.soTimeout = 4000
                socket.send(
                    DatagramPacket(
                        payload,
                        payload.size,
                        InetAddress.getByName(upstream),
                        Constants.DNS_PORT
                    )
                )
                val responseBuffer = ByteArray(4096)
                val responsePacket = DatagramPacket(responseBuffer, responseBuffer.size)
                socket.receive(responsePacket)
                return responseBuffer.copyOf(responsePacket.length)
            } catch (e: Exception) {
                Log.w(TAG, "Falha no DNS upstream $upstream: ${e.message}")
            } finally {
                runCatching { socket?.close() }
            }
        }
        return null
    }

    private fun writePacket(
        output: FileOutputStream,
        clientIp: ByteArray,
        clientPort: Int,
        serverIp: ByteArray,
        serverPort: Int,
        payload: ByteArray
    ) {
        val ip = buildIpUdpPacket(serverIp, serverPort, clientIp, clientPort, payload)
        synchronized(writeLock) {
            runCatching {
                output.write(ip)
                output.flush()
            }.onFailure { Log.e(TAG, "Erro escrevendo no TUN", it) }
        }
    }

    /** Monta o pacote IPv4/UDP de resposta (origem e destino invertidos). */
    private fun buildIpUdpPacket(
        srcIp: ByteArray,
        srcPort: Int,
        dstIp: ByteArray,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLength = 20 + 8 + payload.size
        val packet = ByteArray(totalLength)

        packet[0] = 0x45
        packet[1] = 0
        packet[2] = ((totalLength shr 8) and 0xFF).toByte()
        packet[3] = (totalLength and 0xFF).toByte()
        packet[8] = 64
        packet[9] = 17
        srcIp.copyInto(packet, 12)
        dstIp.copyInto(packet, 16)

        var sum = 0
        for (i in 0 until 20 step 2) {
            sum += ((packet[i].toInt() and 0xFF) shl 8) or (packet[i + 1].toInt() and 0xFF)
        }
        while ((sum shr 16) != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        val checksum = sum.inv() and 0xFFFF
        packet[10] = ((checksum shr 8) and 0xFF).toByte()
        packet[11] = (checksum and 0xFF).toByte()

        val udpOffset = 20
        packet[udpOffset] = ((srcPort shr 8) and 0xFF).toByte()
        packet[udpOffset + 1] = (srcPort and 0xFF).toByte()
        packet[udpOffset + 2] = ((dstPort shr 8) and 0xFF).toByte()
        packet[udpOffset + 3] = (dstPort and 0xFF).toByte()
        val udpLength = 8 + payload.size
        packet[udpOffset + 4] = ((udpLength shr 8) and 0xFF).toByte()
        packet[udpOffset + 5] = (udpLength and 0xFF).toByte()
        // checksum UDP = 0 (opcional em IPv4)
        payload.copyInto(packet, udpOffset + 8)

        return packet
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    private suspend fun rebuildTrie() {
        try {
            val sites = database.siteDao().getEnabledSites().first()
            val trie = DomainTrie()
            val calendar = Calendar.getInstance()
            val day = calendar.get(Calendar.DAY_OF_WEEK)
            val minutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)

            for (site in sites) {
                val schedules = database.siteDao()
                    .getSchedulesForSite(site.domain)
                    .first()
                val active = if (schedules.isEmpty()) {
                    true
                } else {
                    schedules.any { it.dayOfWeek == day && it.isActiveAt(minutes) }
                }
                if (active) {
                    trie.add(site.domain)
                    if (site.blockSubdomains && !site.isWildcard) {
                        trie.add("*.${site.domain}")
                    }
                }
            }

            domainTrie = trie
            Log.d(TAG, "Trie atualizada: ${trie.getAllPatterns().size} regras")
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao montar trie de dominios", e)
        }
    }

    private fun logAttempt(domain: String, blocked: Boolean) {
        scope.launch {
            runCatching {
                database.siteDao().logAccessAttempt(
                    SiteAccessAttempt(
                        domain = domain,
                        packageName = null,
                        timestamp = System.currentTimeMillis(),
                        wasBlocked = blocked
                    )
                )
            }
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Filtro de sites ativo")
            .setContentText("Bloqueio de dominios por DNS em execucao")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Filtro de sites",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantem o filtro DNS ativo"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }
}
