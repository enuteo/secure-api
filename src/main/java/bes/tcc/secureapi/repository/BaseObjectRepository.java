package bes.tcc.secureapi.repository;

import bes.tcc.secureapi.exception.AccessNotAllowedException;
import bes.tcc.secureapi.dto.MyObject;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BaseObjectRepository {
	private final JdbcTemplate jdbcTemplate;

	public BaseObjectRepository(DataSource dataSource) {
		this.jdbcTemplate = new JdbcTemplate(dataSource);
	}

	public Optional<Long> findVehicleIdByPlate(String placa) {
		List<Long> ids = jdbcTemplate.query(
				connection -> {
					PreparedStatement statement =
							connection.prepareStatement("SELECT id FROM veiculo WHERE placa = ?");
					statement.setString(1, placa);
					return statement;
				},
				(resultSet, rowNumber) -> resultSet.getLong("id"));
		return ids.stream().findFirst();
	}

	public Optional<MyObject> findVehicleById(long id) {
		List<MyObject> vehicles = jdbcTemplate.query(
				connection -> {
					PreparedStatement statement =
							connection.prepareStatement("SELECT id, placa, modelo, cor FROM veiculo WHERE id = ?");
					statement.setLong(1, id);
					return statement;
				},
				(resultSet, rowNumber) -> new MyObject(
						resultSet.getLong("id"),
						resultSet.getString("placa"),
						resultSet.getString("modelo"),
						resultSet.getString("cor")));
		return vehicles.stream().findFirst();
	}

	public void validateAccess(long vehicleId, String username) {
		Long userId = jdbcTemplate.query(
				connection -> {
					PreparedStatement statement =
							connection.prepareStatement("SELECT id FROM app_users WHERE username = ?");
					statement.setString(1, username);
					return statement;
				},
				(resultSet, rowNumber) -> resultSet.getLong("id"))
				.stream()
				.findFirst()
				.orElseThrow(AccessNotAllowedException::new);

		if (!hasPermission("veiculo", vehicleId, "READ", userId)) {
			throw new AccessNotAllowedException();
		}
	}

	private boolean hasPermission(String tableName, long resourceId, String permission, long userId) {
		List<Boolean> access = jdbcTemplate.query(
				connection -> {
					PreparedStatement statement =
							connection.prepareStatement("""
									SELECT EXISTS (
										SELECT 1
										FROM resource_permissions
										WHERE table_name = ?
										  AND resource_id = ?
										  AND permission = ?
										  AND user_id = ?
									)
									""");
					statement.setString(1, tableName);
					statement.setLong(2, resourceId);
					statement.setString(3, permission);
					statement.setLong(4, userId);
					return statement;
				},
				(resultSet, rowNumber) -> resultSet.getBoolean(1));
		return access.stream().findFirst().orElse(false);
	}
}
