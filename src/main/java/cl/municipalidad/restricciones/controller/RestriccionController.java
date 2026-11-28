package cl.municipalidad.restricciones.controller;

import cl.municipalidad.restricciones.dto.request.DtoValidarRestriccionRequest;
import cl.municipalidad.restricciones.dto.response.DtoValidarRestriccionResponse;
import cl.municipalidad.restricciones.service.RestriccionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/restricciones")
@RequiredArgsConstructor
@Tag(name = "Motor de Restricciones", description = "Endpoints de control urbano para evaluar deudas, suspensiones y beneficios fiscales de los usuarios")
public class RestriccionController {

    private final RestriccionService restriccionService;

    @GetMapping("/infracciones/propias")
    public java.util.List<RestriccionService.Infraccion> propias(org.springframework.security.core.Authentication auth) {
        if (auth.getDetails() instanceof java.util.Map<?, ?> detalles && detalles.get("userId") instanceof Long id) {
            return restriccionService.listarInfracciones(id);
        }
        throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
    }

    @GetMapping("/infracciones")
    @PreAuthorize("hasRole('ADMIN')")
    public java.util.List<RestriccionService.Infraccion> listarInfracciones() {
        return restriccionService.listarInfracciones(null);
    }

    @PostMapping("/infracciones")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void registrarInfraccion(@Valid @RequestBody NuevaInfraccion nueva) {
        restriccionService.registrarInfraccion(nueva.idUsuario(), nueva.categoria().name(), nueva.motivo());
    }

    @PutMapping("/infracciones/{id}/levantar")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void levantarInfraccion(@PathVariable Long id) {
        restriccionService.levantarInfraccion(id);
    }

    public enum Categoria { ROBO, DANOS, CONDUCTA, OTRA }
    public record NuevaInfraccion(@jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Positive Long idUsuario,
                                  @jakarta.validation.constraints.NotNull Categoria categoria,
                                  @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 255) String motivo) {}

    @Operation(summary = "Validar reglas y restricciones del usuario", description = "Evalúa de manera transaccional si el vecino posee bloqueos vigentes o si califica para descuentos especiales de residente.")
    @ApiResponse(responseCode = "200", description = "Evaluación del motor de reglas procesada exitosamente")
    @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos o faltantes")
    @ApiResponse(responseCode = "401", description = "No autorizado - Token JWT ausente o inválido")
    @PostMapping("/validar")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('USER') and authentication.details['userId'] == #p0.idUsuario)")
    public ResponseEntity<DtoValidarRestriccionResponse> validarReglasUsuario(
            @Valid @RequestBody DtoValidarRestriccionRequest request) {
        
        DtoValidarRestriccionResponse response = restriccionService.evaluarReglas(request);
        return ResponseEntity.ok(response);
    }
}