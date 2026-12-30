param([string]$BaseUrl = 'http://localhost:8080')

$randomStart = Get-Random -Minimum 8500 -Maximum 9500
$values = @($randomStart, ($randomStart + 500), ($randomStart + 1000), ($randomStart + 1500))
$netlist = "* RC`nV1 IN 0 AC 1`nR1 IN OUT 10k`nC1 OUT 0 15.9n`n.ac dec 20 10 100k`n.end"
$body = @{
    netlist = $netlist
    resistorName = 'R1'
    resistanceValuesOhm = $values
    targetCutoffHz = 1000
    maxConcurrent = 2
} | ConvertTo-Json

$url = "$BaseUrl/api/v1/experiments"
$startedAt = Get-Date
$batch = Invoke-RestMethod -Uri $url -Method Post -ContentType 'application/json' -Body $body
$peakObservedActive = 0
$statusReads = 0
for ($attempt = 0; $attempt -lt 120; $attempt++) {
    Start-Sleep -Milliseconds 250
    $batch = Invoke-RestMethod -Uri "$url/$($batch.id)"
    $statusReads++
    $peakObservedActive = [Math]::Max($peakObservedActive, $batch.active)
    if ($batch.status -eq 'COMPLETED') { break }
}
if ($batch.status -ne 'COMPLETED' -or $batch.completed -ne $values.Count) {
    throw "Batch did not fully complete: $($batch.status), completed=$($batch.completed), failed=$($batch.failed)"
}
if ($peakObservedActive -gt 2) { throw 'Observed active tasks exceeded the batch concurrency limit.' }

[pscustomobject]@{
    batchId = $batch.id
    combinations = $values.Count
    completed = $batch.completed
    failed = $batch.failed
    batchCreateCalls = 1
    separateCreateCallsForSameCombinations = $values.Count
    observedPeakActive = $peakObservedActive
    statusReads = $statusReads
    elapsedSeconds = [Math]::Round(((Get-Date) - $startedAt).TotalSeconds, 2)
    bestResistanceOhm = $batch.best.resistanceOhm
    bestCutoffHz = $batch.best.cutoffHz
    bestErrorPercent = $batch.best.errorPercent
} | ConvertTo-Json
