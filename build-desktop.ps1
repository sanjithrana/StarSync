$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force build/desktop-jar | Out-Null
$zxing = Get-ChildItem "$HOME/.gradle/caches/modules-2/files-2.1/com.google.zxing/core/3.5.3" -Recurse -Filter *.jar | Select-Object -First 1
if (!$zxing) {throw "Build Android first to cache ZXing 3.5.3"}
$stdlib=Get-ChildItem "$HOME/.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.1.21" -Recurse -Filter kotlin-stdlib-2.1.21.jar | Select-Object -First 1
$gson=Get-ChildItem "$HOME/.gradle/caches/modules-2/files-2.1/com.google.code.gson/gson/2.13.2" -Recurse -Filter gson-2.13.2.jar | Select-Object -First 1
if (!$stdlib -or !$gson) {throw "Build Android first to cache Kotlin and Gson."}
if (Test-Path .tools/go/bin/go.exe) {
    $env:Path="$pwd/.tools/go/bin;$env:Path"
    $env:GOPATH="$pwd/.tools/gp"
    $env:GOCACHE="$pwd/.tools/cache"
}
Push-Location bridge
try {
    $env:GOOS="windows"
    $env:GOARCH="amd64"
    $env:CGO_ENABLED="0"
    go build -p 4 -trimpath -ldflags "-s -w" -o ../build/desktop-jar/starsync-cloud.exe .
    if ($LASTEXITCODE) {throw "Windows bridge build failed"}
} finally {Pop-Location}
$classes="build/desktop/io/nexora/sync"
New-Item -ItemType Directory -Force $classes | Out-Null
Get-ChildItem build/tmp/kotlin-classes/debug/io/nexora/sync -Filter *.class | Where-Object {$_.Name -match '^(Kit[.]class|Entry|Engine|BlockKeys|CloudStation|DeltaStore|DeltaNode|Rollback)'} | Copy-Item -Destination $classes
Push-Location build/desktop
try {
    jar --extract --file $stdlib.FullName kotlin
    jar --extract --file $gson.FullName com/google/gson
} finally {Pop-Location}
javac -encoding UTF-8 -cp "build/desktop;$($zxing.FullName)" src/main/java/io/nexora/sync/Lan.java desktop/CloudWindow.java -d build/desktop src/main/java/io/nexora/sync/Vault.java src/main/java/io/nexora/sync/TeamClient.java src/main/java/io/nexora/sync/Journal.java desktop/Desktop.java desktop/TeamHost.java desktop/TeamWindow.java desktop/PairStore.java desktop/DesktopLive.java desktop/HostDaemon.java src/main/java/io/nexora/sync/LiveSync.java
if ($LASTEXITCODE) { throw "Compile failed" }
Push-Location build/desktop
try { jar --extract --file $zxing.FullName com/google/zxing } finally { Pop-Location }
jar --create --file build/desktop-jar/StarSync.jar --main-class io.nexora.sync.Desktop -C build/desktop .
if ($LASTEXITCODE) { throw "JAR packaging failed" }
javac -encoding UTF-8 -cp build/desktop -d build/desktop-tests desktop/CloudCheck.java desktop/DesktopCheck.java desktop/TeamCheck.java desktop/LiveCheck.java
if ($LASTEXITCODE) { throw "Desktop test compilation failed" }
java -cp "build/desktop;build/desktop-tests" io.nexora.sync.DesktopCheck
if ($LASTEXITCODE) { throw "Desktop test failed" }
java -cp "build/desktop;build/desktop-tests" io.nexora.sync.TeamCheck
if ($LASTEXITCODE) { throw "Team test failed" }
$dest = "build/windows-" + [guid]::NewGuid().ToString()
jpackage --type app-image --app-version 0.19.0 --jlink-options "--no-man-pages --no-header-files --strip-debug" --input build/desktop-jar --main-jar StarSync.jar --name StarSync --dest $dest --add-modules java.desktop,jdk.httpserver,jdk.crypto.ec,jdk.unsupported
if ($LASTEXITCODE) { throw "Packaging failed" }
if (!(Test-Path "$dest/StarSync/runtime/bin/keytool.exe")) { throw "Missing keytool" }
& "$dest/StarSync/runtime/bin/java.exe" -cp "$dest/StarSync/app/StarSync.jar;build/desktop-tests" io.nexora.sync.TeamCheck
if ($LASTEXITCODE) { throw "Bundled runtime test failed" }
& "$dest/StarSync/runtime/bin/java.exe" -cp "$dest/StarSync/app/StarSync.jar;build/desktop-tests" io.nexora.sync.LiveCheck
if ($LASTEXITCODE) { throw "Live transfer test failed" }
& "$dest/StarSync/runtime/bin/java.exe" -cp "$dest/StarSync/app/StarSync.jar;build/desktop-tests" io.nexora.sync.CloudCheck
if ($LASTEXITCODE) { throw "Desktop cloud checks failed" }
Copy-Item -LiteralPath desktop/Hosting.ps1 -Destination "$dest/StarSync/Hosting.ps1"
Copy-Item desktop/Service.ps1 "$dest/StarSync/Service.ps1"
Compress-Archive -Path "$dest/StarSync" -DestinationPath StarSync-Windows-0.19.0.zip -Force

