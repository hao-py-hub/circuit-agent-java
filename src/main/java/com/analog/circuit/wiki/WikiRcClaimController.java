package com.analog.circuit.wiki;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wiki/rc-claims")
public class WikiRcClaimController {
    private final WikiRcClaimService claims;

    public WikiRcClaimController(WikiRcClaimService claims) { this.claims = claims; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WikiRcClaim importClaim(@Valid @RequestBody ClaimRequest request) {
        return claims.importClaim(request.sourceId(), request.quote(), request.resistanceOhm(),
                request.capacitanceFarad(), request.cutoffHz());
    }

    @GetMapping
    public List<WikiRcClaim> list() { return claims.list(); }

    public record ClaimRequest(@NotNull UUID sourceId, @NotBlank @Size(max = 4000) String quote,
                               @Positive double resistanceOhm, @Positive double capacitanceFarad,
                               @Positive double cutoffHz) {}
}
