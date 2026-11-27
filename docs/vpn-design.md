# Design da VPN DNS-Only

## Visão Geral

O `DnsVpnService` implementa uma **VPN local** que roteia **apenas tráfego DNS** (porta 53 UDP/TCP e DoH 443) para um túnel TUN. Todo o resto do tráfego (HTTP, HTTPS, streaming, downloads) passa direto pela interface de rede real — **zero overhead** para tráfego não-DNS.

## Arquitetura

```
┌─────────────────────────────────────────────────────────────────┐
│                        Android System                           │
│  ┌─────────────┐    ┌─────────────┐    ┌─────────────────────┐  │
│  │   App A     │    │   App B     │    │   App C (DoH)       │  │
│  │ (Chrome)    │    │ (Instagram) │    │ (Firefox DoH)       │  │
│  └──────┬──────┘    └──────┬──────┘    └──────────┬──────────┘  │
│         │                  │                       │             │
│         ▼                  ▼                       ▼             │
│  ┌─────────────────────────────────────────────────────────┐   │
│  │              DNS Resolution (System)                    │   │
│  │  ┌─────────────────────────────────────────────────┐    │   │
│  │  │           DnsVpnService (TUN Interface)         │    │   │
│  │  │  1. addRoute(8.8.8.8/32)      → captura DNS IPv4 │    │   │
│  │  │  2. addRoute(2001:4860::8888/128) → captura DNS IPv6 │   │   │
│  │  │  3. addRoute(1.1.1.1/32)      → Cloudflare DNS    │    │   │
│  │  │  4. addRoute(8.8.4.4/32)      → Google DNS 2      │    │   │
│  │  │  5. addRoute(1.0.0.1/32)      → Cloudflare DNS 2  │    │   │
│  │  │  6. addRoute(443/TCP for DoH IPs) → opcional      │    │   │
│  │  └─────────────────────────────────────────────────┘    │   │
│  └─────────────────────────────────────────────────────────┘   │
│         │                                                      │
│         ▼                                                      │
│  ┌─────────────────────────────────────────────────────────┐   │
│  │              DnsVpnService Processing                   │   │
│  │  • Read packet from TUN fd                              │   │
│  │  • Parse DNS query (RFC 1035)                           │   │
│  │  • Extract domain name                                  │   │
│  │  • Resolve UID → PackageName (ConnectivityManager)      │   │
│  │  • Check BlockedSite list (DomainTrie)                  │   │
│  │  • Check SiteSchedule (day + time)                      │   │
│  │  • If BLOCKED:  respond 0.0.0.0 / ::                    │   │
│  │  • If ALLOWED:  forward to upstream DNS, return real IP │   │
│  │  • Log attempt (blocked/allowed)                        │   │
│  └─────────────────────────────────────────────────────────┘   │
└─────────────────────────────────────────────────────────────────┘
```

## Configuração do VpnService.Builder

```kotlin
class DnsVpnService : VpnService() {
    
    private val UPSTREAM_DNS = listOf(
        "8.8.8.8",           // Google
        "8.8.4.4",           // Google 2
        "2001:4860:4860::8888", // Google IPv6
        "2001:4860:4860::8844", // Google IPv6 2
        "1.1.1.1",           // Cloudflare
        "1.0.0.1",           // Cloudflare 2
        "2606:4700:4700::1111", // Cloudflare IPv6
        "2606:4700:4700::1001"  // Cloudflare IPv6 2
    )
    
    override fun onCreate() {
        super.onCreate()
        // Inicializa DomainTrie, Repository, etc.
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startVpn()
        return START_STICKY
    }
    
    private fun startVpn() {
        val builder = Builder()
        
        // Sessão
        builder.setSession("ScreenTime DNS Filter")
        
        // DNS Servers - só estes IPs vão para o túnel
        UPSTREAM_DNS.forEach { ip ->
            if (ip.contains(":")) {
                builder.addDnsServer(ip) // IPv6
            } else {
                builder.addDnsServer(ip) // IPv4
            }
        }
        
        // Rotas APENAS para IPs de DNS (host routes /32 ou /128)
        // Isso garante que SÓ tráfego DNS passa pelo túnel
        UPSTREAM_DNS.forEach { ip ->
            if (ip.contains(":")) {
                builder.addRoute(ip, 128) // IPv6 host route
            } else {
                builder.addRoute(ip, 32)  // IPv4 host route
            }
        }
        
        // MTU padrão
        builder.setMtu(1500)
        
        // Bloqueia IPv6 se não suportado (opcional)
        // builder.addRoute("::", 0) // não adicionar rota default IPv6
        
        // Estabelece interface TUN
        vpnInterface = builder.establish()
        
        if (vpnInterface != null) {
            // Protege socket do app para não cair no próprio túnel
            protect(vpnInterface.fileDescriptor)
            
            // Inicia loop de leitura
            startPacketProcessing()
            
            // Notifica UI
            notifyVpnStatus(true)
        }
    }
    
    private fun startPacketProcessing() {
        CoroutineScope(Dispatchers.IO).launch {
            val buffer = ByteBuffer.allocateDirect(32767)
            val fileDescriptor = vpnInterface!!.fileDescriptor
            val inputStream = FileInputStream(fileDescriptor)
            
            while (!Thread.currentThread().isInterrupted) {
                try {
                    val read = inputStream.read(buffer.array())
                    if (read > 0) {
                        buffer.limit(read)
                        processPacket(buffer, read)
                    }
                } catch (e: IOException) {
                    if (!Thread.currentThread().isInterrupted) {
                        Log.e(TAG, "Error reading from TUN", e)
                    }
                    break
                }
            }
        }
    }
}
```

