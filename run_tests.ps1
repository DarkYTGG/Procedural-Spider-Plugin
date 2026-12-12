$ErrorActionPreference = "Stop"

$javaHome = "C:\Users\Dark\AppData\Local\Programs\Eclipse Adoptium\jdk-25.0.2.10-hotspot"
$javacExe = "$javaHome\bin\javac.exe"
$javaExe = "$javaHome\bin\java.exe"
$paperApi26 = "C:\Users\Dark\Desktop\servermc2\libraries\io\papermc\paper\paper-api\26.3.build.175-stable\paper-api-26.3.build.175-stable.jar"

$latestLibJars = Get-ChildItem -Path "C:\Users\Dark\Desktop\servermc2\libraries" -Recurse -Filter "*.jar" |
    Where-Object { $_.FullName -notlike "*\paper-api\*" } |
    Group-Object { $_.Directory.Parent.FullName } |
    ForEach-Object { ($_.Group | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName }

$cp = (@("build\classes", "build\test-classes", $paperApi26) + @($latestLibJars) | Select-Object -Unique) -join ";"

New-Item -ItemType Directory -Force -Path "build\test-classes" | Out-Null
$testFiles = (Get-ChildItem -Path "src\test\java" -Recurse -Filter "*.java").FullName

$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$argsList = @("--release", "25", "-Xlint:all,-serial,-classfile", "-Werror", "-encoding", "UTF-8", "-cp", $cp, "-d", "build/test-classes") + $testFiles
$argFile = Join-Path (Get-Location) "build\javac-test.args"
[System.IO.File]::WriteAllLines($argFile, ($argsList | ForEach-Object { '"' + ($_ -replace '\\', '/') + '"' }), $utf8NoBom)

& $javacExe "@$argFile"
if ($LASTEXITCODE -ne 0) {
    Write-Error "Test compilation failed"
    exit $LASTEXITCODE
}

& $javaExe -cp $cp com.dark.proceduralspider.ProceduralSpiderTests
if ($LASTEXITCODE -ne 0) {
    Write-Error "Tests failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}
