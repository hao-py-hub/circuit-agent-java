package com.analog.circuit.circuit;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestPart;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CodingErrorAction;

@RestController
@RequestMapping("/api/v1/circuits")
public class CircuitController {
    private final CircuitService circuits;
    private final NgspiceSandbox sandbox;

    public CircuitController(CircuitService circuits, NgspiceSandbox sandbox) {
        this.circuits = circuits;
        this.sandbox = sandbox;
    }

    @PostMapping("/imports/netlist")
    public CircuitService.CircuitView importNetlist(@Valid @RequestBody NetlistRequest request) {
        return circuits.importNetlist(request.netlist());
    }

    @PostMapping(value = "/imports/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CircuitService.CircuitView importFile(@RequestPart("file") MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(java.util.Locale.ROOT).matches(".*\\.(cir|sp|net)")) {
            throw new CircuitInputException("Supported file extensions: .cir, .sp, .net");
        }
        if (file.isEmpty() || file.getSize() > 100_000) {
            throw new CircuitInputException("File must contain 1 to 100000 UTF-8 bytes");
        }
        try {
            String content = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(file.getBytes())).toString();
            return circuits.importNetlist(content);
        } catch (CharacterCodingException exception) {
            throw new CircuitInputException("File must be UTF-8 text");
        }
    }

    @PostMapping("/designs/rc-low-pass")
    public CircuitService.CircuitView designRc(@Valid @RequestBody RcDesignRequest request) {
        return circuits.designRcLowPass(request.resistanceOhm(), request.targetCutoffHz());
    }

    @PostMapping("/designs/from-description")
    public CircuitService.CircuitView designFromDescription(@Valid @RequestBody DescriptionRequest request) {
        return circuits.designFromDescription(request.description());
    }

    @PostMapping("/simulations/rc-ac")
    public NgspiceSandbox.SimulationResult simulateRcAc(@Valid @RequestBody NetlistRequest request) {
        return sandbox.runRcAc(request.netlist());
    }

    @ExceptionHandler(CircuitInputException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ErrorResponse invalid(CircuitInputException exception) {
        return new ErrorResponse(exception.getMessage());
    }

    public record NetlistRequest(@NotBlank @Size(max = 100_000) String netlist) {}
    public record RcDesignRequest(@Positive double resistanceOhm, @Positive double targetCutoffHz) {}
    public record DescriptionRequest(@NotBlank @Size(max = 2000) String description) {}
    public record ErrorResponse(String error) {}
}
