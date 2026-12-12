$ErrorActionPreference = "Stop"

$javaHome = "C:\Users\Dark\AppData\Local\Programs\Eclipse Adoptium\jdk-25.0.2.10-hotspot"
$javacExe = "$javaHome\bin\javac.exe"
$jarExe = "$javaHome\bin\jar.exe"

if (-not (Test-Path $javacExe)) {
    Write-Error "JDK 25 javac not found at: $javacExe"
    exit 1
}

$paperApi26 = "C:\Users\Dark\Desktop\servermc2\libraries\io\papermc\paper\paper-api\26.3.build.175-stable\paper-api-26.3.build.175-stable.jar"
if (-not (Test-Path $paperApi26)) {
    Write-Error "Paper API 26.3 not found at: $paperApi26"
    exit 1
}

$javaFiles = (Get-ChildItem -Path "src\main\java" -Recurse -Filter "*.java").FullName

$latestLibJars = Get-ChildItem -Path "C:\Users\Dark\Desktop\servermc2\libraries" -Recurse -Filter "*.jar" |
    Where-Object { $_.FullName -notlike "*\paper-api\*" } |
    Group-Object { $_.Directory.Parent.FullName } |
    ForEach-Object { ($_.Group | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName }

$allJars = @($paperApi26) + @($latestLibJars)
$cp = ($allJars | Select-Object -Unique) -join ";"

Write-Host "=== PROCEDURAL SPIDER BUILD (PAPER 26.3 / JAVA 25) ==="
& $javacExe -version
Write-Host "Paper API: $paperApi26"
Write-Host "Source files: $($javaFiles.Count)"

if (Test-Path "build") { Remove-Item -Recurse -Force "build" }
New-Item -ItemType Directory -Force -Path "build\classes" | Out-Null

$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$argsList = @("--release", "25", "-Xlint:all,-serial,-classfile", "-Werror", "-encoding", "UTF-8", "-cp", $cp, "-d", "build/classes") + $javaFiles
$argFile = Join-Path (Get-Location) "build\javac.args"
[System.IO.File]::WriteAllLines($argFile, ($argsList | ForEach-Object { '"' + ($_ -replace '\\', '/') + '"' }), $utf8NoBom)

& $javacExe "@$argFile"
if ($LASTEXITCODE -ne 0) {
    Write-Error "Compilation failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}

Copy-Item -Recurse -Force "src\main\resources\*" "build\classes\"

$outJar = "ProceduralSpider-1.0.0.jar"
if (Test-Path $outJar) { Remove-Item -Force $outJar }
& $jarExe cf $outJar -C "build\classes" .
if ($LASTEXITCODE -ne 0) {
    Write-Error "JAR packaging failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}

$info = Get-Item $outJar
$hash = (Get-FileHash $outJar -Algorithm SHA256).Hash
Write-Host "BUILD SUCCESS: $outJar ($($info.Length) bytes) SHA256=$hash"
