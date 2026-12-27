# Build on Windows with JDK 25 on PATH. Dependency hashes pinned from checked build inputs.
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$deps = Join-Path $PSScriptRoot 'build-deps'
New-Item -ItemType Directory -Force -Path $deps | Out-Null
$cpEntries = @()
foreach ($line in Get-Content -LiteralPath 'dependencies.tsv') {
    if ([string]::IsNullOrWhiteSpace($line)) { continue }
    $name, $url, $hash = $line -split "`t"
    $path = Join-Path $deps $name
    if (-not (Test-Path -LiteralPath $path)) {
        Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $path
    }
    if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant() -ne $hash) {
        throw "Dependency checksum mismatch: $name"
    }
    $cpEntries += $path
}
$main = Join-Path $PSScriptRoot 'target/direct-classes'
$test = Join-Path $PSScriptRoot 'target/direct-test-classes'
# Use fresh class directories so deleted source files cannot leave stale classes.
foreach ($dir in @($main,$test)) {
    if (Test-Path -LiteralPath $dir) { Remove-Item -LiteralPath $dir -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
}
$cp = $cpEntries -join ';'
$sources = @(Get-ChildItem -Recurse -File 'src/main/java' -Filter '*.java' | ForEach-Object FullName)
& javac --release 25 -encoding UTF-8 -cp $cp -d $main @sources
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed.' }
$tests = @(Get-ChildItem -Recurse -File 'src/test/java' -Filter '*.java' | ForEach-Object FullName)
& javac --release 25 -encoding UTF-8 -cp "$main;$cp" -d $test @tests
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed.' }
& java -cp "$main;$test;$cp" com.mouseslam.sentinel.SmokeTest
if ($LASTEXITCODE -ne 0) { throw 'Smoke test failed.' }
Copy-Item -Path 'src/main/resources/*' -Destination $main -Force
$out = Join-Path $PSScriptRoot 'target/MouseSlamSentinel-1.0.jar'
& jar --create --file $out -C $main .
if ($LASTEXITCODE -ne 0) { throw 'JAR packaging failed.' }
Get-FileHash -LiteralPath $out -Algorithm SHA256
Write-Host "Built $out"
