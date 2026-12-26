param(
    [Parameter(Mandatory)][string]$AppImage,
    [Parameter(Mandatory)][string]$OutputZip
)

$ErrorActionPreference = 'Stop'
$source = (Resolve-Path -LiteralPath $AppImage).Path
$output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputZip)
$staging = Join-Path ([System.IO.Path]::GetTempPath()) ('bokfri-portable-' + [Guid]::NewGuid())
$portable = Join-Path $staging 'Bokfri Portable'
New-Item -ItemType Directory -Path $staging | Out-Null
try {
    Copy-Item -LiteralPath $source -Destination $portable -Recurse
    $configs = @(Get-ChildItem -LiteralPath (Join-Path $portable 'app') -Filter '*.cfg' -File)
    if ($configs.Count -ne 2) { throw 'Expected GUI and CLI jpackage configurations' }
    foreach ($config in $configs) {
        $text = [System.IO.File]::ReadAllText($config.FullName)
        $sections = [regex]::Matches($text, '(?m)^\[JavaOptions\]\r?$')
        if ($sections.Count -ne 1 -or $text.Contains('-Dbokfri.portable=')) {
            throw "Unexpected launcher configuration: $($config.FullName)"
        }
        $text = $text -replace '(?m)^\[JavaOptions\](\r?\n)', "[JavaOptions]`$1java-options=-Dbokfri.portable=true`$1"
        [System.IO.File]::WriteAllText($config.FullName, $text)
    }
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot '../docs/windows-portable.md') `
        -Destination (Join-Path $portable 'LAS-MIG.md')
    if (Test-Path -LiteralPath $output) { throw "ZIP already exists: $output" }
    [System.IO.Compression.ZipFile]::CreateFromDirectory($portable, $output, 'Optimal', $true)
}
finally {
    Remove-Item -LiteralPath $staging -Recurse -Force
}
