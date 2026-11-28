package cl.municipalidad.restricciones.service;

import cl.municipalidad.restricciones.dto.request.DtoValidarRestriccionRequest;
import cl.municipalidad.restricciones.dto.response.DtoValidarRestriccionResponse;
import cl.municipalidad.restricciones.model.RestriccionModel;
import cl.municipalidad.restricciones.repository.RestriccionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RestriccionService {

    private final RestriccionRepository restriccionRepository;

    private static final String PREFIJO_INFRACCION = "INFRACCION_";
    private static final int LIMITE = 3;

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<Infraccion> listarInfracciones(Long usuario) {
        var reglas = usuario == null ? restriccionRepository.findAll() : restriccionRepository.findByIdUsuario(usuario);
        return reglas.stream().filter(this::esInfraccion)
                .sorted(java.util.Comparator.comparing(RestriccionModel::getId).reversed())
                .map(regla -> new Infraccion(regla.getId(), regla.getIdUsuario(),
                        regla.getTipoRestriccion().substring(PREFIJO_INFRACCION.length()), regla.getMotivo(), regla.isActiva()))
                .toList();
    }

    @org.springframework.transaction.annotation.Transactional
    public void registrarInfraccion(Long usuario, String categoria, String motivo) {
        var regla = new RestriccionModel();
        regla.setIdUsuario(usuario);
        regla.setTipoRestriccion(PREFIJO_INFRACCION + categoria);
        regla.setMotivo(motivo.trim());
        regla.setActiva(true);
        restriccionRepository.save(regla);
    }

    @org.springframework.transaction.annotation.Transactional
    public void levantarInfraccion(Long id) {
        var regla = restriccionRepository.findById(id).filter(this::esInfraccion)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
        regla.setActiva(false);
    }

    private boolean esInfraccion(RestriccionModel regla) {
        return regla.getTipoRestriccion() != null && regla.getTipoRestriccion().startsWith(PREFIJO_INFRACCION);
    }

    public record Infraccion(Long id, Long idUsuario, String categoria, String motivo, boolean activa) {}

    public DtoValidarRestriccionResponse evaluarReglas(DtoValidarRestriccionRequest request) {
        

        var ahora = LocalDateTime.now();
        List<RestriccionModel> bloqueosActivos = restriccionRepository.findByIdUsuarioAndActivaTrue(request.getIdUsuario())
                .stream().filter(regla -> regla.getFechaExpiracion() == null || regla.getFechaExpiracion().isAfter(ahora))
                .toList();
        
        DtoValidarRestriccionResponse response = new DtoValidarRestriccionResponse();

        if (bloqueosActivos.stream().filter(this::esInfraccion).count() >= LIMITE) {
            response.setAprobado(false);
            response.setMensaje("El arriendo está suspendido por tres o más infracciones vigentes. Comunícate con administración.");
            return response;
        }
        var bloqueoDirecto = bloqueosActivos.stream().filter(regla -> !esInfraccion(regla)).findFirst();
        if (bloqueoDirecto.isPresent()) {
            RestriccionModel bloqueo = bloqueoDirecto.get();
            response.setAprobado(false);
            response.setAplicaDescuento(false);
            response.setMensaje("Reserva Rechazada: El usuario cuenta con una restricción de tipo [" 
                    + bloqueo.getTipoRestriccion() + "] debido a: " + bloqueo.getMotivo());
            return response;
        }

       
        String tipoUsuario = "PERSONA_NATURAL";
        
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getDetails() instanceof Map<?, ?> details) {
            String tipoToken = (String) details.get("tipoUsuario");
            if (tipoToken != null) {
                tipoUsuario = tipoToken;
            }
        }

        response.setAprobado(true);

    
        if ("PERSONA_NATURAL".equals(tipoUsuario)) {
            response.setAplicaDescuento(true);
            response.setMensaje("Usuario habilitado exitosamente. Tipo: PERSONA_NATURAL. ¡Aplica beneficio del 20% de descuento!");
        } else {
            response.setAplicaDescuento(false);
            response.setMensaje("Usuario habilitado exitosamente. Tipo: " + tipoUsuario + ". Aplica cobro de tarifa institucional normal.");
        }

        return response;
    }
}