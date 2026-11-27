<# 
.SYNOPSIS
    Configura ambiente completo para build do ScreenTime Control
    - JDK 17 (Eclipse Temurin)
    - Android SDK (cmdline-tools + platform-tools + API 35)
    - Gradle wrapper
    - Build do projeto

.USAGE
    PowerShell como Administrador:
    Set-ExecutionPolicy -ExecutionPolicy RemoteSigned -Scope CurrentUser
    .\setup-env.ps1
#>

param(
    [switch]$SkipJdk,
    [switch]$SkipSdk,
    [switch]$SkipBuild,
    [string]$ProjectPath = "C:\Users\rosan\OneDrive\Documentos\Default Project\screen-time-control"
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"

function Write-Status { param([string]$Msg) Write-Host "[$(Get-Date -Format 'HH:mm:ss')] $Msg" -ForegroundColor Cyan }
function Write-OK { param([string]$Msg) Write-Host "  ✓ $Msg" -ForegroundColor Green }
function Write-ERR { param([string]$Msg) Write-Host "  ✗ $Msg" -ForegroundColor Red }
function Write-WARN { param([string]$Msg) Write-Host "  ⚠ $Msg" -ForegroundColor Yellow }

# Verifica Admin
if (-NOT ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    Write-ERR "Execute como Administrador (botão direito → Executar como Administrador)"
    exit 1
}

Write-Status "=== ScreenTime Control - Setup de Ambiente ==="
Write-Status "Projeto: $ProjectPath"

# 1. Verifica/instala winget
if (-not (Get-Command winget -ErrorAction SilentlyContinue)) {
    Write-Status "Instalando App Installer (winget)..."
    try {
        Add-AppxPackage -Path "https://aka.ms/winget" -ErrorAction Stop
        Write-OK "winget instalado"
    } catch {
        Write-WARN "Falha ao instalar winget automático. Instale manualmente: https://github.com/microsoft/winget-cli/releases"
    }
}

# 2. JDK 17
if (-not $SkipJdk) {
    Write-Status "Verificando JDK 17..."
    $javaHome = $env:JAVA_HOME
    $java17Found = $false

    if ($javaHome -and (Test-Path "$javaHome\bin\java.exe")) {
        $ver = & "$javaHome\bin\java.exe" -version 2>&1 | Select-String "version"
        if ($ver -match '17\.') { $java17Found = $true }
    }

    if (-not $java17Found) {
        Write-Status "Instalando Eclipse Temurin JDK 17 via winget..."
        try {
            winget install --id EclipseAdoptium.Temurin.17.JDK --silent --accept-source-agreements --accept-package-agreements
            Write-OK "JDK 17 instalado"
        } catch {
            Write-ERR "Falha no winget. Baixando manualmente..."
            $url = "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.12%2B7/OpenJDK17U-jdk_x64_windows_hotspot_17.0.12_7.msi"
            $msi = "$env:TEMP\OpenJDK17.msi"
            Invoke-WebRequest -Uri $url -OutFile $msi -UseBasicParsing
            Start-Process msiexec.exe -ArgumentList "/i `$msi /quiet /norestart" -Wait
            Write-OK "JDK 17 instalado (manual)"
        }

        # Atualiza JAVA_HOME
        $installPaths = @(
            "C:\Program Files\Eclipse Adoptium\jdk-17*",
            "C:\Program Files\Microsoft\jdk-17*",
            "C:\Program Files\Java\jdk-17*"
        )
        foreach ($p in $installPaths) {
            $dir = Get-ChildItem $p -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
            if ($dir) {
                [Environment]::SetEnvironmentVariable("JAVA_HOME", $dir.FullName, "Machine")
                $env:JAVA_HOME = $dir.FullName
                Write-OK "JAVA_HOME = $($dir.FullName)"
                break
            }
        }
    } else {
        Write-OK "JDK 17 já presente: $javaHome"
    }
}

# 3. Android SDK
if (-not $SkipSdk) {
    Write-Status "Configurando Android SDK..."
    $androidHome = "$env:USERPROFILE\AppData\Local\Android\Sdk"
    $cmdlineTools = "$androidHome\cmdline-tools\latest"

    # Cria diretórios
    New-Item -ItemType Directory -Force -Path "$androidHome\cmdline-tools" | Out-Null

    # Baixa cmdline-tools se não existir
    if (-not (Test-Path "$cmdlineTools\bin\sdkmanager.bat")) {
        Write-Status "Baixando command line tools..."
        $url = "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
        $zip = "$env:TEMP\cmdline-tools.zip"
        Invoke-WebRequest -Uri $url -OutFile $zip -UseBasicParsing
        Expand-Archive -Path $zip -DestinationPath "$androidHome\cmdline-tools" -Force
        # Move para latest
        $extracted = Get-ChildItem "$androidHome\cmdline-tools" -Directory | Where-Object { $_.Name -ne "latest" } | Select-Object -First 1
        if ($extracted) {
            Move-Item -Path $extracted.FullName -Destination "$cmdlineTools" -Force
        }
        Write-OK "cmdline-tools instalado"
    }

    $sdkmanager = "$cmdlineTools\bin\sdkmanager.bat"
    $avdmanager = "$cmdlineTools\bin\avdmanager.bat"

    # Aceita licenças
    Write-Status "Aceitando licenças SDK..."
    $licenses = @(
        "platforms;android-35",
        "build-tools;35.0.0",
        "platform-tools",
        "emulator",
        "system-images;android-35;google_apis;x86_64"
    )

    foreach ($pkg in $licenses) {
        Write-Status "Instalando $pkg..."
        & $sdkmanager --install $pkg
    }

    # Aceita licenças automaticamente
    $licenseDir = "$androidHome\licenses"
    New-Item -ItemType Directory -Force -Path $licenseDir | Out-Null
    @(
        "8933bad161af4178b1185d1a37fbf41ea5269c55",
        "d56f5187479451eabf01fb78af6dfcb131a6481e",
        "24333f8a63b6825ea9c5514f83c2829b004d1fee"
    ) | ForEach-Object {
        Set-Content -Path "$licenseDir\android-sdk-license" -Value $_ -Force
    }
    Write-OK "Licenças aceitas"

    # Define ANDROID_HOME
    [Environment]::SetEnvironmentVariable("ANDROID_HOME", $androidHome, "Machine")
    [Environment]::SetEnvironmentVariable("ANDROID_SDK_ROOT", $androidHome, "Machine")
    $env:ANDROID_HOME = $androidHome
    $env:ANDROID_SDK_ROOT = $androidHome
    $env:PATH += ";$androidHome\platform-tools;$cmdlineTools\bin"
    Write-OK "ANDROID_HOME = $androidHome"
}

# 4. Gradle Wrapper
Write-Status "Verificando Gradle Wrapper..."
$gradleWrapper = "$ProjectPath\gradlew.bat"
if (-not (Test-Path $gradleWrapper)) {
    Write-Status "Gerando Gradle Wrapper..."
    Push-Location $ProjectPath
    try {
        # Usa gradle local se tiver, senão baixa
        if (Get-Command gradle -ErrorAction SilentlyContinue) {
            gradle wrapper --gradle-version 8.6 --distribution-type bin
        } else {
            Write-WARN "Gradle não encontrado. O wrapper será baixado no primeiro build."
        }
        Write-OK "Wrapper gerado"
    } catch {
        Write-WARN "Falha ao gerar wrapper (será baixado no build)"
    }
    Pop-Location
} else {
    Write-OK "Wrapper já existe"
}

# 5. Build
if (-not $SkipBuild) {
    Write-Status "=== Iniciando Build ==="
    Push-Location $ProjectPath

    # Garante execução
    if (Test-Path "gradlew.bat") {
        Write-Status "Executando: ./gradlew.bat assembleDebug"
        & .\gradlew.bat assembleDebug --no-daemon --stacktrace

        if ($LASTEXITCODE -eq 0) {
            $apk = Get-ChildItem "app\build\outputs\apk\debug\app-debug.apk" -ErrorAction SilentlyContinue
            if ($apk) {
                Write-OK "BUILD SUCCESS!"
                Write-OK "APK: $($apk.FullName)"
                Write-OK "Tamanho: $([math]::Round($apk.Length/1MB, 1)) MB"
            }
        } else {
            Write-ERR "BUILD FALHOU (código $LASTEXITCODE)"
            Write-ERR "Verifique os logs acima para detalhes"
        }
    } else {
        Write-ERR "gradlew.bat não encontrado"
    }

    Pop-Location
}

Write-Status "=== Setup Concluído ==="
Write-Status ""
Write-Status "Próximos passos:"
Write-Status "1. Reinicie o terminal (para pegar JAVA_HOME/ANDROID_HOME)"
Write-Status "2. Conecte o celular (USB debugging) ou crie emulador:"
Write-Status "   $env:ANDROID_HOME\cmdline-tools\latest\bin\avdmanager.bat create avd -n pixel_api35 -k 'system-images;android-35;google_apis;x86_64'"
Write-Status "   $env:ANDROID_HOME\emulator\emulator.exe -avd pixel_api35"
Write-Status "3. Instale: adb install app\build\outputs\apk\debug\app-debug.apk"
Write-Status ""
Write-Status "Para build release (precisa keystore):"
Write-Status "   .\gradlew.bat assembleRelease"