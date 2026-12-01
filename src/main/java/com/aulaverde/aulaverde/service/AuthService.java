package com.aulaverde.aulaverde.service;

import com.aulaverde.aulaverde.DTO.LoginDTO;
import com.aulaverde.aulaverde.DTO.RegistroDTO;
import com.aulaverde.aulaverde.DTO.UsuarioDTO;
import com.aulaverde.aulaverde.DTO.RolDTO;
import com.aulaverde.aulaverde.DTO.LoginResponseDTO;

import com.aulaverde.aulaverde.model.Usuario;
import com.aulaverde.aulaverde.model.Rol;

import com.aulaverde.aulaverde.repository.UsuarioRepository;
import com.aulaverde.aulaverde.repository.RolRepository;

import com.aulaverde.aulaverde.security.JwtService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Locale;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

@Service
public class AuthService {

        @Autowired
        private UsuarioRepository usuarioRepository;

        @Autowired
        private RolRepository rolRepository;

        @Autowired
        private JwtService jwtService;

        // Codigos de autorizacion
        @Value("${registro.codigo-docente}")
        private String codigoDocente;

        @Value("${registro.codigo-instructor}")
        private String codigoInstructor;

        private final BCryptPasswordEncoder passwordEncoder =
                new BCryptPasswordEncoder();

        // Registrar usuario
        public UsuarioDTO registrar(RegistroDTO dto) {

                String correo = dto.getCorreo()
                        .trim()
                        .toLowerCase(Locale.ROOT);

                // Validar rol y codigo de autorizacion
                String nombreRol = validarRol(dto);

                // Comprobar si el correo ya existe
                if (usuarioRepository.existsByCorreo(correo)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "El correo ya está registrado");
                }

                // Buscar el rol solicitado
                Rol rol = rolRepository.findByNombre(nombreRol)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Rol no encontrado"));

                // Crear usuario
                Usuario usuario = new Usuario();

                usuario.setNombre(dto.getNombre());
                usuario.setApellido(dto.getApellido());
                usuario.setCorreo(correo);

                // Proteger contraseña mediante BCrypt
                usuario.setContrasena(
                        passwordEncoder.encode(dto.getContrasena()));

                usuario.setActivo(true);
                usuario.setRol(rol);

                return convertirDTO(usuarioRepository.save(usuario));
        }

        // Validar rol solicitado durante el registro
        private String validarRol(RegistroDTO dto) {

                String nombreRol = dto.getRol();

                // Si no se especifica un rol, registrar como estudiante
                if (nombreRol == null || nombreRol.isBlank()) {
                nombreRol = "ESTUDIANTE";
                }

                nombreRol = nombreRol.trim().toUpperCase(Locale.ROOT);

                switch (nombreRol) {

                case "ESTUDIANTE":
                        break;

                case "DOCENTE":
                        validarCodigo(
                                dto.getCodigoAutorizacion(),
                                codigoDocente);
                        break;

                case "INSTRUCTOR":
                        validarCodigo(
                                dto.getCodigoAutorizacion(),
                                codigoInstructor);
                        break;

                default:
                        throw new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "El rol seleccionado no es válido");
                }

                return nombreRol;
        }

        // Comprobar codigo de autorizacion
        private void validarCodigo(
                String codigoIngresado,
                String codigoEsperado) {

                if (codigoEsperado == null || codigoEsperado.isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Registro temporalmente no disponible");
                }

                if (codigoIngresado == null ||
                        codigoIngresado.isBlank() ||
                        !MessageDigest.isEqual(
                                codigoIngresado.getBytes(StandardCharsets.UTF_8),
                                codigoEsperado.getBytes(StandardCharsets.UTF_8))) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Código de autorización incorrecto");
                }
        }

        // Iniciar sesion
        public LoginResponseDTO login(LoginDTO dto) {

                // Buscar usuario por correo
                Usuario usuario = usuarioRepository
                        .findByCorreo(dto.getCorreo()
                                .trim()
                                .toLowerCase(Locale.ROOT))
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Correo o contraseña incorrectos"));

                // Validar contraseña
                if (!passwordEncoder.matches(
                        dto.getContrasena(),
                        usuario.getContrasena())) {

                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Correo o contraseña incorrectos");
                }

                // Validar estado del usuario
                if (!Boolean.TRUE.equals(usuario.getActivo())) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "El usuario está desactivado");
                }

                // Generar token JWT
                String token = jwtService.generarToken(
                        usuario.getId(),
                        usuario.getCorreo(),
                        usuario.getRol().getNombre()
                );

                // Devolver token y datos del usuario
                return new LoginResponseDTO(
                        token,
                        "Bearer",
                        convertirDTO(usuario)
                );
        }

        // Convertir modelo a DTO
        private UsuarioDTO convertirDTO(Usuario usuario) {

                RolDTO rolDTO = new RolDTO(
                        usuario.getRol().getId(),
                        usuario.getRol().getNombre()
                );

                return new UsuarioDTO(
                        usuario.getId(),
                        usuario.getNombre(),
                        usuario.getApellido(),
                        usuario.getCorreo(),
                        usuario.getActivo(),
                        rolDTO
                );
        }
}