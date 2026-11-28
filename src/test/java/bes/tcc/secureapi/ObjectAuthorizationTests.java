package bes.tcc.secureapi;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import bes.tcc.secureapi.dto.MyObject;
import bes.tcc.secureapi.exception.AccessNotAllowedException;
import bes.tcc.secureapi.repository.BaseObjectRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.mockito.InOrder;

@SpringBootTest
@AutoConfigureMockMvc
class ObjectAuthorizationTests {
	private static final Map<String, Map<String, Object>> TOKENS = Map.of(
			"object-role", Map.of("realm_access", Map.of("roles", List.of("objectrole"))),
			"other-role", Map.of("realm_access", Map.of("roles", List.of("user"))),
			"client-object-role", Map.of(
					"resource_access", Map.of("auth-api-test", Map.of("roles", List.of("objectrole")))),
			"other-client-role", Map.of(
					"resource_access", Map.of("another-client", Map.of("roles", List.of("objectrole")))),
			"outsider", Map.of("realm_access", Map.of("roles", List.of("objectrole"))));

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private BaseObjectRepository baseObjectRepository;

	@BeforeEach
	void setUpRepository() {
		when(baseObjectRepository.findVehicleIdByPlate("ABC1D23")).thenReturn(Optional.of(1L));
		when(baseObjectRepository.findVehicleById(1L))
				.thenReturn(Optional.of(new MyObject(1L, "ABC1D23", "Honda Civic", "Preto")));
		doThrow(new AccessNotAllowedException()).when(baseObjectRepository).validateAccess(1L, "outsider");
	}

	@Test
	void loadsAuthorizedObjectsFromRepository() throws Exception {
		mockMvc.perform(get("/veiculo/ABC1D23").header(HttpHeaders.AUTHORIZATION, "Bearer object-role"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(1))
				.andExpect(jsonPath("$.placa").value("ABC1D23"))
				.andExpect(jsonPath("$.modelo").value("Honda Civic"))
				.andExpect(jsonPath("$.cor").value("Preto"));
		InOrder calls = inOrder(baseObjectRepository);
		calls.verify(baseObjectRepository).findVehicleIdByPlate("ABC1D23");
		calls.verify(baseObjectRepository).validateAccess(1L, "object-role");
		calls.verify(baseObjectRepository).findVehicleById(1L);
	}

	@Test
	void returnsForbiddenForUsersWithoutExplicitReadPermission() throws Exception {
		mockMvc.perform(get("/veiculo/ABC1D23").header(HttpHeaders.AUTHORIZATION, "Bearer outsider"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.detail").value("não tem permissão de acessar o recurso"));
		verify(baseObjectRepository).validateAccess(1L, "outsider");
		verify(baseObjectRepository, org.mockito.Mockito.never()).findVehicleById(1L);
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/veiculo/ABC1D23"))
				.andExpect(status().is(407))
				.andExpect(content().string("não há autenticação"));
	}

	@Test
	void rejectsAuthenticatedUserWithoutObjectRole() throws Exception {
		mockMvc.perform(get("/veiculo/ABC1D23").header(HttpHeaders.AUTHORIZATION, "Bearer other-role"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().string("não autorizado a funcionalidade"));
	}

	@Test
	void allowsRealmObjectRole() throws Exception {
		mockMvc.perform(get("/veiculo/ABC1D23").header(HttpHeaders.AUTHORIZATION, "Bearer object-role"))
				.andExpect(status().isOk());
	}

	@Test
	void allowsObjectRoleFromConfiguredClient() throws Exception {
		mockMvc.perform(get("/veiculo/ABC1D23").header(HttpHeaders.AUTHORIZATION, "Bearer client-object-role"))
				.andExpect(status().isOk());
	}

	@Test
	void ignoresObjectRoleFromAnotherClient() throws Exception {
		mockMvc.perform(get("/veiculo/ABC1D23").header(HttpHeaders.AUTHORIZATION, "Bearer other-client-role"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().string("não autorizado a funcionalidade"));
	}

	@Test
	void deniesUnconfiguredEndpoints() throws Exception {
		mockMvc.perform(get("/unconfigured").header(HttpHeaders.AUTHORIZATION, "Bearer object-role"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().string("não autorizado a funcionalidade"));
	}

	@TestConfiguration
	static class TestJwtDecoderConfig {
		@Bean
		JwtDecoder jwtDecoder() {
			return token -> {
				Map<String, Object> claims = TOKENS.get(token);
				if (claims == null) {
					throw new BadJwtException("Unknown test token");
				}
				return Jwt.withTokenValue(token)
						.header("alg", "RS256")
						.subject(token)
						.claim("preferred_username", token)
						.claims(existing -> existing.putAll(claims))
						.issuedAt(Instant.now())
						.expiresAt(Instant.now().plusSeconds(300))
						.build();
			};
		}
	}
}
