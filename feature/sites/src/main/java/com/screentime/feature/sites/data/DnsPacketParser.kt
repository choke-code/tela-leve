package com.screentime.feature.sites.data

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * DNS Packet Parser (RFC 1035)
 * Parses DNS queries and builds responses.
 * Only handles standard DNS queries (no EDNS, no DNSSEC for MVP).
 */
object DnsPacketParser {
    
    // DNS Header offsets
    private const val OFFSET_ID = 0
    private const val OFFSET_FLAGS = 2
    private const val OFFSET_QDCOUNT = 4
    private const val OFFSET_ANCOUNT = 6
    private const val OFFSET_NSCOUNT = 8
    private const val OFFSET_ARCOUNT = 10
    private const val HEADER_SIZE = 12
    
    // DNS Flags
    private const val FLAG_QR_MASK = 0x8000
    private const val FLAG_OPCODE_MASK = 0x7800
    private const val FLAG_AA = 0x0400
    private const val FLAG_TC = 0x0200
    private const val FLAG_RD = 0x0100
    private const val FLAG_RA = 0x0080
    private const val FLAG_RCODE_MASK = 0x000F
    
    // RCODE values
    private const val RCODE_NOERROR = 0
    private const val RCODE_FORMERR = 1
    private const val RCODE_SERVFAIL = 2
    private const val RCODE_NXDOMAIN = 3
    private const val RCODE_NOTIMP = 4
    private const val RCODE_REFUSED = 5
    
    // QTYPE values
    private const val QTYPE_A = 1
    private const val QTYPE_NS = 2
    private const val QTYPE_CNAME = 5
    private const val QTYPE_SOA = 6
    private const val QTYPE_PTR = 12
    private const val QTYPE_MX = 15
    private const val QTYPE_TXT = 16
    private const val QTYPE_AAAA = 28
    private const val QTYPE_ANY = 255
    
    // QCLASS values
    private const val QCLASS_IN = 1
    
    data class DnsQuery(
        val transactionId: Int,
        val domain: String,
        val qtype: Int,
        val qclass: Int,
        val isQuery: Boolean,
        val recursionDesired: Boolean
    )
    
    data class DnsAnswer(
        val domain: String,
        val qtype: Int,
        val qclass: Int,
        val ttl: Int,
        val rdata: ByteArray
    )
    
    /**
     * Parse a DNS packet from the TUN interface.
     * Returns DnsQuery if it's a standard query we can handle, null otherwise.
     */
    fun parseQuery(buffer: ByteBuffer): DnsQuery? {
        if (buffer.remaining() < HEADER_SIZE) return null
        
        // Read header
        val transactionId = buffer.getShort(OFFSET_ID).toInt() and 0xFFFF
        val flags = buffer.getShort(OFFSET_FLAGS).toInt() and 0xFFFF
        val qdcount = buffer.getShort(OFFSET_QDCOUNT).toInt() and 0xFFFF
        val ancount = buffer.getShort(OFFSET_ANCOUNT).toInt() and 0xFFFF
        val nscount = buffer.getShort(OFFSET_NSCOUNT).toInt() and 0xFFFF
        val arcount = buffer.getShort(OFFSET_ARCOUNT).toInt() and 0xFFFF
        
        val isQuery = (flags and FLAG_QR_MASK) == 0
        val opcode = (flags and FLAG_OPCODE_MASK) shr 11
        val recursionDesired = (flags and FLAG_RD) != 0
        
        // Only handle standard queries (opcode 0) with exactly 1 question
        if (!isQuery || opcode != 0 || qdcount != 1) return null
        
        // Parse question section
        var pos = HEADER_SIZE
        val domain = parseDomainName(buffer, pos)
        if (domain == null) return null
        
        // Advance past domain name
        pos = findEndOfDomain(buffer, HEADER_SIZE)
        if (pos + 4 > buffer.limit()) return null
        
        val qtype = buffer.getShort(pos).toInt() and 0xFFFF
        val qclass = buffer.getShort(pos + 2).toInt() and 0xFFFF
        
        // Only handle IN class queries for A/AAAA/ANY
        if (qclass != QCLASS_IN) return null
        if (qtype !in setOf(QTYPE_A, QTYPE_AAAA, QTYPE_ANY)) return null
        
        return DnsQuery(
            transactionId = transactionId,
            domain = domain.lowercase(Locale.ROOT),
            qtype = qtype,
            qclass = qclass,
            isQuery = true,
            recursionDesired = recursionDesired
        )
    }
    
    /**
     * Parse a domain name from DNS packet with compression support.
     */
    private fun parseDomainName(buffer: ByteBuffer, startPos: Int): String? {
        val sb = StringBuilder()
        var pos = startPos
        var jumped = false
        var originalPosAfterJump = -1
        var jumpCount = 0
        
        while (pos < buffer.limit()) {
            val len = buffer.get(pos).toInt() and 0xFF
            pos++
            
            if (len == 0) break // End of domain name
            
            // Check for compression pointer (RFC 1035 4.1.4)
            if ((len and 0xC0) == 0xC0) {
                if (jumpCount > 10) return null // Prevent infinite loops
                jumpCount++
                
                if (pos >= buffer.limit()) return null
                val offset = ((len and 0x3F) shl 8) or (buffer.get(pos).toInt() and 0xFF)
                pos++
                
                if (!jumped) {
                    jumped = true
                    originalPosAfterJump = pos
                }
                pos = offset
                continue
            }
            
            // Regular label
            if (pos + len > buffer.limit()) return null
            val label = String(buffer.array(), buffer.arrayOffset() + pos, len, StandardCharsets.US_ASCII)
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(label)
            pos += len
            
            // If we jumped, restore position after first jump
            if (jumped && pos == originalPosAfterJump) {
                jumped = false
            }
        }
        
        return if (sb.isEmpty()) null else sb.toString()
    }
    
