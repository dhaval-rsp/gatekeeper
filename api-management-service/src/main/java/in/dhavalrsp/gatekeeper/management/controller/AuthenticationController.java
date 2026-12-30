package in.dhavalrsp.gatekeeper.management.controller;

import in.dhavalrsp.gatekeeper.management.dto.requestDto.LoginRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.LoginResponse;
import in.dhavalrsp.gatekeeper.management.service.AuthenticationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// marks this class as a REST API controller so return values are automatically converted to JSON in the HTTP response body.
@RestController
@RequestMapping("/api/auth") // sets the base URL path for all endpoints in this controller.
public class AuthenticationController {

    // constructor injection: Spring automatically provides the AuthenticationService bean (preferred over @Autowired because the field can be final).
    private final AuthenticationService authenticationService;

    public AuthenticationController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    // maps POST /api/auth/login (public endpoint in SecurityConfig); @Valid checks LoginRequest rules before calling the service.
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login (@Valid @RequestBody LoginRequest request) {
        // taking input using LoginRequest dto; input parms are username and password only.

        return ResponseEntity.ok(authenticationService.login(request));
        // verifies credentials, returns LoginResponse with JWT and HTTP 200 OK.
        // in authenticationService we have login method
    }
}
