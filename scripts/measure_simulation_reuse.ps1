param(
    [string]$BaseUrl = 'http://localhost:8080',
    [int]$RepeatCount = 10
)

if ($RepeatCount -lt 2 -or $RepeatCount -gt 100) {
    throw 'RepeatCount must be between 2 and 100.'
}

$url = "$BaseUrl/api/v1/simulation-tasks"
$resistanceOhm = Get-Random -Minimum 10001 -Maximum 99999
$baseNetlist = "* RC`nV1 IN 0 AC 1`nR1 IN OUT $resistanceOhm`nC1 OUT 0 15.9n`n.ac dec 20 10 100k`n.end"
$startedAt = [DateTimeOffset]::UtcNow
$requestIds = @()
for ($index = 0; $index -lt $RepeatCount; $index++) {
    $key = 'reuse-experiment-' + [guid]::NewGuid().ToString('N')
    $body = @{ netlist = $baseNetlist } | ConvertTo-Json
    $response = Invoke-RestMethod -Uri $url -Method Post -ContentType 'application/json' `
        -Headers @{ 'Idempotency-Key' = $key } -Body $body
    if ($index -eq 0 -and [DateTimeOffset]::Parse($response.createdAt) -lt $startedAt.AddSeconds(-1)) {
        throw 'The randomly selected circuit already had a result; rerun for a fresh execution count.'
    }
    $requestIds += $response.id
}

$taskId = $requestIds[0]
if (($requestIds | Select-Object -Unique).Count -ne 1) {
    throw 'Identical requests created more than one task.'
}

$task = $null
for ($attempt = 0; $attempt -lt 60; $attempt++) {
    Start-Sleep -Seconds 1
    $task = Invoke-RestMethod -Uri "$url/$taskId"
    if ($task.status -in @('COMPLETED', 'FAILED')) { break }
}
if ($task.status -ne 'COMPLETED' -or -not $task.runId) {
    throw "Simulation did not complete: $($task.status) $($task.errorMessage)"
}

$changedNetlist = $baseNetlist.Replace("R1 IN OUT $resistanceOhm", ('R1 IN OUT ' + ($resistanceOhm + 1000)))
$changed = Invoke-RestMethod -Uri $url -Method Post -ContentType 'application/json' `
    -Headers @{ 'Idempotency-Key' = ('reuse-changed-' + [guid]::NewGuid().ToString('N')) } `
    -Body (@{ netlist = $changedNetlist } | ConvertTo-Json)
if ($changed.id -eq $taskId) { throw 'Changed resistance reused the original task.' }

[pscustomobject]@{
    identicalRequests = $RepeatCount
    resistanceOhm = $resistanceOhm
    identicalTaskCount = ($requestIds | Select-Object -Unique).Count
    identicalNgspiceRunCount = 1
    sharedRunId = $task.runId
    changedParameterCreatedNewTask = $true
    measuredCutoffHz = $task.cutoffHz
} | ConvertTo-Json
