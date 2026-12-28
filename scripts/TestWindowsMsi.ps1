param(
    [Parameter(Mandatory = $true)]
    [string]$Msi,

    [Parameter(Mandatory = $true)]
    [string]$PreviousMsi,

    [Parameter(Mandatory = $true)]
    [string]$CliName,

    [Parameter(Mandatory = $true)]
    [string]$CliCommand,

    [Parameter(Mandatory = $true)]
    [string]$AppName,

    [Parameter(Mandatory = $true)]
    [string]$AppSubdir,

    [string]$PortableZip
)

$ErrorActionPreference = 'Stop'
$msiPath = (Resolve-Path -LiteralPath $Msi).Path
$previousPath = (Resolve-Path -LiteralPath $PreviousMsi).Path
$testRoot = Join-Path $env:RUNNER_TEMP ("bokfri-msi-" + [Guid]::NewGuid().ToString('N'))
$defaultRoot = Join-Path $env:ProgramFiles $AppName
$customRoot = Join-Path $testRoot 'Custom Program Folder'
$userData = Join-Path $env:LOCALAPPDATA $AppSubdir
$userMarker = Join-Path $userData ('msi-user-data-' + [Guid]::NewGuid().ToString('N') + '.txt')
$customMarker = Join-Path $customRoot 'not-owned-by-msi.txt'
$pathBeforeInstall = [Environment]::GetEnvironmentVariable('Path', 'Machine')
$processPath = $env:Path
$desktop = [Environment]::GetFolderPath('CommonDesktopDirectory')
$programs = [Environment]::GetFolderPath('CommonPrograms')
$shortcutShell = New-Object -ComObject WScript.Shell

