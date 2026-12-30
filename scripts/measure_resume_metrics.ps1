param([string]$BaseUrl = 'http://localhost:8089', [int]$Seed = 0)
$ErrorActionPreference = 'Stop'
$api = "$BaseUrl/api/v1"
function PostJson($path, $payload) {
    Invoke-RestMethod -Uri "$api/$path" -Method Post -ContentType 'application/json' -Body ($payload | ConvertTo-Json -Depth 8 -Compress)
}
function Rejected($path, $payload) {
    try { $null = PostJson $path $payload; return $false }
    catch { return [int]$_.Exception.Response.StatusCode -eq 422 }
}
$netlist = "* RC`nV1 IN 0 AC 1`nR1 IN OUT 10k`nC1 OUT 0 15.9n`n.ac dec 20 10 100k`n.end"

# Ten independently labeled comparisons: five same-condition conflicts, five duplicates.
$run = if ($Seed -eq 0) { Get-Random -Minimum 100000 -Maximum 900000 } else { $Seed }
if ($run -lt 100000 -or $run -gt 899999) { throw 'Seed must be between 100000 and 899999.' }
$correct = 0
$conflictCount = 0
for ($i = 0; $i -lt 5; $i++) {
    $r = [double]($run + $i * 100)
    $c = 0.0000000159
    $baseCutoff = [double](900 + $i)
    $baseQuote = "R=$r ohm; C=$c F; cutoff=$baseCutoff Hz"
    $baseSource = PostJson 'wiki/sources' @{title="metric-base-$run-$i";type='TEST';locator='fixture';content=$baseQuote}
    $null = PostJson 'wiki/rc-claims' @{sourceId=$baseSource.id;quote=$baseQuote;resistanceOhm=$r;capacitanceFarad=$c;cutoffHz=$baseCutoff}
    foreach ($expected in @('DUPLICATE','CONFLICT')) {
        $cutoff = if ($expected -eq 'CONFLICT') { $baseCutoff + 100 } else { $baseCutoff }
        $quote = "R=$r ohm; C=$c F; cutoff=$cutoff Hz"
        $source = PostJson 'wiki/sources' @{title="metric-$expected-$run-$i";type='TEST';locator='fixture';content=$quote}
        $claim = PostJson 'wiki/rc-claims' @{sourceId=$source.id;quote=$quote;resistanceOhm=$r;capacitanceFarad=$c;cutoffHz=$cutoff}
        if ($claim.status -eq $expected) { $correct++ }
        if ($claim.status -eq 'CONFLICT') { $conflictCount++ }
    }
}

# The preflight rejects these before any ngspice container is started.
$dangerous = @('.include evil.lib','.lib evil.lib model','.control','.endc','.param X=1','.model M D','.subckt X A B','B1 OUT 0 V=1','R2 OUT 0 {system(cmd)}',(".end`n.include evil.lib"))
$blocked = 0
foreach ($directive in $dangerous) {
    $candidate = if ($directive.StartsWith('.end')) { $netlist.Replace('.end',$directive) } else { $netlist.Replace('.end',"$directive`n.end") }
    if (Rejected 'circuits/simulations/rc-ac' @{netlist=$candidate}) { $blocked++ }
}

# The API caps a batch at 12, so 50 candidates are split into five batches of 10.
$all = @()
$scanStart = Get-Date
for ($batchIndex = 0; $batchIndex -lt 5; $batchIndex++) {
    $values = @(0..9 | ForEach-Object { [double](8501 + ($run % 100) + $batchIndex * 500 + $_ * 50) })
    $batch = PostJson 'experiments' @{netlist=$netlist;resistorName='R1';resistanceValuesOhm=$values;targetCutoffHz=1000;maxConcurrent=2}
    for ($poll = 0; $poll -lt 240; $poll++) {
        Start-Sleep -Milliseconds 250
        $batch = Invoke-RestMethod -Uri "$api/experiments/$($batch.id)"
        if ($batch.status -eq 'COMPLETED') { break }
    }
    if ($batch.status -ne 'COMPLETED') { throw "Batch $batchIndex did not finish" }
    $all += $batch.items
}
$elapsed = [math]::Round(((Get-Date)-$scanStart).TotalSeconds,2)
$hits = @($all | Where-Object { $_.status -eq 'COMPLETED' -and $_.errorPercent -le 5 }).Count
[pscustomobject]@{
    seed=$run
    wikiLabeledPairs=10; wikiCorrect=$correct; wikiConflictPredictions=$conflictCount
    sandboxDangerousCases=$dangerous.Count; sandboxBlocked=$blocked
    scanCandidates=$all.Count; scanCompleted=@($all | Where-Object status -eq 'COMPLETED').Count
    scanHitsWithin5Percent=$hits; scanElapsedSeconds=$elapsed
} | ConvertTo-Json
