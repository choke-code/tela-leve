package com.screentime.feature.sites.data

/**
 * DomainTrie for efficient wildcard domain matching.
 * 
 * Supports patterns like:
 * - "example.com" (exact match)
 * - "*.example.com" (all subdomains)
 * - "*.*.example.com" (multi-level subdomains)
 * 
 * Matching is O(n) where n = number of domain labels.
 * Based on the approach used in NetGuard and similar DNS filtering apps.
 */
class DomainTrie {
    private val root = TrieNode()
    
    /**
     * Add a domain pattern to the trie.
     * Patterns are stored in reverse order (TLD first) for efficient matching.
     * E.g., "*.example.com" -> ["com", "example", "*"]
     */
    fun add(domain: String) {
        val normalized = domain.lowercase().trim()
        if (normalized.isEmpty()) return
        
        // Split into labels and reverse for TLD-first matching
        val labels = normalized.split(".").reversed()
        var node = root
        
        for (label in labels) {
            node = node.children.getOrPut(label) { TrieNode() }
        }
        node.isTerminal = true
    }
    
    /**
     * Check if a domain matches any pattern in the trie.
     * E.g., "mail.example.com" -> ["com", "example", "mail"]
     */
    fun matches(query: String): Boolean {
        val normalized = query.lowercase().trim()
        if (normalized.isEmpty()) return false
        
        val labels = normalized.split(".").reversed()
        return matchesRecursive(root, labels, 0)
    }
    
    private fun matchesRecursive(node: TrieNode, labels: List<String>, index: Int): Boolean {
        // If we've consumed all labels, check if this node is terminal
        if (index >= labels.size) {
            return node.isTerminal
        }
        
        val label = labels[index]
        
        // Try exact match first
        node.children[label]?.let {
            if (matchesRecursive(it, labels, index + 1)) return true
        }
        
        // Try wildcard match (*)
        node.children["*"]?.let {
            if (matchesRecursive(it, labels, index + 1)) return true
        }
        
        return false
    }
    
    /**
     * Get all patterns currently in the trie (for debugging/export).
     */
    fun getAllPatterns(): List<String> {
        val patterns = mutableListOf<String>()
        collectPatterns(root, mutableListOf(), patterns)
        return patterns
    }
    
    private fun collectPatterns(node: TrieNode, currentLabels: MutableList<String>, patterns: MutableList<String>) {
        if (node.isTerminal) {
            // Reverse back to normal order
            patterns.add(currentLabels.reversed().joinToString("."))
        }
        
        for ((label, child) in node.children) {
            currentLabels.add(label)
            collectPatterns(child, currentLabels, patterns)
            currentLabels.removeAt(currentLabels.lastIndex)
        }
    }
    
    private class TrieNode {
        val children = mutableMapOf<String, TrieNode>()
        var isTerminal = false
    }
    
    /**
     * Clear all patterns from the trie.
     */
    fun clear() {
        root.children.clear()
        root.isTerminal = false
    }
    
    companion object {
        /**
         * Create a DomainTrie from a list of domains.
         */
        fun fromDomains(domains: List<String>): DomainTrie {
            val trie = DomainTrie()
            for (domain in domains) {
                trie.add(domain)
            }
            return trie
        }
    }
}