param([string]$TimeoutUrl = 'http://localhost:8090', [string]$NormalUrl = 'http://localhost:8089')
$ErrorActionPreference = 'Stop'
$netlist = "* RC`nV1 IN 0 AC 1`nR1 IN OUT 10k`nC1 OUT 0 15.9n`n.ac dec 1000 1 100meg`n.end"
$body = @{netlist=$netlist} | ConvertTo-Json
$timeouts = 0
$leftovers = 0
for ($i=0; $i -lt 20; $i++) {
    try {
        $null = Invoke-WebRequest "$TimeoutUrl/api/v1/circuits/simulations/rc-ac" -Method Post -ContentType 'application/json' -Body $body
    } catch {
        if ([int]$_.Exception.Response.StatusCode -eq 504) { $timeouts++ }
    }
    $running = @(docker ps --filter 'name=circuit-sim-' --format '{{.Names}}' 2>$null)
    if ($running.Count -gt 0) { $leftovers++ }
}
$normal = "* RC`nV1 IN 0 AC 1`nR1 IN OUT 10k`nC1 OUT 0 15.9n`n.ac dec 20 10 100k`n.end"
$healthy = Invoke-RestMethod "$NormalUrl/api/v1/circuits/simulations/rc-ac" -Method Post -ContentType 'application/json' -Body (@{netlist=$normal}|ConvertTo-Json)
$result = [pscustomobject]@{
    rounds=20; timeoutResponses=$timeouts; roundsWithLeftoverContainer=$leftovers
    normalSimulationVerification=$healthy.verification
    normalSimulationRunId=$healthy.runId
}
if ($timeouts -ne 20 -or $leftovers -ne 0 -or $healthy.verification -ne 'SIMULATION_VERIFIED') {
    throw "Sandbox timeout verification failed: $($result|ConvertTo-Json -Compress)"
}
$result | ConvertTo-Json
