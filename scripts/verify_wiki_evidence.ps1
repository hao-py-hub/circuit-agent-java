param([string]$BaseUrl = 'http://localhost:8089', [int]$NewResistanceOhm = 22451)
$ErrorActionPreference = 'Stop'
$api = "$BaseUrl/api/v1"
function PostJson($path, $payload, $headers = @{}) {
    Invoke-RestMethod -Uri "$api/$path" -Method Post -Headers $headers -ContentType 'application/json' -Body ($payload | ConvertTo-Json -Depth 8 -Compress)
}
function AddClaim($resistance, $cutoff, $label) {
    $quote = "R=$resistance ohm; C=1.59e-8 F; cutoff=$cutoff Hz"
    $source = PostJson 'wiki/sources' @{title="wiki-evidence-$label-$resistance";type='TEST';locator='fixture';content=$quote}
    PostJson 'wiki/rc-claims' @{sourceId=$source.id;quote=$quote;resistanceOhm=$resistance;capacitanceFarad=1.59e-8;cutoffHz=$cutoff}
}
function Analyze($resistance) {
    $netlist = "* RC`nV1 IN 0 AC 1`nR1 IN OUT $resistance`nC1 OUT 0 15.9n`n.ac dec 20 10 100k`n.end"
    $task = PostJson 'simulation-tasks' @{netlist=$netlist} @{'Idempotency-Key'="wiki-evidence-$([guid]::NewGuid())"}
    for ($i = 0; $i -lt 120; $i++) {
        Start-Sleep -Milliseconds 250
        $task = Invoke-RestMethod "$api/simulation-tasks/$($task.id)"
        if ($task.status -in @('COMPLETED','FAILED')) { break }
    }
    if ($task.status -ne 'COMPLETED') { throw "Simulation did not complete for $resistance ohm" }
    Invoke-RestMethod "$api/simulation-tasks/$($task.id)/analysis?targetCutoffHz=1000"
}

$before = (Invoke-RestMethod "$api/wiki/pages/rc-low-pass-governed/versions").Count
$newCutoff = [math]::Round(1/(2*[math]::PI*$NewResistanceOhm*1.59e-8), 2)
$accepted = AddClaim $NewResistanceOhm $newCutoff 'accepted'
$duplicate = AddClaim $NewResistanceOhm $newCutoff 'duplicate'
$conflict = AddClaim $NewResistanceOhm ($newCutoff + 100) 'conflict'
$after = (Invoke-RestMethod "$api/wiki/pages/rc-low-pass-governed/versions").Count
$matching = Analyze 10321
$mismatching = Analyze 10322
$observed = [pscustomobject]@{
    accepted=$accepted.status; duplicate=$duplicate.status; conflict=$conflict.status
    pageVersionsAdded=$after-$before
    matchedCircuit=$matching.knowledgeApplicability
    mismatchedCircuit=$mismatching.knowledgeApplicability
    matchedPageVersion=if ($matching.citations.Count -gt 0) { $matching.citations[0].pageVersion } else { $null }
    matchedSourceHash=if ($matching.citations.Count -gt 0) { $matching.citations[0].sourceHash } else { $null }
}
if ($accepted.status -ne 'ACCEPTED' -or $duplicate.status -ne 'DUPLICATE' -or
        $conflict.status -ne 'CONFLICT' -or $after-$before -ne 1 -or
        $matching.knowledgeApplicability -ne 'MATCHED_RC_VALUES' -or
        $mismatching.knowledgeApplicability -ne 'PAGE_TOPIC_ONLY') {
    throw "Wiki evidence verification failed: $($observed | ConvertTo-Json -Compress)"
}
$observed | ConvertTo-Json
