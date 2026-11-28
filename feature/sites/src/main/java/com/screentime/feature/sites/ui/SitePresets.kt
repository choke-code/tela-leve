package com.screentime.feature.sites.ui

import java.util.Locale

/**
 * Sites pré-definidos organizados por categoria.
 * Baseado em dados de relatórios de parental control (Qustodio 2024/2025, Findmykids 2025)
 * e nas categorias mais bloqueadas por famílias.
 */
object SitePresets {

    data class PresetSite(
        val domain: String,
        val label: String,
        val blockSubdomains: Boolean = true
    )

    data class PresetCategory(
        val name: String,
        val icon: String, // nome do ícone material para referência visual
        val color: Long, // cor ARGB para destaque (hex literal)
        val sites: List<PresetSite>
    )

    val CATEGORIES = listOf(
        PresetCategory(
            name = "Redes Sociais",
            icon = "share",
            color = 0xFFE91E63, // Pink
            sites = listOf(
                PresetSite("instagram.com", "Instagram"),
                PresetSite("tiktok.com", "TikTok"),
                PresetSite("facebook.com", "Facebook"),
                PresetSite("x.com", "X / Twitter"),
                PresetSite("snapchat.com", "Snapchat"),
                PresetSite("reddit.com", "Reddit"),
                PresetSite("pinterest.com", "Pinterest"),
                PresetSite("linkedin.com", "LinkedIn"),
                PresetSite("threads.net", "Threads"),
            )
        ),
        PresetCategory(
            name = "Streaming de Vídeo",
            icon = "play_circle",
            color = 0xFF9C27B0, // Purple
            sites = listOf(
                PresetSite("youtube.com", "YouTube"),
                PresetSite("netflix.com", "Netflix"),
                PresetSite("disneyplus.com", "Disney+"),
                PresetSite("primevideo.com", "Amazon Prime Video"),
                PresetSite("globoplay.globo.com", "Globoplay"),
                PresetSite("twitch.tv", "Twitch"),
                PresetSite("youtubekids.com", "YouTube Kids"),
                PresetSite("hbo.com", "Max / HBO"),
                PresetSite("paramountplus.com", "Paramount+"),
            )
        ),
        PresetCategory(
            name = "Jogos e Plataformas",
            icon = "sports_esports",
            color = 0xFF3F51B5, // Indigo
            sites = listOf(
                PresetSite("roblox.com", "Roblox"),
                PresetSite("minecraft.net", "Minecraft"),
                PresetSite("discord.com", "Discord"),
                PresetSite("steamcommunity.com", "Steam Community"),
                PresetSite("epicgames.com", "Epic Games"),
                PresetSite("battle.net", "Battle.net"),
                PresetSite("riotgames.com", "Riot Games"),
                PresetSite("playstation.com", "PlayStation Network"),
                PresetSite("xbox.com", "Xbox"),
            )
        ),
        PresetCategory(
            name = "Conteúdo Adulto",
            icon = "block",
            color = 0xFFB71C1C, // Dark Red
            sites = listOf(
                PresetSite("pornhub.com", "Pornhub"),
                PresetSite("xvideos.com", "XVideos"),
                PresetSite("xnxx.com", "XNXX"),
                PresetSite("redtube.com", "RedTube"),
                PresetSite("youporn.com", "YouPorn"),
                PresetSite("chaturbate.com", "Chaturbate"),
                PresetSite("onlyfans.com", "OnlyFans"),
                PresetSite("xhamster.com", "xHamster"),
            )
        ),
        PresetCategory(
            name = "Apostas e Cassino",
            icon = "casino",
            color = 0xFF795548, // Brown
            sites = listOf(
                PresetSite("bet365.com", "Bet365"),
                PresetSite("betano.com", "Betano"),
                PresetSite("sportingbet.com", "Sportingbet"),
                PresetSite("betfair.com", "Betfair"),
                PresetSite("pixbet.com", "PixBet"),
                PresetSite("betnacional.com", "Betnacional"),
                PresetSite("blaze.com", "Blaze"),
                PresetSite("stake.com", "Stake"),
            )
        ),
        PresetCategory(
            name = "Compras e Varejo",
            icon = "shopping_cart",
            color = 0xFF009688, // Teal
            sites = listOf(
                PresetSite("mercadolivre.com.br", "Mercado Livre"),
                PresetSite("amazon.com.br", "Amazon Brasil"),
                PresetSite("shopee.com.br", "Shopee"),
                PresetSite("magazineluiza.com.br", "Magazine Luiza"),
                PresetSite("americanas.com.br", "Americanas"),
                PresetSite("casasbahia.com.br", "Casas Bahia"),
                PresetSite("kabum.com.br", "KaBuM!"),
                PresetSite("aliexpress.com", "AliExpress"),
            )
        ),
        PresetCategory(
            name = "Notícias e Entretenimento",
            icon = "article",
            color = 0xFF607D8B, // Blue Grey
            sites = listOf(
                PresetSite("globo.com", "Globo.com"),
                PresetSite("uol.com.br", "UOL"),
                PresetSite("r7.com", "R7"),
                PresetSite("terra.com.br", "Terra"),
                PresetSite("ig.com.br", "iG"),
                PresetSite("folha.uol.com.br", "Folha de S.Paulo"),
                PresetSite("estadao.com.br", "Estadão"),
                PresetSite("g1.globo.com", "G1"),
            )
        ),
    )

    /** Retorna todos os sites como lista flat para busca simples */
    val ALL_SITES: List<PresetSite>
        get() = CATEGORIES.flatMap { it.sites }

    /** Busca sites por termo (domínio ou label) */
    fun search(query: String): List<PresetSite> {
        val q = query.lowercase(Locale.getDefault()).trim()
        if (q.isBlank()) return emptyList()
        return ALL_SITES.filter {
            it.domain.lowercase(Locale.getDefault()).contains(q) ||
            it.label.lowercase(Locale.getDefault()).contains(q)
        }
    }
}