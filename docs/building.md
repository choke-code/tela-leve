# Como Compilar e Gerar APK

## Pré-requisitos

### 1. JDK 17
```bash
# Windows: Baixe o instalador MSI
# https://adoptium.net/temurin/releases/?version=17
# Recomendado: Eclipse Temurin 17 (LTS)

# Verifique:
java -version
# Deve mostrar: openjdk version "17.x.x"
```

### 2. Android Studio
```bash
# Baixe em: https://developer.android.com/studio
# Versão mínima: Koala Feature Drop (2024.1.2) ou superior

# Durante a instalação, marque:
# ✅ Android SDK
# ✅ Android SDK Platform 35
# ✅ Android SDK Build-Tools 35
# ✅ Android Emulator (opcional)
# ✅ Google USB Driver (para debug no dispositivo físico)
```

### 3. Variáveis de Ambiente (Windows)
```
JAVA_HOME = C:\Program Files\Eclipse Adoptium\jdk-17.x.x-hotspot
ANDROID_HOME = %LOCALAPPDATA%\Android\Sdk
PATH += %JAVA_HOME%\bin;%ANDROID_HOME%\platform-tools;%ANDROID_HOME%\cmdline-tools\latest\bin
```

### 4. Aceitar Licenças do SDK
```bash
# No terminal (PowerShell/CMD):
sdkmanager --licenses
# Digite 'y' para todas
```

---

## Clonar e Abrir o Projeto

```bash
# Clone o repositório
git clone https://github.com/seu-usuario/screen-time-control.git
cd screen-time-control

# Abra no Android Studio
# File → Open → selecione a pasta 'screen-time-control'
# OU linha de comando:
# studio64.exe .   (se Android Studio no PATH)
```

---

## Configuração de Keystore (Para Release)

### Gerar Keystore
```bash
# No terminal (dentro da pasta do projeto):
keytool -genkeypair \
  -alias screen-time-key \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -keystore keystore/release.jks \
  -storepass SUA_SENHA_KEYSTORE \
  -keypass SUA_SENHA_KEY \
  -dname "CN=Screen Time Control, OU=Development, O=Personal, L=City, ST=State, C=BR"
```

### Criar `local.properties`
```properties
# Copie local.properties.example para local.properties e edite:
# cp local.properties.example local.properties

storeFile=keystore/release.jks
storePassword=SUA_SENHA_KEYSTORE
keyAlias=screen-time-key
keyPassword=SUA_SENHA_KEY
```

> ⚠️ **NUNCA** commite `local.properties` nem `keystore/release.jks` (estão no `.gitignore`)

---

## Compilar via Linha de Comando

### Debug APK (para teste)
```bash
# Linux/macOS:
./gradlew assembleDebug

# Windows:
gradlew.bat assembleDebug

# Saída:
# app/build/outputs/apk/debug/app-debug.apk
```

### Release APK (assinado, para instalação)
```bash
# Requer local.properties configurado

# Linux/macOS:
./gradlew assembleRelease

# Windows:
gradlew.bat assembleRelease

# Saída:
# app/build/outputs/apk/release/app-release.apk
```

### Release AAB (para Play Store)
```bash
./gradlew bundleRelease

# Saída:
# app/build/outputs/bundle/release/app-release.aab
```

### Limpar Build
```bash
./gradlew clean
```

### Rodar Testes
```bash
# Testes unitários
./gradlew testDebugUnitTest

# Testes instrumentados (precisa device/emulator)
./gradlew connectedDebugAndroidTest

# Lint
./gradlew lintDebug

# Detekt (análise estática)
./gradlew detekt

# Ktlint (formatação)
./gradlew ktlintCheck
# Auto-fix:
./gradlew ktlintFormat
```

---

## Compilar via Android Studio

1. **Build → Make Project** (Ctrl+F9) — compila debug
2. **Build → Generate Signed Bundle/APK** — wizard para release
   - Escolha **APK** ou **Android App Bundle**
   - Selecione keystore (local.properties preenche automaticamente)
   - Build variants: **release**
   - Signature versions: **V1 (Jar) + V2 (Full APK) + V3 + V4**
3. **Build → Build Bundle(s)/APK(s) → Build APK(s)** — debug rápido

---

## Verificar APK Gerado

