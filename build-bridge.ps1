$ErrorActionPreference = 'Stop'
Push-Location "$PSScriptRoot/bridge"
try {
    $env:GOOS = 'android'
    $env:GOARCH = 'arm64'
    $env:CGO_ENABLED = '0'
    go build -p 4 -trimpath -ldflags "-s -w" -o ../src/main/jniLibs/arm64-v8a/libstarsync.so .
    if ($LASTEXITCODE) { throw 'Bridge build failed' }
} finally {
    Pop-Location
}
