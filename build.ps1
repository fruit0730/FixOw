[CmdletBinding()]
param([switch]$Preview, [switch]$Unsigned)
$ErrorActionPreference = 'Stop'
$required = @('ANDROID_JAR', 'BUILD_TOOLS')
if (-not $Unsigned) { $required += @('KS', 'KS_PASS', 'KS_ALIAS') }
foreach ($name in $required) {
    if (-not [Environment]::GetEnvironmentVariable($name)) { throw "Set $name first." }
}
if (-not $env:KS_KEY_PASS) { $env:KS_KEY_PASS = $env:KS_PASS }
function Invoke-FixOwBuildCommand {
    param([string]$Executable, [object[]]$Arguments)
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Executable failed ($LASTEXITCODE)" }
}
Push-Location $PSScriptRoot
try {
    $output = Join-Path $PSScriptRoot ('out/' + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Force "$output/gen", "$output/classes", "$output/dex" | Out-Null
    Invoke-FixOwBuildCommand "$env:BUILD_TOOLS/aapt2.exe" @('compile', '--dir', 'res', '-o', "$output/res.zip")
    $manifest = Join-Path $output 'AndroidManifest.xml'
    $manifestText = Get-Content -LiteralPath 'AndroidManifest.xml' -Raw
    $apk = if ($Preview) { 'FixOw-preview.apk' } elseif ($Unsigned) { 'FixOw-unsigned.apk' } else { 'FixOw.apk' }
    if ($Preview) {
        $manifestText = $manifestText.Replace('package="cn.classfruit.fixow"', 'package="cn.classfruit.fixow.preview"').Replace('android:label="@string/app_name"', 'android:label="FixOw Preview"')
    }
    [IO.File]::WriteAllText($manifest, $manifestText, [Text.UTF8Encoding]::new($false))
    Invoke-FixOwBuildCommand "$env:BUILD_TOOLS/aapt2.exe" @('link', '-o', "$output/base.apk", '--manifest', $manifest, '--custom-package', 'cn.classfruit.fixow', '-I', $env:ANDROID_JAR, '--java', "$output/gen", '-A', 'assets', "$output/res.zip")
    $sources = @(Get-ChildItem 'src/cn/classfruit/fixow/*.java' | ForEach-Object FullName)
    Invoke-FixOwBuildCommand 'javac' (@('-encoding', 'UTF-8', '--release', '11', '-classpath', $env:ANDROID_JAR, '-sourcepath', 'stubs', '-d', "$output/classes") + $sources + @("$output/gen/cn/classfruit/fixow/R.java"))
    $classes = @(Get-ChildItem "$output/classes/cn/classfruit/fixow/*.class" | ForEach-Object FullName)
    $dexArguments = @('--release', '--min-api', '24', '--classpath', "$output/classes", '--lib', $env:ANDROID_JAR, '--output', "$output/dex") + $classes
    Invoke-FixOwBuildCommand 'java' (@('-cp', "$env:BUILD_TOOLS/lib/d8.jar", 'com.android.tools.r8.D8') + $dexArguments)
    Invoke-FixOwBuildCommand 'python' @('-c', 'import zipfile,sys,pathlib; p=pathlib.Path(sys.argv[1]); z=zipfile.ZipFile(p/"base.apk"); o=zipfile.ZipFile(p/"unsigned.apk","w",zipfile.ZIP_DEFLATED); [o.writestr(i,z.read(i.filename)) for i in z.infolist() if i.filename!="classes.dex"]; o.write(p/"dex/classes.dex","classes.dex"); o.close(); z.close()', $output)
    Invoke-FixOwBuildCommand "$env:BUILD_TOOLS/zipalign.exe" @('-f', '4', "$output/unsigned.apk", "$output/aligned.apk")
    if ($Unsigned) {
        Copy-Item -LiteralPath "$output/aligned.apk" -Destination $apk
    } else {
    Invoke-FixOwBuildCommand "$env:BUILD_TOOLS/apksigner.bat" @('sign', '--ks', $env:KS, '--ks-pass', 'env:KS_PASS', '--key-pass', 'env:KS_KEY_PASS', '--ks-key-alias', $env:KS_ALIAS, '--out', $apk, "$output/aligned.apk")
    Invoke-FixOwBuildCommand "$env:BUILD_TOOLS/apksigner.bat" @('verify', $apk)
    }
    Write-Output "Built $PSScriptRoot/$apk"
} finally { Pop-Location }
