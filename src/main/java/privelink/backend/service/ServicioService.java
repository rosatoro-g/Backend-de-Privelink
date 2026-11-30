package privelink.backend.service;

import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import privelink.backend.exception.RecursoNoEncontradoException;
import privelink.backend.model.Servicio;
import privelink.backend.repository.ServicioRepository;

@Service
public class ServicioService {

    private final ServicioRepository servicioRepository;

    public ServicioService(
            ServicioRepository servicioRepository
    ) {
        this.servicioRepository = servicioRepository;
    }

    // =========================
    // READ
    // =========================

    public List<Servicio> obtenerTodos() {

        return servicioRepository.findAll();
    }

    public List<Servicio> obtenerPorPropietario(String propietarioId) {
        return servicioRepository.findByPropietarioId(propietarioId);
    }

    public Servicio obtenerPorId(String id) {

        return servicioRepository
                .findById(id)
        .orElseThrow(
                        () -> new RecursoNoEncontradoException(
                                "Servicio no encontrado"
                        )
                );
        }

    public List<Servicio> obtenerPorPerfil(
            String perfilId
    ) {

        return servicioRepository
                .findByPerfilId(perfilId);
    }

    // =========================
    // CREATE
    // =========================

    public Servicio crear(
            Servicio servicio,
            String usuarioId
    ) {

        validar(servicio);

        if (
            usuarioId == null ||
            usuarioId.isBlank()
        ) {
            throw new AccessDeniedException(
                    "Usuario no autenticado"
            );
        }

        // Nunca confiamos en un ID enviado desde frontend.
        servicio.setId(null);

        // El dueño se obtiene desde el JWT.
        servicio.setPropietarioId(usuarioId);

        return servicioRepository.save(servicio);
    }

    // =========================
    // UPDATE
    // =========================

    public Servicio actualizar(
            String id,
            Servicio datos,
            String usuarioId,
            boolean esAdmin
    ) {

        Servicio existente =
                obtenerPorId(id);

        verificarPermiso(
                existente,
                usuarioId,
                esAdmin
        );

        validar(datos);

        // NO modificamos propietarioId.
        // El propietario original se conserva.

        existente.setPerfilId(
                datos.getPerfilId()
        );
        if (datos.getNombrePublicoColaborador() != null) {
            existente.setNombrePublicoColaborador(datos.getNombrePublicoColaborador());
        }
        if (datos.getFotoPublicaColaborador() != null) {
            existente.setFotoPublicaColaborador(datos.getFotoPublicaColaborador());
        }
        if (datos.getDescripcionPublicaColaborador() != null) {
            existente.setDescripcionPublicaColaborador(datos.getDescripcionPublicaColaborador());
        }
        if (datos.getEdadPublicaColaborador() != null) {
            existente.setEdadPublicaColaborador(datos.getEdadPublicaColaborador());
        }

        existente.setNombre(
                datos.getNombre()
        );

        existente.setCategoria(
                datos.getCategoria()
        );

        existente.setDescripcion(
                datos.getDescripcion()
        );

        existente.setPrecio(
                datos.getPrecio()
        );

        existente.setUbicacion(
                datos.getUbicacion()
        );

        existente.setImagen(
                datos.getImagen()
        );

        return servicioRepository.save(
                existente
        );
    }

    // =========================
    // DELETE
    // =========================

    public void eliminar(
            String id,
            String usuarioId,
            boolean esAdmin
    ) {

        Servicio servicio =
                obtenerPorId(id);

        verificarPermiso(
                servicio,
                usuarioId,
                esAdmin
        );

        servicioRepository.delete(servicio);
    }

    // =========================
    // SEGURIDAD
    // =========================

    private void verificarPermiso(
            Servicio servicio,
            String usuarioId,
            boolean esAdmin
    ) {

        // ADMIN puede administrar cualquier servicio.
        if (esAdmin) {
            return;
        }

        if (
            usuarioId == null ||
            usuarioId.isBlank() ||
            servicio.getPropietarioId() == null ||
            !servicio.getPropietarioId()
                    .equals(usuarioId)
        ) {

            throw new AccessDeniedException(
                    "No tienes permiso para modificar este servicio"
            );
        }
    }

    // =========================
    // VALIDACIONES
    // =========================

    private void validar(
            Servicio servicio
    ) {

        if (servicio == null) {

            throw new IllegalArgumentException(
                    "El servicio es obligatorio"
            );
        }
        String nombrePublico = servicio.getNombrePublicoColaborador();
        Integer edadPublica = servicio.getEdadPublicaColaborador();
        if (edadPublica != null && (edadPublica < 18 || edadPublica > 120)) {
            throw new IllegalArgumentException("La edad pública debe estar entre 18 y 120 años");
        }
        String descripcionPublica = servicio.getDescripcionPublicaColaborador();
        if (descripcionPublica != null) {
            descripcionPublica = descripcionPublica.strip();
            if (descripcionPublica.length() > 500) {
                throw new IllegalArgumentException("La descripción pública admite hasta 500 caracteres");
            }
            servicio.setDescripcionPublicaColaborador(descripcionPublica);
        }
        validarFoto(servicio.getFotoPublicaColaborador());
        String imagen = servicio.getImagen();
        if (imagen != null && imagen.startsWith("data:")) {
            validarFoto(imagen);
        }
        if (nombrePublico != null) {
            nombrePublico = nombrePublico.strip();
            if (nombrePublico.isEmpty() || nombrePublico.length() > 100) {
                throw new IllegalArgumentException(
                        "El nombre público debe tener entre 1 y 100 caracteres"
                );
            }
            servicio.setNombrePublicoColaborador(nombrePublico);
        }

        if (
            servicio.getNombre() == null ||
            servicio.getNombre().isBlank()
        ) {

            throw new IllegalArgumentException(
                    "El nombre es obligatorio"
            );
        }

        if (
            servicio.getPrecio() == null ||
            servicio.getPrecio() <= 0
        ) {

            throw new IllegalArgumentException(
                    "El precio debe ser mayor a 0"
            );
        }

        if (
            servicio.getPerfilId() == null ||
            servicio.getPerfilId().isBlank()
        ) {

            throw new IllegalArgumentException(
                    "El perfilId es obligatorio"
            );
        }
    }

    private void validarFoto(String fotoPublica) {
        String prefijoFoto = "data:image/jpeg;base64,";
        if (fotoPublica != null && (
                fotoPublica.length() > 200_000 ||
                !fotoPublica.startsWith(prefijoFoto) ||
                !fotoPublica.substring(prefijoFoto.length()).matches("[A-Za-z0-9+/]+={0,2}")
        )) {
            throw new IllegalArgumentException("La foto pública debe ser una imagen JPEG válida");
        }
    }
}
