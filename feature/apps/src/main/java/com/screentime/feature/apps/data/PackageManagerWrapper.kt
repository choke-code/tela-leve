package com.screentime.feature.apps.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import com.screentime.core.common.Constants
import com.screentime.core.domain.model.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import javax.inject.Inject

class PackageManagerWrapper @Inject constructor(
    private val context: Context
) {
    
    private val packageManager = context.packageManager
    
    /**
     * Get all launcher apps (user-installed + system apps with launcher intent)
     */
    suspend fun getLauncherApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = packageManager.queryIntentActivities(intent, PackageManager.GET_META_DATA)
        
        val apps = mutableListOf<AppInfo>()
        val seenPackages = mutableSetOf<String>()
        
        for (info in resolveInfos) {
            val pkgName = info.activityInfo.packageName
            if (pkgName in seenPackages) continue
            seenPackages.add(pkgName)
            
            val isSystem = isSystemApp(pkgName)
            val label = info.loadLabel(packageManager).toString()
            val iconHash = generateIconHash(info.loadIcon(packageManager))
            
            apps.add(AppInfo.create(pkgName, label, iconHash, isSystem))
        }
        
        apps.sortedBy { it.label.lowercase() }
    }
    
    /**
     * Get app info for a specific package
     */
    suspend fun getAppInfo(packageName: String): AppInfo? = withContext(Dispatchers.IO) {
        return@withContext try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            val label = packageManager.getApplicationLabel(appInfo).toString()
            val icon = packageManager.getApplicationIcon(packageName)
            val iconHash = generateIconHash(icon)
            val isSystem = isSystemApp(packageName)
            
            AppInfo.create(packageName, label, iconHash, isSystem)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
    
    /**
     * Load app icon as Drawable (for Coil)
     */
    suspend fun loadAppIcon(packageName: String): Drawable? = withContext(Dispatchers.IO) {
        return@withContext try {
            packageManager.getApplicationIcon(packageName)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }
    
    private fun isSystemApp(packageName: String): Boolean {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
            (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }
    
    private fun generateIconHash(icon: Drawable?): String {
        // Simple hash based on icon bounds and package - in production use perceptual hash
        return icon?.let { "${it.intrinsicWidth}x${it.intrinsicHeight}" } ?: "no_icon"
    }
    
    companion object {
        // For testing without Hilt
        fun create(context: Context): PackageManagerWrapper = PackageManagerWrapper(context)
    }
}