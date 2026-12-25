package com.screentime.feature.sites.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.screentime.core.common.Constants
import com.screentime.core.common.getTodayEndMillis
import com.screentime.core.common.getTodayStartMillis
import com.screentime.core.data.AppLockManager
import com.screentime.core.data.PinGuard
import com.screentime.core.data.PinRequest
import com.screentime.core.domain.model.BlockedSite
import com.screentime.core.domain.model.SiteSchedule
import com.screentime.core.domain.repository.SiteRepository
import com.screentime.feature.sites.service.DnsVpnService
import com.screentime.feature.sites.ui.SitePresets
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject

@HiltViewModel
class SitesViewModel @Inject constructor(
    private val siteRepository: SiteRepository,
    private val appLockManager: AppLockManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val pinGuard = PinGuard(appLockManager)
    val pinRequest: StateFlow<PinRequest?> = pinGuard.request

    suspend fun submitPin(pin: String): Boolean = pinGuard.verifyPin(pin)
    suspend fun submitDeviceCredential() = pinGuard.confirmWithDeviceCredential()
    fun cancelPinRequest() = pinGuard.cancel()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _showOnlyEnabled = MutableStateFlow(true)
    val showOnlyEnabled: StateFlow<Boolean> = _showOnlyEnabled

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory

    private val _sitesWithData = MutableStateFlow<List<SiteWithData>>(emptyList())
    val sitesWithData: StateFlow<List<SiteWithData>> = _sitesWithData

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _selectedSite = MutableStateFlow<BlockedSite?>(null)
    val selectedSite: StateFlow<BlockedSite?> = _selectedSite

    /** Dominios ja cadastrados (sem o prefixo "*."), para evitar duplicatas nas sugestoes. */
    private val _existingDomains = MutableStateFlow<Set<String>>(emptySet())
    val existingDomains: StateFlow<Set<String>> = _existingDomains

    init {
        loadSitesWithData()
        observeExistingDomains()
    }

    private fun observeExistingDomains() {
        viewModelScope.launch {
            siteRepository.getAllSites().collect { sites ->
                _existingDomains.value = sites.map { it.domain.removePrefix("*.") }.toSet()
            }
        }
    }

    private var loadJob: kotlinx.coroutines.Job? = null

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        loadSitesWithData()
    }

    fun setShowOnlyEnabled(show: Boolean) {
        _showOnlyEnabled.value = show
        loadSitesWithData()
    }

    fun setSelectedCategory(category: String?) {
        _selectedCategory.value = category
        loadSitesWithData()
    }

    fun selectSite(site: BlockedSite) {
        _selectedSite.value = site
    }

    fun clearSelection() {
        _selectedSite.value = null
    }

    private fun loadSitesWithData() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _isLoading.value = true
            try {
                val sitesFlow = if (_showOnlyEnabled.value) {
                    siteRepository.getEnabledSites()
                } else {
                    siteRepository.getAllSites()
                }
                val schedulesFlow = siteRepository.getAllSchedules()
                val todayAttemptsFlow = siteRepository.getAllAttempts(
                    getTodayStartMillis(),
                    getTodayEndMillis()
                )

                combine(sitesFlow, schedulesFlow, todayAttemptsFlow) { sites, schedules, attempts ->
                    val schedulesMap = schedules.groupBy { it.domain }
                    val attemptsMap = attempts.groupBy { it.domain }

                    sites.map { site ->
                        val siteAttempts = attemptsMap[site.domain].orEmpty()
                        SiteWithData(
                            site = site,
                            schedules = schedulesMap[site.domain].orEmpty(),
                            blockedToday = siteAttempts.count { it.wasBlocked },
                            allowedToday = siteAttempts.count { !it.wasBlocked }
                        )
                    }.filter { siteData ->
                        (_searchQuery.value.isBlank() ||
                            siteData.site.domain.contains(_searchQuery.value, ignoreCase = true)) &&
                        (_selectedCategory.value == null ||
                            SitePresets.CATEGORIES.firstOrNull { it.name == _selectedCategory.value }
                                ?.sites
                                ?.any { it.domain == siteData.site.domain.removePrefix("*.") } == true)
                    }
                }.collect { list ->
                    _sitesWithData.value = list
                    _isLoading.value = false
                }
            } catch (e: Exception) {
                _isLoading.value = false
            }
        }
    }

    fun addSite(domain: String, blockSubdomains: Boolean = true) {
        if (domain.isBlank()) return
        viewModelScope.launch {
            val normalized = normalizeDomain(domain, blockSubdomains)
            if (normalized.removePrefix("*.") in _existingDomains.value) return@launch
            val site = BlockedSite(
                domain = normalized,
                blockSubdomains = blockSubdomains,
                isEnabled = true
            )
            siteRepository.upsertSite(site)
            siteRepository.upsertSchedules(SiteSchedule.createDefault(normalized))
            refreshDns()
        }
    }

    /** Adiciona varios sites de uma vez (ex.: "Adicionar todos" de uma categoria). */
    fun addSites(entries: List<Pair<String, Boolean>>) {
        if (entries.isEmpty()) return
        viewModelScope.launch {
            val existing = _existingDomains.value.toMutableSet()
            entries.forEach { (domain, blockSubdomains) ->
                if (domain.isBlank()) return@forEach
                val normalized = normalizeDomain(domain, blockSubdomains)
                val base = normalized.removePrefix("*.")
                if (!existing.add(base)) return@forEach
                val site = BlockedSite(
                    domain = normalized,
                    blockSubdomains = blockSubdomains,
                    isEnabled = true
                )
                siteRepository.upsertSite(site)
                siteRepository.upsertSchedules(SiteSchedule.createDefault(normalized))
            }
            refreshDns()
        }
    }

    fun removeSite(domain: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Remover site",
                message = "Confirme para remover $domain da lista de bloqueio."
            ) {
                viewModelScope.launch {
                    siteRepository.deleteSite(domain)
                    refreshDns()
                    onDone()
                }
            }
        }
    }

    fun removeSites(domains: List<String>, onDone: () -> Unit = {}) {
        if (domains.isEmpty()) return
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = if (domains.size == 1) "Remover site" else "Remover ${domains.size} sites",
                message = "Confirme para remover ${if (domains.size == 1) domains.first() else "esses sites"} da lista de bloqueio."
            ) {
                viewModelScope.launch {
                    domains.forEach { siteRepository.deleteSite(it) }
                    refreshDns()
                    onDone()
                }
            }
        }
    }

    fun toggleSiteEnabled(domain: String, enabled: Boolean) {
        if (enabled) {
            applyToggleSiteEnabled(domain, true)
        } else {
            viewModelScope.launch {
                pinGuard.runOrRequest(
                    title = "Desativar site",
                    message = "Confirme para desativar o bloqueio de $domain."
                ) { applyToggleSiteEnabled(domain, false) }
            }
        }
    }

    private fun applyToggleSiteEnabled(domain: String, enabled: Boolean) {
        viewModelScope.launch {
            siteRepository.getSite(domain).first()?.let { site ->
                siteRepository.upsertSite(site.copy(isEnabled = enabled, updatedAt = System.currentTimeMillis()))
                refreshDns()
            }
        }
    }

    fun setSitesEnabled(domains: List<String>, enabled: Boolean, onDone: () -> Unit = {}) {
        if (domains.isEmpty()) return
        if (enabled) {
            applySetSitesEnabled(domains, true, onDone)
        } else {
            viewModelScope.launch {
                pinGuard.runOrRequest(
                    title = if (domains.size == 1) "Desativar site" else "Desativar ${domains.size} sites",
                    message = "Confirme para desativar ${if (domains.size == 1) "o bloqueio de ${domains.first()}" else "esses sites"}."
                ) { applySetSitesEnabled(domains, false, onDone) }
            }
        }
    }

    private fun applySetSitesEnabled(domains: List<String>, enabled: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            domains.forEach { domain ->
                siteRepository.getSite(domain).first()?.let { site ->
                    siteRepository.upsertSite(
                        site.copy(isEnabled = enabled, updatedAt = System.currentTimeMillis())
                    )
                }
            }
            refreshDns()
            onDone()
        }
    }

    /** Desliga o filtro por DNS (VPN local) depois de pedir o PIN, se ativo. */
    fun disableDnsFilter(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            pinGuard.runOrRequest(
                title = "Desligar filtro de sites",
                message = "Confirme para desligar o filtro por DNS. O bloqueio por acessibilidade continua ativo."
            ) {
                DnsVpnService.disable(context)
                onDone()
            }
        }
    }

    fun updateDaySchedule(
        domain: String,
        dayOfWeek: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            val schedule = SiteSchedule(
                domain = domain,
                dayOfWeek = dayOfWeek,
                isBlocked = enabled,
                startTimeMinutes = (startHour * 60 + startMinute).coerceIn(0, 1439),
                endTimeMinutes = (endHour * 60 + endMinute).coerceIn(0, 1439)
            )
            siteRepository.upsertSchedule(schedule)
            refreshDns()
        }
    }

    fun copyDaySchedule(domain: String, fromDay: Int, toDay: Int) {
        viewModelScope.launch {
            siteRepository.getSchedule(domain, fromDay).first()?.let { schedule ->
                siteRepository.upsertSchedule(schedule.copy(dayOfWeek = toDay))
                refreshDns()
            }
        }
    }

    /** Avisa o DnsVpnService para reconstruir a lista de dominios bloqueados agora. */
    private fun refreshDns() {
        context.sendBroadcast(
            Intent(Constants.ACTION_REFRESH_DOMAIN_TRIE).setPackage(context.packageName)
        )
    }

    private fun normalizeDomain(domain: String, blockSubdomains: Boolean): String {
        var normalized = domain.lowercase().trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("www.")
            .substringBefore('/')
        if (normalized.startsWith("*.") && !blockSubdomains) {
            normalized = normalized.substring(2)
        } else if (blockSubdomains && !normalized.startsWith("*.")) {
            normalized = "*.$normalized"
        }
        return normalized
    }

    data class SiteWithData(
        val site: BlockedSite,
        val schedules: List<SiteSchedule>,
        val blockedToday: Int,
        val allowedToday: Int
    ) {
        val isActiveToday: Boolean
            get() = schedules.isEmpty() || schedules.any { SiteWithData.isScheduleActive(it) }

        val todaySchedule: SiteSchedule?
            get() = schedules.firstOrNull { SiteWithData.isScheduleActive(it) }

        companion object {
            fun isScheduleActive(schedule: SiteSchedule): Boolean {
                if (!schedule.isBlocked) return false
                val cal = Calendar.getInstance()
                val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
                if (dayOfWeek != schedule.dayOfWeek) return false
                val currentMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                return schedule.isActiveAt(currentMinutes)
            }
        }
    }
}
