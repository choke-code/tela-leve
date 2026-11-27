# Screen Time Control

> Um aplicativo Android nativo, gratuito e open-source para controle de tempo de tela, limites de apps e bloqueio de sites — inspirado no Bem-estar Digital da Samsung, mas com personalização total.

![Android](https://img.shields.io/badge/Android-8.0%2B-green)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-blue)
![Compose](https://img.shields.io/badge/Jetpack_Compose-Material3-orange)
![License](https://img.shields.io/badge/License-GPL--3.0-red)

## ✨ Funcionalidades

### 📱 Monitoramento de Apps
- Lista todos os apps instalados com ícones e nomes originais
- Tempo de uso em tempo real (foreground)
- Histórico diário, semanal e mensal
- Dados reais via `UsageStatsManager` + `queryEvents()` replay

### ⏱️ Limites Individuais por App
- Limite diário personalizado por app (ex: Instagram 30min, YouTube 1h)
- Ativar/desativar limites instantaneamente
- Período de tolerância configurável (padrão 5 min)
- Notificações quando limite é atingido

### 📅 Programação Semanal Completa
- Grade 7 dias × 24h por app
- Edição individual por dia (clique no dia → altera só aquele dia)
- Copiar programação de um dia para outro
- Desativar limite em dias específicos
- Fallback automático para limite diário padrão

### 🚫 Bloqueio Automático de Apps
- **Foreground Service** (`specialUse`) + polling `UsageEvents` (900ms)
- **Overlay Activity** translúcida sobre app bloqueado
- Sem `AccessibilityService` — compatível com Play Store
- Timer armado para tempo restante exato

### 🌐 Bloqueio de Sites (DNS via VPN Local)
- `VpnService` **DNS-only** — roda só tráfego DNS (UDP 53, DoH 443)
- Bloqueia domínios e subdomínios com wildcard (`*.youtube.com`)
- Listas personalizadas com agendamento semanal por site
- Log de tentativas de acesso (bloqueadas/permitidas)
- **Zero interceptação HTTPS** — privacidade total
- **Sem servidores externos** — tudo local no dispositivo

### 📊 Dashboard de Estatísticas
- Tempo total de tela (dia/semana/mês)
- Top apps mais usados
- Gráficos de uso diário (barras/linhas)
- Comparação entre dias da semana
- Sites bloqueados + tentativas de acesso
- Gráficos com **Vico** (Compose nativo, leve)

### ⚙️ Configurações Completas
- Gerenciamento de permissões (Usage Access, Overlay, Bateria, VPN)
- Tema: Sistema / Claro / Escuro (Material 3 Dynamic Color)
- Reset diário configurável (padrão meia-noite)
- Período de tolerância global
- Export/Import configurações (JSON)
- Guia para "Never Sleeping Apps" na Samsung

## 🏗️ Arquitetura

```
screen-time-control/
├── app/                          # Application module
├── core/
│   ├── common/                   # Constants, Extensions, Utilities
│   ├── data/                     # DataStore Preferences (Settings)
│   ├── database/                 # Room Database (Entities, DAOs, Repositories)
│   ├── domain/                   # Pure Kotlin Models, Repository Interfaces
│   └── ui/                       # Theme (Material3), Common Components, Charts
├── feature/
│   ├── apps/                     # App listing, limits, weekly schedules
│   ├── sites/                    # Site blocking, schedules, access logs
│   ├── blocking/                 # Foreground Service, Overlay, VPN Service
│   ├── statistics/               # Dashboard, charts, history
│   └── settings/                 # Permissions, appearance, backup
├── build-logic/                  # Convention Plugins (Kotlin DSL)
├── gradle/
│   └── libs.versions.toml        # Version Catalog
└── .github/workflows/            # CI/CD (Build, Test, Release)
```

**Padrões:**
- **Clean Architecture** + **MVVM** (ViewModel + StateFlow/Flow)
- **Multimodule** — separação clara de responsabilidades
- **Hilt** para Dependency Injection
- **Kotlin Flow** + **Coroutines** para assincronismo
- **Room** para persistência local (SQLite)
- **DataStore Preferences** para configurações
- **100% Kotlin**, **100% Jetpack Compose** (sem XML layouts)

## 🛠️ Tecnologias

| Categoria | Biblioteca | Versão |
|-----------|------------|--------|
| Language | Kotlin | 2.0.20 |
| Build | AGP | 8.6.0 |
| UI | Jetpack Compose + Material 3 | 2024.12.00 / 1.3.1 |
| DI | Hilt (KSP) | 2.51.1 |
| Database | Room (KSP) | 2.6.1 |
| Preferences | DataStore | 1.1.1 |
| Async | Coroutines + Flow | 1.8.1 |
| Navigation | Navigation Compose | 2.8.4 |
| Images | Coil | 2.6.0 |
| Charts | Vico Compose | 1.0.0-beta03 |
| Serialization | Kotlinx Serialization | 1.6.3 |
| Testing | JUnit, MockK, Compose UI Test | latest |

## 📋 Requisitos

- **Android 8.0+** (API 26)
- **Target SDK 35** (Android 15)
- Permissões especiais (concedidas pelo usuário nas configurações):
  - **Acesso aos dados de uso** (`PACKAGE_USAGE_STATS`)
  - **Exibir sobre outros apps** (`SYSTEM_ALERT_WINDOW`)
  - **VPN local** (para bloqueio de sites)
- Recomendado: desativar otimização de bateria / adicionar a "Never Sleeping Apps" (Samsung)

## 🚀 Como Compilar

### Pré-requisitos
1. **JDK 17** — [Eclipse Temurin](https://adoptium.net/temurin/releases/?version=17)
2. **Android Studio Koala+** — [developer.android.com/studio](https://developer.android.com/studio)
   - Android SDK Platform 35
   - Android SDK Build-Tools 35
   - Android Emulator (opcional)
3. **Git**

### Passos
```bash
# Clone o repositório
git clone https://github.com/seu-usuario/screen-time-control.git
cd screen-time-control

# Abra no Android Studio
# File → Open → selecione a pasta do projeto

# Ou compile via linha de comando
./gradlew assembleDebug      # APK de debug
./gradlew assembleRelease    # APK de release (precisa keystore)
./gradlew bundleRelease      # AAB para Play Store
```

### Keystore para Release (opcional)
Crie `local.properties` na raiz:
```properties
storeFile=../keystore/release.jks
storePassword=***
keyAlias=screen-time-key
keyPassword=***
```

## 📦 Instalação no Celular

### Via GitHub Releases (Recomendado)
1. Acesse a aba **Releases** do repositório no navegador do celular
2. Baixe o `app-release.apk` mais recente
3. Abra o arquivo → **Instalar**
4. Se solicitado, permita "Instalar apps desconhecidos" para o navegador

### Via ADB (Desenvolvimento)
```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

### Primeira Execução — Conceda as Permissões
1. **Acesso aos dados de uso** → Ativar
2. **Exibir sobre outros apps** → Ativar
3. **Bateria** → "Não otimizado" / "Never sleeping apps" (Samsung)
4. **VPN** → OK (quando ativar bloqueio de sites pela primeira vez)

## ⚠️ Limitações Conhecidas

| Limitação | Detalhe | Mitigação |
|-----------|---------|-----------|
| **Uma VPN por vez** | Android permite apenas 1 `VpnService` ativo | Pausar bloqueio de sites se usar outro VPN |
| **Lag UsageEvents (~15s)** | Eventos de uso chegam com atraso | Polling 900ms + timer para tempo restante |
| **Samsung Sleeping Apps** | App pode ser morto em background | Guia para "Never sleeping apps" + FGS specialUse |
| **DoH (DNS over HTTPS)** | Chrome/Firefox/Edge com Secure DNS ignoram VPN DNS | Detectar apps conhecidos + sugerir desativar DoH |
| **Apps com IP direto** | Raro, mas alguns apps usam IP fixo | Bloqueio por UID (corta todo DNS do app) |
| **Work Profile/Island** | VPN só afeta perfil principal | Documentado — use no perfil principal |

## 📄 Licença

**GPL-3.0** — Software livre: você pode usar, estudar, modificar e distribuir, desde que mantenha a licença.

> Este projeto não coleta dados, não tem anúncios, não tem compras internas, não depende de servidores externos. **100% gratuito, 100% seu.**

## 🤝 Contribuindo

1. Fork o projeto
2. Crie uma branch (`git checkout -b feature/nova-funcionalidade`)
3. Commit suas mudanças (`git commit -m 'feat: adiciona X'`)
4. Push para a branch (`git push origin feature/nova-funcionalidade`)
5. Abra um Pull Request

## 📚 Documentação Adicional

- [Arquitetura](docs/architecture.md)
- [Permissões](docs/permissions.md)
- [Limitações](docs/limitations.md)
- [Como compilar](docs/building.md)
- [Design da VPN DNS](docs/vpn-design.md)

## 🙏 Créditos

- Inspirado em **Samsung Digital Wellbeing** e **Google Digital Wellbeing**
- Referências de implementação: **NetGuard**, **Traffic Blocker**, **NetValve**, **BlockAds**, **HonorFit**, **ReClaim**, **Open TimeLimit**
- Ícones: Material Icons
- Gráficos: [Vico](https://github.com/patrykpolewicz/vico)

---

**Desenvolvido com ❤️ para quem quer controle real do seu tempo digital.**