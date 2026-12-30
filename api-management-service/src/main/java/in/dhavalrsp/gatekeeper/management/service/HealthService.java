package in.dhavalrsp.gatekeeper.management.service;

import in.dhavalrsp.gatekeeper.management.dto.responseDto.HealthResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
// Lombok annotation: automatically generates a constructor for all `final` fields (replaces writing the constructor manually).
@RequiredArgsConstructor
public class HealthService {

    // Spring's lightweight JDBC helper used to run raw SQL queries directly against MySQL.
    private final JdbcTemplate jdbcTemplate;

    public String getHealth(){

        String databaseStatus = "DOWN"; // default to DOWN unless the DB ping succeeds.

        try {
            // runs a lightweight "SELECT 1" ping query to verify MySQL is reachable and responding.
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);

            // null-safe comparison (won't throw NullPointerException if result is null).
            if(Integer.valueOf(1).equals(result)) {
                databaseStatus = "UP";
            }
        }
        catch (Exception e) {
            // if the query fails (e.g., DB is stopped or unreachable), log the error and return "DOWN".
            System.out.println("MySQL Health check failed" + e.getMessage());
        }

        return databaseStatus;
    }
}