```bash
# Tamanho
ls -lh app/build/outputs/apk/release/app-release.apk

# Informações do APK
aapt dump badging app/build/outputs/apk/release/app-release.apk

# Ou use: Build → Analyze APK no Android Studio
```

---

## CI/CD Automatizado (GitHub Actions)

O projeto inclui workflows prontos em `.github/workflows/`:

### CI (`.github/workflows/ci.yml`)
- Executa em todo push/PR para `main`/`develop`
- Build debug + release
- Testes unitários
- Lint + Detekt + Ktlint
- Upload de artefatos (APK debug, relatórios)

### Release (`.github/workflows/release.yml`)
- Trigger: push tag `v*` (ex: `git tag v1.0.0 && git push origin v1.0.0`)
- Importa keystore via **GitHub Secrets**
- Build release APK + AAB assinados
- Cria **GitHub Release** com artifacts anexados

### Configurar Secrets no GitHub
Vá em: **Settings → Secrets and variables → Actions → New repository secret**

| Secret | Valor |
|--------|-------|
| `KEYSTORE_BASE64` | `base64 -w0 keystore/release.jks` (output do comando) |
| `KEYSTORE_PASSWORD` | senha do keystore |
| `KEY_ALIAS` | `screen-time-key` |
| `KEY_PASSWORD` | senha da key |

```bash
# Gerar KEYSTORE_BASE64:
base64 -w0 keystore/release.jks
# Copie o output (string longa) para o secret
```

---

## Instalação no Dispositivo

### Via ADB (Desenvolvimento)
```bash
# Debug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Release
adb install -r app/build/outputs/apk/release/app-release.apk
```

### Via Arquivo (Produção)
1. Transfira `app-release.apk` para o celular (Google Drive, Telegram, cabo USB, etc.)
2. No celular, abra o arquivo pelo **Gerenciador de Arquivos** ou **Chrome**
3. Se solicitado: **Configurar → Apps → Acesso especial → Instalar apps desconhecidos** → permita a fonte
4. Toque em **Instalar**

### Primeira Execução - Permissões Obrigatórias
| Permissão | Caminho |
|-----------|---------|
| Acesso aos dados de uso | Configurar → Apps → Acesso especial → Acesso aos dados de uso → Screen Time Control → Permitir |
| Exibir sobre outros apps | Configurar → Apps → Acesso especial → Exibir sobre outros apps → Screen Time Control → Permitir |
| Bateria (Samsung) | Configurar → Bateria → Limites de uso em segundo plano → Apps que nunca dormem → Adicionar |
| Notificações | Dialog nativo (Android 13+) |
| VPN | Dialog nativo (ao ativar bloqueio de sites) |

---

## Troubleshooting

### Erro: "SDK location not found"
```bash
# Crie local.properties com sdk.dir
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
# Ou no Windows:
echo sdk.dir=%LOCALAPPDATA%\Android\Sdk > local.properties
```

### Erro: "Keystore not found"
- Verifique `local.properties` tem `storeFile` correto
- Caminho relativo à raiz do projeto (`app/../keystore/release.jks`)

### Erro: "Execution failed for task ':app:kspDebugKotlin'"
- KSP version deve bater com Kotlin version
- Verifique `gradle/libs.versions.toml`: `ksp = "2.0.20-1.0.14"` para Kotlin 2.0.20

### Erro: "Duplicate class" / "Namespace conflict"
- `namespace` no `build.gradle.kts` de cada módulo deve ser único
- Verifique `settings.gradle.kts` includes

### Build lento / Memória
```properties
# Em gradle.properties (já configurado):
org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g -Dkotlin.daemon.jvm.options=-Xmx2g
org.gradle.parallel=true
org.gradle.caching=true
```

### APK não instala no celular
- Verifique `minSdk 26` (Android 8.0+)
- Desinstale versão anterior (debug vs release têm applicationId diferentes)
- `adb uninstall com.screentime.app` ou `com.screentime.app.debug`

---

## Comandos Úteis

```bash
# Ver dependências
./gradlew app:dependencies --configuration releaseRuntimeClasspath

# Ver tarefas disponíveis
./gradlew tasks --all

# Atualizar wrappers Gradle
./gradlew wrapper --gradle-version 8.8

# Ver versão do projeto
./gradlew properties | grep version

# Analisar APK
./gradlew app:lintVitalRelease
```