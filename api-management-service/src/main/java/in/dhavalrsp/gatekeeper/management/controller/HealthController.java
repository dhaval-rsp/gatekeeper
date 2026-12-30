package in.dhavalrsp.gatekeeper.management.controller;

import in.dhavalrsp.gatekeeper.management.dto.responseDto.HealthResponse;
import in.dhavalrsp.gatekeeper.management.service.HealthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/health") // maps this controller to /health (public endpoint in SecurityConfig).
public class HealthController {

    public final HealthService healthService; // injected service used to check database connectivity.

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    // maps HTTP GET /health to check if both the service and database are running.
    @GetMapping
    public ResponseEntity<HealthResponse> health() {

        String dbStatus = healthService.getHealth(); // checks the database connection status.

        // returns app status, DB status, and current timestamp with HTTP 200 OK.
        return ResponseEntity.ok(
                new HealthResponse("UP", dbStatus, LocalDateTime.now() ));

    }
}
