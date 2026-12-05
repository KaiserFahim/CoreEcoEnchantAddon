param([switch]$SkipTests)
$ErrorActionPreference = 'Stop'
$taskRoot = $PSScriptRoot
if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Install JDK 25 and set JAVA_HOME before building.' }
$taskMaven = Get-Command mvn -ErrorAction SilentlyContinue
if ($taskMaven) { $taskMavenPath = $taskMaven.Source }
else {
    $taskTools = Join-Path $taskRoot '.build'
    $taskMavenPath = Join-Path $taskTools 'apache-maven-3.9.11/bin/mvn.cmd'
    if (-not (Test-Path -LiteralPath $taskMavenPath)) {
        New-Item -ItemType Directory -Path $taskTools -Force | Out-Null
        $taskArchive = Join-Path $taskTools 'maven.zip'
        $taskUrl = 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip'
        Invoke-WebRequest -Uri $taskUrl -OutFile $taskArchive
        $taskExpectedHash = ((Invoke-WebRequest -Uri ($taskUrl + '.sha512')).Content.Trim() -split '\s+')[0]
        $taskActualHash = (Get-FileHash -LiteralPath $taskArchive -Algorithm SHA512).Hash
        if ($taskActualHash -ine $taskExpectedHash) { throw 'Maven distribution SHA-512 verification failed.' }
        Expand-Archive -LiteralPath $taskArchive -DestinationPath $taskTools -Force
    }
}
$taskArguments = @('-f', (Join-Path $taskRoot 'pom.xml'), ('-Dmaven.repo.local=' + (Join-Path $taskRoot '.build/m2')), 'clean', 'verify')
if ($SkipTests) { $taskArguments += '-DskipTests' }
& $taskMavenPath @taskArguments
if ($LASTEXITCODE -ne 0) { throw 'Build failed. Review Maven output above.' }
Write-Host ('Built: ' + (Join-Path $taskRoot 'target/CoreEcoEnchantAddon-1.2.0.jar'))
