package com.duoc.gasVolcan.service;

import com.duoc.gasVolcan.model.AuthResponse;
import com.duoc.gasVolcan.model.LoginRequest;
import com.duoc.gasVolcan.model.RegisterRequest;
import com.duoc.gasVolcan.model.Usuario;
import com.duoc.gasVolcan.model.UsuarioResponse;
import com.duoc.gasVolcan.repository.UsuarioRepository;
import com.duoc.gasVolcan.security.JwtService;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

	private static final String DEFAULT_ROLE = "ROLE_CLIENTE";

	private final UsuarioRepository usuarioRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtService jwtService;
	private final AuthenticationManager authenticationManager;

	public AuthService(
			UsuarioRepository usuarioRepository,
			PasswordEncoder passwordEncoder,
			JwtService jwtService,
			AuthenticationManager authenticationManager) {
		this.usuarioRepository = usuarioRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
		this.authenticationManager = authenticationManager;
	}

	public AuthResponse registrar(RegisterRequest request) {
		if (usuarioRepository.existsByEmail(request.email())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El email ya está registrado");
		}
		if (usuarioRepository.existsByUsername(request.username())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre de usuario ya está registrado");
		}

		// El auto-registro siempre crea clientes. Los administradores solo se crean
		// mediante SeedData para evitar escalamiento de privilegios.
		String requestedRole = request.role();
		if (requestedRole != null && !requestedRole.isBlank()
				&& !"CLIENTE".equalsIgnoreCase(requestedRole)
				&& !"ROLE_CLIENTE".equalsIgnoreCase(requestedRole)) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN,
					"No está permitido auto-registrarse con el rol solicitado");
		}

		Usuario usuario = new Usuario();
		usuario.setUsername(request.username());
		usuario.setEmail(request.email());
		usuario.setPassword(passwordEncoder.encode(request.password()));
		usuario.setRole(DEFAULT_ROLE);

		usuarioRepository.save(usuario);

		UserDetails userDetails = org.springframework.security.core.userdetails.User.builder()
				.username(usuario.getEmail())
				.password(usuario.getPassword())
				.authorities(usuario.getRole())
				.build();

		String token = jwtService.generarToken(userDetails);

		return new AuthResponse(token, usuario.getUsername(), usuario.getEmail(), usuario.getRole());
	}

	public AuthResponse iniciarSesion(LoginRequest request) {
		Authentication authentication;
		try {
			authentication = authenticationManager.authenticate(
					new UsernamePasswordAuthenticationToken(request.email(), request.password()));
		} catch (AuthenticationException exception) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
		}

		UserDetails userDetails = (UserDetails) authentication.getPrincipal();
		String token = jwtService.generarToken(userDetails);

		Usuario usuario = usuarioRepository.findByEmail(userDetails.getUsername())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));

		return new AuthResponse(token, usuario.getUsername(), usuario.getEmail(), usuario.getRole());
	}

	/** Valida que el JWT siga vigente devolviendo los datos basicos del usuario. */
	public UsuarioResponse obtenerUsuarioActual(String email) {
		Usuario usuario = usuarioRepository.findByEmail(email)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));
		return new UsuarioResponse(usuario.getId(), usuario.getUsername(), usuario.getEmail(), usuario.getRole());
	}

	public AuthResponse refrescar(String token) {
		String email;
		try {
			email = jwtService.extraerNombreUsuario(token);
			if (!jwtService.esTokenValidoParaCorreo(token, email)) {
				throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token inválido o expirado");
			}
		} catch (Exception exception) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token inválido o expirado");
		}

		Usuario usuario = usuarioRepository.findByEmail(email)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado"));

		UserDetails userDetails = org.springframework.security.core.userdetails.User.builder()
				.username(usuario.getEmail())
				.password(usuario.getPassword())
				.authorities(usuario.getRole())
				.build();
		String renewedToken = jwtService.generarToken(userDetails);

		return new AuthResponse(renewedToken, usuario.getUsername(), usuario.getEmail(), usuario.getRole());
	}
}
