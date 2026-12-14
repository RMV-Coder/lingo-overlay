param([string]$Apk = "$PSScriptRoot/../app/build/outputs/apk/debug/app-debug.apk")
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $Apk).Path)
try {
    $model = $archive.GetEntry('assets/ggml-base-q5_1.bin')
    if (!$model -or $model.Length -ne 59707625 -or $model.CompressedLength -ne $model.Length) {
        throw 'Missing, compressed or truncated Base Q5 model'
    }
    $stream = $model.Open()
    try {
        $digest = (Get-FileHash -Algorithm SHA256 -InputStream $stream).Hash
        if ($digest -ne '422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898') {
            throw 'Model checksum mismatch'
        }
    } finally { $stream.Dispose() }
    $library = $archive.GetEntry('lib/arm64-v8a/liblingo.so')
    if (!$library -or $library.Length -eq 0) { throw 'Missing ARM64 decoder' }
    [PSCustomObject]@{
        ApkBytes = (Get-Item $Apk).Length
        ModelBytes = $model.Length
        NativeBytes = $library.Length
        SHA256 = (Get-FileHash $Apk).Hash
    } | Format-List
} finally { $archive.Dispose() }
