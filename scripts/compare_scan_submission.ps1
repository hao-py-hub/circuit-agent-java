param([string]$BaseUrl = 'http://localhost:8089', [int]$Seed = 612345)
$ErrorActionPreference = 'Stop'
$api = "$BaseUrl/api/v1"
function Netlist($resistance) {
    "* RC`nV1 IN 0 AC 1`nR1 IN OUT $resistance`nC1 OUT 0 15.9n`n.ac dec 23 10 100k`n.end"
}
function PostJson($path,$payload,$headers=@{}) {
    Invoke-RestMethod "$api/$path" -Method Post -Headers $headers -ContentType 'application/json' -Body ($payload|ConvertTo-Json -Depth 8 -Compress)
}
function WaitTask($id) {
    for($i=0;$i -lt 160;$i++) {
        Start-Sleep -Milliseconds 250
        $task=Invoke-RestMethod "$api/simulation-tasks/$id"
        if($task.status -in @('COMPLETED','FAILED')) { return $task }
    }
    throw "Task $id did not finish"
}
$offset=$Seed % 100
$sequential=@()
$start=Get-Date
for($i=0;$i -lt 50;$i++) {
    $r=8501+$offset+$i*50
    $task=PostJson 'simulation-tasks' @{netlist=(Netlist $r)} @{'Idempotency-Key'="scan-compare-seq-$Seed-$i"}
    $sequential+=WaitTask $task.id
}
$sequentialSeconds=[math]::Round(((Get-Date)-$start).TotalSeconds,2)

$batched=@()
$start=Get-Date
for($group=0;$group -lt 5;$group++) {
    $values=@(0..9 | ForEach-Object { [double](8502+$offset+($group*10+$_)*50) })
    $batch=PostJson 'experiments' @{netlist=(Netlist 10000);resistorName='R1';resistanceValuesOhm=$values;targetCutoffHz=1000;maxConcurrent=2}
    for($poll=0;$poll -lt 240;$poll++) {
        Start-Sleep -Milliseconds 250
        $batch=Invoke-RestMethod "$api/experiments/$($batch.id)"
        if($batch.status -eq 'COMPLETED') { break }
    }
    if($batch.status -ne 'COMPLETED') { throw "Batch $group did not finish" }
    $batched+=$batch.items
}
$batchSeconds=[math]::Round(((Get-Date)-$start).TotalSeconds,2)
$result=[pscustomobject]@{
    seed=$Seed; sequentialCount=$sequential.Count
    sequentialCompleted=@($sequential|Where-Object status -eq 'COMPLETED').Count
    sequentialUniqueRuns=@($sequential|Select-Object -ExpandProperty runId -Unique).Count
    sequentialSeconds=$sequentialSeconds
    batchCount=$batched.Count
    batchCompleted=@($batched|Where-Object status -eq 'COMPLETED').Count
    batchUniqueRuns=@($batched|Select-Object -ExpandProperty runId -Unique).Count
    batchSeconds=$batchSeconds
    speedup=[math]::Round($sequentialSeconds/$batchSeconds,2)
}
if($result.sequentialCompleted -ne 50 -or $result.batchCompleted -ne 50 -or
        $result.sequentialUniqueRuns -ne 50 -or $result.batchUniqueRuns -ne 50) {
    throw "Comparison was not uncached and complete: $($result|ConvertTo-Json -Compress)"
}
$result|ConvertTo-Json