## Processamento de Pacotes DNS

### Parse RFC 1035 (DNS Query)

```kotlin
private fun processPacket(buffer: ByteBuffer, length: Int) {
    // Header DNS (12 bytes)
    if (length < 12) return
    
    val transactionId = buffer.getShort(0).toInt() and 0xFFFF
    val flags = buffer.getShort(2).toInt() and 0xFFFF
    val questions = buffer.getShort(4).toInt() and 0xFFFF
    val answers = buffer.getShort(6).toInt() and 0xFFFF
    val authority = buffer.getShort(8).toInt() and 0xFFFF
    val additional = buffer.getShort(10).toInt() and 0xFFFF
    
    // É query? (QR=0)
    val isQuery = (flags and 0x8000) == 0
    if (!isQuery || questions == 0) {
        // Não é query ou sem perguntas - forward direto
        forwardToUpstream(buffer, length)
        return
    }
    
    // Parse question section
    var pos = 12
    val domains = mutableListOf<String>()
    
    repeat(questions) {
        val domain = parseDomainName(buffer, pos)
        domains.add(domain)
        // Pula QTYPE (2) + QCLASS (2)
        pos += 4
    }
    
    // Para cada domínio, decide bloquear ou permitir
    val firstDomain = domains.firstOrNull() ?: return
    val packageName = resolvePackageNameFromUID() // via ConnectivityManager
    
    val shouldBlock = checkIfBlocked(firstDomain, packageName)
    
    if (shouldBlock) {
        // Resposta NXDOMAIN (RCODE=3) ou 0.0.0.0
        sendBlockedResponse(buffer, transactionId, firstDomain)
        logAttempt(firstDomain, packageName, true)
    } else {
        // Forward para upstream DNS
        forwardToUpstream(buffer, length)
        logAttempt(firstDomain, packageName, false)
    }
}

private fun parseDomainName(buffer: ByteBuffer, startPos: Int): String {
    val sb = StringBuilder()
    var pos = startPos
    var jumped = false
    var jumpCount = 0
    
    while (true) {
        if (pos >= buffer.limit()) break
        
        val len = buffer.get(pos).toInt() and 0xFF
        pos++
        
        if (len == 0) break // Fim do nome
        
        // Compression pointer (RFC 1035 4.1.4)
        if ((len and 0xC0) == 0xC0) {
            if (!jumped) {
                jumped = true
                // Salva posição após o pointer para continuar depois
            }
            val offset = ((len and 0x3F) shl 8) or (buffer.get(pos).toInt() and 0xFF)
            pos++
            if (!jumped || jumpCount == 0) {
                pos = offset
                jumpCount++
                if (jumpCount > 10) break // Evita loop infinito
            }
            continue
        }
        
        // Label normal
        val label = String(buffer.array(), pos, len, StandardCharsets.US_ASCII)
        if (sb.isNotEmpty()) sb.append('.')
        sb.append(label)
        pos += len
    }
    
    return sb.toString().lowercase(Locale.ROOT)
}
```

## DomainTrie (Wildcard Matching O(n))

```kotlin
class DomainTrie {
    private val root = TrieNode()
    
    fun add(domain: String) {
        // "*.youtube.com" → labels: ["com", "youtube", "*"]
        val labels = domain.lowercase(Locale.ROOT).split(".").reversed()
        var node = root
        for (label in labels) {
            node = node.children.getOrPut(label) { TrieNode() }
        }
        node.isTerminal = true
    }
    
    fun matches(query: String): Boolean {
        // "m.youtube.com" → labels: ["com", "youtube", "m"]
        val labels = query.lowercase(Locale.ROOT).split(".").reversed()
        return matchesRecursive(root, labels, 0)
    }
    
    private fun matchesRecursive(node: TrieNode, labels: List<String>, index: Int): Boolean {
        if (index >= labels.size) {
            return node.isTerminal
        }
        
        val label = labels[index]
        
        // Match exato
        node.children[label]?.let {
            if (matchesRecursive(it, labels, index + 1)) return true
        }
        
        // Match wildcard (*)
        node.children["*"]?.let {
            if (matchesRecursive(it, labels, index + 1)) return true
        }
        
        return false
    }
    
    private class TrieNode {
        val children = mutableMapOf<String, TrieNode>()
        var isTerminal = false
    }
}
```

