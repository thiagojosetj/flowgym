#requires -Version 7.2
[CmdletBinding(DefaultParameterSetName = 'Sign')]
param(
    [Parameter(Mandatory, ParameterSetName = 'Create')][switch] $CreateKey,
    [Parameter(Mandatory, ParameterSetName = 'Backup')][string] $BackupTo,
    [Parameter(Mandatory, ParameterSetName = 'Sign')][string] $OutputApk,
    [Parameter(ParameterSetName = 'Sign')][string] $AndroidHome = $env:ANDROID_HOME
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
if (-not $IsWindows) { throw 'Windows com PowerShell 7 é necessário.' }
$dir = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'FlowGym\Signing'
$store = Join-Path $dir 'release.p12'
$protected = Join-Path $dir 'release.dpapi'
$aliasName = 'flowgym'
$java = (Get-Command java.exe -CommandType Application | Select-Object -First 1).Source
$keytool = Join-Path (Split-Path -Parent $java) 'keytool.exe'
if (-not (Test-Path -LiteralPath $keytool -PathType Leaf)) { throw 'Instale o JDK 21.' }

function Invoke-FlowGymSigningTool([string] $Executable, [string[]] $ToolArgs,
    [securestring] $Primary, [securestring] $Secondary = $null) {
    $info = [Diagnostics.ProcessStartInfo]::new($Executable)
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardInput = $true
    foreach ($arg in $ToolArgs) { $info.ArgumentList.Add($arg) }
    foreach ($name in 'JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS', 'CLASSPATH') {
        $null = $info.Environment.Remove($name)
    }
    try {
        $info.Environment['FG_STORE_PASS'] = [Net.NetworkCredential]::new('', $Primary).Password
        if ($Secondary) {
            $info.Environment['FG_COPY_PASS'] = [Net.NetworkCredential]::new('', $Secondary).Password
        }
        $proc = [Diagnostics.Process]::Start($info)
        try {
            $proc.StandardInput.Close()
            $proc.WaitForExit()
            if ($proc.ExitCode -ne 0) { throw 'A operação com a chave não foi concluída.' }
        } finally { $proc.Dispose() }
    } finally {
        $null = $info.Environment.Remove('FG_STORE_PASS')
        $null = $info.Environment.Remove('FG_COPY_PASS')
    }
}

function Get-FlowGymNewFile([string] $Target, [string] $Suffix) {
    $full = [IO.Path]::GetFullPath($Target, $PWD.Path)
    if ([IO.Path]::GetExtension($full) -ne $Suffix -or (Test-Path -LiteralPath $full) -or
        -not (Test-Path -LiteralPath (Split-Path -Parent $full) -PathType Container)) {
        throw 'Escolha um nome novo com a extensão esperada em uma pasta existente.'
    }
    return $full
}
function Assert-FlowGymLocalFolder([string] $Folder) {
    $drive = [IO.DriveInfo]::new([IO.Path]::GetPathRoot($Folder))
    if ($drive.DriveType -notin 'Fixed','Removable') { throw 'Escolha armazenamento local.' }
    $parent = [IO.DirectoryInfo]::new($Folder)
    while ($parent) {
        if ($parent.Exists -and ($parent.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            throw 'Não use atalhos, junções nem pastas sincronizadas para armazenar a chave.'
        }
        $parent = $parent.Parent
    }
}

Assert-FlowGymLocalFolder $dir

if ($CreateKey) {
    if (Test-Path -LiteralPath $dir) {
        throw 'A pasta de assinatura já existe. Preserve a chave original.'
    }
    $current = [Security.Principal.WindowsIdentity]::GetCurrent().User
    $acl = [Security.AccessControl.DirectorySecurity]::new()
    $acl.SetOwner($current)
    $acl.SetAccessRuleProtection($true, $false)
    $acl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new(
        $current, 'FullControl', 'ContainerInherit,ObjectInherit', 'None', 'Allow'))
    $stage = $dir + '-' + [Guid]::NewGuid().ToString('N')
    $stageKey = Join-Path $stage 'release.p12'
    $stagePassword = Join-Path $stage 'release.dpapi'
    $null = [IO.Directory]::CreateDirectory($stage)
    Set-Acl -LiteralPath $stage -AclObject $acl
    $secret = ConvertTo-SecureString -String ([Convert]::ToHexString(
        [Security.Cryptography.RandomNumberGenerator]::GetBytes(32))) -AsPlainText -Force
    try {
        $secret | ConvertFrom-SecureString | Set-Content -LiteralPath $stagePassword -NoNewline -Encoding ascii
        Invoke-FlowGymSigningTool $keytool @('-genkeypair', '-keystore', $stageKey, '-storetype', 'PKCS12',
            '-alias', $aliasName, '-keyalg', 'RSA', '-keysize', '3072', '-validity', '10000',
            '-dname', 'CN=FlowGym', '-storepass:env', 'FG_STORE_PASS', '-keypass:env', 'FG_STORE_PASS') $secret
        $reloaded = Get-Content -LiteralPath $stagePassword -Raw | ConvertTo-SecureString
        try {
            Invoke-FlowGymSigningTool $keytool @('-list', '-keystore', $stageKey,
                '-alias', $aliasName, '-storepass:env', 'FG_STORE_PASS') $reloaded
        } finally { $reloaded.Dispose() }
        [IO.Directory]::Move($stage, $dir)
    } finally {
        $secret.Dispose()
        if (Test-Path -LiteralPath $stage -PathType Container) {
            foreach ($file in $stageKey, $stagePassword) {
                if (Test-Path -LiteralPath $file -PathType Leaf) { Remove-Item -LiteralPath $file }
            }
            [IO.Directory]::Delete($stage, $false)
        }
    }
    Write-Output 'Chave criada para este usuário. Faça uma cópia portátil com -BackupTo.'
    return
}

if (-not (Test-Path -LiteralPath $store -PathType Leaf) -or
    -not (Test-Path -LiteralPath $protected -PathType Leaf)) {
    throw 'Nenhuma chave disponível. Recupere a chave original antes de atualizar uma versão publicada.'
}
$secret = Get-Content -LiteralPath $protected -Raw | ConvertTo-SecureString
try {
    if ($BackupTo) {
        $dest = Get-FlowGymNewFile $BackupTo '.p12'
        $root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')) + '\'
        if ($dest.StartsWith($root, [StringComparison]::OrdinalIgnoreCase) -or $dest.StartsWith('\\')) {
            throw 'Guarde a cópia em uma pasta local fora do repositório.'
        }
        Assert-FlowGymLocalFolder (Split-Path -Parent $dest)
        $tempCopy = $dest + '.' + [Guid]::NewGuid().ToString('N') + '.tmp'
        $pass = Read-Host -AsSecureString 'Nova senha para a cópia portátil (mínimo de 16 caracteres)'
        $repeat = Read-Host -AsSecureString 'Repita a nova senha'
        try {
            if ($pass.Length -lt 16 -or [Net.NetworkCredential]::new('', $pass).Password -cne
                [Net.NetworkCredential]::new('', $repeat).Password) {
                throw 'As senhas precisam ser iguais e ter pelo menos 16 caracteres.'
            }
            Invoke-FlowGymSigningTool $keytool @('-importkeystore', '-srckeystore', $store,
                '-srcstoretype', 'PKCS12', '-srcalias', $aliasName, '-srcstorepass:env', 'FG_STORE_PASS',
                '-destkeystore', $tempCopy, '-deststoretype', 'PKCS12', '-destalias', $aliasName,
                '-deststorepass:env', 'FG_COPY_PASS', '-destkeypass:env', 'FG_COPY_PASS') $secret $pass
            Invoke-FlowGymSigningTool $keytool @('-list', '-keystore', $tempCopy, '-alias', $aliasName,
                '-storepass:env', 'FG_STORE_PASS') $pass
            [IO.File]::Move($tempCopy, $dest)
        } finally {
            $pass.Dispose()
            $repeat.Dispose()
            if (Test-Path -LiteralPath $tempCopy -PathType Leaf) { Remove-Item -LiteralPath $tempCopy }
        }
        return
    }

    $out = Get-FlowGymNewFile $OutputApk '.apk'
    $unsigned = Join-Path $PSScriptRoot '../android-app/app/build/outputs/apk/release/app-release-unsigned.apk'
    if (!$AndroidHome) { throw 'Informe -AndroidHome com a pasta do SDK.' }
    $signer = Join-Path $AndroidHome 'build-tools/37.0.0/lib/apksigner.jar'
    if (-not (Test-Path -LiteralPath $signer -PathType Leaf) -or
        -not (Test-Path -LiteralPath $unsigned -PathType Leaf)) {
        throw 'Confira o SDK, o Build Tools 37.0.0 e o build de release.'
    }
    if (Test-Path -LiteralPath 'Env:FLOWGYM_KEYSTORE_FILE') {
        throw 'Use um terminal sem assinatura do Gradle e gere novamente a versão sem assinatura.'
    }
    $metadata = Get-Content -Raw -LiteralPath (Join-Path (Split-Path -Parent $unsigned) 'output-metadata.json') |
        ConvertFrom-Json
    if ($metadata.variantName -ne 'release' -or $metadata.applicationId -ne 'io.github.thiagojosetj.flowgym' -or
        $metadata.elements.Count -ne 1 -or $metadata.elements[0].outputFile -ne 'app-release-unsigned.apk') {
        throw 'Os metadados de release não correspondem ao APK sem assinatura.'
    }
    $version = $metadata.elements[0]
    $currentCode = & py -3 -B (Join-Path $PSScriptRoot 'release.py')
    if ($LASTEXITCODE -ne 0 -or [string]$version.versionCode -cne [string]$currentCode) {
        throw 'Compile a revisão correta com FLOWGYM_RELEASE_CODE antes de assinar.'
    }
    $expected = "package: name='$($metadata.applicationId)' versionCode='$($version.versionCode)' versionName='$($version.versionName)' "
    $aapt = Join-Path $AndroidHome 'build-tools/37.0.0/aapt2.exe'
    $badging = & $aapt dump badging $unsigned
    if ($LASTEXITCODE -ne 0 -or !$badging[0].StartsWith($expected, [StringComparison]::Ordinal) -or
        $badging -notcontains "application-label:'FlowGym'" -or $badging -contains 'application-debuggable' -or
        $badging -notcontains "uses-permission: name='android.permission.INTERNET'" -or
        $badging -notcontains "uses-permission: name='android.permission.REQUEST_INSTALL_PACKAGES'") {
        throw 'O pacote, a versão ou as permissões do APK não correspondem ao release.'
    }
    Write-Output "FlowGym $($version.versionName) ($($version.versionCode))"
    Assert-FlowGymLocalFolder (Split-Path -Parent $out)
    $stageApk = $out + '.' + [Guid]::NewGuid().ToString('N') + '.apk'
    try {
        Invoke-FlowGymSigningTool $java @('-jar', $signer, 'sign', '--ks', $store,
            '--ks-key-alias', $aliasName, '--ks-pass', 'env:FG_STORE_PASS', '--key-pass', 'env:FG_STORE_PASS',
            '--v4-signing-enabled', 'false', '--out', $stageApk, $unsigned) $secret
        $previousSdk = $env:ANDROID_HOME
        try {
            $env:ANDROID_HOME = $AndroidHome
            $null = & py -3 -B (Join-Path $PSScriptRoot 'release.py') --apk $stageApk
            if ($LASTEXITCODE -ne 0) { throw 'Falha ao verificar a versão ou a identidade do APK.' }
        } finally { $env:ANDROID_HOME = $previousSdk }
        [IO.File]::Move($stageApk, $out)
    } finally {
        if (Test-Path -LiteralPath $stageApk -PathType Leaf) { Remove-Item -LiteralPath $stageApk }
    }
    Get-FileHash -LiteralPath $out -Algorithm SHA256
} finally { $secret.Dispose() }
