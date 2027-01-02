package com.screentime.feature.apps.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.screentime.core.domain.model.AppInfo

/**
 * Areas pre-prontas para metas: o usuario escolhe a area e o app detecta
 * automaticamente quais apps instalados pertencem a ela.
 */
enum class GoalArea(
    val id: String,
    val title: String,
    val description: String
) {
    SOCIAL(
        id = "social",
        title = "Redes sociais",
        description = "Instagram, TikTok, Kwai, Facebook, X e similares"
    ),
    GAMES(
        id = "games",
        title = "Jogos",
        description = "Todos os jogos instalados no celular"
    ),
    VIDEO(
        id = "video",
        title = "Vídeos e streaming",
        description = "YouTube, Netflix, Twitch, Disney+, Prime Video e similares"
    )
}

/**
 * Detecta a area de um app: primeiro pela lista/prefixos conhecidos e,
 * se nao bater, pela categoria declarada pelo proprio Android.
 */
object GoalAreaCatalog {

    private val gamePackages = setOf(
        "com.roblox.client",
        "com.dts.freefireth",
        "com.dts.freefiremax",
        "com.mojang.minecraftpe"
    )

    private val gamePrefixes = listOf(
        "com.supercell.",
        "com.outfit7.",
        "com.king.",
        "com.ea.game.",
        "com.gameloft.",
        "com.activision.",
        "com.epicgames.",
        "com.riotgames.",
        "com.tencent.tmgp.",
        "com.netmarble.",
        "com.ncsoft."
    )

    private val socialPackages = setOf(
        "com.instagram.android",
        "com.instagram.barcelona",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.kwai.video",
        "com.kwai.bulldog",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.twitter.android",
        "com.x.android",
        "com.snapchat.android",
        "com.pinterest",
        "com.reddit.frontpage",
        "com.linkedin.android",
        "com.bsky.app",
        "com.bereal.ft",
        "com.tumblr"
    )

    private val videoPackages = setOf(
        "com.google.android.youtube",
        "com.google.android.youtube.tv",
        "com.google.android.youtube.kids",
        "com.google.android.apps.youtube.kids",
        "com.netflix.mediaclient",
        "tv.twitch.android.app",
        "com.disney.disneyplus",
        "com.amazon.avod.thirdpartyclient",
        "com.globo.globoplay",
        "com.wbd.stream",
        "com.hbo.hbonow",
        "tv.pluto.android",
        "com.cbs.app",
        "com.paramount.android.pplus",
        "com.google.android.videos",
        "com.samsung.android.video"
    )

    fun detectArea(context: Context, app: AppInfo): GoalArea? {
        val pkg = app.packageName

        // Lista/prefixos conhecidos tem prioridade (ex.: YouTube sempre em Video).
        if (pkg in gamePackages || gamePrefixes.any { pkg.startsWith(it) }) {
            return GoalArea.GAMES
        }
        if (pkg in socialPackages) return GoalArea.SOCIAL
        if (pkg in videoPackages) return GoalArea.VIDEO

        val category = categoryOf(context, pkg) ?: return null
        return when (category) {
            ApplicationInfo.CATEGORY_GAME -> GoalArea.GAMES
            ApplicationInfo.CATEGORY_SOCIAL -> GoalArea.SOCIAL
            ApplicationInfo.CATEGORY_VIDEO -> GoalArea.VIDEO
            else -> null
        }
    }

    /** Categoria declarada pelo app no manifesto; null se o app nao existir mais. */
    private fun categoryOf(context: Context, packageName: String): Int? = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, 0)
        }
        info.category
    }.getOrNull()
}