## Resposta de Bloqueio

```kotlin
private fun sendBlockedResponse(
    originalBuffer: ByteBuffer, 
    transactionId: Int, 
    domain: String
) {
    // Constrói resposta DNS mínima: RCODE=3 (NXDOMAIN) 
    // ou A record com 0.0.0.0
    
    val response = ByteBuffer.allocate(512)
    
    // Header
    response.putShort(transactionId.toShort())           // ID
    response.putShort(0x8183.toShort())                  // Flags: QR=1, Opcode=0, AA=0, TC=0, RD=1, RA=1, RCODE=3 (NXDOMAIN)
    response.putShort(1.toShort())                       // QDCOUNT = 1
    response.putShort(0.toShort())                       // ANCOUNT = 0 (NXDOMAIN)
    response.putShort(0.toShort())                       // NSCOUNT = 0
    response.putShort(0.toShort())                       // ARCOUNT = 0
    
    // Question section (copia do original)
    copyQuestionSection(originalBuffer, response)
    
    // Envia de volta pelo TUN
    writeToTun(response)
}

// Alternativa: responder com A record 0.0.0.0 (mais compatível)
private fun sendZeroIpResponse(...) {
    // Header com RCODE=0, ANCOUNT=1
    // Answer: TYPE=A, CLASS=IN, TTL=60, RDLENGTH=4, RDATA=0.0.0.0
}
```

## Encaminhamento para Upstream DNS

```kotlin
private val upstreamSockets = mutableMapOf<String, DatagramSocket>()

private fun forwardToUpstream(buffer: ByteBuffer, length: Int) {
    // Round-robin ou primeiro disponível
    val upstreamIp = UPSTREAM_DNS[0] // Simplificado
    
    val socket = upstreamSockets.getOrPut(upstreamIp) {
        DatagramSocket().apply {
            connect(InetSocketAddress(upstreamIp, 53))
            soTimeout = 5000 // 5s timeout
        }
    }
    
    try {
        // Envia query
        socket.send(DatagramPacket(buffer.array(), length))
        
        // Recebe resposta
        val responseBuffer = ByteBuffer.allocate(4096)
        val packet = DatagramPacket(responseBuffer.array(), responseBuffer.capacity())
        socket.receive(packet)
        
        // Escreve resposta no TUN
        writeToTun(ByteBuffer.wrap(packet.data, 0, packet.length))
        
    } catch (e: SocketTimeoutException) {
        // Timeout - envia SERVFAIL
        sendServFailResponse(buffer)
    } catch (e: IOException) {
        Log.e(TAG, "Upstream DNS error", e)
        sendServFailResponse(buffer)
    }
}
```

## Resolução de UID → PackageName

```kotlin
private fun resolvePackageNameFromUID(): String? {
    // No VPN service, não temos acesso direto ao UID do pacote que enviou o pacote
    // Android 9+ (API 28): VpnService.getConnectionOwnerUid() - mas requer API 29+
    // Workaround: usar ConnectivityManager.getConnectionOwnerUid() se disponível
    
    // Para DNS, o pacote vem do resolver do sistema, não do app diretamente
    // Melhor abordagem: não filtrar por app no MVP, só por domínio
    // Futuro: implementar per-app blocking via UID mapping
    
    return null // MVP: bloqueio global por domínio
}
```

> **Nota:** Filtrar por app (UID) no DNS é complexo porque o resolver do sistema (netd) faz as queries em nome dos apps. O UID visto no VPN é do `netd` (system), não do app. Soluções avançadas (NetValve, NetGuard) usam `tcpdump`/`bpf` ou `gVisor netstack` para rastrear fluxos TCP/UDP completos. No MVP, fazemos **bloqueio global por domínio**.

## DoH (DNS over HTTPS) - Limitação

