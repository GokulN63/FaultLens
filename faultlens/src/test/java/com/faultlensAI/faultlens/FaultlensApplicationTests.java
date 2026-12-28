package com.faultlensAI.faultlens;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.Duration;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class FaultlensApplicationTests {

	@Test
	void connectsToIsolatedMySqlDatabase(@Autowired DataSource dataSource) throws SQLException {
		// Ask MySQL which database and account this connection actually uses.
		try (var connection = dataSource.getConnection();
			 var statement = connection.createStatement();
			 var rows = statement.executeQuery("SELECT DATABASE(), CURRENT_USER()")) {
			assertTrue(rows.next(), "MySQL returned no connection details");
			assertEquals("faultlens_test_db", rows.getString(1), "Wrong database");
			assertEquals("faultlens_test@127.0.0.1", rows.getString(2), "Wrong MySQL account");
		}
	}

	@Test
	void healthEndpointIsUp(@LocalServerPort int port, @Autowired ObjectMapper mapper)
			throws Exception {
		// Contact the server started by this test, even when port 8080 is busy.
		var endpoint = URI.create("http://127.0.0.1:" + port + "/actuator/health");
		var request = HttpRequest.newBuilder(endpoint)
				.timeout(Duration.ofSeconds(10))
				.GET()
				.build();

		try (var client = HttpClient.newHttpClient()) {
			var response = client.send(request, HttpResponse.BodyHandlers.ofString());
			assertEquals(200, response.statusCode());
			var body = mapper.readTree(response.body());
			assertEquals("UP", body.path("status").asString(""));
		}
	}
}