function Invoke-Msi {
    param(
        [string]$Operation,
        [ValidateSet('/i', '/x')][string]$Action,
        [string]$Package,
        [string]$InstallDir
    )

    $log = Join-Path $testRoot "$Operation.log"
    Write-Host "MSI: starting $Operation (log: $log)"
    $startInfo = [System.Diagnostics.ProcessStartInfo]::new('msiexec.exe')
    $startInfo.UseShellExecute = $false
    # MSI property syntax quotes the value, not the entire NAME=value argument.
    $startInfo.Arguments = "$Action `"$Package`" /qn /norestart /l*v! `"$log`""
    if ($InstallDir) {
        $startInfo.Arguments += " INSTALLDIR=`"$InstallDir`""
    }
    $process = [System.Diagnostics.Process]::Start($startInfo)
    try {
        if (-not $process.WaitForExit(180000)) {
            # This is the client started by the test, not the Windows Installer service.
            if (-not $process.HasExited) { $process.Kill() }
            throw "$Operation timed out waiting for msiexec (log: $log)"
        }
        if ($process.ExitCode -notin @(0, 3010)) {
            throw "$Operation failed with msiexec exit code $($process.ExitCode) (log: $log)"
        }
        Write-Host "MSI: $Operation exited with code $($process.ExitCode)"
    }
    finally { $process.Dispose() }
}

function Get-MsiValue {
    param([string]$Package, [string]$Sql)

    $installer = New-Object -ComObject WindowsInstaller.Installer
    $database = $installer.GetType().InvokeMember('OpenDatabase', 'InvokeMethod', $null, $installer, @($Package, 0))
    $view = $database.GetType().InvokeMember('OpenView', 'InvokeMethod', $null, $database, @($Sql))
    try {
        [void]$view.GetType().InvokeMember('Execute', 'InvokeMethod', $null, $view, $null)
        $record = $view.GetType().InvokeMember('Fetch', 'InvokeMethod', $null, $view, $null)
        if ($null -ne $record) {
            return $record.GetType().InvokeMember('StringData', 'GetProperty', $null, $record, @(1))
        }
    }
    finally {
        [void]$view.GetType().InvokeMember('Close', 'InvokeMethod', $null, $view, $null)
        [void][Runtime.InteropServices.Marshal]::ReleaseComObject($view)
        [void][Runtime.InteropServices.Marshal]::ReleaseComObject($database)
        [void][Runtime.InteropServices.Marshal]::ReleaseComObject($installer)
    }
}

function Assert-DirectoryChooser {
    $dialog = Get-MsiValue $msiPath 'SELECT `Dialog` FROM `Dialog` WHERE `Dialog` = ''InstallDirDlg'''
    $navigation = Get-MsiValue $msiPath 'SELECT `Argument` FROM `ControlEvent` WHERE `Dialog_` = ''WelcomeDlg'' AND `Event` = ''NewDialog'' AND `Argument` = ''InstallDirDlg'''
    $property = Get-MsiValue $msiPath 'SELECT `Value` FROM `Property` WHERE `Property` = ''WIXUI_INSTALLDIR'''
    if ($dialog -ne 'InstallDirDlg' -or $navigation -ne $dialog -or $property -ne 'INSTALLDIR') {
        throw 'The interactive MSI must route from Welcome to a dialog for changing INSTALLDIR'
    }
}

function Get-StartMenuShortcut {
    Get-ChildItem -LiteralPath $programs -Filter "$AppName.lnk" -File -Recurse
}

function Assert-Installed {
    param([string]$InstallRoot)

    $gui = Join-Path $InstallRoot "$AppName.exe"
    $cli = Join-Path $InstallRoot "$CliName.exe"
    $bin = Join-Path $InstallRoot 'bin'
    $command = Join-Path $bin "$CliCommand.cmd"
    foreach ($file in @($gui, $cli, $command)) {
        if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
            throw "Installed file was not found: $file"
        }
    }

    $startMenu = @(Get-StartMenuShortcut)
    if ($startMenu.Count -ne 1) {
        throw "Expected one Start menu shortcut for $AppName, found $($startMenu.Count)"
    }
    foreach ($link in @($startMenu[0].FullName, (Join-Path $desktop "$AppName.lnk"))) {
        if (-not (Test-Path -LiteralPath $link -PathType Leaf) -or
            $shortcutShell.CreateShortcut($link).TargetPath -ne $gui) {
            throw "Shortcut $link does not target $gui"
        }
    }

    $machinePath = [Environment]::GetEnvironmentVariable('Path', 'Machine')
    $pathEntries = @($machinePath -split ';' | Where-Object { $_.TrimEnd('\') -eq $bin })
    if ($pathEntries.Count -ne 1) {
        throw "Expected $bin exactly once in the machine PATH"
    }
    # The current CI process does not receive the installer environment broadcast.
    $env:Path = "$machinePath;$([Environment]::GetEnvironmentVariable('Path', 'User'))"
    $resolved = Get-Command $CliCommand -CommandType Application -ErrorAction Stop
    if ($resolved.Source -ne $command) {
        throw "$CliCommand resolved to $($resolved.Source), expected $command"
    }
    Write-Host "MSI: checking installed command $($resolved.Source)"
    $versionOutput = & $resolved.Source --format json version 2>&1
    if ($LASTEXITCODE -ne 0 -or ($versionOutput | Out-String | ConvertFrom-Json).title -ne 'Bokfri') {
        throw "Installed CLI version command failed: $versionOutput"
    }
}

function Assert-Uninstalled {
    param([string]$InstallRoot)

    foreach ($file in @("$AppName.exe", "$CliName.exe", "bin\$CliCommand.cmd")) {
        if (Test-Path -LiteralPath (Join-Path $InstallRoot $file)) {
            throw "MSI uninstall left $file under $InstallRoot"
        }
    }
    if ((Get-StartMenuShortcut) -or (Test-Path -LiteralPath (Join-Path $desktop "$AppName.lnk"))) {
        throw 'MSI uninstall left a shortcut behind'
    }
    if ([Environment]::GetEnvironmentVariable('Path', 'Machine') -ne $pathBeforeInstall) {
        throw 'MSI uninstall did not restore the machine PATH exactly'
    }
    if (-not (Test-Path -LiteralPath $userMarker -PathType Leaf)) {
        throw "MSI uninstall removed Bokfri user data: $userMarker"
    }
}

New-Item -ItemType Directory -Force -Path $testRoot, $customRoot, $userData | Out-Null
Set-Content -LiteralPath $userMarker -Value 'Bokfri user data must survive MSI uninstall.'
Set-Content -LiteralPath $customMarker -Value 'Unrelated files must survive upgrade and uninstall.'
$installedMsi = $null
$passed = $false
try {
    Write-Host 'MSI: checking the directory chooser'
    Assert-DirectoryChooser

    Invoke-Msi default-install /i $msiPath
    $installedMsi = $msiPath
    Assert-Installed $defaultRoot
    if ($PortableZip) {
        Write-Host 'MSI: checking the Portable ZIP against the installed package'
        & "$PSScriptRoot/TestWindowsPortable.ps1" -Zip $PortableZip -InstalledRoot $defaultRoot `
            -AppName $AppName -CliName $CliName -AppSubdir $AppSubdir
    }
    Invoke-Msi default-uninstall /x $msiPath
    $installedMsi = $null
    Assert-Uninstalled $defaultRoot

    Invoke-Msi custom-install /i $previousPath -InstallDir $customRoot
    $installedMsi = $previousPath
    Assert-Installed $customRoot
    # Do not supply INSTALLDIR again: the upgrade must find the installed location.
    Invoke-Msi custom-upgrade /i $msiPath
    $installedMsi = $msiPath
    Assert-Installed $customRoot
    if (Test-Path -LiteralPath (Join-Path $defaultRoot "$AppName.exe")) {
        throw 'Upgrade also installed Bokfri in the default folder'
    }
    $oldCode = Get-MsiValue $previousPath 'SELECT `Value` FROM `Property` WHERE `Property` = ''ProductCode'''
    $registered = Get-ItemProperty -LiteralPath "HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall\$oldCode" -ErrorAction SilentlyContinue
    if ($null -ne $registered) {
        throw "Upgrade did not remove the previous product ($oldCode)"
    }
    Invoke-Msi custom-uninstall /x $msiPath
    $installedMsi = $null
    Assert-Uninstalled $customRoot
    if (-not (Test-Path -LiteralPath $customMarker -PathType Leaf)) {
        throw 'Upgrade or uninstall removed an unrelated file in the custom folder'
    }
    $passed = $true
}
finally {
    if ($null -ne $installedMsi) {
        try {
            Invoke-Msi cleanup-uninstall /x $installedMsi
        }
        catch {
            Write-Warning $_
        }
    }
    $env:Path = $processPath
    Remove-Item -LiteralPath $userMarker -Force -ErrorAction SilentlyContinue
    if ($passed) {
        Remove-Item -LiteralPath $testRoot -Recurse -Force
    }
    else {
        Get-ChildItem -LiteralPath $testRoot -Filter '*.log' | ForEach-Object {
            Write-Host "--- $($_.Name) (tail) ---"
            Get-Content -LiteralPath $_.FullName -Tail 100
        }
    }
}

Write-Host "Bokfri MSI dialog, default install and custom install/upgrade/uninstall tests passed."
