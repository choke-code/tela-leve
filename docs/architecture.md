# Arquitetura do Screen Time Control

## Visão Geral

O projeto segue **Clean Architecture** com **MVVM** (Model-View-ViewModel), organizado em módulos independentes que respeitam a regra de dependência: camadas internas não conhecem camadas externas.

```
┌─────────────────────────────────────────────────────────────┐
│                      UI Layer (Compose)                     │
│  Feature Modules: apps, sites, blocking, statistics, settings│
├─────────────────────────────────────────────────────────────┤
│                    Presentation Layer                       │
│  ViewModels + UiState (StateFlow) + Navigation              │
├─────────────────────────────────────────────────────────────┤
│                      Domain Layer                           │
│  Entities (Pure Kotlin) + Repository Interfaces + UseCases  │
├─────────────────────────────────────────────────────────────┤
│                       Data Layer                            │
│  Repository Implementations (Room, DataStore, System APIs)  │
├─────────────────────────────────────────────────────────────┤
│                    Framework Layer                          │
│  Android SDK: UsageStatsManager, VpnService, PackageManager │
└─────────────────────────────────────────────────────────────┘
```

## Módulos

### Core Modules (Independentes de Features)

| Módulo | Responsabilidade |
|--------|------------------|
| `core:common` | Constantes, Extensions, Utilities (sem dependências Android) |
| `core:domain` | Entities puras, Interfaces de Repository, UseCases |
| `core:database` | Room Database, DAOs, Repository Implementations |
| `core:data` | DataStore Preferences (Settings) |
| `core:ui` | Theme Material3, Componentes Compose compartilhados, Charts |

### Feature Modules (Dependem de Core)

| Módulo | Responsabilidade |
|--------|------------------|
| `feature:apps` | Lista de apps, limites diários, programação semanal |
| `feature:sites` | Bloqueio de sites, agendamento, log de acessos |
| `feature:blocking` | Foreground Service, Overlay Activity, VPN Service |
| `feature:statistics` | Dashboard, gráficos, histórico, export |
| `feature:settings` | Permissões, aparência, backup, bateria |

### App Module

| Módulo | Responsabilidade |
|--------|------------------|
| `app` | Application class, MainActivity, Navigation Graph, DI setup |

### Build Logic

| Módulo | Responsabilidade |
|--------|------------------|
| `build-logic:convention` | Convention Plugins (android-library, android-app, build-logic) |

## Fluxo de Dados

### Leitura (Query)
```
UI (Compose) 
  → ViewModel (collectAsStateWithLifecycle) 
  → Repository Interface (Flow) 
  → Room DAO (Flow) 
  → SQLite
```

### Escrita (Command)
```
UI Event 
  → ViewModel (coroutineScope.launch) 
  → UseCase / Repository Interface (suspend) 
  → Room DAO (suspend) 
  → SQLite
```

### System APIs (UsageStats, VPN)
```
Foreground Service / VpnService
  → System API Calls
  → Repository (upsert via suspend)
  → Room
  → Flow notifica UI
```

## Dependency Injection (Hilt)

- **SingletonComponent**: Database, Repositories, SettingsRepository, System Services
- **ViewModelComponent**: ViewModels (scoped to navigation graph / activity)
- **Modules**: `DatabaseModule`, `DataModule`, Feature Modules próprios

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase = ...

    @Provides @Singleton
    fun provideAppRepository(impl: AppRepositoryImpl): AppRepository = impl
}
```

## Estado da UI (UiState Pattern)

```kotlin
sealed interface UiState<out T> {
    data class Success<T>(val data: T) : UiState<T>
    data class Loading<T>(val data: T? = null) : UiState<T>
    data class Error<T>(val message: String, val data: T? = null) : UiState<T>
    object Empty : UiState<Nothing>
}
```

ViewModels expõem `StateFlow<UiState<T>>` coletados no Compose com `collectAsStateWithLifecycle()`.

## Navegação

- **Navigation Compose** com `NavHost` no `MainActivity`
- Rotas tipadas: `apps`, `app_detail/{packageName}`, `weekly_schedule/{packageName}`, etc.
- `HiltViewModel` para ViewModels injetados
- `rememberNavController()` no nível da Activity

## Persistência

### Room Database (`AppDatabase`)
- Entities: `AppInfo`, `AppLimit`, `WeeklySchedule`, `UsageHistory`, `BlockedSite`, `SiteSchedule`, `SiteAccessAttempt`
- DAOs com `Flow` para queries reativas
- Migrações versionadas (exportSchema = true)
- TypeConverters para enums e listas

### DataStore Preferences
- Chaves tipadas (`intPreferencesKey`, `booleanPreferencesKey`, etc.)
- Flow reativo para mudanças de configuração
- Export/Import via JSON (Kotlinx Serialization)

## Sistema de Permissões

| Permissão | API | Verificação | Solicitação |
|-----------|-----|-------------|-------------|
| Usage Stats | `AppOpsManager.checkOpNoThrow` | `Context.isUsageStatsPermissionGranted()` | `Settings.ACTION_USAGE_ACCESS_SETTINGS` |
| Overlay | `Settings.canDrawOverlays` | `Context.canDrawOverlays()` | `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` |
| Battery | `PowerManager.isIgnoringBatteryOptimizations` | `Context.isBatteryOptimizationIgnored()` | `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` |
| VPN | `VpnService.prepare` | `VpnService.prepare() == null` | `VpnService.prepare()` retorna Intent |

## Serviços de Background

### AppMonitorService (Foreground Service)
- Tipo: `specialUse` (Android 14+)
- Polling `UsageStatsManager.queryEvents()` a cada 900ms
- Detecta app em foreground → verifica limite → dispara overlay se necessário
- Timer armado para tempo restante exato
- Auto-start no `BOOT_COMPLETED`

### DnsVpnService (VpnService)
- Roteia apenas tráfego DNS (8.8.8.8/32, 2001:4860:4860::8888/128)
- Parse pacotes DNS (RFC 1035)
- DomainTrie para matching wildcard O(n)
- Resposta `0.0.0.0` para domínios bloqueados
- Forward para upstream DNS se permitido

### LockOverlayActivity
- Theme: `Theme.Translucent.NoTitleBar.Fullscreen`
- LaunchMode: `singleInstance`
- Excluída de recents
- Mostra tempo restante, botão "OK" (fecha overlay + volta home)

## Testes

| Tipo | Ferramentas | Localização |
|------|-------------|-------------|
| Unit | JUnit 4, MockK, Turbine | `src/test` |
| Integration | Room Testing, DataStore Testing | `src/test` |
| UI | Compose UI Test, Espresso | `src/androidTest` |
| Robolectric | Para tests que precisam Context | `src/test` |

## CI/CD (GitHub Actions)

### CI (`.github/workflows/ci.yml`)
- Build Debug + Release
- Unit Tests
- Lint + Detekt + Ktlint
- Upload artifacts (APK, relatórios)

### Release (`.github/workflows/release.yml`)
- Trigger: tags `v*`
- Import keystore (secrets)
- Build Release APK + AAB
- Create GitHub Release com artifacts
- Assinatura automática

## Convenções de Código

- **Kotlin 2.0** + **KSP** (não KAPT)
- **Conventional Commits**: `feat:`, `fix:`, `chore:`, `docs:`, `refactor:`
- **Version Catalog** (`gradle/libs.versions.toml`) para todas as dependências
- **Convention Plugins** para configuração de build reutilizável
- **Detekt** + **Ktlint** no CI