```kotlin
// DoH usa HTTPS (porta 443) para IPs conhecidos de provedores DoH
// Não podemos interceptar conteúdo HTTPS sem MITM (não fazemos)

// IPs conhecidos de DoH para rotear opcionalmente:
val DOH_IPS = listOf(
    "8.8.8.8",        // Google DoH
    "1.1.1.1",        // Cloudflare DoH
    "9.9.9.9",        // Quad9 DoH
    // ... lista maior mantida
)

// Opção: adicionar rotas para IPs DoH conhecidos
// Mas isso captura TODO tráfego para esses IPs (incluindo HTTPS normal)
// Não recomendado no MVP

// MVP: Documentar limitação + detectar apps com DoH + sugerir desativar
```

## Ciclo de Vida e Persistência

```kotlin
override fun onRevoke() {
    super.onRevoke()
    // Outro VPN assumiu o controle
    stopVpn()
    notifyVpnStatus(false, "revoked_by_other_vpn")
}

private fun stopVpn() {
    vpnInterface?.close()
    vpnInterface = null
    upstreamSockets.values.forEach { it.close() }
    upstreamSockets.clear()
    notifyVpnStatus(false, "stopped")
}

override fun onDestroy() {
    stopVpn()
    super.onDestroy()
}
```

## Notificação de Foreground Service (Obrigatória)

```kotlin
// DnsVpnService NÃO é um Foreground Service - é VpnService
// Mas para manter vivo, podemos usar um FGS companheiro ou
// confiar no fato de que VpnService ativo mantém o processo vivo

// Android 14+: VpnService precisa de foreground service type?
// Não - VpnService é gerenciado pelo sistema de forma diferente
// Mas precisamos de notificação se quisermos FGS companion
```

## Métricas e Logs

```kotlin
// Log de tentativas (persistido no Room via Repository)
data class DnsLogEntry(
    val timestamp: Long = System.currentTimeMillis(),
    val domain: String,
    val packageName: String?,
    val blocked: Boolean,
    val responseTimeMs: Long
)

// Estatísticas expostas via Flow para UI
val dnsStats = MutableStateFlow(DnsStats(
    totalQueries = 0,
    blockedQueries = 0,
    allowedQueries = 0,
    avgResponseTimeMs = 0
))
```

## Testes

### Unit Tests (Mock TUN)
```kotlin
@Test
fun `DomainTrie matches wildcard`() {
    val trie = DomainTrie()
    trie.add("*.youtube.com")
    
    assertTrue(trie.matches("youtube.com"))
    assertTrue(trie.matches("m.youtube.com"))
    assertTrue(trie.matches("music.youtube.com"))
    assertFalse(trie.matches("youtube.com.evil.com"))
}

@Test
fun `DNS parse domain name`() {
    val buffer = buildDnsQuery("www.google.com")
    val domain = parseDomainName(buffer, 12)
    assertEquals("www.google.com", domain)
}

@Test
fun `Blocked response format`() {
    val response = buildBlockedResponse(0x1234, "blocked.com")
    assertEquals(0x8183, response.flags) // NXDOMAIN
}
```

### Integration Test (Device)
```kotlin
// Requer dispositivo real ou emulador com root/network access
@Test
fun `VPN blocks domain`() {
    // 1. Start DnsVpnService
    // 2. Add "example.com" to blocked list
    // 3. Try to resolve example.com (nslookup/dig)
    // 4. Verify returns 0.0.0.0 or NXDOMAIN
}
```

## Referências de Implementação Open Source

| Projeto | Link | Técnica |
|---------|------|---------|
| **NetGuard** | github.com/M66B/NetGuard | DNS-only VPN, hosts file, per-app |
| **Traffic Blocker** | github.com/akash705/Traffic-Blocker | Per-app + domain blocking |
| **NetValve** | github.com/IEAmir/NetValve | gVisor netstack, shaping |
| **BlockAds** | github.com/pass-with-high-score/blockads-android | Dual mode VPN + Root proxy |
| **Personal DNS Filter** | github.com/personal-dns-filter | DNS filtering, DoH support |

## Checklist de Implementação

- [ ] `DnsVpnService` básico (start/stop, TUN fd)
- [ ] `VpnService.Builder` config (DNS routes only)
- [ ] Packet loop (read from TUN)
- [ ] DNS Header parse (RFC 1035)
- [ ] Domain name parse (compression pointers)
- [ ] DomainTrie (wildcard matching)
- [ ] Blocked response (NXDOMAIN / 0.0.0.0)
- [ ] Upstream DNS forward (DatagramSocket)
- [ ] Room logging (SiteAccessAttempt)
- [ ] Repository integration (BlockedSite, SiteSchedule)
- [ ] Schedule checking (day + time)
- [ ] Notification UI (VPN status)
- [ ] Settings integration (enable/disable VPN)
- [ ] Boot receiver restart
- [ ] DoH detection + warning UI
- [ ] Testes unitários (DomainTrie, DNS parse)
- [ ] Testes de integração (device)