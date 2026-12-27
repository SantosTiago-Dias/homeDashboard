# Reports this Windows computer's status, open TCP ports, network use and logged errors to the dashboard.
# It only reads information, needs no administrator rights and sends everything to localhost.
$ErrorActionPreference = 'Stop'
$IntervalSeconds = 10

$settings = @{}
foreach ($line in Get-Content (Join-Path $PSScriptRoot '..\.env')) {
    if ($line -match '^\s*([A-Z_]+)=(.*)$') { $settings[$Matches[1]] = $Matches[2].Trim() }
}
if (-not $settings.AGENT_TOKEN) { throw 'Set AGENT_TOKEN in .env first.' }
$port = if ($settings.PORT) { $settings.PORT } else { '8080' }
if ($env:AGENT_PORT) { $port = $env:AGENT_PORT }
$url = "http://localhost:$port/api/agent/report"

# Only one agent at a time.
$mutex = New-Object System.Threading.Mutex($false, "Local\HomeDashboardAgent$port")
try { $hasMutex = $mutex.WaitOne(0) } catch [System.Threading.AbandonedMutexException] { $hasMutex = $true }
if (-not $hasMutex) { Write-Output 'The agent is already running.'; exit }

$windowsPrograms = 'System', 'Idle', 'svchost', 'services', 'lsass', 'wininit', 'spoolsv', 'winlogon', 'csrss', 'smss', 'dasHost'

function Test-Loopback([string]$address) { $address -like '127.*' -or $address -eq '::1' -or $address -like '::ffff:127.*' }

function Test-Private([string]$address) {
    $address = $address -replace '^::ffff:', ''
    (Test-Loopback $address) -or $address -match '^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|169\.254\.|fe80:|f[cd])'
}

# Which Docker container has published each port.
function Get-ContainerPorts {
    $ports = @{}
    if (Get-Command docker -ErrorAction SilentlyContinue) {
        # Docker writes to the error stream when it is not running; that is not a problem here.
        $ErrorActionPreference = 'SilentlyContinue'
        foreach ($line in docker ps --format '{{.Names}}|{{.Ports}}' 2>$null) {
            $name, $published = $line -split '\|', 2
            foreach ($match in [regex]::Matches($published, ':(\d+)(?:-(\d+))?->')) {
                $first = [int]$match.Groups[1].Value
                $last = if ($match.Groups[2].Success) { [int]$match.Groups[2].Value } else { $first }
                foreach ($number in $first..$last) { $ports[$number] = $name }
            }
        }
    }
    $ports
}

function Get-Programs {
    $names = @{}
    foreach ($process in Get-Process) { $names[[int]$process.Id] = $process.ProcessName }
    $containers = Get-ContainerPorts
    $programs = @{}
    $connections = @(Get-NetTCPConnection -State Listen, Established -ErrorAction SilentlyContinue)
    $listening = @{}

    foreach ($c in $connections | Where-Object State -eq 'Listen') {
        $name = $names[[int]$c.OwningProcess]
        if (-not $name) { continue }
        if (-not $programs[$name]) { $programs[$name] = @{ ports = @{}; internet = 0 } }
        $number = [int]$c.LocalPort
        if (-not $programs[$name].ports[$number]) {
            $programs[$name].ports[$number] = @{ port = $number; container = $containers[$number]; openToNetwork = $false; clients = @{} }
        }
        $entry = $programs[$name].ports[$number]
        if (-not (Test-Loopback $c.LocalAddress)) { $entry.openToNetwork = $true }
        $listening["$($c.OwningProcess):$number"] = $entry
    }
    foreach ($c in $connections | Where-Object State -eq 'Established') {
        $entry = $listening["$($c.OwningProcess):$([int]$c.LocalPort)"]
        if ($entry) {
            $client = if (Test-Loopback $c.RemoteAddress) { 'This computer' } else { $c.RemoteAddress -replace '^::ffff:', '' }
            $entry.clients[$client] = $true
        }
        elseif (-not (Test-Private $c.RemoteAddress)) {
            $name = $names[[int]$c.OwningProcess]
            if (-not $name) { continue }
            if (-not $programs[$name]) { $programs[$name] = @{ ports = @{}; internet = 0 } }
            $programs[$name].internet++
        }
    }

    foreach ($name in $programs.Keys) {
        @{
            name                = $name
            system              = $windowsPrograms -contains $name
            internetConnections = $programs[$name].internet
            ports               = @($programs[$name].ports.Values | Sort-Object { $_.port } | ForEach-Object {
                    @{ port = $_.port; container = $_.container; openToNetwork = $_.openToNetwork
                        clients = @($_.clients.Keys | Sort-Object | Select-Object -First 20) }
                })
        }
    }
}

