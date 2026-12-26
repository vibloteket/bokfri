param(
    [Parameter(Mandatory)][string]$Zip,
    [Parameter(Mandatory)][string]$InstalledRoot,
    [Parameter(Mandatory)][string]$AppName,
    [Parameter(Mandatory)][string]$CliName,
    [Parameter(Mandatory)][string]$AppSubdir
)

$ErrorActionPreference = 'Stop'
$zipPath = (Resolve-Path -LiteralPath $Zip).Path
$root = Join-Path $env:RUNNER_TEMP ('bokfri-portable-' + [Guid]::NewGuid())
$selection = Join-Path $root 'installed-selection.config'
$portableCompany = 'Portable test company'

function Invoke-Launcher {
    param([string]$Launcher, [string[]]$Arguments, [string]$ExpectedError, [int]$ExpectedExit = 0)
    $start = [System.Diagnostics.ProcessStartInfo]::new($Launcher)
    $start.WorkingDirectory = $root
    $start.UseShellExecute = $false
    $start.RedirectStandardOutput = $true
    $start.RedirectStandardError = $true
    foreach ($arg in $Arguments) { $start.ArgumentList.Add($arg) }
    $process = [System.Diagnostics.Process]::Start($start)
    try {
        $out = $process.StandardOutput.ReadToEndAsync()
        $err = $process.StandardError.ReadToEndAsync()
        if (-not $process.WaitForExit(90000)) {
            $process.Kill($true)
            throw "Timed out: $Launcher $Arguments"
        }
        $stdout = $out.GetAwaiter().GetResult()
        $stderr = $err.GetAwaiter().GetResult()
        if ($ExpectedError) {
            if ($process.ExitCode -eq 0 -or $stderr -notmatch [regex]::Escape($ExpectedError)) {
                throw "Expected $ExpectedError from $Launcher, got $stdout $stderr"
            }
        }
        elseif ($process.ExitCode -ne $ExpectedExit) {
            throw "$Launcher $Arguments failed ($($process.ExitCode)): $stdout $stderr"
        }
        return $stdout
    }
    finally { $process.Dispose() }
}

function Invoke-Cli {
    param([string]$Launcher, [string[]]$Arguments, [int]$ExpectedExit = 0)
    Invoke-Launcher $Launcher (@('--format', 'json') + $Arguments) -ExpectedExit $ExpectedExit | ConvertFrom-Json
}

function Expand-Portable {
    param([string]$Name)
    $destination = Join-Path $root $Name
    Expand-Archive -LiteralPath $zipPath -DestinationPath $destination
    Join-Path $destination 'Bokfri Portable'
}

function Assert-Portable {
    param([string]$Folder, [int]$CompanyId = 0)
    $cli = Join-Path $Folder "$CliName.exe"
    $state = Invoke-Cli $cli @('status') 1
    if ($state.paths.dataDir -ne (Join-Path $Folder 'data') -or
        $state.paths.selectionConfig -ne (Join-Path (Join-Path $Folder 'data') 'database.config')) {
        throw "Portable defaults were not resolved relative to $Folder"
    }
    $companies = Invoke-Cli $cli @('company', 'list')
    if ($portableCompany -notin $companies.companies.name) { throw 'Portable company not found' }
    if ($CompanyId -and $companies.selection.companyId -ne $CompanyId) { throw 'Company selection did not move' }
    $report = Invoke-Launcher (Join-Path $Folder "$AppName.exe") @('--gui-smoke-test', $portableCompany)
    if ($report -notmatch 'packaged GUI smoke test passed') { throw "GUI check did not run: $report" }
}

New-Item -ItemType Directory -Path $root | Out-Null
try {
    $installedCli = Join-Path $InstalledRoot "$CliName.exe"
    $installedData = Join-Path $env:LOCALAPPDATA $AppSubdir
    $default = Invoke-Cli $installedCli @('--config', $selection, 'status') 1
    if ($default.paths.dataDir -ne $installedData) { throw 'MSI data directory changed' }

    $unpacked = Expand-Portable 'Fresh extraction'
    $cli = Join-Path $unpacked "$CliName.exe"
    $data = Join-Path $unpacked 'data'
    if (Test-Path -LiteralPath $data) { throw 'The distributable ZIP contains a data folder' }
    $state = Invoke-Cli $cli @('status') 1
    if ($state.database.exists -or $state.paths.dataDir -ne $data) { throw 'Unexpected fresh database' }
    $null = Invoke-Launcher $cli @('--format', 'json', 'company', 'list') 'PORTABLE_DATABASE_MISSING'
    if (Test-Path -LiteralPath $data) { throw 'A read of the fresh ZIP created files' }
    Set-Content -LiteralPath $data -Value 'not a directory'
    $null = Invoke-Launcher $cli @('--format', 'json', 'company', 'list') 'PORTABLE_DATA_UNAVAILABLE'
    Remove-Item -LiteralPath $data

    # Seed a test company with the installed package, in an isolated source directory.
    $source = Join-Path $root 'Source data'
    $fixture = Join-Path $root 'company.json'
    Set-Content -LiteralPath $fixture -Value '{"name":"Portable test company"}'
    $company = Invoke-Cli $installedCli @('--config', $selection, '--data-dir', $source, 'company', 'create', '--file', $fixture)
    $backup = Join-Path $root 'backup.zip'
    $null = Invoke-Cli $installedCli @('--config', $selection, '--data-dir', $source, 'backup', 'create', '--output', $backup)
    $null = Invoke-Cli $cli @('backup', 'restore', '--file', $backup, '--target-data-dir', $data, '--commit')
    $null = Invoke-Launcher $cli @('--format', 'json', 'backup', 'restore', '--file', $backup,
        '--target-data-dir', $data, '--commit') 'BACKUP_RESTORE_TARGET_EXISTS'
    $null = Invoke-Cli $cli @('company', 'use', [string]$company.id)
    Assert-Portable $unpacked $company.id

    $moved = Join-Path $root 'Flyttad bokföring ÅÄÖ'
    Move-Item -LiteralPath $unpacked -Destination $moved
    Assert-Portable $moved $company.id

    $upgrade = Expand-Portable 'New version'
    Copy-Item -LiteralPath (Join-Path $moved 'data') -Destination (Join-Path $upgrade 'data') -Recurse
    Assert-Portable $upgrade $company.id
    if (-not (Test-Path -LiteralPath (Join-Path $moved 'data/db/JFSDB.properties'))) { throw 'Upgrade removed original data' }

    $after = Invoke-Cli $installedCli @('--config', $selection, 'status') 1
    if ($after.paths.dataDir -ne $installedData -or $after.database.exists -ne $default.database.exists) {
        throw 'Portable touched the installed database'
    }
    Write-Host 'Windows Portable ZIP, GUI/CLI, backup transfer, relocation and update verified.'
}
finally { Remove-Item -LiteralPath $root -Recurse -Force }