    private fun findEndOfDomain(buffer: ByteBuffer, startPos: Int): Int {
        var pos = startPos
        var jumped = false
        var jumpCount = 0
        
        while (pos < buffer.limit()) {
            val len = buffer.get(pos).toInt() and 0xFF
            pos++
            
            if (len == 0) break
            
            if ((len and 0xC0) == 0xC0) {
                if (jumpCount > 10) return pos
                jumpCount++
                pos += 1 // Skip pointer offset
                if (!jumped) jumped = true
                continue
            }
            
            pos += len
        }
        
        return pos
    }
    
    /**
     * Build a blocked response (NXDOMAIN or 0.0.0.0).
     * Returns a ByteBuffer with the complete DNS response.
     */
    fun buildBlockedResponse(query: DnsQuery, useNxDomain: Boolean = true): ByteBuffer {
        val response = ByteBuffer.allocate(512)
        
        // Header
        response.putShort(query.transactionId.toShort())
        
        val rdFlag = if (query.recursionDesired) 0x0100 else 0
        val flags = FLAG_QR_MASK or FLAG_RA or rdFlag or (if (useNxDomain) RCODE_NXDOMAIN else RCODE_NOERROR)
        
        response.putShort(flags.toShort())
        response.putShort(1.toShort()) // QDCOUNT = 1
        response.putShort(if (useNxDomain) 0.toShort() else 1.toShort()) // ANCOUNT
        response.putShort(0.toShort()) // NSCOUNT = 0
        response.putShort(0.toShort()) // ARCOUNT = 0
        
        // Question section (echo from query)
        writeDomainName(response, query.domain)
        response.putShort(query.qtype.toShort())
        response.putShort(query.qclass.toShort())
        
        // Answer section (if not NXDOMAIN)
        if (!useNxDomain) {
            // Add A record with 0.0.0.0
            writeDomainName(response, query.domain)
            response.putShort(QTYPE_A.toShort())
            response.putShort(QCLASS_IN.toShort())
            response.putInt(60) // TTL = 60 seconds
            response.putShort(4.toShort()) // RDLENGTH = 4 (IPv4)
            response.putInt(0) // 0.0.0.0
        }
        
        response.flip()
        return response
    }
    
    /**
     * Build a SERVFAIL response.
     */
    fun buildServFailResponse(query: DnsQuery): ByteBuffer {
        val response = ByteBuffer.allocate(512)
        
        response.putShort(query.transactionId.toShort())
        val rdFlag = if (query.recursionDesired) 0x0100 else 0
        val flags = FLAG_QR_MASK or FLAG_RA or rdFlag or RCODE_SERVFAIL
        response.putShort(flags.toShort())
        response.putShort(1.toShort())
        response.putShort(0.toShort())
        response.putShort(0.toShort())
        response.putShort(0.toShort())
        
        writeDomainName(response, query.domain)
        response.putShort(query.qtype.toShort())
        response.putShort(query.qclass.toShort())
        
        response.flip()
        return response
    }
    
    /**
     * Write a domain name in DNS wire format (with compression).
     */
    private fun writeDomainName(buffer: ByteBuffer, domain: String) {
        val labels = domain.split(".")
        for (label in labels) {
            val bytes = label.toByteArray(StandardCharsets.US_ASCII)
            buffer.put(bytes.size.toByte())
            buffer.put(bytes)
        }
        buffer.put(0.toByte()) // Null terminator
    }
    
    /**
     * Forward query to upstream DNS server and return response.
     */
    suspend fun forwardToUpstream(query: DnsQuery, upstreamIp: String, port: Int = 53): ByteBuffer? {
        return try {
            val socket = java.net.DatagramSocket()
            socket.soTimeout = 5000 // 5 second timeout
            
            // Build query packet to forward
            val request = ByteBuffer.allocate(512)
            request.putShort(query.transactionId.toShort())
            val rdFlag = if (query.recursionDesired) 0x0100 else 0
            request.putShort(rdFlag.toShort())
            request.putShort(1.toShort())
            request.putShort(0.toShort())
            request.putShort(0.toShort())
            request.putShort(0.toShort())
            
            writeDomainName(request, query.domain)
            request.putShort(query.qtype.toShort())
            request.putShort(query.qclass.toShort())
            
            request.flip()
            
            val address = java.net.InetSocketAddress(upstreamIp, port)
            val sendPacket = java.net.DatagramPacket(request.array(), request.remaining(), address)
            socket.send(sendPacket)
            
            // Receive response
            val responseBuffer = ByteBuffer.allocate(4096)
            val receivePacket = java.net.DatagramPacket(responseBuffer.array(), responseBuffer.capacity())
            socket.receive(receivePacket)
            
            val response = ByteBuffer.allocate(receivePacket.length)
            response.put(responseBuffer.array(), 0, receivePacket.length)
            response.flip()
            
            socket.close()
            response
        } catch (e: Exception) {
            null
        }
    }
}