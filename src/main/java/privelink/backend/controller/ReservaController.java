package privelink.backend.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import privelink.backend.service.ReservaService;
import privelink.backend.service.ReservaService.FechaReserva;

@RestController
@RequestMapping("/api/reservas")
public class ReservaController {
    private final ReservaService reservas;

    public ReservaController(ReservaService reservas) {
        this.reservas = reservas;
    }

    @GetMapping("/recibidas")
    public List<ReservaService.ReservaRecibida> recibidas(@AuthenticationPrincipal Jwt jwt) {
        return reservas.recibidas(jwt);
    }

    @GetMapping("/servicios/{servicioId}")
    public List<FechaReserva> consultar(@PathVariable String servicioId, @AuthenticationPrincipal Jwt jwt) {
        return reservas.consultar(servicioId, jwt);
    }

    @PutMapping("/servicios/{servicioId}/disponibilidad/{fecha}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void publicar(@PathVariable String servicioId,
                         @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                         @AuthenticationPrincipal Jwt jwt) {
        reservas.publicar(servicioId, fecha, jwt);
    }

    @DeleteMapping("/servicios/{servicioId}/disponibilidad/{fecha}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirar(@PathVariable String servicioId,
                        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                        @AuthenticationPrincipal Jwt jwt) {
        reservas.retirar(servicioId, fecha, jwt);
    }

    @PostMapping("/servicios/{servicioId}/solicitudes/{fecha}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void solicitar(@PathVariable String servicioId,
                          @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                          @AuthenticationPrincipal Jwt jwt) {
        reservas.solicitar(servicioId, fecha, jwt);
    }

    @PutMapping("/servicios/{servicioId}/solicitudes/{fecha}/{solicitudId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void responder(@PathVariable String servicioId,
                          @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                          @PathVariable String solicitudId, @RequestParam boolean acepta,
                          @AuthenticationPrincipal Jwt jwt) {
        reservas.responder(servicioId, fecha, solicitudId, acepta, jwt);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> errorDeReserva(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("mensaje", error.getReason()));
    }
}
