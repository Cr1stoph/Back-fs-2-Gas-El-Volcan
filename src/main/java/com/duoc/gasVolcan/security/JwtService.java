package com.duoc.gasVolcan.security;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

	private final String secretKey;
	private final long jwtExpiration;

	@Autowired
	public JwtService(
			@Value("${jwt.secret}") String secretKey,
			@Value("${jwt.expiration:86400000}") long jwtExpiration) {
		this.secretKey = secretKey;
		this.jwtExpiration = jwtExpiration;
	}

	/** Constructor alternativo para pruebas unitarias (evita depender del contexto Spring). */
	public JwtService(String secretKey, long jwtExpiration, boolean soloPruebas) {
		this.secretKey = secretKey;
		this.jwtExpiration = jwtExpiration;
	}

	private SecretKey obtenerClaveFirma() {
		byte[] keyBytes = secretKey.getBytes(StandardCharsets.UTF_8);
		return Keys.hmacShaKeyFor(keyBytes);
	}

	public String extraerNombreUsuario(String token) {
		return extraerReclamo(token, Claims::getSubject);
	}

	public String extraerRol(String token) {
		return extraerReclamo(token, claims -> claims.get("role", String.class));
	}

	public Date extraerExpiracion(String token) {
		return extraerReclamo(token, Claims::getExpiration);
	}

	public <T> T extraerReclamo(String token, Function<Claims, T> claimsResolver) {
		final Claims claims = extraerTodosLosReclamos(token);
		return claimsResolver.apply(claims);
	}

	public String generarToken(UserDetails userDetails) {
		Map<String, Object> extraClaims = new HashMap<>();
		String role = userDetails.getAuthorities().stream()
				.findFirst()
				.map(auth -> auth.getAuthority())
				.orElse("ROLE_CLIENTE");
		extraClaims.put("role", role);
		return generarToken(extraClaims, userDetails);
	}

	public String generarToken(Map<String, Object> extraClaims, UserDetails userDetails) {
		Date now = new Date();
		return Jwts.builder()
				.claims(extraClaims)
				.subject(userDetails.getUsername())
				.id(UUID.randomUUID().toString())
				.issuedAt(now)
				.expiration(new Date(now.getTime() + jwtExpiration))
				.signWith(obtenerClaveFirma())
				.compact();
	}

	public boolean esTokenValido(String token, UserDetails userDetails) {
		final String username = extraerNombreUsuario(token);
		return username != null
				&& username.equals(userDetails.getUsername())
				&& !estaTokenVencido(token);
	}

	public boolean esTokenValidoParaCorreo(String token, String email) {
		return email != null
				&& email.equals(extraerNombreUsuario(token))
				&& !estaTokenVencido(token);
	}

	private boolean estaTokenVencido(String token) {
		return extraerExpiracion(token).before(new Date());
	}

	private Claims extraerTodosLosReclamos(String token) {
		return Jwts.parser()
				.verifyWith(obtenerClaveFirma())
				.build()
				.parseSignedClaims(token)
				.getPayload();
	}
}