$previous = $null
# The connection Windows prefers for reaching the internet.
function Get-MainInternet {
    $route = Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue |
        Sort-Object { $_.RouteMetric + $_.InterfaceMetric } | Select-Object -First 1
    if (-not $route) { return $null }
    $adapter = Get-NetAdapter -InterfaceIndex $route.ifIndex -ErrorAction SilentlyContinue
    $address = Get-NetIPAddress -InterfaceIndex $route.ifIndex -AddressFamily IPv4 -ErrorAction SilentlyContinue | Select-Object -First 1
    $result = @{ adapter = $route.InterfaceAlias; address = $address.IPAddress; gateway = $route.NextHop
        receiveBytesPerSecond = $null; sendBytesPerSecond = $null }
    $statistics = if ($adapter) { $adapter | Get-NetAdapterStatistics -ErrorAction SilentlyContinue }
    if ($statistics) {
        $now = @{ time = [DateTime]::UtcNow; index = $route.ifIndex; received = $statistics.ReceivedBytes; sent = $statistics.SentBytes }
        $before = $script:previous
        if ($before -and $before.index -eq $now.index -and $now.received -ge $before.received -and $now.sent -ge $before.sent) {
            $seconds = ($now.time - $before.time).TotalSeconds
            $result.receiveBytesPerSecond = [long](($now.received - $before.received) / $seconds)
            $result.sendBytesPerSecond = [long](($now.sent - $before.sent) / $seconds)
        }
        $script:previous = $now
    }
    $result
}

# Critical events and errors that Windows has logged since the given time.
function Get-WindowsErrors([DateTime]$since) {
    $filter = @{ LogName = 'System', 'Application'; Level = 1, 2; StartTime = $since }
    # "No events found" is reported as an error, but is good news.
    foreach ($entry in Get-WinEvent -FilterHashtable $filter -MaxEvents 200 -ErrorAction SilentlyContinue) {
        $message = "$($entry.Message)".Trim()
        # Some programs log only raw values without a text.
        if (-not $message) { $message = (@($entry.Properties | ForEach-Object { "$($_.Value)" }) -join ' ').Trim() }
        if (-not $message) { $message = "Event $($entry.Id)" }
        if ($message.Length -gt 6000) { $message = $message.Substring(0, 6000) }
        @{ log = "$($entry.LogName)"; id = [long]$entry.RecordId; program = "$($entry.ProviderName)" -replace '^Microsoft-Windows-', ''
            message = $message; time = $entry.TimeCreated.ToUniversalTime().ToString('o') }
    }
}

function Get-Report([DateTime]$errorsSince) {
    $os = Get-CimInstance Win32_OperatingSystem
    $cpu = Get-CimInstance Win32_PerfFormattedData_PerfOS_Processor -Filter "Name='_Total'"
    $disk = Get-CimInstance Win32_LogicalDisk -Filter "DeviceID='$env:SystemDrive'"
    @{
        server   = @{
            computer         = $env:COMPUTERNAME
            cpuPercent       = [double]$cpu.PercentProcessorTime
            cpuThreads       = [Environment]::ProcessorCount
            memoryUsedBytes  = [long]($os.TotalVisibleMemorySize - $os.FreePhysicalMemory) * 1024
            memoryTotalBytes = [long]$os.TotalVisibleMemorySize * 1024
            diskUsedBytes    = [long]($disk.Size - $disk.FreeSpace)
            diskTotalBytes   = [long]$disk.Size
            uptimeSeconds    = [long]((Get-Date) - $os.LastBootUpTime).TotalSeconds
        }
        internet = Get-MainInternet
        programs = @(Get-Programs)
        errors   = @(Get-WindowsErrors $errorsSince)
    }
}

Write-Output "Reporting to $url every $IntervalSeconds seconds. Close this window to stop."
# Starts with the last 24 hours. The dashboard ignores errors it already has.
$errorsSince = (Get-Date).AddDays(-1)
while ($true) {
    try {
        $started = Get-Date
        $body = [Text.Encoding]::UTF8.GetBytes((Get-Report $errorsSince | ConvertTo-Json -Depth 6 -Compress))
        Invoke-RestMethod -Uri $url -Method Post -Body $body -ContentType 'application/json' `
            -Headers @{ 'X-Agent-Token' = $settings.AGENT_TOKEN } -TimeoutSec 10 | Out-Null
        # Only move on once the errors have arrived. The overlap covers events that Windows writes late.
        $errorsSince = $started.AddMinutes(-1)
    }
    catch {
        # The dashboard may be stopped or restarting; try again next time.
        Write-Output "$(Get-Date -Format 'HH:mm:ss') $($_.Exception.Message)"
    }
    Start-Sleep -Seconds $IntervalSeconds
}
