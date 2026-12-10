package in.dhavalrsp.gatekeeper.management.service;

import in.dhavalrsp.gatekeeper.management.dto.requestDto.LoginRequest;
import in.dhavalrsp.gatekeeper.management.dto.responseDto.LoginResponse;
import in.dhavalrsp.gatekeeper.management.repository.ManagementUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticationService {

    private final ManagementUserRepository managementUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final long expirationSecond;

    public AuthenticationService(ManagementUserRepository managementUserRepository) {
        this.managementUserRepository = managementUserRepository;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest loginRequest){

    }
}
